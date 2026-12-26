package com.hoverbar.app.apps.instagram;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import com.hoverbar.app.Glass;
import com.hoverbar.app.Hooks;

import java.lang.ref.WeakReference;
import java.lang.reflect.Method;
import java.util.List;

/**
 * Instagram 首页/个人页创建菜单 Dock 全藏，只用精确钩子。
 *
 * 官方包 460.0.0.45.74 已核实：创建菜单本体是
 * UniversalCreationMenuFragment（混淆类 X.0VT1，原始名在静态字段
 * __redex_internal_original_name 里，jadx 核对；不是注解，旧代码
 * 查注解永远查不到，本体钩子一直没挂上，20:14 日志加号钩子
 * 一行没记、首页/我的左上角+进去 Dock 不藏就是这个断点），
 * 装进 com.instagram.igds.components.bottomsheet.BottomSheetFragment
 * 呈现。这里只钩这两个 Fragment 的生命周期：BottomSheetFragment
 * 命中后只认子 Fragment 本身是 UniversalCreationMenuFragment；
 * 辅助钩子只在 X.0VT1 原始名标注核对通过时钩它本身。
 *
 * 已删除整套猜测触发：不钩 View.performClick、不钩触摸分发、
 * 不登记加号按钮、不看点击位置/顶栏区/按钮 id/描述文字、
 * 不扫候选弹层、不认创建行文字、不钩 attach/detach/setVisibility/
 * 返回键。其它界面和其它弹层因此不进加号逻辑，保持原来样子。
 * 首页格0/个人页格4 是原生选中格状态闸门，只决定这个精确菜单
 * 要不要藏 Dock；其它选中格打开同一菜单也不触发。
 *
 * 同帧性：钩子在 Fragment onAttach/onCreate/onCreateView 执行前
 * 先判定，命中就在菜单 View 创建和绘制之前藏 Dock；最晚
 * onViewCreated 后判定。点击到 Fragment 事务执行之间隔多久由
 * Instagram 自己决定，日志记钩子阶段和时刻，真机对账，不假报
 * 点击同帧。关闭恢复认同一 Fragment 的 onPause（关闭开始）做
 * 淡入上移动画，onDestroyView 记菜单消失；点选项进创建页靠
 * 相机容器/新 Activity/原生栏被藏三项实测交接，动画恢复后
 * 900ms 内创建页证据出现会重新全藏并记警告。
 */
final class InstagramPlus {

    private InstagramPlus() {}

    private static final int PHASE_MENU = 0;
    private static final int PHASE_HANDOFF = 1;
    private static final int PHASE_CREATION = 2;
    private static final long HANDOFF_MS = 1500L;

    private static boolean installed;
    private static volatile View barRef;
    private static volatile ViewGroup decorRef;
    private static volatile int selectedRef = -1;
    private static volatile Activity currentActivity;

    private static boolean hidden;
    private static boolean restoring;
    private static int phase = PHASE_MENU;
    private static int generation;
    private static int selectedAtHide = -1;
    private static Activity hideActivity;
    private static boolean baselineBarVisible;
    private static long hideAt;
    private static long closeStartAt;
    private static long restoreStartAt;
    private static long menuGoneAt;
    private static long handoffAt;
    private static String restoreWhy = "";
    private static String evidenceDesc = "";
    private static Class<?> bottomSheetClass;
    private static Class<?> creationMenuClass;
    private static WeakReference<Object> menuFragmentRef;
    private static boolean hookConfirmed;
    private static boolean hookDestroyed = true;
    private static int scheduledGen = -1;
    private static long scheduledAt;
    // 23:42 真机：加号钩子一行没记、只有候选扫描。安装发生在
    // Application 建好前，挂载日志被吞，分不清钩子没挂上还是
    // 菜单没命中。挂载实测先记账，原生栏实测后补发一行真话。
    private static volatile String installReport = "";
    private static final java.util.List<String> HOOKED_METHODS =
            java.util.Collections.synchronizedList(
                    new java.util.ArrayList<String>());

