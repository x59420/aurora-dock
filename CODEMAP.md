# Aurora Dock 代码地图

> 逐文件用途表。改哪家只动 `apps/<app>/`；平台层只问能力位，不写包名分支。

## 分类审计结论（2026-12-16）

- **21 家宿主各自在 `apps/<app>/`**：每家 Adapter（组装/能力位）+ Assets（包名/格数/标签/品牌色）+ Pages（页面判据）+ Sweep（让位/底色开关）+ Glyphs（本家图标字形；番茄/抖音/快手 Remix A 套，抖音/快手中间＋官方造型）+ 按需 Chrome/Extend/Dock（本家页面规则）。
- **平台层无包名分支**：平台根目录无宿主包名字面量；`Hosts` 只做注册表门面（包名常量取自各家 `Assets.PKG`），差异全部走 `HostAdapter` 能力位。例外：`DockPrefs.wxEnabled/qqEnabled` 两个开关便捷方法、`WxEntry` 入口按包名分派（入口本职）。
- **共享件**（见下「共享层」）：注册表/能力位基类/页面小工具/图标笔刷与栅格/头像抓取/遮罩登记。共享的是机制，不是某家的判据或图标形状。
- **已归位**：QQ 入口 `QqEntry` 从平台根目录移到 `apps/qq/`（2026-12-16）。
- **保留例外（有原因，不搬）**：
  - 抖音移植层在 `src/io/github/offlineglass/`：LiquidTab 原样源码，保留原包名保出处与 internal 访问；入口只经 `apps/douyin/DouyinAdapter`。
  - `GlassDockController.Holder` 里有拼多多状态字段（`pdd*`）：采样/让位状态与平台帧循环共用同一状态袋，搬走要动帧循环，列为后续重构，不在本批。
  - 微信/QQ 有自家控制器（`WxDockController`/`QqDockController`，在各自分类里），其余 17 家走通用 `GlassDockController`。

## 入口层

| 文件 | 用途 |
|---|---|
| `WxEntry.java` | 模块入口（xposed_init）：按包名分派微信/QQ/通用宿主，含微信弹层收 Dock 钩子 |
| `GenericEntry.java` | 通用宿主入口：微信/QQ 以外宿主的注入与生命周期 |

## 平台层（通用控制器与基础设施）

| 文件 | 用途 |
|---|---|
| `GlassDockController.java` | 通用宿主控制器：找原生底栏→藏掉→盖玻璃→点击转发/显隐判据/让位与清扫调度（各家差异走 HostAdapter 能力位）。第5项对齐LiquidTab：框架信号（setContentView/addContentView/onContentChanged/焦点/decor layout+attach/底栏attach-detach）汇入onFrameworkSignal即时coalesced discovery/tick，首次attempt不固定等待，200ms poll只作兜底（tick分频以拍校准不拉长） |
| `LayoutGuard.java` | 第7项布局守卫登记表：记原值+目标值，setter分发点（setPadding/setLayoutParams/setTranslationY）赋值前改回、requestLayout分发点补直接改LP字段、preDraw enforceAll兜底；hide整表挂起/show恢复/detach注销。平台通用让位与各家Chrome写入共用 |
| `DexContract.java` | 第15项DEX语义契约解析：已知名快路命中零扫描，落空才枚举宿主DEX类名（不加载不触发static init），名字预筛+结构门控（父类/接口/方法字段签名/构造器）打分，低分/歧义拒选回落，预算封顶+缓存 |

## 玻璃组件层

Kyant 官方 backdrop 库 + catalog 组件原文（`liquid/`），采样与隔离渲染在平台根目录。

