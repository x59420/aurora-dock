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
 * 用户的要求从头到尾只有一句：别凭印象画，**按各家 App 自己那份图标一比一画出来**，
 * 而且不是运行时去宿主底栏抓图（那会带上过渡帧、底色、缩放误差，缩放后还发虚）。
 *
 * 所以这里放的是**模块自带的资源**，形状来源分两种：
 *
 *   · 微信 / QQ / 小红书：官方安装包里那两份图标（normal / selected）提出来，
 *     轮廓用 OpenCV 重建成了矢量路径，任意尺寸都锐利；
 *   · 淘宝 / 拼多多 / 得物 / YouTube：官方包里图标是服务端下发或混淆到无法对应，
 *     按用户提供的最新版底栏实拍**逐格重绘**成同一套规范（24 网格、圆头圆角、1.7 描边），
 *     线框与实心是两条各自的路径，**不是**由一张图灌水推出来的。
 *
 * 绘制永远是我们的：位图只当形状蒙版，颜色由渲染层给（未点击跟玻璃内容色，
 * 点击 / 拖动高亮用宿主强调色），整排看着才是一套。
 *
 * 0.1.32 关键修正：
 *   ① 以前那批「线框版」其实是实心剪影（line 和 fill 几乎一样）→ 现在 line 是描边路径；
 *   ② **矢量不再走 polish()**。polish 会按墨迹裁齐、补成 88% 的方块再上屏，
 *      等于先把矢量缩小一次、再由玻璃层放大，24dp 上就是一圈糊边（用户报的
 *      「小红书图标太模糊」）。矢量本身边界就是设计好的，直接铺满即可。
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
        return null;
    }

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
                    R.drawable.ic_qq_conversation_normal,
                    R.drawable.ic_hash_line,
                    R.drawable.ic_qq_contact_normal,
                    R.drawable.ic_qq_now_normal,
            },
            new int[]{
                    // QQ 官方那两套（normal / selected）**形状是同一个，只是换颜色**，
                    // 所以这里两套共用同一份矢量：选中态由渲染层用宿主强调色着色，
                    // 跟官方一致。以前拿 selected 那张去「实心化」，圆环中间会被灌满，
                    // 显示出来就是一个实心白饼（用户报的「实心图标填满」）。
                    R.drawable.ic_qq_conversation_normal,
                    R.drawable.ic_hash_fill,
                    R.drawable.ic_qq_contact_normal,
                    R.drawable.ic_qq_now_normal,
            });

    /**
     * 小红书（官方包 res/d/index_new_*，normal / selected）：
     * 首页（房子）/ 市集（遮阳篷商店）/ 中间＋ / 消息（铃铛）/ 我（人像）。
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

    /** YouTube：首页 / Shorts / ＋ / 订阅 / 我的。 */
    private static final Set YT = new Set(
            new int[]{
                    R.drawable.ic_home_line,
                    R.drawable.ic_shorts_line,
                    R.drawable.ic_plus_line,
                    R.drawable.ic_subs_line,
                    R.drawable.ic_person_line,
            },
            new int[]{
                    R.drawable.ic_home_fill,
                    R.drawable.ic_shorts_fill,
                    R.drawable.ic_plus_fill,
                    R.drawable.ic_subs_fill,
                    R.drawable.ic_person_fill,
            });

    /** 淘宝：首页 / 视频 / 消息 / 购物车 / 我的淘宝。 */
    private static final Set TB = new Set(
            new int[]{
                    R.drawable.ic_home_line,
                    R.drawable.ic_play_line,
                    R.drawable.ic_chat_dots_line,
                    R.drawable.ic_cart_line,
                    R.drawable.ic_smile_line,
            },
            new int[]{
                    R.drawable.ic_home_fill,
                    R.drawable.ic_play_fill,
                    R.drawable.ic_chat_dots_fill,
                    R.drawable.ic_cart_fill,
                    R.drawable.ic_smile_fill,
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
     * 得物：得物 / 购买（购物袋）/ 探索（星球）/ 我（幽灵）。
     * 第一格是官方包里那颗字标（res/l/fv），其余三颗包里只有动态皮肤位图、
     * 没有可对应的静态资源，按底栏实拍重绘成同一套规范（线框 / 实心两条独立路径）。
     */
    private static final Set DW = new Set(
            new int[]{
                    R.drawable.ic_dew_logo_line,
                    R.drawable.ic_bag_line,
                    R.drawable.ic_planet_line,
                    R.drawable.ic_ghost_line,
            },
            new int[]{
                    R.drawable.ic_dew_logo_line,
                    R.drawable.ic_bag_fill,
                    R.drawable.ic_planet_fill,
                    R.drawable.ic_ghost_fill,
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
