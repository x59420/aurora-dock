# Aurora Dock 状态

## 当前版本
**0.1.41（versionCode 41）**，包名 `com.aurora.dock`，签名 34d880…e37d（同一把，可直接覆盖安装）。

## 本轮（0.1.41）改了什么

用户 5 张标注图 + 日志 `aurora-log-1209-2254.txt`（311 行）对着查，只动下面这几处。

### 0. 共用根因：200ms 轮询只能「发现」，拦不住「刷回 → 立刻画出来」
新增 `SelfMask.enforceFrame()`，挂进 `onPreDraw`：这一帧还没画，先把登记过的层
（`ORIGINAL_BG` / `ORIGINAL` / `ALPHA_KILLED`）的 background / foreground 再摘一遍、
alpha > 0 的再压回 0。宿主下一帧又刷回来也无所谓，下一帧还在同一位置压住。
用复用缓冲（`FRAME_BG` / `FRAME_ALPHA`）逐帧跑，不 new 列表。
**微信 / YouTube 不加这一刀**（`ensureGuard` 里按包名排除）—— 这两家上一版已经很好，
不去压它们的还原时机。
→ 拼多多的整页闪、清洁后被刷回来的底色，根子都是这里。

### 1. 拼多多「点我领券」一直闪
`reclearBackgrounds` 里删掉「认输」这条路径（`GIVE_UP` 不再登记）：
以前连续两次刷回就永久放弃摘 ---------- 底色留着；现在整宽的一条改压 alpha，
其余交给 `enforceFrame` 每帧压住。日志新文案：
`SelfMask:这一层每帧刷回底色，改压透明（不闪了）` / `改成绘制前压住`，同一层只打一次。

### 2. 小红书 / 番茄 / 阿里云盘 底部那条底色
- `clearBottomBandBgs`：高度上限 `band*2.6 / 110dp` → `band*3.2 / 140dp`；
  budget 900→4000、名额 12→40（小红书那条 211 高的纯色条排在一堆祖先层后面，
  以前名额被前面几层吃光，压根轮不上）。
- 新增 `bareStrip` 判据：没有子 View、整宽的一条，不管类名里带 `list/player/video`
  都认（内容区必有子节点）—— 小红书 `View 1280x211@2561,2772 子=0` 就是它。
- 番茄小说并进 `forceBandClear`（底栏及以下整条一起清）。
- 番茄在日志里一行 `[番茄小说]` 都没有 = 宿主没被注入，需在 LSPosed 作用域勾上
  「番茄小说」（设置页「我的应用」里也能看到它进没进）。见「待用户确认」。

### 3. 贴吧中间那颗「＋」
日志里几十行 `中间那颗原生按钮已去掉 TbImage 42x42`，外面那块板一次没被碰过。
根因：`if (effectiveAlpha(action) <= 0.02f) return;` —— 图压住之后整段清扫就 return 了，
外层链和「中间底板」只在第一次跑，而第一次布局还没稳、矩形量不准。
- 改成：图压住了也继续跑外层链 + 底板清扫，只是不重复压它。
- `maskCenterBlock`：minSide 40→34dp、maxSide 170→230dp（贴吧那块蓝板比里面 42 的图大得多）、
  budget 900→3000、名额 6→10；命中后往上再找 2 层外壳（≤1.9 倍、同中线、仍在窗口内）一起压，
  免得留一圈阴影淡边。

### 4. 删掉三个宿主
Google Play / Threads / GitHub 从 `Hosts.ALL` + `LABELS` 摘掉，`needsVirtual()` 恒 false，
`tabs()` 里三条分支删掉，`queries` / `xposedscope` / `scope.list` 同步移除 3 行，
设置页与图标顺序表跟随 `ALL` 自动少三个（常量与 `X.equals(pkg)` 分支留着避免连锁编译错误）。
当前 11 个宿主：微信 / QQ / YouTube / 小红书 / 淘宝 / 拼多多 / 得物 / 百度贴吧 / 阿里云盘 /
腾讯先锋 / 番茄小说。

### 5. 交付物：iOS 微信 8.0.81 新版底栏图标（自绘）
`wechat-8.0.81-tab-icons.zip`：微信 / 通讯录 / 发现 / 我 各两套（线框 + 实心），24 网格、
描边 1.85、圆头圆角、实心版挖空用 mask，附深色底预览。App Store 包是加密的，没法直接从
IPA 里抠图，这 8 个是按 iOS 新底栏的设计语言一比一自绘的。

### 待用户确认
- 番茄小说（`com.dragon.read`）日志里零行 = 没注入。请在 LSPosed 里确认作用域勾了它，
  再打开一次抓日志。
