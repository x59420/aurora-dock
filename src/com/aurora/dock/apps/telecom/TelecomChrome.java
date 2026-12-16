package com.aurora.dock.apps.telecom;

import android.app.Activity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.LinearLayout;

import com.aurora.dock.Glass;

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
 * · 补高多少，paddingBottom 就加多少（原值+ext），不归零、不动 bottomMargin：
 *   内容盒底边原地不动，锚底子项/列表末项位置不变，只是容器背景与
 *   clipToPadding=false 后的列表绘制延伸到屏底，玻璃背后仍有真像素。
 * · 竖排 LinearLayout 里下方还有可见非底栏兄弟的候选跳过（扩它会把兄弟推走）；
 *   Compose/WebView/视频/RN/overlay 类容器跳过（padding 补偿对它们无效，
 *   锚底内容会真下沉），靠其父链的背景铺底。
 * · 切页/结构变化还原：不在当前链内、离树、隐藏、或底边被宿主收回到底栏
 *   上沿上方（键盘/弹层/推送页）时，按原值还原（宿主已改写的值不覆盖）。
 * · 布局监听只廉价复核已扩链的漂移（不再全树扫描），全扫只在 apply 节拍里。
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
    }

    private static final class Cand {
        View v;
        int top, w, h, depth;
        boolean scrollable;
    }

    private static final class State {
        final WeakHashMap<View, Saved> saved = new WeakHashMap<View, Saved>();
        WeakReference<View> rootRef;
        WeakReference<View> contentRef;
        View.OnLayoutChangeListener listener;
        long lastPass;
        long lastListenerFix;
        int origBarH;
        String diagSig = "";
    }

    private static final WeakHashMap<Activity, State> STATES = new WeakHashMap<Activity, State>();

    public static void apply(Activity act, ViewGroup bar, int origBarH) {
        com.aurora.dock.apps.generic.GenericChrome.apply(act, bar);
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
        long now = android.os.SystemClock.uptimeMillis();
        if (now - st.lastPass < 400L) return;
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
            if (linearSiblingBelow(v, bar, d)) {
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
            int ext = expand(c, rootH, maxExt, st);
            if (ext > 0) {
                expanded++;
                if (detail.length() > 0) detail.append(' ');
                detail.append(c.v.getClass().getSimpleName())
                        .append(' ').append(c.w).append('x').append(c.h)
                        .append('@').append(c.top)
                        .append("+ext").append(ext);
            }
        }

        String sig = expanded + "|" + detail + "|" + skip[0] + "," + skip[1] + "," + skip[2]
                + "," + skip[3] + "," + skip[4] + "|" + restored;
        if (!sig.equals(st.diagSig)) {
            st.diagSig = sig;
            Glass.log("Dock:电信铺底链 候选=" + cands.size() + " 已扩=" + expanded
                    + " 还原=" + restored + " 跳过[坏类=" + skip[0] + " 线性兄弟=" + skip[1]
                    + " 底栏祖先=" + skip[2] + " 离屏=" + skip[3] + " 其它分支=" + skip[4]
                    + "] 扫描=" + visited + " 明细:" + (detail.length() == 0 ? "无" : detail));
        }
    }

    private static int score(Cand c, int rootH) {
        return c.h + (c.scrollable ? rootH / 10 : 0);
    }

    /**
     * 补高到屏底，paddingBottom 同步加 ext 补偿（内容盒底边不动）。
     * 返回 ext（<=0 表示没扩）。
     */
    private static int expand(Cand c, int rootH, int maxExt, State st) {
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
                st.saved.put(page, sv);
            } else {
                // 宿主改写了原值（换了内容/规格）：采纳新原值，不拿旧账顶回去。
                if (lp.height != sv.desiredH && lp.height != sv.lpHeight) {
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
            if (lp.height != desiredH) {
                lp.height = desiredH;
                page.setLayoutParams(lp);
            }
            int wantPad = sv.paddingBottom + ext;
            if (page.getPaddingBottom() != wantPad) {
                page.setPadding(page.getPaddingLeft(), page.getPaddingTop(),
                        page.getPaddingRight(), wantPad);
            }
            if (page instanceof ViewGroup && ((ViewGroup) page).getClipToPadding()) {
                ((ViewGroup) page).setClipToPadding(false);
                sv.changedClip = true;
            }
            return ext;
        } catch (Throwable ignored) {
            return 0;
        }
    }

    // ------------------------------------------------------------------ 还原

    /** 只还原仍是我们写的值；宿主已改写的一律不覆盖。 */
    private static void restoreValues(View v, Saved sv) {
        if (v == null || sv == null) return;
        try {
            ViewGroup.LayoutParams lp = v.getLayoutParams();
            if (lp != null && lp.height == sv.desiredH && sv.desiredH != 0) {
                lp.height = sv.lpHeight;
                v.setLayoutParams(lp);
            }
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
                        if (lp != null && sv.desiredH > 0 && lp.height != sv.desiredH
                                && lp.height == sv.lpHeight) {
                            lp.height = sv.desiredH;
                            page.setLayoutParams(lp);
                        }
                        int wantPad = sv.paddingBottom + sv.ext;
                        if (page.getPaddingBottom() == sv.paddingBottom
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
     */
    private static boolean linearSiblingBelow(View v, ViewGroup bar, float d) {
        try {
            ViewParent p = v.getParent();
            if (!(p instanceof LinearLayout)) return false;
            LinearLayout parent = (LinearLayout) p;
            if (parent.getOrientation() != LinearLayout.VERTICAL) return false;
            int idx = parent.indexOfChild(v);
            if (idx < 0) return false;
            int minH = (int) (8f * d);
            for (int i = idx + 1; i < parent.getChildCount(); i++) {
                View sib = parent.getChildAt(i);
                if (sib == null || sib == bar || isAncestor(sib, bar)) continue;
                if (sib.getVisibility() == View.VISIBLE && sib.getHeight() > minH) return true;
            }
            return false;
        } catch (Throwable t) {
            return false;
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
}
