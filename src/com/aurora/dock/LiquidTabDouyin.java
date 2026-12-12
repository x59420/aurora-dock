package com.aurora.dock;

import android.app.Activity;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.ImageView;
import android.widget.TextView;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.WeakHashMap;

/**
 * 抖音：把 LiquidTab 的 `douyin/DouyinPageController.kt` 里**跟布局有关的部分**搬过来
 * （0.1.70）。玻璃怎么画、底栏长什么样还是我们自己的，这里只管「谁该铺到底、谁该让开」。
 *
 * 逐条对照：
 *  ① 精选流铺底 —— `bottom_space` 那一层压掉；它的兄弟 `viewpager` 扩到屏底
 *     （RelativeLayout 参数走 ALIGN_PARENT_BOTTOM，别的走 bottomMargin=0 + MATCH_PARENT）；
 *  ② 页根 —— pager 里每一个整宽页根同样铺到底（这也是「视频能到底、图文不能」的根因）；
 *  ③ 图片页 —— `mia` 或最大的整宽 ImageView，沿父链把高度扩到屏底，scaleType 改 CENTER_CROP；
 *  ④ 消息页 —— `tv_title="消息"` + `zny` 列表，在 `p0+` 宿主下把整宽链拉到屏底
 *     （带下拉刷新保护：行位置在动就让宿主自己画）；
 *  ⑤ 团购页 —— 有「已选中，团购」时，`ehh` 内容与同底边的整宽层铺到底，`jwn` 返回顶部按钮抬到玻璃上方；
 *  ⑥ 领券页 —— `0wNK` 整宽页，高度收到「玻璃上沿往上 21dp」，别被玻璃盖住。
 *
 * LiquidTab 是 32ms 一轮做的；这里跟着我们的轮询走（200ms 一轮），
 * 只在值真的不对时才 setLayoutParams / requestLayout，不会一直重排。
 */
final class LiquidTabDouyin {
    /**
     * 玻璃上沿在窗口里的 Y（0.1.75）。
     *
     * 抖音的控件以前抬到「原生底栏上沿」，可玻璃是浮在底栏**上面**的一条，
     * 玻璃上沿比底栏上沿还高 —— 抬到底栏上沿的控件仍然压在玻璃里。
     * 用户那句「视频区界面的控件还是下沉的状态」就是这个。
     * 由控制器每轮写进来；拿不到（<=0）就退回原来的算法。
     */
    static volatile int glassTopWindow = -1;

    private static int clearanceFor(int rootH, int barH) {
        int base = Math.max(0, rootH - barH);
        int g = glassTopWindow;
        if (g > 0 && g < base) return g;
        return base;
    }


    private LiquidTabDouyin() {
    }

    private static final int MAX_VIEWS = 2500;
    private static final int MAX_DEPTH = 24;
    private static final long INTERVAL_MS = 300L;

    private static final WeakHashMap<Activity, Long> LAST = new WeakHashMap<Activity, Long>();
    /** 消息页链上每一层的基线顶边（LiquidTab 的 douyinMessageBaselineTops）。 */
    private static final WeakHashMap<View, Integer> MSG_BASELINE = new WeakHashMap<View, Integer>();
    /** 消息列表行位置的采样：{行顶边, 时间}。 */
    private static final WeakHashMap<View, int[]> MSG_MOTION = new WeakHashMap<View, int[]>();
    /** 领券页缓存。 */
    private static final WeakHashMap<Activity, WeakReference<View>> COUPON =
            new WeakHashMap<Activity, WeakReference<View>>();

    static void apply(Activity act, ViewGroup bar, int origBarH) {
        long now = SystemClock.uptimeMillis();
        Long last = LAST.get(act);
        if (last != null && now - last < INTERVAL_MS) return;
        LAST.put(act, now);

        View decor = act.getWindow() == null ? null : act.getWindow().getDecorView();
        if (!(decor instanceof ViewGroup)) return;
        ViewGroup root = (ViewGroup) decor;
        int rootW = root.getWidth();
        int rootH = root.getHeight();
        if (rootW <= 0 || rootH <= 0) return;
        float d = act.getResources().getDisplayMetrics().density;

        int barH = bar.getHeight() > 0 ? bar.getHeight() : origBarH;
        int clearanceTop = clearanceFor(rootH, barH);

        // ---- 扫描：bottom_space / pager 候选 / feed 根 / 手势层 / 页面根
        View bottomSpace = null;
        ArrayList<View> pagerCandidates = new ArrayList<View>();
        ArrayList<View> stack = new ArrayList<View>();
        stack.add(root);
        int visited = 0;
        while (!stack.isEmpty() && visited++ < MAX_VIEWS) {
            View v = stack.remove(stack.size() - 1);
            if (v == null) continue;
            String idName = nameOf(v);

            if ("bottom_space".equals(idName)) bottomSpace = v;
            if (v instanceof ViewGroup) {
                String cls = v.getClass().getName();
                if ((cls.contains("ViewPager") || cls.contains("Pager"))
                        && v.getWidth() >= rootW * 0.9f) {
                    pagerCandidates.add(v);
                }
            }
            // 精选流根 / 手势层 / 页面根：跟扫描合并处理，别再多走一遍整棵树
            // （抖音的树很大，两遍 3000 节点在 200ms 一轮里就是实打实的掉帧）。
            if (v.isShown()) {
                if ("dir".equals(idName) && v.getParent() instanceof View) {
                    View parent = (View) v.getParent();
                    if ("i=+".equals(nameOf(parent))
                            && v.getWidth() >= rootW * 0.8f && v.getHeight() >= rootH * 0.5f) {
                        flushParentPad(parent);
                        marginZero(v);
                        if (v instanceof ViewGroup) {
                            ViewGroup cur = (ViewGroup) v;
                            String[] chain = new String[]{"dly", "diw", "dk2", "dk1"};
                            for (int k = 0; k < chain.length; k++) {
                                View child = firstChildNamed(cur, chain[k]);
                                if (child == null) break;
                                flushParentPad(cur);
                                marginZero(child);
                                if (!(child instanceof ViewGroup)) break;
                                cur = (ViewGroup) child;
                            }
                        }
                    }
                }
                if ("s+i".equals(idName)
                        && "SkyLightTouchEventFrameLayout".equals(v.getClass().getSimpleName())) {
                    if (v.getParent() instanceof View) flushParentPad((View) v.getParent());
                    marginZero(v);
                }
                if (("s3m".equals(idName) || "i=-".equals(idName)) && !underLocalPage(v)) {
                    marginZero(v);
                }
            }

            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                int cnt = g.getChildCount();
                for (int i = 0; i < cnt; i++) stack.add(g.getChildAt(i));
            }
        }

