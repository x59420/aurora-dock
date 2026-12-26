package com.hoverbar.app.apps.muse;

import com.hoverbar.app.Evidence;
import com.hoverbar.app.Glass;
import com.hoverbar.app.Hooks;

import java.lang.reflect.Method;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Muse（com.facebook.aura）底栏钩子 —— 精确钩 composable，不遍历视图树。
 * 只做认栏、去底色、角标日志三件；Dock 显隐跟原生 pillVisible。
 *
 * 拆官方包 21.0.0.28.138 核对（jadx）：
 *   · X/1Fu.A05 是**整条**固定底栏（testTag=hatch-fixed-nav-bar），不是单格：
 *     参数 = (Composer, Modifier, 选中key, 全局Function0, 全局Function0, FFF, II)。
 *     旧版把 args[3] 当每格点击回调记——那是全局回调，点哪格都不切页（真机实证）。
 *   · X/1Fu.A03 才是单格：(Composer, Modifier, C0OE, 导航X/15o, tab枚举X/1DA,
 *     角标, 长按Function0, Function0, Function0, alpha, II, selected)。
 *     原生点击 = C0OE.Anw(26) 后调 X/1Fu.A07(导航, tab, fn, fn2, selected, false)。
 *   · X/1Fu.A04 是 space 格；X/2UG.A03(Modifier, Shape, 颜色) 是 pill 背景 modifier。
 *   · X/10V pill 宿主 lambda 捕获 pillVisible(3)，Dock 显隐跟它走。
 *
 * 做法：整条栏照常 compose（拿每格真回调/选中/角标参数），只压掉单格绘制
 * 与 pill/宿主背景（去底色），玻璃 Dock 接替显示；点 Dock 调原生 A07 切页。
 */
public final class MuseBarHook {

    private MuseBarHook() {}

    private static final String CLS_BAR = "X.1Fu";
    private static final String CLS_BAR_HOST = "X.19G";
    private static final String CLS_PILL_LAMBDA = "X.10V";
    private static final String CLS_BG = "X.2UG";
    private static final String KEY_PARAM = "AuraTabRootNavKey";

