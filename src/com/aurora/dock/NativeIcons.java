package com.aurora.dock;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CompoundButton;
import android.widget.ImageView;
import android.widget.TextView;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Locale;

/**
 * 原生底栏图标的统一取法（微信 / QQ / YouTube / 淘宝 / 得物 / 小红书 / 闲鱼 / 拼多多 / 贴吧…）。
 *
 * 用户要的效果只有一句话：**高亮那一格是原生实心（着色），其余格是原生线性**。
 * 各家内部实现完全不一样（ImageView + StateListDrawable、自绘 Canvas、Litho、纯图片格子…），
 * 所以这里统一成「一格两套」来取，渲染层只按当前高亮挑：
 *
 *   line —— 该格**未选中**时的原生图标（线性）
 *   fill —— 该格**选中**时的原生图标（实心）
 *
 * 取法按可靠性排序，任一层拿到就行：
 *
 *   ① **drawable 状态解析**：ImageView 的 src / TextView 的 compound drawable 大概率是一个
 *      StateListDrawable。不去看「现在屏幕上是不是选中」，而是直接把它的「选中态」和
 *      「未选中态」各画一份 —— 这样**没被点过的那几格也能马上拿到实心版**，
 *      不用等用户把每个 tab 都点一遍。
 *   ② **图标 View 单独画**：格子里没有 drawable 时，按几何找最像图标的那块自己画。
 *   ③ **整格自己画**：摘掉格子背景、把文字变透明，只留图标。
 *   ④ **整条底栏快照后按格子裁**：前三层都失手时才走。这一层不依赖 ImageView / drawable /
 *      类名 / 自绘实现，宿主怎么画底栏都能把那一格原样抠下来 ——
 *      0.1.22 那批「QQ / 小红书 / 淘宝首页 / YouTube 我 取不到」就是缺这一层。
 *
 * 还有一个容易忽略的点：视频类宿主里那种「自己的头像」图标是照片，不是单色矢量。
 * 这种图标不能再按强调色 tint（tint 之后就是一块纯色圆饼），这里用 {@link Variant#keepColor}
 * 标出来，渲染层对它保留原色。
 */
final class NativeIcons {

    /** 栅格化边长：24dp 图标在 3.x 屏上约 80px，按 2 倍以上画，缩下去才不锯齿。 */
    private static final int RASTER_MIN = 96;
    private static final int RASTER_MAX = 256;

    private NativeIcons() {
    }

    /** 一格的两套原生图标。任一份都可能是 null（宿主确实给不出来）。 */
    static final class Variant {
        Bitmap line;
        Bitmap fill;
        /** 照片型图标（头像这类）：不要着色，否则会变成一块纯色。 */
        boolean keepColor;

        boolean any() {
            return line != null || fill != null;
        }
    }

    /** 整条原生底栏的一张快照，按格子矩形裁下来就是那一格原样。 */
    static final class Shot {
        Bitmap bmp;
        float scale;
        int barX;
        int barY;
    }

    // ------------------------------------------------------------------ 取一格

    /**
     * @param cell     底栏里的一个格子
     * @param selected 取这一份的时候，这一格是不是选中态（决定「这次抓到的是实心还是线性」）
     * @param shot     整条底栏的快照，可传 null（第 ④ 层会用）
     */
    static Variant capture(View cell, boolean selected, Shot shot) {
        Variant v = new Variant();
        if (cell == null) return v;
        try {
            // ① drawable 的两套状态：不依赖「现在屏幕上是不是选中」，一次拿全。
            Drawable d = findDrawable(cell);
            if (d != null) {
                // 先把「未选中」那一份画出来，再逐个试选中 / 勾选 / 激活三种状态，
                // 取第一份**和未选中不一样**的当实心版。不能反过来：以前是「第一次试的
                // 就是实心版」，一旦后一次试出来的不一样就把错的当成实心版用了。
                Bitmap off = raster(d, new int[]{android.R.attr.state_enabled});
                if (off != null) v.line = polish(off);
                int[][] onStates = {
                        {android.R.attr.state_enabled, android.R.attr.state_selected},
                        {android.R.attr.state_enabled, android.R.attr.state_checked},
                        {android.R.attr.state_enabled, android.R.attr.state_activated}
                };
                for (int i = 0; i < onStates.length && v.fill == null; i++) {
                    Bitmap on = raster(d, onStates[i]);
                    if (on == null) continue;
                    if (off != null && same(off, on)) continue;
                    v.fill = polish(on);
                }
            }
            // ②③④ 只有 drawable 一路完全失手时才走，避免把「文字」当成图标抓下来。
            if (!v.any()) {
                Bitmap one = null;
                View iconView = findIconView(cell);
                if (iconView != null) one = drawView(iconView);
                if (one == null) one = GlassDockController.iconByDrawingCell(cell);
                if (one == null) one = cropIcon(shot, cell);
                if (one != null) {
                    if (selected) v.fill = one;
                    else v.line = one;
                }
            }
            // 关键一步：这一格**当时是选中态**、又没能解析出「另一套」时，抓到的这张就是
            // 实心态本身，绝不能当线性版用 —— 淘宝首页就是这么把「淘」logo 当成小房子存下来的。
            // 这种情况下把它归到实心版，线性那一份交给调用方用同款图标补。
            if (selected && v.fill == null && v.line != null) {
                v.fill = v.line;
                v.line = null;
            }
            v.keepColor = looksPhotographic(v.fill != null ? v.fill : v.line);
        } catch (Throwable ignored) {
        }
        return v;
    }

