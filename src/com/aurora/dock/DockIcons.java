package com.aurora.dock;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;

import java.util.Locale;

/**
 * 通用宿主（Instagram / YouTube / 小红书 / 闲鱼 / 淘宝 / 拼多多 / 得物 / 百度贴吧）的 tab 图标。
 *
 * 为什么不用原生位图：
 *   1. 原生图标是从底栏那颗 ImageView 上「截」出来的，很多 App 的图标是 tint 着色的，
 *      截下来常常缺角、发虚，缩到 24dp 更糊；
 *   2. 各家的线宽、圆角、风格都不一样，和微信 / QQ 那两套（WxIcons / QqIcons）摆在一起
 *      明显不是一套东西 —— 用户要的就是「看起来像同一个模块画的」。
 *
 * 所以按原生图标的语义重画成同一套线稿：
 *   24 单位网格、1.85 描边、圆头圆角 —— 和 WxIcons / QqIcons 完全一致的画法。
 * 玻璃层按当前内容色（或宿主的强调色）统一 tint，深色浅色都跟着走。
 *
 * 名字认不出来的格子才回退宿主原生位图，所以宿主改版顶多是某一格退回原图，不会缺图标。
 */
final class DockIcons {

    /** 24 单位网格，和 Compose 里 24.dp 的图标尺寸对齐。 */
    private static final float GRID = 24f;

    static final int HOME = 0;
    static final int VIDEO = 1;
    static final int MSG = 2;
    static final int ME = 3;
    static final int SEARCH = 4;
    static final int PLUS = 5;
    static final int CART = 6;
    static final int BAG = 7;
    static final int COMPASS = 8;
    static final int BELL = 9;
    static final int LIST = 10;
    static final int TICKET = 11;
    static final int FIRE = 12;
    static final int STAR = 13;
    static final int GRID_DOTS = 14;
    /** 两个人：抖音「朋友」、IG 的「关注 / 好友」这类。 */
    static final int PEOPLE = 15;

    private static final int KINDS = 16;
    private static final Bitmap[] CACHE = new Bitmap[KINDS];
    private static int cacheSize = 0;

    private DockIcons() {
    }

