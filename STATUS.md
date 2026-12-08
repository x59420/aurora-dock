# Aurora Dock 状态

## 当前版本
**0.1.35（versionCode 35）**，包名 `com.aurora.dock`，签名沿用同一把 keystore（SHA-256 34d880…e37d）。

## 本轮（0.1.35）改了什么

只动了用户点名的四处 + README，其余一律没碰。

### 1. QQ 图标：改用用户从官方包导出的矢量
用户提供 `QQ.zip`（官方 APK `assets/tab/default_day.zip` 的 Lottie 末帧，lottie-web 渲染导出 SVG，
viewBox 0 0 58 58，8 张 = 4 格 × 选中/未选）。直接按 SVG 渲染成 384px PNG 替掉原来手推的
VectorDrawable：
- 未选中共 4 张（fill=currentColor → 渲染层着色，深浅色跟得上）
- 选中 4 张（官方 `rgb(0,153,255)` 蓝底 + 白色图案，多色 → 保留原色，不着色）
删掉旧 `ic_qq_{message,channel,contact,activity}_{line,fill}.xml`，新图为
`app/res/drawable-nodpi/ic_qq_*_{line,fill}.png`，资源 id 不变，控制器无改动。

### 2. 得物 / YouTube 图标：换成官方成套图标，不再手绘
- **YouTube**：Material Symbols（Google 官方图标集，和 YouTube 底栏同一套造型）`home` /
  `subscriptions` / `account_circle` / `add_circle` 的线框 + 实心两态；Shorts 那颗取
  官方包底栏图标本体（红色主体 + 白色播放三角 → 抠成单色蒙版，三角是挖空）。
- **得物**：官方包 `assets/iconfont.ttf` 里的字形 —— `dewu_logo`（得物字标）/ `buy`（购物袋）/
  `quanzi`（探索）/ `contact`（我），按 384px 渲染。
- 两家的 `fill` / `line` 都换成新图，`NativeAssets` 的 id 表不变。

### 3. 小红书「市集」图标 + 那条底色
- 市集那一格换成官方包原图 `res/d/index_new_store_normal|selected.png`。
- **底色去不掉的真正原因**（这次是代码级定位，不是猜）：
  `maskBandLayers` 里「小红书 / 闲鱼 / 快手」专用的 `clearBarSelfBg` + `clearBottomBandBgs`
  写在 `if (h.barCollapsed || h.contentPulled) { … return; }` **之后**，而这三家几乎每页都是
  `contentPulled = true`（日志里就是「内容铺到底栏下面」），所以这两段从来没被执行过。
  现在把它们补进铺底分支里（只摘 background / foreground，不动 alpha、不动子 View）。

### 4. 拼多多「点我领券」一直闪
除了 0.1.34 的「整屏视频判据只在多多视频那一格生效」，这一版补上另一种抖：
同一页反复「铺底 → 宿主重建内容层 → 再铺底」，每铺一次就改一次 layoutParams，页面就抖一下。
现在 4 秒内铺到第 3 次就暂停铺底 8 秒（`pullSkipUntil`），期间只保持底栏透明，页面不再抖。

### 5. README / 仓库说明
README 重写成「是什么 / 支持哪些 App / 图标来源 / 功能 / 安装 / 设置 / 已知限制 / 构建 / 目录」，
不再堆历史 changelog（历史在各版本的 commit 里）。仓库 description 同步更新。

## 已知未验证
- 仍然没有真机：以上是本地 `assembleRelease` 通过 + 产物逐项核对（版本 0.1.35 / 35、七个作用域、
  图标资源都在包里、签名同一把 34d880…）。
- 小红书底色如果还在，把设置里导出的日志发过来 —— 里面有「Dock:底栏带层 …」那几行，
  按类名能直接点杀。
