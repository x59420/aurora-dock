package com.hoverbar.app.apps.douyin;

import android.view.View;

import java.util.WeakHashMap;

/**
 * 原生底栏行 alpha 压零/还原：玻璃盖在原生行上面，原生图标不能
 * 透出来；只压 alpha 不改可见性，不触发宿主重布局。原值登记，
 * 设置开关关掉时还原，原生底栏能回来用。
 */
public final class DouyinSelfMask {

    private static final WeakHashMap<View, Float> ORIGINAL = new WeakHashMap<>();

    private DouyinSelfMask() {
    }

    public static void mask(View v) {
        if (v == null) return;
        try {
            if (!ORIGINAL.containsKey(v)) ORIGINAL.put(v, v.getAlpha());
            if (v.getAlpha() != 0f) v.setAlpha(0f);
        } catch (Throwable ignored) {
        }
    }

    /** 我们压 0 之前它原本的 alpha；没压过返回当前值（角标识别用）。 */
    public static float effectiveAlpha(View v) {
        if (v == null) return 1f;
        Float orig = ORIGINAL.get(v);
        if (orig != null) return orig;
        try {
            return v.getAlpha();
        } catch (Throwable t) {
            return 1f;
        }
    }

    public static void restore(View v) {
        if (v == null) return;
        try {
            Float orig = ORIGINAL.remove(v);
            v.setAlpha(orig != null ? orig : 1f);
        } catch (Throwable ignored) {
        }
    }

    /** 换钩子（0.2.86）：宿主把我们摘掉的底色 / 压成 0 的 alpha 写回来，这一下直接吞掉。 */
    private static volatile boolean bgHookTried;

    public static void installBgWriteHook(ClassLoader cl) {
        if (bgHookTried) return;
        bgHookTried = true;
        try {
            com.hoverbar.app.BgWriteHook.install(cl, DouyinSelfMask::hookBlocked);
        } catch (Throwable ignored) {
        }
    }

    /** 这一层是不是已经登记过（摘过底色 / 压过 alpha）：是就拦下宿主的写入。 */
    private static boolean hookBlocked(View v) {
        if (v == null) return false;
        synchronized (ORIGINAL) {
            if (ORIGINAL.containsKey(v)) return true;
        }
        return false;
    }

}
