package com.hoverbar.app.apps.tencentpioneer;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.TextView;

import com.hoverbar.app.BgWriteHook;
import com.hoverbar.app.Glass;
import com.hoverbar.app.Hooks;
import com.hoverbar.app.UnifiedDock;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * 腾讯先锋底色压透明不动高度（2026-12-26 用户定 + 0.2.163 真机日志）。
 *
 * <p>官方包 8.0.0.7029501 主布局 res/UG.xml：根 ConstraintLayout
 * 背景 gamer_color_c03（#fff5f5f5）；GamerBottomTabLayout
 * （home_bottom_tab，56dp，背景 gu_skin_color_202 白）贴底；
 * BanScrollViewPager 高度 0、上贴顶、下约束到栏上沿；栏上方
 * 0.5dp 分隔线（默认 gone，背景 gu_skin_color_208）。
 *
 * <p>0.2.163 真机日志（06:49）实测：五格根背景已清、导航栏透明、
 * Pager 底 2644/2772、页底 2453、Pager 下内边距 56dp，底色还是在。
 * 2644 以下那截没有内容层盖着，露的是根容器往上祖先链/decor/
 * 窗口背景那几层底色；此前延伸 Pager 到屏底 + 下内边距补 56dp
 * 的铺底办法真机证明没去净，整套删除（不再改 Pager 高度/边距/
 * 内边距，不再给 Pager 刷页面底色）。
 *
 * <p>本家做法（只动腾讯先锋）：底色层逐层完全压透明——原生栏
 * 背景（统一机制已压，栏高不归零、布局原生）、根容器背景、栏的
 * 贴底兄弟色带/分隔线、Pager 背景、当前页贴底色带、根往上祖先链
 * 背景、decor 背景、窗口背景；每层登记拦截宿主写回，压的是哪几层
 * 进日志。内容高度/位置不动：Pager/页的边距内边距不改，页根背景
 * 是页面自己的背景不压（只记日志）。导航栏重压透明。中间「+」
 * 弹层不填充（用户已令删除），本家不碰；高亮/文字色在
 * TxfHighlight，不动。拆除时窗口背景还原，其余层由统一机制账本还原。
 */
public final class TxfBaseColor {

    private TxfBaseColor() {}

    private static final class State {
        int generation;
        final Map<String, String> pressed = new LinkedHashMap<>();
        Drawable origWindowBg;
        String origWindowBgDesc;
        boolean windowPressed;
        String windowSource = "未解析";
        String windowReason = "还没解析";
        java.lang.ref.WeakReference<ViewGroup> decorRef;
        int windowWritebacks;
        int windowRepresses;
        int layerWritebacks;
        int repeatedPressSkipped;
        int applyFrames;
        int bgHookSkippedStart = -1;
        String lastWritebackSource = "无";
        int nativePagerPad = -1;
        int nativeBarH = -1;
    }

    private static final Map<View, State> STATES =
            Collections.synchronizedMap(new WeakHashMap<View, State>());

    private static volatile boolean windowHookInstalled;
    private static volatile boolean applyingWindowBg;

    /** 本家窗口背景写回拦截：宿主再写不透明窗口底色，改成透明并记次数/来源。 */
    public static synchronized void installWindowHook() {
        if (windowHookInstalled) return;
        windowHookInstalled = true;
        try {
            Hooks.hook(Hooks.method(Window.class, "setBackgroundDrawable",
                    Drawable.class)).intercept(chain -> {
                try {
                    Object self = chain.getThisObject();
                    if (!applyingWindowBg && self instanceof Window) {
                        View decor = ((Window) self).peekDecorView();
                        for (State st : STATES.values()) {
                            ViewGroup d = st.decorRef == null ? null : st.decorRef.get();
                            if (st.windowPressed && d != null && d == decor) {
                                Object[] args = chain.getArgs().toArray();
                                Drawable want = args.length > 0
                                        && args[0] instanceof Drawable
                                        ? (Drawable) args[0] : null;
                                if (!isTransparent(want)) {
                                    st.windowWritebacks++;
                                    st.lastWritebackSource = callerSource();
                                    if (args.length > 0) {
                                        args[0] = new ColorDrawable(Color.TRANSPARENT);
                                    }
                                    return chain.proceed(args);
                                }
                            }
                        }
                    }
                } catch (Throwable ignored) {}
                return chain.proceed(chain.getArgs().toArray());
            });
        } catch (Throwable t) {
            Glass.warn("腾讯先锋窗口背景写回钩子没挂上 " + t);
        }
    }

