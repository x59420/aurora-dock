package com.aurora.dock.apps.youtube;

import android.app.Activity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.FrameLayout;
import android.widget.TextView;

import com.aurora.dock.Glass;
import com.aurora.dock.SelfMask;
import com.aurora.dock.apps.ChromeKit;

import com.aurora.dock.apps.aliyun.AliyunAdapter;
import com.aurora.dock.apps.douyin.DouyinAdapter;
import com.aurora.dock.apps.fanqie.FanqieAdapter;
import com.aurora.dock.apps.momo.MomoAdapter;
import com.aurora.dock.apps.pdd.PddAdapter;
import com.aurora.dock.apps.taobao.TaobaoAdapter;
import com.aurora.dock.apps.telecom.TelecomAdapter;
import com.aurora.dock.apps.tieba.TiebaAdapter;
import com.aurora.dock.apps.unicom.UnicomAdapter;
import com.aurora.dock.apps.xhs.XhsAdapter;
import com.aurora.dock.apps.xianyu.XianyuAdapter;
import com.aurora.dock.apps.youtube.YoutubeAdapter;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.WeakHashMap;

import static com.aurora.dock.apps.ChromeKit.*;

/**
 * YouTube 的页面规则（0.2.0：从 LiquidTabHosts 拆出来的一家一份）。
 *
 * 只跟这一家的页面结构有关：底色留在哪一层、宿主把底栏高度当成什么占位、
 * 哪一页该把内容铺到屏底。玻璃怎么画、dock 长什么样、手势和点击转发都不在这里。
 * 改这家只动这个文件。
 */
public final class YoutubeChrome {

    private YoutubeChrome() {}

    // ------------------------------------------------------------------ ③ YouTube

    private static final class YtState {
        ViewGroup page;
        int baseMargin;
        int extension;
        long lastScan;
        final WeakHashMap<View, Integer> paddings = new WeakHashMap<View, Integer>();
    }

    private static final WeakHashMap<Activity, YtState> YT = new WeakHashMap<Activity, YtState>();

    /**
     * YouTube Shorts：Shorts 的根是 reel_watch_fragment_root，它上面还有一层
     * pane_fragment_container 把底栏高度当成 paddingBottom 留着。
     *
     * LiquidTab（YouTubeShortsLayout）两步：
     *  - 先把 pane_fragment_container 的下内边距（= 底栏高度）归零；
     *  - 再算「页面底边到内容区底边」的差，把 Shorts 根的下边距按这个差往下延（不超过内容区的四分之一），
     *    这样解码层的位置不动，只是底下那截占位被吃掉。
     */
    /**
     * YouTube —— 0.1.71（用户第 2 条）：**Shorts 页不再下沉**。
     *
     * 0.1.70 照 LiquidTab 的 YouTubeShortsLayout 把 Shorts 根的下边距往下延、
     * 把 pane_fragment_container 的 paddingBottom 归零，页面向下铺满 ——
     * 用户看到的就是「Shorts 界面整个往下沉」。现在这两条都不做：
     * Shorts 页保持原生布局一个像素不动，玻璃就浮在它上面。
     * （以前延过的先按原值还回去，避免热更新时旧值留在页面上。）
     */
    public static void apply(Activity act, ViewGroup bar, int origBarH) {
        YtState st = YT.get(act);
        if (st == null) return;
        restoreYt(st);
    }

    private static void restoreYt(YtState st) {
        try {
            for (View v : st.paddings.keySet()) {
                Integer p = st.paddings.get(v);
                if (v != null && p != null && v.getPaddingBottom() != p) {
                    v.setPadding(v.getPaddingLeft(), v.getPaddingTop(), v.getPaddingRight(), p);
                }
            }
            st.paddings.clear();
            View page = st.page;
            if (page != null) {
                ViewGroup.LayoutParams lp = page.getLayoutParams();
                if (lp instanceof ViewGroup.MarginLayoutParams) {
                    ViewGroup.MarginLayoutParams m = (ViewGroup.MarginLayoutParams) lp;
                    if (m.bottomMargin != st.baseMargin) {
                        m.bottomMargin = st.baseMargin;
                        page.setLayoutParams(m);
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        st.page = null;
        st.extension = 0;
    }

}
