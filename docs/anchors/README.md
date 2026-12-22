# 21 家锚点总表（0.2.78 / 2026-12-23）

「换成钩子方式」的进度总账。每家的实证细节见同名 `.md`。

## 图例

- **判据已换**：该家的「这页能不能挂 Dock」已经改成 Activity 类名精确判据（挂不上退回旧逻辑）
- **信号已接**：主页面/页面信号已挂，判据与控件层还在旧扫描
- **壳/无包**：静态类表里没有可写的业务类，或官方包没下到

| # | 宿主 | 主页面锚点 | 本版动作 |
|---|---|---|---|
| 1 | 微信 | `LauncherUI` + `ChattingUI` / `AppBrandUI` | 判据已换（0.2.72/0.2.73，聊天与小程序当拍） |
| 2 | QQ | `SplashActivity` + `contacts.base.Contacts` | 判据已换（0.2.74，联系人页精确信号 + 裁剪收紧） |
| 3 | 抖音 | `MainActivity` / `DetailActivity` / `UserProfileActivity` | 判据已换（0.2.74，主页/视频页当拍） |
| 4 | 拼多多 | `ui.activity.HomeActivity` | 判据已换 |
| 5 | 得物 | `modules.home.ui.HomeActivity` | 判据已换 |
| 6 | 京东 | `app.mall.main.MainActivity` | 判据已换 |
| 7 | 闲鱼 | `maincontainer.activity.MainActivity` | 判据已换 |
| 8 | 贴吧 | `tblauncher.MainTabActivity` | 判据已换 |
| 9 | 阿里云盘 | `com.alicloud.databox.MainActivity` | 判据已换 |
| 10 | 番茄小说 | `pages.main.MainFragmentActivity` | 判据已换（底栏背景层仍按帧清） |
| 11 | 快手 | `com.yxcorp.gifshow.HomeActivity` | 判据已换（评论区/商城未换） |
| 12 | 陌陌 | `maintab.MaintabActivity` | 判据已换（直播/小宇宙角标未接） |
| 13 | 淘宝 | `com.taobao.tao.TBMainActivity` | 判据已换（结算栏/视频 tab 未换） |
| 14 | 小红书 | `index.v2.IndexActivityV2` | 判据已换 |
| 15 | 腾讯先锋 | `home.UfoHomeActivity` | 判据已换 |
| 16 | 支付宝 | 首页在动态 bundle，静态表无 | 未动（不猜类名） |
| 17 | 联通 | dex 里 0 个 Activity（Hybrid） | 未动（无类名可写） |
| 18 | 丝目 | dex 里 0 个自有类（壳） | 未动（无类名可写） |
| 19 | 电信 | dex 55 个类全是基础类型（壳） | 未动（壳自检 → 闪退，另案） |
| 20 | YouTube | `watchwhile.MainActivity`／底栏 `PivotBar` | 判据已换 + 认栏精确（0.2.78，包 20.26.46） |
| 21 | Instagram | `mainactivity.InstagramMainActivity`／底栏 `FixedTabBar` | 判据已换 + 认栏精确（0.2.78，包 435） |

## 下一批要换的判据（按用户清单）

- QQ：联系人页外的格；顶栏在滚动中的表现（真机确认后再动）
- 抖音：控件抬高与右竖列的容器类（混淆短名，要找资源 id / 结构定位）
- 淘宝：购物车结算栏、视频 tab 底色层
- 番茄：底栏背景层只清那一层、滚动卡（每帧清扫）
- 快手：评论面板、商城控件、回顶按钮
- 陌陌：直播 / 小宇宙角标
- 电信：绕壳自检（未获批准前不动）
