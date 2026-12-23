package com.hoverbar.app.apps.aliyun;

import android.app.Activity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.RelativeLayout;

import com.hoverbar.app.Glass;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.WeakHashMap;

/**
 * 阿里云盘的页面规则（0.2.7，0.2.25 按官方包结构重修）。
 *
 * 官方包 activity_main.xml 的真实结构（提取包解码核对）：
 * <pre>
 * ConstraintLayout main_root（整屏）
 * ├ FrameLayout fragment_container  高 0dp，bottom 约束钉在 tabBarContainer 上沿
 * ├ LinearLayout state_overview_bar 高 wrap，bottom 约束同样钉在 tabBarContainer 上沿
 * │                                 （上传/移动状态条 + 圆形创建钮，矮条，不能动）
 * ├ LinearLayout tabBarContainer    背景 ui_background_primary，bottom 钉父容器底
 * │  ├ View bottomLine              1dp 分隔线
 * │  └ TabLayout tabBar             50dp，marginBottom 6dp ← 平台认出的「底栏本体」
 * └ PorterDuffView porter_view      gone
 * </pre>
 *
 * 旧版漏检的根子就在这儿：内容容器 fragment_container 的 bottom 锚的是
 * tabBarContainer（底栏的父容器），不是 TabLayout 本体。旧 anchoredToBar
 * 只认底栏本体 id，于是改锚这条正路永远走不通，只能靠 hasScrollable
 * （深度 4、每层只看前 16 个子项，页根多套一层就漏）+ 负 bottomMargin
 * 兜底；负边距量又只给了 TabLayout 的 50dp，整带实际是
 * 分隔线 1dp + 50dp + marginBottom 6dp（窗口短一截时再加导航栏那条），
 * 底边差着一截到不了屏底，玻璃下面剩的就是 tabBarContainer 的底色。
 * 平台 growContentToBottom 给 fragment_container 写显式高度时更糟：
 * ConstraintLayout 双锚 + 固定高按 bias 居中溢出，底边只伸半个带高。
 *
 * 这里只做一件事：找到「底边停在底栏带上沿、整宽、够高（真内容容器）」的
 * 子项，把它的 bottom 锚点从底栏带（本体或父容器）改到父容器底边
 * （ConstraintLayout 反射改约束 / RelativeLayout 改规则），并把被平台写成
 * 显式高度的 0dp 子项恢复成 0dp 匹配约束，内容自己就铺满屏底。
 * 反射失败时退回负 bottomMargin，量按整带高（带顶到根底）给。
 * 矮条（state_overview_bar 那种同样锚在带上沿的状态条）一律跳过，
 * 外层已修时内层不再重复延伸。原值全部记下，重复调用幂等；
 * 宿主把约束写回去时下一轮（500ms 节拍）再改回来。
 *
 * 诊断：每种结构打一行（类/id/高/底边差/锚点/动作），改完底边仍差一截
 * 也打一行，下轮日志能直接实证卡在哪一步。窗口链拉伸与导航栏 inset
 * 归零仍走 AliyunWindowChain（已验证的那条路，不动）。
 */
public final class AliyunChrome {

    private AliyunChrome() {}

    private static final class State {
        long sig = Long.MIN_VALUE;
        long lastAt;
        boolean logged;
        long shellSig = Long.MIN_VALUE;
        // 子项 -> {bottomToTop, bottomToBottom, bottomMargin, paddingBottom, lpHeight}
        final WeakHashMap<View, int[]> saved = new WeakHashMap<View, int[]>();
        // 已修过的子项 -> 动作（下一轮复核底边真到屏底没有）
        final WeakHashMap<View, String> fixed = new WeakHashMap<View, String>();
        // 诊断日志去重：每种结构只打一行
        final HashSet<String> diagSeen = new HashSet<String>();
        // + 钮 -> 首次认到时的原生 translationY（还原/原值记账）
        final WeakHashMap<View, Float> fabOrig = new WeakHashMap<View, Float>();
        String fabSig = "";
    }

    private static final WeakHashMap<Activity, State> STATES = new WeakHashMap<Activity, State>();