- 阿里云盘是「让位宿主」（底栏会被宿主挪走），只保持透明；本轮没有新的几何改动。

### 已排除过的方向（0.1.41 追加）
- 不是「名额/预算不够」导致小红书漏扫 —— 是上限 2.6 倍 + 名额 12 一起吃掉了，两条都改。
- 不是 `bandSane` 拦掉了 211 那条（它在 `contentPulled` 分支里也走）。
- 贴吧「＋」不是 `maxSide` 单条限制 —— 真正原因是最外层那句 early return。

## 上一版（0.1.40）改了什么

日志两份（`aurora-log-1209-0938`、`aurora-log-1209-1235`）对着代码查的，只动下面这几处。

### 1. 小红书「还有一层底色」
- 日志铁证：`SelfMask:这一层每帧刷回底色，这一页不再摘（避免页面一直闪）（TabBarView）`。
  以前遇到宿主每帧刷回底色就**认输**，这一页再也不摘 —— 底色就永远留着。
- 现在：整宽的一条不再摘背景，直接 `alpha → 0`（宿主重设 background 管不到 alpha），
  并且每轮复查 alpha。
- 新增 `maskBarTwins`：和底栏**同一个矩形**的兄弟层（日志 `View 1280x211@2561,2772`）直接认，
  不再逐层猜谁画的。
- 让位（contentPulled）时补一条：只压底栏自身的 alpha（内容在下面一层，动不到）。
  安全阀：底栏高度 ≤ 屏高 32%、不是滚动容器、子树里没有视频表面；玻璃收起时还原。

### 2. 小红书 / 贴吧中间「＋」不触发原生逻辑
- 根因：以前只点「认到的那颗」，日志里是 `AppCompatImageView 65x65` —— 装饰图。
  小红书的发布逻辑在 TabBarView 自己那条触摸链上。
- 现在：先点底栏中间那一格（原生路）→ 420ms 没反应再点被压掉的那颗 → 还不行按比例送
  按下 / 抬起。
- 贴吧原生＋残留：外层判据 2.4 → 2.8 倍、高度上限 1.6 → 2.2 倍；新增 `maskCenterBlock`
  按几何压「屏幕中线附近、四四方方、带底色」的底板（最多 6 层）。

### 3. 拼多多「点我领券」一直闪
同 1 的根因：以前摘背景 → 刷回 → 认输。现在改压 alpha，不来回。

### 4. 阿里云盘底色
- 日志 `View 1280x163@2524,2687 bg=ColorDrawable` 与底栏完全同框 → `maskBarTwins` 命中。
- 让位宿主压底栏自身 alpha（以前 `wipeBand` 在 contentPulled 时整段跳过）。

### 5. 新增三家宿主
Google Play `com.android.vending` 50.2.11 / Threads `com.instagram.barcelona` 458.0.0 /
GitHub `com.github.android` 1.287.0。三家整屏 Compose → 虚拟底栏（ComposeProbe 读语义树）。
`Hosts.java` / `scope.list` / `xposedscope` / `queries` / 设置页 / README 同步 14 个。

### 已排除过的方向（别重复走）
- 拼多多的闪不是「判据误收 Dock」：`stickyDisplay` / `noContentSwap` / `coversBarHides` 早就关了。
  日志里收 / 放是干净的，闪来自底色清扫那一路。
- 小红书不是「底栏自身遮罩没压」：wipeBand 在 contentPulled 时根本不跑，所以压不到。

## 本轮（0.1.37）改了什么

用户点名 8 条，只动这 8 条相关的地方，其它（玻璃参数 / 模糊 / 折射 / 圆角 / 手势 / 点击转发 / 微信 / YouTube）一行没碰。

### 1. 百度贴吧
- **中间那颗＋**：以前是画在玻璃**上面**的一块 0.96 格宽 × 0.94 玻璃高的大实色方块（日志里
  `玻璃位置 Rect(78,2538-1202,2746)` → 一块 216×195px 的块）。现在它就是一格：26dp 圆角块 +
  白加号，画在这一格的内容里（`IsoOverlay` 的 item 里），和图标同一个位置，不再是浮层。
- **原生＋**：`maskCenterAction` 原来只压「可点的那颗图」，而贴吧的＋是「可点容器 + 图片 +
  阴影层」，1.8 倍的尺寸限制又刚好卡住外层 → 用户看到「原生＋还在」。现在从这颗按钮往上
  连压四层（每层都要求还在这一格中间、不超过上一层 2.4 倍、不超过半屏宽）。
