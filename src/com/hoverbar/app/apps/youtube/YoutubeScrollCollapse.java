package com.hoverbar.app.apps.youtube;

import android.app.Activity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

import com.hoverbar.app.Glass;
import com.hoverbar.app.Hooks;
import com.hoverbar.app.UnifiedDock;

/**
 * YouTube 首页/Shorts 滑动方向旁观（恢复以前扫描时期的旧可见逻辑）：
 * 正常点 tab 切换进入首页或 Shorts 时 Dock 保持展开，人在界面里
 * 上滑才收成圆，不许一进 Shorts 就直接收圆。展开只有一个首页
 * 特例：Shorts 下滑展开恢复，首页下滑不自动展开，只有首页视频
 * 列表真正滑回最顶部才自动展开；点圆手动展开后下滑又收圆，
 * 只有下滑滑到顶部时才按顶部规则展开。
 *
 * <p>信号来源是 YouTube 自己窗口的触摸方向：钩 Activity 的
 * dispatchTouchEvent 只看不拦，事件原样交给宿主，不扫页面、不拿
 * 几何猜页面。旧控制器就是这条路（onHostTouch：上滑越过阈值收起、
 * 回滑展开，首页累计 28dp）；这次只把方向结果交给 UnifiedDock 的
 * 默认关闭入口，只有 YouTube 启用，首页到顶与否由 UnifiedDock
 * 实测已登记的首页列表能不能再往上滚。评论/搜索打开时不受理
 * 方向，滚评论不会把 Dock 状态带偏，关掉恢复打开前状态。按下点
 * 落在 Dock 本体那一条带上不判定，免得点格子/拖胶囊被当刷视频；
 * 横滑占优放弃判定，免得横滑切 tab 误收圆。手指抬起后惯性滑到
 * 顶部的情况，有界复查几次到顶信号，查到才展开。
 */
public final class YoutubeScrollCollapse {

    private static boolean installed;
    private static boolean armed;
    private static boolean crossed;
    private static float downX;
    private static float downY;
    private static float anchorY;

    private YoutubeScrollCollapse() {}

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
                } catch (Throwable ignored) {
                }
                return chain.proceed(chain.getArgs().toArray());
            });
            Glass.logPublic("YouTube:滑动方向旁观已挂上"
                    + "（上滑收圆，Shorts下滑展开，首页滑到顶部才展开，只看不拦）");
        } catch (Throwable t) {
            installed = false;
            Glass.warnOncePublic("youtube-scroll-touch",
                    "YouTube:滑动方向旁观挂不上，上滑收圆/下滑展开不生效 " + t);
        }
    }

    private static void onTouch(Activity act, MotionEvent e) {
        if (!YoutubeSpec.PKG.equals(act.getPackageName())) return;
        float density = act.getResources().getDisplayMetrics().density;
        float threshold = Math.max(28f * density,
                2f * ViewConfiguration.get(act).getScaledTouchSlop());
        int action = e.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            downX = e.getRawX();
            downY = e.getRawY();
            anchorY = downY;
            crossed = false;
            armed = !downOnDockBand(act, e.getRawY(), density);
        } else if (action == MotionEvent.ACTION_POINTER_DOWN
                || action == MotionEvent.ACTION_CANCEL) {
            armed = false;
        } else if (action == MotionEvent.ACTION_MOVE) {
            if (!armed) return;
            float dx = e.getRawX() - downX;
            float dy = e.getRawY() - anchorY;
            if (Math.abs(dx) > Math.abs(dy)
                    && Math.abs(dx) > ViewConfiguration.get(act)
                            .getScaledTouchSlop()) {
                armed = false;
                return;
            }
            if (dy < -threshold || dy > threshold) {
                boolean accepted = UnifiedDock.onScrollDirectionExternal(
                        act, dy < 0, Math.round(dy));
                crossed = true;
                if (accepted) {
                    // 锚点重置：同一手势里反向滑过阈值能立刻再判定，
                    // 首页下滑每滑一段复查一次到顶没到顶。
                    anchorY = e.getRawY();
                } else {
                    // 评论/搜索/不在首页 Shorts：这一手势不再判定。
                    armed = false;
                }
            }
        } else if (action == MotionEvent.ACTION_UP) {
            // 快速甩动 MOVE 帧少、没跨阈值就抬手：按总位移兜底一次。
            if (armed && !crossed) {
                float dx = e.getRawX() - downX;
                float dy = e.getRawY() - downY;
                if (Math.abs(dy) > Math.abs(dx)
                        && (dy < -threshold || dy > threshold)) {
                    UnifiedDock.onScrollDirectionExternal(
                            act, dy < 0, Math.round(dy));
                }
            }
            armed = false;
            // 首页惯性滑回顶部：抬手后有界复查到顶信号，查到才展开；
            // 不在首页/没收圆时 UnifiedDock 直接不受理。
            scheduleTopChecks(act, 0);
        }
    }

    private static void scheduleTopChecks(Activity act, int step) {
        long[] delays = {150L, 400L, 800L};
        if (step >= delays.length) return;
        try {
            View decor = act.getWindow().getDecorView();
            decor.postDelayed(() -> {
                if (!UnifiedDock.onScrollTopCheckExternal(act)) {
                    scheduleTopChecks(act, step + 1);
                }
            }, delays[step]);
        } catch (Throwable ignored) {
        }
    }

    /** 按下点在 Dock 本体那一条带上（点格子/拖胶囊）不算刷视频。 */
    private static boolean downOnDockBand(Activity act, float rawY, float density) {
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
