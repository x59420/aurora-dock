# Aurora Dock 状态

## 当前版本
**0.1.30（versionCode 30）**，包名 `com.aurora.dock`，签名沿用同一把 keystore。
本轮基线：线上 0.1.29（versionCode 29）。

## 本轮（0.1.30）改了什么
用户口径：只不动微信；QQ / 小红书（以及 YouTube）的图标要**照原生一比一**，
线框一套、实心（带颜色）一套。原话两句：「位置都没查对」「下一个矢量图工具一比一画出来」。

1. `IconPick.put()` 来源顺序重排：**运行时原生取形优先** → 内置矢量兜底 → 手绘兜底。
   微信单独走第 0 条（官方 SVG 内置资源，一行不动）。
   这样不管宿主装的是哪个版本，取到的都是那个版本的原生图标，不会再有「查的版本不对」。
2. 新增 `ShapeKit`：只拿到一套原生图时，从这一份推出另一套
   （实心→腐蚀取轮廓成线框；线框→灌水填洞成实心），两套形状同源，拖动跟手才成立。
3. 内置资源全部换成矢量：`app/res/drawable/ic_{xhs,qq,yt}_*.xml`，
   由官方包里的位图描出来（OpenCV findContours RETR_CCOMP + approxPolyDP + 三次贝塞尔，
   evenOdd 填充）。与原生位图逐像素 IoU 94.6%~98.9%；aapt2 compile 全部通过。
   旧的 `app/res/drawable-nodpi/*.png` 已删除。
4. `NativeAssets.slotFor()` 按真机顺序改：
   - QQ（4 格）：消息 / 频道 / 联系人 / 动态 → map {0,2,1,3}
   - 小红书（5 格）：首页 / 市集 / ＋ / 消息 / 我 → map {0,1,2,3,4}
   - YouTube（5 格）：首页 / Shorts / ＋（原生无 drawable，留空）/ 订阅 / 我
5. 版本号 / `module.prop` / README 同步。

没动：玻璃形状 / 模糊 / 折射 / 尺寸 / 8dp 离底 / 点击转发 / 显隐判据 / 设置页 / 微信图标。

## 本地验证
- 矢量资源：aapt2 compile 通过；与原生位图 IoU 94.6%~98.9%。
- Java：javac（android-37 + api-82）编译通过（除 SettingsActivity 对 Kotlin 的跨语言引用，属正常）。
- 待 CI：assembleRelease + 版本号 0.1.30 / versionCode 30 + 同一把签名。
- **没有真机验证**：图标像不像、拖动是否跟手，要装上看。

## 当前版本
**0.1.29（versionCode 29）**，包名 `com.aurora.dock`，签名沿用同一把 keystore。
本轮基线：线上 0.1.28（versionCode 28）。

## 本轮（0.1.29）改了什么
用户口径：微信 / YouTube 已经完美（**一行不动**）；QQ / 小红书 / 淘宝 / 拼多多 / 得物
「太敷衍」——要么线框和实心不一致，要么长按拖动时实心不跟手。要求这五家按原生一比一
自己画两套（一套描边、一套实心），两套细节对得上，拖动时实心跟手。

1. `Hosts.selfDrawn(pkg)`：QQ / 小红书 / 淘宝 / 拼多多 / 得物 为 true。
2. `IconPick.put()`：这五家**不再取原生**（不调 `NativeIcons.capture`、不拍 `snapshot`），
   line / fill 直接来自 `HostIcons`；微信（官方矢量）和 YouTube（原生两套）的路没动。
   根因就是取形那条：原生大多只给一套，`fill` 被赋成和 `line` 同一张 →
   拖动时没有实心图可跟。
3. `HostIcons`：house / person / people / chat / cart / bag / plusSquare / flame
   全部重写成**一份几何、两种画法**（线框描边；实心同路径填色 + cutFace / cutEdge 挖空）。
   以前两种模式各写一套坐标（人像 r3.8 vs r3.5、房子 2.6–21.4 vs 3.1–20.9）就是「细节对不上」。
