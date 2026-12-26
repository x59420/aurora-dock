package com.hoverbar.app;

import android.graphics.Bitmap;
import android.graphics.Rect;
import android.view.View;

import java.util.function.Consumer;

/**
 * Dock 玻璃层的最小接口。
 *
 * 两个实现：
 *   - {@link IsoDock}      Kyant LiquidBottomTabs Compose 渲染器（完整效果，默认走这条）
 *   - {@link FallbackDock} 纯 Java Canvas 版本（Compse 在宿主进程里起不来时的兜底）
 *
 * 控制器只认这个接口，所以"渲染器挂了"不会变成"整个模块没反应"。
 */
public interface DockLayer {

    public View view();

    void setGeometry(Rect region, Rect tabs, Rect plus);

    /**
     * 扇形模式（只抖音）：收起态是 anchor 那一颗球，open = 五个控件沿弧线散开。
     * 关掉时回到一排胶囊，其它宿主完全不受影响。
     */
    void setFan(boolean enabled, Rect anchor, boolean open);

    /** 这一层认不认识扇形。兜底渲染器不认识 —— 那边要退回原来那一排。 */
    boolean supportsFan();


    void setBackdrop(Bitmap bitmap);

    /** 带真视频帧的合成图：渲染层优先画它（painter 画不进视频面，只会黑块），
     *  玻璃对它照常模糊。普通位图走 setBackdrop，painter 实时路不变。 */
    default void setBackdrop(Bitmap bitmap, boolean videoComposite) {
        setBackdrop(bitmap);
    }

    void clearBackdrop();

    /** 视频页停采：连 painter 实时采样一起停，玻璃只留自身半透明材质。
     *  只清位图不够 —— painter 还会把视频面画成一块黑，浅色表面压上去就是灰板。 */
    default void setBackdropSuppressed(boolean suppressed) {
    }

    /** 采样保活（只声明的宿主开，YouTube Shorts）：painter 抛错后
     *  短间隔重试并继续触发重录，不让直透无模糊钉住。默认关。 */
    default void setBackdropKeepAlive(boolean keepAlive) {
    }

    void setAppearance(boolean hideBackground, int themeMode);

    void setTabs(String[] labels, Bitmap[] icons, int selected);

    /** 只同步选中格，不重推文字/图标列表（低刷新四家用，避免整条重组抢拖动）。 */
    default void setSelectedOnly(int selected) {
    }

    /**
     * 高亮（选中 / 拖动跟随）那一格的原生**实心**图标，以及是否要保留原色。
     *
     * 高亮格＝实心版（着色），其余格＝线性版。两套都由 HostIcons 按宿主原生形状画，
     * 这里只负责按当前高亮换着画。fills 可以是 null，那就退回 icons 那一份。
     */
    default void setTabFills(Bitmap[] fills, boolean[] keepColor) {
    }

    /** 未选中图标保留官方原色（多层填充原图 tint 会压成单色剪影）。 */
    default void setTabKeepLineColors(boolean[] keepLine) {
    }

    /** 末格头像标记：头像两态都保留原色（不 tint），选中时加描边环。 */
    default void setTabAvatars(boolean[] avatars) {
    }

    /** 「＋」的外观：color=0 保持默认；inlineIndex=-1 表示独立悬浮按钮，>=0 表示画在 tabs 这一格。 */
    void setPlus(int color, int inlineIndex);

    /** 每格角标编码：0 不画、-1 纯红点、-2 文字、-3 图片、1~99 数字、100 = 99+。 */
    void setBadges(int[] counts);

    /** 文字角标原文（与 setBadges 同格对齐，-2 的格取这里照画）；默认不画。 */
    default void setBadgeTexts(String[] texts) {
    }

    /** 图片角标位图（原生 Drawable 的复制，与 setBadges 同格对齐，-3 的格画它）；默认不画。 */
    default void setBadgeImages(Bitmap[] images) {
    }

    /** 独立那颗「＋」画成相机图标（0.1.48，抖音）；默认什么都不做。 */
    default void setPlusCamera(boolean on) {
    }

    /**
     * 中间那一格固定画「圆角方块 + ＋」（小红书，0.1.54）。
     * 默认什么都不做 —— 兜底渲染器本来就只画方块 + ＋。
     */
    default void setPlusSquare(boolean on) {
    }

    /** 中间「＋」是宽形原色图标（抖音），不裁圆。默认什么都不做。 */
    default void setPlusWide(boolean on) {
    }

    /** 每格图标尺寸 dp：恒 24，仅中间格例外（闲鱼 60 / 抖音宽形＋）传规格值，
     *  <=0 的格渲染层按 24 画。 */
    default void setIconSizes(float[] sizesDp) {
    }

    /** 标签字号 sp（全宿主恒 12）。 */
    default void setLabelTextSizeSp(float sizeSp) {
    }

    /** 选中（实心）标签指定色；0=跟实心图标主色。仅声明的宿主推非零值。 */
    default void setSelectedLabelColor(int color) {
    }

    /** 未选中标签指定色（宿主原生文字色实测）；0=跟图标主色。仅声明的宿主推。 */
    default void setUnselectedLabelColor(int color) {
    }

    /** 选中胶囊表面色透明度；默认 0.1，调低让图标原色透出来。仅声明的宿主推。 */
    default void setCapsuleSurfaceAlpha(float alpha) {
    }

    /** 选中标签渐变色标（左下→右上）；null/空=不用。仅 Instagram 推官方图标渐变。 */
    default void setSelectedLabelGradient(int[] colors) {
    }

    /** 选中时图标缩放回弹（陌陌原生 SVGA 选中动画）。 */
    default void setIconBounce(boolean on) {
    }

    /** 视频流收起：整条 Dock 收成左下角一颗圆按钮（只留选中格图标），
     *  触摸区域随圆缩小、其余穿透回页面控件。兜底渲染器不实现。 */
    default void setFeedCollapsed(boolean collapsed) {
    }



    /** 右侧竖玻璃条：rect/itemRects 为覆盖层坐标，items 为控件位图；
     *  rect 为空 = 不画。兜底渲染器不实现。 */
    default void setSideRail(Rect rect, Rect[] itemRects, Bitmap[] items) {
    }

    /** 竖玻璃条自己的背景采样帧（rect 为采样区覆盖层坐标，含四周 pad）。
     *  与 Dock 条带分开采：两块拼成一个大矩形会把整幅采样拉变形、帧还变慢，
     *  玻璃就只剩清晰透出不模糊。bitmap 为 null = 清掉。 */
    default void setSideRailBackdrop(Bitmap bitmap, Rect rect, boolean videoComposite) {
    }


    /** 拖动状态回调：控制器据此在拖动中不刷新格子，避免重组打断手势。 */
    default void setOnDraggingChanged(Consumer<Boolean> listener) {
    }

    boolean isBroken();

    boolean hasDrawn();

    void dispose();
}