        // ---- ① 精选流：bottom_space 压掉 + 兄弟 viewpager 扩到屏底
        View pager = null;
        if (bottomSpace != null) {
            if (bottomSpace.getAlpha() != 0f) bottomSpace.setAlpha(0f);
            ViewParent sp = bottomSpace.getParent();
            if (sp instanceof ViewGroup) {
                ViewGroup parent = (ViewGroup) sp;
                for (int i = 0; i < parent.getChildCount(); i++) {
                    View c = parent.getChildAt(i);
                    if (c != bottomSpace && "viewpager".equals(nameOf(c))
                            && c.getWidth() >= parent.getWidth() * 0.9f) {
                        pager = c;
                        break;
                    }
                }
            }
        }
        // bottom_space 找不到 / id 改名：拿最贴屏底的那个 pager 候选兜底
        if (pager == null) {
            int bestGap = Integer.MAX_VALUE;
            for (int i = 0; i < pagerCandidates.size(); i++) {
                View c = pagerCandidates.get(i);
                if (!c.isAttachedToWindow() || c.getWidth() < rootW * 0.9f) continue;
                int[] loc = new int[2];
                c.getLocationOnScreen(loc);
                int[] rloc = new int[2];
                root.getLocationOnScreen(rloc);
                int bottom = loc[1] - rloc[1] + c.getHeight();
                int gap = rootH - bottom;
                if (gap >= 0 && gap < bestGap) {
                    bestGap = gap;
                    pager = c;
                }
            }
        }

        HashSet<View> feedSet = new HashSet<View>();
        if (pager != null) feedSet.add(pager);
        for (int i = 0; i < pagerCandidates.size(); i++) {
            View c = pagerCandidates.get(i);
            if (c.isAttachedToWindow() && c.getWidth() >= rootW * 0.9f) feedSet.add(c);
        }
        for (View feed : feedSet) {
            expandFeed(feed);
            expandPageRoots((ViewGroup) feed, root, rootW);
        }

        // ---- ③ 图片页 / ④ 消息页 / ⑤ 团购页 / ⑥ 领券页
        extendPhotoPages(root, rootW, rootH, d);
        adjustMessagePage(root, rootW, rootH, d);
        adjustGroupBuyPage(root, rootW, rootH, d, barH);
        adjustCouponPage(act, root, rootW, rootH, d, clearanceTop);

