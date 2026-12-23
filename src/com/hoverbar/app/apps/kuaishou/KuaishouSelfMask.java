package com.hoverbar.app.apps.kuaishou;
// 平台层拆分回归分类（2026-12-17 用户定）：SelfMask 的Kuaishou自家一份，只服务本家；liquid 纯显示件不动。

import com.hoverbar.app.Glass;

import android.view.View;
import java.util.WeakHashMap;

/**
 * 本模块自己施加的 alpha 遮罩登记表。
 *
 * 背景（0.5.6 实测日志）：玻璃显示时会把原生底栏整条 alpha 归零，清理底部渐变压暗层时
 * 也会把若干装饰层 alpha 归零。可是「原生底栏该不该显示」这条判据又去读 alpha ——
 * 读到的正是我们自己写进去的 0，于是判成「宿主把底栏藏了」，把玻璃收起来；玻璃一收，
 * alpha 还原成 1，下一帧又判可见，玻璃再出来……
 *
 * 结果就是日志里那 68 次「底栏隐藏」+ 53 次「底栏恢复显示」的来回抖，用户看到的是
 * 「Dock 出来一下立马消失」「评论区返回以后不回来」。
 *
 * 处理办法：凡是本模块为了给玻璃让位而改的 alpha，都在这里记下原值；判可见性的时候用
 * 原值参与计算，绝不再把自己的改动当成宿主的意图。
 */
public final class KuaishouSelfMask {

    private static final WeakHashMap<View, Float> ORIGINAL = new WeakHashMap<View, Float>();
    /** 被我们摘掉背景的容器：只摘底色，子 View 照常画（底栏外层、导航栏那条占位层用这个）。 */
    private static final WeakHashMap<View, android.graphics.drawable.Drawable> ORIGINAL_BG =
            new WeakHashMap<View, android.graphics.drawable.Drawable>();
    /** 同一批容器被我们摘掉的前景 drawable（那条色带常常画在前景上）。 */
    private static final WeakHashMap<View, android.graphics.drawable.Drawable> ORIGINAL_FG =
            new WeakHashMap<View, android.graphics.drawable.Drawable>();
    /** 每一层被宿主「刷回底色」的统计：{连击次数, 窗口起点, 停手截止, 上一次我们摘掉的时刻}。 */
    private static final WeakHashMap<View, long[]> REHITS = new WeakHashMap<View, long[]>();
    /**
     * 认输名单：这一层在每帧把底色刷回来，我们摘一次它刷一次 → 屏幕上就是一直闪。
     *
     * 拼多多「点我领券」那一页从 0.1.2x 报到现在就是这个：以前停手 8 秒再接着摘，
     * 于是闪停了 8 秒又来一轮，用户看到的还是「一直闪」。现在一旦判定它在逐帧刷，
     * 就直接把它从名单里摘掉、这一页再也不碰它（宁可那一层底色留着，也不再闪）。
     */
    private static final WeakHashMap<View, Boolean> GIVE_UP = new WeakHashMap<View, Boolean>();

    /**
     * 被我们「整条压成透明」的层（宿主每帧刷回底色的那些）。
     *
     * 这些层不走摘背景那条路，改压 alpha，所以每轮要看一眼有没有被宿主改回来。
     */
    private static final WeakHashMap<View, Boolean> ALPHA_KILLED = new WeakHashMap<View, Boolean>();

    /** 商城领券条整棵保护名单（2026-12-20 真机 0.2.54 抬高仍透明）：
     *  abd7783 只在抬高处 restoreBackground，但绘制前 bandWrappers 直摘、
     *  enforceFrame、reclear 三条路只有评论闸没有领券闸，还原完下一帧
     *  又被摘，且直摘不记原值、之后 restore 无原值可还（日志本体bg=0）。
     *  认到领券条就把本体+子树+等高背板祖先登记保护，摘背景/压 alpha
     *  所有入口同闸放行并救援还原，参考淘宝领券横条中央闸。 */
    private static final WeakHashMap<View, Boolean> COUPON_PROTECTED =
            new WeakHashMap<View, Boolean>();

    public static boolean isCouponProtected(View v) {
        if (v == null) return false;
        synchronized (COUPON_PROTECTED) {
            if (COUPON_PROTECTED.containsKey(v)) return true;
        }
        return isCouponStrip(v);
    }

    /** 登记领券条整棵并救援：注销摘背景/压 alpha 登记、还原原值。 */
    public static void protectCouponTree(View strip) {
        if (strip == null) return;
        java.util.ArrayDeque<View> q = new java.util.ArrayDeque<View>();
        q.add(strip);
        int budget = 400;
        while (!q.isEmpty() && budget-- > 0) {
            View cur = q.poll();
            synchronized (COUPON_PROTECTED) { COUPON_PROTECTED.put(cur, Boolean.TRUE); }
            restoreBackground(cur);
            synchronized (ALPHA_KILLED) { ALPHA_KILLED.remove(cur); }
            restore(cur);
            if (cur instanceof android.view.ViewGroup) {
                android.view.ViewGroup g = (android.view.ViewGroup) cur;
                for (int i = 0; i < g.getChildCount(); i++) q.add(g.getChildAt(i));
            }
        }
    }

