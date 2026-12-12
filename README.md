# Aurora Dock

把 Android 应用的底部导航栏，换成一条**液态玻璃 Dock** 的 LSPosed 模块。

- 包名 `com.aurora.dock`
- 发行包：[Releases](https://github.com/x59420/aurora-dock/releases)
- 当前版本：**0.1.81**

玻璃的折射 / 模糊 / 内阴影沿用 KernelSU 的 `FloatingBottomBar`。
点格子转发给宿主自己的导航项，模块不接管页面切换，各家的功能一个都不少。

## 支持的应用

一共 17 个。作用域已写成静态清单，装上默认全选（个别 LSPosed 版本覆盖升级后要手勾一次 + 重启）：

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
| 京东 | `com.jingdong.app.mall` |
| 中国联通 | `com.sinovatech.unicom.ui` |
| 中国电信 | `com.ct.client` |

微信 / QQ 用各自的专用识别；其余按「屏幕下方 + 整宽 + 一排等宽格子」的几何认底栏。
认不到就保持原生，不会盖出一条假底栏。

抖音这一家不再用我们自己的页面适配，而是**直接编译进 LiquidTab 原版的
`DouyinPageController`**（连同 `DouyinControlMarginGuard` / `DouyinFeedCornerMasks`，
源码在 `src/io/github/offlineglass/hook/adapters/douyin/`），抖音的页面铺底、控件避让、
消息 / 团购 / 领券 / 相册 / 广告页判断全部按它那份执行。

## 两套策略

0.1.70 起：

- **全部宿主**都叠了一层 LiquidTab 移植（`LiquidTabPort`）——
  清原生底栏与外壳底色、放开容器裁剪、回收「原生底栏占位」的下边距 / 下内边距、
  600ms 一轮扫「底栏那一条」的整宽带底色的层。
  显隐仍按 0.1.51 的原则：只由原生底栏自己决定（另一个页面压上来 / 底栏不在原位 / 被整页盖住）。
- **抖音 / 淘宝 / 拼多多 / 闲鱼 / YouTube** 另外叠了 LiquidTab 各自的页面规则
  （`LiquidTabHosts`）：拼多多的聊天 / 领券页占位回收、闲鱼的 pager 页根与消息 Flutter 视口、
  YouTube Shorts 的 footer 回收。玻璃、dock、手势、点击转发仍然是我们自己的那套。
- **微信 / QQ** 保持各自的专用控制器，不进移植层。

## 安装

1. 装 `auroradock-<版本>.apk`（自签，覆盖升级签名一致）。
2. LSPosed 里启用模块，作用域确认勾上要用的应用。
3. 强停目标应用再打开。

Dock 没出来：先看 LSPosed 作用域，再去模块设置页「日志」导一份。

## 设置

桌面图标进设置，分三块：

- **宿主**：每个应用一行，单独开关
- **外观**：高度 / 图标宽度 / 左右留白 / 离底部距离 / 模糊强度 / 主题
- **其它**：日志（查看 / 导出 / 清空）、恢复默认

应用内没有任何入口。

## 图标

Dock 图标全部是模块自带的矢量，不抓宿主截图。一套线框、一套实心，
未选中跟玻璃内容色，选中和拖动高亮用该应用的品牌色。

## 0.1.81 改了什么

0.1.80 装上去底色还在 —— 因为 0.1.80（以及 0.1.56 以来的每一版）都只「铺一次」，
而铺底会被宿主写回。这一版补的是这个，不是参数。玻璃 / 图标 / 作用域（17 家）一行没动。

### 铺一次 = 等于没铺

`pullContentUnder` 干的事是给底栏外面那层内容容器套一个负的 `bottomMargin`，
让内容铺到屏幕最底、底栏那一带才有真像素。可拼多多的内容层每重排一次就把
`bottomMargin` 写回它自己的值 —— 我们铺完就再也不看，宿主一写回，那条底色立刻回来；
而 `pddPulledOnce` 已经是 true、同一页又不算「换页」，这一页再也不会补。

0.1.56 / 0.1.57 / 0.1.69 / 0.1.79 的「按页铺一次」全是这个下场：铺上那一两帧是好的，
过一会儿静悄悄失效 —— 所以「底色还在」不是路线错了，是补边距这一步漏了。

现在每轮（4 拍）先 `reapplyContentPull`：只在「当前边距 ≠ 该有的边距」时才
`setLayoutParams`，宿主没动过就一个字节都不写、不重排、不闪；真被写回了就当场补回去。
内容层整个被换成新实例时，`reapplyContentPull` 会把账清掉，1.2 秒后重新找一层铺。

### 加了判断用的日志

每 10 秒一行：`Dock:拼多多铺底状态 已铺=… 记账层数=… 页=…`；铺不成会单独报
`Dock:拼多多这一页铺不成底`。下次导日志就能直接断定是哪一种：

- 一行都没有 → `takeOverBand` 根本没进拼多多这条分支（作用域 / 版本没生效）；
- `已铺=false` 一直不变 → 底栏外面找不到够大的内容层（铺底这条路对这一页无效）；
- `已铺=true` 但底色还在 → 色层在内容层**上面**（外壳 / 覆盖层），铺底治不了它，
  得改清扫那条路。

## 0.1.80 改了什么

和 0.1.69 逐句对了一遍拼多多那条路（`takeOverBand` → `pddTakeOverBand`），
补齐两处只差在拼多多这条路上的东西。玻璃参数 / 图标 / 作用域（17 家）/ 其它宿主一行没动。

### 1) 多多视频那一页又会被铺底（画面被拽长）

0.1.69 在铺底之前先拦一道：`hidesInVideo(pkg) && onVideoTabOf(...)` → `restoreContentPull` 后直接返回。
0.1.79 把铺底接回来了，但这道拦截只留在 `takeOverBandLegacy` 里，而拼多多不在
`legacyLayout` 名单 —— 于是多多视频那一页照样被套上负底边距，视频画面被拉长一截。

现在按 0.1.69 原样补回 `pddTakeOverBand` 开头。顺带把「这一页已铺」的账清掉：
从视频格退回首页时内容容器常常还是同一个实例（pageKey 不变），不清账就永远不再铺，
首页底色又回来了。

### 2) 铺底不再被「每 4 拍还原」抵消

0.1.69 的顺序是 `restoreLayoutPulls(h)` → 再判断要不要铺。可 `restoreLayoutPulls`
会把刚铺的边距还原、`contentPulled` 归 false，而 `pddPulledOnce` 已经为 true、
同一页又不算 newPage —— 结果就是**铺一拍就被还回去、这一页再也不补**。
0.1.69 的底色其实是别的清扫在管，这条铺底当时是空转的。

0.1.80 起铺成就留着（拼多多不再进那条 `restoreLayoutPulls`），只在两个点名不许动的页面还原：
- 多多视频（上面第 1 条）；
- 领券 / 错过等一年那一页（`restoreCouponPage` 已经会还原）。

### 验证

- 只在源码层核对完，未做真机验证。
- 装上看：拼多多首页 / 聊天 / 个人中心底色是否消失、多多视频画面是否还下沉、
  领券页是否还闪。日志关键字：`Dock:拼多多这一页铺一次底`、`Dock:内容铺到底栏下面`。

## 0.1.79 改了什么

拼多多底色 + 领券页闪烁。玻璃参数 / 图标 / 作用域（17 家）一行没动。

### 底色：真正回到 0.1.69 那条路线

翻 0.1.69 的代码（`65ab83f`）对比出来的结论：那一版拼多多能去底色，靠的**不是清扫**，
是 `takeOverBand` 里的「按页铺一次底」——`pullContentUnder(force)` 把内容层铺到底栏下面，
底栏那一带才有真像素。0.1.73 撤掉整条让位之后，这段只剩在 `legacyLayout` 的
`takeOverBandLegacy` 里，而拼多多不在那个名单 —— 也就是说从 0.1.73 起，拼多多这条路
**一次都没跑过**。所以无论怎么加强清扫，底下那条纯色都还在。

这一版按 0.1.69 原样接回来（`pddTakeOverBand`）：每页只动一次布局（换页才再铺），
领券 / 错过等一年那一页整页跳过。另外补三样只动像素、不动布局的：
- 照 `PddNavigationState.suppressNativeChrome` 把 `PddTabView` 整棵 alpha 归零、背景 / tint / 前景全摘，
  `MainFrameContainerView` 和再上一层的背景一起摘（日志会写清是哪一层）；
- `killBandHard` / `clearBottomBandBgs` 接进拼多多的最小清扫分支（0.1.78 只改了名单，那条分支提前 return，等于没改），1 秒一次，只摘背景；
- 逐帧守卫放行「只装着底栏的包装容器」。

### 领券 / 错过等一年那一页的闪

0.1.49 的整页冻结只挡住了 200ms 轮询那一路，**逐帧守卫漏在冻结之外**：`onPreDraw` 每两帧
按几何把底栏那一带整宽薄层的背景摘一次，而这一页是 RN 渲染、每帧重建实例 ——
摘一次宿主重绘一次。现在冻结覆盖到逐帧守卫，这一页一个字节都不碰；判据也加固成三条
（文字含券 / 五格第 3 格 / 页面出现「错过等一年」），日志带上命中的是哪一条。

## 0.1.78 改了什么

拼多多两条。玻璃参数 / 图标 / 布局 / 作用域（17 家）一行没动。

1. **底色回到「去掉了」的那一版。**
   拼多多那条底色是「和底栏同框、自己画 ColorDrawable」的兄弟层，普通清扫会因为挂在
   列表 / 分页里被跳过。现在把它放进按几何的硬扫名单（`Hosts.bandHardClear`），
   同时放行「只装着底栏的包装容器」（`Hosts.bandColorFix`）—— 两条都只摘背景 drawable，
   不动子 View、不改布局，所以不会把页面顶得重排（闪的根子是改布局）。

2. **「错过等一年」那一页一直闪 —— 找到真凶了。**
   0.1.49 起这一页有「整页冻结」：200ms 轮询那条路确实停了。但**逐帧守卫没停**：
   `onPreDraw` 里每两帧按几何把底栏那一带的整宽薄层背景摘一次，而这一页是 RN 渲染、
   每帧都在重建实例 —— 摘一次宿主重绘一次，屏幕上看就是一直闪。
   现在冻结覆盖到逐帧守卫（`stripGuardOn`），这一页一个字节都不碰。
   另外冻结判据原来只认「选中格文字含券」，读不到就退 `shownSelected == 3`（那是聊天）；
   拼多多的选中态经常读不到，于是冻结从未生效。现在三条判据：
   文字含券 / 五格里第 3 格（下标 2）/ 页面里出现「错过等一年」专属文案（1 秒探测一次）。
   日志会打出命中的是哪一条：`Dock:拼多多领券页已整页退回原生（…；判据=…）`。

## 0.1.77 改了什么

三条，都是「照搬了却没生效」的收口。玻璃参数、图标、布局、作用域（17 家）一行没动。

1. **抖音：控制器终于被驱动起来了。**
   0.1.76 只搬了 `DouyinPageController` 本体，没搬上游驱动它的两样东西：
   - **每帧**：上游在 `GlassHostLayout#onPreDraw` 每帧调 `update`，我们只在
     `LiquidTabPort.maintain` 里 400ms 一次，抖音每帧的动画写入根本追不上。
     现在 `DouyinBridge` 自己挂 `OnPreDrawListener`（控制器内部仍按 32ms 节流）。
   - **高度**：控制器的清除线是 `root.height − barHeightPx`，上游传玻璃高度，
     我们传的是原生底栏高度（矮 20~30px），控件和铺底都差那一截。
     现在由 `GlassDockController` 把玻璃上沿写进去，桥接层折算成同一个语义。
   - 整条链路现在有日志：挂载、清除线变化、每 5 秒心跳、异常（只记一次）。

2. **闲鱼：消息 / 我的 两页的底色回到 0.1.69 的效果。**
   根因是 0.1.76 把闲鱼放回「底栏高度归零 + 内容铺底」之后，底栏布局高度每轮被写成 0，
   `nativeRow` / `bar` 都量出 0，`xianyu()` 里 `if (reserve <= 0) return;` 一挡，
   `releaseXy` 那整套（消息页 Flutter 视口、我的页页根 padding、首页列表边界）一次都没跑。
   现在用归零前的 `barOrigH` 兜底，位置保持 0.1.76，去底色回到 0.1.69。
   padding / bottomMargin 的比较也加了 2px 容差。

3. **闲鱼中间的「卖」点不动了 —— 恢复原生点击。**
   同一根因：底栏压扁之后只在壳这棵子树里找 `post_wrapper` 常常拿不到，拿不到就返回 false，
   落到「按原生格子点中间那一格」，而发布键不在格子里。
   现在：壳里找不到就从整棵窗口树里找；找到后 `performClick`，宿主挂的是
   `OnTouchListener` 时补一次本地坐标的按下/抬起；还认不到就按窗口坐标从根上发一次，
   落在「卖」那一格中心，交给宿主自己的命中检测 —— 依旧只发一下，不补点、不翻页。

## 0.1.76 改了什么

用户 9 条。除点名的地方外，玻璃参数、图标、点击转发一律没动。

1. **百度贴吧回到 0.1.70**：退出 0.1.75 才加的「通用移植层」（窗口链拉伸 + 导航栏 inset 归零），
   并恢复 0.1.70 的「内容给底栏让位」。那一层正是把 Dock 一路拽到手势条上的原因。
2. **淘宝回到 0.1.71**：购物车 Weex 视口的内边距恢复「选中格 == 4 才写」这道门票；
   同时停用 0.1.73 加的第二份同功能实现（两边各写一次，结算栏被顶了两次）。
3. **闲鱼回到 0.1.70**：恢复底栏高度归零 + 内容铺底的让位路线（Dock 位置 / 底色按那一版）。
4. **小红书回到 0.1.70**：同样退出 0.1.75 的通用移植层，恢复让位。
5. **京东只有三格**：这家底栏是固定五格，接管那一轮有两格还没铺出尺寸就被读成不可见。
   现在读少的格数按声明补齐（五格等分画、点击也按五格比例转发）。
6. **阿里云盘 / 中国电信 / 中国联通 / 番茄小说的底色**：
   ① 电信 / 联通以前根本没进「底栏硬扫」和「逐帧守卫」，这次补上；
   ② 逐帧守卫生效范围从「没有子 View 的叶子」放宽到「只装着底栏的包装容器」（孩子 ≤ 4、
      高度不超过底栏 1.4 倍）—— 这几家的底色正是那层包装容器画的；
   ③ 仍然只摘背景 drawable，不动 alpha、不动子 View，内容不会少一块。
7. **取消 Spotify**：常量、设置页、作用域、`queries`、图标表、虚拟底栏入口全部摘掉，
   现在是 17 个宿主。
8. **抖音直接换成 LiquidTab 原版**：我们那份 `LiquidTabDouyin` 整个删掉，
   改成原样编译它们的 `DouyinPageController`（只包了一层 Java 桥接），
   页面规则、控件避让、广告页 / 相册页 / 消息页 / 团购页 / 领券页判断全是它那份。
   我们的玻璃比原生底栏高，所以把玻璃上沿折算成等价底栏高度传进去，控制器本身没改。

## 0.1.75 改了什么

用户第 1、2 条：九家的「底栏 / 底色」还没压透明，抖音控件仍然下沉、显隐也没搬过来。

**先承认一件事：移植层以前只搬了六家。** `LiquidTabHosts.apply()` 里只有拼多多 / 闲鱼 /
YouTube / 抖音 / 淘宝 / 番茄 —— 用户点名的九家里，**小红书 / 贴吧 / 阿里云盘 / 中国电信 /
中国联通 这五家根本没进这一层**，走的是旧的几何清扫。所以别人那边去掉了、这边去不掉。

这次补上的就是这五家：

| 来源 | 做法 |
| --- | --- |
| 小红书 —— `xhs/XhsAdapter.kt#prepareContentForInstall` | 把 `android.R.id.content` 的**导航栏 inset 归零**（只动 `navigationBars`，状态栏 / 刘海 / 输入法一个字节不碰），宿主自己把内容铺到导航栏下面 |
| 百度贴吧 —— `tieba/TiebaNativeChrome.kt#removeTiebaNativeTabInset` | 沿底栏祖先链把「比屏底短一截」的容器拉满（`paddingBottom=0` / `bottomMargin=0` / `height=MATCH_PARENT`），并且**只在几何签名变化时做一次** |
| 阿里云盘 / 中国电信 / 中国联通 | LiquidTab 没有这三家，但结构与贴吧同类，走同一条通用路径 |

关键在「只在几何签名变化时做一次」：LiquidTab 的注释写得很清楚，宿主滚动 / 换主题时会
重写底栏布局，如果每轮都改 margin/height 就等于一直喂它重排 —— 玻璃上下跳、页面闪。
这也是前面几版「一改就闪、一闪就回退、回退底色又回来」的死循环。

**抖音（第 2 条）**

- 控件抬升基准从「原生底栏上沿」改成「**玻璃上沿**」。玻璃是浮在底栏上面的一条，
  底栏上沿比玻璃上沿低（日志：玻璃 top 2538 / 底栏 top 2613）——按底栏抬，
  控件仍然落在玻璃里，看着就是「还是下沉」。
- `onLeaving()` 对抖音直接返回：LiquidTab 的抖音适配 `pageAllowsNavigation` 恒为 true、
  没有「提前收」这一手。以前每次开二级页先收一下，Intent 没起来再自愈放回来 = 闪。

玻璃参数、图标、点击转发、微信 / QQ / YouTube 一行没动。

## 0.1.74 改了什么

新增三个宿主（都走「只压原生底栏像素、页面零改动」这条统一路线）：

| 应用 | 包名 | 底栏 |
| --- | --- | --- |
| 京东 | `com.jingdong.app.mall` | 五格：首页 / 逛 / 消息 / 购物车 / 我的（`MainFrameActivity`，id `tg` / `fl`，品牌色 `#E2231A`） |
| 中国联通 | `com.sinovatech.unicom.ui` | 营业厅五格：首页 / 服务 / 发现 / 商城 / 我的 |
| 中国电信 | `com.ct.client` | 营业厅五格：首页 / 服务 / 商城 / 消息 / 我的 |

京东按 LiquidTab 的 `jd` TargetSpec 对齐（包名、Activity、id 提示、五格文字、品牌色）；
联通 / 电信没有现成参照，走通用识别（屏幕下方 + 整宽 + 一排等宽可点格子），
文字兜底如上表，真实文字优先。

同步的地方：`Hosts` 常量 / `ALL` / `LABELS` / `tabs` / `tabLabels` / `accent` /
`categoryOf` / `sortKey` / `desc` / `shortName`、`HostIcons.byHost` 图标表、
`scope.list`、清单 `queries` 与 `xposedscope`。设置页由 `Hosts` 生成，自动多出三行。

装完去 LSPosed 里把这三个新 App 勾上（新增作用域框架不会自动补勾），再强停一次对应 App。

## 0.1.73 改了什么

用户 8 条 + 两处补充（「评论框不是抬高，是压掉背景」「按它的源代码全搬过来」）。
玻璃参数（模糊 / 折射 / 高光 / 圆角 / 高度 / 留白）一个都没动。

**核心：整条「让位」路线下线。** 参照实现只有一条原则 —— 原生底栏留在原位
（尺寸、层级、padding、insets 全不动），`alpha = 0` 把像素压掉，玻璃叠在上面，页面不动。
我们以前按宿主分别开「让位」（底栏高度归零、负 topMargin、内容负 bottomMargin、
列表 paddingBottom 归零、导航栏补铺），每一样都在改宿主布局，于是阿里云盘下沉、
抖音控件和评论框位置错、拼多多整页闪、结算栏被顶下去。
现在 `zeroBarHeight()` 恒 false、`noContentPull()` 恒 true，`takeOverBand()` 只负责还原。

- **闲鱼「卖」点一次弹两次**：改成直发 —— 中间那颗找 `post_wrapper`、其它格找
  `indicator_itmes` 的第 index 个，一次 `performClick`，不补点；同时把 `id_indicator`
  那层外壳 `alpha = 0`（底色 / 分隔线 / 发布键都挂在它上面），四个命名导航表面摘背景。
- **淘宝购物车结算栏**：第 4 格时给 `icart_weex_root_view` 留底部内边距 =
  视口底边 − 玻璃顶边，离开还原。Weex 场景平移内部 View 无效。
- **拼多多 dock 变高 / 抖音控件被挡**：删掉 `applyGeometry` 里
  「胶囊高度 = 原生底栏高度（上限 96dp）」那一整段。玻璃高度只认设置值。
- **底色**：照 `suppressNativeBottomChrome` 搬结构化清扫 —— 底栏 → parent →
  parent.parent → 再上一层，逐层清背景，同宽兄弟装饰压 alpha；
  整页高度的容器 / content / decorView 一律不碰（防止扒掉整页露黑）。

## 构建

```bash
# 需要 JDK 17+、Gradle 9.6+、Android SDK 37
curl -fsSL -o libs/api-82.jar https://api.xposed.info/de/robv/android/xposed/api/82/api-82.jar
gradle assembleRelease
# 产物：app/build/outputs/apk/release/app-release.apk
```

签名用 `keystore/aurora.jks`，密码取环境变量 `AURORA_KEYSTORE_PASSWORD`。

CI 在 GitHub Actions 上跑同一套流程，打 tag 自动发 Release。

## 说明

- 只在本机运行，不联网。
- 所有宿主改造都在进程内通过 LSPosed 完成，不改 APK、不动系统分区。
- 各版本改动看 [Releases](https://github.com/x59420/aurora-dock/releases)。

## 许可

见 `LICENSE`。玻璃渲染部分基于 KernelSU 的 `FloatingBottomBar`（见 `NOTICE-KERNELSU.md`）。