| 文件 | 用途 |
|---|---|
| `Backdrop.java` | 玻璃底下那块真实画面（层按身份保留帧+认层迟滞（扫落空不误杀活层）、最后一帧好画面2.5s宽限（淘宝/番茄/京东采样回退修）、采样器与层抓帧双通道并行（采样器没出帧层通道照抓，不二选一断采）、认层扫描剪采样区外clipChildren子树、瞬时抓帧失败不丢旧帧+立刻重试、区域尺寸变不清采样帧、ui层1s定期刷新、无帧重扫+不停泵、PixelCopy看门狗、纹理四分之一分辨率、视频页不上移取景）。 |
| `DockLayer.java` | Dock 玻璃层的最小接口。 |
| `SideRail.java` | 右侧竖玻璃条数据（iPhone Duo 式，各家认控件抓位图，平台转发）。 |
| `FallbackDock.java` | 兜底玻璃层：纯 Java + Canvas，不依赖 Compose / Miuix。 |
| `IsoDock.java` | 玻璃层的外壳：把 Compose + Miuix 那一整套放进独立类加载器里跑。 |
| `DampedDragAnimation.kt` | Kyant 原版阻尼拖动动画（弹簧跟随/按压进度/速度形变） |
| `DragGestureInspector.kt` | Kyant 拖动手势识别（两段式 awaitFirstDown+消费检查） |
| `InteractiveHighlight.kt` | Kyant 原版按压泛光高光手势与 shader |
| `LiquidBottomTab.kt` | Kyant 原版单格组件（图标+文字，取样层标记） |
| `LiquidBottomTabs.kt` | Kyant 原版底栏组件（容器/取样层/胶囊三层，仅选中胶囊可拖，staticContainer 容器静态供设置页预览拖动，适配项见文件头） |
| `LiquidToggle.kt` | Kyant 原版液态开关组件（设置页开关用，dark 由设置主题传入，accentOverride 可换开启色供 Monet 强调色，适配项见文件头） |
| `IsoOverlay.kt` | 玻璃层本体（独立类加载器）：Dock 绘制/图标文字/角标/收起动画/采样合成 |
| `SettingsModel.kt` | 设置界面与配置存储的窄接口（隔离渲染器用） |

## 设置与日志

| 文件 | 用途 |
|---|---|
| `GlassDockMiuix.kt` | 设置页 UI（Compose+Miuix，iOS 规范）：底部四格 Dock（应用/主题/日志/关于），大标题应用名，关于页按预览（真应用图标+名称/版本/一句话+版本/仓库/作者/开源协议卡+更新日志/鸣谢卡，鸣谢点进去头像名称列表（关于页顶上无标题、鸣谢子页只留返回箭头）——Kyant0/YuKongA/LSPosed官方GitHub头像base64文本存app/assets/credits离线解码可看（快照推送只收UTF-8）、点行开对应GitHub，外链点按开浏览器），应用页 LSPosed 状态卡（实色），主题页 KernelSU 主题设置布局（居中手机预览（预览Dock按真机比例缩密度渲染不变形、胶囊可拖容器静态不位移）+主题/界面风格右边方框弹窗+Monet调色盘选项卡：Monet默认关，开了出强调色15色，选了非默认色才出色彩风格/色彩标准，种子色进MiuixTheme，弹窗悬浮覆盖背景变暗、选中主色字打勾；液态玻璃版Monet开时强调色扩到整页控件——行图标/LiquidToggle开启色/选项触发器/选项与日志弹窗/总开关与宿主启用点/分类计数/玻璃卡面与顶栏带跟scheme.primary生成色走、背景保持单色、状态卡保持KernelSU绿、关Monet回Kyant蓝绿原样，预览Dock选中胶囊可拖且容器静态不缩放位移），顶栏模糊随风格分版不混（Miuix=JMComicX高斯miuix-blur textureBlur半径30表面色α0.82整条无渐隐、API<33退实色；液态玻璃=Kyant渐进AlphaMask渐隐），液态玻璃版深/浅单色底不要彩色背景，卡片/开关/下拉触发器/弹窗随界面风格分版不混（液态玻璃：玻璃卡+LiquidToggle+右边方框+页面内悬浮层采样内容层做Kyant DialogContent真玻璃——colorControls/blur浅16深8/lens24-48 depthEffect/Highlight.Plain/容器浅#FAFAFAα0.6深#121212α0.4/圆角40，独立Dialog窗口采不到backdrop只能近实色、浅色与miuix面板无区别故不用；Miuix：miuix Card（卡面surfaceContainerHighest高页面底一档，默认surfaceContainer与页面底同色卡框看不见；几何与玻璃卡统一顶距12/圆角24/内上下6，切换内容不位移）+miuix Switch+右边方框触发器（与液态一致）+Dialog窗口surfaceContainer实色面板无描边，顶栏高斯混合色用页面底background与页面同色（原surface露一截异色），整套颜色走scheme使Monet强调色生效），弹窗不限高不滚动整列展开、下方放得下朝下放不下朝上；日志页查看日志/日志自动上传两弹窗同分版（液态玻璃根层悬浮层真玻璃、Miuix Dialog实色走scheme，内容本体共用），弹窗开合进度驱动spring（面板缩放/淡入+dim淡入淡出、退场播完才移除，原AnimatedVisibility(visible=true)不播入场且关闭硬切），应用分类抽屉expand/shrinkVertically+淡入淡出、箭头旋转同步 |
| `DockPrefs.java` | Aurora Dock 自己的配置；Dock 尺寸固定常量（高64/四格留白40/五格24/离底8），不再是设置项。 |
| `LogBridge.kt` | 设置页读日志的窄接口。 |
| `LogBus.java` | 微信进程里的运行日志 -> 模块设置页。 |
| `LogReceiver.java` | 模块进程里的日志接收端。 |
| `LogStore.java` | 设置页用的日志文件。 |
| `LogUploader.java` | 运行日志自动上传（0.2.12）。 |
| `ReceiverGuard.java` | 广播来源校验。 |
| `SettingsActivity.java` | 设置页入口。 |
| `SettingsHost.kt` | 把 Compose 版的设置界面挂到模块自己的 Activity 上。 |
| `SettingsProvider.java` | 模块设置对外只读通道（0.2.12）。 |
| `SettingsRequestReceiver.java` | 模块进程侧的设置请求接收端（0.2.15 前置）。 |
| `SettingsState.kt` | 设置页的状态：读写 DockPrefs（模块进程和宿主进程共用同一份），改一项就广播给所有启用的宿主。 |
| `SettingsSync.java` | 设置界面（模块进程）→ 抖音进程 的即时同步通道。 |

