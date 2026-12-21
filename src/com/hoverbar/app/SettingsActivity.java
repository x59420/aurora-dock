package com.hoverbar.app;

import android.app.Activity;
import androidx.activity.ComponentActivity;
import android.content.ComponentName;
import android.content.pm.PackageManager;
import android.content.Intent;
import android.os.Bundle;

/**
 * 设置页入口。
 *
 * 界面本身在 SettingsHost + GlassDockMiuixSettings（Compose，
 * Miuix 风格、状态栏/导航栏透明）。这个类只负责把 Compose 挂上去。
 *
 * 入口有两个：
 *   桌面 / LSPosed 里的 HoverBar 图标（本 Activity 的 LAUNCHER 入口）。
 * 宿主应用里不再有任何设置入口。
 */
public final class SettingsActivity extends ComponentActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // 隐藏桌面图标设置已删除：把旧版可能关掉的桌面入口恢复回来。
        try {
            getPackageManager().setComponentEnabledSetting(
                    new ComponentName(getPackageName(), "com.hoverbar.app.Launcher"),
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                    PackageManager.DONT_KILL_APP);
        } catch (Throwable ignored) {
        }
        // 配置走框架远程仓库、状态卡问框架运行目标：进设置页先连上服务。
        try {
            Status.bind(this);
        } catch (Throwable ignored) {
        }
        try {
            SettingsHost.attach(this, Glass.ver(this));
        } catch (Throwable t) {
            android.widget.TextView tv = new android.widget.TextView(this);
            tv.setText("界面初始化失败：" + t);
            tv.setPadding(48, 48, 48, 48);
            setContentView(tv);
        }
    }

    /** 从微信进程里拉起设置页。 */
    static boolean open(Activity host) {
        try {
            Intent intent = new Intent();
            intent.setClassName(Glass.PKG, Glass.PKG + ".SettingsActivity");
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            host.startActivity(intent);
            return true;
        } catch (Throwable t) {
            Glass.warn("拉起设置页失败: " + t);
            return false;
        }
    }
}
