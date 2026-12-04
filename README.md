# Aurora Dock

把底部导航栏换成液态玻璃 Dock 的 LSPosed 模块（九宿主版）。

玻璃的形状 / 模糊 / 折射 / 点击转发沿用 KernelSU `FloatingBottomBar` 那一套；点击仍然转发给宿主自己的原生导航项，模块不接管切换逻辑。

当前版本：**0.1.5**（versionCode 6，包名 `com.aurora.dock`）

> 这是全新的包名，跟以前的 `wxglass` / `GlassDock More` 不是同一个应用。装之前把旧的那个卸掉，
> 否则 LSPosed 里会出现两个模块、抢同一批宿主。

## 适配的宿主（九个）

| 宿主 | 包名 | 底栏 | 识别方式 |
|---|---|---|---|
| 微信 | `com.tencent.mm` | 原生四格 | 专用（结构已知） |
| QQ | `com.tencent.mobileqq` | 原生底栏 | 专用（TabWidget / 钩子） |
| Instagram | `com.instagram.android` | 底部五格 | 几何 + 结构 |
| YouTube | `com.google.android.youtube` | PivotBar 四格 | 几何 + 结构 |
| Threads | `com.instagram.barcelona` | 底部五格 | Compose 语义树 + 虚拟底栏 |
| Play 商店 | `com.android.vending` | 底部四格 | Compose 语义树 + 虚拟底栏 |
| X | `com.twitter.android` | 底部五格 | Compose 语义树 + 虚拟底栏 |
| GitHub | `com.github.android` | 底部四格 | Compose 语义树 + 虚拟底栏 |
| Spotify | `com.spotify.music` | 底部四格 | Compose 语义树 + 虚拟底栏 |

Threads / Play 商店 / X / GitHub / Spotify 这五个新版的界面整屏是 Compose 画的，
底栏那排格子不是 View 节点，几何判据认不到。它们走**虚拟底栏**：
在屏幕最下面摆一条替身定位置，玻璃按原生那一排的左右边界盖上去，
格数 / 位置优先读 Compose 语义树，读不到按宿主默认；点击按同一坐标转发给宿主，切页照旧。

原生底栏是宿主自己画在画布上的，**藏不掉**（没有 View 节点可以压 alpha），所以这五个宿主
的玻璃直接取原生底栏本身作为映射画面：图标 / 颜色 / 选中态都是宿主自己的真实像素，
透过毛玻璃呈现，等于把原生做成玻璃质感；玻璃按语义树读到的原生边界对齐，不再铺满屏宽。

九个宿主在代码里只有**一份清单**（`src/com/aurora/dock/Hosts.java`）：设置页按它生成、
`scope.list` 和 `xposedscope` 按它写、注入按它放行。设置页不会再少两个、作用域不会再漏两个。

## 安装

1. 卸掉旧的 `wxglass` / `GlassDock More`；
2. 装这个 APK；
3. 打开 LSPosed → 模块 → 勾上 **Aurora Dock**。全新安装时九个宿主会按 `scope.list` 自动勾选；
   覆盖升级时有些 LSPosed 不会立刻刷新作用域，手勾一次 + 重启一次；
4. 把要用的 App 从最近任务里划掉再打开（模块更新后宿主进程不会热替换）。

## 设置

桌面 / LSPosed 里的 **Aurora Dock** 图标进入。Miuix 界面，底部悬浮玻璃 dock 三格：

- **宿主** —— 九个 App 各自一个开关（带各自的软件图标），外加「全部启用 / 全部关闭」；
- **外观** —— 文字标签、Dock 高度、图标宽度、左右留白、离底距离、玻璃透明度；
- **其它** —— 主题、日志（可看 / 导出 / 清空）、恢复默认。

宿主应用内部**没有任何设置入口**（微信「＋」面板、QQ 设置页里都不再插行），只有桌面图标这一条。

## 怎么认底栏

微信 / QQ 有自己的专用控制器。其余七个不写死类名（PivotBar / BottomNavigationView / 自绘 Layout 都有），
按几何 + 结构认：贴底、整宽、够矮、里面一排等宽可点格子。
宁可认不出来（保留原生底栏），也不会乱认（认错会把内容一起盖掉）。

## 构建

```bash
# 本地
./build.sh            # 需要 Android SDK 35+、Gradle 9.x、JDK 21
# 产物：out/auroradock-<version>.apk（用 keystore/aurora.jks 签名）

# 或者推到 main，GitHub Actions 自动编译并建 release
```
