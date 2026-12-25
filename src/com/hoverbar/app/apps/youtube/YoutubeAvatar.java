package com.hoverbar.app.apps.youtube;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.StateListDrawable;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;

import com.hoverbar.app.Glass;

import java.util.ArrayList;
import java.util.List;

/**
 * YouTube 第四格（「你」）头像抓取，只服务本家。
 *
 * <p>原生格子结构（旧版真机日志实证）：ConstraintLayout 里有
 * ClippedCircularImageView（头像）+ AppCompatImageView（角标/占位实心圆）。
 * 统一取图按面积挑最大的 ImageView 再把 drawable 往软件 Canvas 上画，
 * 两处都踩雷：可能挑中占位圆；头像多是硬件位图，draw 直接抛
 * IllegalArgumentException，于是第四格一直没头像。
 *
 * <p>这里只认圆形/头像 ImageView：先解包 drawable 直取位图原图
 * （硬件位图拷贝成软件位图，不走 draw），再原实例栅格化，最后直绘
 * 那个 View。person 线框占位图按不透明覆盖率拒收，抓空保留上一份
 * 好头像不覆盖，等宿主异步加载完由 setImage 钩子再刷新。
 */
public final class YoutubeAvatar {

    private static Bitmap lastGood;
    private static boolean loggedPath;

    private YoutubeAvatar() {}

    /** 抓第四格头像；抓不到返回上一份好头像（没有则 null），不拿占位图顶替。 */
    public static synchronized Bitmap capture(View cell) {
        if (cell == null) return lastGood;
        try {
            List<ImageView> images = new ArrayList<>();
            collect(cell, images, 0);
            StringBuilder diag = new StringBuilder();
            // ① 圆形/头像 ImageView 优先。
            for (ImageView iv : images) {
                String cn = iv.getClass().getSimpleName();
                if (!cn.contains("Circular") && !cn.contains("Avatar")) continue;
                Bitmap b = fromImageView(iv, diag);
                if (b != null) return keep(b, cn);
            }
            // ② 没有圆形 View：只认照片型位图叶子（多色），不认纯色/线框占位。
            for (ImageView iv : images) {
                Drawable d = iv.getDrawable();
                if (d == null) continue;
                Bitmap leaf = bitmapLeaf(d);
                if (leaf != null && filled(leaf) && distinctColors(leaf) > 8) {
                    return keep(circleCrop(leaf), "照片位图");
                }
                diag.append(iv.getClass().getSimpleName()).append(':')
                        .append(d.getClass().getSimpleName()).append(' ');
            }
            Glass.warnOnce("youtube-avatar-miss",
                    "YouTube:第四格头像没抓到 候选=" + diag
                            + "保留上一份=" + (lastGood != null));
        } catch (Throwable t) {
            Glass.warnOnce("youtube-avatar-fail", "YouTube:第四格头像抓取失败 " + t);
        }
        return lastGood;
    }

    private static Bitmap keep(Bitmap b, String path) {
        if (b == null) return lastGood;
        lastGood = b;
        if (!loggedPath) {
            loggedPath = true;
            Glass.log("YouTube:第四格头像已抓到 路径=" + path
                    + " 尺寸=" + b.getWidth() + "x" + b.getHeight());
        }
        return b;
    }

    private static Bitmap fromImageView(ImageView iv, StringBuilder diag) {
        Drawable d = iv.getDrawable();
        diag.append(iv.getClass().getSimpleName())
                .append(' ').append(iv.getWidth()).append('x').append(iv.getHeight())
                .append(" d=").append(d == null ? "null"
                        : d.getClass().getSimpleName() + " "
                                + d.getIntrinsicWidth() + "x" + d.getIntrinsicHeight())
                .append(' ');
        if (d != null) {
            Bitmap leaf = bitmapLeaf(d);
            if (leaf != null && filled(leaf)) return circleCrop(leaf);
            Bitmap raw = rasterOriginal(d);
            if (raw != null && filled(raw)) return circleCrop(raw);
        }
        // drawable 两条路都失手：直绘这个 View（临时恢复 alpha/可见性，画完还原）。
        float oldAlpha = iv.getAlpha();
        int oldVis = iv.getVisibility();
        try {
            int w = iv.getWidth();
            int h = iv.getHeight();
            if (w <= 0 || h <= 0) return null;
            iv.setAlpha(1f);
            if (oldVis != View.VISIBLE) iv.setVisibility(View.VISIBLE);
            Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            iv.draw(new Canvas(b));
            return filled(b) ? circleCrop(b) : null;
        } catch (Throwable ignored) {
            return null;
        } finally {
            iv.setAlpha(oldAlpha);
            iv.setVisibility(oldVis);
        }
    }

