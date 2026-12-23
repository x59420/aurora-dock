package com.hoverbar.app.apps.youtube;

import android.app.Activity;
import android.graphics.Rect;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;



import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.WeakHashMap;

import static com.hoverbar.app.apps.youtube.YoutubeChromeKit.*;
import com.hoverbar.app.Glass;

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
            // 首页进直播（2026-12-22 用户）：选中格还停在首页，下面这套
            // 「主 tab 列表 padding 补偿」会把直播聊天列表当首页信息流，
            // 给它补一个 Dock 高的 paddingBottom —— 弹幕/聊天层整层被
            // 抬高、底部空出一截，键盘弹起时更明显。直播页一律不补，
            // 以前补过的当场还原，聊天层回原生位置。
            if (liveWatchOpen(act, bar.getRootView())) {
                restoreYouPad();
                return;
            }
            int sel = selectedIndexOf(bar);
            // 2026-12-19 用户：还是会压到那个文字。补偿只做「你」页不够：
            // 首页/订阅信息流末项文字同样滚到 Dock 后面。非视频主 tab
            // （首页0/订阅2/你3，Shorts1 保留原生不动）全补偿。
            boolean main = sel == 0 || sel == 2 || sel == 3;
            if (!main && sel < 0) main = youPageEvidence(act, bar);
            if (!main) {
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
            if (list != null && (!list.isShown() || list.getHeight() <= 0
                    || list.getWidth() < decor.getWidth() * 0.7f)) {
                // 切 tab 后缓存的旧列表可能还 shown 却已不是当前页主列表，
                // 几何不对就作废重扫，不拿旧账 pad 错层。
                Integer o = YOU_PAD_ORIG.get(list);
                if (o != null && list.getPaddingBottom() != o.intValue()) {
                    YoutubeLayoutGuard.release(list, YoutubeLayoutGuard.PADDING_BOTTOM);
                    list.setPadding(list.getPaddingLeft(), list.getPaddingTop(),
                            list.getPaddingRight(), o.intValue());
                }
                YOU_PAD_ORIG.remove(list);
                YOU_PAD_SET.remove(list);
                list = null;
                YOU_LIST.remove(act);
            }
            if (list == null) {
                long now = SystemClock.uptimeMillis();
                Long at = YOU_SCAN_AT.get(act);
                if (at != null && now - at < 300L) return;
                YOU_SCAN_AT.put(act, now);
                list = findYouList((ViewGroup) decor, bar, dockTop);
                if (list == null) {
                    footerDiag(act, bar, dockTop);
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
            // 列表底边可能伸到屏外（日志 20:27 底边=3268>屏高2772，
            // 按它算 need 冲到 cap、pad 被顶到 520，宿主每轮又写回
            // 247，补偿来回跳、页脚跟着没）。只按可见底边算。
            int need = Math.min(listBottom, decor.getHeight())
                    - (dockTop - (int) (4 * d));
            footerDiag(act, bar, dockTop);
            // 页脚回原生位置不抬高（用户 2026-12-19 23:26：服务条款
            // 被抬高、隐私权政策消失）：整行 translationY 抬升整套撤掉，
            // 只靠列表 padding 补偿让末项滚到底停 Dock 上方，两排都在
            // 原生相对位置、不消失。旧抬升先还原。
            restoreFooterLift();
            if (need <= 0) return;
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

    /** 页脚行原 translationY 与已施加的抬升量（负值）。 */
    private static final WeakHashMap<View, Float> FOOTER_TRANS_ORIG =
            new WeakHashMap<View, Float>();
    private static final WeakHashMap<View, Float> FOOTER_TRANS_SET =
            new WeakHashMap<View, Float>();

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
            if (at != null && now - at < 5000L) return;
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
                    // 被压的常是链接外层容器（中间＋几何清扫误认
                    // ComponentHost，2026-12-20 隐私权政策消失），
                    // 文字层自己 alpha=1.0 诊断看着正常。祖先链上
                    // 登记过的 alpha 遮罩一并还原，两行都露出来。
                    android.view.ViewParent fp = v.getParent();
                    int fguard = 0;
                    while (fp instanceof View && fguard++ < 8) {
                        View fv = (View) fp;
                        if (fv == bar) break;
                        if (YoutubeSelfMask.masked(fv)) {
                            YoutubeSelfMask.restore(fv);
                            rescued = true;
                        }
                        fp = fv.getParent();
                    }
                    v.getLocationInWindow(loc);
                    int textBottom = loc[1] + v.getHeight();
                    sb.append('[').append(t).append(' ')
                            .append(loc[0]).append('-').append(loc[0] + v.getWidth())
                            .append(',').append(loc[1]).append('-').append(textBottom)
                            .append(" alpha=").append(v.getAlpha())
                            .append(textBottom > dockTop ? " 被Dock压" : " Dock上方")
                            .append(rescued ? " 已救援" : "").append("] ");
                }
                if (v instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) v;
                    for (int i = 0; i < g.getChildCount(); i++) q.add(g.getChildAt(i));
                }
            }
            Glass.log("Dock:YouTube页脚 dockTop=" + dockTop + " "
                    + (sb.length() == 0 ? "未认到页脚行" : sb.toString().trim()));
            if (sb.length() > 0) {
                com.hoverbar.app.Evidence.ok("抬高", 0L, "hook:raise",
                        "YouTube 页脚 dockTop=" + dockTop + " " + sb.toString().trim());
            }
        } catch (Throwable ignored) {
        }
    }

    private static void restoreFooterLift() {
        try {
            for (View v : new ArrayList<View>(FOOTER_TRANS_ORIG.keySet())) {
                if (v != null) v.setTranslationY(FOOTER_TRANS_ORIG.get(v));
            }
        } catch (Throwable ignored) {
        }
        FOOTER_TRANS_ORIG.clear();
        FOOTER_TRANS_SET.clear();
    }

    private static void restoreYouPad() {
        restoreFooterLift();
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
        boolean bestRecycler = false;
        ArrayDeque<View> q = new ArrayDeque<View>();
        q.add(decor);
        // DFS 深搜：Litho 树宽，BFS 6000 步常耗在上层兄弟节点，
        // 主 RecyclerView 还没走到就放弃（页脚补偿整轮不生效）。
        int budget = 20000;
        int[] loc = new int[2];
        while (!q.isEmpty() && budget-- > 0) {
            View v = q.poll();
            if (v == null || v == bar || v.getVisibility() != View.VISIBLE) continue;
            String cls = v.getClass().getName();
            if (cls.contains("IsoOverlay")) continue;
            boolean recycler = cls.contains("RecyclerView");
            if (v != decor && (recycler || cls.contains("ScrollView"))) {
                int w = v.getWidth();
                int h = v.getHeight();
                if (w >= dw * 0.8f && h >= dh * 0.35f) {
                    v.getLocationInWindow(loc);
                    int bottom = loc[1] + h;
                    long area = (long) w * h;
                    // Recycler 优先于外层 ScrollView：pad 写在真正滚动
                    // 的那层才延长滚动行程，写外层会被内层吃掉。
                    boolean better = best == null
                            || (recycler && !bestRecycler)
                            || (recycler == bestRecycler && area > bestArea);
                    if (bottom >= dockTop && loc[1] < dh * 0.65f && better) {
                        best = v;
                        bestArea = area;
                        bestRecycler = recycler;
                    }
                }
            }
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = g.getChildCount() - 1; i >= 0; i--) q.addFirst(g.getChildAt(i));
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
                    if (s.contains("隐私") || s.contains("Privacy")
                            || s.contains("服务条款") || s.contains("Terms")) {
                        hits.add("页脚");
                        hits.add("页脚2");
                    }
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
        /** 锁存的弹层 View（评论/更多菜单那一层）：验活代替复扫，防判据翻转。 */
        java.lang.ref.WeakReference<View> latched;
        String latchName = "";
        /** 锁存层是否要求收 Dock：评论 engagement_panel=true，⋮ 菜单=false。 */
        boolean latchHides;
        /** 锁存层验活失败的连续轮数 / 首次失败时刻（迟滞放行用）。 */
        int latchMiss;
        long latchMissSince;
        /** 评论层锁存时刻 / 开着期间见过的最小 top（关闭动画判据用）。 */
        long latchSince;
        int latchMinTop = Integer.MAX_VALUE;
        /** 正在关闭动画里的评论层：900ms 内不许复扫重新锁存把 Dock 再收掉。 */
        java.lang.ref.WeakReference<View> closingView;
        long closingUntil;
        /** 搜索/推入页证据命中中 + 最近一次命中时刻（返回释放判据用）。 */
        boolean searchHeld;
        long searchLastHitAt;
        String searchName = "";
        /** 锁存的搜索输入框层：验活代替复扫证据，防搜索页判据翻转闪回首页画面。 */
        java.lang.ref.WeakReference<View> searchView;
        /** 频道主页命中（要有 Dock 不收）：供控制器清首页显隐/Shorts 收起状态。 */
        boolean channelHeld;
        long channelLastHitAt;
        /** 上一轮结论 + 翻转诊断节流。 */
        boolean lastResult;
        long flipDiagAt;
    }

    private static final WeakHashMap<Activity, SheetState> SHEETS = new WeakHashMap<Activity, SheetState>();

    private static final ThreadLocal<int[]> LOC_A = new ThreadLocal<int[]>() {
        @Override protected int[] initialValue() { return new int[2]; }
    };
    private static final ThreadLocal<int[]> LOC_B = new ThreadLocal<int[]>() {
        @Override protected int[] initialValue() { return new int[2]; }
    };

    /** 频道主页当前开着（sheetOpen 最近一轮扫到强证据，1.5 秒内有效）。 */
    public static boolean channelPageOpen(Activity act) {
        if (act == null) return false;
        SheetState st = SHEETS.get(act);
        return st != null && st.channelHeld
                && SystemClock.uptimeMillis() - st.channelLastHitAt < 1500L;
    }

    private static final WeakHashMap<Activity, Long> SHORTS_AT =
            new WeakHashMap<Activity, Long>();
    private static final WeakHashMap<Activity, Boolean> SHORTS_ON =
            new WeakHashMap<Activity, Boolean>();

    /**
     * Shorts 播放器页开着（不看选中格）：首页信息流点 Shorts 进去时
     * 选中格还停在首页，只认格号永远判不在视频格、Dock 不收起
     * （用户 2026-12-19 23:21）。认 reel_watch_fragment_root 整屏
     * 在屏，250ms 缓存防每拍深扫。
     */
    public static boolean shortsPlayerOpen(Activity act, View decor) {
        if (act == null || decor == null) return false;
        long now = SystemClock.uptimeMillis();
        Long at = SHORTS_AT.get(act);
        if (at != null && now - at < 250L) {
            Boolean on = SHORTS_ON.get(act);
            return on != null && on.booleanValue();
        }
        boolean on = false;
        try {
            View shorts = findByEntryName(decor, "reel_watch_fragment_root");
            on = shorts != null && shorts.isShown()
                    && shorts.getHeight() >= decor.getHeight() * 0.6f
                    && shorts.getWidth() >= decor.getWidth() * 0.8f;
        } catch (Throwable ignored) {
        }
        SHORTS_AT.put(act, now);
        SHORTS_ON.put(act, on);
        return on;
    }

    private static final WeakHashMap<Activity, Long> LIVE_AT =
            new WeakHashMap<Activity, Long>();
    private static final WeakHashMap<Activity, Boolean> LIVE_ON =
            new WeakHashMap<Activity, Boolean>();
    private static final WeakHashMap<Activity, String> LIVE_WHY =
            new WeakHashMap<Activity, String>();

    /** 最近一次直播判定的证据（诊断日志用，认不到为空）。 */
    public static String liveEvidence(Activity act) {
        String s = act == null ? null : LIVE_WHY.get(act);
        return s == null ? "" : s;
    }

    /**
     * 首页点进直播间开着（2026-12-22 用户：进直播 Dock 收成圆不盖
     * 聊天框、弹幕层不抬高含键盘、画面不分层）。
     *
     * 以前直播没有任何专属判据：选中格还停在首页，retain 把它当首页
     * 留整条 Dock 盖住底部聊天输入框；「主 tab 列表 padding 补偿」
     * 把直播聊天列表当信息流补 Dock 高的内边距，弹幕/聊天层整层
     * 被抬高；占位回收/扫带也照常动直播页布局，画面和聊天层分层。
     *
     * 判据只认直播聊天自己的语义证据，不按几何猜（整宽贴底的层
     * 评论框/页脚都长这样）：
     *   · 资源 entry 名带 live_chat / livechat 的可见层；
     *   · 聊天输入框 hint「说点什么 / Say something」；
     *   · 文案/contentDescription 正好是「直播聊天 / Live chat」。
     * 首页信息流、普通视频评论区（hint 是「添加评论」）都没有这三样，
     * 不会误认。250ms 缓存防每拍深扫（同 Shorts 判据节拍）；
     * 证据变化打一行日志，下份日志能直接看出认到的是哪一条、
     * 还是三条全没认到（那就该补判据而不是调几何）。
     */
    public static boolean liveWatchOpen(Activity act, View decor) {
        if (act == null || !(decor instanceof ViewGroup)) return false;
        long now = SystemClock.uptimeMillis();
        Long at = LIVE_AT.get(act);
        if (at != null && now - at < 250L) {
            Boolean on = LIVE_ON.get(act);
            return on != null && on.booleanValue();
        }
        String why = "";
        try {
            ArrayDeque<View> q = new ArrayDeque<View>();
            q.add(decor);
            int budget = 20000;
            while (!q.isEmpty() && budget-- > 0 && why.length() == 0) {
                View v = q.poll();
                if (v == null || v.getVisibility() != View.VISIBLE) continue;
                String cls = v.getClass().getSimpleName();
                if (cls != null && cls.contains("IsoOverlay")) continue;
                if (v.isShown() && v.getWidth() > 0 && v.getHeight() > 0) {
                    try {
                        if (v.getId() != View.NO_ID) {
                            String idName = v.getResources()
                                    .getResourceEntryName(v.getId());
                            if (idName != null) {
                                String low = idName.toLowerCase(
                                        java.util.Locale.ROOT);
                                if (low.contains("live_chat")
                                        || low.contains("livechat")) {
                                    why = "资源名=" + idName;
                                }
                            }
                        }
                    } catch (Throwable ignored) {
                    }
                    if (why.length() == 0
                            && v instanceof android.widget.EditText) {
                        CharSequence hint =
                                ((android.widget.EditText) v).getHint();
                        String hs = hint == null ? "" : hint.toString().trim();
                        if (hs.startsWith("说点什么")
                                || hs.startsWith("Say something")) {
                            why = "聊天输入hint=" + hs;
                        }
                    }
                    if (why.length() == 0) {
                        CharSequence cd = v.getContentDescription();
                        CharSequence tx = v instanceof TextView
                                ? ((TextView) v).getText() : null;
                        String s = tx != null ? tx.toString().trim()
                                : (cd != null ? cd.toString().trim() : "");
                        if ("直播聊天".equals(s) || "直播聊天室".equals(s)
                                || "Live chat".equals(s)) {
                            why = "文案=" + s;
                        }
                    }
                }
                if (v instanceof ViewGroup) {
                    // 不钻滚动列表子树：直播聊天头/输入框不在列表里，
                    // 首页信息流整棵钻一遍每 250ms 一次纯烧主线程；
                    // 列表里某条视频标题带「直播聊天」也不该误认。
                    String cn = v.getClass().getName();
                    if (cn.contains("RecyclerView") || cn.contains("ListView")) {
                        continue;
                    }
                    ViewGroup g = (ViewGroup) v;
                    for (int i = g.getChildCount() - 1; i >= 0; i--) {
                        q.addFirst(g.getChildAt(i));
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        boolean on = why.length() > 0;
        Boolean prev = LIVE_ON.get(act);
        if (prev == null || prev.booleanValue() != on) {
            Glass.log("Dock:YouTube 直播页" + (on
                    ? "认到（" + why + "），Dock 收成圆、聊天层保留原生"
                    : "已离开/未认到，恢复正常显隐"));
        }
        LIVE_AT.put(act, now);
        LIVE_ON.put(act, on);
        LIVE_WHY.put(act, why);
        return on;
    }

    /**
     * YouTube 是不是处在「Dock 该收」的页面/弹层上（0.1.71）。
     *
     * 认法按结构，不认某一个固定类名：
     *   · 评论区 engagement_panel（可见、够宽够高、底边压在屏幕下部）→ 收；
     *   · 搜索页 / 推入页（左上返回 + 顶部搜索框/标题，或顶部宽输入框）→ 收；
     *     频道主页不收（用户 2026-12-19 23:25 最终定：别人主页要有
     *     Dock，推翻 0.2.52 的收起；只记账供清状态）；
     *   · ⋮ 更多菜单这类 bottom_sheet / BottomSheet → 不收（用户
     *     2026-12-19：「不用消失，修抖动」），只锁存那一层防判据翻转，
     *     菜单期 Dock 稳定显示；锁存期间不复扫，关菜单验活失败才释放。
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
                // 锁存验活（首页点 ⋮ 更多菜单 Dock 抖动，用户 2026-12-19）：
                // 以前命中只粘 1.5 秒，之后复扫——DFS 先钻信息流、菜单层
                // 在树尾，Litho 大树预算耗尽就误判「菜单关了」放 Dock 出来，
                // 下一轮扫到又收，来回翻。锁存那一层还挂着/可见/有尺寸就
                // 一直按开着处理，不复扫；只验容器本身，不验内容（菜单内
                // 滚动回收子节点不算关）。关菜单容器必 GONE/离树，连续
                // 验活失败满 300ms 才放行（迟滞挡关闭动画中间的假阴性）。
                View lv = st.latched == null ? null : st.latched.get();
                if (lv != null) {
                    boolean alive = lv.getVisibility() == View.VISIBLE
                            && lv.isShown() && lv.getWidth() > 0 && lv.getHeight() > 0
                            && lv.getParent() != null;
                    if (alive) {
                        // 评论返回慢一拍+跳一下（用户 2026-12-19，首页/Shorts
                        // 评论都中）：以前要等关闭动画播完、容器 GONE/离树，
                        // 再验活失败 3 轮（200ms 轮询≈600ms）才放 Dock，
                        // 原生底栏早回来了，Dock 最后一下 pop 出来就是跳。
                        // 评论层已经在往下滑出（top 比开着时最小 top 大
                        // 40% 屏高）或淡出，就是关闭中：当轮放 Dock，
                        // 并把这一层记成关闭中 900ms，复扫不许重新锁存
                        // 把刚放出来的 Dock 再收掉（放→收→放也是跳）。
                        if (st.latchHides) {
                            Rect lr = rectIn(lv, decor);
                            if (lr.top < st.latchMinTop) st.latchMinTop = lr.top;
                            boolean slidingOut = st.latchMinTop != Integer.MAX_VALUE
                                    && lr.top > st.latchMinTop + sh * 0.40f
                                    && lr.top > sh * 0.55f;
                            boolean fadingOut = now - st.latchSince > 600L
                                    && lv.getAlpha() < 0.35f;
                            if (slidingOut || fadingOut) {
                                Glass.log("Dock:YouTube 评论层关闭中（top "
                                        + st.latchMinTop + "→" + lr.top
                                        + " alpha=" + lv.getAlpha()
                                        + "），提前放 Dock");
                                st.closingView = new java.lang.ref.WeakReference<View>(lv);
                                st.closingUntil = now + 900L;
                                st.latched = null;
                                st.latchName = "";
                                st.latchHides = false;
                                st.latchMiss = 0;
                                st.latchMissSince = 0L;
                                st.latchSince = 0L;
                                st.latchMinTop = Integer.MAX_VALUE;
                                st.held = false;
                                st.holdUntil = 0L;
                                st.lastResult = false;
                                return false;
                            }
                        }
                        st.latchMiss = 0;
                        st.latchMissSince = 0L;
                        // 评论层锁存=稳定收；⋮ 菜单锁存=稳定显示不收，
                        // 两种都不复扫，结论不翻转（抖动就是翻转来的）。
                        st.held = st.latchHides;
                        if (st.latchHides) st.holdUntil = now + 1500L;
                        return st.latchHides;
                    }
                    if (st.latchMissSince == 0L) st.latchMissSince = now;
                    // 评论层验活失败当轮就释放（容器 GONE/离树=真关了，
                    // 再等 3 轮就是返回慢一拍）；⋮ 菜单层保留 3 轮/300ms
                    // 迟滞，菜单期 Dock 稳定显示不抖（用户 2026-12-19）。
                    if (!st.latchHides && ++st.latchMiss < 3
                            && now - st.latchMissSince < 300L) {
                        return st.latchHides;
                    }
                    if (st.latchHides) st.latchMiss++;
                    Glass.log("Dock:YouTube 弹层锁存释放（" + st.latchName
                            + " 验活失败 " + st.latchMiss + " 轮，弹层已关）");
                    st.latched = null;
                    st.latchName = "";
                    st.latchHides = false;
                    st.latchMiss = 0;
                    st.latchMissSince = 0L;
                    st.latchSince = 0L;
                    st.latchMinTop = Integer.MAX_VALUE;
                    st.held = false;
                    st.holdUntil = 0L;
                    st.lastResult = false;
                }
                if (st.holdUntil > now) return true;
                // 搜索输入框锁存验活（用户 2026-12-19 23:19：进搜索界面
                // 后主页/Shorts 画面闪一下；日志 23:16 起搜索判据每
                // 200~300ms 命中→扫空释放→再命中，Dock 带着首页采样帧
                // 闪回搜索页）。锁存那层还挂着/可见/在顶部就稳定收，
                // 不复扫证据；返回时它 GONE/离树/不再 shown，当轮释放，
                // 不叠盲粘延迟。
                View sv = st.searchView == null ? null : st.searchView.get();
                if (sv != null && st.searchHeld) {
                    Rect sr = rectIn(sv, decor);
                    boolean alive = sv.getVisibility() == View.VISIBLE
                            && sv.isShown() && sv.getParent() != null
                            && sr.width() > sw * 0.35f
                            && sr.top < sh * 0.15f && sr.bottom > 0;
                    if (alive) {
                        st.searchLastHitAt = now;
                        st.held = true;
                        st.lastResult = true;
                        return true;
                    }
                    st.searchView = null;
                }
                if (now - st.scanAt < 200L) return st.held;
                st.scanAt = now;
            }
            // DFS 深扫：Litho 树很宽，BFS 6000 步经常还没走到主页头部就耗尽；
            // 深优先先钻内容区，预算放到 20000。底栏子树跳过（里面没有订阅）。
            ArrayDeque<View> q = new ArrayDeque<View>();
            // 顶层子层逆序入队：弹层/菜单挂在 decor 最后（最上层），先扫它，
            // 不让信息流大树先把预算耗光（菜单层在树尾扫不到是翻转源之一）。
            ViewGroup dg = (ViewGroup) decor;
            for (int i = 0; i < dg.getChildCount(); i++) q.addFirst(dg.getChildAt(i));
            if (q.isEmpty()) q.add(decor);
            int budget = 20000;
            int scanned = 0;
            boolean backTopLeft = false;
            boolean pushedTitle = false;
            boolean subscribe = false;
            boolean subscribeWide = false;
            boolean channelHandle = false;
            java.util.HashSet<String> channelTabs = new java.util.HashSet<String>();
            boolean searchInput = false;
            boolean searchIdTop = false;
            View searchCandidate = null;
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
                // 信息流卡片在滚动列表里：视频标题含「通知/历史记录」等
                // 会凑齐推入页证据误收 Dock（用户 2026-12-18：Dock 有时候
                // 会消失）。推入页标题/搜索只认列表外；但频道主页整页
                // 就是滚动列表、频道头全在列表里（用户 2026-12-19
                // 20:34：首页/Shorts 点头像进别人主页 Dock 没收，日志
                // 推入页判据只半命中 返回=false 标题=true），列表内只
                // 收频道头强证据：宽订阅大按钮+频道页签+@handle/返回。
                boolean inList = insideScrollingList(v);
                try {
                    CharSequence cd = v.getContentDescription();
                    CharSequence tx = v instanceof TextView ? ((TextView) v).getText() : null;
                    // 搜索框没输入时 getText 是空的，提示文字在 hint 里
                    // （「搜索 YouTube」），不读 hint 就认不到搜索页。
                    CharSequence hint = v instanceof android.widget.EditText
                            ? ((android.widget.EditText) v).getHint() : null;
                    boolean searchId = idName != null
                            && idName.toLowerCase(java.util.Locale.ROOT).contains("search");
                    Rect vr = (cd != null || tx != null || hint != null || searchId
                            || v instanceof android.widget.EditText) ? rectIn(v, decor) : null;
                    if (cd != null && vr.left < sw * 0.2f && vr.top < sh * 0.15f
                            && (cd.toString().contains("返回") || cd.toString().contains("后退")
                            || cd.toString().contains("Back")
                            || cd.toString().contains("Navigate up"))) backTopLeft = true;
                    if (!inList && vr != null && vr.top < sh * 0.5f && vr.bottom > 0
                            && (isSubscribeLabel(cd) || isSubscribeLabel(tx))) {
                        subscribe = true;
                    }
                    // 频道头强证据（列表内也算）：上半屏宽「订阅/已订阅」
                    // 大按钮（信息流/Shorts 订阅 pill 小、宽不过 35%
                    // 屏宽；文字层本身窄时看父按钮宽）、@handle、频道
                    // 页签行（25%~68% 屏高带，首页顶部 chips 不在带内）。
                    if (vr != null && vr.bottom > 0
                            && (isSubscribeLabel(cd) || isSubscribeLabel(tx))
                            && vr.top > sh * 0.15f && vr.top < sh * 0.60f) {
                        int w = vr.width();
                        if (v.getParent() instanceof View) {
                            w = Math.max(w, ((View) v.getParent()).getWidth());
                        }
                        if (w > sw * 0.35f) subscribeWide = true;
                    }
                    if (inList && vr != null && vr.bottom > 0 && vr.top < sh * 0.45f) {
                        String hs = tx != null ? tx.toString().trim()
                                : cd != null ? cd.toString().trim() : "";
                        if (hs.startsWith("@") && hs.length() > 2
                                && hs.indexOf(' ') < 0) channelHandle = true;
                    }
                    if (inList && vr != null && vr.top > sh * 0.25f
                            && vr.top < sh * 0.68f) {
                        String ts = tx != null ? tx.toString().trim()
                                : cd != null ? cd.toString().trim() : "";
                        if ("首页".equals(ts) || "视频".equals(ts)
                                || "Shorts".equals(ts) || "播放列表".equals(ts)
                                || "帖子".equals(ts) || "直播".equals(ts)
                                || "Home".equals(ts) || "Videos".equals(ts)
                                || "Playlists".equals(ts) || "Posts".equals(ts)
                                || "Live".equals(ts)) channelTabs.add(ts);
                    }
                    // 搜索页 / 通知页同样是推入页：左上返回 + 顶部搜索框或
                    // 「通知」标题。首页顶栏也有搜索/通知图标，但没有左上返回，
                    // 两条凑齐才收，不误收首页。
                    if (!inList && vr != null && vr.top < sh * 0.2f && vr.bottom > 0
                            && (isPushedTitle(cd) || isPushedTitle(tx)
                            || isPushedTitle(hint))) pushedTitle = true;
                    // 搜索页硬证据：顶部一整条宽输入框（首页顶栏只有搜索
                    // 图标、没有输入框；评论输入框在底部不在顶部），
                    // 或顶部带 search 资源名的层 + 左上返回。
                    if (!inList && vr != null && vr.top < sh * 0.15f && vr.bottom > 0) {
                        if (v instanceof android.widget.EditText
                                && vr.width() > sw * 0.35f) {
                            searchInput = true;
                            searchCandidate = v;
                        }
                        if (searchId) {
                            searchIdTop = true;
                            if (searchCandidate == null) searchCandidate = v;
                        }
                    }
                    boolean searchPage = searchInput || (backTopLeft && searchIdTop);
                    boolean channelPage = subscribeWide && channelTabs.size() >= 2
                            && (backTopLeft || channelHandle);
                    // 频道主页不收（用户 2026-12-19 23:25 最终定要有
                    // Dock）：强证据凑齐只记账并当轮按显示走，压过
                    // 返回+订阅的推入判据；控制器凭记账清首页滑动
                    // 显隐与 Shorts 收起状态，不许带进别人主页。
                    if (channelPage && !searchPage) {
                        if (st != null) {
                            boolean fresh = !st.channelHeld;
                            st.channelHeld = true;
                            st.channelLastHitAt = now;
                            st.held = false;
                            st.lastResult = false;
                            if (fresh) {
                                Glass.log("Dock:YouTube 频道主页（宽订阅+页签"
                                        + channelTabs.size()
                                        + "），Dock 留着不清状态带入");
                            }
                        }
                        return false;
                    }
                    if (searchPage
                            || (backTopLeft && (subscribe || pushedTitle))) {
                        String name = searchPage ? "搜索页"
                                : "推入页（返回+标题）";
                        if (st != null) {
                            // 首页/Shorts 搜索返回慢一拍+跳一下（用户
                            // 2026-12-19）：以前命中就盲粘 800ms、期间不
                            // 复扫，返回后证据早没了还要等粘性过期才放
                            // Dock，原生底栏早回来了，Dock 最后 pop 出来
                            // 就是慢+跳。改成不盲粘：每轮（200ms 节流）
                            // 复扫，扫完未命中当轮释放（见扫描收尾）；
                            // 只有扫不完（预算耗尽）才暂粘防翻转。
                            boolean fresh = !st.searchHeld
                                    || !name.equals(st.searchName);
                            st.held = true;
                            st.holdUntil = 0L;
                            st.searchHeld = true;
                            if (searchPage && searchCandidate != null) {
                                st.searchView = new java.lang.ref
                                        .WeakReference<View>(searchCandidate);
                            }
                            st.searchLastHitAt = now;
                            st.searchName = name;
                            st.lastResult = true;
                            if (fresh) {
                                Glass.log("Dock:YouTube " + name + "，收 Dock");
                            }
                        } else {
                            Glass.log("Dock:YouTube " + name + "，收 Dock");
                        }
                        return true;
                    }
                } catch (Throwable ignored) {
                }
                String cls = v.getClass().getSimpleName();
                boolean looksSheet = !inList && ((idName != null
                        && (idName.contains("engagement_panel") || idName.contains("bottom_sheet")))
                        || (cls != null && cls.contains("BottomSheet")));
                if (looksSheet) {
                    Rect r = rectIn(v, decor);
                    if (r.width() >= sw * 0.85f && r.height() >= sh * 0.15f
                            && r.bottom >= sh * 0.90f && r.top > sh * 0.10f) {
                        // 评论 engagement_panel 收 Dock；⋮ 更多菜单这类
                        // bottom_sheet 不收只防抖（用户 2026-12-19：
                        // 「不用消失，修抖动」）。菜单层先锁存但继续扫：
                        // 评论层可能嵌在 bottom_sheet 容器里面，先到容器
                        // 就返回会把评论的收起漏掉；扫到 engagement 时
                        // 锁存改记评论层并收。
                        boolean engagement = idName != null
                                && idName.contains("engagement_panel");
                        // 关闭动画中的评论层不许重新锁存：刚提前放出来的
                        // Dock 会被它再收掉，关完再放，就是跳一下。
                        if (engagement && st != null && st.closingView != null
                                && st.closingView.get() == v
                                && now < st.closingUntil) {
                            if (v instanceof ViewGroup) {
                                ViewGroup g = (ViewGroup) v;
                                for (int i = g.getChildCount() - 1; i >= 0; i--) q.addFirst(g.getChildAt(i));
                            }
                            continue;
                        }
                        if (st != null) {
                            boolean fresh = st.latched == null
                                    || st.latched.get() != v;
                            st.latched = new java.lang.ref.WeakReference<View>(v);
                            st.latchName = cls + "/" + idName;
                            st.latchHides = engagement;
                            st.latchMiss = 0;
                            st.latchMissSince = 0L;
                            if (fresh) {
                                st.latchSince = now;
                                st.latchMinTop = r.top;
                            } else if (r.top < st.latchMinTop) {
                                st.latchMinTop = r.top;
                            }
                            st.held = engagement;
                            // 弹层锁存接管后搜索记账作废，免得关弹层后
                            // 拿旧命中时刻误判搜索释放时机。
                            st.searchHeld = false;
                            st.searchName = "";
                            st.searchLastHitAt = 0L;
                            if (engagement) st.holdUntil = now + 1500L;
                            if (fresh) {
                                Glass.log("Dock:YouTube 弹层锁存（" + st.latchName
                                        + " " + r.width() + "x" + r.height()
                                        + " top=" + r.top + " bottom=" + r.bottom
                                        + (engagement ? "，评论期收 Dock）"
                                                : "，菜单期 Dock 稳定显示不收）"));
                            }
                            st.lastResult = engagement;
                        }
                        if (engagement) return true;
                    }
                }
                if (v instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) v;
                    for (int i = g.getChildCount() - 1; i >= 0; i--) q.addFirst(g.getChildAt(i));
                }
            }
            // 只凑到一半证据时留一行诊断（5 秒节流）：下一轮日志能直接看出
            // 是返回没认到还是标题没认到，不再靠猜。
            if ((backTopLeft ^ pushedTitle) && st != null && now - st.diagAt > 5000L) {
                st.diagAt = now;
                Glass.log("Dock:YouTube 推入页判据半命中 返回=" + backTopLeft
                        + " 标题=" + pushedTitle + " 扫=" + scanned);
            }
            // 搜索/推入页返回释放（用户 2026-12-19 首页/Shorts 搜索返回
            // 慢一拍+跳一下）：整棵树扫完都没证据=真返回了，当轮释放，
            // 不再等 800ms 粘性过期；预算耗尽没扫完=结论不可靠，距上次
            // 命中 800ms 内暂粘防单轮扫空翻转（放→收→放也是跳），过期
            // 还扫不到就按已返回释放。
            if (st != null && q.isEmpty()) st.channelHeld = false;
            if (st != null && st.searchHeld) {
                boolean scanComplete = q.isEmpty();
                if (!scanComplete && now - st.searchLastHitAt < 800L) {
                    st.held = true;
                    st.lastResult = true;
                    return true;
                }
                Glass.log("Dock:YouTube " + st.searchName
                        + "已关，释放 Dock（" + (scanComplete
                                ? "扫完未命中" : "扫不完且粘性过期")
                        + "，距上次命中 " + (now - st.searchLastHitAt)
                        + "ms，扫=" + scanned + "）");
                st.searchHeld = false;
                st.searchName = "";
                st.searchLastHitAt = 0L;
            }
        } catch (Throwable ignored) {
        }
        if (st != null) {
            // 翻转诊断：上一轮判开、这一轮扫不到时记一笔，下版日志能直接
            // 看出抖动是不是扫描翻转（预算耗尽=没扫完，不是菜单真关了）。
            if (st.lastResult && SystemClock.uptimeMillis() - st.flipDiagAt > 5000L) {
                st.flipDiagAt = SystemClock.uptimeMillis();
                Glass.log("Dock:YouTube 弹层判据翻转 开→关（复扫未命中，锁存="
                        + (st.latched != null && st.latched.get() != null) + "）");
            }
            st.lastResult = false;
            st.held = false;
        }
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
                || (s.startsWith("订阅") && s.length() <= 8);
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
            // 直播间：原生底栏藏了也保留 Dock（收成圆，控制器负责），
            // 不许跟着原生一起消失、也不许整条留着盖聊天框。
            Activity act = bar != null && bar.getContext() instanceof Activity
                    ? (Activity) bar.getContext() : null;
            if (act != null && liveWatchOpen(act, decor)) return Boolean.TRUE;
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
