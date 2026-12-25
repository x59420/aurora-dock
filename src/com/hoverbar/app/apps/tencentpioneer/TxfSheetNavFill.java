package com.hoverbar.app.apps.tencentpioneer;

import android.app.Dialog;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.widget.FrameLayout;

import com.hoverbar.app.Glass;
import com.hoverbar.app.Hooks;

import java.lang.reflect.Method;
import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * 腾讯先锋中间「+」弹层导航栏填色（2026-12-26 用户真机截图）：
 * 点中间 + 弹出「发现更多精彩玩法」贴底弹层，弹层底边停在导航栏
 * 上沿，导航栏那条是透明的，透出后面页面（「已经到底了」那行）。
 * 用户要求：把上面的颜色填充下来，不改变弹层的位置。
 *
 * <p>官方包 8.0.0.7029501 里有 Material BottomSheetDialog，中间 +
 * 弹层走 Dialog 窗口。本家做法（只动腾讯先锋）：钩 Dialog.show，
 * 显示后有界逐帧实测——只有贴底、全宽、底边缺口约等于导航栏
 * inset 的弹层才处理（居中对话框不碰）；颜色取弹层底部实测背景色
 * （纯色取色值，渐变取最底一色，取不到就记警告不填、不编颜色）；
 * 填充只做两件事：弹层窗口导航栏色设成该色，decor 最上层加一条
 * 同色填充带盖住缺口。弹层自己的位置/尺寸/边距一概不碰。
 * 每弹层实测一行日志（缺口/颜色/导航栏色），说真话。
 */
public final class TxfSheetNavFill {

    private TxfSheetNavFill() {}

    private static boolean installed;
    private static final String FILL_TAG = "hoverbar-txf-sheet-nav-fill";
    private static final Map<Dialog, Integer> SAMPLED =
            Collections.synchronizedMap(new WeakHashMap<Dialog, Integer>());
    private static final Set<Dialog> LOGGED =
            Collections.synchronizedSet(
                    Collections.newSetFromMap(new WeakHashMap<Dialog, Boolean>()));

    public static synchronized void install() {
        if (installed) return;
        installed = true;
        try {
            Method m = Dialog.class.getMethod("show");
            Hooks.hook(m).intercept(chain -> {
                Object r = chain.proceed(chain.getArgs().toArray());
                try {
                    Object self = chain.getThisObject();
                    if (self instanceof Dialog) {
                        Dialog d = (Dialog) self;
                        Window w = d.getWindow();
                        if (w != null) {
                            View decor = w.getDecorView();
                            decor.postOnAnimation(() -> check(d, 90));
                        }
                    }
                } catch (Throwable ignored) {}
                return r;
            });
        } catch (Throwable t) {
            Glass.warn("腾讯先锋:+弹层导航栏填色钩子没挂上 " + t);
        }
    }

    /** 有界逐帧实测：等弹层动画落定，缺口稳定后填色并记一行。 */
    private static void check(Dialog d, int framesLeft) {
        try {
            if (!d.isShowing()) return;
            Window w = d.getWindow();
            if (w == null) return;
            View decor = w.getDecorView();
            if (!decor.isAttachedToWindow() || decor.getHeight() == 0) {
                retry(d, decor, framesLeft);
                return;
            }
            View sheet = sheetView(decor);
            if (sheet == null) {
                // 还没布局好或不是贴底弹层：帧数内再看，用完静默放弃
                // （居中对话框本来就不该填，不记假警告）。
                retry(d, decor, framesLeft);
                return;
            }
            int[] loc = new int[2];
            sheet.getLocationInWindow(loc);
            int[] dloc = new int[2];
            decor.getLocationInWindow(dloc);
            int sheetBottom = loc[1] - dloc[1] + sheet.getHeight();
            int gap = decor.getHeight() - sheetBottom;
            int navInset = navInset(decor);
            float density = decor.getResources().getDisplayMetrics().density;
            // 缺口约等于导航栏 inset 才算这条透明带；缺口为 0 说明
            // 弹层已铺到屏底，不用填；缺口过大不是贴底弹层，不碰。
            if (gap <= 2) {
                // 弹层已到 decor 底：decor 可能不含导航栏那截，
                // 导航栏色仍要设成弹层底部色，不然那条还是透明/旧色。
                int c0 = sampledColor(d, sheet);
                if (c0 != 0) applyNavColor(w, c0);
                return;
            }
            if (gap > navInset + 12 * density) {
                retry(d, decor, framesLeft);
                return;
            }
            int color = sampledColor(d, sheet);
            if (color == 0) {
                if (framesLeft <= 1 && LOGGED.add(d)) {
                    Glass.warn("腾讯先锋:+弹层导航栏没填 原因=弹层底部颜色取不到"
                            + " 缺口=" + Math.round(gap / density) + "dp");
                } else {
                    retry(d, decor, framesLeft);
                }
                return;
            }
            // 填充一：弹层窗口导航栏色 = 弹层底部实测色（位置不动）。
            applyNavColor(w, color);
            // 填充二：decor 最上层加同色带盖住缺口（最底层会被弹层
            // 容器的遮罩盖住看不见）；填充带只占缺口那截，不盖弹层，
            // 只盖弹层下方那条，不移弹层、不挡点击（不可点、不可聚焦）。
            fillStrip(decor, gap, color);
            if (LOGGED.add(d)) {
                Glass.log("腾讯先锋:+弹层导航栏已填色 缺口="
                        + Math.round(gap / density) + "dp 颜色=#"
                        + Integer.toHexString(color)
                        + " 导航栏色=#" + Integer.toHexString(w.getNavigationBarColor())
                        + " 弹层位置未动");
            }
            // 动画中缺口还会变，帧数内持续跟随填满，用完停。
            retry(d, decor, framesLeft);
        } catch (Throwable ignored) {}
    }

