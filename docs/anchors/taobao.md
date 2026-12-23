# 淘宝（com.taobao.taobao）精确钩子锚点报告

- 官方包：refs/taobao/taobao.apk（包名/版本已核）
- 抽类方式：只读 dex 类型表（refs/dexclasses.py），不做全量反编译
- 报告日期：2026-12-23（0.2.74）

## 锚点（已实证存在）

| 用途 | 类名 |
|---|---|
| 主页面 Activity | `com.taobao.tao.TBMainActivity` / `com.taobao.tao.welcome.Welcome`（0.2.88 按日志补） |
| 底栏格位 | 首页 / 逛逛 / 购物车 / 我的（仍由控制器读原生底栏子项 + 选中态，未换） |

## 本版做了什么（0.2.74）

1. 新增 `taobao/TaobaoNativePages.java`：钩主页面 Activity 的
   onCreate/onStart/onResume 与 onPause/onStop/onDestroy，只发信号不改像素。
2. `isHomeFor(Activity)` 换成精确判据：主页面类名完全相等才算主页；
   类名没挂上（`mainResolved()==false`）退回旧的「先 attach 的当主页」。
   旧的猜法在二级页抢先 attach 时会把 Dock 挂到那一页上。

## 还没换的（下一批）

购物车结算栏、视频 tab 底色层未换。

## 验证

- 本地：javac 全量 616 源，新增/改动文件零语法错误（其余 100 条是缺 libxposed 的既有错误）。
- 编译与出包走 CI；真机效果未验证，装上看日志 `淘宝:原生页面钩子 挂上`。

## 0.2.88（2026-12-24）：按 0.2.87 日志补主页面容器

用户 12-24 03:08 上传的日志（33 行，只开了淘宝）里：

```
12-24 03:08:18 I [淘宝] Dock:attach 跳过 页=com.taobao.tao.welcome.Welcome 原因=非主页面 homeResolved=true
```

`homeResolved=true` 说明主页面类名解析成功，但淘宝**真正承载首页那排 tab 的 Activity 是
`com.taobao.tao.welcome.Welcome`**（启动后一直停在它里面），`TBMainActivity` 只在类型表里存在、
没被拉起来。所以 `isHomeFor` 永远为 false → attach 每一页都跳过 → 认栏一次都没被调用、
0.2.84/0.2.86/0.2.87 三轮日志里淘宝一行 `Dock:认栏调用` 都没有。

改动：`TaobaoNativePages` 主页容器改成两个 —— `TBMainActivity` + `welcome.Welcome`，
两个都挂生命周期钩子、`isMainClass` 两个都算；`hook()` 日志逐类打印挂上的方法数。
二级页仍是别的 Activity，`isHomeFor` 照样拦住；`coversBarHides()` 的盖层判定不动。

下一步（等新日志）：欢迎页/首页能走到 attach 后，log 里应有
`Dock:认栏调用 页=com.taobao.tao.welcome.Welcome` 与 `底栏探针 <类名#id>`，
拿到那条就是淘宝的 `BAR_ANCHOR`（清单第 6 节：淘宝用资源 id）。

## 0.2.89 日志实证（2026-12-24 03:52，用户上传）

0.2.88 把主页面容器补成 `TBMainActivity + welcome.Welcome` 后，0.2.89 日志里淘宝
装扮的闸门通了，认栏/替换/去底色/角标全部有成功记录：

```
12-24 03:52:51 I [淘宝] Dock:认栏调用 页=com.taobao.tao.welcome.Welcome
12-24 03:52:51 I [淘宝] 底栏探针 com.taobao.tao.navigation.TBFragmentTabHost#tabhost 尺寸=394x56dp 子项=2 树=[...TabWidget#tabs]
12-24 03:52:51 I [淘宝] 认栏 结果=成功 耗时=0ms 来源=识别 详情=com.taobao.tao.navigation.TBFragmentTabHost#tabhost
12-24 03:52:51 I [淘宝] Dock:Dock 已挂上（com.taobao.tao.navigation.TBFragmentTabHost 1280x182 @0,2525 tabs=5）
12-24 03:52:51 I [淘宝] 替换 结果=成功 耗时=0ms 来源=attach 详情=com.taobao.tao.navigation.TBFragmentTabHost 1280x182 @0,2525 tabs=5
12-24 03:52:51 I [淘宝] Dock:底栏底色摘掉 底部整宽底色 ImageView 1280x487
12-24 03:52:51 I [淘宝] 去底色 结果=成功 耗时=0ms 来源=hook:bgClear 详情=底部整宽底色 ImageView 1280x487
12-24 03:52:51 I [淘宝] Dock:角标=[0, 0, 2, 0, 0]
12-24 03:52:51 I [淘宝] 角标 结果=成功 耗时=0ms 来源=hook:badge 详情=Dock
12-24 03:52:51 I [淘宝] Dock:淘宝领券横条已抬到 Dock 上方（id，高 123px，Dock 上沿 2473，目标底边 2460）
```

**锚点定死**：`com.taobao.tao.navigation.TBFragmentTabHost#tabhost`
（`TaobaoDockController.BAR_ANCHOR`，0.2.90 写入）。

## 0.2.90：锚点写入 + 淘宝认栏几何判据删除

- `BAR_ANCHOR` 写入 `com.taobao.tao.navigation.tbfragmenttabhost#tabhost`（本档上面那条日志的探针原文）。
- `findTabLayout` 只走 `findExactAnchor`；`findByHints` / `findTabLayoutByShape` /
  `findBarByChildren` 及其专用辅助（`looksLikeTabStrip*` / `hasIconOrText` / `hasClickableChild`）删除，
  淘宝的认栏几何判据不再参与（调用数：3→0）。
- `findExactAnchor` 补「锚点已命中但 0x0 未布局完先接管」，冷启动第一帧不用等下一轮。

## 日志里看到的其它情况（记下来，没动）

- 购物车抬高诊断：`sel=0/1`（当时不在购物车格），`非购物车格` 属正常；没有购物车页的样本。
- 视频采样：`SurfaceControl$CaptureArgs` 类不存在 → 降级 PixelCopy（`code=3` 画面受保护），
  暂无改动。
- 进详情页 `Dock:attach 跳过 页=NewDetailActivity 原因=非主页面` 属正常闸门。
