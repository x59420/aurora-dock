# Aurora Dock 代码地图

> 逐文件用途表。改哪家只动 `apps/<app>/`；平台层只问能力位，不写包名分支。

## 构建 / R8（2026-12-18 日志实证）

- release 只收缩不优化：`app/build.gradle.kts` 用 `proguard-android.txt`，`app/proguard-rules.pro` 明示 `-dontoptimize` + `-dontobfuscate`，原有 `-keep class com.aurora.dock.**` 等 keep 规则不变。原因：真机日志凌晨段 QQ/YouTube 出现 `VerifyError`，Verifier 拒绝 `QqHostIcons`/`YoutubeDockIcons`（寄存器类型 Canvas vs Float），Dock 已挂上且玻璃已绘制、同步导航状态失败；21 家 `*HostIcons`/`*DockIcons` 的 bell/fire 等方法签名与方法体逐家一致，无源码类型问题，判断为 R8 优化改写寄存器。代价是包体可能略增，完整包体与真机行为靠 CI/真机确认。

## 补遗漏（2026-12-18 本地未发行）

- 共享层死代码 `setFeedCollapseProgress` 整链已删（DockLayer/IsoDock/iso/IsoOverlay），收起只剩布尔 `setFeedCollapsed` 动画。
- 保留原生视频区挡板只盖胶囊：拼多多 + Instagram/YouTube/番茄/淘宝/京东/支付宝 7 家同口径（各自控制器 applyGeometry 的 videoKeepNative 分支）。
- 内容卡片保护（isContentCard：>72dp+文字/图标/可点子项+非底栏祖先）覆盖得物/快手/QQ（页面背景闸）+ 小红书/闲鱼/淘宝/贴吧/腾讯先锋/番茄/京东/联通/电信/陌陌/丝目/支付宝，各自 maskBgOnly/maskOnce/LiquidTabPort.sweepBand 三处汇合点 + navStrip/自家额外路径；微信/YouTube/Instagram/拼多多/阿里云盘等价保护未动（阿里云盘 guardShell 子项补判据）。

## 分类审计结论（2026-12-16）

- **21 家宿主各自在 `apps/<app>/`**：每家 Adapter（组装/能力位）+ Assets（包名/格数/标签/品牌色）+ Pages（页面判据）+ Sweep（让位/底色开关）+ Glyphs（本家图标字形；番茄/抖音/快手 Remix A 套，抖音/快手中间＋官方造型）+ 按需 Chrome/Extend/Dock（本家页面规则）。
- **平台层无包名分支**：平台根目录无宿主包名字面量；`Hosts` 只做注册表门面（包名常量取自各家 `Assets.PKG`），差异全部走 `HostAdapter` 能力位。例外：`DockPrefs.wxEnabled/qqEnabled` 两个开关便捷方法、`WxEntry` 入口按包名分派（入口本职）。
- **共享件**（见下「共享层」）：注册表/能力位基类/页面小工具/图标笔刷与栅格/头像抓取/遮罩登记。共享的是机制，不是某家的判据或图标形状。
- **已归位**：QQ 入口 `QqEntry` 从平台根目录移到 `apps/qq/`（2026-12-16）。
- **删通用（2026-12-17 用户定：不能有通用、不影响功能）**：`apps/generic/` 已删——窗口链拉伸逐家搬回阿里云盘/陌陌/电信/联通/Instagram/丝目各自 `*WindowChain.java`（逻辑逐行不变，zeroNavInset 按各家声明硬编码）；`HostAdapter.applyChrome` 默认改空，不再落共用实现；抖音声明 `skipLiquidTabPort`，平台通用三手不再碰抖音（只转发移植层 applyChrome）；`GenericEntry` 改名 `HostEntry`；共用 policy 单例已删、每家 Adapter 各持一份。src 内 generic 字样零残留。平台机制层随后逐家拆完（见下条）。未知包兜底适配器改名 UNKNOWN 保留（模块进程按自己包名问门面时防空指针，不是宿主）。
- **保留例外（有原因，不搬）**：
  - 抖音移植层在 `src/io/github/offlineglass/`：LiquidTab v2.2.0 公开版抖音适配 36 文件原样源码（2026-12-18 更正，此前误移植 v2.1.0），保留原包名保出处与 internal 访问；框架小文件原样搬，TargetAdapter/AppCatalog 只抽接口数据类，GlassHostLayout/HookConfigReader/compat 桥为 Aurora shim（上游自绘渲染器不搬，Dock 用 Kyant）；入口经 `apps/douyin/DouyinEntry`+移植层 `DouyinBridge` 接线（bootstrap/ensureInstalled/认栏诊断）。
  - **平台层一家一家拆完（2026-12-17 用户定：不能有通用、一个一个弄、弄完验证、不影响功能）**：21 家全有自家入口+控制器（微信 WxDockController、QQ QqEntry/QqDockController、其余 19 家 apps/<app>/*Entry+*DockController，由原 HostEntry/GlassDockController 逐行复制只改名/入口引用，Holder 型门面调用按各家声明内联：拼多多/腾讯先锋接自家 Dock、其余未声明内联默认值）；平台通用 `HostEntry.java`/`GlassDockController.java` 已删，HostAdapter/Hosts 的 Holder 型门面四法已删，`iconByDrawingCell` 搬入 NativeIcons。仍共用的只是机制件（玻璃渲染/采样/遮罩/布局守卫/图标抓取，差异走能力位），同微信/QQ 口径。代价：控制器整份复制，后续修一家只落自家文件、别家不自动跟。


## 平台层拆分回归分类（2026-12-17 用户定：拆分回归分类、liquid 不动）

宿主运行时机制件 19 类逐家复制进各自 `apps/<app>/`（命名 `<Prefix><类名>.java`，抖音 SideRail 数据类为 DouyinSideRailData 避竖条逻辑同名、QQ LayoutGuard 为 QqDockLayoutGuard 避 QqLayoutGuard 同名），平台原件与 HostPolicies 门面已删；各家控制器/Chrome/Adapter 引用全改自家副本，采样器/竖条/策略改由自家 Adapter 以自家类型返回（HostAdapter/Hosts 不再持有这三类类型，拼多多 popupSlot 改 Adapter 转发自家 Policy）。微信入口逻辑搬回 `apps/wechat/WechatEntry.java`，平台 `WxEntry` 只剩分发。
仍共用的只有：liquid 玻璃件（用户定不动）+ 纯显示件（DockLayer/IsoDock/FallbackDock/iso，与 liquid 同口径只画不认宿主）+ 设置页与日志/配置基础设施（GlassDockMiuix/Settings*/Log*/DockPrefs/Glass/ReceiverGuard）+ 枚举门面与能力位基类（Hosts/HostRegistry/HostAdapter，设置页列 21 家与分发要用，不含单家判据）。代价同控制器复制：机制件改一处要同步 21 份。

