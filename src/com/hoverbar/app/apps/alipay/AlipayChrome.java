package com.hoverbar.app.apps.alipay;

import android.app.Activity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.LinearLayout;
import android.widget.RelativeLayout;

import com.hoverbar.app.Glass;

import java.lang.ref.WeakReference;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * 支付宝页面规则：底色去除（壳层预登记守卫 + 内容链真铺屏底）。
 *
 * 日志判读（0.2.37，2026-12-17 17:25 上传，含反馈时段）：
 * 原生底栏 TabWidget 1280x192 @0,2515，底边 2707，屏高 2772；
 * 伴生壳 FrameLayout 1280x257（高出底栏 65px，正好导航条那截）
 * 在 17:25:11 / 22 / 36 被反复「压掉」，底色摘掉只出现一次
 * （17:25:20），采样恒 luma 240 纯色。两条根子：
 *  ① 壳层子层多，逐帧 stripGuard 的容器判据（孩子 ≤4）放不进来，
 *     只能等 200ms 轮询压 alpha；切 tab 宿主重建/写回壳层，
 *     轮询到之前那条白带已经上屏——用户看到底色没去除。
 *     且 clearBackground 当下无底色不登记（丝目同病），宿主之后
 *     写上的底色逐帧守卫压不住。
 *  ② 内容停在底栏上沿、窗口比屏底短 65px，Dock 后面根本没有
 *     页面像素，壳摘干净了透出的还是窗口纯色（luma 240）。
 *
 * 2026-12-18 14:02 用户再报白色底色（日志 13:39 上传、内容到
 * 13:38:56、无支付宝行，不覆盖反馈时段，以下为代码审计）：
 * AlipaySweep.noContentPull()=true，控制器 takeOverBand 里
 * pullContentUnder/bleedContent/growContentToBottom 整条被
 * !noContentPull 门控跳过，bandFill=true 也够不着（在同一分支
 * 内）；这里此前只有壳层守卫 + zeroNavInsets。zeroNavInsets 只
 * 挂 android.R.id.content，支付宝自有 inset/死高度容器不受它
 * 管，内容从没真铺到屏底——壳摘干净后 Dock 后透窗口/页面白底。
 *
 * 修法（只动这一家，同丝目 5d86e53/电信 f946b88 口径）：
 * 底栏整棵子树 + 整宽薄壳祖先链 guardBackground 预登记（当下
 * 没底色也登记，宿主写回绘制前同帧摘掉）；导航 inset 归零；
 * 另加自家 expand 内容链铺底（不翻 noContentPull，避免平台
 * pull/bleed 叠加）：只选一条内容链（整宽、底边停在底栏上沿
 * 附近、高过半屏的容器链，上限 8 层，避开底栏子树/Dock 层/
 * 覆盖层，粘性选择，切页还原不在链内/离树/隐藏/底边被宿主
 * 收回的）；非滚动容器只补高到屏底不加 padding（子内容真
 * 铺），真滚动容器（RecyclerView/NestedScrollView/ScrollView/
 * ListView，ViewPager2 除外）补高 + paddingBottom+=ext +
 * clipToPadding=false（末项可滚到 Dock 上方）；RelativeLayout
 * ABOVE 底栏规则摘除记账还原；weight 子项收下方纯占位条；
 * 锚底控件下沉进 Dock 区的只抬控件本身到 Dock 上方固定
 * 4dp、切页还原、无升起过程；不刷猜测色。
 * 视频格保留原生（videoKeepNative，经 AlipayLiquidTabPort.
 * maintain → AlipayHostChrome → AlipayAdapter 最小接线传到
 * 这里，此前门控传不到 Chrome）时停 expand 并还原全部记账。
 *
 * 2026-12-19 01:46 用户再报理财/视频还有底色（最新日志上传
 * 01:26、零支付宝行，不覆盖反馈，以下代码审计）：视频格底色
 * 是上面保留原生口径的直接结果——停 expand 后内容停在底栏
 * 上沿，Dock 后透窗口/页面纯色。理财格疑似 H5/RN/Compose
 * 页面：badClass 把 webview/react/hippo/yoga/compose 容器整
 * 类排除出内容链，链只扩到它们的外壳，内层页面底边仍停在
 * 底栏上沿；且只选一条粘性链，切格后旧格根仍是候选时会
 * 继续扩旧分支、新格分支进 skip[4] 不扩。
 * 修法：视频格只保留控件原生（不抬锚底控件），铺底照跑；
 * badClass 容器作链内叶子只补高（不加 padding、不下钻）；
 * 所有高过半屏的顶层候选根各扩一条链，不再只扩粘性一条。
 *
 * 2026-12-19 用户对比截图再报：视频格底部整块（搜索条/不
 * 喜欢/文案）明显比原生高一截，量测正好一个导航栏 65px，
 * 下面露白带。铺底照跑 + inset 归零 + 壳层摘底正是顶上去
 * 的手，推翻上一条：视频格 inset 放行、壳层守卫停、铺底
 * 链停并还原全部记账，底部回原生高度（导航栏黑底在控制
 * 器 applyNavBar，展开 Dock 后透的是原生黑底不是白带）。
 */
public final class AlipayChrome {

    private AlipayChrome() {}

    private static final int MAX_CHAIN = 24; // 多格根各一条链（五格）

    private static final WeakHashMap<Activity, Long> INSETS_HOOKED =
            new WeakHashMap<Activity, Long>();
    /** 视频格 inset 原样放行（不归零）：底部内容回原生高度。 */
    private static final WeakHashMap<Activity, Boolean> INSETS_PASSTHROUGH =
            new WeakHashMap<Activity, Boolean>();
    private static long lastLogSig = Long.MIN_VALUE;

    private static final class Saved {
        int lpHeight;        // 原 LayoutParams.height（可能是 -1/-2/0）
        int paddingBottom;   // 原 paddingBottom
        boolean clipToPadding;
        boolean changedClip;
        int nativeH;         // 首次扩前的实测高度
        int ext;             // 本次延伸量
        int desiredH;        // 我们写进去的 lp.height
        boolean weight;      // 竖排 LinearLayout 的 weight 子项：不写显式高度
        boolean padComp;     // 滚动容器才 padding 补偿；非滚动只补高真铺底
        boolean justExpanded; // 本趟刚改高（锚底控件预测下沉量用）
        int aboveRule;       // 原 RelativeLayout ABOVE 规则目标 id（0=没有/没摘）
        String aboveName = ""; // ABOVE 目标类名（诊断）
    }

