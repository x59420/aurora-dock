package com.hoverbar.app;

import io.github.libxposed.api.XposedModule;
import io.github.libxposed.api.XposedModuleInterface;

/**
 * 模块入口（libxposed API 102，{@code META-INF/xposed/java_init.list} 里登记这一个类）。
 *
 * <p>只做三件事：绑定本代模块实例、按包名把宿主分发到 21 家各自入口、热重载时守住
 * 「不双份挂载」。任何一家的判据/图标/页面逻辑都不在这里（各在 {@code apps/<app>/}）。
 *
 * <p>与旧版（api-82 {@code IXposedHookLoadPackage.handleLoadPackage}）的时序差异：
 * <ul>
 *   <li>旧版由 zygote 起、在 {@code handleLoadPackage} 里拿 {@code LoadPackageParam}；
 *       新版不再注入 zygote，模块只在作用域进程里加载，回调是
 *       {@link #onPackageReady}——时机是「类加载器已就绪、Application 还没实例化」，
 *       正好早于旧版最关键的 {@code Application.onCreate} 钩子点，所以
 *       {@code isFirstPackage}/{@code getClassLoader()} 的用法与旧版一一对得上；</li>
 *   <li>{@code modulePath} 旧版靠 {@code StartupParam}，新版改从
 *       {@link #getModuleApplicationInfo()} 的 {@code sourceDir} 取（同一个 APK 路径）；</li>
 *   <li>进程名旧版在 {@code LoadPackageParam.processName}，新版由
 *       {@link #onModuleLoaded} 的 {@code ModuleLoadedParam} 给一次，存进
 *       {@link Hooks#processName()}（全进程恒定）。</li>
 * </ul>
 */
public final class HoverBarModule extends XposedModule {

    @Override
    public void onModuleLoaded(XposedModuleInterface.ModuleLoadedParam param) {
        Hooks.bind(this, param.getProcessName());
        try {
            // 隔离渲染器要从模块 APK 里解出 iso 那一套；旧版是 StartupParam.modulePath。
            IsoDock.setModulePath(getModuleApplicationInfo().sourceDir);
        } catch (Throwable ignored) {
            // 三条兜底仍在（IsoDock 自己会翻模块 APK 路径）。
        }
    }

