package com.hoverbar.app.apps.muse;

import com.hoverbar.app.Evidence;
import com.hoverbar.app.Glass;
import com.hoverbar.app.Hooks;

import java.lang.reflect.Method;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Muse（com.facebook.aura）底栏钩子 —— 精确钩 composable，不遍历视图树。
 *
 * 拆官方包 21.0.0.28.138 核对（jadx）：
 *   · X/1Fu.A05 是**整条**固定底栏（testTag=hatch-fixed-nav-bar），不是单格：
 *     参数 = (Composer, Modifier, 选中key, 全局Function0, 全局Function0, FFF, II)。
 *     旧版把 args[3] 当每格点击回调记——那是全局回调，点哪格都不切页（真机实证）。
 *   · X/1Fu.A03 才是单格：(Composer, Modifier, C0OE, 导航X/15o, tab枚举X/1DA,
 *     角标, 长按Function0, Function0, Function0, alpha, II, selected)。
 *     原生点击 = C0OE.Anw(26) 后调 X/1Fu.A07(导航, tab, fn, fn2, selected, false)。
 *   · X/1Fu.A04 是 space 格；X/2UG.A03(Modifier, Shape, 颜色) 是 pill 背景 modifier。
 *   · X/10V pill 宿主 lambda 捕获 pillVisible(3)/sidePanelController(4)/
 *     parkedOffsetPx(5)/sidePanelHidesPill(10)/isSidePanelShowing(11)；
 *     侧栏打开时原生 pill 不是消失，是随 X/1Je.A00() 的偏移量右移
 *     （X/10W offset lambda：pillVisible 时 x=controller.A00()）。
 *
 * 做法：整条栏照常 compose（拿每格真回调/选中），只压掉单格绘制与 pill 背景
 * （IN_BAR 期间），玻璃 Dock 接替显示；点 Dock 调原生 A07 切页。
 * 侧栏：钩 X/1Je.A00() 读原生右移量，Dock 同步右移，不消失。
 */
public final class MuseBarHook {

    private MuseBarHook() {}

    private static final String CLS_BAR = "X.1Fu";
    private static final String CLS_BAR_HOST = "X.19G";
    private static final String CLS_PILL_LAMBDA = "X.10V";
    private static final String CLS_BG = "X.2UG";
    private static final String CLS_PANEL = "X.1Je";
    private static final String KEY_PARAM = "AuraTabRootNavKey";

    private static final AtomicInteger BAR_HITS = new AtomicInteger();
    private static final AtomicInteger CELL_HITS = new AtomicInteger();
    private static final AtomicInteger BG_STRIPPED = new AtomicInteger();

    /** 正在 compose 整条底栏（同线程同步嵌套）：只在这期间压格子/背景。 */
    private static final ThreadLocal<Integer> IN_BAR = new ThreadLocal<Integer>();

    private static volatile boolean installed = false;
    private static volatile int hooked = 0;
    private static volatile long lastBarHitAt = 0L;
    private static volatile String lastKeyClass = "";

    static int bgStripped() { return BG_STRIPPED.get(); }
    static int cellHits() { return CELL_HITS.get(); }

    private static boolean inBar() {
        Integer d = IN_BAR.get();
        return d != null && d.intValue() > 0;
    }

    public static synchronized int install(ClassLoader cl) {
        if (installed) return hooked;
        installed = true;
        int n = 0;
        n += hookBar(cl);
        n += hookCells(cl);
        n += hookBackground(cl);
        n += hookPanelOffset(cl);
        hookPillVisibility(cl);
        hooked = n;
        Glass.log("Muse:底栏钩子 挂上 " + n + "/4（整条栏/单格/背景/侧栏偏移）");
        if (n == 0) {
            Glass.warnOnce("muse-bar-hook-miss",
                    "Muse:底栏钩子 挂上 0/4 锚点类没找到（版本可能变了） 包=" + MuseAssets.PKG);
            Evidence.fail("认栏", 0L, "钩子", "锚点类没找到 " + CLS_BAR);
        }
        return n;
    }

    public static boolean installed() { return installed && hooked > 0; }

    public static long sinceLastBarMs() {
        long t = lastBarHitAt;
        if (t == 0L) return Long.MAX_VALUE;
        return android.os.SystemClock.uptimeMillis() - t;
    }