## 共享层（机制共享，判据不共享）

| 文件 | 用途 |
|---|---|
| `ChromeKit.java` | 各家里共用的页面小工具（0.2.0）。 |
| `HostAdapter.java` | 单个宿主的「差异表」（0.2.0）。含 videoPageKeepNative 能力位：七家视频区（IG Reels/YT Shorts/番茄短剧/淘宝逛逛/京东逛/拼多多视频/支付宝视频）保留原生——不抬控件、不去底色、不延伸，抖音快手不声明不受影响（用户 2026-12-17 定）。 |
| `HostChrome.java` | 页面规则的调度（0.2.1）。 |
| `HostPolicy.java` | 单家宿主的策略基类（0.1.113）。 |
| `HostRegistry.java` | 宿主登记表（0.2.0）：包名 → Adapter。 |
| `GenericChrome.java` | 通用窗口链拉伸页面规则（仅仍在用的宿主走，见各家 applyChrome） |
| `Hosts.java` | 宿主清单的门面（0.2.0）。 |
| `HostPolicies.java` | 宿主策略的门面。 |
| `LiquidTabPort.java` | LiquidTab 移植层（0.1.69）。视频区保留原生时只摘底栏自己，外壳底色/占位回收/底栏带扫停。 |
| `NativeGlyphs.java` | 共享图标字形库：多家共用的通用字形 + 各家 Glyphs 共用的笔刷。 |
| `IconKind.java` | 自绘图标的形状编号（0.2.5 从 HostIcons 抽出）。 |
| `HostIcons.java` | 图标栅格化与缓存：按各家 Glyphs 路径高清栅格两态位图 |
| `NativeAssets.java` | 各家官方图标资源登记（内建原图） |
| `NativeIcons.java` | 原生底栏图标/头像抓取与验收（末格头像通道） |
| `IconPick.java` | 一格图标从哪来：优先用宿主自己那份图形，其次内建原生矢量，最后才是手绘兜底。 |
| `ShapeKit.java` | 从一个图标的位图里推出「另一个状态」的那一套。 |
| `DockIcons.java` | 通用图标形状判定（标签→形状编号，含中间＋识别） |
| `SelfMask.java` | 本模块自己施加的 alpha 遮罩登记表。guardBackground 预登记（当下无底色也进表，丝目/电信防后写底色闪现）。含整树还原（视频区保留原生进格时非底栏层背景/alpha 还回宿主）。 |
| `VideoSampler.java` | 视频帧采样器接口（各视频宿主在自己 Adapter 声明实例）。 |
| `SurfaceVideoSampler.java` | 视频面抓帧：SurfaceControl→PixelCopy→TextureView，真帧进 backdrop 模糊（PixelCopy回调独立线程、SC不可用latch、目标位图复用、探针认层迟滞+同轮换探针重试、认层剪隐藏子树（预算不被屏外页吃光）、面积门槛改重叠盖条带一半（信息流嵌视频面也认）、capturing看门狗、帧2.5s宽限）。 |
| `Glass.java` | Aurora Dock 的公共常量与日志。 |

