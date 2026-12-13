package com.aurora.dock.apps;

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
public abstract class HostPolicy {

    /** 通用宿主那一套（平台层默认用它）。 */
    public static final HostPolicy GENERIC_POLICY = new HostPolicy() { };

    /** 这一份策略是不是属于拼多多（少数地方仍需要按身份区分）。 */
    public boolean isPdd() {
        return false;
    }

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

    /** 玻璃取景位移（px）。 */
    public int painterShift() {
        return 0;
    }
}