    public static String lastKeyClass() { return lastKeyClass; }

    /** 整条栏 A05：照常 compose，只标记 IN_BAR 并记选中 key。 */
    private static int hookBar(ClassLoader cl) {
        try {
            Class<?> c = Class.forName(CLS_BAR, false, cl);
            Method target = null;
            for (Method m : c.getDeclaredMethods()) {
                if (m.getParameterCount() == 10 && m.toString().contains(KEY_PARAM)) {
                    target = m;
                    break;
                }
            }
            if (target == null) {
                Glass.warnOnce("muse-bar-nomethod", "Muse:整条栏钩子 找不到10参带key方法 类=" + CLS_BAR);
                return 0;
            }
            target.setAccessible(true);
            Hooks.hook(target).intercept(chain -> {
                Object[] args = chain.getArgs().toArray();
                try {
                    int hit = BAR_HITS.incrementAndGet();
                    lastBarHitAt = android.os.SystemClock.uptimeMillis();
                    if (args != null && args.length > 2 && args[2] != null) {
                        lastKeyClass = args[2].getClass().getName();
                        MuseDockController.noteHostKey(args[2]);
                    }
                    if (hit == 1) {
                        Glass.log("Muse:底栏探针 整条栏命中#1 key=" + lastKeyClass);
                        Evidence.ok("认栏", 0L, "钩子/" + CLS_BAR + ".A05", "整条栏 " + lastKeyClass);
                    }
                } catch (Throwable ignored) {
                }
                Integer d = IN_BAR.get();
                IN_BAR.set(Integer.valueOf(d == null ? 1 : d.intValue() + 1));
                try {
                    return chain.proceed(args);
                } finally {
                    int nd = IN_BAR.get().intValue() - 1;
                    if (nd <= 0) IN_BAR.remove(); else IN_BAR.set(Integer.valueOf(nd));
                }
            });
            return 1;
        } catch (Throwable t) {
            Glass.warnOnce("muse-bar-fail", "Muse:整条栏钩子 挂不上 类=" + CLS_BAR + " " + t);
            return 0;
        }
    }

    /** 单格 A03（13参，tab枚举在下标4）+ space格 A04（19参）：栏内压绘制，记真回调。 */
    private static int hookCells(ClassLoader cl) {
        int n = 0;
        try {
            Class<?> c = Class.forName(CLS_BAR, false, cl);
            for (Method m : c.getDeclaredMethods()) {
                final int pc = m.getParameterCount();
                if (pc == 13 && m.getParameterTypes()[4].getName().equals("X.1DA")) {
                    m.setAccessible(true);
                    Hooks.hook(m).intercept(chain -> {
                        Object[] args = chain.getArgs().toArray();
                        if (inBar() && MuseDockController.suppressNative()) {
                            try {
                                CELL_HITS.incrementAndGet();
                                MuseDockController.noteCell(args);
                            } catch (Throwable ignored) {
                            }
                            return null;
                        }
                        return chain.proceed(args);
                    });
                    n++;
                } else if (pc == 19) {
                    m.setAccessible(true);
                    Hooks.hook(m).intercept(chain -> {
                        Object[] args = chain.getArgs().toArray();
                        if (inBar() && MuseDockController.suppressNative()) {
                            Glass.warnOnce("muse-space-cell",
                                    "Muse:底栏有space格（不在5格Dock里）已压绘制");
                            return null;
                        }
                        return chain.proceed(args);
                    });
                    n++;
                }
            }
            if (n == 0) {
                Glass.warnOnce("muse-cell-nomethod", "Muse:单格钩子 找不到A03/A04 类=" + CLS_BAR);
            }
        } catch (Throwable t) {
            Glass.warnOnce("muse-cell-fail", "Muse:单格钩子 挂不上 类=" + CLS_BAR + " " + t);
        }
        return n > 0 ? 1 : 0;
    }

