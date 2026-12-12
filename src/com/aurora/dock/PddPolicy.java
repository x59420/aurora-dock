package com.aurora.dock;

/**
 * 拼多多专用策略（0.1.112）。
 *
 * 为什么单独一个文件：这家的问题（RN 页、会重建内容层、会把高度写回去、content.draw 静默失败）
 * 以前是零散地塞在通用路径里的「如果是拼多多就…」。结果每一次改都在动所有通用宿主的公共代码 ——
 * 0.1.98 那句全局 clipRect 就是这么把「所有 App 都取不到背景」搞出来的。
 *
 * 现在规则很简单：**通用路径里不再出现拼多多的特殊分支**，只在决策点问这个类；
 * 这家以后出什么问题，都改这里，别家一行不受影响。
 */
final class PddPolicy {

    private PddPolicy() {}

    static boolean is(String pkg) {
        return Hosts.PDD.equals(pkg);
    }

    /** 用不用 painter 实时画：拼多多不用（content.draw 在这家静默失败，走位图背景）。 */
    static boolean usesPainter(String pkg) {
        return !is(pkg);
    }

    /** painter 里要不要先把画布裁到玻璃自身矩形（这家要，用于止住整页重画）。 */
    static boolean clipPainter(String pkg) {
        return is(pkg);
    }

    /** painter 的画源优先用主内容容器（参照实现 resolveBackdropScene = mainContent）。 */
    static boolean paintMainContentFirst(String pkg) {
        return is(pkg);
    }

    /** 背景采集：这家走位图（setActive + pump）。 */
    static boolean bitmapBackdrop(String pkg) {
        return is(pkg);
    }

    /** 让位（主内容铺到底栏下面）：这家每拍确认，宿主写回就补。 */
    static boolean insetEveryTick(String pkg) {
        return is(pkg);
    }

    /** 底栏这一带的背景清扫全部跳过（这家一步都不扫）。 */
    static boolean skipBandSweeps(String pkg) {
        return is(pkg);
    }

    /** 逐帧薄层守卫跳过。 */
    static boolean skipStripGuard(String pkg) {
        return is(pkg);
    }

    /** 系统导航栏那一条的补给跳过。 */
    static boolean skipNavStrip(String pkg) {
        return is(pkg);
    }

    /** 底栏 alpha 只压一次，之后不再每帧碰它。 */
    static boolean maskBarOnce(String pkg) {
        return is(pkg);
    }

    /** 取景位移：这家 0（位移超过玻璃高度会把画面画空）。 */
    static int painterShift(String pkg) {
        return 0;
    }
}