    public static void protectCouponView(View v) {
        if (v == null) return;
        synchronized (COUPON_PROTECTED) { COUPON_PROTECTED.put(v, Boolean.TRUE); }
        restoreBackground(v);
        synchronized (ALPHA_KILLED) { ALPHA_KILLED.remove(v); }
        restore(v);
    }

    /** 绘制前拦截用的复用缓冲区（每帧都跑，不能每帧 new 列表）。 */
    private static final java.util.ArrayList<View> FRAME_BG = new java.util.ArrayList<View>();
    private static final java.util.ArrayList<View> FRAME_ALPHA = new java.util.ArrayList<View>();

    /** 已经打过日志的层（同一层别每 200ms 重复打一行）。 */
    private static final java.util.ArrayList<View> quitLogged = new java.util.ArrayList<View>();

    /** 已经打过「逐帧守住了」这行日志的窗口根（一个窗口一行就够）。 */
    private static final java.util.WeakHashMap<View, Boolean> GUARD_LOGGED =
            new java.util.WeakHashMap<View, Boolean>();

    /** stripGuard 的帧计数（每两帧跑一次）。 */
    private static int GUARD_FRAME = 0;

    /**
     * 每帧绘制之前跑一遍：把宿主刚刚刷回来的底色 / alpha 再压回去。
     *
     * 200ms 轮询只能「发现」，拦不住「刷回 -> 画出来」这一帧 —— 拼多多领券页一直闪、
     * 小红书 / 番茄 / 阿里云盘那条底色清了又回来，根子都在这里：宿主在 draw / onLayout
     * 里把 background 重新设一遍，我们要等下一轮轮询才摘，中间那些帧已经画到屏幕上了。
     *
     * 挂在 onPreDraw 上就简单了：这一帧还没画，先摘 / 先压，画出来就是干净的；
     * 宿主下一帧再刷回来也无所谓，下一帧还在同一个位置压住。全程不闪。
     */
    public static void enforceFrame() {
        try {
            if (!com.hoverbar.app.BgWriteHook.installed())
            synchronized (FRAME_BG) {
                FRAME_BG.clear();
                synchronized (ORIGINAL_BG) {
                    if (!ORIGINAL_BG.isEmpty()) FRAME_BG.addAll(ORIGINAL_BG.keySet());
                }
                for (int i = 0, n = FRAME_BG.size(); i < n; i++) {
                    View v = FRAME_BG.get(i);
                    try {
                        if (v == null || !v.isAttachedToWindow()) continue;
                        // 评论输入层误登记救援：注销并还原原背景，
                        // 不许逐帧守卫把输入框底色一直摘着。
                        if (isCommentInputLayer(v)) { restoreBackground(v); continue; }
                        if (isCouponProtected(v)) { restoreBackground(v); continue; }
                        if (v.getBackground() != null) v.setBackground(null);
                        if (v.getForeground() != null) v.setForeground(null);
                    } catch (Throwable ignored) {
                    }
                }
                FRAME_BG.clear();
            }
            synchronized (FRAME_ALPHA) {
                FRAME_ALPHA.clear();
                synchronized (ORIGINAL) {
                    if (!ORIGINAL.isEmpty()) FRAME_ALPHA.addAll(ORIGINAL.keySet());
                }
                synchronized (ALPHA_KILLED) {
                    if (!ALPHA_KILLED.isEmpty()) FRAME_ALPHA.addAll(ALPHA_KILLED.keySet());
                }
                for (int i = 0, n = FRAME_ALPHA.size(); i < n; i++) {
                    View v = FRAME_ALPHA.get(i);
                    try {
                        if (v == null || !v.isAttachedToWindow()) continue;
                        if (isCouponProtected(v)) {
                            synchronized (ALPHA_KILLED) { ALPHA_KILLED.remove(v); }
                            restore(v);
                            continue;
                        }
                        if (isCommentInputLayer(v)) {
                            synchronized (ALPHA_KILLED) { ALPHA_KILLED.remove(v); }
                            restore(v);
                            Glass.warnOnce("ks-comment-rescue",
                                    "SelfMask:评论输入层误压已救援还原（"
                                            + v.getClass().getSimpleName() + "）");
                            continue;
                        }
                        if (v.getAlpha() > 0.01f) v.setAlpha(0f);
                    } catch (Throwable ignored) {
                    }
                }
                FRAME_ALPHA.clear();
            }
        } catch (Throwable ignored) {
        }
    }

    /** 这层看起来是「整宽的一条」（底栏 / 色带 / 细线），压 alpha 不会带走内容。 */
    private static boolean looksLikeStrip(View v) {
        try {
            if (v == null) return false;
            View root = v.getRootView();
            int sw = root == null ? 0 : root.getWidth();
            int sh = root == null ? 0 : root.getHeight();
            int w = v.getWidth();
            int h = v.getHeight();
            if (sw <= 0 || sh <= 0 || w <= 0 || h <= 0) return false;
            return w >= sw * 0.55f && h <= sh * 0.25f;
        } catch (Throwable t) {
            return false;
        }
    }


    private KuaishouSelfMask() {
    }