- `apps/alipay/`：`AlipayBackdrop.java`、`AlipayVideoSampler.java`、`AlipaySurfaceVideoSampler.java`、`AlipaySelfMask.java`、`AlipayLayoutGuard.java`、`AlipayLiquidTabPort.java`、`AlipaySideRail.java`、`AlipayDockIcons.java`、`AlipayIconKind.java`、`AlipayIconPick.java`、`AlipayHostIcons.java`、`AlipayNativeIcons.java`、`AlipayNativeGlyphs.java`、`AlipayNativeAssets.java`、`AlipayShapeKit.java`、`AlipayDexContract.java`、`AlipayChromeKit.java`、`AlipayHostChrome.java`、`AlipayHostPolicy.java`
- `apps/aliyun/`：`AliyunBackdrop.java`、`AliyunVideoSampler.java`、`AliyunSurfaceVideoSampler.java`、`AliyunSelfMask.java`、`AliyunLayoutGuard.java`、`AliyunLiquidTabPort.java`、`AliyunSideRail.java`、`AliyunDockIcons.java`、`AliyunIconKind.java`、`AliyunIconPick.java`、`AliyunHostIcons.java`、`AliyunNativeIcons.java`、`AliyunNativeGlyphs.java`、`AliyunNativeAssets.java`、`AliyunShapeKit.java`、`AliyunDexContract.java`、`AliyunChromeKit.java`、`AliyunHostChrome.java`、`AliyunHostPolicy.java`
- `apps/dewu/`：`DewuBackdrop.java`、`DewuVideoSampler.java`、`DewuSurfaceVideoSampler.java`、`DewuSelfMask.java`、`DewuLayoutGuard.java`、`DewuLiquidTabPort.java`、`DewuSideRail.java`、`DewuDockIcons.java`、`DewuIconKind.java`、`DewuIconPick.java`、`DewuHostIcons.java`、`DewuNativeIcons.java`、`DewuNativeGlyphs.java`、`DewuNativeAssets.java`、`DewuShapeKit.java`、`DewuDexContract.java`、`DewuChrome.java`、`DewuChromeKit.java`、`DewuHostChrome.java`、`DewuHostPolicy.java`
- `apps/douyin/`（2026-12-18 最终形态，只留公开版基础+Aurora Dock+竖条）：`DouyinAdapter.java`、`DouyinAssets.java`、`DouyinEntry.java`、`DouyinDockController.java`（最小接线）、`DouyinBackdrop.java`、`DouyinVideoSampler.java`、`DouyinSelfMask.java`（原生行 alpha 压零/还原）、`DouyinGlyphs.java`、`DouyinIcons.java`、`DouyinSideRail.java`、`DouyinSideRailData.java`；通用复制件 14 个已整文件删。
- `apps/fanqie/`：`FanqieBackdrop.java`、`FanqieVideoSampler.java`、`FanqieSurfaceVideoSampler.java`、`FanqieSelfMask.java`、`FanqieLayoutGuard.java`、`FanqieLiquidTabPort.java`、`FanqieSideRail.java`、`FanqieDockIcons.java`、`FanqieIconKind.java`、`FanqieIconPick.java`、`FanqieHostIcons.java`、`FanqieNativeIcons.java`、`FanqieNativeGlyphs.java`、`FanqieNativeAssets.java`、`FanqieShapeKit.java`、`FanqieDexContract.java`、`FanqieChromeKit.java`、`FanqieHostChrome.java`、`FanqieHostPolicy.java`
- `apps/instagram/`：`InstagramBackdrop.java`、`InstagramVideoSampler.java`、`InstagramSurfaceVideoSampler.java`、`InstagramSelfMask.java`、`InstagramLayoutGuard.java`、`InstagramLiquidTabPort.java`、`InstagramSideRail.java`、`InstagramDockIcons.java`、`InstagramIconKind.java`、`InstagramIconPick.java`、`InstagramHostIcons.java`、`InstagramNativeIcons.java`、`InstagramNativeGlyphs.java`、`InstagramNativeAssets.java`、`InstagramShapeKit.java`、`InstagramDexContract.java`、`InstagramChromeKit.java`、`InstagramHostChrome.java`、`InstagramHostPolicy.java`
- `apps/jd/`：`JdBackdrop.java`、`JdVideoSampler.java`、`JdSurfaceVideoSampler.java`、`JdSelfMask.java`、`JdLayoutGuard.java`、`JdLiquidTabPort.java`、`JdSideRail.java`、`JdDockIcons.java`、`JdIconKind.java`、`JdIconPick.java`、`JdHostIcons.java`、`JdNativeIcons.java`、`JdNativeGlyphs.java`、`JdNativeAssets.java`、`JdShapeKit.java`、`JdDexContract.java`、`JdChromeKit.java`、`JdHostChrome.java`、`JdHostPolicy.java`
- `apps/kuaishou/`：`KuaishouBackdrop.java`、`KuaishouVideoSampler.java`、`KuaishouSurfaceVideoSampler.java`、`KuaishouSelfMask.java`、`KuaishouLayoutGuard.java`、`KuaishouLiquidTabPort.java`、`KuaishouSideRail.java`、`KuaishouDockIcons.java`、`KuaishouIconKind.java`、`KuaishouIconPick.java`、`KuaishouHostIcons.java`、`KuaishouNativeIcons.java`、`KuaishouNativeGlyphs.java`、`KuaishouNativeAssets.java`、`KuaishouShapeKit.java`、`KuaishouDexContract.java`、`KuaishouChromeKit.java`、`KuaishouHostChrome.java`、`KuaishouHostPolicy.java`
- `apps/momo/`：`MomoBackdrop.java`、`MomoVideoSampler.java`、`MomoSurfaceVideoSampler.java`、`MomoSelfMask.java`、`MomoLayoutGuard.java`、`MomoLiquidTabPort.java`、`MomoSideRail.java`、`MomoDockIcons.java`、`MomoIconKind.java`、`MomoIconPick.java`、`MomoHostIcons.java`、`MomoNativeIcons.java`、`MomoNativeGlyphs.java`、`MomoNativeAssets.java`、`MomoShapeKit.java`、`MomoDexContract.java`、`MomoChromeKit.java`、`MomoHostChrome.java`、`MomoHostPolicy.java`
- `apps/pdd/`：`PddBackdrop.java`、`PddVideoSampler.java`、`PddSurfaceVideoSampler.java`、`PddSelfMask.java`、`PddLayoutGuard.java`、`PddLiquidTabPort.java`、`PddSideRail.java`、`PddDockIcons.java`、`PddIconKind.java`、`PddIconPick.java`、`PddHostIcons.java`、`PddNativeIcons.java`、`PddNativeGlyphs.java`、`PddNativeAssets.java`、`PddShapeKit.java`、`PddDexContract.java`、`PddChromeKit.java`、`PddHostChrome.java`、`PddHostPolicy.java`
- `apps/qq/`：`QqBackdrop.java`、`QqVideoSampler.java`、`QqSurfaceVideoSampler.java`、`QqSelfMask.java`、`QqDockLayoutGuard.java`、`QqLiquidTabPort.java`、`QqSideRail.java`、`QqDockIcons.java`、`QqIconKind.java`、`QqIconPick.java`、`QqHostIcons.java`、`QqNativeIcons.java`、`QqNativeGlyphs.java`、`QqNativeAssets.java`、`QqShapeKit.java`、`QqDexContract.java`、`QqChromeKit.java`、`QqHostChrome.java`、`QqHostPolicy.java`
- `apps/simu/`：`SimuBackdrop.java`、`SimuVideoSampler.java`、`SimuSurfaceVideoSampler.java`、`SimuSelfMask.java`、`SimuLayoutGuard.java`、`SimuLiquidTabPort.java`、`SimuSideRail.java`、`SimuDockIcons.java`、`SimuIconKind.java`、`SimuIconPick.java`、`SimuHostIcons.java`、`SimuNativeIcons.java`、`SimuNativeGlyphs.java`、`SimuNativeAssets.java`、`SimuShapeKit.java`、`SimuDexContract.java`、`SimuChromeKit.java`、`SimuHostChrome.java`、`SimuHostPolicy.java`
- `apps/taobao/`：`TaobaoBackdrop.java`、`TaobaoVideoSampler.java`、`TaobaoSurfaceVideoSampler.java`、`TaobaoSelfMask.java`、`TaobaoLayoutGuard.java`、`TaobaoLiquidTabPort.java`、`TaobaoSideRail.java`、`TaobaoDockIcons.java`、`TaobaoIconKind.java`、`TaobaoIconPick.java`、`TaobaoHostIcons.java`、`TaobaoNativeIcons.java`、`TaobaoNativeGlyphs.java`、`TaobaoNativeAssets.java`、`TaobaoShapeKit.java`、`TaobaoDexContract.java`、`TaobaoChromeKit.java`、`TaobaoHostChrome.java`、`TaobaoHostPolicy.java`
- `apps/telecom/`：`TelecomBackdrop.java`、`TelecomVideoSampler.java`、`TelecomSurfaceVideoSampler.java`、`TelecomSelfMask.java`、`TelecomLayoutGuard.java`、`TelecomLiquidTabPort.java`、`TelecomSideRail.java`、`TelecomDockIcons.java`、`TelecomIconKind.java`、`TelecomIconPick.java`、`TelecomHostIcons.java`、`TelecomNativeIcons.java`、`TelecomNativeGlyphs.java`、`TelecomNativeAssets.java`、`TelecomShapeKit.java`、`TelecomDexContract.java`、`TelecomChromeKit.java`、`TelecomHostChrome.java`、`TelecomHostPolicy.java`
- `apps/tencentpioneer/`：`TxfBackdrop.java`、`TxfVideoSampler.java`、`TxfSurfaceVideoSampler.java`、`TxfSelfMask.java`、`TxfLayoutGuard.java`、`TxfLiquidTabPort.java`、`TxfSideRail.java`、`TxfDockIcons.java`、`TxfIconKind.java`、`TxfIconPick.java`、`TxfHostIcons.java`、`TxfNativeIcons.java`、`TxfNativeGlyphs.java`、`TxfNativeAssets.java`、`TxfShapeKit.java`、`TxfDexContract.java`、`TxfChromeKit.java`、`TxfHostChrome.java`、`TxfHostPolicy.java`
- `apps/tieba/`：`TiebaBackdrop.java`、`TiebaVideoSampler.java`、`TiebaSurfaceVideoSampler.java`、`TiebaSelfMask.java`、`TiebaLayoutGuard.java`、`TiebaLiquidTabPort.java`、`TiebaSideRail.java`、`TiebaDockIcons.java`、`TiebaIconKind.java`、`TiebaIconPick.java`、`TiebaHostIcons.java`、`TiebaNativeIcons.java`、`TiebaNativeGlyphs.java`、`TiebaNativeAssets.java`、`TiebaShapeKit.java`、`TiebaDexContract.java`、`TiebaChromeKit.java`、`TiebaHostChrome.java`、`TiebaHostPolicy.java`
- `apps/unicom/`：`UnicomBackdrop.java`、`UnicomVideoSampler.java`、`UnicomSurfaceVideoSampler.java`、`UnicomSelfMask.java`、`UnicomLayoutGuard.java`、`UnicomLiquidTabPort.java`、`UnicomSideRail.java`、`UnicomDockIcons.java`、`UnicomIconKind.java`、`UnicomIconPick.java`、`UnicomHostIcons.java`、`UnicomNativeIcons.java`、`UnicomNativeGlyphs.java`、`UnicomNativeAssets.java`、`UnicomShapeKit.java`、`UnicomDexContract.java`、`UnicomChromeKit.java`、`UnicomHostChrome.java`、`UnicomHostPolicy.java`
- `apps/wechat/`：`WechatBackdrop.java`、`WechatVideoSampler.java`、`WechatSurfaceVideoSampler.java`、`WechatSelfMask.java`、`WechatLayoutGuard.java`、`WechatLiquidTabPort.java`、`WechatSideRail.java`、`WechatDockIcons.java`、`WechatIconKind.java`、`WechatIconPick.java`、`WechatHostIcons.java`、`WechatNativeIcons.java`、`WechatNativeGlyphs.java`、`WechatNativeAssets.java`、`WechatShapeKit.java`、`WechatDexContract.java`、`WechatChromeKit.java`、`WechatHostChrome.java`、`WechatHostPolicy.java`、`WechatEntry.java`
- `apps/xhs/`：`XhsBackdrop.java`、`XhsVideoSampler.java`、`XhsSurfaceVideoSampler.java`、`XhsSelfMask.java`、`XhsLayoutGuard.java`、`XhsLiquidTabPort.java`、`XhsSideRail.java`、`XhsDockIcons.java`、`XhsIconKind.java`、`XhsIconPick.java`、`XhsHostIcons.java`、`XhsNativeIcons.java`、`XhsNativeGlyphs.java`、`XhsNativeAssets.java`、`XhsShapeKit.java`、`XhsDexContract.java`、`XhsChromeKit.java`、`XhsHostChrome.java`、`XhsHostPolicy.java`
- `apps/xianyu/`：`XianyuBackdrop.java`、`XianyuVideoSampler.java`、`XianyuSurfaceVideoSampler.java`、`XianyuSelfMask.java`、`XianyuLayoutGuard.java`、`XianyuLiquidTabPort.java`、`XianyuSideRail.java`、`XianyuDockIcons.java`、`XianyuIconKind.java`、`XianyuIconPick.java`、`XianyuHostIcons.java`、`XianyuNativeIcons.java`、`XianyuNativeGlyphs.java`、`XianyuNativeAssets.java`、`XianyuShapeKit.java`、`XianyuDexContract.java`、`XianyuChromeKit.java`、`XianyuHostChrome.java`、`XianyuHostPolicy.java`
- `apps/youtube/`：`YoutubeBackdrop.java`、`YoutubeVideoSampler.java`、`YoutubeSurfaceVideoSampler.java`、`YoutubeSelfMask.java`、`YoutubeLayoutGuard.java`、`YoutubeLiquidTabPort.java`、`YoutubeSideRail.java`、`YoutubeDockIcons.java`、`YoutubeIconKind.java`、`YoutubeIconPick.java`、`YoutubeHostIcons.java`、`YoutubeNativeIcons.java`、`YoutubeNativeGlyphs.java`、`YoutubeNativeAssets.java`、`YoutubeShapeKit.java`、`YoutubeDexContract.java`、`YoutubeChromeKit.java`、`YoutubeHostChrome.java`、`YoutubeHostPolicy.java`
## 入口层

