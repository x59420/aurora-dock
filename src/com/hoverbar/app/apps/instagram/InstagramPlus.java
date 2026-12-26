package com.hoverbar.app.apps.instagram;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import com.hoverbar.app.Glass;
import com.hoverbar.app.Hooks;

import java.lang.reflect.Method;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Instagram 首页/我的左上角 + 创建菜单：点 + 当刻 Dock 全藏，
 * 菜单关掉恢复打开前状态（走正常显隐：首页回 Dock、Reels 回圆）。
 *
 * <p>官方包 460.0.0.45.74 已核实：创建菜单本体是
 * UniversalCreationMenuFragment，普通 Fragment，被装进
 * com.instagram.igds.components.bottomsheet.BottomSheetFragment 里
 * 呈现，根层 TouchInterceptorFrameLayout，菜单根层没有专属 id，
 * 里面按通用 id recycler_view 找列表。
 * universal_creation_menu_instants / _story_highlight 只是菜单里
 * 的可选行 id，账号菜单没有这两行时永远不出现，以前认它们必然
 * 失败，已删。action_sheet_container 是另一套分享/更多 action
 * sheet，和加号菜单无关，只保留给评论/分享/更多弹层。
 * creation_entrypoint 不是首页加号，它是 QuickSnap 预览页入口，
 * 靠它认加号点击不可靠，已删这条判据。
 *
 * <p>钩子为主、点击同帧预藏为辅：优先钩 BottomSheetFragment
 * 生命周期，命中后核对子 Fragment 原始名/子树 recycler_view/
 * 创建行，强证据成立才认定加号菜单开着，评论/分享/更多同类
 * bottom sheet 不误认；钩子销毁进交接宽限再恢复。钩子没挂上、
 * 类找不到、身份核对失败记警告并退回点击加证据复查兜底。
 * 点击预藏靠加号按钮本身：顶栏位置（祖先 id 以 action_bar 开头，
 * 或落在顶栏区 y&lt;110dp 旧口径）加描述含 create/创建/新建，
 * 底部中间创建格不在顶栏不误认。performClick 旁观是主路；
 * Litho/Compose 点击若不走 performClick，触摸兜底认 attach 时
 * 登记的顶栏加号按钮本身，dispatchTouchEvent 只看不拦，落点
 * 命中已登记按钮实测 bounds 才触发，不吞点击、不几何猜菜单。
 * 日志标明触发靠 performClick 还是触摸兜底。时序是硬约束：
 * performClick before 命中顶栏加号时先全藏 Dock、再放行
 * Instagram 自己的点击打开菜单，隐藏在点击成立那一刻同帧
 * 发生；触摸兜底手指落下命中就提前全藏，手指滑开/外抬起/
 * 取消时恢复避免误藏。菜单证据复查只决定维持隐藏和恢复时机，
 * 不决定第一次隐藏时机，不用延迟定时器做第一次隐藏；日志记
 * 隐藏时机=同帧触发，复查才藏记警告（那就是慢一拍）。
 *
 * <p>菜单维持证据按官方包事实收窄：BottomSheetFragment 根层或
 * 其候选层新出现/新显示，子树里出现 recycler_view 且行描述是
 * 帖子/Reels/快拍等创建选项，是强证据；bottom_sheet_container /
 * _container_view / _content_container 及 prism 变体
 * bottom_sheet_content_view / bottom_sheet_contents /
 * bottom_sheet_compose_view / bottom_sheet 作候选。sheet chrome
 * 可能预先常驻挂好、打开时只是填内容，所以点击当刻记基线，
 * 复查常驻容器内容从空变有、从隐藏变显示，不能只等新 attach。
 * 新鲜候选不要求子 View 数大于 0：Litho/Compose 叶子层子 View
 * 常为 0，只要求点击后新挂上或新显示、显示中且宽高大于 0，
 * 位置尺寸只记日志不拿几何当闸；常驻空容器靠点击前基线区分。
 * 混淆类 LX/0VT1 是 UniversalCreationMenuFragment，类名随版本
 * 变，这里不钩它当判据。
 *
 * <p>点菜单选项进入创建页有交接：菜单证据消失先留 1500ms 交接
 * 宽限，宽限内相机容器有内容、原生栏被宿主藏掉、新 Activity、
 * 已认 sheet 或创建行证据任一出现，就换成创建页证据继续全藏，
 * 不先恢复再藏闪一下；退出创建页以原生栏恢复显示且相机容器
 * 清空等实测信号恢复。强证据不设固定上限打断长创作，弱候选
 * 证据上限 30 秒并记警告。点 + 后 3 秒一个证据都没实测到记
 * 警告并恢复避免误藏。全藏记账按来源分开（InstagramHidden），
 * 加号恢复不会误放 Reels 文案全藏，反之亦然。日志只报实测：
 * 点击行记按钮 id/描述/顶栏祖先/选中格/触发来源，证据行记
 * 候选 id/类名/父链/子 View 数/宽高/recycler_view/创建行描述，
 * 恢复行记证据消失原因，认不到记警告，不假装已隐藏。
 */
final class InstagramPlus {

    private InstagramPlus() {}

    private static final int PHASE_MENU = 0;
    private static final int PHASE_HANDOFF = 1;
    private static final int PHASE_CREATION = 2;
    private static final long HANDOFF_MS = 1500L;
    private static final long WEAK_CAP_MS = 30000L;
    private static final int CANDIDATE_LOG_CAP = 40;

    /** prism 变体等 sheet 候选 id（只作加号菜单候选，不冒充已认信号）。 */
    private static boolean sheetCandidateId(String e) {
        return "bottom_sheet_container".equals(e)
                || "bottom_sheet_container_view".equals(e)
                || "bottom_sheet_content_container".equals(e)
                || "bottom_sheet_content_view".equals(e)
                || "bottom_sheet_contents".equals(e)
                || "bottom_sheet_compose_view".equals(e)
                || "bottom_sheet".equals(e);
    }

    private static boolean installed;
    private static volatile View barRef;
    private static volatile ViewGroup decorRef;
    private static volatile int selectedRef = -1;
    private static volatile Activity currentActivity;

    private static boolean hidden;
    private static int phase = PHASE_MENU;
    private static int generation;
    private static long clickAt;
    private static int selectedAtClick = -1;
    private static Activity clickActivity;
    private static boolean baselineFocus;
    private static boolean baselineBarVisible;
    private static boolean baselineCameraContent;
    private static boolean evidenceSeen;
    private static String evidenceDesc = "";
    private static long weakSince;
    private static long handoffAt;
    private static long hideAt;
    private static long closeSignalAt;
    private static long closeStartAt;
    private static long restoreStartAt;
    private static long menuGoneAt;
    private static boolean restoring;
    private static String restoreWhy = "";
    private static long optionClickedAt;
    private static WeakReference<View> hookViewRef;
    private static boolean warnedNoEvidence;
    private static int candidateLogs;
    private static View lastTriggerButton;
    private static long lastTriggerAt;
    private static View touchDownButton;
    private static long touchDownAt;
    /** 本次全藏是不是触摸落下提前触发的（滑开取消时要恢复）。 */
    private static boolean touchTriggered;
    private static int scheduledGen = -1;
    private static long scheduledAt;
    /** 菜单钩子状态：BottomSheetFragment 生命周期为主路。 */
    private static Class<?> bottomSheetFragmentClass;
    private static WeakReference<Object> hookFragmentRef;
    private static boolean hookConfirmed;
    private static boolean hookDestroyed = true;

