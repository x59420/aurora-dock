package com.hoverbar.app;

import android.app.Activity;

import io.github.libxposed.api.XposedModule;
import io.github.libxposed.api.XposedModuleInterface;

/**
 * 模块入口（libxposed API 102，{@code META-INF/xposed/java_init.list} 里登记这一个类）。
 *
 * <p>只做三件事：绑定本代模块实例、按包名把宿主分发到 21 家各自入口、热重载时先拆旧代再接管。
 * 任何一家的判据/图标/页面逻辑都不在这里（各在 {@code apps/<app>/}）。
 *
 * <p>与旧版（api-82 {@code IXposedHookLoadPackage.handleLoadPackage}）的时序差异：
 * <ul>
 *   <li>旧版由 zygote 起、在 {@code handleLoadPackage} 里拿 {@code LoadPackageParam}；
 *       新版不再注入 zygote，模块只在作用域进程里加载，回调是 {@link #onPackageReady}
 *       ——时机是「类加载器已就绪、Application 还没实例化」，正好早于旧版最关键的
 *       {@code Application.onCreate} 钩子点，所以 {@code getClassLoader()} 的用法与旧版一一对得上；</li>
 *   <li>{@code modulePath} 旧版靠 {@code StartupParam}，新版改从
 *       {@link #getModuleApplicationInfo()} 的 {@code sourceDir} 取（同一个 APK 路径）；</li>
 *   <li>进程名旧版在 {@code LoadPackageParam.processName}，新版由
 *       {@link #onModuleLoaded} 的 {@code ModuleLoadedParam} 给一次，存进
 *       {@link Hooks#processName()}（全进程恒定）。</li>
 * </ul>
 *
 * <p>热重载（API 102）：框架换代前先跑 {@link #onHotReloading}（旧代码），把 21 家已挂的
 * Dock 视图、轮询、遮罩、采样线程和平台日志泵全部拆掉（{@link Reload#runAll()}）；
 * 换代后 {@link #onHotReloaded}（新代码）重新绑定实例、按包名重新分发挂钩子，
 * 并把 Dock 立刻挂回当前前台页面——全程不用杀宿主进程。
 */
public final class HoverBarModule extends XposedModule {

    /** 本代负责的包名（热重载时交给新代）。 */
    private volatile String packageName;

    @Override
    public void onModuleLoaded(XposedModuleInterface.ModuleLoadedParam param) {
        Hooks.bind(this, param.getProcessName());
        try {
            // 电信（爱加密壳）进程里装载期不碰 IsoDock：连这个类的装载都
            // 延迟到壳初始化之后（见 TelecomEntry 极小门入口）。模块 APK
            // 路径 IsoDock 自己有从类加载器翻的兜底，不靠这行 hint。
            // 其余 20 家原样。
            String proc = param.getProcessName();
            if (proc == null || !(proc.equals("com.ct.client") || proc.startsWith("com.ct.client:"))) {
                // 隔离渲染器要从模块 APK 里解出 iso 那一套；旧版是 StartupParam.modulePath。
                IsoDock.setModulePath(getModuleApplicationInfo().sourceDir);
            }
        } catch (Throwable ignored) {
            // 三条兜底仍在（IsoDock 自己会翻模块 APK 路径）。
        }
    }

    @Override
    public void onPackageReady(XposedModuleInterface.PackageReadyParam lp) {
        if (lp == null) return;
        packageName = lp.getPackageName();
        dispatch(packageName, lp.getClassLoader());
    }

