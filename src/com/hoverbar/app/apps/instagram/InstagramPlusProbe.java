package com.hoverbar.app.apps.instagram;

import android.view.View;
import android.view.ViewGroup;

import com.hoverbar.app.Glass;

import java.util.Collections;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Instagram 首页/我的左上角 + 菜单的日志识别（2026-12-26 用户真机：
 * 首页左上角 + 时 Dock 还在，问「没找到？」，要求实在不行弄日志识别）。
 *
 * <p>上一版认的 action_sheet_container / universal_creation_menu_*
 * 三个 id 用 aapt dump resources 按 :id/ 类型核对过官方包
 * 460.0.0.45.74，都是真 id，不是布局名冒充；但真机点 + 时 Dock
 * 还在，说明菜单实际走的容器可能不是这三个（新版菜单可能换成
 * Compose/其它 sheet 容器，attach 进来的 View 没有这些 id）。
 * 只靠猜 id 会一直猜错，所以这版两件事一起做：
 * <ol>
 *   <li>隐藏信号扩到官方包里核对存在的同类 sheet 容器和 action
 *       sheet 行 id（任一出现且实测显示中、非空，Dock 全藏）；</li>
 *   <li>日志识别：attach 进来的 View 只要 id 或类名带
 *       sheet/creation/menu/dialog/popup/modal，或者是无 id 的
 *       Compose/Litho 大层，就记一行候选日志（id、类名、显示中、
 *       子 View 数、父链、布局后实测位置），同一种只记一次、
 *       最多 80 种防刷屏。点 + 后看日志「Instagram:加号识别」
 *       几行：哪一行是菜单打开那一刻新出现的，菜单就是那个容器
 *       画的，下一版按那一行精确认，不再猜。</li>
 * </ol>
 * 候选日志只记账、不参与显隐判据；显隐仍只认下面列明的 id，
 * 不扫页面、不拿几何猜页面。
 */
final class InstagramPlusProbe {

    private InstagramPlusProbe() {}

    /** 已认隐藏信号 id（全部按 :id/ 类型核对过 460 包 resources）。 */
    private static boolean recognized(String e) {
        return "bottom_sheet_container".equals(e)
                || "bottom_sheet_container_view".equals(e)
                || "bottom_sheet_background_container".equals(e)
                || "bottom_sheet_content_container".equals(e)
                || "clips_bottom_sheet_fragment_transaction_view".equals(e)
                || "compose_bottom_sheet_container".equals(e)
                || "transparent_bottom_sheet_container".equals(e)
                // 左上角 + 菜单（universal creation menu / action sheet）
                || "action_sheet_container".equals(e)
                || "sc_action_sheet_container".equals(e)
                || "action_sheet_row_text_view".equals(e)
                || "universal_creation_menu_instants".equals(e)
                || "universal_creation_menu_story_highlight".equals(e)
                || "universal_creation_menu_row_badge_stub".equals(e)
                // 同类 sheet 容器：菜单若换容器走这些，同样全藏
                || "design_bottom_sheet".equals(e)
                || "bottom_sheet".equals(e)
                || "stacked_timeline_bottom_sheet".equals(e)
                || "basel_stacked_timeline_bottom_sheet".equals(e)
                || "custom_bottom_sheet_fragment_transaction_view_1".equals(e)
                || "custom_bottom_sheet_fragment_transaction_view_2".equals(e)
                || "profile_bottom_sheet_fragment_transaction_view".equals(e)
                || "cds_bottom_sheet_screen_data".equals(e);
    }

    private static final Set<String> LOGGED =
            Collections.newSetFromMap(new ConcurrentHashMap<String, Boolean>());
    private static final int LOG_CAP = 80;

    /**
     * attach 时调用（UnifiedDock 对每个 attach 的 View 问一次
     * isHideSignal）：返回 true = 已认隐藏信号；候选容器顺手记
     * 日志识别行。
     */
    static boolean isHideSignal(View v) {
        try {
            String e = entryName(v);
            boolean hit = e != null && recognized(e);
            maybeLogCandidate(v, e, hit);
            return hit;
        } catch (Throwable t) {
            return false;
        }
    }

    private static String entryName(View v) {
        try {
            int id = v.getId();
            if (id == View.NO_ID) return null;
            return v.getResources().getResourceEntryName(id);
        } catch (Throwable t) {
            return null;
        }
    }

    private static boolean candidate(String e, String cls) {
        String idPart = e == null ? "" : e.toLowerCase(Locale.ROOT);
        String clsPart = cls.toLowerCase(Locale.ROOT);
        return idPart.contains("sheet") || idPart.contains("creation")
                || idPart.contains("menu") || idPart.contains("dialog")
                || idPart.contains("popup") || idPart.contains("modal")
                || clsPart.contains("sheet") || clsPart.contains("dialog")
                || clsPart.contains("modal") || clsPart.contains("popup")
                || clsPart.contains("creationmenu")
                // 无 id 的 Compose/Litho 层：菜单若是 Compose 画的，
                // attach 进来的就是这种层，靠布局后实测位置识别。
                || (e == null && (clsPart.contains("composeview")
                        || clsPart.contains("lithoview")));
    }

    private static void maybeLogCandidate(final View v, final String e,
                                          final boolean hit) {
        final String cls = v.getClass().getName();
        if (!candidate(e, cls)) return;
        String key = (e == null ? "(无id)" : e) + "|" + cls;
        synchronized (LOGGED) {
            if (LOGGED.size() >= LOG_CAP || !LOGGED.add(key)) return;
        }
        final int kids = v instanceof ViewGroup
                ? ((ViewGroup) v).getChildCount() : -1;
        Glass.log("Instagram:加号识别 " + (hit ? "已认隐藏信号" : "候选未认")
                + " id=" + (e == null ? "(无id)" : e)
                + " 类=" + cls
                + " 显示中=" + v.isShown()
                + " 子View=" + kids
                + " 父链=" + parentChain(v));
        // attach 时尺寸多半还没量出来，布局后再记一行实测位置：
        // 菜单容器贴底、近整宽，日志里一眼能认出是哪一层。
        try {
            v.post(() -> {
                try {
                    int[] loc = new int[2];
                    v.getLocationOnScreen(loc);
                    Glass.log("Instagram:加号识别实测 id="
                            + (e == null ? "(无id)" : e)
                            + " 类=" + cls
                            + " 显示中=" + v.isShown()
                            + " 位置=" + loc[0] + "," + loc[1]
                            + " 尺寸=" + v.getWidth() + "x" + v.getHeight()
                            + " 子View=" + (v instanceof ViewGroup
                                    ? ((ViewGroup) v).getChildCount() : -1));
                } catch (Throwable ignored) {}
            });
        } catch (Throwable ignored) {}
    }

    /** 父链最多 6 层：类名简单名 + id 名，认菜单装在哪个容器里。 */
    private static String parentChain(View v) {
        StringBuilder sb = new StringBuilder();
        View cur = v;
        for (int i = 0; i < 6 && cur != null; i++) {
            if (i > 0) sb.append(" <- ");
            String name = cur.getClass().getSimpleName();
            sb.append(name.length() > 0 ? name : cur.getClass().getName());
            String e = entryName(cur);
            if (e != null) sb.append('#').append(e);
            Object p = cur.getParent();
            cur = p instanceof View ? (View) p : null;
        }
        return sb.toString();
    }
}
