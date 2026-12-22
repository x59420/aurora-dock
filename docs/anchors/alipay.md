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
