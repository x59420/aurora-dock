package com.aurora.dock;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.IXposedHookZygoteInit;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/**
 * 模块入口（xposed_init）：只按包名分发到 21 家各自的入口，不含任何一家逻辑
 * （2026-12-17 平台层拆分回归分类：微信逻辑已搬回 apps/wechat/WechatEntry）。
 */
public final class WxEntry implements IXposedHookLoadPackage, IXposedHookZygoteInit {

    @Override
    public void initZygote(StartupParam startupParam) {
        try {
            IsoDock.setModulePath(startupParam.modulePath);
        } catch (Throwable ignored) {
        }
    }

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lp) {
        if (lp == null) return;
        if (com.aurora.dock.apps.qq.QqEntry.HOST.equals(lp.packageName)) { com.aurora.dock.apps.qq.QqEntry.install(lp); return; }
        if (com.aurora.dock.apps.dewu.DewuAssets.PKG.equals(lp.packageName)) { com.aurora.dock.apps.dewu.DewuEntry.install(lp); return; }
        if (com.aurora.dock.apps.xhs.XhsAssets.PKG.equals(lp.packageName)) { com.aurora.dock.apps.xhs.XhsEntry.install(lp); return; }
        if (com.aurora.dock.apps.alipay.AlipayAssets.PKG.equals(lp.packageName)) { com.aurora.dock.apps.alipay.AlipayEntry.install(lp); return; }
        if (com.aurora.dock.apps.aliyun.AliyunAssets.PKG.equals(lp.packageName)) { com.aurora.dock.apps.aliyun.AliyunEntry.install(lp); return; }
        if (com.aurora.dock.apps.douyin.DouyinAssets.PKG.equals(lp.packageName)) { com.aurora.dock.apps.douyin.DouyinEntry.install(lp); return; }
        if (com.aurora.dock.apps.fanqie.FanqieAssets.PKG.equals(lp.packageName)) { com.aurora.dock.apps.fanqie.FanqieEntry.install(lp); return; }
        if (com.aurora.dock.apps.instagram.InstagramAssets.PKG.equals(lp.packageName)) { com.aurora.dock.apps.instagram.InstagramEntry.install(lp); return; }
        if (com.aurora.dock.apps.jd.JdAssets.PKG.equals(lp.packageName)) { com.aurora.dock.apps.jd.JdEntry.install(lp); return; }
        if (com.aurora.dock.apps.kuaishou.KuaishouAssets.PKG.equals(lp.packageName)) { com.aurora.dock.apps.kuaishou.KuaishouEntry.install(lp); return; }
        if (com.aurora.dock.apps.momo.MomoAssets.PKG.equals(lp.packageName)) { com.aurora.dock.apps.momo.MomoEntry.install(lp); return; }
        if (com.aurora.dock.apps.pdd.PddAssets.PKG.equals(lp.packageName)) { com.aurora.dock.apps.pdd.PddEntry.install(lp); return; }
        if (com.aurora.dock.apps.simu.SimuAssets.PKG.equals(lp.packageName)) { com.aurora.dock.apps.simu.SimuEntry.install(lp); return; }
        if (com.aurora.dock.apps.taobao.TaobaoAssets.PKG.equals(lp.packageName)) { com.aurora.dock.apps.taobao.TaobaoEntry.install(lp); return; }
        if (com.aurora.dock.apps.telecom.TelecomAssets.PKG.equals(lp.packageName)) { com.aurora.dock.apps.telecom.TelecomEntry.install(lp); return; }
        if (com.aurora.dock.apps.tencentpioneer.TxfAssets.PKG.equals(lp.packageName)) { com.aurora.dock.apps.tencentpioneer.TxfEntry.install(lp); return; }
        if (com.aurora.dock.apps.tieba.TiebaAssets.PKG.equals(lp.packageName)) { com.aurora.dock.apps.tieba.TiebaEntry.install(lp); return; }
        if (com.aurora.dock.apps.unicom.UnicomAssets.PKG.equals(lp.packageName)) { com.aurora.dock.apps.unicom.UnicomEntry.install(lp); return; }
        if (com.aurora.dock.apps.xianyu.XianyuAssets.PKG.equals(lp.packageName)) { com.aurora.dock.apps.xianyu.XianyuEntry.install(lp); return; }
        if (com.aurora.dock.apps.youtube.YoutubeAssets.PKG.equals(lp.packageName)) { com.aurora.dock.apps.youtube.YoutubeEntry.install(lp); return; }
        if (com.aurora.dock.apps.wechat.WechatAssets.PKG.equals(lp.packageName)) { com.aurora.dock.apps.wechat.WechatEntry.install(lp); return; }
        // 21 家以外不装载（作用域外本就不会进来）。
    }
}
