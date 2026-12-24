# HoverBar

液态玻璃底栏，替换 Android 应用的原生底栏。LSPosed 模块。

- 折射、实时模糊、高光、色散，玻璃后面是真实的页面和视频画面
- 图标优先用各家官方原图，角标实时跟随原生
- 只在主界面显示，进二级页同步收起；全屏视频收起成小圆按钮
- 设置页四页：应用 / 主题 / 日志 / 关于；模块不联网

## 支持的应用（22 家）

微信、QQ、YouTube、小红书、闲鱼、淘宝、拼多多、京东、中国电信、Instagram、支付宝、得物、百度贴吧、阿里云盘、腾讯先锋、番茄小说、抖音、快手、中国联通、陌陌、丝目、Muse（钩子探针，待接 Dock）。

认不到原生底栏就保持原生，不会盖出一条假底栏。

## 安装

需要 Android 设备和 LSPosed（或兼容的 Xposed 框架）：安装 APK，启用模块并在作用域勾选要替换的应用，强停宿主再打开。分身空间里模块也要装到分身用户下。

本版起模块跑在 **libxposed API 102**（`module.prop`：`minApiVersion=101`、`targetApiVersion=102`、`autoHotReload=true`）。LSPosed 里看到的 API 版本是 102，作用域仍是那 22 家；旧版（api-82）与新框架不通用。

更新模块后**不用杀宿主**：框架会先让旧代把 Dock 视图/轮询/生命周期回调拆干净，新代再重新挂钩子并把 Dock 挂回当前页面（热重载，API 102 能力）。

## 鸣谢

- [Kyant0/AndroidLiquidGlass](https://github.com/Kyant0/AndroidLiquidGlass)：玻璃组件与动画
- [big-dictator/LiquidTab](https://github.com/big-dictator/LiquidTab)：抖音适配与页面规则参考
- [aikavvak12una/ForbidAd4TieBa](https://github.com/aikavvak12una/ForbidAd4TieBa)：贴吧发布键位置思路
- [YuKongA](https://github.com/yukonga)：compose-miuix-ui，设置页 UI
- [LSPosed](https://github.com/LSPosed/LSPosed)：模块框架

## 许可与免责

自有代码 Apache-2.0（[LICENSE](LICENSE)）；移植与搬运部分按 GPL-3.0 分发，范围见 [NOTICE](NOTICE)。个人学习用途，与各应用厂商无隶属、无合作，风险自负。
