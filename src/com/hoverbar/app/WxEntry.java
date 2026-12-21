package com.hoverbar.app;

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
        // 电信壳检测实验（2026-12-21）：字面量包名最先分发，进电信入口前
        // 不求值任何别家 Assets.PKG。还闪=与分发顺序无关，指向壳扫注入本身。
        if ("com.ct.client".equals(lp.packageName)) { com.hoverbar.app.apps.telecom.TelecomEntry.install(lp); return; }
        if (com.hoverbar.app.apps.qq.QqEntry.HOST.equals(lp.packageName)) { com.hoverbar.app.apps.qq.QqEntry.install(lp); return; }
        if (com.hoverbar.app.apps.dewu.DewuAssets.PKG.equals(lp.packageName)) { com.hoverbar.app.apps.dewu.DewuEntry.install(lp); return; }
        if (com.hoverbar.app.apps.xhs.XhsAssets.PKG.equals(lp.packageName)) { com.hoverbar.app.apps.xhs.XhsEntry.install(lp); return; }
        if (com.hoverbar.app.apps.alipay.AlipayAssets.PKG.equals(lp.packageName)) { com.hoverbar.app.apps.alipay.AlipayEntry.install(lp); return; }
        if (com.hoverbar.app.apps.aliyun.AliyunAssets.PKG.equals(lp.packageName)) { com.hoverbar.app.apps.aliyun.AliyunEntry.install(lp); return; }
        if (com.hoverbar.app.apps.douyin.DouyinAssets.PKG.equals(lp.packageName)) { com.hoverbar.app.apps.douyin.DouyinEntry.install(lp); return; }
        if (com.hoverbar.app.apps.fanqie.FanqieAssets.PKG.equals(lp.packageName)) { com.hoverbar.app.apps.fanqie.FanqieEntry.install(lp); return; }
        if (com.hoverbar.app.apps.instagram.InstagramAssets.PKG.equals(lp.packageName)) { com.hoverbar.app.apps.instagram.InstagramEntry.install(lp); return; }
        if (com.hoverbar.app.apps.jd.JdAssets.PKG.equals(lp.packageName)) { com.hoverbar.app.apps.jd.JdEntry.install(lp); return; }
        if (com.hoverbar.app.apps.kuaishou.KuaishouAssets.PKG.equals(lp.packageName)) { com.hoverbar.app.apps.kuaishou.KuaishouEntry.install(lp); return; }
        if (com.hoverbar.app.apps.momo.MomoAssets.PKG.equals(lp.packageName)) { com.hoverbar.app.apps.momo.MomoEntry.install(lp); return; }
        if (com.hoverbar.app.apps.pdd.PddAssets.PKG.equals(lp.packageName)) { com.hoverbar.app.apps.pdd.PddEntry.install(lp); return; }
        if (com.hoverbar.app.apps.simu.SimuAssets.PKG.equals(lp.packageName)) { com.hoverbar.app.apps.simu.SimuEntry.install(lp); return; }
        if (com.hoverbar.app.apps.taobao.TaobaoAssets.PKG.equals(lp.packageName)) { com.hoverbar.app.apps.taobao.TaobaoEntry.install(lp); return; }
        if (com.hoverbar.app.apps.tencentpioneer.TxfAssets.PKG.equals(lp.packageName)) { com.hoverbar.app.apps.tencentpioneer.TxfEntry.install(lp); return; }
        if (com.hoverbar.app.apps.tieba.TiebaAssets.PKG.equals(lp.packageName)) { com.hoverbar.app.apps.tieba.TiebaEntry.install(lp); return; }
        if (com.hoverbar.app.apps.unicom.UnicomAssets.PKG.equals(lp.packageName)) { com.hoverbar.app.apps.unicom.UnicomEntry.install(lp); return; }
        if (com.hoverbar.app.apps.xianyu.XianyuAssets.PKG.equals(lp.packageName)) { com.hoverbar.app.apps.xianyu.XianyuEntry.install(lp); return; }
        if (com.hoverbar.app.apps.youtube.YoutubeAssets.PKG.equals(lp.packageName)) { com.hoverbar.app.apps.youtube.YoutubeEntry.install(lp); return; }
        if (com.hoverbar.app.apps.wechat.WechatAssets.PKG.equals(lp.packageName)) { com.hoverbar.app.apps.wechat.WechatEntry.install(lp); return; }
        // 21 家以外不装载（作用域外本就不会进来）。
    }
}
