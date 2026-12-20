package com.hoverbar.app.apps.taobao;
// 平台层拆分回归分类（2026-12-17 用户定）：NativeAssets 的Taobao自家一份，只服务本家；liquid 纯显示件不动。

import com.hoverbar.app.Glass;
import com.hoverbar.app.IsoDock;

import android.content.Context;
import android.content.res.AssetManager;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.util.DisplayMetrics;

/**
 * 底栏图标：**各家官方那一份，模块自带**。
 *
 * 用户的要求从头到尾只有一句：别凭印象画，**按各家 App 自己那份图标一比一拿出来**，
 * 而且不是运行时去宿主底栏抓图（那会带上过渡帧、底色、缩放误差，缩放后还发虚）。
 *
 * 0.1.35 起，图标来源逐个落到「官方原件」上（全部随模块打包，运行时不联网、不抓图）：
 *
 *   · QQ：用户从官方 APK 的 Lottie（assets/tab/default_day.zip）导出的 8 张 SVG，
 *     末帧原始路径，选中态是官方蓝底白图案；
 *   · 小红书：官方包 res/d/index_new_store_normal/selected.png（市集那一格）；
 *   · YouTube：Material Symbols（Google 官方图标集，与 YouTube 底栏同一套造型）
 *     的线框 / 实心两态；Shorts 那颗取自官方包底栏图标本身；
 *   · 得物：官方包 assets/iconfont.ttf 里的字形（dewu_logo / buy / quanzi / contact）；
 *   · 微信：官方 SVG（一直没动）；拼多多：官方底栏导出的真矢量；淘宝：官方包 assets/uik_iconfont.ttf 成套真矢量字形（用户 2026-12-19 看过原图对照后批准，替换原豆包绘制套）。
 *
 * 绘制永远是我们的：位图只当形状蒙版，颜色由渲染层给（未点击跟玻璃内容色，
 * 点击 / 拖动高亮用宿主强调色）；只有官方那套本身是多色的（QQ 蓝底白图、
 * 小红书红底白加号）才保留原色，否则一着色就成了单色剪影。
 */
final class TaobaoNativeAssets {

    /** 一格两套资源 id（0 = 这个宿主没内建资源）。 */
    private static final class Set {
        final int[] line;
        final int[] fill;

        Set(int[] line, int[] fill) {
            this.line = line;
            this.fill = fill;
        }
    }

    private static Resources res;
    private static boolean resTried;
    private static boolean resFailed;
    private static int cachePx;
    private static final java.util.HashMap<Integer, Bitmap> CACHE = new java.util.HashMap<>();

    private TaobaoNativeAssets() {
    }

    // ------------------------------------------------------------------ 资源表（表在各家 Assets，0.2.5 搬入）

    private static Set setOf(String pkg) {
        if (pkg == null) return null;
        int[] line = new TaobaoAdapter().nativeIconLine();
        int[] fill = new TaobaoAdapter().nativeIconFill();
        if (line == null || fill == null) return null;
        return new Set(line, fill);
    }

    /**
     * 这一格「选中态」的图标本身是不是彩色的（官方那套蓝底白图 / 橙色字标）。
     *
     * 是彩色的就保留原色（tint 会把蓝底白图压成一块纯色，用户报的「实心图标填满」就是这么来的）；
     * 单色（黑）的那套照常由渲染层着色，深浅模式才跟得上。
     */
    static boolean brandColored(Bitmap b) {
        if (b == null || b.isRecycled()) return false;
        try {
            int w = b.getWidth(), h = b.getHeight();
            int stepX = Math.max(1, w / 48), stepY = Math.max(1, h / 48);
            int total = 0, chroma = 0;
            float[] hsv = new float[3];
            for (int y = 0; y < h; y += stepY) {
                for (int x = 0; x < w; x += stepX) {
                    int c = b.getPixel(x, y);
                    if (android.graphics.Color.alpha(c) < 40) continue;
                    total++;
                    android.graphics.Color.colorToHSV(c, hsv);
                    if (hsv[1] > 0.35f && hsv[2] > 0.15f) chroma++;
                }
            }
            return total > 0 && chroma * 100 / total >= 3;
        } catch (Throwable t) {
            return false;
        }
    }

    /** 这个宿主有没有内建的原生图标资源。 */
    static boolean has(String pkg) {
        return setOf(pkg) != null;
    }

