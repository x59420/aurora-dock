package com.hoverbar.app.apps.xianyu;

import android.view.View;
import android.view.ViewGroup;

import com.hoverbar.app.UnifiedDock;

/**
 * 闲鱼规格（干净重写）：只写锚点和几何。
 * 只留原生图标进统一悬浮Dock：藏原生栏去底色，图标/文字/角标/选中实时取原生格子，点击转发原生，显隐跟原生。本家不再有控制器/图标/角标代码。
 */
public final class XianyuSpec implements UnifiedDock.Spec {

    public static final String PKG = "com.taobao.idlefish";
    public static final XianyuSpec INSTANCE = new XianyuSpec();

    private XianyuSpec() {}

    @Override public String pkg() { return PKG; }
    @Override public String label() { return "闲鱼"; }
    @Override public String anchorClass() { return "android.widget.LinearLayout"; }
    @Override public String anchorId() { return "indicator_itmes"; }
    @Override public boolean pressTransparentBase() { return true; }
    @Override public boolean collapseOnHide() { return false; }
    // 底色本家复查：只压透明，不动高度、不动内容位置。
    @Override public void onSelectedChanged(View bar, ViewGroup decor, int selected) {
        XianyuBaseColor.onSelectedChanged(bar, decor, selected);
    }
    @Override public void onTeardown(View bar) {
        XianyuBaseColor.onTeardown(bar);
    }
    @Override public boolean popupSlot(int index) { return index == 2; }

    // 闲鱼角标本家读法：读格子 tag 的 unreadView 字段（不调
    // getUnreadView()，那会 inflate 隐藏层造假红点）；父层可见
    // 且 count>0 才数字、父层可见无数字才红点，其余无。
    @Override public Integer cellBadge(int index, View cell) {
        try {
            Object tag = cell.getTag();
            if (tag == null) return null;
            java.lang.reflect.Field f = null;
            for (Class<?> c = tag.getClass(); c != null && f == null;
                 c = c.getSuperclass()) {
                try { f = c.getDeclaredField("unreadView"); }
                catch (Throwable ignored) { }
            }
            if (f == null) return null;
            f.setAccessible(true);
            Object unread = f.get(tag);
            if (unread == null) return 0;
            if (unread instanceof View
                    && ((View) unread).getVisibility() != View.VISIBLE) {
                return 0;
            }
            try {
                Object count = unread.getClass().getMethod("getCount")
                        .invoke(unread);
                if (count instanceof Number
                        && ((Number) count).intValue() > 0) {
                    int v = ((Number) count).intValue();
                    return v > 99 ? 100 : v;
                }
            } catch (Throwable ignored) {
            }
            return unread instanceof View && ((View) unread).isShown() ? -1 : 0;
        } catch (Throwable ignored) {
            return null;
        }
    }

    // 闲鱼选中真值读每格 tag 的 ViewHolder.isSelected 字段
    // （格子 View.isSelected 扫描不到，旧版靠乐观值假切格）。
    @Override public int selectedIndex(View bar, java.util.List<View> cells) {
        for (int i = 0; i < cells.size(); i++) {
            try {
                Object tag = cells.get(i).getTag();
                if (tag == null) continue;
                java.lang.reflect.Field f = null;
                for (Class<?> c = tag.getClass(); c != null && f == null;
                     c = c.getSuperclass()) {
                    try { f = c.getDeclaredField("isSelected"); }
                    catch (Throwable ignored) { }
                }
                if (f != null) {
                    f.setAccessible(true);
                    if (Boolean.TRUE.equals(f.get(tag))) return i;
                }
            } catch (Throwable ignored) {
            }
        }
        return -1;
    }

    // 闲鱼真发布键是壳内 post_wrapper，不在格子里（旧扫描实证）；
    // 只在壳子树限深找，找到只点它，找不到退格子并由点格日志记名。
    @Override public View clickTarget(int index, View bar, View cell) {
        if (index != 2) return null;
        View shell = bar;
        for (int i = 0; i < 5 && shell != null; i++) {
            try {
                if ("id_indicator".equals(shell.getResources()
                        .getResourceEntryName(shell.getId()))) break;
            } catch (Throwable ignored) {
            }
            Object parent = shell.getParent();
            shell = parent instanceof View ? (View) parent : null;
        }
        if (shell instanceof ViewGroup) {
            View found = findByIdName((ViewGroup) shell, "post_wrapper", 0);
            if (found != null) return found;
        }
        return null;
    }

    private static View findByIdName(ViewGroup g, String name, int depth) {
        if (depth > 4) return null;
        for (int i = 0; i < g.getChildCount(); i++) {
            View c = g.getChildAt(i);
            try {
                if (name.equals(c.getResources()
                        .getResourceEntryName(c.getId()))) return c;
            } catch (Throwable ignored) {
            }
            if (c instanceof ViewGroup) {
                View found = findByIdName((ViewGroup) c, name, depth + 1);
                if (found != null) return found;
            }
        }
        return null;
    }

    @Override public String category() { return "购物"; }
    @Override public String shortName() { return "XY"; }
    @Override public String desc() { return "底部五格"; }
    @Override public String sortKey() { return "XY"; }
    @Override public int accent() { return 0xFFFFE500; }
}
