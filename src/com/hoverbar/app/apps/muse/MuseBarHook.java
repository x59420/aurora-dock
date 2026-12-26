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
    private static final AtomicInteger COMPOSER_BG80 = new AtomicInteger();
    private static final AtomicInteger HOST_CHAIN_STRIPPED = new AtomicInteger();
    private static final AtomicInteger COMPOSER_RAISED = new AtomicInteger();
    private static final AtomicInteger BG_IDENTIFIED = new AtomicInteger();
    private static final AtomicInteger BOTTOM_BASE_PRESSED = new AtomicInteger();
    private static final AtomicInteger BOTTOM_BASE_WRITEBACKS = new AtomicInteger();
    private static final java.util.Set<String> BOTTOM_BASE_SEEN =
            java.util.Collections.synchronizedSet(new java.util.HashSet<String>());
    private static final java.util.Set<String> BG_SEEN =
            java.util.Collections.synchronizedSet(new java.util.HashSet<String>());

    /**
     * 底色日志识别（用户定：实在不行弄个日志识别）：范围外每种背景
     * （路径+颜色+调用方）只记一行，日志直接指出底色是哪条路径、
     * 哪个类画的，不再靠猜范围。最多记 40 种，防刷屏。
     */
    private static String callerDesc() {
        StringBuilder caller = new StringBuilder();
        int shown = 0;
        for (StackTraceElement e : new Throwable().getStackTrace()) {
            String cn = e.getClassName();
            if (!cn.startsWith("X.") && !cn.startsWith("X/")) continue;
            if (caller.length() > 0) caller.append(" <- ");
            caller.append(cn).append('.').append(e.getMethodName());
            if (++shown >= 4) break;
        }
        return caller.length() == 0 ? "无X帧" : caller.toString();
    }

    private static void identifyBg(String path, String colorDesc) {
        try {
            String caller = callerDesc();
            String key = path + "|" + colorDesc + "|" + caller;
            if (!BG_SEEN.add(key)) return;
            if (BG_IDENTIFIED.incrementAndGet() > 40) return;
            Glass.log("Muse:底色识别 路径=" + path + " 颜色=" + colorDesc
                    + " 范围=栏" + inBar() + "/宿主" + inScope(IN_HOST)
                    + "/对话框" + inScope(IN_COMPOSER)
                    + " 调用方=" + caller);
        } catch (Throwable ignored) {
        }
    }

    /** Compose Color(long) 转 #AARRGGBB（sRGB 打包时），否则报原值。 */
    private static String colorDesc(Object v) {
        if (!(v instanceof Long)) return String.valueOf(v);
        long c = ((Long) v).longValue();
        if ((c & 0x3FL) != 0L) return "非sRGB:" + c;
        return String.format("#%08X", Long.valueOf((c >>> 32) & 0xFFFFFFFFL));
    }

    /** 正在 compose 整条底栏（同线程同步嵌套）：只在这期间压格子/背景。 */
    private static final ThreadLocal<Integer> IN_BAR = new ThreadLocal<Integer>();

    /**
     * 正在 compose pill 宿主（X/19G.A00 / X/10V.invoke，栏外一层）：
     * 底色不只 pill 自己那块，宿主容器/渐变带也在这一层画（真机：pill
     * 背景剥了底色还在），所以宿主期间的背景一并剥。
     */
    private static final ThreadLocal<Integer> IN_HOST = new ThreadLocal<Integer>();

    /** 正在 compose 对话框容器（X/1Go.A01）：期间背景保留80%不透明，不剥。 */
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
    static int composerBg80() { return COMPOSER_BG80.get(); }
    static int hostChainStripped() { return HOST_CHAIN_STRIPPED.get(); }
    static int composerRaised() { return COMPOSER_RAISED.get(); }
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
        hookComposerBox(cl);
        hookComposerBackground(cl);
        hookBottomBaseNode(cl);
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
            final ClassLoader fcl = cl;
            Hooks.hook(target).intercept(chain -> {
                Object[] args = chain.getArgs().toArray();
                try {
                    // 父层传进来的 modifier 链里若带背景元素，建链时不在
                    // IN_BAR 范围内、剥不到，进栏前先把链里的背景摘掉。
                    if (args != null && args.length > 1 && args[1] != null
                            && MuseDockController.suppressNative()) {
                        int[] cnt = new int[1];
                        args[1] = rebuildChain(args[1], fcl, false, cnt);
                        if (cnt[0] > 0 && HOST_CHAIN_STRIPPED.addAndGet(cnt[0]) == cnt[0]) {
                            Glass.log("Muse:底栏modifier链背景已摘 数量=" + cnt[0]);
                        }
                    }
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
     * 栏内/宿主期间剥掉（底色不画）；对话框期间纯色保留80%不透明（原形状不变）。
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
                            if (!inBar() && !inScope(IN_HOST) && !inScope(IN_COMPOSER)) {
                                identifyBg("2UG.A03纯色", colorDesc(args[2]));
                            }
                            if (inScope(IN_COMPOSER) && args[2] instanceof Long) {
                                noteComposerShape(args[1], "2UG.A03纯色");
                                long bg80 = composerAlpha(((Long) args[2]).longValue());
                                if (bg80 != ((Long) args[2]).longValue()) {
                                    if (COMPOSER_BG80.incrementAndGet() == 1) {
                                        Glass.log("Muse:对话框背景保留80%不透明（原形状不变，无玻璃面板）");
                                    }
                                    args[2] = Long.valueOf(bg80);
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
                        if (MuseDockController.suppressNative()
                                && !inBar() && !inScope(IN_HOST)
                                && !inScope(IN_COMPOSER)) {
                            identifyBg("2UG.A02渐变",
                                    args[1] == null ? "null"
                                            : args[1].getClass().getName());
                        }
                        // 对话框渐变背景每个色标保留80%不透明，形状/方向不变。
                        if (MuseDockController.suppressNative()
                                && inScope(IN_COMPOSER) && args.length > 1) {
                            noteComposerShape(args[2], "2UG.A02渐变");
                            Object bg80 = composerBrush(args[1], false);
                            if (bg80 != null) {
                                args[1] = bg80;
                                if (COMPOSER_BG80.incrementAndGet() == 1) {
                                    Glass.log("Muse:对话框渐变背景保留80%不透明（原形状不变，无玻璃面板）");
                                }
                            }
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


    /** 对话框原形状类名登记：只记账证明形状没被改，不拿它套 Dock 胶囊。 */
    private static final java.util.Set<String> COMPOSER_SHAPES =
            java.util.Collections.synchronizedSet(new java.util.HashSet<String>());

    /** 对话框不画玻璃面板（山口决定删除）：只保留原形状、背景80%不透明、整框抬高4dp。 */
    private static void noteComposerShape(Object shape, String path) {
        try {
            String cls = shape == null ? "null" : shape.getClass().getName();
            if (COMPOSER_SHAPES.add(path + "|" + cls)) {
                Glass.log("Muse:对话框原形状实测 路径=" + path
                        + " 形状类=" + cls + " 形状未改（不套Dock胶囊）");
            }
        } catch (Throwable ignored) {
        }
    }

    /**
     * Compose Color(long)：sRGB 打包时低 6 位是色域 id=0，ARGB 在高 32 位，
     * alpha 是最高字节。只改 sRGB 打包色，非 sRGB 原样放行不乱改。
     */
    private static long composerAlpha(long color) {
        if ((color & 0x3FL) != 0L) return color;
        long alpha = (color >>> 56) & 0xFFL;
        if (alpha == 0L) return color;
        long kept = Math.max(1L, alpha * 4L / 5L);
        return (color & 0x00FFFFFFFFFFFFFFL) | (kept << 56);
    }

    /** 完全压透明：alpha 压到 0，颜色其余位不动，布局高度位置不变。 */
    private static long clearAlpha(long color) {
        if ((color & 0x3FL) != 0L) return color;
        return color & 0x00FFFFFFFFFFFFFFL;
    }

    /** pill 宿主两层（X/19G.A00 + X/10V.invoke）compose 期间标记，背景剥除范围。 */
    private static void hookHostScope(ClassLoader cl) {
        try {
            Class<?> host = Class.forName(CLS_BAR_HOST, false, cl);
            for (Method m : host.getDeclaredMethods()) {
                if (m.getParameterCount() == 7
                        && m.toString().contains(KEY_PARAM)) {
                    m.setAccessible(true);
                    final ClassLoader fcl = cl;
                    Hooks.hook(m).intercept(chain -> {
                        Object[] args = chain.getArgs().toArray();
                        try {
                            // 宿主 modifier 是父层建好传进来的，链里带背景时
                            // IN_HOST 范围剥不到（建链在范围外），先摘链。
                            if (args != null && args.length > 1 && args[1] != null
                                    && MuseDockController.suppressNative()) {
                                int[] cnt = new int[1];
                                args[1] = rebuildChain(args[1], fcl, false, cnt);
                                if (cnt[0] > 0 && HOST_CHAIN_STRIPPED.addAndGet(cnt[0]) == cnt[0]) {
                                    Glass.log("Muse:宿主modifier链背景已摘 数量=" + cnt[0]);
                                }
                            }
                        } catch (Throwable ignored) {
                        }
                        enter(IN_HOST);
                        try {
                            return chain.proceed(args);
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

    /**
     * 对话框背景80%范围：容器 X/1Go.A01 之外再扩到对话框整列 X/1E0 与
     * 其父 lambda X/1E1 的 invoke——框体背景是在整列 compose 时建的，
     * 只圈 A01 时建链在范围外，背景80%一直没命中。
     */
    private static void hookComposerScope(ClassLoader cl) {
        for (String cls : new String[]{"X.1E0", "X.1E1", "X.1E7"}) {
            try {
                Class<?> c = Class.forName(cls, false, cl);
                int n = 0;
                for (Method m : c.getDeclaredMethods()) {
                    if ("invoke".equals(m.getName()) && m.getParameterCount() == 3) {
                        m.setAccessible(true);
                        Hooks.hook(m).intercept(chain -> {
                            enter(IN_COMPOSER);
                            try {
                                return chain.proceed(chain.getArgs().toArray());
                            } finally {
                                exit(IN_COMPOSER);
                            }
                        });
                        n++;
                    }
                }
                Glass.log("Muse:对话框背景80%范围 已挂 类=" + cls + " invoke=" + n);
            } catch (Throwable t) {
                Glass.warnOnce("muse-composer-scope-" + cls,
                        "Muse:对话框背景80%范围 挂不上 类=" + cls + " " + t);
            }
        }
        // 简化版对话框 X/1EA.A00（内容 X/1E7）：同样进背景80%范围。
        try {
            Class<?> ea = Class.forName("X.1EA", false, cl);
            for (Method m : ea.getDeclaredMethods()) {
                if ("A00".equals(m.getName()) && m.getParameterCount() == 15) {
                    m.setAccessible(true);
                    Hooks.hook(m).intercept(chain -> {
                        enter(IN_COMPOSER);
                        try {
                            return chain.proceed(chain.getArgs().toArray());
                        } finally {
                            exit(IN_COMPOSER);
                        }
                    });
                    Glass.log("Muse:对话框背景80%范围 已挂 类=X.1EA");
                    break;
                }
            }
        } catch (Throwable t) {
            Glass.warnOnce("muse-composer-scope-1EA",
                    "Muse:对话框背景80%范围 挂不上 类=X.1EA " + t);
        }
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
                    Glass.log("Muse:对话框背景80%范围 已挂 类=X.1Go");
                    return;
                }
            }
            Glass.warnOnce("muse-composer-scope-nomethod",
                    "Muse:对话框背景80%范围 找不到A01 类=X.1Go 对话框背景可能没改到80%");
        } catch (Throwable t) {
            Glass.warnOnce("muse-composer-scope", "Muse:对话框背景80%范围 挂不上 " + t);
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
     * 对话框整框抬高 4dp，形状不变：钩通用 Box X/11v.A03，只认内容
     * 是对话框整列 X/1E0（或简化版 X/1E7）的那一次，把 offset 放到
     * modifier 链最外层整列一起抬。内容 lambda 被 Compose 包装成
     * X/84W（真实 lambda 在字段 A01 里，拆包实测）：上一版直接认
     * args[2] 类名 X.1E0 永远认不到，真机对话框没抬高就是这个原因。
     * 同一次把链里已有的背景元素保留80%不透明，形状不动。
     */
    private static void hookComposerBox(final ClassLoader cl) {
        try {
            Class<?> c = Class.forName("X.11v", false, cl);
            Method target = null;
            for (Method m : c.getDeclaredMethods()) {
                Class<?>[] pt = m.getParameterTypes();
                if ("A03".equals(m.getName()) && pt.length == 5
                        && pt[1].getName().equals("X.3du")) {
                    target = m;
                    break;
                }
            }
            if (target == null) {
                Glass.warnOnce("muse-composer-box-nomethod",
                        "Muse:对话框整框抬高钩子 找不到A03 类=X.11v");
                return;
            }
            target.setAccessible(true);
            Hooks.hook(target).intercept(chain -> {
                Object[] args = chain.getArgs().toArray();
                try {
                    if (args != null && args.length > 2 && args[2] != null
                            && isComposerContent(args[2])
                            && MuseDockController.suppressNative()) {
                        Object modifier = args[1];
                        if (modifier != null) {
                            int[] cnt = new int[1];
                            modifier = rebuildChain(modifier, cl, true, cnt);
                            if (cnt[0] > 0) COMPOSER_BG80.addAndGet(cnt[0]);
                        }
                        Object raised = offsetOuter(modifier, cl);
                        if (raised != null) {
                            args[1] = raised;
                            if (COMPOSER_RAISED.incrementAndGet() == 1) {
                                Glass.log("Muse:对话框整框已抬高4dp（整列offset最外层，形状不变）");
                            }
                        } else {
                            Glass.warnOnce("muse-composer-box-offset",
                                    "Muse:对话框整框抬高 offset构造失败");
                        }
                    }
                } catch (Throwable t) {
                    Glass.warnOnce("muse-composer-box", "Muse:对话框整框抬高失败 " + t);
                }
                return chain.proceed(args);
            });
            Glass.log("Muse:对话框整框抬高钩子 已挂 类=X.11v");
        } catch (Throwable t) {
            Glass.warnOnce("muse-composer-box-hook", "Muse:对话框整框抬高钩子 挂不上 " + t);
        }
    }

    /** Box 内容是不是对话框：直接是 X/1E0/X/1E7，或被 X/84W 包装（A01 字段）。 */
    private static boolean isComposerContent(Object content) {
        try {
            Object o = content;
            for (int i = 0; i < 3 && o != null; i++) {
                String n = o.getClass().getName();
                if ("X.1E0".equals(n) || "X.1E7".equals(n)) return true;
                if (!"X.84W".equals(n)) return false;
                java.lang.reflect.Field f = o.getClass().getField("A01");
                f.setAccessible(true);
                o = f.get(o);
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    /**
     * 渐变 Brush 拷贝：找带 List<Color> 的字段（色标），对话框色标逐个保留80%不透明后用同构造器重建；认不出结构返回 null 不乱改，日志计数
     * 只报真改到的次数。
     */
    private static Object composerBrush(Object brush, boolean clear) {
        try {
            if (brush == null) return null;
            java.lang.reflect.Field[] fields = brush.getClass().getDeclaredFields();
            for (java.lang.reflect.Constructor<?> ctor
                    : brush.getClass().getDeclaredConstructors()) {
                Class<?>[] pt = ctor.getParameterTypes();
                Object[] cargs = new Object[pt.length];
                boolean ok = true;
                boolean changed = false;
                for (int i = 0; i < pt.length && ok; i++) {
                    boolean found = false;
                    for (java.lang.reflect.Field f : fields) {
                        if (java.lang.reflect.Modifier.isStatic(f.getModifiers())) continue;
                        if (f.getType() != pt[i]) continue;
                        f.setAccessible(true);
                        Object v = f.get(brush);
                        if (v instanceof java.util.List) {
                            java.util.List<?> list = (java.util.List<?>) v;
                            java.util.List<Object> copy = new java.util.ArrayList<Object>();
                            for (Object e : list) {
                                if (e instanceof Long) {
                                    long g = clear
                                            ? clearAlpha(((Long) e).longValue())
                                            : composerAlpha(((Long) e).longValue());
                                    if (g != ((Long) e).longValue()) changed = true;
                                    copy.add(Long.valueOf(g));
                                } else if (e instanceof Number) {
                                    copy.add(e);
                                } else {
                                    copy.add(e);
                                }
                            }
                            v = copy;
                        }
                        cargs[i] = v;
                        found = true;
                        break;
                    }
                    if (!found) ok = false;
                }
                if (ok && changed) {
                    ctor.setAccessible(true);
                    return ctor.newInstance(cargs);
                }
            }
        } catch (Throwable t) {
            Glass.warnOnce("muse-composer-brush", "Muse:对话框渐变背景80%拷贝失败 " + t);
        }
        return null;
    }

    /** offset(0,-4dp) 放链最外层：整框一起抬，不只抬里面的文字。 */
    private static Object offsetOuter(Object modifier, ClassLoader cl) {
        try {
            Class<?> mod = Class.forName("X.3du", false, cl);
            Object empty = mod.getField("A00").get(null);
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
            if (a01 == null) return null;
            a01.setAccessible(true);
            Object off = a01.invoke(null, empty, 0f, -4f);
            Method then = mod.getMethod("B0u", mod);
            then.setAccessible(true);
            return then.invoke(off, modifier == null ? empty : modifier);
        } catch (Throwable t) {
            Glass.warnOnce("muse-offset-outer", "Muse:offset最外层构造失败 " + t);
            return null;
        }
    }

    /** 递归展开 modifier 链：字段类型是 modifier 接口的继续展开，其余是叶子元素。 */
    private static void collectElements(Object mod, Class<?> modCls,
                                        java.util.List<Object> out, int depth) {
        if (mod == null || depth > 64) return;
        if (modCls.isInstance(mod)) {
            boolean expanded = false;
            for (Class<?> c = mod.getClass(); c != null && c != Object.class;
                 c = c.getSuperclass()) {
                for (java.lang.reflect.Field f : c.getDeclaredFields()) {
                    if (java.lang.reflect.Modifier.isStatic(f.getModifiers())) continue;
                    if (!modCls.isAssignableFrom(f.getType())) continue;
                    try {
                        f.setAccessible(true);
                        Object v = f.get(mod);
                        if (v != null && v != mod) {
                            expanded = true;
                            collectElements(v, modCls, out, depth + 1);
                        }
                    } catch (Throwable ignored) {
                    }
                }
            }
            if (expanded) return;
        }
        out.add(mod);
    }

    /**
     * modifier 链重建：字段遍历收集元素，背景元素 X/39r（2UG.A03/A02
     * 建的那种）按模式处理——composerBg=false 直接摘掉（去底色），
     * composerBg=true 换一份保留80%不透明的拷贝（原形状不变）。
     * 父层建好传进来的链不在 compose 范围内，只能这样摘。
     * cnt[0] 回报实际处理了几个背景元素，0 就是没摘到，日志说真话。
     */
    private static Object rebuildChain(Object modifier, ClassLoader cl,
                                       boolean composerBg, int[] cnt) {
        if (modifier == null) return null;
        try {
            Class<?> modCls = Class.forName("X.3du", false, cl);
            // 真机日志（0.2.152）：fold 方法按 X.84D 签名找不到、链背景
            // 摘 0 个。改走字段遍历：CombinedModifier 的外/内层字段类型
            // 都是 modifier 接口，递归展开到叶子元素，不靠 fold 签名。
            final java.util.List<Object> elements = new java.util.ArrayList<Object>();
            collectElements(modifier, modCls, elements, 0);
            if (elements.isEmpty()) {
                Glass.warnOnce("muse-chain-empty",
                        "Muse:modifier链元素遍历为空 类="
                                + modifier.getClass().getName());
                return modifier;
            }
            if (!composerBg) {
                // 链里到底有什么元素记一行：底色若不在 X.39r 里，
                // 日志直接报出链元素类名，不用再猜。
                StringBuilder sb = new StringBuilder();
                for (Object e : elements) {
                    if (sb.length() > 0) sb.append(',');
                    sb.append(e == null ? "null" : e.getClass().getName());
                }
                if (BG_SEEN.add("chain|" + sb)
                        && BG_IDENTIFIED.incrementAndGet() <= 40) {
                    Glass.log("Muse:底色识别 modifier链元素=[" + sb + "]");
                }
            }
            java.util.List<Object> keep = new java.util.ArrayList<Object>();
            boolean changed = false;
            for (Object e : elements) {
                if (e != null && "X.39r".equals(e.getClass().getName())) {
                    if (composerBg) {
                        Object copy = composerCopy(e);
                        if (copy != null) {
                            keep.add(copy);
                            cnt[0]++;
                            changed = true;
                            continue;
                        }
                        keep.add(e);
                    } else {
                        cnt[0]++;
                        changed = true;
                    }
                } else if (e != null) {
                    keep.add(e);
                }
            }
            if (!changed) return modifier;
            Object result = modCls.getField("A00").get(null);
            Method then = modCls.getMethod("B0u", modCls);
            then.setAccessible(true);
            for (Object e : keep) result = then.invoke(result, e);
            return result;
        } catch (Throwable t) {
            Glass.warnOnce("muse-chain-rebuild", "Muse:modifier链重建失败 " + t);
            return modifier;
        }
    }

    /** 背景元素拷贝一份只把颜色保留80%不透明（渐变元素无纯色字段则原样返回 null）。 */
    private static Object composerCopy(Object element) {
        try {
            java.lang.reflect.Field[] fields = element.getClass().getDeclaredFields();
            java.lang.reflect.Constructor<?> ctor = null;
            for (java.lang.reflect.Constructor<?> k
                    : element.getClass().getDeclaredConstructors()) {
                if (k.getParameterCount() == 4
                        && k.getParameterTypes()[3] == long.class) {
                    ctor = k;
                    break;
                }
            }
            if (ctor == null) return null;
            Class<?>[] pt = ctor.getParameterTypes();
            Object[] cargs = new Object[4];
            boolean colorChanged = false;
            for (int i = 0; i < 4; i++) {
                for (java.lang.reflect.Field f : fields) {
                    if (java.lang.reflect.Modifier.isStatic(f.getModifiers())) continue;
                    if (f.getType() == pt[i]) {
                        f.setAccessible(true);
                        Object v = f.get(element);
                        if (pt[i] == long.class && v instanceof Long) {
                            long g = composerAlpha(((Long) v).longValue());
                            colorChanged = g != ((Long) v).longValue();
                            v = Long.valueOf(g);
                        }
                        cargs[i] = v;
                        break;
                    }
                }
            }
            if (!colorChanged) return null;
            ctor.setAccessible(true);
            return ctor.newInstance(cargs);
        } catch (Throwable t) {
            Glass.warnOnce("muse-composer-copy", "Muse:背景元素80%拷贝失败 " + t);
            return null;
        }
    }

    /**
     * 对话框其它背景路径：X/18J.A04(Modifier,Shape,颜色) 是 background+clip，
     * X/001.A0E(Modifier,颜色) 是纯色 background。只在对话框 compose 范围内
     * 把颜色保留80%不透明，形状参数原样不动；范围外只识别不乱压。
     */
    private static void hookComposerBackground(ClassLoader cl) {
        try {
            Class<?> c = Class.forName("X.18J", false, cl);
            for (Method m : c.getDeclaredMethods()) {
                Class<?>[] pt = m.getParameterTypes();
                if ("A04".equals(m.getName()) && pt.length == 3
                        && pt[0].getName().equals("X.3du") && pt[2] == long.class) {
                    m.setAccessible(true);
                    Hooks.hook(m).intercept(chain -> {
                        Object[] args = chain.getArgs().toArray();
                        if (MuseDockController.suppressNative()
                                && (inBar() || inScope(IN_HOST))) {
                            // 底色也可能走这条 background+clip 路径：
                            // 栏内/宿主期间一并剥，不只剥 2UG 两条。
                            if (HOST_BG_STRIPPED.incrementAndGet() == 1) {
                                Glass.log("Muse:宿主背景已剥（18J路径，底色不画）");
                            }
                            return args[0];
                        }
                        if (MuseDockController.suppressNative()
                                && !inScope(IN_COMPOSER)
                                && !inBar() && !inScope(IN_HOST)) {
                            identifyBg("18J.A04纯色", colorDesc(args[2]));
                        }
                        if (MuseDockController.suppressNative()
                                && inScope(IN_COMPOSER) && args[2] instanceof Long) {
                            noteComposerShape(args[1], "18J.A04纯色");
                            long bg80 = composerAlpha(((Long) args[2]).longValue());
                            if (bg80 != ((Long) args[2]).longValue()) {
                                args[2] = Long.valueOf(bg80);
                                if (COMPOSER_BG80.incrementAndGet() == 1) {
                                    Glass.log("Muse:对话框背景保留80%不透明（18J路径，原形状不变）");
                                }
                            }
                        }
                        return chain.proceed(args);
                    });
                    break;
                }
            }
        } catch (Throwable t) {
            Glass.warnOnce("muse-composer-bg-18j", "Muse:对话框背景钩子挂不上 类=X.18J " + t);
        }
        try {
            Class<?> c = Class.forName("X.001", false, cl);
            for (Method m : c.getDeclaredMethods()) {
                Class<?>[] pt = m.getParameterTypes();
                if ("A0E".equals(m.getName()) && pt.length == 2
                        && pt[0].getName().equals("X.3du") && pt[1] == long.class) {
                    m.setAccessible(true);
                    Hooks.hook(m).intercept(chain -> {
                        Object[] args = chain.getArgs().toArray();
                        if (MuseDockController.suppressNative()
                                && (inBar() || inScope(IN_HOST))) {
                            if (HOST_BG_STRIPPED.incrementAndGet() == 1) {
                                Glass.log("Muse:宿主背景已剥（001路径，底色不画）");
                            }
                            return args[0];
                        }
                        if (MuseDockController.suppressNative()
                                && !inScope(IN_COMPOSER)
                                && !inBar() && !inScope(IN_HOST)) {
                            identifyBg("001.A0E纯色", colorDesc(args[1]));
                        }
                        if (MuseDockController.suppressNative()
                                && inScope(IN_COMPOSER) && args[1] instanceof Long) {
                            long bg80 = composerAlpha(((Long) args[1]).longValue());
                            if (bg80 != ((Long) args[1]).longValue()) {
                                args[1] = Long.valueOf(bg80);
                                if (COMPOSER_BG80.incrementAndGet() == 1) {
                                    Glass.log("Muse:对话框背景保留80%不透明（001路径，原形状不变）");
                                }
                            }
                        }
                        return chain.proceed(args);
                    });
                    break;
                }
            }
        } catch (Throwable t) {
            Glass.warnOnce("muse-composer-bg-001", "Muse:对话框背景钩子挂不上 类=X.001 " + t);
        }
    }


    /**
     * 底部底色带实测：钩背景绘制节点 X.39q.AEO（官方包 21.0.0.28.138
     * 核对：节点字段 A01=颜色、A03=brush；基类 X.3sb.A05=coordinator，
     * coordinator.AUR()=尺寸 IntSize 打包、Abv(0)=窗口坐标 Offset 打包）。
     * 对话框玻璃面板已删除，这里只量节点矩形认底部底色带，不再量
     * 对话框外框、不再压对话框/页面节点。
     */
    private static void hookBottomBaseNode(ClassLoader cl) {
        try {
            Class<?> c = Class.forName("X.39q", false, cl);
            Method target = null;
            for (Method m : c.getDeclaredMethods()) {
                if ("AEO".equals(m.getName()) && m.getParameterCount() == 1) {
                    target = m;
                    break;
                }
            }
            if (target == null) {
                Glass.warnOnce("muse-bottom-base-node-nomethod",
                        "Muse:底部底色带实测钩子找不到AEO 类=X.39q 底色带可能还在");
                return;
            }
            target.setAccessible(true);
            Hooks.hook(target).intercept(chain -> {
                Object r = chain.proceed(chain.getArgs().toArray());
                try {
                    measureBottomBaseNode(chain.getThisObject());
                } catch (Throwable t) {
                    Glass.warnOnce("muse-bottom-base-node-measure",
                            "Muse:底部底色带实测失败 " + t);
                }
                return r;
            });
            Glass.log("Muse:底部底色带实测钩子 已挂 类=X.39q.AEO");
        } catch (Throwable t) {
            Glass.warnOnce("muse-bottom-base-node-hook",
                    "Muse:底部底色带实测钩子挂不上 " + t);
        }
    }

    /** 已被节点级压透明的背景节点原色（拆除/过期时还原）。 */
    private static final java.util.Map<Object, Long> NODE_ORIG_COLOR =
            java.util.Collections.synchronizedMap(
                    new java.util.WeakHashMap<Object, Long>());

    private static boolean setFieldOf(Object o, String name, Object value) {
        for (Class<?> c = o.getClass(); c != null && c != Object.class;
             c = c.getSuperclass()) {
            try {
                java.lang.reflect.Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                f.set(o, value);
                return true;
            } catch (Throwable ignored) {
            }
        }
        return false;
    }

    /** 已压过的底部底色带节点（弱引用集）：复查写回，不随对话框状态还原。 */
    private static final java.util.Set<Object> BOTTOM_BASE_NODES =
            java.util.Collections.synchronizedSet(
                    java.util.Collections.newSetFromMap(
                            new java.util.WeakHashMap<Object, Boolean>()));
    private static final java.util.Map<Object, Object> NODE_ORIG_BRUSH =
            java.util.Collections.synchronizedMap(
                    new java.util.WeakHashMap<Object, Object>());

    /**
     * 底部底色带节点级压透明（0.2.184）：真机日志证明 pill 背景和
     * 宿主容器背景都找到并剥了、导航栏实测透明，底色还在；剩下的是
     * 栏/宿主/对话框范围外的页面底部底色层——旧代码对它只记
     * 「底色识别 范围=栏false/宿主false/对话框false」不压，所以是
     * 找到调用、没压掉，不是找不到位置，也没证据是压了被写回。
     * 这里按绘制节点实测几何认：整宽贴边、落在屏幕底部 Dock 带、
     * 高度是底色带量级（整页大层和对话框外框都不进），只压 alpha，
     * 不动高度位置。压后下一帧复查：仍透明记验真，被写回不透明
     * 记写回次数并重压，日志说真话。
     */
    private static boolean pressBottomBaseNode(Object node,
                                               android.graphics.Rect rect,
                                               int screenW, int screenH,
                                               float density) {
        boolean fullBleed = rect.left <= 4f * density
                && rect.right >= screenW - 4f * density
                && rect.width() >= screenW * 0.9f;
        boolean inDockBand = rect.bottom >= screenH - 180f * density
                && rect.top <= screenH - 8f * density;
        boolean bandHeight = rect.height() >= 12f * density
                && rect.height() <= 200f * density;
        if (!fullBleed || !inDockBand) return false;
        Object color = fieldOf(node, "A01");
        Object brush = fieldOf(node, "A03");
        String desc = "矩形=" + rect.left + "," + rect.top + "-"
                + rect.right + "," + rect.bottom
                + " 宽高=" + rect.width() + "x" + rect.height()
                + " 屏=" + screenW + "x" + screenH
                + " 颜色=" + (color instanceof Long ? colorDesc(color)
                        : String.valueOf(color))
                + " brush=" + (brush == null ? "无"
                        : brush.getClass().getName());
        if (!bandHeight) {
            if (BOTTOM_BASE_SEEN.add("skip|" + desc)) {
                Glass.log("Muse:底部底色候选未压（高度不是底色带量级，"
                        + "整页层不乱压） " + desc);
            }
            return false;
        }
        boolean known = BOTTOM_BASE_NODES.contains(node);
        boolean changed = false;
        if (brush != null) {
            Object cleared = composerBrush(brush, true);
            if (cleared != null) {
                if (!NODE_ORIG_BRUSH.containsKey(node)) {
                    NODE_ORIG_BRUSH.put(node, brush);
                }
                changed = setFieldOf(node, "A03", cleared);
                if (!changed) {
                    Glass.warnOnce("muse-bottom-base-brush-setfail",
                            "Muse:底部底色带渐变节点字段写不进去 压透明没生效 "
                                    + desc);
                }
            } else if (known) {
                // 已压过的渐变色标已全透明，composerBrush 不再改动=复查通过。
                if (BOTTOM_BASE_SEEN.add("verified-brush|" + desc)) {
                    Glass.log("Muse:底部底色带复查通过（渐变仍透明） " + desc);
                }
            } else {
                Glass.warnOnce("muse-bottom-base-brush-" + desc,
                        "Muse:底部底色带是渐变但结构认不出 压透明没生效 "
                                + desc);
            }
        } else if (color instanceof Long) {
            long c = ((Long) color).longValue();
            long cleared = clearAlpha(c);
            if (cleared == c) {
                if (known && BOTTOM_BASE_SEEN.add("verified|" + desc)) {
                    Glass.log("Muse:底部底色带复查通过（仍透明） " + desc);
                }
            } else {
                if (!NODE_ORIG_COLOR.containsKey(node)) {
                    NODE_ORIG_COLOR.put(node, Long.valueOf(c));
                }
                changed = setFieldOf(node, "A01", Long.valueOf(cleared));
                if (!changed) {
                    Glass.warnOnce("muse-bottom-base-setfail",
                            "Muse:底部底色带节点颜色字段写不进去 压透明没生效 "
                                    + desc);
                }
            }
        } else {
            if (BOTTOM_BASE_SEEN.add("nocolor|" + desc)) {
                Glass.warn("Muse:底部底色带节点无纯色无渐变 压不了 " + desc);
            }
        }
        if (changed) {
            BOTTOM_BASE_NODES.add(node);
            int n = BOTTOM_BASE_PRESSED.incrementAndGet();
            if (known) {
                int wb = BOTTOM_BASE_WRITEBACKS.incrementAndGet();
                Glass.log("Muse:底部底色带被写回不透明 已重压透明 写回第"
                        + wb + "次 " + desc);
            } else {
                Glass.log("Muse:底部底色带已压透明 第" + n + "个节点 "
                        + desc + "（只压透明 高度位置未改）");
            }
            MuseDockController.requestHostRedraw();
        }
        return true;
    }

    private static Object fieldOf(Object o, String name) {
        for (Class<?> c = o.getClass(); c != null && c != Object.class;
             c = c.getSuperclass()) {
            try {
                java.lang.reflect.Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f.get(o);
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    private static void measureBottomBaseNode(Object node) throws Exception {
        if (node == null || !MuseDockController.suppressNative()) return;
        int screenW = MuseDockController.screenW();
        int screenH = MuseDockController.screenH();
        float density = MuseDockController.density();
        if (screenW <= 0 || screenH <= 0) {
            Glass.warnOnce("muse-bottom-base-screen",
                    "Muse:底部底色带实测时屏幕尺寸还没登记 矩形量不到");
            return;
        }
        Object coord = fieldOf(node, "A05");
        if (coord == null) {
            Glass.warnOnce("muse-bottom-base-coord-null",
                    "Muse:背景节点coordinator字段A05为空 底部底色带矩形量不到");
            return;
        }
        Method aur = null;
        Method abv = null;
        for (Method m : coord.getClass().getMethods()) {
            if ("AUR".equals(m.getName()) && m.getParameterCount() == 0
                    && m.getReturnType() == long.class) aur = m;
            if ("Abv".equals(m.getName()) && m.getParameterCount() == 1
                    && m.getParameterTypes()[0] == long.class
                    && m.getReturnType() == long.class) abv = m;
        }
        if (aur == null || abv == null) {
            Glass.warnOnce("muse-bottom-base-coord",
                    "Muse:coordinator坐标方法没定准 AUR=" + (aur != null)
                            + " Abv=" + (abv != null) + " 底部底色带量不到");
            return;
        }
        aur.setAccessible(true);
        abv.setAccessible(true);
        long size = ((Number) aur.invoke(coord)).longValue();
        int w = (int) (size >> 32);
        int h = (int) (size & 0xFFFFFFFFL);
        long pos = ((Number) abv.invoke(coord, 0L)).longValue();
        float x = Float.intBitsToFloat((int) (pos >> 32));
        float y = Float.intBitsToFloat((int) (pos & 0xFFFFFFFFL));
        android.graphics.Rect nodeRect = new android.graphics.Rect(
                Math.round(x), Math.round(y), Math.round(x) + w,
                Math.round(y) + h);
        // 只认底部底色带：整宽贴边落在 Dock 带才压透明；对话框节点
        // 不在这里处理，背景80%由 compose 范围内的背景钩子负责。
        pressBottomBaseNode(node, nodeRect, screenW, screenH, density);
    }

    /**
     * 系统导航栏底色写回拦截：Window.setNavigationBarColor 是抽象
     * 方法，框架不让钩（07:18 真机日志 IllegalArgumentException
     * Cannot hook abstract methods）。改钩具体实现类 PhoneWindow
     * 的同名方法；挂不上就明说，靠控制器直接设透明 + 布局复查
     * 重压（applyTransparentNav 记写回次数），不假报拦截已挂。
     */
    private static void hookNavColor() {
        try {
            Class<?> phoneWindow = Class.forName(
                    "com.android.internal.policy.PhoneWindow");
            Method target = phoneWindow.getDeclaredMethod(
                    "setNavigationBarColor", int.class);
            target.setAccessible(true);
            Hooks.hook(target).intercept(chain -> {
                Object[] args = chain.getArgs().toArray();
                if (MuseDockController.suppressNative() && MuseDockController.live()
                        && args.length > 0 && args[0] instanceof Integer
                        && ((Integer) args[0]).intValue() != android.graphics.Color.TRANSPARENT) {
                    args[0] = Integer.valueOf(android.graphics.Color.TRANSPARENT);
                }
                return chain.proceed(args);
            });
            Glass.log("Muse:导航栏底色拦截 已挂具体实现类 PhoneWindow");
        } catch (Throwable t) {
            Glass.warnOnce("muse-nav-hook",
                    "Muse:导航栏底色拦截具体实现类挂不上 " + t
                            + " 改靠直接设透明加布局复查重压");
        }
    }
}