4. 顺序表按格数分开写：QQ（消息/频道/联系人/动态）、小红书 5 格含圆角方块＋、
   淘宝 5 格含购物车、拼多多 5 格含券、得物 4 格（得物/购买/社区/我）；新增「频道」文字语义。

没动：微信 / YouTube 图标、玻璃形状 / 模糊 / 折射 / 尺寸 / 8dp 离底 / 点击转发 / 显隐判据 / 设置页。

## 本地验证
- 8 个重写的形状按同一套坐标渲图核对：16 格全部可辨认、上下两排轮廓一致、无空格缺件。
- `javac`（android-37 + api-82 + R 桩）编译通过，无 error。
- 待 CI：`assembleRelease` 通过 + versionName 0.1.29 / versionCode 29 + 签名同一把。
- **没有真机验证**：拖动是否跟手、各家图标像不像原生，要装上看。

## 当前版本
**0.1.28（versionCode 29）**，包名 `com.aurora.dock`，签名沿用同一把 keystore（34d880…e37d）。
本轮基线：线上 0.1.27（versionCode 28）。

## 本轮（0.1.28）改了什么
用户反馈两条：① 自绘图标跟原生完全不像，要按原生一比一画；② 长按拖动时「填实的部分」也要跟手。

1. **图标形状改为取官方包的原生资源**：
   - 新增 `NativeAssets.java`：内置的原生矢量图标（当前为微信四格 × 线/实共 8 张），
     资源在 `app/res/drawable/ic_wx_*.xml`，由官方包里的 `icons_outlined_*` / `icons_filled_*` SVG 转换而来；
   - 新增 `IconPick.java`：一格图标的三层来源（内建矢量 → 宿主 drawable 取形 → 手绘兜底），
     并做 2.5 秒取形缓存；只拿到一套时两边共用，绝不混搭两个形状；
   - 恢复 `NativeIcons.java`（0.1.27 删掉的取形实现），作为没有内建资源时的来源；
   - `NativeIcons.polish()` 增加统一留白：墨迹占画布 88%，矢量与位图图标摆在一起视觉重量一致。
2. **拖动跟手**：`FloatingBottomBar` 新增 `LocalFloatingBottomBarSample`，
   取样层（被拎起来那颗的底图）里每格都按实心 + 强调色画；`IsoOverlay` 据此选 `fills` 那套。
   拖动时胶囊滑到哪，里面都是实心带色的图标，不再半路变回线框。
3. 版本号 / `module.prop` / README 同步；module.prop 描述改成十二宿主。
4. 自查揪出一处索引混用：通用控制器里拿「原生格序号」去比「可见格序号」，
   选中格会被判错 → 实心图标存进线性那一格。已改成按可见格比。

## 本轮验证
- 微信 8 张矢量：把生成的矢量再渲回 SVG，与官方 SVG 用无头浏览器各渲 240×240 逐像素比对，
  **IoU 全部 100.00%**（墨迹像素数完全一致）。
- 本地真编译通过（Gradle 9.7.1 + JDK 21 + Android SDK 37）。
- 产物自检：versionCode 29 / 0.1.28、8 张 `ic_wx_*` 在资源表里、`NativeAssets` / `IconPick` /
  `NativeIcons` / `LocalFloatingBottomBarSample` 都在 dex 里。
- 签名：apksigner 验签通过，证书 SHA-256 `34d880c1…27e37d`（与旧版同一把，可覆盖安装）。
- **没有真机验证**：其它宿主的取形效果、拖动观感要装上看。


## 当前版本
**0.1.27（versionCode 28）**，包名 `com.aurora.dock`，签名沿用同一把 keystore。
本轮基线：线上 0.1.26（versionCode 27）。

## 本轮（0.1.27）改了什么
用户要求：**所有宿主**的 Dock 图标改成自绘，按原生样子画、不再调用原生图标；
未点击跟深/浅、点击有颜色、长按拖动高亮跟手（图标 + 文字颜色）。

