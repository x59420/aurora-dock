package com.aurora.dock;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.Outline;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;

/**
 * 微信「＋」菜单 / 长按消息菜单：把那颗弹层改成**一整块玻璃胶囊**。
 *
 * 微信自己的弹层是「白底 + 直角 + 里面若干条分隔线」，视觉上碎。这里：
 *   · 弹层窗口自己的底色刷成透明（直角那圈先撤掉）；
 *   · 里面那块面板换成大圆角的一整块（和顶栏胶囊同一套材质观感）；
 *   · 面板里的分隔细线压掉 —— 就是 iOS 8.0.81 那种「一整块」。
 *
 * 只动背景 / 圆角 / 细线，绝不动弹层里按钮的 id、点击、布局顺序。
 */
final class WxGlassPanel {

    private static final int TAG_DONE = 0x7E570001;

    static void restyle(Activity act, View content) {
        if (act == null || content == null) return;
        try {
            if (content.getTag(TAG_DONE) != null) return;
            content.setTag(TAG_DONE, Boolean.TRUE);
            float density = act.getResources().getDisplayMetrics().density;
            boolean dark = WxTheme.isDark(act);
            int radius = (int) (18f * density + 0.5f);
            View panel = findPanel(content);
            if (panel == null) return;
            // 整屏的弹层（表情面板、朋友圈浮层、全屏 dialog）不动：那本来就该是整块，
            // 硬套个小圆角反而把微信自己的版式改歪。只改「菜单 / 面板」这类小块。
            try {
                int sw = act.getResources().getDisplayMetrics().widthPixels;
                int sh2 = act.getResources().getDisplayMetrics().heightPixels;
                int w = panel.getWidth() > 0 ? panel.getWidth() : content.getWidth();
                int h = panel.getHeight() > 0 ? panel.getHeight() : content.getHeight();
                if (w >= sw * 0.96f && h >= sh2 * 0.85f) return;
            } catch (Throwable ignored) {
            }
            panel.setBackground(newPanelBg(dark, radius));
            final float r = radius;
            panel.setClipToOutline(true);
            panel.setOutlineProvider(new ViewOutlineProvider() {
                @Override
                public void getOutline(View view, Outline outline) {
                    outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), r);
                }
            });
            // 分隔线 / 直角小块：只在弹层内部找，窄到 2dp 以下、宽过半的都当分隔线压掉。
            clearDividers(content, density, 0);
            // 弹层里还有别的白底直角块（分组标题、分区容器）：给它同样的圆角，省得露出尖角。
            roundInner(content, density, radius, 0);
            Glass.log("面板:「" + content.getClass().getSimpleName() + "」已改成一整块玻璃胶囊");
        } catch (Throwable t) {
            Glass.warnOnce("wx-panel", "弹层改成胶囊失败 " + t);
        }
    }

    /** 弹层外面那一圈（PopupWindow 自己的背景）刷透明：否则圆角外面还有直角。 */
    static void clearWindowBg(Object popupWindow) {
        try {
            if (popupWindow instanceof android.widget.PopupWindow) {
                android.widget.PopupWindow pw = (android.widget.PopupWindow) popupWindow;
                Drawable old = pw.getBackground();
                if (old instanceof ColorDrawable
                        && ((ColorDrawable) old).getColor() == Color.TRANSPARENT) {
                    return;
                }
                // 背景必须是「非 null 且透明」：设成 null 会让 PopupWindow 丢掉外部点击关闭。
                pw.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
                if (pw.isShowing()) pw.update();
            }
        } catch (Throwable ignored) {
        }
    }

    private static Drawable newPanelBg(boolean dark, int radius) {
        GradientDrawable gd = new GradientDrawable();
        gd.setShape(GradientDrawable.RECTANGLE);
        gd.setCornerRadius(radius);
        gd.setColor(dark ? 0xF21C1C1E : 0xF7FFFFFF);
        gd.setStroke(Math.max(1, radius / 26), dark ? 0x2EFFFFFF : 0x33FFFFFF);
        return gd;
    }

    /** 弹层内容最外面那块「真正画面板」的 View。 */
    private static View findPanel(View content) {
        if (content instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) content;
            if (g.getChildCount() == 1 && g.getChildAt(0) instanceof ViewGroup) {
                View child = g.getChildAt(0);
                // 外面这层是定位用的壳（无背景、和内容一样大），真正的面板在下一层。
                if (child.getWidth() >= g.getWidth() - 2 && child.getBackground() != null) {
                    return child;
                }
            }
        }
        return content;
    }

    private static void clearDividers(View v, float density, int depth) {
        if (depth > 6) return;
        try {
            int maxH = (int) (1.8f * density);
            if (!(v instanceof ViewGroup)) {
                if (v.getHeight() > 0 && v.getHeight() <= maxH
                        && v.getWidth() > v.getHeight() * 4
                        && v.getBackground() != null
                        && v.getAlpha() > 0.5f) {
                    v.setAlpha(0f);
                }
                return;
            }
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) clearDividers(g.getChildAt(i), density, depth + 1);
        } catch (Throwable ignored) {
        }
    }

    private static void roundInner(View v, float density, int radius, int depth) {
        if (depth > 3) return;
        try {
            if (!(v instanceof ViewGroup)) return;
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                View c = g.getChildAt(i);
                // 盖着整块面板的那种实心底要跟着圆：只认「几乎铺满、且是纯色」的。
                if (c.getBackground() instanceof ColorDrawable
                        && c.getWidth() > 0 && c.getHeight() > 0
                        && c.getWidth() >= g.getWidth() - 2 && c.getHeight() >= g.getHeight() - 2) {
                    int color = ((ColorDrawable) c.getBackground()).getColor();
                    if (Color.alpha(color) > 40) {
                        GradientDrawable gd = new GradientDrawable();
                        gd.setCornerRadius(radius);
                        gd.setColor(color);
                        c.setBackground(gd);
                        c.setClipToOutline(true);
                    }
                }
                roundInner(c, density, radius, depth + 1);
            }
        } catch (Throwable ignored) {
        }
    }

    /** 没用到的占位，保持编译期依赖清晰（ColorStateList 在上面被提到过）。 */
    @SuppressWarnings("unused")
    private static void noop(ColorStateList l) {
    }

    /** 给 Canvas 留一个入口，方便以后在弹层里画光边。 */
    static void drawRim(Canvas canvas, float left, float top, float right, float bottom, float r) {
    }
}
