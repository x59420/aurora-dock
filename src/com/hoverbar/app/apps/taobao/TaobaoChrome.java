package com.hoverbar.app.apps.taobao;

import android.app.Activity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.InsetDrawable;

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
    /** 购物车 Weex 视口的原始内边距（抬结算栏用）。 */
    private static final WeakHashMap<View, int[]> TB_CART_PAD = new WeakHashMap<View, int[]>();
    private static boolean TB_CART_LOGGED = false;
    /** 购物车内边距锁存最大值：Weex 视口高度随内边距回缩时防 want 越算越小、结算栏沉回去。 */
    private static final WeakHashMap<View, Integer> TB_CART_WANT = new WeakHashMap<View, Integer>();
    /** feed 期望下内边距（原值+Dock 那截）：铺到底后末项停 Dock 上方。 */
    private static final WeakHashMap<View, Integer> TB_FEED_PAD = new WeakHashMap<View, Integer>();
    private static final WeakHashMap<View, Boolean> TB_FEED_GUARDED = new WeakHashMap<View, Boolean>();
    /** 领券容器实例：换了新容器（横条刚出现）绘制前立刻认条，不等节流。 */
    private static final WeakHashMap<Activity, View> TB_COUPON_CONTAINER = new WeakHashMap<Activity, View>();
    private static final WeakHashMap<Activity, Integer> TB_COUPON_SIG = new WeakHashMap<Activity, Integer>();
    private static boolean TB_FAST_IN = false;
    private static boolean TB_COUPON_LOGGED = false;
    /** 购物车期望下内边距：布局监听同帧守住，宿主 Weex 重排刷回原值时立刻写回。 */
    private static final WeakHashMap<View, Integer> TB_CART_DESIRED = new WeakHashMap<View, Integer>();
    private static final WeakHashMap<View, Boolean> TB_CART_GUARDED = new WeakHashMap<View, Boolean>();
    /** 领券横条期望 translationY / 原始底边：宿主入场动画或重排刷掉位移时同帧写回。 */
    private static final WeakHashMap<View, Float> TB_COUPON_WANTED = new WeakHashMap<View, Float>();
    private static final WeakHashMap<View, Integer> TB_COUPON_ORIG = new WeakHashMap<View, Integer>();
    /** 领券横条目标底边：守卫按当前布局底边动态算位移钉底边，不钉死位移。
     * 日志实证布局底边在 2616/2798 间跳（差一个栏高），钉死位移时底边跟着跳。 */
    private static final WeakHashMap<View, Integer> TB_COUPON_DESIRED_BOTTOM =
            new WeakHashMap<View, Integer>();
    /** 购物车 feed 延伸高度锁存：只增不减，防与 Weex 重排来回改高跳动。 */
    private static final WeakHashMap<View, Integer> TB_FEED_H = new WeakHashMap<View, Integer>();
    private static final WeakHashMap<View, Boolean> TB_COUPON_GUARDED = new WeakHashMap<View, Boolean>();
    private static long TB_DIAG_LAST = 0L;
    /** decor 布局监听已挂（同帧守卫：新出现的横条/购物车根在这一帧绘制前就抬好）。 */
    private static final WeakHashMap<Activity, Boolean> TB_LAYOUT_HOOKED =
            new WeakHashMap<Activity, Boolean>();
    private static boolean TB_IN_APPLY = false;
    private static String TB_DIAG_CART = "未认到";
    /** 购物车根/feed 原始背景：改成内缩版后还原用（背景不刷 padding 带）。 */
    private static final WeakHashMap<View, Drawable> TB_BG_ORIG = new WeakHashMap<View, Drawable>();
    private static final WeakHashMap<View, Drawable> TB_BG_OURS = new WeakHashMap<View, Drawable>();
    private static final WeakHashMap<View, Integer> TB_BG_INSET = new WeakHashMap<View, Integer>();
    private static String TB_DIAG_COUPON = "未认到";
    /** 购物车根原始底边/高度锁存：缩视口后根底上移，feed 延伸与还原按原值算。 */
    private static final WeakHashMap<View, Integer> TB_CART_ORIG_BOTTOM =
            new WeakHashMap<View, Integer>();
    private static final WeakHashMap<View, Integer> TB_CART_ORIG_H =
            new WeakHashMap<View, Integer>();
    private static final WeakHashMap<View, Integer> TB_CART_DESIRED_H =
            new WeakHashMap<View, Integer>();
    /** 购物车根原始下边距：缩视口等量补回（3668c1a 以前不压的口径）。 */
    private static final WeakHashMap<View, Integer> TB_CART_ORIG_MARGIN =
            new WeakHashMap<View, Integer>();
    /** 购物车根原始 topMargin/gravity 锁存：顶锚定后还原用。 */
    private static final WeakHashMap<View, int[]> TB_CART_LP_ORIG =
            new WeakHashMap<View, int[]>();
    /** 本轮内缩过背景的层（购物车祖先/子层）：切走购物车还原，不影响其它页签底色。 */
    private static final WeakHashMap<Activity, ArrayList<View>> TB_INSET_VIEWS =
            new WeakHashMap<Activity, ArrayList<View>>();
    private static long TB_CART_PROBE_LAST = 0L;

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
        // 视频格保留原生：领券钉位快道停（购物车内边距守卫在下面照常，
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
            // 绕节流全量 apply 把视口缩好，结算栏出现即在抬高位，不先沉底再跳。
            View cartKnown = TB_CART.get(act);
            if ((cartKnown == null || !cartKnown.isAttachedToWindow()
                    || !TB_CART_DESIRED_H.containsKey(cartKnown))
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
            // 购物车：内边距被宿主刷回时绘制前写回并同帧强制布局，
            // 只 setPadding+requestLayout 要下一帧才生效，结算栏先沉一帧再跳回。
            View cart = TB_CART.get(act);
            if (cart != null && cart.isAttachedToWindow()) {
                Integer wantH = TB_CART_DESIRED_H.get(cart);
                if (wantH != null && applyCartHeight(cart, wantH.intValue())) {
                    forceLayout(cart);
                }
            }
        } catch (Throwable ignored) {
        } finally {
            TB_FAST_IN = false;
        }
    }

    /** 同帧强制布局：padding/高度写完立刻 measure+layout，绘制前就生效不跳帧。 */
    private static void forceLayout(View v) {
        try {
            if (v.getWidth() <= 0 || v.getHeight() <= 0) return;
            // lp.height 刚改（缩视口）时 getHeight 还是旧值：按目标高量测布局，
            // 否则同帧强制布局量的是旧视口，结算栏先沉一帧再跳。
            ViewGroup.LayoutParams lp = v.getLayoutParams();
            int h = lp != null && lp.height > 0 ? lp.height : v.getHeight();
            v.measure(View.MeasureSpec.makeMeasureSpec(v.getWidth(), View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
            v.layout(v.getLeft(), v.getTop(), v.getRight(), v.getTop() + h);
        } catch (Throwable ignored) {
        }
    }

    /**
     * 写购物车视口高并等量补下边距（恢复 3668c1a 以前不压的口径）。
     * 只缩高不补边距时父布局总高跟着缩，原生底栏被连带拉上去约一个
     * want，Dock 跟着原生栏走压到结算栏上（3668c1a 截图量测：结算
     * 底边正停目标线 2460，Dock 上沿却在约 2186）。2026-12-21 02:19
     * 取消补偿后 04:38 截图仍压结算栏，取消的正是防拉上去的那截。
     * 补边距后总占高与原生一致，Dock 停原生位、结算栏停目标线。
     * 返回是否改了布局参数。
     */
    private static boolean applyCartHeight(View cart, int desiredH) {
        ViewGroup.LayoutParams lp = cart.getLayoutParams();
        if (lp == null || desiredH <= 0) return false;
        boolean changed = false;
        // 顶锚定（2026-12-21 04:38 截图：取消下边距补偿后结算栏
        // 沉回 Dock 下方）：只写 lp.height 时，若父布局底锚定
        // （FrameLayout gravity=bottom / RelativeLayout 贴父底），
        // 缩高只让顶边下移、底边钉在屏底，结算栏纹丝不动。
        // 把根改顶锚定并锁存原始 topMargin：缩高即底边上移，
        // 结算栏停 Dock 上方；下边距等量补偿在下面恢复 3668c1a 口径。
        if (lp instanceof android.widget.FrameLayout.LayoutParams) {
            android.widget.FrameLayout.LayoutParams flp =
                    (android.widget.FrameLayout.LayoutParams) lp;
            int[] orig = TB_CART_LP_ORIG.get(cart);
            if (orig == null) {
                orig = new int[]{flp.topMargin, flp.gravity, cart.getTop()};
                TB_CART_LP_ORIG.put(cart, orig);
            }
            int wantGravity = (flp.gravity
                    & android.view.Gravity.HORIZONTAL_GRAVITY_MASK)
                    | android.view.Gravity.TOP;
            if (flp.gravity != wantGravity) {
                flp.gravity = wantGravity;
                changed = true;
            }
            if (flp.topMargin != orig[2]) {
                flp.topMargin = orig[2];
                changed = true;
            }
        } else if (lp instanceof android.widget.RelativeLayout.LayoutParams) {
            android.widget.RelativeLayout.LayoutParams rlp =
                    (android.widget.RelativeLayout.LayoutParams) lp;
            int[] orig = TB_CART_LP_ORIG.get(cart);
            if (orig == null) {
                // 规则原值一并锁存：还原时贴父底/贴父顶都要回宿主原样，
                // 旧版 removeRule 后不还原，切走购物车根还贴着父顶。
                orig = new int[]{rlp.topMargin,
                        rlp.getRule(android.widget.RelativeLayout.ALIGN_PARENT_BOTTOM),
                        cart.getTop(),
                        rlp.getRule(android.widget.RelativeLayout.ALIGN_PARENT_TOP)};
                TB_CART_LP_ORIG.put(cart, orig);
            }
            if (rlp.getRule(android.widget.RelativeLayout.ALIGN_PARENT_BOTTOM) != 0) {
                rlp.removeRule(android.widget.RelativeLayout.ALIGN_PARENT_BOTTOM);
                changed = true;
            }
            if (rlp.getRule(android.widget.RelativeLayout.ALIGN_PARENT_TOP) == 0) {
                rlp.addRule(android.widget.RelativeLayout.ALIGN_PARENT_TOP);
                changed = true;
            }
            if (rlp.topMargin != orig[2]) {
                rlp.topMargin = orig[2];
                changed = true;
            }
        } else if (lp instanceof ViewGroup.MarginLayoutParams) {
            // 其它布局参数（LinearLayout/ConstraintLayout 等都是
            // MarginLayoutParams）：旧版顶锚定只认 Frame/Relative，
            // 购物车根若是其它类型就静默不生效、缩高底边还钉屏底
            // （2026-12-21 日志视口高 2486→2486 原底 2772，诊断
            // 没打 lp 类型分不清）。至少锁 topMargin=原顶边，父布局
            // 按顶边排时缩高即底边上移；诊断行带 lp 类名下版实锤。
            ViewGroup.MarginLayoutParams mlp =
                    (ViewGroup.MarginLayoutParams) lp;
            int[] orig = TB_CART_LP_ORIG.get(cart);
            if (orig == null) {
                orig = new int[]{mlp.topMargin, 0, cart.getTop()};
                TB_CART_LP_ORIG.put(cart, orig);
            }
            if (mlp.topMargin != orig[2]) {
                mlp.topMargin = orig[2];
                changed = true;
            }
        }
        if (Math.abs(lp.height - desiredH) >= 2) {
            lp.height = desiredH;
            changed = true;
        }
        Integer origH = TB_CART_ORIG_H.get(cart);
        Integer origMargin = TB_CART_ORIG_MARGIN.get(cart);
        if (lp instanceof ViewGroup.MarginLayoutParams
                && origH != null && origMargin != null) {
            int wantMargin = origMargin.intValue()
                    + Math.max(0, origH.intValue() - desiredH);
            ViewGroup.MarginLayoutParams mlp =
                    (ViewGroup.MarginLayoutParams) lp;
            if (mlp.bottomMargin != wantMargin) {
                mlp.bottomMargin = wantMargin;
                changed = true;
            }
        }
        if (changed) cart.setLayoutParams(lp);
        return changed;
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

        // 购物车门票改认「购物车根在屏上」：旧版靠选中格 ==3，选中文字/几何任一读错
        // 结算栏就永远不抬。icart 根只在购物车页可见且横向在屏内（pager 邻页 x 在屏外），
        // 这比选中格可靠；不在屏上就还原内边距。选中格只进诊断日志。
        View cart = TB_CART.get(act);
        if (cart == null || !cart.isAttachedToWindow()) {
            int id = 0;
            try {
                id = act.getResources().getIdentifier("icart_weex_root_view", "id", act.getPackageName());
            } catch (Throwable ignored) {
            }
            View v = id == 0 ? null : decor.findViewById(id);
            // 预置：购物车根在 pager 邻页预加载时就把内边距写好，切过去结算栏
            // 出现即在 Dock 上方，不先沉底再升起。只要求已挂窗口，不要求在屏上；
            // 独立购物车页不在这棵树里，不受影响。
            if (v instanceof ViewGroup && v.isAttachedToWindow()) {
                cart = v;
                TB_CART.put(act, cart);
            } else {
                TB_DIAG_CART = "根未挂窗口 id=" + id + " 找到=" + (v != null);
                restoreCartPadding(act);
                diag(act, bar, origBarH);
                return;
            }
        }
        int cartW = cart.getWidth() > 0 ? cart.getWidth() : decor.getWidth();
        int cartH = cart.getHeight() > 0 ? cart.getHeight() : decor.getHeight();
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
            int dockTop0 = dockTop(act, bar, origBarH, d0);
            // dockTop 量到上半屏 = 底栏被拉离原位（缩视口连带）或换页瞬间，
            // 这轮不缩视口、保持上一轮高度，绝不跟着错误锚点砍窗口。
            if (dockTop0 > 0 && dockTop0 < decor.getHeight() * 0.65f) {
                TB_DIAG_CART = "dockTop量偏不缩视口 dockTop=" + dockTop0
                        + " decorH=" + decor.getHeight();
                dockTop0 = -1;
            }
            if (dockTop0 > 0) {
                int[] cl = new int[2];
                cart.getLocationInWindow(cl);
                // 预加载未布局时坐标不可信：购物车根整屏高，底边按 decor 底边估。
                int cartBottom0 = cl[1] > 0 && cart.getHeight() > 0
                        ? cl[1] + cartH : decor.getHeight();
                int[] base = TB_CART_PAD.get(cart);
                if (base == null) {
                    base = new int[]{cart.getPaddingLeft(), cart.getPaddingTop(),
                            cart.getPaddingRight(), cart.getPaddingBottom()};
                    TB_CART_PAD.put(cart, base);
                }
                // 日志实证（0.2.47）：根下内边距已稳定写 312px，结算栏仍没抬够——
                // Weex 固定定位的结算栏不认根 padding。改缩视口本身：购物车根
                // 高度直接收到「Dock 上沿−4dp」线，结算栏底边停在该线完整可见；
                // 内容靠下方 feed 延伸到原根底（屏底）从 Dock 后过，结算高度保留。
                int targetBottom = dockTop0 - (int) (4f * d0);
                Integer origBottom = TB_CART_ORIG_BOTTOM.get(cart);
                if (origBottom == null || cartBottom0 > origBottom.intValue()) {
                    origBottom = cartBottom0;
                    TB_CART_ORIG_BOTTOM.put(cart, origBottom);
                    TB_CART_ORIG_H.put(cart, cartH);
                    if (!TB_CART_ORIG_MARGIN.containsKey(cart)) {
                        ViewGroup.LayoutParams olp = cart.getLayoutParams();
                        TB_CART_ORIG_MARGIN.put(cart,
                                olp instanceof ViewGroup.MarginLayoutParams
                                        ? ((ViewGroup.MarginLayoutParams) olp)
                                                .bottomMargin
                                        : 0);
                    }
                }
                int want = origBottom.intValue() - targetBottom;
                // 上限/下限都按原始高算：按当前 cartH 算，视口一缩上限跟着
                // 缩、desiredH 地板跟着降，正反馈把窗口越砍越小（14:39 日志
                // 视口 2733→2343→1409、原生栏 2525→2031→1368，Dock 跑到
                // 屏幕中间、下面一大片黑，后台卡片只剩上半截）。
                int origH0 = TB_CART_ORIG_H.get(cart).intValue();
                int max = (int) (origH0 * 0.45f);
                if (want < 0) want = 0;
                if (want > max) want = max;
                Integer latched = TB_CART_WANT.get(cart);
                if (latched != null && latched > want) want = latched;
                if (latched != null && want < latched && latched - want < 6) want = latched;
                TB_CART_WANT.put(cart, want);
                TB_CART_DESIRED.put(cart, want);
                int cartTop0 = origBottom.intValue() - TB_CART_ORIG_H.get(cart).intValue();
                int desiredH = targetBottom - cartTop0;
                if (desiredH < origH0 * 0.55f) desiredH = (int) (origH0 * 0.55f);
                TB_CART_DESIRED_H.put(cart, desiredH);
                // padding 还原宿主原值：视口高度已承担抬高，再叠 padding 会双算。
                if (cart.getPaddingBottom() != base[3]) {
                    cart.setPadding(base[0], base[1], base[2], base[3]);
                }
                guardCart(cart);
                int[] cartLoc0 = new int[2];
                cart.getLocationInWindow(cartLoc0);
                ViewGroup.LayoutParams cartLp0 = cart.getLayoutParams();
                TB_DIAG_CART = "根在屏上 视口高=" + cart.getHeight() + "→" + desiredH
                        + " 原底=" + origBottom + " 目标底=" + targetBottom
                        + " dockTop=" + dockTop0
                        + " 补下边距=" + Math.max(0, origH0 - desiredH)
                        + " lp=" + (cartLp0 == null ? "无"
                                : cartLp0.getClass().getSimpleName())
                        + " 根顶=" + cartLoc0[1]
                        + " 根底=" + (cartLoc0[1] + cart.getHeight())
                        + settleTextDiag(cart);
                if (applyCartHeight(cart, desiredH)) {
                    // 同帧强制布局：只 requestLayout 结算栏先按旧视口画一帧再跳上去。
                    forceLayout(cart);
                    if (!TB_CART_LOGGED) {
                        TB_CART_LOGGED = true;
                        Glass.log("Dock:淘宝购物车结算栏已抬到玻璃上方（视口高 " + desiredH
                                + "px，结算底边目标 " + targetBottom + "）");
                    }
                }
                if (cart instanceof ViewGroup) {
                    ViewGroup cg = (ViewGroup) cart;
                    if (cg.getClipToPadding()) cg.setClipToPadding(false);
                }
                // 白带根源：根背景默认填满整个 View 含下 padding 带，结算栏
                // 白底和 padding 带连成一整块白，Dock 后透不出内容。背景内缩
                // 到内容盒（结算栏底边）为止，padding 带只剩延伸过来的 feed 内容。
                // 根已收到结算底边线，根背景不再内缩（内缩会切掉结算栏白底）。
                // Dock 后底色不靠摘背景：摘了只透出窗口底、内容还是没铺过来。
                // 正确逻辑是内容铺到底（下方 feed 延伸到购物车根底边、从 Dock 后过），
                // 结算栏靠上面的内边距保留抬高高度，两者互不影响。
            }
        } catch (Throwable t) {
            TB_DIAG_CART = "异常 " + t;
        }

        View feed = TB_FEED.get(act);
        if (feed == null || !feed.isAttachedToWindow() || !feed.isShown()) {
            Long probe = TB_FEED_PROBE.get(act);
            if (probe != null && now - probe < 32L) return;
            TB_FEED_PROBE.put(act, now);
            feed = biggestScroller((ViewGroup) cart, cartW);
            if (feed == null || feed.getHeight() < cartH * 0.2f) {
                // feed 没认到也不能整块白带留着：结算栏抬高后露出的那一条
                // 就是祖先/整页容器/窗口的白底。先把购物车祖先链与宽子层
                // 背景内缩到结算底边线，线以下不刷色；内容铺底等 feed
                // 认到再补。旧版这里直接 return，白带一直没去除。
                TB_DIAG_CART += " feed未认到先内缩背景";
                insetBandBackgrounds(act, cart, decor, cartW);
                diag(act, bar, origBarH);
                return;
            }
            TB_FEED.put(act, feed);
        }

        // 内容铺到底：feed 高度延伸到购物车根底边，从 Dock 后面过（玻璃采样到真内容，
        // 不是摘背景透窗口底）；结算栏高度由上面根内边距保留，不随 feed 延伸下沉。
        // feed 自身下内边距补 Dock 那截：滚动内容从 Dock 后过，滚到底末项停 Dock 上方。
        int[] cartLoc = new int[2];
        int[] feedLoc = new int[2];
        cart.getLocationInWindow(cartLoc);
        feed.getLocationInWindow(feedLoc);
        Integer origB = TB_CART_ORIG_BOTTOM.get(cart);
        int desired = (origB != null ? origB.intValue() : cartLoc[1] + cartH) - feedLoc[1];
        Integer latchedH = TB_FEED_H.get(feed);
        if (latchedH != null && latchedH > desired) desired = latchedH;
        // 守卫登记（第7项）：feed 延伸高登记（锁存值），Weex 写回
        // 在分发点改回；guardFeed 同帧布局保留兜底。
        {
            ViewGroup.LayoutParams flp = feed.getLayoutParams();
            if (flp != null && desired > feed.getHeight()) {
                TaobaoLayoutGuard.ownHeight(feed, flp.height, desired);
            } else if (flp != null && latchedH != null && latchedH.intValue() > 0) {
                TaobaoLayoutGuard.ownHeight(feed, flp.height, latchedH.intValue());
            }
        }
        TB_DIAG_CART += " feed高=" + feed.getHeight() + "→" + desired;
        if (desired > feed.getHeight()) {
            // 锁存+迟滞：Weex 重排把高度刷回、我们再改高，逐趟打架=跳动。
            // 同一 feed 只增不减，差 <8px 不写；写完同帧强制布局不跳帧。
            TB_FEED_H.put(feed, desired);
            try {
                ViewGroup.LayoutParams lp = feed.getLayoutParams();
                if (lp != null && Math.abs(lp.height - desired) >= 8) {
                    lp.height = desired;
                    feed.setLayoutParams(lp);
                    forceFeedLayout(feed, desired);
                }
            } catch (Throwable ignored) {
            }
        } else if (latchedH == null) {
            TB_FEED_H.put(feed, feed.getHeight());
        }
        Integer cartWant = TB_CART_DESIRED.get(cart);
        if (cartWant != null && cartWant.intValue() > 0) {
            Integer feedPad = TB_FEED_PAD.get(feed);
            if (feedPad == null) {
                feedPad = feed.getPaddingBottom() + cartWant.intValue();
                TB_FEED_PAD.put(feed, feedPad);
            }
            TaobaoLayoutGuard.ownPaddingBottom(feed,
                    feedPad.intValue() - cartWant.intValue(), feedPad.intValue());
            if (Math.abs(feed.getPaddingBottom() - feedPad.intValue()) >= 2) {
                feed.setPadding(feed.getPaddingLeft(), feed.getPaddingTop(),
                        feed.getPaddingRight(), feedPad.intValue());
                forceFeedLayout(feed, TB_FEED_H.get(feed) == null
                        ? feed.getHeight() : TB_FEED_H.get(feed).intValue());
            }
            if (feed instanceof ViewGroup) {
                ViewGroup fg = (ViewGroup) feed;
                if (fg.getClipToPadding()) fg.setClipToPadding(false);
            }
            // feed 背景同样不刷它自己的下 padding 带，否则延伸段还是整块白。
            insetBackground(feed, cartWant.intValue());
        }
        guardFeed(feed);
        // 祖先裁剪放开到 decor，多出来的那一段才画得出来（旧版只放 8 层，
        // Weex 层级深时延伸段仍被裁掉，Dock 后还是底色带）。
        ViewParent up = feed.getParent();
        // 结算栏底边线（窗口坐标）：这条线以下不许任何一层刷背景色，
        // 否则白带又和结算栏连成一片。feed 到购物车根之间的祖先层
        // 背景一律内缩到这条线为止；购物车根以上是整页容器，不碰。
        Integer origB2 = TB_CART_ORIG_BOTTOM.get(cart);
        int bandTopY = cartWant == null || origB2 == null ? Integer.MAX_VALUE
                : origB2.intValue() - cartWant.intValue();
        // 结算底边线以下不许任何层刷底色：feed 祖先、购物车根以上的整页容器、
        // 购物车直接子层（Weex 容器白底）背景一律内缩到该线为止，线以上原样；
        // 内缩过的层登记，切走购物车还原，不把其它页签底色弄没。
        // 内容由 feed 延伸到屏底铺满，Dock 后透真内容不是底色带。
        ArrayList<View> insetViews = TB_INSET_VIEWS.get(act);
        if (insetViews == null) {
            insetViews = new ArrayList<View>();
            TB_INSET_VIEWS.put(act, insetViews);
        }
        while (up instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) up;
            try {
                if (g.getClipChildren()) g.setClipChildren(false);
                if (g.getClipToPadding()) g.setClipToPadding(false);
                if (g != cart && bandTopY != Integer.MAX_VALUE) {
                    int[] gl = new int[2];
                    g.getLocationInWindow(gl);
                    int inset = gl[1] + g.getHeight() - bandTopY;
                    if (inset > 0 && inset < g.getHeight()) {
                        insetBackground(g, inset);
                        if (!insetViews.contains(g)) insetViews.add(g);
                    }
                }
            } catch (Throwable ignored) {
            }
            if (g == decor) break;
            up = g.getParent();
        }
        if (cart instanceof ViewGroup && bandTopY != Integer.MAX_VALUE) {
            ViewGroup cg2 = (ViewGroup) cart;
            for (int i = 0; i < cg2.getChildCount(); i++) {
                View child = cg2.getChildAt(i);
                try {
                    if (child == feed || child.getWidth() < cartW * 0.8f) continue;
                    int[] chl = new int[2];
                    child.getLocationInWindow(chl);
                    int inset = chl[1] + child.getHeight() - bandTopY;
                    if (inset > 0 && inset < child.getHeight()) {
                        insetBackground(child, inset);
                        if (!insetViews.contains(child)) insetViews.add(child);
                    }
                } catch (Throwable ignored) {
                }
            }
        }
        diag(act, bar, origBarH);
    }

    /** 结算文字实际底边诊断：下轮日志核对结算栏是否真停在目标线。 */
    private static String settleTextDiag(View cart) {
        // 只在诊断行到期时扫（5 秒一次），不给每拍加全树扫。
        if (android.os.SystemClock.uptimeMillis() - TB_DIAG_LAST < 5000L) return "";
        try {
            ArrayList<View> stack = new ArrayList<View>();
            stack.add(cart);
            int visited = 0;
            while (!stack.isEmpty() && visited++ < 1500) {
                View v = stack.remove(stack.size() - 1);
                if (v instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) v;
                    for (int i = 0; i < g.getChildCount(); i++) stack.add(g.getChildAt(i));
                }
                if (v instanceof android.widget.TextView && v.isShown()) {
                    CharSequence cs = ((android.widget.TextView) v).getText();
                    if (cs != null && cs.toString().contains("结算")) {
                        int[] loc = new int[2];
                        v.getLocationInWindow(loc);
                        return " 结算文字底=" + (loc[1] + v.getHeight());
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return " 结算文字未认到";
    }

    /** feed 同帧强制布局到延伸高度，绘制前生效。 */
    private static void forceFeedLayout(View feed, int desiredH) {
        try {
            if (feed.getWidth() <= 0 || desiredH <= 0) return;
            feed.measure(View.MeasureSpec.makeMeasureSpec(feed.getWidth(), View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(desiredH, View.MeasureSpec.EXACTLY));
            feed.layout(feed.getLeft(), feed.getTop(),
                    feed.getRight(), feed.getTop() + desiredH);
        } catch (Throwable ignored) {
        }
    }

    /** feed 守卫：Weex 重排刷回高度/内边距时绘制前写回并同帧布局，不先缩一帧再跳。 */
    private static void guardFeed(final View feed) {
        if (TB_FEED_GUARDED.containsKey(feed)) return;
        TB_FEED_GUARDED.put(feed, Boolean.TRUE);
        try {
            feed.getViewTreeObserver().addOnPreDrawListener(
                    new android.view.ViewTreeObserver.OnPreDrawListener() {
                        @Override public boolean onPreDraw() {
                            if (!feed.isAttachedToWindow()) return true;
                            Integer h = TB_FEED_H.get(feed);
                            Integer pad = TB_FEED_PAD.get(feed);
                            boolean dirty = false;
                            try {
                                ViewGroup.LayoutParams lp = feed.getLayoutParams();
                                if (h != null && lp != null
                                        && Math.abs(lp.height - h.intValue()) >= 8) {
                                    lp.height = h.intValue();
                                    feed.setLayoutParams(lp);
                                    dirty = true;
                                }
                            } catch (Throwable ignored) {
                            }
                            if (pad != null
                                    && Math.abs(feed.getPaddingBottom() - pad.intValue()) >= 2) {
                                feed.setPadding(feed.getPaddingLeft(), feed.getPaddingTop(),
                                        feed.getPaddingRight(), pad.intValue());
                                dirty = true;
                            }
                            if (dirty && h != null) forceFeedLayout(feed, h.intValue());
                            return true;
                        }
                    });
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

    /** 购物车内边距守卫：Weex 重排把 paddingBottom 刷回原值时，布局回调里同帧写回。 */
    private static void guardCart(final View cart) {
        if (TB_CART_GUARDED.containsKey(cart)) return;
        TB_CART_GUARDED.put(cart, Boolean.TRUE);
        try {
            cart.getViewTreeObserver().addOnPreDrawListener(
                    new android.view.ViewTreeObserver.OnPreDrawListener() {
                        @Override public boolean onPreDraw() {
                            Integer wantH = TB_CART_DESIRED_H.get(cart);
                            if (wantH != null && cart.isAttachedToWindow()
                                    && applyCartHeight(cart, wantH.intValue())) {
                                forceLayout(cart);
                            }
                            return true;
                        }
                    });
        } catch (Throwable ignored) {
        }
        cart.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override
            public void onLayoutChange(View v, int l, int t, int r, int b,
                                       int ol, int ot, int orr, int ob) {
                Integer wantH = TB_CART_DESIRED_H.get(v);
                if (wantH == null) return;
                if (applyCartHeight(v, wantH.intValue())) forceLayout(v);
            }
        });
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
        // 位置那路只作兜底。旧法两路取 min：购物车缩视口把底栏连带拉
        // 上去，bandTop 跟着上移、min 跟着走，视口越缩越小正反馈砍掉
        // 半个窗口（2026-12-20 14:39 日志原生栏 2525→2031→1368→1589，
        // Dock 跑屏幕中间、下面黑一片）。visibleTop 量偏（不在屏底
        // 一带）才退回 bandTop。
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

    /** 背景内缩：原背景只画到内容盒底边，下 padding 带不刷色，透延伸内容。 */
    private static void insetBackground(View v, int bottomInset) {
        try {
            if (v == null || bottomInset <= 0) return;
            Drawable cur = v.getBackground();
            if (cur == null) return;
            Drawable ours = TB_BG_OURS.get(v);
            if (cur == ours) {
                // 已是我们的内缩版：内缩量没变不重包，防逐趟换背景触发重排。
                Integer prev = TB_BG_INSET.get(v);
                if (prev != null && prev.intValue() == bottomInset) return;
            } else {
                // 宿主换了背景：以新背景为原图重新内缩。
                TB_BG_ORIG.put(v, cur);
            }
            Drawable orig = TB_BG_ORIG.get(v);
            if (orig == null) return;
            InsetDrawable wrapped = new InsetDrawable(orig, 0, 0, 0, bottomInset);
            TB_BG_OURS.put(v, wrapped);
            TB_BG_INSET.put(v, bottomInset);
            v.setBackground(wrapped);
        } catch (Throwable ignored) {
        }
    }

    private static void restoreBackground(View v) {
        try {
            if (v == null) return;
            Drawable orig = TB_BG_ORIG.remove(v);
            TB_BG_OURS.remove(v);
            TB_BG_INSET.remove(v);
            if (orig != null && v.getBackground() != orig) v.setBackground(orig);
        } catch (Throwable ignored) {
        }
    }

    private static void restoreCartPadding(Activity act) {
        try {
            View cart = TB_CART.get(act);
            if (cart == null) return;
            TaobaoLayoutGuard.release(cart, TaobaoLayoutGuard.PADDING_BOTTOM);
            int[] base = TB_CART_PAD.get(cart);
            if (base != null && cart.getPaddingBottom() != base[3]) {
                cart.setPadding(base[0], base[1], base[2], base[3]);
                cart.requestLayout();
            }
            TB_CART_WANT.remove(cart);
            TB_CART_DESIRED.remove(cart);
            TB_CART_DESIRED_H.remove(cart);
            Integer origH = TB_CART_ORIG_H.remove(cart);
            TB_CART_ORIG_BOTTOM.remove(cart);
            Integer origMargin = TB_CART_ORIG_MARGIN.remove(cart);
            int[] lpOrig = TB_CART_LP_ORIG.remove(cart);
            if (origH != null || lpOrig != null) {
                ViewGroup.LayoutParams lp = cart.getLayoutParams();
                if (lp != null) {
                    if (origH != null) lp.height = origH.intValue();
                    // 顶锚定还原：gravity/topMargin 回宿主原值。
                    if (lpOrig != null
                            && lp instanceof android.widget.FrameLayout.LayoutParams) {
                        android.widget.FrameLayout.LayoutParams flp =
                                (android.widget.FrameLayout.LayoutParams) lp;
                        flp.topMargin = lpOrig[0];
                        flp.gravity = lpOrig[1];
                    } else if (lpOrig != null
                            && lp instanceof android.widget.RelativeLayout.LayoutParams) {
                        android.widget.RelativeLayout.LayoutParams rlp =
                                (android.widget.RelativeLayout.LayoutParams) lp;
                        rlp.topMargin = lpOrig[0];
                        if (lpOrig.length > 3) {
                            if (lpOrig[1] != 0) {
                                rlp.addRule(android.widget.RelativeLayout
                                        .ALIGN_PARENT_BOTTOM, lpOrig[1]);
                            } else {
                                rlp.removeRule(android.widget.RelativeLayout
                                        .ALIGN_PARENT_BOTTOM);
                            }
                            if (lpOrig[3] != 0) {
                                rlp.addRule(android.widget.RelativeLayout
                                        .ALIGN_PARENT_TOP, lpOrig[3]);
                            } else {
                                rlp.removeRule(android.widget.RelativeLayout
                                        .ALIGN_PARENT_TOP);
                            }
                        }
                    } else if (lpOrig != null
                            && lp instanceof ViewGroup.MarginLayoutParams) {
                        ((ViewGroup.MarginLayoutParams) lp).topMargin =
                                lpOrig[0];
                    }
                    if (origMargin != null
                            && lp instanceof ViewGroup.MarginLayoutParams) {
                        ((ViewGroup.MarginLayoutParams) lp).bottomMargin =
                                origMargin.intValue();
                    }
                    cart.setLayoutParams(lp);
                    cart.requestLayout();
                }
            }
            ArrayList<View> insetViews = TB_INSET_VIEWS.remove(act);
            if (insetViews != null) {
                for (View v : insetViews) restoreBackground(v);
            }
            restoreBackground(cart);
            View feed = TB_FEED.get(act);
            if (feed != null) restoreBackground(feed);
        } catch (Throwable ignored) {
        }
    }

    private static View biggestScroller(ViewGroup root, int rootW) {
        View best = null;
        int bestH = 0;
        View wideBest = null;
        int wideBestH = 0;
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
            // Weex feed 未必带 scroll/recycler 类名：宽幅高层兜底候选，
            // 滚动类认不到时用它延伸铺底，好过整块白带。
            if (v instanceof ViewGroup && v.getWidth() >= rootW * 0.8f
                    && v.getHeight() > wideBestH
                    && ((ViewGroup) v).getChildCount() >= 2) {
                wideBest = v;
                wideBestH = v.getHeight();
            }
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) stack.add(g.getChildAt(i));
            }
        }
        return best != null ? best : wideBest;
    }

    /** 结算底边线以下不刷背景：购物车祖先链（到 decor）+ 宽子层背景内缩。 */
    private static void insetBandBackgrounds(Activity act, View cart, View decor, int cartW) {
        try {
            Integer origB = TB_CART_ORIG_BOTTOM.get(cart);
            Integer cartWant = TB_CART_DESIRED.get(cart);
            if (origB == null || cartWant == null || cartWant.intValue() <= 0) return;
            int bandTopY = origB.intValue() - cartWant.intValue();
            ArrayList<View> insetViews = TB_INSET_VIEWS.get(act);
            if (insetViews == null) {
                insetViews = new ArrayList<View>();
                TB_INSET_VIEWS.put(act, insetViews);
            }
            ViewParent up = cart.getParent();
            while (up instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) up;
                try {
                    if (g.getClipChildren()) g.setClipChildren(false);
                    if (g.getClipToPadding()) g.setClipToPadding(false);
                    int[] gl = new int[2];
                    g.getLocationInWindow(gl);
                    int inset = gl[1] + g.getHeight() - bandTopY;
                    if (inset > 0 && inset < g.getHeight()) {
                        insetBackground(g, inset);
                        if (!insetViews.contains(g)) insetViews.add(g);
                    }
                } catch (Throwable ignored) {
                }
                if (g == decor) break;
                up = g.getParent();
            }
            if (cart instanceof ViewGroup) {
                ViewGroup cg = (ViewGroup) cart;
                if (cg.getClipChildren()) cg.setClipChildren(false);
                for (int i = 0; i < cg.getChildCount(); i++) {
                    View child = cg.getChildAt(i);
                    try {
                        if (child.getWidth() < cartW * 0.8f) continue;
                        int[] chl = new int[2];
                        child.getLocationInWindow(chl);
                        int inset = chl[1] + child.getHeight() - bandTopY;
                        if (inset > 0 && inset < child.getHeight()) {
                            insetBackground(child, inset);
                            if (!insetViews.contains(child)) insetViews.add(child);
                        }
                    } catch (Throwable ignored) {
                    }
                }
            }
        } catch (Throwable ignored) {
        }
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
