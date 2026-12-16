# Aurora Dock

用一条**液态玻璃 Dock** 替换 Android 应用的原生底栏。LSPosed 模块，个人项目，非官方、非商业。

原生底栏的尺寸、位置、层级和点击逻辑一概不动：模块只把它的像素压掉，在上面画一条玻璃，
点格子转发回宿主自己的导航项，页面切换始终由宿主完成。

- 包名：`com.aurora.dock`
- 当前版本：**0.2.14**（versionCode 207）
- 逐版变更与根因记录：[STATUS.md](STATUS.md)

## 特性

- **玻璃**：折射、实时模糊、方向高光、色散、内阴影，背景是底栏后面真实的页面画面
  （视频页走 SurfaceControl 采样，玻璃里透出的是正在播的视频，不是纯色）
- **交互**：点击转发原生导航项；长按拖动切换，镜片跟手、松手弹簧回位；
  按压形变、选中态按各家品牌色高亮
- **图标**：按各家原生造型自绘，线性 / 实心两套，不打包宿主的图片资源
- **显隐**：只看原生底栏在不在——宿主藏起底栏的页面（聊天、直播间、二级页）玻璃自动跟随
- **设置页**：Miuix 风格，按应用分组开关，可调留白、深浅模式与玻璃参数

## 支持的应用（25 家）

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
| Spotify | `com.spotify.music` | X | `com.twitter.android` |
| GitHub | `com.github.android` | Threads | `com.instagram.barcelona` |
| Google Play | `com.android.vending` | ChatGPT | `com.openai.chatgpt` |
| Muse | `com.facebook.aura` | Instagram | `com.instagram.android` |

微信 / QQ 用各自的专用识别；View 型底栏按「屏幕下方 + 整宽 + 一排等宽格子」的几何认；
Spotify / X / GitHub / Threads / Google Play / ChatGPT / Muse 这类整屏 Compose 应用
走虚拟底栏：读无障碍语义树定位格子、文案与选中态，玻璃自己画导航、点击走无障碍动作。
认不到就保持原生，不会盖出一条假底栏。

## 安装

要求：Android 8.0+（minSdk 26）、LSPosed（或兼容的 Xposed 框架）。

1. 装 APK（与上一版同一把签名，可直接覆盖安装）。
2. 在 LSPosed 里启用模块，作用域应有上面 26 个包名（个别 LSPosed 版本覆盖升级后要手勾一次）。
3. 强停宿主再打开，或重启手机。

## 使用

- **点击**格子切页，**长按拖动**镜片跟手移动、松手切到目标格
- **设置**：模块界面里按应用开关；外观里调 4 格 / 5 格左右留白、深浅模式、玻璃参数
- **版本信息**：设置页底部可看当前版本与支持应用数量（模块不联网、不做更新检查）

## 工作原理

1. **认底栏**：在宿主视图树里找到原生底栏，量出它的几何与每格的图标、文字、选中态。
2. **压像素**：底栏本体与外壳的背景压成透明，尺寸、位置、点击一个字节不动。
3. **铺内容**：把页面内容延伸到底栏下面，玻璃后面是真画面而不是一条纯色带；
   各家的占位方式不同（约束、边距、Compose insets），逐家处理。
4. **采背景**：普通页面画内容树，视频页用 SurfaceControl 抓视频层那一条，
   合成后交给玻璃做折射与模糊。
5. **跟显隐**：原生底栏被宿主藏起或页面压上新页时，玻璃同步收起；回来时展开。

## 代码结构

一家一个文件夹，改一家不碰别家。平台层不认识任何 App 的名字——差异全部通过
`apps/HostAdapter` 的能力位表达（包名分支、宿主专属方法名、直引各家类，均为 0）。

```
src/com/aurora/dock/
├── GlassDockController.java   平台层：接管 / 几何 / 显隐 / 派发
├── Backdrop.java              背景采样与合成（内容树 / PixelCopy / 各家采样器）
├── SelfMask.java              alpha 与背景的登记、还原、逐帧守卫
├── LiquidTabPort.java         LiquidTab 通用手法（清 chrome / 回收占位 / 扫底栏带）
├── Hosts.java                 宿主门面（包名常量取自各家 Assets + 分派）
├── HostIcons.java             自绘图标引擎（不认识包名）
├── ksu/                       KernelSU 液态玻璃（Compose）
├── iso/                       设置页隔离渲染
└── apps/
    ├── HostAdapter.java       一家宿主的「差异表」（能力位 + 默认值）
    ├── HostRegistry.java      包名 → adapter（唯一一份清单）
    └── <app>/
        ├── <App>Assets.java   数据：包名、格数、标签、品牌色、图标表
        ├── <App>Pages.java    判据：什么时候收、视频页怎么认、点击怎么派发
        ├── <App>Sweep.java    底色与让位开关
        ├── <App>Chrome.java   页面规则（可选）：这家的底色留在哪一层、怎么铺
        └── <App>Adapter.java  组装，把上面几份接到平台层
```

