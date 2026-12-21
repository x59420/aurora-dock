package com.hoverbar.app.apps.wechat;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.Rect;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.FrameLayout;
import android.widget.TextView;

import com.hoverbar.app.Glass;

import java.util.ArrayList;
import java.util.List;
import java.util.WeakHashMap;

/**
 * 微信「微信 / 通讯录 / 发现」三个主界面顶栏的玻璃接线（2026-12-22 用户定）。
 *
 * 只接两样：顶栏背景渐进模糊、原生按键换 Miuix 玻璃按键。其它一律原样：
 * 标题、图标、按键位置、点击全是微信原生的，不加大标题、不新增按键。
 * 「我的」页、聊天页、二级页、搜索框、列表内容、底栏 Dock 一概不碰。
 *
 * 做法：把原生顶栏容器**原样包**进一个 FrameLayout（布局参数照搬，不改高度、
 * 不改边距），玻璃层放在它下面一层。这样玻璃永远在原生顶栏背后，标题和图标
 * 画在玻璃上面，原生一个像素都不动；玻璃层 dispatchTouchEvent 恒 false，
 * 一个触摸都不吃。
 *
 * 模糊的底是真实像素：每拍把顶栏**下面**滚过的内容抓一帧（4 倍降采样、
 * 只抓顶栏那一条），交给官方 GlassTopAppBar 的渐进模糊当采样源，不用实色冒充。
 *
 * 滚动状态按格分别判断：先认当前页（ViewPager 的当前子页），只在那一页里找
 * 可滚动容器，切格不会串状态。
 */
public final class WechatGlassTopBar {

    /** 三个界面各自的格子号（「我的」不在本次范围）。 */
    private static final String[] TAB_TITLES = {"微信", "通讯录", "发现"};

    /** 滚动判定与采样节拍。 */
    private static final long TICK_MS = 32L;
    /** 采样帧位图最长边（px）：只抓顶栏那一条，4 倍降采样够模糊用。 */
    private static final int SAMPLE_DOWNSCALE = 4;

    private static final WeakHashMap<Activity, Holder> HOLDERS = new WeakHashMap<>();

    private WechatGlassTopBar() {
    }

    private static final class Holder {
        Activity act;
        ViewGroup decor;
        /** 原生顶栏容器（我们把它包起来）。 */
        View bar;
        /** 包住原生顶栏的壳，玻璃层是它的第 0 个子节点。 */
        FrameLayout wrap;
        WechatTopBarGlassHost host;
        /** 采样源内容根。 */
        View content;
        Bitmap strip;
        Canvas stripCanvas;
        final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
        int barW;
        int barH;
        int barTop;
        /** 上一拍判定用的当前格（-1=不在范围）。 */
        int tab = -1;
        boolean scrolled;
        boolean attached;
        long lastTickAt;
        long lastSampleAt;
        String lastDiag = "";
        final Runnable ticker = new Runnable() {
            @Override
            public void run() {
                Holder h = HOLDERS.get(act);
                if (h == null || !h.attached || h.act == null) return;
                try {
                    tick(h);
                } catch (Throwable t) {
                    Glass.warnOnce("wx-topbar-tick", "顶栏:玻璃接线异常 " + t);
                }
                if (h.attached && h.act != null) {
                    h.act.getWindow().getDecorView().postOnAnimation(this);
                }
            }
        };
    }

    // ------------------------------------------------------------------ 生命周期

    /** 首页回来：接管顶栏。非首页/非主界面直接不接。 */
    public static void onResume(Activity act) {
        if (act == null || act.getWindow() == null) return;
        if (!WxDockController.isHost(act)) {
            // 二级页/聊天页：把首页那层收掉，回来再挂。
            detach(act, "非首页");
            return;
        }
        View decor = act.getWindow().getDecorView();
        if (!(decor instanceof ViewGroup)) return;
        Holder h = HOLDERS.get(act);
        if (h == null) {
            h = new Holder();
            h.act = act;
            HOLDERS.put(act, h);
        }
        h.decor = (ViewGroup) decor;
        if (!attach(act, h)) {
            // 首屏还没布局完：稍后重试，不猜。
            final Holder hh = h;
            decor.postDelayed(new Runnable() {
                @Override
                public void run() {
                    if (hh.attached) return;
                    if (attach(hh.act, hh)) start(hh);
                }
            }, 320L);
            return;
        }
        start(h);
    }