    /**
     * 抓末格头像（Instagram 个人主页 / YouTube「你」）。
     * 头像多是方形照片，usableIcon 的「实心方块」闸会误杀，所以这条路不走 scrub。
     *
     * 不能只拿格子里第一个 drawable：YouTube 那格里先放着 person 占位矢量，
     * 头像是异步加载后换上的另一个 ImageView / 背景，拿第一个就永远是占位图
     * （0.2.21 真机：YouTube 头像一直不显示）。所以全格扫描所有 drawable
     * （src / 背景 / compound / button）与图标 View，**只认照片型**
     * （{@link #looksPhotographic}）的那一份；只有占位图时返回 null，
     * 上层短间隔重试，等头像加载完再抓。
     */
    static Bitmap captureAvatar(View cell) {
        if (cell == null) return null;
        try {
            java.util.List<Drawable> drawables = new java.util.ArrayList<>();
            java.util.List<View> views = new java.util.ArrayList<>();
            collectAvatarCandidates(cell, drawables, views, 0);
            // 解包嵌套 drawable：Glide/宿主常把头像包在 Layer/Inset/StateList 里，
            // 外层不是 BitmapDrawable，旧判据只认外层是位图或照片型，字母头像
            // （单色圆+字母）照片判定也过不了 —— YouTube 头像一直抓不到就是这条。
            java.util.List<Drawable> flat = new java.util.ArrayList<>();
            for (Drawable d : drawables) unwrapDrawable(d, flat, 0);
            for (Drawable d : flat) {
                int[][] states = {
                        {android.R.attr.state_enabled},
                        {android.R.attr.state_enabled, android.R.attr.state_selected},
                        {}
                };
                for (int[] state : states) {
                    Bitmap b = raster(d, state);
                    if (b == null) continue;
                    Bitmap p = polishAvatar(b);
                    if (p != null && (d instanceof BitmapDrawable
                            || looksPhotographic(p) || looksFilledAvatar(p))) return p;
                }
            }
            // 图标 View 自己画：不用 polish（抠底色会伤头像），只裁透明边。
            // 候选按面积从小到大，头像那块通常是格子里最小的方形 View。
            java.util.Collections.sort(views, (a, b) ->
                    (a.getWidth() * a.getHeight()) - (b.getWidth() * b.getHeight()));
            for (View v : views) {
                if (v == cell) continue;
                Bitmap b = drawViewRaw(v);
                if (b == null) continue;
                Bitmap p = polishAvatar(b);
                if (p != null && (looksPhotographic(p) || looksFilledAvatar(p))) return p;
            }
            Bitmap b = GlassDockController.iconByDrawingCell(cell);
            if (b != null) {
                Bitmap p = polishAvatar(b);
                if (p != null && (looksPhotographic(p) || looksFilledAvatar(p))) return p;
            }
            logAvatarMiss(cell, flat, views);
        } catch (Throwable ignored) {
        }
        return null;
    }