个别家的专属件都在自己文件夹里，例如拼多多的领券页冻结、抖音的
`DouyinSampler`（SurfaceControl 视频采样）与移植自 LiquidTab 的页面控制器
（`src/io/github/offlineglass/hook/adapters/douyin/`）。

### 加一家怎么做

1. `apps/<app>/` 下照现有的一家建四个文件，改名 + 填包名与图标表。
2. `apps/HostRegistry.java` 里加一行。
3. `app/resources/META-INF/xposed/scope.list`、`app/AndroidManifest.xml` 的 `queries`
   与 `xposedscope` 补包名（静态声明，运行时生成不了）。

设置页、日志短名、作用域顺序都从 `HostRegistry` 走，不用再改别处。

## 日志与反馈

设置 → 其它 → 运行日志（默认关）。开启后宿主进程写日志，设置页可查看 / 导出 / 清空；
日志行会写清是哪条判据在起作用。反馈问题时附上导出日志和截图即可定位。

没开日志时一行都不记（性能与隐私）。

## 构建与发版

```bash
bash build.sh    # 需要 JDK 17+、Android SDK（platform 37 / build-tools 37）
```

仓库配有 GitHub Actions：推送 `main` 后自动构建，版本号在 `app/build.gradle.kts` 里升过
且尚无对应 Release 时，自动按 `STATUS.md` 的当版条目生成发版说明并发布 APK。
`build.sh` 会把 `module.prop` 的版本号同步成 `build.gradle.kts` 里的，避免装上去显示的版本对不上。

## 致谢与来源

玻璃观感与若干页面适配思路来自以下开源项目，版权归各自作者；
每个衍生文件的范围写在 [NOTICE](NOTICE) 里。

| 项目 | 用途 | 许可 |
| --- | --- | --- |
| [tiann/KernelSU](https://github.com/tiann/KernelSU) | 底栏容器、拖动 / 弹簧回位与液态玻璃移植来源 | GPL-3.0 |
| [compose-miuix-ui](https://github.com/miuix-kotlin-multiplatform/compose-miuix-ui) | 底栏示例与设置页风格来源 | Apache-2.0 |
| [Kyant0/AndroidLiquidGlass](https://github.com/Kyant0/AndroidLiquidGlass) | 折射着色器、方向高光、色散与弹簧动画 | Apache-2.0 |
| [lengroo/pdd-LiquidGlass](https://github.com/lengroo/pdd-LiquidGlass) | 「只接管指定区域、宿主内容当玻璃背景」的思路 | MIT |
| [big-dictator/LiquidTab](https://github.com/big-dictator/LiquidTab) | 抖音页面适配（控制器原样移植、采样与显隐机制对照）及多家页面规则参考 | GPL-3.0 |
| [aikavvak12una/ForbidAd4TieBa](https://github.com/aikavvak12una/ForbidAd4TieBa) | 贴吧发布键位置的实现思路 | 见上游仓库 |
| [Xposed-Modules-Repo 微信液态玻璃](https://github.com/Xposed-Modules-Repo/io.github.yingxingyswx_design.wechatglass) | 微信底栏 / 顶栏玻璃化的早期参考 | 见上游仓库 |

各家图标按原生造型自绘（源文件在 `icons-svg/`），不打包、不分发宿主应用的图片资源；
各商标与名称归各自权利人所有。感谢 LSPosed 与 Xposed API 的作者。

## 许可

- 本仓库自有的代码与资源：**Apache License 2.0**，见 [LICENSE](LICENSE)。
- 例外：以下部分是 GPL-3.0 项目的衍生作品，按 **GPL-3.0** 分发
  （原文见 [licenses/GPL-3.0.txt](licenses/GPL-3.0.txt)）：
  - `src/io/github/offlineglass/hook/adapters/douyin/`
  - `src/com/aurora/dock/apps/douyin/` 中调用移植层的那部分适配
  - `apps/generic/`、`apps/xianyu/`、`apps/taobao/`、`apps/pdd/`、`apps/xhs/`、
    `apps/tieba/`、`apps/youtube/` 中标注「照 LiquidTab 搬运」的页面规则段落

如果你是上述项目的作者，认为这里的标注方式不合适，开个 issue，我会按你的要求调整或移除。

## 免责声明

- 本项目为个人学习与研究用途，与各应用厂商无隶属、无合作关系，也未获其授权或认可。
- 使用第三方模块可能违反对应应用的服务条款，风险自负。
- 不提供任何应用本体、破解能力或去广告 / 去会员功能。
- 作者不对使用本模块造成的任何后果负责；请自行评估并遵守当地法律法规。