    /**
     * 商城领券条（领190元…立即领取）原生是不透明的（用户 2026-12-18
     * 截图纠正）：此前 liftCouponStrip 把横条本体连同矮祖先一起
     * guardBackground 摘背景，横条变透明、文字直接压在商品图上。
     * 按领券语义+整宽矮条认本体，摘背景/压 alpha 三条路一律放行
     * 并还原已摘的；比横条高出一截的包装层不在保护内（那层白底
     * 才是 Dock 后白带来源，照摘）。
     */
    public static boolean hasCouponText(View v) {
        try {
            java.util.ArrayDeque<View> q = new java.util.ArrayDeque<View>();
            q.add(v);
            int budget = 200;
            while (!q.isEmpty() && budget-- > 0) {
                View cur = q.poll();
                CharSequence t = null;
                if (cur instanceof android.widget.TextView) {
                    t = ((android.widget.TextView) cur).getText();
                }
                if (t == null) t = cur.getContentDescription();
                if (t != null) {
                    String s = t.toString();
                    if (s.contains("立即领取") || s.contains("消费券")
                            || s.contains("优惠券") || s.contains("领券")
                            || (s.contains("领") && s.contains("元"))) return true;
                }
                if (cur instanceof android.view.ViewGroup) {
                    android.view.ViewGroup g = (android.view.ViewGroup) cur;
                    for (int i = 0; i < g.getChildCount(); i++) q.add(g.getChildAt(i));
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    /**
     * 评论输入层（2026-12-20 用户对照图：同一评论区一张有输入框、
     * 一张没有；日志 13:27:23/13:39:44 两次「底栏伴生层压掉
     * CommentBottomEditorRelativeLayout 1208x125」实锤）。
     * 输入框正贴屏底、整宽、矮、无背景，几何上和原生底栏伴生层
     * 一模一样，wipeBand 整条清扫把它和装它的 FrameLayout/
     * LinearLayout 一起 alpha 压 0，逐帧守卫再守住不让回来——
     * 有时落在带外/没走 wipeBand 那轮就正常，所以「有时消失」。
     * 认法：自己或祖先是评论编辑/表情条类名，或矮容器子树里装着
     * EditText/评论编辑层。原生底栏里永远没有输入框，误伤面为零；
     * 高容器（整块评论面板）不算，底色清扫照常。
     */
    public static boolean isCommentInputLayer(View v) {
        try {
            if (v == null) return false;
            if (v instanceof android.widget.EditText) return true;
            String cn = v.getClass().getSimpleName();
            if (cn.contains("CommentBottomEditor") || cn.contains("CommentEditor")
                    || cn.contains("EmojiQuickSend")) return true;
            android.view.ViewParent par = v.getParent();
            int guard = 0;
            while (par instanceof View && guard++ < 8) {
                String pn = par.getClass().getSimpleName();
                if (pn.contains("CommentBottomEditor") || pn.contains("CommentEditor")
                        || pn.contains("EmojiQuickSend")) return true;
                par = ((View) par).getParent();
            }
            if (!(v instanceof android.view.ViewGroup)) return false;
            View root = v.getRootView();
            int rh = root == null ? 0 : root.getHeight();
            if (rh > 0 && v.getHeight() > rh * 0.30f) return false;
            java.util.ArrayDeque<View> q = new java.util.ArrayDeque<View>();
            q.add(v);
            int budget = 160;
            while (!q.isEmpty() && budget-- > 0) {
                View cur = q.poll();
                if (cur != v) {
                    if (cur instanceof android.widget.EditText) return true;
                    String sn = cur.getClass().getSimpleName();
                    if (sn.contains("CommentBottomEditor") || sn.contains("CommentEditor")
                            || sn.contains("EmojiQuickSend")) return true;
                }
                if (cur instanceof android.view.ViewGroup) {
                    android.view.ViewGroup g = (android.view.ViewGroup) cur;
                    for (int i = 0; i < g.getChildCount(); i++) q.add(g.getChildAt(i));
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    public static boolean isCouponStrip(View v) {
        try {
            if (v == null || v.getWidth() <= 0) return false;
            float d = v.getResources().getDisplayMetrics().density;
            View root = v.getRootView();
            int sw = root == null ? 0 : root.getWidth();
            if (sw <= 0 || v.getWidth() < sw * 0.8f) return false;
            if (v.getHeight() < 24f * d || v.getHeight() > 110f * d) return false;
            return hasCouponText(v);
        } catch (Throwable ignored) {
            return false;
        }
    }

    /**
     * 只把背景下掉，不动 alpha、不动子 View。
     *
     * 底栏外层这种容器如果整层 alpha 归零，里面的东西会一起没掉；
     * 而它露在外面的其实只是那一块底色 —— 摘背景才是对症的。
     */
    public static void clearBackground(View v) {
        if (v == null) return;
        if (isCouponProtected(v)) { restoreBackground(v); return; }
        // 评论输入层不摘背景：摘了输入框变透明压在评论列表上，
        // 已摘的当场还原（见 isCommentInputLayer）。
        if (isCommentInputLayer(v)) { restoreBackground(v); return; }
        synchronized (GIVE_UP) {
            if (GIVE_UP.containsKey(v)) return;
        }
        try {
            // 0.1.54：已经干净就一个字节都别动。
            //
            // setBackground(null) 是**无条件**的 setter：drawable 本来就是 null 时它照样
            // 走到 updateDrawable → invalidate(true) → requestLayout()。这条函数在轮询里
            // 每 200ms 对底栏 / 外层 / 同框兄弟各调一次，等于一直把宿主这一支标脏重绘 ——
            // 拼多多「点我领券」那种整页闪、别家底栏偶尔颤一下，有很大一部分是这一条自己
            // 造成的（宿主每次重排都会把底栏一起重新画一遍）。
            // 现在先看有没有东西可摘，没有就直接返回，宿主那边一帧都不会被打断。
            if (v.getBackground() == null && v.getForeground() == null) return;
            synchronized (ORIGINAL_BG) {
                if (!ORIGINAL_BG.containsKey(v)) {
                    ORIGINAL_BG.put(v, v.getBackground());
                    ORIGINAL_FG.put(v, v.getForeground());
                }
            }
            // 底色和前景色一起摘：很多宿主把那条色带做成 View 的背景或前景 drawable
            // （前景常是渐变 / 遮罩），只摘背景会留下一条。
            v.setBackground(null);
            v.setForeground(null);
        } catch (Throwable ignored) {
        }
    }

    /**
     * 登记逐帧守卫（丝目/电信专用）：与 clearBackground 的区别是
     * 当下没底色也登记。clearBackground 见 bg/fg 皆空直接返回、不进
     * 登记表，宿主之后（切 tab/重刷）才把底色写上时 enforceFrame
     * 压不住，只能等轮询摘——用户看到的就是「没有底色、立马又
     * 出来底色」闪现（丝目 2026-12-17 11:58 日志：切到选中格=2
     * 同秒整宽 View 1280x156 才被轮询摘掉）。登记后宿主写回的
     * 底色在绘制前同一帧被摘，不上屏。原值记账同 clearBackground，
     * 还原走 restoreBackground。
     */
    public static void guardBackground(View v) {
        if (v == null) return;
        if (isCouponProtected(v)) { restoreBackground(v); return; }
        if (isCommentInputLayer(v)) { restoreBackground(v); return; }
        synchronized (GIVE_UP) {
            if (GIVE_UP.containsKey(v)) return;
        }
        try {
            synchronized (ORIGINAL_BG) {
                if (!ORIGINAL_BG.containsKey(v)) {
                    ORIGINAL_BG.put(v, v.getBackground());
                    ORIGINAL_FG.put(v, v.getForeground());
                }
            }
            if (v.getBackground() != null) v.setBackground(null);
            if (v.getForeground() != null) v.setForeground(null);
        } catch (Throwable ignored) {
        }
    }

    /**
     * 宿主把我们摘掉的底色又写回来了 —— 再摘一次。
     *
     * 淘宝 / 闲鱼 / 拼多多 / 得物 / 贴吧 换页（个人中心、领券、聊天、视频）时会把底栏那层
     * 容器的背景重新设一遍，我们只在页面切换那一瞬间摘过一次，之后那一层又变成不透明，
     * 用户看到的就是「底栏没有透明」。轮询里每轮补一刀，代价只有几次 getBackground。
     */
    /**
     * onlyOwnBar 宿主（抖音/Instagram）里、挂在滚动列表里的层 = 页面内容
     * （IG 首页帖子下方的点赞/评论/简介），不是底色条。万一哪条路径把它
     * 登记进了摘背景/压 alpha 名单，宿主重绑刷回背景时绝不能按「逐帧刷
     * 底色」改压 alpha——那就是整块内容被删。救援：注销登记、还原 alpha，
     * 宿主自己的 drawable 原样留着。别的宿主不走这条（它们的底色条确实
     * 可能挂在列表里，照旧处理）。
     */
    private static boolean scrollingContentToRescue(View v) {
        try {
            if (v == null || v.getContext() == null) return false;
            if (!new KuaishouAdapter().onlyOwnBar()) return false;
            View cur = v;
            int guard = 0;
            while (cur != null && guard++ < 12) {
                String cn = cur.getClass().getName().toLowerCase(java.util.Locale.ROOT);
                if (cn.contains("recyclerview") || cn.contains("listview")
                        || cn.contains("gridview") || cn.contains("scrollview")
                        || cn.contains("nestedscroll")) {
                    return true;
                }
                android.view.ViewParent par = cur.getParent();
                cur = par instanceof View ? (View) par : null;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    public static void reclearBackgrounds() {
        // 先看「已经压成透明」的那几层有没有被宿主改回来（有的宿主换页时会 setAlpha(1)）。
        synchronized (ALPHA_KILLED) {
            for (View v : new java.util.ArrayList<View>(ALPHA_KILLED.keySet())) {
                try {
                    if (!v.isAttachedToWindow()) {
                        ALPHA_KILLED.remove(v);
                        continue;
                    }
                    if (isCouponProtected(v)) {
                        ALPHA_KILLED.remove(v);
                        restore(v);
                        continue;
                    }
                    if (isCommentInputLayer(v)) {
                        ALPHA_KILLED.remove(v);
                        restore(v);
                        continue;
                    }
                    if (scrollingContentToRescue(v)) {
                        ALPHA_KILLED.remove(v);
                        restore(v);
                        Glass.log("SelfMask:滚动内容误登记已救援还原（"
                                + v.getClass().getSimpleName() + "）");
                        continue;
                    }
                    if (v.getAlpha() > 0.02f) v.setAlpha(0f);
                } catch (Throwable ignored) {
                }
            }
        }
        synchronized (ORIGINAL_BG) {
            long now = android.os.SystemClock.uptimeMillis();
            for (View v : new java.util.ArrayList<View>(ORIGINAL_BG.keySet())) {
                try {
                    if (isCouponProtected(v)) {
                        restoreBackground(v);
                        continue;
                    }
                    if (scrollingContentToRescue(v)) {
                        // 内容层误登记：注销名单，宿主刷回的 drawable 不动，
                        // 更不许走到下面「改压 alpha」那一步删掉整块内容。
                        ORIGINAL_BG.remove(v);
                        ORIGINAL_FG.remove(v);
                        REHITS.remove(v);
                        Glass.log("SelfMask:滚动内容误登记已注销（"
                                + v.getClass().getSimpleName() + "）");
                        continue;
                    }
                    boolean reset = v.getBackground() != null || v.getForeground() != null;
                    if (!reset) continue;
                    // 宿主每帧把底色刷回来、我们又每 200ms 摘一次 —— 那一层就会变成
                    // 「亮一下暗一下」的闪（拼多多领券页报的「一直闪」就是这么来的）。
                    //
                    // 判断「是不是逐帧在刷」只看一件事：**我们刚摘完，它多快又回来了**。
                    //   · 紧接着（1.5 秒内）就回来 = 它自己在 draw / onLayout 里每帧重设 → 认输
                    //   · 隔了很久才回来 = 宿主换页时重设一次，属于正常，再摘一次就好
                    // 认输的层从名单里摘掉，这一页再也不碰 —— 闪一次就停，不会 8 秒后又来一轮。
                    long[] st = REHITS.get(v);
                    if (st == null) {
                        st = new long[]{0L, now, 0L, 0L};
                        REHITS.put(v, st);
                    }
                    boolean instant = st[3] > 0L && now - st[3] < 1500L;
                    st[0] = instant ? st[0] + 1L : 0L;
                    if (st[0] >= 2L) {
                        // 0.1.41：以前这里是「认输」—— 这一层从此再也不摘，底色就留在屏幕上
                        // （小红书 / 番茄 / 阿里云盘报的「底色还是有」就是它）。
                        // 现在不认输：整宽的一条继续留在名单里、改成压 alpha，其余交给
                        // 绘制前那一刀压住 —— 每一帧画之前都是干净的，屏幕上看不到闪。
                        st[0] = 0L;
                        boolean strip = looksLikeStrip(v);
                        if (strip) {
                            if (v.getBackground() != null) v.setBackground(null);
                            if (v.getForeground() != null) v.setForeground(null);
                            mask(v);
                            synchronized (ALPHA_KILLED) { ALPHA_KILLED.put(v, Boolean.TRUE); }
                        }
                        st[3] = now;
                        if (!quitLogged.contains(v)) {
                            quitLogged.add(v);
                            Glass.log(strip
                                    ? "SelfMask:这一层每帧刷回底色，改压透明（不闪了）（"
                                        + v.getClass().getSimpleName() + "）"
                                    : "SelfMask:这一层每帧刷回底色，改成绘制前压住（"
                                        + v.getClass().getSimpleName() + "）");
                        }
                        continue;
                    }
                    st[3] = now;
                    if (v.getBackground() != null) {
                        v.setBackground(null);
                    }
                    if (v.getForeground() != null) {
                        v.setForeground(null);
                    }
                } catch (Throwable ignored) {
                }
            }
        }
    }

    /**
     * 每一帧绘制前扫一遍「底栏那一条里的整宽薄叶子层」，有底色就摘掉并登记。
     *
     * 为什么要在每帧做：这几家（番茄 / 闲鱼 / 拼多多 / 阿里云盘 / 快手 / 抖音消息页）的
     * 那条底色不是「同一层被刷回来」，而是**宿主每隔一两秒把那一层重新 new 一个**。
     * 新实例不在登记表里，600ms / 1.8s 的轮询永远比它慢半拍 —— 用户看到的就是
     * 「摘了又回来、底色一直在」。这里不猜是谁，只按几何认：
     *   整宽（>= 屏宽 85%）、很薄（<= 底栏高 1.4 倍）、完全落在底栏这一带、
     *   是叶子层（没有子 View）、自己带背景 / 前景。
     * 容器、列表、视频、内容控件一律不碰；只摘背景 drawable，不动 alpha、不动子 View。
     *
     * @param root  窗口根
     * @param band  底栏这一带的矩形（窗口坐标）；高度为 0 时自动放弃
     * @param barH  原生底栏高度（像素），用来卡「薄」
     * @param sw    屏宽
     * @param sh    屏高
     */
    public static void stripGuard(View root, android.graphics.Rect band, int barH, int sw, int sh) {
        stripGuard(root, band, barH, sw, sh, false, false);
    }

    /**
     * @param allowContainers true 时连「只装着底栏的包装容器」也参与摘背景
     *                        （只有用户点名的四家开这个口子，见 Hosts#bandColorFix）。
     */
    public static void stripGuard(View root, android.graphics.Rect band, int barH, int sw, int sh,
                           boolean allowContainers) {
        stripGuard(root, band, barH, sw, sh, allowContainers, false);
    }

    /**
     * @param everyFrame 每帧都扫（不再隔帧）。
     *        0.1.82（用户：「底色去掉得不干脆，每次都出现一下再消失」）：
     *        隔帧扫等于最多晚 33ms 才摘 —— 宿主把底色画回来的那一帧已经上屏了，
     *        看到的就是「露一下再消失」。拼多多改成每帧扫：这一帧还没画就先摘掉。
     *        遍历本身被几何裁到底栏那一条，开销是几十个节点，不是整棵树。
     */
    public static void stripGuard(View root, android.graphics.Rect band, int barH, int sw, int sh,
                           boolean allowContainers, boolean everyFrame) {
        if (!(root instanceof android.view.ViewGroup)) return;
        if (band == null || band.height() <= 0 || sw <= 0 || sh <= 0) return;
        // 每两帧扫一次（≈30 次/秒）。已经登记过的层由 enforceFrame 每帧压住，
        // 这里只负责「发现宿主刚 new 出来的新实例」，隔一帧最多晚 33ms，肉眼看不出；
        // 但主线程那一趟遍历的开销直接砍一半。
        if (!everyFrame && (++GUARD_FRAME & 1) != 0) return;
        final int limitH = Math.max(1, (int) (Math.max(band.height(), barH) * 1.4f));
        final int minW = (int) (sw * 0.85f);
        final int topSlack = Math.max(1, (int) (band.height() * 0.5f));
        final int[] loc = new int[2];
        int added = 0;
        java.util.ArrayDeque<View> q = new java.util.ArrayDeque<View>();
        q.add(root);
        int budget = 500;
        while (!q.isEmpty() && budget-- > 0) {
            View v = q.poll();
            if (v == null) continue;
            try {
                if (!v.isAttachedToWindow() || v.getVisibility() != View.VISIBLE) continue;
                int w = v.getWidth();
                int hgt = v.getHeight();
                if (w <= 0 || hgt <= 0) continue;
                v.getLocationInWindow(loc);
                int l = loc[0], t = loc[1], r = l + w, b = t + hgt;
                // 和底栏这一带（一直延伸到屏底）没有交集：整棵子树都不用看。
                if (b < band.top || r <= 0 || l >= sw) continue;
                if (t > sh) continue;
                // 0.1.76（用户第 6 条：阿里云盘 / 电信 / 联通 / 番茄的底色「彻底」要去掉）：
                // 以前只认「没有子 View 的叶子」，可这几家的底色是那层**只装着底栏的包装容器**
                // 画的（有子 View，所以永远被跳过）。这里放行「高度不超过底栏 1.4 倍、
                // 孩子不超过 4 个」的容器：只摘它的背景 drawable，不动 alpha、不动任何子 View，
                // 内容不会少一块；再往上那种整屏容器仍然一律不碰。
                boolean containerOk = !(v instanceof android.view.ViewGroup)
                        || (allowContainers
                            && ((android.view.ViewGroup) v).getChildCount() <= 4
                            // 0.1.82：容器也按「贴不贴底栏」卡一下，但只卡到原来的
                            // topSlack（半个底栏高），不额外收紧 —— 0.1.76 那批
                            // 「只装着底栏的包装容器」上沿本来就会高出底栏一点。
                            && t >= band.top - topSlack);
                boolean candidate = w >= minW
                        && hgt <= limitH
                        && t >= band.top - topSlack
                        && containerOk
                        && !isCouponProtected(v)
                        && !isProtected(v);
                if (candidate && (v.getBackground() != null || v.getForeground() != null)) {
                    if (added < 8) {
                        clearBackground(v);
                        // clearBackground 只在首次登记时打日志，这里补一句来源，
                        // 下次看日志能分清「轮询摘的」和「每帧守住的」。
                        if (backgroundCleared(v)) added++;
                    }
                }
                if (v instanceof android.view.ViewGroup) {
                    // 只往下走「确实压到底栏这一带」的分支 —— 页面顶部那些子树一个节点都不碰，
                    // 每帧的开销就压到了几十个节点（不然整棵树 500 节点 × 60 帧太贵）。
                    if (b >= band.top) {
                        android.view.ViewGroup g = (android.view.ViewGroup) v;
                        for (int i = 0, n = g.getChildCount(); i < n; i++) {
                            View c = g.getChildAt(i);
                            if (c != null) q.add(c);
                        }
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        if (added > 0 && !GUARD_LOGGED.containsKey(root)) {
            GUARD_LOGGED.put(root, Boolean.TRUE);
            Glass.log("SelfMask:底栏那一条的薄层按帧守住（新实例也能在第一帧就摘掉）");
        }
    }

    /** 视频 / 列表 / 滚动 / 输入这类层绝不碰（摘了就是黑屏或内容没了）。 */
    /** 0.1.84：RN（Yoga / React / Hippo）节点。摘它们的背景会让宿主整块重绘 = 整页闪。 */
    public static boolean rnLike(View v) {
        if (v == null) return false;
        try {
            String cn = v.getClass().getName().toLowerCase(java.util.Locale.ROOT);
            return cn.contains("yoga") || cn.contains("react") || cn.contains("hippo");
        } catch (Throwable t) {
            return false;
        }
    }

    private static boolean isProtected(View v) {
        try {
            String cn = v.getClass().getName().toLowerCase(java.util.Locale.ROOT);
            // 0.1.83（日志：底栏底色摘掉 底栏硬扫·容器 YogaLayoutV8 1280x159，每 2~5 秒重来一次）：
            // 拼多多那三页（消息 / 个人中心 / 错过等一年）是 RN 渲染的。Yoga 节点的样式由
            // JS 线程持有，我们 setBackground(null) 之后它下一次提交会把整套样式重新套回来，
            // 而 RN 页通常是一层硬件图层整块提交 —— 那一下就是**整页**重绘：
            // 图片层、卡片底色、页面底色一起消失，下一帧又回来。录屏量到的 15~30Hz、
            // 每帧约 45% 像素在变、文字和红标不动，就是它。
            // 所以 RN 节点一律不碰：不摘背景、不压 alpha。底色改用「铺底」那条路解决。
            if (cn.contains("yoga") || cn.contains("react") || cn.contains("hippo")) return true;
            return cn.contains("surface") || cn.contains("texture") || cn.contains("video")
                    || cn.contains("player") || cn.contains("recyclerview")
                    || cn.contains("scrollview") || cn.contains("viewpager")
                    || cn.contains("edittext") || cn.contains("webview")
                    || cn.contains("imageview");
        } catch (Throwable t) {
            return true;
        }
    }

    public static boolean backgroundCleared(View v) {
        if (v == null) return false;
        synchronized (GIVE_UP) {
            // 认输的那一层也算「不用再管」：否则下一轮清扫又会把它摘一遍，
            // 闪就永远停不下来。
            if (GIVE_UP.containsKey(v)) return true;
        }
        synchronized (ORIGINAL_BG) {
            return ORIGINAL_BG.containsKey(v);
        }
    }

    public static void restoreBackground(View v) {
        if (v == null) return;
        android.graphics.drawable.Drawable d;
        android.graphics.drawable.Drawable f;
        synchronized (ORIGINAL_BG) {
            if (!ORIGINAL_BG.containsKey(v)) return;
            d = ORIGINAL_BG.remove(v);
            f = ORIGINAL_FG.remove(v);
        }
        try {
            v.setBackground(d);
        } catch (Throwable ignored) {
        }
        try {
            v.setForeground(f);
        } catch (Throwable ignored) {
        }
    }

    /**
     * 把 root 这一棵树里被我们摘掉背景的层全部还原（视频区保留原生用）：
     * except 是原生底栏本身，它的背景摘除保留（Dock 还在替换它）。
     * 还原即移出登记表，enforceFrame/reclear 不再压它们。
     */
    public static void restoreBackgroundsIn(View root, View except) {
        if (root == null) return;
        synchronized (ORIGINAL_BG) {
            for (View v : new java.util.ArrayList<View>(ORIGINAL_BG.keySet())) {
                try {
                    if (v == null || v == except) continue;
                    if (v.getRootView() != root) continue;
                    android.graphics.drawable.Drawable d = ORIGINAL_BG.remove(v);
                    android.graphics.drawable.Drawable f = ORIGINAL_FG.remove(v);
                    try { v.setBackground(d); } catch (Throwable ignored) {}
                    try { v.setForeground(f); } catch (Throwable ignored) {}
                } catch (Throwable ignored) {
                }
            }
        }
    }

    /**
     * 把 v 子树里被我们摘掉背景的层全部还原（商城卡片恢复不透明用）：
     * 卡片本体 bg 可能本就是空的，不透明底是子层画的，底带清扫把
     * 子层背景摘了卡片就透。还原即移出登记表，逐帧守卫不再摘它们；
     * 再次被清扫登记由调用方在清扫判据里保护（商城带内容层不摘）。
     */
    public static void restoreBackgroundsUnder(View v) {
        if (v == null) return;
        synchronized (ORIGINAL_BG) {
            for (View cur : new java.util.ArrayList<View>(ORIGINAL_BG.keySet())) {
                try {
                    if (cur == null) continue;
                    boolean under = false;
                    View walk = cur;
                    int guard = 0;
                    while (walk != null && guard++ < 32) {
                        if (walk == v) { under = true; break; }
                        android.view.ViewParent par = walk.getParent();
                        walk = par instanceof View ? (View) par : null;
                    }
                    if (!under) continue;
                    android.graphics.drawable.Drawable d = ORIGINAL_BG.remove(cur);
                    android.graphics.drawable.Drawable f = ORIGINAL_FG.remove(cur);
                    try { cur.setBackground(d); } catch (Throwable ignored) {}
                    try { cur.setForeground(f); } catch (Throwable ignored) {}
                } catch (Throwable ignored) {
                }
            }
        }
    }

    /**
     * 把 root 里被我们压 alpha 的层全部还原（视频区保留原生用）：
     * except1/except2 是原生底栏与它的模糊层，遮罩保留。
     */
    public static void restoreAlphasIn(View root, View except1, View except2) {
        if (root == null) return;
        synchronized (ORIGINAL) {
            for (View v : new java.util.ArrayList<View>(ORIGINAL.keySet())) {
                try {
                    if (v == null || v == except1 || v == except2) continue;
                    if (v.getRootView() != root) continue;
                    Float a = ORIGINAL.remove(v);
                    v.setAlpha(a == null ? 1f : a);
                } catch (Throwable ignored) {
                }
            }
        }
        synchronized (ALPHA_KILLED) {
            for (View v : new java.util.ArrayList<View>(ALPHA_KILLED.keySet())) {
                try {
                    if (v == null || v == except1 || v == except2) continue;
                    if (v.getRootView() != root) continue;
                    ALPHA_KILLED.remove(v);
                    if (v.getAlpha() <= 0.01f) v.setAlpha(1f);
                } catch (Throwable ignored) {
                }
            }
        }
    }

    /** 归零并把原值记下来（重复调用不会覆盖第一次记下的原值）。 */
    public static void mask(View v) {
        if (v == null) return;
        if (isCouponProtected(v)) {
            synchronized (ALPHA_KILLED) { ALPHA_KILLED.remove(v); }
            restore(v);
            return;
        }
        // 评论输入层绝不压 alpha，已压的当场救援还原——
        // wipeBand/killBandHard/reclear 哪条路进来都堵在这里。
        if (isCommentInputLayer(v)) {
            synchronized (ALPHA_KILLED) { ALPHA_KILLED.remove(v); }
            restore(v);
            return;
        }
        synchronized (ORIGINAL) {
            if (!ORIGINAL.containsKey(v)) ORIGINAL.put(v, v.getAlpha());
        }
        try {
            v.setAlpha(0f);
        } catch (Throwable ignored) {
        }
    }

    /** 还原成原值；没登记过就还原成 1。 */
    public static void restore(View v) {
        if (v == null) return;
        Float a;
        synchronized (ORIGINAL) {
            a = ORIGINAL.remove(v);
        }
        try {
            v.setAlpha(a == null ? 1f : a);
        } catch (Throwable ignored) {
        }
    }

    /** 这个 View 的 alpha 被我们改过时返回「原本的」alpha，否则返回当前值。 */
    public static float effectiveAlpha(View v) {
        if (v == null) return 1f;
        synchronized (ORIGINAL) {
            Float a = ORIGINAL.get(v);
            if (a != null) return a;
        }
        try {
            return v.getAlpha();
        } catch (Throwable t) {
            return 1f;
        }
    }

    /**
     * 我们压 0 之前它自己就是透明的（原值 ≈ 0）。
     *
     * 这种 View 不能当成「宿主把底栏藏了」的证据：装上那一刻 QQ 的底栏可能正在做淡入，
     * 或者本来就是透明的。一旦把 0 记成"原值"，可见性判据就永远认为它被隐藏，
     * Dock 再也不会显示 —— 这也是「出现一下立马不见了」的一种。
     */
    public static boolean originallyInvisible(View v) {
        if (v == null) return false;
        synchronized (ORIGINAL) {
            Float a = ORIGINAL.get(v);
            return a != null && a <= 0.02f;
        }
    }

    public static boolean masked(View v) {
        if (v == null) return false;
        synchronized (ORIGINAL) {
            return ORIGINAL.containsKey(v);
        }
    }

    /** 页面销毁时把所有登记清掉，避免稀疏表里留下失效引用。 */
    public static void clear() {
        synchronized (ORIGINAL) {
            ORIGINAL.clear();
        }
        synchronized (GIVE_UP) {
            GIVE_UP.clear();
        }
        synchronized (ALPHA_KILLED) {
            ALPHA_KILLED.clear();
        }
        synchronized (REHITS) {
            REHITS.clear();
        }
    }

    /** 换钩子（0.2.86）：宿主把我们摘掉的底色 / 压成 0 的 alpha 写回来，这一下直接吞掉。 */
    private static volatile boolean bgHookTried;

    public static void installBgWriteHook(ClassLoader cl) {
        if (bgHookTried) return;
        bgHookTried = true;
        try {
            com.hoverbar.app.BgWriteHook.install(cl, KuaishouSelfMask::hookBlocked);
        } catch (Throwable ignored) {
        }
    }

    /** 这一层是不是已经登记过（摘过底色 / 压过 alpha）：是就拦下宿主的写入。 */
    private static boolean hookBlocked(View v) {
        if (v == null) return false;
        synchronized (GIVE_UP) {
            if (GIVE_UP.containsKey(v)) return false;
        }
        synchronized (ORIGINAL_BG) {
            if (ORIGINAL_BG.containsKey(v)) return true;
        }
        synchronized (ORIGINAL_FG) {
            if (ORIGINAL_FG.containsKey(v)) return true;
        }
        synchronized (ORIGINAL) {
            if (ORIGINAL.containsKey(v)) return true;
        }
        synchronized (ALPHA_KILLED) {
            if (ALPHA_KILLED.containsKey(v)) return true;
        }
        return false;
    }

}
