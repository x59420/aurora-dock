package com.hoverbar.app.apps.instagram;

import android.app.Activity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;

import com.hoverbar.app.Glass;
import com.hoverbar.app.Hooks;
import com.hoverbar.app.UnifiedDock;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Instagram Reels 滑动方向旁观 + 文案展开隐藏 Dock。
 *
 * <p>2026-12-26 用户决定 Reels 不需要去底色：视频拉底会变形，
 * 拉底、压底色层、收圆导航透明整套删除。视频保持原生尺寸和
 * 位置，进度条/作者/文案/右侧操作/回复栏等控件保持原生位置，
 * 模块不写视频面或控件的高度、边距、内边距、裁剪和
 * translationY。文案展开时 Dock 全藏、收起时恢复打开前状态。
 * Dock 收圆时机按山口 2026-12-26 定：进入 Reels 先展开，
 * 人在 Reels 里上滑才收圆，下滑或点圆展开；选中 Reels 格
 * 本身不收圆。方向信号由本类钩 Instagram 自己窗口的触摸
 * 只看不拦、事件原样交给宿主，越过阈值才交给 UnifiedDock
 * 的 Reels 方向入口；按下点落在 Dock 本体那一条带上不判定，
 * 横滑占优放弃判定，免得点格子、拖胶囊、横滑切格误收圆。
 * 其它 Instagram 界面不动。
 *
 * <p>文案触发：Reels 单页锚点 attach 后有界复查文案高度，
 * 布局变化和切到 Reels 格时再有界复查；帧数用完就停，
 * 不轮询。
 */
public final class InstagramReels {

    private InstagramReels() {}

    /** Reels 格下标（collapseTab=1）。 */
    private static final int REELS_TAB = 1;

    /** 每页锚点：任一出现就复查这一页文案。 */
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
    /** 单页子树的父层 id：锚点往上、父层是这些的那一层就是单页根。 */
    private static final String[] ID_PARENTS = {
            "clips_items_view",
            "clips_tab_view_pager",
            "clips_container",
            "clips_top_level_container",
    };

    private static boolean installed;
    private static boolean swipeArmed;
    private static boolean swipeCrossed;
    private static float swipeDownX;
    private static float swipeDownY;
    private static float swipeAnchorY;
    private static boolean idsResolved;
    private static final int[] idAnchors = new int[ID_ANCHORS.length];
    private static final int[] idCaption = new int[ID_CAPTION.length];
    private static final int[] idParents = new int[ID_PARENTS.length];

    private static volatile View barRef;
    private static volatile ViewGroup decorRef;
    private static volatile int selectedRef = -1;

