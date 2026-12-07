package com.aurora.dock;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RectF;

/**
 * 宿主取不到原生图标时的「同款替身」：按各家底栏真实的样式画一套，
 * 并且**线性和实心两套都画**（高亮格用实心、其余用线性，和原生完全同一个规则）。
 *
 * 为什么要有这一层：QQ / 小红书 / 淘宝首页 / YouTube「我」这几格，图标是自绘的 Canvas、
 * Litho、或者干脆是异步加载的网络头像 —— 抓帧经常抓不到（抓到了也可能是过渡帧）。
 * 用户的要求很直接：取不到就画一套一模一样的，不许空着，也不许拿一套通用的线稿糊上去。
 *
 * 画法：24 单位网格、1.9 描边、圆头圆角；实心版是同一形状的填色版（需要镂空的地方用
 * CLEAR 挖掉），所以两套的形状语义完全一致，切换时只有「线 → 面」的变化。
 * 颜色一律画成黑色，由玻璃层统一着色（照片类的原生图标才不会走这条路）。
 */
final class HostIcons {

    private static final float GRID = 24f;

    // 形状
    private static final int HOME = 0;
    private static final int PLAY = 1;
    private static final int CHAT = 2;
    private static final int PERSON = 3;
    private static final int PEOPLE = 4;
    private static final int COMPASS = 5;
    private static final int CART = 6;
    private static final int BAG = 7;
    private static final int STAR = 8;
    private static final int GRID4 = 9;
    private static final int BELL = 10;
    private static final int SEARCH = 11;
    private static final int SHOP = 12;
    private static final int VIDEO = 13;
    private static final int PLUS = 14;
    private static final int KINDS = 15;

    /** [kind][0=线性 1=实心] */
    private static final Bitmap[][] CACHE = new Bitmap[KINDS][2];
    private static int cacheSize = 0;

    private HostIcons() {
    }