| 文件 | 用途 |
|---|---|
| `WxEntry.java` | 模块入口（xposed_init）：只按包名分发 21 家各自入口，不含任何一家逻辑（微信逻辑在 apps/wechat/WechatEntry.java） |

## 平台层（控制器与基础设施）

| 文件 | 用途 |
|---|---|
| 各家 `LayoutGuard` 副本（见下「平台层拆分回归分类」） | 第7项布局守卫登记表：记原值+目标值，setter分发点（setPadding/setLayoutParams/setTranslationY）赋值前改回、requestLayout分发点补直接改LP字段、preDraw enforceAll兜底；hide整表挂起/show恢复/detach注销。平台通用让位与各家Chrome写入共用 |
| 各家 `DexContract` 副本（见下「平台层拆分回归分类」） | 第15项DEX语义契约解析：已知名快路命中零扫描，落空才枚举宿主DEX类名（不加载不触发static init），名字预筛+结构门控（父类/接口/方法字段签名/构造器）打分，低分/歧义拒选回落，预算封顶+缓存 |

## 玻璃组件层

Kyant 官方 backdrop 库 + catalog 组件原文（`liquid/`），采样与隔离渲染在平台根目录。

| 文件 | 用途 |
|---|---|
| 各家 `Backdrop` 副本（见下「平台层拆分回归分类」） | 玻璃底下那块真实画面（层按身份保留帧+认层迟滞（扫落空不误杀活层）、最后一帧好画面2.5s宽限（淘宝/番茄/京东采样回退修）、采样器与层抓帧双通道并行（采样器没出帧层通道照抓，不二选一断采）、认层扫描剪采样区外clipChildren子树、瞬时抓帧失败不丢旧帧+立刻重试、区域尺寸变不清采样帧、ui层1s定期刷新、无帧重扫+不停泵、PixelCopy看门狗、纹理四分之一分辨率、视频页不上移取景；部分视频覆盖（左视频右图片）videoCoverage<92% 时不走位图优先、painter+位图垫底统一模糊，painter 挖 Surface 区透垫底真帧，防非视频区透明直透出竖分界，2026-12-18 20 家同步，抖音未动、保持 7535200 状态）。 |
| `DockLayer.java` | Dock 玻璃层的最小接口（含角标三通道：编码/文字/图片）。 |
| 各家 `SideRail` 副本（见下「平台层拆分回归分类」） | 右侧竖玻璃条数据（iPhone Duo 式，各家认控件抓位图，平台转发）。 |
| `FallbackDock.java` | 兜底玻璃层：纯 Java + Canvas，不依赖 Compose / Miuix（角标数字/文字/红点/图片照画）。 |
| `IsoDock.java` | 玻璃层的外壳：把 Compose + Miuix 那一整套放进独立类加载器里跑。 |
| `DampedDragAnimation.kt` | Kyant 原版阻尼拖动动画（弹簧跟随/按压进度/速度形变） |
| `DragGestureInspector.kt` | Kyant 拖动手势识别（两段式 awaitFirstDown+消费检查） |
| `InteractiveHighlight.kt` | Kyant 原版按压泛光高光手势与 shader |
| `LiquidBottomTab.kt` | Kyant 原版单格组件（图标+文字，取样层标记） |
| `LiquidBottomTabs.kt` | Kyant 原版底栏组件（容器/取样层/胶囊三层，仅选中胶囊可拖，staticContainer 容器静态供设置页预览拖动，适配项见文件头） |
| `LiquidToggle.kt` | Kyant 原版液态开关组件（设置页开关用，dark 由设置主题传入，accentOverride 可换开启色供 Monet 强调色，适配项见文件头） |
| `IsoOverlay.kt` | 玻璃层本体（独立类加载器）：Dock 绘制/图标文字/角标（数字/文字/红点/图片）/收起动画/采样合成 |
| `SettingsModel.kt` | 设置界面与配置存储的窄接口（隔离渲染器用） |

## 设置与日志

| 文件 | 用途 |
|---|---|
| `GlassDockMiuix.kt` | 设置页 UI（Compose+Miuix，iOS 规范）：底部四格 Dock（应用/主题/日志/关于），大标题应用名，关于页按预览（真应用图标+名称/一句话（顶部不显示版本）+版本/仓库/作者/开源协议卡+更新日志/鸣谢卡，鸣谢行右边不显示名称只留箭头、点进去新开独立窗口CreditsActivity（2026-12-18用户定：改为新窗口、不要有Dock；此前同窗口子页且Dock保留。窗口内只有返回+头像名称列表、无底部Dock无顶栏，主题/风格/强调色与设置页共用SettingsTheme计算，返回finish回关于页；关于页顶上无标题、左上返回液态玻璃版Kyant玻璃圆钮44dp参数同Dock容器/Miuix版纯箭头不弄玻璃）——Kyant0/big-dictator（LiquidTab作者）/aikavvak12una（贴吧ForbidAd4TieBa作者）/YuKongA/LSPosed官方GitHub头像base64文本存app/assets/credits离线解码可看（快照推送只收UTF-8）、点行开对应GitHub，外链点按开浏览器），应用页 LSPosed 状态卡（实色），主题页 KernelSU 主题设置布局（居中手机预览（预览Dock按真机比例缩密度渲染不变形、胶囊可拖容器静态不位移）+主题/界面风格右边无框灰字+箭头弹窗（箭头分版：Miuix版上下双箭头对齐KernelSU触发端，液态玻璃版右箭头打开spring转90°朝下关闭转回、整行可点）+Monet调色盘选项卡：Monet默认关，开了出强调色15色，选了非默认色才出色彩风格/色彩标准，种子色进MiuixTheme，弹窗悬浮覆盖背景变暗、选中主色字打勾；液态玻璃版Monet开时强调色扩到整页控件——行图标/LiquidToggle开启色/选项触发器/选项与日志弹窗/总开关与宿主启用点/分类计数/玻璃卡面与顶栏带跟scheme.primary生成色走、背景保持单色、状态卡保持KernelSU绿、关Monet回Kyant蓝绿原样，预览Dock选中胶囊可拖且容器静态不缩放位移），顶栏模糊随风格分版不混（Miuix=JMComicX高斯miuix-blur textureBlur半径30表面色α0.82整条无渐隐、API<33退实色；液态玻璃=Kyant渐进AlphaMask渐隐），液态玻璃版深/浅单色底不要彩色背景，卡片/开关/下拉触发器/弹窗随界面风格分版不混（液态玻璃：玻璃卡+LiquidToggle+无框灰字触发器+页面内悬浮层采样内容层做Kyant DialogContent真玻璃——colorControls/blur浅16深8/lens24-48 depthEffect/Highlight.Plain/容器浅#FAFAFAα0.6深#121212α0.4/圆角40，独立Dialog窗口采不到backdrop只能近实色、浅色与miuix面板无区别故不用；Miuix：miuix Card（卡面默认surfaceContainer、页面底scheme.surface深纯黑/浅#F7F7F7对齐KernelSU，液态版浅底同步#F7F7F7；几何与玻璃卡统一顶距12/圆角24/内上下6，切换内容不位移）+miuix Switch+无框灰字上下双箭头触发器（对齐KernelSU；液态版右箭头旋转过渡）+Dialog窗口surfaceContainer实色面板无描边，顶栏高斯混合色用页面底surface与页面同色，整套颜色走scheme使Monet强调色生效），弹窗不限高不滚动整列展开、下方放得下朝下放不下朝上；日志页查看日志/日志自动上传两弹窗同分版（液态玻璃根层悬浮层真玻璃、Miuix Dialog实色走scheme，内容本体共用），弹窗开合进度驱动spring（面板缩放/淡入+dim淡入淡出、退场播完才移除，原AnimatedVisibility(visible=true)不播入场且关闭硬切），应用分类抽屉expand/shrinkVertically+淡入淡出、箭头旋转同步 |
| `DockPrefs.java` | Aurora Dock 自己的配置；Dock 尺寸固定常量（高64/四格留白40/五格24/离底8），不再是设置项。 |
| `LogBridge.kt` | 设置页读日志的窄接口。 |
| `LogBus.java` | 微信进程里的运行日志 -> 模块设置页。 |
| `LogReceiver.java` | 模块进程里的日志接收端。 |
| `LogStore.java` | 设置页用的日志文件。 |
| `LogUploader.java` | 运行日志自动上传（0.2.12）。 |
| `ReceiverGuard.java` | 广播来源校验。 |
| `SettingsActivity.java` | 设置页入口。 |
| `SettingsHost.kt` | 把 Compose 版的设置界面挂到模块自己的 Activity 上（attach 设置页 / attachCredits 鸣谢独立窗口，共用 mount 挂载与 edgeToEdge）。 |
| `CreditsActivity.java` | 鸣谢独立窗口入口（2026-12-18 用户定：新窗口、不要 Dock）：关于页「鸣谢」行启动，窗口内无底部 Dock，返回 finish 回设置关于页；Manifest 注册 exported=false。 |
| `SettingsProvider.java` | 模块设置对外只读通道（0.2.12）。 |
| `SettingsRequestReceiver.java` | 模块进程侧的设置请求接收端（0.2.15 前置）。 |
| `SettingsState.kt` | 设置页的状态：读写 DockPrefs（模块进程和宿主进程共用同一份），改一项就广播给所有启用的宿主。 |
| `SettingsSync.java` | 设置界面（模块进程）→ 抖音进程 的即时同步通道。 |

