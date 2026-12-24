package com.hoverbar.app.apps.fanqie;

import android.app.Activity;
import android.view.SurfaceView;
import android.view.TextureView;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;

import com.hoverbar.app.Glass;

import java.util.ArrayList;
import java.util.WeakHashMap;

import static com.hoverbar.app.apps.fanqie.FanqieChromeKit.selectedLabelText;

/**
 * 番茄小说的页面规则（0.2.7 重写）。
 *
 * 底色只有赚钱页能去掉、其它页去不掉的根因：
 * 赚钱页是混合渲染，底色画在 View 的 background drawable 上，清扫能摘；
 * 书城 / 书架 / 消息 / 我的 是 Compose 页面，底色由 Compose 在画布上画
 * （Surface 背景色），不是 drawable —— 所有清扫判据都要求带 drawable，
 * 对 Compose 结构性盲视。能救的只有「内容真像素铺过去」，
 * 而 Compose 内部按 WindowInsets.navigationBars 给内容留了底部 padding：
 * View 层把 AndroidComposeView 拉高，Compose 内部的 padding 还在，内容照样停在底栏上沿。
 *
 * 旧实现另外两个失效点：页根只认第一个、找到后永不重找（ViewPager 切页旧根仍在树上，
 * 新页一次都没扩过）；padding 归零被包在「高度需要补」的分支里，容器已被 grow 补满时连 padding 都不清。
 *
 * 新实现三招（全在本文件内）：
 * ① 给 content 装 insets 监听，把 navigationBars 下 inset 归零 —— Compose 读到的
 *    WindowInsets.navigationBars.bottom = 0，内部底部 padding 随之消失，内容自己铺到屏底。
 *    短剧页例外（整屏视频靠 insets 避开手势区）：监听器按当前页动态决定，切换时 requestApplyInsets。
 * ② 页根改多根管理：每轮扫描整宽高个子的页根（优先认 AndroidComposeView），
 *    逐个扩高到屏底 + bottomMargin 归零 + paddingBottom 无条件归零 + 放开祖先裁剪；
 *    切页后新根自动纳入，旧根离树自动剔除。
 * ③ 每轮复核已扩页根的几何，宿主写回去就再补（值不同才写）。
 */
public final class FanqieChrome {

    private FanqieChrome() {}

    private static final class Saved {
        int height;
        int bottomMargin;
        int paddingBottom;
        // 与宿主布局打架计数：日志实证短剧页「已扩」每趟都 >0，宿主写回
        // 我们再扩，800ms 一趟 perpetual requestLayout，进程随后重启。
        int fights;
        long giveUpUntil;
        long lastHeightFightAt;
    }

    private static final class FqState {
        final WeakHashMap<View, Saved> roots = new WeakHashMap<View, Saved>();
        boolean insetsHooked;
        boolean drama;
        boolean manage;
        long lastPass;
        long bornAt;
        boolean bookstore;
        int screenH;
        /** 真实屏高基线：只记观察到的最小根高，绝不跟着被我们扩高的 root 涨。
         *  （2026-12-22 日志「铺底底边=2915→3058→3201」：每切一次多一个
         *  底栏高 —— paveBottom 拿 rootH+barH 算，root 又被扩到 paveBottom，
         *  自己喂自己，一路往下沉。） */
        int baseRootH;
        boolean logged;
        long diagSig = Long.MIN_VALUE;
        int dramaExt;
        int dockTop;
        int dockBottom;
        int targetBottom;
        long dramaDiagSig = Long.MIN_VALUE;
        long fallbackDiagSig = Long.MIN_VALUE;
        boolean dramaLayoutHooked;
        android.view.ViewTreeObserver.OnGlobalLayoutListener dramaLayoutListener;
        java.lang.ref.WeakReference<ViewGroup> dramaLayoutRoot;
        java.lang.ref.WeakReference<View> insetsContent;
        View.OnApplyWindowInsetsListener ourInsetsListener;
        long lastLayoutPass;
        boolean layoutPassRunning;
        java.lang.ref.WeakReference<ViewGroup> barRef;
        /** 我们给每个控件设的绝对抬高量（px，正数）；translationY 恒为 -此值。 */
        final java.util.WeakHashMap<View, Integer> fallbackLift =
                new java.util.WeakHashMap<View, Integer>();
        android.view.ViewTreeObserver.OnPreDrawListener dramaPreDraw;
        /** 非短剧页右下悬浮元素 → 我们设的绝对抬高量（px，正数）。 */
        final java.util.WeakHashMap<View, Integer> fabLift =
                new java.util.WeakHashMap<View, Integer>();
        /** expandRoot 扩高并登记了守卫的祖先层（进短剧/停手时注销用）。 */
        final java.util.WeakHashMap<View, Boolean> guardAncestors =
                new java.util.WeakHashMap<View, Boolean>();
        long fabDiagSig = Long.MIN_VALUE;
        /** 滚动树里候选上次的未抬底边：底边随滚动变的=和卡片死连的内容元素。 */
        final java.util.WeakHashMap<View, Integer> fabSeenBottom =
                new java.util.WeakHashMap<View, Integer>();
        /** 已确认和卡片连成一体随滚动走的元素：永不抬高钉屏。 */
        final java.util.WeakHashMap<View, Boolean> fabContentAttached =
                new java.util.WeakHashMap<View, Boolean>();
        // 闪退加固：熔断计数。异常/超时累积到阈值就停本家全部动作，
        // 宁可 Dock 退化成普通玻璃，也不拖宿主一起死（ANR 被杀看着就是闪退）。
        int faultCount;
        long disabledUntil;
        boolean applying;
        /** 切格/打开急扫剩余帧数（帧回调驱动，见 requestUrgentPass）。 */
        int urgentLeft;
        boolean urgentRunning;
        int urgentOrigBarH;
        java.lang.ref.WeakReference<Activity> urgentAct;
        java.lang.ref.WeakReference<ViewGroup> urgentBar;
        long dramaProbeAt;
        boolean dramaProbeVal;
    }

    /** 一趟扫描的时间预算（ms）：超了立刻收尾，剩下的下趟再说。 */
    private static final long PASS_BUDGET_MS = 14L;
    /** 控件候选封顶：分组是 O(n^2) 量级，候选爆了主线程就爆了。 */
    private static final int MAX_CAND = 64;

    private static boolean overBudget(long startMs) {
        return android.os.SystemClock.uptimeMillis() - startMs > PASS_BUDGET_MS;
    }

    /** 记一次故障（异常或超时）；连续故障熔断 60 秒并打日志留证据。 */
    private static void noteFault(FqState st, String where) {
        st.faultCount++;
        if (st.faultCount >= 5) {
            st.disabledUntil = android.os.SystemClock.uptimeMillis() + 60000L;
            st.faultCount = 0;
            Glass.log("Dock:番茄闪退守卫熔断60s 触发于=" + where);
        }
    }

    private static final WeakHashMap<Activity, FqState> FQ = new WeakHashMap<Activity, FqState>();

    /**
     * 切格/回前台立刻重跑一趟铺底（2026-12-22 用户：番茄去底色还是不及时）。
     *
     * 稳态节流 800ms 是防每拍全树扫烧主线程的，但切格是新页面第一帧，
     * 底色就在那一帧露着 —— 等下一趟最多要 800ms，看着就是「切过去先露一下
     * 底色、过会儿才没」。这里只清节流时刻，下一趟 apply 当场跑（不额外加
     * 扫描频率），铺底/摘底色立即断言。
     */
    public static void requestUrgentPass(Activity act) {
        if (act == null) return;
        FqState st = FQ.get(act);
        if (st != null) st.lastPass = 0L;
    }

    /**
     * 切格/打开同帧急扫（2026-12-22 用户：番茄只有底色去除不及时）。
     * 旧路只清 800ms 节流时刻，真正跑要等下一拍 200ms tick 检出
     * 选中格变化、再等 tick 内 maintain——新页第一帧到急扫之间
     * 最多隔两百多毫秒，底色就在这几帧露着。这里点击当帧先跑
     * 一趟（目标页多半已在 pager 树里，铺底先于换页落定），随后
     * 用 Choreographer 帧回调在接下来 frames 帧的遍历前逐帧重跑：
     * 帧回调在 layout/draw 之前，铺底改动同帧进 layout，新页
     * 懒创建/晚布局也在它画出来前被铺好。只在切格/打开触发，
     * 稳态节流不变；manage/短剧守卫在 applyInner 内照旧。
     */
    public static void requestUrgentPass(final Activity act, ViewGroup bar,
                                         int origBarH, int frames) {
        if (act == null || bar == null) return;
        FqState st = FQ.get(act);
        if (st == null) {
            st = new FqState();
            FQ.put(act, st);
        }
        st.lastPass = 0L;
        st.urgentLeft = Math.max(st.urgentLeft, Math.max(1, frames));
        st.urgentOrigBarH = origBarH;
        st.urgentAct = new java.lang.ref.WeakReference<Activity>(act);
        st.urgentBar = new java.lang.ref.WeakReference<ViewGroup>(bar);
        // 点击当帧先跑一趟，不等帧回调。
        apply(act, bar, origBarH);
        if (st.urgentRunning) return;
        st.urgentRunning = true;
        final FqState fst = st;
        android.view.Choreographer.getInstance().postFrameCallback(
                new android.view.Choreographer.FrameCallback() {
                    @Override public void doFrame(long frameTimeNanos) {
                        Activity a = fst.urgentAct == null ? null : fst.urgentAct.get();
                        ViewGroup b = fst.urgentBar == null ? null : fst.urgentBar.get();
                        if (a == null || b == null || fst.urgentLeft <= 0
                                || a.isFinishing() || a.isDestroyed()) {
                            fst.urgentRunning = false;
                            fst.urgentLeft = 0;
                            return;
                        }
                        fst.urgentLeft--;
                        fst.lastPass = 0L;
                        apply(a, b, fst.urgentOrigBarH);
                        if (fst.urgentLeft > 0) {
                            android.view.Choreographer.getInstance()
                                    .postFrameCallback(this);
                        } else {
                            fst.urgentRunning = false;
                            Glass.log("Dock:番茄底色急扫帧结束");
                        }
                    }
                });
    }