    /**
     * 宿主格子数可能和官方包里的对不上（改了版、少一颗中间按钮），
     * 所以每家的「第 index 格该用第几个内置图标」单独写死，绝不按比例硬套。
     *
     * @return -1 = 这一格没有内置资源（交给调用方走别的路）
     */
    private static int slotFor(String pkg, int count, int index) {
        int[] map = new TaobaoAdapter().nativeIconSlots(count);
        if (map == null) map = new int[]{0, 1, 2, 3};
        if (index < 0 || index >= map.length) return -1;
        return map[index];
    }

    /**
     * 取一格图标。
     *
     * @return null = 这个宿主 / 这一格没有内建资源，交给调用方走别的路。
     */
    static Bitmap icon(String pkg, int index, int count, float density, boolean filled) {
        Set set = setOf(pkg);
        if (set == null || count <= 0 || index < 0) return null;
        int[] ids = filled ? set.fill : set.line;
        if (ids.length == 0) return null;
        int at = slotFor(pkg, count, index);
        if (at < 0 || at >= ids.length) return null;
        int id = ids[at];
        if (id == 0) return null;
        return render(id, density);
    }

    // ------------------------------------------------------------------ 渲染

    private static synchronized Bitmap render(int id, float density) {
        // 24dp 在 3x 屏是 72px，以前封顶 96px 再加 polish 缩放，24dp 上就是糊的。
        // 现在按 4x 起步（96px）并放到 384px：玻璃层怎么放大都够用。
        int px = (int) (24 * Math.max(4f, density * 2.4f));
        if (px < 144) px = 144;
        if (px > 384) px = 384;
        if (px != cachePx) {
            CACHE.clear();
            cachePx = px;
        }
        Bitmap cached = CACHE.get(id);
        if (cached != null && !cached.isRecycled()) return cached;
        Bitmap b = draw(id, px);
        if (b != null) CACHE.put(id, b);
        return b;
    }

    private static Bitmap draw(int id, int px) {
        Resources r = resources();
        if (r == null) return null;
        try {
            Drawable d = r.getDrawable(id, null);
            if (d == null) return null;
            d = d.mutate();
            // 两套状态都取「选中态」的叶子图：状态图按 selected 解析，普通图不受影响。
            try {
                d.setState(new int[]{android.R.attr.state_selected, android.R.attr.state_enabled});
            } catch (Throwable ignored) {
            }
            Bitmap out = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(out);
            // 矢量的 viewport 已经是设计好的 24dp 比例，直接铺满 —— 留白与原生一致。
            d.setBounds(0, 0, px, px);
            d.draw(c);
            // 0.1.32：矢量不再 polish。裁齐 + 补 88% 方块会让图标先缩一次，
            // 玻璃层再放大回去，边上就带一圈灰（「图标模糊」就是这么来的）。
            return out;
        } catch (Throwable t) {
            Glass.warnOnce("native-asset-" + id, "内建图标渲染失败: " + t);
            return null;
        }
    }

    /** 模块自己的资源。LSPosed 把模块 APK 挂进宿主进程，按 modulePath 现建一份 Resources。 */
    private static synchronized Resources resources() {
        if (res != null) return res;
        if (resTried && resFailed) return null;
        resTried = true;
        try {
            Context ctx = Glass.context();
            if (ctx == null) {
                resFailed = true;
                return null;
            }
            String path = IsoDock.moduleApkPath(ctx);
            if (path == null) {
                resFailed = true;
                Glass.warnOnce("module-apk", "找不到模块 APK，内建图标用不了");
                return null;
            }
            AssetManager am = AssetManager.class.getDeclaredConstructor().newInstance();
            java.lang.reflect.Method add = AssetManager.class.getMethod("addAssetPath", String.class);
            Object okObj = add.invoke(am, path);
            if (okObj instanceof Integer && ((Integer) okObj) == 0) {
                resFailed = true;
                return null;
            }
            DisplayMetrics dm = ctx.getResources().getDisplayMetrics();
            res = new Resources(am, dm, ctx.getResources().getConfiguration());
            return res;
        } catch (Throwable t) {
            resFailed = true;
            Glass.warnOnce("module-res", "模块资源加载失败: " + t);
            return null;
        }
    }
}