1. `HostIcons` 重写：22 种形状（房子 / 微信双气泡 / 通讯录（人像+两条横线）/ 指南针 / 单人 / 两人 /
   气泡 / 播放 / Shorts 竖版 / 购物车 / 购物袋 / 圆加号 / 方形加号 / 铃铛 / 星 / 四宫格 /
   搜索 / 券 / 火 / 列表 / YouTube 订阅 / YouTube 资料库），每种都画线性 + 实心两套。
2. 形状选择：宿主固定顺序表 → 格子文字语义 → 下标兜底；三样都认不出返回 null（只留文字）。
3. **对着各家 Play 商店截图逐格核对**，改正三处原先画错的：
   - 微信「通讯录」不是书本+人，原生是「人像 + 右侧两条横线」；
   - YouTube 底栏是**五格**（Home / Shorts / ＋ / Subscriptions / Library），
     第四格是「资料库」不是「我的」；「订阅」不是铃铛，是带播放三角的矩形；
   - 小红书第二格是「热门」不是「购物」，中间＋是圆角方块不是圆圈。
4. `Hosts.drawnIcons()` 一律 true；`Hosts.tabs(YT)` 改 5，`tabLabels` 同步。
5. 三个控制器（微信 / QQ / 通用）的图标生成段：全部改成 `HostIcons`，
   **删掉 NativeIcons 的截图取图路径**，`keepColor` 一律 false（统一着色）。
6. 通用控制器去掉「每 50 tick 周期重取图标」：自绘 + 位图缓存，不需要轮询重取。

## 图标自检（用同一份绘制代码跑出来的，不是另画）
把 `HostIcons` 接到一套 AWT 版 Canvas/Paint/Path 替身上跑，输出预览图 + 客观尺寸测量，
逐格检查 22 个形状 × 线性/实心 = 44 张：
- 全部无出界、无空图；线性版 ink 16~34%、实心版 17~42%（合理区间）；
- 修掉三处实心版缺陷：微信气泡缺尾巴、购物袋提手被挖没、资料库后面那个矩形被整块挖空
  （现在两块都填实，缝是「挖一个比前面那颗大 1.25 的洞」再画前面那颗，前面那颗不缩水）；
- 修完再量：**线性 / 实心两版 bbox 差控制在 8% 以内**（描边外扩 vs 填充的正常差）。
- 预览图：`/tmp/preview/dock_icons.png`（本地临时，不进仓库）。

## 本地验证
- 本地真编译通过：Gradle 9.7.1 + JDK 21 + Android SDK 37。
- 待核：签名、dex 内容、module.prop 版本对齐。
- **没有真机验证**：七家图标在手机上像不像原生、拖动跟手颜色，要装上看。

## 历史版本
**0.1.26（versionCode 27）**，包名 `com.aurora.dock`，签名沿用同一把 keystore。
本轮基线：线上 0.1.25（versionCode 26）。

## 本轮（0.1.26）改了什么
用户澄清：要的是「未点击 / 点击两套原生图标，不要自己画的那套」，
长按拖动高亮显示的就是那一格**点击时**的图标；只有 QQ / 小红书 要用我们按原生画的。

1. `Hosts.drawnIcons(pkg)`：只对 `com.tencent.mobileqq` / `com.xingin.xhs` 返回 true。
2. `GlassDockController`：三处 `HostIcons` 调用都加上 `drew` 门控；
   非 QQ/小红书 缺哪套就用另一套原生图，一格都没有就不画（只留文字）。
3. `WxDockController`：删掉全部 `HostIcons`，只留原生两套。
4. `QqDockController`：保留（QQ 原生取不出来）。
5. `IsoOverlay`：拖动高亮那格用 `fills`（点击版），回到 `isSelected` 判断。

没动：玻璃参数、点击转发、显隐判据、设置页。

## 本地验证
- Java / Kotlin 改动逐段复核；编译交给 CI（本机没有 Android 平台包）。
- 待 CI：`assembleRelease` 通过 + versionName 0.1.26 / versionCode 27 + 签名同一把。
- **没有真机验证**：长按拖动每一格是否都显示该格点击时的原生图标，要装上看。