    /** 切页（或挂载验真通过）后调用：有界逐帧复查底色，帧数用完就停。 */
    public static void onSelectedChanged(View bar, ViewGroup decor, int selected) {
        if (bar == null || decor == null) return;
        State st = STATES.get(bar);
        if (st == null) {
            st = new State();
            STATES.put(bar, st);
        }
        final State state = st;
        state.decorRef = new java.lang.ref.WeakReference<>(decor);
        if (state.bgHookSkippedStart < 0) {
            state.bgHookSkippedStart = BgWriteHook.skipped();
        }
        final int gen = ++state.generation;
        recheck(bar, decor, selected, state, gen, 60);
    }

    public static void onTeardown(View bar) {
        State st = STATES.remove(bar);
        if (st != null) {
            st.generation++;
            restoreWindowBg(bar, st);
        }
    }

    private static void recheck(View bar, ViewGroup decor, int selected,
                                State state, int gen, int framesLeft) {
        if (gen != state.generation || !bar.isAttachedToWindow()) return;
        apply(bar, decor, state);
        if (framesLeft <= 1) {
            logTruth(bar, decor, selected, state);
            return;
        }
        decor.postOnAnimation(() ->
                recheck(bar, decor, selected, state, gen, framesLeft - 1));
    }

    private static void apply(View bar, ViewGroup decor, State state) {
        state.applyFrames++;
        try {
            // 导航栏只在复查首帧和每30帧重申透明，不逐帧写：
            // 逐帧重写会反复触发重绘，和一直闪有关；写回有钩子拦。
            if (state.applyFrames == 1 || state.applyFrames % 30 == 0) {
                UnifiedDock.reapplyTransparentNavExternal(bar);
            }
            if (!state.windowPressed && state.origWindowBgDesc == null) {
                state.origWindowBg = decor.getBackground();
                state.origWindowBgDesc = bgDesc(decor);
            }
            Object po = bar.getParent();
            if (!(po instanceof ViewGroup)) return;
            ViewGroup root = (ViewGroup) po;
            float density = bar.getResources().getDisplayMetrics().density;
            int barH = (int) (56 * density);
            if (state.nativeBarH < 0 && bar.getHeight() > 0) {
                state.nativeBarH = bar.getHeight();
            }

            // 根容器背景 gamer_color_c03：Pager 没盖住的底部露的就是它往上那几层。
            press(bar, state, "根容器", root);

            // 栏的直接兄弟：贴底色带/分隔线压透明（gone 的也压，
            // 宿主切页把它显示出来时已经没色了；大块内容层单独认 Pager）。
            View pager = null;
            for (int i = 0; i < root.getChildCount(); i++) {
                View c = root.getChildAt(i);
                if (c == null || c == bar) continue;
                if (c.getHeight() > decor.getHeight() * 0.25f
                        && c.getWidth() > decor.getWidth() * 0.5f) {
                    pager = c; // 大块内容层（ViewPager）
                    continue;
                }
                if (c instanceof ViewGroup && ((ViewGroup) c).getChildCount() > 0) {
                    continue;
                }
                if (c instanceof TextView
                        && ((TextView) c).getText() != null
                        && ((TextView) c).getText().length() > 0) {
                    continue;
                }
                if (root.getWidth() > 0 && c.getWidth() < root.getWidth() * 0.8f) {
                    continue;
                }
                if (c.getHeight() > barH * 1.5f) continue;
                press(bar, state, "栏旁色带", c);
            }

            // Pager 背景压透明；Pager 高度/边距/内边距一律不动
            // （删掉延伸铺底：不再下边距归零、不再补 56dp 内边距、
            // 不再刷页面底色）。原生内边距记一笔，复查时对账没变。
            if (pager != null) {
                if (state.nativePagerPad < 0) {
                    state.nativePagerPad = pager.getPaddingBottom();
                }
                press(bar, state, "Pager", pager);
            }

            // 当前页：只压页内贴底色带，页根背景/下内边距保留原生。
            if (pager instanceof ViewGroup) {
                View page = currentPage((ViewGroup) pager, decor);
                if (page instanceof ViewGroup) {
                    ViewGroup pg = (ViewGroup) page;
                    for (int i = 0; i < pg.getChildCount(); i++) {
                        View c = pg.getChildAt(i);
                        if (c == null || c.getVisibility() == View.GONE) continue;
                        if (c instanceof ViewGroup
                                && ((ViewGroup) c).getChildCount() > 0) continue;
                        if (c instanceof TextView
                                && ((TextView) c).getText() != null
                                && ((TextView) c).getText().length() > 0) continue;
                        if (pg.getWidth() > 0
                                && c.getWidth() < pg.getWidth() * 0.8f) continue;
                        if (c.getHeight() > barH * 1.5f) continue;
                        int[] loc = new int[2];
                        c.getLocationInWindow(loc);
                        int[] dloc = new int[2];
                        decor.getLocationInWindow(dloc);
                        int bottom = loc[1] - dloc[1] + c.getHeight();
                        if (decor.getHeight() - bottom > barH) continue;
                        press(bar, state, "页内贴底色带", c);
                    }
                }
            }

            // 根往上祖先链 + decor 背景压透明：2644 以下露的底色
            // 就在这几层和窗口背景上。只压背景，不拉高度不清内边距。
            Object cur = root.getParent();
            int hops = 0;
            while (cur instanceof ViewGroup && hops++ < 8) {
                ViewGroup a = (ViewGroup) cur;
                press(bar, state, a == decor ? "decor" : "祖先层", a);
                if (a == decor) break;
                cur = a.getParent();
            }
            pressWindowBg(bar, decor, state);
        } catch (Throwable ignored) {}
    }

