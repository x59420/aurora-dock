# Aurora Dock 状态

## 当前版本
**0.2.19（versionCode 219）**，包名 `com.aurora.dock`，签名 34D880…E37D（同一把，可直接覆盖安装）。

## 0.2.19（2026-12-16）格数写死规格 + 探测只定位 + 不盲显 + insets 归零/padding 保护 + 显隐滞回

### 改了什么
- 格数写死：虚拟宿主格数恒为各家规格（Spotify 5 / X 5 / GitHub 4 / Threads 5 / Play 3 / ChatGPT 4 / Muse 5），探测只定位行/点击目标/选中回读；探到格数不符只记日志，不改 Dock 格数，格数迟滞采纳与学到的格数停用。规格格与探测格按标签优先、几何最近对齐，点击/选中/标签都走映射。
- Spotify 可选格：Premium 缺席（会员版探到 4 格且无 Premium 标签）时隐藏该格，规格恒 5 格，其余格顺序与点击不变。
- 不盲显：定位不到原生底栏行不挂载 Dock，只记诊断日志，定位到再挂（Play Tab节点=0 不再盲画）。
- insets 改归零 + padding 保护：navigationBars/systemBars bottom 改 0 不用负值；滚动容器 bottom padding 清零并 Hook View.setPadding/setPaddingRelative 拦宿主写回（只拦已登记容器），收起/拆除注销并还原。绘制裁剪删栏保留。
- 显隐滞回：页面判据连续 3 次探测周期一致才切换显隐；IME/全屏/另一页强信号立即收。
- 选中态：以点击格为基准，回读对齐可信才校正（点击后 1.2 秒内矛盾回读先忽略），回读不到不闪回。

### 验证
- 本地 javac 全量编译干净。
- 真机待验（发版后）：各家格数恒为规格、Play 未定位时无 Dock、内容铺底、显隐不抖、点格选中不闪回；日志看「格数写死」「未定位到原生底栏行，不挂载」「insets 已归零」「padding 保护拦截」「显隐滞回切换」「选中态回读校正」行。

## 0.2.18（2026-12-16）修 Dock 被自家裁剪误删 + 去掉盖带 + insets 抵消底栏占位内容铺底

### 改了什么
- Dock 消失修复：findCanvasViews 不再登记自家玻璃 ComposeView，NativeBarEraser 裁剪排除 com.aurora.dock 祖先链，探针不再把自家格子当宿主 Tab。
- 虚拟盖带 VirtualCoverView 不再挂载：原生栏只靠绘制裁剪删除，玻璃采样下方真实内容，不再盖一层。
- 内容铺底：hook View.dispatchApplyWindowInsets，对 decor/content/宿主画布把 navigationBars/systemBars bottom 改为 -bandH，抵消 Scaffold/自定义布局的底栏占位 padding，滚动内容铺到物理屏底滚进 Dock 背后；锚底控件 navigationBarsPadding 对负值按 0，输入框/迷你播放器不下沉；IME inset 不动；Dock 收起/拆除停用并还原。
- View 滚动留白清理扩大到 LithoView/ComponentHost/NestedScroll，paddingBottom 清到 0 并放开 clip，收起还原。

### 验证
- 本地 javac 全量编译干净。
- 真机待验：Dock 正常显示、内容滚到 Dock 背后、输入框原位可点、原生栏消失；日志看「内容铺底 insets 已抵消底栏占位」行。

## 0.2.17（2026-12-16）内容铺到底不动布局：清滚动留白 + 原生栏绘制删除 + 采样真实内容

### 背景（0.2.16 真机画面 + 用户要求）
- 0.2.16 玻璃胶囊里折射出上下翻转的输入框（镜像延伸把镜面上方内容翻进胶囊），图标被盖住。
- 用户要求：内容铺到底这是关键，采样就是下方的内容；但不能动布局，输入框/迷你播放器下沉了没法点击。镜像、边缘拉伸、容器拉伸三种填充/移位方案均被否。

### 改了什么
- 回退 content 负 margin 拉伸与镜像/边缘拉伸填充：锚底控件位置和点击原样，玻璃 painter 与盖带直接画宿主内容树，采样 Dock 下方真实内容。
- 内容铺底只清滚动留白：扫描大滚动容器，清 paddingBottom 到导航栏 inset、clipToPadding=false，列表内容滚进 Dock 背后；原值记录，Dock 收起/拆除还原，轮询补清。
- 原生底栏删除保留 NativeBarEraser 绘制裁剪，只删底栏那一条像素，节点与点击派发不动。
- 整屏 Compose 画布宿主（Spotify/X/GitHub/Play/ChatGPT）列表 contentPadding 在画布内部清不掉时日志明说，不用动布局凑。

### 验证
- 本地 javac 全量编译干净。
- 真机待验：内容是否滚到 Dock 背后、输入框/迷你播放器原位可点、原生栏是否消失、胶囊内无镜像文字。

## 0.2.16（2026-12-16）虚拟宿主删除原生底栏：绘制裁剪替代盖带遮盖

### 背景（0.2.15 真机画面 + 日志）
- 用户画面：虚拟宿主原生底栏图标透过玻璃 Dock 露出并错位成双影。根因：原生栏画在整屏 Compose/Litho 画布里、没有独立 View 可藏，旧版靠盖带+玻璃镜像遮；镜像裁剪坐标错误（画布已平移 -region，clipRect 用了采样区高度），镜像从没画出来，玻璃直接采到原生图标。
- 用户明确要求：和其它软件一样的效果，删除原生、Dock 直接替代，不再遮盖。

### 改了什么
- **NativeBarEraser**：hook 承载底栏的画布 View（Compose 画布 + LithoView/ComponentHost，与底栏带相交的最多 6 块）的 draw，绘制前裁到原生底栏上边（镜面 Y），底栏那一条像素根本不画，与真实底栏 alpha 归零同一效果；独立小块底栏画布整块在镜面以下等于整块删除。
- 点击通道保留：语义/Provider 节点与触摸分发不走 draw，虚拟点击照常派发。Dock 收起（二级页/输入法/播放页）时停用裁剪并 invalidate，原生栏立刻回来；拆除时注销；校准后镜面 Y 变化重新登记。
- 盖带/镜像降为兜底填充，并修两处裁剪坐标（painter 第一遍只画镜面以上、镜像裁剪改窗口坐标；盖带第一遍裁到镜面线）。
- 真实底栏宿主未动（本来就是 alpha/高度归零删除，0.2.15 日志里 Instagram 归零生效）。

### 验证
- 本地 javac 全量编译干净。
- 真机待验：日志应出现「原生底栏已删除（绘制裁剪 N 块画布 · 镜面Y=…）」；Muse/Threads（Litho）、GitHub（小画布）、Spotify/X 是否还露原生图标，点格子是否照常切页；Dock 收起时原生栏是否回来。

## 0.2.15（2026-12-15）虚拟底栏按真机截图定规格：tab 集合 + 广播设置通道 + 迟滞记忆

### 背景（0.2.14 真机日志 + 用户七家原生底栏截图）
- 0.2.14 日志：GitHub/ChatGPT/Muse 已校准但点击后选中回读恒 -1（回读坏还是没切页分不清）；Muse 格数 4/5/6 跳变、显隐拉扯；Google Play 仍未校准；Spotify/X/Threads 只有入口心跳「设置同步=读不到 日志=关」，冷启动读不到设置。
- 用户截图定版七家原生底栏（与旧规格多处不符）：Spotify 免费版 5 格（主页/搜索/音乐库/Premium/创建）；X 纯图标 5 格（主页/搜索/Grok/通知/消息气泡）；GitHub 4 格带字（主页/Inbox/探索/Copilot）；Threads 纯图标 5 格（主页/私信纸飞机/发帖/动态爱心/个人主页）；Google Play 3 格（游戏/应用/搜索）；ChatGPT 纯图标 4 格（首页/Dots 云朵/图片/探索四圆）；Muse 纯图标 5 格（对话/动态文档/构想灯泡/目标勾选框/资料库图形）。

### 改了什么
- **广播设置通道**：宿主冷启动发显式广播请求设置，模块进程回推（新 SettingsRequestReceiver）。修 Spotify/X/Threads 冷启动读不到设置、日志恒关（包可见性挡 Provider、SELinux 挡文件，显式广播不受限）。
- **规格按截图定版（tab 集合，不写死数量）**：七家 Assets 更新标签/图标/兜底格数；新增图标 SEND/BOT/CLOUD/BULB/CHECKBOX/FEED/SHAPES/MUSIC_NOTE/TRAY/GROK/TELESCOPE/DOTS4/PLUS_PLAIN/CHAT_PLAIN，全部按原生形状画线框+实心两套（Grok=斜线圆、GitHub 探索=望远镜、ChatGPT 探索=四圆圈、Spotify 创建=纯加号、X/Muse 气泡无三点）；各家标签→图标覆盖表（同名不同图）。标签跟随应用语言：探测标签优先，读不到用规格中文兜底（用户 2026-12-15 定）。
- **图标改规格绑定（用户定：靠识别不靠谱）**：图标选择顺序改为 本家覆盖表 → 规格 tab 集合按名对号 → 文字语义（只收规格集合内的图标）→ 规格槽位 → 文字兜底 → 下标兜底，不再让通用文字识别压过规格。
- **图标复核修正（对着真机截图逐颗复查后）**：Grok 改为两段断弧+冲出弧外的斜切（旧版整圆+斜线像禁止符号）；Copilot 改猫头鹰脸（竖椭圆双眼+眼下两道竖缝，旧版是带天线机器人）；Dots 改花边云团+两道小弧；ChatGPT 图片改叠照片（新 PHOTO_STACK，旧版单相框）；Muse 动态改叠文档（后张露书脊）、资料库改左上菱形/右上三角/左下圆/右下方块；Threads 私信纸飞机改朝右、发帖改纯加号（原生是浅底胶囊+加号，不套方框）；Spotify Premium 改实心圆盘（原生 logo 未选中也是实心）；GitHub 望远镜补分节线+三脚。
- **图标换原生字形（手画坐标始终有差距，改用原版路径）**：X、Spotify 自安装包提取原版矢量（ic_vector_* / encore_icon_*，含选中/未选中双态）；GitHub 用 Octicons 原版路径、Google Play 用 Material 原版路径；Threads、Muse、ChatGPT 图标为编译格式（Meta ikon / Compose 编译），自真机截图描摹原生轮廓生成双态字形。原生纯图标的四家（X/Threads/ChatGPT/Muse）Dock 同步隐藏文字标签。
- **图标形状按应用拆分（分类补完）**：此前规格表在各家文件夹、形状却集中存放（NativeGlyphs 大文件分段 + HostIcons 手绘）。现把每家专属形状拆回 `apps/<应用>/<应用>Glyphs.java`（X/Spotify/Threads/Muse/ChatGPT/GitHub/Play 提取描摹字形，番茄/闲鱼/微信/小红书/YouTube/QQ/拼多多/阿里云盘的单家手绘形状）；NativeGlyphs 只剩多家共用的通用字形与共享笔刷（6526 行 → 713 行）。8 家内建矢量仍在 res/drawable（Android 资源结构不允许按应用分子目录），靠文件名前缀区分、由各家 Assets 登记。
- **8 家内建矢量转各家 Glyphs（去共用第一阶段）**：得物/拼多多/QQ/淘宝/贴吧/小红书/YouTube 的内建矢量与 PNG 资源逐路径转换/描摹为各家 `apps/<应用>/<应用>Glyphs.java` 字形（淘宝/拼多多官方真矢量含 group 变换；QQ 蓝底白图、淘宝橙、拼多多红、贴吧紫、小红书红加号等品牌色保留，选中态保色判据与内建矢量同一条）；微信按用户点名换 iPhone Duo 适配版图标（自用户截图描摹：气泡/通讯录人形加横线/指南针/人形，选中态实心）。`app/res/drawable` 只剩设置页 tab 图标，内建资源通道（NativeAssets）对这 8 家关闭。javac 全量编译通过。
- **第二阶段逐家原生图标（去共用）**：京东（官方 PNG 描摹，Joy 狗首页、京东红）、番茄（按形状对号：书城房子/书架书本/短剧播放方块橙青双色/我的）、闲鱼（官方 ic_tabbar_* 描摹，黄底卖闲置圆钮）、联通（官方 main_tab_* 描摹，选中联通红、中间联通结）、电信（官方 ic_main_* 描摹，电信蓝，第三格按现行版更正为「生活」）、腾讯先锋（Flutter MaterialIcons 字体提取）逐家转成各家 Glyphs 并出对照图。微信 Duo 图标改走官方 iOS 包提取：逆向 wesvg.vmsvg 编译矢量格式（Murmur3 索引 3082 条），取 tabbar 线框 + filled 实心两套原值路径，替换截图描摹版。
- **分类补完（通用形状归位）**：GitHub 的托盘/望远镜/Copilot、Play 的游戏/搜索原借通用编号，现归位为 GH_INBOX/GH_EXPLORE/GH_COPILOT、PL_GAME/PL_SEARCH（形状不变）；Play 地区变体格 图书/我的、ChatGPT 变体格 项目/Codex 新增本家字形（PL_BOOK/PL_PERSON、CG_FOLDER/CG_CODEX，变体格形状待真机确认）；ChatGPT/Threads/GitHub/Play 的标签覆盖表全部认回本家字形，修掉 ChatGPT 探索/图片在标签路径借通用 DOTS4/PHOTO_STACK、Threads 主页借 HOME_SOFT 的不一致。已转各家不再引用通用形状；通用形状只剩抖音/快手/阿里云盘/陌陌（待截图与阿里云盘方案决定）与未知宿主兜底。
- **格数迟滞 + 规格记忆**：校准后格数变化要连续 3 轮一致才采纳（治 Muse 4/5/6 跳变）；采纳后格数与标签存进宿主 prefs，冷启动探不到先认学到的规格（会员增减 tab 自动跟随）。
- **选中回读四路认**：a11y/Provider 节点认 isSelected/isChecked/祖先选中标记/stateDescription；语义节点补 ToggleableState=On。点击后复探 600ms + 1600ms 两次；整行无选中标记时日志明说「回读不可用，不能断定没切页」，不再误报未切换。
- **Play 签名再放宽**：带标签的可点语义节点也算 Tab 候选（行几何过滤兜底），治 Play Tab节点恒 0。
- **胶囊底边扣导航栏 inset**：原生格子矩形包住导航栏时胶囊底边停在导航栏上沿（治 ChatGPT 胶囊贴屏底）；盖带仍到物理屏底。

### 验证
- 本地 javac 全量编译干净。
- 真机待验：三家日志段是否出现；七家格数/图标/标签与原生一致；点击是否真切页（回读日志 + 画面）；Muse 不再跳格；Play 是否校准。
- **陌陌补齐（去共用收尾）**：官方包 vector + SVGA 选中态原图（首页/直播/消息/小宇宙/更多，逐格官方选中色），选中弹跳动画按 SVGA 关键帧复刻（iconBounce 能力位，陌陌/QQ/闲鱼/联通/贴吧开启）。
- **全宿主图标核对修正（2026-12-16，用户逐家核对）**：QQ 改四格（消息/频道/联系人/动态）；YouTube 改四格纯图标（首页/Shorts/＋/你）；阿里云盘改三格（首页/文件/我的）；番茄/抖音/快手暂时纯文字（textOnly 能力位）；贴吧中间格标签改回「小卖部」（＋已移到右上角）。手绘图标全部换官方原图提取：贴吧四格+小卖部店铺、联通权益（13.3 官方包）、闲鱼中间黄圆（main_post 原图）、京东整套换 16.2.50 官方 AI 版、拼多多四格与官方核对一致（中间领券服务端下发、包内无原图，如实标注）；电信消息铃铛同为服务端下发、包内无原图。腾讯先锋五格换 7.10.0.7012001 官方原图（中间黑圆绿＋专属字形）；社群选中绿气泡为远程下发、包内无原图，经用户同意用官方气泡轮廓按真机配色。
- **新增 Instagram（第 26 家，真实底栏非虚拟）**：com.instagram.android，底栏五格纯图标（主页/Reels/私信/搜索/个人主页），apps/instagram/ 独立分类（Assets/Pages/Sweep/Adapter/Glyphs），作用域/queries/README 同步 26 家；原生无文字标签 Dock 同步隐藏，选中纯黑。页面/让位开关按同类信息流应用起步，真机待验。

## 0.2.14（2026-12-15）虚拟探测深修：遍历预算/剪枝、签名放宽、多画布、Provider 子节点、真实底栏防抖

### 背景（0.2.13 自动上传日志 12:53–13:00）
- 日志通道已通：Play / GitHub / ChatGPT / Muse 四家有日志段（Spotify / X / Threads 未出现）；四家 Dock 都挂上了、盖带 325px 正常、点击都派发了，但探测全部未校准（Tab节点=0、a11y=0/0、语义=0/0）。
- GitHub 出现真实底栏误接管抖动：12:56:56 认到内容区 ConstraintLayout 当底栏接管，底栏随滚动移出屏幕后被打回虚拟，十几秒内来回切两次。

### 改了什么
- **语义遍历**：预算 8000→30000 并加带外子树剪枝（子树底边 <76% 屏高直接跳过，信息流大子树不再吃光预算，底栏走得到）。
- **签名放宽**：Tab 候选增加 Role.Button + OnClick（自定义底栏常用 clickable+Button 而非 selectable+Tab）；Role 数值修正（Tab=5，旧版写成 4=RadioButton，靠 toString 兜底才没全错），读取改 getValue()+非 public 字段反射。
- **多画布探测**：所有 AndroidComposeView（面积降序、≥1%、最多 4 块）都探再合并，底栏不在最大画布上也不漏（GitHub 安装时主画布只占 9%）。
- **Provider 子节点**：mChildNodeIds 是 android.util.LongArray，旧版按 long[]/List 读全落空、虚拟遍历在根就断；改为 size()/get(i) 反射读。Provider 获取改走公开 API View.getAccessibilityNodeProvider()。
- **细诊断日志**：未校准日志带上语义访问/有界/带内计数、a11y 计数、Provider 数、虚拟访问数、带内节点样本（bounds/Role/Selected/OnClick/文案，最多 8 个）和首个异常类名——下一次日志能直接定位卡点。
- **真实底栏防抖**：安装时真实底栏必须在底带内（或该 Activity 已接管过）才走接管；tick 切换要求连续 3 轮稳在底带内，单轮探到只计数。
- **点击后验证**：虚拟点击派发后 600ms 再探选中态并记日志（已切换/未切换/探不到），派发成功≠页面切了能直接看出来。
- **入口心跳**：Spotify / X / Threads 在 0.2.13 里 Dock 出现了却没有日志（模块已装载、通道断）。入口与设置同步结果改走心跳广播（绕过本地开关、接收端仍按开关落盘，开关关着不记录），下一次日志能直接定位通道断点。
- **显隐修复（「去哪个界面 Dock 都还在」）**：未校准时不再永远显示——底带曾有节点、之后连续约 3.2 秒全空就收起（宿主没在显示底栏），底带恢复自动显示；输入法打开、全屏页面直接收起。真实底栏误认收紧：子项排底边必须贴屏幕最下沿 72dp 内、顶边在 78% 以下，不再把详情页按钮排认成底栏。
- **玻璃取景改镜像延伸（「上面的画面移到下面了」）**：旧版取景把上方内容整体平移一个带高填进玻璃，和周围对不齐。现在以原生底栏上边为镜面，镜面以下用上方内容镜像填充（Backdrop 位图采样、玻璃图层实时绘制、盖带三处一致），分界连续对齐，原生图标不透重影。

### 验证
- 本地 javac 全量编译干净。
- 真机待验：四家是否校准（日志出现「首次校准」）、点击后选中是否切换、GitHub 不再抖动；Spotify / X / Threads 日志段是否出现。

## 0.2.14（未发布，本地已完成，待确认推送）虚拟底栏探测三修 + GitHub 接管防抖

### 背景
0.2.13 首份自动上传日志（2026-12-15 12:57 上传，覆盖 Google Play / GitHub / ChatGPT / Muse）：
日志通道与自动上传已通（四家都有日志段、设置已同步），盖带 325px 正常，Muse 5 格正确；
但四家全未校准（Tab节点=0、a11y=0/0、语义=0/0），点击全走 ComposeView 派发；
GitHub 认到真实 View 底栏接管后底栏随滚动移出屏幕，十几秒内虚拟/接管来回切两次。

### 改了什么
- **Provider 遍历根因**：`mChildNodeIds` 在 AOSP 里是 `android.util.LongArray`，旧版只认
  `long[]`/`List`，虚拟层级遍历在根节点就断了，a11y 永远 0/0。改按 `size()`/`get(i)` 反射读；
  Provider 获取改走公开 API `View.getAccessibilityNodeProvider()` 优先、委托反射兜底。
- **语义遍历**：预算 8000→30000 并加带外子树剪枝（父界底边 <76% 屏高整棵跳过），
  信息流大子树不再吃光预算饿死底栏；Role 数值修正（Tab=5，旧版写 4=RadioButton，
  且只找 public 字段）；签名放宽接受 Role.Button+OnClick（行几何过滤兜底）。
- **细诊断**：「虚拟探测未校准」日志新增遍历计数（语义访/有界/带内、a11y访/带内、
  Provider 数、虚拟访、异常类名）与带内节点样本（界/Role/Sel/Click/文案，最多 8 个），
  每 25 轮再记一条——下一次日志能直接定位卡点，不再只有总数 0。
- **GitHub 接管防抖**：虚拟→真实接管切换要求真实底栏连续 3 轮稳在底带内；
  安装时真实底栏须在底带内才接管，该 Activity 接管过则保持接管偏好。

### 验证
- 本地 javac 全量编译干净（Kotlin 仍由 CI 验证）。未推送，待用户确认发 0.2.14。

## 0.2.13（2026-12-15）修复 0.2.12 设置白屏

### 改了什么
- 0.2.12 的 SettingsProvider 在组装返回行时调用了 `DockPrefs.logEnabled`；日志开关关着时这条路会反过来 query 自己这个 Provider，无限递归把模块进程拖崩，表现就是打开设置白屏。Provider 改为直接读本地 `verbose_log` 值；`moduleLogEnabled` / `syncFromProvider` 在模块自己的进程里直接短路，不再自查。
- 本地 javac 全量编译干净。

## 0.2.12（2026-12-15）日志通道：冷启动读不到开关 + 日志自动上传仓库

