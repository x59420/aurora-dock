# HoverBar 干净重写清单（2026-12-25）

> 依据：用户 2026-12-25 发的《HoverBar 干净重写任务》。
> 口径：只保留原生底栏钩子这一套；扫描、轮询、几何判据、按钮抬高整套删除，零残留。
> **没有已完工名单，22 家全部按未完成对待**——本清单 6 项一律未勾。

## 完工标准（逐家 6 项，缺一项整批不算完成）

- [ ] 精确认栏并藏原生栏
- [ ] 去底色、内容铺底
- [ ] 显隐/选中/点击跟随原生
- [ ] 角标跟随原生
- [ ] 扫描/轮询/几何判据/按钮抬高删除零残留
- [ ] 对着原生核对（用户真机）

## 逐家

| 家 | 精确认栏并藏原生栏 | 去底色、内容铺底 | 显隐/选中/点击跟随原生 | 角标跟随原生 | 扫描/轮询/几何判据/按钮抬高删除零残留 | 对着原生核对（用户真机） |
|---|---|---|---|---|---|---|
| 微信 | [ ] | [ ] | [ ] | [ ] | [ ] | [ ] |
| QQ | [ ] | [ ] | [ ] | [ ] | [ ] | [ ] |
| YouTube | [ ] | [ ] | [ ] | [ ] | [ ] | [ ] |
| 小红书 | [ ] | [ ] | [ ] | [ ] | [ ] | [ ] |
| 闲鱼 | [ ] | [ ] | [ ] | [ ] | [ ] | [ ] |
| 淘宝 | [ ] | [ ] | [ ] | [ ] | [ ] | [ ] |
| 拼多多 | [ ] | [ ] | [ ] | [ ] | [ ] | [ ] |
| 得物 | [ ] | [ ] | [ ] | [ ] | [ ] | [ ] |
| 百度贴吧 | [ ] | [ ] | [ ] | [ ] | [ ] | [ ] |
| 阿里云盘 | [ ] | [ ] | [ ] | [ ] | [ ] | [ ] |
| 腾讯先锋 | [ ] | [ ] | [ ] | [ ] | [ ] | [ ] |
| 番茄小说 | [ ] | [ ] | [ ] | [ ] | [ ] | [ ] |
| 抖音 | [ ] | [ ] | [ ] | [ ] | [ ] | [ ] |
| 快手 | [ ] | [ ] | [ ] | [ ] | [ ] | [ ] |
| 京东 | [ ] | [ ] | [ ] | [ ] | [ ] | [ ] |
| 中国联通 | [ ] | [ ] | [ ] | [ ] | [ ] | [ ] |
| 中国电信 | [ ] | [ ] | [ ] | [ ] | [ ] | [ ] |
| 陌陌 | [ ] | [ ] | [ ] | [ ] | [ ] | [ ] |
| Instagram | [ ] | [ ] | [ ] | [ ] | [ ] | [ ] |
| 丝目 | [ ] | [ ] | [ ] | [ ] | [ ] | [ ] |
| 支付宝 | [ ] | [ ] | [ ] | [ ] | [ ] | [ ] |
| Muse | [ ] | [ ] | [ ] | [ ] | [ ] | [ ] |

## 0.2.106（2026-12-25）进展：按钮抬高整套删除（第一批 8 家）

> 逐家 6 项仍全部未勾（这 8 家只是把「按钮抬高」这一个子项删掉了，
> 认栏/显隐/选中/点击/角标钩子重写、扫描与几何判据零残留都还没做完）。

| 家 | 0.2.106 删掉的抬高代码 | 残余 |
|---|---|---|
| 贴吧 | `TiebaChrome.java` 整文件删除（只有管理＋上抬） | — |
| 陌陌 | `MomoChrome.java` 整文件删除（只有右下悬浮上抬） | — |
| 拼多多 | `PddChrome` 抬高整套（fab 扫描/视频控件抬高/判据/还原，约 1040 行） | 控制器内扫描/轮询待删 |
| 联通 | `UnicomChrome` `hookFab/scanFabs/isFab` 整套 | 控制器内扫描/轮询待删 |
| 阿里云盘 | `AliyunChrome` `liftFab`（+钮抬高） | 控制器内扫描/轮询待删 |
| YouTube | `YoutubeChrome` 页脚抬升记账 `FOOTER_TRANS_*` / `restoreFooterLift` | 控制器内扫描/轮询待删 |
| 支付宝 | `AlipayChrome` 锚底控件抬高整套（`raiseAnchoredControls` 等） | 控制器内扫描/轮询待删 |
| 中国电信 | `TelecomChrome` 锚底控件抬高整套 | 控制器内扫描/轮询待删 |

0.2.107 追加：快手（`liftCouponStrip` / `liftControls` / `liftMallBackTop` / 守卫与记账整套）、
抖音（`DouyinPageLogic` 控件抬高整段 + 控制器调用点）已删。

0.2.108 再追加：番茄（`FanqieChrome` 右下悬浮抬高整套：`hookDramaLayout`/`compensateFabs`/`isFabCandidate`/还原与记账）、
Instagram（`InstagramExtend` 恒 0 抬高分支 `classifyRaise`/`relProgress`/`lastLift`）、快手两个死方法已删。
0.2.109 再追加：淘宝领券横条整套（`adjustTaobaoCoupon` / `pinCouponBottom` / `guardCoupon` / `restoreCoupon` / `isRaisedCouponTree` / `findTaobaoCoupon*` / `stripSane` / `TB_COUPON_*`）已删。
0.2.110 收尾：淘宝结算栏抬高整套（`pinSettle*` / `findSettle*` / `stripSettle*` / `TB_SETTLE*`）、
丝目首页卡片层 + 卡片外按钮行 + 绘制前守卫整套（`marginOne` / `liftBottomButtons` / `ensurePreDrawGuard` / `homeReserve`）已删。
按钮抬高这一项 21 家已全部删完（淘宝结算栏、丝目首页卡片层是最后两处）。另外删掉全仓 31 个 `if (false)` 死分支、
36 个零引用私有方法。逐家 6 项仍全部未勾（钩子重写/扫描几何零残留/真机都没做）。

## 本轮（0.2.105）已落地

- 平台层共用底栏挂载钩子 `src/com/hoverbar/app/BarAttachHook.java` **已删除**；18 家用它的家各自建
  `apps/<app>/<Prefix>BarAttachHook.java`（alipay / aliyun / dewu / fanqie / instagram / jd / kuaishou /
  momo / pdd / simu / taobao / telecom / tencentpioneer / tieba / unicom / xhs / xianyu / youtube），
  控制器引用改指本家那份。宿主钩子回各自分类，平台层不再有宿主挂载逻辑。
- 死代码复核：`docs/deadcode.md` 里 38 个零引用文件里 37 个旧版已经删掉（文档过时已更正）；
  `CreditsActivity` 仍在用（manifest / SettingsHost / 设置页），**没有删**。当前全仓零引用 .java 只剩
  `tools/EquivalenceDump.java`（离线工具，保留）。
- 清单更正：`docs/checklist-v2.md` 里 140 处「用户已核过真机」的说法全部改掉——真机项一条没验，
  只是先勾上先做完，按未验处理。

## 还没做（整批未完成的原因，如实）

1. **22 家精确认栏 / 显隐 / 选中 / 点击 / 角标的原生钩子重写**：需要各家官方包拆包定锚点（类名 / 方法 /
   资源 id）。当前工作机没有 `refs/` 官方 APK（为空），拿不到新包，也拆不了 dex；`docs/anchors/` 里的
   锚点只有部分家到方法级（微信、淘宝、抖音、快手、Muse 等），其余只到类名候选。
2. **18 家复制控制器（14k 行 × 18 ≈ 25 万行）收敛成「平台机制 + 各家规格」**：这是这次重写的核心，
   要跟 1 一起做，拆一半没有意义（没有不存在的钩子可接）。
3. **按钮抬高整套删除**：21 家里都还在（Chrome 的抬高函数 + `*LayoutGuard.own*` + 状态字段）。
   这轮没动——它属于第 5 项「零残留」整批一起清的活。
4. **京东只留三件（认底栏 / 角标 / 逛视频收起）**：`JdDockController` 仍是从通用控制器整份复制的
   14k 行，里面还带取券/冻结/竖条等别家逻辑的死路径，等 2 一起收敛。
5. **中国电信**：壳 dex，真实代码动态加载，锚点未定，单独报进展，不挡其余各家。
6. **腾讯先锋选中图标框动画**：等用户定做法，不自作主张。
7. **对着原生核对 / 真机**：本机没有真机，一条都没验。

## 下一轮怎么接着做

先把各家官方包下齐、拆包出锚点（类名 / 方法 / 资源 id + 版本来源）→ 按「平台机制 + 各家规格」
把 22 家的钩子接上 → 删复制控制器、删扫描/轮询/几何判据/按钮抬高 → 本地编译 → 一次性发一版。

## 本地批次（2026-12-25 夜，Muse 接手，未推送未发版）

做法换成留原生栏（照贴吧插件路子，用户确认）：原生底栏不藏，
清底色 + 上移悬浮 + 左右聚拢 + 下方垫玻璃面板/选中水滴。
图标、文字、角标、选中动画、点击、显隐全原生。

- 新增 `NativeBarDock.java` 核心机制；20 家各只剩 `*Spec.java`（锚点/几何）
  + `*Entry.java`；旧控制器/图标/角标/扫描/采样整套删除。
- `HostAdapter` 能力位表删除；`Hosts` 只留设置页门面；`HostRegistry` 登记 22 家规格。
- 京东只剩三件：认栏替换、角标（原生自带）、京东逛收起（collapseTab=1）。
- 腾讯先锋留原生图标，选中框动画原生自己播，不复刻。
- 视频收起 8 家：原生栏隐藏且选中正是视频格才收成圆（下标沿用旧 Pages 表）。
- Muse：官方图标运行时取宿主 `aura_tab_*` 资源；选中读宿主 key 同步。
  显隐跟随原生还没信号（二级页 Dock 可能常驻），未勾。
