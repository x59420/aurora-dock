package com.hoverbar.app.apps.instagram;
// 平台层拆分回归分类（2026-12-17 用户定）：ShapeKit 的Instagram自家一份，只服务本家；liquid 纯显示件不动。

import com.hoverbar.app.Glass;

import android.graphics.Bitmap;

/**
 * 从一个图标的位图里推出「另一个状态」的那一套。
 *
 * 为什么需要：不是每家宿主都肯给两套图。淘宝 / 得物那类 StateListDrawable 里
 * 未选中和选中是两张不同的图，取形时能一起拿到；但拼多多这种自己用 Canvas 画的格子
 * 往往只有屏幕上那一套，拿不到「另一套」。
 *
 * 以前碰到这种情况是直接把同一张复制给两边 —— 形状看着没问题，但「拖动时实心跟手」
 * 就没了（两张一模一样，看不出状态）。现在改成从这一张**推**出另一张：
 *
 *   · 拿到的是实心 → 取它的轮廓（腐蚀后与原图异或）得到线框版；
 *   · 拿到的是线框 → 把它围起来的内部填实，得到实心版。
 *
 * 两套的形状来自同一份像素，所以细节天然对得上，不会出现「线框是房子、实心是 logo」。
 */
final class InstagramShapeKit {

    private InstagramShapeKit() {
    }

    /** 这张图更像实心（墨迹覆盖率高于这个值）就当成实心版处理。 */
    private static final float SOLID_RATIO = 0.42f;

    /**
     * 补出另一套。
     *
     * @param src  已有的那一套（可能为 null）
     * @param want 想要实心还是线框
     * @return 推导出来的位图；推不出来返回 null
     */
    static Bitmap other(Bitmap src, boolean want) {
        if (src == null || src.isRecycled()) return null;
        try {
            int w = src.getWidth();
            int h = src.getHeight();
            if (w < 8 || h < 8) return null;
            int[] px = new int[w * h];
            src.getPixels(px, 0, w, 0, 0, w, h);

            boolean[] on = new boolean[w * h];
            int count = 0;
            for (int i = 0; i < px.length; i++) {
                on[i] = (px[i] >>> 24) > 60;
                if (on[i]) count++;
            }
            if (count == 0) return null;
            float ratio = count / (float) px.length;
            boolean srcIsSolid = ratio >= SOLID_RATIO;
            // 要的和现有的本来就是同一种画法，没得推。
            if (want == srcIsSolid) return null;

            boolean[] out;
            if (want) {
                out = fillInterior(on, w, h);
            } else {
                out = strokeOf(on, w, h);
            }
            if (out == null) return null;

            // 推导态没有自己的原图，颜色沿用源图主色（原图原色不重染，
            // 用户 2026-12-19 定；以前一律给黑靠渲染层 tint，现在渲染层不染了）。
            int ink = 0xFF000000;
            {
                int[] counts = new int[4096];
                long[] sums = new long[4096 * 3];
                for (int c : px) {
                    if ((c >>> 24) > 128) {
                        int r = (c >> 16) & 0xFF, g = (c >> 8) & 0xFF, b = c & 0xFF;
                        int bucket = ((r >> 4) << 8) | ((g >> 4) << 4) | (b >> 4);
                        counts[bucket]++;
                        sums[bucket * 3] += r;
                        sums[bucket * 3 + 1] += g;
                        sums[bucket * 3 + 2] += b;
                    }
                }
                int best = -1, bestCount = 0;
                for (int i = 0; i < counts.length; i++) {
                    if (counts[i] > bestCount) { bestCount = counts[i]; best = i; }
                }
                if (best >= 0 && bestCount > 0) {
                    ink = 0xFF000000
                            | ((int) (sums[best * 3] / bestCount) << 16)
                            | ((int) (sums[best * 3 + 1] / bestCount) << 8)
                            | (int) (sums[best * 3 + 2] / bestCount);
                }
            }
            int[] dst = new int[w * h];
            int produced = 0;
            for (int i = 0; i < out.length; i++) {
                dst[i] = out[i] ? ink : 0;
                if (out[i]) produced++;
            }
            if (produced == 0) return null;
            Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            b.setPixels(dst, 0, w, 0, 0, w, h);
            return b;
        } catch (Throwable t) {
            Glass.warnOnce("shapekit", "形状推导失败: " + t);
            return null;
        }
    }