    /** 递归解包 Layer/Inset/StateList 等容器 drawable，收集叶子。 */
    private static void unwrapDrawable(Drawable d, java.util.List<Drawable> out, int depth) {
        if (d == null || depth > 4) return;
        out.add(d);
        try {
            if (d instanceof android.graphics.drawable.LayerDrawable) {
                android.graphics.drawable.LayerDrawable ld =
                        (android.graphics.drawable.LayerDrawable) d;
                for (int i = 0; i < ld.getNumberOfLayers(); i++) {
                    unwrapDrawable(ld.getDrawable(i), out, depth + 1);
                }
            } else if (d instanceof android.graphics.drawable.InsetDrawable) {
                unwrapDrawable(((android.graphics.drawable.InsetDrawable) d).getDrawable(),
                        out, depth + 1);
            } else if (d instanceof android.graphics.drawable.StateListDrawable) {
                android.graphics.drawable.StateListDrawable sd =
                        (android.graphics.drawable.StateListDrawable) d;
                for (int i = 0; i < sd.getStateCount(); i++) {
                    unwrapDrawable(sd.getStateDrawable(i), out, depth + 1);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    /**
     * 实心头像判据：裁边后近方形且不透明像素占包围盒四成以上。
     * 字母头像（单色圆+字母）照片判定过不了，但它是实心圆（覆盖率约 78%）；
     * person 占位是线框人形，覆盖率只有一两成，在这里被挡掉。
     */
    private static boolean looksFilledAvatar(Bitmap b) {
        if (b == null || b.isRecycled()) return false;
        int w = b.getWidth(), h = b.getHeight();
        if (w < 12 || h < 12) return false;
        float ratio = (float) w / (float) h;
        if (ratio < 0.75f || ratio > 1.33f) return false;
        int stepX = Math.max(1, w / 48), stepY = Math.max(1, h / 48);
        int total = 0, opaque = 0;
        for (int y = 0; y < h; y += stepY) {
            for (int x = 0; x < w; x += stepX) {
                total++;
                if (Color.alpha(b.getPixel(x, y)) >= 128) opaque++;
            }
        }
        return total > 0 && opaque >= total * 0.42f;
    }

    /** 把一个 View 原样画成位图（不抠底色、不方形归一，头像专用）。 */
    private static Bitmap drawViewRaw(View v) {
        try {
            int w = v.getWidth(), h = v.getHeight();
            if (w <= 0 || h <= 0 || w > 1024 || h > 1024) return null;
            float scale = Math.min(2f, 512f / Math.max(w, h));
            if (scale < 1f) scale = 1f;
            Bitmap b = Bitmap.createBitmap(Math.max(1, (int) (w * scale)),
                    Math.max(1, (int) (h * scale)), Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(b);
            c.scale(scale, scale);
            v.draw(c);
            return b;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static final java.util.Set<String> AVATAR_MISS_LOGGED =
            java.util.Collections.synchronizedSet(new java.util.HashSet<>());

    /** 抓不到时打一行结构诊断（每种格子结构只打一次），下轮不用猜。 */
    private static void logAvatarMiss(View cell, java.util.List<Drawable> drawables,
                                      java.util.List<View> views) {
        try {
            StringBuilder sb = new StringBuilder();
            sb.append(cell.getClass().getSimpleName()).append('[');
            for (View v : views) sb.append(v.getClass().getSimpleName()).append(' ');
            sb.append("] drawables=[");
            for (Drawable d : drawables) sb.append(d.getClass().getSimpleName()).append(' ');
            sb.append(']');
            if (AVATAR_MISS_LOGGED.add(sb.toString())) {
                Glass.log("Dock:末格头像未抓到 结构=" + sb);
            }
        } catch (Throwable ignored) {
        }
    }

    /** 递归收集格子里全部 drawable 与候选图标 View（头像可能不在第一个 ImageView 上）。 */
    private static void collectAvatarCandidates(View v, java.util.List<Drawable> drawables,
                                                java.util.List<View> views, int depth) {
        if (v == null || depth > 8) return;
        try {
            views.add(v);
            if (v instanceof ImageView) {
                Drawable d = ((ImageView) v).getDrawable();
                if (d != null) drawables.add(d);
            }
            Drawable bg = v.getBackground();
            // 背景只认位图型（头像可能设在背景上）；纯色/涟漪背景不进候选，
            // 免得实心判据把一整块底色当头像。
            if (bg instanceof BitmapDrawable) drawables.add(bg);
            if (v instanceof CompoundButton) {
                Drawable d = ((CompoundButton) v).getButtonDrawable();
                if (d != null) drawables.add(d);
            }
            if (v instanceof TextView) {
                TextView t = (TextView) v;
                Drawable[] ds = t.getCompoundDrawables();
                for (int i = 0; ds != null && i < ds.length; i++) {
                    if (ds[i] != null) drawables.add(ds[i]);
                }
                Drawable[] dr = t.getCompoundDrawablesRelative();
                for (int i = 0; dr != null && i < dr.length; i++) {
                    if (dr[i] != null) drawables.add(dr[i]);
                }
            }
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) {
                    collectAvatarCandidates(g.getChildAt(i), drawables, views, depth + 1);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    /**
     * 头像专用后处理：只裁透明边，不抠底色、不方形归一。
     * polish 的 stripCellBackground 会把照片四角同色区域抠掉，padSquare 又加留白，
     * 头像裁圆后会缺角/变小；这里原样保留照片，裁圆交给 IconPick。
     */
    private static Bitmap polishAvatar(Bitmap b) {
        if (b == null || b.isRecycled()) return null;
        Bitmap t = trimTransparent(b);
        if (t == null || !hasInk(t)) return null;
        if (Math.min(t.getWidth(), t.getHeight()) < 12) return null;
        return t;
    }

    /** 整条底栏画成一张位图（叠了 2 倍栅格，格子图标才够清）。 */
    static Shot snapshot(ViewGroup bar) {
        if (bar == null) return null;
        int w = bar.getWidth();
        int h = bar.getHeight();
        if (w <= 0 || h <= 0) return null;
        float s = Math.min(2f, Math.min(2400f / w, 720f / h));
        if (s < 1f) s = 1f;
        Bitmap b = null;
        try {
            b = Bitmap.createBitmap(Math.max(1, (int) (w * s)), Math.max(1, (int) (h * s)),
                    Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(b);
            c.scale(s, s);
            // 直接画底栏本身：View.draw() 不会应用它自己的 alpha（alpha 是父容器 drawChild
            // 那一步才乘上去的），所以就算我们为了给玻璃让位把底栏压成 alpha=0，
            // 这里照样能把它的内容画出来。
            bar.draw(c);
        } catch (Throwable t) {
            if (b != null) b.recycle();
            return null;
        }
        Shot sh = new Shot();
        sh.bmp = b;
        sh.scale = s;
        int[] p = new int[2];
        try {
            bar.getLocationInWindow(p);
            sh.barX = p[0];
            sh.barY = p[1];
        } catch (Throwable ignored) {
        }
        return sh;
    }

    /**
     * 从底栏快照里把这一格抠出来。
     *
     * 先按「格子上方 63%」抠（图标在上面、文字在下面，这样文字不会混进来）；
     * 那一块没内容（图标居中、标签被关掉）再退回整格。
     */
    static Bitmap cropIcon(Shot shot, View cell) {
        if (shot == null || shot.bmp == null || shot.bmp.isRecycled() || cell == null) return null;
        try {
            int[] p = new int[2];
            cell.getLocationInWindow(p);
            int left = p[0] - shot.barX;
            int top = p[1] - shot.barY;
            int w = cell.getWidth();
            int h = cell.getHeight();
            if (w <= 0 || h <= 0) return null;
            int x = Math.round(left * shot.scale);
            int y = Math.round(top * shot.scale);
            int cw = Math.round(w * shot.scale);
            int ch = Math.round(h * shot.scale);
            if (cw <= 4 || ch <= 4) return null;
            // 越界夹一下，别把 Bitmap.createBitmap 抛出来。
            if (x < 0) {
                cw += x;
                x = 0;
            }
            if (y < 0) {
                ch += y;
                y = 0;
            }
            cw = Math.min(cw, shot.bmp.getWidth() - x);
            ch = Math.min(ch, shot.bmp.getHeight() - y);
            if (cw <= 4 || ch <= 4) return null;
            Bitmap whole = Bitmap.createBitmap(shot.bmp, x, y, cw, ch);
            int topH = Math.max(8, (int) (ch * 0.63f));
            Bitmap upper = Bitmap.createBitmap(whole, 0, 0, cw, Math.min(topH, ch));
            Bitmap a = polish(upper);
            if (a != null) return a;
            return polish(whole);
        } catch (Throwable t) {
            return null;
        }
    }

    // ------------------------------------------------------------ drawable 两态

    /**
     * 把 drawable 按「选中 / 未选中」各画一份。
     *
     * StateListDrawable 是最常见的一种（微信、YouTube、淘宝、得物都是），直接按状态取对应的
     * 那一份画出来，比等用户点过每一格再去抓稳得多。不是状态图（单张矢量 / 位图）时，
     * 两次结果一样，上层会把 fill 丢掉。
     */
    /** 按指定状态把 drawable 栅格化；不改动宿主手上那一个实例（复制一份 ConstantState）。 */
    private static Bitmap raster(Drawable src, int[] state) {
        Drawable d = src;
        try {
            Drawable.ConstantState cs = src.getConstantState();
            if (cs != null) {
                Drawable copy = cs.newDrawable();
                if (copy != null) d = copy;
            }
            d.setState(state);
        } catch (Throwable ignored) {
        }
        int iw = d.getIntrinsicWidth();
        int ih = d.getIntrinsicHeight();
        if (iw <= 0 || ih <= 0) return null;
        int side = Math.max(iw, ih);
        int target = Math.min(RASTER_MAX, Math.max(RASTER_MIN, Math.max(side, 128)));
        int bw = Math.max(1, Math.round(target * (iw / (float) side)));
        int bh = Math.max(1, Math.round(target * (ih / (float) side)));
        try {
            Bitmap b = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(b);
            d.setBounds(0, 0, bw, bh);
            d.draw(c);
            return b;
        } catch (Throwable t) {
            return null;
        }
    }

    /** 两张位图是不是一模一样（用来判断「这个 drawable 其实没有两套状态」）。 */
    static boolean same(Bitmap a, Bitmap b) {
        if (a == null || b == null) return false;
        if (a == b) return true;
        if (a.getWidth() != b.getWidth() || a.getHeight() != b.getHeight()) return false;
        try {
            int w = a.getWidth();
            int h = a.getHeight();
            int stepX = Math.max(1, w / 16);
            int stepY = Math.max(1, h / 16);
            for (int y = 0; y < h; y += stepY) {
                for (int x = 0; x < w; x += stepX) {
                    if (a.getPixel(x, y) != b.getPixel(x, y)) return false;
                }
            }
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    // ---------------------------------------------------------------- 单独画图标

    /** 格子里第一个 ImageView（图标一般就在这儿）。 */
    static View findIconView(View cell) {
        if (cell == null) return null;
        if (cell instanceof ImageView) return cell;
        if (cell instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) cell;
            for (int i = 0; i < g.getChildCount(); i++) {
                View r = findIconView(g.getChildAt(i));
                if (r != null) return r;
            }
        }
        return null;
    }

    /** 只把一个图标 View 画下来（摘掉它自己的背景，按 2 倍栅格化）。 */
    private static Bitmap drawView(View icon) {
        if (icon == null) return null;
        android.graphics.drawable.Drawable oldBg = null;
        boolean bgCleared = false;
        try {
            int w = icon.getWidth();
            int h = icon.getHeight();
            if (w <= 0 || h <= 0 || w > 1024 || h > 1024) return null;
            float scale = Math.min(2f, 512f / Math.max(w, h));
            if (scale < 1f) scale = 1f;
            oldBg = icon.getBackground();
            if (oldBg != null) {
                icon.setBackground(null);
                bgCleared = true;
            }
            Bitmap b = Bitmap.createBitmap(Math.max(1, (int) (w * scale)),
                    Math.max(1, (int) (h * scale)), Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(b);
            c.scale(scale, scale);
            icon.draw(c);
            return polish(b);
        } catch (Throwable ignored) {
            return null;
        } finally {
            if (bgCleared) {
                try {
                    icon.setBackground(oldBg);
                } catch (Throwable ignored) {
                }
            }
        }
    }

    // -------------------------------------------------------------- 位图后处理

    /** 抠底色 → 裁空白 → 方形归一；画不出东西的返回 null。 */
    static Bitmap polish(Bitmap b) {
        if (b == null || b.isRecycled()) return null;
        stripCellBackground(b);
        Bitmap t = trimTransparent(b);
        if (t == null || !hasInk(t)) return null;
        return padSquare(squareUp(cropTopIfTall(t)));
    }

    /**
     * 又高又瘦 = 「图标 + 文字」一起框进来了（宿主自己在 onDraw 里画文字时会这样）。
     * 按上方 62% 裁一段，剩下的就是图标本身；不然方形归一会把图标上半截和下面的字一起框进来。
     */
    static Bitmap cropTopIfTall(Bitmap b) {
        try {
            if (b == null) return null;
            int w = b.getWidth();
            int h = b.getHeight();
            if (w <= 0 || h <= 0) return b;
            if (h < w * 1.45f) return b;
            int keep = Math.max(1, (int) (h * 0.62f));
            Bitmap cut = Bitmap.createBitmap(b, 0, 0, w, keep);
            Bitmap again = trimTransparent(cut);
            return again != null ? again : cut;
        } catch (Throwable t) {
            return b;
        }
    }

    /**
     * 把图标居中放进一个正方形画布。
     *
     * 玻璃层是按 24dp 的方框等比铺（Fit）的：宽高比不是 1 的位图会被缩到只剩一半大小。
     * 得物那几颗被报「有点小」就是这个原因 —— 抓下来的图是「图标 + 一点留白」的扁条，
     * 铺进方框之后图标只占中间一小块。补成方形之后，长边正好顶满 24dp。
     */
    /** 图标墨迹占画布的比例：所有来源（矢量 / 取形 / 手绘）统一按这个留白量。 */
    static final float INK_RATIO = 0.88f;

    static Bitmap padSquare(Bitmap b) {
        if (b == null || b.isRecycled()) return null;
        try {
            int w = b.getWidth();
            int h = b.getHeight();
            if (w <= 0 || h <= 0) return b;
            int side = Math.max(w, h);
            // 留一圈白：图标只占 88%，铺到 24dp 时跟原生底栏的视觉重量一致，
            // 不会像以前那样每颗都顶满格子（顶满就显得又胖又挤）。
            int box = Math.max(side + 2, Math.round(side / INK_RATIO));
            Bitmap out = Bitmap.createBitmap(box, box, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(out);
            c.drawBitmap(b, (box - w) / 2f, (box - h) / 2f, null);
            return out;
        } catch (Throwable t) {
            return b;
        }
    }

    /** 把和四角同色的像素抠成透明（宿主给格子铺了一层纯色底时用）。 */
    static void stripCellBackground(Bitmap b) {
        try {
            int w = b.getWidth();
            int h = b.getHeight();
            if (w < 4 || h < 4) return;
            int c00 = b.getPixel(0, 0);
            int c10 = b.getPixel(w - 1, 0);
            int c01 = b.getPixel(0, h - 1);
            int c11 = b.getPixel(w - 1, h - 1);
            if (Color.alpha(c00) < 200) return; // 本来就是透明底
            if (!near(c00, c10) || !near(c00, c01) || !near(c00, c11)) return;
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    if (near(b.getPixel(x, y), c00)) b.setPixel(x, y, 0);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    static boolean near(int a, int b) {
        return Math.abs(((a >> 16) & 0xFF) - ((b >> 16) & 0xFF)) < 18
                && Math.abs(((a >> 8) & 0xFF) - ((b >> 8) & 0xFF)) < 18
                && Math.abs((a & 0xFF) - (b & 0xFF)) < 18;
    }

    /** 裁掉四周的透明空白，图标本身铺满。 */
    static Bitmap trimTransparent(Bitmap b) {
        if (b == null) return null;
        try {
            int w = b.getWidth();
            int h = b.getHeight();
            int left = w, top = h, right = -1, bottom = -1;
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    if (Color.alpha(b.getPixel(x, y)) > 24) {
                        if (x < left) left = x;
                        if (x > right) right = x;
                        if (y < top) top = y;
                        if (y > bottom) bottom = y;
                    }
                }
            }
            if (right < 0 || bottom < 0) return null;
            int cw = right - left + 1;
            int ch = bottom - top + 1;
            if (cw == w && ch == h) return b;
            return Bitmap.createBitmap(b, left, top, cw, ch);
        } catch (Throwable t) {
            return null;
        }
    }

    /** 又宽又扁＝把文字 / 留白一起框进来了，按中间裁成方形（否则缩到 24dp 只剩一小块）。 */
    static Bitmap squareUp(Bitmap b) {
        try {
            if (b == null) return null;
            int w = b.getWidth();
            int h = b.getHeight();
            if (w <= 0 || h <= 0) return b;
            float ratio = w / (float) h;
            if (ratio <= 1.45f && ratio >= 0.69f) return b;
            int side = Math.min(w, h);
            if (side <= 0) return b;
            int left = Math.max(0, (w - side) / 2);
            int top = Math.max(0, (h - side) / 2);
            Bitmap cut = Bitmap.createBitmap(b, left, top, side, side);
            Bitmap again = trimTransparent(cut);
            return (again != null && hasInk(again)) ? again : cut;
        } catch (Throwable t) {
            return b;
        }
    }

    /** 位图里有没有像素（全透明 = 没画东西）。 */
    static boolean hasInk(Bitmap b) {
        if (b == null || b.isRecycled()) return false;
        try {
            int w = b.getWidth();
            int h = b.getHeight();
            // 采样别太稀：24dp 的细线图标按 12 等分扫，很容易一格都扫不到。
            int stepX = Math.max(1, w / 24);
            int stepY = Math.max(1, h / 24);
            for (int y = 0; y < h; y += stepY) {
                for (int x = 0; x < w; x += stepX) {
                    if (Color.alpha(b.getPixel(x, y)) > 20) return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    /**
     * 这张图能不能当图标用 —— 抓回来的图过不了这一关就直接丢掉，宁可用内置矢量 / 手绘。
     *
     * 以前只看「有没有像素」，于是把三种东西全放过去了：
     *   · **带底色的整格**（宿主给格子铺了纯色底，或者走「整格画一遍」那条路）——
     *     渲染层再着一次色就是一整块实心色，用户看到的就是「实心图标直接填满了」；
     *   · **实心方块**（抠底色没抠干净的残渣）—— 同上；
     *   · **空图 / 认错节点抓到的一小片**。
     *
     * 判据：四角必须透明；覆盖率在图标区间；外框内不能填得满满当当（方块 fill≈1，
     * 圆形图标 fill≈0.785，实心房子这类 fill≈0.8~0.9）。
     */
    static boolean usableIcon(Bitmap b) {
        if (b == null || b.isRecycled()) return false;
        try {
            int w = b.getWidth();
            int h = b.getHeight();
            if (w < 8 || h < 8) return false;
            // ① 四角不透明 = 带底色
            if (Color.alpha(b.getPixel(0, 0)) > 40
                    || Color.alpha(b.getPixel(w - 1, 0)) > 40
                    || Color.alpha(b.getPixel(0, h - 1)) > 40
                    || Color.alpha(b.getPixel(w - 1, h - 1)) > 40) return false;
            // ② 覆盖率 + 外框填充率
            int opaque = 0;
            int left = w, top = h, right = -1, bottom = -1;
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    if (Color.alpha(b.getPixel(x, y)) <= 60) continue;
                    opaque++;
                    if (x < left) left = x;
                    if (x > right) right = x;
                    if (y < top) top = y;
                    if (y > bottom) bottom = y;
                }
            }
            if (opaque <= 0) return false;
            float cov = opaque / (float) (w * h);
            if (cov < 0.02f || cov > 0.90f) return false;
            int bw = right - left + 1;
            int bh = bottom - top + 1;
            if (bw < 4 || bh < 4) return false;
            float fill = opaque / (float) (bw * bh);
            if (fill > 0.97f) return false;          // 实心方块
            if (cov > 0.62f && fill > 0.93f) return false;  // 大块实心残渣
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * 这张图要不要保留原色（不能按强调色 tint）。
     *
     * 两种情况：
     *   ① **照片型**（「我」那一格是用户头像）—— 颜色有几十上百种，tint 完就是一块纯色圆饼；
     *   ② **多色图标**（小红书中间那颗「红底白加号」、淘宝那种彩色 logo）——
     *      一 tint 就被压成一个单色剪影：红底和白加号变成同一个颜色，
     *      用户看到的就是「一块实心的＋」。
     *
     * ② 不能用「颜色种类多」来判 —— 单色图标的抗锯齿边缘量化之后也有十几种颜色。
     * 用色相 + 饱和度区分：单色图标要么整张没有饱和度（黑白灰），要么饱和度全在同一个
     * 色相上（纯红色图标）；「红底 + 白字」这种同时存在「高饱和有色像素」和
     * 「低饱和亮像素」，才是真的多色。
     */
    static boolean looksPhotographic(Bitmap b) {
        if (b == null || b.isRecycled()) return false;
        try {
            int w = b.getWidth();
            int h = b.getHeight();
            HashSet<Integer> colors = new HashSet<Integer>();
            int[][] hueBucket = new int[12][1];
            int total = 0;
            int colored = 0;
            int white = 0;
            int stepX = Math.max(1, w / 48);
            int stepY = Math.max(1, h / 48);
            float[] hsv = new float[3];
            for (int y = 0; y < h; y += stepY) {
                for (int x = 0; x < w; x += stepX) {
                    int c = b.getPixel(x, y);
                    if (Color.alpha(c) < 40) continue;
                    total++;
                    colors.add(((c >> 19) & 0x1F) << 10
                            | ((c >> 11) & 0x1F) << 5 | ((c >> 3) & 0x1F));
                    if (colors.size() > 60) return true;   // 照片
                    Color.colorToHSV(c, hsv);
                    if (hsv[1] > 0.30f && hsv[2] > 0.12f) {
                        colored++;
                        hueBucket[Math.min(11, (int) (hsv[0] / 30f))][0]++;
                    } else if (hsv[1] < 0.16f && hsv[2] > 0.78f) {
                        white++;
                    }
                }
            }
            if (total <= 0) return false;
            if (colored <= total * 0.12f) return false;      // 整张没有饱和度 = 单色图标
            // 有色 + 白 = 红底白加号这种。阈值放得很低（3.5%）：小红书那颗加号只占圆的
            // 五分之一，卡 12% 会漏掉它，漏掉就被着色压成一块纯红圆盘。
            // 单色图标的抗锯齿边是「本色的半透明」，不会被算成白色，所以不会误判。
            if (white >= total * 0.035f) return true;
            // 两种以上明显不同的色相（各自占比都超过 12%）= 多色
            int distinct = 0;
            for (int i = 0; i < 12; i++) {
                if (hueBucket[i][0] > total * 0.12f) distinct++;
            }
            return distinct >= 2;
        } catch (Throwable ignored) {
        }
        return false;
    }

    // ---------------------------------------------------------------- 找 drawable

    /**
     * 从这一格里找原生图标 drawable：ImageView 的 src、TextView 的 compound drawable、
     * CompoundButton 的 button。子容器递归找。
     */
    static Drawable findDrawable(View v) {
        if (v == null) return null;
        try {
            if (v instanceof ImageView) {
                Drawable d = ((ImageView) v).getDrawable();
                if (usable(d)) return d;
            }
            if (v instanceof CompoundButton) {
                Drawable d = ((CompoundButton) v).getButtonDrawable();
                if (usable(d)) return d;
            }
            if (v instanceof TextView) {
                TextView t = (TextView) v;
                Drawable[] ds = t.getCompoundDrawables();
                for (int i = 0; ds != null && i < ds.length; i++) {
                    if (usable(ds[i])) return ds[i];
                }
                Drawable[] dr = t.getCompoundDrawablesRelative();
                for (int i = 0; dr != null && i < dr.length; i++) {
                    if (usable(dr[i])) return dr[i];
                }
            }
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) {
                    Drawable d = findDrawable(g.getChildAt(i));
                    if (d != null) return d;
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    /** 有固有尺寸的才算图标（纯色块 / 分隔线这类 ShapeDrawable 不要）。 */
    private static boolean usable(Drawable d) {
        if (d == null) return false;
        try {
            return d.getIntrinsicWidth() > 0 && d.getIntrinsicHeight() > 0;
        } catch (Throwable t) {
            return false;
        }
    }

    /** 按几何找「最像图标」的一块（不碰文字、比格子小、偏上）。 */
    static View findIconByShape(View cell) {
        try {
            if (!(cell instanceof ViewGroup)) return null;
            int cw = cell.getWidth();
            int ch = cell.getHeight();
            if (cw <= 0 || ch <= 0) return null;
            int[] cl = new int[2];
            cell.getLocationInWindow(cl);
            View best = null;
            float bestScore = -1f;
            ArrayDeque<View> q = new ArrayDeque<View>();
            q.add(cell);
            int budget = 60;
            while (!q.isEmpty() && budget-- > 0) {
                View v = q.poll();
                if (v == null) continue;
                if (v != cell && v.getVisibility() == View.VISIBLE
                        && !(v instanceof TextView)) {
                    int w = v.getWidth();
                    int h = v.getHeight();
                    if (w > 0 && h > 0 && w <= cw * 0.95f && h <= ch * 0.85f) {
                        float ratio = (float) w / (float) h;
                        if (ratio > 0.5f && ratio < 2.0f) {
                            int[] vl = new int[2];
                            v.getLocationInWindow(vl);
                            float top = (vl[1] - cl[1]) / (float) ch;
                            String cn = v.getClass().getName().toLowerCase(Locale.ROOT);
                            float hint = (cn.contains("icon") || cn.contains("image")
                                    || cn.contains("img") || cn.contains("drawable")) ? 0.35f : 0f;
                            float score = (1f - Math.abs(ratio - 1f)) * 0.5f
                                    + (1f - Math.min(1f, Math.max(0f, top))) * 0.3f
                                    + hint;
                            if (score > bestScore) {
                                bestScore = score;
                                best = v;
                            }
                        }
                    }
                }
                if (v instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) v;
                    for (int i = 0; i < g.getChildCount(); i++) q.add(g.getChildAt(i));
                }
            }
            return best;
        } catch (Throwable t) {
            return null;
        }
    }
}