    /** 压一层底色完全透明并登记层名/原色进日志账（同层只记一次）。 */
    private static void press(View bar, State state, String name, View v) {
        if (v == null) return;
        String key = name + "@" + System.identityHashCode(v);
        boolean known = state.pressed.containsKey(key);
        // 已压透明的层不再逐帧 setBackground(null)：重复写会反复
        // invalidate 整层、玻璃采样跟着重画，就是一直闪的一条根子。
        // 写回拦截已登记，宿主写回由 BgWriteHook 吞；真被写回来了
        // （背景又非空）才重压并记写回次数。
        if (known && v.getBackground() == null) {
            state.repeatedPressSkipped++;
            return;
        }
        String before = bgDesc(v);
        if (known) {
            state.layerWritebacks++;
            state.lastWritebackSource = name + "("
                    + v.getClass().getSimpleName() + ")背景又被写回=" + before;
        }
        boolean ok = UnifiedDock.pressTransparentExternal(bar, v);
        if (!known) {
            state.pressed.put(key, name + "(" + v.getClass().getSimpleName()
                    + " 原背景=" + before + (ok ? " 已压透明" : " 没压掉") + ")");
        }
    }

    /** 窗口背景压透明：先可靠拿到 Activity/Window，再压并拦截写回。 */
    private static void pressWindowBg(View bar, ViewGroup decor, State state) {
        try {
            Window w = resolveWindow(bar, decor, state);
            if (w == null) {
                state.pressed.put("window", "窗口背景(没拿到Window 没压掉 原因="
                        + state.windowReason + ")");
                return;
            }
            if (state.windowPressed && isTransparent(decor.getBackground())) {
                state.repeatedPressSkipped++;
                return;
            }
            if (state.windowPressed) {
                state.windowRepresses++;
                state.lastWritebackSource = "窗口/decor背景又被写回="
                        + bgDesc(decor);
            }
            applyingWindowBg = true;
            try {
                w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            } finally {
                applyingWindowBg = false;
            }
            state.windowPressed = isTransparent(decor.getBackground());
            state.pressed.put("window", "窗口背景(拿到Window 来源="
                    + state.windowSource + " 原背景="
                    + (state.origWindowBgDesc == null ? bgDesc(decor)
                            : state.origWindowBgDesc)
                    + (state.windowPressed ? " 已压透明" : " 压后复查没透明")
                    + ")");
        } catch (Throwable t) {
            state.windowReason = "压窗口背景异常 " + t;
            state.pressed.put("window", "窗口背景(压失败 " + t + ")");
        }
    }

