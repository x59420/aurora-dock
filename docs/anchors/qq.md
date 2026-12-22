# QQ（com.tencent.mobileqq）精确钩子锚点报告

- 官方包：**9.5.0**（`com.tencent.mobileqq_9.5.0.apk`），应用宝分发直链
- 拆包方式：只读 dex 的 string/type 表

## 锚点（已实证存在）

| 用途 | 类名 |
|---|---|
| 主界面（消息/频道/联系人/动态 四格） | `com.tencent.mobileqq.activity.SplashActivity` |
| 联系人页（整页宿主） | `com.tencent.mobileqq.activity.contacts.base.Contacts` |
| 联系人分页基类 | `com.tencent.mobileqq.activity.contacts.base.tabs.ContactsBaseFragment` |
| 好友列表分页 | `com.tencent.mobileqq.activity.contacts.friend.*`（未逐个核） |
| 群聊列表分页 | `com.tencent.mobileqq.activity.contacts.troop.TroopFragment`（含 PinnedHeader 列表子类） |
| 字母索引条 | `com.tencent.mobileqq.activity.contacts.alphabet.IndexBar` |
| 公众号分页 | `com.tencent.mobileqq.activity.contacts.publicaccount.PublicAccountFragment` |

## 用它替换什么（STATUS 0.2.70 里「QQ 只剩联系人老样子」）

现在 `QqDockController` 内容铺底靠四容器几何 + 祖先延高，联系人页会把整页往上拽
（日志 `顶部容器顶 313->0 补0`、`祖先延高拽整页上移 313`），结果是联系人标题/搜索栏被内容盖住、
顶到状态栏。

精确钩子路线：
1. 用 `Contacts` 的 `onResume/onPause` 精确标出「在联系人页」，只有这一页才开延高；
2. 延高只对「列表容器」做，**不再动祖先**——祖先一动就是整页上移；
3. 联系人页的顶部固定区（标题 313dp 那一条）用 `ContactsBaseFragment` 的视图根定位，
   铺底时排除它。

## 未做

- 本版（0.2.72）只做了微信；QQ 这条还没动代码。
- `ContactsBaseFragment` 的具体实现类（friend/troop/publicaccount 各自子类）未逐个核类名，
  接的时候再跑一次本脚本按前缀取。

## 0.2.74 已接（本轮）

- 新增 `apps/qq/QqNativePages.java`：钩 `contacts.base.Contacts` 的
  onCreateView/onViewCreated/onStart/onResume（进入）与
  onPause/onStop/onDestroyView/onDestroy（离开），另接 onHiddenChanged(boolean)，
  只发信号不改像素。日志 `QQ:联系人页信号 进入 source=…`。
- `QqDockController.tabOf()`：联系人页精确信号优先（=2），否则仍读原生 tab。
  `fillContentBottom` / `correctTopAnchor` 都改用它 —— 以前 tab 猜错时
  联系人页被当成别的格做延高，就是「整页上移、内容顶到状态栏」的来源。
- 裁剪放开改三态：联系人页（mode=2）只放开「容器自己 + 它的滚动祖先」，
  到页面根就停。以前整条祖先链全放开，滚动的行画到页面根外面，盖住
  标题/搜索栏、一直画到状态栏（用户报的「联系人顶栏消失」）。

未验证：真机。看日志 `QQ:原生页面钩子 N 类挂上` 与 `联系人页信号`。
