package com.aurora.dock.apps.wechat;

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
import android.view.ViewParent;
import android.view.ViewOutlineProvider;
import com.aurora.dock.GlassDrawable;
import com.aurora.dock.Glass;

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
public final class WxGlassPanel {

    private static final int TAG_DONE = 0x7E570001;

    public static void restyle(Activity act, View content) {
        restyle(act, content, null);
    }

    /**
     * @param popup 这个弹层对应的 PopupWindow（拿得到就装上「长按拖动」，拿不到只做玻璃底）。
     */
    public static void restyle(Activity act, View content, Object popup) {
        if (act == null || content == null) return;
        try {
            if (content.getTag(TAG_DONE) != null) return;
            content.setTag(TAG_DONE, Boolean.TRUE);
            float density = act.getResources().getDisplayMetrics().density;
            boolean dark = com.aurora.dock.apps.wechat.WxTheme.isDark(act);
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
            // 0.1.45：面板底改成真玻璃（背后是真画面的模糊），不再是一块纯色板。
            // 采不到背景（老系统 / 拿不到 Activity 根）就退回原来那块素面板，不会变丑。
            boolean glassed = false;
            try {
                android.graphics.Bitmap shot = captureBackdrop(act, panel);
                if (shot != null) {
                    GlassDrawable gd = new GlassDrawable(radius, dark, true);
                    gd.setBackdrop(shot);
                    panel.setBackground(gd);
                    glassed = true;
                }
            } catch (Throwable ignored) {
            }
            if (!glassed) panel.setBackground(newPanelBg(dark, radius));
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
            // 长按能拖着走（和 Dock 上那颗胶囊一个手感）：菜单挡住东西的时候直接挪开。
            try {
                installDrag(act, panel, content, popup, radius);
            } catch (Throwable ignored) {
            }
            Glass.log("面板:「" + content.getClass().getSimpleName() + "」已改成一整块玻璃胶囊");
        } catch (Throwable t) {
            Glass.warnOnce("wx-panel", "弹层改成胶囊失败 " + t);
        }
    }