    private static void retry(Dialog d, View decor, int framesLeft) {
        if (framesLeft <= 1) return;
        decor.postOnAnimation(() -> check(d, framesLeft - 1));
    }

    /** 弹层本体：decor 内全宽、贴近底部的最大块（只看 decor 直接子与内容层）。 */
    private static View sheetView(View decor) {
        if (!(decor instanceof ViewGroup)) return null;
        ViewGroup dg = (ViewGroup) decor;
        View best = null;
        for (int i = 0; i < dg.getChildCount(); i++) {
            View c = dg.getChildAt(i);
            if (c == null || FILL_TAG.equals(c.getTag())) continue;
            View v = bottomBlock(c, decor);
            if (v != null && (best == null || v.getHeight() > best.getHeight())) best = v;
        }
        return best;
    }

    private static View bottomBlock(View v, View decor) {
        if (v.getVisibility() != View.VISIBLE || v.getHeight() == 0) return null;
        if (v.getWidth() < decor.getWidth() * 0.9f) return null;
        int[] loc = new int[2];
        v.getLocationInWindow(loc);
        int[] dloc = new int[2];
        decor.getLocationInWindow(dloc);
        int bottom = loc[1] - dloc[1] + v.getHeight();
        float density = decor.getResources().getDisplayMetrics().density;
        // 底边离屏底超过导航栏 inset+容差、或高度太矮，都不是贴底弹层。
        if (decor.getHeight() - bottom > navInset(decor) + 12 * density) {
            // 内容层可能全屏包着弹层：往下一层找贴底块。
            if (v instanceof ViewGroup) {
                ViewGroup vg = (ViewGroup) v;
                View best = null;
                for (int i = 0; i < vg.getChildCount(); i++) {
                    View c = vg.getChildAt(i);
                    if (c == null || FILL_TAG.equals(c.getTag())) continue;
                    View b = bottomBlock(c, decor);
                    if (b != null && (best == null || b.getHeight() > best.getHeight())) {
                        best = b;
                    }
                }
                return best;
            }
            return null;
        }
        if (v.getHeight() < 80 * density) return null;
        // 全屏容器（底边到屏底）不是弹层本体，往下一层找。
        if (v.getHeight() >= decor.getHeight() - 2 && v instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) v;
            View best = null;
            for (int i = 0; i < vg.getChildCount(); i++) {
                View c = vg.getChildAt(i);
                if (c == null || FILL_TAG.equals(c.getTag())) continue;
                View b = bottomBlock(c, decor);
                if (b != null && (best == null || b.getHeight() > best.getHeight())) best = b;
            }
            if (best != null) return best;
        }
        return v;
    }

    /** 弹层底部实测色：纯色取色值，渐变取最底一色，取不到返回 0。 */
    private static int bottomColor(View sheet) {
        int c = drawableBottomColor(sheet.getBackground());
        if (c != 0) return c;
        // 弹层根没背景时看它直接子里的贴底全宽块。
        if (sheet instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) sheet;
            for (int i = vg.getChildCount() - 1; i >= 0; i--) {
                View ch = vg.getChildAt(i);
                if (ch == null || ch.getVisibility() != View.VISIBLE) continue;
                if (ch.getWidth() < sheet.getWidth() * 0.9f) continue;
                int[] loc = new int[2];
                ch.getLocationInWindow(loc);
                int[] sloc = new int[2];
                sheet.getLocationInWindow(sloc);
                int bottom = loc[1] - sloc[1] + ch.getHeight();
                if (sheet.getHeight() - bottom > 4) continue;
                c = drawableBottomColor(ch.getBackground());
                if (c != 0) return c;
            }
        }
        return 0;
    }

    private static int drawableBottomColor(Drawable bg) {
        if (bg instanceof ColorDrawable) {
            int c = ((ColorDrawable) bg).getColor();
            return Color.alpha(c) > 200 ? c : 0;
        }
        if (bg instanceof GradientDrawable) {
            int[] colors = ((GradientDrawable) bg).getColors();
            if (colors != null && colors.length > 0) {
                // 方向 BOTTOM_TOP 时数组第一色才是底部。
                boolean bottomFirst = ((GradientDrawable) bg).getOrientation()
                        == GradientDrawable.Orientation.BOTTOM_TOP;
                int c = bottomFirst ? colors[0] : colors[colors.length - 1];
                return Color.alpha(c) > 200 ? c : 0;
            }
            return 0;
        }
        if (bg instanceof LayerDrawable) {
            LayerDrawable ld = (LayerDrawable) bg;
            for (int i = ld.getNumberOfLayers() - 1; i >= 0; i--) {
                int c = drawableBottomColor(ld.getDrawable(i));
                if (c != 0) return c;
            }
        }
        return 0;
    }

    private static void fillStrip(View decor, int gap, int color) {
        if (!(decor instanceof FrameLayout)) return;
        FrameLayout fl = (FrameLayout) decor;
        View strip = fl.findViewWithTag(FILL_TAG);
        if (strip == null) {
            strip = new View(decor.getContext());
            strip.setTag(FILL_TAG);
            strip.setClickable(false);
            strip.setFocusable(false);
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, gap, Gravity.BOTTOM);
            fl.addView(strip, lp);
        } else if (strip.getLayoutParams() != null
                && strip.getLayoutParams().height != gap) {
            strip.getLayoutParams().height = gap;
            strip.requestLayout();
        }
        strip.setBackgroundColor(color);
        strip.bringToFront();
    }

    private static void applyNavColor(Window w, int color) {
        try {
            w.addFlags(android.view.WindowManager.LayoutParams
                    .FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
            w.clearFlags(android.view.WindowManager.LayoutParams
                    .FLAG_TRANSLUCENT_NAVIGATION);
            w.setNavigationBarColor(color);
            if (Build.VERSION.SDK_INT >= 28) {
                w.setNavigationBarDividerColor(Color.TRANSPARENT);
            }
            if (Build.VERSION.SDK_INT >= 29) {
                w.setNavigationBarContrastEnforced(false);
            }
        } catch (Throwable ignored) {}
    }

    /**
     * 弹层底部实测像素色：把弹层画到小位图取底边中段像素。
     * 渐变 drawable 的颜色数组方向不一定是上到下，取最后一色可能
     * 取到顶部那色（填出来就是一条错色带）；像素是画面真色。
     * 每弹层只采样一次（动画中底色不变），采不到退回 drawable 取色。
     */
    private static int sampledColor(Dialog d, View sheet) {
        Integer cached = SAMPLED.get(d);
        if (cached != null && cached != 0) return cached;
        int c = 0;
        try {
            int w = sheet.getWidth();
            int h = sheet.getHeight();
            if (w > 0 && h > 0) {
                float scale = Math.min(1f, 240f / w);
                int bw = Math.max(1, Math.round(w * scale));
                int bh = Math.max(1, Math.round(h * scale));
                Bitmap bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
                Canvas canvas = new Canvas(bmp);
                canvas.scale(scale, scale);
                sheet.draw(canvas);
                float density = sheet.getResources().getDisplayMetrics().density;
                int y = Math.max(0, bh - Math.max(1, Math.round(2 * density * scale)));
                int[] xs = {bw / 4, bw / 2, bw * 3 / 4};
                int best = 0;
                for (int x : xs) {
                    int px = bmp.getPixel(Math.min(bw - 1, x), y);
                    if (Color.alpha(px) > 240) { best = px; break; }
                }
                bmp.recycle();
                if (best != 0) c = best | 0xFF000000;
            }
        } catch (Throwable ignored) {}
        if (c == 0) c = bottomColor(sheet);
        if (c != 0) SAMPLED.put(d, c);
        return c;
    }

    private static int navInset(View decor) {
        try {
            WindowInsets wi = decor.getRootWindowInsets();
            if (wi != null && Build.VERSION.SDK_INT >= 30) {
                return wi.getInsets(WindowInsets.Type.navigationBars()).bottom;
            }
        } catch (Throwable ignored) {}
        // 取不到时按手势条约 24dp 估，只作判据容差不作填充高度。
        return (int) (24 * decor.getResources().getDisplayMetrics().density);
    }
}
