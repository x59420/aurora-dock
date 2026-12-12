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
    boolean usesPainter() {
        // 0.1.116（用户：又闪了，哪个改动引起的）：是 0.1.115 去掉裁剪引起的 ——
        // 说明「裁剪」确实是止闪的那一刀；但 0.1.114 带着裁剪时画面又是空的，
        // 所以 painter 这条路在这家上两头不讨好。
        // 回到用户实测过「有背景、不闪」的位图路径（0.1.110~0.1.113 就是这个配置）。
        return false;
    }

    @Override
    boolean clipPainter() {
        // 不用 painter，这一项无关。
        return false;
    }

    @Override
    boolean paintMainContentFirst() {
        return true;
    }

    @Override
    boolean bitmapBackdrop() {
        return true;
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