    /**
     * 按宿主的底栏语义挑形状。认不出来返回 -1（调用方就不画，绝不给一套对不上的图）。
     */
    private static int kindOf(String pkg, String label, int index, int count) {
        String s = label == null ? "" : label.trim();
        String low = s.toLowerCase(java.util.Locale.ROOT);
        // 先按文字认：各家的标签都很固定，比按下标猜准得多。
        if (s.contains("购物车") || s.contains("购物袋") || low.equals("cart")) return CART;
        if (s.contains("购物") || s.contains("商城") || s.contains("购买") || low.equals("shop")) {
            return Hosts.XHS.equals(pkg) ? CART : BAG;
        }
        if (s.contains("消息") || s.contains("聊天") || s.contains("私信")
                || low.equals("chats") || low.equals("messages") || low.equals("inbox")) return CHAT;
        if (s.contains("通讯录") || s.contains("联系人") || s.contains("好友")
                || low.equals("contacts") || low.equals("friends")) return PEOPLE;
        if (s.contains("频道") || s.contains("视频") || s.contains("推荐")
                || s.contains("shorts") || low.equals("reels") || low.equals("shorts")) return PLAY;
        if (s.contains("发现") || s.contains("探索") || low.equals("discover")
                || low.equals("explore")) return COMPASS;
        if (s.contains("搜索") || low.equals("search")) return SEARCH;
        if (s.contains("订阅") || s.contains("通知")) return BELL;
        if (s.contains("动态") || s.contains("空间") || s.contains("关注")) return STAR;
        if (s.contains("逛逛") || s.contains("分类") || s.contains("会玩")) return GRID4;
        if (s.contains("卖") || s.contains("发布") || s.equals("＋") || s.equals("+")) return PLUS;
        if (s.contains("我") || s.contains("我的") || low.equals("me")
                || low.equals("profile") || low.equals("you")) return PERSON;
        if (s.contains("首页") || s.contains("主页") || low.equals("home")) return HOME;
        if (s.contains("微信") || low.equals("wechat")) return CHAT;

        // 文字认不出来才按这一家的固定顺序兜（各家底栏顺序是稳定的）。
        String p = pkg == null ? "" : pkg;
        if (Hosts.QQ.equals(p)) {
            switch (index) {
                case 0: return CHAT;
                case 1: return PLAY;
                case 2: return PEOPLE;
                case 3: return STAR;
                default: return -1;
            }
        }
        if (Hosts.WX.equals(p)) {
            switch (index) {
                case 0: return CHAT;
                case 1: return PEOPLE;
                case 2: return COMPASS;
                case 3: return PERSON;
                default: return -1;
            }
        }
        if (Hosts.XHS.equals(p)) {
            switch (index) {
                case 0: return HOME;
                case 1: return VIDEO;
                case 2: return CART;
                case 3: return CHAT;
                case 4: return PERSON;
                default: return -1;
            }
        }
        if (Hosts.TAOBAO.equals(p)) {
            switch (index) {
                case 0: return HOME;
                case 1: return GRID4;
                case 2: return VIDEO;
                case 3: return CART;
                case 4: return PERSON;
                default: return -1;
            }
        }
        if (Hosts.DEWU.equals(p)) {
            switch (index) {
                case 0: return HOME;
                case 1: return BAG;
                case 2: return PERSON;
                default: return -1;
            }
        }
        if (Hosts.YT.equals(p)) {
            switch (index) {
                case 0: return HOME;
                case 1: return PLAY;
                case 2: return BELL;
                case 3: return PERSON;
                default: return -1;
            }
        }
        if (Hosts.PDD.equals(p)) {
            switch (index) {
                case 0: return HOME;
                case 1: return VIDEO;
                case 2: return CHAT;
                case 3: return PERSON;
                default: return -1;
            }
        }
        if (Hosts.XIANYU.equals(p)) {
            switch (index) {
                case 0: return HOME;
                case 1: return PLUS;
                case 2: return CHAT;
                case 3: return PERSON;
                default: return -1;
            }
        }
        if (Hosts.IG.equals(p)) {
            switch (index) {
                case 0: return HOME;
                case 1: return SEARCH;
                case 2: return PLAY;
                case 3: return BAG;
                case 4: return PERSON;
                default: return -1;
            }
        }
        switch (index) {
            case 0: return HOME;
            case 1: return VIDEO;
            case 2: return CHAT;
            case 3: return PERSON;
            default: return -1;
        }
    }

    /** 线性版（未选中）。认不出语义返回 null。 */
    static Bitmap line(String pkg, String label, int index, int count, float density) {
        return bitmap(pkg, label, index, count, density, false);
    }

    /** 实心版（选中 / 拖动跟随）。认不出语义返回 null。 */
    static Bitmap fill(String pkg, String label, int index, int count, float density) {
        return bitmap(pkg, label, index, count, density, true);
    }

    private static synchronized Bitmap bitmap(String pkg, String label, int index, int count,
                                              float density, boolean filled) {
        int kind = kindOf(pkg, label, index, count);
        if (kind < 0) return null;
        int px = (int) (GRID * Math.max(2f, density));
        if (px < 64) px = 64;
        if (px > 192) px = 192;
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

    private static Bitmap draw(int kind, int size, boolean filled) {
        Bitmap b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        float k = size / GRID;

        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(Color.BLACK);
        p.setStyle(filled ? Paint.Style.FILL : Paint.Style.STROKE);
        p.setStrokeWidth(1.9f * k);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);

        switch (kind) {
            case HOME: home(c, p, k, filled); break;
            case PLAY: play(c, p, k, filled); break;
            case CHAT: chat(c, p, k, filled); break;
            case PERSON: person(c, p, k, filled); break;
            case PEOPLE: people(c, p, k, filled); break;
            case COMPASS: compass(c, p, k, filled); break;
            case CART: cart(c, p, k, filled); break;
            case BAG: bag(c, p, k, filled); break;
            case STAR: star(c, p, k, filled); break;
            case GRID4: grid(c, p, k, filled); break;
            case BELL: bell(c, p, k, filled); break;
            case SEARCH: search(c, p, k, filled); break;
            case SHOP: shop(c, p, k, filled); break;
            case VIDEO: video(c, p, k, filled); break;
            default: plus(c, p, k, filled); break;
        }
        return b;
    }

