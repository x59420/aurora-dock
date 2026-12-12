package com.aurora.dock;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RectF;
import android.graphics.Typeface;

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
    /** 文件夹（阿里云盘「文件」）。 */
    private static final int FOLDER = 22;
    /** 相册（阿里云盘「相册」）：圆角方块 + 山 + 太阳。 */
    private static final int PHOTO = 23;
    /** 游戏（腾讯先锋第二格）：手柄轮廓 + 十字键 + 两颗按键。 */
    private static final int GAME = 24;
    /** 书城（番茄小说）：两本立着的书 + 一本斜靠的。 */
    private static final int BOOK = 25;
    /** 书架（番茄小说）：三本竖着的书 + 一条隔板。
     *  0.1.38 之前「书城 / 书架 / 听书」都归 BOOK，一格排下来两颗一模一样，
     *  用户看到的就成了「图标不对、书城和书架分不出来」。 */
    private static final int SHELF = 26;
    /** 赚钱 / 福利（番茄小说）：一枚硬币 + ￥。 */
    private static final int COIN = 27;
    /** 短剧（番茄小说）：竖屏手机 + 播放三角（番茄是竖屏短剧，不是横的播放框）。 */
    private static final int DRAMA = 28;
    /** 同城（闲鱼第二格）：定位针轮廓 + 中心圆点，不是火焰也不是榜单。 */
    private static final int CITY = 29;
    /** 卖闲置（闲鱼中间那颗）：实心圆 + 卖字（原生是黄钮黑字）。 */
    private static final int SELL = 30;
    /** 闲鱼「闲鱼」格：圆角五边形 + 中间一竖（不是房子，也不是通用首页）。 */
    private static final int XY_HOME = 31;
    /** 闲鱼「消息」格：单个圆角气泡 + 两只眼睛（不是微信那种叠两个）。 */
    private static final int BUBBLE = 32;
    /** 闲鱼「我的」格：圆脸 + 一条笑弧（不是人像剪影）。 */
    private static final int FACE = 33;
    private static final int KINDS = 34;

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
            // 消息 / 频道 / 联系人 / 动态（频道那颗是圆角矩形 + 播放三角）
            if (count == 4) return new int[]{CHAT, VIDEO, PEOPLE, STAR}[index];
            table = new int[]{CHAT, VIDEO, PEOPLE, STAR, PERSON};
        } else if (Hosts.YT.equals(p)) {
            // Home / Shorts / ＋ / Subscriptions / Library —— 是五格，不是四格
            table = new int[]{HOME, SHORTS, PLUS, SUBSCRIBE, LIBRARY};
        } else if (Hosts.XHS.equals(p)) {
            // 首页 / 热门 / ＋ / 消息 / 我 —— 第二格是「热门」，不是购物
            if (count == 5) return new int[]{HOME, FLAME, PLUS_SQUARE, CHAT, PERSON}[index];
            if (count == 4) return new int[]{HOME, FLAME, CHAT, PERSON}[index];
            table = new int[]{HOME, FLAME, PLUS_SQUARE, CHAT, PERSON};
        } else if (Hosts.TAOBAO.equals(p)) {
            // 首页 / 逛逛 / 消息 / 购物车 / 我的淘宝
            if (count == 5) return new int[]{HOME, VIDEO, CHAT, CART, PERSON}[index];
            if (count == 4) return new int[]{HOME, VIDEO, CART, PERSON}[index];
            table = new int[]{HOME, VIDEO, CHAT, CART, PERSON};
        } else if (Hosts.XIANYU.equals(p)) {
            // 闲鱼 7.29.50 真实原生底栏（用户截图核对）：闲鱼 / 同城 / 卖闲置 / 消息 / 我的。
            // 之前按「闲鱼 / 会玩 / ＋ / 消息 / 我的」画的，第二格火焰、中间那颗加号都不对：
            // 第二格是定位针 + 中心点（同城），中间是黄色圆钮里的「卖」字。
            if (count >= 5) return new int[]{XY_HOME, CITY, SELL, BUBBLE, FACE}[index];
            if (count == 4) return new int[]{XY_HOME, CITY, BUBBLE, FACE}[index];
            table = new int[]{XY_HOME, CITY, SELL, BUBBLE, FACE};
        } else if (Hosts.JD.equals(p)) {
            // 京东（照 LiquidTab 的 jd TargetSpec）：首页 / 逛 / 消息 / 购物车 / 我的
            if (count == 5) return new int[]{HOME, VIDEO, CHAT, CART, PERSON}[index];
            if (count == 4) return new int[]{HOME, VIDEO, CART, PERSON}[index];
            table = new int[]{HOME, VIDEO, CHAT, CART, PERSON};
        } else if (Hosts.UNICOM.equals(p)) {
            // 中国联通营业厅：首页 / 服务 / 发现 / 商城 / 我的
            if (count == 5) return new int[]{HOME, LIST, DISCOVER, BAG, PERSON}[index];
            if (count == 4) return new int[]{HOME, LIST, BAG, PERSON}[index];
            table = new int[]{HOME, LIST, DISCOVER, BAG, PERSON};
        } else if (Hosts.TELECOM.equals(p)) {
            // 中国电信营业厅：首页 / 服务 / 商城 / 消息 / 我的
            if (count == 5) return new int[]{HOME, LIST, BAG, CHAT, PERSON}[index];
            if (count == 4) return new int[]{HOME, LIST, BAG, PERSON}[index];
            table = new int[]{HOME, LIST, BAG, CHAT, PERSON};
        } else if (Hosts.PDD.equals(p)) {
            // 首页 / 多多视频 / 聊天 / 领券 / 个人中心
            if (count >= 5) return new int[]{HOME, VIDEO, CHAT, TICKET, PERSON}[index];
            if (count == 4) return new int[]{HOME, VIDEO, CHAT, PERSON}[index];
            table = new int[]{HOME, VIDEO, CHAT, TICKET, PERSON};
        } else if (Hosts.DOUYIN.equals(p)) {
            // 抖音 41.5.0：首页 / 朋友 / ＋ / 消息 / 我（＋ 单独一颗，走 splitPlus）
            if (count >= 5) return new int[]{HOME, PEOPLE, PLUS, CHAT, PERSON}[index];
            if (count == 4) return new int[]{HOME, PEOPLE, CHAT, PERSON}[index];
            table = new int[]{HOME, PEOPLE, PLUS, CHAT, PERSON};
        } else if (Hosts.KUAISHOU.equals(p)) {
            // 快手 14.11：首页 / 精选 / ＋ / 消息 / 我。
            // 0.1.49：第二格「精选」以前画的是放大镜，用户点名「精选 tab 图标不对（换一个）」——
            // 快手那颗是罗盘（指针 + 外圈刻度），和「发现」是同一颗，改回来。
            if (count >= 5) return new int[]{HOME, DISCOVER, PLUS, CHAT, PERSON}[index];
            if (count == 4) return new int[]{HOME, DISCOVER, CHAT, PERSON}[index];
            table = new int[]{HOME, DISCOVER, PLUS, CHAT, PERSON};
        } else if (Hosts.TIEBA.equals(p)) {
            // 百度贴吧 0.1.49（用户点名）：首页 / 进吧 / 小卖部 / 消息 / 我的 —— 五格都不是＋。
            // 进吧是列表，小卖部是购物袋，中间那颗蓝＋不再占格。
            if (count == 5) return new int[]{HOME, LIST, BAG, CHAT, PERSON}[index];
            if (count == 4) return new int[]{HOME, LIST, CHAT, PERSON}[index];
            table = new int[]{HOME, LIST, BAG, CHAT, PERSON};
        } else if (Hosts.ALIYUN.equals(p)) {
            // 阿里云盘 6.22.0：底栏是服务端下发的 4 格（首页 / 文件 / 相册 / 我的 这一套）
            if (count == 4) return new int[]{HOME, FOLDER, PHOTO, PERSON}[index];
            if (count == 5) return new int[]{HOME, FOLDER, PHOTO, CHAT, PERSON}[index];
            table = new int[]{HOME, FOLDER, PHOTO, PERSON};
        } else if (Hosts.TXF.equals(p)) {
            // 腾讯先锋 7.x：首页 / 游戏 / 发现 / 我的（发布位不在底栏里）
            // 0.1.37（用户点名「自己找两套对应的图标」）：第二格是「游戏」，
            // 以前借用播放框那一颗，和原生那个手柄差着一截。现在按手柄画，两套都对得上。
            if (count == 4) return new int[]{HOME, GAME, DISCOVER, PERSON}[index];
            if (count == 5) return new int[]{HOME, GAME, DISCOVER, CHAT, PERSON}[index];
            table = new int[]{HOME, GAME, DISCOVER, PERSON};
        } else if (Hosts.FANQIE.equals(p)) {
            // 番茄小说 7.4.7.32：书城 / 书架 / 短剧 / 我的（真实文字优先，这里是兜底）
            if (count == 4) return new int[]{BOOK, SHELF, DRAMA, PERSON}[index];
            if (count == 3) return new int[]{BOOK, SHELF, PERSON}[index];
            if (count >= 5) return new int[]{BOOK, SHELF, DRAMA, COIN, PERSON}[index];
            table = new int[]{BOOK, SHELF, DRAMA, PERSON};
        } else if (Hosts.SPOTIFY.equals(p)) {
            // Spotify：首页 / 搜索 / 资料库（三格）。资料库那颗原生是「书架 + 收藏」，
            // 我们用 Library 那一套（和 YouTube 的「资料库」同一颗，线稿 / 实心各一套）。
            if (index < 0) return -1;
            if (count == 3) return new int[]{HOME, SEARCH, LIBRARY}[index];
            table = new int[]{HOME, SEARCH, LIBRARY};
        } else if (Hosts.DEWU.equals(p)) {
            // 得物 / 购买 / 社区 / 我
            // 只有恰好 4 格才能直接取下标：多一格（宿主加了「消息」）时直接取会越界，
            // 落到下面按比例映射的兜底里。
            if (count == 4) return new int[]{HOME, BAG, DISCOVER, PERSON}[index];
            table = new int[]{HOME, BAG, PERSON};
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
        // 闲鱼第二格以前叫「会玩」，7.29.50 改叫「同城」：两套文字都落到定位针那一颗。
        if (Hosts.XIANYU.equals(pkg) && (s.contains("同城") || s.contains("会玩"))) return CITY;
        // 快手的第二格叫「精选」，画的是罗盘（和「发现」同一颗）。
        if (s.contains("发现") || s.contains("探索") || s.contains("社区")
                || s.contains("广场") || s.contains("精选")
                || low.equals("discover") || low.equals("explore")) return DISCOVER;
        // 贴吧的「进吧」是并联的贴吧列表，「小卖部」是购物袋。
        if (s.contains("进吧") || s.contains("贴吧")) return LIST;
        if (s.contains("小卖部")) return BAG;
        if (s.contains("消息") || s.contains("聊天") || s.contains("私信")
                || s.contains("会话") || low.equals("messages") || low.equals("direct")
                || low.equals("chat") || low.equals("chats") || low.equals("inbox")) {
            if (Hosts.XIANYU.equals(pkg)) return BUBBLE;
            return CHAT;
        }
        if (s.contains("朋友") || s.contains("好友")
                || low.equals("friends") || low.equals("following")) return PEOPLE;
        // YouTube「订阅」不是铃铛：矩形里一个播放三角，上面两条短横线。
        if (s.contains("订阅") || low.equals("subscriptions") || low.equals("subscribe")) {
            return SUBSCRIBE;
        }
        if (low.equals("library") || s.contains("资料库") || s.contains("媒体库")) return LIBRARY;
        if (s.contains("通知") || s.contains("提醒") || low.equals("notifications")) return BELL;
        if (s.contains("shorts") || s.contains("Shorts")) return SHORTS;
        // 番茄小说：短剧是竖屏的，跟「视频 / 推荐」那个横播放框不是同一颗。
        if (s.contains("短剧") || s.contains("剧场") || s.contains("追剧")) return DRAMA;
        // 番茄小说：赚钱（福利 / 金币 / 红包）是一枚硬币。
        if (s.contains("赚钱") || s.contains("福利") || s.contains("金币")
                || s.contains("红包") || s.contains("领钱") || s.contains("奖励")
                || s.contains("任务")) return COIN;
        if (s.contains("热门") || s.contains("热搜") || s.contains("热榜")
                || s.contains("直播") || s.contains("开播")) return FLAME;
        // QQ「频道」：圆角矩形里一颗播放三角（和视频同一颗）
        if (s.contains("频道")) return VIDEO;
        if (s.contains("视频") || s.contains("逛逛") || s.contains("推荐")
                || s.contains("放映") || s.contains("影视")
                || low.equals("reels") || low.equals("video")) return VIDEO;
        if (s.contains("搜索") || low.equals("search")) return SEARCH;
        if (s.contains("发布") || s.contains("创作") || s.contains("拍摄") || s.contains("发帖")
                || s.contains("卖闲置") || s.equals("＋") || s.equals("+")
                || low.equals("create") || low.equals("post") || low.equals("sell")) {
            if (Hosts.XIANYU.equals(pkg)) return SELL;
            return Hosts.XHS.equals(pkg) ? PLUS_SQUARE : PLUS;
        }
        if (s.contains("动态") || s.contains("关注")) return STAR;
        if (s.contains("榜单") || s.contains("排行") || s.contains("资讯")
                || s.contains("同城")) return LIST;
        if (s.contains("文件") || s.contains("网盘") || s.contains("云盘")) return FOLDER;
        if (s.contains("相册") || s.contains("照片") || s.contains("图片")) return PHOTO;
        // 腾讯先锋第二格「游戏」：手柄，不是播放框。
        if (s.contains("游戏") || s.contains("云游戏")) return GAME;
        // 番茄小说：书城 / 书架 / 听书 都是「书」，但**书架和书城不是同一个图标**。
        if (s.contains("书架")) return SHELF;
        if (s.contains("书城") || s.contains("听书") || s.contains("书店")) return BOOK;
        if (s.contains("小说")) return BOOK;
        if (s.contains("分类") || s.contains("全部") || s.contains("宫格")) return GRID4;
        // 「我的 / 我 / 个人中心」放最后：上面那些更具体的都判完了。
        if (s.contains("我的") || s.equals("我") || s.contains("个人中心") || s.contains("账号")
                || s.contains("个人主页") || low.equals("me") || low.equals("profile")
                || low.equals("you") || low.equals("account")) {
            if (Hosts.XIANYU.equals(pkg)) return FACE;
            return PERSON;
        }
        // 得物第二格「购买」是商城入口，归购物袋。
        if (s.contains("购买") || s.contains("好物")) return BAG;
        if (s.contains("首页") || s.contains("主页") || s.contains("得物") || s.contains("闲鱼")
                || low.equals("home")) {
            if (Hosts.XIANYU.equals(pkg)) return XY_HOME;
            return HOME;
        }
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
            case FOLDER: folder(c, p, k, filled); break;
            case PHOTO: photo(c, p, k, filled); break;
            case GAME: game(c, p, k, filled); break;
            case BOOK: book(c, p, k, filled); break;
            case SHELF: shelf(c, k, filled); break;
            case COIN: coin(c, k, filled); break;
            case DRAMA: drama(c, k, filled); break;
            case CITY: city(c, k, filled); break;
            case SELL: sell(c, k, filled); break;
            case XY_HOME: xyHome(c, k, filled); break;
            case BUBBLE: bubble(c, k, filled); break;
            case FACE: face(c, k, filled); break;
            default: listIcon(c, p, k, filled); break;
        }
        return b;
    }

    // ------------------------------------------------- 两套画法的公共笔刷

    /**
     * 描边笔。线框版用它；实心版只在「把手 / 十字」这类没有面积的路径上用它。
     */
    private static Paint stroker(float k) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(Color.BLACK);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(STROKE * k);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        return p;
    }

    private static Paint filler() {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(Color.BLACK);
        p.setStyle(Paint.Style.FILL);
        return p;
    }

    /** 实心版挖掉一块「面」（门洞、三角、指针、小点）。 */
    private static void cutFace(Canvas c, Path path) {
        if (path == null) return;
        Paint cl = clear();
        cl.setStyle(Paint.Style.FILL);
        c.drawPath(path, cl);
    }

    /** 实心版挖掉一条「线」（十字、虚线：这类路径没有面积，只能描边清）。 */
    private static void cutEdge(Canvas c, float k, Path path) {
        if (path == null) return;
        Paint cl = clear();
        cl.setStyle(Paint.Style.STROKE);
        cl.setStrokeWidth(STROKE * k);
        c.drawPath(path, cl);
    }

    /**
     * 一块部件：**线框和实心用同一份路径**，只有描边 / 填色的区别。
     *
     * 0.1.29 起，这几个宿主（QQ / 小红书 / 淘宝 / 拼多多 / 得物）的每一颗图标都只写一份几何，
     * 两套画法共用。以前两种模式各画各的坐标（比如人像：实心 r3.8、线框 r3.5），
     * 用户看着就是「线框和实心不是一个图标」。
     */
    private static void part(Canvas c, float k, boolean filled, Path path) {
        if (path == null) return;
        c.drawPath(path, filled ? filler() : stroker(k));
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
        // 线框 / 实心共用这一份轮廓（屋顶 + 墙），只挖一扇门。
        Path body = new Path();
        body.moveTo(12f * k, 3.0f * k);
        body.lineTo(21.0f * k, 10.6f * k);
        body.lineTo(19.4f * k, 20.8f * k);
        body.lineTo(4.6f * k, 20.8f * k);
        body.lineTo(3.0f * k, 10.6f * k);
        body.close();
        Path door = new Path();
        door.moveTo(9.8f * k, 20.8f * k);
        door.lineTo(9.8f * k, 14.8f * k);
        door.lineTo(14.2f * k, 14.8f * k);
        door.lineTo(14.2f * k, 20.8f * k);
        door.close();
        if (filled) {
            c.drawPath(body, filler());
            cutFace(c, door);
        } else {
            Paint s = stroker(k);
            c.drawPath(body, s);
            c.drawPath(door, s);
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
        Path head = new Path();
        head.addCircle(12f * k, 8.0f * k, 3.6f * k, Path.Direction.CW);
        Path shoulders = new Path();
        shoulders.moveTo(4.4f * k, 20.7f * k);
        shoulders.quadTo(5.2f * k, 14.0f * k, 12f * k, 14.0f * k);
        shoulders.quadTo(18.8f * k, 14.0f * k, 19.6f * k, 20.7f * k);
        part(c, k, filled, head);
        part(c, k, filled, shoulders);
    }


    private static void people(Canvas c, Paint p, float k, boolean filled) {
        // 后面那位（小一圈），先画
        Path head2 = new Path();
        head2.addCircle(17.2f * k, 9.4f * k, 2.6f * k, Path.Direction.CW);
        Path body2 = new Path();
        body2.moveTo(15.6f * k, 14.6f * k);
        body2.quadTo(21.2f * k, 14.8f * k, 21.7f * k, 20.8f * k);
        part(c, k, filled, head2);
        part(c, k, filled, body2);
        // 前面那位
        Path head1 = new Path();
        head1.addCircle(8.8f * k, 8.2f * k, 3.4f * k, Path.Direction.CW);
        Path body1 = new Path();
        body1.moveTo(2.6f * k, 20.8f * k);
        body1.quadTo(3.6f * k, 13.8f * k, 8.8f * k, 13.8f * k);
        body1.quadTo(14.0f * k, 13.8f * k, 15.0f * k, 20.8f * k);
        part(c, k, filled, head1);
        part(c, k, filled, body1);
    }

    // ---------------------------------------------------------------- 气泡


    private static void chat(Canvas c, Paint p, float k, boolean filled) {
        Path bubble = new Path();
        bubble.addRoundRect(new RectF(3.2f * k, 4.0f * k, 20.8f * k, 16.4f * k),
                4.2f * k, 4.2f * k, Path.Direction.CW);
        Path tail = new Path();
        tail.moveTo(7.6f * k, 15.6f * k);
        tail.lineTo(6.2f * k, 20.6f * k);
        tail.lineTo(12.8f * k, 16.4f * k);
        tail.close();
        // 气泡和小尾巴合成一条轮廓：描边时不会在交界处多一道横线。
        Path body = new Path(bubble);
        boolean merged = false;
        try {
            merged = body.op(tail, Path.Op.UNION);
        } catch (Throwable ignored) {
        }
        part(c, k, filled, merged ? body : bubble);
        // 三个点：线框版是实心点、实心版挖成洞，位置和大小完全一样。
        for (int i = 0; i < 3; i++) {
            Path dot = new Path();
            dot.addCircle((8.2f + i * 3.8f) * k, 10.2f * k, 0.95f * k, Path.Direction.CW);
            if (filled) cutFace(c, dot);
            else c.drawPath(dot, filler());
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
        basket.moveTo(7.3f * k, 7.6f * k);
        basket.lineTo(20.9f * k, 7.6f * k);
        basket.lineTo(19.1f * k, 15.2f * k);
        basket.lineTo(8.5f * k, 15.2f * k);
        basket.close();
        part(c, k, filled, basket);
        // 把手是根线：两种模式都描边
        Path handle = new Path();
        handle.moveTo(2.8f * k, 4.2f * k);
        handle.lineTo(6.1f * k, 4.2f * k);
        handle.lineTo(7.3f * k, 7.6f * k);
        c.drawPath(handle, stroker(k));
        // 轮子两种模式都是实心小圆
        c.drawCircle(9.4f * k, 19.2f * k, 1.6f * k, filler());
        c.drawCircle(17.8f * k, 19.2f * k, 1.6f * k, filler());
    }


    private static void bag(Canvas c, Paint p, float k, boolean filled) {
        Path body = new Path();
        body.addRoundRect(new RectF(4.0f * k, 7.4f * k, 20.0f * k, 20.8f * k),
                2.8f * k, 2.8f * k, Path.Direction.CW);
        part(c, k, filled, body);
        // 提手两种模式都描边（实心版也画，否则实心比线框矮一截）
        Paint s = stroker(k);
        Path handle = new Path();
        handle.moveTo(8.6f * k, 7.6f * k);
        handle.lineTo(8.6f * k, 6.4f * k);
        handle.quadTo(12f * k, 3.2f * k, 15.4f * k, 6.4f * k);
        handle.lineTo(15.4f * k, 7.6f * k);
        c.drawPath(handle, s);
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
        Path box = new Path();
        box.addRoundRect(new RectF(3.8f * k, 3.8f * k, 20.2f * k, 20.2f * k),
                5.6f * k, 5.6f * k, Path.Direction.CW);
        Path v = new Path();
        v.moveTo(12f * k, 7.7f * k);
        v.lineTo(12f * k, 16.3f * k);
        Path h = new Path();
        h.moveTo(7.7f * k, 12f * k);
        h.lineTo(16.3f * k, 12f * k);
        if (filled) {
            c.drawPath(box, filler());
            Paint cl = clear();
            cl.setStyle(Paint.Style.STROKE);
            cl.setStrokeWidth(2.3f * k);
            cl.setStrokeCap(Paint.Cap.ROUND);
            c.drawPath(v, cl);
            c.drawPath(h, cl);
        } else {
            Paint s = stroker(k);
            c.drawPath(box, s);
            c.drawPath(v, s);
            c.drawPath(h, s);
        }
    }


    private static void flame(Canvas c, Paint p, float k, boolean filled) {
        Path outer = new Path();
        outer.moveTo(12f * k, 3.4f * k);
        outer.quadTo(16.6f * k, 8.4f * k, 16.6f * k, 12.6f * k);
        outer.quadTo(16.6f * k, 17.8f * k, 12f * k, 20.2f * k);
        outer.quadTo(7.4f * k, 17.8f * k, 7.4f * k, 12.6f * k);
        outer.quadTo(7.4f * k, 9.4f * k, 10.4f * k, 7.2f * k);
        outer.close();
        Path inner = new Path();
        inner.moveTo(12f * k, 11.9f * k);
        inner.quadTo(14.1f * k, 14.1f * k, 12.7f * k, 17.1f * k);
        inner.quadTo(11.0f * k, 15.7f * k, 12f * k, 11.9f * k);
        inner.close();
        part(c, k, filled, outer);
        if (filled) cutFace(c, inner);
        else c.drawPath(inner, stroker(k));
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

    /** 文件夹：上面一个短盖，下面一个大身。线框 / 实心共用同一份轮廓。 */
    private static void folder(Canvas c, Paint p, float k, boolean filled) {
        Path body = new Path();
        body.moveTo(3.2f * k, 6.6f * k);
        body.lineTo(9.6f * k, 6.6f * k);
        body.lineTo(11.4f * k, 8.8f * k);
        body.lineTo(20.8f * k, 8.8f * k);
        body.lineTo(20.8f * k, 19.4f * k);
        body.lineTo(3.2f * k, 19.4f * k);
        body.close();
        part(c, k, filled, body);
        if (filled) {
            // 实心版挖一道「盖沿」，两套看着是同一个文件夹。
            Path cut = new Path();
            cut.moveTo(3.2f * k, 10.6f * k);
            cut.lineTo(20.8f * k, 10.6f * k);
            cutEdge(c, k, cut);
        }
    }

    /** 相册：圆角方块 + 一座山 + 一颗太阳。 */
    private static void photo(Canvas c, Paint p, float k, boolean filled) {
        Path frame = new Path();
        frame.addRoundRect(new RectF(3.2f * k, 4.6f * k, 20.8f * k, 19.4f * k),
                2.6f * k, 2.6f * k, Path.Direction.CW);
        part(c, k, filled, frame);
        Path hill = new Path();
        hill.moveTo(5.4f * k, 17.4f * k);
        hill.lineTo(10.0f * k, 11.6f * k);
        hill.lineTo(13.4f * k, 15.4f * k);
        hill.lineTo(15.6f * k, 13.0f * k);
        hill.lineTo(18.6f * k, 17.4f * k);
        if (filled) {
            cutFace(c, hill);
        } else {
            c.drawPath(hill, p);
        }
        Path sun = new Path();
        sun.addCircle(15.8f * k, 8.6f * k, 1.5f * k, Path.Direction.CW);
        if (filled) cutFace(c, sun); else c.drawPath(sun, p);
    }

    /**
     * 游戏手柄（腾讯先锋「游戏」那一格）。
     *
     * 线框 / 实心共用同一份手柄轮廓：实心只在同一块区域里挖出十字键和两颗按键，
     * 外形和线框逐点一致 —— 长按拖动切到实心时不会「换了一个图标」。
     */
    private static void game(Canvas c, Paint p, float k, boolean filled) {
        Path pad = new Path();
        pad.moveTo(7.4f * k, 7.0f * k);
        pad.lineTo(16.6f * k, 7.0f * k);
        pad.quadTo(19.2f * k, 7.0f * k, 20.2f * k, 9.4f * k);
        pad.lineTo(22.0f * k, 15.4f * k);
        pad.quadTo(22.6f * k, 18.0f * k, 20.2f * k, 18.2f * k);
        pad.quadTo(18.8f * k, 18.3f * k, 17.6f * k, 16.6f * k);
        pad.lineTo(15.8f * k, 14.4f * k);
        pad.lineTo(8.2f * k, 14.4f * k);
        pad.lineTo(6.4f * k, 16.6f * k);
        pad.quadTo(5.2f * k, 18.3f * k, 3.8f * k, 18.2f * k);
        pad.quadTo(1.4f * k, 18.0f * k, 2.0f * k, 15.4f * k);
        pad.lineTo(3.8f * k, 9.4f * k);
        pad.quadTo(4.8f * k, 7.0f * k, 7.4f * k, 7.0f * k);
        pad.close();
        part(c, k, filled, pad);
        // 十字键（左边）
        Path cross = new Path();
        cross.moveTo(7.0f * k, 9.8f * k);
        cross.lineTo(7.0f * k, 13.6f * k);
        cross.moveTo(5.1f * k, 11.7f * k);
        cross.lineTo(8.9f * k, 11.7f * k);
        // 两颗按键（右边）
        Path dots = new Path();
        dots.addCircle(16.4f * k, 10.6f * k, 1.15f * k, Path.Direction.CW);
        dots.addCircle(18.6f * k, 12.6f * k, 1.15f * k, Path.Direction.CW);
        if (filled) {
            cutEdge(c, k, cross);
            Path cut = new Path();
            cut.addCircle(16.4f * k, 10.6f * k, 1.25f * k, Path.Direction.CW);
            cut.addCircle(18.6f * k, 12.6f * k, 1.25f * k, Path.Direction.CW);
            cutFace(c, cut);
        } else {
            Paint s = stroker(k);
            c.drawPath(cross, s);
            c.drawPath(dots, s);
        }
    }

    /** 书（番茄小说「书架 / 书城」）：两本立着的 + 一本斜靠的，线框与实心同一份轮廓。 */
    private static void book(Canvas c, Paint p, float k, boolean filled) {
        RectF a = new RectF(3.2f * k, 5.0f * k, 8.6f * k, 19.6f * k);
        RectF b = new RectF(9.4f * k, 3.4f * k, 14.8f * k, 19.6f * k);
        Path lean = new Path();
        lean.moveTo(15.6f * k, 5.6f * k);
        lean.lineTo(20.6f * k, 4.2f * k);
        lean.lineTo(22.4f * k, 18.0f * k);
        lean.lineTo(17.4f * k, 19.4f * k);
        lean.close();
        float r = 1.4f * k;
        if (filled) {
            c.drawRoundRect(a, r, r, filler());
            c.drawRoundRect(b, r, r, filler());
            c.drawPath(lean, filler());
            // 书脊 / 书页的细节在实心版里挖出来：两套一眼是同一叠书。
            Path cut = new Path();
            cut.moveTo(5.9f * k, 6.2f * k);
            cut.lineTo(5.9f * k, 18.4f * k);
            cut.moveTo(12.1f * k, 4.6f * k);
            cut.lineTo(12.1f * k, 18.4f * k);
            cut.moveTo(16.6f * k, 7.0f * k);
            cut.lineTo(21.2f * k, 5.7f * k);
            cutEdge(c, k, cut);
        } else {
            Paint s = stroker(k);
            c.drawRoundRect(a, r, r, s);
            c.drawRoundRect(b, r, r, s);
            c.drawPath(lean, s);
            Paint s2 = stroker(k);
            s2.setStrokeWidth(1.2f * k);
            c.drawLine(5.9f * k, 6.2f * k, 5.9f * k, 18.4f * k, s2);
            c.drawLine(12.1f * k, 4.6f * k, 12.1f * k, 18.4f * k, s2);
        }
    }

    /** 书架（番茄小说「书架」）：三本竖着的书 + 一条隔板，和「书城」那叠斜书一眼分得开。 */
    private static void shelf(Canvas c, float k, boolean filled) {
        RectF a = new RectF(4.0f * k, 4.6f * k, 7.6f * k, 18.0f * k);
        RectF b = new RectF(8.6f * k, 6.2f * k, 12.2f * k, 18.0f * k);
        RectF d = new RectF(13.4f * k, 3.6f * k, 17.0f * k, 18.0f * k);
        RectF board = new RectF(3.0f * k, 18.4f * k, 21.0f * k, 20.2f * k);
        float r = 1.1f * k;
        if (filled) {
            c.drawRoundRect(a, r, r, filler());
            c.drawRoundRect(b, r, r, filler());
            c.drawRoundRect(d, r, r, filler());
            c.drawRoundRect(board, r, r, filler());
        } else {
            Paint s = stroker(k);
            c.drawRoundRect(a, r, r, s);
            c.drawRoundRect(b, r, r, s);
            c.drawRoundRect(d, r, r, s);
            c.drawRoundRect(board, r, r, s);
        }
    }

    /** 赚钱（番茄小说「赚钱 / 福利」）：一枚硬币，里面一个 ￥。实心版把 ￥ 挖出来。 */
    private static void coin(Canvas c, float k, boolean filled) {
        float r = 8.4f * k;
        float cx = 12f * k;
        float cy = 12f * k;
        Path yen = new Path();
        // ￥：上面一个 V，下面一竖 + 两横
        yen.moveTo(8.9f * k, 7.6f * k);
        yen.lineTo(12f * k, 11.4f * k);
        yen.lineTo(15.1f * k, 7.6f * k);
        yen.moveTo(12f * k, 11.4f * k);
        yen.lineTo(12f * k, 16.6f * k);
        yen.moveTo(9.4f * k, 12.9f * k);
        yen.lineTo(14.6f * k, 12.9f * k);
        yen.moveTo(9.4f * k, 14.9f * k);
        yen.lineTo(14.6f * k, 14.9f * k);
        if (filled) {
            Path disc = new Path();
            disc.addCircle(cx, cy, r, Path.Direction.CW);
            c.drawPath(disc, filler());
            Path cut = new Path(yen);
            cutEdge(c, k, cut);
        } else {
            Paint s = stroker(k);
            c.drawCircle(cx, cy, r, s);
            Paint s2 = stroker(k);
            s2.setStrokeWidth(1.3f * k);
            c.drawPath(yen, s2);
        }
    }

    /** 短剧（番茄小说）：竖屏手机 + 中间播放三角。番茄那一格是竖的短剧，不是横播放框。 */
    private static void drama(Canvas c, float k, boolean filled) {
        RectF screen = new RectF(5.6f * k, 2.8f * k, 18.4f * k, 21.2f * k);
        float r = 3.0f * k;
        Path tri = new Path();
        tri.moveTo(10.4f * k, 8.6f * k);
        tri.lineTo(15.4f * k, 12.0f * k);
        tri.lineTo(10.4f * k, 15.4f * k);
        tri.close();
        if (filled) {
            c.drawRoundRect(screen, r, r, filler());
            // 三角是有面积的：实心版要整块挖掉，描边清只会留下一圈轮廓。
            cutFace(c, tri);
        } else {
            Paint s = stroker(k);
            c.drawRoundRect(screen, r, r, s);
            c.drawPath(tri, filler());
        }
    }

    /**
     * 闲鱼「同城」：上尖下圆的定位针 + 中心一点。
     *
     * 用户 7.29.50 截图核对过：第二格不是火焰、也不是榜单，是这个 pin。
     */
    private static void city(Canvas c, float k, boolean filled) {
        Path pin = new Path();
        pin.moveTo(12f * k, 3.2f * k);
        pin.cubicTo(8.05f * k, 3.2f * k, 5.0f * k, 6.2f * k, 5.0f * k, 9.95f * k);
        pin.cubicTo(5.0f * k, 14.3f * k, 9.5f * k, 18.75f * k, 11.3f * k, 20.35f * k);
        pin.cubicTo(11.72f * k, 20.73f * k, 12.28f * k, 20.73f * k, 12.7f * k, 20.35f * k);
        pin.cubicTo(14.5f * k, 18.75f * k, 19.0f * k, 14.3f * k, 19.0f * k, 9.95f * k);
        pin.cubicTo(19.0f * k, 6.2f * k, 15.95f * k, 3.2f * k, 12f * k, 3.2f * k);
        pin.close();
        if (filled) {
            c.drawPath(pin, filler());
            Paint cl = clear();
            cl.setStyle(Paint.Style.FILL);
            c.drawCircle(12f * k, 9.9f * k, 2.4f * k, cl);
        } else {
            Paint s = stroker(k);
            c.drawPath(pin, s);
            // 原生那颗中心是实心点，不是小圆圈。
            c.drawCircle(12f * k, 9.9f * k, 2.15f * k, filler());
        }
    }

    /**
     * 闲鱼「闲鱼」格：上尖下圆的圆角五边形，中间一竖。
     *
     * 用户截图核对：这一格既不是通用房子，也不是小黄鱼，就是这个形状。
     */
    private static void xyHome(Canvas c, float k, boolean filled) {
        Path body = new Path();
        body.moveTo(12f * k, 3.35f * k);
        body.cubicTo(12.62f * k, 3.35f * k, 13.12f * k, 3.55f * k, 13.55f * k, 3.88f * k);
        body.lineTo(18.6f * k, 8.2f * k);
        body.cubicTo(19.6f * k, 9.0f * k, 20.45f * k, 9.95f * k, 20.45f * k, 11.25f * k);
        body.lineTo(20.45f * k, 15.6f * k);
        body.cubicTo(20.45f * k, 17.95f * k, 19.05f * k, 19.6f * k, 16.7f * k, 19.6f * k);
        body.lineTo(7.3f * k, 19.6f * k);
        body.cubicTo(4.95f * k, 19.6f * k, 3.55f * k, 17.95f * k, 3.55f * k, 15.6f * k);
        body.lineTo(3.55f * k, 11.25f * k);
        body.cubicTo(3.55f * k, 9.95f * k, 4.4f * k, 9.0f * k, 5.4f * k, 8.2f * k);
        body.lineTo(10.45f * k, 3.88f * k);
        body.cubicTo(10.88f * k, 3.55f * k, 11.38f * k, 3.35f * k, 12f * k, 3.35f * k);
        body.close();
        if (filled) {
            c.drawPath(body, filler());
            Paint cl = clear();
            cl.setStyle(Paint.Style.STROKE);
            cl.setStrokeWidth(1.9f * k);
            cl.setStrokeCap(Paint.Cap.ROUND);
            c.drawLine(12f * k, 8.5f * k, 12f * k, 13.4f * k, cl);
        } else {
            Paint s = stroker(k);
            c.drawPath(body, s);
            c.drawLine(12f * k, 8.5f * k, 12f * k, 13.4f * k, s);
        }
    }

    /** 闲鱼「消息」格：一个圆角气泡 + 左下小尾巴 + 两只眼睛。 */
    private static void bubble(Canvas c, float k, boolean filled) {
        Path body = new Path();
        RectF box = new RectF(4.9f * k, 4.3f * k, 19.1f * k, 15.9f * k);
        float r = 3.6f * k;
        body.addRoundRect(box, r, r, Path.Direction.CW);
        Path tail = new Path();
        tail.moveTo(8.6f * k, 14.6f * k);
        tail.lineTo(6.3f * k, 18.9f * k);
        tail.lineTo(11.4f * k, 15.4f * k);
        tail.close();
        // 尾巴并进气泡，避免描边在接缝处留下一道内部线。
        body.op(tail, Path.Op.UNION);
        if (filled) {
            c.drawPath(body, filler());
            Paint cl = clear();
            cl.setStyle(Paint.Style.FILL);
            c.drawCircle(9.55f * k, 10.1f * k, 1.0f * k, cl);
            c.drawCircle(14.45f * k, 10.1f * k, 1.0f * k, cl);
        } else {
            Paint s = stroker(k);
            c.drawPath(body, s);
            c.drawCircle(9.55f * k, 10.1f * k, 1.0f * k, filler());
            c.drawCircle(14.45f * k, 10.1f * k, 1.0f * k, filler());
        }
    }

    /** 闲鱼「我的」格：圆脸 + 一条笑弧（原生不是人像剪影）。 */
    private static void face(Canvas c, float k, boolean filled) {
        if (filled) {
            c.drawCircle(12f * k, 12f * k, 8.7f * k, filler());
            Paint cl = clear();
            cl.setStyle(Paint.Style.STROKE);
            cl.setStrokeWidth(1.9f * k);
            cl.setStrokeCap(Paint.Cap.ROUND);
            Path smile = new Path();
            smile.moveTo(8.6f * k, 11.2f * k);
            smile.quadTo(12f * k, 14.6f * k, 15.4f * k, 11.2f * k);
            c.drawPath(smile, cl);
        } else {
            Paint s = stroker(k);
            c.drawCircle(12f * k, 12f * k, 8.7f * k, s);
            Path smile = new Path();
            smile.moveTo(8.6f * k, 11.2f * k);
            smile.quadTo(12f * k, 14.6f * k, 15.4f * k, 11.2f * k);
            c.drawPath(smile, s);
        }
    }

    /**
     * 闲鱼「卖闲置」：实心圆钮里一个「卖」字（原生那颗是黄底黑字）。
     *
     * 颜色由渲染层给，这里只画形状和字；字用负形挖掉，实心版就是「圆 + 透明白字」。
     */
    private static void sell(Canvas c, float k, boolean filled) {
        float cy = 12f * k;
        Paint t = new Paint(Paint.ANTI_ALIAS_FLAG);
        t.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        t.setTextAlign(Paint.Align.CENTER);
        t.setTextSize(10.2f * k);
        Paint.FontMetrics fm = t.getFontMetrics();
        float base = cy - (fm.ascent + fm.descent) / 2f;
        if (filled) {
            c.drawCircle(12f * k, cy, 9.6f * k, filler());
            Paint cl = clear();
            cl.setTypeface(t.getTypeface());
            cl.setTextAlign(Paint.Align.CENTER);
            cl.setTextSize(10.2f * k);
            c.drawText("卖", 12f * k, base, cl);
        } else {
            Paint s = stroker(k);
            c.drawCircle(12f * k, cy, 9.6f * k, s);
            t.setColor(Color.BLACK);
            t.setStyle(Paint.Style.FILL);
            c.drawText("卖", 12f * k, base, t);
        }
    }
}
