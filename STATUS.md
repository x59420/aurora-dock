# Aurora Dock 状态

## 当前版本
**0.1.6（versionCode 7）**，包名 `com.aurora.dock`，签名沿用同一把 keystore（SHA-256 34d880…e37d）。

## 这一版改了什么（0.1.6）

### 一、宿主清单：删五个 Compose 宿主，加六个
- 删：Play 商店 / X / Threads / GitHub / Spotify（整屏 Compose，底栏不是 View，
  虚拟底栏取不到真图标、和原生永远对不上）；
- 加：小红书 / 闲鱼 / 淘宝 / 拼多多 / 得物 / 百度贴吧 —— 都是原生 View 底栏，走几何识别。
- 现在十个宿主：微信、QQ、Instagram、YouTube、小红书、闲鱼、淘宝、拼多多、得物、百度贴吧。
- `Hosts.java` 是唯一清单：设置页 / `scope.list` / `xposedscope` / `queries` 全部按它对齐
  （后三处是静态文件，加宿主时手动同步，已写进 README）。
- **升级安装时新加的宿主自动勾上**：`DockPrefs` 记一份「上次的宿主清单」，
  旧清单里没有的包按新增处理加进启用集合；用户自己关掉的不会被重新打开。

### 二、YouTube / Instagram 挂上就收（用户报「这版直接不显示」）
根因是**基线时机**：装上那一刻底栏常常还没布局（尺寸 0），`captureBaseline` 量出来是空的，
于是首页自带的整层 FrameLayout 被 `barCoveredByFullPage` 当成「整屏页面盖上来」，
挂上 400ms 就收掉。
- 基线改成**懒测量**：底栏有尺寸后补量一次（`baselineReady`），没量到就不跑遮挡判据；
- `barCoveredByFullPage` 跳过基线层；
- 再加一条硬要求：盖上来那层必须真画了东西（SurfaceView/TextureView 或实底），
  透明空容器不算 —— YouTube / Instagram 首页就是这种透明大容器。

### 三、Instagram 底栏节点乱切
分页把下一页摆在 `x = 屏宽` 的位置（日志：`NestableRecyclerView 1280x657 @1280,1164`），
以前会被当成新底栏接管，玻璃拆了又装。`sameBarPlace` 现在要求节点必须在屏幕内。

### 四、微信：长按拖动时文字 / 图标没颜色
0.1.4 把「被拎起来那一颗」的取样层从主题色改成了正文色（onSurface），
宿主自己的深浅色和系统不一致时，深色玻璃上压一行深色字 → 看起来就是没颜色。
- 取样层改成 accent（微信绿）；没有 accent 的宿主才用正文色；
- 正文色不再交给主题：按宿主深浅色直接给（深 #EDEDED / 浅 #161616）；
- 主题也改成显式 Light/Dark，不再 `ColorSchemeMode.System`。

### 五、设置页 dock 拖动着色
和 App 内的 dock 用同一套规则：`contentColor` 显式给、`accentOverride` 给设置页的蓝。

### 六、QQ：点头像 / 消息列表右滑，Dock 闪一下就回来
根因：`onCoverLayer` 是个布尔，收到任何一次 `setVisibility(GONE)` 就立刻放开 ——
日志里「收起 → 3 毫秒后侧栏关闭、Dock 放回」。
- 改成**记账**（IdentityHashMap<View, 时间>）：真的在屏幕上、稳定 150ms 以上才算；
- 关掉要 400ms 缓冲，短暂闪烁不放开；0 尺寸的碎块 400ms 后自动丢弃；
- 页面根 / 含底栏的容器一律不算侧栏（避免常驻容器把 Dock 永久压住）；
- 补 `DrawerLayout.openDrawer / closeDrawer` 钩子；`pause` 时清记账。

### 七、日志里版本号永远是 0.1.2 / 0.1.3
`Glass.VER` 是手写常量，改版忘了同步。现在读模块 APK 自己的 versionName，
读不到才用常量兜底。

## 装完先看这几行
1. `入口已加载：Aurora Dock 0.1.6` —— 版本号这次一定对得上；
2. `Dock:Dock 已挂上（…）` 之后**没有**紧跟着 `Dock 收起` —— YouTube / Instagram 稳住没；
3. `QQ:Dock 收起（侧栏 / 个人中心页面在前台）` —— QQ 那一下收没收；
4. `QQ:侧栏刚关，等一帧` → `Dock 恢复显示` —— 关掉以后回来得对不对；
5. 长按拖动微信 Dock / 设置页 Dock —— 被拎起来那颗是不是高亮色。

## 还没做 / 待真机验证
- 新加的六个宿主（小红书 / 闲鱼 / 淘宝 / 拼多多 / 得物 / 百度贴吧）**没在真机上验过**：
  底栏能不能认出来、图标能不能取到、点格子切页对不对，都要看日志。
  如果某个宿主没生效，LSPosed 里搜 `底栏候选` 那一行发回来，按类名补特征就行。
- 十个宿主都要在 LSPosed 作用域里勾上；覆盖升级 LSPosed 不一定自动刷新，手勾一次再重启宿主。
