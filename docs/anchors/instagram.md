# Instagram（com.instagram.android）精确钩子锚点报告

- 官方包：**435.0.0.37.76**（vercode 384109472），来源 Aptoide `ws75` API 直链
- 抽类方式：只读 dex 类型表（188,982 个类）
- 报告日期：2026-12-23（0.2.78）

## 锚点（已实证存在）

| 用途 | 类名 |
|---|---|
| 主页面 Activity | `com.instagram.mainactivity.InstagramMainActivity` |
| 底栏（固定 tab 栏） | `com.instagram.ui.widget.fixedtabbar.FixedTabBar` |
| 底栏指示器 | `com.instagram.ui.widget.fixedtabbar.FixedTabBarIndicator` |

## 本版做了什么（0.2.78）

1. `instagram/InstagramNativePages.java`：主页面 Activity 生命周期 + 评论面板 Fragment 信号。
2. `isHomeFor` 类名判据、`isVisible` 面板信号。
3. **认栏换精确类名**：`BAR_EXACT = {FixedTabBar}`，完全相等优先。

## 还没换的

- 选中格状态仍读原生底栏子项。
- Reels / 评论页的专用类名未逐一定（先用 Fragment 类名含 comment 的通用过滤）。
