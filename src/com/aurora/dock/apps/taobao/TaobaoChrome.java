package com.aurora.dock.apps.taobao;

import android.app.Activity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;

import com.aurora.dock.Glass;
import com.aurora.dock.SelfMask;
import com.aurora.dock.apps.ChromeKit;


import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.WeakHashMap;

import static com.aurora.dock.apps.ChromeKit.*;

/**
 * 淘宝 的页面规则（0.2.0：从 LiquidTabHosts 拆出来的一家一份）。
 *
 * 只跟这一家的页面结构有关：底色留在哪一层、宿主把底栏高度当成什么占位、
 * 哪一页该把内容铺到屏底。玻璃怎么画、dock 长什么样、手势和点击转发都不在这里。
 * 改这家只动这个文件。
 */
public final class TaobaoChrome {

    private TaobaoChrome() {}

    // ------------------------------------------------------------------ ⑤ 淘宝

    private static final WeakHashMap<Activity, Long> TB_LAST = new WeakHashMap<Activity, Long>();
    private static final WeakHashMap<Activity, View> TB_CART = new WeakHashMap<Activity, View>();
    private static final WeakHashMap<Activity, View> TB_FEED = new WeakHashMap<Activity, View>();
    private static final WeakHashMap<Activity, Long> TB_FEED_PROBE = new WeakHashMap<Activity, Long>();
    /** 购物车 Weex 视口的原始内边距（抬结算栏用）。 */
    private static final WeakHashMap<View, int[]> TB_CART_PAD = new WeakHashMap<View, int[]>();
    private static boolean TB_CART_LOGGED = false;
    /** 购物车内边距锁存最大值：Weex 视口高度随内边距回缩时防 want 越算越小、结算栏沉回去。 */
    private static final WeakHashMap<View, Integer> TB_CART_WANT = new WeakHashMap<View, Integer>();
    /** 购物车页被摘掉底色的层（购物车根+祖先），切走还原。 */
    private static final WeakHashMap<Activity, ArrayList<View>> TB_CART_BG =
            new WeakHashMap<Activity, ArrayList<View>>();
    private static boolean TB_COUPON_LOGGED = false;

