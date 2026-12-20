package com.hoverbar.app.apps.pdd;
// 平台层拆分回归分类（2026-12-17 用户定）：IconPick 的Pdd自家一份，只服务本家；liquid 纯显示件不动。

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import com.hoverbar.app.Glass;

import java.util.HashMap;
import java.util.WeakHashMap;

/**
 * 一格图标从哪来：**优先用宿主自己那份图形，其次内建原生矢量，最后才是手绘兜底。**
 *
 * 顺序是有讲究的：
 *   ① 内建原生矢量（{@link NativeAssets}）—— 形状是官方包里的原始矢量，最准最清；
 *   ② 宿主当前的图标 drawable（{@link NativeIcons}）—— 版本换来换去也永远对得上；
 *   ③ 手绘（{@link HostIcons}）—— 前两条都拿不到时才出来，只求别开天窗。
 *
 * 不管哪一条，出来的都是**纯形状位图**（颜色由渲染层统一涂：未点跟着玻璃内容色、
 * 点击与拖动高亮用宿主强调色），所以整排看着是一套。
 */
public final class PddIconPick {

    /**
     * 取形缓存的存活时间。
     *
     * 以前是 2.5 秒 —— 每 2.5 秒把格子重新画一遍。宿主底栏有选中过渡动画时，
     * 每次重取都可能落到动画的另一个中间帧，隔几秒图标就换一个样子（用户报的
     * 「QQ 图标过一会会变动」就是这么来的）。现在放到 60 秒：正常使用中基本只取一次，
     * 真正换图标（切 tab / 换主题 / 底栏重建）由 {@link #invalidate()} 立刻作废。
     */
    private static final long TTL = 60000L;
    private static final WeakHashMap<View, PddNativeIcons.Variant> CACHE = new WeakHashMap<>();
    private static final WeakHashMap<View, Long> STAMP = new WeakHashMap<>();

    private PddIconPick() {
    }

    private static PddNativeIcons.Variant grab(View cell, boolean selected, PddNativeIcons.Shot shot) {
        if (cell == null) return null;
        long now = android.os.SystemClock.uptimeMillis();
        synchronized (CACHE) {
            PddNativeIcons.Variant v = CACHE.get(cell);
            Long at = STAMP.get(cell);
            if (v != null && at != null && now - at < TTL) return v;
        }
        PddNativeIcons.Variant v = null;
        try {
            v = PddNativeIcons.capture(cell, selected, shot);
            // 抓回来的两套各过一道闸：带底色 / 实心色块 / 空图一律丢掉。
            // 丢掉之后上层会退到内置矢量或手绘，不会把一块色块画到玻璃上。
            scrub(v);
        } catch (Throwable ignored) {
        }
        synchronized (CACHE) {
            CACHE.put(cell, v);
            STAMP.put(cell, now);
        }
        return v;
    }

    /** 抓回来的图标过质量闸，不合格的一份直接置空。 */
    private static void scrub(PddNativeIcons.Variant v) {
        if (v == null) return;
        if (v.line != null && !PddNativeIcons.usableIcon(v.line)) v.line = null;
        if (v.fill != null && !PddNativeIcons.usableIcon(v.fill)) v.fill = null;
        if (v.line == null && v.fill == null) v.keepColor = false;
    }

    /** 底栏换了 / 主题变了：把旧的取形结果整体丢掉。 */
    public static void invalidate() {
        synchronized (CACHE) {
            CACHE.clear();
            STAMP.clear();
        }
        synchronized (AVATAR) {
            AVATAR.clear();
            AVATAR_STAMP.clear();
            // LAST_GOOD_AVATAR 不清：底栏重建/换页正是头像最容易抓空的时刻，
            // 上一份好头像先顶着显示，重抓成功再换新的（见 avatar()）。
            AVATAR_FRESH.clear();
        }
    }

