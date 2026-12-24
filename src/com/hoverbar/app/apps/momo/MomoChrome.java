package com.hoverbar.app.apps.momo;

import android.app.Activity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;

import com.hoverbar.app.Glass;

import java.util.ArrayList;
import java.util.WeakHashMap;

/**
 * 陌陌右下角悬浮按钮上抬（用户截图：小宇宙蓝 pill / 消息圆形按钮 / 直播粉 pill，
 * 三个界面右下角都有，被 Dock 盖住一半点不到；用户决定移到 Dock 上方）。
 *
 * 成因：按钮原生锚在内容底边上方（底栏之上），内容铺到屏底后它跟着沉进
 * Dock 带。三个界面是三个不同的按钮（发布/动态类），id 各异且可能随版本变，
 * 所以不认 id、只认几何：贴右缘、底边压过目标线（Dock 上方 4dp）、尺寸是
 * 悬浮按钮量级、带文字/可点/图片内容。
 *
 * 2026-12-16 用户反馈三处都没抬高（日志 22:31 上传无陌陌段，代码审计）：
 * 旧判据太窄——必须自身可点击（pill 容器常不可点、可点的是子 View）、
 * 贴右缘 16dp 内、宽 ≤230dp、高 ≤84dp、顶边在屏高 68% 以下、祖先有
 * RecyclerView/ScrollView 一律否决，且 BFS 预算 4000 不剪不可见/屏外
 * pager 邻页子树，大树里常耗尽在到达按钮之前。现与番茄右下悬浮对齐：
 * 内容判据替代自身可点击、尺寸/贴右放宽、滚动树里严格悬浮形放行、
 * DFS 剪不可见与横向屏外子树、预算 9000 + 时间封顶，诊断行带近失原因
 * 计数，下一版日志能直接定点卡在哪条。
 *
 * 上抬量 = 底边 −（Dock 上沿 − 4dp 间隙），translationY 绝对设定，触摸
 * 区域跟随，不动原生布局；上下叠放的成组同量、间距不变。布局监听同帧
 * 扫描（切 tab 新按钮出现即抬，不先沉后跳）；不再命中的已抬按钮还原，
 * 隐藏但还在树上的保留（切回来同帧已在位）。
 *
 * 2026-12-17 用户反馈三件（日志 01:43 上传无陌陌段，代码审计）：
 * ① 更多界面没有东西要抬高，现在错误地抬到别的东西——更多页整页不抬，
 * 已抬的当场还原；当前格按原生底栏 isSelected 中心/选中文字认（与平台
 * 同一读法），读不到保持上次读数不翻转。
 * ② 小宇宙控件高度要和消息/直播一样——小宇宙 pill 原生底边可能停在
 * 目标线之上（没被 Dock 盖住就进不了候选），与消息/直播抬到目标线的
 * 底边差一截；小宇宙页候选窗向上放宽，最下那颗底边精确对齐目标线
 * （高了就下移对齐，只对齐最下那颗，不成组拖带）。
 * ③ 直播控件没固定住——宿主滚动/动画改 translationY 时旧判据把已抬
 * 控件判为位移近失、随即还原记账，下一趟又抬回来，来回跳。已抬控件
 * 不再因宿主改位移被否决，绘制前把 translationY 精确钉回抬升位
 * （双向都钉，固定高度出现即在位）；瞬时漏认 700ms 内不还原。
 *
 * 2026-12-18 用户追问三界面位置为什么还是不一致、参数是否一致、
 * 是否都在 Dock 上方 4dp（日志 13:39 上传无陌陌段，代码审计）：
 * 此前参数并不一致——只有小宇宙页双向对齐目标线（底边高了下移、
 * 低了上抬），直播/消息只在底边压过目标线时上抬，原生底边停在
 * 目标线之上的那页就留在原生高度，三页底边不在同一条线。现直播/
 * 消息/小宇宙三页统一同一参数：同一目标线（Dock 上沿 − 4dp）、
 * 同一候选窗（目标线以上 80dp 内进候选）、双向精确对齐；量测改
 * 视觉底边（pivot+scaleY，缩放动画时 loc+height 量不到真底边），
 * 候选是包裹层时按大子层（pill 本体）底边对齐，不按包裹层透明
 * padding 底边，免得三页包裹层 padding 不同、pill 视觉底边差一截。
 * 诊断行带对齐后底边，下轮日志可直接核三页是否同线。
 */
