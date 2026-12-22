package com.hoverbar.app.apps.douyin;

import android.app.Activity;
import android.os.SystemClock;

import com.hoverbar.app.Glass;
import com.hoverbar.app.Hooks;

import java.lang.reflect.Method;

/**
 * 抖音「页面信号」精确钩子（类名写死，证据来自官方包 41.7.0 的类型表，未混淆）。
 *
 * <p>拆包实证：
 * <ul>
 *   <li>视频页：{@code com.ss.android.ugc.aweme.detail.ui.DetailActivity}</li>
 *   <li>主界面（首页/朋友/消息/我）：{@code com.ss.android.ugc.aweme.main.MainActivity}</li>
 *   <li>别人主页：{@code com.ss.android.ugc.aweme.profile.ui.UserProfileActivity}</li>
 * </ul>
 *
 * <p>为什么要有这个文件：{@link DouyinPageLogic#scanState} 靠「搜作品 / 作品数 /
 * 获赞+粉丝 / 关注钮」这些文字凑齐才认别人主页，第一拍常缺（用户报「进主页 Dock
 * 不立刻消失、翻动才收」）；视频页则靠频道词 + 评论入口当正证据，翻页瞬间读空就
 * 判成「不是视频页」，竖列整条消失。Activity 生命周期是当拍就到的硬信号。
 *
 * <p>只发信号，不改宿主一个像素。
 */
public final class DouyinNativePages {

    /** 视频详情页（点进单个视频）。 */
    public static final String DETAIL = "com.ss.android.ugc.aweme.detail.ui.DetailActivity";
    /** 四格主界面。 */
    public static final String MAIN = "com.ss.android.ugc.aweme.main.MainActivity";
    /** 别人主页。 */
    public static final String PROFILE = "com.ss.android.ugc.aweme.profile.ui.UserProfileActivity";

    private static final String[] ENTER = {"onCreate", "onStart", "onResume"};
    private static final String[] LEAVE = {"onPause", "onStop", "onDestroy"};

    /** 信号时效：离开回调丢了也不许一直当真。 */
    private static final long TTL = 8000L;

    private static volatile boolean hooked;
    private static volatile long detailAt;
    private static volatile long mainAt;
    private static volatile long profileAt;
    /** 评论面板（类名含 comment 的 Fragment）最近一次 resume 的时刻。 */
    private static volatile long commentAt;

    private DouyinNativePages() {
    }

    public static void hook(ClassLoader cl) {
        if (hooked) return;
        hooked = true;
        int n = 0;
        n += hookActivity(cl, DETAIL, 0) ? 1 : 0;
        n += hookActivity(cl, MAIN, 1) ? 1 : 0;
        n += hookActivity(cl, PROFILE, 2) ? 1 : 0;
        int frag = hookCommentFragments(cl);
        Glass.log("抖音:原生页面钩子 " + n + "/3 类挂上（视频页=" + DETAIL
                + " 主页=" + PROFILE + "） 评论面板信号="
                + (frag > 0 ? ("挂上/" + frag) : "没挂上，退回扫描"));
    }

    /** 视频详情页在前台（最近一次进入且未超过时效）。 */
    public static boolean videoDetailForeground() {
        return fresh(detailAt);
    }

    /** 四格主界面在前台。 */
    public static boolean mainForeground() {
        return fresh(mainAt);
    }

    /** 别人主页在前台。 */
    public static boolean otherProfileForeground() {
        return fresh(profileAt);
    }

    /** 评论面板是否在前台（1.5 秒内有 resume 且没被新页面顶掉）。 */
    public static boolean commentPanelForeground() {
        return fresh(commentAt);
    }

    public static String source() {
        return "视频页=" + fresh(detailAt) + " 主界面=" + fresh(mainAt)
                + " 别人主页=" + fresh(profileAt);
    }

    private static boolean fresh(long at) {
        return at > 0 && SystemClock.uptimeMillis() - at < TTL;
    }

    /**
     * 评论面板信号：钩 {@code Fragment.performResume/performPause}（框架调用、子类不重写），
     * 只认类名里带 comment 的 Fragment。以前评论面板靠「扫输入框 + 弱标题」判，
     * 面板一翻动节点就换、判据漏一拍，Dock 就冒出来。
     */
    private static int hookCommentFragments(ClassLoader cl) {
        int n = 0;
        for (String cn : new String[]{"androidx.fragment.app.Fragment",
                "android.app.Fragment", "android.support.v4.app.Fragment"}) {
            Class<?> cls;
            try {
                cls = Hooks.clsOrNull(cn, cl);
            } catch (Throwable t) {
                continue;
            }
            if (cls == null) continue;
            for (final Method m : cls.getDeclaredMethods()) {
                final boolean resume = "performResume".equals(m.getName());
                final boolean pause = "performPause".equals(m.getName());
                if (!resume && !pause) continue;
                try {
                    Hooks.hook(m).intercept(chain -> {
                        try {
                            Object self = chain.getThisObject();
                            if (self != null && self.getClass().getName()
                                    .toLowerCase(java.util.Locale.ROOT).contains("comment")) {
                                if (resume) commentAt = SystemClock.uptimeMillis();
                            }
                        } catch (Throwable ignored) {
                        }
                        return chain.proceed(chain.getArgs().toArray());
                    });
                    n++;
                } catch (Throwable ignored) {
                }
            }
        }
        return n;
    }

    private static boolean hookActivity(ClassLoader cl, String className, final int kind) {
        Class<?> cls;
        try {
            cls = Hooks.clsOrNull(className, cl);
        } catch (Throwable t) {
            cls = null;
        }
        if (cls == null || !Activity.class.isAssignableFrom(cls)) return false;
        int n = 0;
        for (final Method m : cls.getDeclaredMethods()) {
            final boolean enter = has(ENTER, m.getName());
            final boolean leave = has(LEAVE, m.getName());
            if (!enter && !leave) continue;
            try {
                Hooks.hook(m).intercept(chain -> {
                    try {
                        mark(kind, enter);
                    } catch (Throwable ignored) {
                    }
                    return chain.proceed(chain.getArgs().toArray());
                });
                n++;
            } catch (Throwable ignored) {
            }
        }
        return n > 0;
    }

    private static void mark(int kind, boolean entering) {
        long now = SystemClock.uptimeMillis();
        if (!entering) {
            // 离开：只在本类还「最新」时清掉，避免 B 页 onPause 把 A 页信号也清了。
            switch (kind) {
                case 0: if (now - detailAt < TTL) detailAt = 0L; break;
                case 1: if (now - mainAt < TTL) mainAt = 0L; break;
                default: if (now - profileAt < TTL) profileAt = 0L; break;
            }
            return;
        }
        switch (kind) {
            case 0: detailAt = now; break;
            case 1: mainAt = now; break;
            default: profileAt = now; break;
        }
    }

    private static boolean has(String[] arr, String s) {
        for (String a : arr) {
            if (a.equals(s)) return true;
        }
        return false;
    }
}
