package com.hoverbar.app.apps.tencentpioneer;

import android.view.View;
import android.widget.TextView;

import com.hoverbar.app.Glass;
import com.hoverbar.app.Hooks;
import com.hoverbar.app.UnifiedDock;

import java.lang.reflect.Method;
import java.util.List;

/**
 * 腾讯先锋高亮跟随（只本家）。
 *
 * <p>拆官方包 8.0.0.7029501 核对：底栏是
 * {@code com.tencent.gamermm.ui.widget.tablayout.GamerBottomTabLayout}
 * extends {@code com.tencent.gamermm.tablayout.CommonTabLayout}。
 * 这套底栏<b>从不调 View.setSelected</b>：选中只存在它自己的
 * {@code mCurrentTab} 字段里（公开 {@code getCurrentTab()} 可读），
 * 切格走 {@code m(int, boolean)}，里面 q() 把每格
 * {@code tv_tab_title} 文字色设成选中色/未选中色、图标换选中/未选中资源
 * （或 APNG 选中动画）。统一机制原来扫格子 isSelected 永远扫不到，
 * 高亮就停在旧格（2026-12-26 用户真机：高亮没跟着走）；文字色原来
 * 按图标主色猜，猜出来有的绿有的不绿（用户真机指出，首页/社群文字
 * 要原生）。
 *
 * <p>做法：选中格读 getCurrentTab 实测；钩 m(int, boolean) 在宿主切格
 * 完成后通知 Dock 同步高亮并逐帧取图标两态/选中动画帧；文字两态色读
 * 原生 tv_tab_title 当前文字色实测（选中格那份 + 任一未选中格那份），
 * 不写死颜色、不按图标猜。读不到就记警告，不假报跟随。
 */
public final class TxfHighlight {

    private static boolean installed;
    private static Method getCurrentTabMethod;
    private static Class<?> getCurrentTabClass;
    private static int[] lastPair;
    private static String lastLoggedPair = "";

    private TxfHighlight() {}

    /** 钩宿主切格方法 m(int, boolean)：切完通知 Dock，高亮同帧跟上。 */
    public static synchronized void install(ClassLoader cl) {
        if (installed || cl == null) return;
        installed = true;
        try {
            Class<?> cls = cl.loadClass(
                    "com.tencent.gamermm.tablayout.CommonTabLayout");
            Method m = cls.getDeclaredMethod("m", int.class, boolean.class);
            m.setAccessible(true);
            Hooks.hook(m).intercept(chain -> {
                Object r = chain.proceed(chain.getArgs().toArray());
                try {
                    Object self = chain.getThisObject();
                    if (self instanceof View) {
                        int measured = selectedIndex((View) self, -1);
                        Glass.log("腾讯先锋:原生切格 getCurrentTab实测=" + measured);
                        // 只认已挂 Dock 的那条栏（UnifiedDock 按栏实例查，
                        // 宿主其它 CommonTabLayout 进来直接无操作）。
                        UnifiedDock.selectedChangedExternal((View) self, measured);
                    }
                } catch (Throwable ignored) {}
                return r;
            });
            Glass.log("腾讯先锋:高亮跟随钩子已挂 CommonTabLayout.m");
        } catch (Throwable t) {
            Glass.warn("腾讯先锋:高亮跟随钩子没挂上，高亮只能靠点击刷新 " + t);
        }
    }

    /**
     * 原生选中格实测：getCurrentTab()。count>0 时越界算没测到；
     * 读不到记警告并返回 -1（统一机制退回旧扫描，不假报）。
     */
    public static int selectedIndex(View bar, int count) {
        if (bar == null) return -1;
        try {
            Class<?> cls = bar.getClass();
            if (getCurrentTabMethod == null || getCurrentTabClass != cls) {
                getCurrentTabMethod = cls.getMethod("getCurrentTab");
                getCurrentTabClass = cls;
            }
            Object v = getCurrentTabMethod.invoke(bar);
            int idx = v instanceof Number ? ((Number) v).intValue() : -1;
            if (idx < 0 || (count > 0 && idx >= count)) {
                Glass.warnOnce("txf-current-tab-range",
                        "腾讯先锋:getCurrentTab实测越界=" + idx + " 格数=" + count
                                + "，高亮没跟上");
                return -1;
            }
            return idx;
        } catch (Throwable t) {
            Glass.warnOnce("txf-current-tab",
                    "腾讯先锋:getCurrentTab读不到，高亮没跟上 " + t);
            return -1;
        }
    }

    /**
     * 原生文字两态色实测 {选中色, 未选中色}：读每格 tv_tab_title 的
     * 当前文字色（宿主 q() 切格时刚设的）。中间 + 格文字是 GONE，
     * 选中落在它身上时用上一份实测对，不编颜色；一份都读不到返回
     * 上一份，首帧就读不到返回 null 并记警告。
     */
    public static int[] labelColors(List<View> cells, int selected) {
        int sel = 0;
        int unsel = 0;
        for (int i = 0; i < cells.size(); i++) {
            TextView title = titleOf(cells.get(i));
            if (title == null) continue;
            int color = title.getCurrentTextColor();
            if (color == 0) continue;
            if (i == selected) sel = color;
            else if (unsel == 0) unsel = color;
        }
        if (sel != 0 && unsel != 0) {
            lastPair = new int[]{sel, unsel};
        } else if (lastPair != null) {
            // 选中 + 格没文字/某格标题没认到：沿用上一份实测，不猜。
            if (sel == 0) sel = lastPair[0];
            if (unsel == 0) unsel = lastPair[1];
            lastPair = new int[]{sel, unsel};
        }
        if (lastPair == null) {
            Glass.warnOnce("txf-label-colors",
                    "腾讯先锋:原生文字色读不到(tv_tab_title没认到)，文字色没跟原生");
            return null;
        }
        String key = lastPair[0] + "/" + lastPair[1] + "/" + selected;
        if (!key.equals(lastLoggedPair)) {
            lastLoggedPair = key;
            Glass.log("腾讯先锋:原生文字色实测 选中格=" + selected
                    + " 选中色=#" + Integer.toHexString(lastPair[0])
                    + " 未选中色=#" + Integer.toHexString(lastPair[1]));
        }
        return lastPair.clone();
    }

    /** 格内原生标题 tv_tab_title；认不到退回格内最靠下带文字的 TextView。 */
    private static TextView titleOf(View cell) {
        if (cell == null) return null;
        try {
            int id = cell.getResources().getIdentifier(
                    "tv_tab_title", "id", TxfSpec.PKG);
            if (id != 0) {
                View v = cell.findViewById(id);
                if (v instanceof TextView
                        && v.getVisibility() == View.VISIBLE
                        && ((TextView) v).getText() != null
                        && ((TextView) v).getText().length() > 0) {
                    return (TextView) v;
                }
                if (v instanceof TextView) return null; // + 格标题 GONE，不顶替
            }
        } catch (Throwable ignored) {}
        return null;
    }
}