    /**
     * 把线框围起来的内部填实：从四边往里灌，灌不到的透明像素就是「洞」。
     *
     * 0.1.32 修：以前直接在原图上灌。图标一旦被裁到贴边（polish 之后就是这样），
     * 四条边全被笔画占着，外部一个像素都灌不进去 —— 于是「灌不到 = 内部」成立，
     * 整张图被填成一块实心方块（用户报的「实心图标直接填满」就是这个）。
     * 现在先给四周补一圈透明边再灌；灌完还是几乎整块填满的，直接判失败让上层换路。
     */
    private static boolean[] fillInterior(boolean[] on, int w, int h) {
        int W = w + 2;
        int H = h + 2;
        boolean[] pad = new boolean[W * H];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                pad[(y + 1) * W + (x + 1)] = on[y * w + x];
            }
        }
        boolean[] outside = new boolean[W * H];
        int[] queue = new int[W * H];
        int head = 0;
        int tail = 0;
        for (int x = 0; x < W; x++) {
            tail = seed(pad, outside, queue, tail, x, 0, W);
            tail = seed(pad, outside, queue, tail, x, H - 1, W);
        }
        for (int y = 0; y < H; y++) {
            tail = seed(pad, outside, queue, tail, 0, y, W);
            tail = seed(pad, outside, queue, tail, W - 1, y, W);
        }
        while (head < tail) {
            int idx = queue[head++];
            int x = idx % W;
            int y = idx / W;
            if (x > 0) tail = seed(pad, outside, queue, tail, x - 1, y, W);
            if (x < W - 1) tail = seed(pad, outside, queue, tail, x + 1, y, W);
            if (y > 0) tail = seed(pad, outside, queue, tail, x, y - 1, W);
            if (y < H - 1) tail = seed(pad, outside, queue, tail, x, y + 1, W);
        }
        boolean[] out = new boolean[w * h];
        boolean any = false;
        int filled = 0;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                boolean v = !outside[(y + 1) * W + (x + 1)];
                out[y * w + x] = v;
                if (v) {
                    any = true;
                    filled++;
                }
            }
        }
        if (filled > out.length * 0.955f) return null;
        return any ? out : null;
    }

    private static int seed(boolean[] on, boolean[] outside, int[] queue, int tail, int x, int y, int w) {
        int i = y * w + x;
        if (on[i] || outside[i]) return tail;
        outside[i] = true;
        queue[tail] = i;
        return tail + 1;
    }

    /** 取轮廓：把实心图往里缩两圈，再减去缩过的部分，剩下的就是一圈线。 */
    private static boolean[] strokeOf(boolean[] on, int w, int h) {
        int radius = Math.max(1, Math.round(Math.min(w, h) / 22f));
        boolean[] eroded = on.clone();
        for (int r = 0; r < radius; r++) {
            boolean[] next = eroded.clone();
            for (int y = 1; y < h - 1; y++) {
                int row = y * w;
                for (int x = 1; x < w - 1; x++) {
                    int i = row + x;
                    if (!eroded[i]) continue;
                    if (!eroded[i - 1] || !eroded[i + 1] || !eroded[i - w] || !eroded[i + w]) {
                        next[i] = false;
                    }
                }
            }
            eroded = next;
        }
        boolean[] out = new boolean[w * h];
        boolean any = false;
        for (int i = 0; i < out.length; i++) {
            if (on[i] && !eroded[i]) {
                out[i] = true;
                any = true;
            }
        }
        return any ? out : null;
    }
}
