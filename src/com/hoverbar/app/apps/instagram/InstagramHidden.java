package com.hoverbar.app.apps.instagram;

import android.view.View;

import com.hoverbar.app.Glass;
import com.hoverbar.app.UnifiedDock;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Instagram 本家全藏记账：加号菜单和 Reels 文案展开是两个来源，
 * 不能共用一个开关。一边恢复只放掉自己那一份，另一边还藏着时
 * Dock 继续全藏；两个来源都放掉才恢复。只在 Instagram 分类内
 * 记账，共享层 UnifiedDock 的 externalHidden 口径不变，其它
 * 宿主不受影响。
 */
final class InstagramHidden {

    private InstagramHidden() {}

    static final String SOURCE_PLUS = "加号菜单";
    static final String SOURCE_CAPTION = "Reels文案";

    private static final Set<String> SOURCES = new LinkedHashSet<>();
    private static View barRef;

    static synchronized void set(View bar, String source, boolean hidden) {
        if (bar != null) barRef = bar;
        boolean changed = hidden ? SOURCES.add(source) : SOURCES.remove(source);
        if (barRef != null) {
            UnifiedDock.setExternalHiddenExternal(barRef, !SOURCES.isEmpty());
        }
        if (changed) {
            Glass.log("Instagram:全藏记账 来源=" + source
                    + " 状态=" + (hidden ? "藏" : "放")
                    + " 仍藏来源=" + (SOURCES.isEmpty() ? "无" : SOURCES.toString())
                    + " Dock=" + (SOURCES.isEmpty() ? "恢复" : "继续全藏"));
        }
    }

    /** 只放加号这一份并带动画恢复；文案来源还藏着时不动画、不露 Dock。 */
    static synchronized void restorePlusAnimated(View bar, long durationMs,
                                                 float fromTranslationYPx) {
        if (bar != null) barRef = bar;
        boolean changed = SOURCES.remove(SOURCE_PLUS);
        if (barRef != null && SOURCES.isEmpty()) {
            UnifiedDock.restoreExternalHiddenAnimatedExternal(
                    barRef, durationMs, fromTranslationYPx);
        } else if (barRef != null) {
            UnifiedDock.setExternalHiddenExternal(barRef, true);
        }
        if (changed) {
            Glass.log("Instagram:全藏记账 来源=" + SOURCE_PLUS
                    + " 状态=放 仍藏来源="
                    + (SOURCES.isEmpty() ? "无" : SOURCES.toString())
                    + " Dock=" + (SOURCES.isEmpty()
                            ? "动画恢复" : "继续全藏"));
        }
    }

    static synchronized boolean isHiddenBy(String source) {
        return SOURCES.contains(source);
    }

    /** 新栏登记时把当前记账结果补到新栏上（创建页新 Activity 等）。 */
    static synchronized void reapply(View bar) {
        if (bar == null) return;
        barRef = bar;
        UnifiedDock.setExternalHiddenExternal(bar, !SOURCES.isEmpty());
    }
}
