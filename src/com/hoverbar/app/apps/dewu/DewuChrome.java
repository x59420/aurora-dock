package com.hoverbar.app.apps.dewu;

import android.app.Activity;
import android.view.View;
import android.view.ViewGroup;

import com.hoverbar.app.DockPrefs;
import com.hoverbar.app.Glass;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * 得物页面规则（2026-12-18 用户反馈：底部一排按钮被 Dock 挡住，
 * 滑到这就滑不动了、露不出来）。
 *
 * 根因：DewuLiquidTabPort.releaseReserve 把页面根的原生底栏占位
 * （bottomMargin / paddingBottom ≈ 底栏高）回收归零，内容真铺到
 * 屏底、Dock 后透真内容——但滚动容器也随之没了底部补偿，
 * 滚动范围到头时最后一行正压在 Dock 后面（Dock 64dp + 8dp
 * 底距，比原生底栏高），再滑不动、按钮看不全也点不到。
 * 挡板只盖底栏那一条，不锁滚动；锁住的是滚动范围本身。
 *
 * 改法与丝目/电信/支付宝同口径：只给真滚动容器
 * （RecyclerView/NestedScrollView/ScrollView/ListView，横向的
 * 不算）补 paddingBottom，补到末项能滚到 Dock 上方 4dp，
 * clipToPadding=false 让条目滚动时照样从 Dock 后面过、Dock
 * 后透真内容。非滚动容器一律不 pad（pad 了留透明带透窗口底，
 * 丝目 2026-12-18 教训），不裁顶、不移位、不刷猜测色。
 * 原 padding/clip 记账，不再符合判据的可见容器还原。
 */
public final class DewuChrome {

    private DewuChrome() {}

    private static final class Saved {
        int origPad;
        boolean origClip;
        int desiredPad;
    }

    private static final WeakHashMap<View, Saved> PADDED =
            new WeakHashMap<View, Saved>();

    public static void apply(Activity act, ViewGroup bar, int origBarH) {
        if (act == null || bar == null) return;
        try {
            applyInner(act, bar);
        } catch (Throwable ignored) {
        }
    }

    private static void applyInner(Activity act, ViewGroup bar) {
        View contentV = act.findViewById(android.R.id.content);
        if (!(contentV instanceof ViewGroup)) return;
        ViewGroup content = (ViewGroup) contentV;
        View root = bar.getRootView();
        if (root == null || root.getHeight() <= 0) return;
        float d = act.getResources().getDisplayMetrics().density;
        int[] rootLoc = new int[2];
        root.getLocationInWindow(rootLoc);
        int rootBottom = rootLoc[1] + root.getHeight();
        int dockTop = rootBottom
                - (int) ((DockPrefs.HEIGHT_DP + DockPrefs.BOTTOM_GAP_DP) * d);
        int targetBottom = dockTop - (int) (4f * d);
        int rootW = root.getWidth();
        int rootH = root.getHeight();

        ArrayList<View> found = new ArrayList<View>();
        collect(content, bar, rootW, rootH, targetBottom, found,
                new int[]{0}, 0);
        // 嵌套滚动只补最深一层，祖先再补会双份垫高。
        ArrayList<View> chosen = new ArrayList<View>();
        for (View v : found) {
            boolean ancestorOfOther = false;
            for (View o : found) {
                if (o != v && isAncestor(v, o)) {
                    ancestorOfOther = true;
                    break;
                }
            }
            if (!ancestorOfOther) chosen.add(v);
        }

        Set<View> chosenSet = Collections.newSetFromMap(
                new IdentityHashMap<View, Boolean>());
        chosenSet.addAll(chosen);
        // 不再符合判据的可见容器还原；不可见的（分页离屏页）保留，
        // 切回来不用重补、不会跳。
        Iterator<Map.Entry<View, Saved>> it = PADDED.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<View, Saved> e = it.next();
            View v = e.getKey();
            if (v == null || chosenSet.contains(v)) continue;
            if (!v.isAttachedToWindow() || v.isShown()) {
                restore(v, e.getValue());
                it.remove();
            }
        }

