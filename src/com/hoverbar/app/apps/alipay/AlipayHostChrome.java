package com.hoverbar.app.apps.alipay;
// 平台层拆分回归分类（2026-12-17 用户定）：HostChrome 的Alipay自家一份，只服务本家；liquid 纯显示件不动。

import android.app.Activity;
import android.view.ViewGroup;

/**
 * 页面规则的调度（0.2.1）。
 *
 * 0.2.0 这一层是 `switch (shortName)` —— 拿**日志短名**当分派键，于是：
 *  - 联通短名是 `LT`，switch 里写的是 `UNICOM`：那一条永远进不去；
 *  - 快手短名是 `KS`，switch 里根本没写：掉到 default 靠 `hasLiquidTabRules()` 兜；
 *  - 一句话里出现两套名字（LT 和 UNICOM 都在），改一家很容易改漏。
 *
 * 现在这里只剩一句转发：每家自己实现 {@link HostAdapter#applyChrome}，
 * 平台层不再认识任何一家的短名、类名。
 */
public final class AlipayHostChrome {

    private AlipayHostChrome() {}

    public static void apply(Activity act, ViewGroup bar, int origBarH) {
        apply(act, bar, origBarH, false);
    }

    /** keepNativeVideo：视频格保留原生门控（控制器 videoKeepNative），
     *  此前传不到 Chrome，expand 无从停/还原，这里最小接线。 */
    public static void apply(Activity act, ViewGroup bar, int origBarH,
                             boolean keepNativeVideo) {
        apply(act, bar, origBarH, keepNativeVideo, false);
    }

    public static void apply(Activity act, ViewGroup bar, int origBarH,
                             boolean keepNativeVideo, boolean force) {
        if (act == null || bar == null) return;
        try {
            String pkg = act.getPackageName();
            new AlipayAdapter().applyChrome(act, bar, origBarH, keepNativeVideo, force);
        } catch (Throwable ignored) {
        }
    }
}
