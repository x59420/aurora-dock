# Aurora Dock

把 Android 应用的底部导航栏换成一条**液态玻璃 Dock** 的 LSPosed 模块。

- 包名：`com.aurora.dock`
- 当前版本：**0.2.0**（versionCode 200）
- 发行包：[Releases](https://github.com/x59420/aurora-dock/releases)
- 玻璃的折射 / 模糊 / 内阴影沿用 KernelSU 的 `FloatingBottomBar`；点击转发给宿主自己的导航项，模块不接管页面切换。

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

微信 / QQ 用各自的专用识别；其余按「屏幕下方 + 整宽 + 一排等宽格子」的几何认底栏，认不到就保持原生，不会盖出一条假底栏。

## 安装

1. 装 APK（与上一版同一把签名，可直接覆盖）。
2. LSPosed 里启用模块，作用域应有 18 个包名。
3. 强停宿主再打开。

## 代码结构

一家一个文件夹，改一家不会碰到别家。平台层（`core`）不认识任何 App 的名字。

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
├── DockPrefs.java             配置
├── ksu/                       KernelSU 液态玻璃（Compose）
├── iso/                       设置页的隔离渲染
└── apps/
    ├── HostAdapter.java       一家宿主的「差异表」（接口 + 默认值）
    ├── HostPolicy.java        渲染 / 让位策略基类（默认 = 通用宿主）
    ├── HostRegistry.java      包名 → adapter（唯一一份清单）
    ├── HostChrome.java        页面规则的调度（按包名分派一行）
    └── <app>/
        ├── <App>Assets.java   数据：包名、格数、标签、品牌色、设置页文案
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
| `douyin/*`、`io/github/offlineglass/hook/*` | 抖音页面适配（编译自 LiquidTab 原版） |

### 加一家怎么做

1. `apps/<app>/` 下建四个文件（照现有的一家抄，改名 + 填包名）。
2. `apps/HostRegistry.java` 里加一行。
3. `app/resources/META-INF/xposed/scope.list`、`app/AndroidManifest.xml` 的 `queries` 与 `xposedscope` 补包名（这两处是给 LSPosed / 系统的静态声明，运行时生成不了）。

设置页、日志短名、作用域顺序都从 `HostRegistry` 走，不用再改别处。

## 日志

设置 → 其它 → 记录日志（默认关）。开之后宿主进程会写进模块的 `files/host.log`，设置页可以查看 / 导出 / 清空。

日志行会写清是哪条判据把 Dock 按住的（压上了新的一页 / 底部弹层打开 / 整屏视频播放 / 底栏底色摘掉 …）。没开日志时一行都不记，这是有意的。

## 构建

```bash
bash build.sh          # 需要 JDK 17+、Android SDK（platform 37 / build-tools 37）
```

`build.sh` 会把 `module.prop` 的版本号同步成 `build.gradle.kts` 里的，避免装上去显示的版本和包对不上。

## 0.2.0 改了什么

这一版只做结构 + 回归修复，不动任何一家已经调好的视觉参数。

**代码按 App 分目录。** 以前「如果是某家 App 就…」散在平台层、`Hosts.java`（九百多行）、`HostPolicies` 三处，改一家很容易把另一家带坏。现在每家的差异只在自己文件夹的四个文件里，平台层只问 `HostAdapter`，`HostRegistry` 是唯一一份清单。

**把重构过程中跑偏的值全部校回 0.1.155。** 逐家逐项对了一遍（44 个开关 × 17 家，另外旧版几处已失效的方法也确认是死代码），修掉的回归：

- 阿里云盘 / 番茄小说 / 中国联通 / 中国电信：底栏归零与内容让位两个开关被写反（这正是底色去不掉、布局也被动的原因）；
- 腾讯先锋：多开了逐帧守卫（0.1.155 没有），会把它的自绘底栏重新画回来；
- YouTube / 小红书 / 闲鱼 / 淘宝 / 拼多多 / 得物 / 贴吧 / 阿里云盘 / 抖音 / 快手：品牌强调色丢了，长按拖动的高亮会退成默认色；
- 淘宝：自绘图标开关丢了；
- YouTube：LiquidTab 移植层的页面规则开关丢了。

**陌陌（9.23.7）新增。** 作用域、清单 `queries`、`xposedscope`、设置页分类与图标、日志短名全部同步；`xposedscope` 之前漏了它，这一版补上。

**联通 / 电信拿不到日志。** 这两家没收到过设置广播，宿主进程里那份配置永远是「关」。现在读不到本地配置时会跨进程读一次模块自己那份设置，用户开了日志就从第一行开始记。

**其它没动。** 微信 / QQ 的全部逻辑、玻璃参数、图标、圆角、模糊、设置页交互、各家已经调好的页面判据都原样。