public final class MomoChrome {

    private MomoChrome() {}

    /** tab 顺序与 MomoAssets.tabLabels 一致：首页/直播/消息/小宇宙/更多。 */
    private static final int TAB_LIVE = 1, TAB_MSG = 2, TAB_UNIVERSE = 3, TAB_MORE = 4;
    private static final String[] TAB_LABELS = {"首页", "直播", "消息", "小宇宙", "更多"};

    private static final class State {
        /** 已上抬的按钮 → 上抬量 px（小宇宙对齐下移时为负；还原时只摘我们的偏移）。 */
        final WeakHashMap<View, Float> lifted = new WeakHashMap<View, Float>();
        /** 已抬按钮瞬时漏认的起始时刻，700ms 内不还原防来回跳。 */
        final WeakHashMap<View, Long> missSince = new WeakHashMap<View, Long>();
        /** 当前选中格锁存，读不到保持旧值不翻转；-1 = 还没读到过。 */
        int selectedTab = -1;
        boolean layoutHooked;
        boolean preDrawHooked;
        boolean scanning;
        long diagSig = Long.MIN_VALUE;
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
        hookLayout(act, bar, origBarH, st);
    }

    /** 切 tab 后新页按钮布局同帧就抬，不等下一轮 tick（防先被盖住再跳上去）。 */
    private static void hookLayout(final Activity act, final ViewGroup bar,
                                   final int origBarH, final State st) {
        if (st.layoutHooked) return;
        View decor = act.getWindow() == null ? null : act.getWindow().getDecorView();
        if (decor == null) return;
        st.layoutHooked = true;
        if (!st.preDrawHooked) {
            st.preDrawHooked = true;
            try {
                decor.getViewTreeObserver().addOnPreDrawListener(
                        new android.view.ViewTreeObserver.OnPreDrawListener() {
                            @Override public boolean onPreDraw() {
                                // 固定住：宿主滚动/点击/重绑改 translationY
                                // （往上带或往下沉）都在绘制前精确钉回抬升位，
                                // 双向都钉，不等下一趟扫描才回来。隐藏/脱树的
                                // 不碰，切回来扫描同帧再钉。
                                for (java.util.Map.Entry<View, Float> e
                                        : new ArrayList<java.util.Map.Entry<View, Float>>(
                                                st.lifted.entrySet())) {
                                    View v = e.getKey();
                                    if (v != null && e.getValue() != null
                                            && v.isAttachedToWindow() && v.isShown()
                                            && Math.abs(v.getTranslationY()
                                                    + e.getValue()) > 2f) {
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
                            scan(act, bar, origBarH, st);
                        }
                    });
        } catch (Throwable ignored) {
        }
    }

    // 近失原因下标（诊断行用）。
    private static final int R_SIZE = 0, R_RIGHT = 1, R_BOTTOM = 2,
            R_CONTENT = 3, R_SCROLL = 4, R_TY = 5;

    private static void scan(Activity act, ViewGroup bar, int origBarH, State st) {
        if (st.scanning) return;
        st.scanning = true;
        try {
            View decor = act.getWindow() == null ? null : act.getWindow().getDecorView();
            if (!(decor instanceof ViewGroup)) return;
            // 底栏不在屏上（二级页 Dock 不显示）不扫，免误抬那边的元素；
            // 已抬的保留记账，回主页面同帧已在位。
            if (!bar.isAttachedToWindow() || !bar.isShown()) return;
            ViewGroup root = (ViewGroup) decor;
            int rootW = root.getWidth();
            int rootH = root.getHeight();
            if (rootW <= 0 || rootH <= 0) return;
            float d = act.getResources().getDisplayMetrics().density;
            if (!(d > 0f) || d > 10f) return;

            int[] barLoc = new int[2];
            bar.getLocationInWindow(barLoc);
            int barH = origBarH > 0 ? origBarH : bar.getHeight();
            if (barLoc[1] <= 0 || barH <= 0) return;
            // 原生底栏可能已被压成 0 高：loc 是底边不是上沿，按「底边 − 原栏高」
            // 还原上沿再算 Dock 上沿（同淘宝/贴吧/京东/拼多多，栏高正常时等值）。
            int barTop = barLoc[1] + bar.getHeight() - barH;
            // Dock 64dp 高、与原生底栏同中心（IsoOverlay 同公式）。
            int dockTop = Glass.dockTop(act, decor, rootH, d,
                    barTop + (barH - (int) (64f * d)) / 2);
            int targetBottom = dockTop - (int) (4f * d);
            int maxLift = (int) (240f * d);

            // 当前格：读到才更新锁存，读不到保持旧值不翻转。
            int tab = readSelectedTab(bar);
            if (tab >= 0) st.selectedTab = tab;
            tab = st.selectedTab;
            if (tab == TAB_MORE) {
                // 更多界面没有东西要抬高：整页不扫，已抬且还露着的当场
                // 还原（隐藏在邻页的保留记账，切回去同帧已在位）。
                int restored = 0;
                for (View v : new ArrayList<View>(st.lifted.keySet())) {
                    if (v == null || !v.isAttachedToWindow() || !v.isShown()) continue;
                    Float lift = st.lifted.remove(v);
                    st.missSince.remove(v);
                    MomoLayoutGuard.release(v, MomoLayoutGuard.TRANSLATION_Y);
                    if (lift != null && v.getTranslationY() != 0f) {
                        v.setTranslationY(v.getTranslationY() + lift.floatValue());
                        restored++;
                    }
                }
                long sig = 0x4d4f5245L + restored;
                if (sig != st.diagSig) {
                    st.diagSig = sig;
                    Glass.log("Dock:陌陌更多页不抬高 还原=" + restored);
                }
                return;
            }
            // 三界面同一参数：直播/消息/小宇宙都双向对齐同一目标线
            // （Dock 上沿 − 4dp）。此前只有小宇宙双向对齐，直播/消息
            // 原生底边停在目标线之上时留在原生高度，三页不在同一条线。
            boolean alignPage = tab == TAB_LIVE || tab == TAB_MSG
                    || tab == TAB_UNIVERSE;

            ArrayList<View> cand = new ArrayList<View>();
            ArrayList<int[]> geo = new ArrayList<int[]>(); // 未抬 left, top, right, bottom
            int[] near = new int[6];
            java.util.ArrayDeque<View> stack = new java.util.ArrayDeque<View>();
            stack.push(root);
            int visited = 0;
            int[] loc = new int[2];
            long scanT0 = android.os.SystemClock.uptimeMillis();
            while (!stack.isEmpty() && visited++ < 9000) {
                if ((visited & 255) == 0
                        && android.os.SystemClock.uptimeMillis() - scanT0 > 14) break;
                View v = stack.pop();
                if (v == null || v == bar) continue;
                if (v != root) {
                    if (!v.isShown() || v.getAlpha() < 0.05f) continue;
                    // 自家玻璃层不碰。
                    if (v.getClass().getName().startsWith("com.hoverbar.app")) continue;
                    v.getLocationInWindow(loc);
                    // 横向整棵屏外（pager 邻页）剪掉，不耗预算。
                    if (loc[0] + v.getWidth() <= 0 || loc[0] >= rootW) continue;
                    int reason = checkFab(v, root, rootW, rootH, targetBottom, d, st, loc,
                            alignPage);
                    if (reason == -1) {
                        int rawBottom = contentBottom(v, d)
                                - Math.round(v.getTranslationY());
                        if (cand.size() < 64) {
                            cand.add(v);
                            geo.add(new int[]{loc[0], rawBottom - v.getHeight(),
                                    loc[0] + v.getWidth(), rawBottom});
                        }
                        continue; // 最外层已认，子树不入栈防双重上抬
                    }
                    if (reason >= 0) near[reason]++;
                }
                if (v instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) v;
                    for (int i = g.getChildCount() - 1; i >= 0; i--) {
                        View c = g.getChildAt(i);
                        if (c != null && c != bar) stack.push(c);
                    }
                }
            }

            // 分组：种子是组内最下那颗，组量 = 种子底边 − 目标线，
            // 纵向相邻（间距 ≤32dp）且横向重叠过半的同量，间距不变。
            int n = cand.size();
            Integer[] order = new Integer[n];
            for (int i = 0; i < n; i++) order[i] = i;
            java.util.Arrays.sort(order, new java.util.Comparator<Integer>() {
                @Override public int compare(Integer a, Integer b) {
                    return geo.get(b)[3] - geo.get(a)[3];
                }
            });
            int[] amount = new int[n];
            boolean[] assigned = new boolean[n];
            boolean pullDownUsed = false;
            for (int oi = 0; oi < n; oi++) {
                int i = order[oi];
                if (assigned[i]) continue;
                int amt = geo.get(i)[3] - targetBottom;
                if (amt > maxLift) amt = maxLift;
                if (amt < 0) {
                    // 下移对齐只给最下那颗（pill 本体），且只对齐
                    // 一颗；其余候选底边在目标线之上不欠抬高，量归零。
                    if (!alignPage || pullDownUsed) amt = 0;
                    else pullDownUsed = true;
                }
                ArrayList<Integer> group = new ArrayList<Integer>();
                group.add(i);
                assigned[i] = true;
                amount[i] = amt;
                // 下移对齐不成组拖带上面的元素，只动 pill 本体。
                boolean grew = amt > 0;
                while (grew) {
                    grew = false;
                    for (int j = 0; j < n; j++) {
                        if (assigned[j]) continue;
                        for (int k = 0; k < group.size(); k++) {
                            int[] a = geo.get(group.get(k));
                            int[] b = geo.get(j);
                            int overlap = Math.min(a[2], b[2]) - Math.max(a[0], b[0]);
                            int narrower = Math.min(a[2] - a[0], b[2] - b[0]);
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

            int hits = 0;
            int totalAmt = 0;
            int seedBottom = n > 0 ? geo.get(order[0])[3] : 0;
            java.util.HashSet<View> matched = new java.util.HashSet<View>(cand);
            for (int i = 0; i < n; i++) {
                View v = cand.get(i);
                // 单次实测、绝对设定：跑多少趟结果一样，不棘轮。
                // 守卫登记（第7项）：与既有 preDraw 双向精确钉位同口径，
                // 宿主写回在分发点就改回，不等绘制前。
                if (amount[i] != 0) {
                    MomoLayoutGuard.ownTranslationY(v, 0f, -amount[i]);
                } else {
                    MomoLayoutGuard.release(v, MomoLayoutGuard.TRANSLATION_Y);
                }
                if (v.getTranslationY() != -amount[i]) v.setTranslationY(-amount[i]);
                st.missSince.remove(v);
                if (amount[i] != 0) {
                    unclipAncestors(v, root, geo.get(i)[1] - amount[i],
                            geo.get(i)[3] - amount[i]);
                    st.lifted.put(v, (float) amount[i]);
                    hits++;
                    totalAmt += amount[i];
                } else {
                    st.lifted.remove(v);
                }
            }
            // 不再命中的已抬按钮还原（切页/按钮消失后不留偏移）；
            // 隐藏但还在树上的保留，宿主改过 translationY 的只摘我们的
            // 抬升基准、保留宿主自己的偏移。瞬时漏认（滚动/动画中判据
            // 抖一拍）700ms 内不还原，免得直播控件沉下去又抬回来跳。
            long nowMs = android.os.SystemClock.uptimeMillis();
            for (View v : new ArrayList<View>(st.lifted.keySet())) {
                if (v == null || matched.contains(v)) continue;
                if (v.isAttachedToWindow() && !v.isShown()) continue;
                if (v.isAttachedToWindow()) {
                    Long since = st.missSince.get(v);
                    if (since == null) {
                        st.missSince.put(v, nowMs);
                        continue;
                    }
                    if (nowMs - since < 700L) continue;
                }
                st.missSince.remove(v);
                Float lift = st.lifted.remove(v);
                MomoLayoutGuard.release(v, MomoLayoutGuard.TRANSLATION_Y);
                if (lift != null && v.getTranslationY() != 0f) {
                    v.setTranslationY(v.getTranslationY() + lift.floatValue());
                }
            }
            int alignedBottom = n > 0 ? seedBottom - amount[order[0]] : 0;
            long sig = ((long) hits << 40) + ((long) totalAmt << 20)
                    + ((long) (tab + 1) << 56) + seedBottom
                    + near[0] * 100000L + near[1] * 10000L + near[2] * 1000L
                    + near[3] * 100L + near[4] * 10L + near[5];
            if (sig != st.diagSig) {
                st.diagSig = sig;
                Glass.log("Dock:陌陌悬浮按钮上抬=" + hits
                        + " 页=" + tab + " 量=" + totalAmt + "px dockTop=" + dockTop
                        + " 目标底边=" + targetBottom + " 最下底边=" + seedBottom
                        + " 对齐后底边=" + alignedBottom
                        + " 扫描=" + visited
                        + " 近失[尺寸=" + near[R_SIZE] + " 贴右=" + near[R_RIGHT]
                        + " 底边=" + near[R_BOTTOM] + " 内容=" + near[R_CONTENT]
                        + " 滚动=" + near[R_SCROLL] + " 位移=" + near[R_TY] + "]");
                if (hits > 0) {
                    StringBuilder names = new StringBuilder();
                    for (View lv : st.lifted.keySet()) {
                        if (lv == null || names.length() >= 120) continue;
                        Float amt = st.lifted.get(lv);
                        names.append(lv.getClass().getSimpleName()).append('@')
                                .append(amt == null ? 0 : -amt.floatValue())
                                .append(' ');
                    }
                    com.hoverbar.app.Evidence.ok("抬高", 0L, "hook:raise",
                            "陌陌悬浮按钮 hits=" + hits + " 目标底边=" + targetBottom
                                    + " 明细=" + names.toString().trim());
                }
            }
        } catch (Throwable ignored) {
        } finally {
            st.scanning = false;
        }
    }

    /**
     * 右下悬浮按钮几何判据。已抬的按未抬底边判（当前底边 − translationY）。
     * 返回 -1 命中；>=0 是近失原因下标（只对右下区域的元素计数，诊断用）；
     * -2 与右下无关不计数。
     */
    private static int checkFab(View v, ViewGroup root, int rootW, int rootH,
                                int targetBottom, float d, State st, int[] loc,
                                boolean alignPage) {
        int w = v.getWidth();
        int h = v.getHeight();
        int right = loc[0] + w;
        int rawBottom = visualBottom(v) - Math.round(v.getTranslationY());
        // 只对右下区域的元素记近失，免得诊断行被全屏元素淹没。
        boolean region = right > rootW * 0.7f && rawBottom > rootH * 0.72f;
        if (w < 32f * d || w > 300f * d || h < 28f * d || h > 140f * d) {
            return region ? R_SIZE : -2;
        }
        if (right < rootW - 48f * d || loc[0] < rootW * 0.3f) {
            return region ? R_RIGHT : -2;
        }
        // 三界面同一候选窗：底边停在目标线以上 80dp 内也认，双向
        // 对齐到同一目标线（Dock 上沿 − 4dp）；非三界面只认压线需抬。
        // 顶边在屏幕下部，底边不超出屏底太多（半藏/屏外元素不认）。
        // 尺寸/贴右已过，再按大子层（pill 本体）底边判对齐窗。
        rawBottom = contentBottom(v, d) - Math.round(v.getTranslationY());
        int bottomFloor = alignPage
                ? targetBottom - (int) (80f * d)
                : targetBottom + (int) (2f * d);
        if (rawBottom <= bottomFloor
                || rawBottom > rootH + 24f * d
                || rawBottom - h < rootH * 0.5f) {
            return region ? R_BOTTOM : -2;
        }
        // 宿主自己在用 translationY（入场/拖动动画）别打架，我们抬的值除外；
        // 小偏移（≤16dp）不否决，几何按实际 ty 还原。已抬的控件宿主改了
        // 位移也不否决——否决会触发还原记账、下一趟再抬回来，控件就
        // 固定不住（直播页）；绘制前守卫会把位移钉回抬升位。
        float ty = v.getTranslationY();
        Float prev = st.lifted.get(v);
        if (prev == null && ty != 0f && Math.abs(ty) > 16f * d) {
            return R_TY;
        }
        if (!hasControlContent(v)) return R_CONTENT;
        // 滚动容器里的元素多是列表项，抬了会跟着列表走；但悬浮按钮也可能
        // 挂在滚动树里，一刀切否决它永远抬不起来。滚动树里只认严格悬浮形：
        // 贴右缘 36dp 内、宽 ≤240dp、高 ≤110dp（列表项通常整宽，进不了）。
        ViewParent p = v.getParent();
        int hops = 0;
        while (p instanceof View && p != root && hops++ < 24) {
            String cn = p.getClass().getName();
            // ViewPager 不排除：悬浮按钮本就住在 tab 页里。
            if (cn.contains("RecyclerView") || cn.contains("ScrollView")
                    || cn.contains("ListView")) {
                if (right < rootW - 36f * d || w > 240f * d || h > 110f * d) {
                    return R_SCROLL;
                }
                break;
            }
            p = ((View) p).getParent();
        }
        return -1;
    }

    /** 视觉底边（窗口坐标，含自身 translationY）：pivot+scaleY 算，
     * 缩放时 loc+height 量到的不是真底边（同贴吧钉底口径）。 */
    private static int visualBottom(View v) {
        int[] loc = new int[2];
        v.getLocationInWindow(loc);
        float pivotY = v.getPivotY();
        return loc[1] + Math.round(pivotY + (v.getHeight() - pivotY) * v.getScaleY());
    }

    /**
     * 对齐用的底边：候选是包裹层（大子层占宽 ≥60%/高 ≥50%，如 pill
     * 本体）时按大子层底边对齐，包裹层底下透明 padding 不算高度——
     * 三页包裹层 padding 不同时按包裹层底边对齐，pill 视觉底边就差
     * 一截。候选本身是 pill（子层只是图标/文字）时用自身底边。
     */
    private static int contentBottom(View v, float d) {
        int bottom = visualBottom(v);
        if (!(v instanceof ViewGroup)) return bottom;
        ViewGroup g = (ViewGroup) v;
        int best = Integer.MIN_VALUE;
        for (int i = 0; i < g.getChildCount(); i++) {
            View c = g.getChildAt(i);
            if (c == null || !c.isShown()) continue;
            if (c.getWidth() < v.getWidth() * 0.6f
                    || c.getHeight() < v.getHeight() * 0.5f) continue;
            int cb = visualBottom(c);
            if (cb <= bottom + 2 && cb >= bottom - (int) (32f * d) && cb > best) {
                best = cb;
            }
        }
        return best != Integer.MIN_VALUE && best < bottom - 2 ? best : bottom;
    }

    /**
     * 当前选中格下标（0 首页/1 直播/2 消息/3 小宇宙/4 更多），读不到 -1。
     * 先认选中格文字（与 tabLabels 对上最稳），文字读不到再按 isSelected
     * 中心位置 ÷ 格数（与平台 selectedIndexOf/Instagram 同一读法；整条栏
     * 与宽过两格的容器不算证据，多个命中取中位中心）。
     */
    private static int readSelectedTab(ViewGroup bar) {
        try {
            if (bar == null || bar.getWidth() <= 0) return -1;
            ArrayList<View> hits = new ArrayList<View>();
            collectSelected(bar, bar, hits, 0);
            if (hits.isEmpty()) return -1;
            for (int i = 0; i < hits.size(); i++) {
                String t = textOf(hits.get(i), 0);
                if (t == null) continue;
                for (int k = 0; k < TAB_LABELS.length; k++) {
                    if (TAB_LABELS[k].equals(t.trim())) return k;
                }
            }
            ArrayList<Integer> centers = new ArrayList<Integer>();
            int[] loc = new int[2];
            for (int i = 0; i < hits.size(); i++) {
                View v = hits.get(i);
                v.getLocationInWindow(loc);
                centers.add(loc[0] + v.getWidth() / 2);
            }
            java.util.Collections.sort(centers);
            int center = centers.get(centers.size() / 2);
            bar.getLocationInWindow(loc);
            int idx = (center - loc[0]) * TAB_LABELS.length / bar.getWidth();
            if (idx < 0) idx = 0;
            if (idx > TAB_LABELS.length - 1) idx = TAB_LABELS.length - 1;
            return idx;
        } catch (Throwable ignored) {
            return -1;
        }
    }

    private static void collectSelected(View bar, View v,
                                        ArrayList<View> out, int depth) {
        if (v == null || depth > 5) return;
        if (v != bar && v.isSelected() && v.getWidth() > 0
                && v.getWidth() <= bar.getWidth() * 2 / TAB_LABELS.length) {
            out.add(v);
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                collectSelected(bar, g.getChildAt(i), out, depth + 1);
            }
        }
    }

    /** 这一格里的文字（优先 TextView，其次 contentDescription）。 */
    private static String textOf(View v, int depth) {
        if (v == null || depth > 4) return null;
        try {
            if (v instanceof android.widget.TextView) {
                CharSequence cs = ((android.widget.TextView) v).getText();
                if (cs != null && cs.length() > 0) return cs.toString();
            }
            CharSequence cd = v.getContentDescription();
            if (cd != null && cd.length() > 0) return cd.toString();
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) {
                    String t = textOf(g.getChildAt(i), depth + 1);
                    if (t != null && t.length() > 0) return t;
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    /** 容器自身不可点也认：子树里有可点/文字/图片就是控件内容。 */
    private static boolean hasControlContent(View v) {
        java.util.ArrayDeque<View> stack = new java.util.ArrayDeque<View>();
        stack.push(v);
        int visited = 0;
        while (!stack.isEmpty() && visited++ < 200) {
            View c = stack.pop();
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
            if (c instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) c;
                for (int i = 0; i < g.getChildCount(); i++) {
                    View ch = g.getChildAt(i);
                    if (ch != null) stack.push(ch);
                }
            }
        }
        return false;
    }

    /** 只放开几何上真会裁到抬高后位置的祖先 clip，防按钮被父容器裁没。 */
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
                    if (g.getClipChildren()) g.setClipChildren(false);
                    if (g.getClipToPadding()) g.setClipToPadding(false);
                }
                up = g.getParent();
            }
        } catch (Throwable ignored) {
        }
    }
}
