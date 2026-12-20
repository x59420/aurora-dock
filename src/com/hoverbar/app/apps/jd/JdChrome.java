package com.hoverbar.app.apps.jd;

import android.app.Activity;
import android.graphics.Rect;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.ViewGroup;
import android.widget.TextView;

import com.hoverbar.app.Glass;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.WeakHashMap;

/**
 * 京东自家页面规则：选中格探针 + 购物车结算栏上抬。
 *
 * 选中：原生只读出 3 格、声明补齐 5 格，平台 isSelected 递归扫描会先命中
 * 消息格子树里的标记（打开内容是首页、选中却画在消息，0.2.28 真机）。
 * 这里按底栏标签文字颜色自认：京东选中标签是品牌红，未选中灰，
 * 认到直接返回声明五格序号，平台探针优先、不再走 isSelected/currentTab。
 *
 * 结算栏：旧法全树 DFS 逐节点 hasText 子树递归，京东 pager 五页全高
 * 不剪枝，8000 预算常耗尽在购物车页之前，认不到就不抬。改文字命中
 * 先行：单趟 DFS 只找带「结算/全选/合计」的文字节点（屏外 pager 邻页
 * 横向剪枝），命中后爬祖先到整宽栏容器，translationY 抬到 Dock 上沿
 * 上方 4dp，触摸跟随、不动原生布局；布局监听同帧扫描、pre-draw 守卫
 * 防宿主刷回位移，切页不再命中时还原。
 *
 * 2026-12-16 日志实证（0.2.30 22:10 购物车页）：上抬=0 hits=0
 * visited=266——新版购物车结算栏不在 View 文字树里（Compose/自绘），
 * 文字判据恒零命中。兜底两路（仅购物车格选中时）：①几何认整宽底栏
 * 容器（排除原生底栏祖先链与自家玻璃层）直接 translationY 抬；
 * ②结算栏在整高 ComposeView 画布内时，用无障碍语义节点确认「结算」
 * 及其底边，把 ComposeView 高度缩短相应量、底锚内容顶到 Dock 上方，
 * 离开购物车还原。近失诊断带候选/语义底边，下次日志可定点。
 *
 * 2026-12-17 用户反馈结算还是没抬高（日志 01:43 上传无京东段、审计）：
 * 旧兜底三道门槛任一卡住就整路不走——文字有杂命中（hits 非空）但爬栏
 * 失败时兜底被 hits.isEmpty() 挡掉；选中探针认不出（-1）时 cartTab
 * 为假、兜底整路跳过；语义搜索正序 3000 预算耗在商品列表、结算节点
 * 在树尾够不着，且给 ComposeView 加 padding 对 Compose 内容不起作用
 * （内容照样铺满画布）。改：兜底只看 matched 是否为空；探针认不出时
 * 语义「结算」在 Dock 带内本身即购物车实证、照走；语义逆序搜+预算
 * 放宽；顶起改缩高度（底锚栏上移、列表视口变矮），不再用 padding。
 */
public final class JdChrome {

    private JdChrome() {}

    // ------------------------------------------------------------ 选中探针

    private static String probeSig = "";

    /** 按标签文字颜色认选中格，返回声明五格序号；认不出返回 -1。 */
    public static int probeSelected(ViewGroup bar) {
        try {
            if (bar == null) return -1;
            String[] labels = JdAssets.fixedLabels();
            int[] colors = new int[labels.length];
            boolean[] found = new boolean[labels.length];
            collectLabels(bar, labels, colors, found, 0, new int[]{4000});
            int got = 0;
            for (boolean f : found) if (f) got++;
            if (got < 3) return -1;
            // 品牌红（accent #E2231A 一带）直接认。
            for (int i = 0; i < labels.length; i++) {
                if (!found[i]) continue;
                int c = colors[i];
                int r = (c >> 16) & 0xFF, g = (c >> 8) & 0xFF, b = c & 0xFF;
                if (r > 170 && r - g > 70 && r - b > 70) return logProbe(i, colors, found);
            }
            // 离群色：其余格同色、只有一格不同，那格就是选中。
            for (int i = 0; i < labels.length; i++) {
                if (!found[i]) continue;
                int same = 0, diff = 0;
                for (int j = 0; j < labels.length; j++) {
                    if (j == i || !found[j]) continue;
                    if (nearColor(colors[i], colors[j])) same++; else diff++;
                }
                if (diff >= 2 && same == 0) return logProbe(i, colors, found);
            }
        } catch (Throwable ignored) {
        }
        return -1;
    }