## 宿主分类（21 家）

### 阿里云盘 `apps/aliyun/`

| 文件 | 用途 |
|---|---|
| `AliyunAdapter.java` | 阿里云盘（com.alicloud.databox）的适配入口。 |
| `AliyunAssets.java` | 阿里云盘 的「素材与文案」：包名、格数、标签、品牌色、设置页里的名字与描述。 |
| `AliyunChrome.java` | 阿里云盘的页面规则（0.2.7，0.2.25 按官方包结构重修）。 |
| `AliyunGlyphs.java` | aliyun 专属图标字形（自 NativeGlyphs/HostIcons 迁入本家分类）。 |
| `AliyunPages.java` | 阿里云盘 的「页面判据」：什么时候该收、视频页怎么认、点击怎么派发。 |
| `AliyunSweep.java` | 阿里云盘 的「让位与底色」开关：底栏归零、逐帧守卫、硬扫、内容让位、原生布局。 |

### 得物 `apps/dewu/`

| 文件 | 用途 |
|---|---|
| `DewuAdapter.java` | 得物（com.shizhuang.duapp）的适配入口。 |
| `DewuAssets.java` | 得物 的「素材与文案」：包名、格数、标签、品牌色、设置页里的名字与描述。 |
| `DewuGlyphs.java` | dewu 专属图标字形（自原内建 PNG 资源描摹轮廓，品牌色保留）。 |
| `DewuPages.java` | 得物 的「页面判据」：什么时候该收、视频页怎么认、点击怎么派发。 |
| `DewuSweep.java` | 得物 的「让位与底色」开关：底栏归零、逐帧守卫、硬扫、内容让位、原生布局。 |

### 抖音 `apps/douyin/`

| 文件 | 用途 |
|---|---|
| `DouyinAdapter.java` | 抖音（com.ss.android.ugc.aweme）的适配入口。 |
| `DouyinAssets.java` | 抖音 的「素材与文案」：包名、格数、标签、品牌色、设置页里的名字与描述。 |
| `DouyinPages.java` | 抖音 的「页面判据」：什么时候该收、视频页怎么认、点击怎么派发。 |
| `DouyinGlyphs.java` | 抖音字形：四格 Remix A 套 + 中间＋官方双色宽形。 |
| `DouyinSideRail.java` | 抖音右侧点赞/评论/收藏/分享竖玻璃条认控件+抓位图（只视频频道，商城/团购/精选等非视频不认，Bridge.sideRailAllowed 门控），贴原生控件走（控件缓存逐帧快跟、缺颗补认、四边距50dp宽）；扫描剪屏外整宽子树（tab pager 多页同树吃预算，朋友页竖条不出），未认到打诊断行。 |
| `DouyinTexture.java` | 类名锚点走DexContract契约解析（已知名快路、改名结构反推、歧义拒选）； 抖音视频输出切原生 TextureView：保留名锚点+签名结构认工厂，自校验失败回落帧捕获。 |
| `DouyinSweep.java` | 抖音 的「让位与底色」开关：底栏归零、逐帧守卫、硬扫、内容让位、原生布局。 |

### 番茄小说 `apps/fanqie/`

| 文件 | 用途 |
|---|---|
| `FanqieAdapter.java` | 番茄小说（com.dragon.read）的适配入口。 |
| `FanqieAssets.java` | 番茄小说 的「素材与文案」：包名、格数、标签、品牌色、设置页里的名字与描述。 |
| `FanqieChrome.java` | 番茄小说的页面规则（0.2.7 重写）。短剧保留原生：不扩 pager/页根、不抬控件，已扩已抬还原；非短剧页铺底+悬浮抬高照常。 |
| `FanqieGlyphs.java` | 番茄字形：五格 Remix A 套 + 通用兜底 book/shelf/drama。 |
| `FanqiePages.java` | 番茄小说 的「页面判据」：什么时候该收、视频页怎么认、点击怎么派发。 |
| `FanqieSweep.java` | 番茄小说 的「让位与底色」开关：底栏归零、逐帧守卫、硬扫、内容让位、原生布局。 |
| `FanqieTexture.java` | 类名锚点走DexContract契约解析（已知名快路、改名结构反推、歧义拒选）； 番茄短剧切 TextureView：TTPlayerView viewType=2 + VideoViewConfig.enableSurfaceView=false 双锚点，自校验回落帧捕获。 |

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

