package com.hoverbar.app.apps.douyin;

import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import com.hoverbar.app.Glass;
import com.hoverbar.app.UnifiedDock;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * 抖音底色（2026-12-27 对比 0.2.110 旧扫描与 0.2.191 后本家恢复）。
 * 旧版清原生栏向上十层祖先背景、整宽矮兄弟 alpha 压零；本家有界复查同口径，只动栏祖先链和其整宽矮无字不可点兄弟。
 * 切格/挂载后有界 60 帧复查，帧数用完就停，不常驻扫描；
 * 清到的层登记进背景写入钩子，宿主写回同帧吞掉。
 * 日志只报实测：清了几层、父链名字、导航栏色、原生栏背景/alpha。
 */
public final class DouyinBaseColor {
    private DouyinBaseColor() {}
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
            Glass.log("抖音:底色复查 " + detail);
        } else {
            Glass.warn("抖音:底色复查没去净 " + detail);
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
    private static View findByIdName(View root,String name,int[] budget){
        if(root==null||budget[0]--<=0)return null;
        if(name.equals(idName(root)))return root;
        if(root instanceof ViewGroup){ ViewGroup g=(ViewGroup)root;
            for(int i=0;i<g.getChildCount();i++){ View r=findByIdName(g.getChildAt(i),name,budget); if(r!=null)return r; } }
        return null;
    }
    private static String chain(View bar){
        StringBuilder sb=new StringBuilder(); View cur=bar;
        for(int i=0;i<5&&cur!=null;i++){ if(i>0)sb.append('<'); sb.append(simple(cur));
            String id=idName(cur); if(id!=null)sb.append('#').append(id);
            Object p=cur.getParent(); cur=p instanceof View?(View)p:null; }
        return sb.toString();
    }


    private static void apply(View bar, ViewGroup decor, int selected, State st, int left) {
        View cur = bar; int bh = barH(bar);
        for (int i = 0; i < 10; i++) {
            Object p = cur.getParent(); if (!(p instanceof ViewGroup)) break;
            ViewGroup g = (ViewGroup) p;
            if (g.getHeight() > 0 && g.getHeight() <= bh * 2.5f) press(bar, g, st);
            for (int j = 0; j < g.getChildCount(); j++) {
                View c = g.getChildAt(j);
                if (c == null || c == cur || c.getVisibility() == View.GONE) continue;
                if (g.getWidth() > 0 && c.getWidth() < g.getWidth() * 0.8f) continue;
                if (c.getHeight() > bh * 2.5f || c.isClickable()) continue;
                if (c instanceof TextView && ((TextView) c).getText() != null
                        && ((TextView) c).getText().length() > 0) continue;
                press(bar, c, st);
                if (c.getAlpha() > 0.01f) c.setAlpha(0f);
            }
            cur = g;
        }
        UnifiedDock.reapplyTransparentNavExternal(bar);
    }
}