- 电信：锚点未定，只记警告，单独报进展。
- 源码 511,223 行 → 约 12,373 行。Java 语法检查全过；本地无 JDK/Gradle，
  完整编译和真机都没验。逐家 6 项仍全部未勾，等真机核对。
- 已知取舍：抖音右侧竖条、微信顶栏玻璃随旧控制器删除，本批没有；
  玻璃面板是半透明材质 + 水滴，还没接 Kyant backdrop 实时模糊采样。

## 本地批次追加（2026-12-25 夜，未推送未发版）：抖音竖条 + Dock 收圆动画

- 抖音竖条补回（`apps/douyin/DouyinSideRail.java`）：不恢复旧版全树扫描/几何猜列/抓图重绘。
  按抖音 41.7.0 官方包未混淆类名精确钩：竖条根 `FeedRightScaleView` +
  点赞/评论/收藏/分享四个 `Feed*ComponentRegister` 的容器定位方法
  （方法名混淆，按“返回 ViewGroup + 一个参数”签名认，不写死混淆名/数字 id），
  模块 `onCreateView/onViewCreated` 作兜底。玻璃只作竖条根背景垫在原生控件后面，
  图标/计数/动画/点击全原生；四颗没齐或任一隐藏时整条不画，原生完整露出。
- Dock 收成圆动画（`NativeBarDock`）：沿用旧 Dock 口径——收起 340ms、展开 300ms、
  `CubicBezier(0.34,1.25,0.64,1)` 轻微过冲；整条宽度/高度/圆角、水滴淡出、
  原生栏淡出、选中图标（捕获原生格）滑入左下角 50dp 圆心收到 24dp，
  全部同一进度驱动。触发：宿主藏原生栏且选中视频格自动收；在 Dock 上上滑手动收；
  点圆展开（圆外触摸穿透）。抖音本身不收圆（显隐跟原生）。
- 验证：改动文件 Java 语法检查 + javac（android.jar + 桩）通过；
  Gradle 本地 daemon 失败，完整编译没验；真机一条没验。逐家 6 项仍全部未勾。
- 仍缺：玻璃实时模糊采样（Kyant backdrop）没接，竖条和 Dock 都是半透明材质；
  微信顶栏玻璃没补。

## 本地批次（2026-12-25 夜，未推送未发版）：只留原生图标进统一悬浮 Dock

用户纠正 0.2.111：只是留原生图标，不是留整条原生栏。整栏留着所以每家
样子不一样、底色还在。本批从 0.2.110 的统一 Dock 几何/玻璃接回：

- 新增 `UnifiedDock.java`，删除 `NativeBarDock.java`（留整栏+聚拢+水滴面板整套）。
  精确认栏（各家 Spec 锚点，钩 attach 拿实例）→ 藏原生栏（alpha 归零、
  清背景且写入钩子拦写回、高度归零内容铺底）→ 只取原生格子的图标/文字/
  角标/选中喂统一 Kyant 液态玻璃 Dock（IsoDock + hostPainter 实时采样模糊，
  Compose 起不来 FallbackDock 兜底）→ 点 Dock 转发原生格子点击。
- 统一几何全宿主一致：高 64dp、四格留白 40dp、五格 24dp、离底 8dp，
  不跟原生栏尺寸走；Spec 的 clusterDp/liftDp 已删。
- 显隐跟原生：钩原生栏 setVisibility 同帧同步；视频格（8 家 collapseTab）
  原生藏栏收成圆（渲染层 setFeedCollapsed 动画），其余跟着隐藏。
- 选中/角标/图标跟原生：钩格子 setSelected、格内 TextView.setText、
  ImageView 换图刷新；点击后有界 36 帧刷新取选中动画中间帧。不轮询、
  不扫页面（只看底栏直接子格与格子内部、采样画窗口内容）。
- Muse 同步接 hostPainter 玻璃模糊（此前 painter=null 无模糊），
  深浅色改跟系统 uiMode（此前写死深色）。
- 抖音竖条保留（玻璃垫原生控件后）；微信顶栏玻璃仍未补。
- 验证：全部 Java 文件语法解析通过；本地无 JDK/Gradle，完整编译没验；
  真机一条没验，逐家 6 项仍全部未勾。已知风险：自绘格子图标靠裁格子上半部、
  角标靠格内小 TextView 识别、高度归零对个别父布局的影响，都要真机看。
- 版本 0.2.111 → 0.2.112（versionCode 312）。

## 0.2.113 日志修复（2026-12-26）

- DockPrefs.syncFromModule 同步恢复（UnifiedDock/Muse），LogBus 早期无 Context 不永久关闭。逐家 6 项仍未勾，真机未验。
- 版本 0.2.112 → 0.2.113（versionCode 313）。

- 2026-12-26 挂载验真 0.2.114（versionCode 314）：腾讯先锋日志假成功根因=transform 无条件记成功、玻璃已绘制只看全屏 Box 定位、格子认不到静默返回。改：格子下钻内层容器一层；成功只在验到 Dock 在窗口/可见/有格子有图标/几何有效后记；失败逐帧重试约90帧，仍失败记警告+失败证据并恢复原生栏；没认到栏/开关关/拿不到窗口都记明原因。Muse 同步验真。真机未验。

- 2026-12-26 底色/导航栏/日志真话 0.2.115（versionCode 315，未推送）：腾讯先锋截图 Dock 挂上但底色还在、系统导航栏更实，日志却写「藏原生栏去底色」。根因：只清原生栏自己，包装容器/贴底色带/内容没铺到屏底/导航栏色都没处理，成功日志还把没验的底色一起宣称。改：清包装链（唯一子+矮）与栏直接兄弟无字色带背景并归零包装高度；实测大块内容兄弟底边缺口（≤栏高+导航栏）才负 bottomMargin 铺到屏底+清下内边距；导航栏颜色/分隔线透明+关对比度保护+补 LAYOUT_HIDE_NAVIGATION，钩 Window.setNavigationBarColor 拦宿主写回，Dock 跟原生隐藏时导航栏还原。日志分开说：挂上只报格子验真，底色单独实测汇报（导航栏透明与否、内容底/屏底、清了几层、原生栏 alpha/背景），没去净记警告+失败证据，不再宣称去底色。本地无 JDK，完整编译没验，真机未验，逐家 6 项仍未勾。

- 0.2.116 本地（未推送）：按 01:21 日志修底色——背景写入钩子不再吞自己清背景（多家原生栏背景=还在根因）；栏高未量到按 56dp 兜底判色带/包装；内容铺底往上六层、缺口上限放宽；底色实测改量真实内容底边（未铺多为假阴性）；导航栏没透明重压一次再量。真机未验。

- 2026-12-26 只修腾讯先锋各页底色 0.2.117（versionCode 317，本地未推送）：
  首页干净其它页不干净根因=主布局根容器背景+ViewPager只到栏上沿，切页不清底色。
  新增 TxfBaseColor 切页有界24帧复查（根背景/兄弟色带/Pager重铺/当前页下内边距），
  每页实测日志；其它家不动。真机未验，逐家6项仍未勾。

- 2026-12-26 只修丝目 0.2.118（versionCode 318，本地未推送）：导航栏底色切页重压透明+清根背景；首页卡片回原生位置（container 下边距还原 55dp、禁止负边距铺底拉伸）；动态/我的停玻璃采样不当视频区，其它格恢复。SimuBaseColor 切页有界24帧复查+每页实测日志，其它家不动。真机未验，逐家6项仍未勾。
- 2026-12-26 只修 Muse 0.2.119（versionCode 319，本地未推送）：点击不动根因=
  挡板后加盖住玻璃层吃触摸+回调只记首次 lambda 过期，改 bringToFront+回调每轮刷新；
  侧栏后 Dock 残留根因=Dock 在 decor 最上层，改钩宿主 pill lambda（X/10V 构造参数
  pillVisible/sidePanelHidesPill/isSidePanelShowing）跟原生显隐，变化日志带实测。
  其它家不动。真机未验，逐家6项仍未勾；Muse 底色去净与否未验。
- 2026-12-26 只修 Muse 0.2.120（versionCode 320，本地未推送）：点击没接上根因=A05整条栏args[3]全局回调记成每格点击；改钩A03单格记真回调、点Dock调原生A07。底色=pill背景modifier栏内剥掉+导航栏透明实测日志。侧栏=跟X/1Je.A00()右移不消失。真机未验，逐家6项仍未勾。
- 2026-12-26 只修腾讯先锋/丝目/陌陌 0.2.121（versionCode 321，本地未推送）：腾讯先锋切页逐帧重压导航栏+60帧复查+导航栏实测日志；丝目取消停采改采样垫页面底色（模糊回来）、图标取 TextView 复合图、内容伸屏底+下内边距55dp保卡片位置+页面底色延伸、Dock贴物理底；陌陌新增 MomoBaseColor 清包装层maintab_bottom_container背景/分隔线+内容铺底保高+导航栏重压。真机未验，逐家6项仍未勾。
- 2026-12-26 Muse 0.2.122 本地未推送：第5格按顺序记格+space格原生点击、底色拦导航栏写回+窗口背景透明、对话框 offset 抬高4dp形状不变。真机未验。
- 2026-12-26 只修腾讯先锋内容原生位置 0.2.123（versionCode 323，本地未推送）：
  四个界面滑到底最后一截滑不上来根因=藏栏高度归零后 ViewPager 伸到屏底、
  页下内边距又被清，内容末尾停在 Dock 后面。改 Pager 伸屏底+下内边距补回
  原生栏高56dp（页高/滑到底与原生一致）+Pager背景页面底色延伸，页根下内边距
  保留原生；日志加 Pager下内边距/页底原生位置验真。其它家不动。真机未验，逐家6项仍未勾。
