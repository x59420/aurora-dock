# 支付宝（com.eg.android.AlipayGphone）锚点报告

- 官方包：refs/alipay/alipay.apk
- 抽类方式：只读 dex 类型表

## 实证结论（0.2.74）

- 外壳 193,608 个类，但**首页是动态 bundle**（mPaaS / Nebula / TinyApp 体系）：
  扫到的入口只有 `com.alipay.mobile.quinox.LauncherActivity`（启动壳）与
  大量 `com.alibaba.ariver.*` 容器类，首页 Activity 名不在静态类型表里。
- 拿 LauncherActivity 当「主页面」去写死是错的（它只在启动那一刻在）。

## 本版做了什么 / 没做什么

- 本版**没改支付宝代码**：没有可写的首页类名，硬接会把 Dock 挂错页。
- 已知可做的路子（下一批）：挂 `LauncherActivity` 只为「进程起来了」，
  首页判据仍用现有扫描；或从 bundle 里取 `NebulaTabActivity` 这类容器类名。
  后者要再从 bundle 里抽一次类表，单独一轮做。

## 认栏锚点（0.2.87，按 0.2.86 日志探针）

- 0.2.86 真机日志（2026-12-24 02:12）`底栏探针 android.widget.TabWidget#tabs 尺寸=0x0dp 子项=5`
  树=`HomeTabWidgetItemView / TabWidgetItemView …`（各格含 `ImageView#tab_icon` + `TextView#tab_description`）。
- 写进 `AlipayDockController.BAR_ANCHOR`：`android.widget.tabwidget#tabs`，认栏第一步先直取；
  没布局完（0x0）但子项 ≥ 3 的 TabWidget 照旧先接管，仍过 `looksLikeBottomBar` + `Hosts.rejectBarCandidate`。
- 主页面类名仍是动态 bundle 里拿不到（见上），页面判据未改。
- 依据版本：小米商店最新支付宝 12.12.68.8000 口径对不上本机包（本机 12.12.66.8000，0.2.79 记录），
  日志里的资源 id / 类名以本机实测为准。
