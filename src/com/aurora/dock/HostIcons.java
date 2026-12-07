package com.aurora.dock;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RectF;

import java.util.Locale;

/**
 * Dock 图标：**全部自绘**，一格两套（未点击线性 / 点击实心）。
 *
 * 用户 0.1.27 的要求：所有宿主的图标都由我们自己按原生样式画，不再从宿主底栏截图取图。
 * 理由也是现成的：截下来的原生图各家线宽/圆角/大小都不一样，缩到 24dp 常常发虚、
 * 缺角、还带宿主的过渡帧；摆在一排里明显不是一套。自绘之后：
 *
 *   · 形状按各家原生那一颗的真实语义画（房子 / 双气泡 / 通讯录 / 指南针 / 购物车 / 铃铛 …）；
 *   · 24 单位网格、1.9 描边、圆头圆角，所有宿主同一套笔画；
 *   · 位图只画成纯黑，颜色交给渲染层：
 *       未点击 —— 跟玻璃内容色（深色模式浅白、浅色模式深黑）
 *       已点击 —— 宿主强调色
 *       长按拖动 —— 高亮跟着手指走，拎起来那一格同样是强调色
 *
 * 形状选择顺序：① 宿主固定顺序表（原生底栏顺序是稳定的）→ ② 格子文字语义 → ③ 按下标兜底。
 * 三条都认不出来时才返回 null（调用方不画图标，只留文字），绝不塞一个对不上的图。
 */
final class HostIcons {

    private static final float GRID = 24f;
    /** 描边宽度：24 网格里 1.9，和各家原生图标的视觉重量接近。 */
    private static final float STROKE = 1.9f;

    // ------------------------------------------------------------------ 形状表

    private static final int HOME = 0;
    /** 微信那两颗叠着的对话气泡。 */
    private static final int WECHAT = 1;
    /** 通讯录：一本带书脊的本子 + 封面上的人。 */
    private static final int CONTACTS = 2;
    private static final int DISCOVER = 3;
    private static final int PERSON = 4;
    private static final int PEOPLE = 5;
    private static final int CHAT = 6;
    /** 播放：横的圆角矩形 + 三角（逛逛 / 视频 / 推荐）。 */
    private static final int VIDEO = 7;
    /** Shorts：竖的播放键。 */
    private static final int SHORTS = 8;
    private static final int CART = 9;
    private static final int BAG = 10;
    private static final int PLUS = 11;
    private static final int BELL = 12;
    private static final int STAR = 13;
    private static final int GRID4 = 14;
    private static final int SEARCH = 15;
    private static final int TICKET = 16;
    private static final int FLAME = 17;
    private static final int LIST = 18;
    /** YouTube「订阅」：矩形里一个播放三角，上面两条短横线。 */
    private static final int SUBSCRIBE = 19;
    /** YouTube「资料库」：两个叠起来的矩形 + 右上角播放三角。 */
    private static final int LIBRARY = 20;
    /** 小红书中间那颗＋：实心圆角方块 + 白加号（不是圆圈）。 */
    private static final int PLUS_SQUARE = 21;
    private static final int KINDS = 22;

    /** [形状][0 = 未点击线性 · 1 = 点击实心] */
    private static final Bitmap[][] CACHE = new Bitmap[KINDS][2];
    private static int cacheSize = 0;

    private HostIcons() {
    }

    // ------------------------------------------------------------------ 对外

    /** 未点击（线性）。 */
    static Bitmap line(String pkg, String label, int index, int count, float density) {
        return bitmap(pkg, label, index, count, density, false);
    }

    /** 点击 / 拖动高亮（实心）。 */
    static Bitmap fill(String pkg, String label, int index, int count, float density) {
        return bitmap(pkg, label, index, count, density, true);
    }

    private static synchronized Bitmap bitmap(String pkg, String label, int index, int count,
                                              float density, boolean filled) {
        // ① 内建的原生图标资源（形状取自官方包，颜色由渲染层给）。
        Bitmap asset = NativeAssets.icon(pkg, index, count, density, filled);
        if (asset != null) return asset;
        int kind = kindOf(pkg, label, index, count);
        if (kind < 0) return null;
        // 按显示尺寸的 2 倍以上栅格化：缩到 24dp 时边缘才干净。
        int px = (int) (GRID * Math.max(3f, density * 2f));
        if (px < 96) px = 96;
        if (px > 256) px = 256;
        if (px != cacheSize) {
            // 只丢引用，绝不 recycle：Compose 那边还握着上一批 ImageBitmap 的包装。
            for (int i = 0; i < KINDS; i++) {
                CACHE[i][0] = null;
                CACHE[i][1] = null;
            }
            cacheSize = px;
        }
        Bitmap cached = CACHE[kind][filled ? 1 : 0];
        if (cached != null && !cached.isRecycled()) return cached;
        Bitmap b = draw(kind, px, filled);
        CACHE[kind][filled ? 1 : 0] = b;
        return b;
    }

