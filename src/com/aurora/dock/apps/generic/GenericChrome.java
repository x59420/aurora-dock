package com.aurora.dock.apps.generic;

import android.app.Activity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.FrameLayout;
import android.widget.TextView;

import com.aurora.dock.Glass;
import com.aurora.dock.SelfMask;
import com.aurora.dock.apps.ChromeKit;

import com.aurora.dock.apps.aliyun.AliyunAdapter;
import com.aurora.dock.apps.douyin.DouyinAdapter;
import com.aurora.dock.apps.fanqie.FanqieAdapter;
import com.aurora.dock.apps.momo.MomoAdapter;
import com.aurora.dock.apps.pdd.PddAdapter;
import com.aurora.dock.apps.taobao.TaobaoAdapter;
import com.aurora.dock.apps.telecom.TelecomAdapter;
import com.aurora.dock.apps.tieba.TiebaAdapter;
import com.aurora.dock.apps.unicom.UnicomAdapter;
import com.aurora.dock.apps.xhs.XhsAdapter;
import com.aurora.dock.apps.xianyu.XianyuAdapter;
import com.aurora.dock.apps.youtube.YoutubeAdapter;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.WeakHashMap;

import static com.aurora.dock.apps.ChromeKit.*;

/**
 * 小红书 / 贴吧 / 阿里云盘 / 联通 / 电信 / 陌陌 这类通用宿主 的页面规则（0.2.0：从 LiquidTabHosts 拆出来的一家一份）。
 *
 * 只跟这一家的页面结构有关：底色留在哪一层、宿主把底栏高度当成什么占位、
 * 哪一页该把内容铺到屏底。玻璃怎么画、dock 长什么样、手势和点击转发都不在这里。
 * 改这家只动这个文件。
 */
public final class GenericChrome {

    private GenericChrome() {}

    // ------------------------------------------- ⑦ 小红书 / 贴吧 / 阿里云盘 / 电信 / 联通

    /**
     * 这一批的移植来源（0.1.75）：
     *
     * <pre>
     *   小红书   —— xhs/XhsAdapter.kt#prepareContentForInstall
     *               把 android.R.id.content 的**导航栏 inset 归零**，宿主自己的内容
     *               就会铺到导航栏下面（页面结构一个 View 都不用动）。
     *   百度贴吧 —— tieba/TiebaNativeChrome.kt#removeTiebaNativeTabInset
     *               沿底栏的祖先链把「比屏底短一截」的容器拉满（paddingBottom=0 /
     *               bottomMargin=0 / height=MATCH_PARENT），并且**只在几何签名变化时做一次**。
     *   阿里云盘 / 中国电信 / 中国联通
     *               LiquidTab 没有这三家，但它们和贴吧是同一种结构（底栏在竖排容器里、
     *               窗口链短一截），走上面同一条通用路径。
     * </pre>
     *
     * 为什么前面十几版一直"搬不干净"：这一层以前只有拼多多 / 闲鱼 / YouTube / 抖音 /
     * 淘宝 / 番茄六家，用户点名的九家里有五家根本没进这里 —— 它们走的是旧的几何清扫，
     * 所以别人那边去掉了、我们这边去不掉。
     */
    private static final class GenericState {
        long sig = Long.MIN_VALUE;
        boolean insetsHooked;
        int passes;
        long lastLogAt;
    }

    private static final WeakHashMap<Activity, GenericState> GENERIC =
            new WeakHashMap<Activity, GenericState>();

    /**
     * 走「通用移植路径」的三家：阿里云盘 / 中国电信 / 中国联通（同构）。
     *
     * 0.1.76（用户第 1、4 条）：小红书 / 百度贴吧退出这一层 —— 用户要求这两家回到
     * 0.1.70 的行为。0.1.75 把它们加进来之后，inset 归零 + 窗口链拉伸把 Dock 一路
     * 拽到了手势条上，正是那一版之后才有的毛病。
     */
    private static boolean isGenericHost(String pkg) {
        return com.aurora.dock.apps.aliyun.AliyunAssets.PKG.equals(pkg)
                || com.aurora.dock.apps.telecom.TelecomAssets.PKG.equals(pkg)
                || com.aurora.dock.apps.unicom.UnicomAssets.PKG.equals(pkg);
    }

