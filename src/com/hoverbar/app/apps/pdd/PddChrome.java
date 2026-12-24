package com.hoverbar.app.apps.pdd;

import android.app.Activity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.TextView;

import com.hoverbar.app.Glass;


import java.util.ArrayList;
import java.util.WeakHashMap;

import static com.hoverbar.app.apps.pdd.PddChromeKit.*;

/**
 * 拼多多 的页面规则（0.2.0：从 LiquidTabHosts 拆出来的一家一份）。
 *
 * 只跟这一家的页面结构有关：底色留在哪一层、宿主把底栏高度当成什么占位、
 * 哪一页该把内容铺到屏底。玻璃怎么画、dock 长什么样、手势和点击转发都不在这里。
 * 改这家只动这个文件。
 */
public final class PddChrome {

    private PddChrome() {}

    // ------------------------------------------------------------------ ① 拼多多

    /**
     * 拼多多的底栏（PddTabView）外面是 MainFrameContainerView：
     * 底栏正上方有一条 1~2dp 的整宽 View，那是分隔线，也是「那条色带」的一部分 → 压掉。
     * 内容布局一个像素都不动（改高度/边距会让拼多多每页重排闪烁），
     * 只做压原生 chrome + 压分隔线 + 抬悬浮按钮。
     */
    public static void apply(Activity act, ViewGroup bar, int origBarH) {
        if (!bar.getClass().getName().endsWith(".PddTabView")) return;
        ViewParent pp = bar.getParent();
        if (!(pp instanceof ViewGroup)) return;
        ViewGroup frame = (ViewGroup) pp;
        if (!frame.getClass().getName().endsWith(".MainFrameContainerView")) return;

        suppressPddChrome(frame, bar);

        // 多多视频保留原生：底栏分隔线也不压（底色不去）。
        if (PddDock.videoPage()) {
            liftPddFloatingActions(act, bar, origBarH);
            return;
        }
        float d = act.getResources().getDisplayMetrics().density;
        int dividerMax = Math.max(1, (int) (2f * d));
        int fullW = (int) (frame.getWidth() * 0.95f);
        for (int i = 0; i < frame.getChildCount(); i++) {
            View sib = frame.getChildAt(i);
            if (sib == null || sib == bar) continue;
            if (sib.getWidth() <= 0 || sib.getWidth() < fullW) continue;
            // 分隔线：裸 View、1~2dp、正好在底栏上沿那一段 → 直接压掉（只压这一层，不碰内容）。
            if (sib.getClass() == View.class
                    && sib.getHeight() >= 1 && sib.getHeight() <= dividerMax
                    && sib.getTop() >= bar.getTop() - sib.getHeight()
                    && sib.getTop() <= bar.getBottom()) {
                if (sib.getAlpha() != 0f) sib.setAlpha(0f);
            }
        }

        liftPddFloatingActions(act, bar, origBarH);
    }

    /**
     * 拼多多底栏外壳压制（0.1.79）。
     *
     * 照 LiquidTab `PddNavigationState.suppressNativeChrome`：`PddTabView` 整棵 alpha 归零、
     * background / backgroundTintList / foreground 全摘；它外面那层 `MainFrameContainerView`
     * 和再上一层（宿主画「底栏这一条底色」的位置）的背景一起摘掉。
     *
     * 只摘像素（alpha / 背景），不动子 View、不动布局 —— 图标和点击都还是原生的。
     * 每一步只在第一次真正改动时打一条日志，下次看 log 就知道底色到底住在哪一层。
     */
    /** 0.1.85：外壳背景只说明一次，不再反复摘。 */
    private static boolean PDD_SHELL_STRIPPED = false;

    private static void suppressPddChrome(ViewGroup frame, ViewGroup bar) {
        try {
            if (bar.getAlpha() != 0f) {
                bar.setAlpha(0f);
                Glass.log("Dock:拼多多底栏 alpha 归零 " + bar.getClass().getSimpleName());
            }
            if (bar.getBackground() != null) {
                bar.setBackground(null);
                Glass.log("Dock:拼多多底栏背景已摘 " + bar.getClass().getSimpleName());
            }
            try {
                if (bar.getBackgroundTintList() != null) bar.setBackgroundTintList(null);
            } catch (Throwable ignored) {
            }
            try {
                if (bar.getForeground() != null) bar.setForeground(null);
            } catch (Throwable ignored) {
            }
            // 0.1.85（日志：`拼多多底栏外壳背景已摘 MainFrameContainerView` 每 1~3 秒重来一次）：
            // 外壳那两层不再动。
            //
            // 它是整页的大容器，宿主每隔一两秒就把自己的背景（#ff1a1a1a）写回来一次；
            // 我们一摘，这一层就 invalidate，整页跟着重绘 —— 用户看到的就是「一直在闪」，
            // 而且摘掉之后露出来的是页面白底，「底色」还会随宿主写回 / 我们摘掉来回变。
            // 这两层在玻璃背后，留着它反而是稳定的深色；压住底栏自己（alpha / 背景）就够了。
            if (!PDD_SHELL_STRIPPED) {
                PDD_SHELL_STRIPPED = true;
                Glass.log("Dock:拼多多外壳背景不再摘（改为保留，避免整页重绘）");
            }
        } catch (Throwable ignored) {
        }
    }

    // ---------------------------------------------------------- 悬浮按钮上抬

    /**
     * 右下角悬浮按钮上抬（首页「返回顶部」+ 个人中心右下角红色搜索钮，用户截图
     * 7989_8_gpgp：搜索钮被 Dock 盖住一半点不到）。
     *
     * 旧实现只缓存一个目标（先认到的返回顶部钮），切到个人中心后缓存还占着，
     * 搜索钮永远轮不到；且抬升目标是原生栏上沿，Dock 64dp 比原生栏高，
     * 抬完仍压在 Dock 上半截。改同陌陌逻辑：几何扫描全部悬浮按钮，
     * translationY 抬到 Dock 上沿上方 4dp，触摸跟随、不动原生布局；
     * 布局监听同帧扫描（切 tab 新按钮出现即抬，不先沉后跳）；
     * 不再命中的还原。滚动容器里的按钮是列表项，不碰。
     */
    private static final class FabState {
        final WeakHashMap<View, Float> lifted = new WeakHashMap<View, Float>();
        /** 漏认起始时刻：瞬时漏认不还原沉底（见 scanPddFabs 还原处）。 */
        final WeakHashMap<View, Long> missedSince = new WeakHashMap<View, Long>();
        /** 多多视频控件整组抬高记账（与悬浮钮分开，视频页只跑这一套）。 */
        final WeakHashMap<View, Float> videoLifted = new WeakHashMap<View, Float>();
        boolean layoutHooked;
        boolean preDrawHooked;
        /** 最近一轮选中格（绘制前 alpha 救援只认个人中心格 4）。 */
        int lastTab = -1;
        /** 首页按钮实际最终底边（格 3/4 双钮组对齐基准，用户 15:07：
         *  不知道是不是 4dp，反正和首页对齐）。-1=还没在首页量到。 */
        int homeBottom = -1;
        /** 量 homeBottom 时的原生栏上沿，栏位变了（旋转/分屏）旧值作废。 */
        int homeBarTop = -1;
        long diagSig = Long.MIN_VALUE;
        /** 格3/4 认不到双钮时的近失诊断（节流缓存，日志判卡在哪道判据）。 */
        String nearMiss = "";
        long nearMissAt = 0L;
    }

