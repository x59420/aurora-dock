package com.hoverbar.app;

import androidx.activity.ComponentActivity;
import android.os.Bundle;

/**
 * 鸣谢独立窗口（用户 2026-12-18 定：改为新窗口、不要有 Dock）。
 *
 * 此前鸣谢是设置「关于」页同窗口里的子页，底部四格 Dock 还在；
 * 现在点关于页「鸣谢」行新开这个 Activity，窗口里只有返回键 +
 * 五家鸣谢列表（Kyant0 / big-dictator / aikavvak12una / YuKongA /
 * LSPosed，名单顺序不变），没有底部 Dock。返回键（页面左上
 * 纯箭头）与系统返回键/手势都走 finish()，回到设置关于页。
 * 界面本身在 GlassDockCredits（Compose，主题/强调色与设置页
 * 同一套计算），这个类只负责
 * 把 Compose 挂上去，同 SettingsActivity 口径。
 */
public final class CreditsActivity extends ComponentActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        try {
            SettingsHost.attachCredits(this);
        } catch (Throwable t) {
            android.widget.TextView tv = new android.widget.TextView(this);
            tv.setText("界面初始化失败：" + t);
            tv.setPadding(48, 48, 48, 48);
            setContentView(tv);
        }
    }
}
