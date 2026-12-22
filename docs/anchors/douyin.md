# 抖音（com.ss.android.ugc.aweme）精确钩子锚点报告

- 官方包：**41.7.0**（`com.ss.android.ugc.aweme_41.7.0.apk`），应用宝分发直链（腾讯官方 CDN）
- 拆包方式：只读 dex 的 string/type 表（`refs/dexclasses.py`），不做全量反编译

## 锚点（已实证存在）

| 用途 | 类名 |
|---|---|
| 视频页（点进单个视频 / 从推荐进） | `com.ss.android.ugc.aweme.detail.ui.DetailActivity` |
| 主界面（首页/朋友/消息/我 四格） | `com.ss.android.ugc.aweme.main.MainActivity` |
| 别人主页 | `com.ss.android.ugc.aweme.profile.ui.UserProfileActivity` |

以上三个都是**未混淆的语义类名**，可直接写死挂 `onResume/onPause/onDestroy`。

## 用它替换什么（现状问题来自 STATUS 0.2.70）

现在 `DouyinPageLogic.scanState` 全部靠扫描猜：
- 「视频缩=true」被当成评论面板 → Dock 反复隐藏恢复原生（原生栏闪 + 底色回来 + 控件全停）；
- 「别人主页」靠「搜作品/作品数/关注钮/获赞粉丝」文字判据，第一拍常不齐 → 进主页 Dock 不立刻消失、
  翻动才收；
- 「聊天/消息列表」靠「按住说话/发消息/互动消息」文字。

换成 Activity 信号后：
- `DetailActivity` 在前台 = 视频页（不是主页、不是聊天、不是消息列表）——评论面板只由面板自身信号判；
- `UserProfileActivity` 在前台 = 别人主页，进页当帧就生效，不用等文字齐；
- `MainActivity` 在前台 = 四格主界面，选中格仍读原生 tab 状态。

## 未做（下一批）

- 本版（0.2.72）只做了微信，抖音这条锚点还没接进 `DouyinPageLogic`。
- 抖音控件层/右侧竖列的容器类名仍是混淆短名，需要另找资源 id 或结构定位；
  文档里「控件固定抬到 Dock 上方 4dp」这条要靠实测坐标 + 宿主自身 margin 通道，不硬位移。

## 0.2.74 已接（本轮）

- 新增 `apps/douyin/DouyinNativePages.java`：钩 DetailActivity / MainActivity /
  UserProfileActivity 的 onCreate/onStart/onResume 与 onPause/onStop/onDestroy
  （8 秒 TTL，只发信号）。
- `DouyinPageLogic.scanState`：
  - 别人主页在前台 → `profilePage=true` 当拍生效，不等「搜作品/获赞+粉丝/关注钮」凑齐；
  - 视频详情页在前台且无主页强信号 → `feedEvidence=true`，翻页瞬间频道词读空
    也不再判成「不是视频页」（竖列消失的根）；同时压掉「作品数先到」把视频页
    误判成主页作品的路径。
- `State.describe()` 追加 `原生页面=(视频页=… 主界面=… 别人主页=…)` 便于真机核对。

未验证：真机。看日志 `抖音:原生页面钩子 N/3 类挂上`。