    private static final WeakHashMap<Activity, FabState> PDD_FAB =
            new WeakHashMap<Activity, FabState>();

    private static void liftPddFloatingActions(final Activity act, final ViewGroup bar,
                                               final int origBarH) {
        if (!bar.isAttachedToWindow()) return;
        FabState st = PDD_FAB.get(act);
        if (st == null) {
            st = new FabState();
            PDD_FAB.put(act, st);
        }
        scanPddFabs(act, bar, origBarH, st);
        if (!st.layoutHooked) {
            View decor = act.getWindow() == null ? null : act.getWindow().getDecorView();
            if (decor != null) {
                st.layoutHooked = true;
                final FabState fst = st;
                if (!st.preDrawHooked) {
                    st.preDrawHooked = true;
                    try {
                        decor.getViewTreeObserver().addOnPreDrawListener(
                                new android.view.ViewTreeObserver.OnPreDrawListener() {
                                    @Override public boolean onPreDraw() {
                                        // 点击动画把控件往上带时绘制前压回钉定位；
                                        // 只防上跑，宿主下沉隐藏不打架。
                                        for (java.util.Map.Entry<View, Float> e
                                                : new ArrayList<java.util.Map.Entry<View, Float>>(
                                                        fst.lifted.entrySet())) {
                                            View v = e.getKey();
                                            if (v != null && e.getValue() != null
                                                    && v.getTranslationY() < -e.getValue() - 2f) {
                                                v.setTranslationY(-e.getValue());
                                            }
                                            // 个人中心钮 alpha 被宿主/自家守卫反复压回：
                                            // 绘制前同帧救回，不等下一轮扫描（只格 4）。
                                            if (v != null && fst.lastTab == 4
                                                    && v.isAttachedToWindow()
                                                    && v.getAlpha() <= 0.02f) {
                                                if (PddSelfMask.masked(v)) {
                                                    PddSelfMask.restore(v);
                                                }
                                                if (v.getAlpha() <= 0.02f) v.setAlpha(1f);
                                            }
                                            if (v != null && fst.lastTab == 4
                                                    && v.isAttachedToWindow()) {
                                                // 祖先被压暗/INVISIBLE 时钮自身正常也看不见，
                                                // 绘制前同帧救祖先（只登记过的压暗+INVISIBLE）。
                                                ViewParent ap = v.getParent();
                                                int hops = 0;
                                                while (ap instanceof View && hops++ < 12) {
                                                    View av = (View) ap;
                                                    if (PddSelfMask.masked(av)) {
                                                        PddSelfMask.restore(av);
                                                        if (av.getAlpha() <= 0.02f) av.setAlpha(1f);
                                                    }
                                                    if (av.getVisibility() == View.INVISIBLE) {
                                                        av.setVisibility(View.VISIBLE);
                                                    }
                                                    ap = av.getParent();
                                                }
                                            }
                                        }
                                        for (java.util.Map.Entry<View, Float> e
                                                : new ArrayList<java.util.Map.Entry<View, Float>>(
                                                        fst.videoLifted.entrySet())) {
                                            View v = e.getKey();
                                            if (v != null && e.getValue() != null
                                                    && v.getTranslationY() < -e.getValue() - 2f) {
                                                v.setTranslationY(-e.getValue());
                                            }
                                        }
                                        return true;
                                    }
                                });
                    } catch (Throwable ignored) {
                    }
                }
                try {
                    decor.getViewTreeObserver().addOnGlobalLayoutListener(
                            new android.view.ViewTreeObserver.OnGlobalLayoutListener() {
                                @Override public void onGlobalLayout() {
                                    scanPddFabs(act, bar, origBarH, fst);
                                }
                            });
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private static void scanPddFabs(Activity act, ViewGroup bar, int origBarH, FabState st) {
        try {
            View decor = act.getWindow() == null ? null : act.getWindow().getDecorView();
            if (!(decor instanceof ViewGroup) || !bar.isAttachedToWindow()) return;
            ViewGroup root = (ViewGroup) decor;
            int rootW = root.getWidth();
            int rootH = root.getHeight();
            if (rootW <= 0 || rootH <= 0) return;
            float d = act.getResources().getDisplayMetrics().density;

            int[] barLoc = new int[2];
            bar.getLocationInWindow(barLoc);
            int barH = origBarH > 0 ? origBarH : bar.getHeight();
            if (barLoc[1] <= 0 || barH <= 0) return;
            // 原生底栏可能已被压成 0 高（让位）：此时 loc 是底栏底边不是上沿，
            // 直接套公式会把 Dock 上沿算低一个原栏高，搜索钮抬不够、仍被 Dock 压住
            // （淘宝结算栏/贴吧管理/京东结算栏踩过同一坑）。先按
            // 「底边 − 原栏高」还原原生栏上沿，再算 Dock 上沿
            // （Dock 64dp 高、与原生底栏同中心，IsoOverlay 同公式；栏高正常时等值）。
            int barTop = barLoc[1] + bar.getHeight() - barH;
            int dockTop = Glass.dockTop(act, decor, rootH, d,
                    barTop + (barH - (int) (64f * d)) / 2);
            // 几何误算轮次不扫、不还原（日志 14:22:23 dockTop=1475 半屏误算，
            // 量被封顶 390px 把按钮抬飞；dockTop 还在 2473/2538 间跳）。
            // 误算时保持上一轮抬高位，等几何可信再扫。
            if (barTop < rootH * 0.6f || dockTop < rootH * 0.6f
                    || barTop > rootH || dockTop > rootH) return;
            // 恢复原生位置（用户 2026-12-20 14:29 三图原生界面）：按钮底边
            // 停原生底栏上沿上方 4dp（原生图量测间隙约 4dp），不再停
            // Dock 上沿上方 4dp——Dock 比原生栏高一截，旧目标比原生位
            // 高约 23px（目标 2460 vs 原生约 2483，barTop=2496）。
            int targetBottom = barTop - (int) (4f * d);
            // 三页按钮分开判（用户 2026-12-21 13:04：首页没问题不动、
            // 消息太高、个人中心不见）：首页格 0 保持原成组口径一个像素
            // 不动；聊天格 3 / 个人中心格 4 才走逐颗封顶与救援。
            int pddTab = selectedPddTab(bar);
            // 格 3/4 目标线不写死 4dp（用户 15:07：不知道是不是 4dp，
            // 反正和首页对齐）：以首页按钮实际最终底边为基准，首页
            // 量到过就用实测值；还没量到（冷启动直进聊天/个人中心）
            // 才用上面公式兜底，进过首页后自动切实测。首页本身目标
            // 不变、一个像素不动。
            String targetSrc = "公式兜底";
            // 格3/4 公式兜底不能用原生栏上沿-4dp：日志 20:49 首页钮
            // 本轮没出现、homeBottom=-1，兜底目标 2483 比首页实测位
            // 2457 低 26px、压进 Dock 上沿以下，就是老样子。兜底改
            // Dock 上沿-4dp（2460，与首页实测差 3px）；首页格0 目标
            // 不变。进过首页量到实测后仍优先实测。
            if (pddTab == 3 || pddTab == 4) {
                targetBottom = dockTop - (int) (4f * d);
                targetSrc = "公式兜底(Dock上沿-4dp)";
            }
            // 首页基准只认可信值：偏离公式目标 24dp 以上多半是首页只认到
            // 上钮/误认元素量出的高位基准，聊天会跟着变高（18:37），弃用走公式。
            if ((pddTab == 3 || pddTab == 4) && st.homeBottom > 0
                    && Math.abs(st.homeBarTop - barTop) <= 2
                    && st.homeBottom >= targetBottom - (int) (24f * d)
                    && st.homeBottom <= barTop + (int) (8f * d)) {
                targetBottom = st.homeBottom;
                targetSrc = "首页实测";
            }
            st.lastTab = pddTab;
            int maxLift = (int) (120f * d);

            // 多多视频页控件（右侧操作栏/文案/进度条）整组抬高单独一套：
            // 悬浮钮扫描只认右下 1~2 颗、逐颗算量，翻页时量在日志里
            // 0~388px 乱跳（22:14~22:15），控件相对位置被拆散、没到原位。
            // 视频页只跑整组那套，悬浮钮记账先还原防双重上抬；离开视频页
            // 反过来还原视频记账，悬浮钮照常。
            if (PddDock.videoPage()) {
                // 多多视频整页恢复原生（用户 2026-12-20 21:05）：
                // 内容铺满屏底（PddDock.restoreContentInset）盖住
                // 父容器灰黑带，底部控件层整组上移 reserve 回原生
                // 位（评论栏/文案/右侧栏/进度条相对位置不变）。
                // 悬浮钮记账还原防双重位移。采样不动。
                restoreLifts(st.lifted, null);
                scanPddVideoControls(bar, origBarH, st, root, rootW, rootH,
                        barTop, d);
                return;
            }
            restoreLifts(st.videoLifted, null);

            // 深树优先：悬浮钮埋在 RN/页面容器深层，广度优先
            // 4000 上限常在浅层耗尽、钮根本没扫到（三界面按钮
            // 时有时无、日志上抬 0/1/2 横跳）。DFS 先到深层，
            // 上限 8000。
            java.util.ArrayDeque<View> stack = new java.util.ArrayDeque<View>();
            stack.add(root);
            java.util.HashSet<View> matched = new java.util.HashSet<View>();
            java.util.ArrayList<View> cands = new java.util.ArrayList<View>();
            int visited = 0;
            while (!stack.isEmpty() && visited++ < 8000) {
                View v = stack.pollLast();
                if (v == null || v == bar) continue;
                // 格3/4 剪 GONE 子树：pager 邻页/已藏页的整棵树不进预算，
                // 深层双钮才扫得到（旧日志格4 候选空、量=0）；GONE 层里的
                // 钮本就不可见、救援口径也不碰 GONE。首页格0 扫描口径不动。
                if ((pddTab == 3 || pddTab == 4) && v != root
                        && v.getVisibility() == View.GONE) continue;
                // 自家玻璃层整棵跳过（同视频控件扫描口径）：DFS 从
                // decor 末子层先钻，玻璃层 Compose 树能把 8000 上限
                // 烧完，宿主深层悬浮钮根本扫不到，上抬 0/1/2 横跳。
                if (v.getClass().getName().startsWith("com.hoverbar.app")) {
                    continue;
                }
                if (isPddFab(v, root, rootW, rootH, barTop, d, st, pddTab)) {
                    cands.add(v);
                    continue; // 最外层已认，子树不再入栈防双重上抬
                }
                if (v instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) v;
                    for (int i = 0; i < g.getChildCount(); i++) stack.add(g.getChildAt(i));
                }
            }
            // 单次实测（同番茄/IG 合并法）：原始底边 = 当前底边 − 自身
            // translationY，与记账无关、绝对设定、幂等。旧法用记账 prev
            // 还原，宿主把 translationY 清零（重排/回收）后原始底边被算高
            // 一个 prev，抬升量棘轮式叠加——个人中心搜索钮越抬越高就是它。
            int n = cands.size();
            int[] rawL = new int[n];
            int[] rawT = new int[n];
            int[] rawB = new int[n];
            // 格3/4 可见底边：候选是装钮的容器（聊天202px/个人中心
            // 150px），容器底边与看得见的钮底边隔一层内边距（日志
            // 13:54 个人中心内层真钮底边比容器高13px）。对齐容器
            // 等于把可见钮抬高这层内边距、与首页对不齐。格3/4 组量
            // 改用可见底边；首页候选本身就是真钮、口径一个像素不动。
            int[] effB = new int[n];
            int[] insetB = new int[n];
            for (int i = 0; i < n; i++) {
                View v = cands.get(i);
                int[] loc = new int[2];
                v.getLocationInWindow(loc);
                rawL[i] = loc[0];
                rawB[i] = loc[1] + v.getHeight() - Math.round(v.getTranslationY());
                rawT[i] = rawB[i] - v.getHeight();
                insetB[i] = (pddTab == 3 || pddTab == 4)
                        ? visibleBottomInset(v, d) : 0;
                effB[i] = rawB[i] - insetB[i];
            }
            // 聊天页搜索+回顶部是上下叠着的两个钮：逐个抬到同一目标底边会
            // 叠成一颗。只把横向重叠且纵向相邻（间距 ≤32dp）的候选成组，
            // 同量上抬（取组内最下底边需要的量），间距不变、最下那颗底边
            // 停目标线（格3/4 对齐首页按钮实际底边）。纵向不相邻的横向重叠候选各自实测，
            // 不被更低的候选带得过高。固定高度无升起过程。
            boolean[] labeledCand = new boolean[n];
            for (int i = 0; i < n; i++) {
                labeledCand[i] = hasFabLabel(cands.get(i))
                        || hasFabLabelDeep(cands.get(i));
            }
            boolean[] done = new boolean[n];
            int[] appliedLift = new int[n];
            int maxApplied = 0;
            for (int i = 0; i < n; i++) {
                if (done[i]) continue;
                java.util.ArrayList<Integer> group = new java.util.ArrayList<Integer>();
                group.add(i);
                done[i] = true;
                for (int gi = 0; gi < group.size(); gi++) {
                    int a = group.get(gi);
                    for (int j = 0; j < n; j++) {
                        if (done[j]) continue;
                        boolean overlapX = rawL[j] < rawL[a] + cands.get(a).getWidth()
                                && rawL[a] < rawL[j] + cands.get(j).getWidth();
                        int gapY = Math.max(rawT[j] - rawB[a], rawT[a] - rawB[j]);
                        // 成组收紧：中心横向接近且间距 ≤20dp 才同量
                        // 上抬。旧 32dp+任意重叠会把误认的低元素
                        // （底边 2772）跟真钮成组，真钮被多抬一截
                        // 没到原生位置（消息界面）。
                        int centerGap = Math.abs((rawL[j] + cands.get(j).getWidth() / 2)
                                - (rawL[a] + cands.get(a).getWidth() / 2));
                        // 格3/4 双钮间距可能大于 20dp：不成组时两颗各自
                        // 钉同一目标底边、间距被压没重叠（聊天双钮重叠
                        // 的一条确定路）。这两格放宽到间距 64dp，但要
                        // 中心几乎同列（≤12dp）且带语义或尺寸相近，
                        // 防把无关低元素收进组带偏；首页成组口径不动。
                        boolean pair34 = (pddTab == 3 || pddTab == 4)
                                && gapY <= (int) (64f * d)
                                && centerGap <= (int) (12f * d)
                                && (labeledCand[a] || labeledCand[j]
                                        || Math.max(cands.get(a).getWidth(),
                                                cands.get(j).getWidth())
                                                <= Math.min(cands.get(a).getWidth(),
                                                        cands.get(j).getWidth()) * 3 / 2);
                        if (overlapX && ((gapY <= (int) (20f * d)
                                && centerGap <= (int) (24f * d)) || pair34)) {
                            done[j] = true;
                            group.add(j);
                        }
                    }
                }
                int lift = Integer.MIN_VALUE;
                for (int idx : group) lift = Math.max(lift,
                        ((pddTab == 3 || pddTab == 4) ? effB[idx] : rawB[idx])
                                - targetBottom);
                if (pddTab != 3 && pddTab != 4) lift = Math.max(0, lift);
                if (lift > maxLift) lift = maxLift;
                // 格 3/4 逐颗钉位不走成组门槛：已在目标线以上的钮
                // 成组量也可能 <4dp，旧门槛直接跳过、钮停在太高处。
                if (pddTab != 3 && pddTab != 4
                        && lift < (int) (4f * d)) continue;
                for (int idx : group) {
                    View v = cands.get(idx);
                    // 聊天/个人中心逐颗封顶（用户 13:04 消息太高）：成组同量
                    // 把上钮带过目标线（日志聊天组量 211px、上钮底边被带到
                    // 2326，目标线 2483）。这两页每颗最多抬到自己底边停
                    // 目标线，不被组内更低的候选带高；首页格 0 不走这条，
                    // 原成组量不变。
                    int candLift = lift;
                    if (pddTab == 3 || pddTab == 4) {
                        // 整组同量绝对钉位（0.2.61 真机：逐颗钉同一底边把
                        // 上下双钮间距压没、重叠成一颗，个人中心只露半截、
                        // 聊天双钮高且重叠）。组量=组内最下自然底边-目标线（首页按钮实际底边），
                        // 正负都钉（太高拉回、太低抬起），每颗同量位移，
                        // 原生上下间距不变，底钮底边停目标线、上钮不重叠。
                        // 组量封顶与首页同为 120dp：旧 80dp 小于首页
                        // 实测组量 289px（d≈3.25 时 80dp=260px），格3/4
                        // 底钮被封顶截住、底边停目标线下约 29px，
                        // 正是半截/对不齐首页。误认低元素靠成组判据
                        // （同列+语义/尺寸相近）挡，不靠截断真组量。
                        int cap34 = maxLift;
                        candLift = Math.max(-cap34, Math.min(cap34, lift));
                        // 只认到一颗小钮时不许往下拉：认到的是上钮、
                        // 下钮漏认时负量会把上钮拉到下钮位置重叠。
                        // 成组（≥2）或双钮容器（高>96dp）才许负量
                        // 整组同步拉回对齐首页。
                        if (group.size() == 1 && candLift < 0
                                && v.getHeight() <= 96f * d) {
                            candLift = 0;
                        }
                    } else if (candLift < (int) (4f * d)) {
                        continue;
                    }
                    appliedLift[idx] = candLift;
                    maxApplied = Math.max(maxApplied, Math.abs(candLift));
                    // 绝对设定恒钉目标线。旧条件 ty <= -lift+24dp 在 ty=0
                    // （原生位）时恒假，量算出来却从没写进 translationY，
                    // 控件一直停在原生位被 Dock 压着（日志量一直在变、
                    // 位置没动）。只有宿主明显下沉隐藏（ty 正向 >24dp）
                    // 才不硬拽回，记账保留待其回来；点击小位移直接压回。
                    if (v.getTranslationY() <= 24f * d) {
                        // 守卫登记（第7项）：抬高位移登记；宿主明显下沉
                        // 隐藏（ty>24dp）时注销放行，回来扫描重新登记。
                        PddLayoutGuard.ownTranslationY(v, 0f, -candLift);
                        if (v.getTranslationY() != -candLift) {
                            v.setTranslationY(-candLift);
                        }
                    } else {
                        PddLayoutGuard.release(v, PddLayoutGuard.TRANSLATION_Y);
                    }
                    if (pddTab == 4) {
                        // 个人中心不见（用户 13:04，日志 13:06 格=4 认到
                        // 同一组 ShadowFrameLayout 却看不见）：认到却被
                        // 内容/Dock 层级盖住或 alpha 被自家压住。只在
                        // 个人中心页把认到的钮提回父容器最上层、被自家
                        // 压过的 alpha 还原，不动首页/聊天层级。
                        try {
                            if (PddSelfMask.masked(v)) PddSelfMask.restore(v);
                            if (v.getAlpha() <= 0.02f) v.setAlpha(1f);
                            if (v.getVisibility() == View.INVISIBLE) {
                                v.setVisibility(View.VISIBLE);
                            }
                            // 祖先被自家压暗时钮自身 alpha=1 也看不见：
                            // 只还原登记过的祖先，不碰宿主自己藏的层。
                            ViewParent ap = v.getParent();
                            int hops = 0;
                            while (ap instanceof View && ap != root && hops++ < 12) {
                                View av = (View) ap;
                                if (PddSelfMask.masked(av)) {
                                    PddSelfMask.restore(av);
                                    if (av.getAlpha() <= 0.02f) av.setAlpha(1f);
                                }
                                ap = av.getParent();
                            }
                            bringToFrontIfNeeded(v);
                        } catch (Throwable ignored) {
                        }
                    }
                    if (pddTab == 3 || pddTab == 4) {
                        // 父级裁剪半截（0.2.61 个人中心搜索钮只露半截）：
                        // 钮 translationY 抬出父容器边界后被 clipChildren/
                        // clipToPadding 切掉。只放开祖先裁剪、提层，不改
                        // 布局尺寸，整颗完整显示可点。
                        try {
                            ViewParent cp = v.getParent();
                            int chops = 0;
                            while (cp instanceof ViewGroup && cp != root
                                    && chops++ < 12) {
                                ViewGroup cg = (ViewGroup) cp;
                                cg.setClipChildren(false);
                                cg.setClipToPadding(false);
                                cp = cg.getParent();
                            }
                            bringToFrontIfNeeded(v);
                        } catch (Throwable ignored) {
                        }
                    }
                    st.lifted.put(v, (float) candLift);
                    matched.add(v);
                }
            }
            // 首页实测基准：格 0 本轮认到的按钮里最下那颗的实际最终
            // 底边（自然底边-已施加位移；没抬的位移 0 就是原生底边）。
            // 只记录不改首页任何量，格 3/4 下一轮起对齐这个底边。
            if (pddTab == 0 && n > 0) {
                int lowest = -1;
                for (int i = 0; i < n; i++) {
                    int fin = rawB[i] - appliedLift[i];
                    // 只记真抬过或本就贴目标线的候选，且最终底边在
                    // 公式目标附近；只认到上钮/没抬的候选底边偏高，
                    // 记了会把聊天/个人中心基准带高。
                    if ((appliedLift[i] > 0
                            || Math.abs(rawB[i] - targetBottom) <= (int) (8f * d))
                            && fin >= targetBottom - (int) (24f * d)
                            && fin <= barTop + (int) (8f * d)) {
                        lowest = Math.max(lowest, fin);
                    }
                }
                if (lowest > 0) {
                    st.homeBottom = lowest;
                    st.homeBarTop = barTop;
                }
            }
            // 不再命中的还原；宿主自己写过 translationY 的不碰。
            // 但瞬时漏认不立刻还原：日志里上抬=0/1/2 每秒反复横跳，
            // 一漏认就还原，按钮沉回内容铺底后的原始底边（2694~2772）
            // 藏到 Dock 后面，就是用户报的个人中心按钮消失。漏认先
            // 保持抬高位 3 秒，仍漏认且已脱离窗口才还原；挂在窗口上
            // 的保持不沉（切格回来还在原位，宿主隐藏时也不打架）。
            long nowMs = android.os.SystemClock.uptimeMillis();
            java.util.HashSet<View> keep = new java.util.HashSet<View>(matched);
            for (View v : new ArrayList<View>(st.lifted.keySet())) {
                if (v == null || matched.contains(v)) {
                    if (v != null) st.missedSince.remove(v);
                    continue;
                }
                Long since = st.missedSince.get(v);
                if (since == null) {
                    st.missedSince.put(v, nowMs);
                    since = nowMs;
                }
                if (v.isAttachedToWindow() || nowMs - since < 3000L) keep.add(v);
                else st.missedSince.remove(v);
            }
            restoreLifts(st.lifted, keep);
            StringBuilder candInfo = new StringBuilder();
            for (int i = 0; i < n; i++) {
                View cv = cands.get(i);
                candInfo.append(' ').append(cv.getClass().getSimpleName())
                        .append('[').append(fabLabelName(cv)).append(']')
                        .append('@').append(rawL[i]).append(',').append(rawB[i])
                        .append(' ').append(cv.getWidth()).append('x')
                        .append(cv.getHeight())
                        .append(" a=").append(cv.getAlpha())
                        .append(" ty=").append(Math.round(cv.getTranslationY()))
                        .append(" vis=").append(cv.getVisibility())
                        .append(" 抬=").append(appliedLift[i])
                        .append(" 底=").append(rawB[i] - appliedLift[i])
                        .append(" 可见底=").append(effB[i] - appliedLift[i])
                        .append(" 内边距=").append(insetB[i])
                        .append(" 父底=").append(parentBottom(cv))
                        .append(" 裁=").append(parentClips(cv))
                        .append(" 祖a=").append(ancestorAlpha(cv))
                        .append(" 祖vis=").append(ancestorVis(cv));
            }
            // 格3/4 认不到双钮（<2）时附近失名单：右下钮量级但被
            // 判据淘汰的视图类/尺寸/位置/alpha/可见/可点/父类，
            // 下份日志直接判卡在哪道判据，不再只有「候选空」。
            String nearMiss = "";
            if ((pddTab == 3 || pddTab == 4) && matched.size() < 2) {
                long nowNm = android.os.SystemClock.uptimeMillis();
                if (nowNm - st.nearMissAt >= 2000L) {
                    st.nearMissAt = nowNm;
                    st.nearMiss = fabNearMiss(root, bar, rootW, rootH, d);
                }
                nearMiss = st.nearMiss;
            }
            long sig = matched.size() * 100000L + maxApplied * 10L + pddTab
                    + targetBottom * 131L + targetSrc.hashCode()
                    + candInfo.toString().hashCode() + nearMiss.hashCode()
                    + (visited >= 8000 ? 1 : 0);
            if (sig != st.diagSig) {
                st.diagSig = sig;
                Glass.log("Dock:拼多多悬浮按钮上抬=" + matched.size()
                        + " 格=" + pddTab
                        + " 量=" + maxApplied + "px 目标底边=" + targetBottom
                        + " 目标来源=" + targetSrc + " 首页底边=" + st.homeBottom
                        + " dockTop=" + dockTop + " barTop=" + barTop
                        + " 扫=" + visited + (visited >= 8000 ? "(预算耗尽)" : "")
                        + " 候选" + candInfo
                        + (nearMiss.isEmpty() ? "" : " 近失" + nearMiss));
                if (matched.size() > 0) {
                    com.hoverbar.app.Evidence.ok("抬高", 0L, "hook:raise",
                            "拼多多悬浮按钮上抬=" + matched.size() + " 格=" + pddTab
                                    + " 目标底边=" + targetBottom
                                    + " 目标来源=" + targetSrc
                                    + " 明细=" + candInfo.toString().trim());
                }
            }
        } catch (Throwable ignored) {
        }
    }

    /**
     * 多多视频底部控件层整组回原生位：内容铺满屏底后，锚在内容
     * 底边的控件层（评论栏/文案/右侧操作栏/进度条）会沉进原生
     * 底栏带一个 reserve；把沉进带内的最外层控件层统一上移
     * reserve，相对位置不变、底边停回原生位。判据认几何+语义：
     * 顶在屏下半、底沉进底栏带、含可点或文字、不含视频面
     * （Surface/Texture 的容器是画面本身，永不抬）、自家玻璃层
     * 不碰。没沉（冷启动直进、宿主自己已留占位）就不抬，自校准。
     * 固定量、出现即在原生位；绘制前守卫已钉 videoLifted 防上跑。
     */
    private static void scanPddVideoControls(ViewGroup bar, int origBarH,
            FabState st, ViewGroup root, int rootW, int rootH,
            int barTop, float d) {
        int reserve = origBarH > 0 ? origBarH : bar.getHeight();
        if (reserve <= 0) return;
        java.util.ArrayDeque<View> stack = new java.util.ArrayDeque<View>();
        stack.add(root);
        java.util.HashSet<View> matched = new java.util.HashSet<View>();
        int visited = 0;
        while (!stack.isEmpty() && visited++ < 6000) {
            View v = stack.poll();
            if (v == null || v == bar) continue;
            String cn = v.getClass().getName();
            if (cn.startsWith("com.hoverbar.app")) continue;
            if (isPddVideoControlLayer(v, rootW, rootH, barTop, d)) {
                PddLayoutGuard.ownTranslationY(v, 0f, -reserve);
                if (v.getTranslationY() != -reserve) {
                    v.setTranslationY(-reserve);
                }
                st.videoLifted.put(v, (float) reserve);
                matched.add(v);
                continue;
            }
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) {
                    stack.add(g.getChildAt(i));
                }
            }
        }
        // 不再命中的只还原已脱离窗口的（翻页新层进来、旧层回收）；
        // 还挂在窗口上的保持原生位不沉，离开视频页整组还原。
        java.util.HashSet<View> keep = new java.util.HashSet<View>(matched);
        for (View v : new ArrayList<View>(st.videoLifted.keySet())) {
            if (v != null && v.isAttachedToWindow()) keep.add(v);
        }
        restoreLifts(st.videoLifted, keep);
        long sig = matched.size() * 100000L + reserve;
        if (sig != st.diagSig) {
            st.diagSig = sig;
            StringBuilder names = new StringBuilder();
            for (View v : matched) {
                if (names.length() > 0) names.append('/');
                names.append(v.getClass().getSimpleName());
            }
            Glass.log("Dock:拼多多视频控件回原生位 层=" + matched.size()
                    + " 量=" + reserve + "px barTop=" + barTop
                    + " 类=" + names);
        }
    }

    /** 沉进底栏带的底部控件层（评论栏/文案/右侧栏/进度条）。 */
    private static boolean isPddVideoControlLayer(View v, int rootW,
            int rootH, int barTop, float d) {
        if (!v.isShown() || v.getAlpha() <= 0.02f) return false;
        int w = v.getWidth();
        int h = v.getHeight();
        if (w < 36f * d || h < 2f * d) return false;
        if (h > rootH * 0.55f) return false;
        int[] loc = new int[2];
        v.getLocationInWindow(loc);
        int rawBottom = loc[1] + h - Math.round(v.getTranslationY());
        int rawTop = rawBottom - h;
        if (rawTop < rootH * 0.42f) return false;
        if (rawBottom <= barTop + 16f * d) return false;
        if (rawBottom > rootH + 24f * d) return false;
        // 全宽薄进度条无文字无可点也认。
        boolean progress = h <= 6f * d && w >= rootW * 0.8f;
        // 子树查：含视频面的是画面容器不抬（往下找控件层）；
        // 含可点/文字的才是控件层，纯渐变遮罩不抬（留着盖画面）。
        boolean hasControl = progress;
        java.util.ArrayDeque<View> stack = new java.util.ArrayDeque<View>();
        stack.add(v);
        int visited = 0;
        while (!stack.isEmpty() && visited++ < 256) {
            View u = stack.poll();
            if (u == null) continue;
            String cn = u.getClass().getName();
            if (cn.contains("SurfaceView") || cn.contains("TextureView")) {
                return false;
            }
            if (u.isClickable()) hasControl = true;
            if (u instanceof TextView) {
                CharSequence t = ((TextView) u).getText();
                CharSequence hint = ((TextView) u).getHint();
                if ((t != null && t.length() > 0)
                        || (hint != null && hint.length() > 0)) {
                    hasControl = true;
                }
            }
            if (u.getContentDescription() != null
                    && u.getContentDescription().length() > 0) {
                hasControl = true;
            }
            if (u instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) u;
                for (int i = 0; i < g.getChildCount(); i++) {
                    stack.add(g.getChildAt(i));
                }
            }
        }
        return hasControl;
    }