    /**
     * 填一格。
     *
     * @param cell 宿主底栏里对应的那一格（可以为 null：认不出格子时只用内建资源）
     */
    public static void put(String pkg, String label, int index, int count, float density,
                    View cell, boolean selected, PddNativeIcons.Shot shot,
                    Bitmap[] lines, Bitmap[] fills, boolean[] keeps, boolean[] avatars,
                    boolean[] keepLines) {
        Bitmap line = null;
        Bitmap fill = null;
        boolean keep = false;
        // ⓪ 末格头像宿主（Instagram / YouTube）：原生末格是用户头像，
        //    抓原生头像裁圆显示，优先于自绘/内建 person 图标；抓不到走下面原路兜底。
        if (index == count - 1 && count >= 3 && cell != null && new PddAdapter().lastTabAvatar()) {
            Bitmap av = avatar(pkg, cell);
            if (av != null) {
                line = av;
                fill = av;
                keep = true;
                if (avatars != null && index < avatars.length) avatars[index] = true;
            }
        }
        // ⓪½ 拼多多中间格（点我领券）：服务端下发的活动格，图标随活动换
        //    （2026-12-19 真机原生中间是红色「元旦」字样，包内无此图）。
        //    运行时抓原生中间格图标原图跟随，抓不到回落 Lucide ticket。
        if (count >= 4 && index == 2 && cell != null) {
            Bitmap center = centerIcon(cell, density);
            if (center != null) {
                line = center;
                fill = center;
                keep = true;
                if (keepLines != null && index < keepLines.length) keepLines[index] = true;
            }
        }
        // ① 有官方矢量资源的宿主（微信 / 小红书 / QQ / YouTube）：**一律用矢量**。
        //
        //    0.1.30 是反过来的 —— 先抓宿主当前的图标，抓不到才用矢量。结果就出在「抓」这一步：
        //    抓下来的是「那一刻的渲染结果」，不是图标本身。
        //      · 带底色的格子被整块画下来 → 玻璃层再着一次色 → 一整块实心色（用户报的
        //        「淘宝 / 得物 / 拼多多 / YouTube 实心图标直接填满了」）；
        //      · 缩放裁切带一圈糊边 → 缩到 24dp 就发虚（「小红书图标太模糊」）；
        //      · 自绘图标每帧画的东西不一样 → 隔几秒换一个样子（「QQ 图标过一会会变动」）。
        //    矢量没有这三个问题：形状是官方包里的原图、任意尺寸都锐利、而且是静态的。
        // 0.1.32：**有内置矢量的宿主，一律不再碰宿主自己的图标**。
        // 以前这里只写了「优先用矢量」，但下面第 ② 步还在：一旦某格 slotFor 对不上
        // （宿主改了格子数），就会回落到「运行时抓宿主那一格」。那一抓就会带出过渡帧、
        // 底色和缩放误差 —— 用户看到的就是「实心块 / 糊边」。现在加一个硬开关：
        // 只要这家有内置资源，取形这条路整个关掉，缺口由手绘兜底。
        boolean builtin = PddNativeAssets.has(pkg);
        if (builtin && line == null) {
            line = PddNativeAssets.icon(pkg, index, count, density, false);
            fill = PddNativeAssets.icon(pkg, index, count, density, true);
            // 内置矢量里也有多色的（小红书中间那颗「红底白加号」）：留着原色，
            // 一着色就压成单色剪影，看着就是「一块实心色块」。
            // 0.1.33：只按**选中态**那一份判断要不要保留原色。
            // 官方那几套（QQ 蓝底白图 / 淘宝橙色 / 小红书红）本身就是彩色的，
            // 而线框版是单色，必须交给渲染层 tint —— 以前一个布尔同时管两份，
            // 结果线框在深色玻璃上永远是黑的（看着就是「没图标」）。
            keep = PddNativeAssets.brandColored(fill);
        }
        // ② 没有内置资源的宿主（贴吧 / 阿里云盘 / 腾讯先锋 / 番茄小说）：
        //    **先走自绘**（{@link HostIcons} 里每家一张顺序表，一套线框一套实心，
        //    同一个形状两种画法）。只有自绘认不出这一格（返回 null）才去宿主底栏取形。
        //
        //    0.1.37 用户点名的现象：「贴吧除了首页，另外三个 tab 的实心直接填充满了」。
        //    根因就在取形那条路：宿主大多只给一套图，另一套由 {@link ShapeKit} 从这一套
        //    「灌内部」推出来 —— 灌出来就是把轮廓填成一整块实色，孔洞全糊死。
        //    自绘有现成的两套，不需要推，所以能自绘就绝不去抓。
        //
        //    0.1.47 例外：贴吧用户连着两版要求「把别人的 tab 图标移植过来」。
        //    参考项目（ForbidAd4TieBa）的做法是**根本不动原生图标**：它的底栏是
        //    MainTabBottomOptIndicator + getContentTv 那一套，图标永远是宿主自己画的。
        //    所以这一家把顺序倒过来：先取宿主原生那一格（含它的两套状态），
        //    取不到才用我们的自绘。形状从此跟原生一模一样，换版本也跟得上。
        if (!builtin && line == null && fill == null
                && PddHostIcons.kindOf(pkg, label, index, count) >= 0) {
            line = PddHostIcons.line(pkg, label, index, count, density);
            fill = PddHostIcons.fill(pkg, label, index, count, density);
        }
        // ③ 自绘也认不出这一格：从宿主自己的底栏取那一格（老路，兜底用）。
        //    取形会把 StateListDrawable 的「未选中 / 选中」两态都解析出来，等于直接拿到
        //    原生那两套图。抓回来的东西要过质量闸（见 grab 里的 scrub）——
        //    带底色 / 实心色块 / 空图一律丢掉，宁可走手绘也不拿一块色块顶替。
        if (!builtin && line == null && fill == null && cell != null) {
            PddNativeIcons.Variant v = grab(cell, selected, shot);
            if (v != null) {
                line = v.line;
                fill = v.fill;
                keep = v.keepColor;
            }
        }
        // ③ 手绘兜底：前两条一点没拿到才用，只求别开天窗。
        if (line == null && fill == null) {
            line = PddHostIcons.line(pkg, label, index, count, density);
            fill = PddHostIcons.fill(pkg, label, index, count, density);
        }
        // 只拿到一套（宿主自绘格子 / 状态列表里只有一份）时，从这一套**推**出另一套：
        // 实心取轮廓变线框、线框填内部变实心。推出来的形状和原来那份完全一致，
        // 拖动时「实心跟手」才成立。
        if (line == null && fill != null) line = PddShapeKit.other(fill, false);
        if (fill == null && line != null) fill = PddShapeKit.other(line, true);
        // 实在推不出来（图太小 / 全空）才共用同一张 —— 绝不能让线性版和实心版是两个图形。
        if (line == null) line = fill;
        if (fill == null) fill = line;
        // 自绘字形里也有官方多色套装（淘宝橙 / 拼多多红 / QQ 蓝底）：
        // 选中态本身是彩色的就保留原色，和内建矢量那条路同一判据。
        if (!keep && fill != null) keep = PddNativeAssets.brandColored(fill);
        if (lines != null && index < lines.length) lines[index] = line;
        if (fills != null && index < fills.length) fills[index] = fill;
        if (keeps != null && index < keeps.length) keeps[index] = keep;
    }


