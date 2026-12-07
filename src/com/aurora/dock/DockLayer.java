package com.aurora.dock;

import android.graphics.Bitmap;
import android.graphics.Rect;
import android.view.View;

/**
 * Dock 玻璃层的最小接口。
 *
 * 两个实现：
 *   - {@link IsoDock}      KernelSU 那套 Compose + Miuix 渲染器（完整效果，默认走这条）
 *   - {@link FallbackDock} 纯 Java Canvas 版本（Compse 在宿主进程里起不来时的兜底）
 *
 * 控制器只认这个接口，所以"渲染器挂了"不会变成"整个模块没反应"。
 */
interface DockLayer {

    View view();

    void setGeometry(Rect region, Rect tabs, Rect plus);

    /**
     * 扇形模式（只抖音）：收起态是 anchor 那一颗球，open = 五个控件沿弧线散开。
     * 关掉时回到一排胶囊，其它宿主完全不受影响。
     */
    void setFan(boolean enabled, Rect anchor, boolean open);

    /** 这一层认不认识扇形。兜底渲染器不认识 —— 那边要退回原来那一排。 */
    boolean supportsFan();

    /** 图标 / 文字颜色（0 = 跟随玻璃内容色）。微信要原生绿 0xFF07C160。 */
    void setAccent(int color);

    void setBackdrop(Bitmap bitmap);

    void clearBackdrop();

    void setAppearance(int alphaPercent, boolean hideBackground, int themeMode);

    void setTabs(String[] labels, Bitmap[] icons, int selected);

    /**
     * 高亮（选中 / 拖动跟随）那一格的原生**实心**图标，以及是否要保留原色。
     *
     * 用户要的观感只有一条：高亮格＝原生实心（着色），其余格＝原生线性。
     * 图标两套都由 {@link NativeIcons} 从宿主那一格里取，这里只负责换着画。
     * fills 可以是 null（这一家确实没有实心版），那就退回 icons 那一份。
     */
    default void setTabFills(Bitmap[] fills, boolean[] keepColor) {
    }

    /** 「＋」的外观：color=0 保持默认；inlineIndex=-1 表示独立悬浮按钮，>=0 表示画在 tabs 这一格。 */
    void setPlus(int color, int inlineIndex);

    /** 每格的角标数（0 = 不画）。 */
    void setBadges(int[] counts);

    boolean isBroken();

    boolean hasDrawn();

    void dispose();
}
