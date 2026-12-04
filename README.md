# GlassDock More

把底部导航栏换成液态玻璃 Dock 的 LSPosed 模块（多宿主版）。
玻璃的形状 / 模糊 / 折射沿用 KernelSU `FloatingBottomBar` 那一套，点击仍然转发给宿主自己的原生导航项。

当前版本：**0.1.0**（versionCode 1，测试版）

## 适配的宿主

| 宿主 | 包名 | 底栏 |
|---|---|---|
| Instagram | `com.instagram.android` | 底部五格 |
| YouTube | `com.google.android.youtube` | PivotBar 四格 |
| Threads | `com.instagram.barcelona` | 底部五格 |
| Play 商店 | `com.android.vending` | 底部四格 |
| X | `com.twitter.android` | 底部五格 |
| GitHub | `com.github.android` | 底部四格 |
| Spotify | `com.spotify.music` | 底部四格 |

## 怎么认底栏

不写死类名。五个 App 各写各的底栏（PivotBar / BottomNavigationView / 自绘 LinearLayout），
按类名认只能覆盖一部分，改版就失效。这里的主判据是几何 + 结构：

- 贴在屏幕下方、接近整屏宽、高度不超过屏高 22%；
- 里面是一排（3~8 个）宽度接近、横向排列的格子；
- 取最深的那一层（外面常常还套着内容容器）。

宁可认不出来（保留原生底栏），也不会乱认（认错就会把内容一起盖掉）。

## 设置

桌面 / LSPosed 里的 GlassDock More 图标进入。Miuix 界面，底部悬浮玻璃 dock 三格：

- **宿主** —— 七个 App 各自一个开关，外加「全部启用 / 全部关闭」；
- **外观** —— 文字标签、Dock 高度、图标宽度、左右留白、离底距离、玻璃透明度；
- **其它** —— 主题、日志（可看 / 导出 / 清空）、恢复默认。

七格塞进底部 dock 会挤成一团，所以 App 开关放在「宿主」页的卡片里，底部只留三个入口。

## 已知限制

- 0.1.0 是测试版：底栏识别是几何判据，个别版本 / 页面可能认不出来，认不出会保留原生底栏。
- 只在编译和产物结构上核对过，没有真机验证。
- 设置页的 Dock 是模块自己的，和宿主里那套是同一个渲染器。
