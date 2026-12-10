package com.aurora.dock;

import java.lang.reflect.Method;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

/**
 * 贴吧中间那颗「＋」—— 0.1.45 新增。
 *
 * 用户连着几版都在说「原生的一块＋还在」。靠几何去压它是一条死路：
 * 那块板是宿主自己画的、外面套着好几层、换页还换实例，压掉一层又冒一层。
 *
 * 参考模块（ForbidAd4TieBa）的做法不是压，是**让宿主自己把它挪走**：
 * 贴吧内部有一个实验开关 22.12_publish_button_right_top —— 打开之后，
 * 发布键就从底栏中间搬到屏幕右上角，底栏那一格自然干净了。
 * 它的实现方式是 hook 掉实验管理器 `ABTestDisableConfigManager` 的两个判定方法，
 * 让这个 key 永远返回「没被禁用」。
 *
 * 这里照着做同一件事，但只对贴吧生效、只认这一个 key，别的实验一律放行：
 *   · 类名 / 方法名对不上（版本变了）→ 什么都不做，Dock 照常，不会把宿主弄崩；
 *   · 只 hook 静态方法，不改任何业务逻辑。
 */
final class TiebaPublish {

    /** 贴吧自己的实验开关名：打开后发布键落到右上角。 */
    private static final String KEY = "22.12_publish_button_right_top";

    private static volatile boolean done = false;

    static void install() {
        if (done) return;
        done = true;
        try {
            Class<?> cls = Class.forName("com.baidu.tbadk.abtest.ABTestDisableConfigManager");
            String[] names = {"isHit", "isHitOnce"};
            int ok = 0;
            for (String name : names) {
                try {
                    Method m = cls.getDeclaredMethod(name, String.class);
                    m.setAccessible(true);
                    XposedBridge.hookMethod(m, new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            try {
                                if (param.args != null && param.args.length > 0
                                        && KEY.equals(param.args[0])) {
                                    // 返回 false = 这个实验「没被禁用」= 发布键去右上角。
                                    param.setResult(Boolean.FALSE);
                                }
                            } catch (Throwable ignored) {
                            }
                        }
                    });
                    ok++;
                } catch (Throwable ignored) {
                }
            }
            if (ok > 0) {
                Glass.log("Dock:贴吧发布键已交给右上角（实验 " + KEY + "）");
            }
        } catch (Throwable t) {
            // 版本里没这个类：保持原样，中间那颗靠几何继续压。
            Glass.warnOnce("tieba-publish", "Dock:贴吧发布键开关没找到，跳过 " + t);
        }
    }

    private TiebaPublish() {
    }
}
