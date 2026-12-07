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
        // QQ / 小红书 / 淘宝 / 拼多多 / 得物：**不取原生**，两套都由 HostIcons 画。
        // 这五家的原生图给不出一致的「线框 + 实心」，抓来抓去只会得到「实心就是线框那张」
        // —— 用户看到的就是「线框和实心不一致」「长按拖动实心不跟手」。
        if (Hosts.selfDrawn(pkg)) {
            line = HostIcons.line(pkg, label, index, count, density);
            fill = HostIcons.fill(pkg, label, index, count, density);
            keep = false;
        } else if (cell != null && !NativeAssets.has(pkg)) {
            NativeIcons.Variant v = grab(cell, selected, shot);
            if (v != null) {
                line = v.line;
                fill = v.fill;
                keep = v.keepColor;
            }
        }
        if (line == null && fill == null) {
            // 取形这条路一点没拿到（宿主自绘 / 认不出格子）：退回内建矢量或手绘。
            line = HostIcons.line(pkg, label, index, count, density);
            fill = HostIcons.fill(pkg, label, index, count, density);
        }
        // 只拿到一套时两边共用同一张 —— 绝不能让线性版和实心版是两个不同的图形，
        // 否则长按拖动经过那一格会「换了个图标」（0.1.25 的老毛病）。
        if (line == null) line = fill;
        if (fill == null) fill = line;
        if (lines != null && index < lines.length) lines[index] = line;
        if (fills != null && index < fills.length) fills[index] = fill;
        if (keeps != null && index < keeps.length) keeps[index] = keep;
    }
}