    private static Set<View> baselineRecognized =
            Collections.newSetFromMap(new WeakHashMap<View, Boolean>());
    private static Map<View, Integer> baselineRecognizedKids = new WeakHashMap<>();
    /** 点 + 当刻已显示的候选容器，之后新显示的才算菜单证据。 */
    private static final Set<View> BASELINE_CANDIDATES =
            Collections.newSetFromMap(new WeakHashMap<View, Boolean>());
    /** 点 + 当刻候选容器子 View 数/有没有创建行（常驻填内容判据）。 */
    private static final Map<View, Integer> BASELINE_CANDIDATE_KIDS =
            Collections.synchronizedMap(new WeakHashMap<View, Integer>());
    private static final Map<View, Boolean> BASELINE_CANDIDATE_CREATION =
            Collections.synchronizedMap(new WeakHashMap<View, Boolean>());
    /** 候选容器挂载时刻（只记账给菜单证据用，不参与其它判据）。 */
    private static final Map<View, Long> CANDIDATES =
            Collections.synchronizedMap(new WeakHashMap<View, Long>());
    /** attach 时登记的顶栏加号按钮本身（触摸兜底认它，不认菜单）。 */
    private static final Set<View> PLUS_BUTTONS =
            Collections.newSetFromMap(new WeakHashMap<View, Boolean>());

    private static final class Evidence {
        final String desc;
        final boolean strong;
        Evidence(String desc, boolean strong) {
            this.desc = desc;
            this.strong = strong;
        }
    }

    static synchronized void install(ClassLoader cl) {
        if (installed) return;
        installed = true;
        try {
            installMenuHook(cl);
            Method performClick = View.class.getDeclaredMethod("performClick");
            performClick.setAccessible(true);
            Hooks.hook(performClick).intercept(chain -> {
                try {
                    Object self = chain.getThisObject();
                    if (self instanceof View) onClick((View) self);
                } catch (Throwable ignored) {}
                return chain.proceed(chain.getArgs().toArray());
            });
            Method attach = View.class.getDeclaredMethod("onAttachedToWindow");
            attach.setAccessible(true);
            Hooks.hook(attach).intercept(chain -> {
                Object r = chain.proceed(chain.getArgs().toArray());
                try {
                    Object self = chain.getThisObject();
                    if (self instanceof View) onAttached((View) self);
                } catch (Throwable ignored) {}
                return r;
            });
            Method detach = View.class.getDeclaredMethod("onDetachedFromWindow");
            detach.setAccessible(true);
            Hooks.hook(detach).intercept(chain -> {
                Object self = chain.getThisObject();
                Object r = chain.proceed(chain.getArgs().toArray());
                try {
                    if (hidden && self instanceof View
                            && InstagramSpec.PKG.equals(packageOf(((View) self).getContext()))
                            && isMenuCandidate((View) self)) {
                        closeSignalAt = SystemClock.uptimeMillis();
                        scheduleCheck(generation, 0L);
                    }
                } catch (Throwable ignored) {}
                return r;
            });
            Hooks.hook(Hooks.method(View.class, "setVisibility", int.class))
                    .intercept(chain -> {
                        Object r = chain.proceed(chain.getArgs().toArray());
                        try {
                            Object self = chain.getThisObject();
                            if (hidden && self instanceof View
                                    && InstagramSpec.PKG.equals(packageOf(((View) self).getContext()))
                                    && isMenuCandidate((View) self)
                                    && !candidateShown((View) self)) {
                                closeSignalAt = SystemClock.uptimeMillis();
                                scheduleCheck(generation, 0L);
                            }
                        } catch (Throwable ignored) {}
                        return r;
                    });
            Hooks.hook(Hooks.method(Activity.class, "dispatchTouchEvent",
                    MotionEvent.class)).intercept(chain -> {
                try {
                    Object self = chain.getThisObject();
                    Object[] args = chain.getArgs().toArray();
                    if (self instanceof Activity && args.length > 0
                            && args[0] instanceof MotionEvent) {
                        onTouch((Activity) self, (MotionEvent) args[0]);
                    }
                } catch (Throwable ignored) {}
                return chain.proceed(chain.getArgs().toArray());
            });
            Hooks.hook(Hooks.method(Activity.class, "dispatchKeyEvent",
                    KeyEvent.class)).intercept(chain -> {
                try {
                    Object self = chain.getThisObject();
                    Object[] args = chain.getArgs().toArray();
                    if (self instanceof Activity && args.length > 0
                            && args[0] instanceof KeyEvent) {
                        KeyEvent e = (KeyEvent) args[0];
                        if (hidden && e.getKeyCode() == KeyEvent.KEYCODE_BACK
                                && e.getAction() == KeyEvent.ACTION_DOWN
                                && InstagramSpec.PKG.equals(
                                        ((Activity) self).getPackageName())) {
                            closeSignalAt = SystemClock.uptimeMillis();
                            maybeBeginNativeRestore("返回键按下，菜单关闭开始");
                            scheduleCheck(generation, 0L);
                            scheduleCheck(generation, 120L);
                        }
                    }
                } catch (Throwable ignored) {}
                return chain.proceed(chain.getArgs().toArray());
            });
            InstagramLog.keyOnce("plus-click-hook", "Instagram:加号点击旁观已挂上"
                    + "（认顶栏加号按钮描述点击，点+全藏、菜单关恢复，只看不拦）");
        } catch (Throwable t) {
            installed = false;
            Glass.warn("Instagram:加号点击旁观挂不上，点+隐藏不生效 " + t);
        }
    }

    /**
     * 菜单钩子主路：钩 BottomSheetFragment 生命周期，命中后核对
     * 它装的是不是创建菜单（子 Fragment 类/原始名、子树
     * recycler_view、创建行描述），强证据成立才认定加号菜单开着，
     * 评论/分享/更多同类 bottom sheet 不误认。钩子没挂上、类找
     * 不到、身份核对失败都记警告并退回点击加证据复查兜底。
     */
    private static void installMenuHook(ClassLoader cl) {
        try {
            bottomSheetFragmentClass = cl.loadClass(
                    "com.instagram.igds.components.bottomsheet.BottomSheetFragment");
        } catch (Throwable t) {
            Glass.warn("Instagram:加号菜单钩子没挂上，BottomSheetFragment类找不到，"
                    + "退回点击加证据复查兜底 " + t);
            return;
        }
        boolean any = false;
        any |= hookFragmentLifecycle("onViewCreated",
                new Class<?>[]{android.view.View.class, android.os.Bundle.class});
        any |= hookFragmentLifecycle("onPause", new Class<?>[0]);
        any |= hookFragmentLifecycle("onDestroyView", new Class<?>[0]);
        if (any) {
            InstagramLog.keyOnce("plus-menu-hook", "Instagram:加号菜单钩子已挂上"
                    + "（BottomSheetFragment生命周期，命中后核对创建菜单身份）");
        } else {
            Glass.warn("Instagram:加号菜单钩子没挂上，生命周期方法钩不到，"
                    + "退回点击加证据复查兜底");
        }
        installAuxiliaryHook(cl);
    }

