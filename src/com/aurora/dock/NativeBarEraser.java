package com.aurora.dock;

import android.graphics.Canvas;
import android.view.View;

import java.util.WeakHashMap;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

/**
 * 虚拟底栏宿主的「删除原生底栏」（用户 2026-12-16 定：要和真实底栏软件一样，
 * 删除原生底栏、Dock 直接替代，不是盖带遮住）。
 *
 * 虚拟宿主（Spotify/X/GitHub/Threads/Play/ChatGPT/Muse）的原生底栏没有
 * 独立 View——它画在整屏 Compose/Litho 画布里，visibility/alpha/高度归零
 * 都无从下手，整块画布藏掉等于整屏没了。能真正「删掉」它的办法是在绘制层
 * 动手：hook 承载画布的 View.draw，绘制前把画布裁到原生底栏上边（镜面 Y）
 * 为止，底栏那一条的像素根本不画出来——和真实底栏 alpha 归零是同一个效果，
 * 不是盖一层东西遮住。
 *
 * 点击通道不受影响：语义/Provider 节点、触摸分发都不走 draw，节点照常在，
 * 虚拟点击照常派发（先记录节点再隐藏这条天然满足）。盖带/镜像只剩兜底
 * 填充作用（把内容延伸进底栏那一条，免得露窗口底色）。
 *
 * 只登记虚拟宿主的画布 View；Dock 收起/拆除时停用并 invalidate，原生栏
 * 立刻回来（二级页/输入法/播放页不许把宿主自己的栏删掉）。
 */
public final class NativeBarEraser {

    private static final class Erase {
        int clipWindowY;
        boolean enabled;
    }

    private static final WeakHashMap<View, Erase> REGISTRY =
            new WeakHashMap<View, Erase>();
    private static boolean hooked;

    private NativeBarEraser() {
    }

    private static void ensureHook() {
        synchronized (REGISTRY) {
            if (hooked) return;
            hooked = true;
        }
        try {
            XposedBridge.hookAllMethods(View.class, "draw", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    try {
                        if (!(param.thisObject instanceof View)) return;
                        View v = (View) param.thisObject;
                        Erase e;
                        synchronized (REGISTRY) {
                            e = REGISTRY.get(v);
                        }
                        if (e == null || !e.enabled) return;
                        if (param.args == null || param.args.length < 1
                                || !(param.args[0] instanceof Canvas)) return;
                        Canvas canvas = (Canvas) param.args[0];
                        int[] loc = new int[2];
                        v.getLocationInWindow(loc);
                        int clipLocal = e.clipWindowY - loc[1];
                        if (clipLocal >= v.getHeight()) return;
                        int save = canvas.save();
                        canvas.clipRect(0, 0, v.getWidth(), Math.max(0, clipLocal));
                        param.setObjectExtra("auroraSave", Integer.valueOf(save));
                    } catch (Throwable ignored) {
                    }
                }

                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        Object extra = param.getObjectExtra("auroraSave");
                        if (!(extra instanceof Integer)) return;
                        if (param.args == null || param.args.length < 1
                                || !(param.args[0] instanceof Canvas)) return;
                        ((Canvas) param.args[0]).restoreToCount(
                                ((Integer) extra).intValue());
                    } catch (Throwable ignored) {
                    }
                }
            });
        } catch (Throwable t) {
            Glass.warnOnce("bar-eraser-hook", "Dock:原生底栏删除 hook 挂不上 " + t);
        }
    }

    /** 登记一块承载原生底栏的画布；clipWindowY = 原生底栏上边（窗口坐标）。 */
    public static void register(View v, int clipWindowY) {
        if (v == null || clipWindowY <= 0) return;
        // 防误删自家玻璃画布（0.2.17 Dock 被自己裁掉）：祖先链上有
        // com.aurora.dock 的 View 一律不登记。
        try {
            View cur = v;
            int depth = 0;
            while (cur != null && depth++ < 12) {
                if (cur.getClass().getName().startsWith("com.aurora.dock")) return;
                android.view.ViewParent parent = cur.getParent();
                cur = parent instanceof View ? (View) parent : null;
            }
        } catch (Throwable ignored) {
        }
        ensureHook();
        synchronized (REGISTRY) {
            Erase e = REGISTRY.get(v);
            if (e == null) {
                e = new Erase();
                REGISTRY.put(v, e);
            }
            e.clipWindowY = clipWindowY;
        }
    }

    public static void setEnabled(View v, boolean enabled) {
        if (v == null) return;
        boolean changed = false;
        synchronized (REGISTRY) {
            Erase e = REGISTRY.get(v);
            if (e != null && e.enabled != enabled) {
                e.enabled = enabled;
                changed = true;
            }
        }
        if (changed) {
            try {
                v.invalidate();
            } catch (Throwable ignored) {
            }
        }
    }

    public static void unregister(View v) {
        if (v == null) return;
        synchronized (REGISTRY) {
            REGISTRY.remove(v);
        }
        try {
            v.invalidate();
        } catch (Throwable ignored) {
        }
    }
}