    private static void restoreWindowBg(View bar, State state) {
        try {
            if (!state.windowPressed) return;
            ViewGroup decor = state.decorRef == null ? null : state.decorRef.get();
            Window w = decor == null ? null : resolveWindow(bar, decor, state);
            if (w != null) {
                applyingWindowBg = true;
                try { w.setBackgroundDrawable(state.origWindowBg); }
                finally { applyingWindowBg = false; }
            }
            state.windowPressed = false;
        } catch (Throwable ignored) {}
    }

    /**
     * 可靠拿 Window：旧法只从 decor 的 Context 找 Activity，decor 的
     * Context 不是 Activity（0.2.170 两家日志都栽在这），所以恒拿不到。
     * 新法依次从原生栏、祖先链、decor 的 Context 链找 Activity，
     * 最后用前台 Activity 兜底且必须 decor 同一对象才认，防拿错窗口。
     */
    private static Window resolveWindow(View bar, ViewGroup decor, State state) {
        StringBuilder tried = new StringBuilder();
        View cur = bar;
        for (int hop = 0; cur != null && hop < 12; hop++) {
            Activity a = activityOf(cur.getContext());
            tried.append(hop == 0 ? "原生栏" : "祖先" + hop)
                    .append("Context=")
                    .append(cur.getContext() == null ? "空"
                            : cur.getContext().getClass().getSimpleName())
                    .append(a == null ? "无Activity;" : "有Activity;");
            if (a != null && a.getWindow() != null
                    && a.getWindow().peekDecorView() == decor) {
                state.windowSource = hop == 0 ? "原生栏Context链"
                        : "祖先链第" + hop + "层Context链";
                state.windowReason = "已拿到";
                return a.getWindow();
            }
            Object parent = cur.getParent();
            cur = parent instanceof View ? (View) parent : null;
            if (cur == decor) break;
        }
        Activity da = activityOf(decor.getContext());
        tried.append("decorContext=")
                .append(decor.getContext() == null ? "空"
                        : decor.getContext().getClass().getSimpleName())
                .append(da == null ? "无Activity;" : "有Activity;");
        if (da != null && da.getWindow() != null
                && da.getWindow().peekDecorView() == decor) {
            state.windowSource = "decorContext链";
            state.windowReason = "已拿到";
            return da.getWindow();
        }
        Activity top = Glass.topActivity();
        if (top != null && top.getWindow() != null
                && top.getWindow().peekDecorView() == decor) {
            state.windowSource = "前台Activity且decor同一对象";
            state.windowReason = "已拿到";
            return top.getWindow();
        }
        tried.append("前台Activity=")
                .append(top == null ? "无" : top.getClass().getSimpleName()
                        + "但decor不是同一对象");
        state.windowSource = "没拿到";
        state.windowReason = tried.toString();
        return null;
    }

    private static Activity activityOf(Context ctx) {
        while (ctx instanceof ContextWrapper) {
            if (ctx instanceof Activity) return (Activity) ctx;
            ctx = ((ContextWrapper) ctx).getBaseContext();
        }
        return ctx instanceof Activity ? (Activity) ctx : null;
    }

    private static boolean isTransparent(Drawable d) {
        return d == null || (d instanceof ColorDrawable
                && ((ColorDrawable) d).getColor() == Color.TRANSPARENT);
    }

    private static String callerSource() {
        StackTraceElement[] stack = Thread.currentThread().getStackTrace();
        for (StackTraceElement e : stack) {
            String cn = e.getClassName();
            if (cn.startsWith("com.hoverbar.") || cn.startsWith("java.lang.Thread")
                    || cn.equals("android.view.Window")) continue;
            return cn + "." + e.getMethodName() + ":" + e.getLineNumber();
        }
        return "调用栈没认到来源";
    }

    /** 背景实测描述：纯色报色值，非纯色报类名，空报无。 */
    private static String bgDesc(View v) {
        return bgDesc(v.getBackground());
    }

    private static String bgDesc(Drawable bg) {
        if (bg == null) return "无";
        if (bg instanceof ColorDrawable) {
            return "0x" + Integer.toHexString(((ColorDrawable) bg).getColor());
        }
        return bg.getClass().getSimpleName();
    }

