package com.hoverbar.app;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Rect;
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
 *   <li>藏原生栏：alpha 归零 + 背景清掉（背景写入钩子拦写回）+ 高度归零，
 *       内容铺到屏幕底，底色那一条不存在了；</li>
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
        /** 本家隐藏信号 View（YouTube 搜索/Shorts 评论层）：可见时 Dock 全藏。 */
        default boolean isHideSignal(View v) { return false; }
        /**
         * 本家面板信号 View（YouTube 评论面板）：面板开着时 Dock 不收圆、
         * 跟原生走——原生栏在 Dock 就在（首页点开评论），原生栏藏 Dock
         * 就全藏（Shorts/播放页点开评论），不靠选中格区分首页/Shorts：
         * 两边共用同一套评论面板，靠格子区分必然一边错（2026-12-26
         * 用户真机：首页和 Shorts 点开评论都收成圆）。默认无信号，
         * 其它家行为不变；隐藏信号（搜索等）优先级更高，仍先全藏。
         */
        default boolean isNoCollapseSignal(View v) { return false; }
        /**
         * 本家收圆信号 View（YouTube 别人主页）：信号在场且原生栏藏掉时
         * Dock 收成圆，不看当前选中格——别人主页可从任意格点进去，
         * 选中格不在首页/Shorts 收圆格里时也不能只消失。默认无信号，
         * 其它家仍只按 collapseTabs 走，行为不变。
         */
        default boolean isCollapseSignal(View v) { return false; }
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
         * 本家滑动收圆界面展开停留自动收圆毫秒数（YouTube Shorts
         * 30 秒）：只在滑动收圆界面本身展开时计时，离开界面、面板
         * 全藏、别人主页和已收圆都不计时。默认 0 关，其它家不变。
         */
        default long scrollSurfaceAutoCollapseMs() { return 0L; }
        /**
         * 本家采样保活（YouTube Shorts）：换视频/页面回收时 painter
         * 抛错后短间隔重新挂采样，不让玻璃直透无模糊钉住。默认关，其它家采样行为不变。
         */
        default boolean backdropKeepAlive() { return false; }
        /**
         * 原生栏显隐连父层一起跟（YouTube PivotBar 在
         * bottom_bar_container 里，宿主可能只藏父层、不藏 PivotBar
         * 本身）：开了的家 hostVisible 按 bar.isShown() 实测，父层
         * setVisibility 也触发同步。默认关，其它家仍只看栏本身。
         */
        default boolean followBarAncestors() { return false; }
        /**
         * 隐藏信号只在选中这格时才算数；-1 = 哪格都算。
         * YouTube 评论不再靠限定格区分（首页/Shorts 共用评论面板，
         * 靠格子区分必然一边错），改走 isNoCollapseSignal 跟原生。
         */
        default int hideSignalTab() { return -1; }
        /**
         * 底色压透明不动高度（2026-12-26 用户定，逐家开）：开了的家
         * 不靠延伸内容/改高度去底色——内容层不负边距拉到屏底、
         * 原生栏高度不归零（只压背景透明+alpha 0，布局和内容位置
         * 原生），底色层由本家机制逐层压透明。默认关，其它家行为不变。
         */
        default boolean pressTransparentBase() { return false; }
        /**
         * 拖动高亮低刷新（只丝目/腾讯先锋/YouTube/Instagram 四家开）：
         * 图标像素没变复用旧图、数据没变整次不推、按下到松手后一段
         * 时间冻结刷新、松手只延后补刷一次、不逐帧取选中动画、点格
         * 目标格确认窗口内不许宿主旧选中把高亮推回。Muse 走自己的
         * 控制器、本来就少刷新，不进这条；其它宿主默认关、行为不变。
         */
        default boolean lowRefreshDrag() { return false; }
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
    /** 本家隐藏信号 View（判据在 Spec，如 YouTube 评论面板）：可见期间 Dock 全藏。 */
    private static final Set<View> HIDE_SIGNALS =
            Collections.newSetFromMap(new WeakHashMap<View, Boolean>());
    /** 本家收圆信号 View（判据在 Spec，如 YouTube 别人主页）：在场且原生藏栏时收圆。 */
    private static final Set<View> COLLAPSE_SIGNALS =
            Collections.newSetFromMap(new WeakHashMap<View, Boolean>());
    /** 本家面板信号 View（判据在 Spec，如 YouTube 评论面板）：开着时不收圆、跟原生。 */
    private static final Set<View> NO_COLLAPSE_SIGNALS =
            Collections.newSetFromMap(new WeakHashMap<View, Boolean>());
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
        boolean prevChannelVisible;
        boolean channelFromShorts;
        // 首页进别人主页页头信号基准（只这一处用）：刚进入时页头
        // 完全展开，记订阅按钮信号的 id 和屏幕顶边最大值。页头
        // 还没滑完时列表本身没滚动、第一项仍贴顶，单看列表会
        // 误报到顶；信号顶边没回到基准就不算顶部。Shorts 别人
        // 主页和首页本身不走这套，判据不变。
        int homeChannelSignalId = View.NO_ID;
        int homeChannelSignalTopBaseline = Integer.MIN_VALUE;
        long shortsTouchAt;
        long homeTopDownStartAt;
        long homeTopWarnedFor;
        boolean autoCollapseArmed;
        int autoCollapseGen;
        long autoCollapseDeadline;
        String autoCollapseResetReason = "";
        String scrollExpandReason = "刚进入";
        String scrollCollapseReason = "上滑";
        boolean externalHidden;
        // Reels 滑动方向收圆记账：上次选中格、上滑已收圆、点圆
        // 手动展开、当前展开/收圆原因、已记日志状态。其它家恒不用。
        int prevSelectedForTabCollapse = -1;
        boolean tabSwipeCollapsed;
        boolean tabCollapseManualExpanded;
        String tabCollapseReason = "刚进入";
        String tabCollapseLogged = "";
        boolean externalRestoreAnimating;
        int externalRestoreGen;
        boolean panelSignalLogged;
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
        int paintFillColor;
        final java.util.Map<View, Drawable> bgSetSaved = new WeakHashMap<>();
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
        // 低刷新四家记账：上次真推给渲染层的数据，没变就不重推。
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
            synchronized (HIDE_SIGNALS) {
                if (HIDE_SIGNALS.remove(v)) syncAllVisibility();
            }
            synchronized (COLLAPSE_SIGNALS) {
                if (COLLAPSE_SIGNALS.remove(v)) syncAllVisibility();
            }
            synchronized (NO_COLLAPSE_SIGNALS) {
                if (NO_COLLAPSE_SIGNALS.remove(v)) syncAllVisibility();
            }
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

    /** v 是已登记隐藏信号或其子层（只往上走 16 层；没登记信号直接否）。 */
    private static boolean isHideSignalOrDescendant(View v) {
        synchronized (HIDE_SIGNALS) {
            if (HIDE_SIGNALS.isEmpty()) return false;
            View cur = v;
            for (int i = 0; i < 16 && cur != null; i++) {
                if (HIDE_SIGNALS.contains(cur)) return true;
                Object p = cur.getParent();
                cur = p instanceof View ? (View) p : null;
            }
            return false;
        }
    }

    /** v 是已登记隐藏信号的祖先（信号预先挂在层级里、开时只把祖先
     *  显示出来，信号自己显隐不变，不复查 Dock 就不藏）。 */
    private static boolean isHideSignalAncestor(View v) {
        if (!(v instanceof ViewGroup)) return false;
        synchronized (HIDE_SIGNALS) {
            if (HIDE_SIGNALS.isEmpty()) return false;
            for (View sig : HIDE_SIGNALS) {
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

    /** v 是已登记收圆信号或其子层（只往上走 16 层；没登记信号直接否）。 */
    private static boolean isCollapseSignalOrDescendant(View v) {
        synchronized (COLLAPSE_SIGNALS) {
            if (COLLAPSE_SIGNALS.isEmpty()) return false;
            View cur = v;
            for (int i = 0; i < 16 && cur != null; i++) {
                if (COLLAPSE_SIGNALS.contains(cur)) return true;
                Object p = cur.getParent();
                cur = p instanceof View ? (View) p : null;
            }
            return false;
        }
    }

    private static boolean collapseSignalVisible() {
        synchronized (COLLAPSE_SIGNALS) {
            for (View v : COLLAPSE_SIGNALS) {
                // 别人主页页头滚出屏幕时 View 仍是 VISIBLE、只是位置在屏外，
                // isShown 仍为真；退到后台页时祖先藏掉，isShown 为假，
                // 不拿旧主页信号误收圆。空容器不算，防常驻空层误收圆。
                if (v != null && v.isAttachedToWindow()
                        && v.isShown()
                        && (!(v instanceof ViewGroup)
                                || ((ViewGroup) v).getChildCount() > 0)) return true;
            }
        }
        return false;
    }

    /**
     * 首页别人主页页头信号当前屏幕顶边（只这一处用）：优先认
     * 基准登记的同一个 id，多个同 id 时取顶边最大（最靠下、
     * 页头展开得最全）的那个。返回 {顶边, id}，量不到返回 null。
     */
    private static int[] homeChannelSignalTop(Holder h) {
        synchronized (COLLAPSE_SIGNALS) {
            int[] best = null;
            for (View v : COLLAPSE_SIGNALS) {
                if (v == null || !v.isAttachedToWindow() || !v.isShown()
                        || v.getHeight() <= 0) continue;
                if (h.homeChannelSignalId != View.NO_ID
                        && v.getId() != h.homeChannelSignalId) continue;
                int[] loc = new int[2];
                v.getLocationOnScreen(loc);
                if (best == null || loc[1] > best[0]) {
                    best = new int[]{loc[1], v.getId()};
                }
            }
            return best;
        }
    }

    /**
     * 登记/抬高首页别人主页页头基准：只认最大值。刚进入页头
     * 完全展开时顶边最靠下；上滑页头收起顶边上移不更新；
     * 手动展开在半路也不更新，免得基准被半路位置污染。
     */
    private static void captureHomeChannelBaseline(Holder h, String phase) {
        int[] signal = homeChannelSignalTop(h);
        if (signal == null) return;
        if (h.homeChannelSignalId == View.NO_ID) {
            h.homeChannelSignalId = signal[1];
        }
        if (signal[0] > h.homeChannelSignalTopBaseline) {
            int old = h.homeChannelSignalTopBaseline;
            h.homeChannelSignalTopBaseline = signal[0];
            Glass.log(spec.label() + ":首页别人主页页头基准 阶段=" + phase
                    + " 信号顶边=" + signal[0]
                    + " 基准顶边=" + h.homeChannelSignalTopBaseline
                    + (old == Integer.MIN_VALUE ? "（首次登记）"
                            : "（原基准=" + old + "）"));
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

    private static boolean hideSignalVisible() {
        synchronized (HIDE_SIGNALS) {
            for (View v : HIDE_SIGNALS) {
                // 空容器不算：Instagram 弹层容器可能常驻层级里，里面没
                // 弹层内容时不能误藏 Dock；YouTube 评论面板开着必有子 View。
                // isShown 连祖先一起看：信号预挂在隐藏祖先里时自己
                // visibility 是 VISIBLE，只看自己会误藏 Dock。
                if (v != null && v.isAttachedToWindow()
                        && v.isShown()
                        && (!(v instanceof ViewGroup)
                                || ((ViewGroup) v).getChildCount() > 0)) return true;
            }
        }
        return false;
    }

    /** v 是已登记面板信号或其子层（只往上走 16 层；没登记信号直接否）。 */
    private static boolean isNoCollapseSignalOrDescendant(View v) {
        synchronized (NO_COLLAPSE_SIGNALS) {
            if (NO_COLLAPSE_SIGNALS.isEmpty()) return false;
            View cur = v;
            for (int i = 0; i < 16 && cur != null; i++) {
                if (NO_COLLAPSE_SIGNALS.contains(cur)) return true;
                Object p = cur.getParent();
                cur = p instanceof View ? (View) p : null;
            }
            return false;
        }
    }

    /** v 是已登记面板信号的祖先（面板预挂在层级里、开时只把祖先显示出来）。 */
    private static boolean isNoCollapseSignalAncestor(View v) {
        if (!(v instanceof ViewGroup)) return false;
        synchronized (NO_COLLAPSE_SIGNALS) {
            if (NO_COLLAPSE_SIGNALS.isEmpty()) return false;
            for (View sig : NO_COLLAPSE_SIGNALS) {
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

    private static boolean noCollapseSignalVisible() {
        synchronized (NO_COLLAPSE_SIGNALS) {
            for (View v : NO_COLLAPSE_SIGNALS) {
                // 评论面板根层在布局里初始 GONE、打开才显示，isShown
                // 连祖先一起看就是面板开没开；不要求有子 View——面板
                // 先显示、内容后填的那一帧也不能先收成圆再藏。
                if (v != null && v.isAttachedToWindow() && v.isShown()) return true;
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
                        // 信号本身或它里面的子层显隐变了都要复查：弹层
                        // 容器常驻、开时只把内容子层显示出来，信号自己
                        // 的 visibility 不变，不复查 Dock 就不藏。
                        if (isHideSignalOrDescendant((View) self)
                                || isHideSignalAncestor((View) self)
                                || isCollapseSignalOrDescendant((View) self)
                                || isScrollSurfaceSignalOrDescendant((View) self)
                                || isScrollSurfaceSignalAncestor((View) self)
                                || isNoCollapseSignalOrDescendant((View) self)
                                || isNoCollapseSignalAncestor((View) self)) {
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
                            // Reels 进入/离开不等低刷新延后补刷：原生格子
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
        for (int i = 0; i < 5 && cur != null; i++) {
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
        if (spec != null && spec.isHideSignal(v)) {
            synchronized (HIDE_SIGNALS) { HIDE_SIGNALS.add(v); }
            int sel = -1;
            for (Holder h : HOLDERS.values()) if (h != null) { sel = h.selected; break; }
            int only = spec.hideSignalTab();
            String sigId = "?";
            try { sigId = v.getResources().getResourceEntryName(v.getId()); }
            catch (Throwable ignored) {}
            boolean showing = hideSignalVisible();
            Glass.log(spec.label() + ":隐藏信号出现 id=" + sigId + " 选中格=" + sel
                    + " 限定格=" + only + " 实测显示中=" + showing
                    + (!showing ? "，还没显示不藏"
                            : (only < 0 || sel == only
                                    ? "，Dock 全藏" : "，不在限定格不藏")));
            syncAllVisibility();
        } else if (isHideSignalOrDescendant(v)) {
            // 信号容器先空着挂上、内容子层后填进来：填进来这一刻复查，
            // 空容器排除才不会让 Dock 一直不藏。
            syncAllVisibility();
        }
        if (spec != null && spec.isCollapseSignal(v)) {
            synchronized (COLLAPSE_SIGNALS) { COLLAPSE_SIGNALS.add(v); }
            int sel = -1;
            for (Holder h : HOLDERS.values()) if (h != null) { sel = h.selected; break; }
            String sigId = "?";
            try { sigId = v.getResources().getResourceEntryName(v.getId()); }
            catch (Throwable ignored) {}
            Glass.log(spec.label() + ":收圆信号出现 id=" + sigId + " 选中格=" + sel
                    + "，原生栏藏掉时 Dock 收成圆");
            syncAllVisibility();
        } else if (isCollapseSignalOrDescendant(v)) {
            syncAllVisibility();
        }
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
        if (spec != null && spec.isNoCollapseSignal(v)) {
            synchronized (NO_COLLAPSE_SIGNALS) { NO_COLLAPSE_SIGNALS.add(v); }
            int sel = -1;
            for (Holder h : HOLDERS.values()) if (h != null) { sel = h.selected; break; }
            String sigId = "?";
            try { sigId = v.getResources().getResourceEntryName(v.getId()); }
            catch (Throwable ignored) {}
            boolean showing = noCollapseSignalVisible();
            int kids = v instanceof ViewGroup ? ((ViewGroup) v).getChildCount() : -1;
            Glass.log(spec.label() + ":评论面板信号出现 id=" + sigId + " 选中格=" + sel
                    + " 实测显示中=" + showing + " 子View=" + kids
                    + (showing ? "，Dock 跟原生不收圆" : "，还没显示不影响显隐"));
            syncAllVisibility();
        } else if (isNoCollapseSignalOrDescendant(v)) {
            // 面板先空着挂上、内容子层后填进来：填进来这一刻复查。
            syncAllVisibility();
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
        Runnable noop = () -> {};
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

        DockLayer layer = IsoDock.create(act, log, onTab, noop, noop, noop,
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
        if (spec != null && spec.backdropKeepAlive()) {
            layer.setBackdropKeepAlive(true);
            Glass.log(spec.label() + ":Shorts采样保活已开"
                    + "（采样失效直透无模糊时短间隔重新挂采样）");
        }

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
                if (lowRefresh(h)) {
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
                                SystemClock.uptimeMillis() + LOW_REFRESH_RELEASE_FREEZE_MS;
                        scheduleDelayedRefresh(h, LOW_REFRESH_RELEASE_FREEZE_MS);
                    }
                    return;
                }
                h.dragging = nowDragging;
                if (!h.dragging && h.refreshPending) {
                    h.refreshPending = false;
                    refreshSoon(h);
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

    /** 藏原生栏 + 清包装层/贴底色带 + 内容铺到屏底 + 导航栏透明。 */
    private static void hideNativeBar(Holder h) {
        clearBaseLayers(h);
        pullContentToBottom(h);
        applyTransparentNav(h);
        synchronized (HIDDEN) { HIDDEN.add(h.bar); }
        h.applying = true;
        try {
            h.bar.setBackground(null);
            h.bar.setAlpha(0f);
            ViewGroup.LayoutParams lp = h.bar.getLayoutParams();
            if (lp != null && lp.height != 0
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
        h.applying = true;
        try { v.setBackground(null); } catch (Throwable ignored) {
        } finally { h.applying = false; }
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
            for (java.util.Map.Entry<View, Drawable> e : h.bgSetSaved.entrySet()) {
                try { e.getKey().setBackground(e.getValue()); } catch (Throwable ignored) {}
            }
            h.bgSetSaved.clear();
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
                    + " 清包装/色带=" + h.clearedBg.size() + "层"
                    + " 原生栏alpha=" + h.bar.getAlpha()
                    + " 原生栏背景=" + (h.bar.getBackground() == null ? "无" : "还在");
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
            } else if (navClear && paved && !barDrawn) {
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
        if (h == null || v == null || v.getBackground() == null) return false;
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

    /** 切页后内容层可能换了：忘掉上次铺的那层，重新实测铺到屏底。 */
    public static void forcePullContent(View bar) {
        Holder h = HOLDERS.get(bar);
        if (h == null || !h.live || !h.hostVisible || h.noPull) return;
        h.pulledContent = null;
        pullContentToBottom(h);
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

    /** 本家机制全藏/恢复 Dock（如 Instagram Reels 文案展开时藏、收起回来）。 */
    public static void setExternalHiddenExternal(View bar, boolean hidden) {
        Holder h = HOLDERS.get(bar);
        if (h == null || !h.live) return;
        if (hidden) cancelExternalRestoreAnimation(h);
        if (h.externalHidden == hidden) return;
        h.externalHidden = hidden;
        syncVisibility(h);
    }

    /**
     * 本家机制带原生感动画恢复 Dock：只提供纯显示动画，是否恢复、
     * 何时恢复由本家分类决定。Instagram 加号菜单关闭开始时调用，
     * Dock 淡入并从下方上移，和菜单下滑关闭同过程出现，不等菜单
     * 证据完全消失后无动画跳出。其它家不调用就完全不受影响。
     */
    public static void restoreExternalHiddenAnimatedExternal(
            View bar, long durationMs, float fromTranslationYPx) {
        Holder h = HOLDERS.get(bar);
        if (h == null || !h.live || h.layer == null) return;
        h.externalHidden = false;
        final int gen = ++h.externalRestoreGen;
        h.externalRestoreAnimating = true;
        syncVisibility(h);
        View dock = h.layer.view();
        if (dock.getVisibility() != View.VISIBLE) {
            h.externalRestoreAnimating = false;
            return;
        }
        dock.animate().cancel();
        dock.setAlpha(0f);
        dock.setTranslationY(fromTranslationYPx);
        dock.animate().alpha(1f).translationY(0f)
                .setDuration(Math.max(1L, durationMs))
                .setInterpolator(new android.view.animation.DecelerateInterpolator())
                .withEndAction(() -> {
                    if (gen != h.externalRestoreGen) return;
                    h.externalRestoreAnimating = false;
                    dock.setAlpha(1f);
                    dock.setTranslationY(0f);
                }).start();
    }

    private static void cancelExternalRestoreAnimation(Holder h) {
        if (h == null) return;
        h.externalRestoreGen++;
        h.externalRestoreAnimating = false;
        if (h.layer != null) {
            View dock = h.layer.view();
            dock.animate().cancel();
            dock.setAlpha(1f);
            dock.setTranslationY(0f);
        }
    }

    /**
     * 本家滑动收圆界面触摸落下记录（YouTube Shorts 点头像进别人
     * 主页时区分来源）：手指落下时 Shorts 根层在场才记一笔，之后
     * 别人主页信号出现就认定 Shorts 来源；落下时不在 Shorts 就清掉，
     * 首页进别人主页不误认。只记时刻，不拦触摸。
     */
    public static void onScrollSurfaceTouchExternal(Activity act) {
        if (spec == null || !spec.scrollDirectionCollapse() || act == null) return;
        for (Holder h : new ArrayList<>(HOLDERS.values())) {
            if (h != null && h.live && h.act == act) {
                h.shortsTouchAt = scrollSurfaceSignalVisible()
                        ? SystemClock.uptimeMillis() : 0L;
                return;
            }
        }
    }

    private static String scrollSource(Holder h, boolean surface, boolean channel) {
        if (channel && h.channelFromShorts && !surface) return "Shorts别人主页";
        if (channel && !surface && h.selected == 0) return "首页别人主页";
        if (channel) return "别人主页";
        if (surface) return h.selected == 1 ? "Shorts格" : "首页信息流进Shorts";
        if (h.selected == 0) return "首页";
        return "选中格" + h.selected;
    }

    /**
     * 本家滑动方向信号（YouTube 触摸旁观实测）：上滑收圆；下滑展开
     * 只有一个顶部特例——首页非手动展开没在顶部时下滑收圆/保持圆，
     * 收成圆后点圆手动展开再下滑保持展开、不重新收圆，列表真正滑回
     * 最顶部也自动展开；首页/Shorts 来源别人主页下滑不自动展开、到顶才
     * 展开，点圆手动展开后下滑又收圆（到顶除外）。
     * Shorts 本身和其它来源别人主页下滑展开。
     * 评论/搜索全藏期间不受理。日志记来源、方向、到顶实测和结果。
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
        boolean channel = collapseSignalVisible();
        boolean panel = noCollapseSignalVisible();
        boolean hide = hideSignalVisible()
                && (spec.hideSignalTab() < 0 || h.selected == spec.hideSignalTab());
        boolean eligible = surface || channel || isScrollCollapseTab(h);
        String source = scrollSource(h, surface, channel);
        if (h.externalHidden || hide || panel || !eligible) {
            Glass.log(spec.label() + ":滑动方向未采用 来源=" + source
                    + " 方向=" + (up ? "上滑" : "下滑")
                    + " dy=" + dyPx + "px 原因="
                    + (h.externalHidden ? "本家全藏中" : hide ? "搜索/评论层全藏中"
                            : panel ? "评论面板开着" : "不在首页/Shorts/别人主页")
                    + " 原生栏=" + (measuredHostVisible(h.bar) ? "显示" : "藏")
                    + " 选中格=" + h.selected + " Shorts根层=" + surface
                    + " 别人主页信号=" + channel
                    + " Shorts来源别人主页=" + h.channelFromShorts);
            return false;
        }
        boolean home = h.selected == 0 && !surface && !channel;
        boolean shortsChannel = channel && h.channelFromShorts && !surface;
        // 首页进别人主页与 Shorts 进别人主页同方式（2026-12-26
        // 山口确认 Shorts 别人主页已达到要求，首页别人主页按同一
        // 方式）：进入不收、上滑收圆、下滑没到列表顶部不展开、
        // 到顶部展开、手动展开后下滑再收。初始位置严格认顶部
        // 那套已删，不再量页头初始基准。
        boolean homeChannel = channel && !surface
                && !h.channelFromShorts && h.selected == 0;
        if (!up && (home || shortsChannel || homeChannel)) {
            String dockBefore = h.layer.view().getVisibility() != View.VISIBLE
                    ? "全藏" : h.collapsed ? "收成圆" : "展开";
            String expandReasonBefore = h.scrollExpandReason;
            String measured = scrollTopMeasured(h, shortsChannel || homeChannel, homeChannel);
            if (measured == null) {
                Glass.warn(spec.label() + ":" + source
                        + "下滑没实测到列表信号，不能判断是否到顶部，"
                        + "Dock 不自动展开 方向=下滑 是否顶部=未知 dy=" + dyPx
                        + "px 原生栏="
                        + (measuredHostVisible(h.bar) ? "显示" : "藏")
                        + " Dock前=" + dockBefore
                        + " Dock后=" + dockBefore
                        + " 展开原因前=" + expandReasonBefore);
                return true;
            }
            if (measured.contains("到顶=true")) {
                long topAt = SystemClock.uptimeMillis();
                h.scrollCollapsed = false;
                h.scrollDirectionSeen = true;
                h.scrollEntryExpanded = false;
                // 首页点圆手动展开后下滑到顶仍保留手动展开原因，
                // 之后再下滑没到顶仍保持展开；别人主页到顶照旧。
                if (!(home && "点圆手动".equals(expandReasonBefore))) {
                    h.scrollExpandReason = "滑到顶部";
                }
                syncVisibility(h);
                long expandAt = SystemClock.uptimeMillis();
                Glass.log(spec.label() + ":" + source + "滑到顶部自动展开 方向=下滑"
                        + " 是否顶部=true dy="
                        + dyPx + "px " + measured + " 原生栏="
                        + (h.hostVisible ? "显示" : "藏")
                        + " Dock前=" + dockBefore
                        + " Dock后=" + (h.collapsed ? "收成圆" : "展开")
                        + " 展开原因前=" + expandReasonBefore
                        + " 展开原因后=" + h.scrollExpandReason
                        + (home ? " 下滑开始时刻=" + h.homeTopDownStartAt
                                + " 到顶时刻=" + topAt + " 展开时刻=" + expandAt
                                + " 到顶到展开延迟=" + (expandAt - topAt) + "ms" : ""));
            } else if (home && !h.scrollCollapsed
                    && "点圆手动".equals(expandReasonBefore)) {
                // 山口 2026-12-26 纠正首页口径：收成圆后手动点圆
                // 展开，再下滑不要重新收圆，保持展开。这与非手动
                // 展开（刚进入/滑到顶部等）没到顶下滑保持展开不对
                // 是两回事；手动原因保留，后续下滑继续保持展开。
                h.scrollCollapsed = false;
                h.scrollDirectionSeen = true;
                h.scrollEntryExpanded = false;
                syncVisibility(h);
                Glass.log(spec.label() + ":" + source
                        + "手动展开后下滑保持展开"
                        + " 方向=下滑 是否顶部=false dy="
                        + dyPx + "px " + measured + " 原生栏="
                        + (h.hostVisible ? "显示" : "藏")
                        + " Dock前=" + dockBefore
                        + " Dock后=" + (h.collapsed ? "收成圆" : "展开")
                        + " 展开原因前=" + expandReasonBefore
                        + " 展开原因后=" + h.scrollExpandReason);
            } else if (home || (!h.scrollCollapsed
                    && "点圆手动".equals(h.scrollExpandReason))) {
                // 首页非手动展开没在顶部时下滑收圆/保持圆：刚进入/
                // 滑到顶部等原因展开后下滑没到顶保持展开不对
                // （2026-12-26 真机）；0.2.177 一律收圆过头，手动
                // 展开已在上一分支保持展开。别人主页仍只认手动
                // 展开后下滑收圆，不扩到 Shorts/别人主页。
                h.scrollCollapsed = true;
                h.scrollDirectionSeen = true;
                h.scrollEntryExpanded = false;
                h.scrollCollapseReason = home
                        ? "首页下滑没到顶部" : "手动展开后下滑";
                syncVisibility(h);
                Glass.log(spec.label() + ":" + source
                        + (home ? "下滑没到顶部收圆/保持圆"
                                : "手动展开后下滑收圆")
                        + " 方向=下滑 是否顶部=false dy="
                        + dyPx + "px " + measured + " 原生栏="
                        + (h.hostVisible ? "显示" : "藏")
                        + " Dock前=" + dockBefore
                        + " Dock后=" + (h.collapsed ? "收成圆" : "展开")
                        + " 展开原因前=" + expandReasonBefore);
            } else {
                Glass.log(spec.label() + ":" + source
                        + "下滑未到顶部不自动展开 方向=下滑 是否顶部=false dy="
                        + dyPx + "px " + measured + " 原生栏="
                        + (measuredHostVisible(h.bar) ? "显示" : "藏")
                        + " Dock前=" + dockBefore
                        + " Dock后=" + (h.collapsed ? "保持收成圆" : "保持展开")
                        + " 展开原因前=" + expandReasonBefore);
            }
            return true;
        }
        h.scrollCollapsed = up;
        h.scrollDirectionSeen = true;
        h.scrollEntryExpanded = false;
        if (up) {
            h.scrollCollapseReason = "上滑";
            // 首页上滑重新收圆后，旧的手动展开原因作废；之后下滑
            // 没到顶按非手动展开处理，不误用上一次手动展开。
            if (home) {
                h.scrollExpandReason = "上滑收圆";
            }
        }
        if (!up) h.scrollExpandReason = "下滑";
        if (surface) {
            h.autoCollapseResetReason = up ? "Shorts上滑" : "Shorts下滑展开";
        }
        syncVisibility(h);
        // 非 Shorts 来源别人主页下滑时原生栏已经回来：方向状态使命
        // 完成，清掉，后面继续跟原生走。Shorts 来源别人主页不走这条，
        // 下滑只认列表到顶部。
        if (!up && h.hostVisible && !surface && channel && !h.channelFromShorts
                && h.selected != 0) {
            h.scrollDirectionSeen = false;
            h.scrollNativeHiddenSeen = false;
        }
        Glass.log(spec.label() + ":滑动方向 来源=" + source
                + " 方向=" + (up ? "上滑" : "下滑")
                + " dy=" + dyPx + "px 原生栏=" + (h.hostVisible ? "显示" : "藏")
                + " 选中格=" + h.selected + " Shorts根层=" + surface
                + " 别人主页信号=" + channel
                + " Shorts来源别人主页=" + h.channelFromShorts
                + " Dock=" + (h.layer.view().getVisibility() != View.VISIBLE
                        ? "全藏" : h.collapsed ? "收成圆" : "展开"));
        return true;
    }

    /**
     * Reels 滑动方向信号（Instagram 本家触摸旁观实测）：只在选中
     * Reels 格、原生栏显示、文案/弹层没全藏时受理。上滑收圆，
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
        boolean hide = hideSignalVisible()
                && (spec.hideSignalTab() < 0 || h.selected == spec.hideSignalTab());
        if (!isScrollCollapseTab(h) || h.externalHidden || hide
                || !measuredHostVisible(h.bar)) {
            Glass.log(spec.label() + ":Reels滑动方向未采用 方向="
                    + (up ? "上滑" : "下滑") + " dy=" + dyPx + "px 原因="
                    + (!isScrollCollapseTab(h) ? "不在Reels格"
                            : h.externalHidden ? "文案/加号全藏中"
                            : hide ? "评论/分享/更多弹层全藏中"
                            : "原生栏藏着的二级页")
                    + " 选中格=" + h.selected
                    + " 原生栏=" + (measuredHostVisible(h.bar) ? "显示" : "藏"));
            return false;
        }
        boolean before = h.tabSwipeCollapsed;
        h.tabSwipeCollapsed = up;
        h.tabCollapseManualExpanded = false;
        h.tabCollapseReason = up ? "上滑" : "下滑";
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
     * 不等抬手后 150/400/800ms 延迟复查。没到顶部不展开。Shorts、
     * Shorts别人主页、评论/搜索全藏期间不受理。返回 0=不受理/停，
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
        boolean channel = collapseSignalVisible();
        boolean home = h.selected == 0 && !surface && !channel;
        if (!home || h.externalHidden || noCollapseSignalVisible()
                || hideSignalVisible()) return 0;
        if (downStartAt > 0 && h.homeTopDownStartAt != downStartAt) {
            h.homeTopDownStartAt = downStartAt;
            Glass.log(spec.label() + ":首页下滑开始 时刻=" + downStartAt
                    + " 阶段=" + phase + " Dock=收成圆");
        }
        String measured = scrollTopMeasured(h, false, false);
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
     * 列表到顶复查（手指抬起后惯性滑到顶部时调用）：首页和
     * 首页/Shorts 来源别人主页 Dock 收成圆时受理，实测列表不能再往上滚才自动
     * 展开。返回是否已经展开。
     */
    public static boolean onScrollTopCheckExternal(Activity act) {
        if (spec == null || !spec.scrollDirectionCollapse() || act == null) return false;
        Holder h = null;
        for (Holder cand : new ArrayList<>(HOLDERS.values())) {
            if (cand != null && cand.live && cand.act == act) { h = cand; break; }
        }
        if (h == null || h.layer == null || !h.scrollCollapsed) return false;
        boolean surface = scrollSurfaceSignalVisible();
        boolean channel = collapseSignalVisible();
        boolean home = h.selected == 0 && !surface && !channel;
        boolean shortsChannel = channel && h.channelFromShorts && !surface;
        boolean homeChannel = channel && !surface
                && !h.channelFromShorts && h.selected == 0;
        if ((!home && !shortsChannel && !homeChannel) || noCollapseSignalVisible()
                || hideSignalVisible() || h.externalHidden) return false;
        String source = scrollSource(h, surface, channel);
        String measured = scrollTopMeasured(h, shortsChannel || homeChannel, homeChannel);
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
                + (home ? " 下滑开始时刻=" + h.homeTopDownStartAt
                        + " 到顶时刻=" + topAt + " 展开时刻=" + expandAt
                        + " 到顶到展开延迟=" + (expandAt - topAt) + "ms" : ""));
        if (home) {
            Glass.warn(spec.label() + ":首页到顶展开走了抬手后延迟复查兜底，"
                    + "即时判定没先抓到 下滑开始时刻=" + h.homeTopDownStartAt
                    + " 展开时刻=" + expandAt);
        }
        return !h.collapsed;
    }

    /**
     * 实测列表是否到顶。首页本身只认能不能再往上滚，判据不变
     * （山口 2026-12-26：首页就是这样的没问题，只是返回到顶部
     * 慢一拍，时机已在 0.2.168 改）。别人主页严格实测结果列表
     * 第一项位置为 0、顶边贴住列表顶边且不能再往上滚；
     * 首页进别人主页另加一道页头门槛（2026-12-26 真机：上滑
     * 收圆后立马自动展开，滑过横幅/头像/标题/订阅才不展开）：
     * 页头还没滑完时滚动先被页头吃掉，列表本身没动、第一项
     * 仍贴顶，单看列表误报到顶，抬手复查就把圆展开。首页
     * 别人主页必须页头信号顶边回到刚进入的基准才算顶部；
     * Shorts 别人主页已确认达到要求，不加这道门槛、判据不变。
     * 第一项或页头基准证据量不到记警告并按没到顶。
     */
    private static String scrollTopMeasured(Holder h, boolean channel,
            boolean homeChannel) {
        synchronized (SCROLL_TOP_SIGNALS) {
            View best = null;
            int bestDepth = -1;
            boolean bestContains = false;
            int shown = 0;
            for (View v : SCROLL_TOP_SIGNALS) {
                if (v == null || !v.isAttachedToWindow() || !v.isShown()
                        || v.getHeight() <= 0) continue;
                shown++;
                int depth = channel ? commonAncestorDepth(v) : 0;
                boolean contains = channel && containsCollapseSignal(v);
                if (best == null || depth > bestDepth
                        || (depth == bestDepth && contains && !bestContains)) {
                    best = v;
                    bestDepth = depth;
                    bestContains = contains;
                }
            }
            if (best == null) return null;
            String sigId = "?";
            try { sigId = best.getResources().getResourceEntryName(best.getId()); }
            catch (Throwable ignored) {}
            boolean canUp = best.canScrollVertically(-1);
            int[] listLoc = new int[2];
            best.getLocationOnScreen(listLoc);
            int listTop = listLoc[1];
            String base = "列表id=" + sigId + " 类=" + best.getClass().getName()
                    + " 显示中列表=" + shown
                    + (channel ? " 与别人主页共同祖先深=" + bestDepth
                            + " 含别人主页信号=" + bestContains : "")
                    + " 列表顶边=" + listTop
                    + " 列表顶部padding=" + best.getPaddingTop()
                    + " 列表scrollY=" + best.getScrollY()
                    + " 能上滚=" + canUp
                    + " 能下滚=" + best.canScrollVertically(1);
            if (!channel) return base + " 到顶=" + !canUp;
            // 严格实测第一项：位置、顶边、与列表顶边的差。
            View first = null;
            int firstPos = -1;
            int firstTop = Integer.MIN_VALUE;
            if (best instanceof ViewGroup) {
                ViewGroup group = (ViewGroup) best;
                for (int i = 0; i < group.getChildCount(); i++) {
                    View child = group.getChildAt(i);
                    if (child == null || child.getVisibility() != View.VISIBLE
                            || child.getHeight() <= 0) continue;
                    int[] loc = new int[2];
                    child.getLocationOnScreen(loc);
                    int top = loc[1];
                    int bottom = top + child.getHeight();
                    // 只看与列表可见区相交的子项，屏外预挂的不算第一项。
                    if (bottom <= listTop || top >= listTop + best.getHeight()) continue;
                    int pos = adapterPosition(best, child);
                    if (first == null || (pos >= 0 && (firstPos < 0 || pos < firstPos))
                            || (pos < 0 && firstPos < 0 && top < firstTop)) {
                        first = child;
                        firstPos = pos;
                        firstTop = top;
                    }
                }
            }
            if (first == null || firstPos < 0) {
                Glass.warn(spec.label() + ":别人主页顶部严格实测没量到第一项位置，"
                        + "按没到顶处理 " + base
                        + " 第一项位置=" + firstPos
                        + " 第一项顶边=" + (first == null ? "无" : firstTop)
                       );
                return base + " 第一项位置=" + firstPos
                        + " 第一项顶边=" + (first == null ? "无" : firstTop)
                       
                        + " 严格证据缺失=true 到顶=false";
            }
            int expectTop = listTop + best.getPaddingTop();
            int topGap = firstTop - expectTop;
            boolean listStrict = !canUp && firstPos == 0
                    && Math.abs(topGap) <= 2;
            // 首页别人主页页头门槛：信号顶边回到刚进入基准才算
            // 页头完全展开。基准/当前信号量不到按没到顶，不假报。
            String headerInfo = "";
            boolean headerTop = true;
            if (homeChannel) {
                int[] signal = homeChannelSignalTop(h);
                int baseline = h.homeChannelSignalTopBaseline;
                if (signal == null || baseline == Integer.MIN_VALUE) {
                    headerTop = false;
                    headerInfo = " 页头信号顶边=" + (signal == null ? "无" : signal[0])
                            + " 页头基准顶边="
                            + (baseline == Integer.MIN_VALUE ? "无" : baseline)
                            + " 页头回基准=false";
                } else {
                    int headerGap = baseline - signal[0];
                    headerTop = headerGap <= 2;
                    headerInfo = " 页头信号顶边=" + signal[0]
                            + " 页头基准顶边=" + baseline
                            + " 页头差=" + headerGap + "px"
                            + " 页头回基准=" + headerTop;
                }
            }
            boolean strictTop = listStrict && headerTop;
            if (!canUp && !strictTop) {
                Glass.warn(spec.label() + ":别人主页不能上滚但严格顶部不成立，"
                        + "按没到顶处理 " + base
                        + " 第一项位置=" + firstPos + " 第一项顶边=" + firstTop
                        + " 期望顶边=" + expectTop + " 顶边差=" + topGap + "px"
                        + headerInfo
                       );
            }
            return base + " 第一项位置=" + firstPos
                    + " 第一项顶边=" + firstTop
                    + " 期望顶边=" + expectTop
                    + " 顶边差=" + topGap + "px"
                    + headerInfo
                    + " 到顶=" + strictTop;
        }
    }


    /** 列表子项的 adapter 位置（RecyclerView 反射，量不到返回 -1）。 */
    private static int adapterPosition(View list, View child) {
        try {
            Method m = list.getClass().getMethod("getChildAdapterPosition", View.class);
            Object r = m.invoke(list, child);
            if (r instanceof Integer) return (Integer) r;
        } catch (Throwable ignored) {}
        try {
            Method lm = list.getClass().getMethod("getLayoutManager");
            Object manager = lm.invoke(list);
            if (manager != null) {
                Method pos = manager.getClass().getMethod("getPosition", View.class);
                Object r = pos.invoke(manager, child);
                if (r instanceof Integer) return (Integer) r;
            }
        } catch (Throwable ignored) {}
        return -1;
    }

    /** v 是否是任一已登记别人主页信号的祖先（同一页列表才包含页头信号）。 */
    private static boolean containsCollapseSignal(View v) {
        synchronized (COLLAPSE_SIGNALS) {
            for (View sig : COLLAPSE_SIGNALS) {
                View cur = sig;
                for (int i = 0; i < 32 && cur != null; i++) {
                    if (cur == v) return true;
                    Object p = cur.getParent();
                    cur = p instanceof View ? (View) p : null;
                }
            }
        }
        return false;
    }

    /** v 与任一已登记别人主页信号的共同祖先深度（越深越像同一页）。 */
    private static int commonAncestorDepth(View v) {
        java.util.Set<View> ancestors =
                Collections.newSetFromMap(new WeakHashMap<View, Boolean>());
        View cur = v;
        for (int i = 0; i < 32 && cur != null; i++) {
            ancestors.add(cur);
            Object p = cur.getParent();
            cur = p instanceof View ? (View) p : null;
        }
        int best = -1;
        synchronized (COLLAPSE_SIGNALS) {
            for (View sig : COLLAPSE_SIGNALS) {
                View c = sig;
                int depth = 0;
                for (int i = 0; i < 32 && c != null; i++) {
                    if (ancestors.contains(c)) {
                        // 从信号往上走得越少，共同祖先越深、越像同一页。
                        best = Math.max(best, 32 - depth);
                        break;
                    }
                    Object p = c.getParent();
                    c = p instanceof View ? (View) p : null;
                    depth++;
                }
            }
        }
        return best;
    }

    /** 本家机制停/恢复玻璃采样（视频面画进采样层是黑块时停采，玻璃留半透明材质）。 */
    public static void setBackdropSuppressedExternal(View bar, boolean suppressed) {
        Holder h = HOLDERS.get(bar);
        if (h != null && h.layer != null) h.layer.setBackdropSuppressed(suppressed);
    }

    /**
     * 本家机制把内容层还原原生位置：下边距/下内边距还回记账原值，
     * 并禁止后续再铺底拉伸（卡片位置跟原生一致，代价是 Dock 后面露窗口底，
     * 由本家清根背景+导航栏透明处理，日志如实报缺口）。
     */
    public static void restorePulledContentExternal(View bar) {
        Holder h = HOLDERS.get(bar);
        if (h == null) return;
        h.noPull = true;
        for (java.util.Map.Entry<View, int[]> e : h.marginSaved.entrySet()) {
            ViewGroup.LayoutParams lp = e.getKey().getLayoutParams();
            if (lp instanceof ViewGroup.MarginLayoutParams
                    && ((ViewGroup.MarginLayoutParams) lp).bottomMargin != e.getValue()[0]) {
                ((ViewGroup.MarginLayoutParams) lp).bottomMargin = e.getValue()[0];
                try { e.getKey().setLayoutParams(lp); } catch (Throwable ignored) {}
            }
        }
        for (java.util.Map.Entry<View, int[]> e : h.padSaved.entrySet()) {
            View v = e.getKey();
            if (v.getPaddingBottom() != e.getValue()[0]) {
                try {
                    v.setPadding(v.getPaddingLeft(), v.getPaddingTop(),
                            v.getPaddingRight(), e.getValue()[0]);
                    if (v instanceof ViewGroup) {
                        ((ViewGroup) v).setClipToPadding(e.getValue()[1] == 1);
                    }
                } catch (Throwable ignored) {}
            }
        }
        h.pulledContent = null;
    }

    /**
     * 本家机制内容铺底保原生位置：内容层下边距归零伸到屏底，但下内边距
     * 补回原生栏那截，子页面高度/卡片位置不变；内容层背景设为页面底色，
     * Dock 后面那条是页面底色延伸，不是窗口底色。原值记账拆时还。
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
            if (bgColor != 0) {
                if (!h.bgSetSaved.containsKey(content)) {
                    h.bgSetSaved.put(content, content.getBackground());
                }
                Drawable cur = content.getBackground();
                if (!(cur instanceof android.graphics.drawable.ColorDrawable)
                        || ((android.graphics.drawable.ColorDrawable) cur).getColor() != bgColor) {
                    h.applying = true;
                    try { content.setBackgroundColor(bgColor); }
                    finally { h.applying = false; }
                }
            }
            h.pulledContent = content;
        } catch (Throwable ignored) {}
    }

    /**
     * 本家机制给一层设背景 drawable（页面自己的背景延伸到 Dock 后面，
     * 不刷纯色）；原背景记账，拆除时由 restoreBaseLayers 还原。
     * 已是同一 drawable 就不重复设。返回实测背景是否已是它。
     */
    public static boolean setBgDrawableExternal(View bar, View v, Drawable bg) {
        Holder h = HOLDERS.get(bar);
        if (h == null || v == null || bg == null) return false;
        if (v.getBackground() == bg) return true;
        if (!h.bgSetSaved.containsKey(v)) h.bgSetSaved.put(v, v.getBackground());
        h.applying = true;
        try { v.setBackground(bg); } catch (Throwable ignored) {
        } finally { h.applying = false; }
        return v.getBackground() == bg;
    }

    /** 本家机制采样垫色：视频面画不进采样层留黑洞时，先垫页面底色再画，玻璃有模糊不发黑。 */
    public static void setPaintFillExternal(View bar, int color) {
        Holder h = HOLDERS.get(bar);
        if (h != null) h.paintFillColor = color;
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
            boolean surface, boolean panelOpen) {
        if (spec == null || !spec.followBarAncestors()) return;
        boolean channel = collapseSignalVisible();
        String sig = state + "/" + h.hostVisible + "/" + h.selected + "/"
                + surface + "/" + channel + "/" + panelOpen + "/"
                + h.scrollCollapsed + "/" + h.scrollDirectionSeen + "/"
                + h.scrollEntryExpanded;
        if (sig.equals(h.visibilityStateLogged)) return;
        h.visibilityStateLogged = sig;
        Glass.log(spec.label() + ":显隐实测 Dock=" + state
                + " 原生栏=" + (h.hostVisible ? "显示" : "藏")
                + " 选中格=" + h.selected
                + " Shorts根层=" + surface
                + " 别人主页信号=" + channel
                + " 评论面板=" + panelOpen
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
     * Shorts 展开停留自动收圆计时：只在滑动收圆界面本身展开、没进
     * 别人主页、评论/搜索没全藏时计时；离开界面、进别人主页、评论
     * 全藏、已收圆都取消。方向滑动、点圆手动展开、刚进入和关评论
     * 恢复展开都重新计时，日志记开始/重置原因和自动收起时刻。
     */
    private static void updateAutoCollapse(Holder h) {
        if (spec == null || h == null || !h.live || h.layer == null) return;
        long ms = spec.scrollSurfaceAutoCollapseMs();
        if (ms <= 0) return;
        boolean surface = scrollSurfaceSignalVisible();
        boolean channel = collapseSignalVisible();
        boolean panel = noCollapseSignalVisible();
        boolean hide = hideSignalVisible()
                && (spec.hideSignalTab() < 0 || h.selected == spec.hideSignalTab());
        boolean eligible = surface && !channel && !panel && !hide
                && !h.externalHidden && !h.scrollCollapsed && !h.collapsed
                && h.layer.view().getVisibility() == View.VISIBLE;
        String source = scrollSource(h, surface, channel);
        if (!eligible) {
            if (h.autoCollapseArmed) {
                h.autoCollapseArmed = false;
                h.autoCollapseGen++;
                Glass.log(spec.label() + ":Shorts自动收圆计时取消 来源=" + source
                        + " 原因=" + (!surface ? "离开Shorts界面"
                                : channel ? "进别人主页"
                                : panel ? "评论打开全藏"
                                : hide ? "搜索/评论层全藏"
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
                ? "Shorts展开" : h.autoCollapseResetReason;
        h.autoCollapseResetReason = "";
        h.autoCollapseArmed = true;
        final int gen = ++h.autoCollapseGen;
        h.autoCollapseDeadline = SystemClock.uptimeMillis() + ms;
        Glass.log(spec.label() + ":Shorts自动收圆计时开始 来源=" + source
                + " 原因=" + reason + " 停留=" + (ms / 1000) + "秒"
                + " 选中格=" + h.selected + " Dock=展开");
        h.layer.view().postDelayed(() -> {
            if (gen != h.autoCollapseGen || !h.live || h.layer == null) return;
            h.autoCollapseArmed = false;
            boolean stillSurface = scrollSurfaceSignalVisible();
            boolean stillChannel = collapseSignalVisible();
            if (!stillSurface || stillChannel || noCollapseSignalVisible()
                    || hideSignalVisible() || h.externalHidden
                    || h.scrollCollapsed || h.collapsed) {
                Glass.log(spec.label() + ":Shorts自动收圆未触发 来源="
                        + scrollSource(h, stillSurface, stillChannel)
                        + " 原因=到时已不在Shorts展开状态");
                return;
            }
            h.scrollCollapsed = true;
            h.scrollDirectionSeen = true;
            h.scrollEntryExpanded = false;
            h.scrollCollapseReason = "停留30秒自动";
            syncVisibility(h);
            Glass.log(spec.label() + ":Shorts停留30秒自动收圆 来源="
                    + scrollSource(h, stillSurface, stillChannel)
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
        boolean channel = collapseSignalVisible();
        boolean panelOpen = noCollapseSignalVisible();
        if (scrollHost) {
            // 进/出 Shorts 界面、进/出别人主页都清滑动状态：刚进去
            // Dock 保持展开，进去以后上滑收圆、下滑展开，不带旧状态。
            if (surface != h.prevScrollSurfaceVisible) {
                h.prevScrollSurfaceVisible = surface;
                resetScrollCollapse(h, false);
                if (surface) h.autoCollapseResetReason = "进入Shorts界面";
            }
            if (channel != h.prevChannelVisible) {
                h.prevChannelVisible = channel;
                if (channel) {
                    long now = SystemClock.uptimeMillis();
                    boolean touchFromShorts = h.shortsTouchAt > 0
                            && now - h.shortsTouchAt <= 3000L;
                    h.channelFromShorts = surface || h.selected == 1
                            || touchFromShorts;
                    boolean homeChannel = !h.channelFromShorts
                            && !surface && h.selected == 0;
                    Glass.log(spec.label() + ":别人主页进入 来源="
                            + (homeChannel ? "首页别人主页"
                                    : h.channelFromShorts ? "Shorts别人主页"
                                    : "非Shorts别人主页")
                            + " 选中格=" + h.selected + " Shorts根层=" + surface
                            + " Shorts触摸落下=" + touchFromShorts
                            + " Dock=刚进入展开"
                            + (homeChannel || h.channelFromShorts
                                    ? "，上滑收圆，下滑划到列表顶部才展开，"
                                            + "手动展开后下滑再收" : ""));
                    h.shortsTouchAt = 0L;
                    resetScrollCollapse(h, true);
                    // 首页别人主页刚进入页头完全展开：清旧基准后
                    // 登记页头信号顶边，后面到顶判定认它回没回基准。
                    h.homeChannelSignalId = View.NO_ID;
                    h.homeChannelSignalTopBaseline = Integer.MIN_VALUE;
                    if (homeChannel) {
                        captureHomeChannelBaseline(h, "刚进入");
                    }
                } else {
                    h.channelFromShorts = false;
                    h.shortsTouchAt = 0L;
                    h.homeChannelSignalId = View.NO_ID;
                    h.homeChannelSignalTopBaseline = Integer.MIN_VALUE;
                    resetScrollCollapse(h, false);
                }
            }
            // 首页别人主页在场期间页头基准只抬不降：进入动画落定
            // 后顶边更靠下就更新到真基准；上滑收起顶边上移不更新。
            if (channel && !surface && !h.channelFromShorts
                    && h.selected == 0) {
                captureHomeChannelBaseline(h, "在场复查");
            }
            // 首页/别人主页方向状态和原生栏对账：上滑后原生栏藏掉记一笔，
            // 原生栏再回来（下滑/回顶）就清方向状态，后面继续跟原生走。
            if (h.scrollDirectionSeen && !h.hostVisible) {
                h.scrollNativeHiddenSeen = true;
            } else if (h.scrollDirectionSeen && h.hostVisible
                    && h.scrollNativeHiddenSeen && !surface
                    && ((channel && !h.channelFromShorts && h.selected != 0)
                            || (!channel && h.selected != 0))) {
                // 非 Shorts 来源别人主页（首页来源除外）下滑原生栏回来
                // 后清方向状态；首页、Shorts 来源和首页来源别人主页
                // 下滑不自动展开，只认列表滑到顶部，不走这条。
                resetScrollCollapse(h, false);
            }
            // 首页/别人主页刚进入时原生栏在场，展开锁存使命完成；
            // Shorts 格不走这条，根层出现前靠锁存保持展开。
            if (h.scrollEntryExpanded && h.hostVisible && !surface
                    && h.selected != 1) {
                h.scrollEntryExpanded = false;
            }
        }
        if (h.externalHidden) {
            // 本家机制要求全藏（如 Instagram Reels 文案展开）：Dock 和挡板
            // 都藏，收圆状态不动，解除后走下面正常显隐回来。
            h.tabCollapseLogged = "";
            h.layer.view().setVisibility(View.GONE);
            if (h.shield != null) h.shield.setVisibility(View.GONE);
            return;
        }
        if (hideSignalVisible()
                && (spec == null || spec.hideSignalTab() < 0
                        || h.selected == spec.hideSignalTab())) {
            // 隐藏信号开着（YouTube 搜索/Shorts 评论层）：Dock 全藏（不收圆），
            // 滑动收圆状态保留，关掉恢复打开前的圆或展开。评论面板走下面分支。
            h.tabCollapseLogged = "";
            fullHideDock(h);
            logVisibilityState(h, "全藏(隐藏信号)", surface, panelOpen);
            return;
        }
        if (spec != null && panelOpen != h.panelSignalLogged) {
            h.panelSignalLogged = panelOpen;
            if (!panelOpen) h.autoCollapseResetReason = "关评论恢复";
            Glass.log(spec.label() + ":评论面板" + (panelOpen ? "开" : "关")
                    + " 原生栏=" + (h.hostVisible ? "显示" : "藏")
                    + " 选中格=" + h.selected
                    + (panelOpen
                            ? (surface || h.selected == 1 || !h.hostVisible
                                    ? "，Dock 全藏不收圆" : "，Dock 跟原生显示不收圆")
                            : "，Dock 恢复打开前状态"));
        }
        if (panelOpen) {
            // 评论面板开着 Dock 不收圆：Shorts/原生栏藏着时全藏，首页
            // 原生栏在时照常展开显示。滑动状态保留，关评论恢复原状态。
            if (surface || h.selected == 1 || !h.hostVisible) {
                fullHideDock(h);
                restoreNavOnly(h);
                logVisibilityState(h, "全藏(评论面板)", surface, panelOpen);
            } else {
                expandDock(h);
                logVisibilityState(h, "显示(评论面板)", surface, panelOpen);
            }
            return;
        }
        if (scrollHost && (surface || channel || isScrollCollapseTab(h))) {
            // YouTube 首页/Shorts/首页点进 Shorts/别人主页同一套，
            // 顶部特例两个：刚切换或刚进入保持展开，上滑收圆；
            // Shorts 本身和非 Shorts 来源别人主页下滑展开，首页和
            // Shorts 来源别人主页下滑不自动展开、列表滑回最顶部才
            // 自动展开；首页点圆手动展开后下滑保持展开，别人主页
            // 点圆手动展开后下滑又收圆（到顶除外）。
            // Shorts 界面
            // 和已实测到方向时以方向状态为准；还没滑过且原生栏藏着的
            // 首页/普通页仍按原生藏栏收圆，不把展开带进普通视频页。
            boolean useDirection = surface || h.scrollDirectionSeen
                    || h.scrollEntryExpanded;
            if (useDirection) {
                if (h.scrollCollapsed) {
                    collapseDock(h);
                    logVisibilityState(h, "收圆(" + h.scrollCollapseReason + ")",
                            surface, panelOpen);
                } else {
                    expandDock(h);
                    logVisibilityState(h, "展开(" + h.scrollExpandReason + ")",
                            surface, panelOpen);
                }
            } else if (h.hostVisible) {
                expandDock(h);
                logVisibilityState(h, "显示", surface, panelOpen);
            } else {
                collapseDock(h);
                logVisibilityState(h, "收圆(原生藏栏)", surface, panelOpen);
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
            logVisibilityState(h, "显示", surface, panelOpen);
        } else if (canCollapse(h)) {
            // 原生栏藏掉且在收圆格：Dock 收成左下角圆（动画在渲染层）。
            collapseDock(h);
            logVisibilityState(h, "收圆(原生藏栏)", surface, panelOpen);
        } else {
            fullHideDock(h);
            restoreNavOnly(h);
            logVisibilityState(h, "全藏(跟原生)", surface, panelOpen);
        }
    }

    private static void showDock(Holder h) {
        if (h.layer == null) return;
        h.layer.view().setVisibility(View.VISIBLE);
        if (!h.externalRestoreAnimating) {
            h.layer.view().setAlpha(1f);
            h.layer.view().setTranslationY(0f);
        }
        if (h.shield != null) h.shield.setVisibility(View.VISIBLE);
    }

    private static boolean canCollapse(Holder h) {
        if (spec == null || !spec.collapseOnHide()) return false;
        for (int t : spec.collapseTabs()) if (h.selected == t) return true;
        // 别人主页等本家收圆信号不看选中格：从任意格点进去，
        // 原生栏藏掉都收圆；隐藏信号（评论/搜索）优先级更高，先全藏。
        return collapseSignalVisible();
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
            if (lowRefresh(h)) {
                // 先记目标格再转发原生点击：宿主切页中间态报回旧选中时，
                // 确认窗口内不许把高亮推回旧格（同 Muse 点格确认窗口）。
                noteOptimisticSelected(h, index);
            }
            boolean ok = false;
            try { ok = cell.performClick(); } catch (Throwable ignored) {}
            if (!ok) {
                // 格子本身不可点时合成一次触摸落到格子中心，走原生触摸链。
                int w = Math.max(cell.getWidth(), 48);
                int ht = Math.max(cell.getHeight(), h.barHeightPx > 0 ? h.barHeightPx : 48);
                long now = android.os.SystemClock.uptimeMillis();
                MotionEvent down = MotionEvent.obtain(now, now,
                        MotionEvent.ACTION_DOWN, w / 2f, ht / 2f, 0);
                MotionEvent up = MotionEvent.obtain(now, now + 60,
                        MotionEvent.ACTION_UP, w / 2f, ht / 2f, 0);
                try {
                    cell.dispatchTouchEvent(down);
                    cell.dispatchTouchEvent(up);
                } finally {
                    down.recycle();
                    up.recycle();
                }
            }
            h.selected = index;
            if (spec != null && spec.scrollDirectionCollapse()) {
                // 正常点 tab 切换：新界面 Dock 先展开，不直接收圆。
                resetScrollCollapse(h, true);
                syncVisibility(h);
            } else if (spec != null && spec.swipeDirectionCollapseTab()) {
                // 点进 Reels 当帧展开、离开当帧恢复，不等延后刷新；
                // 点格本身不收圆，上滑方向信号到了才收圆。
                syncVisibility(h);
            }
            if (lowRefresh(h)) {
                // 不逐帧取选中动画：松手/点格后只延后补刷一次，
                // 取宿主选中动画落定后的最终图标两态。
                h.refreshPending = true;
                scheduleDelayedRefresh(h, LOW_REFRESH_RELEASE_FREEZE_MS);
            } else {
                refreshFrames(h, 36);
            }
            if (spec != null) spec.onSelectedChanged(h.bar, h.decor, index);
        } catch (Throwable t) {
            Glass.warnOnce("unified-tap-" + spec.pkg(),
                    spec.label() + ":转发原生格子点击失败 " + t);
        }
    }

    // ------------------------------------------------------------------ 刷新

    // 低刷新四家：松手后冻结补刷的毫秒数（高亮弹簧动画走完再补刷一次）。
    private static final long LOW_REFRESH_RELEASE_FREEZE_MS = 520L;
    // 低刷新四家：点格目标确认窗口，窗口内宿主旧选中不许推回高亮。
    private static final long LOW_REFRESH_OPTIMISTIC_MS = 900L;

    private static boolean lowRefresh(Holder h) {
        return spec != null && spec.lowRefreshDrag();
    }

    private static boolean refreshFrozen(Holder h) {
        return h.dragging
                || SystemClock.uptimeMillis() < h.dragFreezeUntilMs;
    }

    private static void noteOptimisticSelected(Holder h, int index) {
        h.optimisticSelected = index;
        h.optimisticUntilMs =
                SystemClock.uptimeMillis() + LOW_REFRESH_OPTIMISTIC_MS;
        h.selected = index;
    }

    /** 低刷新四家延后补刷：只排一次，新的排队作废旧的。 */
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
        if (lowRefresh(h) && refreshFrozen(h)) {
            // 按下/拖动/松手冻结期：只记待补刷，不排下一帧刷新抢手势；
            // 松手回调会统一延后补刷一次。
            h.refreshPending = true;
            if (!h.dragging) {
                scheduleDelayedRefresh(h, LOW_REFRESH_RELEASE_FREEZE_MS);
            }
            return;
        }
        int gen = ++h.refreshGen;
        h.layer.view().postOnAnimation(() -> {
            if (h.live && gen == h.refreshGen) refresh(h);
        });
    }

    /** 点击后有界逐帧刷新：把原生选中动画的中间帧也取进来，帧数用完就停。 */
    private static void refreshFrames(Holder h, int frames) {
        if (!h.live || h.layer == null || frames <= 0) return;
        if (lowRefresh(h)) {
            // 低刷新四家不逐帧推选中动画中间帧，只延后补刷最终态一次。
            h.refreshPending = true;
            scheduleDelayedRefresh(h, LOW_REFRESH_RELEASE_FREEZE_MS);
            return;
        }
        h.layer.view().postOnAnimation(() -> {
            if (!h.live) return;
            refresh(h);
            refreshFrames(h, frames - 1);
        });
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
        if (lowRefresh(h) && refreshFrozen(h)) {
            // 松手后冻结期内的刷新一律延后，不抢高亮落点动画。
            h.refreshPending = true;
            scheduleDelayedRefresh(h, LOW_REFRESH_RELEASE_FREEZE_MS);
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
            if (lowRefresh(h) && h.optimisticSelected >= 0
                    && h.optimisticSelected < cells.size()
                    && SystemClock.uptimeMillis() < h.optimisticUntilMs
                    && selected != h.optimisticSelected) {
                // 点格确认窗口内宿主报回旧选中：不推回高亮，窗口过后
                // 再补刷一次按宿主实测对账（真没切页也能恢复）。
                Glass.log(spec.label() + ":低刷新确认窗口内忽略旧选中 格="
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
            boolean[] keepColor = new boolean[cells.size()];
            StringBuilder sig = new StringBuilder();
            sig.append(cells.size()).append('/').append(selected)
                    .append('/').append(labelColors == null ? 0 : labelColors[0])
                    .append('/').append(labelColors == null || labelColors.length < 2
                            ? 0 : labelColors[1]);
            for (int i = 0; i < cells.size(); i++) {
                CellInfo info = readCell(cells.get(i));
                labels[i] = spec != null && spec.noLabels() ? "" : info.label;
                icons[i] = info.icon;
                if (spec != null) {
                    Bitmap override = spec.iconOverride(i, cells.size(), cells.get(i));
                    if (override != null) icons[i] = override;
                }
                badges[i] = info.badge;
                badgeTexts[i] = info.badgeText;
                keepColor[i] = true; // 原生图标原色，不重染
                sig.append('|').append(labels[i]).append(':').append(badges[i])
                        .append(':').append(badgeTexts[i])
                        .append(':').append(icons[i] == null ? 0
                                : System.identityHashCode(icons[i]));
            }
            if (lowRefresh(h)) {
                pushLowRefresh(h, labels, icons, badges, badgeTexts,
                        keepColor, labelColors, selected);
                return;
            }
            // 图标位图每帧新画，签名只比文字/角标/选中/格数；图标本身靠
            // setSelected/setText/setImage 钩子和点击逐帧刷新驱动，不靠签名拦。
            String s = sig.toString();
            boolean sameText = s.equals(h.lastSignature);
            h.lastSignature = s;
            h.lastIcons = icons;
            if (sameText && h.layer.hasDrawn()) {
                // 文字角标选中都没变：只同步选中（拖动高亮在渲染层自己走）。
                h.layer.setTabs(labels, icons, selected);
                pushLabelColors(h, labelColors);
                return;
            }
            h.layer.setTabs(labels, icons, selected);
            pushLabelColors(h, labelColors);
            h.layer.setTabFills(icons, keepColor);
            h.layer.setTabKeepLineColors(keepColor);
            h.layer.setBadges(badges);
            h.layer.setBadgeTexts(badgeTexts);
            boolean dark = (h.act.getResources().getConfiguration().uiMode
                    & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                    == android.content.res.Configuration.UI_MODE_NIGHT_YES;
            h.layer.setAppearance(false, dark ? 2 : 1);
            applyGeometry(h);
        } catch (Throwable t) {
            Glass.warnOnce("unified-refresh-" + spec.pkg(),
                    spec.label() + ":取原生图标失败 " + t);
        }
    }

    /**
     * 低刷新四家推送：图标像素没变复用旧图对象，文字/角标/图标/
     * 文字色/深浅都没变就整次不推（旧路签名含新图身份、每帧新图
     * 永远判变，没变也 setTabs 重组，是四家拖不动的差别之一）；
     * 只有选中变时只同步选中格，不重推整条列表。
     */
    private static void pushLowRefresh(Holder h, String[] labels,
            Bitmap[] icons, int[] badges, String[] badgeTexts,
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
                || !java.util.Arrays.equals(labelColors, h.lastLabelColors)
                || darkValue != h.lastDark;
        boolean selectedChanged = selected != h.lastPushedSelected;
        h.lastIcons = icons;
        if (!dataChanged && !selectedChanged) {
            Glass.warnOnce("low-refresh-skip-" + spec.pkg(),
                    spec.label() + ":低刷新数据没变不推Dock"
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
        h.layer.setTabFills(icons, keepColor);
        h.layer.setTabKeepLineColors(keepColor);
        h.layer.setBadges(badges);
        h.layer.setBadgeTexts(badgeTexts);
        if (darkValue != h.lastDark) {
            h.layer.setAppearance(false, dark ? 2 : 1);
        }
        applyGeometry(h);
        h.lastLabels = labels.clone();
        h.lastBadges = badges.clone();
        h.lastBadgeTexts = badgeTexts.clone();
        h.lastLabelColors = labelColors == null ? null : labelColors.clone();
        h.lastDark = darkValue;
        h.lastPushedSelected = selected;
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
            if (lowRefresh(h)) noteOptimisticSelected(h, index);
            else h.selected = index;
        }
        // 低刷新四家 refreshFrames 内部改延后补刷一次，不逐帧推。
        refreshFrames(h, 36);
        if (spec != null) spec.onSelectedChanged(h.bar, h.decor, h.selected);
    }

    private static final class CellInfo {
        String label = "";
        Bitmap icon;
        int badge;
        String badgeText;
    }

    /**
     * 读一格：图标取格内最大的 ImageView 原图（没有就裁格子上半部），
     * 文字取格内最靠下的 TextView，角标取其余小 TextView 的数字/文字/红点。
     * 只在格子内部找，不出格子。
     */
    private static CellInfo readCell(View cell) {
        CellInfo info = new CellInfo();
        List<ImageView> images = new ArrayList<>();
        List<TextView> texts = new ArrayList<>();
        collect(cell, images, texts, 0);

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
                    if (info.icon != null) break;
                }
            }
        }
        if (info.icon == null) {
            info.icon = cropCellIcon(cell);
        }

        TextView labelView = null;
        for (TextView tv : texts) {
            if (tv.getVisibility() != View.VISIBLE) continue;
            CharSequence cs = tv.getText();
            if (cs == null || cs.length() == 0) continue;
            if (labelView == null || tv.getTop() >= labelView.getTop()) labelView = tv;
        }
        if (labelView != null) info.label = labelView.getText().toString();
        if (info.label.isEmpty() && cell.getContentDescription() != null) {
            info.label = cell.getContentDescription().toString();
        }

        for (TextView tv : texts) {
            if (tv == labelView || tv.getVisibility() != View.VISIBLE) continue;
            CharSequence cs = tv.getText();
            String text = cs == null ? "" : cs.toString().trim();
            if (text.isEmpty()) {
                // 没文字的小可见 TextView 当红点（原生角标点）。
                if (tv.getWidth() > 0 && tv.getWidth() <= 20 * d
                        && tv.getHeight() > 0 && tv.getHeight() <= 20 * d
                        && tv.getBackground() != null) {
                    info.badge = -1;
                }
                continue;
            }
            if (text.equals(info.label)) continue;
            Integer num = parseBadgeNumber(text);
            if (num != null) {
                info.badge = num;
            } else if (text.length() <= 4) {
                info.badge = -2;
                info.badgeText = text;
            }
        }
        return info;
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
                                List<TextView> texts, int depth) {
        if (v == null || depth > 4) return;
        if (v instanceof ImageView) images.add((ImageView) v);
        if (v instanceof TextView) texts.add((TextView) v);
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                collect(g.getChildAt(i), images, texts, depth + 1);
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
                h.layer.setGeometry(region, tabs, new Rect());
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
        if (h.paintFillColor != 0) canvas.drawColor(h.paintFillColor);
        paintHost(h.decor, h.layer == null ? null : h.layer.view(), h.shield, canvas);
    }


    /** 格子：底栏直接子格；TabLayout 类底栏只有一个内层容器时下钻一层（只在栏内，不扫页面）。 */
    private static List<View> cellsOf(ViewGroup bar) {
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
                Glass.log(spec.label() + ":统一Dock已挂上(验真通过 格子=" + h.cells.size()
                        + " 渲染器=" + h.layer.getClass().getSimpleName()
                        + ")，只留原生图标，藏原生栏");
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
