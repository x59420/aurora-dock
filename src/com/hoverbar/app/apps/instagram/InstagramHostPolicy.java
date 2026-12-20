package com.hoverbar.app.apps.instagram;
// 平台层拆分回归分类（2026-12-17 用户定）：HostPolicy 的Instagram自家一份，只服务本家；liquid 纯显示件不动。

/**
 * 单家宿主的策略基类（0.1.113）。
 *
 * 目的：平台控制器**不再出现任何「如果是某家 App 就…」**。
 * 每家自己的差异都写在自己的 policy 里，平台只问策略。
 *
 * 基类默认值是各家共用的机制默认（不是某一家宿主）；哪家要不一样，
 * 在自己分类里继承它并覆盖对应方法（拼多多 PddPolicy），Adapter 返回
 * 自家实例。每家 Adapter 各持一份 policy 实例，不再有共用的单例。
 */
public abstract class InstagramHostPolicy {

    /** 用不用 painter 实时把内容画进玻璃层。 */
    public boolean usesPainter() {
        return true;
    }

    /** painter 里要不要先把画布裁到玻璃自身矩形。 */
    public boolean clipPainter() {
        return false;
    }

    /** painter 的画源是否优先用主内容容器。 */
    public boolean paintMainContentFirst() {
        return false;
    }

    /** 背景采集是否走位图（setActive + pump）。 */
    public boolean bitmapBackdrop() {
        return false;
    }

    /** 内容让位是否在绘制前（每帧）确认 —— 0.1.105 那种速度。 */
    public boolean insetInPreDraw() {
        return false;
    }

    /** 内容让位是否每拍确认（宿主会写回的情况下要）。 */
    public boolean insetEveryTick() {
        return false;
    }

    /** 是否整条跳过底栏带的背景清扫。 */
    public boolean skipBandSweeps() {
        return false;
    }

    /** 是否跳过逐帧薄层守卫。 */
    public boolean skipStripGuard() {
        return false;
    }

    /** 是否跳过系统导航栏那一条的补给。 */
    public boolean skipNavStrip() {
        return false;
    }

    /** 底栏 alpha 是否只压一次。 */
    public boolean maskBarOnce() {
        return false;
    }

    /** 视频格判据是否「文字优先」（有名字就只认名字，不再退回下标）。 */
    public boolean videoTabByNameFirst() {
        return false;
    }

    /** 这一格是不是「弹出型」的中间按钮（点了不切 tab，弹面板）。 */
    public boolean popupSlot(int index) {
        return false;
    }

    /** 「错过等一年」这类页是否直接不画内容（那页一画就闪）。 */
    public boolean skipPainterOnPromo() {
        return false;
    }

    /** painter 是否用 RenderNode 缓存（内容变了才重录）。 */
    public boolean usesRenderNode() {
        return false;
    }

    /** 位图采集的间隔（tick 数）。1 = 每拍。 */
    public int backdropPumpEveryTicks() {
        return 1;
    }

    /** 要不要驱动位图采集（pump）。用 painter 的宿主不需要。 */
    public boolean needsBackdropPump() {
        return true;
    }

}
