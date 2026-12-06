## 本轮（0.1.18）改了什么 —— 按用户报的八条

### 1. YouTube 进别人主页不收 / 回来后不出现 / 点评论闪退
- `Hosts.ignoresBarVisibility` 加上 YT：PivotBar 在转场里会短暂 GONE，
  日志里 12:17:09 收起 / 12:17:11 恢复 的来回就是这条。
- 新增 `pushedPageOpen()` + `Hosts.backMeansPushed`（YT / 抖音 / 快手）：
  顶部返回键（contentDescription 含 返回/back/up）或「订阅 / 已订阅 / Subscribe / 作品 / 私密」，
  连续两轮就收；认到之后保持 25 秒，并且只有「内容区回到 goodPageKey 那一页」才提前放回。
- `rememberGoodPage` 不再把二级页记成正常页（这是「回来不出现」的根）。
- `bitmapOf` 加尺寸闸：>1024 直接放弃，大的缩到 128 —— 点评论那次闪退最可能是
  认错节点后按整页尺寸建位图 OOM。

### 2. Instagram 分享面板 / 两条杠 / 导航栏底色
- `hasShareSheet` / `bottomSheetOpen` 加粘滞（`sheetHoldUntil`，2 秒）：滑动换节点不弹回。
- 底部面板高度门槛 0.25 → 0.10（loose 宿主），Reels「更多」面板不再被过滤。
- 弹层记账复位改成「这个弹层期间真的失焦过」才按焦点清；PopupWindow 不抢焦点，
  以前每一轮都被清空。
- `sweepNavStrip*` 不再跳过滚动容器里的条带层（只摘背景）。

### 3. 贴吧原生＋
- 可点判定 4 层 → 6 层祖先。
- inlinePlus 宿主新增几何兜底（方块 / 居中 / 底栏带内 / 不可点也算）。
- 内嵌＋块从 76%×60% 放大到 96%×94%，视觉上整格盖住。

### 4/6/7. 小红书 / 闲鱼 / 快手 底色
- `Hosts.forceBandClear` + `clearBandBgsUnder` 放宽：允许滚动容器里的条带层、
  允许类名像内容控件、上下界放宽到 2.4 倍底栏高、底边贴到 band.bottom。
- 没让位成功的宿主也跑这条清扫（以前只在 collapsed 分支跑）。

### 5. 拼多多
- 整屏视频：0.62/0.48 → 0.86/0.62，并要求 r.top<=0.25sh、r.bottom>=0.92sh。
- 连续 2 轮才认，认到粘 2 秒（`videoHoldUntil`）。

### 8. 抖音
- 布局监听里的「聊天页快判」只给 `Hosts.isDedicated`（微信 / QQ）：
  通用宿主上它每 60ms 跑一次，日志里那串「聊天页已铺开，当帧收 / 恢复显示」就是它。
- `Hosts.splitLabels`：四格读出来是角标数字 / 空字时按 首页/朋友/消息/我 兜底。
- 独立＋的「＋」笔画改成白色（以前跟底色同色，看着像空按钮）。

# Aurora Dock 状态

## 当前版本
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