    /**
     * 淘宝购物车（第 4 格）：`icart_weex_root_view` 里最大的滚动容器本来只占它自己那点高度，
     * 玻璃底下就是它页面根的底色。
     *
     * 照 `taobao/TaobaoPageChrome.kt#extendTaobaoCartFeedUnderGlass`：
     * 把那个滚动容器的高度拉到「购物车根底边 − 它自己的顶边」，再把上面 8 层祖先的裁剪放开，
     * 内容就铺到玻璃下面去了 —— 底栏那一条不再占位置。
     *
     * 只在购物车这一格动，别的页签一个像素不碰（LiquidTab 的 adjustCart 也是 `selectedIndex != 3` 直接返回）。
     */
    public static void apply(Activity act, ViewGroup bar, int origBarH) {
        long now = android.os.SystemClock.uptimeMillis();
        Long last = TB_LAST.get(act);
        if (last != null && now - last < 300L) return;
        TB_LAST.put(act, now);

        // 首页那条「立即领取 / 领券」横条：LiquidTab 的 adjustCoupon。所有页签都可能出现，
        // 所以放在 selectedIndex 判断之前。
        adjustTaobaoCoupon(act, bar, origBarH);

        // 0.1.76（用户第 2 条）：淘宝退回到 0.1.71 —— 那一版就是「选中格 == 购物车」
        // 才动 Weex 视口的内边距。0.1.72 把这道门票去掉之后，别的页签上只要那个
        // Weex 根还在树里就会一直被补 padding，配合下面 0.1.73 那份重复实现，
        // 购物车结算栏被顶了两次。现在恢复门票，并且只由这一处写内边距。
        int sel = taobaoSelectedIndex(bar);
        if (sel != 3) {
            // 切走购物车格：Weex 视口内边距还回去，免得独立购物车页也被顶高。
            // sel 读不到（-1）时不还原，免得误判来回闪。
            if (sel >= 0) restoreCartPadding(act);
            return;
        }

        View decor = act.getWindow() == null ? null : act.getWindow().getDecorView();
        if (!(decor instanceof ViewGroup)) return;

        View cart = TB_CART.get(act);
        if (cart == null || !cart.isAttachedToWindow() || !cart.isShown()) {
            int id;
            try {
                id = act.getResources().getIdentifier("icart_weex_root_view", "id", act.getPackageName());
            } catch (Throwable t) {
                return;
            }
            if (id == 0) return;
            View v = decor.findViewById(id);
            if (!(v instanceof ViewGroup)) return;
            cart = v;
            TB_CART.put(act, cart);
        }
        int cartW = cart.getWidth();
        int cartH = cart.getHeight();
        if (cartW <= 0 || cartH <= 0) return;

        // 0.1.71（用户第 6 条后半）：把购物车底部那条「结算」抬到 Dock 上方。
        //
        // 照 LiquidTab `TaobaoPageChrome.adjustCart`：购物车是整屏的 Weex 场景，
        // 结算栏钉在 Weex 视口底边 —— 平移 Android 子 View 对它无效（它自己画）。
        // 唯一有效的做法是给 Weex 视口本身留出「玻璃 + 安全间距」那么高的下内边距，
        // Weex 就会把原生结算栏摆在玻璃正上方。原值记下来，切走那一格就还回去。
        try {
            float d0 = act.getResources().getDisplayMetrics().density;
            // 结算栏要停在 Dock 上沿上方，不是原生栏上沿：Dock 64dp 与原生栏同中心，
            // 上沿比原生栏高一截，按原生栏算结算栏仍被 Dock 压住一截。
            int dockTop0 = dockTop(bar, origBarH, d0);
            if (dockTop0 > 0) {
                int[] cl = new int[2];
                cart.getLocationInWindow(cl);
                int cartBottom0 = cl[1] + cartH;
                int[] base = TB_CART_PAD.get(cart);
                if (base == null) {
                    base = new int[]{cart.getPaddingLeft(), cart.getPaddingTop(),
                            cart.getPaddingRight(), cart.getPaddingBottom()};
                    TB_CART_PAD.put(cart, base);
                }
                int want = cartBottom0 - (dockTop0 - (int) (4f * d0));
                int max = (int) (cartH * 0.45f);
                if (want < base[3]) want = base[3];
                if (want > max) want = max;
                // 锁存最大值：内边距写进去后 Weex 视口可能回缩，cartBottom 上移，
                // 下一轮 want 就变小、内边距被改小，结算栏又沉回 Dock 里来回摆。
                // 同一购物车根只增不减，切走购物车格时清锁存。
                Integer latched = TB_CART_WANT.get(cart);
                if (latched != null && latched > want) want = latched;
                TB_CART_WANT.put(cart, want);
                if (cart.getPaddingBottom() != want) {
                    cart.setPadding(base[0], base[1], base[2], want);
                    cart.requestLayout();
                    if (!TB_CART_LOGGED) {
                        TB_CART_LOGGED = true;
                        Glass.log("Dock:淘宝购物车结算栏已抬到玻璃上方（Weex 内边距 " + want
                                + "px，Dock 上沿 " + dockTop0 + "）");
                    }
                }
                if (cart instanceof ViewGroup) {
                    ViewGroup cg = (ViewGroup) cart;
                    if (cg.getClipToPadding()) cg.setClipToPadding(false);
                }
                // Dock 后面那条白带：结算栏抬走后，购物车根/祖先的白底露在 Dock 后面。
                // 只摘这几层的背景（子 View 照常画，结算栏自己的白底在 Weex 内部不受影响），
                // 经 SelfMask 登记逐帧守住，宿主刷回来也压得住；切走购物车格还原。
                ArrayList<View> cleared = TB_CART_BG.get(act);
                if (cleared == null) {
                    cleared = new ArrayList<View>();
                    TB_CART_BG.put(act, cleared);
                }
                View layer = cart;
                for (int depth = 0; depth < 4 && layer != null; depth++) {
                    if (layer.getWidth() >= cartW * 0.9f) {
                        if (!cleared.contains(layer)) cleared.add(layer);
                        SelfMask.clearBackground(layer);
                    }
                    ViewParent parent = layer.getParent();
                    if (!(parent instanceof ViewGroup) || parent == decor) break;
                    layer = (View) parent;
                }
            }
        } catch (Throwable ignored) {
        }

        View feed = TB_FEED.get(act);
        if (feed == null || !feed.isAttachedToWindow() || !feed.isShown()) {
            Long probe = TB_FEED_PROBE.get(act);
            if (probe != null && now - probe < 500L) return;
            TB_FEED_PROBE.put(act, now);
            feed = biggestScroller((ViewGroup) cart, cartW);
            if (feed == null || feed.getHeight() < cartH * 0.3f) return;
            TB_FEED.put(act, feed);
        }

        int[] cartLoc = new int[2];
        int[] feedLoc = new int[2];
        cart.getLocationInWindow(cartLoc);
        feed.getLocationInWindow(feedLoc);
        int desired = (cartLoc[1] + cartH) - feedLoc[1];
        if (desired <= feed.getHeight()) return;
        try {
            ViewGroup.LayoutParams lp = feed.getLayoutParams();
            if (lp != null && lp.height != desired) {
                lp.height = desired;
                feed.setLayoutParams(lp);
            }
        } catch (Throwable ignored) {
        }
        // 上面 8 层祖先放开裁剪，多出来的那一段才画得出来。
        ViewParent up = feed.getParent();
        int hops = 0;
        while (up instanceof ViewGroup && hops++ < 8) {
            ViewGroup g = (ViewGroup) up;
            try {
                if (g.getClipChildren()) g.setClipChildren(false);
                if (g.getClipToPadding()) g.setClipToPadding(false);
            } catch (Throwable ignored) {
            }
            up = g.getParent();
        }
    }

