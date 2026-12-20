package com.hoverbar.app.apps.xhs;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;


/**
 * xhs 专属图标字形（自 NativeGlyphs/HostIcons 迁入本家分类）。
 * 共享笔刷在 NativeGlyphs；本文件只放本家独有的形状。
 */
public final class XhsGlyphs {

    /** 选中（实心）填充小红书红 #FF2442（用户2026-12-20定）：官方矢量路径只换填充色，
     * 形状/分辨率/alpha边缘全不动，清晰度与原图一致；未选中线框不走这里。 */
    private static Paint selectedRedFiller(Paint p) {
        Paint r = new Paint(p);
        r.setColor(0xFFFF2442);
        return XhsNativeGlyphs.filler(r);
    }

    /** 选中态描边件（购物袋提手）同红：提手原走入参黑笔，袋身变红后整图被判
     *  彩色保留原色、渲染层不再着色，黑提手会留下来（2026-12-20 预览核查发现）。 */
    private static Paint selectedRedStroker(Paint p, float k) {
        Paint r = new Paint(p);
        r.setColor(0xFFFF2442);
        return XhsNativeGlyphs.stroker(r, k);
    }



    public static void flame(Canvas c, Paint p, float k, boolean filled) {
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
        XhsNativeGlyphs.part(c, k, filled, outer);
        if (filled) XhsNativeGlyphs.cutFace(c, inner);
        else c.drawPath(inner, XhsNativeGlyphs.stroker(k));
    }


