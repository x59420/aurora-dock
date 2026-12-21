package com.hoverbar.app.apps.youtube;

import com.hoverbar.app.Hooks;
import android.graphics.Canvas;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.SurfaceTexture;
import android.view.Surface;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.TextureView;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;

import com.hoverbar.app.Glass;

import java.lang.reflect.Field;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;


/**
 * YouTube Shorts 视频面换 TextureView（自建换面版）。
 *
 * 官方包 21.18.164 取证：观看播放器没有可拨的 Texture 分支——选面枚举
 * 里 TEXTURE 值存在，但工厂对它抛 UnsupportedOperationException，全包
 * 零引用；setVideoSurfaceView/setVideoTextureView 也不存在（ExoPlayer
 * 深度 fork+混淆，Player 只剩 setVideoSurface(Surface)）。
 * 所以只能自己换面：
 * <ul>
 *   <li>锚点只用保留名：ReelPlayerView / PlayerView 子树里的裸
 *       SurfaceView（精确类，子类面不碰）；子树里 SurfaceView 不止
 *       一个（双面/GL/安全面）一律不换，回落帧捕获。</li>
 *   <li>换面：原位摘下 SurfaceView、插入自建 TextureView（同
 *       LayoutParams）；SurfaceTexture 可用后 new Surface，伪造
 *       SurfaceHolder 喂给宿主原 callback 的 created/changed，
 *       播放器拿到 Surface 的路径与原生一致。callback 列表从原
 *       SurfaceView 的 mCallbacks 结构反射取得，不写混淆名。</li>
 *   <li>自校验：TextureView 收到 onSurfaceTextureUpdated 才算成功；
 *       3 秒没帧就把原 SurfaceView 装回、停用换面回落帧捕获。</li>
 * </ul>
 * 已知风险（未实测）：DRM 内容在非安全面可能黑屏/降质；翻页复用时
 * 面容器重建靠 addView 钩子跟上；PiP 复用同一 PlayerView 时换面仍在。
 */
final class YoutubeTexture {

    private static final String REEL_PLAYER_VIEW =
            "com.google.android.libraries.youtube.reel.internal.player.ReelPlayerView";
    private static final String PLAYER_VIEW =
            "com.google.android.libraries.youtube.player.ui.PlayerView";

    // 契约解析后的实际类名（改名时与写死常量不同），祖先链比对只读不解析。
    private static volatile String reelPlayerViewName = REEL_PLAYER_VIEW;
    private static volatile String playerViewName = PLAYER_VIEW;

    private static volatile boolean hooked;
    private static volatile boolean installing;
    private static volatile boolean disabled;
    private static boolean okLogged;
    private static long lastScanAt;
    private static final java.util.Set<String> DIAG =
            java.util.Collections.synchronizedSet(new java.util.HashSet<String>());

    private static void diag(String key, String msg) {
        if (DIAG.add(key)) Glass.log("Dock:YouTubeTexture " + msg);
    }

