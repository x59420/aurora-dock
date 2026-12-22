package com.hoverbar.app.apps.instagram;

import android.app.Activity;
import android.graphics.Rect;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;

import com.hoverbar.app.Glass;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Locale;
import java.util.WeakHashMap;

/**
 * Instagram 别人主页（推入的二级页）是不是开在最上面（用户 2026-12-17
 * 18:06：去别人首页 Dock 没有隐藏）。
 *
 * 为什么旧判据全漏：IG 推入别人主页时原生底栏原地不动、位置也对，
 * 内容又停在底栏上沿——「另一 Activity / 底栏不在原位 / 整页盖住底栏」
 * 三条几何判据一条都不成立；IG 又没开 backMeansPushed /
 * pagedPushCounts，换页指纹也不跑。Dock 就一直挂在别人主页上。
 *
 * 认法（官方包资源名取证）：推入页顶栏左上角有返回键
 * action_bar_button_back（另有 back_button / header_back_button /
 * fake_action_bar_back_button 同族），自己主页顶栏是用户名+菜单、
 * 首页/Reels/搜索/私信根页都没有这个键。资源名带 back_button 或
 * contentDescription 是返回/back，再加几何闸：贴左（左沿 <25% 屏宽）、
 * 贴顶（顶沿 <16% 屏高）、尺寸像一颗顶栏按钮（宽 ≤25% 屏宽、
 * 高 ≤12% 屏高）、可见且 alpha 不低。底部面板的返回键在屏底，
 * 几何闸天然排除。搜索输入页/通知/详情这类推入页同样带返回键，
 * 一并收 Dock——本来就只该在主页那几格显示。
 *
 * 节奏同 InstagramSheet：100ms 节流，认到的返回键 View 锁存，
 * 后续只验它还挂着/可见/还在左上角，不全树重认（主页滚动列表
 * 树大，重认漏一拍 Dock 就闪出来）；连续 2 拍验不过才放回
 * （返回首页后约 400ms 内恢复）。认到/放开/近失各打日志对证。
 */
public final class InstagramProfile {

    private InstagramProfile() {}

    private static final class State {
        long scanAt;
        boolean held;
        java.lang.ref.WeakReference<View> heldView;
        int missStreak;
        long heldSince;
        /** 锁存期间返回键最左位置：返回右滑退出提前放判据。 */
        int heldMinLeft = Integer.MAX_VALUE;
        /** 正在退出的返回键：900ms 内复扫不许重新锁存把 Dock 再收掉。 */
        java.lang.ref.WeakReference<View> closingView;
        long closingUntil;
        String nearMissKey = "";
        long nearMissAt;
    }

    private static final WeakHashMap<Activity, State> STATES =
            new WeakHashMap<Activity, State>();

    /** 资源 id → entry 名缓存（同 InstagramSheet：全树扫每节点查
     *  资源名是主线程重活，拖动期信号 tick 连打时最明显）。 */
    private static final HashMap<Integer, String> ID_NAMES =
            new HashMap<Integer, String>();
    /** 拖动诊断：真扫次数/总耗时/最大耗时（松手日志对账用）。 */
    public static long scanCount;
    public static long scanMsTotal;
    public static long scanMsMax;
    public static void resetScanStats() {
        scanCount = 0L; scanMsTotal = 0L; scanMsMax = 0L;
    }

