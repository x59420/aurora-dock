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
 * 微信四个 tab 的图标（我们自己画的）。
 *
 * 为什么不用原生图标：
 *   原实现是从微信底栏那颗 ImageView 上把 drawable 画成位图，再交给玻璃层按内容色 tint。
 *   微信的导航图标是两套图 + 动态着色，抓帧时机经常落在过渡中间，抓到的形状/语义就对不上；
 *   而且它的线宽、圆角跟 QQ 那套手绘线稿（QqIcons）放在一起，粗细和风格都不统一。
 *
 * 这四枚按原生图标的语义重新画成同一套线稿：
 *   微信（双层对话气泡）/ 通讯录（带书脊的通讯录 + 人）/ 发现（指南针）/ 我（单人头像）。
 * 画法、线宽、网格和 QqIcons 完全一致（24 单位网格、1.85 描边、圆头圆角），
 * 玻璃层按当前内容色 tint，深色浅色都跟着玻璃走。
 */
final class WxIcons {

    /** 24 单位网格，和 Compose 里 24.dp 的图标尺寸对齐。 */
    private static final float GRID = 24f;

    private WxIcons() {
    }

    private static final Bitmap[] CACHE = new Bitmap[4];
    private static int cacheSize = 0;

    /**
     * 这个格子该用哪一枚图标：按格子自己的名字认语义，认不出来才按顺序。
     *
     * @param label 格子的名字（微信底栏读到的文字，可为 null / 空）
     * @param index 格子下标
     * @return 0 微信 / 1 通讯录 / 2 发现 / 3 我；-1 表示这套里没有
     */
    static int kindOf(String label, int index) {
        if (label != null) {
            String s = label.trim();
            if (s.contains("通讯录") || s.contains("联系人") || s.contains("朋友")) return 1;
            if (s.contains("发现") || s.contains("朋友圈") || s.contains("看一看")) return 2;
            if (s.contains("微信") || s.contains("聊天") || s.contains("消息")) return 0;
            if (s.contains("我") || s.contains("我的")) return 3;
        }
        return index >= 0 && index < 4 ? index : -1;
    }

    /**
     * @param index   语义下标（0 微信 / 1 通讯录 / 2 发现 / 3 我）
     * @param density 屏幕密度，用来决定位图像素尺寸（24dp）
     * @return 位图；index 超出这套时返回 null，让调用方回退原图
     */
    static synchronized Bitmap of(int index, float density) {
        if (index < 0 || index >= CACHE.length) return null;
        int px = (int) (GRID * Math.max(2f, density));
        if (px < 64) px = 64;
        if (px > 192) px = 192;
        if (px != cacheSize) {
            // 只丢引用，绝不 recycle：Compose 那边还握着上一批 ImageBitmap 的包装。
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
                wechat(c, stroke, k);
                break;
            case 1:
                addressBook(c, stroke, k);
                break;
            case 2:
                discover(c, stroke, k);
                break;
            default:
                me(c, stroke, k);
                break;
        }
        return b;
    }

    /**
     * 微信：跟原生那颗一样，一个大对话气泡 + 左下的小尾巴 + 里面三个点。
     *
     * 上一版画的是"一大一小两个气泡"（那是微信 App 的图标，不是底栏那颗），
     * 用户看着不对味。底栏原生那颗是很朴素的单气泡 + 三个点，这里照那个形状来，
     * 描边、圆角、网格跟另外三枚保持同一套。
     */
    private static void wechat(Canvas c, Paint p, float k) {
        Path bubble = new Path();
        bubble.addRoundRect(new RectF(3.0f * k, 4.2f * k, 21.0f * k, 17.4f * k),
                4.6f * k, 4.6f * k, Path.Direction.CW);
        c.drawPath(bubble, p);

        // 左下角的尾巴：两条线从气泡底边上岔出来，跟原生一个走向。
        Path tail = new Path();
        tail.moveTo(8.9f * k, 17.2f * k);
        tail.lineTo(7.8f * k, 21.2f * k);
        tail.lineTo(12.1f * k, 17.3f * k);
        c.drawPath(tail, p);

        // 三个实心点（原生那三点是填实的，不是描边）
        Paint dot = new Paint(p);
        dot.setStyle(Paint.Style.FILL);
        c.drawCircle(8.6f * k, 10.8f * k, 1.35f * k, dot);
        c.drawCircle(12.0f * k, 10.8f * k, 1.35f * k, dot);
        c.drawCircle(15.4f * k, 10.8f * k, 1.35f * k, dot);
    }

    /**
     * 通讯录：一本通讯录（左侧书脊）+ 封面上的半身人，比例按原生那颗重新配过。
     *
     * 上一版人和书都偏小、人又贴着右下角，整体看着像"书里塞了个人"；
     * 原生那颗人是封面正中、脑袋更大，书也更高一点。
     */
    private static void addressBook(Canvas c, Paint p, float k) {
        Path book = new Path();
        book.addRoundRect(new RectF(4.6f * k, 3.0f * k, 19.4f * k, 21.0f * k),
                3.0f * k, 3.0f * k, Path.Direction.CW);
        c.drawPath(book, p);

        // 书脊：贴着左边缘的一条竖线（和左边缘一起构成书脊那两道线）
        c.drawLine(8.4f * k, 3.0f * k, 8.4f * k, 21.0f * k, p);

        // 人：头 + 肩，居中偏右，比上一版大一圈
        c.drawCircle(14.0f * k, 9.2f * k, 2.4f * k, p);
        Path body = new Path();
        body.moveTo(10.9f * k, 17.4f * k);
        body.quadTo(11.4f * k, 13.2f * k, 14.0f * k, 13.2f * k);
        body.quadTo(16.6f * k, 13.2f * k, 17.1f * k, 17.4f * k);
        c.drawPath(body, p);
    }

    /** 发现：指南针（外圈 + 指针菱形），跟原生「发现」同一个语义。 */
    private static void discover(Canvas c, Paint p, float k) {
        c.drawCircle(12f * k, 12.2f * k, 8.2f * k, p);
        Path needle = new Path();
        needle.moveTo(15.9f * k, 7.4f * k);
        needle.lineTo(13.4f * k, 13.4f * k);
        needle.lineTo(8.1f * k, 17.0f * k);
        needle.lineTo(10.6f * k, 11.0f * k);
        needle.close();
        c.drawPath(needle, p);
    }

    /** 我：单人（头 + 肩），和 QQ 那套「人」的写法同一套比例。 */
    private static void me(Canvas c, Paint p, float k) {
        c.drawCircle(12f * k, 8.2f * k, 3.8f * k, p);
        Path body = new Path();
        body.moveTo(4.5f * k, 20.9f * k);
        body.quadTo(5.6f * k, 14.4f * k, 12f * k, 14.4f * k);
        body.quadTo(18.4f * k, 14.4f * k, 19.5f * k, 20.9f * k);
        c.drawPath(body, p);
    }
}