    private static void collectLabels(View v, String[] labels, int[] colors,
                                      boolean[] found, int depth, int[] budget) {
        if (v == null || depth > 12 || budget[0]-- <= 0) return;
        if (v.getVisibility() == View.VISIBLE) {
            CharSequence t = v instanceof TextView
                    ? ((TextView) v).getText() : v.getContentDescription();
            if (t != null) {
                String s = t.toString().trim();
                for (int i = 0; i < labels.length; i++) {
                    if (!found[i] && labels[i].equals(s)
                            && v instanceof TextView) {
                        found[i] = true;
                        colors[i] = ((TextView) v).getCurrentTextColor();
                    }
                }
            }
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                collectLabels(g.getChildAt(i), labels, colors, found, depth + 1, budget);
            }
        }
    }

    private static boolean nearColor(int a, int b) {
        return Math.abs(((a >> 16) & 0xFF) - ((b >> 16) & 0xFF)) < 24
                && Math.abs(((a >> 8) & 0xFF) - ((b >> 8) & 0xFF)) < 24
                && Math.abs((a & 0xFF) - (b & 0xFF)) < 24;
    }

    private static int logProbe(int idx, int[] colors, boolean[] found) {
        StringBuilder sb = new StringBuilder();
        sb.append(idx).append(':');
        for (int i = 0; i < colors.length; i++) {
            sb.append(found[i] ? Integer.toHexString(colors[i]) : "-").append(',');
        }
        if (!sb.toString().equals(probeSig)) {
            probeSig = sb.toString();
            Glass.log("Dock:京东选中探针=" + idx + " 标签色=" + sb);
        }
        return idx;
    }

    // ------------------------------------------------------------ 结算栏上抬

    private static final class State {
        final WeakHashMap<View, Float> lifted = new WeakHashMap<View, Float>();
        boolean layoutHooked;
        boolean preDrawHooked;
        View shrinkView;
        int shrinkOrigLpH;
        int shrinkRawH;
        int shrinkAdded;
        int shrinkRawBottom;
        int shrinkMiss;
        long lastSemSearchMs;
        /** 当前在逛格：preDraw 逐帧压底栏外壳（见 suppressBarShell）。 */
        boolean onGuang;
        final java.util.Set<View> shellLogged =
                java.util.Collections.newSetFromMap(new WeakHashMap<View, Boolean>());
        int diagN = -1;
        String diagSig = "";
    }

    private static final WeakHashMap<Activity, State> STATES =
            new WeakHashMap<Activity, State>();

    public static void apply(Activity act, ViewGroup bar, int origBarH) {
        if (act == null || bar == null) return;
        State st = STATES.get(act);
        if (st == null) {
            st = new State();
            STATES.put(act, st);
        }
        scan(act, bar, origBarH, st);
        final State fst = st;
        View decor = act.getWindow() == null ? null : act.getWindow().getDecorView();
        if (decor == null) return;
        if (!st.layoutHooked) {
            st.layoutHooked = true;
            try {
                decor.getViewTreeObserver().addOnGlobalLayoutListener(
                        new android.view.ViewTreeObserver.OnGlobalLayoutListener() {
                            @Override public void onGlobalLayout() {
                                scan(act, bar, origBarH, fst);
                            }
                        });
            } catch (Throwable ignored) {
            }
        }
        if (!st.preDrawHooked) {
            st.preDrawHooked = true;
            try {
                decor.getViewTreeObserver().addOnPreDrawListener(
                        new android.view.ViewTreeObserver.OnPreDrawListener() {
                            @Override public boolean onPreDraw() {
                                // 底栏外壳逐帧压（2026-12-19 用户：京东原生
                                // 底栏有时候轮廓消不彻底）：原先只在逛页逐帧
                                // 压，其它页靠 1.2s 轮询清扫，宿主切格重建/
                                // 写回 NavBgBlur 等外壳层后要等下一轮清扫，
                                // 轮廓就露一阵。五格全逐帧压，绘制前同帧
                                // 压掉，不等轮询。范围仍只限底栏自己那支。
                                suppressBarShell(bar, fst);
                                // 宿主重排/动画刷回 translationY 时绘制前写回，
                                // 结算栏不先沉底再升起。
                                for (java.util.Map.Entry<View, Float> e
                                        : fst.lifted.entrySet()) {
                                    View v = e.getKey();
                                    // 只压上跑：宿主下沉（隐藏/入场）不打架。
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
    }

    /**
     * 压京东底栏外壳：祖先链只摘底色（guardBackground 预登记，宿主
     * 写回绘制前同帧摘），同宽同带兄弟装饰层压 alpha。范围只限底栏
     * 自己那支（祖先 4 层内、兄弟与底栏同宽且贴底栏带），不碰视频
     * 控件/内容底色——逛页保留原生口径不变。
     */
    private static void suppressBarShell(ViewGroup bar, State st) {
        try {
            if (bar == null || bar.getWidth() <= 0) return;
            View root = bar.getRootView();
            int rootH = root == null ? 0 : root.getHeight();
            if (rootH <= 0) return;
            int barW = bar.getWidth();
            int barH = Math.max(1, bar.getHeight());
            int[] barLoc = new int[2];
            bar.getLocationInWindow(barLoc);
            int barBottom = barLoc[1] + barH;
            // 底栏本体轮廓：背景/前景描边 drawable 宿主会写回，逐帧摘；
            // elevation 投影也是轮廓一圈，一并压 0（Dock 在时不需要原生影）。
            JdSelfMask.guardBackground(bar);
            try {
                if (bar.getForeground() != null) bar.setForeground(null);
                if (bar.getElevation() != 0f) bar.setElevation(0f);
            } catch (Throwable ignored) {
            }
            int rootW = root.getWidth();
            View cur = bar;
            for (int depth = 0; depth < 6; depth++) {
                android.view.ViewParent parent = cur.getParent();
                if (!(parent instanceof ViewGroup)) return;
                ViewGroup shell = (ViewGroup) parent;
                if (shell == root || shell.getId() == android.R.id.content) return;
                if (shell.getHeight() > rootH * 0.45f) return;
                JdSelfMask.guardBackground(shell);
                // 外壳容器投影也是一圈胶囊轮廓（背景摘了影还在，逛页收起时
                // 露在画面下半截，用户 2026-12-20 14:37 图）：逐帧压 0。
                try {
                    if (shell.getElevation() != 0f) shell.setElevation(0f);
                } catch (Throwable ignored) {
                }
                for (int i = 0; i < shell.getChildCount(); i++) {
                    View child = shell.getChildAt(i);
                    if (child == null || child == cur || child == bar) continue;
                    // 整宽层（TNViewGroup 1280x169）比底栏宽一截也算外壳；
                    // 高度/底边容差放宽：日志里 a/JdBlurView/TNViewGroup 只在
                    // 非逛页被伴生清扫压掉，进逛还原后本路认不回，轮廓就露着。
                    if (child.getWidth() < barW * 0.8f
                            && child.getWidth() < rootW * 0.85f) continue;
                    if (child.getHeight() <= 0 || child.getHeight() > barH * 3f) continue;
                    String cn = child.getClass().getSimpleName().toLowerCase(
                            java.util.Locale.ROOT);
                    boolean shellName = cn.contains("blur") || cn.contains("nav")
                            || cn.contains("tab") || cn.contains("shadow")
                            || cn.contains("decor");
                    int[] loc = new int[2];
                    child.getLocationInWindow(loc);
                    int bottomDiff = Math.abs(loc[1] + child.getHeight() - barBottom);
                    if ((!shellName && isContentCard(child, bar))
                            || bottomDiff > barH * 1.5f) {
                        if (st.shellLogged.add(child)) {
                            Glass.log("Dock:京东外壳近失 "
                                    + child.getClass().getSimpleName() + " "
                                    + child.getWidth() + "x" + child.getHeight()
                                    + " 底差=" + bottomDiff + " 卡="
                                    + isContentCard(child, bar));
                        }
                        continue;
                    }
                    if (!JdSelfMask.masked(child) && st.shellLogged.add(child)) {
                        Glass.log("Dock:京东底栏外壳压掉 "
                                + child.getClass().getSimpleName() + " "
                                + child.getWidth() + "x" + child.getHeight());
                    }
                    JdSelfMask.mask(child);
                    JdSelfMask.guardBackground(child);
                    try {
                        if (child.getElevation() != 0f) child.setElevation(0f);
                    } catch (Throwable ignored) {
                    }
                }
                cur = shell;
            }
        } catch (Throwable ignored) {
        }
    }

    private static void scan(Activity act, ViewGroup bar, int origBarH, State st) {
        try {
            // 京东逛保留原生（用户 2026-12-17 定）：结算栏扫描整条停，
            // 已抬/已缩的还原。购物车格探针=3 不受影响照常抬。
            // 但底栏外壳（NavBoxContainer/NavBgBlur/JdBlurView，日志
            // 17:31 1098x195/169）不属于「保留原生」：videoKeepNative
            // 进格还原把它们 alpha/底色全还回去、清扫又整条停，玻璃后
            // 就露一条原生模糊栏（用户「原生 Dock 出来」）。控件/底色
            // 照旧保留，只压底栏自己那支外壳。
            st.onGuang = probeSelected(bar) == 1;
            if (st.onGuang) {
                suppressBarShell(bar, st);
                for (View v : new ArrayList<View>(st.lifted.keySet())) {
                    Float lift = st.lifted.remove(v);
                    if (v != null) JdLayoutGuard.release(v, JdLayoutGuard.TRANSLATION_Y);
                    if (v != null && lift != null && v.getTranslationY() != 0f) {
                        v.setTranslationY(v.getTranslationY() + lift.floatValue());
                    }
                }
                restoreShrink(st);
                return;
            }
            View decor = act.getWindow() == null ? null : act.getWindow().getDecorView();
            if (!(decor instanceof ViewGroup)) return;
            ViewGroup root = (ViewGroup) decor;
            int rootW = root.getWidth();
            int rootH = root.getHeight();
            if (rootW <= 0 || rootH <= 0) return;
            float d = act.getResources().getDisplayMetrics().density;
            int[] barLoc = new int[2];
            bar.getLocationInWindow(barLoc);
            int barH = origBarH > 0 ? origBarH : bar.getHeight();
            // 原生底栏若被压成 0 高，loc 是底边不是上沿：按「底边 − 原栏高」
            // 还原上沿再算 Dock 上沿（同贴吧/淘宝，栏高正常时等值）。
            // bar 坐标异常（购物车页底栏被藏/还没布局）也不放弃扫描：
            // dockTop 走实际定位公式，兜底按屏底估。
            int fallback = (barLoc[1] > 0 && barH > 0)
                    ? barLoc[1] + bar.getHeight() - barH + (barH - (int) (64f * d)) / 2
                    : rootH - (int) (72f * d);
            int dockTop = Glass.dockTop(act, decor, rootH, d, fallback);
            int targetBottom = dockTop - (int) (4f * d);
            int maxLift = (int) (140f * d);

            // 单趟 DFS 找文字命中：屏外（pager 邻页）横向剪枝、够不着底带
            // 的矮分支剪枝，预算不再耗在邻页整棵树上。
            // 原生底栏祖先链：几何兜底不能把底栏外壳当结算栏抬。
            HashSet<View> barChain = new HashSet<View>();
            for (View p = bar; p != null; p = p.getParent() instanceof View
                    ? (View) p.getParent() : null) barChain.add(p);
            ArrayDeque<View> stack = new ArrayDeque<View>();
            stack.push(root);
            List<View> hits = new ArrayList<View>();
            List<View> geoCands = new ArrayList<View>();
            List<View> composeViews = new ArrayList<View>();
            int visited = 0;
            int[] loc = new int[2];
            while (!stack.isEmpty() && visited++ < 12000) {
                View v = stack.pop();
                if (v == null || v == bar) continue;
                if (v != root) {
                    if (v.getVisibility() != View.VISIBLE) continue;
                    v.getLocationInWindow(loc);
                    // 横向整棵在屏外：pager 邻页，不入栈。
                    if (loc[0] + v.getWidth() <= 0 || loc[0] >= rootW) continue;
                    if (v.getHeight() < rootH * 0.5f) {
                        int rawBottomV = loc[1] + v.getHeight()
                                - Math.round(v.getTranslationY());
                        if (rawBottomV < dockTop - 170f * d) continue;
                    }
                }
                if (isCheckoutText(v)) hits.add(v);
                if (v != root) {
                    String cn = v.getClass().getName();
                    if (cn.contains("ComposeView") && v.getWidth() >= rootW * 0.9f
                            && v.getHeight() >= rootH * 0.7f) {
                        composeViews.add(v);
                    }
                    if (!barChain.contains(v) && !cn.startsWith("com.hoverbar")
                            && v.getAlpha() > 0.05f
                            && v.getWidth() >= rootW * 0.9f
                            && v.getHeight() >= 40f * d
                            && v.getHeight() <= 175f * d) {
                        v.getLocationInWindow(loc);
                        int rawB = loc[1] + v.getHeight()
                                - Math.round(v.getTranslationY());
                        if (rawB >= dockTop - 6f * d && rawB <= rootH
                                && rawB - v.getHeight() >= rootH * 0.55f
                                && !isDescendantOf(v, bar)) {
                            geoCands.add(v);
                        }
                    }
                }
                if (v instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) v;
                    for (int i = g.getChildCount() - 1; i >= 0; i--) {
                        stack.push(g.getChildAt(i));
                    }
                }
            }

            // 命中文字爬祖先到整宽栏容器（取仍在栏高量级内的最高一层，
            // 抬整条栏不是只抬按钮行）。
            HashSet<View> matched = new HashSet<View>();
            String nearMiss = "";
            for (View hit : hits) {
                View barView = climbToBar(hit, root, rootW, rootH, dockTop, d, st);
                if (barView == null) {
                    if (nearMiss.isEmpty()) {
                        hit.getLocationInWindow(loc);
                        nearMiss = hit.getClass().getSimpleName()
                                + " text=" + textOf(hit)
                                + " bottom=" + (loc[1] + hit.getHeight());
                    }
                    continue;
                }
                if (matched.contains(barView)) continue;
                barView.getLocationInWindow(loc);
                // 单次实测布局底边：点击/重绑宿主改 translationY 后旧记账法
                // 把底边算高一个 prev，结算栏越点越往上跑、太高。
                int rawBottom = loc[1] + barView.getHeight()
                        - Math.round(barView.getTranslationY());
                int lift = rawBottom - targetBottom;
                if (lift > maxLift) lift = maxLift;
                if (lift >= (int) (4f * d)) {
                    JdLayoutGuard.ownTranslationY(barView, 0f, -lift);
                    if (barView.getTranslationY() != -lift) {
                        barView.setTranslationY(-lift);
                    }
                    st.lifted.put(barView, (float) lift);
                    matched.add(barView);
                } else if (nearMiss.isEmpty()) {
                    nearMiss = barView.getClass().getSimpleName()
                            + " lift=" + lift + " rawBottom=" + rawBottom;
                }
            }
            // 文字路没抬成走兜底（日志实证新版结算栏不在 View 文字树）：
            // 只看 matched 是否为空——文字有杂命中但爬栏失败不再挡兜底。
            // 购物车确认两路：选中探针=购物车格，或探针认不出时语义
            // 「结算」底边落在 Dock 带内（本身即购物车实证）；探针明确
            // 是其它格时不走，避免把其它页底栏/横条误抬。
            int probeIdx = matched.isEmpty() ? probeSelected(bar) : -1;
            boolean cartTab = probeIdx == 3;
            if (matched.isEmpty() && (cartTab || probeIdx < 0)) {
                // 已缩高维持：不每拍重搜语义，瞬时漏认不还原防闪。
                if (st.shrinkView != null && cartTab) {
                    int want = Math.max(0, Math.min(
                            st.shrinkRawBottom - targetBottom, maxLift));
                    applyShrink(st, st.shrinkView, want);
                    matched.add(st.shrinkView);
                    nearMiss = "Compose缩高维持 added=" + want;
                } else {
                    SemHit sem = searchSemantics(composeViews, st, dockTop,
                            rootW, rootH, d);
                    if (sem != null) {
                        st.shrinkMiss = 0;
                        View geo = pickGeoContaining(geoCands, sem.bottomWin, d);
                        if (geo != null) {
                            geo.getLocationInWindow(loc);
                            int rawBottom = loc[1] + geo.getHeight()
                                    - Math.round(geo.getTranslationY());
                            int lift = Math.min(rawBottom - targetBottom, maxLift);
                            if (lift >= (int) (4f * d)) {
                                JdLayoutGuard.ownTranslationY(geo, 0f, -lift);
                                if (geo.getTranslationY() != -lift) {
                                    geo.setTranslationY(-lift);
                                }
                                st.lifted.put(geo, (float) lift);
                                matched.add(geo);
                                nearMiss = "语义+几何 " + geo.getClass().getSimpleName()
                                        + " " + geo.getWidth() + "x" + geo.getHeight()
                                        + " rawBottom=" + rawBottom
                                        + " 语义底边=" + sem.bottomWin;
                            }
                        }
                        if (matched.isEmpty()) {
                            // 语义节点是窄按钮时其底边上方还有栏容器底边，
                            // 多顶 10dp 整条栏才清出 Dock；整宽节点即栏本身不多顶。
                            int extra = sem.width >= rootW * 0.9f
                                    ? 0 : (int) (10f * d);
                            int added = Math.min(
                                    sem.bottomWin + extra - targetBottom, maxLift);
                            if (added >= (int) (4f * d)) {
                                st.shrinkRawBottom = sem.bottomWin + extra;
                                applyShrink(st, sem.view, added);
                                matched.add(sem.view);
                                nearMiss = "Compose缩高 added=" + added
                                        + " 语义底边=" + sem.bottomWin
                                        + " 节点宽=" + sem.width;
                            } else if (nearMiss.isEmpty()) {
                                nearMiss = "语义底边=" + sem.bottomWin
                                        + " added=" + added + " 不需顶";
                            }
                        }
                    } else if (st.shrinkView != null
                            && (System.currentTimeMillis() - st.lastSemSearchMs < 400
                                    || ++st.shrinkMiss < 4)) {
                        // 探针认不出+语义瞬时漏认：先维持缩高，连续漏认才还原。
                        int want = Math.max(0, Math.min(
                                st.shrinkRawBottom - targetBottom, maxLift));
                        applyShrink(st, st.shrinkView, want);
                        matched.add(st.shrinkView);
                        nearMiss = "Compose缩高维持(漏认" + st.shrinkMiss + ")";
                    } else if (cartTab) {
                        // 语义也没有：纯几何兜底（仅探针确认购物车时）。
                        View geo = pickGeoCandidate(geoCands, d);
                        if (geo != null) {
                            geo.getLocationInWindow(loc);
                            int rawBottom = loc[1] + geo.getHeight()
                                    - Math.round(geo.getTranslationY());
                            int lift = Math.min(rawBottom - targetBottom, maxLift);
                            if (lift >= (int) (4f * d)) {
                                JdLayoutGuard.ownTranslationY(geo, 0f, -lift);
                                if (geo.getTranslationY() != -lift) {
                                    geo.setTranslationY(-lift);
                                }
                                st.lifted.put(geo, (float) lift);
                                matched.add(geo);
                                nearMiss = "几何兜底 " + geo.getClass().getSimpleName()
                                        + " " + geo.getWidth() + "x" + geo.getHeight()
                                        + " rawBottom=" + rawBottom;
                            }
                        }
                        if (matched.isEmpty() && nearMiss.isEmpty()) {
                            nearMiss = composeViews.isEmpty()
                                    ? "无ComposeView" : "语义无结算节点";
                        }
                    } else if (nearMiss.isEmpty()) {
                        nearMiss = "探针认不出且语义无结算";
                    }
                }
            }
            if (st.shrinkView != null && !matched.contains(st.shrinkView)) {
                restoreShrink(st);
            }
            for (View v : new ArrayList<View>(st.lifted.keySet())) {
                if (v == null || matched.contains(v)) continue;
                Float lift = st.lifted.remove(v);
                JdLayoutGuard.release(v, JdLayoutGuard.TRANSLATION_Y);
                if (lift != null && v.getTranslationY() != 0f) {
                    v.setTranslationY(v.getTranslationY() + lift.floatValue());
                }
            }
            String sig = matched.size() + "|" + hits.size() + "|" + nearMiss
                    + "|" + dockTop + "|" + probeIdx;
            if (st.diagN != matched.size() || !sig.equals(st.diagSig)) {
                st.diagN = matched.size();
                st.diagSig = sig;
                Glass.log("Dock:京东结算栏上抬=" + matched.size()
                        + " dockTop=" + dockTop + " target=" + targetBottom
                        + " visited=" + visited + " hits=" + hits.size()
                        + " 探针=" + probeIdx + " 几何候选=" + geoCands.size()
                        + " Compose=" + composeViews.size()
                        + (!nearMiss.isEmpty() ? " 近失=" + nearMiss : ""));
            }
        } catch (Throwable ignored) {
        }
    }

    private static boolean isCheckoutText(View v) {
        String s = textOf(v);
        return s != null && (s.contains("结算") || s.contains("全选")
                || s.contains("合计"));
    }

    private static String textOf(View v) {
        if (v instanceof TextView) {
            CharSequence t = ((TextView) v).getText();
            if (t != null && t.length() > 0) return t.toString();
        }
        CharSequence cd = v.getContentDescription();
        return cd == null ? null : cd.toString();
    }

    private static boolean isDescendantOf(View v, View anc) {
        for (View p = v.getParent() instanceof View ? (View) v.getParent() : null;
                p != null; p = p.getParent() instanceof View
                ? (View) p.getParent() : null) {
            if (p == anc) return true;
        }
        return false;
    }

    /** 几何候选里挑最高的整宽底栏容器（领券条+结算栏合体优先整条抬）。 */
    private static View pickGeoCandidate(List<View> cands, float d) {
        View best = null;
        for (View c : cands) {
            if (!hasClickable(c, new int[]{400})) continue;
            if (hasScrollableCover(c, new int[]{400})) continue;
            if (best == null || c.getHeight() > best.getHeight()) best = c;
        }
        return best;
    }

    private static boolean hasClickable(View v, int[] budget) {
        if (v == null || budget[0]-- <= 0) return false;
        if (v.isClickable()) return true;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                if (hasClickable(g.getChildAt(i), budget)) return true;
            }
        }
        return false;
    }

    private static boolean hasScrollableCover(View v, int[] budget) {
        if (v == null || budget[0]-- <= 0) return false;
        String cn = v.getClass().getName();
        if ((cn.contains("RecyclerView") || cn.contains("ScrollView")
                || cn.contains("WebView") || cn.contains("ListView"))
                && v.getHeight() > 0) {
            return true;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                View c = g.getChildAt(i);
                if (c.getHeight() >= v.getHeight() * 0.8f
                        && hasScrollableCover(c, budget)) return true;
            }
        }
        return false;
    }

    /** 几何候选里挑包住语义结算底边的最高整宽容器（领券条+结算栏整条抬）。 */
    private static View pickGeoContaining(List<View> cands, int bottomWin, float d) {
        View best = null;
        int[] loc = new int[2];
        for (View c : cands) {
            c.getLocationInWindow(loc);
            int rawB = loc[1] + c.getHeight() - Math.round(c.getTranslationY());
            int rawT = rawB - c.getHeight();
            if (bottomWin < rawT || bottomWin > rawB + (int) (6f * d)) continue;
            if (!hasClickable(c, new int[]{400})) continue;
            if (hasScrollableCover(c, new int[]{400})) continue;
            if (best == null || c.getHeight() > best.getHeight()) best = c;
        }
        return best;
    }

    private static final class SemHit {
        View view;
        int bottomWin;
        int width;
    }

    /**
     * 在整高 ComposeView 语义树里找「结算/全选/合计」节点，取 Dock 带内
     * 底边最低者。逆序遍历：结算栏在语义树尾，正序预算先耗在商品列表。
     * 搜索节流 400ms（布局监听高频触发时不反复建语义树）。
     */
    private static SemHit searchSemantics(List<View> composeViews, State st,
            int dockTop, int rootW, int rootH, float d) {
        long now = System.currentTimeMillis();
        if (now - st.lastSemSearchMs < 400) return null;
        st.lastSemSearchMs = now;
        SemHit best = null;
        try {
            for (View cv : composeViews) {
                int[] win = new int[2];
                int[] scr = new int[2];
                cv.getLocationInWindow(win);
                cv.getLocationOnScreen(scr);
                int dy = win[1] - scr[1];
                AccessibilityNodeInfo rootNode = cv.createAccessibilityNodeInfo();
                if (rootNode == null) continue;
                Rect[] found = new Rect[1];
                findCheckoutNode(rootNode, new int[]{20000}, dy, dockTop, rootH, d, found);
                try { rootNode.recycle(); } catch (Throwable ignored) {}
                if (found[0] == null) continue;
                int bottomWin = found[0].bottom + dy;
                if (best == null || bottomWin > best.bottomWin) {
                    best = new SemHit();
                    best.view = cv;
                    best.bottomWin = bottomWin;
                    best.width = found[0].width();
                }
            }
        } catch (Throwable ignored) {
        }
        return best;
    }

    private static void findCheckoutNode(AccessibilityNodeInfo node, int[] budget,
            int dy, int dockTop, int rootH, float d, Rect[] best) {
        if (node == null || budget[0]-- <= 0) return;
        CharSequence t = node.getText();
        CharSequence cd = node.getContentDescription();
        String s = (t == null ? "" : t.toString())
                + (cd == null ? "" : cd.toString());
        if (s.contains("结算") || s.contains("全选") || s.contains("合计")) {
            Rect r = new Rect();
            node.getBoundsInScreen(r);
            int bottomWin = r.bottom + dy;
            if (r.height() > 0 && r.width() > 0
                    && bottomWin >= dockTop - 28f * d && bottomWin <= rootH
                    && (best[0] == null || bottomWin > best[0].bottom + dy)) {
                best[0] = r;
            }
        }
        for (int i = node.getChildCount() - 1; i >= 0; i--) {
            AccessibilityNodeInfo child = node.getChild(i);
            if (child == null) continue;
            findCheckoutNode(child, budget, dy, dockTop, rootH, d, best);
            try { child.recycle(); } catch (Throwable ignored) {}
            if (budget[0] <= 0) return;
        }
    }

    /**
     * 缩短 ComposeView 高度顶起底锚结算栏：给 ComposeView 加 padding
     * 内容不理（照样铺满画布），缩高度后底锚栏上移、列表视口变矮，
     * 顶边不动。原 LayoutParams 高度记账，离开购物车还原；宿主重排
     * 把高度写回时下一拍扫描再缩（applyShrink 幂等）。
     */
    private static void applyShrink(State st, View cv, int added) {
        try {
            if (st.shrinkView != cv) {
                restoreShrink(st);
                st.shrinkView = cv;
                ViewGroup.LayoutParams lp = cv.getLayoutParams();
                st.shrinkOrigLpH = lp == null ? -2 : lp.height;
                st.shrinkRawH = cv.getHeight();
                st.shrinkMiss = 0;
            }
            st.shrinkAdded = added;
            ViewGroup.LayoutParams lp = cv.getLayoutParams();
            if (lp == null) return;
            if (lp.height < 0) st.shrinkRawH = cv.getHeight();
            int wantH = st.shrinkRawH - added;
            // 守卫登记（第7项）：缩高目标登记，宿主重排写回在分发点改回。
            if (wantH > 0) JdLayoutGuard.ownHeight(cv, st.shrinkOrigLpH, wantH);
            if (wantH > 0 && lp.height != wantH) {
                lp.height = wantH;
                cv.setLayoutParams(lp);
            }
        } catch (Throwable ignored) {
        }
    }

    private static void restoreShrink(State st) {
        try {
            if (st.shrinkView != null) {
                JdLayoutGuard.release(st.shrinkView, JdLayoutGuard.HEIGHT);
                ViewGroup.LayoutParams lp = st.shrinkView.getLayoutParams();
                if (lp != null && lp.height != st.shrinkOrigLpH) {
                    lp.height = st.shrinkOrigLpH;
                    st.shrinkView.setLayoutParams(lp);
                }
            }
        } catch (Throwable ignored) {
        }
        st.shrinkView = null;
        st.shrinkAdded = 0;
        st.shrinkRawBottom = 0;
        st.shrinkMiss = 0;
    }

    /** 从文字命中爬到整宽栏容器；爬不到返回 null。 */
    private static View climbToBar(View hit, ViewGroup root, int rootW, int rootH,
                                   int dockTop, float d, State st) {
        View best = null;
        View v = hit;
        int[] loc = new int[2];
        for (int hop = 0; hop < 10 && v != null && v != root; hop++) {
            int w = v.getWidth();
            int h = v.getHeight();
            if (w >= rootW * 0.55f && h >= 28f * d && h <= 160f * d) {
                v.getLocationInWindow(loc);
                int rawBottom = loc[1] + h - Math.round(v.getTranslationY());
                int rawTop = rawBottom - h;
                if (rawBottom >= dockTop - 28f * d && rawTop >= rootH * 0.5f) {
                    best = v;
                }
            }
            if (h > 160f * d && best != null) break;
            v = v.getParent() instanceof View ? (View) v.getParent() : null;
        }
        return best;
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
