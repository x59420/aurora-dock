package com.aurora.dock.apps.wechat;

import android.app.Activity;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.FrameLayout;
import android.widget.ImageView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.WeakHashMap;
import com.aurora.dock.GlassCapsule;
import com.aurora.dock.Glass;
import com.aurora.dock.DockPrefs;

/**
 * 微信首页 / 通讯录 / 发现：右上角「搜索」和「＋」用一颗玻璃胶囊包起来。
 *
 * 做法：
 *   1. 只在三个主 tab 上找顶栏右上角那两颗原生图标（按几何 + ImageView 认，不认类名，
 *      微信换版本也照样认得出来）；
 *   2. 认到之后把它们自己的 alpha 压成 0，原位置一颗胶囊（{@link GlassCapsule} 那套材质）自己画；
 *   3. 胶囊里的两个字形是我们自己画的（放大镜 / 加号），手指落在左半边就是搜索、
 *      右半边就是＋，点击原样转发给原生那两颗 —— 交互还是微信自己那条链。
 *
 * 认不到就不动（不会出现「原生图标被压掉、胶囊又没出来」的空窗）。
 */
public final class WxTopGlass {

    private static final WeakHashMap<Activity, WxTopGlass> LIVE =
            new WeakHashMap<Activity, WxTopGlass>();
    /** 顶栏图标是宿主随时可能重建的，跟着 Dock 的轮询重新认一遍；别太勤，认一次要扫树。 */
    private static final long FIND_MS = 700L;

    private final Activity act;
    private final ViewGroup decor;
    private final Layer layer;

    private View search;
    private View plus;
    private float searchAlpha = 1f;
    private float plusAlpha = 1f;
    private long lastFind;
    private boolean hidden = true;
    /** 顶栏整块被弹层盖住时先收着，别让它飘在面板上面。 */
    private boolean suspended;

    private WxTopGlass(Activity act, ViewGroup decor, Layer layer) {
        this.act = act;
        this.decor = decor;
        this.layer = layer;
    }

    // ------------------------------------------------------------ 对外

    public static void sync(Activity act, View decorView, boolean want) {
        if (act == null || decorView == null) return;
        // 0.1.47：用户点名取消微信右上角的悬浮玻璃胶囊（搜索 / ＋）。
        // 这里整条停用：已经挂上的先摘掉，之后不再新建、不再重算几何。
        // 顶栏恢复微信原生，其它（底栏 Dock / 显隐判据）一行没动。
        release(act);
        return;
    }