## 共享层（机制共享，判据不共享）

| 文件 | 用途 |
|---|---|
| 各家 `ChromeKit` 副本（见下「平台层拆分回归分类」） | 各家里共用的页面小工具（0.2.0）。 |
| `HostAdapter.java` | 单个宿主的「差异表」（0.2.0）。含 videoPageKeepNative 能力位：七家视频区（IG Reels/YT Shorts/番茄短剧/淘宝逛逛/京东逛/拼多多视频/支付宝视频）保留原生——不抬控件、不去底色、不延伸，抖音快手不声明不受影响（用户 2026-12-17 定）。 |
| 各家 `HostChrome` 副本（见下「平台层拆分回归分类」） | 页面规则的调度（0.2.1）。 |
| 各家 `HostPolicy` 副本（见下「平台层拆分回归分类」） | 单家宿主的策略基类（0.1.113）。 |
| `HostRegistry.java` | 宿主登记表（0.2.0）：包名 → Adapter。 |
| `Hosts.java` | 宿主清单的门面（0.2.0）。 |
| 各家 `HostPolicies` 副本（见下「平台层拆分回归分类」） | 宿主策略的门面。 |
| 各家 `LiquidTabPort` 副本（见下「平台层拆分回归分类」） | 平台通用三手（清外壳 chrome/回收占位/扫底栏带，0.1.69）。视频区保留原生时只摘底栏自己。抖音声明 skipLiquidTabPort：只转发其 applyChrome（移植层），通用三手不碰（2026-12-17 真关，此前 suppressChrome/releaseReserve 还在抖音跑）。 |
| 各家 `NativeGlyphs` 副本（见下「平台层拆分回归分类」） | 共享图标字形库：多家共用的通用字形 + 各家 Glyphs 共用的笔刷。 |
| 各家 `IconKind` 副本（见下「平台层拆分回归分类」） | 自绘图标的形状编号（0.2.5 从 HostIcons 抽出）。 |
| 各家 `HostIcons` 副本（见下「平台层拆分回归分类」） | 图标栅格化与缓存：按各家 Glyphs 路径高清栅格两态位图 |
| 各家 `NativeAssets` 副本（见下「平台层拆分回归分类」） | 各家官方图标资源登记（内建原图） |
| 各家 `NativeIcons` 副本（见下「平台层拆分回归分类」） | 原生底栏图标/头像抓取与验收（末格头像通道） |
| 各家 `IconPick` 副本（见下「平台层拆分回归分类」） | 一格图标从哪来：优先用宿主自己那份图形，其次内建原生矢量，最后才是手绘兜底。 |
| 各家 `ShapeKit` 副本（见下「平台层拆分回归分类」） | 从一个图标的位图里推出「另一个状态」的那一套。 |
| 各家 `DockIcons` 副本（见下「平台层拆分回归分类」） | 通用图标形状判定（标签→形状编号，含中间＋识别） |
| 各家 `SelfMask` 副本（见下「平台层拆分回归分类」） | 本模块自己施加的 alpha 遮罩登记表。guardBackground 预登记（当下无底色也进表，丝目/电信防后写底色闪现）。含整树还原（视频区保留原生进格时非底栏层背景/alpha 还回宿主）。 |
| 各家 `VideoSampler` 副本（见下「平台层拆分回归分类」） | 视频帧采样器接口（各视频宿主在自己 Adapter 声明实例）。 |
| 各家 `SurfaceVideoSampler` 副本（见下「平台层拆分回归分类」） | 视频面抓帧：SurfaceControl→PixelCopy→TextureView，真帧进 backdrop 模糊（PixelCopy回调独立线程、SC不可用latch、目标位图复用、探针认层迟滞+同轮换探针重试、认层剪隐藏子树（预算不被屏外页吃光）、面积门槛改重叠盖条带一半（信息流嵌视频面也认）、capturing看门狗、帧2.5s宽限）。 |
| `Glass.java` | Aurora Dock 的公共常量与日志。 |

## 宿主分类（21 家）

### 阿里云盘 `apps/aliyun/`

| 文件 | 用途 |
|---|---|
| `AliyunAdapter.java` | 阿里云盘（com.alicloud.databox）的适配入口。 |
| `AliyunAssets.java` | 阿里云盘 的「素材与文案」：包名、格数、标签、品牌色、设置页里的名字与描述。 |
| `AliyunChrome.java` | 阿里云盘的页面规则（0.2.7，0.2.25 按官方包结构重修）；右侧 + 创建钮只记录几何诊断、不改它（2026-12-18 用户定恢复原生位置）。 |
| `AliyunGlyphs.java` | aliyun 专属图标字形（自 NativeGlyphs/HostIcons 迁入本家分类）。 |
| `AliyunPages.java` | 阿里云盘 的「页面判据」：什么时候该收、视频页怎么认、点击怎么派发。 |
| `AliyunSweep.java` | 阿里云盘 的「让位与底色」开关：底栏归零、逐帧守卫、硬扫、内容让位、原生布局。 |
| `AliyunWindowChain.java` | 阿里云盘自家窗口链拉伸+导航 inset 归零（2026-12-17 由共用实现逐行搬回本家）；「底栏前兄弟补高」已撤，它会把装 + 的 state_overview_bar 撑高、+ 偏离原生位（2026-12-18）。 |
| `AliyunEntry.java` | 阿里云盘专属入口（2026-12-17 平台层一家一家拆：由原 HostEntry 逐行复制只改名与控制器引用，WxEntry 按包名分发）。 |
| `AliyunDockController.java` | 阿里云盘专属 Dock 控制器（2026-12-17 由原 GlassDockController 逐行复制只改名/入口引用，Holder 型门面调用按阿里云盘声明内联；能力值未改，仍共用玻璃/采样/遮罩等机制件）；左侧侧边栏收起/恢复均走绘制前 32ms 复核当帧（sheetHidden 记账，关抽屉当帧摆回，2026-12-18 修恢复慢一拍）；玻璃层异常/没画出来切 Canvas 兜底重装、兜底也坏只还原原生栏（2026-12-18 真机无 Dock 反馈，同微信/QQ 口径，此前无条件重装同一套 Compose 会循环无 Dock）；书架编辑态结构判据收 Dock 还原原生操作栏、冷启动头 2.5 秒跳全树清扫（2026-12-18）。 |

### 得物 `apps/dewu/`

| 文件 | 用途 |
|---|---|
| `DewuAdapter.java` | 得物（com.shizhuang.duapp）的适配入口。 |
| `DewuChrome.java` | 得物页面规则：真纵向滚动容器 paddingBottom 补偿到末项可滚到 Dock 上方 4dp（2026-12-18 底排按钮被挡/滑不动修复，未真机验证）。 |
| `DewuAssets.java` | 得物 的「素材与文案」：包名、格数、标签、品牌色、设置页里的名字与描述。 |
| `DewuGlyphs.java` | dewu 专属图标字形（自原内建 PNG 资源描摹轮廓，品牌色保留）。 |
| `DewuPages.java` | 得物 的「页面判据」：什么时候该收、视频页怎么认、点击怎么派发。 |
| `DewuSweep.java` | 得物 的「让位与底色」开关：底栏归零、逐帧守卫、硬扫、内容让位、原生布局。 |
| `DewuEntry.java` | 得物专属入口（2026-12-17 平台层一家一家拆第一家：由 HostEntry 逐行复制只改名与控制器引用，WxEntry 按包名分发，平台 HostEntry 不再处理得物）。 |
| `DewuDockController.java` | 得物专属 Dock 控制器（2026-12-17 由 GlassDockController 逐行复制只改名/入口引用，4 处 Holder 型门面调用按得物未声明内联默认值；能力值未改，仍共用玻璃/采样/遮罩等机制件，同微信/QQ 口径）；玻璃层异常/没画出来切 Canvas 兜底重装、兜底也坏只还原原生栏（2026-12-18 真机无 Dock 反馈，同微信/QQ 口径，此前无条件重装同一套 Compose 会循环无 Dock）；书架编辑态（操作文案结构判据）与「我的」页右上角展开层（右抽屉/右上菜单结构判据）硬收 Dock（2026-12-18 本地，未真机验证）。 |

### 抖音 `apps/douyin/`

