# YouTube（com.google.android.youtube）精确钩子锚点报告

- 官方包：**20.26.46**（vercode 1555445184），来源 Aptoide `ws75` API 给的 CDN 直链（直连可下）
- 为什么不是最新：Uptodown 页显示最新 21.51.367（2026-12-18），但下载按钮要前端令牌；
  APKMirror / APKPure / apkcombo / apkdone 直连全 403 或给假包。
  要跟到最新版，需要用户从手机导出安装包。
- 抽类方式：只读 dex 类型表（50,450 个类）
- 报告日期：2026-12-23（0.2.78）

## 锚点（已实证存在）

| 用途 | 类名 |
|---|---|
| 主页面 Activity | `com.google.android.apps.youtube.app.watchwhile.MainActivity` |
| 底栏（PivotBar） | `com.google.android.libraries.youtube.rendering.ui.pivotbar.PivotBar` |
| 底栏分隔线 | `com.google.android.apps.youtube.app.common.ui.navigationbar.NavigationBarDividerLayout` |

## 本版做了什么（0.2.78）

1. `youtube/YoutubeNativePages.java`：钩主页面 Activity 生命周期；钩
   `Fragment.performResume`（类名含 comment）做评论面板信号。
2. `isHomeFor(Activity)` 换类名精确判据；`isVisible()` 接面板信号（1.5 秒让开）。
3. **认栏换精确类名**：新增 `BAR_EXACT = {PivotBar}`，完全相等优先（评分 +40），
   原来只靠 `BAR_HINTS` 的子串猜。

## 还没换的

- 选中格状态仍读原生 PivotBar 子项（这一层要看真机结构，下一批）。
- 版本差距见上；类名在 21.x 里大概率没变，但**没实证**，真机看日志
  `YouTube:原生页面钩子 挂上` 是否出现。