### 京东 `apps/jd/`

| 文件 | 用途 |
|---|---|
| `JdAdapter.java` | 京东（com.jingdong.app.mall）的适配入口。 |
| `JdAssets.java` | 京东 的「素材与文案」：包名、格数、标签、品牌色、设置页里的名字与描述。 |
| `JdChrome.java` | 京东购物车底部结算栏上抬；逛页逐帧压底栏外壳（NavBgBlur/NavBoxContainer 等，保留原生不含原生栏外壳）。 |
| `JdGlyphs.java` | 京东底栏字形（官方 main_bottom_tab_* 原图逐色层转换）。 |
| `JdPages.java` | 京东 的「页面判据」：什么时候该收、视频页怎么认、点击怎么派发。 |
| `JdSweep.java` | 京东 的「让位与底色」开关：底栏归零、逐帧守卫、硬扫、内容让位、原生布局。 |

### 快手 `apps/kuaishou/`

| 文件 | 用途 |
|---|---|
| `KuaishouAdapter.java` | 快手（com.smile.gifmaker）的适配入口。 |
| `KuaishouAssets.java` | 快手 的「素材与文案」：包名、格数、标签、品牌色、设置页里的名字与描述。 |
| `KuaishouPages.java` | 快手 的「页面判据」：什么时候该收、视频页怎么认、点击怎么派发。 |
| `KuaishouSweep.java` | 快手 的「让位与底色」开关：底栏归零、逐帧守卫、硬扫、内容让位、原生布局。 |
| `KuaishouTexture.java` | 类名锚点走DexContract契约解析（已知名快路、改名结构反推、歧义拒选）； 快手钉 TextureView：默认已是 Texture，setSurfaceType(0) 钉 1 防服务端配置翻转，HDR 的 2 放行。 |
| `KuaishouGlyphs.java` | 快手字形：四格 Remix A 套（精选 sparkling-2）+ 中间＋官方橙块白十字。 |
| `KuaishouChrome.java` | 快手选中探针（标签颜色）、频道底色带清除（带层 guardBackground 预登记逐帧摘、商城带高上限 280dp）、控件固定抬高 Dock 上方 4dp、首页/我展开抽屉判据（宽≤92%+叠兄弟浮层+100ms 迟滞确认，防商城分类栏误认闪现）。 |

### 陌陌 `apps/momo/`

| 文件 | 用途 |
|---|---|
| `MomoAdapter.java` | 陌陌（com.immomo.momo）的适配入口。直播面声明SurfaceVideoSampler抓帧+快泵。 |
| `MomoAssets.java` | 陌陌 的「素材与文案」：包名、格数、标签、品牌色、设置页里的名字与描述。 |
| `MomoChrome.java` | 陌陌右下角悬浮按钮上抬（用户截图：小宇宙蓝 pill / 消息圆形按钮 / 直播粉 pill， |
| `MomoGlyphs.java` | 陌陌专属图标字形，全部取自官方包： |
| `MomoPages.java` | 陌陌 的「页面判据」：什么时候该收、视频页怎么认、点击怎么派发。 |
| `MomoSweep.java` | 陌陌 的「让位与底色」开关：底栏归零、逐帧守卫、硬扫、内容让位、原生布局。 |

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

### QQ `apps/qq/`

| 文件 | 用途 |
|---|---|
| `QqAdapter.java` | QQ（com.tencent.mobileqq）的适配入口。 |
| `QqAssets.java` | QQ 的「素材与文案」：包名、格数、标签、品牌色、设置页里的名字与描述。 |
| `QqDockController.java` | QQ 底部导航栏 → 液态玻璃 Dock。第5项信号认栏（setContentView双层/addView底栏类/Fragment信号即时discovery，poll 400ms兜底；装上时底栏0x0基线未落准则布局完补记、补记前不启用遮挡判据）+第7项QqLayoutGuard分发点守卫+tick泵位图采样（此前只有painter，painter停用即整页没模糊） |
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
| `TaobaoChrome.java` | 淘宝 的页面规则（0.2.0：从 LiquidTabHosts 拆出来的一家一份）。 |
| `TaobaoGlyphs.java` | taobao 专属图标字形（自原内建矢量资源逐路径转换，品牌色保留）。 |
| `TaobaoPages.java` | 淘宝 的「页面判据」：什么时候该收、视频页怎么认、点击怎么派发。 |
| `TaobaoSweep.java` | 淘宝 的「让位与底色」开关：底栏归零、逐帧守卫、硬扫、内容让位、原生布局。 |

