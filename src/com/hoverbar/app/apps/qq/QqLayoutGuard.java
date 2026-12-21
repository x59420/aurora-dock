package com.hoverbar.app.apps.qq;

import com.hoverbar.app.Hooks;
import io.github.libxposed.api.XposedInterface;
import android.app.Activity;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.ViewGroup;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import java.util.WeakHashMap;

import com.hoverbar.app.Glass;


/**
 * QQ专属布局守卫（LiquidTab 对齐第 7 项）：我们写进宿主视图树的值
 * 全部登记在这里，宿主写回时在 View 分发点当场拦截，不等轮询/predraw 补压。
 *
 * 为什么分发点是最牢固的一层：setAlpha/setBackground/setPadding/
 * setLayoutParams/setTranslationX/Y 是宿主改这些值的必经入口，在 before
 * 钩子里把参数改回登记值，宿主那一帧根本画不出写回的样子；predraw 压制
 * 和低频 poll 只作第二、三层兜底（子类重写 setter 不调 super 时分发钩子
 * 够不着，靠它们补）。requestLayout 分发点再复核一遍当前值，挡住
 * 直接改 LayoutParams 字段、反射写字段这类绕过 setter 的写回——布局
 * 真正生效前最后一刻把值按回去。
 *
 * 登记范围只限我们自己写过的值，绝不冻结宿主的正常布局：
 *   - 原生底栏/伴生层 alpha=0（让位）、摘掉的背景/前景=null（铺底）；
 *   - 我们自己的挡板（控件避让）的 LayoutParams/padding/translation；
 *   - 原生底栏占位只防「塌陷」：LayoutParams 宽/高被写成 0 时按回登记值，
 *     宿主正常改尺寸（转屏/主题/字号）一律放行并在 tick 里刷新登记。
 * 每项都记原值，release 时原样还原；还原走 applying 旁路，不会被自己的
 * 钩子拦回去。注册表弱键，视图死了自动出表；钩子只对登记过的视图生效，
 * 其余视图只有一次弱表查询的开销。
 */
public final class QqLayoutGuard {

    private static final class Entry {
        WeakReference<Activity> owner;
        boolean alphaGuard;
        float alphaDesired;
        float alphaOriginal;
        boolean bgGuard;
        Drawable bgOriginal;
        Drawable fgOriginal;
        boolean paddingGuard;
        final int[] padDesired = new int[4];
        final int[] padOriginal = new int[4];
        boolean translationGuard;
        float txDesired;
        float tyDesired;
        float txOriginal;
        float tyOriginal;
        /** 0=不守，1=挡板精确守（宽高+边距），2=底栏占位防塌陷（只挡写成 0）。 */
        int lpMode;
        int lpWidth;
        int lpHeight;
        int lpLeft;
        int lpTop;
        int lpRight;
        int lpBottom;
    }

    private static final WeakHashMap<View, Entry> ENTRIES = new WeakHashMap<View, Entry>();
    private static volatile boolean hooked;
    private static volatile long hookFailAt;
    /** 我们自己还原/写入时置位，钩子见了直接放行，避免拦自己。 */
    private static final ThreadLocal<Boolean> APPLYING = new ThreadLocal<Boolean>();

    private QqLayoutGuard() {
    }

    private static boolean applying() {
        return Boolean.TRUE.equals(APPLYING.get());
    }

    private static Entry entry(View v, boolean create) {
        if (v == null) return null;
        synchronized (ENTRIES) {
            Entry e = ENTRIES.get(v);
            if (e == null && create) {
                e = new Entry();
                ENTRIES.put(v, e);
            }
            return e;
        }
    }

    public static boolean isRegistered(View v) {
        return entry(v, false) != null;
    }

    private static void setOwner(Entry e, Activity owner) {
        if (owner != null) e.owner = new WeakReference<Activity>(owner);
    }