    /**
     * 这个格子画什么形状。
     *
     * @return -1 表示认不出来（调用方不画图标）
     */
    static int kindOf(String pkg, String label, int index, int count) {
        // ① 宿主固定表：原生底栏顺序稳定，比任何猜测都准。
        int byHost = byHost(pkg, index, count);
        // ② 文字语义：宿主改版换了顺序时，以它自己写的字为准。
        int byText = byText(pkg, label);
        if (byText >= 0) {
            // 「我的」永远在最后一格；「首页」永远在第一格 —— 这两条压过一切，
            // 避免「我的淘宝」被判成购物、或者角标数字把首页认成别的。
            if (byText == PERSON && byHost >= 0 && byHost != PERSON && count > 1
                    && index != count - 1) {
                return byHost;
            }
            return byText;
        }
        if (byHost >= 0) return byHost;
        return byIndex(index, count);
    }

    /**
     * 各宿主底栏的固定顺序（按真实原生底栏）。
     *
     * count 对不上时（宿主改版多/少一格）按比例取，不会整排错位。
     */
    private static int byHost(String pkg, int index, int count) {
        String p = pkg == null ? "" : pkg;
        int[] table;
        if (Hosts.WX.equals(p)) {
            // Chats / Contacts / Discover / Me
            table = new int[]{WECHAT, CONTACTS, DISCOVER, PERSON};
        } else if (Hosts.QQ.equals(p)) {
            // 消息 / 联系人 / 动态 / 我的（联系人那颗是两个人）
            table = new int[]{CHAT, PEOPLE, STAR, PERSON};
        } else if (Hosts.YT.equals(p)) {
            // Home / Shorts / ＋ / Subscriptions / Library —— 是五格，不是四格
            table = new int[]{HOME, SHORTS, PLUS, SUBSCRIBE, LIBRARY};
        } else if (Hosts.XHS.equals(p)) {
            // 首页 / 热门 / ＋ / 消息 / 我 —— 第二格是「热门」，不是购物
            table = new int[]{HOME, FLAME, PLUS_SQUARE, CHAT, PERSON};
        } else if (Hosts.TAOBAO.equals(p)) {
            // 首页 / 逛逛 / 消息 / 购物车 / 我的淘宝
            table = new int[]{HOME, VIDEO, CHAT, CART, PERSON};
        } else if (Hosts.PDD.equals(p)) {
            // 首页 / 推荐（多多视频）/ 聊天 / 个人中心
            table = new int[]{HOME, VIDEO, CHAT, PERSON};
        } else if (Hosts.DEWU.equals(p)) {
            // 得物 / 购买 / 社区 / 我
            table = new int[]{HOME, BAG, DISCOVER, PERSON};
        } else {
            return -1;
        }
        if (index < 0) return -1;
        if (count == table.length) return table[index];
        if (count <= 0) return -1;
        int at = (int) ((long) index * table.length / count);
        return table[Math.min(table.length - 1, Math.max(0, at))];
    }

    /** 按格子文字认语义，认不出返回 -1。 */
    private static int byText(String pkg, String label) {
        if (label == null) return -1;
        String s = label.trim();
        if (s.isEmpty()) return -1;
        String low = s.toLowerCase(Locale.ROOT);

        // 更具体的先判，否则「我的购物车」会被判成「我的」。
        if (s.contains("购物车") || s.contains("购物袋") || s.contains("买菜")
                || low.equals("cart")) return CART;
        if (s.contains("购物") || s.contains("商城") || s.contains("超市") || s.contains("商店")
                || low.equals("shop") || low.equals("store")) {
            return Hosts.XHS.equals(pkg) ? CART : BAG;
        }
        if (s.contains("领券") || s.contains("优惠") || s.contains("卡券")
                || s.contains("权益") || s.contains("券")) return TICKET;
        // 微信的通讯录是「人像 + 右侧两条横线」，QQ 的「联系人」是两个人，形状不一样。
        if (s.contains("通讯录")) return CONTACTS;
        if (s.contains("联系人") || low.equals("contacts")) {
            return Hosts.WX.equals(pkg) ? CONTACTS : PEOPLE;
        }
        if (s.contains("微信")) return WECHAT;
        if (s.contains("发现") || s.contains("探索") || s.contains("社区")
                || s.contains("广场") || s.contains("会玩")
                || low.equals("discover") || low.equals("explore")) return DISCOVER;
        if (s.contains("消息") || s.contains("聊天") || s.contains("私信")
                || s.contains("会话") || low.equals("messages") || low.equals("direct")
                || low.equals("chat") || low.equals("chats") || low.equals("inbox")) return CHAT;
        if (s.contains("朋友") || s.contains("好友")
                || low.equals("friends") || low.equals("following")) return PEOPLE;
        // YouTube「订阅」不是铃铛：矩形里一个播放三角，上面两条短横线。
        if (s.contains("订阅") || low.equals("subscriptions") || low.equals("subscribe")) {
            return SUBSCRIBE;
        }
        if (low.equals("library") || s.contains("资料库") || s.contains("媒体库")) return LIBRARY;
        if (s.contains("通知") || s.contains("提醒") || low.equals("notifications")) return BELL;
        if (s.contains("shorts") || s.contains("Shorts")) return SHORTS;
        if (s.contains("热门") || s.contains("热搜") || s.contains("热榜")
                || s.contains("直播") || s.contains("开播")) return FLAME;
        if (s.contains("视频") || s.contains("逛逛") || s.contains("推荐")
                || s.contains("放映") || s.contains("影视")
                || low.equals("reels") || low.equals("video")) return VIDEO;
        if (s.contains("搜索") || low.equals("search")) return SEARCH;
        if (s.contains("发布") || s.contains("创作") || s.contains("拍摄") || s.contains("发帖")
                || s.contains("卖闲置") || s.equals("＋") || s.equals("+")
                || low.equals("create") || low.equals("post") || low.equals("sell")) {
            return Hosts.XHS.equals(pkg) ? PLUS_SQUARE : PLUS;
        }
        if (s.contains("动态") || s.contains("关注")) return STAR;
        if (s.contains("榜单") || s.contains("排行") || s.contains("资讯")
                || s.contains("同城")) return LIST;
        if (s.contains("分类") || s.contains("全部") || s.contains("宫格")) return GRID4;
        // 「我的 / 我 / 个人中心」放最后：上面那些更具体的都判完了。
        if (s.contains("我的") || s.equals("我") || s.contains("个人中心") || s.contains("账号")
                || s.contains("个人主页") || low.equals("me") || low.equals("profile")
                || low.equals("you") || low.equals("account")) return PERSON;
        // 得物第二格「购买」是商城入口，归购物袋。
        if (s.contains("购买") || s.contains("好物")) return BAG;
        if (s.contains("首页") || s.contains("主页") || s.contains("得物") || s.contains("闲鱼")
                || low.equals("home")) return HOME;
        return -1;
    }