### 中国电信 `apps/telecom/`

| 文件 | 用途 |
|---|---|
| `TelecomAdapter.java` | 中国电信（com.ct.client）的适配入口。 |
| `TelecomAssets.java` | 中国电信 的「素材与文案」：包名、格数、标签、品牌色、设置页里的名字与描述。 |
| `TelecomChrome.java` | 中国电信的页面规则：单链铺底（摘 ABOVE 规则扩到屏底+padding 补偿）+ 自有清底带 + 底栏整棵子树 guardBackground 预登记逐帧守卫（防后写底色闪现）+ 渐变底不钳 bounds 随容器延伸铺满（钳了延伸区透窗口 #f8f8f8 两色，12:47 日志实证）+ 不刷窗口背景只留底色诊断行 + 14.0.0 导航 inset 归零防顶掉（窗口短一截透白底）+ 看看/逛逛图标抓原生 drawable 原图（包内无新资源、运行时下发）。 |
| `TelecomGlyphs.java` | 中国电信底栏字形（官方 ic_main_* 原图逐色层转换，选中态电信蓝；消息真机为铃铛；14.0.0 看看/逛逛存运行时抓到的原生原图）。 |
| `TelecomPages.java` | 中国电信 的「页面判据」：什么时候该收、视频页怎么认、点击怎么派发。 |
| `TelecomSweep.java` | 中国电信 的「让位与底色」开关：底栏归零、逐帧守卫、硬扫、内容让位、原生布局。 |

### 腾讯先锋 `apps/tencentpioneer/`

| 文件 | 用途 |
|---|---|
| `TencentPioneerGlyphs.java` | 腾讯先锋底栏字形（7.10.0.7012001 官方包 app_home_icon_* / app_tab_icon_cfactory_add 原图逐色层转换，官方色保留）。 |
| `TxfAdapter.java` | 腾讯先锋（com.tencent.gamereva）的适配入口。 |
| `TxfAssets.java` | 腾讯先锋 的「素材与文案」：包名、格数、标签、品牌色、设置页里的名字与描述。 |
| `TxfDock.java` | 腾讯先锋（0.1.154，单独文件）。 |
| `TxfPages.java` | 腾讯先锋 的「页面判据」：什么时候该收、视频页怎么认、点击怎么派发。 |
| `TxfSweep.java` | 腾讯先锋 的「让位与底色」开关：底栏归零、逐帧守卫、硬扫、内容让位、原生布局。 |

### 百度贴吧 `apps/tieba/`

| 文件 | 用途 |
|---|---|
| `TiebaAdapter.java` | 百度贴吧（com.baidu.tieba）的适配入口。 |
| `TiebaAssets.java` | 百度贴吧 的「素材与文案」：包名、格数、标签、品牌色、设置页里的名字与描述。 |
| `TiebaChrome.java` | 百度贴吧左下角「管理」＋按钮上抬（用户截图：消息页左侧栏底部蓝色＋/管理， |
| `TiebaGlyphs.java` | 贴吧专属图标字形：四格两态取自官方包 22.15.5.0 内 xxhdpi 73×73 WebP 原图 |
| `TiebaPages.java` | 百度贴吧 的「页面判据」：什么时候该收、视频页怎么认、点击怎么派发。 |
| `TiebaPublish.java` | 类名锚点走DexContract契约解析（已知名快路、改名结构反推、歧义拒选）； 贴吧中间那颗「+」—— 0.1.48 重写。 |
| `TiebaSweep.java` | 百度贴吧 的「让位与底色」开关：底栏归零、逐帧守卫、硬扫、内容让位、原生布局。 |

### 中国联通 `apps/unicom/`

