package com.hoverbar.app.apps.simu;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.Window;
import android.widget.TextView;

import com.hoverbar.app.DockPrefs;
import com.hoverbar.app.Glass;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * 丝目页面规则（2026-12-16 用户三条：我的页像视频区、系统导航栏
 * 底色没去除、卡片底进 Dock 后点不到；2026-12-17 用户：之前只是
 * 系统导航栏底色没去除，现在多了一大块底色，问是不是首页抬高
 * 的原因）。
 *
 * 是抬高的原因：上一版把 container 下边距从原生 55dp 抬到 Dock
 * 上方 4dp（距屏底约 76dp），内容底边是露出来了，但 container
 * 下方空出整整一条，透出 rootView/窗口底色，Dock 正后方就是
 * 一大块纯色带——比原来导航栏那一条大得多。
 *
 * 官方包 5.18.0 activity_main.xml 实证结构：rootView FrameLayout 里
 * container（match_parent、下边距 55dp）+ layoutTabs（55dp、底
 * mainTabBg #1f1f2f）。
 *
 * 改法与各家一致：内容铺到屏底、Dock 后面透真内容，可点性靠
 * 内边距补偿，不靠外边距让位。首页（2026-12-17 用户：首页
 * 那里还是需要抬高）是整屏卡片，卡片底必须固定停在 Dock
 * 上方 4dp：第一版用 container 下边距抬高、空带刷猜测的页面
 * 纯色，用户 03:46 反馈还是有底色——日志（0.2.33，03:46 上传）
 * 显示抬高/铺底两态来回翻、采样恒纯色。刷纯色永远对不准
 * 页面真实背景（渐变/照片），改抬高走页面根 paddingBottom：
 * container 下边距归零、页面根背景自然铺到 Dock 后，子内容
 * （卡片）被内边距顶到 Dock 上方，不再刷色。首页判据改选中
 * 格下标优先（首页=0），文字探针只兜底，防两态翻转。原生
 * 底栏底 mainTabBg #1f1f2f 在自家规则里显式摘，不只靠平台
 * stripGuard。
 * ① container 下边距归零，内容延伸到 Dock 后面，玻璃采样到
 *    真像素，不再有空带底色。
 * ② container 里的纵向滚动容器（列表/ScrollView）加
 *    paddingBottom = Dock 顶边距屏底 + 4dp 并放开 clipToPadding：
 *    滚动时条目照样从 Dock 后面过，滚到底最后一项停在 Dock
 *    上方 4dp。2026-12-18 0.2.40 日志实证：整链 bg 全无、
 *    decorBg=#ff100e1c，内边距带透明没人画页面底色，透出深色
 *    窗口底（我的页深色同色看不出，其余格全有底色）。所以 pad
 *    前先把宿主自己的页面背景（内层画底色的子 View 现有
 *    drawable 复制一份，不是猜色）同步到被 pad 的层，内边距
 *    带画页面色；取不到宿主背景宁可不 pad，内容真铺底。
 *    例外（2026-12-20 用户截图）：我的页深色与窗口底同色，
 *    不 pad 最后一行永远滑不到 Dock 上方，这一格强制 pad，
 *    reserve 按滚动容器窗底实测补齐导航条那截。
 * ③ 没有滚动容器的静态页：撤销页面根内边距补偿，内容真铺
 *    底（静态页 pad 页面根同样留透明带透窗口底）。
 * 首页只 pad 卡片子层，页面根/背景层不动铺满屏底；切格把
 * PADDED 原 padding 写回并注销守卫登记，防页面根复用串格。
 * ④ 系统导航栏透明兜底：导航栏色/分隔线透明、关对比度保护。
 *    原生底栏底那一条由 stripGuard 逐帧清（SimuSweep 已开）。
 *
 * container 认法不认 id：底栏的兄弟里整宽、够高的最大一块
 * （跳过自家玻璃层）。边距/内边距只在值不对时写，记账原值，
 * 宿主改写成新原值时采纳、不拿旧账顶回去，也不逐轮改布局。
 */
public final class SimuChrome {

    private SimuChrome() {}

    /** 已补偿内边距的 View → 原 paddingBottom px。 */
    private static final WeakHashMap<View, Integer> PADDED =
            new WeakHashMap<View, Integer>();
    /** 已补偿的 View → 上次实际补的 reserve px。reserve 会变
     *  （首页 container 拉满物理屏底后多补导航条那截），padOne
     *  靠它认出「当前值=原值+上次 reserve」，不误采纳成新原值
     *  逐轮叠加。 */
    private static final WeakHashMap<View, Integer> PADDED_RESERVE =
            new WeakHashMap<View, Integer>();
    /** 上次首页实际 reserve，变化才打诊断行。 */
    private static int lastHomeReserve = -1;
    /** 首页卡片层下边距记账：View → 原 bottomMargin。 */
    private static final WeakHashMap<View, Integer> CARD_MARGIN =
            new WeakHashMap<View, Integer>();
    private static final WeakHashMap<View, Integer> CARD_MARGIN_RESERVE =
            new WeakHashMap<View, Integer>();
    /** 首页底部按钮行 translationY 记账：View → 原 translationY。 */
    private static final WeakHashMap<View, Float> BTN_TY =
            new WeakHashMap<View, Float>();
    /** 已同步宿主背景的层 → 原背景（可为 null，containsKey 判登记）。 */
    private static final WeakHashMap<View, Drawable> BG_SYNCED =
            new WeakHashMap<View, Drawable>();
    /** 已改 clipToPadding 的层 → 原值，切格还原。 */
    private static final WeakHashMap<View, Boolean> CLIP_SAVED =
            new WeakHashMap<View, Boolean>();
    /** 已打过诊断行的 container → 上次边距 px，防日志刷屏。 */
    private static final WeakHashMap<View, Integer> LOGGED =
            new WeakHashMap<View, Integer>();
    /** 上次模式（1=首页抬高 0=铺底），模式变化才打诊断行。 */
    private static int lastMode = -1;
    /** 上次选中格，逐格打几何诊断（2026-12-17 用户：除我的外都有
     *  底色；日志 17:31 上传无丝目段，逐格几何下轮对证哪格短一截）。 */
    private static int lastSel = Integer.MIN_VALUE;
    /** 上次已应用补偿的选中格，逐格应用诊断（消息/动态对证）。 */
    private static int lastAppliedSel = Integer.MIN_VALUE;
    /** 首页 preDraw 守卫状态（2026-12-19 用户：首页抬高了但会跳一下。
     *  日志 05:05:26 reserve 分三段 68→244→312px、卡片底跟着跳：
     *  container 拉满前先按中间几何抬一帧、拉满后再抬。守卫在绘制前
     *  把最终几何一次应用完，未到位的那帧取消绘制，出现即在抬高位）。 */
    private static java.lang.ref.WeakReference<Activity> guardAct;
    private static java.lang.ref.WeakReference<ViewGroup> guardBar;
    private static View guardDecor;
    private static int guardLastSel = Integer.MIN_VALUE;
    private static boolean homeSettled;
    private static int guardCancels;
    private static boolean inPreDraw;
    /** 本轮 fillContainer 是否写了布局几何（边距/高度）：写了的那帧
     *  绘制用的还是旧布局，必须取消等下一帧，否则先画未抬高再跳。 */
    private static boolean geomChanged;
    private static java.lang.ref.WeakReference<View> homeCardRef;
    private static int homeCardWantMargin = Integer.MIN_VALUE;
    /** 首页卡片本轮状态：1=已按最终 reserve 抬好 2=搜索页等有意不抬 0=未到位。 */
    private static int homeCardState;
    /** 自家导航 inset 监听器（认身份，宿主顶掉就重装）。 */
    private static View.OnApplyWindowInsetsListener navInsetListener;