    /**
     * 主动扫描（Shorts 根绑定后每轮 tick 调，2 秒节流）：addView 钩子
     * 可能漏掉钩子挂上之前就进树、或从复用池直接挂回的视频面。
     * 根子树里的 SurfaceView 逐个尝试换面，判据仍在 swap 里。
     */
    static void scanRoot(View root) {
        if (root == null || disabled) return;
        long now = android.os.SystemClock.uptimeMillis();
        if (now - lastScanAt < 2000L) return;
        lastScanAt = now;
        try {
            ArrayDeque<View> q = new ArrayDeque<View>();
            q.add(root);
            int budget = 12000;
            while (!q.isEmpty() && budget-- > 0) {
                View v = q.poll();
                if (v == null) continue;
                if (v instanceof SurfaceView && v.isShown()) {
                    final SurfaceView sv = (SurfaceView) v;
                    sv.post(() -> swap(sv, 0));
                    continue;
                }
                if (v instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) v;
                    for (int i = g.getChildCount() - 1; i >= 0; i--) q.addFirst(g.getChildAt(i));
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private YoutubeTexture() {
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
        }, "hoverbar-yt-dex");
        t.setDaemon(true);
        t.start();
    }

    private static void installSync(ClassLoader cl) {
        if (cl == null || hooked) return;
        // 祖先链比对名走契约：已知名快路；改名后按包+简单名+ViewGroup
        // 父类反推。解析不到保写死名，下方简单名/资源 id 兜底照常。
        try {
            reelPlayerViewName = YoutubeDexContract.resolveName(cl,
                    YoutubeDexContract.Contract.builder("youtube-reel-player-view")
                            .known(REEL_PLAYER_VIEW)
                            .prefixes("com.google.android.libraries.youtube.reel",
                                    "com.google.android.libraries.youtube")
                            .simple("ReelPlayerView")
                            .simpleContains("ReelPlayer")
                            .extendsName("android.view.ViewGroup")
                            .build());
            playerViewName = YoutubeDexContract.resolveName(cl,
                    YoutubeDexContract.Contract.builder("youtube-player-view")
                            .known(PLAYER_VIEW)
                            .prefixes("com.google.android.libraries.youtube.player",
                                    "com.google.android.libraries.youtube")
                            .simple("PlayerView")
                            .extendsName("android.view.ViewGroup")
                            .excludeNames(REEL_PLAYER_VIEW)
                            .build());
        } catch (Throwable ignored) {
        }
        try {
            // 视频面是代码 addView 进 PlayerView 的，挂 addView 三参版
            // （其余重载都汇到这里），面一进树就排队换。
            for (java.lang.reflect.Method hb$319 : ViewGroup.class.getDeclaredMethods()) { if (!hb$319.getName().equals("addView")) continue; Hooks.hook(hb$319).intercept(chain -> {
                Object[] args = chain.getArgs().toArray();
                Object[] res = new Object[1];
                boolean[] skip = new boolean[1];
                res[0] = chain.proceed(args);
                After: {
                    
                    try {
                        if (disabled || args.length != 3) break After;
                        if (!(args[0] instanceof SurfaceView)) break After;
                        final SurfaceView surface = (SurfaceView) args[0];
                        // 子类面也认（0.2.32 真机无任何换面日志，精确类判据
                        // 可能把宿主的 SurfaceView 子类全挡了）；GL/安全面靠
                        // 类名排除，双面靠 countSurfaces 排除。
                        String cn = surface.getClass().getName();
                        if (cn.contains("GLSurface") || cn.contains("Secure")) {
                            diag("gl", "跳过 GL/安全面 " + cn);
                            break After;
                        }
                        if (!inPlayerView(surface)) {
                            diag("noplayer", "面不在播放器子树 " + cn);
                            break After;
                        }
                        diag("hit", "认到视频面 " + cn + "，尝试换 TextureView");
                        surface.post(() -> swap(surface, 0));
                    } catch (Throwable ignored) {
                    }
                    
                }
                return res[0];
            }); };
            hooked = true;
            Glass.log("Dock:YouTubeTexture 换面锚点已挂");
        } catch (Throwable t) {
            Glass.log("Dock:YouTubeTexture 锚点未挂上，回落帧捕获 " + t);
        }
    }

    private static boolean inPlayerView(View view) {
        ViewParent parent = view.getParent();
        for (int i = 0; i < 16 && parent instanceof View; i++) {
            View pv = (View) parent;
            String name = pv.getClass().getName();
            if (reelPlayerViewName.equals(name) || playerViewName.equals(name)) return true;
            String simple = pv.getClass().getSimpleName();
            if (simple.contains("ReelPlayer") || simple.equals("PlayerView")) return true;
            try {
                if (pv.getId() != View.NO_ID
                        && "reel_watch_player".equals(
                                pv.getResources().getResourceEntryName(pv.getId()))) return true;
            } catch (Throwable ignored) {
            }
            parent = parent.getParent();
        }
        return false;
    }

    /** 子树里 SurfaceView 总数（双面/GL 面不换的判据）。 */
    private static int countSurfaces(View root) {
        if (root instanceof SurfaceView) return 1;
        if (!(root instanceof ViewGroup)) return 0;
        ViewGroup group = (ViewGroup) root;
        int n = 0;
        for (int i = 0; i < group.getChildCount() && n <= 1; i++) {
            n += countSurfaces(group.getChildAt(i));
        }
        return n;
    }

    private static View playerRoot(View view) {
        ViewParent parent = view.getParent();
        View found = null;
        for (int i = 0; i < 16 && parent instanceof View; i++) {
            String name = ((View) parent).getClass().getName();
            String simple = ((View) parent).getClass().getSimpleName();
            if (playerViewName.equals(name) || simple.equals("PlayerView")) found = (View) parent;
            if (reelPlayerViewName.equals(name) || simple.contains("ReelPlayer")) return (View) parent;
            parent = parent.getParent();
        }
        return found;
    }

    private static void swap(SurfaceView original, int attempt) {
        try {
            if (disabled) return;
            ViewParent parent = original.getParent();
            if (!(parent instanceof ViewGroup)) return;
            View root = playerRoot(original);
            if (root == null) {
                // 主动扫描进来的面可能不在认得出的播放器容器里：
                // 父容器子树里只有这一个面时也换。
                root = (View) parent;
            }
            int surfaces = countSurfaces(root);
            if (surfaces != 1) {
                diag("multi", "播放器子树面数=" + surfaces + "，不换");
                return;
            }
            final ViewGroup group = (ViewGroup) parent;
            final int index = group.indexOfChild(original);
            if (index < 0) return;

            final List<SurfaceHolder.Callback> callbacks = callbacksOf(original);
            if (callbacks.isEmpty()) {
                // callback 常在 addView 之后才注册：延迟重试，别一次放弃。
                if (attempt < 3) {
                    original.postDelayed(() -> swap(original, attempt + 1), 400L);
                } else {
                    diag("nocb", "面 callback 一直为空，不换（回落帧捕获）");
                }
                return;
            }

            final TextureView texture = new TextureView(original.getContext());
            texture.setLayoutParams(original.getLayoutParams());
            final Swap swap = new Swap(original, texture, group, index, callbacks);
            texture.setSurfaceTextureListener(swap);

            group.removeView(original);
            group.addView(texture, index);
            // 3 秒没收到帧就装回原面、停用换面。
            texture.postDelayed(() -> {
                if (!swap.gotFrame && !disabled) {
                    disabled = true;
                    swap.restore();
                    Glass.log("Dock:YouTubeTexture 换面无帧，装回SurfaceView回落帧捕获");
                }
            }, 3000);
        } catch (Throwable t) {
            Glass.log("Dock:YouTubeTexture 换面失败，回落帧捕获 " + t);
        }
    }

    @SuppressWarnings("unchecked")
    private static List<SurfaceHolder.Callback> callbacksOf(SurfaceView view) {
        List<SurfaceHolder.Callback> out = new ArrayList<>();
        try {
            Field f = SurfaceView.class.getDeclaredField("mCallbacks");
            f.setAccessible(true);
            Object list = f.get(view);
            if (list instanceof List) {
                for (Object o : (List<?>) list) {
                    if (o instanceof SurfaceHolder.Callback) {
                        out.add((SurfaceHolder.Callback) o);
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    /** 一次换面的状态：伪造 holder 喂宿主 callback，失败装回原面。 */
    private static final class Swap implements TextureView.SurfaceTextureListener {
        private final SurfaceView original;
        private final TextureView texture;
        private final ViewGroup group;
        private final int index;
        private final List<SurfaceHolder.Callback> callbacks;
        private Surface surface;
        private FakeHolder holder;
        volatile boolean gotFrame;
        private boolean restored;

        Swap(SurfaceView original, TextureView texture, ViewGroup group,
             int index, List<SurfaceHolder.Callback> callbacks) {
            this.original = original;
            this.texture = texture;
            this.group = group;
            this.index = index;
            this.callbacks = callbacks;
        }

        @Override
        public void onSurfaceTextureAvailable(SurfaceTexture st, int w, int h) {
            try {
                st.setDefaultBufferSize(w, h);
                surface = new Surface(st);
                holder = new FakeHolder(surface, texture, w, h);
                for (SurfaceHolder.Callback cb : callbacks) {
                    cb.surfaceCreated(holder);
                    cb.surfaceChanged(holder, PixelFormat.RGBA_8888, w, h);
                }
            } catch (Throwable t) {
                Glass.log("Dock:YouTubeTexture 交付Surface失败 " + t);
            }
        }

        @Override
        public void onSurfaceTextureSizeChanged(SurfaceTexture st, int w, int h) {
            try {
                st.setDefaultBufferSize(w, h);
                if (holder != null) {
                    holder.width = w;
                    holder.height = h;
                    for (SurfaceHolder.Callback cb : callbacks) {
                        cb.surfaceChanged(holder, PixelFormat.RGBA_8888, w, h);
                    }
                }
            } catch (Throwable ignored) {
            }
        }

        @Override
        public boolean onSurfaceTextureDestroyed(SurfaceTexture st) {
            try {
                if (holder != null) {
                    for (SurfaceHolder.Callback cb : callbacks) {
                        cb.surfaceDestroyed(holder);
                    }
                }
                if (surface != null) surface.release();
            } catch (Throwable ignored) {
            }
            return true;
        }

        @Override
        public void onSurfaceTextureUpdated(SurfaceTexture st) {
            if (!gotFrame) {
                gotFrame = true;
                if (!okLogged) {
                    okLogged = true;
                    Glass.log("Dock:YouTubeTexture Shorts已换TextureView并收到帧");
                }
            }
        }

        void restore() {
            if (restored) return;
            restored = true;
            try {
                int at = group.indexOfChild(texture);
                if (at >= 0) {
                    group.removeView(texture);
                    group.addView(original, Math.min(at, group.getChildCount()));
                }
            } catch (Throwable ignored) {
            }
        }
    }

    /** 伪造 SurfaceHolder：getSurface 给 TextureView 的 Surface。 */
    private static final class FakeHolder implements SurfaceHolder {
        private final Surface surface;
        private final TextureView texture;
        int width;
        int height;

        FakeHolder(Surface surface, TextureView texture, int w, int h) {
            this.surface = surface;
            this.texture = texture;
            this.width = w;
            this.height = h;
        }

        @Override public void addCallback(Callback callback) { }
        @Override public void removeCallback(Callback callback) { }
        @Override public boolean isCreating() { return false; }
        @Override public void setFixedSize(int w, int h) {
            width = w;
            height = h;
            SurfaceTexture st = texture.getSurfaceTexture();
            if (st != null) st.setDefaultBufferSize(w, h);
        }
        @Override public void setSizeFromLayout() { }
        @Override public void setFormat(int format) { }
        @Override @Deprecated public void setType(int type) { }
        @Override public void setKeepScreenOn(boolean screenOn) {
            texture.setKeepScreenOn(screenOn);
        }
        @Override public Canvas lockCanvas() { return null; }
        @Override public Canvas lockCanvas(Rect dirty) { return null; }
        @Override public void unlockCanvasAndPost(Canvas canvas) { }
        @Override public Rect getSurfaceFrame() { return new Rect(0, 0, width, height); }
        @Override public Surface getSurface() { return surface; }
    }
}