    private static boolean hookFragmentLifecycle(String name, Class<?>[] params) {
        try {
            Method m = bottomSheetFragmentClass.getMethod(name, params);
            m.setAccessible(true);
            Hooks.hook(m).intercept(chain -> {
                Object self = chain.getThisObject();
                boolean isBottomSheet = self != null
                        && bottomSheetFragmentClass.isInstance(self);
                if (isBottomSheet && "onPause".equals(name)) {
                    try { onMenuFragmentPause(self); }
                    catch (Throwable ignored) {}
                }
                if (isBottomSheet && "onDestroyView".equals(name)) {
                    try { onMenuFragmentDestroyView(self); }
                    catch (Throwable ignored) {}
                }
                Object r = chain.proceed(chain.getArgs().toArray());
                if (isBottomSheet && "onViewCreated".equals(name)) {
                    try {
                        Object[] args = chain.getArgs().toArray();
                        View view = args.length > 0 && args[0] instanceof View
                                ? (View) args[0] : fragmentView(self);
                        onMenuFragmentViewCreated(self, view, "BottomSheetFragment钩子");
                    } catch (Throwable ignored) {}
                }
                return r;
            });
            return true;
        } catch (Throwable t) {
            Glass.warn("Instagram:加号菜单钩子方法钩不到 " + name
                    + "，退回点击加证据复查兜底 " + t);
            return false;
        }
    }

    /**
     * 辅助钩子：混淆类 LX/0VT1 是 UniversalCreationMenuFragment，
     * 类名随版本可能变。只有类上原始名标注能核对时才钩，钩不到
     * 或核对不了都不影响 BottomSheetFragment 主路和点击预藏。
     */
    private static void installAuxiliaryHook(ClassLoader cl) {
        try {
            Class<?> aux = cl.loadClass("X.0VT1");
            String ann = java.util.Arrays.toString(aux.getAnnotations());
            if (!ann.contains("UniversalCreationMenuFragment")) {
                Glass.log("Instagram:加号辅助钩子未用"
                        + "（LX/0VT1原始名标注核对不到，不唯一依赖混淆类名）");
                return;
            }
            Method m = aux.getMethod("onViewCreated",
                    android.view.View.class, android.os.Bundle.class);
            if (bottomSheetFragmentClass != null
                    && m.getDeclaringClass() == bottomSheetFragmentClass
                            .getMethod("onViewCreated", android.view.View.class,
                                    android.os.Bundle.class)
                            .getDeclaringClass()) {
                Glass.log("Instagram:加号辅助钩子未用"
                        + "（与BottomSheetFragment主钩子同一生命周期方法，"
                        + "身份靠子Fragment核对，不重复钩）");
                return;
            }
            m.setAccessible(true);
            Hooks.hook(m).intercept(chain -> {
                Object r = chain.proceed(chain.getArgs().toArray());
                try {
                    Object self = chain.getThisObject();
                    Object[] args = chain.getArgs().toArray();
                    View view = args.length > 0 && args[0] instanceof View
                            ? (View) args[0] : fragmentView(self);
                    if (self != null && aux.isInstance(self)) {
                        confirmHookMenu(self, view,
                                "辅助钩子LX/0VT1原始名=UniversalCreationMenuFragment");
                    }
                } catch (Throwable ignored) {}
                return r;
            });
            Glass.log("Instagram:加号辅助钩子已挂上"
                    + "（LX/0VT1原始名标注核对通过，只作辅助证据）");
        } catch (Throwable t) {
            Glass.log("Instagram:加号辅助钩子未用"
                    + "（LX/0VT1类找不到或钩不到，不影响主路） " + t);
        }
    }

    private static void onMenuFragmentViewCreated(Object fragment, View view,
                                                  String source) {
        // 内容可能晚一帧填进来：有界复查身份，不靠轮询守。
        long[] delays = {0L, 120L, 400L, 900L};
        for (long d : delays) {
            if (view == null) break;
            view.postDelayed(() -> {
                try {
                    if (hookConfirmed && hookFragmentRef != null
                            && hookFragmentRef.get() == fragment) return;
                    String identity = creationIdentity(fragment, view);
                    if (identity != null) {
                        confirmHookMenu(fragment, view, source + " " + identity);
                    } else if (d == 900L) {
                        Glass.log("Instagram:BottomSheet钩子命中但身份不是创建菜单"
                                + "（子Fragment/创建行都没认到），"
                                + "按评论/分享/更多既有弹层规则走，不误认加号菜单");
                        if (hidden && !evidenceSeen && phase == PHASE_MENU) {
                            Glass.warn("Instagram:加号菜单身份核对失败，"
                                    + "退回点击加证据复查兜底");
                        }
                    }
                } catch (Throwable ignored) {}
            }, d);
        }
    }

    /** 创建菜单身份强证据：子 Fragment 原始名/混淆类，或创建行。 */
    private static String creationIdentity(Object fragment, View view) {
        String child = childFragmentIdentity(fragment);
        if (child != null) return child;
        if (view != null) {
            String rows = creationRowsText(view);
            if (rows != null) {
                return "子树recycler_view=有 创建行=" + rows
                        + " 根层类=" + view.getClass().getName()
                        + " 子View=" + kidsOf(view)
                        + " 尺寸=" + view.getWidth() + "x" + view.getHeight();
            }
        }
        return null;
    }

