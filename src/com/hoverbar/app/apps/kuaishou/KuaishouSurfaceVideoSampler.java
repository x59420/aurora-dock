package com.hoverbar.app.apps.kuaishou;
// 平台层拆分回归分类（2026-12-17 用户定）：SurfaceVideoSampler 的Kuaishou自家一份，只服务本家；liquid 纯显示件不动。

import com.hoverbar.app.Glass;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.SystemClock;
import android.view.PixelCopy;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.TextureView;
import android.view.View;
import android.view.ViewGroup;


import java.lang.ref.WeakReference;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * 视频面帧采样器（平台共享机制，各视频宿主在自己 Adapter 里声明一份实例）。
 *
 * 为什么画 View 树不够：视频面是 SurfaceView，树里没有它的像素，采回来是
 * 黑块 —— Dock 上半透视频、下半灰板的分层缝就是它。主通道是 SurfaceControl
 * 层捕获：只裁玻璃那一条、拿 HardwareBuffer、零整屏回读；抓到的真视频帧
 * 进 backdrop 合成，玻璃照常模糊，和其它页面一样（用户 2026-12-16 决定）。
 * 通道顺序源自抖音采样器（0.2.7，照 LiquidTab 的 DouyinVideoSampler 移植）。
 *
 * 通道顺序（每条失败自动降级，全部 try/catch，绝不把宿主弄崩）：
 * ① SurfaceControl captureLayers（反射隐藏 API，API 34+ 走 android.window.ScreenCapture，
 *    31~33 走 SurfaceControl.captureLayers）
 * ② PixelCopy.request(SurfaceView)（目标尺寸用 holder.surfaceFrame）
 * ③ TextureView.getBitmap
 *
 * 候选选择照原版：面积 ≥ 宿主 1/6、与玻璃矩形相交，按重叠面积排序取前 4 个探针轮转；
 * 拷贝失败 2 次换探针；SurfaceHolder 回调在 surface 创建/销毁时立即重置探针；
 * 250ms 无回调判 stale。采集在专用 worker 线程，capture() 只返回最近一帧（≤500ms 新鲜度）。
 */
public final class KuaishouSurfaceVideoSampler implements KuaishouVideoSampler {

    private final String label;

    public KuaishouSurfaceVideoSampler(String label) { this.label = label; }

    private static final long CAPTURE_INTERVAL_MS = 25L;
    private static final long RESCAN_MS = 200L;
    /** 最后一帧好画面的宽限期：500ms 太严，探针认丢/PixelCopy 超时一抖
     *  就判无帧，玻璃掉回纯色/透明没模糊（日志 0.2.37 淘宝/番茄
     *  2~3 秒一循环）。宽限内保留上一帧垫底模糊，新帧到即替换。 */
    private static final long FRAME_MAX_AGE_MS = 2500L;
    // 150ms 太宽（2026-12-20 精选采样延迟/采不到，日志帧龄大量
    // >500ms、超 2500ms 宽限 28 次停采）：一轮最多试几个探针，
    // 每个等满 150ms，worker 一轮就堵半秒以上，帧龄直接破宽限。
    // 90ms 够 PixelCopy 正常回调，超时就换探针/下一轮。
    private static final long CALLBACK_TIMEOUT_MS = 90L;


    private HandlerThread thread;
    private Handler worker;
    private final Runnable captureTask = new Runnable() {
        @Override public void run() {
            try {
                captureOnWorker();
            } catch (Throwable ignored) {
            } finally {
                capturing = false;
            }
        }
    };
    private volatile boolean capturing;
    private volatile long captureStartAt;
    private long lastCaptureAt;
    private long lastScanAt;
    private WeakReference<Activity> actRef;
    private final Rect region = new Rect();

    private final List<View> probes = new ArrayList<View>();
    private int probeIndex;
    private int probeFails;
    private final List<View> callbackHooked = new ArrayList<View>();

