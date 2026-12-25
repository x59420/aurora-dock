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
 * <p>触发：进度条 attach 后有界 90 帧复查（等布局落定、原生栏藏掉后
 * 进度条下沉到位），布局变化和切到 Shorts 格时再有界复查；帧数用完
 * 就停，不轮询。原 translationY 记账，进度条 detach / Dock 拆除时还原。
 * 每页实测一行日志：抬高量、进度条自然底边、目标底边、实际抬了哪些
 * 容器、头像名称容器认到没有；认不到就明说，不假报。
 */
public final class YoutubeShortsLift {

    private YoutubeShortsLift() {}

    /** 进度条底边离展开 Dock 上沿的距离（用户定 4dp）。 */
    private static final int GAP_ABOVE_DOCK_DP = 4;

    private static final String ID_TIME_BAR = "reel_time_bar";
    private static final String ID_ROOT = "reel_watch_fragment_root";
    private static final String[] ID_PAGERS = {
            "reel_watch_pager_view_pager", "reel_watch_pager_fragment"};
    /** 头像/名称/底部操作/右侧控件的容器 id（同页子树内按 id 找）。 */
    private static final String[] ID_CONTROLS = {
            "reel_bottom_action_bar_container",
            "reel_bottom_action_bar",
            "reel_player_footer_container",
            "reel_player_info_panel",
            "reel_right_byline_container",
            "reel_right_byline_container_row",
            "reel_control_group",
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
        boolean logged;
        final List<View> touched = new ArrayList<>();
    }

    private static final Map<View, Page> PAGES =
            Collections.synchronizedMap(new WeakHashMap<View, Page>());
    /** 被抬过的 View 的原 translationY，拆除/detach 时原样还。 */
    private static final Map<View, Float> ORIG =
            Collections.synchronizedMap(new WeakHashMap<View, Float>());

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
            Method detach = View.class.getDeclaredMethod("onDetachedFromWindow");
            detach.setAccessible(true);
            Hooks.hook(detach).intercept(chain -> {
                try {
                    Object self = chain.getThisObject();
                    if (self instanceof View) onDetached((View) self);
                } catch (Throwable ignored) {}
                return chain.proceed(chain.getArgs().toArray());
            });
        } catch (Throwable t) {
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
                        e.getKey().setTranslationY(e.getValue());
                    }
                } catch (Throwable ignored) {}
            }
            ORIG.clear();
        }
        synchronized (PAGES) {
            for (Page p : PAGES.values()) if (p != null) p.generation++;
            PAGES.clear();
        }
    }

    private static void onAttached(View v) {
        resolveIds(v);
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
        schedule(v, 90);
    }

    private static void onDetached(View v) {
        if (idTimeBar == 0 || v.getId() != idTimeBar) return;
        Page page = PAGES.remove(v);
        if (page == null) return;
        page.generation++;
        restorePage(page);
    }

    private static void restorePage(Page page) {
        for (View touched : page.touched) {
            Float orig = ORIG.remove(touched);
            if (orig != null) {
                try { touched.setTranslationY(orig); } catch (Throwable ignored) {}
            }
        }
        page.touched.clear();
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

        View pageRoot = pageRootOf(timeBar, root);
        // 候选：进度条本身 + 同页按 id 找到的头像/名称/操作/右侧控件容器。
        Map<View, String> candidates = new LinkedHashMap<>();
        candidates.put(timeBar, ID_TIME_BAR);
        List<String> found = new ArrayList<>();
        found.add(ID_TIME_BAR);
        if (pageRoot instanceof ViewGroup) {
            for (int i = 0; i < ID_CONTROLS.length; i++) {
                if (idControls[i] == 0) continue;
                View c = pageRoot.findViewById(idControls[i]);
                if (c == null || c == timeBar || c == pageRoot) continue;
                if (c.getVisibility() == View.GONE || c.getHeight() <= 0) continue;
                // 整屏容器不抬：会把顶部控件一起带走，抬它里面的小容器。
                if (c.getHeight() > root.getHeight() * 0.6f) continue;
                if (!candidates.containsKey(c)) {
                    candidates.put(c, ID_CONTROLS[i]);
                    found.add(ID_CONTROLS[i]);
                }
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
        int visibleBottom = visible.bottom > 0
                ? visible.bottom : bottomInWindow(root);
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
                        + " 目标底边=" + targetBottom);
            }
            return false;
        }

        List<String> keptNames = new ArrayList<>();
        for (View c : kept) {
            float orig = c.getTranslationY();
            ORIG.put(c, orig);
            c.setTranslationY(orig - lift);
            page.touched.add(c);
            keptNames.add(candidates.get(c));
        }

        boolean avatarName = false;
        for (String name : found) {
            for (String want : ID_AVATAR_NAME) {
                if (want.equals(name)) avatarName = true;
            }
        }
        if (!page.logged && lift > 0) {
            page.logged = true;
            Glass.log("YouTube:Shorts控件已抬高 抬高=" + Math.round(lift / density)
                    + "dp 进度条底边停在Dock上沿上方" + GAP_ABOVE_DOCK_DP + "dp"
                    + " 进度条自然底边=" + naturalBottom
                    + " 目标底边=" + targetBottom
                    + " 实际抬的容器=" + keptNames
                    + " 认到的容器=" + found
                    + " 头像名称容器=" + (avatarName ? "已认到并同量抬高" : "没认到"));
            if (!avatarName) {
                Glass.warnOnce("youtube-shorts-lift-noavatar",
                        "YouTube:Shorts头像名称容器没认到，头像名称可能没跟着抬"
                                + " 认到的容器=" + found);
            }
        }
        // 控件容器还没全出现时继续看几帧（头像/名称常晚一帧挂上）；
        // 进度条已抬且头像名称已认到，就可以停了。
        return lift > 0 && avatarName;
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
        if (idsResolved) return;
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
            idsResolved = true;
            if (idTimeBar == 0 || idRoot == 0) {
                Glass.warn("YouTube:Shorts控件抬高锚点id解析不到"
                        + " reel_time_bar=" + idTimeBar
                        + " reel_watch_fragment_root=" + idRoot);
            }
        } catch (Throwable t) {
            Glass.warnOnce("youtube-shorts-lift-ids",
                    "YouTube:Shorts控件抬高锚点id解析失败 " + t);
        }
    }
}
