package com.aurora.dock;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;

/**
 * QQ 四个 tab 的图标（我们自己画的）。
 *
 * 为什么不用原生图标：
 *   原实现的图标是从 QQ 底栏那颗 ImageView 上直接 draw 出来的位图，再交给玻璃层按内容色
 *   tint。但 QQ 的导航图标是「选中态 / 未选中态两套图 + 动态着色」，抓帧的时机经常正好
 *   落在过渡中间，抓到的形状和语义就对不上（比如消息抓到灰的、联系人抓到搜索图标），
 *   看起来就像「图标串了」。
 *   这四个是固定语义的线稿：消息 / 联系人 / 频道 / 动态，跟 tab 一一对应，不受宿主影响。
 *
 * 画法是单色描边（黑色 + alpha），玻璃层按当前内容色 tint，所以深色浅色都跟着玻璃走。
 */
final class QqIcons {

    /** 24 单位网格，和 Compose 里 24.dp 的图标尺寸对齐。 */
    private static final float GRID = 24f;

    private QqIcons() {
    }

    private static final Bitmap[] CACHE = new Bitmap[4];
    private static int cacheSize = 0;

    /**
     * 这个格子该用哪一枚图标。
     *
     * 上一版是按格子的下标硬映射（1 = 联系人、2 = 频道），可 QQ 的四个 tab 实际是
     * 消息 / 频道 / 联系人 / 动态 —— 第 2 个是频道、第 3 个是联系人，正好反了。
     * 现在先按格子自己的名字认语义（contentDescription / 文字），认不出来才退回
     * 这个版本的固定顺序，不再对着下标硬猜。
     *
     * @param label 格子的名字（可为 null / 空）
     * @param index 格子下标
     * @return 0 消息 / 1 联系人 / 2 频道 / 3 动态；-1 表示这套图标里没有对应的
     */
    static int kindOf(String label, int index) {
        if (label != null) {
            String s = label.trim();
            if (s.contains("频道") || s.contains("看点") || s.contains("视频")) return 2;
            if (s.contains("联系人") || s.contains("通讯录") || s.contains("好友")) return 1;
            if (s.contains("消息") || s.contains("聊天") || s.contains("信息")) return 0;
            if (s.contains("动态") || s.contains("空间") || s.contains("我的")) return 3;
        }
        switch (index) {
            case 0:
                return 0;
            case 1:
                return 2;   // QQ 的第二个 tab 是频道
            case 2:
                return 1;   // 第三个才是联系人
            case 3:
                return 3;
            default:
                return -1;
        }
    }

    /**
     * @param index   语义下标（0 消息 / 1 联系人 / 2 频道 / 3 动态）
     * @param density 屏幕密度，用来决定位图像素尺寸（24dp）
     * @return 位图；index 超出我们这套（QQ 版本多出第 5 个 tab）时返回 null，让调用方回退
     */
    static synchronized Bitmap of(int index, float density) {
        if (index < 0 || index >= CACHE.length) return null;
        int px = (int) (GRID * Math.max(2f, density));
        if (px < 64) px = 64;
        if (px > 192) px = 192;
        if (px != cacheSize) {
            // 只丢引用，绝不 recycle：Compose 那边还握着上一批 ImageBitmap 的包装，
            // 回收掉会变成 "trying to use a recycled bitmap" 直接崩。
            for (int i = 0; i < CACHE.length; i++) CACHE[i] = null;
            cacheSize = px;
        }
        Bitmap cached = CACHE[index];
        if (cached != null && !cached.isRecycled()) return cached;
        Bitmap b = draw(index, px);
        CACHE[index] = b;
        return b;
    }

    private static Bitmap draw(int index, int size) {
        Bitmap b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        float k = size / GRID;

        Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        stroke.setColor(Color.BLACK);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(1.85f * k);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        stroke.setStrokeJoin(Paint.Join.ROUND);

        switch (index) {
            case 0:
                message(c, stroke, k);
                break;
            case 1:
                contacts(c, stroke, k);
                break;
            case 2:
                channel(c, stroke, k);
                break;
            default:
                moments(c, stroke, k);
                break;
        }
        return b;
    }

    /** 消息：圆角对话气泡 + 左下的小尾巴。 */
    private static void message(Canvas c, Paint p, float k) {
        RectF box = new RectF(3.3f * k, 4.4f * k, 20.7f * k, 16.9f * k);
        Path bubble = new Path();
        bubble.addRoundRect(box, 4.6f * k, 4.6f * k, Path.Direction.CW);
        c.drawPath(bubble, p);

        Path tail = new Path();
        tail.moveTo(7.5f * k, 16.6f * k);
        tail.lineTo(6.2f * k, 21.0f * k);
        tail.lineTo(12.8f * k, 16.9f * k);
        c.drawPath(tail, p);
    }

    /** 联系人：前面一个人，后面再露半个人。 */
    private static void contacts(Canvas c, Paint p, float k) {
        c.drawCircle(9.0f * k, 8.3f * k, 3.2f * k, p);
        Path body = new Path();
        body.moveTo(3.1f * k, 20.8f * k);
        body.quadTo(3.6f * k, 14.0f * k, 9.0f * k, 14.0f * k);
        body.quadTo(14.4f * k, 14.0f * k, 14.9f * k, 20.8f * k);
        c.drawPath(body, p);

        c.drawCircle(17.0f * k, 9.4f * k, 2.4f * k, p);
        Path body2 = new Path();
        body2.moveTo(15.6f * k, 15.1f * k);
        body2.quadTo(20.9f * k, 14.6f * k, 21.2f * k, 20.8f * k);
        c.drawPath(body2, p);
    }

    /** 频道：圆角方框里一个播放三角（频道 = 内容/视频流）。 */
    private static void channel(Canvas c, Paint p, float k) {
        RectF box = new RectF(3.3f * k, 3.3f * k, 20.7f * k, 20.7f * k);
        Path frame = new Path();
        frame.addRoundRect(box, 5.4f * k, 5.4f * k, Path.Direction.CW);
        c.drawPath(frame, p);

        Paint fill = new Paint(p);
        fill.setStyle(Paint.Style.FILL);
        Path play = new Path();
        play.moveTo(10.1f * k, 8.5f * k);
        play.lineTo(16.4f * k, 12.0f * k);
        play.lineTo(10.1f * k, 15.5f * k);
        play.close();
        c.drawPath(play, fill);
    }

    /** 动态：五角星（空间/动态，跟 QQ 那套保持同一个语义）。 */
    private static void moments(Canvas c, Paint p, float k) {
        Path star = new Path();
        for (int i = 0; i < 10; i++) {
            float r = (i % 2 == 0) ? 8.5f : 3.9f;
            double ang = Math.toRadians(-90 + i * 36);
            float x = 12f + (float) (r * Math.cos(ang));
            float y = 12.3f + (float) (r * Math.sin(ang));
            if (i == 0) star.moveTo(x * k, y * k);
            else star.lineTo(x * k, y * k);
        }
        star.close();
        c.drawPath(star, p);
    }
}
