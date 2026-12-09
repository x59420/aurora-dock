package com.aurora.dock;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import java.util.WeakHashMap;

/**
 * 底栏那一条的「补底」层。
 *
 * 为什么要有它：小红书 / 闲鱼 / 阿里云盘 / 番茄小说这几家，底栏那一条的底色**不是底栏画的**，
 * 而是「内容就在底栏上沿停住了，下面露出的是整页的窗口底色」。我们把底栏、把底栏所有
 * 祖先的背景都摘掉了，能摘的确实都摘了 —— 可内容本来就没有铺到这一带，
 * 摘完露出来的还是那个颜色，画面上就是「一点没变」。
 *
 * 所以换一条路：拿底栏正上方那一条画面（真实内容）做一个低分辨率的拉伸，
 * 铺在底栏这一带，**让内容看起来是接着往下走的**。它压在任何宿主底色之上、
 * 在我们玻璃层之下 —— 上面再盖玻璃，看到的就真的是玻璃，而不是一块死色。
 *
 * 只在「这一带确实是一块纯色」的时候才铺：内容本来就铺到这儿（淘宝、拼多多某些页）
 * 就自动不铺，不会把活画面盖掉。
 */
final class BandFill extends View {

    private static final long CAPTURE_MS = 520L;
    private static final WeakHashMap<ViewGroup, BandFill> LIVE =
            new WeakHashMap<ViewGroup, BandFill>();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private final Activity act;
    private final Rect bandWin = new Rect();
    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
    private final Paint shade = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF dst = new RectF();

    private Bitmap strip;
    private Rect stripSrc = new Rect();
    private boolean paintIt;
    private int capturedW;
    private View content;

    private final Runnable capture = new Runnable() {
        @Override
        public void run() {
            tick();
            MAIN.postDelayed(this, CAPTURE_MS);
        }
    };

    private BandFill(Activity act) {
        super(act);
        this.act = act;
        setWillNotDraw(false);
        setBackgroundColor(Color.TRANSPARENT);
        setClickable(false);
        setFocusable(false);
    }

    // ------------------------------------------------------------ 对外

