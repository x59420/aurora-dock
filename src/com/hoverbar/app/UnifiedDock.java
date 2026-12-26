package com.hoverbar.app;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

/**
 * 统一悬浮 Dock（2026-12-25 重写，纠正 0.2.111「整栏都留」）。
 *
 * <p>用户定的口径：<b>只留原生图标</b>，不是留整条原生栏。
 * 所以做法是：
 * <ol>
 *   <li>精确认到原生底栏（各家 Spec 的锚点类名/资源 id，钩 attach 拿实例，
 *       不遍历视图树找栏、不几何猜页面）；</li>
 *   <li>藏原生栏：alpha 归零；去底色的家逐层压透明（背景写入钩子拦
 *       写回），不动原生栏高度和内容位置。Instagram/京东不去底色，
 *       只藏原生栏本身。腾讯先锋/丝目是山口定的老办法例外，判据和
 *       动作都在各家分类里；</li>
 *   <li>只把原生格子的图标/文字/角标/选中态实时取出来，喂给统一的
 *       Kyant 液态玻璃 Dock（{@link IsoDock}，hostPainter 实时采样模糊；
 *       Compose 起不来时 {@link FallbackDock} 兜底，形状同一套）；</li>
 *   <li>点 Dock 转发原生格子点击，宿主自己切页；Dock 显隐跟原生栏
 *       setVisibility 同帧同步，视频格时原生藏栏则收成圆。</li>
 * </ol>
 *
 * <p>每家样子一致：高 64dp、四格左右留白 40dp、五格 24dp、离底 8dp
 * （{@link DockPrefs} 固定值），不跟原生栏高度/宽度走。
 * 宿主差异只在 {@link Spec}：锚点 + 视频收起格。
 */
public final class UnifiedDock {

    private UnifiedDock() {}

    /** 一家的规格：锚点 + 视频收起。几何全宿主统一，不进规格。 */
    public interface Spec {
        String pkg();
        String label();
        /** 原生底栏类名（完全相等，或以 "."+该名结尾）。 */
        String anchorClass();
        /** 资源 id 名；null = 只认类名。 */
        String anchorId();
        /** 原生栏隐藏时收成圆（全屏视频区）还是跟着隐藏。 */
        boolean collapseOnHide();
        /** 锚点类名太通用时的附加校验（只看底栏自己的直接子格）。 */
        default boolean validate(ViewGroup bar) { return true; }
        /** 视频收起格下标；-1 = 不收起。原生栏隐藏且选中正是这格才收成圆。 */
        default int collapseTab() { return -1; }
        /** 收起格不止一格时（YouTube 首页上滑藏栏 + Shorts）列全部下标。 */
        default int[] collapseTabs() {
            return collapseTab() >= 0 ? new int[]{collapseTab()} : new int[0];
        }
        /**
         * 收圆格靠滑动方向收圆（Instagram Reels：原生栏在 Reels
         * 仍显示，不能等原生栏隐藏，也不能一选中 Reels 格就收圆）。
         * 进入收圆格先展开，人在界面里上滑才收圆，下滑或点圆展开；
         * 离开收圆格恢复展开判定。默认关，其它家行为不变。
         */
        default boolean swipeDirectionCollapseTab() { return false; }
        /**
         * 本家原生栏 alpha 写回拦截（Instagram：宿主会把已压成 0 的
         * 原生栏 alpha 写回 1，展开 Dock 盖着看不见，Reels 收成圆
         * 后原生图标就跑出来；2026-12-26 日志实测原生栏 alpha=1.0）。
         * 开了的家，Dock 活着期间宿主把原生栏 alpha 抬到 0 以上一律
         * 吞掉，拆除还原时模块自己的写入放行。默认关，其它家不变。
         */
        default boolean keepNativeBarAlphaZero() { return false; }
        /** 原生栏本身没文字（YouTube 只有图标）：Dock 不许拿无障碍描述顶文字。 */
        default boolean noLabels() { return false; }
        /** 本家图标覆盖（YouTube 第四格头像）；返回 null 用统一取图。 */
        default Bitmap iconOverride(int index, int count, View cell) { return null; }
        /**
         * 本家原生选中格实测（腾讯先锋 CommonTabLayout 不调 View.setSelected，
         * 选中只在它自己的 mCurrentTab/getCurrentTab 里）；-1 = 没实测到，
         * 退回格子 isSelected 扫描。默认 -1，其它家不变。
         */
        default int selectedIndex(View bar, List<View> cells) { return -1; }
        /**
         * 本家原生文字两态色实测 {选中色, 未选中色}（腾讯先锋 tv_tab_title
         * 当前文字色，首页/社群等各格同口径）；null = 不推，文字跟图标主色。
         * 默认 null，其它家不变。
         */
        default int[] labelColors(View bar, List<View> cells, int selected) { return null; }
        /**
         * 本家滑动方向收圆（YouTube 首页/Shorts 同一套）：正常切 tab 或
         * 刚进界面时 Dock 保持展开，人在界面里上滑才收成圆、下滑展开，
         * 不许一进 Shorts 就直接收圆。默认关，只有 YouTube 开；其它家
         * 仍按原生栏显隐和 collapseTabs 走，行为不变。
         */
        default boolean scrollDirectionCollapse() { return false; }
        /**
         * 本家滑动收圆界面信号 View（YouTube Shorts 播放根层）：信号只
         * 说明人正在 Shorts 界面，本身不收圆——首页点入口进来选中格仍
         * 停在首页、底层 PivotBar 可能仍 VISIBLE，靠这个信号认界面，
         * 收不收圆由上滑/下滑方向决定。默认无信号，其它家行为不变。
         */
        default boolean isScrollCollapseSurfaceSignal(View v) { return false; }
        /**
         * 本家首页列表信号 View（YouTube 首页视频列表）：首页上滑收圆后
         * 下滑不自动展开，只有实测到这个列表不能再往上滚（真正滑回
         * 最顶部）才自动展开。默认无信号，其它家行为不变。
         */
        default boolean isScrollTopSignal(View v) { return false; }
        /**
         * 视频区展开停留自动收圆毫秒数（收圆总规则 30 秒）：只在
         * 视频区展开时计时，离开视频区和已收圆都不计时。
         */
        default long scrollSurfaceAutoCollapseMs() { return 0L; }
        /**
         * 原生栏显隐连父层一起跟（YouTube PivotBar 在
         * bottom_bar_container 里，宿主可能只藏父层、不藏 PivotBar
         * 本身）：开了的家 hostVisible 按 bar.isShown() 实测，父层
         * setVisibility 也触发同步。默认关，其它家仍只看栏本身。
         */
        default boolean followBarAncestors() { return false; }
        /**
         * 本家不去底色（Instagram/京东，山口 2026-12-27 定）：统一层
         * 只把原生栏 alpha 压 0，不清包装层/色带、不铺内容、不改
         * 导航栏、不报底色复查。默认去底色。
         */
        default boolean noBaseColor() { return false; }
        /**
         * 底色压透明不动高度（2026-12-26 用户定，逐家开）：开了的家
         * 不靠延伸内容/改高度去底色——内容层不负边距拉到屏底、
         * 原生栏高度不归零（只压背景透明+alpha 0，布局和内容位置
         * 原生），底色层由本家机制逐层压透明。默认关，其它家行为不变。
         */
        default boolean pressTransparentBase() { return false; }
        /** 格子容器 id（淘宝栏内套 TabWidget#tabs 五格）；null = 直接子格。 */
        default String cellContainerId() { return null; }
        /** 本家标签读法（抖音 BottomTab 标题不在格内扫描范围）；null=用通用读法。 */
        default String cellLabel(int index, View cell) { return null; }
        /** 本家角标读法（>0数字/-1红点/0无）；null=用通用读法。 */
        default Integer cellBadge(int index, View cell) { return null; }
        /** 弹出型格（发布格：点开面板不切 tab，不许乐观选中污染原选中）。 */
        default boolean popupSlot(int index) { return false; }
        /** 本家点击目标（闲鱼发布键在壳里不在格子里）；null=点格子本身。 */
        default View clickTarget(int index, View bar, View cell) { return null; }
        /** 选中格变化后回调（切页复查底色等本家机制）；默认什么都不做。 */
        default void onSelectedChanged(View bar, ViewGroup decor, int selected) {}
        /** Dock 拆除前回调（还原本家改过的层）；默认什么都不做。 */
        default void onTeardown(View bar) {}
        default String category() { return "工具"; }
        default String shortName() { return "?"; }
        default String desc() { return ""; }
        default String sortKey() { return label(); }
        default int accent() { return 0; }
    }

    private static volatile Spec spec;
    private static volatile boolean installed;

    /** 已藏起来的原生栏（背景写入钩子登记表：宿主写回底色直接吞）。 */
    private static final Set<View> HIDDEN =
            Collections.newSetFromMap(new WeakHashMap<View, Boolean>());
    private static final java.util.Map<View, Holder> HOLDERS =
            Collections.synchronizedMap(new WeakHashMap<View, Holder>());
    /** 本家滑动收圆界面信号 View（判据在 Spec，如 YouTube Shorts 根层）：只认界面，不直接收圆。 */
    private static final Set<View> SCROLL_SURFACE_SIGNALS =
            Collections.newSetFromMap(new WeakHashMap<View, Boolean>());
    /** 本家首页列表信号 View（判据在 Spec，如 YouTube 首页列表）：实测到顶才自动展开。 */
    private static final Set<View> SCROLL_TOP_SIGNALS =
            Collections.newSetFromMap(new WeakHashMap<View, Boolean>());

    private static final class Holder {
        View bar;
        Activity act;
        ViewGroup decor;
        DockLayer layer;
        View shield;
        boolean live = true;
        boolean hostVisible = true;
        boolean collapsed;
        // 滑动方向收圆状态（只有 scrollDirectionCollapse 的家用，其它家恒 false）：
        // 刚进界面/切 tab 时展开，上滑置 true 收圆，下滑置 false 展开。
        boolean scrollCollapsed;
        boolean scrollDirectionSeen;
        boolean scrollEntryExpanded;
        boolean scrollNativeHiddenSeen;
        boolean prevScrollSurfaceVisible;
        long homeTopDownStartAt;
        long homeTopWarnedFor;
        boolean autoCollapseArmed;
        int autoCollapseGen;
        long autoCollapseDeadline;
        String autoCollapseResetReason = "";
        String scrollExpandReason = "刚进入";
        String scrollCollapseReason = "上滑";
        // Reels 滑动方向收圆记账：上次选中格、上滑已收圆、点圆
        // 手动展开、当前展开/收圆原因、已记日志状态。其它家恒不用。
        int prevSelectedForTabCollapse = -1;
        boolean tabSwipeCollapsed;
        boolean tabCollapseManualExpanded;
        String tabCollapseReason = "刚进入";
        String tabCollapseLogged = "";
        String visibilityStateLogged = "";
        boolean applying;
        int alphaWriteBlocked;
        int origVisibility = View.VISIBLE;
        float origAlpha = 1f;
        Drawable origBg;
        int origHeight = ViewGroup.LayoutParams.WRAP_CONTENT;
        boolean heightZeroed;
        int barHeightPx;
        List<View> cells = new ArrayList<>();
        int selected;
        Bitmap[] lastIcons;
        String lastSignature = "";
        int refreshGen;
        boolean verified;
        boolean baseReported;
        boolean baseRetried;
        int mountChecks;
        // 底色/导航栏记账（拆时原样还）
        final java.util.Map<View, Drawable> clearedBg = new WeakHashMap<>();
        final java.util.Map<View, Integer> zeroedHeight = new WeakHashMap<>();
        final java.util.Map<View, int[]> marginSaved = new WeakHashMap<>();
        final java.util.Map<View, int[]> padSaved = new WeakHashMap<>();
        View pulledContent;
        boolean noPull;
        final java.util.Map<View, Integer> topMarginSaved = new WeakHashMap<>();
        final java.util.Map<View, String> baseLogState = new WeakHashMap<>();
        String lastCellLog = "";
        Bitmap[] lastBadgeImages;
        final java.util.Map<View, int[]> clipSaved = new WeakHashMap<>();
        boolean navSaved;
        int origNavColor;
        int origNavDivider;
        boolean origNavContrast;
        int origWinFlags;
        int origSysUi;
        Rect tabsRect = new Rect();
        Rect lastRegion = new Rect();
        Rect lastTabs = new Rect();
        boolean dragging;
        boolean refreshPending;
        // 全家统一拖动冻结记账：上次真推给渲染层的数据，没变就不重推。
        String[] lastLabels;
        int[] lastBadges;
        String[] lastBadgeTexts;
        int[] lastLabelColors;
        int lastDark = -1;
        int lastPushedSelected = -1;
        long dragFreezeUntilMs;
        int optimisticSelected = -1;
        long optimisticUntilMs;
        long delayedRefreshAtMs;
        String mountFailReason = "";
    }

    // ------------------------------------------------------------------ install

    public static synchronized void install(String pkg, ClassLoader cl, Spec s) {
        if (s == null || !s.pkg().equals(pkg)) return;
        spec = s;
        Reload.register(() -> {
            for (Holder h : new ArrayList<>(HOLDERS.values())) {
                if (h != null) teardown(h, true);
            }
            HOLDERS.clear();
        });
        BgWriteHook.install(cl, v -> {
            // 自己清背景时 applying=true，不许钩子把 setBackground(null) 也吞了
            // （2026-12-26 日志：多家原生栏背景=还在，就是这么来的）。
            for (Holder h : HOLDERS.values()) {
                if (h != null && h.applying
                        && (h.bar == v || h.clearedBg.containsKey(v))) return false;
            }
            synchronized (HIDDEN) { return HIDDEN.contains(v); }
        });
        if (installed) return;
        installed = true;
        int n = 0;
        n += hookAttach() ? 1 : 0;
        n += hookDetach() ? 1 : 0;
        n += hookVisibility() ? 1 : 0;
        n += hookSelected() ? 1 : 0;
        n += hookText() ? 1 : 0;
        n += hookImage() ? 1 : 0;
        int total = 6;
        if (s.keepNativeBarAlphaZero()) {
            total = 7;
            n += hookNativeBarAlpha() ? 1 : 0;
        }
        hookNavColor();
        if (n == 0) {
            Glass.warn(s.label() + ":原生栏钩子一条没挂上，Dock 不生效");
        } else {
            Glass.log(s.label() + ":统一Dock钩子 挂上 " + n + "/" + total + " 锚点=" + s.anchorClass()
                    + (s.anchorId() == null ? "" : "#" + s.anchorId()));
        }
    }

    private static boolean hookAttach() {
        return hookView("onAttachedToWindow", v -> onAttached(v));
    }

    private static boolean hookDetach() {
        return hookView("onDetachedFromWindow", v -> {
            Holder h = HOLDERS.get(v);
            if (h != null) teardown(h, true);
            synchronized (SCROLL_SURFACE_SIGNALS) {
                if (SCROLL_SURFACE_SIGNALS.remove(v)) syncAllVisibility();
            }
            synchronized (SCROLL_TOP_SIGNALS) {
                SCROLL_TOP_SIGNALS.remove(v);
            }
        });
    }

    private static void syncAllVisibility() {
        for (Holder h : new ArrayList<>(HOLDERS.values())) {
            if (h != null) syncVisibility(h);
        }
    }

    /** v 是已登记滑动收圆界面信号或其子层（只往上走 16 层）。 */
    private static boolean isScrollSurfaceSignalOrDescendant(View v) {
        synchronized (SCROLL_SURFACE_SIGNALS) {
            if (SCROLL_SURFACE_SIGNALS.isEmpty()) return false;
            View cur = v;
            for (int i = 0; i < 16 && cur != null; i++) {
                if (SCROLL_SURFACE_SIGNALS.contains(cur)) return true;
                Object p = cur.getParent();
                cur = p instanceof View ? (View) p : null;
            }
            return false;
        }
    }

    /** v 是已登记滑动收圆界面信号的祖先（播放页预挂、打开时只显示祖先）。 */
    private static boolean isScrollSurfaceSignalAncestor(View v) {
        if (!(v instanceof ViewGroup)) return false;
        synchronized (SCROLL_SURFACE_SIGNALS) {
            if (SCROLL_SURFACE_SIGNALS.isEmpty()) return false;
            for (View sig : SCROLL_SURFACE_SIGNALS) {
                View cur = sig;
                for (int i = 0; i < 32 && cur != null; i++) {
                    Object par = cur.getParent();
                    cur = par instanceof View ? (View) par : null;
                    if (cur == v) return true;
                }
            }
            return false;
        }
    }

    private static boolean scrollSurfaceSignalVisible() {
        synchronized (SCROLL_SURFACE_SIGNALS) {
            for (View v : SCROLL_SURFACE_SIGNALS) {
                // isShown 连祖先一起看：Shorts 页预挂在隐藏祖先里时不算在场；
                // 根层真显示只说明人在 Shorts 界面，刚进来保持展开，
                // 上滑才收圆、下滑展开，不再一显示就收圆。
                if (v != null && v.isAttachedToWindow() && v.isShown()
                        && (!(v instanceof ViewGroup)
                                || ((ViewGroup) v).getChildCount() > 0)) return true;
            }
        }
        return false;
    }

