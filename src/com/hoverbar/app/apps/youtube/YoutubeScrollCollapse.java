package com.hoverbar.app.apps.youtube;

import android.app.Activity;
import android.os.SystemClock;
import android.view.Choreographer;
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
 * 特例：Shorts 下滑展开恢复，首页和 Shorts 来源别人主页下滑不
 * 自动展开，只有列表真正滑回最顶部才自动展开；首页收成圆后
 * 点圆手动展开再下滑保持展开、不重新收圆，非手动展开没到顶
 * 下滑收圆/保持圆；别人主页点圆手动展开后下滑又收圆（到顶
 * 除外）。Shorts 界面
 * 本身展开停留 30 秒自动收圆，滑动和点圆手动展开重新计时。
 *
 * <p>信号来源是 YouTube 自己窗口的触摸方向：钩 Activity 的
 * dispatchTouchEvent 只看不拦，事件原样交给宿主，不扫页面、不拿
 * 几何猜页面。旧控制器就是这条路（onHostTouch：上滑越过阈值收起、
 * 回滑展开，首页累计 28dp）；这次只把方向结果交给 UnifiedDock 的
 * 默认关闭入口，只有 YouTube 启用，首页到顶与否由 UnifiedDock
 * 实测已登记的首页列表能不能再往上滚。评论/搜索打开时不受理
 * 方向，滚评论不会把 Dock 状态带偏，关掉恢复打开前状态。按下点
 * 落在 Dock 本体那一条带上不判定，免得点格子/拖胶囊被当刷视频；
 * 横滑占优放弃判定，免得横滑切 tab 误收圆。首页到顶展开不等
 * 延迟复查：下滑每一帧宿主处理完触摸后立刻判定，抬手后惯性
 * 逐帧判定，列表一到顶部同帧展开；Shorts别人主页仍走抬手后
 * 有界复查，不受首页即时判定影响。
 */
public final class YoutubeScrollCollapse {

    private static boolean installed;
    private static boolean armed;
    private static boolean crossed;
    private static float downX;
    private static float downY;
    private static float anchorY;
    private static float lastY;
    private static long downStartAt;
    private static boolean homeTopCheckPending;
    private static boolean lastDirectionUp;
    private static int homeTopGen;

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
                    + "（上滑收圆，Shorts下滑展开，首页和Shorts别人主页"
                    + "滑到顶部才展开，Shorts停留30秒自动收圆，只看不拦）");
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
            UnifiedDock.onScrollSurfaceTouchExternal(act);
            homeTopGen++;
            downStartAt = 0L;
            homeTopCheckPending = false;
            downX = e.getRawX();
            downY = e.getRawY();
            anchorY = downY;
            lastY = downY;
            crossed = false;
            lastDirectionUp = false;
            armed = !downOnDockBand(act, e.getRawY(), density);
        } else if (action == MotionEvent.ACTION_POINTER_DOWN
                || action == MotionEvent.ACTION_CANCEL) {
            armed = false;
            homeTopGen++;
        } else if (action == MotionEvent.ACTION_MOVE) {
            if (!armed) return;
            // 首页下滑中即时判定：本观察在宿主处理触摸前触发，判定
            // 必须排到本次分发之后，才能量到这一帧滚动后的列表状态；
            // decor.post 在分发消息后立刻跑，不等下一段位移或抬手。
            if (e.getRawY() > lastY) {
                if (downStartAt == 0L) downStartAt = e.getEventTime();
                scheduleHomeTopMoveCheck(act, e.getEventTime(), "下滑中");
            }
            lastY = e.getRawY();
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
                lastDirectionUp = dy < 0;
                if (lastDirectionUp) homeTopGen++;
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
                    lastDirectionUp = dy < 0;
                    if (lastDirectionUp) homeTopGen++;
                }
            }
            armed = false;
            if (downStartAt == 0L && e.getRawY() > downY) {
                downStartAt = e.getEventTime();
            }
            // 首页惯性滑回顶部：抬手同帧先查一次，之后逐帧查到展开
            // 或超时，不等 150/400/800ms。Shorts别人主页仍走下面的
            // 有界延迟复查；首页延迟复查只作兜底。
            if (downStartAt > 0L && !lastDirectionUp) {
                int gen = ++homeTopGen;
                long startAt = downStartAt;
                long deadline = SystemClock.uptimeMillis() + 1500L;
                scheduleHomeTopMoveCheck(act, e.getEventTime(), "抬手同帧");
                scheduleHomeTopFrames(act, startAt, gen, deadline);
            }
            // 2026-12-27 日志：纯上滑收圆后无条件抬手复查，列表
            // 本来就在顶部就把刚收的圆立刻展开，反复上滑反复展开。
            // 到顶复查只受理这一手势确实下滑过、且最后方向不是
            // 上滑的手势；纯上滑/点按抬手不查到顶。
            if (downStartAt > 0L && !lastDirectionUp) {
                scheduleTopChecks(act, 0);
            }
        }
    }

    /** 下滑一帧分发完立刻判定首页是否到顶（同一时刻只排一个）。 */
    private static void scheduleHomeTopMoveCheck(Activity act, long eventAt,
            String phase) {
        if (homeTopCheckPending) return;
        homeTopCheckPending = true;
        long startAt = downStartAt;
        int gen = homeTopGen;
        try {
            act.getWindow().getDecorView().post(() -> {
                homeTopCheckPending = false;
                if (gen != homeTopGen) return;
                UnifiedDock.onHomeScrollTopImmediateExternal(
                        act, startAt, eventAt, phase);
            });
        } catch (Throwable ignored) {
            homeTopCheckPending = false;
        }
    }

    /** 抬手惯性逐帧判定首页到顶：每帧绘制后查，查到同帧展开。 */
    private static void scheduleHomeTopFrames(Activity act, long startAt,
            int gen, long deadline) {
        try {
            Choreographer.getInstance().postFrameCallback(frameTimeNanos -> {
                if (gen != homeTopGen) return;
                try {
                    act.getWindow().getDecorView().post(() -> {
                        if (gen != homeTopGen) return;
                        int result = UnifiedDock
                                .onHomeScrollTopImmediateExternal(act, startAt,
                                        frameTimeNanos / 1_000_000L, "惯性逐帧");
                        if (result == 2
                                && SystemClock.uptimeMillis() < deadline) {
                            scheduleHomeTopFrames(act, startAt, gen, deadline);
                        }
                    });
                } catch (Throwable ignored) {
                }
            });
        } catch (Throwable ignored) {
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
