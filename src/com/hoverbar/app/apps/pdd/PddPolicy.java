package com.hoverbar.app.apps.pdd;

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
public final class PddPolicy extends com.hoverbar.app.apps.pdd.PddHostPolicy {

    @Override
    public boolean videoTabByNameFirst() {
        // 这家切 tab 时会成批重建内容层，下标在转场那几帧读成上一格 —— 只能文字优先。
        return true;
    }

    @Override
    public boolean popupSlot(int index) {
        // 第 3 格（下标 2）是「点我领券」，点了弹面板、不切 tab。
        return index == 2;
    }

    @Override
    public boolean skipPainterOnPromo() {
        return true;
    }

    @Override
    public boolean usesRenderNode() {
        // 0.1.135：这套只服务特殊页，其它页走闲鱼的直接绘制。
        return false;
    }

    @Override
    public boolean needsBackdropPump() {
        // 只在多多视频 / 点我领券两页泵采样（同款采样模糊，用户点名）：
        // 视频页采样器抓真视频帧、领券页位图兜底（painter 在那页跳过）。
        // 其它页仍不泵，RN 画树闪的问题不带回来。判据在 PddDock 每拍刷新。
        return PddDock.samplingPage();
    }

    @Override
    public int backdropPumpEveryTicks() {
        // 采样页走自驱 40ms 快泵（fastBackdropPump），tick 泵只是兜底；
        // 旧值 10 拍≈2 秒是采样延迟的一部分，改每拍（pump 自带 40ms 节流）。
        return 1;
    }

    @Override
    public boolean usesPainter() {
        // 0.1.131 修：0.1.129 关掉后忘了打开，RenderNode 那套根本没跑（日志 画=0）。
        return true;
    }

    @Override
    public boolean clipPainter() {
        return false;
    }

    @Override
    public boolean paintMainContentFirst() {
        // 特殊页与普通页都画主内容容器（和参照实现一致）。
        return true;
    }

    @Override
    public boolean bitmapBackdrop() {
        return false;
    }

    @Override
    public boolean insetInPreDraw() {
        // 0.1.130：按用户要求回到 0.1.105 的速度（每帧绘制前确认）。
        return true;
    }

    @Override
    public boolean insetEveryTick() {
        return true;
    }

    @Override
    public boolean skipBandSweeps() {
        return true;
    }

    @Override
    public boolean skipStripGuard() {
        return true;
    }

    @Override
    public boolean skipNavStrip() {
        return true;
    }

    @Override
    public boolean maskBarOnce() {
        return false;
    }
}
