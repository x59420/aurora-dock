package com.aurora.dock.apps.youtube;

import android.app.Activity;
import android.graphics.Rect;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;



import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.WeakHashMap;

import static com.aurora.dock.apps.youtube.YoutubeChromeKit.*;
import com.aurora.dock.Glass;

/**
 * YouTube 的页面规则（0.2.0：从 LiquidTabHosts 拆出来的一家一份）。
 *
 * 只跟这一家的页面结构有关：底色留在哪一层、宿主把底栏高度当成什么占位、
 * 哪一页该把内容铺到屏底。玻璃怎么画、dock 长什么样、手势和点击转发都不在这里。
 * 改这家只动这个文件。
 */
public final class YoutubeChrome {

    private YoutubeChrome() {}

    // ------------------------------------------------------------------ ③ YouTube

    private static final class YtState {
        ViewGroup page;
        int baseMargin;
        int extension;
        long lastScan;
        final WeakHashMap<View, Integer> paddings = new WeakHashMap<View, Integer>();
    }

    private static final WeakHashMap<Activity, YtState> YT = new WeakHashMap<Activity, YtState>();

    /**
     * YouTube Shorts：Shorts 的根是 reel_watch_fragment_root，它上面还有一层
     * pane_fragment_container 把底栏高度当成 paddingBottom 留着。
     *
     * LiquidTab（YouTubeShortsLayout）两步：
     *  - 先把 pane_fragment_container 的下内边距（= 底栏高度）归零；
     *  - 再算「页面底边到内容区底边」的差，把 Shorts 根的下边距按这个差往下延（不超过内容区的四分之一），
     *    这样解码层的位置不动，只是底下那截占位被吃掉。
     */
    /**
     * YouTube —— 0.1.71（用户第 2 条）：**Shorts 页不再下沉**。
     *
     * 0.1.70 照 LiquidTab 的 YouTubeShortsLayout 把 Shorts 根的下边距往下延、
     * 把 pane_fragment_container 的 paddingBottom 归零，页面向下铺满 ——
     * 用户看到的就是「Shorts 界面整个往下沉」。现在这两条都不做：
     * Shorts 页保持原生布局一个像素不动，玻璃就浮在它上面。
     * （以前延过的先按原值还回去，避免热更新时旧值留在页面上。）
     */
    public static void apply(Activity act, ViewGroup bar, int origBarH) {
        YtState st = YT.get(act);
        if (st != null) restoreYt(st);
        youPagePad(act, bar);
    }

    // ------------------------------------------------------------------ 「你」页内容补偿
    //
    // 用户 2026-12-17（0.2.33 真机）：「我的界面会压到内容消失」。
    // 内容铺到屏底后（占位回收把页根下内边距归零），「你」页列表
    // 末项滚到底仍躺在 Dock 正后方，被玻璃压住看不见也点不到。
    // 同丝目口径：只给主滚动容器补 paddingBottom（末项停 Dock
    // 上方 4dp，滚动时条目照样从 Dock 后面过），不延伸、不抬控件、
    // 不动其它 tab（用户只点了「我的」界面）。离开「你」页还原原值。

    /** 已补偿的滚动容器 → 原 paddingBottom px。 */
    private static final WeakHashMap<View, Integer> YOU_PAD_ORIG =
            new WeakHashMap<View, Integer>();
    /** 已补偿的滚动容器 → 我们写下的 paddingBottom px（宿主改写则采纳）。 */
    private static final WeakHashMap<View, Integer> YOU_PAD_SET =
            new WeakHashMap<View, Integer>();
    /** 每 Activity 缓存的主滚动容器与上次扫描时刻（apply 每轮都来）。 */
    private static final WeakHashMap<Activity, View> YOU_LIST =
            new WeakHashMap<Activity, View>();
    private static final WeakHashMap<Activity, Long> YOU_SCAN_AT =
            new WeakHashMap<Activity, Long>();
    private static final WeakHashMap<Activity, Long> YOU_DIAG_AT =
            new WeakHashMap<Activity, Long>();

