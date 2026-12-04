package com.aurora.dock;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.util.TypedValue;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * 设置页入口。
 *
 * 界面在 SettingsView：**纯原生 View**，不含 Compose / Miuix。
 * 前两版用 ComposeView + 手搓生命周期宿主，用户那边点开就闪退，
 * 加了「崩溃兜底」也还是崩，所以这条路不再用了。
 *
 * 这里的 onCreate 只有一件事：把 SettingsView 挂上去；真出意外就用一页可复制的
 * 错误文字顶住，绝不让进程退出。
 */
public final class SettingsActivity extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        try {
            DesktopIcon.apply(this, DockPrefs.hideDesktopIcon(this));
        } catch (Throwable ignored) {
        }
        try {
            new SettingsView(this).show();
        } catch (Throwable t) {
            showFallback(t);
        }
    }

    /** 极端情况下的兜底页：能看见、能选中、能把异常复制出来。 */
    private void showFallback(Throwable t) {
        try {
            boolean dark = (getResources().getConfiguration().uiMode
                    & android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
                    android.content.res.Configuration.UI_MODE_NIGHT_YES;
            TextView tv = new TextView(this);
            tv.setText("设置页没能画出来：\n\n" + android.util.Log.getStackTraceString(t));
            tv.setTextIsSelectable(true);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            tv.setTextColor(dark ? Color.WHITE : Color.BLACK);
            tv.setBackgroundColor(dark ? Color.BLACK : Color.WHITE);
            tv.setPadding(48, 96, 48, 48);
            ScrollView sc = new ScrollView(this);
            sc.addView(tv);
            setContentView(sc);
        } catch (Throwable ignored) {
        }
    }

    /** 从宿主进程里拉起设置页。 */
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
