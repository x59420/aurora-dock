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
            Object key = pageKey(h);
            boolean newPage = key != h.txfPageKey;
            if (newPage) {
                h.txfPageKey = key;
                h.txfPulled = false;
            }
            if (h.txfPulled) return;
            if (GlassDockController.pullContentUnder(h.bar, h, true)) {
                h.txfPulled = true;
                Glass.log("Dock:腾讯先锋这一页铺一次底（内容铺到底栏下面）");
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
