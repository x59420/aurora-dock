package com.hoverbar.app.apps.telecom;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.view.Window;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.RelativeLayout;

import com.hoverbar.app.Glass;

import java.lang.ref.WeakReference;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * 中国电信的页面规则。
 *
 * 0.2.24 真机反馈：底色去掉了，但「会有东西消失」（未指明元素，无电信日志行，
 * 以下为代码排查）。旧版消失机制（多条叠加，每条都足以吃掉一个元素）：
 * ① 全树扫描把每个整宽高容器都 expand：嵌套链每一层都补高，竖排 LinearLayout
 *    里内容根下面的兄弟（底部按钮条/横幅）被整段推到屏外；底栏本身也可能被推走。
 * ② expand 把 paddingBottom 归零：宿主预留的那截（通常=底栏高）被吃掉，
 *    锚底子项在补高之外再下沉一截（合计约 2 个底栏高），沉到 Dock 背后/屏外；
 *    列表最后一项也再也滚不到 Dock 上方。
 * ③ 平台层同时在跑 pullContentUnder（负底边距）+ growContentToBottom（补高）
 *    + bleedContent/relaxScrollInsets（全子树 padding 归零），与这里的 expand
 *    叠加成两三倍延伸。已在 TelecomSweep/TelecomAdapter 关掉平台让位
 *    （noContentPull=true、bandFill=false），布局改动只由这里一家负责。
 * ④ saved 原值从不还原：容器被宿主复用/切页/键盘顶起时仍被强制补到屏底；
 *    布局监听每次变化全树重扫并在布局回调里同步写，宿主动画/重排被打架。
 *
 * 现在的做法（保持铺底效果，只收窄作用面）：
 * · 只选一条内容链：最外层内容根 + 它子树内的候选（上限 8 处），其它分支
 *   （覆盖层/弹层/离屏 pager 页）一律不碰；选择带粘性，切页不来回换根。
 * · 滚动容器补高多少，paddingBottom 就加多少（原值+ext）+clipToPadding=false：
 *   列表末项能滚到 Dock 上方、绘制延伸到屏底。非滚动容器只补高不加
 *   padding，子内容真铺屏底（见下 2026-12-18 白带根因）。
 * · 竖排 LinearLayout 里下方还有可见非底栏兄弟的候选跳过（扩它会把兄弟推走）；
 *   Compose/WebView/视频/RN/overlay 类容器跳过（padding 补偿对它们无效，
 *   锚底内容会真下沉），靠其父链的背景铺底。
 * · 切页/结构变化还原：不在当前链内、离树、隐藏、或底边被宿主收回到底栏
 *   上沿上方（键盘/弹层/推送页）时，按原值还原（宿主已改写的值不覆盖）。
 * · 布局监听只廉价复核已扩链的漂移（不再全树扫描），全扫只在 apply 节拍里。
 *
 * 0.2.30 真机：底色还是没有去除（日志 22:31 上传、用户 22:31:58 才报，
 * 日志里没有电信段，以下为代码审计）。两条漏检叠加：
 * ① 内容根若在竖排 LinearLayout 里、下方压着一条纯占位条（联通官方包
 *    main_layout 已实证同结构：weight 内容根 + 50dp 占位条 + 浮动底栏），
 *    linearSiblingBelow 把它整棵跳过，单链铺底从没触发，玻璃后透出
 *    TabHost/窗口的纯色底；且 weight 子项写显式高度会被权重分配吃掉，
 *    就算放行也扩不动。
 * ② 平台 stripGuard 的容器口子只放行孩子 <=4 个、高度 <=1.4 倍底栏的
 *    包装容器；电信包装层孩子多于 4 个（五格 + 分隔线）或带导航栏
 *    inset 高过 1.4 倍时，背景永远摘不掉。
 * 对策（只动电信这一家）：下方只有纯占位条/薄底带层/底栏的候选放行，
 * weight 子项不写显式高度、改收起下方纯占位条让权重铺满（padding 同步
 * 加 ext 补偿，内容盒不动）；另在本家 pass 里自有清底带：整宽、贴底栏带、
 * 高度 <=2.2 倍底栏（或装着底栏的包装层）的层只摘背景/前景 drawable，
 * 不动 alpha、不动子 View，Compose/WebView/视频/列表/RN 受保护类跳过。
 * 诊断行带清底带命中明细，下一版日志能定点是哪一层。
 *
 * 0.2.32 真机：底色还是没有去除（日志 01:43 上传、用户 01:52 才报，
 * 日志里没有电信段）。这次拿官方包 activity_main 对结构（13.3.0 与
 * 14.0.0 同一布局）：根 RelativeLayout 背景透明，内容 ViewPager2
 * layout_above 底栏（底边锚在底栏上沿），底栏白色 LinearLayout
 * alignParentBottom，另有一条整宽 ImageView 灰色投影线 layout_above
 * 底栏。漏检根子：expand 给 pager 写显式高度时，RelativeLayout 的
 * ABOVE 规则把底边钉死在底栏上沿，高度变大只让顶边上移，内容从没
 * 铺到 Dock 后面，玻璃后透出的是透明根后面的窗口白底——清底带摘
 * 背景摘不到这一层（它根本没有背景）。对策：扩高前摘掉 ABOVE 规则
 * （原值记账、还原时写回、布局监听里防宿主写回），顶边不动、底边
 * 延伸到屏底；那条投影线 ImageView（无 src、整宽、薄、贴底栏上沿）
 * 一并只摘背景。诊断行带 ABOVE 摘除明细。
 *
 * 2026-12-18 真机（0.2.40 日志五格都切过）：白色底色一直有。几何已扩满
 * 2772、原生栏已压、窗口底已同步同色，白带不是原生栏/导航栏/decor 两色。
 * 根因：expand 给链上每一层补高 ext 同时 paddingBottom+=ext，178px 延伸带
 * 只有白色背景、真内容钉在 2594 上方，Dock 后纯白空带——历次改法都在给
 * 空带刷色，从没让内容真铺进去。对策：只有滚动容器（RecyclerView/
 * NestedScrollView 等）保留 padding 补偿+clipToPadding=false；非滚动容器
 * （ViewPager2/FrameLayout/RelativeLayout/SmartRefreshLayout）只补高不加
 * padding，子内容真铺屏底；锚底控件下沉到 Dock 后的只抬控件本身到
 * Dock 上方固定 4dp；内容真铺底后删 syncWindowBg 刷窗口色（保留诊断，
 * 不刷猜测色）；诊断补每层 paddingBottom 与内容盒底边。
 */