    static synchronized void install(ClassLoader cl) {
        if (installed) return;
        installed = true;
        boolean any = installBottomSheetHook(cl);
        any |= installCreationMenuHook(cl);
        installReport = "Instagram:加号精确钩子挂载实测 BottomSheet类="
                + (bottomSheetClass == null ? "没找到"
                        : bottomSheetClass.getName())
                + " 创建菜单类=" + (creationMenuClass == null ? "没认到"
                        : creationMenuClass.getName()
                        + " 原始名=" + originalNameOf(creationMenuClass))
                + " 已钩=" + HOOKED_METHODS
                + "（菜单开必记命中行，没命中行就是菜单Fragment没建）";
        if (any) {
            InstagramLog.keyOnce("plus-hook-only",
                    "Instagram:加号只用精确钩子已挂上"
                            + "（BottomSheetFragment装UniversalCreationMenuFragment"
                            + "/创建菜单Fragment本身生命周期；不看点击位置和描述，"
                            + "其它界面不触发）");
        } else {
            Glass.warn("Instagram:加号精确钩子没挂上，点+隐藏不生效"
                    + "（不退回点击位置/描述猜测）");
        }
    }

    private static boolean installBottomSheetHook(ClassLoader cl) {
        try {
            bottomSheetClass = cl.loadClass(
                    "com.instagram.igds.components.bottomsheet.BottomSheetFragment");
        } catch (Throwable t) {
            Glass.warn("Instagram:加号钩子BottomSheetFragment类找不到 " + t);
            return false;
        }
        boolean any = hookConstructors(bottomSheetClass, false);
        any |= hookLifecycle(bottomSheetClass, "onAttach",
                new Class<?>[]{Context.class}, true);
        any |= hookLifecycle(bottomSheetClass, "onCreate",
                new Class<?>[]{Bundle.class}, true);
        any |= hookLifecycle(bottomSheetClass, "onCreateView",
                new Class<?>[]{LayoutInflater.class, ViewGroup.class,
                        Bundle.class}, true);
        any |= hookLifecycle(bottomSheetClass, "onViewCreated",
                new Class<?>[]{View.class, Bundle.class}, false);
        any |= hookLifecycle(bottomSheetClass, "onPause",
                new Class<?>[0], false);
        any |= hookLifecycle(bottomSheetClass, "onDestroyView",
                new Class<?>[0], false);
        // 子 Fragment 可能在 onViewCreated 之后才装进来，onResume
        // 再认一次身份（仍是同一精确钩子，不扫页面）。
        any |= hookLifecycle(bottomSheetClass, "onResume",
                new Class<?>[0], false);
        return any;
    }

    /** 原始名实测：读 __redex_internal_original_name 静态字段。 */
    private static String originalNameOf(Class<?> cls) {
        try {
            java.lang.reflect.Field f =
                    cls.getDeclaredField("__redex_internal_original_name");
            f.setAccessible(true);
            Object v = f.get(null);
            return v instanceof String ? (String) v : null;
        } catch (Throwable t) {
            return null;
        }
    }

    private static boolean installCreationMenuHook(ClassLoader cl) {
        try {
            Class<?> aux = cl.loadClass("X.0VT1");
            String orig = originalNameOf(aux);
            if (!"UniversalCreationMenuFragment".equals(orig)) {
                Glass.warn("Instagram:加号创建菜单本体钩子未用"
                        + "（X.0VT1原始名字段实测=" + orig
                        + "，不是UniversalCreationMenuFragment，不冒充）");
                return false;
            }
            creationMenuClass = aux;
            boolean any = hookConstructors(aux, true);
            any |= hookLifecycle(aux, "onAttach",
                    new Class<?>[]{Context.class}, true);
            any |= hookLifecycle(aux, "onCreate",
                    new Class<?>[]{Bundle.class}, true);
            any |= hookLifecycle(aux, "onCreateView",
                    new Class<?>[]{LayoutInflater.class, ViewGroup.class,
                            Bundle.class}, true);
            any |= hookLifecycle(aux, "onViewCreated",
                    new Class<?>[]{View.class, Bundle.class}, false);
            any |= hookLifecycle(aux, "onPause", new Class<?>[0], false);
            any |= hookLifecycle(aux, "onDestroyView",
                    new Class<?>[0], false);
            any |= hookLifecycle(aux, "onResume", new Class<?>[0], false);
            if (any) {
                Glass.log("Instagram:加号创建菜单本体钩子已挂上"
                        + "（X.0VT1原始名=UniversalCreationMenuFragment）");
            }
            return any;
        } catch (Throwable t) {
            Glass.log("Instagram:加号创建菜单本体钩子未用"
                    + "（X.0VT1类找不到或钩不到） " + t);
            return false;
        }
    }

