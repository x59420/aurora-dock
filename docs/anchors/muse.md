# Muse（com.facebook.aura）钩子锚点报告

- 官方包：**21.0.0.28.138**（versionCode 1062601821），66.2MB，md5 `0021203445bdb8e45e9ae2b3f5102110`
  - 来源：Aptoide ws75 `getApp?package_name=com.facebook.aura` 直链（APKPure 被 Cloudflare 挡）
  - 依据包：用户 2026-12-25 指定版本「muse 21.0.0.28.138」
- 抽类方式：解包 5 个 dex + baksmali（classes/2/3/4/5），共 51153 个类
- 报告日期：2026-12-25（0.2.103）

## 宿主形态

- 主 Activity：`com.facebook.aura.main.AuraMainActivity`（androidx.activity.ComponentActivity）
- 整屏 Compose 宿主：**底栏不是 View**，View 树里没有独立底栏节点，
  所以不能按「类名#资源 id」认栏，也没有几何判据可用。
- 资源里的底栏图标（5 格 × 2 态）：
  `drawable/aura_tab_chat_{filled,outline}_24`、`feed`、`ideas`、`goals`、`library`
  （24dp 矢量，路径数据见 `docs/anchors/muse-icons.txt`）

## 锚点（钩子方式）

| 用途 | 混淆后类 | 方法 | 签名要点 |
|---|---|---|---|
| 底栏宿主 composable（AuraTabBarHost） | `X/19G` | `A00` | `(LX/3FT;LX/3du;Lcom/facebook/aura/navigation/AuraTabRootNavKey;LX/194;IIZ)V`，7 参 |
| 固定底栏单格 composable（hatch-fixed-nav-bar） | `X/1Fu` | `A05` | `(LX/3FT;LX/3du;Lcom/facebook/aura/navigation/AuraTabRootNavKey;Lkotlin/jvm/functions/Function0;Lkotlin/jvm/functions/Function0;FFFII)V`，10 参 |

- 两个方法签名里都带**没混淆**的 `com.facebook.aura.navigation.AuraTabRootNavKey`：
  钩子按「锚点类里参数列表带 AuraTabRootNavKey 的方法」找，不硬拼混淆后的方法名。
- `X/19G` 是 Kotlin 文件门面 `AuraTabBarHostKt` 被 R8 改名后的类
  （`AuraTabBarHostKt$AuraTabBarHost$2$2$1` 内部类名还留着原名）；
  `X/1Fu` 里 const-string 有 `hatch-fixed-nav-bar` / `hatch-tab-rail` / `hatch-space-tab-`。
- 版本更新后混淆名会变：重拆包改 `MuseBarHook` 里的 `CLS_BAR_HOST` / `CLS_TAB_ITEM` 两个常量。

## 标签页（沿用 0.2.7 截图定版，5 格）

对话 / 动态 / 构想 / 目标 / 资料库；accent `0xFF0082FB`。
（21.0.0.28.138 里 AuraTabRootNavKey 的实现类有 Conversation / Feed / Explore / HatchGoals /
Library / Connections / Space / HatchConnectorCatalog 等多个，真机探针日志会打 key 类名，接 Dock 时以日志为准。）

## 本版（0.2.103）做了什么

1. `MuseBarHook`：钩住上面两个 composable（钩子方式探针，不遍历视图树）；
   首次命中记 `Muse:底栏探针 … 命中#1 来源=钩子/X/19G#A00(7参) key=<类名>` + Evidence「认栏」；
   挂不上记警告。
2. `MuseEntry`：装钩子 + 钩 Activity.onResume，第一眼记一行窗口/ComposeView 结构。
3. 注册：HostRegistry / Hosts / HoverBarModule / scope.list / AndroidManifest queries / README。

## 还没做的

- Dock 替换本体（压原生栏 / 玻璃层 / 点击切格 / 角标 / 图标）——等真机日志确认钩子命中与
  窗口结构后再接。