    /**
     * 登记 alpha 让位：必须在 SelfMask.mask 之后调，original 传
     * SelfMask.effectiveAlpha(view)（mask 前的原值）。登记后宿主
     * setAlpha(非 0) 在分发点被改回 0。
     */
    public static void registerAlpha(View v, float original, Activity owner) {
        if (QqSelfMask.insideContentList(v) && !QqSelfMask.bandPlaceholder(v)) { release(v); return; }
        Entry e = entry(v, true);
        if (e == null) return;
        synchronized (ENTRIES) {
            if (!e.alphaGuard) {
                e.alphaGuard = true;
                e.alphaDesired = 0f;
                e.alphaOriginal = original;
            }
            setOwner(e, owner);
        }
    }

    /**
     * 登记摘背景（铺底）：必须在 SelfMask.clearBackground 之前调，
     * 先把原 drawable 记下来。登记后宿主 setBackground/setForeground
     * 写回任何非 null 都在分发点被改成 null。
     */
    public static void registerBackground(View v, Activity owner) {
        if (QqSelfMask.insideContentList(v) && !QqSelfMask.bandPlaceholder(v)
                && !QqSelfMask.bandShell(v)) { release(v); return; }
        Entry e = entry(v, true);
        if (e == null) return;
        synchronized (ENTRIES) {
            if (!e.bgGuard) {
                e.bgGuard = true;
                try { e.bgOriginal = v.getBackground(); } catch (Throwable ignored) { }
                try { e.fgOriginal = v.getForeground(); } catch (Throwable ignored) { }
            }
            setOwner(e, owner);
        }
    }

    /**
     * 登记底栏占位防塌陷：记下当前 LayoutParams 的具体宽高。
     * 宿主把宽/高写成 0（占位塌掉、内容顶上来）时按回登记值；
     * 写成其它具体值是正常改尺寸，放行，tick 里 refreshBarPlaceholder 跟进。
     */
    public static void registerBarPlaceholder(View v, Activity owner) {
        Entry e = entry(v, true);
        if (e == null) return;
        synchronized (ENTRIES) {
            if (e.lpMode == 0) e.lpMode = 2;
            setOwner(e, owner);
            captureLp(e, v);
        }
    }

    /** tick/applyGeometry 里跟进底栏的正常尺寸变化，防塌陷登记值别过期。 */
    public static void refreshBarPlaceholder(View v) {
        Entry e = entry(v, false);
        if (e == null) return;
        synchronized (ENTRIES) {
            if (e.lpMode == 2) captureLp(e, v);
        }
    }

    private static void captureLp(Entry e, View v) {
        try {
            ViewGroup.LayoutParams lp = v.getLayoutParams();
            if (lp == null) return;
            if (lp.width > 0) e.lpWidth = lp.width;
            if (lp.height > 0) e.lpHeight = lp.height;
            if (lp instanceof ViewGroup.MarginLayoutParams) {
                ViewGroup.MarginLayoutParams m = (ViewGroup.MarginLayoutParams) lp;
                e.lpLeft = m.leftMargin;
                e.lpTop = m.topMargin;
                e.lpRight = m.rightMargin;
                e.lpBottom = m.bottomMargin;
            }
        } catch (Throwable ignored) {
        }
    }

    /**
     * 登记我们自己的挡板：padding/translation 钉 0，LayoutParams 由
     * applyLayoutParams 每次写入时同步登记，宿主（或宿主的布局代码）
     * 碰它一律按回。
     */
    public static void registerShield(View v, Activity owner) {
        Entry e = entry(v, true);
        if (e == null) return;
        synchronized (ENTRIES) {
            e.paddingGuard = true;
            e.translationGuard = true;
            e.lpMode = 1;
            setOwner(e, owner);
            captureLp(e, v);
        }
    }