    /** 最后兜底：第一格房子、最后一格「我」，五格中间那颗通常是发布键。 */
    private static int byIndex(int index, int count) {
        if (index < 0) return -1;
        if (index == 0) return HOME;
        if (count > 1 && index == count - 1) return PERSON;
        if (count >= 5 && index == 2) return PLUS;
        switch (index) {
            case 1: return VIDEO;
            case 2: return CHAT;
            case 3: return count > 4 ? CART : STAR;
            default: return STAR;
        }
    }

    // ------------------------------------------------------------------ 画

    private static Bitmap draw(int kind, int size, boolean filled) {
        Bitmap b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        float k = size / GRID;

        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(Color.BLACK);
        p.setStyle(filled ? Paint.Style.FILL : Paint.Style.STROKE);
        p.setStrokeWidth(STROKE * k);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);

        switch (kind) {
            case HOME: home(c, p, k, filled); break;
            case WECHAT: wechat(c, p, k, filled); break;
            case CONTACTS: contacts(c, p, k, filled); break;
            case DISCOVER: discover(c, p, k, filled); break;
            case PERSON: person(c, p, k, filled); break;
            case PEOPLE: people(c, p, k, filled); break;
            case CHAT: chat(c, p, k, filled); break;
            case VIDEO: video(c, p, k, filled); break;
            case SHORTS: shorts(c, p, k, filled); break;
            case CART: cart(c, p, k, filled); break;
            case BAG: bag(c, p, k, filled); break;
            case PLUS: plus(c, p, k, filled); break;
            case BELL: bell(c, p, k, filled); break;
            case STAR: star(c, p, k, filled); break;
            case GRID4: grid4(c, p, k, filled); break;
            case SEARCH: search(c, p, k, filled); break;
            case TICKET: ticket(c, p, k, filled); break;
            case FLAME: flame(c, p, k, filled); break;
            case SUBSCRIBE: subscribe(c, p, k, filled); break;
            case LIBRARY: library(c, p, k, filled); break;
            case PLUS_SQUARE: plusSquare(c, p, k, filled); break;
            default: listIcon(c, p, k, filled); break;
        }
        return b;
    }

    /** 实心版里挖掉一块（细节线、内部图形）。 */
    private static Paint clear() {
        Paint clear = new Paint(Paint.ANTI_ALIAS_FLAG);
        clear.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
        clear.setStrokeCap(Paint.Cap.ROUND);
        clear.setStrokeJoin(Paint.Join.ROUND);
        return clear;
    }

    // ---------------------------------------------------------------- 房子

    private static void home(Canvas c, Paint p, float k, boolean filled) {
        if (filled) {
            Path body = new Path();
            body.moveTo(12f * k, 2.9f * k);
            body.lineTo(21.4f * k, 10.9f * k);
            body.lineTo(21.4f * k, 21.0f * k);
            body.lineTo(2.6f * k, 21.0f * k);
            body.lineTo(2.6f * k, 10.9f * k);
            body.close();
            c.drawPath(body, p);
            // 门洞挖空：实心房子中间留一扇门，才认得出是「首页」。
            Paint cl = clear();
            Path door = new Path();
            door.moveTo(9.6f * k, 21.0f * k);
            door.lineTo(9.6f * k, 14.8f * k);
            door.lineTo(14.4f * k, 14.8f * k);
            door.lineTo(14.4f * k, 21.0f * k);
            door.close();
            c.drawPath(door, cl);
        } else {
            Path roof = new Path();
            roof.moveTo(3.1f * k, 10.8f * k);
            roof.lineTo(12f * k, 3.2f * k);
            roof.lineTo(20.9f * k, 10.8f * k);
            c.drawPath(roof, p);
            Path wall = new Path();
            wall.moveTo(5.2f * k, 9.4f * k);
            wall.lineTo(5.2f * k, 20.4f * k);
            wall.lineTo(18.8f * k, 20.4f * k);
            wall.lineTo(18.8f * k, 9.4f * k);
            c.drawPath(wall, p);
            Path door = new Path();
            door.moveTo(9.8f * k, 20.4f * k);
            door.lineTo(9.8f * k, 14.4f * k);
            door.lineTo(14.2f * k, 14.4f * k);
            door.lineTo(14.2f * k, 20.4f * k);
            c.drawPath(door, p);
        }
    }

    // ---------------------------------------------------------------- 微信

    private static void wechat(Canvas c, Paint p, float k, boolean filled) {
        RectF back = new RectF(2.6f * k, 3.4f * k, 17.2f * k, 14.0f * k);
        RectF front = new RectF(10.0f * k, 10.2f * k, 21.4f * k, 19.4f * k);
        float rBack = 4.6f * k;
        float rFront = 4.0f * k;

        if (filled) {
            c.drawRoundRect(back, rBack, rBack, p);
            // 小尾巴（实心版也要有，否则点开之后图标矮一截）
            Path tail = new Path();
            tail.moveTo(5.4f * k, 13.2f * k);
            tail.lineTo(4.8f * k, 17.4f * k);
            tail.lineTo(9.4f * k, 13.9f * k);
            tail.close();
            c.drawPath(tail, p);
            // 两个气泡之间留一道缝：在后面的气泡上挖一个「比前面那颗大一圈」的洞，
            // 再把前面那颗原尺寸画上去 —— 缝在，前面的气泡也不缩水。
            Paint gap = clear();
            gap.setStyle(Paint.Style.FILL);
            float g = 1.25f * k;
            RectF hole = new RectF(front.left - g, front.top - g,
                    front.right + g, front.bottom + g);
            c.drawRoundRect(hole, rFront + g, rFront + g, gap);
            c.drawRoundRect(front, rFront, rFront, p);
            // 后面的气泡里漏出几个点，实心也不至于糊成一团。
            Paint dot = clear();
            dot.setStyle(Paint.Style.FILL);
            c.drawCircle(5.8f * k, 8.6f * k, 1.0f * k, dot);
            c.drawCircle(9.9f * k, 8.6f * k, 1.0f * k, dot);
            c.drawCircle(14.0f * k, 8.6f * k, 1.0f * k, dot);
        } else {
            c.drawRoundRect(back, rBack, rBack, p);
            // 小尾巴
            Path tail = new Path();
            tail.moveTo(5.6f * k, 13.4f * k);
            tail.lineTo(5.0f * k, 17.4f * k);
            tail.lineTo(9.4f * k, 14.0f * k);
            c.drawPath(tail, p);
            c.drawRoundRect(front, rFront, rFront, p);
            Paint dot = dotPaint(p);
            c.drawCircle(13.4f * k, 14.8f * k, 0.85f * k, dot);
            c.drawCircle(17.6f * k, 14.8f * k, 0.85f * k, dot);
        }
    }

    /** 把描边画笔复制成实心点用的画笔（线性版里的三个小点）。 */
    private static Paint dotPaint(Paint src) {
        Paint d = new Paint(src);
        d.setStyle(Paint.Style.FILL);
        return d;
    }

    // -------------------------------------------------------------- 通讯录

    private static void contacts(Canvas c, Paint p, float k, boolean filled) {
        // 微信「通讯录」：左边一个人像，右边两条横线（联系人列表）。
        // 0.1.27 之前画成「本子 + 人」是错的，对着商店截图核过：原生就是人像 + 两条线。
        if (filled) {
            c.drawCircle(8.0f * k, 8.2f * k, 3.6f * k, p);
            Path body = new Path();
            body.moveTo(2.2f * k, 19.6f * k);
            body.quadTo(3.0f * k, 13.4f * k, 8.0f * k, 13.4f * k);
            body.quadTo(13.0f * k, 13.4f * k, 13.8f * k, 19.6f * k);
            body.close();
            c.drawPath(body, p);
            Paint s = new Paint(p);
            s.setStyle(Paint.Style.STROKE);
            s.setStrokeWidth(STROKE * k);
            c.drawLine(16.0f * k, 9.4f * k, 21.4f * k, 9.4f * k, s);
            c.drawLine(16.0f * k, 14.6f * k, 21.4f * k, 14.6f * k, s);
        } else {
            c.drawCircle(8.0f * k, 8.2f * k, 3.3f * k, p);
            Path body = new Path();
            body.moveTo(2.8f * k, 19.4f * k);
            body.quadTo(3.4f * k, 13.8f * k, 8.0f * k, 13.8f * k);
            body.quadTo(12.6f * k, 13.8f * k, 13.2f * k, 19.4f * k);
            c.drawPath(body, p);
            c.drawLine(16.0f * k, 9.4f * k, 21.4f * k, 9.4f * k, p);
            c.drawLine(16.0f * k, 14.6f * k, 21.4f * k, 14.6f * k, p);
        }
    }

    // -------------------------------------------------------------- 指南针

    private static void discover(Canvas c, Paint p, float k, boolean filled) {
        c.drawCircle(12f * k, 12f * k, 8.6f * k, p);
        Path needle = new Path();
        needle.moveTo(15.8f * k, 8.2f * k);
        needle.lineTo(13.3f * k, 13.3f * k);
        needle.lineTo(8.2f * k, 15.8f * k);
        needle.lineTo(10.7f * k, 10.7f * k);
        needle.close();
        if (filled) {
            // 实心圆里把指针和中心挖出来，方向标才看得见。
            Paint cl = clear();
            cl.setStyle(Paint.Style.STROKE);
            cl.setStrokeWidth(1.7f * k);
            c.drawPath(needle, cl);
            Paint dot = clear();
            dot.setStyle(Paint.Style.FILL);
            c.drawCircle(12f * k, 12f * k, 1.3f * k, dot);
        } else {
            c.drawPath(needle, p);
        }
    }

    // ---------------------------------------------------------------- 人像

    private static void person(Canvas c, Paint p, float k, boolean filled) {
        if (filled) {
            c.drawCircle(12f * k, 8.0f * k, 3.8f * k, p);
            Path body = new Path();
            body.moveTo(3.4f * k, 21.0f * k);
            body.quadTo(4.4f * k, 13.4f * k, 12f * k, 13.4f * k);
            body.quadTo(19.6f * k, 13.4f * k, 20.6f * k, 21.0f * k);
            body.close();
            c.drawPath(body, p);
        } else {
            c.drawCircle(12f * k, 8.0f * k, 3.5f * k, p);
            Path body = new Path();
            body.moveTo(4.6f * k, 20.6f * k);
            body.quadTo(5.2f * k, 14.2f * k, 12f * k, 14.2f * k);
            body.quadTo(18.8f * k, 14.2f * k, 19.4f * k, 20.6f * k);
            c.drawPath(body, p);
        }
    }

    private static void people(Canvas c, Paint p, float k, boolean filled) {
        if (filled) {
            c.drawCircle(8.8f * k, 8.2f * k, 3.5f * k, p);
            Path a = new Path();
            a.moveTo(2.4f * k, 20.8f * k);
            a.quadTo(3.4f * k, 13.6f * k, 8.8f * k, 13.6f * k);
            a.quadTo(14.2f * k, 13.6f * k, 15.2f * k, 20.8f * k);
            a.close();
            c.drawPath(a, p);
            c.drawCircle(17.2f * k, 9.4f * k, 2.7f * k, p);
            Path b = new Path();
            b.moveTo(15.6f * k, 14.4f * k);
            b.quadTo(21.4f * k, 14.6f * k, 21.8f * k, 20.8f * k);
            b.lineTo(15.4f * k, 20.8f * k);
            b.close();
            c.drawPath(b, p);
        } else {
            c.drawCircle(8.8f * k, 8.2f * k, 3.1f * k, p);
            Path a = new Path();
            a.moveTo(3.0f * k, 20.6f * k);
            a.quadTo(3.8f * k, 14.0f * k, 8.8f * k, 14.0f * k);
            a.quadTo(13.8f * k, 14.0f * k, 14.6f * k, 20.6f * k);
            c.drawPath(a, p);
            c.drawCircle(17.0f * k, 9.4f * k, 2.6f * k, p);
            Path b = new Path();
            b.moveTo(15.4f * k, 14.8f * k);
            b.quadTo(21.0f * k, 14.4f * k, 21.4f * k, 20.6f * k);
            c.drawPath(b, p);
        }
    }

    // ---------------------------------------------------------------- 气泡

    private static void chat(Canvas c, Paint p, float k, boolean filled) {
        RectF box = new RectF(3.2f * k, 4.0f * k, 20.8f * k, 16.4f * k);
        float r = 4.2f * k;
        if (filled) {
            c.drawRoundRect(box, r, r, p);
            Path tail = new Path();
            tail.moveTo(7.4f * k, 15.4f * k);
            tail.lineTo(6.2f * k, 20.6f * k);
            tail.lineTo(12.6f * k, 16.4f * k);
            tail.close();
            c.drawPath(tail, p);
            Paint dot = clear();
            dot.setStyle(Paint.Style.FILL);
            c.drawCircle(8.2f * k, 10.2f * k, 1.0f * k, dot);
            c.drawCircle(12f * k, 10.2f * k, 1.0f * k, dot);
            c.drawCircle(15.8f * k, 10.2f * k, 1.0f * k, dot);
        } else {
            c.drawRoundRect(box, r, r, p);
            Path tail = new Path();
            tail.moveTo(7.6f * k, 16.2f * k);
            tail.lineTo(6.6f * k, 20.6f * k);
            tail.lineTo(12.6f * k, 16.6f * k);
            c.drawPath(tail, p);
            Paint d = dotPaint(p);
            c.drawCircle(8.2f * k, 10.2f * k, 0.85f * k, d);
            c.drawCircle(12f * k, 10.2f * k, 0.85f * k, d);
            c.drawCircle(15.8f * k, 10.2f * k, 0.85f * k, d);
        }
    }

    // ---------------------------------------------------------------- 播放

    private static void video(Canvas c, Paint p, float k, boolean filled) {
        RectF box = new RectF(3.0f * k, 5.0f * k, 21.0f * k, 19.0f * k);
        float r = 4.4f * k;
        c.drawRoundRect(box, r, r, p);
        Path tri = new Path();
        tri.moveTo(10.0f * k, 8.6f * k);
        tri.lineTo(15.8f * k, 12.0f * k);
        tri.lineTo(10.0f * k, 15.4f * k);
        tri.close();
        if (filled) {
            Paint cl = clear();
            cl.setStyle(Paint.Style.FILL);
            c.drawPath(tri, cl);
        } else {
            c.drawPath(tri, p);
        }
    }

    private static void shorts(Canvas c, Paint p, float k, boolean filled) {
        // YouTube Shorts：竖着的一颗播放键。
        RectF box = new RectF(6.0f * k, 2.8f * k, 18.0f * k, 21.2f * k);
        float r = 5.4f * k;
        c.drawRoundRect(box, r, r, p);
        Path tri = new Path();
        tri.moveTo(10.4f * k, 8.2f * k);
        tri.lineTo(15.2f * k, 12.0f * k);
        tri.lineTo(10.4f * k, 15.8f * k);
        tri.close();
        if (filled) {
            Paint cl = clear();
            cl.setStyle(Paint.Style.FILL);
            c.drawPath(tri, cl);
        } else {
            c.drawPath(tri, p);
        }
    }

    // ---------------------------------------------------------------- 购物

    private static void cart(Canvas c, Paint p, float k, boolean filled) {
        Path basket = new Path();
        basket.moveTo(2.8f * k, 4.2f * k);
        basket.lineTo(6.0f * k, 4.2f * k);
        basket.lineTo(8.3f * k, 14.8f * k);
        basket.lineTo(18.8f * k, 14.8f * k);
        basket.lineTo(20.8f * k, 7.4f * k);
        basket.lineTo(6.9f * k, 7.4f * k);
        if (filled) {
            Path solid = new Path();
            solid.moveTo(7.2f * k, 7.2f * k);
            solid.lineTo(21.2f * k, 7.2f * k);
            solid.lineTo(19.0f * k, 15.2f * k);
            solid.lineTo(8.1f * k, 15.2f * k);
            solid.close();
            c.drawPath(solid, p);
            Paint s = new Paint(p);
            s.setStyle(Paint.Style.STROKE);
            s.setStrokeWidth(STROKE * k);
            Path handle = new Path();
            handle.moveTo(2.8f * k, 4.2f * k);
            handle.lineTo(6.2f * k, 4.2f * k);
            handle.lineTo(7.2f * k, 7.2f * k);
            c.drawPath(handle, s);
        } else {
            c.drawPath(basket, p);
        }
        c.drawCircle(9.4f * k, 19.2f * k, 1.6f * k, p);
        c.drawCircle(17.8f * k, 19.2f * k, 1.6f * k, p);
    }

    private static void bag(Canvas c, Paint p, float k, boolean filled) {
        RectF box = new RectF(4.0f * k, 7.2f * k, 20.0f * k, 20.8f * k);
        float r = 2.8f * k;
        if (filled) {
            // 袋身填实，提手用实心描边画（不能 CLEAR：会把提手整条挖没，图标矮一截）。
            c.drawRoundRect(box, r, r, p);
            Paint s = new Paint(p);
            s.setStyle(Paint.Style.STROKE);
            s.setStrokeWidth(STROKE * k);
            Path handle = new Path();
            handle.moveTo(8.6f * k, 7.2f * k);
            handle.lineTo(8.6f * k, 6.4f * k);
            handle.quadTo(12f * k, 3.0f * k, 15.4f * k, 6.4f * k);
            handle.lineTo(15.4f * k, 7.2f * k);
            c.drawPath(handle, s);
        } else {
            c.drawRoundRect(box, r, r, p);
            Path handle = new Path();
            handle.moveTo(8.6f * k, 7.8f * k);
            handle.lineTo(8.6f * k, 6.4f * k);
            handle.quadTo(12f * k, 3.2f * k, 15.4f * k, 6.4f * k);
            handle.lineTo(15.4f * k, 7.8f * k);
            c.drawPath(handle, p);
        }
    }

    // ---------------------------------------------------------------- 加号

    private static void plus(Canvas c, Paint p, float k, boolean filled) {
        c.drawCircle(12f * k, 12f * k, 8.8f * k, p);
        if (filled) {
            Paint cl = clear();
            cl.setStyle(Paint.Style.STROKE);
            cl.setStrokeWidth(2.3f * k);
            c.drawLine(12f * k, 7.4f * k, 12f * k, 16.6f * k, cl);
            c.drawLine(7.4f * k, 12f * k, 16.6f * k, 12f * k, cl);
        } else {
            c.drawLine(12f * k, 7.6f * k, 12f * k, 16.4f * k, p);
            c.drawLine(7.6f * k, 12f * k, 16.4f * k, 12f * k, p);
        }
    }

    // ---------------------------------------------------------------- 铃铛

    private static void bell(Canvas c, Paint p, float k, boolean filled) {
        Path body = new Path();
        body.moveTo(5.0f * k, 16.4f * k);
        body.quadTo(6.4f * k, 15.0f * k, 6.4f * k, 10.6f * k);
        body.quadTo(6.4f * k, 5.2f * k, 12f * k, 5.2f * k);
        body.quadTo(17.6f * k, 5.2f * k, 17.6f * k, 10.6f * k);
        body.quadTo(17.6f * k, 15.0f * k, 19.0f * k, 16.4f * k);
        body.close();
        c.drawPath(body, p);
        if (filled) {
            Paint cl = clear();
            cl.setStyle(Paint.Style.STROKE);
            cl.setStrokeWidth(1.8f * k);
            Path tongue = new Path();
            tongue.moveTo(9.8f * k, 17.8f * k);
            tongue.quadTo(12f * k, 21.2f * k, 14.2f * k, 17.8f * k);
            c.drawPath(tongue, cl);
        } else {
            Path tongue = new Path();
            tongue.moveTo(9.9f * k, 18.0f * k);
            tongue.quadTo(12f * k, 21.0f * k, 14.1f * k, 18.0f * k);
            c.drawPath(tongue, p);
        }
    }

    // ---------------------------------------------------------------- 星 / 宫格

    private static void star(Canvas c, Paint p, float k, boolean filled) {
        Path s = new Path();
        for (int i = 0; i < 10; i++) {
            float rr = (i % 2 == 0) ? 8.6f : 3.8f;
            double ang = Math.toRadians(-90 + i * 36);
            float x = 12f + (float) (rr * Math.cos(ang));
            float y = 12.2f + (float) (rr * Math.sin(ang));
            if (i == 0) s.moveTo(x * k, y * k);
            else s.lineTo(x * k, y * k);
        }
        s.close();
        c.drawPath(s, p);
    }

    private static void grid4(Canvas c, Paint p, float k, boolean filled) {
        float s = 6.6f * k;
        float r = 1.9f * k;
        float gap = 7.4f * k;
        float[] xs = {3.4f * k, 3.4f * k + gap, 3.4f * k, 3.4f * k + gap};
        float[] ys = {3.4f * k, 3.4f * k, 3.4f * k + gap, 3.4f * k + gap};
        for (int i = 0; i < 4; i++) {
            c.drawRoundRect(new RectF(xs[i], ys[i], xs[i] + s, ys[i] + s), r, r, p);
        }
    }

    // ---------------------------------------------------------------- 搜索 / 券

    private static void search(Canvas c, Paint p, float k, boolean filled) {
        if (filled) {
            c.drawCircle(10.4f * k, 10.4f * k, 7.0f * k, p);
            Paint cl = clear();
            cl.setStyle(Paint.Style.STROKE);
            cl.setStrokeWidth(2.4f * k);
            c.drawCircle(10.4f * k, 10.4f * k, 3.6f * k, cl);
        } else {
            c.drawCircle(10.4f * k, 10.4f * k, 6.6f * k, p);
        }
        Path handle = new Path();
        handle.moveTo(15.4f * k, 15.4f * k);
        handle.lineTo(20.2f * k, 20.2f * k);
        c.drawPath(handle, p);
    }

    private static void ticket(Canvas c, Paint p, float k, boolean filled) {
        RectF box = new RectF(2.8f * k, 5.8f * k, 21.2f * k, 18.2f * k);
        float r = 3.0f * k;
        c.drawRoundRect(box, r, r, p);
        if (filled) {
            Paint cl = clear();
            cl.setStyle(Paint.Style.STROKE);
            cl.setStrokeWidth(1.7f * k);
            Path dash = new Path();
            dash.moveTo(14.4f * k, 5.8f * k);
            dash.lineTo(14.4f * k, 18.2f * k);
            dash.moveTo(7.6f * k, 9.4f * k);
            dash.lineTo(10.4f * k, 9.4f * k);
            dash.moveTo(7.6f * k, 12f * k);
            dash.lineTo(10.4f * k, 12f * k);
            dash.moveTo(7.6f * k, 14.6f * k);
            dash.lineTo(10.4f * k, 14.6f * k);
            c.drawPath(dash, cl);
        } else {
            Path ph = new Path();
            ph.moveTo(14.4f * k, 5.8f * k);
            ph.lineTo(14.4f * k, 18.2f * k);
            c.drawPath(ph, p);
            Path dash = new Path();
            dash.moveTo(7.6f * k, 9.4f * k);
            dash.lineTo(10.4f * k, 9.4f * k);
            dash.moveTo(7.6f * k, 12f * k);
            dash.lineTo(10.4f * k, 12f * k);
            dash.moveTo(7.6f * k, 14.6f * k);
            dash.lineTo(10.4f * k, 14.6f * k);
            c.drawPath(dash, p);
        }
    }

    // ---------------------------------------------------------------- 火 / 列表

    /** YouTube「订阅」：矩形（屏幕）+ 播放三角，上面两条短横线（列表）。 */
    private static void subscribe(Canvas c, Paint p, float k, boolean filled) {
        RectF box = new RectF(3.4f * k, 6.8f * k, 20.6f * k, 19.2f * k);
        float r = 2.6f * k;
        c.drawRoundRect(box, r, r, p);
        Path tri = new Path();
        tri.moveTo(9.8f * k, 10.6f * k);
        tri.lineTo(15.4f * k, 13.0f * k);
        tri.lineTo(9.8f * k, 15.4f * k);
        tri.close();
        if (filled) {
            Paint cl = clear();
            cl.setStyle(Paint.Style.FILL);
            c.drawPath(tri, cl);
            Paint s = new Paint(p);
            s.setStyle(Paint.Style.STROKE);
            s.setStrokeWidth(STROKE * k);
            c.drawLine(6.4f * k, 4.6f * k, 17.6f * k, 4.6f * k, s);
        } else {
            c.drawPath(tri, p);
            c.drawLine(6.4f * k, 4.6f * k, 17.6f * k, 4.6f * k, p);
        }
    }

    /** YouTube「资料库」：两个叠起来的矩形 + 前面那个里的播放三角。 */
    private static void library(Canvas c, Paint p, float k, boolean filled) {
        RectF back = new RectF(8.0f * k, 3.4f * k, 20.8f * k, 14.6f * k);
        RectF front = new RectF(3.2f * k, 7.4f * k, 16.4f * k, 20.6f * k);
        float r = 2.4f * k;
        if (filled) {
            // 先都填实，最后用 CLEAR 沿前面那个的轮廓挖一圈 —— 缝在填色之后挖，才看得见。
            // 以前先挖缝再填色，缝被后画的那块盖掉，点开就是一块糊在一起的黑。
            c.drawRoundRect(back, r, r, p);
            Paint gap = clear();
            gap.setStyle(Paint.Style.FILL);
            float g = 1.25f * k;
            RectF hole = new RectF(front.left - g, front.top - g,
                    front.right + g, front.bottom + g);
            c.drawRoundRect(hole, r + g, r + g, gap);
            c.drawRoundRect(front, r, r, p);
            Path tri = new Path();
            tri.moveTo(7.4f * k, 11.4f * k);
            tri.lineTo(12.6f * k, 14.0f * k);
            tri.lineTo(7.4f * k, 16.6f * k);
            tri.close();
            Paint cl = clear();
            cl.setStyle(Paint.Style.FILL);
            c.drawPath(tri, cl);
        } else {
            c.drawRoundRect(back, r, r, p);
            c.drawRoundRect(front, r, r, p);
            Path tri = new Path();
            tri.moveTo(7.4f * k, 11.4f * k);
            tri.lineTo(12.6f * k, 14.0f * k);
            tri.lineTo(7.4f * k, 16.6f * k);
            tri.close();
            c.drawPath(tri, p);
        }
    }

    /** 小红书中间那颗＋：实心圆角方块 + 白加号（原生就是方块，不是圆圈）。 */
    private static void plusSquare(Canvas c, Paint p, float k, boolean filled) {
        RectF box = new RectF(3.8f * k, 3.8f * k, 20.2f * k, 20.2f * k);
        float r = 5.6f * k;
        c.drawRoundRect(box, r, r, p);
        if (filled) {
            Paint cl = clear();
            cl.setStyle(Paint.Style.STROKE);
            cl.setStrokeWidth(2.4f * k);
            c.drawLine(12f * k, 7.6f * k, 12f * k, 16.4f * k, cl);
            c.drawLine(7.6f * k, 12f * k, 16.4f * k, 12f * k, cl);
        } else {
            c.drawLine(12f * k, 7.8f * k, 12f * k, 16.2f * k, p);
            c.drawLine(7.8f * k, 12f * k, 16.2f * k, 12f * k, p);
        }
    }

    private static void flame(Canvas c, Paint p, float k, boolean filled) {
        Path ph = new Path();
        ph.moveTo(12f * k, 3.4f * k);
        ph.quadTo(16.6f * k, 8.4f * k, 16.6f * k, 12.6f * k);
        ph.quadTo(16.6f * k, 17.8f * k, 12f * k, 20.2f * k);
        ph.quadTo(7.4f * k, 17.8f * k, 7.4f * k, 12.6f * k);
        ph.quadTo(7.4f * k, 9.4f * k, 10.4f * k, 7.2f * k);
        c.drawPath(ph, p);
        if (filled) {
            Paint cl = clear();
            cl.setStyle(Paint.Style.FILL);
            Path inner = new Path();
            inner.moveTo(12f * k, 11.8f * k);
            inner.quadTo(14.2f * k, 14.0f * k, 12.8f * k, 17.2f * k);
            inner.quadTo(11.0f * k, 15.8f * k, 12f * k, 11.8f * k);
            inner.close();
            c.drawPath(inner, cl);
        } else {
            Path inner = new Path();
            inner.moveTo(12f * k, 12.0f * k);
            inner.quadTo(14.0f * k, 14.2f * k, 12.6f * k, 17.0f * k);
            inner.quadTo(11.0f * k, 15.6f * k, 12f * k, 12.0f * k);
            c.drawPath(inner, p);
        }
    }

    private static void listIcon(Canvas c, Paint p, float k, boolean filled) {
        Path ph = new Path();
        ph.moveTo(5.0f * k, 6.8f * k);
        ph.lineTo(19.0f * k, 6.8f * k);
        ph.moveTo(5.0f * k, 12f * k);
        ph.lineTo(19.0f * k, 12f * k);
        ph.moveTo(5.0f * k, 17.2f * k);
        ph.lineTo(13.8f * k, 17.2f * k);
        c.drawPath(ph, p);
        if (filled) {
            Paint cl = clear();
            cl.setStyle(Paint.Style.FILL);
            c.drawCircle(18.4f * k, 17.2f * k, 1.4f * k, cl);
        }
    }
}
