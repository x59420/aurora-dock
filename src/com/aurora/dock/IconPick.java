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

    /** 取形有点贵（要把宿主的 drawable 栅格化），一格 2.5 秒内只取一次。 */
    private static final long TTL = 2500L;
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
        } catch (Throwable ignored) {
        }
        synchronized (CACHE) {
            CACHE.put(cell, v);
            STAMP.put(cell, now);
        }
        return v;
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
        // ① 微信：官方 SVG 矢量内置资源，一行不动。
        if (Hosts.WX.equals(pkg) && NativeAssets.has(pkg)) {
            line = NativeAssets.icon(pkg, index, count, density, false);
            fill = NativeAssets.icon(pkg, index, count, density, true);
            keep = false;
        }
        // ② 其余宿主：**直接从宿主自己底栏上取那颗原生图标**。
        //    这是唯一能跟着版本走的路 —— 内置资源是照某个版本画的，宿主一改版就对不上
        //    （用户报的「你查的版本不对」就是这个问题）。取形会把 StateListDrawable 的
        //    「未选中 / 选中」两态都解析出来，等于直接拿到原生那两套图。
        if (line == null && fill == null && cell != null) {
            NativeIcons.Variant v = grab(cell, selected, shot);
            if (v != null) {
                line = v.line;
                fill = v.fill;
                keep = v.keepColor;
            }
        }
        // ③ 取不到（宿主自绘 / 这一帧还没布局）= 内建原生资源兜底（小红书 / QQ / YouTube）。
        if (line == null && fill == null && NativeAssets.has(pkg)) {
            line = NativeAssets.icon(pkg, index, count, density, false);
            fill = NativeAssets.icon(pkg, index, count, density, true);
        }
        // ④ 手绘兜底：前三条一点没拿到才用，只求别开天窗。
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
