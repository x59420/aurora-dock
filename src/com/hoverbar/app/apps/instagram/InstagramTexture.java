package com.hoverbar.app.apps.instagram;

import com.hoverbar.app.Hooks;
import android.view.SurfaceView;
import android.view.TextureView;
import android.view.View;
import android.view.ViewGroup;

import com.hoverbar.app.Glass;


/**
 * Instagram 视频输出切 TextureView（拨宿主自己的休眠开关）。
 *
 * 官方包 459.0.0.47.68 取证：Reels 的 Groot 播放器选面逻辑是
 * SurfaceView 为 MobileConfig 白名单 opt-in，不命中走 TextureView；
 * 而容器 enforce 标志无条件压过 MC、必走 Texture。三个保留名视频
 * 容器都实现 getEnforceTextureView()（默认 false，setter 全包零
 * 调用方，是休眠开关），唯一调用方就是播放器选面处。hook 它返回
 * true，宿主自己走 ReuseTextureView 分支，生命周期/预热/复用全是
 * 宿主的。ExoPlayer setter 已改名且 Groot 不调，那条路走不通。
 *
 * 三家容器 feed/快拍/Reels 共用，全拨即所有视频面变 TextureView，
 * Dock 模糊处处受益。自校验：拨后延迟扫容器子树，有 TextureView
 * 记成功、只有 SurfaceView 连错 5 次停拨回落帧捕获（HDR 可能被
 * 宿主压回 Surface，单次不算失败证据）。
 */
final class InstagramTexture {

    private static final String[] CONTAINERS = {
            "com.instagram.ui.widget.framelayout.MediaFrameLayout",
            "com.instagram.ui.simplevideolayout.SimpleVideoLayout",
            "com.instagram.ui.widget.roundedcornerlayout.RoundedCornerFrameLayout",
    };

    private static volatile boolean hooked;
    private static volatile boolean installing;
    private static volatile boolean disabled;
    private static int fails;
    private static boolean okLogged;

    private InstagramTexture() {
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
        }, "hoverbar-ig-dex");
        t.setDaemon(true);
        t.start();
    }

    private static void installSync(ClassLoader cl) {
        if (cl == null || hooked) return;
        int count = 0;
        for (String name : CONTAINERS) {
            try {
                // 已知名快路；改名后契约反推：instagram ui 包 + 简单名
                // + ViewGroup 父类 + getEnforceTextureView() 签名门控，
                // 并排除同族另两个容器防串认（同签名同包）。
                String simple = name.substring(name.lastIndexOf('.') + 1);
                Class<?> container = InstagramDexContract.resolve(cl,
                        InstagramDexContract.Contract.builder("instagram-" + simple)
                                .known(name)
                                .prefixes("com.instagram.ui", "com.instagram")
                                .simple(simple)
                                .extendsName("android.view.ViewGroup")
                                .method("getEnforceTextureView", "boolean")
                                .excludeNames(CONTAINERS)
                                .build());
                if (container == null) throw new ClassNotFoundException(name);
                for (java.lang.reflect.Method hb$75 : container.getDeclaredMethods()) { if (!hb$75.getName().equals("getEnforceTextureView")) continue; Hooks.hook(hb$75).intercept(chain -> {
                    Object[] args = chain.getArgs().toArray();
                    Object[] res = new Object[1];
                    boolean[] skip = new boolean[1];
                    res[0] = chain.proceed(args);
                    After: {
                        
                        try {
                            if (disabled) break After;
                            { res[0] = true; break After; };
                            if (chain.getThisObject() instanceof ViewGroup) {
                                ViewGroup group = (ViewGroup) chain.getThisObject();
                                group.postDelayed(() -> verify(group), 1000);
                            }
                        } catch (Throwable ignored) {
                        }
                        
                    }
                    return res[0];
                }); };
                count++;
            } catch (Throwable t) {
                Glass.log("Dock:InstagramTexture 容器锚点未挂上 " + name + " " + t);
            }
        }
        hooked = count > 0;
        if (hooked) {
            Glass.log("Dock:InstagramTexture 锚点已挂 " + count + " 个容器");
        }
    }

    private static void verify(ViewGroup group) {
        try {
            if (disabled) return;
            boolean[] found = new boolean[2];
            scan(group, found);
            if (found[0]) {
                fails = 0;
                if (!okLogged) {
                    okLogged = true;
                    Glass.log("Dock:InstagramTexture 已切TextureView");
                }
            } else if (found[1] && ++fails >= 5) {
                disabled = true;
                Glass.log("Dock:InstagramTexture 拨完仍是SurfaceView，停拨回落帧捕获");
            }
        } catch (Throwable ignored) {
        }
    }

    private static void scan(View view, boolean[] found) {
        if (view instanceof TextureView) found[0] = true;
        if (view instanceof SurfaceView) found[1] = true;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                scan(group.getChildAt(i), found);
            }
        }
    }
}
