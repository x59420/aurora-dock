package com.hoverbar.app;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.PathInterpolator;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import java.lang.reflect.Method;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * 留原生栏的玻璃 Dock（2026-12-25 干净重写核心）。
 *
 * <p>做法照贴吧插件那条路：原生底栏不藏、不摘。只做三件事——
 * ① 清掉原生栏自己的实色底（背景写入钩子拦住宿主写回）；
 * ② 把原生栏整体上移悬浮、左右内缩聚拢（translation + padding，原生布局槽不动）；
 * ③ 在原生栏正下方垫一块玻璃面板 + 选中水滴，位置跟原生栏和选中格对齐。
 *
 * <p>于是图标、文字、角标、选中动画、点击、显隐全部是原生自己的：
 * 本类不画图标、不解析角标、不猜页面、不扫描视图树、不轮询。
 * 显隐跟随原生是结构性的——玻璃面板是原生栏的兄弟节点，
 * 原生栏 setVisibility / alpha / translation 怎么变，面板同帧同步；
 * 原生栏被摘下窗口，面板一起摘。
 *
 * <p>宿主差异只在 {@link Spec}：锚点类名/资源 id、聚拢量、视频收起与否。
 * 判据在各家 apps/&lt;app&gt;/ 规格里，本类不认任何一家。
 */
public final class NativeBarDock {

    private NativeBarDock() {}

    /** 一家的规格：锚点 + 几何 + 视频收起。 */
    public interface Spec {
        String pkg();
        String label();
        /** 原生底栏类名（完全相等，或以 "."+该名结尾）。 */
        String anchorClass();
        /** 资源 id 名；null = 只认类名。 */
        String anchorId();
        /** 左右各聚拢多少 dp（图标往中间收）。 */
        int clusterDp();
        /** 整体上移多少 dp 悬浮。 */
        int liftDp();
        /** 原生栏隐藏时收成圆（全屏视频区）还是跟着隐藏。 */
        boolean collapseOnHide();
        /** 锚点类名太通用时的附加校验（只看底栏自己的直接子格）。 */
        default boolean validate(ViewGroup bar) { return true; }
        /** 视频收起格下标；-1 = 不收起。原生栏隐藏且选中正是这格才收成圆。 */
        default int collapseTab() { return -1; }
        default String category() { return "工具"; }
        default String shortName() { return "?"; }
        default String desc() { return ""; }
        default String sortKey() { return label(); }
        default int accent() { return 0; }
    }

    private static volatile Spec spec;
    private static volatile boolean installed;

    /** 已改造的原生栏（背景写入钩子的登记表）。 */
    private static final Set<View> TRANSFORMED =
            Collections.newSetFromMap(new WeakHashMap<View, Boolean>());
    private static final java.util.Map<View, Holder> HOLDERS =
            Collections.synchronizedMap(new WeakHashMap<View, Holder>());

    private static final class Holder {
        View bar;
        Panel panel;
        ViewGroup parent;
        int origPadL, origPadR, origPadT, origPadB;
        float origTransY;
        float hostAlpha = 1f;
        Drawable origBg;
        /** 收圆目标态与进度（0=整条，1=左下角圆；过冲时可略超 1）。 */
        boolean collapsed;
        float collapseProgress;
        ValueAnimator collapseAnimator;
        /** 宿主自己给的显隐；手动点圆展开/上滑收起不改它，宿主下一次显隐为准。 */
        boolean hostVisible = true;
        boolean manualExpanded;
        boolean manualCollapsed;
        boolean applyingVisibility;
        Bitmap collapseIcon;
        float collapseIconCx, collapseIconCy, collapseIconW, collapseIconH;
        int lastBarLeft, lastBarTop, lastBarWidth, lastBarHeight;
        float touchDownY = -1f;
        boolean touchCollapseFired;
        final RectF droplet = new RectF();
        final RectF dropletTarget = new RectF();
        boolean dropletInit;
    }

    /**
     * 玻璃面板：画玻璃胶囊 + 选中水滴；收圆时同一进度驱动整条缩到左下角圆。
     * 动画口径沿用旧 Dock：收起 340ms、展开 300ms、轻微过冲；宽度/高度/圆角/
     * 水滴淡出/选中图标滑入圆心/原生栏淡出全部同一进度，不各自动。
     */
    private static final class Panel extends View {
        Holder h;
        final Paint glass = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint drop = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint iconPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);