    // -------------------------------------------------- 拼多多中间活动格

    /** 中间格抓到的原生图标（活动图两态同图）；失败保留上一份好的。 */
    private static Bitmap centerBmp;
    private static long centerAttemptAt;
    private static long centerOkAt;
    private static Object centerDrawableKey;
    private static volatile float centerSizeDp;
    private static String centerDiagSig = "";

    /** 中间格显示尺寸 dp（宽活动图放大，0=恒 24）。 */
    public static float centerSizeDp() { return centerSizeDp; }

    /** 中间格该重抓了：从没抓到 3 秒重试，抓到后 45 秒刷新跟活动换图。 */
    public static boolean centerStale() {
        long now = android.os.SystemClock.uptimeMillis();
        if (centerBmp == null) return now - centerAttemptAt > 3000L;
        return now - centerOkAt > 45000L;
    }

    private static synchronized Bitmap centerIcon(View cell, float density) {
        long now = android.os.SystemClock.uptimeMillis();
        centerAttemptAt = now;
        try {
            // 扫描中间格：最大 ImageView drawable / 大字 TextView / 标签位置
            ImageView bestImg = null;
            int bestArea = 0;
            int bestImgTop = 0;
            int bestImgBottom = 0;
            TextView bigText = null;
            int labelTop = -1;
            StringBuilder diag = new StringBuilder();
            java.util.ArrayDeque<View> stack = new java.util.ArrayDeque<>();
            stack.add(cell);
            int budget = 80;
            int[] cellLoc = new int[2];
            cell.getLocationInWindow(cellLoc);
            while (!stack.isEmpty() && budget-- > 0) {
                View v = stack.poll();
                if (v == null) continue;
                if (v instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) v;
                    for (int j = 0; j < g.getChildCount(); j++) stack.add(g.getChildAt(j));
                }
                if (v == cell) continue;
                if (v instanceof TextView) {
                    CharSequence t = ((TextView) v).getText();
                    String txt = t == null ? "" : t.toString().trim();
                    if (!txt.isEmpty()) {
                        int[] loc = new int[2];
                        v.getLocationInWindow(loc);
                        int top = loc[1] - cellLoc[1];
                        if (txt.contains("领券") || txt.length() >= 4) {
                            if (labelTop < 0 || top < labelTop) labelTop = top;
                        } else if (((TextView) v).getTextSize() >= 15f * density
                                && v.getHeight() >= 14f * density
                                && (bigText == null || v.getHeight() > bigText.getHeight())) {
                            bigText = (TextView) v;
                        }
                        diag.append("文=").append(txt).append(' ')
                                .append(v.getWidth()).append('x').append(v.getHeight()).append(' ');
                    }
                }
                if (v instanceof ImageView && ((ImageView) v).getDrawable() != null
                        && v.getWidth() >= 12f * density && v.getHeight() >= 10f * density
                        && !(v.getWidth() > cell.getWidth() * 0.95f
                                && v.getHeight() > cell.getHeight() * 0.9f)) {
                    int area = v.getWidth() * v.getHeight();
                    if (area > bestArea) {
                        bestArea = area;
                        bestImg = (ImageView) v;
                        int[] loc = new int[2];
                        v.getLocationInWindow(loc);
                        bestImgTop = loc[1] - cellLoc[1];
                        bestImgBottom = bestImgTop + v.getHeight();
                    }
                }
            }
            Bitmap raw = null;
            String via = "";
            if (bestImg != null) {
                Drawable dr = bestImg.getDrawable();
                diag.append("图=").append(dr.getClass().getSimpleName()).append(' ')
                        .append(bestImg.getWidth()).append('x').append(bestImg.getHeight()).append(' ');
                if (dr == centerDrawableKey && centerBmp != null
                        && now - centerOkAt < 45000L) {
                    centerOkAt = now;
                    return centerBmp;
                }
                raw = rasterDrawable(dr, bestImg.getWidth(), bestImg.getHeight());
                via = "drawable";
                // 原生整图把标签行也画在图里时（元旦圆钮下沿的「点我领券」），
                // 只留标签上方的图标部分，标签交给 Dock 自己的文字，
                // 与其它四格同字号同基线，不再图内文字对不上/被裁。
                if (raw != null && labelTop > bestImgTop
                        && bestImgBottom > labelTop + 2f * density
                        && bestImgBottom > bestImgTop) {
                    float frac = (labelTop - 2f * density - bestImgTop)
                            / (float) (bestImgBottom - bestImgTop);
                    int cropH = Math.round(raw.getHeight() * frac);
                    if (cropH >= 12 && cropH < raw.getHeight()) {
                        raw = Bitmap.createBitmap(raw, 0, 0, raw.getWidth(), cropH);
                        via = "drawable裁标签上";
                    }
                }
                if (raw != null && !usableCenter(raw)) raw = null;
                if (raw != null) centerDrawableKey = dr;
            }
            if (raw == null && bigText != null) {
                raw = drawViewInk(bigText);
                via = "大字TextView";
                if (raw != null && !usableCenter(raw)) raw = null;
            }
            if (raw == null) {
                raw = renderCellAboveLabel(cell, labelTop, density);
                via = "整格裁标签上";
                if (raw != null && !usableCenter(raw)) raw = null;
            }
            if (raw == null) {
                String sig = "抓空 " + diag;
                if (!sig.equals(centerDiagSig)) {
                    centerDiagSig = sig;
                    Glass.log("Dock:拼多多中间活动格" + sig + "，回落ticket");
                }
                centerSizeDp = centerBmp != null ? centerSizeDp : 0f;
                return centerBmp;
            }
            Bitmap composed = composeCenter(raw);
            if (composed == null) return centerBmp;
            centerBmp = composed;
            centerOkAt = now;
            String sig = via + " " + diag + "尺寸dp=" + centerSizeDp;
            if (!sig.equals(centerDiagSig)) {
                centerDiagSig = sig;
                Glass.log("Dock:拼多多中间活动格已抓原生 " + sig);
            }
            return centerBmp;
        } catch (Throwable t) {
            return centerBmp;
        }
    }

    private static Bitmap rasterDrawable(Drawable dr, int vw, int vh) {
        try {
            int iw = dr.getIntrinsicWidth(), ih = dr.getIntrinsicHeight();
            int w = iw > 0 ? Math.min(512, Math.max(96, iw)) : Math.max(96, vw * 2);
            int h = ih > 0 ? Math.min(512, Math.max(96, ih)) : Math.max(96, vh * 2);
            if (iw > 0 && ih > 0) {
                float sc = Math.min(512f / iw, 512f / ih);
                if (sc < 1f) { w = (int) (iw * sc); h = (int) (ih * sc); }
                else { w = iw; h = ih; }
            }
            Bitmap b = Bitmap.createBitmap(Math.max(8, w), Math.max(8, h),
                    Bitmap.Config.ARGB_8888);
            Drawable copy = dr.mutate();
            Rect old = new Rect(copy.getBounds());
            int oldAlpha = copy.getAlpha();
            copy.setAlpha(255);
            copy.setBounds(0, 0, b.getWidth(), b.getHeight());
            copy.draw(new Canvas(b));
            copy.setBounds(old);
            copy.setAlpha(oldAlpha);
            return b;
        } catch (Throwable t) {
            return null;
        }
    }

    private static Bitmap drawViewInk(View v) {
        try {
            int w = v.getWidth(), h = v.getHeight();
            if (w < 8 || h < 8) return null;
            Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            float oldAlpha = v.getAlpha();
            int oldVis = v.getVisibility();
            try {
                v.setAlpha(1f);
                if (oldVis != View.VISIBLE) v.setVisibility(View.VISIBLE);
                v.draw(new Canvas(b));
            } finally {
                v.setAlpha(oldAlpha);
                v.setVisibility(oldVis);
            }
            return b;
        } catch (Throwable t) {
            return null;
        }
    }

    /** 整格渲染只取标签上方图标区，墨迹贴裁切下沿（裁到标签）拒认。 */
    private static Bitmap renderCellAboveLabel(View cell, int labelTop, float density) {
        try {
            int w = cell.getWidth(), h = cell.getHeight();
            if (w < 24f * density || h < 24f * density) return null;
            int cropH = labelTop > 10f * density ? labelTop : (int) (h * 0.62f);
            Bitmap full = drawViewInk(cell);
            if (full == null) return null;
            int[] ink = inkBounds(full, cropH);
            if (ink == null || ink[3] >= cropH - 2) return null;
            if (ink[2] - ink[0] > w * 0.92f) return null;
            return Bitmap.createBitmap(full, ink[0], ink[1],
                    ink[2] - ink[0] + 1, ink[3] - ink[1] + 1);
        } catch (Throwable t) {
            return null;
        }
    }

    private static int[] inkBounds(Bitmap b, int maxY) {
        int w = b.getWidth(), h = Math.min(maxY, b.getHeight());
        int minX = w, minY = h, maxX = -1, maxY2 = -1;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if ((b.getPixel(x, y) >>> 24) > 40) {
                    if (x < minX) minX = x;
                    if (x > maxX) maxX = x;
                    if (y < minY) minY = y;
                    if (y > maxY2) maxY2 = y;
                }
            }
        }
        if (maxX < 0) return null;
        return new int[]{minX, minY, maxX, maxY2};
    }

    /** 活动图质量闸：有墨迹、不是整块底色/纯色块。 */
    private static boolean usableCenter(Bitmap b) {
        int[] ink = inkBounds(b, b.getHeight());
        if (ink == null) return false;
        int iw = ink[2] - ink[0] + 1, ih = ink[3] - ink[1] + 1;
        if (iw < 12 || ih < 8) return false;
        long total = 0, opaque = 0;
        java.util.HashSet<Integer> colors = new java.util.HashSet<>();
        for (int y = ink[1]; y <= ink[3]; y += 2) {
            for (int x = ink[0]; x <= ink[2]; x += 2) {
                total++;
                int px = b.getPixel(x, y);
                if ((px >>> 24) > 200) {
                    opaque++;
                    if (colors.size() < 64) colors.add(px & 0xF8F8F8);
                }
            }
        }
        if (total == 0 || opaque * 100 / total > 92) return false;
        return colors.size() >= 2 || opaque * 100 / total < 70;
    }

    /** 墨迹居中放进 256 画布；宽活动图（元旦字样）墨迹占宽 92% 并放大显示尺寸。 */
    private static Bitmap composeCenter(Bitmap raw) {
        int[] ink = inkBounds(raw, raw.getHeight());
        if (ink == null) return null;
        int iw = ink[2] - ink[0] + 1, ih = ink[3] - ink[1] + 1;
        float aspect = (float) iw / Math.max(1, ih);
        Bitmap out = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        float targetW = aspect >= 1.3f ? 236f : 200f;
        float scale = Math.min(targetW / iw, 200f / ih);
        float dw = iw * scale, dh = ih * scale;
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        c.drawBitmap(raw, new Rect(ink[0], ink[1], ink[2] + 1, ink[3] + 1),
                new RectF(128f - dw / 2f, 128f - dh / 2f, 128f + dw / 2f, 128f + dh / 2f), p);
        // 中间图恒进 24dp 图标盒（centerSizeDp=0）：以前宽活动图放大到
        // 28-38dp，图标+标签竖排把中间标签顶低 2-7dp、与其它四格基线
        // 对不上还被 Dock 下沿裁（2026-12-19 真机截图）。宽图墨迹在
        // 256 画布里占宽 236，24dp 盒里仍有约 22dp 宽，不糊。
        centerSizeDp = 0f;
        return out;
    }

    /** 头像缓存（按格子 View，60 秒；换头像/重建底栏由 invalidate 作废）。 */
    private static final WeakHashMap<View, Bitmap> AVATAR = new WeakHashMap<>();
    private static final WeakHashMap<View, Long> AVATAR_STAMP = new WeakHashMap<>();

    /**
     * 每家宿主最后一次**成功**抓到的头像（按包名，进程内常驻）。
     *
     * 头像抓取是间歇性失败的：原生头像异步加载、切 tab 时宿主换 drawable、
     * 底栏重建换新格子、60 秒缓存到期重抓那一瞬格子还没布局完 —— 任何一次
     * 抓空，以前都会把已经显示着的好头像覆盖成 person 兜底（用户报的
     * 「Instagram 头像有时获取不到」）。现在抓空只说明「这次没抓到」，
     * 显示继续用上一份好的，重试照常退避进行，抓到新的再换。
     * 按包名分开存，Instagram / YouTube 不会串头像；底栏重建换了格子
     * View 也能立刻顶上，不等新格子异步加载完。
     */
    private static final HashMap<String, Bitmap> LAST_GOOD_AVATAR = new HashMap<>();

    /** 每家宿主最近一次抓取尝试是否成功（区分「显示的是新抓的」和「保留的旧图」）。 */
    private static final HashMap<String, Boolean> AVATAR_FRESH = new HashMap<>();

    /** 抓头像失败只缓存这么久：头像常是异步加载的，先 person 后头像，不能等 60 秒。 */
    private static final long AVATAR_FAIL_TTL = 800L;

    /**
     * 最近一次头像抓取是否真的成功。显示层拿到非空头像不等于抓到了 ——
     * 可能只是 {@link #LAST_GOOD_AVATAR} 在顶着；上层排重试时要按这个判：
     * 成功才等 60 秒刷新，顶着旧图时继续短间隔退避重抓。
     */
    public static boolean avatarFresh(String pkg) {
        synchronized (AVATAR) {
            Boolean f = AVATAR_FRESH.get(pkg);
            return f != null && f;
        }
    }

    private static Bitmap avatar(String pkg, View cell) {
        long now = android.os.SystemClock.uptimeMillis();
        synchronized (AVATAR) {
            Bitmap b = AVATAR.get(cell);
            Long at = AVATAR_STAMP.get(cell);
            if (at != null && now - at < (b != null ? TTL : AVATAR_FAIL_TTL)) {
                return b != null ? b : LAST_GOOD_AVATAR.get(pkg);
            }
        }
        Bitmap b = null;
        try {
            Bitmap raw = PddNativeIcons.captureAvatar(cell);
            if (raw != null) b = circleCrop(raw);
        } catch (Throwable ignored) {
        }
        synchronized (AVATAR) {
            AVATAR.put(cell, b);
            AVATAR_STAMP.put(cell, now);
            if (b != null) {
                LAST_GOOD_AVATAR.put(pkg, b);
                AVATAR_FRESH.put(pkg, Boolean.TRUE);
            } else {
                // 抓空不覆盖：LAST_GOOD_AVATAR 原样保留，只记这次没抓到。
                AVATAR_FRESH.put(pkg, Boolean.FALSE);
            }
            return b != null ? b : LAST_GOOD_AVATAR.get(pkg);
        }
    }

    /** 方形头像居中裁成圆形（原生末格头像就是圆的）。 */
    private static Bitmap circleCrop(Bitmap src) {
        int side = Math.min(src.getWidth(), src.getHeight());
        if (side < 8) return null;
        Bitmap out = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888);
        android.graphics.Canvas c = new android.graphics.Canvas(out);
        android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        android.graphics.Path path = new android.graphics.Path();
        path.addCircle(side / 2f, side / 2f, side / 2f, android.graphics.Path.Direction.CW);
        c.clipPath(path);
        int dx = (src.getWidth() - side) / 2;
        int dy = (src.getHeight() - side) / 2;
        c.drawBitmap(src, new android.graphics.Rect(dx, dy, dx + side, dy + side),
                new android.graphics.Rect(0, 0, side, side), p);
        return out;
    }
}
