# Aurora Dock

把各家 App 的底部导航栏换成**液态玻璃 Dock** 的 LSPosed 模块。

- 仓库：`x59420/aurora-dock`（原名 `glassdock-more`）
- 发行包：仓库 Releases 页，文件名 `auroradock-<版本>.apk`
- 包名：`com.aurora.dock`

玻璃的形状、折射、模糊、点击转发沿用 KernelSU 的 `FloatingBottomBar` 那一套。
点击**转发给宿主自己的原生导航项**，模块不接管页面切换逻辑，所以各家的功能一个都不少。

当前版本：**0.1.35**（versionCode 35）

> 包名是 `com.aurora.dock`。以前的 `wxglass` / `GlassDock More` 是另外的应用，
> 装之前把它们卸掉，否则 LSPosed 里会有两个模块抢同一批宿主。

## 支持哪些 App

| App | 包名 | 说明 |
| --- | --- | --- |
| 微信 | `com.tencent.mm` | 四格，专用控制器（聊天页 / 头像侧栏 / 设置页判据） |
| QQ | `com.tencent.mobileqq` | 四格，专用控制器（TabHost + TabWidget 结构识别） |
| YouTube | `com.google.android.youtube` | 五格（首页 / Shorts / ＋ / 订阅 / 我的） |
| 小红书 | `com.xingin.xhs` | 五格（首页 / 市集 / ＋ / 消息 / 我） |
| 淘宝 | `com.taobao.taobao` | 五格 |
| 拼多多 | `com.xunmeng.pinduoduo` | 五格（首页 / 多多视频 / 领券 / 聊天 / 我的） |
| 得物 | `com.shizhuang.duapp` | 四格（得物 / 购买 / 探索 / 我） |

作用域（`scope.list` + 清单里的 `xposedscope`）与设置页的宿主列表都从 `Hosts.java` 一处生成，
不会走散。**升级后记得在 LSPosed 里手动确认这几个包都勾上了**，框架不会自动补勾新增的包。

## 图标：全部来自各家官方件

不靠运行时抓宿主界面（抓下来的是那一刻的渲染结果 —— 会带底色、会糊、会跟着过渡动画变），
图标全部随模块打包：

| 宿主 | 来源 | 两态 |
| --- | --- | --- |
| 微信 | 官方安装包里的 SVG | 线框 / 实心 |
| QQ | 官方 APK 的 Lottie（`assets/tab/default_day.zip`）导出末帧矢量 | 官方蓝底白图案（选中）/ 线框（未选） |
| YouTube | Google 官方图标集 Material Symbols（与 YouTube 底栏同一套造型）；Shorts 取官方包底栏图标 | 线框 / 实心 |
| 小红书 | 官方包 `res/d/index_new_*` | 官方 normal / selected |
| 淘宝 | 官方底栏导出的矢量 | 线框 / 实心 |
| 拼多多 | 官方包 `res/x/bu*` 一组 | 线框 / 实心 |
| 得物 | 官方包 `assets/iconfont.ttf` 字形 | 同字形，按状态着色 |

颜色怎么来：**单色图标**由渲染层统一着色（未选中跟玻璃内容色、选中与拖动高亮用宿主强调色），
所以整排看着是一套、深浅色也跟得上；**官方那套本身是多色的**（QQ 蓝底白图、小红书红底白加号）
则保留原色 —— 一着色就会被压成单色剪影。

## 主要功能

- **液态玻璃外观**：圆角、折射、边缘高光、内外阴影，参数与 KernelSU 的 `FloatingBottomBar` 对齐
- **背景实时采样**：抓窗口合成后的真画面（不抓整棵视图树重绘），30fps，滚动 / 翻页 / 视频都跟得上
- **两态图标 + 拖动高亮**：选中态用实心那套，长按拖动时实心跟着手指走
- **显隐判据**：进聊天页 / 二级页 / 头像侧栏 / 分享面板 / 整屏视频 / 独立窗口弹层时收起，
  返回时当轮恢复；针对每家写了单独判据（比如 YouTube 的频道页、拼多多的领券页）
- **原生底栏让位**：把内容垫到底栏下面，玻璃背后是画面本身，而不是一条死色带
- **底栏色带清扫**：底栏 + 系统导航栏那一条上的宿主底色 / 遮罩 / 细线，只摘背景不动内容
- **按 App 区分的日志**：每行前面带宿主名（`[微信] [QQ] [小红书] …`），子进程保留后缀（`[QQ:MSF]`），
  默认关闭，需要时在设置里打开再导出

## 安装

1. 手机已 root，装好 LSPosed（模块要求框架 API ≥ 82）
2. 安装 `auroradock-<版本>.apk`
3. LSPosed 里启用模块，作用域勾上要用的 App（逐个确认，别只勾一个）
4. 把目标 App **从最近任务里划掉强制停止**再打开 —— 只杀后台不算，模块不会重新加载

签名与历史版本是同一把 keystore，可以直接覆盖安装；从别的模块（`wxglass` / `GlassDock More`）
换过来要先卸载旧的。

## 设置

设置页在桌面图标里，也可以从宿主内的入口进（微信 / QQ 是各自的入口胶囊）。
玻璃 Dock 底栏分三组：

- **宿主**：七个 App 各一行开关，附带底栏规格说明；支持全部启用 / 全部关闭
- **外观**：文字标签、Dock 高度、图标宽度、左右留白、离底距离、玻璃透明度、深浅模式
  （跟随系统 / 浅色 / 深色）
- **其它**：运行日志（开关 / 查看 / 导出）、恢复默认

## 已知限制

- 只做了静态编译与产物结构核对，**没有真机验证**。装上后如果某一格认不准，模块会保留原生底栏
  （不会白屏、不会崩），把设置里导出的日志发过来即可按真实结构校准
- 顶栏与「＋」弹层用的是静态玻璃观感（半透明 + 高光 + 描边 + 圆角），不是 Dock 那套实时折射：
  这两处的图标必须保持宿主原生可点，只能换容器背景，接管不了绘制
- 各家 App 改版可能改底栏结构。认不出来时保持原生底栏，不会影响 App 正常使用

## 构建

```bash
# JDK 17+、Android SDK（platform 37 / build-tools 37.0.0）、Gradle 9.7.1
export AURORA_KEYSTORE_PASSWORD=<keystore 密码>
bash build.sh          # 产物：out/auroradock-<版本>.apk
```

仓库里的 CI（`.github/workflows/build-apk.yml`）在 `main` 有新提交时自动构建签名 APK
并发 Release，tag 形如 `v0.1.35-build.NNN`。

## 目录

```
app/                 清单、资源、Xposed 元数据（META-INF/xposed）
src/com/aurora/dock/ 模块本体（Java + Compose 设置页）
  ├─ WxEntry / QqEntry      各宿主入口
  ├─ WxDockController / QqDockController   专用控制器
  ├─ GlassDockController    通用控制器（显隐判据、底栏让位、色带清扫）
  ├─ NativeAssets           内置图标（各家官方件）
  ├─ IconPick / NativeIcons 图标取形与质量闸
  └─ ksu/                   玻璃渲染（对齐 KernelSU FloatingBottomBar）
```

## 许可

见 `LICENSE`；玻璃渲染部分来自 KernelSU，署名见 `NOTICE-KERNELSU.md`。