- 2026-12-26 只修腾讯先锋中间+弹层导航栏填色 0.2.124（versionCode 324，本地未推送）：
  用户真机截图：中间+弹层「发现更多精彩玩法」底边停在导航栏上沿，导航栏
  那条透明透出后面页面；要求把上面的颜色填充下来、不改变弹层位置。新增
  TxfSheetNavFill 钩 Dialog.show，贴底全宽、缺口约等于导航栏 inset 的弹层
  才处理（居中对话框不碰），颜色取弹层底部实测背景色（纯色/渐变最底色，
  取不到记警告不编色），弹层窗口导航栏色设该色+decor 最底层同色带盖缺口，
  弹层位置/尺寸/边距不碰；每弹层实测一行日志。build.sh 白名单加该文件。
  其它家不动。真机未验，逐家6项仍未勾。
- 2026-12-26 只修丝目底色/Dock位置 0.2.125（versionCode 325，本地未推送）：
  用户真机：底色还是没去除、Dock位置下移。Dock下移根因=上一版丝目
  dockAtPhysicalBottom贴物理屏底，Dock压进导航栏那截；删该开关及
  UnifiedDock几何分支，Dock回全宿主统一位置。底色按旧版生效路子：
  content导航栏下内边距归零（监听器认身份防宿主顶掉重装）+祖先链
  下内边距清掉，宿主内容自己铺到物理屏底；container背景改用当前
  页根自己的背景drawable延伸、不再刷纯色（纯色条就是看到的底色），
  下内边距补55dp卡片原生位置不变；日志加内容底/屏高实测，没铺满
  明说没去净。其它家不动。真机未验，逐家6项仍未勾。
- 2026-12-26 只修 YouTube 0.2.126（versionCode 326，本地未推送）：
  原生无文字（noLabels，不拿无障碍描述顶标签）、第四格头像（新增
  YoutubeAvatar 认 ClippedCircularImageView 直取位图原图，硬件位图拷贝，
  占位拒收、抓空保留上一份）、首页+Shorts 藏栏收圆（collapseTabs
  多格口）、Shorts 评论 engagement_panel 可见 Dock 全藏关掉回来。
  build.sh 白名单加 YoutubeAvatar.java。其它家行为不变（Spec 新口全默认）。
  真机未验，逐家6项仍未勾。
- 2026-12-26 只修 Instagram 认不到栏 0.2.127（versionCode 327，本地未推送）：
  根因=锚点写错类。拆官方包 460.0.0.45.74 主布局 layout/tab_bar 核对：
  底栏是 TouchInterceptorLinearLayout#tab_bar（横向贴底、格子程序添加）；
  FixedTabBar 是带文字和指示条的通用页签控件（fixed_tabbar_layout），不是
  底栏，旧锚点认它所以底栏永远认不到。改 InstagramSpec 锚点为
  TouchInterceptorLinearLayout + anchorId=tab_bar；原生只有图标没文字，
  noLabels=true 不拿无障碍描述顶标签。只动 Instagram，其它家不动。
  真机未验，逐家6项仍未勾。

- 2026-12-26 只修腾讯先锋中间+弹层导航栏填充 0.2.128（versionCode 328，
  本地未推送）：用户真机底色又来了，位置就是+弹层填充导航栏那块。
  根因两处：填充带加在 decor 最底层，被弹层容器遮罩盖住；颜色取渐变
  drawable 最后一色，方向反时取到顶部色。改弹层底部实测像素取色（每弹层
  采样一次，采不到退回 drawable 且按方向取底色）、填充带放 decor 最上层
  只盖缺口不盖弹层、弹层到 decor 底时也设导航栏色、补窗口
  DRAWS_SYSTEM_BAR_BACKGROUNDS。弹层位置不动。其它家不动。
  真机未验，逐家6项仍未勾。

- 2026-12-26 只修 Muse 三处 0.2.129（versionCode 329，本地未推送，
  叠在未推的 0.2.128 之上）：①底色还在——pill 背景只剥栏内一层，宿主
  容器（X/19G.A00 / X/10V.invoke）那层背景和渐变带没剥；背景剥除范围
  扩到宿主两层，纯色 X/2UG.A03 和渐变 X/2UG.A02 都剥，认方法带名字+
  首参 Modifier（同类 A00 第三参也是 long，只按参数个数会钩错）。日志
  分开报 pill/宿主/渐变剥的次数。②点第5格先跳第1格再到第5格——宿主
  切页前拿旧选中重画一轮把高亮拽回去；点格先乐观选中，900ms 确认窗口
  内只认目标格选中信号。③对话框没抬高没玻璃、中间消息抬高——offset
  放链尾只抬框内文字，改放链最外层整框抬 4dp；玻璃：对话框容器
  X/1Go.A01 期间纯色背景 alpha 改到 40%（sRGB 打包色才改），形状不变，
  框内按钮/附件背景同范围一起半透明。只动 Muse，其它家不动。
  真机未验，逐家6项仍未勾。

- 2026-12-26 只修丝目底色/Dock上边缘颜色 0.2.130（versionCode 330，
  本地未推送，叠在未推的 0.2.129 之上）：用户真机底色还是在、首页
  卡片左右滑 Dock 上边缘有颜色。根因三处：①祖先链清理在 content
  就停，content 上面那层留的导航栏内边距没清，内容链短一截透窗口
  深色底 #100e1c（旧版日志实证的同一条，旧版靠祖先链拉满到 decor
  +导航 inset 归零生效）；②页根没背景时按系统深浅猜纯色刷条（丝目
  深色应用、系统浅色猜白），还读 container 上一页刷的色串页；③采样
  垫色全页都垫，首页滑卡时 Dock 上边缘带垫色。改：祖先链一路拉满
  到 decor（UnifiedDock 新增本家拉伸入口，记账拆时还，其它家不调用
  不受影响）；container 背景只认实测来源——页根背景→页根里整页
  背景层→窗口底实测色，猜色和串页读色删干净；采样垫色只垫动态/
  我的（视频面黑洞），首页不垫。日志加 container/root/content 底、
  decor 高、可见区底、导航 inset、背景来源、垫色与否，decor 没到
  物理屏底明说，不假报铺满。只动丝目。真机未验，逐家6项仍未勾。

- 2026-12-26 只修 YouTube 首页评论被连带隐藏 0.2.131（versionCode 331，
  本地未推送，叠在未推的 0.2.130 之上）：用户真机：首页评论之前正常，
  上一版修 Shorts 评论隐藏后首页也和 Shorts 一样藏。根因：评论面板
  engagement_panel 首页普通视频和 Shorts 共用同一个，只认面板必然两边
  一起藏。改：Spec 加 hideSignalTab 本家口（默认 -1 哪格都算，其它家
  不受影响），YouTube 限定 Shorts 格(1)——选中 Shorts 开评论 Dock 全藏、
  关掉回圆；首页(0)开同名面板不藏，Dock 跟原生走恢复之前正常样子，
  首页+Shorts 收圆、无文字、第四格头像都不动。日志改报实测选中格和
  限定格、这次藏不藏，不再无条件报「Dock 全藏」。如实说明：从首页
  点进 Shorts 时选中格是否切到 Shorts 没真机实证，日志选中格一看便知。
  只动 YouTube。真机未验，逐家6项仍未勾。

- 2026-12-26 只修 YouTube Shorts 控件抬高 0.2.132（versionCode 332，
  本地未推送，叠在未推的 0.2.131 之上）：用户点名 Shorts 界面控件
  抬高到 Dock 上方 4dp、包含最底部进度条，头像名称也抬高（覆盖此前
  七家视频区取消抬高口径，只覆盖 YouTube Shorts）。新增
  YoutubeShortsLift：锚点核对官方包 21.51.370 resources.arsc，
  进度条 reel_time_bar 在 reel_watch_fragment_root 内才处理，同页
  子树按 id 找头像/名称/操作/右侧控件容器（reel_player_info_panel、
  reel_right_byline_container(_row)、reel_player_footer_container、
  reel_bottom_action_bar(_container)、reel_control_group），不扫页面。
  抬高量实测：进度条自然底边量到展开 Dock 上沿（高64+离底8）上方
  4dp，同页控件同量抬、嵌套只抬最外层、整屏容器不抬；attach 后
  有界90帧、布局变化/切 Shorts 格有界复查，不轮询；原 translationY
  记账，detach/拆除还原。日志实测一行：抬高量、自然/目标底边、实际
  抬的容器、头像名称容器认到没有，认不到记警告。build.sh 白名单加
  YoutubeShortsLift.java。只动 YouTube。改动文件 javac 无自身错误
  （18 个报错全是既有 libxposed 依赖缺失）。真机未验，逐家6项仍未勾。
- 2026-12-26 只修 Instagram 弹层 Dock 隐藏 0.2.133（versionCode 333，
  本地未推送）：首页/Reels 评论、分享、更多、左上角+ 弹层出现 Dock
  全藏不收圆，关掉首页回 Dock、Reels 回圆。InstagramSpec 认官方包
  arsc 核对的弹层容器 id 走现有隐藏信号机制；UnifiedDock 空容器不算
  信号、日志报实测 id。容器出现与否没真机实证，靠日志 id 行核对。
  只动 Instagram。真机未验，逐家6项仍未勾。

- 2026-12-26 只修 Instagram Reels 底色去除+控件抬高 0.2.134（本地未推送）：
  收圆期间导航栏透明拦写回，清 filler/footer_mask/navigation_bar 背景、
  filler 不可见、tab_bar_shadow 清背景、内容拉满屏底；控件同页按 id 找
  进度条/作者/文案/UFI 等，最低底边停展开 Dock 上沿上方 4dp 同量抬。
  只动 Instagram。真机未验，逐家6项未勾。
