package com.hoverbar.app.apps.fanqie;

import com.hoverbar.app.Hooks;
import io.github.libxposed.api.XposedInterface;
import android.content.Context;

import com.hoverbar.app.Glass;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;


/**
 * 番茄短剧视频输出切 TextureView（双锚点，覆盖服务端 AB 分支）。
 *
 * 官方包 7.4.9.32 取证：短剧没有抖音的 FeedVideoPlayerView，走自有
 * shortvideo 组件，底层同是字节 TTVideoEngine。工厂三分支由保留名
 * ssconfig 决定，真机走哪条未知，所以两条都拨：
 * <ul>
 *   <li>主锚点：{@code com.ss.ttm.player.TTPlayerView} 构造的 viewType
 *       参数拨成 2（setupView 里 2→TTTextureView，其余→TTSurfaceView，
 *       宿主自带 Texture 分支）。只拨子类实例（短剧子类是全包唯一子类，
 *       避开 uniplayer 直构的那条），after 调保留名 isSurfaceView()
 *       自校验，连错 3 次停拨回落帧捕获。</li>
 *   <li>旧路覆盖：保留名 config {@code VideoViewConfig.enableSurfaceView}
 *       写成 false，工厂算出的结果恒为 Texture（旧路走 TextureView
 *       子类）。companion 类名混淆，从 VideoViewConfig 静态字段类型
 *       结构认出，hook 其返回 VideoViewConfig 的取值方法。</li>
 * </ul>
 * 锚点全是保留名，不依赖混淆的工厂/子类名；任一找不到只回落
 * 现有 SurfaceVideoSampler 帧捕获，绝不连累宿主。
 */
final class FanqieTexture {

    private static final String TT_PLAYER_VIEW = "com.ss.ttm.player.TTPlayerView";
    private static final String VIDEO_VIEW_CONFIG =
            "com.dragon.read.component.shortvideo.api.config.ssconfig.VideoViewConfig";

    private static volatile boolean hooked;
    private static volatile boolean installing;
    private static volatile boolean disabled;
    private static int fails;
    private static boolean okLogged;

    private static final Set<XposedInterface.Chain> marked =
            Collections.synchronizedSet(
                    Collections.newSetFromMap(new WeakHashMap<>()));

    private FanqieTexture() {
    }

    /** 平台层在入口与 Application 建好后各调一次，重复调用无害。 */
    static void install(ClassLoader cl) {
        if (cl == null || hooked || installing) return;
        // 冷启动卡顿/闪退嫌疑（2026-12-18 用户报刚打开好卡又闪退，日志未覆盖）：
        // installOwnHooks 在 handleLoadPackage 与 Application.onCreate 两处
        // 主线程同步调用，DexContract 已知名落空时要枚举全 DEX（预算 4 秒/契约，
        // 两契约串行），主线程能被堵数秒 = 冷启动卡/ANR 闪退。整段移后台线程：
        // 锚点晚挂几百毫秒无碍（短剧页构造播放器远在冷启动之后），行为口径不变。
        installing = true;
        final ClassLoader fcl = cl;
        Thread t = new Thread(new Runnable() {
            @Override public void run() {
                try { installSync(fcl); } finally { installing = false; }
            }
        }, "hoverbar-fanqie-texture");
        t.setDaemon(true);
        t.start();
    }

    private static void installSync(ClassLoader cl) {
        if (cl == null || hooked) return;
        long t0 = android.os.SystemClock.uptimeMillis();
        boolean any = false;
        try {
            any |= installPlayerView(cl);
        } catch (Throwable t) {
            Glass.log("Dock:番茄Texture TTPlayerView锚点未挂上，回落帧捕获 " + t);
        }
        try {
            any |= installConfig(cl);
        } catch (Throwable t) {
            Glass.log("Dock:番茄Texture config锚点未挂上，回落帧捕获 " + t);
        }
        hooked = any;
        Glass.log("Dock:番茄Texture 锚点安装耗时 "
                + (android.os.SystemClock.uptimeMillis() - t0) + "ms（后台线程）");
    }

