package com.aurora.dock;

import com.aurora.dock.apps.jd.JdGlyphs;

import com.aurora.dock.apps.tieba.TiebaGlyphs;

import com.aurora.dock.apps.taobao.TaobaoGlyphs;

import com.aurora.dock.apps.dewu.DewuGlyphs;

import com.aurora.dock.apps.x.XGlyphs;
import com.aurora.dock.apps.spotify.SpotifyGlyphs;
import com.aurora.dock.apps.threads.ThreadsGlyphs;
import com.aurora.dock.apps.muse.MuseGlyphs;
import com.aurora.dock.apps.chatgpt.ChatgptGlyphs;
import com.aurora.dock.apps.github.GithubGlyphs;
import com.aurora.dock.apps.googleplay.GooglePlayGlyphs;
import com.aurora.dock.apps.aliyun.AliyunGlyphs;
import com.aurora.dock.apps.wechat.WechatGlyphs;
import com.aurora.dock.apps.fanqie.FanqieGlyphs;
import com.aurora.dock.apps.xianyu.XianyuGlyphs;
import com.aurora.dock.apps.unicom.UnicomGlyphs;
import com.aurora.dock.apps.telecom.TelecomGlyphs;
import com.aurora.dock.apps.tencentpioneer.TencentPioneerGlyphs;
import com.aurora.dock.apps.xhs.XhsGlyphs;
import com.aurora.dock.apps.youtube.YoutubeGlyphs;
import com.aurora.dock.apps.qq.QqGlyphs;
import com.aurora.dock.apps.pdd.PddGlyphs;
import com.aurora.dock.apps.momo.MomoGlyphs;
import com.aurora.dock.apps.instagram.InstagramGlyphs;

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
public final class HostIcons {

    private static final float GRID = 24f;
    /** 描边宽度：24 网格里 1.9，和各家原生图标的视觉重量接近。 */
    private static final float STROKE = NativeGlyphs.STROKE;

    // ------------------------------------------------------------------ 形状表（编号见 IconKind）

    private static final int HOME = IconKind.HOME;
    private static final int WECHAT = IconKind.WECHAT;
    private static final int CONTACTS = IconKind.CONTACTS;
    private static final int DISCOVER = IconKind.DISCOVER;
    private static final int PERSON = IconKind.PERSON;
    private static final int PEOPLE = IconKind.PEOPLE;
    private static final int CHAT = IconKind.CHAT;
    private static final int VIDEO = IconKind.VIDEO;
    private static final int SHORTS = IconKind.SHORTS;
    private static final int CART = IconKind.CART;
    private static final int BAG = IconKind.BAG;
    private static final int PLUS = IconKind.PLUS;
    private static final int BELL = IconKind.BELL;
    private static final int STAR = IconKind.STAR;
    private static final int GRID4 = IconKind.GRID4;
    private static final int SEARCH = IconKind.SEARCH;
    private static final int TICKET = IconKind.TICKET;
    private static final int FLAME = IconKind.FLAME;
    private static final int LIST = IconKind.LIST;
    private static final int SUBSCRIBE = IconKind.SUBSCRIBE;
    private static final int LIBRARY = IconKind.LIBRARY;
    private static final int PLUS_SQUARE = IconKind.PLUS_SQUARE;
    private static final int FOLDER = IconKind.FOLDER;
    private static final int PHOTO = IconKind.PHOTO;
    private static final int GAME = IconKind.GAME;
    private static final int BOOK = IconKind.BOOK;
    private static final int SHELF = IconKind.SHELF;
    private static final int COIN = IconKind.COIN;
    private static final int DRAMA = IconKind.DRAMA;
    private static final int CITY = IconKind.CITY;
    private static final int SELL = IconKind.SELL;
    private static final int XY_HOME = IconKind.XY_HOME;
    private static final int BUBBLE = IconKind.BUBBLE;
    private static final int FACE = IconKind.FACE;
    private static final int MAIL = IconKind.MAIL;
    private static final int SPARK = IconKind.SPARK;
    private static final int MUSIC_LIBRARY = IconKind.MUSIC_LIBRARY;
    private static final int HEART = IconKind.HEART;
    private static final int SEND = IconKind.SEND;
    private static final int BOT = IconKind.BOT;
    private static final int CLOUD = IconKind.CLOUD;
    private static final int BULB = IconKind.BULB;
    private static final int CHECKBOX = IconKind.CHECKBOX;
    private static final int FEED = IconKind.FEED;
    private static final int SHAPES = IconKind.SHAPES;
    private static final int MUSIC_NOTE = IconKind.MUSIC_NOTE;
    private static final int TRAY = IconKind.TRAY;
    private static final int GROK = IconKind.GROK;
    private static final int TELESCOPE = IconKind.TELESCOPE;
    private static final int DOTS4 = IconKind.DOTS4;
    private static final int PLUS_PLAIN = IconKind.PLUS_PLAIN;
    private static final int CHAT_PLAIN = IconKind.CHAT_PLAIN;
    private static final int PHOTO_STACK = IconKind.PHOTO_STACK;
    private static final int HOME_SOFT = IconKind.HOME_SOFT;
    private static final int DW_LOGO = IconKind.DW_LOGO;
    private static final int DW_BAG = IconKind.DW_BAG;
    private static final int DW_PLANET = IconKind.DW_PLANET;
    private static final int DW_GHOST = IconKind.DW_GHOST;
    private static final int PD_HOME = IconKind.PD_HOME;
    private static final int PD_TVPLAY = IconKind.PD_TVPLAY;
    private static final int PD_TICKET = IconKind.PD_TICKET;
    private static final int PD_CHAT = IconKind.PD_CHAT;
    private static final int PD_MINE = IconKind.PD_MINE;
    private static final int QQ_MESSAGE = IconKind.QQ_MESSAGE;
    private static final int QQ_CHANNEL = IconKind.QQ_CHANNEL;
    private static final int QQ_CONTACT = IconKind.QQ_CONTACT;
    private static final int QQ_ACTIVITY = IconKind.QQ_ACTIVITY;
    private static final int TB_HOME = IconKind.TB_HOME;
    private static final int TB_VIDEO = IconKind.TB_VIDEO;
    private static final int TB_MESSAGE = IconKind.TB_MESSAGE;
    private static final int TB_CART = IconKind.TB_CART;
    private static final int TB_MINE = IconKind.TB_MINE;
    private static final int TI_HOME = IconKind.TI_HOME;
    private static final int TI_BAR = IconKind.TI_BAR;
    private static final int TI_SHOP = IconKind.TI_SHOP;
    private static final int TI_MSG = IconKind.TI_MSG;
    private static final int TI_ME = IconKind.TI_ME;
    private static final int XH_HOME = IconKind.XH_HOME;
    private static final int XH_STORE = IconKind.XH_STORE;
    private static final int XH_POST = IconKind.XH_POST;
    private static final int XH_MSG = IconKind.XH_MSG;
    private static final int XH_ME = IconKind.XH_ME;
    private static final int YT_HOME = IconKind.YT_HOME;
    private static final int YT_SHORTS = IconKind.YT_SHORTS;
    private static final int YT_PLUS = IconKind.YT_PLUS;
    private static final int YT_SUBS = IconKind.YT_SUBS;
    private static final int YT_LIB = IconKind.YT_LIB;
    private static final int WX_CHAT = IconKind.WX_CHAT;
    private static final int WX_CONTACTS = IconKind.WX_CONTACTS;
    private static final int WX_DISCOVER = IconKind.WX_DISCOVER;
    private static final int WX_ME = IconKind.WX_ME;
    private static final int JD_HOME = IconKind.JD_HOME;
    private static final int JD_FAXIAN = IconKind.JD_FAXIAN;
    private static final int JD_MSG = IconKind.JD_MSG;
    private static final int JD_CART = IconKind.JD_CART;
    private static final int JD_MINE = IconKind.JD_MINE;
    private static final int FQ_MALL = IconKind.FQ_MALL;
    private static final int FQ_SHELF = IconKind.FQ_SHELF;
    private static final int FQ_DRAMA = IconKind.FQ_DRAMA;
    private static final int FQ_MINE = IconKind.FQ_MINE;
    private static final int XY2_HOME = IconKind.XY2_HOME;
    private static final int XY2_CITY = IconKind.XY2_CITY;
    private static final int XY2_SELL = IconKind.XY2_SELL;
    private static final int XY2_MSG = IconKind.XY2_MSG;
    private static final int XY2_MINE = IconKind.XY2_MINE;
    private static final int UC_HOME = IconKind.UC_HOME;
    private static final int UC_SERVICE = IconKind.UC_SERVICE;
    private static final int UC_DISCOVER = IconKind.UC_DISCOVER;
    private static final int UC_SHOP = IconKind.UC_SHOP;
    private static final int UC_MINE = IconKind.UC_MINE;
    private static final int TC_HOME = IconKind.TC_HOME;
    private static final int TC_SERVICE = IconKind.TC_SERVICE;
    private static final int TC_LIFE = IconKind.TC_LIFE;
    private static final int TC_MSG = IconKind.TC_MSG;
    private static final int TC_MINE = IconKind.TC_MINE;
    private static final int TP_HOME = IconKind.TP_HOME;
    private static final int TP_GAME = IconKind.TP_GAME;
    private static final int TP_DISCOVER = IconKind.TP_DISCOVER;
    private static final int TP_MINE = IconKind.TP_MINE;
    private static final int TP_PLUS = IconKind.TP_PLUS;
    private static final int GH_INBOX = IconKind.GH_INBOX;
    private static final int GH_EXPLORE = IconKind.GH_EXPLORE;
    private static final int GH_COPILOT = IconKind.GH_COPILOT;
    private static final int PL_GAME = IconKind.PL_GAME;
    private static final int PL_SEARCH = IconKind.PL_SEARCH;
    private static final int PL_BOOK = IconKind.PL_BOOK;
    private static final int PL_PERSON = IconKind.PL_PERSON;
    private static final int CG_FOLDER = IconKind.CG_FOLDER;
    private static final int CG_CODEX = IconKind.CG_CODEX;
    private static final int MM_HOME = IconKind.MM_HOME;
    private static final int MM_FOLLOW = IconKind.MM_FOLLOW;
    private static final int MM_LIVE = IconKind.MM_LIVE;
    private static final int MM_CHAT = IconKind.MM_CHAT;
    private static final int MM_MORE = IconKind.MM_MORE;
    private static final int MM_UNIVERSE = IconKind.MM_UNIVERSE;
    private static final int X_HOME = IconKind.X_HOME;
    private static final int X_SEARCH = IconKind.X_SEARCH;
    private static final int X_GROK = IconKind.X_GROK;
    private static final int X_BELL = IconKind.X_BELL;
    private static final int X_CHAT = IconKind.X_CHAT;
    private static final int SP_HOME = IconKind.SP_HOME;
    private static final int SP_SEARCH = IconKind.SP_SEARCH;
    private static final int SP_LIBRARY = IconKind.SP_LIBRARY;
    private static final int SP_LOGO = IconKind.SP_LOGO;
    private static final int SP_PLUS = IconKind.SP_PLUS;
    private static final int TH_HOME = IconKind.TH_HOME;
    private static final int TH_PLANE = IconKind.TH_PLANE;
    private static final int TH_PLUS = IconKind.TH_PLUS;
    private static final int TH_HEART = IconKind.TH_HEART;
    private static final int TH_PERSON = IconKind.TH_PERSON;
    private static final int MU_CHAT = IconKind.MU_CHAT;
    private static final int MU_FEED = IconKind.MU_FEED;
    private static final int MU_BULB = IconKind.MU_BULB;
    private static final int MU_CHECK = IconKind.MU_CHECK;
    private static final int MU_SHAPES = IconKind.MU_SHAPES;
    private static final int CG_HOME = IconKind.CG_HOME;
    private static final int CG_DOTS = IconKind.CG_DOTS;
    private static final int CG_PHOTO = IconKind.CG_PHOTO;
    private static final int CG_GRID = IconKind.CG_GRID;
    private static final int GH_HOME = IconKind.GH_HOME;
    private static final int PL_GRID = IconKind.PL_GRID;
    private static final int IG_HOME = IconKind.IG_HOME;
    private static final int IG_REELS = IconKind.IG_REELS;
    private static final int IG_DIRECT = IconKind.IG_DIRECT;
    private static final int IG_SEARCH = IconKind.IG_SEARCH;
    private static final int IG_PROFILE = IconKind.IG_PROFILE;
    private static final int KINDS = IconKind.KINDS;