    public static void apply(Activity act, ViewGroup bar) {
        if (act == null || bar == null) return;
        GenericState st = GENERIC.get(act);
        if (st == null) {
            st = new GenericState();
            GENERIC.put(act, st);
        }
        // inset 归零是照小红书那份实现搬的，只在有参照的两家开：
        // 换监听器会顶掉宿主自己的 OnApplyWindowInsetsListener，没有参照的三家不能盲上。
        String pkg = "";
        try {
            pkg = act.getPackageName();
        } catch (Throwable ignored) {
        }
        // 0.1.76：小红书 / 贴吧已退出这一层，这里只剩三家同构的宿主走窗口链拉伸。
        stretchChain(act, bar, st);
        // 0.2.1（用户第 2 条：阿里云盘「底色还是没有去除，再找找别的方法」）：
        //
        // 它的窗口比屏幕短一截（日志里底栏底 2687 / 屏 2772，差 85px），那一截里
        // 宿主**一个像素都不画** —— 摘背景摘不到、拉内容也拉不到，试过的招都在这一带失效。
        // 唯一还没试过的是「让它自己不要留这条占位」：把 content 的导航栏下内边距归零，
        // 宿主自己的布局就会铺到物理屏底。只对显式开关的那一家生效（{@code zeroNavInset}），
        // 其它宿主一个字节都不动。
        try {
            if (com.aurora.dock.apps.HostRegistry.of(pkg).zeroNavInset()) zeroNavInsets(act, st);
        } catch (Throwable ignored) {
        }
    }