### 改了什么
- **根因**：宿主冷启动读「记录日志」开关靠 XSharedPreferences 读模块 prefs 文件，文件写入是「临时文件 + rename」，权限会丢，冷启动的宿主经常读不到——用户明明开了日志，Spotify / X / Muse 等虚拟宿主一行日志都没有（设置广播只送得到当时正在运行的宿主）。
- **Provider 设置通道**：新增只读 ContentProvider `com.aurora.dock.settings`（Binder，不依赖文件权限、不含令牌）。`syncFromModule` 先走 Provider、文件作兜底；`logEnabled` 跨进程判断也先走 Provider（3 秒缓存）。GenericEntry / QqEntry / WxEntry 在 Application 起来后立刻同步一次，日志从第一页就有。
- **日志广播防丢**：LogBus 显式广播加 `FLAG_INCLUDE_STOPPED_PACKAGES`，模块应用刚更新完还没打开过设置页时日志也不会被系统丢掉。
- **日志自动上传**：设置新增「日志自动上传」。填一次 GitHub 细粒度令牌（只存本机模块配置，不进仓库、不广播给宿主），之后打开软件产生的运行日志会在 15 秒防抖后自动同步到私有仓库 `logs/device-log.txt`，不用再手动导出发送。设置里能看最近上传状态、能立即上传。Manifest 新增 INTERNET 权限（仅模块进程上传用）。

### 验证
- 本地 javac 全量编译干净（Kotlin 仍由 CI 验证）。
- 真机待验：冷启动 Spotify / X / Muse 后设置页应出现对应日志段；填令牌后仓库 `logs/device-log.txt` 应自动更新。

## 0.2.11（2026-12-15）虚拟底栏三修：原生栏露出 / tab 识别 / 点击无反应

### 改了什么

真机截图（Muse 宿主）定位三个问题，全部在虚拟底栏共用逻辑里：

- **原生栏露出**：盖带高度塌陷。装载首帧替身 bar 还没布局（高 0），
  applyGeometry 从 bar 高度反推盖带顶，整带被压成 1px 且再也长不回来；
  取景偏移跟着变 1，原生图标透过玻璃全露。改：盖带高装载/校准时定死
  存入 Holder，几何一律认它，不再读未布局的 bar。
- **tab 识别不对**：Litho 宿主（Muse/Threads）的无障碍虚拟子节点在
  进程内用 node.getChild 解析不出来，探测永远探不到格子，只能盲显；
  Muse 兜底表还写着 3 格（原生是 5 格），格子全错位。改：新增
  AccessibilityNodeProvider 虚拟层级遍历（收集 + performAction 点击）；
  Muse 兜底表改 5 格（对话/动态/发现/目标/我的），图标文案映射补
  目标/构想。
- **点击没反应**：坐标派发打 android.R.id.content 外壳，部分宿主
  中间层会拦；合成事件没标触摸屏来源，Litho 分发会丢。改：派发打
  命中点最深的宿主 View，事件标 SOURCE_TOUCHSCREEN；每次点击记
  路径日志（语义OnClick/Provider/命中派发），日志能直接看出卡在哪。

### 怎么验证

- Muse / Threads：5 格对齐、原生栏不露、点每格切页。
- Spotify / X / Play / GitHub / ChatGPT：同前，另看日志「虚拟点击」行路径。
- 导出日志：虚拟宿主应出现「首次校准」；点击行路径应为语义OnClick
  或无障碍Provider（Compose/Litho），坐标派发只应出现在探不到的宿主。

## 0.2.10（2026-12-15）虚拟底栏重构：Spotify / X / Play 等 Compose 宿主

### 改了什么

对照 LiquidTab 复盘后重构虚拟底栏（它的 Compose 先例 bilibili_in 靠专用
tab_host View + 固定格数 + 自记选中态 + 比例坐标点击，不做通用探测；
Spotify/X/Play 是整屏单块 ComposeView，没有专用 tab View 可压，
旧版「通用探测认行」太脆：找错画布、无障碍虚拟层级进程内读不到、
探不到就把 Dock 藏死）。新逻辑七家虚拟宿主共用：

- **找画布**：取面积最大的 AndroidComposeView（旧版撞第一块，
  Play/Spotify 页面里的小块 ComposeView 会把探测带偏）。
- **认格子**：语义 Tab 节点优先（Role.Tab / Selected+OnClick 签名），
  再退无障碍树（decor 根）、语义通用几何。诊断行带 Tab 节点数与画布面积。
- **显隐解耦**：探不到信号不再等于藏 Dock。装载门槛 = 探到 Tab 行
  或当前是宿主启动 Activity；校准过的宿主信号消失才收起（二级页），
  没校准过的保持显示。二级 Activity 探不到不装。
- **盖带**：新增盖带把底栏上方内容移位画满整带（到物理屏底），
  原生栏一像素不露；胶囊改按原生格子真实高度画，不再拉满整带。
  修正 applyGeometry 把整带上移一个导航栏 inset 的旧矛盾。
- **点击三级**：语义 OnClick 直接调用 → 无障碍 ACTION_CLICK →
  合成触摸打主 ComposeView 格中心（y 取胶囊中心，不再被导航栏条拉低）。
- Google Play / ChatGPT / Muse 补 forcedTabs（4/3/3），探不到时格数不乱。
- **根跳过 bug（番茄/联通/电信底色老样子的真因）**：三家的内容扫描都是
  `stack.add(root)` 后先判 `v == root` 就跳过，root 的子节点永远没入栈，
  整趟扫描只看了 root 一个节点——诊断全零、修复从没触发过。改：先入栈
  子节点再跳过 root 本身；联通/电信同步改广度优先 + 预算 5000。

### 怎么验证

- Spotify / X / GitHub / Threads / Google Play / ChatGPT / Muse：
  主页 Dock 显示、原生栏不露、点格子能切页、高亮跟手；
  进二级页（播放页/详情/设置）Dock 收起，返回恢复。
- 日志看「虚拟底栏首次校准」或「未校准·启动Activity保持显示」诊断行。

## 0.2.9（2026-12-15）按真机日志修：四家底色 + 虚拟探测

### 改了什么

真机日志（aurora-log-1215-0906）定位：

- **阿里云盘**：改锚已生效（候选 5、改锚 4），但平台「铺底会把顶部控件挤走，
  已还原高度」把补好的高度还原了，文件/我的页底色回来。改：阿里云盘豁免
  锚点校验；改锚后沿祖先链把停在底栏带上方的整宽容器逐层扩到屏底。
- **番茄小说**：诊断 pager已撑=0、页根候选=0——深度优先 1200 预算在 Compose
  大树里没走到 pager 就耗尽；平台只把内容铺到 2620（屏底 2772），带内 152px
  仍是底色。改：广度优先 + 预算 5000；扩页根时祖先链同步补高到屏底。
- **Google Play**：语义行始终探不到 + 自愈看门狗把收起的 Dock 反复放回（闪）。
  改：行过滤改按底边聚类取最大簇（带内混进低底边按钮不再全灭）；看门狗对
  虚拟宿主认「语义行不在」为成立原因，不再强行放回；探测失败记诊断计数。
- 联通/电信本轮日志未覆盖（未打开），0.2.8 的诊断行已在，下轮日志可见。

### 怎么验证

- 阿里云盘：首页/文件/我的三页底栏带都透出列表行。
- 番茄小说：书城/书架/消息/我的底栏带透出内容（诊断 pager已撑≥1）。
- Google Play：Dock 稳定显示不闪（或诊断行给出探不到的原因计数）。
- 联通/电信：打开后看诊断行（候选/已扩/底边差）。

## 0.2.8（2026-12-15）虚拟底栏修：原生栏露出 + 显隐闪烁

### 改了什么

真机反馈：新加的 Compose 宿主原生底栏还在、Dock 一下出现一下消失。核对代码后三处根因：

- **原生栏露出**：虚拟玻璃沿用了「76dp×格数居中胶囊」版式，原生 Compose 底栏
  压不掉 alpha，胶囊两边和底边（导航栏 inset 带）整条露出。改：虚拟玻璃整宽 +
  全高盖满底栏带（替身带下沿延到物理屏底、顶边上探 4dp），格子整宽均分。
- **混合宿主误判**：Muse 等 RN/原生混合宿主的底栏其实是 View，却被 needsVirtual
  直接送进虚拟路径（从不遮罩）。改：虚拟宿主先认真实 View 底栏，认到就走正常接管；
  虚拟运行中语义行持续探不到而真实底栏冒出来时，自动切换接管；虚拟路径每 2 秒
  顺手遮罩带内真实底栏作双保险。
- **显隐闪烁**：语义探测 800ms 一次、连续 2 次探空就收起，滚动/动画/输入法期间
  语义树间歇探空 → Dock 反复出现消失。改：400ms 一探、连续 5 次（约 2 秒）才收起。
- **四家底色二轮补强 + 诊断日志**（0.2.7 的四家修复真机未生效，且日志开关默认关、
  无从定位）：阿里云盘改锚扫描从「底栏父/祖父层」扩到全树；番茄新增撑 pager 本体
  （页根高度会被 pager 量测吃掉）；联通/电信内容根判据放宽（宽 80%、高 25%、容差 32dp）。
  四家都加诊断日志：候选数、已改数、最近底边差、扫描节点数，命中未命中都记。
  设置页日志弹窗新增「复制」按钮，可直接粘贴发送。

### 怎么验证

- Spotify / X / Muse / ChatGPT：原生底栏带整条被玻璃盖住（两边和最底下都不露原生色带）。
- 滚动列表、切 tab、弹出输入法时 Dock 不闪；进二级页 Dock 收起、返回展开。
- Muse：若底栏是 View 形态，应走正常接管（原生栏被遮罩、内容铺底）。

## 0.2.7（2026-12-15）残留问题清仓：四家底色 + 抖音对齐原版

### 改了什么

- LSPosed 模块介绍精简为一句「用液态玻璃 Dock 替换应用的原生底栏」。
- 设置页「检测更新」改为「版本信息」：仓库私有后发行页不可达，
  改为离线弹窗显示版本 / 版本号 / 支持应用数量，不联网、不跳转。
- **阿里云盘底色**：根因是列表子项被 ConstraintLayout 的 bottom 约束钉在
  底栏上沿，容器补高了列表也不进底栏带。新增 `AliyunChrome` 把该子项的
  bottom 锚点改到父容器底边（反射改约束，失败退回负边距）；平台
  `growContentToBottom` 的可补判据纳入 0dp 子项。
- **番茄小说底色**：非赚钱页是 Compose 自绘底色（无 drawable，清扫结构性盲视），
  且 Compose 内部按 navigationBars insets 留底部 padding。`FanqieChrome` 重写：
  给 content 装 insets 监听归零导航栏下 inset（短剧页除外），页根改多根管理
  （切页重找、padding 无条件归零），不再只认第一个页根。
- **联通 / 电信底色「去掉又恢复」**：铺底的顶部锚点校验被首页轮播误触发
  （每轮还原 + 三振黑名单 15 秒）。新增 `growAnchorExempt` 能力位豁免这两家；
  平台 `reapplyContentPull` 补齐 padding 与补高高度的重写；
  `pullTargetsAlive` 改逐项剔除离树条目（不再全有全无整表还原）；
  两家各加布局监听，宿主重设布局的同一帧把铺底写回去。
- **抖音对齐 LiquidTab 原版**：
  - 视频采样移植 SurfaceControl 层捕获通道（`DouyinSampler`，探针轮转 +
    holder 回调重置 + PixelCopy/TextureView 降级），解决「有的画面获取不到」；
  - 不再整页关背景：首页各频道（商城 / 团购 / 直播 / 精选 / 经验）恢复采样，
    只有商城页停视频采样（照原版 `blocksBackdropSampling`）；
  - 显隐改帧级：preDraw 泵每帧复核原生行挂载/尺寸/祖先可见性并复压 chrome，
    不再 200ms 轮询 + 两轮确认，进出直播间不再慢半拍；
  - 新增收起动画（原版场景动画参数：缩到 1/3 宽、0.72 高、下沉、300ms，
    展开 overshoot + settle），翻视频时收成紧凑态、停稳展开。
- README 重写：结构收紧，补工作原理与日志反馈说明，构建/发版描述与 CI 现状对齐。
- **新增 7 家 Compose 宿主（共 25 家）**：Spotify / X / GitHub / Threads /
  Google Play / ChatGPT / Muse。虚拟底栏照 LiquidTab 的 Compose 模式重做：
  无障碍语义树读每格矩形、文案、选中态（语义反射兜底）；玻璃自绘图标与标签
  （不再把原生底栏像素当背景采样，「盖一层玻璃」作废）；取景上移一个底栏高；
  navigationBars insets 归零让内容铺到玻璃下；点击走无障碍 ACTION_CLICK
  （合成触摸兜底）；显隐看语义底栏行是否还在（二级页/播放页自动收）。
  Spotify 迷你播放器条在底栏上方、X 发帖按钮在带外，玻璃只占底栏带不重叠。
  七家各自独立分类（apps/spotify、apps/x、apps/github、apps/threads、
  apps/googleplay、apps/chatgpt、apps/muse），作用域/manifest/README 全同步。

### 怎么验证

- 阿里云盘：文件列表滚到底，底栏带内应透出文件行而非纯色。
- 番茄小说：书城 / 书架 / 赚钱 / 消息 / 我的逐页看底栏带，短剧页视频控件不贴底。
- 联通 / 电信：切 tab 多次 + 静置 20 秒，底色不再回闪。
- 抖音：首页各频道玻璃里有真实画面；直播预览与视频同层无分层；
  翻视频时 Dock 收成紧凑态、停稳展开；进直播间 Dock 立刻收起、返回立刻展开。
- Spotify / X：玻璃里是自绘图标+标签（非原生糊影），选中态跟随宿主切页；
  Spotify 迷你播放器条不被玻璃盖住；X 发帖按钮可点；进二级页 Dock 收起。
- GitHub / Threads / Google Play / ChatGPT / Muse：底栏换成玻璃 Dock，
  点击切页正常；没有底栏的页面（对话页等）Dock 不出现。
- 设置页「版本信息」显示 0.2.7 / 207 / 25 个；LSPosed 里模块介绍为一句话。

## 0.2.6（2026-12-15）分类收尾补丁：最后三处尾巴搬完

### 改了什么

- `TiebaPublish`（贴吧发布键实验开关 hook）从平台层搬进 `apps/tieba/`，
  入口改走 `installOwnHooks` 分派（`ownHooks` 能力位删除）。
- 设置同步不再直引微信 / QQ 控制器：改走 `applySettings` 分派，
  `Hosts.isWechat` / `isQq` 身份判断删除。
- `Glass.HOST` 微信包名常量删除，WxEntry 改用注册表常量 `Hosts.WX`。
- 至此平台层对各家的引用只剩注册表门面（`Hosts` 常量取自各家 Assets）
  与微信 / QQ 的专用入口壳；全仓审计：包名分支 0、宿主专属方法名 0、
  直引各家 Dock/Chrome 类 0。
- 行为不变：方法体逐字搬运，调用节拍与门控未动。

### 怎么验证

- 全部 Java 源码本地 `javac` 编译通过；搬家方法体与搬家前逐字对比一致
  （仅参数改名）。
- 真机重点：贴吧发布键在右上角、微信/QQ 改设置立刻生效。

## 0.2.5（2026-12-15）图标表搬家收尾：平台层按包名分支 39 → 0

### 改了什么

- `HostIcons` / `NativeAssets` 里最后 39 处按包名的分支全部搬进各家 `Assets`，
  「按 App 分目录」重构到此收尾：平台层现在不认识任何 App 的名字。
  - 自绘图标顺序表（17 家的显式档 + 兜底表）→ `Assets.iconKinds(count)` / `iconKindTable()`，
    平台层只剩「显式档直接取、对不上按比例映射」的通用算法。
  - 内建原生图标资源（8 家的线框/实心 `R.drawable` 数组）与格子数映射（槽位表）
    → `Assets.nativeIconLine()` / `nativeIconFill()` / `nativeIconSlots(count)`，
    平台层只剩渲染、缓存与官方包资源加载。
  - 文字特例 8 处（闲鱼 5、小红书 2、微信 1）改成 8 个能力位
    （`shopIconIsCart`、`cityIconIsPin` 等），仍在通用语义链的原位置判，
    顺序与搬家前一致。
- 形状编号抽成独立的 `IconKind`（编号只增不改，位图缓存按编号下标）。
- 一处刻意的行为收紧：越界下标（`index >= count` 或负数）旧实现显式档直接
  `arr[index]` 会抛异常；现在返回 -1 并落到文字/下标兜底。调用方从不传越界下标，
  正常路径不受影响。
- 陌陌仍没有图标顺序表（保持搬家前的 -1 行为，靠文字语义与下标兜底）：
  补表需要真机抓它的真实标签与顺序，单独做。
- CI 发版说明改从本文件抽（以前从 README 抽，更新日志搬走后 0.2.4 的 Release 说明是空的）；
  升版提交推上 main 后，若该版本还没有 Release，CI 会自动发版，不用再手动打 tag。
- 等价性检查工具留在 `tools/`：`check_icon_equivalence.py`（表级全空间对比）与
  `EquivalenceDump.java`（运行时枚举），以后改图标表先跑一遍。
- 平台层最后一批宿主专属实现也搬回各家（发版前审计补的）：闲鱼的外壳像素压制与
  直发点击（`XianyuChrome`）、YouTube 的评论弹层判据与 Shorts 保留判据
  （`YoutubeChrome`，弹层扫描节拍状态改按 Activity 记账）、拼多多的领券页冻结 /
  让位 / 内容确认 / 大促页 / 每帧清扫等 6 处身份判断改走 Adapter 分派，
  `HostPolicy.isPdd()` 身份位删除；腾讯先锋的让位同样走分派。平台层不再直引
  任何一家的 Dock/Chrome 类，方法体逐字搬运、调用节拍与门控不变。
- 删三处死代码：`hostShowsDockLegacy`（0.1.51 起无调用方的回退参考，git 历史即参考）、
  番茄启动落位整段（0.1.72 已按用户要求停用，`autoLandIndex` 一并删，
  0.2.4 对它的「修复」实际落在死代码上、从未生效）、拼多多三个无引用的死常量。
  三处删除均无行为变化。

### 怎么验证

- 表级枚举（包名 × 格子数 0–7 × 下标 × 100+ 标签语料）与运行时枚举
  （127,009 行）双重对比：与 0.2.4 零真实差异；唯一差异是旧代码会崩溃的
  越界下标现在安全兜底（见上）。
- 全部 Java 源码本地 `javac` 编译通过；Kotlin 侧不引用本次改动的接口。
- 分类审计复跑：平台层包名分支 0、宿主专属方法名 0、直引各家类 0；
  18 家 scope / Manifest / 注册表三处一致。
- 真机验证仍待做：18 家逐家看图标形状与选中态与 0.2.4 一致（预期无任何可见变化）。

## 0.2.4（2026-12-14）修 0.2.3 自查里发现的一处行为不等价

只改一行逻辑，其余不动：

- 番茄启动落位。0.2.3 把它收进 `autoLandIndex` 时，兜底下标被我写成了 **1**，
  而原来「文字读不到时按五格布局兜底」是 **3**（书城 / 短剧 / 赚钱 / **书架** / 我的）。
  也就是说：一旦读不到 tab 文字，0.2.3 会落到第 2 格而不是书架。
  现在 `FanqieAdapter#autoLandIndex()` 返回 3，`maybeFanqieLanding` 也恢复成
  「先按文字找 → 找不到且五格才用 autoLandIndex」，与 0.2.2 完全一致。

另外这一版把 README / NOTICE / REFERENCES 按规范重写了（来源与致谢、许可边界），
补了 `licenses/GPL-3.0.txt`，并清掉了文档里不该出现的本机路径。文档改动不影响 APK 行为。

## 0.2.3（2026-12-14）「按 App 分目录」重构推进：平台层按包名分支清零

用户要求：把上一版留下的未完成项尽量多推进，并且做完自查。

### 进度（结论先行）

| 位置 | 0.2.2 剩余 | 0.2.3 剩余 |
|---|---|---|
| `GlassDockController`（平台主控制器） | 35 处 | **0** |
| `LiquidTabPort`（移植层入口） | 4 处 | **0** |
| `GenericEntry`（LSPosed 入口） | 2 处 | **0** |
| `HostIcons` / `NativeAssets`（图标 / 资产表） | 39 处 | 39 处（下一轮） |

也就是说：**行为分支已经全部收进各家的 `HostAdapter` 能力位，平台层不再认识任何一家是谁**。
剩下的是两张「包名 → 图标/资产对象」的查表，属于数据而不是分支逻辑，下一轮搬进
`apps/<app>/<App>Assets` 里收尾。

### 本轮新收的能力位（15 个，都只落在各自 Adapter）

`tapRealCellOnly`（闲鱼/番茄：只点真实控件一次）·
`looseGrow`（番茄：铺底判据放宽 + 顶部锚点位移放行）·
`keepsIconFill` / `brandAccentFirst`（贴吧：实心态保留紫、强调色直接用品牌紫）·
`popupSlot`（小红书 / YouTube / 闲鱼 / 拼多多：中间那颗是弹出型）·
`slowPushConfirm`（YouTube：返回键一闪而过要多验一轮）·
`contentSwapCollapses`（YouTube：频道页 / 别人主页压住 Dock）·
`selectionSelfDrawn`（闲鱼/番茄：`isSelected` 读不出来也不能放弃补点）·
`leftSheetHides`（小红书：左上角抽屉）·
`hasDramaPage` / `autoLandIndex`（番茄：短剧页不让位、启动落到书架）·
`directTapCell` / `shellChromeAlpha` / `keepsPlusName`（闲鱼）·
`separateBandPath`（腾讯先锋：底栏带走自己的流程）·
`keepsBarPadding`（淘宝 / 拼多多 / 闲鱼 / YouTube）·
`layoutSensitive`（拼多多：不走回收占位 / 扫底栏带）·
`ownHooks`（贴吧：自己的发布键 hook）·
`liquidTabPort`（抖音：把胶囊高度喂给移植层控制器）

### 顺手清掉的三处死代码（都不改行为）

1. `adjustTaobaoCart` / `restoreTaobaoCart` + 两个静态表（3.9KB）：0.1.76 起调用点已经注释掉，
   结算栏只由移植层写；`teardown` 里还留着一次 `restoreTaobaoCart()` 调用 —— 函数定义一删就是
   编译错误，本轮把这处调用也一起去掉。
2. 二级页文字判据里那条「YouTube 认订阅」：外层已经排除了 YouTube，永远进不去。
3. 两个 legacy 流程里的「YouTube 不动」：YT 的 `legacyLayout` 是 false，根本到不了那里。

### 自查（编译前手动过的）

- 全量扫 `apps/**` 有没有重复方法定义 → 抓到 1 处：`XianyuAdapter` 里
  `centerPlusAlways()` 被我新加了一条、跟原来的 `XianyuPages.centerPlusAlways()` 冲突。
  已改成把值写回 `XianyuPages`（true），Adapter 只留一条转发。