    private static final class Cand {
        View v;
        int top, w, h, depth;
        boolean scrollable;
    }

    private static final class State {
        final WeakHashMap<View, Saved> saved = new WeakHashMap<View, Saved>();
        /** 被收起的纯占位条 → 原 lp.height（还原用）。 */
        final WeakHashMap<View, Integer> spacers = new WeakHashMap<View, Integer>();
        /** 被抬的锚底控件 → [原 bottomMargin, 目标 bottomMargin]。 */
        final WeakHashMap<View, int[]> raised = new WeakHashMap<View, int[]>();
        WeakReference<View> rootRef;
        WeakReference<View> contentRef;
        View.OnLayoutChangeListener listener;
        long lastPass;
        long lastListenerFix;
        int origBarH;
        String diagSig = "";
    }

    private static final WeakHashMap<Activity, State> STATES =
            new WeakHashMap<Activity, State>();

    public static void apply(Activity act, ViewGroup bar, int origBarH) {
        apply(act, bar, origBarH, false);
    }

    public static void apply(Activity act, ViewGroup bar, int origBarH,
                             boolean keepNativeVideo) {
        apply(act, bar, origBarH, keepNativeVideo, false);
    }

    public static void apply(Activity act, ViewGroup bar, int origBarH,
                             boolean keepNativeVideo, boolean force) {
        if (act == null || bar == null) return;
        State st = STATES.get(act);
        if (st == null) {
            st = new State();
            STATES.put(act, st);
        }
        if (origBarH > 0) st.origBarH = origBarH;
        // 视频格底部回原生高度（用户 2026-12-19 对比截图：有 Dock
        // 时搜索条/不喜欢/文案整块比原生高一截——量测正好高一个
        // 导航栏 65px，下面还露白带）：inset 归零、壳层守卫摘底、
        // 铺底链补高/padding 补偿、锚底抬高全是把底部整块顶上去
        // 的手，视频格一律停并还原记账，底部只剩原生布局。底栏
        // 本身的透明遮罩在 suppressChrome，Dock 替换不受影响。
        boolean prevPass = Boolean.TRUE.equals(INSETS_PASSTHROUGH.get(act));
        INSETS_PASSTHROUGH.put(act, keepNativeVideo);
        try {
            zeroNavInsets(act);
            if (prevPass != keepNativeVideo) {
                View content = act.findViewById(android.R.id.content);
                if (content != null) content.requestApplyInsets();
            }
            if (!keepNativeVideo) guardShell(bar, origBarH);
        } catch (Throwable ignored) {
        }
        if (keepNativeVideo) {
            try {
                int n = restoreAll(st);
                st.rootRef = null;
                if (n > 0) {
                    st.diagSig = "";
                    Glass.log("Dock:支付宝视频格底部回原生，还原铺底 " + n + " 处");
                }
            } catch (Throwable ignored) {
            }
            return;
        }
        try {
            if (act.isFinishing() || act.isDestroyed()) {
                restoreAll(st);
                unhook(st);
                return;
            }
            long now = android.os.SystemClock.uptimeMillis();
            // 支付宝卡顿降频：铺底全树扫节流 400ms→800ms（与控制器 LiquidTabPort 降频同档）；
            // 底色急扫窗 force 时 200ms 一趟，铺底出现即定不跳，稳态照旧 800ms。
            if (now - st.lastPass < (force ? 200L : 800L)) return;
            st.lastPass = now;
            hookLayoutListener(act, bar, st);
            // 视频格保留原生只保留控件位置（不抬锚底控件），
            // 铺底照跑——停铺底正是视频格底色还在的根子。
            pass(act, bar, st, !keepNativeVideo);
        } catch (Throwable ignored) {
        }
    }

    // ------------------------------------------------------------------ 主流程

