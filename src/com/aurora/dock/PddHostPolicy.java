package com.aurora.dock;

/**
 * 拼多多（0.1.113）。
 *
 * 这家的特点都在这里，别家一行不受影响：
 *  - RN 页，`content.draw()` 静默画不出 → 不用 painter，走位图背景；
 *  - 会反复重建内容层、把高度写回 → 让位每拍确认；
 *  - 一帧重画整页就闪 → painter 裁剪（若启用 painter）；
 *  - 任何背景清扫都会让它整块重绘 → 全部跳过；
 *  - 取景位移必须为 0（位移大于玻璃高度会把画面画空）。
 */
final class PddHostPolicy extends HostPolicy {

    @Override
    boolean isPdd() {
        return true;
    }

    @Override
    boolean videoTabByNameFirst() {
        // 这家切 tab 时会成批重建内容层，下标在转场那几帧读成上一格 —— 只能文字优先。
        return true;
    }

    @Override
    boolean popupSlot(int index) {
        // 第 3 格（下标 2）是「点我领券」，点了弹面板、不切 tab。
        return index == 2;
    }

    @Override
    boolean needsBackdropPump() {
        // 用 painter 就不需要位图采集；位图采集要重绘页面，那正是闪的来源。
        return false;
    }

    @Override
    boolean usesPainter() {
        // 0.1.118（用户：要背景 + 不闪）：回到 painter 实时画 ——
        // 位图那条要「把页面重绘进位图」，采一次就整页重绘一次，那就是闪。
        // painter 是硬件直接画，不重绘页面；配合下面正确坐标的裁剪，开销也只限玻璃那一块。
        return true;
    }

    @Override
    boolean clipPainter() {
        // 0.1.118：要裁，但**按玻璃自己的窗口矩形**裁（见 GlassDockController 里那一处）。
        // 以前写的是 clipRect(0,0,画布宽,画布高)，在窗口坐标下等于裁屏幕左上角 →
        // 玻璃区域全被裁掉 = 「没背景」。闪就是「没裁、每帧画整页」。
        return true;
    }

    @Override
    boolean paintMainContentFirst() {
        return true;
    }

    @Override
    boolean bitmapBackdrop() {
        return false;
    }

    @Override
    boolean insetEveryTick() {
        return true;
    }

    @Override
    boolean skipBandSweeps() {
        return true;
    }

    @Override
    boolean skipStripGuard() {
        return true;
    }

    @Override
    boolean skipNavStrip() {
        return true;
    }

    @Override
    boolean maskBarOnce() {
        return true;
    }
}