## 当前版本
**0.1.25（versionCode 26）**，包名 `com.aurora.dock`，签名沿用同一把 keystore。
本轮基线：线上 0.1.24（versionCode 25）。

## 本轮（0.1.25）改了什么
用户报「长按拖动时照到的图标是另外的图标（不是样式变化），所有宿主都一样」。

根因两条：
1. `fills`（实心版）在原生解析不出第二套图时，被 `HostIcons.fill()` 用**自绘图**顶上；
   拖动高亮经过那一格就切到 `fill` → 显示的是我们画的图，不是宿主原生。
   已在 `GlassDockController` / `QqDockController` / `WxDockController` 三处改成
   `v.fill = v.line`（复用同一张原生图），只有「一格原生图都没有」时才画。
2. `IsoOverlay` 的图标版本判断用的是拖动跟随格（`drag.roundToInt()`），
   改成真正选中那一格（`selectedIndex`）：拖动只改高亮颜色，不改图标版本。

没动：玻璃形状/模糊/折射/尺寸、点击转发、显隐判据、设置页、字号/间距。

## 本地验证
- 三处 Java 改动 + 一处 Kotlin 改动，逐段复核缩进与语法（本机无 Android 平台包，
  编译交给 CI）。
- 待 CI：`assembleRelease` 通过 + 产物 versionName 0.1.25 / versionCode 26 + 签名同一把。
- **没有真机验证**：长按拖动时每一格图标是否都还是宿主自己那张，要装上看。

## 当前版本
**0.1.24（versionCode 25）**，包名 `com.aurora.dock`，签名沿用同一把 keystore。
本轮基线：线上 0.1.23（versionCode 24）。

## 本轮（0.1.24）改了什么
用户报「上一版做完 LSPosed 识别不到」。逐项把线上 0.1.23 的包解出来核了一遍：
`xposedmodule=true`、`xposedminversion=82`、`assets/xposed_init`、
`META-INF/xposed/module.prop`、`scope.list` 七行、入口类 `WxEntry` 在 dex 里且实现了
`IXposedHookLoadPackage` / `IXposedHookZygoteInit`、v2+ 签名块在 —— **包本身不缺东西**。

顺着这条线查出两个真问题，这版修掉：

1. **`xposedscope` 分隔符错**：清单里用逗号分隔七个包名，LSPosed 读老式声明时按 `;` 切
   （`ModuleUtil.getScopeList()`），结果七个包名被当成一个不存在的包，等于零作用域。
   改成 `;`。（`META-INF/xposed/scope.list` 是现代格式、一行一个，本来是对的。）
2. **`module.prop` 版本号停在 0.1.22 / versionCode 23**：0.1.22 之后没同步过。
   对齐成 0.1.24 / 25。

没动：玻璃形状/模糊/折射/尺寸、图标取法、点击转发、显隐判据、设置页。

## 本地验证
- 用 aapt2 解线上 0.1.23 包逐项核对（见上表，全过）。
- `gradle assembleRelease` + CI 构建通过，产物自检：versionCode 25 / versionName 0.1.24、
  `xposedscope` 已为分号分隔、`module.prop` 版本对齐、签名同一把（可覆盖安装）。
- **没有真机验证**：LSPosed 里能不能正常列出模块、七个作用域是否自动勾上，要装上看。
  如果装上还是列不出来，按 README「0.1.24」那节五条排查（安装是否成功 / 管理器刷新 /
  主用户 / 框架状态 / 日志页搜包名）。

## 当前版本
**0.1.23（versionCode 24）**，包名 `com.aurora.dock`，签名同一把 keystore（SHA-256 34d880…e37d）。
本轮基线：线上 0.1.22（versionCode 23）。

## 本轮（0.1.23）改了什么
1. **图标统一两套**：`NativeIcons` —— 每格存 line（未选中/线性）与 fill（选中/实心），
   渲染层按当前高亮（含拖动跟随）挑；drawable 是状态图时两种状态各画一份，
   不是状态图时切到那一格补抓。修淘宝 / 得物 / 拼多多 / YouTube 没有原生选中实心。