    public static void apply(Activity act, ViewGroup bar, int origBarH) {
        // 已验证的通用部分（窗口链拉伸 + zeroNavInsets）照旧。
        AliyunWindowChain.apply(act, bar);
        if (act == null || bar == null) return;
        State st = STATES.get(act);
        if (st == null) {
            st = new State();
            STATES.put(act, st);
        }
        // 壳层底色精确守卫（替代已关掉的平台逐帧守卫/硬扫）：每轮都跑，
        // 宿主把 tabBarContainer 底色写回来时下一轮就摘掉，不扫页面节点。
        try {
            guardShell(bar, origBarH, st);
        } catch (Throwable ignored) {
        }
        // 右侧 + 创建钮（2026-12-20 用户改口：还抬高一点、固定高度、
        // 点时不跳，老规矩高于 Dock 4dp）：translationY 抬到 Dock 上沿
        // 上方 4dp 并登记 LayoutGuard 分发点守住，宿主点时改
        // translationY/重排也落不了地，点前点后同一高度。
        try {
            liftFab(act, bar, origBarH, st);
        } catch (Throwable ignored) {
        }
        long now = android.os.SystemClock.uptimeMillis();
        if (now - st.lastAt < 500L) return; // 铺底节流恢复500ms（审计恢复）
        st.lastAt = now;
        try {
            View root = bar.getRootView();
            if (root == null || root.getHeight() <= 0) return;
            int[] bloc = new int[2];
            bar.getLocationInWindow(bloc);
            int barH = origBarH > 0 ? origBarH : bar.getHeight();
            // 底栏压成 0 高时 bloc 是底边：按「底边 − 原栏高」还原上沿。
            int barTop = bloc[1] + bar.getHeight() - barH;
            if (barH <= 0) return;
            long sig = (((long) root.getWidth() * 31L + root.getHeight()) * 31L + barTop) * 31L + barH;
            // 几何没变也每 500ms 复核一次锚点（宿主重排会把约束写回去），
            // 但只在签名变化或锚点漂移时才真正写布局，避免喂宿主重排。
            int[] diag = new int[4];
            int[] band = bandOf(bar, barTop, barH, root);
            int fixed = reanchor(root, bar, barTop, barH, band, st, diag);
            if (sig != st.sig) {
                st.sig = sig;
                // 诊断：命中与未命中都记一行，日志能直接定位卡在哪。
                Glass.log("Dock:阿里云盘诊断 候选=" + diag[0] + " 已改=" + fixed
                        + " 最近底边差=" + diag[1] + "px 扫描节点=" + diag[2]
                        + " 祖先已修跳过=" + diag[3]
                        + " barTop=" + barTop + " barH=" + barH
                        + " 带顶=" + band[1] + " 带高=" + (root.getHeight() - band[1])
                        + " 根高=" + root.getHeight()
                        + " bar=" + bar.getClass().getSimpleName()
                        + " 父=" + parentName(bar));
                if (fixed > 0 && !st.logged) {
                    st.logged = true;
                    Glass.log("Dock:阿里云盘内容约束改锚到屏底（" + fixed + " 处）");
                }
            }
        } catch (Throwable ignored) {
        }
    }

