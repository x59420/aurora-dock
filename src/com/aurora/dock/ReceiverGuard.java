package com.aurora.dock;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;

/**
 * 广播来源校验。
 *
 * LogReceiver 是 exported=true：发广播的是宿主进程（微信 / QQ / 抖音…），
 * 它们的 uid 与我们不同，所以「校验发送方是不是我们自己」这条路走不通
 * —— 我们的广播本来就来自别人。
 *
 * 能做的、也是唯一有意义的一条：只接受 14 个宿主 App 发来的广播。
 * 包名唯一，第三方应用无法伪装成 com.tencent.mm，足以挡掉「任意 App 灌日志」。
 *
 * 拿不到 uid（少数机型 / 老框架返回 -1）时放行 —— 宁可放过，
 * 不做「因为拿不到证据就判定有罪」的误伤。
 */
final class ReceiverGuard {

    private ReceiverGuard() {
    }

    /** @return true = 放行（来源是已知宿主，或拿不到 uid 无法判定） */
    static boolean fromHost(Context ctx, Intent intent) {
        if (ctx == null || intent == null) return false;
        int uid;
        try {
            uid = intent.getSendingUid();
        } catch (Throwable t) {
            return true;
        }
        if (uid < 0) return true;
        try {
            PackageManager pm = ctx.getPackageManager();
            String[] pkgs = pm.getPackagesForUid(uid);
            if (pkgs == null || pkgs.length == 0) return false;
            for (String p : pkgs) {
                if (Hosts.isHost(p)) return true;
            }
            return false;
        } catch (Throwable t) {
            return true;
        }
    }
}