    /**
     * 构造器钩子：Fragment 一建就命中，不等生命周期。23:42 日志
     * 生命周期钩子零命中——菜单本体构造完成就是最准的开菜单
     * 信号，身份只认类本身（原始名已核对），不扫页面不猜位置。
     * BottomSheet 构造时子 Fragment 还没装，靠延后复认子身份。
     */
    private static boolean hookConstructors(Class<?> cls,
                                            boolean creationMenuItself) {
        boolean any = false;
        for (java.lang.reflect.Constructor<?> ctor
                : cls.getDeclaredConstructors()) {
            try {
                ctor.setAccessible(true);
                Hooks.hook(ctor).intercept(chain -> {
                    Object r = chain.proceed(chain.getArgs().toArray());
                    Object self = chain.getThisObject();
                    if (self != null) {
                        try {
                            onMenuStage(self, "构造完成", creationMenuItself);
                        } catch (Throwable ignored) {}
                    }
                    return r;
                });
                HOOKED_METHODS.add(cls.getSimpleName() + ".<init>");
                any = true;
            } catch (Throwable t) {
                Glass.warn("Instagram:加号钩子构造器钩不到 "
                        + cls.getName() + " " + t);
            }
        }
        return any;
    }

    private static boolean hookLifecycle(Class<?> cls, String name,
                                         Class<?>[] params, boolean before) {
        try {
            Method m = cls.getMethod(name, params);
            m.setAccessible(true);
            HOOKED_METHODS.add(cls.getSimpleName() + "." + name
                    + "(声明=" + m.getDeclaringClass().getSimpleName() + ")");
            Hooks.hook(m).intercept(chain -> {
                Object self = chain.getThisObject();
                boolean isBottomSheet = bottomSheetClass != null
                        && self != null && bottomSheetClass.isInstance(self);
                boolean isCreationMenu = self != null
                        && creationMenuClass != null
                        && self.getClass() == creationMenuClass;
                if (before && (isBottomSheet || isCreationMenu)) {
                    try { onMenuStage(self, name, isCreationMenu); }
                    catch (Throwable ignored) {}
                }
                if ("onPause".equals(name) && isMenuFragment(self)) {
                    try { onMenuPause(); } catch (Throwable ignored) {}
                }
                if ("onDestroyView".equals(name) && isMenuFragment(self)) {
                    try { onMenuDestroyView(); } catch (Throwable ignored) {}
                }
                Object r = chain.proceed(chain.getArgs().toArray());
                if (("onViewCreated".equals(name) || "onResume".equals(name))
                        && (isBottomSheet || isCreationMenu)) {
                    try { onMenuStage(self, name, isCreationMenu); }
                    catch (Throwable ignored) {}
                }
                return r;
            });
            return true;
        } catch (Throwable t) {
            Glass.warn("Instagram:加号钩子方法钩不到 " + cls.getName()
                    + "." + name + " " + t);
            return false;
        }
    }

    private static boolean isMenuFragment(Object self) {
        return hookConfirmed && menuFragmentRef != null
                && menuFragmentRef.get() == self;
    }

