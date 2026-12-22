# 腾讯先锋（com.tencent.gamereva）精确钩子锚点报告

- 官方包：refs/txf/txf.apk
- 抽类方式：只读 dex 类型表
- 报告日期：2026-12-23（0.2.74）

## 锚点（已实证存在）

| 用途 | 类名 |
|---|---|
| 主页面 Activity | `com.tencent.gamereva.home.UfoHomeActivity` |

## 本版做了什么

1. 新增 `tencentpioneer/TxfNativePages.java`：钩主页面 Activity 的三个进入 / 三个离开，
   只发信号。
2. `isHomeFor(Activity)` 切精确类名判据；挂不上退回旧「先 attach 的当主页」。

## 还没换的

选格状态、页面内控件位置仍由控制器读原生界面；下一批按各家方法继续换。