    /** 挡板几何写入的唯一入口：先登记期望值，再旁路写入。 */
    public static void applyLayoutParams(View v, ViewGroup.LayoutParams lp) {
        if (v == null || lp == null) return;
        Entry e = entry(v, false);
        if (e != null) {
            synchronized (ENTRIES) {
                e.lpWidth = lp.width;
                e.lpHeight = lp.height;
                if (lp instanceof ViewGroup.MarginLayoutParams) {
                    ViewGroup.MarginLayoutParams m = (ViewGroup.MarginLayoutParams) lp;
                    e.lpLeft = m.leftMargin;
                    e.lpTop = m.topMargin;
                    e.lpRight = m.rightMargin;
                    e.lpBottom = m.bottomMargin;
                }
            }
        }
        APPLYING.set(Boolean.TRUE);
        try {
            v.setLayoutParams(lp);
        } catch (Throwable ignored) {
        } finally {
            APPLYING.remove();
        }
    }

    /**
     * 解除登记并还原原值（alpha/背景/前景/padding/translation）。
     * LayoutParams 只还原挡板模式；底栏占位模式我们从没写过它的尺寸，
     * 还原旧快照反而会把宿主后来的正常改尺寸打回去，所以不碰。
     * 调用方随后照旧 SelfMask.restore 也无妨：值相同，幂等。
     */
    public static void release(View v) {
        if (v == null) return;
        Entry e;
        synchronized (ENTRIES) { e = ENTRIES.remove(v); }
        if (e == null) return;
        APPLYING.set(Boolean.TRUE);
        try {
            if (e.alphaGuard) {
                try { v.setAlpha(e.alphaOriginal); } catch (Throwable ignored) { }
            }
            if (e.bgGuard) {
                try { v.setBackground(e.bgOriginal); } catch (Throwable ignored) { }
                try { v.setForeground(e.fgOriginal); } catch (Throwable ignored) { }
            }
            if (e.paddingGuard) {
                try {
                    v.setPadding(e.padOriginal[0], e.padOriginal[1],
                            e.padOriginal[2], e.padOriginal[3]);
                } catch (Throwable ignored) { }
            }
            if (e.translationGuard) {
                try { v.setTranslationX(e.txOriginal); } catch (Throwable ignored) { }
                try { v.setTranslationY(e.tyOriginal); } catch (Throwable ignored) { }
            }
            if (e.lpMode == 1) {
                try {
                    ViewGroup.LayoutParams lp = v.getLayoutParams();
                    if (lp != null) {
                        lp.width = e.lpWidth;
                        lp.height = e.lpHeight;
                        if (lp instanceof ViewGroup.MarginLayoutParams) {
                            ViewGroup.MarginLayoutParams m =
                                    (ViewGroup.MarginLayoutParams) lp;
                            m.leftMargin = e.lpLeft;
                            m.topMargin = e.lpTop;
                            m.rightMargin = e.lpRight;
                            m.bottomMargin = e.lpBottom;
                        }
                        v.setLayoutParams(lp);
                    }
                } catch (Throwable ignored) { }
            }
        } finally {
            APPLYING.remove();
        }
    }

    /** 拆除/关开关时把这个页面名下的登记全部还原解除，不漏一层。 */
    public static void releaseOwner(Activity owner) {
        if (owner == null) return;
        List<View> mine = new ArrayList<View>();
        synchronized (ENTRIES) {
            for (java.util.Map.Entry<View, Entry> en : ENTRIES.entrySet()) {
                Entry e = en.getValue();
                if (e != null && e.owner != null && e.owner.get() == owner) {
                    mine.add(en.getKey());
                }
            }
        }
        for (int i = 0; i < mine.size(); i++) release(mine.get(i));
    }