    public static void apply(Activity act, ViewGroup bar, int origBarH) {
        // 闪退守卫：本家任何异常都不许冒泡进宿主（调用方虽有兜底，这里再挡一层，
        // 保证状态字段不会在半路抛错后留下不一致的值）。
        FqState st = act == null ? null : FQ.get(act);
        if (st != null) {
            if (st.applying) return; // 布局/insets 回调里重入：直接退，防递归叠栈
            if (android.os.SystemClock.uptimeMillis() < st.disabledUntil) return;
            st.applying = true;
        }
        long t0 = android.os.SystemClock.uptimeMillis();
        try {
            applyInner(act, bar, origBarH);
            if (st != null && overBudget(t0 + 20L)) noteFault(st, "apply超时");
        } catch (Throwable t) {
            if (st != null) noteFault(st, "apply异常");
        } finally {
            if (st != null) st.applying = false;
        }
    }

    /**
     * 书架编辑（管理页）进出：编辑期整段恢复原生布局。
     * 旧路只还原带内 alpha/背景，页根扩高、悬浮抬高和 navigationBars
     * 下 inset 归零都还留着——原生操作栏被顶到屏底外，只剩图标、
     * 文字（找相似书/移动至分组/分享至广场/加入桌面/删除）被裁掉
     * （2026-12-21 用户对照图：挂模块只有图标、没挂图标文字完整）。
     * 进编辑：还原已扩页根/悬浮抬高，insets 监听放行原值并重派发；
     * 出编辑：只翻状态并重派发 insets，铺底由下一趟 apply 重新断言。
     * 幂等：同状态重复调用不做事（tick 每轮都会调）。
     */
    public static void setManageMode(Activity act, boolean manage) {
        if (act == null) return;
        try {
            FqState st = FQ.get(act);
            if (st == null) {
                if (!manage) return;
                st = new FqState();
                FQ.put(act, st);
            }
            if (st.manage == manage) return;
            st.manage = manage;
            st.lastPass = 0L; // 进出编辑都别被 800ms 节流挡住
            if (manage) {
                restoreExpandedRoots(st);
                restoreDramaCompensation(st);
                if (!st.fabLift.isEmpty()) restoreFabLifts(st);
            }
            View content = act.findViewById(android.R.id.content);
            if (manage && content instanceof ViewGroup) {
                // 铺底时设的顶部 clipBounds 按旧 paddingTop 裁，编辑页
                // 顶部 inset 变了还按旧值裁，「全部书籍/已选择」被压住一点点。
                // 整树清签名裁剪：祖先链放过裁剪的层不全在 roots 记账里。
                clearManageTopClips(act.getWindow() == null ? content
                        : act.getWindow().getDecorView());
                ((ViewGroup) content).setClipToPadding(true);
            }
            if (content != null) content.requestApplyInsets();
            Glass.log("Dock:番茄管理页布局" + (manage ? "恢复原生（页根/insets/抬高全还原）"
                    : "退出，铺底重新断言"));
        } catch (Throwable ignored) {
        }
    }

    private static void applyInner(Activity act, ViewGroup bar, int origBarH) {
        if (act == null || bar == null) return;
        FqState st = FQ.get(act);
        if (st == null) {
            st = new FqState();
            FQ.put(act, st);
        }
        long now = android.os.SystemClock.uptimeMillis();
        if (st.bornAt == 0L) st.bornAt = now;
        // 打开即去底色（2026-12-21 19:07 用户：底色每次打开都有、有时
        // 又没了）：冷启动头 3 秒节流 800->150ms，铺底/insets 尽早断言，
        // 不等宿主首帧画完底色才追。稳态仍 800ms 不烧主线程。
        long throttle = now - st.bornAt < 3000L ? 150L : 800L;
        if (now - st.lastPass < throttle) return;
        st.lastPass = now;

        View decor = act.getWindow() == null ? null : act.getWindow().getDecorView();
        if (!(decor instanceof ViewGroup)) return;
        ViewGroup root = (ViewGroup) decor;
        int rootW = root.getWidth();
        int rootH = root.getHeight();
        if (rootW <= 0 || rootH <= 0) return;

        // 短剧页判定：选中格文字含「短剧」；读不到文字就看整屏视频表面。
        boolean drama = isDramaPage(bar, root, rootW, rootH);
        if (drama != st.drama) {
            st.drama = drama;
            if (!drama) {
                restoreDramaCompensation(st);
            }
            View content = act.findViewById(android.R.id.content);
            if (st.manage && content instanceof ViewGroup) {
                // 铺底时设的顶部 clipBounds 按旧 paddingTop 裁，编辑页
                // 顶部 inset 变了还按旧值裁，「全部书籍」被压住一点点。
                clearTopClipBounds((ViewGroup) content);
                ((ViewGroup) content).setClipToPadding(true);
            }
            if (content != null) content.requestApplyInsets();
        }
        hookInsets(act, st);
        // 编辑期不铺底不抬高：原生操作栏完整显示（setManageMode 已还原）。
        if (st.manage) return;

        int[] barLoc = new int[2];
        bar.getLocationInWindow(barLoc);
        int barH = origBarH > 0 ? origBarH : bar.getHeight();
        if (barLoc[1] <= 0 || barH <= 0) return;
        // 底栏压成 0 高时 barLoc 是底边：按「底边 − 原栏高」还原上沿，
        // 否则延伸量/dockTop 全算低（同淘宝/贴吧/京东/拼多多）。
        int barTop = barLoc[1] + bar.getHeight() - barH;
        float d = act.getResources().getDisplayMetrics().density;
        if (!(d > 0f) || d > 10f) return;
        if (barTop < 0 || barTop > rootH) {
            // 底栏还没布局完的早趟不许吃掉节流：以前这一趟 return 后
            // 800ms 内不再铺，打开先露底色、过一会儿又没了就是这竞态。
            st.lastPass = 0L;
            return;
        }
        int tol = (int) (24f * d);

        // 短剧页底栏被宿主移走时（日志 barTop 2629→2291）几何全是假的：
        // 这时扩页根/pager 是拿假几何改真布局，跳过布局改动，只补控件。
        boolean barDisplaced = drama && barTop + barH < rootH - 2 * tol;
        // 短剧保留原生（用户 2026-12-17 定）：不扩 pager/页根、不抬控件，
        // 已扩的还原、已抬的放回。其它页铺底/悬浮抬高照常。
        if (drama) {
            restoreExpandedRoots(st);
            restoreDramaCompensation(st);
            if (!st.fabLift.isEmpty()) restoreFabLifts(st);
            st.dramaExt = 0;
            return;
        }
        // 0.2.8：先撑 pager 本体。页根住在 ViewPager/ViewPager2 里时，改页根高度
        // 会被 pager 的量测吃掉（pager 自己停在底栏上沿，子项再高也出不来）；
        // 把 pager 本体扩到屏底，页根才真能进底栏带。
        // 书城内容和 Dock 没连在一起（2026-12-21 用户图）：页根扩到屏底
        // 还不够——Compose 内部按原生底栏高留的底部 padding 还在，列表
        // 可见区停在 Dock 上沿，玻璃后面是空的、上下内容断开。页根/pager
        // 多扩一个原生栏高，把那段内部 padding 推到屏外，内容真像素
        // 铺满 Dock 后面连到屏底。编辑/短剧已在上面整段恢复原生，不受影响。
        // 书城连接与滚动兼顾（2026-12-21 19:06 往上划不动、19:07 没连
        // 在一起有时又没问题）：多扩栏高把 Compose 内部底部 padding 推
        // 屏外治断开，但外层 Coordinator/祖先/pager 也扩过屏底并钉死，
        // 整页滚动范围被吃。书城只有 Compose 视口本体多扩栏高连内容，
        // 非 Compose 页根/祖先/pager 只扩到屏底，滚动恢复原生。
        boolean bookstore = false;
        try {
            String label = selectedLabelText(bar);
            bookstore = label != null && label.contains("书城");
        } catch (Throwable ignored) { }
        st.bookstore = bookstore;
        if (st.baseRootH <= 0 || rootH < st.baseRootH) st.baseRootH = rootH;
        st.screenH = st.baseRootH;
        int paveBottom = st.baseRootH + barH;
        int pagers = barDisplaced ? 0 : growPagers(root, bar, barTop, barH, rootW, paveBottom, tol, st);

        // 扫描页根候选：整宽、高过四成屏、底边停在底栏上沿附近或已贴屏底但带 padding。
        java.util.ArrayDeque<View> stack = new java.util.ArrayDeque<View>();
        stack.add(root);
        int visited = 0;
        int fixed = 0;
        int candidates = 0;
        int skippedScroll = 0;
        int skippedNested = 0;
        // 本趟已扩的最外层页根（BFS 先到外层）：嵌套在它里面的整宽高层
        // 多半是内容层，不是页根。书城日志实证（2026-12-21 04:54）：
        // 候选 46、已扩 17、跳过滚动内=0——书城滚动不在 View 滚动容器里
        // （Compose/Coordinator），insideVerticalScroll 认不出，内层内容层
        // 被逐个扩高+守卫钉死高度/paddingBottom；宿主翻列表加载新书要把
        // 内容层长高，写回被守卫改回钉死值，新书永远进不来（用户 04:57
        // 「书城翻列表加载不出来新书籍，书架和我的都可以」；书架/我的
        // 跳过滚动内=4~6，内容层被保护所以能加载）。只扩最外层页根和
        // pager/Compose 视口本体，嵌套内容层不扩不钉、已钉的当场还原。
        java.util.ArrayList<View> expandedRoots = new java.util.ArrayList<View>();
        StringBuilder expandedNames = new StringBuilder();
        long scanT0 = android.os.SystemClock.uptimeMillis();
        while (!stack.isEmpty() && visited++ < 5000) {
            if ((visited & 511) == 0 && overBudget(scanT0)) break;
            View v = stack.poll();
            if (v == null) continue;
            // 0.2.10 修根跳过 bug：旧版先判 v==root 就 continue，root 的子节点
            // 永远没入栈，整趟扫描只看了 root 一个节点（番茄/联通/电信诊断全零、
            // 修复从没触发的真因）。先把子节点入栈，再跳过 root/bar 本身。
            if (v != bar && v instanceof ViewGroup) {
                addChildren(stack, (ViewGroup) v);
            }
            if (v == root || v == bar) continue;
            if (!v.isShown() || v.getWidth() < rootW * 0.9f) continue;
            if (v.getHeight() < rootH * 0.4f) continue;
            int[] loc = new int[2];
            v.getLocationInWindow(loc);
            int bottom = loc[1] + v.getHeight();
            boolean compose = isComposeView(v);
            // 内容停在 Dock 上沿（内部 padding=栏高）也算候选：底边可比
            // 原生栏上沿高一个栏高，只认 barTop 附近会漏掉书城页根。
            boolean nearBar = bottom >= barTop - barH - tol && bottom <= barTop + barH + tol;
            boolean atBottom = bottom >= rootH - tol;
            // 已扩过的页根每趟复核：padding 归零后旧判据把它排除，
            // 宿主写回高度/clipBounds 旧底边就再没人刷新，连接处断开。
            if (!nearBar && !(atBottom && (compose || v.getPaddingBottom() > 0
                    || st.roots.containsKey(v)))) continue;
            // 滚动容器里面的整宽高层是滚动内容（卡片区/列表和顶部连成一体），
            // 不是页根：扩高钉死等于把内容底边锚在屏底，滑不动（用户
            // 2026-12-20 21:15 我的页往上滑不动、21:16 卡片和那个东西
            // 原生死连在一起）。只扩滚动容器本体这个视口，不扩里面内容。
            // Compose 视口本体例外：书城滚动在 Compose/Coordinator 里，
            // AndroidComposeView 停在 Dock 上沿不扩，内部底部 padding
            // 就一直留着、连接处露底色。扩的是视口不是滚动内容。
            if (!compose && insideVerticalScroll(v)) { skippedScroll++; continue; }
            candidates++;
            boolean nested = false;
            for (View er : expandedRoots) {
                if (isDescendantOf(v, er)) { nested = true; break; }
            }
            boolean viewport = compose
                    || v.getClass().getName().contains("ViewPager");
            if (nested && !viewport) {
                skippedNested++;
                if (st.roots.containsKey(v)) restoreOneRoot(st, v);
                continue;
            }
            if (!barDisplaced && fixed < 24 && expandRoot(v, paveBottom, st)) {
                fixed++;
                expandedRoots.add(v);
                if (expandedNames.length() < 220) {
                    expandedNames.append(' ')
                            .append(v.getClass().getSimpleName());
                }
            } else if (!nested) {
                // 没扩成（已满/停手）的外层也算边界：内层照样不钉，
                // 免得外层停手期间内层被逐个钉死挡加载。
                expandedRoots.add(v);
            }
        }
        long sig = (((((long) pagers * 131L + candidates) * 131L + fixed) * 131L
                + skippedScroll) * 131L + skippedNested) * 131L
                + (bookstore ? 1L : 0L);
        if (sig != st.diagSig) {
            st.diagSig = sig;
            Glass.log("Dock:番茄诊断 pager已撑=" + pagers + " 页根候选=" + candidates
                    + " 已扩=" + fixed + " 跳过滚动内=" + skippedScroll
                    + " 跳过嵌套=" + skippedNested
                    + " 短剧=" + drama + " 书城=" + bookstore
                    + " 铺底底边=" + paveBottom + "/" + rootH
                    + " 基线=" + st.baseRootH
                    + " barTop=" + barTop
                    + " 已扩层=" + expandedNames);
        }
        // Dock 上沿/目标底边全页都算：短剧控件与非短剧页右下悬浮元素
        // 共用同一条目标线（Dock 上方 4dp，用户定间隙）。
        int dockTop = Glass.dockTop(act, root, rootH, d, barTop + barH / 2 - (int) (32f * d));
        if (dockTop < 0) dockTop = 0;
        if (dockTop > rootH) dockTop = rootH;
        st.dockTop = dockTop;
        st.dockBottom = dockTop + (int) (com.hoverbar.app.DockPrefs.HEIGHT_DP * d);
        st.targetBottom = dockTop - (int) (4f * d);
        st.barRef = new java.lang.ref.WeakReference<ViewGroup>(bar);
        hookDramaLayout(root, st);
        // 短剧已在上面保留原生返回；这里只剩非短剧页右下悬浮元素抬高。
        compensateFabs(root, rootW, rootH, tol, st);
        if (fixed > 0 && !st.logged) {
            st.logged = true;
            Glass.log("Dock:番茄页根铺到屏底（本轮 " + fixed + " 处）");
        }
    }