        Panel(Context c) {
            super(c);
            setClickable(false);
            glass.setStyle(Paint.Style.FILL);
            edge.setStyle(Paint.Style.STROKE);
            drop.setStyle(Paint.Style.FILL);
        }

        /** 当前形态矩形：整条 (0,0,W,H) → 左下角 50dp 圆（底边锚定）。 */
        RectF morphRect() {
            float d = getResources().getDisplayMetrics().density;
            float p = h == null ? 0f : clamp(h.collapseProgress, -0.05f, 1.08f);
            float diameter = Math.min(50f * d, getHeight());
            float right = lerp(getWidth(), diameter, p);
            float top = lerp(0f, getHeight() - diameter, p);
            return new RectF(0f, top, Math.max(diameter * 0.8f, right), getHeight());
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            Holder hh = h;
            if (hh == null || hh.collapseProgress <= 0.5f) return false;
            RectF circle = morphRect();
            float cx = circle.centerX();
            float cy = circle.centerY();
            float r = Math.max(circle.width(), circle.height()) / 2f + 8f
                    * getResources().getDisplayMetrics().density;
            float dx = e.getX() - cx;
            float dy = e.getY() - cy;
            if (dx * dx + dy * dy > r * r) return false; // 圆外穿透回页面
            if (e.getAction() == MotionEvent.ACTION_UP) {
                expandFromCircle(hh);
                performClick();
            }
            return true;
        }

        @Override public boolean performClick() {
            super.performClick();
            return true;
        }

        @Override protected void onDraw(Canvas canvas) {
            Holder hh = h;
            if (hh == null || getWidth() <= 0 || getHeight() <= 0) return;
            float d = getResources().getDisplayMetrics().density;
            boolean dark = (getResources().getConfiguration().uiMode
                    & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                    == android.content.res.Configuration.UI_MODE_NIGHT_YES;
            float p = clamp(hh.collapseProgress, 0f, 1f);
            RectF rect = morphRect();
            float radius = rect.height() / 2f;
            int glassAlpha = Math.round(lerp(0x99, 0xB0, p));
            glass.setColor((glassAlpha << 24) | (dark ? 0x2A2A2E : 0xFFFFFF));
            canvas.drawRoundRect(rect, radius, radius, glass);
            // 选中水滴：跟原生选中格对齐；收圆前半程淡出。
            float dropletAlpha = clamp(1f - p * 2f, 0f, 1f);
            if (dropletAlpha > 0f && hh.dropletInit && !hh.droplet.isEmpty()) {
                int a = Math.round((dark ? 0x33 : 0x1A) * dropletAlpha);
                drop.setColor((a << 24) | (dark ? 0xFFFFFF : 0x000000));
                float dr = hh.droplet.height() / 2f;
                canvas.drawRoundRect(hh.droplet, dr, dr, drop);
            }
            edge.setColor(dark ? 0x40FFFFFF : 0x30000000);
            edge.setStrokeWidth(d);
            RectF inset = new RectF(rect.left + d / 2f, rect.top + d / 2f,
                    rect.right - d / 2f, rect.bottom - d / 2f);
            canvas.drawRoundRect(inset, radius, radius, edge);
            // 选中图标快照（捕获原生格，不是自绘）：从选中格滑到圆心并收到 24dp。
            if (p > 0f && hh.collapseIcon != null && !hh.collapseIcon.isRecycled()) {
                float cx = lerp(hh.collapseIconCx, rect.centerX(), p);
                float cy = lerp(hh.collapseIconCy, rect.centerY(), p);
                float targetH = 24f * d;
                float iconH = lerp(Math.max(hh.collapseIconH, targetH), targetH, p);
                float ratio = hh.collapseIconH > 0f
                        ? hh.collapseIconW / hh.collapseIconH : 1f;
                float iconW = iconH * ratio;
                iconPaint.setAlpha(Math.round(255f * clamp(p * 1.6f, 0f, 1f)));
                canvas.drawBitmap(hh.collapseIcon, null,
                        new RectF(cx - iconW / 2f, cy - iconH / 2f,
                                cx + iconW / 2f, cy + iconH / 2f),
                        iconPaint);
                iconPaint.setAlpha(255);
            }
        }
    }

