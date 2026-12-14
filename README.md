# Aurora Dock

把 Android 应用的底部导航栏换成一条**液态玻璃 Dock** 的 LSPosed 模块。

个人项目，非官方、非商业。原生底栏的尺寸、位置、层级和点击逻辑都不动，模块只把它的像素压掉、
在上面画一条玻璃，点格子转发回宿主自己的导航项 —— 页面切换始终由宿主完成。

- 包名：`com.aurora.dock`
- 当前版本：**0.2.6**（versionCode 206）
- 发行包：[Releases](https://github.com/x59420/aurora-dock/releases)
- 逐版变更：[STATUS.md](STATUS.md)（每一版改了什么、查到的根因是什么，都记在里面）

## 特性

- 玻璃：折射（圆角 SDF）、实时模糊、vibrancy、方向高光、色散、内阴影，参数见 `ksu/`
- 交互：点击转发原生导航项、长按拖动切换、按压形变、弹簧回位、按各家原生色高亮
- 图标：按各家原生造型自绘（线性 + 实心两套），不直接贴宿主的位图
- 透明：底栏本体压成透明，内容铺到它下面（真画面当玻璃背景，不是纯色）
- 设置页：Miuix 风格，分组开关 / 外观 / 主题 / 日志 / 更新

## 支持的应用（18 家）

作用域写成静态清单，装上默认全选。个别 LSPosed 版本覆盖升级后要手勾一次 + 重启。

| 应用 | 包名 | 应用 | 包名 |
| --- | --- | --- | --- |
| 微信 | `com.tencent.mm` | 得物 | `com.shizhuang.duapp` |
| QQ | `com.tencent.mobileqq` | 百度贴吧 | `com.baidu.tieba` |
| YouTube | `com.google.android.youtube` | 阿里云盘 | `com.alicloud.databox` |
| 小红书 | `com.xingin.xhs` | 腾讯先锋 | `com.tencent.gamereva` |
| 闲鱼 | `com.taobao.idlefish` | 番茄小说 | `com.dragon.read` |
| 淘宝 | `com.taobao.taobao` | 抖音 | `com.ss.android.ugc.aweme` |
| 拼多多 | `com.xunmeng.pinduoduo` | 快手 | `com.smile.gifmaker` |
| 京东 | `com.jingdong.app.mall` | 中国联通 | `com.sinovatech.unicom.ui` |
| 中国电信 | `com.ct.client` | 陌陌 | `com.immomo.momo` |

微信 / QQ 用各自的专用识别；其余按「屏幕下方 + 整宽 + 一排等宽格子」的几何认底栏，
认不到就保持原生，不会盖出一条假底栏。

## 安装

1. 装 APK（与上一版同一把签名，可直接覆盖安装）。
2. 在 LSPosed 里启用模块，作用域应有 18 个包名。
3. 强停宿主再打开（`设置 → 应用 → 强行停止`），或重启手机。

要求：Android 8.0+（minSdk 26）、已装 LSPosed（或兼容的 Xposed 框架）。

## 使用

装上后原生底栏位置会出现一条玻璃胶囊：

- **点击**：转发给宿主自己的导航项，页面切换由原生完成
- **长按拖动**：镜片跟手移动，松手弹簧回位并切到目标格
- **设置页**：模块界面里按应用分组开关；外观里可调 4 格 / 5 格的左右留白、深浅模式、玻璃参数

## 代码结构

一家一个文件夹，改一家不会碰到别家。平台层不认识任何 App 的名字 —— 差异全部通过
`apps/HostAdapter` 的能力位表达（0.2.3 起平台主控制器、0.2.5 起图标表里按包名的分支已清零）。

```
src/com/aurora/dock/
├── GlassDockController.java   接管 / 量几何 / 画玻璃 / 派发事件（平台层）
├── Backdrop.java              背景采样（painter / 位图 / 不用）
├── SelfMask.java              alpha 与背景的登记、还原、逐帧守卫
├── GlassDrawable.java         玻璃绘制
├── GlassCapsule.java          顶栏胶囊
├── IsoDock.java               隔离类加载器里的渲染宿主
├── FallbackDock.java          Compose 不可用时的兜底底栏
├── Hosts.java                 宿主清单门面（包名常量 + 转给 adapter）
├── HostIcons.java             自绘图标引擎（形状库 + 文字语义 + 比例兜底，不认识包名）
├── IconKind.java              自绘图标的形状编号（只增不改）
├── NativeAssets.java          内建原生图标的渲染引擎（资源表在各家 Assets）
├── IconPick.java              一格图标取哪一份：内建原生 → 宿主取形 → 自绘
├── DockPrefs.java             配置
├── ksu/                       KernelSU 液态玻璃（Compose）
├── iso/                       设置页的隔离渲染
└── apps/
    ├── HostAdapter.java       一家宿主的「差异表」（能力位 + 默认值）
    ├── HostPolicy.java        渲染 / 让位策略基类
    ├── HostRegistry.java      包名 → adapter（唯一一份清单）
    ├── HostChrome.java        页面规则的调度
    └── <app>/
        ├── <App>Assets.java   数据：包名、格数、标签、品牌色、图标表、设置页文案
        ├── <App>Pages.java    判据：什么时候该收、视频页怎么认、点击怎么派发
        ├── <App>Sweep.java    底色与让位开关：硬扫、逐帧守卫、底栏归零、内容让位
        └── <App>Adapter.java  组装，把上面三份接到平台层
```

有的家还会多几个文件，都是它自己的事：

| 文件 | 做什么 |
| --- | --- |
| `pdd/PddDock.java`、`pdd/PddPolicy.java` | 拼多多的领券页冻结、让位节奏、渲染脾气 |
| `tencentpioneer/TxfDock.java` | 腾讯先锋摘掉与底栏同框的纯色兄弟层 |
| `wechat/*`、`qq/*` | 微信 / QQ 的专用控制器（底栏、顶栏、面板、页面判据整套） |
| `apps/douyin/*`、`io/github/offlineglass/hook/*` | 抖音页面适配（移植自 LiquidTab，见下方致谢） |

### 加一家怎么做

1. `apps/<app>/` 下建四个文件（照现有的一家抄，改名 + 填包名）。
2. `apps/HostRegistry.java` 里加一行。
3. `app/resources/META-INF/xposed/scope.list`、`app/AndroidManifest.xml` 的 `queries` 与
   `xposedscope` 补包名（这三处是给 LSPosed / 系统的静态声明，运行时生成不了）。

设置页、日志短名、作用域顺序都从 `HostRegistry` 走，不用再改别处。

## 日志

设置 → 其它 → 记录日志（默认关）。开之后宿主进程会写进模块的 `files/host.log`，
设置页可以查看 / 导出 / 清空。日志行会写清是哪条判据把 Dock 按住的。

没开日志时一行都不记，这是有意的（性能 + 隐私）。

## 构建

```bash
bash build.sh    # 需要 JDK 17+、Android SDK（platform 37 / build-tools 37）
```

`build.sh` 会把 `module.prop` 的版本号同步成 `build.gradle.kts` 里的，避免装上去显示
的版本和实际包对不上。仓库已配 GitHub Actions（`.github/workflows/`），推 `v*` tag 自动
构建并发布 Release。

签名用仓库里的 `keystore/aurora.jks`（别名 `wxglass`），密码从环境变量
`AURORA_KEYSTORE_PASSWORD` 读，CI 里走 Secrets。请勿把私有签名库换成公共库 ——
换了之后用户没法覆盖安装。

## 致谢与来源

这个项目的玻璃观感、若干页面适配思路来自下面这些开源项目，**版权归各自作者**。
具体到每个衍生文件的范围写在 [NOTICE](NOTICE) 里，请一并阅读。

| 项目 | 用途 | 许可 |
| --- | --- | --- |
| [tiann/KernelSU](https://github.com/tiann/KernelSU) | `FloatingBottomBar` 底栏容器、拖动 / 弹簧回位，以及 `liquid/*`、`animation/*`、`modifier/*` 的移植来源 | GPL-3.0 |
| [compose-miuix-ui](https://github.com/miuix-kotlin-multiplatform/compose-miuix-ui)（`top.yukonga.miuix`） | KernelSU 那份底栏改编自其 `IosLiquidGlassNavigationBar` 示例；设置页风格同源 | Apache-2.0 |
| [Kyant0/AndroidLiquidGlass](https://github.com/Kyant0/AndroidLiquidGlass)（© 2025 Kyant） | 折射着色器、方向高光、色散与弹簧动画 | Apache-2.0 |
| [lengroo/pdd-LiquidGlass](https://github.com/lengroo/pdd-LiquidGlass) | 「只接管指定区域、用宿主内容当玻璃背景」的思路 | MIT |
| [big-dictator/LiquidTab](https://github.com/big-dictator/LiquidTab) | 抖音页面适配（`DouyinPageController` / `DouyinControlMarginGuard` / `DouyinFeedCornerMasks` 原样移植），以及闲鱼 / 淘宝 / 拼多多 / 小红书 / 贴吧 / YouTube 的页面规则参考 | GPL-3.0 |
| [aikavvak12una/ForbidAd4TieBa](https://github.com/aikavvak12una/ForbidAd4TieBa) | 贴吧「中间那颗＋搬到右上角」的实现思路 | 见上游仓库 |
| [Xposed-Modules-Repo 微信液态玻璃](https://github.com/Xposed-Modules-Repo/io.github.yingxingyswx_design.wechatglass) | 微信底栏 / 顶栏玻璃化的早期参考 | 见上游仓库 |

另外：

- 各家 App 的图标**按原生造型自绘**（`icons-svg/` 里是源文件），不打包、不分发宿主应用的
  任何图片资源；各商标、名称归各自权利人所有。
- 贴吧那一套图标由使用者提供的「贴吧底栏图标·保形曲线版」整理而来。
- 感谢 LSPosed 与 Xposed API 的作者，没有它们这个模块无法运行。

## 许可

- 本仓库自有的代码与资源：**Apache License 2.0**，见 [LICENSE](LICENSE)。
- 例外：以下目录/文件是上述 GPL-3.0 项目的衍生作品，按 **GPL-3.0** 分发，
  上游许可原文见 [licenses/GPL-3.0.txt](licenses/GPL-3.0.txt)：
  - `src/io/github/offlineglass/hook/adapters/douyin/`
  - `src/com/aurora/dock/apps/douyin/DouyinAdapter.java` 中调用移植层的那部分适配
  - `src/com/aurora/dock/apps/generic/`、`apps/xianyu/`、`apps/taobao/`、`apps/pdd/`、
    `apps/xhs/`、`apps/tieba/`、`apps/youtube/` 中标注「照 LiquidTab 搬运」的页面规则段落

如果你是上述项目的作者，认为这里的标注方式不合适，开个 issue，我会按你的要求调整或移除。

## 免责声明

- 本项目为个人学习与研究用途，与腾讯、字节跳动、阿里巴巴、Google 等任何公司**无隶属、
  无合作关系**，也未获其授权或认可。
- 使用第三方模块可能违反对应应用的服务条款，风险自负。
- 不提供任何应用本体、破解能力或去广告/去会员功能。
- 作者不对使用本模块造成的任何后果负责；请自行评估并遵守当地法律法规。