- 删死代码后全量搜引用：`restoreTaobaoCart` 只剩 teardown 那一处，已处理；`TAOBAO_CART_*` 无引用。
- 括号平衡：`GlassDockController` 的 `(` 比 `)` 多 1，这是**改之前就有的**（在一段注释/字符串里），
  和本轮改动无关（对 HEAD 版本比过，数值一样）。
- 所有新能力位都在 `Hosts` 里有同签名包装，`Hosts.XXX(pkg)` 全量可解析。

### 核对
断言：`versionCode 203 / versionName 0.2.3`、签名与前几版同一把、包内含新逻辑。
没有真机，实际观感要装机看。

## 0.2.2（2026-12-14）抖音黑屏 + 让位自抵消 + 五家底色

用户 3 条：①按上一版的代码分类查未完成项并继续；②番茄 / 腾讯先锋 / 联通 / 电信 /
阿里云盘底色；③抖音黑屏（有声音、几个界面全黑），要和 LiquidTab 一模一样。

### ① 抖音黑屏 —— 根因在**调用侧**，不在移植的那三份文件

`DouyinPageController` / `DouyinControlMarginGuard` / `DouyinFeedCornerMasks` 三份
跟 `big-dictator/LiquidTab` 逐字节 `diff` 一致（本轮又核了一遍，没漂）。

问题出在 `DouyinBridge.apply` 把**外层容器**（`MainBottomTabContainer`）交给了
`suppressNativeBottomChrome`。上游传给这个函数的是它自己 `findNavigation` 找出来的
**五格行**（`resourceEntryName == "root_view"`、5 个可点子 View、宽 ≥ 90% 根宽），
它的祖先链只有两层 chrome。我们传外层容器，同一个函数往上走两层就已经到「装整页」的
那层了 —— 里面宽 ≥ 80% 底栏、高 ≥ 80% 底栏的兄弟正是整块内容区，`alpha = 0f` 一压：
**声音照放、界面全黑**，跟用户描述完全对上。

- 新增 `findNavigationRow()`：照上游判据先找 `root_view`，找不到用纯结构兜底
  （5 个可点子 View + 宽 ≥ 90% 底栏宽）；**都找不到就一个 alpha 都不碰**。
- `suppressNativeBottomChrome` 加一道硬闸：**页面级（高 > 4× 底栏高）的层永远不压 alpha**。
  上层结构再怎么变，也不会再出现「整页黑」。
- 清除线口径 0.2.1 已经是胶囊高度（= 上游 `glassHostHeightPx`），本轮未动。

### ② 五家底色 —— 让位被自己每轮还原掉

日志（`aurora-log-1214-1033.txt`，阿里云盘 10:25:49~10:25:52）是决定性证据：

```
10:25:49 内容铺到底栏下面（负底边距 163px，第 2 层）
10:25:49 内容让位已生效
10:25:50 内容铺到底栏下面（负底边距 163px，第 2 层）   ← 又铺一次
10:25:52 这一页反复重建内容层，暂停铺底 8 秒（避免页面闪）
```

`takeOverBand` 每轮先 `restoreLayoutPulls(h)` 再让位：**一还原就把刚铺的
bottomMargin + contentPulled 一起清掉**，于是「铺 → 还原 → 再铺」自激三轮，
触发 8 秒冷却 —— 底栏那一带又只剩宿主底色。从 0.1.30 报到现在的「改不掉」，
一半是它。

- 允许让位的宿主（`noContentPull == false`）**不再每轮还原**；只有「只做透明」的宿主才还原。
- 跨轮保留的前提是「盯住的那几层还在树上」：新增 `pullTargetsAlive()`，
  宿主换页把内容层换掉时清掉旧边距重新找，不会把边距挂在已离树的 View 上。
- 五家新增能力位 `HostAdapter#bandFill`（番茄 / 腾讯先锋 / 联通 / 电信 / 阿里云盘）：
  它们的底栏是自绘 / Compose / 整屏 ConstraintLayout，**没有背景可摘**；内容容器高度
  又是宿主写死的「屏高 − 底栏高」，铺不上时那一带一个像素都没有。打开这一位之后
  平台层调 `growContentToBottom(h)` 把这个死高度**按几何补回屏底**
  （只改 `LayoutParams.height`，原值记进 `growSaved`，换页 / 拆 Dock 原样还原，
  改完 140ms 校验顶部锚点有没有被挤走）。

### ③ 上一版留下的未完成项（按分类过了一遍）

- 平台层还有 **35 处按宿主的 `Hosts.XX` 分支**（闲鱼 14 / 番茄 10 / YouTube 8 / 贴吧 3），
  全是点击派发、翻页兜底、页面判据这类**有状态**的逻辑，需要逐条设计能力位 ——
  这部分本轮没动（改了没有真机验证就是回归风险），下一轮继续。
- 快手没有 `applyChrome` 是**正确的**：0.1.155 的旧分派表里也没有 KS，它本来就不吃页面规则，
  不是 0.2.1 说的「漏派」。这条核对结论记在这里，免得下次又被当成 bug 改一遍。

### 核对
本地 JDK 的系统 `java.security` 悬空（`/etc/java-17-openjdk` 不存在），`gradle` 起不来，
所以本轮编译与出包走 GitHub Actions（CI 环境 JDK 21 + Gradle 9.7.1）。
断言：`versionCode 202 / versionName 0.2.2`、签名与前几版同一把、包内含新逻辑。
没有真机，黑屏 / 底色 / 闪烁的实际观感要装机看。

## 0.2.1（2026-12-14）重构收尾 + 五家底色 + 抖音对齐原版

用户 3 条：①按上一版（0.2.0）的代码分类查未完成项并继续；②番茄 / 腾讯先锋 / 联通 /
电信 / 阿里云盘底色；③抖音黑屏，且要和 LiquidTab 一模一样。

### ① 0.2.0「按 App 分目录」没收尾的地方（已补）

1. **页面规则是按「日志短名」分派的**，两处直接错：
   联通短名是 `LT`、switch 里写的是 `UNICOM`（那条永远进不去）；
   快手 `KS` 根本没写进 switch（掉到 default）。现在改成每家自己实现
   `HostAdapter#applyChrome`，平台层只问一句，不再认识任何一家的短名 / 类名。
   同时给 9 家（小红书 / 贴吧 / 阿里云盘 / 联通 / 电信 / 陌陌 / 京东 / 得物 / 腾讯先锋）
   显式接上通用页面规则 —— 它们的 `hasLiquidTabRules` 是 false，走默认实现会漏掉（会回归）。
2. **平台层还留着 38 处 `Hosts.XX.equals(pkg)`**（「平台层去掉所有按包名分支」没做完）。
   这一版把 6 处纯开关型的收成能力位：`frameEnforce` / `skipStructuralChrome` /
   `plusSquareGlyph` / `fourTabsWithoutPlus` / `dumpsBand`。**还剩 32 处**（闲鱼 14、
   番茄 10、YouTube 7、小红书 2、贴吧 2、淘宝 1、腾讯先锋 1、抖音 1），
   全是点击派发 / 翻页兜底 / 页面判据这类有状态的逻辑，需要逐条设计能力位，下一轮继续。
3. 注释里还写着 `hosts/<app>/<App>Profile.java`（旧路径旧类名），全改成 `apps/<app>/<App>Adapter.java`。

### ② 五家底色

这五家从 0.1.73 起就被一刀切成「页面零改动（noContentPull=true）」，只能靠摘背景去底色；
可它们的底栏是自绘 / Compose / 整屏 ConstraintLayout 画的，**没有背景可摘** —— 所以
从 0.1.30 报到现在的「底色一直没去掉」一直在原地打转。

现在改成和已经修好的小红书 / 闲鱼 / 贴吧 / 淘宝同一条路：**给内容让位**，
玻璃背后有真像素。

- 番茄 / 腾讯先锋 / 阿里云盘 / 联通 / 电信：`noContentPull` 改 false（只动这五家）。
- **关键一步**：0.1.73 撤掉让位之后，`takeOverBand` 的通用分支只剩「把改过的布局还回去」，
  挂着 `noContentPull=false` 也走不到铺底那一行（那四个宿主的 `legacyLayout` 都是 false）。
  所以这一版把让位接回通用分支（只对 `noContentPull=false` 的宿主）：
  底栏尺寸 / 位置 / 点击一个字节不动，只给内容一个负 bottomMargin，再加一次 bleedContent
  （两秒节流）和 navStripPerPage。
- 阿里云盘另加一条：它的窗口比屏幕短 85px（底栏底 2687 / 屏 2772），那一截里宿主
  **一个像素都不画**，摘谁都没用。现在把 content 的「导航栏下内边距」归零
  （`HostAdapter#zeroNavInset`，只有它开），宿主自己把内容铺到屏底。
  这条以前在 `GenericChrome` 里写好了但没接上 —— 也是 0.2.0 留下的半截活。

### ③ 抖音

1. **黑屏的闸**：用户从 0.1.52 起就要求「抖音只替换 dock，别的全交官方」，但我们的
   清扫一直在动它的页面树（日志里「底栏底色摘掉 MultiSegmentMaskView」「压掉
   FlareUIHostView」「底栏伴生层压掉 FpsControlFrameLayout」都在视频区那一带）。
   新增 `HostAdapter#onlyOwnBar`（只有抖音开），闸放在两个清扫总入口
   （`maskBgOnly` / `maskOnce`）：目标不在底栏子树里就直接返回，页面一个节点都不碰。
2. **清除线口径对回上游**：上游传的是 `glassHostHeightPx` = **胶囊自己的高度**；
   我们 0.1.77 折算成「窗口底 − 玻璃上沿」，那个数里含着底部留白 + 系统导航栏
   （日志里 299px，胶囊实际 208px），控件被多抬了近 100px。
   现在 `DouyinBridge` 直接收胶囊高度，和上游一个语义。
3. 抓不到视频帧（日志「抓视频画面失败 code=1」）时不再把那张发暗的整屏图喂给玻璃 ——
   一有视频层但没有可用帧，就只用玻璃材质（`Backdrop#videoOnlyWithoutFrame`）。

### 核对

本地 Gradle 9.7.1 + JDK17 + SDK 37 从零 `assembleRelease` 通过（1m44s）；
aapt2 验 `com.aurora.dock / 201 / 0.2.1`；apksigner 验签名 34d880…E37D（同一把，可覆盖）；
包内 `META-INF/xposed/module.prop` = 0.2.1/201、`scope.list` 18 家齐。
没有真机，让位 / 归零的实际观感要装机看。

## 0.2.0（2026-12-13）代码按 App 分目录 + 回归修复

结构：`apps/<app>/{Assets,Pages,Sweep,Adapter}.java`，平台层只问 `HostAdapter`，
`HostPolicies` 不再自己存表（拼多多的脾气搬进 `apps/pdd/PddPolicy.java`），
`HostChrome` 只按包名分派一行。

核对方式：把 0.1.155 的 `Hosts.java` 单独编译成对照程序，逐家逐项比 44 个开关，
差异清零后才收工。修掉的回归：

- 阿里云盘 / 番茄 / 联通 / 电信：`zeroBarHeight` 与 `noContentPull` 被写反（底色去不掉的根）；
- 腾讯先锋：多开 `stripGuard`（0.1.155 没有，会把自绘底栏刷回来）；
- 十家丢了 `accent`（长按高亮退默认色）；淘宝丢了 `selfDrawn`；YouTube 丢了 `hasLiquidTabRules`；
- `xposedscope` 漏了 `com.immomo.momo`。

陌陌（9.23.7）接入；联通 / 电信日志走 `DockPrefs.moduleLogEnabled()`（跨进程读模块设置）。

验证：本地 Gradle 9.6.1 从零构建通过；aapt2 验 `com.aurora.dock / 200 / 0.2.0`；
apksigner 验签名同一把；包内 18 家 adapter 类逐个确认在 dex 里；scope.list / module.prop 解包核对。

## 历史

## 本轮（0.1.58）改了什么

用户 7 条 + 一份日志（`aurora-log-1212-0404`）。微信 / QQ、玻璃参数、图标、圆角、模糊、
设置页、作用域清单、其它宿主一行没动。

1. **底栏底色（番茄 / 闲鱼 / 拼多多 / 阿里云盘 / 抖音消息页）—— 换打法了。**
   日志把根因说清楚了：我们确实摘过（`底栏底色摘掉 … View 1280x143`），但**宿主过一两秒
   就把那一层重新 new 一个**（新实例不在 `SelfMask` 的登记表里），而清扫是 600ms / 1.8s
   一轮，永远慢半拍 —— 所以「摘了又回来」。
   新增 `SelfMask.stripGuard()`，挂在已有的 onPreDraw 上，**每个绘制帧**按几何认一遍：
   整宽（>= 屏宽 85%）+ 很薄（<= 底栏高 1.4 倍）+ 落在底栏这一带 + 叶子层（无子 View，
   或空容器）+ 自带背景 / 前景 → 当场摘掉并登记。新实例第一帧就被摘，不再有「回来」。
   只摘背景 drawable，不动 alpha、不动子 View、不改布局；视频 / 列表 / 滚动 / 输入 / ImageView
   一律跳过；只沿「压到底栏这一带」的分支往下走，每帧只碰几十个节点。
   覆盖名单 `Hosts.stripGuard()`：番茄 / 闲鱼 / 拼多多 / 阿里云盘 / 快手 / 抖音（抖音只在她
   点名的「消息」那一格跑，首页 / 朋友是视频流，一个节点都不碰）。
2. **拼多多三个 tab 的底色**：`minimalSweep` 那条「底栏以外一个层都不碰」把叶子层也挡住了。
   现在补了一刀 `killBandLeaves`（只碰叶子：没有子 View、整宽、很薄、自己带 ColorDrawable，
   不重排页面 —— 「一直闪」是改布局造成的，不是这一刀）。领券页仍整页冻结，一次都不碰。
3. **多多视频点进去就收起 Dock**（用户第 3 条）：0.1.57 把它从 `hidesInVideo` 拿掉了，
   现在放回来，`videoTabIndex(PDD) = 1`（名字读得到时仍以「多多视频」为准）。
   恢复走的就是「回到别的 tab → 不在视频格 → 显示」，和用户说的一致。
4. **快手右边那颗＋太大**：按钮（那颗圆）尺寸按原生底栏等高算，没动；大的是里面那道笔画。
   加号从 0.46 倍直径 / 0.115 粗收到 0.34 / 0.095，圆和位置一个像素没动
   （抖音走的是相机图标那条分支，完全不受影响）。
5. **抖音消息页底色**：抖音整体仍按 0.1.52 那条「只替换 dock、其它交官方」执行
   （`maskBandLayers` / `purgeBandCompanions` 对它仍然整段跳过），只有新的逐帧守卫在她
   点名的「消息」那一格生效。

## 本轮没有动的地方（用户第 7 条）

微信 / QQ 的全部逻辑、玻璃参数、图标、圆角、模糊、折射、设置页、作用域清单（14 家）、
其它宿主（YouTube / 小红书 / 淘宝 / 得物 / 贴吧 / IG / 腾讯先锋）一行没改。

## 历史版本
**0.1.57（versionCode 57）**，包名 `com.aurora.dock`，签名 34D880…E37D（同一把，可直接覆盖安装）。

## 历史（0.1.57）改了什么

用户 7 条 + 一份日志（`aurora-log-1212-0333`）。玻璃参数、图标、圆角、设置页、其它宿主一行没动。

1. **闲鱼 / 番茄切 tab 还是没反应**（第五次报）——这次找到真根因了：
   `unzeroForTap` 里算还原高度是 `barOrigLpHeight != MIN ? barOrigLpHeight : barOrigH`，
   而这两家宿主给底栏写的 `LayoutParams.height` 是 MATCH_PARENT(-1)，归零那一刻记进去的就是 -1，
   于是 `want <= 0` → **直接 return false**。调用方 `tapTabRobust` 见 `ok == false` 也直接 return
   —— 这一下点击就凭空消失了：不还原高度、格子量出来 0、触摸落到视图外、日志一个字都没有。
   现在：高度依次退回「归零前真实高度」「当前高度」；还原失败也不再吞掉这一下，
   走 `tapNoLayout`（格子 performClick + 直接翻 ViewPager2）；三条路都试过还没切过去，
   第三轮也走 `pagerJump`。每次点格子都会打一行日志（还原成功/失败 + 当前高度）。
2. **番茄短剧页不下沉**：短剧是一整屏竖版视频，那一页不再跑铺底/让位/负边距，
   之前铺过的全部还回去，只保留「底栏归零」；离开短剧页自动恢复原流程。
   判据：选中格名字含「短剧」，读不到名字就看整屏视频表面。
3. **拼多多底色**：0.1.56 是全局只铺一次，换页之后宿主重建内容层就再没人管了。
   现在按「这一页的内容容器实例」记账：换页铺一次，同一页一个像素不动（1.2 秒内不重复）。
4. **多多视频 Dock 一直收着**：拼多多的原生底栏被压得只剩玻璃，Dock 一收就没有任何出口。
   这一家退出「视频格自动收起」，淘宝照旧。
5. **抖音 / 拼多多 / 阿里云盘的导航栏那一条**：新增 `navStripPerPage` ——
   只处理「底栏底边 → 屏底」这一小条（<=140dp）：把完全落在这条里的整宽层摘掉背景（可还原），
   每页打一次这一条的层级（类名/尺寸/背景类型），并把内容按页补铺一次。
   抖音 / 拼多多那条「导航栏透明」的轻量路径补上 `LAYOUT_STABLE | LAYOUT_HIDE_NAVIGATION`
   （只设一次，记原值，收起时还回去）——以前光设颜色、窗口没允许画到系统栏下面，所以永远透不过去。
6. **小红书「我」点左上角菜单 Dock 不收**：左侧抽屉判据用的是底栏实时矩形，可小红书底栏被归零了，
   矩形贴在屏幕最上面，「有没有盖住底栏」永远判不成立。现在用归零前记下的底边还原出原矩形再判。

## 历史版本
**0.1.56（versionCode 56）**，包名 `com.aurora.dock`，签名 34D880…E37D（同一把，可直接覆盖安装）。

## 本轮（0.1.56）改了什么

用户 6 条 + 一份日志（`aurora-log-1212-0307`）。玻璃参数、图标、圆角、模糊、折射、设置页、显隐判据一行没动。

1. **闲鱼 / 番茄切 tab 没反应**（第四次报）：日志里闲鱼底栏是 `MainNavigateTabIndicator`（自绘），
   装页面的却是 `MainNavigateTabViewPager`（ViewPager2）。触摸派给底栏容器后宿主有时不接手，
   页面一个都不动。现在两条路一起走：① `tapRatio` 分帧派发后补一次 `tab.performClick()`；
   ② 第一下没切成，第二下直接找分页容器 `setCurrentItem`（`pagerJump`，反射调用，
   中间那颗「卖闲置 / 发布」不参与翻页，右侧格子下标自动减一）。找不到分页容器就退回拍底栏坐标。
2. **小红书顶部小控件**：0.1.55 那条 `fullScreenTop` 排他判据删掉了 —— 它没生效
   （`getSystemWindowInsetTop` 在 edge-to-edge 宿主上常常返回 0，而那个容器的 top 是状态栏高度，
   条件永远不成立），副作用是把该铺的一处漏掉，所以「顶部没变好、底色倒回来了」。
   现在换成**改完校验**：照常补高度（底色保持 0.1.54 的状态），补完 140ms 后比一次顶部锚点位置，
   真被挤走了就还原高度、把这个容器拉进 `growTopBad` 永久跳过。
3. **拼多多**：0.1.52 为了不闪把整条让位关掉了，底色就回来了。现在改成**只铺一次**
   （`pddPulledOnce`）：铺成之后宿主写回也不再改 —— 反复改布局才是「一直闪」的来源。
   另外退出 `applyNavBar` 的跳过名单，只做导航栏透明（见第 5 条）。
4. **阿里云盘那一小条**：它底栏没贴到物理屏底（日志 2687 / 屏 2772，差 85px），
   那一截没有任何页面像素，内容铺到屏底也没用。现在 `pullStripUnder` 支持「底栏已被归零」
   （用 `barZeroBottom` 还原底栏原矩形），对这条带只补一次（`stripPulled`）。
5. **抖音 / 拼多多导航栏**：`applyNavBarLight` —— 只做三件不改布局的事（导航栏色透明、
   分隔线透明、关掉系统对比度保护）+ 补 `FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS`，
   **完全不碰 systemUiVisibility**。页面不下沉、不重排。

## 本轮（0.1.55）改了什么

用户 5 条 + 一份日志（`aurora-log-1212-0228`）。玻璃参数、图标、圆角、模糊、折射一行没动。

1. **闲鱼 / 番茄点 tab 没反应**（连报三版）：日志里这两家底栏都是自绘的
   （闲鱼 `MainNavigateTabIndicator`），格子那层不接点击，真正处理触摸的是底栏容器。
   以前第一下把 DOWN/UP 派给「格子」，而且 `tapRatio` 把 DOWN 和 UP 放在同一帧里发 ——
   自绘底栏按真实帧算位移，直接当无效触摸丢掉，不报错也不切页。现在：
   `tapRatio` 改成真的分帧（DOWN → 70ms → UP，时间戳取真实时间）；
   这四家第一下直接按等分坐标派给底栏容器；选中态读不出来（cur=-1，自绘底栏常态）
   也继续补点，不再第一下没中就彻底放弃。
2. **阿里云盘底色**：两处。① `growContentToBottom` 的「短了一截」判据以前只按底栏高算，
   可阿里云盘底栏下面还有 85px 系统导航栏 —— 永远差一点点，于是**一次都没铺过**；
   现在把 `rootWindowInsets` 的真实导航栏高度算进去。② 新增 `muteBarWrappers()`：
   底栏外面那层「整宽 + 只有底栏高 + 里面只装底栏」的纯包装容器，底色画在它身上，
   摘背景会被宿主每帧写回来（看着闪），改成压 alpha（宿主管不到），拆 Dock 时还原。
3. **小红书首页顶部那排小控件挤到最上面**：根因是 0.1.54 放宽的
   「MATCH_PARENT 容器也补显式高度」—— 小红书首页那个从 top≈0 开始、height=-1 的整页容器
   被写成死高度，它内部按父高算位置的顶部小控件就全往上挤了。现在这种「贴屏顶 + 几乎整屏」
   的 -1 容器不再改高度（只对小红书收紧，其它宿主不动）。顺带去掉
   `relaxScrollInsets` 里的 `setClipChildren(false)`：放开它等于允许列表把子项画到边界外，
   滚起来会盖到顶部那排控件上（0.1.45 修过祖先层，这一处漏了）。