    public static void apply(Activity act, ViewGroup bar, int origBarH) {
        // 2026-12-17 12:47 日志（0.2.36）：内容链停在 2707、屏高 2772，
        // 底下 65px 导航条那截宿主一个像素都不画，透的是窗口底——
        // 上一版拿子树最大实色块去刷窗口色，用户报「把页面背景色改了」
        // 且底色仍在（刷的色和页面真背景对不上）。改走阿里云盘已验证
        // 的路：窗口链拉伸 + 导航 inset 归零，宿主自己的内容/背景铺到
        // 物理屏底，不再刷任何颜色（syncWindowBg 整段删除）。
        SimuWindowChain.apply(act, bar);
        if (act == null || bar == null) return;
        try {
            // SimuWindowChain 的拉伸只走底栏祖先（不含 rootView 本身，
            // 底栏父层就是 rootView 时一层都拉不到），inset 监听器只
            // 装一次、宿主之后 set 自己的就被顶掉——2026-12-17 用户
            // 0.2.37 反馈除我的外都有底色：浅色页内容链短一截，透出
            // 深色窗口底；我的页深色与窗口同色看不见。自家补两条：
            // 祖先链（含 rootView/content）拉满到父层底、inset 监听
            // 器逐轮认身份防顶掉。不刷任何颜色。
            stretchWindowChain(act, bar);
            ensureNavInsetZero(act);
        } catch (Throwable ignored) {
        }
        try {
            fillContainer(act, bar);
        } catch (Throwable ignored) {
        }
        try {
            ensurePreDrawGuard(act, bar);
        } catch (Throwable ignored) {
        }
        try {
            clearNavBar(act);
        } catch (Throwable ignored) {
        }
    }