    /**
     * 把 content 的「导航栏」下内边距归零（小红书那条）。
     *
     * 宿主算内容高度时会减掉导航栏那一条，于是屏幕最下面永远留着一条谁也画不到的带 ——
     * 玻璃透过去就是那条死色。归零之后宿主自己会把内容铺下去，不改任何页面 View。
     *
     * 只动 navigationBars 这一种 inset：状态栏 / 刘海 / 输入法一个字节都不碰
     * （LiquidTab 的注释专门强调过这一点）。
     */
    private static void zeroNavInsets(Activity act, GenericState st) {
        if (st.insetsHooked) return;
        View content = null;
        try {
            content = act.findViewById(android.R.id.content);
        } catch (Throwable ignored) {
        }
        if (content == null) return;
        try {
            content.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
                @Override
                public android.view.WindowInsets onApplyWindowInsets(View v,
                                                                     android.view.WindowInsets insets) {
                    try {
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
                    }
                    return insets;
                }
            });
            content.requestApplyInsets();
            st.insetsHooked = true;
        } catch (Throwable ignored) {
        }
    }

    /**
     * 沿底栏的祖先链把窗口拉到屏底（贴吧那条）。
     *
     * 关键在「只在几何签名变化时做一次」—— LiquidTab 的注释写得很清楚：
     * 宿主滚动 / 切主题时会重新写一遍底栏布局，如果我们每帧都在改 margin/height，
     * 就等于一直喂它重排，玻璃会上下跳、页面会闪。这里同一个尺寸只做一次结构改动。
     */
    private static void stretchChain(Activity act, ViewGroup bar, GenericState st) {
        View rootView = bar.getRootView();
        if (!(rootView instanceof ViewGroup)) return;
        ViewGroup root = (ViewGroup) rootView;
        int rw = root.getWidth();
        int rh = root.getHeight();
        if (rw <= 0 || rh <= 0) return;
        int[] loc = new int[2];
        bar.getLocationInWindow(loc);
        long sig = (((long) rw * 31L + rh) * 31L + bar.getWidth()) * 31L
                + bar.getHeight() * 7L + loc[1];
        if (sig == st.sig) return;
        st.sig = sig;
        st.passes++;
        boolean dirty = false;
        // ① 祖先链：比屏底短一截又高过整屏大半的，就是「留了导航栏占位」的那几层。
        ViewParent p = bar.getParent();
        int hops = 0;
        while (p instanceof ViewGroup && p != root && hops++ < 6) {
            ViewGroup a = (ViewGroup) p;
            int hgt = a.getHeight();
            if (hgt > rh * 0.35f && hgt < rh - 20) {
                try {
                    if (a.getPaddingBottom() > 40) {
                        a.setPadding(a.getPaddingLeft(), a.getPaddingTop(), a.getPaddingRight(), 0);
                        dirty = true;
                    }
                    ViewGroup.LayoutParams lp = a.getLayoutParams();
                    if (lp != null) {
                        boolean change = false;
                        if (lp instanceof ViewGroup.MarginLayoutParams) {
                            ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) lp;
                            if (mlp.bottomMargin != 0) {
                                mlp.bottomMargin = 0;
                                change = true;
                            }
                        }
                        if (lp.height != ViewGroup.LayoutParams.MATCH_PARENT) {
                            lp.height = ViewGroup.LayoutParams.MATCH_PARENT;
                            change = true;
                        }
                        if (change) {
                            a.setLayoutParams(lp);
                            dirty = true;
                        }
                    }
                } catch (Throwable ignored) {
                }
            }
            p = a.getParent();
        }
        if (root.getPaddingBottom() > 40) {
            root.setPadding(root.getPaddingLeft(), root.getPaddingTop(),
                    root.getPaddingRight(), 0);
            dirty = true;
        }
        // ② 底栏上面那个内容容器：高度补到屏底。
        //    只动它（它下面没有兄弟），所以顶部的搜索框 / 标题栏不会被挤走 ——
        //    上一版阿里云盘日志里那句「铺底会把顶部控件挤走，已还原高度」就是全树乱拉长造成的。
        View scope = prevSibling(bar);
        if (scope != null && scope.getLayoutParams() != null) {
            try {
                int[] sl = new int[2];
                scope.getLocationInWindow(sl);
                int bottom = sl[1] + scope.getHeight();
                if (bottom > 0 && bottom < rh - 8) {
                    ViewGroup.LayoutParams lp = scope.getLayoutParams();
                    int want = rh - Math.max(0, sl[1]);
                    int cur = lp.height;
                    boolean growable = cur == ViewGroup.LayoutParams.MATCH_PARENT
                            || cur == ViewGroup.LayoutParams.WRAP_CONTENT
                            || cur == 0
                            || (cur > 0 && cur < want);
                    if (growable && want > 0) {
                        lp.height = Math.max(cur, want);
                        scope.setLayoutParams(lp);
                        dirty = true;
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        if (dirty && System.currentTimeMillis() - st.lastLogAt > 3000L) {
            st.lastLogAt = System.currentTimeMillis();
            Glass.log("Dock:窗口链拉到屏底（第 " + st.passes + " 次，"
                    + act.getPackageName() + "）");
        }
    }

    /** 底栏上面那个兄弟（内容那一支）。 */
    private static View prevSibling(View v) {
        try {
            ViewParent p = v == null ? null : v.getParent();
            if (!(p instanceof ViewGroup)) return null;
            ViewGroup g = (ViewGroup) p;
            int idx = g.indexOfChild(v);
            for (int i = idx - 1; i >= 0; i--) {
                View c = g.getChildAt(i);
                if (c != null && c.getVisibility() != View.GONE && c.getWidth() > 0) return c;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    /** 这一格里的文字（优先 TextView，其次 contentDescription）。 */    private static String textOf(View v) {
        if (v == null) return null;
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
                    String t = textOf(g.getChildAt(i));
                    if (t != null && t.length() > 0) return t;
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static void collectSelected(View v, ArrayList<View> out, int depth) {
        if (v == null || depth > 4) return;
        if (v.isSelected() && v.getWidth() > 0) out.add(v);
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) collectSelected(g.getChildAt(i), out, depth + 1);
        }
    }

    private static View findByIdName(ViewGroup parent, String idName, int depth) {
        if (parent == null || depth > 12) return null;
        for (int i = 0; i < parent.getChildCount(); i++) {
            View c = parent.getChildAt(i);
            if (c == null) continue;
            if (nameOf(c).equals(idName)) return c;
            if (c instanceof ViewGroup) {
                View hit = findByIdName((ViewGroup) c, idName, depth + 1);
                if (hit != null) return hit;
            }
        }
        return null;
    }

    private static View findByName(ViewGroup parent, String name, int depth) {
        if (parent == null || depth > 12) return null;
        for (int i = 0; i < parent.getChildCount(); i++) {
            View c = parent.getChildAt(i);
            if (c == null) continue;
            if (nameOf(c).equals(name)) return c;
            if (c instanceof ViewGroup) {
                View hit = findByName((ViewGroup) c, name, depth + 1);
                if (hit != null) return hit;
            }
        }
        return null;
    }

    private static View findByNameInAncestors(View start, String name) {
        View cur = start;
        int guard = 0;
        while (cur != null && guard++ < 24) {
            if (nameOf(cur).equals(name)) return cur;
            ViewParent p = cur.getParent();
            cur = p instanceof View ? (View) p : null;
        }
        return null;
    }

    private static ArrayList<View> ancestorsOf(View start, View stopAt) {
        ArrayList<View> out = new ArrayList<View>();
        View cur = start;
        int guard = 0;
        while (cur != null && guard++ < 24) {
            out.add(cur);
            if (cur == stopAt) break;
            ViewParent p = cur.getParent();
            cur = p instanceof View ? (View) p : null;
        }
        return out;
    }

    /** 资源名（没有 id 或取不到就返回空串）。 */
    private static String nameOf(View v) {
        try {
            if (v == null || v.getId() == View.NO_ID) return "";
            return v.getResources().getResourceEntryName(v.getId());
        } catch (Throwable t) {
            return "";
        }
    }
}
