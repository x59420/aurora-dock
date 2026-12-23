# 快手（com.smile.gifmaker）精确钩子锚点报告

- 官方包：refs/kuaishou/kuaishou.apk（包名/版本已核）
- 抽类方式：只读 dex 类型表（refs/dexclasses.py），不做全量反编译
- 报告日期：2026-12-23（0.2.74）

## 锚点（已实证存在）

| 用途 | 类名 |
|---|---|
| 主页面 Activity | `com.yxcorp.gifshow.HomeActivity` |
| 底栏格位 | 精选 / 同城 / 商城（仍由控制器读原生底栏子项 + 选中态，未换） |

## 本版做了什么（0.2.74）

1. 新增 `kuaishou/KuaishouNativePages.java`：钩主页面 Activity 的
   onCreate/onStart/onResume 与 onPause/onStop/onDestroy，只发信号不改像素。
2. `isHomeFor(Activity)` 换成精确判据：主页面类名完全相等才算主页；
   类名没挂上（`mainResolved()==false`）退回旧的「先 attach 的当主页」。
   旧的猜法在二级页抢先 attach 时会把 Dock 挂到那一页上。

## 还没换的（下一批）

评论面板、商城控件、回顶按钮未换。

## 验证

- 本地：javac 全量 616 源，新增/改动文件零语法错误（其余 100 条是缺 libxposed 的既有错误）。
- 编译与出包走 CI；真机效果未验证，装上看日志 `快手:原生页面钩子 挂上`。

## 认栏锚点（0.2.87，按 0.2.86 日志探针）

- 0.2.86 真机日志（2026-12-24 02:12）`底栏探针 com.google.android.material.tabs.BottomActionBarTabLayout#tab_layout
  尺寸=394x44dp 子项=1 树=[SlidingTabIndicator 394x44>TabView>TabView>TabView]`；Dock 已按它接管（4 格按固定 5 格等分）。
- 写进 `KuaishouDockController.BAR_ANCHOR`：`com.google.android.material.tabs.bottomactionbartablayout#tab_layout`。
- 日志同时给出：`中间那颗原生按钮已去掉 AppCompatImageView 52x52`（第 5 格是独立按钮、不在 TabLayout 里）。