4. **拼多多**：按用户给的 PddLG 源码（`lengroo/pdd-LiquidGlass`）核了一遍做法 ——
   认主界面按类名、不动窗口与页面、皮肤重绘时重剥背景。0.1.54 已经是这条路线，本轮未改。

## 本轮（0.1.54）改了什么

用户 7 条。核心思路这一轮换了：**不该碰的地方一个字节都不碰**，能靠我们自己的渲染解决的
不往宿主布局里伸手。

1. **拼多多（按 PddLG）**：`applyNavBar` 对它直接 return —— 窗口 / insets / 系统栏一律不动
   （PddLG 的 README：不动窗口与页面）。页面一个节点不碰（`minimalSweep` 早就在），
   底栏之外的清扫一股都不跑；`SelfMask.clearBackground` 改成「已经干净就直接返回」，
   以前每 200ms 无条件 `setBackground(null)` 会 `invalidate + requestLayout`，
   等于一直把宿主那一支标脏重绘 —— 「点我领券一直闪」有很大一部分是它。
2. **抖音（只替换底栏）**：`coversBarHides` 对抖音返回 false（内容本来就铺满全屏，
   几何判据每页都成立）；`maskBandLayers` 整趟跳过（以前会压底栏同一条的兄弟层）；
   `applyNavBar` 跳过（不改系统栏 / 窗口 flag）。现在它只做三件事：认底栏、把底栏自己
   弄透明、把玻璃画上去。
3. **贴吧系统导航栏**：0.1.52 为了「偶尔隐藏状态栏」整段跳过 flag，结果导航栏虽然颜色透明、
   窗口却没有「画在系统栏下面」，系统仍按窗口底色填那一条。现在恢复
   `LAYOUT_STABLE | LAYOUT_HIDE_NAVIGATION`（只 OR、不清位，状态栏 flag 原样保留）。
4. **闲鱼 / 番茄点 tab 没反应**：根因是底栏高度被归零之后格子的宽高一直是 0，
   触摸按「格子中心点」派发，直接落在视图外面。新增 `forceLayoutBar()`：
   点之前**同步** `measure` + `layout` 一次，格子在那一瞬间就有真实坐标，
   派发延迟从 100ms 降到 16ms（不再 4×70ms 轮询等宿主重排）。
5. **小红书中间那颗＋**：固定「圆角方块 + 白色加号」，不再跟抓到的图标走
   （以前抓到图标就画成「圆形 + 图标」，看着是个怪圆点）。渲染层新增 `setPlusSquare`。
6. **四家底色（小红书 / 闲鱼 / 番茄 / 阿里云盘）**：`growContentToBottom` 判据放宽两处 ——
   以前要求「差的正好是一个底栏高度」，这四家常常差的是「底栏 + 系统导航栏」，
   于是**一次都没铺过**；另外 `MATCH_PARENT` 的容器以前整条跳过，现在照样补显式高度。
   叠加第 1 条（不再每轮 `setBackground(null)`）与背景采样 4 帧即上移（以前 10 帧）。
7. 其它没动：玻璃参数、圆角、模糊、折射、图标、点击转发、微信 / YouTube 一律没碰。

## 本轮（0.1.53）改了什么

只修版本元数据，功能和 0.1.52 一致。

- 线上包（v0.1.52-build.105）拆开核对时发现 `META-INF/xposed/module.prop` 还是
  `version=0.1.51 / versionCode=51` —— 0.1.52 漏同步了，LSPosed 模块页会显示错版本。
  已改成 0.1.53 / 53。
- `build.sh` 加了一段：打包前从 `app/build.gradle.kts` 读出版本写回 `module.prop`，
  以后只改 gradle 一处，不再出现「装的版本和显示的版本不一致」。

### 0.1.52 六条的实现位置（本轮逐条在代码里核过，未改）
1. 拼多多：`Hosts.noContentPull` 含 PDD；`stickyDisplay` / `ignoresBarVisibility` 均改回
   false；`hidesInVideo` / `videoTabIndex` 里去掉 PDD；新增 `clearBarHairlines()`（1~8px
   全宽细线，扫描起点扩到同框父容器）。
2. 闲鱼 / 番茄点击：`unzeroForTap` + `tapAfterLayout`（70ms × 4 按真实尺寸派发，
   量不到退 performClick），rezero 延时 1500ms。
3. 闲鱼「卖」：`Hosts.accent` = `#FFB300`，渲染层 inline 格画圆形色块 + 白色图标。
4. 四家底色：`growContentToBottom()`（内容容器补到屏底）+ `restoreZeroBar` 按原值还原。
5. 抖音：`bandHardClear` / `forceBandClear` / `swapsInContent` 等退出；plus 尺寸 = pill
   （不是 0.86），表面 alpha 与胶囊同为 0.22 / 0.14。
6. 贴吧状态栏：`applyNavBar` 对 TIEBA 直接 return（不再改 systemUiVisibility）；
   `maskBgOnly` 最底层加「bottom ≤ 屏高 12% 一律不碰」的闸，所有清扫路径都过。

## 本轮（0.1.52）改了什么

用户 6 条 + 一份日志（`aurora-log-1211-2159`）。

### 0. 日志先说结论
- 抖音 130 条心跳全是「显示=1 原因=底栏没有尺寸」，同时伴随「1280x2 的纯色 View 被摘掉」——
  那一条 2px 全宽层就是用户说的「很长的细线」来源；
- 闲鱼 / 番茄的底栏是「高度归零」状态（日志里 `原生底栏已从布局里拿掉（高度归零 163px）`），
  点击转发按格子中心派发，高度 0 → 点在视图外，这就是「点 tab 没反应」；
- 拼多多在「内容铺到底栏下面（负底边距 276px）」—— PddLG 明确不做这件事；
- 四家日志里都有 `底栏祖先带底色 DecorView 1280x2772`，说明底栏归零后内容容器没跟着变长。

### 1. 拼多多 —— 完整按 PddLG（第 1 条）
`Hosts.noContentPull` 加入 PDD（不让位、不 bleed）；`stickyDisplay` 取消；
`ignoresBarVisibility` 取消（不再忽略底栏可见性）；`hidesInVideo` / `videoTabIndex` 去掉 PDD；
新增 `clearBarHairlines()` 专摘底栏内部 1~8px 的全宽细线。

### 2. 闲鱼点 tab / 番茄点 tab（第 2、4 条）
`unzeroForTap` 加 requestLayout；新增 `tapAfterLayout()`：按真实尺寸派发，
70ms 一次最多 4 次，量不到退 `performClick`。rezero 延时 900 → 1500ms。

### 3. 闲鱼中间「卖」固定黄（第 2 条）
`inlinePlus` 加 XIANYU；控制器不再改它的名字；渲染层 inline 格有图标时画「圆形色块 + 白色图标」。

### 4. 四家底色（第 3 条）
新增 `growContentToBottom()`：把「屏高 − 底栏高」的固定高度容器补到屏底，
`restoreZeroBar` 里按原值还原；重压间隔 2000 → 800ms。

### 5. 抖音（第 5 条）
退出 `bandHardClear` / `forceBandClear` / `swapsInContent` / `backMeansPushed` / `sheetsHide`；
`purgeBandCompanions` 对抖音不跑；`noContentPull` 分支不再 bleedContent；
plus 尺寸 `pill * 0.86` → `pill`；渲染层 plus 表面色与胶囊统一（0.22 / 0.14）。

### 6. 贴吧状态栏（第 6 条）
`applyNavBar` 对 TIEBA 不改 systemUiVisibility；`maskBgOnly` 最底层加「顶部 12% 不碰」保护。

### 没动的
玻璃参数、微信 / QQ、其余宿主识别与显隐、作用域。

### 已知未验证
本地 assembleRelease 通过（Gradle 9.7.1 / JDK 21 / SDK 37），产物待核验；真机表现仍需确认。

## 本轮（0.1.51）改了什么

用户 6 条（闲鱼点 tab 没反应 / 番茄点 tab 卡 / 抖音相机太大+东西被盖住+逻辑太乱 / 四家底色 /
拼多多领券一直闪 / 别动其它）。核心不是打补丁，是**把显隐逻辑砍掉重做**。

### 0. 一句话：显隐交还原生
用户原话：「逻辑简单一点，就是替换 dock，然后其它的全部还是交于原生的逻辑（比如显隐等等等）」。
这句话是对的 —— 前面十几版一直在加判据，判据之间互相打架，用户看到的
「该收不收 / 不该收乱收 / 收放来回抖」全是这么来的。

`hostShowsDockSimple()` 只留三条原生事实：
1. 上面真的压了另一个 Activity（系统栈是准的）；
2. 原生底栏自己不见了 / 不在原位（宿主藏了它、重建了它、挪走了它）；
3. 底栏那一条被一整页盖住（纯几何 5 点采样，拼多多例外）。

**删掉**：内容区换页指纹、顶部返回键 / 订阅 / 作品的识别、视频格判据、底部弹层、
分享面板、弹层记账、左侧抽屉、窗口失焦、显示保持（holdUntil）、抗抖动锁（flapLock）、
「刚摆出来不许收」（showGuard）。旧实现整段留在 `hostShowsDockLegacy()` 里，不再调用。

### 1. 闲鱼点 tab 没反应（第 1 条）
根因是上一版自己埋的：为了让内容铺到屏底，把闲鱼 / 小红书 / 番茄 / 阿里云盘的
底栏 `LayoutParams.height` 改成了 0 —— 格子跟着量成 0 高，而点击转发是按
「格子现在的中心点」派发触摸的，高度 0 直接落在宿主视图外，一下都点不进去。
- 新增 `unzeroForTap()` / `rezeroAfterTap()`：点之前临时还原真实高度，布局落定（90ms）
  再派发，900ms 后归零。只在用户点格子时发生，不会每帧抖布局。

### 2. 番茄点 tab 卡顿（第 2 条）
`maskBandLayers` 以前每 400ms 一轮，一轮里串着十来趟全树遍历（每趟预算 900 节点）。
- 整条降到 600ms 一轮；
- 最贵的那几趟（sweepBand ×3 / sweepAboveBar / sweepNavStrip / sweepBottomStrip /
  killBandLeaves / killBandHard / nukeBottomStrip / maskBarTwins / wipeBand /
  clearBandBgsUnder / sweepBlurEverywhere）单独分频到 **1.8 秒一轮**（`deep` 标志）。
- `purgeBandCompanions` 从每轮改成隔一轮。

### 3. 抖音（第 3 条）
- **相机图标太大**：按钮直径从「等于胶囊高」收到 0.86 倍并垂直居中；线稿比例 0.72 → 0.56。
- **好多东西被盖起来 / 逻辑太乱**：跟第 0 条同源。以前「底栏被整屏盖住 5/5」判出来了，
  却被抗抖动锁拉回显示（日志里就写着「显示=1 原因=底栏被整屏页面盖住（FrameLayout 5/5）」），
  于是玻璃压在权限页、二级页、菜单上面。锁删掉后，判出来就收。

### 4. 阿里云盘 / 番茄 / 小红书底色（第 4 条）—— 换了做法
以前是「把底栏高度归零，等宿主自己重新布局」。宿主很多是按**父容器**的高度布局的：
父容器还占着那一条，内容照样停在上沿。
- 新增 `barParentOf()` / `zeroBarParent()` / `unzeroBarParent()`：只包着这一条底栏的父容器
  （高度和底栏差不多、孩子 ≤4 个）也一起归零，内容才能真正长到屏底。
- 拆层 / 换节点 / 关闭 Dock 时一起还原。
- 明确没做的事：不再拿「上方一行像素往下拉一条」垫假画面（用户 0.1.45 说过那样太假）。

### 5. 拼多多「点我领券」一直闪（第 5 条）—— 这次不动它了
前面十条路（关整页盖住判据、关底栏隐藏判据、关内容换页、显示优先、只做底栏透明、
不让位、节流改 padding、收紧整屏视频、走选中格、连续 4 轮才认没了）都在治「收放判据」，
可闪的源头是：那一页是 RN(Yoga) 渲染，宿主每帧成批重建实例，我们每 600ms 去它的树里
摘一次 / 压一次，它就要重排重绘一次。
- `Hosts.minimalSweep()` 现在**对拼多多返回 true**：整棵页面树一次都不碰，只摘底栏
  自己的背景、把底栏压透明。

### 6. 没动的
玻璃形状 / 模糊 / 折射 / 圆角 / 尺寸 / 手势；微信 Dock、QQ 整条链路；
淘宝 / 得物 / YouTube / 快手的图标逻辑；作用域 14 个照旧。

## 本轮（0.1.50）改了什么

用户 8 条 + 一份日志（`aurora-log-1210-2105`）。只动点名的地方，玻璃几何 / 模糊 / 折射 / 圆角 / 尺寸一律没碰。

### 0. 日志先把两件事钉死了
- 抖音整份日志里只有「收起（内容区换成了新的一页）→ 显隐在抖，5 秒内保持显示 → 恢复 → 收起 → 6 秒内不再收放」这一串。
  也就是说：**它一进聊天就要收，却被自己的抗抖动锁按住不放**。
- 拼多多那一段的心跳一直是 `显示=0 暂停=1 原因=切到了视频那一格`，说明收放判据本身没在闪；
  闪的是我们每轮「刷回就再摘一次」的动作让 RN 页面重绘。

### 1. 抖音（第 1 条）
- **进聊天不收 / 输入框被玻璃压住**：两个根因，一起修。
  ① `contentPageSwapped`（内容区换页）在视频流宿主上永远误报 —— 抖音每一屏都是新的整屏容器，
     指纹一直在变。`Hosts.isVideoHost` 直接不走这条判据。
  ② **抗抖动锁不许压过硬判据**：`hardHide`（聊天输入框 / 整页盖住底栏 / 侧栏抽屉 / 分享面板）
     现在绕过 `holdUntil` 和 `flapLockUntil`。以前「显隐在抖」一锁 5~6 秒，这期间进聊天就是不收。
  ③ 聊天页快判据（`fastChatLayer`）以前只对微信 / QQ 开，抖音 / 快手现在也走 —— 判据本身要求
     「下半屏 EditText + 长得像聊天输入框」，评论区不会命中。
- **右边相机太大 / 与胶囊不等高**：独立那颗＋的边长改成**等于胶囊高度**（以前取 40~56dp 的一个值，
  和 64dp 的胶囊对不上）；相机线稿再按按钮的 72% 画（加号保持原比例）。
- **消息 / 商城 / 团购 / 精选 / 经验底色**：这几页列表内容到原底栏上沿就结束，剩下的是页面底色。
  抖音 / 快手不再按 `videoPage` 跳过，统一走 `bleedContent`（节流 2 秒）：
  只把滚动容器**自己**的 `paddingBottom` 归零 + `clipToPadding` 关掉，
  不动外框高度、不碰视频表面、不套负边距 —— 内容自己画到底栏下面。
- **首页左上角菜单 / 我页右上角菜单不收**：这两块是半屏侧栏，`barCoveredByFullPage` 本来就认
  （宽 ≥50% 屏、高 ≥70% 屏、不在基线上、真的画东西，5 点里命中 ≥4 点），以前是被上面那把抖动锁
  按住了 —— 第 ② 条修完这两处自然恢复。

### 2. 贴吧中间那颗「＋」不是小卖部（第 2 条）
根因不是图标表：贴吧底栏中间那格是宿主自己画的蓝色圆＋（没有文字、没有 contentDescription），
被判成「发布键」→ 文字被改成「＋」、图标跟着画＋，把「小卖部」顶掉了。
- 新增 `Hosts.noCenterPlusSlot()`（只贴吧）：**永远不认中间发布键**，五格就是五个真 tab。
  它那颗浮动＋由 `centerPlusAlways` 单按几何压掉，跟以前一样。
- 文字走 `fixedLabels`（首页 / 进吧 / 小卖部 / 消息 / 我的），图标走 `HostIcons`（房子 / 列表 / 购物袋 / 气泡 / 人像），
  两边现在同源，不会再对不上。

### 3. 小红书 / 闲鱼 / 番茄 / 阿里云盘底色（第 3 条）—— 换了一条完全不同的路
以前试过的：摘底栏背景、摘外层容器、摘同框兄弟、摘底栏带叶子、压 alpha、内容负边距让位、
放开父容器裁剪、每帧拦截重画 —— 全都只是「在一条没有像素的地方做表面文章」。
- 新增 `Hosts.zeroBarHeight()` + `applyZeroBar()`：把原生底栏的 `LayoutParams.height` **直接改成 0**，
  它不再占布局，宿主当作「这一页没有底栏」重新布局，内容区自己长到屏幕最底。
- 玻璃几何用归零前记下的矩形（`barZeroTop/barZeroBottom`）还原 —— 番茄那种「底栏底边离屏底还有 65px」
  的宿主，玻璃位置不会被带跑。
- 宿主换页会把高度写回去：只在「高度不是 0」时重压，且至少隔 2 秒，避免每帧重排。
- 拆层 / 换节点 / 取消设置时都还原（`restoreZeroBar`）。

### 4. 拼多多「点我领券」还闪（第 4 条）
上一版只是「这一页不扫」，但之前扫过的层还挂在 SelfMask 登记表里，`onPreDraw` 每帧继续压 ——
页面被我们每帧改一次，宿主就跟着重绘一次。
- 新增 `restoreCouponPage()`：进这一页就把我们动过的东西**全部还回去**（背景 / alpha / 边距 / 裁剪 / 高度），
  登记表清空，页面回到 100% 原生；之后这一页一次都不碰（`couponFrozen`）。

### 5. 设置页分类折叠记不住（第 5 条）
折叠状态以前是 `remember { mutableStateOf(...) }`，切 tab / 重开设置就归零。
- `DockPrefs` 新增 `KEY_HOSTS_COLLAPSED` + `collapsedCats()` / `setCollapsedCats()`；
- `SettingsModel` / `SettingsState` 接上 `collapsedCats` 与 `setCatCollapsed()`，改一下就落盘。

### 6. 贴吧两套 tab 图标（第 6 条）
ForbidAd4TieBa 本身不提供图标（它的做法是「不动原生图标」），官方包在国内镜像全部拉不到
（返回的是验证页）。所以按贴吧原生底栏的形状**手绘**一套，网格 / 描边和官方一致：
- 交付 `tieba-icons-svg-0.1.50.zip`：首页 / 进吧 / 小卖部 / 消息 / 我的 × 线框 / 实心 = 10 个 SVG，
  24×24、stroke 1.7、实心带白负形，另附 preview.html 与说明。
- **新增「小卖部」购物袋**（以前只有发布＋，没有这一格）。

### 7. apkstart 真机体验（第 7 条）—— 试过了，这条路在我这边走不通
- 你给的两个项目（RoutineMiku / yuchen0x1）本质都是「下发 Android 模拟器运行时 + adb 装 APK」。
- 我这台机器没有 `/dev/kvm`，CPU 虚拟化扩展也不可用 —— 只能纯软件模拟（TCG），
  Android 起不来，更别说跑抖音 / 微信这种要视频解码、还带反模拟器检测的 App。
- 就算跑起来：LSPosed 需要 root（Magisk/Zygisk），模拟器上装机极折腾；
  ARM-only 的包要靠 native bridge 转译，测出来的表现也不代表你手机。
- 所以这一条改成「日志 + 你的截图」这条路继续走，模块这边尽量把判据写成自解释日志。

### 8. 没动的
微信 / QQ / 淘宝 / 得物 / YouTube / 荣耀系一切的显隐判据；玻璃参数（模糊 / 折射 / 圆角 / 高度 / 留白）；
点击转发；作用域 14 个照旧。

### 已知未验证
没有真机。本轮是本地 `assembleRelease` 通过 + 产物核验（versionCode 50 / 签名 34D880…E37D 与上一版逐字节一致 /
dex 里新代码全在）。底色与显隐的真实表现仍需装上确认，日志里现在会多这几行：
`Dock:原生底栏已从布局里拿掉` / `Dock:拼多多领券页已整页退回原生`。


## 当前版本
**0.1.49（versionCode 49）**，包名 `com.aurora.dock`，签名 34d880…e37d（同一把，可直接覆盖安装）。

## 本轮（0.1.49）改了什么

用户 9 条 + 两条追加（拼多多视频、设置页分类/排序）+ 一份日志（`aurora-log-1210-1649`）。

### 1. 抖音 dock 顺序（第 6 条）
日志里 `Dock:图标 5 格` —— 说明中间那颗发布键**没被认出来**，五格全画了出来；
兜底表是按四格写的，于是第 4 格（消息）拿到了「我」，就是用户说的「消息显示的是我」。
- 抖音 / 快手：中间那格只要不是明确的 tab 词，一律按发布键拆出去（不再只认「空格 / 拍摄」）。
- 抖音 / 快手 / 贴吧：顺序**写死**（`Hosts.fixedLabels`），不再靠读出来的文字兜底。
- 抖音右边那颗独立按钮 = 纯相机线稿、无文字（`setPlusCamera` 已接通）。

### 2. 贴吧（第 1 条）
上一版把贴吧中间那格当发布键拆了 → 一排 4 格 + 右边凭空一颗＋。
用户这版说清楚：「不需要右边那个＋，顺序是 首页 / 进吧 / 小卖部 / 消息 / 我的」。
- 贴吧从 `splitPlus` 里拿掉 → 五格原样画。
- 图标表改成 房子 / 列表（进吧）/ 购物袋（小卖部）/ 气泡（消息）/ 人像（我的）。
- 顺手修了贴吧那条 `Software rendering doesn't support RuntimeShader`：
  画内容树采样时没把自己那颗玻璃层排除，软件画布上 Compose 着色器直接抛异常 →
  玻璃层被拆掉重挂 = 闪一下没了。现在采样排除玻璃层。

### 3. 拼多多的「多多视频」（追加第 2 条）
用户原话：淘宝的视频显隐没问题，要的是多多视频也这样。
根因：拼多多 `stickyDisplay = true`，视频格那条判据对它一次都没跑过。
- 只给拼多多摘掉 sticky 这个闸，判据本身和淘宝完全一致；**淘宝那条一个字没动**。
- 拼多多那一格改成「文字优先」，避免转场时下标读成上一格。