| 文件 | 用途 |
|---|---|
| `DouyinAdapter.java` | 抖音（com.ss.android.ugc.aweme）的适配入口。 |
| `DouyinAssets.java` | 抖音 的「素材与文案」：包名、格数、标签、品牌色、设置页里的名字与描述。 |
| `DouyinGlyphs.java` | 抖音字形：四格 Remix A 套 + 中间＋官方双色宽形。 |
| `DouyinSideRail.java` | 抖音右侧点赞/评论/收藏/分享竖玻璃条认控件+抓位图（只视频频道，商城/团购/精选等非视频不认，Bridge.sideRailAllowed 门控），贴原生控件走（控件缓存逐帧快跟、缺颗补认、四边距50dp宽）；扫描剪屏外整宽子树（tab pager 多页同树吃预算，朋友页竖条不出），未认到打诊断行。 |
| `DouyinEntry.java` | 抖音入口最小接线：主进程闸/模块路径/上游纹理钩子/设置同步/生命周期，WxEntry 按包名分发。 |
| `DouyinDockController.java` | 抖音最小接线控制器（2026-12-18 重写）：挂载只认 Splash/MainActivity、显隐跟原生行、performClick 点击主路、固定几何、采样推送、竖条、导航栏透明、开关还原原生栏；无收起/排除/动画/清扫。 |

### 番茄小说 `apps/fanqie/`

| 文件 | 用途 |
|---|---|
| `FanqieAdapter.java` | 番茄小说（com.dragon.read）的适配入口。 |
| `FanqieAssets.java` | 番茄小说 的「素材与文案」：包名、格数、标签、品牌色、设置页里的名字与描述。 |
| `FanqieChrome.java` | 番茄小说的页面规则（0.2.7 重写）。短剧保留原生：不扩 pager/页根、不抬控件，已扩已抬还原；非短剧页铺底+悬浮抬高照常。 |
| `FanqieGlyphs.java` | 番茄字形：五格 Remix A 套 + 通用兜底 book/shelf/drama。 |
| `FanqiePages.java` | 番茄小说 的「页面判据」：什么时候该收、视频页怎么认、点击怎么派发。 |
| `FanqieSweep.java` | 番茄小说 的「让位与底色」开关：底栏归零、逐帧守卫、硬扫、内容让位、原生布局。 |
| `FanqieTexture.java` | 类名锚点走DexContract契约解析（已知名快路、改名结构反推、歧义拒选）； 安装走后台线程（DexContract 扫描不堵冷启动主线程，2026-12-18）；番茄短剧切 TextureView：TTPlayerView viewType=2 + VideoViewConfig.enableSurfaceView=false 双锚点，自校验回落帧捕获。 |
| `FanqieEntry.java` | 番茄专属入口（2026-12-17 平台层一家一家拆：由原 HostEntry 逐行复制只改名与控制器引用，WxEntry 按包名分发）。 |
| `FanqieDockController.java` | 番茄专属 Dock 控制器（2026-12-17 由原 GlassDockController 逐行复制只改名/入口引用，Holder 型门面调用按番茄声明内联；能力值未改，仍共用玻璃/采样/遮罩等机制件）；玻璃层异常/没画出来切 Canvas 兜底重装、兜底也坏只还原原生栏（2026-12-18 真机无 Dock 反馈，同微信/QQ 口径，此前无条件重装同一套 Compose 会循环无 Dock）。中间＋底部弹窗导航栏还原原生：强制透明只认主窗口且 Dock 显示中，页内弹窗结构判据认到当轮还原、关掉恢复透明（2026-12-18 15:08 截图，日志未覆盖）。 |

### Instagram `apps/instagram/`

| 文件 | 用途 |
|---|---|
| `InstagramAdapter.java` | Instagram（com.instagram.android）的适配入口。 |
| `InstagramAssets.java` | Instagram 的「素材与文案」：包名、格数、标签、品牌色、设置页里的名字与描述。 |
| `InstagramExtend.java` | Instagram 内容铺到屏底：把 pager / 主容器那条链延伸到窗口底边（Reels 格保留原生：延伸链按记账原值还原、控件一律不抬）。 |
| `InstagramGlyphs.java` | Instagram 专属图标字形：官方包 459.0.0.47.68 底栏 tab_*_drawable selector 指向的 |
| `InstagramPages.java` | Instagram 的「页面判据」：什么时候该收、点击怎么派发。 |
| `InstagramProfile.java` | Instagram 别人主页等推入页判据：顶栏返回键 action_bar_button_back+左上几何闸，锁存防闪，开着收 Dock。 |
| `InstagramSheet.java` | Instagram 评论/分享/更多底部面板判据：bottom_sheet 容器名+几何闸，开着收 Dock。 |
| `InstagramSweep.java` | Instagram 的「让位与底色」开关：只动底栏自己那一支（onlyOwnBar，feed 帖子下方不许清扫误删）、不硬扫不强清、内容让位、原生布局。 |
| `InstagramTexture.java` | 类名锚点走DexContract契约解析（已知名快路、改名结构反推、歧义拒选）； Instagram 切 TextureView：三保留名容器 getEnforceTextureView 拨 true，自校验回落帧捕获。 |
| `InstagramWindowChain.java` | Instagram 自家窗口链拉伸（2026-12-17 由共用实现逐行搬回本家，不开 zeroNavInset）。 |
| `InstagramEntry.java` | Instagram专属入口（2026-12-17 平台层一家一家拆：由原 HostEntry 逐行复制只改名与控制器引用，WxEntry 按包名分发）。 |
| `InstagramDockController.java` | Instagram专属 Dock 控制器（2026-12-17 由原 GlassDockController 逐行复制只改名/入口引用，Holder 型门面调用按Instagram声明内联；能力值未改，仍共用玻璃/采样/遮罩等机制件）；玻璃层异常/没画出来切 Canvas 兜底重装、兜底也坏只还原原生栏（2026-12-18 真机无 Dock 反馈，同微信/QQ 口径，此前无条件重装同一套 Compose 会循环无 Dock）。 |

### 京东 `apps/jd/`

| 文件 | 用途 |
|---|---|
| `JdAdapter.java` | 京东（com.jingdong.app.mall）的适配入口。 |
| `JdAssets.java` | 京东 的「素材与文案」：包名、格数、标签、品牌色、设置页里的名字与描述。 |
| `JdChrome.java` | 京东购物车底部结算栏上抬；逛页逐帧压底栏外壳（NavBgBlur/NavBoxContainer 等，保留原生不含原生栏外壳）。 |
| `JdGlyphs.java` | 京东底栏字形（官方 main_bottom_tab_* 原图逐色层转换）。 |
| `JdPages.java` | 京东 的「页面判据」：什么时候该收、视频页怎么认、点击怎么派发。 |
| `JdSweep.java` | 京东 的「让位与底色」开关：底栏归零、逐帧守卫、硬扫、内容让位、原生布局。 |
| `JdEntry.java` | 京东专属入口（2026-12-17 平台层一家一家拆：由原 HostEntry 逐行复制只改名与控制器引用，WxEntry 按包名分发）。 |
| `JdDockController.java` | 京东专属 Dock 控制器（2026-12-17 由原 GlassDockController 逐行复制只改名/入口引用，Holder 型门面调用按京东声明内联；能力值未改，仍共用玻璃/采样/遮罩等机制件）；玻璃层异常/没画出来切 Canvas 兜底重装、兜底也坏只还原原生栏（2026-12-18 真机无 Dock 反馈，同微信/QQ 口径，此前无条件重装同一套 Compose 会循环无 Dock）。 |

### 快手 `apps/kuaishou/`

| 文件 | 用途 |
|---|---|
| `KuaishouAdapter.java` | 快手（com.smile.gifmaker）的适配入口。 |
| `KuaishouAssets.java` | 快手 的「素材与文案」：包名、格数、标签、品牌色、设置页里的名字与描述。 |
| `KuaishouPages.java` | 快手 的「页面判据」：什么时候该收、视频页怎么认、点击怎么派发。 |
| `KuaishouSweep.java` | 快手 的「让位与底色」开关：底栏归零、逐帧守卫、硬扫、内容让位、原生布局。 |
| `KuaishouTexture.java` | 类名锚点走DexContract契约解析（已知名快路、改名结构反推、歧义拒选）； 快手钉 TextureView：默认已是 Texture，setSurfaceType(0) 钉 1 防服务端配置翻转，HDR 的 2 放行。 |
| `KuaishouGlyphs.java` | 快手字形：四格 Remix A 套（精选 sparkling-2）+ 中间＋官方橙块白十字。 |
| `KuaishouChrome.java` | 快手选中探针（标签颜色）、频道底色带清除（带层 guardBackground 预登记逐帧摘、商城带高上限 280dp）、控件固定抬高 Dock 上方 4dp（精选 2026-12-18 用户定取消抬高、我的页整段不扫不抬，探针认页）、内容卡片不摘背景（装领券条包装层除外、其白底照摘，领券条本体原生不透明由 SelfMask 中央闸保护）、非滚动容器清 paddingBottom 防 padding 带白底、首页/我展开抽屉判据（宽≤92%+叠兄弟浮层+100ms 迟滞确认，防商城分类栏误认闪现）；频道延伸带拉伸诊断日志（被延伸容器类/原高/空档/是否含视频面，2026-12-18 快手画面拉伸反馈，日志未覆盖先植诊断不猜修）。 |
| `KuaishouEntry.java` | 快手专属入口（2026-12-17 平台层一家一家拆：由原 HostEntry 逐行复制只改名与控制器引用，WxEntry 按包名分发）。 |
| `KuaishouDockController.java` | 快手专属 Dock 控制器（2026-12-17 由原 GlassDockController 逐行复制只改名/入口引用，Holder 型门面调用按快手声明内联；能力值未改，仍共用玻璃/采样/遮罩等机制件）；玻璃层异常/没画出来切 Canvas 兜底重装、兜底也坏只还原原生栏（2026-12-18 真机无 Dock 反馈，同微信/QQ 口径，此前无条件重装同一套 Compose 会循环无 Dock）。 |

### 陌陌 `apps/momo/`

