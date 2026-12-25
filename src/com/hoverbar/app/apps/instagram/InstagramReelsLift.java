package com.hoverbar.app.apps.instagram;

import android.graphics.Rect;
import android.view.View;
import android.view.ViewGroup;

import com.hoverbar.app.DockPrefs;
import com.hoverbar.app.Glass;
import com.hoverbar.app.Hooks;
import com.hoverbar.app.UnifiedDock;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Instagram Reels 底色去除 + 控件抬高（2026-12-26 用户点名：
 * Reels 把底色去除，控件都抬高）。
 *
 * <p>此前七家视频区「取消抬高、底色也不去、保留原生」的口径被这次
 * 点名覆盖，只覆盖 Instagram Reels 这一处，其它视频区/其它家不动。
 *
 * <p>底色为什么在：Reels 时原生栏藏掉、Dock 收成圆，统一机制的
 * 导航栏透明只在原生栏可见时压（二级页不许被改），宿主切 Reels
 * 写回的黑色导航栏色没人拦；页面里还有给原生栏留位的那截
 * （clips_bottom_space_filler）和底栏阴影条 tab_bar_shadow。
 * 本家处理：InstagramSpec 开 transparentNavOnCollapse，收圆期间
 * 导航栏照样透明、宿主写回不透明色改透明；每页清
 * bottom_space_filler / footer_mask / navigation_bar 容器背景
 * （登记拦截写回、拆除还原），filler 本身设不可见（留位不画），
 * tab_bar_shadow 清背景；内容容器底边没到屏底时拉满到父层底，
 * 视频铺到 Dock 后面。日志报实测：导航栏色、filler 高/背景、
 * 内容容器底边/屏底，清没清净一看便知，不假报。
 *
 * <p>控件抬高：锚点核对官方包 460.0.0.45.74 resources.arsc，
 * id 名都在：进度条 clips_attached_scrubber_container、作者信息
 * clips_author_info_component、文案 clips_caption_component、
 * 媒体信息 clips_media_info_component、右侧操作
 * clips_ufi_component（赞/评论/分享/更多）、回复栏
 * clips_read_only_reply_bar、页脚 clips_control_panel_footer_litho_view。
 * 以每页的 overlay/进度条/操作区为锚，在它所在的单页子树里按 id
 * 找控件容器（findViewById，不扫页面、不几何猜控件）。抬高量实测：
 * 最低控件的自然底边量到展开 Dock 上沿（高 64dp + 离底 8dp）
 * 上方 4dp，同页控件同量抬、相对位置不变；嵌套只抬最外层，
 * 整屏容器不抬（免得顶部控件一起走）。收成圆时圆更低，按展开
 * 上沿算，点圆展开 Dock 也不压控件。
 *
 * <p>触发：锚点 attach 后有界 90 帧复查，布局变化和切到 Reels 格
 * 时再有界复查；帧数用完就停，不轮询。原 translationY/可见性记账，
 * 锚点 detach / Dock 拆除时还原。锚点一个都没认到时记警告明说。
 */
public final class InstagramReelsLift {

    private InstagramReelsLift() {}

    /** 最低控件底边离展开 Dock 上沿的距离（跟 Shorts 同口径 4dp）。 */
    private static final int GAP_ABOVE_DOCK_DP = 4;
    /** Reels 格下标（collapseTab=1）。 */
    private static final int REELS_TAB = 1;

    /** 每页锚点：任一出现就复查这一页。 */
    private static final String[] ID_ANCHORS = {
            "clips_item_overlay_component",
            "clips_attached_scrubber_container",
            "clips_ufi_component",
            "clips_author_info_component",
    };
    /** 要抬高的控件容器（同页子树内按 id 找）。 */
    private static final String[] ID_CONTROLS = {
            "clips_attached_scrubber_container",
            "clips_author_info_component",
            "clips_expanded_author_info_component",
            "clips_caption_component",
            "clips_media_info_component",
            "clips_ufi_component",
            "clips_ufi_more_button_component",
            "clips_read_only_reply_bar",
            "clips_control_panel_footer_litho_view",
            "clips_self_view_right_side_buttons_container",
    };
    /** 底色层：清背景（filler 另设不可见，留位不画）。 */
    private static final String[] ID_BASE = {
            "clips_bottom_space_filler",
            "clips_footer_mask_container",
            "clips_navigation_bar_container",
            "clips_navigation_bar_area",
    };
    /** 单页子树的父层 id：锚点往上、父层是这些的那一层就是单页根。 */
    private static final String[] ID_PARENTS = {
            "clips_items_view",
            "clips_tab_view_pager",
            "clips_container",
            "clips_top_level_container",
    };
    /** 内容容器：底边没到屏底时拉满，视频铺到 Dock 后面。 */
    private static final String[] ID_CONTENT = {
            "clips_container",
            "clips_items_view",
            "clips_top_level_container",
    };