    public static void plusSquare(Canvas c, Paint p, float k, boolean filled) {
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
            c.drawPath(box, XhsNativeGlyphs.filler());
            Paint cl = XhsNativeGlyphs.clear();
            cl.setStyle(Paint.Style.STROKE);
            cl.setStrokeWidth(2.3f * k);
            cl.setStrokeCap(Paint.Cap.ROUND);
            c.drawPath(v, cl);
            c.drawPath(h, cl);
        } else {
            Paint s = XhsNativeGlyphs.stroker(k);
            c.drawPath(box, s);
            c.drawPath(v, s);
            c.drawPath(h, s);
        }
    }

    // 自 ic_xhs_home_normal.xml / ic_xhs_home_selected.xml 转换

    // 自 ic_xhs_store_normal.xml / ic_xhs_store_selected.xml 转换

    // 自 ic_xhs_post.xml / ic_xhs_post.xml 转换

    // 自 ic_xhs_msg_normal.xml / ic_xhs_msg_selected.xml 转换

    // 自 ic_xhs_me_normal.xml / ic_xhs_me_selected.xml 转换

    // 自 ic_xhs_home_normal.xml / ic_xhs_home_selected.xml 转换

    // 自 ic_xhs_store_normal.xml / ic_xhs_store_selected.xml 转换

    // 自 ic_xhs_post.xml / ic_xhs_post.xml 转换

    // 自 ic_xhs_msg_normal.xml / ic_xhs_msg_selected.xml 转换

    // 自 ic_xhs_me_normal.xml / ic_xhs_me_selected.xml 转换

    // 自 ic_xhs_home_normal.xml / ic_xhs_home_selected.xml 转换
    public static void xhHome(Canvas c, Paint p, float k, boolean filled) {
        if (filled) {
            {
                Path q = new Path(); q.setFillType(Path.FillType.EVEN_ODD);
                q.moveTo(2.30f*k, 10.80f*k);
                q.lineTo(12.00f*k, 2.50f*k);
                q.lineTo(21.70f*k, 10.80f*k);
                q.lineTo(20.20f*k, 12.60f*k);
                q.lineTo(19.30f*k, 11.80f*k);
                q.lineTo(19.30f*k, 20.90f*k);
                q.lineTo(14.50f*k, 20.90f*k);
                q.lineTo(14.50f*k, 15.10f*k);
                q.cubicTo(14.50f*k, 13.73f*k, 13.37f*k, 12.60f*k, 12.00f*k, 12.60f*k);
                q.cubicTo(10.63f*k, 12.60f*k, 9.50f*k, 13.73f*k, 9.50f*k, 15.10f*k);
                q.lineTo(9.50f*k, 20.90f*k);
                q.lineTo(4.70f*k, 20.90f*k);
                q.lineTo(4.70f*k, 11.80f*k);
                q.lineTo(3.80f*k, 12.60f*k);
                q.close();
                c.drawPath(q, selectedRedFiller(p));
            }
        } else {
            {
                Path q = new Path(); q.setFillType(Path.FillType.WINDING);
                q.moveTo(3.30f*k, 10.40f*k);
                q.lineTo(12.00f*k, 3.40f*k);
                q.lineTo(20.70f*k, 10.40f*k);
                Paint s = XhsNativeGlyphs.stroker(p, k); s.setStrokeWidth(1.70f*k); c.drawPath(q, s);
            }
            {
                Path q = new Path(); q.setFillType(Path.FillType.WINDING);
                q.moveTo(5.70f*k, 9.00f*k);
                q.lineTo(5.70f*k, 20.50f*k);
                q.lineTo(18.30f*k, 20.50f*k);
                q.lineTo(18.30f*k, 9.00f*k);
                Paint s = XhsNativeGlyphs.stroker(p, k); s.setStrokeWidth(1.70f*k); c.drawPath(q, s);
            }
            {
                Path q = new Path(); q.setFillType(Path.FillType.WINDING);
                q.moveTo(10.00f*k, 20.50f*k);
                q.lineTo(10.00f*k, 15.00f*k);
                q.cubicTo(10.00f*k, 13.90f*k, 10.90f*k, 13.00f*k, 12.00f*k, 13.00f*k);
                q.cubicTo(13.10f*k, 13.00f*k, 14.00f*k, 13.90f*k, 14.00f*k, 15.00f*k);
                q.lineTo(14.00f*k, 20.50f*k);
                Paint s = XhsNativeGlyphs.stroker(p, k); s.setStrokeWidth(1.70f*k); c.drawPath(q, s);
            }
        }
    }

    // 自 ic_xhs_store_normal.xml / ic_xhs_store_selected.xml 转换
    public static void xhStore(Canvas c, Paint p, float k, boolean filled) {
        if (filled) {
            {
                Path q = new Path(); q.setFillType(Path.FillType.EVEN_ODD);
                q.moveTo(4.50f*k, 8.45f*k);
                q.lineTo(19.50f*k, 8.45f*k);
                q.lineTo(18.55f*k, 20.75f*k);
                q.lineTo(5.45f*k, 20.75f*k);
                q.close();
                c.drawPath(q, selectedRedFiller(p));
            }
            {
                Path q = new Path(); q.setFillType(Path.FillType.WINDING);
                q.moveTo(8.90f*k, 8.35f*k);
                q.lineTo(8.90f*k, 7.10f*k);
                q.cubicTo(8.90f*k, 5.40f*k, 10.30f*k, 4.00f*k, 12.00f*k, 4.00f*k);
                q.cubicTo(13.70f*k, 4.00f*k, 15.10f*k, 5.40f*k, 15.10f*k, 7.10f*k);
                q.lineTo(15.10f*k, 8.35f*k);
                Paint s = selectedRedStroker(p, k); s.setStrokeWidth(1.90f*k); c.drawPath(q, s);
            }
        } else {
            {
                Path q = new Path(); q.setFillType(Path.FillType.WINDING);
                q.moveTo(4.70f*k, 8.60f*k);
                q.lineTo(19.30f*k, 8.60f*k);
                q.lineTo(18.40f*k, 20.60f*k);
                q.lineTo(5.60f*k, 20.60f*k);
                q.close();
                Paint s = XhsNativeGlyphs.stroker(p, k); s.setStrokeWidth(1.70f*k); c.drawPath(q, s);
            }
            {
                Path q = new Path(); q.setFillType(Path.FillType.WINDING);
                q.moveTo(8.90f*k, 8.60f*k);
                q.lineTo(8.90f*k, 7.10f*k);
                q.cubicTo(8.90f*k, 5.40f*k, 10.30f*k, 4.00f*k, 12.00f*k, 4.00f*k);
                q.cubicTo(13.70f*k, 4.00f*k, 15.10f*k, 5.40f*k, 15.10f*k, 7.10f*k);
                q.lineTo(15.10f*k, 8.60f*k);
                Paint s = XhsNativeGlyphs.stroker(p, k); s.setStrokeWidth(1.70f*k); c.drawPath(q, s);
            }
        }
    }

    // 自 ic_xhs_post.xml / ic_xhs_post.xml 转换
    public static void xhPost(Canvas c, Paint p, float k, boolean filled) {
        if (filled) {
            {
                Path q = new Path(); q.setFillType(Path.FillType.WINDING);
                q.moveTo(12.00f*k, 2.60f*k);
                q.cubicTo(15.35f*k, 2.60f*k, 18.46f*k, 4.40f*k, 20.14f*k, 7.30f*k);
                q.cubicTo(21.82f*k, 10.20f*k, 21.82f*k, 13.80f*k, 20.14f*k, 16.70f*k);
                q.cubicTo(18.46f*k, 19.60f*k, 15.35f*k, 21.40f*k, 12.00f*k, 21.40f*k);
                q.cubicTo(8.65f*k, 21.40f*k, 5.54f*k, 19.60f*k, 3.86f*k, 16.70f*k);
                q.cubicTo(2.18f*k, 13.80f*k, 2.18f*k, 10.20f*k, 3.86f*k, 7.30f*k);
                q.cubicTo(5.54f*k, 4.40f*k, 8.65f*k, 2.60f*k, 12.00f*k, 2.60f*k);
                q.close();
                Paint s = new Paint(Paint.ANTI_ALIAS_FLAG); s.setStyle(Paint.Style.FILL); s.setColor(0xFFFF2442); c.drawPath(q, s);
            }
            {
                Path q = new Path(); q.setFillType(Path.FillType.WINDING);
                q.moveTo(12.00f*k, 7.60f*k);
                q.lineTo(12.00f*k, 16.40f*k);
                q.moveTo(7.60f*k, 12.00f*k);
                q.lineTo(16.40f*k, 12.00f*k);
                Paint s = new Paint(Paint.ANTI_ALIAS_FLAG); s.setStyle(Paint.Style.STROKE); s.setStrokeWidth(2.10f*k); s.setStrokeCap(Paint.Cap.ROUND); s.setStrokeJoin(Paint.Join.ROUND); s.setColor(0xFFFFFFFF); c.drawPath(q, s);
            }
        } else {
            {
                Path q = new Path(); q.setFillType(Path.FillType.WINDING);
                q.moveTo(12.00f*k, 2.60f*k);
                q.cubicTo(15.35f*k, 2.60f*k, 18.46f*k, 4.40f*k, 20.14f*k, 7.30f*k);
                q.cubicTo(21.82f*k, 10.20f*k, 21.82f*k, 13.80f*k, 20.14f*k, 16.70f*k);
                q.cubicTo(18.46f*k, 19.60f*k, 15.35f*k, 21.40f*k, 12.00f*k, 21.40f*k);
                q.cubicTo(8.65f*k, 21.40f*k, 5.54f*k, 19.60f*k, 3.86f*k, 16.70f*k);
                q.cubicTo(2.18f*k, 13.80f*k, 2.18f*k, 10.20f*k, 3.86f*k, 7.30f*k);
                q.cubicTo(5.54f*k, 4.40f*k, 8.65f*k, 2.60f*k, 12.00f*k, 2.60f*k);
                q.close();
                Paint s = new Paint(Paint.ANTI_ALIAS_FLAG); s.setStyle(Paint.Style.FILL); s.setColor(0xFFFF2442); c.drawPath(q, s);
            }
            {
                Path q = new Path(); q.setFillType(Path.FillType.WINDING);
                q.moveTo(12.00f*k, 7.60f*k);
                q.lineTo(12.00f*k, 16.40f*k);
                q.moveTo(7.60f*k, 12.00f*k);
                q.lineTo(16.40f*k, 12.00f*k);
                Paint s = new Paint(Paint.ANTI_ALIAS_FLAG); s.setStyle(Paint.Style.STROKE); s.setStrokeWidth(2.10f*k); s.setStrokeCap(Paint.Cap.ROUND); s.setStrokeJoin(Paint.Join.ROUND); s.setColor(0xFFFFFFFF); c.drawPath(q, s);
            }
        }
    }

    // 自 ic_xhs_msg_normal.xml / ic_xhs_msg_selected.xml 转换
    public static void xhMsg(Canvas c, Paint p, float k, boolean filled) {
        if (filled) {
            {
                Path q = new Path(); q.setFillType(Path.FillType.EVEN_ODD);
                q.moveTo(12.00f*k, 2.70f*k);
                q.cubicTo(9.00f*k, 2.70f*k, 6.90f*k, 5.00f*k, 6.90f*k, 8.10f*k);
                q.lineTo(6.90f*k, 12.20f*k);
                q.lineTo(5.10f*k, 15.90f*k);
                q.lineTo(18.90f*k, 15.90f*k);
                q.lineTo(17.10f*k, 12.20f*k);
                q.lineTo(17.10f*k, 8.10f*k);
                q.cubicTo(17.10f*k, 5.00f*k, 15.00f*k, 2.70f*k, 12.00f*k, 2.70f*k);
                q.close();
                c.drawPath(q, selectedRedFiller(p));
            }
            {
                Path q = new Path(); q.setFillType(Path.FillType.EVEN_ODD);
                q.moveTo(10.10f*k, 17.40f*k);
                q.lineTo(13.90f*k, 17.40f*k);
                q.cubicTo(13.50f*k, 18.70f*k, 10.50f*k, 18.70f*k, 10.10f*k, 17.40f*k);
                q.close();
                c.drawPath(q, selectedRedFiller(p));
            }
        } else {
            {
                Path q = new Path(); q.setFillType(Path.FillType.WINDING);
                q.moveTo(12.00f*k, 3.20f*k);
                q.cubicTo(9.20f*k, 3.20f*k, 7.30f*k, 5.30f*k, 7.30f*k, 8.10f*k);
                q.lineTo(7.30f*k, 12.30f*k);
                q.lineTo(5.60f*k, 15.70f*k);
                q.lineTo(18.40f*k, 15.70f*k);
                q.lineTo(16.70f*k, 12.30f*k);
                q.lineTo(16.70f*k, 8.10f*k);
                q.cubicTo(16.70f*k, 5.30f*k, 14.80f*k, 3.20f*k, 12.00f*k, 3.20f*k);
                q.close();
                Paint s = XhsNativeGlyphs.stroker(p, k); s.setStrokeWidth(1.70f*k); c.drawPath(q, s);
            }
            {
                Path q = new Path(); q.setFillType(Path.FillType.WINDING);
                q.moveTo(10.20f*k, 17.90f*k);
                q.cubicTo(10.60f*k, 19.00f*k, 13.40f*k, 19.00f*k, 13.80f*k, 17.90f*k);
                Paint s = XhsNativeGlyphs.stroker(p, k); s.setStrokeWidth(1.70f*k); c.drawPath(q, s);
            }
        }
    }

    // 自 ic_xhs_me_normal.xml / ic_xhs_me_selected.xml 转换
    public static void xhMe(Canvas c, Paint p, float k, boolean filled) {
        if (filled) {
            {
                Path q = new Path(); q.setFillType(Path.FillType.EVEN_ODD);
                q.moveTo(12.00f*k, 4.20f*k);
                q.cubicTo(13.50f*k, 4.20f*k, 14.89f*k, 5.00f*k, 15.64f*k, 6.30f*k);
                q.cubicTo(16.39f*k, 7.60f*k, 16.39f*k, 9.20f*k, 15.64f*k, 10.50f*k);
                q.cubicTo(14.89f*k, 11.80f*k, 13.50f*k, 12.60f*k, 12.00f*k, 12.60f*k);
                q.cubicTo(10.50f*k, 12.60f*k, 9.11f*k, 11.80f*k, 8.36f*k, 10.50f*k);
                q.cubicTo(7.61f*k, 9.20f*k, 7.61f*k, 7.60f*k, 8.36f*k, 6.30f*k);
                q.cubicTo(9.11f*k, 5.00f*k, 10.50f*k, 4.20f*k, 12.00f*k, 4.20f*k);
                q.close();
                c.drawPath(q, selectedRedFiller(p));
            }
            {
                Path q = new Path(); q.setFillType(Path.FillType.EVEN_ODD);
                q.moveTo(4.00f*k, 21.00f*k);
                q.cubicTo(4.00f*k, 16.60f*k, 7.60f*k, 13.60f*k, 12.00f*k, 13.60f*k);
                q.cubicTo(16.40f*k, 13.60f*k, 20.00f*k, 16.60f*k, 20.00f*k, 21.00f*k);
                q.close();
                c.drawPath(q, selectedRedFiller(p));
            }
        } else {
            {
                Path q = new Path(); q.setFillType(Path.FillType.WINDING);
                q.moveTo(12.00f*k, 4.40f*k);
                q.cubicTo(13.39f*k, 4.40f*k, 14.68f*k, 5.14f*k, 15.38f*k, 6.35f*k);
                q.cubicTo(16.07f*k, 7.56f*k, 16.07f*k, 9.04f*k, 15.38f*k, 10.25f*k);
                q.cubicTo(14.68f*k, 11.46f*k, 13.39f*k, 12.20f*k, 12.00f*k, 12.20f*k);
                q.cubicTo(10.61f*k, 12.20f*k, 9.32f*k, 11.46f*k, 8.62f*k, 10.25f*k);
                q.cubicTo(7.93f*k, 9.04f*k, 7.93f*k, 7.56f*k, 8.62f*k, 6.35f*k);
                q.cubicTo(9.32f*k, 5.14f*k, 10.61f*k, 4.40f*k, 12.00f*k, 4.40f*k);
                q.close();
                Paint s = XhsNativeGlyphs.stroker(p, k); s.setStrokeWidth(1.70f*k); c.drawPath(q, s);
            }
            {
                Path q = new Path(); q.setFillType(Path.FillType.WINDING);
                q.moveTo(4.40f*k, 20.60f*k);
                q.cubicTo(4.40f*k, 16.40f*k, 7.80f*k, 13.80f*k, 12.00f*k, 13.80f*k);
                q.cubicTo(16.20f*k, 13.80f*k, 19.60f*k, 16.40f*k, 19.60f*k, 20.60f*k);
                Paint s = XhsNativeGlyphs.stroker(p, k); s.setStrokeWidth(1.70f*k); c.drawPath(q, s);
            }
        }
    }

    private XhsGlyphs() {
    }
}
