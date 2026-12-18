package com.aurora.dock.apps.douyin;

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

    public static void restore(View v) {
        if (v == null) return;
        try {
            Float orig = ORIGINAL.remove(v);
            v.setAlpha(orig != null ? orig : 1f);
        } catch (Throwable ignored) {
        }
    }
}
