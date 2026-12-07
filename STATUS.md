# Aurora Dock 状态

## 当前版本
**0.1.31（versionCode 31）**，包名 `com.aurora.dock`，签名沿用同一把 keystore（SHA-256 34d880…e37d）。

## 本轮（0.1.31）改了什么 —— 按用户报的五条

1. **微信不动**（用户明确要求，`WxDockController` 一行没碰）。
2. **QQ 图标过一会会变** → 取形缓存 2.5s → 60s；QQ 走内置官方矢量，不再运行时抓。
3. **小红书图标模糊 / 中间一块红色＋**
   - 模糊：改走内置矢量（`NativeAssets`），不再缩放裁切抓来的位图；
   - 红块：`looksPhotographic` 重写（色相 + 饱和度判多色），红底白加号 → 保留原色；
     `ic_xhs_post.xml` 重画成「红圆 + 白加号」两层。
4. **淘宝 / 得物 / 拼多多 / YouTube 实心图标填满**
   - YouTube 走内置矢量（`ic_yt_*`）；
   - 淘宝 / 得物 / 拼多多 没有内置资源，仍走取形，但新增 `NativeIcons.usableIcon` 质量闸：
     四角透明、覆盖率 2%~90%、外框填充率 ≤0.97、大块实心（cov>0.62 且 fill>0.93）直接丢。
     丢掉后退内置矢量或手绘，不再拿色块顶替。
5. **小红书中间按钮没反应** → `tapTabRobust` 补点前加 `h.popups > 0` 判断（已弹面板就不再补点）。

## 架构（这版定下来的优先级）
`IconPick.put()`：
1. 有内置官方矢量（微信 / 小红书 / QQ / YouTube）→ 直接用；
2. 没有 → 从宿主底栏取形（`NativeIcons.capture`）+ 质量闸（`scrub`）；
3. 再没有 → `HostIcons` 手绘兜底。

## 算法验证（本地 Python 复刻同一套判据）
- 红底白加号 → keepColor=True
- 黑色线框图标 → False（跟着玻璃着色）
- 纯红实心图标 → False
- 微信绿实心 → False
- 彩色头像 → True

## 产物自检
- `gradle assembleRelease` 通过（Gradle 9.7.1 + JDK 21 + compileSdk 37）。
- versionCode 31 / versionName 0.1.31；`assets/xposed_init` = com.aurora.dock.WxEntry；
  scope.list 七行；module.prop 0.1.31；签名 34d880…（与 0.1.30 同一把，可直接覆盖安装）。
- dex 里确认存在：IconPick / NativeIcons / ShapeKit / NativeAssets / HostIcons；
  `usableIcon`、`looksPhotographic` 各一份。
- **没有真机验证**：图标是否与各家原生一致、QQ 是否还会自己变、小红书中间按钮能否弹出、
  淘宝/得物/拼多多的实心态是否还会填满，这四项要装上看。

## 没动的地方
玻璃参数、形状、尺寸档位、设置页布局、显隐判据、YouTube 点击、拼多多领券、小红书底色清扫。