    /**
     * 每一轮底栏清扫后调一次。
     *
     * @param decor  窗口根（我们的层挂在这上面）
     * @param anchor Dock 玻璃层；补底层要排在它**下面**
     * @param band   底栏在窗口里的矩形
     */
    static void ensure(View anchor, Rect band) {
        if (anchor == null || band == null || band.height() <= 0) return;
        Activity act = activityOf(anchor.getContext());
        View rv = anchor.getRootView();
        if (act == null || !(rv instanceof ViewGroup)) return;
        final ViewGroup decor = (ViewGroup) rv;
        try {
            BandFill f;
            synchronized (LIVE) { f = LIVE.get(decor); }
            if (f == null) {
                f = new BandFill(act);
                int index = anchor == null ? -1 : decor.indexOfChild(anchor);
                FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT);
                if (index >= 0) decor.addView(f, index, lp);
                else decor.addView(f, lp);
                synchronized (LIVE) { LIVE.put(decor, f); }
                f.attachScrollWatch();
                MAIN.postDelayed(f.capture, 260L);
                Glass.log("Dock:底栏补底层已挂上");
            }
            f.setBand(band);
        } catch (Throwable t) {
            Glass.warnOnce("band-fill-ensure", "补底层挂不上 " + t);
        }
    }

    static Activity activityOf(android.content.Context c) {
        while (c instanceof android.content.ContextWrapper) {
            if (c instanceof Activity) return (Activity) c;
            android.content.Context base = ((android.content.ContextWrapper) c).getBaseContext();
            if (base == null || base == c) break;
            c = base;
        }
        return c instanceof Activity ? (Activity) c : null;
    }

    static void release(ViewGroup decor) {
        if (decor == null) return;
        BandFill f;
        synchronized (LIVE) { f = LIVE.remove(decor); }
        if (f == null) return;
        MAIN.removeCallbacks(f.capture);
        f.detachScrollWatch();
        try {
            ViewGroup p = (ViewGroup) f.getParent();
            if (p != null) p.removeView(f);
        } catch (Throwable ignored) {
        }
        if (f.strip != null) {
            f.strip.recycle();
            f.strip = null;
        }
    }

    // ------------------------------------------------------------ 内部

    private void attachScrollWatch() {
        try {
            content = act.findViewById(android.R.id.content);
            if (content != null) {
                content.getViewTreeObserver().addOnScrollChangedListener(scrollWatch);
            }
        } catch (Throwable ignored) {
        }
    }

    private void detachScrollWatch() {
        try {
            if (content != null && content.getViewTreeObserver().isAlive()) {
                content.getViewTreeObserver().removeOnScrollChangedListener(scrollWatch);
            }
        } catch (Throwable ignored) {
        }
        content = null;
    }

    private final android.view.ViewTreeObserver.OnScrollChangedListener scrollWatch =
            new android.view.ViewTreeObserver.OnScrollChangedListener() {
                @Override
                public void onScrollChanged() {
                    postInvalidateOnAnimation();
                }
            };

    private void setBand(Rect band) {
        if (bandWin.equals(band)) return;
        bandWin.set(band);
        invalidate();
    }

    private void tick() {
        try {
            if (!isAttachedToWindow()) return;
            View root = act.findViewById(android.R.id.content);
            if (root == null || root.getWidth() <= 0 || root.getHeight() <= 0) return;
            if (bandWin.height() <= 0) return;
            int[] loc = new int[2];
            root.getLocationInWindow(loc);
            int bandTop = bandWin.top - loc[1];
            int bandBottom = bandWin.bottom - loc[1];
            if (bandTop < 0) bandTop = 0;
            if (bandBottom > root.getHeight()) bandBottom = root.getHeight();
            int bandH = bandBottom - bandTop;
            if (bandH <= 0) return;

            // 先看看这一带是不是一块纯色：不是就不铺（内容自己在画，别盖掉）。
            if (!looksFlat(root, bandTop, bandBottom, bandH)) {
                if (paintIt) {
                    paintIt = false;
                    invalidate();
                }
                return;
            }

            // 抓底栏上沿那一条真实画面（高度 = 底栏高的 55%，最少 24dp），低分辨率拉上去。
            int d = (int) (24 * getResources().getDisplayMetrics().density);
            int srcH = Math.max(d, (int) (bandH * 0.55f));
            int srcTop = Math.max(0, bandTop - srcH);
            srcH = bandTop - srcTop;
            if (srcH <= 0) return;
            float scale = 1f / 9f;
            int w = Math.max(6, (int) (root.getWidth() * scale));
            int h = Math.max(4, (int) (srcH * scale));
            if (strip == null || strip.getWidth() != w || strip.getHeight() != h) {
                if (strip != null) strip.recycle();
                strip = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            }
            strip.eraseColor(Color.TRANSPARENT);
            Canvas c = new Canvas(strip);
            c.scale(scale, scale);
            c.translate(0, -srcTop);
            c.clipRect(0, srcTop, root.getWidth(), srcTop + srcH);
            root.draw(c);
            stripSrc.set(0, 0, w, h);
            capturedW = root.getWidth();
            paintIt = true;
            postInvalidateOnAnimation();
        } catch (Throwable t) {
            paintIt = false;
            Glass.warnOnce("band-fill-tick", "补底层抓画面失败 " + t);
        }
    }

    /** 底栏这一带是不是一整块纯色（几乎没有纹理）。 */
    private boolean looksFlat(View root, int bandTop, int bandBottom, int bandH) {
        try {
            int w = 12, h = 4;
            if (strip == null) return true;
            Bitmap probe = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(probe);
            float sx = (float) w / root.getWidth();
            float sy = (float) h / bandH;
            c.scale(sx, sy);
            c.translate(0, -bandTop);
            c.clipRect(0, bandTop, root.getWidth(), bandBottom);
            root.draw(c);
            int base = probe.getPixel(w / 2, h / 2);
            int maxDelta = 0;
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    int p = probe.getPixel(x, y);
                    maxDelta = Math.max(maxDelta, Math.abs(Color.red(p) - Color.red(base)));
                    maxDelta = Math.max(maxDelta, Math.abs(Color.green(p) - Color.green(base)));
                    maxDelta = Math.max(maxDelta, Math.abs(Color.blue(p) - Color.blue(base)));
                }
            }
            probe.recycle();
            // 只有「一条几乎没变化的色带」才补；有内容（文字/图片/列表）这里会很花。
            return maxDelta <= 10;
        } catch (Throwable t) {
            return true;
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (!paintIt || strip == null || strip.isRecycled()) return;
        int[] self = new int[2];
        getLocationInWindow(self);
        dst.set(bandWin.left - self[0], bandWin.top - self[1],
                bandWin.right - self[0], bandWin.bottom - self[1]);
        if (dst.width() < 2 || dst.height() < 2) return;
        canvas.drawBitmap(strip, stripSrc, dst, paint);
        // 底部再压一点点暗：让它和玻璃的厚度对上，不至于显得是贴上去的一块纸。
        shade.setShader(new LinearGradient(0, dst.top, 0, dst.bottom,
                new int[]{0x00000000, 0x14000000}, new float[]{0.55f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRect(dst, shade);
        shade.setShader(null);
    }
}