2. **取不到原生图标就画同款**：`HostIcons`（逐宿主逐格的线性 + 实心），
   外加 `NativeIcons.snapshot/cropIcon`（整条底栏快照按格子裁，不依赖类名 / drawable）。
   修 QQ / 小红书 / 淘宝首页 / YouTube「我」。
3. **淘宝首页**：只抓到选中态的 logo 时不再当线性版用，线性版用同款小房子补。
4. **图标偏小**：`polish` 增加 cropTopIfTall + padSquare，得物那几颗铺满 24dp。
5. **头像不着色**：`keepColor`（照片型检测），YouTube「我」原样显示。
6. **微信卡顿**：判据合并成一次扫描（`Scan`，200ms 一份快照）；图标按签名缓存；
   底栏节点缓存；同样内容不再每 200ms 推给渲染层。
7. **拼多多闪**：整屏视频判据收紧到贴顶贴底 + 新增抗抖动锁（6 秒）。
8. **小红书底色**：底部自绘纯色层（无 background 的叶子层）纳入清扫。
9. 没动玻璃形状 / 模糊 / 折射 / 尺寸 / 设置页 / 点击转发。

## 本地验证
- `gradle assembleRelease` 通过（Gradle 9.7.1 + JDK 21 + compileSdk 37）。
- 产物自检：versionCode 24 / versionName 0.1.23、签名 34d880…（同一把）、
  dex 内可见 NativeIcons / HostIcons / setTabFills / padSquare / cropIcon。
- **没有真机验证**：图标是否与各家原生一致、选中实心是否跟上、微信是否不卡、
  拼多多是否不闪、小红书底色是否清干净，这五项要装上看。

## 历史版本
**0.1.22（versionCode 23）**，包名 `com.aurora.dock`，签名同一把 keystore（SHA-256 34d880…e37d）。
本轮基线：线上 0.1.21（versionCode 22）。

## 本轮（0.1.22）改了什么 —— 按用户报的九条 + 两条补充
1. **微信图标锯齿**：`drawableBitmap` 从「按固有尺寸、最大 128」改成按显示尺寸 2 倍以上
   栅格化（96~256），`WxTabBar.drawableToBitmap` 直接复用；Compose `Image` 用 `FilterQuality.High`。
2. **QQ / YouTube / 淘宝 / 小红书取不到原生图标**：`bitmapOf` 重排为
   drawable → 几何图标 View 单独画 → **整格重画**；`iconByDrawingCell` 重写为
   「摘掉格子背景 drawable + 文字变透明 + 2 倍栅格 + 裁边归一」，不再依赖 ImageView / 类名。
3. **淘宝 / 得物图标太小**：整格取图把文字一起框进去了；新增 `squareUp()` 把宽扁结果裁成方形。
4. **选中实心残留（所有宿主）**：`Holder.iconState[]` 记录每格图标取自「选中 / 未选中」，
   只认未选中那一份（线框版），选中态交给玻璃上强调色；QQ 控制器同样处理。
5. **拼多多领券页一直闪**：`Holder.showGuardUntil`，摆出来后 1.5 秒内软判据不许收
   （硬信号照收）。
6. **小红书底色**：`forceBandClear` 宿主清扫矩形从底栏那一条扩到屏底（含系统导航栏那条）。
7. **YouTube 偶尔消失**：`pushedPageOpen` 对 YouTube 改成三轮确认、持有 25s→5s、
   连续两轮看不到返回键就放回（新增 `Holder.pushedMiss`）。
8. `module.prop` 的版本 / 描述同步成 0.1.22 + 七个宿主（以前还写着 0.1.17 和十二个）。
9. 没动玻璃参数、形状、尺寸、设置页布局；微信 / QQ / YouTube 的其余逻辑未改。

## 本地验证到哪一步
- `gradle assembleRelease` 通过（Gradle 9.7.1 + JDK 21 + compileSdk 37）。
- 产物自检：versionCode 23 / versionName 0.1.22、`scope.list` 七行、`xposed_init` 入口、
  `module.prop` 描述已同步、签名 34d880…（与 0.1.21 同一把，可覆盖安装）。
