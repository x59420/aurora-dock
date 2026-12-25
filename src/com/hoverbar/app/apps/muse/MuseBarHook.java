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
    private static final AtomicInteger HOST_BG_STRIPPED = new AtomicInteger();
    private static final AtomicInteger BRUSH_STRIPPED = new AtomicInteger();
    private static final AtomicInteger COMPOSER_GLASS = new AtomicInteger();

    /** 正在 compose 整条底栏（同线程同步嵌套）：只在这期间压格子/背景。 */
    private static final ThreadLocal<Integer> IN_BAR = new ThreadLocal<Integer>();

    /**
     * 正在 compose pill 宿主（X/19G.A00 / X/10V.invoke，栏外一层）：
     * 底色不只 pill 自己那块，宿主容器/渐变带也在这一层画（真机：pill
     * 背景剥了底色还在），所以宿主期间的背景一并剥。
     */
    private static final ThreadLocal<Integer> IN_HOST = new ThreadLocal<Integer>();

    /** 正在 compose 对话框容器（X/1Go.A01）：期间背景改半透明玻璃，不剥。 */
    private static final ThreadLocal<Integer> IN_COMPOSER = new ThreadLocal<Integer>();

    private static void enter(ThreadLocal<Integer> tl) {
        Integer d = tl.get();
        tl.set(Integer.valueOf(d == null ? 1 : d.intValue() + 1));
    }

    private static void exit(ThreadLocal<Integer> tl) {
        Integer d = tl.get();
        if (d == null || d.intValue() <= 1) tl.remove();
        else tl.set(Integer.valueOf(d.intValue() - 1));
    }

    private static boolean inScope(ThreadLocal<Integer> tl) {
        Integer d = tl.get();
        return d != null && d.intValue() > 0;
    }

    /** 栏内格子顺序（同线程同步 compose）：格号认顺序，自定义 tab/space 不错位。 */
    private static final ThreadLocal<Integer> CELL_POS = new ThreadLocal<Integer>();

    private static int claimPos() {
        Integer p = CELL_POS.get();
        int pos = p == null ? 0 : p.intValue();
        CELL_POS.set(Integer.valueOf(pos + 1));
        return pos;
    }

    private static volatile boolean installed = false;
    private static volatile int hooked = 0;
    private static volatile long lastBarHitAt = 0L;
    private static volatile String lastKeyClass = "";

    static int bgStripped() { return BG_STRIPPED.get(); }
    static int hostBgStripped() { return HOST_BG_STRIPPED.get(); }
    static int brushStripped() { return BRUSH_STRIPPED.get(); }
    static int composerGlass() { return COMPOSER_GLASS.get(); }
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
        hookHostScope(cl);
        hookComposerScope(cl);
        hookComposerRaise(cl);
        hookNavColor();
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
                Integer prevPos = CELL_POS.get();
                CELL_POS.set(Integer.valueOf(0));
                try {
                    return chain.proceed(args);
                } finally {
                    int nd = IN_BAR.get().intValue() - 1;
                    if (nd <= 0) IN_BAR.remove(); else IN_BAR.set(Integer.valueOf(nd));
                    if (prevPos == null) CELL_POS.remove(); else CELL_POS.set(prevPos);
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
                                MuseDockController.noteCell(args, claimPos());
                            } catch (Throwable ignored) {
                            }
                            return null;
                        }
                        return chain.proceed(args);
                    });
                    n++;
                } else if (pc == 19) {
                    m.setAccessible(true);
                    final ClassLoader fcl = cl;
                    Hooks.hook(m).intercept(chain -> {
                        Object[] args = chain.getArgs().toArray();
                        if (inBar() && MuseDockController.suppressNative()) {
                            try {
                                MuseDockController.noteSpaceCell(args, claimPos(), fcl);
                            } catch (Throwable ignored) {
                            }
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

    /**
     * 背景 modifier：X/2UG.A03(Modifier,Shape,long) 纯色背景 +
     * X/2UG.A02(Modifier,Brush,Shape) 渐变背景。
     * 栏内/宿主期间剥掉（底色不画）；对话框期间纯色改半透明（玻璃，形状不变）。
     * 认方法必须带名字+首参 Modifier：同类 A00(Composer,Modifier,long)
     * 第三参也是 long，只按参数个数认会钩错。
     */
    private static int hookBackground(ClassLoader cl) {
        try {
            Class<?> c = Class.forName(CLS_BG, false, cl);
            int n = 0;
            for (Method m : c.getDeclaredMethods()) {
                Class<?>[] pt = m.getParameterTypes();
                if (pt.length != 3 || !pt[0].getName().equals("X.3du")) continue;
                if ("A03".equals(m.getName()) && pt[2] == long.class) {
                    m.setAccessible(true);
                    Hooks.hook(m).intercept(chain -> {
                        Object[] args = chain.getArgs().toArray();
                        if (MuseDockController.suppressNative()) {
                            if (inBar()) {
                                if (BG_STRIPPED.incrementAndGet() == 1) {
                                    Glass.log("Muse:pill背景已剥（底色不画）");
                                }
                                return args[0];
                            }
                            if (inScope(IN_HOST)) {
                                if (HOST_BG_STRIPPED.incrementAndGet() == 1) {
                                    Glass.log("Muse:宿主容器背景已剥（底色不画）");
                                }
                                return args[0];
                            }
                            if (inScope(IN_COMPOSER) && args[2] instanceof Long) {
                                long glass = glassAlpha(((Long) args[2]).longValue());
                                if (glass != ((Long) args[2]).longValue()) {
                                    if (COMPOSER_GLASS.incrementAndGet() == 1) {
                                        Glass.log("Muse:对话框背景改半透明玻璃（形状不变）");
                                    }
                                    args[2] = Long.valueOf(glass);
                                }
                            }
                        }
                        return chain.proceed(args);
                    });
                    n++;
                } else if ("A02".equals(m.getName())) {
                    m.setAccessible(true);
                    Hooks.hook(m).intercept(chain -> {
                        Object[] args = chain.getArgs().toArray();
                        if (MuseDockController.suppressNative()
                                && (inBar() || inScope(IN_HOST))) {
                            if (BRUSH_STRIPPED.incrementAndGet() == 1) {
                                Glass.log("Muse:渐变背景已剥（底色不画）");
                            }
                            return args[0];
                        }
                        return chain.proceed(args);
                    });
                    n++;
                }
            }
            if (n == 0) {
                Glass.warnOnce("muse-bg-nomethod", "Muse:背景钩子 找不到A03/A02 类=" + CLS_BG + " pill底色可能还在");
            }
            return n > 0 ? 1 : 0;
        } catch (Throwable t) {
            Glass.warnOnce("muse-bg-fail", "Muse:背景钩子 挂不上 类=" + CLS_BG + " " + t + " pill底色可能还在");
            return 0;
        }
    }

    /**
     * Compose Color(long)：sRGB 打包时低 6 位是色域 id=0，ARGB 在高 32 位，
     * alpha 是最高字节。只改 sRGB 打包色，非 sRGB 原样放行不乱改。
     */
    private static long glassAlpha(long color) {
        if ((color & 0x3FL) != 0L) return color;
        long alpha = (color >>> 56) & 0xFFL;
        if (alpha == 0L) return color;
        long glass = Math.max(1L, alpha * 2L / 5L);
        return (color & 0x00FFFFFFFFFFFFFFL) | (glass << 56);
    }

    /** pill 宿主两层（X/19G.A00 + X/10V.invoke）compose 期间标记，背景剥除范围。 */
    private static void hookHostScope(ClassLoader cl) {
        try {
            Class<?> host = Class.forName(CLS_BAR_HOST, false, cl);
            for (Method m : host.getDeclaredMethods()) {
                if (m.getParameterCount() == 7
                        && m.toString().contains(KEY_PARAM)) {
                    m.setAccessible(true);
                    Hooks.hook(m).intercept(chain -> {
                        enter(IN_HOST);
                        try {
                            return chain.proceed(chain.getArgs().toArray());
                        } finally {
                            exit(IN_HOST);
                        }
                    });
                    Glass.log("Muse:宿主背景剥除范围 已挂 类=" + CLS_BAR_HOST);
                    break;
                }
            }
        } catch (Throwable t) {
            Glass.warnOnce("muse-host-scope", "Muse:宿主背景剥除范围 挂不上 " + t + " 底色可能还在");
        }
        try {
            Class<?> lambda = Class.forName(CLS_PILL_LAMBDA, false, cl);
            for (Method m : lambda.getDeclaredMethods()) {
                if ("invoke".equals(m.getName()) && m.getParameterCount() == 3) {
                    m.setAccessible(true);
                    Hooks.hook(m).intercept(chain -> {
                        enter(IN_HOST);
                        try {
                            return chain.proceed(chain.getArgs().toArray());
                        } finally {
                            exit(IN_HOST);
                        }
                    });
                    break;
                }
            }
        } catch (Throwable t) {
            Glass.warnOnce("muse-pill-scope", "Muse:pill背景剥除范围 挂不上 " + t);
        }
    }

    /** 对话框容器 X/1Go.A01（13参）compose 期间标记，背景改玻璃范围。 */
    private static void hookComposerScope(ClassLoader cl) {
        try {
            Class<?> c = Class.forName("X.1Go", false, cl);
            for (Method m : c.getDeclaredMethods()) {
                if ("A01".equals(m.getName()) && m.getParameterCount() == 13) {
                    m.setAccessible(true);
                    Hooks.hook(m).intercept(chain -> {
                        enter(IN_COMPOSER);
                        try {
                            return chain.proceed(chain.getArgs().toArray());
                        } finally {
                            exit(IN_COMPOSER);
                        }
                    });
                    Glass.log("Muse:对话框玻璃范围 已挂 类=X.1Go");
                    return;
                }
            }
            Glass.warnOnce("muse-composer-scope-nomethod",
                    "Muse:对话框玻璃范围 找不到A01 类=X.1Go 对话框可能没玻璃");
        } catch (Throwable t) {
            Glass.warnOnce("muse-composer-scope", "Muse:对话框玻璃范围 挂不上 " + t);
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

    /**
     * 对话框（输入框）抬高 4dp，形状不变：钩 testTag modifier
     * X/3xz.A00(Modifier, "hatch-message-input")，在输入框 modifier 链尾
     * 追加原生 offset(0, -4dp)（X/3SE.A01）。只移位，不改尺寸/圆角/玻璃。
     */
    private static void hookComposerRaise(final ClassLoader cl) {
        try {
            Class<?> c = Class.forName("X.3xz", false, cl);
            Method target = null;
            for (Method m : c.getDeclaredMethods()) {
                Class<?>[] pt = m.getParameterTypes();
                if (pt.length == 2 && pt[1] == String.class
                        && pt[0].getName().equals("X.3du")) {
                    target = m;
                    break;
                }
            }
            if (target == null) {
                Glass.warnOnce("muse-composer-nomethod",
                        "Muse:对话框抬高钩子 找不到testTag方法 类=X.3xz");
                return;
            }
            target.setAccessible(true);
            Hooks.hook(target).intercept(chain -> {
                Object[] args = chain.getArgs().toArray();
                Object r = chain.proceed(args);
                try {
                    if ("hatch-message-input".equals(args[1])
                            && MuseDockController.suppressNative() && r != null) {
                        Class<?> offset = Class.forName("X.3SE", false, cl);
                        Method a01 = null;
                        for (Method m : offset.getDeclaredMethods()) {
                            Class<?>[] pt = m.getParameterTypes();
                            if (pt.length == 3 && pt[0].getName().equals("X.3du")
                                    && pt[1] == float.class && pt[2] == float.class
                                    && "A01".equals(m.getName())) {
                                a01 = m;
                                break;
                            }
                        }
                        if (a01 != null) {
                            a01.setAccessible(true);
                            // offset 必须放链最外层：放链尾只抬输入框里面的文字，
                            // 框体背景不动（真机：对话框没抬高、中间消息抬高了）。
                            Object raised = null;
                            try {
                                Class<?> mod = Class.forName("X.3du", false, cl);
                                Object empty = mod.getField("A00").get(null);
                                Object off = a01.invoke(null, empty, 0f, -4f);
                                Method then = mod.getMethod("B0u", mod);
                                then.setAccessible(true);
                                raised = then.invoke(off, r);
                            } catch (Throwable ignored) {
                                raised = null;
                            }
                            if (raised == null) raised = a01.invoke(null, r, 0f, -4f);
                            if (raised != null) {
                                Glass.warnOnce("muse-composer-raised", "Muse:对话框已抬高4dp（offset最外层，整框抬，形状不变）");
                                return raised;
                            }
                        } else {
                            Glass.warnOnce("muse-composer-offset",
                                    "Muse:对话框抬高 找不到offset方法 类=X.3SE");
                        }
                    }
                } catch (Throwable t) {
                    Glass.warnOnce("muse-composer-raise", "Muse:对话框抬高失败 " + t);
                }
                return r;
            });
            Glass.log("Muse:对话框抬高钩子 已挂 类=X.3xz");
        } catch (Throwable t) {
            Glass.warnOnce("muse-composer-hook", "Muse:对话框抬高钩子 挂不上 " + t);
        }
    }

    /** 系统导航栏底色：宿主写回不透明色直接改透明（Dock 接管期间）。 */
    private static void hookNavColor() {
        try {
            Hooks.hook(Hooks.method(android.view.Window.class,
                    "setNavigationBarColor", int.class)).intercept(chain -> {
                Object[] args = chain.getArgs().toArray();
                if (MuseDockController.suppressNative() && MuseDockController.live()
                        && args.length > 0 && args[0] instanceof Integer
                        && ((Integer) args[0]).intValue() != android.graphics.Color.TRANSPARENT) {
                    args[0] = Integer.valueOf(android.graphics.Color.TRANSPARENT);
                }
                return chain.proceed(args);
            });
            Glass.log("Muse:导航栏底色拦截 已挂");
        } catch (Throwable t) {
            Glass.warnOnce("muse-nav-hook", "Muse:导航栏底色拦截 挂不上 " + t);
        }
    }
}