### 4. 拼多多「点我领券」一直闪（第 2 条）—— 一共试过这些
1. 关掉「底栏被整屏页盖住」判据（`coversBarHides`）
2. 关掉「原生底栏被宿主隐藏」判据（`ignoresBarVisibility`）
3. 关掉「内容区换页」判据（`noContentSwap`）
4. 显示优先 `stickyDisplay`：页面级软判据全部不参与
5. 只做底栏自身透明 `minimalSweep`（试过，底色会回来，最终没启用）
6. 不让位 `noContentPull`（会让聊天 / 个人中心的底色回来，最终只留给抖音）
7. 让位动作里改列表 padding 那条 `bleedContent` → 按时间节流
8. 整屏视频判据收紧到「贴顶 + 盖住底栏中心点」+ 连续两轮 + 粘滞
9. 领券页顶部那块自动播放的预览视频：改走「选中格」判断，不再按几何
10. 连续 4 轮（约 800ms）底栏量不到才认「底栏没了」
**这一版：** 领券这一页**一个字节都不碰** —— 跳过所有底色清扫（`onCouponPage`）。
那页是 RN（Yoga）渲染，宿主每帧成批重建实例，我们每 200ms 摘一次底色它就要重绘一次，
这才是闪的源头；不碰它反而彻底不闪。

### 5. 四条底色：闲鱼 / 番茄小说 / 小红书 / 阿里云盘（第 3 条）—— 一共试过这些
1. 摘底栏自身背景 `clearBarSelfBg`
2. 底栏外层容器摘背景 `maskStripAncestors`
3. 和底栏同框的兄弟层 `maskBarTwins`（只在「没让位」分支跑，这四家几乎每页都让位）
4. 底栏带里的叶子纯色层 `killBandLeaves`
5. 胶囊下沿到屏底那一条 `nukeBottomStrip`
6. 底部整宽薄层 `clearBottomBandBgs` / `sweepNavStripUnder` / `clearThinLines`
7. 绘制前拦截 `SelfMask.enforceFrame`（宿主刷回底色也在画之前压住）
8. 「每帧刷回」判定 → 改压 alpha（`SelfMask.reclearBackgrounds`）
9. 内容铺到底栏下面 + 逐层放开父容器裁剪 `unclipUpward`（0.1.48）
**这一版：** 新增 `killBandHard()` —— 只按几何认，不再看类名 / 是不是在列表里：
- 和底栏同框的纯色叶子 → 摘背景；宿主刷回来就压 alpha（一劳永逸）
- 底栏这一带里的普通叶子 → 只摘背景
- 容器 → 只摘背景，子 View 一个不碰
名单写死为用户点名的四家（外加快手首页 / 抖音消息页），其它宿主不受影响。

### 6. 快手（第 7 条）
- 首页底色：同上（进 `bandHardClear`）
- 「精选」图标：上一版画的是放大镜，换回罗盘（和「发现」同一颗），文字语义也补上「精选」

### 7. 小红书图标（第 10 条）
用户重新给了一套 SVG。核对后发现**首页 / 消息 / 我 / ＋ 和仓库里那套是同一条路径**，
真正不一样的是**市集**：仓库里还是两张 PNG（所以怎么调都发虚）。
这一版全部换成矢量，市集那两张 PNG 删掉。

### 8. 设置页（追加要求）
- 宿主按分类归组：社交聊天 / 视频内容 / 购物二手 / 工具其它
- 每个分类上面一条小标题，点一下展开 / 收起（默认展开），右边显示「已开/总数」
- 分类内按拼音首字母排序（A→Z）：
  阿里云盘 → 百度贴吧 → 得物 → 抖音 → 番茄小说 → 快手 → 拼多多 → QQ →
  淘宝 → 腾讯先锋 → 微信 → 小红书 → 闲鱼 → YouTube

### 8.5 抖音评论区输入框（用户追加）
- 评论区展开后底部那条「留下你的精彩评论」原来压在玻璃上。
- 用**同一套**抬法（LiquidTab 的 bottomMargin + requestLayout 守卫）：找输入框所在的
  整宽底部条，抬到「玻璃上沿 − 3dp」，只碰这一条。
- 日志：`Dock:抖音评论区输入框已抬到玻璃上方（下边距 Npx）`。

### 8.6 逐条复核时补的三处
- **闲鱼「卖」**：`isPopupSlot` 那条分支原本排在前面，导致我新加的真点击走不到。
  现在闲鱼 / 番茄的弹出格也在那里走 `tapRealCell`（`post_wrapper` 的 performClick），
  全程只有一次点击。
- **拼多多玻璃高度**：PddTabView 一直铺到物理屏底（276px，含 65px 导航栏带），
  我们按「减掉导航栏」算高度，玻璃只盖到 211px，底下那 65px 露的是它自己的底色。
  这一家改成按整条算，玻璃盖满。
- **番茄页根内边距**：Compose 页面把 insets 落在页根 `paddingBottom` 上，
  光补高度底下还是一条色。现在扩页根时把下内边距也归零，切页还原。

### 9. 没动的
微信 / QQ / 淘宝的显隐判据、玻璃参数（模糊 / 折射 / 圆角 / 尺寸）、点击转发、
图标取图链路（除贴吧顺序 / 快手精选 / 小红书资源）、作用域清单（14 个照旧，静态声明）。

### 已知未验证
没有真机。上面都是静态改 + 编译验签（aapt2 验包名 / 版本、apksigner 验签）+
图标逐个核对路径。底色若还有残留，需要 `Dock:底栏硬扫` / `Dock:底栏带层` 那几行日志。

## 上一版（0.1.47）

## 本轮（0.1.47）改了什么

用户 8 条需求 + 两份日志（`aurora-log-1210-1153` / `aurora-log-1210-1247`）+ 六张画圈截图。
核心是**先止住上一版自己引入的问题**，再修没修完的。

### 0. 先认账：0.1.46 引入的两处新问题
1. **小红书顶栏 / 底栏一片黑** —— 0.1.46 在 `clearBarSelfBg` 里把「比底栏高很多的整宽祖先」
   也压成了透明，小红书那层是 `IndexView 1280x2772`（整页的底），摘掉之后整页只剩窗口底色，
   就是全黑。现已整段撤销：整屏根容器**永远不摘**，只记日志。
   底栏那条色本来就不是它画的（是「和底栏同框的叶子层 / 底栏自己的背景」），
   那两类由 `killBandLeaves` / `clearBottomBandBgs` 处理。
2. **抖音形状变了 + 视频画面被拽长** —— `fanDock(抖音)` 改回 false（不再扇形，
   回到一排玻璃胶囊 + 右边一颗独立＋）；`noContentPull(抖音)` 改为 true，
   并且 `takeOverBand` 里原来那句 `bleedContent(h)` 一并去掉 —— 那才是「画面下沉」的手。

### 1. 微信：顶栏胶囊 / ＋面板 / 长按浮层 全部撤回
用户点名取消。`WxTopGlass.sync` 整条停用（已挂上的先摘掉，之后不新建不重算），
`WxEntry.hookPopups` 里的 `WxGlassPanel.restyle` 调用删除。三处视觉全部回到微信原生，
底栏 Dock / 显隐判据 / 图标一行没动。

### 2. 底色为什么清不掉：清扫写错了分支（这一条是根因，不是参数）
`killBandLeaves`（底栏带里的叶子纯色）和 `nukeBottomStrip`（胶囊下沿 → 屏底那条）
只写在「没让位」那个分支里，而小红书 / 闲鱼 / 阿里云盘 / 番茄几乎每页都是
`contentPulled = true` —— 这两段一次都没执行过。现在补进让位分支。

### 3. 底栏贴不到屏底的那一截（阿里云盘 / 闲鱼 / 番茄）
这三家的底栏底边到物理屏底还有 60~85px，那一截是**窗口自己的底色**（DecorView 画的）：
摘掉整页会发黑，摘不得；内容又不会画到那一条下面，所以永远露一条纯色。
新增 `pullStripUnder()`：整条让位铺不成时，只把那一截（strip 高度）补上负底边距，
幅度小、不改页面结构，原值记账、收起/拆掉时还原。

### 4. 拼多多「点我领券」一直闪：停掉唯一还在改布局的那条路
0.1.46 的 `noContentPull` 分支里还留着 `bleedContent(h)`（每轮改列表 paddingBottom /
clipToPadding）—— 那一页的内容层本来就在重建，我们每次改参数它就要重排一次，
用户截图上连排版都是散的。现在这一家彻底不动布局，只做透明。

### 5. 贴吧：原生＋压不掉的真因 + 图标改取原生
- 真因：`looksLikeContentWidget` 把类名里含 `indicator` 的层一律当内容跳过，
  而贴吧底栏那一格叫 `MainTabBottomOptIndicator` —— 中间那块底板每一轮都被挡在门外。
  现在只有「视频 / 播放器 / 进度」类的 indicator 才算内容。另外贴吧中间格不再因为
  「有文字」被跳过（`centerPlusAlways`）。
- 图标：参考 ForbidAd4TieBa 的做法（它压根不动原生图标，底栏格子是
  `MainTabBottomOptIndicator` + `getContentTv`，图标 / 文字 / 红点全由宿主自己画）。
  新增 `Hosts.nativeFirst(贴吧)`：先抓宿主原生那一格（含未选中 / 选中两套状态），
  抓不到才用自绘。

### 6. 没动的地方
玻璃参数 / 模糊 / 折射 / 圆角 / 尺寸 / 手势 / 点击转发 / 图标取图链路（除贴吧那条顺序）
一律没碰；微信底栏、QQ 整条链路、YouTube、淘宝、得物、腾讯先锋没有改动。

### 已知未验证
仍然没有真机：本地只做到 javac 语法/引用级检查（全部 Java 源文件零语法错误，
唯一未解析符号是 Kotlin 那边的 `SettingsHost`），真正打包交给 CI。
抖音形状、贴吧＋、四家底色、拼多多闪这几点都要装上实测。

---

## 上一版（0.1.45）

## 本轮（0.1.45）改了什么

用户点名 10 条 + 两份日志（`aurora-log-1210-0504` / `aurora-log-1210-1104`）。

### 0. 底色为什么「改了十几版一点变化都没有」—— 这次找到的是逻辑错，不是参数错

上一版干了两件互相抵消的事：
1. 把底栏背后那层的**底色摘掉**；
2. 紧接着又把**同一个颜色照搬到窗口根**（`sinkToWindowRoot`，日志：`Dock:底色下沉到窗口根 #ffffffff`）。

等于原地铺了一遍。用户看到的当然永远是一条一样的色带。
第 2 步已整段删除（`sinkToWindowRoot` 现在是空方法），只在「内容真的铺到了底栏下面」时
才摘祖先底色 —— 摘掉之后玻璃背后是页面内容本身，不是一个同色块。

另外「拿上方画面拉一条补进底栏带」（`BandFill`，日志 `Dock:底栏补底层已挂上`）也整段删了：
那是假画面，颜色对不上、滑动不跟手，用户说的「太假」就是它。文件已删除。

### 1. 那条纯色条到底是谁画的（小红书 / 闲鱼 / 贴吧 / 番茄 / 阿里云盘）

日志里三家是同一个形状，一直是漏的：
```
小红书  View 1280x211@2561,2772  bg=ColorDrawable  子=0
闲鱼    View 1280x163@2609,2772  bg=ColorDrawable  子=0
贴吧    View 1280x141@2631,2772  bg=ColorDrawable  子=0
```
和底栏同框、没有子 View、也不是底栏的父子 —— 宿主单独拉的一条纯色，压在已经铺到底栏下面的内容上。
以前只有 `wipeBand` 认这种层，而 `wipeBand` 在「内容已让位」时整段跳过，所以它永远留着。
新增 `killBandLeaves()`：每轮只扫「叶子层」（`childCount == 0`），完全落在底栏带里、整宽、
自己带底色 —— 不可能装着内容，压掉不会误伤。压掉后交给 `SelfMask.enforceFrame` 每帧顶住。

### 2. 强行清扫不再按名单
`Hosts.forceBandClear()` 以前是七家点名；名单外的（淘宝 / 拼多多 / 得物）那条色带
只有普通清扫，宿主一刷回来就留着。现在凡是走通用识别、又要底栏透明的宿主一律走强行清扫。
（微信 / QQ / YouTube 仍排除，各有自己的控制器。）

### 3. 让位（内容铺到底栏下面）补两条
- **底栏被拽上去那一支不再认输**：`offBottomHits >= 3` 以前直接 `bleedSkip = true`（日志
  `这家让位会把底栏挪走，只保持透明`）—— 阿里云盘 / 番茄就是这种：父容器是竖排，
  但底栏自己不带 weight，让出来的空间没人接。现在先退回 `pullContentUnder()`（给内容兄弟
  负底边距），成了就有真画面，不成才认输。
- **新增 `relaxScrollInsets()`**：外层拉下去之后，里面那层列表自己的
  `paddingBottom` / `clipToPadding` 还卡着，内容就停在原底栏上沿 —— 露出来的还是底色。
  现在顺着内容子树把带下内边距的容器一起放开。

### 4. 拼多多「点我领券」还是闪
新增 `Hosts.noContentPull(pkg)`（只拼多多）：那一页的内容层每轮重建，我们每次套负底边距
都要重新测量一次，页面就抖一下。底色清扫照跑，只不做布局改动。

### 5. 贴吧原生那颗「＋」—— 换思路，不压了
参考用户给的 ForbidAd4TieBa：它不是把「＋」压掉，而是**让宿主自己搬走**。
贴吧有一个实验开关 `22.12_publish_button_right_top`，打开后发布键从底栏中间挪到屏幕右上角。
新增 `TiebaPublish.java`：只 hook `com.baidu.tbadk.abtest.ABTestDisableConfigManager`
的 `isHit` / `isHitOnce`，只认这一个 key，返回 false（= 该实验没被禁用 = 发布键去右上角）。
类名对不上就什么都不做，不会把宿主弄崩。

### 6. 新增抖音 / 快手两个宿主
`com.ss.android.ugc.aweme`（抖音 41.5.0）、`com.smile.gifmaker`（快手 14.11.10.51626）
回到 `Hosts.ALL`（14 家），`scope.list` + 清单 `queries` + `HostIcons.byHost` + 日志短名同步。
抖音：首页 / 朋友 / ＋ / 消息 / 我；快手：首页 / 发现 / ＋ / 消息 / 我。
两家都走 `splitPlus`（四格胶囊 + 右边一颗＋）；抖音另走 `fanDock`（扇形）与视频不采样。
**装完要在 LSPosed 作用域里手动勾上这两个包。**

### 7. 微信顶栏胶囊（只这三个界面）
- 几何重算：以前「两颗图标各外扩 8dp / 5dp」，微信两版图标间距不一样，套出来有时候一头挤一头空。
  现在按等高胶囊 + 均分两格定：高度 ≥ 34dp，右沿对齐最右那颗 + 12dp，左沿等宽退两格。
- 两颗字形改成胶囊内 1/3、2/3 的均分位置，中间加一条极淡的竖线（iOS 那种双格胶囊）。
- 依旧只挂 首页 / 通讯录 / 发现，「我」、聊天页、二级页一律不挂。

### 8. 微信长按浮层：玻璃底 + 长按能拖着走
`WxGlassPanel` 以前只把面板换成一整块圆角，这一版：
- 面板底换成真玻璃（`GlassDrawable` + 背后那块真画面的模糊采样），采不到才退回素面板；
- 内容外面套一层 `DragHost`：按住 300ms 进入拖动，直接挪 `PopupWindow` 的位置（带 8dp 边距
  夹取），拖动时面板微放大 + 抬起阴影，松手落回；拖动结束那一下不传给菜单，松手不会误点中某一行。
- 之所以套一层：菜单每一行都是可点 View，事件会被它们先吃掉，直接给面板挂 onTouch 收不到。

### 9. 没动的地方
玻璃形状 / 模糊 / 折射 / 圆角 / 尺寸 / 手势 / 点击转发 / 图标取图链路一律没碰；
微信 Dock、QQ 整条链路、YouTube 除随第 0 条外都没有改动。

## 当前版本
**0.1.43（versionCode 43）**，包名 `com.aurora.dock`，签名 34d880…e37d（同一把，可直接覆盖安装）。

## 本轮（0.1.43）改了什么 —— 只递增小版本，不碰外观

0.1.42 已经把这一轮 10 条需求落完。0.1.43 是三件事的收口：

1. **闲鱼五格校准**（用户截图核对）：底栏是「闲鱼 / 同城 / 卖闲置 / 消息 / 我的」，
   `Hosts.tabLabels()` 之前写的是「闲鱼 / 会玩 / 消息 / 我的」（4 格），既少一格、第 2 格名字也不对。
   现在两处（tabLabels + HostIcons.byHost 的 5 格映射 `XY_HOME/CITY/SELL/BUBBLE/FACE`）对齐。
2. **修一个会崩模块的越界**（图标自检发现的真 bug，不是外观改动）：
   `HostIcons.byHost()` 里得物那条写的是 `if (count >= 4) return new int[]{4 项}[index]`，
   宿主底栏要是出到 5 格，`index == 4` 直接 `ArrayIndexOutOfBoundsException` —— 在真实宿主里
   就是模块线程崩一次、图标整排不出来。改成 `count == 4` 才直接取下标，其它格数走按比例映射兜底。
3. **图标全部离线自检**：12 家宿主 × 各自格数 × 线框/实心 = 120 张，逐张渲染 + 拼图核对，
   形状与原生底栏语义一一对上（房子/购物袋/气泡/人、写字的书/书架/播放/人、首页/视频/＋/消息/人等）。

设置页这一轮**没有**加分组、也没动任何外观参数：上一版之后一度试过给设置页的宿主列表做折叠分组，
和「不要动其它地方」冲突，已整段回退（`Hosts.groups()` / `groupOf()` 与对应 Compose 改动全部撤掉）。

## 本轮（0.1.42）改了什么

用户 10 条需求 + 5 张标注图 + 日志 `aurora-log-1210-0238.txt`（2201 行）。

### 0. 底色为什么「改了十几版一点效果都没变」—— 一句话：真正那层被一条高度上限挡住了
日志里 `Dock:底栏祖先带底色但太高没摘 IndexView 1280x2772 上限 548` **重复 151 次**。
小红书带底色的不是底栏控件，是**整屏页面根容器 `IndexView`（1280×2772）**；
`clearBarSelfBg` 里有一条保险：比「底栏高 2.6 倍」（这台机器=548px）高的层一律跳过
（怕摘掉整屏底色后底下没兜底露黑）。于是真正该摘的那层每一轮都被跳过 ——
看起来「说修了但一点没变」，其实是**一次都没摘过**。
另外找底色是按「底栏附近」扫的，各家画底色的位置各不相同（整屏根容器 / 底栏容器 /
底栏外框 / 中央板 / 底栏下沿），参数一调就「修好一家坏一家」。

### 1. 改成「强制压透明 + 底色下沉」（第 3/4/6 点：小红书 / 阿里云盘 / 番茄）
- `clearBarSelfBg`：**删掉高度上限**，改成「底栏的祖先 + 整宽（≥90% 屏宽）+ 落在屏幕下半截
  + 自己带背景/前景」就摘。爬升深度 8 → 12 层（IndexView 中间夹了分页容器，8 层差一层）。
  日志新文案：`Dock:底栏整屏祖先底色已压透明 <类名> <宽x高>`。
- 新增 `sinkToWindowRoot()`：摘之前先把这一层的**底色颜色照搬到窗口根**上
  （`Dock:底色下沉到窗口根 #ff…`）。整页还是原来那个颜色，但那块实心色不再压在玻璃背后，
  玻璃背后是页面内容本身 —— 既是「强制压透明」，也不会露黑。
- 宿主会定期重置窗口根背景：`onPreDraw` 每帧补一次（`h.rootSunk`）。
- `sweepBarGapStrip`：以前「底栏本来就贴屏底」直接 return，阿里云盘 / 番茄那条正好压在
  底栏下半截（底栏把系统导航栏一起吃进来了），于是永远扫不到。改成扫描窗口从
  **底栏的上半截一直到屏幕最底**，不再提前跳过。

### 2. 淘宝「视频」tab 点了不收（第 1 点）
新增 `onVideoTabOf(pkg, h)`：按宿主自己给的「当前选中第几格 / 这一格叫什么」判，
不再等「整屏视频连续两轮」。淘宝 / 拼多多都在第 2 格（下标 1，名字「视频 / 逛逛 / 多多视频」）。
选中视频格 → 立刻收，`Dock:切到了视频那一格(…)`；别的格不碰（`Dock:视频判据跳过(当前第 N 格…)`）。
几何临时的 `videoSurfaceFullscreen` 不再作为主判据 —— 它才是「领券页自动播放的预览视频」
把 Dock 收起来又放回去（一直闪）的来源。

### 3. 拼多多「多多视频」不下沉（第 7 点）
`takeOverBand` 开头：视频那一格直接 `restoreContentPull(h)` 后 return，不给内容负底边距。
全屏视频时 Dock 本来就收起来了，再让位会把画面拽长、底部露一条。

### 4. 贴吧中间那颗「＋」（第 5 点）
贴吧的＋不在 tab 列表里、选中格经常读不出来 → `h.centerPlusSlot` 判 false 就整段不跑。
新增 `Hosts.centerPlusAlways(pkg)`（只贴吧），true 时无条件按几何去清中央那块板
（`maskCenterAction` / `maskCenterBlock` 两处闸门都放行）。

### 5. 闲鱼（第 8 点，7.29.50）
`com.taobao.idlefish` 已进 `ALL`（12 家）、`scope.list`、清单 `queries`、
`tabs()`（闲鱼/会玩/消息/我的）、品牌色 `#FFB300`、日志短名 `XY`。
**装完要在 LSPosed 作用域里手动勾上「闲鱼」**（新增作用域模块不会自己勾）。

### 6. 其它
- 拼多多领券页闪：0.1.41 的 `enforceFrame` 每帧压 + 只认两条硬信号的策略保留不变。
- 微信 / YouTube 仍然不跑 `enforceFrame`，外观、玻璃参数、圆角一个都没动。

## 上一轮（0.1.41）改了什么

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

## 0.1.69（2026-12-12）

用户要求：「把 big-dictator/LiquidTab 的逻辑移植过来。抖音 / 淘宝 / 拼多多 / 闲鱼 / YouTube
保留我的 dock，其它全部照他的来（包括去除底色、显隐逻辑等等）；新增 Spotify 也按他的来，
但 dock 要做我的样式；不要动其它的东西。」

### 分组（`Hosts.keepsOwnDock` / `Hosts.liquidPorted`）
- 保留原样：抖音 / 淘宝 / 拼多多 / 闲鱼 / YouTube（用户点名）+ 微信 / QQ（专用控制器，多轮要求不动）。
- 走移植层：小红书 / 得物 / 百度贴吧 / 阿里云盘 / 腾讯先锋 / 番茄小说 / Spotify。

### 新增 `LiquidTabPort`（照 LiquidTab 源码搬的三手）
1. 清原生 chrome —— 对应 `GlassInstaller.install`：
   底栏背景 / backgroundTintList / 底部 padding 归零；底栏往上 4 层内「高度 ≤196dp 且宽度过半屏」
   的外壳背景一并摘掉、放开 clipChildren / clipToPadding；内容容器放开裁剪。
