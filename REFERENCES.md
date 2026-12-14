# 参考实现

新增功能前先看这两个仓库，能少走很多弯路。这里只记「在哪里看什么」，代码来源与许可见
[NOTICE](NOTICE) 和 README 的「致谢与来源」。

## 1. 微信液态玻璃 UI（早期参考）

- 仓库：<https://github.com/Xposed-Modules-Repo/io.github.yingxingyswx_design.wechatglass>
- 参考版本：`1.3.3`

看这几处就够：

- `WeChatBlurBar.java` —— 反射微信自带的 `com.tencent.mm.ui.blur.BlurView`，
  用 `ll5.k` / `ll5.f` 配 BlurController。这是 GPU 实时模糊，不是截图后渐变。
- `GlassRenderer.java` —— `RenderNode` + `RenderEffect` 做 GPU 模糊，失败回退纯色。
- `HomeGlassHook.java` —— 顶栏锚点是 `androidx.appcompat.widget.ActionBarContainer`。

本项目的微信部分是在这些结论的基础上重写的（`apps/wechat/`），没有直接沿用其代码。

## 2. LiquidTab（页面适配的主要参照）

- 仓库：<https://github.com/big-dictator/LiquidTab>
- 许可：GPL-3.0（`licenses/GPL-3.0.txt`）

值得对照的地方：

- `adapters/douyin/` —— 抖音的页面几何与控件避让（本项目原样移植了其中三份文件）。
- `adapters/{xianyu,taobao,pdd,xhs,tieba,youtube}/` —— 「页面根铺到屏底、回收底栏占位、
  按页让位」这一套规则的具体写法。
- `GlassInstaller.kt` —— 安装流程、`glassHostHeightPx` 的口径（清除线就是胶囊高度）。

注意：它是 GPL-3.0。抄它整段代码进来时，请注意本仓库的许可边界（见 NOTICE 第五节）。

## 3. 贴吧「＋」按钮

- 仓库：<https://github.com/aikavvak12una/ForbidAd4TieBa>
- 用途：贴吧中间那颗「＋」搬到右上角、以及第 5 格的处理思路。

## 4. 玻璃与动画

- <https://github.com/tiann/KernelSU>（`FloatingBottomBar`、`liquid/`）
- <https://github.com/miuix-kotlin-multiplatform/compose-miuix-ui>（`IosLiquidGlassNavigationBar` 示例）
- <https://github.com/Kyant0/AndroidLiquidGlass>（折射 / 高光 / 色散）
- <https://github.com/lengroo/pdd-LiquidGlass>（「只接管指定区域」的思路）
