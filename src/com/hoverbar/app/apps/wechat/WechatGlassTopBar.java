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
        /** 轮询是否在跑（和「视图已接上」分开：接上就要立刻起泵）。 */
        boolean running;
        /** 原生顶栏底色是否已被我们摘掉（玻璃要透出来必须摘）。 */
        boolean masked;
        final List<View> maskedViews = new ArrayList<>();
        /** 原生按键视图（按原生矩形铺玻璃钮时顺带记住，摘底色直接用）。 */
        final List<View> buttonViews = new ArrayList<>();
        final List<android.graphics.drawable.Drawable> maskedBgs = new ArrayList<>();
        long lastTickAt;
        long lastSampleAt;
        String lastDiag = "";
        /** 接管重试次数 / 上次重试时刻（首屏没布局完不能只试一次）。 */
        int attachTries;
        long lastAttachTryAt;
        /** 采样帧非透明像素占比（千分比，-1=还没采到）：采空了日志能看出来。 */
        int stripAlphaPermille = -1;
        /** 顶栏失效（被宿主重建/摘掉）连续拍数，够了就重接。 */
        int barDeadTicks;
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
            // 二级页/聊天页压上来：把**首页那层**收掉（不只是当前这页），
            // 不然玻璃会一直挂在看不见的首页上、还在空转轮询。
            for (Activity host : new ArrayList<>(HOLDERS.keySet())) {
                if (host != act) detach(host, "二级页压上来");
            }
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
            // 首屏还没布局完/标题还没出来：重试到接上为止（上限 25 次
            // 约 10 秒），不能只试一次就放弃 —— 以前只重试 320ms 一次，
            // 那一拍标题带未读数/顶栏没量出尺寸就永远没玻璃，
            // 还没有任何日志说明卡在哪一步。
            scheduleAttachRetry(h);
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

    private static void scheduleAttachRetry(final Holder h) {
        if (h.act == null || h.act.getWindow() == null) return;
        if (h.attachTries >= 25) {
            Glass.log("顶栏:重试 25 次仍接不上，保持原生（标题="
                    + findTitleAnywhere(h.act) + "）顶部区=" + dumpTopArea(h.act));
            return;
        }
        h.attachTries++;
        View decor = h.act.getWindow().getDecorView();
        decor.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (h.attached || h.act == null) return;
                if (!WxDockController.isHost(h.act)) return;
                if (attach(h.act, h)) {
                    start(h);
                } else {
                    scheduleAttachRetry(h);
                }
            }
        }, 400L);
    }

    /** 诊断用：当前屏上认到的主界面标题（认不到返回「无」）。 */
    private static String findTitleAnywhere(Activity act) {
        try {
            View bar = findTopBar(act);
            if (bar != null) {
                String t = findTitle(bar);
                return t == null ? "栏在标题无" : t;
            }
        } catch (Throwable ignored) {
        }
        return "无";
    }

    private static void start(Holder h) {
        if (h.running) return;
        h.running = true;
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
        host.setOnBroken(new kotlin.jvm.functions.Function2<String, Throwable, kotlin.Unit>() {
            @Override
            public kotlin.Unit invoke(String where, Throwable t) {
                Glass.warnOnce("wx-topbar-broken",
                        "顶栏:玻璃层出错 " + where + ": " + t);
                return kotlin.Unit.INSTANCE;
            }
        });

        // 原样把顶栏包起来：布局参数照搬给壳，原生容器一像素都不动。
        ViewGroup.LayoutParams lp = bar.getLayoutParams();
        int index = p.indexOfChild(bar);
        try {
            p.removeViewAt(index);
            FrameLayout wrap = new FrameLayout(act);
            wrap.setClipChildren(false);
            wrap.setClipToPadding(false);
            wrap.setLayoutParams(lp);
            // owner 挂到壳上再进树（2026-12-22 真机 03:12:42 实证：
            // ViewTreeLifecycleOwner not found from DecorView[LauncherUI]，
            // 玻璃整层挂不上）。壳是我们自己的，挂它不碰微信的 DecorView。
            host.installOwners(wrap);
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
            h.masked = false;
            h.buttonViews.clear();
            h.attached = true;
            h.attachTries = 0;
            Glass.log("顶栏:玻璃已接上（" + bar.getClass().getSimpleName()
                    + " " + bar.getWidth() + "x" + bar.getHeight()
                    + " recomposer=" + host.getRecomposerAttached()
                    + " 标题=" + findTitle(bar) + "）");
            return true;
        } catch (Throwable t) {
            // 包壳中途失败：原生顶栏可能已经被摘下来，必须原地还回去，
            // 否则微信主界面直接少一条标题栏（比不接玻璃严重得多）。
            try {
                if (bar.getParent() == null) p.addView(bar, Math.min(index, p.getChildCount()), lp);
            } catch (Throwable ignored) {
            }
            Glass.warnOnce("wx-topbar-wrap", "顶栏:包壳失败，保持原生 " + t);
            return false;
        }
    }

    private static void detach(Activity act, String why) {
        Holder h = HOLDERS.get(act);
        if (h == null) return;
        h.attached = false;
        h.running = false;
        View decor = act == null || act.getWindow() == null ? null
                : act.getWindow().getDecorView();
        if (decor != null) decor.removeCallbacks(h.ticker);
        // 先还原原生底色，再拆玻璃：不然玻璃撤了原生还是透明的，整条顶栏就没了。
        applyBandMask(h, false);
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
                    try {
                        parent.addView(bar, index, wrap.getLayoutParams());
                    } catch (Throwable t2) {
                        // 布局参数不被接受也要把原生栏挂回去（位置差一点好过没有）。
                        parent.addView(bar, Math.min(index, parent.getChildCount()));
                    }
                }
            } catch (Throwable t) {
                Glass.warnOnce("wx-topbar-unwrap", "顶栏:还原原生失败 " + t);
            }
        }
        if (h.host != null) {
            try {
                // 先断开位图引用再回收：Compose 可能还有一帧没画完，直接
                // recycle 会撞「trying to use a recycled bitmap」。
                h.host.setStrip((android.graphics.Bitmap) null);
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

    /**
     * 摘 / 还原原生顶栏那一条底色。
     *
     * 玻璃层在原生顶栏**下面**（这样标题和图标画在玻璃上面、点击还是原生的），
     * 所以原生底色留着就把玻璃整条挡住 —— 那不是「没效果」，是根本看不见。
     * 滚动到顶栏下面时把底色摘掉（玻璃透出来），回到顶部原样还回去。
     *
     * 只摘三样：顶栏容器自己的背景、整条宽且没文字的底色子层、原生按键自己的
     * 背景（按键要「变玻璃」，原生圆底得让位，图标还在）。原值全部记账，
     * 切走/关模块/异常时逐个还回去。
     */
    private static void applyBandMask(Holder h, boolean active) {
        if (h.bar == null) return;
        // 滚动中每拍复核（不再只在边沿摘一次）：微信滚动/切格时会把
        // 顶栏和按键背景刷回来，只摘一次的话底色回来就整条挡住玻璃，
        // 看着就是「翻动没模糊」。maskView 幂等：已摘的不重复记账，
        // 被宿主刷回新背景的更新记账后当场再摘。
        boolean edge = active != h.masked;
        h.masked = active;
        try {
            if (active) {
                if (edge) {
                    h.maskedViews.clear();
                    h.maskedBgs.clear();
                }
                maskView(h, h.bar);
                maskBandChildren(h, h.bar, h.bar.getWidth(), 0);
                for (View v : h.buttonViews) maskView(h, v);
                // 日志20:55摘底恒0：栏自身/整宽子层/按键背景全是null，
                // 原生底色在别处（祖先顶条容器或非整宽覆盖层）。
                // 祖先只摘「顶条量级」的（高<=栏高+状态栏），整页容器
                // 背景是页面底色不碰；壳是我们自己的跳过。
                ViewParent up = h.wrap == null ? null : h.wrap.getParent();
                int hops = 0;
                while (up instanceof ViewGroup && hops++ < 4) {
                    ViewGroup g = (ViewGroup) up;
                    if (g.getHeight() > 0 && g.getHeight() <= h.barH * 2) {
                        maskView(h, g);
                    }
                    up = g.getParent();
                }
                if (edge) {
                    Glass.log("顶栏:原生底色已摘 " + h.maskedViews.size()
                            + " 层 背景链=" + dumpBgChain(h));
                }
            } else if (edge) {
                for (int i = 0; i < h.maskedViews.size(); i++) {
                    try {
                        h.maskedViews.get(i).setBackground(h.maskedBgs.get(i));
                    } catch (Throwable ignored) {
                    }
                }
                h.maskedViews.clear();
                h.maskedBgs.clear();
            }
        } catch (Throwable t) {
            Glass.warnOnce("wx-topbar-mask", "顶栏:摘底色失败 " + t);
        }
    }

    private static void maskView(Holder h, View v) {
        try {
            android.graphics.drawable.Drawable bg = v.getBackground();
            if (bg == null) return;
            int idx = h.maskedViews.indexOf(v);
            if (idx >= 0) {
                // 宿主刷回了新背景：记账更新成新值（回顶还原的是它
                // 当前的原生底色，不是旧账），当场再摘。
                h.maskedBgs.set(idx, bg);
            } else {
                h.maskedViews.add(v);
                h.maskedBgs.add(bg);
            }
            v.setBackground(null);
        } catch (Throwable ignored) {
        }
    }

    /** 覆盖顶栏大半面积、没有文字内容的底色子层（状态栏填充/底色带）。
     *  旧门槛整宽98%+高<=栏高，日志摘底恒0：放宽到宽>=50%、高>=
     *  栏高一半（底色层常带状态栏高、或只盖标题行那截）。带文字的
     *  不摘（标题/未读数），按键图标层由 buttonViews 单独摘。 */
    private static void maskBandChildren(Holder h, View v, int barW, int depth) {
        if (depth > 6 || !(v instanceof ViewGroup)) return;
        ViewGroup g = (ViewGroup) v;
        for (int i = 0; i < g.getChildCount(); i++) {
            View c = g.getChildAt(i);
            if (c.getWidth() >= barW * 0.5f && c.getHeight() >= h.barH / 2
                    && !(c instanceof TextView)
                    && !h.buttonViews.contains(c)) {
                maskView(h, c);
            }
            maskBandChildren(h, c, barW, depth + 1);
        }
    }

    /** 诊断：栏/祖先/大子层的背景有无，摘底=0时判底色到底在哪层。 */
    private static String dumpBgChain(Holder h) {
        StringBuilder sb = new StringBuilder();
        try {
            sb.append("栏=").append(h.bar.getBackground() == null ? "无" : "有");
            ViewParent up = h.wrap == null ? null : h.wrap.getParent();
            int hops = 0;
            while (up instanceof ViewGroup && hops++ < 4) {
                ViewGroup g = (ViewGroup) up;
                sb.append(" 祖").append(hops).append('=')
                        .append(g.getClass().getSimpleName())
                        .append(g.getWidth()).append('x').append(g.getHeight())
                        .append(g.getBackground() == null ? "/无bg" : "/有bg");
                up = g.getParent();
            }
            if (h.bar instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) h.bar;
                for (int i = 0; i < g.getChildCount() && i < 8; i++) {
                    View c = g.getChildAt(i);
                    sb.append(" 子").append(i).append('=')
                            .append(c.getClass().getSimpleName())
                            .append(c.getWidth()).append('x').append(c.getHeight())
                            .append(c.getBackground() == null ? "/无bg" : "/有bg");
                }
            }
        } catch (Throwable ignored) {
        }
        return sb.toString();
    }

    // ------------------------------------------------------------------ 判据

    /**
     * 标题归一：微信标题带未读数时是「微信(3)/微信（3）」，精确相等
     * 认不到 —— 接管找不到顶栏、当前格恒 -1、滚动判定永不激活，
     * 玻璃整层等于没装。剥掉尾部括号计数再比。
     */
    private static String normalizeTitle(String s) {
        if (s == null) return null;
        String t = s.trim();
        int cut = t.length();
        for (int i = 0; i < t.length(); i++) {
            char c = t.charAt(i);
            if (c == '(' || c == '（') {
                cut = i;
                break;
            }
        }
        return t.substring(0, cut).trim();
    }

    private static boolean isTabTitle(String s) {
        String t = normalizeTitle(s);
        if (t == null) return false;
        for (String want : TAB_TITLES) {
            if (want.equals(t)) return true;
        }
        return false;
    }

    /** 当前格：顶栏标题文字 → 0/1/2；认不到（含「我的」）返回 -1，全停。 */
    private static int currentTab(View bar) {
        String title = normalizeTitle(findTitle(bar));
        if (title == null) return -1;
        for (int i = 0; i < TAB_TITLES.length; i++) {
            if (TAB_TITLES[i].equals(title)) return i;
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
            if (isTabTitle(s)) return s;
        }
        // 标题被宿主换成图片/自绘时退回 contentDescription。
        for (TextView tv : out) {
            CharSequence d = tv.getContentDescription();
            if (d == null) continue;
            String s = d.toString().trim();
            if (isTabTitle(s)) return s;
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
            // 必须真的落在屏幕上：ViewPager 的离屏页组件 isShown 也是 true，
            // 只按 isShown 判会把隔壁格「已经滚过」的状态串到当前格 ——
            // 用户特意说过三个界面各判各的、切格不串状态，所以这里用
            // 全局可见矩形当硬门槛（离屏页被 pager 裁掉，拿不到可见矩形）。
            Rect vis = new Rect();
            boolean onScreen = v.isShown()
                    && v.getVisibility() == View.VISIBLE
                    && v.getGlobalVisibleRect(vis)
                    && !vis.isEmpty();
            if (onScreen) {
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
    private static List<Rect> nativeButtons(View bar, int barH, List<View> views) {
        List<Rect> out = new ArrayList<>();
        views.clear();
        int[] barLoc = new int[2];
        bar.getLocationInWindow(barLoc);
        collectButtons(bar, out, views, 0, barH, barLoc);
        return out;
    }

    private static void collectButtons(View v, List<Rect> out, List<View> views,
                                       int depth, int barH, int[] barLoc) {
        if (depth > 10 || out.size() >= 4) return;
        if (isButtonLike(v) && v.getWidth() > 0 && v.getHeight() > 0) {
            int[] loc = new int[2];
            v.getLocationInWindow(loc);
            int top = loc[1] - barLoc[1];
            int left = loc[0] - barLoc[0];
            boolean inBar = top >= 0 && top + v.getHeight() <= barH + 1;
            if (inBar) {
                out.add(new Rect(left, top, left + v.getWidth(), top + v.getHeight()));
                views.add(v);
                return;
            }
        }
        if (!(v instanceof ViewGroup)) return;
        ViewGroup g = (ViewGroup) v;
        for (int i = 0; i < g.getChildCount(); i++) {
            collectButtons(g.getChildAt(i), out, views, depth + 1, barH, barLoc);
        }
    }

    private static boolean isButtonLike(View v) {
        try {
            if (!v.isClickable() || !v.isShown()) return false;
            String name = v.getClass().getName();
            if (name.contains("ImageView") || name.contains("ImageButton")) return true;
            CharSequence d = v.getContentDescription();
            if (d != null && d.length() > 0) return true;
            // 微信顶栏按键常是可点容器包一颗不可点图标：只认图标本身
            // 会一颗都认不到、玻璃钮永不出现。容器里有图标后代就算，
            // 矩形用容器（原生触摸区），位置仍是原生的。
            return v instanceof ViewGroup && hasImageDescendant(v, 0);
        } catch (Throwable t) {
            return false;
        }
    }

    private static boolean hasImageDescendant(View v, int depth) {
        if (depth > 3 || !(v instanceof ViewGroup)) return false;
        ViewGroup g = (ViewGroup) v;
        for (int i = 0; i < g.getChildCount(); i++) {
            View c = g.getChildAt(i);
            String name = c.getClass().getName();
            if (name.contains("ImageView") || name.contains("ImageButton")) {
                return true;
            }
            if (hasImageDescendant(c, depth + 1)) return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ 每拍

    private static void tick(Holder h) {
        Activity act = h.act;
        View bar = h.bar;
        WechatTopBarGlassHost host = h.host;
        if (act == null || bar == null || host == null) return;
        if (host.getBroken()) {
            Glass.log("顶栏:玻璃层出错撤下（" + host.getBrokenReason() + "）");
            detach(act, "玻璃层绘制异常");
            scheduleAttachRetry(h);
            return;
        }
        if (!bar.isAttachedToWindow()) {
            // 宿主重建/换掉顶栏（切格、主题切换）：旧栏真的从窗口摘了才失效重接，
            // 以前这里直接 return，玻璃挂在死栏上再也不回来。
            if (++h.barDeadTicks >= 8) {
                h.barDeadTicks = 0;
                Glass.log("顶栏:原生顶栏已失效（attached=false shown="
                        + bar.isShown() + "），重接");
                detach(act, "顶栏失效重接");
                scheduleAttachRetry(h);
            }
            return;
        }
        if (!bar.isShown()) {
            // 真机日志 23:06:11-23:11:19 实证：bar 还挂在窗口上（attached=true）
            // 只是暂时不可见（shown=false）时，旧写法 8 拍后也当「顶栏失效」
            // 整段拆壳重接，接上立刻又判失效 —— 每 5 秒一次
            // 「玻璃已接上 → 原生顶栏已失效 → 玻璃已撤」死循环，玻璃和
            // 按钮一阵一阵地没。这里只把玻璃层藏起来：壳和原生顶栏
            // 一个像素都不动，等它重新 shown 直接接着用。
            h.barDeadTicks = 0;
            if (host.getVisibility() != View.INVISIBLE) {
                host.setVisibility(View.INVISIBLE);
                Glass.log("顶栏:原生顶栏暂不可见，玻璃先隐藏（不拆壳）");
            }
            return;
        }
        if (host.getVisibility() != View.VISIBLE) {
            host.setVisibility(View.VISIBLE);
            Glass.log("顶栏:原生顶栏恢复可见，玻璃接回");
        }
        h.barDeadTicks = 0;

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

        // 3. 玻璃层：高度/深浅色/滚动状态 + 摘原生底色（不摘整条挡住玻璃）
        if (geomChanged || host.getBarHeightPx() != bh) host.setBarHeightPx(bh);
        host.setDark(WxTheme.isDark(act));
        host.setScrolled(scrolled);
        host.setButtonRects(nativeButtons(bar, bh, h.buttonViews));
        applyBandMask(h, scrolled);

        // 4. 采样：只采顶栏下面那一条真实内容
        if ((scrolled || stateChanged)
                && now - h.lastSampleAt >= (scrolled ? 32L : 120L)) {
            h.lastSampleAt = now;
            sample(h, bar);
        }

        String diag = "格=" + tab + " 滚动=" + scrolled
                + " 栏=" + w + "x" + bh + "@" + loc[1]
                + " 钮=" + (host.getButtonRects() == null ? 0 : host.getButtonRects().size())
                + " 摘底=" + h.maskedViews.size()
                + " 采样alpha=" + h.stripAlphaPermille + "/1000"
                + " recomposer=" + host.getRecomposerAttached();
        if (!diag.equals(h.lastDiag)) {
            h.lastDiag = diag;
            // 采样调用计数每拍在涨，放在比较串里会让 diag 每拍都「变了」→
            // 真机日志 23:05 每秒好几行顶栏诊断。状态真变了才打，计数随行附上。
            Glass.log("顶栏:" + diag
                    + " 采样调用=" + host.getBackdropDraws()
                    + "/" + host.getBackdropLayerBlocks());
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
            // clipRect 受当前矩阵变换：必须在 scale/translate 之前按
            // 位图坐标裁。旧写法变换后再 clipRect(0,0,w,h)，裁剪区被
            // 平移 -region.top 又缩放，整条落到画布上方外——日志
            // 20:55 采样alpha恒0、栏被顶到负坐标时才非0，就是它。
            c.clipRect(0, 0, sw, sh);
            c.scale(sw / (float) region.width(), sh / (float) region.height());
            c.translate(-region.left, -region.top);
            content.draw(c);
            c.restore();
            // 采样是不是空的当场量：软件画布画不出硬件层时整条透明，
            // 模糊源是空的、玻璃看着就没生效。占比进诊断日志。
            try {
                int total = 0;
                int opaque = 0;
                for (int y = 0; y < sh; y += 4) {
                    for (int x = 0; x < sw; x += 8) {
                        total++;
                        if ((h.strip.getPixel(x, y) >>> 24) > 16) opaque++;
                    }
                }
                h.stripAlphaPermille = total == 0 ? -1 : opaque * 1000 / total;
            } catch (Throwable ignored) {
            }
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
        int screenW = act.getResources().getDisplayMetrics().widthPixels;
        int screenH = act.getResources().getDisplayMetrics().heightPixels;
        List<View> hits = new ArrayList<>();
        findTitleHolder(root, hits, 0, screenW);
        if (hits.isEmpty()) return null;
        View best = null;
        int bestArea = 0;
        for (View v : hits) {
            if (v.getWidth() < screenW * 0.9f || v.getHeight() <= 0) continue;
            if (v.getHeight() > screenH * 0.3f) continue;
            // 必须在屏幕最上面那一条：聊天列表里有人叫「微信」时，那一行
            // 也是满屏宽的，只按宽高筛会认错成顶栏（认错就把列表那一行
            // 包起来、摘掉它的底色）。真正的顶栏一定贴着状态栏。
            int[] loc = new int[2];
            v.getLocationInWindow(loc);
            if (loc[1] > screenH * 0.2f) continue;
            int area = v.getWidth() * v.getHeight();
            if (area > bestArea) {
                bestArea = area;
                best = v;
            }
        }
        return best;
    }


    /** 诊断：屏幕顶部 20% 内的文字/语义/类名清单，判标题到底长什么样。 */
    private static String dumpTopArea(Activity act) {
        try {
            View content = act.findViewById(android.R.id.content);
            if (content == null) return "无content";
            int screenH = act.getResources().getDisplayMetrics().heightPixels;
            StringBuilder sb = new StringBuilder();
            dumpTop(content, sb, 0, screenH);
            return sb.length() == 0 ? "空" : sb.toString();
        } catch (Throwable t) {
            return "异常" + t.getClass().getSimpleName();
        }
    }

    private static void dumpTop(View v, StringBuilder sb, int depth, int screenH) {
        if (depth > 24 || sb.length() > 700) return;
        int[] loc = new int[2];
        v.getLocationInWindow(loc);
        if (loc[1] < screenH * 0.2f && v.getWidth() > 0 && v.getHeight() > 0) {
            String text = null;
            if (v instanceof TextView) {
                CharSequence cs = ((TextView) v).getText();
                if (cs != null && cs.length() > 0) text = cs.toString();
            }
            CharSequence cd = v.getContentDescription();
            if (text != null || (cd != null && cd.length() > 0)) {
                sb.append(' ').append(v.getClass().getSimpleName())
                        .append('[').append(text == null ? "" : text)
                        .append('|').append(cd == null ? "" : cd).append(']')
                        .append(v.getWidth()).append('x').append(v.getHeight())
                        .append('@').append(loc[1]);
            }
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                dumpTop(g.getChildAt(i), sb, depth + 1, screenH);
            }
        }
    }

    /** 标题文字往上爬，取「第一层满屏宽」的祖先当顶栏容器。 */
    private static void findTitleHolder(View v, List<View> out, int depth, int screenW) {
        if (depth > 24 || out.size() > 8) return;
        // 标题可能是自绘 View（非 TextView），只带 contentDescription：
        // 日志14:04重试25次标题=无，TextView 路整条漏掉。
        if (!(v instanceof TextView) && v.getContentDescription() != null
                && isTabTitle(v.getContentDescription().toString().trim())) {
            View p = v;
            for (int i = 0; i < 10 && p.getParent() instanceof View; i++) {
                p = (View) p.getParent();
                if (p.getWidth() >= screenW * 0.9f) {
                    out.add(p);
                    break;
                }
            }
        }
        if (v instanceof TextView) {
            CharSequence cs = ((TextView) v).getText();
            String s = cs == null ? "" : cs.toString().trim();
            boolean hit = isTabTitle(s);
            if (!hit) {
                CharSequence d = ((TextView) v).getContentDescription();
                String ds = d == null ? "" : d.toString().trim();
                hit = isTabTitle(ds);
            }
            if (hit) {
                View p = v;
                for (int i = 0; i < 10 && p.getParent() instanceof View; i++) {
                    p = (View) p.getParent();
                    // 第一层满屏宽的祖先就是顶栏容器：标题行/图标行的共同父级。
                    // 再往上会吃到页面根（整页高），往下只包住标题行、图标落在
                    // 玻璃外面（按键就变不了玻璃）。
                    if (p.getWidth() >= screenW * 0.9f) {
                        out.add(p);
                        break;
                    }
                }
            }
        }
        if (!(v instanceof ViewGroup)) return;
        ViewGroup g = (ViewGroup) v;
        for (int i = 0; i < g.getChildCount(); i++) {
            findTitleHolder(g.getChildAt(i), out, depth + 1, screenW);
        }
    }
}