    /**
     * 按格子自己的名字认语义。认不出来返回 -1（调用方回退原生位图）。
     *
     * 顺序有讲究：先判更具体的（购物车 / 购物袋 / 领券），再判泛的（购物 / 首页），
     * 否则「我的购物车」会被判成「我的」，「多多买菜」会被判成「首页」。
     */
    static int kindOf(String label) {
        if (label == null) return -1;
        String s = label.trim();
        if (s.isEmpty()) return -1;
        // 英文标签也认：Instagram 的底栏给的是 Home / Search / Reels / Shop / Profile
        // 这种，以前只认中文，一整排都认不出来 → 全部回退原生位图，缩小之后发糊，
        // 用户看到的就是「主页那格图标不对」。
        String low = s.toLowerCase(Locale.ROOT);

        if (s.contains("购物车") || s.contains("购物袋") || s.contains("商城")
                || s.contains("超市") || s.contains("买菜") || s.contains("百亿")
                || s.contains("商店")
                // 小红书那个就是光秃秃的「购物」两个字；写死成购物车/购物袋会漏。
                || s.contains("购物")
                || low.equals("shop") || low.equals("store")) return CART;
        if (s.contains("领券") || s.contains("优惠") || s.contains("卡券")
                || s.contains("权益") || s.contains("券")) return TICKET;
        if (s.contains("个人中心") || s.contains("我的") || s.contains("我的淘宝")
                || s.equals("我") || s.contains("账号") || s.contains("我的闲鱼")
                || s.contains("个人主页") || low.equals("profile") || low.equals("me")
                || low.equals("account") || low.equals("you")) return ME;
        // 「朋友 / 好友」是两个人：抖音第二格、IG 的 following 都是这颗。
        if (s.contains("朋友") || s.contains("好友") || s.contains("关注的人")
                || low.equals("friends") || low.equals("following")
                || low.contains("people")) return PEOPLE;
        if (s.contains("消息") || s.contains("聊天") || s.contains("私信")
                || s.contains("会话") || s.contains("通讯录") || s.contains("联系人")
                || low.equals("messages") || low.equals("direct")
                || low.contains("inbox") || low.equals("chat")) return MSG;
        if (s.contains("搜索") || s.contains("探索") || s.contains("查找")
                || s.contains("搜") || low.equals("search") || low.equals("explore")) return SEARCH;
        if (s.contains("发布") || s.contains("创作") || s.contains("拍摄")
                || s.contains("发帖") || s.contains("加号") || s.equals("＋") || s.equals("+")
                // 闲鱼中间那颗是「卖闲置」：以前不认，于是被当成普通格子，
                // 既拆不掉原生那颗按钮、也不会画成加号（用户报的「卖闲置又出现了」）。
                || s.contains("闲置") || s.contains("卖")
                || low.equals("create") || low.equals("post") || low.equals("sell")) return PLUS;
        // 拼多多的第二格叫「推荐」，其实就是多多视频：先按视频画，
        // 不然会落到「关注 / 推荐」那颗星上，和原生对不上。
        if (s.contains("推荐")) return VIDEO;
        if (s.contains("视频") || s.contains("短视频") || s.contains("Shorts")
                || s.contains("Reels") || s.contains("reels") || s.contains("放映")
                || s.contains("番剧") || s.contains("影视")) return VIDEO;
        if (s.contains("订阅") || s.contains("通知") || s.contains("提醒")
                || low.contains("activity") || low.contains("notification")
                || low.contains("likes")) return BELL;
        if (s.contains("榜单") || s.contains("排行") || s.contains("热榜")
                || s.contains("资讯") || s.contains("同城")) return LIST;
        if (s.contains("关注") || s.contains("推荐")) return STAR;
        if (s.contains("会玩") || s.contains("社区") || s.contains("动态")
                || s.contains("广场") || s.contains("圈子") || s.contains("发现")) return COMPASS;
        if (s.contains("逛逛") || s.contains("分类") || s.contains("全部")) return GRID_DOTS;
        // 得物第二格「购买」是商城入口，以前被归到「首页」那颗房子上，
        // 就是用户说的「图标哪里不合适」。现在归购物袋。
        if (s.contains("购买") || s.contains("好物")) return BAG;
        if (s.contains("闲鱼") || s.contains("得物")
                || s.contains("首页") || s.contains("主页")
                || s.contains("home") || s.contains("Home")) return HOME;
        if (s.contains("直播") || s.contains("开播")) return FIRE;
        return -1;
    }

    /** 优先用语义，语义认不出来时按下标给一个「像底栏」的兜底（首页/视频/消息/我的…）。 */
    private static int kindByIndex(int index) {
        switch (index) {
            case 0: return HOME;
            case 1: return VIDEO;
            case 2: return MSG;
            case 3: return ME;
            default: return STAR;
        }
    }

    /**
     * @param label   格子上的文字（可为 null）
     * @param index   格子下标（语义认不出来时用）
     * @param density 屏幕密度
     * @return 位图；返回 null 表示这套里没有对应的语义，调用方用宿主原生图标
     */
    static synchronized Bitmap of(String label, int index, float density) {
        int kind = kindOf(label);
        if (kind < 0) {
            // 名字一个都认不出来时（全是被混淆成空字的格子）不硬塞一套通用图标 ——
            // 那样只会和原生对不上。留 null 让调用方回退原生位图。
            return null;
        }
        int px = (int) (GRID * Math.max(2f, density));
        if (px < 64) px = 64;
        if (px > 192) px = 192;
        if (px != cacheSize) {
            for (int i = 0; i < CACHE.length; i++) CACHE[i] = null;
            cacheSize = px;
        }
        Bitmap cached = CACHE[kind];
        if (cached != null && !cached.isRecycled()) return cached;
        Bitmap b = draw(kind, px);
        CACHE[kind] = b;
        return b;
    }