| 文件 | 用途 |
|---|---|
| `UnicomAdapter.java` | 中国联通（com.sinovatech.unicom.ui）的适配入口。 |
| `UnicomAssets.java` | 中国联通 的「素材与文案」：包名、格数、标签、品牌色、设置页里的名字与描述。 |
| `UnicomChrome.java` | 中国联通的页面规则（0.2.7；底色修复见下；占位条绘制前防闪+导航栏状态诊断）。 |
| `UnicomGlyphs.java` | 中国联通底栏字形（官方 main_tab_* 原图逐色层转换，选中态联通红）。 |
| `UnicomPages.java` | 中国联通 的「页面判据」：什么时候该收、视频页怎么认、点击怎么派发。 |
| `UnicomSweep.java` | 中国联通 的「让位与底色」开关：底栏归零、逐帧守卫、硬扫、内容让位、原生布局。 |

### 微信 `apps/wechat/`

| 文件 | 用途 |
|---|---|
| `WechatAdapter.java` | 微信（com.tencent.mm）的适配入口。 |
| `WechatAssets.java` | 微信 的「素材与文案」：包名、格数、标签、品牌色、设置页里的名字与描述。 |
| `WechatGlyphs.java` | wechat 专属图标字形（自 NativeGlyphs/HostIcons 迁入本家分类）。 |
| `WechatPages.java` | 微信 的「页面判据」：什么时候该收、视频页怎么认、点击怎么派发。 |
| `WechatSweep.java` | 微信 的「让位与底色」开关：底栏归零、逐帧守卫、硬扫、内容让位、原生布局。 |
| `WxChatFragment.java` | 微信 8.0.5x 的聊天页不是 Activity，而是 LauncherUI 里的 Fragment。 |
| `WxDockController.java` | 把微信底部那条原生导航栏换成悬浮液态玻璃 Dock。第5项信号认栏（setContentView双层/addView底栏类/底栏创建即时discovery，poll 400ms兜底）+第7项WxLayoutGuard分发点守卫 |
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

### 闲鱼 `apps/xianyu/`

| 文件 | 用途 |
|---|---|
| `XianyuAdapter.java` | 闲鱼（com.taobao.idlefish）的适配入口。 |
| `XianyuAssets.java` | 闲鱼 的「素材与文案」：包名、格数、标签、品牌色、设置页里的名字与描述。 |
| `XianyuChrome.java` | 闲鱼 的页面规则（0.2.0：从 LiquidTabHosts 拆出来的一家一份）。 |
| `XianyuGlyphs.java` | xianyu 专属图标字形（自 NativeGlyphs/HostIcons 迁入本家分类）。 |
| `XianyuPages.java` | 闲鱼 的「页面判据」：什么时候该收、视频页怎么认、点击怎么派发。 |
| `XianyuSweep.java` | 闲鱼 的「让位与底色」开关：底栏归零、逐帧守卫、硬扫、内容让位、原生布局。 |

### YouTube `apps/youtube/`

| 文件 | 用途 |
|---|---|
| `YoutubeAdapter.java` | YouTube（com.google.android.youtube）的适配入口。 |
| `YoutubeAssets.java` | YouTube 的「素材与文案」：包名、格数、标签、品牌色、设置页里的名字与描述。 |
| `YoutubeChrome.java` | YouTube 的页面规则（推入页/弹层判据、「你」页主滚动容器底部内边距补偿末项停 Dock 上方）。 |
| `YoutubeExtend.java` | YouTube Shorts 保留原生：不延伸/不抬控件/不摘底色带（旧整套已删），只扫视频面换 TextureView 供采样。 |
| `YoutubeGlyphs.java` | youtube 专属图标字形（自 NativeGlyphs/HostIcons 迁入本家分类）。 |
| `YoutubePages.java` | YouTube 的「页面判据」：什么时候该收、视频页怎么认、点击怎么派发。 |
| `YoutubeSweep.java` | YouTube 的「让位与底色」开关：onlyOwnBar 只动底栏自己那一支、关逐帧守卫防页脚误删、内容让位、原生布局。 |
| `YoutubeTexture.java` | 类名锚点走DexContract契约解析（已知名快路、改名结构反推、歧义拒选）； YouTube Shorts 自建换 TextureView：无原生分支，单裸 SurfaceView 原位换面+伪造 holder 交付 Surface，无帧装回回落捕获。 |

### 丝目 `apps/simu/`

