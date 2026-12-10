package com.aurora.dock;

import android.graphics.Bitmap;
import android.view.View;

import java.util.WeakHashMap;

/**
 * 一格图标从哪来：**优先用宿主自己那份图形，其次内建原生矢量，最后才是手绘兜底。**
 *
 * 顺序是有讲究的：
 *   ① 内建原生矢量（{@link NativeAssets}）—— 形状是官方包里的原始矢量，最准最清；
 *   ② 宿主当前的图标 drawable（{@link NativeIcons}）—— 版本换来换去也永远对得上；
 *   ③ 手绘（{@link HostIcons}）—— 前两条都拿不到时才出来，只求别开天窗。
 *
 * 不管哪一条，出来的都是**纯形状位图**（颜色由渲染层统一涂：未点跟着玻璃内容色、
 * 点击与拖动高亮用宿主强调色），所以整排看着是一套。
 */
final class IconPick {

    /**
     * 取形缓存的存活时间。
     *
     * 以前是 2.5 秒 —— 每 2.5 秒把格子重新画一遍。宿主底栏有选中过渡动画时，
     * 每次重取都可能落到动画的另一个中间帧，隔几秒图标就换一个样子（用户报的
     * 「QQ 图标过一会会变动」就是这么来的）。现在放到 60 秒：正常使用中基本只取一次，
     * 真正换图标（切 tab / 换主题 / 底栏重建）由 {@link #invalidate()} 立刻作废。
     */
    private static final long TTL = 60000L;
    private static final WeakHashMap<View, NativeIcons.Variant> CACHE = new WeakHashMap<>();
    private static final WeakHashMap<View, Long> STAMP = new WeakHashMap<>();

    private IconPick() {
    }

    private static NativeIcons.Variant grab(View cell, boolean selected, NativeIcons.Shot shot) {
        if (cell == null) return null;
        long now = android.os.SystemClock.uptimeMillis();
        synchronized (CACHE) {
            NativeIcons.Variant v = CACHE.get(cell);
            Long at = STAMP.get(cell);
            if (v != null && at != null && now - at < TTL) return v;
        }
        NativeIcons.Variant v = null;
        try {
            v = NativeIcons.capture(cell, selected, shot);
            // 抓回来的两套各过一道闸：带底色 / 实心色块 / 空图一律丢掉。
            // 丢掉之后上层会退到内置矢量或手绘，不会把一块色块画到玻璃上。
            scrub(v);
        } catch (Throwable ignored) {
        }
        synchronized (CACHE) {
            CACHE.put(cell, v);
            STAMP.put(cell, now);
        }
        return v;
    }

    /** 抓回来的图标过质量闸，不合格的一份直接置空。 */
    private static void scrub(NativeIcons.Variant v) {
        if (v == null) return;
        if (v.line != null && !NativeIcons.usableIcon(v.line)) v.line = null;
        if (v.fill != null && !NativeIcons.usableIcon(v.fill)) v.fill = null;
        if (v.line == null && v.fill == null) v.keepColor = false;
    }

    /** 底栏换了 / 主题变了：把旧的取形结果整体丢掉。 */
    static void invalidate() {
        synchronized (CACHE) {
            CACHE.clear();
            STAMP.clear();
        }
    }

