package com.aurora.dock.apps.pdd;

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

    /** 已经让位过的内容容器（WeakHashMap，避免持有泄漏）。 */
    private static final java.util.WeakHashMap<View, Boolean> INSET_DONE =
            new java.util.WeakHashMap<View, Boolean>();

    public static boolean insetDone(com.aurora.dock.GlassDockController.Holder h) {
        return h != null && h.pddMainContent != null && INSET_DONE.containsKey(h.pddMainContent);
    }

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
    public static boolean isPromoPage(com.aurora.dock.GlassDockController.Holder h) {
        if (h == null) return false;
        String nm = h.shownName == null ? "" : h.shownName.trim();
        if (nm.length() > 0) {
            return nm.contains("错过") || nm.contains("领券") || nm.contains("大促");
        }
        return h.shownSelected == 2;
    }

    public static boolean onCouponPage(com.aurora.dock.GlassDockController.Holder h) {
        if (h == null) return false;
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

    public static boolean couponTextOnScreen(com.aurora.dock.GlassDockController.Holder h) {
        if (h == null || h.bar == null) return false;
        long now = android.os.SystemClock.uptimeMillis();
        if (now - h.pddCouponProbeAt < 1000L) return h.pddCouponProbeHit;
        h.pddCouponProbeAt = now;
        boolean hit = false;
        View root = h.bar.getRootView();
        if (root instanceof ViewGroup) {
            try {
                ArrayDeque<View> q = new ArrayDeque<View>();
                q.add((ViewGroup) root);
                int budget = 600;
                while (!q.isEmpty() && budget-- > 0) {
                    View v = q.poll();
                    if (!(v instanceof ViewGroup)) {
                        if (v instanceof android.widget.TextView && v.isShown()) {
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

    public static boolean videoTabByName(com.aurora.dock.GlassDockController.Holder h) {
        if (h == null) return false;
        String nm = h.shownName == null ? "" : h.shownName.trim();
        if (nm.length() == 0) return false;
        for (String want : com.aurora.dock.apps.pdd.PddPages.videoTabNames()) {
            if (want != null && nm.contains(want)) return true;
        }
        return false;
    }

    /**
     * 0.1.136：只看页面内容判断「在不在多多视频」。
     * 不依赖底栏 / 选中格（那两样在视频页本来就被藏掉或读不准）。
     */
    public static boolean videoPageByContent(com.aurora.dock.GlassDockController.Holder h) {
        try {
            if (h == null || h.bar == null) return false;
            View root = h.bar.getRootView();
            if (!(root instanceof ViewGroup)) return false;
            ViewGroup g = (ViewGroup) root;
            int sw = g.getWidth();
            int sh = g.getHeight();
            if (sw <= 0 || sh <= 0) return false;
            // 0.1.139（日志：判据一条都没命中，评论条那棵子树没扫到）：
            // 改成只看两个顶层特征，扫描从 DecorView 顶层开始、预算放到 3000。
            //   ① 顶部那排文字「直播 / 关注 / 短剧 / 推荐」任一出现 —— 这一页特有；
            //   ② 存在大面积视频表面（宽 ≥50% 屏、高 ≥35% 屏）。
            java.util.ArrayDeque<View> q = new java.util.ArrayDeque<View>();
            q.add(g);
            int budget = 3000;
            int videoW = 0, videoH = 0;
            while (!q.isEmpty() && budget-- > 0) {
                View v = q.poll();
                if (v == null) continue;
                try {
                    if (v.getVisibility() != View.VISIBLE) continue;
                    if (v == h.bar) continue;
                    if (h.layer != null && v == h.layer.view()) continue;
                    if (v instanceof android.widget.TextView) {
                        CharSequence t = ((android.widget.TextView) v).getText();
                        if (t != null) {
                            String tx = t.toString().trim();
                            if (tx.equals("直播") || tx.equals("关注") || tx.equals("短剧")
                                    || tx.equals("推荐") || tx.contains("发条友善的评论")) {
                                return true;
                            }
                        }
                    }
                    if (v instanceof android.view.SurfaceView || v instanceof android.view.TextureView) {
                        if (v.getWidth() > videoW) videoW = v.getWidth();
                        if (v.getHeight() > videoH) videoH = v.getHeight();
                    }
                    if (v instanceof ViewGroup) {
                        ViewGroup vg = (ViewGroup) v;
                        for (int i = 0, n = vg.getChildCount(); i < n; i++) q.add(vg.getChildAt(i));
                    }
                } catch (Throwable ignored) {
                }
            }
            return videoW >= sw * 0.5f && videoH >= sh * 0.35f;
        } catch (Throwable ignored) {
        }
        return false;
    }

    public static boolean videoLockStep(com.aurora.dock.GlassDockController.Holder h) {
        if (h == null) return false;
        long now = SystemClock.uptimeMillis();
        // 0.1.136（用户：只管判定隐藏）：进入判定加一条「只看页面内容」——
        // ① 底部评论占位文字（「发条友善的评论」/「说点什么」，那一页特有）
        // ② 或大面积视频表面（宽 ≥60% 屏、高 ≥45% 屏）
        // 不读底栏、不读选中格。解锁逻辑保持原样。
        // 0.1.140（用户：照以前的代码）：老版本就是「下标==1 或 名字含多多视频」，
        // 下标要连续两拍确认（转场那几帧会读到上一格）。
        if (h.shownSelected == 1) {
            if (h.videoHits < 2) h.videoHits++;
        } else {
            h.videoHits = 0;
        }
        boolean byIndex = h.videoHits >= 2;
        // 0.1.144（照参照实现）：它的规则是「原生底栏被宿主藏起来时，只有首页保留 dock」。
        // 拼多多进多多视频后宿主自己把底栏藏了 → 这里也要认这条。
        boolean barHidden = h.bar == null || !h.bar.isShown() || h.bar.getHeight() <= 0;
        boolean byBarHidden = barHidden && h.shownSelected != 0;
        if (videoTabByName(h) || byIndex || byBarHidden || videoPageByContent(h)) {
            if (!h.pddVideoLocked) {
                com.aurora.dock.Glass.log("Dock:多多视频 —— 进入即锁定隐藏（返回才解除）");
            }
            h.pddVideoLocked = true;
            h.pddVideoLockAt = now;
            h.pddBackHits = 0;
            return true;
        }
        if (!h.pddVideoLocked) return false;
        if (now - h.pddVideoLockAt < 800L) return true;
        String nm = h.shownName == null ? "" : h.shownName.trim();
        boolean readable = nm.length() > 0 || h.shownSelected >= 0;
        // 底栏自己都不在屏上了（视频页会被宿主藏掉）—— 这就是「还在里面翻视频」，
        // 读到的 shownSelected 是锁上之前那一格的旧值，不能拿它当「已返回」。
        boolean barShown = h.bar != null && h.bar.isShown();
        if (!readable || !barShown) {
            h.pddBackHits = 0;
            return true;
        }
        // 0.1.145：解锁收紧 —— 只有在首页（下标 0）且名字可读、且不含视频字样，连续两拍才算「返回」。
        boolean homeish = h.shownSelected == 0
                && nm.length() > 0
                && !nm.contains("多多视频");
        if (!homeish) {
            h.pddBackHits = 0;
            return true;
        }
        if (++h.pddBackHits >= 2) {
            h.pddVideoLocked = false;
            h.pddBackHits = 0;
            com.aurora.dock.Glass.log("Dock:多多视频 —— 已回到第 " + h.shownSelected + " 格「" + nm + "」，解除锁定");
            return false;
        }
        return true;
    }

    public static void takeOverBand(Activity act, com.aurora.dock.GlassDockController.Holder h) {
        if (h == null || h.bar == null) return;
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
            com.aurora.dock.Glass.log("Dock:拼多多状态 " + insetState(h) + " " + bandPaintState(h)
                    + " 让位=" + (INSET_DONE.containsKey(h.pddMainContent) ? "已做过" : "未做")
                    + " 采样=" + (h.backdrop == null ? "无" : h.backdrop.stateNote())
                    + " 画=" + h.pddPaintCalls + "/失败" + h.pddPaintFails
                    + " 取景上移=" + (h.pddShift ? "开" : "关")
                    + " 票=" + h.pddSelVotes[0] + "/" + h.pddSelVotes[1] + "/" + h.pddSelVotes[2]
                    + "/" + h.pddSelVotes[3] + "/" + h.pddSelVotes[4]);
        }
    }

    public static void contentInset(Activity act, com.aurora.dock.GlassDockController.Holder h) {
        if (h == null || h.bar == null) return;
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
                content.setPadding(content.getPaddingLeft(), content.getPaddingTop(),
                        content.getPaddingRight(), 0);
                changed = true;
            }
            INSET_DONE.put(content, Boolean.TRUE);
            if (!changed) return;
            content.setLayoutParams(lp);
            content.requestLayout();
            com.aurora.dock.Glass.log("Dock:拼多多内容让位（主内容 " + content.getClass().getSimpleName()
                    + "，这个实例只写这一次）");
        } catch (Throwable ignored) {
        }
    }

    public static View pageKey(com.aurora.dock.GlassDockController.Holder h) {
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

    public static String bandPaintState(com.aurora.dock.GlassDockController.Holder h) {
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

    public static String insetState(com.aurora.dock.GlassDockController.Holder h) {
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
