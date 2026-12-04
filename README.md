# Aurora Dock

把底部导航栏换成液态玻璃 Dock 的 LSPosed 模块（多宿主版）。
玻璃的形状 / 模糊 / 折射沿用 KernelSU `FloatingBottomBar` 那一套，点击仍然转发给宿主自己的原生导航项。

当前版本：**0.1.1**（versionCode 2）

> 包名是全新的 `com.aurora.dock`。它跟以前的 `wxglass` / `GlassDock More` 不是同一个应用，
> 装之前先把旧的那个卸掉，不然 LSPosed 里会出现两个模块、互相抢同一批宿主。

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

七个宿主在模块里是同一份清单（`Hosts.java`），设置页按它生成，`scope.list` 也按它写，
所以不会出现「设置页少两个、作用域漏两个」这种事。

## 安装

1. 卸掉旧的 `wxglass` / `GlassDock More`；
2. 装这个 APK；
3. 打开 LSPosed → 模块 → 勾上 **Aurora Dock**。全新安装时 7 个宿主会被自动勾选；
   如果没勾上，手动把上面 7 个全勾一遍；
4. 把这 7 个 App 从最近任务里划掉再打开（模块更新后宿主进程不会热替换，不重开跑的还是旧代码）。

设置页右上角那个点：

- 红 = 模块还没进过任何宿主进程（作用域没勾 / 宿主没重开）；
- 绿 = 至少有一个宿主进程成功加载了模块，后面跟着的是已注入数量（如 `已注入 3/7`）。

## 怎么认底栏

不写死类名。七个 App 各写各的底栏（PivotBar / BottomNavigationView / 自绘 Layout），
按类名认只能覆盖一部分，改版就失效。这里的主判据是几何 + 结构：

- 贴在屏幕下方、至少整屏宽 60%、高度不超过屏高 26%；
- 里面是一排（3~9 个）宽度接近、横向排列的格子；
- 取最深的那一层（外面常常还套着内容容器）。

宁可认不出来（保留原生底栏），也不会乱认（认错就会把内容一起盖掉）。

## 设置

桌面 / LSPosed 里的 **Aurora Dock** 图标进入。Miuix 界面，底部悬浮玻璃 dock 三格：

- **宿主** —— 七个 App 各自一个开关，外加「全部启用 / 全部关闭」；
- **外观** —— 文字标签、Dock 高度、图标宽度、左右留白、离底距离、玻璃透明度；
- **其它** —— 主题、日志（可看 / 导出 / 清空）、恢复默认。

七格塞进底部 dock 会挤成一团，所以 App 开关放在「宿主」页的卡片里，底部只留三个入口。