    /** pill 背景 modifier X/2UG.A03(Modifier,Shape,long)：栏内剥掉，底色不画。 */
    private static int hookBackground(ClassLoader cl) {
        try {
            Class<?> c = Class.forName(CLS_BG, false, cl);
            Method target = null;
            for (Method m : c.getDeclaredMethods()) {
                Class<?>[] pt = m.getParameterTypes();
                if (pt.length == 3 && pt[2] == long.class) {
                    target = m;
                    break;
                }
            }
            if (target == null) {
                Glass.warnOnce("muse-bg-nomethod", "Muse:背景钩子 找不到A03 类=" + CLS_BG + " pill底色可能还在");
                return 0;
            }
            target.setAccessible(true);
            Hooks.hook(target).intercept(chain -> {
                Object[] args = chain.getArgs().toArray();
                if (inBar() && MuseDockController.suppressNative()) {
                    if (BG_STRIPPED.incrementAndGet() == 1) {
                        Glass.log("Muse:pill背景已剥（底色不画）");
                    }
                    return args[0];
                }
                return chain.proceed(args);
            });
            return 1;
        } catch (Throwable t) {
            Glass.warnOnce("muse-bg-fail", "Muse:背景钩子 挂不上 类=" + CLS_BG + " " + t + " pill底色可能还在");
            return 0;
        }
    }

    /** 侧栏控制器 X/1Je.A00()：原生 pill 右移量（px），Dock 同步右移。 */
    private static int hookPanelOffset(ClassLoader cl) {
        try {
            Class<?> c = Class.forName(CLS_PANEL, false, cl);
            Method target = null;
            for (Method m : c.getDeclaredMethods()) {
                if (m.getParameterCount() == 0 && m.getReturnType() == float.class) {
                    target = m;
                    break;
                }
            }
            if (target == null) {
                Glass.warnOnce("muse-panel-nomethod", "Muse:侧栏偏移钩子 找不到A00 类=" + CLS_PANEL);
                return 0;
            }
            target.setAccessible(true);
            Hooks.hook(target).intercept(chain -> {
                Object r = chain.proceed(chain.getArgs().toArray());
                try {
                    if (r instanceof Number) {
                        MuseDockController.notePanelOffset(((Number) r).floatValue());
                    }
                } catch (Throwable ignored) {
                }
                return r;
            });
            return 1;
        } catch (Throwable t) {
            Glass.warnOnce("muse-panel-fail", "Muse:侧栏偏移钩子 挂不上 类=" + CLS_PANEL + " " + t);
            return 0;
        }
    }

    /** pill 宿主 lambda 构造器：pillVisible 决定显隐；侧栏只右移不消失。 */
    private static void hookPillVisibility(ClassLoader cl) {
        try {
            Class<?> c = Class.forName(CLS_PILL_LAMBDA, false, cl);
            java.lang.reflect.Constructor<?> target = null;
            for (java.lang.reflect.Constructor<?> ctor : c.getDeclaredConstructors()) {
                Class<?>[] pt = ctor.getParameterTypes();
                if (pt.length == 17 && pt[3] == boolean.class
                        && pt[10] == boolean.class && pt[11] == boolean.class) {
                    target = ctor;
                    break;
                }
            }
            if (target == null) {
                Glass.warnOnce("muse-pill-ctor",
                        "Muse:pill显隐钩子 构造签名对不上 类=" + CLS_PILL_LAMBDA);
                return;
            }
            target.setAccessible(true);
            Hooks.hook(target).intercept(chain -> {
                try {
                    Object[] args = chain.getArgs().toArray();
                    boolean pillVisible = Boolean.TRUE.equals(args[3]);
                    boolean hidesPill = Boolean.TRUE.equals(args[10]);
                    boolean panelShowing = Boolean.TRUE.equals(args[11]);
                    MuseDockController.noteNativeVisible(pillVisible,
                            "pillVisible=" + pillVisible + " 侧栏=" + panelShowing
                                    + " 侧栏藏pill=" + hidesPill + "（侧栏只右移不藏）");
                } catch (Throwable ignored) {
                }
                return chain.proceed(chain.getArgs().toArray());
            });
            Glass.log("Muse:pill显隐钩子 已挂 类=" + CLS_PILL_LAMBDA);
        } catch (Throwable t) {
            Glass.warnOnce("muse-pill-hook",
                    "Muse:pill显隐钩子 挂不上 类=" + CLS_PILL_LAMBDA + " " + t);
        }
    }
}