    /** v 是否在 ancestor 子树里（不含自身）。 */
    private static boolean isDescendantOf(View v, View ancestor) {
        try {
            ViewParent up = v == null ? null : v.getParent();
            int hops = 0;
            while (up instanceof View && hops++ < 64) {
                if (up == ancestor) return true;
                up = up.getParent();
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    /**
     * 把停在底栏上沿的 pager 本体扩到屏底（0.2.8）。pager 扩了，里面的页根
     * 才有地方长；只改页根会被 pager 量测吃掉。原值记账，幂等。
     */
    private static int growPagers(ViewGroup root, ViewGroup bar, int barTop, int barH,
                                  int rootW, int rootH, int tol, FqState st) {
        int grown = 0;
        // 0.2.9：广度优先 + 预算 5000。0.2.8 的深度优先 1200 预算在 Compose
        // 大树里还没走到 pager 就耗尽了（日志 pager已撑=0）。
        java.util.ArrayDeque<View> stack = new java.util.ArrayDeque<View>();
        stack.add(root);
        int visited = 0;
        long scanT0 = android.os.SystemClock.uptimeMillis();
        while (!stack.isEmpty() && visited++ < 5000) {
            if ((visited & 511) == 0 && overBudget(scanT0)) break;
            View v = stack.poll();
            if (v == null) continue;
            // 0.2.10 修根跳过 bug：旧版先判 v==root 就 continue，root 的子节点
            // 永远没入栈，整趟扫描只看了 root 一个节点（番茄/联通/电信诊断全零、
            // 修复从没触发的真因）。先把子节点入栈，再跳过 root/bar 本身。
            if (v != bar && v instanceof ViewGroup) {
                addChildren(stack, (ViewGroup) v);
            }
            if (v == root || v == bar) continue;
            String cn = v.getClass().getName();
            if (!cn.contains("ViewPager")) continue;
            if (!v.isShown() || v.getWidth() < rootW * 0.85f) continue;
            int[] loc = new int[2];
            v.getLocationInWindow(loc);
            int bottom = loc[1] + v.getHeight();
            // 以前多扩栏高扩过头的 pager：底边已在目标底边之外，旧判据
            // 直接跳过、守卫一直钉着。记账在的先还原，下一趟按新目标扩。
            int pagerCap = st.bookstore && st.screenH > 0 ? st.screenH : rootH;
            if (bottom > pagerCap + 2 && st.roots.containsKey(v)) {
                restoreOneRoot(st, v);
                continue;
            }
            if (bottom < barTop - tol || bottom > barTop + barH + tol) continue;
            if (expandRoot(v, rootH, st)) grown++;
        }
        return grown;
    }

    /**
     * 子节点入栈（闪退/内存守卫）：队列封顶防 Compose 大树把队列撑爆；
     * getChildCount 与 getChildAt 之间宿主若在布局回调里改树，逐个复核下标防越界。
     */
    private static void addChildren(java.util.ArrayDeque<View> stack, ViewGroup g) {
        int n = g.getChildCount();
        for (int i = 0; i < n && i < g.getChildCount(); i++) {
            if (stack.size() >= 8000) return;
            View c = g.getChildAt(i);
            if (c != null) stack.add(c);
        }
    }

    /** 祖先里有竖向滚动容器（ViewPager2 内部 RecyclerView 除外，那是翻页）。 */
    static boolean insideVerticalScroll(View v) {
        try {
            ViewParent up = v == null ? null : v.getParent();
            int hops = 0;
            while (up instanceof View && hops++ < 32) {
                String cn = up.getClass().getName();
                if (cn.contains("ViewPager")) { up = up.getParent(); continue; }
                if (cn.contains("RecyclerView")) {
                    ViewParent grand = up.getParent();
                    if (grand != null
                            && grand.getClass().getName().contains("ViewPager2")) {
                        up = up.getParent();
                        continue;
                    }
                    return true;
                }
                if (cn.contains("ScrollView") || cn.contains("ListView")
                        || cn.contains("GridView")) return true;
                up = up.getParent();
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    /** 本身是竖向滚动容器（视口可扩，里面内容不可扩）。 */
    static boolean isVerticalScroll(View v) {
        try {
            String cn = v.getClass().getName();
            if (cn.contains("ViewPager")) return false;
            if (cn.contains("RecyclerView")) {
                ViewParent parent = v.getParent();
                return parent == null
                        || !parent.getClass().getName().contains("ViewPager2");
            }
            return cn.contains("ScrollView") || cn.contains("ListView")
                    || cn.contains("GridView");
        } catch (Throwable ignored) {
            return false;
        }
    }

    /**
     * 只放开底部裁剪、保留顶部裁剪。
     *
     * clipToPadding=false 是全方向的：列表顶部 padding 是给筛选标签/顶栏
     * 留的位（书架「全部/阅读/听书」，原生书从标签下面滚过去），一并放开
     * 书就盖到标签上（用户 2026-12-20 21:18 图、21:19「原生是书本从它
     * 下面过去」）。paddingTop>0 时改用 clipBounds 只裁顶部那一条，
     * 底部照常铺到屏底；宿主自己已有别的 clipBounds 就不碰、保持原裁剪。
     * 尺寸变了下一趟扫描会把 clipBounds 刷到新宽高。
     */
    static void relaxClipToPaddingBottom(ViewGroup g) {
        if (g == null) return;
        try {
            if (g.getPaddingTop() <= 0) {
                if (g.getClipToPadding()) g.setClipToPadding(false);
                return;
            }
            android.graphics.Rect cb = g.getClipBounds();
            boolean ours = cb == null
                    || (cb.left == 0 && cb.top == g.getPaddingTop());
            if (!ours) return;
            if (g.getClipToPadding()) g.setClipToPadding(false);
            // 底边绝不能按当前高钉死：页根/祖先随后扩高到屏底+栏高，
            // clipBounds 还停在扩高前旧底边，内容被裁在连接处、下面
            // 露底色（2026-12-21 书城底色出来、连接处没连起）。
            // 只裁顶部一条，右/底放开到远超屏高。
            android.graphics.Rect want = new android.graphics.Rect(
                    0, g.getPaddingTop(), 100000, 100000);
            if (!want.equals(cb)) {
                g.setClipBounds(want);
                if (cb == null) {
                    Glass.log("Dock:番茄保留顶部裁剪只放底部 "
                            + g.getClass().getSimpleName()
                            + " padTop=" + g.getPaddingTop()
                            + " " + g.getWidth() + "x" + g.getHeight());
                }
            }
        } catch (Throwable ignored) {
        }
    }

    /** 还原时清掉我们设的顶部 clipBounds（形状对不上的是宿主自己的，不碰）。
     * 认签名不认 paddingTop 等值：编辑页顶部 inset 变了 paddingTop 跟着变，
     * 旧等值判据对不上、clip 留着按旧顶边裁，「已选择 0 本书」被盖一点点
     * （2026-12-21 19:05 用户补报）。我们设的形状是 left=0、右/底放开到
     * 100000，宿主自己的 clipBounds 不会长这样。 */
    static boolean clearTopClipBounds(View g) {
        if (g == null) return false;
        try {
            android.graphics.Rect cb = g.getClipBounds();
            if (cb != null && cb.left == 0 && cb.top > 0
                    && cb.right >= 100000 && cb.bottom >= 100000) {
                g.setClipBounds(null);
                return true;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    /** 进编辑整树清我们设的顶部裁剪：expandRoot 祖先链上放过裁剪的层
     * 不一定都进了 roots 记账（没扩高的祖先只放了裁剪），逐个还原漏掉
     * 它们，编辑页顶部就还按铺底时的旧顶边裁。只清签名对得上的。 */
    private static void clearManageTopClips(View root) {
        if (root == null) return;
        try {
            java.util.ArrayDeque<View> q = new java.util.ArrayDeque<View>();
            q.add(root);
            int budget = 6000;
            while (!q.isEmpty() && budget-- > 0) {
                View v = q.poll();
                if (v == null) continue;
                if (clearTopClipBounds(v) && v instanceof ViewGroup) {
                    // 我们放底部裁剪时把 clipToPadding 关了，编辑期恢复原生。
                    ((ViewGroup) v).setClipToPadding(true);
                }
                if (v instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) v;
                    for (int i = 0; i < g.getChildCount(); i++) {
                        View c = g.getChildAt(i);
                        if (c != null) q.add(c);
                    }
                }
            }
        } catch (Throwable ignored) {
        }
    }

    /** 把误扩的层按记账原值还原并注销守卫（滚动内容被钉住时当场松开）。 */
    private static void restoreOneRoot(FqState st, View v) {
        Saved sv = st.roots.remove(v);
        FanqieLayoutGuard.release(v, FanqieLayoutGuard.HEIGHT
                | FanqieLayoutGuard.BOTTOM_MARGIN
                | FanqieLayoutGuard.PADDING_BOTTOM);
        if (sv == null || !v.isAttachedToWindow()) return;
        try {
            ViewGroup.LayoutParams lp = v.getLayoutParams();
            if (lp != null && lp.height != sv.height) {
                lp.height = sv.height;
                if (lp instanceof ViewGroup.MarginLayoutParams) {
                    ((ViewGroup.MarginLayoutParams) lp).bottomMargin
                            = sv.bottomMargin;
                }
                v.setLayoutParams(lp);
            }
            if (v.getPaddingBottom() != sv.paddingBottom) {
                v.setPadding(v.getPaddingLeft(), v.getPaddingTop(),
                        v.getPaddingRight(), sv.paddingBottom);
            }
        } catch (Throwable ignored) {
        }
    }

    /** 把一个页根扩到屏底：高度补满、底边距与下内边距归零、祖先放开裁剪。幂等。 */
    private static boolean expandRoot(View page, int rootH, FqState st) {
        boolean changed = false;
        try {
            Saved prior = st.roots.get(page);
            if (prior != null && prior.giveUpUntil
                    > android.os.SystemClock.uptimeMillis()) {
                // 停手期间守卫一并注销（第7项），不留登记替我们和宿主打架。
                FanqieLayoutGuard.release(page, FanqieLayoutGuard.HEIGHT
                        | FanqieLayoutGuard.BOTTOM_MARGIN | FanqieLayoutGuard.PADDING_BOTTOM);
                releaseGuardAncestors(st);
                return false;
            }
            Saved sv = st.roots.get(page);
            if (sv == null) {
                sv = new Saved();
                ViewGroup.LayoutParams lp0 = page.getLayoutParams();
                sv.height = lp0 == null ? 0 : lp0.height;
                sv.bottomMargin = lp0 instanceof ViewGroup.MarginLayoutParams
                        ? ((ViewGroup.MarginLayoutParams) lp0).bottomMargin : 0;
                sv.paddingBottom = page.getPaddingBottom();
                st.roots.put(page, sv);
            }
            if (!page.isAttachedToWindow()) return false;
            // 滚动内容层不扩：扩高+守卫钉死会把和卡片连成一体的内容
            // 底边锚在屏底，往上滑不动。以前误扩过的当场还原松开。
            if (!isComposeView(page) && insideVerticalScroll(page)) {
                if (st.roots.containsKey(page)) restoreOneRoot(st, page);
                return false;
            }
            int[] loc = new int[2];
            page.getLocationInWindow(loc);
            if (loc[1] < -rootH || loc[1] > rootH) return false;
            // ViewPager2 页面层只许 MATCH_PARENT（精确高切页重挂闪退，
            // 2026-12-20 日志三连）；铺底靠 pager 本体扩高，页面填满 pager。
            boolean pagerPage = FanqieLayoutGuard.isViewPager2Page(page)
                    || FanqieLayoutGuard.isViewPager2Inner(page);
            int capBottom = rootH;
            if (st.bookstore && !isComposeView(page) && st.screenH > 0) {
                capBottom = Math.min(rootH, st.screenH);
            }
            int desired = pagerPage ? ViewGroup.LayoutParams.MATCH_PARENT
                    : Math.min(capBottom, capBottom - Math.max(0, loc[1]));
            ViewGroup.LayoutParams lp = page.getLayoutParams();
            // WRAP_CONTENT 是内容自适应高（滚动块/卡片区），钉成精确高
            // 就把连成一体的内容截断钉死；页根是 MATCH/宿主写死高。
            // 目标比现高还小同理是截断不是铺底，一律不写不钉，已误扩的还原。
            if (!pagerPage && lp != null
                    && (lp.height == ViewGroup.LayoutParams.WRAP_CONTENT
                        || desired < page.getHeight())) {
                if (st.roots.containsKey(page)) restoreOneRoot(st, page);
                return false;
            }
            if (desired != 0) {
                // 守卫登记（第7项）：页根高/下边距/下内边距目标登记，
                // 宿主写回在分发点改回；fights 停手机制保留作兜底。
                FanqieLayoutGuard.ownHeight(page, sv.height, desired);
                FanqieLayoutGuard.ownBottomMargin(page, sv.bottomMargin, 0);
                FanqieLayoutGuard.ownPaddingBottom(page, sv.paddingBottom, 0);
            }
            boolean heightChanged = false;
            if (lp != null && desired != 0 && (lp.height != desired
                    || (pagerPage && lp.width != ViewGroup.LayoutParams.MATCH_PARENT))) {
                heightChanged = true;
                lp.height = desired;
                if (pagerPage) lp.width = ViewGroup.LayoutParams.MATCH_PARENT;
                if (lp instanceof ViewGroup.MarginLayoutParams) {
                    ((ViewGroup.MarginLayoutParams) lp).bottomMargin = 0;
                }
                page.setLayoutParams(lp);
                changed = true;
            }
            // padding 无条件归零（旧实现被「高度需要补」挡住，容器已满时连 padding 都不清）。
            if (page.getPaddingBottom() != 0) {
                page.setPadding(page.getPaddingLeft(), page.getPaddingTop(),
                        page.getPaddingRight(), 0);
                changed = true;
            }
            if (page instanceof ViewGroup) {
                boolean wasClip = ((ViewGroup) page).getClipToPadding();
                relaxClipToPaddingBottom((ViewGroup) page);
                if (wasClip && !((ViewGroup) page).getClipToPadding()) {
                    changed = true;
                }
            }
            ViewParent up = page.getParent();
            int hops = 0;
            while (up instanceof ViewGroup && hops++ < 4) {
                ViewGroup g = (ViewGroup) up;
                // 只对「比屏底短」的祖先放裁剪：全高祖先也放开的话，滚动内容会
                // 穿过顶栏一路画到状态栏（书城/书架/我的顶栏穿透的来源之一）。
                int[] clipLoc = new int[2];
                g.getLocationInWindow(clipLoc);
                if (clipLoc[1] + g.getHeight() < rootH - 2) {
                    // 滚动容器自己的 clipChildren 是「书从筛选标签下面过去」
                    // 的那道裁剪，放开书就盖到标签上，绝不放（书架 21:18）。
                    if (!isVerticalScroll(g) && g.getClipChildren()) {
                        g.setClipChildren(false); changed = true;
                    }
                    boolean wasClip = g.getClipToPadding();
                    relaxClipToPaddingBottom(g);
                    if (wasClip && !g.getClipToPadding()) changed = true;
                }
                // 0.2.9：祖先本身停在屏底上方（如 Coordinator 停在 2620）时，
                // 只放裁剪不够，祖先高度也要补到屏底，否则子项长不出去。
                int[] gloc = new int[2];
                g.getLocationInWindow(gloc);
                int gbottom = gloc[1] + g.getHeight();
                ViewGroup.LayoutParams glp = g.getLayoutParams();
                String gcn = g.getClass().getName();
                boolean scrollAncestor = gcn.contains("ScrollView")
                        || gcn.contains("RecyclerView") || gcn.contains("ListView");
                boolean gPagerPage = FanqieLayoutGuard.isViewPager2Page(g)
                        || FanqieLayoutGuard.isViewPager2Inner(g);
                // 以前多扩栏高时扩过头的祖先：目标底边收回屏底后它还被
                // 守卫钉在屏外，滚动范围照样被吃。记账在的先还原原生，
                // 下一趟按新目标重新扩到屏底。
                int ancestorCap = st.bookstore && st.screenH > 0
                        && !isComposeView(g) ? st.screenH : rootH;
                if (!gPagerPage && gbottom > ancestorCap + 2
                        && st.roots.containsKey(g)) {
                    restoreOneRoot(st, g);
                    st.guardAncestors.remove(g);
                    changed = true;
                }
                if (!scrollAncestor && !insideVerticalScroll(g) && glp != null
                        && glp.height != ViewGroup.LayoutParams.WRAP_CONTENT
                        && (gbottom < rootH - 2
                            || (gPagerPage && glp.height
                                != ViewGroup.LayoutParams.MATCH_PARENT))
                        && g.getWidth() >= page.getWidth() * 0.85f) {
                    int gdesired = gPagerPage ? ViewGroup.LayoutParams.MATCH_PARENT
                            : Math.min(ancestorCap,
                                    ancestorCap - Math.max(0, gloc[1]));
                    // 祖先同理不截断：目标比现高小就不写不钉。
                    if (!gPagerPage && gdesired < g.getHeight()) gdesired = 0;
                    if (gdesired != 0) {
                        // 祖先原值记账：进书架编辑 restoreExpandedRoots 要能
                        // 把祖先扩高一并还回去，否则操作栏仍被顶出屏底。
                        if (!st.roots.containsKey(g)) {
                            Saved gs = new Saved();
                            gs.height = glp.height;
                            gs.bottomMargin = glp instanceof ViewGroup.MarginLayoutParams
                                    ? ((ViewGroup.MarginLayoutParams) glp).bottomMargin : 0;
                            gs.paddingBottom = g.getPaddingBottom();
                            st.roots.put(g, gs);
                        }
                        FanqieLayoutGuard.ownHeight(g, glp.height, gdesired);
                        if (glp instanceof ViewGroup.MarginLayoutParams) {
                            FanqieLayoutGuard.ownBottomMargin(g,
                                    ((ViewGroup.MarginLayoutParams) glp).bottomMargin, 0);
                        }
                        st.guardAncestors.put(g, Boolean.TRUE);
                    }
                    if (gdesired != 0 && (glp.height != gdesired
                            || (gPagerPage && glp.width
                                != ViewGroup.LayoutParams.MATCH_PARENT))) {
                        glp.height = gdesired;
                        if (gPagerPage) glp.width = ViewGroup.LayoutParams.MATCH_PARENT;
                        if (glp instanceof ViewGroup.MarginLayoutParams) {
                            ((ViewGroup.MarginLayoutParams) glp).bottomMargin = 0;
                        }
                        g.setLayoutParams(glp);
                        changed = true;
                    }
                }
                up = g.getParent();
            }
            // 布局进行中再 requestLayout 会和宿主量测打架（警告/重入），
            // setLayoutParams 本身已排了下一趟，这里只在非布局期补一脚。
            if (changed && !page.isInLayout()) page.requestLayout();
            // 打架只数高度被反复写回（2 秒内连改 4 次）：以前 clip/padding
            // 每趟被宿主恢复也计数，滚动中凑满 4 次就停手 30 秒，书城
            // 内容断开一会儿又自己连上（间歇没连在一起的竞态之一）。
            if (heightChanged) {
                Saved sv2 = st.roots.get(page);
                if (sv2 != null) {
                    long nowMs = android.os.SystemClock.uptimeMillis();
                    if (nowMs - sv2.lastHeightFightAt < 2000L) sv2.fights++;
                    else sv2.fights = 1;
                    sv2.lastHeightFightAt = nowMs;
                    if (sv2.fights >= 4) {
                        sv2.fights = 0;
                        sv2.giveUpUntil = nowMs + 30000L;
                        Glass.log("Dock:番茄页根扩高停手30s（宿主反复写回高度）"
                                + page.getClass().getSimpleName());
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return changed;
    }

    /**
     * 把 content 的 navigationBars 下 inset 归零（短剧页除外）。
     *
     * Compose 页面读 WindowInsets 算底部 padding；归零后内容自己铺到屏底，
     * 这是治 Compose 自绘底色的正招。只动 navigationBars 一种 inset，
     * 状态栏 / 刘海 / 输入法一个字节都不碰。
     */
    private static void hookInsets(Activity act, final FqState st) {
        View content = null;
        try {
            content = act.findViewById(android.R.id.content);
        } catch (Throwable ignored) {
        }
        if (content == null) return;
        // content 被宿主换掉（setContentView 重建）时旧监听跟着旧 View 没了，要重挂；
        // 同一个 content 不重复挂。
        if (st.insetsHooked && st.insetsContent != null
                && st.insetsContent.get() == content) return;
        // 顶掉宿主自己的监听会连带丢掉它给顶栏/状态栏留的 padding，
        // 内容就穿过顶栏到状态栏（小红书当年同病，退出这条路才好）。
        // 先反射取出宿主原监听并链式调用，只改它返回值的 nav 下 inset。
        View.OnApplyWindowInsetsListener read = readInsetsListener(content);
        // 读到的若是我们自己上次挂的，绝不能链它——会自调用递归到栈溢出闪退。
        final View.OnApplyWindowInsetsListener orig =
                read == st.ourInsetsListener ? null : read;
        try {
            View.OnApplyWindowInsetsListener ours = new View.OnApplyWindowInsetsListener() {
                private int depth;
                @Override
                public android.view.WindowInsets onApplyWindowInsets(View v,
                                                                     android.view.WindowInsets insets) {
                    // 宿主若把我们的监听又包进它的监听链，orig 里就含我们自己，
                    // 无守卫会互调递归到栈溢出。深度封顶直接放行原值。
                    if (depth >= 2) return insets;
                    depth++;
                    try {
                        if (orig != null) {
                            android.view.WindowInsets r = orig.onApplyWindowInsets(v, insets);
                            if (r != null) insets = r;
                            if (insets.isConsumed()) return insets;
                        }
                        // 短剧已铺满、书架编辑恢复原生：insets 保持原样，
                        // 否则操作栏少了导航安全区、文字被顶出屏底。
                        if (st.drama || st.manage) return insets;
                        if (android.os.Build.VERSION.SDK_INT >= 30) {
                            int nav = android.view.WindowInsets.Type.navigationBars();
                            android.graphics.Insets in = insets.getInsets(nav);
                            android.graphics.Insets zero =
                                    android.graphics.Insets.of(in.left, in.top, in.right, 0);
                            return new android.view.WindowInsets.Builder(insets)
                                    .setInsets(nav, zero)
                                    .setInsetsIgnoringVisibility(nav, zero)
                                    .build();
                        }
                    } catch (Throwable ignored) {
                    } finally {
                        depth--;
                    }
                    return insets;
                }
            };
            st.ourInsetsListener = ours;
            content.setOnApplyWindowInsetsListener(ours);
            content.requestApplyInsets();
            st.insetsHooked = true;
            st.insetsContent = new java.lang.ref.WeakReference<View>(content);
            Glass.log("Dock:番茄 insets 监听已链宿主原监听=" + (orig != null));
        } catch (Throwable ignored) {
        }
    }


    /** 反射读 View 现有的 OnApplyWindowInsetsListener（宿主的），读不到返回 null。 */
    private static View.OnApplyWindowInsetsListener readInsetsListener(View v) {
        try {
            java.lang.reflect.Method m = View.class.getDeclaredMethod("getListenerInfo");
            m.setAccessible(true);
            Object info = m.invoke(v);
            if (info == null) return null;
            java.lang.reflect.Field f = info.getClass()
                    .getDeclaredField("mOnApplyWindowInsetsListener");
            f.setAccessible(true);
            Object l = f.get(info);
            return l instanceof View.OnApplyWindowInsetsListener
                    ? (View.OnApplyWindowInsetsListener) l : null;
        } catch (Throwable t) {
            return null;
        }
    }

    /**
     * 抬高后放开会裁掉控件的祖先裁剪：translationY 把控件推出父容器
     * 上沿时，父容器 clipChildren 默认开着，控件整条被裁没（漫剧条
     * 立马消失的另一半根因）。只放「几何上真会裁到抬高后位置」的
     * 祖先，全高祖先（pager/页面根）顶边在控件上方、本来不裁，不碰，
     * 免得滚动内容穿顶栏。
     */
    private static void unclipAncestors(View v, ViewGroup root,
                                        int liftedTop, int liftedBottom) {
        try {
            int[] loc = new int[2];
            ViewParent up = v.getParent();
            int hops = 0;
            while (up instanceof ViewGroup && up != root && hops++ < 10) {
                ViewGroup g = (ViewGroup) up;
                g.getLocationInWindow(loc);
                int gTop = loc[1] - (int) g.getTranslationY();
                int gBottom = gTop + g.getHeight();
                if (gTop > liftedTop - 2 || gBottom < liftedBottom + 2) {
                    // 同 expandRoot：滚动容器自己的裁剪不放，免书盖筛选标签。
                    if (!isVerticalScroll(g) && g.getClipChildren()) {
                        g.setClipChildren(false);
                    }
                    relaxClipToPaddingBottom(g);
                }
                up = g.getParent();
            }
        } catch (Throwable ignored) {
        }
    }

    private static boolean isOwnOrBar(View v, FqState st) {
        ViewGroup bar = st.barRef == null ? null : st.barRef.get();
        if (v == bar) return true;
        try {
            return v.getClass().getName().startsWith("com.hoverbar.");
        } catch (Throwable t) {
            return false;
        }
    }


    /** 带文字/可点/图片内容才算控件；纯背景/渐变层不抬。 */
    private static boolean hasControlContent(View v) {
        java.util.ArrayDeque<View> stack = new java.util.ArrayDeque<View>();
        stack.add(v);
        int visited = 0;
        while (!stack.isEmpty() && visited++ < 200) {
            View c = stack.poll();
            if (c == null) continue;
            try {
                if (c.isClickable()) return true;
                if (c instanceof android.widget.TextView) {
                    CharSequence t = ((android.widget.TextView) c).getText();
                    if (t != null && t.length() > 0) return true;
                }
                if (c instanceof android.widget.ImageView) return true;
            } catch (Throwable ignored) {
            }
            if (c instanceof ViewGroup) addChildren(stack, (ViewGroup) c);
        }
        return false;
    }

    /** 短剧页挂布局监听：新 item 布局同帧就补偿，不等 800ms tick（防先沉后跳）。 */
    private static void hookDramaLayout(final ViewGroup root, final FqState st) {
        if (st.dramaLayoutHooked && st.dramaLayoutRoot != null
                && st.dramaLayoutRoot.get() == root) return;
        // 换 root 先摘旧监听：旧监听不摘会累积，每趟布局多跑一遍扫描
        // （主线程重活）且强引用旧状态。摘不掉也不抛。
        try {
            ViewGroup old = st.dramaLayoutRoot == null ? null : st.dramaLayoutRoot.get();
            if (old != null && st.dramaLayoutListener != null
                    && old.getViewTreeObserver().isAlive()) {
                old.getViewTreeObserver()
                        .removeOnGlobalLayoutListener(st.dramaLayoutListener);
            }
            if (old != null && st.dramaPreDraw != null
                    && old.getViewTreeObserver().isAlive()) {
                old.getViewTreeObserver().removeOnPreDrawListener(st.dramaPreDraw);
            }
        } catch (Throwable ignored) {
        }
        st.dramaLayoutHooked = false;
        st.dramaLayoutListener = null;
        st.dramaPreDraw = null;
        try {
            android.view.ViewTreeObserver.OnGlobalLayoutListener listener =
                    new android.view.ViewTreeObserver.OnGlobalLayoutListener() {
                        @Override public void onGlobalLayout() {
                            // 闪退守卫：布局监听里抛异常会直接崩宿主，必须全包；
                            // 节流+防重入：短剧播放/弹幕会高频触发布局，每帧全树
                            // 扫描是主线程重活（ANR/被系统杀的来源之一），60ms 一趟足够。
                            try {
                                if (st.layoutPassRunning || st.applying) return;
                                if (android.os.SystemClock.uptimeMillis()
                                        < st.disabledUntil) return;
                                long now = android.os.SystemClock.uptimeMillis();
                                if (now - st.lastLayoutPass < 60L) return;
                                ViewGroup r = st.dramaLayoutRoot == null
                                        ? null : st.dramaLayoutRoot.get();
                                if (r == null || !r.isAttachedToWindow()) {
                                    // root 已离树：自摘监听，不留累积扫描。
                                    try {
                                        if (r != null && st.dramaLayoutListener != null
                                                && r.getViewTreeObserver().isAlive()) {
                                            r.getViewTreeObserver()
                                                    .removeOnGlobalLayoutListener(
                                                            st.dramaLayoutListener);
                                        }
                                    } catch (Throwable ignored2) {
                                    }
                                    st.dramaLayoutHooked = false;
                                    st.dramaLayoutListener = null;
                                    return;
                                }
                                if (r.getWidth() <= 0 || r.getHeight() <= 0) return;
                                st.lastLayoutPass = now;
                                st.layoutPassRunning = true;
                                try {
                                    int tol = (int) (24f * r.getResources()
                                            .getDisplayMetrics().density);
                                    if (st.drama) {
                                        // 短剧保留原生：控件不抬，布局监听只管非短剧页。
                                    } else {
                                        // 切 tab 新页右下悬浮元素布局同帧就抬，
                                        // 出现即在 Dock 上方，不先沉后跳。
                                        compensateFabs(r, r.getWidth(),
                                                r.getHeight(), tol, st);
                                    }
                                } finally {
                                    st.layoutPassRunning = false;
                                }
                            } catch (Throwable t) {
                                noteFault(st, "布局监听异常");
                            }
                        }
                    };
            root.getViewTreeObserver().addOnGlobalLayoutListener(listener);
            // 绘制前守卫：宿主入场/翻页动画逐帧改 translationY 时，
            // 每帧绘制前写回锁存抬高量，控件位置钉死、不漂移。
            android.view.ViewTreeObserver.OnPreDrawListener preDraw =
                    new android.view.ViewTreeObserver.OnPreDrawListener() {
                        @Override public boolean onPreDraw() {
                            try {
                                if (!st.drama) return true;
                                if (android.os.SystemClock.uptimeMillis()
                                        < st.disabledUntil) return true;
                                // WeakHashMap 直接迭代会在弱键被回收时抛
                                // ConcurrentModification，先拷贝再遍历，封顶 64。
                                int guard = 0;
                                for (java.util.Map.Entry<View, Integer> e
                                        : new ArrayList<java.util.Map.Entry<View, Integer>>(
                                                st.fallbackLift.entrySet())) {
                                    if (guard++ >= MAX_CAND) break;
                                    View v = e.getKey();
                                    Integer amt = e.getValue();
                                    if (v == null || amt == null) continue;
                                    if (v.isAttachedToWindow() && v.isShown()
                                            && v.getTranslationY() != -amt.intValue()) {
                                        v.setTranslationY(-amt.intValue());
                                    }
                                }
                            } catch (Throwable ignored) {
                            }
                            return true;
                        }
                    };
            root.getViewTreeObserver().addOnPreDrawListener(preDraw);
            st.dramaPreDraw = preDraw;
            st.dramaLayoutListener = listener;
            st.dramaLayoutHooked = true;
            st.dramaLayoutRoot = new java.lang.ref.WeakReference<ViewGroup>(root);
        } catch (Throwable ignored) {
        }
    }

    private static int compensateFabs(ViewGroup root, int rootW, int rootH,
                                      int tol, FqState st) {
        if (st.targetBottom <= 0 || rootW <= 0 || rootH <= 0) return 0;
        // 底栏不在屏上（二级/阅读页 Dock 不显示）不扫，免误抬那边的元素。
        ViewGroup bar = st.barRef == null ? null : st.barRef.get();
        if (bar == null || !bar.isAttachedToWindow() || !bar.isShown()) return 0;
        float d = root.getResources().getDisplayMetrics().density;
        if (!(d > 0f) || d > 10f) return 0;
        ArrayList<View> cand = new ArrayList<View>();
        ArrayList<int[]> geo = new ArrayList<int[]>(); // 未抬 left, top, right, bottom
        java.util.ArrayDeque<View> stack = new java.util.ArrayDeque<View>();
        stack.add(root);
        int visited = 0;
        int[] loc = new int[2];
        long scanT0 = android.os.SystemClock.uptimeMillis();
        while (!stack.isEmpty() && visited++ < 5000) {
            if ((visited & 255) == 0 && overBudget(scanT0)) break;
            View v = stack.poll();
            if (v == null) continue;
            boolean take = false;
            if (v != root && !isOwnOrBar(v, st) && isFabCandidate(v, root, rootW, rootH, d, st)) {
                v.getLocationInWindow(loc);
                int rawBottom = loc[1] + v.getHeight() - (int) v.getTranslationY();
                if (cand.size() < MAX_CAND) {
                    cand.add(v);
                    geo.add(new int[]{loc[0], rawBottom - v.getHeight(),
                            loc[0] + v.getWidth(), rawBottom});
                }
                take = true; // 最外层已认，子树不入栈防双重上抬
            }
            if (!take && !isOwnOrBar(v, st) && v instanceof ViewGroup) {
                addChildren(stack, (ViewGroup) v);
            }
        }
        // 滚动树里的候选分两种：原生悬浮（底边不随滚动变，书架橙钮）
        // 和卡片死连的内容元素（底边随滚动变，用户 2026-12-20 21:16
        // 「卡片和那个东西原生死连在一起的」）。后者抬高+守卫钉屏会和
        // 卡片拆开、滑不动：一旦量到未抬底边大幅移动，立刻还原位移、
        // 注销守卫并拉黑，之后跟卡片一起滚。
        for (int i = cand.size() - 1; i >= 0; i--) {
            View v = cand.get(i);
            if (!insideVerticalScroll(v)) continue;
            int rawBottom = geo.get(i)[3];
            Integer prev = st.fabSeenBottom.get(v);
            st.fabSeenBottom.put(v, rawBottom);
            if (prev != null && Math.abs(rawBottom - prev.intValue())
                    > (int) (40f * d)) {
                st.fabContentAttached.put(v, Boolean.TRUE);
                FanqieLayoutGuard.release(v, FanqieLayoutGuard.TRANSLATION_Y);
                if (v.getTranslationY() != 0f) v.setTranslationY(0f);
                st.fabLift.remove(v);
                cand.remove(i);
                geo.remove(i);
                Glass.log("Dock:番茄悬浮候选随卡片滚动不抬高 "
                        + v.getClass().getSimpleName()
                        + " 底边" + prev + "->" + rawBottom);
            }
        }
        // 分组同短剧：种子是组内最下那颗，组量 = 种子底边 − 目标线。
        int n = cand.size();
        Integer[] order = new Integer[n];
        for (int i = 0; i < n; i++) order[i] = i;
        java.util.Arrays.sort(order, new java.util.Comparator<Integer>() {
            @Override public int compare(Integer a, Integer b) {
                return geo.get(b)[3] - geo.get(a)[3];
            }
        });
        int maxLift = (int) (168f * d);
        int maxDrop = (int) (32f * d);
        int[] amount = new int[n];
        boolean[] assigned = new boolean[n];
        for (int oi = 0; oi < n; oi++) {
            int i = order[oi];
            if (assigned[i]) continue;
            int amt = geo.get(i)[3] - st.targetBottom;
            if (amt > maxLift) amt = maxLift;
            if (amt < -maxDrop) amt = -maxDrop;
            ArrayList<Integer> group = new ArrayList<Integer>();
            group.add(i);
            assigned[i] = true;
            amount[i] = amt;
            boolean grew = true;
            while (grew) {
                grew = false;
                for (int j = 0; j < n; j++) {
                    if (assigned[j]) continue;
                    for (int k = 0; k < group.size(); k++) {
                        int[] a = geo.get(group.get(k));
                        int[] b = geo.get(j);
                        int overlap = Math.min(a[2], b[2]) - Math.max(a[0], b[0]);
                        int narrower = Math.min(a[2] - a[0], b[2] - b[0]);
                        // 纵向相邻（间距 ≤32dp）才成组，远处的不被带得过高。
                        boolean nearY = b[1] <= a[3] + (int) (32f * d)
                                && b[3] >= a[1] - (int) (32f * d);
                        if (overlap > narrower / 2 && nearY) {
                            assigned[j] = true;
                            amount[j] = amt;
                            group.add(j);
                            grew = true;
                            break;
                        }
                    }
                }
            }
        }
        // ViewPager 邻页同形按钮会与当前页成组：种子量套过去会保留各页原生
        // 高差（书城橙钮比书架/我的高 55px 就这么来的，日志目标底边 2460、
        // 每颗量都是 312px）。与种子尺寸相近且纵向大半重叠的是邻页副本，
        // 各按自己底边对齐目标线；纵向错开的叠放控件仍用组量保相对间距。
        for (int oi = 0; oi < n; oi++) {
            int i = order[oi];
            int[] seed = geo.get(i);
            for (int j = 0; j < n; j++) {
                if (j == i || amount[j] != amount[i]) continue;
                int[] b = geo.get(j);
                int overlapY = Math.min(seed[3], b[3]) - Math.max(seed[1], b[1]);
                int shorter = Math.min(seed[3] - seed[1], b[3] - b[1]);
                int seedW = seed[2] - seed[0];
                int bW = b[2] - b[0];
                boolean sameShape = Math.abs(seedW - bW) <= Math.max(seedW, bW) / 4
                        && Math.abs((seed[3] - seed[1]) - (b[3] - b[1]))
                                <= Math.max(seed[3] - seed[1], b[3] - b[1]) / 4;
                if (sameShape && shorter > 0 && overlapY > shorter / 2) {
                    int own = b[3] - st.targetBottom;
                    if (own > maxLift) own = maxLift;
                    if (own < -maxDrop) own = -maxDrop;
                    amount[j] = own;
                }
            }
        }
        int hits = 0;
        int totalAmt = 0;
        java.util.HashSet<View> candSet = new java.util.HashSet<View>(cand);
        for (int i = 0; i < n; i++) {
            View v = cand.get(i);
            if (amount[i] != 0) {
                // 守卫登记（第7项）：抬高位移登记，宿主入场/重绑写回
                // 在分发点改回，出现即在抬高位。
                FanqieLayoutGuard.ownTranslationY(v, 0f, -amount[i]);
                if (v.getTranslationY() != -amount[i]) v.setTranslationY(-amount[i]);
            } else {
                FanqieLayoutGuard.release(v, FanqieLayoutGuard.TRANSLATION_Y);
                if (v.getTranslationY() != 0f) v.setTranslationY(0f);
            }
            if (amount[i] != 0) {
                unclipAncestors(v, root, geo.get(i)[1] - amount[i],
                        geo.get(i)[3] - amount[i]);
                st.fabLift.put(v, amount[i]);
                hits++;
                totalAmt += amount[i];
            } else {
                st.fabLift.remove(v);
            }
        }
        restoreStaleFabLifts(st, candSet);
        long sig = ((long) hits << 16) + totalAmt;
        StringBuilder detail = new StringBuilder();
        for (int i = 0; i < n && i < 8; i++) {
            sig = sig * 131L + geo.get(i)[3] * 31L + amount[i];
            detail.append(' ').append(geo.get(i)[2] - geo.get(i)[0])
                    .append('x').append(geo.get(i)[3] - geo.get(i)[1])
                    .append('@').append(geo.get(i)[3])
                    .append("->").append(amount[i]);
        }
        if (sig != st.fabDiagSig) {
            st.fabDiagSig = sig;
            Glass.log("Dock:番茄右下悬浮上抬=" + hits
                    + " 量=" + totalAmt + "px 目标底边=" + st.targetBottom
                    + " 候选" + detail);
            if (hits > 0) {
                StringBuilder names = new StringBuilder();
                for (int i2 = 0; i2 < n && names.length() < 120; i2++) {
                    names.append(cand.get(i2).getClass().getSimpleName())
                            .append('@').append(geo.get(i2)[3]).append("->")
                            .append(amount[i2]).append(' ');
                }
                com.hoverbar.app.Evidence.ok("抬高", 0L, "hook:raise",
                        "番茄右下悬浮 hits=" + hits + " 目标底边=" + st.targetBottom
                                + " 明细=" + names.toString().trim());
            }
        }
        return hits;
    }

    /** 右下悬浮元素几何判据。已抬的按未抬底边判（当前底边 − translationY）。 */
    private static boolean isFabCandidate(View v, ViewGroup root, int rootW, int rootH,
                                          float d, FqState st) {
        if (!v.isShown()) return false;
        // 已确认和卡片死连随滚动走的，永不抬高钉屏。
        if (st.fabContentAttached.containsKey(v)) return false;
        int w = v.getWidth();
        int h = v.getHeight();
        if (w < 32f * d || w > 300f * d) return false;
        if (h < 28f * d || h > 140f * d) return false;
        // 宿主自己在用 translationY（入场/拖动动画）别打架，我们抬的值除外。
        float ty = v.getTranslationY();
        Integer prev = st.fabLift.get(v);
        // 宿主小偏移（≤16dp）不否决，几何按实际 ty 还原（同短剧条）。
        if (ty != 0f && Math.abs(ty) > 16f * d
                && (prev == null || ty != -prev.intValue())) return false;
        int[] loc = new int[2];
        v.getLocationInWindow(loc);
        int rawBottom = loc[1] + h - (int) ty;
        int rawTop = rawBottom - h;
        int right = loc[0] + w;
        // 贴右缘（容忍右内边距），左界在右部。
        if (right < rootW - 48f * d) return false;
        if (loc[0] < rootW * 0.3f) return false;
        // 底边压过目标线（Dock 上方 4dp）才需要抬；顶边在屏幕下部，
        // 底边不超出屏底太多（屏外 pager 邻页/半藏元素不认）。
        // 例外：右下方形圆钮（书城/书架/我的橙色创作钮）原生底边已在
        // 目标线上方 32dp 内时也认，往下对齐到同一条线，三页同高；
        // 其它控件不下压，免把本该在高处的元素拉下来。
        boolean strictRound = w >= 36f * d && w <= 72f * d
                && h >= 36f * d && h <= 72f * d
                && Math.abs(w - h) <= Math.max(w, h) / 4;
        if (rawBottom <= st.targetBottom + 2f * d
                && !(strictRound && rawBottom > st.targetBottom - 32f * d)) return false;
        if (rawBottom > rootH + 24f * d) return false;
        if (rawTop < rootH * 0.5f) return false;
        if (!hasControlContent(v)) return false;
        // 滚动容器里的元素多是列表项，抬了会跟着列表走；但书架右下
        // 悬浮控件就挂在滚动树里，一刀切否决它永远抬不起来（用户反馈）。
        // 滚动树里只认严格悬浮形：贴右缘 24dp 内、宽 ≤240dp、高 ≤110dp
        // （列表项通常整宽，进不了这个形）。
        boolean inScroll = false;
        ViewParent p = v.getParent();
        int hops = 0;
        while (p instanceof View && p != root && hops++ < 24) {
            String cn = p.getClass().getName();
            if (cn.contains("RecyclerView") || cn.contains("ScrollView")
                    || cn.contains("ListView")) {
                inScroll = true;
                break;
            }
            p = ((View) p).getParent();
        }
        if (inScroll && (right < rootW - 24f * d
                || w > 240f * d || h > 110f * d)) return false;
        return true;
    }

    /**
     * 清理不再是候选的旧抬高：祖先已被整组抬（双重）、已离树、未抬底边
     * 已不压目标线 —— 还原。宿主改了 translationY 的只销账不碰；
     * 隐藏但还在树上的保留，显示时同帧已在位。
     */
    private static void restoreStaleFabLifts(FqState st,
                                             java.util.HashSet<View> candSet) {
        try {
            for (java.util.Map.Entry<View, Integer> e
                    : new ArrayList<java.util.Map.Entry<View, Integer>>(
                            st.fabLift.entrySet())) {
                View v = e.getKey();
                if (v == null || candSet.contains(v)) continue;
                int rec = e.getValue() == null ? 0 : e.getValue().intValue();
                float ty = v.getTranslationY();
                if (ty != -rec) {
                    FanqieLayoutGuard.release(v, FanqieLayoutGuard.TRANSLATION_Y);
                    st.fabLift.remove(v);
                    continue;
                }
                boolean ancestorLifted = false;
                ViewParent up = v.getParent();
                int hops = 0;
                while (up instanceof View && hops++ < 32) {
                    if (candSet.contains(up)) { ancestorLifted = true; break; }
                    up = up.getParent();
                }
                int[] loc = new int[2];
                v.getLocationInWindow(loc);
                int unliftedBottom = loc[1] - (int) ty + v.getHeight();
                if (ancestorLifted || !v.isAttachedToWindow()
                        || unliftedBottom <= st.targetBottom + 1) {
                    FanqieLayoutGuard.release(v, FanqieLayoutGuard.TRANSLATION_Y);
                    v.setTranslationY(0f);
                    st.fabLift.remove(v);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static void restoreFabLifts(FqState st) {
        try {
            for (java.util.Map.Entry<View, Integer> e
                    : new ArrayList<java.util.Map.Entry<View, Integer>>(
                            st.fabLift.entrySet())) {
                View v = e.getKey();
                int amt = e.getValue() == null ? 0 : e.getValue().intValue();
                if (v != null) FanqieLayoutGuard.release(v, FanqieLayoutGuard.TRANSLATION_Y);
                if (v != null && v.getTranslationY() == -amt) {
                    v.setTranslationY(0f);
                }
            }
        } catch (Throwable ignored) {
        }
        st.fabLift.clear();
    }

    /** 把 expandRoot 扩过的页根/pager 按记账原值还原（进短剧页保留原生用）。
     * 记账保留，离开短剧 expandRoot 会重新断言铺底。祖先层扩高没记账，
     * 不在这里还原（多为裁剪放开，无底色影响）。 */
    private static void restoreExpandedRoots(FqState st) {
        try {
            for (java.util.Map.Entry<View, Saved> e
                    : new ArrayList<java.util.Map.Entry<View, Saved>>(
                            st.roots.entrySet())) {
                View v = e.getKey();
                Saved sv = e.getValue();
                // 进短剧保留原生：还原先注销守卫（第7项）。
                if (v != null) FanqieLayoutGuard.release(v, FanqieLayoutGuard.HEIGHT
                        | FanqieLayoutGuard.BOTTOM_MARGIN | FanqieLayoutGuard.PADDING_BOTTOM);
                if (v == null || sv == null || !v.isAttachedToWindow()) continue;
                try {
                    ViewGroup.LayoutParams lp = v.getLayoutParams();
                    int restoreH = FanqieLayoutGuard.isViewPager2Page(v)
                            || FanqieLayoutGuard.isViewPager2Inner(v)
                            ? ViewGroup.LayoutParams.MATCH_PARENT : sv.height;
                    if (lp != null && lp.height != restoreH) {
                        lp.height = restoreH;
                        if (restoreH == ViewGroup.LayoutParams.MATCH_PARENT) {
                            lp.width = ViewGroup.LayoutParams.MATCH_PARENT;
                        }
                        if (lp instanceof ViewGroup.MarginLayoutParams) {
                            ((ViewGroup.MarginLayoutParams) lp).bottomMargin
                                    = sv.bottomMargin;
                        }
                        v.setLayoutParams(lp);
                    }
                    if (v.getPaddingBottom() != sv.paddingBottom) {
                        v.setPadding(v.getPaddingLeft(), v.getPaddingTop(),
                                v.getPaddingRight(), sv.paddingBottom);
                    }
                    // 裁剪一并恢复原生：高度还原了但顶部 clipBounds 还按
                    // 铺底时裁，编辑页标题被压、整页比原生高一截。
                    if (v instanceof ViewGroup) {
                        clearTopClipBounds((ViewGroup) v);
                        ((ViewGroup) v).setClipToPadding(true);
                    }
                } catch (Throwable ignored) {
                }
            }
        } catch (Throwable ignored) {
        }
        // 祖先层扩高不还原值（既有语义），但守卫注销：短剧页宿主
        // 写回祖先高度不再被分发点改回，离开短剧 expandRoot 重新登记。
        releaseGuardAncestors(st);
    }

    private static void releaseGuardAncestors(FqState st) {
        for (View g : new ArrayList<View>(st.guardAncestors.keySet())) {
            if (g != null) FanqieLayoutGuard.release(g,
                    FanqieLayoutGuard.HEIGHT | FanqieLayoutGuard.BOTTOM_MARGIN);
        }
        st.guardAncestors.clear();
    }

    private static void restoreDramaCompensation(FqState st) {
        try {
            for (java.util.Map.Entry<View, Integer> e
                    : new ArrayList<java.util.Map.Entry<View, Integer>>(
                            st.fallbackLift.entrySet())) {
                View v = e.getKey();
                int amt = e.getValue() == null ? 0 : e.getValue().intValue();
                if (v != null) FanqieLayoutGuard.release(v, FanqieLayoutGuard.TRANSLATION_Y);
                if (v != null && v.getTranslationY() == -amt) {
                    v.setTranslationY(0f);
                }
            }
        } catch (Throwable ignored) {
        }
        st.fallbackLift.clear();
    }

    /** 平台收起判定探针：现在是不是短剧页（选中文字/整屏视频面）。 */
    public static boolean isDramaPageOf(Activity act, ViewGroup bar) {
        try {
            if (act == null || bar == null || act.getWindow() == null) return false;
            // 触摸路径每按一次就跑：500ms 缓存，防大树扫描压在手势上。
            FqState st = FQ.get(act);
            long now = android.os.SystemClock.uptimeMillis();
            if (st != null && now - st.dramaProbeAt < 500L) return st.dramaProbeVal;
            View decor = act.getWindow().getDecorView();
            if (!(decor instanceof ViewGroup)) return false;
            ViewGroup root = (ViewGroup) decor;
            if (root.getWidth() <= 0 || root.getHeight() <= 0) return false;
            boolean val = isDramaPage(bar, root, root.getWidth(), root.getHeight());
            if (st != null) {
                st.dramaProbeAt = now;
                st.dramaProbeVal = val;
            }
            return val;
        } catch (Throwable t) {
            return false;
        }
    }

    private static boolean isDramaPage(ViewGroup bar, ViewGroup root, int rootW, int rootH) {
        try {
            String label = selectedLabelText(bar);
            if (label != null && label.contains("短剧")) return true;
            if (label != null && label.length() > 0) return false;
        } catch (Throwable ignored) {
        }
        // 文字读不到：整屏视频表面 = 短剧页。带节点预算：这条探针在每次按下
        // 触摸时都会跑，无预算全树扫描是主线程重活。
        return hasFullscreenVideo(root, rootW, rootH, 0, new int[]{4000});
    }

    private static boolean hasFullscreenVideo(View v, int rootW, int rootH, int depth,
                                              int[] budget) {
        if (v == null || depth > 14) return false;
        if (budget != null && budget[0]-- <= 0) return false;
        try {
            if ((v instanceof SurfaceView || v instanceof TextureView)
                    && v.getWidth() >= rootW * 0.9f && v.getHeight() >= rootH * 0.8f
                    && v.isShown()) return true;
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                int n = g.getChildCount();
                for (int i = 0; i < n && i < 24 && i < g.getChildCount(); i++) {
                    if (hasFullscreenVideo(g.getChildAt(i), rootW, rootH, depth + 1,
                            budget)) return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static boolean isComposeView(View v) {
        try {
            String n = v.getClass().getName();
            return n.contains("ComposeView") || n.contains("ComposeHost")
                    || n.contains("androidx.compose");
        } catch (Throwable t) {
            return false;
        }
    }
}