    private static String childFragmentIdentity(Object fragment) {
        try {
            Method getChild = fragment.getClass()
                    .getMethod("getChildFragmentManager");
            Object fm = getChild.invoke(fragment);
            if (fm == null) return null;
            Method getFragments = fm.getClass().getMethod("getFragments");
            Object list = getFragments.invoke(fm);
            if (!(list instanceof List)) return null;
            for (Object child : (List<?>) list) {
                if (child == null) continue;
                String cls = child.getClass().getName();
                String ann = java.util.Arrays.toString(
                        child.getClass().getAnnotations());
                if (cls.contains("UniversalCreationMenu")
                        || ann.contains("UniversalCreationMenuFragment")) {
                    return "子Fragment原始名=UniversalCreationMenuFragment 类=" + cls;
                }
                if ("X.0VT1".equals(cls)) {
                    return "子Fragment混淆类=LX/0VT1（官方包核对为"
                            + "UniversalCreationMenuFragment，辅助证据）";
                }
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private static View fragmentView(Object fragment) {
        try {
            Method getView = fragment.getClass().getMethod("getView");
            Object v = getView.invoke(fragment);
            return v instanceof View ? (View) v : null;
        } catch (Throwable t) {
            return null;
        }
    }

    /** 钩子命中确认菜单开着：没预藏就现在藏，预藏了就确认维持。 */
    private static void confirmHookMenu(Object fragment, View view,
                                        String identity) {
        hookFragmentRef = new WeakReference<>(fragment);
        hookViewRef = view == null ? null : new WeakReference<>(view);
        hookConfirmed = true;
        hookDestroyed = false;
        if (!hidden) {
            startHide(null, "触发=菜单钩子 " + identity, false);
            return;
        }
        evidenceSeen = true;
        weakSince = 0;
        evidenceDesc = "钩子命中 " + identity;
        InstagramLog.key("Instagram:加号钩子命中菜单开 " + identity
                + " Dock确认维持全藏");
    }

    /** 菜单 Fragment onPause 是关闭动画开始附近的原生信号。 */
    private static void onMenuFragmentPause(Object fragment) {
        if (!hookConfirmed || hookFragmentRef == null
                || hookFragmentRef.get() != fragment || !hidden) return;
        closeSignalAt = SystemClock.uptimeMillis();
        maybeBeginNativeRestore("BottomSheetFragment onPause，菜单关闭开始");
    }

    private static void onMenuFragmentDestroyView(Object fragment) {
        if (!hookConfirmed || hookFragmentRef == null
                || hookFragmentRef.get() != fragment) return;
        hookDestroyed = true;
        hookConfirmed = false;
        if (!hidden) return;
        closeSignalAt = SystemClock.uptimeMillis();
        if (restoring) {
            noteMenuGone("BottomSheetFragment onDestroyView");
            return;
        }
        Evidence cev = immediateCreationEvidence();
        boolean option = optionClickedAt > 0
                && closeSignalAt - optionClickedAt < 2000L;
        if (phase == PHASE_MENU && (option || cev != null)) {
            phase = PHASE_HANDOFF;
            handoffAt = option ? optionClickedAt : closeSignalAt;
            InstagramLog.key("Instagram:加号钩子销毁，点菜单选项进创建页交接"
                    + " 选项点击=" + (option ? "实测" : "没实测")
                    + " 创建页证据=" + (cev == null ? "待出现" : cev.desc)
                    + " Dock暂不恢复");
            scheduleCheck(generation, 0L);
        } else if (phase == PHASE_MENU) {
            restore("普通关菜单/返回，菜单钩子销毁即时恢复");
        } else {
            scheduleCheck(generation, 0L);
        }
    }

    private static Evidence immediateCreationEvidence() {
        if (cameraHasContent()) {
            return new Evidence("bottom_sheet_camera_container有内容", true);
        }
        Activity cur = currentActivity;
        if (cur != null && clickActivity != null && cur != clickActivity) {
            return new Evidence("新Activity=" + cur.getClass().getName(), true);
        }
        if (baselineBarVisible && !nativeBarVisible()) {
            return new Evidence("原生栏已被宿主藏掉", true);
        }
        return null;
    }

    /** 选中格变化：记栏/decor；菜单阶段切 tab 说明菜单已关，恢复。 */
    static void onSelectedChanged(View bar, ViewGroup decor, int selected) {
        barRef = bar;
        decorRef = decor;
        selectedRef = selected;
        Activity act = activityOf(decor != null ? decor.getContext() : null);
        if (act != null) currentActivity = act;
        InstagramHidden.reapply(bar);
        if (!hidden) return;
        if (act != null && clickActivity != null && act != clickActivity) {
            Glass.log("Instagram:加号后新Activity出现 类=" + act.getClass().getName()
                    + " 阶段=" + phaseName() + " Dock继续全藏等创建页证据对账");
            scheduleCheck(generation, 250L);
            return;
        }
        if (phase == PHASE_MENU && selected != selectedAtClick) {
            restore("切tab到格" + selected + "，菜单已关");
        } else {
            scheduleCheck(generation, 300L);
        }
    }

    /** Dock 拆除：只放加号这一份，清账。 */
    static void restoreAll() {
        if (hidden) restore("Dock拆除");
        else InstagramHidden.set(barRef, InstagramHidden.SOURCE_PLUS, false);
        CANDIDATES.clear();
        BASELINE_CANDIDATES.clear();
        BASELINE_CANDIDATE_KIDS.clear();
        BASELINE_CANDIDATE_CREATION.clear();
        PLUS_BUTTONS.clear();
    }

    private static void onAttached(View v) {
        if (!InstagramSpec.PKG.equals(packageOf(v.getContext()))) return;
        // 登记顶栏加号按钮本身给触摸兜底：描述含 create/创建/新建
        // 的 View 先登记，触摸命中时再验顶栏位置，不登记
        // creation_entrypoint（那是 QuickSnap 预览页入口）。
        String cd = descriptionOf(v);
        if (cd != null && isCreateDescription(cd)) {
            synchronized (PLUS_BUTTONS) { PLUS_BUTTONS.add(v); }
        }
        if (!isMenuCandidate(v)) return;
        CANDIDATES.put(v, SystemClock.uptimeMillis());
        if (hidden && candidateLogs < CANDIDATE_LOG_CAP) {
            candidateLogs++;
            final int gen = generation;
            final long offset = SystemClock.uptimeMillis() - clickAt;
            InstagramLog.key("Instagram:加号候选新挂上 t=+" + offset + "ms"
                    + " id=" + idText(v) + " 类=" + v.getClass().getName()
                    + " 显示中=" + v.isShown() + " 子View=" + kidsOf(v)
                    + " 尺寸=" + v.getWidth() + "x" + v.getHeight()
                    + " 父链=" + parentChain(v));
            // attach 时尺寸多半没量出来，布局后再记一行和点击时间对齐。
            try {
                v.post(() -> {
                    if (!hidden || gen != generation) return;
                    InstagramLog.key("Instagram:加号候选实测 t=+"
                            + (SystemClock.uptimeMillis() - clickAt) + "ms"
                            + " id=" + idText(v)
                            + " 类=" + v.getClass().getName()
                            + " 显示中=" + v.isShown()
                            + " 子View=" + kidsOf(v)
                            + " 尺寸=" + v.getWidth() + "x" + v.getHeight()
                            + " 创建行=" + creationRowsText(v));
                });
            } catch (Throwable ignored) {}
        }
    }

    private static void onClick(View v) {
        if (!InstagramSpec.PKG.equals(packageOf(v.getContext()))) return;
        if (barRef != null && isDescendantOf(v, barRef)) return;
        String cd = descriptionOf(v);
        if (hidden && phase == PHASE_MENU && isMenuOptionClick(v, cd)) {
            optionClickedAt = SystemClock.uptimeMillis();
            InstagramLog.key("Instagram:加号菜单选项点击实测 描述="
                    + (cd == null ? "(无)" : cd)
                    + " Dock继续全藏等创建页交接");
            scheduleCheck(generation, 0L);
            return;
        }
        if (cd == null || !isCreateDescription(cd)) {
            if (hidden) scheduleCheck(generation, 0L);
            return;
        }
        boolean actionBar = hasActionBarAncestor(v);
        boolean topZone = inTopZone(v);
        if (!actionBar && !topZone) {
            if (hidden) scheduleCheck(generation, 0L);
            return;
        }
        synchronized (PLUS_BUTTONS) { PLUS_BUTTONS.add(v); }
        touchTriggered = false;
        startHide(v, "触发=performClick 按钮id=" + idText(v)
                + " 描述=" + cd + " 顶栏祖先=" + actionBar
                + " 顶栏区=" + topZone);
    }

    private static boolean isMenuOptionClick(View v, String cd) {
        View hookView = hookViewRef == null ? null : hookViewRef.get();
        if (hookView != null && isDescendantOf(v, hookView)) return true;
        return cd != null && isCreationRow(cd)
                && !hasActionBarAncestor(v) && !inTopZone(v);
    }

    private static void onTouch(Activity act, MotionEvent e) {
        if (!InstagramSpec.PKG.equals(act.getPackageName())) return;
        currentActivity = act;
        int action = e.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            touchDownButton = hitPlusButton(e);
            touchDownAt = SystemClock.uptimeMillis();
            if (touchDownButton != null && !hidden) {
                // 时序硬约束：手指落下命中加号就同帧提前全藏，
                // 不等抬手、不等菜单证据复查；滑开取消下面恢复。
                View down = touchDownButton;
                String cd = descriptionOf(down);
                touchTriggered = true;
                startHide(down, "触发=触摸兜底落下 按钮id=" + idText(down)
                        + " 描述=" + (cd == null ? "(无)" : cd)
                        + " 顶栏祖先=" + hasActionBarAncestor(down)
                        + " 顶栏区=" + inTopZone(down)
                        + " bounds=" + boundsText(down));
                return;
            }
            if (hidden && clickActivity != null && act != clickActivity) {
                scheduleCheck(generation, 250L);
            } else if (hidden
                    && SystemClock.uptimeMillis() - clickAt > 600L) {
                // 菜单打开后的触摸多半是点菜单项、点遮罩关闭或下滑
                // 关闭：等关闭动画走完提前复查，证据还在就继续藏。
                scheduleCheck(generation, 0L);
                scheduleCheck(generation, 120L);
            }
        } else if (action == MotionEvent.ACTION_MOVE) {
            if (touchTriggered && touchDownButton != null
                    && hitPlusButton(e) != touchDownButton) {
                // 手指滑开加号按钮：点击取消，菜单不会开，立刻恢复
                // 避免误藏；已实测到菜单证据时不恢复。
                touchDownButton = null;
                if (hidden && !evidenceSeen && phase == PHASE_MENU) {
                    touchTriggered = false;
                    restore("手指滑开加号按钮取消点击");
                }
            }
        } else if (action == MotionEvent.ACTION_UP) {
            View down = touchDownButton;
            touchDownButton = null;
            if (down != null && touchTriggered) {
                if (hitPlusButton(e) == down) {
                    // 点击成立：证据计时从抬手算（菜单抬手后才开），
                    // performClick 随后触发靠同按钮去重，不重复藏。
                    clickAt = SystemClock.uptimeMillis();
                    lastTriggerAt = clickAt;
                    scheduleCheck(generation, 350L);
                } else if (hidden && !evidenceSeen && phase == PHASE_MENU) {
                    touchTriggered = false;
                    restore("手指在加号按钮外抬起取消点击");
                }
            }
        } else if (action == MotionEvent.ACTION_CANCEL) {
            touchDownButton = null;
            if (touchTriggered && hidden && !evidenceSeen
                    && phase == PHASE_MENU) {
                touchTriggered = false;
                restore("触摸取消，点击没成立");
            }
        }
    }

    /** 落点命中已登记顶栏加号按钮的实测 bounds 才算，认按钮不猜菜单。 */
    private static View hitPlusButton(MotionEvent e) {
        List<View> buttons;
        synchronized (PLUS_BUTTONS) { buttons = new ArrayList<>(PLUS_BUTTONS); }
        for (View b : buttons) {
            if (b == null || !b.isAttachedToWindow() || !b.isShown()
                    || b.getWidth() <= 0 || b.getHeight() <= 0) continue;
            if (barRef != null && isDescendantOf(b, barRef)) continue;
            if (!hasActionBarAncestor(b) && !inTopZone(b)) continue;
            int[] loc = new int[2];
            b.getLocationOnScreen(loc);
            float x = e.getRawX();
            float y = e.getRawY();
            if (x >= loc[0] && x < loc[0] + b.getWidth()
                    && y >= loc[1] && y < loc[1] + b.getHeight()) {
                return b;
            }
        }
        return null;
    }

    private static void startHide(View button, String clickEvidence) {
        startHide(button, clickEvidence, true);
    }

    private static void startHide(View button, String clickEvidence,
                                  boolean clickPreHide) {
        long now = SystemClock.uptimeMillis();
        if (hidden && button == lastTriggerButton
                && now - lastTriggerAt < 1000L) {
            Glass.log("Instagram:加号重复触发忽略（触摸兜底与performClick同一次点击） "
                    + clickEvidence);
            return;
        }
        if (hidden) {
            // 已经全藏时重复点 + 不重置基线，提前复查菜单关没关。
            Glass.log("Instagram:加号已全藏不重复触发 " + clickEvidence);
            scheduleCheck(generation, 0L);
            return;
        }
        View bar = barRef;
        if (bar == null) {
            Glass.warn("Instagram:加号点击实测到但Dock栏没登记，藏不了 "
                    + clickEvidence + " 选中格=" + selectedRef);
            return;
        }
        hidden = true;
        phase = PHASE_MENU;
        generation++;
        clickAt = now;
        // 同帧先藏：基线快照在藏之后、放行宿主点击之前做，
        // 菜单还没开，基线仍是点击前状态，遍历不拖慢隐藏那一帧。
        InstagramHidden.set(bar, InstagramHidden.SOURCE_PLUS, true);
        lastTriggerButton = button;
        lastTriggerAt = now;
        selectedAtClick = selectedRef;
        clickActivity = currentActivity != null ? currentActivity
                : activityOf(bar.getContext());
        baselineRecognized = InstagramPlusProbe.recognizedShownSnapshot();
        baselineRecognizedKids = InstagramPlusProbe.recognizedKidsSnapshot();
        baselineFocus = decorRef != null && decorRef.hasWindowFocus();
        baselineBarVisible = bar.getVisibility() == View.VISIBLE;
        baselineCameraContent = cameraHasContent();
        evidenceSeen = false;
        evidenceDesc = "";
        weakSince = 0;
        handoffAt = 0;
        warnedNoEvidence = false;
        candidateLogs = 0;
        hideAt = now;
        closeSignalAt = 0L;
        closeStartAt = 0L;
        restoreStartAt = 0L;
        menuGoneAt = 0L;
        restoring = false;
        restoreWhy = "";
        optionClickedAt = 0L;
        synchronized (BASELINE_CANDIDATES) {
            BASELINE_CANDIDATES.clear();
            BASELINE_CANDIDATE_KIDS.clear();
            BASELINE_CANDIDATE_CREATION.clear();
            for (View c : new ArrayList<>(CANDIDATES.keySet())) {
                if (c == null) continue;
                boolean shown = candidateShown(c);
                if (shown) BASELINE_CANDIDATES.add(c);
                BASELINE_CANDIDATE_KIDS.put(c, kidsOf(c));
                BASELINE_CANDIDATE_CREATION.put(c,
                        shown && creationRowsText(c) != null);
            }
        }
        InstagramLog.key("Instagram:" + (clickPreHide ? "加号点击预藏" : "加号钩子命中菜单开")
                + " " + clickEvidence
                + " 选中格=" + selectedRef
                + " Dock全藏 隐藏时机=" + (clickPreHide
                        ? "同帧触发（先藏Dock再放行Instagram自己的点击打开菜单，"
                                + "菜单钩子/证据复查只维持和决定恢复）"
                        : "钩子命中触发"));
        int gen = generation;
        scheduleCheck(gen, 350L);
        scheduleCheck(gen, 900L);
        scheduleCheck(gen, 1800L);
        scheduleCheck(gen, 3000L);
    }

    private static void scheduleCheck(final int gen, long delayMs) {
        ViewGroup decor = decorRef;
        if (decor == null) return;
        long now = SystemClock.uptimeMillis();
        synchronized (InstagramPlus.class) {
            // 同一轮已有复查排着就不重复排，免得几条链叠着刷日志。
            if (scheduledGen == gen && scheduledAt > now) return;
            scheduledGen = gen;
            scheduledAt = now + delayMs;
        }
        decor.postDelayed(() -> {
            synchronized (InstagramPlus.class) {
                if (scheduledGen == gen) scheduledAt = 0;
            }
            check(gen);
        }, delayMs);
    }

    private static void check(int gen) {
        if (!hidden || gen != generation) return;
        long now = SystemClock.uptimeMillis();
        if (restoring) {
            if (menuEvidence() == null) noteMenuGone("菜单证据消失");
            return;
        }
        if (phase == PHASE_HANDOFF) {
            Evidence cev = creationEvidence();
            if (cev != null) {
                phase = PHASE_CREATION;
                evidenceDesc = cev.desc;
                Glass.log("Instagram:加号交接创建页证据=" + cev.desc
                        + " Dock继续全藏（没先恢复）");
                scheduleCheck(gen, 120L);
                return;
            }
            boolean option = optionClickedAt > 0
                    && now - optionClickedAt < 2000L;
            if (!option) {
                restore("普通关菜单/返回，没实测点菜单选项即时恢复");
                return;
            }
            if (now - handoffAt >= HANDOFF_MS) {
                restore("点菜单选项后交接宽限" + HANDOFF_MS
                        + "ms内没实测到创建页证据（原菜单证据=" + evidenceDesc + "）");
                return;
            }
            scheduleCheck(gen, 100L);
            return;
        }
        if (phase == PHASE_CREATION) {
            Evidence cev = creationEvidence();
            if (cev != null) {
                if (!cev.desc.equals(evidenceDesc)) {
                    evidenceDesc = cev.desc;
                    Glass.log("Instagram:创建页证据=" + cev.desc + " Dock继续全藏");
                }
                scheduleCheck(gen, 120L);
                return;
            }
            if (nativeBarVisible() && !cameraHasContent()) {
                restore("创建页证据消失且原生栏恢复显示、相机容器清空");
            } else {
                scheduleCheck(gen, 120L);
            }
            return;
        }
        Evidence ev = menuEvidence();
        if (ev != null) {
            if (!InstagramHidden.isHiddenBy(InstagramHidden.SOURCE_PLUS)) {
                // 不该发生：第一次隐藏必须点击同帧完成，复查才藏
                // 就是慢一拍，记警告并补藏。
                Glass.warn("Instagram:加号复查才发现没藏，隐藏慢一拍"
                        + " 证据=" + ev.desc);
                InstagramHidden.set(barRef, InstagramHidden.SOURCE_PLUS, true);
            }
            if (!evidenceSeen || !ev.desc.equals(evidenceDesc)) {
                evidenceSeen = true;
                evidenceDesc = ev.desc;
                InstagramLog.key("Instagram:加号菜单实测开着 证据=" + ev.desc
                        + " 强弱=" + (ev.strong ? "强" : "弱候选")
                        + " Dock继续全藏 维持隐藏=复查（非首次隐藏）");
            }
            if (!ev.strong && closeSignalAt > 0
                    && now - closeSignalAt > 350L) {
                // 已实测返回/关闭信号，弱候选层还残留也不能拖到 30 秒上限。
                restore("普通关菜单/返回，弱候选残留不拖恢复");
                return;
            }
            if (ev.strong) {
                weakSince = 0;
            } else {
                if (weakSince == 0) weakSince = now;
                if (now - weakSince > WEAK_CAP_MS) {
                    Glass.warn("Instagram:加号弱候选证据持续超过"
                            + (WEAK_CAP_MS / 1000) + "秒上限，Dock恢复防误藏"
                            + " 证据=" + ev.desc);
                    restore("弱候选证据上限");
                    return;
                }
            }
            scheduleCheck(gen, 120L);
            return;
        }
        if (evidenceSeen) {
            if (closeSignalAt == 0L) closeSignalAt = now;
            boolean option = optionClickedAt > 0
                    && now - optionClickedAt < 2000L;
            Evidence cev = immediateCreationEvidence();
            if (option || cev != null) {
                phase = PHASE_HANDOFF;
                handoffAt = option ? optionClickedAt : now;
                InstagramLog.key("Instagram:加号菜单证据消失，点菜单选项进创建页交接"
                        + " 创建页证据=" + (cev == null ? "待出现" : cev.desc)
                        + " 原证据=" + evidenceDesc);
                scheduleCheck(gen, 0L);
            } else {
                restore("普通关菜单/返回，菜单证据消失即时恢复");
            }
            return;
        }
        if (now - clickAt >= 3000L) {
            if (!warnedNoEvidence) {
                warnedNoEvidence = true;
                Glass.warn("Instagram:加号点击后3秒没实测到菜单证据"
                        + "（BottomSheet候选/创建行/已认sheet/相机容器/"
                        + "失焦/原生藏栏都没有），Dock恢复避免误藏；看同时间"
                        + "「Instagram:加号候选新挂上/加号识别」日志行定位");
            }
            restore("没实测到菜单证据");
        }
    }

    private static boolean maybeBeginNativeRestore(String closeSource) {
        if (!hidden || restoring || phase != PHASE_MENU) return false;
        long now = SystemClock.uptimeMillis();
        boolean option = optionClickedAt > 0 && now - optionClickedAt < 2000L;
        Activity cur = currentActivity;
        boolean newActivity = cur != null && clickActivity != null
                && cur != clickActivity;
        if (option || newActivity) {
            InstagramLog.key("Instagram:加号关闭开始但不提前恢复Dock 原因="
                    + (option ? "已实测点菜单选项进创建页" : "新Activity已出现")
                    + " 关闭信号=" + closeSource);
            return false;
        }
        if (closeStartAt == 0L) closeStartAt = now;
        beginAnimatedRestore("普通关菜单/返回，" + closeSource);
        return true;
    }

    private static void beginAnimatedRestore(String why) {
        if (!hidden || restoring) return;
        long now = SystemClock.uptimeMillis();
        if (closeStartAt == 0L) closeStartAt = closeSignalAt > 0 ? closeSignalAt : now;
        restoring = true;
        restoreWhy = why;
        restoreStartAt = now;
        float density = barRef == null ? 3f
                : barRef.getResources().getDisplayMetrics().density;
        InstagramHidden.restorePlusAnimated(barRef, 300L, 28f * density);
        InstagramLog.key("Instagram:加号菜单关闭开始 Dock动画恢复开始 原因=" + why
                + " 关闭开始时刻=" + closeStartAt
                + " Dock恢复开始时刻=" + restoreStartAt
                + " 关闭到恢复开始延迟=" + (restoreStartAt - closeStartAt) + "ms"
                + " 菜单消失时刻=" + (menuGoneAt > 0 ? menuGoneAt : "未消失")
                + " 动画=淡入+从下方28dp上移300ms"
                + " 恢复方式=关闭过程同动画恢复（不等证据消失后跳出）");
        final int gen = generation;
        ViewGroup decor = decorRef;
        if (decor != null) {
            decor.postDelayed(() -> finishAnimatedRestore(gen), 320L);
            decor.postDelayed(() -> check(gen), 60L);
            decor.postDelayed(() -> check(gen), 180L);
            decor.postDelayed(() -> check(gen), 300L);
        } else {
            finishAnimatedRestore(gen);
        }
    }

    private static void noteMenuGone(String source) {
        if (menuGoneAt > 0) return;
        menuGoneAt = SystemClock.uptimeMillis();
        InstagramLog.key("Instagram:加号菜单消失 来源=" + source
                + " 菜单消失时刻=" + menuGoneAt
                + " 关闭开始到菜单消失="
                + (closeStartAt > 0 ? (menuGoneAt - closeStartAt) + "ms" : "未知")
                + " Dock恢复开始到菜单消失="
                + (restoreStartAt > 0 ? (menuGoneAt - restoreStartAt) + "ms" : "未开始"));
    }

    private static void finishAnimatedRestore(int gen) {
        if (!restoring || gen != generation) return;
        long now = SystemClock.uptimeMillis();
        if (menuGoneAt == 0L && menuEvidence() == null) {
            noteMenuGone("动画结束复查证据消失");
        }
        if (menuGoneAt == 0L && now - restoreStartAt < 900L) {
            ViewGroup decor = decorRef;
            if (decor != null) {
                decor.postDelayed(() -> finishAnimatedRestore(gen), 120L);
                return;
            }
        }
        if (menuGoneAt == 0L) {
            restoring = false;
            InstagramHidden.set(barRef, InstagramHidden.SOURCE_PLUS, true);
            Glass.warn("Instagram:加号动画恢复后900ms菜单证据还在，"
                    + "Dock重新全藏防误露 原因=" + restoreWhy
                    + " 证据=" + evidenceDesc);
            closeStartAt = 0L;
            restoreStartAt = 0L;
            restoreWhy = "";
            scheduleCheck(generation, 120L);
            return;
        }
        long hiddenMs = hideAt > 0 ? restoreStartAt - hideAt : -1L;
        hidden = false;
        restoring = false;
        touchTriggered = false;
        phase = PHASE_MENU;
        generation++;
        evidenceSeen = false;
        weakSince = 0;
        InstagramLog.key("Instagram:加号菜单关闭 Dock恢复完成 原因=" + restoreWhy
                + " 关闭开始时刻=" + closeStartAt
                + " Dock恢复开始时刻=" + restoreStartAt
                + " 菜单消失时刻=" + menuGoneAt
                + " 恢复完成时刻=" + now
                + " 关闭到恢复开始延迟=" + (restoreStartAt - closeStartAt) + "ms"
                + " 全藏时长=" + hiddenMs + "ms 恢复方式=原生感动画恢复");
        closeSignalAt = 0L;
        closeStartAt = 0L;
        restoreStartAt = 0L;
        menuGoneAt = 0L;
        restoreWhy = "";
        optionClickedAt = 0L;
        hideAt = 0L;
    }

    private static void restore(String why) {
        if (restoring) {
            noteMenuGone(why);
            return;
        }
        boolean ordinary = why.contains("普通关菜单")
                || why.contains("创建页证据消失")
                || why.contains("切tab");
        if (ordinary) {
            if (closeStartAt == 0L) {
                closeStartAt = closeSignalAt > 0
                        ? closeSignalAt : SystemClock.uptimeMillis();
            }
            if (menuGoneAt == 0L) menuGoneAt = SystemClock.uptimeMillis();
            beginAnimatedRestore(why + "（关闭开始信号没实测到，证据消失时动画恢复兜底）");
            return;
        }
        long now = SystemClock.uptimeMillis();
        long closeDelay = closeSignalAt > 0 ? now - closeSignalAt : -1L;
        long hiddenMs = hideAt > 0 ? now - hideAt : -1L;
        hidden = false;
        touchTriggered = false;
        phase = PHASE_MENU;
        generation++;
        evidenceSeen = false;
        weakSince = 0;
        InstagramHidden.set(barRef, InstagramHidden.SOURCE_PLUS, false);
        InstagramLog.key("Instagram:加号菜单关闭 Dock恢复打开前状态 原因=" + why
                + " 隐藏时刻=" + hideAt + " 关闭/返回时刻=" + closeSignalAt
                + " 恢复时刻=" + now + " 关闭到恢复延迟=" + closeDelay + "ms"
                + " 全藏时长=" + hiddenMs + "ms 恢复方式=兜底恢复");
        if (closeDelay > 350L) {
            Glass.warn("Instagram:加号菜单返回恢复慢 关闭到恢复延迟="
                    + closeDelay + "ms 原因=" + why);
        }
        closeSignalAt = 0L;
        closeStartAt = 0L;
        restoreStartAt = 0L;
        menuGoneAt = 0L;
        optionClickedAt = 0L;
        hideAt = 0L;
    }

    private static String phaseName() {
        return phase == PHASE_HANDOFF ? "交接宽限"
                : phase == PHASE_CREATION ? "创建页" : "菜单";
    }

    /** 菜单开着的实测证据，强证据优先；没有返回 null，不猜。 */
    private static Evidence menuEvidence() {
        if (hookConfirmed && !hookDestroyed) {
            return new Evidence("钩子命中菜单开着 " + evidenceDesc, true);
        }
        String recognized = InstagramPlusProbe.freshRecognizedEvidence(
                baselineRecognized, baselineRecognizedKids, clickAt);
        if (recognized != null) return new Evidence(recognized, true);
        Evidence candidate = candidateEvidence(true);
        if (candidate != null) return candidate;
        if (!baselineCameraContent && cameraHasContent()) {
            return new Evidence("bottom_sheet_camera_container有内容", true);
        }
        if (baselineBarVisible && !nativeBarVisible()) {
            return new Evidence("原生栏已被宿主藏掉", true);
        }
        if (baselineFocus && decorRef != null && !decorRef.hasWindowFocus()) {
            return new Evidence("主窗口失焦（菜单在独立窗口）", true);
        }
        return candidateEvidence(false);
    }

    /** 创建页证据：交接宽限和创建页阶段用，不要求新鲜候选。 */
    private static Evidence creationEvidence() {
        if (hookConfirmed && !hookDestroyed) {
            return new Evidence("钩子命中菜单开着 " + evidenceDesc, true);
        }
        String recognized = InstagramPlusProbe.freshRecognizedEvidence(
                baselineRecognized, baselineRecognizedKids, clickAt);
        if (recognized != null) return new Evidence(recognized, true);
        Evidence candidate = candidateEvidence(true);
        if (candidate != null) return candidate;
        if (cameraHasContent()) {
            return new Evidence("bottom_sheet_camera_container有内容", true);
        }
        if (!nativeBarVisible()) {
            return new Evidence("原生栏已被宿主藏掉", true);
        }
        Activity cur = currentActivity;
        if (cur != null && clickActivity != null && cur != clickActivity) {
            return new Evidence("新Activity=" + cur.getClass().getName(), true);
        }
        return null;
    }

    /**
     * 候选层证据：creationOnly=true 只认子树有 recycler_view 加创建
     * 行的强证据；false 认新鲜候选弱证据。新鲜 = 点击后新挂上、
     * 新显示、或常驻容器内容从空变有/从无创建行变有。叶子层子
     * View 数为 0 不排除，宽高大于 0 即可，尺寸只记日志。
     */
    private static Evidence candidateEvidence(boolean creationOnly) {
        for (Map.Entry<View, Long> e
                : new ArrayList<>(CANDIDATES.entrySet())) {
            View c = e.getKey();
            if (c == null || !candidateShown(c)) continue;
            if ("creation_entrypoint".equals(entryName(c))) continue;
            boolean freshAttach = e.getValue() != null
                    && e.getValue() >= clickAt - 50L;
            boolean freshShown;
            synchronized (BASELINE_CANDIDATES) {
                freshShown = !BASELINE_CANDIDATES.contains(c);
            }
            Integer baseKids = BASELINE_CANDIDATE_KIDS.get(c);
            boolean filled = baseKids != null && kidsOf(c) > baseKids;
            String rows = creationRowsText(c);
            Boolean baseCreation = BASELINE_CANDIDATE_CREATION.get(c);
            boolean creationFresh = rows != null
                    && (freshAttach || freshShown
                            || baseCreation == null || !baseCreation);
            if (creationOnly) {
                if (!creationFresh) continue;
                return new Evidence("BottomSheet候选层"
                        + (freshAttach ? "新挂上" : filled && !freshShown
                                ? "常驻填内容" : "新显示")
                        + " id=" + idText(c)
                        + " 类=" + c.getClass().getName()
                        + " 父链=" + parentChain(c)
                        + " 子View=" + kidsOf(c)
                        + " 尺寸=" + c.getWidth() + "x" + c.getHeight()
                        + " 子树recycler_view=有 创建行=" + rows, true);
            }
            if (!freshAttach && !freshShown && !filled) continue;
            return new Evidence("菜单候选层"
                    + (freshAttach ? "新挂上" : filled && !freshShown
                            ? "常驻填内容" : "新显示")
                    + " id=" + idText(c)
                    + " 类=" + c.getClass().getName()
                    + " 父链=" + parentChain(c)
                    + " 子View=" + kidsOf(c)
                    + " 尺寸=" + c.getWidth() + "x" + c.getHeight()
                    + " 创建行=" + (rows == null ? "没认到" : rows), false);
        }
        return null;
    }

    private static boolean isMenuCandidate(View v) {
        String e = entryName(v);
        if (sheetCandidateId(e)) return true;
        String cls = v.getClass().getName().toLowerCase(Locale.ROOT);
        if (cls.contains("bottomsheet")) return true;
        // 菜单根层 TouchInterceptorFrameLayout 没有专属 id：先登记，
        // 证据阶段靠新鲜出现加子树创建行定准，常驻的靠基线排除。
        if ("TouchInterceptorFrameLayout".equals(v.getClass().getSimpleName())) {
            return true;
        }
        return InstagramPlusProbe.isCandidate(v);
    }

    private static boolean candidateShown(View v) {
        // 不要求子 View 数大于 0：Litho/Compose 叶子层常为 0。
        return v.isAttachedToWindow() && v.isShown()
                && v.getWidth() > 0 && v.getHeight() > 0;
    }

    private static int kidsOf(View v) {
        return v instanceof ViewGroup ? ((ViewGroup) v).getChildCount() : -1;
    }

    /**
     * 子树里有没有 recycler_view 加创建行（帖子/Reels/快拍等）。
     * 只走候选层自己的子树并限节点数，不是扫页面。返回认到的行
     * 描述摘要，没有返回 null。
     */
    private static String creationRowsText(View root) {
        try {
            int[] budget = {300};
            boolean[] hasRecycler = {false};
            List<String> rows = new ArrayList<>();
            collectCreationRows(root, 0, budget, hasRecycler, rows);
            if (!hasRecycler[0] || rows.isEmpty()) return null;
            return rows.toString();
        } catch (Throwable t) {
            return null;
        }
    }

    private static void collectCreationRows(View v, int depth, int[] budget,
                                            boolean[] hasRecycler,
                                            List<String> rows) {
        if (v == null || depth > 12 || budget[0]-- <= 0) return;
        if ("recycler_view".equals(entryName(v))) hasRecycler[0] = true;
        String text = null;
        CharSequence cd = v.getContentDescription();
        if (cd != null && cd.length() > 0) text = cd.toString();
        if (text == null && v instanceof TextView) {
            CharSequence t = ((TextView) v).getText();
            if (t != null && t.length() > 0) text = t.toString();
        }
        if (text != null && isCreationRow(text) && rows.size() < 6
                && !rows.contains(text)) {
            rows.add(text);
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                collectCreationRows(g.getChildAt(i), depth + 1, budget,
                        hasRecycler, rows);
                if (budget[0] <= 0) return;
            }
        }
    }

    private static boolean isCreationRow(String text) {
        String t = text.toLowerCase(Locale.ROOT);
        return t.contains("帖子") || t.contains("快拍") || t.contains("直播")
                || t.contains("reels") || t.contains("reel")
                || t.contains("story") || t.contains("post")
                || t.contains("live") || t.contains("创建")
                || t.contains("create");
    }

    private static boolean cameraHasContent() {
        View camera = findByIdName("bottom_sheet_camera_container");
        return camera != null && camera.isShown()
                && camera instanceof ViewGroup
                && ((ViewGroup) camera).getChildCount() > 0;
    }

    private static boolean nativeBarVisible() {
        return barRef != null && barRef.getVisibility() == View.VISIBLE;
    }

    private static View findByIdName(String name) {
        try {
            ViewGroup decor = decorRef;
            if (decor == null) return null;
            int id = decor.getResources()
                    .getIdentifier(name, "id", InstagramSpec.PKG);
            return id == 0 ? null : decor.findViewById(id);
        } catch (Throwable t) {
            return null;
        }
    }

    private static boolean isCreateDescription(String cd) {
        String c = cd.toLowerCase(Locale.ROOT);
        return c.contains("create") || c.contains("创建")
                || c.contains("新建");
    }

    /** 点击 View 本身、祖先或直接子层的无障碍描述（Litho 图标常挂子层）。 */
    private static String descriptionOf(View v) {
        CharSequence cd = v.getContentDescription();
        if (cd != null && cd.length() > 0) return cd.toString();
        View cur = v;
        for (int i = 0; i < 4 && cur != null; i++) {
            Object p = cur.getParent();
            cur = p instanceof View ? (View) p : null;
            if (cur != null) {
                cd = cur.getContentDescription();
                if (cd != null && cd.length() > 0) return cd.toString();
            }
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount() && i < 8; i++) {
                View child = g.getChildAt(i);
                if (child == null) continue;
                cd = child.getContentDescription();
                if (cd != null && cd.length() > 0) return cd.toString();
            }
        }
        return null;
    }

