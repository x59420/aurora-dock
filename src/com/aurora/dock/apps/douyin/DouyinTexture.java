package com.aurora.dock.apps.douyin;

import android.content.Context;
import android.content.ContextWrapper;
import android.view.TextureView;
import android.view.View;
import android.view.ViewGroup;

import com.aurora.dock.DexContract;
import com.aurora.dock.Glass;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

/**
 * 抖音视频输出切原生 TextureView（不写死版本/混淆名版）。
 *
 * 背景：SurfaceView 的画面不在普通 GPU 场景里，玻璃采样只能靠帧捕获
 * （SurfaceControl/PixelCopy 回读，约 12fps、翻页/长按动画时是过期画面）。
 * TextureView 的画面在场景里，backdrop 直接模糊活画面，零回读。
 * 播放器自己有两条输出分支，工厂的 boolean 参数选 Surface/Texture，
 * 我们只把这个参数拨到 Texture 那边，播放器自己的生命周期一概不碰。
 *
 * 不写死的做法（混淆名每版都变，写死一更新就失效）：
 * <ul>
 *   <li>锚点只用保留名：{@code FeedVideoPlayerView}（feed 播放器）、
 *       {@code LivePlayerView}（直播预览）、枚举常量
 *       {@code KEEP_TEXTURE_RENDER_VIEW}、输出接口的 {@code getView()}。</li>
 *   <li>工厂类靠结构找：挂 FeedVideoPlayerView 构造，构造完从实例字段里
 *       找到输出对象（带 getView() 的那个），它的类就是工厂类；再在该类里
 *       按签名找静态工厂方法 {@code (ViewGroup, boolean) -> 输出类型}。</li>
 *   <li>只拨 feed 自己的调用：工厂被很多页面共用，调用栈里有
 *       FeedVideoPlayerView、且父容器在 MainActivity 下才拨参数，
 *       别的页面（短剧中心/直播间等）原样放行。</li>
 *   <li>自校验回落：拨完看产出的 View 是不是 TextureView，不是就计数，
 *       连错 3 次自动停用拨参数，回到帧捕获兜底；任何一步找不到锚点
 *       都只是不生效，绝不连累宿主。</li>
 * </ul>
 *
 * 代价：第一个播放器构造完才认到工厂，它自己仍是 SurfaceView；
 * 后续新建/重建的播放器走 Texture。日志「Dock:抖音Texture」一行
 * 能看出认没认到、拨没拨成（41.6.0 真机验证就看这行）。
 */
final class DouyinTexture {

    private static final String FEED_PLAYER =
            "com.ss.android.ugc.aweme.feed.ui.FeedVideoPlayerView";
    private static final String LIVE_PLAYER =
            "com.bytedance.android.livesdkapi.roomplayer.LivePlayerView";
    private static final String MAIN_ACTIVITY =
            "com.ss.android.ugc.aweme.main.MainActivity";
    private static final String SPLASH_ACTIVITY =
            "com.ss.android.ugc.aweme.splash.SplashActivity";

    // 契约解析后的实际类名（改名时与写死常量不同），热路径只读不解析。
    private static volatile String feedPlayerName = FEED_PLAYER;
    private static volatile String mainActivityName = MAIN_ACTIVITY;
    private static volatile String splashActivityName = SPLASH_ACTIVITY;

    private static volatile boolean feedHooked;
    private static volatile boolean factoryHooked;
    private static volatile boolean liveHooked;
    /** 自校验连错到上限就停拨，帧捕获兜底照常。 */
    private static volatile boolean feedDisabled;
    private static volatile boolean liveDisabled;
    private static int feedFails;
    private static int liveFails;
    private static boolean feedOkLogged;
    private static boolean liveOkLogged;

    /** 本次工厂调用是我们marked的（after 里验产出）。 */
    private static final Set<XC_MethodHook.MethodHookParam>marked =
            Collections.synchronizedSet(
                    Collections.newSetFromMap(new WeakHashMap<>()));

