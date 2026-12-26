package com.hoverbar.app.apps.youtube;

import android.graphics.Rect;
import android.view.View;
import android.view.ViewGroup;

import com.hoverbar.app.DockPrefs;
import com.hoverbar.app.Glass;
import com.hoverbar.app.Hooks;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * YouTube Shorts 控件抬高（2026-12-26 用户点名：Shorts 界面控件抬高到
 * Dock 上方 4dp，包含最底部的控制进度条；头像名称也抬高）。
 *
 * <p>此前七家视频区「取消抬高、保留原生」的口径被这次点名覆盖，只覆盖
 * YouTube Shorts 这一处，其它视频区/其它家不动。
 *
 * <p>锚点全部核对当前官方包 21.51.370 的 resources.arsc，id 名都在：
 * 进度条 {@code reel_time_bar}、Shorts 根 {@code reel_watch_fragment_root}、
 * 头像/名称所在的 {@code reel_player_info_panel} /
 * {@code reel_right_byline_container(_row)} / {@code reel_player_footer_container}，
 * 以及底部操作区 {@code reel_bottom_action_bar(_container)} 和右侧控件组
 * {@code reel_control_group}。布局在分包里不在本地，所以不假设层级：
 * 以每条进度条为锚，确认它在 Shorts 根里面，再在它所在的单页子树里
 * 按 id 找控件容器（findViewById，不扫页面、不几何猜控件）。
 *
 * <p>抬高量实测算，不写死：目标是进度条底边停在展开 Dock 上沿上方
 * 4dp（Dock 高 64dp、离底 8dp，见 {@link DockPrefs}；收成圆时圆上沿
 * 还低 14dp，按展开上沿算，点圆展开 Dock 也不压控件）。同一页的
 * 头像/名称/操作区/右侧控件组跟进度条同量抬高，相对位置不变。
 * 候选容器互相嵌套时只抬最外层一层，不叠加；高过根六成的整屏容器
 * 不抬（那会把顶部控件一起带走），改抬它里面的小容器。
 *
 * <p>触发：进度条或控件容器 attach 后有界 90 帧复查（等布局落定、
 * 原生栏藏掉后进度条下沉到位），布局变化和切到 Shorts 格时再有界
 * 复查；帧数用完就停，不轮询。宿主之后写回 translationY 时按原值
 * 加抬高量拦截，不让抬高被宿主动画/内边距刷新覆盖。原 translationY
 * 记账，进度条/控件 detach、离开 Shorts、Dock 拆除时还原。每页实测
 * 日志记认到/跳过的容器及原因、自然底边、目标底边、抬高量和失败
 * 警告；认不到就明说，不假报。
 */
public final class YoutubeShortsLift {

    private YoutubeShortsLift() {}

    /** 进度条底边离展开 Dock 上沿的距离（用户定 4dp）。 */
    private static final int GAP_ABOVE_DOCK_DP = 4;

    private static final String ID_TIME_BAR = "reel_time_bar";
    private static final String ID_ROOT = "reel_watch_fragment_root";
    private static final String[] ID_PAGERS = {
            "reel_watch_pager_view_pager"};
    /** 头像/名称/底部操作/右侧控件的容器 id（同页子树内按 id 找）。 */
    private static final String[] ID_CONTROLS = {
            "reel_bottom_action_bar_container",
            "reel_bottom_action_bar",
            "reel_player_footer_container",
            "reel_player_info_panel",
            "reel_right_byline_container",
            "reel_right_byline_container_row",
            "reel_control_group",
            "reel_right_dyn_bar",
            "reel_a11y_horizontal_container",
            "reel_player_suggested_action",
            "reel_video_interactions",
            "reel_player_overlay_container",
    };
    /** 这些容器认到才算头像/名称在抬高范围里（日志如实报）。 */
    private static final String[] ID_AVATAR_NAME = {
            "reel_player_info_panel",
            "reel_right_byline_container",
            "reel_right_byline_container_row",
            "reel_player_footer_container",
            "reel_bottom_action_bar_container",
            "reel_bottom_action_bar",
    };