    /** 弹层外面那一圈（PopupWindow 自己的背景）刷透明：否则圆角外面还有直角。 */
    public static void clearWindowBg(Object popupWindow) {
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
    public static void drawRim(Canvas canvas, float left, float top, float right, float bottom, float r) {
    }

    // ------------------------------------------------------------ 0.1.45 玻璃底 + 长按拖动

    /** 把 Activity 根上「面板背后」那一小块画成一张小图，交给 GlassDrawable 当玻璃底。 */
    private static android.graphics.Bitmap captureBackdrop(Activity act, View panel) {
        try {
            View root = act.getWindow() == null ? null : act.getWindow().getDecorView();
            if (root == null || root.getWidth() <= 0 || root.getHeight() <= 0) return null;
            int[] pl = new int[2];
            int[] rl = new int[2];
            panel.getLocationOnScreen(pl);
            root.getLocationOnScreen(rl);
            int left = Math.max(0, pl[0] - rl[0]);
            int top = Math.max(0, pl[1] - rl[1]);
            // 面板还没布局完时按居中估算一块，别采到 0 尺寸。
            int w = panel.getWidth() > 0 ? panel.getWidth() : root.getWidth() / 2;
            int h = panel.getHeight() > 0 ? panel.getHeight() : root.getHeight() / 4;
            if (w <= 0 || h <= 0) return null;
            float scale = Math.max(1f / 12f, Math.min(1f / 3f, 140f / Math.max(1, w)));
            int bw = Math.max(6, (int) (w * scale));
            int bh = Math.max(6, (int) (h * scale));
            android.graphics.Bitmap bmp = android.graphics.Bitmap.createBitmap(
                    bw, bh, android.graphics.Bitmap.Config.ARGB_8888);
            android.graphics.Canvas c = new android.graphics.Canvas(bmp);
            c.scale(scale, scale);
            c.translate(-left, -top);
            root.draw(c);
            return bmp;
        } catch (Throwable t) {
            return null;
        }
    }

    /**
     * 长按面板 → 可以拖着走。
     *
     * 做法：在弹层内容外面套一层 {@link DragHost}，由它统一收事件 ——
     * 手指按住不动超过 300ms 就进入拖动，随后的移动直接挪 PopupWindow 的位置；
     * 拖动过程中给面板一个「拎起来」的缩放和阴影，松手落回。
     *
     * 为什么套一层：菜单里的每一行都是可点的 View，事件会被它们先吃掉，
     * 直接给 panel 挂 onTouch 根本收不到。套在内容最外面那一层才拦得住。
     */
    private static void installDrag(Activity act, View panel, View content, Object popup,
                                    int radius) {
        if (panel == null || content == null) return;
        if (content.getTag(TAG_DRAG) != null) return;
        ViewParent p = content.getParent();
        if (!(p instanceof ViewGroup)) return;
        ViewGroup parent = (ViewGroup) p;
        android.widget.PopupWindow pw = popup instanceof android.widget.PopupWindow
                ? (android.widget.PopupWindow) popup : null;
        if (pw == null) return;
        int idx = parent.indexOfChild(content);
        ViewGroup.LayoutParams lp = content.getLayoutParams();
        DragHost host = new DragHost(act, pw, panel, radius);
        parent.removeViewAt(idx);
        host.addView(content, lp == null
                ? new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT) : lp);
        parent.addView(host, idx, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        content.setTag(TAG_DRAG, Boolean.TRUE);
    }

    private static final int TAG_DRAG = 0x7E570002;

    /** 套在弹层内容外面那一层：只做「长按拖动」，其它事件原样往下传。 */
    public static final class DragHost extends android.widget.FrameLayout {
        private final android.widget.PopupWindow popup;
        private final View panel;
        private final float density;

        private float downX;
        private float downY;
        private boolean dragging;
        private boolean longPressFired;
        private final Runnable longPress = new Runnable() {
            @Override
            public void run() {
                longPressFired = true;
                if (!isPressed()) return;
                beginDrag();
            }
        };

        DragHost(Activity act, android.widget.PopupWindow popup, View panel, int radius) {
            super(act);
            this.popup = popup;
            this.panel = panel;
            this.density = act.getResources().getDisplayMetrics().density;
            setClipToPadding(false);
        }

        private void beginDrag() {
            dragging = true;
            try {
                panel.animate().scaleX(1.02f).scaleY(1.02f).setDuration(120).start();
                panel.setElevation(12f * density);
            } catch (Throwable ignored) {
            }
        }

        @Override
        public boolean dispatchTouchEvent(android.view.MotionEvent ev) {
            try {
                switch (ev.getActionMasked()) {
                    case android.view.MotionEvent.ACTION_DOWN:
                        downX = ev.getRawX();
                        downY = ev.getRawY();
                        dragging = false;
                        longPressFired = false;
                        setPressed(true);
                        postDelayed(longPress, 300L);
                        break;
                    case android.view.MotionEvent.ACTION_MOVE:
                        if (!dragging) {
                            // 手指走超过 8dp 就不是长按了，把定时器撤掉，别误判成拖动。
                            if (Math.abs(ev.getRawX() - downX) > 8 * density
                                    || Math.abs(ev.getRawY() - downY) > 8 * density) {
                                removeCallbacks(longPress);
                            }
                        } else {
                            float dx = ev.getRawX() - downX;
                            float dy = ev.getRawY() - downY;
                            if (Math.abs(dx) > 0.5f || Math.abs(dy) > 0.5f) {
                                moveWindow(dx, dy);
                                downX = ev.getRawX();
                                downY = ev.getRawY();
                            }
                            return true;
                        }
                        break;
                    case android.view.MotionEvent.ACTION_UP:
                    case android.view.MotionEvent.ACTION_CANCEL:
                        removeCallbacks(longPress);
                        setPressed(false);
                        if (dragging) {
                            endDrag();
                            dragging = false;
                            // 拖动结束这一下不要传给菜单：否则松手就点中了某一行。
                            return true;
                        }
                        break;
                    default:
                        break;
                }
            } catch (Throwable ignored) {
            }
            return super.dispatchTouchEvent(ev);
        }

        private void endDrag() {
            try {
                panel.animate().scaleX(1f).scaleY(1f).setDuration(140).start();
                panel.setElevation(0f);
            } catch (Throwable ignored) {
            }
        }

        /** 直接挪 PopupWindow：面板本身是跟着窗口走的，动 View 的 translation 会被裁掉。 */
        private void moveWindow(float dx, float dy) {
            try {
                ViewGroup.LayoutParams lp = getLayoutParams();
                int w = getWidth() > 0 ? getWidth() : lp == null ? 0 : lp.width;
                int h = getHeight() > 0 ? getHeight() : lp == null ? 0 : lp.height;
                android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
                int[] loc = new int[2];
                getLocationOnScreen(loc);
                int nx = Math.round(loc[0] + dx);
                int ny = Math.round(loc[1] + dy);
                if (nx < 8) nx = 8;
                if (ny < 8) ny = 8;
                if (w > 0 && nx + w > dm.widthPixels - 8) nx = dm.widthPixels - 8 - w;
                if (h > 0 && ny + h > dm.heightPixels - 8) ny = dm.heightPixels - 8 - h;
                popup.update(nx, ny, -1, -1);
            } catch (Throwable ignored) {
            }
        }
    }
}