- 2026-12-26 只修 Instagram Reels 文案展开 Dock 隐藏 0.2.135（本地未推送）：
  文案高度长出基线 32dp/超 96dp 或 expanded_author_info 出现即展开，
  Dock 全藏、控件位置不变；收起/离开 Reels Dock 回来。只动 Instagram。
  真机未验，逐家6项未勾。

- 2026-12-26 删除腾讯先锋中间+弹层导航栏填充 0.2.136（versionCode 336，
  本地未推送，叠在 0.2.135 之上）：用户真机指出填充色块比底色
  还高，明确说不填充了。整套弹层填充删除：填充类文件删掉、腾讯先锋
  入口不再安装、构建白名单同步移除；腾讯先锋主界面去底色不动，其它家
  不动。真机未验，逐家6项仍未勾。
- 2026-12-26 只修腾讯先锋图标高亮跟随+首页/社群文字原生 0.2.137
  （versionCode 337，本地未推送，叠在 0.2.136 之上）：拆包确认
  CommonTabLayout 不调 setSelected、选中在 getCurrentTab、文字色在
  tv_tab_title；新增 TxfHighlight 读实测选中+钩 m 切格通知+读原生
  文字两态色，UnifiedDock/DockLayer/渲染层加本家口默认关。只动腾讯
  先锋。真机未验，逐家6项未勾。
- 2026-12-26 只修丝目首页卡片与底色区分 0.2.138（本地未推送）：
  首页底色只认页根/窗口底，整页卡片层不再当底色复制到 container；
  container 内边距归零背景铺满屏底，卡片层单独下边距停 Dock 上沿
  上方 4dp，切走还原；日志报卡片层/卡片底/目标底实测。只动丝目。
  真机未验，逐家6项未勾。

- 2026-12-26 只修腾讯先锋/丝目长按拖动高亮跟手指 0.2.139
  （versionCode 339，本地未推送，叠在 0.2.138 之上）：用户澄清
  高亮没跟是长按拖动那个。原版只拖选中胶囊一格，手指不在胶囊上
  拖不动；两家开 longPressDragWholeBar，整条 Dock 长按后高亮按
  手指落点+位移走、松手切落点格，胶囊上同套手势、即时拖停用，
  点按不变，其它家默认关。真机未验，逐家6项仍未勾。

- 2026-12-26 只修 YouTube Shorts 评论/首页搜索 Dock 全藏 0.2.140
  （versionCode 340，本地未推送，叠在未推的 0.2.139 之上）：用户
  真机 Shorts 点评论还是收成圆、首页点搜索也收成圆。根因首页和
  Shorts 都是收圆格、评论信号限定选中格被从首页进 Shorts 挡掉、
  搜索无信号。改认 Shorts 专属评论层 reel_engagement_panel_
  overlay(_root) + engagement_panel 在 reel_ 祖先内 + 搜索页
  search_fragment/search_edit_text/search_results_chip_bar，
  去掉限定格，首页评论不藏；UnifiedDock 补信号子层 attach/显隐
  复查。只动 YouTube 判据。真机未验，逐家6项仍未勾。

- 2026-12-26 只修 YouTube 别人主页收圆 0.2.141（versionCode 341，
  本地未推送，叠在未推的 0.2.140 之上）：用户点名别人主页也要收成圆，
  并确认首页和 Shorts 有区分、一起修。首页上滑/Shorts 全屏仍按选中格
  0/1 收圆，Shorts 评论和首页搜索仍按专属 id 全藏、首页普通评论不藏，
  这套区分不动；别人主页可从任意格点进去，选中格不在 0/1 时旧判据
  原生藏栏只会让 Dock 消失。UnifiedDock 新增默认关的本家收圆信号口
  （登记/显隐/detach 复查，隐藏信号优先），YoutubeSpec 只认频道页头/
  频道导航祖先里面的订阅按钮（channel_subscribe_button(_container)/
  subscribe_button(_container)，id 核对官方包 21.51.370 resources.arsc），
  普通视频页订阅按钮无频道页祖先不算，自己主页编辑按钮不进；信号在场
  且原生栏藏掉时收圆，日志报实测 id 和选中格。只动 YouTube 判据，
  其它家默认无收圆信号。真机未验，逐家6项仍未勾。

- 2026-12-26 只修 Muse 底色/对话框/第五格 0.2.142（versionCode 342，
  本地未推送，叠在未推的 0.2.141 之上）：底栏/宿主 modifier 链背景
  元素摘除（父层建链不在剥除范围内）；对话框删 testTag 抬文字旧钩，
  改整列 Box offset 最外层抬 4dp + 玻璃范围扩到整列/父 lambda；
  第五格确认窗口走满 900ms 不提前清、SpaceTab key 认 space 格。
  只动 Muse。真机未验，逐家6项仍未勾。

- 2026-12-26 只修 Instagram 首页左上角+ Dock 隐藏 0.2.143
  （versionCode 343，本地未推送，叠在未推的 0.2.142 之上）：用户
  真机 0.2.135 后仍报首页左上角+ 时 Dock 还在。根因：+ 菜单不是
  评论/分享/更多那套 bottom_sheet 容器，拆官方包 460.0.0.45.74
  resources.arsc 核对，+ 是 universal creation menu
  （layout_universal_creation_menu），装在 action sheet
  （action_sheet_fragment/action_sheet_container）里，菜单内 id 有
  universal_creation_menu_instants/universal_creation_menu_story_
  highlight，上一版一个都没认。InstagramSpec 隐藏信号补认这三个
  id；UnifiedDock 隐藏信号实测改 isShown（连祖先看，预挂隐藏祖先
  里不误藏）、祖先显隐变化也复查、attach 日志报实测显示中与否
  不假报全藏。只动 Instagram 判据，其它家信号口径不变（isShown
  更严、只会少误藏）。真机未验，逐家6项仍未勾。

- 2026-12-26 只修 YouTube/Instagram 长按拖动高亮跟手指 0.2.144
  （versionCode 344，本地未推送，叠在 0.2.143 之上）：用户真机
  两家长按高亮不跟手，根因默认只拖选中胶囊一格、手指不在胶囊上
  拖不动；YoutubeSpec/InstagramSpec 开 longPressDragWholeBar，
  整条 Dock 长按高亮跟手指、松手切落点格，点按不变，收圆时不拖，
  其它家默认关。真机未验，逐家6项仍未勾。

- 2026-12-26 只修 Muse 图标不对/没有文字 0.2.145（versionCode 345，
  本地未推送，叠在未推的 0.2.144 之上）：用户真机指出 Muse 图标不对、
  没有文字。根因：图标按位置套固定顺序 aura_tab_*_outline_24，只有线框
  版、选中不换实心，且原图不带色直接画是黑的（原生靠 Compose tint），
  文字色跟着黑图标主色走，深色玻璃上黑图标黑字看不见。拆官方包
  21.0.0.28.138 核对：tab 枚举 X/1DA 每格自带 selectedIconRes/
  unselectedIconRes。改法只动 Muse：noteCell 读每格自己的两态图标
  资源 id（自定义 tab/置顶顺序不再错位，字段读不到退回按 tab 名拼
  官方资源名，space 格无图标资源只显文字不套错图标）；未选中线框、
  选中/拖动实心（setTabFills）；图标按玻璃深浅着色（选中全色、未选中
  七成），文字色显式推选中/未选中两色；每格图标文字签名变了才重推，
  日志逐格报 tab/标签/线框图/实心图实测 id，挂载行报五格标签。
  真机未验，逐家6项仍未勾。

- 2026-12-26 只修 Muse Dock 没有文字 0.2.146（versionCode 346，
  本地未推送，叠在已发的 0.2.145 之上）：用户真机装 0.2.145 后仍报
  Muse Dock 没有文字。上一版只在挂载时推一次外观、文字色靠 pushTabs
  一次推送，attach 已有 Dock 时直接 return 不再重推，pushTabs 失败还
  被静默吞掉，文字没推上无从判读。改法只动 Muse 一个文件
  MuseDockController：labelsSnapshot 每格文字不许为空（原生标签没记到
  退回默认五格标签，渲染层空标签整格不画文字）；pushTabs 每次都带
  深浅外观、12sp 字号、选中/未选中两态文字色一起推，失败记警告不静默，
  文字签名变了记一行实测日志（标签/深色/两态色值/选中格）；挂载验真
  通过后再推一遍图标文字；回前台 attach 已有 Dock 时重推不直接 return。
  其它宿主不动。本机无 Java 无法编译验证，完整编译靠推送后 CI，
  真机未验，逐家6项仍未勾。

- 2026-12-26 只修 Muse 原生没文字删文字+对话框抬高玻璃 0.2.147
  （versionCode 347，本地未推送，叠在未推的 0.2.146 之上）：用户真机
  纠正 Muse 原生底栏没有文字（0.2.145/0.2.146 误加文字），且对话框
  还是没抬高、没玻璃。删文字：Dock 只推五格空标签+原生图标，删
  MuseAssets.tabLabels、标签同步/文字色/字号推送，挂载日志报
  「文字=无（原生没文字）」。对话框没抬根因拆官方包 21.0.0.28.138
  实测：Box X/11v.A03 的内容 lambda 被 Compose 包装成 X/84W，真实
  对话框 X/1E0 在其 A01 字段里，上一版直接认 args[2] 类名永远认不到；
  改为解包装认 X/1E0/X/1E7（简化版），offset 仍放链最外层整框抬 4dp、
  形状不变。玻璃补齐背景路径：对话框范围内渐变背景 X/2UG.A02 色标
  alpha 压 40%、X/18J.A04 与 X/001.A0E 纯色背景 alpha 压 40%，范围扩到
  X/1E7/X/1EA 简化版，形状参数不动，日志计数只报真改到次数。
  只动 Muse 三个文件。真机未验，逐家6项仍未勾。