    // -------------------------------------------------------------------- 形状

    private static void home(Canvas c, Paint p, float k, boolean filled) {
        Path roof = new Path();
        roof.moveTo(2.9f * k, 11.0f * k);
        roof.lineTo(12f * k, 3.4f * k);
        roof.lineTo(21.1f * k, 11.0f * k);
        if (filled) {
            Path body = new Path();
            body.moveTo(4.6f * k, 9.6f * k);
            body.lineTo(19.4f * k, 9.6f * k);
            body.lineTo(19.4f * k, 20.4f * k);
            body.lineTo(4.6f * k, 20.4f * k);
            body.close();
            c.drawPath(body, p);
            clearDoor(c, k, 10.2f, 20.4f, 13.8f, 15.0f);
        } else {
            c.drawPath(roof, p);
            Path body = new Path();
            body.moveTo(5.0f * k, 10.6f * k);
            body.lineTo(5.0f * k, 20.2f * k);
            body.lineTo(19.0f * k, 20.2f * k);
            body.lineTo(19.0f * k, 10.6f * k);
            c.drawPath(body, p);
            Path door = new Path();
            door.moveTo(10.2f * k, 20.2f * k);
            door.lineTo(10.2f * k, 15.0f * k);
            door.lineTo(13.8f * k, 15.0f * k);
            door.lineTo(13.8f * k, 20.2f * k);
            c.drawPath(door, p);
        }
    }

    private static void play(Canvas c, Paint p, float k, boolean filled) {
        if (filled) {
            RectF box = new RectF(3.0f * k, 5.4f * k, 21.0f * k, 18.6f * k);
            c.drawRoundRect(box, 4.2f * k, 4.2f * k, p);
            clearTriangle(c, 10.0f, 8.5f, 16.4f, 12.0f, 10.0f, 15.5f, k);
        } else {
            RectF box = new RectF(3.0f * k, 5.4f * k, 21.0f * k, 18.6f * k);
            c.drawRoundRect(box, 4.2f * k, 4.2f * k, p);
            Path t = new Path();
            t.moveTo(10.0f * k, 8.5f * k);
            t.lineTo(16.4f * k, 12.0f * k);
            t.lineTo(10.0f * k, 15.5f * k);
            t.close();
            c.drawPath(t, p);
        }
    }

    private static void video(Canvas c, Paint p, float k, boolean filled) {
        if (filled) {
            c.drawCircle(12f * k, 12f * k, 9.1f * k, p);
            clearTriangle(c, 10.2f, 8.4f, 16.6f, 12.0f, 10.2f, 15.6f, k);
        } else {
            c.drawCircle(12f * k, 12f * k, 9.1f * k, p);
            Path t = new Path();
            t.moveTo(10.2f * k, 8.4f * k);
            t.lineTo(16.6f * k, 12.0f * k);
            t.lineTo(10.2f * k, 15.6f * k);
            t.close();
            c.drawPath(t, p);
        }
    }

    private static void chat(Canvas c, Paint p, float k, boolean filled) {
        RectF box = new RectF(3.2f * k, 4.2f * k, 20.8f * k, 16.8f * k);
        if (filled) {
            c.drawRoundRect(box, 4.4f * k, 4.4f * k, p);
            Path tail = new Path();
            tail.moveTo(7.4f * k, 16.4f * k);
            tail.lineTo(6.0f * k, 21.2f * k);
            tail.lineTo(12.8f * k, 16.8f * k);
            tail.close();
            c.drawPath(tail, p);
        } else {
            c.drawRoundRect(box, 4.4f * k, 4.4f * k, p);
            Path tail = new Path();
            tail.moveTo(7.4f * k, 16.6f * k);
            tail.lineTo(6.2f * k, 21.0f * k);
            tail.lineTo(12.8f * k, 16.9f * k);
            c.drawPath(tail, p);
        }
    }

