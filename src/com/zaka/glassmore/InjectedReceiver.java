package com.zaka.glassmore;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** 宿主注入成功后回报，设置页据此显示红 / 绿点。 */
public final class InjectedReceiver extends BroadcastReceiver {
    public static final String ACTION = "com.zaka.glassmore.INJECTED";

    @Override public void onReceive(Context context, Intent intent) {
        try {
            if (intent == null) return;
            String pkg = intent.getStringExtra("pkg");
            if (pkg == null) return;
            android.content.SharedPreferences.Editor e = context.getApplicationContext()
                    .getSharedPreferences(DockPrefs.NAME, Context.MODE_PRIVATE).edit()
                    .putBoolean("lsp_injected", true)
                    .putBoolean("hosts_injected", true)
                    .putBoolean("injected_" + Hosts.shortName(pkg).toLowerCase(), true);
            e.commit();
        } catch (Throwable ignored) {
        }
    }

    static void report(Context host, String pkg) {
        try {
            Intent i = new Intent(ACTION);
            i.setPackage("com.zaka.glassmore");
            i.putExtra("pkg", pkg);
            host.sendBroadcast(i);
        } catch (Throwable ignored) {
        }
    }
}