- 2026-12-26 只修 Muse 底色日志识别 0.2.148（versionCode 348，
  本地未推送，叠在未推的 0.2.147 之上）：用户真机报 Muse 底色
  还是没去除，并定「实在不行弄个日志识别」。改法只动 Muse 一个
  文件 MuseBarHook：①补剥之前没覆盖的两条背景路径——栏内/宿主
  期间 X/18J.A04（background+clip）与 X/001.A0E 纯色背景一并剥，
  不只剥 X/2UG.A03/A02；②日志识别：范围外每种背景（路径+颜色
  #AARRGGBB+调用方 X 类帧）只记一行「Muse:底色识别 路径=…
  颜色=… 范围=栏/宿主/对话框 调用方=…」，最多 40 种防刷屏；
  宿主/底栏 modifier 链元素类名也记一行，底色若不在 X.39r 里
  日志直接报出链里有什么。下一份日志即可定位底色到底哪条路径、
  哪个类画的，不再猜范围。真机未验，逐家6项仍未勾。

- 2026-12-26 只修丝目/腾讯先锋/YouTube/Instagram 长按拖动高亮
  跟手指 0.2.149（versionCode 349，本地未推送，叠在未推的
  0.2.148 之上）：用户真机装 0.2.145 后报四家长按还是没有高亮
  跟手。根因不在开关（四家 Spec 都已开 longPressDragWholeBar），
  在手势检测：整条 Dock 用 detectDragGesturesAfterLongPress，
  它等没被消费的按下，而每格 clickable 先把按下消费掉，长按
  永远触发不了，胶囊上那套同理被选中格 clickable 挡掉。改法
  只动渲染层手势（开关仍只开这四家，其它家默认关行为不变）：
  LiquidBottomTabs 整条长按拖改自写检测，Initial pass
  （clickable 消费之前）看事件，按下先不抢、普通点按照常切页，
  手指停够系统长按时间且没滑出 touchSlop 才接管，之后移动和
  松手在 Initial pass 消费，clickable 不补发点击（同格 300ms
  去重保留）；高亮起点按手指落点格、按累计位移走、松手切落点
  格、取消回原格，口径不变。胶囊上重复挂的那套长按拖删掉，
  只留主 Row 一处覆盖整条，免得两套同时拖、双重回调；胶囊
  即时拖对这四家仍停用。IsoOverlay 注释口径同步四家。本机无
  Java/Kotlin 无法编译验证，括号配平和接口签名对过现有代码
  （awaitFirstDown/PointerEventPass/viewConfiguration 均有现成
  用法），完整编译靠推送后 CI，真机未验，逐家6项仍未勾。

- 2026-12-26 只修 YouTube 首页/Shorts 点开评论 Dock 收成圆
  0.2.150（versionCode 350，本地未推送，叠在未推的 0.2.149
  之上）：用户真机装 0.2.145 报首页和 Shorts 点开评论 Dock
  都收成圆，首页一开始是对的、被改坏了改不回去。根因查清两层：
  ①上一版认的 reel_engagement_panel_overlay / search_fragment /
  search_results_chip_bar 按 aapt dump resources 核对根本不是
  :id/ 类型（只是布局名/字符串），永远认不到；engagement_panel
  又要求在 reel_ 祖先里面，评论面板不在 reel 层级里，信号
  永远不触发。②首页和 Shorts 共用同一套评论面板，靠选中格/
  祖先区分必然一边错，之前改了几回都是这个坑。改法不再区分
  首页/Shorts：UnifiedDock 加默认关闭的本家面板信号口
  isNoCollapseSignal（只有 YouTube 开，其它家行为不变），面板
  开着 Dock 不收圆、跟原生走——首页原生栏在 Dock 显示，
  Shorts/播放页原生栏藏 Dock 全藏，关掉评论恢复收圆/显示；
  隐藏信号（搜索/Shorts 评论层）仍优先全藏。YouTube 判据认
  四个真 id 并查过布局出处：app_engagement_panel_wrapper /
  app_engagement_panel（主界面 engagement_panel_layout 根层
  与内层，初始 GONE 打开才显示）、engagement_panel /
  engagement_panel_wrapper（播放页 NextGenWatchLayout 的
  engagementPanelId/WrapperId，初始 GONE）；全藏信号只留真 id
  reel_engagement_panel_overlay_root 和 search_edit_text，假 id
  和 hasReelAncestor 删干净；别人主页祖先假 id
  channel_header_v2_layout 改真 id
  channel_header_v2_layout_inflated。日志报实测：面板信号出现
  id/选中格/显示中/子View 数，面板开/关转换一行报原生栏
  显示/藏和选中格，不假报。只动 YouTube 判据和统一层默认关
  的信号口。真机未验，逐家6项仍未勾。

- 2026-12-26 只修 YouTube 别人主页/首页进 Shorts 逻辑 + 四家
  长按灵敏度 0.2.151（versionCode 351，本地未推送，叠在未推的
  0.2.150 之上）：用户澄清别人主页不是一进去就收圆，而是进去后
  Dock 逻辑和首页/Shorts 一样；首页里的 Shorts 入口点进去不是
  切 tab，逻辑也要和 Shorts 界面一样。拆官方包 21.51.370 布局
  核对：PivotBar 在 bottom_bar_container 父层里，宿主藏栏可能
  只藏父层，旧钩子只看 PivotBar 本身 setVisibility 就收不到；
  reel_watch_fragment_root 是 layout/reel_watch_fragment 根层，
  reel_watch_pager_view_pager 是播放页 ViewPager；subscribe_button
  在 channel_header_info(_v2/_with_sponsorship) 里，
  channel_navigation_container 是普通视频页 slim_owner 的层。
  改法：UnifiedDock 加默认关的本家口 followBarAncestors（只有
  YouTube 开，hostVisible 按 bar.isShown() 连父层实测，父层
  setVisibility 也同步）和 isForceCollapseSignal（只有 YouTube
  Shorts 根层开，根层实测显示中就收圆，不看选中格、不等原生栏
  变藏；评论/搜索仍优先全藏，关评论回圆，退出根层消失恢复）。
  别人主页信号补 channel_header_info 系列祖先、删普通视频页
  channel_navigation_container 祖先误认；信号在场不立即收圆，
  原生栏在 Dock 显示、滚动藏栏才收圆。显隐转换记一行实测日志
  （Dock 状态/原生栏/选中格/Shorts 根层/别人主页信号/评论面板），
  不假报。四家长按灵敏度（腾讯先锋/丝目/YouTube/Instagram，
  开关仍只开这四家）：整条 Dock 长按接管从系统长按时间降到
  180ms，横向拖出一小段立刻接管不再取消，纵向滑出才不抢；
  胶囊按手指绝对位置 snapValue 直跟、不走弹簧滞后，落点按手指
  最后位置算，快拖快松不丢格；普通点按不变，其它宿主不变。
  Java 改动文件 javac 无自身错误（18 个既有 libxposed 依赖缺失），
  Kotlin 本地无 Compose 依赖未完整编译，完整编译靠推送后 CI，
  真机未验，逐家6项仍未勾。

- 2026-12-26 只修 Instagram 首页左上角+ 日志识别 0.2.152
  （versionCode 352，本地未推送，叠在未推的 0.2.151 之上）：
  用户真机装 0.2.145 后首页左上角+ 时 Dock 还是在，问「没找到？」。
  上一版认的 action_sheet_container/universal_creation_menu_*
  三个 id 用 aapt dump resources 按 :id/ 类型核对官方包
  460.0.0.45.74 都是真 id、不是布局名冒充，但菜单实际容器可能
  不是这三个（可能换成 Compose/其它 sheet 容器）。改法按用户定的
  日志识别：新增 apps/instagram/InstagramPlusProbe.java（build.sh
  白名单同步），已认隐藏信号扩到官方包核对存在的同类 sheet 容器
  与 action sheet 行 id（sc_action_sheet_container、
  action_sheet_row_text_view、design_bottom_sheet、bottom_sheet、
  stacked/basel/custom/profile bottom sheet 容器、
  cds_bottom_sheet_screen_data 等），任一实测显示中且非空 Dock
  全藏；同时 attach 进来的候选容器（id/类名带 sheet/creation/
  menu/dialog/popup/modal，或无 id 的 Compose/Litho 层）记一行
  「Instagram:加号识别」日志（已认/候选未认、id、类名、显示中、
  子View、父链，布局后再记实测位置尺寸），同一种只记一次、
  最多 80 种防刷屏。候选日志只记账不参与显隐，不扫页面、不拿
  几何猜。只动 Instagram，其它宿主不变。真机未验，逐家6项仍未勾；
  装上后点首页左上角+ 再手动上传日志，看「加号识别」几行定位
  菜单实际容器。

- 2026-12-26 Dock 长按恢复默认 0.2.153（versionCode 353，本地未推送，
  叠在已发布的 0.2.152 之上）：用户说 Dock 弄成默认、问什么时候恢复。
  整条 Dock 长按拖机制整套删除（不是关开关）：四家 Spec
  （腾讯先锋/丝目/YouTube/Instagram）的 longPressDragWholeBar 开关、
  UnifiedDock.Spec 入口与挂载推送/日志、DockLayer/IsoDock/IsoOverlay
  的 setter 与状态、LiquidBottomTabs 的自写长按检测（180ms 接管/
  横拖接管/绝对位置直跟/松手去重）和 DampedDragAnimation.snapValue
  全部删干净，src 内零残留。恢复默认口径：所有宿主和 Muse 一样，
  只拖选中胶囊那一格（Kyant 原版 dampedDragAnimation 手势，按住
  胶囊直接拖、不用等长按，松手落最近格），普通点按切页不变，
  收成圆时不拖。本地无 Java/Kotlin 编译器，只做了括号配平和
  残留检查，完整编译靠推送后 CI，真机未验，逐家6项仍未勾。

