package com.hoverbar.app.apps.instagram;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.LinearGradient;
import android.graphics.Path;
import android.graphics.Shader;


/**
 * Instagram 专属图标字形：官方包 459.0.0.47.68 底栏 tab_*_drawable selector 指向的
 * AppIkonDrawable 原图（assets/igic.bin 编译矢量，按官方解析器格式解出原值路径，
 * 24 网格）。未选中 = outline、选中 = filled，形状与官方一致，不是手绘。
 * 私信未选中走 prism 版（描边纸飞机，官方 strokeWidth 2）。
 */
public final class InstagramGlyphs {

    /**
     * 选中实心官方图标渐变（用户 2026-12-20 定）：左下黄橙→粉红→右上紫蓝，
     * 色标 #FEDA75/#FA7E1E/#D62976/#962FBF/#4F5BD5（Instagram 官方图标渐变）。
     * 只换填充颜色，路径形状/清晰度不变；未选中线框与真实头像不动。
     */
    static Paint gradientFiller(float k) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.FILL);
        p.setShader(new LinearGradient(0f, 24f * k, 24f * k, 0f,
                InstagramAssets.selectedGradient(), null, Shader.TileMode.CLAMP));
        return p;
    }

    /** instagram_home_pano_prism_outline_24（未选中）/ instagram_home_pano_prism_filled_24（选中）。 */
    public static void igHome(Canvas c, Paint p, float k, boolean filled) {
        if (filled) {
            Path g0 = new Path();
            g0.setFillType(Path.FillType.EVEN_ODD);
            g0.moveTo(21.762f * k, 8.786f * k);
            g0.lineTo(14.762f * k, 2.106f * k);
            g0.cubicTo(13.214f * k, 0.625f * k, 10.788f * k, 0.625f * k, 9.238f * k, 2.106f * k);
            g0.lineTo(2.238f * k, 8.787f * k);
            g0.cubicTo(1.451f * k, 9.538f * k, 1.000f * k, 10.593f * k, 1.000f * k, 11.688f * k);
            g0.lineTo(1.000f * k, 19.000f * k);
            g0.cubicTo(1.000f * k, 21.206f * k, 2.794f * k, 23.000f * k, 5.000f * k, 23.000f * k);
            g0.lineTo(8.000f * k, 23.000f * k);
            g0.cubicTo(8.562f * k, 23.000f * k, 9.000f * k, 22.552f * k, 9.000f * k, 22.000f * k);
            g0.lineTo(9.000f * k, 15.000f * k);
            g0.cubicTo(9.000f * k, 13.342f * k, 10.347f * k, 12.000f * k, 12.000f * k, 12.000f * k);
            g0.cubicTo(13.658f * k, 12.000f * k, 15.000f * k, 13.342f * k, 15.000f * k, 15.000f * k);
            g0.lineTo(15.000f * k, 22.000f * k);
            g0.cubicTo(15.000f * k, 22.552f * k, 15.438f * k, 23.000f * k, 16.000f * k, 23.000f * k);
            g0.lineTo(19.000f * k, 23.000f * k);
            g0.cubicTo(21.206f * k, 23.000f * k, 23.000f * k, 21.206f * k, 23.000f * k, 19.000f * k);
            g0.lineTo(23.000f * k, 11.688f * k);
            g0.cubicTo(23.000f * k, 10.593f * k, 22.549f * k, 9.538f * k, 21.762f * k, 8.786f * k);
            g0.close();
            c.drawPath(g0, gradientFiller(k));
        } else {
            Path g0 = new Path();
            g0.setFillType(Path.FillType.EVEN_ODD);
            g0.moveTo(21.762f * k, 8.786f * k);
            g0.lineTo(14.762f * k, 2.106f * k);
            g0.cubicTo(13.266f * k, 0.688f * k, 10.735f * k, 0.688f * k, 9.238f * k, 2.106f * k);
            g0.lineTo(2.238f * k, 8.787f * k);
            g0.cubicTo(1.451f * k, 9.538f * k, 1.000f * k, 10.593f * k, 1.000f * k, 11.688f * k);
            g0.lineTo(1.000f * k, 20.000f * k);
            g0.cubicTo(1.000f * k, 21.654f * k, 2.346f * k, 23.000f * k, 4.000f * k, 23.000f * k);
            g0.lineTo(9.000f * k, 23.000f * k);
            g0.cubicTo(9.562f * k, 23.000f * k, 10.000f * k, 22.562f * k, 10.000f * k, 22.000f * k);
            g0.lineTo(10.000f * k, 15.000f * k);
            g0.cubicTo(10.000f * k, 13.897f * k, 10.897f * k, 13.000f * k, 12.000f * k, 13.000f * k);
            g0.cubicTo(13.090f * k, 13.000f * k, 13.980f * k, 13.875f * k, 14.000f * k, 14.962f * k);
            g0.cubicTo(14.000f * k, 14.974f * k, 14.000f * k, 22.000f * k, 14.000f * k, 22.000f * k);
            g0.cubicTo(14.000f * k, 22.562f * k, 14.438f * k, 23.000f * k, 15.000f * k, 23.000f * k);
            g0.lineTo(20.000f * k, 23.000f * k);
            g0.cubicTo(21.654f * k, 23.000f * k, 23.000f * k, 21.654f * k, 23.000f * k, 20.000f * k);
            g0.lineTo(23.000f * k, 11.688f * k);
            g0.cubicTo(23.000f * k, 10.593f * k, 22.549f * k, 9.538f * k, 21.762f * k, 8.786f * k);
            g0.close();
            g0.moveTo(21.000f * k, 20.000f * k);
            g0.cubicTo(21.000f * k, 20.552f * k, 20.552f * k, 21.000f * k, 20.000f * k, 21.000f * k);
            g0.lineTo(16.000f * k, 21.000f * k);
            g0.cubicTo(16.000f * k, 21.000f * k, 16.000f * k, 15.015f * k, 16.000f * k, 15.000f * k);
            g0.cubicTo(16.000f * k, 12.794f * k, 14.206f * k, 11.000f * k, 12.000f * k, 11.000f * k);
            g0.cubicTo(9.794f * k, 11.000f * k, 8.000f * k, 12.794f * k, 8.000f * k, 15.000f * k);
            g0.lineTo(8.000f * k, 21.000f * k);
            g0.lineTo(4.000f * k, 21.000f * k);
            g0.cubicTo(3.448f * k, 21.000f * k, 3.000f * k, 20.552f * k, 3.000f * k, 20.000f * k);
            g0.lineTo(3.000f * k, 11.688f * k);
            g0.cubicTo(3.000f * k, 11.137f * k, 3.226f * k, 10.609f * k, 3.625f * k, 10.234f * k);
            g0.lineTo(10.625f * k, 3.562f * k);
            g0.cubicTo(11.375f * k, 2.839f * k, 12.625f * k, 2.839f * k, 13.375f * k, 3.562f * k);
            g0.lineTo(20.375f * k, 10.233f * k);
            g0.cubicTo(20.775f * k, 10.609f * k, 21.000f * k, 11.137f * k, 21.000f * k, 11.688f * k);
            g0.lineTo(21.000f * k, 20.000f * k);
            g0.close();
            c.drawPath(g0, InstagramNativeGlyphs.filler(p));
        }
    }

    /** instagram_reels_pano_prism_outline_24（未选中）/ instagram_reels_pano_prism_filled_24（选中）。 */
    public static void igReels(Canvas c, Paint p, float k, boolean filled) {
        if (filled) {
            Path g0 = new Path();
            g0.setFillType(Path.FillType.EVEN_ODD);
            g0.moveTo(22.938f * k, 7.464f * k);
            g0.cubicTo(22.875f * k, 6.103f * k, 22.636f * k, 5.312f * k, 22.438f * k, 4.793f * k);
            g0.cubicTo(22.125f * k, 4.023f * k, 21.750f * k, 3.420f * k, 21.159f * k, 2.841f * k);
            g0.cubicTo(20.579f * k, 2.250f * k, 19.976f * k, 1.875f * k, 19.208f * k, 1.562f * k);
            g0.cubicTo(18.688f * k, 1.364f * k, 17.896f * k, 1.125f * k, 16.535f * k, 1.062f * k);
            g0.cubicTo(15.336f * k, 1.000f * k, 14.978f * k, 1.000f * k, 12.000f * k, 1.000f * k);
            g0.cubicTo(9.023f * k, 1.000f * k, 8.664f * k, 1.000f * k, 7.464f * k, 1.062f * k);
            g0.cubicTo(6.103f * k, 1.125f * k, 5.312f * k, 1.364f * k, 4.792f * k, 1.562f * k);
            g0.cubicTo(4.023f * k, 1.875f * k, 3.421f * k, 2.261f * k, 2.841f * k, 2.841f * k);
            g0.cubicTo(2.261f * k, 3.421f * k, 1.875f * k, 4.023f * k, 1.562f * k, 4.792f * k);
            g0.cubicTo(1.364f * k, 5.312f * k, 1.125f * k, 6.103f * k, 1.062f * k, 7.465f * k);
            g0.cubicTo(1.000f * k, 8.664f * k, 1.000f * k, 9.023f * k, 1.000f * k, 12.000f * k);
            g0.cubicTo(1.000f * k, 14.978f * k, 1.000f * k, 15.336f * k, 1.062f * k, 16.536f * k);
            g0.cubicTo(1.125f * k, 17.896f * k, 1.364f * k, 18.688f * k, 1.562f * k, 19.207f * k);
            g0.cubicTo(1.875f * k, 19.976f * k, 2.250f * k, 20.580f * k, 2.841f * k, 21.159f * k);
            g0.cubicTo(3.421f * k, 21.750f * k, 4.023f * k, 22.125f * k, 4.792f * k, 22.438f * k);
            g0.cubicTo(5.312f * k, 22.636f * k, 6.103f * k, 22.875f * k, 7.465f * k, 22.938f * k);
            g0.cubicTo(8.664f * k, 23.000f * k, 9.023f * k, 23.000f * k, 12.000f * k, 23.000f * k);
            g0.cubicTo(14.978f * k, 23.000f * k, 15.336f * k, 23.000f * k, 16.536f * k, 22.938f * k);
            g0.cubicTo(17.896f * k, 22.875f * k, 18.688f * k, 22.636f * k, 19.207f * k, 22.438f * k);
            g0.cubicTo(19.976f * k, 22.125f * k, 20.580f * k, 21.750f * k, 21.160f * k, 21.158f * k);
            g0.cubicTo(21.750f * k, 20.578f * k, 22.125f * k, 19.976f * k, 22.438f * k, 19.208f * k);
            g0.cubicTo(22.636f * k, 18.688f * k, 22.875f * k, 17.896f * k, 22.938f * k, 16.535f * k);
            g0.cubicTo(23.000f * k, 15.336f * k, 23.000f * k, 14.978f * k, 23.000f * k, 12.000f * k);
            g0.cubicTo(23.000f * k, 9.023f * k, 23.000f * k, 8.664f * k, 22.938f * k, 7.464f * k);
            g0.close();
            g0.moveTo(15.857f * k, 13.520f * k);
            g0.lineTo(10.606f * k, 16.520f * k);
            g0.cubicTo(9.438f * k, 17.188f * k, 7.988f * k, 16.344f * k, 7.988f * k, 15.000f * k);
            g0.lineTo(7.988f * k, 9.000f * k);
            g0.cubicTo(7.988f * k, 7.656f * k, 9.438f * k, 6.812f * k, 10.606f * k, 7.481f * k);
            g0.lineTo(15.857f * k, 10.481f * k);
            g0.cubicTo(17.032f * k, 11.152f * k, 17.032f * k, 12.848f * k, 15.857f * k, 13.520f * k);
            g0.close();
            c.drawPath(g0, gradientFiller(k));
        } else {
            Path g0 = new Path();
            g0.setFillType(Path.FillType.EVEN_ODD);
            g0.moveTo(22.938f * k, 7.468f * k);
            g0.cubicTo(22.875f * k, 6.108f * k, 22.625f * k, 5.326f * k, 22.423f * k, 4.799f * k);
            g0.cubicTo(22.125f * k, 4.028f * k, 21.733f * k, 3.426f * k, 21.153f * k, 2.847f * k);
            g0.cubicTo(20.573f * k, 2.267f * k, 19.971f * k, 1.875f * k, 19.203f * k, 1.578f * k);
            g0.cubicTo(18.674f * k, 1.375f * k, 17.892f * k, 1.125f * k, 16.531f * k, 1.062f * k);
            g0.cubicTo(15.333f * k, 1.012f * k, 14.976f * k, 1.000f * k, 12.000f * k, 1.000f * k);
            g0.cubicTo(9.024f * k, 1.000f * k, 8.667f * k, 1.012f * k, 7.468f * k, 1.062f * k);
            g0.cubicTo(6.108f * k, 1.125f * k, 5.326f * k, 1.375f * k, 4.798f * k, 1.577f * k);
            g0.cubicTo(4.028f * k, 1.875f * k, 3.427f * k, 2.268f * k, 2.848f * k, 2.847f * k);
            g0.cubicTo(2.268f * k, 3.427f * k, 1.875f * k, 4.028f * k, 1.578f * k, 4.797f * k);
            g0.cubicTo(1.375f * k, 5.326f * k, 1.125f * k, 6.108f * k, 1.062f * k, 7.469f * k);
            g0.cubicTo(1.012f * k, 8.667f * k, 1.000f * k, 9.024f * k, 1.000f * k, 12.000f * k);
            g0.cubicTo(1.000f * k, 14.976f * k, 1.012f * k, 15.333f * k, 1.062f * k, 16.532f * k);
            g0.cubicTo(1.125f * k, 17.892f * k, 1.375f * k, 18.674f * k, 1.577f * k, 19.201f * k);
            g0.cubicTo(1.875f * k, 19.971f * k, 2.267f * k, 20.574f * k, 2.847f * k, 21.152f * k);
            g0.cubicTo(3.427f * k, 21.733f * k, 4.028f * k, 22.125f * k, 4.797f * k, 22.422f * k);
            g0.cubicTo(5.326f * k, 22.625f * k, 6.108f * k, 22.875f * k, 7.469f * k, 22.938f * k);
            g0.cubicTo(8.667f * k, 22.988f * k, 9.024f * k, 23.000f * k, 12.000f * k, 23.000f * k);
            g0.cubicTo(14.976f * k, 23.000f * k, 15.333f * k, 22.988f * k, 16.532f * k, 22.938f * k);
            g0.cubicTo(17.892f * k, 22.875f * k, 18.674f * k, 22.625f * k, 19.201f * k, 22.423f * k);
            g0.cubicTo(19.971f * k, 22.125f * k, 20.574f * k, 21.733f * k, 21.152f * k, 21.152f * k);
            g0.cubicTo(21.733f * k, 20.573f * k, 22.125f * k, 19.971f * k, 22.422f * k, 19.203f * k);
            g0.cubicTo(22.625f * k, 18.674f * k, 22.875f * k, 17.892f * k, 22.938f * k, 16.531f * k);
            g0.cubicTo(22.988f * k, 15.333f * k, 23.000f * k, 14.976f * k, 23.000f * k, 12.000f * k);
            g0.cubicTo(23.000f * k, 9.024f * k, 22.988f * k, 8.667f * k, 22.938f * k, 7.468f * k);
            g0.close();
            g0.moveTo(20.938f * k, 16.438f * k);
            g0.cubicTo(20.888f * k, 17.500f * k, 20.709f * k, 18.092f * k, 20.562f * k, 18.479f * k);
            g0.cubicTo(20.360f * k, 19.000f * k, 20.125f * k, 19.354f * k, 19.737f * k, 19.738f * k);
            g0.cubicTo(19.355f * k, 20.125f * k, 19.000f * k, 20.360f * k, 18.478f * k, 20.562f * k);
            g0.cubicTo(18.092f * k, 20.709f * k, 17.500f * k, 20.888f * k, 16.438f * k, 20.938f * k);
            g0.cubicTo(15.279f * k, 20.989f * k, 14.938f * k, 21.000f * k, 12.000f * k, 21.000f * k);
            g0.cubicTo(9.062f * k, 21.000f * k, 8.721f * k, 20.989f * k, 7.562f * k, 20.938f * k);
            g0.cubicTo(6.500f * k, 20.888f * k, 5.908f * k, 20.709f * k, 5.520f * k, 20.562f * k);
            g0.cubicTo(5.000f * k, 20.360f * k, 4.646f * k, 20.125f * k, 4.262f * k, 19.737f * k);
            g0.cubicTo(3.875f * k, 19.355f * k, 3.639f * k, 19.000f * k, 3.438f * k, 18.478f * k);
            g0.cubicTo(3.291f * k, 18.092f * k, 3.112f * k, 17.500f * k, 3.062f * k, 16.438f * k);
            g0.cubicTo(3.011f * k, 15.279f * k, 3.000f * k, 14.938f * k, 3.000f * k, 12.000f * k);
            g0.cubicTo(3.000f * k, 9.062f * k, 3.011f * k, 8.721f * k, 3.062f * k, 7.562f * k);
            g0.cubicTo(3.112f * k, 6.500f * k, 3.291f * k, 5.908f * k, 3.438f * k, 5.521f * k);
            g0.cubicTo(3.639f * k, 5.000f * k, 3.875f * k, 4.645f * k, 4.263f * k, 4.261f * k);
            g0.cubicTo(4.645f * k, 3.875f * k, 5.000f * k, 3.639f * k, 5.522f * k, 3.438f * k);
            g0.cubicTo(5.908f * k, 3.291f * k, 6.500f * k, 3.112f * k, 7.562f * k, 3.062f * k);
            g0.cubicTo(8.721f * k, 3.011f * k, 9.062f * k, 3.000f * k, 12.000f * k, 3.000f * k);
            g0.cubicTo(14.938f * k, 3.000f * k, 15.279f * k, 3.011f * k, 16.438f * k, 3.062f * k);
            g0.cubicTo(17.500f * k, 3.112f * k, 18.092f * k, 3.291f * k, 18.480f * k, 3.438f * k);
            g0.cubicTo(19.000f * k, 3.639f * k, 19.354f * k, 3.875f * k, 19.738f * k, 4.263f * k);
            g0.cubicTo(20.125f * k, 4.645f * k, 20.360f * k, 5.000f * k, 20.562f * k, 5.522f * k);
            g0.cubicTo(20.709f * k, 5.908f * k, 20.888f * k, 6.500f * k, 20.938f * k, 7.562f * k);
            g0.cubicTo(20.989f * k, 8.721f * k, 21.000f * k, 9.062f * k, 21.000f * k, 12.000f * k);
            g0.cubicTo(21.000f * k, 14.938f * k, 20.989f * k, 15.279f * k, 20.938f * k, 16.438f * k);
            g0.close();
            g0.moveTo(16.353f * k, 9.612f * k);
            g0.lineTo(11.102f * k, 6.612f * k);
            g0.cubicTo(10.250f * k, 6.125f * k, 9.213f * k, 6.125f * k, 8.358f * k, 6.625f * k);
            g0.cubicTo(7.500f * k, 7.125f * k, 6.988f * k, 8.000f * k, 6.988f * k, 9.000f * k);
            g0.lineTo(6.988f * k, 15.000f * k);
            g0.cubicTo(6.988f * k, 16.000f * k, 7.500f * k, 16.875f * k, 8.358f * k, 17.375f * k);
            g0.cubicTo(8.790f * k, 17.625f * k, 9.264f * k, 17.750f * k, 9.738f * k, 17.750f * k);
            g0.cubicTo(10.206f * k, 17.750f * k, 10.675f * k, 17.625f * k, 11.102f * k, 17.388f * k);
            g0.lineTo(16.353f * k, 14.388f * k);
            g0.cubicTo(17.220f * k, 13.891f * k, 17.739f * k, 13.000f * k, 17.739f * k, 12.000f * k);
            g0.cubicTo(17.739f * k, 11.000f * k, 17.220f * k, 10.108f * k, 16.353f * k, 9.612f * k);
            g0.close();
            g0.moveTo(15.360f * k, 12.651f * k);
            g0.lineTo(10.110f * k, 15.651f * k);
            g0.cubicTo(9.774f * k, 15.845f * k, 9.476f * k, 15.714f * k, 9.362f * k, 15.649f * k);
            g0.cubicTo(9.250f * k, 15.584f * k, 8.988f * k, 15.390f * k, 8.988f * k, 15.000f * k);
            g0.lineTo(8.988f * k, 9.000f * k);
            g0.cubicTo(8.988f * k, 8.610f * k, 9.250f * k, 8.416f * k, 9.362f * k, 8.350f * k);
            g0.cubicTo(9.438f * k, 8.312f * k, 9.562f * k, 8.250f * k, 9.750f * k, 8.250f * k);
            g0.cubicTo(9.852f * k, 8.250f * k, 9.979f * k, 8.273f * k, 10.110f * k, 8.349f * k);
            g0.lineTo(15.360f * k, 11.349f * k);
            g0.cubicTo(15.701f * k, 11.544f * k, 15.738f * k, 11.875f * k, 15.738f * k, 12.000f * k);
            g0.cubicTo(15.738f * k, 12.125f * k, 15.701f * k, 12.456f * k, 15.360f * k, 12.651f * k);
            g0.close();
            c.drawPath(g0, InstagramNativeGlyphs.filler(p));
        }
    }

    /** instagram_direct_prism_outline_24（未选中）/ instagram_direct_prism_filled_24（选中）。 */
    public static void igDirect(Canvas c, Paint p, float k, boolean filled) {
        if (filled) {
            Path g0 = new Path();
            g0.setFillType(Path.FillType.EVEN_ODD);
            g0.moveTo(22.513f * k, 3.576f * k);
            g0.cubicTo(21.826f * k, 2.552f * k, 20.625f * k, 2.000f * k, 19.375f * k, 2.000f * k);
            g0.lineTo(4.625f * k, 2.000f * k);
            g0.cubicTo(3.147f * k, 2.000f * k, 1.750f * k, 2.812f * k, 1.161f * k, 4.173f * k);
            g0.cubicTo(0.562f * k, 5.562f * k, 0.864f * k, 7.108f * k, 1.938f * k, 8.170f * k);
            g0.lineTo(5.312f * k, 11.466f * k);
            g0.cubicTo(5.625f * k, 11.778f * k, 6.110f * k, 11.842f * k, 6.500f * k, 11.625f * k);
            g0.lineTo(15.021f * k, 6.772f * k);
            g0.cubicTo(15.500f * k, 6.500f * k, 16.109f * k, 6.666f * k, 16.375f * k, 7.147f * k);
            g0.cubicTo(16.657f * k, 7.625f * k, 16.489f * k, 8.237f * k, 16.000f * k, 8.511f * k);
            g0.lineTo(7.483f * k, 13.361f * k);
            g0.cubicTo(7.096f * k, 13.582f * k, 6.901f * k, 14.032f * k, 7.000f * k, 14.466f * k);
            g0.lineTo(8.224f * k, 19.500f * k);
            g0.cubicTo(8.562f * k, 20.921f * k, 9.711f * k, 22.037f * k, 11.151f * k, 22.269f * k);
            g0.cubicTo(11.359f * k, 22.312f * k, 11.562f * k, 22.312f * k, 11.767f * k, 22.312f * k);
            g0.cubicTo(13.026f * k, 22.312f * k, 14.168f * k, 21.676f * k, 14.833f * k, 20.562f * k);
            g0.lineTo(22.625f * k, 7.438f * k);
            g0.cubicTo(23.347f * k, 6.231f * k, 23.312f * k, 4.762f * k, 22.513f * k, 3.576f * k);
            g0.close();
            c.drawPath(g0, gradientFiller(k));
        } else {
            Path g0 = new Path();
            g0.setFillType(Path.FillType.EVEN_ODD);
            g0.moveTo(13.973f * k, 20.046f * k);
            g0.lineTo(21.770f * k, 6.938f * k);
            g0.cubicTo(22.800f * k, 5.188f * k, 21.551f * k, 3.000f * k, 19.535f * k, 3.000f * k);
            g0.lineTo(4.466f * k, 3.000f * k);
            g0.cubicTo(2.138f * k, 3.000f * k, 0.983f * k, 5.825f * k, 2.645f * k, 7.456f * k);
            g0.lineTo(7.488f * k, 12.208f * k);
            g0.lineTo(9.211f * k, 19.329f * k);
            g0.cubicTo(9.750f * k, 21.595f * k, 12.782f * k, 22.050f * k, 13.973f * k, 20.046f * k);
            g0.close();
            Paint s0 = new Paint(Paint.ANTI_ALIAS_FLAG);
            s0.setColor(p.getColor());
            s0.setStyle(Paint.Style.STROKE);
            s0.setStrokeWidth(2.000f * k);
            s0.setStrokeCap(Paint.Cap.ROUND);
            s0.setStrokeJoin(Paint.Join.ROUND);
            c.drawPath(g0, s0);
            Path g1 = new Path();
            g1.setFillType(Path.FillType.EVEN_ODD);
            g1.moveTo(7.488f * k, 12.208f * k);
            g1.lineTo(15.515f * k, 7.641f * k);
            Paint s1 = new Paint(Paint.ANTI_ALIAS_FLAG);
            s1.setColor(p.getColor());
            s1.setStyle(Paint.Style.STROKE);
            s1.setStrokeWidth(2.000f * k);
            s1.setStrokeCap(Paint.Cap.ROUND);
            s1.setStrokeJoin(Paint.Join.ROUND);
            c.drawPath(g1, s1);
        }
    }

    /** instagram_search_outline_24（未选中）/ instagram_search_filled_24（选中）。 */
    public static void igSearch(Canvas c, Paint p, float k, boolean filled) {
        if (filled) {
            Path g0 = new Path();
            g0.setFillType(Path.FillType.EVEN_ODD);
            g0.moveTo(22.704f * k, 20.583f * k);
            g0.lineTo(18.188f * k, 16.062f * k);
            g0.cubicTo(19.312f * k, 14.500f * k, 20.000f * k, 12.580f * k, 20.000f * k, 10.500f * k);
            g0.cubicTo(20.000f * k, 5.263f * k, 15.738f * k, 1.000f * k, 10.500f * k, 1.000f * k);
            g0.cubicTo(5.262f * k, 1.000f * k, 1.000f * k, 5.263f * k, 1.000f * k, 10.500f * k);
            g0.cubicTo(1.000f * k, 15.739f * k, 5.262f * k, 20.000f * k, 10.500f * k, 20.000f * k);
            g0.cubicTo(12.580f * k, 20.000f * k, 14.500f * k, 19.312f * k, 16.062f * k, 18.188f * k);
            g0.lineTo(20.583f * k, 22.704f * k);
            g0.cubicTo(20.875f * k, 23.000f * k, 21.250f * k, 23.144f * k, 21.644f * k, 23.144f * k);
            g0.cubicTo(22.028f * k, 23.144f * k, 22.411f * k, 23.000f * k, 22.704f * k, 22.704f * k);
            g0.cubicTo(23.290f * k, 22.125f * k, 23.290f * k, 21.169f * k, 22.704f * k, 20.583f * k);
            g0.close();
            g0.moveTo(4.000f * k, 10.500f * k);
            g0.cubicTo(4.000f * k, 6.917f * k, 6.916f * k, 4.000f * k, 10.500f * k, 4.000f * k);
            g0.cubicTo(14.085f * k, 4.000f * k, 17.000f * k, 6.917f * k, 17.000f * k, 10.500f * k);
            g0.cubicTo(17.000f * k, 14.085f * k, 14.085f * k, 17.000f * k, 10.500f * k, 17.000f * k);
            g0.cubicTo(6.916f * k, 17.000f * k, 4.000f * k, 14.085f * k, 4.000f * k, 10.500f * k);
            g0.close();
            c.drawPath(g0, gradientFiller(k));
        } else {
            Path g0 = new Path();
            g0.setFillType(Path.FillType.EVEN_ODD);
            g0.moveTo(22.707f * k, 21.293f * k);
            g0.lineTo(17.875f * k, 16.468f * k);
            g0.cubicTo(19.204f * k, 14.835f * k, 20.000f * k, 12.760f * k, 20.000f * k, 10.500f * k);
            g0.cubicTo(20.000f * k, 5.263f * k, 15.738f * k, 1.000f * k, 10.500f * k, 1.000f * k);
            g0.cubicTo(5.262f * k, 1.000f * k, 1.000f * k, 5.263f * k, 1.000f * k, 10.500f * k);
            g0.cubicTo(1.000f * k, 15.739f * k, 5.262f * k, 20.000f * k, 10.500f * k, 20.000f * k);
            g0.cubicTo(12.760f * k, 20.000f * k, 14.836f * k, 19.205f * k, 16.468f * k, 17.875f * k);
            g0.lineTo(21.293f * k, 22.707f * k);
            g0.cubicTo(21.488f * k, 22.902f * k, 21.750f * k, 23.000f * k, 22.000f * k, 23.000f * k);
            g0.cubicTo(22.250f * k, 23.000f * k, 22.511f * k, 22.902f * k, 22.707f * k, 22.707f * k);
            g0.cubicTo(23.098f * k, 22.312f * k, 23.098f * k, 21.688f * k, 22.707f * k, 21.293f * k);
            g0.close();
            g0.moveTo(3.000f * k, 10.500f * k);
            g0.cubicTo(3.000f * k, 6.375f * k, 6.375f * k, 3.000f * k, 10.500f * k, 3.000f * k);
            g0.cubicTo(14.636f * k, 3.000f * k, 18.000f * k, 6.375f * k, 18.000f * k, 10.500f * k);
            g0.cubicTo(18.000f * k, 14.637f * k, 14.636f * k, 18.000f * k, 10.500f * k, 18.000f * k);
            g0.cubicTo(6.375f * k, 18.000f * k, 3.000f * k, 14.637f * k, 3.000f * k, 10.500f * k);
            g0.close();
            c.drawPath(g0, InstagramNativeGlyphs.filler(p));
        }
    }

    /** instagram_user_prism_outline_24（未选中）/ instagram_user_circle_pano_prism_filled_24（选中）。 */
    public static void igProfile(Canvas c, Paint p, float k, boolean filled) {
        if (filled) {
            Path g0 = new Path();
            g0.setFillType(Path.FillType.EVEN_ODD);
            g0.moveTo(12.000f * k, 0.500f * k);
            g0.cubicTo(5.649f * k, 0.500f * k, 0.500f * k, 5.649f * k, 0.500f * k, 12.000f * k);
            g0.cubicTo(0.500f * k, 18.351f * k, 5.649f * k, 23.500f * k, 12.000f * k, 23.500f * k);
            g0.cubicTo(18.351f * k, 23.500f * k, 23.500f * k, 18.351f * k, 23.500f * k, 12.000f * k);
            g0.cubicTo(23.500f * k, 5.649f * k, 18.351f * k, 0.500f * k, 12.000f * k, 0.500f * k);
            g0.close();
            g0.moveTo(12.000f * k, 5.750f * k);
            g0.cubicTo(14.062f * k, 5.750f * k, 15.750f * k, 7.438f * k, 15.750f * k, 9.500f * k);
            g0.cubicTo(15.750f * k, 11.562f * k, 14.062f * k, 13.250f * k, 12.000f * k, 13.250f * k);
            g0.cubicTo(9.938f * k, 13.250f * k, 8.250f * k, 11.562f * k, 8.250f * k, 9.500f * k);
            g0.cubicTo(8.250f * k, 7.438f * k, 9.938f * k, 5.750f * k, 12.000f * k, 5.750f * k);
            g0.close();
            g0.moveTo(12.000f * k, 20.500f * k);
            g0.cubicTo(9.701f * k, 20.500f * k, 7.625f * k, 19.579f * k, 6.084f * k, 18.091f * k);
            g0.cubicTo(7.549f * k, 16.478f * k, 9.655f * k, 15.457f * k, 12.000f * k, 15.457f * k);
            g0.cubicTo(14.345f * k, 15.457f * k, 16.451f * k, 16.478f * k, 17.916f * k, 18.091f * k);
            g0.cubicTo(16.375f * k, 19.579f * k, 14.299f * k, 20.500f * k, 12.000f * k, 20.500f * k);
            g0.close();
            c.drawPath(g0, gradientFiller(k));
        } else {
            Path g0 = new Path();
            g0.setFillType(Path.FillType.EVEN_ODD);
            g0.moveTo(15.500f * k, 6.500f * k);
            g0.cubicTo(15.500f * k, 4.562f * k, 13.938f * k, 3.000f * k, 12.000f * k, 3.000f * k);
            g0.cubicTo(10.062f * k, 3.000f * k, 8.500f * k, 4.562f * k, 8.500f * k, 6.500f * k);
            g0.cubicTo(8.500f * k, 8.438f * k, 10.062f * k, 10.000f * k, 12.000f * k, 10.000f * k);
            g0.cubicTo(13.938f * k, 10.000f * k, 15.500f * k, 8.438f * k, 15.500f * k, 6.500f * k);
            g0.close();
            g0.moveTo(17.500f * k, 6.500f * k);
            g0.cubicTo(17.500f * k, 9.538f * k, 15.038f * k, 12.000f * k, 12.000f * k, 12.000f * k);
            g0.cubicTo(8.963f * k, 12.000f * k, 6.500f * k, 9.538f * k, 6.500f * k, 6.500f * k);
            g0.cubicTo(6.500f * k, 3.463f * k, 8.963f * k, 1.000f * k, 12.000f * k, 1.000f * k);
            g0.cubicTo(15.038f * k, 1.000f * k, 17.500f * k, 3.463f * k, 17.500f * k, 6.500f * k);
            g0.close();
            c.drawPath(g0, InstagramNativeGlyphs.filler(p));
            Path g1 = new Path();
            g1.setFillType(Path.FillType.EVEN_ODD);
            g1.moveTo(12.000f * k, 13.500f * k);
            g1.cubicTo(15.955f * k, 13.500f * k, 19.465f * k, 15.375f * k, 21.552f * k, 18.270f * k);
            g1.cubicTo(22.562f * k, 19.676f * k, 21.771f * k, 21.522f * k, 20.188f * k, 21.960f * k);
            g1.cubicTo(18.486f * k, 22.438f * k, 15.673f * k, 23.000f * k, 12.000f * k, 23.000f * k);
            g1.cubicTo(8.330f * k, 23.000f * k, 5.511f * k, 22.438f * k, 3.798f * k, 21.954f * k);
            g1.cubicTo(2.212f * k, 21.514f * k, 1.438f * k, 19.659f * k, 2.438f * k, 18.268f * k);
            g1.cubicTo(4.535f * k, 15.375f * k, 8.044f * k, 13.500f * k, 12.000f * k, 13.500f * k);
            g1.close();
            g1.moveTo(12.000f * k, 15.500f * k);
            g1.cubicTo(8.688f * k, 15.500f * k, 5.777f * k, 17.075f * k, 4.062f * k, 19.438f * k);
            g1.cubicTo(4.000f * k, 19.545f * k, 3.984f * k, 19.658f * k, 4.024f * k, 19.763f * k);
            g1.cubicTo(4.062f * k, 19.875f * k, 4.160f * k, 19.979f * k, 4.332f * k, 20.028f * k);
            g1.cubicTo(5.898f * k, 20.462f * k, 8.537f * k, 21.000f * k, 12.000f * k, 21.000f * k);
            g1.cubicTo(15.467f * k, 21.000f * k, 18.098f * k, 20.464f * k, 19.656f * k, 20.032f * k);
            g1.cubicTo(19.836f * k, 19.982f * k, 19.938f * k, 19.875f * k, 19.977f * k, 19.763f * k);
            g1.cubicTo(20.016f * k, 19.660f * k, 20.000f * k, 19.548f * k, 19.938f * k, 19.438f * k);
            g1.cubicTo(18.223f * k, 17.076f * k, 15.312f * k, 15.500f * k, 12.000f * k, 15.500f * k);
            g1.close();
            c.drawPath(g1, InstagramNativeGlyphs.filler(p));
        }
    }

}