    private static void youPagePad(Activity act, ViewGroup bar) {
        try {
            int sel = selectedIndexOf(bar);
            boolean you = sel == 3;
            if (!you && sel < 0) you = youPageEvidence(act, bar);
            if (!you) {
                restoreYouPad();
                return;
            }
            View decor = bar.getRootView();
            if (!(decor instanceof ViewGroup) || decor.getHeight() <= 0) return;
            float d = act.getResources().getDisplayMetrics().density;
            int[] barLoc = new int[2];
            bar.getLocationInWindow(barLoc);
            int fallbackTop = barLoc[1] - (int) (28 * d);
            int dockTop = Glass.dockTop(act, decor, decor.getHeight(), d, fallbackTop);
            View list = YOU_LIST.get(act);
            if (list != null && (!list.isShown() || list.getHeight() <= 0)) {
                list = null;
                YOU_LIST.remove(act);
            }
            if (list == null) {
                long now = SystemClock.uptimeMillis();
                Long at = YOU_SCAN_AT.get(act);
                if (at != null && now - at < 800L) return;
                YOU_SCAN_AT.put(act, now);
                list = findYouList((ViewGroup) decor, bar, dockTop);
                if (list == null) {
                    Long diag = YOU_DIAG_AT.get(act);
                    if (diag == null || now - diag > 10000L) {
                        YOU_DIAG_AT.put(act, now);
                        Glass.log("Dock:YouTube我的页未认到主滚动容器 选中格=" + sel
                                + " dockTop=" + dockTop);
                    }
                    return;
                }
                YOU_LIST.put(act, list);
            }
            int[] loc = new int[2];
            list.getLocationInWindow(loc);
            int listBottom = loc[1] + list.getHeight();
            // 按屏底算不按列表底边算：占位回收把页根 margin/padding 归零后
            // 列表底边可能停在屏底上方，末项（页脚隐私行）滚到底仍压在
            // Dock 后面（用户 2026-12-18：隐私权限政策消失、只剩服务条款）。
            int need = Math.max(listBottom, decor.getHeight())
                    - (dockTop - (int) (4 * d));
            footerDiag(act, bar, dockTop);
            if (need <= 0) return;
            int cap = (int) (120 * d);
            if (need > cap) need = cap;
            Integer orig = YOU_PAD_ORIG.get(list);
            if (orig == null) {
                orig = list.getPaddingBottom();
                YOU_PAD_ORIG.put(list, orig);
            }
            int target = Math.max(orig, need);
            Integer set = YOU_PAD_SET.get(list);
            // 守卫登记（第7项）：补偿内边距目标登记，宿主写回在分发点
            // 改回；下面的「采纳新原值」在守卫下走不到（值恒为目标）。
            YoutubeLayoutGuard.ownPaddingBottom(list, orig.intValue(), target);
            // clipToPadding 每轮都关：只在改 padding 那轮关，宿主重绑刷回
            // true 后末项会被 padding 盒裁掉，页脚第二行凭空消失。
            if (list instanceof ViewGroup
                    && ((ViewGroup) list).getClipToPadding()) {
                ((ViewGroup) list).setClipToPadding(false);
            }
            if (list.getPaddingBottom() != target) {
                // 宿主自己改了 padding（不是我们写的值）：采纳为新原值，
                // 不拿旧账顶回去，只在不够时补到 target。
                if (set != null && list.getPaddingBottom() != set.intValue()
                        && list.getPaddingBottom() > orig) {
                    orig = list.getPaddingBottom();
                    YOU_PAD_ORIG.put(list, orig);
                    target = Math.max(orig, need);
                    YoutubeLayoutGuard.ownPaddingBottom(list, orig.intValue(), target);
                }
                list.setPadding(list.getPaddingLeft(), list.getPaddingTop(),
                        list.getPaddingRight(), target);
                if (list instanceof ViewGroup) {
                    ((ViewGroup) list).setClipToPadding(false);
                }
                YOU_PAD_SET.put(list, target);
                Glass.log("Dock:YouTube我的页内容补偿 容器="
                        + list.getClass().getSimpleName()
                        + " pad=" + orig + "→" + target
                        + " 底边=" + listBottom + " dockTop=" + dockTop);
            }
        } catch (Throwable ignored) {
        }
    }