2. 回收原生底栏占位 —— 对应 `removeNativeTabInset` / `removeTiebaNativeTabInset` /
   `XianyuPageChrome.update`：整宽的页根 / 分页容器上，等于底栏高度的 bottomMargin、
   以及「整宽 + 够高」页根上等于底栏高度的 paddingBottom，归零并放开 clipToPadding。
   只在几何签名变化时做结构改动（LiquidTab 注释里就写了每帧改边距会让玻璃上下跳）。
   已被我们 `applyZeroBar` 归零过高度的四家（小红书 / 闲鱼 / 番茄 / 阿里云盘）跳过。
3. 底栏带内几何扫底 —— 对应 `TiebaNavigationState.clearBottomBlock`：
   600ms 一轮，窗口根往下扫，整宽 + 落在「底栏上沿往上一个底栏高度 → 屏幕底」+
   底边贴屏底 + 高度不超过 3 个底栏，带背景 / 前景的装饰层摘掉背景；
   视频 / Surface / Texture / WebView / Recycler / Compose 一律跳过。

显隐**没有重写**：0.1.51 起通用宿主就是 `hostShowsDockSimple`（另一个 Activity 压上来 /
原生底栏不在原位 / 被整页盖住），和 LiquidTab「玻璃跟着原生底栏走」是同一条原则。

### 补搬（用户要求「其它所有东西都要搬」）
- 新增 `LiquidTabDouyin`，把 `DouyinPageController` 里**跟布局有关**的全搬了：
  ① 精选流铺底（`bottom_space` 压掉、兄弟 `viewpager` 扩到屏底，RelativeLayout 走 ALIGN_PARENT_BOTTOM）；
  ② pager 里每个整宽页根铺到底（「视频能到底、图文不能」的根因）；
  ③ 图片页（`mia` / 最大整宽 ImageView）沿父链扩到屏底 + CENTER_CROP；
  ④ 消息页（`tv_title=消息` + `zny`，`p0+` 宿主，带下拉刷新保护）；
  ⑤ 团购页（`ehh` 内容与同底边整宽层铺到底，`jwn` 返回顶部抬到玻璃上方 8dp）；
  ⑥ 领券页（`0wNK`，高度收到玻璃上沿往上 21dp）；
  还有 `dir / i=+ / s+i / s3m / i=-` 这几层原有的归零（`NearbySkyLightTouchEventFrameLayout` 那条页内例外照搬）。
- 拼多多补 `adjustFloatingActions`：首页「返回顶部」浮标抬到玻璃上沿往上 10dp（带几何兜底）。
- 淘宝补 `adjustCoupon`：首页 `homepage_pop_view` 领券横条只挪 translationY，底边停在玻璃上沿往上 4dp，
  放开 6 层祖先裁剪；认不到 id 时按「整宽 + 28~100dp + 底边贴底栏顶」几何兜底。
- **没搬的**：LiquidTab 的玻璃渲染本身（`GlassHostLayout` 1.4 万行、光学采样、视频取景、
  图标绘制）—— dock 和玻璃是用户自己那套，按他的要求保留；淘宝秒杀页（`adjustFlashSaleControls`）
  依赖它自己的场景判定（`TaobaoScene`），会牵进另一套识别，这轮没动。

### 第二轮补搬（用户：「包括闲鱼的去除底色逻辑等等都搬过来」）
- **闲鱼去除底色**：补 `XianyuAdapter.suppressNativeBottomChrome` —— 从底栏往上找到
  `id_indicator` / `MainNavigateTabIndicator` 那一层壳，整层 alpha 归零（记原值）、
  elevation / translationZ 归零，再摘掉 `home_indicator_root` / `indicator_item_container` /
  `indicator_bg` / `indicator_itmes` 的背景与前景。以前只压内层，壳上那张背景图一直在。
- **YouTube 显隐**：补 `YouTubeNavigationState.retainNavigationWhenNativeRowHidden` ——
  Shorts 页（`reel_watch_fragment_root` 可见）保留 Dock；Home 那一格只要
  `next_gen_watch_layout_no_player_fragment_container` 不可见就保留。watch 页照常跟着原生收。
- **番茄小说**：
  · 底色：「我的」那一格把页面根高度还给屏底（`LiquidTabHosts.fanqie`，同闲鱼页根思路，
    不清背景、不压 alpha），切走即还原；书城 / 赚钱两页本来就干净，不动。
  · 卡顿：`sweepBand` 对番茄把扫描周期从 600ms 放到 1.5s、节点上限从 1500 砍到 700。

### 百度贴吧图标（用户提供的「贴吧底栏图标_保形曲线版」）
- 用户提供的 5 格 × 线框/实心（`vd/*.xml`，24×24 网格，过点三次贝塞尔重建）落到
  `app/res/drawable/ic_tb_{home,bar,shop,msg,me}_{line,fill}.xml`。
- `NativeAssets` 新增 `TIEBA` 资源表 + `slotFor` 映射（5 格一一对应，4 格/3 格保住首页、消息、我的）。
- 实心态是贴吧紫 `#7859FF`，按原色保留（`keepColors`）；线框态纯黑，继续由渲染层着色。
- 旧的 `ic_tb_cart / message / mine / video` 资源保留不动（不影响）。

### 自检（0.1.70 交付前）
- 抖音扫描合并成一遍（原来主扫描 + 通用归零两遍 3000 节点），周期 200→300ms，上限 2500。
- 修：番茄的专用钩子原先没被调用 —— `hasLiquidTabRules` 里没有 `FANQIE`，已补。
- 修：番茄进这条名单后，底栏 padding 归零那一步会被误跳过；改成只对这五家跳过
  （`keepsNativeBarPadding`）。
- `aapt2 compile --dir app/res` 通过（含新增的 10 个贴吧矢量）。

### Spotify（`com.spotify.music`）
新版整屏 Compose，底栏不是 View → 走虚拟底栏（`installVirtual`）：ComposeProbe 读语义树定位
与格数，玻璃仍是我们这套（IsoDock / FallbackDock），点击按坐标转发。
新增：`Hosts.tabs/tabLabels/accent(0xFF1DB954)/category/sortKey/desc/shortName/needsVirtual`、
`HostIcons` 三格（HOME / SEARCH / LIBRARY）、scope.list、manifest queries 与 xposedscope。

### 验证
- 本地从零构建通过（Gradle 9.6.1 + AGP 9.4.1 + JDK 17，SDK Platform 37 / Build-Tools 37）。
- aapt2：`com.aurora.dock` / versionCode 69 / 0.1.69。
- apksigner：`34d880…e37d`，和 0.1.68 同一把。
- dex 内 LiquidTabPort 存在；scope.list 与 manifest xposedscope 都是 15 个包名。
- 未验证：真机。移植层的三手都是静态改，实际效果要看各家真实页面。

## 0.1.70（2026-12-12）

用户要求：「上一版的意思是这几个也要按照那个仓库做，只是 dock 依旧是我的 dock，
其它逻辑按照它的（big-dictator/LiquidTab）—— 抖音 / 淘宝 / 拼多多 / 闲鱼 / YouTube；
spotify 根本没按照它的做；不要动其它的。」

### 分组反过来（`Hosts.liquidPorted` / `Hosts.keepsOwnDock`）
- 0.1.69 是「五家排除、其余走移植层」，正好和用户要的相反。
- 0.1.70 起 `liquidPorted` = 全部宿主（微信 / QQ 仍因各自的专用控制器不进），
  `keepsOwnDock` 变成空名单（方法名保留，以后要加回排除项不必改调用点）。
- 新增 `Hosts.hasLiquidTabRules(pkg)`：这五家另外走宿主专用页面规则。

### 新增 `LiquidTabHosts`（逐条对 LiquidTab 各适配目录）
1. 拼多多 —— `pdd/PddNavigationState.kt#suppressNativeChrome`：
   `PddTabView` 外面是 `MainFrameContainerView`；把底栏正上方 1~2dp 的整宽分隔线压掉；
   兄弟里整宽且占七成高以上的 `FrameLayout` 记为主内容；只在**聊天页（3）/ 点我领券（2）**
   把它的 height 设 MATCH_PARENT、bottomMargin 归零，离开这两页原样还原。
   选中格是从原生底栏里按 isSelected + 水平中心算出来的（LiquidTab 用 adapterResolvedSelection）。
2. 闲鱼 —— `xianyu/XianyuPageChrome.kt`：
   `indicator_item_container` 取原生底栏、兄弟 `id_pager` 取页面容器；
   页根 bottomMargin == 底栏高 → 归零；整宽页根 paddingBottom == 底栏高 → 归零；
   消息页（FlutterSplashView / FlutterTextureView）把视口下边距设成 -底栏高，占位移出屏幕；
   首页 `home_container` / `home_swipe_refresh` 顺着系统导航栏那一段再延一点（不超过系统栏高）。
   300ms 一轮（LiquidTab 也是按几何变化才动布局，避免重排回环）。
3. YouTube —— `youtube/YouTubeShortsLayout.kt`：
   `reel_watch_fragment_root` 找 Shorts 根；祖先里的 `pane_fragment_container` paddingBottom
   归零；再按「内容区底 - 页面底」的差额把 Shorts 根下边距往下延（上限内容区 1/4），
   只放开宿主内容那一侧祖先的裁剪。
4. 抖音 / 淘宝：只走 `LiquidTabPort` 的通用三手。它们在 LiquidTab 里的专用代码和那边的
   视频层 / 光学采样 / 浮层让位绑得太深，硬搬会缺画面，按用户「不要动其它的」没有引入。

### 补搬（用户要求「其它所有东西都要搬」）
- 新增 `LiquidTabDouyin`，把 `DouyinPageController` 里**跟布局有关**的全搬了：
  ① 精选流铺底（`bottom_space` 压掉、兄弟 `viewpager` 扩到屏底，RelativeLayout 走 ALIGN_PARENT_BOTTOM）；
  ② pager 里每个整宽页根铺到底（「视频能到底、图文不能」的根因）；
  ③ 图片页（`mia` / 最大整宽 ImageView）沿父链扩到屏底 + CENTER_CROP；
  ④ 消息页（`tv_title=消息` + `zny`，`p0+` 宿主，带下拉刷新保护）；
  ⑤ 团购页（`ehh` 内容与同底边整宽层铺到底，`jwn` 返回顶部抬到玻璃上方 8dp）；
  ⑥ 领券页（`0wNK`，高度收到玻璃上沿往上 21dp）；
  还有 `dir / i=+ / s+i / s3m / i=-` 这几层原有的归零（`NearbySkyLightTouchEventFrameLayout` 那条页内例外照搬）。
- 拼多多补 `adjustFloatingActions`：首页「返回顶部」浮标抬到玻璃上沿往上 10dp（带几何兜底）。
- 淘宝补 `adjustCoupon`：首页 `homepage_pop_view` 领券横条只挪 translationY，底边停在玻璃上沿往上 4dp，
  放开 6 层祖先裁剪；认不到 id 时按「整宽 + 28~100dp + 底边贴底栏顶」几何兜底。
- **没搬的**：LiquidTab 的玻璃渲染本身（`GlassHostLayout` 1.4 万行、光学采样、视频取景、
  图标绘制）—— dock 和玻璃是用户自己那套，按他的要求保留；淘宝秒杀页（`adjustFlashSaleControls`）
  依赖它自己的场景判定（`TaobaoScene`），会牵进另一套识别，这轮没动。

### 第二轮补搬（用户：「包括闲鱼的去除底色逻辑等等都搬过来」）
- **闲鱼去除底色**：补 `XianyuAdapter.suppressNativeBottomChrome` —— 从底栏往上找到
  `id_indicator` / `MainNavigateTabIndicator` 那一层壳，整层 alpha 归零（记原值）、
  elevation / translationZ 归零，再摘掉 `home_indicator_root` / `indicator_item_container` /
  `indicator_bg` / `indicator_itmes` 的背景与前景。以前只压内层，壳上那张背景图一直在。
- **YouTube 显隐**：补 `YouTubeNavigationState.retainNavigationWhenNativeRowHidden` ——
  Shorts 页（`reel_watch_fragment_root` 可见）保留 Dock；Home 那一格只要
  `next_gen_watch_layout_no_player_fragment_container` 不可见就保留。watch 页照常跟着原生收。
- **番茄小说**：
  · 底色：「我的」那一格把页面根高度还给屏底（`LiquidTabHosts.fanqie`，同闲鱼页根思路，
    不清背景、不压 alpha），切走即还原；书城 / 赚钱两页本来就干净，不动。
  · 卡顿：`sweepBand` 对番茄把扫描周期从 600ms 放到 1.5s、节点上限从 1500 砍到 700。

### 百度贴吧图标（用户提供的「贴吧底栏图标_保形曲线版」）
- 用户提供的 5 格 × 线框/实心（`vd/*.xml`，24×24 网格，过点三次贝塞尔重建）落到
  `app/res/drawable/ic_tb_{home,bar,shop,msg,me}_{line,fill}.xml`。
- `NativeAssets` 新增 `TIEBA` 资源表 + `slotFor` 映射（5 格一一对应，4 格/3 格保住首页、消息、我的）。
- 实心态是贴吧紫 `#7859FF`，按原色保留（`keepColors`）；线框态纯黑，继续由渲染层着色。
- 旧的 `ic_tb_cart / message / mine / video` 资源保留不动（不影响）。

### 自检（0.1.70 交付前）
- 抖音扫描合并成一遍（原来主扫描 + 通用归零两遍 3000 节点），周期 200→300ms，上限 2500。
- 修：番茄的专用钩子原先没被调用 —— `hasLiquidTabRules` 里没有 `FANQIE`，已补。
- 修：番茄进这条名单后，底栏 padding 归零那一步会被误跳过；改成只对这五家跳过
  （`keepsNativeBarPadding`）。
- `aapt2 compile --dir app/res` 通过（含新增的 10 个贴吧矢量）。

### Spotify
- 0.1.69 要等五次常规识别（约 1.5 秒）才转虚拟底栏，而且这五轮里只要认到一个假 View，
  玻璃就贴错地方。现在 Compose 宿主（`Hosts.needsVirtual`）第一轮失败后直接走虚拟底栏，
  位置 / 格数仍由 `ComposeProbe` 读语义树定，玻璃仍是 IsoDock（FloatingBottomBar + lens /
  innerShadow / vibrancy），取景偏移 0（直接取原生那一排像素）。

### 验证
- `javac -cp android-35/android.jar` 单文件语法检查：`LiquidTabHosts` 通过。
- 本机 java 的 `/etc/java-17-openjdk/security/java.security` 缺失（镜像裁剪），
  已补回标准文件；本地 Gradle 仍连不上依赖源，出包由 CI 做。
- 未验证：真机。三家的页面规则都是静态改布局，实际效果要看各自真实页面。

## 0.1.72（2026-12-12）

用户 8 条 + 一份日志（`aurora-log-1212-1542`）。**这一轮的主线是照 LiquidTab 搬**，
不再是自造判据。微信 / QQ / YouTube / 小红书 / 贴吧 / 得物 / 腾讯先锋 / 快手 一行没动。

### 1. 抖音：控件抬不上去（第 1 条）—— 换成 LiquidTab 的 bottomMargin 方案
- 上一版用 `translationY` 抬控件。抖音每帧动画（点赞、进度条、切页）都会把它重写回去，
  所以「控件根本没移到 dock 上面」。
- 照 `douyin/DouyinControlMarginGuard.kt` + `liftDouyinControlByMargin`：
  · 改成写 `LayoutParams.bottomMargin`；
  · 装一层 `View.requestLayout` 的 hook（照同一个类），宿主重排前把我们的边距写回去；
  · 认法补上 `i-6`，并去掉「只抬 ≤40% 屏高」这条 —— 那一刀把整屏控件根（i7 / ja）
    全排除了，而它才是真正装着所有控件的那一层；
  · 仍然跳过「容器里有视频 Surface」的整屏层（抬了会把视频一起拽上去）。
- 日志：`Dock:抖音视频页控件已按玻璃上沿抬高（下边距，N 个控件根）`。

### 2. 抖音：显隐不再自造（第 1 条后半）
- 照 LiquidTab：抖音的 `pageAllowsNavigation` 恒为 true，显隐只有一条依据 ——
  **原生底栏自己在不在**。我们额外加的「聊天页 EditText」判据只在布局回调里算，
  而 tick 每轮把它清成 false：日志里那串
  「Dock 收起（聊天页已铺开）」→「Dock 恢复显示」的来回抖就是它。
- 现在抖音 / 快手不再走这条，只跟原生底栏。别的宿主不受影响。

### 3. 番茄小说：动作回官方默认（第 2 条）
- 删掉「启动默认落到书架」整段（0.1.71 的 `maybeFanqieLanding` 不再调用）。
- 点 tab 改成 **真点击一次**：照 LiquidTab `dispatchNavigationTap` 的做法，
  找格子里真正接点击的 View 调 `performClick`，一次就结束。
  不再派合成触摸、不再 240ms 后 `setCurrentItem` 强翻页 ——
  日志里「触摸没切页，已直接翻到第 3 页」那种两次动作不会再出现。
- 底色：`fanqie()` 不再拿「选中格 == 3/4」当门票（Compose 页面读不到选中态，
  书架 / 我的永远轮不到）。改成只看几何：页根底边在底栏上沿附近、又没到屏底才补。

### 4. 阿里云盘：撤掉「玻璃拉到屏底」（第 3 条）
- 0.1.71 让 Dock 底边落到物理屏底，用户看到的是「把 dock 移下去」。
  这条整段撤掉，位置回到和别家一致；底色仍走「底栏归零 + 内容铺底 + 逐帧清扫」。

### 5. 闲鱼：中间「卖」点一次只触发一次（第 4 条）
- 照 LiquidTab `XianyuAdapter`：中间那颗找 `post_wrapper` 调 `performClick`，其它格找
  格子里第一个接点击的 View；**一次，不补点、不翻页**。
- 抽成 `tapRealCell()`，闲鱼 / 番茄共用；`tapNoLayout` 里那两条 `pagerJump` 也一并删掉。

### 6. 淘宝：购物车「结算」抬到 Dock 上方（第 5 条）
- 门票从「选中格 == 3」改成「`icart_weex_root_view` 在屏上」——
  淘宝的底栏选中态常读不到（sel = -1），于是那段一次都没执行过。
- 处理本身照 LiquidTab `TaobaoPageChrome.adjustCart`（给 Weex 视口设下内边距），
  已有实现没改；新增日志 `Dock:淘宝购物车结算栏已抬到玻璃上方（…px）`。

### 7. 拼多多：不再动布局（第 6 条）
- 照 LiquidTab `pdd` 适配：它一帧都不改页面布局，只压原生底栏。
- 我们以前每页调一次 `pullContentUnder`（负底边距 + 改高度），拼多多每页成批重建实例，
  一动就重排一次 —— 「点我领券」「错过等一年」的闪就是这么来的。
- 现在这条整段停用：`LiquidTabHosts.pdd()` 的 removeInset 段和
  `takeOverBand` 里的 PDD 分支都不再改布局，只保留「压分隔线 + 抬顶部按钮 + 逐帧清扫」。
- 日志：`Dock:拼多多这一家不动页面布局（只压底栏 + 逐帧清扫底色）`。

### 8. Spotify：照 LiquidTab 的版式（第 7 条）
- 以前虚拟底栏「高度 = 原生底栏高、左右铺满」—— 那是自创。
- 照 LiquidTab 默认值：底栏高 56dp（原生更矮时取原生）、单栏 76dp、整条居中。

### 9. 没动的
微信 / QQ 全部逻辑、YouTube / 小红书 / 贴吧 / 得物 / 腾讯先锋 / 快手的判据、
玻璃参数（模糊 / 折射 / 圆角 / 透明度）、设置页、作用域清单（15 家）。

### 验证
- `bash build.sh` 全量通过（Gradle 9.6 / JDK 21）。
- 产物核验：`versionCode 72`、`versionName 0.1.72`、签名 `34d880…e37d`（同一把，可覆盖装）、
  dex 里能查到 `liftVideoControls / installMarginGuard / tapRealCell / pddNoLayoutLogged`。
- **未做真机验证**：抖音控件位置、番茄点击、闲鱼卖、淘宝结算栏高度、拼多多是否还在闪，
  都要装上确认。

## 0.1.71（2026-12-12）

用户 10 条 + 追加 1 条（番茄启动默认页）。只动点名的位置。

### 1. 贴吧 tab 文字蓝 → 紫（第 1 条）
- `Hosts.accent(TIEBA)`：`0xFF3A7BF7` → `0xFF7859FF`（和图标实心态同一支紫）。
- `hostAccent`：贴吧**先给品牌色**，不再去读原生那一格里的文字色 ——
  它原生选中态就是蓝的，先读的话文字永远是蓝的（用户看到「图标紫、文字蓝」两套色）。

### 2. 淘宝首页实心图变紫（第 6 条前半）—— 资源名撞车
- 0.1.70 给贴吧新增的那套矢量里有 `ic_tb_home_line/fill`，和淘宝原有的同名，
  **把淘宝首页那颗覆盖成了贴吧紫**（`ic_tb_home_fill.xml` 里是 `#FF7859FF`）。
- 处理：贴吧那 10 个资源统一改名 `ic_tieba_*`，`NativeAssets.TIEBA` 同步；
  淘宝的 `ic_tb_home_line/fill` 从 0.1.69 那一版（9cd869f^）原样取回。
- 淘宝其它四格（video / message / cart / mine）本来就没被动过，仍然原样。

### 3. 淘宝购物车「结算」抬到 Dock 上方（第 6 条后半）
- 照 LiquidTab `TaobaoPageChrome.adjustCart`：购物车是整屏 Weex 场景，结算栏钉在
  Weex 视口底边，平移子 View 无效 —— 给 `icart_weex_root_view` 设
  `paddingBottom = 购物车底边 − (底栏顶 − 4dp)`（上限 45% 视口高），Weex 自己会把
  原生结算栏摆在玻璃正上方。原内边距记在 `TB_CART_PAD`，切走那一格不动它。

### 4. 闲鱼中间「卖」点一次触发两次（第 7 条）
- 根因：`isPopupSlot` 里没有闲鱼。中间那颗是弹出型（弹发布页、不切 tab），
  第 0 轮派完触摸后，240ms 的「没切页 → 直接翻页兜底」照样执行 —— 于是
  「发布页弹出来 + 底栏顺手翻到第 3 页」= 两次动作。
- 现在 `isPopupSlot(XIANYU, 2) = true`：点一次就结束，不补点、不翻页。

