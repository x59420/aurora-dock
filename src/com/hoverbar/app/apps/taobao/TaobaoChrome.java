package com.hoverbar.app.apps.taobao;

import android.app.Activity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;

import com.hoverbar.app.Glass;

import java.util.ArrayList;
import java.util.WeakHashMap;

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
    private static boolean TB_CART_LOGGED = false;
    private static boolean TB_FAST_IN = false;
    private static long TB_DIAG_LAST = 0L;
    /** decor 布局监听已挂（同帧守卫：新出现的购物车根在这一帧绘制前就铺好底）。 */
    private static final WeakHashMap<Activity, Boolean> TB_LAYOUT_HOOKED =
            new WeakHashMap<Activity, Boolean>();
    private static boolean TB_IN_APPLY = false;
    private static String TB_DIAG_CART = "未认到";
    private static long TB_CART_PROBE_LAST = 0L;
    // 购物车铺底记账：只记宿主原值，切走完整还原。不锁存期望高、不守卫改高。
    /** feed 原始 lp.height / 下内边距。 */
    private static final WeakHashMap<View, int[]> TB_FEED_ORIG = new WeakHashMap<View, int[]>();

    /**
     * 淘宝购物车（第 4 格）只做一件事：内容铺到底（用户 2026-12-21 定）。
     * 商品列表延伸到屏幕底从 Dock 后面过，玻璃采样真实内容。
     * 不缩购物车根、不补边距、不锚定——窗口砍半、压结算栏、白带
     * 都是旧机制互相打架造出来的，整套已删。切走购物车完整还原。
     */
    public static void apply(Activity act, ViewGroup bar, int origBarH) {
        hookLayout(act, bar, origBarH);
        applyInternal(act, bar, origBarH, false);
    }

    /**
     * 同帧守卫：轮询（maintain tick + 本类 200ms 节流）认到购物车根时，
     * 它已经按原生位置画出来了，下一拍才铺底 = 用户看到跳一下。
     * decor 布局回调在绘制前触发：新 View 一进树、这一帧布局完就立刻写好
     * 内边距/高度，画出来就是铺好底的样子（同拼多多/番茄法）。
     */
    private static void hookLayout(final Activity act, final ViewGroup bar, final int origBarH) {
        if (TB_LAYOUT_HOOKED.containsKey(act)) return;
        try {
            View decor = act.getWindow() == null ? null : act.getWindow().getDecorView();
            if (decor == null) return;
            TB_LAYOUT_HOOKED.put(act, Boolean.TRUE);
            decor.getViewTreeObserver().addOnGlobalLayoutListener(
                    new android.view.ViewTreeObserver.OnGlobalLayoutListener() {
                        @Override public void onGlobalLayout() {
                            applyInternal(act, bar, origBarH, true);
                        }
                    });
            // 绘制前快道：新购物车根出现的那一帧，布局回调可能被 80ms 节流挡掉，
            // 先按原样画一帧、下一拍才铺底 = 跳动一下。pre-draw 在绘制前认根并
            // 铺好底，画出来就是铺底位。
            decor.getViewTreeObserver().addOnPreDrawListener(
                    new android.view.ViewTreeObserver.OnPreDrawListener() {
                        @Override public boolean onPreDraw() {
                            fastPaveBeforeDraw(act, bar, origBarH);
                            return true;
                        }
                    });
        } catch (Throwable ignored) {
        }
    }

    /** 绘制前快道：只做便宜的认根/铺底，全量扫描仍走节流的 applyInternal。 */
    private static void fastPaveBeforeDraw(Activity act, ViewGroup bar, int origBarH) {
        if (TB_FAST_IN || TB_IN_APPLY) return;
        TB_FAST_IN = true;
        try {
            View decor = act.getWindow() == null ? null : act.getWindow().getDecorView();
            // 购物车首次出现：根还没认到时绘制前探 id（32ms 节流），认到立刻
            // 绕节流全量 apply 铺底，出现即铺好底，不先沉底再跳。
            View cartKnown = TB_CART.get(act);
            if ((cartKnown == null || !cartKnown.isAttachedToWindow())
                    && decor instanceof ViewGroup) {
                long nowMs = android.os.SystemClock.uptimeMillis();
                if (nowMs - TB_CART_PROBE_LAST >= 32L) {
                    TB_CART_PROBE_LAST = nowMs;
                    int cid = 0;
                    try {
                        cid = act.getResources().getIdentifier(
                                "icart_weex_root_view", "id", act.getPackageName());
                    } catch (Throwable ignored) {
                    }
                    View cv = cid == 0 ? null : decor.findViewById(cid);
                    if (cv instanceof ViewGroup && cv.isAttachedToWindow()
                            && cv.getHeight() > 0) {
                        TB_CART.put(act, cv);
                        TB_LAST.remove(act);
                        applyInternal(act, bar, origBarH, true);
                    }
                }
            }
        } catch (Throwable ignored) {
        } finally {
            TB_FAST_IN = false;
        }
    }

    private static void applyInternal(Activity act, ViewGroup bar, int origBarH, boolean fromLayout) {
        if (TB_IN_APPLY) return;
        long now = android.os.SystemClock.uptimeMillis();
        // 布局回调是成串来的（我们写 padding/height 又触发下一串）：不节流就会
        // 每串重算 want/orig，与宿主动画逐帧打架 = 用户看到的跳动。80ms 内只跑一趟，
        // 新购物车根出现最多晚 80ms 铺好，肉眼无升起过程。
        Long last = TB_LAST.get(act);
        if (last != null && now - last < (fromLayout ? 80L : 200L)) return;
        TB_LAST.put(act, now);
        TB_IN_APPLY = true;
        try {
            applyBody(act, bar, origBarH, now);
        } finally {
            TB_IN_APPLY = false;
        }
    }

    private static void applyBody(Activity act, ViewGroup bar, int origBarH, long now) {

        View decor = act.getWindow() == null ? null : act.getWindow().getDecorView();
        if (!(decor instanceof ViewGroup)) return;

        // 购物车只认根在不在：icart 根只在购物车页挂窗口（pager 邻页预加载
        // 也挂着，铺底预置好，切过去就已铺到底）。
        // 根不在了就完整还原，不留改动给别的页签。
        View cart = TB_CART.get(act);
        if (cart == null || !cart.isAttachedToWindow()) {
            int id = 0;
            try {
                id = act.getResources().getIdentifier("icart_weex_root_view", "id", act.getPackageName());
            } catch (Throwable ignored) {
            }
            View v = id == 0 ? null : decor.findViewById(id);
            if (v instanceof ViewGroup && v.isAttachedToWindow()) {
                cart = v;
                TB_CART.put(act, cart);
            } else {
                TB_DIAG_CART = "根未挂窗口 id=" + id + " 找到=" + (v != null);
                restoreCart(act, "根未挂窗口");
                diag(act, bar, origBarH);
                return;
            }
        }
        try {
            paveCart(act, bar, origBarH, cart, decor, now);
        } catch (Throwable t) {
            TB_DIAG_CART = "异常 " + t;
        }
        diag(act, bar, origBarH);
    }

    /**
     * 购物车铺底：商品列表（最大滚动容器）高度延伸到 decor 底边，内容从
     * Dock 后面过；列表下内边距补 Dock 那截，滚到底末项停 Dock 上方。
     * 根高度一个像素不改，页面不缩。
     * 误伤面：只动认到的列表，领券横条/页脚/悬浮按钮/输入框不碰，
     * 祖先只放开裁剪不改尺寸。
     */
    private static void paveCart(Activity act, ViewGroup bar, int origBarH,
                                 View cart, View decor, long now) {
        float d = act.getResources().getDisplayMetrics().density;
        int dockTop = dockTop(act, bar, origBarH, d);
        int cartW = cart.getWidth() > 0 ? cart.getWidth() : decor.getWidth();
        int[] cartLoc = new int[2];
        cart.getLocationInWindow(cartLoc);
        StringBuilder diag = new StringBuilder();
        diag.append("根顶=").append(cartLoc[1])
                .append(" 根底=").append(cartLoc[1] + cart.getHeight())
                .append(" decor底=").append(decor.getHeight())
                .append(" dockTop=").append(dockTop);

        // 内容铺到底：列表延伸到 decor 底边。
        View feed = TB_FEED.get(act);
        if (feed == null || !feed.isAttachedToWindow() || !feed.isShown()) {
            Long probe = TB_FEED_PROBE.get(act);
            if (probe == null || now - probe >= 32L) {
                TB_FEED_PROBE.put(act, now);
                feed = cart instanceof ViewGroup ? biggestScroller((ViewGroup) cart, cartW) : null;
                if (feed != null) TB_FEED.put(act, feed);
            }
        }
        if (feed != null && feed.isAttachedToWindow()) {
            int[] feedLoc = new int[2];
            feed.getLocationInWindow(feedLoc);
            int desiredH = decor.getHeight() - feedLoc[1];
            int[] orig = TB_FEED_ORIG.get(feed);
            if (orig == null) {
                ViewGroup.LayoutParams lp0 = feed.getLayoutParams();
                orig = new int[]{lp0 == null ? -2 : lp0.height, feed.getPaddingBottom()};
                TB_FEED_ORIG.put(feed, orig);
            }
            diag.append(" feed高=").append(feed.getHeight()).append("→").append(desiredH);
            if (desiredH > feed.getHeight()) {
                ViewGroup.LayoutParams lp = feed.getLayoutParams();
                if (lp != null && Math.abs(lp.height - desiredH) >= 2) {
                    TaobaoLayoutGuard.ownHeight(feed, orig[0], desiredH);
                    lp.height = desiredH;
                    feed.setLayoutParams(lp);
                }
                // 末项停 Dock 上方：下内边距 = 原值 + Dock 占的那截。
                if (dockTop > 0) {
                    int pad = orig[1] + Math.max(0, decor.getHeight() - dockTop);
                    if (Math.abs(feed.getPaddingBottom() - pad) >= 2) {
                        TaobaoLayoutGuard.ownPaddingBottom(feed, orig[1], pad);
                        feed.setPadding(feed.getPaddingLeft(), feed.getPaddingTop(),
                                feed.getPaddingRight(), pad);
                    }
                }
                if (feed instanceof ViewGroup) {
                    ViewGroup fg = (ViewGroup) feed;
                    if (fg.getClipToPadding()) fg.setClipToPadding(false);
                }
                // 祖先放开裁剪，延伸段才画得出来；只放裁剪不改尺寸。
                ViewParent up = feed.getParent();
                while (up instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) up;
                    try {
                        if (g.getClipChildren()) g.setClipChildren(false);
                        if (g.getClipToPadding()) g.setClipToPadding(false);
                    } catch (Throwable ignored) {
                    }
                    if (g == decor) break;
                    up = g.getParent();
                }
            }
        } else {
            diag.append(" feed未认到");
        }
        if (dockTop > 0 && feed != null && feed.isAttachedToWindow()) {
            logCartOnce(dockTop);
        }
        TB_DIAG_CART = diag.toString();
    }

    private static void logCartOnce(int dockTop) {
        if (TB_CART_LOGGED) return;
        TB_CART_LOGGED = true;
        Glass.log("Dock:淘宝购物车已铺底 dockTop=" + dockTop);
    }

    /** 切走购物车完整还原：列表高度/内边距都回宿主原值。 */
    private static void restoreCart(Activity act, String reason) {
        try {
            View feed = TB_FEED.get(act);
            if (feed != null) {
                int[] orig = TB_FEED_ORIG.remove(feed);
                TaobaoLayoutGuard.release(feed, TaobaoLayoutGuard.HEIGHT
                        | TaobaoLayoutGuard.PADDING_BOTTOM);
                if (orig != null) {
                    ViewGroup.LayoutParams lp = feed.getLayoutParams();
                    if (lp != null && lp.height != orig[0]) {
                        lp.height = orig[0];
                        feed.setLayoutParams(lp);
                    }
                    if (feed.getPaddingBottom() != orig[1]) {
                        feed.setPadding(feed.getPaddingLeft(), feed.getPaddingTop(),
                                feed.getPaddingRight(), orig[1]);
                    }
                }
            }
            TB_DIAG_CART += " 已还原(" + reason + ")";
        } catch (Throwable ignored) {
        }
    }

    /** 诊断（5 秒一行）：下轮真机看这行就知断在哪一环。 */
    private static void diag(Activity act, ViewGroup bar, int origBarH) {
        long now = android.os.SystemClock.uptimeMillis();
        if (now - TB_DIAG_LAST < 5000L) return;
        TB_DIAG_LAST = now;
        float d = act.getResources().getDisplayMetrics().density;
        Glass.log("Dock:淘宝铺底诊断 origBarH=" + origBarH
                + " barH=" + bar.getHeight()
                + " dockTop=" + dockTop(act, bar, origBarH, d)
                + " 购物车[" + TB_DIAG_CART + "]");
    }

    /** Dock 上沿（窗口坐标）：实际定位公式（Glass.dockTop），同中心兜底。 */
    private static int dockTop(android.content.Context ctx, ViewGroup bar, int origBarH, float d) {
        int[] loc = new int[2];
        bar.getLocationInWindow(loc);
        int barH = origBarH > 0 ? origBarH : bar.getHeight();
        if (loc[1] <= 0 || barH <= 0) return -1;
        // 原生底栏可能已被压成 0 高（让位）：此时 loc 是底栏底边不是上沿，
        // 直接套公式会把 Dock 上沿算低半个栏高。
        // 先按「底边 − 原栏高」还原原生栏上沿，再算 Dock 上沿。
        int barTop = loc[1] + bar.getHeight() - barH;
        View decor = bar.getRootView();
        int bandTop = barTop + (barH - (int) (64f * d)) / 2;
        int decorH = decor == null ? 0 : decor.getHeight();
        int visibleTop = Glass.dockTop(ctx, decor, decorH, d, bandTop);
        // 锚点以窗口可见底边公式为准（visibleTop，恒在屏底一带）；底栏
        // 位置那路只作兜底，量偏（不在屏底一带）才退回 bandTop。
        if (decorH > 0 && visibleTop > decorH * 0.65f && visibleTop < decorH) {
            return visibleTop;
        }
        return bandTop;
    }

    private static View biggestScroller(ViewGroup root, int rootW) {
        View best = null;
        int bestH = 0;
        ArrayList<View> stack = new ArrayList<View>();
        stack.add(root);
        int visited = 0;
        while (!stack.isEmpty() && visited++ < 4000) {
            View v = stack.remove(stack.size() - 1);
            if (v == null || v == root || !v.isShown()) continue;
            String cls = v.getClass().getName().toLowerCase(java.util.Locale.US);
            boolean scrollable = cls.contains("scroll") || cls.contains("recycler")
                    || cls.contains("listview");
            if (scrollable && v.getWidth() >= rootW * 0.8f && v.getHeight() > bestH) {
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
}
