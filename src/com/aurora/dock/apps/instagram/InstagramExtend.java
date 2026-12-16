package com.aurora.dock.apps.instagram;

import android.app.Activity;
import android.content.res.Resources;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;

import com.aurora.dock.Glass;

/**
 * Instagram 内容铺到屏底：把 pager / 主容器那条链延伸到窗口底边。
 *
 * 现象（2026-12-16 用户截图）：Reels 视频下方一大块黑 —— pager 停在原生
 * tab_bar 上沿，tab_bar 被我们 alpha 遮罩后，那一条只剩黑底，Dock 上方留黑带。
 * 此前 IG 改成「布局一个像素不动」是为了防信息流放大 / Reels 下沉，但代价
 * 就是这条黑带。
 *
 * 这里照 LiquidTab 的 IG 适配（extendFeedUnderGlassBar）做最小延伸：
 * 只动 swipeable_tab_view_pager 与 layout_container_main 这条祖先链 ——
 * height=MATCH_PARENT、bottomMargin=0、父容器 paddingBottom（<=60dp，
 * 就是给 tab_bar 预留的那截）清零。不归零底栏、不套负边距、不拉内容容器
 * 高度之外的任何东西：feed 只是多露一截列表，Reels 视频面铺到 Dock 背后，
 * 右侧操作栏 / 文案的锚点在 item 内部自带 bottom padding，不跟着乱跑。
 *
 * 每轮 tick 调用，幂等：已经铺满的链一像素都不碰。
 */
public final class InstagramExtend {

    private InstagramExtend() {}

    private static int pagerId;
    private static int mainId;
    private static boolean logged;

    public static void apply(Activity act, ViewGroup bar) {
        try {
            if (act == null || bar == null) return;
            View root = bar.getRootView();
            if (!(root instanceof ViewGroup)) return;
            ViewGroup rootGroup = (ViewGroup) root;
            Resources res = act.getResources();
            String pkg = act.getPackageName();
            if (pagerId == 0) {
                pagerId = res.getIdentifier("swipeable_tab_view_pager", "id", pkg);
            }
            if (mainId == 0) {
                mainId = res.getIdentifier("layout_container_main", "id", pkg);
            }
            boolean changed = false;
            if (pagerId != 0) {
                View pager = rootGroup.findViewById(pagerId);
                if (pager != null) changed |= extendChain(pager, rootGroup);
            }
            if (mainId != 0) {
                View main = rootGroup.findViewById(mainId);
                if (main != null) changed |= extendChain(main, rootGroup);
            }
            if (changed && !logged) {
                logged = true;
                Glass.log("Dock:Instagram 内容链已延伸到屏底（pager/main 容器）");
            }
        } catch (Throwable ignored) {
        }
    }

    /** 沿祖先链往上：每层 height 拉满、bottomMargin 清零、父 paddingBottom 清零。 */
    private static boolean extendChain(View view, ViewGroup root) {
        boolean changed = false;
        int maxPad = (int) (view.getResources().getDisplayMetrics().density * 60f);
        View cur = view;
        for (int depth = 0; depth < 12; depth++) {
            ViewParent parent = cur.getParent();
            if (!(parent instanceof ViewGroup)) break;
            ViewGroup parentGroup = (ViewGroup) parent;
            ViewGroup.LayoutParams lp = cur.getLayoutParams();
            if (lp != null) {
                boolean dirty = false;
                if (lp.height != ViewGroup.LayoutParams.MATCH_PARENT) {
                    lp.height = ViewGroup.LayoutParams.MATCH_PARENT;
                    dirty = true;
                }
                if (lp instanceof ViewGroup.MarginLayoutParams) {
                    ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) lp;
                    if (mlp.bottomMargin != 0) {
                        mlp.bottomMargin = 0;
                        dirty = true;
                    }
                }
                if (dirty) {
                    cur.setLayoutParams(lp);
                    changed = true;
                }
            }
            if (parentGroup != root) {
                int padBottom = parentGroup.getPaddingBottom();
                if (padBottom >= 1 && padBottom <= maxPad) {
                    parentGroup.setPadding(parentGroup.getPaddingLeft(),
                            parentGroup.getPaddingTop(),
                            parentGroup.getPaddingRight(), 0);
                    changed = true;
                }
            }
            if (parentGroup == root) break;
            if (parentGroup.getHeight() > 0
                    && parentGroup.getHeight() >= root.getHeight() - 1) break;
            cur = parentGroup;
        }
        return changed;
    }
}
