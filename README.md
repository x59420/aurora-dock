# Aurora Dock

把底部导航栏换成液态玻璃 Dock 的 LSPosed 模块（十宿主版）。

仓库：[x59420/aurora-dock](https://github.com/x59420/aurora-dock) · 发行包在 [Releases](https://github.com/x59420/aurora-dock/releases)

玻璃的形状 / 模糊 / 折射 / 点击转发沿用 KernelSU `FloatingBottomBar` 那一套；点击仍然转发给宿主自己的原生导航项，模块不接管切换逻辑。

当前版本：**0.1.11**（versionCode 12，包名 `com.aurora.dock`）

> 包名是 `com.aurora.dock`，跟以前的 `wxglass` / `GlassDock More` 不是同一个应用。
> 装之前把旧的那些卸掉，否则 LSPosed 里会出现两个模块、抢同一批宿主。

## 0.1.11 的两处行为变化

- **折射回到 0.1.6**：玻璃采的就是胶囊背后那一块真实画面（不再把画面从上面挪一段下来）。
- **原生底栏让位**：底栏外层是竖排容器时，给底栏一个负的 topMargin，把它占的高度让给页面内容，
  内容就真正铺到屏幕最底 —— 玻璃背后是画面本身，不是窗口底色。底栏本身仍然透明、
  不响应触摸，交互照旧转发给宿主的原生 tab。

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

1. 卸掉旧的 `wxglass` / `GlassDock More`（旧包名，跟这个不是同一个应用）；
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
按几何 + 结构认，分三档：类名特征 → 容器形状（贴底、整宽、够矮、里面一排等宽格子）→
**子项排布**（不看容器多高，只看里面那排 3~6 个、同一行、贴屏幕下沿）。
认到就强制接管：原生底栏 alpha 归零、外层容器底色清掉、那一带的伴生层压掉，
玻璃是唯一露出来的那条；认不到才保留原生底栏（不乱认，认错会把内容一起盖掉）。

## 构建

```bash
# 本地
./build.sh            # 需要 Android SDK 35+、Gradle 9.x、JDK 21
# 产物：out/auroradock-<version>.apk（用 keystore/aurora.jks 签名）

# 或者推到 main，GitHub Actions 自动编译并建 release
```

## 0.1.6 改了什么

1. **宿主换血**：删掉 Play 商店 / X / Threads / GitHub / Spotify（整屏 Compose，底栏不是 View，
   虚拟底栏取不到真图标、和原生永远对不上）；加入小红书 / 闲鱼 / 淘宝 / 拼多多 / 得物 / 百度贴吧。
2. **YouTube / Instagram 挂上就收**：基线是在底栏还没布局时量的（空基线），首页自带的透明大容器
   被当成「整屏页面盖上来」。现在基线懒测量 + 跳过基线层 + 盖上来那层必须真画了东西。
3. **Instagram 底栏节点乱切**：分页把下一页摆在屏幕外（x = 屏宽），被当成新底栏接管；
   现在要求节点必须在屏幕内。
4. **微信长按拖动时文字 / 图标没颜色**：被拎起来那一颗的取样层用了正文色，深色玻璃上等于看不见；
   现在拖动时用高亮色（微信绿），正文色按宿主深浅色直接给。
5. **设置页 dock 拖动着色**：和 App 内同一套规则（高亮色 + 显式内容色）。
6. **另外八个宿主强制接管底栏**：以前只认「容器贴底、整宽、够矮」，套着一层整屏容器的底栏
   永远认不到。现在多一档「按子项排布认」——不看容器多高，只看里面那排（3~6 个、同一行、
   贴屏幕下沿）就接管；接管后原生底栏 alpha 归零、外层容器底色清到 6 层，
   跟微信 / QQ 是同一条路。
7. **QQ 点头像 / 列表右滑，Dock 闪一下就回来**：侧栏是压在底栏下面的一层，几何采样摸不到；
   改成按宿主的可见性事件记账（真的显示 ≥150ms 才算，关掉 400ms 缓冲），并补 DrawerLayout 钩子。
8. **日志版本号**：以前读的是手写常量（一直打印 0.1.3），现在读安装包自己的 versionName。