    /** requestLayout 分发点复核：绕过 setter 直接改字段的写回，在布局生效前按回。 */
    private static void reassert(View v, Entry e) {
        // 登记后被回收进真列表（消息行复用）：守卫再拦宿主重绑写回背景/alpha
        // 就是整列背景消失。解除登记还原，放行宿主。
        if ((e.bgGuard || e.alphaGuard) && QqSelfMask.insideContentList(v)
                && !QqSelfMask.bandPlaceholder(v)
                && !(e.bgGuard && !e.alphaGuard && QqSelfMask.bandShell(v))) {
            QqSelfMask.protectLog(v, "LayoutGuard解除登记");
            release(v);
            return;
        }
        APPLYING.set(Boolean.TRUE);
        try {
            if (e.alphaGuard && v.getAlpha() != e.alphaDesired) {
                v.setAlpha(e.alphaDesired);
            }
            if (e.bgGuard) {
                if (v.getBackground() != null) v.setBackground(null);
                if (v.getForeground() != null) v.setForeground(null);
            }
            if (e.paddingGuard
                    && (v.getPaddingLeft() != e.padDesired[0]
                    || v.getPaddingTop() != e.padDesired[1]
                    || v.getPaddingRight() != e.padDesired[2]
                    || v.getPaddingBottom() != e.padDesired[3])) {
                v.setPadding(e.padDesired[0], e.padDesired[1],
                        e.padDesired[2], e.padDesired[3]);
            }
            if (e.translationGuard) {
                if (v.getTranslationX() != e.txDesired) v.setTranslationX(e.txDesired);
                if (v.getTranslationY() != e.tyDesired) v.setTranslationY(e.tyDesired);
            }
            if (e.lpMode != 0) {
                ViewGroup.LayoutParams lp = v.getLayoutParams();
                if (lp != null) {
                    boolean dirty = false;
                    if (e.lpMode == 1) {
                        if (lp.width != e.lpWidth) { lp.width = e.lpWidth; dirty = true; }
                        if (lp.height != e.lpHeight) { lp.height = e.lpHeight; dirty = true; }
                        if (lp instanceof ViewGroup.MarginLayoutParams) {
                            ViewGroup.MarginLayoutParams m =
                                    (ViewGroup.MarginLayoutParams) lp;
                            if (m.leftMargin != e.lpLeft) { m.leftMargin = e.lpLeft; dirty = true; }
                            if (m.topMargin != e.lpTop) { m.topMargin = e.lpTop; dirty = true; }
                            if (m.rightMargin != e.lpRight) { m.rightMargin = e.lpRight; dirty = true; }
                            if (m.bottomMargin != e.lpBottom) { m.bottomMargin = e.lpBottom; dirty = true; }
                        }
                    } else {
                        if (e.lpWidth > 0 && lp.width == 0) { lp.width = e.lpWidth; dirty = true; }
                        if (e.lpHeight > 0 && lp.height == 0) { lp.height = e.lpHeight; dirty = true; }
                    }
                    // 只改字段不调 setLayoutParams：已经在 requestLayout 里了，
                    // 本次布局就会用新值，再调一次只会递归。
                    if (dirty) { /* 字段已按回，等本次布局生效 */ }
                }
            }
        } catch (Throwable ignored) {
        } finally {
            APPLYING.remove();
        }
    }