    private static boolean hasActionBarAncestor(View v) {
        View cur = v;
        for (int i = 0; i < 10 && cur != null; i++) {
            String e = entryName(cur);
            if (e != null && e.startsWith("action_bar")) return true;
            Object p = cur.getParent();
            cur = p instanceof View ? (View) p : null;
        }
        return false;
    }

    /** 旧口径顶栏区：相对 decor 顶部 110dp 内。只用来圈定加号按钮，
     *  不拿几何猜菜单。 */
    private static boolean inTopZone(View v) {
        try {
            float density = v.getResources().getDisplayMetrics().density;
            int[] loc = new int[2];
            v.getLocationOnScreen(loc);
            int decorTop = 0;
            if (decorRef != null) {
                int[] dloc = new int[2];
                decorRef.getLocationOnScreen(dloc);
                decorTop = dloc[1];
            }
            return loc[1] - decorTop < 110f * density;
        } catch (Throwable t) {
            return false;
        }
    }

    private static boolean isDescendantOf(View v, View ancestor) {
        View cur = v;
        for (int i = 0; i < 40 && cur != null; i++) {
            if (cur == ancestor) return true;
            Object p = cur.getParent();
            cur = p instanceof View ? (View) p : null;
        }
        return false;
    }

    private static String idText(View v) {
        String e = entryName(v);
        return e == null ? "(无id)" : e;
    }