    /**
     * 填一格。
     *
     * @param cell 宿主底栏里对应的那一格（可以为 null：认不出格子时只用内建资源）
     */
    static void put(String pkg, String label, int index, int count, float density,
                    View cell, boolean selected, NativeIcons.Shot shot,
                    Bitmap[] lines, Bitmap[] fills, boolean[] keeps) {
        Bitmap line = null;
        Bitmap fill = null;
        boolean keep = false;
        // ① 有官方矢量资源的宿主（微信 / 小红书 / QQ / YouTube）：**一律用矢量**。
        //
        //    0.1.30 是反过来的 —— 先抓宿主当前的图标，抓不到才用矢量。结果就出在「抓」这一步：
        //    抓下来的是「那一刻的渲染结果」，不是图标本身。
        //      · 带底色的格子被整块画下来 → 玻璃层再着一次色 → 一整块实心色（用户报的
        //        「淘宝 / 得物 / 拼多多 / YouTube 实心图标直接填满了」）；
        //      · 缩放裁切带一圈糊边 → 缩到 24dp 就发虚（「小红书图标太模糊」）；
        //      · 自绘图标每帧画的东西不一样 → 隔几秒换一个样子（「QQ 图标过一会会变动」）。
        //    矢量没有这三个问题：形状是官方包里的原图、任意尺寸都锐利、而且是静态的。
        // 0.1.32：**有内置矢量的宿主，一律不再碰宿主自己的图标**。
        // 以前这里只写了「优先用矢量」，但下面第 ② 步还在：一旦某格 slotFor 对不上
        // （宿主改了格子数），就会回落到「运行时抓宿主那一格」。那一抓就会带出过渡帧、
        // 底色和缩放误差 —— 用户看到的就是「实心块 / 糊边」。现在加一个硬开关：
        // 只要这家有内置资源，取形这条路整个关掉，缺口由手绘兜底。
        boolean builtin = NativeAssets.has(pkg);
        if (builtin) {
            line = NativeAssets.icon(pkg, index, count, density, false);
            fill = NativeAssets.icon(pkg, index, count, density, true);
            // 内置矢量里也有多色的（小红书中间那颗「红底白加号」）：留着原色，
            // 一着色就压成单色剪影，看着就是「一块实心色块」。
            // 0.1.33：只按**选中态**那一份判断要不要保留原色。
            // 官方那几套（QQ 蓝底白图 / 淘宝橙色 / 小红书红）本身就是彩色的，
            // 而线框版是单色，必须交给渲染层 tint —— 以前一个布尔同时管两份，
            // 结果线框在深色玻璃上永远是黑的（看着就是「没图标」）。
            keep = NativeAssets.brandColored(fill);
        }
        // ② 没有内置资源的宿主（贴吧 / 阿里云盘 / 腾讯先锋 / 番茄小说）：
        //    **先走自绘**（{@link HostIcons} 里每家一张顺序表，一套线框一套实心，
        //    同一个形状两种画法）。只有自绘认不出这一格（返回 null）才去宿主底栏取形。
        //
        //    0.1.37 用户点名的现象：「贴吧除了首页，另外三个 tab 的实心直接填充满了」。
        //    根因就在取形那条路：宿主大多只给一套图，另一套由 {@link ShapeKit} 从这一套
        //    「灌内部」推出来 —— 灌出来就是把轮廓填成一整块实色，孔洞全糊死。
        //    自绘有现成的两套，不需要推，所以能自绘就绝不去抓。
        //
        //    0.1.47 例外：贴吧用户连着两版要求「把别人的 tab 图标移植过来」。
        //    参考项目（ForbidAd4TieBa）的做法是**根本不动原生图标**：它的底栏是
        //    MainTabBottomOptIndicator + getContentTv 那一套，图标永远是宿主自己画的。
        //    所以这一家把顺序倒过来：先取宿主原生那一格（含它的两套状态），
        //    取不到才用我们的自绘。形状从此跟原生一模一样，换版本也跟得上。
        if (!builtin && Hosts.nativeFirst(pkg) && line == null && fill == null && cell != null) {
            NativeIcons.Variant v0 = grab(cell, selected, shot);
            if (v0 != null) {
                line = v0.line;
                fill = v0.fill;
                keep = v0.keepColor;
            }
        }
        if (!builtin && line == null && fill == null
                && HostIcons.kindOf(pkg, label, index, count) >= 0) {
            line = HostIcons.line(pkg, label, index, count, density);
            fill = HostIcons.fill(pkg, label, index, count, density);
        }
        // ③ 自绘也认不出这一格：从宿主自己的底栏取那一格（老路，兜底用）。
        //    取形会把 StateListDrawable 的「未选中 / 选中」两态都解析出来，等于直接拿到
        //    原生那两套图。抓回来的东西要过质量闸（见 grab 里的 scrub）——
        //    带底色 / 实心色块 / 空图一律丢掉，宁可走手绘也不拿一块色块顶替。
        if (!builtin && line == null && fill == null && cell != null) {
            NativeIcons.Variant v = grab(cell, selected, shot);
            if (v != null) {
                line = v.line;
                fill = v.fill;
                keep = v.keepColor;
            }
        }
        // ③ 手绘兜底：前两条一点没拿到才用，只求别开天窗。
        if (line == null && fill == null) {
            line = HostIcons.line(pkg, label, index, count, density);
            fill = HostIcons.fill(pkg, label, index, count, density);
        }
        // 只拿到一套（宿主自绘格子 / 状态列表里只有一份）时，从这一套**推**出另一套：
        // 实心取轮廓变线框、线框填内部变实心。推出来的形状和原来那份完全一致，
        // 拖动时「实心跟手」才成立。
        if (line == null && fill != null) line = ShapeKit.other(fill, false);
        if (fill == null && line != null) fill = ShapeKit.other(line, true);
        // 实在推不出来（图太小 / 全空）才共用同一张 —— 绝不能让线性版和实心版是两个图形。
        if (line == null) line = fill;
        if (fill == null) fill = line;
        if (lines != null && index < lines.length) lines[index] = line;
        if (fills != null && index < fills.length) fills[index] = fill;
        if (keeps != null && index < keeps.length) keeps[index] = keep;
    }
}
