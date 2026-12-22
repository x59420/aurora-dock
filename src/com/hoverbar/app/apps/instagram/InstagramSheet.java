package com.hoverbar.app.apps.instagram;

import android.app.Activity;
import android.graphics.Rect;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;

import com.hoverbar.app.Glass;

import java.util.ArrayDeque;
import java.util.HashMap;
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
        /** 锁存时刻与开着时最小 top：关闭下滑/淡出提前放 Dock 用。 */
        long heldSince;
        int heldMinTop = Integer.MAX_VALUE;
        /** 锁存期间最大高：顶部锚定菜单向上收缩关闭的提前放判据。 */
        int heldMaxHeight;
        /** 锁存面板内层内容最上位置：容器本身不动、内层 sheet 下滑
         *  关闭时靠它提前放（容器 GONE 才放就是返回慢一拍）。 */
        int heldInnerMinTop = Integer.MAX_VALUE;
        /** 正在关闭的面板 View：900ms 内复扫不许重新锁存把 Dock 再收掉。 */
        java.lang.ref.WeakReference<View> closingView;
        long closingUntil;
        String nearMissKey = "";
        long nearMissAt;
    }

    private static final WeakHashMap<Activity, State> STATES =
            new WeakHashMap<Activity, State>();

    /** 资源 id → entry 名缓存：全树扫每节点 getResourceEntryName 是
     *  主线程重活（拖动期信号 tick 连打时每 32ms 一趟 16000 节点预算）。
     *  同一宿主进程内 id 名不变，缓存安全；上限防异常 id 涨爆。 */
    private static final HashMap<Integer, String> ID_NAMES =
            new HashMap<Integer, String>();
    /** 拖动诊断：真扫次数/总耗时/最大耗时（松手日志对账用）。 */
    public static long scanCount;
    public static long scanMsTotal;
    public static long scanMsMax;
    public static void resetScanStats() {
        scanCount = 0L; scanMsTotal = 0L; scanMsMax = 0L;
    }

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
        long scanStart = now;
        // 锁存优先：面板还挂着就一直收，翻评论/滚动不重认、不闪。
        if (st != null && st.heldView != null) {
            View hv = st.heldView.get();
            // 确定性关闭当轮放（用户 2026-12-19 05:31 返回慢一拍/不出现，
            // 含 Reels）：容器离树/GONE/尺寸归零就是真关了，面板内翻动滚动
            // 不会让容器本身离树。以前一律等验活失败 10 拍（约 2 秒）才放，
            // 返回 Dock 最后 pop 出来，偶尔还被抖锁按住干脆不出现。
            if (hv == null || !hv.isAttachedToWindow()
                    || hv.getVisibility() != View.VISIBLE
                    || hv.getWidth() <= 0 || hv.getHeight() <= 0) {
                Glass.log("Dock:Instagram 面板关了，Dock 放回（容器"
                        + (hv == null ? "已回收" : !hv.isAttachedToWindow() ? "离树"
                        : hv.getVisibility() != View.VISIBLE ? "GONE" : "尺寸归零") + "）");
                st.heldView = null;
                st.missStreak = 0;
                st.held = false;
                st.heldMinTop = Integer.MAX_VALUE;
                st.heldInnerMinTop = Integer.MAX_VALUE;
                // 继续往下扫：底下还压着另一层面板就接着收。
            } else {
                int[] hvLoc = new int[2];
                hv.getLocationInWindow(hvLoc);
                int[] dLoc = new int[2];
                decor.getLocationInWindow(dLoc);
                int hvTop = hvLoc[1] - dLoc[1];
                if (hvTop < st.heldMinTop) st.heldMinTop = hvTop;
                if (hv.getHeight() > st.heldMaxHeight) {
                    st.heldMaxHeight = hv.getHeight();
                }
                int sh0 = decor.getHeight();
                // 内层下滑关闭提前放：bottom_sheet_container 本身是
                // 固定事务容器，top/alpha/height 关闭动画里都不变
                // （日志从没打过「面板关闭中」，全是容器 GONE 才放），
                // 动的是里面那层 sheet。量内层最大可见子层 top，
                // 比锁存最上位置下移 4% 屏高就是正在关，当场放
                // Dock，面板滑下去时 Dock 本来就在那里。
                int innerTop = innerContentTop(hv, dLoc);
                if (innerTop != Integer.MAX_VALUE
                        && innerTop < st.heldInnerMinTop) {
                    st.heldInnerMinTop = innerTop;
                }
                boolean innerClosing = sh0 > 0
                        && innerTop != Integer.MAX_VALUE
                        && st.heldInnerMinTop != Integer.MAX_VALUE
                        && innerTop - st.heldInnerMinTop > sh0 * 0.04f
                        && now - st.heldSince > 500L;
                // 关闭中提前放：下滑出 35% 屏高、或淡出（alpha<0.35 且锁存
                // 超 600ms 防打开淡入误判），不等动画播完容器 GONE。
                // 该层记关闭中 900ms，复扫不许重新锁存把 Dock 再收掉
                // （返回跳一下就是放→再收→再放）。
                if (innerClosing
                        || (sh0 > 0 && st.heldMinTop != Integer.MAX_VALUE
                        && (hvTop - st.heldMinTop > sh0 * 0.18f
                        // 顶部锚定菜单（头像页「＋」/搜索页收藏）关闭是
                        // 向上收缩、高变小，不是下滑：高缩到一半以下即
                        // 关闭中，提前放，不等容器 GONE（返回慢一拍）。
                        || (st.heldMaxHeight > 0
                                && hv.getHeight() < st.heldMaxHeight * 0.65f
                                && now - st.heldSince > 600L)
                        || (hv.getAlpha() < 0.55f && now - st.heldSince > 600L)))) {
                    Glass.log("Dock:Instagram 面板关闭中（top " + st.heldMinTop
                            + "→" + hvTop + " alpha=" + hv.getAlpha()
                            + "），提前放 Dock");
                    st.closingView = new java.lang.ref.WeakReference<View>(hv);
                    st.closingUntil = now + 900L;
                    st.heldView = null;
                    st.missStreak = 0;
                    st.held = false;
                    st.heldMinTop = Integer.MAX_VALUE;
                st.heldInnerMinTop = Integer.MAX_VALUE;
                    noteScan(scanStart);
                    return false;
                }
                if (hv.getAlpha() >= 0.1f) {
                    // 分享面板翻动硬收（用户 2026-12-19）：锁存验活不再要求
                    // hasVisibleContent——面板内滚动回收节点时它会假阴性，
                    // 连续 miss 放行 Dock 冒出来。容器还挂着/可见/有尺寸
                    // 就是面板还在，关面板容器必 GONE/离树。
                    st.missStreak = 0;
                    noteScan(scanStart);
                    return true;
                }
                // 只剩 alpha 极低这一类不确定信号：连续 10 拍才放，
                // 翻动/转场 alpha 抖动不放 Dock 冒头。
                if (++st.missStreak < 10) { noteScan(scanStart); return true; }
                st.heldView = null;
                st.missStreak = 0;
                st.held = false;
                st.heldMinTop = Integer.MAX_VALUE;
                st.heldInnerMinTop = Integer.MAX_VALUE;
                Glass.log("Dock:Instagram 面板关了，Dock 放回（alpha 验活失败 10 拍）");
            }
        }
        boolean found = false;
        String foundName = "";
        View foundView = null;
        try {
            int sw = decor.getWidth();
            int sh = decor.getHeight();
            if (sw <= 0 || sh <= 0) { noteScan(scanStart); return st != null && st.held; }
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
                // 几何预筛再认名字：两道面板闸都要求宽≥55%屏宽、高≥10%屏高，
                // feed 里绝大多数节点先被尺寸挡掉，不付资源名查询。
                if (v.getWidth() >= sw * 0.55f && v.getHeight() >= sh * 0.10f
                        && looksLikeSheet(v) && v.getAlpha() >= 0.1f) {
                    Rect r = rectIn(v, decor, decorLoc);
                    // 分享是内缩悬浮面板：宽不到整屏、底边不到屏底，
                    // 旧闸（85% 宽 / 底边 90%）永远过不了。放宽到
                    // 70% 宽 / 底边 78%，高 12%~96%，顶边不在屏顶 4%。
                    boolean geo = r.width() >= sw * 0.70f
                            && r.height() >= sh * 0.12f
                            && r.height() <= sh * 0.96f
                            && r.bottom >= sh * 0.78f
                            && r.top >= sh * 0.04f;
                    // 顶部锚定菜单（用户 2026-12-19 05:37 头像页左上角
                    // 「＋」、搜索页右上角收藏也这样）：action_sheet 一类
                    // 容器若锚在顶栏下展开，底边远不到屏底 78%，上面
                    // 底部面板闸永远过不了。顶部形态闸：宽 ≥55%、高
                    // 10%~65%、顶边在屏顶 30% 内、底边不到屏底 75%，
                    // 再加有内容闸，常驻空容器不会误收。
                    if (!geo) {
                        String nm = nameOf(v);
                        geo = nm != null
                                && (nm.contains("action_sheet")
                                        || nm.contains("more_options")
                                        || nm.contains("options_sheet"))
                                && r.width() >= sw * 0.55f
                                && r.height() >= sh * 0.10f
                                && r.height() <= sh * 0.65f
                                && r.top <= sh * 0.30f
                                && r.bottom <= sh * 0.75f;
                    }
                    boolean closing = st != null && st.closingView != null
                            && st.closingView.get() == v && now < st.closingUntil;
                    if (geo && !closing && hasVisibleContent(v, sw)) {
                        found = true;
                        foundView = v;
                        foundName = nameOf(v) + " " + r.width() + "x" + r.height()
                                + "@" + r.top;
                        break;
                    }
                    if (st != null && r.width() >= sw * 0.5f
                            && r.height() >= sh * 0.08f) {
                        String key = nameOf(v) + " " + r.width() + "x" + r.height()
                                + "@" + r.top + " geo=" + geo
                                + " content=" + hasVisibleContent(v, sw)
                                + " alpha=" + v.getAlpha();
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
                st.heldSince = now;
                st.heldMinTop = Integer.MAX_VALUE;
                st.heldInnerMinTop = Integer.MAX_VALUE;
                st.heldMaxHeight = 0;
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

    /** 面板内层内容 top（窗口坐标）：直接子层里最高的那层可见子层。
     *  容器是固定事务层时它不动，内层 sheet 下滑关闭靠这个量。 */
    private static int innerContentTop(View container, int[] decorLoc) {
        try {
            if (!(container instanceof ViewGroup)) return Integer.MAX_VALUE;
            ViewGroup g = (ViewGroup) container;
            View best = null;
            for (int i = 0; i < g.getChildCount(); i++) {
                View c = g.getChildAt(i);
                if (c == null || c.getVisibility() != View.VISIBLE
                        || c.getHeight() <= 0) continue;
                if (best == null || c.getHeight() > best.getHeight()) best = c;
            }
            if (best == null) return Integer.MAX_VALUE;
            int[] loc = new int[2];
            best.getLocationInWindow(loc);
            return loc[1] - decorLoc[1];
        } catch (Throwable ignored) {
            return Integer.MAX_VALUE;
        }
    }

    /**
     * 首页＋创建页开着吗：bottom_sheet_camera_container 一类容器
     * 几何够大且里面有可见内容。只在点击收起复查时问（常驻 stub
     * 在首页也挂着，不能当通用面板判据一直收），返回信号清账后
     * 复查自动停。
     */
    public static boolean createContainerOpen(View decor, View bar,
                                              View shield, View layerView) {
        try {
            if (!(decor instanceof ViewGroup)) return false;
            int sw = decor.getWidth();
            int sh = decor.getHeight();
            if (sw <= 0 || sh <= 0) return false;
            int[] decorLoc = new int[2];
            decor.getLocationInWindow(decorLoc);
            ArrayDeque<View> q = new ArrayDeque<View>();
            q.add(decor);
            int budget = 16000;
            while (!q.isEmpty() && budget-- > 0) {
                View v = q.poll();
                if (v == null || v.getVisibility() != View.VISIBLE) continue;
                if (v == bar || v == shield || v == layerView) continue;
                String nm = idNameOf(v);
                if (nm != null && v.getAlpha() >= 0.5f
                        && (nm.contains("bottom_sheet_camera")
                                || nm.contains("camera_container")
                                || nm.contains("creation_container")
                                || nm.contains("create_container"))) {
                    Rect r = rectIn(v, decor, decorLoc);
                    if (r.width() >= sw * 0.7f && r.height() >= sh * 0.5f
                            && hasAnyVisibleContent(v, sw)) {
                        return true;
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
        }
        return false;
    }

    /** 创建容器里有没有真内容（比面板内容闸宽：相机控件行/预览层
     *  不一定整宽，宽 ≥25% 屏宽、高 ≥40、alpha ≥0.1 的可见子层
     *  就算；空 stub 没有）。 */
    private static boolean hasAnyVisibleContent(View root, int sw) {
        // 2026-12-20 21:37 日志：首页＋点开后 bottom_sheet_camera_container
        // 几何过闸、content 恒 false，1.2s 自愈把 Dock 放回创作页上
        // （连环「点击未开面板，自愈摆回」）。旧遍历不可见祖先整棵剪掉、
        // 预算只有 600：相机内容挂在不可见/低 alpha 包装层下或树太深
        // 就永远认不到。改深搜、不剪不可见祖先（节点本身可见才计数）、
        // 相机预览面（Surface/Texture）整宽即算内容，预算放大。
        ArrayDeque<View> q = new ArrayDeque<View>();
        q.add(root);
        int budget = 8000;
        while (!q.isEmpty() && budget-- > 0) {
            View v = q.poll();
            if (v == null) continue;
            if (v != root && v.getVisibility() == View.VISIBLE
                    && v.getWidth() >= sw * 0.25f && v.getHeight() >= 40
                    && (v.getAlpha() >= 0.1f
                            || v instanceof android.view.SurfaceView
                            || v instanceof android.view.TextureView)) {
                return true;
            }
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) q.add(g.getChildAt(i));
            }
        }
        return false;
    }

    /**
     * 相机/创建容器子树指纹：节点数+可见节点数+可见尺寸和揉成一个数。
     * 容器是常驻 stub（首页也挂着、几何过闸、没内容），光看在不在
     * 分不清创作页开没开；点＋当刻（宿主监听器之前）记基线，复查时
     * 指纹变了=内容进来了=创作页开着，变回基线=关了。找不到容器
     * 返回 -1。只在点击收起复查时问，不当通用判据。
     */
    public static long createContainerStats(View decor, View bar,
                                            View shield, View layerView) {
        try {
            if (!(decor instanceof ViewGroup)) return -1L;
            int sw = decor.getWidth();
            int sh = decor.getHeight();
            if (sw <= 0 || sh <= 0) return -1L;
            ArrayDeque<View> q = new ArrayDeque<View>();
            q.add(decor);
            int budget = 16000;
            View container = null;
            while (!q.isEmpty() && budget-- > 0) {
                View v = q.poll();
                if (v == null || v.getVisibility() != View.VISIBLE) continue;
                if (v == bar || v == shield || v == layerView) continue;
                String nm = idNameOf(v);
                if (nm != null && v.getAlpha() >= 0.5f
                        && (nm.contains("bottom_sheet_camera")
                                || nm.contains("camera_container")
                                || nm.contains("creation_container")
                                || nm.contains("create_container"))
                        && v.getWidth() >= sw * 0.7f
                        && v.getHeight() >= sh * 0.5f) {
                    container = v;
                    break;
                }
                if (v instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) v;
                    for (int i = 0; i < g.getChildCount(); i++) {
                        q.add(g.getChildAt(i));
                    }
                }
            }
            if (container == null) return -1L;
            long nodes = 0L;
            long visible = 0L;
            long sizeSum = 0L;
            ArrayDeque<View> stack = new ArrayDeque<View>();
            stack.add(container);
            int innerBudget = 8000;
            while (!stack.isEmpty() && innerBudget-- > 0) {
                View v = stack.poll();
                if (v == null) continue;
                nodes++;
                if (v.getVisibility() == View.VISIBLE) {
                    visible++;
                    sizeSum += (long) v.getWidth() * 31L + v.getHeight();
                }
                if (v instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) v;
                    for (int i = 0; i < g.getChildCount(); i++) {
                        stack.add(g.getChildAt(i));
                    }
                }
            }
            return nodes * 1000003L + visible * 1009L + sizeSum;
        } catch (Throwable ignored) {
            return -1L;
        }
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
                || idName.contains("clips_share")
                // 「≡」更多/选项面板若走树内面板，容器名可能是这一类
                // （几何+有内容双闸把关，常驻空容器不会误收）。
                || idName.contains("options_sheet")
                || idName.contains("action_sheet")
                || idName.contains("more_options")
                // 首页左上角「＋」创建面板（用户 2026-12-19 05:35 点了 Dock
                // 没收）：容器名可能是创建/拍摄一类，几何+有内容双闸把关。
                || idName.contains("creation_sheet")
                || idName.contains("create_sheet")
                || idName.contains("composer_sheet")
                || idName.contains("quick_capture"));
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

    private static Rect rectIn(View v, View decor, int[] decorLoc) {
        int[] loc = new int[2];
        v.getLocationInWindow(loc);
        int left = loc[0] - decorLoc[0];
        int top = loc[1] - decorLoc[1];
        return new Rect(left, top, left + v.getWidth(), top + v.getHeight());
    }
}