    /**
     * 热重载第一步（跑在<b>旧</b>代码里）：先把旧代拆干净再放行换代。
     *
     * <p>不拆就换代的后果是「双份挂载」：旧代的 Dock 视图还贴在宿主窗口上、旧代的
     * Handler 轮询还在跑，新代类加载器里所有静态表都是空的，会再挂一个上去。
     *
     * <p>拆除范围：21 家控制器（视图 dispose / 轮询 removeCallbacks / 遮罩与导航栏还原）、
     * 平台日志泵与上传防抖、隔离渲染器缓存。任何一家抛异常都只记日志，不影响其余。
     *
     * @return 永远 {@code true}：拆完就允许换代
     */
    @Override
    public boolean onHotReloading(XposedModuleInterface.HotReloadingParam param) {
        try {
            Reload.runAll();
        } catch (Throwable t) {
            Glass.warn("Dock:热重载 拆除异常（继续换代）" + t);
        }
        try {
            // 包名是 classloader 中立的字符串，可以安全地带到新代。
            param.setSavedInstanceState(packageName == null ? Hooks.processName() : packageName);
        } catch (Throwable t) {
            Glass.warn("Dock:热重载 交接待接管包名失败 " + t);
        }
        Glass.log("Dock:热重载 旧代已放行换代 pkg=" + packageName);
        return true;
    }

    /**
     * 热重载第二步（跑在<b>新</b>代码里）：重新挂钩子 + 把 Dock 挂回当前页面。
     *
     * <p>框架不会重放 {@code onPackageReady} 和生命周期回调，所以这里必须自己做三件：
     * 重新绑定本代实例、按包名重新分发（重装全部钩子）、把 Dock 立刻挂回当前前台 Activity
     * （否则要等用户切一次页面才回来）。
     *
     * <p>默认实现会把旧代的钩子全摘掉，这里不调 {@code super} —— 旧钩子已经由
     * 框架在换代时吊销，新代的钩子是重新装的，语义上等价「全部替换」。
     */
    @Override
    public void onHotReloaded(XposedModuleInterface.HotReloadedParam param) {
        Hooks.bind(this, param.getProcessName());
        String pkg = param.getSavedInstanceState() instanceof String
                ? (String) param.getSavedInstanceState() : Hooks.processName();
        if (pkg != null) packageName = pkg;
        try {
            ClassLoader cl = classLoaderFor();
            Glass.log("Dock:热重载 新代接管 pkg=" + pkg);
            // 电信热重载时宿主早已跑完 Application.onCreate，极小门入口的
            // 延迟触发等不到下一次，直接装延迟段（壳初始化早已过去）。
            if ("com.ct.client".equals(pkg)) {
                com.hoverbar.app.apps.telecom.TelecomEntry.installNow(pkg, cl);
            } else if (pkg != null) dispatch(pkg, cl);
        } catch (Throwable t) {
            Glass.warn("Dock:热重载 新代重挂钩子失败 " + t);
        }
        try {
            Activity top = Glass.topActivity();
            if (top != null) {
                reAttach(top);
                Glass.log("Dock:热重载 已挂回当前页面 " + top.getClass().getName());
            }
        } catch (Throwable t) {
            Glass.warn("Dock:热重载 补挂当前页面失败 " + t);
        }
    }

    /** 宿主包自己的类加载器（Application 那份）；拿不到退回当前线程上下文。 */
    private static ClassLoader classLoaderFor() {
        try {
            android.content.Context app = Glass.currentApplication();
            if (app != null) return app.getClassLoader();
        } catch (Throwable ignored) {
        }
        return Thread.currentThread().getContextClassLoader();
    }

