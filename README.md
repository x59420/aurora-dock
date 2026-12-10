# Aurora Dock

给 Android 上那些 App 的原生底部导航栏，换成一条**液态玻璃 Dock** 的 LSPosed 模块。

- 包名：`com.aurora.dock`
- 仓库：`x59420/aurora-dock`（原名 `glassdock-more`）
- 发行包：Releases 里的 `auroradock-<版本>.apk`
- 当前版本：**0.1.50**（versionCode 50）

玻璃的折射 / 模糊 / 内阴影沿用 KernelSU `FloatingBottomBar` 那一套；
点格子**转发给宿主自己的导航项**，模块不接管页面切换，各家的功能一个都不少。

## 支持的应用

一共 14 个，作用域已写成静态清单，装上就是全选（个别 LSPosed 版本覆盖升级后要手勾一次 + 重启）：

| 应用 | 包名 |
| --- | --- |
| 微信 | `com.tencent.mm` |
| QQ | `com.tencent.mobileqq` |
| YouTube | `com.google.android.youtube` |
| 小红书 | `com.xingin.xhs` |
| 闲鱼 | `com.taobao.idlefish` |
| 淘宝 | `com.taobao.taobao` |
| 拼多多 | `com.xunmeng.pinduoduo` |
| 得物 | `com.shizhuang.duapp` |
| 百度贴吧 | `com.baidu.tieba` |
| 阿里云盘 | `com.alicloud.databox` |
| 腾讯先锋 | `com.tencent.gamereva` |
| 番茄小说 | `com.dragon.read` |
| 抖音 | `com.ss.android.ugc.aweme` |
| 快手 | `com.smile.gifmaker` |

微信 / QQ 用各自的专用识别；其余按「屏幕下方 + 整宽 + 一排等宽格子」的几何认底栏，
认不到就保持原生，不会盖出一条假底栏。

## 安装

1. 装 `auroradock-<版本>.apk`（自签，覆盖升级签名一致）。
2. LSPosed 里启用模块，作用域确认勾上要用的应用。
3. 强停目标应用再打开。

玻璃没出来，先去 LSPosed 看作用域，再去模块设置页「日志」导一份。

## 设置

桌面图标进设置，分三块：

- **宿主**：每个应用一行，单独开关
- **外观**：高度 / 图标宽度 / 左右留白 / 离底部距离 / 模糊强度 / 主题
- **其它**：日志（查看 / 导出 / 清空）、恢复默认

应用内不设任何入口，微信 / QQ 里都没有。

## 图标

所有宿主的 Dock 图标都是模块自带的矢量，**不抓宿主截图**：一套线框、一套实心，
未选中跟玻璃内容色，选中和拖动高亮用该应用的品牌色。

## 构建

```bash
# 需要 JDK 17、Gradle 9.6+、Android SDK 37
curl -fsSL -o libs/api-82.jar https://api.xposed.info/de/robv/android/xposed/api/82/api-82.jar
gradle assembleRelease
# 产物：app/build/outputs/apk/release/app-release.apk
```

签名用 `keystore/aurora.jks`，密码取环境变量 `AURORA_KEYSTORE_PASSWORD`（默认 `wxglass2024`）。

## 许可

见 `LICENSE`。玻璃渲染部分基于 KernelSU 的 `FloatingBottomBar`（见 `NOTICE-KERNELSU.md`）。
