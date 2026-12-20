package com.hoverbar.app.apps.pdd;


import android.app.Activity;
import android.graphics.Rect;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import java.util.ArrayDeque;
import android.widget.FrameLayout;

/**
 * 拼多多（0.1.119）—— 这家**全部**逻辑都在这个文件里。
 *
 * 之前这些方法寄生在 GlassDockController（通用类，17 家共用）里，只是名字带 pdd 前缀：
 * 任何一次编辑都有误伤别家的风险（0.1.98 的全局裁剪就是这么把「所有 App 没背景」搞出来的）。
 *
 * 现在通用类只做三件事：接管底栏、量几何、画玻璃；拼多多的页面判据、让位、视频格锁定
 * 全部在这里。要改这家，只改这个文件。
 */
public final class PddDock {

    private PddDock() {}

    /**
     * 当前是不是要采样的两页（多多视频 / 点我领券）。
     *
     * 采样器（SurfaceVideoSampler）早就挂在 Adapter 上，但 PddPolicy
     * needsBackdropPump 恒 false，平台 tick 从不 pump，采样器一帧都没抓过；
     * 领券页 painter 又被 skipPainterOnPromo 跳过、位图兜底也没人泵，
     * 两页玻璃都没有采样模糊（用户 2026-12-16 点名补同款采样）。
     * 泵只在这两页开：其它页 painter 照旧，不把 RN 画树闪的问题带回来。
     * 判据与 isPromoPage / videoTab 同源（文字优先，读不到退下标），
     * 由 takeOverBand / isPromoPage / onCouponPage 每拍刷新，policy 读它。
     */
    private static volatile boolean samplingPage;
    private static volatile boolean videoPage;
    /** 当前是不是领券界面（采样源切窗口直采的开关，见 PddBackdrop）。
     *  与 samplingPage 分开记：视频直切领券时 samplingPage 本来就开着、
     *  不发生跳变，只看它会以为采样已恢复，实际采的还是视频面/主色。 */
    private static volatile boolean couponSampling;
    private static volatile String samplingWhy = "";

    public static boolean samplingPage() { return samplingPage; }

    public static boolean couponSampling() { return couponSampling; }

    /** 领券面板是不是正开着（专属文案在屏上）：弹窗格不切 tab，
     *  选中名还停在上一格，视频格上打开时靠它退出视频保留原生。 */
    /** 点了点我领券格的时刻：面板文案要等动画落位才上屏，
     *  这段窗口内探针阴性只缓存 100ms 重扫（见 couponTextOnScreen）。 */
    private static volatile long couponClickAt;

    public static void noteCouponClick(PddDockController.Holder h) {
        couponClickAt = android.os.SystemClock.uptimeMillis();
        if (h != null) h.pddCouponProbeAt = 0L;
    }

    public static boolean couponPanelOpen(PddDockController.Holder h) {
        return couponTextOnScreen(h);
    }

    /** 当前是不是多多视频页（视频控件整组抬高只在这页跑，判据同采样）。 */
    public static boolean videoPage() { return videoPage; }