    public static void onPause(Activity act) {
        if (act == null) return;
        Holder h = HOLDERS.get(act);
        if (h == null) return;
        if (!WxDockController.isHost(act) || act.isFinishing()) detach(act, "退场");
    }

    public static void release(Activity act) {
        detach(act, "页面销毁");
        HOLDERS.remove(act);
    }

    private static void start(Holder h) {
        if (h.attached) return;
        h.attached = true;
        h.lastTickAt = 0L;
        View decor = h.act.getWindow() == null ? null : h.act.getWindow().getDecorView();
        if (decor != null) {
            decor.removeCallbacks(h.ticker);
            decor.postOnAnimation(h.ticker);
        }
    }

    // ------------------------------------------------------------------ 接管 / 还原

    private static boolean attach(Activity act, Holder h) {
        if (h.attached) return true;
        View bar = findTopBar(act);
        if (bar == null || bar.getWidth() <= 0 || bar.getHeight() <= 0) return false;
        ViewParent parent = bar.getParent();
        if (!(parent instanceof ViewGroup)) return false;
        ViewGroup p = (ViewGroup) parent;

        WechatTopBarGlassHost host;
        try {
            host = new WechatTopBarGlassHost(act);
        } catch (Throwable t) {
            Glass.warnOnce("wx-topbar-host", "顶栏:玻璃层建不起来，保持原生 " + t);
            return false;
        }
        host.setDark(WxTheme.isDark(act));

        // 原样把顶栏包起来：布局参数照搬给壳，原生容器一像素都不动。
        ViewGroup.LayoutParams lp = bar.getLayoutParams();
        int index = p.indexOfChild(bar);
        try {
            p.removeViewAt(index);
            FrameLayout wrap = new FrameLayout(act);
            wrap.setClipChildren(false);
            wrap.setClipToPadding(false);
            wrap.setLayoutParams(lp);
            p.addView(wrap, index);
            wrap.addView(host, new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT));
            wrap.addView(bar, new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT));
            h.wrap = wrap;
            h.host = host;
            h.bar = bar;
            h.content = act.findViewById(android.R.id.content);
            h.barW = 0;
            h.barH = 0;
            h.tab = -1;
            h.scrolled = false;
            h.attached = true;
            Glass.log("顶栏:玻璃已接上（" + bar.getClass().getSimpleName()
                    + " " + bar.getWidth() + "x" + bar.getHeight() + "）");
            return true;
        } catch (Throwable t) {
            Glass.warnOnce("wx-topbar-wrap", "顶栏:包壳失败，保持原生 " + t);
            return false;
        }
    }

    private static void detach(Activity act, String why) {
        Holder h = HOLDERS.get(act);
        if (h == null) return;
        h.attached = false;
        View decor = act == null || act.getWindow() == null ? null
                : act.getWindow().getDecorView();
        if (decor != null) decor.removeCallbacks(h.ticker);
        ViewGroup wrap = h.wrap;
        View bar = h.bar;
        if (wrap != null && bar != null) {
            try {
                ViewParent p = wrap.getParent();
                if (p instanceof ViewGroup) {
                    ViewGroup parent = (ViewGroup) p;
                    int index = parent.indexOfChild(wrap);
                    wrap.removeView(bar);
                    parent.removeViewAt(index);
                    parent.addView(bar, index, wrap.getLayoutParams());
                }
            } catch (Throwable t) {
                Glass.warnOnce("wx-topbar-unwrap", "顶栏:还原原生失败 " + t);
            }
        }
        if (h.host != null) {
            try {
                h.host.release();
            } catch (Throwable ignored) {
            }
        }
        releaseStrip(h);
        h.wrap = null;
        h.host = null;
        h.bar = null;
        Glass.log("顶栏:玻璃已撤（" + why + "）");
    }

    // ------------------------------------------------------------------ 每拍

    private static void tick(Holder h) {
        Activity act = h.act;
        View bar = h.bar;
        WechatTopBarGlassHost host = h.host;
        if (act == null || bar == null || host == null) return;
        if (host.getBroken()) {
            detach(act, "玻璃层绘制异常");
            return;
        }
        if (!bar.isAttachedToWindow() || !bar.isShown()) return;

        long now = SystemClock.uptimeMillis();
        if (now - h.lastTickAt < TICK_MS) return;
        h.lastTickAt = now;

        // 1. 顶栏几何（窗口坐标，用来定采样条带）
        int[] loc = new int[2];
        bar.getLocationInWindow(loc);
        int w = bar.getWidth();
        int bh = bar.getHeight();
        if (w <= 0 || bh <= 0) return;
        boolean geomChanged = w != h.barW || bh != h.barH || loc[1] != h.barTop;
        h.barW = w;
        h.barH = bh;
        h.barTop = loc[1];

        // 2. 当前格 + 该格自己的滚动状态（切格不串）
        int tab = currentTab(bar);
        boolean scrolled = tab >= 0 && pageScrolled(act, tab);
        boolean stateChanged = tab != h.tab || scrolled != h.scrolled;
        h.tab = tab;
        h.scrolled = scrolled;

        // 3. 玻璃层：高度/深浅色/滚动状态
        if (geomChanged || host.getBarHeightPx() != bh) host.setBarHeightPx(bh);
        host.setDark(WxTheme.isDark(act));
        host.setScrolled(scrolled);
        host.setButtonRects(nativeButtons(bar, bh));

        // 4. 采样：只采顶栏下面那一条真实内容
        boolean wantSample = scrolled || stateChanged;
        if (wantSample && now - h.lastSampleAt >= (scrolled ? 32L : 120L)) {
            h.lastSampleAt = now;
            sample(h, bar);
        } else if (!scrolled && stateChanged) {
            // 回到顶部：模糊淡出，帧留着不用清。
        }

        String diag = "格=" + tab + " 滚动=" + scrolled
                + " 栏=" + w + "x" + bh + "@" + loc[1]
                + " 钮=" + (host.getButtonRects() == null ? 0 : host.getButtonRects().size());
        if (!diag.equals(h.lastDiag)) {
            h.lastDiag = diag;
            Glass.log("顶栏:" + diag);
        }
    }

    /** 当前格：顶栏标题文字 → 0/1/2；认不到（含「我的」）返回 -1，全停。 */
    private static int currentTab(View bar) {
        String title = findTitle(bar);
        if (title == null) return -1;
        for (int i = 0; i < TAB_TITLES.length; i++) {
            if (TAB_TITLES[i].equals(title.trim())) return i;
        }
        return -1;
    }

    private static String findTitle(View bar) {
        List<TextView> out = new ArrayList<>();
        collectText(bar, out, 0);
        for (TextView tv : out) {
            CharSequence cs = tv.getText();
            if (cs == null) continue;
            String s = cs.toString().trim();
            for (String t : TAB_TITLES) {
                if (t.equals(s)) return s;
            }
        }
        // 标题被宿主换成图片/自绘时退回 contentDescription。
        for (TextView tv : out) {
            CharSequence d = tv.getContentDescription();
            if (d == null) continue;
            String s = d.toString().trim();
            for (String t : TAB_TITLES) {
                if (t.equals(s)) return s;
            }
        }
        return null;
    }

    private static void collectText(View v, List<TextView> out, int depth) {
        if (depth > 8 || out.size() > 24) return;
        if (v instanceof TextView) out.add((TextView) v);
        if (!(v instanceof ViewGroup)) return;
        ViewGroup g = (ViewGroup) v;
        for (int i = 0; i < g.getChildCount(); i++) {
            collectText(g.getChildAt(i), out, depth + 1);
        }
    }

    /**
     * 该格内容滚没滚到顶栏下面。
     *
     * 只认**当前页**里的可滚动容器：先按 ViewPager 的当前子页取，取不到再按
     * 「可见且可向上滚」兜底。三个界面各判各的，切格不串状态。
     */
    private static boolean pageScrolled(Activity act, int tab) {
        View content = act.findViewById(android.R.id.content);
        if (content == null) return false;
        View page = currentPage(content);
        if (page != null) {
            Boolean r = anyScrolled(page, 0);
            if (r != null) return r;
        }
        // 兜底：整棵内容树里可见的滚动容器（只算屏幕上真的显示出来的）。
        Boolean r = anyScrolled(content, 0);
        return r != null && r;
    }

    /** 当前可见的 pager 子页。 */
    private static View currentPage(View content) {
        List<View> pagers = new ArrayList<>();
        collectPagers(content, pagers, 0);
        for (View p : pagers) {
            if (!(p instanceof ViewGroup)) continue;
            ViewGroup g = (ViewGroup) p;
            int sx = 0;
            try {
                sx = p.getScrollX();
            } catch (Throwable ignored) {
            }
            for (int i = 0; i < g.getChildCount(); i++) {
                View c = g.getChildAt(i);
                if (c.getLeft() == sx && c.getWidth() > 0 && c.isShown()) return c;
            }
        }
        return null;
    }

    private static void collectPagers(View v, List<View> out, int depth) {
        if (depth > 12 || out.size() > 4) return;
        String name = v.getClass().getName();
        if (name.contains("ViewPager")) out.add(v);
        if (!(v instanceof ViewGroup)) return;
        ViewGroup g = (ViewGroup) v;
        for (int i = 0; i < g.getChildCount(); i++) {
            collectPagers(g.getChildAt(i), out, depth + 1);
        }
    }

    /** 子树里有没有「已经往下滚过」的容器；null=子树里没有滚动容器。 */
    private static Boolean anyScrolled(View v, int depth) {
        if (depth > 16) return null;
        Boolean found = null;
        try {
            if (v.isShown() && v.getVisibility() == View.VISIBLE) {
                if (v.canScrollVertically(-1)) return true;
                // 有滚动能力但还没滚 = 明确的「在顶部」。
                if (v.canScrollVertically(1)) found = false;
            }
        } catch (Throwable ignored) {
        }
        if (!(v instanceof ViewGroup)) return found;
        ViewGroup g = (ViewGroup) v;
        for (int i = 0; i < g.getChildCount(); i++) {
            Boolean r = anyScrolled(g.getChildAt(i), depth + 1);
            if (r != null && r) return true;
            if (r != null) found = false;
        }
        return found;
    }

    /**
     * 原生顶栏右侧那几颗按键（搜索 / 加号）在**顶栏容器坐标系**里的矩形。
     *
     * 只认顶栏自己的后代、落在顶栏竖直范围里的可点图标；列表里的可点元素
     * 不会被算进来。玻璃钮就按这些矩形铺，位置跟着原生走，不新增也不挪。
     */
    private static List<Rect> nativeButtons(View bar, int barH) {
        List<Rect> out = new ArrayList<>();
        int[] barLoc = new int[2];
        bar.getLocationInWindow(barLoc);
        collectButtons(bar, out, 0, barH, barLoc);
        return out;
    }

    private static void collectButtons(View v, List<Rect> out, int depth, int barH, int[] barLoc) {
        if (depth > 10 || out.size() >= 4) return;
        if (isButtonLike(v) && v.getWidth() > 0 && v.getHeight() > 0) {
            int[] loc = new int[2];
            v.getLocationInWindow(loc);
            int top = loc[1] - barLoc[1];
            int left = loc[0] - barLoc[0];
            boolean inBar = top >= 0 && top + v.getHeight() <= barH + 1;
            if (inBar) {
                out.add(new Rect(left, top, left + v.getWidth(), top + v.getHeight()));
                return;
            }
        }
        if (!(v instanceof ViewGroup)) return;
        ViewGroup g = (ViewGroup) v;
        for (int i = 0; i < g.getChildCount(); i++) {
            collectButtons(g.getChildAt(i), out, depth + 1, barH, barLoc);
        }
    }

    private static boolean isButtonLike(View v) {
        try {
            if (!v.isClickable() || !v.isShown()) return false;
            String name = v.getClass().getName();
            if (name.contains("ImageView") || name.contains("ImageButton")) return true;
            CharSequence d = v.getContentDescription();
            return d != null && d.length() > 0;
        } catch (Throwable t) {
            return false;
        }
    }

    // ------------------------------------------------------------------ 采样

    /**
     * 抓顶栏下面那一条真实内容。
     *
     * 区域 = 顶栏下沿往下一个顶栏高（内容滚到顶栏下面的那截），4 倍降采样，
     * 只画这一条带，树外子节点靠 clip 剔除。
     */
    private static void sample(Holder h, View bar) {
        View content = h.content;
        WechatTopBarGlassHost host = h.host;
        if (content == null || host == null) return;
        int cw = content.getWidth();
        int ch = content.getHeight();
        if (cw < 16 || ch < 16 || !content.isShown()) return;

        int[] cLoc = new int[2];
        content.getLocationInWindow(cLoc);
        Rect region = new Rect(0, h.barTop + h.barH, cw, h.barTop + h.barH * 2);
        region.offset(-cLoc[0], -cLoc[1]);
        if (region.top >= ch) return;
        if (region.bottom > ch) region.bottom = ch;
        if (region.height() < 8) return;

        int sw = Math.max(8, region.width() / SAMPLE_DOWNSCALE);
        int sh = Math.max(8, region.height() / SAMPLE_DOWNSCALE);
        try {
            if (h.strip == null || h.strip.isRecycled()
                    || h.strip.getWidth() != sw || h.strip.getHeight() != sh) {
                releaseStrip(h);
                h.strip = Bitmap.createBitmap(sw, sh, Bitmap.Config.ARGB_8888);
                h.stripCanvas = new Canvas(h.strip);
            }
            Canvas c = h.stripCanvas;
            c.drawColor(0, PorterDuff.Mode.CLEAR);
            c.save();
            c.scale(sw / (float) region.width(), sh / (float) region.height());
            c.translate(-region.left, -region.top);
            c.clipRect(region);
            content.draw(c);
            c.restore();
            host.setStrip(h.strip);
        } catch (Throwable t) {
            Glass.warnOnce("wx-topbar-sample", "顶栏:采样失败（用上一帧） " + t);
        }
    }

    private static void releaseStrip(Holder h) {
        Bitmap b = h.strip;
        h.strip = null;
        h.stripCanvas = null;
        if (b != null && !b.isRecycled()) {
            try {
                b.recycle();
            } catch (Throwable ignored) {
            }
        }
    }

    // ------------------------------------------------------------------ 找顶栏

    /**
     * 找微信主界面的原生顶栏容器。
     *
     * 判据：顶栏里那张标题文字是「微信 / 通讯录 / 发现」（当前格），并且容器
     * 贴着状态栏、宽度满屏。找不到就不接，保持原生。
     */
    private static View findTopBar(Activity act) {
        View decor = act.getWindow() == null ? null : act.getWindow().getDecorView();
        if (!(decor instanceof ViewGroup)) return null;
        View content = act.findViewById(android.R.id.content);
        View root = content == null ? decor : content;
        List<View> hits = new ArrayList<>();
        findTitleHolder(root, hits, 0);
        if (hits.isEmpty()) return null;
        View best = null;
        int bestArea = 0;
        int screenW = act.getResources().getDisplayMetrics().widthPixels;
        for (View v : hits) {
            if (v.getWidth() < screenW * 0.9f || v.getHeight() <= 0) continue;
            if (v.getHeight() > act.getResources().getDisplayMetrics().heightPixels * 0.3f) continue;
            int area = v.getWidth() * v.getHeight();
            if (area > bestArea) {
                bestArea = area;
                best = v;
            }
        }
        return best;
    }

    /** 标题文字往上爬，取「满屏宽、矮」的那层当顶栏容器。 */
    private static void findTitleHolder(View v, List<View> out, int depth) {
        if (depth > 14 || out.size() > 8) return;
        if (v instanceof TextView) {
            CharSequence cs = ((TextView) v).getText();
            String s = cs == null ? "" : cs.toString().trim();
            boolean hit = false;
            for (String t : TAB_TITLES) {
                if (t.equals(s)) hit = true;
            }
            if (hit) {
                View p = v;
                for (int i = 0; i < 4 && p.getParent() instanceof View; i++) {
                    p = (View) p.getParent();
                    if (p.getWidth() > 0) out.add(p);
                }
            }
        }
        if (!(v instanceof ViewGroup)) return;
        ViewGroup g = (ViewGroup) v;
        for (int i = 0; i < g.getChildCount(); i++) {
            findTitleHolder(g.getChildAt(i), out, depth + 1);
        }
    }
}