- **位置太低**：贴吧把内容画到物理屏底，导航栏 insets 读出来是 0，于是「离底部 8dp」变成离
  **屏底** 8dp（日志 Dock 底边 2746 / 屏底 2772；小红书同一时刻 2681）。现在 insets 为 0 时
  按手势条高度（≤20dp）兜底，并且可见区底边与「屏底 - 导航栏」取小 —— 和其它宿主同一个高度。
- **三个 tab 的实心「填充满」**：以前没内建矢量的宿主会去抓宿主底栏那一格，抓到一套时另一套由
  `ShapeKit` 把轮廓内部灌实 → 整块实色、孔洞全糊掉。现在**能自绘就一律自绘**（HostIcons 一套
  线框一套实心，同一份几何），不再灌色。

### 2. 小红书
- 中间那颗＋同上：改成一格里的 26dp 圆角块，不再是一整块盖在玻璃上的红方块。
- 底色：`clearBottomBandBgs` 的「低」判据从「底边 ≥ 屏高 90%」改成「贴着底栏自己的底边」；
  新增 `sweepBarGapStrip`：底栏底边到屏幕底那一条（导航栏 / 手势区）上的整宽底色；
  铺底分支下这两条都会跑。

### 3. 拼多多「点我领券」一直闪
日志现场：
`SelfMask:这一层每帧刷回底色，暂停摘除 8 秒（View）`，每 14 秒一轮 —— 停手 8 秒后接着摘，
所以闪完一阵又闪。现在按「我们摘完它多快回来」判：1.5 秒内又刷回来 = 它在逐帧重设，
连续两次就**永久认输**（这一页不再碰这一层），只闪一下就停。

### 4. 腾讯先锋
- 新增手柄形状（`HostIcons.GAME`），第二格「游戏」不再借用播放框；线框 / 实心同一份几何。

### 5. 阿里云盘底色
- `clearBottomBandBgs` 底边判据放宽（见上）；新增 `sweepBarGapStrip`：
  阿里云盘底栏 `Rect(0,2524-1280,2687)` 没贴屏底，底下 85px 是宿主自己铺的色，现在单独扫。

### 6. 新增番茄小说（7.4.7.32）
包名 `com.dragon.read`。作用域 / 清单 queries / xposedscope / 设置页 / 图标顺序表全同步：
书城 / 书架 / 短剧 / 我的（真实文字优先）。新增 `HostIcons.BOOK`（两套几何一致）。

### 7. 「获取日志」开关没用
两个真问题：
- 落盘端 `LogReceiver` 不认开关 —— 宿主进程里还留着上一轮打开时的 verbose，日志照样写进文件；
  现在关了直接丢弃。
- 关掉开关时不清文件 —— 再点「获取日志」读到的还是上一轮那一整份；现在关掉就清空。
- QQ 控制器以前没有 `DockPrefs.syncFromModule`（只有微信有），冷启动时设置读的还是旧值；
  现在 QQ 也每 2 秒同步一次。

### 8. 其它
没动。

---

## 本轮（0.1.36）改了什么

只动用户点名的五件事 + 新增三个宿主，其余一律没碰（玻璃参数 / 模糊 / 折射 / 圆角 / 透明度 / 图标取图链路）。

### 1. 淘宝点「视频」tab 后不收
`tick()` 里 `if (h.paused) { … return; }` 这一支：主界面被 pause 掉之后直接 return，
玻璃就留在压上来的那一页上。日志现场是「心跳 显示=1 暂停=1 原因=原生底栏被宿主隐藏」。
现在补 `sameAppPageInFront()`：压在上面的是**同一个 App 的另一页**就收起；
回桌面 / 最近任务（别的包在最上面）不收起 —— 任务卡片还要用这一帧。

### 2. 拼多多「点我领券」一直闪
`Hosts.stickyDisplay(PDD)` = 显示优先：
- 几何判据失败（底栏被重建 / 高度瞬间 0）→ 保持当前状态，不收
- `barCoveredByFullPage` / `leftSheetOpen` / `contentPageSwapped` / `contentReplaced` /
  `hasShareSheet` / `bottomSheetOpen` 全部不参与
- 只剩「最上面是另一个 Activity」「整屏视频（多多视频那一格）」两条硬信号

### 3. 小红书底色
- 铺底（`contentPulled`）分支以前整段跳过模糊层清扫 / 层清单，现在补上 `sweepBlurEverywhere`
  与 `dumpBandLayers`