    private static boolean installPlayerView(ClassLoader cl) throws Throwable {
        // 已知名快路；改名后契约反推：ttm 包 + 简单名 + ViewGroup 父类
        // + isSurfaceView() + (Context,…) 多参构造形状门控。
        final Class<?> playerView = FanqieDexContract.resolve(cl,
                FanqieDexContract.Contract.builder("fanqie-tt-player-view")
                        .known(TT_PLAYER_VIEW)
                        .prefixes("com.ss.ttm.player", "com.ss.ttm")
                        .simple("TTPlayerView")
                        .simpleContains("PlayerView")
                        .extendsName("android.view.ViewGroup")
                        .method("isSurfaceView", "boolean")
                        .ctorFirstParam("android.content.Context", 4)
                        .build());
        if (playerView == null) throw new ClassNotFoundException(TT_PLAYER_VIEW);
        int count = 0;
        for (Constructor<?> ctor : playerView.getDeclaredConstructors()) {
            Class<?>[] p = ctor.getParameterTypes();
            // (Context,int,float,int) / (Context,LifeCycleCallback,int,float,int)：
            // 首参 Context、第一个 int 就是 viewType。
            if (p.length < 4 || !Context.class.isAssignableFrom(p[0])) continue;
            int viewTypeIndex = -1;
            for (int i = 1; i < p.length; i++) {
                if (p[i] == int.class) {
                    viewTypeIndex = i;
                    break;
                }
            }
            if (viewTypeIndex < 0) continue;
            final int idx = viewTypeIndex;
            Hooks.hook(ctor).intercept(chain -> {
                Object[] args = chain.getArgs().toArray();
                Object[] res = new Object[1];
                boolean[] skip = new boolean[1];
                Before: {
                    
                    try {
                        if (disabled) break Before;
                        // 只拨短剧子类，uniplayer 直构 TTPlayerView 原样放行。
                        if (chain.getThisObject().getClass() == playerView) break Before;
                        if (!Integer.valueOf(2).equals(args[idx])) {
                            args[idx] = 2;
                            marked.add(chain);
                        }
                    } catch (Throwable ignored) {
                    }
                    
                }
                if (!skip[0]) res[0] = chain.proceed(args);
                After: {
                    
                    try {
                        if (!marked.remove(chain) || disabled) break After;
                        Object r = chain.getThisObject().getClass()
                                .getMethod("isSurfaceView").invoke(chain.getThisObject());
                        if (Boolean.FALSE.equals(r)) {
                            fails = 0;
                            if (!okLogged) {
                                okLogged = true;
                                Glass.log("Dock:番茄Texture 短剧已切TextureView");
                            }
                        } else if (++fails >= 3) {
                            disabled = true;
                            Glass.log("Dock:番茄Texture 拨完仍是SurfaceView，停拨回落帧捕获");
                        }
                    } catch (Throwable ignored) {
                    }
                    
                }
                return res[0];
            });
            count++;
        }
        if (count > 0) {
            Glass.log("Dock:番茄Texture TTPlayerView锚点已挂 " + count + " 个构造");
        }
        return count > 0;
    }

    /** 契约校验：静态字段类型里有零参返回自身类型的方法（companion 取值）。 */
    private static boolean hasCompanionGetter(Class<?> configClass) {
        for (Field f : configClass.getDeclaredFields()) {
            if (!Modifier.isStatic(f.getModifiers())) continue;
            for (Method m : f.getType().getDeclaredMethods()) {
                if (m.getReturnType() == configClass && m.getParameterTypes().length == 0) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean installConfig(ClassLoader cl) throws Throwable {
        // 已知名快路；改名后契约反推：shortvideo 包 + 简单名
        // + enableSurfaceView 布尔字段 + companion 取值结构门控。
        final Class<?> config = FanqieDexContract.resolve(cl,
                FanqieDexContract.Contract.builder("fanqie-video-view-config")
                        .known(VIDEO_VIEW_CONFIG)
                        .prefixes("com.dragon.read.component.shortvideo",
                                "com.dragon.read")
                        .simple("VideoViewConfig")
                        .simpleContains("VideoViewConfig")
                        .field("enableSurfaceView", "boolean")
                        .verifier(FanqieTexture::hasCompanionGetter)
                        .build());
        if (config == null) throw new ClassNotFoundException(VIDEO_VIEW_CONFIG);
        final Field enableSurface = config.getDeclaredField("enableSurfaceView");
        enableSurface.setAccessible(true);
        // companion 从静态字段类型结构认：字段类型的方法里有返回
        // VideoViewConfig 的那个就是取值方法。
        Method getter = null;
        for (Field f : config.getDeclaredFields()) {
            if (!Modifier.isStatic(f.getModifiers())) continue;
            for (Method m : f.getType().getDeclaredMethods()) {
                if (m.getReturnType() == config && m.getParameterTypes().length == 0) {
                    getter = m;
                    break;
                }
            }
            if (getter != null) break;
        }
        if (getter == null) {
            Glass.log("Dock:番茄Texture config取值方法没认到，回落帧捕获");
            return false;
        }
        Hooks.hook(getter).intercept(chain -> {
            Object[] args = chain.getArgs().toArray();
            Object[] res = new Object[1];
            boolean[] skip = new boolean[1];
            res[0] = chain.proceed(args);
            After: {
                
                try {
                    Object cfg = res[0];
                    if (cfg != null && Boolean.TRUE.equals(enableSurface.get(cfg))) {
                        enableSurface.set(cfg, false);
                        if (!okLogged) {
                            okLogged = true;
                            Glass.log("Dock:番茄Texture enableSurfaceView已拨false");
                        }
                    }
                } catch (Throwable ignored) {
                }
                
            }
            return res[0];
        });
        Glass.log("Dock:番茄Texture config锚点已挂 " + getter.getName());
        return true;
    }
}
