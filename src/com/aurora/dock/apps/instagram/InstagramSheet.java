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
 * 节奏：tick 每 200ms 调一次，扫描 100ms 节流沿用上次结果。
 * 认到/放开各打一行日志（带容器名与几何）。
 *
 * 2026-12-17 日志判读（用户：评论区翻动 Dock 会出现、分享 Dock 没收）：
 * 面板开着时日志里「面板关了放回」每约 2 秒翻一次 —— 全树 BFS 每拍
 * 重认，评论列表一翻树变大/顺序变，9000 预算或 alpha 剪枝就把面板
 * 漏掉一拍，Dock 闪出来。改锁存：认到的面板 View 记下来，后续只
 * 验它还挂着/可见/有内容，不再全树重认；连续 4 拍验不过才放回。
 * 分享面板从没认到过（日志无命中），几何闸放宽（内缩悬浮面板
 * 宽/底边都不到旧闸），名字补 share_sheet 一类，近失打诊断日志
 * （名字+几何，5 秒一条），下一轮日志能看清分享容器长什么样。
 */
public final class InstagramSheet {

    private InstagramSheet() {}

    private static final class State {
        long scanAt;
        boolean held;
        String heldName = "";
        /** 锁存的面板 View：认到后只验它，不全树重认（翻评论漏认闪 Dock）。 */
        java.lang.ref.WeakReference<View> heldView;
        int missStreak;
        String nearMissKey = "";
        long nearMissAt;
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
        if (st != null && now - st.scanAt < 32L) return st.held;
        if (st != null) st.scanAt = now;
        // 锁存优先：面板还挂着就一直收，翻评论/滚动不重认、不闪。
        if (st != null && st.heldView != null) {
            View hv = st.heldView.get();
            if (hv != null && hv.isAttachedToWindow()
                    && hv.getVisibility() == View.VISIBLE
                    && hv.getAlpha() >= 0.1f
                    && hv.getWidth() > 0 && hv.getHeight() > 0) {
                // 分享面板翻动硬收（用户 2026-12-19）：锁存验活不再要求
                // hasVisibleContent——面板内滚动回收节点时它会假阴性，
                // 连续 miss 放行 Dock 冒出来。容器还挂着/可见/有尺寸
                // 就是面板还在，关面板容器必 GONE/离树。
                st.missStreak = 0;
                return true;
            }
            // 连续 10 拍（约 2 秒）验不过才算真关了，翻动抖动不放 Dock。
            if (++st.missStreak < 10) return true;
            st.heldView = null;
            st.missStreak = 0;
            st.held = false;
            Glass.log("Dock:Instagram 面板关了，Dock 放回");
        }
        boolean found = false;
        String foundName = "";
        View foundView = null;
        try {
            int sw = decor.getWidth();
            int sh = decor.getHeight();
            if (sw <= 0 || sh <= 0) return st != null && st.held;
            int[] decorLoc = new int[2];
            decor.getLocationInWindow(decorLoc);
            ArrayDeque<View> q = new ArrayDeque<View>();
            q.add(decor);
            int budget = 16000;
            while (!q.isEmpty() && budget-- > 0) {
                View v = q.poll();
                if (v == null || v.getVisibility() != View.VISIBLE) continue;
                if (v == bar || v == shield || v == layerView) continue;
                // alpha 低不剪子树：滚动/转场时祖先 alpha 抖一下，
                // 以前整棵面板被剪掉一拍，Dock 就闪出来。
                if (looksLikeSheet(v) && v.getAlpha() >= 0.1f) {
                    Rect r = rectIn(v, decor, decorLoc);
                    // 分享是内缩悬浮面板：宽不到整屏、底边不到屏底，
                    // 旧闸（85% 宽 / 底边 90%）永远过不了。放宽到
                    // 70% 宽 / 底边 78%，高 12%~96%，顶边不在屏顶 4%。
                    boolean geo = r.width() >= sw * 0.70f
                            && r.height() >= sh * 0.12f
                            && r.height() <= sh * 0.96f
                            && r.bottom >= sh * 0.78f
                            && r.top >= sh * 0.04f;
                    if (geo && hasVisibleContent(v, sw)) {
                        found = true;
                        foundView = v;
                        foundName = nameOf(v) + " " + r.width() + "x" + r.height()
                                + "@" + r.top;
                        break;
                    }
                    if (st != null && r.width() >= sw * 0.5f
                            && r.height() >= sh * 0.08f) {
                        String key = nameOf(v) + " " + r.width() + "x" + r.height()
                                + "@" + r.top + " geo=" + geo;
                        if (!key.equals(st.nearMissKey)
                                && now - st.nearMissAt > 5000L) {
                            st.nearMissKey = key;
                            st.nearMissAt = now;
                            Glass.log("Dock:Instagram 面板近失 " + key
                                    + " 屏=" + sw + "x" + sh);
                        }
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
            if (found && foundView != null) {
                st.heldView = new java.lang.ref.WeakReference<View>(foundView);
                st.missStreak = 0;
            }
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
                || idName.contains("modal_sheet")
                || idName.contains("share_sheet")
                || idName.contains("direct_share")
                || idName.contains("clips_share"));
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
