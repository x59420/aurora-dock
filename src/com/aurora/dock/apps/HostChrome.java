package com.aurora.dock.apps;

import android.app.Activity;
import android.view.ViewGroup;

import com.aurora.dock.apps.fanqie.FanqieChrome;
import com.aurora.dock.apps.generic.GenericChrome;
import com.aurora.dock.apps.pdd.PddChrome;
import com.aurora.dock.apps.taobao.TaobaoChrome;
import com.aurora.dock.apps.xianyu.XianyuChrome;
import com.aurora.dock.apps.youtube.YoutubeChrome;

import io.github.offlineglass.hook.adapters.douyin.DouyinBridge;

/**
 * 页面规则的调度（0.2.0）。
 *
 * 每一家的页面规则都在自己的包里，这里只按包名分派一行。
 */
public final class HostChrome {

    private HostChrome() {}

    public static void apply(Activity act, ViewGroup bar, int origBarH) {
        if (act == null || bar == null) return;
        String pkg;
        try {
            pkg = act.getPackageName();
        } catch (Throwable t) {
            return;
        }
        try {
            switch (HostRegistry.of(pkg).shortName()) {
                case "PDD": PddChrome.apply(act, bar); break;
                case "XY": XianyuChrome.apply(act, bar, origBarH); break;
                case "YT": YoutubeChrome.apply(act, bar, origBarH); break;
                case "TB": TaobaoChrome.apply(act, bar); break;
                case "FQ": FanqieChrome.apply(act, bar); break;
                case "DY": DouyinBridge.apply(act, bar, origBarH); break;
                case "XHS":
                case "TIEBA":
                case "ALI":
                case "LT":
                case "DX":
                case "MM":
                case "JD":
                case "DW":
                case "TXF":
                case "UNICOM":
                case "MOMO":
                    GenericChrome.apply(act, bar);
                    break;
                default:
                    if (HostRegistry.of(pkg).hasLiquidTabRules()) GenericChrome.apply(act, bar);
                    break;
            }
        } catch (Throwable ignored) {
        }
    }
}
