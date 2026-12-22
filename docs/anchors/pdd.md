# 拼多多（com.xunmeng.pinduoduo）精确钩子锚点报告

- 官方包：refs/pdd/pdd.apk（包名/版本已核）
- 抽类方式：只读 dex 类型表（refs/dexclasses.py），不做全量反编译
- 报告日期：2026-12-23（0.2.74）

## 锚点（已实证存在）

| 用途 | 类名 |
|---|---|
| 主页面 Activity | `com.xunmeng.pinduoduo.ui.activity.MainFrameActivity`（主框架）、`com.xunmeng.pinduoduo.ui.activity.HomeActivity`（首页） |
| 底栏格位 | 首页四格 / 商品流（仍由控制器读原生底栏子项 + 选中态，未换） |

## 本版做了什么（0.2.74）

1. 新增 `pdd/PddNativePages.java`：钩主页面 Activity 的
   onCreate/onStart/onResume 与 onPause/onStop/onDestroy，只发信号不改像素。
2. `isHomeFor(Activity)` 换成精确判据：主页面类名完全相等才算主页；
   类名没挂上（`mainResolved()==false`）退回旧的「先 attach 的当主页」。
   旧的猜法在二级页抢先 attach 时会把 Dock 挂到那一页上。

## 还没换的（下一批）

首页 Fragment 与选格状态仍在控制器里扫。

## 验证

- 本地：javac 全量 616 源，新增/改动文件零语法错误（其余 100 条是缺 libxposed 的既有错误）。
- 编译与出包走 CI；真机效果未验证，装上看日志 `拼多多:原生页面钩子 挂上`。