    private static String boundsText(View v) {
        int[] loc = new int[2];
        v.getLocationOnScreen(loc);
        return loc[0] + "," + loc[1] + " " + v.getWidth() + "x" + v.getHeight();
    }

    private static String parentChain(View v) {
        StringBuilder sb = new StringBuilder();
        View cur = v;
        for (int i = 0; i < 6 && cur != null; i++) {
            if (i > 0) sb.append(" <- ");
            String name = cur.getClass().getSimpleName();
            sb.append(name.length() > 0 ? name : cur.getClass().getName());
            String e = entryName(cur);
            if (e != null) sb.append('#').append(e);
            Object p = cur.getParent();
            cur = p instanceof View ? (View) p : null;
        }
        return sb.toString();
    }

    private static String entryName(View v) {
        try {
            int id = v.getId();
            if (id == View.NO_ID) return null;
            return v.getResources().getResourceEntryName(id);
        } catch (Throwable t) {
            return null;
        }
    }

    private static Activity activityOf(Context ctx) {
        Context cur = ctx;
        for (int i = 0; i < 8 && cur != null; i++) {
            if (cur instanceof Activity) return (Activity) cur;
            if (cur instanceof ContextWrapper) {
                cur = ((ContextWrapper) cur).getBaseContext();
            } else {
                return null;
            }
        }
        return null;
    }

    private static String packageOf(Context ctx) {
        Activity act = activityOf(ctx);
        if (act != null) return act.getPackageName();
        return ctx == null ? null : ctx.getPackageName();
    }
}