### 5. 小红书左上角菜单侧边栏（第 3 条）
- `hostShowsDockSimple` 里给小红书接上 `leftSheetOpen`（本来就是按几何认：
  贴左边、宽过半屏、高过六成、盖住底栏那一条）。侧边栏一开就收起，关了回去。
- 只对小红书开，其它宿主显隐一行不动。

### 6. YouTube（第 2 条）
- **Shorts 不再下沉**：`LiquidTabHosts.youtube()` 里「pane_fragment_container
  paddingBottom 归零 + Shorts 根下边距往下延」两条整段停用，只保留还原；
  `restoreYt` 补上 bottomMargin 的还原，热更新时旧值会被还回去。
- **评论区 / 别人主页不许压在 Dock 下面**：
  · 新增 `ytSheetOpen()`：资源名带 `engagement_panel` / `bottom_sheet`、或类名带
    `BottomSheet`，可见、≥85% 屏宽、≥15% 屏高、底边压在屏幕下部 → 判定评论区开着；
    200ms 一轮、认到粘 1.5 秒（Litho 树大，不每帧扫）。
  · 频道页 / 别人主页：复用 `contentPageSwapped`（YouTube 走 `pagedPushCounts`，
    频道页塞在同一个分页容器里也能认出来）。
  · 两条都放在 `youtubeRetain` **之前**：以前 retain 无条件把「Shorts 根还在」
    当成「还在主页」，所以评论区、别人主页都压不住。

### 7. 拼多多（第 5 条）
- **格数**：`Hosts.tabs/ tabLabels` 4 → 5（首页 / 多多视频 / 点我领券 / 聊天 / 个人中心）。
  以前写 4，读不到文字时兜底标签整体错位一格。
- **底色（错过等一年 / 聊天 / 个人中心）**：`LiquidTabHosts.pdd()` 改成
  「下标 + 选中格文字」两条一起认（`PddTabView` 的选中标记常读不到，sel 恒 -1，
  这一整段以前一次都没跑过）；并且连续两轮同一结论才动布局 ——
  换页那两帧下标会跳，一改一还原就是「闪」。
- **闪**：`LiquidTabPort.maintain` 对拼多多停掉 `releaseReserve`（每轮改边距）和
  `sweepBand`（每 600ms 扫树摘背景）。这两条是唯一还在动它页面的地方；
  它的页面结构现在只由 `pdd()` 管（和 LiquidTab 那份 pdd 适配做的事一致）。

### 8. 番茄小说（第 8 条 + 追加）
- **书架 / 我的 底色**：`fanqie()` 原来写死 `selectedIndex == 3`，而五格里 3 是书架、4 是我，
  且下标经常读不到。现在「下标 3/4 + 选中格文字含 书架/我的」都算。
- **卡顿**：`fanqie()` 遍历从 400ms → 800ms、节点 900 → 600；
  `LiquidTabPort.sweepBand` 对它 1.5s → 2.2s、节点 700 → 500。
- **启动默认页**：新增 `maybeFanqieLanding()` —— 首屏摆稳 1.2 秒后，如果当前还停在
  「书城」（下标 0）就按一次「书架」那一格，只做一次；用户自己停在别的页一律不抢。
  按选中格文字找「书架」，读不到按五格兜底 index 3；8 秒还认不出就放弃。

### 9. 抖音（第 9 条）
- **视频页控件**：新增 `liftVideoControls()`（照 LiquidTab `liftDouyinControl`）：
  认 `i7` / `ja`（控件根）、`wje` / `xw_` / `cez` / `v5j` / `progress_bar`（进度条），
  把底边抬到「玻璃上沿 − 3dp」，最多 220dp。只抬**定高**控件（≤40% 屏高），
  整屏覆盖层不碰（那种一平移整页跟着走）。用 translationY，不触发宿主重排。
- **显隐**：没再动。LiquidTab 的抖音 `pageAllowsNavigation` 恒为 true ——
  它的「显隐逻辑」就是「原生底栏在就显示、二级页跟底栏一起走」，
  这正是我们 0.1.51 起的 `hostShowsDockSimple`。再叠一套页面判据就会回到
  以前「该收不收 / 乱收」的老路（0.1.54 已经踩过一次）。

### 10. 阿里云盘底色（第 4 条）—— 换了一种做法
- 前面十版都在「让页面内容盖住系统导航栏那一条」，而那一带宿主**根本不画像素**。
- 这一版让**玻璃自己盖到物理屏底**：`applyGeometry` 对阿里云盘跳过
  「屏幕底 − 导航栏」那道收尾（`extendToBottom`），Dock 底边落到 2772。
  那 85px 从此是玻璃，不再是纯色。只对阿里云盘开，其它宿主位置一个像素不动。

### 11. 没动的
微信 / QQ 的全部逻辑、玻璃参数（模糊 / 折射 / 圆角 / 透明度）、图标取图链路
（除淘宝被覆盖的两张资源恢复）、作用域清单（15 个照旧）、其余宿主的显隐判据。

### 验证
- `aapt2 compile --dir app/res` + `aapt2 link`（生成 R.java）通过。
- `javac`（android-35 android.jar + libs/api-82.jar）全量通过（SettingsActivity 除外，
  它引用的 Kotlin `SettingsHost` 不在 javac 范围）。
- 未验证：真机。控件上抬 / 评论区收起 / 贝壳那一条的实际观感都要装上确认。

### 附：`aurora-log-1212-1515` 复核（这版改完、包出来之后收到的）
日志证实了三件事，和这版的改法对得上：
1. **番茄是五格**（`BottomTabBarLayout 1228x143 tabs=5`）—— 所以「书架 = 下标 3、我的 = 下标 4」
   是对的；原来 `fanqie()` 只认 `== 3`，我的那一页永远轮不到。
2. **闲鱼点中间那颗会被「翻页兜底」再补一下**：日志里 `点第 3 格 → 触摸没切页 → 直接翻页 → 3`
   这一串就是二次动作的来源；中间那颗（下标 2）现在按弹出型处理，不会再落到这条兜底。
3. **抖音的显隐是跟着原生底栏走的**：`Dock 收起（聊天页已铺开）` 之后一直
   `原因=底栏没有尺寸`（暂停=1），这正是 LiquidTab 那套「底栏不在就不显示」，不用再加判据。
4. 番茄那几页（书架 / 我的）的树里有 `SafeComposeHost / ComposeView / AndroidComposeView` ——
   页面是 Compose 画的，那条色带很可能是 Compose 自己按 insets 留出来的，不是某个 View 的
   background；本版先用「页根还到屏底」这一手，若还留着，下一步要按 insets 那条路走。

## 0.1.73（2026-12-12）

用户 8 条 + 「评论框不是抬高，是压掉背景」「按 LiquidTab 源码全搬」。

### 结构变更

| 改动 | 位置 | 解决 |
| --- | --- | --- |
| `zeroBarHeight()` 恒 false | `Hosts` | 阿里云盘/番茄/小红书/闲鱼不再下沉 |
| `noContentPull()` 恒 true | `Hosts` | 所有宿主不再改内容边距 |
| `takeOverBand()` 只做还原 | `GlassDockController` | 负边距/padding/补铺全停 |
| 删「pill = 原生底栏高（≤96dp）」 | `applyGeometry` | 拼多多变高、抖音/淘宝遮结算栏与评论框 |
| 新增 `suppressChromeStructural()` | `GlassDockController` | 逐层清外壳背景（照 DouyinAdapter.suppressNativeBottomChrome） |
| 新增 `adjustTaobaoCart()` | `GlassDockController` | 淘宝购物车结算栏排在玻璃上方 |
| 新增 `xianyuShell()` / `suppressXianyuChrome()` / `xianyuTapDirect()` | `GlassDockController` | 闲鱼点一次弹两次 + 外壳底色 |

### 闲鱼（照 XianyuAdapter / XianyuNavigationState 搬）

- shell 定位：向上找 `id_indicator` 或 `com.taobao.idlefish.maincontainer.MainNavigateTabIndicator`
- 压制：`shell.alpha = 0`、elevation/translationZ 归零，
  `home_indicator_root` / `indicator_item_container` / `indicator_bg` / `indicator_itmes` 摘 background/foreground
- 点击：index==2 → `post_wrapper`；否则 `indicator_itmes` 第 index 子 View；单次 `performClick`

### 淘宝购物车（照 TaobaoPageChrome.adjustCart 搬）

`icart_weex_root_view` 的 paddingBottom = `cartBottom - glassTopOnScreen`，
上限 45% 视口高，`clipChildren/clipToPadding = false`，离开购物车即还原。
`h.glassTopOnScreen` 由 `applyGeometry()` 写入。

### 未搬 / 未做

- LiquidTab 的渲染管线（GlassHostLayout 369KB、Miuix、RenderNode 光学层）未搬：
  它和本模块的 KernelSU 渲染派生实现不同，硬搬等于重写整个模块。
- 淘宝优惠券条 / 闪购控件调整（TaobaoPageChrome.adjustCoupon/adjustFlashSaleControls）未搬：
  用户本轮未点名，按「没说到的地方不要动」处理。
- 抖音页面规则（DouyinPageController 2760 行）未逐条搬：本模块已有自己的显隐判据，
  本轮只补了 chrome 压制与几何。
- 拼多多领券页仍整页不碰（止闪优先）。

### 验证

本地 `assembleRelease`（Gradle 9.7.1 / JDK 21 / SDK 37）通过；
versionName 0.1.73 / versionCode 73；真机未验证。

## 0.1.74（2026-12-12）

新增三个宿主。

| App | 包名 | 依据 | 底栏 |
| --- | --- | --- | --- |
| 京东 | `com.jingdong.app.mall` | LiquidTab `jd/TargetSpec.kt`（activityHints `MainFrameActivity`、idHints `tg`/`fl`、textHints 首页/逛/消息/购物车/我的、accent `0xFFE2231A`） | 五格 |
| 中国联通 | `com.sinovatech.unicom.ui` | 无参照，通用几何识别 | 五格（首页/服务/发现/商城/我的） |
| 中国电信 | `com.ct.client` | 无参照，通用几何识别 | 五格（首页/服务/商城/消息/我的） |

同步点：`Hosts`（常量 / ALL / LABELS / tabs / tabLabels / accent / categoryOf / sortKey /
desc / shortName）、`HostIcons.byHost`（京东 HOME·VIDEO·CHAT·CART·PERSON；
联通 HOME·LIST·DISCOVER·BAG·PERSON；电信 HOME·LIST·BAG·CHAT·PERSON）、
`app/resources/META-INF/xposed/scope.list`（18 行）、清单 `queries` 与 `xposedscope`。

三家自动继承 0.1.73 的统一路线：只压原生底栏像素、页面零改动、结构化清外壳 chrome。

验证：本地 `assembleRelease` 通过；`module.prop` = 0.1.74 / 74；
包内 `scope.list` 18 行且含三家包名；签名同上一把（34d880…e37d）。真机未验证 ——
三家底栏的真实文字 / 格数 / 图标形状需要装上确认。

## 0.1.75（2026-12-12）
用户第 1、2 条（第九次问「为什么老是不搬完」）。这次先查了「到底搬了几家」：
`LiquidTabHosts.apply()` 只有 PDD / XIANYU / YT / DOUYIN / TAOBAO / FANQIE 六家，
用户点名的九家里 **XHS / TIEBA / ALIYUN / TELECOM / UNICOM 五家从未进过移植层**。

改动：
1. `LiquidTabHosts` 新增 `genericHost()`（五家共用）：
   - `zeroNavInsets()`：照 `xhs/XhsAdapter.kt#prepareContentForInstall`，把 `android.R.id.content`
     的 navigationBars inset 置 0（只动这一种，状态栏/IME 不碰），宿主自己把内容铺下去。
   - `stretchChain()`：照 `tieba/TiebaNativeChrome.kt#removeTiebaNativeTabInset`，
     沿底栏祖先链拉满（paddingBottom/bottomMargin/height），**只在几何签名变化时做一次**，
     避免每轮改布局喂出重排回环（这是前几版「改→闪→回退→底色回来」的死循环根源）。
   - 内容补高只动「底栏上面那个兄弟」，不会再把顶部控件挤走。
2. `Hosts.hasLiquidTabRules()` 补进这五家（否则 maintain 根本不会调 apply）。
3. 抖音：控件抬升基准从「底栏上沿」改为「玻璃上沿」（`LiquidTabDouyin.glassTopWindow`，
   由 `GlassDockController` 每 2 tick 写入）。日志证据：玻璃 top 2538 / 底栏 top 2613。
4. `onLeaving()` 抖音直接 return，去掉「提前收 → 自愈」那一闪。

验证：javac（android-35 + Xposed API 82）全量通过，改动文件零告警级错误。
未验证：无真机，观感与是否真的透需要用户装上确认。

## 0.1.76（2026-12-12）

用户 9 条，逐条落到代码：

1. 百度贴吧回 0.1.70：退出 0.1.75 的通用移植层（`isGenericHost` / `hasLiquidTabRules` 去掉 XHS/TIEBA），
   并重新走 0.1.70 的让位入口。
2. 淘宝回 0.1.71：`LiquidTabHosts.taobao()` 恢复 `selectedIndex(bar) != 3` 门票；
   停用 0.1.73 在 `GlassDockController#adjustTaobaoCart` 里的第二份同功能实现（重复写 padding）。
3. 闲鱼回 0.1.70：恢复让位（`zeroBarHeight` + `takeOverBandLegacy`）。
4. 小红书回 0.1.70：同上，且不再进 0.1.75 的 inset 归零 / 窗口链拉伸。
5. 京东只有 3 格：`Hosts.forcedTabs()` 固定 5 格补齐；`refreshTabs` 按补齐格数画；
   点击按 `tabMap` 长度转发比例；`fixedLabels` 补京东五项文案。
6. 阿里云盘 / 中国电信 / 中国联通 / 番茄小说 底色：电信/联通进 `bandHardClear` + `stripGuard`；
   `SelfMask.stripGuard` 允许「只装底栏的包装容器」（≤4 子 View、高 ≤1.4×底栏）参与摘背景。
7. Spotify 全删：常量 / ALL / LABELS / tabs / tabLabels / accent / category / desc / shortName /
   HostIcons / scope.list / queries / xposedscope / module.prop，现 17 个宿主。
8. 抖音：删掉我们那份 `LiquidTabDouyin.java`（1033 行）；把 LiquidTab 的
   `DouyinPageController.kt` / `DouyinControlMarginGuard.kt` / `DouyinFeedCornerMasks.kt`
   逐字节拷进 `src/io/github/offlineglass/hook/adapters/douyin/`，用 `DouyinBridge.kt` 调它
   （对方是 `internal`，Java 直接调会撞 Kotlin 的字节码改名），并照 `DouyinAdapter` 把
   `suppressNativeBottomChrome` 原样接上。我们自己的抖音适配全部删除：
   splitPlus / fixedLabels / splitLabels / stripGuard / LiquidTabPort / 显隐特判 / 扇贝相机键。

验证：Gradle 9.7.1 + JDK21 + SDK37 编过 debug 与 release；三份抖音源码与上游 `diff` 完全一致。

## 0.1.77（2026-12-12）

用户三条：①抖音「搬过来了却没效果」②闲鱼 消息 / 我的 tab 底色回到 0.1.69 ③抖音之外，闲鱼中间「卖」点不动。
本轮只动这三条相关的地方，玻璃参数 / 图标 / 作用域（17 家）一行没碰。

### 1. 抖音：控制器被真正驱动起来
- 新增 `DouyinBridge` 的每帧入口：挂宿主窗口 `OnPreDrawListener` → `DouyinPageController.update`。
  上游是 `GlassHostLayout#onPreDraw` 每帧调（`DouyinNavigationState:72`），我们以前只有
  `LiquidTabPort.maintain` 里 400ms 一次（`POLL_MS=200`、`tick%2`），抖音每帧的动画写入追不上。
  控制器内部 32ms 节流不变。
- 高度语义修正：控制器算 `clearanceTop = root.height - barHeightPx`，上游传
  `glassHostHeightPx()`（配置的玻璃高度）。我们以前传 `origBarH`（原生底栏，矮 20~30px）。
  现在 `GlassDockController` 每轮把 `h.glassTopOnScreen` 写进桥接层，桥接层按
  「窗口底 − 玻璃上沿」折算，越界（不在屏幕下半截）才退回底栏高度。
- 日志：`Dock:抖音控制器已挂上每帧回调` / `Dock:抖音控制器 清除线=Npx 屏高=… 玻璃顶=…` 変化时一条 /
  每 150 次泵一条心跳 / 异常 `warnOnce` 一次。为此 `Glass` 新增 `logPublic` / `warnOncePublic`
  （`log` / `warnOnce` 是包内可见的，`io.github.offlineglass.*` 的 Kotlin 调不到 —— 这也是以前整段静默的原因）。

### 2. 闲鱼 消息 / 我的 底色
真因：0.1.76 让闲鱼回到 `zeroBarHeight` 后，`applyZeroBar` 每轮把底栏 `lp.height` 写成 0，
`LiquidTabHosts.xianyu()` 里 `st.nativeRow.getHeight()` 与 `bar.getHeight()` 都是 0 →
`if (reserve <= 0) return;` 直接返回，`releaseXy()` 全套（Flutter 视口 −底栏高、页根 padding
归零、首页列表边界下延）一次没跑。0.1.69 能去底色，是因为那版底栏还有真实高度。
- 修：`xianyu(act, bar, origBarH)` 增加原高度入参，`reserve` 依次取 nativeRow → bar → origBarH → 56dp。
- `releaseXy` 的 padding / bottomMargin 比较加 2px 容差（归零值常有 1~2px 误差）。
- 新增日志 `Dock:闲鱼占位高度=Npx（原生底栏 … / 归零前 …）`。

### 3. 闲鱼中间「卖」
真因同 2：底栏压扁后只在壳子树里找 `post_wrapper` 拿不到 → 返回 false → 落到
「按原生格子点中间那一格」，而发布键不在格子里，于是什么都不发生。
- `xianyuTapDirect`：壳里找不到 → 从 `bar.getRootView()` 整棵树里找；
- 命中后 `performClick`，返回 false（宿主挂的是 `OnTouchListener`）时补一次本地坐标 DOWN/UP；
- 仍认不到 → `xianyuFloatingTap()`：从根视图往「卖」那一格中心发一次（底栏压成 0 高时用
  `barOrigH` / `barZeroBottom` 折算位置），交给宿主自己的命中检测。依旧只发一下。

### 验证
- 本地 `gradle assembleRelease`（Gradle 9.7.1 / JDK 21 / SDK 37）通过。
- versionName 0.1.77 / versionCode 77 / module.prop 同步；签名与 0.1.76 同一把（可覆盖安装）。
- **未做真机验证**：抖音控件抬升与铺底、闲鱼两页底色、「卖」的实际响应都要装上确认。
  抖音现在有日志可查：`Dock:抖音控制器 清除线=…`（没有这条 = 桥接没被调到）。

## 0.1.78（2026-12-12）

用户两条：①拼多多底色回到去掉的那一版 ②「错过等一年」那一页一直闪。

### 1. 底色
- `Hosts.bandHardClear` 加入 PDD：按几何认「和底栏同框、整宽、带底色」的层，只摘背景。
- `Hosts.bandColorFix` 加入 PDD：放行「只装着底栏的包装容器」（≤4 子 View），只摘背景 drawable。
- 两条都不动子 View / 不改布局，避免喂 RN 页面重排。

### 2. 「错过等一年」一直闪
真因：冻结只挡了 200ms 轮询那一路（`maskBandLayers` 里的 `couponFrozen`），
**没挡 `onPreDraw` 里的逐帧守卫**。`SelfMask.stripGuard` 每两帧按几何把底栏那一带
整宽薄层背景摘一次；这一页是 RN 渲染、每帧重建实例 → 摘一次宿主重绘一次 = 一直闪。
- 修：`stripGuardOn()` 对「拼多多 + 领券页」直接返回 false，冻结覆盖到逐帧守卫。
- 冻结判据加固（原来只认文字含「券」，读不到退 `shownSelected == 3`，而那是聊天）：
  ① 选中格文字含券/领券 ② 五格第 3 格（下标 2）③ 页面出现「错过等一年」文案（1 秒探测一次，600 节点预算）。
  冻结日志带上判据来源。
- 领券页也不再走 `pullContentUnder` 铺底（改边距 = 重排 = 闪）。

### 验证
- 本地 `gradle assembleRelease` 通过（aapt2 走 `tools/aapt2-qemu/aapt2` 的 qemu 包装）。
- 0.1.78 / versionCode 78，签名同 0.1.77。
- 未做真机验证：其它页面的底色、领券页是否真的不闪，都要装上确认。日志关键字：
  `Dock:拼多多领券页已整页退回原生（…；判据=…）`。

## 0.1.79（2026-12-12）

用户追问「底色你恢复到 0.1.69 了？」—— 复核后确认 0.1.78 那一条对拼多多是空转：

- `maskBandLayers` 里 `Hosts.minimalSweep(pkg)`（= 拼多多）先 return，只做
  `clearBarSelfBg` / `clearBarHairlines` / `killBandLeaves`；
- `killBandHard` 的两个调用点都在这个 return 之后 —— 把 PDD 加进 `bandHardClear` 没有任何效果。

修：在 minimal 分支里补
`if (h.tick % 5 == 0) { killBandHard(h, bandP, sw0, sh0); clearBottomBandBgs(...); }`
（1 秒一次，只摘背景，不动布局 / 子 View）。领券页由 `couponFrozen` 在前面整页返回。

未验证：真机上拼多多各页底色是否真的去掉、领券页是否还闪。

### 0.1.79 补充（用户：「0.1.69 是解决底色了的」）

翻 0.1.69（65ab83f）源码对比确认：
- 0.1.69 的 `minimalSweep` 里也含拼多多，`bandHardClear` 也不含它 —— 所以底色**不是**清扫解决的；
- 0.1.69 拼多多走的是 `takeOverBand` 里的「按页铺一次底」：`pullContentUnder(h.bar, h, true)`
  （0.1.56/0.1.57 的做法），内容层铺到底栏下面 → 底栏那一带是真像素；
- 0.1.73 撤掉让位后，这段只剩在 `takeOverBandLegacy`（只有 `legacyLayout` 四家进得去），
  拼多多从那一版起**一次都没跑过** —— 这就是底色回来的真因。

本版：
1. `takeOverBand` 对拼多多直接调 `pddTakeOverBand()`（0.1.69 原样：pageKey + 1200ms 节流 + navStripPerPage，领券页跳过）；
2. `LiquidTabHosts.pdd()` 开头补 `suppressPddChrome(frame, bar)`：bar alpha=0 / bg / tint / foreground 全摘，frame 及其父层背景摘掉；
3. 0.1.78 的 `killBandHard` / `clearBottomBandBgs` 真正接进 minimal 分支（之前那条分支提前 return，名单改了等于没改）；
4. 逐帧守卫对领券页停跑（止闪），冻结判据三条。