    /** Dock 上沿（窗口坐标）：Dock 64dp 高、与原生底栏同中心（IsoOverlay 同公式）。 */
    private static int dockTop(ViewGroup bar, int origBarH, float d) {
        int[] loc = new int[2];
        bar.getLocationInWindow(loc);
        int barH = origBarH > 0 ? origBarH : bar.getHeight();
        if (loc[1] <= 0 || barH <= 0) return -1;
        // 原生底栏可能已被压成 0 高（让位）：此时 loc 是底栏底边不是上沿，
        // 直接套公式会把 Dock 上沿算低半个栏高，结算栏抬不够、仍被 Dock 压住下半截。
        // 先按「底边 − 原栏高」还原原生栏上沿，再算 Dock 上沿。
        int barTop = loc[1] + bar.getHeight() - barH;
        return barTop + (barH - (int) (64f * d)) / 2;
    }

    /**
     * 淘宝当前选中格。不能用 ChromeKit.selectedIndex：它只收集 isSelected 的 View 再排序，
     * 只有一个选中格时恒返回 0，购物车分支（==3）永远进不去，结算栏从未被抬过。
     * 这里先按选中格文字认（购物车），读不到再按选中 View 中心在底栏宽度里的位置算格号。
     */
    private static int taobaoSelectedIndex(ViewGroup bar) {
        try {
            String label = selectedLabelText(bar);
            if (label != null) {
                String[] names = {"首页", "视频", "消息", "购物车", "我的淘宝"};
                for (int i = 0; i < names.length; i++) {
                    if (label.contains(names[i])) return i;
                }
            }
            ArrayList<View> hits = new ArrayList<View>();
            collectSelected(bar, hits, 0);
            if (hits.isEmpty() || bar.getWidth() <= 0) return -1;
            int[] barLoc = new int[2];
            bar.getLocationInWindow(barLoc);
            int[] centers = new int[hits.size()];
            for (int i = 0; i < hits.size(); i++) {
                int[] loc = new int[2];
                hits.get(i).getLocationInWindow(loc);
                centers[i] = loc[0] + hits.get(i).getWidth() / 2;
            }
            java.util.Arrays.sort(centers);
            int center = centers[centers.length / 2];
            int idx = (center - barLoc[0]) * 5 / bar.getWidth();
            if (idx < 0) idx = 0;
            if (idx > 4) idx = 4;
            return idx;
        } catch (Throwable ignored) {
            return -1;
        }
    }

