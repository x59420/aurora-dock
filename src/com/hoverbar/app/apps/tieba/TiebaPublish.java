package com.hoverbar.app.apps.tieba;

import com.hoverbar.app.Hooks;
import com.hoverbar.app.Glass;

import android.os.SystemClock;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;


/**
 * 贴吧中间那颗「+」—— 0.1.48 重写。
 *
 * 目标：让宿主的发布键从底栏中间搬到首页右上角。
 *
 * 参考项目（ForbidAd4TieBa）的做法是 hook 实验管理器
 * {@code com.baidu.tbadk.abtest.ABTestDisableConfigManager} 的
 * {@code isHit(String)} / {@code isHitOnce(String)}，让
 * {@code 22.12_publish_button_right_top} 这个 key 恒返回「没被禁用」，
 * 宿主就按实验把发布键挪到右上角。
 *
 * 0.1.47 照着做了但没生效，两个硬伤：
 * <ol>
 *   <li>用默认 ClassLoader 去 Class.forName —— 模块类跑在模块自己的 loader 里，
 *       宿主那个类根本不在上面，必定抛 ClassNotFoundException；</li>
 *   <li>{@code done = true} 写在 try 之前 —— 第一次失败就永久放弃，
 *       之后再也不会尝试，连「晚一点类加载好了再挂」的机会都没有。</li>
 * </ol>
 *
 * 现在改成：
 * <ul>
 *   <li>用宿主进程真正的 ClassLoader（{@code LoadPackageParam.classLoader}）；</li>
 *   <li>额外监听 ClassLoader.loadClass，那个类一被加载就当场挂上去，
 *       保证在宿主的实验判定调用之前我们就位；</li>
 *   <li>失败不置「已完成」，只按时间节流重试；</li>
 *   <li>只认这一个 key，别的实验一律原样放行；任何异常都吞掉，绝不连累宿主。</li>
 * </ul>
 */
final class TiebaPublish {

    /** 贴吧自己的实验开关名：打开后发布键落到右上角。 */
    private static final String KEY = "22.12_publish_button_right_top";

    /** 实验管理器（贴吧自家 abtest sdk）。 */
    private static final String CLS = "com.baidu.tbadk.abtest.ABTestDisableConfigManager";

    // 契约解析后的实际类名（改名时与写死常量不同）；loadClass 监听认这两个名。
    private static volatile String resolvedCls = CLS;

    private static volatile ClassLoader loader;
    private static volatile boolean hooked;
    private static volatile boolean installing;
    private static volatile boolean watching;
    private static volatile long lastTry;

    /**
     * @param cl 宿主进程的 ClassLoader；拿不到就传 null，后面还有机会补。
     */
    static void install(ClassLoader cl) {
        if (cl == null || hooked || installing) return;
        // 性能优化（冷启动）：DexContract 已知名落空要枚举全 DEX，
        // 主线程同步会堵首帧/首次点击，整段移后台守护线程（同番茄口径）。
        installing = true;
        final ClassLoader fcl = cl;
        Thread t = new Thread(new Runnable() {
            @Override public void run() {
                try { installSync(fcl); } finally { installing = false; }
            }
        }, "hoverbar-tb-dex");
        t.setDaemon(true);
        t.start();
    }

    private static void installSync(ClassLoader cl) {
        if (cl != null) loader = cl;
        watchLoading();
        hookNow();
    }

    /**
     * 贴吧那个实验类可能在很早的时机就被另一条代码路径初始化。
     * 监听 class 加载，命中就当场 hook —— 这是能拿到的最早时机。
     */
    private static void watchLoading() {
        if (watching) return;
        watching = true;
        try {
            for (java.lang.reflect.Method hb$43 : ClassLoader.class.getDeclaredMethods()) { if (!hb$43.getName().equals("loadClass")) continue; Hooks.hook(hb$43).intercept(chain -> {
                Object[] args = chain.getArgs().toArray();
                Object[] res = new Object[1];
                boolean[] skip = new boolean[1];
                res[0] = chain.proceed(args);
                After: {
                    
                    try {
                        if (args == null || args.length == 0) break After;
                        Object name = args[0];
                        if (!(name instanceof String)
                            || !(CLS.equals(name) || resolvedCls.equals(name))) break After;
                        Object out = res[0];
                        if (!(out instanceof Class)) break After;
                        hookClass((Class<?>) out);
                    } catch (Throwable ignored) {
                    }
                    
                }
                return res[0];
            }); };
        } catch (Throwable t) {
            Glass.warnOnce("tieba-publish-watch", "Dock:贴吧实验类监听没挂上 " + t);
        }
    }

