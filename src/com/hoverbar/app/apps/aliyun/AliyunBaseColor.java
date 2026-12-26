package com.hoverbar.app.apps.aliyun;

import android.view.View;
import android.view.ViewGroup;

import com.hoverbar.app.Glass;
import com.hoverbar.app.UnifiedDock;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * 阿里云盘底色（2026-12-27 对比 0.2.110 旧扫描与 0.2.191 后本家恢复）。
 * 旧版具名层：父壳 LinearLayout#tabBarContainer 背景 ui_background_primary，内含 View#bottomLine 与 TabLayout#tabBar，内容 FrameLayout#fragment_container。本家按 id 精确认层清父壳和分隔线，内容铺屏底补栏高内边距。
 * 切格/挂载后有界 60 帧复查，帧数用完就停，不常驻扫描；
 * 清到的层登记进背景写入钩子，宿主写回同帧吞掉。
 * 日志只报实测：清了几层、父链名字、导航栏色、原生栏背景/alpha。
 */
public final class AliyunBaseColor {
    private AliyunBaseColor() {}
    private static final class State { int generation; int cleared; String note=""; final java.util.Set<View> seen=Collections.newSetFromMap(new WeakHashMap<View,Boolean>()); }
    private static final Map<View,State> STATES =
            Collections.synchronizedMap(new WeakHashMap<View,State>());

    public static void onSelectedChanged(View bar, ViewGroup decor, int selected) {
        if (bar == null || decor == null) return;
        State st = STATES.get(bar);
        if (st == null) { st = new State(); STATES.put(bar, st); }
        st.cleared = 0; st.note = ""; st.seen.clear();
        recheck(bar, decor, selected, st, ++st.generation, 60);
    }
    public static void onTeardown(View bar) {
        State st = STATES.remove(bar);
        if (st != null) st.generation++;
    }
    private static void recheck(View bar, ViewGroup decor, int selected,
                                State st, int gen, int left) {
        if (gen != st.generation || !bar.isAttachedToWindow()) return;
        try { apply(bar, decor, selected, st, left); } catch (Throwable ignored) {}
        if (left <= 1) { logTruth(bar, selected, st); return; }
        decor.postOnAnimation(() -> recheck(bar, decor, selected, st, gen, left - 1));
    }
    private static void logTruth(View bar, int selected, State st) {
        int nav = UnifiedDock.reapplyTransparentNavExternal(bar);
        String detail = "格=" + selected + " 本次清唯一层=" + st.cleared + "层(逐层名见底色动作行)"
                + " 父链=" + chain(bar)
                + " 原生栏背景=" + (bar.getBackground()==null?"已清":"还在")
                + " 原生栏alpha=" + bar.getAlpha()
                + " 导航栏=" + (nav==0?"透明":"未透明(0x"+Integer.toHexString(nav)+")")
                + (st.note.isEmpty()?"":" "+st.note)
                + " " + UnifiedDock.ancestorWindowTruthExternal(bar);
        if (bar.getBackground()==null && bar.getAlpha()<=0.01f && nav==0
                && UnifiedDock.ancestorWindowCleanExternal(bar)) {
            Glass.log("阿里云盘:底色复查 " + detail);
        } else {
            Glass.warn("阿里云盘:底色复查没去净 " + detail);
        }
    }

    private static String idName(View v) {
        try { return v.getId()==View.NO_ID?null:v.getResources().getResourceEntryName(v.getId()); }
        catch (Throwable t) { return null; }
    }
    private static String simple(View v){ String n=v.getClass().getName(); int i=n.lastIndexOf('.'); return i<0?n:n.substring(i+1); }
    private static boolean press(View bar, View v, State st){
        if(v==null||v==bar) return false;
        boolean ok=UnifiedDock.pressTransparentExternal(bar,v);
        try{ v.setForeground(null); }catch(Throwable ignored){}
        try{ v.setBackgroundTintList(null); }catch(Throwable ignored){}
        if(ok && st.seen.add(v)) st.cleared++;
        return ok;
    }
    private static int barH(View bar){ int h=bar.getHeight(); if(h<=0)h=bar.getMeasuredHeight();
        if(h<=0)h=(int)(56*bar.getResources().getDisplayMetrics().density); return h; }
    private static String chain(View bar){
        StringBuilder sb=new StringBuilder(); View cur=bar;
        for(int i=0;i<5&&cur!=null;i++){ if(i>0)sb.append('<'); sb.append(simple(cur));
            String id=idName(cur); if(id!=null)sb.append('#').append(id);
            Object p=cur.getParent(); cur=p instanceof View?(View)p:null; }
        return sb.toString();
    }


    private static void apply(View bar, ViewGroup decor, int selected, State st, int left) {
        Object p = bar.getParent();
        View shell = p instanceof View ? (View) p : null;
        if (shell != null) {
            st.note = "父壳=" + simple(shell) + "#" + idName(shell);
            press(bar, shell, st);
            if (shell instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) shell;
                for (int i = 0; i < g.getChildCount(); i++) {
                    View c = g.getChildAt(i);
                    if (c != null && c != bar) press(bar, c, st);
                }
            }
            Object gp = shell.getParent();
            if (gp instanceof ViewGroup) {
                ViewGroup root = (ViewGroup) gp;
                for (int i = 0; i < root.getChildCount(); i++) {
                    View c = root.getChildAt(i);
                    if ("fragment_container".equals(idName(c))) {
                        UnifiedDock.stretchToParentBottomExternal(bar, c);
                        UnifiedDock.paveContentWithPaddingExternal(bar, c, barH(bar), 0);
                    }
                }
            }
        }
        UnifiedDock.reapplyTransparentNavExternal(bar);
    }
}
