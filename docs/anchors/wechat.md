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
