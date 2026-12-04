package com.aurora.dock;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** 宿主注入成功后回报，设置页据此显示红 / 绿点。 */
public final class InjectedReceiver extends BroadcastReceiver {
    public static final String ACTION = "com.aurora.dock.INJECTED";

    @Override public void onReceive(Context context, Intent intent) {
        try {
            if (intent == null) return;
            String pkg = intent.getStringExtra("pkg");
            if (pkg == null) return;
            android.content.SharedPreferences p = context.getApplicationContext()
                    .getSharedPreferences(DockPrefs.NAME, Context.MODE_PRIVATE);
            p.edit()
                    .putBoolean("lsp_injected", true)
                    .putBoolean("hosts_injected", true)
                    .putBoolean("injected_" + Hosts.shortName(pkg).toLowerCase(), true)
                    .commit();
            // 顺手数一下现在已经注入过几个宿主：设置页右上角显示 "已注入 3/7"。
            int n = 0;
            String[] all = Hosts.all();
            for (int i = 0; i < all.length; i++) {
                if (p.getBoolean("injected_" + Hosts.shortName(all[i]).toLowerCase(), false)) n++;
            }
            p.edit().putInt("injected_count", n).commit();
        } catch (Throwable ignored) {
        }
    }

    static void report(Context host, String pkg) {
        try {
            Intent i = new Intent(ACTION);
            i.setPackage("com.aurora.dock");
            i.putExtra("pkg", pkg);
            host.sendBroadcast(i);
        } catch (Throwable ignored) {
        }
    }
}