    private Bitmap frame;
    /** 双缓冲（2026-12-20 精选采样位置不对/延迟）：旧写法 worker 直接
     *  往已发布的 frame 里 CLEAR+重画，UI 同帧读到半幅/上一页位置的
     *  画面，玻璃里位置错位、撕裂。两块轮换，发布的永不被写。 */
    private Bitmap frameAlt;
    private volatile long frameStamp;
    private long lastDiagAt;
    private int diagTimeouts;
    private int diagFails;
    private int diagRounds;
    private boolean scLogged;
    private boolean pcLogged;
    /** SurfaceControl 入口在这个机型上根本不存在（日志：CaptureArgs ClassNotFound）：
     *  认一次就 latch 住，别每帧都抛一遍反射异常再降级。 */
    private boolean scUnavailable;
    /** PixelCopy 回调专用线程。回调原来投回 worker 自己的 looper，而 worker
     *  正堵在 latch.await 上等回调 —— 回调永远排在队尾，每帧必等满超时才降级，
     *  这就是「采样延迟/经常没有」的主因（日志里 SC 不可用、恒走 PixelCopy）。 */
    private HandlerThread callbackThread;
    private Handler callbackHandler;
    /** PixelCopy 目标位图按尺寸复用：1280x429 一帧 2.2MB，30fps 新建就是
     *  66MB/s 分配，GC 抖动直接变成采样延迟。worker 单线程串行用，安全。 */
    private Bitmap pcDest;

    @Override
    public Bitmap capture(Activity act, Rect regionIn) {
        if (act == null || regionIn == null || regionIn.isEmpty()) return null;
        actRef = new WeakReference<Activity>(act);
        synchronized (region) {
            region.set(regionIn);
        }
        ensureWorker();
        long now = SystemClock.uptimeMillis();
        // 看门狗：worker 卡在反射/latch 上 capturing 永真，之后一帧都不
        // 再抓（无声永久没采样）。超过 600ms 允许再投一轮。
        if (capturing && now - captureStartAt > 600L) capturing = false;
        if (!capturing && now - lastCaptureAt >= CAPTURE_INTERVAL_MS) {
            capturing = true;
            captureStartAt = now;
            lastCaptureAt = now;
            // 只保留一个待跑任务（2026-12-20 精选采样延迟）：看门狗
            // 放行再投时旧任务可能还排在 worker 队列里，每投一轮
            // 队列长一截，后面的帧越抓越旧、帧龄线性涨到几秒。
            // 同一个 Runnable 实例投之前先撤掉排队的旧的，队列里
            // 永远最多一轮，抓的永远是最新一轮。
            worker.removeCallbacks(captureTask);
            worker.post(captureTask);
        }
        Bitmap f = frame;
        if (f != null && !f.isRecycled() && now - frameStamp <= FRAME_MAX_AGE_MS) return f;
        return null;
    }

    @Override
    public long frameStamp() { return frameStamp; }

    @Override
    public void release() {
        try {
            if (thread != null) thread.quitSafely();
        } catch (Throwable ignored) {
        }
        try {
            if (callbackThread != null) callbackThread.quitSafely();
        } catch (Throwable ignored) {
        }
        thread = null;
        worker = null;
        callbackThread = null;
        callbackHandler = null;
        pcDest = null;
        frame = null;
        frameAlt = null;
        probes.clear();
        callbackHooked.clear();
    }

    private void ensureWorker() {
        if (worker != null) return;
        thread = new HandlerThread("hoverbar-video-sampler-" + label);
        thread.start();
        worker = new Handler(thread.getLooper());
    }

