package com.aurora.dock.apps.instagram;

import android.app.Activity;
import android.content.res.Resources;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;

import com.aurora.dock.Glass;

import java.util.ArrayList;

/**
 * Instagram 内容铺到屏底：把 pager / 主容器那条链延伸到窗口底边，
 * 同时把 Reels 的 overlay 锚点补回原生位置。
 *
 * 现象一（2026-12-16 用户截图）：Reels 视频下方一大块黑 —— pager 停在原生
 * tab_bar 上沿，tab_bar 被我们 alpha 遮罩后，那一条只剩黑底，Dock 上方留黑带。
 * 现象二（0.2.22 真机）：黑带消了，但 Reels 右侧操作栏 / 文案 / 作者行
 * 跟着下沉到 Dock 背后。根因是延伸把 pager 拉高了原生栏那么一截，
 * Reels item 跟着变高，而 overlay 是锚在 item 底边的（item 内部并没有
 * 替我们预留 tab_bar 的 bottom padding，原生靠 pager 本身停在栏上沿）。
 *
 * 这里照 LiquidTab 的 IG 适配（extendFeedUnderGlassBar）做最小延伸：
 * 只动 swipeable_tab_view_pager 与 layout_container_main 这条祖先链 ——
 * height=MATCH_PARENT、bottomMargin=0、父容器 paddingBottom（<=60dp，
 * 就是给 tab_bar 预留的那截）清零。不归零底栏、不套负边距：
 * feed 只是多露一截列表（不放大），Reels 视频面铺到 Dock 背后。
 *
 * 下沉补偿：延伸量 = 原生栏高度（pager 底边下移的距离）。把 Reels 的
 * overlay 组件（右侧操作栏 clips_ufi_component、左下作者/文案所在的
 * clips_media_info_component，找不到时退到 caption/author 组件）整体
 * translationY 上移延伸量，锚点回到原生位置；视频面不动，仍铺满屏底。
 * 只用 translation，不改 overlay 的布局参数，宿主回收 item 也不受影响；
 * 嵌套命中的只补偿最外层，防双重上移。
 *
 * 每轮 tick 调用，幂等：已经铺满的链、已经补偿的 overlay 一像素都不碰。
 */
public final class InstagramExtend {

    private InstagramExtend() {}

    private static int pagerId;
    private static int mainId;
    /** Reels overlay 组件 id（右侧操作栏 / 左下媒体信息），0 = 还没解析。 */
    private static int[] overlayIds;
    private static boolean logged;
    private static boolean loggedComp;

    public static void apply(Activity act, ViewGroup bar, int origBarH) {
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
            if (overlayIds == null) {
                overlayIds = new int[]{
                        res.getIdentifier("clips_ufi_component", "id", pkg),
                        res.getIdentifier("clips_media_info_component", "id", pkg),
                        res.getIdentifier("clips_caption_component", "id", pkg),
                        res.getIdentifier("clips_author_info_component", "id", pkg),
                };
            }
            boolean changed = false;
            View pager = null;
            if (pagerId != 0) {
                pager = rootGroup.findViewById(pagerId);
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
            // 延伸量 = 原生栏高度：pager 底边从栏上沿下移到窗口底边的距离。
            int ext = bar.getHeight() > 0 ? bar.getHeight() : origBarH;
            if (ext > 0 && pager != null) {
                int n = compensateOverlay(pager, ext, rootGroup.getHeight());
                if (n > 0 && !loggedComp) {
                    loggedComp = true;
                    Glass.log("Dock:Instagram Reels overlay 已上移补偿 " + ext
                            + "px（" + n + " 个组件，操作栏/文案回原生位）");
                }
            }
        } catch (Throwable ignored) {
        }
    }

    /**
     * 在 pager 子树里找 Reels overlay 组件，translationY 上移延伸量。
     * 只补偿最外层命中（祖先已命中就跳过后代），防作者/文案被双重上移。
     * 节点数设上限，tick 里跑也不能拖宿主帧率。
     */
    private static int compensateOverlay(View pager, int ext, int rootH) {
        ArrayList<View> hits = new ArrayList<View>();
        int[] budget = new int[]{4000};
        collect(pager, hits, budget, 0);
        // 主组件（ufi/media_info）在场时，caption/author 兜底 id 一律不碰：
        // 它们在 feed 帖子里也存在，误伤会让帖子简介上移消失。
        boolean hasPrimary = false;
        for (View v : hits) {
            if (v.getId() == overlayIds[0] || v.getId() == overlayIds[1]) {
                hasPrimary = true;
                break;
            }
        }
        int n = 0;
        int[] loc = new int[2];
        for (View v : hits) {
            if (hasHitAncestor(v, hits)) continue;
            boolean primary = v.getId() == overlayIds[0] || v.getId() == overlayIds[1];
            // 只补偿真正锚在屏底的 Reels overlay：pager 里同时挂着 feed 等
            // 其他 tab 页，feed 的 clips/caption 组件位置在列表中段，
            // 一并上移会让帖子简介错位/被媒体盖住（用户反馈简介老消失）。
            boolean anchored = false;
            if (rootH > 0 && v.isShown() && v.getHeight() > 0) {
                v.getLocationInWindow(loc);
                int bottom = loc[1] + v.getHeight();
                // 未补偿时 overlay 底边应贴近窗口底（延伸后锚 item 底边）；
                // 已补偿时底边上移了 ext。两种状态都认，容差给一截。
                anchored = bottom >= rootH - ext - ext / 2
                        && loc[1] > rootH / 3;
            }
            if ((!primary && hasPrimary) || !anchored) {
                // 不是 Reels overlay：还原此前可能误设的上移。
                if (Math.abs(v.getTranslationY() + ext) <= 1f) {
                    v.setTranslationY(0f);
                }
                continue;
            }
            if (Math.abs(v.getTranslationY() + ext) > 1f) {
                v.setTranslationY(-ext);
            }
            n++;
        }
        return n;
    }

    private static void collect(View view, ArrayList<View> hits, int[] budget, int depth) {
        if (view == null || budget[0]-- <= 0 || depth > 24) return;
        int id = view.getId();
        if (id != View.NO_ID) {
            for (int oid : overlayIds) {
                if (oid != 0 && id == oid) {
                    hits.add(view);
                    break;
                }
            }
        }
        if (view instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) view;
            for (int i = 0; i < g.getChildCount(); i++) {
                collect(g.getChildAt(i), hits, budget, depth + 1);
            }
        }
    }

    private static boolean hasHitAncestor(View view, ArrayList<View> hits) {
        ViewParent p = view.getParent();
        while (p instanceof View) {
            if (hits.contains(p)) return true;
            p = ((View) p).getParent();
        }
        return false;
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