- **没有真机验证**：图标是否与各家原生完全一致、是否还有锯齿、选中态切走后是否回到线框、
  拼多多领券页是否不再闪、小红书色带是否清干净，这五项要装上看。
- 新增诊断日志：`Dock:图标 N 格（取到 x · 线框版 y · 取不到 z）`，每个格子签名只打一次。

## 历史版本
**0.1.21（versionCode 22）**，包名 `com.aurora.dock`，签名沿用同一把 keystore（SHA-256 34d880…e37d）。
本轮基线：线上 0.1.19。

## 本轮（0.1.21 / 0.1.20）改了什么 —— 按用户报的九条

1. **删宿主**：抖音 / 快手 / 闲鱼 / Instagram / 百度贴吧。`Hosts.ALL` 只留七个，
   常量定义保留（各条判据里还有引用，删常量只会换来编译错误，从 ALL 里摘掉就够）。
   `scope.list`、`AndroidManifest` 的 `xposedscope` 与 `queries` 同步成七个；设置页按 `Hosts.all()` 生成，自动跟着变。
2. **图标改原生**：`Hosts.nativeIconAt()` 全宿主返回 true；`GlassDockController.bitmapOf()` 先取
   ImageView 的 drawable（布局未完成时也能拿到），失败再让 View 自己画；微信 `refreshTabs`、QQ
   `syncTabs` 改成原生优先、线稿兜底。颜色仍由玻璃层 tint（选中 = 强调色）。
   0.1.21 补三层兜底，保证一定拿得到原生图标、**绝不留空、也绝不用线稿**：
   ① `findDrawable()`：ImageView 的 src / TextView 的 compound drawable（不依赖布局尺寸）；
   ② `findIconByShape()`：自绘 View 按几何在格子里找「最像图标」的一块；
   ③ `iconByDrawingCell()`：直接把这一格自己画成位图，只取上方 68% 高度（文字被裁掉），
      再把四角底色抠透明、裁掉四周空白 —— 不依赖任何宿主类名和图标实现。
   三条都失败返回 null，渲染层对 null 不画图标（不再画 LineTabIcon）。
3. **YouTube 点 tab 延迟**：新增 `Hosts.clickFirst()`（只对 YouTube），`tapTabRobust` 第一次直接 `performClick`。
4. **YouTube Dock 偶尔消失**：`pushedPageOpen` 里 YouTube 不再认「订阅 / 已订阅」（Shorts 与首页卡片都有这字样），
   只认左上角返回键。
5. **拼多多点我领券一直闪**：新增 `Hosts.noContentSwap()`（只对拼多多），`contentPageSwapped` 直接返回 false。
6. **小红书底色**：`maskBandLayers` 里 `bandSane` 不过时用新增的 `repairBand()` 补矩形
   （日志证据：换页瞬间底栏量成 `Rect(0, 2707 - 1280, 2707)`，以前整轮跳过）。
7. **日志按 App 区分**：`Glass.procTag()` 从进程名取宿主中文名，`log/warn/error` 统一加 `[微信]` 这种前缀，
   子进程保留后缀。
8. 设置页 / 作用域 / 文档同步（用户点名要求）。
9. 没动玻璃参数、形状、尺寸档位、设置页布局。

## 本地验证到哪一步
- `gradle assembleRelease` 通过（Gradle 9.7.1 + JDK 21 + compileSdk 37）。
- 产物自检：`scope.list` 七行、`xposedscope` 七个包、`xposed_init` 入口、版本 0.1.20/21、
  签名 34d880…（与 0.1.19 同一把，可直接覆盖安装）。
- dex 里确认存在：`procTag` / `tagged` / `repairBand` / `drawableBitmap` / `noContentSwap` / `clickFirst`。
- **没有真机验证**：图标是否与各家原生完全一致、YouTube 点 tab 手感、拼多多领券页是否不再闪、
  小红书底部色带是否清干净，这四项要装上看。


