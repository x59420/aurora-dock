# Aurora Dock

把底部导航栏换成液态玻璃 Dock 的 LSPosed 模块（十宿主版）。

玻璃的形状 / 模糊 / 折射 / 点击转发沿用 KernelSU `FloatingBottomBar` 那一套；点击仍然转发给宿主自己的原生导航项，模块不接管切换逻辑。

当前版本：**0.1.6**（versionCode 7，包名 `com.aurora.dock`）

> 这是全新的包名，跟以前的 `wxglass` / `GlassDock More` 不是同一个应用。装之前把旧的那个卸掉，
> 否则 LSPosed 里会出现两个模块、抢同一批宿主。

## 适配的宿主（十个）

| 宿主 | 包名 | 底栏 | 识别方式 |
|---|---|---|---|
| 微信 | `com.tencent.mm` | 原生四格 | 专用（结构已知） |
| QQ | `com.tencent.mobileqq` | 原生底栏 | 专用（TabWidget / 钩子） |
| Instagram | `com.instagram.android` | 底部五格 | 几何 + 结构 |
| YouTube | `com.google.android.youtube` | PivotBar 四格 | 几何 + 结构 |
| 小红书 | `com.xingin.xhs` | 底部五格 | 几何 + 结构 |
| 闲鱼 | `com.taobao.idlefish` | 底部四格 | 几何 + 结构 |
| 淘宝 | `com.taobao.taobao` | 底部五格 | 几何 + 结构 |
| 拼多多 | `com.xunmeng.pinduoduo` | 底部四格 | 几何 + 结构 |
| 得物 | `com.shizhuang.duapp` | 底部四格 | 几何 + 结构 |
| 百度贴吧 | `com.baidu.tieba` | 底部五格 | 几何 + 结构 |

0.1.6 去掉了 Threads / Play 商店 / X / GitHub / Spotify：这五个整屏 Compose，原生底栏不是
View 节点、只能画一条替身底栏，图标取不到、和原生永远对不上。去掉之后十个宿主全是原生
View 底栏，几何识别直接认到真节点。

十个宿主在代码里只有**一份清单**（`src/com/aurora/dock/Hosts.java`）：设置页按它生成、
`scope.list` 和 `xposedscope` 按它写、注入按它放行。新增宿主时那份清单里加一行，
再把 `scope.list` 与 AndroidManifest 的 `queries` / `xposedscope` 同步一遍即可。
升级安装时**新加的宿主会自动勾上**（旧配置里没有的包按新增处理），自己关掉的不会被重新打开。

## 安装

1. 卸掉旧的 `wxglass` / `GlassDock More`；
2. 装这个 APK；
3. 打开 LSPosed → 模块 → 勾上 **Aurora Dock**。全新安装时十个宿主会按 `scope.list` 自动勾选；
   覆盖升级时有些 LSPosed 不会立刻刷新作用域，手勾一次 + 重启一次；
4. 把要用的 App 从最近任务里划掉再打开（模块更新后宿主进程不会热替换）。

## 设置

桌面 / LSPosed 里的 **Aurora Dock** 图标进入。Miuix 界面，底部悬浮玻璃 dock 三格：

- **宿主** —— 十个 App 各自一个开关（带各自的软件图标），外加「全部启用 / 全部关闭」；
- **外观** —— 文字标签、Dock 高度、图标宽度、左右留白、离底距离、玻璃透明度；
- **其它** —— 主题、日志（可看 / 导出 / 清空）、恢复默认。

宿主应用内部**没有任何设置入口**（微信「＋」面板、QQ 设置页里都不再插行），只有桌面图标这一条。

## 怎么认底栏

微信 / QQ 有自己的专用控制器。其余八个不写死类名（PivotBar / BottomNavigationView / 自绘 Layout 都有），
按几何 + 结构认：贴底、整宽、够矮、里面一排等宽可点格子。
宁可认不出来（保留原生底栏），也不会乱认（认错会把内容一起盖掉）。

## 构建

```bash
# 本地
./build.sh            # 需要 Android SDK 35+、Gradle 9.x、JDK 21
# 产物：out/auroradock-<version>.apk（用 keystore/aurora.jks 签名）

# 或者推到 main，GitHub Actions 自动编译并建 release
```