| 文件 | 用途 |
|---|---|
| `SimuAdapter.java` | 丝目（com.wuhui.magpie）的适配入口。直播格声明SurfaceVideoSampler抓帧+快泵。 |
| `SimuAssets.java` | 丝目 的「素材与文案」：包名、格数、标签、品牌色、设置页里的名字与描述。 |
| `SimuGlyphs.java` | 丝目专属图标字形：自官方包 5.18.0 tab_* PNG alpha 轮廓追踪。 |
| `SimuPages.java` | 丝目 的「页面判据」：什么时候该收、视频页怎么认、点击怎么派发。 |
| `SimuSweep.java` | 丝目 的「让位与底色」开关：底栏归零、逐帧守卫、硬扫、内容让位、原生布局。 |
| `SimuChrome.java` | 丝目首页整屏卡片保留抬高（页面根 paddingBottom=Dock 上方 4dp，页面背景自然铺到 Dock 后不刷猜测纯色；选中格判首页）；其它页内容铺到 Dock 后（下边距归零）+ 滚动容器/页面根 paddingBottom 补偿末项停 Dock 上方 4dp + 原生栏底 guardBackground 预登记逐帧守卫（底栏整棵子树，当下无底色也登记，宿主后写底色绘制前同帧摘、防闪现）+ GenericChrome 窗口链拉伸/导航 inset 归零 + 自家祖先链（含 rootView/content）拉满父层、container 拉满、inset 监听器逐轮认身份防宿主顶掉、逐格几何诊断（2026-12-17 除我的外都有底色：浅色页内容链短一截透深色窗口底，我的页深色同色看不见；日志无丝目段属推断）内容铺到物理屏底（内容链停 2707/屏 2772，底下透窗口底；刷窗口色改了页面背景已删）+ 导航栏色/分隔线逐轮压透明。 |

### 支付宝 `apps/alipay/`

| 文件 | 用途 |
|---|---|
| `AlipayAdapter.java` | 支付宝（com.eg.android.AlipayGphone）的适配入口。 |
| `AlipayChrome.java` | 支付宝页面规则：壳层整宽薄祖先+底栏子树预登记逐帧守卫摘底色、导航 inset 归零内容铺屏底（日志 0.2.37 壳 1280x257 反复压掉、采样恒纯色判读）。 |
| `AlipayAssets.java` | 支付宝 的「素材与文案」：包名、格数、标签、品牌色、设置页里的名字与描述。 |
| `AlipayGlyphs.java` | 支付宝专属图标字形：自官方包 12.12.66.8000 tab_selected_effect_* PNG 轮廓追踪。 |
| `AlipayPages.java` | 支付宝 的「页面判据」：什么时候该收、视频页怎么认、点击怎么派发。 |
| `AlipaySweep.java` | 支付宝 的「让位与底色」开关：底栏归零、逐帧守卫、硬扫、内容让位、原生布局。 |

## 抖音移植层 `src/io/github/offlineglass/`

| 文件 | 用途 |
|---|---|
| `GlassShim.kt` | 抖音移植件需要的两个宿主接口垫片（GlassHostLayout/GlassInstaller） |
| `DouyinBridge.kt` | 抖音移植层 Java 入口：每帧驱动+清除线折算+行状态；频道底带延伸只确证非视频页放行（读到商城/精选/团购/经验或商城 pmr 层即放行、热点确证无视频面才放行，不叠格下标；频道打分按对比度认深/浅两版选中字）、进视频页还原延伸容器防画面被顶没，底色带诊断行带频道/格/放行状态；竖条门控朋友格优先于残留频道、频道持续读空600ms放行几何扫描（朋友无频道栏+格下标读不到，旧锁存永假），频道扫描剪屏外子树，门控变化打日志；insets 导航栏底归零（只动 navigationBars，内容/视频铺物理屏底不靠延伸顶画面）。 |
| `DouyinControlMarginGuard.kt` | 抖音控件边距守卫（移植件）+ padding 守卫（控件根 paddingBottom 目标值 requestLayout 前写回，冻结/overlay/翻页挂起） |
| `DouyinFeedCornerMasks.kt` | 抖音 feed 圆角遮罩处理（移植件） |
| `DouyinPageController.kt` | 抖音页面几何与控件避让（LiquidTab 原样移植，死方法已删）；主扫描剪屏外整宽子树防 tab pager 多页同树吃预算；控件根抬高改 LiquidTab 路子：容器 paddingBottom 顶控件、视频面不动，padding 守卫钩子维护不轮询写回（进度/胶囊紧凑浮件仍 margin）。 |

---
共 192 个源文件（Java+Kotlin）。