    private static final AtomicInteger BAR_HITS = new AtomicInteger();
    private static final AtomicInteger CELL_HITS = new AtomicInteger();
    private static final AtomicInteger BG_STRIPPED = new AtomicInteger();
    private static final AtomicInteger HOST_BG_STRIPPED = new AtomicInteger();
    private static final AtomicInteger BRUSH_STRIPPED = new AtomicInteger();
    private static final AtomicInteger HOST_CHAIN_STRIPPED = new AtomicInteger();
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
    static int hostChainStripped() { return HOST_CHAIN_STRIPPED.get(); }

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
        hookPillVisibility(cl);
        hookHostScope(cl);
        hookExtraBackgroundPaths(cl);
        hookTabRootContentPadding(cl);
        hookBottomBaseNode(cl);
        hookNavColor();
        hooked = n;
        Glass.log("Muse:底栏钩子 挂上 " + n + "/3（整条栏/单格/背景）");
        if (n == 0) {
            Glass.warnOnce("muse-bar-hook-miss",
                    "Muse:底栏钩子 挂上 0/3 锚点类没找到（版本可能变了） 包=" + MuseAssets.PKG);
            Evidence.fail("认栏", 0L, "钩子", "锚点类没找到 " + CLS_BAR);
        }
        return n;
    }

    public static boolean installed() { return installed && hooked > 0; }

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
                        args[1] = rebuildChain(args[1], fcl, cnt);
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
     * 栏内/宿主期间剥掉（底色不画）；范围外只记底色识别日志不乱压。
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
                            if (!inBar() && !inScope(IN_HOST)) {
                                identifyBg("2UG.A03纯色", colorDesc(args[2]));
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
                                && !inBar() && !inScope(IN_HOST)) {
                            identifyBg("2UG.A02渐变",
                                    args[1] == null ? "null"
                                            : args[1].getClass().getName());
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
                                args[1] = rebuildChain(args[1], fcl, cnt);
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

    /** pill 宿主 lambda 构造器：pillVisible 决定显隐，Dock 跟原生走。 */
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
                    MuseDockController.noteNativeVisible(pillVisible,
                            "pillVisible=" + pillVisible);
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
     * 建的那种）直接摘掉（去底色）。父层建好传进来的链不在 compose
     * 范围内，只能这样摘。cnt[0] 回报实际摘了几个背景元素，0 就是
     * 没摘到，日志说真话。
     */
    private static Object rebuildChain(Object modifier, ClassLoader cl,
                                       int[] cnt) {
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
            java.util.List<Object> keep = new java.util.ArrayList<Object>();
            boolean changed = false;
            for (Object e : elements) {
                if (e != null && "X.39r".equals(e.getClass().getName())) {
                    cnt[0]++;
                    changed = true;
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

    /**
     * 其它背景路径：X/18J.A04(Modifier,Shape,颜色) 是 background+clip，
     * X/001.A0E(Modifier,颜色) 是纯色 background。栏内/宿主期间一并剥
     * （底色也可能走这两条）；范围外只记底色识别日志不乱压。
     */
    private static void hookExtraBackgroundPaths(ClassLoader cl) {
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
                                && !inBar() && !inScope(IN_HOST)) {
                            identifyBg("18J.A04纯色", colorDesc(args[2]));
                        }
                        return chain.proceed(args);
                    });
                    break;
                }
            }
        } catch (Throwable t) {
            Glass.warnOnce("muse-extra-bg-18j", "Muse:其它背景路径钩子挂不上 类=X.18J " + t);
        }
        try {
            Class<?> c = Class.forName("X/001".replace('/', '.'), false, cl);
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
                                && !inBar() && !inScope(IN_HOST)) {
                            identifyBg("001.A0E纯色", colorDesc(args[1]));
                        }
                        return chain.proceed(args);
                    });
                    break;
                }
            }
        } catch (Throwable t) {
            Glass.warnOnce("muse-extra-bg-001", "Muse:其它背景路径钩子挂不上 类=X/001 " + t);
        }
    }


    /**
     * 五页底色真层（0.2.191，山口 23:45 纠正「五个界面的底色都在」）：
     * 23:42 日志内容层矩形 0,0-1280,2577、屏高 2772，差 195px，
     * 密度 3.25 正好 60dp——不是哪层颜色没压，是五页内容被原生
     * 底部留白挡在屏底上方 60dp，Dock 下方露出的就是整页层那条。
     * 整页层刷成页面同色只是把条刷得和页面一样，条还在，旧日志
     * 「复查通过（与页面同色）」是假话，已删。
     * 官方包 21.0.0.28.138 核对链：X/1Jm.A03 给组合局部
     * X/19G.A01 提供 60dp（栈里有非 A02 页时），根层原样转给
     * X/19G.A00，五页共用骨架 X/190.A00 读它作 contentBottomPadding
     * 传给页面骨架 X/15Y；X/190.A00 第 31 参（第 5 个 boolean）为
     * true 时骨架自己把 contentBottomPadding 置 0。只钩这一处、
     * 只在 Muse 替换生效时把该参置 true，内容铺到屏底、从 Dock
     * 后面过去；内容位置/高度算法不动，其它家不碰。日志记每页
     * 原值→true，真层复查在绘制节点实测里量内容层底（见下）。
     */
    private static final java.util.Set<String> TAB_ROOT_SEEN =
            java.util.Collections.synchronizedSet(new java.util.HashSet<String>());

    private static void hookTabRootContentPadding(ClassLoader cl) {
        try {
            Class<?> c = Class.forName("X.190", false, cl);
            Method target = null;
            for (Method m : c.getDeclaredMethods()) {
                Class<?>[] pt = m.getParameterTypes();
                if ("A00".equals(m.getName()) && pt.length == 35
                        && pt[7].getName().endsWith(KEY_PARAM)
                        && pt[31] == boolean.class) {
                    target = m;
                    break;
                }
            }
            if (target == null) {
                Glass.warnOnce("muse-tabroot-nomethod",
                        "Muse:五页内容底部留白钩子找不到X.190.A00"
                                + "（35参/第7参AuraTabRootNavKey/第31参boolean）"
                                + " 五页底色还在");
                return;
            }
            target.setAccessible(true);
            Hooks.hook(target).intercept(chain -> {
                Object[] args = chain.getArgs().toArray();
                try {
                    if (args != null && args.length == 35
                            && MuseDockController.suppressNative()) {
                        Object was = args[31];
                        args[31] = Boolean.TRUE;
                        String page = args[7] == null ? "null"
                                : args[7].getClass().getSimpleName()
                                        + ":" + args[7];
                        if (TAB_ROOT_SEEN.add(page + "|" + was)) {
                            Glass.log("Muse:五页内容底部留白已清零 页=" + page
                                    + " 原值=" + was + "→true"
                                    + "（内容铺到屏底从Dock后面过）");
                        }
                    }
                } catch (Throwable t) {
                    Glass.warnOnce("muse-tabroot-set",
                            "Muse:五页内容底部留白清零失败 五页底色还在 " + t);
                }
                return chain.proceed(args);
            });
            Glass.log("Muse:五页内容底部留白钩子 已挂 类=X.190.A00");
        } catch (Throwable t) {
            Glass.warnOnce("muse-tabroot-hook",
                    "Muse:五页内容底部留白钩子挂不上 五页底色还在 " + t);
        }
    }

    /**
     * 底部底色带实测：钩背景绘制节点 X.39q.AEO（官方包 21.0.0.28.138
     * 核对：节点字段 A01=颜色、A03=brush；基类 X.3sb.A05=coordinator，
     * coordinator.AUR()=尺寸 IntSize 打包、Abv(0)=窗口坐标 Offset 打包）。
     * 这里只量节点矩形认底部底色带并压透明，不压页面其它节点。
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
                // 绘制前先量先压：压完再 proceed，这一帧画的就是透明，
                // 不靠画完再请宿主重画下一帧（静态页旧帧会留底色）。
                try {
                    measureBottomBaseNode(chain.getThisObject());
                } catch (Throwable t) {
                    Glass.warnOnce("muse-bottom-base-node-measure",
                            "Muse:底部底色带实测失败 " + t);
                }
                return chain.proceed(chain.getArgs().toArray());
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

    /** 已压过的底部底色带节点（弱引用集）：复查写回。 */
    private static final java.util.Set<Object> BOTTOM_BASE_NODES =
            java.util.Collections.synchronizedSet(
                    java.util.Collections.newSetFromMap(
                            new java.util.WeakHashMap<Object, Boolean>()));
    /** 当前页面内容层实测纯色（Compose Color long），真层日志对照用。 */
    private static volatile long LAST_PAGE_COLOR;
    /**
     * 铺满整屏的不透明纯色绘制节点（弱引用集）：整页层恒有 1 个；
     * 内容层底铺到屏底后也是整屏，第 2 个出现才算内容真到屏底。
     * 只数节点不看颜色同不同——同色不算通过（23:42 假话根源）。
     */
    private static final java.util.Set<Object> FULLSCREEN_NODES =
            java.util.Collections.synchronizedSet(
                    java.util.Collections.newSetFromMap(
                            new java.util.WeakHashMap<Object, Boolean>()));
    private static final java.util.Map<Object, Object> NODE_ORIG_BRUSH =
            java.util.Collections.synchronizedMap(
                    new java.util.WeakHashMap<Object, Object>());

    /**
     * 底部底色带节点级压透明（0.2.184）：真机日志证明 pill 背景和
     * 宿主容器背景都找到并剥了、导航栏实测透明，底色还在；剩下的是
     * 栏/宿主范围外的页面底部底色层——旧代码对它只记底色识别日志
     * 不压，所以是找到调用、没压掉，不是找不到位置，也没证据是
     * 压了被写回。这里按绘制节点实测几何认：整宽贴边、落在屏幕
     * 底部 Dock 带、高度是底色带量级（整页大层不进），只压 alpha，
     * 不动高度位置。压后下一帧复查：仍透明记验真，被写回不透明
     * 记写回次数并重压，日志说真话。
     */
    private static boolean brushColorsAllZero(Object brush) {
        try {
            boolean seen = false;
            for (java.lang.reflect.Field f
                    : brush.getClass().getDeclaredFields()) {
                if (java.lang.reflect.Modifier.isStatic(f.getModifiers())) {
                    continue;
                }
                f.setAccessible(true);
                Object v = f.get(brush);
                if (v instanceof java.util.List) {
                    for (Object e : (java.util.List<?>) v) {
                        if (e instanceof Long) {
                            seen = true;
                            if (((Long) e).longValue() != 0L) return false;
                        }
                    }
                }
            }
            return seen;
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * 底部底色带渐变整份压透明（0.2.189）：19:22 真机日志渐变带
     * 13 次「结构认不出」没压，根因是渐变色标是非 sRGB 色彩空间
     * （日志颜色=非sRGB:16，Color 低 6 位是色彩空间 id 不是 0），
     * clearAlpha 只认 sRGB 打包直接放弃。官方包核对
     * brush 类 X.3Qb 构造器 (List,List,int,long,long)、字段
     * A00=int A01/A02=long A03/A04=List。这里按字段名顺序逐个
     * 消费同类型字段对构造器参数（旧拷贝每个参数都拿第一个同
     * 类型字段，两个 List/两个 long 全拿错），色标 List 里的 Long
     * 一律换成 0（透明 sRGB 黑，不看色彩空间），stops 的 Float
     * 原样保留。只用于底色带压透明。
     */
    private static Object clearBrushTransparent(Object brush) {
        try {
            if (brush == null) return null;
            java.util.List<java.lang.reflect.Field> fields =
                    new java.util.ArrayList<java.lang.reflect.Field>();
            for (java.lang.reflect.Field f
                    : brush.getClass().getDeclaredFields()) {
                if (java.lang.reflect.Modifier.isStatic(f.getModifiers())) {
                    continue;
                }
                f.setAccessible(true);
                fields.add(f);
            }
            java.util.Collections.sort(fields,
                    new java.util.Comparator<java.lang.reflect.Field>() {
                        @Override public int compare(
                                java.lang.reflect.Field a,
                                java.lang.reflect.Field b) {
                            return a.getName().compareTo(b.getName());
                        }
                    });
            for (java.lang.reflect.Constructor<?> ctor
                    : brush.getClass().getDeclaredConstructors()) {
                Class<?>[] pt = ctor.getParameterTypes();
                Object[] cargs = new Object[pt.length];
                boolean[] used = new boolean[fields.size()];
                boolean ok = true;
                boolean changed = false;
                for (int i = 0; i < pt.length && ok; i++) {
                    boolean found = false;
                    for (int j = 0; j < fields.size(); j++) {
                        if (used[j]) continue;
                        java.lang.reflect.Field f = fields.get(j);
                        if (f.getType() != pt[i]) continue;
                        used[j] = true;
                        Object v = f.get(brush);
                        if (v instanceof java.util.List) {
                            java.util.List<Object> copy =
                                    new java.util.ArrayList<Object>();
                            for (Object e : (java.util.List<?>) v) {
                                if (e instanceof Long) {
                                    if (((Long) e).longValue() != 0L) {
                                        changed = true;
                                    }
                                    copy.add(Long.valueOf(0L));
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
            Glass.warnOnce("muse-bottom-base-brush-clear",
                    "Muse:底部底色带渐变整份压透明拷贝失败 " + t);
        }
        return null;
    }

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
            // 五页底色真层复查（0.2.191）：量真可见层——内容层底
            // 到没到屏底。23:42 真机整页层 #FF050505 铺满 0-2772、
            // 内容层只到 2577，差的 195px（60dp 原生底部留白）
            // 就是 Dock 下方露出的底色带；旧代码把整页层刷成页面
            // 同色就记「复查通过」，山口纠正五页底色都在——同色
            // 不算去除，刷色整套已删。真去除靠 X/190.A00 清零
            // contentBottomPadding（见 hookTabRootContentPadding），
            // 这里只验真：内容层底停在屏底上方就警告没去净并报
            // 露出条高；整屏不透明层出现第 2 个（内容层铺满）才
            // 记复查通过。整页层本身不压不刷（压了露窗口）。
            if (brush == null && color instanceof Long
                    && (((Long) color).longValue() & 0x3FL) == 0L
                    && (((Long) color).longValue() >>> 56) == 0xFFL
                    && rect.top <= 4f * density
                    && rect.height() >= screenH * 0.5f) {
                long c = ((Long) color).longValue();
                if (rect.bottom >= screenH - 2) {
                    FULLSCREEN_NODES.add(node);
                    int layers = FULLSCREEN_NODES.size();
                    if (layers >= 2 && BOTTOM_BASE_SEEN.add(
                            "content-fullscreen|" + desc)) {
                        Glass.log("Muse:五页底色真层复查通过"
                                + " 内容层底=" + rect.bottom + "/" + screenH
                                + " 露出底条=0px 整屏不透明层=" + layers
                                + "个 " + desc);
                    } else if (layers < 2 && BOTTOM_BASE_SEEN.add(
                            "fullpage-only|" + desc)) {
                        Glass.log("Muse:整页层在 内容层还没铺到屏底"
                                + "（等内容层实测判底条） " + desc);
                    }
                    return true;
                }
                if (rect.bottom >= screenH - 140f * density
                        && rect.bottom <= screenH - 20f * density) {
                    LAST_PAGE_COLOR = c;
                    int strip = screenH - rect.bottom;
                    if (BOTTOM_BASE_SEEN.add(
                            "content-short|" + rect.bottom + "|" + c)) {
                        Glass.warn("Muse:五页底色没去净 内容层底="
                                + rect.bottom + "/" + screenH
                                + " 露出底条=" + strip + "px（约"
                                + Math.round(strip / density) + "dp）"
                                + " 页面色=" + colorDesc(Long.valueOf(c))
                                + " 内容层矩形=" + rect.left + "," + rect.top
                                + "-" + rect.right + "," + rect.bottom);
                    }
                    return true;
                }
            }
            if (BOTTOM_BASE_SEEN.add("skip|" + desc)) {
                Glass.log("Muse:底部底色候选未压（高度不是底色带量级，"
                        + "整页层不乱压） " + desc);
            }
            return false;
        }
        boolean known = BOTTOM_BASE_NODES.contains(node);
        boolean changed = false;
        if (brush == null && color instanceof Long
                && ((Long) color).longValue() == 0L) {
            if (known && BOTTOM_BASE_SEEN.add("verified-strip|" + desc)) {
                Glass.log("Muse:底部底色带复查通过（渐变已摘仍透明） "
                        + desc);
            }
            return true;
        }
        if (brush != null) {
            Object cleared = clearBrushTransparent(brush);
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
            } else if (known && brushColorsAllZero(brush)) {
                // 已压过的渐变色标已全透明，不再改动=复查通过。
                if (BOTTOM_BASE_SEEN.add("verified-brush|" + desc)) {
                    Glass.log("Muse:底部底色带复查通过（渐变仍透明） " + desc);
                }
            } else {
                // 拷贝仍认不出就摘掉渐变并把纯色压 0：节点绘制
                // brush 在用 brush、brush 空用纯色，两头都透明
                // 这一帧就不画底色，不再只记警告留着底色。
                if (!NODE_ORIG_BRUSH.containsKey(node)) {
                    NODE_ORIG_BRUSH.put(node, brush);
                }
                boolean stripBrush = setFieldOf(node, "A03", null);
                boolean stripColor = setFieldOf(node, "A01",
                        Long.valueOf(0L));
                changed = stripBrush && stripColor;
                if (changed) {
                    Glass.log("Muse:底部底色带渐变拷贝认不出 已摘渐变"
                            + "纯色压0兜底 " + desc);
                } else {
                    Glass.warnOnce("muse-bottom-base-brush-" + desc,
                            "Muse:底部底色带渐变摘不掉 压透明没生效 "
                                    + desc);
                }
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

    /**
     * 节点 coordinator 只认基类 X.3sb 的 A05（类型 X.3sN，官方包
     * 21.0.0.28.138 核对）。子类 X.39q 自己也有个 A05（类型 X.3Ru，
     * outline 缓存，矩形形状时为空），按字段名从子类往上找会先撞到
     * 它、读出空——18:53 真机日志「A05为空」就是读错了这一层，
     * 不是 coordinator 真的没有。按声明类+类型认，不按名字猜。
     */
    private static Object coordinatorOf(Object node) {
        for (Class<?> c = node.getClass(); c != null && c != Object.class;
             c = c.getSuperclass()) {
            if (!"X.3sb".equals(c.getName())) continue;
            try {
                java.lang.reflect.Field f = c.getDeclaredField("A05");
                if (!"X.3sN".equals(f.getType().getName())) return null;
                f.setAccessible(true);
                return f.get(node);
            } catch (Throwable ignored) {
                return null;
            }
        }
        return null;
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
        Object coord = coordinatorOf(node);
        if (coord == null) {
            Glass.warnOnce("muse-bottom-base-coord-null",
                    "Muse:背景节点基类coordinator为空 底部底色带矩形量不到"
                            + " 节点类=" + node.getClass().getName()
                            + " 颜色=" + colorDesc(fieldOf(node, "A01")));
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
        // 只认底部底色带：整宽贴边落在 Dock 带才压透明。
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
