package com.hoverbar.app.apps.instagram;

import android.view.View;
import android.view.ViewGroup;

import com.hoverbar.app.Glass;
import com.hoverbar.app.Hooks;
import com.hoverbar.app.UnifiedDock;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Instagram Reels 底色去除 + 文案展开隐藏 Dock。
 *
 * <p>控件恢复原生位置（2026-12-26 用户纠正：Reels 控件为什么抬高了，
 * 后面说了不要动，恢复到原生位置）：控件抬高整套删除，不再写任何
 * 控件的 translationY，进度条/作者/文案/右侧操作/回复栏全部停在
 * 原生位置，模块不碰。只保留此前点名的两件：Reels 底色去除
 * （导航栏透明、filler/遮罩/导航容器清背景、内容铺到屏底）和
 * 文案展开时 Dock 全藏。其它宿主/其它界面不动。
 *
 * <p>底色为什么在：Reels 时原生栏藏掉、Dock 收成圆，统一机制的
 * 导航栏透明只在原生栏可见时压，宿主切 Reels 写回的黑色导航栏色
 * 没人拦；页面里还有给原生栏留位的那截
 * （clips_bottom_space_filler）和底栏阴影条 tab_bar_shadow。
 * 本家处理：InstagramSpec 开 transparentNavOnCollapse，收圆期间
 * 导航栏照样透明。2026-12-26 用户决定 Reels 按 YouTube Shorts
 * 视频区办法做：真机实测视频/内容底边 2525、decor 底 2772，
 * 视频没铺到 Dock 后面，压透明只会露窗口黑底；所以把视频面
 * 本身负边距/加高拉到屏底、到 Dock 后面（画面不变形、按比例
 * 放大裁切，用户已接受），再把 filler / footer_mask /
 * navigation_bar / tab_bar_shadow 背景完全压透明。只拉视频面、
 * 不拉整页，进度条/作者/文案/右侧操作等控件屏幕位置保持原生、
 * 不抬高。拉不到视频面就记警告明说，不假报已去除。其它
 * Instagram 界面原生没底色，不碰。
 *
 * <p>触发：锚点 attach 后有界 90 帧复查，布局变化和切到 Reels 格
 * 时再有界复查；帧数用完就停，不轮询。filler 原可见性记账，
 * Dock 拆除时还原。锚点一个都没认到时记警告明说。
 */
public final class InstagramReels {

    private InstagramReels() {}

    /** Reels 格下标（collapseTab=1）。 */
    private static final int REELS_TAB = 1;

    /** 每页锚点：任一出现就复查这一页。 */
    private static final String[] ID_ANCHORS = {
            "clips_item_overlay_component",
            "clips_attached_scrubber_container",
            "clips_ufi_component",
            "clips_author_info_component",
    };
    /** 文案展开判据只认这两个 id，只读高度、不挪位置。 */
    private static final String[] ID_CAPTION = {
            "clips_caption_component",
            "clips_expanded_author_info_component",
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
    /** 内容容器：只量底边判断视频有没有铺到 Dock 后面，不拉高。 */
    private static final String[] ID_CONTENT = {
            "clips_container",
            "clips_items_view",
            "clips_top_level_container",
    };

    private static boolean installed;
    private static boolean idsResolved;
    private static final int[] idAnchors = new int[ID_ANCHORS.length];
    private static final int[] idCaption = new int[ID_CAPTION.length];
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
    }

    private static final Map<View, Page> PAGES =
            Collections.synchronizedMap(new WeakHashMap<View, Page>());
    /** 文案收起时的基线高度（量到的最小值），展开判据。 */
    private static final Map<View, Integer> CAPTION_BASE =
            Collections.synchronizedMap(new WeakHashMap<View, Integer>());
    /** 当前展开着的文案 View；非空 = Dock 全藏。 */
    private static final java.util.Set<View> CAPTION_EXPANDED =
            Collections.newSetFromMap(new WeakHashMap<View, Boolean>());
    /** 已挂布局监听的文案 View（文案高度变了复查展开状态）。 */
    private static final java.util.Set<View> CAPTION_HOOKED =
            Collections.newSetFromMap(new WeakHashMap<View, Boolean>());
    /** 已拉到屏底的视频面原布局记账：{原height, 原bottomMargin, 原paddingBottom}。 */
    private static final Map<View, int[]> PULLED_VIDEO =
            Collections.synchronizedMap(new WeakHashMap<View, int[]>());
    /** 为让视频面越过父层底边关掉裁剪的祖先原值：{clipChildren, clipToPadding}。 */
    private static final Map<ViewGroup, boolean[]> UNCLIPPED =
            Collections.synchronizedMap(new WeakHashMap<ViewGroup, boolean[]>());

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
            Glass.warn("Instagram:Reels底色钩子没挂上 " + t);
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
            // 只放文案这一份：加号菜单还藏着时不能被这里误放。
            InstagramHidden.set(bar, InstagramHidden.SOURCE_CAPTION, false);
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