    private static boolean installed;
    private static boolean idsResolved;
    private static int idTimeBar;
    private static int idRoot;
    private static final int[] idPagers = new int[ID_PAGERS.length];
    private static final int[] idControls = new int[ID_CONTROLS.length];

    private static final class Page {
        int generation;
        boolean layoutHooked;
        boolean rootLayoutHooked;
        boolean logged;
        int lastLoggedLift = -1;
        final List<View> touched = new ArrayList<>();
    }

    private static final Map<View, Page> PAGES =
            Collections.synchronizedMap(new WeakHashMap<View, Page>());
    /** 被抬过的 View 的原 translationY，拆除/detach 时原样还。 */
    private static final Map<View, Float> ORIG =
            Collections.synchronizedMap(new WeakHashMap<View, Float>());
    /** 已抬 View 当前抬高量（px，正数向上）；宿主写回时叠加拦截。 */
    private static final Map<View, Float> LIFT =
            Collections.synchronizedMap(new WeakHashMap<View, Float>());
    /** 已 attach 的控件候选（按 id 登记，apply 时按同根/当前页筛选）。 */
    private static final Map<View, String> CANDIDATES =
            Collections.synchronizedMap(new WeakHashMap<View, String>());
    private static boolean applyingTranslation;

    public static synchronized void install() {
        if (installed) return;
        installed = true;
        try {
            Method attach = View.class.getDeclaredMethod("onAttachedToWindow");
            attach.setAccessible(true);
            Hooks.hook(attach).intercept(chain -> {
                Object r = chain.proceed(chain.getArgs().toArray());
                try {
                    Object self = chain.getThisObject();
                    if (self instanceof View) onAttached((View) self);
                } catch (Throwable ignored) {}
                return r;
            });
            Method translation = View.class.getMethod(
                    "setTranslationY", float.class);
            Hooks.hook(translation).intercept(chain -> {
                Object self = chain.getThisObject();
                Object[] args = chain.getArgs().toArray();
                if (!applyingTranslation && self instanceof View
                        && args.length > 0 && args[0] instanceof Number) {
                    Float lift = LIFT.get(self);
                    if (lift != null && lift > 0f) {
                        float hostY = ((Number) args[0]).floatValue();
                        ORIG.put((View) self, hostY);
                        args[0] = hostY - lift;
                    }
                }
                return chain.proceed(args);
            });
            Method detach = View.class.getDeclaredMethod("onDetachedFromWindow");
            detach.setAccessible(true);
            Hooks.hook(detach).intercept(chain -> {
                try {
                    Object self = chain.getThisObject();
                    if (self instanceof View) onDetached((View) self);
                } catch (Throwable ignored) {}
                return chain.proceed(chain.getArgs().toArray());
            });
            Glass.log("YouTube:Shorts控件抬高钩子已挂上"
                    + "（attach登记+宿主translationY写回拦截）");
        } catch (Throwable t) {
            installed = false;
            Glass.warn("YouTube:Shorts控件抬高钩子没挂上 " + t);
        }
    }

    /** 切到 Shorts 格：已挂着的页再有界复查一轮（宿主可能把位置写回去）。 */
    public static void onSelectedChanged(int selected) {
        if (selected != 1) return;
        for (View timeBar : new ArrayList<>(PAGES.keySet())) {
            if (timeBar != null && timeBar.isAttachedToWindow()) {
                schedule(timeBar, 60);
            }
        }
    }

    /** Dock 拆除：所有抬过的控件还原原生位置。 */
    public static void restoreAll() {
        synchronized (ORIG) {
            for (Map.Entry<View, Float> e : ORIG.entrySet()) {
                try {
                    if (e.getKey() != null) {
                        setTranslationGuarded(e.getKey(), e.getValue());
                    }
                } catch (Throwable ignored) {}
            }
            ORIG.clear();
            LIFT.clear();
        }
        synchronized (PAGES) {
            for (Page p : PAGES.values()) if (p != null) p.generation++;
            PAGES.clear();
        }
    }

