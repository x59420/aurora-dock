# 中国联通（com.sinovatech.unicom.ui）锚点报告

- 官方包：refs/unicom/unicom.apk
- 抽类方式：只读 dex 类型表

## 实证结论（0.2.74）

- 整包 dex 类型表 318 个类，自有类 219 个，但**一个 Activity 都没有**：
  全是 `*.jsplugin.*`、`*.view.*`、`*.separatemodule.*`（Hybrid / JS 插件体系）。
- 主界面是 WebView + 动态下发页面，所以静态类表里没有可钩的页面类。

## 本版做了什么

- **没改联通代码**：没有 Activity 类名可写。Dock 的页面判定继续沿用现有的
  WebView/几何判据（这一家 0.2.x 已完工，效果保持）。
- 下一批如需精确化，只能挂 `WebView` / `X5WebView` 的页面加载回调做信号，
  这条要先确认它用的是哪套内核再动。