| 文件 | 用途 |
|---|---|
| `MomoAdapter.java` | 陌陌（com.immomo.momo）的适配入口。直播面声明SurfaceVideoSampler抓帧+快泵。 |
| `MomoAssets.java` | 陌陌 的「素材与文案」：包名、格数、标签、品牌色、设置页里的名字与描述。 |
| `MomoChrome.java` | 陌陌右下角悬浮按钮上抬（用户截图：小宇宙蓝 pill / 消息圆形按钮 / 直播粉 pill，三页统一双向对齐 Dock 上方 4dp 同一目标线，视觉底边/大子层底边量测，更多页不抬）。 |
| `MomoGlyphs.java` | 陌陌专属图标字形，全部取自官方包： |
| `MomoPages.java` | 陌陌 的「页面判据」：什么时候该收、视频页怎么认、点击怎么派发。 |
| `MomoSweep.java` | 陌陌 的「让位与底色」开关：底栏归零、逐帧守卫、硬扫、内容让位、原生布局。 |
| `MomoWindowChain.java` | 陌陌自家窗口链拉伸（2026-12-17 由共用实现逐行搬回本家，不开 zeroNavInset）。 |
| `MomoEntry.java` | 陌陌专属入口（2026-12-17 平台层一家一家拆：由原 HostEntry 逐行复制只改名与控制器引用，WxEntry 按包名分发）。 |
| `MomoDockController.java` | 陌陌专属 Dock 控制器（2026-12-17 由原 GlassDockController 逐行复制只改名/入口引用，Holder 型门面调用按陌陌声明内联；能力值未改，仍共用玻璃/采样/遮罩等机制件）；玻璃层异常/没画出来切 Canvas 兜底重装、兜底也坏只还原原生栏（2026-12-18 真机无 Dock 反馈，同微信/QQ 口径，此前无条件重装同一套 Compose 会循环无 Dock）。 |

### 拼多多 `apps/pdd/`

| 文件 | 用途 |
|---|---|
| `PddAdapter.java` | 拼多多（com.xunmeng.pinduoduo）的适配入口。 |
| `PddAssets.java` | 拼多多 的「素材与文案」：包名、格数、标签、品牌色、设置页里的名字与描述。 |
| `PddChrome.java` | 拼多多 的页面规则（0.2.0：从 LiquidTabHosts 拆出来的一家一份）。多多视频保留原生：控件不整组抬（整套已删）、分隔线不压。 |
| `PddDock.java` | 拼多多（0.1.119）—— 这家全部逻辑都在这个文件里。采样门未知（名字空+下标-1）不关门，确证别格才关，防转场读空断采。 |
| `PddGlyphs.java` | pdd 专属图标字形（自 NativeGlyphs/HostIcons 迁入本家分类）。 |
| `PddPages.java` | 拼多多 的「页面判据」：什么时候该收、视频页怎么认、点击怎么派发。 |
| `PddPolicy.java` | 拼多多（0.1.113）。 |
| `PddSweep.java` | 拼多多 的「让位与底色」开关：底栏归零、逐帧守卫、硬扫、内容让位、原生布局。 |
| `PddEntry.java` | 拼多多专属入口（2026-12-17 平台层一家一家拆：由原 HostEntry 逐行复制只改名与控制器引用，WxEntry 按包名分发）。 |
| `PddDockController.java` | 拼多多专属 Dock 控制器（2026-12-17 由原 GlassDockController 逐行复制只改名/入口引用，Holder 型门面调用按拼多多声明内联；能力值未改，仍共用玻璃/采样/遮罩等机制件）；玻璃层异常/没画出来切 Canvas 兜底重装、兜底也坏只还原原生栏（2026-12-18 真机无 Dock 反馈，同微信/QQ 口径，此前无条件重装同一套 Compose 会循环无 Dock）；多多视频保留原生时展开态挡板只盖胶囊、胶囊外触摸穿透回页面控件（2026-12-18 评论区点不开，整宽挡板吃掉底栏带内评论点击）。 |

### QQ `apps/qq/`

| 文件 | 用途 |
|---|---|
| `QqAdapter.java` | QQ（com.tencent.mobileqq）的适配入口。 |
| `QqAssets.java` | QQ 的「素材与文案」：包名、格数、标签、品牌色、设置页里的名字与描述。 |
| `QqDockController.java` | QQ 底部导航栏 → 液态玻璃 Dock。第5项信号认栏（setContentView双层/addView底栏类/Fragment信号即时discovery，poll 400ms兜底；装上时底栏0x0基线未落准则布局完补记、补记前不启用遮挡判据）+第7项QqLayoutGuard分发点守卫+tick泵位图采样（此前只有painter，painter停用即整页没模糊）；玻璃层异常/2.5s没画出来拆掉还原原生内容并切Canvas兜底重装（兜底也坏只还原原生栏），Dock收着时底带清扫/stripGuard停跑且hide还原伴生层/容器底色，不影响原生内容；页面内容容器中央保护（>72dp带内容上沿伸到底栏上方不摘背景不压alpha，误摘还原，消息/动态页底不消失），纯装饰底带扫描放宽160dp/0.80屏宽且只入队压底带子层（频道底带/联系人导航条） |
| `QqLayoutGuard.java` | QQ布局守卫：alpha/背景/前景/padding/translation/LP登记原值，分发点拦截写回，release还原 |
| `QqEntry.java` | QQ 入口：注入钩子与生命周期，页面适配在 QqDockController |
| `QqGlyphs.java` | qq 专属图标字形（自 NativeGlyphs/HostIcons 迁入本家分类）。 |
| `QqPages.java` | QQ 的「页面判据」：什么时候该收、视频页怎么认、点击怎么派发。 |
| `QqSweep.java` | QQ 的「让位与底色」开关：底栏归零、逐帧守卫、硬扫、内容让位、原生布局。 |

### 淘宝 `apps/taobao/`

| 文件 | 用途 |
|---|---|
| `TaobaoAdapter.java` | 淘宝（com.taobao.taobao）的适配入口。 |
| `TaobaoAssets.java` | 淘宝 的「素材与文案」：包名、格数、标签、品牌色、设置页里的名字与描述。 |
| `TaobaoChrome.java` | 淘宝 的页面规则（0.2.0：从 LiquidTabHosts 拆出来的一家一份）；购物车结算栏靠 Weex 根下 padding 抬到 Dock 上方 4dp，根/feed/祖先背景内缩到结算栏底边不刷 padding 带白底（2026-12-18）。 |
| `TaobaoGlyphs.java` | taobao 专属图标字形（自原内建矢量资源逐路径转换，品牌色保留）。 |
| `TaobaoPages.java` | 淘宝 的「页面判据」：什么时候该收、视频页怎么认、点击怎么派发。 |
| `TaobaoSweep.java` | 淘宝 的「让位与底色」开关：底栏归零、逐帧守卫、硬扫、内容让位、原生布局。 |
| `TaobaoEntry.java` | 淘宝专属入口（2026-12-17 平台层一家一家拆：由原 HostEntry 逐行复制只改名与控制器引用，WxEntry 按包名分发）。 |
| `TaobaoDockController.java` | 淘宝专属 Dock 控制器（2026-12-17 由原 GlassDockController 逐行复制只改名/入口引用，Holder 型门面调用按淘宝声明内联；能力值未改，仍共用玻璃/采样/遮罩等机制件）；玻璃层异常/没画出来切 Canvas 兜底重装、兜底也坏只还原原生栏（2026-12-18 真机无 Dock 反馈，同微信/QQ 口径，此前无条件重装同一套 Compose 会循环无 Dock）。 |

### 中国电信 `apps/telecom/`

| 文件 | 用途 |
|---|---|
| `TelecomAdapter.java` | 中国电信（com.ct.client）的适配入口。 |
| `TelecomAssets.java` | 中国电信 的「素材与文案」：包名、格数、标签、品牌色、设置页里的名字与描述。 |
| `TelecomChrome.java` | 中国电信的页面规则：单链铺底（摘 ABOVE 规则扩到屏底；滚动容器 padding 补偿+clipToPadding=false、非滚动只补高真铺底，2026-12-18 白带根因修；锚底控件只抬本身到 Dock 上方 4dp）+ 自有清底带 + 底栏整棵子树 guardBackground 预登记逐帧守卫（防后写底色闪现）+ 渐变底不钳 bounds 随容器延伸铺满（钳了延伸区透窗口 #f8f8f8 两色，12:47 日志实证）+ 底色诊断行（syncWindowBg 只诊断不刷窗口色，2026-12-18 删刷色）+ 清底带只认近整宽层不摘内容卡 + 14.0.0 导航 inset 归零防顶掉（窗口短一截透白底）+ 看看/逛逛/消息图标抓原生原图（包内无新资源、运行时下发；无 ImageView 时整格渲染裁图标区；消息手绘铃铛风格不一致改抓原图）。 |
| `TelecomGlyphs.java` | 中国电信底栏字形（官方 ic_main_* 原图逐色层转换，选中态电信蓝；消息真机为铃铛；14.0.0 看看/逛逛/消息存运行时抓到的原生原图）。 |
| `TelecomPages.java` | 中国电信 的「页面判据」：什么时候该收、视频页怎么认、点击怎么派发。 |
| `TelecomSweep.java` | 中国电信 的「让位与底色」开关：底栏归零、逐帧守卫、硬扫、内容让位、原生布局。 |
| `TelecomWindowChain.java` | 电信自家窗口链拉伸+导航 inset 归零（2026-12-17 由共用实现逐行搬回本家）。 |
| `TelecomEntry.java` | 电信专属入口（2026-12-17 平台层一家一家拆：由原 HostEntry 逐行复制只改名与控制器引用，WxEntry 按包名分发）。 |
| `TelecomDockController.java` | 电信专属 Dock 控制器（2026-12-17 由原 GlassDockController 逐行复制只改名/入口引用，Holder 型门面调用按电信声明内联；能力值未改，仍共用玻璃/采样/遮罩等机制件）；玻璃层异常/没画出来切 Canvas 兜底重装、兜底也坏只还原原生栏（2026-12-18 真机无 Dock 反馈，同微信/QQ 口径，此前无条件重装同一套 Compose 会循环无 Dock）。 |