    private static void restoreCartPadding(Activity act) {
        try {
            View cart = TB_CART.get(act);
            if (cart == null) return;
            int[] base = TB_CART_PAD.get(cart);
            if (base != null && cart.getPaddingBottom() != base[3]) {
                cart.setPadding(base[0], base[1], base[2], base[3]);
                cart.requestLayout();
            }
            TB_CART_WANT.remove(cart);
            ArrayList<View> cleared = TB_CART_BG.remove(act);
            if (cleared != null) {
                for (View layer : cleared) SelfMask.restoreBackground(layer);
            }
        } catch (Throwable ignored) {
        }
    }

    private static View biggestScroller(ViewGroup root, int rootW) {
        View best = null;
        int bestH = 0;
        ArrayList<View> stack = new ArrayList<View>();
        stack.add(root);
        int visited = 0;
        while (!stack.isEmpty() && visited++ < 800) {
            View v = stack.remove(stack.size() - 1);
            if (v == null || v == root || !v.isShown()) continue;
            String cls = v.getClass().getName().toLowerCase(java.util.Locale.US);
            boolean scrollable = cls.contains("scroll") || cls.contains("recycler");
            if (scrollable && v.getWidth() >= rootW * 0.85f && v.getHeight() > bestH) {
                best = v;
                bestH = v.getHeight();
            }
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) stack.add(g.getChildAt(i));
            }
        }
        return best;
    }

    // 淘宝首页那条领券横条：{原 translationY}（LiquidTab 的 taobaoCouponBaseTranslations）。
    private static final WeakHashMap<View, Float> TB_COUPON_BASE = new WeakHashMap<View, Float>();
    private static final WeakHashMap<Activity, WeakReference<View>> TB_COUPON =
            new WeakHashMap<Activity, WeakReference<View>>();
    private static final WeakHashMap<Activity, Long> TB_COUPON_PROBE = new WeakHashMap<Activity, Long>();

    /**
     * 淘宝首页底部那条领券横条（LiquidTab `TaobaoPageChrome.adjustCoupon`）。
     *
     * 那条横条的原生位置正好压在底栏上，玻璃出来以后它要么被盖住、要么把玻璃顶上去。
     * LiquidTab 的做法是**只挪它**（translationY），底边停在玻璃上沿往上 4dp，并且
     * 放开上面 6 层祖先的裁剪 —— 布局结构一个像素不动，所以来回切页不会跳。
     *
     * 认法：优先稳定 id `homepage_pop_view`（淘宝把它当整块运营模块的容器）；
     * 认不到就按几何兜底：整宽（≥92%）、高 28~100dp、底边贴着原生底栏顶边的那一层。
     */
    private static void adjustTaobaoCoupon(Activity act, ViewGroup bar, int origBarH) {
        if (!bar.isAttachedToWindow()) return;
        long now = android.os.SystemClock.uptimeMillis();

        View decor = act.getWindow() == null ? null : act.getWindow().getDecorView();
        if (!(decor instanceof ViewGroup)) return;
        ViewGroup root = (ViewGroup) decor;

        View strip = null;
        WeakReference<View> ref = TB_COUPON.get(act);
        if (ref != null) {
            View v = ref.get();
            if (v != null && v.isAttachedToWindow() && v.isShown()) strip = v;
        }
        if (strip == null) {
            int id = 0;
            try {
                id = act.getResources().getIdentifier("homepage_pop_view", "id", act.getPackageName());
            } catch (Throwable ignored) {
            }
            if (id != 0) {
                View v = root.findViewById(id);
                if (v != null && v.isAttachedToWindow() && v.isShown()) {
                    strip = v;
                    TB_COUPON.put(act, new WeakReference<View>(v));
                }
            }
        }
        if (strip == null) {
            Long probe = TB_COUPON_PROBE.get(act);
            if (probe != null && now - probe < 500L) return;
            TB_COUPON_PROBE.put(act, now);
            strip = findTaobaoCouponByGeometry(root, bar, origBarH);
            if (strip == null) return;
            TB_COUPON.put(act, new WeakReference<View>(strip));
        }
        if (strip == null || !strip.isAttachedToWindow()) return;

        float d = act.getResources().getDisplayMetrics().density;
        // 长条根因：领券横条旧目标是「原生栏上沿 −4dp」，而 Dock 64dp 与原生栏同中心、
        // 上沿更高，横条整条沉在 Dock 后面，只在 Dock 上边缘露一条边、两端探出。
        // 目标改 Dock 上沿 −4dp，横条完整露在 Dock 上方、可点击。
        int dockTop = dockTop(bar, origBarH, d);
        if (dockTop <= 0) return;
        int desiredBottom = dockTop - (int) (4f * d);

        Float base = TB_COUPON_BASE.get(strip);
        if (base == null) {
            base = strip.getTranslationY();
            TB_COUPON_BASE.put(strip, base);
        }
        int[] loc = new int[2];
        strip.getLocationInWindow(loc);
        float applied = strip.getTranslationY() - base;
        int originalBottom = (int) (loc[1] + strip.getHeight() - applied);
        float wanted = base + (desiredBottom - originalBottom);
        if (Math.abs(strip.getTranslationY() - wanted) > 0.5f) {
            strip.setTranslationY(wanted);
            if (!TB_COUPON_LOGGED) {
                TB_COUPON_LOGGED = true;
                Glass.log("Dock:淘宝领券横条已抬到 Dock 上方（高 " + strip.getHeight()
                        + "px，Dock 上沿 " + dockTop + "，目标底边 " + desiredBottom + "）");
            }
        }
        // 位移以后要能画到底栏那一条里，上面 6 层祖先放开裁剪。
        ViewParent up = strip.getParent();
        int hops = 0;
        while (up instanceof ViewGroup && hops++ < 6) {
            ViewGroup g = (ViewGroup) up;
            try {
                if (g.getClipChildren()) g.setClipChildren(false);
                if (g.getClipToPadding()) g.setClipToPadding(false);
            } catch (Throwable ignored) {
            }
            up = g.getParent();
        }
    }

    private static View findTaobaoCouponByGeometry(ViewGroup root, ViewGroup bar, int origBarH) {
        float d = root.getResources().getDisplayMetrics().density;
        int[] barLoc = new int[2];
        bar.getLocationInWindow(barLoc);
        // 原生底栏可能已被压成 0 高：barLoc 是底边不是上沿。按原栏高还原上沿，
        // 否则横条底边（贴原生栏上沿）离这个假上沿差一整个栏高，几何兜底永远认不到。
        int barH = origBarH > 0 ? origBarH : bar.getHeight();
        int barTop = barLoc[1] + bar.getHeight() - barH;
        int minH = (int) (28f * d);
        int maxH = (int) (100f * d);
        View best = null;
        int bestScore = Integer.MAX_VALUE;
        ArrayList<View> stack = new ArrayList<View>();
        stack.add(root);
        int visited = 0;
        while (!stack.isEmpty() && visited++ < 1500) {
            View v = stack.remove(stack.size() - 1);
            if (v == null || v == root || v == bar) continue;
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) stack.add(g.getChildAt(i));
            }
            if (!v.isShown()) continue;
            if (v.getWidth() < root.getWidth() * 0.92f) continue;
            if (v.getHeight() < minH || v.getHeight() > maxH) continue;
            int[] loc = new int[2];
            v.getLocationInWindow(loc);
            int top = loc[1];
            int bottom = top + v.getHeight();
            if (top >= barTop) continue;
            if (bottom < barTop - (int) (8f * d) || bottom > barTop + (int) (14f * d)) continue;
            int score = Math.abs(bottom - barTop) + (v instanceof ViewGroup ? 0 : 20);
            if (score < bestScore) {
                bestScore = score;
                best = v;
            }
        }
        return best;
    }

}