    private static void person(Canvas c, Paint p, float k, boolean filled) {
        if (filled) {
            c.drawCircle(12f * k, 8.2f * k, 3.9f * k, p);
            Path body = new Path();
            body.moveTo(3.6f * k, 21.0f * k);
            body.quadTo(4.6f * k, 13.6f * k, 12f * k, 13.6f * k);
            body.quadTo(19.4f * k, 13.6f * k, 20.4f * k, 21.0f * k);
            body.close();
            c.drawPath(body, p);
        } else {
            c.drawCircle(12f * k, 8.2f * k, 3.6f * k, p);
            Path body = new Path();
            body.moveTo(4.6f * k, 20.6f * k);
            body.quadTo(5.2f * k, 14.2f * k, 12f * k, 14.2f * k);
            body.quadTo(18.8f * k, 14.2f * k, 19.4f * k, 20.6f * k);
            c.drawPath(body, p);
        }
    }

    private static void people(Canvas c, Paint p, float k, boolean filled) {
        if (filled) {
            Path body = new Path();
            body.moveTo(2.6f * k, 20.8f * k);
            body.quadTo(3.6f * k, 13.8f * k, 9.4f * k, 13.8f * k);
            body.quadTo(15.2f * k, 13.8f * k, 16.2f * k, 20.8f * k);
            body.close();
            c.drawPath(body, p);
            c.drawCircle(9.4f * k, 8.0f * k, 3.5f * k, p);
            Path body2 = new Path();
            body2.moveTo(15.4f * k, 14.4f * k);
            body2.quadTo(21.4f * k, 14.6f * k, 21.6f * k, 20.8f * k);
            body2.lineTo(15.4f * k, 20.8f * k);
            body2.close();
            c.drawPath(body2, p);
            c.drawCircle(17.2f * k, 9.2f * k, 2.6f * k, p);
        } else {
            c.drawCircle(9.2f * k, 8.2f * k, 3.2f * k, p);
            Path body = new Path();
            body.moveTo(3.3f * k, 20.6f * k);
            body.quadTo(3.8f * k, 14.0f * k, 9.2f * k, 14.0f * k);
            body.quadTo(14.6f * k, 14.0f * k, 15.1f * k, 20.6f * k);
            c.drawPath(body, p);
            c.drawCircle(17.0f * k, 9.4f * k, 2.4f * k, p);
            Path body2 = new Path();
            body2.moveTo(15.6f * k, 15.1f * k);
            body2.quadTo(20.9f * k, 14.6f * k, 21.2f * k, 20.6f * k);
            c.drawPath(body2, p);
        }
    }

    private static void compass(Canvas c, Paint p, float k, boolean filled) {
        if (filled) {
            c.drawCircle(12f * k, 12f * k, 9.0f * k, p);
            // 指针挖成透明：实心圆里一个清晰的方向标
            Path needle = new Path();
            needle.moveTo(15.6f * k, 8.4f * k);
            needle.lineTo(10.6f * k, 10.6f * k);
            needle.lineTo(8.4f * k, 15.6f * k);
            needle.lineTo(13.4f * k, 13.4f * k);
            needle.close();
            Paint clear = new Paint(Paint.ANTI_ALIAS_FLAG);
            clear.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
            c.drawPath(needle, clear);
        } else {
            c.drawCircle(12f * k, 12f * k, 8.8f * k, p);
            Path needle = new Path();
            needle.moveTo(15.8f * k, 8.2f * k);
            needle.lineTo(10.4f * k, 10.4f * k);
            needle.lineTo(8.2f * k, 15.8f * k);
            needle.lineTo(13.6f * k, 13.6f * k);
            needle.close();
            c.drawPath(needle, p);
        }
    }