    private static void onAttached(View v) {
        resolveIds(v);
        String controlName = controlName(v.getId());
        if (controlName != null) {
            CANDIDATES.put(v, controlName);
            for (View timeBar : new ArrayList<>(PAGES.keySet())) {
                if (timeBar != null && timeBar.isAttachedToWindow()
                        && ancestorWithId(timeBar, idRoot) != null
                        && ancestorWithId(timeBar, idRoot)
                                == ancestorWithId(v, idRoot)) {
                    schedule(timeBar, 60);
                }
            }
        }
        if (idTimeBar == 0 || v.getId() != idTimeBar) return;
        Page page = PAGES.get(v);
        if (page == null) {
            page = new Page();
            PAGES.put(v, page);
        }
        if (!page.layoutHooked) {
            page.layoutHooked = true;
            // 原生栏藏掉/转屏/评论面板开合都会改布局：布局一变有界复查，
            // 抬高量按新的自然底边重算，不靠轮询守。
            v.addOnLayoutChangeListener(
                    (view, l, t, r, b, ol, ot, or, ob) -> schedule(v, 30));
        }
        // 回收页 attach 时几何可能已落定：先同步抬一次，出现即在抬高位，
        // 不等下一帧；几何没落定则靠下面有界逐帧复查纠正。
        try { apply(v, page, false); } catch (Throwable ignored) {}
        schedule(v, 120);
    }

    private static void onDetached(View v) {
        CANDIDATES.remove(v);
        Float orig = ORIG.remove(v);
        LIFT.remove(v);
        if (orig != null) setTranslationGuarded(v, orig);
        if (idTimeBar == 0 || v.getId() != idTimeBar) return;
        Page page = PAGES.remove(v);
        if (page == null) return;
        page.generation++;
        restorePage(page);
    }

    private static void restorePage(Page page) {
        for (View touched : page.touched) {
            Float orig = ORIG.remove(touched);
            LIFT.remove(touched);
            if (orig != null) setTranslationGuarded(touched, orig);
        }
        page.touched.clear();
    }

    private static void setTranslationGuarded(View v, float y) {
        applyingTranslation = true;
        try { v.setTranslationY(y); } catch (Throwable ignored) {}
        applyingTranslation = false;
    }

    private static String controlName(int id) {
        if (id == 0) return null;
        for (int i = 0; i < ID_CONTROLS.length; i++) {
            if (idControls[i] == id) return ID_CONTROLS[i];
        }
        return null;
    }

    private static void schedule(View timeBar, int frames) {
        Page page = PAGES.get(timeBar);
        if (page == null) return;
        final int gen = ++page.generation;
        timeBar.postOnAnimation(() -> recheck(timeBar, page, gen, frames));
    }

    private static void recheck(View timeBar, Page page, int gen, int framesLeft) {
        if (gen != page.generation || !timeBar.isAttachedToWindow()) return;
        boolean done = false;
        try {
            done = apply(timeBar, page, framesLeft <= 1);
        } catch (Throwable t) {
            Glass.warnOnce("youtube-shorts-lift-fail",
                    "YouTube:Shorts控件抬高失败 " + t);
            return;
        }
        if (done || framesLeft <= 1) return;
        timeBar.postOnAnimation(() -> recheck(timeBar, page, gen, framesLeft - 1));
    }

