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
        // 0.1.114（用户：为什么不能像闲鱼那样透明）：闲鱼是实时画内容（painter），
        // 拼多多被我改成位图背景之后就是死的。这里改回 painter —— 但画的是 mainContent
        // （参照实现 resolveBackdropScene = mainContent），content 在这家会画空。
        return true;
    }

    @Override
    boolean clipPainter() {
        // 0.1.115（用户：怎么还是获取不到背景，和闲鱼还有什么差别）：
        // 差别只剩这一条 —— 闲鱼不裁剪，拼多多被我额外裁了一次。
        // 裁剪的坐标系如果对不上，整块画面就被裁掉，表现就是「有 painter、没背景」。
        // 先和闲鱼完全一致：不裁剪。闪如果回来，再单独用正确的矩形去裁。
        return false;
    }

    @Override
    boolean paintMainContentFirst() {
        return true;
    }

    @Override
    boolean bitmapBackdrop() {
        // 走 painter 就不需要位图采集了。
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