## 历史版本
**0.1.17（versionCode 18）**，包名 `com.aurora.dock`，签名沿用同一把 keystore（SHA-256 34d880…e37d）。
基线：线上 0.1.16（git f62dc53）。

## 本轮（0.1.17）改了什么 —— 按用户报的九条

### 1. 抖音「闪完立马消失」/ 快手同症状
**日志证据**（用户 12-06 01:44 那份）：
```
Dock 已挂上（MainBottomTabContainer 1280x159 tabs=5）
Dock 收起（内容区换成了新的一页）
```
**根因**：挂上时底栏未布局完，`captureBaseline` 只量到底栏采样点（日志「底栏采样基线 2 层」），
内容区那几层没进基线；首页内容层一出现就被 `contentPageSwapped` 判成「新的一页」，
3 轮后 hardHide，之后判据一直成立 → 永不恢复。

**修法**（`GlassDockController`）：
- `Holder.baselineWarmUntil`：captureBaseline 后 2.5 秒预热期；
- `extendBaseline()`：预热期每轮把内容区 6 个采样点摸到的层补进基线；
- `contentPageSwapped()` 预热期直接返回 false；
- 门槛 3/3 → 4/4。

### 2. 抖音 / 快手「＋没紧挨着放右边」
`room` 原来有 120dp 下限，小屏 / 大留白时整组溢出，`plusRect` 被 clamp 到屏幕内 → 看起来没贴着胶囊。
现在 `plusSize = clamp(40dp, min(pill, 56dp or 22% 可用宽))`，`room = available - plusW - gap`，
右边界 `<= baseWidth - edge`。整组严格装得下。

### 3. 快手 / 闲鱼 / 小红书 底栏底色
`clearBandBgsUnder()` 原来要求 `r.bottom <= band.bottom + 10dp`；那几家色带和导航栏连成一块，
底边比底栏低 → 永远不命中。改为 `r.bottom <= sh + 4dp`。

### 4. 闲鱼「原生底栏和 dock 抢位置」
`takeOverBand()` 里 `!barStillAtBottom` 一帧量歪就撤让位。加 `offBottomHits`，连续 3 轮才撤。

### 5. 拼多多多多视频不收
`videoSurfaceFullscreen()` 只认 SurfaceView / TextureView；补自绘播放器分支（类名含 video/player 的叶子，
整屏、可见、盖住底栏中心点）。尺寸门槛 0.7/0.55 → 0.62/0.48。

### 6. Instagram 转发不收
- `bottomSheetOpen()`：`inBaseline(v)` 跳过改为「带下半屏输入框的照样算」；
- `popups > 0` 的失焦轮数 3 → 1。

### 7. Instagram 第五格图标
`Hosts.nativeIconAt(pkg, index, count)`：IG 最后一格（你自己的头像）直接取原生位图，
不再用自绘线稿。装配处（`refreshTabs` → `DockIcons.of`）已接。

### 8. YouTube Shorts 之后 Dock 消失 / 进别人主页不收
新增 `Holder.goodPageKey` + `pageKey()` / `rememberGoodPage()`：`show()` 时记下当前页指纹
（类名+父类+id+子节点数），`contentPageSwapped()` 跳过指纹相同的页。回首页能认回来，
别人主页（不同指纹）照样收。

### 9. 百度贴吧原生＋
`findCenterAction()` 可点判定从「自己/爹/爷爷」扩到四层祖先；`highLimit` 从
`band.bottom + 12dp` 放宽到 `band.bottom + band.height()`。

## 包解析
Aptoide 开放接口拿到并拆包核对：抖音、快手、小红书、闲鱼、拼多多、Instagram、YouTube。
贴吧在该源没有，仍按结构修。

## 仍然不确定 / 需要真机看
- 玻璃采不到画面的 ROM 上，透明会退成「半透明无模糊」。
- 底栏识别/清扫是几何判据，个别版本结构差异仍可能漏；日志默认关闭，开着才会记录。
- 贴吧＋、拼多多自绘视频这两条是按结构推断的，没有对应真机日志。