    static void noteSamplingPage(PddDockController.Holder h) {
        if (h == null) return;
        String nm = h.shownName == null ? "" : h.shownName.trim();
        boolean video = nm.length() > 0
                ? (nm.contains("多多视频") || nm.equals("视频"))
                : h.shownSelected == 1;
        boolean coupon = nm.length() > 0
                ? (nm.contains("错过") || nm.contains("领券") || nm.contains("大促"))
                : h.shownSelected == 2;
        // 点我领券是弹窗格（popupSlot）：点了不切 tab，选中格/选中名还停在
        // 上一格（多半首页），上面两条全落空、采样门从没打开过，领券页
        // painter 又被 skipPainterOnPromo 跳过 —— 两条路都断，就是用户报的
        // 「点我领券采不到样」。页面专属文案兜底开门（1 秒缓存扫描）。
        // 视频格上打开领券面板同理更甚：选中名还停在「多多视频」，
        // 以前 !video 把文案探测整条挡掉，videoPage/videoKeepNative
        // 一直不退出，领券页让位/清扫全被视频保留原生挡住，进视频时
        // 还原回去的外壳底色没人再清 —— 只有视频直切领券出底色，
        // 绕别的格再进领券（选中名已变）就没事。专属文案在屏上
        // 就是领券面板开着，优先于底下那格的选中名。
        boolean couponByText = !coupon && couponTextOnScreen(h);
        if (couponByText) {
            coupon = true;
            video = false;
        }
        boolean on = video || coupon;
        // 读不到选中格（名字空+下标-1）是「未知」，不是「不在采样页」：
        // 转场/RN重建那几拍读空就关门，快泵停、领券页 painter 又跳过，
        // 两条采样路一起断，玻璃回退没模糊。只有确证在别的格才关门。
        boolean knownOther = (nm.length() > 0 && !on)
                || (nm.length() == 0 && h.shownSelected >= 0
                        && h.shownSelected != 1 && h.shownSelected != 2);
        if (!on && !knownOther && samplingPage) on = true;
        if (coupon) couponSampling = true;
        else if (knownOther) couponSampling = false;
        if (coupon) videoPage = false;
        else if (video || knownOther) videoPage = video;
        else if (nm.length() == 0 && h.shownSelected == 1) videoPage = true;
        if (on != samplingPage) {
            samplingPage = on;
            samplingWhy = video ? "多多视频"
                    : couponByText ? "点我领券(页面文案" + (nm.contains("视频") ? "，视频格上打开" : "") + ")"
                    : coupon ? "点我领券" : "";
            if (on) {
                com.hoverbar.app.Glass.log("Dock:拼多多采样开（" + samplingWhy
                        + "，视频帧/位图进 backdrop 模糊）");
            }
        }
    }

    /** 已经让位过的内容容器（WeakHashMap，避免持有泄漏）。 */
    private static final java.util.WeakHashMap<View, Boolean> INSET_DONE =
            new java.util.WeakHashMap<View, Boolean>();

    /** 已归零并登记守卫 paddingBottom 的主内容（视频页注销后重新登记用）。 */
    private static final java.util.WeakHashMap<View, Boolean> PAD_ZEROED =
            new java.util.WeakHashMap<View, Boolean>();

    /** 窗口坐标矩形（本地实现，不依赖通用类）。 */
    private static Rect rect(View v) {
        int[] loc = new int[2];
        try {
            v.getLocationInWindow(loc);
        } catch (Throwable ignored) {
        }
        return new Rect(loc[0], loc[1], loc[0] + v.getWidth(), loc[1] + v.getHeight());
    }

    /** 0.1.135：「错过等一年」那一页（文字优先，读不到退下标 2）。 */
    public static boolean isPromoPage(PddDockController.Holder h) {
        if (h == null) return false;
        noteSamplingPage(h);
        String nm = h.shownName == null ? "" : h.shownName.trim();
        if (nm.length() > 0
                && (nm.contains("错过") || nm.contains("领券") || nm.contains("大促"))) {
            return true;
        }
        if (nm.length() == 0 && h.shownSelected == 2) return true;
        // 弹窗格选中名不变：页面文案认领券页，painter 跳过与位图泵开门一致。
        return couponTextOnScreen(h);
    }

    public static boolean onCouponPage(PddDockController.Holder h) {
        if (h == null) return false;
        noteSamplingPage(h);
        // ① 选中格文字（「点我领券」）—— 最可靠的一条，拼多多读得到文字时就用它。
        String nm = h.shownName == null ? "" : h.shownName.trim();
        if (nm.length() > 0 && (nm.contains("领券") || nm.contains("券"))) {
            h.couponWhy = "选中格文字「" + nm + "」";
            return true;
        }
        // ② 五格底栏里「点我领券」是第 3 格（下标 2）。
        //    0.1.78：原来兜底写的是 `shownSelected == 3`（那是「聊天」），
        //    拼多多的选中下标经常读不到（-1），文字也常读空 —— 两条一起失效，
        //    于是「领券 / 错过等一年」这一页根本没被冻结，逐帧守卫照旧每两帧摘一次底色，
        //    宿主 RN 每帧重建一次实例 = 一直闪。这里按真实格位兜底。
        if (nm.length() == 0 && h.shownSelected == 2) {
            h.couponWhy = "第三格选中（下标 2）";
            return true;
        }
        // ③ 页面里出现「错过等一年」这段专属文案 —— 前两条都读不到时最后一道。
        if (couponTextOnScreen(h)) {
            h.couponWhy = "页面文案「错过等一年」";
            return true;
        }
        return false;
    }

