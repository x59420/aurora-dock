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
    public static final int KINDS = 38;

    private IconKind() {
    }
}