        // ---- ⑦ 视频页上的控件（0.1.71，用户第 9 条）
        //
        // 「视频界面上的控件你没有把它的逻辑搬过来」—— LiquidTab 的
        // DouyinPageController#liftDouyinControl 做的就是这一件事：视频页右侧那一列
        // （点赞 / 评论 / 分享）和底部进度条，原生位置正好压在玻璃上，
        // 把它们的底边抬到「玻璃上沿 − 3dp」。
        //
        // 这里只处理**固定高度**的控件（高度 ≤ 屏高 40%），整屏覆盖层一律不动 ——
        // 那种一平移整页都跟着走（LiquidTab 对它们用的是改下边距，风险高，这里不碰）。
        liftVideoControls(root, rootW, rootH, barH, d);
        // 评论区那条「留下你的精彩评论」输入框：同一套抬起方式（下边距 + 守卫）。
        liftCommentInput(root, rootW, rootH, barH, d);
    }

    /**
     * 我们给某个控件写过的下边距（0 = 没动过）。值为 null 表示没接管。
     *
     * 0.1.72（用户第 1 条）：这里从 translationY 换成下边距 —— 照 LiquidTab
     * `douyin/DouyinControlMarginGuard.kt` + `DouyinPageController.liftDouyinControlByMargin`。
     * 上一版用 translationY：抖音每帧动画（点赞飘 / 进度条刷新 / 切页）都会把 translationY
     * 重写回去，玻璃一出现控件就掉回原位，用户看到的就是「控件根本没移到 dock 上面」。
     * 用 LayoutParams.bottomMargin 时宿主自己不会去改它，再加一层 requestLayout 兜底
     * （宿主重排时把我们的值写回去），位置才稳得住。
     */
    private static final WeakHashMap<View, Integer> DY_MARGIN = new WeakHashMap<View, Integer>();
    private static boolean dyMarginGuardInstalled = false;

    /** 照 LiquidTab DouyinControlMarginGuard：宿主每次 requestLayout 前把我们的下边距写回去。 */
    private static void installMarginGuard() {
        if (dyMarginGuardInstalled) return;
        dyMarginGuardInstalled = true;
        try {
            de.robv.android.xposed.XposedBridge.hookAllMethods(
                    View.class, "requestLayout",
                    new de.robv.android.xposed.XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            try {
                                Object self = param.thisObject;
                                if (!(self instanceof View)) return;
                                View v = (View) self;
                                Integer want;
                                synchronized (DY_MARGIN) {
                                    want = DY_MARGIN.get(v);
                                }
                                if (want == null) return;
                                ViewGroup.LayoutParams lp = v.getLayoutParams();
                                if (!(lp instanceof ViewGroup.MarginLayoutParams)) return;
                                ViewGroup.MarginLayoutParams mp = (ViewGroup.MarginLayoutParams) lp;
                                // 只写回我们那一份，不做额外遍历、不递归 requestLayout。
                                if (mp.bottomMargin != want) mp.bottomMargin = want;
                            } catch (Throwable ignored) {
                            }
                        }
                    });
            Glass.log("Dock:抖音控件下边距已接管（宿主重排也压不回去）");
        } catch (Throwable t) {
            Glass.warnOnce("dy-margin-guard", "Dock:抖音控件边距守卫没装上 " + t);
        }
    }

    /**
     * 把视频页的控件抬到玻璃上沿（0.1.72，照 LiquidTab `liftDouyinControlByMargin`）。
     *
     * 认法：① 资源名（`i7` / `ja` / `i-6` 控件根，`wje` / `xw_` / `cez` / `v5j` /
     * `progress_bar` 进度条）；② 几何兜底 —— 整宽、贴底、**不含视频 Surface**、
     * 里面有紧凑的底部控件。抖音的资源名每个版本都在换，只认名字会时不时全落空。
     *
     * 只改 LayoutParams.bottomMargin，不动 translationY、不改高度、不碰视频 Surface。
     */
    private static void liftVideoControls(ViewGroup root, int rootW, int rootH, int barH, float d) {
        try {
            if (rootH <= 0 || barH <= 0) return;
            installMarginGuard();
            int clearanceTop = clearanceFor(rootH, barH);
            int gap = Math.max(1, (int) (3f * d));
            int maxLift = (int) (260f * d);
            ArrayList<View> stack = new ArrayList<View>();
            stack.add(root);
            int visited = 0;
            int[] rootLoc = new int[2];
            root.getLocationInWindow(rootLoc);
            ArrayList<View> targets = new ArrayList<View>();
            while (!stack.isEmpty() && visited++ < 2500) {
                View v = stack.remove(stack.size() - 1);
                if (v == null) continue;
                if (v instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) v;
                    for (int i = 0; i < g.getChildCount(); i++) stack.add(g.getChildAt(i));
                }
                if (!v.isAttachedToWindow() || !v.isShown()) continue;
                if (v.getWidth() <= 0 || v.getHeight() <= 0) continue;
                String idName = nameOf(v);
                boolean named = "i7".equals(idName) || "ja".equals(idName) || "i-6".equals(idName)
                        || "wje".equals(idName) || "xw_".equals(idName)
                        || "cez".equals(idName) || "v5j".equals(idName)
                        || "progress_bar".equals(idName);
                if (!named) continue;
                // 控件根里套着视频 Surface 的那种整屏容器不动 —— 一抬整段视频跟着上移，
                // 底部会空出一条。LiquidTab 那条 `!douyinContainerHostsVideoSurface` 同理。
                if (v.getHeight() >= rootH * 0.85f && containsSurface(v, root)) continue;
                targets.add(v);
            }

            // 嵌套的控件根只抬最里面那个（LiquidTab：「别同时抬它和它的包装层」）。
            for (int i = 0; i < targets.size(); i++) {
                View v = targets.get(i);
                boolean hasInner = false;
                for (int j = 0; j < targets.size(); j++) {
                    if (i == j) continue;
                    if (descendantOf(targets.get(j), v)) {
                        hasInner = true;
                        break;
                    }
                }
                if (hasInner) continue;

                ViewGroup.LayoutParams lp = v.getLayoutParams();
                if (!(lp instanceof ViewGroup.MarginLayoutParams)) continue;
                ViewGroup.MarginLayoutParams mp = (ViewGroup.MarginLayoutParams) lp;

                int[] loc = new int[2];
                v.getLocationInWindow(loc);
                // 减掉我们上一次加进去的那一份，按原生的位置算目标。
                int baseBottom = loc[1] - rootLoc[1] + v.getHeight() - mp.bottomMargin;
                int lift = baseBottom - (clearanceTop - gap);
                if (lift < 0) lift = 0;
                if (lift > maxLift) lift = maxLift;
                Integer had;
                synchronized (DY_MARGIN) {
                    had = DY_MARGIN.get(v);
                }
                int hadLift = had == null ? 0 : had;
                if (hadLift == lift) continue;
                if (lift == 0) {
                    synchronized (DY_MARGIN) {
                        DY_MARGIN.remove(v);
                    }
                    if (mp.bottomMargin == hadLift) {
                        mp.bottomMargin = 0;
                        v.setLayoutParams(mp);
                    }
                    continue;
                }
                synchronized (DY_MARGIN) {
                    DY_MARGIN.put(v, lift);
                }
                if (mp.bottomMargin != lift) {
                    mp.bottomMargin = lift;
                    v.setLayoutParams(mp);
                }
            }
            if (!dyLiftLogged) {
                dyLiftLogged = true;
                Glass.log("Dock:抖音视频页控件已按玻璃上沿抬高（下边距，"
                        + targets.size() + " 个控件根）");
            }
        } catch (Throwable ignored) {
        }
    }

    private static boolean dyLiftLogged = false;

    /**
     * 评论区那条评论输入框抬到玻璃上方（0.1.72，用户追加）。
     *
     * 抖音评论区展开后，底部那条「留下你的精彩评论 / 说点什么」会正好压在玻璃上，
     * 玻璃一挡就点不到、字也看不见。
     *
     * 做法跟上面控件根完全一套（也就是 LiquidTab 那套）：找输入框自己所在的那条
     * **整宽底部条**，给它加 bottomMargin 抬到「玻璃上沿 − 3dp」，并交给同一个守卫
     * （宿主重排也压不回去）。只碰这一条，评论列表、视频、其它浮层一个像素不动。
     */
    private static void liftCommentInput(ViewGroup root, int rootW, int rootH, int barH, float d) {
        try {
            if (rootH <= 0 || barH <= 0) return;
            int clearanceTop = clearanceFor(rootH, barH);
            int gap = Math.max(1, (int) (3f * d));
            int maxHeight = (int) (rootH * 0.30f);

            ArrayList<View> stack = new ArrayList<View>();
            stack.add(root);
            int visited = 0;
            View bar = null;
            int[] rootLoc = new int[2];
            root.getLocationInWindow(rootLoc);
            while (!stack.isEmpty() && visited++ < 2500 && bar == null) {
                View v = stack.remove(stack.size() - 1);
                if (v == null) continue;
                if (v instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) v;
                    for (int i = 0; i < g.getChildCount(); i++) stack.add(g.getChildAt(i));
                }
                if (!v.isAttachedToWindow() || !v.isShown()) continue;
                if (!(v instanceof android.widget.EditText)) continue;
                if (v.getWidth() <= 0 || v.getHeight() <= 0) continue;

                // 往上找「整宽、够薄、贴着屏幕下半部」的那一条 —— 那是评论条的外壳。
                // 输入框本身只有中间一截，直接给它加边距会被父容器自己重新排版吃掉。
                View candidate = v;
                View cur = v;
                int guard = 0;
                while (cur != null && guard++ < 8) {
                    if (cur.getWidth() >= rootW * 0.85f
                            && cur.getHeight() > 0 && cur.getHeight() <= maxHeight
                            && cur.getLayoutParams() instanceof ViewGroup.MarginLayoutParams) {
                        candidate = cur;
                    }
                    ViewParent up = cur.getParent();
                    cur = up instanceof View ? (View) up : null;
                }
                int[] loc = new int[2];
                candidate.getLocationInWindow(loc);
                // 只有真的压在玻璃那一带才抬（上半屏的输入框不是评论条）。
                if (loc[1] + candidate.getHeight() < clearanceTop) continue;
                bar = candidate;
            }
            if (bar == null) return;

            ViewGroup.LayoutParams lp = bar.getLayoutParams();
            if (!(lp instanceof ViewGroup.MarginLayoutParams)) return;
            ViewGroup.MarginLayoutParams mp = (ViewGroup.MarginLayoutParams) lp;

            int[] loc = new int[2];
            bar.getLocationInWindow(loc);
            int baseBottom = loc[1] - rootLoc[1] + bar.getHeight() - mp.bottomMargin;
            int lift = baseBottom - (clearanceTop - gap);
            if (lift < 0) lift = 0;
            int maxLift = (int) (260f * d);
            if (lift > maxLift) lift = maxLift;

            Integer had;
            synchronized (DY_MARGIN) {
                had = DY_MARGIN.get(bar);
            }
            int hadLift = had == null ? 0 : had;
            if (hadLift == lift) return;
            if (lift == 0) {
                synchronized (DY_MARGIN) {
                    DY_MARGIN.remove(bar);
                }
                if (mp.bottomMargin == hadLift) {
                    mp.bottomMargin = 0;
                    bar.setLayoutParams(mp);
                }
                return;
            }
            synchronized (DY_MARGIN) {
                DY_MARGIN.put(bar, lift);
            }
            if (mp.bottomMargin != lift) {
                mp.bottomMargin = lift;
                bar.setLayoutParams(mp);
            }
            if (!dyCommentLogged) {
                dyCommentLogged = true;
                Glass.log("Dock:抖音评论区输入框已抬到玻璃上方（下边距 " + lift + "px）");
            }
        } catch (Throwable ignored) {
        }
    }

    private static boolean dyCommentLogged = false;

    /** [v] 是不是 [ancestor] 的后代（抬高时只认最里面那一层）。 */
    private static boolean descendantOf(View v, View ancestor) {
        View cur = v;
        int guard = 0;
        while (cur != null && guard++ < 24) {
            if (cur == ancestor) return true;
            ViewParent up = cur.getParent();
            cur = up instanceof View ? (View) up : null;
        }
        return false;
    }

    // ------------------------------------------------------------ ①② feed / 页根

    /** pager 自己扩到屏底（LiquidTab 对 RelativeLayout 的那条专门写在这里）。 */
    private static void expandFeed(View feed) {
        try {
            ViewGroup.LayoutParams lp = feed.getLayoutParams();
            if (lp instanceof android.widget.RelativeLayout.LayoutParams) {
                android.widget.RelativeLayout.LayoutParams rp =
                        (android.widget.RelativeLayout.LayoutParams) lp;
                if (rp.getRule(android.widget.RelativeLayout.ABOVE) != 0
                        || rp.getRule(android.widget.RelativeLayout.ALIGN_PARENT_BOTTOM) == 0
                        || rp.height != ViewGroup.LayoutParams.MATCH_PARENT) {
                    rp.removeRule(android.widget.RelativeLayout.ABOVE);
                    rp.addRule(android.widget.RelativeLayout.ALIGN_PARENT_BOTTOM);
                    rp.height = ViewGroup.LayoutParams.MATCH_PARENT;
                    feed.setLayoutParams(rp);
                    feed.requestLayout();
                    if (feed.getParent() instanceof View) ((View) feed.getParent()).requestLayout();
                }
            } else if (lp instanceof ViewGroup.MarginLayoutParams) {
                ViewGroup.MarginLayoutParams m = (ViewGroup.MarginLayoutParams) lp;
                if (m.bottomMargin != 0 || m.height != ViewGroup.LayoutParams.MATCH_PARENT) {
                    m.bottomMargin = 0;
                    m.height = ViewGroup.LayoutParams.MATCH_PARENT;
                    feed.setLayoutParams(m);
                    feed.requestLayout();
                }
            }
        } catch (Throwable ignored) {
        }
    }

    /** pager 里每个整宽页根都铺到底（跳过领券页）。 */
    private static void expandPageRoots(ViewGroup feed, ViewGroup root, int rootW) {
        int cnt = feed.getChildCount();
        for (int i = 0; i < cnt; i++) {
            View page = feed.getChildAt(i);
            if (page == null || !page.isAttachedToWindow()) continue;
            if (page.getWidth() < rootW * 0.85f) continue;
            if (pageContainsCouponRoot(page)) continue;
            try {
                ViewGroup.LayoutParams lp = page.getLayoutParams();
                if (lp instanceof ViewGroup.MarginLayoutParams) {
                    ViewGroup.MarginLayoutParams m = (ViewGroup.MarginLayoutParams) lp;
                    boolean changed = false;
                    if (m.bottomMargin != 0) {
                        m.bottomMargin = 0;
                        changed = true;
                    }
                    if (m.height != ViewGroup.LayoutParams.MATCH_PARENT) {
                        m.height = ViewGroup.LayoutParams.MATCH_PARENT;
                        changed = true;
                    }
                    if (changed) {
                        page.setLayoutParams(m);
                        page.requestLayout();
                    }
                }
            } catch (Throwable ignored) {
            }
        }
    }

    // ------------------------------------------------------------ ③ 图片页

    /**
     * 图文页：视频有 Surface 会自己铺满，图文没有 —— 所以要沿父链把图片那一条扩到屏底。
     * 优先 `mia`（抖音现在图文帖的图），没有才用「最大的整宽 ImageView」，
     * 并且容器里有 SurfaceView 时不用最大图（那可能是视频封面）。
     */
    private static void extendPhotoPages(ViewGroup root, int rootW, int rootH, float d) {
        ArrayList<View> pages = new ArrayList<View>();
        ArrayList<View> stack = new ArrayList<View>();
        stack.add(root);
        int visited = 0;
        while (!stack.isEmpty() && visited++ < 800) {
            View v = stack.remove(stack.size() - 1);
            if (v == null) continue;
            if ("MonitorScrollFrameLayout".equals(v.getClass().getSimpleName())) pages.add(v);
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) stack.add(g.getChildAt(i));
            }
        }
        for (int p = 0; p < pages.size(); p++) {
            extendOnePhotoPage(pages.get(p), root, rootW, rootH, d);
        }
    }

    private static void extendOnePhotoPage(View page, ViewGroup root, int rootW, int rootH, float d) {
        boolean hasVideoSurface = containsSurface(page, root);
        ImageView largest = null;
        ImageView postContent = null;
        long largestArea = 0;

        ArrayList<View> stack = new ArrayList<View>();
        stack.add(page);
        int visited = 0;
        while (!stack.isEmpty() && visited++ < 320) {
            View v = stack.remove(stack.size() - 1);
            if (v == null) continue;
            if (v instanceof ImageView && v.isAttachedToWindow() && v.isShown()
                    && v.getWidth() >= rootW * 0.72f && v.getHeight() >= rootH * 0.35f) {
                if ("mia".equals(nameOf(v))) postContent = (ImageView) v;
                long area = (long) v.getWidth() * v.getHeight();
                if (area > largestArea) {
                    largestArea = area;
                    largest = (ImageView) v;
                }
            }
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) stack.add(g.getChildAt(i));
            }
        }
        ImageView image = postContent != null ? postContent : (hasVideoSurface ? null : largest);
        if (image == null) return;

        int[] rootLoc = new int[2];
        root.getLocationOnScreen(rootLoc);
        View cur = image;
        int guard = 0;
        while (cur != null && cur != page && guard++ < 16) {
            if (cur.getWidth() >= rootW * 0.72f && cur.getHeight() >= rootH * 0.35f) {
                int[] loc = new int[2];
                cur.getLocationOnScreen(loc);
                int top = loc[1] - rootLoc[1];
                int desired = rootH - top;
                try {
                    ViewGroup.LayoutParams lp = cur.getLayoutParams();
                    if (lp instanceof ViewGroup.MarginLayoutParams && desired > 0
                            && desired > cur.getHeight() + (int) (12f * d)) {
                        ViewGroup.MarginLayoutParams m = (ViewGroup.MarginLayoutParams) lp;
                        m.bottomMargin = 0;
                        m.height = desired;
                        cur.setLayoutParams(m);
                        cur.requestLayout();
                    }
                } catch (Throwable ignored) {
                }
            }
            ViewParent up = cur.getParent();
            cur = up instanceof View ? (View) up : null;
        }
        if (image.getScaleType() != ImageView.ScaleType.CENTER_CROP) {
            image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        }
    }

    private static boolean containsSurface(View container, View root) {
        ArrayList<View> stack = new ArrayList<View>();
        stack.add(container);
        int visited = 0;
        while (!stack.isEmpty() && visited++ < 300) {
            View v = stack.remove(stack.size() - 1);
            if (v == null) continue;
            if (v instanceof android.view.SurfaceView || v instanceof android.view.TextureView) return true;
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) stack.add(g.getChildAt(i));
            }
        }
        return false;
    }

    // ------------------------------------------------------------ ④ 消息页

    /**
     * 消息页：`tv_title` 是「消息」、列表 id 是 `zny`，两者都在 `p0+` 宿主下。
     * 把列表那条整宽链的高度拉到「屏底 − 基线顶边」，父容器下内边距归零。
     *
     * 下拉刷新会让这条链临时上移，这时直接放手（和 LiquidTab 一样）：
     * 只要行顶边和基线差超过 3dp，就认为宿主在动，这一轮不改。
     */
    private static void adjustMessagePage(ViewGroup root, int rootW, int rootH, float d) {
        View title = null;
        View list = null;
        ArrayList<View> stack = new ArrayList<View>();
        stack.add(root);
        int visited = 0;
        while (!stack.isEmpty() && visited++ < 2000) {
            View v = stack.remove(stack.size() - 1);
            if (v == null) continue;
            String id = nameOf(v);
            if ("tv_title".equals(id) && v instanceof TextView
                    && "消息".contentEquals(((TextView) v).getText()) && v.isShown()) {
                title = v;
            }
            if ("zny".equals(id) && v.isShown()
                    && v.getWidth() >= rootW * 0.9f && v.getHeight() >= rootH * 0.4f) {
                list = v;
            }
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) stack.add(g.getChildAt(i));
            }
        }
        if (title == null || list == null) return;
        if (!underId(title, root, "p0+") || !underId(list, root, "p0+")) return;

        int[] rootPos = new int[2];
        root.getLocationOnScreen(rootPos);
        if (list instanceof ViewGroup) {
            ViewGroup lg = (ViewGroup) list;
            if (lg.getChildCount() > 0) {
                View firstRow = lg.getChildAt(0);
                int rowTop = 0;
                if (firstRow != null) {
                    int[] rl = new int[2];
                    firstRow.getLocationOnScreen(rl);
                    rowTop = rl[1] - rootPos[1];
                }
                long now = SystemClock.uptimeMillis();
                int[] prev = MSG_MOTION.get(list);
                int tol = (int) (2f * d);
                if (prev == null || Math.abs(prev[0] - rowTop) > tol) {
                    MSG_MOTION.put(list, new int[]{rowTop, (int) now});
                    if (prev != null) return;
                } else if (now - prev[1] < 180L) {
                    return;
                }
            }
        }

        ArrayList<View> chain = new ArrayList<View>();
        View cur = list;
        int guard = 0;
        while (cur != null && guard++ < 12 && !"p0+".equals(nameOf(cur))) {
            ViewParent up = cur.getParent();
            if (!(up instanceof ViewGroup)) break;
            if (cur.getWidth() >= rootW * 0.9f) {
                int[] pos = new int[2];
                cur.getLocationOnScreen(pos);
                int top = pos[1] - rootPos[1];
                Integer baseline = MSG_BASELINE.get(cur);
                if (baseline == null) {
                    MSG_BASELINE.put(cur, top);
                } else if (Math.abs(top - baseline) > (int) (3f * d)) {
                    // 下拉刷新 / 回弹过程中：让宿主自己画，别跟着改高度
                    return;
                }
                chain.add(cur);
            }
            cur = up instanceof View ? (View) up : null;
        }

        for (int i = 0; i < chain.size(); i++) {
            View v = chain.get(i);
            Integer baseline = MSG_BASELINE.get(v);
            if (baseline == null) continue;
            int desired = rootH - baseline;
            try {
                ViewGroup.LayoutParams lp = v.getLayoutParams();
                if (lp instanceof ViewGroup.MarginLayoutParams && desired > 0) {
                    ViewGroup.MarginLayoutParams m = (ViewGroup.MarginLayoutParams) lp;
                    if (m.height != desired || m.bottomMargin != 0) {
                        m.height = desired;
                        m.bottomMargin = 0;
                        v.setLayoutParams(m);
                        v.requestLayout();
                    }
                }
            } catch (Throwable ignored) {
            }
            if (v.getParent() instanceof View) flushParentPad((View) v.getParent());
        }
    }

    // ------------------------------------------------------------ ⑤ 团购页

    private static final WeakHashMap<View, Integer> GB_PARENT_PAD = new WeakHashMap<View, Integer>();
    private static final WeakHashMap<View, Boolean> GB_PARENT_CLIP = new WeakHashMap<View, Boolean>();
    private static final WeakHashMap<View, Float> GB_BTN_BASE = new WeakHashMap<View, Float>();

    /**
     * 团购页：底部那一段本来是原生底栏让出来的两条空档（外框到 2334px、列表到 2175px）。
     * 有「已选中，团购」时把 `ehh` 内容、它的外框、以及所有跟它同底边的整宽层一起铺到底；
     * `jwn`（返回顶部）抬到玻璃上沿往上 8dp。
     */
    private static void adjustGroupBuyPage(ViewGroup root, int rootW, int rootH, float d, int barH) {
        boolean selected = false;
        View content = null;
        View backToTop = null;
        ArrayList<View> stack = new ArrayList<View>();
        stack.add(root);
        int visited = 0;
        while (!stack.isEmpty() && visited++ < 2000) {
            View v = stack.remove(stack.size() - 1);
            if (v == null) continue;
            CharSequence desc = v.getContentDescription();
            if (desc != null && desc.toString().contains("已选中，团购")) selected = true;
            String id = nameOf(v);
            if ("ehh".equals(id) && v.isShown() && v.getWidth() >= rootW * 0.9f) content = v;
            if ("jwn".equals(id) && v.isShown() && v.isClickable()
                    && v.getWidth() > 0 && v.getWidth() <= rootW * 0.2f) {
                backToTop = v;
            }
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) stack.add(g.getChildAt(i));
            }
        }

        if (!selected) {
            if (content == null) {
                restoreGroupBuy();
                return;
            }
            restoreGroupBuy();
            return;
        }

        if (backToTop != null) {
            Float base = GB_BTN_BASE.get(backToTop);
            if (base == null) {
                base = backToTop.getTranslationY();
                GB_BTN_BASE.put(backToTop, base);
            }
            int[] rootPos = new int[2];
            int[] btnPos = new int[2];
            root.getLocationOnScreen(rootPos);
            backToTop.getLocationOnScreen(btnPos);
            int originalBottom = btnPos[1] - rootPos[1] + backToTop.getHeight()
                    - (int) (backToTop.getTranslationY() - base);
            int visibleBarTop = rootH - barH - (int) (21f * d);
            int targetBottom = visibleBarTop - (int) (8f * d);
            float target = base + Math.min(0, targetBottom - originalBottom);
            if (Math.abs(backToTop.getTranslationY() - target) > 1f) {
                backToTop.setTranslationY(target);
            }
        }

        if (content == null) return;
        if (content.getParent() instanceof View) {
            View parent = (View) content.getParent();
            if (!GB_PARENT_PAD.containsKey(parent)) {
                GB_PARENT_PAD.put(parent, parent.getPaddingBottom());
                if (parent instanceof ViewGroup) {
                    GB_PARENT_CLIP.put(parent, ((ViewGroup) parent).getClipToPadding());
                }
            }
            if (parent.getPaddingBottom() != 0) {
                parent.setPadding(parent.getPaddingLeft(), parent.getPaddingTop(),
                        parent.getPaddingRight(), 0);
            }
            if (parent instanceof ViewGroup && ((ViewGroup) parent).getClipToPadding()) {
                ((ViewGroup) parent).setClipToPadding(false);
            }
        }

        int[] rootPos = new int[2];
        root.getLocationOnScreen(rootPos);
        int[] cPos = new int[2];
        content.getLocationOnScreen(cPos);
        int oldBottom = cPos[1] - rootPos[1] + content.getHeight();
        if (oldBottom >= rootH - (int) (8f * d)) return;

        if (content.getParent() instanceof View) {
            View outer = (View) content.getParent();
            if (outer.getWidth() >= rootW * 0.9f) fillToBottom(outer, root, rootH);
        }
        ArrayList<View> desc = new ArrayList<View>();
        desc.add(content);
        int count = 0;
        while (!desc.isEmpty() && count++ < 500) {
            View v = desc.remove(desc.size() - 1);
            if (v == null) continue;
            int[] pos = new int[2];
            v.getLocationOnScreen(pos);
            int bottom = pos[1] - rootPos[1] + v.getHeight();
            if (v.getWidth() >= rootW * 0.9f && v.getHeight() >= rootH * 0.25f
                    && Math.abs(bottom - oldBottom) <= (int) (3f * d)) {
                fillToBottom(v, root, rootH);
            }
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) desc.add(g.getChildAt(i));
            }
        }
    }

    private static void restoreGroupBuy() {
        for (View v : new ArrayList<View>(GB_PARENT_PAD.keySet())) {
            Integer pad = GB_PARENT_PAD.get(v);
            if (v != null && pad != null && v.isAttachedToWindow() && v.getPaddingBottom() != pad) {
                v.setPadding(v.getPaddingLeft(), v.getPaddingTop(), v.getPaddingRight(), pad);
            }
            Boolean clip = GB_PARENT_CLIP.get(v);
            if (v instanceof ViewGroup && clip != null) ((ViewGroup) v).setClipToPadding(clip);
        }
        GB_PARENT_PAD.clear();
        GB_PARENT_CLIP.clear();
        for (View v : new ArrayList<View>(GB_BTN_BASE.keySet())) {
            Float base = GB_BTN_BASE.get(v);
            if (v != null && base != null && v.isAttachedToWindow()) v.setTranslationY(base);
        }
        GB_BTN_BASE.clear();
    }

    private static void fillToBottom(View v, ViewGroup root, int rootH) {
        try {
            ViewGroup.LayoutParams lp = v.getLayoutParams();
            if (!(lp instanceof ViewGroup.MarginLayoutParams)) return;
            int[] pos = new int[2];
            int[] rootPos = new int[2];
            v.getLocationOnScreen(pos);
            root.getLocationOnScreen(rootPos);
            int desired = rootH - (pos[1] - rootPos[1]);
            ViewGroup.MarginLayoutParams m = (ViewGroup.MarginLayoutParams) lp;
            if (desired > 0 && (m.height != desired || m.bottomMargin != 0)) {
                m.height = desired;
                m.bottomMargin = 0;
                v.setLayoutParams(m);
                v.requestLayout();
            }
        } catch (Throwable ignored) {
        }
    }

    // ------------------------------------------------------------ ⑥ 领券页

    /**
     * 领券页（`0wNK` 那个整宽页）：内容要停在玻璃上沿往上 21dp，别被玻璃压住。
     * LiquidTab 只在「有领券页」时收高度，退出那一页就不管了（下次进来重新算）。
     */
    private static void adjustCouponPage(Activity act, ViewGroup root, int rootW, int rootH,
                                         float d, int clearanceTop) {
        WeakReference<View> ref = COUPON.get(act);
        View coupon = ref != null ? ref.get() : null;
        int[] rootLoc = new int[2];
        root.getLocationOnScreen(rootLoc);
        if (coupon != null) {
            boolean ok = coupon.isAttachedToWindow() && coupon.isShown()
                    && coupon.getWidth() >= rootW * 0.85f;
            if (ok) {
                int[] loc = new int[2];
                coupon.getLocationOnScreen(loc);
                ok = Math.abs(loc[0] - rootLoc[0]) < rootW * 0.5f;
            }
            if (!ok) coupon = null;
        }
        if (coupon == null) {
            ArrayList<View> stack = new ArrayList<View>();
            stack.add(root);
            int visited = 0;
            while (!stack.isEmpty() && visited++ < MAX_VIEWS) {
                View v = stack.remove(stack.size() - 1);
                if (v == null) continue;
                if ("0wNK".equals(v.getClass().getSimpleName()) && v.isShown()
                        && v.getWidth() >= rootW * 0.85f) {
                    coupon = v;
                    COUPON.put(act, new WeakReference<View>(v));
                    break;
                }
                if (v instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) v;
                    for (int i = 0; i < g.getChildCount(); i++) stack.add(g.getChildAt(i));
                }
            }
        }
        if (coupon == null) return;
        int[] pageLoc = new int[2];
        coupon.getLocationOnScreen(pageLoc);
        int pageTop = pageLoc[1] - rootLoc[1];
        int barTop = clearanceTop - (int) (21f * d);
        int desired = Math.max(1, barTop - pageTop);
        try {
            ViewGroup.LayoutParams lp = coupon.getLayoutParams();
            if (!(lp instanceof ViewGroup.MarginLayoutParams)) return;
            ViewGroup.MarginLayoutParams m = (ViewGroup.MarginLayoutParams) lp;
            if (Math.abs(m.height - desired) > 1 || m.bottomMargin != 0) {
                m.height = desired;
                m.bottomMargin = 0;
                coupon.setLayoutParams(m);
                coupon.requestLayout();
            }
        } catch (Throwable ignored) {
        }
    }

    // ------------------------------------------------------------ 小工具

    private static void flushParentPad(View parent) {
        try {
            if (parent.getPaddingBottom() != 0) {
                parent.setPadding(parent.getPaddingLeft(), parent.getPaddingTop(),
                        parent.getPaddingRight(), 0);
            }
            if (parent instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) parent;
                if (g.getClipToPadding()) g.setClipToPadding(false);
            }
        } catch (Throwable ignored) {
        }
    }

    private static void marginZero(View v) {
        try {
            ViewGroup.LayoutParams lp = v.getLayoutParams();
            if (!(lp instanceof ViewGroup.MarginLayoutParams)) return;
            ViewGroup.MarginLayoutParams m = (ViewGroup.MarginLayoutParams) lp;
            if (m.bottomMargin == 0 && m.height == ViewGroup.LayoutParams.MATCH_PARENT) return;
            m.bottomMargin = 0;
            m.height = ViewGroup.LayoutParams.MATCH_PARENT;
            v.setLayoutParams(m);
            v.requestLayout();
        } catch (Throwable ignored) {
        }
    }

    private static View firstChildNamed(ViewGroup parent, String name) {
        if (parent == null) return null;
        for (int i = 0; i < parent.getChildCount(); i++) {
            View c = parent.getChildAt(i);
            if (c != null && name.equals(nameOf(c))) return c;
        }
        return null;
    }

    private static boolean underId(View v, View stopAt, String idName) {
        View cur = v;
        int guard = 0;
        while (cur != null && cur != stopAt && guard++ < 24) {
            if (idName.equals(nameOf(cur))) return true;
            ViewParent up = cur.getParent();
            cur = up instanceof View ? (View) up : null;
        }
        return false;
    }

    private static boolean underLocalPage(View v) {
        View cur = v;
        int guard = 0;
        while (cur != null && guard++ < 24) {
            if ("NearbySkyLightTouchEventFrameLayout".equals(cur.getClass().getSimpleName())) return true;
            ViewParent up = cur.getParent();
            cur = up instanceof View ? (View) up : null;
        }
        return false;
    }

    private static boolean pageContainsCouponRoot(View page) {
        View cur = page;
        int guard = 0;
        while (cur != null && guard++ < 20) {
            if ("0wNK".equals(cur.getClass().getSimpleName()) && cur.isShown()) return true;
            ViewParent up = cur.getParent();
            cur = up instanceof View ? (View) up : null;
        }
        return false;
    }

    private static String nameOf(View v) {
        try {
            if (v == null || v.getId() == View.NO_ID) return "";
            return v.getResources().getResourceEntryName(v.getId());
        } catch (Throwable t) {
            return "";
        }
    }
}
