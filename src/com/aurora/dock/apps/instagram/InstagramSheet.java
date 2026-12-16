package com.aurora.dock.apps.instagram;

import android.app.Activity;
import android.graphics.Rect;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;

import com.aurora.dock.Glass;

import java.util.ArrayDeque;
import java.util.WeakHashMap;

/**
 * Instagram 评论 / 分享 / 更多面板是不是开在最上面（用户 2026-12-16
 * 22:39：Reels 点评论/分享/更多，Dock 没收起来）。
 *
 * 旧路为什么没收：平台 bottomSheetOpen 只在 sheetsHide 宿主的自愈
 * 复查里跑，IG 没开这个开关；显隐主路径又在视频格（Reels）直接
 * 「保留 Dock」返回，面板判据根本没机会执行。现在走 sheetOpen
 * 能力位（平台在视频格保留之前判，见 GlassDockController ①.8），
 * 判据全在 IG 分类里，平台无包名分支。
 *
 * 认法（官方包 459 资源名取证）：Reels 的评论/分享/更多都挂在
 * clips_bottom_sheet_fragment_transaction_view / bottom_sheet_container
 * 一类底部面板容器里。资源名带 bottom_sheet / modal_sheet，或类名
 * 带 BottomSheet，再加几何闸：整宽（≥85% 屏宽）、高 ≥10% 屏高
 * （更多菜单只有四五条选项）、底边铺到屏底 90% 以下、顶边不在
 * 屏顶 8% 内（整页不是面板）、可见且 alpha 不低。feed/Reels 本体
 * 没有这类 id，不会误收；面板关掉容器 GONE/离树即恢复。
 *
 * 节奏：tick 每 200ms 调一次，扫描 100ms 节流沿用上次结果；
 * 不做长粘滞，关面板下一轮就放 Dock 回来。认到/放开各打一行
 * 日志（带容器名与几何），真机没收时能看是没认到还是几何没过。
 */
public final class InstagramSheet {

    private InstagramSheet() {}

    private static final class State {
        long scanAt;
        boolean held;
        String heldName = "";
    }

    private static final WeakHashMap<Activity, State> STATES =
            new WeakHashMap<Activity, State>();

    public static boolean sheetOpen(Activity act, View decor, View bar,
                                    View shield, View layerView) {
        if (!(decor instanceof ViewGroup)) return false;
        State st = act == null ? null : STATES.get(act);
        if (st == null && act != null) {
            st = new State();
            STATES.put(act, st);
        }
        long now = SystemClock.uptimeMillis();
        if (st != null && now - st.scanAt < 100L) return st.held;
        if (st != null) st.scanAt = now;
        boolean found = false;
        String foundName = "";
        try {
            int sw = decor.getWidth();
            int sh = decor.getHeight();
            if (sw <= 0 || sh <= 0) return st != null && st.held;
            int[] decorLoc = new int[2];
            decor.getLocationInWindow(decorLoc);
            ArrayDeque<View> q = new ArrayDeque<View>();
            q.add(decor);
            int budget = 9000;
            while (!q.isEmpty() && budget-- > 0) {
                View v = q.poll();
                if (v == null || v.getVisibility() != View.VISIBLE) continue;
                if (v == bar || v == shield || v == layerView) continue;
                if (v.getAlpha() < 0.5f) continue;
                if (looksLikeSheet(v)) {
                    Rect r = rectIn(v, decor, decorLoc);
                    if (r.width() >= sw * 0.85f
                            && r.height() >= sh * 0.10f
                            && r.height() <= sh * 0.92f
                            && r.bottom >= sh * 0.90f
                            && r.top >= sh * 0.08f
                            && hasVisibleContent(v, sw)) {
                        found = true;
                        foundName = nameOf(v) + " " + r.width() + "x" + r.height()
                                + "@" + r.top;
                        break;
                    }
                }
                if (v instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) v;
                    for (int i = 0; i < g.getChildCount(); i++) {
                        q.add(g.getChildAt(i));
                    }
                }
            }
        } catch (Throwable ignored) {
            found = false;
        }
        if (st != null && found != st.held) {
            Glass.log(found
                    ? "Dock:Instagram 评论/分享/更多面板开着，Dock 收起（" + foundName + "）"
                    : "Dock:Instagram 面板关了，Dock 放回");
        }
        if (st != null) {
            st.held = found;
            st.heldName = foundName;
        }
        return found;
    }

    /** 常驻空容器（stub/事务容器关面板时还在树里）不算面板：
     *  里面须有可见的整宽内容层，面板真开着才有。 */
    private static boolean hasVisibleContent(View root, int sw) {
        ArrayDeque<View> q = new ArrayDeque<View>();
        q.add(root);
        int budget = 600;
        while (!q.isEmpty() && budget-- > 0) {
            View v = q.poll();
            if (v == null || v.getVisibility() != View.VISIBLE) continue;
            if (v != root && v.getWidth() >= sw * 0.5f && v.getHeight() >= 40
                    && v.getAlpha() >= 0.5f) {
                return true;
            }
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) q.add(g.getChildAt(i));
            }
        }
        return false;
    }

    private static boolean looksLikeSheet(View v) {
        String cls = v.getClass().getSimpleName();
        if (cls != null && cls.contains("BottomSheet")) return true;
        String idName = idNameOf(v);
        return idName != null && (idName.contains("bottom_sheet")
                || idName.contains("modal_sheet"));
    }

    private static String nameOf(View v) {
        String idName = idNameOf(v);
        return idName != null && idName.length() > 0
                ? idName : v.getClass().getSimpleName();
    }

    private static String idNameOf(View v) {
        try {
            if (v.getId() != View.NO_ID) {
                return v.getResources().getResourceEntryName(v.getId());
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static Rect rectIn(View v, View decor, int[] decorLoc) {
        int[] loc = new int[2];
        v.getLocationInWindow(loc);
        int left = loc[0] - decorLoc[0];
        int top = loc[1] - decorLoc[1];
        return new Rect(left, top, left + v.getWidth(), top + v.getHeight());
    }
}