    /** 真在屏上（中心落在根视图内）：领券页在 pager 里预加载时文案
     *  也在树里、isShown 也为真，只是整页被平移到屏外；不加这道门，
     *  视频格（与领券相邻）会恒判领券面板开着、保留原生被误退。 */
    private static boolean onScreen(View v, View root) {
        try {
            if (v.getWidth() <= 0 || v.getHeight() <= 0) return false;
            int[] loc = new int[2];
            v.getLocationInWindow(loc);
            int cx = loc[0] + v.getWidth() / 2;
            int cy = loc[1] + v.getHeight() / 2;
            return cx >= 0 && cx < root.getWidth()
                    && cy >= 0 && cy < root.getHeight();
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static boolean couponTextOnScreen(PddDockController.Holder h) {
        if (h == null || h.bar == null) return false;
        long now = android.os.SystemClock.uptimeMillis();
        // 阴性缓存是采样延迟的根：点格当帧失效缓存后立刻扫，
        // 面板文案还没上屏扫到阴性，阴性再缓存整整 1 秒，
        // 采样门晚开约 1 秒（用户报领券采样延迟）。点格后
        // 3 秒窗口内阴性只缓存 100ms 重扫，文案一上屏就开门；
        // 窗口外维持 1 秒，不给 RN 大树常态加扫描负担。
        // 阳性维持 1 秒（面板开着文案一直在，不用勤扫）。
        long cacheMs = h.pddCouponProbeHit ? 1000L
                : (now - couponClickAt < 3000L ? 100L : 1000L);
        if (now - h.pddCouponProbeAt < cacheMs) return h.pddCouponProbeHit;
        h.pddCouponProbeAt = now;
        boolean hit = false;
        View root = h.bar.getRootView();
        if (root instanceof ViewGroup) {
            try {
                ArrayDeque<View> q = new ArrayDeque<View>();
                q.add((ViewGroup) root);
                // RN 树大，600 预算常在到达领券文案前耗尽（采样门不开的
                // 一半原因）；1 秒缓存下放宽到 6000，跳自家玻璃层。
                int budget = 6000;
                while (!q.isEmpty() && budget-- > 0) {
                    View v = q.poll();
                    if (v == null
                            || v.getClass().getName().startsWith("com.hoverbar.")) {
                        continue;
                    }
                    if (v.isShown() && onScreen(v, root)) {
                        CharSequence desc = v.getContentDescription();
                        if (desc != null
                                && desc.toString().contains("错过等一年")) {
                            hit = true;
                            break;
                        }
                    }
                    if (!(v instanceof ViewGroup)) {
                        if (v instanceof android.widget.TextView && v.isShown()
                                && onScreen(v, root)) {
                            CharSequence t = ((android.widget.TextView) v).getText();
                            if (t != null && t.toString().contains("错过等一年")) {
                                hit = true;
                                break;
                            }
                        }
                        continue;
                    }
                    ViewGroup g = (ViewGroup) v;
                    for (int i = 0, n = g.getChildCount(); i < n; i++) {
                        View c = g.getChildAt(i);
                        if (c != null) q.add(c);
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        h.pddCouponProbeHit = hit;
        return hit;
    }

    public static boolean takeOverBand(Activity act, PddDockController.Holder h) {
        if (h == null || h.bar == null) return true;
        noteSamplingPage(h);
        // 0.1.86：整条改成照 LiquidTab 的 PddNavigationState 做。
        //
        // 参照实现里拼多多**没有任何清扫**：不摘页面背景、不摘外壳背景、不逐帧动像素。
        // 它只做三件事：底栏 alpha=0 + 背景/tint/前景摘掉；主内容容器在「大促 / 聊天」
        // 两格把高度改成 MATCH_PARENT、bottomMargin 归零（离开就还原）；
        // 背景采样只取主内容。用户说「它一点问题都没有」，我们就别再自作聪明。
        //
        // 所以我们这边：不再铺底（那是每页一次 relayout，RN 页整块重绘）、不再逐帧补边距。
        // 0.1.98：让位恢复 —— 底色就是「内容没铺到玻璃后面」。
        contentInset(act, h);
        // 0.1.100：投票算「多半在哪一格」，只用来决定取景要不要上移。
        try {
            int sel = h.shownSelected;
            if (sel >= 0 && sel < h.pddSelVotes.length) h.pddSelVotes[sel]++;
            if (h.tick % 24 == 0) {
                for (int i = 0; i < h.pddSelVotes.length; i++) h.pddSelVotes[i] /= 2;
            }
            int best = 0;
            int total = 0;
            for (int i = 0; i < h.pddSelVotes.length; i++) {
                total += h.pddSelVotes[i];
                if (h.pddSelVotes[i] > h.pddSelVotes[best]) best = i;
            }
            // 0.1.101（用户：那三页底色还在）：这三页拼多多经常读不到选中格
            // （shownSelected = -1），票全是 0 → best=0 → 被判成首页 → 不上移 → 底色照旧。
            // 反过来判：**默认上移**，只有「确实投过票、而且首页占多数」时才不上移。
            h.pddShift = !(total >= 3 && best == 0);
        } catch (Throwable ignored) {
        }
        // 0.1.89：10 秒一行状态（上一版的探针在 0.1.86 改结构时被弄丢了）。
        // 现在能同时看到：底栏自己 / 外壳 / 根窗口的底色，以及玻璃到底采到了什么。
        long pnow = android.os.SystemClock.uptimeMillis();
        if (pnow - h.pddDiagAt > 10000L) {
            h.pddDiagAt = pnow;
            com.hoverbar.app.Glass.log("Dock:拼多多状态 " + insetState(h) + " " + bandPaintState(h)
                    + " 让位=" + (INSET_DONE.containsKey(h.pddMainContent) ? "已做过" : "未做")
                    + " 采样=" + (h.backdrop == null ? "无" : h.backdrop.stateNote())
                    + " 采样页=" + (samplingPage ? "开(" + samplingWhy + ")" : "关")
                    + " 选中=" + h.shownSelected + "/" + h.shownName
                    + " 画=" + h.pddPaintCalls + "/失败" + h.pddPaintFails
                    + " 取景上移=" + (h.pddShift ? "开" : "关")
                    + " 票=" + h.pddSelVotes[0] + "/" + h.pddSelVotes[1] + "/" + h.pddSelVotes[2]
                    + "/" + h.pddSelVotes[3] + "/" + h.pddSelVotes[4]);
        }
            return true;
    }

    public static void contentInset(Activity act, PddDockController.Holder h) {
        if (h == null || h.bar == null) return;
        // 多多视频保留原生（用户 2026-12-17 定）：主内容不让位延伸。
        // videoPage 由 takeOverBand/isPromoPage 每拍刷新；采样照常。
        noteSamplingPage(h);
        if (videoPage) {
            // 多多视频整页恢复原生：内容铺满屏底不留黑带，底部
            // 控件层整组上移回原生位（见 restoreContentInset 与
            // PddChrome.scanPddVideoControls）。采样不动。
            restoreContentInset(h);
            return;
        }
        try {
            ViewGroup bar = h.bar;
            ViewParent p = bar.getParent();
            if (!(p instanceof ViewGroup)) return;
            ViewGroup frame = (ViewGroup) p;
            if (!frame.getClass().getName().endsWith(".MainFrameContainerView")) return;
            View content = h.pddMainContent;
            if (content == null || !content.isAttachedToWindow() || content.getParent() != frame) {
                h.pddMainContent = null;
                for (int i = 0; i < frame.getChildCount(); i++) {
                    View c = frame.getChildAt(i);
                    if (c == null || c == bar) continue;
                    if (!(c instanceof android.widget.FrameLayout)) continue;
                    if (c.getWidth() < frame.getWidth() * 0.95f) continue;
                    if (c.getHeight() < frame.getHeight() * 0.70f) continue;
                    content = c;
                    h.pddMainContent = c;
                    break;
                }
            }
            if (content == null) return;
            // 0.1.102（日志：h 2620 → 2395，主内容底 2772 → 2547）：宿主会把自己的高度改回去，
            // 而 0.1.89 起我们「一个实例只写一次」，所以它一改回去底色就回来。
            // 闪的根因已查明是「每帧重画整页」（0.1.98 已修），跟写布局无关，
            // 所以这里改成「每次发现不对就补回来」—— 只在值真的不同时才写，天然幂等。
            ViewGroup.LayoutParams lp = content.getLayoutParams();
            if (lp == null) return;
            // 守卫登记（第7项）：主内容高/下边距目标登记，宿主写回在
            // 分发点改回，不靠每拍/preDraw 补写（RN 重排闪的根子是
            // 反复改布局，登记后宿主原值根本落不了地）。
            PddLayoutGuard.ownHeight(content, lp.height,
                    ViewGroup.LayoutParams.MATCH_PARENT);
            if (lp instanceof ViewGroup.MarginLayoutParams) {
                PddLayoutGuard.ownBottomMargin(content,
                        ((ViewGroup.MarginLayoutParams) lp).bottomMargin, 0);
            }
            boolean changed = false;
            if (lp.height != ViewGroup.LayoutParams.MATCH_PARENT) {
                lp.height = ViewGroup.LayoutParams.MATCH_PARENT;
                changed = true;
            }
            if (lp instanceof ViewGroup.MarginLayoutParams) {
                ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) lp;
                if (mlp.bottomMargin != 0) {
                    mlp.bottomMargin = 0;
                    changed = true;
                }
            }
            // 内容自己的下内边距也归零：很多宿主的根容器 paddingBottom 正好等于底栏高度，
            // 只改外边距、内容仍停在底栏上沿，露出来那一条还是底色。
            int bh = Math.max(1, h.barOrigH > 0 ? h.barOrigH : bar.getHeight());
            int pb = content.getPaddingBottom();
            if (pb > 0 && pb <= bh * 2) {
                PddLayoutGuard.ownPaddingBottom(content, pb, 0);
                PAD_ZEROED.put(content, Boolean.TRUE);
                content.setPadding(content.getPaddingLeft(), content.getPaddingTop(),
                        content.getPaddingRight(), 0);
                changed = true;
            } else if (PAD_ZEROED.containsKey(content)) {
                PddLayoutGuard.ownPaddingBottom(content, 0, 0);
            }
            INSET_DONE.put(content, Boolean.TRUE);
            if (!changed) return;
            content.setLayoutParams(lp);
            content.requestLayout();
            com.hoverbar.app.Glass.log("Dock:拼多多内容让位（主内容 " + content.getClass().getSimpleName()
                    + "，这个实例只写这一次）");
        } catch (Throwable ignored) {
        }
    }

    /**
     * 多多视频整页恢复原生（用户 2026-12-20 21:05「这个界面的东西
     * 恢复到原生」「只不动采样」）：画面铺满屏底、控件/评论栏停
     * 原生位、底部无黑带。
     *
     * 上一版（949510c）把主内容下边距补 reserve 占位，内容底停回
     * 原生栏上沿（日志 21:02 主内容底 2496/底栏上沿 2496），但
     * 原生栏已被 Dock 替换压掉，占位那一条露出父容器
     * MainFrameContainerView 的 #ff1a1a1a，就是用户截图里评论栏
     * 下面约 276px 的灰黑带（截图量测灰带约 271 设备 px）。
     * 改法：主内容保持 MATCH_PARENT+下边距 0+下内边距 0 铺满屏底
     * 盖住父容器底色（画面铺满、无黑带），底部控件层由
     * PddChrome 整组上移 reserve 回原生位（控件/评论栏原生位置），
     * 两件事分开做，不再靠缩内容换控件位置。采样一字不动。
     * 冷启动直进视频（主内容还没认到）不动宿主几何，控件层扫描
     * 按 rawBottom 是否沉进底栏带自校准，没沉就不抬。
     */
    public static void restoreContentInset(PddDockController.Holder h) {
        try {
            if (h == null || h.pddMainContent == null) return;
            View content = h.pddMainContent;
            if (!content.isAttachedToWindow()) return;
            ViewGroup.LayoutParams lp = content.getLayoutParams();
            if (lp == null) return;
            PddLayoutGuard.ownHeight(content, lp.height,
                    ViewGroup.LayoutParams.MATCH_PARENT);
            if (lp instanceof ViewGroup.MarginLayoutParams) {
                PddLayoutGuard.ownBottomMargin(content,
                        ((ViewGroup.MarginLayoutParams) lp).bottomMargin, 0);
            }
            PddLayoutGuard.ownPaddingBottom(content,
                    content.getPaddingBottom(), 0);
            boolean changed = false;
            if (lp.height != ViewGroup.LayoutParams.MATCH_PARENT) {
                lp.height = ViewGroup.LayoutParams.MATCH_PARENT;
                changed = true;
            }
            if (lp instanceof ViewGroup.MarginLayoutParams) {
                ViewGroup.MarginLayoutParams mlp =
                        (ViewGroup.MarginLayoutParams) lp;
                if (mlp.bottomMargin != 0) {
                    mlp.bottomMargin = 0;
                    changed = true;
                }
            }
            if (content.getPaddingBottom() != 0) {
                content.setPadding(content.getPaddingLeft(),
                        content.getPaddingTop(), content.getPaddingRight(), 0);
                changed = true;
            }
            INSET_DONE.put(content, Boolean.TRUE);
            PAD_ZEROED.put(content, Boolean.TRUE);
            if (!changed) return;
            content.setLayoutParams(lp);
            content.requestLayout();
            com.hoverbar.app.Glass.log("Dock:拼多多视频内容铺满屏底"
                    + "（不留占位黑带，控件层整组回原生位）");
        } catch (Throwable ignored) {
        }
    }

    public static View pageKey(PddDockController.Holder h) {
        try {
            if (h == null || h.bar == null) return null;
            View root = h.bar.getRootView();
            View cur = h.bar;
            while (cur != null && cur.getParent() != root) {
                ViewParent p = cur.getParent();
                if (!(p instanceof View)) return null;
                cur = (View) p;
            }
            if (!(root instanceof ViewGroup) || cur == null) return null;
            ViewGroup g = (ViewGroup) root;
            View best = null;
            int bestArea = 0;
            for (int i = 0; i < g.getChildCount(); i++) {
                View c = g.getChildAt(i);
                if (c == null || c == cur) continue;
                Rect r = rect(c);
                int area = r.width() * r.height();
                if (area > bestArea) {
                    bestArea = area;
                    best = c;
                }
            }
            return best;
        } catch (Throwable t) {
            return null;
        }
    }

    public static String bandPaintState(PddDockController.Holder h) {
        try {
            if (h == null || h.bar == null) return "带=读不到";
            StringBuilder sb = new StringBuilder();
            sb.append("bar alpha=").append(String.format(java.util.Locale.ROOT, "%.2f", h.bar.getAlpha()))
              .append(" barBg=").append(bgName(h.bar));
            ViewParent pv = h.bar.getParent();
            if (pv instanceof View) {
                View p1 = (View) pv;
                sb.append(" 父=").append(p1.getClass().getSimpleName()).append("/").append(bgName(p1));
                ViewParent pv2 = p1.getParent();
                if (pv2 instanceof View) {
                    View p2 = (View) pv2;
                    sb.append(" 祖父=").append(p2.getClass().getSimpleName()).append("/").append(bgName(p2));
                }
            }
            sb.append(" rootSunk=").append(h.rootSunk == null ? "未设"
                    : "#" + Integer.toHexString(h.rootSunk));
            return sb.toString();
        } catch (Throwable t) {
            return "带=读失败";
        }
    }

    public static String bgName(View v) {
        try {
            android.graphics.drawable.Drawable d = v.getBackground();
            if (d == null) return "无";
            if (d instanceof android.graphics.drawable.ColorDrawable) {
                android.graphics.drawable.ColorDrawable cd = (android.graphics.drawable.ColorDrawable) d;
                return "#" + Integer.toHexString(cd.getColor());
            }
            return d.getClass().getSimpleName();
        } catch (Throwable t) {
            return "?";
        }
    }

    public static String insetState(PddDockController.Holder h) {
        try {
            if (h == null || h.bar == null) return "让位=?";
            View mc = h.pddMainContent;
            if (mc == null || !mc.isAttachedToWindow()) return "让位=无主内容";
            int[] ml = new int[2];
            mc.getLocationInWindow(ml);
            int mcBottom = ml[1] + mc.getHeight();
            int[] bl = new int[2];
            h.bar.getLocationInWindow(bl);
            int barTop = bl[1];
            boolean covers = mcBottom >= barTop;
            return "让位=主内容底" + mcBottom + "/底栏上沿" + barTop
                    + (covers ? "(已覆盖)" : "(未覆盖)")
                    + " h=" + mc.getHeight() + " padB=" + mc.getPaddingBottom();
        } catch (Throwable t) {
            return "让位=?";
        }
    }
}