    private static Bitmap draw(int kind, int size) {
        Bitmap b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        float k = size / GRID;

        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(Color.BLACK);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.85f * k);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);

        switch (kind) {
            case HOME: home(c, p, k); break;
            case VIDEO: video(c, p, k); break;
            case MSG: msg(c, p, k); break;
            case ME: me(c, p, k); break;
            case SEARCH: search(c, p, k); break;
            case PLUS: plus(c, p, k); break;
            case CART: cart(c, p, k); break;
            case BAG: bag(c, p, k); break;
            case COMPASS: compass(c, p, k); break;
            case BELL: bell(c, p, k); break;
            case LIST: list(c, p, k); break;
            case TICKET: ticket(c, p, k); break;
            case FIRE: fire(c, p, k); break;
            case STAR: star(c, p, k); break;
            case PEOPLE: people(c, p, k); break;
            default: gridDots(c, p, k); break;
        }
        return b;
    }

    private static Path path() {
        return new Path();
    }

    // ---------------------------------------------------------------- 逐个图标

    private static void home(Canvas c, Paint p, float k) {
        Path ph = path();
        ph.moveTo(4f * k, 10.6f * k);
        ph.lineTo(12f * k, 4.2f * k);
        ph.lineTo(20f * k, 10.6f * k);
        ph.lineTo(20f * k, 19f * k);
        ph.quadTo(20f * k, 20f * k, 19f * k, 20f * k);
        ph.lineTo(5f * k, 20f * k);
        ph.quadTo(4f * k, 20f * k, 4f * k, 19f * k);
        ph.close();
        c.drawPath(ph, p);
        Path door = path();
        door.moveTo(9.6f * k, 20f * k);
        door.lineTo(9.6f * k, 14.2f * k);
        door.lineTo(14.4f * k, 14.2f * k);
        door.lineTo(14.4f * k, 20f * k);
        c.drawPath(door, p);
    }

    private static void video(Canvas c, Paint p, float k) {
        RectF r = new RectF(3.4f * k, 5f * k, 20.6f * k, 19f * k);
        c.drawRoundRect(r, 4f * k, 4f * k, p);
        Path tri = path();
        tri.moveTo(10.2f * k, 9.2f * k);
        tri.lineTo(15.4f * k, 12f * k);
        tri.lineTo(10.2f * k, 14.8f * k);
        tri.close();
        c.drawPath(tri, p);
    }

    private static void msg(Canvas c, Paint p, float k) {
        RectF r = new RectF(3.4f * k, 4.6f * k, 20.6f * k, 16f * k);
        c.drawRoundRect(r, 3.6f * k, 3.6f * k, p);
        Path tail = path();
        tail.moveTo(8.4f * k, 16f * k);
        tail.lineTo(8.4f * k, 19.8f * k);
        tail.lineTo(12.6f * k, 16f * k);
        c.drawPath(tail, p);
    }

    private static void me(Canvas c, Paint p, float k) {
        c.drawCircle(12f * k, 8.2f * k, 3.4f * k, p);
        Path ph = path();
        ph.moveTo(5f * k, 20.2f * k);
        ph.quadTo(5.6f * k, 14.6f * k, 12f * k, 14.6f * k);
        ph.quadTo(18.4f * k, 14.6f * k, 19f * k, 20.2f * k);
        c.drawPath(ph, p);
    }

    /** 两个人：抖音「朋友」、IG「关注的人」。和前几颗同一套线宽。 */
    private static void people(Canvas c, Paint p, float k) {
        c.drawCircle(8.6f * k, 8.4f * k, 3.0f * k, p);
        Path a = path();
        a.moveTo(2.8f * k, 19.4f * k);
        a.quadTo(3.8f * k, 14.4f * k, 8.6f * k, 14.4f * k);
        a.quadTo(12.4f * k, 14.4f * k, 13.2f * k, 17.2f * k);
        c.drawPath(a, p);
        c.drawCircle(16.4f * k, 9.4f * k, 2.6f * k, p);
        Path b = path();
        b.moveTo(12.6f * k, 19.4f * k);
        b.quadTo(13.6f * k, 15.2f * k, 16.4f * k, 15.2f * k);
        b.quadTo(19.6f * k, 15.2f * k, 20.4f * k, 19.4f * k);
        c.drawPath(b, p);
    }

    private static void search(Canvas c, Paint p, float k) {
        c.drawCircle(10.8f * k, 10.8f * k, 6.2f * k, p);
        Path ph = path();
        ph.moveTo(15.4f * k, 15.4f * k);
        ph.lineTo(19.8f * k, 19.8f * k);
        c.drawPath(ph, p);
    }

    private static void plus(Canvas c, Paint p, float k) {
        RectF r = new RectF(3.6f * k, 3.6f * k, 20.4f * k, 20.4f * k);
        c.drawRoundRect(r, 5.4f * k, 5.4f * k, p);
        Path ph = path();
        ph.moveTo(12f * k, 8.6f * k);
        ph.lineTo(12f * k, 15.4f * k);
        ph.moveTo(8.6f * k, 12f * k);
        ph.lineTo(15.4f * k, 12f * k);
        c.drawPath(ph, p);
    }

    private static void cart(Canvas c, Paint p, float k) {
        Path ph = path();
        ph.moveTo(3f * k, 5.6f * k);
        ph.lineTo(5.8f * k, 5.6f * k);
        ph.lineTo(8.4f * k, 15.6f * k);
        ph.lineTo(17.2f * k, 15.6f * k);
        ph.lineTo(19.6f * k, 8.2f * k);
        ph.lineTo(6.6f * k, 8.2f * k);
        c.drawPath(ph, p);
        c.drawCircle(9.4f * k, 19f * k, 1.4f * k, p);
        c.drawCircle(16.4f * k, 19f * k, 1.4f * k, p);
    }

    private static void bag(Canvas c, Paint p, float k) {
        Path ph = path();
        ph.moveTo(5.2f * k, 7.8f * k);
        ph.lineTo(18.8f * k, 7.8f * k);
        ph.lineTo(19.8f * k, 20f * k);
        ph.lineTo(4.2f * k, 20f * k);
        ph.close();
        c.drawPath(ph, p);
        Path handle = path();
        handle.moveTo(9f * k, 7.8f * k);
        handle.lineTo(9f * k, 6.2f * k);
        handle.quadTo(9f * k, 3.4f * k, 12f * k, 3.4f * k);
        handle.quadTo(15f * k, 3.4f * k, 15f * k, 6.2f * k);
        handle.lineTo(15f * k, 7.8f * k);
        c.drawPath(handle, p);
    }

    private static void compass(Canvas c, Paint p, float k) {
        c.drawCircle(12f * k, 12f * k, 8f * k, p);
        Path needle = path();
        needle.moveTo(15.2f * k, 8.8f * k);
        needle.lineTo(13.4f * k, 13.4f * k);
        needle.lineTo(8.8f * k, 15.2f * k);
        needle.lineTo(10.6f * k, 10.6f * k);
        needle.close();
        c.drawPath(needle, p);
    }

    private static void bell(Canvas c, Paint p, float k) {
        Path ph = path();
        ph.moveTo(12f * k, 3.8f * k);
        ph.quadTo(16.6f * k, 3.8f * k, 16.6f * k, 9.2f * k);
        ph.lineTo(16.6f * k, 12.8f * k);
        ph.lineTo(18.6f * k, 16.4f * k);
        ph.lineTo(5.4f * k, 16.4f * k);
        ph.lineTo(7.4f * k, 12.8f * k);
        ph.lineTo(7.4f * k, 9.2f * k);
        ph.quadTo(7.4f * k, 3.8f * k, 12f * k, 3.8f * k);
        ph.close();
        c.drawPath(ph, p);
        Path clap = path();
        clap.moveTo(10f * k, 18.8f * k);
        clap.quadTo(12f * k, 20.6f * k, 14f * k, 18.8f * k);
        c.drawPath(clap, p);
    }

    private static void list(Canvas c, Paint p, float k) {
        Path ph = path();
        ph.moveTo(5f * k, 6.8f * k);
        ph.lineTo(19f * k, 6.8f * k);
        ph.moveTo(5f * k, 12f * k);
        ph.lineTo(19f * k, 12f * k);
        ph.moveTo(5f * k, 17.2f * k);
        ph.lineTo(13.8f * k, 17.2f * k);
        c.drawPath(ph, p);
    }

    private static void ticket(Canvas c, Paint p, float k) {
        RectF r = new RectF(3f * k, 6.2f * k, 21f * k, 17.8f * k);
        c.drawRoundRect(r, 2.6f * k, 2.6f * k, p);
        Path ph = path();
        ph.moveTo(14.4f * k, 6.2f * k);
        ph.lineTo(14.4f * k, 17.8f * k);
        c.drawPath(ph, p);
        Path dash = path();
        dash.moveTo(8.4f * k, 9.6f * k);
        dash.lineTo(10.8f * k, 9.6f * k);
        dash.moveTo(8.4f * k, 12f * k);
        dash.lineTo(10.8f * k, 12f * k);
        dash.moveTo(8.4f * k, 14.4f * k);
        dash.lineTo(10.8f * k, 14.4f * k);
        c.drawPath(dash, p);
    }

    private static void fire(Canvas c, Paint p, float k) {
        Path ph = path();
        ph.moveTo(12f * k, 3.6f * k);
        ph.quadTo(16.4f * k, 8.4f * k, 16.4f * k, 12.4f * k);
        ph.quadTo(16.4f * k, 17.4f * k, 12f * k, 19.6f * k);
        ph.quadTo(7.6f * k, 17.4f * k, 7.6f * k, 12.4f * k);
        ph.quadTo(7.6f * k, 9.4f * k, 10.4f * k, 7.4f * k);
        c.drawPath(ph, p);
        Path inner = path();
        inner.moveTo(12f * k, 12.2f * k);
        inner.quadTo(14f * k, 14.2f * k, 12.6f * k, 16.8f * k);
        inner.quadTo(11f * k, 15.6f * k, 12f * k, 12.2f * k);
        c.drawPath(inner, p);
    }

    private static void star(Canvas c, Paint p, float k) {
        Path ph = path();
        ph.moveTo(12f * k, 4f * k);
        ph.lineTo(14.3f * k, 9.3f * k);
        ph.lineTo(20f * k, 10f * k);
        ph.lineTo(15.8f * k, 13.9f * k);
        ph.lineTo(17f * k, 19.6f * k);
        ph.lineTo(12f * k, 16.8f * k);
        ph.lineTo(7f * k, 19.6f * k);
        ph.lineTo(8.2f * k, 13.9f * k);
        ph.lineTo(4f * k, 10f * k);
        ph.lineTo(9.7f * k, 9.3f * k);
        ph.close();
        c.drawPath(ph, p);
    }

    private static void gridDots(Canvas c, Paint p, float k) {
        float gap = 6.4f * k;
        for (int r = 0; r < 2; r++) {
            for (int col = 0; col < 2; col++) {
                RectF rr = new RectF(
                        5.2f * k + col * gap, 5.2f * k + r * gap,
                        5.2f * k + col * gap + 4.6f * k, 5.2f * k + r * gap + 4.6f * k);
                c.drawRoundRect(rr, 1.6f * k, 1.6f * k, p);
            }
        }
    }
}