    /** 还原记账里的抬高（matched 里的保留）；只摘自己那份量，宿主偏移保留。 */
    private static void restoreLifts(WeakHashMap<View, Float> map,
                                     java.util.HashSet<View> matched) {
        for (View v : new ArrayList<View>(map.keySet())) {
            if (v == null || (matched != null && matched.contains(v))) continue;
            Float lift = map.remove(v);
            PddLayoutGuard.release(v, PddLayoutGuard.TRANSLATION_Y);
            if (lift != null && v.getTranslationY() != 0f) {
                v.setTranslationY(v.getTranslationY() + lift.floatValue());
            }
        }
    }

    private static int parentBottom(View v) {
        try {
            ViewParent p = v.getParent();
            if (p instanceof View) {
                int[] loc = new int[2];
                ((View) p).getLocationInWindow(loc);
                return loc[1] + ((View) p).getHeight();
            }
        } catch (Throwable ignored) {
        }
        return -1;
    }

    private static float ancestorAlpha(View v) {
        float m = 1f;
        try {
            ViewParent p = v.getParent();
            int hops = 0;
            while (p instanceof View && hops++ < 12) {
                m = Math.min(m, ((View) p).getAlpha());
                p = ((View) p).getParent();
            }
        } catch (Throwable ignored) {
        }
        return m;
    }