    /** Dock 拆除：设不可见的 filler 还原原生。 */
    public static void restoreAll() {
        synchronized (PAGES) {
            for (Page p : PAGES.values()) if (p != null) p.generation++;
            PAGES.clear();
        }
        everApplied = false;
        restorePulledVideo();
        synchronized (CAPTION_EXPANDED) { CAPTION_EXPANDED.clear(); }
        CAPTION_BASE.clear();
        CAPTION_HOOKED.clear();
        InstagramHidden.set(barRef, InstagramHidden.SOURCE_CAPTION, false);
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
                    "Instagram:Reels底色没处理 原因=锚点id一个都没认到"
                            + " 导航栏色=" + hex(navAtSelect)
                            + "（导航栏已重压透明，页面底色层没动）");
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
                UnifiedDock.pressTransparentExternal(bar, shadow);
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
            // 不靠轮询守。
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
    }

    private static boolean isAnchor(int id) {
        if (id == View.NO_ID) return false;
        for (int a : idAnchors) if (a != 0 && a == id) return true;
        return false;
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
                    "Instagram:Reels底色处理失败 " + t);
            return;
        }
        if (done || framesLeft <= 1) return;
        anchor.postOnAnimation(() -> recheck(anchor, page, gen, framesLeft - 1));
    }

    /**
     * 一轮实测：清底色层 + 文案展开判据，控件不碰、停原生位置。
     * 返回 true = 这一页已落定；
     * false = 几何/容器还没落定，下一帧再看（帧数有界）。
     */
    private static boolean apply(View anchor, Page page, boolean lastFrame) {
        float density = anchor.getResources().getDisplayMetrics().density;
        View pageRoot = pageRootOf(anchor);
        if (pageRoot == null || pageRoot.getHeight() <= 0) {
            if (lastFrame && !page.logged) {
                page.logged = true;
                Glass.warn("Instagram:Reels底色没处理 原因=单页根高度为0"
                        + " 锚点=" + anchorName(anchor));
            }
            return false;
        }
        View bar = barRef;
        int nav = bar == null ? 0 : UnifiedDock.reapplyTransparentNavExternal(bar);
        if (bar != null) clearTabShadow(bar, decorRef);

        // ---- 先量视频/内容层底边，再决定能不能压透明 ----
        // 视频区不能盲目压透明：底色层下面若不是视频画面而是窗口，
        // 压掉只会露黑底/空白。内容底边到 decor 底才算视频铺到 Dock 后面。
        int decorBottom = decorRef == null ? 0 : bottomInWindow(decorRef);
        int contentBottom = Math.max(bottomInWindow(pageRoot), bottomInWindow(anchor));
        String contentInfo = "单页根底边=" + bottomInWindow(pageRoot)
                + " 锚点底边=" + bottomInWindow(anchor);
        View cur = anchor;
        while (cur != null) {
            for (int i = 0; i < ID_CONTENT.length; i++) {
                if (idContent[i] != 0 && cur.getId() == idContent[i]) {
                    int bottom = bottomInWindow(cur);
                    contentBottom = Math.max(contentBottom, bottom);
                    contentInfo += " " + ID_CONTENT[i] + "底边=" + bottom;
                }
            }
            Object parent = cur.getParent();
            cur = parent instanceof View ? (View) parent : null;
            if (cur == decorRef) break;
        }
        // ---- 视频区办法（同 Shorts）：视频没到 Dock 后面就把视频面拉到屏底 ----
        int contentBottomBeforePull = contentBottom;
        View videoSurface = findVideoSurface(pageRoot);
        int videoBottomBefore = videoSurface == null ? 0 : bottomInWindow(videoSurface);
        if (videoSurface != null) {
            contentBottom = Math.max(contentBottom, videoBottomBefore);
            contentInfo += " 视频面=" + videoSurface.getClass().getSimpleName()
                    + "底边=" + videoBottomBefore;
        }
        String pullInfo = "未拉";
        boolean pullAttempted = false;
        if (decorBottom > 0 && contentBottom < decorBottom - 2) {
            pullAttempted = true;
            int gap = decorBottom - (videoSurface == null ? contentBottom : videoBottomBefore);
            if (videoSurface == null) {
                pullInfo = "拉失败(单页子树里没认到视频面) 缺口=" + gap;
            } else {
                boolean pulled = pullVideoToBottom(videoSurface, gap);
                pullInfo = (pulled ? "已拉视频面到屏底" : "拉失败(视频面布局改不动)")
                        + " 拉前视频底边=" + videoBottomBefore
                        + " 拉前内容底边=" + contentBottomBeforePull
                        + " 缺口=" + gap + " 目标底边=" + decorBottom;
                // 拉后底边要等下一帧布局落定再实测，本帧不假报成功。
                if (pulled) {
                    final String info = pullInfo;
                    anchor.postOnAnimation(() -> InstagramLog.key(
                            "Instagram:Reels视频拉底复查 " + info
                                    + " 拉后视频底边=" + bottomInWindow(videoSurface)
                                    + " decor底=" + decorBottom
                                    + " 是否到Dock后面="
                                    + (bottomInWindow(videoSurface) >= decorBottom - 2)
                                    + " 控件=原生位置未动"));
                }
            }
        }
        boolean videoBehindDock = decorBottom > 0 && contentBottom >= decorBottom - 2;

        // ---- 底色层：视频在后面才压透明；只压背景，不动高度/位置 ----
        List<String> baseCleared = new ArrayList<>();
        List<String> baseMeasured = new ArrayList<>();
        String fillerInfo = "没认到";
        if (pageRoot instanceof ViewGroup) {
            for (int i = 0; i < ID_BASE.length; i++) {
                if (idBase[i] == 0) continue;
                View v = pageRoot.findViewById(idBase[i]);
                if (v == null) continue;
                boolean hadBg = v.getBackground() != null;
                int top = topInWindow(v);
                int bottom = bottomInWindow(v);
                String relation = bottom <= contentBottom
                        ? "底边在视频/内容底边内" : "底边超出视频/内容底边";
                baseMeasured.add(ID_BASE[i] + "[顶=" + top + " 底=" + bottom
                        + " 高=" + Math.round(v.getHeight() / density) + "dp "
                        + relation + " 背景=" + (hadBg ? "有" : "无") + "]");
                if ("clips_bottom_space_filler".equals(ID_BASE[i])) {
                    fillerInfo = "高=" + Math.round(v.getHeight() / density) + "dp"
                            + " 顶=" + top + " 底=" + bottom;
                }
                if ((videoBehindDock || pullAttempted) && bar != null) {
                    boolean cleared = UnifiedDock.pressTransparentExternal(bar, v);
                    baseCleared.add(ID_BASE[i]
                            + (cleared ? "(已压透明)" : "(压透明失败)"));
                }
            }
        }
        if ((videoBehindDock || pullAttempted) && bar != null) clearTabShadow(bar, decorRef);

        // ---- 文案展开：Dock 全藏，控件停原生位置不碰 ----
        if (pageRoot instanceof ViewGroup
                && checkCaptionExpanded(anchor, (ViewGroup) pageRoot, density)) {
            return true;
        }

        everApplied = true;
        boolean baseFound = !baseMeasured.isEmpty();
        boolean pressOk = videoBehindDock && !baseCleared.isEmpty()
                && baseCleared.toString().indexOf("失败") < 0 && nav == 0;
        if ((baseFound || lastFrame) && !page.logged) {
            String line = "Instagram:Reels底色"
                    + (pressOk ? "复查通过(视频在Dock后面，底色层已压透明)"
                            : pullAttempted ? "视频拉底处理中(拉后底边看拉底复查行)"
                            : videoBehindDock ? "复查没去净"
                            : "没处理(视频没铺到Dock后面)")
                    + " 导航栏色=" + hex(nav)
                    + " 视频/内容底边=" + contentBottom
                    + " decor底=" + decorBottom
                    + " 内容=" + contentInfo
                    + " filler=" + fillerInfo
                    + " 底色层位置=" + baseMeasured
                    + " 压透明层=" + baseCleared
                    + " 拉底=" + pullInfo
                    + " 控件=原生位置未动不抬高";
            boolean sent = InstagramLog.key(line, anchor.getContext());
            if (sent || lastFrame) page.logged = true;
            if (!videoBehindDock && videoSurface == null) {
                Glass.warnOnce("ig-reels-video-not-behind-dock",
                        "Instagram:Reels底色卡住 视频/内容底边=" + contentBottom
                                + " decor底=" + decorBottom
                                + " 底色层位置=" + baseMeasured
                                + " 拉底=" + pullInfo
                                + "（没认到视频面拉不到屏底，不假报已去除）");
            } else if (!baseFound) {
                Glass.warnOnce("ig-reels-base-missing",
                        "Instagram:Reels底色层一个都没认到 锚点=" + anchorName(anchor));
            }
            if (nav != 0) {
                Glass.warnOnce("ig-reels-nav-notclear",
                        "Instagram:Reels导航栏色没去净 实测=" + hex(nav));
            }
        }
        // 底色层还没出现/刚拉完视频时继续看几帧复查拉后底边，帧数有界。
        return baseFound && !pullAttempted;
    }


    /** 单页子树里最大的视频面（SurfaceView/TextureView 类名认），没有返回 null。 */
    private static View findVideoSurface(View root) {
        if (root == null) return null;
        View[] best = new View[1];
        findVideoSurface(root, best, 0);
        return best[0];
    }

    private static void findVideoSurface(View v, View[] best, int depth) {
        if (v == null || depth > 12) return;
        String cls = v.getClass().getName();
        if ((cls.contains("SurfaceView") || cls.contains("TextureView"))
                && v.getWidth() > 0 && v.getHeight() > 0) {
            if (best[0] == null
                    || (long) v.getWidth() * v.getHeight()
                            > (long) best[0].getWidth() * best[0].getHeight()) {
                best[0] = v;
            }
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                findVideoSurface(g.getChildAt(i), best, depth + 1);
            }
        }
    }

    /**
     * 把视频面拉到屏底（同 Shorts 内容拉底：负 bottomMargin 补缺口、
     * 清下内边距；边距改不动时直接加高）。祖先裁剪关掉让视频面能
     * 越过原页面底边画到 Dock 后面。只动视频面，控件不动。
     * 原值记账，Dock 拆除时还原。已拉过的不重复拉。
     */
    private static boolean pullVideoToBottom(View video, int gap) {
        try {
            if (gap <= 2) return true;
            ViewGroup.LayoutParams lp = video.getLayoutParams();
            if (lp == null) return false;
            synchronized (PULLED_VIDEO) {
                if (!PULLED_VIDEO.containsKey(video)) {
                    int margin = lp instanceof ViewGroup.MarginLayoutParams
                            ? ((ViewGroup.MarginLayoutParams) lp).bottomMargin : 0;
                    PULLED_VIDEO.put(video,
                            new int[]{lp.height, margin, video.getPaddingBottom(), 0});
                }
            }
            // 缺口只增不减：拉后底边变了也不能把已拉的量缩回去。
            int[] rec = PULLED_VIDEO.get(video);
            if (gap > rec[3]) rec[3] = gap;
            gap = rec[3];
            boolean changed = false;
            // 二选一不叠加：固定高就加高，match_parent 就负边距补缺口。
            if (lp.height > 0) {
                int wantH = rec[0] + gap;
                if (lp.height != wantH) {
                    lp.height = wantH;
                    changed = true;
                }
            } else if (lp instanceof ViewGroup.MarginLayoutParams) {
                ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) lp;
                int want = rec[1] - gap;
                if (mlp.bottomMargin != want) {
                    mlp.bottomMargin = want;
                    changed = true;
                }
            } else {
                return false;
            }
            if (changed) video.setLayoutParams(lp);
            if (video.getPaddingBottom() > 0) {
                video.setPadding(video.getPaddingLeft(), video.getPaddingTop(),
                        video.getPaddingRight(), 0);
            }
            // 祖先不裁剪，视频面才能画过原页面底边到 Dock 后面。
            Object parent = video.getParent();
            while (parent instanceof ViewGroup && parent != decorRef) {
                ViewGroup g = (ViewGroup) parent;
                synchronized (UNCLIPPED) {
                    if (!UNCLIPPED.containsKey(g)) {
                        UNCLIPPED.put(g, new boolean[]{
                                g.getClipChildren(), g.getClipToPadding()});
                    }
                }
                if (g.getClipChildren()) g.setClipChildren(false);
                if (g.getClipToPadding()) g.setClipToPadding(false);
                parent = g.getParent();
            }
            video.requestLayout();
            return true;
        } catch (Throwable t) {
            Glass.warnOnce("ig-reels-pull-fail",
                    "Instagram:Reels视频拉底失败 " + t);
            return false;
        }
    }

    /** Dock 拆除：视频面高度/边距/内边距和祖先裁剪还原原生。 */
    private static void restorePulledVideo() {
        synchronized (PULLED_VIDEO) {
            for (Map.Entry<View, int[]> e : PULLED_VIDEO.entrySet()) {
                try {
                    View v = e.getKey();
                    ViewGroup.LayoutParams lp = v.getLayoutParams();
                    if (lp != null) {
                        lp.height = e.getValue()[0];
                        if (lp instanceof ViewGroup.MarginLayoutParams) {
                            ((ViewGroup.MarginLayoutParams) lp).bottomMargin =
                                    e.getValue()[1];
                        }
                        v.setLayoutParams(lp);
                    }
                    v.setPadding(v.getPaddingLeft(), v.getPaddingTop(),
                            v.getPaddingRight(), e.getValue()[2]);
                } catch (Throwable ignored) {}
            }
            PULLED_VIDEO.clear();
        }
        synchronized (UNCLIPPED) {
            for (Map.Entry<ViewGroup, boolean[]> e : UNCLIPPED.entrySet()) {
                try {
                    e.getKey().setClipChildren(e.getValue()[0]);
                    e.getKey().setClipToPadding(e.getValue()[1]);
                } catch (Throwable ignored) {}
            }
            UNCLIPPED.clear();
        }
    }

    /**
     * 文案展开判据：expanded_author_info 出现，或 caption 高度比收起
     * 基线长出 32dp 以上、或绝对高度超过 96dp。展开时 Dock 全藏且
     * 控件停原生位置不碰；收起时恢复。
     * 返回 true = 当前展开中。
     */
    private static boolean checkCaptionExpanded(View anchor, ViewGroup pageRoot,
                                                float density) {
        View caption = null;
        View expandedAuthor = null;
        if (idCaption[0] != 0) caption = pageRoot.findViewById(idCaption[0]);
        if (idCaption[1] != 0) expandedAuthor = pageRoot.findViewById(idCaption[1]);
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
            InstagramHidden.set(barRef, InstagramHidden.SOURCE_CAPTION, any);
            InstagramLog.key("Instagram:Reels文案" + (expanded ? "已展开 Dock全藏" : "已收起 Dock回来")
                    + " 文案高=" + Math.round(capH / density) + "dp"
                    + " 收起基线=" + (base == null ? "没量到"
                            : Math.round(base / density) + "dp")
                    + " expanded_author_info=" + (authorExpanded ? "出现" : "没出现")
                    + " 控件=原生位置未动");
        }
        return expanded;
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

    private static void resolveIds(View v) {
        if (idsResolved) return;
        try {
            android.content.res.Resources res = v.getResources();
            String pkg = InstagramSpec.PKG;
            for (int i = 0; i < ID_ANCHORS.length; i++) {
                idAnchors[i] = res.getIdentifier(ID_ANCHORS[i], "id", pkg);
            }
            for (int i = 0; i < ID_CAPTION.length; i++) {
                idCaption[i] = res.getIdentifier(ID_CAPTION[i], "id", pkg);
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