    private void captureOnWorker() {
        Activity act = actRef == null ? null : actRef.get();
        if (act == null || act.isFinishing() || act.isDestroyed()) return;
        Rect reg;
        synchronized (region) {
            reg = new Rect(region);
        }
        if (reg.isEmpty()) return;
        long now = SystemClock.uptimeMillis();
        if (now - lastScanAt >= RESCAN_MS || probes.isEmpty()) {
            lastScanAt = now;
            rescan(act, reg);
        }
        if (probes.isEmpty()) return;
        // 一轮最多试两个探针：旧写法一个探针抓失败就整轮返回、失败两次
        // 才换探针，PixelCopy 超时 150ms 一叠，帧龄轻松破 500ms 判无帧。
        // 同轮换下一个探针再抓，任一成功即出帧。
        Bitmap got = null;
        Rect dst = new Rect();
        long attemptStart = SystemClock.uptimeMillis();
        for (int attempt = 0; attempt < Math.min(4, probes.size()); attempt++) {
            if (attempt >= 1
                    && SystemClock.uptimeMillis() - attemptStart > 160L) break;
            if (probeIndex >= probes.size()) probeIndex = 0;
            View probe = null;
            for (int i = 0; i < probes.size(); i++) {
                View cand = probes.get((probeIndex + i) % probes.size());
                if (cand != null && cand.isAttachedToWindow() && cand.isShown()) {
                    probe = cand;
                    probeIndex = (probeIndex + i) % probes.size();
                    break;
                }
            }
            if (probe == null) return;
            dst.setEmpty();
            if (probe instanceof SurfaceView) {
                got = captureSurfaceControl((SurfaceView) probe, reg, dst);
                if (got == null) got = capturePixelCopy((SurfaceView) probe, reg, dst);
            } else if (probe instanceof TextureView) {
                got = captureTexture((TextureView) probe, reg, dst);
            }
            if (got != null && hasPixels(got)) break;
            got = null;
            // 全透明 = 抓取失败（受保护面），不当画面用：宁可玻璃透明兜底，
            // 也不能拿黑块合成出灰板分层。
            if (++probeFails >= 2) nextProbe();
            else if (probes.size() > 1) probeIndex = (probeIndex + 1) % probes.size();
        }
        diagRounds++;
        if (got == null) {
            diagFails++;
            long dn = SystemClock.uptimeMillis();
            if (dn - lastDiagAt > 5000L) {
                lastDiagAt = dn;
                Glass.log("Dock:快手精选采样诊断 探针=" + probes.size()
                        + " 轮=" + diagRounds + " 失败轮=" + diagFails
                        + " 超时=" + diagTimeouts
                        + " 帧龄=" + (frameStamp == 0L ? -1L : dn - frameStamp)
                        + " sc不可用=" + (scUnavailable ? 1 : 0));
                diagRounds = 0; diagFails = 0; diagTimeouts = 0;
            }
            return;
        }
        probeFails = 0;
        Bitmap out = frameAlt;
        if (out == null || out.isRecycled() || out == frame
                || out.getWidth() != reg.width() || out.getHeight() != reg.height()) {
            out = Bitmap.createBitmap(reg.width(), reg.height(), Bitmap.Config.ARGB_8888);
        }
        Canvas c = new Canvas(out);
        c.drawColor(0, android.graphics.PorterDuff.Mode.CLEAR);
        c.drawBitmap(got, null, dst, null);
        frameAlt = frame;
        frame = out;
        frameStamp = SystemClock.uptimeMillis();
    }

    /** 抽样看有没有不透明像素；硬件位图读不了像素时放行（通道本身已成功）。 */
    private static boolean hasPixels(Bitmap b) {
        try {
            int w = b.getWidth(), h = b.getHeight();
            if (w <= 0 || h <= 0) return false;
            int solid = 0, count = 0;
            int stepX = Math.max(1, w / 8), stepY = Math.max(1, h / 8);
            for (int y = 0; y < h; y += stepY) {
                for (int x = 0; x < w; x += stepX) {
                    if (((b.getPixel(x, y) >>> 24) & 0xFF) >= 64) solid++;
                    count++;
                }
            }
            return count == 0 || solid * 100 / count >= 12;
        } catch (Throwable t) {
            return true;
        }
    }

    private void nextProbe() {
        probeFails = 0;
        if (!probes.isEmpty()) probeIndex = (probeIndex + 1) % probes.size();
    }