    private DouyinTexture() {
    }

    /** 平台层在入口与 Application 建好后各调一次，重复调用无害。 */
    static void install(ClassLoader cl) {
        if (cl == null) return;
        try {
            installFeed(cl);
        } catch (Throwable t) {
            Glass.log("Dock:抖音Texture feed锚点未挂上，回落帧捕获 " + t);
        }
        try {
            installLive(cl);
        } catch (Throwable t) {
            Glass.log("Dock:抖音Texture 直播锚点未挂上，回落帧捕获 " + t);
        }
    }

    // ---- feed ----

    private static void installFeed(ClassLoader cl) throws Throwable {
        if (feedHooked) return;
        // 已知名快路；改名后按契约反推：feed 包 + 简单名 + ViewGroup 父类
        // + 字段里带 getView() 输出对象（工厂发现的前提结构）四信号门控。
        Class<?> feed = DexContract.resolve(cl, DexContract.Contract.builder("douyin-feed-player")
                .known(FEED_PLAYER)
                .prefixes("com.ss.android.ugc.aweme.feed", "com.ss.android.ugc.aweme")
                .simple("FeedVideoPlayerView")
                .simpleContains("VideoPlayerView")
                .extendsName("android.view.ViewGroup")
                .verifier(DouyinTexture::hasOutputField)
                .build());
        if (feed == null) throw new ClassNotFoundException(FEED_PLAYER);
        feedPlayerName = feed.getName();
        // 调用栈/上下文比对用的名字同样走契约（解析不到保写死名，旧行为）。
        mainActivityName = DexContract.resolveName(cl,
                DexContract.Contract.builder("douyin-main-activity")
                        .known(MAIN_ACTIVITY)
                        .prefixes("com.ss.android.ugc.aweme.main", "com.ss.android.ugc.aweme")
                        .simple("MainActivity")
                        .extendsName("android.app.Activity")
                        .build());
        splashActivityName = DexContract.resolveName(cl,
                DexContract.Contract.builder("douyin-splash-activity")
                        .known(SPLASH_ACTIVITY)
                        .prefixes("com.ss.android.ugc.aweme.splash", "com.ss.android.ugc.aweme")
                        .simple("SplashActivity")
                        .extendsName("android.app.Activity")
                        .build());
        XposedBridge.hookAllConstructors(feed, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                try {
                    discoverFactory(param.thisObject);
                } catch (Throwable t) {
                    Glass.log("Dock:抖音Texture 工厂发现失败，回落帧捕获 " + t);
                }
            }
        });
        feedHooked = true;
        Glass.log("Dock:抖音Texture feed锚点已挂，等首个播放器认工厂");
    }

    /** 契约校验：类（含父类）有非静态字段，其类型带 getView()->View。 */
    private static boolean hasOutputField(Class<?> playerClass) {
        for (Class<?> c = playerClass; c != null; c = c.getSuperclass()) {
            for (Field f : c.getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers())) continue;
                if (hasGetView(f.getType())) return true;
            }
        }
        return false;
    }

    /**
     * 从播放器实例里认工厂：字段值带 getView() 的就是输出对象，
     * 它的类里签名 (ViewGroup, boolean) 的静态方法就是工厂。
     */
    private static synchronized void discoverFactory(Object player) throws Throwable {
        if (factoryHooked || player == null) return;
        Object output = null;
        Class<?> c = player.getClass();
        while (c != null && output == null) {
            for (Field f : c.getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers())) continue;
                Object v;
                try {
                    f.setAccessible(true);
                    v = f.get(player);
                } catch (Throwable ignored) {
                    continue;
                }
                if (v != null && hasGetView(v.getClass())) {
                    output = v;
                    break;
                }
            }
            c = c.getSuperclass();
        }
        if (output == null) {
            Glass.log("Dock:抖音Texture 播放器里没找到输出对象，回落帧捕获");
            return;
        }
        Class<?> factoryClass = output.getClass();
        Method factory = null;
        for (Method m : factoryClass.getDeclaredMethods()) {
            if (!Modifier.isStatic(m.getModifiers())) continue;
            Class<?>[] p = m.getParameterTypes();
            if (p.length != 2 || p[0] != ViewGroup.class || p[1] != boolean.class) continue;
            if (!m.getReturnType().isAssignableFrom(factoryClass)
                    && !factoryClass.isAssignableFrom(m.getReturnType())) continue;
            factory = m;
            break;
        }
        if (factory == null) {
            Glass.log("Dock:抖音Texture 工厂签名没找到（" + factoryClass.getName()
                    + "），回落帧捕获");
            return;
        }
        XposedBridge.hookMethod(factory, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                try {
                    if (feedDisabled) return;
                    if (!(param.args[0] instanceof ViewGroup)) return;
                    if (!Boolean.TRUE.equals(param.args[1])) return;
                    if (!fromFeedPlayer()) return;
                    if (!inMainActivity(((ViewGroup) param.args[0]).getContext())) return;
                    param.args[1] = false;
                    marked.add(param);
                } catch (Throwable ignored) {
                }
            }

            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                try {
                    if (!marked.remove(param)) return;
                    View v = outputView(param.getResult());
                    if (v instanceof TextureView) {
                        feedFails = 0;
                        if (!feedOkLogged) {
                            feedOkLogged = true;
                            Glass.log("Dock:抖音Texture feed已切TextureView "
                                    + v.getClass().getName());
                        }
                    } else if (++feedFails >= 3) {
                        feedDisabled = true;
                        Glass.log("Dock:抖音Texture 拨完产出不是TextureView（"
                                + (v == null ? "null" : v.getClass().getName())
                                + "），停拨回落帧捕获");
                    }
                } catch (Throwable ignored) {
                }
            }
        });
        factoryHooked = true;
        Glass.log("Dock:抖音Texture 工厂已认到 " + factoryClass.getName()
                + "." + factory.getName() + "(ViewGroup,boolean)");
    }

    private static boolean hasGetView(Class<?> c) {
        try {
            Method m = c.getMethod("getView");
            return View.class.isAssignableFrom(m.getReturnType());
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static View outputView(Object output) {
        if (output == null) return null;
        try {
            Object v = output.getClass().getMethod("getView").invoke(output);
            return v instanceof View ? (View) v : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** 工厂共用，只拨 feed 播放器自己那条调用链。 */
    private static boolean fromFeedPlayer() {
        for (StackTraceElement e : Thread.currentThread().getStackTrace()) {
            if (feedPlayerName.equals(e.getClassName())) return true;
        }
        return false;
    }

    private static boolean inMainActivity(Context context) {
        Context cur = context;
        for (int i = 0; i < 12 && cur != null; i++) {
            String name = cur.getClass().getName();
            if (mainActivityName.equals(name) || splashActivityName.equals(name)) return true;
            if (!(cur instanceof ContextWrapper)) return false;
            Context base = ((ContextWrapper) cur).getBaseContext();
            if (base == cur) return false;
            cur = base;
        }
        return false;
    }

    // ---- 直播预览 ----

    /**
     * 直播预览播放器按 config 里的枚举选渲染面：把 SURFACE_VIEW 拨成
     * KEEP_TEXTURE_RENDER_VIEW，构造仍走宿主自己的。config 字段和枚举
     * 字段都靠结构认（枚举类型带 KEEP_TEXTURE_RENDER_VIEW 常量）。
     */
    private static void installLive(ClassLoader cl) throws Throwable {
        if (liveHooked) return;
        // 已知名快路；改名后契约反推：livesdkapi 包 + 简单名 + (Context)->View
        // 创建方法 + config 枚举带 KEEP_TEXTURE_RENDER_VIEW 的结构门控。
        Class<?> player = DexContract.resolve(cl, DexContract.Contract.builder("douyin-live-player")
                .known(LIVE_PLAYER)
                .prefixes("com.bytedance.android.livesdkapi", "com.bytedance.android")
                .simple("LivePlayerView")
                .simpleContains("LivePlayer")
                .methodShape("android.view.View", "android.content.Context")
                .verifier(DouyinTexture::hasKeepTextureConfig)
                .build());
        if (player == null) throw new ClassNotFoundException(LIVE_PLAYER);

        Field configField = null;
        Field modeField = null;
        Object keepTexture = null;
        for (Field f : player.getDeclaredFields()) {
            if (Modifier.isStatic(f.getModifiers())) continue;
            for (Field inner : f.getType().getDeclaredFields()) {
                if (!inner.getType().isEnum()) continue;
                Object found = enumConstant(inner.getType(), "KEEP_TEXTURE_RENDER_VIEW");
                if (found != null) {
                    configField = f;
                    modeField = inner;
                    keepTexture = found;
                    break;
                }
            }
            if (configField != null) break;
        }
        if (configField == null) {
            Glass.log("Dock:抖音Texture 直播config结构没认到，回落帧捕获");
            return;
        }
        configField.setAccessible(true);
        modeField.setAccessible(true);

        Method create = null;
        for (Method m : player.getDeclaredMethods()) {
            Class<?>[] p = m.getParameterTypes();
            if (p.length == 1 && Context.class.isAssignableFrom(p[0])
                    && View.class.isAssignableFrom(m.getReturnType())) {
                create = m;
                break;
            }
        }
        if (create == null) {
            Glass.log("Dock:抖音Texture 直播创建方法没认到，回落帧捕获");
            return;
        }

        final Field cfg = configField;
        final Field mode = modeField;
        final Object keep = keepTexture;
        XposedBridge.hookMethod(create, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                try {
                    if (liveDisabled) return;
                    if (!(param.args[0] instanceof Context)) return;
                    if (!inMainActivity((Context) param.args[0])) return;
                    Object config = cfg.get(param.thisObject);
                    if (config == null) return;
                    Object cur = mode.get(config);
                    if (cur instanceof Enum && "SURFACE_VIEW".equals(((Enum<?>) cur).name())) {
                        mode.set(config, keep);
                        marked.add(param);
                    }
                } catch (Throwable ignored) {
                }
            }

            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                try {
                    if (!marked.remove(param)) return;
                    Object r = param.getResult();
                    if (r instanceof TextureView) {
                        liveFails = 0;
                        if (!liveOkLogged) {
                            liveOkLogged = true;
                            Glass.log("Dock:抖音Texture 直播预览已切TextureView "
                                    + r.getClass().getName());
                        }
                    } else if (++liveFails >= 3) {
                        liveDisabled = true;
                        Glass.log("Dock:抖音Texture 直播拨完不是TextureView，停拨回落帧捕获");
                    }
                } catch (Throwable ignored) {
                }
            }
        });
        liveHooked = true;
        Glass.log("Dock:抖音Texture 直播锚点已挂 " + player.getName()
                + "." + create.getName() + "(Context)");
    }

    /** 契约校验：有字段，其类型内含枚举字段且枚举带 KEEP_TEXTURE_RENDER_VIEW。 */
    private static boolean hasKeepTextureConfig(Class<?> playerClass) {
        for (Field f : playerClass.getDeclaredFields()) {
            if (Modifier.isStatic(f.getModifiers())) continue;
            for (Field inner : f.getType().getDeclaredFields()) {
                if (inner.getType().isEnum()
                        && enumConstant(inner.getType(), "KEEP_TEXTURE_RENDER_VIEW") != null) {
                    return true;
                }
            }
        }
        return false;
    }

    private static Object enumConstant(Class<?> enumClass, String name) {
        Object[] constants = enumClass.getEnumConstants();
        if (constants == null) return null;
        for (Object o : constants) {
            if (o instanceof Enum && name.equals(((Enum<?>) o).name())) return o;
        }
        return null;
    }
}