    private static void onMenuStage(Object fragment, String stage,
                                    boolean creationMenuItself) {
        if (hookConfirmed && menuFragmentRef != null
                && menuFragmentRef.get() != fragment) {
            // 上一个菜单没走完销毁就开了新菜单：旧确认作废，
            // 不许把新菜单的命中吞掉（零命中的一种可能）。
            if (!hidden && ("构造完成".equals(stage)
                    || "onCreate".equals(stage))) {
                hookConfirmed = false;
                hookDestroyed = true;
                menuFragmentRef = null;
            } else {
                return;
            }
        }
        String identity;
        if (creationMenuItself) {
            identity = "创建菜单Fragment本身 X.0VT1原始名="
                    + "UniversalCreationMenuFragment";
        } else {
            identity = childCreationMenuIdentity(fragment);
            if (identity == null) {
                // 子 Fragment 还没装进来：钩子触发的延后复认，
                // 只认子 Fragment 原始名，不扫页面不猜位置。
                // 首页格0/我的格4 都要藏，其它界面不复认不影响。
                if (!hidden && (selectedRef == 0 || selectedRef == 4)) {
                    scheduleChildRecheck(fragment, stage);
                }
                return;
            }
        }
        if (!hidden && selectedRef != 0 && selectedRef != 4) {
            InstagramLog.key("Instagram:创建菜单精确钩子命中但不在首页/个人页"
                    + " 界面=" + interfaceName(selectedRef)
                    + " 选中格=" + selectedRef
                    + " 是否触发隐藏=false（其它界面保持原来样子）"
                    + " 阶段=" + stage + " 身份=" + identity);
            return;
        }
        menuFragmentRef = new WeakReference<>(fragment);
        hookConfirmed = true;
        hookDestroyed = false;
        if (!hidden) {
            startHide(stage, identity);
        } else {
            evidenceDesc = identity;
            InstagramLog.key("Instagram:加号精确钩子确认菜单开着 阶段=" + stage
                    + " 身份=" + identity + " Dock维持全藏");
        }
    }

    private static String childCreationMenuIdentity(Object fragment) {
        return childCreationMenuIdentity(fragment, 0);
    }

