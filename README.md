# Aurora Dock

把底部导航栏换成液态玻璃 Dock 的 LSPosed 模块（十二宿主版）。

仓库：[x59420/aurora-dock](https://github.com/x59420/aurora-dock) · 发行包在 [Releases](https://github.com/x59420/aurora-dock/releases)

玻璃的形状 / 模糊 / 折射 / 点击转发沿用 KernelSU `FloatingBottomBar` 那一套；点击仍然转发给宿主自己的原生导航项，模块不接管切换逻辑。

当前版本：**0.1.13**（versionCode 14，包名 `com.aurora.dock`）

> 包名是 `com.aurora.dock`，跟以前的 `wxglass` / `GlassDock More` 不是同一个应用。
> 装之前把旧的那些卸掉，否则 LSPosed 里会出现两个模块、抢同一批宿主。

## 0.1.13 改了什么

### 新增两个宿主

- **抖音 41.4.0**（`com.ss.android.ugc.aweme`）
- **快手 14.11.10**（`com.smile.gifmaker`）

都是原生 View 底栏，走同一套几何 + 子项排布识别；设置页和 LSPosed 作用域已经同步（现在 12 个）。

### 按你报的八条

1. **闲鱼「闲鱼 / 消息」tab 底色没去掉 / 小红书「市集 / 我」tab 底色没去掉 / 得物整片没去掉**
   让位（内容铺到底栏下面）之后，原来那套清扫是整轮跳过的 —— 而这几家的底色恰恰就是
   这时候露出来的。现在让位状态下也扫：底栏外层容器、导航栏那条占位层、底栏上沿的细条
   都照常清；同时把「是不是底栏这一带」的校验保留着，不会像 0.1.8 那样一口气压掉整屏。
2. **淘宝购物车 tab 采不到背景**
   胶囊正对的那一条如果是一整块纯色（购物车页面底部就是这样），采回来的图没有任何细节，
   玻璃看着就是"没背景"。现在连续 10 帧都判成纯色时，把取景**往上挪一个胶囊高度**再采
   （那里才是真实内容）；挪上去还是纯色就放弃，不会来回翻。日志里会打
   `背景采样: 这条是纯色，取景上移 Npx 再采`。
3. **拼多多「点我领券」一直闪**
   拼多多切 tab 时会自己把 `PddTabView` 短暂 GONE 一下，我们用「原生底栏被宿主隐藏」
   这条判据收 Dock，几百毫秒后又看到它回来 —— 就是那个闪。拼多多改成不看底栏可见性
   （进商品详情是新的 Activity，那条判据照旧管），闪就没了。
4. **得物 / Instagram 系统导航栏没透明**
   同上：让位之后整轮清扫被跳过。现在补一条「铺底后的导航栏清扫」，只认不滚动、不是内容的层
   （整屏宽、贴屏幕底、高度不超过导航栏三倍）。
5. **拼多多 / Instagram 去了底色但留一条长长的细线**
   新增「细线清扫」：屏幕宽度 60% 以上、高度不超过 6dp、落在底栏这一带（含上沿 20dp）
   的细条，有底色就摘底色、没有底色又不可点才压 alpha。列表 / 视频一律不碰。
6. **百度贴吧原生「＋」还在**
   那颗按钮的点击常常挂在外层容器上（自己 `isClickable()` 是 false），以前一律认不出来。
   现在「自己可点」或「爹可点」都算，尺寸和高度上限也放宽（凸出来的圆按钮）；
   认到之后连它那层小容器一起压掉。
7. **贴吧 / Instagram 长按拖动的高亮是绿色**
   宿主底栏是纯黑白灰时取不到强调色，以前落到主题的 `colorPrimary`，那是我们自己的通配色
   （正好是绿的）。现在先给宿主品牌色（贴吧蓝 / IG 粉红），选中块和高亮块也都用宿主的强调色，
   不再借主题色。
8. **Instagram 转发 / Reels 里点转发，Dock 不收起**
   以前只认「下半屏有输入框」才算换页，转发面板没有输入框。现在多一条：
   屏幕下半出现「分享到 / 转发 / 发送给 / 复制链接」这类文字，并且它上面压着一整页
   （整屏宽、占屏高 30% 以上、不是列表），两轮确认后就收。

只动了上面这些，其余页面 / 宿主的行为保持不变。

## 适配的宿主（十二个）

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
| 抖音 | `com.ss.android.ugc.aweme` | 底部五格（中间＋） | 几何 + 结构 |
| 快手 | `com.smile.gifmaker` | 底部五格（中间＋） | 几何 + 结构 |

0.1.6 去掉了 Threads / Play 商店 / X / GitHub / Spotify：这五个整屏 Compose，原生底栏不是
View 节点、只能画一条替身底栏，图标取不到、和原生永远对不上。

十二个宿主在代码里只有**一份清单**（`src/com/aurora/dock/Hosts.java`）：设置页按它生成、
`scope.list` 和 `xposedscope` 按它写、注入按它放行。新增宿主时那份清单里加一行，
再把 `scope.list` 与 AndroidManifest 的 `queries` / `xposedscope` 同步一遍即可。
升级安装时**新加的宿主会自动勾上**（旧配置里没有的包按新增处理），自己关掉的不会被重新打开。

## 安装

1. 卸掉旧的 `wxglass` / `GlassDock More`（旧包名，跟这个不是同一个应用）；
2. 装这个 APK；
3. 打开 LSPosed → 模块 → 勾上 **Aurora Dock**。全新安装时十二个宿主会按 `scope.list` 自动勾选；
   覆盖升级时有些 LSPosed 不会立刻刷新作用域，手勾一次 + 重启一次；
4. 把要用的 App 从最近任务里划掉再打开（模块更新后宿主进程不会热替换）。

## 设置

桌面 / LSPosed 里的 **Aurora Dock** 图标进入。Miuix 界面，底部悬浮玻璃 dock 三格：

- **宿主** —— 十二个 App 各自一个开关（带各自的软件图标），外加「全部启用 / 全部关闭」；
- **外观** —— 文字标签、Dock 高度、图标宽度、左右留白、离底距离、玻璃透明度；
- **其它** —— 主题、日志（可看 / 导出 / 清空）、恢复默认。

宿主应用内部**没有任何设置入口**，只有桌面图标这一条。

## 怎么认底栏

微信 / QQ 有自己的专用控制器。其余十个不写死类名（PivotBar / BottomNavigationView / 自绘 Layout 都有），
按几何 + 结构认，分三档：类名特征 → 容器形状（贴底、整宽、够矮、里面一排等宽格子）→
**子项排布**（不看容器多高，只看里面那排 3~6 个、同一行、贴屏幕下沿）。
认到就强制接管：原生底栏 alpha 归零、外层容器底色清掉、那一带的伴生层压掉，
玻璃是唯一露出来的那条；认不到才保留原生底栏（不乱认，认错会把内容一起盖掉）。

## 日志怎么用

LSPosed 里搜 `Aurora Dock`。出问题时有这几行能直接定位：

- `Dock:Dock 已挂上（<底栏类名> 宽x高 @x,y tabs=N）` —— 有没有认到底栏；
- `Dock:玻璃位置 Rect(...)（原生底栏 Rect(...)）` —— 位置对不对；
- `Dock:Dock 收起（<原因>）` / `Dock:Dock 恢复显示` —— 谁把它按下去的；
- `Dock:底栏底色摘掉 <类名>` —— 摘了哪一层的底色；
- `Dock:中间那颗原生按钮已去掉 <类名>` —— 贴吧 / 闲鱼 / 抖音 / 快手那颗「＋」；
- `背景采样: ... · 取景上移 N` —— 纯色页面自动上移取景。

## 构建

```bash
# 本地
./build.sh            # 需要 Android SDK 35+、Gradle 9.6+、JDK 21
# 产物：out/auroradock-<version>.apk（用 keystore/aurora.jks 签名）

# 或者推到 main，GitHub Actions 自动编译并建 release
```

## 0.1.12 及更早

- 0.1.12：底栏坐标读到 (0,0) 时整轮不动（不再一口气压掉整屏）；内容用负 bottomMargin 铺到底栏下面；
  透明整屏容器不算「页面盖上来」；底栏节点换人加校验；中间那格识别成「＋」；QQ 不再因为失焦收起。
- 0.1.11：折射回到 0.1.6；底栏让位让内容铺到屏幕最底。
- 0.1.10：设置页回到 Miuix；底栏底色改为直接摘除（含前景）。
- 0.1.9：设置页改纯原生 View；拖动高亮跟手；整合宿主。
- 0.1.6：宿主换血（删 5 个 Compose 宿主、加 6 个国内 App）；修 YouTube / Instagram 挂上就收、
  微信拖动着色、QQ 侧栏闪烁；强制接管底栏。

## 参考与致谢

玻璃渲染移植自 [tiann/KernelSU](https://github.com/tiann/KernelSU)（Compose + Miuix），
液态玻璃观感参考 [Kyant0/AndroidLiquidGlass](https://github.com/Kyant0/AndroidLiquidGlass)
与 [lengroo/pdd-LiquidGlass](https://github.com/lengroo/pdd-LiquidGlass)，
UI 组件用 [compose-miuix-ui](https://github.com/miuix-kotlin-multiplatform/miuix)。

仅供个人学习与非商业用途，详见 `LICENSE` 与 `NOTICE-KERNELSU.md`。
