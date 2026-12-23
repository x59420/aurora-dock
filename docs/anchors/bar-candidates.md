# 底栏候选扫描（2026-12-23）—— 为什么这步还得靠真机那条探针

## 做了什么

新增 `tools/scan_bar_classes.py <apk> [宿主包前缀]`：只读 dex 的 `class_defs`，
列出「名字像底栏」的类并带父类与祖先链（能在本 dex 内解析的部分）。

跑过：快手、番茄、陌陌、小红书、淘宝、拼多多、京东、得物、阿里云盘、贴吧、闲鱼、QQ、联通、电信、丝目、腾讯先锋。

## 结果：没有一家能离线定死主底栏

| 家 | 扫出来的「像底栏」的类 | 判定 |
|---|---|---|
| 快手 | `com.yxcorp.plugin.search.view.base.SearchResultBottomBar`、`FitNavigationBarTableLayout/FrameLayout…`、`com.kuaishou.merchant.live.bottombar.*` | 全是搜索页/直播间/商家页的条，**不是首页主底栏** |
| 番茄 | `com.dragon.base.ssconfig.template.BottomTabInteraction`、`MainBottomTabBgFixV741`、`VideoFeedBottomBarFilterConfig` | 全是配置/交互模板类，**不是 ViewGroup** |
| 小红书 | `com.xingin.alioth.databinding.*NavigationBar*`、`AdsBottomBarProxyImpl` | 数据绑定类/广告组件，不是底栏容器 |
| 淘宝 | `com.alibaba.ariver.app.api.ui.tabbar.TabBar`（**小程序容器**的 tabbar） | 主 App 底栏不在这里；小程序这个不能认（会认到小程序页） |
| 陌陌 | 只有 `com.google.android.material.bottomnavigation.*` | 第三方组件，认了会认错页面 |
| 其余 | 同类噪声（直播条 / 广告条 / 配置类） | 同上 |

资源 id 侧也查过：快手包 1.2 万条资源里**没有任何 tab/bottom 底栏容器 id**
（只有直播播放器那些 `live_*_bottom_*`），和之前「底栏是动态建的」结论一致。

## 结论

14 家的主底栏：类名混淆 + 资源表里没有对应 id + 布局不在 apk 的静态 XML 里（动态构建），
**离线推不出可靠锚点**。硬按名字写 `BAR_EXACT` = 认错页面（顶部 tab、小程序 tabbar、直播间底条），
这也正是用户点过的「错误识别别的东西变成 Dock」。

## 下批怎么落地（不用你再解释，照做就行）

1. 装 0.2.83；设置页 → 日志页 → 详细日志打开，并在「只记这几家」勾上要做的那一家。
2. 打开那家 App 停在**首页**，等 Dock 出来。
3. 日志里会出现一行：`底栏探针 <类名>#<资源id> 尺寸=WxHdp 子项=N 树=[子类#id 尺寸>孙类#id; …]`
   —— 把那行发我。
4. 我按这行写 `BAR_EXACT`（类名完全相等才认）+ 结构校验（子项数/尺寸/贴底），
   再把旧的几何判据在覆盖到的场景里删掉。

一次只要一家的一条日志就能钉死一家；多家一起发也行。抖音/微信这两家探针也接上了（同一条日志格式）。
