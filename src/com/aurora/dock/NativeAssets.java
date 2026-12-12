package com.aurora.dock;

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
 *   · 微信：官方 SVG（一直没动）；淘宝 / 拼多多：官方底栏导出的真矢量。
 *
 * 绘制永远是我们的：位图只当形状蒙版，颜色由渲染层给（未点击跟玻璃内容色，
 * 点击 / 拖动高亮用宿主强调色）；只有官方那套本身是多色的（QQ 蓝底白图、
 * 小红书红底白加号）才保留原色，否则一着色就成了单色剪影。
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
        if (Hosts.TAOBAO.equals(pkg)) return TB;
        if (Hosts.PDD.equals(pkg)) return PDD;
        if (Hosts.DEWU.equals(pkg)) return DW;
        if (Hosts.TIEBA.equals(pkg)) return TIEBA;
        return null;
    }

    /**
     * 百度贴吧五格（首页 / 进吧 / 小卖部 / 消息 / 我的）—— 0.1.70 用户提供的一整套：
     * 1280×2772 深色截图逐像素提取、16 倍亚像素重采样、过点三次贝塞尔重建的保形曲线版。
     *
     * 线框态是纯黑（会被渲染层当成剪影着色：未点击跟玻璃内容色），
     * 实心态是贴吧紫 #7859FF —— 这一套按原色保留（见 GlassDockController 里贴吧的 keepColors）。
     */
    private static final Set TIEBA = new Set(
            new int[]{
                    R.drawable.ic_tieba_home_line,
                    R.drawable.ic_tieba_bar_line,
                    R.drawable.ic_tieba_shop_line,
                    R.drawable.ic_tieba_msg_line,
                    R.drawable.ic_tieba_me_line,
            },
            new int[]{
                    R.drawable.ic_tieba_home_fill,
                    R.drawable.ic_tieba_bar_fill,
                    R.drawable.ic_tieba_shop_fill,
                    R.drawable.ic_tieba_msg_fill,
                    R.drawable.ic_tieba_me_fill,
            });

    /** 微信四格（聊天 / 通讯录 / 发现 / 我）—— 官方 SVG，用户明确要求不动。 */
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
     * QQ（官方包 res/r/k/skin_tab_icon_*，normal / selected 各一份）：
     * 消息（带笑脸的气泡）/ 频道（官方那颗内容图标）/ 联系人（人像）/ 动态（环形箭头）。
     * 用户 0.1.32 的底栏顺序是「消息 / 频道 / 联系人 / 动态」。
     */
    private static final Set QQ = new Set(
            new int[]{
                    R.drawable.ic_qq_message_line,
                    R.drawable.ic_qq_channel_line,
                    R.drawable.ic_qq_contact_line,
                    R.drawable.ic_qq_activity_line,
            },
            new int[]{
                    // 选中态是官方那一套「蓝底 + 白色图案」，不是把线框灌实心：
                    // 0.1.33 起两套都用官方 APK 里 Lottie 的原始路径（用户提供），
                    // 线框只取描边、选中取填充+描边，各自成形状。颜色交给渲染层：
                    // 官方这一套本身是彩色的（#0099FF / 白），所以图标保留原色。
                    R.drawable.ic_qq_message_fill,
                    R.drawable.ic_qq_channel_fill,
                    R.drawable.ic_qq_contact_fill,
                    R.drawable.ic_qq_activity_fill,
            });

    /**
     * 小红书（官方包 res/d/index_new_*，normal / selected）：
     * 首页（房子）/ 市集（遮阳篷商店，0.1.35 换成官方包里的原图）/ 中间＋ / 消息（铃铛）/ 我（人像）。
     */
    private static final Set XHS = new Set(
            new int[]{
                    R.drawable.ic_xhs_home_normal,
                    R.drawable.ic_xhs_store_normal,
                    R.drawable.ic_xhs_post,
                    R.drawable.ic_xhs_msg_normal,
                    R.drawable.ic_xhs_me_normal,
            },
            new int[]{
                    R.drawable.ic_xhs_home_selected,
                    R.drawable.ic_xhs_store_selected,
                    R.drawable.ic_xhs_post,
                    R.drawable.ic_xhs_msg_selected,
                    R.drawable.ic_xhs_me_selected,
            });

    /**
     * YouTube：首页 / Shorts / ＋ / 订阅 / 我的。
     * 这四颗用 Google 官方图标集 Material Symbols 的线框 + 实心两态（和 YouTube 底栏同一套造型），
     * Shorts 那颗直接取官方包里的底栏图标本体 —— 不再手绘。
     */
    private static final Set YT = new Set(
            new int[]{
                    R.drawable.ic_yt_home_line,
                    R.drawable.ic_yt_shorts_line,
                    R.drawable.ic_yt_plus_line,
                    R.drawable.ic_yt_subs_line,
                    R.drawable.ic_yt_lib_line,
            },
            new int[]{
                    R.drawable.ic_yt_home_fill,
                    R.drawable.ic_yt_shorts_fill,
                    R.drawable.ic_yt_plus_fill,
                    R.drawable.ic_yt_subs_fill,
                    R.drawable.ic_yt_lib_fill,
            });

    /**
     * 淘宝：首页 / 视频 / 消息 / 购物车 / 我的淘宝。
     * 0.1.33 起用用户从官方 APK 底栏导出的**真矢量**（1184~2128 的官方 viewport），
     * 未点击是官方线框、点击是官方橙色（首页那颗是「淘」字圆标）。
     */
    private static final Set TB = new Set(
            new int[]{
                    R.drawable.ic_tb_home_line,
                    R.drawable.ic_tb_video_line,
                    R.drawable.ic_tb_message_line,
                    R.drawable.ic_tb_cart_line,
                    R.drawable.ic_tb_mine_line,
            },
            new int[]{
                    R.drawable.ic_tb_home_fill,
                    R.drawable.ic_tb_video_fill,
                    R.drawable.ic_tb_message_fill,
                    R.drawable.ic_tb_cart_fill,
                    R.drawable.ic_tb_mine_fill,
            });

    /**
     * 拼多多：首页 / 多多视频 / 点我领券 / 聊天 / 个人中心。
     * 首页、聊天、个人中心是官方包里那颗（res/x/bu* 一组，normal / selected 各一份）；
     * 多多视频与领券在包里是服务端下发的贴图，按底栏实拍重绘成同一套规范。
     */
    private static final Set PDD = new Set(
            new int[]{
                    R.drawable.ic_pdd_home_line,
                    R.drawable.ic_tvplay_line,
                    R.drawable.ic_ticket_line,
                    R.drawable.ic_pdd_chat_line,
                    R.drawable.ic_pdd_mine_line,
            },
            new int[]{
                    R.drawable.ic_pdd_home_fill,
                    R.drawable.ic_tvplay_fill,
                    R.drawable.ic_ticket_fill,
                    R.drawable.ic_pdd_chat_fill,
                    R.drawable.ic_pdd_mine_fill,
            });

    /**
     * 得物：得物（官方字标）/ 购买（购物袋）/ 探索（多面体）/ 我（人像卡）。
     * 四颗全部取自官方包 assets/iconfont.ttf 里对应的字形，不再手绘。
     */
    private static final Set DW = new Set(
            new int[]{
                    R.drawable.ic_dew_logo_line,
                    R.drawable.ic_dw_bag_line,
                    R.drawable.ic_dw_planet_line,
                    R.drawable.ic_dw_ghost_line,
            },
            new int[]{
                    R.drawable.ic_dew_logo_line,
                    R.drawable.ic_dw_bag_fill,
                    R.drawable.ic_dw_planet_fill,
                    R.drawable.ic_dw_ghost_fill,
            });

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
        int[] map;
        if (Hosts.XHS.equals(pkg)) {
            // 首页 / 市集 / ＋ / 消息 / 我
            if (count >= 5) map = new int[]{0, 1, 2, 3, 4};
            else if (count == 4) map = new int[]{0, 1, 3, 4};
            else if (count == 3) map = new int[]{0, 3, 4};
            else return index < 5 ? index : -1;
        } else if (Hosts.QQ.equals(pkg)) {
            // 消息 / 频道 / 联系人 / 动态（四格）；五格时才补进「我」
            if (count >= 5) map = new int[]{0, 1, 2, 3, 2};
            else if (count == 4) map = new int[]{0, 1, 2, 3};
            else if (count == 3) map = new int[]{0, 2, 3};
            else return index < 4 ? index : -1;
        } else if (Hosts.YT.equals(pkg)) {
            if (count >= 5) map = new int[]{0, 1, 2, 3, 4};
            else if (count == 4) map = new int[]{0, 1, 3, 4};
            else map = new int[]{0, 3, 4};
        } else if (Hosts.TAOBAO.equals(pkg) || Hosts.PDD.equals(pkg)) {
            if (count >= 5) map = new int[]{0, 1, 2, 3, 4};
            else if (count == 4) map = new int[]{0, 1, 2, 4};
            else map = new int[]{0, 2, 4};
        } else if (Hosts.DEWU.equals(pkg)) {
            if (count >= 4) map = new int[]{0, 1, 2, 3};
            else if (count == 3) map = new int[]{0, 2, 3};
            else map = new int[]{0, 2};
        } else if (Hosts.TIEBA.equals(pkg)) {
            // 首页 / 进吧 / 小卖部 / 消息 / 我的 —— 少格时保住首尾和消息
            if (count >= 5) map = new int[]{0, 1, 2, 3, 4};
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