    private static final WeakHashMap<Activity, Long> FOOTER_DIAG_AT =
            new WeakHashMap<Activity, Long>();

    /**
     * 「你」页页脚救援+诊断（用户 2026-12-18：底部隐私权限政策消失、
     * 只剩服务条款）。清扫闸门审计：maskBgOnly/maskOnce/navStrip 都认
     * onlyOwnBar，页脚行不该被压 alpha；若真被哪条路登记压掉，这里当场
     * 还原并打日志点名。没被压就打一行几何（10 秒节流），下轮日志能分清
     * 是 alpha 没了、被裁了、还是滚不到。
     */
    private static void footerDiag(Activity act, View bar, int dockTop) {
        try {
            long now = SystemClock.uptimeMillis();
            Long at = FOOTER_DIAG_AT.get(act);
            if (at != null && now - at < 10000L) return;
            View decor = bar.getRootView();
            if (!(decor instanceof ViewGroup)) return;
            FOOTER_DIAG_AT.put(act, now);
            StringBuilder sb = new StringBuilder();
            ArrayDeque<View> q = new ArrayDeque<View>();
            q.add(decor);
            int budget = 6000;
            int[] loc = new int[2];
            while (!q.isEmpty() && budget-- > 0) {
                View v = q.poll();
                if (v == null || v == bar || v.getVisibility() != View.VISIBLE) continue;
                CharSequence cd = v.getContentDescription();
                CharSequence tx = v instanceof TextView ? ((TextView) v).getText() : null;
                String t = tx != null ? tx.toString().trim()
                        : (cd != null ? cd.toString().trim() : null);
                if (t != null && (t.contains("隐私") || t.contains("Privacy")
                        || t.contains("服务条款") || t.contains("Terms"))) {
                    boolean rescued = false;
                    if (YoutubeSelfMask.masked(v)) {
                        YoutubeSelfMask.restore(v);
                        rescued = true;
                    }
                    v.getLocationInWindow(loc);
                    sb.append('[').append(t).append(' ')
                            .append(loc[1]).append('-').append(loc[1] + v.getHeight())
                            .append(" alpha=").append(v.getAlpha())
                            .append(rescued ? " 已救援" : "").append("] ");
                }
                if (v instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) v;
                    for (int i = 0; i < g.getChildCount(); i++) q.add(g.getChildAt(i));
                }
            }
            Glass.log("Dock:YouTube页脚 dockTop=" + dockTop + " "
                    + (sb.length() == 0 ? "未认到页脚行" : sb.toString().trim()));
        } catch (Throwable ignored) {
        }
    }

    private static void restoreYouPad() {
        if (YOU_PAD_ORIG.isEmpty()) return;
        try {
            for (View v : new ArrayList<View>(YOU_PAD_ORIG.keySet())) {
                Integer orig = YOU_PAD_ORIG.get(v);
                Integer set = YOU_PAD_SET.get(v);
                // 离开「你」页还原先注销守卫（第7项）。
                if (v != null) YoutubeLayoutGuard.release(v, YoutubeLayoutGuard.PADDING_BOTTOM);
                if (v != null && orig != null && set != null
                        && v.getPaddingBottom() == set.intValue()
                        && v.getPaddingBottom() != orig.intValue()) {
                    v.setPadding(v.getPaddingLeft(), v.getPaddingTop(),
                            v.getPaddingRight(), orig);
                }
            }
        } catch (Throwable ignored) {
        }
        YOU_PAD_ORIG.clear();
        YOU_PAD_SET.clear();
    }

    /**
     * 「你」页主滚动容器：整宽、够高、底边伸进 Dock 带的
     * RecyclerView / ScrollView 里面积最大的一块。页内横向货架
     * （历史记录那排）高度不够，进不了候选；底栏子树不扫。
     */
    private static View findYouList(ViewGroup decor, View bar, int dockTop) {
        int dw = decor.getWidth();
        int dh = decor.getHeight();
        View best = null;
        long bestArea = 0;
        ArrayDeque<View> q = new ArrayDeque<View>();
        q.add(decor);
        int budget = 6000;
        int[] loc = new int[2];
        while (!q.isEmpty() && budget-- > 0) {
            View v = q.poll();
            if (v == null || v == bar || v.getVisibility() != View.VISIBLE) continue;
            String cls = v.getClass().getName();
            if (cls.contains("IsoOverlay") || cls.contains("offlineglass")) continue;
            if (v != decor && (cls.contains("RecyclerView") || cls.contains("ScrollView"))) {
                int w = v.getWidth();
                int h = v.getHeight();
                if (w >= dw * 0.85f && h >= dh * 0.45f) {
                    v.getLocationInWindow(loc);
                    int bottom = loc[1] + h;
                    long area = (long) w * h;
                    if (bottom > dockTop && loc[1] < dh * 0.5f && area > bestArea) {
                        best = v;
                        bestArea = area;
                    }
                }
            }
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) q.add(g.getChildAt(i));
            }
        }
        return best;
    }

    /**
     * 选中格读不出时的「你」页证据：历史记录 / 播放列表 / 稍后观看 /
     * 你的视频 / 下载内容 五个分区标题凑齐两个（推入页只有一个标题，
     * 首页/Shorts 没有这组分区），且没有左上返回。
     */
    private static boolean youPageEvidence(Activity act, View bar) {
        try {
            View decor = bar.getRootView();
            if (!(decor instanceof ViewGroup)) return false;
            int dh = decor.getHeight();
            if (dh <= 0) return false;
            java.util.HashSet<String> hits = new java.util.HashSet<String>();
            ArrayDeque<View> q = new ArrayDeque<View>();
            q.add(decor);
            int budget = 6000;
            int[] loc = new int[2];
            while (!q.isEmpty() && budget-- > 0) {
                View v = q.poll();
                if (v == null || v == bar || v.getVisibility() != View.VISIBLE) continue;
                CharSequence cd = v.getContentDescription();
                CharSequence tx = v instanceof TextView ? ((TextView) v).getText() : null;
                String s = cd != null ? cd.toString().trim()
                        : (tx != null ? tx.toString().trim() : null);
                if (s != null && (s.equals("历史记录") || s.equals("播放列表")
                        || s.equals("稍后观看") || s.equals("你的视频")
                        || s.equals("下载内容") || s.equals("媒体库")
                        || s.equals("History") || s.equals("Library")
                        || s.equals("Playlists") || s.equals("Watch later")
                        || s.equals("Your videos") || s.equals("Downloads"))) {
                    v.getLocationInWindow(loc);
                    if (loc[1] < dh * 0.85f) hits.add(s);
                    if (hits.size() >= 2) return true;
                }
                if (v instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) v;
                    for (int i = 0; i < g.getChildCount(); i++) q.add(g.getChildAt(i));
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static void restoreYt(YtState st) {
        try {
            for (View v : st.paddings.keySet()) {
                Integer p = st.paddings.get(v);
                if (v != null) YoutubeLayoutGuard.release(v, YoutubeLayoutGuard.PADDING_BOTTOM);
                if (v != null && p != null && v.getPaddingBottom() != p) {
                    v.setPadding(v.getPaddingLeft(), v.getPaddingTop(), v.getPaddingRight(), p);
                }
            }
            st.paddings.clear();
            View page = st.page;
            if (page != null) {
                YoutubeLayoutGuard.release(page, YoutubeLayoutGuard.BOTTOM_MARGIN);
                ViewGroup.LayoutParams lp = page.getLayoutParams();
                if (lp instanceof ViewGroup.MarginLayoutParams) {
                    ViewGroup.MarginLayoutParams m = (ViewGroup.MarginLayoutParams) lp;
                    if (m.bottomMargin != st.baseMargin) {
                        m.bottomMargin = st.baseMargin;
                        page.setLayoutParams(m);
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        st.page = null;
        st.extension = 0;
    }


    // ------------------------------------------------------------------ 评论弹层与保留判据（0.2.5 从 GlassDockController 搬入）

    private static final class SheetState {
        boolean held;
        long holdUntil;
        long scanAt;
        long diagAt;
    }

    private static final WeakHashMap<Activity, SheetState> SHEETS = new WeakHashMap<Activity, SheetState>();

    private static final ThreadLocal<int[]> LOC_A = new ThreadLocal<int[]>() {
        @Override protected int[] initialValue() { return new int[2]; }
    };
    private static final ThreadLocal<int[]> LOC_B = new ThreadLocal<int[]>() {
        @Override protected int[] initialValue() { return new int[2]; }
    };

    /**
     * YouTube 的评论区 / 底部弹层是不是开在最上面（0.1.71）。
     *
     * 认法按结构，不认某一个固定类名：
     *   · 资源名里带 engagement_panel / bottom_sheet（YouTube 的评论区就是 engagement_panel），
     *     或者类名里带 BottomSheet；
     *   · 可见、够宽（≥85% 屏宽）、够高（≥15% 屏高）、底边压在屏幕下部。
     *
     * 这三条同时成立时，屏幕上最下面那一块就是它 —— Dock 绝不能浮在它上面。
     */
    public static boolean sheetOpen(Activity act, View decor, View bar,
                                  View shield, View layerView) {
        if (!(decor instanceof ViewGroup)) return false;
        SheetState st = act == null ? null : SHEETS.get(act);
        if (st == null && act != null) {
            st = new SheetState();
            SHEETS.put(act, st);
        }
        try {
            int sw = decor.getWidth();
            int sh = decor.getHeight();
            if (sw <= 0 || sh <= 0) return false;
            // 扫一次不便宜（YouTube 是 Litho，树很大）：200ms 一轮 + 认到之后粘 1.5 秒。
            long now = SystemClock.uptimeMillis();
            if (st != null) {
                if (st.holdUntil > now) return true;
                if (now - st.scanAt < 200L) return st.held;
                st.scanAt = now;
            }
            // DFS 深扫：Litho 树很宽，BFS 6000 步经常还没走到主页头部就耗尽；
            // 深优先先钻内容区，预算放到 20000。底栏子树跳过（里面没有订阅）。
            ArrayDeque<View> q = new ArrayDeque<View>();
            q.add(decor);
            int budget = 20000;
            int scanned = 0;
            boolean backTopLeft = false;
            boolean subscribe = false;
            boolean pushedTitle = false;
            while (!q.isEmpty() && budget-- > 0) {
                View v = q.poll();
                if (v == null || v.getVisibility() != View.VISIBLE) continue;
                if (v == shield || v == bar) continue;
                if (layerView != null && v == layerView) continue;
                scanned++;
                String idName = "";
                try {
                    if (v.getId() != View.NO_ID) {
                        idName = v.getResources().getResourceEntryName(v.getId());
                    }
                } catch (Throwable ignored) {
                }
                // 他人主页：左上返回 + 上半屏「订阅」按钮。contentPageSwapped
                // 几何指纹认不到时（页高不足 86%/基线含同类层）靠这条收 Dock；
                // Shorts 只有订阅 pill 没有左上返回，不误收。
                // 订阅证据不能只认 TextView：YouTube 是 Litho 自绘，按钮文字
                // 不在 TextView 里（0.2.32 真机两张他人主页截图都没收，日志无
                // 命中行），无障碍描述才是 Litho 组件对外暴露的文字，两个都认。
                // 已订阅状态同理（按钮变「已订阅」仍是他人主页）。
                // 信息流卡片在滚动列表里：视频标题含「搜索/通知/历史记录」、
                // 频道行带「订阅」都会凑齐推入页证据误收 Dock（用户
                // 2026-12-18：Dock 有时候会消失）。推入页的返回/标题/订阅
                // 在列表外，列表内的证据一律不算。
                if (insideScrollingList(v)) {
                    if (v instanceof ViewGroup) {
                        ViewGroup g = (ViewGroup) v;
                        for (int i = g.getChildCount() - 1; i >= 0; i--) q.addFirst(g.getChildAt(i));
                    }
                    continue;
                }
                try {
                    CharSequence cd = v.getContentDescription();
                    CharSequence tx = v instanceof TextView ? ((TextView) v).getText() : null;
                    Rect vr = (cd != null || tx != null) ? rectIn(v, decor) : null;
                    if (cd != null && vr.left < sw * 0.2f && vr.top < sh * 0.15f
                            && (cd.toString().contains("返回") || cd.toString().contains("Back")
                            || cd.toString().contains("Navigate up"))) backTopLeft = true;
                    if (vr != null && vr.top < sh * 0.5f && vr.bottom > 0
                            && (isSubscribeLabel(cd) || isSubscribeLabel(tx))) subscribe = true;
                    // 搜索页 / 通知页同样是推入页：左上返回 + 顶部搜索框或
                    // 「通知」标题。首页顶栏也有搜索/通知图标，但没有左上返回，
                    // 两条凑齐才收，不误收首页（0.2.32 真机点搜索/通知没收）。
                    if (vr != null && vr.top < sh * 0.2f && vr.bottom > 0
                            && (isPushedTitle(cd) || isPushedTitle(tx))) pushedTitle = true;
                    if (backTopLeft && (subscribe || pushedTitle)) {
                        if (st != null) { st.held = true; st.holdUntil = now + 1500L; }
                        Glass.log("Dock:YouTube 推入页（返回+" + (subscribe ? "订阅" : "搜索/通知") + "），收 Dock");
                        return true;
                    }
                } catch (Throwable ignored) {
                }
                String cls = v.getClass().getSimpleName();
                boolean looksSheet = (idName != null
                        && (idName.contains("engagement_panel") || idName.contains("bottom_sheet")))
                        || (cls != null && cls.contains("BottomSheet"));
                if (looksSheet) {
                    Rect r = rectIn(v, decor);
                    if (r.width() >= sw * 0.85f && r.height() >= sh * 0.15f
                            && r.bottom >= sh * 0.90f && r.top > sh * 0.10f) {
                        if (st != null) {
                            st.held = true;
                            st.holdUntil = now + 1500L;
                        }
                        return true;
                    }
                }
                if (v instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) v;
                    for (int i = g.getChildCount() - 1; i >= 0; i--) q.addFirst(g.getChildAt(i));
                }
            }
            // 只凑到一半证据时留一行诊断（5 秒节流）：下一轮日志能直接看出
            // 是返回没认到还是订阅没认到，不再靠猜。
            if ((backTopLeft ^ (subscribe || pushedTitle)) && st != null && now - st.diagAt > 5000L) {
                st.diagAt = now;
                Glass.log("Dock:YouTube 推入页判据半命中 返回=" + backTopLeft
                        + " 订阅=" + subscribe + " 搜索通知=" + pushedTitle + " 扫=" + scanned);
            }
        } catch (Throwable ignored) {
        }
        if (st != null) st.held = false;
        return false;
    }

    private static boolean insideScrollingList(View v) {
        View cur = v;
        int guard = 0;
        while (cur != null && guard++ < 12) {
            String cn = cur.getClass().getName().toLowerCase(java.util.Locale.ROOT);
            if (cn.contains("recyclerview") || cn.contains("listview")
                    || cn.contains("gridview") || cn.contains("scrollview")
                    || cn.contains("nestedscroll")) return true;
            android.view.ViewParent par = cur.getParent();
            cur = par instanceof View ? (View) par : null;
        }
        return false;
    }

    private static boolean isSubscribeLabel(CharSequence t) {
        if (t == null) return false;
        String s = t.toString().trim();
        return "订阅".equals(s) || "已订阅".equals(s)
                || "Subscribe".equals(s) || "Subscribed".equals(s)
                || s.startsWith("订阅") && s.length() <= 8;
    }

    private static boolean isPushedTitle(CharSequence t) {
        if (t == null) return false;
        String s = t.toString().trim();
        return "通知".equals(s) || "Notifications".equals(s)
                || "搜索".equals(s) || "Search".equals(s)
                || s.startsWith("搜索 YouTube") || s.startsWith("Search YouTube")
                // 「你」页点进去的推入页（0.2.32 真机历史记录/媒体库没收）
                || "历史记录".equals(s) || "History".equals(s)
                || "媒体库".equals(s) || "Library".equals(s)
                || "播放列表".equals(s) || "Playlists".equals(s)
                || "稍后观看".equals(s) || "Watch later".equals(s)
                || "下载内容".equals(s) || "Downloads".equals(s)
                || "你的视频".equals(s) || "Your videos".equals(s)
                // Shorts 点音频进的音频页（0.2.32 真机没收）
                || "音频".equals(s) || "Audio".equals(s)
                || "原创音频".equals(s) || "Original audio".equals(s)
                || "使用此音频".equals(s) || "Use this sound".equals(s);
    }

    public static Boolean retainWhenNativeHidden(View decor, View bar) {
        if (decor == null) return null;
        try {
            View shorts = findByEntryName(decor, "reel_watch_fragment_root");
            if (shorts != null && shorts.isShown() && shorts.getHeight() > 0) return Boolean.TRUE;

            int sel = selectedIndexOf(bar);
            if (sel != 0) return null;
            View watch = findByEntryName(decor,
                    "next_gen_watch_layout_no_player_fragment_container");
            if (watch == null || !watch.isShown()) return Boolean.TRUE;
            return null;
        } catch (Throwable t) {
            return null;
        }
    }

    /**
     * YouTube 当前选中格（4 格：首页/Shorts/＋/你，认不出来返回 -1）。
     * 不能只收集 isSelected 的 View 再排序取位次：正常只有一个选中格，
     * 位次恒为 0，retain 的 sel != 0 门票永远放行（与淘宝/拼多多/平台层
     * 刚修的同病）。改按选中 View 中心在底栏宽度里的位置算格号。
     */
    private static int selectedIndexOf(View bar) {
        final int count = 4;
        if (bar == null || bar.getWidth() <= 0) return -1;
        try {
            final ArrayList<View> hits = new ArrayList<View>();
            collectSelectedViews(bar, hits, 0);
            if (hits.isEmpty()) return -1;
            int[] barLoc = new int[2];
            bar.getLocationInWindow(barLoc);
            final ArrayList<Integer> centers = new ArrayList<Integer>();
            for (int i = 0; i < hits.size(); i++) {
                View v = hits.get(i);
                if (v == bar || v.getWidth() > bar.getWidth() * 2 / count) continue;
                int[] loc = new int[2];
                v.getLocationInWindow(loc);
                centers.add(loc[0] + v.getWidth() / 2);
            }
            if (centers.isEmpty()) return -1;
            java.util.Collections.sort(centers);
            int center = centers.get(centers.size() / 2);
            int idx = (center - barLoc[0]) * count / bar.getWidth();
            if (idx < 0) idx = 0;
            if (idx > count - 1) idx = count - 1;
            return idx;
        } catch (Throwable ignored) {
        }
        return -1;
    }

    private static void collectSelectedViews(View v, ArrayList<View> out, int depth) {
        if (v == null || depth > 4) return;
        if (v.isSelected() && v.getWidth() > 0) out.add(v);
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                collectSelectedViews(g.getChildAt(i), out, depth + 1);
            }
        }
    }

    private static Rect rectIn(View v, View root) {
        int[] vl = LOC_A.get();
        int[] rl = LOC_B.get();
        try {
            v.getLocationInWindow(vl);
            root.getLocationInWindow(rl);
        } catch (Throwable ignored) {
        }
        return new Rect(vl[0] - rl[0], vl[1] - rl[1],
                vl[0] - rl[0] + v.getWidth(), vl[1] - rl[1] + v.getHeight());
    }

    /** 按资源 entry 名找视图（YouTube 那几个 id 是稳定的资源名）。 */
    private static View findByEntryName(View root, String entry) {
        if (!(root instanceof ViewGroup)) return null;
        ArrayList<View> stack = new ArrayList<View>();
        stack.add(root);
        int visited = 0;
        while (!stack.isEmpty() && visited++ < 2000) {
            View v = stack.remove(stack.size() - 1);
            if (v == null) continue;
            if (v.getId() != View.NO_ID) {
                try {
                    if (entry.equals(v.getResources().getResourceEntryName(v.getId()))) return v;
                } catch (Throwable ignored) {
                }
            }
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) stack.add(g.getChildAt(i));
            }
        }
        return null;
    }
}