    /**
     * 壳层守卫：只登记底栏本体 + 父壳 tabBarContainer + 壳的薄子项
     * （bottomLine 分隔线）。官方包结构里这层壳的背景
     * ui_background_primary 就是那条底色；此前靠平台 stripGuard
     * 按几何扫薄层摘它，文件行滚过 Dock 带也会被同判据摘掉登记、
     * 宿主重绑刷回后改压 alpha——「影响原生内容」的一条来源。
     * 现在按身份精确登记（guardBackground 预登记，写回同帧摘），
     * 页面节点一个都不碰。壳认法：id 名带 tabBar（官方包取证），
     * 或矮/整宽/贴屏底的几何壳；整屏父容器（main_root）不认。
     */
    private static void guardShell(ViewGroup bar, int origBarH, State st) {
        View root = bar.getRootView();
        if (root == null || root.getHeight() <= 0) return;
        float d = bar.getResources().getDisplayMetrics().density;
        int barH = origBarH > 0 ? origBarH : bar.getHeight();
        int shells = 0;
        AliyunSelfMask.guardBackground(bar);
        shells++;
        String desc = bar.getClass().getSimpleName();
        ViewParent p = bar.getParent();
        if (p instanceof View) {
            View pv = (View) p;
            int[] ploc = new int[2];
            pv.getLocationInWindow(ploc);
            int pBottom = ploc[1] + pv.getHeight();
            boolean byId = idName(pv).toLowerCase(java.util.Locale.ROOT).contains("tabbar");
            boolean byGeo = pv.getHeight() > 0
                    && pv.getHeight() <= barH + (int) (64f * d)
                    && pv.getWidth() >= root.getWidth() * 0.7f
                    && ploc[1] > root.getHeight() * 0.7f
                    && pBottom >= root.getHeight() - (int) (96f * d);
            if (byId || byGeo) {
                AliyunSelfMask.guardBackground(pv);
                shells++;
                desc += "+" + pv.getClass().getSimpleName() + "/" + idName(pv)
                        + " " + pv.getWidth() + "x" + pv.getHeight();
                if (pv instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) pv;
                    for (int i = 0; i < g.getChildCount(); i++) {
                        View c = g.getChildAt(i);
                        if (c == null || c == bar) continue;
                        // 只摘薄子项（分隔线那种），壳里若混进内容不碰。
                        if (c.getHeight() > 0 && c.getHeight() <= barH + (int) (64f * d)
                                && !isContentCard(c, bar)) {
                            AliyunSelfMask.guardBackground(c);
                            shells++;
                            desc += "+" + c.getClass().getSimpleName() + "/" + idName(c);
                        }
                    }
                }
            }
        }
        long sig = ((long) shells << 32) | (bar.getHeight() & 0xffffffffL);
        if (sig != st.shellSig) {
            st.shellSig = sig;
            Glass.log("Dock:阿里云盘壳层守卫 壳=" + shells + " [" + desc + "]"
                    + " 窗口底=" + root.getHeight());
        }
    }

    /**
     * 右侧 + 创建钮抬高固定：底边停 Dock 上沿上方 4dp（老规矩，
     * 与其它控件同口径）。原生位锚在底栏带上沿、下沿压着 Dock
     * （2026-12-20 用户截图），点时宿主重排/改 translationY 还会
     * 往上跳一下。做法照快手领券条：rawBottom（当前底边减自身
     * translationY）算抬高量，translationY 写入并登记
     * AliyunLayoutGuard 分发点守住——宿主动画/点击改
     * translationY 在 setter 分发点就被改回目标值，跳不起来；
     * 每轮 apply 按 rawBottom 重算，宿主布局把钮挪了也当轮补回
     * 同一高度。只动这一颗钮，state_overview_bar 状态条不动。
     */
    private static void liftFab(Activity act, ViewGroup bar, int origBarH, State st) {
        View root = bar.getRootView();
        if (root == null || root.getWidth() <= 0 || root.getHeight() <= 0) return;
        float d = bar.getResources().getDisplayMetrics().density;
        int min = (int) (40f * d);
        int max = (int) (76f * d);
        java.util.ArrayDeque<View> q = new java.util.ArrayDeque<View>();
        q.add(root);
        int budget = 3000;
        View fab = null;
        while (!q.isEmpty() && budget-- > 0 && fab == null) {
            View v = q.poll();
            if (v == null) continue;
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) q.add(g.getChildAt(i));
            }
            if (v == bar || v.getVisibility() != View.VISIBLE) continue;
            int w = v.getWidth();
            int h = v.getHeight();
            if (w < min || w > max || h < min || h > max) continue;
            if (Math.abs(w - h) > (int) (16f * d)) continue;
            if (!v.isClickable()) continue;
            int[] loc = new int[2];
            v.getLocationInWindow(loc);
            // 右侧、屏幕下半截的方形可点钮（文件页蓝色 +）。
            if (loc[0] + w < root.getWidth() - (int) (64f * d)) continue;
            if (loc[1] < root.getHeight() * 0.35f) continue;
            // 底栏自己那一支里的格子不算。
            boolean inBar = false;
            ViewParent p = v.getParent();
            for (int hop = 0; hop < 8 && p instanceof View; hop++) {
                if (p == bar) { inBar = true; break; }
                p = ((View) p).getParent();
            }
            if (inBar) continue;
            fab = v;
        }
        if (fab == null) return;
        int barH = origBarH > 0 ? origBarH : bar.getHeight();
        int[] bloc = new int[2];
        bar.getLocationInWindow(bloc);
        int barTop = bloc[1] + bar.getHeight() - barH;
        View decor = act.getWindow() == null ? root : act.getWindow().getDecorView();
        int dockTop = Glass.dockTop(act, decor, root.getHeight(), d,
                barTop + (barH - (int) (64f * d)) / 2);
        int targetBottom = dockTop - (int) (4f * d);
        Float orig = st.fabOrig.get(fab);
        if (orig == null) {
            orig = fab.getTranslationY();
            st.fabOrig.put(fab, orig);
        }
        int[] loc = new int[2];
        fab.getLocationInWindow(loc);
        int rawBottom = loc[1] + fab.getHeight() - Math.round(fab.getTranslationY());
        int lift = rawBottom + Math.round(orig) - targetBottom;
        if (lift <= 0) return; // 已在 Dock 上方 4dp 之上，不下压
        float want = orig - lift;
        AliyunLayoutGuard.ownTranslationY(fab, orig, want);
        if (fab.getTranslationY() != want) fab.setTranslationY(want);
        String sig = fab.getClass().getSimpleName() + "/" + idName(fab)
                + "@" + lift + "/" + targetBottom;
        if (!sig.equals(st.fabSig)) {
            st.fabSig = sig;
            Glass.log("Dock:阿里云盘+钮抬高固定 " + sig
                    + " rawBottom=" + rawBottom + " dockTop=" + dockTop
                    + " 父=" + parentName(fab));
            com.hoverbar.app.Evidence.ok("抬高", 0L, "hook:raise",
                    "阿里云盘+钮 " + sig + " rawBottom=" + rawBottom
                            + " dockTop=" + dockTop);
        }
    }

    /**
     * 底栏「带」：本体 + 它外面那层矮壳（官方包的 tabBarContainer）。
     * 返回 {父容器 id（不像矮壳时为 NO_ID）, 带顶 y}。
     * 父容器只有长得像底栏壳（矮、整宽、贴在屏底一带）才认，
     * 免得把锚在整屏包装层上的东西误判成锚在底栏带上。
     */
    private static int[] bandOf(ViewGroup bar, int barTop, int barH, View root) {
        int parentId = View.NO_ID;
        int bandTop = barTop;
        try {
            float d = bar.getResources().getDisplayMetrics().density;
            ViewParent p = bar.getParent();
            if (p instanceof View) {
                View pv = (View) p;
                int[] ploc = new int[2];
                pv.getLocationInWindow(ploc);
                int pBottom = ploc[1] + pv.getHeight();
                boolean shell = pv.getHeight() > 0
                        && pv.getHeight() <= barH + (int) (64f * d)
                        && pv.getWidth() >= root.getWidth() * 0.7f
                        && ploc[1] > root.getHeight() * 0.7f
                        && pBottom >= root.getHeight() - (int) (96f * d);
                if (shell) {
                    parentId = pv.getId();
                    if (ploc[1] < bandTop) bandTop = ploc[1];
                }
            }
        } catch (Throwable ignored) {
        }
        return new int[]{parentId, bandTop};
    }

    private static String parentName(View bar) {
        try {
            ViewParent p = bar.getParent();
            if (p instanceof View) {
                View pv = (View) p;
                return pv.getClass().getSimpleName() + "/" + idName(pv)
                        + " " + pv.getWidth() + "x" + pv.getHeight();
            }
        } catch (Throwable ignored) {
        }
        return "无";
    }

    private static String idName(View v) {
        try {
            int id = v.getId();
            if (id == View.NO_ID) return "无id";
            return v.getResources().getResourceEntryName(id);
        } catch (Throwable t) {
            return "id=" + v.getId();
        }
    }

    private static void logOnce(State st, String key, String msg) {
        if (st.diagSeen.size() > 80) return;
        if (st.diagSeen.add(key)) Glass.log(msg);
    }

    /**
     * 找底边钉在底栏带上沿的内容子项并改锚；返回本轮真正处理了几处。
     *
     * 候选 = 整宽、够高（≥根高 30%，矮状态条不算）、且
     * （bottom 约束锚在底栏本体/父容器上，或底边停在带上沿附近且装着滚动内容）。
     * diag[0]=候选数，diag[1]=整宽视图里离底栏上沿最近的底边差，
     * diag[2]=扫描节点数，diag[3]=祖先已修而跳过的内层候选数。
     */
    private static int reanchor(View root, ViewGroup bar, int barTop, int barH,
                                int[] band, State st, int[] diag) {
        int fixed = 0;
        float d = bar.getResources().getDisplayMetrics().density;
        int tol = (int) (32f * d);
        int rootW = root.getWidth();
        int rootH = root.getHeight();
        int bandTop = band[1];
        // 负边距兜底要补的整带高：带顶到根底（含分隔线/底边距/导航栏那条），
        // 封顶 barH+64dp，带顶量测异常时不至于把内容拽飞。
        int bandExt = Math.max(barH, Math.min(rootH - bandTop, barH + (int) (64f * d)));
        int[] bandIds = new int[]{bar.getId(), band[0]};
        ArrayList<View> fixedRoots = new ArrayList<View>();
        java.util.ArrayDeque<View> q = new java.util.ArrayDeque<View>();
        q.add(root);
        int budget = 5000;
        int nearest = Integer.MAX_VALUE;
        while (!q.isEmpty() && budget-- > 0) {
            View c = q.poll();
            if (c == null) continue;
            diag[2]++;
            if (c instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) c;
                for (int i = 0; i < g.getChildCount(); i++) q.add(g.getChildAt(i));
            }
            if (c == bar || c.getVisibility() != View.VISIBLE || c.getWidth() <= 0) continue;
            if (c.getWidth() < rootW * 0.7f) continue;
            int[] loc = new int[2];
            c.getLocationInWindow(loc);
            int bottom = loc[1] + c.getHeight();
            int delta = Math.abs(bottom - barTop);
            if (delta < nearest) nearest = delta;
            // 上轮修过的这一轮复核：底边还没到根底，说明改锚/负边距被
            // 约束求解或父布局吃掉了，记一行实证（每种结构一次）。
            if (st.fixed.containsKey(c)) {
                int gap = rootH - bottom;
                if (gap > Math.max(4, tol / 4)) {
                    logOnce(st, "gap:" + c.getClass().getName() + ":" + (gap / 16),
                            "Dock:阿里云盘改后底边仍差 " + gap + "px "
                                    + c.getClass().getSimpleName() + "/" + idName(c)
                                    + " 高=" + c.getHeight() + " 上次动作=" + st.fixed.get(c));
                }
            }
            int anchorId = anchoredBandId(c, bandIds);
            boolean anchored = anchorId != View.NO_ID;
            if (!anchored && delta > tol) continue;
            // 矮条防误伤：state_overview_bar 同样锚在带上沿，但它只是
            // 上传/移动状态条，改锚会把状态条和圆形创建钮拽到屏底。
            if (c.getHeight() < rootH * 0.3f) {
                logOnce(st, "short:" + c.getClass().getName() + ":" + idName(c),
                        "Dock:阿里云盘跳过矮条 " + c.getClass().getSimpleName()
                                + "/" + idName(c) + " 高=" + c.getHeight()
                                + " 底边差=" + delta + "px 锚=" + anchorKind(anchorId, bandIds));
                continue;
            }
            if (!anchored && !hasScrollable(c, 6)) {
                logOnce(st, "noscroll:" + c.getClass().getName() + ":" + idName(c),
                        "Dock:阿里云盘近带未命中(无滚动内容) "
                                + c.getClass().getSimpleName() + "/" + idName(c)
                                + " 高=" + c.getHeight() + " 底边差=" + delta + "px");
                continue;
            }
            // 外层已修就不再修内层：fragment_container 铺满后页根跟着铺满，
            // 内层再套负边距会把列表拽过屏底、末行够不着。
            if (hasFixedAncestor(c, fixedRoots)) {
                diag[3]++;
                continue;
            }
            diag[0]++;
            String action = fixChild(c, bandIds, bandExt, st);
            // 改锚只解决「约束钉在底栏带」；父容器本身停在带上沿时
            // 子项再怎么锚也到不了屏底。沿祖先链把停在带上方的整宽容器
            // 逐层扩到屏底（祖先若同样锚在带上，一并改锚）。
            if (expandChain(c, rootH, bandIds, bandExt, st)) {
                action = action.length() == 0 ? "扩祖先" : action + "+扩祖先";
            }
            if (action.length() > 0) {
                fixed++;
                fixedRoots.add(c);
                st.fixed.put(c, action);
            }
            logOnce(st, "cand:" + c.getClass().getName() + ":" + idName(c) + ":" + action,
                    "Dock:阿里云盘候选 " + c.getClass().getSimpleName() + "/" + idName(c)
                            + " 高=" + c.getHeight() + " 底边差=" + delta + "px"
                            + " 锚=" + anchorKind(anchorId, bandIds)
                            + " 动作=" + (action.length() == 0 ? "无(等扩祖先/下轮复核)" : action));
        }
        diag[1] = nearest == Integer.MAX_VALUE ? -1 : nearest;
        return fixed;
    }

    private static String anchorKind(int anchorId, int[] bandIds) {
        if (anchorId == View.NO_ID) return "无";
        if (anchorId == bandIds[0]) return "底栏本体";
        if (anchorId == bandIds[1]) return "父容器";
        return "其它";
    }

    private static boolean hasFixedAncestor(View c, ArrayList<View> fixedRoots) {
        ViewParent p = c.getParent();
        for (int hop = 0; hop < 16 && p instanceof View; hop++) {
            if (fixedRoots.contains(p)) return true;
            p = ((View) p).getParent();
        }
        return false;
    }

    /**
     * ConstraintLayout 子项的 bottom 是否锚在底栏带上（本体或父容器）；
     * 是则返回锚的那个 id，否则 NO_ID。官方包 fragment_container 锚的是
     * 父容器 tabBarContainer，只认本体 id 永远漏检——这是旧版的根子。
     */
    private static int anchoredBandId(View c, int[] bandIds) {
        try {
            ViewGroup.LayoutParams lp = c.getLayoutParams();
            if (lp == null || !lp.getClass().getName().contains("ConstraintLayout$LayoutParams")) {
                return View.NO_ID;
            }
            int bt = lp.getClass().getField("bottomToTop").getInt(lp);
            int bb = lp.getClass().getField("bottomToBottom").getInt(lp);
            for (int id : bandIds) {
                if (id != View.NO_ID && (bt == id || bb == id)) return id;
            }
        } catch (Throwable t) {
            // 反射拿不到就当没锚，走几何 + 滚动内容那条判据。
        }
        return View.NO_ID;
    }

    /** 处理一个候选子项，返回动作描述（空串 = 本轮没动它）。 */
    private static String fixChild(View c, int[] bandIds, int bandExt, State st) {
        ViewGroup.LayoutParams lp = c.getLayoutParams();
        if (lp == null) return "";
        StringBuilder action = new StringBuilder();
        int[] orig = st.saved.get(c);
        if (orig == null) {
            orig = new int[]{Integer.MIN_VALUE, Integer.MIN_VALUE,
                    lp instanceof ViewGroup.MarginLayoutParams
                            ? ((ViewGroup.MarginLayoutParams) lp).bottomMargin : 0,
                    c.getPaddingBottom(), lp.height};
            st.saved.put(c, orig);
        }
        // ① ConstraintLayout：bottom 锚在底栏带上 -> 改锚父容器底边。
        if (lp.getClass().getName().contains("ConstraintLayout$LayoutParams")) {
            try {
                Field fTop = lp.getClass().getField("bottomToTop");
                Field fBottom = lp.getClass().getField("bottomToBottom");
                int bt = fTop.getInt(lp);
                int bb = fBottom.getInt(lp);
                if (orig[0] == Integer.MIN_VALUE) {
                    orig[0] = bt;
                    orig[1] = bb;
                }
                boolean onBand = false;
                for (int id : bandIds) {
                    if (id != View.NO_ID && (bt == id || bb == id)) onBand = true;
                }
                if (onBand) {
                    fTop.setInt(lp, -1);
                    fBottom.setInt(lp, 0); // PARENT_ID
                    if (lp instanceof ViewGroup.MarginLayoutParams) {
                        AliyunLayoutGuard.ownBottomMargin(c, orig[2], 0);
                        ((ViewGroup.MarginLayoutParams) lp).bottomMargin = 0;
                    }
                    action.append("改锚父底");
                    // 平台 growContentToBottom 会把 0dp 子项写成显式高度，
                    // 双锚 + 固定高按 bias 居中溢出、底边只伸半个带高。
                    // top 锚在父容器时恢复 0dp 匹配约束，让它真拉满。
                    try {
                        int topToTop = lp.getClass().getField("topToTop").getInt(lp);
                        if (topToTop == 0 && lp.height != 0) {
                            AliyunLayoutGuard.ownHeight(c, orig[4], 0);
                            lp.height = 0;
                            action.append("+高归0dp");
                        }
                    } catch (Throwable ignored) {
                    }
                }
            } catch (Throwable ignored) {
                // 反射失败走下面的兜底。
            }
        }
        // ② RelativeLayout：ABOVE/ALIGN_BOTTOM(底栏带) -> ALIGN_PARENT_BOTTOM。
        if (action.length() == 0 && lp instanceof RelativeLayout.LayoutParams) {
            try {
                RelativeLayout.LayoutParams rlp = (RelativeLayout.LayoutParams) lp;
                int[] rules = rlp.getRules();
                boolean onBand = false;
                for (int id : bandIds) {
                    if (id != View.NO_ID && (rules[RelativeLayout.ABOVE] == id
                            || rules[RelativeLayout.ALIGN_BOTTOM] == id)) onBand = true;
                }
                if (onBand) {
                    rlp.removeRule(RelativeLayout.ABOVE);
                    rlp.removeRule(RelativeLayout.ALIGN_BOTTOM);
                    rlp.addRule(RelativeLayout.ALIGN_PARENT_BOTTOM);
                    AliyunLayoutGuard.ownBottomMargin(c, orig[2], 0);
                    rlp.bottomMargin = 0;
                    action.append("RL改规则");
                }
            } catch (Throwable ignored) {
            }
        }
        // ③ 兜底：给子项本身负 bottomMargin（不是外层容器）+ 放开祖先裁剪。
        // 量按整带高给（带顶到根底），旧版只给 TabLayout 高，差着分隔线、
        // marginBottom 和导航栏那条，底边永远差一截。
        if (action.length() == 0 && lp instanceof ViewGroup.MarginLayoutParams) {
            ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) lp;
            int want = orig[2] - bandExt;
            // 守卫登记（第7项）：负边距目标登记，宿主写回在分发点改回。
            AliyunLayoutGuard.ownBottomMargin(c, orig[2], want);
            if (mlp.bottomMargin != want) {
                mlp.bottomMargin = want;
                action.append("负边距").append(want);
            } else {
                action.append("负边距已就位");
            }
            unclipUpward(c, 3);
        }
        AliyunLayoutGuard.ownPaddingBottom(c, orig[3], 0);
        if (c.getPaddingBottom() != 0) {
            c.setPadding(c.getPaddingLeft(), c.getPaddingTop(), c.getPaddingRight(), 0);
            if (action.length() == 0) action.append("清下内边距");
        }
        if (c instanceof ViewGroup && ((ViewGroup) c).getClipToPadding()) {
            ((ViewGroup) c).setClipToPadding(false);
            if (action.length() == 0) action.append("放开clipToPadding");
        }
        if (action.length() > 0) {
            try {
                c.setLayoutParams(lp);
            } catch (Throwable ignored) {
            }
        }
        return action.toString();
    }

    /**
     * 沿祖先链扩到屏底：当前视图或其整宽祖先的底边停在屏底上方时，
     * 把高度补到屏底。ConstraintLayout 的 0dp 匹配约束子项不改高
     * （改高就是 bias 居中溢出那条老路）——它若锚在底栏带上就改锚，
     * 否则只扩父层；MATCH_PARENT 的高度被父布局决定，同样只扩父层。
     */
    private static boolean expandChain(View c, int rootH, int[] bandIds, int bandExt, State st) {
        boolean changed = false;
        View cur = c;
        int[] loc = new int[2];
        for (int hop = 0; hop < 5 && cur != null; hop++) {
            // 先放开裁剪再判到没到屏底：父层 clipChildren 不放开，
            // 子项扩得再长也会被父层底边切掉。
            if (cur instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) cur;
                if (g.getClipChildren()) { g.setClipChildren(false); changed = true; }
                if (g.getClipToPadding()) { g.setClipToPadding(false); changed = true; }
            }
            cur.getLocationInWindow(loc);
            int bottom = loc[1] + cur.getHeight();
            if (bottom >= rootH - 2) break;
            ViewGroup.LayoutParams lp = cur.getLayoutParams();
            if (lp == null) break;
            boolean clMatch = lp.height == 0
                    && lp.getClass().getName().contains("ConstraintLayout$LayoutParams");
            if (clMatch) {
                // 祖先同样锚在底栏带上（且够高，不是状态条）就一并改锚。
                if (cur != c && cur.getHeight() >= rootH * 0.3f
                        && anchoredBandId(cur, bandIds) != View.NO_ID
                        && fixChild(cur, bandIds, bandExt, st).length() > 0) {
                    changed = true;
                }
            } else if (lp.height > 0 || lp.height == ViewGroup.LayoutParams.WRAP_CONTENT) {
                int desired = rootH - Math.max(0, loc[1]);
                if (desired > 0) {
                    AliyunLayoutGuard.ownHeight(cur, lp.height, desired);
                    if (lp instanceof ViewGroup.MarginLayoutParams) {
                        AliyunLayoutGuard.ownBottomMargin(cur,
                                ((ViewGroup.MarginLayoutParams) lp).bottomMargin, 0);
                    }
                }
                if (desired > 0 && lp.height != desired) {
                    lp.height = desired;
                    if (lp instanceof ViewGroup.MarginLayoutParams) {
                        ((ViewGroup.MarginLayoutParams) lp).bottomMargin = 0;
                    }
                    try {
                        cur.setLayoutParams(lp);
                    } catch (Throwable ignored) {
                    }
                    changed = true;
                }
            }
            AliyunLayoutGuard.ownPaddingBottom(cur, cur.getPaddingBottom(), 0);
            if (cur.getPaddingBottom() != 0) {
                cur.setPadding(cur.getPaddingLeft(), cur.getPaddingTop(),
                        cur.getPaddingRight(), 0);
                changed = true;
            }
            ViewParent p = cur.getParent();
            cur = p instanceof View ? (View) p : null;
        }
        return changed;
    }

    private static void unclipUpward(View v, int hops) {
        View cur = v;
        for (int i = 0; i < hops && cur != null; i++) {
            if (cur instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) cur;
                if (g.getClipChildren()) g.setClipChildren(false);
                if (g.getClipToPadding()) g.setClipToPadding(false);
            }
            ViewParent p = cur.getParent();
            cur = p instanceof View ? (View) p : null;
        }
    }

    /**
     * 子树里有没有滚动/自绘内容。深度 6、每层看前 24 个子项：
     * 首页 fragment_container → 页根 LinearLayout → FrameLayout →
     * SwipeRefreshLayout → EpoxyRecyclerView 已经 4 层，页根再套一层
     * 容器旧版（深度 4）就漏；Compose/WebView 页没有 Recycler 类名，
     * 一并认作内容容器。
     */
    private static boolean hasScrollable(View v, int depth) {
        if (v == null || depth < 0) return false;
        try {
            String n = v.getClass().getName();
            if (n.contains("Recycler") || n.contains("Pager") || n.contains("Scroll")
                    || n.contains("ListView") || n.contains("GridView")
                    || n.contains("Compose") || n.contains("WebView")
                    || n.contains("ComponentHost") || n.contains("Litho")) return true;
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount() && i < 24; i++) {
                    if (hasScrollable(g.getChildAt(i), depth - 1)) return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    /** 内容卡片：高过 Dock(72dp)、带文字/图标/可点子项、非底栏祖先（2026-12-18 补遗漏）。 */
    private static boolean isContentCard(View v, View bar) {
        try {
            float d = v.getResources().getDisplayMetrics().density;
            if (!(v instanceof ViewGroup) || v.getHeight() <= 72f * d) return false;
            if (bar != null) {
                android.view.ViewParent p = bar.getParent();
                while (p instanceof View) {
                    if (p == v) return false;
                    p = ((View) p).getParent();
                }
            }
            java.util.ArrayDeque<View> q = new java.util.ArrayDeque<View>();
            q.add(v);
            int budget = 160;
            while (!q.isEmpty() && budget-- > 0) {
                View c = q.poll();
                if (c != v && (c instanceof android.widget.TextView
                        || c instanceof android.widget.ImageView || c.isClickable())) return true;
                if (c instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) c;
                    for (int i = 0; i < g.getChildCount(); i++) q.add(g.getChildAt(i));
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }
}
