package com.hoverbar.app.apps.instagram;

import android.view.View;
import android.view.ViewGroup;

import com.hoverbar.app.Glass;

import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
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
 * 只靠猜 id 会一直猜错，0.2.152 扩充 id 后真机仍不隐藏。左上角
 * + 已改认按钮点击信号（InstagramPlus，旧扫描时期生效过的路），
 * universal_creation_menu_* 三个被否定的 id 已删；这里保留两件事：
 * <ol>
 *   <li>评论/分享/更多弹层的已认 sheet 容器 id（任一出现且实测
 *       显示中、非空，Dock 全藏），并登记给 InstagramPlus 做
 *       菜单证据实测；</li>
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
                // action sheet 保留给分享/更多弹层；左上角 + 菜单不再
                // 靠容器 id 认（universal_creation_menu_* 三个已被真机
                // 证据否定并删除，+ 改认按钮点击信号，见 InstagramPlus）
                || "action_sheet_container".equals(e)
                || "sc_action_sheet_container".equals(e)
                || "action_sheet_row_text_view".equals(e)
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
            if (hit) {
                RECOGNIZED.add(v);
                RECOGNIZED_AT.put(v, android.os.SystemClock.uptimeMillis());
            }
            maybeLogCandidate(v, e, hit);
            return hit;
        } catch (Throwable t) {
            return false;
        }
    }

    /** 已认 sheet 容器登记表：给 InstagramPlus 做菜单证据实测用。 */
    private static final Set<View> RECOGNIZED =
            Collections.newSetFromMap(new WeakHashMap<View, Boolean>());
    /** 已认 sheet 容器挂载时刻：新鲜证据和常驻容器靠它加基线区分。 */
    private static final Map<View, Long> RECOGNIZED_AT =
            Collections.synchronizedMap(new WeakHashMap<View, Long>());

    /** 已认 sheet 容器当前有没有显示中且非空的（实测，不猜）。 */
    static boolean anyRecognizedShown() {
        synchronized (RECOGNIZED) {
            for (View v : RECOGNIZED) {
                if (v != null && v.isAttachedToWindow() && v.isShown()
                        && (!(v instanceof ViewGroup)
                                || ((ViewGroup) v).getChildCount() > 0)) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * 点 + 当刻已显示的已认 sheet 容器快照。允许叶子层（子 View 数
     * 为 0）：新鲜证据靠不在基线里或点击后新挂上区分，常驻的在
     * 基线里不会误认。
     */
    static Set<View> recognizedShownSnapshot() {
        Set<View> out = Collections.newSetFromMap(new WeakHashMap<View, Boolean>());
        synchronized (RECOGNIZED) {
            for (View v : RECOGNIZED) {
                if (v != null && v.isAttachedToWindow() && v.isShown()
                        && v.getWidth() > 0 && v.getHeight() > 0) {
                    out.add(v);
                }
            }
        }
        return out;
    }

    /** 点 + 当刻已认 sheet 容器的子 View 数快照（常驻填内容判据）。 */
    static Map<View, Integer> recognizedKidsSnapshot() {
        Map<View, Integer> out = new WeakHashMap<>();
        synchronized (RECOGNIZED) {
            for (View v : RECOGNIZED) {
                if (v != null) {
                    out.put(v, v instanceof ViewGroup
                            ? ((ViewGroup) v).getChildCount() : -1);
                }
            }
        }
        return out;
    }

    /**
     * 新鲜已认 sheet 证据：点击后新挂上、或点击当刻不在已显示基线
     * 里、现在实测显示中且宽高大于 0。子 View 数不设闸（Litho/
     * Compose 叶子层常为 0），位置尺寸只记日志不当判据。
     * 没有返回 null。
     */
    static String freshRecognizedEvidence(Set<View> baseline,
                                          Map<View, Integer> baselineKids,
                                          long clickAt) {
        synchronized (RECOGNIZED) {
            for (View v : RECOGNIZED) {
                if (v == null || !v.isAttachedToWindow() || !v.isShown()
                        || v.getWidth() <= 0 || v.getHeight() <= 0) continue;
                Long at = RECOGNIZED_AT.get(v);
                boolean freshAttach = at != null && at >= clickAt - 50L;
                boolean freshShown = baseline == null || !baseline.contains(v);
                int kids = v instanceof ViewGroup
                        ? ((ViewGroup) v).getChildCount() : -1;
                Integer baseKids = baselineKids == null ? null : baselineKids.get(v);
                // sheet chrome 可能预先常驻挂好，打开时只是填内容：
                // 常驻容器子 View 从空变有也算新鲜证据。
                boolean filled = baseKids != null && kids > baseKids;
                if (!freshAttach && !freshShown && !filled) continue;
                String e = entryName(v);
                return "已认sheet容器" + (freshAttach ? "新挂上"
                        : filled && !freshShown ? "常驻填内容" : "新显示")
                        + " id=" + (e == null ? "(无id)" : e)
                        + " 类=" + v.getClass().getName()
                        + " 子View=" + (v instanceof ViewGroup
                                ? ((ViewGroup) v).getChildCount() : -1)
                        + " 尺寸=" + v.getWidth() + "x" + v.getHeight();
            }
        }
        return null;
    }

    /** 候选容器口径（与日志识别同一套）：只记账，不当隐藏判据。 */
    static boolean isCandidate(View v) {
        try {
            return candidate(entryName(v), v.getClass().getName());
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
            if (LOGGED.size() >= LOG_CAP || LOGGED.contains(key)) return;
        }
        final int kids = v instanceof ViewGroup
                ? ((ViewGroup) v).getChildCount() : -1;
        boolean sent = InstagramLog.keyOnce("probe-" + key, "Instagram:加号识别 " + (hit ? "已认隐藏信号" : "候选未认")
                + " id=" + (e == null ? "(无id)" : e)
                + " 类=" + cls
                + " 显示中=" + v.isShown()
                + " 子View=" + kids
                + " 父链=" + parentChain(v), v.getContext());
        if (!sent) return;
        synchronized (LOGGED) { LOGGED.add(key); }
        // attach 时尺寸多半还没量出来，布局后再记一行实测位置：
        // 菜单容器贴底、近整宽，日志里一眼能认出是哪一层。
        try {
            v.post(() -> {
                try {
                    int[] loc = new int[2];
                    v.getLocationOnScreen(loc);
                    InstagramLog.keyOnce("probe-measured-" + key, "Instagram:加号识别实测 id="
                            + (e == null ? "(无id)" : e)
                            + " 类=" + cls
                            + " 显示中=" + v.isShown()
                            + " 位置=" + loc[0] + "," + loc[1]
                            + " 尺寸=" + v.getWidth() + "x" + v.getHeight()
                            + " 子View=" + (v instanceof ViewGroup
                                    ? ((ViewGroup) v).getChildCount() : -1),
                            v.getContext());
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