    /**
     * 一轮实测+抬高。返回 true = 这一页已落定不用再看；
     * false = 几何还没落定，下一帧再看（帧数有界）。
     */
    private static boolean apply(View timeBar, Page page, boolean lastFrame) {
        float density = timeBar.getResources().getDisplayMetrics().density;
        View root = ancestorWithId(timeBar, idRoot);
        if (root == null) {
            // 不在 Shorts 根里的 reel_time_bar（创作预览等）不碰。
            if (lastFrame) {
                Glass.warnOnce("youtube-shorts-lift-noroot",
                        "YouTube:Shorts控件没抬 原因=进度条不在reel_watch_fragment_root里");
            }
            return false;
        }
        if (timeBar.getHeight() <= 0 || root.getHeight() <= 0) {
            if (lastFrame && !page.logged) {
                page.logged = true;
                Glass.warn("YouTube:Shorts控件没抬 原因=进度条/根高度为0"
                        + " 进度条高=" + timeBar.getHeight()
                        + " 根高=" + root.getHeight());
            }
            return false;
        }

        if (!page.rootLayoutHooked) {
            page.rootLayoutHooked = true;
            // 父层/根层移动或改高时进度条自身 bounds 可能不变，只听
            // 进度条布局会漏掉落定后的位置变化，抬高量冻结在首帧小值。
            root.addOnLayoutChangeListener(
                    (view, l, t, r, b, ol, ot, or, ob) -> schedule(timeBar, 60));
        }
        View pageRoot = pageRootOf(timeBar, root);
        // 候选：进度条本身 + 同页按 id 找到/attach 登记的头像、名称、
        // 文案、底部操作、右侧操作和右下角容器。登记候选按同 Shorts
        // 根、显示中、与当前页纵向重叠筛选，免得抬到相邻页控件。
        Map<View, String> candidates = new LinkedHashMap<>();
        candidates.put(timeBar, ID_TIME_BAR);
        List<String> found = new ArrayList<>();
        List<String> skipped = new ArrayList<>();
        found.add(ID_TIME_BAR);
        int rootTop = topInWindow(root);
        int rootBottom = bottomInWindow(root);
        java.util.Set<View> seen = Collections.newSetFromMap(
                new WeakHashMap<View, Boolean>());
        List<View> pool = new ArrayList<>();
        if (pageRoot instanceof ViewGroup) {
            for (int i = 0; i < ID_CONTROLS.length; i++) {
                if (idControls[i] == 0) continue;
                View c = pageRoot.findViewById(idControls[i]);
                if (c != null && seen.add(c)) pool.add(c);
                View r = root.findViewById(idControls[i]);
                if (r != null && seen.add(r)) pool.add(r);
            }
        }
        synchronized (CANDIDATES) {
            for (View c : CANDIDATES.keySet()) {
                if (c != null && seen.add(c)) pool.add(c);
            }
        }
        for (View c : pool) {
            String name = controlName(c.getId());
            if (name == null || c == timeBar || c == pageRoot || c == root) continue;
            if (ancestorWithId(c, idRoot) != root) {
                skipped.add(name + ":不在同一Shorts根");
                continue;
            }
            if (!c.isAttachedToWindow() || !c.isShown()
                    || c.getVisibility() == View.GONE || c.getHeight() <= 0) {
                skipped.add(name + ":没显示/高0");
                continue;
            }
            int cTop = topInWindow(c);
            int cBottom = bottomInWindow(c);
            if (cBottom <= rootTop + c.getHeight() / 2
                    || cTop >= rootBottom - c.getHeight() / 2) {
                skipped.add(name + ":相邻页");
                continue;
            }
            // 整屏 overlay/interactions 含顶部控件，不整层抬；里面的
            // footer/info/right 小容器单独认。footer 本身只有 184dp，
            // 不在这条里。
            if (c.getHeight() > root.getHeight() * 0.6f) {
                skipped.add(name + ":整屏容器高" + c.getHeight());
                continue;
            }
            if (!candidates.containsKey(c)) {
                candidates.put(c, name);
                if (!found.contains(name)) found.add(name);
            }
        }
        // 嵌套去重：只抬最外层，里面的跟外层一起走，不叠加两遍。
        List<View> kept = new ArrayList<>();
        for (View c : candidates.keySet()) {
            boolean covered = false;
            for (View other : candidates.keySet()) {
                if (other != c && isAncestor(other, c)) { covered = true; break; }
            }
            if (!covered) kept.add(c);
        }

        // 先还原上一轮抬过的，量到的是原生自然位置，再算这一轮抬多少。
        restorePage(page);
        int naturalBottom = bottomInWindow(timeBar);
        Rect visible = new Rect();
        timeBar.getWindowVisibleDisplayFrame(visible);
        int visibleBottom = Math.max(visible.bottom, bottomInWindow(root));
        int dockTop = visibleBottom
                - Math.round((DockPrefs.HEIGHT_DP + DockPrefs.BOTTOM_GAP_DP) * density);
        int targetBottom = dockTop - Math.round(GAP_ABOVE_DOCK_DP * density);
        int lift = naturalBottom - targetBottom;
        if (lift < 0) lift = 0;
        int maxLift = Math.round(140 * density);
        if (lift > maxLift) {
            // 自然底边离目标太远，几何多半没落定或认错页：不硬抬，记警告。
            if (lastFrame && !page.logged) {
                page.logged = true;
                Glass.warn("YouTube:Shorts控件没抬 原因=算出抬高量异常"
                        + " 抬高=" + Math.round(lift / density) + "dp"
                        + " 进度条自然底边=" + naturalBottom
                        + " 目标底边=" + targetBottom
                        + " 认到的容器=" + found + " 跳过=" + skipped);
            }
            return false;
        }
        if (lift == 0 && lastFrame && !page.logged) {
            page.logged = true;
            Glass.warn("YouTube:Shorts控件没抬 原因=算出抬高量0"
                    + " 进度条自然底边=" + naturalBottom
                    + " 目标底边=" + targetBottom
                    + " 可见区底=" + visible.bottom
                    + " Shorts根底=" + bottomInWindow(root)
                    + " 认到的容器=" + found + " 跳过=" + skipped);
        }

        List<String> keptNames = new ArrayList<>();
        List<String> detail = new ArrayList<>();
        for (View c : kept) {
            int natural = bottomInWindow(c);
            float orig = c.getTranslationY();
            ORIG.put(c, orig);
            LIFT.put(c, (float) lift);
            setTranslationGuarded(c, orig - lift);
            page.touched.add(c);
            keptNames.add(candidates.get(c));
            detail.add(candidates.get(c) + "自然底=" + natural
                    + "目标底=" + (natural - lift) + "抬=" + lift + "px"
                    + "抬后实测底=" + bottomInWindow(c));
        }
        int actualBottom = bottomInWindow(timeBar);

        boolean avatarName = false;
        for (String name : found) {
            for (String want : ID_AVATAR_NAME) {
                if (want.equals(name)) avatarName = true;
            }
        }
        if (lift > 0 && (Math.abs(lift - page.lastLoggedLift) > 2 || lastFrame)) {
            page.logged = true;
            page.lastLoggedLift = lift;
            Glass.log("YouTube:Shorts控件已抬高 抬高=" + Math.round(lift / density)
                    + "dp 进度条底边停在Dock上沿上方" + GAP_ABOVE_DOCK_DP + "dp"
                    + " 进度条自然底边=" + naturalBottom
                    + " 目标底边=" + targetBottom
                    + " 抬后实测底边=" + actualBottom
                    + " 逐容器=" + detail
                    + " 实际抬的容器=" + keptNames
                    + " 认到的容器=" + found + " 跳过=" + skipped
                    + " 头像名称容器=" + (avatarName ? "已认到并同量抬高" : "没认到"));
            if (Math.abs(actualBottom - targetBottom) > 3) {
                Glass.warn("YouTube:Shorts控件抬后底边没到位"
                        + " 目标底边=" + targetBottom + " 实测底边=" + actualBottom
                        + " 逐容器=" + detail);
            }
            if (!avatarName) {
                Glass.warnOnce("youtube-shorts-lift-noavatar",
                        "YouTube:Shorts头像名称容器没认到，头像名称可能没跟着抬"
                                + " 认到的容器=" + found);
            }
        }
        boolean rightRail = found.contains("reel_control_group")
                || found.contains("reel_right_dyn_bar")
                || found.contains("reel_a11y_horizontal_container");
        if (lastFrame && lift > 0 && (!avatarName || !rightRail)) {
            Glass.warn("YouTube:Shorts控件抬高不全"
                    + " 头像名称=" + avatarName + " 右侧操作栏=" + rightRail
                    + " 认到的容器=" + found + " 跳过=" + skipped
                    + " 实际抬的容器=" + keptNames);
        }
        // 不提前停：首帧几何没落定时会算出偏小抬高量，旧法认全容器
        // 就停、抬高量冻结，真机看起来没抬。有界帧数内逐帧还原重测
        // 重抬，落定后量准；帧数用完停，宿主写回由拦截守住。
        return false;
    }

