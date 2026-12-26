package com.hoverbar.app.apps.pdd;

import android.view.View;
import android.view.ViewGroup;

import com.hoverbar.app.Glass;
import com.hoverbar.app.UnifiedDock;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * 拼多多底色（2026-12-27 对比 0.2.110 旧扫描与 0.2.191 后本家恢复）。
 * 旧版明确不清父层 MainFrameContainerView（整页容器，摘了闪烁露白），只清栏自身前景/tint、分隔线 alpha 压零、主内容 FrameLayout 铺满盖父层底。
 * 切格/挂载后有界 60 帧复查，帧数用完就停，不常驻扫描；
 * 清到的层登记进背景写入钩子，宿主写回同帧吞掉。
 * 日志只报实测：清了几层、父链名字、导航栏色、原生栏背景/alpha。
 */
public final class PddBaseColor {
    private PddBaseColor() {}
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
            Glass.log("拼多多:底色复查 " + detail);
        } else {
            Glass.warn("拼多多:底色复查没去净 " + detail);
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
    private static String chain(View bar){
        StringBuilder sb=new StringBuilder(); View cur=bar;
        for(int i=0;i<5&&cur!=null;i++){ if(i>0)sb.append('<'); sb.append(simple(cur));
            String id=idName(cur); if(id!=null)sb.append('#').append(id);
            Object p=cur.getParent(); cur=p instanceof View?(View)p:null; }
        return sb.toString();
    }


    private static void apply(View bar, ViewGroup decor, int selected, State st, int left) {
        // 父层故意不清（旧版实证：摘了整页闪烁露白）。
        Object p = bar.getParent();
        if (p instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) p;
            st.note = "父层=" + simple(g) + "(故意不清)";
            float density = bar.getResources().getDisplayMetrics().density;
            for (int i = 0; i < g.getChildCount(); i++) {
                View c = g.getChildAt(i);
                if (c == null || c == bar || c.getVisibility() != View.VISIBLE) continue;
                // 分隔线：裸 View、1-2dp、整宽
                if (c.getClass() == View.class && c.getHeight() > 0
                        && c.getHeight() <= (int) (3 * density)
                        && g.getWidth() > 0 && c.getWidth() >= g.getWidth() * 0.9f) {
                    press(bar, c, st);
                    if (c.getAlpha() > 0.01f) c.setAlpha(0f);
                    continue;
                }
                // 主内容：整宽够高 FrameLayout 铺满盖父层底
                if (c instanceof android.widget.FrameLayout
                        && g.getWidth() > 0 && c.getWidth() >= g.getWidth() * 0.95f
                        && g.getHeight() > 0 && c.getHeight() >= g.getHeight() * 0.7f) {
                    UnifiedDock.stretchToParentBottomExternal(bar, c);
                }
            }
        }
        UnifiedDock.reapplyTransparentNavExternal(bar);
    }
}