    private static void hookNow() {
        if (hooked) return;
        long now = SystemClock.uptimeMillis();
        if (lastTry != 0L && now - lastTry < 1500L) return;
        lastTry = now;
        ClassLoader cl = loader;
        try {
            // 已知名快路；改名后契约反推：tbadk abtest 包 + 简单名
            // + 至少两个静态 isHit*(String)->boolean 判定方法门控。
            // 解析到的新名同步进 loadClass 监听，晚加载也认。
            Class<?> cls = cl != null
                    ? TiebaDexContract.resolve(cl, TiebaDexContract.Contract
                            .builder("tieba-abtest-manager")
                            .known(CLS)
                            .prefixes("com.baidu.tbadk.abtest", "com.baidu.tbadk",
                                    "com.baidu")
                            .simple("ABTestDisableConfigManager")
                            .simpleContains("ABTest", "DisableConfig")
                            .staticMethodPrefix("isHit", "boolean", 2,
                                    "java.lang.String")
                            .build())
                    : Class.forName(CLS);
            if (cls == null) throw new ClassNotFoundException(CLS);
            resolvedCls = cls.getName();
            hookClass(cls);
        } catch (Throwable t) {
            // 这个版本里没有 / 还没加载：保持原样，中间那颗继续由几何压制兜底。
            Glass.warnOnce("tieba-publish", "Dock:贴吧发布键开关没找到，跳过 " + t);
        }
    }

    /**
     * 把「判定方法」逐个挂上：名字以 isHit 开头、至少一个 String 参数、返回 boolean、静态。
     *
     * 比参考项目多放宽一点（参数个数 1~2、只要求第一个是 String），
     * 贴吧改签名时不用重新发版。命中 key 就返回 false = 这个实验没被禁用 = 生效。
     */
    private static void hookClass(Class<?> cls) {
        if (cls == null || hooked) return;
        int ok = 0;
        Method[] all;
        try {
            all = cls.getDeclaredMethods();
        } catch (Throwable t) {
            return;
        }
        for (Method m : all) {
            try {
                if (!m.getName().startsWith("isHit")) continue;
                if (!Modifier.isStatic(m.getModifiers())) continue;
                if (m.getReturnType() != boolean.class) continue;
                Class<?>[] ps = m.getParameterTypes();
                if (ps.length < 1 || ps.length > 2) continue;
                if (ps[0] != String.class) continue;
                m.setAccessible(true);
                Hooks.hook(m).intercept(chain -> {
                    Object[] args = chain.getArgs().toArray();
                    Object[] res = new Object[1];
                    boolean[] skip = new boolean[1];
                    Before: {
                        
                        try {
                            if (args == null || args.length == 0) break Before;
                            Object k = args[0];
                            if (k instanceof String && KEY.equals(k)) {
                                // false = 这个实验「没被禁用」= 发布键去右上角。
                                res[0] = Boolean.FALSE;
                                skip[0] = true;
                            }
                        } catch (Throwable ignored) {
                        }
                        
                    }
                    if (!skip[0]) res[0] = chain.proceed(args);
                    return res[0];
                });
                ok++;
            } catch (Throwable ignored) {
            }
        }
        if (ok > 0) {
            hooked = true;
            Glass.log("Dock:贴吧发布键已交给右上角（实验 " + KEY + "，" + ok + " 个判定）");
        }
    }

    private TiebaPublish() {
    }
}
