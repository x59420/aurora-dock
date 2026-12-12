package com.aurora.dock;

/**
 * 腾讯先锋（com.tencent.gamereva）。
 *
 * 这家只有一件事：**底栏让位**。0.1.73 把整条让位撤掉之后，它的底色就回来了
 * （它不在 legacyLayout 名单里，所以那之后一次都没铺过）。
 * 现在让位单独写在 {@link TxfDock}，开关放这里，通用路径只问策略。
 */
final class TxfHostPolicy extends HostPolicy {

    @Override
    boolean usesOwnTakeOver() {
        return true;
    }
}