    private static void cart(Canvas c, Paint p, float k, boolean filled) {
        Path basket = new Path();
        basket.moveTo(3.0f * k, 4.6f * k);
        basket.lineTo(6.2f * k, 4.6f * k);
        basket.lineTo(8.4f * k, 15.2f * k);
        basket.lineTo(19.2f * k, 15.2f * k);
        basket.lineTo(21.0f * k, 7.6f * k);
        basket.lineTo(7.0f * k, 7.6f * k);
        if (filled) {
            Path solid = new Path();
            solid.moveTo(7.3f * k, 7.6f * k);
            solid.lineTo(20.7f * k, 7.6f * k);
            solid.lineTo(18.9f * k, 15.2f * k);
            solid.lineTo(8.4f * k, 15.2f * k);
            solid.close();
            c.drawPath(solid, p);
            Path handle = new Path();
            handle.moveTo(3.0f * k, 4.6f * k);
            handle.lineTo(6.4f * k, 4.6f * k);
            handle.lineTo(7.3f * k, 7.6f * k);
            Paint s = new Paint(p);
            s.setStyle(Paint.Style.STROKE);
            s.setStrokeWidth(1.9f * k);
            c.drawPath(handle, s);
        } else {
            c.drawPath(basket, p);
        }
        c.drawCircle(9.6f * k, 19.6f * k, 1.7f * k, p);
        c.drawCircle(18.4f * k, 19.6f * k, 1.7f * k, p);
    }

    private static void bag(Canvas c, Paint p, float k, boolean filled) {
        RectF box = new RectF(4.2f * k, 7.4f * k, 19.8f * k, 20.6f * k);
        if (filled) {
            c.drawRoundRect(box, 2.6f * k, 2.6f * k, p);
            Paint clear = new Paint(Paint.ANTI_ALIAS_FLAG);
            clear.setStyle(Paint.Style.STROKE);
            clear.setStrokeWidth(1.9f * k);
            clear.setStrokeCap(Paint.Cap.ROUND);
            clear.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
            Path handle = new Path();
            handle.moveTo(8.6f * k, 7.6f * k);
            handle.lineTo(8.6f * k, 6.4f * k);
            handle.quadTo(12f * k, 3.2f * k, 15.4f * k, 6.4f * k);
            handle.lineTo(15.4f * k, 7.6f * k);
            c.drawPath(handle, clear);
        } else {
            c.drawRoundRect(box, 2.6f * k, 2.6f * k, p);
            Path handle = new Path();
            handle.moveTo(8.6f * k, 8.0f * k);
            handle.lineTo(8.6f * k, 6.6f * k);
            handle.quadTo(12f * k, 3.4f * k, 15.4f * k, 6.6f * k);
            handle.lineTo(15.4f * k, 8.0f * k);
            c.drawPath(handle, p);
        }
    }

    private static void star(Canvas c, Paint p, float k, boolean filled) {
        Path star = new Path();
        for (int i = 0; i < 10; i++) {
            float r = (i % 2 == 0) ? 8.7f : 3.9f;
            double ang = Math.toRadians(-90 + i * 36);
            float x = 12f + (float) (r * Math.cos(ang));
            float y = 12.2f + (float) (r * Math.sin(ang));
            if (i == 0) star.moveTo(x * k, y * k);
            else star.lineTo(x * k, y * k);
        }
        star.close();
        c.drawPath(star, p);
    }

    private static void grid(Canvas c, Paint p, float k, boolean filled) {
        float s = 6.4f * k;
        float r = 1.8f * k;
        float[] xs = {3.6f * k, 14.0f * k, 3.6f * k, 14.0f * k};
        float[] ys = {3.6f * k, 3.6f * k, 14.0f * k, 14.0f * k};
        for (int i = 0; i < 4; i++) {
            RectF box = new RectF(xs[i], ys[i], xs[i] + s, ys[i] + s);
            if (filled) c.drawRoundRect(box, r, r, p);
            else c.drawRoundRect(box, r, r, p);
        }
    }

