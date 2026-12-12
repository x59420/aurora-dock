package com.aurora.dock;

/**
 * 单家宿主的策略基类（0.1.113）。
 *
 * 目的：通用路径（GlassDockController）**不再出现任何「如果是某家 App 就…」**。
 * 每家自己的差异都写在自己的 policy 里，通用代码只问策略。
 *
 * 默认实现就是「通用宿主」的行为；某家要不一样，继承它并覆盖对应方法，
 * 然后在 {@link HostPolicies} 里登记。加一家 = 新增一个类 + 一行登记，
 * 不会碰到任何别家的代码。
 */
abstract class HostPolicy {

    /** 这一份策略是不是属于拼多多（少数地方仍需要按身份区分）。 */
    boolean isPdd() {
        return false;
    }

    /** 用不用 painter 实时把内容画进玻璃层。 */
    boolean usesPainter() {
        return true;
    }

    /** painter 里要不要先把画布裁到玻璃自身矩形。 */
    boolean clipPainter() {
        return false;
    }

    /** painter 的画源是否优先用主内容容器。 */
    boolean paintMainContentFirst() {
        return false;
    }

    /** 背景采集是否走位图（setActive + pump）。 */
    boolean bitmapBackdrop() {
        return false;
    }

    /** 内容让位是否在绘制前（每帧）确认 —— 0.1.105 那种速度。 */
    boolean insetInPreDraw() {
        return false;
    }

    /** 内容让位是否每拍确认（宿主会写回的情况下要）。 */
    boolean insetEveryTick() {
        return false;
    }

    /** 是否整条跳过底栏带的背景清扫。 */
    boolean skipBandSweeps() {
        return false;
    }

    /** 是否跳过逐帧薄层守卫。 */
    boolean skipStripGuard() {
        return false;
    }

    /** 是否跳过系统导航栏那一条的补给。 */
    boolean skipNavStrip() {
        return false;
    }

    /** 底栏 alpha 是否只压一次。 */
    boolean maskBarOnce() {
        return false;
    }

    /** 视频格判据是否「文字优先」（有名字就只认名字，不再退回下标）。 */
    boolean videoTabByNameFirst() {
        return false;
    }

    /** 这一格是不是「弹出型」的中间按钮（点了不切 tab，弹面板）。 */
    boolean popupSlot(int index) {
        return false;
    }

    /** 这家是否走自己的让位实现（写在各自的 XxxDock 里）。 */
    boolean usesOwnTakeOver() {
        return false;
    }

    /** 「错过等一年」这类页是否直接不画内容（那页一画就闪）。 */
    boolean skipPainterOnPromo() {
        return false;
    }

    /** painter 是否用 RenderNode 缓存（内容变了才重录）。 */
    boolean usesRenderNode() {
        return false;
    }

    /** 位图采集的间隔（tick 数）。1 = 每拍。 */
    int backdropPumpEveryTicks() {
        return 1;
    }

    /** 要不要驱动位图采集（pump）。用 painter 的宿主不需要。 */
    boolean needsBackdropPump() {
        return true;
    }

    /** 玻璃取景位移（px）。 */
    int painterShift() {
        return 0;
    }
}
