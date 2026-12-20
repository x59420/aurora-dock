package com.hoverbar.app;

import android.content.BroadcastReceiver;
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
 * 发送方 uid 从 BroadcastReceiver 上取：Android 14 起才有这类方法
 * （getSentFromUid / getSendingUid，不同版本命名不一致），所以走反射探测，
 * 任何一个版本都不会在编译期或运行期报错。拿不到就放行 —— 宁可放过，
 * 也不误伤正常上报。
 */
final class ReceiverGuard {

    private ReceiverGuard() {
    }

    /** @return true = 放行（来源是已知宿主，或拿不到 uid 无法判定） */
    static boolean fromHost(Context ctx, BroadcastReceiver receiver, Intent intent) {
        if (ctx == null || intent == null) return false;
        int uid = sendingUid(receiver);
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

    /** 取广播发送方的 uid；该平台版本上不存在对应方法时返回 -1。 */
    private static int sendingUid(BroadcastReceiver receiver) {
        if (receiver == null) return -1;
        String[] names = { "getSentFromUid", "getSendingUid" };
        for (int i = 0; i < names.length; i++) {
            try {
                java.lang.reflect.Method m = BroadcastReceiver.class.getMethod(names[i]);
                Object v = m.invoke(receiver);
                if (v instanceof Integer) return (Integer) v;
            } catch (Throwable ignored) {
                // 这一版系统没有这个方法，换下一个
            }
        }
        return -1;
    }
}