    /**
     * 挂分发点钩子，整个进程一次。每个钩子都先查登记表：没登记的视图
     * 立刻放行。钩子挂不上也不致命——predraw 压制 + 低频 poll 还在。
     */
    public static void installHooks() {
        if (hooked) return;
        // 挂钩失败不永久放弃：10 秒后下一次登记时重试（重复挂上的钩子
        // 改写的是同一个登记值，幂等无害）。
        if (hookFailAt != 0L
                && android.os.SystemClock.uptimeMillis() - hookFailAt < 10000L) {
            return;
        }
        try {
            for (java.lang.reflect.Method hb$130 : View.class.getDeclaredMethods()) { if (!hb$130.getName().equals("setAlpha")) continue; Hooks.hook(hb$130).intercept(chain -> {
                Object[] args = chain.getArgs().toArray();
                Object[] res = new Object[1];
                boolean[] skip = new boolean[1];
                Before: {
                    
                    if (applying() || !(chain.getThisObject() instanceof View)) break Before;
                    Entry e = entry((View) chain.getThisObject(), false);
                    if (e == null || !e.alphaGuard) break Before;
                    if (QqSelfMask.insideContentList((View) chain.getThisObject()) && !QqSelfMask.bandPlaceholder((View) chain.getThisObject())) {
                        release((View) chain.getThisObject());
                        break Before;
                    }
                    if (args != null && args.length == 1
                            && args[0] instanceof Float
                            && ((Float) args[0]) != e.alphaDesired) {
                        args[0] = e.alphaDesired;
                    }
                    
                }
                if (!skip[0]) res[0] = chain.proceed(args);
                return res[0];
            }); };
            XposedInterface.Hooker bgHook = chain -> {
                Object[] args = chain.getArgs().toArray();
                Object[] res = new Object[1];
                boolean[] skip = new boolean[1];
                Before: {
                    
                    if (applying() || !(chain.getThisObject() instanceof View)) break Before;
                    Entry e = entry((View) chain.getThisObject(), false);
                    if (e == null || !e.bgGuard) break Before;
                    if (QqSelfMask.insideContentList((View) chain.getThisObject()) && !QqSelfMask.bandPlaceholder((View) chain.getThisObject()) && !QqSelfMask.bandShell((View) chain.getThisObject())) {
                        release((View) chain.getThisObject());
                        break Before;
                    }
                    if (args != null && args.length == 1
                            && args[0] != null) {
                        args[0] = null;
                    }
                    
                }
                if (!skip[0]) res[0] = chain.proceed(args);
                return res[0];
            };
            for (java.lang.reflect.Method hb$131 : View.class.getDeclaredMethods()) { if (!hb$131.getName().equals("setBackground")) continue; Hooks.hook(hb$131).intercept(bgHook); };
            for (java.lang.reflect.Method hb$132 : View.class.getDeclaredMethods()) { if (!hb$132.getName().equals("setForeground")) continue; Hooks.hook(hb$132).intercept(bgHook); };
            for (java.lang.reflect.Method hb$133 : View.class.getDeclaredMethods()) { if (!hb$133.getName().equals("setPadding")) continue; Hooks.hook(hb$133).intercept(chain -> {
                Object[] args = chain.getArgs().toArray();
                Object[] res = new Object[1];
                boolean[] skip = new boolean[1];
                Before: {
                    
                    if (applying() || !(chain.getThisObject() instanceof View)) break Before;
                    Entry e = entry((View) chain.getThisObject(), false);
                    if (e == null || !e.paddingGuard) break Before;
                    if (args != null && args.length == 4) {
                        args[0] = e.padDesired[0];
                        args[1] = e.padDesired[1];
                        args[2] = e.padDesired[2];
                        args[3] = e.padDesired[3];
                    }
                    
                }
                if (!skip[0]) res[0] = chain.proceed(args);
                return res[0];
            }); };
            for (java.lang.reflect.Method hb$134 : View.class.getDeclaredMethods()) { if (!hb$134.getName().equals("setPaddingRelative")) continue; Hooks.hook(hb$134).intercept(chain -> {
                Object[] args = chain.getArgs().toArray();
                Object[] res = new Object[1];
                boolean[] skip = new boolean[1];
                Before: {
                    
                    if (applying() || !(chain.getThisObject() instanceof View)) break Before;
                    View v = (View) chain.getThisObject();
                    Entry e = entry(v, false);
                    if (e == null || !e.paddingGuard) break Before;
                    if (args != null && args.length == 4) {
                        boolean rtl = false;
                        try {
                            rtl = v.getLayoutDirection()
                                    == View.LAYOUT_DIRECTION_RTL;
                        } catch (Throwable ignored) { }
                        args[0] = rtl ? e.padDesired[2] : e.padDesired[0];
                        args[1] = e.padDesired[1];
                        args[2] = rtl ? e.padDesired[0] : e.padDesired[2];
                        args[3] = e.padDesired[3];
                    }
                    
                }
                if (!skip[0]) res[0] = chain.proceed(args);
                return res[0];
            }); };
            for (java.lang.reflect.Method hb$135 : View.class.getDeclaredMethods()) { if (!hb$135.getName().equals("setTranslationX")) continue; Hooks.hook(hb$135).intercept(chain -> {
                Object[] args = chain.getArgs().toArray();
                Object[] res = new Object[1];
                boolean[] skip = new boolean[1];
                Before: {
                    
                    if (applying() || !(chain.getThisObject() instanceof View)) break Before;
                    Entry e = entry((View) chain.getThisObject(), false);
                    if (e == null || !e.translationGuard) break Before;
                    if (args != null && args.length == 1) {
                        args[0] = e.txDesired;
                    }
                    
                }
                if (!skip[0]) res[0] = chain.proceed(args);
                return res[0];
            }); };
            for (java.lang.reflect.Method hb$136 : View.class.getDeclaredMethods()) { if (!hb$136.getName().equals("setTranslationY")) continue; Hooks.hook(hb$136).intercept(chain -> {
                Object[] args = chain.getArgs().toArray();
                Object[] res = new Object[1];
                boolean[] skip = new boolean[1];
                Before: {
                    
                    if (applying() || !(chain.getThisObject() instanceof View)) break Before;
                    Entry e = entry((View) chain.getThisObject(), false);
                    if (e == null || !e.translationGuard) break Before;
                    if (args != null && args.length == 1) {
                        args[0] = e.tyDesired;
                    }
                    
                }
                if (!skip[0]) res[0] = chain.proceed(args);
                return res[0];
            }); };
            for (java.lang.reflect.Method hb$137 : View.class.getDeclaredMethods()) { if (!hb$137.getName().equals("setLayoutParams")) continue; Hooks.hook(hb$137).intercept(chain -> {
                Object[] args = chain.getArgs().toArray();
                Object[] res = new Object[1];
                boolean[] skip = new boolean[1];
                Before: {
                    
                    if (applying() || !(chain.getThisObject() instanceof View)) break Before;
                    Entry e = entry((View) chain.getThisObject(), false);
                    if (e == null || e.lpMode == 0) break Before;
                    if (args == null || args.length != 1
                            || !(args[0] instanceof ViewGroup.LayoutParams)) {
                        break Before;
                    }
                    ViewGroup.LayoutParams lp =
                            (ViewGroup.LayoutParams) args[0];
                    if (e.lpMode == 1) {
                        lp.width = e.lpWidth;
                        lp.height = e.lpHeight;
                        if (lp instanceof ViewGroup.MarginLayoutParams) {
                            ViewGroup.MarginLayoutParams m =
                                    (ViewGroup.MarginLayoutParams) lp;
                            m.leftMargin = e.lpLeft;
                            m.topMargin = e.lpTop;
                            m.rightMargin = e.lpRight;
                            m.bottomMargin = e.lpBottom;
                        }
                    } else {
                        if (e.lpWidth > 0 && lp.width == 0) lp.width = e.lpWidth;
                        if (e.lpHeight > 0 && lp.height == 0) lp.height = e.lpHeight;
                    }
                    
                }
                if (!skip[0]) res[0] = chain.proceed(args);
                return res[0];
            }); };
            for (java.lang.reflect.Method hb$138 : View.class.getDeclaredMethods()) { if (!hb$138.getName().equals("requestLayout")) continue; Hooks.hook(hb$138).intercept(chain -> {
                Object[] args = chain.getArgs().toArray();
                Object[] res = new Object[1];
                boolean[] skip = new boolean[1];
                Before: {
                    
                    if (applying() || !(chain.getThisObject() instanceof View)) break Before;
                    View v = (View) chain.getThisObject();
                    Entry e = entry(v, false);
                    if (e == null) break Before;
                    reassert(v, e);
                    
                }
                if (!skip[0]) res[0] = chain.proceed(args);
                return res[0];
            }); };
            hooked = true;
            Glass.log("QQ布局守卫:分发点钩子已挂上");
        } catch (Throwable t) {
            hookFailAt = android.os.SystemClock.uptimeMillis();
            Glass.warnOnce("qq-layout-guard", "QQ布局守卫挂钩失败: " + t);
        }
    }
}