    /** 解包 Layer/Inset/StateList 找 BitmapDrawable 叶子，硬件位图拷贝成软件位图。 */
    private static Bitmap bitmapLeaf(Drawable d) {
        try {
            List<Drawable> flat = new ArrayList<>();
            unwrap(d, flat, 0);
            for (Drawable leaf : flat) {
                if (!(leaf instanceof BitmapDrawable)) continue;
                Bitmap bm = ((BitmapDrawable) leaf).getBitmap();
                if (bm == null || bm.isRecycled()) continue;
                Bitmap out = bm;
                if (bm.getConfig() == Bitmap.Config.HARDWARE) {
                    out = bm.copy(Bitmap.Config.ARGB_8888, false);
                    if (out == null) continue;
                }
                int max = Math.max(out.getWidth(), out.getHeight());
                if (max > 256) {
                    float s = 256f / max;
                    Bitmap scaled = Bitmap.createScaledBitmap(out,
                            Math.max(1, Math.round(out.getWidth() * s)),
                            Math.max(1, Math.round(out.getHeight() * s)), true);
                    if (scaled != null) out = scaled;
                }
                if (hasInk(out)) return out;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static void unwrap(Drawable d, List<Drawable> out, int depth) {
        if (d == null || depth > 4) return;
        out.add(d);
        try {
            if (d instanceof LayerDrawable) {
                LayerDrawable ld = (LayerDrawable) d;
                for (int i = 0; i < ld.getNumberOfLayers(); i++) {
                    unwrap(ld.getDrawable(i), out, depth + 1);
                }
            } else if (d instanceof InsetDrawable) {
                unwrap(((InsetDrawable) d).getDrawable(), out, depth + 1);
            } else if (d instanceof StateListDrawable) {
                Drawable cur = ((StateListDrawable) d).getCurrent();
                if (cur != null && cur != d) unwrap(cur, out, depth + 1);
            }
        } catch (Throwable ignored) {
        }
    }

    /** 把原 drawable 本身画一份（不走 ConstantState 副本），bounds/alpha 画完还原。 */
    private static Bitmap rasterOriginal(Drawable d) {
        Rect oldBounds = null;
        int oldAlpha = 255;
        try {
            int iw = d.getIntrinsicWidth();
            int ih = d.getIntrinsicHeight();
            int side = iw > 0 && ih > 0 ? Math.max(iw, ih) : 128;
            side = Math.min(256, Math.max(48, side));
            oldBounds = new Rect(d.getBounds());
            oldAlpha = d.getAlpha();
            d.setAlpha(255);
            Bitmap b = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888);
            d.setBounds(0, 0, side, side);
            d.draw(new Canvas(b));
            return hasInk(b) ? b : null;
        } catch (Throwable ignored) {
            return null;
        } finally {
            try {
                if (oldBounds != null) d.setBounds(oldBounds);
                d.setAlpha(oldAlpha);
            } catch (Throwable ignored) {
            }
        }
    }

    /** 实心覆盖判据：照片/字母头像不透明像素占大半，person 线框占位只有描边。 */
    private static boolean filled(Bitmap b) {
        if (b == null || b.getWidth() < 8 || b.getHeight() < 8) return false;
        int stepX = Math.max(1, b.getWidth() / 32);
        int stepY = Math.max(1, b.getHeight() / 32);
        int total = 0;
        int opaque = 0;
        for (int y = stepY / 2; y < b.getHeight(); y += stepY) {
            for (int x = stepX / 2; x < b.getWidth(); x += stepX) {
                total++;
                if ((b.getPixel(x, y) >>> 24) > 128) opaque++;
            }
        }
        return total > 0 && opaque * 100 / total >= 45;
    }

    private static boolean hasInk(Bitmap b) {
        if (b == null) return false;
        int stepX = Math.max(1, b.getWidth() / 16);
        int stepY = Math.max(1, b.getHeight() / 16);
        for (int y = 0; y < b.getHeight(); y += stepY) {
            for (int x = 0; x < b.getWidth(); x += stepX) {
                if ((b.getPixel(x, y) >>> 24) > 16) return true;
            }
        }
        return false;
    }

    private static int distinctColors(Bitmap b) {
        java.util.Set<Integer> colors = new java.util.HashSet<>();
        int stepX = Math.max(1, b.getWidth() / 16);
        int stepY = Math.max(1, b.getHeight() / 16);
        for (int y = 0; y < b.getHeight() && colors.size() <= 8; y += stepY) {
            for (int x = 0; x < b.getWidth() && colors.size() <= 8; x += stepX) {
                int p = b.getPixel(x, y);
                if ((p >>> 24) > 128) colors.add(p & 0xF0F0F0);
            }
        }
        return colors.size();
    }

    /** 方形头像居中裁成圆形（原生第四格头像就是圆的）。 */
    private static Bitmap circleCrop(Bitmap src) {
        if (src == null) return null;
        int side = Math.min(src.getWidth(), src.getHeight());
        if (side < 8) return null;
        Bitmap out = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        Path path = new Path();
        path.addCircle(side / 2f, side / 2f, side / 2f, Path.Direction.CW);
        c.clipPath(path);
        int dx = (src.getWidth() - side) / 2;
        int dy = (src.getHeight() - side) / 2;
        c.drawBitmap(src, new Rect(dx, dy, dx + side, dy + side),
                new Rect(0, 0, side, side), p);
        return out;
    }

    private static void collect(View v, List<ImageView> images, int depth) {
        if (v == null || depth > 5) return;
        if (v instanceof ImageView) images.add((ImageView) v);
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                collect(g.getChildAt(i), images, depth + 1);
            }
        }
    }
}
