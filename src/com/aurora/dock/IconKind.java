package com.aurora.dock;

/**
 * 自绘图标的形状编号（0.2.5 从 HostIcons 抽出）。
 *
 * 编号只增不改：HostIcons 的位图缓存按编号下标，改号会让缓存错位。
 * 每家画哪颗形状由各家 Assets 的 iconKinds/iconKindTable 决定，这里只管编号本身。
 */
public final class IconKind {


    public static final int HOME = 0;
    /** 微信那两颗叠着的对话气泡。 */
    public static final int WECHAT = 1;
    /** 通讯录：一本带书脊的本子 + 封面上的人。 */
    public static final int CONTACTS = 2;
    public static final int DISCOVER = 3;
    public static final int PERSON = 4;
    public static final int PEOPLE = 5;
    public static final int CHAT = 6;
    /** 播放：横的圆角矩形 + 三角（逛逛 / 视频 / 推荐）。 */
    public static final int VIDEO = 7;
    /** Shorts：竖的播放键。 */
    public static final int SHORTS = 8;
    public static final int CART = 9;
    public static final int BAG = 10;
    public static final int PLUS = 11;
    public static final int BELL = 12;
    public static final int STAR = 13;
    public static final int GRID4 = 14;
    public static final int SEARCH = 15;
    public static final int TICKET = 16;
    public static final int FLAME = 17;
    public static final int LIST = 18;
    /** YouTube「订阅」：矩形里一个播放三角，上面两条短横线。 */
    public static final int SUBSCRIBE = 19;
    /** YouTube「资料库」：两个叠起来的矩形 + 右上角播放三角。 */
    public static final int LIBRARY = 20;
    /** 小红书中间那颗＋：实心圆角方块 + 白加号（不是圆圈）。 */
    public static final int PLUS_SQUARE = 21;
    /** 文件夹（阿里云盘「文件」）。 */
    public static final int FOLDER = 22;
    /** 相册（阿里云盘「相册」）：圆角方块 + 山 + 太阳。 */
    public static final int PHOTO = 23;
    /** 游戏（腾讯先锋第二格）：手柄轮廓 + 十字键 + 两颗按键。 */
    public static final int GAME = 24;
    /** 书城（番茄小说）：两本立着的书 + 一本斜靠的。 */
    public static final int BOOK = 25;
    /** 书架（番茄小说）：三本竖着的书 + 一条隔板。
     *  0.1.38 之前「书城 / 书架 / 听书」都归 BOOK，一格排下来两颗一模一样，
     *  用户看到的就成了「图标不对、书城和书架分不出来」。 */
    public static final int SHELF = 26;
    /** 赚钱 / 福利（番茄小说）：一枚硬币 + ￥。 */
    public static final int COIN = 27;
    /** 短剧（番茄小说）：竖屏手机 + 播放三角（番茄是竖屏短剧，不是横的播放框）。 */
    public static final int DRAMA = 28;
    /** 同城（闲鱼第二格）：定位针轮廓 + 中心圆点，不是火焰也不是榜单。 */
    public static final int CITY = 29;
    /** 卖闲置（闲鱼中间那颗）：实心圆 + 卖字（原生是黄钮黑字）。 */
    public static final int SELL = 30;
    /** 闲鱼「闲鱼」格：圆角五边形 + 中间一竖（不是房子，也不是通用首页）。 */
    public static final int XY_HOME = 31;
    /** 闲鱼「消息」格：单个圆角气泡 + 两只眼睛（不是微信那种叠两个）。 */
    public static final int BUBBLE = 32;
    /** 闲鱼「我的」格：圆脸 + 一条笑弧（不是人像剪影）。 */
    public static final int FACE = 33;
    /** 信封（X「私信」）。 */
    public static final int MAIL = 34;
    /** 四角星芒（X「Grok」）。 */
    public static final int SPARK = 35;
    /** 音乐库（Spotify）：两根竖条 + 一根斜条。 */
    public static final int MUSIC_LIBRARY = 36;
    /** 爱心（Threads「活动」）。 */
    public static final int HEART = 37;
    /** 纸飞机（Threads「私信」，2026-12-15 真机截图确认）。 */
    public static final int SEND = 38;
    /** 机器人头（GitHub「Copilot」）。 */
    public static final int BOT = 39;
    /** 云朵（ChatGPT「Dots」）。 */
    public static final int CLOUD = 40;
    /** 灯泡（Muse「构想」）。 */
    public static final int BULB = 41;
    /** 勾选方框（Muse「目标」）。 */
    public static final int CHECKBOX = 42;
    /** 文档（Muse「动态」）。 */
    public static final int FEED = 43;
    /** 图形组合（Muse「资料库」）。 */
    public static final int SHAPES = 44;
    /** 圆 + 三条弧（Spotify「Premium」）。 */
    public static final int MUSIC_NOTE = 45;
    /** 收件托盘（GitHub「Inbox」）。 */
    public static final int TRAY = 46;
    /** 斜线圆（X「Grok」，原生就是这个形状，不是星芒）。 */
    public static final int GROK = 47;
    /** 望远镜（GitHub「探索」）。 */
    public static final int TELESCOPE = 48;
    /** 四圆圈（ChatGPT「探索」）。 */
    public static final int DOTS4 = 49;
    /** 纯加号（Spotify「创建」，原生没有外圈）。 */
    public static final int PLUS_PLAIN = 50;
    /** 纯气泡（X「消息」/ Muse「对话」，原生没有三个点）。 */
    public static final int CHAT_PLAIN = 51;
    /** 叠照片（ChatGPT「图片」）：两张叠着的照片，前一张带山和太阳（真机截图定版）。 */
    public static final int PHOTO_STACK = 52;
    /** 圆润房子（Threads「主页」：圆角剪影，没有门）。 */
    public static final int HOME_SOFT = 53;
    /** X 原生字形（自安装包提取）。 */
    public static final int X_HOME = 54;
    public static final int X_SEARCH = 55;
    public static final int X_GROK = 56;
    public static final int X_BELL = 57;
    public static final int X_CHAT = 58;
    /** Spotify 原生字形（自安装包提取）。 */
    public static final int SP_HOME = 59;
    public static final int SP_SEARCH = 60;
    public static final int SP_LIBRARY = 61;
    public static final int SP_LOGO = 62;
    public static final int SP_PLUS = 63;
    /** Threads 字形（截图描摹原生轮廓）。 */
    public static final int TH_HOME = 64;
    public static final int TH_PLANE = 65;
    public static final int TH_PLUS = 66;
    public static final int TH_HEART = 67;
    public static final int TH_PERSON = 68;
    /** Muse 字形（截图描摹原生轮廓）。 */
    public static final int MU_CHAT = 69;
    public static final int MU_FEED = 70;
    public static final int MU_BULB = 71;
    public static final int MU_CHECK = 72;
    public static final int MU_SHAPES = 73;
    /** ChatGPT 字形（截图描摹原生轮廓）。 */
    public static final int CG_HOME = 74;
    public static final int CG_DOTS = 75;
    public static final int CG_PHOTO = 76;
    public static final int CG_GRID = 77;
    /** GitHub / Play 原生字形。 */
    public static final int GH_HOME = 78;
    public static final int PL_GRID = 79;
    /** 得物字形（官方 iconfont 描摹）。 */
    public static final int DW_LOGO = 80;
    public static final int DW_BAG = 81;
    public static final int DW_PLANET = 82;
    public static final int DW_GHOST = 83;
    /** 拼多多字形（官方矢量转换）。 */
    public static final int PD_HOME = 84;
    public static final int PD_TVPLAY = 85;
    public static final int PD_TICKET = 86;
    public static final int PD_CHAT = 87;
    public static final int PD_MINE = 88;
    /** QQ 字形（官方 Lottie 末帧描摹）。 */
    public static final int QQ_MESSAGE = 89;
    public static final int QQ_CHANNEL = 90;
    public static final int QQ_CONTACT = 91;
    public static final int QQ_ACTIVITY = 92;
    /** 淘宝字形（官方底栏真矢量转换）。 */
    public static final int TB_HOME = 93;
    public static final int TB_VIDEO = 94;
    public static final int TB_MESSAGE = 95;
    public static final int TB_CART = 96;
    public static final int TB_MINE = 97;
    /** 贴吧字形（用户提供套装转换）。 */
    public static final int TI_HOME = 98;
    public static final int TI_BAR = 99;
    public static final int TI_SHOP = 100;
    public static final int TI_MSG = 101;
    public static final int TI_ME = 102;
    /** 小红书字形（官方矢量转换）。 */
    public static final int XH_HOME = 103;
    public static final int XH_STORE = 104;
    public static final int XH_POST = 105;
    public static final int XH_MSG = 106;
    public static final int XH_ME = 107;
    /** YouTube 字形（Material Symbols 描摹）。 */
    public static final int YT_HOME = 108;
    public static final int YT_SHORTS = 109;
    public static final int YT_PLUS = 110;
    public static final int YT_SUBS = 111;
    public static final int YT_LIB = 112;
    /** 微信 iPhone Duo 适配版字形（截图描摹）。 */
    public static final int WX_CHAT = 113;
    public static final int WX_CONTACTS = 114;
    public static final int WX_DISCOVER = 115;
    public static final int WX_ME = 116;
    /** 京东字形（官方底栏 PNG 描摹）。 */
    public static final int JD_HOME = 117;
    public static final int JD_FAXIAN = 118;
    public static final int JD_MSG = 119;
    public static final int JD_CART = 120;
    public static final int JD_MINE = 121;
    /** 番茄字形（官方底栏图标描摹）。 */
    public static final int FQ_MALL = 122;
    public static final int FQ_SHELF = 123;
    public static final int FQ_DRAMA = 124;
    public static final int FQ_MINE = 125;
    /** 闲鱼字形（官方 ic_tabbar_* 描摹）。 */
    public static final int XY2_HOME = 126;
    public static final int XY2_CITY = 127;
    public static final int XY2_SELL = 128;
    public static final int XY2_MSG = 129;
    public static final int XY2_MINE = 130;
    /** 联通字形（官方 main_tab_* 描摹）。 */
    public static final int UC_HOME = 131;
    public static final int UC_SERVICE = 132;
    public static final int UC_DISCOVER = 133;
    public static final int UC_SHOP = 134;
    public static final int UC_MINE = 135;
    /** 电信字形（官方 ic_main_* 描摹）。 */
    public static final int TC_HOME = 136;
    public static final int TC_SERVICE = 137;
    public static final int TC_LIFE = 138;
    public static final int TC_MSG = 139;
    public static final int TC_MINE = 140;
    /** 腾讯先锋字形（MaterialIcons 字体提取）。 */
    public static final int TP_HOME = 141;
    public static final int TP_GAME = 142;
    public static final int TP_DISCOVER = 143;
    public static final int TP_MINE = 144;
    /** GitHub 专属（原通用 TRAY/TELESCOPE/BOT 归位本家，形状不变）。 */
    public static final int GH_INBOX = 145;
    public static final int GH_EXPLORE = 146;
    public static final int GH_COPILOT = 147;
    /** Google Play 专属（原通用 GAME/SEARCH 归位本家；图书/我的为地区变体格）。 */
    public static final int PL_GAME = 148;
    public static final int PL_SEARCH = 149;
    public static final int PL_BOOK = 150;
    public static final int PL_PERSON = 151;
    /** ChatGPT 变体格专属（项目/Codex，非本机四格，待真机确认形状）。 */
    public static final int CG_FOLDER = 152;
    public static final int CG_CODEX = 153;
    /** 陌陌字形（官方 ic_tab_* vector 原生路径）。 */
    public static final int MM_HOME = 154;
    public static final int MM_FOLLOW = 155;
    public static final int MM_LIVE = 156;
    public static final int MM_CHAT = 157;
    public static final int MM_MORE = 158;
    public static final int MM_UNIVERSE = 159;
    /** 腾讯先锋中间＋专属（官方 app_tab_icon_cfactory_add）。 */
    public static final int TP_PLUS = 160;
    /** Instagram 字形（官方底栏图标）。 */
    public static final int IG_HOME = 161;
    public static final int IG_REELS = 162;
    public static final int IG_DIRECT = 163;
    public static final int IG_SEARCH = 164;
    public static final int IG_PROFILE = 165;
    public static final int KINDS = 166;

    private IconKind() {
    }
}