    @Override
    public void onPackageReady(XposedModuleInterface.PackageReadyParam lp) {
        if (lp == null) return;
        // 电信壳检测实验（2026-12-21）：字面量包名最先分发，进电信入口前
        // 不求值任何别家 Assets.PKG。还闪=与分发顺序无关，指向壳扫注入本身。
        if ("com.ct.client".equals(lp.getPackageName())) { com.hoverbar.app.apps.telecom.TelecomEntry.install(lp); return; }
        if (com.hoverbar.app.apps.qq.QqEntry.HOST.equals(lp.getPackageName())) { com.hoverbar.app.apps.qq.QqEntry.install(lp); return; }
        if (com.hoverbar.app.apps.dewu.DewuAssets.PKG.equals(lp.getPackageName())) { com.hoverbar.app.apps.dewu.DewuEntry.install(lp); return; }
        if (com.hoverbar.app.apps.xhs.XhsAssets.PKG.equals(lp.getPackageName())) { com.hoverbar.app.apps.xhs.XhsEntry.install(lp); return; }
        if (com.hoverbar.app.apps.alipay.AlipayAssets.PKG.equals(lp.getPackageName())) { com.hoverbar.app.apps.alipay.AlipayEntry.install(lp); return; }
        if (com.hoverbar.app.apps.aliyun.AliyunAssets.PKG.equals(lp.getPackageName())) { com.hoverbar.app.apps.aliyun.AliyunEntry.install(lp); return; }
        if (com.hoverbar.app.apps.douyin.DouyinAssets.PKG.equals(lp.getPackageName())) { com.hoverbar.app.apps.douyin.DouyinEntry.install(lp); return; }
        if (com.hoverbar.app.apps.fanqie.FanqieAssets.PKG.equals(lp.getPackageName())) { com.hoverbar.app.apps.fanqie.FanqieEntry.install(lp); return; }
        if (com.hoverbar.app.apps.instagram.InstagramAssets.PKG.equals(lp.getPackageName())) { com.hoverbar.app.apps.instagram.InstagramEntry.install(lp); return; }
        if (com.hoverbar.app.apps.jd.JdAssets.PKG.equals(lp.getPackageName())) { com.hoverbar.app.apps.jd.JdEntry.install(lp); return; }
        if (com.hoverbar.app.apps.kuaishou.KuaishouAssets.PKG.equals(lp.getPackageName())) { com.hoverbar.app.apps.kuaishou.KuaishouEntry.install(lp); return; }
        if (com.hoverbar.app.apps.momo.MomoAssets.PKG.equals(lp.getPackageName())) { com.hoverbar.app.apps.momo.MomoEntry.install(lp); return; }
        if (com.hoverbar.app.apps.pdd.PddAssets.PKG.equals(lp.getPackageName())) { com.hoverbar.app.apps.pdd.PddEntry.install(lp); return; }
        if (com.hoverbar.app.apps.simu.SimuAssets.PKG.equals(lp.getPackageName())) { com.hoverbar.app.apps.simu.SimuEntry.install(lp); return; }
        if (com.hoverbar.app.apps.taobao.TaobaoAssets.PKG.equals(lp.getPackageName())) { com.hoverbar.app.apps.taobao.TaobaoEntry.install(lp); return; }
        if (com.hoverbar.app.apps.tencentpioneer.TxfAssets.PKG.equals(lp.getPackageName())) { com.hoverbar.app.apps.tencentpioneer.TxfEntry.install(lp); return; }
        if (com.hoverbar.app.apps.tieba.TiebaAssets.PKG.equals(lp.getPackageName())) { com.hoverbar.app.apps.tieba.TiebaEntry.install(lp); return; }
        if (com.hoverbar.app.apps.unicom.UnicomAssets.PKG.equals(lp.getPackageName())) { com.hoverbar.app.apps.unicom.UnicomEntry.install(lp); return; }
        if (com.hoverbar.app.apps.xianyu.XianyuAssets.PKG.equals(lp.getPackageName())) { com.hoverbar.app.apps.xianyu.XianyuEntry.install(lp); return; }
        if (com.hoverbar.app.apps.youtube.YoutubeAssets.PKG.equals(lp.getPackageName())) { com.hoverbar.app.apps.youtube.YoutubeEntry.install(lp); return; }
        if (com.hoverbar.app.apps.wechat.WechatAssets.PKG.equals(lp.getPackageName())) { com.hoverbar.app.apps.wechat.WechatEntry.install(lp); return; }
        // 21 家以外不装载（作用域外本就不会进来）。
    }

    /**
     * 热重载：这一代先不接（返回 false = 拒绝热重载请求）。
     *
     * <p>为什么不接：21 家控制器各自持有 {@code Handler}/轮询、{@code WeakHashMap} 登记表
     * 和已挂到宿主窗口上的 Dock 视图；热重载要求「旧代的线程、回调、视图、JNI 引用全部
     * 断干净」才允许换代，逐家清理没有真机验证过就开，最可能的结果是同一页面上挂出
     * 两份 Dock（旧代视图还在、新代又挂一个）。
     *
     * <p>所以 {@code module.prop} 里也不开 {@code autoHotReload}：更新模块后照旧杀一次宿主
     * 进程重进，行为与迁移前完全一致，不会出现双份。等逐家清理写完并在真机验过再开。
     */
    @Override
    public boolean onHotReloading(XposedModuleInterface.HotReloadingParam param) {
        Glass.log("Dock:收到热重载请求，本代拒绝（21 家视图/轮询未逐家清理，避免双份挂载）");
        return false;
    }
}