    private static void bell(Canvas c, Paint p, float k, boolean filled) {
        Path bell = new Path();
        bell.moveTo(5.0f * k, 16.6f * k);
        bell.quadTo(6.2f * k, 15.2f * k, 6.2f * k, 10.6f * k);
        bell.quadTo(6.2f * k, 5.4f * k, 12f * k, 5.4f * k);
        bell.quadTo(17.8f * k, 5.4f * k, 17.8f * k, 10.6f * k);
        bell.quadTo(17.8f * k, 15.2f * k, 19.0f * k, 16.6f * k);
        bell.close();
        c.drawPath(bell, p);
        if (filled) {
            Path tongue = new Path();
            tongue.moveTo(9.8f * k, 18.0f * k);
            tongue.quadTo(12f * k, 21.4f * k, 14.2f * k, 18.0f * k);
            tongue.close();
            c.drawPath(tongue, p);
        } else {
            Path tongue = new Path();
            tongue.moveTo(9.9f * k, 18.2f * k);
            tongue.quadTo(12f * k, 21.2f * k, 14.1f * k, 18.2f * k);
            c.drawPath(tongue, p);
        }
    }

    private static void search(Canvas c, Paint p, float k, boolean filled) {
        if (filled) {
            c.drawCircle(10.6f * k, 10.6f * k, 7.0f * k, p);
            Paint clear = new Paint(Paint.ANTI_ALIAS_FLAG);
            clear.setStyle(Paint.Style.STROKE);
            clear.setStrokeWidth(2.4f * k);
            clear.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
            c.drawCircle(10.6f * k, 10.6f * k, 3.6f * k, clear);
        } else {
            c.drawCircle(10.6f * k, 10.6f * k, 6.8f * k, p);
        }
        Path handle = new Path();
        handle.moveTo(15.6f * k, 15.6f * k);
        handle.lineTo(20.4f * k, 20.4f * k);
        c.drawPath(handle, p);
    }

    private static void shop(Canvas c, Paint p, float k, boolean filled) {
        RectF box = new RectF(4.0f * k, 8.6f * k, 20.0f * k, 20.4f * k);
        c.drawRoundRect(box, 2.2f * k, 2.2f * k, p);
        if (!filled) {
            Path roof = new Path();
            roof.moveTo(3.2f * k, 8.6f * k);
            roof.lineTo(5.2f * k, 3.6f * k);
            roof.lineTo(18.8f * k, 3.6f * k);
            roof.lineTo(20.8f * k, 8.6f * k);
            c.drawPath(roof, p);
        }
    }

    private static void plus(Canvas c, Paint p, float k, boolean filled) {
        if (filled) {
            c.drawCircle(12f * k, 12f * k, 9.0f * k, p);
            Paint clear = new Paint(Paint.ANTI_ALIAS_FLAG);
            clear.setStyle(Paint.Style.STROKE);
            clear.setStrokeWidth(2.4f * k);
            clear.setStrokeCap(Paint.Cap.ROUND);
            clear.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
            c.drawLine(12f * k, 7.4f * k, 12f * k, 16.6f * k, clear);
            c.drawLine(7.4f * k, 12f * k, 16.6f * k, 12f * k, clear);
        } else {
            c.drawCircle(12f * k, 12f * k, 8.8f * k, p);
            c.drawLine(12f * k, 7.6f * k, 12f * k, 16.4f * k, p);
            c.drawLine(7.6f * k, 12f * k, 16.4f * k, 12f * k, p);
        }
    }

    // ------------------------------------------------------------------ 镂空

    private static void clearDoor(Canvas c, float k, float l, float b, float r, float t) {
        Paint clear = new Paint(Paint.ANTI_ALIAS_FLAG);
        clear.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
        c.drawRect(l * k, t * k, r * k, b * k, clear);
    }

    private static void clearTriangle(Canvas c, float x1, float y1, float x2, float y2,
                                      float x3, float y3, float k) {
        Paint clear = new Paint(Paint.ANTI_ALIAS_FLAG);
        clear.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
        Path t = new Path();
        t.moveTo(x1 * k, y1 * k);
        t.lineTo(x2 * k, y2 * k);
        t.lineTo(x3 * k, y3 * k);
        t.close();
        c.drawPath(t, clear);
    }
}