    private static boolean hookView(String name, Consumer<View> after) {
        try {
            Method m = View.class.getDeclaredMethod(name);
            m.setAccessible(true);
            Hooks.hook(m).intercept(chain -> {
                Object r = chain.proceed(chain.getArgs().toArray());
                try {
                    Object self = chain.getThisObject();
                    if (self instanceof View) after.accept((View) self);
                } catch (Throwable ignored) {}
                return r;
            });
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    /** 显隐跟原生：宿主藏栏 Dock 同帧藏（视频格收圆），宿主显栏 Dock 回来、原生栏仍藏。 */
    private static boolean hookVisibility() {
        try {
            Method m = View.class.getMethod("setVisibility", int.class);
            Hooks.hook(m).intercept(chain -> {
                Object r = chain.proceed(chain.getArgs().toArray());
                try {
                    Object self = chain.getThisObject();
                    if (self instanceof View) {
                        Holder h = HOLDERS.get(self);
                        if (h != null && !h.applying) syncVisibility(h);
                        // 角标靠显隐出现/消失也要当帧跟原生：格内后代
                        // setVisibility 触发刷新，不等下一次切格/setText。
                        Holder badgeHolder = holderOfDescendant((View) self);
                        if (badgeHolder != null && badgeHolder != h) {
                            refreshSoon(badgeHolder);
                        }
                        // YouTube 宿主可能只藏 bottom_bar_container 父层：
                        // 父层显隐变了也要同步，hostVisible 按 isShown 实测。
                        if (spec != null && spec.followBarAncestors()) {
                            for (Holder ah : new ArrayList<>(HOLDERS.values())) {
                                if (ah != null && ah != h && !ah.applying
                                        && isAncestorOf((View) self, ah.bar)) {
                                    syncVisibility(ah);
                                }
                            }
                        }
                        // 视频区信号本身或子层显隐变了都要复查收圆状态。
                        if (isScrollSurfaceSignalOrDescendant((View) self)
                                || isScrollSurfaceSignalAncestor((View) self)) {
                            syncAllVisibility();
                        }
                    }
                } catch (Throwable ignored) {}
                return r;
            });
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * 原生栏 alpha 保持 0（只 keepNativeBarAlphaZero 的家，Instagram）：
     * 宿主在 Reels 滑动/切页时会把原生栏 alpha 写回 1。展开 Dock
     * 盖着时看不见，Dock 收成圆后原生图标就跑出来（山口
     * 2026-12-26 真机，日志实测原生栏 alpha=1.0）。Dock 活着期间
     * 宿主抬 alpha 的写入直接吞掉；模块自己藏栏/拆除还原时
     * applying=true，放行。只认已挂 Dock 的原生栏本身，不碰格子
     * 和页面其它层。
     */
    private static boolean hookNativeBarAlpha() {
        try {
            Method m = View.class.getMethod("setAlpha", float.class);
            Hooks.hook(m).intercept(chain -> {
                try {
                    Object self = chain.getThisObject();
                    if (self instanceof View
                            && spec != null && spec.keepNativeBarAlphaZero()) {
                        Holder h = HOLDERS.get(self);
                        Object[] args = chain.getArgs().toArray();
                        if (h != null && h.live && !h.applying
                                && args.length > 0
                                && args[0] instanceof Number
                                && ((Number) args[0]).floatValue() > 0.01f) {
                            if (++h.alphaWriteBlocked == 1) {
                                Glass.log(spec.label()
                                        + ":原生栏alpha写回已拦（宿主要抬到"
                                        + args[0] + "，保持0，"
                                        + "收圆后原生图标不跑出来）"
                                        + " 选中格=" + h.selected);
                            }
                            return null;
                        }
                    }
                } catch (Throwable ignored) {}
                return chain.proceed(chain.getArgs().toArray());
            });
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    /** 选中跟原生：底栏直接子格 setSelected 就刷新 Dock 高亮与图标两态。 */
    private static boolean hookSelected() {
        try {
            Method m = View.class.getMethod("setSelected", boolean.class);
            Hooks.hook(m).intercept(chain -> {
                Object r = chain.proceed(chain.getArgs().toArray());
                try {
                    Object self = chain.getThisObject();
                    if (self instanceof View) {
                        Holder h = holderOfCell((View) self);
                        if (h != null) {
                            // Reels 进入/离开不等延后补刷：原生格子
                            // setSelected(true) 当帧认选中格；进入只展开，
                            // 不收圆，上滑方向信号到了才收圆。
                            Object[] args = chain.getArgs().toArray();
                            if (spec != null && spec.swipeDirectionCollapseTab()
                                    && args.length > 0
                                    && Boolean.TRUE.equals(args[0])) {
                                int index = h.cells.indexOf(self);
                                if (index >= 0) {
                                    h.selected = index;
                                    syncVisibility(h);
                                }
                            }
                            refreshSoon(h);
                            if (spec != null) {
                                spec.onSelectedChanged(h.bar, h.decor, h.selected);
                            }
                        }
                    }
                } catch (Throwable ignored) {}
                return r;
            });
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    /** 角标/标签跟原生：格子内 TextView 文字变化就刷新（只认已藏底栏的子树）。 */
    private static boolean hookText() {
        try {
            Method m = TextView.class.getMethod("setText", CharSequence.class,
                    TextView.BufferType.class);
            Hooks.hook(m).intercept(chain -> {
                Object r = chain.proceed(chain.getArgs().toArray());
                try {
                    Object self = chain.getThisObject();
                    if (self instanceof View) {
                        Holder h = holderOfDescendant((View) self);
                        if (h != null) refreshSoon(h);
                    }
                } catch (Throwable ignored) {}
                return r;
            });
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    /** 图标跟原生：格子内 ImageView 换图就刷新（头像/选中图/角标图都走这条）。 */
    private static boolean hookImage() {
        int n = 0;
        n += hookImageMethod("setImageDrawable", Drawable.class) ? 1 : 0;
        n += hookImageMethod("setImageResource", int.class) ? 1 : 0;
        n += hookImageMethod("setImageBitmap", Bitmap.class) ? 1 : 0;
        return n > 0;
    }

    private static boolean hookImageMethod(String name, Class<?> arg) {
        try {
            Method m = ImageView.class.getMethod(name, arg);
            Hooks.hook(m).intercept(chain -> {
                Object r = chain.proceed(chain.getArgs().toArray());
                try {
                    Object self = chain.getThisObject();
                    if (self instanceof View) {
                        Holder h = holderOfDescendant((View) self);
                        if (h != null) refreshSoon(h);
                    }
                } catch (Throwable ignored) {}
                return r;
            });
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    /** 宿主写回不透明导航栏色时改成透明（Dock 显示期间、只限宿主主窗口）。 */
    private static void hookNavColor() {
        try {
            Method m = Window.class.getMethod("setNavigationBarColor", int.class);
            Hooks.hook(m).intercept(chain -> {
                try {
                    Object self = chain.getThisObject();
                    if (self instanceof Window) {
                        for (Holder h : HOLDERS.values()) {
                            if (h != null && h.live && h.hostVisible
                                    && h.act != null
                                    && h.act.getWindow() == self) {
                                Object[] args = chain.getArgs().toArray();
                                if (args.length > 0 && args[0] instanceof Number
                                        && ((Number) args[0]).intValue()
                                                != android.graphics.Color.TRANSPARENT) {
                                    h.origNavColor = ((Number) args[0]).intValue();
                                    args[0] = android.graphics.Color.TRANSPARENT;
                                }
                                return chain.proceed(args);
                            }
                        }
                    }
                } catch (Throwable ignored) {}
                return chain.proceed(chain.getArgs().toArray());
            });
        } catch (Throwable ignored) {}
    }

    /** ancestor 是不是 v 的祖先（只往上走 32 层，不扫页面）。 */
    private static boolean isAncestorOf(View ancestor, View v) {
        View cur = v;
        for (int i = 0; i < 32 && cur != null; i++) {
            Object p = cur.getParent();
            cur = p instanceof View ? (View) p : null;
            if (cur == ancestor) return true;
        }
        return false;
    }

    private static Holder holderOfCell(View v) {
        // 格子可能在内层容器里（腾讯先锋 TabLayout）：往上走几层认栏，不扫页面。
        View cur = v;
        for (int i = 0; i < 4 && cur != null; i++) {
            Object p = cur.getParent();
            if (!(p instanceof View)) return null;
            Holder h = HOLDERS.get(p);
            if (h != null) return h;
            cur = (View) p;
        }
        return null;
    }

    /** 只往上走几层认是不是已藏底栏的后代，不扫页面。 */
    private static Holder holderOfDescendant(View v) {
        View cur = v;
        for (int i = 0; i < 10 && cur != null; i++) {
            Holder h = HOLDERS.get(cur);
            if (h != null) return h;
            Object p = cur.getParent();
            cur = p instanceof View ? (View) p : null;
        }
        return null;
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
        if (spec != null && spec.isScrollCollapseSurfaceSignal(v)) {
            synchronized (SCROLL_SURFACE_SIGNALS) { SCROLL_SURFACE_SIGNALS.add(v); }
            int sel = -1;
            for (Holder h : HOLDERS.values()) if (h != null) { sel = h.selected; break; }
            String sigId = "?";
            try { sigId = v.getResources().getResourceEntryName(v.getId()); }
            catch (Throwable ignored) {}
            boolean showing = scrollSurfaceSignalVisible();
            Glass.log(spec.label() + ":滑动收圆界面信号出现 id=" + sigId + " 选中格=" + sel
                    + " 实测显示中=" + showing
                    + (showing ? "，刚进入 Dock 保持展开，上滑才收圆"
                            : "，还没显示不影响显隐"));
            syncAllVisibility();
        } else if (isScrollSurfaceSignalOrDescendant(v)) {
            syncAllVisibility();
        }
        if (spec != null && spec.isScrollTopSignal(v)) {
            synchronized (SCROLL_TOP_SIGNALS) { SCROLL_TOP_SIGNALS.add(v); }
            int sel = -1;
            for (Holder h : HOLDERS.values()) if (h != null) { sel = h.selected; break; }
            String sigId = "?";
            try { sigId = v.getResources().getResourceEntryName(v.getId()); }
            catch (Throwable ignored) {}
            Glass.log(spec.label() + ":首页列表信号出现 id=" + sigId
                    + " 类=" + v.getClass().getName() + " 选中格=" + sel
                    + " 实测显示中=" + v.isShown()
                    + " 能上滚=" + v.canScrollVertically(-1)
                    + " 能下滚=" + v.canScrollVertically(1));
        }
        Holder existing = HOLDERS.get(v);
        if (existing != null) {
            syncVisibility(existing);
            refreshSoon(existing);
            return;
        }
        if (!isBar(v)) return;
        try {
            transform(v);
        } catch (Throwable t) {
            Glass.warnOnce("unified-" + spec.pkg(),
                    spec.label() + ":统一Dock挂载失败，保留原生栏 " + t);
        }
    }

    private static Activity activityOf(View v) {
        Context c = v.getContext();
        while (c instanceof ContextWrapper) {
            if (c instanceof Activity) return (Activity) c;
            c = ((ContextWrapper) c).getBaseContext();
        }
        return Glass.topActivity();
    }

    // ------------------------------------------------------------------ 改造

    private static void transform(final View bar) {
        Context ctx = bar.getContext();
        if (ctx == null) { Glass.warn(spec.label() + ":统一Dock挂载失败，原因=原生栏没有Context"); return; }
        // 日志开关同步（重写时旧控制器 tick 没了，syncFromModule 无人调用，
        // verbose 永远关着，I 级日志一条不发——2026-12-26 用户点了半天零日志）。
        // 认到栏时先同步一次，后面的挂上日志才发得出去。
        try { DockPrefs.syncFromModule(ctx); } catch (Throwable ignored) {}
        if (!DockPrefs.enabled(ctx) || !DockPrefs.hostEnabled(ctx, spec.pkg())) {
            Glass.log(spec.label() + ":统一Dock未挂载，原因=开关关着");
            return;
        }
        Activity act = activityOf(bar);
        if (act == null || act.getWindow() == null) {
            Glass.warn(spec.label() + ":统一Dock挂载失败，原因=拿不到Activity窗口");
            return;
        }
        View decorView = act.getWindow().getDecorView();
        if (!(decorView instanceof ViewGroup)) {
            Glass.warn(spec.label() + ":统一Dock挂载失败，原因=窗口Decor不是ViewGroup");
            return;
        }

        // 同一窗口已有旧栏的 Dock（宿主重建底栏）：先拆旧的，玻璃只留一份。
        for (Holder old : new ArrayList<>(HOLDERS.values())) {
            if (old != null && old.decor == decorView && old.bar != bar) {
                teardown(old, true);
            }
        }

        final Holder h = new Holder();
        h.bar = bar;
        h.act = act;
        h.decor = (ViewGroup) decorView;
        h.hostVisible = measuredHostVisible(bar);
        h.origVisibility = bar.getVisibility();
        h.origAlpha = bar.getAlpha();
        h.origBg = bar.getBackground();
        ViewGroup.LayoutParams lp = bar.getLayoutParams();
        h.origHeight = lp == null ? ViewGroup.LayoutParams.WRAP_CONTENT : lp.height;
        h.barHeightPx = bar.getHeight();

        Consumer<String> log = m -> Glass.log(spec.label() + "玻璃 " + m);
        IntConsumer onTab = i -> tapCell(h, i);
        Runnable onFeedExpand = () -> {
            h.collapsed = false;
            if (spec != null && spec.swipeDirectionCollapseTab()
                    && isScrollCollapseTab(h)) {
                h.tabSwipeCollapsed = false;
                h.tabCollapseManualExpanded = true;
                h.tabCollapseReason = "点圆手动";
            }
            if (spec != null && spec.scrollDirectionCollapse()) {
                h.scrollCollapsed = false;
                h.scrollDirectionSeen = true;
                h.scrollEntryExpanded = false;
                h.scrollExpandReason = "点圆手动";
                Glass.log(spec.label() + ":点圆手动展开 Dock=展开 原生栏="
                        + (measuredHostVisible(h.bar) ? "显示" : "藏")
                        + " 选中格=" + h.selected);
            }
            // 点圆展开前先把原生栏再藏一遍：展开恢复 Dock 时
            // 原生栏不许露出来（Instagram alpha 写回另有钩子拦）。
            if (spec != null && spec.swipeDirectionCollapseTab()
                    && isScrollCollapseTab(h)) {
                hideNativeBar(h);
            }
            if (h.layer != null) h.layer.setFeedCollapsed(false);
            showDock(h);
            if (spec != null && spec.swipeDirectionCollapseTab()
                    && isScrollCollapseTab(h)) {
                h.tabCollapseLogged = "manual-expanded";
                Glass.log(spec.label() + ":Reels点圆手动展开 Dock=展开"
                        + " 选中格=" + h.selected
                        + " 原生栏=" + (measuredHostVisible(h.bar) ? "显示" : "藏")
                        + " 上滑再收圆，下滑保持展开");
            }
            h.autoCollapseResetReason = "点圆手动展开";
            updateAutoCollapse(h);
        };
        // 玻璃模糊采样：把窗口内容（除 Dock 自己和挡板外）画进 Kyant 图层。
        // 原生栏 alpha=0，画进去也是透明的，底色不会回来。
        Consumer<Canvas> painter = canvas -> paintHost(h, canvas);

        DockLayer layer = IsoDock.create(act, log, onTab,
                onFeedExpand, painter);
        if (layer == null) {
            Glass.warn(spec.label() + ":Compose 渲染器没起来，改用兜底玻璃层");
            layer = FallbackDock.create(act, log, onTab);
        }
        if (layer == null) {
            Glass.warn(spec.label() + ":两套渲染器都没起来，保留原生底栏");
            return;
        }
        h.layer = layer;
        // 挡板：盖住原生栏那一条吃触摸，防点中看不见的原生格子；Dock 在它上面。
        try {
            View shield = new View(act);
            shield.setBackgroundColor(android.graphics.Color.TRANSPARENT);
            shield.setClickable(true);
            h.decor.addView(shield, new FrameLayout.LayoutParams(0, 0));
            h.shield = shield;
        } catch (Throwable ignored) {}

        try {
            layer.view().setAlpha(0f); // 几何就绪前不显形，防首帧在顶部
            h.decor.addView(layer.view(), new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT));
            // 与 Muse 控制器一致：玻璃层明确在挡板之上。只在挂载时
            // 置顶一次，不在显隐/刷新时反复置顶盖住宿主弹层。
            layer.view().bringToFront();
            layer.setOnDraggingChanged(dragging -> {
                boolean nowDragging = Boolean.TRUE.equals(dragging);
                    // 按下瞬间就冻结并作废按下前已排队的刷新；松手回调
                    // 在切页回调之前先到（LiquidBottomTabs finally 先
                    // notifyDragging(false) 再 onSelected），所以松手后
                    // 还要继续冻结一段，补刷延后到高亮动画走完再做，
                    // 不许松手当帧/下一帧就 setTabs 抢动画。
                    h.dragging = nowDragging;
                    h.refreshGen++;
                    h.delayedRefreshAtMs = 0L;
                    h.refreshPending = true;
                    if (nowDragging) {
                        h.dragFreezeUntilMs = Long.MAX_VALUE;
                    } else {
                        h.dragFreezeUntilMs =
                                SystemClock.uptimeMillis() + DRAG_RELEASE_FREEZE_MS;
                        scheduleDelayedRefresh(h, DRAG_RELEASE_FREEZE_MS);
                    }
            });
        } catch (Throwable t) {
            Glass.warn(spec.label() + ":玻璃层挂不上窗口，保留原生栏 " + t);
            teardown(h, false);
            return;
        }

        HOLDERS.put(bar, h);
        hideNativeBar(h);

        bar.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (h.live && bar.getHeight() > 0) h.barHeightPx = bar.getHeight();
            if (h.live) {
                applyGeometry(h);
                refreshSoon(h);
            }
        });
        h.decor.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (h.live) applyGeometry(h);
        });

        // 首帧布局落定后再清一遍底色层（attach 时几何常为 0，色带判据会跳过）。
        h.decor.post(() -> { if (h.live && h.hostVisible) hideNativeBar(h); });
        refresh(h);
        applyGeometry(h);
        syncVisibility(h);
        // 不许假成功（2026-12-26 腾讯先锋：日志报已挂上，画面没Dock）。
        // 成功只在 verifyMount 验到 Dock 真在窗口里、可见、有格子有图标后才记。
        Glass.log(spec.label() + ":统一Dock挂载中，等待画面验真");
        verifyMount(h);
    }

    /**
     * 藏原生栏。去底色的家：逐层压透明 + 导航栏透明，不动高度/内容
     * 位置（pressTransparentBase 的家统一层不铺内容；没开的家只剩
     * 腾讯先锋/丝目老办法在各家分类里铺）。不去底色的家
     * （Instagram/京东）：只压原生栏 alpha，包装层/色带/内容/导航栏
     * 一律不碰。动作当刻把层名/位置/颜色/父链写进日志，清完再读
     * 一遍验真；没清净写哪层还在、颜色多少。
     */
    private static void hideNativeBar(Holder h) {
        boolean noBase = spec != null && spec.noBaseColor();
        if (!noBase) {
            clearBaseLayers(h);
            pullContentToBottom(h);
            applyTransparentNav(h);
            synchronized (HIDDEN) { HIDDEN.add(h.bar); }
        }
        String before = describeLayer(h.bar);
        h.applying = true;
        try {
            if (!noBase) h.bar.setBackground(null);
            h.bar.setAlpha(0f);
            ViewGroup.LayoutParams lp = h.bar.getLayoutParams();
            if (lp != null && lp.height != 0 && !noBase
                    && !(spec != null && spec.pressTransparentBase())) {
                if (!h.heightZeroed) h.origHeight = lp.height;
                lp.height = 0;
                h.bar.setLayoutParams(lp);
                h.heightZeroed = true;
            }
        } catch (Throwable ignored) {
        } finally {
            h.applying = false;
        }
        logBaseAction(h, h.bar, noBase ? "不去底色只藏原生栏" : "藏原生栏压透明",
                before, describeLayer(h.bar));
    }

    /** 一层的当场实测：类名#id 位置尺寸 背景色 alpha 父链。 */
    private static String describeLayer(View v) {
        if (v == null) return "null";
        int[] loc = new int[2];
        try { v.getLocationInWindow(loc); } catch (Throwable ignored) {}
        StringBuilder chain = new StringBuilder();
        View cur = v;
        for (int i = 0; i < 5 && cur != null; i++) {
            if (i > 0) chain.append('<');
            chain.append(cur.getClass().getSimpleName());
            String id = idName(cur);
            if (id != null) chain.append('#').append(id);
            Object par = cur.getParent();
            cur = par instanceof View ? (View) par : null;
        }
        return v.getClass().getName()
                + (idName(v) == null ? "" : "#" + idName(v))
                + " @" + loc[0] + "," + loc[1]
                + " " + v.getWidth() + "x" + v.getHeight()
                + " 背景=" + drawableDesc(v.getBackground())
                + " alpha=" + v.getAlpha()
                + " vis=" + v.getVisibility()
                + " 父链=" + chain;
    }

    private static String drawableDesc(Drawable d) {
        if (d == null) return "无";
        if (d instanceof ColorDrawable) {
            return "纯色0x" + Integer.toHexString(((ColorDrawable) d).getColor())
                    + "(" + d.getClass().getSimpleName() + ")";
        }
        return d.getClass().getName();
    }

    /**
     * 底色动作日志：同一层同一结果只记一次，宿主写回导致结果变了
     * 再记一行并写明哪层还在。只报结果的行不许有——必须带层名。
     */
    private static void logBaseAction(Holder h, View v, String action,
                                      String before, String after) {
        if (spec == null || v == null) return;
        // 去重键只认动作+背景+alpha+可见性，不认几何：腾讯先锋长高
        // 每帧几何都变，旧键把同一层同一结果记了 205 行刷屏。
        String state = action + "|" + drawableDesc(v.getBackground())
                + "|" + v.getAlpha() + "|" + v.getVisibility();
        synchronized (h.baseLogState) {
            if (state.equals(h.baseLogState.get(v))) return;
            h.baseLogState.put(v, state);
        }
        // 验真只说实测（2026-12-27 Instagram 日志：背景还在、只是
        // alpha=0，旧文案却写「背景已无」是假话）。三种实测分开写：
        // 背景真没了 / 背景还在但 alpha=0 不画 / 背景还在且会画。
        boolean bgGone = v.getBackground() == null;
        boolean bgInvisible = !bgGone && v.getAlpha() == 0f;
        // 长高/让位/清内边距不清背景，拿背景判没清净是假警告
        // （腾讯先锋 42 行：页面色留着是对的却报没清净）。
        boolean bgAction = action.contains("清背景")
                || action.contains("压透明") || action.contains("藏原生栏");
        boolean still = bgAction && !bgGone && !bgInvisible;
        String verdict = !bgAction
                ? " 验真:本动作不清背景，动作后实测见清后，背景="
                        + drawableDesc(v.getBackground()) + " alpha=" + v.getAlpha()
                : bgGone ? " 验真:背景已无"
                : bgInvisible ? " 验真:背景还在=" + drawableDesc(v.getBackground())
                        + "，alpha=0不画"
                        + (spec.noBaseColor() && v == h.bar
                                ? "（本家不去底色，只藏原生栏）" : "")
                : " 没清净:这一层背景还在=" + drawableDesc(v.getBackground())
                        + " alpha=" + v.getAlpha()
                        + "，宿主写回或写入钩子没拦住";
        String msg = spec.label() + ":底色动作 " + action
                + " 清前[" + before + "] 清后[" + after + "]" + verdict;
        if (still) Glass.warn(msg); else Glass.log(msg);
    }

    /**
     * 底色不只在原生栏自己身上（2026-12-26 腾讯先锋截图：栏藏了，Dock 后面
     * 还有一条底色）：栏外面的包装容器、栏旁边的纯色色带也会画。
     * 只动结构上明确属于底栏这一条的层：包装链（唯一可见子就是底栏这一支、
     * 高度不超过栏高 2.5 倍）清背景并归零；栏的直接兄弟里贴底的无字叶子
     * 色带清背景。页面内容层一个不碰。原值记账，拆时还。
     */
    private static void clearBaseLayers(Holder h) {
        try {
            int barH = barHeight(h);
            // 包装链
            View cur = h.bar;
            for (int level = 0; level < 4; level++) {
                Object po = cur.getParent();
                if (!(po instanceof ViewGroup)) break;
                ViewGroup parent = (ViewGroup) po;
                if (parent == h.decor || parent.getId() == android.R.id.content) break;
                if (parent.getHeight() > barH * 2.5f && parent.getHeight() > 0) break;
                int visible = 0;
                for (int i = 0; i < parent.getChildCount(); i++) {
                    View c = parent.getChildAt(i);
                    if (c != null && c.getVisibility() != View.GONE) visible++;
                }
                if (visible != 1) break;
                clearBg(h, parent);
                if (!(spec != null && spec.pressTransparentBase())) {
                    zeroHeight(h, parent);
                }
                cur = parent;
            }
            // 栏的直接兄弟色带：整宽、矮、无子无字、带背景
            Object po = h.bar.getParent();
            if (po instanceof ViewGroup) {
                ViewGroup parent = (ViewGroup) po;
                for (int i = 0; i < parent.getChildCount(); i++) {
                    View c = parent.getChildAt(i);
                    if (c == null || c == h.bar || c.getVisibility() == View.GONE) continue;
                    if (c instanceof ViewGroup && ((ViewGroup) c).getChildCount() > 0) continue;
                    if (c instanceof TextView
                            && ((TextView) c).getText() != null
                            && ((TextView) c).getText().length() > 0) continue;
                    if (c.getBackground() == null) continue;
                    if (parent.getWidth() > 0 && c.getWidth() < parent.getWidth() * 0.8f) continue;
                    if (c.getHeight() > barH * 1.5f) continue;
                    clearBg(h, c);
                }
            }
        } catch (Throwable ignored) {}
    }

    /** 原生栏高：实测/测量/布局参数任一有就用，都没有按 56dp 兜底（attach 时常为 0）。 */
    private static int barHeight(Holder h) {
        int bh = Math.max(h.barHeightPx, h.bar.getHeight());
        if (bh <= 0) bh = h.bar.getMeasuredHeight();
        if (bh <= 0 && h.origHeight > 0) bh = h.origHeight;
        if (bh <= 0) {
            bh = (int) (56 * h.act.getResources().getDisplayMetrics().density);
        } else {
            h.barHeightPx = bh;
        }
        return bh;
    }

    private static void clearBg(Holder h, View v) {
        synchronized (HIDDEN) { HIDDEN.add(v); }
        if (!h.clearedBg.containsKey(v)) h.clearedBg.put(v, v.getBackground());
        String before = describeLayer(v);
        h.applying = true;
        try {
            v.setBackground(null);
            // 旧版 SelfMask 同清前景和 tint；只清背景会留前景底色。
            try { v.setForeground(null); } catch (Throwable ignored) {}
            try { v.setBackgroundTintList(null); } catch (Throwable ignored) {}
        } catch (Throwable ignored) {
        } finally { h.applying = false; }
        logBaseAction(h, v, "压透明清背景", before, describeLayer(v));
    }

    private static void zeroHeight(Holder h, View v) {
        ViewGroup.LayoutParams lp = v.getLayoutParams();
        if (lp == null || lp.height == 0) return;
        if (!h.zeroedHeight.containsKey(v)) h.zeroedHeight.put(v, lp.height);
        lp.height = 0;
        try { v.setLayoutParams(lp); } catch (Throwable ignored) {}
    }

    /**
     * 内容铺到屏底：内容层底边停在原生栏上沿时，Dock 后面露的就是窗口底色。
     * 只在实测到「大块内容兄弟底边没到屏底、缺口不超过栏高+导航栏」时，
     * 给它负 bottomMargin 补齐缺口并清下内边距；已铺满的一律不动。
     * 只看底栏往上三层的兄弟，不扫页面。
     */
    private static void pullContentToBottom(Holder h) {
        try {
            if (h.noPull) return;
            if (spec != null && spec.pressTransparentBase()) return;
            if (h.pulledContent != null && h.pulledContent.isAttachedToWindow()) return;
            int screenH = h.decor.getHeight();
            int screenW = h.decor.getWidth();
            if (screenH <= 0 || screenW <= 0) return;
            int barH = barHeight(h);
            int maxGap = barH + navBottom(h) + (int) (48
                    * h.act.getResources().getDisplayMetrics().density);
            View cur = h.bar;
            for (int level = 0; level < 6; level++) {
                Object po = cur.getParent();
                if (!(po instanceof ViewGroup)) break;
                ViewGroup parent = (ViewGroup) po;
                for (int i = 0; i < parent.getChildCount(); i++) {
                    View c = parent.getChildAt(i);
                    if (c == null || c == cur || c == h.shield
                            || (h.layer != null && c == h.layer.view())) continue;
                    if (c.getVisibility() != View.VISIBLE) continue;
                    if (c.getClass().getName().toLowerCase(java.util.Locale.ROOT)
                            .contains("overlay")) continue;
                    int[] loc = new int[2];
                    c.getLocationInWindow(loc);
                    int[] dloc = new int[2];
                    h.decor.getLocationInWindow(dloc);
                    int bottom = loc[1] - dloc[1] + c.getHeight();
                    int gap = screenH - bottom;
                    if (c.getWidth() < screenW * 0.5f || c.getHeight() < screenH * 0.25f) continue;
                    if (gap > maxGap) continue;
                    if (gap <= 2) { h.pulledContent = c; return; }
                    ViewGroup.LayoutParams lp = c.getLayoutParams();
                    if (!(lp instanceof ViewGroup.MarginLayoutParams)) continue;
                    ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) lp;
                    if (!h.marginSaved.containsKey(c)) {
                        h.marginSaved.put(c, new int[]{mlp.bottomMargin});
                    }
                    int want = h.marginSaved.get(c)[0] - gap;
                    String pullBefore = describeLayer(c)
                            + " bottomMargin=" + mlp.bottomMargin
                            + " 内容底=" + bottom + "/" + screenH + " 缺口=" + gap;
                    if (mlp.bottomMargin != want) {
                        mlp.bottomMargin = want;
                        c.setLayoutParams(mlp);
                    }
                    int pb = c.getPaddingBottom();
                    if (pb > 0 && pb <= maxGap) {
                        if (!h.padSaved.containsKey(c)) {
                            h.padSaved.put(c, new int[]{pb,
                                    c instanceof ViewGroup
                                            && ((ViewGroup) c).getClipToPadding() ? 1 : 0});
                        }
                        c.setPadding(c.getPaddingLeft(), c.getPaddingTop(),
                                c.getPaddingRight(), 0);
                        if (c instanceof ViewGroup) ((ViewGroup) c).setClipToPadding(false);
                    }
                    h.pulledContent = c;
                    logBaseAction(h, c, "内容铺到屏底(老办法家)",
                            pullBefore, describeLayer(c)
                                    + " bottomMargin=" + mlp.bottomMargin);
                    return;
                }
                cur = parent;
                if (parent == h.decor) break;
            }
        } catch (Throwable ignored) {}
    }

    /** 系统导航栏透明：颜色/分隔线透明、关对比度保护、补画到导航栏下面的窗口位。 */
    private static void applyTransparentNav(Holder h) {
        try {
            Window w = h.act == null ? null : h.act.getWindow();
            if (w == null) return;
            if (!h.navSaved) {
                h.origNavColor = w.getNavigationBarColor();
                if (Build.VERSION.SDK_INT >= 28) h.origNavDivider = w.getNavigationBarDividerColor();
                if (Build.VERSION.SDK_INT >= 29) h.origNavContrast = w.isNavigationBarContrastEnforced();
                h.origWinFlags = w.getAttributes().flags;
                h.origSysUi = h.decor.getSystemUiVisibility();
                h.navSaved = true;
            }
            int cur = w.getNavigationBarColor();
            int navBefore = cur;
            if (cur != android.graphics.Color.TRANSPARENT) {
                h.origNavColor = cur;
                w.setNavigationBarColor(android.graphics.Color.TRANSPARENT);
            }
            if (Build.VERSION.SDK_INT >= 28
                    && w.getNavigationBarDividerColor() != android.graphics.Color.TRANSPARENT) {
                w.setNavigationBarDividerColor(android.graphics.Color.TRANSPARENT);
            }
            if (Build.VERSION.SDK_INT >= 29 && w.isNavigationBarContrastEnforced()) {
                w.setNavigationBarContrastEnforced(false);
            }
            WindowManager.LayoutParams lp = w.getAttributes();
            int flags = lp.flags;
            flags |= WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS;
            flags &= ~WindowManager.LayoutParams.FLAG_TRANSLUCENT_NAVIGATION;
            if (flags != lp.flags) {
                lp.flags = flags;
                w.setAttributes(lp);
            }
            int f = h.decor.getSystemUiVisibility();
            int want = f | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
            if (want != f) h.decor.setSystemUiVisibility(want);
            int navAfter = w.getNavigationBarColor();
            String navState = "nav|" + navBefore + ">" + navAfter;
            synchronized (h.baseLogState) {
                if (!navState.equals(h.baseLogState.get(h.decor))) {
                    h.baseLogState.put(h.decor, navState);
                    String msg = spec.label() + ":底色动作 导航栏压透明"
                            + " 清前色=0x" + Integer.toHexString(navBefore)
                            + " 清后色=0x" + Integer.toHexString(navAfter)
                            + " 窗口=" + h.act.getClass().getName()
                            + (navAfter == android.graphics.Color.TRANSPARENT
                                    ? " 验真:已透明"
                                    : " 没清净:导航栏色还在，宿主写回或窗口不对");
                    if (navAfter == android.graphics.Color.TRANSPARENT) {
                        Glass.log(msg);
                    } else {
                        Glass.warn(msg);
                    }
                }
            }
        } catch (Throwable ignored) {}
    }

    /** Dock 跟着原生隐藏时，导航栏还给宿主原样（二级页不许被改透明）。 */
    private static void restoreNavOnly(Holder h) {
        try {
            if (!h.navSaved || h.act == null || h.act.getWindow() == null) return;
            Window w = h.act.getWindow();
            w.setNavigationBarColor(h.origNavColor);
            if (Build.VERSION.SDK_INT >= 28) w.setNavigationBarDividerColor(h.origNavDivider);
            if (Build.VERSION.SDK_INT >= 29) w.setNavigationBarContrastEnforced(h.origNavContrast);
            h.navSaved = false;
        } catch (Throwable ignored) {}
    }

    private static void restoreBaseLayers(Holder h) {
        try {
            for (java.util.Map.Entry<View, Drawable> e : h.clearedBg.entrySet()) {
                synchronized (HIDDEN) { HIDDEN.remove(e.getKey()); }
                try { e.getKey().setBackground(e.getValue()); } catch (Throwable ignored) {}
            }
            h.clearedBg.clear();
            for (java.util.Map.Entry<View, Integer> e : h.zeroedHeight.entrySet()) {
                ViewGroup.LayoutParams lp = e.getKey().getLayoutParams();
                if (lp != null) {
                    lp.height = e.getValue();
                    try { e.getKey().setLayoutParams(lp); } catch (Throwable ignored) {}
                }
            }
            h.zeroedHeight.clear();
            for (java.util.Map.Entry<View, int[]> e : h.marginSaved.entrySet()) {
                ViewGroup.LayoutParams lp = e.getKey().getLayoutParams();
                if (lp instanceof ViewGroup.MarginLayoutParams) {
                    ((ViewGroup.MarginLayoutParams) lp).bottomMargin = e.getValue()[0];
                    try { e.getKey().setLayoutParams(lp); } catch (Throwable ignored) {}
                }
            }
            h.marginSaved.clear();
            for (java.util.Map.Entry<View, int[]> e : h.padSaved.entrySet()) {
                View v = e.getKey();
                try {
                    v.setPadding(v.getPaddingLeft(), v.getPaddingTop(),
                            v.getPaddingRight(), e.getValue()[0]);
                    if (v instanceof ViewGroup) {
                        ((ViewGroup) v).setClipToPadding(e.getValue()[1] == 1);
                    }
                } catch (Throwable ignored) {}
            }
            h.padSaved.clear();
            for (java.util.Map.Entry<View, Integer> e : h.topMarginSaved.entrySet()) {
                ViewGroup.LayoutParams lp = e.getKey().getLayoutParams();
                if (lp instanceof ViewGroup.MarginLayoutParams) {
                    ((ViewGroup.MarginLayoutParams) lp).topMargin = e.getValue();
                    try { e.getKey().setLayoutParams(lp); } catch (Throwable ignored) {}
                }
            }
            h.topMarginSaved.clear();
            for (java.util.Map.Entry<View, int[]> e : h.clipSaved.entrySet()) {
                if (e.getKey() instanceof ViewGroup) {
                    ViewGroup vg = (ViewGroup) e.getKey();
                    try {
                        vg.setClipChildren(e.getValue()[0] == 1);
                        vg.setClipToPadding(e.getValue()[1] == 1);
                    } catch (Throwable ignored) {}
                }
            }
            h.clipSaved.clear();
            h.pulledContent = null;
            if (h.navSaved && h.act != null && h.act.getWindow() != null) {
                Window w = h.act.getWindow();
                w.setNavigationBarColor(h.origNavColor);
                if (Build.VERSION.SDK_INT >= 28) w.setNavigationBarDividerColor(h.origNavDivider);
                if (Build.VERSION.SDK_INT >= 29) w.setNavigationBarContrastEnforced(h.origNavContrast);
                WindowManager.LayoutParams lp = w.getAttributes();
                if (lp.flags != h.origWinFlags) {
                    lp.flags = h.origWinFlags;
                    w.setAttributes(lp);
                }
                if (h.decor.getSystemUiVisibility() != h.origSysUi) {
                    h.decor.setSystemUiVisibility(h.origSysUi);
                }
                h.navSaved = false;
            }
        } catch (Throwable ignored) {}
    }

    /**
     * 底色实测汇报（日志说真话）：只报量到的数，不下没验过的结论。
     * 内容底边没到屏底或导航栏没透明，就明说没去净并记失败证据。
     */
    private static void reportBaseTruth(Holder h) {
        if (spec != null && spec.noBaseColor()) return;
        if (h.baseReported) return;
        h.baseReported = true;
        try {
            Window w = h.act == null ? null : h.act.getWindow();
            int nav = w == null ? 0 : w.getNavigationBarColor();
            boolean navClear = nav == android.graphics.Color.TRANSPARENT;
            int screenH = h.decor.getHeight();
            if (!navClear && !h.baseRetried) {
                h.baseRetried = true;
                h.baseReported = false;
                applyTransparentNav(h);
                h.layer.view().postOnAnimation(() -> { if (h.live) reportBaseTruth(h); });
                return;
            }
            int contentBottom = measureContentBottom(h);
            int gap = contentBottom >= 0 ? screenH - contentBottom : -1;
            float density = h.act.getResources().getDisplayMetrics().density;
            boolean paved = gap >= 0 && gap <= 2 * density;
            String detail = "导航栏=" + (navClear ? "透明"
                    : "未透明(0x" + Integer.toHexString(nav) + ")")
                    + " 内容底=" + (contentBottom >= 0 ? contentBottom + "/" + screenH
                            : "未铺(没找到可铺内容层)")
                    + " 露出底条=" + (gap >= 0 ? gap + "px"
                            : "量不到(没找到内容层)")
                    + " 清过的层=" + clearedLayerNames(h)
                    + " 还在的层=" + remainingLayerNames(h)
                    + " 原生栏alpha=" + h.bar.getAlpha()
                    + " 原生栏背景=" + (h.bar.getBackground() == null ? "无" : "还在")
                    + ancestorWindowTruthExternal(h.bar);
            boolean barDrawn = h.bar.getBackground() != null && h.bar.getAlpha() > 0.01f;
            // 压透明不动高度的家：内容底停原生位置是预期，不按铺满判失败；
            // 底色层压没压净由本家复查日志逐层报，这里只判导航栏/原生栏。
            boolean pressMode = spec != null && spec.pressTransparentBase();
            if (pressMode) detail += " 模式=压透明不动高度(内容底原生)";
            if (pressMode && navClear && !barDrawn) {
                // 压透明家内容底停原生位置，窗口背景压没压净只有本家
                // 复查知道；这里不许报验真通过（0.2.170 腾讯先锋日志
                // 窗口没压掉却报通过，就是假成功），等本家复查行判定。
                Glass.log(spec.label() + ":底色待本家复查判定 " + detail
                        + " 窗口背景以本家复查为准");
            } else if (navClear && paved && !barDrawn
                    && ancestorWindowCleanExternal(h.bar)) {
                Glass.log(spec.label() + ":底色验真通过 " + detail);
                Evidence.ok("底色", 0L, "unified-dock", spec.label() + " " + detail);
            } else {
                Glass.warn(spec.label() + ":底色没去净 " + detail);
                Evidence.fail("底色", 0L, "unified-dock", spec.label() + " " + detail);
            }
        } catch (Throwable t) {
            Glass.warn(spec.label() + ":底色验真失败 " + t);
        }
    }

    private static String clearedLayerNames(Holder h) {
        StringBuilder sb = new StringBuilder();
        for (View v : h.clearedBg.keySet()) {
            if (sb.length() > 0) sb.append(';');
            sb.append(describeLayer(v));
        }
        return sb.length() == 0 ? "无" : sb.toString();
    }

    private static String remainingLayerNames(Holder h) {
        StringBuilder sb = new StringBuilder();
        for (View v : h.clearedBg.keySet()) {
            if (v.getBackground() == null) continue;
            if (sb.length() > 0) sb.append(';');
            sb.append(describeLayer(v)).append(" 原因=背景被写回或没拦住");
        }
        if (h.bar.getBackground() != null && h.bar.getAlpha() > 0.01f) {
            if (sb.length() > 0) sb.append(';');
            sb.append(describeLayer(h.bar)).append(" 原因=原生栏背景/alpha还在");
        }
        return sb.length() == 0 ? "无" : sb.toString();
    }

    /** 实测内容层底边：底栏往上六层里最大的可见内容兄弟底边（不扫页面）。 */
    private static int measureContentBottom(Holder h) {
        int screenH = h.decor.getHeight();
        int screenW = h.decor.getWidth();
        int best = -1;
        View cur = h.bar;
        for (int level = 0; level < 6; level++) {
            Object po = cur.getParent();
            if (!(po instanceof ViewGroup)) break;
            ViewGroup parent = (ViewGroup) po;
            for (int i = 0; i < parent.getChildCount(); i++) {
                View c = parent.getChildAt(i);
                if (c == null || c == cur || c == h.shield
                        || (h.layer != null && c == h.layer.view())) continue;
                if (c.getVisibility() != View.VISIBLE) continue;
                if (c.getWidth() < screenW * 0.5f || c.getHeight() < screenH * 0.25f) continue;
                int[] loc = new int[2];
                c.getLocationInWindow(loc);
                int[] dloc = new int[2];
                h.decor.getLocationInWindow(dloc);
                int bottom = loc[1] - dloc[1] + c.getHeight();
                if (bottom > best && bottom <= screenH + barHeight(h)) best = bottom;
            }
            cur = parent;
            if (parent == h.decor) break;
        }
        return best;
    }

    /**
     * 本家机制清一层的背景：登记进写入钩子拦截表（宿主切页写回直接吞），
     * 原背景记账，拆除时由 restoreBaseLayers 还原。自己清不被钩子吞。
     */
    public static boolean clearBgExternal(View bar, View v) {
        Holder h = HOLDERS.get(bar);
        if (h == null || v == null) return false;
        clearBg(h, v);
        return v.getBackground() == null;
    }

    /**
     * 本家机制把一层底色完全压透明：背景清掉并登记进写入钩子拦截表
     * （宿主写回直接吞），原背景记账拆除时还原。背景本来就是空的也
     * 登记，防宿主切页时才写上底色。只压背景，不动高度/边距/位置。
     * 返回实测背景是否已透明（空）。
     */
    public static boolean pressTransparentExternal(View bar, View v) {
        Holder h = HOLDERS.get(bar);
        if (h == null || v == null) return false;
        clearBg(h, v);
        return v.getBackground() == null;
    }

    /** 本家机制清一层的下内边距（页面给原生栏预留的那截）；原值记账拆时还。 */
    public static boolean clearBottomPaddingExternal(View bar, View v, int maxPx) {
        Holder h = HOLDERS.get(bar);
        if (h == null || v == null) return false;
        int pb = v.getPaddingBottom();
        if (pb <= 0 || pb > maxPx) return false;
        if (!h.padSaved.containsKey(v)) {
            h.padSaved.put(v, new int[]{pb,
                    v instanceof ViewGroup && ((ViewGroup) v).getClipToPadding() ? 1 : 0});
        }
        v.setPadding(v.getPaddingLeft(), v.getPaddingTop(), v.getPaddingRight(), 0);
        if (v instanceof ViewGroup) ((ViewGroup) v).setClipToPadding(false);
        return v.getPaddingBottom() == 0;
    }

    /**
     * 本家机制把祖先链一层拉满到父层底：下内边距/下边距归零、高度
     * MATCH_PARENT。宿主窗口链常在 content 上面那层留导航栏内边距，
     * 内容链短一截、屏底透窗口底色；只清 content 以下清不到那层。
     * 原值记账，拆除时由 restoreBaseLayers 还原。返回是否已拉满。
     */
    public static boolean stretchToParentBottomExternal(View bar, View v) {
        Holder h = HOLDERS.get(bar);
        if (h == null || v == null) return false;
        try {
            Object po = v.getParent();
            if (!(po instanceof View)) return false;
            int parentH = ((View) po).getHeight();
            if (parentH <= 0) return false;
            int pb = v.getPaddingBottom();
            if (pb > 0) {
                if (!h.padSaved.containsKey(v)) {
                    h.padSaved.put(v, new int[]{pb,
                            v instanceof ViewGroup
                                    && ((ViewGroup) v).getClipToPadding() ? 1 : 0});
                }
                v.setPadding(v.getPaddingLeft(), v.getPaddingTop(),
                        v.getPaddingRight(), 0);
            }
            ViewGroup.LayoutParams lp = v.getLayoutParams();
            if (lp != null) {
                boolean change = false;
                if (lp instanceof ViewGroup.MarginLayoutParams) {
                    ViewGroup.MarginLayoutParams mlp =
                            (ViewGroup.MarginLayoutParams) lp;
                    if (!h.marginSaved.containsKey(v)) {
                        h.marginSaved.put(v, new int[]{mlp.bottomMargin});
                    }
                    if (mlp.bottomMargin != 0) {
                        mlp.bottomMargin = 0;
                        change = true;
                    }
                }
                if (!h.zeroedHeight.containsKey(v)) {
                    h.zeroedHeight.put(v, lp.height);
                }
                if (lp.height != ViewGroup.LayoutParams.MATCH_PARENT) {
                    lp.height = ViewGroup.LayoutParams.MATCH_PARENT;
                    change = true;
                }
                if (change) v.setLayoutParams(lp);
            }
            return v.getTop() + v.getHeight() >= parentH - 2
                    || v.getPaddingBottom() == 0;
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * 复查验真范围（2026-12-27 QQ 假话：复查只验原生栏背景/alpha/
     * 导航栏就报干净，父链各层和窗口背景没记没验，画面底色还在）。
     * 这里逐层实测父链全部层（到 decor 为止）+ decor 背景 + 窗口
     * 背景，名字/位置/背景色/alpha 全写出来；还在画的层单独列。
     * 只量不改，清哪层仍是本家自己的事。
     */
    public static String ancestorWindowTruthExternal(View bar) {
        Holder h = HOLDERS.get(bar);
        StringBuilder sb = new StringBuilder("父链逐层=[");
        StringBuilder drawn = new StringBuilder();
        View cur = bar;
        boolean first = true;
        for (int i = 0; i < 12 && cur != null; i++) {
            if (!first) sb.append(';');
            first = false;
            sb.append(describeLayer(cur));
            if (cur != bar && cur.getBackground() != null
                    && cur.getAlpha() > 0.01f
                    && cur.getVisibility() == View.VISIBLE) {
                if (drawn.length() > 0) drawn.append(';');
                drawn.append(cur.getClass().getSimpleName())
                        .append(idName(cur) == null ? "" : "#" + idName(cur))
                        .append("背景=").append(drawableDesc(cur.getBackground()))
                        .append(" alpha=").append(cur.getAlpha());
            }
            if (h != null && cur == h.decor) break;
            Object p = cur.getParent();
            cur = p instanceof View ? (View) p : null;
        }
        sb.append(']');
        Window w = h != null && h.act != null ? h.act.getWindow() : null;
        Drawable winBg = null;
        try {
            if (w != null) winBg = w.getDecorView().getBackground();
        } catch (Throwable ignored) {
        }
        sb.append(" 窗口背景=").append(drawableDesc(winBg));
        int contentBottom = h != null ? measureContentBottom(h) : -1;
        int screenH = h != null ? h.decor.getHeight() : 0;
        int gap = contentBottom >= 0 && screenH > 0
                ? screenH - contentBottom : -1;
        sb.append(" 内容底=").append(contentBottom >= 0
                ? contentBottom + "/" + screenH : "量不到")
                .append(" 露出底条=").append(gap >= 0 ? gap + "px" : "量不到");
        // 窗口背景只在内容没铺满、露出底条时才看得见；铺满时只记不判。
        if (gap > 2 && winBg != null && !(winBg instanceof ColorDrawable
                && ((ColorDrawable) winBg).getColor()
                        == android.graphics.Color.TRANSPARENT)) {
            if (drawn.length() > 0) drawn.append(';');
            drawn.append("窗口背景=").append(drawableDesc(winBg));
        }
        sb.append(" 还在画的层=").append(drawn.length() == 0 ? "无" : drawn);
        return sb.toString();
    }

    /** 父链+窗口是否真干净：还在画的层为空才算（与上面同一实测）。 */
    public static boolean ancestorWindowCleanExternal(View bar) {
        return ancestorWindowTruthExternal(bar).endsWith("还在画的层=无");
    }

    /** 本家机制重压导航栏透明（宿主切页写回/主题色后复查）；返回实测导航栏色。 */
    public static int reapplyTransparentNavExternal(View bar) {
        Holder h = HOLDERS.get(bar);
        if (h == null || !h.live) return 0;
        if (!h.hostVisible) return 0;
        applyTransparentNav(h);
        Window w = h.act == null ? null : h.act.getWindow();
        return w == null ? 0 : w.getNavigationBarColor();
    }

    private static String scrollSource(Holder h, boolean surface) {
        if (surface) return h.selected == 1 ? "Shorts格" : "首页信息流进Shorts";
        if (h.selected == 0) return "首页";
        return "选中格" + h.selected;
    }

    /**
     * 滑动方向信号（收圆总规则）：视频区上滑收圆、下滑展开；
     * 非视频区上滑收圆、下滑不展开，到顶部区域才展开，点圆手动
     * 展开后下滑保持展开。进视频区不直接收圆。
     */
    public static boolean onScrollDirectionExternal(Activity act, boolean up, int dyPx) {
        if (spec == null || !spec.scrollDirectionCollapse() || act == null) return false;
        Holder h = null;
        for (Holder cand : new ArrayList<>(HOLDERS.values())) {
            if (cand != null && cand.live && cand.act == act) { h = cand; break; }
        }
        if (h == null || h.layer == null) {
            Glass.warnOnce("scroll-dir-noholder-" + spec.pkg(),
                    spec.label() + ":滑动方向信号没受理，原因=Dock 还没挂上 方向="
                            + (up ? "上滑" : "下滑") + " dy=" + dyPx + "px");
            return false;
        }
        boolean surface = scrollSurfaceSignalVisible();
        boolean eligible = surface || isScrollCollapseTab(h);
        String source = scrollSource(h, surface);
        if (!eligible) {
            Glass.log(spec.label() + ":滑动方向未采用 来源=" + source
                    + " 方向=" + (up ? "上滑" : "下滑")
                    + " dy=" + dyPx + "px 原因=不在收圆界面"
                    + " 原生栏=" + (measuredHostVisible(h.bar) ? "显示" : "藏")
                    + " 选中格=" + h.selected + " 视频区=" + surface);
            return false;
        }
        boolean home = h.selected == 0 && !surface;
        if (!up && home) {
            String dockBefore = h.layer.view().getVisibility() != View.VISIBLE
                    ? "全藏" : h.collapsed ? "收成圆" : "展开";
            String expandReasonBefore = h.scrollExpandReason;
            String measured = scrollTopMeasured();
            if (measured == null) {
                Glass.warn(spec.label() + ":" + source
                        + "下滑没实测到列表信号，不能判断是否到顶部，"
                        + "Dock 不自动展开 dy=" + dyPx + "px");
                return true;
            }
            if (measured.contains("到顶=true")) {
                h.scrollCollapsed = false;
                h.scrollDirectionSeen = true;
                h.scrollEntryExpanded = false;
                if (!"点圆手动".equals(expandReasonBefore)) {
                    h.scrollExpandReason = "滑到顶部";
                }
                syncVisibility(h);
                Glass.log(spec.label() + ":" + source + "滑到顶部自动展开 dy="
                        + dyPx + "px " + measured
                        + " Dock前=" + dockBefore
                        + " Dock后=" + (h.collapsed ? "收成圆" : "展开"));
            } else if (!h.scrollCollapsed
                    && "点圆手动".equals(expandReasonBefore)) {
                h.scrollCollapsed = false;
                h.scrollDirectionSeen = true;
                h.scrollEntryExpanded = false;
                syncVisibility(h);
                Glass.log(spec.label() + ":" + source
                        + "手动展开后下滑保持展开 dy=" + dyPx + "px " + measured);
            } else {
                h.scrollCollapsed = true;
                h.scrollDirectionSeen = true;
                h.scrollEntryExpanded = false;
                h.scrollCollapseReason = "下滑没到顶部";
                syncVisibility(h);
                Glass.log(spec.label() + ":" + source
                        + "下滑没到顶部收圆/保持圆 dy=" + dyPx + "px " + measured);
            }
            return true;
        }
        h.scrollCollapsed = up;
        h.scrollDirectionSeen = true;
        h.scrollEntryExpanded = false;
        if (up) {
            h.scrollCollapseReason = "上滑";
            if (home) h.scrollExpandReason = "上滑收圆";
        } else {
            h.scrollExpandReason = "下滑";
        }
        if (surface) {
            h.autoCollapseResetReason = up ? "视频区上滑" : "视频区下滑展开";
        }
        syncVisibility(h);
        Glass.log(spec.label() + ":滑动方向 来源=" + source
                + " 方向=" + (up ? "上滑" : "下滑")
                + " dy=" + dyPx + "px 原生栏=" + (h.hostVisible ? "显示" : "藏")
                + " 选中格=" + h.selected + " 视频区=" + surface
                + " Dock=" + (h.layer.view().getVisibility() != View.VISIBLE
                        ? "全藏" : h.collapsed ? "收成圆" : "展开"));
        return true;
    }

    /**
     * Reels 滑动方向信号（Instagram 本家触摸旁观实测）：只在选中
     * Reels 格、原生栏显示时受理。上滑收圆，
     * 下滑展开；进入 Reels 本身不走这里，所以刚进入保持展开。
     * 返回 false 表示这一手势不该再判定（不在 Reels 或全藏中）。
     */
    public static boolean onTabSwipeDirectionExternal(Activity act,
            boolean up, int dyPx) {
        if (spec == null || !spec.swipeDirectionCollapseTab() || act == null) {
            return false;
        }
        Holder h = null;
        for (Holder cand : new ArrayList<>(HOLDERS.values())) {
            if (cand != null && cand.live && cand.act == act) { h = cand; break; }
        }
        if (h == null || h.layer == null) {
            Glass.warnOnce("reels-swipe-noholder-" + spec.pkg(),
                    spec.label() + ":Reels滑动方向信号没受理，原因=Dock 还没挂上"
                            + " 方向=" + (up ? "上滑" : "下滑")
                            + " dy=" + dyPx + "px");
            return false;
        }
        if (!isScrollCollapseTab(h) || !measuredHostVisible(h.bar)) {
            Glass.log(spec.label() + ":Reels滑动方向未采用 方向="
                    + (up ? "上滑" : "下滑") + " dy=" + dyPx + "px 原因="
                    + (!isScrollCollapseTab(h) ? "不在Reels格"
                            : "原生栏藏着的二级页")
                    + " 选中格=" + h.selected
                    + " 原生栏=" + (measuredHostVisible(h.bar) ? "显示" : "藏"));
            return false;
        }
        boolean before = h.tabSwipeCollapsed;
        h.tabSwipeCollapsed = up;
        h.tabCollapseManualExpanded = false;
        h.tabCollapseReason = up ? "上滑" : "下滑";
        h.autoCollapseResetReason = up ? "视频区上滑" : "视频区下滑展开";
        syncVisibility(h);
        if (before != up) {
            Glass.log(spec.label() + ":Reels" + (up ? "上滑" : "下滑")
                    + " Dock=" + (h.collapsed ? "收成圆" : "展开")
                    + " dy=" + dyPx + "px 选中格=" + h.selected
                    + " 原生栏=" + (h.hostVisible ? "显示" : "藏"));
        }
        return true;
    }

    /**
     * YouTube 首页到顶即时判定（只受理首页）：下滑过程中宿主处理完
     * 本帧触摸后、以及抬手惯性每一帧后调用，列表一到顶部同帧展开，
     * 不等抬手后延迟复查。没到顶部不展开。视频区不受理。
     * 返回 0=不受理/停，
     * 1=已展开，2=首页收圆中但还没到顶、调用方可继续逐帧查。
     */
    public static int onHomeScrollTopImmediateExternal(Activity act,
            long downStartAt, long eventAt, String phase) {
        if (spec == null || !spec.scrollDirectionCollapse() || act == null) return 0;
        Holder h = null;
        for (Holder cand : new ArrayList<>(HOLDERS.values())) {
            if (cand != null && cand.live && cand.act == act) { h = cand; break; }
        }
        if (h == null || h.layer == null || !h.scrollCollapsed) return 0;
        boolean surface = scrollSurfaceSignalVisible();
        boolean home = h.selected == 0 && !surface;
        if (!home) return 0;
        if (downStartAt > 0 && h.homeTopDownStartAt != downStartAt) {
            h.homeTopDownStartAt = downStartAt;
            Glass.log(spec.label() + ":首页下滑开始 时刻=" + downStartAt
                    + " 阶段=" + phase + " Dock=收成圆");
        }
        String measured = scrollTopMeasured();
        if (measured == null) {
            if (h.homeTopWarnedFor != downStartAt) {
                h.homeTopWarnedFor = downStartAt;
                Glass.warn(spec.label() + ":首页到顶即时判定没实测到列表信号，"
                        + "不能判断是否到顶部，Dock 不自动展开 阶段=" + phase);
            }
            return 2;
        }
        if (!measured.contains("到顶=true")) return 2;
        long topAt = SystemClock.uptimeMillis();
        h.scrollCollapsed = false;
        h.scrollDirectionSeen = true;
        h.scrollEntryExpanded = false;
        h.scrollExpandReason = "滑到顶部";
        syncVisibility(h);
        long expandAt = SystemClock.uptimeMillis();
        long detectDelay = eventAt > 0 ? topAt - eventAt : 0;
        long expandDelay = expandAt - topAt;
        Glass.log(spec.label() + ":首页滑到顶部自动展开 阶段=" + phase
                + " " + measured + " 原生栏=" + (h.hostVisible ? "显示" : "藏")
                + " Dock=" + (h.collapsed ? "收成圆" : "展开")
                + " 下滑开始时刻=" + downStartAt + " 到顶时刻=" + topAt
                + " 展开时刻=" + expandAt
                + " 触发到判定延迟=" + detectDelay + "ms"
                + " 到顶到展开延迟=" + expandDelay + "ms"
                + " 下滑开始到展开=" + (downStartAt > 0
                        ? (expandAt - downStartAt) + "ms" : "未知"));
        if (detectDelay > 50 || expandDelay > 50) {
            Glass.warn(spec.label() + ":首页到顶展开延迟明显 阶段=" + phase
                    + " 触发到判定延迟=" + detectDelay + "ms"
                    + " 到顶到展开延迟=" + expandDelay + "ms");
        }
        return 1;
    }

    /**
     * 列表到顶复查（手指抬起后惯性滑到顶部时调用）：非视频区
     * Dock 收成圆时受理，实测列表不能再往上滚才自动展开。
     */
    public static boolean onScrollTopCheckExternal(Activity act) {
        if (spec == null || !spec.scrollDirectionCollapse() || act == null) return false;
        Holder h = null;
        for (Holder cand : new ArrayList<>(HOLDERS.values())) {
            if (cand != null && cand.live && cand.act == act) { h = cand; break; }
        }
        if (h == null || h.layer == null || !h.scrollCollapsed) return false;
        boolean surface = scrollSurfaceSignalVisible();
        boolean home = h.selected == 0 && !surface;
        if (!home) return false;
        String source = scrollSource(h, surface);
        String measured = scrollTopMeasured();
        if (measured == null) {
            Glass.warn(spec.label() + ":" + source
                    + "到顶复查没实测到列表信号，不能判断是否到顶部，"
                    + "Dock 不自动展开");
            return false;
        }
        if (!measured.contains("到顶=true")) return false;
        long topAt = SystemClock.uptimeMillis();
        h.scrollCollapsed = false;
        h.scrollDirectionSeen = true;
        h.scrollEntryExpanded = false;
        h.scrollExpandReason = "滑到顶部";
        syncVisibility(h);
        long expandAt = SystemClock.uptimeMillis();
        Glass.log(spec.label() + ":" + source + "滑到顶部自动展开（抬手后复查） "
                + measured + " 原生栏=" + (h.hostVisible ? "显示" : "藏")
                + " Dock=" + (h.collapsed ? "收成圆" : "展开")
                + " 下滑开始时刻=" + h.homeTopDownStartAt
                + " 到顶时刻=" + topAt
                + " 展开时刻=" + expandAt);
        Glass.warn(spec.label() + ":首页到顶展开走了抬手后延迟复查兜底，"
                + "即时判定没先抓到 下滑开始时刻=" + h.homeTopDownStartAt
                + " 展开时刻=" + expandAt);
        return !h.collapsed;
    }

    /** 实测非视频区列表是否到顶部区域：不能再往上滚才算到顶。 */
    private static String scrollTopMeasured() {
        synchronized (SCROLL_TOP_SIGNALS) {
            View best = null;
            int shown = 0;
            for (View v : SCROLL_TOP_SIGNALS) {
                if (v == null || !v.isAttachedToWindow() || !v.isShown()
                        || v.getHeight() <= 0) continue;
                shown++;
                if (best == null) best = v;
            }
            if (best == null) return null;
            String sigId = "?";
            try { sigId = best.getResources().getResourceEntryName(best.getId()); }
            catch (Throwable ignored) {}
            boolean canUp = best.canScrollVertically(-1);
            return "列表id=" + sigId + " 类=" + best.getClass().getName()
                    + " 显示中列表=" + shown
                    + " 列表scrollY=" + best.getScrollY()
                    + " 能上滚=" + canUp
                    + " 能下滚=" + best.canScrollVertically(1)
                    + " 到顶=" + !canUp;
        }
    }

    /**
     * 本家机制内容铺底保原生位置（只腾讯先锋/丝目等老办法家调用）：
     * 内容层下边距归零伸到屏底，下内边距补回原生栏那截。bgColor
     * 参数保留兼容旧调用但不再刷色冒充去净。原值记账拆时还。
     */
    public static void paveContentWithPaddingExternal(View bar, View content,
                                                      int bottomPadPx, int bgColor) {
        Holder h = HOLDERS.get(bar);
        if (h == null || content == null) return;
        h.noPull = true;
        try {
            ViewGroup.LayoutParams lp = content.getLayoutParams();
            if (lp instanceof ViewGroup.MarginLayoutParams) {
                ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) lp;
                if (!h.marginSaved.containsKey(content)) {
                    h.marginSaved.put(content, new int[]{mlp.bottomMargin});
                }
                if (mlp.bottomMargin != 0) {
                    mlp.bottomMargin = 0;
                    content.setLayoutParams(mlp);
                }
            }
            if (!h.padSaved.containsKey(content)) {
                h.padSaved.put(content, new int[]{content.getPaddingBottom(),
                        content instanceof ViewGroup
                                && ((ViewGroup) content).getClipToPadding() ? 1 : 0});
            }
            if (content.getPaddingBottom() != bottomPadPx) {
                content.setPadding(content.getPaddingLeft(), content.getPaddingTop(),
                        content.getPaddingRight(), bottomPadPx);
            }
            if (content instanceof ViewGroup) {
                ((ViewGroup) content).setClipToPadding(false);
            }
            h.pulledContent = content;
        } catch (Throwable ignored) {}
    }

    /**
     * 腾讯先锋老办法让位（只本家调用）：原生栏上边距负一栏高，内容
     * 权重区伸到屏底；栏本身尺寸/位置记账不变、只透明。动作当刻
     * 记层名/边距，清完再读验真。
     */
    public static boolean yieldBarTopMarginExternal(View bar, int barH) {
        Holder h = HOLDERS.get(bar);
        if (h == null || bar == null || barH <= 0) return false;
        ViewGroup.LayoutParams lp = bar.getLayoutParams();
        if (!(lp instanceof ViewGroup.MarginLayoutParams)) return false;
        ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) lp;
        if (!h.topMarginSaved.containsKey(bar)) {
            h.topMarginSaved.put(bar, mlp.topMargin);
        }
        int want = h.topMarginSaved.get(bar) - barH;
        String before = describeLayer(bar) + " topMargin=" + mlp.topMargin;
        if (mlp.topMargin != want) {
            mlp.topMargin = want;
            bar.setLayoutParams(mlp);
        }
        logBaseAction(h, bar, "老办法栏负上边距让位", before,
                describeLayer(bar) + " topMargin=" + mlp.topMargin);
        return mlp.topMargin == want;
    }

    /**
     * 腾讯先锋老办法内容让位（只本家调用）：内容层负下边距伸到栏
     * 下面，下内边距清掉、clip 打开，列表真像素到 Dock 后面；
     * 不补内边距、不拉伸高度，内容位置靠负边距保持原生。
     */
    public static boolean yieldContentBottomMarginExternal(
            View bar, View content, int barH) {
        Holder h = HOLDERS.get(bar);
        if (h == null || content == null || barH <= 0) return false;
        ViewGroup.LayoutParams lp = content.getLayoutParams();
        if (!(lp instanceof ViewGroup.MarginLayoutParams)) return false;
        ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) lp;
        if (!h.marginSaved.containsKey(content)) {
            h.marginSaved.put(content, new int[]{mlp.bottomMargin});
        }
        int want = h.marginSaved.get(content)[0] - barH;
        String before = describeLayer(content)
                + " bottomMargin=" + mlp.bottomMargin
                + " paddingBottom=" + content.getPaddingBottom();
        if (mlp.bottomMargin != want) {
            mlp.bottomMargin = want;
            content.setLayoutParams(mlp);
        }
        int pb = content.getPaddingBottom();
        if (pb > 0 && pb <= barH * 2) {
            if (!h.padSaved.containsKey(content)) {
                h.padSaved.put(content, new int[]{pb,
                        content instanceof ViewGroup
                                && ((ViewGroup) content).getClipToPadding() ? 1 : 0});
            }
            content.setPadding(content.getPaddingLeft(), content.getPaddingTop(),
                    content.getPaddingRight(), 0);
        }
        if (content instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) content;
            if (!h.clipSaved.containsKey(content)) {
                h.clipSaved.put(content, new int[]{
                        g.getClipChildren() ? 1 : 0,
                        g.getClipToPadding() ? 1 : 0});
            }
            g.setClipChildren(false);
            g.setClipToPadding(false);
        }
        h.pulledContent = content;
        logBaseAction(h, content, "老办法内容负下边距让位", before,
                describeLayer(content) + " bottomMargin=" + mlp.bottomMargin
                        + " paddingBottom=" + content.getPaddingBottom());
        return mlp.bottomMargin == want;
    }

    /** 老办法 bleed：滚动层下内边距清零+clip 打开，原值记账。 */
    public static boolean clearScrollBottomPaddingExternal(View bar, View v) {
        Holder h = HOLDERS.get(bar);
        if (h == null || v == null) return false;
        String before = describeLayer(v)
                + " paddingBottom=" + v.getPaddingBottom();
        int pb = v.getPaddingBottom();
        if (pb > 0) {
            if (!h.padSaved.containsKey(v)) {
                h.padSaved.put(v, new int[]{pb,
                        v instanceof ViewGroup
                                && ((ViewGroup) v).getClipToPadding() ? 1 : 0});
            }
            v.setPadding(v.getPaddingLeft(), v.getPaddingTop(),
                    v.getPaddingRight(), 0);
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            if (!h.clipSaved.containsKey(v)) {
                h.clipSaved.put(v, new int[]{
                        g.getClipChildren() ? 1 : 0,
                        g.getClipToPadding() ? 1 : 0});
            }
            g.setClipChildren(false);
            g.setClipToPadding(false);
        }
        logBaseAction(h, v, "老办法滚动层清下内边距", before,
                describeLayer(v) + " paddingBottom=" + v.getPaddingBottom());
        return v.getPaddingBottom() == 0;
    }

    /**
     * 老办法 grow：全宽容器显式高度长到屏底，原高度记账拆除还原。
     * 是否长、长哪层由本家判据决定，统一层只执行并记名日志。
     */
    public static boolean growHeightToScreenExternal(
            View bar, View v, int screenH) {
        Holder h = HOLDERS.get(bar);
        if (h == null || v == null || screenH <= 0) return false;
        int[] loc = new int[2];
        v.getLocationInWindow(loc);
        int[] dloc = new int[2];
        h.decor.getLocationInWindow(dloc);
        int top = loc[1] - dloc[1];
        // 已长到屏底（差≤2px 是取整）就停手：再改高度只会触发布局
        // 反馈、顶部漂移、日志刷屏，内容位置还可能被顶走。
        if (top + v.getHeight() >= screenH - 2) return true;
        int want = screenH - top;
        if (want <= 0) return false;
        ViewGroup.LayoutParams lp = v.getLayoutParams();
        if (lp == null) return false;
        if (!h.zeroedHeight.containsKey(v)) h.zeroedHeight.put(v, lp.height);
        String before = describeLayer(v) + " lpHeight=" + lp.height;
        if (lp.height != want) {
            lp.height = want;
            v.setLayoutParams(lp);
        }
        logBaseAction(h, v, "老办法容器长到屏底", before,
                describeLayer(v) + " lpHeight=" + lp.height);
        return lp.height == want;
    }

    private static void restoreNativeBar(Holder h) {
        restoreBaseLayers(h);
        synchronized (HIDDEN) { HIDDEN.remove(h.bar); }
        h.applying = true;
        try {
            ViewGroup.LayoutParams lp = h.bar.getLayoutParams();
            if (lp != null && h.heightZeroed) {
                lp.height = h.origHeight;
                h.bar.setLayoutParams(lp);
                h.heightZeroed = false;
            }
            h.bar.setAlpha(h.origAlpha);
            h.bar.setBackground(h.origBg);
            // 连父层跟显隐的家：父层藏着不等于栏本身 GONE，
            // 拆除时还栏自己原来的 visibility，不替宿主改。
            h.bar.setVisibility(spec != null && spec.followBarAncestors()
                    ? h.origVisibility
                    : (h.hostVisible ? View.VISIBLE : View.GONE));
        } catch (Throwable ignored) {
        } finally {
            h.applying = false;
        }
    }

    private static void teardown(Holder h, boolean restoreBar) {
        h.live = false;
        h.autoCollapseArmed = false;
        h.autoCollapseGen++;
        try { if (spec != null) spec.onTeardown(h.bar); } catch (Throwable ignored) {}
        HOLDERS.remove(h.bar);
        try {
            if (h.layer != null) {
                View v = h.layer.view();
                if (v.getParent() instanceof ViewGroup) {
                    ((ViewGroup) v.getParent()).removeView(v);
                }
                h.layer.dispose();
                h.layer = null;
            }
            if (h.shield != null && h.shield.getParent() instanceof ViewGroup) {
                ((ViewGroup) h.shield.getParent()).removeView(h.shield);
            }
            h.shield = null;
        } catch (Throwable ignored) {}
        if (restoreBar) restoreNativeBar(h);
    }

    // ------------------------------------------------------------------ 显隐

    /** 原生栏实测显隐：开了 followBarAncestors 的家连父层一起看。 */
    private static boolean measuredHostVisible(View bar) {
        if (spec != null && spec.followBarAncestors()) return bar.isShown();
        return bar.getVisibility() == View.VISIBLE;
    }

    private static void collapseDock(Holder h) {
        h.collapsed = true;
        showDock(h);
        applyGeometry(h);
        h.layer.setFeedCollapsed(true);
    }

    private static void logVisibilityState(Holder h, String state,
            boolean surface) {
        if (spec == null || !spec.followBarAncestors()) return;
        String sig = state + "/" + h.hostVisible + "/" + h.selected + "/"
                + surface + "/" + h.scrollCollapsed + "/"
                + h.scrollDirectionSeen + "/" + h.scrollEntryExpanded;
        if (sig.equals(h.visibilityStateLogged)) return;
        h.visibilityStateLogged = sig;
        Glass.log(spec.label() + ":显隐实测 Dock=" + state
                + " 原生栏=" + (h.hostVisible ? "显示" : "藏")
                + " 选中格=" + h.selected
                + " 视频区=" + surface
                + " 滑动收圆=" + h.scrollCollapsed
                + " 已滑方向=" + h.scrollDirectionSeen
                + " 刚进入展开=" + h.scrollEntryExpanded);
    }

    private static void expandDock(Holder h) {
        hideNativeBar(h);
        h.collapsed = false;
        h.layer.setFeedCollapsed(false);
        showDock(h);
        applyGeometry(h);
        refreshSoon(h);
        if (!h.verified) verifyMount(h);
    }

    private static void fullHideDock(Holder h) {
        h.collapsed = false;
        h.layer.setFeedCollapsed(false);
        h.layer.view().setVisibility(View.GONE);
        if (h.shield != null) h.shield.setVisibility(View.GONE);
    }

    private static boolean isScrollCollapseTab(Holder h) {
        if (spec == null) return false;
        for (int t : spec.collapseTabs()) if (h.selected == t) return true;
        return false;
    }

    /** 刚进界面/切 tab：滑动收圆状态清零，Dock 先展开，等上滑才收圆。 */
    private static void resetScrollCollapse(Holder h, boolean entryExpanded) {
        h.scrollCollapsed = false;
        h.scrollDirectionSeen = false;
        h.scrollNativeHiddenSeen = false;
        h.scrollEntryExpanded = entryExpanded;
        h.scrollExpandReason = "刚进入";
        h.scrollCollapseReason = "上滑";
    }

    private static void syncVisibility(Holder h) {
        syncVisibilityInner(h);
        updateAutoCollapse(h);
    }

    /**
     * 视频区展开停留 30 秒自动收圆（收圆总规则）：视频区展开时
     * 计时，离开视频区、已收圆、Dock 没展开显示都取消；滑动、
     * 点圆手动展开、刚进入都重新计时。
     */
    private static void updateAutoCollapse(Holder h) {
        if (spec == null || h == null || !h.live || h.layer == null) return;
        long ms = spec.scrollSurfaceAutoCollapseMs();
        if (ms <= 0) return;
        boolean surface = scrollSurfaceSignalVisible();
        boolean tabVideo = spec.swipeDirectionCollapseTab()
                && isScrollCollapseTab(h) && measuredHostVisible(h.bar)
                && !h.tabSwipeCollapsed;
        boolean eligible = (surface || tabVideo)
                && !h.scrollCollapsed && !h.collapsed
                && h.layer.view().getVisibility() == View.VISIBLE;
        String source = tabVideo ? "Reels格" : scrollSource(h, surface);
        if (!eligible) {
            if (h.autoCollapseArmed) {
                h.autoCollapseArmed = false;
                h.autoCollapseGen++;
                Glass.log(spec.label() + ":视频区自动收圆计时取消 来源=" + source
                        + " 原因=" + (!surface && !tabVideo ? "离开视频区"
                                : h.scrollCollapsed || h.collapsed ? "已收成圆"
                                : "Dock没展开显示")
                        + " 选中格=" + h.selected);
            }
            h.autoCollapseResetReason = "";
            return;
        }
        boolean reset = !h.autoCollapseArmed
                || !h.autoCollapseResetReason.isEmpty();
        if (!reset) return;
        String reason = h.autoCollapseResetReason.isEmpty()
                ? "视频区展开" : h.autoCollapseResetReason;
        h.autoCollapseResetReason = "";
        h.autoCollapseArmed = true;
        final int gen = ++h.autoCollapseGen;
        h.autoCollapseDeadline = SystemClock.uptimeMillis() + ms;
        Glass.log(spec.label() + ":视频区自动收圆计时开始 来源=" + source
                + " 原因=" + reason + " 停留=" + (ms / 1000) + "秒"
                + " 选中格=" + h.selected + " Dock=展开");
        h.layer.view().postDelayed(() -> {
            if (gen != h.autoCollapseGen || !h.live || h.layer == null) return;
            h.autoCollapseArmed = false;
            boolean stillSurface = scrollSurfaceSignalVisible();
            boolean stillTabVideo = spec.swipeDirectionCollapseTab()
                    && isScrollCollapseTab(h) && measuredHostVisible(h.bar)
                    && !h.tabSwipeCollapsed;
            if ((!stillSurface && !stillTabVideo)
                    || h.scrollCollapsed || h.collapsed) {
                Glass.log(spec.label() + ":视频区自动收圆未触发 来源="
                        + (stillTabVideo ? "Reels格" : scrollSource(h, stillSurface))
                        + " 原因=到时已不在视频区展开状态");
                return;
            }
            if (stillTabVideo) {
                h.tabSwipeCollapsed = true;
                h.tabCollapseManualExpanded = false;
                h.tabCollapseReason = "停留30秒自动";
            } else {
                h.scrollCollapsed = true;
                h.scrollDirectionSeen = true;
                h.scrollEntryExpanded = false;
                h.scrollCollapseReason = "停留30秒自动";
            }
            syncVisibility(h);
            Glass.log(spec.label() + ":视频区停留30秒自动收圆 来源="
                    + (stillTabVideo ? "Reels格" : scrollSource(h, stillSurface))
                    + " 时刻uptime=" + SystemClock.uptimeMillis()
                    + " 选中格=" + h.selected
                    + " Dock=" + (h.collapsed ? "收成圆" : "展开"));
        }, ms);
    }

    private static void syncVisibilityInner(Holder h) {
        if (!h.live || h.layer == null) return;
        h.hostVisible = measuredHostVisible(h.bar);
        boolean scrollHost = spec != null && spec.scrollDirectionCollapse();
        boolean surface = scrollSurfaceSignalVisible();
        if (scrollHost) {
            // 进/出视频区清滑动状态：刚进去 Dock 保持展开，
            // 上滑收圆、下滑展开，不带旧状态。
            if (surface != h.prevScrollSurfaceVisible) {
                h.prevScrollSurfaceVisible = surface;
                resetScrollCollapse(h, false);
                if (surface) h.autoCollapseResetReason = "进入视频区";
            }
            // 方向状态和原生栏对账：上滑后原生栏藏掉记一笔，
            // 原生栏再回来且不在收圆格就清方向状态，跟原生走。
            if (h.scrollDirectionSeen && !h.hostVisible) {
                h.scrollNativeHiddenSeen = true;
            } else if (h.scrollDirectionSeen && h.hostVisible
                    && h.scrollNativeHiddenSeen && !surface
                    && h.selected != 0) {
                resetScrollCollapse(h, false);
            }
            if (h.scrollEntryExpanded && h.hostVisible && !surface
                    && h.selected != 1) {
                h.scrollEntryExpanded = false;
            }
        }
        if (scrollHost && (surface || isScrollCollapseTab(h))) {
            // 收圆总规则：刚切换或刚进入保持展开，上滑收圆；
            // 视频区下滑展开，非视频区下滑不展开、到顶部才展开。
            boolean useDirection = surface || h.scrollDirectionSeen
                    || h.scrollEntryExpanded;
            if (useDirection) {
                if (h.scrollCollapsed) {
                    collapseDock(h);
                    logVisibilityState(h, "收圆(" + h.scrollCollapseReason + ")",
                            surface);
                } else {
                    expandDock(h);
                    logVisibilityState(h, "展开(" + h.scrollExpandReason + ")",
                            surface);
                }
            } else if (h.hostVisible) {
                expandDock(h);
                logVisibilityState(h, "显示", surface);
            } else {
                collapseDock(h);
                logVisibilityState(h, "收圆(原生藏栏)", surface);
            }
            return;
        }
        if (spec != null && spec.swipeDirectionCollapseTab()) {
            boolean onTab = isScrollCollapseTab(h);
            boolean wasOnTab = false;
            for (int t : spec.collapseTabs()) {
                if (h.prevSelectedForTabCollapse == t) wasOnTab = true;
            }
            if (onTab && !wasOnTab) {
                // 刚进 Reels：清掉上次上滑收圆和点圆手动展开，
                // 进入先展开，人在 Reels 里上滑才收圆。
                h.tabSwipeCollapsed = false;
                h.tabCollapseManualExpanded = false;
                h.tabCollapseReason = "刚进入";
            }
            h.prevSelectedForTabCollapse = h.selected;
            if (onTab) {
                if (!h.hostVisible) {
                    // Reels 里点进二级页原生栏藏掉：Dock 跟原生全藏，
                    // 上滑收圆状态保留，返回 Reels 恢复圆或展开。
                    fullHideDock(h);
                    restoreNavOnly(h);
                    logTabCollapse(h, "hidden",
                            "Reels二级页 Dock跟原生全藏");
                } else if (h.tabSwipeCollapsed) {
                    // 收圆前把原生栏再藏一遍：只收 Dock 不藏原生栏，
                    // 宿主写回的 alpha/高度就会让原生图标跑出来。
                    hideNativeBar(h);
                    collapseDock(h);
                    logTabCollapse(h, "collapsed",
                            "Reels上滑 Dock收成圆");
                } else {
                    expandDock(h);
                    logTabCollapse(h,
                            h.tabCollapseManualExpanded
                                    ? "manual-expanded" : "expanded",
                            "Reels" + h.tabCollapseReason + " Dock展开");
                }
                return;
            }
            h.tabSwipeCollapsed = false;
            h.tabCollapseManualExpanded = false;
            h.tabCollapseReason = "刚进入";
            if (wasOnTab) {
                // 离开 Reels：原生栏在就展开恢复，藏着就跟原生全藏。
                if (h.hostVisible) {
                    expandDock(h);
                    logTabCollapse(h, "expanded", "离开Reels Dock恢复展开");
                } else {
                    fullHideDock(h);
                    restoreNavOnly(h);
                    logTabCollapse(h, "hidden", "离开Reels Dock跟原生全藏");
                }
                return;
            }
        }
        if (h.hostVisible) {
            expandDock(h);
            logVisibilityState(h, "显示", surface);
        } else if (canCollapse(h)) {
            // 原生栏藏掉且在收圆格：Dock 收成左下角圆（动画在渲染层）。
            collapseDock(h);
            logVisibilityState(h, "收圆(原生藏栏)", surface);
        } else {
            fullHideDock(h);
            restoreNavOnly(h);
            logVisibilityState(h, "全藏(跟原生)", surface);
        }
    }

    private static void showDock(Holder h) {
        if (h.layer == null) return;
        h.layer.view().setVisibility(View.VISIBLE);
        h.layer.view().setAlpha(1f);
        h.layer.view().setTranslationY(0f);
        if (h.shield != null) h.shield.setVisibility(View.VISIBLE);
    }

    private static boolean canCollapse(Holder h) {
        if (spec == null || !spec.collapseOnHide()) return false;
        for (int t : spec.collapseTabs()) if (h.selected == t) return true;
        return false;
    }

    /** Reels 滑动收圆日志只记状态变化，记实测选中格/原生栏/Dock 后状态。 */
    private static void logTabCollapse(Holder h, String state, String what) {
        if (state.equals(h.tabCollapseLogged)) return;
        h.tabCollapseLogged = state;
        Glass.log(spec.label() + ":" + what
                + " Dock=" + (h.collapsed ? "收成圆" : "展开")
                + " 选中格=" + h.selected
                + " 原生栏=" + (h.hostVisible ? "显示" : "藏")
                + " 手动展开=" + h.tabCollapseManualExpanded
                + " 原生栏alpha=" + h.bar.getAlpha()
                + " 原生栏高=" + h.bar.getHeight()
                + " alpha写回拦截=" + h.alphaWriteBlocked + "次");
        if (h.bar.getAlpha() > 0.01f) {
            Glass.warn(spec.label() + ":原生栏没藏住 alpha="
                    + h.bar.getAlpha() + " Dock="
                    + (h.collapsed ? "收成圆" : "展开")
                    + " 选中格=" + h.selected
                    + "（原生图标会露出来）");
        }
    }

    // ------------------------------------------------------------------ 点击

    /** 点 Dock = 点原生格子，宿主自己切页/播选中动画；随后有界逐帧刷新图标两态。 */
    private static void tapCell(Holder h, int index) {
        try {
            List<View> cells = h.cells;
            if (index < 0 || index >= cells.size()) return;
            View cell = cells.get(index);
            if (cell == null) return;
            boolean popup = spec != null && spec.popupSlot(index);
            if (!popup) {
                // 先记目标格再转发原生点击：宿主切页中间态报回旧选中时，
                // 确认窗口内不许把高亮推回旧格（同 Muse 点格确认窗口）。
                // 发布格弹出型不切 tab，乐观选中会污染原选中，不记。
                noteOptimisticSelected(h, index);
            }
            View target = spec != null ? spec.clickTarget(index, h.bar, cell) : null;
            if (target == null) target = cell;
            boolean ok = false;
            try { ok = target.performClick(); } catch (Throwable ignored) {}
            // 点格当刻必记：发布格这类不切选中格的格子，日志要能分清
            // 是没转发、转发了宿主没切、还是切了。只记格号/层名/结果。
            Glass.log(spec.label() + ":点格转发原生点击 格=" + index
                    + " 层=" + viewName(target)
                    + " performClick=" + ok
                    + (popup ? " 发布格弹出型原生选中保持格=" + h.selected : "")
                    + (ok ? "" : "（格子不可点，合成触摸落格中心）"));
            if (!ok) {
                // 格子本身不可点时合成一次触摸落到格子中心，走原生触摸链。
                int w = Math.max(target.getWidth(), 48);
                int ht = Math.max(target.getHeight(), h.barHeightPx > 0 ? h.barHeightPx : 48);
                long now = android.os.SystemClock.uptimeMillis();
                MotionEvent down = MotionEvent.obtain(now, now,
                        MotionEvent.ACTION_DOWN, w / 2f, ht / 2f, 0);
                MotionEvent up = MotionEvent.obtain(now, now + 60,
                        MotionEvent.ACTION_UP, w / 2f, ht / 2f, 0);
                try {
                    target.dispatchTouchEvent(down);
                    target.dispatchTouchEvent(up);
                } finally {
                    down.recycle();
                    up.recycle();
                }
            }
            if (!popup) h.selected = index;
            if (spec != null && spec.scrollDirectionCollapse()) {
                // 正常点 tab 切换：新界面 Dock 先展开，不直接收圆。
                resetScrollCollapse(h, true);
                syncVisibility(h);
            } else if (spec != null && spec.swipeDirectionCollapseTab()) {
                // 点进 Reels 当帧展开、离开当帧恢复，不等延后刷新；
                // 点格本身不收圆，上滑方向信号到了才收圆。
                syncVisibility(h);
            }
            // 不逐帧取选中动画：松手/点格后只延后补刷一次，
            // 取宿主选中动画落定后的最终图标两态。
            h.refreshPending = true;
            scheduleDelayedRefresh(h, DRAG_RELEASE_FREEZE_MS);
            if (spec != null && !popup) {
                spec.onSelectedChanged(h.bar, h.decor, index);
            }
        } catch (Throwable t) {
            Glass.warnOnce("unified-tap-" + spec.pkg(),
                    spec.label() + ":转发原生格子点击失败 " + t);
        }
    }

    // ------------------------------------------------------------------ 刷新

    // 松手后冻结补刷的毫秒数（高亮弹簧动画走完再补刷一次）。
    private static final long DRAG_RELEASE_FREEZE_MS = 520L;
    // 点格目标确认窗口，窗口内宿主旧选中不许推回高亮。
    private static final long OPTIMISTIC_SELECTED_MS = 900L;

    private static boolean refreshFrozen(Holder h) {
        return h.dragging
                || SystemClock.uptimeMillis() < h.dragFreezeUntilMs;
    }

    private static void noteOptimisticSelected(Holder h, int index) {
        h.optimisticSelected = index;
        h.optimisticUntilMs =
                SystemClock.uptimeMillis() + OPTIMISTIC_SELECTED_MS;
        h.selected = index;
    }

    /** 延后补刷：只排一次，新的排队作废旧的。 */
    private static void scheduleDelayedRefresh(Holder h, long delayMs) {
        if (!h.live || h.layer == null) return;
        long now = SystemClock.uptimeMillis();
        long wait = Math.max(delayMs, h.dragFreezeUntilMs == Long.MAX_VALUE
                ? delayMs : h.dragFreezeUntilMs - now);
        if (wait < 0L) wait = 0L;
        long targetAt = now + wait;
        // 冻结期内宿主钩子连环触发只保留最晚那一次补刷，
        // 不连环 postDelayed 堆主线程。
        if (h.delayedRefreshAtMs >= targetAt - 20L
                && h.delayedRefreshAtMs > now) return;
        h.delayedRefreshAtMs = targetAt;
        int gen = ++h.refreshGen;
        h.layer.view().postDelayed(() -> {
            if (!h.live || gen != h.refreshGen) return;
            h.delayedRefreshAtMs = 0L;
            if (h.dragging) {
                h.refreshPending = true;
                return;
            }
            h.refreshPending = false;
            refresh(h);
        }, wait);
    }

    private static void refreshSoon(Holder h) {
        if (!h.live || h.layer == null) return;
        if (refreshFrozen(h)) {
            // 按下/拖动/松手冻结期：只记待补刷，不排下一帧刷新抢手势；
            // 松手回调会统一延后补刷一次。
            h.refreshPending = true;
            if (!h.dragging) {
                scheduleDelayedRefresh(h, DRAG_RELEASE_FREEZE_MS);
            }
            return;
        }
        int gen = ++h.refreshGen;
        h.layer.view().postOnAnimation(() -> {
            if (h.live && gen == h.refreshGen) refresh(h);
        });
    }

    /** 切格后延后补刷一次最终态，不逐帧推选中动画中间帧抢拖动。 */
    private static void refreshFrames(Holder h, int frames) {
        if (!h.live || h.layer == null || frames <= 0) return;
        h.refreshPending = true;
        scheduleDelayedRefresh(h, DRAG_RELEASE_FREEZE_MS);
    }

    /**
     * 从原生格子取图标/文字/角标/选中，喂统一 Dock。
     * 只看底栏的直接子格和格子内部，不扫页面。
     */
    private static void refresh(Holder h) {
        if (!h.live || h.layer == null || !(h.bar instanceof ViewGroup)) return;
        // 拖动中不推格子：setTabs 新图标列表触发重组，宿主刷新频繁
        // 时手势被打断、高亮不跟手（Muse 不频繁刷新所以能拖）。
        // 拖动结束由拖动回调补刷一次，选中/角标不丢。
        if (h.dragging) {
            h.refreshPending = true;
            return;
        }
        if (refreshFrozen(h)) {
            // 松手后冻结期内的刷新一律延后，不抢高亮落点动画。
            h.refreshPending = true;
            scheduleDelayedRefresh(h, DRAG_RELEASE_FREEZE_MS);
            return;
        }
        try {
            ViewGroup bar = (ViewGroup) h.bar;
            List<View> cells = cellsOf(bar);
            if (cells.size() < 2) {
                h.mountFailReason = "原生栏里认不到格子(直接子=" + bar.getChildCount() + ")";
                return;
            }
            h.cells = cells;

            int selected = h.selected;
            // 本家实测选中优先（腾讯先锋格子从不 setSelected，扫描永远扫不到，
            // 高亮就停在旧格——2026-12-26 用户真机：高亮没跟着走）。
            int measured = spec != null ? spec.selectedIndex(bar, cells) : -1;
            if (measured >= 0 && measured < cells.size()) {
                selected = measured;
            } else {
                for (int i = 0; i < cells.size(); i++) {
                    if (cells.get(i).isSelected()) { selected = i; break; }
                }
            }
            if (selected < 0 || selected >= cells.size()) selected = 0;
            if (true && h.optimisticSelected >= 0
                    && h.optimisticSelected < cells.size()
                    && SystemClock.uptimeMillis() < h.optimisticUntilMs
                    && selected != h.optimisticSelected) {
                // 点格确认窗口内宿主报回旧选中：不推回高亮，窗口过后
                // 再补刷一次按宿主实测对账（真没切页也能恢复）。
                Glass.log(spec.label() + ":点格确认窗口内忽略旧选中 格="
                        + (selected + 1) + " 目标格="
                        + (h.optimisticSelected + 1));
                selected = h.optimisticSelected;
                long wait = h.optimisticUntilMs
                        - SystemClock.uptimeMillis() + 30L;
                h.refreshPending = true;
                scheduleDelayedRefresh(h, Math.max(wait, 30L));
            }
            boolean selectedChanged = selected != h.selected;
            h.selected = selected;
            if (selectedChanged && spec != null
                    && spec.scrollDirectionCollapse()) {
                // 原生选中格变了（切 tab）：新界面 Dock 先展开，
                // 上滑才收圆，不许一进 Shorts 就直接收圆。
                resetScrollCollapse(h, true);
                syncVisibility(h);
            } else if (selectedChanged && spec != null
                    && spec.swipeDirectionCollapseTab()) {
                // 原生选中格变了（滑进/离开 Reels）：滑进当帧展开，
                // 离开当帧恢复；选中本身不收圆。
                syncVisibility(h);
            }
            int[] labelColors = spec != null ? spec.labelColors(bar, cells, selected) : null;

            String[] labels = new String[cells.size()];
            Bitmap[] icons = new Bitmap[cells.size()];
            int[] badges = new int[cells.size()];
            String[] badgeTexts = new String[cells.size()];
            Bitmap[] badgeImages = new Bitmap[cells.size()];
            StringBuilder cellLog = new StringBuilder();
            boolean[] keepColor = new boolean[cells.size()];
            StringBuilder sig = new StringBuilder();
            sig.append(cells.size()).append('/').append(selected)
                    .append('/').append(labelColors == null ? 0 : labelColors[0])
                    .append('/').append(labelColors == null || labelColors.length < 2
                            ? 0 : labelColors[1]);
            for (int i = 0; i < cells.size(); i++) {
                CellInfo info = readCell(cells.get(i));
                labels[i] = spec != null && spec.noLabels() ? "" : info.label;
                if (spec != null) {
                    String hookLabel = spec.cellLabel(i, cells.get(i));
                    if (hookLabel != null) labels[i] = hookLabel;
                    Integer hookBadge = spec.cellBadge(i, cells.get(i));
                    if (hookBadge != null) {
                        info.badge = hookBadge;
                        info.badgeText = null;
                        info.badgeImage = null;
                        badges[i] = hookBadge;
                        badgeTexts[i] = null;
                        badgeImages[i] = null;
                        info.badgeSource = "本家读法=" + hookBadge
                                + "（通用候选:" + info.badgeSource + "）";
                    }
                }
                icons[i] = info.icon;
                if (spec != null) {
                    Bitmap override = spec.iconOverride(i, cells.size(), cells.get(i));
                    if (override != null) icons[i] = override;
                }
                badges[i] = info.badge;
                badgeTexts[i] = info.badgeText;
                badgeImages[i] = info.badgeImage;
                if (i > 0) cellLog.append(" | ");
                cellLog.append("格").append(i)
                        .append('[').append(cells.get(i).getClass().getName())
                        .append(idName(cells.get(i)) == null ? ""
                                : "#" + idName(cells.get(i)))
                        .append(" 标签=").append(labels[i].isEmpty() ? "(无)" : labels[i])
                        .append(" 图标=").append(icons[i] == null
                                ? "没认到(来源=" + info.iconSource + ")"
                                : info.iconSource)
                        .append(" 角标=").append(info.badgeSource)
                        .append(']');
                keepColor[i] = true; // 原生图标原色，不重染
                sig.append('|').append(labels[i]).append(':').append(badges[i])
                        .append(':').append(badgeTexts[i])
                        .append(':').append(icons[i] == null ? 0
                                : System.identityHashCode(icons[i]));
            }
            String cellLogText = "锚点=" + spec.anchorClass()
                    + (spec.anchorId() == null ? "" : "#" + spec.anchorId())
                    + " 实测栏=" + describeLayer(h.bar)
                    + " 格数=" + cells.size() + " 选中格=" + selected
                    + " " + cellLog;
            if (!cellLogText.equals(h.lastCellLog)) {
                boolean first = h.lastCellLog.isEmpty();
                h.lastCellLog = cellLogText;
                Glass.log(spec.label() + (first ? ":认栏当刻 " : ":切格/角标变化当刻 ")
                        + cellLogText);
            }
            pushTabsStable(h, labels, icons, badges, badgeTexts,
                    badgeImages, keepColor, labelColors, selected);
        } catch (Throwable t) {
            Glass.warnOnce("unified-refresh-" + spec.pkg(),
                    spec.label() + ":取原生图标失败 " + t);
        }
    }

    /**
     * 全家统一推送：图标像素没变复用旧图对象，文字/角标/图标/
     * 文字色/深浅都没变就整次不推（旧路签名含新图身份、每帧新图
     * 永远判变，没变也 setTabs 重组，是四家拖不动的差别之一）；
     * 只有选中变时只同步选中格，不重推整条列表。
     */
    private static void pushTabsStable(Holder h, String[] labels,
            Bitmap[] icons, int[] badges, String[] badgeTexts,
            Bitmap[] badgeImages,
            boolean[] keepColor, int[] labelColors, int selected) {
        boolean iconsChanged = h.lastIcons == null
                || h.lastIcons.length != icons.length;
        for (int i = 0; i < icons.length; i++) {
            Bitmap old = h.lastIcons != null && i < h.lastIcons.length
                    ? h.lastIcons[i] : null;
            if (old == null && icons[i] == null) continue;
            if (old != null && icons[i] != null && sameBitmap(old, icons[i])) {
                icons[i] = old;
            } else {
                iconsChanged = true;
            }
        }
        boolean dark = (h.act.getResources().getConfiguration().uiMode
                & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                == android.content.res.Configuration.UI_MODE_NIGHT_YES;
        int darkValue = dark ? 1 : 0;
        boolean dataChanged = !h.layer.hasDrawn() || iconsChanged
                || !java.util.Arrays.equals(labels, h.lastLabels)
                || !java.util.Arrays.equals(badges, h.lastBadges)
                || !java.util.Arrays.equals(badgeTexts, h.lastBadgeTexts)
                || badgeImagesChanged(h.lastBadgeImages, badgeImages)
                || !java.util.Arrays.equals(labelColors, h.lastLabelColors)
                || darkValue != h.lastDark;
        boolean selectedChanged = selected != h.lastPushedSelected;
        h.lastIcons = icons;
        if (!dataChanged && !selectedChanged) {
            Glass.warnOnce("low-refresh-skip-" + spec.pkg(),
                    spec.label() + ":数据没变不推Dock"
                            + "（图标复用旧图，拖动不被重组打断）");
            return;
        }
        if (!dataChanged) {
            h.layer.setSelectedOnly(selected);
            h.lastPushedSelected = selected;
            return;
        }
        h.layer.setTabs(labels, icons, selected);
        pushLabelColors(h, labelColors);
        h.layer.setTabFills(icons);
        h.layer.setTabKeepLineColors(keepColor);
        h.layer.setBadges(badges);
        h.layer.setBadgeTexts(badgeTexts);
        h.layer.setBadgeImages(badgeImages);
        if (darkValue != h.lastDark) {
            h.layer.setAppearance(dark ? 2 : 1);
        }
        applyGeometry(h);
        h.lastLabels = labels.clone();
        h.lastBadges = badges.clone();
        h.lastBadgeTexts = badgeTexts.clone();
        h.lastBadgeImages = badgeImages.clone();
        h.lastLabelColors = labelColors == null ? null : labelColors.clone();
        h.lastDark = darkValue;
        h.lastPushedSelected = selected;
    }

    private static boolean badgeImagesChanged(Bitmap[] a, Bitmap[] b) {
        if (a == null || b == null) return a != b;
        if (a.length != b.length) return true;
        for (int i = 0; i < a.length; i++) {
            if (a[i] == null && b[i] == null) continue;
            if (a[i] == null || b[i] == null || !sameBitmap(a[i], b[i])) return true;
        }
        return false;
    }

    private static boolean sameBitmap(Bitmap a, Bitmap b) {
        try {
            return !a.isRecycled() && !b.isRecycled() && a.sameAs(b);
        } catch (Throwable t) {
            return false;
        }
    }

    /** 本家原生文字两态色推给渲染层；没推的家（null）一个字不动。 */
    private static void pushLabelColors(Holder h, int[] labelColors) {
        if (labelColors == null || labelColors.length < 2) return;
        h.layer.setSelectedLabelColor(labelColors[0]);
        h.layer.setUnselectedLabelColor(labelColors[1]);
    }

    /**
     * 本家原生选中变化通知（腾讯先锋钩 CommonTabLayout.m 切格方法）：
     * 同步选中、逐帧刷新图标两态，并走本家切页回调（底色复查）。
     */
    public static void selectedChangedExternal(View bar, int index) {
        Holder h = HOLDERS.get(bar);
        if (h == null || !h.live) return;
        if (index >= 0) {
            noteOptimisticSelected(h, index);
        }
        // refreshFrames 内部延后补刷一次，不逐帧推。
        refreshFrames(h, 36);
        if (spec != null) spec.onSelectedChanged(h.bar, h.decor, h.selected);
    }

    private static final class CellInfo {
        String label = "";
        Bitmap icon;
        String iconSource = "无";
        int badge;
        String badgeText;
        Bitmap badgeImage;
        String badgeSource = "无";
        int badgeRank;
    }

    /** 角标候选按优先级留最高：数字4 > 红点3 > 文字2 > 图片1。 */
    private static void offerBadge(CellInfo info, int rank, int badge,
                                   String text, Bitmap image, String source) {
        if (rank < info.badgeRank) return;
        if (rank == info.badgeRank && info.badge != 0) return;
        info.badgeRank = rank;
        info.badge = badge;
        info.badgeText = text;
        info.badgeImage = image;
        info.badgeSource = source;
    }

    private static String viewName(View v) {
        return v.getClass().getName()
                + (idName(v) == null ? "" : "#" + idName(v))
                + " " + v.getWidth() + "x" + v.getHeight()
                + " 背景=" + drawableDesc(v.getBackground())
                + " vis=" + v.getVisibility();
    }

    private static boolean badgeNamed(View v) {
        String n = (v.getClass().getName() + "#" + idName(v))
                .toLowerCase(java.util.Locale.ROOT);
        return n.contains("badge") || n.contains("jiaobiao")
                || n.contains("redpoint") || n.contains("red_point")
                || n.contains("reddot") || n.contains("red_dot")
                || n.contains("unread");
    }

    /**
     * 读一格：图标取格内最大的 ImageView 原图（没有就裁格子上半部），
     * 文字取格内最靠下的 TextView。角标按数字>红点>文字>图片留最高
     * 一档，并记来源层名给日志；只在格子内部找，不出格子。
     */
    private static CellInfo readCell(View cell) {
        CellInfo info = new CellInfo();
        List<ImageView> images = new ArrayList<>();
        List<TextView> texts = new ArrayList<>();
        List<View> all = new ArrayList<>();
        collect(cell, images, texts, all, 0);

        float d = cell.getResources().getDisplayMetrics().density;
        ImageView best = null;
        int bestArea = 0;
        for (ImageView iv : images) {
            if (iv.getVisibility() != View.VISIBLE || iv.getDrawable() == null) continue;
            int area = Math.max(iv.getWidth(), iv.getDrawable().getIntrinsicWidth())
                    * Math.max(iv.getHeight(), iv.getDrawable().getIntrinsicHeight());
            if (area > bestArea) { bestArea = area; best = iv; }
        }
        if (best != null) {
            info.icon = drawableBitmap(best.getDrawable(), (int) (48 * d));
            info.iconSource = viewName(best);
        }
        if (info.icon == null) {
            // 丝目格子只有 TextView，图标是文字的复合图（drawableTop），没有 ImageView。
            for (TextView tv : texts) {
                Drawable[] cds = tv.getCompoundDrawablesRelative();
                Drawable top = cds != null && cds.length > 1 ? cds[1] : null;
                if (top == null) {
                    Drawable[] abs = tv.getCompoundDrawables();
                    top = abs != null && abs.length > 1 ? abs[1] : null;
                }
                if (top != null) {
                    info.icon = drawableBitmap(top, (int) (48 * d));
                    if (info.icon != null) {
                        info.iconSource = "复合图 " + viewName(tv);
                        break;
                    }
                }
            }
        }
        if (info.icon == null) {
            info.icon = cropCellIcon(cell);
            info.iconSource = info.icon == null ? "无" : "裁格子上半 " + viewName(cell);
        }

        TextView labelView = null;
        for (TextView tv : texts) {
            if (!effectivelyVisible(tv, cell)) continue;
            CharSequence cs = tv.getText();
            if (cs == null || cs.length() == 0) continue;
            // 纯数字是角标不是标签（抖音消息73被误读成标签）。
            if (parseBadgeNumber(cs.toString().trim()) != null) continue;
            if (labelView == null || tv.getTop() >= labelView.getTop()) labelView = tv;
        }
        if (labelView != null) info.label = labelView.getText().toString();
        if (info.label.isEmpty() && cell.getContentDescription() != null) {
            info.label = cell.getContentDescription().toString();
        }

        for (TextView tv : texts) {
            // 父层藏着的子层不算角标（闲鱼 FishUnreadView 藏父层、
            // 子层自身可见，误认假红点）。
            if (tv == labelView || !effectivelyVisible(tv, cell)) continue;
            CharSequence cs = tv.getText();
            String text = cs == null ? "" : cs.toString().trim();
            if (text.isEmpty()) {
                if (tv.getWidth() > 0 && tv.getWidth() <= 20 * d
                        && tv.getHeight() > 0 && tv.getHeight() <= 20 * d
                        && tv.getBackground() != null) {
                    offerBadge(info, 3, -1, null, null,
                            "红点TextView " + viewName(tv));
                }
                continue;
            }
            if (text.equals(info.label)) continue;
            Integer num = parseBadgeNumber(text);
            if (num != null) {
                offerBadge(info, 4, num, null, null,
                        "数字TextView=" + text + " " + viewName(tv));
            } else if (text.length() <= 4) {
                offerBadge(info, 2, -2, text, null,
                        "文字TextView=" + text + " " + viewName(tv));
            }
        }
        // 纯 View 红点 / 图片角标：名字带 badge/jiaobiao/redpoint 的
        // 小层优先；无名小 ImageView 只在不是主图标且足够小时算图片。
        for (View v : all) {
            if (v == cell || v == best || v == labelView
                    || !effectivelyVisible(v, cell)) continue;
            int w = v.getWidth(), hgt = v.getHeight();
            if (w <= 0 || hgt <= 0 || w > 24 * d || hgt > 24 * d) continue;
            if (v instanceof ImageView) {
                ImageView iv = (ImageView) v;
                if (iv.getDrawable() == null) continue;
                Bitmap bmp = drawableBitmap(iv.getDrawable(), (int) (24 * d));
                if (bmp != null) {
                    offerBadge(info, 1, -3, null, bmp,
                            "图片ImageView " + viewName(iv));
                }
            } else if (!(v instanceof TextView) && badgeNamed(v)
                    && v.getBackground() != null) {
                offerBadge(info, 3, -1, null, null,
                        "红点View " + viewName(v));
            }
        }
        if (info.badgeRank == 0) {
            // 角标「无」必须写判据（2026-12-27：只写无分不清原生
            // 没有还是漏读）。写清格内查过多少层、具名角标层有没有
            // 被藏起来的，下一轮日志能直接判漏没漏。
            int namedHidden = 0;
            String namedHiddenName = null;
            for (View v : all) {
                if (v != cell && badgeNamed(v)
                        && v.getVisibility() != View.VISIBLE) {
                    namedHidden++;
                    if (namedHiddenName == null) namedHiddenName = viewName(v);
                }
            }
            info.badgeSource = "无(格内查TextView" + texts.size()
                    + "个/ImageView" + images.size() + "个/共" + all.size()
                    + "层，无数字/红点/文字/图片候选"
                    + (namedHidden > 0
                            ? "；具名角标层" + namedHidden + "个被藏:"
                                    + namedHiddenName
                            : "；无具名角标层")
                    + ")";
        }
        return info;
    }

    /** 候选层到格子为止祖先链全可见才算真显示。 */
    private static boolean effectivelyVisible(View v, View cell) {
        View cur = v;
        while (cur != null) {
            if (cur.getVisibility() != View.VISIBLE) return false;
            if (cur == cell) return true;
            android.view.ViewParent parent = cur.getParent();
            cur = parent instanceof View ? (View) parent : null;
        }
        return false;
    }

    private static Integer parseBadgeNumber(String text) {
        try {
            String t = text.replace("+", "").trim();
            int v = Integer.parseInt(t);
            if (v <= 0) return null;
            return text.contains("+") || v > 99 ? 100 : v;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static void collect(View v, List<ImageView> images,
                                List<TextView> texts, List<View> all, int depth) {
        if (v == null || depth > 4) return;
        all.add(v);
        if (v instanceof ImageView) images.add((ImageView) v);
        if (v instanceof TextView) texts.add((TextView) v);
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                collect(g.getChildAt(i), images, texts, all, depth + 1);
            }
        }
    }

    private static Bitmap drawableBitmap(Drawable dr, int px) {
        try {
            int w = dr.getIntrinsicWidth();
            int hgt = dr.getIntrinsicHeight();
            if (w <= 0 || hgt <= 0) { w = px; hgt = px; }
            float scale = Math.min(1f, px / (float) Math.max(w, hgt));
            int bw = Math.max(1, Math.round(w * scale));
            int bh = Math.max(1, Math.round(hgt * scale));
            Bitmap bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
            Rect old = new Rect(dr.getBounds());
            dr.setBounds(0, 0, bw, bh);
            dr.draw(new Canvas(bmp));
            dr.setBounds(old);
            return bmp;
        } catch (Throwable t) {
            return null;
        }
    }

    /** 格内没有 ImageView（自绘格子）：把格子画出来裁上半图标区。 */
    private static Bitmap cropCellIcon(View cell) {
        try {
            int w = cell.getWidth();
            int hgt = cell.getHeight();
            float d = cell.getResources().getDisplayMetrics().density;
            if (w <= 0) w = (int) (56 * d);
            if (hgt <= 0) hgt = (int) (56 * d);
            if (cell.getHeight() <= 0 || cell.getWidth() <= 0) {
                // 原生栏高度归零后格子没布局，直接画是空白：先按兜底尺寸量/排一遍再画。
                int ws = View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY);
                int hs = View.MeasureSpec.makeMeasureSpec(hgt, View.MeasureSpec.EXACTLY);
                cell.measure(ws, hs);
                cell.layout(cell.getLeft(), cell.getTop(),
                        cell.getLeft() + w, cell.getTop() + hgt);
            }
            Bitmap full = Bitmap.createBitmap(w, hgt, Bitmap.Config.ARGB_8888);
            float oldAlpha = cell.getAlpha();
            cell.setAlpha(1f);
            cell.draw(new Canvas(full));
            cell.setAlpha(oldAlpha);
            int cropH = Math.min(hgt, (int) (36 * d));
            int cropW = Math.min(w, (int) (44 * d));
            int x = Math.max(0, (w - cropW) / 2);
            if (cropW <= 0 || cropH <= 0) return full;
            Bitmap icon = Bitmap.createBitmap(full, x, 0, cropW, cropH);
            if (icon != full) full.recycle();
            return icon;
        } catch (Throwable t) {
            return null;
        }
    }

    // ------------------------------------------------------------------ 几何/采样

    /** 统一几何：高 64dp、留白按格数、离底 8dp，全宿主一致。 */
    private static void applyGeometry(Holder h) {
        if (!h.live || h.layer == null) return;
        try {
            View overlay = h.layer.view();
            int overlayW = overlay.getWidth();
            int overlayH = overlay.getHeight();
            if (overlayW <= 0) {
                overlayW = h.act.getResources().getDisplayMetrics().widthPixels;
            }
            if (overlayH <= 0) {
                overlayH = h.act.getResources().getDisplayMetrics().heightPixels;
            }
            float density = h.act.getResources().getDisplayMetrics().density;
            int count = Math.max(2, h.cells.size());
            int edge = (int) (DockPrefs.sideMarginDp(count) * density);
            int pill = (int) (DockPrefs.HEIGHT_DP * density);
            int gap = (int) (DockPrefs.BOTTOM_GAP_DP * density);
            int available = overlayW - edge * 2;
            if (available <= 0) return;

            int[] overlayLoc = new int[2];
            overlay.getLocationInWindow(overlayLoc);
            int bottom = overlayH;
            Rect visible = new Rect();
            h.decor.getWindowVisibleDisplayFrame(visible);
            int vb = visible.bottom - overlayLoc[1];
            int nb = navBottom(h);
            int hard = nb > 0 ? overlayH - nb : 0;
            if (hard > 0 && (vb <= 0 || vb > hard)) vb = hard;
            if (vb > 0) bottom = vb;

            int top = bottom - gap - pill;
            Rect tabs = new Rect(edge, top, edge + available, top + pill);
            int pad = (int) (40f * density);
            Rect region = new Rect(
                    Math.max(0, edge - pad),
                    Math.max(0, top - pad),
                    Math.min(overlayW, edge + available + pad),
                    Math.min(overlayH, top + pill + pad));
            h.tabsRect = new Rect(tabs);
            if (!region.equals(h.lastRegion) || !tabs.equals(h.lastTabs)) {
                h.lastRegion = new Rect(region);
                h.lastTabs = new Rect(tabs);
                h.layer.setGeometry(region, tabs);
            }

            if (h.shield != null) {
                FrameLayout.LayoutParams lp =
                        (FrameLayout.LayoutParams) h.shield.getLayoutParams();
                int shTop = Math.max(0, top - gap);
                int shHeight = Math.min(overlayH - shTop, pill + gap * 2);
                if (lp.width != overlayW || lp.height != shHeight
                        || lp.topMargin != shTop || lp.leftMargin != 0) {
                    lp.width = overlayW;
                    lp.height = shHeight;
                    lp.topMargin = shTop;
                    lp.leftMargin = 0;
                    h.shield.setLayoutParams(lp);
                }
            }
        } catch (Throwable ignored) {}
    }

    private static int navBottom(Holder h) {
        try {
            if (Build.VERSION.SDK_INT >= 30) {
                WindowInsets wi = h.decor.getRootWindowInsets();
                if (wi != null) {
                    return wi.getInsets(WindowInsets.Type.navigationBars()).bottom;
                }
            } else {
                WindowInsets wi = h.decor.getRootWindowInsets();
                if (wi != null) return wi.getSystemWindowInsetBottom();
            }
        } catch (Throwable ignored) {}
        return 0;
    }

    /**
     * 玻璃采样画师：把窗口内容画进 Kyant 图层做实时模糊。
     * 跳过 Dock 自己和挡板（画自己会递归/软件着色器崩），原生栏 alpha=0 不显形。
     * 坐标是覆盖层坐标（渲染层已裁到采样区）。
     */
    public static void paintHost(ViewGroup decor, View excludeA, View excludeB, Canvas canvas) {
        if (decor == null) return;
        int[] decorLoc = new int[2];
        decor.getLocationInWindow(decorLoc);
        for (int i = 0; i < decor.getChildCount(); i++) {
            View child = decor.getChildAt(i);
            if (child == null || child == excludeA || child == excludeB) continue;
            if (child.getVisibility() != View.VISIBLE) continue;
            int[] loc = new int[2];
            child.getLocationInWindow(loc);
            int save = canvas.save();
            canvas.translate(loc[0] - decorLoc[0], loc[1] - decorLoc[1]);
            try {
                child.draw(canvas);
            } catch (Throwable ignored) {}
            canvas.restoreToCount(save);
        }
    }

    private static void paintHost(Holder h, Canvas canvas) {
        if (!h.live) return;
        paintHost(h.decor, h.layer == null ? null : h.layer.view(), h.shield, canvas);
    }


    private static String idName(View v) {
        try {
            return v.getId() == View.NO_ID ? null
                    : v.getResources().getResourceEntryName(v.getId());
        } catch (Throwable t) { return null; }
    }

    private static final java.util.Set<String> CELLS_CONTAINER_LOGGED =
            java.util.Collections.synchronizedSet(new java.util.HashSet<String>());

    /** 格子：底栏直接子格；TabLayout 类底栏只有一个内层容器时下钻一层（只在栏内，不扫页面）。 */
    private static List<View> cellsOf(ViewGroup bar) {
        // 本家格子容器（淘宝 TabWidget#tabs）：直接子层里认到就下钻它，
        // 不然两个容器会被当成两格（旧探针实证淘宝只认2格）。
        if (spec != null && spec.cellContainerId() != null) {
            // 淘宝真五格在锚点子树 TabWidget#tabs 里（拆包+日志：
            // 直接子层只有整宽背景层和无 id LinearLayout，旧版只看
            // 直接子层没命中，退回凑2格还报成功）。限深3层找
            // id+类名双认，找不到返回空等填充/失败恢复原生栏，
            // 不许再凑2格挂上。
            ViewGroup container = findCellContainer(bar, 0);
            if (container != null) {
                List<View> inner = visibleChildren(container);
                if (inner.size() >= 2) {
                    if (CELLS_CONTAINER_LOGGED.add(viewName(container)
                            + inner.size())) {
                        Glass.log(spec.label() + ":格子容器认到 "
                                + viewName(container) + " 子格=" + inner.size());
                    }
                    return inner;
                }
            }
            Glass.warnOnce("cells-container-miss-" + viewName(bar),
                    spec.label() + ":格子容器没认到（#"
                            + spec.cellContainerId()
                            + " TabWidget 不在锚点子树3层内，直接子层="
                            + bar.getChildCount() + "），不凑格挂载");
            return new ArrayList<>();
        }
        List<View> cells = visibleChildren(bar);
        int depth = 0;
        while (cells.size() < 2 && depth < 2) {
            ViewGroup wrapper = null;
            for (View c : cells) if (c instanceof ViewGroup) wrapper = (ViewGroup) c;
            if (wrapper == null) break;
            List<View> inner = visibleChildren(wrapper);
            if (inner.size() < 2) break;
            cells = inner;
            depth++;
        }
        return cells;
    }

    private static ViewGroup findCellContainer(ViewGroup g, int depth) {
        if (depth > 3) return null;
        for (int i = 0; i < g.getChildCount(); i++) {
            View c = g.getChildAt(i);
            if (!(c instanceof ViewGroup) || c.getVisibility() == View.GONE) {
                continue;
            }
            if (spec.cellContainerId().equals(idName(c))
                    && "android.widget.TabWidget".equals(c.getClass().getName())) {
                return (ViewGroup) c;
            }
            ViewGroup found = findCellContainer((ViewGroup) c, depth + 1);
            if (found != null) return found;
        }
        return null;
    }

    private static List<View> visibleChildren(ViewGroup g) {
        List<View> out = new ArrayList<>();
        for (int i = 0; i < g.getChildCount(); i++) {
            View c = g.getChildAt(i);
            if (c != null && c.getVisibility() != View.GONE) out.add(c);
        }
        return out;
    }

    /**
     * 挂载验真：Dock 真在窗口里、原生栏该显示时 Dock 可见、有格子有图标、几何有效，
     * 才记成功。验不过逐帧重试（等布局/格子填充），约 90 帧仍不过：
     * 记警告+失败证据，并恢复原生栏——宁可原生栏回来，不许两边都没有。
     * 原生栏本就隐藏（二级页）时不判失败，等它显示再验。
     */
    private static void verifyMount(Holder h) {
        if (!h.live || h.layer == null || h.verified) return;
        h.layer.view().postOnAnimation(() -> {
            if (!h.live || h.layer == null || h.verified) return;
            refresh(h);
            applyGeometry(h);
            String fail = mountFailReason(h);
            if (fail == null) {
                h.verified = true;
                Glass.log(spec.label() + ":统一Dock已挂上 锚点="
                        + spec.anchorClass()
                        + (spec.anchorId() == null ? "" : "#" + spec.anchorId())
                        + " 实测栏=" + describeLayer(h.bar)
                        + " 格子=" + h.cells.size()
                        + " 渲染器=" + h.layer.getClass().getSimpleName()
                        + " 明细=" + h.lastCellLog);
                hideNativeBar(h);
                // 底色单独实测汇报：等铺底布局落定再量，不跟挂上成功混为一谈。
                h.layer.view().postOnAnimation(() ->
                        h.layer.view().postOnAnimation(() -> {
                            if (h.live) reportBaseTruth(h);
                        }));
                Evidence.ok("替换", 0L, "unified-dock",
                        spec.label() + " 统一悬浮Dock 格子=" + h.cells.size());
                spec.onSelectedChanged(h.bar, h.decor, h.selected);
                return;
            }
            h.mountFailReason = fail;
            if (!h.hostVisible) { h.mountChecks = 0; return; }
            if (++h.mountChecks < 90) { verifyMount(h); return; }
            Glass.warn(spec.label() + ":统一Dock挂载失败，原因=" + fail + "，已恢复原生栏");
            Evidence.fail("替换", 0L, "unified-dock", spec.label() + " " + fail);
            teardown(h, true);
        });
    }

    /** null = 验真通过；否则是失败原因（给日志看的人话）。 */
    private static String mountFailReason(Holder h) {
        View v = h.layer.view();
        if (v.getParent() != h.decor) return "玻璃层不在窗口里";
        if (!v.isAttachedToWindow()) return "玻璃层没挂到窗口";
        if (h.cells.size() < 2) {
            return h.mountFailReason.isEmpty() ? "格子不足2个" : h.mountFailReason;
        }
        int icons = 0;
        if (h.lastIcons != null) for (Bitmap b : h.lastIcons) if (b != null) icons++;
        if (icons < 2) return "原生图标取不到(有图格子=" + icons + "/" + h.cells.size() + ")";
        if (h.tabsRect.width() <= 0 || h.tabsRect.height() <= 0) return "Dock几何无效";
        if (h.hostVisible && !h.collapsed) {
            if (v.getVisibility() != View.VISIBLE) return "Dock被隐藏了";
            if (v.getAlpha() <= 0f) return "Dock透明度为0";
            if (v.getWidth() <= 0 || v.getHeight() <= 0) return "Dock尺寸为0";
        }
        return null;
    }

    /** 热重载/前台恢复：已挂的 Dock 重新对齐刷新一次。 */
    public static void attach(Activity a) {
        if (a == null || spec == null) return;
        if (HOLDERS.isEmpty()) {
            Glass.warnOnce("unified-nobar-" + spec.pkg(),
                    spec.label() + ":统一Dock没挂上，原因=还没认到原生栏 锚点="
                            + spec.anchorClass()
                            + (spec.anchorId() == null ? "" : "#" + spec.anchorId()));
        }
        for (Holder h : HOLDERS.values()) {
            if (h != null && h.live) {
                applyGeometry(h);
                syncVisibility(h);
                refreshSoon(h);
            }
        }
    }
}