    private static final class Page {
        int generation;
        boolean layoutHooked;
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
            Hooks.hook(Hooks.method(Activity.class, "dispatchTouchEvent",
                    MotionEvent.class)).intercept(chain -> {
                try {
                    Object self = chain.getThisObject();
                    Object[] args = chain.getArgs().toArray();
                    if (self instanceof Activity && args.length > 0
                            && args[0] instanceof MotionEvent) {
                        onTouch((Activity) self, (MotionEvent) args[0]);
                    }
                } catch (Throwable ignored) {}
                return chain.proceed(chain.getArgs().toArray());
            });
            Glass.logPublic("Instagram:Reels滑动方向旁观已挂上"
                    + "（进入展开，上滑收圆，下滑/点圆展开，只看不拦）");
        } catch (Throwable t) {
            Glass.warn("Instagram:Reels钩子没挂上 " + t);
        }
    }

    /**
     * Reels 触摸方向旁观：只看不拦。竖向位移越过 28dp（或两倍
     * 触摸阈值，取大者）才报一次方向；锚点随每次判定重置，
     * 同一手势反向滑过阈值立刻再判定。UnifiedDock 不受理
     * （不在 Reels、文案/弹层全藏、二级页）时这一手势停判。
     */
    private static void onTouch(Activity act, MotionEvent e) {
        if (!InstagramSpec.PKG.equals(act.getPackageName())) return;
        float density = act.getResources().getDisplayMetrics().density;
        float threshold = Math.max(28f * density,
                2f * ViewConfiguration.get(act).getScaledTouchSlop());
        int action = e.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            swipeDownX = e.getRawX();
            swipeDownY = e.getRawY();
            swipeAnchorY = swipeDownY;
            swipeCrossed = false;
            swipeArmed = !downOnDockBand(act, e.getRawY(), density);
        } else if (action == MotionEvent.ACTION_POINTER_DOWN
                || action == MotionEvent.ACTION_CANCEL) {
            swipeArmed = false;
        } else if (action == MotionEvent.ACTION_MOVE) {
            if (!swipeArmed) return;
            float dx = e.getRawX() - swipeDownX;
            float dy = e.getRawY() - swipeAnchorY;
            if (Math.abs(dx) > Math.abs(dy)
                    && Math.abs(dx) > ViewConfiguration.get(act)
                            .getScaledTouchSlop()) {
                swipeArmed = false;
                return;
            }
            if (dy < -threshold || dy > threshold) {
                boolean accepted = UnifiedDock.onTabSwipeDirectionExternal(
                        act, dy < 0, Math.round(dy));
                swipeCrossed = true;
                if (accepted) {
                    swipeAnchorY = e.getRawY();
                } else {
                    swipeArmed = false;
                }
            }
        } else if (action == MotionEvent.ACTION_UP) {
            // 快速甩动 MOVE 帧少、没跨阈值就抬手：按总位移兜底一次。
            if (swipeArmed && !swipeCrossed) {
                float dx = e.getRawX() - swipeDownX;
                float dy = e.getRawY() - swipeDownY;
                if (Math.abs(dy) > Math.abs(dx)
                        && (dy < -threshold || dy > threshold)) {
                    UnifiedDock.onTabSwipeDirectionExternal(
                            act, dy < 0, Math.round(dy));
                }
            }
            swipeArmed = false;
        }
    }

    /** 按下点在 Dock 本体那一条带上（点格子/拖胶囊）不算刷 Reels。 */
    private static boolean downOnDockBand(Activity act, float rawY,
            float density) {
        try {
            View decor = act.getWindow().getDecorView();
            int[] loc = new int[2];
            decor.getLocationOnScreen(loc);
            int decorBottom = loc[1] + decor.getHeight();
            if (decor.getHeight() <= 0) return false;
            return rawY >= decorBottom - 88f * density;
        } catch (Throwable t) {
            return false;
        }
    }

    /** 选中格变化：记下栏/decor；切到 Reels 格时复查各页文案展开状态。 */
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
        for (View anchor : new ArrayList<>(PAGES.keySet())) {
            if (anchor != null && anchor.isAttachedToWindow()) {
                schedule(anchor, 60);
            }
        }
        // 锚点 attach 钩子可能错过已挂着的页：从 decor 按 id 找一遍兜底。
        if (decor != null) {
            resolveIds(decor);
            decor.postOnAnimation(() -> findAnchors(decor, 90));
        }
    }

    /** Dock 拆除：解除文案展开隐藏并清文案记账。 */
    public static void restoreAll() {
        synchronized (PAGES) {
            for (Page p : PAGES.values()) if (p != null) p.generation++;
            PAGES.clear();
        }
        synchronized (CAPTION_EXPANDED) { CAPTION_EXPANDED.clear(); }
        CAPTION_BASE.clear();
        CAPTION_HOOKED.clear();
        swipeArmed = false;
        InstagramHidden.set(barRef, InstagramHidden.SOURCE_CAPTION, false);
    }

    private static void findAnchors(ViewGroup decor, int framesLeft) {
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
        if (found || framesLeft <= 1) return;
        decor.postOnAnimation(() -> findAnchors(decor, framesLeft - 1));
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
            done = apply(anchor);
        } catch (Throwable t) {
            Glass.warnOnce("ig-reels-caption-fail",
                    "Instagram:Reels文案处理失败 " + t);
            return;
        }
        if (done || framesLeft <= 1) return;
        anchor.postOnAnimation(() -> recheck(anchor, page, gen, framesLeft - 1));
    }

    /**
     * 一轮实测：只判文案展开，视频和控件不碰、停原生尺寸和位置。
     * 返回 true = 这一页已落定；
     * false = 单页根还没落定，下一帧再看（帧数有界）。
     */
    private static boolean apply(View anchor) {
        float density = anchor.getResources().getDisplayMetrics().density;
        View pageRoot = pageRootOf(anchor);
        if (pageRoot == null || pageRoot.getHeight() <= 0) return false;
        if (pageRoot instanceof ViewGroup) {
            checkCaptionExpanded(anchor, (ViewGroup) pageRoot, density);
        }
        return true;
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
                    + " 视频控件=原生尺寸位置未动");
        }
        return expanded;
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
            for (int i = 0; i < ID_PARENTS.length; i++) {
                idParents[i] = res.getIdentifier(ID_PARENTS[i], "id", pkg);
            }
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
