package com.hoverbar.app.apps.pdd;

import android.app.Activity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;

import com.hoverbar.app.Glass;


/**
 * 拼多多 的页面规则（0.2.0：从 LiquidTabHosts 拆出来的一家一份）。
 *
 * 只跟这一家的页面结构有关：底色留在哪一层、宿主把底栏高度当成什么占位、
 * 哪一页该把内容铺到屏底。玻璃怎么画、dock 长什么样、手势和点击转发都不在这里。
 * 改这家只动这个文件。
 */
public final class PddChrome {

    private PddChrome() {}

    // ------------------------------------------------------------------ ① 拼多多

    /**
     * 拼多多的底栏（PddTabView）外面是 MainFrameContainerView：
     * 底栏正上方有一条 1~2dp 的整宽 View，那是分隔线，也是「那条色带」的一部分 → 压掉。
     * 内容布局一个像素都不动（改高度/边距会让拼多多每页重排闪烁），
     * 只做压原生 chrome + 压分隔线（按钮一律留在原生位置，模块不动宿主控件）。
     */
    public static void apply(Activity act, ViewGroup bar, int origBarH) {
        if (!bar.getClass().getName().endsWith(".PddTabView")) return;
        ViewParent pp = bar.getParent();
        if (!(pp instanceof ViewGroup)) return;
        ViewGroup frame = (ViewGroup) pp;
        if (!frame.getClass().getName().endsWith(".MainFrameContainerView")) return;

        suppressPddChrome(frame, bar);

        // 多多视频保留原生：底栏分隔线也不压（底色不去）。
        if (PddDock.videoPage()) {
            return;
        }
        float d = act.getResources().getDisplayMetrics().density;
        int dividerMax = Math.max(1, (int) (2f * d));
        int fullW = (int) (frame.getWidth() * 0.95f);
        for (int i = 0; i < frame.getChildCount(); i++) {
            View sib = frame.getChildAt(i);
            if (sib == null || sib == bar) continue;
            if (sib.getWidth() <= 0 || sib.getWidth() < fullW) continue;
            // 分隔线：裸 View、1~2dp、正好在底栏上沿那一段 → 直接压掉（只压这一层，不碰内容）。
            if (sib.getClass() == View.class
                    && sib.getHeight() >= 1 && sib.getHeight() <= dividerMax
                    && sib.getTop() >= bar.getTop() - sib.getHeight()
                    && sib.getTop() <= bar.getBottom()) {
                if (sib.getAlpha() != 0f) sib.setAlpha(0f);
            }
        }

    }

    /**
     * 拼多多底栏外壳压制（0.1.79）。
     *
     * 照 LiquidTab `PddNavigationState.suppressNativeChrome`：`PddTabView` 整棵 alpha 归零、
     * background / backgroundTintList / foreground 全摘；它外面那层 `MainFrameContainerView`
     * 和再上一层（宿主画「底栏这一条底色」的位置）的背景一起摘掉。
     *
     * 只摘像素（alpha / 背景），不动子 View、不动布局 —— 图标和点击都还是原生的。
     * 每一步只在第一次真正改动时打一条日志，下次看 log 就知道底色到底住在哪一层。
     */
    /** 0.1.85：外壳背景只说明一次，不再反复摘。 */
    private static boolean PDD_SHELL_STRIPPED = false;

    private static void suppressPddChrome(ViewGroup frame, ViewGroup bar) {
        try {
            if (bar.getAlpha() != 0f) {
                bar.setAlpha(0f);
                Glass.log("Dock:拼多多底栏 alpha 归零 " + bar.getClass().getSimpleName());
            }
            if (bar.getBackground() != null) {
                bar.setBackground(null);
                Glass.log("Dock:拼多多底栏背景已摘 " + bar.getClass().getSimpleName());
            }
            try {
                if (bar.getBackgroundTintList() != null) bar.setBackgroundTintList(null);
            } catch (Throwable ignored) {
            }
            try {
                if (bar.getForeground() != null) bar.setForeground(null);
            } catch (Throwable ignored) {
            }
            // 0.1.85（日志：`拼多多底栏外壳背景已摘 MainFrameContainerView` 每 1~3 秒重来一次）：
            // 外壳那两层不再动。
            //
            // 它是整页的大容器，宿主每隔一两秒就把自己的背景（#ff1a1a1a）写回来一次；
            // 我们一摘，这一层就 invalidate，整页跟着重绘 —— 用户看到的就是「一直在闪」，
            // 而且摘掉之后露出来的是页面白底，「底色」还会随宿主写回 / 我们摘掉来回变。
            // 这两层在玻璃背后，留着它反而是稳定的深色；压住底栏自己（alpha / 背景）就够了。
            if (!PDD_SHELL_STRIPPED) {
                PDD_SHELL_STRIPPED = true;
                Glass.log("Dock:拼多多外壳背景不再摘（改为保留，避免整页重绘）");
            }
        } catch (Throwable ignored) {
        }
}
}