    /** [形状][0 = 未点击线性 · 1 = 点击实心] */
    private static final Bitmap[][] CACHE = new Bitmap[KINDS][2];
    private static int cacheSize = 0;

    private HostIcons() {
    }

    // ------------------------------------------------------------------ 对外

    /** 未点击（线性）。 */
    public static Bitmap line(String pkg, String label, int index, int count, float density) {
        return bitmap(pkg, label, index, count, density, false);
    }

    /** 点击 / 拖动高亮（实心）。 */
    public static Bitmap fill(String pkg, String label, int index, int count, float density) {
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
    public static int kindOf(String pkg, String label, int index, int count) {
        if (Hosts.textOnly(pkg)) return -1;
        // 0.2.15（用户定）：图标不靠识别猜，靠规格绑。
        // 顺序：① 本家覆盖表 → ② 规格 tab 集合按名对号 → ③ 文字语义
        // （只收规格集合里有的图标）→ ④ 规格槽位 → ⑤ 文字语义兜底 → ⑥ 下标兜底。
        String s = label == null ? "" : label.trim();
        if (!s.isEmpty()) {
            int perApp = Hosts.iconKindForLabel(pkg, s);
            if (perApp >= 0) return perApp;
            int spec = specKindForLabel(pkg, s);
            if (spec >= 0) return spec;
        }
        int byHost = byHost(pkg, index, count);
        int byText = byText(pkg, label);
        if (byText >= 0 && inSpecTable(pkg, byText)) {
            // 「我的」永远在最后一格 —— 压过文字识别，避免「我的淘宝」被判成购物。
            if (byText == PERSON && byHost >= 0 && byHost != PERSON && count > 1
                    && index != count - 1) {
                return byHost;
            }
            return byText;
        }
        if (byHost >= 0) return byHost;
        if (byText >= 0) return byText;
        return byIndex(index, count);
    }

    /** 规格 tab 集合对号：标签与本家规格标签互含即认，图标取规格表同位。 */
    private static int specKindForLabel(String pkg, String s) {
        String[] labels = Hosts.tabLabels(pkg);
        int[] icons = Hosts.iconKindTable(pkg);
        if (labels == null || icons == null) return -1;
        int n = Math.min(labels.length, icons.length);
        for (int i = 0; i < n; i++) {
            String t = labels[i];
            if (t == null || t.length() < 2) continue;
            if (s.equalsIgnoreCase(t) || s.contains(t) || t.contains(s)) {
                return icons[i];
            }
        }
        return -1;
    }

    private static boolean inSpecTable(String pkg, int kind) {
        int[] icons = Hosts.iconKindTable(pkg);
        if (icons == null) return true;
        for (int v : icons) if (v == kind) return true;
        return false;
    }

    /**
     * 各宿主底栏的固定顺序（按真实原生底栏）。
     *
     * 表本身在各家 Assets 里（iconKinds 显式档 + iconKindTable 兜底表，0.2.5 搬入），
     * 这里只剩通用算法：显式档直接取，兜底表在格子数对不上时按比例映射，
     * 不会整排错位。越界下标返回 -1（旧实现显式档直接 arr[index] 会抛异常，
     * 调用方从不传越界下标，这里改成安全返回）。
     */
    private static int byHost(String pkg, int index, int count) {
        if (index < 0 || count <= 0) return -1;
        int[] explicit = Hosts.iconKinds(pkg, count);
        if (explicit != null) {
            return index < explicit.length ? explicit[index] : -1;
        }
        int[] table = Hosts.iconKindTable(pkg);
        if (table == null) return -1;
        if (count == table.length) {
            return index < table.length ? table[index] : -1;
        }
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
            return Hosts.shopIconIsCart(pkg) ? CART : BAG;
        }
        if (s.contains("领券") || s.contains("优惠") || s.contains("卡券")
                || s.contains("权益") || s.contains("券")) return TICKET;
        // 微信的通讯录是「人像 + 右侧两条横线」，QQ 的「联系人」是两个人，形状不一样。
        if (s.contains("通讯录")) return CONTACTS;
        if (s.contains("联系人") || low.equals("contacts")) {
            return Hosts.contactsIconIsBook(pkg) ? CONTACTS : PEOPLE;
        }
        if (s.contains("微信")) return WECHAT;
        // 闲鱼第二格以前叫「会玩」，7.29.50 改叫「同城」：两套文字都落到定位针那一颗（能力位在闲鱼 Assets）。
        if (Hosts.cityIconIsPin(pkg) && (s.contains("同城") || s.contains("会玩"))) return CITY;
        // 快手的第二格叫「精选」，画的是罗盘（和「发现」同一颗）。
        if (s.contains("发现") || s.contains("探索") || s.contains("社区")
                || s.contains("广场") || s.contains("精选")
                || low.equals("discover") || low.equals("explore")) return DISCOVER;
        // 贴吧的「进吧」是并联的贴吧列表，「小卖部」是购物袋。
        if (s.contains("进吧") || s.contains("贴吧")) return LIST;
        if (s.contains("小卖部")) return BAG;
        // GitHub「Inbox」是收件托盘，不是气泡（2026-12-15 截图确认）。
        if (low.equals("inbox") || s.contains("收件箱")) return TRAY;
        if (s.contains("消息") || s.contains("聊天") || s.contains("私信")
                || s.contains("会话") || low.equals("messages") || low.equals("direct")
                || low.equals("chat") || low.equals("chats")) {
            return Hosts.messageIconIsBubble(pkg) ? BUBBLE : CHAT;
        }
        // 0.2.15 真机截图定版的词：Copilot=机器人、Dots=云朵、Premium=圆弧。
        if (low.equals("grok") || s.contains("Grok")) return GROK;
        if (low.equals("copilot") || s.contains("Copilot")) return BOT;
        if (low.equals("dots") || low.equals("dot")) return CLOUD;
        if (low.equals("premium") || s.contains("Premium")) return MUSIC_NOTE;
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
        if (s.contains("发布") || s.contains("创作") || s.contains("创建") || s.contains("拍摄") || s.contains("发帖")
                || s.contains("卖闲置") || s.equals("＋") || s.equals("+")
                || low.equals("create") || low.equals("post") || low.equals("sell")) {
            if (Hosts.plusIconIsSell(pkg)) return SELL;
            return Hosts.plusIconIsSquare(pkg) ? PLUS_SQUARE : PLUS;
        }
        if (s.contains("动态") || s.contains("关注")) return STAR;
        // Muse（Meta 个人代理）的底栏词（2026-12-15 截图定版）：目标=勾选框、构想=灯泡。
        if (s.contains("目标") || low.equals("goals")) return CHECKBOX;
        if (s.contains("构想") || low.equals("ideas")) return BULB;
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
            return Hosts.personIconIsFace(pkg) ? FACE : PERSON;
        }
        // 得物第二格「购买」是商城入口，归购物袋。
        if (s.contains("购买") || s.contains("好物")) return BAG;
        if (s.contains("首页") || s.contains("主页") || s.contains("得物") || s.contains("闲鱼")
                || low.equals("home")) {
            return Hosts.homeIconIsXy(pkg) ? XY_HOME : HOME;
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
            case HOME: NativeGlyphs.home(c, p, k, filled); break;
            case WECHAT: WechatGlyphs.wechat(c, p, k, filled); break;
            case CONTACTS: WechatGlyphs.contacts(c, p, k, filled); break;
            case DISCOVER: discover(c, p, k, filled); break;
            case PERSON: NativeGlyphs.person(c, p, k, filled); break;
            case PEOPLE: people(c, p, k, filled); break;
            case CHAT: chat(c, p, k, filled); break;
            case VIDEO: video(c, p, k, filled); break;
            case SHORTS: YoutubeGlyphs.shorts(c, p, k, filled); break;
            case CART: cart(c, p, k, filled); break;
            case BAG: bag(c, p, k, filled); break;
            case PLUS: plus(c, p, k, filled); break;
            case BELL: NativeGlyphs.bell(c, p, k, filled); break;
            case STAR: QqGlyphs.star(c, p, k, filled); break;
            case GRID4: NativeGlyphs.grid4(c, p, k, filled); break;
            case SEARCH: NativeGlyphs.search(c, p, k, filled); break;
            case TICKET: PddGlyphs.ticket(c, p, k, filled); break;
            case FLAME: XhsGlyphs.flame(c, p, k, filled); break;
            case SUBSCRIBE: YoutubeGlyphs.subscribe(c, p, k, filled); break;
            case LIBRARY: YoutubeGlyphs.library(c, p, k, filled); break;
            case PLUS_SQUARE: XhsGlyphs.plusSquare(c, p, k, filled); break;
            case FOLDER: AliyunGlyphs.folder(c, p, k, filled); break;
            case PHOTO: AliyunGlyphs.photo(c, p, k, filled); break;
            case GAME: NativeGlyphs.game(c, p, k, filled); break;
            case BOOK: FanqieGlyphs.book(c, p, k, filled); break;
            case SHELF: FanqieGlyphs.shelf(c, k, filled); break;
            case COIN: coin(c, k, filled); break;
            case DRAMA: FanqieGlyphs.drama(c, k, filled); break;
            case CITY: XianyuGlyphs.city(c, k, filled); break;
            case SELL: XianyuGlyphs.sell(c, k, filled); break;
            case XY_HOME: XianyuGlyphs.xyHome(c, k, filled); break;
            case BUBBLE: XianyuGlyphs.bubble(c, k, filled); break;
            case FACE: XianyuGlyphs.face(c, k, filled); break;
            case MAIL: mail(c, p, k, filled); break;
            case SPARK: spark(c, p, k, filled); break;
            case MUSIC_LIBRARY: musicLibrary(c, p, k, filled); break;
            case HEART: NativeGlyphs.heart(c, p, k, filled); break;
            case SEND: NativeGlyphs.send(c, p, k, filled); break;
            case BOT: GithubGlyphs.bot(c, p, k, filled); break;
            case CLOUD: cloud(c, p, k, filled); break;
            case BULB: NativeGlyphs.bulb(c, p, k, filled); break;
            case CHECKBOX: NativeGlyphs.checkbox(c, p, k, filled); break;
            case FEED: NativeGlyphs.feed(c, p, k, filled); break;
            case SHAPES: shapes(c, p, k, filled); break;
            case MUSIC_NOTE: NativeGlyphs.musicNote(c, p, k, filled); break;
            case TRAY: GithubGlyphs.tray(c, p, k, filled); break;
            case GROK: grok(c, p, k, filled); break;
            case TELESCOPE: GithubGlyphs.telescope(c, p, k, filled); break;
            case DOTS4: dots4(c, p, k, filled); break;
            case PLUS_PLAIN: NativeGlyphs.plusPlain(c, p, k, filled); break;
            case CHAT_PLAIN: NativeGlyphs.chatPlain(c, p, k, filled); break;
            case PHOTO_STACK: NativeGlyphs.photoStack(c, p, k, filled); break;
            case HOME_SOFT: NativeGlyphs.homeSoft(c, p, k, filled); break;
            case X_HOME: XGlyphs.xHome(c, p, k, filled); break;
            case X_SEARCH: XGlyphs.xSearch(c, p, k, filled); break;
            case X_GROK: XGlyphs.xGrok(c, p, k, filled); break;
            case X_BELL: XGlyphs.xBell(c, p, k, filled); break;
            case X_CHAT: XGlyphs.xChat(c, p, k, filled); break;
            case SP_HOME: SpotifyGlyphs.spHome(c, p, k, filled); break;
            case SP_SEARCH: SpotifyGlyphs.spSearch(c, p, k, filled); break;
            case SP_LIBRARY: SpotifyGlyphs.spLibrary(c, p, k, filled); break;
            case SP_LOGO: SpotifyGlyphs.spLogo(c, p, k, filled); break;
            case SP_PLUS: SpotifyGlyphs.spPlus(c, p, k, filled); break;
            case TH_HOME: ThreadsGlyphs.thHome(c, p, k, filled); break;
            case TH_PLANE: ThreadsGlyphs.thPlane(c, p, k, filled); break;
            case TH_PLUS: ThreadsGlyphs.thPlus(c, p, k, filled); break;
            case TH_HEART: ThreadsGlyphs.thHeart(c, p, k, filled); break;
            case TH_PERSON: ThreadsGlyphs.thPerson(c, p, k, filled); break;
            case MU_CHAT: MuseGlyphs.muChat(c, p, k, filled); break;
            case MU_FEED: MuseGlyphs.muFeed(c, p, k, filled); break;
            case MU_BULB: MuseGlyphs.muBulb(c, p, k, filled); break;
            case MU_CHECK: MuseGlyphs.muCheck(c, p, k, filled); break;
            case MU_SHAPES: MuseGlyphs.muShapes(c, p, k, filled); break;
            case CG_HOME: ChatgptGlyphs.cgHome(c, p, k, filled); break;
            case CG_DOTS: ChatgptGlyphs.cgDots(c, p, k, filled); break;
            case CG_PHOTO: ChatgptGlyphs.cgPhoto(c, p, k, filled); break;
            case CG_GRID: ChatgptGlyphs.cgGrid(c, p, k, filled); break;
            case GH_HOME: GithubGlyphs.ghHome(c, p, k, filled); break;
            case PL_GRID: GooglePlayGlyphs.plGrid(c, p, k, filled); break;
            case DW_LOGO: DewuGlyphs.dwLogo(c, p, k, filled); break;
            case DW_BAG: DewuGlyphs.dwBag(c, p, k, filled); break;
            case DW_PLANET: DewuGlyphs.dwPlanet(c, p, k, filled); break;
            case DW_GHOST: DewuGlyphs.dwGhost(c, p, k, filled); break;
            case PD_HOME: PddGlyphs.pdHome(c, p, k, filled); break;
            case PD_TVPLAY: PddGlyphs.pdTvplay(c, p, k, filled); break;
            case PD_TICKET: PddGlyphs.pdTicket(c, p, k, filled); break;
            case PD_CHAT: PddGlyphs.pdChat(c, p, k, filled); break;
            case PD_MINE: PddGlyphs.pdMine(c, p, k, filled); break;
            case QQ_MESSAGE: QqGlyphs.qqMessage(c, p, k, filled); break;
            case QQ_CHANNEL: QqGlyphs.qqChannel(c, p, k, filled); break;
            case QQ_CONTACT: QqGlyphs.qqContact(c, p, k, filled); break;
            case QQ_ACTIVITY: QqGlyphs.qqActivity(c, p, k, filled); break;
            case TB_HOME: TaobaoGlyphs.tbHome(c, p, k, filled); break;
            case TB_VIDEO: TaobaoGlyphs.tbVideo(c, p, k, filled); break;
            case TB_MESSAGE: TaobaoGlyphs.tbMessage(c, p, k, filled); break;
            case TB_CART: TaobaoGlyphs.tbCart(c, p, k, filled); break;
            case TB_MINE: TaobaoGlyphs.tbMine(c, p, k, filled); break;
            case TI_HOME: TiebaGlyphs.tiHome(c, p, k, filled); break;
            case TI_BAR: TiebaGlyphs.tiBar(c, p, k, filled); break;
            case TI_SHOP: TiebaGlyphs.tiShop(c, p, k, filled); break;
            case TI_MSG: TiebaGlyphs.tiMsg(c, p, k, filled); break;
            case TI_ME: TiebaGlyphs.tiMe(c, p, k, filled); break;
            case XH_HOME: XhsGlyphs.xhHome(c, p, k, filled); break;
            case XH_STORE: XhsGlyphs.xhStore(c, p, k, filled); break;
            case XH_POST: XhsGlyphs.xhPost(c, p, k, filled); break;
            case XH_MSG: XhsGlyphs.xhMsg(c, p, k, filled); break;
            case XH_ME: XhsGlyphs.xhMe(c, p, k, filled); break;
            case YT_HOME: YoutubeGlyphs.ytHome(c, p, k, filled); break;
            case YT_SHORTS: YoutubeGlyphs.ytShorts(c, p, k, filled); break;
            case YT_PLUS: YoutubeGlyphs.ytPlus(c, p, k, filled); break;
            case YT_SUBS: YoutubeGlyphs.ytSubs(c, p, k, filled); break;
            case YT_LIB: YoutubeGlyphs.ytLib(c, p, k, filled); break;
            case WX_CHAT: WechatGlyphs.wxChat(c, p, k, filled); break;
            case WX_CONTACTS: WechatGlyphs.wxContacts(c, p, k, filled); break;
            case WX_DISCOVER: WechatGlyphs.wxDiscover(c, p, k, filled); break;
            case WX_ME: WechatGlyphs.wxMe(c, p, k, filled); break;
            case JD_HOME: JdGlyphs.jdHome(c, p, k, filled); break;
            case JD_FAXIAN: JdGlyphs.jdFaxian(c, p, k, filled); break;
            case JD_MSG: JdGlyphs.jdMsg(c, p, k, filled); break;
            case JD_CART: JdGlyphs.jdCart(c, p, k, filled); break;
            case JD_MINE: JdGlyphs.jdMine(c, p, k, filled); break;
            case FQ_MALL: FanqieGlyphs.fqMall(c, p, k, filled); break;
            case FQ_SHELF: FanqieGlyphs.fqShelf(c, p, k, filled); break;
            case FQ_DRAMA: FanqieGlyphs.fqDrama(c, p, k, filled); break;
            case FQ_MINE: FanqieGlyphs.fqMine(c, p, k, filled); break;
            case XY2_HOME: XianyuGlyphs.xyHome(c, p, k, filled); break;
            case XY2_CITY: XianyuGlyphs.xyCity(c, p, k, filled); break;
            case XY2_SELL: XianyuGlyphs.xySell(c, p, k, filled); break;
            case XY2_MSG: XianyuGlyphs.xyMsg(c, p, k, filled); break;
            case XY2_MINE: XianyuGlyphs.xyMine(c, p, k, filled); break;
            case UC_HOME: UnicomGlyphs.ucHome(c, p, k, filled); break;
            case UC_SERVICE: UnicomGlyphs.ucService(c, p, k, filled); break;
            case UC_DISCOVER: UnicomGlyphs.ucDiscover(c, p, k, filled); break;
            case UC_SHOP: UnicomGlyphs.ucShop(c, p, k, filled); break;
            case UC_MINE: UnicomGlyphs.ucMine(c, p, k, filled); break;
            case TC_HOME: TelecomGlyphs.tcHome(c, p, k, filled); break;
            case TC_SERVICE: TelecomGlyphs.tcService(c, p, k, filled); break;
            case TC_LIFE: TelecomGlyphs.tcLife(c, p, k, filled); break;
            case TC_MSG: TelecomGlyphs.tcMsg(c, p, k, filled); break;
            case TC_MINE: TelecomGlyphs.tcMine(c, p, k, filled); break;
            case TP_HOME: TencentPioneerGlyphs.tpHome(c, p, k, filled); break;
            case TP_GAME: TencentPioneerGlyphs.tpGame(c, p, k, filled); break;
            case GH_INBOX: GithubGlyphs.tray(c, p, k, filled); break;
            case GH_EXPLORE: GithubGlyphs.telescope(c, p, k, filled); break;
            case GH_COPILOT: GithubGlyphs.bot(c, p, k, filled); break;
            case PL_GAME: GooglePlayGlyphs.plGame(c, p, k, filled); break;
            case PL_SEARCH: GooglePlayGlyphs.plSearch(c, p, k, filled); break;
            case PL_BOOK: GooglePlayGlyphs.plBook(c, p, k, filled); break;
            case PL_PERSON: GooglePlayGlyphs.plPerson(c, p, k, filled); break;
            case CG_FOLDER: ChatgptGlyphs.cgFolder(c, p, k, filled); break;
            case CG_CODEX: ChatgptGlyphs.cgCodex(c, p, k, filled); break;
            case TP_DISCOVER: TencentPioneerGlyphs.tpDiscover(c, p, k, filled); break;
            case TP_MINE: TencentPioneerGlyphs.tpMine(c, p, k, filled); break;
            case TP_PLUS: TencentPioneerGlyphs.tpPlus(c, p, k, filled); break;
            case MM_HOME: MomoGlyphs.mmHome(c, p, k, filled); break;
            case MM_FOLLOW: MomoGlyphs.mmFollow(c, p, k, filled); break;
            case MM_LIVE: MomoGlyphs.mmLive(c, p, k, filled); break;
            case MM_CHAT: MomoGlyphs.mmChat(c, p, k, filled); break;
            case MM_MORE: MomoGlyphs.mmMore(c, p, k, filled); break;
            case MM_UNIVERSE: MomoGlyphs.mmUniverse(c, p, k, filled); break;
            case IG_HOME: InstagramGlyphs.igHome(c, p, k, filled); break;
            case IG_REELS: InstagramGlyphs.igReels(c, p, k, filled); break;
            case IG_DIRECT: InstagramGlyphs.igDirect(c, p, k, filled); break;
            case IG_SEARCH: InstagramGlyphs.igSearch(c, p, k, filled); break;
            case IG_PROFILE: InstagramGlyphs.igProfile(c, p, k, filled); break;
            default: listIcon(c, p, k, filled); break;
        }
        return b;
    }

    // ------------------------------------------------- 两套画法的公共笔刷

    private static Paint stroker(float k) { return NativeGlyphs.stroker(k); }
    private static Paint clear() { return NativeGlyphs.clear(); }
    private static Paint dotPaint(Paint src) { return NativeGlyphs.dotPaint(src); }
    private static Paint filler() { return NativeGlyphs.filler(); }
    private static void cutFace(Canvas c, Path path) { NativeGlyphs.cutFace(c, path); }
    private static void cutEdge(Canvas c, float k, Path path) { NativeGlyphs.cutEdge(c, k, path); }
    private static void part(Canvas c, float k, boolean filled, Path path) { NativeGlyphs.part(c, k, filled, path); }

    /**
     * 描边笔。线框版用它；实心版只在「把手 / 十字」这类没有面积的路径上用它。
     */

    /** 实心版挖掉一块「面」（门洞、三角、指针、小点）。 */

    /** 实心版挖掉一条「线」（十字、虚线：这类路径没有面积，只能描边清）。 */

    /**
     * 一块部件：**线框和实心用同一份路径**，只有描边 / 填色的区别。
     *
     * 0.1.29 起，这几个宿主（QQ / 小红书 / 淘宝 / 拼多多 / 得物）的每一颗图标都只写一份几何，
     * 两套画法共用。以前两种模式各画各的坐标（比如人像：实心 r3.8、线框 r3.5），
     * 用户看着就是「线框和实心不是一个图标」。
     */

    /** 实心版里挖掉一块（细节线、内部图形）。 */

    // ---------------------------------------------------------------- 房子


    private static void home(Canvas c, Paint p, float k, boolean filled) {
        // 线框 / 实心共用这一份轮廓（屋顶 + 墙），只挖一扇门。
        // 墙是竖的、屋檐有小唇边（斜墙版看着像五边形）。
        Path body = new Path();
        body.moveTo(12f * k, 3.2f * k);
        body.quadTo(12.5f * k, 3.2f * k, 13.0f * k, 3.6f * k);
        body.lineTo(20.4f * k, 10.2f * k);
        body.quadTo(21.1f * k, 10.9f * k, 20.6f * k, 11.9f * k);
        body.lineTo(19.4f * k, 11.9f * k);
        body.lineTo(19.4f * k, 19.8f * k);
        body.quadTo(19.4f * k, 20.8f * k, 18.4f * k, 20.8f * k);
        body.lineTo(5.6f * k, 20.8f * k);
        body.quadTo(4.6f * k, 20.8f * k, 4.6f * k, 19.8f * k);
        body.lineTo(4.6f * k, 11.9f * k);
        body.lineTo(3.4f * k, 11.9f * k);
        body.quadTo(2.9f * k, 10.9f * k, 3.6f * k, 10.2f * k);
        body.lineTo(11.0f * k, 3.6f * k);
        body.quadTo(11.5f * k, 3.2f * k, 12f * k, 3.2f * k);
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

    /** 把描边画笔复制成实心点用的画笔（线性版里的三个小点）。 */

    // -------------------------------------------------------------- 通讯录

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

    // ---------------------------------------------------------------- 火 / 列表

    /** YouTube「订阅」：矩形（屏幕）+ 播放三角，上面两条短横线（列表）。 */

    /** YouTube「资料库」：两个叠起来的矩形 + 前面那个里的播放三角。 */

    /** 小红书中间那颗＋：实心圆角方块 + 白加号（原生就是方块，不是圆圈）。 */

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

    /**
     * 游戏手柄（腾讯先锋「游戏」那一格）。
     *
     * 线框 / 实心共用同一份手柄轮廓：实心只在同一块区域里挖出十字键和两颗按键，
     * 外形和线框逐点一致 —— 长按拖动切到实心时不会「换了一个图标」。
     */
    private static void game(Canvas c, Paint p, float k, boolean filled) {
        Path pad = new Path();
        pad.moveTo(7.2f * k, 5.8f * k);
        pad.lineTo(16.8f * k, 5.8f * k);
        pad.quadTo(19.4f * k, 5.8f * k, 20.4f * k, 8.6f * k);
        pad.lineTo(21.8f * k, 15.8f * k);
        pad.quadTo(22.2f * k, 18.8f * k, 19.8f * k, 19.2f * k);
        pad.quadTo(18.2f * k, 19.5f * k, 17.0f * k, 17.4f * k);
        pad.lineTo(15.6f * k, 15.2f * k);
        pad.lineTo(8.4f * k, 15.2f * k);
        pad.lineTo(7.0f * k, 17.4f * k);
        pad.quadTo(5.8f * k, 19.5f * k, 4.2f * k, 19.2f * k);
        pad.quadTo(1.8f * k, 18.8f * k, 2.2f * k, 15.8f * k);
        pad.lineTo(3.6f * k, 8.6f * k);
        pad.quadTo(4.6f * k, 5.8f * k, 7.2f * k, 5.8f * k);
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

    /** 书架（番茄小说「书架」）：三本竖着的书 + 一条隔板，和「书城」那叠斜书一眼分得开。 */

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

    /**
     * 闲鱼「同城」：上尖下圆的定位针 + 中心一点。
     *
     * 用户 7.29.50 截图核对过：第二格不是火焰、也不是榜单，是这个 pin。
     */

    /**
     * 闲鱼「闲鱼」格：上尖下圆的圆角五边形，中间一竖。
     *
     * 用户截图核对：这一格既不是通用房子，也不是小黄鱼，就是这个形状。
     */

    /** 闲鱼「消息」格：一个圆角气泡 + 左下小尾巴 + 两只眼睛。 */

    /** 闲鱼「我的」格：圆脸 + 一条笑弧（原生不是人像剪影）。 */
    /** 爱心（Threads「活动」）。 */
    private static void heart(Canvas c, Paint p, float k, boolean filled) {
        Path h = new Path();
        h.moveTo(12f * k, 20.2f * k);
        h.cubicTo(5.2f * k, 15.4f * k, 3.4f * k, 11.8f * k, 3.4f * k, 8.4f * k);
        h.cubicTo(3.4f * k, 5.4f * k, 5.6f * k, 3.6f * k, 8.0f * k, 3.6f * k);
        h.cubicTo(9.8f * k, 3.6f * k, 11.2f * k, 4.6f * k, 12f * k, 6.0f * k);
        h.cubicTo(12.8f * k, 4.6f * k, 14.2f * k, 3.6f * k, 16.0f * k, 3.6f * k);
        h.cubicTo(18.4f * k, 3.6f * k, 20.6f * k, 5.4f * k, 20.6f * k, 8.4f * k);
        h.cubicTo(20.6f * k, 11.8f * k, 18.8f * k, 15.4f * k, 12f * k, 20.2f * k);
        h.close();
        c.drawPath(h, p);
    }

    /** 信封：圆角矩形 + V 形封口线（X「私信」）。 */
    private static void mail(Canvas c, Paint p, float k, boolean filled) {
        Path box = new Path();
        box.addRoundRect(3.2f * k, 5.6f * k, 20.8f * k, 18.4f * k, 2.2f * k, 2.2f * k,
                Path.Direction.CW);
        c.drawPath(box, p);
        Path flap = new Path();
        flap.moveTo(4.4f * k, 7.2f * k);
        flap.lineTo(12f * k, 13.2f * k);
        flap.lineTo(19.6f * k, 7.2f * k);
        if (filled) {
            Paint cl = clear();
            cl.setStyle(Paint.Style.STROKE);
            cl.setStrokeWidth(1.8f * k);
            cl.setStrokeCap(Paint.Cap.ROUND);
            cl.setStrokeJoin(Paint.Join.ROUND);
            c.drawPath(flap, cl);
        } else {
            c.drawPath(flap, p);
        }
    }

    /** 四角星芒（X「Grok」）：四条弧收向中心。 */
    private static void spark(Canvas c, Paint p, float k, boolean filled) {
        Path s = new Path();
        s.moveTo(12f * k, 3.0f * k);
        s.quadTo(13.4f * k, 10.6f * k, 21f * k, 12f * k);
        s.quadTo(13.4f * k, 13.4f * k, 12f * k, 21f * k);
        s.quadTo(10.6f * k, 13.4f * k, 3.0f * k, 12f * k);
        s.quadTo(10.6f * k, 10.6f * k, 12f * k, 3.0f * k);
        s.close();
        c.drawPath(s, p);
    }

    /** 音乐库（Spotify）：两根竖条 + 一根斜条（条间留缝，线框版不糊成一团）。 */
    private static void musicLibrary(Canvas c, Paint p, float k, boolean filled) {
        Paint bar = filled ? filler() : stroker(k);
        bar.setStrokeCap(Paint.Cap.ROUND);
        Path b1 = new Path();
        b1.addRoundRect(4.4f * k, 4.6f * k, 6.8f * k, 19.4f * k, 1.2f * k, 1.2f * k,
                Path.Direction.CW);
        c.drawPath(b1, bar);
        Path b2 = new Path();
        b2.addRoundRect(9.2f * k, 4.6f * k, 11.6f * k, 19.4f * k, 1.2f * k, 1.2f * k,
                Path.Direction.CW);
        c.drawPath(b2, bar);
        Path b3 = new Path();
        b3.moveTo(17.6f * k, 5.4f * k);
        b3.lineTo(20.0f * k, 6.6f * k);
        b3.lineTo(16.6f * k, 19.4f * k);
        b3.lineTo(14.2f * k, 18.2f * k);
        b3.close();
        c.drawPath(b3, bar);
    }

    /** 纸飞机（Threads「私信」）：真机截图里机头朝右（不是朝右上），机身折线 + 中缝。 */
    private static void send(Canvas c, Paint p, float k, boolean filled) {
        Path body = new Path();
        body.moveTo(20.8f * k, 12f * k);
        body.lineTo(3.6f * k, 4.8f * k);
        body.lineTo(9.4f * k, 12f * k);
        body.lineTo(3.6f * k, 19.2f * k);
        body.close();
        c.drawPath(body, p);
        Path seam = new Path();
        seam.moveTo(9.4f * k, 12f * k);
        seam.lineTo(20.8f * k, 12f * k);
        if (filled) {
            Paint cl = clear();
            cl.setStyle(Paint.Style.STROKE);
            cl.setStrokeWidth(1.6f * k);
            cl.setStrokeCap(Paint.Cap.ROUND);
            c.drawPath(seam, cl);
        } else {
            c.drawPath(seam, p);
        }
    }

    /**
     * Copilot（GitHub）：真机截图里原生是猫头鹰脸——圆顶头、两只并排的竖椭圆大眼、
     * 眼下两道小竖缝，不是带天线的机器人头。线框/实心共用同一份几何。
     */
    private static void bot(Canvas c, Paint p, float k, boolean filled) {
        // Copilot 猫头鹰脸：头是圆顶窄身，两只竖椭圆眼居中。
        Path head = new Path();
        head.moveTo(4.6f * k, 13.0f * k);
        head.cubicTo(4.6f * k, 7.4f * k, 7.8f * k, 3.8f * k, 12f * k, 3.8f * k);
        head.cubicTo(16.2f * k, 3.8f * k, 19.4f * k, 7.4f * k, 19.4f * k, 13.0f * k);
        head.cubicTo(19.4f * k, 17.8f * k, 16.0f * k, 20.4f * k, 12f * k, 20.4f * k);
        head.cubicTo(8.0f * k, 20.4f * k, 4.6f * k, 17.8f * k, 4.6f * k, 13.0f * k);
        head.close();
        part(c, k, filled, head);
        Path eyes = new Path();
        eyes.addOval(new RectF(6.8f * k, 6.8f * k, 11.0f * k, 14.2f * k), Path.Direction.CW);
        eyes.addOval(new RectF(13.0f * k, 6.8f * k, 17.2f * k, 14.2f * k), Path.Direction.CW);
        Path slits = new Path();
        slits.moveTo(10.4f * k, 16.2f * k);
        slits.lineTo(10.4f * k, 18.4f * k);
        slits.moveTo(13.6f * k, 16.2f * k);
        slits.lineTo(13.6f * k, 18.4f * k);
        if (filled) {
            cutFace(c, eyes);
            cutEdge(c, k, slits);
        } else {
            c.drawPath(eyes, stroker(k));
            c.drawPath(slits, stroker(k));
        }
    }

    /**
     * Dots（ChatGPT）：真机截图里原生是带花边的蓬松云团，云里有两道小弧（像闭着的眼），
     * 不是光滑的普通云。用几个圆并出花边轮廓，两套共用。
     */
    private static void cloud(Canvas c, Paint p, float k, boolean filled) {
        Path cl = new Path();
        cl.addCircle(8.2f * k, 14.6f * k, 3.6f * k, Path.Direction.CW);
        Path tmp = new Path();
        tmp.addCircle(8.4f * k, 9.8f * k, 3.3f * k, Path.Direction.CW);
        cl.op(tmp, Path.Op.UNION);
        tmp.reset();
        tmp.addCircle(12.4f * k, 7.6f * k, 3.5f * k, Path.Direction.CW);
        cl.op(tmp, Path.Op.UNION);
        tmp.reset();
        tmp.addCircle(16.4f * k, 9.8f * k, 3.3f * k, Path.Direction.CW);
        cl.op(tmp, Path.Op.UNION);
        tmp.reset();
        tmp.addCircle(16.2f * k, 14.6f * k, 3.6f * k, Path.Direction.CW);
        cl.op(tmp, Path.Op.UNION);
        tmp.reset();
        tmp.addRect(7.6f * k, 11.0f * k, 16.8f * k, 17.4f * k, Path.Direction.CW);
        cl.op(tmp, Path.Op.UNION);
        part(c, k, filled, cl);
        Path eyes = new Path();
        eyes.arcTo(new RectF(8.2f * k, 10.2f * k, 10.8f * k, 12.8f * k), 180f, 180f);
        eyes.arcTo(new RectF(13.4f * k, 10.2f * k, 16.0f * k, 12.8f * k), 180f, 180f);
        if (filled) {
            Paint cl2 = clear();
            cl2.setStyle(Paint.Style.STROKE);
            cl2.setStrokeWidth(1.6f * k);
            cl2.setStrokeCap(Paint.Cap.ROUND);
            c.drawPath(eyes, cl2);
        } else {
            c.drawPath(eyes, stroker(k));
        }
    }

    /** 灯泡（Muse「构想」）：灯身 + 灯座两条线。 */
    private static void bulb(Canvas c, Paint p, float k, boolean filled) {
        Path body = new Path();
        body.moveTo(12f * k, 3.4f * k);
        body.cubicTo(8.0f * k, 3.4f * k, 5.4f * k, 6.2f * k, 5.4f * k, 9.8f * k);
        body.cubicTo(5.4f * k, 12.2f * k, 6.8f * k, 13.8f * k, 8.2f * k, 15.2f * k);
        body.lineTo(8.2f * k, 18.4f * k);
        body.lineTo(15.8f * k, 18.4f * k);
        body.lineTo(15.8f * k, 15.2f * k);
        body.cubicTo(17.2f * k, 13.8f * k, 18.6f * k, 12.2f * k, 18.6f * k, 9.8f * k);
        body.cubicTo(18.6f * k, 6.2f * k, 16.0f * k, 3.4f * k, 12f * k, 3.4f * k);
        body.close();
        c.drawPath(body, p);
        Path base = new Path();
        base.moveTo(9.4f * k, 20.6f * k);
        base.lineTo(14.6f * k, 20.6f * k);
        base.moveTo(10.4f * k, 22.2f * k);
        base.lineTo(13.6f * k, 22.2f * k);
        c.drawPath(base, stroker(k));
    }

    /** 勾选方框（Muse「目标」）：圆角方框 + 对勾。 */
    private static void checkbox(Canvas c, Paint p, float k, boolean filled) {
        Path box = new Path();
        box.addRoundRect(3.8f * k, 3.8f * k, 20.2f * k, 20.2f * k, 4.6f * k, 4.6f * k,
                Path.Direction.CW);
        c.drawPath(box, p);
        Path tick = new Path();
        tick.moveTo(7.8f * k, 12.4f * k);
        tick.lineTo(10.8f * k, 15.4f * k);
        tick.lineTo(16.4f * k, 8.8f * k);
        if (filled) {
            Paint cl = clear();
            cl.setStyle(Paint.Style.STROKE);
            cl.setStrokeWidth(2.0f * k);
            cl.setStrokeCap(Paint.Cap.ROUND);
            cl.setStrokeJoin(Paint.Join.ROUND);
            c.drawPath(tick, cl);
        } else {
            c.drawPath(tick, p);
        }
    }

    /**
     * 动态（Muse）：真机截图里原生是两张叠着的文档——后一张从左侧露出书脊，
     * 前一张带两条文字线。不是单张纸。
     */
    private static void feed(Canvas c, Paint p, float k, boolean filled) {
        Path front = new Path();
        front.addRoundRect(new RectF(9.2f * k, 3.6f * k, 20.4f * k, 20.6f * k),
                2.2f * k, 2.2f * k, Path.Direction.CW);
        Path back = new Path();
        back.addRoundRect(new RectF(3.8f * k, 6.2f * k, 14.0f * k, 20.6f * k),
                2.2f * k, 2.2f * k, Path.Direction.CW);
        // 后一张只露前一张盖不住的部分（左侧书脊），避免描边穿进前一张。
        Path backVisible = new Path(back);
        backVisible.op(front, Path.Op.DIFFERENCE);
        part(c, k, filled, backVisible);
        part(c, k, filled, front);
        Path lines = new Path();
        lines.moveTo(12.2f * k, 9.6f * k);
        lines.lineTo(17.4f * k, 9.6f * k);
        lines.moveTo(12.2f * k, 13.4f * k);
        lines.lineTo(16.2f * k, 13.4f * k);
        if (filled) {
            Paint cl = clear();
            cl.setStyle(Paint.Style.STROKE);
            cl.setStrokeWidth(1.8f * k);
            cl.setStrokeCap(Paint.Cap.ROUND);
            c.drawPath(lines, cl);
        } else {
            c.drawPath(lines, p);
        }
    }

    /**
     * 资料库（Muse）：真机截图里原生四格是左上菱形、右上三角、左下圆、右下方块，
     * 位置不能换。
     */
    private static void shapes(Canvas c, Paint p, float k, boolean filled) {
        Path diamond = new Path();
        diamond.moveTo(7.6f * k, 3.8f * k);
        diamond.lineTo(11.2f * k, 7.8f * k);
        diamond.lineTo(7.6f * k, 11.8f * k);
        diamond.lineTo(4.0f * k, 7.8f * k);
        diamond.close();
        c.drawPath(diamond, p);
        Path tri = new Path();
        tri.moveTo(16.6f * k, 4.2f * k);
        tri.lineTo(20.4f * k, 11.6f * k);
        tri.lineTo(12.8f * k, 11.6f * k);
        tri.close();
        c.drawPath(tri, p);
        c.drawCircle(7.6f * k, 16.8f * k, 3.6f * k, p);
        Path sq = new Path();
        sq.addRoundRect(13.2f * k, 13.4f * k, 20.2f * k, 20.4f * k, 1.8f * k, 1.8f * k,
                Path.Direction.CW);
        c.drawPath(sq, p);
    }

    /**
     * Premium（Spotify）：原生就是实心圆盘 + 三条弧（logo 本体，未选中也是实心的），
     * 两套都画实心盘，选中只靠品牌色区分；弧挖空。
     */
    private static void musicNote(Canvas c, Paint p, float k, boolean filled) {
        c.drawCircle(12f * k, 12f * k, 8.8f * k, filler());
        Path arcs = new Path();
        arcs.moveTo(6.8f * k, 9.6f * k);
        arcs.quadTo(12f * k, 7.4f * k, 17.2f * k, 10.2f * k);
        arcs.moveTo(7.4f * k, 12.8f * k);
        arcs.quadTo(12f * k, 10.9f * k, 16.6f * k, 13.3f * k);
        arcs.moveTo(8.0f * k, 15.8f * k);
        arcs.quadTo(12f * k, 14.2f * k, 16.0f * k, 16.2f * k);
        Paint cl = clear();
        cl.setStyle(Paint.Style.STROKE);
        cl.setStrokeWidth((filled ? 2.0f : 1.7f) * k);
        cl.setStrokeCap(Paint.Cap.ROUND);
        c.drawPath(arcs, cl);
    }

    /** 收件托盘（GitHub「Inbox」）：托盘轮廓 + 中间凹口。 */
    private static void tray(Canvas c, Paint p, float k, boolean filled) {
        Path t = new Path();
        t.moveTo(3.4f * k, 13.2f * k);
        t.lineTo(6.2f * k, 5.8f * k);
        t.lineTo(17.8f * k, 5.8f * k);
        t.lineTo(20.6f * k, 13.2f * k);
        t.lineTo(20.6f * k, 18.2f * k);
        t.lineTo(3.4f * k, 18.2f * k);
        t.close();
        c.drawPath(t, p);
        Path slot = new Path();
        slot.moveTo(3.4f * k, 13.2f * k);
        slot.lineTo(8.6f * k, 13.2f * k);
        slot.lineTo(10.0f * k, 15.2f * k);
        slot.lineTo(14.0f * k, 15.2f * k);
        slot.lineTo(15.4f * k, 13.2f * k);
        slot.lineTo(20.6f * k, 13.2f * k);
        if (filled) {
            Paint cl = clear();
            cl.setStyle(Paint.Style.STROKE);
            cl.setStrokeWidth(1.7f * k);
            cl.setStrokeCap(Paint.Cap.ROUND);
            cl.setStrokeJoin(Paint.Join.ROUND);
            c.drawPath(slot, cl);
        } else {
            c.drawPath(slot, p);
        }
    }

    /**
     * Grok（X）：不是整圆加斜线（那是禁止符号）。真机截图里原生是两段断开的弧
     * （左上、右下）加一条冲出弧外的斜切，斜切两端带尖。实心版同一几何、笔更粗。
     */
    private static void grok(Canvas c, Paint p, float k, boolean filled) {
        Paint s = stroker(k);
        s.setStrokeWidth((filled ? 3.3f : 2.5f) * k);
        RectF ring = new RectF(4.9f * k, 4.9f * k, 19.1f * k, 19.1f * k);
        Path arcs = new Path();
        arcs.arcTo(ring, 332f, 146f);   // 右下弧
        arcs.arcTo(ring, 152f, 146f);   // 左上弧
        c.drawPath(arcs, s);
        Path slash = new Path();
        slash.moveTo(18.9f * k, 5.1f * k);
        slash.lineTo(5.1f * k, 18.9f * k);
        c.drawPath(slash, s);
    }

    /** 望远镜（GitHub「探索」）：斜筒 + 三脚架。 */
    private static void telescope(Canvas c, Paint p, float k, boolean filled) {
        Path tube = new Path();
        tube.moveTo(4.0f * k, 13.2f * k);
        tube.lineTo(16.6f * k, 3.4f * k);
        tube.lineTo(19.4f * k, 6.2f * k);
        tube.lineTo(6.8f * k, 16.0f * k);
        tube.close();
        // 目镜小节（左下端再收一截）
        Path eye = new Path();
        eye.moveTo(4.0f * k, 13.2f * k);
        eye.lineTo(6.8f * k, 16.0f * k);
        eye.lineTo(5.2f * k, 17.6f * k);
        eye.lineTo(2.4f * k, 14.8f * k);
        eye.close();
        c.drawPath(eye, p);
        c.drawPath(tube, p);
        // 筒身两道分节线 + 三脚（真机截图里望远镜有分节和三脚架）。
        Path seg = new Path();
        seg.moveTo(9.2f * k, 9.6f * k);
        seg.lineTo(12.8f * k, 13.2f * k);
        seg.moveTo(13.0f * k, 6.8f * k);
        seg.lineTo(16.6f * k, 10.4f * k);
        if (filled) {
            cutEdge(c, k, seg);
        } else {
            c.drawPath(seg, stroker(k));
        }
        Path legs = new Path();
        legs.moveTo(10.2f * k, 14.8f * k);
        legs.lineTo(7.6f * k, 20.6f * k);
        legs.moveTo(11.6f * k, 15.4f * k);
        legs.lineTo(11.4f * k, 20.6f * k);
        legs.moveTo(12.8f * k, 15.4f * k);
        legs.lineTo(15.0f * k, 20.6f * k);
        c.drawPath(legs, stroker(k));
    }

    /** 四圆圈（ChatGPT「探索」）。 */
    private static void dots4(Canvas c, Paint p, float k, boolean filled) {
        c.drawCircle(7.4f * k, 7.4f * k, 3.2f * k, p);
        c.drawCircle(16.6f * k, 7.4f * k, 3.2f * k, p);
        c.drawCircle(7.4f * k, 16.6f * k, 3.2f * k, p);
        c.drawCircle(16.6f * k, 16.6f * k, 3.2f * k, p);
    }

    /** 纯加号（Spotify「创建」）：实心版加粗。 */
    private static void plusPlain(Canvas c, Paint p, float k, boolean filled) {
        Paint s = stroker(k);
        s.setStrokeWidth((filled ? 3.4f : 2.2f) * k);
        s.setStrokeCap(Paint.Cap.ROUND);
        c.drawLine(12f * k, 5.2f * k, 12f * k, 18.8f * k, s);
        c.drawLine(5.2f * k, 12f * k, 18.8f * k, 12f * k, s);
    }

    /**
     * 叠照片（ChatGPT「图片」）：真机截图里原生是两张叠着的照片，前一张略倾斜、
     * 带山形和圆点，后一张从右上露出。不是单张相框。
     */
    private static void photoStack(Canvas c, Paint p, float k, boolean filled) {
        // 后一张：右上露出一个角（只画前一张盖不住的部分）。
        Path back = new Path();
        back.addRoundRect(new RectF(9.6f * k, 3.4f * k, 21.0f * k, 15.6f * k),
                2.4f * k, 2.4f * k, Path.Direction.CW);
        Path front = new Path();
        front.addRoundRect(new RectF(3.0f * k, 7.6f * k, 16.6f * k, 20.8f * k),
                2.4f * k, 2.4f * k, Path.Direction.CW);
        Path backVisible = new Path(back);
        backVisible.op(front, Path.Op.DIFFERENCE);
        part(c, k, filled, backVisible);
        part(c, k, filled, front);
        Path hill = new Path();
        hill.moveTo(4.8f * k, 19.0f * k);
        hill.lineTo(8.6f * k, 13.6f * k);
        hill.lineTo(11.2f * k, 16.8f * k);
        hill.lineTo(12.8f * k, 15.0f * k);
        hill.lineTo(14.8f * k, 19.0f * k);
        if (filled) {
            cutFace(c, hill);
        } else {
            c.drawPath(hill, p);
        }
        Path sun = new Path();
        sun.addCircle(12.6f * k, 11.2f * k, 1.4f * k, Path.Direction.CW);
        if (filled) cutFace(c, sun); else c.drawPath(sun, p);
    }

    /** 纯气泡（X「消息」/ Muse「对话」）：椭圆气泡 + 左下小尾巴，没有三个点。 */
    private static void chatPlain(Canvas c, Paint p, float k, boolean filled) {
        Path bubble = new Path();
        bubble.addOval(new android.graphics.RectF(4.2f * k, 3.4f * k, 19.8f * k, 16.6f * k),
                Path.Direction.CW);
        Path tail = new Path();
        tail.moveTo(7.4f * k, 14.6f * k);
        tail.lineTo(6.2f * k, 19.6f * k);
        tail.lineTo(11.2f * k, 15.8f * k);
        tail.close();
        Path body = new Path(bubble);
        boolean merged = false;
        try {
            merged = body.op(tail, Path.Op.UNION);
        } catch (Throwable ignored) {
        }
        part(c, k, filled, merged ? body : bubble);
    }

    /** 圆润房子（Threads「主页」）：圆角剪影，没有门。 */
    private static void homeSoft(Canvas c, Paint p, float k, boolean filled) {
        Path body = new Path();
        body.moveTo(12f * k, 3.4f * k);
        body.quadTo(12.9f * k, 3.4f * k, 13.7f * k, 4.1f * k);
        body.lineTo(19.8f * k, 9.4f * k);
        body.quadTo(20.7f * k, 10.3f * k, 20.5f * k, 12.0f * k);
        body.lineTo(20.0f * k, 18.2f * k);
        body.quadTo(19.9f * k, 20.6f * k, 17.5f * k, 20.6f * k);
        body.lineTo(6.5f * k, 20.6f * k);
        body.quadTo(4.1f * k, 20.6f * k, 4.0f * k, 18.2f * k);
        body.lineTo(3.5f * k, 12.0f * k);
        body.quadTo(3.3f * k, 10.3f * k, 4.2f * k, 9.4f * k);
        body.lineTo(10.3f * k, 4.1f * k);
        body.quadTo(11.1f * k, 3.4f * k, 12f * k, 3.4f * k);
        body.close();
        part(c, k, filled, body);
    }

    /**
     * 闲鱼「卖闲置」：实心圆钮里一个「卖」字（原生那颗是黄底黑字）。
     *
     * 颜色由渲染层给，这里只画形状和字；字用负形挖掉，实心版就是「圆 + 透明白字」。
     */
}