- 2026-12-26 只修腾讯先锋底色 0.2.154（versionCode 354，本地未推送，
  叠在未推的 0.2.153 之上）：用户真机日志（0.2.152）导航栏透明、
  根背景已清、原生栏背景无，底色还在；实测 Pager 底 2644/2772、
  页底 2453、Pager 下内边距 56dp。根因：根容器停在导航栏内边距
  上沿，旧铺底 paveContentWithPaddingExternal 把下边距归零，屏底
  128px 没人盖、露窗口底色。改法只动腾讯先锋判据：TxfBaseColor
  改走新入口 paveContentToDecorBottomExternal，按实测缺口负下边距
  把 Pager 背景延伸到物理屏底、下内边距补回 56dp 加延伸量保页底
  原生位置不变、祖先链关裁剪防延伸段被根底切掉；缺口按已延伸量
  加当前实测算、逐帧自校正不累加。原边距/内边距/背景/裁剪记账，
  拆除还原。复查日志加报背景延伸 px，页底/内边距口径同步，没铺到
  屏底仍报没去净不假报。中间「+」弹层填充已删不恢复，内容原生
  位置、高亮/文字色、Dock 默认长按都没动，其它宿主不变。本地无
  Java 编译器，只做括号配平/残留检查，完整编译靠推送后 CI，
  真机未验，逐家6项仍未勾。

- 2026-12-26 看新日志修丝目卡片/Muse链背景 0.2.155（versionCode 355，
  本地未推送，叠在未推的 0.2.154 之上）：新日志（0.2.152 真机）
  丝目首页卡片下边距 96dp 不生效、卡片底仍 2772/目标 2460，
  改边距不生效时高度让位并记账还原，首页复查延到 180 帧，日志
  加报父层/原高/现高；Muse modifier 链 fold 找不到、链背景摘
  0 个，改字段遍历收集链元素再摘背景。真机未验，清单仍未勾。

- 2026-12-26 Instagram Reels 控件恢复原生位置 0.2.156
  （versionCode 356，本地未推送，叠在未推的 0.2.155 之上）：
  用户真机问 Reels 控件为什么抬高了、后面说了不要动，要求恢复
  原生位置。控件抬高整套删除（不是关开关）：InstagramReelsLift
  改名 InstagramReels，删控件容器清单/抬高量实测/translationY
  写入与记账还原，进度条/作者/文案/右侧操作/回复栏全部停原生
  位置、模块不碰；build.sh 白名单同步改名。只保留此前点名的
  Reels 底色去除（导航栏透明、filler/遮罩/导航容器清背景、
  内容铺屏底）和文案展开 Dock 全藏，日志改报「控件=原生位置
  未动」。其它宿主/其它界面没动。本地无 Java 编译器，只做
  括号配平/残留检查，完整编译靠推送后 CI，真机未验，
  逐家6项仍未勾。

- 2026-12-26 腾讯先锋底色恢复老办法 0.2.157（versionCode 357，
  本地未推送，叠在已发布的 0.2.156 之上）：用户真机说毫无变化、
  腾讯先锋之前去除过底色，问为什么不用老办法。0.2.154 的负下
  边距延伸新入口 paveContentToDecorBottomExternal 整套删除
  （UnifiedDock 方法本体删、TxfBaseColor 调用与背景延伸日志删，
  src 零残留，不是关开关）；恢复之前生效的清根容器背景 +
  paveContentWithPaddingExternal：Pager 下边距归零伸到屏底、
  下内边距补回原生栏高 56dp 保页底/滑到底原生位置、Pager 背景
  设页面底色。复查日志口径同步（Pager 底到屏底、页底原生、
  Pager 下内边距 56dp、根背景已清、导航栏透明才报通过，没到
  仍报没去净不假报）。中间「+」弹层填充已删不恢复，内容原生
  位置、高亮/文字色、Dock 默认长按都没动，其它宿主不变。
  本地无 Java 编译器，只做括号配平/残留检查，完整编译靠推送
  后 CI，真机未验，逐家6项仍未勾。

- 2026-12-26 丝目底色恢复老办法 0.2.158（versionCode 358，
  本地未推送，叠在未推的 0.2.157 之上）：用户真机说毫无变化、
  腾讯先锋之前去除过底色、丝目也是，要求用老办法。0.2.138
  首页单独 container 内边距归零+卡片层下边距、0.2.155 边距
  不生效改高度让位、首页复查延到 180 帧，整套删除（卡片层
  认层/边距/高度记账与日志卡片字段零残留，不是关开关）；
  恢复之前生效的五格统一口径：导航 inset 归零防顶掉重装、
  祖先链一路拉满到 decor、container 下边距归零伸到物理屏底、
  下内边距补回原生栏高 55dp 保页面/首页卡片原生位置、背景
  只认实测来源（页根背景→整页背景层→窗口底）延伸到 Dock
  后面、不猜纯色不串页，首页不单独处理。采样垫色只垫动态/
  我的、首页不垫不变；复查日志报 container/root/content 底
  与屏高、背景来源，没铺满仍报没去净不假报。其它宿主不变。
  本地无 Java 编译器，只做括号配平/残留检查，完整编译靠
  推送后 CI，真机未验，逐家6项仍未勾。

- 2026-12-26 只修 YouTube 首页/Shorts 收圆时机 0.2.159
  （versionCode 359，本地未推送，叠在未推的 0.2.158 之上）：
  用户把规则说清楚：首页和 Shorts 同一套，正常点 tab 切换进入
  首页或 Shorts 时 Dock 保持展开，不能一进去就直接收成圆；人在
  界面里上滑才收成圆。展开只有一个首页特例：Shorts 下滑展开
  恢复，首页下滑不自动展开，只有首页视频列表真正滑回最顶部才
  自动展开；点圆手动展开只是当下能用展开的 Dock，手动展开后
  只要下滑浏览就又收成圆（下滑滑到顶部时按顶部规则展开、不在
  到顶时收圆），上滑也照常收圆。首页点进 Shorts 和别人主页不受首页特例
  影响，刚进去不直接收圆，进去以后上滑收圆、下滑展开。根因
  两层：Shorts 播放根层一显示就强制收圆的旧判据，加上原生栏在
  Shorts 藏掉后按选中格收圆。改法：强制收圆判据整套删除
  （isForceCollapseSignal 入口、登记表、显隐分支，src 零残留，
  不是关开关）；恢复以前扫描时期的触摸方向信号，新增
  apps/youtube/YoutubeScrollCollapse.java 钩 Activity
  dispatchTouchEvent 只看不拦（旧 onHostTouch 同一条路，累计
  28dp 阈值，横滑占优放弃，按下点在 Dock 本体不判定），方向
  结果交给 UnifiedDock 默认关闭入口 scrollDirectionCollapse /
  isScrollCollapseSurfaceSignal / isScrollTopSignal，只有
  YouTube 开，其它宿主行为不变。Shorts 根层只认界面不收圆；
  切 tab/进出 Shorts/进出别人主页清滑动状态先展开；首页下滑
  只实测已登记的首页列表（候选 id results_recycler_view /
  results / results_view，按 :id/ 类型核对官方包 21.51.370）
  能不能再往上滚，到顶才自动展开，抬手后惯性到顶有界复查
  150/400/800ms，实测不到列表信号记警告不假装到顶。评论例外
  不变：首页评论 Dock 不收圆跟原生，Shorts 评论 Dock 全藏，
  关评论恢复打开前的圆或展开；首页搜索全藏不变；Shorts 控件/
  进度条抬高 4dp 没动；日志分开记点圆手动展开、手动展开后
  下滑收圆、滑到顶部自动展开三种实测状态。build.sh 白名单加
  YoutubeScrollCollapse.java。
  真机未验，逐家6项仍未勾；装上后重点看日志「滑动方向/首页
  下滑未到顶部/首页手动展开后下滑收圆/首页滑到顶部自动
  展开/点圆手动展开/首页列表
  信号出现」几行，核对认到的列表 id 是不是首页视频列表。

- 2026-12-26 只修 Instagram 首页/我的左上角+ 创建菜单 Dock 全藏
  0.2.160（versionCode 360，本地未推送，叠在未推的 0.2.159 之上）：
  用户要求把 Instagram 那个+也加进这一版：首页左上角点+打开创建
  菜单时 Dock 完全隐藏（不收圆），菜单关闭恢复打开前状态；我的
  页面同套+菜单同口径。旧路失败证据：0.2.143 认
  action_sheet_container/universal_creation_menu_*、0.2.152 扩充
  同类 sheet id 加日志探针，真机仍不隐藏。官方包 460.0.0.45.74
  布局是 Litho 二进制规格（layout 资源值 "L|..."，不是 XML），
  创建菜单实际容器没有可核对布局证据，继续猜 id 没用；被否定的
  universal_creation_menu_* 三个 id 已从 InstagramPlusProbe 已认
  信号删除（action_sheet/通用 bottom_sheet 保留给评论/分享/更多，
  不再冒充+菜单判据），加号识别日志探针保留定位实际容器。改认
  加号按钮本身点击信号，恢复以前扫描时期生效过的路：旧控制器
  onHostClick 钩 View.performClick before、靠描述含
  create/创建/新建认创建入口顶栏同帧收 Dock。新增
  apps/instagram/InstagramPlus.java（build.sh 白名单同步）：只看
  不拦 performClick/触摸/返回键，id=creation_entrypoint（官方包
  按 :id/ 核对存在）或描述含 create/创建/新建，且在顶栏里（祖先
  id 以 action_bar 开头或顶栏区 y<110dp，旧口径）才算+，底部
  中间创建格不在顶栏不误认；点+当刻 Dock 全藏。恢复靠实测菜单
  证据消失：已认 sheet 容器新出现、候选容器新挂上/新显示、
  bottom_sheet_camera_container（官方包真 id）有内容、主窗口
  失焦、原生栏被宿主藏掉，任一成立续藏并记证据；返回键/菜单后
  触摸/切 tab 提前复查，120 秒上限防锁死；点+后 3 秒一个证据
  都没实测到记警告并恢复避免误藏，靠加号识别日志行定位。只改
  Instagram 分类文件，未动共享层；其它界面底色、Reels 控件原生
  位置、Reels 收圆、评论/分享/更多弹层隐藏、文案展开隐藏都没动。
  真机未验，逐家6项仍未勾；装上后点首页和我的+看 Dock 是否全藏、
  关菜单是否恢复，日志看「加号点击实测/加号菜单实测开着证据=/
  加号菜单关闭 Dock恢复/加号识别」几行。

