package com.aurora.dock;

import android.app.Activity;
import android.view.View;
import android.view.ViewGroup;

/**
 * 腾讯先锋的让位（0.1.141：照 0.1.69 原样搬）。
 *
 * 0.1.69 的通用 takeOverBand 对腾讯先锋走的是：
 *   1) 底栏是「竖排 LinearLayout 的儿子」→ 给底栏套负 topMargin，空间让给内容；
 *   2) 否则给内容兄弟套负 bottomMargin（pullContentUnder）；
 *   3) 都不成时至少补「底栏底边 → 屏底」那一条（pullStripUnder）；
 *   4) 每轮 navStripPerPage 再确认一次。
 * 0.1.73 把整条让位撤掉后，这家一次都没跑过 —— 底色就是这么回来的。
 */
final class TxfDock {

    private TxfDock() {}

    static void takeOverBand(Activity act, GlassDockController.Holder h) {
        if (h == null || h.bar == null) return;
        try {
            ViewGroup bar = h.bar;
            if (bar.getWidth() <= 0) return;
            // 0.1.148：清扫不再受 looksLikePureBar 限制 —— 它只用来决定「要不要让位」。
            // 之前先 judge 再清扫，判不过就直接 return，清扫一次都没跑（底色当然还在）。
            if (h.barOrigH <= 0) h.barOrigH = Math.max(1, bar.getHeight());

            boolean ok = false;
            if (GlassDockController.looksLikePureBar(bar)) {
            if (GlassDockController.parentIsVerticalLinear(bar)) {
                ok = GlassDockController.applyNegativeMargin(bar, h);
            }
            if (!ok) ok = GlassDockController.pullContentUnder(bar, h);
            }
            if (!ok) {
                View r0 = bar.getRootView();
                int rootH = r0 == null ? 0 : r0.getHeight();
                if (rootH > 0) GlassDockController.pullStripUnder(bar, h, rootH);
            }
            // 0.1.143（日志：内容只到 2581，屏高 2772，中间是 ConstraintLayout 的 ColorDrawable）：
            // 让位铺不动这一截 —— 直接把内容容器拉到屏底（小红书/闲鱼用的同一招）。
            GlassDockController.growContentToBottom(h);
            // 0.1.145：底色还在 —— 除了让位，每轮再把「底栏自身背景 + 下沿到屏底那一条」扫掉。
            try {
                if (bar.getBackground() != null) bar.setBackground(null);
                android.view.View root = bar.getRootView();
                if (root instanceof ViewGroup) {
                    android.graphics.Rect band = GlassDockController.windowRectOf(bar);
                    int sw = ((ViewGroup) root).getWidth();
                    int sh = ((ViewGroup) root).getHeight();
                    if (band.height() > 0 && sw > 0 && sh > 0) {
                        // 0.1.146：照 0.1.55 的三件套，整条带来一遍（当年腾讯先锋就是靠这套干净的）。
                        android.graphics.Rect expanded = new android.graphics.Rect(band);
                        expanded.bottom = sh;
                        GlassDockController.maskStripAncestors(h, expanded, sw, sh);
                        GlassDockController.nukeBottomStrip((ViewGroup) root, bar, h, sw, sh);
                        GlassDockController.sweepBand((ViewGroup) root, bar, expanded, h, sw);
                        GlassDockController.sweepBarGapStrip((ViewGroup) root, bar, h, band, sw, sh);
                        GlassDockController.clearBandBgsUnder((ViewGroup) root, bar, h, band, sw, sh);
                    }
                }
            } catch (Throwable ignored) {
            }
            GlassDockController.navStripPerPage(act, h);
            if (ok && !h.txfPulled) {
                h.txfPulled = true;
                Glass.log("Dock:腾讯先锋让位生效（照 0.1.69 的顺序）");
            }
        } catch (Throwable ignored) {
        }
    }
}
