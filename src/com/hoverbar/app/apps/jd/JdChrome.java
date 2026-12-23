package com.hoverbar.app.apps.jd;

import android.app.Activity;
import android.graphics.Rect;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.ViewGroup;
import android.widget.TextView;

import com.hoverbar.app.Glass;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.WeakHashMap;

/**
 * 京东自家页面规则：只保留选中格探针。
 *
 * 选中：原生只读出 3 格、声明补齐 5 格，平台 isSelected 递归扫描会先命中
 * 消息格子树里的标记（打开内容是首页、选中却画在消息，0.2.28 真机）。
 * 这里按底栏标签文字颜色自认：京东选中标签是品牌红，未选中灰，
 * 认到直接返回声明五格序号，平台探针优先、不再走 isSelected/currentTab。
 *
 * 结算栏：旧法全树 DFS 逐节点 hasText 子树递归，京东 pager 五页全高
 * 不剪枝，8000 预算常耗尽在购物车页之前，认不到就不抬。改文字命中
 * 先行：单趟 DFS 只找带「结算/全选/合计」的文字节点（屏外 pager 邻页
 * 横向剪枝），命中后爬祖先到整宽栏容器，translationY 抬到 Dock 上沿
 * 上方 4dp，触摸跟随、不动原生布局；布局监听同帧扫描、pre-draw 守卫
 * 防宿主刷回位移，切页不再命中时还原。
 *
 * 2026-12-16 日志实证（0.2.30 22:10 购物车页）：上抬=0 hits=0
 * visited=266——新版购物车结算栏不在 View 文字树里（Compose/自绘），
 * 文字判据恒零命中。兜底两路（仅购物车格选中时）：①几何认整宽底栏
 * 容器（排除原生底栏祖先链与自家玻璃层）直接 translationY 抬；
 * ②结算栏在整高 ComposeView 画布内时，用无障碍语义节点确认「结算」
 * 及其底边，把 ComposeView 高度缩短相应量、底锚内容顶到 Dock 上方，
 * 离开购物车还原。近失诊断带候选/语义底边，下次日志可定点。
 *
 * 2026-12-17 用户反馈结算还是没抬高（日志 01:43 上传无京东段、审计）：
 * 旧兜底三道门槛任一卡住就整路不走——文字有杂命中（hits 非空）但爬栏
 * 失败时兜底被 hits.isEmpty() 挡掉；选中探针认不出（-1）时 cartTab
 * 为假、兜底整路跳过；语义搜索正序 3000 预算耗在商品列表、结算节点
 * 在树尾够不着，且给 ComposeView 加 padding 对 Compose 内容不起作用
 * （内容照样铺满画布）。改：兜底只看 matched 是否为空；探针认不出时
 * 语义「结算」在 Dock 带内本身即购物车实证、照走；语义逆序搜+预算
 * 放宽；顶起改缩高度（底锚栏上移、列表视口变矮），不再用 padding。
 */
public final class JdChrome {

    private JdChrome() {}

    // ------------------------------------------------------------ 选中探针

    private static String probeSig = "";

    /** 按标签文字颜色认选中格，返回声明五格序号；认不出返回 -1。 */
    public static int probeSelected(ViewGroup bar) {
        try {
            if (bar == null) return -1;
            String[] labels = JdAssets.fixedLabels();
            int[] colors = new int[labels.length];
            boolean[] found = new boolean[labels.length];
            collectLabels(bar, labels, colors, found, 0, new int[]{4000});
            int got = 0;
            for (boolean f : found) if (f) got++;
            if (got < 3) return -1;
            // 品牌红（accent #E2231A 一带）直接认。
            for (int i = 0; i < labels.length; i++) {
                if (!found[i]) continue;
                int c = colors[i];
                int r = (c >> 16) & 0xFF, g = (c >> 8) & 0xFF, b = c & 0xFF;
                if (r > 170 && r - g > 70 && r - b > 70) return logProbe(i, colors, found);
            }
            // 离群色：其余格同色、只有一格不同，那格就是选中。
            for (int i = 0; i < labels.length; i++) {
                if (!found[i]) continue;
                int same = 0, diff = 0;
                for (int j = 0; j < labels.length; j++) {
                    if (j == i || !found[j]) continue;
                    if (nearColor(colors[i], colors[j])) same++; else diff++;
                }
                if (diff >= 2 && same == 0) return logProbe(i, colors, found);
            }
        } catch (Throwable ignored) {
        }
        return -1;
    }

    private static void collectLabels(View v, String[] labels, int[] colors,
                                      boolean[] found, int depth, int[] budget) {
        if (v == null || depth > 12 || budget[0]-- <= 0) return;
        if (v.getVisibility() == View.VISIBLE) {
            CharSequence t = v instanceof TextView
                    ? ((TextView) v).getText() : v.getContentDescription();
            if (t != null) {
                String s = t.toString().trim();
                for (int i = 0; i < labels.length; i++) {
                    if (!found[i] && labels[i].equals(s)
                            && v instanceof TextView) {
                        found[i] = true;
                        colors[i] = ((TextView) v).getCurrentTextColor();
                    }
                }
            }
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                collectLabels(g.getChildAt(i), labels, colors, found, depth + 1, budget);
            }
        }
    }

    private static boolean nearColor(int a, int b) {
        return Math.abs(((a >> 16) & 0xFF) - ((b >> 16) & 0xFF)) < 24
                && Math.abs(((a >> 8) & 0xFF) - ((b >> 8) & 0xFF)) < 24
                && Math.abs((a & 0xFF) - (b & 0xFF)) < 24;
    }

    private static int logProbe(int idx, int[] colors, boolean[] found) {
        StringBuilder sb = new StringBuilder();
        sb.append(idx).append(':');
        for (int i = 0; i < colors.length; i++) {
            sb.append(found[i] ? Integer.toHexString(colors[i]) : "-").append(',');
        }
        if (!sb.toString().equals(probeSig)) {
            probeSig = sb.toString();
            Glass.log("Dock:京东选中探针=" + idx + " 标签色=" + sb);
        }
        return idx;
    }
}