### 腾讯先锋 `apps/tencentpioneer/`

| 文件 | 用途 |
|---|---|
| `TencentPioneerGlyphs.java` | 腾讯先锋底栏字形（7.10.0.7012001 官方包 app_home_icon_* / app_tab_icon_cfactory_add 原图逐色层转换，官方色保留）。 |
| `TxfAdapter.java` | 腾讯先锋（com.tencent.gamereva）的适配入口。 |
| `TxfAssets.java` | 腾讯先锋 的「素材与文案」：包名、格数、标签、品牌色、设置页里的名字与描述。 |
| `TxfDock.java` | 腾讯先锋（0.1.154，单独文件）。 |
| `TxfPages.java` | 腾讯先锋 的「页面判据」：什么时候该收、视频页怎么认、点击怎么派发。 |
| `TxfSweep.java` | 腾讯先锋 的「让位与底色」开关：底栏归零、逐帧守卫、硬扫、内容让位、原生布局。 |
| `TxfEntry.java` | 腾讯先锋专属入口（2026-12-17 平台层一家一家拆：由原 HostEntry 逐行复制只改名与控制器引用，WxEntry 按包名分发）。 |
| `TxfDockController.java` | 腾讯先锋专属 Dock 控制器（2026-12-17 由原 GlassDockController 逐行复制只改名/入口引用，Holder 型门面调用按腾讯先锋声明内联；能力值未改，仍共用玻璃/采样/遮罩等机制件）；玻璃层异常/没画出来切 Canvas 兜底重装、兜底也坏只还原原生栏（2026-12-18 真机无 Dock 反馈，同微信/QQ 口径，此前无条件重装同一套 Compose 会循环无 Dock）。 |

### 百度贴吧 `apps/tieba/`

| 文件 | 用途 |
|---|---|
| `TiebaAdapter.java` | 百度贴吧（com.baidu.tieba）的适配入口。 |
| `TiebaAssets.java` | 百度贴吧 的「素材与文案」：包名、格数、标签、品牌色、设置页里的名字与描述。 |
| `TiebaChrome.java` | 百度贴吧左下角「管理」＋按钮上抬到 Dock 上方 10dp（绘制前钉视觉底边含 scaleY；dockTop 迟滞稳住目标线，点开面板可见区跳变不带按钮跳，2026-12-18）。 |
| `TiebaGlyphs.java` | 贴吧专属图标字形：四格两态取自官方包 22.15.5.0 内 xxhdpi 73×73 WebP 原图 |
| `TiebaPages.java` | 百度贴吧 的「页面判据」：什么时候该收、视频页怎么认、点击怎么派发。 |
| `TiebaPublish.java` | 类名锚点走DexContract契约解析（已知名快路、改名结构反推、歧义拒选）； 贴吧中间那颗「+」—— 0.1.48 重写。 |
| `TiebaSweep.java` | 百度贴吧 的「让位与底色」开关：底栏归零、逐帧守卫、硬扫、内容让位、原生布局。 |
| `TiebaEntry.java` | 贴吧专属入口（2026-12-17 平台层一家一家拆：由原 HostEntry 逐行复制只改名与控制器引用，WxEntry 按包名分发）。 |
| `TiebaDockController.java` | 贴吧专属 Dock 控制器（2026-12-17 由原 GlassDockController 逐行复制只改名/入口引用，Holder 型门面调用按贴吧声明内联；能力值未改，仍共用玻璃/采样/遮罩等机制件）；玻璃层异常/没画出来切 Canvas 兜底重装、兜底也坏只还原原生栏（2026-12-18 真机无 Dock 反馈，同微信/QQ 口径，此前无条件重装同一套 Compose 会循环无 Dock）。 |

### 中国联通 `apps/unicom/`

| 文件 | 用途 |
|---|---|
| `UnicomAdapter.java` | 中国联通（com.sinovatech.unicom.ui）的适配入口。 |
| `UnicomAssets.java` | 中国联通 的「素材与文案」：包名、格数、标签、品牌色、设置页里的名字与描述。 |
| `UnicomChrome.java` | 中国联通的页面规则（0.2.7；底色修复见下；占位条绘制前防闪+导航栏状态诊断；右下悬浮钮/回顶部抬到 Dock 上方 4dp）。 |
| `UnicomGlyphs.java` | 中国联通底栏字形（官方 main_tab_* 原图逐色层转换，选中态联通红）。 |
| `UnicomPages.java` | 中国联通 的「页面判据」：什么时候该收、视频页怎么认、点击怎么派发。 |
| `UnicomSweep.java` | 中国联通 的「让位与底色」开关：底栏归零、逐帧守卫、硬扫、内容让位、原生布局。 |
| `UnicomWindowChain.java` | 联通自家窗口链拉伸（2026-12-17 由共用实现逐行搬回本家，不开 zeroNavInset）。 |
| `UnicomEntry.java` | 联通专属入口（2026-12-17 平台层一家一家拆：由原 HostEntry 逐行复制只改名与控制器引用，WxEntry 按包名分发）。 |
| `UnicomDockController.java` | 联通专属 Dock 控制器（2026-12-17 由原 GlassDockController 逐行复制只改名/入口引用，Holder 型门面调用按联通声明内联；能力值未改，仍共用玻璃/采样/遮罩等机制件）；玻璃层异常/没画出来切 Canvas 兜底重装、兜底也坏只还原原生栏（2026-12-18 真机无 Dock 反馈，同微信/QQ 口径，此前无条件重装同一套 Compose 会循环无 Dock）。 |

### 微信 `apps/wechat/`

| 文件 | 用途 |
|---|---|
| `WechatAdapter.java` | 微信（com.tencent.mm）的适配入口。 |
| `WechatAssets.java` | 微信 的「素材与文案」：包名、格数、标签、品牌色、设置页里的名字与描述。 |
| `WechatGlyphs.java` | wechat 专属图标字形（自 NativeGlyphs/HostIcons 迁入本家分类）。 |
| `WechatPages.java` | 微信 的「页面判据」：什么时候该收、视频页怎么认、点击怎么派发。 |
| `WechatSweep.java` | 微信 的「让位与底色」开关：底栏归零、逐帧守卫、硬扫、内容让位、原生布局。 |
| `WxChatFragment.java` | 微信 8.0.5x 的聊天页不是 Activity，而是 LauncherUI 里的 Fragment。 |
| `WxDockController.java` | 把微信底部那条原生导航栏换成悬浮液态玻璃 Dock。第5项信号认栏（setContentView双层/addView底栏类/底栏创建即时discovery，poll 400ms兜底）+第7项WxLayoutGuard分发点守卫；Compose层isBroken/看门狗超时没画出来切Canvas兜底重装，FORCE_FALLBACK只由poll离开通讯录清、install不清（清了会反复撞Compose没有Dock） |
| `WxLayoutGuard.java` | 微信布局守卫：alpha/背景/前景/padding/translation/LP登记原值，分发点拦截写回，release还原 |
| `WxTabBar.java` | 微信底部导航栏的定位与操作。 |
| `WxTheme.java` | 统一深浅色判断：设置里的“跟随系统 / 浅色 / 深色”优先于系统 uiMode。 |

### 小红书 `apps/xhs/`

| 文件 | 用途 |
|---|---|
| `XhsAdapter.java` | 小红书（com.xingin.xhs）的适配入口。 |
| `XhsAssets.java` | 小红书 的「素材与文案」：包名、格数、标签、品牌色、设置页里的名字与描述。 |
| `XhsGlyphs.java` | xhs 专属图标字形（自 NativeGlyphs/HostIcons 迁入本家分类）。 |
| `XhsPages.java` | 小红书 的「页面判据」：什么时候该收、视频页怎么认、点击怎么派发。 |
| `XhsSweep.java` | 小红书 的「让位与底色」开关：底栏归零、逐帧守卫、硬扫、内容让位、原生布局。 |
| `XhsEntry.java` | 小红书专属入口（2026-12-17 平台层一家一家拆第二家：由 HostEntry 逐行复制只改名与控制器引用，WxEntry 按包名分发，平台 HostEntry 不再处理小红书）。 |
| `XhsDockController.java` | 小红书专属 Dock 控制器（2026-12-17 由 GlassDockController 逐行复制只改名/入口引用，Holder 型门面调用按小红书未声明内联默认值；能力值未改，仍共用玻璃/采样/遮罩等机制件，同微信/QQ/得物口径）；玻璃层异常/没画出来切 Canvas 兜底重装、兜底也坏只还原原生栏（2026-12-18 真机无 Dock 反馈，同微信/QQ 口径，此前无条件重装同一套 Compose 会循环无 Dock）。 |

### 闲鱼 `apps/xianyu/`

| 文件 | 用途 |
|---|---|
| `XianyuAdapter.java` | 闲鱼（com.taobao.idlefish）的适配入口。 |
| `XianyuAssets.java` | 闲鱼 的「素材与文案」：包名、格数、标签、品牌色、设置页里的名字与描述。 |
| `XianyuChrome.java` | 闲鱼 的页面规则（0.2.0：从 LiquidTabHosts 拆出来的一家一份）。 |
| `XianyuGlyphs.java` | xianyu 专属图标字形（自 NativeGlyphs/HostIcons 迁入本家分类）。 |
| `XianyuPages.java` | 闲鱼 的「页面判据」：什么时候该收、视频页怎么认、点击怎么派发。 |
| `XianyuSweep.java` | 闲鱼 的「让位与底色」开关：底栏归零、逐帧守卫、硬扫、内容让位、原生布局。 |
| `XianyuEntry.java` | 闲鱼专属入口（2026-12-17 平台层一家一家拆：由原 HostEntry 逐行复制只改名与控制器引用，WxEntry 按包名分发）。 |
| `XianyuDockController.java` | 闲鱼专属 Dock 控制器（2026-12-17 由原 GlassDockController 逐行复制只改名/入口引用，Holder 型门面调用按闲鱼声明内联；能力值未改，仍共用玻璃/采样/遮罩等机制件）；玻璃层异常/没画出来切 Canvas 兜底重装、兜底也坏只还原原生栏（2026-12-18 真机无 Dock 反馈，同微信/QQ 口径，此前无条件重装同一套 Compose 会循环无 Dock）。 |