    private static void fillContainer(Activity act, ViewGroup bar) {
        ViewParent p = bar.getParent();
        if (!(p instanceof ViewGroup)) return;
        ViewGroup parent = (ViewGroup) p;
        int rootW = parent.getWidth();
        int rootH = parent.getHeight();
        if (rootW <= 0 || rootH <= 0) return;
        View best = null;
        int bestArea = 0;
        for (int i = 0; i < parent.getChildCount(); i++) {
            View c = parent.getChildAt(i);
            if (c == null || c == bar) continue;
            if (c.getVisibility() != View.VISIBLE) continue;
            String cls = c.getClass().getName();
            if (cls.contains("IsoOverlay")) continue;
            if (!(c.getLayoutParams() instanceof ViewGroup.MarginLayoutParams)) continue;
            int w = c.getWidth();
            int h = c.getHeight();
            if (w < rootW * 0.9f || h < rootH * 0.5f) continue;
            int area = w * h;
            if (area > bestArea) {
                bestArea = area;
                best = c;
            }
        }
        if (best == null) return;
        float d = act.getResources().getDisplayMetrics().density;
        int reserve = (int) ((DockPrefs.BOTTOM_GAP_DP + DockPrefs.HEIGHT_DP + 4) * d);
        ViewGroup.MarginLayoutParams mlp =
                (ViewGroup.MarginLayoutParams) best.getLayoutParams();
        // 原生底栏底 mainTabBg #1f1f2f 显式摘：它正躺在 Dock
        // 正后方。走 SelfMask 登记（不是直接 setBackground(null)）：
        // 宿主重刷底色时逐帧守卫在绘制前再摘，漏不了一帧。
        // 日志（0.2.34，04:13）里整宽 View 1280x156 被反复摘，
        // 说明宿主确实在重刷这一层；底栏里整宽的薄子层一并登记。
        // 2026-12-17 11:58 日志：首页时底栏层没底色、切到选中格=2
        // 同秒整宽 View 1280x156 才被轮询摘——clearBackground 当下
        // 无底色不登记，宿主切 tab 后写上的底色逐帧守卫压不住，
        // 用户看到「没有底色、立马又出来」。改 guardBackground：
        // 底栏整棵子树（不看可见性/尺寸，当下 GONE 的层之后显示
        // 也带底色）全部预登记，宿主写回绘制前同帧摘掉。
        guardBarTree(bar);
        // 旧版刷过 rootView 纯色：还原，免得盖住页面真背景。
        if (parent.getBackground() instanceof ColorDrawable
                && solidBg(parent) == 0xFF100E1C) {
            parent.setBackground(null);
        }
        // ① 内容铺到屏底：下边距恒归零（原生 55dp / 上一版首页
        //    约 76dp 都在 Dock 后留空带透底色）。抬高全走内边距。
        // 守卫登记（第7项）：宿主切 tab 写回下边距在分发点改回，不等轮询。
        SimuLayoutGuard.ownBottomMargin(best, mlp.bottomMargin, 0);
        if (mlp.bottomMargin != 0) {
            int was = mlp.bottomMargin;
            mlp.bottomMargin = 0;
            best.setLayoutParams(mlp);
            geomChanged = true;
            Integer logged = LOGGED.get(best);
            if (logged == null || logged.intValue() != was) {
                LOGGED.put(best, was);
                Glass.log("Dock:丝目内容下边距 " + was
                        + "→0px（内容铺到 Dock 后，不留底色带）");
            }
        }
        // container 本身短一截（高度写死/被父层顶住）：拉满父层，
        // 页面背景才铺得到 Dock 后。只在确短时写，守卫防写回。
        if (best.getTop() + best.getHeight() < rootH - 2
                && mlp.height != ViewGroup.LayoutParams.MATCH_PARENT) {
            SimuLayoutGuard.ownHeight(best, mlp.height,
                    ViewGroup.LayoutParams.MATCH_PARENT);
            mlp.height = ViewGroup.LayoutParams.MATCH_PARENT;
            best.setLayoutParams(mlp);
            geomChanged = true;
            Glass.log("Dock:丝目container拉满 底="
                    + (best.getTop() + best.getHeight()) + "/" + rootH);
        }
        int sel = selectedTab(bar);
        if (sel != lastSel) {
            lastSel = sel;
            View pageRoot = best instanceof ViewGroup
                    ? largestVisibleChild((ViewGroup) best, rootW, rootH) : null;
            Glass.log("Dock:丝目逐格 选中格=" + sel
                    + " container底=" + (best.getTop() + best.getHeight())
                    + "/" + rootH
                    + " containerBg=" + bgDesc(best)
                    + " 页面根=" + (pageRoot == null ? "无"
                            : pageRoot.getClass().getSimpleName()
                                    + " 底=" + (pageRoot.getTop()
                                            + pageRoot.getHeight())
                                    + " bg=" + bgDesc(pageRoot))
                    + " rootBg=" + bgDesc(parent)
                    + " decorBg=" + decorBgDesc(act));
        }
        boolean home = sel >= 0 ? sel == 0 : isHomePage(best);
        if (home) {
            // 首页只抬卡片层：不再 pad 整个页面根（页面根 bg=无，
            // 内边距带透明透深色窗口底，2026-12-18 日志实证），
            // 只对卡片子 View 底部让位，背景层铺满屏底。搜索页
            // （顶部输入框）不抬高（2026-12-16 用户定）。
            View pageRoot = best instanceof ViewGroup
                    ? largestVisibleChild((ViewGroup) best, rootW, rootH) : null;
            View card = pageRoot instanceof ViewGroup && !hasSearchBox(pageRoot)
                    ? findCardLayer((ViewGroup) pageRoot, rootW, rootH) : null;
            Set<View> targets = new HashSet<View>();
            if (card != null) targets.add(card);
            restorePaddedExcept(targets);
            // 2026-12-19 用户：底色都没了但首页画面下沉。日志
            // （0.2.42，00:31 上传）首页 container 底先停
            // 2528/2707，切过其它格后 container 拉满物理屏底
            // 2772；reserve 按可见区底（2707）算，container
            // 伸进导航条那 65px 没算进去，卡片底停在 Dock
            // 上沿下方（截图量得卡片底约 2490、Dock 上沿
            // 2473，目标 2460）。只给首页补 container 超出
            // 可见区底的那截，其它四页 reserve/铺底口径不动，
            // 底色已除净的现状不碰。
            // 2026-12-19 用户：首页布局还是没有恢复原生。固定 reserve 公式
            // 在 container 拉伸时机不同时过抬/欠抬，且 pad 错层会压缩布局。
            // 改实测闭环：目标卡片底 = 可见区底 - reserve（Dock 上方 4dp），
            // 只补卡片层底超出目标的那截；已在目标上方不补、恢复原生 padding。
            // 卡片层不够高（不是整屏卡片层）不 pad，避免压缩内层布局。
            // reserve 一次到位：导航条那截按 decor 高-可见区底算（终值），
            // 不等 container 拉满才补——分段补就是跳一下的来源。need 闭环
            // 只在 container 已拉满时封顶，拉满前卡片底偏高、need 偏小，
            // 拿它封顶会先欠抬一帧再跳。
            int homeReserve = reserve + Math.max(
                    containerBelowVisible(act, best), navBelowVisible(act));
            boolean containerFull = best.getTop() + best.getHeight() >= rootH - 2;
            if (card != null && card.getHeight() >= rootH * 0.7f) {
                if (containerFull) {
                    android.graphics.Rect visible = new android.graphics.Rect();
                    act.getWindow().getDecorView().getWindowVisibleDisplayFrame(visible);
                    int visibleBottom = visible.bottom > 0 ? visible.bottom : rootH;
                    int need = windowBottom(card) - (visibleBottom - reserve);
                    // 已抬过的卡片 windowBottom 含自家边距，need 会随抬高变小；
                    // 只在 need 明显大于现 reserve 时才封顶防过抬，不回缩。
                    if (need > homeReserve) homeReserve = need;
                    else if (CARD_MARGIN_RESERVE.get(card) == null
                            && need >= 0 && need < homeReserve - reserve) {
                        homeReserve = Math.max(reserve, need);
                    }
                }
            } else if (card != null) {
                Glass.log("Dock:丝目首页卡片层不够高不抬高 "
                        + card.getClass().getSimpleName() + " " + card.getWidth()
                        + "x" + card.getHeight() + "/" + rootH);
                card = null;
                targets.clear();
                restorePaddedExcept(targets);
            }
            // 2026-12-19 截图：卡片底停 Dock 上方，但原生操作按钮
            // （白圆/紫圆）在 Dock 下方露头。根因：pad 卡片层只缩
            // 卡片视觉，锚底按钮子层不跟随 padding（且 clipToPadding
            // =false 放行画进内边距带），按钮仍贴容器底。改卡片层
            // 下边距抬高整层：卡片+锚底按钮一起上移恢复原生布局，
            // 背景层不动铺满屏底，Dock 后只透页面背景。
            boolean padded = card != null && homeReserve > 0
                    && marginOne(card, homeReserve);
            homeCardRef = card == null ? null
                    : new java.lang.ref.WeakReference<View>(card);
            homeCardWantMargin = card != null
                    && card.getLayoutParams() instanceof ViewGroup.MarginLayoutParams
                    ? ((ViewGroup.MarginLayoutParams) card.getLayoutParams()).bottomMargin
                    : Integer.MIN_VALUE;
            homeCardState = card != null
                    ? (containerFull ? 1 : 0)
                    : (pageRoot != null && hasSearchBox(pageRoot) ? 2 : 0);
            if (card != null && homeReserve == 0) {
                restorePaddedExcept(new HashSet<View>());
                restoreCardMarginExcept(null);
            }
            String btnDiag = liftBottomButtons(pageRoot, card, act, reserve, d);
            if (lastMode != 1 || sel != lastAppliedSel
                    || homeReserve != lastHomeReserve) {
                lastHomeReserve = homeReserve;
                lastMode = 1;
                Glass.log("Dock:丝目首页抬高 选中格=" + sel + " 页面根="
                        + (pageRoot == null ? "无"
                                : pageRoot.getClass().getSimpleName()
                                        + " bg=" + bgDesc(pageRoot))
                        + " 卡片层=" + (card == null ? "无"
                                : card.getClass().getSimpleName()
                                        + " 顶=" + card.getTop()
                                        + " 高=" + card.getHeight()
                                        + " 底=" + (card.getTop()
                                                + card.getHeight())
                                        + " padB=" + card.getPaddingBottom()
                                        + " bg=" + bgDesc(card))
                        + " containerBg=" + bgDesc(best)
                        + " rootBg=" + bgDesc(parent)
                        + " 补内边距=" + padded + " reserve=" + homeReserve + "px"
                        + " 卡片窗底=" + (card == null ? -1 : windowBottom(card))
                        + " container底=" + (best.getTop() + best.getHeight())
                        + "/" + rootH + " decorBg=" + decorBgDesc(act)
                        + " 按钮行=" + btnDiag);
                com.hoverbar.app.Evidence.ok("抬高", 0L, "hook:raise",
                        "丝目首页 选中格=" + sel
                                + " 卡片=" + (card == null ? "无"
                                        : card.getClass().getSimpleName())
                                + " 补内边距=" + padded
                                + " reserve=" + homeReserve
                                + " 按钮行=" + btnDiag);
            }
            lastAppliedSel = sel;
            return;
        }
        if (lastMode != 0) {
            lastMode = 0;
            Glass.log("Dock:丝目铺底 选中格=" + sel
                    + " containerBg=" + bgDesc(best)
                    + " rootBg=" + bgDesc(parent)
                    + " container底=" + (best.getTop() + best.getHeight())
                    + "/" + rootH + " decorBg=" + decorBgDesc(act));
        }
        // ② 滚动容器内边距补偿：先同步宿主自己的页面背景到被
        // pad 的层，内边距带才画页面色不透窗口底；取不到不 pad。
        // ③ 静态页不 pad 页面根，内容真铺底。切格先还原旧账。
        // 2026-12-20 用户截图：我的页最后一行「设置」被 Dock
        // 挡住、往上滑也滑不上来。日志 13:15:24 上传覆盖本次：
        // 选中格=4 页面根 ScrollView 1280x2772、滚动容器=1、
        // 背景同步=0、补内边距=0——整链无背景，旧口径取不到
        // 整页纯色就不 pad，最后一行永远停在 Dock 后面。我的
        // 页是深色页、窗口底同为深色 #ff100e1c，内边距带透明
        // 透的正是页面同色底，不多出底色带，这一格强制 pad；
        // 其它格维持取不到背景不 pad，防浅色页透深色窗口底
        // （0.2.40 实证）。reserve 口径一并修正：container 已
        // 拉满物理屏底 2772、可见区底 2707，旧 reserve=247px
        // 只够到 2525、仍在 Dock 上沿 2473 下方，pad 了最后
        // 一行也露不全。按滚动容器窗底实测 need = 窗底 -
        // (可见区底 - reserve)，我的页 = 2772-(2707-247)
        // =312px，滚到底最后一行底停 2460 = Dock 上沿上方
        // 4dp，与首页同口径；clipToPadding 已由 padOne 放开，
        // 滚动中内容照样从 Dock 后面过，不整体抬高页面。
        restoreCardMarginExcept(null);
        restoreBtnTyExcept(null);
        List<View> scrollables = best instanceof ViewGroup
                ? collectScrollables((ViewGroup) best, rootW, rootH)
                : new ArrayList<View>();
        android.graphics.Rect visibleFrame = new android.graphics.Rect();
        act.getWindow().getDecorView()
                .getWindowVisibleDisplayFrame(visibleFrame);
        int visibleBottom = visibleFrame.bottom > 0
                ? visibleFrame.bottom : rootH;
        Map<View, Integer> targets = new HashMap<View, Integer>();
        int bgSynced = 0;
        int maxNeed = 0;
        for (View v : scrollables) {
            boolean synced = syncHostBackground(v);
            if (synced) bgSynced++;
            if (!synced && sel != 4) continue;
            int need = windowBottom(v) - (visibleBottom - reserve);
            if (need <= 0) continue;
            targets.put(v, need);
            if (need > maxNeed) maxNeed = need;
        }
        restorePaddedExcept(targets.keySet());
        int padded = 0;
        for (Map.Entry<View, Integer> e : targets.entrySet()) {
            padOne(e.getKey(), e.getValue().intValue());
            padded++;
        }
        if (sel != lastAppliedSel || padded > 0) {
            View pageRoot = best instanceof ViewGroup
                    ? largestVisibleChild((ViewGroup) best, rootW, rootH) : null;
            Glass.log("Dock:丝目逐格应用 选中格=" + sel
                    + " 页面根=" + (pageRoot == null ? "无"
                            : pageRoot.getClass().getSimpleName()
                                    + " 底=" + (pageRoot.getTop()
                                            + pageRoot.getHeight())
                                    + " bg=" + bgDesc(pageRoot))
                    + " 滚动容器=" + scrollables.size()
                    + " 背景同步=" + bgSynced
                    + " 补内边距=" + padded + " reserve="
                    + (maxNeed > 0 ? maxNeed : reserve) + "px"
                    + " container底=" + (best.getTop() + best.getHeight())
                    + "/" + rootH + " decorBg=" + decorBgDesc(act));
        }
        lastAppliedSel = sel;
    }

