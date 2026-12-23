# 微信（com.tencent.mm）精确钩子锚点报告

- 官方包：**8.0.81 / android3240 arm64**，`weixin8081android3240_0x28005131_arm64_1.apk`
- 来源：微信官网 `weixin.qq.com` 给的官方 CDN（`dldir1v6.qq.com`），下载日期 2026-12-23
- 拆包方式：只读 dex 的 string/type 表（`refs/dexclasses.py`），不做全量反编译
- 结论证据：以下类名在 `classes*.dex` 的 type_ids 里逐字出现

## 锚点

| 用途 | 类名 | 状态 |
|---|---|---|
| 主界面 / 底栏宿主 | `com.tencent.mm.ui.LauncherUI` | 已在用（isHost） |
| 聊天页（Activity 形态） | `com.tencent.mm.ui.chatting.ChattingUI` | **本版接上**（WxNativePages） |
| 聊天页（Fragment 形态） | `com.tencent.mm.ui.chatting.ChattingUIFragment`、基类 `BaseChattingUIFragment` | 已由 WxChatFragment 的 perform*/事务钩子覆盖，未重复挂 |
| 聊天输入区布局 | `com.tencent.mm.pluginsdk.ui.chat.ChattingUILayout` | 仅供参考（现有 hasChatInput 用结构判，不改） |
| 小程序运行时宿主 | `com.tencent.mm.plugin.appbrand.ui.AppBrandUI` | **本版接上**（第三方页判据） |
| 小程序列表整页 | `com.tencent.mm.plugin.appbrand.ui.AppBrandLauncherUI` | **本版接上** |
| 小程序其它 UI（授权/搜索/404/设置等） | `plugin/appbrand/ui/AppBrand*UI` 共 20+ | 未挂，需要时按类名追加 |
| 启动事件 | `com.tencent.mm.autogen.events.StartLauncherUIEvent` | 未用 |

## 本版用它解决了什么

1. **进聊天 Dock 慢一拍**：聊天页在 8.0.8x 有两种形态。以前只挂了 Fragment 的
   perform*/事务，Activity 形态（`ChattingUI`）没有精确信号，只能等 200ms 一轮的
   poll 用 `isBlockedPage` 认。现在 `ChattingUI.onCreate/onStart/onResume` 直接发
   进入信号，`onPause/onStop/onDestroy` 直接发退场信号 —— 点击处理当帧就收/摆。
2. **Dock 采样采到小程序层**：小程序以前没有任何页面信号，玻璃采样照常跑，
   拍到的就是小程序窗口。现在 `AppBrandUI` / `AppBrandLauncherUI` 进出，
   Dock 整条让开、`backdrop.setActive(false)` 停采样，回微信首页时再恢复。

## 混淆稳定性

- 微信主包**未混淆**：`ui/LauncherUI`、`ui/chatting/ChattingUI` 是稳定类名（多版本一致）。
- 小程序 UI 包 `plugin/appbrand/ui/*` 里混有短名类（`a`、`b7`、`c8`…）—— 只认
  `AppBrandUI` / `AppBrandLauncherUI` 这两个语义类名，短名一律不挂。
- 版本升级时先跑 `python3 refs/dexclasses.py <新包> chattingui launcherui appbrand` 复核，
  类名不在了就回落现有结构判据（不硬猜）。

## 未做（如实）

- 顶栏（微信/通讯录/发现）容器仍靠「标题文字 + 满屏宽祖先」结构认，没有写死容器类名：
  顶栏是微信自绘 ViewGroup，dex 里没有语义类名可认，暂不接。
- 「微信首页下拉露出小程序抽屉」仍属 LauncherUI 内的 View（不是 Activity），
  本版没有判据，顶栏玻璃在这条手势里仍会接管。

## 照 LiquidTab 抄来的两条（0.2.73 已接）

LiquidTab 2.0 `hook/adapters/wechat/WeChatChatTransitionHooks.kt` 的做法，逐个在 8.0.81 里核过：

| 锚点 | 类名 / 方法 | 用途 |
|---|---|---|
| 聊天容器 | `com.tencent.mm.ui.tools.TestTimeForChatting` | 钩 `View.setVisibility`，类名完全相等 + GONE/INVISIBLE → 聊天退场（最可靠的"真收起来"证据） |
| 关聊天（LauncherUI） | `LauncherUI.closeChatting(boolean)` | 方法一进 = 退出开始，当帧摆回 Dock |
| 关聊天（会话列表） | `BaseConversationUI.closeChatting(boolean)` | 同上 |
| 关聊天（新聊天页） | `NewChattingTabUI.f(boolean)` | 同上；宿主 Activity 不在 thisObject 时从字段捞 |
| 聊天 Fragment | `ChattingUIFragment.performPause` = 退场 / `performResume` = 进入 | 已在 WxChatFragment 覆盖；LiquidTab 注明"微信返回时 performPause 发生但 isRemoving 不置位，不能用 isRemoving 判退出" |

## 下一版要接的小程序下拉判据（LiquidTab `WeChatMiniProgramDetector.kt`）

- 下拉面板可见 = 树里有 TextView 文案 `最近` **且** 有一个 `搜索小程序 / 最近使用的小程序 / 常用的小程序 / 我的小程序`。
- 诊断类名：bounce view `com.tencent.mm.ui.widget.pulldown.MMWeUIBounceView`，
  以及类名含 `appbrand / pulldown / bounce / recent` 的层。
- 上限：768 个 View、深度 16（照它的预算，别全树扫）。


## 0.2.80 追加：信号层接管后撤掉的扫描（用户文件第二条）

锚点版本不变：官方包 8.0.81 / android3240（微信官网 CDN），容器类与关聊天方法
逐个在类型表里核过存在。

| 旧判据 | 处置 | 依据 |
|---|---|---|
| 布局探针 `OnGlobalLayoutListener`（16ms 节流扫树找聊天节点） | 钩子 5/5 全挂上时不注册；已注册的第一条 `native:`/`container:` 信号进来时当场 `stopChatLayout` | 聊天页 Activity 生命周期 / 容器 `setVisibility` / 三个 `closeChatting` 方法已覆盖进出 |
| 轮询 `chatOpen = hasChatInput(decor)` 全树扫 | 钩子 5/5 时不再执行，改 `CHAT_HIDDEN` 记账 + `isBlockedPage(top)` 类名快判 | 同上；`isBlockedPage` 是纯字符串比较，不是扫描，保留 |
| 退场 8 档 `0/16/32/60/120/240/450/700ms` 逐次全树确认 | 缩成 `0/32/96ms`，长尾交给「原生底栏摆回」信号 + 200ms 轮询 | 8 档就是返回慢一拍的来源 |

**没有钩子的 7 个页面**（保留 `isBlockedPage` 的原因）：`chatroom`、`findmorefriends`、
`addmorefriends`、`addfriend`、`addcontact`、`selectcontact`、`moretabui` —— 这 7 个
场景在 8.0.81 类型表里没有可钩的 Activity/Fragment 语义类，删掉拦截这些页 Dock 会冒出来。

真机观察点：`微信:原生页面钩子 5/5 类挂上`；`source=layout-probe` 这条**不应再出现**；
`底栏:聊天退场信号 source=...` 到 Dock 摆回的时间差。