### YouTube `apps/youtube/`

| 文件 | 用途 |
|---|---|
| `YoutubeAdapter.java` | YouTube（com.google.android.youtube）的适配入口。 |
| `YoutubeAssets.java` | YouTube 的「素材与文案」：包名、格数、标签、品牌色、设置页里的名字与描述。 |
| `YoutubeChrome.java` | YouTube 的页面规则（推入页/弹层判据、「你」页主滚动容器底部内边距补偿末项停 Dock 上方、页脚救援诊断、推入页证据排除滚动列表内）。 |
| `YoutubeExtend.java` | YouTube Shorts 保留原生：不延伸/不抬控件/不摘底色带（旧整套已删），只扫视频面换 TextureView 供采样。 |
| `YoutubeGlyphs.java` | youtube 专属图标字形（自 NativeGlyphs/HostIcons 迁入本家分类）。 |
| `YoutubePages.java` | YouTube 的「页面判据」：什么时候该收、视频页怎么认、点击怎么派发。 |
| `YoutubeSweep.java` | YouTube 的「让位与底色」开关：onlyOwnBar 只动底栏自己那一支、关逐帧守卫防页脚误删、内容让位、原生布局。 |
| `YoutubeTexture.java` | 类名锚点走DexContract契约解析（已知名快路、改名结构反推、歧义拒选）； YouTube Shorts 自建换 TextureView：无原生分支，单裸 SurfaceView 原位换面+伪造 holder 交付 Surface，无帧装回回落捕获。 |
| `YoutubeEntry.java` | YouTube专属入口（2026-12-17 平台层一家一家拆：由原 HostEntry 逐行复制只改名与控制器引用，WxEntry 按包名分发）。 |
| `YoutubeDockController.java` | YouTube专属 Dock 控制器（2026-12-17 由原 GlassDockController 逐行复制只改名/入口引用，Holder 型门面调用按YouTube声明内联；能力值未改，仍共用玻璃/采样/遮罩等机制件）；玻璃层异常/没画出来切 Canvas 兜底重装、兜底也坏只还原原生栏（2026-12-18 真机无 Dock 反馈，同微信/QQ 口径，此前无条件重装同一套 Compose 会循环无 Dock）。 |

### 丝目 `apps/simu/`

| 文件 | 用途 |
|---|---|
| `SimuAdapter.java` | 丝目（com.wuhui.magpie）的适配入口。直播格声明SurfaceVideoSampler抓帧+快泵。 |
| `SimuAssets.java` | 丝目 的「素材与文案」：包名、格数、标签、品牌色、设置页里的名字与描述。 |
| `SimuGlyphs.java` | 丝目专属图标字形：自官方包 5.18.0 tab_* PNG alpha 轮廓追踪。 |
| `SimuPages.java` | 丝目 的「页面判据」：什么时候该收、视频页怎么认、点击怎么派发。 |
| `SimuSweep.java` | 丝目 的「让位与底色」开关：底栏归零、逐帧守卫、硬扫、内容让位、原生布局。 |
| `SimuChrome.java` | 丝目底色/抬高：内容铺到 Dock 后（下边距归零）+ 原生栏底 guardBackground 预登记逐帧守卫 + SimuWindowChain 窗口链拉伸/导航 inset 归零 + 祖先链拉满、container 拉满、inset 监听器防顶掉 + 导航栏透明。2026-12-18 0.2.40 日志实证除我的外都有底色：整链 bg 全无、decorBg=#ff100e1c，247px 内边距带透明透深色窗口底（我的页深色同色看不出）。改：静态页撤销页面根 pad 内容真铺底；滚动容器 pad 前先同步宿主自己的页面背景 drawable 到被 pad 层（取不到不 pad，不刷猜测色），clipToPadding=false 末项停 Dock 上方 4dp；首页只 pad 卡片子层、页面根/背景层铺满，搜索页不抬高；切格写回 PADDED 原 padding 并注销 LayoutGuard、还原同步背景/clip，防复用串格；逐格应用诊断含消息/动态。未真机验证。 |
| `SimuWindowChain.java` | 丝目自家窗口链拉伸+导航 inset 归零（2026-12-17 由共用实现逐行搬回本家）。 |
| `SimuEntry.java` | 丝目专属入口（2026-12-17 平台层一家一家拆：由原 HostEntry 逐行复制只改名与控制器引用，WxEntry 按包名分发）。 |
| `SimuDockController.java` | 丝目专属 Dock 控制器（2026-12-17 由原 GlassDockController 逐行复制只改名/入口引用，Holder 型门面调用按丝目声明内联；能力值未改，仍共用玻璃/采样/遮罩等机制件）；玻璃层异常/没画出来切 Canvas 兜底重装、兜底也坏只还原原生栏（2026-12-18 真机无 Dock 反馈，同微信/QQ 口径，此前无条件重装同一套 Compose 会循环无 Dock）。 |

### 支付宝 `apps/alipay/`

| 文件 | 用途 |
|---|---|
| `AlipayAdapter.java` | 支付宝（com.eg.android.AlipayGphone）的适配入口。 |
| `AlipayChrome.java` | 支付宝页面规则：壳层整宽薄祖先+底栏子树预登记逐帧守卫摘底色、导航 inset 归零、自家 expand 单链内容真铺屏底（非滚动只补高/滚动 padding 补偿、ABOVE 底栏摘除记账、weight 收占位条、锚底控件抬 Dock 上方 4dp、视频格保留原生停扩还原；noContentPull 不翻、平台 pull/bleed 不叠加）。 |
| `AlipayAssets.java` | 支付宝 的「素材与文案」：包名、格数、标签、品牌色、设置页里的名字与描述。 |
| `AlipayGlyphs.java` | 支付宝专属图标字形：自官方包 12.12.66.8000 tab_selected_effect_* PNG 轮廓追踪。 |
| `AlipayPages.java` | 支付宝 的「页面判据」：什么时候该收、视频页怎么认、点击怎么派发。 |
| `AlipaySweep.java` | 支付宝 的「让位与底色」开关：底栏归零、逐帧守卫、硬扫、内容让位、原生布局。 |

## 抖音移植层 `src/io/github/offlineglass/`（单独归类，不进 apps 分类）

用户 2026-12-18 定最终形态：只用上游公开版基础代码（认栏/压栏/页面几何/控件避让/视频采样/纹理钩子），Dock 换 Aurora Kyant 玻璃（Remix 图标/官方＋），多一个右侧竖条；收起圆圈/显隐四排除/顶栏频道绑定/显隐动画等新版与自加项全部删除。新版无公开代码、不靠猜，有问题后续再修。

| 文件 | 用途 |
|---|---|
| `GlassShim.kt` | 移植件宿主接口垫片（GlassHostLayout/GlassInstaller） |
| `hook/adapters/AppVideoBackdrop.kt` | 上游采样快照数据类原样 |
| `rendering/NativeBackdropBlur.kt` | 上游模糊 padding 计算，逐字节一致 |
| `DouyinAdapter.kt` | 上游认栏单判据（root_view 五格行，遍历同上游 AdapterNavigationSearch：DFS/预算4000/判据深度14/展开深度16）+压原生 chrome+采样常量（框架接口不搬） |
| `DouyinBridge.kt` | Java 入口+上游驱动接线（每帧 preDraw update+压 chrome、商城停采、dispose 只摘不还原、rowReady 逐拍真判、竖条频道探针） |
| `hook/navigation/FeedNavigationCollapse.kt` | 上游 v3.0.1 收起状态机按反编译重写（手势旁观/停留计时/点圆展开/session） |
| `hook/navigation/FeedCollapsePage.kt` / `FeedCollapseMotion.kt` | 上游 v3.0.1 收起页模式/进度，按反编译重写 |
| `hook/navigation/EdgeNavigationCollapse.kt` | 上游 v3.0.1 收起 panel 曲线/时长钳制/compact 高度，按反编译重写 |
| `hook/navigation/BarVisibilityAnimation.kt` | 上游显隐场景动画（公开版参数原值：1/3 宽、0.72 高、下沉、300ms+overshoot/settle） |
| `DouyinPageController.kt` | 上游页面几何/控件避让，逐字节一致 |
| `DouyinControlMarginGuard.kt` | 上游控件边距守卫，逐字节一致 |
| `DouyinFeedCornerMasks.kt` | 上游 feed 圆角遮罩，逐字节一致 |
| `DouyinVideoSampler.kt` | 上游专用视频采样器，逐字节一致 |
| `DouyinPlayerTextureHooks.kt` | 上游播放器纹理钩子（写死名），逐字节一致 |

共 203 个源文件（Java+Kotlin）。
| `AlipayEntry.java` | 支付宝专属入口（2026-12-17 平台层一家一家拆：由原 HostEntry 逐行复制只改名与控制器引用，WxEntry 按包名分发）。 |
| `AlipayDockController.java` | 支付宝专属 Dock 控制器（2026-12-17 由原 GlassDockController 逐行复制只改名/入口引用，Holder 型门面调用按支付宝声明内联；能力值未改，仍共用玻璃/采样/遮罩等机制件）；玻璃层异常/没画出来切 Canvas 兜底重装、兜底也坏只还原原生栏（2026-12-18 真机无 Dock 反馈，同微信/QQ 口径，此前无条件重装同一套 Compose 会循环无 Dock）。 |