    /** 首页判据：顶部 匹配/附近/新人 三段文字凑齐两段（整屏卡片页独有）。 */
    private static boolean isHomePage(View root) {
        int hits = 0;
        int budget = 3000;
        ArrayDeque<View> queue = new ArrayDeque<View>();
        queue.add(root);
        while (!queue.isEmpty() && budget-- > 0) {
            View v = queue.poll();
            if (v == null || v.getVisibility() != View.VISIBLE) continue;
            if (v instanceof TextView) {
                CharSequence t = ((TextView) v).getText();
                if (t != null) {
                    String text = t.toString().trim();
                    if (text.equals("匹配") || text.equals("附近")
                            || text.equals("新人")) {
                        if (++hits >= 2) return true;
                    }
                }
            }
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) {
                    queue.add(g.getChildAt(i));
                }
            }
        }
        return false;
    }

    /** 选中格下标（底栏子格 isSelected，含一层子 View）；读不到 -1。 */
    private static int selectedTab(ViewGroup bar) {
        for (int i = 0; i < bar.getChildCount(); i++) {
            View c = bar.getChildAt(i);
            if (c == null) continue;
            if (c.isSelected()) return i;
            if (c instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) c;
                for (int j = 0; j < g.getChildCount(); j++) {
                    View s = g.getChildAt(j);
                    if (s != null && s.isSelected()) return i;
                }
            }
        }
        return -1;
    }

    private static String decorBgDesc(Activity act) {
        try {
            Drawable bg = act.getWindow().getDecorView().getBackground();
            if (bg instanceof ColorDrawable) {
                return "#" + Integer.toHexString(((ColorDrawable) bg).getColor());
            }
            return bg == null ? "无" : bg.getClass().getSimpleName();
        } catch (Throwable t) {
            return "?";
        }
    }

    private static String bgDesc(View v) {
        Drawable bg = v.getBackground();
        if (bg == null) return "无";
        if (bg instanceof ColorDrawable) {
            return "#" + Integer.toHexString(((ColorDrawable) bg).getColor());
        }
        return bg.getClass().getSimpleName();
    }

    private static int solidBg(View v) {
        Drawable bg = v.getBackground();
        if (bg instanceof ColorDrawable) {
            int c = ((ColorDrawable) bg).getColor();
            if (Color.alpha(c) > 200) return c;
        }
        return 0;
    }

    /**
     * BFS 找纵向滚动容器并补偿。找到一层不再往里找（防嵌套重复
     * 补偿）；横向 pager 不是纵向滚动容器，继续往里找各页列表。
     * 只认整宽、够高的（页面级列表），小嵌套列表不碰。
     */
    private static List<View> collectScrollables(ViewGroup root, int rootW, int rootH) {
        List<View> found = new ArrayList<View>();
        int budget = 4000;
        ArrayDeque<View> queue = new ArrayDeque<View>();
        queue.add(root);
        while (!queue.isEmpty() && budget-- > 0) {
            View v = queue.poll();
            if (v == null || v.getVisibility() != View.VISIBLE) continue;
            if (v != root && isVerticalScrollable(v)
                    && v.getWidth() >= rootW * 0.8f
                    && v.getHeight() >= rootH * 0.4f) {
                found.add(v);
                continue; // 不再往这一层里面找
            }
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) {
                    queue.add(g.getChildAt(i));
                }
            }
        }
        return found;
    }

    /**
     * 把宿主自己的页面背景同步到被 pad 的层：层本身有背景直接
     * 用；没有就找内层画底色的子 View 现有 drawable 复制一份
     * （constantState 新实例，不抢宿主那份的 bounds）。取不到
     * 返回 false，调用方宁可不 pad，不刷猜测颜色。
     */
    private static boolean syncHostBackground(View v) {
        if (BG_SYNCED.containsKey(v)) return true;
        if (v.getBackground() != null) return true;
        Drawable src = null;
        int bestArea = 0;
        int budget = 2000;
        ArrayDeque<View> queue = new ArrayDeque<View>();
        if (v instanceof ViewGroup) queue.add(v);
        while (!queue.isEmpty() && budget-- > 0) {
            View c = queue.poll();
            if (c == null || c.getVisibility() != View.VISIBLE) continue;
            // 2026-12-19 用户：动态界面背景色被影响。旧口径拿内层最大
            // 子 View 的背景复制到滚动容器整层，卡片/渐变 drawable 被拉满
            // 整页就是改页面背景色。只同步整页级纯色背景（覆盖>=90%宽、
            // >=85%高且 ColorDrawable），取不到宁可不 pad、内容真铺底。
            if (c != v && c.getBackground() instanceof ColorDrawable
                    && c.getWidth() >= v.getWidth() * 0.9f
                    && c.getHeight() >= v.getHeight() * 0.85f) {
                int area = c.getWidth() * c.getHeight();
                if (area > bestArea) {
                    bestArea = area;
                    src = c.getBackground();
                }
            }
            if (c instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) c;
                for (int i = 0; i < g.getChildCount(); i++) {
                    queue.add(g.getChildAt(i));
                }
            }
        }
        if (src == null) {
            Glass.log("Dock:丝目背景同步跳过（无整页纯色背景，不改页面色）"
                    + v.getClass().getSimpleName() + " " + v.getWidth() + "x" + v.getHeight());
            return false;
        }
        try {
            Drawable copy = src.getConstantState() != null
                    ? src.getConstantState().newDrawable() : src;
            BG_SYNCED.put(v, v.getBackground());
            v.setBackground(copy);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    /** 切格还原：不在本轮目标里的 PADDED 写回原 padding、注销
     *  守卫登记、还原同步背景与 clipToPadding，防页面根复用串格。 */
    private static void restorePaddedExcept(Set<View> targets) {
        List<View> stale = new ArrayList<View>();
        for (View v : PADDED.keySet()) {
            if (!targets.contains(v)) stale.add(v);
        }
        for (View v : stale) {
            Integer orig = PADDED.remove(v);
            PADDED_RESERVE.remove(v);
            SimuLayoutGuard.release(v, SimuLayoutGuard.PADDING_BOTTOM);
            if (orig != null && v.getPaddingBottom() != orig.intValue()) {
                v.setPadding(v.getPaddingLeft(), v.getPaddingTop(),
                        v.getPaddingRight(), orig.intValue());
                geomChanged = true;
            }
            if (BG_SYNCED.containsKey(v)) {
                v.setBackground(BG_SYNCED.remove(v));
            }
            Boolean clip = CLIP_SAVED.remove(v);
            if (clip != null && v instanceof ViewGroup) {
                ((ViewGroup) v).setClipToPadding(clip.booleanValue());
            }
        }
    }

    /** 首页卡片层：页面根里整宽、够高、底边贴页面根底的子层；
     *  背景层通常铺满整页，卡片层是其中底边贴底的最小一层。
     *  直接子层找不到就往最大子层里再找一层。 */
    private static View findCardLayer(ViewGroup pageRoot, int rootW, int rootH) {
        ViewGroup level = pageRoot;
        for (int depth = 0; depth < 3 && level != null; depth++) {
            View best = null;
            int bestArea = Integer.MAX_VALUE;
            View largest = null;
            int largestArea = 0;
            for (int i = 0; i < level.getChildCount(); i++) {
                View c = level.getChildAt(i);
                if (c == null || c.getVisibility() != View.VISIBLE) continue;
                String cls = c.getClass().getName();
                if (cls.contains("IsoOverlay")) continue;
                int w = c.getWidth();
                int h = c.getHeight();
                if (w < rootW * 0.8f || h < rootH * 0.4f) continue;
                int area = w * h;
                if (area > largestArea) {
                    largestArea = area;
                    largest = c;
                }
                int bottomGap = (level.getTop() + level.getHeight())
                        - (c.getTop() + h);
                if (bottomGap <= rootH * 0.05f && area < bestArea) {
                    bestArea = area;
                    best = c;
                }
            }
            if (best != null && best != largest) return best;
            if (best != null && depth == 2) return best;
            level = largest instanceof ViewGroup ? (ViewGroup) largest : null;
            if (best != null && level == null) return best;
        }
        return null;
    }

    /** 顶部可见输入框 = 搜索页，不抬高。 */
    private static boolean hasSearchBox(View root) {
        int budget = 1500;
        ArrayDeque<View> queue = new ArrayDeque<View>();
        queue.add(root);
        while (!queue.isEmpty() && budget-- > 0) {
            View v = queue.poll();
            if (v == null || v.getVisibility() != View.VISIBLE) continue;
            if (v instanceof android.widget.EditText
                    && v.getTop() < root.getHeight() * 0.25f) return true;
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) {
                    queue.add(g.getChildAt(i));
                }
            }
        }
        return false;
    }

    private static boolean isVerticalScrollable(View v) {
        String cls = v.getClass().getName();
        if (cls.contains("RecyclerView") || cls.contains("ListView")
                || cls.contains("ScrollView")) {
            return true;
        }
        try {
            return v.canScrollVertically(1) || v.canScrollVertically(-1);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static View largestVisibleChild(ViewGroup parent, int rootW, int rootH) {
        View best = null;
        int bestArea = 0;
        for (int i = 0; i < parent.getChildCount(); i++) {
            View c = parent.getChildAt(i);
            if (c == null || c.getVisibility() != View.VISIBLE) continue;
            String cls = c.getClass().getName();
            if (cls.contains("IsoOverlay")) continue;
            int w = c.getWidth();
            int h = c.getHeight();
            if (w < rootW * 0.8f || h < rootH * 0.5f) continue;
            int area = w * h;
            if (area > bestArea) {
                bestArea = area;
                best = c;
            }
        }
        return best;
    }

    /** View 底边在窗口坐标的 y（getTop 只是相对父层，不能跨层比）。 */
    private static int windowBottom(View v) {
        int[] loc = new int[2];
        v.getLocationInWindow(loc);
        return loc[1] + v.getHeight();
    }

    /** container 底超出可见区底的 px（伸进导航条那截）；没超 0。
     *  首页抬高 reserve 按可见区底算，container 拉满物理屏底后
     *  要把这截补上，卡片底才停 Dock 上方 4dp。 */
    /** 导航条那截终值：decor 高 - 可见区底（container 拉满后伸进去的量）。 */
    private static int navBelowVisible(Activity act) {
        try {
            View decor = act.getWindow().getDecorView();
            android.graphics.Rect visible = new android.graphics.Rect();
            decor.getWindowVisibleDisplayFrame(visible);
            if (visible.bottom <= 0 || decor.getHeight() <= 0) return 0;
            return Math.max(0, decor.getHeight() - visible.bottom);
        } catch (Throwable ignored) {
            return 0;
        }
    }

    /** 首页绘制前守卫：切回首页/冷启动时，中间几何帧不画出来。 */
    private static void ensurePreDrawGuard(Activity act, ViewGroup bar) {
        if (act == null || bar == null) return;
        guardAct = new java.lang.ref.WeakReference<Activity>(act);
        guardBar = new java.lang.ref.WeakReference<ViewGroup>(bar);
        View decor = act.getWindow().getDecorView();
        if (decor == guardDecor
                && decor.getViewTreeObserver().isAlive()) return;
        guardDecor = decor;
        decor.getViewTreeObserver().addOnPreDrawListener(
                new android.view.ViewTreeObserver.OnPreDrawListener() {
                    @Override public boolean onPreDraw() {
                        if (inPreDraw) return true;
                        Activity a = guardAct == null ? null : guardAct.get();
                        ViewGroup b = guardBar == null ? null : guardBar.get();
                        if (a == null || b == null) return true;
                        int sel;
                        try {
                            sel = selectedTab(b);
                        } catch (Throwable t) {
                            return true;
                        }
                        if (sel != guardLastSel) {
                            guardLastSel = sel;
                            homeSettled = false;
                            guardCancels = 0;
                        }
                        if (sel != 0) return true;
                        if (homeSettled) {
                            // 卡片层异步换掉/边距被宿主写回时重新守一轮，
                            // 不等轮询在已画出的未抬高帧上改几何跳一下。
                            View hc = homeCardRef == null ? null : homeCardRef.get();
                            if (homeCardState == 2 || hc == null) return true;
                            if (hc.isAttachedToWindow()
                                    && hc.getLayoutParams() instanceof ViewGroup.MarginLayoutParams
                                    && ((ViewGroup.MarginLayoutParams) hc.getLayoutParams()).bottomMargin
                                            == homeCardWantMargin) return true;
                            homeSettled = false;
                            guardCancels = 0;
                        }
                        geomChanged = false;
                        inPreDraw = true;
                        try {
                            fillContainer(a, b);
                        } catch (Throwable ignored) {
                        } finally {
                            inPreDraw = false;
                        }
                        if (homeCardState != 0 && !geomChanged) {
                            homeSettled = true;
                            return true;
                        }
                        // 几何刚写（边距/高度）还没布局：这一帧画的是旧
                        // 位置，取消等下一帧一次画对（跳一下的根源）。
                        // 未到位：取消这一帧，等布局拉满后下一帧一次画对；
                        // 最多取消 6 帧防卡死，超限放行（宁可跳不冻结）。
                        if (guardCancels < 6) {
                            guardCancels++;
                            if (guardDecor != null) guardDecor.invalidate();
                            return false;
                        }
                        homeSettled = true;
                        return true;
                    }
                });
    }

    private static int containerBelowVisible(Activity act, View container) {
        try {
            android.graphics.Rect visible = new android.graphics.Rect();
            act.getWindow().getDecorView()
                    .getWindowVisibleDisplayFrame(visible);
            if (visible.bottom <= 0) return 0;
            return Math.max(0, windowBottom(container) - visible.bottom);
        } catch (Throwable ignored) {
            return 0;
        }
    }


    /** 卡片层下边距 = 原值 + reserve，整层（含锚底按钮）上移。 */
    private static boolean marginOne(View v, int reserve) {
        if (!(v.getLayoutParams() instanceof ViewGroup.MarginLayoutParams)) {
            return padOne(v, reserve);
        }
        ViewGroup.MarginLayoutParams mlp =
                (ViewGroup.MarginLayoutParams) v.getLayoutParams();
        Integer orig = CARD_MARGIN.get(v);
        Integer prev = CARD_MARGIN_RESERVE.get(v);
        int cur = mlp.bottomMargin;
        if (orig == null) { orig = cur; CARD_MARGIN.put(v, orig); }
        else if (cur != orig.intValue() + reserve && cur != orig.intValue()
                && (prev == null || cur != orig.intValue() + prev.intValue())) {
            orig = cur; CARD_MARGIN.put(v, orig);
        }
        CARD_MARGIN_RESERVE.put(v, reserve);
        int want = orig.intValue() + reserve;
        SimuLayoutGuard.ownBottomMargin(v, orig.intValue(), want);
        restoreCardMarginExcept(v);
        if (cur != want) {
            mlp.bottomMargin = want;
            v.setLayoutParams(mlp);
            geomChanged = true;
            return true;
        }
        return false;
    }

    private static void restoreCardMarginExcept(View keep) {
        List<View> stale = new ArrayList<View>();
        for (View v : CARD_MARGIN.keySet()) if (v != keep) stale.add(v);
        for (View v : stale) {
            Integer orig = CARD_MARGIN.remove(v);
            CARD_MARGIN_RESERVE.remove(v);
            SimuLayoutGuard.release(v, SimuLayoutGuard.BOTTOM_MARGIN);
            if (orig != null && v.getLayoutParams()
                    instanceof ViewGroup.MarginLayoutParams) {
                ViewGroup.MarginLayoutParams mlp =
                        (ViewGroup.MarginLayoutParams) v.getLayoutParams();
                if (mlp.bottomMargin != orig.intValue()) {
                    mlp.bottomMargin = orig.intValue();
                    v.setLayoutParams(mlp);
                    geomChanged = true;
                }
            }
        }
    }

    private static void restoreBtnTyExcept(Set<View> keep) {
        List<View> stale = new ArrayList<View>();
        for (View v : BTN_TY.keySet()) {
            if (keep == null || !keep.contains(v)) stale.add(v);
        }
        for (View v : stale) {
            Float orig = BTN_TY.remove(v);
            if (orig != null) v.setTranslationY(orig.floatValue());
        }
    }

    /** 卡片外底部按钮行：窗底压进 Dock 带的小高可点层，整行上移
     *  到 Dock 上方 4dp。卡片内按钮靠卡片下边距整层抬，不重复动。 */
    private static String liftBottomButtons(View pageRoot, View card,
            Activity act, int reserve, float d) {
        if (pageRoot == null) { restoreBtnTyExcept(null); return "无页面根"; }
        android.graphics.Rect visible = new android.graphics.Rect();
        act.getWindow().getDecorView().getWindowVisibleDisplayFrame(visible);
        int targetBottom = (visible.bottom > 0 ? visible.bottom
                : pageRoot.getHeight()) - reserve;
        Set<View> rows = new HashSet<View>();
        StringBuilder diag = new StringBuilder();
        ArrayDeque<View> queue = new ArrayDeque<View>();
        queue.add(pageRoot);
        int budget = 2500;
        while (!queue.isEmpty() && budget-- > 0) {
            View v = queue.poll();
            if (v == null || v.getVisibility() != View.VISIBLE) continue;
            if (v == card) continue;
            int h = v.getHeight();
            if (v != pageRoot && h > 0 && h <= 96 * d
                    && v.getWidth() > 0 && v.getWidth() <= pageRoot.getWidth()
                    && (v.isClickable() || v instanceof android.widget.ImageView)
                    && windowBottom(v) > targetBottom + 4 * d
                    && windowBottom(v) - h > targetBottom - 160 * d) {
                View row = v;
                ViewParent par = v.getParent();
                while (par instanceof View && par != pageRoot && par != card
                        && ((View) par).getHeight() <= 120 * d
                        && ((View) par).getHeight() > 0) {
                    row = (View) par;
                    par = par.getParent();
                }
                if (rows.add(row) && diag.length() < 220) {
                    diag.append(row.getClass().getSimpleName())
                            .append(" 窗底=").append(windowBottom(row))
                            .append(" 高=").append(row.getHeight())
                            .append(" 目标底=").append(targetBottom).append("; ");
                }
                continue;
            }
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) queue.add(g.getChildAt(i));
            }
        }
        restoreBtnTyExcept(rows);
        for (View row : rows) {
            Float orig = BTN_TY.get(row);
            float cur = row.getTranslationY();
            if (orig == null) { orig = cur; BTN_TY.put(row, orig); }
            int over = windowBottom(row) - targetBottom;
            // windowBottom 含当前 translationY，over 即还需上移量
            if (over > 0) row.setTranslationY(cur - over);
        }
        return rows.isEmpty() ? "无卡片外按钮行" : diag.toString();
    }

    /** paddingBottom = 原值 + reserve，记账原值；已是目标值不写。 */
    private static boolean padOne(View v, int reserve) {
        Integer orig = PADDED.get(v);
        Integer prevReserve = PADDED_RESERVE.get(v);
        int cur = v.getPaddingBottom();
        if (orig == null) {
            orig = cur;
            PADDED.put(v, orig);
        } else if (cur != orig.intValue() + reserve
                && cur != orig.intValue()
                && (prevReserve == null
                        || cur != orig.intValue() + prevReserve.intValue())) {
            // 宿主改写了原值（换内容/规格）：采纳新原值，不顶旧账。
            // cur=原值+上次 reserve 是自家旧账（reserve 变了），不采纳。
            orig = cur;
            PADDED.put(v, orig);
        }
        PADDED_RESERVE.put(v, reserve);
        boolean changed = false;
        int want = orig.intValue() + reserve;
        // 守卫登记（第7项）：目标=原值+reserve；宿主写回原值在分发点改回。
        // 代价：宿主换内容改原值的「采纳」分支在守卫下走不到（值恒为目标），
        // 与平台 padSaved 同口径，页面复用换规格时靠切页还原/重认。
        SimuLayoutGuard.ownPaddingBottom(v, orig.intValue(), want);
        if (cur != want) {
            v.setPadding(v.getPaddingLeft(), v.getPaddingTop(),
                    v.getPaddingRight(), want);
            changed = true;
        }
        if (v instanceof ViewGroup && ((ViewGroup) v).getClipToPadding()) {
            if (!CLIP_SAVED.containsKey(v)) CLIP_SAVED.put(v, Boolean.TRUE);
            ((ViewGroup) v).setClipToPadding(false);
            changed = true;
        }
        if (changed) geomChanged = true;
        return changed;
    }

    /** 底栏整棵子树预登记逐帧守卫（见 fillContainer 处注释）。 */
    private static void guardBarTree(View root) {
        ArrayDeque<View> queue = new ArrayDeque<View>();
        queue.add(root);
        int budget = 300;
        while (!queue.isEmpty() && budget-- > 0) {
            View v = queue.poll();
            if (v == null) continue;
            com.hoverbar.app.apps.simu.SimuSelfMask.guardBackground(v);
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) {
                    queue.add(g.getChildAt(i));
                }
            }
        }
    }

    /**
     * 底栏祖先链拉满：rootView/content 等高过父层大半、底边却短
     * 一截的层，paddingBottom/下边距归零、高度 MATCH_PARENT，
     * 宿主自己的内容/背景铺到物理屏底。守卫登记防宿主写回。
     * 只动几何不刷色；已拉满的层零写入，不逐轮改布局。
     */
    private static void stretchWindowChain(Activity act, ViewGroup bar) {
        View decor = act.getWindow() == null ? null
                : act.getWindow().getDecorView();
        ViewParent p = bar.getParent();
        int hops = 0;
        while (p instanceof ViewGroup && p != decor && hops++ < 8) {
            ViewGroup a = (ViewGroup) p;
            ViewParent pp = a.getParent();
            if (pp instanceof View) {
                int parentH = ((View) pp).getHeight();
                int bottom = a.getTop() + a.getHeight();
                if (parentH > 0 && a.getHeight() > parentH * 0.5f
                        && bottom < parentH - 2) {
                    if (a.getPaddingBottom() > 0) {
                        SimuLayoutGuard.ownPaddingBottom(a, a.getPaddingBottom(), 0);
                        a.setPadding(a.getPaddingLeft(), a.getPaddingTop(),
                                a.getPaddingRight(), 0);
                    }
                    ViewGroup.LayoutParams lp = a.getLayoutParams();
                    if (lp != null) {
                        boolean change = false;
                        if (lp instanceof ViewGroup.MarginLayoutParams) {
                            ViewGroup.MarginLayoutParams mlp =
                                    (ViewGroup.MarginLayoutParams) lp;
                            SimuLayoutGuard.ownBottomMargin(a, mlp.bottomMargin, 0);
                            if (mlp.bottomMargin != 0) {
                                mlp.bottomMargin = 0;
                                change = true;
                            }
                        }
                        SimuLayoutGuard.ownHeight(a, lp.height,
                                ViewGroup.LayoutParams.MATCH_PARENT);
                        if (lp.height != ViewGroup.LayoutParams.MATCH_PARENT) {
                            lp.height = ViewGroup.LayoutParams.MATCH_PARENT;
                            change = true;
                        }
                        if (change) {
                            a.setLayoutParams(lp);
                            Glass.log("Dock:丝目窗口链拉满 "
                                    + a.getClass().getSimpleName()
                                    + " 底=" + bottom + "/" + parentH);
                        }
                    }
                }
            }
            p = pp;
        }
    }

    /**
     * 导航 inset 归零防顶掉：SimuWindowChain 只装一次，宿主之后给
     * content set 自己的监听器就失效、内容又短一截。逐轮反射认
     * 身份（mListenerInfo.mOnApplyWindowInsetsListener），不是
     * 自家的就重装并 requestApplyInsets。只归零 navigationBars
     * 底，状态栏/刘海/输入法不动。
     */
    private static void ensureNavInsetZero(Activity act) {
        View content = act.findViewById(android.R.id.content);
        if (content == null) return;
        if (navInsetListener == null) {
            navInsetListener = new View.OnApplyWindowInsetsListener() {
                @Override
                public android.view.WindowInsets onApplyWindowInsets(
                        View v, android.view.WindowInsets insets) {
                    try {
                        if (Build.VERSION.SDK_INT >= 30) {
                            int nav = android.view.WindowInsets.Type
                                    .navigationBars();
                            android.graphics.Insets in = insets.getInsets(nav);
                            android.graphics.Insets zero =
                                    android.graphics.Insets.of(
                                            in.left, in.top, in.right, 0);
                            return new android.view.WindowInsets.Builder(insets)
                                    .setInsets(nav, zero)
                                    .setInsetsIgnoringVisibility(nav, zero)
                                    .build();
                        }
                    } catch (Throwable ignored) {
                    }
                    return insets;
                }
            };
        }
        Object current = null;
        try {
            java.lang.reflect.Field li = View.class
                    .getDeclaredField("mListenerInfo");
            li.setAccessible(true);
            Object info = li.get(content);
            if (info != null) {
                java.lang.reflect.Field f = info.getClass()
                        .getDeclaredField("mOnApplyWindowInsetsListener");
                f.setAccessible(true);
                current = f.get(info);
            }
        } catch (Throwable ignored) {
            return; // 反射读不到就不盲装，SimuWindowChain 那份还在
        }
        if (current != navInsetListener) {
            content.setOnApplyWindowInsetsListener(navInsetListener);
            content.requestApplyInsets();
            Glass.log("Dock:丝目导航inset归零重装（原监听器="
                    + (current == null ? "无"
                            : current.getClass().getSimpleName()) + "）");
        }
    }

    private static void clearNavBar(Activity act) {
        Window w = act.getWindow();
        if (w == null) return;
        if (w.getNavigationBarColor() != Color.TRANSPARENT) {
            w.setNavigationBarColor(Color.TRANSPARENT);
        }
        if (Build.VERSION.SDK_INT >= 28
                && w.getNavigationBarDividerColor() != Color.TRANSPARENT) {
            w.setNavigationBarDividerColor(Color.TRANSPARENT);
        }
        if (Build.VERSION.SDK_INT >= 29 && w.isNavigationBarContrastEnforced()) {
            w.setNavigationBarContrastEnforced(false);
        }
    }
}
