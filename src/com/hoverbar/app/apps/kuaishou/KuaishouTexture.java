package com.hoverbar.app.apps.kuaishou;

import com.hoverbar.app.Hooks;
import io.github.libxposed.api.XposedInterface;
import android.view.SurfaceView;
import android.view.TextureView;
import android.view.View;
import android.view.ViewGroup;

import com.hoverbar.app.Glass;

import java.lang.reflect.Method;
import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;


/**
 * 快手视频输出钉 TextureView。
 *
 * 本地包取证：feed/精选默认已是 TextureView（PlayerKitContentFrame
 * type=1，TextureViewProxy），只有 HDR 被主动拨成 type=2 SurfaceView；
 * 但默认值来自可下发配置 KEY_DEFAULT_CONTENT_FRAME_TYPE，服务端把默认
 * 翻成 2 时整页就退回 SurfaceView、玻璃只能帧捕获。所以这里把
 * setSurfaceType(0)（「用默认」哨兵）钉成 1（Texture），参数 2 原样
 * 放行保 HDR。不拨 setContentSurfaceTypeInternal，避免把 HDR 的
 * reason 仲裁一并压成 Texture。
 *
 * 锚点全是保留名：PlayerKitContentFrame.setSurfaceType(int)，
 * int 语义由保留名枚举 SurfaceTypeReport 实锤（DEFAULT=0 /
 * TEXTURE_VIEW=1 / SURFACE_VIEW=2）。自校验：拨后子 View 里有
 * TextureView 记成功、只有 SurfaceView 连错 3 次停拨回落帧捕获。
 */
final class KuaishouTexture {

    private static final String CONTENT_FRAME =
            "com.kwai.framework.player.ui.impl.PlayerKitContentFrame";

    private static volatile boolean hooked;
    private static volatile boolean installing;
    private static volatile boolean disabled;
    private static int fails;
    private static boolean okLogged;
    private static final Set<XposedInterface.Chain> marked =
            Collections.synchronizedSet(
                    Collections.newSetFromMap(new WeakHashMap<>()));

    private KuaishouTexture() {
    }

    /** 平台层在入口与 Application 建好后各调一次，重复调用无害。 */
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
        }, "hoverbar-ks-dex");
        t.setDaemon(true);
        t.start();
    }

    private static void installSync(ClassLoader cl) {
        if (cl == null || hooked) return;
        try {
            // 已知名快路；改名后契约反推：kwai player 包 + 简单名
            // + ViewGroup 父类 + setSurfaceType(int) 签名门控。
            Class<?> frame = KuaishouDexContract.resolve(cl,
                    KuaishouDexContract.Contract.builder("kuaishou-content-frame")
                            .known(CONTENT_FRAME)
                            .prefixes("com.kwai.framework.player", "com.kwai")
                            .simple("PlayerKitContentFrame")
                            .simpleContains("ContentFrame")
                            .extendsName("android.view.ViewGroup")
                            .method("setSurfaceType", "void", "int")
                            .build());
            if (frame == null) throw new ClassNotFoundException(CONTENT_FRAME);
            Method set = frame.getMethod("setSurfaceType", int.class);
            Hooks.hook(set).intercept(chain -> {
                Object[] args = chain.getArgs().toArray();
                Object[] res = new Object[1];
                boolean[] skip = new boolean[1];
                Before: {
                    
                    try {
                        if (disabled) break Before;
                        if (Integer.valueOf(0).equals(args[0])) {
                            args[0] = 1;
                            marked.add(chain);
                        }
                    } catch (Throwable ignored) {
                    }
                    
                }
                if (!skip[0]) res[0] = chain.proceed(args);
                After: {
                    
                    try {
                        if (!marked.remove(chain)) break After;
                        if (disabled || !(chain.getThisObject() instanceof ViewGroup)) break After;
                        ViewGroup group = (ViewGroup) chain.getThisObject();
                        boolean hasTexture = false;
                        boolean hasSurface = false;
                        for (int i = 0; i < group.getChildCount(); i++) {
                            View child = group.getChildAt(i);
                            if (child instanceof TextureView) hasTexture = true;
                            if (child instanceof SurfaceView) hasSurface = true;
                        }
                        if (hasTexture) {
                            fails = 0;
                            if (!okLogged) {
                                okLogged = true;
                                Glass.log("Dock:快手Texture 已钉TextureView");
                            }
                        } else if (hasSurface && ++fails >= 3) {
                            // 只验我们钉过的调用（HDR 的 2 不进 marked）。
                            disabled = true;
                            Glass.log("Dock:快手Texture 拨完仍是SurfaceView，停拨回落帧捕获");
                        }
                    } catch (Throwable ignored) {
                    }
                    
                }
                return res[0];
            });
            hooked = true;
            Glass.log("Dock:快手Texture 锚点已挂 setSurfaceType(0->1)");
        } catch (Throwable t) {
            Glass.log("Dock:快手Texture 锚点未挂上，回落帧捕获 " + t);
        }
    }
}
