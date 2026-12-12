package com.aurora.dock;

import android.app.Activity;
import android.view.View;

/**
 * 腾讯先锋的让位（0.1.137）。
 *
 * 底色 = 内容没铺到底栏下面。做法和 0.1.69 那版一致：把底栏外面那层内容容器
 * 套一个负的 bottomMargin，换页再铺一次；同一页只铺一次。
 *
 * 全部代码在这里，通用类只调用这一个入口。
 */
final class TxfDock {

    private TxfDock() {}

    static void takeOverBand(Activity act, GlassDockController.Holder h) {
        if (h == null || h.bar == null) return;
        try {
            // 0.1.138：照 0.1.69 的做法 —— 那一版对所有非 noContentPull 宿主每轮都铺一次，
            // 腾讯先锋就是靠这条去底色的。这里不再按页记账，直接每轮铺（幂等）。
            // 0.1.140（用户：照以前的代码）：0.1.69 的通用路径除了铺底，还会跑
            // navStripPerPage —— 补「底栏下沿 → 屏底」那一条。当时腾讯先锋就是靠这两步干净的。
            GlassDockController.navStripPerPage(act, h);
            boolean ok = GlassDockController.pullContentUnder(h.bar, h, true);
            if (ok && !h.txfPulled) {
                h.txfPulled = true;
                Glass.log("Dock:腾讯先锋内容铺到底栏下面（每轮确认，宿主写回就补）");
            } else if (!ok && !h.txfPulled) {
                // 铺不上就退一步：只摘底栏自身的背景 + 底栏带薄层（不动布局）。
                GlassDockController.txfFallbackSweep(h);
            }
        } catch (Throwable ignored) {
        }
    }

    /** 这一页的标识：选中格 + 内容根的尺寸。换页就换 key。 */
    private static Object pageKey(GlassDockController.Holder h) {
        try {
            View root = h.bar.getRootView();
            int w = root == null ? 0 : root.getWidth();
            int hh = root == null ? 0 : root.getHeight();
            return h.shownSelected + "@" + w + "x" + hh;
        } catch (Throwable t) {
            return "?";
        }
    }
}
