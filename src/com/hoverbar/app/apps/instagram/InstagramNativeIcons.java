package com.hoverbar.app.apps.instagram;
// 平台层拆分回归分类（2026-12-17 用户定）：NativeIcons 的Instagram自家一份，只服务本家；liquid 纯显示件不动。

import com.hoverbar.app.Glass;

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
final class InstagramNativeIcons {

    /** 栅格化边长：24dp 图标在 3.x 屏上约 80px，按 2 倍以上画，缩下去才不锯齿。 */
    private static final int RASTER_MIN = 96;
    private static final int RASTER_MAX = 256;

    private InstagramNativeIcons() {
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
                if (one == null) one = iconByDrawingCell(cell);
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
        // 诊断从头记：旧版在整格渲染前清零，前面几条路为什么失手
        // （圆形 View 的 drawable 是什么、尺寸多少）全被抹掉，日志只剩
        // 渲染失败，看不出头像到底卡在哪一步（0.2.33 YouTube 实证）。
        avatarDiag.setLength(0);
        try {
            java.util.List<Drawable> drawables = new java.util.ArrayList<>();
            java.util.List<Drawable> bgDrawables = new java.util.ArrayList<>();
            java.util.List<View> views = new java.util.ArrayList<>();
            collectAvatarCandidates(cell, drawables, bgDrawables, views, 0);
            // ⓪ 圆形头像 View 优先（真机日志实证 YouTube 末格结构：
            // ConstraintLayout[Space… FrameLayout ClippedCircularImageView
            // AppCompatImageView]，drawables=[BitmapDrawable GradientDrawable]）。
            // 头像就在 ClippedCircularImageView 上，旁边 AppCompatImageView 的
            // GradientDrawable 是角标/占位实心圆 —— 通用扫描按实心判据会把
            // 它当头像抓走（真机末格显示一颗红圆），抓到后还锁死重试。
            // 所以圆形 ImageView 先抓（drawable 原实例 + 恢复 alpha 直绘），
            // 通用路再拒 GradientDrawable 与纯色实心图冒充。
            for (View v : views) {
                if (!(v instanceof ImageView)) continue;
                String cn = v.getClass().getSimpleName();
                if (!cn.contains("Circular") && !cn.contains("Avatar")) continue;
                Drawable d = ((ImageView) v).getDrawable();
                avatarDiag.append("圆View=").append(cn)
                        .append(' ').append(v.getWidth()).append('x').append(v.getHeight())
                        .append(" vis=").append(v.getVisibility())
                        .append(" d=").append(d == null ? "null"
                                : d.getClass().getSimpleName() + " "
                                        + d.getIntrinsicWidth() + "x"
                                        + d.getIntrinsicHeight())
                        .append(' ');
                if (d != null) {
                    // 先直取 BitmapDrawable 原图：头像常是硬件位图，
                    // 往软件 Canvas 上 draw 会抛 IllegalArgumentException
                    // （0.2.33 日志整格/整栏渲染双双 IAE），rasterOriginal
                    // 和直绘都会死在这一步；原图拷贝成软件位图绕开。
                    Bitmap leaf = bitmapLeaf(d);
                    Bitmap lp = leaf != null ? polishAvatar(leaf) : null;
                    if (lp != null && looksFilledAvatar(lp) && !isPlaceholderDisc(lp)) {
                        logAvatarPath("圆形头像View原图");
                        return lp;
                    }
                    Bitmap raw = rasterOriginal(d);
                    Bitmap p = raw != null ? polishAvatar(raw) : null;
                    // 圆形头像 View 上的 drawable 就是头像本身，不再用
                    // 纯色判据拒：字母头像（单色圆+小字母）不透明像素
                    // 九成同色，isUniformSolid 会把它误杀（YouTube 第四格
                    // 一直不是头像）。改用实心覆盖判据挡 person 线框占位。
                    if (p != null && looksFilledAvatar(p) && !isPlaceholderDisc(p)) {
                        logAvatarPath("圆形头像View drawable");
                        return p;
                    }
                }
                float oldAlpha = v.getAlpha();
                int oldVis = v.getVisibility();
                try {
                    v.setAlpha(1f);
                    if (oldVis != View.VISIBLE) v.setVisibility(View.VISIBLE);
                    Bitmap drawn = drawViewRaw(v);
                    Bitmap p = drawn != null ? polishAvatar(drawn) : null;
                    if (p != null && looksFilledAvatar(p) && !isPlaceholderDisc(p)) {
                        logAvatarPath("圆形头像View直绘");
                        return p;
                    }
                } finally {
                    v.setAlpha(oldAlpha);
                    v.setVisibility(oldVis);
                }
            }
            // 解包嵌套 drawable：Glide/宿主常把头像包在 Layer/Inset/StateList 里，
            // 外层不是 BitmapDrawable，旧判据只认外层是位图或照片型，字母头像
            // （单色圆+字母）照片判定也过不了 —— YouTube 头像一直抓不到就是这条。
            java.util.List<Drawable> flat = new java.util.ArrayList<>();
            for (Drawable d : drawables) unwrapDrawable(d, flat, 0);
            for (Drawable d : flat) {
                // BitmapDrawable 叶子直取原图（硬件位图拷贝），不走 draw。
                Bitmap leaf = bitmapLeaf(d);
                if (leaf != null) {
                    Bitmap p = polishAvatar(leaf);
                    if (p != null && !isUniformSolid(p)
                            && (looksPhotographic(p) || looksFilledAvatar(p))) {
                        logAvatarPath("drawable原图");
                        return p;
                    }
                }
                int[][] states = {
                        {android.R.attr.state_enabled},
                        {android.R.attr.state_enabled, android.R.attr.state_selected},
                        {}
                };
                for (int[] state : states) {
                    Bitmap b = raster(d, state);
                    if (b == null) continue;
                    Bitmap p = polishAvatar(b);
                    if (p != null && !isUniformSolid(p)
                            && !(d instanceof android.graphics.drawable.GradientDrawable)
                            && (d instanceof BitmapDrawable
                            || looksPhotographic(p) || looksFilledAvatar(p))) {
                        logAvatarPath("drawable");
                        return p;
                    }
                }
                // ConstantState 副本对图片加载库的 drawable 不可靠：位图常只挂在
                // 原实例上（副本是空的），或固有尺寸为 -1 让 raster 直接返回 null。
                // 副本三态都失手时，把原 drawable 本身画一份（同步主线程，画完还原
                // bounds/state/alpha，宿主那一帧不受影响）。
                Bitmap b = rasterOriginal(d);
                if (b != null) {
                    Bitmap p = polishAvatar(b);
                    if (p != null && !isUniformSolid(p)
                            && !(d instanceof android.graphics.drawable.GradientDrawable)
                            && (d instanceof BitmapDrawable
                            || looksPhotographic(p) || looksFilledAvatar(p))) {
                        logAvatarPath("drawable原实例");
                        return p;
                    }
                }
            }
            // 背景/前景上的头像（旧代码背景只认 BitmapDrawable，包一层就漏）：
            // 这条只认照片型或解包出的位图叶子，免得把选中药丸/纯色底当头像。
            java.util.List<Drawable> bgFlat = new java.util.ArrayList<>();
            for (Drawable d : bgDrawables) unwrapDrawable(d, bgFlat, 0);
            for (Drawable d : bgFlat) {
                Bitmap b = rasterOriginal(d);
                if (b == null) b = raster(d, new int[]{android.R.attr.state_enabled});
                if (b == null) continue;
                Bitmap p = polishAvatar(b);
                if (p != null && (d instanceof BitmapDrawable || looksPhotographic(p))) {
                    logAvatarPath("背景drawable");
                    return p;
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
                if (p != null && !isUniformSolid(p)
                        && (looksPhotographic(p) || looksFilledAvatar(p))) {
                    logAvatarPath("子View直绘");
                    return p;
                }
            }
            // 整格渲染兜底（0.2.24）：前面几条全押在「格子里有可达的 drawable /
            // ImageView」上。YouTube PivotBar 若是 Litho 自绘，头像只是挂载的
            // Drawable、根本不在 View 层级里，前几条永远为空；字母头像又过不了
            // 照片判定，整格画下来带标签时包围盒非方形、实心判定也拒。
            // 这条不问结构：把原生格子原样画下来（临时恢复子 View 的 alpha/
            // 可见性、文字变透明），在图标区按几何找那颗实心圆裁方。
            Bitmap whole = captureAvatarByCellRender(cell);
            if (whole != null && !isUniformSolid(whole) && !isPlaceholderDisc(whole)) {
                logAvatarPath("整格渲染");
                return whole;
            }
            // 整栏渲染裁格（0.2.25）：格子本身可能是透明点击层 / Litho 挂载层，
            // 头像实际画在底栏那一层上，单画格子永远是空白或占位图。
            // 把整条底栏画下来、按格子矩形裁回这一格，再按圆盘判据取头像。
            Bitmap barWhole = captureAvatarByBarRender(cell);
            if (barWhole != null && !isUniformSolid(barWhole) && !isPlaceholderDisc(barWhole)) {
                logAvatarPath("整栏渲染裁格");
                return barWhole;
            }
            Bitmap b = iconByDrawingCell(cell);
            if (b != null) {
                Bitmap p = polishAvatar(b);
                if (p != null && (looksPhotographic(p) || looksFilledAvatar(p))) {
                    logAvatarPath("整格图标法");
                    return p;
                }
            }
            // 最后一招：顶栏账号头像。格子那侧彻底画不出来时（Litho 已卸载等），
            // 宿主顶栏的账号头像是同一张图，按 contentDescription 定位。
            Bitmap top = captureAvatarFromTopBar(cell);
            if (top != null) {
                logAvatarPath("顶栏账号");
                return top;
            }
            // 抓空时戳一下格子/底栏重绘：Litho 挂载或图片加载若因底栏被压透明
            // 而停在占位图，invalidate 能促它下一轮重试前把头像挂上。
            try {
                cell.invalidate();
                if (cell.getParent() instanceof View) ((View) cell.getParent()).invalidate();
            } catch (Throwable ignored) {
            }
            logAvatarMiss(cell, flat, views);
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static final java.util.Set<String> AVATAR_PATH_LOGGED =
            java.util.Collections.synchronizedSet(new java.util.HashSet<>());

    /** 抓到时打一行走的是哪条路（每条路只打一次），真机一看便知新路有没有生效。 */
    private static void logAvatarPath(String path) {
        try {
            if (AVATAR_PATH_LOGGED.add(path)) {
                Glass.log("Dock:末格头像抓到 路径=" + path);
            }
        } catch (Throwable ignored) {
        }
    }

    /**
     * 直取 drawable 里的位图原图（解包 Layer/Inset/StateList 找
     * BitmapDrawable 叶子）。头像多是图片库加载的硬件位图：往软件
     * Canvas 上 draw 直接抛 IllegalArgumentException，整格/整栏渲染
     * 一起陪葬（0.2.33 YouTube 日志双 IAE）；原图 copy 成软件位图
     * 不经过 draw，是唯一稳的取法。尺寸封顶 256，够 24dp 图标用。
     */
    private static Bitmap bitmapLeaf(Drawable d) {
        if (d == null) return null;
        try {
            java.util.List<Drawable> flat = new java.util.ArrayList<>();
            unwrapDrawable(d, flat, 0);
            for (Drawable leaf : flat) {
                if (!(leaf instanceof BitmapDrawable)) continue;
                Bitmap bm = ((BitmapDrawable) leaf).getBitmap();
                if (bm == null || bm.isRecycled()) continue;
                avatarDiag.append("原图=").append(bm.getWidth()).append('x')
                        .append(bm.getHeight()).append('/').append(bm.getConfig())
                        .append(' ');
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
        } catch (Throwable t) {
            avatarDiag.append("原图失败:").append(t.getClass().getSimpleName())
                    .append(' ');
        }
        return null;
    }

    /**
     * 把原 drawable 本身画一份（不走 ConstantState 副本）。
     * 固有尺寸为 -1 时按 128 方画：自定义头像 drawable 常不报固有尺寸，
     * 旧 raster 在这一步直接返回 null。bounds/state/alpha 画完还原。
     */
    private static Bitmap rasterOriginal(Drawable d) {
        if (d == null) return null;
        android.graphics.Rect oldBounds = null;
        int[] oldState = null;
        int oldAlpha = 255;
        try {
            int iw = d.getIntrinsicWidth();
            int ih = d.getIntrinsicHeight();
            int bw = iw > 0 ? Math.min(RASTER_MAX, Math.max(RASTER_MIN, iw)) : 128;
            int bh = ih > 0 ? Math.min(RASTER_MAX, Math.max(RASTER_MIN, ih)) : 128;
            if (iw > 0 && ih > 0) {
                int side = Math.max(iw, ih);
                int target = Math.min(RASTER_MAX, Math.max(RASTER_MIN, Math.max(side, 128)));
                bw = Math.max(1, Math.round(target * (iw / (float) side)));
                bh = Math.max(1, Math.round(target * (ih / (float) side)));
            }
            oldBounds = new android.graphics.Rect(d.getBounds());
            oldState = d.getState();
            oldAlpha = d.getAlpha();
            d.setAlpha(255);
            Bitmap b = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(b);
            d.setBounds(0, 0, bw, bh);
            d.draw(c);
            return hasInk(b) ? b : null;
        } catch (Throwable ignored) {
            return null;
        } finally {
            try {
                if (oldBounds != null) d.setBounds(oldBounds);
                if (oldState != null) d.setState(oldState);
                d.setAlpha(oldAlpha);
            } catch (Throwable ignored) {
            }
        }
    }

    /** 最近一次整格渲染的几何诊断（进未抓到日志，不用再猜卡在哪）。 */
    private static String lastCellRenderStats = "-";

    /** 本轮头像抓取各条新路的判据数值（进未抓到日志）。 */
    private static final StringBuilder avatarDiag = new StringBuilder();

    /**
     * 整格渲染取头像：不依赖 drawable / ImageView / 类名，宿主怎么画这一格
     * （Litho 自绘、Compose、普通 View）都原样画下来，再按几何裁出头像圆。
     *
     * 画之前临时恢复子 View 的 alpha 与可见性：宿主交叉淡入或我们压底栏时，
     * 头像那块可能 alpha=0 / INVISIBLE，父容器 drawChild 会跳过它；
     * 直接 draw 格子只豁免格子自己的 alpha，子 View 的不豁免。
     * 文字变透明、格子背景摘掉，画完全部还原（同步主线程）。
     */
    private static Bitmap captureAvatarByCellRender(View cell) {
        try {
            int w = cell.getWidth();
            int h = cell.getHeight();
            if (w <= 0 || h <= 0 || w > 2048 || h > 2048) {
                lastCellRenderStats = "格子未布局 " + w + "x" + h;
                avatarDiag.append("格未布局").append(w).append('x').append(h).append(' ');
                return null;
            }
            if (w > h * 3) {
                // 宽高比不像单个 tab 格（更像整条底栏被当成一格）：中心裁方会
                // 裁到中间那格的图标冒充头像，这条路直接放弃（整栏路会接手）。
                lastCellRenderStats = "格子过宽疑似整条底栏 " + w + "x" + h;
                return null;
            }
            Bitmap b = renderRestored(cell);
            if (b == null) b = drawViewRaw(cell);
            if (b == null) return null;
            return extractAvatarFromCellBitmap(b, "格");
        } catch (Throwable ignored) {
            return null;
        }
    }

    /**
     * 整栏渲染裁格：格子可能是透明点击层，头像实际画在底栏层（Litho 挂载层）
     * 上，单画格子永远空白。把最近的「整宽祖先」画下来，按格子矩形裁回这一格。
     * 格子尺寸为 0（被我们压没布局）时按末格位置从栏宽推矩形。
     */
    private static Bitmap captureAvatarByBarRender(View cell) {
        try {
            int cw = cell.getWidth();
            int ch = cell.getHeight();
            View bar = null;
            android.view.ViewParent p = cell.getParent();
            for (int depth = 0; depth < 7 && p instanceof View; depth++) {
                View v = (View) p;
                int vw = v.getWidth();
                int vh = v.getHeight();
                if (vw > 0 && vh > 0 && vw <= 4096
                        && vw >= Math.max(cw * 2.2f, cw + 80)
                        && vh <= Math.max(ch * 2.6f, 220)) {
                    bar = v;
                    break;
                }
                p = v.getParent();
            }
            if (bar == null) {
                avatarDiag.append("无栏祖先 ");
                return null;
            }
            Bitmap bmp = renderRestored(bar);
            if (bmp == null) return null;
            float scale = bmp.getWidth() / (float) bar.getWidth();
            int[] cl = new int[2];
            int[] bl = new int[2];
            cell.getLocationInWindow(cl);
            bar.getLocationInWindow(bl);
            int rx = cl[0] - bl[0];
            int ry = cl[1] - bl[1];
            int rw = cw;
            int rh = ch;
            if (rw <= 0) {
                if (rx < 0 || rx >= bar.getWidth()) rx = bar.getWidth() * 3 / 4;
                rw = bar.getWidth() - rx;
            }
            if (rh <= 0) {
                ry = 0;
                rh = bar.getHeight();
            }
            int x = Math.max(0, Math.round(rx * scale));
            int y = Math.max(0, Math.round(ry * scale));
            int wpx = Math.min(bmp.getWidth() - x, Math.round(rw * scale));
            int hpx = Math.min(bmp.getHeight() - y, Math.round(rh * scale));
            if (wpx < 20 || hpx < 20) {
                avatarDiag.append("栏裁格太小").append(wpx).append('x').append(hpx).append(' ');
                return null;
            }
            Bitmap crop = Bitmap.createBitmap(bmp, x, y, wpx, hpx);
            return extractAvatarFromCellBitmap(crop, "栏");
        } catch (Throwable ignored) {
            return null;
        }
    }

    /**
     * 把一个 View（格子或整栏）原样画成位图：临时恢复子树 alpha/可见性
     * （含 GONE，旧版只恢复 INVISIBLE）、文字变透明、摘掉根背景，画完全部还原。
     * 直接 draw 只豁免根自己的 alpha，子 View 的不豁免，所以必须逐个恢复。
     */
    private static Bitmap renderRestored(View root) {
        java.util.List<View> touched = new java.util.ArrayList<>();
        java.util.List<Float> alphas = new java.util.ArrayList<>();
        java.util.List<Integer> viss = new java.util.ArrayList<>();
        java.util.List<TextView> tinted = new java.util.ArrayList<>();
        java.util.List<Integer> colors = new java.util.ArrayList<>();
        Drawable oldBg = null;
        boolean bgCleared = false;
        try {
            int w = root.getWidth();
            int h = root.getHeight();
            if (w <= 0 || h <= 0 || w > 4096 || h > 4096) return null;
            collectCellRenderTouch(root, touched, alphas, viss, tinted, colors, 0);
            for (int i = 0; i < touched.size(); i++) {
                // 逐个隔离：一个 View 恢复时抛异常（ViewStub 已在收集时
                // 跳过，宿主自定义 View 也可能在 setVisibility 里抛）
                // 不能把整次渲染拖死（0.2.33 整格/整栏双 IAE）。
                try {
                    touched.get(i).setAlpha(1f);
                    if (viss.get(i) != View.VISIBLE) {
                        touched.get(i).setVisibility(View.VISIBLE);
                    }
                } catch (Throwable ignored) {
                }
            }
            for (TextView t : tinted) t.setTextColor(0x00000000);
            oldBg = root.getBackground();
            if (oldBg != null) {
                root.setBackground(null);
                bgCleared = true;
            }
            float scale = Math.min(2f, 1600f / Math.max(w, h));
            if (scale < 0.5f) scale = 0.5f;
            Bitmap b = Bitmap.createBitmap(Math.max(1, (int) (w * scale)),
                    Math.max(1, (int) (h * scale)), Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(b);
            c.scale(scale, scale);
            try {
                root.draw(c);
            } catch (Throwable drawFail) {
                // 整画被一个子 View 拖死（硬件位图 draw 到软件 Canvas
                // 抛 IAE 是典型）：逐个子 View 隔离重画，抛的那个跳过，
                // 其余内容照常进位图，头像判据还有机会命中。
                avatarDiag.append("整画失败:").append(drawFail.getClass().getSimpleName())
                        .append(' ');
                b.eraseColor(0);
                if (root instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) root;
                    for (int i = 0; i < g.getChildCount(); i++) {
                        View child = g.getChildAt(i);
                        if (child == null || child.getVisibility() != View.VISIBLE) {
                            continue;
                        }
                        int save = c.save();
                        try {
                            c.translate(child.getLeft(), child.getTop());
                            child.draw(c);
                        } catch (Throwable ignored) {
                        } finally {
                            c.restoreToCount(save);
                        }
                    }
                }
            }
            return b;
        } catch (Throwable t) {
            avatarDiag.append("渲染失败:").append(t.getClass().getSimpleName());
            String msg = t.getMessage();
            if (msg != null && msg.length() > 0) {
                avatarDiag.append('(')
                        .append(msg.length() > 48 ? msg.substring(0, 48) : msg)
                        .append(')');
            }
            avatarDiag.append(' ');
            return null;
        } finally {
            for (int i = 0; i < tinted.size(); i++) {
                try {
                    tinted.get(i).setTextColor(colors.get(i));
                } catch (Throwable ignored) {
                }
            }
            for (int i = 0; i < touched.size(); i++) {
                try {
                    touched.get(i).setAlpha(alphas.get(i));
                    touched.get(i).setVisibility(viss.get(i));
                } catch (Throwable ignored) {
                }
            }
            if (bgCleared) {
                try {
                    root.setBackground(oldBg);
                } catch (Throwable ignored) {
                }
            }
        }
    }

    /**
     * 从一格位图里取头像，三道判据依次试：
     * ① 圆盘填充率（墨迹带分段排除标签行，盘内非背景占比）；
     * ② 固定几何扫描（格子中央上方若干候选圆，取填充率最高者）；
     * ③ 旧的包围盒覆盖率（extractAvatarSquare）。
     * person 占位线框盘内填充只有 0.2 上下，三道都过不了，不会冒充头像
     * 把重试锁死；字母头像/照片盘内填充 0.6~0.95。
     */
    private static Bitmap extractAvatarFromCellBitmap(Bitmap b, String tag) {
        Bitmap disc = extractAvatarDisc(b, tag);
        if (disc != null) return disc;
        Bitmap fixed = extractAvatarFixed(b, tag);
        if (fixed != null) return fixed;
        return extractAvatarSquare(b, 0.72f);
    }

    /** 估一格位图的背景色：四边采样众数占四成半以上且不透明才算有底色。 */
    private static int[] estimateBg(Bitmap b) {
        int w = b.getWidth();
        int h = b.getHeight();
        java.util.HashMap<Integer, Integer> mode = new java.util.HashMap<>();
        java.util.HashMap<Integer, Integer> modePx = new java.util.HashMap<>();
        int total = 0;
        int step = Math.max(1, Math.max(w, h) / 64);
        for (int x = 0; x < w; x += step) {
            total += perimeterVote(b.getPixel(x, 0), mode, modePx);
            total += perimeterVote(b.getPixel(x, h - 1), mode, modePx);
        }
        for (int y = 0; y < h; y += step) {
            total += perimeterVote(b.getPixel(0, y), mode, modePx);
            total += perimeterVote(b.getPixel(w - 1, y), mode, modePx);
        }
        int samples = 2 * ((w + step - 1) / step + (h + step - 1) / step);
        int bestKey = 0;
        int best = 0;
        for (java.util.Map.Entry<Integer, Integer> e : mode.entrySet()) {
            if (e.getValue() > best) {
                best = e.getValue();
                bestKey = e.getKey();
            }
        }
        if (total > 0 && best >= samples * 0.45f && modePx.containsKey(bestKey)) {
            return new int[]{1, modePx.get(bestKey)};
        }
        return new int[]{0, 0};
    }

    private static boolean inkAt(Bitmap b, int x, int y, int[] bg, int[] bg2) {
        int px = b.getPixel(x, y);
        if (Color.alpha(px) <= 48) return false;
        if (bg[0] == 1 && nearColor(px, bg[1])) return false;
        if (bg2 != null && bg2[0] == 1 && nearColor(px, bg2[1])) return false;
        return true;
    }

    /** 圆盘内非背景像素占比；colorsOut[0] 回填盘内量化颜色种数（照片判据）。 */
    private static float discRatio(Bitmap b, float cx, float cy, float r,
                                   int[] bg, int[] bg2, int[] colorsOut) {
        int x0 = Math.max(0, (int) (cx - r));
        int x1 = Math.min(b.getWidth() - 1, (int) (cx + r));
        int y0 = Math.max(0, (int) (cy - r));
        int y1 = Math.min(b.getHeight() - 1, (int) (cy + r));
        int step = Math.max(1, (int) (r / 32));
        int total = 0;
        int ink = 0;
        java.util.HashSet<Integer> colors = new java.util.HashSet<>();
        for (int y = y0; y <= y1; y += step) {
            for (int x = x0; x <= x1; x += step) {
                float dx = x - cx;
                float dy = y - cy;
                if (dx * dx + dy * dy > r * r) continue;
                total++;
                if (inkAt(b, x, y, bg, bg2)) {
                    ink++;
                    int px = b.getPixel(x, y);
                    colors.add(((px >> 19) & 0x1F) << 10
                            | ((px >> 11) & 0x1F) << 5 | ((px >> 3) & 0x1F));
                }
            }
        }
        if (colorsOut != null) colorsOut[0] = colors.size();
        return total > 0 ? ink / (float) total : 0f;
    }

    private static Bitmap cropSquareAt(Bitmap b, float cx, float cy, int side) {
        int w = b.getWidth();
        int h = b.getHeight();
        side = Math.min(side, Math.min(w, h));
        if (side < 12) return null;
        int left = Math.max(0, Math.min(Math.round(cx - side / 2f), w - side));
        int top = Math.max(0, Math.min(Math.round(cy - side / 2f), h - side));
        return Bitmap.createBitmap(b, left, top, side, side);
    }

    /**
     * 圆盘判据取头像：先按行墨迹分段，只取最上面一段（头像行），
     * 标签行被空行隔开自动排除 —— 旧包围盒把标签字形算进盒高，
     * 盒高被撑到头像直径 1.4 倍时覆盖率跌破 0.40，头像被误杀。
     * 选中药丸撑宽盒时，周界众数认作第二背景重算（同旧逻辑）。
     */
    private static Bitmap extractAvatarDisc(Bitmap b, String tag) {
        try {
            int w = b.getWidth();
            int h = b.getHeight();
            int zoneH = Math.max(8, (int) (h * 0.82f));
            int[] bg = estimateBg(b);
            int[] bg2 = new int[]{0, 0};
            for (int round = 0; round < 2; round++) {
                int[] rowInk = new int[zoneH];
                for (int y = 0; y < zoneH; y++) {
                    int n = 0;
                    for (int x = 0; x < w; x++) if (inkAt(b, x, y, bg, bg2)) n++;
                    rowInk[y] = n;
                }
                int bandTop = -1;
                int bandBottom = -1;
                int gapRun = 0;
                int gapLimit = Math.max(3, h / 20);
                for (int y = 0; y < zoneH; y++) {
                    if (rowInk[y] >= 2) {
                        if (bandTop < 0) bandTop = y;
                        bandBottom = y;
                        gapRun = 0;
                    } else if (bandTop >= 0) {
                        if (++gapRun >= gapLimit) break;
                    }
                }
                if (bandTop < 0) {
                    avatarDiag.append(tag).append("无墨 ");
                    return null;
                }
                int left = w;
                int right = -1;
                for (int y = bandTop; y <= bandBottom; y++) {
                    for (int x = 0; x < w; x++) {
                        if (!inkAt(b, x, y, bg, bg2)) continue;
                        if (x < left) left = x;
                        if (x > right) right = x;
                    }
                }
                if (right < 0) return null;
                int bw = right - left + 1;
                int bh = bandBottom - bandTop + 1;
                if (round == 0 && bg2[0] == 0) {
                    // 盒周界大半同色不透明 = 药丸/底色撑的盒，认它作背景重算。
                    java.util.HashMap<Integer, Integer> mode = new java.util.HashMap<>();
                    java.util.HashMap<Integer, Integer> modePx = new java.util.HashMap<>();
                    int perimeter = 0;
                    int opaquePer = 0;
                    for (int x = left; x <= right; x++) {
                        perimeter += 2;
                        opaquePer += perimeterVote(b.getPixel(x, bandTop), mode, modePx);
                        opaquePer += perimeterVote(b.getPixel(x, bandBottom), mode, modePx);
                    }
                    for (int y = bandTop + 1; y < bandBottom; y++) {
                        perimeter += 2;
                        opaquePer += perimeterVote(b.getPixel(left, y), mode, modePx);
                        opaquePer += perimeterVote(b.getPixel(right, y), mode, modePx);
                    }
                    int bestKey = 0;
                    int best = 0;
                    for (java.util.Map.Entry<Integer, Integer> e : mode.entrySet()) {
                        if (e.getValue() > best) {
                            best = e.getValue();
                            bestKey = e.getKey();
                        }
                    }
                    if (perimeter > 0 && opaquePer >= perimeter * 0.7f
                            && best >= perimeter * 0.6f && modePx.containsKey(bestKey)
                            && !(bg[0] == 1 && nearColor(modePx.get(bestKey), bg[1]))) {
                        bg2 = new int[]{1, modePx.get(bestKey)};
                        continue;
                    }
                }
                int side = Math.max(bw, bh);
                float cx = (left + right) / 2f;
                float cy = (bandTop + bandBottom) / 2f;
                int[] colors = new int[1];
                float ratio = side >= 12
                        ? discRatio(b, cx, cy, side / 2f, bg, bg2, colors) : 0f;
                avatarDiag.append(tag).append("disc=")
                        .append(String.format(Locale.ROOT, "%.2f", ratio))
                        .append("盒").append(bw).append('x').append(bh).append(' ');
                lastCellRenderStats = tag + "disc=" + String.format(Locale.ROOT, "%.2f", ratio)
                        + " 盒=" + bw + "x" + bh;
                if (side < 14 || side > h * 1.15f) return null;
                if (ratio >= 0.50f || (ratio >= 0.38f && colors[0] >= 20)) {
                    return cropSquareAt(b, cx, cy, side);
                }
                return null;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    /**
     * 固定几何扫描：不依赖包围盒，在格子中央上方扫一组候选圆
     * （头像必在图标位），取盘内填充率最高者。只验填充率与颜色种数，
     * 不做照片判定 —— 字母头像、深色照片都过；person 线框盘内约 0.2，
     * 阈值 0.55 把它挡在外面。
     */
    private static Bitmap extractAvatarFixed(Bitmap b, String tag) {
        try {
            int w = b.getWidth();
            int h = b.getHeight();
            int[] bg = estimateBg(b);
            float bestRatio = 0f;
            int bestSide = 0;
            float bestCx = w / 2f;
            float bestCy = h / 2f;
            int bestColors = 0;
            float[] sideFracs = {0.36f, 0.42f, 0.48f, 0.55f, 0.62f};
            float[] cyFracs = {0.28f, 0.34f, 0.40f, 0.46f, 0.52f};
            for (float sf : sideFracs) {
                int side = Math.round(h * sf);
                if (side < 14 || side > w * 0.78f) continue;
                for (float cf : cyFracs) {
                    float cy = h * cf;
                    if (cy - side / 2f < -side * 0.15f || cy + side / 2f > h) continue;
                    int[] colors = new int[1];
                    float ratio = discRatio(b, w / 2f, cy, side / 2f, bg, null, colors);
                    if (ratio > bestRatio) {
                        bestRatio = ratio;
                        bestSide = side;
                        bestCy = cy;
                        bestColors = colors[0];
                    }
                }
            }
            avatarDiag.append(tag).append("固定=")
                    .append(String.format(Locale.ROOT, "%.2f", bestRatio)).append(' ');
            if (bestSide >= 14 && (bestRatio >= 0.55f
                    || (bestRatio >= 0.42f && bestColors >= 20))) {
                return cropSquareAt(b, bestCx, bestCy, bestSide);
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static void collectCellRenderTouch(View v, java.util.List<View> touched,
                                               java.util.List<Float> alphas,
                                               java.util.List<Integer> viss,
                                               java.util.List<TextView> tinted,
                                               java.util.List<Integer> colors, int depth) {
        if (v == null || depth > 8) return;
        try {
            // ViewStub 绝不能碰可见性：setVisibility(VISIBLE) 会触发
            // inflate，没设 layoutResource 的 stub 直接抛
            // IllegalArgumentException（YouTube 末格结构里就有两个
            // ViewStub，0.2.33 整格/整栏渲染双 IAE 的嫌疑之一），
            // 还会把宿主布局真的改掉。它本来也不画东西，跳过。
            if (!(v instanceof android.view.ViewStub)
                    && (v.getAlpha() < 1f || v.getVisibility() != View.VISIBLE)) {
                touched.add(v);
                alphas.add(v.getAlpha());
                viss.add(v.getVisibility());
            }
            if (v instanceof TextView) {
                TextView t = (TextView) v;
                CharSequence cs = t.getText();
                if (cs != null && cs.length() > 0) {
                    tinted.add(t);
                    colors.add(t.getCurrentTextColor());
                }
            }
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) {
                    collectCellRenderTouch(g.getChildAt(i), touched, alphas, viss,
                            tinted, colors, depth + 1);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    /**
     * 从整格位图的图标区里按几何裁出头像方块。
     *
     * 判据只看形状不看颜色种类（字母头像单色、照片多色都过）：
     * 图标区内非背景像素的包围盒 → 裁成方 → 方内实心覆盖率。
     * 头像圆覆盖率约 0.785、方形照片 1.0；person 占位线框只有 0.15~0.3，
     * 覆盖率闸（≥0.40）把占位图挡掉，抓不到就老实走 person 兜底。
     * 选中药丸会把包围盒撑宽：包围盒周界若大半是同一种不透明色，
     * 那是药丸/底色，把它当背景重算包围盒（头像圆周界大半透明，不会误伤）。
     */
    private static Bitmap extractAvatarSquare(Bitmap b, float zoneFrac) {
        try {
            int w = b.getWidth();
            int h = b.getHeight();
            int zoneH = Math.max(8, (int) (h * zoneFrac));
            // 背景色①：四角大半同色不透明 = 整格铺了底色。
            int bg1 = 0;
            boolean hasBg1 = false;
            int[] corners = {b.getPixel(0, 0), b.getPixel(w - 1, 0),
                    b.getPixel(0, h - 1), b.getPixel(w - 1, h - 1)};
            int opaqueCorners = 0;
            for (int px : corners) if (Color.alpha(px) > 200) opaqueCorners++;
            if (opaqueCorners >= 3) {
                bg1 = corners[0];
                hasBg1 = true;
                for (int px : corners) {
                    if (Color.alpha(px) > 200 && !nearColor(px, bg1)) hasBg1 = false;
                }
            }
            int bg2 = 0;
            boolean hasBg2 = false;
            int[] box = null;
            for (int round = 0; round < 3; round++) {
                box = inkBox(b, zoneH, hasBg1, bg1, hasBg2, bg2);
                if (box == null) {
                    lastCellRenderStats = "图标区无内容 " + w + "x" + h;
                    return null;
                }
                // 包围盒周界大半同色不透明 = 药丸/底色撑的盒，认它作背景重算。
                int perimeter = 0;
                int opaquePer = 0;
                java.util.HashMap<Integer, Integer> mode = new java.util.HashMap<>();
                java.util.HashMap<Integer, Integer> modePx = new java.util.HashMap<>();
                for (int x = box[0]; x <= box[2]; x++) {
                    perimeter += 2;
                    opaquePer += perimeterVote(b.getPixel(x, box[1]), mode, modePx);
                    opaquePer += perimeterVote(b.getPixel(x, box[3]), mode, modePx);
                }
                for (int y = box[1] + 1; y < box[3]; y++) {
                    perimeter += 2;
                    opaquePer += perimeterVote(b.getPixel(box[0], y), mode, modePx);
                    opaquePer += perimeterVote(b.getPixel(box[2], y), mode, modePx);
                }
                int bestKey = 0;
                int bestCount = 0;
                for (java.util.Map.Entry<Integer, Integer> e : mode.entrySet()) {
                    if (e.getValue() > bestCount) {
                        bestCount = e.getValue();
                        bestKey = e.getKey();
                    }
                }
                if (perimeter > 0 && opaquePer >= perimeter * 0.7f
                        && bestCount >= perimeter * 0.6f && !hasBg2) {
                    bg2 = modePx.get(bestKey);
                    hasBg2 = true;
                    continue;
                }
                break;
            }
            int bw = box[2] - box[0] + 1;
            int bh = box[3] - box[1] + 1;
            int side;
            int left;
            int top;
            if (bw > bh * 1.6f) {
                // 盒太宽（药丸没摘干净/横排元素）：按高裁中心方，头像在正中。
                side = bh;
                left = (box[0] + box[2] - side) / 2;
                top = box[1];
            } else if (bh > bw * 1.6f) {
                // 盒太高（标签混进来）：按宽裁顶部方，头像在上方。
                side = bw;
                left = box[0];
                top = box[1];
            } else {
                side = Math.max(bw, bh);
                left = (box[0] + box[2] - side) / 2;
                top = (box[1] + box[3] - side) / 2;
            }
            if (side < 12 || side > h * 1.2f) {
                lastCellRenderStats = "头像方尺寸异常 side=" + side + " 盒=" + bw + "x" + bh;
                return null;
            }
            left = Math.max(0, Math.min(left, w - side));
            top = Math.max(0, Math.min(top, h - side));
            if (left + side > w || top + side > h) {
                lastCellRenderStats = "头像方越界 " + left + "," + top + " side=" + side;
                return null;
            }
            // 覆盖率闸：方内非背景像素占比。头像圆≈0.785，person 线框≈0.2。
            int step = Math.max(1, side / 64);
            int total = 0;
            int ink = 0;
            for (int y = top; y < top + side; y += step) {
                for (int x = left; x < left + side; x += step) {
                    total++;
                    if (isInk(b.getPixel(x, y), hasBg1, bg1, hasBg2, bg2)) ink++;
                }
            }
            float cov = total > 0 ? ink / (float) total : 0f;
            lastCellRenderStats = "盒=" + bw + "x" + bh + " side=" + side
                    + " 覆盖率=" + String.format(Locale.ROOT, "%.2f", cov)
                    + (hasBg2 ? " 已摘药丸底" : "");
            if (cov < 0.40f) return null;
            return Bitmap.createBitmap(b, left, top, side, side);
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** 周界像素投票：不透明才计，颜色量化到每通道 4 位找众数。 */
    private static int perimeterVote(int px, java.util.HashMap<Integer, Integer> mode,
                                     java.util.HashMap<Integer, Integer> modePx) {
        if (Color.alpha(px) <= 200) return 0;
        int key = ((px >> 20) & 0xF) << 8 | ((px >> 12) & 0xF) << 4 | ((px >> 4) & 0xF);
        Integer n = mode.get(key);
        mode.put(key, n == null ? 1 : n + 1);
        if (!modePx.containsKey(key)) modePx.put(key, px);
        return 1;
    }

    private static boolean nearColor(int a, int b) {
        return Math.abs(((a >> 16) & 0xFF) - ((b >> 16) & 0xFF))
                + Math.abs(((a >> 8) & 0xFF) - ((b >> 8) & 0xFF))
                + Math.abs((a & 0xFF) - (b & 0xFF)) < 72;
    }

    private static boolean isInk(int px, boolean hasBg1, int bg1, boolean hasBg2, int bg2) {
        if (Color.alpha(px) <= 48) return false;
        if (hasBg1 && nearColor(px, bg1)) return false;
        if (hasBg2 && nearColor(px, bg2)) return false;
        return true;
    }

    /** 图标区（上方 zoneH 行）内非背景像素的包围盒 [l,t,r,b]，无内容返回 null。 */
    private static int[] inkBox(Bitmap b, int zoneH, boolean hasBg1, int bg1,
                                boolean hasBg2, int bg2) {
        int w = b.getWidth();
        int left = w, top = zoneH, right = -1, bottom = -1;
        for (int y = 0; y < zoneH; y++) {
            for (int x = 0; x < w; x++) {
                if (!isInk(b.getPixel(x, y), hasBg1, bg1, hasBg2, bg2)) continue;
                if (x < left) left = x;
                if (x > right) right = x;
                if (y < top) top = y;
                if (y > bottom) bottom = y;
            }
        }
        if (right < 0) return null;
        return new int[]{left, top, right, bottom};
    }

    /**
     * 全窗口账号头像：按 contentDescription 找宿主自己的账号头像 View。
     * 旧版只认「账号语义 + 顶部 18% + ≤72dp」——YouTube 顶栏已无账号头像，
     * 头像只在「你」页头部（大尺寸、顶部 40% 内）和格子本身。
     * 现在分两档收候选、按分排序逐个试：
     *   账号语义（account/账号/账户/个人资料）：12~120dp，顶部 45% 内；
     *   头像语义（avatar/头像/profile picture）：24~96dp，顶部 30% 内。
     * 底部 18% 一律排除（那是底栏自己和评论区），免得抓到别人的头像。
     * 只在格子/整栏都抓不到时才走这条，Instagram 正常路径不受影响。
     */
    private static Bitmap captureAvatarFromTopBar(View cell) {
        try {
            View root = cell.getRootView();
            if (root == null || root == cell) return null;
            float density = cell.getResources().getDisplayMetrics().density;
            int rootH = root.getHeight();
            if (rootH <= 0) return null;
            java.util.List<View> cand = new java.util.ArrayList<>();
            java.util.List<Integer> score = new java.util.ArrayList<>();
            ArrayDeque<View> q = new ArrayDeque<>();
            q.add(root);
            int budget = 1500;
            int[] loc = new int[2];
            while (!q.isEmpty() && budget-- > 0) {
                View v = q.poll();
                if (v == null) continue;
                CharSequence cd = v.getContentDescription();
                if (cd != null && v != cell && v.getWidth() > 0 && v.getHeight() > 0) {
                    String s = cd.toString().toLowerCase(Locale.ROOT);
                    boolean account = s.contains("account") || s.contains("账号")
                            || s.contains("账户") || s.contains("个人资料");
                    boolean avatarWord = s.contains("avatar") || s.contains("头像")
                            || s.contains("profile picture");
                    float wdp = v.getWidth() / density;
                    float hdp = v.getHeight() / density;
                    float ratio = wdp / Math.max(1f, hdp);
                    if ((account || avatarWord) && ratio >= 0.6f && ratio <= 1.7f) {
                        v.getLocationInWindow(loc);
                        boolean ok = account
                                ? (wdp >= 12f && wdp <= 120f && hdp >= 12f && hdp <= 120f
                                        && loc[1] < rootH * 0.45f)
                                : (wdp >= 24f && wdp <= 96f && hdp >= 24f && hdp <= 96f
                                        && loc[1] < rootH * 0.30f);
                        if (ok && loc[1] + v.getHeight() < rootH * 0.82f) {
                            cand.add(v);
                            // 账号语义优先，其次越大越像本人头像、越靠上越优先。
                            score.add((account ? 10000 : 0) + (int) (wdp * 4)
                                    - (int) (loc[1] / Math.max(1f, density)));
                        }
                    }
                }
                if (v instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) v;
                    for (int i = 0; i < g.getChildCount(); i++) q.add(g.getChildAt(i));
                }
            }
            java.util.List<Integer> order = new java.util.ArrayList<>();
            for (int i = 0; i < cand.size(); i++) order.add(i);
            java.util.Collections.sort(order, (a, b) -> score.get(b) - score.get(a));
            int tried = 0;
            for (int idx : order) {
                if (++tried > 5) break;
                View v = cand.get(idx);
                if (v instanceof ImageView) {
                    Drawable d = ((ImageView) v).getDrawable();
                    if (d != null) {
                        Bitmap raw = rasterOriginal(d);
                        Bitmap p = raw != null ? polishAvatar(raw) : null;
                        if (p != null && !isPlaceholderDisc(p)
                                && (d instanceof BitmapDrawable
                                || looksPhotographic(p)
                                || looksFilledAvatar(p))) return p;
                    }
                }
                Bitmap drawn = drawViewRaw(v);
                if (drawn != null) {
                    Bitmap disc = extractAvatarDisc(drawn, "账号");
                    if (disc != null) return disc;
                    Bitmap sq = extractAvatarSquare(drawn, 1.0f);
                    if (sq != null) return sq;
                    Bitmap p = polishAvatar(drawn);
                    if (p != null && !isPlaceholderDisc(p)
                            && (looksPhotographic(p)
                            || looksFilledAvatar(p))) return p;
                }
            }
            avatarDiag.append("账号候选").append(cand.size()).append(' ');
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
     * 纯色实心图冒充判定：不透明像素九成以上同一量化色 = 角标/占位圆/
     * 药丸，不是头像（字母头像有字母异色、照片多色，都不会九成同色）。
     * 抓到这种图会锁死重试（fresh 标记），必须拒掉继续找真头像。
     */
    private static boolean isUniformSolid(Bitmap b) {
        if (b == null || b.isRecycled()) return true;
        int w = b.getWidth(), h = b.getHeight();
        if (w < 8 || h < 8) return true;
        java.util.HashMap<Integer, Integer> mode = new java.util.HashMap<>();
        int total = 0, best = 0;
        int stepX = Math.max(1, w / 48), stepY = Math.max(1, h / 48);
        for (int y = 0; y < h; y += stepY) {
            for (int x = 0; x < w; x += stepX) {
                int px = b.getPixel(x, y);
                if (Color.alpha(px) < 128) continue;
                total++;
                int key = ((px >> 20) & 0xF) << 8 | ((px >> 12) & 0xF) << 4
                        | ((px >> 4) & 0xF);
                int n = mode.getOrDefault(key, 0) + 1;
                mode.put(key, n);
                if (n > best) best = n;
            }
        }
        return total > 0 && best >= total * 0.92f;
    }

    /**
     * 实心头像判据：裁边后近方形且不透明像素占包围盒四成以上。
     * 字母头像（单色圆+字母）照片判定过不了，但它是实心圆（覆盖率约 78%）；
     * person 占位是线框人形，覆盖率只有一两成，在这里被挡掉。
     */
/**
     * 占位盘判据（2026-12-17 YouTube 真机：末格只有红圈、里面一颗空暗盘）。
     * 头像异步未加载时圆形 View 上挂的是近纯色中性占位盘（深灰/黑/浅灰），
     * looksFilledAvatar 只看不透明覆盖率会把它当头像抓走，还记成「抓到了」
     * 锁死重试 60 秒、污染 LAST_GOOD_AVATAR——显示就是一颗空盘。
     * 判据：不透明像素九成同色（量化）且该色近中性（通道差 ≤20）。
     * 字母头像是彩色盘+白字（通道差大）不受影响；照片更不受影响。
     * 拒认后不返回、继续走通用/整格/顶栏等其它路，实在没有就返回 null
     * 让上层短间隔重试，等真头像加载完。
     */
    private static boolean isPlaceholderDisc(Bitmap b) {
        if (b == null || b.isRecycled()) return false;
        int w = b.getWidth(), h = b.getHeight();
        if (w < 12 || h < 12) return false;
        java.util.HashMap<Integer, Integer> mode = new java.util.HashMap<>();
        java.util.HashMap<Integer, Integer> modePx = new java.util.HashMap<>();
        int total = 0, best = 0, bestKey = 0;
        int stepX = Math.max(1, w / 48), stepY = Math.max(1, h / 48);
        for (int y = 0; y < h; y += stepY) {
            for (int x = 0; x < w; x += stepX) {
                int px = b.getPixel(x, y);
                if (Color.alpha(px) < 128) continue;
                total++;
                int key = ((px >> 20) & 0xF) << 8 | ((px >> 12) & 0xF) << 4
                        | ((px >> 4) & 0xF);
                int n = mode.getOrDefault(key, 0) + 1;
                mode.put(key, n);
                if (!modePx.containsKey(key)) modePx.put(key, px);
                if (n > best) { best = n; bestKey = key; }
            }
        }
        if (total == 0 || best < total * 0.90f) return false;
        int px = modePx.get(bestKey);
        int r = Color.red(px), g = Color.green(px), bl = Color.blue(px);
        int spread = Math.max(r, Math.max(g, bl)) - Math.min(r, Math.min(g, bl));
        if (spread > 20) return false;
        avatarDiag.append("占位盘拒#").append(Integer.toHexString(px & 0xFFFFFF)).append(' ');
        return true;
    }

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
            // 硬件位图 draw 到软件 Canvas 抛 IAE：ImageView 直取原图。
            if (v instanceof ImageView) {
                return bitmapLeaf(((ImageView) v).getDrawable());
            }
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
            sb.append(" 格子=").append(cell.getWidth()).append('x').append(cell.getHeight())
                    .append(" vis=").append(cell.getVisibility())
                    .append(" alpha=").append(cell.getAlpha())
                    .append(" 整格渲染=").append(lastCellRenderStats)
                    .append(" 判据=").append(avatarDiag);
            if (AVATAR_MISS_LOGGED.add(sb.toString())) {
                Glass.log("Dock:末格头像未抓到 结构=" + sb);
            }
        } catch (Throwable ignored) {
        }
    }

    /** 递归收集格子里全部 drawable 与候选图标 View（头像可能不在第一个 ImageView 上）。 */
    private static void collectAvatarCandidates(View v, java.util.List<Drawable> drawables,
                                                java.util.List<Drawable> bgDrawables,
                                                java.util.List<View> views, int depth) {
        if (v == null || depth > 8) return;
        try {
            views.add(v);
            if (v instanceof ImageView) {
                Drawable d = ((ImageView) v).getDrawable();
                if (d != null) drawables.add(d);
            }
            // 背景/前景单独一队：头像可能设在背景上且包了层，旧代码只认
            // BitmapDrawable 就漏了；但纯色/药丸背景也在这一队，验收更严
            // （只认照片型或位图叶子，见 captureAvatar）。
            Drawable bg = v.getBackground();
            if (bg != null) bgDrawables.add(bg);
            try {
                Drawable fg = v.getForeground();
                if (fg != null) bgDrawables.add(fg);
            } catch (Throwable ignored) {
            }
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
                    collectAvatarCandidates(g.getChildAt(i), drawables, bgDrawables,
                            views, depth + 1);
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

    /**
     * 把这一格「干干净净」画成图标位图。
     *
     * 这条是所有宿主最后也最稳的一条路：不依赖 ImageView、不依赖 drawable、不依赖类名，
     * 宿主怎么画底栏格子都能原样拿下来。0.1.22 改了三处（用户报的「QQ / YouTube / 淘宝 /
     * 小红书 / 得物取不到原生图标」「淘宝 / 得物的图标太小」都在这条路上）：
     *
     *   1. **先摘掉格子自己的背景 drawable**：以前带着一层不透明底色画，四角抠色抠不掉
     *      （底色是渐变 / 圆角描边时 {@link #stripCellBackground} 直接放弃），整块就废了；
     *   2. **把格子里的文字变透明**（不动布局，只改颜色）：文字混进来之后，
     *      整块位图又宽又扁，缩到 24dp 图标就只剩几个像素 —— 这就是「图标太小」；
     *   3. **按 2 倍栅格化 + 方形归一**：屏幕上 80px 的图标按 160px 画下来，缩到 24dp 才不糊。
     *
     * 全程只在主线程同步做，改完立刻还原（布局不动，最多一次重绘）。
     */
    public static Bitmap iconByDrawingCell(View cell) {
        if (cell == null) return null;
        java.util.ArrayList<android.widget.TextView> tinted = new java.util.ArrayList<>();
        java.util.ArrayList<Integer> colors = new java.util.ArrayList<>();
        android.graphics.drawable.Drawable oldBg = null;
        boolean bgCleared = false;
        Bitmap result = null;
        try {
            int w = cell.getWidth();
            int h = cell.getHeight();
            if (w <= 0 || h <= 0) return null;
            if (w > 2048 || h > 2048) return null;
            float scale = Math.min(2f, 640f / Math.max(w, h));
            if (scale < 1f) scale = 1f;
            int bw = Math.max(1, (int) (w * scale));
            int bh = Math.max(1, (int) (h * scale));

            oldBg = cell.getBackground();
            if (oldBg != null) {
                cell.setBackground(null);
                bgCleared = true;
            }
            collectTexts(cell, tinted, colors, 0);
            for (int i = 0; i < tinted.size(); i++) {
                // 只把字变透明：compound drawable（图标就是这颗 TextView 上下 drawable 的宿主）
                // 依然会画出来，布局也不用重算。
                tinted.get(i).setTextColor(0x00000000);
            }

            Bitmap b = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(b);
            c.scale(scale, scale);
            cell.draw(c);
            stripCellBackground(b);
            Bitmap trimmed = trimTransparent(b);
            if (trimmed != null && hasInk(trimmed)) {
                result = squareUp(cropTopIfTall(trimmed));
            }
        } catch (Throwable ignored) {
        } finally {
            for (int i = 0; i < tinted.size(); i++) {
                try {
                    tinted.get(i).setTextColor(colors.get(i));
                } catch (Throwable ignored) {
                }
            }
            if (bgCleared) {
                try {
                    cell.setBackground(oldBg);
                } catch (Throwable ignored) {
                }
            }
        }
        return result;
    }

    private static void collectTexts(View v, java.util.List<android.widget.TextView> out,
                                     java.util.List<Integer> colors, int depth) {
        if (v == null || depth > 8) return;
        if (v instanceof android.widget.TextView) {
            android.widget.TextView t = (android.widget.TextView) v;
            CharSequence cs = t.getText();
            if (cs != null && cs.length() > 0) {
                out.add(t);
                colors.add(t.getCurrentTextColor());
            }
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                collectTexts(g.getChildAt(i), out, colors, depth + 1);
            }
        }
    }
}