    /** 子 Fragment 递归认身份（菜单可能隔一层容器 Fragment）。 */
    private static String childCreationMenuIdentity(Object fragment,
                                                    int depth) {
        if (fragment == null || depth > 3) return null;
        try {
            Method getChild = fragment.getClass()
                    .getMethod("getChildFragmentManager");
            Object fm = getChild.invoke(fragment);
            if (fm == null) return null;
            Object list = fm.getClass().getMethod("getFragments").invoke(fm);
            if (!(list instanceof List)) return null;
            for (Object child : (List<?>) list) {
                if (child == null) continue;
                String cls = child.getClass().getName();
                if ("UniversalCreationMenuFragment".equals(
                        originalNameOf(child.getClass()))) {
                    return "BottomSheet子Fragment原始名="
                            + "UniversalCreationMenuFragment 类=" + cls
                            + " 层深=" + depth;
                }
                String nested = childCreationMenuIdentity(child, depth + 1);
                if (nested != null) return nested;
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private static final java.util.Set<Object> CHILD_RECHECKED =
            java.util.Collections.newSetFromMap(
                    java.util.Collections.synchronizedMap(
                            new java.util.WeakHashMap<Object, Boolean>()));

    /** BottomSheet 钩子触发后子 Fragment 延后复认（16~1000ms，构造阶段子还没装）。 */
    private static void scheduleChildRecheck(final Object fragment,
                                             final String stage) {
        ViewGroup decor = decorRef;
        if (decor == null) return;
        long[] delays = {16L, 60L, 180L, 500L, 1000L};
        for (long d : delays) {
            decor.postDelayed(() -> {
                try {
                    if (hidden) return;
                    if (selectedRef != 0 && selectedRef != 4) return;
                    String identity = childCreationMenuIdentity(fragment);
                    if (identity != null) {
                        onMenuStage(fragment, stage + "+子Fragment复认",
                                false);
                    } else if (d == 1000L && CHILD_RECHECKED.add(fragment)) {
                        InstagramLog.key("Instagram:加号钩子BottomSheet已触发"
                                + "但子Fragment不是创建菜单 界面="
                                + interfaceName(selectedRef)
                                + " 选中格=" + selectedRef
                                + " 子Fragment类=" + childClassNames(fragment)
                                + " 是否触发隐藏=false");
                    }
                } catch (Throwable ignored) {}
            }, d);
        }
    }

    private static String childClassNames(Object fragment) {
        try {
            Method getChild = fragment.getClass()
                    .getMethod("getChildFragmentManager");
            Object fm = getChild.invoke(fragment);
            if (fm == null) return "(无子管理器)";
            Object list = fm.getClass().getMethod("getFragments").invoke(fm);
            if (!(list instanceof List) || ((List<?>) list).isEmpty()) {
                return "(空)";
            }
            StringBuilder sb = new StringBuilder();
            for (Object child : (List<?>) list) {
                if (child == null) continue;
                if (sb.length() > 0) sb.append(",");
                sb.append(child.getClass().getName());
                String orig = originalNameOf(child.getClass());
                if (orig != null) sb.append("(").append(orig).append(")");
            }
            return sb.toString();
        } catch (Throwable t) {
            return "(读不到 " + t + ")";
        }
    }

    private static void startHide(String stage, String identity) {
        View bar = barRef;
        if (bar == null) {
            Glass.warn("Instagram:创建菜单精确钩子命中但Dock栏没登记，藏不了"
                    + " 阶段=" + stage + " 身份=" + identity);
            hookConfirmed = false;
            return;
        }
        hidden = true;
        restoring = false;
        phase = PHASE_MENU;
        generation++;
        hideAt = SystemClock.uptimeMillis();
        selectedAtHide = selectedRef;
        hideActivity = currentActivity != null ? currentActivity
                : activityOf(bar.getContext());
        baselineBarVisible = bar.getVisibility() == View.VISIBLE;
        evidenceDesc = identity;
        closeStartAt = 0L;
        restoreStartAt = 0L;
        menuGoneAt = 0L;
        handoffAt = 0L;
        InstagramHidden.set(bar, InstagramHidden.SOURCE_PLUS, true);
        InstagramLog.key("Instagram:加号精确钩子命中菜单开 Dock全藏"
                + " 界面=" + interfaceName(selectedRef)
                + " 选中格=" + selectedRef
                + " 钩子阶段=" + stage
                + " 隐藏时刻=" + hideAt
                + " 身份=" + identity
                + " 隐藏时机=Fragment生命周期钩子"
                + (stage.equals("onViewCreated")
                        ? "（View已创建，是否赶在首帧绘制前看真机）"
                        : "（菜单View创建/绘制之前）")
                + "，不看点击位置/描述");
    }

    private static void onMenuPause() {
        if (!hidden || restoring || phase != PHASE_MENU) return;
        closeStartAt = SystemClock.uptimeMillis();
        String cev = creationEvidence();
        if (cev != null) {
            InstagramLog.key("Instagram:加号菜单关闭开始但创建页证据已出现"
                    + " 证据=" + cev + " Dock不提前恢复");
            return;
        }
        beginAnimatedRestore("创建菜单Fragment onPause，菜单关闭开始");
    }

    private static void onMenuDestroyView() {
        hookDestroyed = true;
        hookConfirmed = false;
        if (!hidden) return;
        if (restoring) {
            noteMenuGone("创建菜单Fragment onDestroyView");
            return;
        }
        String cev = creationEvidence();
        if (phase == PHASE_MENU && cev != null) {
            phase = PHASE_HANDOFF;
            handoffAt = SystemClock.uptimeMillis();
            evidenceDesc = cev;
            InstagramLog.key("Instagram:加号菜单销毁，创建页交接 证据=" + cev
                    + " Dock继续全藏");
            scheduleCheck(generation, 0L);
        } else if (phase == PHASE_MENU) {
            if (closeStartAt == 0L) closeStartAt = SystemClock.uptimeMillis();
            noteMenuGone("创建菜单Fragment onDestroyView");
            beginAnimatedRestore("普通关菜单，创建菜单Fragment onDestroyView");
        } else {
            scheduleCheck(generation, 0L);
        }
    }

    static void onSelectedChanged(View bar, ViewGroup decor, int selected) {
        if (!installReport.isEmpty()) {
            InstagramLog.keyOnce("plus-install-report", installReport);
        }
        barRef = bar;
        decorRef = decor;
        selectedRef = selected;
        Activity act = activityOf(decor != null ? decor.getContext() : null);
        if (act != null) currentActivity = act;
        InstagramHidden.reapply(bar);
        if (!hidden) return;
        if (act != null && hideActivity != null && act != hideActivity) {
            Glass.log("Instagram:加号后新Activity出现 类=" + act.getClass().getName()
                    + " 阶段=" + phaseName() + " Dock继续全藏等创建页对账");
            scheduleCheck(generation, 120L);
            return;
        }
        if (phase == PHASE_MENU && selected != selectedAtHide
                && hookDestroyed) {
            restoreNow("切tab到格" + selected + "且菜单已销毁");
        } else {
            scheduleCheck(generation, 300L);
        }
    }

    static void restoreAll() {
        if (hidden) restoreNow("Dock拆除");
        else InstagramHidden.set(barRef, InstagramHidden.SOURCE_PLUS, false);
        hookConfirmed = false;
        hookDestroyed = true;
        menuFragmentRef = null;
    }

    private static void scheduleCheck(final int gen, long delayMs) {
        ViewGroup decor = decorRef;
        if (decor == null) return;
        long now = SystemClock.uptimeMillis();
        synchronized (InstagramPlus.class) {
            if (scheduledGen == gen && scheduledAt > now
                    && scheduledAt <= now + delayMs) return;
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
        if (restoring) {
            String cev = creationEvidence();
            if (cev != null && hookDestroyed) {
                restoring = false;
                phase = PHASE_CREATION;
                evidenceDesc = cev;
                InstagramHidden.set(barRef, InstagramHidden.SOURCE_PLUS, true);
                Glass.warn("Instagram:加号动画恢复中创建页证据出现，Dock重新全藏"
                        + " 证据=" + cev + "（点选项进创建页，恢复动画已开始过）");
                scheduleCheck(gen, 120L);
                return;
            }
            if (hookDestroyed) noteMenuGone("复查菜单Fragment已销毁");
            return;
        }
        if (phase == PHASE_HANDOFF) {
            String cev = creationEvidence();
            if (cev != null) {
                phase = PHASE_CREATION;
                evidenceDesc = cev;
                Glass.log("Instagram:加号交接创建页证据=" + cev
                        + " Dock继续全藏");
                scheduleCheck(gen, 120L);
                return;
            }
            if (SystemClock.uptimeMillis() - handoffAt >= HANDOFF_MS) {
                restoreNow("交接宽限内没实测到创建页证据");
                return;
            }
            scheduleCheck(gen, 100L);
            return;
        }
        if (phase == PHASE_CREATION) {
            String cev = creationEvidence();
            if (cev != null) {
                if (!cev.equals(evidenceDesc)) {
                    evidenceDesc = cev;
                    Glass.log("Instagram:创建页证据=" + cev + " Dock继续全藏");
                }
                scheduleCheck(gen, 120L);
            } else if (nativeBarVisible() && !cameraHasContent()) {
                restoreNow("创建页证据消失且原生栏恢复显示、相机容器清空");
            } else {
                scheduleCheck(gen, 120L);
            }
        }
    }

    private static String creationEvidence() {
        if (cameraHasContent()) return "bottom_sheet_camera_container有内容";
        // 选选项进创建页实测容器（20:14 日志：gallery_picker_view /
        // quick_capture_root_container 显示中）。只在菜单已藏后的
        // 交接对账里认，不当加号触发判据，其它界面+不受影响。
        String[] creationIds = {"gallery_picker_view",
                "quick_capture_root_container",
                "bottom_sheet_camera_container"};
        for (String id : creationIds) {
            View v = findByIdName(id);
            if (v != null && v.isShown() && v.getWidth() > 0
                    && v.getHeight() > 0
                    && (!(v instanceof ViewGroup)
                            || ((ViewGroup) v).getChildCount() > 0)) {
                return "创建页容器显示中 id=" + id;
            }
        }
        Activity cur = currentActivity;
        if (cur != null && hideActivity != null && cur != hideActivity) {
            return "新Activity=" + cur.getClass().getName();
        }
        if (baselineBarVisible && !nativeBarVisible()) {
            return "原生栏已被宿主藏掉";
        }
        return null;
    }

    private static void beginAnimatedRestore(String why) {
        if (!hidden || restoring) return;
        restoring = true;
        restoreWhy = why;
        restoreStartAt = SystemClock.uptimeMillis();
        if (closeStartAt == 0L) closeStartAt = restoreStartAt;
        float density = barRef == null ? 3f
                : barRef.getResources().getDisplayMetrics().density;
        InstagramHidden.restorePlusAnimated(barRef, 300L, 28f * density);
        InstagramLog.key("Instagram:加号菜单关闭开始 Dock动画恢复开始 原因=" + why
                + " 关闭开始时刻=" + closeStartAt
                + " Dock恢复开始时刻=" + restoreStartAt
                + " 关闭到恢复开始延迟=" + (restoreStartAt - closeStartAt) + "ms"
                + " 动画=淡入+从下方28dp上移300ms");
        final int gen = generation;
        ViewGroup decor = decorRef;
        if (decor != null) {
            decor.postDelayed(() -> check(gen), 60L);
            decor.postDelayed(() -> check(gen), 180L);
            decor.postDelayed(() -> check(gen), 300L);
            decor.postDelayed(() -> finishAnimatedRestore(gen), 320L);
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
                + (restoreStartAt > 0
                        ? (menuGoneAt - restoreStartAt) + "ms" : "未开始"));
    }

    private static void finishAnimatedRestore(int gen) {
        if (!restoring || gen != generation) return;
        long now = SystemClock.uptimeMillis();
        if (menuGoneAt == 0L && hookDestroyed) {
            noteMenuGone("动画结束复查菜单Fragment已销毁");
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
            Glass.warn("Instagram:加号动画恢复后900ms菜单Fragment还没销毁，"
                    + "Dock重新全藏防误露 原因=" + restoreWhy);
            closeStartAt = 0L;
            restoreStartAt = 0L;
            return;
        }
        String cev = creationEvidence();
        if (cev != null) {
            restoring = false;
            phase = PHASE_CREATION;
            evidenceDesc = cev;
            InstagramHidden.set(barRef, InstagramHidden.SOURCE_PLUS, true);
            Glass.warn("Instagram:加号动画恢复完成时创建页证据出现，Dock重新全藏"
                    + " 证据=" + cev);
            scheduleCheck(gen, 120L);
            return;
        }
        hidden = false;
        restoring = false;
        phase = PHASE_MENU;
        generation++;
        InstagramLog.key("Instagram:加号菜单关闭 Dock恢复完成 原因=" + restoreWhy
                + " 关闭开始时刻=" + closeStartAt
                + " Dock恢复开始时刻=" + restoreStartAt
                + " 菜单消失时刻=" + menuGoneAt
                + " 恢复完成时刻=" + now
                + " 全藏时长=" + (restoreStartAt - hideAt) + "ms");
        closeStartAt = 0L;
        restoreStartAt = 0L;
        menuGoneAt = 0L;
        hideAt = 0L;
    }

    private static void restoreNow(String why) {
        if (restoring) {
            noteMenuGone(why);
            return;
        }
        long now = SystemClock.uptimeMillis();
        hidden = false;
        phase = PHASE_MENU;
        generation++;
        InstagramHidden.set(barRef, InstagramHidden.SOURCE_PLUS, false);
        InstagramLog.key("Instagram:加号Dock恢复打开前状态 原因=" + why
                + " 隐藏时刻=" + hideAt + " 恢复时刻=" + now
                + " 全藏时长=" + (now - hideAt) + "ms");
        closeStartAt = 0L;
        restoreStartAt = 0L;
        menuGoneAt = 0L;
        hideAt = 0L;
    }

    private static String phaseName() {
        return phase == PHASE_HANDOFF ? "交接宽限"
                : phase == PHASE_CREATION ? "创建页" : "菜单";
    }

    private static String interfaceName(int selected) {
        if (selected == 0) return "首页";
        if (selected == 4) return "个人页";
        if (selected == 1) return "Reels";
        return "其它界面格" + selected;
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
}