        for (View v : chosen) {
            int[] loc = new int[2];
            v.getLocationInWindow(loc);
            int containerBottom = loc[1] + v.getHeight();
            int needPad = containerBottom - targetBottom;
            if (needPad <= 0) continue;
            Saved sv = PADDED.get(v);
            if (sv == null) {
                sv = new Saved();
                sv.origPad = v.getPaddingBottom();
                sv.origClip = v instanceof ViewGroup
                        && ((ViewGroup) v).getClipToPadding();
                sv.desiredPad = sv.origPad;
                PADDED.put(v, sv);
            } else {
                int pad = v.getPaddingBottom();
                if (pad != sv.desiredPad && pad != sv.origPad) {
                    // 宿主改写了原值：采纳新原值，不拿旧账顶回去。
                    sv.origPad = pad;
                }
            }
            int desired = Math.max(sv.origPad, needPad);
            boolean changed = desired != sv.desiredPad
                    || v.getPaddingBottom() != desired;
            sv.desiredPad = desired;
            if (v.getPaddingBottom() != desired) {
                // 抬高补偿也要挂分发点守卫：宿主下一趟写回 paddingBottom
                // （重绑/刷新/键盘）在 setter 就被改回目标值，控件不会先
                // 落回 Dock 后面再被扫描抬起来（无升起过程）。
                DewuLayoutGuard.ownPaddingBottom(v, sv.origPad, desired);
                v.setPadding(v.getPaddingLeft(), v.getPaddingTop(),
                        v.getPaddingRight(), desired);
            }
            if (v instanceof ViewGroup
                    && ((ViewGroup) v).getClipToPadding()) {
                ((ViewGroup) v).setClipToPadding(false);
            }
            if (changed) {
                Glass.log("Dock:得物滚动补偿 " + v.getClass().getSimpleName()
                        + " " + v.getWidth() + "x" + v.getHeight()
                        + " pad " + sv.origPad + "→" + desired
                        + "px（末项可滚到 Dock 上方 4dp）");
                com.hoverbar.app.Evidence.ok("抬高", 0L, "hook:raise",
                        v.getClass().getSimpleName() + " pad " + sv.origPad
                                + "→" + desired + " 目标底 " + targetBottom);
            }
        }
    }

    private static void restore(View v, Saved sv) {
        try {
            DewuLayoutGuard.release(v, DewuLayoutGuard.PADDING_BOTTOM);
            if (v.getPaddingBottom() == sv.desiredPad
                    && sv.desiredPad != sv.origPad) {
                v.setPadding(v.getPaddingLeft(), v.getPaddingTop(),
                        v.getPaddingRight(), sv.origPad);
            }
            if (v instanceof ViewGroup) {
                ((ViewGroup) v).setClipToPadding(sv.origClip);
            }
        } catch (Throwable ignored) {
        }
    }

    private static boolean isAncestor(View a, View b) {
        android.view.ViewParent p = b.getParent();
        while (p instanceof View) {
            if (p == a) return true;
            p = ((View) p).getParent();
        }
        return false;
    }

    private static void collect(View v, ViewGroup bar, int rootW, int rootH,
                                int targetBottom, ArrayList<View> out,
                                int[] visited, int depth) {
        if (v == null || depth > 16 || visited[0]++ > 2000) return;
        if (v == bar) return;
        String cn = v.getClass().getName();
        if (cn.contains("IsoOverlay")
                || cn.startsWith("com.hoverbar.app")) return;
        if (v.getVisibility() != View.VISIBLE) return;
        if (isScrollContainer(v) && v.getWidth() >= rootW * 0.8f
                && v.getHeight() >= rootH * 0.35f) {
            int[] loc = new int[2];
            v.getLocationInWindow(loc);
            int bottom = loc[1] + v.getHeight();
            // 容器底伸进 Dock 区才需要补偿；底边已在目标线之上
            // 的末项本来就看得全，不动。
            if (bottom > targetBottom && loc[1] < targetBottom) {
                out.add(v);
            }
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                collect(g.getChildAt(i), bar, rootW, rootH, targetBottom,
                        out, visited, depth + 1);
            }
        }
    }

    /** 真纵向滚动容器：ViewPager2 与横向 RecyclerView 不算。 */
    private static boolean isScrollContainer(View v) {
        try {
            String cn = v.getClass().getName().toLowerCase(Locale.ROOT);
            if (cn.contains("viewpager")) return false;
            if (cn.contains("recyclerview")) return verticalRecycler(v);
            return cn.contains("nestedscroll") || cn.contains("scrollview")
                    || cn.contains("listview");
        } catch (Throwable t) {
            return false;
        }
    }

    private static boolean verticalRecycler(View v) {
        try {
            Method m = v.getClass().getMethod("getLayoutManager");
            Object lm = m.invoke(v);
            if (lm == null) return true;
            Method can = lm.getClass().getMethod("canScrollVertically");
            Object r = can.invoke(lm);
            return !(r instanceof Boolean) || (Boolean) r;
        } catch (Throwable t) {
            return true;
        }
    }
}
