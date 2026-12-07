package com.aurora.dock;

import android.content.Context;
import android.content.res.AssetManager;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.util.DisplayMetrics;

/**
 * 底栏图标：**原生形状 + 我们自己画**。
 *
 * 用户 0.1.28 的要求只有一句：别凭印象画，**按各家 App 自己那份图标一比一画出来**。
 * 所以形状不再手搓，直接取自官方安装包里的原始图标资源（矢量 / 位图），
 * 落成模块自己的 drawable：
 *
 *   · 微信：官方包里就是 SVG，路径原样搬进来 → 矢量，任意尺寸都清晰；
 *   · 其余宿主：官方包里的位图资源，按 XXHDPI 原图搬进来；
 *   · 取不到原生资源的宿主，退回运行时读它自己那份 drawable（{@link NativeShape}）。
 *
 * 绘制永远是我们的：位图只当形状蒙版（纯黑 + alpha），颜色由渲染层给
 * （未点击跟玻璃内容色，点击 / 拖动高亮用宿主强调色），尺寸统一 24dp。
 *
 * 为什么不再从底栏截屏取图：截屏会带上宿主的过渡帧、背景色和缩放误差，
 * 缩到 24dp 常常发毛、缺角；资源本身是干净的形状。
 */
final class NativeAssets {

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

    private NativeAssets() {
    }

    // ------------------------------------------------------------------ 资源表

    private static Set setOf(String pkg) {
        if (pkg == null) return null;
        if (Hosts.WX.equals(pkg)) return WX;
        if (Hosts.XHS.equals(pkg)) return XHS;
        if (Hosts.QQ.equals(pkg)) return QQ;
        if (Hosts.YT.equals(pkg)) return YT;
        return null;
    }

    /**
     * 微信四格（聊天 / 通讯录 / 发现 / 我）。
     * 形状、比例、留白全部来自官方包里的 icons_outlined_* / icons_filled_* SVG。
     */
    private static final Set WX = new Set(
            new int[]{
                    R.drawable.ic_wx_chats_line,
                    R.drawable.ic_wx_contacts_line,
                    R.drawable.ic_wx_discover_line,
                    R.drawable.ic_wx_me_line,
            },
            new int[]{
                    R.drawable.ic_wx_chats_fill,
                    R.drawable.ic_wx_contacts_fill,
                    R.drawable.ic_wx_discover_fill,
                    R.drawable.ic_wx_me_fill,
            });

    /**
     * 小红书（官方包 res/drawable-xxhdpi/index_new_*）：
     * 首页（房子带拱门）/ 购物（波浪遮阳篷）/ 中间＋ / 消息（铃铛）/ 我（人像）。
     * 每一格的原生包里就有 normal + selected 两份，形状一致、一份线框一份实心。
     */
    private static final Set XHS = new Set(
            new int[]{
                    R.drawable.ic_xhs_home_line,
                    R.drawable.ic_xhs_store_line,
                    R.drawable.ic_xhs_post,
                    R.drawable.ic_xhs_msg_line,
                    R.drawable.ic_xhs_me_line,
            },
            new int[]{
                    R.drawable.ic_xhs_home_fill,
                    R.drawable.ic_xhs_store_fill,
                    R.drawable.ic_xhs_post,
                    R.drawable.ic_xhs_msg_fill,
                    R.drawable.ic_xhs_me_fill,
            });

    /**
     * QQ（官方包 res/r/k/skin_tab_icon_*）：
     * 消息（气泡笑脸）/ 联系人（圆形人像）/ 看点（菱形眼睛）/ 动态（圆环点阵）/ 我（星球）。
     */
    private static final Set QQ = new Set(
            new int[]{
                    R.drawable.ic_qq_msg_line,
                    R.drawable.ic_qq_contact_line,
                    R.drawable.ic_qq_see_line,
                    R.drawable.ic_qq_now_line,
                    R.drawable.ic_qq_me_line,
            },
            new int[]{
                    R.drawable.ic_qq_msg_fill,
                    R.drawable.ic_qq_contact_fill,
                    R.drawable.ic_qq_see_fill,
                    R.drawable.ic_qq_now_fill,
                    R.drawable.ic_qq_me_fill,
            });

    /**
     * YouTube（官方包 res/drawable-xxhdpi/ic_tab_*）：
     * 首页（房子）/ Shorts（闪电）/ 中间＋（原生是九宫格底，图标自己画）/ 订阅（方框+播放三角）/ 我（人像）。
     * 原生这四颗只有一套图形（选中只换颜色），所以两套用同一张 —— 形状本来就是同一个。
     */
    private static final Set YT = new Set(
            new int[]{
                    R.drawable.ic_yt_home_line,
                    R.drawable.ic_yt_shorts_line,
                    0,
                    R.drawable.ic_yt_subs_line,
                    R.drawable.ic_yt_me_line,
            },
            new int[]{
                    R.drawable.ic_yt_home_fill,
                    R.drawable.ic_yt_shorts_fill,
                    0,
                    R.drawable.ic_yt_subs_fill,
                    R.drawable.ic_yt_me_fill,
            });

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
        int[] map;
        if (Hosts.XHS.equals(pkg)) {
            // 用户口径（0.1.30）：小红书底栏是 首页 / 市集 / ＋ / 消息 / 我。
            if (count >= 5) map = new int[]{0, 1, 2, 3, 4};
            else if (count == 4) map = new int[]{0, 1, 3, 4};
            else map = new int[]{0, 3, 4};
        } else if (Hosts.QQ.equals(pkg)) {
            // 用户口径（0.1.30）：QQ 底栏是 消息 / 频道 / 联系人 / 动态 四格。
            // 内置顺序是 msg / contact / see / now / me，
            // 所以「频道」取 see（菱形眼睛那颗内容类图标）、「动态」取 now（圆环点阵）。
            if (count >= 5) map = new int[]{0, 1, 2, 3, 4};
            else if (count == 4) map = new int[]{0, 2, 1, 3};
            else map = new int[]{0, 1, 3};
        } else if (Hosts.YT.equals(pkg)) {
            // 中间那颗＋原生不是 drawable（是 Compose 画的），这里留空。
            if (count >= 5) map = new int[]{0, 1, -1, 3, 4};
            else if (count == 4) map = new int[]{0, 1, 3, 4};
            else map = new int[]{0, 3, 4};
        } else {
            // 微信：四格一一对应
            map = new int[]{0, 1, 2, 3};
        }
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
        int px = (int) (24 * Math.max(3f, density * 2f));
        if (px < 96) px = 96;
        if (px > 256) px = 256;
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
            // 和取形那条路走同一套后处理：按墨迹裁齐 + 统一留白，
            // 这样矢量图标和位图图标摆在一排时大小一致。
            Bitmap polished = NativeIcons.polish(out);
            return polished != null ? polished : out;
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