- 2026-12-26 Muse 对话框玻璃核查 0.2.161（versionCode 361，
  本地未推送，叠在未推的 0.2.160 之上）：用户问对话框玻璃是不是
  和 Dock 不太一样，并要求加进这一版、形状还是原来的。核查结论
  如实记：确实不一样，而且这一版没做到一样。Dock 是 Kyant 液态
  玻璃（独立类加载器覆盖层 drawBackdrop 采样宿主画面，vibrancy+
  blur 8dp+lens 24dp+容器色 alpha 0.4）；对话框此前只是把原有
  纯色/渐变背景 alpha 压到 40%，只有半透明，没有背景采样/模糊/
  折射/高光。卡点：对话框在 Muse 自己的 Compose 树里（类名全
  混淆 X.*，背景元素 X.39r/节点 X.39q），文字/按钮/输入都在宿主
  那一层；玻璃面板盖上去会盖住文字按钮，垫到宿主下面被整页内容
  盖住，模块 Kyant Modifier 也插不进宿主 modifier 链。这一版不
  擅自改形状、不套 Dock 胶囊：对话框外形/圆角/宽度/高度/内部
  布局保持原样，整框抬高 4dp 保留，背景仍原形状半透明；日志改
  说真话（「改半透明（不是Dock液态玻璃）」），新增原形状类名
  实测行和「液态玻璃未挂上」警告行，认到/抬高/半透明次数照旧
  记。下一版要做到一样得走宿主背景绘制节点那条路（节点绘制时
  按原形状画采样模糊），需要先定准节点坐标/形状裁切并真机验证，
  不能盲套。Muse Dock 五格无文字、底色、第五格、侧栏右移都没动。
  真机未验，逐家6项仍未勾；这一项不能算做完。

- 2026-12-26 Instagram 加号漏点补齐 0.2.162（versionCode 362，
  本地未推送，叠在未推的 0.2.161 之上）：讨论审 0.2.160 实现
  指出五处漏点，逐项核对都成立。①新鲜候选证据原来要求子 View
  数大于 0，Litho/Compose 叶子层会被空容器排除误杀后 3 秒误
  恢复；改只要求点击后新挂上/新显示、显示中且宽高大于 0，
  尺寸只记日志，常驻空容器靠点击前基线区分。②externalHidden
  原来加号和 Reels 文案共用一个开关，一边恢复会误放另一边；
  新增 apps/instagram/InstagramHidden.java 按来源记账（加号菜单/
  Reels文案），只放自己那份、都放掉才恢复，共享层口径不变、
  其它宿主不变，build.sh 白名单同步。③点菜单选项进创建页原来
  菜单证据消失立刻恢复会闪一下，120 秒上限还会打断长创作；
  改菜单证据消失先留 1500ms 交接宽限，宽限内相机容器有内容/
  原生栏被藏/新 Activity/已认 sheet/创建行任一出现换创建页
  证据继续全藏，退出以原生栏恢复显示且相机容器清空恢复；
  强证据不设上限，弱候选上限 30 秒记警告。④Litho/Compose
  点击不走 performClick 时触发会漏；加触摸兜底，attach 登记
  顶栏加号按钮本身，dispatchTouchEvent 只看不拦、落点命中已
  登记按钮实测 bounds 才触发，日志标触发来源，同一次点击
  performClick 与触摸兜底去重。⑤探针同一种只记一次可能点 +
  那刻没新行；加号点击后候选新挂上/布局实测按 t=+毫秒记行，
  证据行带 id/类名/父链/子 View 数/宽高/新挂上或新显示或
  常驻填内容区别。官方包调查合并：菜单本体是
  UniversalCreationMenuFragment 装进 BottomSheetFragment 呈现，
  根层 TouchInterceptorFrameLayout 无专属 id、子树 recycler_view
  找列表；universal_creation_menu_* 只是可选行 id 已删，
  action_sheet_container 与加号无关，creation_entrypoint 是
  QuickSnap 预览页入口不是首页加号、触发判据已删，触发只靠
  顶栏位置加 create/创建/新建描述认按钮本身，触摸兜底登记的
  也是这个顶栏按钮。菜单强证据收窄为 BottomSheet 候选层新
  出现/新显示且子树 recycler_view 有帖子/Reels/快拍等创建行，
  bottom_sheet_container/_container_view/_content_container 及
  prism 变体 bottom_sheet_content_view/bottom_sheet_contents/
  bottom_sheet_compose_view/bottom_sheet 作候选，sheet chrome
  常驻时复查内容从空变有/从隐藏变显示。混淆类 LX/0VT1 不钩
  当判据。只改 Instagram 分类文件，未动共享层；Reels 控件
  原生位置、其它界面底色、评论/分享/更多弹层规则没动。
  真机未验，逐家6项仍未勾；装上后点首页和我的+、点菜单选项
  进创建页再退出，日志看「加号点击实测/加号候选新挂上/
  加号菜单实测开着证据=/加号交接创建页证据=/全藏记账/
  加号菜单关闭 Dock恢复」几行。
  0.2.162 时序补记：加号隐藏是同帧触发，performClick before
  命中顶栏加号先全藏 Dock 再放行 Instagram 点击打开菜单，
  触摸兜底手指落下命中已登记按钮 bounds 就提前全藏、滑开/
  外抬起/取消恢复；菜单证据复查只维持和决定恢复，不做第一
  次隐藏，日志记隐藏时机=同帧触发，复查才藏记警告。
  0.2.162 钩子主路补记：加号改钩子为主、点击同帧预藏为辅。
  钩 BottomSheetFragment onViewCreated/onDestroyView 生命周期，
  命中后核对子 Fragment 原始名/子树 recycler_view/创建行，
  强证据成立才认定加号菜单开着，评论/分享/更多同类 bottom
  sheet 不误认；点顶栏加号同帧预藏防慢一拍，钩子命中确认
  维持，钩子销毁进交接宽限再恢复。LX/0VT1 只在原始名标注
  核对通过且不与主钩子重复时作辅助。钩子没挂上/类找不到/
  身份核对失败记警告退回点击加证据复查兜底，日志分开记
  点击预藏/钩子命中菜单开/钩子销毁/兜底恢复。

- 2026-12-26 长按拖动高亮跟手恢复扫描时期/设置页底栏手感
  0.2.163（versionCode 363，本地未推送，叠在未推的 0.2.162
  之上）：用户纠正他说的长按拖动高亮跟手是以前扫描时期那种，
  和 HoverBar 设置页自己的底栏（应用/主题/日志/关于四格）一样，
  不是 0.2.153 恢复默认的只拖选中胶囊，也不是主题预览 Dock。
  旧机制核查：扫描时期整条 Dock 可拖是 dampedDragAnimation
  手势挂容器 Row（旧克隆 8ca7b35d 删除整条拖之前），
  inspectDragGestures 按下即开始、无长按等待，拖动位移驱动
  胶囊；8ca7b35d 后改只挂选中胶囊。设置页底栏默认 Miuix
  官方 GlassNavigationBar（MiuixCoverageNavigationBar 镜像）：
  按下任意一格指示器先滑到那一格，横移过 touchSlop 后按
  grabOffset 跟手指绝对位置，松手按手指所在格切页；指示器
  边缘弹簧 leading 0.7/247、trailing 0.75/158、跟随
  1/1755、按压缩放 0.9。宿主 Dock 此前差在手势只挂选中
  胶囊（任意格按下不拖）、且 0.2.149/0.2.151 四家自写长按
  检测被格子 clickable 消费挡住/180ms 接管不灵敏。
  这次共享液态玻璃层 LiquidBottomTabs 统一恢复整条拖动：
  Initial pass 旁观按下任意一格、高亮先滑到按下格，横移过
  系统 touchSlop 接管并消费移动/抬起、按 grabOffset 跟手指
  绝对位置，松手按手指所在格走原生格点击同一回调切页
  （中间加号/头像格同理），300ms 内吞掉格子 clickable 的
  重复触发防切两次；普通点按不消费仍走每格 clickable；
  取消/抬起滑出按下格高亮回原选中格；收起成圆不拖、整颗
  圆只点开。胶囊层只绘制不再单独接手势，无模糊兜底同样
  整条拖。日志经 IsoOverlay onLog 记触发/落点格/松手切页/
  取消恢复。Muse 核对：Muse 宿主 Dock 与四家共用同一
  IsoDock/LiquidBottomTabs，此前 Muse 可以、四家不行不是
  选中格同步问题，而是四家被单独打开的自写整条长按检测
  被 clickable 消费挡住/接管不灵敏，Muse 没开那个开关、
  走默认选中胶囊拖所以按住选中格能拖；恢复后所有宿主
  统一任意一格按住拖、高亮跟手、松手切落点格，Muse
  已好的选中格拖动不改坏（按下选中格同样跟手）。
  只改共享液态玻璃显示层和 IsoOverlay 日志透传，宿主各自
  切页/显隐/底色/角标逻辑没动。真机未验，逐家6项仍未勾；
  装上后任意一格按住横拖看高亮是否跟手、松手是否切落点
  格、普通点按是否只切一次，日志看「长按拖动高亮跟手
  触发/落点格/松手切页/取消恢复」几行。