## 0.1.80（2026-12-12）

用户：「核对一下拼多多有没有回退到 0.1.69 的逻辑」。逐句对完（0.1.69 = 65ab83f）：

- `pullContentUnder(force=true)` 本体：两版**逐字节相同**（6003 字符，diff 空）。
- `restoreLayoutPulls` / `pddPageKey` / `navStripPerPage` 的调用参数：一致。
- 差两处，都在拼多多这一条路上：

1. **视频格拦截**。0.1.69 的 `takeOverBand` 顶部有
   `hidesInVideo(pkg) && onVideoTabOf(pkg,h) → restoreContentPull + return`；
   0.1.79 只把 PDD 分支搬进了 `takeOverBand`，这道拦截留在了 `takeOverBandLegacy`，
   拼多多进不去 → 多多视频页被铺底、画面被拽长。已在 `pddTakeOverBand` 开头补回，
   并清 `pddPulledOnce`（退回首页常常是同一个 pageKey，不清账就不补）。
2. **还原顺序**。0.1.69 每 4 拍先 `restoreLayoutPulls` 再判断铺不铺；还原会把
   `contentPulled` 清成 false，而 `pddPulledOnce` 已是 true → 铺一次就被还回去、再也不补。
   0.1.80 明确**不**照抄：拼多多不进那条还原，只在视频格 / 领券页（`restoreCouponPage`）还原。

改：`GlassDockController.pddTakeOverBand`（+15 行）+ 两处注释；版本号 0.1.80 / 80。
未做真机验证。

## 0.1.81（2026-12-12）

用户实测：0.1.80 装上，拼多多底色还在。复盘 0.1.80 的说法，两处话说满了：

1. 「完全回退到 0.1.69」—— 只核对了铺底那一条路径（`pullContentUnder` 逐字节相同），
   清扫 / 遮罩 / 外壳压像素这些 0.1.69→0.1.80 全改过，没有逐条对齐，不能算完全回退；
2. 更要紧的是：`pullContentUnder` 只是给内容层套负 `bottomMargin`，宿主每次重排都会写回。
   `pddPulledOnce` 一旦为 true，同一页就不再补 —— 从 0.1.56 到 0.1.80 的「铺一次」
   都是铺上几帧后静悄悄失效。0.1.69 里那条 `restoreLayoutPulls → 判断铺不铺` 的顺序
   让这件事更彻底（铺一拍就被还原）。

改（`pddTakeOverBand`）：
- 每轮 `reapplyContentPull(h)`：只在值不同时写 `setLayoutParams`，不重排、不闪；
- `!contentPulled` 时按 1.2 秒节流重试铺底（内容层被换新 / 上次没铺成都能自愈）；
- 新增 `pddDiagAt` / `pddPullFailLogged`：10 秒一行 `拼多多铺底状态 已铺=… 记账层数=…`，
  铺不成单独报一行。

版本 0.1.81 / 81。未真机验证，等日志。

## 0.1.82（2026-12-12）

用户三条：①错过等一年/消息/个人中心底色「出现一下再消失」；②点多多视频 Dock 该消失、
翻视频保持消失、只有返回才回来；③一起改完再发行。

改：
1. `pddVideoLockStep` 状态机（进锁 / 读不到保持 / 明确回到别的格连续 2 拍才解锁 /
   进锁 800ms 不看解锁条件）；锁定期内不喂 `noteFlip`，熔断不会再放回 Dock。
2. `SelfMask.stripGuard(..., everyFrame)`：拼多多每帧扫（同帧摘），别家仍隔帧；
   同时给「允许容器」加回 `band.top - topSlack` 的上沿限制。
3. 撤回 0.1.78「错过等一年页停逐帧守卫」：录屏实测 127 帧显示那一页在守卫停着时
   仍 15~30Hz 整页翻（彩色 34% ↔ 0%），所以频闪不是守卫造成的；恢复守卫才有底色可摘。
4. 新增 `bandPaintState()` 探针（10 秒一行）：bar alpha / bar 背景 / 父层 / 祖父层 / rootSunk，
   用来定位那条「恒定纯白」。

未做真机验证。日志关键字：`Dock:多多视频 —— 进入即锁定隐藏`、
`Dock:多多视频 —— 已回到第 N 格`、`Dock:拼多多铺底状态 …`。

## 0.1.83（2026-12-12）

用户：「先确保闪没了，然后底色也要去除」。20:57 日志给出两条硬证据：

1. `底栏底色摘掉 底栏硬扫·容器 YogaLayoutV8 1280x159` 每 2~5 秒重来 —— 我们在摘 RN 节点的背景。
   Yoga 节点样式在 JS 线程，摘了会被重新套回来，而 RN 页整块提交 → 整页重绘 →
   录屏里 15~30Hz、每帧 ~45% 像素在变的频闪。
   修：`isProtected` 加 `yoga` / `react` / `hippo`。
2. `页=IsoOverlay` + `已铺=true` 但底色还在 —— 铺底选中了覆盖层，不是内容层。
   修：跳 `overlay` 类名；优先只认子树里有滚动容器的那块（`hasScrollableIn`）；
   补边距 400ms 节流（RN 页每帧写布局=每帧重绘）。

版本 0.1.83 / 83。未真机验证。

## 0.1.84（2026-12-12）

用户：「还是闪，而且底色偶尔会去不掉，去掉底色太慢了」。21:07 日志两条证据：

1. `底栏硬扫·容器 YogaLayoutV8` / `底部整宽底色 YogaLayoutV8` 仍在刷 —— 0.1.83 只保护了 stripGuard，
   killBandHard 与 clearBottomBandBgs 另有各一份实现。
   修：`SelfMask.rnLike()` 接进这两条路径。
2. `内容铺到底栏下面 … 第 1 层` 每 2~5 秒重来 —— 宿主换掉内容容器 → 重新铺 → relayout → 整块重绘。
   修：同一页最多铺 3 次，之后停手等换页。

版本 0.1.84 / 84。未真机验证。

## 0.1.85（2026-12-12）

21:15 日志：RN/Yoga 那几条已消失，只剩 `拼多多底栏外壳背景已摘 MainFrameContainerView`
每 1~3 秒重来。判定：摘整页大容器的背景 → invalidate → 整页重绘 → 剩下的闪；
而且摘掉露出白底、宿主写回变深 → 底色忽有忽无。

修：`suppressPddChrome` 不再摘 frame 及其父层背景，只压底栏自己。

版本 0.1.85 / 85。未真机验证。

## 0.1.86（2026-12-12）

用户点名参照实现 LiquidTab（big-dictator/LiquidTab）的拼多多。读过它的
`adapters/pdd/PddNavigationState.kt` + `PddAdapter.kt` + `TargetSpec.kt`：

- 它**不做任何页面背景清扫**；只压 PddTabView（alpha/bg/tint/foreground），
  外壳 MainFrameContainerView 不碰；
- 主内容只在 index 2（大促狂降价）/ 3（聊天）改成 MATCH_PARENT + bottomMargin 0，切走还原；
- `retainNavigationWhenNativeRowHidden(selectedIndex) = selectedIndex == HOME_INDEX`；
- 背景采样只取 mainContent；图标是自己截的原生位图。

我们的问题就是「一直在扫」：三条路径给 RN 节点摘背景 → 整块重绘 → 闪；铺底每次 relayout → 又闪。

改（0.1.86）：拼多多全部清扫关闭；pddTakeOverBand 不再铺底，改 pddContentInset（2/3 格让位一次）；
显隐加「原生底栏不在原位时只有首页保留」。

版本 0.1.86 / 86。未真机验证。

## 0.1.87（2026-12-12）

21:28 日志：`内容让位 开(2/3) ↔ 关(4/1)` 每 1~2 秒翻一次，`shownSelected` 抖动。
后果：每次翻转 = setLayoutParams + 2×requestLayout = 整页重绘（闪），让位也存不住（底色回）。

修：照 LiquidTab `PddAdapter.usesCommittedSelection` 加「稳定选中格」（连续 3 拍同值才认）
+ 两次改动间隔 ≥1.2s。

版本 0.1.87 / 87。未真机验证。

## 0.1.88（2026-12-12）

0.1.87 的「连续 3 拍同值」仍不够：21:29 日志里 shownSelected 0/2/3/4 乱跳，让位跟着开/关。

改：让位改成一次性幂等（找到就设 MATCH_PARENT + bottomMargin 0 + paddingBottom 0，
之后只在值不同时写，不还原、不看选中格）。多多视频判据改 name-only。

版本 0.1.88 / 88。未真机验证。

## 0.1.89（2026-12-12）

21:41 日志：`内容让位 … 只做这一次` 8 秒内打了 5 遍 —— 宿主每 2 秒写回布局，我们每 2 秒重写，
每次都是一次整页重绘。另有一条 `Dock 收起（…不在首页（第 1 格））` 是 0.1.86 那条判据误收。

改：让位按实例记账（WeakHashMap，一个容器只写一次，宿主改回也不再抢）；撤回「不在首页就收」；
恢复 10 秒探针并带上玻璃采样状态（stateNote：有帧/无帧、亮度、上移级数、是否已放弃）。

版本 0.1.89 / 89。未真机验证。

## 0.1.90（2026-12-12）

21:50 日志：`采样=无帧 亮度=255 说明=换区域 1280x468 / 1280x429` 交替。
判定：采样区每拍抖动 → setRegion 反复 releaseBitmaps + force → 永远采不到帧 →
玻璃画回退色（纯白）= 用户看到的「底色」。不是页面底色摘不干净。

修：setRegion 加容差（位置 <3px、尺寸 <8px 视为未变）。

版本 0.1.90 / 90。未真机验证。

## 0.1.91（2026-12-12）

21:55 日志：`采样=无帧 说明=换区域 1280x429` 一直不变成 ok —— 采集从未跑过。
查代码：pump() 只有 WxDockController 在调，原生宿主无人驱动 capture() →
玻璃永远无帧 → 画回退色 #EFF1F5（近白）= 用户看到的「底色」。

改：tick 里对原生宿主调 pump()；pump() 在无帧时强制采一次（静态页 drawCount 不变）。

版本 0.1.91 / 91。未真机验证。

## 0.1.92（2026-12-12）

22:02 日志：第一次 `采样=有帧 亮度=39 说明=ok`（1280x468），15 秒后变 `无帧 说明=换区域 1280x429`。
采样区底边在 468/429 间跳，每次跳都 releaseBitmaps + uiValid=false → 已采的帧被扔掉 → 回退白。

改：setRegion 不再扔位图；只差底边且 <60px 的抖动忽略、钉住旧值。

版本 0.1.92 / 92。未真机验证。

## 0.1.93（2026-12-12）

22:08 日志：`采样=有帧 亮度=39 说明=ok` 稳定 30 秒 —— 帧保住了，但采的是一片深色（外壳 #1a1a1a）。
原因：noteFrameFlatness（纯色就上移取景）只挂在 captureLive 回调里，画树路径没调用。

改：capture() 末尾调 noteFrameFlatness()，note 带「取景上移 N」。

版本 0.1.93 / 93。未真机验证。

## 0.1.94（2026-12-12）

用户：0.1.92 帧稳了但还在闪。判定：闪来自采样方式 —— content.draw(软件 Canvas) 会让
带硬件图层的 RN 页整块重绘，采一次闪一次。

改：拼多多改窗口直采（PixelCopy），取景上移一个底栏高度；修 setWindow 在 active 下不重启 liveTick 的 bug。

版本 0.1.94 / 94。未真机验证。

## 0.1.95（2026-12-12）

实测截图：底栏背后已经是页面自己的深色（没有白带），所以「底色」= 页面被重建时那一帧浅色空页。
最后一处每拍动页面的操作是 navStripPerPage（每 3 拍摘背景 + 补让位），参照实现没有这一步。

改：navStripPerPage 对拼多多直接 return。至此拼多多整条路「一个字节都不动」。

版本 0.1.95 / 95。未真机验证。

## 0.1.96（2026-12-12）

用户：只有首页去除了底色。根因：captureLive 只应用 autoShift，漏了 shiftY ——
0.1.94 给拼多多设的取景上移一直没生效，采的还是底栏那一条（纯色）。

改：窗口直采取景 = autoShift + shiftY。

版本 0.1.96 / 96。未真机验证。

## 0.1.97（诊断版，2026-12-12）

用户指出「几个小时了还没明白闪是什么」。停止修修补补，做一次对照：
拼多多只保留 bar alpha=0 + 静态玻璃；停掉让位、采样、逐帧压、导航条补给、所有摘背景。

判定：还闪 → 与清扫/采样无关；不闪 → 范围锁在采样/逐帧压，逐个加回。

版本 0.1.97 / 97。

## 0.1.98（2026-12-12）

用户：「那个仓库底色也去除了，也不闪，你不能照它的做？」。查实：SDK31+ 我们本来就走
「实时画进玻璃画布」（painter），但每帧画整棵内容树 → RN 页掉帧闪。

改：painter 先 clipRect 到玻璃矩形；恢复内容让位（0.1.97 诊断版关掉了）。

版本 0.1.98 / 98。未真机验证。

## 0.1.99（2026-12-12）

0.1.98 止闪（painter 每帧重画整页 → clipRect）。底色仍在：那几页列表没铺到底栏后面。
改：painter 对拼多多取景上移一个底栏高度（纯取景，不动页面）。

版本 0.1.99 / 99。未真机验证。

## 0.1.100（2026-12-12）

用户：首页也取不到背景了。原因：0.1.99 对首页也上了取景上移。
改：按投票取多数的格子判定，首页(0) 不上移，其它格(>=2) 上移。

版本 0.1.100 / 100。

## 0.1.101（2026-12-12）

用户：dock 也取不到背景了。原因：取景位移 276px > 玻璃高度 → 可见区域落到内容上方，画空。
改：位移归 0；状态行加 insets 几何（主内容底 / 底栏上沿 / 是否覆盖）。

版本 0.1.101 / 101。

## 0.1.102（2026-12-12）

日志坐标：主内容 h 2620→2395，底 2772→2547 —— 宿主改回高度，只盖住底栏 51px。
0.1.89 的「一个实例只写一次」导致不再补 → 底色回来。

改：去掉一次性限制，每轮发现不对就补（幂等写）。

版本 0.1.102 / 102。

## 0.1.103（2026-12-12）

用户：底色能去了，但顿一下才去、不闪、要把透明度恢复。
改：让位每拍确认（原来 4 拍一次）；painter 画完内容后叠薄雾面（深 8% 黑 / 浅 10% 白，只 PDD）。

版本 0.1.103 / 103。

## 0.1.104（2026-12-12）

用户：玻璃能不能恢复到以前那种。撤掉 0.1.103 的雾面叠加（那是我自己加的），玻璃回到 0.1.98 观感；
保留让位每拍确认（去延迟）。

版本 0.1.104 / 104。

## 0.1.105（2026-12-12）

用户：底色消失还要快一点。让位从 tick（200ms）搬到 onPreDraw（每帧），
延迟降到一帧；写入仍是「值不同才写」。

版本 0.1.105 / 105。

## 0.1.106（2026-12-12）

用户：玻璃还是不透明。原因：0.1.97 关了拼多多背景采集，只剩 painter；RN 页 content.draw 静默失败 →
层空 → 玻璃显示表面色。改：接回窗口 PixelCopy（位移 0），painter 与位图双路。

版本 0.1.106 / 106。

## 0.1.107（2026-12-12）

用户：以前 painter 能画上背景，别用会影响闪/底色的那条。撤回 0.1.106 的 PixelCopy，
拼多多只走 painter（实时画 + 裁剪）+ 每帧让位。

版本 0.1.107 / 107。

## 0.1.108（2026-12-12）

用户：还是获取不到背景。加诊断：painter 调用次数/失败次数进状态行。

版本 0.1.108 / 108。

## 0.1.109（2026-12-12）

日志 `画=8/失败0` 但玻璃纯色 → content.draw 静默失败。改为画 h.pddMainContent（照参照实现），
退回 content 兜底。

版本 0.1.109 / 109。

## 0.1.110（2026-12-12）

用户：以前的获取背景方法能不能用。可以 —— 以前就是位图采集（日志里 采样=有帧 亮度=39）。
改：拼多多 painter 置空，改回 backdrop 位图；采集重新打开（setActive + pump）。

版本 0.1.110 / 110。

## 0.1.111（2026-12-12）

用户：所有软件 dock 都取不到背景。原因：0.1.98 的 clipRect 是全局的，只在拼多多验证过。
改：裁剪只对拼多多生效。

版本 0.1.111 / 111。

## 0.1.112（2026-12-12）

用户要求：拼多多不要走通用路径。新增 PddPolicy.java，把拼多多的所有决策点集中到一处
（painter 与否、裁剪、画源、背景采集方式、让位、清扫跳过、alpha 节奏、取景位移）；
通用路径里 17 处内联判断全部改为询问 PddPolicy，行为不变。

版本 0.1.112 / 112。

## 0.1.113（2026-12-12）

用户要求：把所有软件分开。第一步落地：引入 HostPolicy / HostPolicies 注册表，
拼多多策略独立成 PddHostPolicy；通用路径 19 处内联判断改为询问策略，行为不变。

版本 0.1.113 / 113。

## 0.1.114（2026-12-12）

用户：为什么拼多多不能像闲鱼那样透明。差别是闲鱼走 painter 实时绘制，拼多多被我改成位图。
改：PddHostPolicy.usesPainter=true（画 mainContent），bitmapBackdrop=false。

版本 0.1.114 / 114。

## 0.1.115（2026-12-12）

用户：怎么还是获取不到背景，和闲鱼还有什么差别。差别只剩 clipRect。
改：PddHostPolicy.clipPainter=false，与闲鱼完全一致。若闪回来，再按玻璃窗口矩形重算裁剪。

版本 0.1.115 / 115。

## 0.1.116（2026-12-12）

用户：又闪了，哪个改动引起的。是 0.1.115 去掉 clipRect。painter 在这家两头不讨好（不裁=闪，裁=空）。
回到位图路径（0.1.110~113 实测有背景且不闪）。

版本 0.1.116 / 116。

## 0.1.117（2026-12-12）

用户：有个屁的背景。真因：位图模式无条件 setWindow → 窗口 PixelCopy 把玻璃自己拍进去。
改：仅 SDK<31 才走窗口直采，其余走画内容树（排除玻璃层）。

版本 0.1.117 / 117。

## 0.1.118（2026-12-12）

用户要求：保持背景的同时解决闪。
改：拼多多回到 painter（硬件画，不重绘页面）；裁剪按 windowRect(bar)（窗口坐标），
修掉 0.1.114 裁错导致「没背景」；用 painter 时不再 pump 位图采集。

版本 0.1.118 / 118。

## 0.1.119（2026-12-13）

用户：每个软件都独立。第一家搬拼多多：10 个 pdd* 方法从 GlassDockController 移到 PddDock.java，
纯搬迁不改行为；PddDock 自带 windowRect；通用类只剩接管/量几何/画玻璃。

版本 0.1.119 / 119。

## 0.1.120（2026-12-13）

拼多多最后两处通用类分支（videoTabByNameFirst / popupSlot）改走策略；
GlassDockController 里 Hosts.PDD.equals 归零。

版本 0.1.120 / 120。

## 0.1.121（2026-12-13）

用户选方案 A：背景保留、闪基本消失。让位从「每帧确认」降为低频：
未覆盖持续 800ms 才补一次，补完 1.5s 内不再写；onPreDraw 调用整段删除。

版本 0.1.121 / 121。

## 0.1.122（2026-12-13）

定论：闪 = painter 把页面实时画进玻璃。0.1.98 不闪是裁错了没画。
拼多多回位图路径（0.1.117 配置）+ 0.1.121 低频让位。

版本 0.1.122 / 122。

## 0.1.123（2026-12-13）

方案 A 落地：拼多多关闭所有画面采集（painter/位图/pump），玻璃用自身磨砂色；
让位恢复每拍即时确认。这是实测不闪的稳定态，代价是玻璃不透内容。

版本 0.1.123 / 123。

## 0.1.124（2026-12-13）

用户要求做 GPU 纹理改造。painter 改为 RenderNode 显示列表缓存：
内容变化（getDrawingTime 变化）才重录，其余帧只 drawRenderNode。
SDK<29 或异常时退回直接绘制。

版本 0.1.124 / 124。

## 0.1.125（2026-12-13）

RenderNode 缓存仍闪 → 结论：把宿主页面画进玻璃这件事本身就会让拼多多整页重绘。
退回方案 A（不采画面、磨砂玻璃、让位即时）。透内容与不闪二选一，定稿。

版本 0.1.125 / 125。

## 0.1.126（2026-12-13）

用户反馈 0.1.124「有内容没底色」，只剩闪。给 RenderNode 重录加 600ms 节流。

版本 0.1.126 / 126。

## 0.1.127（2026-12-13）

换方法：拼多多玻璃自身半透明（≤55%），不做任何采样/绘制。靠窗口合成透出页面。
不重绘 → 不闪；代价是没有磨砂模糊。

版本 0.1.127 / 127。

## 0.1.128（2026-12-13）

0.1.127 的 55% 不透明度把图标也变透明了，撤销。
改用低频位图采集（每 2 秒一次）提供背景；闪约 0.5Hz，画面最多旧 2 秒。

版本 0.1.128 / 128。

## 0.1.129（2026-12-13）

0.1.128 低频位图无画面且偏灰；0.1.127 的 55% 让图标变淡。两者撤销，回到 0.1.123 稳定态。
透出内容需改 IsoOverlay（表面/图标分离 + 纹理采样），另行安排。

版本 0.1.129 / 129。

## 0.1.130（2026-12-13）

用户要求把让位速度改回 0.1.105（每帧 onPreDraw 确认）。策略加 insetInPreDraw，
拼多多 true；contentInset 仍只在值不同时写布局。

版本 0.1.130 / 130。

## 0.1.131（2026-12-13）

照 LiquidTab：RenderNode 只录一次 + 挂 GPU 模糊效果 + 每帧只重放。
替代之前「每帧重画页面」的做法。

版本 0.1.131 / 131。

## 0.1.135（2026-12-13）

按页分流：错过等一年那页不画内容（不闪）；其余页走闲鱼的直接绘制（无 RenderNode/裁剪/effect）。
多多视频保持状态机隐藏。

版本 0.1.135 / 135。

## 0.1.152（2026-12-13）

腾讯先锋按 0.1.55 恢复：原样搬 takeOverBand55；删掉所有单独改动；比对出的唯一多余步骤
suppressChromeStructural 对该家跳过。

版本 0.1.152 / 152。