    /** 按包名把宿主分发到 21 家各自入口（只分派，不含任何一家逻辑）。 */
    private void dispatch(String pkg, ClassLoader cl) {
        if (pkg == null) return;
        // 电信壳检测实验（2026-12-21）：字面量包名最先分发，进电信入口前
        // 不求值任何别家 Assets.PKG。还闪=与分发顺序无关，指向壳扫注入本身。
        if ("com.ct.client".equals(pkg)) { com.hoverbar.app.apps.telecom.TelecomEntry.install(pkg, cl); return; }
        if (com.hoverbar.app.apps.qq.QqEntry.HOST.equals(pkg)) { com.hoverbar.app.apps.qq.QqEntry.install(pkg, cl); return; }
        if (com.hoverbar.app.apps.dewu.DewuAssets.PKG.equals(pkg)) { com.hoverbar.app.apps.dewu.DewuEntry.install(pkg, cl); return; }
        if (com.hoverbar.app.apps.xhs.XhsAssets.PKG.equals(pkg)) { com.hoverbar.app.apps.xhs.XhsEntry.install(pkg, cl); return; }
        if (com.hoverbar.app.apps.alipay.AlipayAssets.PKG.equals(pkg)) { com.hoverbar.app.apps.alipay.AlipayEntry.install(pkg, cl); return; }
        if (com.hoverbar.app.apps.aliyun.AliyunAssets.PKG.equals(pkg)) { com.hoverbar.app.apps.aliyun.AliyunEntry.install(pkg, cl); return; }
        if (com.hoverbar.app.apps.douyin.DouyinAssets.PKG.equals(pkg)) { com.hoverbar.app.apps.douyin.DouyinEntry.install(pkg, cl); return; }
        if (com.hoverbar.app.apps.fanqie.FanqieAssets.PKG.equals(pkg)) { com.hoverbar.app.apps.fanqie.FanqieEntry.install(pkg, cl); return; }
        if (com.hoverbar.app.apps.instagram.InstagramAssets.PKG.equals(pkg)) { com.hoverbar.app.apps.instagram.InstagramEntry.install(pkg, cl); return; }
        if (com.hoverbar.app.apps.jd.JdAssets.PKG.equals(pkg)) { com.hoverbar.app.apps.jd.JdEntry.install(pkg, cl); return; }
        if (com.hoverbar.app.apps.kuaishou.KuaishouAssets.PKG.equals(pkg)) { com.hoverbar.app.apps.kuaishou.KuaishouEntry.install(pkg, cl); return; }
        if (com.hoverbar.app.apps.momo.MomoAssets.PKG.equals(pkg)) { com.hoverbar.app.apps.momo.MomoEntry.install(pkg, cl); return; }
        if (com.hoverbar.app.apps.pdd.PddAssets.PKG.equals(pkg)) { com.hoverbar.app.apps.pdd.PddEntry.install(pkg, cl); return; }
        if (com.hoverbar.app.apps.simu.SimuAssets.PKG.equals(pkg)) { com.hoverbar.app.apps.simu.SimuEntry.install(pkg, cl); return; }
        if (com.hoverbar.app.apps.taobao.TaobaoAssets.PKG.equals(pkg)) { com.hoverbar.app.apps.taobao.TaobaoEntry.install(pkg, cl); return; }
        if (com.hoverbar.app.apps.tencentpioneer.TxfAssets.PKG.equals(pkg)) { com.hoverbar.app.apps.tencentpioneer.TxfEntry.install(pkg, cl); return; }
        if (com.hoverbar.app.apps.tieba.TiebaAssets.PKG.equals(pkg)) { com.hoverbar.app.apps.tieba.TiebaEntry.install(pkg, cl); return; }
        if (com.hoverbar.app.apps.unicom.UnicomAssets.PKG.equals(pkg)) { com.hoverbar.app.apps.unicom.UnicomEntry.install(pkg, cl); return; }
        if (com.hoverbar.app.apps.xianyu.XianyuAssets.PKG.equals(pkg)) { com.hoverbar.app.apps.xianyu.XianyuEntry.install(pkg, cl); return; }
        if (com.hoverbar.app.apps.youtube.YoutubeAssets.PKG.equals(pkg)) { com.hoverbar.app.apps.youtube.YoutubeEntry.install(pkg, cl); return; }
        if (com.hoverbar.app.apps.wechat.WechatAssets.PKG.equals(pkg)) { com.hoverbar.app.apps.wechat.WechatEntry.install(pkg, cl); return; }
        if (com.hoverbar.app.apps.muse.MuseAssets.PKG.equals(pkg)) { com.hoverbar.app.apps.muse.MuseEntry.install(pkg, cl); return; }
        // 21 家以外不装载（作用域外本就不会进来）。
    }