    public static boolean pushedPageOpen(Activity act, View decor, View bar,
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
        long scanStart = now;
        int sw = decor.getWidth();
        int sh = decor.getHeight();
        if (sw <= 0 || sh <= 0) { noteScan(scanStart); return st != null && st.held; }
        int[] decorLoc = new int[2];
        decor.getLocationInWindow(decorLoc);
        // 锁存优先：返回键还在左上角就一直收，主页滚动不重认、不闪。
        if (st != null && st.heldView != null) {
            View hv = st.heldView.get();
            // 确定性关闭当轮放（用户 2026-12-19 05:35 搜索框返回慢/不出现/跳）：
            // 返回键离树/GONE/尺寸归零就是真退出了，以前还要等验活失败 2 拍
            // （约 400ms）Dock 才 pop 出来。退出中（左滑出屏/淡出）也提前放，
            // 并记关闭中 900ms，复扫不许把退出动画里还在树的同一颗返回键
            // 重新锁存——放→再收→再放就是跳一下。
            if (hv == null || !hv.isAttachedToWindow()
                    || hv.getVisibility() != View.VISIBLE
                    || hv.getWidth() <= 0 || hv.getHeight() <= 0) {
                Glass.log("Dock:Instagram 推入页返回键没了，Dock 放回（"
                        + (hv == null ? "已回收" : !hv.isAttachedToWindow() ? "离树"
                        : hv.getVisibility() != View.VISIBLE ? "GONE" : "尺寸归零") + "）");
                st.heldView = null;
                st.missStreak = 0;
                st.held = false;
                // 继续往下扫：底下还压着另一层推入页就接着收。
            } else {
                Rect hr = rectIn(hv, decorLoc);
                if (hr.left < st.heldMinLeft) st.heldMinLeft = hr.left;
                // 返回右滑退出（用户 2026-12-19 05:39 首页从别人主页返回
                // 慢/不出现/跳）：推入页返回是整页右滑，返回键跟着往右
                // 走、alpha 不变，以前只认左滑出屏/淡出/离树，要等退出
                // 动画播完容器离树才放，Dock 最后 pop 出来；动画中复扫
                // 还可能重新锁存（放→再收→再放=跳）。返回键比锁存最左
                // 位置右移超过 12% 屏宽（且锁存超 600ms 防进入动画误判）
                // 就是退出中，提前放并记关闭中。
                // 阈值放宽（2026-12-19 返回慢一拍：日志从没打过
                // 「退出中」，全是 GONE/验活失败才放）：手势返回
                // 整页只右移一小截、alpha 只淡一点，6%/0.55 永远
                // 够不着。右移 2.5% 屏宽或 alpha<0.85（锁存超
                // 600ms 防进入动画）就是退出中，当场放 Dock，
                // 页面滑走时 Dock 本来就在那里。
                boolean exiting = hr.right <= hv.getWidth() * 0.5f
                        || (st.heldMinLeft != Integer.MAX_VALUE
                                && hr.left - st.heldMinLeft > sw * 0.025f
                                && now - st.heldSince > 600L)
                        || (hv.getAlpha() < 0.85f && now - st.heldSince > 600L);
                if (exiting) {
                    Glass.log("Dock:Instagram 推入页退出中（返回键 "
                            + hr + " alpha=" + hv.getAlpha() + "），提前放 Dock");
                    st.closingView = new java.lang.ref.WeakReference<View>(hv);
                    st.closingUntil = now + 900L;
                    st.heldView = null;
                    st.missStreak = 0;
                    st.held = false;
                    noteScan(scanStart);
                    return false;
                }
                if (hv.isShown() && hv.getAlpha() >= 0.1f
                        && topLeftBack(hr, sw, sh)) {
                    st.missStreak = 0;
                    noteScan(scanStart);
                    return true;
                }
                // 只剩几何漂移/alpha 极低这类不确定信号：连续 2 拍才放。
                if (++st.missStreak < 2) { noteScan(scanStart); return true; }
                st.closingView = new java.lang.ref.WeakReference<View>(hv);
                st.closingUntil = now + 900L;
                st.heldView = null;
                st.missStreak = 0;
                st.held = false;
                Glass.log("Dock:Instagram 推入页返回键没了，Dock 放回（验活失败 2 拍）");
            }
        }
        boolean found = false;
        String foundName = "";
        View foundView = null;
        try {
            ArrayDeque<View> q = new ArrayDeque<View>();
            q.add(decor);
            int budget = 16000;
            while (!q.isEmpty() && budget-- > 0) {
                View v = q.poll();
                if (v == null || v.getVisibility() != View.VISIBLE) continue;
                if (v == bar || v == shield || v == layerView) continue;
                // 尺寸预筛再认名字：返回键闸要求宽≤25%屏宽、高≤12%屏高，
                // 大容器先挡掉，不付资源名/contentDescription 查询。
                if (v.getWidth() > 0 && v.getWidth() <= sw * 0.25f
                        && v.getHeight() > 0 && v.getHeight() <= sh * 0.12f
                        && looksLikeBack(v) && v.isShown() && v.getAlpha() >= 0.1f) {
                    Rect r = rectIn(v, decorLoc);
                    boolean closing = st != null && st.closingView != null
                            && st.closingView.get() == v && now < st.closingUntil;
                    if (!closing && topLeftBack(r, sw, sh)) {
                        found = true;
                        foundView = v;
                        foundName = nameOf(v) + " " + r.width() + "x" + r.height()
                                + "@" + r.left + "," + r.top;
                        break;
                    }
                    if (st != null && r.top < sh * 0.30f) {
                        String key = nameOf(v) + " " + r.width() + "x" + r.height()
                                + "@" + r.left + "," + r.top;
                        if (!key.equals(st.nearMissKey)
                                && now - st.nearMissAt > 5000L) {
                            st.nearMissKey = key;
                            st.nearMissAt = now;
                            Glass.log("Dock:Instagram 推入页返回键近失 " + key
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
        if (found && (st == null || !st.held)) {
            Glass.log("Dock:Instagram 推入页（别人主页等）开着，Dock 收起（"
                    + foundName + "）");
        }
        if (st != null) {
            st.held = found;
            if (found && foundView != null) {
                st.heldView = new java.lang.ref.WeakReference<View>(foundView);
                st.missStreak = 0;
                st.heldSince = now;
                st.heldMinLeft = Integer.MAX_VALUE;
            }
        }
        noteScan(scanStart);
        return found;
    }

    private static void noteScan(long start) {
        long ms = SystemClock.uptimeMillis() - start;
        scanCount++;
        scanMsTotal += ms;
        if (ms > scanMsMax) scanMsMax = ms;
    }

    /** 左上角一颗顶栏返回键的几何：贴左贴顶、尺寸像按钮。 */
    private static boolean topLeftBack(Rect r, int sw, int sh) {
        return r.left < sw * 0.25f
                && r.top < sh * 0.16f
                && r.width() <= sw * 0.25f
                && r.height() <= sh * 0.12f
                && r.right > 0 && r.bottom > 0;
    }

    private static boolean looksLikeBack(View v) {
        String idName = idNameOf(v);
        if (idName != null && idName.contains("back_button")) return true;
        CharSequence cd = v.getContentDescription();
        if (cd != null && v.isClickable()) {
            String c = cd.toString().toLowerCase(Locale.ROOT);
            return c.contains("返回") || c.equals("back")
                    || c.contains("navigate up") || c.contains("go back");
        }
        return false;
    }

    private static String nameOf(View v) {
        String idName = idNameOf(v);
        return idName != null && idName.length() > 0
                ? idName : v.getClass().getSimpleName();
    }

    private static String idNameOf(View v) {
        try {
            int id = v.getId();
            if (id != View.NO_ID) {
                String cached = ID_NAMES.get(id);
                if (cached != null) return cached.length() == 0 ? null : cached;
                String name = null;
                try {
                    name = v.getResources().getResourceEntryName(id);
                } catch (Throwable ignored) {
                }
                if (ID_NAMES.size() < 4096) {
                    ID_NAMES.put(id, name == null ? "" : name);
                }
                return name;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static Rect rectIn(View v, int[] decorLoc) {
        int[] loc = new int[2];
        v.getLocationInWindow(loc);
        int left = loc[0] - decorLoc[0];
        int top = loc[1] - decorLoc[1];
        return new Rect(left, top, left + v.getWidth(), top + v.getHeight());
    }
}