    /**
     * 原来的实现（0.1.45 及以前）。停用保留，改回来只需要把上面的 return 去掉。
     */
    private static void syncInner(Activity act, View decorView, boolean want) {
        if (act == null || decorView == null) return;
        if (!(decorView instanceof ViewGroup)) return;
        final ViewGroup decor = (ViewGroup) decorView;
        try {
            WxTopGlass self;
            synchronized (LIVE) { self = LIVE.get(act); }
            if (!want) {
                if (self != null) self.hide();
                return;
            }
            if (self == null) {
                Layer layer = new Layer(act);
                self = new WxTopGlass(act, decor, layer);
                layer.owner = self;
                try {
                    decor.addView(layer, new FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT));
                } catch (Throwable t) {
                    Glass.warnOnce("wx-top-add", "顶栏胶囊挂不上 " + t);
                    return;
                }
                synchronized (LIVE) { LIVE.put(act, self); }
            }
            self.layer.postTick();
        } catch (Throwable t) {
            Glass.warnOnce("wx-top-sync", "顶栏胶囊同步失败 " + t);
        }
    }

    public static void release(Activity act) {
        if (act == null) return;
        WxTopGlass self;
        synchronized (LIVE) { self = LIVE.remove(act); }
        if (self != null) self.dispose();
    }

    /** 弹层出来的时候把胶囊先收起来（面板会盖到它）。 */
    public static void setSuspended(Activity act, boolean value) {
        if (act == null) return;
        WxTopGlass self;
        synchronized (LIVE) { self = LIVE.get(act); }
        if (self == null) return;
        self.suspended = value;
        if (value) self.hide();
        else self.layer.postTick();
    }

    // ------------------------------------------------------------ 内部

    private void dispose() {
        restore();
        try {
            ViewParent p = layer.getParent();
            if (p instanceof ViewGroup) ((ViewGroup) p).removeView(layer);
        } catch (Throwable ignored) {
        }
        try {
            layer.glass.release();
        } catch (Throwable ignored) {
        }
        hidden = true;
    }

    private void hide() {
        if (hidden) return;
        hidden = true;
        layer.setVisibility(View.GONE);
        restore();
    }

    private void show() {
        if (!hidden) return;
        hidden = false;
        layer.setVisibility(View.VISIBLE);
    }

    /** 把原生那两颗图标的透明度还回去。 */
    private void restore() {
        try {
            if (search != null) search.setAlpha(searchAlpha);
        } catch (Throwable ignored) {
        }
        try {
            if (plus != null) plus.setAlpha(plusAlpha);
        } catch (Throwable ignored) {
        }
        search = null;
        plus = null;
    }

    private boolean iconsAlive() {
        return search != null && plus != null
                && search.isAttachedToWindow() && plus.isAttachedToWindow()
                && search.isShown() && plus.isShown()
                && search.getAlpha() < 0.5f && plus.getAlpha() < 0.5f;
    }

    void tick() {
        try {
            if (suspended) {
                hide();
                return;
            }
            if (decor.getWidth() <= 0 || decor.getHeight() <= 0) return;
            long now = SystemClock.uptimeMillis();
            if (iconsAlive()) {
                // 宿主有时会把 alpha 自己写回来，每轮都压一遍。
                if (search.getAlpha() > 0.01f) search.setAlpha(0f);
                if (plus.getAlpha() > 0.01f) plus.setAlpha(0f);
                if (search.getAlpha() > 0.01f || plus.getAlpha() > 0.01f) { /* 压不住就认输 */ }
                return;
            }
            // 换了页面 / 顶栏重建：先把旧的还回去，重新认。
            restore();
            hide();
            if (now - lastFind < FIND_MS) return;
            lastFind = now;
            if (!attach(decor.getWidth(), decor.getHeight())) hide();
        } catch (Throwable t) {
            Glass.warnOnce("wx-top-tick", "顶栏胶囊刷新失败 " + t);
        }
    }

    /** 认两颗图标并建胶囊；成功返回 true。 */
    private boolean attach(int sw, int sh) {
        List<View> found = findIcons(decor, sw, sh);
        if (found.size() < 2) {
            if (DockPrefs.logEnabled(act)) {
                Glass.log("顶栏:这一页只认出 " + found.size() + " 颗图标，胶囊先不挂");
            }
            return false;
        }
        View a = found.get(0);
        View b = found.get(1);
        Rect ra = rect(a);
        Rect rb = rect(b);
        if (ra == null || rb == null) return false;
        // 左边那颗是搜索，右边那颗是＋；微信两版顺序都这样。
        if (ra.centerX() > rb.centerX()) {
            View t = a; a = b; b = t;
            Rect tr = ra; ra = rb; rb = tr;
        }
        search = a;
        plus = b;
        searchAlpha = a.getAlpha();
        plusAlpha = b.getAlpha();
        a.setAlpha(0f);
        b.setAlpha(0f);

        // 0.1.45：胶囊几何重算。上一版是「两颗图标各外扩 8dp / 5dp」，
        // 微信两版图标的间距不一样，套出来有时候太窄、有时候一头挤一头空。
        // 现在按「等高胶囊 + 均匀两格」定：高度取两颗图标的最大高度再补 8dp（最低 34dp），
        // 右沿对齐右边那颗图标再加 12dp，左沿按同等两格宽度往回退。
        float dn = getDensity();
        int minH = (int) (dn * 34f);
        int capTop = Math.min(ra.top, rb.top) - (int) (dn * 4f);
        int capBottom = Math.max(ra.bottom, rb.bottom) + (int) (dn * 4f);
        if (capBottom - capTop < minH) {
            int cy = (capTop + capBottom) / 2;
            capTop = cy - minH / 2;
            capBottom = cy + minH / 2;
        }
        int slot = Math.max((int) (dn * 44f),
                Math.max(rb.right - ra.left, (int) (dn * 40f)) / 2 + (int) (dn * 10f));
        int capRight = Math.min(sw - (int) (dn * 2f), rb.right + (int) (dn * 12f));
        int capLeft = capRight - slot * 2;
        Rect cap = new Rect(capLeft, capTop, capRight, capBottom);
        layer.apply(cap, ra, rb, com.aurora.dock.apps.wechat.WxTheme.isDark(act));
        show();
        Glass.log("顶栏:搜索 / ＋ 已包进玻璃胶囊 " + cap.width() + "x" + cap.height()
                + "（" + a.getClass().getSimpleName() + " + " + b.getClass().getSimpleName() + "）");
        return true;
    }

    private float getDensity() {
        return act.getResources().getDisplayMetrics().density;
    }

    private static Rect rect(View v) {
        try {
            int[] loc = new int[2];
            v.getLocationInWindow(loc);
            return new Rect(loc[0], loc[1], loc[0] + v.getWidth(), loc[1] + v.getHeight());
        } catch (Throwable t) {
            return null;
        }
    }

    /**
     * 顶栏右上角那两颗图标。
     *
     * 判据全是几何：在屏幕顶上那一小条里、靠右、方形、二十来 dp 的 ImageView。
     * 不认类名 —— 微信 8.0.8x 里这颗是 WeImageView，改版就换名字。
     */
    private static List<View> findIcons(ViewGroup root, int sw, int sh) {
        final int topLimit = (int) (sh * 0.17f);
        final int minSize = (int) (root.getResources().getDisplayMetrics().density * 12f);
        final int maxSize = (int) (root.getResources().getDisplayMetrics().density * 52f);
        final List<View> out = new ArrayList<View>();
        final java.util.ArrayDeque<View> q = new java.util.ArrayDeque<View>();
        q.add(root);
        int budget = 600;
        while (!q.isEmpty() && budget-- > 0) {
            View v = q.poll();
            if (v == null) continue;
            if (v instanceof Layer) continue;
            if (v.getVisibility() != View.VISIBLE || !v.isShown()) continue;
            Rect r = rect(v);
            if (r == null) continue;
            if (v instanceof ImageView
                    && r.width() >= minSize && r.height() >= minSize
                    && r.width() <= maxSize && r.height() <= maxSize
                    && r.top >= 0 && r.bottom <= topLimit
                    && r.left >= sw * 0.5f) {
                out.add(v);
            }
            if (v instanceof ViewGroup) {
                // 顶栏以上、底栏以下那一大坨内容树不用看：只往「上半屏」里找。
                if (r.top <= topLimit + 2) {
                    ViewGroup g = (ViewGroup) v;
                    for (int i = 0; i < g.getChildCount(); i++) q.add(g.getChildAt(i));
                }
            }
        }
        if (out.size() < 2) return out;
        Collections.sort(out, new Comparator<View>() {
            @Override
            public int compare(View x, View y) {
                Rect a = rect(x);
                Rect b = rect(y);
                int ax = a == null ? 0 : a.left;
                int bx = b == null ? 0 : b.left;
                return ax < bx ? 1 : (ax == bx ? 0 : -1);
            }
        });
        // 从最右往左取，跳过和已选中重叠的（同一颗图标外面还套着 ImageView 的情况）。
        List<View> picked = new ArrayList<View>();
        for (View v : out) {
            Rect r = rect(v);
            if (r == null) continue;
            boolean overlap = false;
            for (View got : picked) {
                Rect g = rect(got);
                if (g != null && Rect.intersects(g, r)) { overlap = true; break; }
            }
            if (overlap) continue;
            picked.add(v);
            if (picked.size() == 2) break;
        }
        return picked;
    }

    // ------------------------------------------------------------ 覆盖层

    /**
     * 整屏的透明层：里面一颗玻璃胶囊，胶囊外面一点也碰不到宿主的东西。
     *
     * 手指落在胶囊里才吃这一下（返回 true），落在外面直接放行（返回 false），
     * 所以整屏铺一层也不会挡到微信自己的交互。
     */
    public static final class Layer extends FrameLayout {

        final GlassCapsule glass;
        WxTopGlass owner;

        private final Paint glyph = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Rect capWin = new Rect();
        private final Rect searchWin = new Rect();
        private final Rect plusWin = new Rect();
        private final RectF capLocal = new RectF();
        private boolean dark;
        private float density = 2f;
        private int downIndex = -1;

        Layer(Activity act) {
            super(act);
            density = act.getResources().getDisplayMetrics().density;
            setWillNotDraw(true);
            setClipChildren(false);
            setBackgroundColor(Color.TRANSPARENT);
            glass = new GlassCapsule(act);
            glass.setActive(false);
            addView(glass, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        }

        void postTick() {
            post(new Runnable() {
                @Override
                public void run() {
                    if (owner != null) owner.tick();
                }
            });
        }

        void apply(Rect cap, Rect searchRect, Rect plusRect, boolean isDark) {
            capWin.set(cap);
            searchWin.set(searchRect);
            plusWin.set(plusRect);
            dark = isDark;
            glass.setDark(isDark);
            glass.setRegion(capWin);
            // 换页面时宿主的顶栏一整条都可能重画，胶囊挪位置要跟着 invalidate。
            post(new Runnable() {
                @Override
                public void run() {
                    glass.setRegion(capWin);
                    invalidate();
                }
            });
        }

        private float dp(float v) {
            return v * density;
        }

        @Override
        protected void dispatchDraw(Canvas canvas) {
            super.dispatchDraw(canvas);
            drawGlyphs(canvas);
        }

        private void drawGlyphs(Canvas canvas) {
            if (capWin.width() < 4) return;
            int[] self = new int[2];
            getLocationInWindow(self);
            capLocal.set(capWin.left - self[0], capWin.top - self[1],
                    capWin.right - self[0], capWin.bottom - self[1]);
            int color = dark ? 0xF2FFFFFF : 0xE61A1A1A;
            glyph.setStyle(Paint.Style.STROKE);
            glyph.setStrokeWidth(dp(1.9f));
            glyph.setStrokeCap(Paint.Cap.ROUND);
            glyph.setColor(color);

            // 两颗字形按胶囊均分摆（原生图标已经被压透明，位置由我们自己定），
            // 中间一条极淡的竖线，和 iOS 那颗「搜索 / ＋」双格胶囊一致。
            float sy = capLocal.centerY();
            float third = capWin.width() / 3f;
            float sx = capLocal.left + third;
            float px0 = capLocal.left + third * 2f;
            // 中间分隔线
            Paint thin = glyph;
            int oldColor = thin.getColor();
            float oldW = thin.getStrokeWidth();
            thin.setColor(dark ? 0x24FFFFFF : 0x1A000000);
            thin.setStrokeWidth(dp(1f));
            canvas.drawLine(capLocal.centerX(), capLocal.centerY() - capWin.height() * 0.26f,
                    capLocal.centerX(), capLocal.centerY() + capWin.height() * 0.26f, thin);
            thin.setColor(oldColor);
            thin.setStrokeWidth(oldW);
            // 放大镜
            if (searchWin.width() > 0) {
                float r = dp(4.6f);
                canvas.drawCircle(sx - dp(0.6f), sy - dp(0.6f), r, glyph);
                canvas.drawLine(sx + r * 0.72f, sy + r * 0.72f,
                        sx + dp(4.4f), sy + dp(4.4f), glyph);
            }
            // 加号
            float px = px0;
            float py = sy;
            if (plusWin.width() > 0) {
                float arm = dp(5.2f);
                canvas.drawLine(px - arm, py, px + arm, py, glyph);
                canvas.drawLine(px, py - arm, px, py + arm, glyph);
            }
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            int[] self = new int[2];
            getLocationInWindow(self);
            float x = event.getX() + self[0];
            float y = event.getY() + self[1];
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    if (!capWin.contains((int) x, (int) y)) {
                        downIndex = -1;
                        return false;
                    }
                    downIndex = x < capWin.centerX() ? 0 : 1;
                    setPressed(true);
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (downIndex < 0) return false;
                    setPressed(capWin.contains((int) x, (int) y));
                    return true;
                case MotionEvent.ACTION_UP:
                    if (downIndex < 0) return false;
                    int hit = capWin.contains((int) x, (int) y) ? downIndex : -1;
                    downIndex = -1;
                    setPressed(false);
                    if (hit == 0) fire(owner == null ? null : owner.search);
                    else if (hit == 1) fire(owner == null ? null : owner.plus);
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    downIndex = -1;
                    setPressed(false);
                    return true;
                default:
                    return downIndex >= 0;
            }
        }

        /** 转发点击：原生那两颗图标还是活的，只是被压成透明。 */
        private void fire(View v) {
            if (v == null) return;
            try {
                if (v.performClick()) return;
            } catch (Throwable ignored) {
            }
            try {
                ViewParent p = v.getParent();
                int guard = 0;
                while (p instanceof View && guard++ < 4) {
                    if (((View) p).performClick()) return;
                    p = ((View) p).getParent();
                }
            } catch (Throwable t) {
                Glass.warnOnce("wx-top-click", "顶栏转发点击失败 " + t);
            }
        }
    }
}