    /** 热重载后把 Dock 立刻挂回当前页面（否则要等用户切一次页面才回来）。 */
    private static void reAttach(Activity a) {
        String pkg = a.getPackageName();
        if (pkg == null) return;
        if ("com.ct.client".equals(pkg)) { com.hoverbar.app.apps.telecom.TelecomDockController.attach(a); return; }
        if (com.hoverbar.app.apps.qq.QqEntry.HOST.equals(pkg)) { com.hoverbar.app.apps.qq.QqDockController.attach(a); return; }
        if (com.hoverbar.app.apps.dewu.DewuAssets.PKG.equals(pkg)) { com.hoverbar.app.apps.dewu.DewuDockController.attach(a); return; }
        if (com.hoverbar.app.apps.xhs.XhsAssets.PKG.equals(pkg)) { com.hoverbar.app.apps.xhs.XhsDockController.attach(a); return; }
        if (com.hoverbar.app.apps.alipay.AlipayAssets.PKG.equals(pkg)) { com.hoverbar.app.apps.alipay.AlipayDockController.attach(a); return; }
        if (com.hoverbar.app.apps.aliyun.AliyunAssets.PKG.equals(pkg)) { com.hoverbar.app.apps.aliyun.AliyunDockController.attach(a); return; }
        if (com.hoverbar.app.apps.douyin.DouyinAssets.PKG.equals(pkg)) { com.hoverbar.app.apps.douyin.DouyinDockController.attach(a); return; }
        if (com.hoverbar.app.apps.fanqie.FanqieAssets.PKG.equals(pkg)) { com.hoverbar.app.apps.fanqie.FanqieDockController.attach(a); return; }
        if (com.hoverbar.app.apps.instagram.InstagramAssets.PKG.equals(pkg)) { com.hoverbar.app.apps.instagram.InstagramDockController.attach(a); return; }
        if (com.hoverbar.app.apps.jd.JdAssets.PKG.equals(pkg)) { com.hoverbar.app.apps.jd.JdDockController.attach(a); return; }
        if (com.hoverbar.app.apps.kuaishou.KuaishouAssets.PKG.equals(pkg)) { com.hoverbar.app.apps.kuaishou.KuaishouDockController.attach(a); return; }
        if (com.hoverbar.app.apps.momo.MomoAssets.PKG.equals(pkg)) { com.hoverbar.app.apps.momo.MomoDockController.attach(a); return; }
        if (com.hoverbar.app.apps.pdd.PddAssets.PKG.equals(pkg)) { com.hoverbar.app.apps.pdd.PddDockController.attach(a); return; }
        if (com.hoverbar.app.apps.simu.SimuAssets.PKG.equals(pkg)) { com.hoverbar.app.apps.simu.SimuDockController.attach(a); return; }
        if (com.hoverbar.app.apps.taobao.TaobaoAssets.PKG.equals(pkg)) { com.hoverbar.app.apps.taobao.TaobaoDockController.attach(a); return; }
        if (com.hoverbar.app.apps.tencentpioneer.TxfAssets.PKG.equals(pkg)) { com.hoverbar.app.apps.tencentpioneer.TxfDockController.attach(a); return; }
        if (com.hoverbar.app.apps.tieba.TiebaAssets.PKG.equals(pkg)) { com.hoverbar.app.apps.tieba.TiebaDockController.attach(a); return; }
        if (com.hoverbar.app.apps.unicom.UnicomAssets.PKG.equals(pkg)) { com.hoverbar.app.apps.unicom.UnicomDockController.attach(a); return; }
        if (com.hoverbar.app.apps.xianyu.XianyuAssets.PKG.equals(pkg)) { com.hoverbar.app.apps.xianyu.XianyuDockController.attach(a); return; }
        if (com.hoverbar.app.apps.youtube.YoutubeAssets.PKG.equals(pkg)) { com.hoverbar.app.apps.youtube.YoutubeDockController.attach(a); return; }
        if (com.hoverbar.app.apps.wechat.WechatAssets.PKG.equals(pkg)) { com.hoverbar.app.apps.wechat.WxDockController.onAnyResume(a); return; }
        if (com.hoverbar.app.apps.muse.MuseAssets.PKG.equals(pkg)) { com.hoverbar.app.apps.muse.MuseEntry.attach(a); return; }
    }
}