    private static float clamp(float v, float min, float max) {
        return Math.max(min, Math.min(max, v));
    }

    private static float lerp(float from, float to, float p) {
        return from + (to - from) * p;
    }

    // ------------------------------------------------------------------ install

    public static synchronized void install(String pkg, ClassLoader cl, Spec s) {
        if (s == null || !s.pkg().equals(pkg)) return;
        spec = s;
        Reload.register(() -> {
            for (Holder h : HOLDERS.values()) {
                if (h == null) continue;
                try {
                    if (h.panel != null && h.panel.getParent() instanceof ViewGroup) {
                        ((ViewGroup) h.panel.getParent()).removeView(h.panel);
                    }
                } catch (Throwable ignored) {}
                restore(h);
            }
            HOLDERS.clear();
        });
        BgWriteHook.install(cl, v -> {
            synchronized (TRANSFORMED) { return TRANSFORMED.contains(v); }
        });
        if (installed) return;
        installed = true;
        int n = 0;
        n += hookView("onAttachedToWindow", true) ? 1 : 0;
        n += hookView("onDetachedFromWindow", false) ? 1 : 0;
        n += hookVisibility() ? 1 : 0;
        if (n == 0) {
            Glass.warn(s.label() + ":原生栏钩子一条没挂上，Dock 不生效");
        } else {
            Glass.log(s.label() + ":留原生栏钩子 挂上 " + n + "/3 锚点=" + s.anchorClass()
                    + (s.anchorId() == null ? "" : "#" + s.anchorId()));
        }
    }

