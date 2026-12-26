package com.hoverbar.app.apps.instagram;

import android.app.Activity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

import com.hoverbar.app.Glass;
import com.hoverbar.app.Hooks;
import com.hoverbar.app.UnifiedDock;

/**
 * Instagram Reels 滑动方向旁观（收圆总规则的视频区方向信号）。
 * 进入 Reels 先展开，人在 Reels 里上滑才收圆，下滑或点圆展开；
 * 选中 Reels 格本身不收圆。钩 Instagram 自己窗口的触摸只看不拦、
 * 事件原样交给宿主，越过阈值才交给 UnifiedDock 的方向入口；
 * 按下点落在 Dock 本体那一条带上不判定，横滑占优放弃判定，
 * 免得点格子、拖胶囊、横滑切格误收圆。其它界面不动，
 * 视频和控件保持原生尺寸位置，本类不碰。
 */
public final class InstagramReels {

    private InstagramReels() {}

    private static boolean installed;
    private static boolean swipeArmed;
    private static boolean swipeCrossed;
    private static float swipeDownX;
    private static float swipeDownY;
    private static float swipeAnchorY;

    public static synchronized void install() {
        if (installed) return;
        installed = true;
        try {
            Hooks.hook(Hooks.method(Activity.class, "dispatchTouchEvent",
                    MotionEvent.class)).intercept(chain -> {
                try {
                    Object self = chain.getThisObject();
                    Object[] args = chain.getArgs().toArray();
                    if (self instanceof Activity && args.length > 0
                            && args[0] instanceof MotionEvent) {
                        onTouch((Activity) self, (MotionEvent) args[0]);
                    }
                } catch (Throwable ignored) {}
                return chain.proceed(chain.getArgs().toArray());
            });
            Glass.logPublic("Instagram:Reels滑动方向旁观已挂上"
                    + "（进入展开，上滑收圆，下滑/点圆展开，只看不拦）");
        } catch (Throwable t) {
            installed = false;
            Glass.warn("Instagram:Reels滑动方向旁观没挂上，上滑收圆/下滑展开不生效 " + t);
        }
    }

    /**
     * Reels 触摸方向旁观：只看不拦。竖向位移越过 28dp（或两倍
     * 触摸阈值，取大者）才报一次方向；锚点随每次判定重置，
     * 同一手势反向滑过阈值立刻再判定。UnifiedDock 不受理
     * （不在 Reels 格或原生栏藏着）时这一手势停判。
     */
    private static void onTouch(Activity act, MotionEvent e) {
        if (!InstagramSpec.PKG.equals(act.getPackageName())) return;
        float density = act.getResources().getDisplayMetrics().density;
        float threshold = Math.max(28f * density,
                2f * ViewConfiguration.get(act).getScaledTouchSlop());
        int action = e.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            swipeDownX = e.getRawX();
            swipeDownY = e.getRawY();
            swipeAnchorY = swipeDownY;
            swipeCrossed = false;
            swipeArmed = !downOnDockBand(act, e.getRawY(), density);
        } else if (action == MotionEvent.ACTION_POINTER_DOWN
                || action == MotionEvent.ACTION_CANCEL) {
            swipeArmed = false;
        } else if (action == MotionEvent.ACTION_MOVE) {
            if (!swipeArmed) return;
            float dx = e.getRawX() - swipeDownX;
            float dy = e.getRawY() - swipeAnchorY;
            if (Math.abs(dx) > Math.abs(dy)
                    && Math.abs(dx) > ViewConfiguration.get(act)
                            .getScaledTouchSlop()) {
                swipeArmed = false;
                return;
            }
            if (dy < -threshold || dy > threshold) {
                boolean accepted = UnifiedDock.onTabSwipeDirectionExternal(
                        act, dy < 0, Math.round(dy));
                swipeCrossed = true;
                if (accepted) {
                    swipeAnchorY = e.getRawY();
                } else {
                    swipeArmed = false;
                }
            }
        } else if (action == MotionEvent.ACTION_UP) {
            // 快速甩动 MOVE 帧少、没跨阈值就抬手：按总位移兜底一次。
            if (swipeArmed && !swipeCrossed) {
                float dx = e.getRawX() - swipeDownX;
                float dy = e.getRawY() - swipeDownY;
                if (Math.abs(dy) > Math.abs(dx)
                        && (dy < -threshold || dy > threshold)) {
                    UnifiedDock.onTabSwipeDirectionExternal(
                            act, dy < 0, Math.round(dy));
                }
            }
            swipeArmed = false;
        }
    }

    /** 按下点在 Dock 本体那一条带上（点格子/拖胶囊）不算刷 Reels。 */
    private static boolean downOnDockBand(Activity act, float rawY,
            float density) {
        try {
            View decor = act.getWindow().getDecorView();
            int[] loc = new int[2];
            decor.getLocationOnScreen(loc);
            int decorBottom = loc[1] + decor.getHeight();
            if (decor.getHeight() <= 0) return false;
            return rawY >= decorBottom - 88f * density;
        } catch (Throwable t) {
            return false;
        }
    }
}