    private static void pass(Activity act, ViewGroup bar, State st,
                             boolean raiseControls) {
        View rootV = bar.getRootView();
        if (!(rootV instanceof ViewGroup)) return;
        ViewGroup root = (ViewGroup) rootV;
        int rootW = root.getWidth();
        int rootH = root.getHeight();
        if (rootW <= 0 || rootH <= 0) return;
        int[] bloc = new int[2];
        bar.getLocationInWindow(bloc);
        int barH = st.origBarH > 0 ? st.origBarH : Math.max(1, bar.getHeight());
        // 底栏被压矮时 bloc 是底边：按「底边 − 原栏高」还原上沿。
        int barTop = bloc[1] + bar.getHeight() - barH;
        float d = act.getResources().getDisplayMetrics().density;
        int tol = (int) (32f * d);
        // 底栏不在屏底/被宿主藏起（推送页/键盘/二级页）：不铺，
        // 已扩的全部还原，免得锚底元素被留在屏外或串到二级页。
        // 底栏底边允许差一个导航栏的距离（窗口短 65px 那截）。
        if (bar.getVisibility() != View.VISIBLE || barTop <= 0
                || barTop + barH < rootH - (int) (64f * d)) {
            int n = restoreAll(st);
            st.rootRef = null;
            if (n > 0) {
                st.diagSig = "";
                Glass.log("Dock:支付宝底栏不在屏底，还原铺底 " + n + " 处");
            }
            return;
        }

        Set<View> barAncestors = Collections.newSetFromMap(
                new IdentityHashMap<View, Boolean>());
        for (ViewParent p = bar.getParent(); p instanceof View;
                p = ((View) p).getParent()) {
            barAncestors.add((View) p);
        }

        int[] skip = new int[5]; // 0=坏类 1=线性兄弟 2=底栏祖先 3=离屏 4=其它分支
        ArrayList<Cand> cands = new ArrayList<Cand>();
        ArrayDeque<View> stack = new ArrayDeque<View>();
        stack.add(root);
        int visited = 0;
        while (!stack.isEmpty() && visited++ < 5000) {
            View v = stack.poll();
            if (v == null) continue;
            // 不进底栏子树、自家 Dock 层、覆盖/自绘类容器：它们
            // 的子层不许进链（玻璃层整屏同几何，最容易被误选）。
            if (v != bar && v instanceof ViewGroup && !noDescend(v)) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) {
                    stack.add(g.getChildAt(i));
                }
            }
            if (v == root || v == bar) continue;
            if (!v.isShown() || v.getWidth() < rootW * 0.8f) continue;
            if (v.getHeight() < rootH * 0.25f) continue;
            int[] loc = new int[2];
            v.getLocationInWindow(loc);
            int bottom = loc[1] + v.getHeight();
            boolean savedBefore = st.saved.containsKey(v);
            if (savedBefore && bottom < barTop - tol) {
                // 宿主把已扩容器收回去了（键盘/弹层/换页复用）：
                // 还原，不再顶回去。
                restoreOne(st, v);
                continue;
            }
            boolean nearBar = bottom >= barTop - tol
                    && bottom <= barTop + barH + tol;
            if (!nearBar && !savedBefore) continue;
            if (loc[0] < -tol || loc[0] > rootW * 0.2f
                    || loc[0] + v.getWidth() < rootW * 0.8f) {
                skip[3]++;
                continue;
            }
            if (barAncestors.contains(v)) {
                skip[2]++;
                continue;
            }
            // badClass（WebView/RN/Compose 等）不再整类排除：
            // 理财这类页面内层正是它们，排除后底边停在底栏上
            // 沿。它们作链内叶子只补高、不加 padding（expand
            // 里 isScrollContainer 对它们恒 false），不下钻
            // （noDescend 已挡）。自家 Dock 层仍排除。
            if (v.getClass().getName().startsWith("com.hoverbar")) {
                skip[0]++;
                continue;
            }
            if (linearSiblingBelow(v, bar, d, barH)) {
                skip[1]++;
                continue;
            }
            Cand c = new Cand();
            c.v = v;
            c.top = loc[1];
            c.w = v.getWidth();
            c.h = v.getHeight();
            c.depth = depth(v);
            c.scrollable = scrollableLike(v);
            cands.add(c);
        }

        // 选最外层内容根：没有候选祖先、高过半屏的那些里挑一个
        // （粘性优先，其次高+带滚动）；链内层可矮于半屏（列表
        // 常在页头下方），根必须过半屏才认是内容链。
        Cand chosen = null;
        View sticky = st.rootRef == null ? null : st.rootRef.get();
        for (Cand c : cands) {
            if (hasCandAncestor(c, cands)) continue;
            if (c.h <= rootH / 2) continue;
            if (c.v == sticky) {
                chosen = c;
                break;
            }
            if (chosen == null || score(c, rootH) > score(chosen, rootH)) {
                chosen = c;
            }
        }
        ArrayList<Cand> chain = new ArrayList<Cand>();
        if (chosen != null) {
            // 所有高过半屏的顶层候选根各扩一条链：切格后旧格
            // 粘性根仍是候选时，只扩一条会漏掉当前格（理财）。
            ArrayList<Cand> roots = new ArrayList<Cand>();
            for (Cand c : cands) {
                if (!hasCandAncestor(c, cands) && c.h > rootH / 2) {
                    roots.add(c);
                }
            }
            for (Cand c : cands) {
                boolean in = false;
                for (Cand r : roots) {
                    if (c == r || isAncestor(r.v, c.v)) { in = true; break; }
                }
                if (in) chain.add(c);
                else skip[4]++;
            }
            Collections.sort(chain, new java.util.Comparator<Cand>() {
                @Override public int compare(Cand a, Cand b) {
                    return a.depth - b.depth;
                }
            });
            if (chain.size() > MAX_CHAIN) {
                // 超限时保最外层 + 滚动容器 + 最深的几层。
                ArrayList<Cand> kept = new ArrayList<Cand>();
                kept.add(chain.get(0));
                for (Cand c : chain) {
                    if (kept.size() < MAX_CHAIN && c.scrollable
                            && !kept.contains(c)) kept.add(c);
                }
                for (int i = chain.size() - 1; i >= 0
                        && kept.size() < MAX_CHAIN; i--) {
                    if (!kept.contains(chain.get(i))) kept.add(chain.get(i));
                }
                chain = kept;
                Collections.sort(chain, new java.util.Comparator<Cand>() {
                    @Override public int compare(Cand a, Cand b) {
                        return a.depth - b.depth;
                    }
                });
            }
            st.rootRef = new WeakReference<View>(chosen.v);
        } else {
            st.rootRef = null;
        }

        // 不在当前链内的已扩容器全部还原（切页/离树/隐藏/结构
        // 变化不留残留、不串格）。
        Set<View> inChain = Collections.newSetFromMap(
                new IdentityHashMap<View, Boolean>());
        for (Cand c : chain) inChain.add(c.v);
        int restored = 0;
        Iterator<Map.Entry<View, Saved>> it = st.saved.entrySet().iterator();
        while (it.hasNext()) {
            View v = it.next().getKey();
            if (v == null || !inChain.contains(v)) {
                if (v != null) restoreValues(v, st.saved.get(v));
                it.remove();
                restored++;
            }
        }

        int maxExt = barH + (int) (128f * d);
        int tab = selectedTab(bar);
        StringBuilder detail = new StringBuilder();
        int expanded = 0;
        for (Cand c : chain) {
            int ext = expand(c, root, bar, rootH, maxExt, barH, d, st, tab);
            Saved svd = st.saved.get(c.v);
            if (detail.length() > 0) detail.append(' ');
            detail.append(c.v.getClass().getSimpleName())
                    .append(' ').append(c.w).append('x').append(c.h)
                    .append('@').append(c.top)
                    .append(" 原底=").append(svd == null
                            ? c.top + c.h : c.top + svd.nativeH)
                    .append(" 补底=").append(svd == null || ext <= 0
                            || svd.weight
                            ? c.top + c.h : c.top + svd.desiredH)
                    .append("+ext").append(Math.max(0, ext))
                    .append(" pad=").append(c.v.getPaddingBottom())
                    .append(svd != null && svd.padComp ? " 滚动" : " 非滚动");
            if (svd != null && svd.aboveRule != 0) {
                detail.append(" ABOVE摘(").append(svd.aboveName).append(')');
            }
            if (svd != null && svd.weight) detail.append(" weight收占位");
            if (ext > 0) expanded++;
        }
        if (chain.isEmpty()) restoreSpacers(st);
        // 锚底控件：非滚动容器真铺底后锚底子项下沉到 Dock 后，
        // 只抬控件本身到 Dock 上方固定 4dp（出现即在抬高位）。
        String raisedDetail = raiseControls
                ? raiseAnchoredControls(st, chosen, bar, rootH, d) : "视频保留原生不抬";

        String sig = tab + "|" + expanded + "|" + detail + "|"
                + skip[0] + "," + skip[1] + "," + skip[2] + ","
                + skip[3] + "," + skip[4] + "|" + restored
                + "|" + raisedDetail + "|" + rootH + "," + barTop;
        if (!sig.equals(st.diagSig)) {
            st.diagSig = sig;
            Glass.log("Dock:支付宝铺底链 格=" + tab
                    + " 窗口底=" + rootH + " 栏上沿=" + barTop
                    + " 候选=" + cands.size() + " 已扩=" + expanded
                    + " 还原=" + restored
                    + " 跳过[坏类=" + skip[0] + " 线性兄弟=" + skip[1]
                    + " 底栏祖先=" + skip[2] + " 离屏=" + skip[3]
                    + " 其它分支=" + skip[4] + "] 扫描=" + visited
                    + " 明细:" + (detail.length() == 0 ? "无" : detail)
                    + " 锚底抬=" + (raisedDetail.length() == 0
                            ? "无" : raisedDetail));
            if (raisedDetail.indexOf('→') >= 0) {
                com.hoverbar.app.Evidence.ok("抬高", 0L, "hook:raise", raisedDetail);
            }
        }
    }

    /** 选中格下标（诊断判读五格用；读不到 -1，不参与判据）。 */
    private static int selectedTab(ViewGroup bar) {
        try {
            for (int i = 0; i < bar.getChildCount(); i++) {
                View item = bar.getChildAt(i);
                if (item != null && item.isSelected()) return i;
            }
        } catch (Throwable ignored) {
        }
        return -1;
    }

    /**
     * 补高到屏底。滚动容器 paddingBottom 同步加 ext 补偿 +
     * clipToPadding=false（末项可滚到 Dock 上方）；非滚动容器只
     * 补高不加 padding，子内容真铺屏底。返回 ext（&lt;=0 没扩）。
     */
    private static int expand(Cand c, ViewGroup root, ViewGroup bar,
                              int rootH, int maxExt, int barH, float d,
                              State st, int tab) {
        View page = c.v;
        try {
            ViewGroup.LayoutParams lp = page.getLayoutParams();
            if (lp == null) return 0;
            Saved sv = st.saved.get(page);
            if (sv == null) {
                sv = new Saved();
                sv.lpHeight = lp.height;
                sv.paddingBottom = page.getPaddingBottom();
                sv.clipToPadding = page instanceof ViewGroup
                        && ((ViewGroup) page).getClipToPadding();
                sv.nativeH = c.h;
                sv.weight = isWeightChild(page);
                st.saved.put(page, sv);
            } else {
                // 宿主改写了原值（换了内容/规格）：采纳新原值，
                // 不拿旧账顶回去。weight 子项 lp.height 本就是
                // 0/权重规格，不参与改写判定。
                if (!sv.weight && lp.height != sv.desiredH
                        && lp.height != sv.lpHeight) {
                    sv.lpHeight = lp.height;
                    sv.nativeH = c.h;
                }
                int pad = page.getPaddingBottom();
                if (pad != sv.paddingBottom + sv.ext
                        && pad != sv.paddingBottom) {
                    sv.paddingBottom = pad;
                }
            }
            int desiredH = rootH - Math.max(0, c.top);
            int ext = desiredH - sv.nativeH;
            // 首页频道行被顶栏遮（用户 2026-12-21 13:14 两图对照，日志
            // 13:08/13:14 格=0）：链里有一层 RelativeLayout 1280x2447
            // 要 ext325 才补到屏底（其余层 ext65 正好导航条那截），
            // 把它拉长 325px 会把整页内容往上顶、频道行钻到黄色顶栏
            // 底下，Dock 后采到的也是这层白底（luma 240）。只在首页
            // 格 0 封顶：延伸超过底栏高+32dp 的层不扩（已扩的还原），
            // 其余 ext65 的层照常铺底、内容从 Dock 后过；理财/视频/
            // 消息/我的页口径不动。
            if (tab == 0 && ext > barH + (int) (32f * d)) {
                if (sv.ext != 0) restoreValues(page, sv);
                st.saved.remove(page);
                return 0;
            }
            if (ext <= 0 || ext > maxExt) {
                // 已扩过但现在算不出合理延伸（宿主改了结构/顶
                // 边）：还原旧账，不留旧 desiredH 被监听顶回去。
                if (sv.ext != 0) restoreValues(page, sv);
                st.saved.remove(page);
                return 0;
            }
            sv.ext = ext;
            sv.desiredH = desiredH;
            sv.padComp = isScrollContainer(page);
            sv.justExpanded = false;
            // 内容若 layout_above 底栏（或装着底栏的薄壳），
            // RelativeLayout 把底边钉死在底栏上沿，显式高度只
            // 顶移顶边、内容永远铺不到 Dock 后。摘掉这条 ABOVE
            // 再扩高：顶边不动、底边延伸到屏底。ABOVE 指向别
            // 的控件（底部横幅等）不摘，不改宿主其它布局。
            // 原目标 id 记账，还原时写回；宿主改写成新目标也
            // 采纳新值再摘，不拿旧账顶回去。
            if (!sv.weight && lp instanceof RelativeLayout.LayoutParams) {
                RelativeLayout.LayoutParams rlp =
                        (RelativeLayout.LayoutParams) lp;
                int above = rlp.getRules()[RelativeLayout.ABOVE];
                if (above != 0 && aboveTargetsBar(root, bar, above, barH)) {
                    sv.aboveRule = above;
                    View target = root.findViewById(above);
                    sv.aboveName = target == null ? "id" + above
                            : target.getClass().getSimpleName();
                    rlp.addRule(RelativeLayout.ABOVE, 0);
                    page.setLayoutParams(rlp);
                }
            }
            if (sv.weight) {
                // weight 子项写显式高度会被权重分配吃掉：收起
                // 下方纯占位条，权重自己把内容根铺到父容器底。
                if (collapseSpacersAfter(page, barH, d, st) > 0) {
                    sv.justExpanded = true;
                }
            } else {
                // 守卫登记：补高目标登记，宿主写回在分发点改回；
                // 还原路径先注销再写原值。
                AlipayLayoutGuard.ownHeight(page, sv.lpHeight, desiredH);
                if (lp.height != desiredH) {
                    lp.height = desiredH;
                    page.setLayoutParams(lp);
                    sv.justExpanded = true;
                }
            }
            if (sv.padComp) {
                int wantPad = sv.paddingBottom + ext;
                AlipayLayoutGuard.ownPaddingBottom(
                        page, sv.paddingBottom, wantPad);
                if (page.getPaddingBottom() != wantPad) {
                    page.setPadding(page.getPaddingLeft(),
                            page.getPaddingTop(),
                            page.getPaddingRight(), wantPad);
                }
                if (page instanceof ViewGroup
                        && ((ViewGroup) page).getClipToPadding()) {
                    ((ViewGroup) page).setClipToPadding(false);
                    sv.changedClip = true;
                }
            } else {
                // 非滚动：不加 padding，子内容真铺屏底。旧账里
                // 若留过补偿 pad 还原回原值、注销守卫、clip 写回。
                AlipayLayoutGuard.release(
                        page, AlipayLayoutGuard.PADDING_BOTTOM);
                if (page.getPaddingBottom() != sv.paddingBottom
                        && page.getPaddingBottom()
                                == sv.paddingBottom + ext) {
                    page.setPadding(page.getPaddingLeft(),
                            page.getPaddingTop(),
                            page.getPaddingRight(), sv.paddingBottom);
                }
                if (sv.changedClip && page instanceof ViewGroup) {
                    ((ViewGroup) page).setClipToPadding(sv.clipToPadding);
                    sv.changedClip = false;
                }
            }
            return ext;
        } catch (Throwable ignored) {
            return 0;
        }
    }

    /** ABOVE 目标是不是底栏本身/装着底栏的壳/贴屏底的薄带。 */
    private static boolean aboveTargetsBar(ViewGroup root, ViewGroup bar,
                                           int aboveId, int barH) {
        try {
            if (aboveId == bar.getId() && aboveId != View.NO_ID) return true;
            View target = root.findViewById(aboveId);
            if (target == null) return false;
            if (target == bar || isAncestor(target, bar)) return true;
            int[] loc = new int[2];
            target.getLocationInWindow(loc);
            return target.getHeight() > 0
                    && target.getHeight() <= barH * 1.7f
                    && loc[1] + target.getHeight() >= root.getHeight() - barH;
        } catch (Throwable ignored) {
            return false;
        }
    }

    // ------------------------------------------------------------------ 还原

    /** 只还原仍是我们写的值；宿主已改写的一律不覆盖。 */
    private static void restoreValues(View v, Saved sv) {
        if (v == null || sv == null) return;
        // 还原先注销守卫，否则写回原值会被分发点改回目标。
        AlipayLayoutGuard.release(v, AlipayLayoutGuard.HEIGHT
                | AlipayLayoutGuard.PADDING_BOTTOM);
        try {
            ViewGroup.LayoutParams lp = v.getLayoutParams();
            boolean lpChanged = false;
            if (!sv.weight && lp != null && lp.height == sv.desiredH
                    && sv.desiredH != 0) {
                lp.height = sv.lpHeight;
                lpChanged = true;
            }
            // ABOVE 规则写回（宿主已改写成别的目标就不覆盖）。
            if (sv.aboveRule != 0
                    && lp instanceof RelativeLayout.LayoutParams) {
                RelativeLayout.LayoutParams rlp =
                        (RelativeLayout.LayoutParams) lp;
                if (rlp.getRules()[RelativeLayout.ABOVE] == 0) {
                    rlp.addRule(RelativeLayout.ABOVE, sv.aboveRule);
                    lpChanged = true;
                }
            }
            if (lpChanged && lp != null) v.setLayoutParams(lp);
            if (sv.ext != 0
                    && v.getPaddingBottom() == sv.paddingBottom + sv.ext) {
                v.setPadding(v.getPaddingLeft(), v.getPaddingTop(),
                        v.getPaddingRight(), sv.paddingBottom);
            }
            if (sv.changedClip && v instanceof ViewGroup) {
                ((ViewGroup) v).setClipToPadding(sv.clipToPadding);
            }
        } catch (Throwable ignored) {
        }
    }

    private static void restoreOne(State st, View v) {
        Saved sv = st.saved.remove(v);
        restoreValues(v, sv);
    }

    /** 还原全部记账：已扩链 + 占位条 + 锚底抬高。返回链还原数。 */
    private static int restoreAll(State st) {
        int n = 0;
        Iterator<Map.Entry<View, Saved>> it = st.saved.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<View, Saved> e = it.next();
            if (e.getKey() != null) {
                restoreValues(e.getKey(), e.getValue());
                n++;
            }
            it.remove();
        }
        restoreSpacers(st);
        restoreRaised(st, null);
        return n;
    }

    // ------------------------------------------------------------------ 监听

    /**
     * 布局一变只复核已扩链有没有被宿主写回（廉价，不全扫、
     * 不在回调里找新根）。宿主切 tab 重设 LayoutParams 时同一
     * 帧补回，避免白带闪一帧。
     */
    private static void hookLayoutListener(final Activity act,
                                           final ViewGroup bar,
                                           final State st) {
        View content = act.findViewById(android.R.id.content);
        if (content == null) return;
        View hooked = st.contentRef == null ? null : st.contentRef.get();
        if (hooked == content && st.listener != null) return;
        if (hooked != null && st.listener != null) {
            hooked.removeOnLayoutChangeListener(st.listener);
        }
        st.contentRef = new WeakReference<View>(content);
        st.listener = new View.OnLayoutChangeListener() {
            @Override
            public void onLayoutChange(View v, int l, int t, int r, int b,
                                       int ol, int ot, int orr, int ob) {
                try {
                    if (act.isFinishing() || act.isDestroyed()) {
                        restoreAll(st);
                        return;
                    }
                    long now = android.os.SystemClock.uptimeMillis();
                    if (now - st.lastListenerFix < 50L) return;
                    st.lastListenerFix = now;
                    int[] bloc = new int[2];
                    bar.getLocationInWindow(bloc);
                    float d = act.getResources()
                            .getDisplayMetrics().density;
                    int tol = (int) (32f * d);
                    for (Map.Entry<View, Saved> e
                            : new ArrayList<Map.Entry<View, Saved>>(
                                    st.saved.entrySet())) {
                        View page = e.getKey();
                        Saved sv = e.getValue();
                        if (page == null || sv == null
                                || !page.isAttachedToWindow()) continue;
                        int[] loc = new int[2];
                        page.getLocationInWindow(loc);
                        int barTop = bloc[1] + bar.getHeight()
                                - (st.origBarH > 0
                                        ? st.origBarH : bar.getHeight());
                        if (loc[1] + page.getHeight() < barTop - tol) {
                            restoreOne(st, page);
                            continue;
                        }
                        ViewGroup.LayoutParams lp = page.getLayoutParams();
                        boolean lpChanged = false;
                        if (!sv.weight && lp != null && sv.desiredH > 0
                                && lp.height != sv.desiredH
                                && lp.height == sv.lpHeight) {
                            lp.height = sv.desiredH;
                            lpChanged = true;
                        }
                        // 宿主切 tab 把 ABOVE 规则写回来：同帧再
                        // 摘（只摘我们记账过的那条），底边不回缩。
                        if (sv.aboveRule != 0
                                && lp instanceof RelativeLayout.LayoutParams) {
                            RelativeLayout.LayoutParams rlp =
                                    (RelativeLayout.LayoutParams) lp;
                            int above = rlp.getRules()[RelativeLayout.ABOVE];
                            if (above != 0) {
                                sv.aboveRule = above;
                                rlp.addRule(RelativeLayout.ABOVE, 0);
                                lpChanged = true;
                            }
                        }
                        if (lpChanged && lp != null) page.setLayoutParams(lp);
                        int wantPad = sv.paddingBottom + sv.ext;
                        if (sv.padComp
                                && page.getPaddingBottom() == sv.paddingBottom
                                && page.getPaddingBottom() != wantPad) {
                            page.setPadding(page.getPaddingLeft(),
                                    page.getPaddingTop(),
                                    page.getPaddingRight(), wantPad);
                        }
                    }
                } catch (Throwable ignored) {
                }
            }
        };
        content.addOnLayoutChangeListener(st.listener);
    }

    private static void unhook(State st) {
        try {
            View hooked = st.contentRef == null ? null : st.contentRef.get();
            if (hooked != null && st.listener != null) {
                hooked.removeOnLayoutChangeListener(st.listener);
            }
        } catch (Throwable ignored) {
        }
        st.listener = null;
        st.contentRef = null;
    }

    // ------------------------------------------------------------------ 判据

    /** 不进链也不下钻的容器：自家 Dock 层、Compose 自绘、WebView、视频表面、覆盖层。 */
    private static boolean noDescend(View v) {
        try {
            String cn = v.getClass().getName().toLowerCase(Locale.ROOT);
            return cn.startsWith("com.hoverbar") || cn.contains("compose")
                    || cn.contains("webview") || cn.contains("surface")
                    || cn.contains("texture") || cn.contains("overlay");
        } catch (Throwable t) {
            return true;
        }
    }

    /** padding 补偿无效或不该动的容器（同 noDescend 口径，另含 RN/Yoga 自绘）。 */
    private static boolean badClass(View v) {
        try {
            String cn = v.getClass().getName().toLowerCase(Locale.ROOT);
            return noDescend(v) || cn.contains("yoga")
                    || cn.contains("react") || cn.contains("hippo");
        } catch (Throwable t) {
            return true;
        }
    }

    /**
     * 真滚动容器：padding 补偿只给它们（末项滚到 Dock 上方）。
     * ViewPager2 不算（横向翻页，纵向真铺底）。
     */
    private static boolean isScrollContainer(View v) {
        try {
            String cn = v.getClass().getName().toLowerCase(Locale.ROOT);
            if (cn.contains("viewpager")) return false;
            return cn.contains("recyclerview") || cn.contains("nestedscroll")
                    || cn.contains("scrollview") || cn.contains("listview");
        } catch (Throwable t) {
            return false;
        }
    }

    private static boolean scrollableLike(View v) {
        try {
            String cn = v.getClass().getName().toLowerCase(Locale.ROOT);
            return cn.contains("recyclerview") || cn.contains("scrollview")
                    || cn.contains("listview") || cn.contains("viewpager")
                    || cn.contains("nestedscroll");
        } catch (Throwable t) {
            return false;
        }
    }

    private static int score(Cand c, int rootH) {
        return c.h + (c.scrollable ? rootH / 10 : 0);
    }

    /**
     * 锚底控件抬到 Dock 上方固定 4dp。非滚动容器真铺底后，锚
     * 在父容器底的子项（RelativeLayout ALIGN_PARENT_BOTTOM /
     * FrameLayout gravity bottom / ConstraintLayout
     * bottomToBottomOf parent）下沉到 Dock 后；只抬控件本身
     * bottomMargin，出现即在抬高位、无升起过程。本趟刚补高的
     * 祖先还没布局，预测下沉量取刚扩祖先 ext 的最大值（嵌套
     * 链只沉一份）。滚动容器内的子项不碰（跟着滚）；切格/离
     * 树/不再锚底的还原。返回本趟抬高明细（诊断）。
     */
    private static String raiseAnchoredControls(State st, Cand chosen,
                                                ViewGroup bar, int rootH,
                                                float d) {
        Set<View> seen = Collections.newSetFromMap(
                new IdentityHashMap<View, Boolean>());
        StringBuilder detail = new StringBuilder();
        try {
            if (chosen != null) {
                int dockTop = rootH - (int) ((com.hoverbar.app.DockPrefs.HEIGHT_DP
                        + com.hoverbar.app.DockPrefs.BOTTOM_GAP_DP) * d);
                int targetBottom = dockTop - (int) (4f * d);
                int maxCtrlH = (int) (96f * d);
                ArrayDeque<View> stack = new ArrayDeque<View>();
                stack.add(chosen.v);
                int budget = 3000;
                while (!stack.isEmpty() && budget-- > 0) {
                    View v = stack.poll();
                    if (v == null) continue;
                    if (v != bar && v instanceof ViewGroup && !noDescend(v)) {
                        ViewGroup g = (ViewGroup) v;
                        for (int i = 0; i < g.getChildCount(); i++) {
                            stack.add(g.getChildAt(i));
                        }
                    }
                    if (v == chosen.v || v == bar || !v.isShown()) continue;
                    if (st.saved.containsKey(v)) continue;
                    int h = v.getHeight();
                    if (h <= 0 || h > maxCtrlH) continue;
                    if (!anchoredBottom(v)) continue;
                    if (insideScrollContainer(v, chosen.v)) continue;
                    ViewGroup.LayoutParams lp = v.getLayoutParams();
                    if (!(lp instanceof ViewGroup.MarginLayoutParams)) continue;
                    int[] loc = new int[2];
                    v.getLocationInWindow(loc);
                    int pending = 0;
                    for (ViewParent p = v.getParent(); p instanceof View;
                            p = ((View) p).getParent()) {
                        Saved asv = st.saved.get(p);
                        if (asv != null && asv.justExpanded && !asv.padComp) {
                            pending = Math.max(pending, asv.ext);
                        }
                        if (p == chosen.v) break;
                    }
                    int predictedBottom = loc[1] + h + pending;
                    ViewGroup.MarginLayoutParams mlp =
                            (ViewGroup.MarginLayoutParams) lp;
                    int[] rec = st.raised.get(v);
                    if (predictedBottom <= targetBottom + 2) {
                        if (rec != null) {
                            seen.add(v);
                            if (detail.length() > 0) detail.append(' ');
                            detail.append(v.getClass().getSimpleName())
                                    .append('@').append(predictedBottom);
                        }
                        continue;
                    }
                    int delta = predictedBottom - targetBottom;
                    int orig = rec != null ? rec[0] : mlp.bottomMargin;
                    int target = mlp.bottomMargin + delta;
                    AlipayLayoutGuard.ownBottomMargin(v, orig, target);
                    mlp.bottomMargin = target;
                    v.setLayoutParams(mlp);
                    st.raised.put(v, new int[]{orig, target});
                    seen.add(v);
                    if (detail.length() > 0) detail.append(' ');
                    detail.append(v.getClass().getSimpleName())
                            .append('@').append(predictedBottom)
                            .append("→").append(targetBottom);
                }
            }
        } catch (Throwable ignored) {
        }
        restoreRaised(st, seen);
        return detail.toString();
    }

    /** 还原不在 keep 内的锚底抬高（keep=null 全还原），防串格。 */
    private static void restoreRaised(State st, Set<View> keep) {
        Iterator<Map.Entry<View, int[]>> it = st.raised.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<View, int[]> e = it.next();
            View v = e.getKey();
            if (v != null && keep != null && keep.contains(v)) continue;
            if (v != null) {
                AlipayLayoutGuard.release(
                        v, AlipayLayoutGuard.BOTTOM_MARGIN);
                try {
                    ViewGroup.LayoutParams lp = v.getLayoutParams();
                    if (lp instanceof ViewGroup.MarginLayoutParams
                            && ((ViewGroup.MarginLayoutParams) lp).bottomMargin
                                    == e.getValue()[1]) {
                        ((ViewGroup.MarginLayoutParams) lp).bottomMargin =
                                e.getValue()[0];
                        v.setLayoutParams(lp);
                    }
                } catch (Throwable ignored) {
                }
            }
            it.remove();
        }
    }

    private static boolean anchoredBottom(View v) {
        try {
            ViewGroup.LayoutParams lp = v.getLayoutParams();
            if (lp instanceof RelativeLayout.LayoutParams) {
                return ((RelativeLayout.LayoutParams) lp)
                        .getRules()[RelativeLayout.ALIGN_PARENT_BOTTOM] != 0;
            }
            if (lp instanceof android.widget.FrameLayout.LayoutParams) {
                int g = ((android.widget.FrameLayout.LayoutParams) lp).gravity;
                return (g & android.view.Gravity.VERTICAL_GRAVITY_MASK)
                        == android.view.Gravity.BOTTOM;
            }
            // ConstraintLayout bottomToBottomOf=parent(0)：反射读，
            // 不引 AndroidX 依赖；bottomToTopOf 底栏的不算（位置
            // 不随父容器补高下沉）。
            if (lp.getClass().getName().contains("ConstraintLayout")) {
                java.lang.reflect.Field f = lp.getClass()
                        .getField("bottomToBottom");
                return f.getInt(lp) != -1;
            }
            return false;
        } catch (Throwable t) {
            return false;
        }
    }

    private static boolean insideScrollContainer(View v, View stopAt) {
        for (ViewParent p = v.getParent(); p instanceof View;
                p = ((View) p).getParent()) {
            if (isScrollContainer((View) p)) return true;
            if (p == stopAt) break;
        }
        return false;
    }

    /**
     * 竖排 LinearLayout 里下方还有可见的非底栏兄弟：补高会把兄
     * 弟整段推到屏外。下方只有底栏/纯占位条/薄底带层时放行
     * （推走/收起它们不吃真内容）；有真内容兄弟仍跳过。
     */
    private static boolean linearSiblingBelow(View v, ViewGroup bar,
                                              float d, int barH) {
        try {
            ViewParent p = v.getParent();
            if (!(p instanceof LinearLayout)) return false;
            LinearLayout parent = (LinearLayout) p;
            if (parent.getOrientation() != LinearLayout.VERTICAL) return false;
            int idx = parent.indexOfChild(v);
            if (idx < 0) return false;
            int minH = (int) (8f * d);
            int thinH = barH + (int) (32f * d);
            for (int i = idx + 1; i < parent.getChildCount(); i++) {
                View sib = parent.getChildAt(i);
                if (sib == null || sib == bar || isAncestor(sib, bar)) continue;
                if (sib.getVisibility() != View.VISIBLE
                        || sib.getHeight() <= minH) continue;
                if (isPlainSpacer(sib, parent.getWidth(), thinH)) continue;
                if (sib.getHeight() <= thinH
                        && sib.getWidth() >= parent.getWidth() * 0.8f) {
                    continue; // 薄底带层：补高把它推到屏外正是要的效果
                }
                return true;
            }
            return false;
        } catch (Throwable t) {
            return false;
        }
    }

    /** 纯占位条：plain View、整宽、不可点、高度不超过底栏量级。 */
    private static boolean isPlainSpacer(View v, int parentW, int maxH) {
        try {
            if (v.getClass() != View.class) return false;
            if (v.isClickable() || v.isLongClickable()) return false;
            if (parentW > 0 && v.getWidth() < parentW * 0.8f) return false;
            int h = v.getHeight();
            return h > 0 && h <= maxH;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** 竖排 LinearLayout 里的 weight>0 子项：写显式高度会被权重分配吃掉。 */
    private static boolean isWeightChild(View v) {
        try {
            if (!(v.getParent() instanceof LinearLayout)) return false;
            if (((LinearLayout) v.getParent()).getOrientation()
                    != LinearLayout.VERTICAL) {
                return false;
            }
            ViewGroup.LayoutParams lp = v.getLayoutParams();
            return lp instanceof LinearLayout.LayoutParams
                    && ((LinearLayout.LayoutParams) lp).weight > 0f;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /**
     * 收起 weight 内容根下方紧挨着的纯占位条，让权重把腾出的
     * 高度分给内容根。中间隔着真内容兄弟就停手。返回新收起数。
     */
    private static int collapseSpacersAfter(View page, int barH, float d,
                                            State st) {
        int n = 0;
        try {
            LinearLayout parent = (LinearLayout) page.getParent();
            int idx = parent.indexOfChild(page);
            if (idx < 0) return 0;
            int maxH = barH + (int) (32f * d);
            for (int i = idx + 1; i < parent.getChildCount(); i++) {
                View sib = parent.getChildAt(i);
                if (sib == null || sib.getVisibility() == View.GONE) continue;
                if (!isPlainSpacer(sib, parent.getWidth(), maxH)) break;
                ViewGroup.LayoutParams slp = sib.getLayoutParams();
                if (slp == null) continue;
                if (!st.spacers.containsKey(sib)) {
                    st.spacers.put(sib, slp.height);
                }
                AlipayLayoutGuard.ownHeight(sib, st.spacers.get(sib), 0);
                if (slp.height == 0) continue;
                slp.height = 0;
                sib.setLayoutParams(slp);
                n++;
            }
        } catch (Throwable ignored) {
        }
        return n;
    }

    private static void restoreSpacers(State st) {
        Iterator<Map.Entry<View, Integer>> it = st.spacers.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<View, Integer> e = it.next();
            try {
                View v = e.getKey();
                if (v != null) {
                    AlipayLayoutGuard.release(v, AlipayLayoutGuard.HEIGHT);
                }
                if (v != null && e.getValue() != null) {
                    ViewGroup.LayoutParams lp = v.getLayoutParams();
                    if (lp != null && lp.height == 0) {
                        lp.height = e.getValue();
                        v.setLayoutParams(lp);
                    }
                }
            } catch (Throwable ignored) {
            }
            it.remove();
        }
    }

    private static boolean isAncestor(View anc, View v) {
        if (anc == null || v == null) return false;
        for (ViewParent p = v.getParent(); p instanceof View;
                p = ((View) p).getParent()) {
            if (p == anc) return true;
        }
        return false;
    }

    private static boolean hasCandAncestor(Cand c, ArrayList<Cand> cands) {
        for (Cand o : cands) {
            if (o != c && isAncestor(o.v, c.v)) return true;
        }
        return false;
    }

    private static int depth(View v) {
        int n = 0;
        for (ViewParent p = v.getParent(); p instanceof View;
                p = ((View) p).getParent()) n++;
        return n;
    }

    // ------------------------------------------------------------------ 壳层守卫

    /**
     * 底栏子树 + 整宽薄壳祖先预登记逐帧守卫。
     * 祖先只认「整宽（≥屏宽 90%）且高 ≤ 底栏高 1.7 倍」的壳层
     * （日志壳 257 / 栏 192 = 1.34 倍）；再往上的整屏容器一碰就停，
     * 不摘页面内容背景。
     */
    private static void guardShell(ViewGroup bar, int origBarH) {
        View root = bar.getRootView();
        int rootW = root == null ? 0 : root.getWidth();
        int barH = origBarH > 0 ? origBarH : bar.getHeight();
        guardTree(bar);
        int shells = 0;
        StringBuilder desc = new StringBuilder();
        ViewParent p = bar.getParent();
        int hops = 0;
        while (p instanceof ViewGroup && hops++ < 5) {
            ViewGroup a = (ViewGroup) p;
            int w = a.getWidth();
            int h = a.getHeight();
            if (rootW <= 0 || barH <= 0) break;
            if (w < rootW * 0.9f || h <= 0 || h > barH * 1.7f) break;
            guardTree(a);
            shells++;
            if (desc.length() > 0) desc.append(' ');
            desc.append(a.getClass().getSimpleName()).append(' ')
                    .append(w).append('x').append(h)
                    .append(" 子=").append(a.getChildCount());
            p = a.getParent();
        }
        long sig = ((long) shells << 32) | (bar.getHeight() & 0xffffffffL);
        if (sig != lastLogSig) {
            lastLogSig = sig;
            Glass.log("Dock:支付宝壳层守卫 壳=" + shells + " [" + desc + "]"
                    + " 底栏=" + bar.getWidth() + "x" + bar.getHeight()
                    + " 窗口底=" + (root == null ? 0 : root.getHeight()));
        }
    }

    /** 整棵子树预登记（不看可见性/尺寸，当下没底色也登记）。 */
    private static void guardTree(View root) {
        ArrayDeque<View> queue = new ArrayDeque<View>();
        queue.add(root);
        int budget = 400;
        while (!queue.isEmpty() && budget-- > 0) {
            View v = queue.poll();
            if (v == null) continue;
            AlipaySelfMask.guardBackground(v);
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) {
                    queue.add(g.getChildAt(i));
                }
            }
        }
    }

    /**
     * content 导航栏下内边距归零：宿主内容自己铺到物理屏底，
     * Dock 后透真内容。只动 navigationBars，状态栏/刘海/输入法不碰
     * （支付宝自家一份不串家）。自有 inset/死高度容器不受它管，
     * 那部分由上面的 expand 内容链补。
     */
    private static void zeroNavInsets(final Activity act) {
        // 宿主滚动/换页会覆盖 content 的 inset 监听，旧版装一次就
        // 永远返回，首页下滑导航栏底色就跑回来。2 秒节流重装，
        // 覆盖后最多 2 秒恢复内容铺屏底。
        Long last = INSETS_HOOKED.get(act);
        long nowMs = android.os.SystemClock.uptimeMillis();
        if (last != null && nowMs - last < 2000L) return;
        View content = null;
        try {
            content = act.findViewById(android.R.id.content);
        } catch (Throwable ignored) {
        }
        if (content == null) return;
        try {
            content.setOnApplyWindowInsetsListener(
                    new View.OnApplyWindowInsetsListener() {
                @Override
                public android.view.WindowInsets onApplyWindowInsets(
                        View v, android.view.WindowInsets insets) {
                    // 视频格原样放行：归零会让宿主底部整块上移一个
                    // 导航栏高（见 apply 视频格注释）。
                    if (Boolean.TRUE.equals(INSETS_PASSTHROUGH.get(act))) {
                        return insets;
                    }
                    try {
                        if (android.os.Build.VERSION.SDK_INT >= 30) {
                            int nav = android.view.WindowInsets.Type
                                    .navigationBars();
                            android.graphics.Insets in = insets.getInsets(nav);
                            android.graphics.Insets zero =
                                    android.graphics.Insets.of(
                                            in.left, in.top, in.right, 0);
                            return new android.view.WindowInsets.Builder(insets)
                                    .setInsets(nav, zero)
                                    .setInsetsIgnoringVisibility(nav, zero)
                                    .build();
                        }
                    } catch (Throwable ignored) {
                    }
                    return insets;
                }
            });
            content.requestApplyInsets();
            INSETS_HOOKED.put(act, nowMs);
            Glass.log("Dock:支付宝导航inset归零（内容铺到屏底）");
        } catch (Throwable ignored) {
        }
    }
}