- 2026-12-26 底色压透明不动高度原则 + Muse 对话框玻璃垫底
  0.2.164（versionCode 364，本地未推送，叠在已发布 0.2.163
  之上）：山口定准所有宿主底色都按把底色层完全压透明处理，
  不动布局高度、不动内容位置；内容本来就在底色后面过去，
  去底色不靠改高度、缩卡片或延伸铺底猜。逐家仍按各自分类
  和点到点改，保护已确认没问题的地方；其它宿主后面逐家按
  这个原则审计，本批不顺手改所有宿主底色。
  本批只做 Muse 对话框：背景从 40% 不透明完全压透明（0%），
  底下垫和 Dock 同一套 Kyant 玻璃面板（vibrancy/blur 8dp/
  lens 24dp/表面 alpha 0.4），面板垫在宿主 ComposeView 下面，
  位置大小圆角按背景节点 X.39q.AEO 实测矩形与原形状 outline
  半径重建，形状还是原来的、不套 Dock 胶囊，整框抬高 4dp
  保留，文字按钮输入留在上面。挡住玻璃的页面底色层只压
  透明、不动高度位置，日志登记压的是哪几层。面板没确认
  画出/矩形偏差非零/实测过期一律回退原形状 40% 半透明并
  记警告，不拿半透明冒充液态玻璃。键盘弹起和多行变高靠
  节点每帧实测跟随。Muse Dock 五格无文字、底色去除、
  第五格直达、侧栏右移未动。真机未验，清单未打勾；装上后
  看「Muse:对话框实测/玻璃面板已垫/压完全透明层/回退」几行。

- 2026-12-26 丝目+腾讯先锋底色压透明不动高度 0.2.165
  （versionCode 365，本地未推送，叠在 0.2.164 Muse 对话框
  玻璃之上）：山口装 0.2.163 真机报告丝目和腾讯先锋底色还是在，
  并上传新日志（06:49–06:50，腾讯先锋五格/丝目五格/Muse）。
  腾讯先锋日志实测五格根背景已清、Pager 底 2644/2772、页底
  2453、Pager 下内边距 56dp、导航栏透明，2644 以下露的是祖先链/
  decor/窗口背景；丝目五格 container 拉满 2772、下边距 0dp、
  下内边距 55dp、背景来源=窗口底 0xff100e1c，动态/我的采样垫色
  也是窗口底色，涂的那条就是底色。两家删干净改高度/延伸铺底：
  腾讯先锋删 Pager 延伸+补内边距+刷页面底色，丝目删导航 inset
  归零+祖先拉满+container 边距内边距改写+涂窗口底色到 container
  和采样垫色。改按压透明不动高度：底色层逐层完全压透明（根/
  container/Pager/色带/祖先链/decor/窗口背景，登记拦截写回），
  原生栏只压背景和 alpha、栏高不归零，内容不延伸、边距内边距
  原生，页根背景是页面自己的不压只记日志。共享层只加默认关的
  pressTransparentBase 开关，丝目/腾讯先锋开，其它宿主行为不变。
  保护：腾讯先锋内容原生位置/高亮跟原生当前页/原生文字色/中间
  加号弹层不填充未动；丝目首页卡片原生位置/五格 Dock 位置/
  采样模糊未动（采样不垫色）。真机未验，清单未打勾；装上后看
  「丝目:底色复查通过(压透明不动高度)/腾讯先锋:底色复查通过
  (压透明不动高度)」两行，里面有压透明层清单和高度没改对账，
  没去净会记警告。

- 2026-12-26 Instagram 日志整段没有 + 加号返回恢复延迟 + Reels 底色
  0.2.166（versionCode 366，本地未推送，叠在 0.2.165 之上）：
  山口真机确认 Instagram 日志整段没有；加号菜单 Dock 已隐藏但
  返回后好久才恢复；Reels 底色不要盲目压透明。日志根因是入口/
  挂载/加号/探针 I 级行被总开关同步时机和按家名单过滤，且入口
  心跳无调用方；新增 Instagram 自家关键行通道和入口心跳，关键行
  绕过 I 级详细/按家过滤、总开关仍由接收端把关，10 秒没实测到
  原生栏记警告。普通关菜单/返回改即时恢复，只有实测点菜单选项
  或创建页证据出现才交接保持隐藏；日志记隐藏/关闭/恢复时刻和
  延迟，慢于 350ms 警告。Reels 先量视频/内容底边和底色层位置，
  视频铺到 Dock 后面才压透明，不动高度/内容/控件；没铺到不压、
  不拉高，警告明说会露窗口黑底/空白。其它界面不碰，Reels 收圆/
  文案展开隐藏/评论分享更多隐藏口径未改。真机未验，清单未打勾。

- 2026-12-26 YouTube Shorts别人主页顶部展开 + Shorts停留30秒自动收圆 + Shorts控件抬高
  0.2.167（versionCode 367，本地未推送，叠在未推的 0.2.166
  之上）：山口定从 Shorts 进别人主页也改为划到顶部才展开；
  Shorts 界面本身展开停留 30 秒自动收成圆；真机 Shorts 控件都
  没有抬高。只改 YouTube Shorts 这三处，首页、非 Shorts 来源
  别人主页、评论和搜索口径未改。
  Shorts别人主页：刚进入 Dock 展开，上滑收圆，下滑没划到别人
  主页列表顶部不自动展开，划到顶部才展开，点圆手动展开后下滑
  又收圆（到顶除外）。来源按 Shorts 根层在场、选中 Shorts 格、
  或 Shorts 界面触摸落下后 3 秒内别人主页信号出现锁存；首页进
  别人主页不误认。顶部实测优先选与别人主页信号共同祖先最深的
  results 列表，canScrollVertically(-1)=false 才算到顶；列表没
  实测到记警告、不假报到顶。日志记来源 Shorts别人主页、方向、
  列表 id/共同祖先深/能上滚/到顶和 Dock 结果。
  30秒自动收圆：只在 Shorts 界面本身（Shorts 格或首页信息流点
  进 Shorts，日志分开记来源）Dock 展开时计时；离开 Shorts、进
  评论全藏、进别人主页、回首页、已收圆都取消不触发。Shorts
  上滑/下滑、点圆手动展开、刚进入、关评论恢复展开都重新计时。
  日志记计时开始/重置原因/取消原因/自动收起时刻。
  Shorts控件抬高：官方包 21.51.370 核对 reel_time_bar、
  reel_watch_fragment_root、footer/info/byline/bottom_action/
  control_group/right_dyn_bar 等 id 都是 :id/ 类型；footer 容器
  高 184dp。旧法只从单页子树 findViewById 首个候选、整屏容器
  静默跳过、抬完就停，宿主写回 translationY 或候选晚 attach/
  相邻页首个候选都会让真机看起来没抬。改 attach 登记全部控件
  候选，按同 Shorts 根、显示中、当前页纵向重叠筛选，嵌套只抬
  最外层，整屏 overlay/interactions 跳过并记原因；进度条底边
  目标为展开 Dock 上沿上方 4dp，头像/名称/文案/右侧操作栏/
  右下角同量抬、相对位置不变。宿主 setTranslationY 写回按原值
  加抬高量拦截；detach/离开 Shorts/Dock 拆除还原。日志记认到/
  跳过容器及原因、自然底边、目标底边、抬高量，抬高量 0、头像
  名称或右侧栏没认到记警告。真机未验，清单未打勾；装上后看
  「别人主页进入 来源=Shorts别人主页/Shorts别人主页下滑未到顶部/
  滑到顶部自动展开/Shorts自动收圆计时开始/停留30秒自动收圆/
  Shorts控件已抬高/没抬/抬高不全」几行。

- 2026-12-26 YouTube 首页划到顶部展开慢一拍 0.2.168
  （versionCode 368，本地未推送，叠在未推的 0.2.167 之上）：
  山口真机报告首页划到顶部了 Dock 展开有点慢一拍。只改首页
  顶部展开时机，Shorts、Shorts别人主页、首页上滑收圆、手动
  展开后下滑收圆、评论搜索、Shorts控件抬高、30秒自动收起
  未改。根因是到顶判定只在下滑跨 28dp 时查滚动前状态，抬手
  惯性等 150/400/800ms 延迟复查。改下滑每帧分发后即时判定
  加抬手惯性逐帧判定，列表到顶部同帧展开，没到顶部不展开；
  Shorts别人主页原复查不变，首页延迟复查只作兜底并记警告。
  日志记下滑开始/到顶/展开时刻和延迟毫秒，超过 50ms 警告。
  真机未验，清单未打勾。

- 2026-12-26 YouTube 首页别人主页顶部识别不准确 0.2.169
  （versionCode 369，本地未推送，叠在未推的 0.2.168 之上）：
  山口真机报告首页的别人主页往下滑了一点还是识别的顶部。
  共用关系：首页与别人主页共用 scrollTopMeasured；首页进
  别人主页此前不走顶部判定、下滑直接展开。只改这一处接
  严格顶部判定：第一项位置为 0、顶边贴住列表顶边加顶部
  padding、且不能再往上滚才算到顶；量不到严格证据记警告
  按没到顶。Shorts 别人主页共用严格量测，首页本身判据和
  其它来源别人主页下滑展开不变。日志记列表 id、第一项
  位置/顶边、列表顶边、顶边差、能不能上滚、判定结果。
  真机未验，清单未打勾。
- 2026-12-26 YouTube 首页别人主页顶部阈值按初始状态修正 0.2.170
  （versionCode 370，本地未推送，叠在未推的 0.2.169 之上）：
  山口截图澄清刚进入初始状态就是顶部，下滑一点就离开顶部，
  不能等滑到只剩分类栏贴顶才不识别。核对 0.2.169 只量结果
  列表第一项不够，官方包显示 channel_header 在折叠顶栏的
  collapsing_header_container 里、结果列表外。只改首页来源
  别人主页：记页头初始顶边/底边/高度，下滑离开初始值超过
  2px 或顶栏小频道名出现就没到顶，回到初始位置才算顶部；
  日志记页头差值、第一项位置、小频道名和判定。首页判据
  不变，Shorts 和 Shorts 别人主页规则不变。真机未验，清单
  未打勾。