    private static int ancestorVis(View v) {
        int worst = View.VISIBLE;
        try {
            ViewParent p = v.getParent();
            int hops = 0;
            while (p instanceof View && hops++ < 12) {
                int vis = ((View) p).getVisibility();
                if (vis == View.GONE) return vis;
                if (vis == View.INVISIBLE) worst = vis;
                p = ((View) p).getParent();
            }
        } catch (Throwable ignored) {
        }
        return worst;
    }

    private static int parentClips(View v) {
        int n = 0;
        try {
            ViewParent p = v.getParent();
            int hops = 0;
            while (p instanceof ViewGroup && hops++ < 12) {
                ViewGroup g = (ViewGroup) p;
                if (g.getClipChildren() || g.getClipToPadding()) n++;
                p = g.getParent();
            }
        } catch (Throwable ignored) {
        }
        return n;
    }

    /** 格3/4 近失诊断：右下区域钮量级视图（不论 shown/alpha），上限 6 条。 */
    private static String fabNearMiss(ViewGroup root, ViewGroup bar,
                                      int rootW, int rootH, float d) {
        StringBuilder out = new StringBuilder();
        try {
            java.util.ArrayDeque<View> stack = new java.util.ArrayDeque<View>();
            stack.add(root);
            int visited = 0;
            int shown = 0;
            int[] loc = new int[2];
            while (!stack.isEmpty() && visited++ < 8000 && shown < 6) {
                View v = stack.pollLast();
                if (v == null || v == bar) continue;
                if (v.getClass().getName().startsWith("com.hoverbar.app")) continue;
                if (v != root && v.getVisibility() == View.GONE) continue;
                if (v instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) v;
                    for (int i = 0; i < g.getChildCount(); i++) stack.add(g.getChildAt(i));
                }
                int w = v.getWidth(), h = v.getHeight();
                if (w < 24f * d || w > 220f * d || h < 24f * d || h > 240f * d) continue;
                v.getLocationInWindow(loc);
                if (loc[0] + w * 0.5f < rootW * 0.72f) continue;
                if (loc[1] + h < rootH * 0.6f) continue;
                if (!v.isClickable() && !hasFabLabel(v) && !hasFabLabelDeep(v)
                        && v.getAlpha() > 0.02f) continue;
                ViewParent par = v.getParent();
                out.append(' ').append(v.getClass().getSimpleName())
                        .append('[').append(fabLabelName(v)).append(']')
                        .append(' ').append(w).append('x').append(h)
                        .append('@').append(loc[0]).append(',').append(loc[1] + h)
                        .append(" a=").append(v.getAlpha())
                        .append(" vis=").append(v.getVisibility())
                        .append(" shown=").append(v.isShown() ? 1 : 0)
                        .append(" click=").append(v.isClickable() ? 1 : 0)
                        .append(" 父=").append(par instanceof View
                                ? ((View) par).getClass().getSimpleName() : "无");
                shown++;
            }
            if (shown == 0) out.append(" 无右下钮量级视图 扫=").append(visited);
        } catch (Throwable ignored) {
        }
        return out.toString();
    }


    /** 只在不是父容器最上层时才提层：每轮扫描无条件 bringToFront
     *  会触发父容器重排、与布局监听互相喂养白烧主线程。 */
    private static void bringToFrontIfNeeded(View v) {
        ViewParent par = v.getParent();
        if (par instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) par;
            if (g.getChildCount() > 0
                    && g.getChildAt(g.getChildCount() - 1) == v) return;
        }
        v.bringToFront();
    }

    /** 容器底边与里面可见真钮底边的差（内边距）：向下找最深一层
     *  可见、钮量级、带图或可点的内层视图，量它的底边。量不到或
     *  差值离谱（>20dp）就返回 0 保持旧口径，不猜。只给格3/4 用。 */
    private static int visibleBottomInset(View cand, float d) {
        try {
            if (!(cand instanceof ViewGroup)) return 0;
            int[] cloc = new int[2];
            cand.getLocationInWindow(cloc);
            int candBottom = cloc[1] + cand.getHeight()
                    - Math.round(cand.getTranslationY());
            int bestBottom = -1;
            java.util.ArrayDeque<View> stack = new java.util.ArrayDeque<View>();
            ViewGroup cg = (ViewGroup) cand;
            for (int i = 0; i < cg.getChildCount(); i++) stack.add(cg.getChildAt(i));
            int visited = 0;
            while (!stack.isEmpty() && visited++ < 200) {
                View v = stack.pollLast();
                if (v == null || v.getVisibility() != View.VISIBLE
                        || v.getAlpha() <= 0.02f) continue;
                int w = v.getWidth();
                int h = v.getHeight();
                boolean btnSize = w >= 24f * d && w <= 96f * d
                        && h >= 24f * d && h <= 96f * d;
                boolean hasVisual = v.isClickable()
                        || v instanceof android.widget.ImageView
                        || v.getBackground() != null;
                if (btnSize && hasVisual) {
                    int[] loc = new int[2];
                    v.getLocationInWindow(loc);
                    int b = loc[1] + h - Math.round(cand.getTranslationY());
                    if (b <= candBottom && b > bestBottom) bestBottom = b;
                }
                if (v instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) v;
                    for (int i = 0; i < g.getChildCount(); i++) {
                        stack.add(g.getChildAt(i));
                    }
                }
            }
            if (bestBottom < 0) return 0;
            int inset = candBottom - bestBottom;
            if (inset < 0 || inset > 20f * d) return 0;
            return inset;
        } catch (Throwable ignored) {
            return 0;
        }
    }

    /** 右下悬浮按钮几何判据（返回顶部圆钮 / 个人中心红色搜索钮同量级）。
     *  参数 dockTop 实传原生栏上沿 barTop（调用处），底边门槛按它算。 */
    private static boolean isPddFab(View v, ViewGroup root, int rootW, int rootH,
                                    int dockTop, float d, FabState st, int pddTab) {
        // 个人中心钮先救再判（0.2.60 救援在认到之后，alpha/可见性被压
        // 时根本认不到、救援永远轮不到）：格 4 右下钮量级且带语义/
        // 可点/被自家登记压过，就先还原 alpha 与 INVISIBLE 再走判据。
        if (pddTab == 4 && (v.getAlpha() <= 0.02f
                || v.getVisibility() == View.INVISIBLE
                || !v.isShown())) {
            int aw = v.getWidth();
            int ah = v.getHeight();
            int[] aloc = new int[2];
            v.getLocationInWindow(aloc);
            boolean fabGeo = aw >= 32f * d && aw <= 200f * d
                    && ah >= 32f * d && ah <= 220f * d
                    && aloc[0] + aw * 0.5f >= rootW * 0.72f
                    && aloc[1] + ah > rootH * 0.6f;
            if (fabGeo && (PddSelfMask.masked(v) || v.isClickable()
                    || hasFabLabel(v) || hasFabLabelDeep(v))) {
                if (PddSelfMask.masked(v)) PddSelfMask.restore(v);
                if (v.getAlpha() <= 0.02f) v.setAlpha(1f);
                if (v.getVisibility() == View.INVISIBLE) {
                    v.setVisibility(View.VISIBLE);
                }
                // 祖先压暗/INVISIBLE 先救再判：旧救援只救钮自身，
                // 祖先被压时 isShown=false 在判据前就被淘汰、救援轮不到
                // （18:37 个人中心又不见推断路）。只救登记压暗与
                // INVISIBLE 祖先，不碰宿主 GONE 藏的层。
                ViewParent ap = v.getParent();
                int hops = 0;
                while (ap instanceof View && ap != root && hops++ < 12) {
                    View av = (View) ap;
                    if (PddSelfMask.masked(av)) {
                        PddSelfMask.restore(av);
                        if (av.getAlpha() <= 0.02f) av.setAlpha(1f);
                    }
                    if (av.getVisibility() == View.INVISIBLE) {
                        av.setVisibility(View.VISIBLE);
                    }
                    ap = av.getParent();
                }
            }
        }
        if (!v.isShown()) return false;
        if (v.getAlpha() <= 0.02f) {
            // 被自家清扫误压 alpha 的悬浮钮救援还原（个人中心按钮消失
            // 的另一条路：压掉后判据 alpha<=0.02 永远认不回来）。
            // 旧版只救带搜索/顶部语义的，个人中心红钮是纯图标
            // 无文字无描述，永远救不回来。放宽：被自家登记压过
            // （masked）+ 右下几何 + 钮量级尺寸就救，底栏子树
            // 不进扫描、色带宽度超限不救。
            int aw = v.getWidth();
            int ah = v.getHeight();
            int[] aloc = new int[2];
            v.getLocationInWindow(aloc);
            boolean fabGeo = aw >= 32f * d && aw <= 160f * d
                    && ah >= 32f * d && ah <= 180f * d
                    && aloc[0] + aw * 0.5f >= rootW * 0.72f
                    && aloc[1] + ah > rootH * 0.6f;
            if (fabGeo && PddSelfMask.masked(v)
                    && (PddSelfMask.effectiveAlpha(v) > 0.02f
                    // 个人中心页放宽（用户 13:04 个人中心不见）：被自家
                    // 压过就救，原值也被记成 0 时旧条件永远救不回来；
                    // 只限格 4，首页判据不变。还原后仍透明的在抬高处
                    // 只对格 4 补 alpha。
                    || pddTab == 4)) {
                PddSelfMask.restore(v);
            } else if ((hasFabLabel(v) || hasFabLabelDeep(v))
                    && PddSelfMask.effectiveAlpha(v) > 0.02f) {
                PddSelfMask.restore(v);
            } else {
                return false;
            }
        }
        int w = v.getWidth();
        int h = v.getHeight();
        boolean labeledEarly = hasFabLabel(v) || hasFabLabelDeep(v);
        if (w < 32f * d || w > (labeledEarly ? 160f : 120f) * d) return false;
        // 聊天页双钮可能装在一个容器里（高约两颗钮）：子树带搜索/回顶部
        // 语义的容器放宽到 180dp，整组一起抬；单钮仍限 96dp。
        boolean labeled = hasFabLabel(v)
                || ((h > 96f * d || !v.isClickable()) && hasFabLabelDeep(v));
        if (h < 32f * d || h > (labeled ? 180f : 96f) * d) return false;
        // 可点击，或自带搜索/回顶部语义（RN 触摸层 clickable 标记不一定可靠）。
        if (!v.isClickable() && !labeled) return false;
        int[] loc = new int[2];
        v.getLocationInWindow(loc);
        Float prev = st.lifted.get(v);
        // 原始底边单次实测：当前底边 − 自身 translationY（记账还原在
        // 宿主清零 translationY 后会把底边算高，见 scanPddFabs）。
        int rawBottom = loc[1] + h - Math.round(v.getTranslationY());
        int rawTop = rawBottom - h;
        // 右下角：中心在右四分之一、左界过半屏、右缘不探出太多
        // （截图里搜索钮右缘离屏边还有一截，不要求贴边）。
        if (loc[0] + w * 0.5f < rootW * 0.72f) return false;
        if (loc[0] < rootW * 0.5f) return false;
        if (loc[0] + w > rootW + 24f * d) return false;
        // 底边落进 Dock 带、顶边在屏幕下部。叠放双钮的上钮底边在 Dock
        // 上方一颗钮的距离：带语义的放宽到 Dock 上沿上方 80dp 内也认，
        // 跟下钮同量上抬（见 scanPddFabs 整组逻辑），不然下钮抬上去会
        // 撞上钮。无语义的仍须底边真落进 Dock 带，防误抬普通元素。
        int bottomFloor = labeled ? dockTop - (int) (80f * d) : dockTop + (int) (4f * d);
        if (rawBottom <= bottomFloor) return false;
        if (rawBottom > rootH + 24f * d) return false;
        if (rawTop < rootH * (labeled ? 0.60f : 0.68f)) return false;
        // 已抬过的点击动画改 translationY 不判不命中（旧法丢记账、
        // 先沉回再跳起）；未抬过且偏移过大疑似动画中列表项不碰。
        float ty = v.getTranslationY();
        if (prev == null && Math.abs(ty) > (labeled ? 120f : 40f) * d) return false;
        // 滚动容器里的按钮是列表项，抬了会跟着列表走，不碰。
        ViewParent p = v.getParent();
        int hops = 0;
        while (p instanceof View && p != root && hops++ < 16) {
            String cn = p.getClass().getName();
            if (!labeled && (cn.contains("RecyclerView") || cn.contains("ScrollView")
                    || cn.contains("ListView"))) {
                return false;
            }
            p = ((View) p).getParent();
        }
        return true;
    }

    /** 当前选中格（0.2.60 只查直接子格 isSelected，选中标记在子层时
     *  读 -1、逐颗封顶与个人中心救援整套不跑，就是老样子。改递归收集
     *  选中标记按中心位置算格号，同 PddDockController 口径；五格）。 */
    private static int selectedPddTab(ViewGroup bar) {
        try {
            // 直接子格只有正好五格时下标才是格号；包装层带选中标记
            // 时下标恒 0，会把消息/个人中心误判成首页。
            if (bar.getChildCount() == 5) {
                for (int i = 0; i < 5; i++) {
                    View cell = bar.getChildAt(i);
                    if (cell != null && cell.isSelected()) return i;
                }
            }
            if (bar.getWidth() <= 0) return -1;
            java.util.ArrayList<Integer> centers = new java.util.ArrayList<Integer>();
            collectSelectedCenters(bar, bar, centers, 0);
            if (centers.isEmpty()) return -1;
            java.util.Collections.sort(centers);
            int center = centers.get(centers.size() / 2);
            int[] barLoc = new int[2];
            bar.getLocationInWindow(barLoc);
            int idx = (center - barLoc[0]) * 5 / bar.getWidth();
            return Math.max(0, Math.min(4, idx));
        } catch (Throwable ignored) {
        }
        return -1;
    }

    private static void collectSelectedCenters(View bar, View v,
            java.util.ArrayList<Integer> out, int depth) {
        if (v == null || depth > 4) return;
        if (v != bar && v.isSelected() && v.getWidth() > 0
                && v.getWidth() <= bar.getWidth() * 2 / 5) {
            int[] loc = new int[2];
            v.getLocationInWindow(loc);
            out.add(loc[0] + v.getWidth() / 2);
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                collectSelectedCenters(bar, g.getChildAt(i), out, depth + 1);
            }
        }
    }

    /** 候选语义名（诊断判三颗各自认到没：搜索/顶部/无）。 */
    private static String fabLabelName(View v) {
        try {
            String label = v instanceof TextView
                    ? String.valueOf(((TextView) v).getText()) : "";
            CharSequence desc = v.getContentDescription();
            if (desc != null) label = label + "|" + desc;
            String idName = nameOf(v).toLowerCase(java.util.Locale.US);
            if (label.contains("搜索") || idName.contains("search")) return "搜索";
            if (label.contains("顶部") || idName.contains("back_top")
                    || idName.contains("backtop") || idName.contains("to_top")) {
                return "顶部";
            }
        } catch (Throwable ignored) {
        }
        return "无";
    }

    /** 子树里带搜索/回顶部语义（双钮容器的语义在子钮上）。 */
    private static boolean hasFabLabelDeep(View v) {
        try {
            java.util.ArrayDeque<View> stack = new java.util.ArrayDeque<View>();
            stack.add(v);
            int visited = 0;
            while (!stack.isEmpty() && visited++ < 256) {
                View u = stack.poll();
                if (u == null) continue;
                if (u != v && hasFabLabel(u)) return true;
                if (u instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) u;
                    for (int i = 0; i < g.getChildCount(); i++) stack.add(g.getChildAt(i));
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static boolean hasFabLabel(View v) {
        try {
            String label = v instanceof TextView ? String.valueOf(((TextView) v).getText()) : "";
            CharSequence desc = v.getContentDescription();
            if (desc != null) label = label + "|" + desc;
            String idName = nameOf(v).toLowerCase(java.util.Locale.US);
            return label.contains("搜索") || label.contains("顶部")
                    || idName.contains("search") || idName.contains("back_top")
                    || idName.contains("backtop") || idName.contains("to_top");
        } catch (Throwable ignored) {
            return false;
        }
    }
}