    private static boolean installed;
    private static boolean idsResolved;
    private static final int[] idAnchors = new int[ID_ANCHORS.length];
    private static final int[] idControls = new int[ID_CONTROLS.length];
    private static final int[] idBase = new int[ID_BASE.length];
    private static final int[] idParents = new int[ID_PARENTS.length];
    private static final int[] idContent = new int[ID_CONTENT.length];
    private static int idTabShadow;

    private static volatile View barRef;
    private static volatile ViewGroup decorRef;
    private static volatile int selectedRef = -1;
    private static volatile boolean everApplied;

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
    /** 被设不可见的 filler 的原可见性，拆除时原样还。 */
    private static final Map<View, Integer> ORIG_VIS =
            Collections.synchronizedMap(new WeakHashMap<View, Integer>());
    /** 文案收起时的基线高度（量到的最小值），展开判据。 */
    private static final Map<View, Integer> CAPTION_BASE =
            Collections.synchronizedMap(new WeakHashMap<View, Integer>());
    /** 当前展开着的文案 View；非空 = Dock 全藏。 */
    private static final java.util.Set<View> CAPTION_EXPANDED =
            Collections.newSetFromMap(new WeakHashMap<View, Boolean>());
    /** 已挂布局监听的文案 View（文案高度变了复查展开状态）。 */
    private static final java.util.Set<View> CAPTION_HOOKED =
            Collections.newSetFromMap(new WeakHashMap<View, Boolean>());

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
            Glass.warn("Instagram:Reels底色/控件抬高钩子没挂上 " + t);
        }
    }

    /** 选中格变化：记下栏/decor；切到 Reels 格时重压导航栏、清阴影条、复查各页。 */
    public static void onSelectedChanged(View bar, ViewGroup decor, int selected) {
        barRef = bar;
        decorRef = decor;
        selectedRef = selected;
        if (selected != REELS_TAB) {
            // 离开 Reels：文案展开隐藏解除，Dock 跟原生走。
            synchronized (CAPTION_EXPANDED) { CAPTION_EXPANDED.clear(); }
            if (bar != null) UnifiedDock.setExternalHiddenExternal(bar, false);
            return;
        }
        if (bar == null) return;
        int nav = UnifiedDock.reapplyTransparentNavExternal(bar);
        clearTabShadow(bar, decor);
        for (View anchor : new ArrayList<>(PAGES.keySet())) {
            if (anchor != null && anchor.isAttachedToWindow()) {
                schedule(anchor, 60);
            }
        }
        // 锚点 attach 钩子可能错过已挂着的页：从 decor 按 id 找一遍兜底，
        // 90 帧后一个锚点都没认到就记警告，不假报已处理。
        if (decor != null) {
            resolveIds(decor);
            decor.postOnAnimation(() -> findAnchors(decor, 90, nav));
        }
    }

    /** Dock 拆除：所有抬过的控件、设不可见的 filler 还原原生。 */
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
        synchronized (ORIG_VIS) {
            for (Map.Entry<View, Integer> e : ORIG_VIS.entrySet()) {
                try {
                    if (e.getKey() != null) e.getKey().setVisibility(e.getValue());
                } catch (Throwable ignored) {}
            }
            ORIG_VIS.clear();
        }
        synchronized (PAGES) {
            for (Page p : PAGES.values()) if (p != null) p.generation++;
            PAGES.clear();
        }
        everApplied = false;
        synchronized (CAPTION_EXPANDED) { CAPTION_EXPANDED.clear(); }
        CAPTION_BASE.clear();
        CAPTION_HOOKED.clear();
        if (barRef != null) {
            UnifiedDock.setExternalHiddenExternal(barRef, false);
        }
    }

    private static void findAnchors(ViewGroup decor, int framesLeft, int navAtSelect) {
        if (selectedRef != REELS_TAB || !decor.isAttachedToWindow()) return;
        boolean found = false;
        for (int id : idAnchors) {
            if (id == 0) continue;
            View v = decor.findViewById(id);
            if (v != null) {
                found = true;
                onAttached(v);
            }
        }
        if (found || everApplied) return;
        if (framesLeft <= 1) {
            Glass.warnOnce("ig-reels-noanchor",
                    "Instagram:Reels底色/控件没处理 原因=锚点id一个都没认到"
                            + " 导航栏色=" + hex(navAtSelect)
                            + "（导航栏已重压透明，页面底色层和控件没动）");
            return;
        }
        decor.postOnAnimation(() -> findAnchors(decor, framesLeft - 1, navAtSelect));
    }

    private static void clearTabShadow(View bar, ViewGroup decor) {
        try {
            if (decor == null) return;
            resolveIds(decor);
            if (idTabShadow == 0) return;
            View shadow = decor.findViewById(idTabShadow);
            if (shadow != null && shadow.getBackground() != null) {
                UnifiedDock.clearBgExternal(bar, shadow);
            }
        } catch (Throwable ignored) {}
    }

    private static void onAttached(View v) {
        resolveIds(v);
        if (!isAnchor(v.getId())) return;
        Page page = PAGES.get(v);
        if (page == null) {
            page = new Page();
            PAGES.put(v, page);
        }
        if (!page.layoutHooked) {
            page.layoutHooked = true;
            // 原生栏藏掉/转屏/弹层开合都会改布局：布局一变有界复查，
            // 抬高量按新的自然底边重算，不靠轮询守。
            v.addOnLayoutChangeListener(
                    (view, l, t, r, b, ol, ot, or, ob) -> schedule(v, 30));
        }
        schedule(v, 90);
    }

    private static void onDetached(View v) {
        if (!isAnchor(v.getId())) return;
        Page page = PAGES.remove(v);
        if (page == null) return;
        page.generation++;
        restorePage(page);
    }

    private static boolean isAnchor(int id) {
        if (id == View.NO_ID) return false;
        for (int a : idAnchors) if (a != 0 && a == id) return true;
        return false;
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

    private static void schedule(View anchor, int frames) {
        Page page = PAGES.get(anchor);
        if (page == null) return;
        final int gen = ++page.generation;
        anchor.postOnAnimation(() -> recheck(anchor, page, gen, frames));
    }

    private static void recheck(View anchor, Page page, int gen, int framesLeft) {
        if (gen != page.generation || !anchor.isAttachedToWindow()) return;
        boolean done = false;
        try {
            done = apply(anchor, page, framesLeft <= 1);
        } catch (Throwable t) {
            Glass.warnOnce("ig-reels-lift-fail",
                    "Instagram:Reels底色/控件抬高失败 " + t);
            return;
        }
        if (done || framesLeft <= 1) return;
        anchor.postOnAnimation(() -> recheck(anchor, page, gen, framesLeft - 1));
    }

    /**
     * 一轮实测：清底色层 + 控件抬高。返回 true = 这一页已落定；
     * false = 几何/容器还没落定，下一帧再看（帧数有界）。
     */
    private static boolean apply(View anchor, Page page, boolean lastFrame) {
        float density = anchor.getResources().getDisplayMetrics().density;
        View pageRoot = pageRootOf(anchor);
        if (pageRoot == null || pageRoot.getHeight() <= 0) {
            if (lastFrame && !page.logged) {
                page.logged = true;
                Glass.warn("Instagram:Reels控件没抬 原因=单页根高度为0"
                        + " 锚点=" + anchorName(anchor));
            }
            return false;
        }
        View bar = barRef;
        int nav = bar == null ? 0 : UnifiedDock.reapplyTransparentNavExternal(bar);
        if (bar != null) clearTabShadow(bar, decorRef);

        // ---- 底色层：清背景，filler 不可见（留位不画）----
        List<String> baseCleared = new ArrayList<>();
        String fillerInfo = "没认到";
        if (pageRoot instanceof ViewGroup) {
            for (int i = 0; i < ID_BASE.length; i++) {
                if (idBase[i] == 0) continue;
                View v = pageRoot.findViewById(idBase[i]);
                if (v == null) continue;
                boolean hadBg = v.getBackground() != null;
                boolean cleared = bar != null
                        && UnifiedDock.clearBgExternal(bar, v);
                if ("clips_bottom_space_filler".equals(ID_BASE[i])) {
                    fillerInfo = "高=" + Math.round(v.getHeight() / density) + "dp"
                            + " 背景=" + (hadBg ? (cleared ? "已清" : "还在") : "本来没有");
                    if (v.getVisibility() == View.VISIBLE) {
                        if (!ORIG_VIS.containsKey(v)) {
                            ORIG_VIS.put(v, v.getVisibility());
                        }
                        v.setVisibility(View.INVISIBLE);
                    }
                    baseCleared.add(ID_BASE[i] + "(不可见)");
                } else if (hadBg) {
                    baseCleared.add(ID_BASE[i] + (cleared ? "(背景已清)" : "(背景还在)"));
                }
            }
        }

        // ---- 内容容器拉满到屏底：视频铺到 Dock 后面 ----
        String contentInfo = "没认到";
        View cur = anchor;
        while (cur != null) {
            for (int i = 0; i < ID_CONTENT.length; i++) {
                if (idContent[i] != 0 && cur.getId() == idContent[i]) {
                    int bottom = bottomInWindow(cur);
                    Rect vis = new Rect();
                    cur.getWindowVisibleDisplayFrame(vis);
                    if (bar != null && vis.bottom > 0 && bottom < vis.bottom - 2) {
                        UnifiedDock.stretchToParentBottomExternal(bar, cur);
                        bottom = bottomInWindow(cur);
                    }
                    contentInfo = ID_CONTENT[i] + "底边=" + bottom
                            + " 可见区底=" + vis.bottom;
                }
            }
            Object p = cur.getParent();
            cur = p instanceof View ? (View) p : null;
            if (cur == decorRef) break;
        }

        // ---- 文案展开：Dock 全藏，控件位置不变（不重算抬高）----
        if (pageRoot instanceof ViewGroup
                && checkCaptionExpanded(anchor, (ViewGroup) pageRoot, density)) {
            return true;
        }

        // ---- 控件抬高 ----
        Map<View, String> candidates = new LinkedHashMap<>();
        List<String> found = new ArrayList<>();
        if (isControl(anchor.getId())) {
            candidates.put(anchor, anchorName(anchor));
            found.add(anchorName(anchor));
        }
        if (pageRoot instanceof ViewGroup) {
            for (int i = 0; i < ID_CONTROLS.length; i++) {
                if (idControls[i] == 0) continue;
                View c = pageRoot.findViewById(idControls[i]);
                if (c == null || c == pageRoot) continue;
                if (c.getVisibility() == View.GONE || c.getHeight() <= 0) continue;
                // 整屏容器不抬：会把顶部控件一起带走，抬它里面的小容器。
                if (c.getHeight() > pageRoot.getHeight() * 0.6f) continue;
                if (!candidates.containsKey(c)) {
                    candidates.put(c, ID_CONTROLS[i]);
                    found.add(ID_CONTROLS[i]);
                }
            }
        }
        if (candidates.isEmpty()) {
            if (lastFrame && !page.logged) {
                page.logged = true;
                Glass.warn("Instagram:Reels控件没抬 原因=控件容器一个都没认到"
                        + " 锚点=" + anchorName(anchor)
                        + " 单页根=" + pageRoot.getClass().getSimpleName()
                        + " 导航栏色=" + hex(nav) + " filler=" + fillerInfo);
            }
            return false;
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
        int naturalBottom = 0;
        for (View c : kept) {
            if (ORIG.containsKey(c)) continue; // 别的页锚点已抬过，不重复量
            naturalBottom = Math.max(naturalBottom, bottomInWindow(c));
        }
        Rect visible = new Rect();
        anchor.getWindowVisibleDisplayFrame(visible);
        int visibleBottom = visible.bottom > 0
                ? visible.bottom : bottomInWindow(pageRoot);
        int dockTop = visibleBottom
                - Math.round((DockPrefs.HEIGHT_DP + DockPrefs.BOTTOM_GAP_DP) * density);
        int targetBottom = dockTop - Math.round(GAP_ABOVE_DOCK_DP * density);
        int lift = naturalBottom - targetBottom;
        if (lift < 0) lift = 0;
        int maxLift = Math.round(140 * density);
        if (lift > maxLift) {
            if (lastFrame && !page.logged) {
                page.logged = true;
                Glass.warn("Instagram:Reels控件没抬 原因=算出抬高量异常"
                        + " 抬高=" + Math.round(lift / density) + "dp"
                        + " 最低控件自然底边=" + naturalBottom
                        + " 目标底边=" + targetBottom);
            }
            return false;
        }

        List<String> keptNames = new ArrayList<>();
        for (View c : kept) {
            if (ORIG.containsKey(c)) continue;
            float orig = c.getTranslationY();
            ORIG.put(c, orig);
            c.setTranslationY(orig - lift);
            page.touched.add(c);
            keptNames.add(candidates.get(c));
        }
        everApplied = true;

        boolean hasUfi = found.contains("clips_ufi_component");
        boolean hasAuthor = found.contains("clips_author_info_component");
        if (!page.logged) {
            page.logged = true;
            Glass.log("Instagram:Reels底色/控件实测 导航栏色=" + hex(nav)
                    + " filler=" + fillerInfo
                    + " 底色层=" + baseCleared
                    + " 内容=" + contentInfo
                    + " 控件抬高=" + Math.round(lift / density) + "dp"
                    + " 最低控件底边停在Dock上沿上方" + GAP_ABOVE_DOCK_DP + "dp"
                    + " 自然底边=" + naturalBottom + " 目标底边=" + targetBottom
                    + " 实际抬的容器=" + keptNames
                    + " 右侧操作=" + (hasUfi ? "已认到" : "没认到")
                    + " 作者信息=" + (hasAuthor ? "已认到" : "没认到"));
            if (!hasUfi || !hasAuthor) {
                Glass.warnOnce("ig-reels-controls-missing",
                        "Instagram:Reels部分控件容器没认到，认到的=" + found);
            }
            if (nav != 0) {
                Glass.warnOnce("ig-reels-nav-notclear",
                        "Instagram:Reels导航栏色没去净 实测=" + hex(nav));
            }
        }
        // 控件容器还没全出现时继续看几帧（作者/UFI 常晚一帧挂上）。
        return hasUfi && hasAuthor;
    }

    /**
     * 文案展开判据：expanded_author_info 出现，或 caption 高度比收起
     * 基线长出 32dp 以上、或绝对高度超过 96dp。展开时 Dock 全藏且
     * 控件位置不变（调用方直接返回，不重算抬高）；收起时恢复。
     * 返回 true = 当前展开中。
     */
    private static boolean checkCaptionExpanded(View anchor, ViewGroup pageRoot,
                                                float density) {
        View caption = null;
        View expandedAuthor = null;
        for (int i = 0; i < ID_CONTROLS.length; i++) {
            if (idControls[i] == 0) continue;
            if ("clips_caption_component".equals(ID_CONTROLS[i])) {
                caption = pageRoot.findViewById(idControls[i]);
            } else if ("clips_expanded_author_info_component".equals(ID_CONTROLS[i])) {
                expandedAuthor = pageRoot.findViewById(idControls[i]);
            }
        }
        if (caption == null && expandedAuthor == null) return false;
        View key = caption != null ? caption : expandedAuthor;
        int capH = caption == null ? 0 : caption.getHeight();
        if (caption != null && !CAPTION_HOOKED.contains(caption)) {
            CAPTION_HOOKED.add(caption);
            final View cap = caption;
            cap.addOnLayoutChangeListener(
                    (view, l, t, r, b, ol, ot, or, ob) -> {
                        if (b - t != ob - ot) schedule(anchor, 30);
                    });
        }
        boolean authorExpanded = expandedAuthor != null
                && expandedAuthor.getVisibility() == View.VISIBLE
                && expandedAuthor.getHeight() > 0;
        Integer base = CAPTION_BASE.get(key);
        if (capH > 0 && (base == null || capH < base)) {
            base = capH;
            CAPTION_BASE.put(key, base);
        }
        boolean expanded = authorExpanded
                || capH > Math.round(96 * density)
                || (base != null && capH - base >= Math.round(32 * density));
        boolean was;
        synchronized (CAPTION_EXPANDED) {
            was = CAPTION_EXPANDED.contains(key);
            if (expanded) CAPTION_EXPANDED.add(key);
            else CAPTION_EXPANDED.remove(key);
        }
        if (expanded != was) {
            boolean any;
            synchronized (CAPTION_EXPANDED) { any = !CAPTION_EXPANDED.isEmpty(); }
            if (barRef != null) {
                UnifiedDock.setExternalHiddenExternal(barRef, any);
            }
            Glass.log("Instagram:Reels文案" + (expanded ? "已展开 Dock全藏" : "已收起 Dock回来")
                    + " 文案高=" + Math.round(capH / density) + "dp"
                    + " 收起基线=" + (base == null ? "没量到"
                            : Math.round(base / density) + "dp")
                    + " expanded_author_info=" + (authorExpanded ? "出现" : "没出现")
                    + " 控件位置不变");
        }
        return expanded;
    }

    private static boolean isControl(int id) {
        if (id == View.NO_ID) return false;
        for (int c : idControls) if (c != 0 && c == id) return true;
        return false;
    }

    private static String anchorName(View v) {
        try {
            return v.getResources().getResourceEntryName(v.getId());
        } catch (Throwable t) {
            return String.valueOf(v.getId());
        }
    }

    private static String hex(int color) {
        return String.format("#%08x", color);
    }

    private static int bottomInWindow(View v) {
        int[] loc = new int[2];
        v.getLocationInWindow(loc);
        return loc[1] + v.getHeight();
    }

    /** 单页子树根：锚点往上、父层是 pager/items 容器或 RecyclerView 的那一层。 */
    private static View pageRootOf(View anchor) {
        View cur = anchor;
        Object p = cur.getParent();
        while (p instanceof View) {
            View parent = (View) p;
            for (int pid : idParents) {
                if (pid != 0 && parent.getId() == pid) return cur;
            }
            String cls = parent.getClass().getName();
            if (cls.contains("RecyclerView") || cls.contains("ViewPager")) {
                return cur;
            }
            if (parent == decorRef) return cur;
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
            String pkg = InstagramSpec.PKG;
            for (int i = 0; i < ID_ANCHORS.length; i++) {
                idAnchors[i] = res.getIdentifier(ID_ANCHORS[i], "id", pkg);
            }
            for (int i = 0; i < ID_CONTROLS.length; i++) {
                idControls[i] = res.getIdentifier(ID_CONTROLS[i], "id", pkg);
            }
            for (int i = 0; i < ID_BASE.length; i++) {
                idBase[i] = res.getIdentifier(ID_BASE[i], "id", pkg);
            }
            for (int i = 0; i < ID_PARENTS.length; i++) {
                idParents[i] = res.getIdentifier(ID_PARENTS[i], "id", pkg);
            }
            for (int i = 0; i < ID_CONTENT.length; i++) {
                idContent[i] = res.getIdentifier(ID_CONTENT[i], "id", pkg);
            }
            idTabShadow = res.getIdentifier("tab_bar_shadow", "id", pkg);
            idsResolved = true;
            if (idAnchors[0] == 0 && idAnchors[1] == 0) {
                Glass.warn("Instagram:Reels锚点id解析不到"
                        + " clips_item_overlay_component=" + idAnchors[0]
                        + " clips_attached_scrubber_container=" + idAnchors[1]);
            }
        } catch (Throwable t) {
            Glass.warnOnce("ig-reels-ids",
                    "Instagram:Reels锚点id解析失败 " + t);
        }
    }
}
