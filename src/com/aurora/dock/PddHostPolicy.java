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
    boolean usesRenderNode() {
        // 每帧重放视图树 = 整页重绘 = 闪。改成「内容变了才重新录一遍，平时只画缓存」。
        return true;
    }

    @Override
    boolean needsBackdropPump() {
        return false;
    }

    @Override
    boolean usesPainter() {
        // 0.1.124：用 painter，但画的是「缓存的 RenderNode」，不再每帧重放视图树。
        return true;
    }

    @Override
    boolean clipPainter() {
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
        return false;
    }
}