    /** ViewPager 当前页：可见且横向盖住屏幕中心的那一页。 */
    private static View currentPage(ViewGroup pager, ViewGroup decor) {
        int center = decor.getWidth() / 2;
        View best = null;
        for (int i = 0; i < pager.getChildCount(); i++) {
            View c = pager.getChildAt(i);
            if (c == null || c.getVisibility() != View.VISIBLE) continue;
            int[] loc = new int[2];
            c.getLocationInWindow(loc);
            int[] dloc = new int[2];
            decor.getLocationInWindow(dloc);
            int left = loc[0] - dloc[0];
            if (left <= center && left + c.getWidth() >= center) return c;
            if (best == null) best = c;
        }
        return best;
    }

    private static int bottomInDecor(View v, ViewGroup decor) {
        if (v == null) return -1;
        int[] loc = new int[2];
        v.getLocationInWindow(loc);
        int[] dloc = new int[2];
        decor.getLocationInWindow(dloc);
        return loc[1] - dloc[1] + v.getHeight();
    }

    /** 每页实测一行：压了哪几层、高度位置没变、没压净就明说。 */
    private static void logTruth(View bar, ViewGroup decor, int selected, State state) {
        try {
            Object po = bar.getParent();
            if (!(po instanceof ViewGroup)) return;
            ViewGroup root = (ViewGroup) po;
            View pager = null;
            for (int i = 0; i < root.getChildCount(); i++) {
                View c = root.getChildAt(i);
                if (c != null && c != bar
                        && c.getHeight() > decor.getHeight() * 0.25f
                        && c.getWidth() > decor.getWidth() * 0.5f) {
                    pager = c;
                    break;
                }
            }
            int screenH = decor.getHeight();
            int pagerBottom = bottomInDecor(pager, decor);
            int pageBottom = -1;
            String pageBg = "?";
            if (pager instanceof ViewGroup) {
                View page = currentPage((ViewGroup) pager, decor);
                if (page != null) {
                    pageBottom = bottomInDecor(page, decor);
                    pageBg = bgDesc(page);
                }
            }
            int pagerPad = pager == null ? -1 : pager.getPaddingBottom();
            boolean rootClear = root.getBackground() == null;
            boolean pagerClear = pager == null || pager.getBackground() == null;
            boolean decorClear = decor.getBackground() == null;
            boolean heightNative = state.nativePagerPad < 0
                    || pagerPad == state.nativePagerPad;
            boolean barNative = bar.getHeight() > 0
                    && (state.nativeBarH < 0 || bar.getHeight() == state.nativeBarH);
            int nav = UnifiedDock.reapplyTransparentNavExternal(bar);
            boolean navClear = nav == Color.TRANSPARENT;
            String detail = "格=" + selected
                    + " 压透明层=" + state.pressed.values()
                    + " 根背景=" + (rootClear ? "已压透明" : "还在")
                    + " Pager底=" + pagerBottom + "/" + screenH
                    + " 页底=" + pageBottom
                    + " 页根背景=" + pageBg + "(页面自己的不压)"
                    + " Pager下内边距=" + pagerPad + "px"
                    + (heightNative ? "(原生没改)" : "(被改了!原生=" + state.nativePagerPad + ")")
                    + " 原生栏高=" + bar.getHeight() + "px"
                    + (barNative ? "(原生没归零)" : "(被改了!)")
                    + " decor背景=" + (decorClear ? "已压透明" : "还在")
                    + " 窗口背景=" + (state.windowPressed ? "已压透明" : "没压掉")
                    + " 窗口来源=" + state.windowSource
                    + " 窗口原背景=" + state.origWindowBgDesc
                    + " 窗口写回=" + state.windowWritebacks + "次"
                    + " 窗口重压=" + state.windowRepresses + "次"
                    + " 层写回=" + state.layerWritebacks + "次"
                    + " 背景钩子吞写回=" + Math.max(0, BgWriteHook.skipped()
                            - Math.max(0, state.bgHookSkippedStart)) + "次"
                    + " 重复压跳过=" + state.repeatedPressSkipped + "次"
                    + " 最近写回来源=" + state.lastWritebackSource
                    + " 导航栏=" + (navClear ? "透明"
                            : "未透明(0x" + Integer.toHexString(nav) + ")");
            if (rootClear && pagerClear && decorClear && state.windowPressed
                    && navClear && heightNative && barNative) {
                Glass.log("腾讯先锋:底色复查通过(压透明不动高度) " + detail);
            } else {
                Glass.warn("腾讯先锋:底色复查没去净 " + detail);
            }
        } catch (Throwable ignored) {}
    }
}