    /** 扫描候选视频层：面积 ≥ 宿主 1/6、与玻璃矩形相交，按重叠面积降序取前 4。 */
    private void rescan(Activity act, Rect reg) {
        View decor = act.getWindow() == null ? null : act.getWindow().getDecorView();
        if (!(decor instanceof ViewGroup)) return;
        int hostArea = Math.max(1, decor.getWidth() * decor.getHeight());
        final List<View> found = new ArrayList<View>();
        final List<Integer> overlaps = new ArrayList<Integer>();
        ArrayList<View> stack = new ArrayList<View>();
        stack.add(decor);
        int budget = 6000;
        while (!stack.isEmpty() && budget-- > 0) {
            View v = stack.remove(stack.size() - 1);
            if (v == null) continue;
            // 隐藏子树整棵剪掉：旧写法照样把 GONE 页面的子孙全压栈，
            // 6000 预算被屏外页吃光，当前视频面扫不到、探针表空、
            // 整轮不出帧（大树宿主采样回退的根子）。
            if (v.getVisibility() != View.VISIBLE || !v.isShown()) continue;
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) stack.add(g.getChildAt(i));
            }
            if (!(v instanceof SurfaceView) && !(v instanceof TextureView)) continue;
            if (v.getWidth() <= 16 || v.getHeight() <= 16) continue;
            int[] loc = new int[2];
            v.getLocationInWindow(loc);
            Rect vr = new Rect(loc[0], loc[1], loc[0] + v.getWidth(), loc[1] + v.getHeight());
            Rect inter = new Rect();
            if (!inter.setIntersect(vr, reg)) continue;
            // 面积门槛按重叠算：整屏视频面积≥宿主1/6 没问题，但信息流
            // 里嵌的视频面（淘宝/京东/拼多多/支付宝）面积不够1/6却正盖住
            // 玻璃条带，旧门槛直接拒认、采样必失败。重叠盖住条带一半
            // 以上就认，排序仍按重叠面积。
            if (v.getWidth() * v.getHeight() < hostArea / 6
                    && inter.width() * inter.height() * 2
                            < reg.width() * reg.height()) continue;
            found.add(v);
            overlaps.add(inter.width() * inter.height());
            hookHolderCallback(v);
        }
        // 按重叠面积降序（简单选择排序，候选很少）。
        for (int i = 0; i < found.size(); i++) {
            for (int j = i + 1; j < found.size(); j++) {
                if (overlaps.get(j) > overlaps.get(i)) {
                    View tv = found.get(i); found.set(i, found.get(j)); found.set(j, tv);
                    Integer ti = overlaps.get(i); overlaps.set(i, overlaps.get(j)); overlaps.set(j, ti);
                }
            }
        }
        // 认层迟滞：扫描预算（6000）被大树吃掉时同一视频面会扫不到，
        // 探针表一空就整轮不出帧（日志淘宝/番茄层 1→0 循环）。这次没
        // 扫到但旧探针还活在屏上且与采样区相交，就保留旧探针。
        if (found.isEmpty()) {
            for (View old : probes) {
                if (old == null || !old.isAttachedToWindow() || !old.isShown()
                        || old.getWidth() <= 16 || old.getHeight() <= 16) continue;
                int[] loc = new int[2];
                old.getLocationInWindow(loc);
                Rect vr = new Rect(loc[0], loc[1],
                        loc[0] + old.getWidth(), loc[1] + old.getHeight());
                if (Rect.intersects(vr, reg)) found.add(old);
                if (found.size() >= 4) break;
            }
        }
        View current = (probeIndex < probes.size()) ? probes.get(probeIndex) : null;
        probes.clear();
        for (int i = 0; i < found.size() && i < 4; i++) probes.add(found.get(i));
        int keep = current == null ? -1 : probes.indexOf(current);
        // 探针别粘在旧页（2026-12-20 精选采样延迟）：翻页后旧探针
        // 还在表里、重叠只剩一截，旧写法只要它还在就继续优先抓它，
        // 抓到的是邻页暂停帧/超时，玻璃画面慢半拍甚至停采。当前
        // 探针重叠不到最优的 2/3 就切到最优探针（当前页视频面）。
        if (keep > 0 && overlaps.size() > keep
                && overlaps.get(keep) * 3 < overlaps.get(0) * 2) {
            keep = 0;
        }
        probeIndex = keep >= 0 ? keep : 0;
    }

    /** surface 创建/销毁时立即重置探针（不等扫描窗口），照原版。 */
    private void hookHolderCallback(View v) {
        if (!(v instanceof SurfaceView) || callbackHooked.contains(v)) return;
        callbackHooked.add(v);
        try {
            ((SurfaceView) v).getHolder().addCallback(new SurfaceHolder.Callback() {
                @Override public void surfaceCreated(SurfaceHolder holder) { probeFails = 0; }
                @Override public void surfaceChanged(SurfaceHolder holder, int f, int w, int h) { probeFails = 0; }
                @Override public void surfaceDestroyed(SurfaceHolder holder) { nextProbe(); }
            });
        } catch (Throwable ignored) {
        }
    }

    /** 区域与视频层的交集（窗口坐标）+ 在层内坐标系的裁剪矩形。 */
    private boolean computeCrop(View v, Rect reg, Rect dstOut, Rect cropOut) {
        int[] loc = new int[2];
        v.getLocationInWindow(loc);
        // 累计缩放（2026-12-20 采样位置不对）：ScaleHelpView 等祖先
        // scaleX/scaleY 缩放画面时 getWidth 是未缩放宽，旧 vr 按未缩放
        // 算，交集/裁剪比例全偏，玻璃里画面位置对不上。按祖先链累计
        // 缩放算屏幕上的实际宽高，crop 再按 surfaceFrame 比例换算。
        float cumSx = 1f, cumSy = 1f;
        View walk = v;
        int guard = 0;
        while (walk != null && guard++ < 24) {
            cumSx *= walk.getScaleX();
            cumSy *= walk.getScaleY();
            android.view.ViewParent par = walk.getParent();
            walk = par instanceof View ? (View) par : null;
        }
        if (cumSx <= 0f) cumSx = 1f;
        if (cumSy <= 0f) cumSy = 1f;
        Rect vr = new Rect(loc[0], loc[1],
                loc[0] + Math.round(v.getWidth() * cumSx),
                loc[1] + Math.round(v.getHeight() * cumSy));
        Rect inter = new Rect();
        if (!inter.setIntersect(vr, reg)) return false;
        dstOut.set(inter.left - reg.left, inter.top - reg.top,
                inter.right - reg.left, inter.bottom - reg.top);
        // 层内坐标：SurfaceView 的缓冲尺寸可能与 View 尺寸不同，按 surfaceFrame 比例换算。
        float sx = 1f, sy = 1f;
        if (v instanceof SurfaceView) {
            try {
                Rect sf = ((SurfaceView) v).getHolder().getSurfaceFrame();
                if (sf != null && sf.width() > 0 && vr.width() > 0) {
                    sx = sf.width() / (float) vr.width();
                    sy = sf.height() / (float) vr.height();
                }
            } catch (Throwable ignored) {
            }
        }
        cropOut.set(
                Math.round((inter.left - vr.left) * sx),
                Math.round((inter.top - vr.top) * sy),
                Math.round((inter.right - vr.left) * sx),
                Math.round((inter.bottom - vr.top) * sy));
        return cropOut.width() > 0 && cropOut.height() > 0;
    }

    // ---------------------------------------------------------------- 通道一：SurfaceControl

    private Bitmap captureSurfaceControl(SurfaceView sv, Rect reg, Rect dstOut) {
        if (scUnavailable) return null;
        Rect crop = new Rect();
        if (!computeCrop(sv, reg, dstOut, crop)) return null;
        try {
            Object sc = sv.getSurfaceControl();
            if (sc == null) return null;
            Class<?> argsCls = Class.forName("android.view.SurfaceControl$CaptureArgs");
            Class<?> builderCls = Class.forName("android.view.SurfaceControl$CaptureArgs$Builder");
            Object builder = builderCls.getConstructor(Class.forName("android.view.SurfaceControl"))
                    .newInstance(sc);
            try {
                builderCls.getMethod("setSourceCrop", Rect.class).invoke(builder, crop);
            } catch (Throwable ignored) {
            }
            try {
                builderCls.getMethod("setFrameScale", float.class).invoke(builder, 1f);
            } catch (Throwable ignored) {
            }
            try {
                builderCls.getMethod("setCaptureSecureLayers", boolean.class).invoke(builder, true);
            } catch (Throwable ignored) {
            }
            Object args = builderCls.getMethod("build").invoke(builder);

            // 找 captureLayers 入口（34+ 在 android.window.ScreenCapture，旧版在 SurfaceControl）。
            Method capture = null;
            Class<?> listenerCls = null;
            String[] hosts = {"android.window.ScreenCapture", "android.view.SurfaceControl"};
            for (String host : hosts) {
                try {
                    Class<?> hc = Class.forName(host);
                    for (Method m : hc.getDeclaredMethods()) {
                        if (!m.getName().equals("captureLayers")) continue;
                        Class<?>[] ps = m.getParameterTypes();
                        if (ps.length == 2 && ps[0].isAssignableFrom(argsCls)) {
                            capture = m;
                            listenerCls = ps[1];
                            break;
                        }
                    }
                } catch (Throwable ignored) {
                }
                if (capture != null) break;
            }
            if (capture == null || listenerCls == null) return null;

            final CountDownLatch latch = new CountDownLatch(1);
            final Object[] result = new Object[1];
            Object listener = Proxy.newProxyInstance(
                    KuaishouSurfaceVideoSampler.class.getClassLoader(),
                    new Class<?>[]{listenerCls},
                    new InvocationHandler() {
                        @Override
                        public Object invoke(Object proxy, Method method, Object[] a) {
                            if (method.getName().equals("onCaptureCompleted")
                                    && a != null && a.length >= 1) {
                                result[0] = a[0];
                            }
                            latch.countDown();
                            return null;
                        }
                    });
            capture.setAccessible(true);
            capture.invoke(null, args, listener);
            if (!latch.await(CALLBACK_TIMEOUT_MS, TimeUnit.MILLISECONDS)) {
                diagTimeouts++;
                return null;
            }
            Object shot = result[0];
            if (shot == null) return null;
            Object hb = shot.getClass().getMethod("getHardwareBuffer").invoke(shot);
            if (hb == null) return null;
            Object cs = null;
            try {
                cs = shot.getClass().getMethod("getColorSpace").invoke(shot);
            } catch (Throwable ignored) {
            }
            Method wrap = Bitmap.class.getMethod("wrapHardwareBuffer",
                    Class.forName("android.hardware.HardwareBuffer"),
                    Class.forName("android.graphics.ColorSpace"));
            Bitmap bmp = (Bitmap) wrap.invoke(null, hb, cs);
            if (bmp != null && !scLogged) {
                scLogged = true;
                Glass.logPublic("Dock:" + label + "视频采样 SurfaceControl 通道已通");
            }
            return bmp;
        } catch (Throwable t) {
            if (t instanceof ClassNotFoundException
                    || t instanceof NoClassDefFoundError
                    || t instanceof NoSuchMethodException) {
                scUnavailable = true;
            }
            if (!scLogged) {
                scLogged = true;
                Glass.logPublic("Dock:" + label + "视频采样 SurfaceControl 不可用，降级 PixelCopy（" + t + "）");
            }
            return null;
        }
    }

    // ---------------------------------------------------------------- 通道二：PixelCopy

    private Bitmap capturePixelCopy(SurfaceView sv, Rect reg, Rect dstOut) {
        Rect crop = new Rect();
        if (!computeCrop(sv, reg, dstOut, crop)) return null;
        try {
            if (pcDest == null || pcDest.isRecycled()
                    || pcDest.getWidth() != crop.width()
                    || pcDest.getHeight() != crop.height()) {
                pcDest = Bitmap.createBitmap(crop.width(), crop.height(),
                        Bitmap.Config.ARGB_8888);
            }
            final Bitmap dest = pcDest;
            final CountDownLatch latch = new CountDownLatch(1);
            final int[] code = new int[]{-1};
            PixelCopy.request(sv, crop, dest, new PixelCopy.OnPixelCopyFinishedListener() {
                @Override
                public void onPixelCopyFinished(int result) {
                    code[0] = result;
                    latch.countDown();
                }
            }, callbackHandler());
            if (!latch.await(CALLBACK_TIMEOUT_MS, TimeUnit.MILLISECONDS)) {
                diagTimeouts++;
                // 超时弃图（2026-12-20 位置不对）：迟到的 PixelCopy 还会
                // 往 dest 写，旧写法下一轮复用同一块，写一半的旧页画面
                // 被当新帧合成，位置/内容错位。弃掉这块，下一轮新建。
                if (pcDest == dest) pcDest = null;
                return null;
            }
            if (code[0] != PixelCopy.SUCCESS) {
                if (!pcLogged) {
                    pcLogged = true;
                    Glass.logPublic("Dock:" + label + "视频采样 PixelCopy 失败 code=" + code[0]);
                }
                return null;
            }
            return dest;
        } catch (Throwable t) {
            return null;
        }
    }

    private Handler callbackHandler() {
        if (callbackHandler == null) {
            callbackThread = new HandlerThread("hoverbar-video-callback-" + label);
            callbackThread.start();
            callbackHandler = new Handler(callbackThread.getLooper());
        }
        return callbackHandler;
    }

    // ---------------------------------------------------------------- 通道三：TextureView

    private Bitmap captureTexture(TextureView tv, Rect reg, Rect dstOut) {
        Rect crop = new Rect();
        if (!computeCrop(tv, reg, dstOut, crop)) return null;
        try {
            // 玻璃后面压着 8dp 模糊，四分之一分辨率足够；半分辨率整幅拷贝
            // 是纯浪费，还拖慢下一帧。
            Bitmap full = tv.getBitmap(Math.max(4, tv.getWidth() / 4),
                    Math.max(4, tv.getHeight() / 4));
            if (full == null) return null;
            int x = crop.left / 4, y = crop.top / 4;
            int w = Math.min(Math.max(1, crop.width() / 4), full.getWidth() - x);
            int h = Math.min(Math.max(1, crop.height() / 4), full.getHeight() - y);
            if (w <= 0 || h <= 0) return null;
            return Bitmap.createBitmap(full, x, y, w, h);
        } catch (Throwable t) {
            return null;
        }
    }
}