    private static boolean hookView(final String name, final boolean attach) {
        try {
            Method m = View.class.getDeclaredMethod(name);
            m.setAccessible(true);
            Hooks.hook(m).intercept(chain -> {
                Object r = chain.proceed(chain.getArgs().toArray());
                try {
                    Object self = chain.getThisObject();
                    if (self instanceof View) {
                        if (attach) onAttached((View) self);
                        else onDetached((View) self);
                    }
                } catch (Throwable ignored) {}
                return r;
            });
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    /** 原生栏显隐同帧同步面板；视频区收成圆。 */
    private static boolean hookVisibility() {
        try {
            Method m = View.class.getMethod("setVisibility", int.class);
            Hooks.hook(m).intercept(chain -> {
                Object r = chain.proceed(chain.getArgs().toArray());
                try {
                    Object self = chain.getThisObject();
                    if (self instanceof View) {
                        Holder h = HOLDERS.get(self);
                        if (h != null) syncVisibility(h);
                    }
                } catch (Throwable ignored) {}
                return r;
            });
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    // ------------------------------------------------------------------ 认栏

    private static boolean isBar(View v) {
        Spec s = spec;
        if (s == null || !(v instanceof ViewGroup)) return false;
        String cls = v.getClass().getName();
        String anchor = s.anchorClass();
        if (anchor == null) return false;
        if (!cls.equals(anchor) && !cls.endsWith("." + anchor)
                && !cls.toLowerCase(java.util.Locale.ROOT)
                        .equals(anchor.toLowerCase(java.util.Locale.ROOT))) {
            return false;
        }
        if (s.anchorId() == null) return s.validate((ViewGroup) v);
        try {
            int id = v.getId();
            if (id == View.NO_ID) return false;
            String entry = v.getResources().getResourceEntryName(id);
            return s.anchorId().equalsIgnoreCase(entry) && s.validate((ViewGroup) v);
        } catch (Throwable t) {
            return false;
        }
    }

    private static void onAttached(View v) {
        if (HOLDERS.containsKey(v)) {
            Holder h = HOLDERS.get(v);
            if (h != null) syncVisibility(h);
            return;
        }
        if (!isBar(v)) return;
        try {
            transform(v);
        } catch (Throwable t) {
            Glass.warnOnce("nativebar-" + spec.pkg(),
                    spec.label() + ":原生栏改造失败 " + t);
        }
    }

    private static void onDetached(View v) {
        Holder h = HOLDERS.get(v);
        if (h == null) return;
        try {
            if (h.panel != null && h.panel.getParent() instanceof ViewGroup) {
                ((ViewGroup) h.panel.getParent()).removeView(h.panel);
            }
        } catch (Throwable ignored) {}
        restore(h);
        HOLDERS.remove(v);
    }

    // ------------------------------------------------------------------ 改造

    private static void transform(final View bar) {
        ViewGroup parent = bar.getParent() instanceof ViewGroup
                ? (ViewGroup) bar.getParent() : null;
        if (parent == null) return;
        Context ctx = bar.getContext();
        if (ctx == null) return;
        if (!DockPrefs.enabled(ctx) || !DockPrefs.hostEnabled(ctx, spec.pkg())) return;

        final Holder h = new Holder();
        h.bar = bar;
        h.parent = parent;
        h.origPadL = bar.getPaddingLeft();
        h.origPadR = bar.getPaddingRight();
        h.origPadT = bar.getPaddingTop();
        h.origPadB = bar.getPaddingBottom();
        h.origTransY = bar.getTranslationY();
        h.hostAlpha = bar.getAlpha();
        h.hostVisible = bar.getVisibility() == View.VISIBLE;
        h.origBg = bar.getBackground();

        // ① 去底色：只清原生栏自己那层，背景写入钩子拦写回。
        synchronized (TRANSFORMED) { TRANSFORMED.add(bar); }
        try { bar.setBackground(null); } catch (Throwable ignored) {}

        // ② 聚拢 + 上移悬浮。padding 内缩让原生格子往中间收；
        //    translation 上移不占布局槽，内容自然铺到栏后面（铺底）。
        float d = ctx.getResources().getDisplayMetrics().density;
        int cluster = (int) (spec.clusterDp() * d);
        try {
            bar.setPadding(h.origPadL + cluster, h.origPadT,
                    h.origPadR + cluster, h.origPadB);
            bar.setTranslationY(h.origTransY - spec.liftDp() * d);
        } catch (Throwable ignored) {}

        // ③ 玻璃面板垫在原生栏正下方（同父、栏的前一个位置）。
        Panel panel = new Panel(ctx);
        panel.h = h;
        h.panel = panel;
        int idx = parent.indexOfChild(bar);
        try {
            parent.addView(panel, Math.max(0, idx),
                    new FrameLayout.LayoutParams(0, 0));
        } catch (Throwable t) {
            // 父布局不是 FrameLayout 也没关系：布局参数类型不合就退回原生栏原样。
            restore(h);
            Glass.warnOnce("nativebar-panel-" + spec.pkg(),
                    spec.label() + ":玻璃面板挂不上父布局，保留原生栏 " + t);
            return;
        }

        HOLDERS.put(bar, h);

        bar.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override public void onLayoutChange(View v, int l, int t, int r, int b,
                                                 int ol, int ot, int or, int ob) {
                align(h);
            }
        });
        // 点原生格子后选中态变化：触摸后逐帧对齐水滴，直到动画停稳（有界，不轮询）。
        // 视频格上在 Dock 上上滑 = 手动收成圆（宿主藏栏时也会自动收，见 syncVisibility）。
        bar.setOnTouchListener(new View.OnTouchListener() {
            @Override public boolean onTouch(View v, MotionEvent e) {
                float density = v.getResources().getDisplayMetrics().density;
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        h.touchDownY = e.getY();
                        h.touchCollapseFired = false;
                        followDroplet(h, 0);
                        break;
                    case MotionEvent.ACTION_MOVE:
                        if (!h.touchCollapseFired && h.touchDownY >= 0f
                                && h.touchDownY - e.getY() > 36f * density
                                && canCollapse(h)) {
                            h.touchCollapseFired = true;
                            collapseManually(h);
                        }
                        break;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        h.touchDownY = -1f;
                        followDroplet(h, 0);
                        break;
                    default:
                        break;
                }
                return false; // 不吃触摸，原生点击照常
            }
        });
        align(h);
        syncVisibility(h);
        Glass.log(spec.label() + ":原生栏已悬浮聚拢，图标/角标/选中全原生");
        Evidence.ok("替换", 0L, "native-bar", spec.label() + " 留原生栏");
    }

    private static void restore(Holder h) {
        try {
            if (h.collapseAnimator != null) {
                h.collapseAnimator.cancel();
                h.collapseAnimator = null;
            }
            h.collapseProgress = 0f;
            h.collapsed = false;
            h.manualExpanded = false;
            h.manualCollapsed = false;
            h.bar.setPadding(h.origPadL, h.origPadT, h.origPadR, h.origPadB);
            h.bar.setTranslationY(h.origTransY);
            h.bar.setAlpha(h.hostAlpha);
            setBarVisibility(h, h.hostVisible ? View.VISIBLE : View.GONE);
            synchronized (TRANSFORMED) { TRANSFORMED.remove(h.bar); }
            h.bar.setBackground(h.origBg);
        } catch (Throwable ignored) {}
    }

    /** 我们自己改原生栏显隐时打标记，显隐钩子不把它误认成宿主指令。 */
    private static void setBarVisibility(Holder h, int visibility) {
        h.applyingVisibility = true;
        try {
            h.bar.setVisibility(visibility);
        } finally {
            h.applyingVisibility = false;
        }
    }

    /** 面板对齐原生栏；水滴对齐原生选中格（只看底栏自己的直接子格）。 */
    private static void align(Holder h) {
        View bar = h.bar;
        Panel panel = h.panel;
        if (bar == null || panel == null) return;
        try {
            float d = bar.getResources().getDisplayMetrics().density;
            int cluster = (int) (spec.clusterDp() * d);
            if (bar.getWidth() > 0 && bar.getHeight() > 0) {
                h.lastBarLeft = bar.getLeft();
                h.lastBarTop = bar.getTop();
                h.lastBarWidth = bar.getWidth();
                h.lastBarHeight = bar.getHeight();
            }
            int w = h.lastBarWidth;
            int ht = h.lastBarHeight;
            if (w <= 0 || ht <= 0) return;
            // 面板布局恒为整条宽，收圆只在绘制层变形：不跳布局、不抢触摸面。
            ViewGroup.LayoutParams lp = panel.getLayoutParams();
            if (lp instanceof FrameLayout.LayoutParams) {
                FrameLayout.LayoutParams fl = (FrameLayout.LayoutParams) lp;
                int pw = Math.max(0, w - cluster * 2);
                int left = h.lastBarLeft + cluster;
                int top = h.lastBarTop;
                if (fl.width != pw || fl.height != ht
                        || fl.leftMargin != left || fl.topMargin != top) {
                    fl.width = pw;
                    fl.height = ht;
                    fl.leftMargin = left;
                    fl.topMargin = top;
                    panel.setLayoutParams(fl);
                }
            }
            panel.setTranslationY(bar.getTranslationY());
            panel.setTranslationX(bar.getTranslationX());
            if (h.collapseProgress <= 0f && !h.collapsed) {
                h.hostAlpha = bar.getAlpha();
            }
            panel.setAlpha(h.hostAlpha);
            updateDropletTarget(h);
            panel.invalidate();
        } catch (Throwable ignored) {}
    }

    private static void updateDropletTarget(Holder h) {
        if (!(h.bar instanceof ViewGroup)) return;
        ViewGroup bar = (ViewGroup) h.bar;
        float d = bar.getResources().getDisplayMetrics().density;
        int cluster = (int) (spec.clusterDp() * d);
        for (int i = 0; i < bar.getChildCount(); i++) {
            View child = bar.getChildAt(i);
            if (child == null || child.getVisibility() != View.VISIBLE) continue;
            if (!child.isSelected()) continue;
            float inset = 4f * d;
            h.dropletTarget.set(
                    child.getLeft() - cluster + inset,
                    child.getTop() + inset,
                    child.getRight() - cluster - inset,
                    child.getBottom() - inset);
            if (!h.dropletInit) {
                h.droplet.set(h.dropletTarget);
                h.dropletInit = true;
            }
            return;
        }
    }

    /** 触摸后有界逐帧跟随水滴（最多 30 帧），动画停了就停。 */
    private static void followDroplet(final Holder h, final int frame) {
        if (frame > 30 || h.panel == null) return;
        h.panel.postOnAnimation(new Runnable() {
            @Override public void run() {
                updateDropletTarget(h);
                if (h.dropletInit) {
                    float k = 0.35f;
                    h.droplet.left += (h.dropletTarget.left - h.droplet.left) * k;
                    h.droplet.top += (h.dropletTarget.top - h.droplet.top) * k;
                    h.droplet.right += (h.dropletTarget.right - h.droplet.right) * k;
                    h.droplet.bottom += (h.dropletTarget.bottom - h.droplet.bottom) * k;
                    h.panel.invalidate();
                }
                followDroplet(h, frame + 1);
            }
        });
    }

    // ------------------------------------------------------------------ 收圆动画

    private static boolean canCollapse(Holder h) {
        return spec != null && spec.collapseOnHide() && spec.collapseTab() >= 0
                && selectedIndex(h) == spec.collapseTab();
    }

    /**
     * 宿主显隐同步：栏显示 → 整条展开；栏隐藏且选中视频格 → 动画收成左下角圆；
     * 其余隐藏 → Dock 跟着隐藏。我们自己改的显隐（点圆展开/上滑收起）不进这里。
     */
    private static void syncVisibility(Holder h) {
        if (h.panel == null || h.bar == null || h.applyingVisibility) return;
        h.hostVisible = h.bar.getVisibility() == View.VISIBLE;
        h.manualExpanded = false;
        h.manualCollapsed = false;
        if (h.hostVisible) {
            h.panel.setVisibility(View.VISIBLE);
            align(h);
            animateCollapse(h, false);
        } else if (canCollapse(h)) {
            h.panel.setVisibility(View.VISIBLE);
            align(h);
            animateCollapse(h, true);
        } else {
            if (h.collapseAnimator != null) h.collapseAnimator.cancel();
            h.collapseAnimator = null;
            h.collapsed = false;
            h.collapseProgress = 0f;
            h.bar.setAlpha(h.hostAlpha);
            h.panel.setClickable(false);
            h.panel.setVisibility(View.GONE);
        }
    }

    /** Dock 上上滑手动收起：原生栏藏掉，玻璃动画缩成圆。 */
    private static void collapseManually(Holder h) {
        if (!canCollapse(h) || h.collapsed) return;
        h.manualCollapsed = true;
        h.manualExpanded = false;
        captureCollapseIcon(h);
        align(h);
        h.panel.setVisibility(View.VISIBLE);
        animateCollapse(h, true);
        setBarVisibility(h, View.GONE);
    }

    /** 点圆展开：原生栏回来，玻璃动画展开成整条；宿主下一次藏栏仍会收起。 */
    private static void expandFromCircle(Holder h) {
        if (!h.collapsed && h.collapseProgress <= 0.5f) return;
        h.manualExpanded = true;
        h.manualCollapsed = false;
        h.panel.setVisibility(View.VISIBLE);
        setBarVisibility(h, View.VISIBLE);
        align(h);
        animateCollapse(h, false);
    }

    private static void animateCollapse(final Holder h, final boolean target) {
        if (h.panel == null) return;
        if (target) captureCollapseIcon(h);
        if (h.collapsed == target && h.collapseAnimator == null
                && Math.abs(h.collapseProgress - (target ? 1f : 0f)) < 0.001f) {
            applyCollapseProgress(h, target ? 1f : 0f);
            return;
        }
        h.collapsed = target;
        if (h.collapseAnimator != null) h.collapseAnimator.cancel();
        float from = h.collapseProgress;
        float to = target ? 1f : 0f;
        long full = target ? 340L : 300L;
        long duration = Math.max(120L,
                Math.round(full * Math.abs(to - from)));
        ValueAnimator animator = ValueAnimator.ofFloat(from, to);
        animator.setDuration(duration);
        animator.setInterpolator(new PathInterpolator(0.34f, 1.25f, 0.64f, 1f));
        animator.addUpdateListener(a ->
                applyCollapseProgress(h, (Float) a.getAnimatedValue()));
        animator.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator a) {
                if (h.collapseAnimator == animator) h.collapseAnimator = null;
                applyCollapseProgress(h, to);
            }

            @Override public void onAnimationCancel(Animator a) {
                if (h.collapseAnimator == animator) h.collapseAnimator = null;
            }
        });
        h.collapseAnimator = animator;
        animator.start();
    }

    private static void applyCollapseProgress(Holder h, float progress) {
        h.collapseProgress = progress;
        float p = clamp(progress, 0f, 1f);
        // 原生栏前半程淡出（非选中格先没、选中格交给滑入圆心的快照），展开时反向回来。
        if (h.bar != null) {
            h.bar.setAlpha(h.hostAlpha * clamp(1f - p * 2f, 0f, 1f));
        }
        if (h.panel != null) {
            boolean circle = progress > 0.5f;
            h.panel.setClickable(circle);
            h.panel.setContentDescription(circle ? "展开 Dock" : null);
            h.panel.invalidate();
        }
    }

    private static int selectedIndex(Holder h) {
        if (!(h.bar instanceof ViewGroup)) return -1;
        ViewGroup bar = (ViewGroup) h.bar;
        for (int i = 0; i < bar.getChildCount(); i++) {
            View c = bar.getChildAt(i);
            if (c != null && c.isSelected()) return i;
        }
        return -1;
    }

    /**
     * 捕获原生选中格图标（不是自绘）：整格画进位图，有标签时只裁上半图标区，
     * 记录它在面板坐标里的中心，动画时从那里滑到圆心。
     */
    private static void captureCollapseIcon(Holder h) {
        try {
            if (!(h.bar instanceof ViewGroup)) return;
            ViewGroup bar = (ViewGroup) h.bar;
            View child = null;
            for (int i = 0; i < bar.getChildCount(); i++) {
                View c = bar.getChildAt(i);
                if (c != null && c.isSelected() && c.getWidth() > 0 && c.getHeight() > 0) {
                    child = c;
                    break;
                }
            }
            if (child == null && spec != null && spec.collapseTab() >= 0
                    && spec.collapseTab() < bar.getChildCount()) {
                View c = bar.getChildAt(spec.collapseTab());
                if (c != null && c.getWidth() > 0 && c.getHeight() > 0) child = c;
            }
            if (child == null) return;
            Bitmap full = Bitmap.createBitmap(child.getWidth(), child.getHeight(),
                    Bitmap.Config.ARGB_8888);
            float oldAlpha = child.getAlpha();
            child.setAlpha(1f);
            child.draw(new Canvas(full));
            child.setAlpha(oldAlpha);

            float d = bar.getResources().getDisplayMetrics().density;
            int cluster = (int) (spec.clusterDp() * d);
            int cropW = full.getWidth();
            int cropH = full.getHeight();
            int cropX = 0;
            int cropY = 0;
            if (full.getHeight() > 48f * d) {
                // 图标+标签格：只取上半图标区，标签不进圆。
                cropH = Math.min(full.getHeight(), Math.round(36f * d));
                cropW = Math.min(full.getWidth(), Math.round(44f * d));
                cropX = Math.max(0, (full.getWidth() - cropW) / 2);
                cropY = Math.max(0, Math.round(2f * d));
                if (cropY + cropH > full.getHeight()) {
                    cropH = full.getHeight() - cropY;
                }
            }
            Bitmap icon = Bitmap.createBitmap(full, cropX, cropY, cropW, cropH);
            if (icon != full) full.recycle();
            if (h.collapseIcon != null && h.collapseIcon != icon
                    && !h.collapseIcon.isRecycled()) {
                h.collapseIcon.recycle();
            }
            h.collapseIcon = icon;
            h.collapseIconCx = child.getLeft() + cropX + cropW / 2f - cluster;
            h.collapseIconCy = child.getTop() + cropY + cropH / 2f;
            h.collapseIconW = cropW;
            h.collapseIconH = cropH;
        } catch (Throwable ignored) {}
    }

    /** 热重载/前台恢复时调用：已改造的栏重新对齐一次。 */
    public static void attach(Activity a) {
        if (a == null || spec == null) return;
        for (Holder h : HOLDERS.values()) {
            if (h != null) {
                align(h);
                syncVisibility(h);
            }
        }
    }
}
