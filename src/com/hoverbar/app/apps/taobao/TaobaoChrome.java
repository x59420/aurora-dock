package com.hoverbar.app.apps.taobao;

import android.app.Activity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;

import com.hoverbar.app.Glass;


import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.WeakHashMap;

import static com.hoverbar.app.apps.taobao.TaobaoChromeKit.*;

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
    /** 领券容器实例：换了新容器（横条刚出现）绘制前立刻认条，不等节流。 */
    private static final WeakHashMap<Activity, View> TB_COUPON_CONTAINER = new WeakHashMap<Activity, View>();
    private static final WeakHashMap<Activity, Integer> TB_COUPON_SIG = new WeakHashMap<Activity, Integer>();
    private static boolean TB_FAST_IN = false;
    private static boolean TB_COUPON_LOGGED = false;
    /** 领券横条期望 translationY / 原始底边：宿主入场动画或重排刷掉位移时同帧写回。 */
    private static final WeakHashMap<View, Float> TB_COUPON_WANTED = new WeakHashMap<View, Float>();
    private static final WeakHashMap<View, Integer> TB_COUPON_ORIG = new WeakHashMap<View, Integer>();
    /** 领券横条目标底边：守卫按当前布局底边动态算位移钉底边，不钉死位移。
     * 日志实证布局底边在 2616/2798 间跳（差一个栏高），钉死位移时底边跟着跳。 */
    private static final WeakHashMap<View, Integer> TB_COUPON_DESIRED_BOTTOM =
            new WeakHashMap<View, Integer>();
    private static final WeakHashMap<View, Boolean> TB_COUPON_GUARDED = new WeakHashMap<View, Boolean>();
    private static long TB_DIAG_LAST = 0L;
    /** decor 布局监听已挂（同帧守卫：新出现的横条/购物车根在这一帧绘制前就抬好）。 */
    private static final WeakHashMap<Activity, Boolean> TB_LAYOUT_HOOKED =
            new WeakHashMap<Activity, Boolean>();
    private static boolean TB_IN_APPLY = false;
    private static String TB_DIAG_CART = "未认到";
    private static String TB_DIAG_COUPON = "未认到";
    private static long TB_CART_PROBE_LAST = 0L;
    // 购物车铺底记账：只记宿主原值，切走完整还原。不锁存期望高、不守卫改高。
    /** feed 原始 lp.height / 下内边距。 */
    private static final WeakHashMap<View, int[]> TB_FEED_ORIG = new WeakHashMap<View, int[]>();
    /** 结算栏行实例 / 原始 translationY / 目标底边（绘制前钉位用）。 */
    private static final WeakHashMap<Activity, View> TB_SETTLE = new WeakHashMap<Activity, View>();
    private static final WeakHashMap<View, Float> TB_SETTLE_BASE = new WeakHashMap<View, Float>();
    private static final WeakHashMap<View, Integer> TB_SETTLE_BOTTOM =
            new WeakHashMap<View, Integer>();

    /**
     * 淘宝购物车（第 4 格）只做一件事：内容铺到底（用户 2026-12-21 定）。
     * 商品列表延伸到屏幕底从 Dock 后面过，玻璃采样真实内容；结算栏
     * （全选/合计/结算）按语义认到整行，钉在 Dock 上方 4dp。
     * 不缩购物车根、不补边距、不锚定——窗口砍半、压结算栏、白带
     * 都是旧机制互相打架造出来的，整套已删。切走购物车完整还原。
     */
    public static void apply(Activity act, ViewGroup bar, int origBarH) {
        hookLayout(act, bar, origBarH);
        applyInternal(act, bar, origBarH, false);
    }

    /**
     * 同帧守卫：轮询（maintain tick + 本类 200ms 节流）认到横条/购物车根时，
     * 它们已经按原生位置画出来了，下一拍才抬 = 用户看到的「有个升起过程」。
     * decor 布局回调在绘制前触发：新 View 一进树、这一帧布局完就立刻写好
     * translationY / 内边距，画出来就是抬高位，固定高度无过程（同拼多多/番茄法）。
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
            // 绘制前快道：新横条/购物车根出现的那一帧，布局回调可能被 80ms 节流挡掉，
            // 先按原生位画一帧、下一拍才抬 = 用户看到的「跳动一下」。pre-draw 在
            // 绘制前认条并写好位移/内边距，画出来就是抬高位，固定高度无过程。
            decor.getViewTreeObserver().addOnPreDrawListener(
                    new android.view.ViewTreeObserver.OnPreDrawListener() {
                        @Override public boolean onPreDraw() {
                            fastPinBeforeDraw(act, bar, origBarH);
                            return true;
                        }
                    });
        } catch (Throwable ignored) {
        }
    }

    /** 绘制前快道：只做便宜的钉位/认新条，全量扫描仍走节流的 applyInternal。 */
    private static void fastPinBeforeDraw(Activity act, ViewGroup bar, int origBarH) {
        if (TB_FAST_IN || TB_IN_APPLY) return;
        // 视频格保留原生：领券钉位快道停（购物车铺底在下面照常，
        // 它只认购物车根）。领券段单独跳过靠 strip 目标已摘（restoreCoupon）。
        boolean videoPage = onVideoPage(bar);
        TB_FAST_IN = true;
        try {
            // 领券：已认到的条钉底边；容器换新实例 = 横条刚出现，立刻认条抬好。
            WeakReference<View> ref = videoPage ? null : TB_COUPON.get(act);
            View strip = ref == null ? null : ref.get();
            float d = act.getResources().getDisplayMetrics().density;
            View decor = act.getWindow() == null ? null : act.getWindow().getDecorView();
            if (strip != null && strip.isAttachedToWindow() && stripSane(strip, d)
                    && TB_COUPON_DESIRED_BOTTOM.containsKey(strip)) {
                pinCouponBottom(strip);
            } else if (!videoPage && strip != null && strip.isAttachedToWindow()
                    && stripSane(strip, d)) {
                // 条还在但目标被摘过（进出视频格/还原后）：绘制前立刻重认钉好，
                // 不等 80/200ms 节流的 applyInternal，先沉底一帧再跳上去。
                try { adjustTaobaoCoupon(act, bar, origBarH); } catch (Throwable ignored) {}
            } else if (!videoPage && decor instanceof ViewGroup
                    && (strip == null || !strip.isAttachedToWindow())) {
                // 容器引用缓存住不每帧全树 findViewById；容器换新实例、或同容器
                // 子数/高度变了（横条后塞进来）才绘制前重认。
                View container = TB_COUPON_CONTAINER.get(act);
                if (container == null || !container.isAttachedToWindow()) {
                    int id = 0;
                    try {
                        id = act.getResources().getIdentifier(
                                "homepage_pop_view", "id", act.getPackageName());
                    } catch (Throwable ignored) {
                    }
                    container = id == 0 ? null : decor.findViewById(id);
                    if (container != null) TB_COUPON_CONTAINER.put(act, container);
                }
                if (container != null && container.isAttachedToWindow()) {
                    int sig = container.getHeight();
                    if (container instanceof ViewGroup) {
                        sig = sig * 131 + ((ViewGroup) container).getChildCount();
                    }
                    Integer prevSig = TB_COUPON_SIG.get(act);
                    if (prevSig == null || prevSig.intValue() != sig) {
                        TB_COUPON_SIG.put(act, sig);
                        TB_COUPON_PROBE.remove(act);
                        try { adjustTaobaoCoupon(act, bar, origBarH); } catch (Throwable ignored) {}
                    }
                }
            }
            // 购物车首次出现：根还没认到时绘制前探 id（32ms 节流），认到立刻
            // 绕节流全量 apply 铺底钉结算栏，出现即在抬高位，不先沉底再跳。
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
            // 结算栏钉位：宿主重排/动画刷掉位移时绘制前写回，恒在 Dock 上方。
            View settle = TB_SETTLE.get(act);
            if (settle != null && settle.isAttachedToWindow()) pinSettle(settle);
        } catch (Throwable ignored) {
        } finally {
            TB_FAST_IN = false;
        }
    }

    private static void applyInternal(Activity act, ViewGroup bar, int origBarH, boolean fromLayout) {
        if (TB_IN_APPLY) return;
        long now = android.os.SystemClock.uptimeMillis();
        // 布局回调是成串来的（我们写 padding/translation 又触发下一串）：不节流就会
        // 每串重算 want/orig，与宿主动画逐帧打架 = 用户看到的跳动。80ms 内只跑一趟，
        // 新横条出现最多晚 80ms 抬好，肉眼无升起过程。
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

    /** 逛逛/视频格（保留原生）：选中格文字或格号认。 */
    private static boolean onVideoPage(ViewGroup bar) {
        try {
            String label = selectedLabelText(bar);
            if (label != null && (label.contains("逛逛") || label.contains("视频"))) {
                return true;
            }
            return taobaoSelectedIndex(bar) == 1;
        } catch (Throwable t) {
            return false;
        }
    }

    /** 进视频格把领券横条位移还回宿主原值，守卫目标一并摘掉。 */
    private static void restoreCoupon(Activity act) {
        try {
            WeakReference<View> ref = TB_COUPON.get(act);
            View strip = ref == null ? null : ref.get();
            if (strip == null) return;
            TB_COUPON_DESIRED_BOTTOM.remove(strip);
            TB_COUPON_WANTED.remove(strip);
            // 进视频格保留原生：还原先注销守卫（第7项）。
            TaobaoLayoutGuard.release(strip, TaobaoLayoutGuard.TRANSLATION_Y);
            Float base = TB_COUPON_BASE.get(strip);
            if (base != null && strip.getTranslationY() != base.floatValue()) {
                strip.setTranslationY(base.floatValue());
            }
        } catch (Throwable ignored) {
        }
    }

    private static void applyBody(Activity act, ViewGroup bar, int origBarH, long now) {

        // 逛逛/视频保留原生（用户 2026-12-17 定）：领券横条不抬、已抬放回；
        // 购物车逻辑只认购物车根，与视频页无关照常。
        if (onVideoPage(bar)) {
            restoreCoupon(act);
        } else
        // 首页那条「立即领取 / 领券」横条：LiquidTab 的 adjustCoupon。所有页签都可能出现。
        // 两处抬高各自 try：领券认条抛错不能连带把购物车结算栏一起杀掉（旧版共用一条路，
        // HostChrome 外层吞异常，真机表现就是两个抬高都没生效且无日志）。
        try {
            adjustTaobaoCoupon(act, bar, origBarH);
        } catch (Throwable t) {
            TB_DIAG_COUPON = "异常 " + t;
        }

        View decor = act.getWindow() == null ? null : act.getWindow().getDecorView();
        if (!(decor instanceof ViewGroup)) return;

        // 购物车只认根在不在：icart 根只在购物车页挂窗口（pager 邻页预加载
        // 也挂着，铺底钉位预置好，切过去结算栏出现即在 Dock 上方）。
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
                restoreCart(act);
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
     * 结算栏整行钉 Dock 上方 4dp。根高度一个像素不改，页面不缩。
     * 误伤面：只动认到的列表和结算行，领券横条/页脚/悬浮按钮/输入框不碰，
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

        // 1) 内容铺到底：列表延伸到 decor 底边。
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

        // 2) 结算栏钉 Dock 上方 4dp：按全选/合计/结算文案认整行，只挪这一行。
        if (dockTop > 0) {
            View settle = TB_SETTLE.get(act);
            if (settle == null || !settle.isAttachedToWindow() || !settle.isShown()) {
                settle = findSettleRow(cart, cartW, d);
                if (settle != null) TB_SETTLE.put(act, settle);
            }
            if (settle != null && settle.isAttachedToWindow()) {
                int targetBottom = dockTop - (int) (4f * d);
                TB_SETTLE_BOTTOM.put(settle, targetBottom);
                if (!TB_SETTLE_BASE.containsKey(settle)) {
                    TB_SETTLE_BASE.put(settle, settle.getTranslationY());
                }
                pinSettle(settle);
                int[] sl = new int[2];
                settle.getLocationInWindow(sl);
                diag.append(" 结算行底=").append(sl[1] + settle.getHeight())
                        .append(" 目标底=").append(targetBottom)
                        .append(" 位移=").append(Math.round(settle.getTranslationY()));
                if (!TB_CART_LOGGED) {
                    TB_CART_LOGGED = true;
                    Glass.log("Dock:淘宝购物车已铺底，结算栏钉 Dock 上方（目标底 "
                            + targetBottom + "，dockTop " + dockTop + "）");
                }
            } else {
                diag.append(" 结算行未认到");
            }
        }
        TB_DIAG_CART = diag.toString();
    }

    /** 结算行钉位：按当前布局底边算位移，底边恒停目标线，只往上抬不往下拽。 */
    private static void pinSettle(View settle) {
        Integer target = TB_SETTLE_BOTTOM.get(settle);
        Float base = TB_SETTLE_BASE.get(settle);
        if (target == null || base == null || settle.getHeight() <= 0) return;
        int[] loc = new int[2];
        settle.getLocationInWindow(loc);
        int layoutBottom = loc[1] + settle.getHeight() - Math.round(settle.getTranslationY());
        float want = target - layoutBottom;
        if (want > base) want = base;
        TaobaoLayoutGuard.ownTranslationY(settle, base.floatValue(), want);
        if (Math.abs(settle.getTranslationY() - want) > 1f) {
            try { settle.animate().cancel(); } catch (Throwable ignored) {}
            settle.setTranslationY(want);
        }
    }

    /**
     * 语义认结算行：购物车里带全选/合计/结算文案的文字，向上爬到整宽
     * 横条那一层（高 36~100dp）。认不到返回 null，不用几何猜、不缩根兜底。
     */
    private static View findSettleRow(View cart, int cartW, float d) {
        String[] keys = {"全选", "合计", "结算"};
        ArrayList<View> stack = new ArrayList<View>();
        stack.add(cart);
        int visited = 0;
        View best = null;
        while (!stack.isEmpty() && visited++ < 3000) {
            View v = stack.remove(stack.size() - 1);
            if (v == null) continue;
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) stack.add(g.getChildAt(i));
            }
            if (!(v instanceof android.widget.TextView) || !v.isShown()) continue;
            CharSequence cs = ((android.widget.TextView) v).getText();
            if (cs == null) continue;
            String text = cs.toString();
            boolean hit = false;
            for (String k : keys) if (text.contains(k)) { hit = true; break; }
            if (!hit) continue;
            View cur = v;
            View found = null;
            for (int hops = 0; hops < 8; hops++) {
                ViewParent parent = cur.getParent();
                if (!(parent instanceof ViewGroup) || parent == cart) break;
                cur = (View) parent;
                if (cur.getWidth() >= cartW * 0.8f
                        && cur.getHeight() >= 36f * d && cur.getHeight() <= 100f * d) {
                    found = cur;
                }
                if (cur.getHeight() > 120f * d) break;
            }
            if (found != null && (best == null || found.getHeight() < best.getHeight())) {
                best = found;
            }
        }
        return best;
    }

    /** 切走购物车完整还原：列表高度/内边距、结算行位移都回宿主原值。 */
    private static void restoreCart(Activity act) {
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
            View settle = TB_SETTLE.remove(act);
            if (settle != null) {
                TB_SETTLE_BOTTOM.remove(settle);
                Float base = TB_SETTLE_BASE.remove(settle);
                TaobaoLayoutGuard.release(settle, TaobaoLayoutGuard.TRANSLATION_Y);
                if (base != null && settle.getTranslationY() != base.floatValue()) {
                    settle.setTranslationY(base.floatValue());
                }
            }
            TB_DIAG_CART += " 已还原";
        } catch (Throwable ignored) {
        }
    }

    /** 在屏上：已挂窗口、可见、横向中心落在窗口内（pager 邻页中心在屏外）。 */
    private static boolean onScreen(View v, View decor) {
        try {
            if (v == null || !v.isAttachedToWindow() || !v.isShown()) return false;
            if (v.getWidth() <= 0 || v.getHeight() <= 0) return false;
            int[] loc = new int[2];
            v.getLocationInWindow(loc);
            int centerX = loc[0] + v.getWidth() / 2;
            return centerX >= 0 && centerX <= decor.getWidth();
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * 领券横条位移守卫：布局回调 + 绘制前双守。
     * 宿主入场动画逐帧改 translationY、不触发布局，只靠布局监听压不住，
     * 横条会先沉底再升起；pre-draw 在每帧绘制前写回期望值，画出来恒在抬高位。
     */
    private static void guardCoupon(final View strip) {
        if (TB_COUPON_GUARDED.containsKey(strip)) return;
        TB_COUPON_GUARDED.put(strip, Boolean.TRUE);
        strip.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override
            public void onLayoutChange(View v, int l, int t, int r, int b,
                                       int ol, int ot, int orr, int ob) {
                pinCouponBottom(v);
            }
        });
        try {
            strip.getViewTreeObserver().addOnPreDrawListener(
                    new android.view.ViewTreeObserver.OnPreDrawListener() {
                        @Override public boolean onPreDraw() {
                            if (strip.isAttachedToWindow()) pinCouponBottom(strip);
                            return true;
                        }
                    });
        } catch (Throwable ignored) {
        }
    }

    /** 按当前布局底边钉横条底边到目标线：布局底边跳多少，位移同帧反向补多少，底边恒定。 */
    private static void pinCouponBottom(View strip) {
        // 切回首页横条变透明（用户 2026-12-20 14:42）：清扫在别的页把
        // 横条背景摘了登记在册，enforceFrame 逐帧压住。抬高位绘制前
        // 先把自己那层背景/alpha 还回来（子层在 adjust 里整棵还）。
        if (TaobaoSelfMask.backgroundCleared(strip)) {
            TaobaoSelfMask.restoreBackground(strip);
        }
        if (TaobaoSelfMask.masked(strip)) TaobaoSelfMask.restore(strip);
        Integer desired = TB_COUPON_DESIRED_BOTTOM.get(strip);
        Float base = TB_COUPON_BASE.get(strip);
        if (desired == null || base == null || strip.getHeight() <= 0) return;
        int[] loc = new int[2];
        strip.getLocationInWindow(loc);
        int layoutBottom = loc[1] + strip.getHeight() - Math.round(strip.getTranslationY());
        float want = desired - layoutBottom;
        if (want > base) want = base;
        TB_COUPON_WANTED.put(strip, want);
        // 动态钉底先更新守卫目标（第7项），自己的修正不被分发点改回。
        TaobaoLayoutGuard.ownTranslationY(strip, base.floatValue(), want);
        if (Math.abs(strip.getTranslationY() - want) > 1f) {
            try { strip.animate().cancel(); } catch (Throwable ignored) {}
            strip.setTranslationY(want);
        }
    }

    /** 抬高诊断（5 秒一行）：下轮真机看这行就知断在哪一环。 */
    private static void diag(Activity act, ViewGroup bar, int origBarH) {
        long now = android.os.SystemClock.uptimeMillis();
        if (now - TB_DIAG_LAST < 5000L) return;
        TB_DIAG_LAST = now;
        float d = act.getResources().getDisplayMetrics().density;
        Glass.log("Dock:淘宝抬高诊断 sel=" + taobaoSelectedIndex(bar)
                + " origBarH=" + origBarH + " barH=" + bar.getHeight()
                + " dockTop=" + dockTop(act, bar, origBarH, d)
                + " 购物车[" + TB_DIAG_CART + "] 领券[" + TB_DIAG_COUPON + "]");
    }

    /** Dock 上沿（窗口坐标）：实际定位公式（Glass.dockTop），同中心兜底。 */
    private static int dockTop(android.content.Context ctx, ViewGroup bar, int origBarH, float d) {
        int[] loc = new int[2];
        bar.getLocationInWindow(loc);
        int barH = origBarH > 0 ? origBarH : bar.getHeight();
        if (loc[1] <= 0 || barH <= 0) return -1;
        // 原生底栏可能已被压成 0 高（让位）：此时 loc 是底栏底边不是上沿，
        // 直接套公式会把 Dock 上沿算低半个栏高，结算栏抬不够、仍被 Dock 压住下半截。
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
    /** 抬高中的领券横条本体/子层：清扫中央闸用，背景/alpha 不许摘压。 */
    public static boolean isRaisedCouponTree(View v) {
        try {
            if (v == null) return false;
            for (WeakReference<View> ref : TB_COUPON.values()) {
                View strip = ref == null ? null : ref.get();
                if (strip == null || !TB_COUPON_DESIRED_BOTTOM.containsKey(strip)) {
                    continue;
                }
                for (View cur = v; cur != null; cur = cur.getParent() instanceof View
                        ? (View) cur.getParent() : null) {
                    if (cur == strip) return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    /** 横条整棵背景/alpha 还原不透明（切页清扫摘过时）。 */
    private static void restoreCouponPaint(View strip) {
        try {
            ArrayList<View> stack = new ArrayList<View>();
            stack.add(strip);
            int visited = 0;
            int restored = 0;
            while (!stack.isEmpty() && visited++ < 300) {
                View v = stack.remove(stack.size() - 1);
                if (v == null) continue;
                if (TaobaoSelfMask.backgroundCleared(v)) {
                    TaobaoSelfMask.restoreBackground(v);
                    restored++;
                }
                if (TaobaoSelfMask.masked(v)) {
                    TaobaoSelfMask.restore(v);
                    restored++;
                }
                if (v instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) v;
                    for (int i = 0; i < g.getChildCount(); i++) stack.add(g.getChildAt(i));
                }
            }
            if (restored > 0) {
                Glass.log("Dock:淘宝领券横条背景已恢复不透明 还原=" + restored);
            }
        } catch (Throwable ignored) {
        }
    }

    private static void adjustTaobaoCoupon(Activity act, ViewGroup bar, int origBarH) {
        if (!bar.isAttachedToWindow()) return;
        long now = android.os.SystemClock.uptimeMillis();
        float d = act.getResources().getDisplayMetrics().density;

        View decor = act.getWindow() == null ? null : act.getWindow().getDecorView();
        if (!(decor instanceof ViewGroup)) return;
        ViewGroup root = (ViewGroup) decor;
        int dockTop = dockTop(act, bar, origBarH, d);
        if (dockTop <= 0) {
            TB_DIAG_COUPON = "dockTop无效";
            return;
        }

        View strip = null;
        String how = "";
        WeakReference<View> ref = TB_COUPON.get(act);
        if (ref != null) {
            View v = ref.get();
            if (v != null && onScreen(v, decor) && stripSane(v, d)) { strip = v; how = "缓存"; }
        }
        if (strip == null) {
            int id = 0;
            try {
                id = act.getResources().getIdentifier("homepage_pop_view", "id", act.getPackageName());
            } catch (Throwable ignored) {
            }
            View v = id == 0 ? null : root.findViewById(id);
            // id 容器可能是整块运营模块（远高于一条横条）：高不合横条量级时不直接挪它，
            // 在它子树里按语义/几何找真正的横条。旧版无条件挪 id 容器，挪的是大容器
            // 一小截，横条看起来纹丝不动。
            if (v != null && onScreen(v, decor) && stripSane(v, d)) {
                strip = v;
                how = "id";
            } else {
                Long probe = TB_COUPON_PROBE.get(act);
                if (probe != null && now - probe < 120L) return;
                TB_COUPON_PROBE.put(act, now);
                View scope = v instanceof ViewGroup ? v : root;
                strip = findTaobaoCouponByText(scope, root, dockTop, d);
                how = "语义";
                if (strip == null) {
                    strip = findTaobaoCouponByGeometry(root, bar, origBarH);
                    how = "几何";
                }
                if (strip == null) {
                    TB_DIAG_COUPON = "未认到 id找到=" + (v != null)
                            + (v != null ? " id高=" + v.getHeight() : "");
                    return;
                }
            }
            TB_COUPON.put(act, new WeakReference<View>(strip));
        }

        int desiredBottom = dockTop - (int) (4f * d);
        Float base = TB_COUPON_BASE.get(strip);
        if (base == null) {
            base = strip.getTranslationY();
            TB_COUPON_BASE.put(strip, base);
        }
        int[] loc = new int[2];
        strip.getLocationInWindow(loc);
        int bottomNow = loc[1] + strip.getHeight();
        // 原始底边锚定：宿主把 translationY 刷回 base 时以当前底边为原始底边重锚；
        // 我们自己的位移在位时用存下的原始底边，不越算越偏。
        // 原始底边只锚一次：旧法宿主把位移刷回 base 就重锚，入场动画逐帧经过
        // base 附近时 orig/wanted 逐帧漂移，横条跳动。锚定后 wanted 恒定。
        Integer orig = TB_COUPON_ORIG.get(strip);
        if (orig == null) {
            // 首次见到时若已被我们/宿主挪过，按当前位移还原未挪底边。
            orig = bottomNow - Math.round(strip.getTranslationY() - base);
            TB_COUPON_ORIG.put(strip, orig);
        }
        TB_COUPON_DESIRED_BOTTOM.put(strip, desiredBottom);
        restoreCouponPaint(strip);
        // 与 pinCouponBottom 同一动态公式：按当前布局底边算位移。旧法按锚定
        // 原底算，布局底边在 2616/2798 间跳（差一个栏高，日志实证）时两路
        // 位移差 182px 逐拍打架 = 横条偶尔跳一下。orig 只留诊断。
        int layoutBottom = bottomNow - Math.round(strip.getTranslationY());
        float wanted = desiredBottom - layoutBottom;
        // 只往上抬：横条本来就在 Dock 上方时不往下拽。
        if (wanted > base) wanted = base;
        Float prevWanted = TB_COUPON_WANTED.get(strip);
        if (prevWanted != null && Math.abs(wanted - prevWanted) < 2f) wanted = prevWanted;
        TB_COUPON_WANTED.put(strip, wanted);
        TaobaoLayoutGuard.ownTranslationY(strip, base.floatValue(), wanted);
        guardCoupon(strip);
        TB_DIAG_COUPON = how + " 高=" + strip.getHeight() + " 底=" + bottomNow
                + " 原底=" + orig + " 位移=" + strip.getTranslationY() + "→" + wanted;
        if (Math.abs(strip.getTranslationY() - wanted) > 2f) {
            try { strip.animate().cancel(); } catch (Throwable ignored) {}
            strip.setTranslationY(wanted);
            if (!TB_COUPON_LOGGED) {
                TB_COUPON_LOGGED = true;
                Glass.log("Dock:淘宝领券横条已抬到 Dock 上方（" + how + "，高 " + strip.getHeight()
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

    /** 横条量级：高 20~120dp。 */
    private static boolean stripSane(View v, float d) {
        return v.getHeight() >= 20f * d && v.getHeight() <= 120f * d;
    }

    /**
     * 语义认条：底部区域里带领券文字的 TextView，向上爬到整宽横条那一层。
     * 文字是宿主自己写的，比 id 名和几何窗口都稳。
     */
    private static View findTaobaoCouponByText(View scope, ViewGroup root, int dockTop, float d) {
        String[] keys = {"领券", "立即领取", "立即使用", "消费券", "去使用", "限时可用"};
        ArrayList<View> stack = new ArrayList<View>();
        stack.add(scope);
        int visited = 0;
        View best = null;
        while (!stack.isEmpty() && visited++ < 2000) {
            View v = stack.remove(stack.size() - 1);
            if (v == null) continue;
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) stack.add(g.getChildAt(i));
            }
            if (!(v instanceof android.widget.TextView) || !v.isShown()) continue;
            CharSequence cs = ((android.widget.TextView) v).getText();
            if (cs == null) continue;
            String text = cs.toString();
            boolean hit = false;
            for (String k : keys) if (text.contains(k)) { hit = true; break; }
            if (!hit) continue;
            int[] loc = new int[2];
            v.getLocationInWindow(loc);
            // 只认底部横条：文字底边在 Dock 上沿往上 120dp 到屏底之间。
            if (loc[1] + v.getHeight() < dockTop - 120f * d) continue;
            // 向上爬到整宽且横条量级的那一层（爬的过程中取最外一层合规的）。
            View cur = v;
            View found = null;
            for (int hops = 0; hops < 6; hops++) {
                ViewParent parent = cur.getParent();
                if (!(parent instanceof ViewGroup) || parent == root) break;
                cur = (View) parent;
                if (cur.getWidth() >= root.getWidth() * 0.85f && stripSane(cur, d)
                        && onScreen(cur, root)) {
                    found = cur;
                }
                if (cur.getHeight() > 140f * d) break;
            }
            if (found != null && (best == null || found.getHeight() < best.getHeight())) {
                best = found;
            }
        }
        return best;
    }

    private static View findTaobaoCouponByGeometry(ViewGroup root, ViewGroup bar, int origBarH) {
        float d = root.getResources().getDisplayMetrics().density;
        int[] barLoc = new int[2];
        bar.getLocationInWindow(barLoc);
        // 原生底栏可能已被压成 0 高：barLoc 是底边不是上沿。按原栏高还原上沿。
        int barH = origBarH > 0 ? origBarH : bar.getHeight();
        int barTop = barLoc[1] + bar.getHeight() - barH;
        int dockTop = dockTop(root.getContext(), bar, origBarH, d);
        int minH = (int) (20f * d);
        int maxH = (int) (120f * d);
        View best = null;
        int bestScore = Integer.MAX_VALUE;
        ArrayList<View> stack = new ArrayList<View>();
        stack.add(root);
        int visited = 0;
        while (!stack.isEmpty() && visited++ < 2000) {
            View v = stack.remove(stack.size() - 1);
            if (v == null || v == root || v == bar) continue;
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) stack.add(g.getChildAt(i));
            }
            if (!onScreen(v, root)) continue;
            if (v.getWidth() < root.getWidth() * 0.85f) continue;
            if (v.getHeight() < minH || v.getHeight() > maxH) continue;
            int[] loc = new int[2];
            v.getLocationInWindow(loc);
            int top = loc[1];
            int bottom = top + v.getHeight();
            // 横条锚在屏底时底边在原生栏上沿之下很深（旧判据只容 +14dp，永远认不到）：
            // 放宽到底边落在 Dock 带内、顶边在 Dock 上沿附近即可。
            if (dockTop <= 0 || bottom < dockTop - (int) (8f * d)) continue;
            if (top > dockTop + (int) (24f * d)) continue;
            if (top < barTop - (int) (140f * d)) continue;
            int score = Math.abs(bottom - (barTop + barH)) + (v instanceof ViewGroup ? 0 : 20);
            if (score < bestScore) {
                bestScore = score;
                best = v;
            }
        }
        return best;
    }

}