    private static int topInWindow(View v) {
        int[] loc = new int[2];
        v.getLocationInWindow(loc);
        return loc[1];
    }

    private static int bottomInWindow(View v) {
        int[] loc = new int[2];
        v.getLocationInWindow(loc);
        return loc[1] + v.getHeight();
    }

    private static View ancestorWithId(View v, int id) {
        if (id == 0) return null;
        Object p = v.getParent();
        while (p instanceof View) {
            View parent = (View) p;
            if (parent.getId() == id) return parent;
            p = parent.getParent();
        }
        return null;
    }

    /** 单页子树根：进度条往上、父层是 pager 或 Shorts 根的那一层。 */
    private static View pageRootOf(View timeBar, View root) {
        View cur = timeBar;
        Object p = cur.getParent();
        while (p instanceof View && p != root) {
            View parent = (View) p;
            for (int pagerId : idPagers) {
                if (pagerId != 0 && parent.getId() == pagerId) return cur;
            }
            cur = parent;
            p = cur.getParent();
        }
        return cur;
    }

    private static boolean isAncestor(View maybeAncestor, View v) {
        Object p = v.getParent();
        while (p instanceof View) {
            if (p == maybeAncestor) return true;
            p = ((View) p).getParent();
        }
        return false;
    }

    private static void resolveIds(View v) {
        if (idsResolved && idTimeBar != 0 && idRoot != 0) return;
        try {
            android.content.res.Resources res = v.getResources();
            String pkg = YoutubeSpec.PKG;
            idTimeBar = res.getIdentifier(ID_TIME_BAR, "id", pkg);
            idRoot = res.getIdentifier(ID_ROOT, "id", pkg);
            for (int i = 0; i < ID_PAGERS.length; i++) {
                idPagers[i] = res.getIdentifier(ID_PAGERS[i], "id", pkg);
            }
            for (int i = 0; i < ID_CONTROLS.length; i++) {
                idControls[i] = res.getIdentifier(ID_CONTROLS[i], "id", pkg);
            }
            idsResolved = idTimeBar != 0 && idRoot != 0;
            if (!idsResolved) {
                Glass.warnOnce("youtube-shorts-lift-idzero",
                        "YouTube:Shorts控件抬高锚点id解析不到"
                                + " reel_time_bar=" + idTimeBar
                                + " reel_watch_fragment_root=" + idRoot
                                + "，下次attach重试");
            } else {
                Glass.log("YouTube:Shorts控件抬高锚点id已解析"
                        + " reel_time_bar=" + idTimeBar
                        + " reel_watch_fragment_root=" + idRoot);
            }
        } catch (Throwable t) {
            Glass.warnOnce("youtube-shorts-lift-ids",
                    "YouTube:Shorts控件抬高锚点id解析失败 " + t);
        }
    }
}