- 新增 `punchBandTopPaint()`：底栏这一带取 15 个点，看每点最上面那层；如果是「贴住这一带底部、
  宽 ≥85% 屏、带背景、不是内容/视频/图片/文字/滚动容器」就把背景摘掉（只摘 drawable）
- `clearBarSelfBg()` 补一条：高度超过上限、但确实是底栏祖先在自己画纯色底的（日志里的
  `IndexView 1280x2772`）也摘；窗口根 / 根的直接子层 / 高过 98% 屏的不碰

### 4. 小红书中间那颗＋
- 点击：`tapMaskedCenter()` —— 先把被压成 alpha=0 的原生红圆＋临时还原，再按最深命中点送
  DOWN/UP，点完 400ms 再压回去（宿主命中检测会跳过 alpha≈0 的层，这是 0.1.30 那轮踩过的坑）
- 画法：`inlinePlus` 加入小红书 → 渲染层画成「整块实色圆角块 + 白加号」，颜色固定品牌红
  （贴吧那颗＋同款画法，替换掉 0.1.35 的玻璃材质 + 染色加号）

### 5. YouTube 显隐
- `Hosts.ignoresBarVisibility` 里去掉 YouTube：PivotBar 在播放页 / 频道页 / 搜索页是真的 GONE，
  以前当「转场闪一下」于是 Dock 硬留着。转场抖动交给 `hostShowsDock` 的连续 4 轮（≈800ms）去抖
- `contentPageSwapped` 增加 `isPlayerLayer()` 过滤：`InlineTimeBarWrapper` / player / surface /
  timebar 这类播放器层不再算「内容区换成了新的一页」（日志里那条 4/4 就是它）
- `GenericEntry.hookPopups`：show 那一帧量不到尺寸不再无条件记账（YouTube 小气泡误报源），
  改成等两帧再量；判定也收紧成「整宽 + 够高」或「又宽又高」

### 6. 新增三个宿主（强行替换）
官方包解析确认：

| App | 包名 | 版本 | 底栏 |
| --- | --- | --- | --- |
| 百度贴吧 | `com.baidu.tieba` | 22.15.5.0 | 五格，中间＋是实色块 |
| 阿里云盘 | `com.alicloud.databox` | 6.22.0 | `menu/bottom_nav_menu`（服务端下发，格数不固定） |
| 腾讯先锋 | `com.tencent.gamereva` | 7.9.0.7001506（用户装 7.10.x） | 自绘 LinearLayout（TextView + ImageView + MsgView 角标） |

同步的地方：`Hosts.ALL/LABELS/tabLabels/tabs/accent/desc/shortName/forceBandClear`、
`app/resources/META-INF/xposed/scope.list`、清单 `queries` 与 `xposedscope`、设置页（由 Hosts 生成）、
`HostIcons.byHost`（新增 FOLDER / PHOTO 两种自绘形状 + 文件/相册/游戏的文字语义）。
三家都进 `forceBandClear`：原生底栏 + 底栏及以下底色一起清。

## 已知未验证
- 仍然没有真机：本轮是本地 `assembleRelease` 通过 + 产物逐项核对
  （versionName 0.1.36 / versionCode 36、十个作用域、dex 里三家新包名都在、签名同一把 34d880…e37d）。
- 小红书底色这轮加的是「点位法 + 高个祖先」两道，如果还在，日志里现在会多出
  `Dock:底栏带层 …`（铺底状态下也会打）和 `Dock:底栏压着的纯色层 …`，按类名就能直接点杀。

## 0.1.39（2026-12-09）
- 番茄小说图标：新增 SHELF（书架）、COIN（赚钱/福利，硬币 + ￥）、DRAMA（短剧，竖屏 + 三角）；
  byText 增加「短剧/剧场/追剧」「赚钱/福利/金币/红包/领钱/奖励/任务」；byHost 番茄兜底改为
  BOOK / SHELF / DRAMA / PERSON（5 格再加 COIN）
- 0.1.38：purgeBandCompanions() 每轮把和底栏同几何的伴生层 alpha 压 0（快手/淘宝/贴吧/阿里云盘/拼多多
  那条闪的深色底）；两颗「+」从 Text 改成 Canvas 绘制（十字居中）
- 构建：本机 gradle 是 8.13，AGP 9.4.1 要 ≥9.6，改用自带 .toolchain/gradle-9.6.0 编译
- 验证：assembleRelease 通过；versionName 0.1.39 / versionCode 39；签名证书与旧版同一把
  （34d880...e37d，DER 逐字节比对一致）；dex 内 短剧/赚钱/福利/书城/书架 均在
- 未验证：图标观感、底栏那条底色在各家真实页面上的表现，仍需真机
