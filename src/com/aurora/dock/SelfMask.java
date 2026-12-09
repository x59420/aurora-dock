package com.aurora.dock;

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
final class SelfMask {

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


    private SelfMask() {
    }

    /**
     * 只把背景下掉，不动 alpha、不动子 View。
     *
     * 底栏外层这种容器如果整层 alpha 归零，里面的东西会一起没掉；
     * 而它露在外面的其实只是那一块底色 —— 摘背景才是对症的。
     */
    static void clearBackground(View v) {
        if (v == null) return;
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
            // 底色和前景色一起摘：很多宿主把那条色带做成 View 的背景或前景 drawable
            // （前景常是渐变 / 遮罩），只摘背景会留下一条。
            v.setBackground(null);
            v.setForeground(null);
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
    static void reclearBackgrounds() {
        // 先看「已经压成透明」的那几层有没有被宿主改回来（有的宿主换页时会 setAlpha(1)）。
        synchronized (ALPHA_KILLED) {
            for (View v : new java.util.ArrayList<View>(ALPHA_KILLED.keySet())) {
                try {
                    if (!v.isAttachedToWindow()) {
                        ALPHA_KILLED.remove(v);
                        continue;
                    }
                    if (v.getAlpha() > 0.02f) v.setAlpha(0f);
                } catch (Throwable ignored) {
                }
            }
        }
        synchronized (ORIGINAL_BG) {
            long now = android.os.SystemClock.uptimeMillis();
            java.util.List<View> quit = null;
            for (View v : new java.util.ArrayList<View>(ORIGINAL_BG.keySet())) {
                try {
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
                        if (quit == null) quit = new java.util.ArrayList<View>();
                        quit.add(v);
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
            if (quit != null) {
                for (View v : quit) {
                    ORIGINAL_BG.remove(v);
                    ORIGINAL_FG.remove(v);
                    REHITS.remove(v);
                    // 0.1.40：以前这里是「认输」—— 这一层从此再也不摘，底色就留在屏幕上
                    // （小红书「底部还有一层底色」、拼多多「领券页一直闪」都是它）。
                    //
                    // 换一招：宿主在 draw / onLayout 里重设 background，我们摘多少次都会被刷回；
                    // 但它管不到 View 自己的 alpha。所以对「整宽的一条」直接 alpha → 0 ——
                    // 一次到位、不闪、底色也没了。只在几何确实是「一条」时才这么干，
                    // 免得把装着内容的容器一起压没。
                    if (looksLikeStrip(v)) {
                        mask(v);
                        synchronized (ALPHA_KILLED) { ALPHA_KILLED.put(v, Boolean.TRUE); }
                        Glass.log("SelfMask:这一层每帧刷回底色，改压透明（不闪了）"
                                + "（" + v.getClass().getSimpleName() + "）");
                    } else {
                        synchronized (GIVE_UP) { GIVE_UP.put(v, Boolean.TRUE); }
                        Glass.log("SelfMask:这一层每帧刷回底色，这一页不再摘（避免页面一直闪）"
                                + "（" + v.getClass().getSimpleName() + "）");
                    }
                }
            }
        }
    }

    static boolean backgroundCleared(View v) {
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

    static void restoreBackground(View v) {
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

    /** 归零并把原值记下来（重复调用不会覆盖第一次记下的原值）。 */
    static void mask(View v) {
        if (v == null) return;
        synchronized (ORIGINAL) {
            if (!ORIGINAL.containsKey(v)) ORIGINAL.put(v, v.getAlpha());
        }
        try {
            v.setAlpha(0f);
        } catch (Throwable ignored) {
        }
    }

    /** 还原成原值；没登记过就还原成 1。 */
    static void restore(View v) {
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
    static float effectiveAlpha(View v) {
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
    static boolean originallyInvisible(View v) {
        if (v == null) return false;
        synchronized (ORIGINAL) {
            Float a = ORIGINAL.get(v);
            return a != null && a <= 0.02f;
        }
    }

    static boolean masked(View v) {
        if (v == null) return false;
        synchronized (ORIGINAL) {
            return ORIGINAL.containsKey(v);
        }
    }

    /** 页面销毁时把所有登记清掉，避免稀疏表里留下失效引用。 */
    static void clear() {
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
}