public final class TelecomChrome {

    private TelecomChrome() {}

    private static final int MAX_CHAIN = 8;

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
        long lastIconCaptureAt;
        long lastNavCheckAt;
        int origBarH;
        String diagSig = "";
        String bandDiagSig = "";
        String iconDiagSig = "";
    }

    private static final WeakHashMap<Activity, State> STATES = new WeakHashMap<Activity, State>();

    /** 自家导航 inset 监听器（认身份，宿主顶掉就重装）。 */
    private static View.OnApplyWindowInsetsListener navInsetListener;

    public static void apply(Activity act, ViewGroup bar, int origBarH) {
        apply(act, bar, origBarH, false);
    }

    /** force=底色急扫窗：铺底全树扫节流 800ms→200ms，出现即定不跳。 */
    public static void apply(Activity act, ViewGroup bar, int origBarH, boolean force) {
        TelecomWindowChain.apply(act, bar);
        if (act == null || bar == null) return;
        State st = STATES.get(act);
        if (st == null) {
            st = new State();
            STATES.put(act, st);
        }
        if (origBarH > 0) st.origBarH = origBarH;
        if (act.isFinishing() || act.isDestroyed()) {
            restoreAll(st);
            unhook(act, st);
            return;
        }
        long now0 = android.os.SystemClock.uptimeMillis();
        try {
            // 卡顿降频：inset 反射核查 2 秒一次、图标抓取未齐 1 秒/齐了 30 秒一次，
            // 不再每轮 apply（400ms）都反射+扫格子。
            if (now0 - st.lastNavCheckAt >= 2000L) {
                st.lastNavCheckAt = now0;
                ensureNavInsetZero(act);
            }
            boolean iconsDone = true;
            for (int i = 1; i <= 3 && iconsDone; i++) {
                if (TelecomGlyphs.captured(i, false) == null
                        || TelecomGlyphs.captured(i, true) == null) iconsDone = false;
            }
            if (now0 - st.lastIconCaptureAt >= (iconsDone ? 30000L : 1000L)) {
                st.lastIconCaptureAt = now0;
                captureTabIcons(act, bar, st);
            }
        } catch (Throwable ignored) {
        }
        long now = android.os.SystemClock.uptimeMillis();
        if (now - st.lastPass < (force ? 200L : 800L)) return;
        st.lastPass = now;
        try {
            hookLayoutListener(act, bar, st);
            pass(act, bar, st);
        } catch (Throwable ignored) {
        }
    }

    // ------------------------------------------------------------------ 主流程

    private static void pass(Activity act, ViewGroup bar, State st) {
        View rootV = bar.getRootView();
        if (!(rootV instanceof ViewGroup)) return;
        ViewGroup root = (ViewGroup) rootV;
        int rootW = root.getWidth();
        int rootH = root.getHeight();
        if (rootW <= 0 || rootH <= 0) return;
        int[] bloc = new int[2];
        bar.getLocationInWindow(bloc);
        int barH = st.origBarH > 0 ? st.origBarH : Math.max(1, bar.getHeight());
        // 底栏压成 0 高时 bloc 是底边：按「底边 − 原栏高」还原上沿。
        int barTop = bloc[1] + bar.getHeight() - barH;
        float d = act.getResources().getDisplayMetrics().density;
        int tol = (int) (32f * d);
        if (barTop <= 0) return;
        // 底栏不在屏底（推送页/键盘/宿主收起底栏）：不铺，已扩的全部还原，
        // 免得锚底元素被留在屏外。底栏底边允许差一个导航栏的距离。
        if (barTop + barH < rootH - (int) (64f * d)) {
            int n = restoreAll(st);
            if (n > 0) Glass.log("Dock:电信底栏不在屏底，还原铺底 " + n + " 处");
            st.rootRef = null;
            return;
        }

        Set<View> barAncestors = Collections.newSetFromMap(new IdentityHashMap<View, Boolean>());
        for (ViewParent p = bar.getParent(); p instanceof View; p = ((View) p).getParent()) {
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
            if (v != bar && v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) stack.add(g.getChildAt(i));
            }
            if (v == root || v == bar) continue;
            if (!v.isShown() || v.getWidth() < rootW * 0.8f) continue;
            if (v.getHeight() < rootH * 0.25f) continue;
            int[] loc = new int[2];
            v.getLocationInWindow(loc);
            int bottom = loc[1] + v.getHeight();
            boolean savedBefore = st.saved.containsKey(v);
            if (savedBefore && bottom < barTop - tol) {
                // 宿主把已扩容器收回去了（键盘/弹层/换页复用）：还原，不再顶回去。
                restoreOne(st, v);
                continue;
            }
            boolean nearBar = bottom >= barTop - tol && bottom <= barTop + barH + tol;
            if (!nearBar && !savedBefore) continue;
            if (loc[0] < -tol || loc[0] > rootW * 0.2f || loc[0] + v.getWidth() < rootW * 0.8f) {
                skip[3]++;
                continue;
            }
            if (barAncestors.contains(v)) {
                skip[2]++;
                continue;
            }
            if (badClass(v)) {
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

        // 选最外层内容根：没有候选祖先的那些里挑一个（粘性优先，其次高+带滚动）。
        Cand chosen = null;
        View sticky = st.rootRef == null ? null : st.rootRef.get();
        for (Cand c : cands) {
            if (hasCandAncestor(c, cands)) continue;
            if (c.v == sticky) {
                chosen = c;
                break;
            }
            if (chosen == null || score(c, rootH) > score(chosen, rootH)) chosen = c;
        }
        ArrayList<Cand> chain = new ArrayList<Cand>();
        if (chosen != null) {
            for (Cand c : cands) {
                if (c == chosen || isAncestor(chosen.v, c.v)) chain.add(c);
                else skip[4]++;
            }
            Collections.sort(chain, new java.util.Comparator<Cand>() {
                @Override public int compare(Cand a, Cand b) { return a.depth - b.depth; }
            });
            if (chain.size() > MAX_CHAIN) {
                // 超限时保最外层 + 滚动容器 + 最深的几层（背景/列表靠它们铺满）。
                ArrayList<Cand> kept = new ArrayList<Cand>();
                kept.add(chain.get(0));
                for (Cand c : chain) {
                    if (kept.size() < MAX_CHAIN && c.scrollable && !kept.contains(c)) kept.add(c);
                }
                for (int i = chain.size() - 1; i >= 0 && kept.size() < MAX_CHAIN; i--) {
                    if (!kept.contains(chain.get(i))) kept.add(chain.get(i));
                }
                chain = kept;
                Collections.sort(chain, new java.util.Comparator<Cand>() {
                    @Override public int compare(Cand a, Cand b) { return a.depth - b.depth; }
                });
            }
            st.rootRef = new WeakReference<View>(chosen.v);
        } else {
            st.rootRef = null;
        }

        // 不在当前链内的已扩容器全部还原（切页/结构变化不留残留）。
        Set<View> inChain = Collections.newSetFromMap(new IdentityHashMap<View, Boolean>());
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
        StringBuilder detail = new StringBuilder();
        int expanded = 0;
        for (Cand c : chain) {
            int ext = expand(c, rootH, maxExt, barH, d, st);
            if (ext > 0) {
                expanded++;
                if (detail.length() > 0) detail.append(' ');
                detail.append(c.v.getClass().getSimpleName())
                        .append(' ').append(c.w).append('x').append(c.h)
                        .append('@').append(c.top)
                        .append("+ext").append(ext);
                Saved svd = st.saved.get(c.v);
                if (svd != null && svd.aboveRule != 0) detail.append("+ABOVE摘");
                if (svd != null) {
                    detail.append(" pad=").append(c.v.getPaddingBottom())
                            .append(" 盒底=").append(c.top + svd.desiredH
                                    - c.v.getPaddingBottom());
                }
            }
        }
        if (chain.isEmpty()) restoreSpacers(st);
        // 锚底控件：非滚动容器真铺底后锚底子项下沉到 Dock 后，只抬
        // 控件本身到 Dock 上方固定 4dp（出现即在抬高位、无升起过程）。
        raiseAnchoredControls(st, chosen, bar, rootH, d);

        // 自有清底带：包装容器孩子多/带导航 inset 时平台 stripGuard 够不着，
        // 这里只摘整宽贴带层的背景/前景，子 View 照常画（见类注释 ②）。
        StringBuilder bandDetail = new StringBuilder();
        int bandCleared = clearBandLayers(root, bar, barTop, barH, rootW, rootH, d, bandDetail);

        // 底栏自身背景走 SelfMask 登记逐帧守卫（clearBandLayers
        // 跳过 bar 本身，宿主重刷白底时平台轮询漏帧就是一条白带）。
        // 窗口底不再刷页面色（2026-12-18：内容真铺底后延伸带是真
        // 内容，刷色只是给空带上色）；syncWindowBg 只留诊断行。
        // 2026-12-17 11:58 日志：FeedFooter/FeedTabView 等底栏伴生层
        // 每隔几秒被轮询摘一次——clearBackground 当下无底色不登记，
        // 宿主后写上的底色逐帧守卫压不住。底栏整棵子树预登记
        // guardBackground，写回的底色绘制前同帧摘掉，不闪不上屏。
        guardBarTree(bar);
        syncWindowBg(act, st, chain, chosen, root, rootW, rootH, barTop);

        String sig = expanded + "|" + detail + "|" + skip[0] + "," + skip[1] + "," + skip[2]
                + "," + skip[3] + "," + skip[4] + "|" + restored
                + "|" + bandCleared + "|" + bandDetail;
        if (!sig.equals(st.diagSig)) {
            st.diagSig = sig;
            Glass.log("Dock:电信铺底链 候选=" + cands.size() + " 已扩=" + expanded
                    + " 还原=" + restored + " 跳过[坏类=" + skip[0] + " 线性兄弟=" + skip[1]
                    + " 底栏祖先=" + skip[2] + " 离屏=" + skip[3] + " 其它分支=" + skip[4]
                    + "] 扫描=" + visited + " 明细:" + (detail.length() == 0 ? "无" : detail)
                    + " 清底带=" + bandCleared
                    + (bandDetail.length() == 0 ? "" : " [" + bandDetail + "]"));
        }
    }

    /**
     * 清底带：整宽、贴底栏带、高度不超过 2.2 倍底栏的层，或装着底栏的
     * 包装层（顶边不高于底栏上沿 1.5 倍底栏），只摘背景/前景 drawable。
     * 受保护类（Compose/WebView/视频/列表/RN/图片）与自家玻璃层跳过；
     * 不动 alpha、不动子 View，带内容的底部条不会少元素。
     * 返回本趟新摘的层数，明细写进 detail 供日志定点。
     */
    private static int clearBandLayers(ViewGroup root, ViewGroup bar, int barTop, int barH,
                                       int rootW, int rootH, float d, StringBuilder detail) {
        int cleared = 0;
        try {
            int minW = (int) (rootW * 0.85f);
            int limitH = (int) (barH * 2.2f);
            ArrayDeque<View> stack = new ArrayDeque<View>();
            stack.add(root);
            int visited = 0;
            while (!stack.isEmpty() && visited++ < 5000) {
                View v = stack.poll();
                if (v == null) continue;
                if (v != bar && v instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) v;
                    for (int i = 0; i < g.getChildCount(); i++) stack.add(g.getChildAt(i));
                }
                if (v == root || v == bar) continue;
                if (!v.isShown() || v.getWidth() < minW) continue;
                int h = v.getHeight();
                if (h <= 0) continue;
                if (v.getBackground() == null && v.getForeground() == null) continue;
                if (com.hoverbar.app.apps.telecom.TelecomSelfMask.backgroundCleared(v)) continue;
                String cn = v.getClass().getName().toLowerCase(java.util.Locale.ROOT);
                int[] loc = new int[2];
                v.getLocationInWindow(loc);
                int top = loc[1];
                int bottom = top + h;
                // 官方包那条灰色投影线：整宽 ImageView、无 src、只有背景、
                // 薄薄一条贴在底栏上沿（layout_above 底栏）。它正落在玻璃
                // 区域里横穿 Dock，只摘背景不动别的；有真图（src 非空）
                // 的 ImageView 不走这个口子。
                boolean divider = v instanceof ImageView
                        && ((ImageView) v).getDrawable() == null
                        && h <= (int) (16f * d)
                        && bottom >= barTop - (int) (4f * d)
                        && bottom <= barTop + barH / 2;
                if (!divider && (cn.startsWith("com.hoverbar") || badClass(v)
                        || cn.contains("recyclerview") || cn.contains("scrollview")
                        || cn.contains("viewpager") || cn.contains("imageview")
                        || cn.contains("edittext") || cn.contains("video")
                        || cn.contains("player"))) {
                    continue;
                }
                // 21:25 日志：1188 宽内容卡（285~379 高）滚过底栏带被
                // 清底带摘了背景——薄带只认近整宽层，内容卡不碰。
                boolean thinBand = h <= limitH
                        && v.getWidth() >= rootW * 0.98f
                        && top >= barTop - (int) (barH * 0.6f)
                        && bottom >= barTop + barH / 2;
                boolean barWrapper = isAncestor(v, bar)
                        && h <= rootH * 0.35f
                        && top >= barTop - (int) (barH * 1.5f)
                        && bottom >= barTop;
                if (!thinBand && !barWrapper && !divider) continue;
                if (!divider && !barWrapper && isContentCard(v, bar)) continue;
                com.hoverbar.app.apps.telecom.TelecomSelfMask.clearBackground(v);
                if (com.hoverbar.app.apps.telecom.TelecomSelfMask.backgroundCleared(v)) {
                    cleared++;
                    if (detail.length() > 0) detail.append(' ');
                    detail.append(v.getClass().getSimpleName())
                            .append(' ').append(v.getWidth()).append('x').append(h)
                            .append('@').append(top)
                            .append(" 子=").append(v instanceof ViewGroup
                                    ? ((ViewGroup) v).getChildCount() : 0);
                }
            }
        } catch (Throwable ignored) {
        }
        return cleared;
    }

    /**
     * 底色诊断（只诊断不刷色）：页面色认法同前（链各层→祖先→子树
     * 最大实色块），把页面色/decorBg/链bg 写进日志定点。内容真铺
     * 底后不再把窗口/decor 刷成页面色——那是给空带上色，不是铺底。
     */
    private static void syncWindowBg(Activity act, State st, ArrayList<Cand> chain,
                                     Cand chosen, ViewGroup root,
                                     int rootW, int rootH, int barTop) {
        try {
            int color = 0;
            String src = "无";
            for (int i = chain.size() - 1; i >= 0 && color == 0; i--) {
                color = solidBg(chain.get(i).v);
                if (color != 0) src = chain.get(i).v.getClass().getSimpleName();
            }
            // 链最深层是渐变底（11:58 日志 LinearLayout=GradientDrawable
            // 1280x1596@997+ext179）：延伸区画的是渐变尾端色，窗口底
            // 同步成尾端色才同色，同步祖先实色 #f8f8f8 仍两色。
            if (color == 0) {
                for (int i = chain.size() - 1; i >= 0 && color == 0; i--) {
                    color = gradientEndColor(chain.get(i).v);
                    if (color != 0) {
                        src = chain.get(i).v.getClass().getSimpleName() + "(渐变尾)";
                    }
                }
            }
            if (color == 0 && chosen != null) {
                for (ViewParent p = chosen.v.getParent();
                        p instanceof View && color == 0;
                        p = ((View) p).getParent()) {
                    color = solidBg((View) p);
                    if (color != 0) src = ((View) p).getClass().getSimpleName() + "(祖先)";
                }
            }
            if (color == 0 && chosen != null) {
                View best = null;
                int bestArea = 0;
                ArrayDeque<View> stack = new ArrayDeque<View>();
                stack.add(chosen.v);
                int budget = 1500;
                while (!stack.isEmpty() && budget-- > 0) {
                    View v = stack.poll();
                    if (v == null || !v.isShown()) continue;
                    if (v instanceof ViewGroup) {
                        ViewGroup g = (ViewGroup) v;
                        for (int i = 0; i < g.getChildCount(); i++) stack.add(g.getChildAt(i));
                    }
                    if (v.getWidth() < rootW * 0.9f || v.getHeight() < rootH * 0.5f) continue;
                    if (solidBg(v) == 0) continue;
                    int area = v.getWidth() * v.getHeight();
                    if (area > bestArea) {
                        bestArea = area;
                        best = v;
                    }
                }
                if (best != null) {
                    color = solidBg(best);
                    src = best.getClass().getSimpleName() + "(子树)";
                }
            }
            Window w = act.getWindow();
            Drawable decorBg = w == null || w.getDecorView() == null
                    ? null : w.getDecorView().getBackground();
            StringBuilder chainBg = new StringBuilder();
            for (Cand c : chain) {
                if (chainBg.length() > 0) chainBg.append(' ');
                chainBg.append(c.v.getClass().getSimpleName())
                        .append('=').append(bgDesc(c.v));
            }
            String diag = "页面色=" + (color == 0 ? "无" : hex(color))
                    + " 来源=" + src
                    + " decorBg=" + bgDesc(decorBg)
                    + " 链bg[" + chainBg + "]";
            if (!diag.equals(st.bandDiagSig)) {
                st.bandDiagSig = diag;
                Glass.log("Dock:电信底色诊断 " + diag);
            }
            // 不刷窗口/decor 色（2026-12-18 删）：真内容铺到屏底后
            // Dock 后是页面本身，窗口色只在内容没铺到时才透出，
            // 刷色掩盖不了空带。
        } catch (Throwable ignored) {
        }
    }


    /**
     * 导航 inset 归零防顶掉（14.0.0 底色）：TelecomWindowChain 只装
     * 一次，宿主之后给 content set 自己的监听器就失效、内容又
     * 短一截透窗口底。逐轮反射认身份，不是自家的就重装并
     * requestApplyInsets。只归零 navigationBars 底。
     */
    private static void ensureNavInsetZero(Activity act) {
        View content = act.findViewById(android.R.id.content);
        if (content == null) return;
        if (navInsetListener == null) {
            navInsetListener = new View.OnApplyWindowInsetsListener() {
                @Override
                public android.view.WindowInsets onApplyWindowInsets(
                        View v, android.view.WindowInsets insets) {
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
            };
        }
        Object current = null;
        try {
            java.lang.reflect.Field li = View.class
                    .getDeclaredField("mListenerInfo");
            li.setAccessible(true);
            Object info = li.get(content);
            if (info != null) {
                java.lang.reflect.Field f = info.getClass()
                        .getDeclaredField("mOnApplyWindowInsetsListener");
                f.setAccessible(true);
                current = f.get(info);
            }
        } catch (Throwable ignored) {
            return; // 反射读不到就不盲装，TelecomWindowChain 那份还在
        }
        if (current != navInsetListener) {
            content.setOnApplyWindowInsetsListener(navInsetListener);
            content.requestApplyInsets();
            Glass.log("Dock:电信导航inset归零重装（原监听器="
                    + (current == null ? "无"
                            : current.getClass().getSimpleName()) + "）");
        }
    }

    /**
     * 看看/逛逛/消息图标抓原生原图（14.0.0）：包内无新图标资源，
     * 新图是运行时下发到 TabWidgetItem 的 ImageView drawable。
     * 每格取最大的 ImageView（角标小图排除），drawable 渲染
     * 192px 存 TelecomGlyphs；选中态按格 isSelected / 文字蓝
     * 判，切 tab 后另一态自然补齐。抓不到回落官方旧字形。
     * 诊断行报每格 drawable 类/尺寸，下轮日志对证抓没抓到。
     */
    private static void captureTabIcons(Activity act, ViewGroup bar, State st) {
        if (bar.getChildCount() < 5) return;
        float d = act.getResources().getDisplayMetrics().density;
        StringBuilder diag = new StringBuilder();
        for (int i = 1; i <= 3; i++) {
            View item = bar.getChildAt(i);
            if (item == null) continue;
            ImageView best = null;
            int bestArea = 0;
            boolean filled = item.isSelected();
            ArrayDeque<View> stack = new ArrayDeque<View>();
            stack.add(item);
            int budget = 60;
            while (!stack.isEmpty() && budget-- > 0) {
                View v = stack.poll();
                if (v == null) continue;
                if (v instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) v;
                    for (int j = 0; j < g.getChildCount(); j++) {
                        stack.add(g.getChildAt(j));
                    }
                }
                if (v.isSelected()) filled = true;
                if (v instanceof TextView) {
                    int tc = ((TextView) v).getCurrentTextColor();
                    if (Color.blue(tc) > 150 && Color.red(tc) < 120
                            && Color.alpha(tc) > 200) filled = true;
                }
                if (v instanceof ImageView && v.isShown()
                        && ((ImageView) v).getDrawable() != null
                        && v.getWidth() >= 12f * d
                        && v.getHeight() >= 12f * d) {
                    int area = v.getWidth() * v.getHeight();
                    if (area > bestArea) {
                        bestArea = area;
                        best = (ImageView) v;
                    }
                }
            }
            if (diag.length() > 0) diag.append(' ');
            diag.append(i == 1 ? "看看" : i == 2 ? "逛逛" : "消息").append('=');
            if (best == null) {
                // 21:25 日志看看/逛逛=无图：格内没有 >=12dp 带
                // drawable 的 ImageView（图标可能是背景 drawable/
                // 自定义 View 自绘）。兜底整格渲染裁上部图标区，
                // 并把格结构打进诊断行下轮对证。
                diag.append("无ImageView[")
                        .append(item.getClass().getSimpleName())
                        .append(' ').append(item.getWidth()).append('x')
                        .append(item.getHeight()).append(" 子=")
                        .append(item instanceof ViewGroup
                                ? ((ViewGroup) item).getChildCount() : 0)
                        .append(']');
                if (TelecomGlyphs.captured(i, filled) == null) {
                    android.graphics.Bitmap fb =
                            renderItemIcon(item, d);
                    if (fb != null) {
                        TelecomGlyphs.setCaptured(i, filled, fb);
                        diag.append("+整格渲染");
                    }
                }
                continue;
            }
            Drawable dr = best.getDrawable();
            diag.append(dr.getClass().getSimpleName())
                    .append(' ').append(best.getWidth()).append('x')
                    .append(best.getHeight())
                    .append(filled ? " 选中" : " 未选");
            if (TelecomGlyphs.captured(i, filled) != null) continue;
            try {
                android.graphics.Bitmap b = android.graphics.Bitmap.createBitmap(
                        192, 192, android.graphics.Bitmap.Config.ARGB_8888);
                android.graphics.Canvas c = new android.graphics.Canvas(b);
                Drawable copy = dr.mutate();
                copy.setBounds(0, 0, 192, 192);
                copy.draw(c);
                // 全透明（动画首帧空白等）不存，下一轮再抓。
                boolean any = false;
                for (int y = 8; y < 192 && !any; y += 16) {
                    for (int x = 8; x < 192; x += 16) {
                        if (Color.alpha(b.getPixel(x, y)) > 40) {
                            any = true;
                            break;
                        }
                    }
                }
                if (any) TelecomGlyphs.setCaptured(i, filled, b);
                else diag.append("(全透明未存)");
            } catch (Throwable ignored) {
            }
        }
        String sig = diag.toString();
        if (!sig.equals(st.iconDiagSig)) {
            st.iconDiagSig = sig;
            Glass.log("Dock:电信新图标抓取 " + sig);
        }
    }

    /**
     * 整格渲染裁图标：格子画进位图，取上部 62%（图标区，标签
     * 在下部），按 alpha 墨迹裁边后居中放进 192 画布（墨迹占
     * 约 76%，与官方字形 2.8~21.4/24 的占比一致）。墨迹贴到
     * 裁切下沿说明裁到了标签/整格内容，拒认不存。
     */
    private static android.graphics.Bitmap renderItemIcon(View item, float d) {
        try {
            int w = item.getWidth(), h = item.getHeight();
            if (w < 24f * d || h < 24f * d) return null;
            android.graphics.Bitmap full = android.graphics.Bitmap.createBitmap(
                    w, h, android.graphics.Bitmap.Config.ARGB_8888);
            item.draw(new android.graphics.Canvas(full));
            int cropH = (int) (h * 0.62f);
            int minX = w, minY = cropH, maxX = -1, maxY = -1;
            for (int y = 0; y < cropH; y++) {
                for (int x = 0; x < w; x++) {
                    if (Color.alpha(full.getPixel(x, y)) > 40) {
                        if (x < minX) minX = x;
                        if (x > maxX) maxX = x;
                        if (y < minY) minY = y;
                        if (y > maxY) maxY = y;
                    }
                }
            }
            if (maxX < 0 || maxY >= cropH - 2) return null;
            int iw = maxX - minX + 1, ih = maxY - minY + 1;
            if (iw < 10f * d || ih < 10f * d) return null;
            if (iw > w * 0.9f) return null; // 整宽墨迹是底色不是图标
            android.graphics.Bitmap out = android.graphics.Bitmap.createBitmap(
                    192, 192, android.graphics.Bitmap.Config.ARGB_8888);
            android.graphics.Canvas c = new android.graphics.Canvas(out);
            float scale = Math.min(146f / iw, 146f / ih);
            android.graphics.RectF dst = new android.graphics.RectF(
                    96f - iw * scale / 2f, 96f - ih * scale / 2f,
                    96f + iw * scale / 2f, 96f + ih * scale / 2f);
            c.drawBitmap(full, new android.graphics.Rect(minX, minY,
                    maxX + 1, maxY + 1), dst,
                    new android.graphics.Paint(
                            android.graphics.Paint.FILTER_BITMAP_FLAG));
            return out;
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** 底栏整棵子树预登记逐帧守卫（见 apply 处注释）。 */
    private static void guardBarTree(View root) {
        ArrayDeque<View> queue = new ArrayDeque<View>();
        queue.add(root);
        int budget = 300;
        while (!queue.isEmpty() && budget-- > 0) {
            View v = queue.poll();
            if (v == null) continue;
            com.hoverbar.app.apps.telecom.TelecomSelfMask.guardBackground(v);
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) {
                    queue.add(g.getChildAt(i));
                }
            }
        }
    }

    /** 渐变底的尾端色（API 29+ getColors）；读不到返回 0。 */
    private static int gradientEndColor(View v) {
        try {
            Drawable bg = v == null ? null : v.getBackground();
            if (!(bg instanceof GradientDrawable)) return 0;
            if (android.os.Build.VERSION.SDK_INT < 29) return 0;
            int[] colors = ((GradientDrawable) bg).getColors();
            if (colors == null || colors.length == 0) return 0;
            int c = colors[colors.length - 1];
            return Color.alpha(c) > 200 ? c : 0;
        } catch (Throwable ignored) {
            return 0;
        }
    }

    private static int solidBg(View v) {
        Drawable bg = v == null ? null : v.getBackground();
        if (bg instanceof ColorDrawable) {
            int c = ((ColorDrawable) bg).getColor();
            if (Color.alpha(c) > 200) return c;
        }
        return 0;
    }

    private static String hex(int c) {
        return "#" + Integer.toHexString(c);
    }

    private static String bgDesc(View v) {
        return bgDesc(v == null ? null : v.getBackground());
    }

    private static String bgDesc(Drawable bg) {
        if (bg == null) return "无";
        if (bg instanceof ColorDrawable) return hex(((ColorDrawable) bg).getColor());
        return bg.getClass().getSimpleName();
    }

    private static int score(Cand c, int rootH) {
        return c.h + (c.scrollable ? rootH / 10 : 0);
    }

    /**
     * 补高到屏底。滚动容器 paddingBottom 同步加 ext 补偿+
     * clipToPadding=false（末项可滚到 Dock 上方）；非滚动容器只
     * 补高不加 padding，子内容真铺屏底（2026-12-18 白带根因：
     * 全链 padding 补偿让 178px 延伸带只有背景、真内容钉在上方）。
     * 返回 ext（<=0 表示没扩）。
     */
    private static int expand(Cand c, int rootH, int maxExt, int barH, float d, State st) {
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
                // 宿主改写了原值（换了内容/规格）：采纳新原值，不拿旧账顶回去。
                // weight 子项的 lp.height 本就是 0/权重规格，不参与改写判定。
                if (!sv.weight && lp.height != sv.desiredH && lp.height != sv.lpHeight) {
                    sv.lpHeight = lp.height;
                    sv.nativeH = c.h;
                }
                int pad = page.getPaddingBottom();
                if (pad != sv.paddingBottom + sv.ext && pad != sv.paddingBottom) {
                    sv.paddingBottom = pad;
                }
            }
            int desiredH = rootH - Math.max(0, c.top);
            int ext = desiredH - sv.nativeH;
            if (ext <= 0 || ext > maxExt) {
                // 已扩过但现在算不出合理延伸（宿主改了结构/顶边）：还原旧账，
                // 不留着旧 desiredH 被布局监听顶回去。
                if (sv.ext != 0) restoreValues(page, sv);
                st.saved.remove(page);
                return 0;
            }
            sv.ext = ext;
            sv.desiredH = desiredH;
            sv.padComp = isScrollContainer(page);
            sv.justExpanded = false;
            // 官方包结构：内容 ViewPager2 layout_above 底栏。ABOVE 在时
            // RelativeLayout 把底边钉在底栏上沿，显式高度只顶移顶边，
            // 内容永远铺不到 Dock 后（0.2.32 底色根子）。摘掉规则再扩高：
            // 顶边不动、底边延伸到屏底。原目标 id 记账，还原时写回；
            // 宿主改写成新目标也采纳新值再摘，不拿旧账顶回去。
            if (!sv.weight && lp instanceof RelativeLayout.LayoutParams) {
                RelativeLayout.LayoutParams rlp = (RelativeLayout.LayoutParams) lp;
                int above = rlp.getRules()[RelativeLayout.ABOVE];
                if (above != 0) {
                    sv.aboveRule = above;
                    rlp.addRule(RelativeLayout.ABOVE, 0);
                    page.setLayoutParams(rlp);
                }
            }
            if (sv.weight) {
                // weight 子项写显式高度会被权重分配吃掉（补多少扣多少）：
                // 收起下方纯占位条，权重自己把内容根铺到父容器底。
                if (collapseSpacersAfter(page, barH, d, st) > 0) {
                    sv.justExpanded = true;
                }
            } else {
                // 守卫登记（第7项）：补高目标登记，宿主写回在分发点改回；
                // 上面的「采纳新原值」在守卫下走不到（值恒为目标），与
                // 平台 growSaved 同口径，还原路径先注销再写原值。
                TelecomLayoutGuard.ownHeight(page, sv.lpHeight, desiredH);
                if (lp.height != desiredH) {
                    lp.height = desiredH;
                    page.setLayoutParams(lp);
                    sv.justExpanded = true;
                }
            }
            if (sv.padComp) {
                int wantPad = sv.paddingBottom + ext;
                TelecomLayoutGuard.ownPaddingBottom(page, sv.paddingBottom, wantPad);
                if (page.getPaddingBottom() != wantPad) {
                    page.setPadding(page.getPaddingLeft(), page.getPaddingTop(),
                            page.getPaddingRight(), wantPad);
                }
                if (page instanceof ViewGroup
                        && ((ViewGroup) page).getClipToPadding()) {
                    ((ViewGroup) page).setClipToPadding(false);
                    sv.changedClip = true;
                }
            } else {
                // 非滚动：不加 padding。旧版全链补偿留下的 pad 还原
                // 回原值、注销守卫、clip 写回，子内容真铺屏底。
                TelecomLayoutGuard.release(page,
                        TelecomLayoutGuard.PADDING_BOTTOM);
                if (page.getPaddingBottom() != sv.paddingBottom
                        && page.getPaddingBottom() == sv.paddingBottom + ext) {
                    page.setPadding(page.getPaddingLeft(), page.getPaddingTop(),
                            page.getPaddingRight(), sv.paddingBottom);
                }
                if (sv.changedClip && page instanceof ViewGroup) {
                    ((ViewGroup) page).setClipToPadding(sv.clipToPadding);
                    sv.changedClip = false;
                }
            }
            // 2026-12-17 12:47 日志（0.2.36）：上一版把渐变 bounds 钳回
            // 原生高、延伸区透窗口 #f8f8f8，诊断行来源恒是实色层、
            // 渐变尾从没生效，延伸区与页面渐变两色 = 用户看到的底色带。
            // 不再钳：宿主自己的渐变底随容器延伸铺满到屏底（+178px
            // 拉伸），不刷窗口色、不改页面背景。
            return ext;
        } catch (Throwable ignored) {
            return 0;
        }
    }

    // ------------------------------------------------------------------ 还原

    /** 只还原仍是我们写的值；宿主已改写的一律不覆盖。 */
    private static void restoreValues(View v, Saved sv) {
        if (v == null || sv == null) return;
        // 还原先注销守卫（第7项），否则写回原值会被分发点改回目标。
        TelecomLayoutGuard.release(v, TelecomLayoutGuard.HEIGHT | TelecomLayoutGuard.PADDING_BOTTOM);
        try {
            ViewGroup.LayoutParams lp = v.getLayoutParams();
            boolean lpChanged = false;
            if (!sv.weight && lp != null && lp.height == sv.desiredH && sv.desiredH != 0) {
                lp.height = sv.lpHeight;
                lpChanged = true;
            }
            // ABOVE 规则写回（宿主已改写成别的目标就不覆盖）。
            if (sv.aboveRule != 0 && lp instanceof RelativeLayout.LayoutParams) {
                RelativeLayout.LayoutParams rlp = (RelativeLayout.LayoutParams) lp;
                if (rlp.getRules()[RelativeLayout.ABOVE] == 0) {
                    rlp.addRule(RelativeLayout.ABOVE, sv.aboveRule);
                    lpChanged = true;
                }
            }
            if (lpChanged && lp != null) v.setLayoutParams(lp);
            if (v.getPaddingBottom() == sv.paddingBottom + sv.ext && sv.ext != 0) {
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
        return n;
    }

    // ------------------------------------------------------------------ 监听

    /**
     * 布局一变只复核已扩链有没有被宿主写回（廉价，不全扫、不在回调里找新根）。
     * 宿主切 tab 重设 LayoutParams 时同一帧补回，避免底色闪一帧。
     */
    private static void hookLayoutListener(final Activity act, final ViewGroup bar, final State st) {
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
                    float d = act.getResources().getDisplayMetrics().density;
                    int tol = (int) (32f * d);
                    for (Map.Entry<View, Saved> e
                            : new ArrayList<Map.Entry<View, Saved>>(st.saved.entrySet())) {
                        View page = e.getKey();
                        Saved sv = e.getValue();
                        if (page == null || sv == null || !page.isAttachedToWindow()) continue;
                        int[] loc = new int[2];
                        page.getLocationInWindow(loc);
                        int barTop = bloc[1] + bar.getHeight()
                                - (st.origBarH > 0 ? st.origBarH : bar.getHeight());
                        if (loc[1] + page.getHeight() < barTop - tol) {
                            restoreOne(st, page);
                            continue;
                        }
                        ViewGroup.LayoutParams lp = page.getLayoutParams();
                        boolean lpChanged = false;
                        if (!sv.weight && lp != null && sv.desiredH > 0 && lp.height != sv.desiredH
                                && lp.height == sv.lpHeight) {
                            lp.height = sv.desiredH;
                            lpChanged = true;
                        }
                        // 宿主切 tab 把 ABOVE 规则写回来：同帧再摘，底边不回缩。
                        if (sv.aboveRule != 0 && lp instanceof RelativeLayout.LayoutParams) {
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
                            page.setPadding(page.getPaddingLeft(), page.getPaddingTop(),
                                    page.getPaddingRight(), wantPad);
                        }
                    }
                } catch (Throwable ignored) {
                }
            }
        };
        content.addOnLayoutChangeListener(st.listener);
    }

    private static void unhook(Activity act, State st) {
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

    /** padding 补偿无效或不该动的容器：Compose 自绘、WebView、视频表面、RN、覆盖层。 */
    private static boolean badClass(View v) {
        try {
            String cn = v.getClass().getName().toLowerCase(java.util.Locale.ROOT);
            return cn.contains("compose") || cn.contains("webview")
                    || cn.contains("surface") || cn.contains("texture")
                    || cn.contains("yoga") || cn.contains("react") || cn.contains("hippo")
                    || cn.contains("overlay");
        } catch (Throwable t) {
            return true;
        }
    }

    /**
     * 真滚动容器：padding 补偿只给它们（末项滚到 Dock 上方）。
     * ViewPager2 不算（横向翻页，纵向真铺底）；SmartRefreshLayout
     * 不算（只补高，内部列表自己是滚动容器时会单独进链补偿）。
     */
    private static boolean isScrollContainer(View v) {
        try {
            String cn = v.getClass().getName().toLowerCase(java.util.Locale.ROOT);
            if (cn.contains("viewpager")) return false;
            return cn.contains("recyclerview") || cn.contains("nestedscroll")
                    || cn.contains("scrollview") || cn.contains("listview");
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * 锚底控件抬到 Dock 上方固定 4dp。非滚动容器真铺底后，锚在
     * 父容器底的子项（RelativeLayout ALIGN_PARENT_BOTTOM / FrameLayout
     * gravity bottom）下沉到 Dock 后；只抬控件本身 bottomMargin，
     * 出现即在抬高位、无升起过程。本趟刚补高的祖先还没布局，
     * 预测下沉量取刚扩祖先 ext 的最大值（嵌套链只沉一份）。
     * 滚动容器内的子项不碰（跟着滚）；切格/离树/不再锚底的还原。
     */
    private static void raiseAnchoredControls(State st, Cand chosen,
                                              ViewGroup bar, int rootH, float d) {
        Set<View> seen = Collections.newSetFromMap(
                new IdentityHashMap<View, Boolean>());
        try {
            if (chosen != null) {
                int dockTop = rootH - (int) (72f * d); // 64 高 + 8 底距
                int targetBottom = dockTop - (int) (4f * d);
                int maxCtrlH = (int) (96f * d);
                ArrayDeque<View> stack = new ArrayDeque<View>();
                stack.add(chosen.v);
                int budget = 3000;
                while (!stack.isEmpty() && budget-- > 0) {
                    View v = stack.poll();
                    if (v == null) continue;
                    if (v != bar && v instanceof ViewGroup) {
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
                        if (rec != null) seen.add(v);
                        continue;
                    }
                    int delta = predictedBottom - targetBottom;
                    int orig = rec != null ? rec[0] : mlp.bottomMargin;
                    int target = mlp.bottomMargin + delta;
                    TelecomLayoutGuard.ownBottomMargin(v, orig, target);
                    mlp.bottomMargin = target;
                    v.setLayoutParams(mlp);
                    st.raised.put(v, new int[]{orig, target});
                    seen.add(v);
                }
            }
        } catch (Throwable ignored) {
        }
        // 不在本趟扫描内（切格/离树/结构变化）的抬高还原，防串格。
        Iterator<Map.Entry<View, int[]>> it = st.raised.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<View, int[]> e = it.next();
            View v = e.getKey();
            if (v != null && seen.contains(v)) continue;
            if (v != null) {
                TelecomLayoutGuard.release(v,
                        TelecomLayoutGuard.BOTTOM_MARGIN);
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

    private static boolean scrollableLike(View v) {
        try {
            String cn = v.getClass().getName().toLowerCase(java.util.Locale.ROOT);
            return cn.contains("recyclerview") || cn.contains("scrollview")
                    || cn.contains("listview") || cn.contains("viewpager")
                    || cn.contains("nestedscroll");
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * 竖排 LinearLayout 里下方还有可见的非底栏兄弟：补高会把兄弟整段推到屏外
     * （旧版「东西消失」的一条）。下方只有底栏时放行（与旧行为一致）。
     * 0.2.30 放宽：下方只有纯占位条 / 薄底带层（整宽、高度不超过约一个底栏）
     * 时也放行——那正是联通已实证、电信底色漏检的结构，推走/收起它们
     * 不吃真内容；有真内容兄弟（高过底栏量级）仍跳过。
     */
    private static boolean linearSiblingBelow(View v, ViewGroup bar, float d, int barH) {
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
                if (sib.getVisibility() != View.VISIBLE || sib.getHeight() <= minH) continue;
                if (isPlainSpacer(sib, parent.getWidth(), thinH)) continue;
                if (sib.getHeight() <= thinH && sib.getWidth() >= parent.getWidth() * 0.8f) {
                    continue; // 薄底带层：补高把它推到屏外正是要的效果
                }
                return true;
            }
            return false;
        } catch (Throwable t) {
            return false;
        }
    }

    /** 纯占位条：plain View、整宽、不可点、高度不超过底栏量级（联通同判据）。 */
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
            if (((LinearLayout) v.getParent()).getOrientation() != LinearLayout.VERTICAL) {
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
     * 收起 weight 内容根下方紧挨着的纯占位条，让权重把腾出的高度分给内容根。
     * 中间隔着真内容兄弟就停手。返回本趟新收起的条数。
     */
    private static int collapseSpacersAfter(View page, int barH, float d, State st) {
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
                if (!st.spacers.containsKey(sib)) st.spacers.put(sib, slp.height);
                TelecomLayoutGuard.ownHeight(sib, st.spacers.get(sib), 0);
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
                if (v != null) TelecomLayoutGuard.release(v, TelecomLayoutGuard.HEIGHT);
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
        for (ViewParent p = v.getParent(); p instanceof View; p = ((View) p).getParent()) {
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
        for (ViewParent p = v.getParent(); p instanceof View; p = ((View) p).getParent()) n++;
        return n;
    }

    /** 内容卡片：高过 Dock(72dp)、带文字/图标/可点子项、非底栏祖先（2026-12-18 补遗漏）。 */
    private static boolean isContentCard(View v, View bar) {
        try {
            float d = v.getResources().getDisplayMetrics().density;
            if (!(v instanceof ViewGroup) || v.getHeight() <= 72f * d) return false;
            if (bar != null) {
                android.view.ViewParent p = bar.getParent();
                while (p instanceof View) {
                    if (p == v) return false;
                    p = ((View) p).getParent();
                }
            }
            java.util.ArrayDeque<View> q = new java.util.ArrayDeque<View>();
            q.add(v);
            int budget = 160;
            while (!q.isEmpty() && budget-- > 0) {
                View c = q.poll();
                if (c != v && (c instanceof android.widget.TextView
                        || c instanceof android.widget.ImageView || c.isClickable())) return true;
                if (c instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) c;
                    for (int i = 0; i < g.getChildCount(); i++) q.add(g.getChildAt(i));
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }
}
