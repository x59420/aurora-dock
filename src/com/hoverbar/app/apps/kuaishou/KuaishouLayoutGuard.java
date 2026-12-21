package com.hoverbar.app.apps.kuaishou;
import com.hoverbar.app.Hooks;
import io.github.libxposed.api.XposedInterface;
// 平台层拆分回归分类（2026-12-17 用户定）：LayoutGuard 的Kuaishou自家一份，只服务本家；liquid 纯显示件不动。

import com.hoverbar.app.Glass;

import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.WeakHashMap;


/**
 * 通用布局守卫登记表（平台机制，无包名分支）。
 *
 * 背景：通用让位/铺底/底栏占位回收以前靠 200ms tick 里 reapply 补写——宿主把
 * paddingBottom / bottomMargin / height 写回去之后，到下一轮 tick 之前的那几帧
 * 底色/占位就回来了，用户看到的就是「底色一会儿有一会儿没」。这里改成在框架
 * 分发点上改回，宿主写多少次都进不了 measure/layout：
 *
 *   ① setter 分发点（最强，赋值前改参数）：View.setPadding / setPaddingRelative
 *      的 bottom 参数、setLayoutParams 传入的 LayoutParams 字段（bottomMargin /
 *      topMargin / height）、setTranslationY 的参数，在 beforeHook 里直接改成
 *      目标值，宿主的原值根本落不了地；
 *   ② requestLayout 分发点（补直接改字段这条路）：宿主直接写
 *      lp.bottomMargin = x 再 requestLayout（自己或任意祖先）时，measure 还没
 *      开始，先把登记字段改回目标值。祖先索引让「只在父/根上 requestLayout」
 *      也覆盖得到；
 *   ③ preDraw 兜底网（ensureGuard 每帧调 enforceAll）：宿主直接改字段且只在
 *      祖先链之外的节点上 requestLayout、或登记时 view 还没进树导致祖先索引
 *      缺失时，绘制前改回并 requestLayout——这一帧 bounds 可能已按错值量过，
 *      但值当场纠正、下一帧布局即正确，不等 200ms 轮询。①②是主路，③只是网。
 *
 * 语义与既有轮询严格对齐，不比轮询更严：
 *   - 登记只发生在平台通用写入点（让位/铺底/归零/负边距/补高），目标值就是
 *     那些写入点本来要写的值，几何口径一个像素不变；
 *   - 还原路径（restore* / detach / retarget / 视频区保留原生 / 领券冻结 /
 *     顶部锚点校验还原）先注销再写原值，守卫不和还原打架；
 *   - Dock 收起（hide）期间整表挂起：二级页/聊天页/弹层上宿主改 padding/
 *     margin（键盘、弹层）不受守卫阻挡，show 时先按 takeOverBand 的最新目标
 *     重新登记、再解除挂起并当场 enforce；
 *   - 点格子临时还原底栏高度（unzeroForTap）期间单条挂起，rezero 时解除；
 *   - 视频区保留原生期间底栏高度守卫单条挂起（与轮询停跑 takeOverBand 同
 *     语义），出视频格恢复。
 *
 * 性能：钩子在第一次登记时才懒挂（没走过通用让位的宿主零开销）；挂上之后
 * 未登记 View 的快路只有一次 volatile 计数检查 + 一次 WeakHashMap 查找，
 * requestLayout 再多一次祖先索引查找。登记表规模与既有 marginSaved/padSaved/
 * growSaved 同量级（个位数到几十）。防递归：enforce 内部的 setPadding /
 * setTranslationY / requestLayout 走 ThreadLocal 标记跳过钩子逻辑。
 *
 * 原值记账：每字段记 orig（首次登记为准，后续只更新 target）与 target，
 * 还原仍由控制器既有 saved 表负责写回，守卫只负责「目标值不被宿主写掉」。
 */
public final class KuaishouLayoutGuard {

    public static final int PADDING_BOTTOM = 1;
    public static final int BOTTOM_MARGIN = 1 << 1;
    public static final int TOP_MARGIN = 1 << 2;
    public static final int HEIGHT = 1 << 3;
    public static final int TRANSLATION_Y = 1 << 4;

    private static final class Entry {
        int fields;
        int origPaddingBottom;
        int targetPaddingBottom;
        int origBottomMargin;
        int targetBottomMargin;
        int origTopMargin;
        int targetTopMargin;
        int origHeight;
        int targetHeight;
        float origTranslationY;
        float targetTranslationY;
        /** 单条挂起（点格临时还原 / 视频区保留原生）。 */
        boolean suspended;
        /** 祖先索引记账：上次登记索引时的父节点 + 祖先弱引用链（注销时清理）。 */
        View lastParent;
        final List<WeakReference<View>> ancestors = new ArrayList<>();
    }

    private static final WeakHashMap<View, Entry> ENTRIES = new WeakHashMap<>();
    /** 祖先 -> 登记在其子树里的 view（弱引用，view 离树被回收后自动失效）。 */
    private static final WeakHashMap<View, ArrayList<WeakReference<View>>> BY_ANCESTOR =
            new WeakHashMap<>();
    /** 登记条目数快照：钩子快路先看它，0 就直接返回。 */
    private static volatile int activeCount;
    private static volatile boolean installed;
    /** Dock 收起期间整表挂起。 */
    private static volatile boolean allSuspended;
    /** enforce 内部写回的防递归标记（钩子在同一线程重入时跳过）。 */
    private static final ThreadLocal<Boolean> IN_GUARD = new ThreadLocal<>();

    private KuaishouLayoutGuard() {
    }

    // ------------------------------------------------------------ 登记

    public static void ownPaddingBottom(View v, int orig, int target) {
        Entry e = entryFor(v);
        if (e == null) return;
        synchronized (ENTRIES) {
            if ((e.fields & PADDING_BOTTOM) == 0) e.origPaddingBottom = orig;
            e.fields |= PADDING_BOTTOM;
            e.targetPaddingBottom = target;
        }
        afterRegister(v);
    }

    public static void ownBottomMargin(View v, int orig, int target) {
        Entry e = entryFor(v);
        if (e == null) return;
        synchronized (ENTRIES) {
            if ((e.fields & BOTTOM_MARGIN) == 0) e.origBottomMargin = orig;
            e.fields |= BOTTOM_MARGIN;
            e.targetBottomMargin = target;
        }
        afterRegister(v);
    }

    public static void ownTopMargin(View v, int orig, int target) {
        Entry e = entryFor(v);
        if (e == null) return;
        synchronized (ENTRIES) {
            if ((e.fields & TOP_MARGIN) == 0) e.origTopMargin = orig;
            e.fields |= TOP_MARGIN;
            e.targetTopMargin = target;
        }
        afterRegister(v);
    }

    public static void ownHeight(View v, int orig, int target) {
        Entry e = entryFor(v);
        if (e == null) return;
        synchronized (ENTRIES) {
            if ((e.fields & HEIGHT) == 0) e.origHeight = orig;
            e.fields |= HEIGHT;
            e.targetHeight = target;
        }
        afterRegister(v);
    }

    public static void ownTranslationY(View v, float orig, float target) {
        Entry e = entryFor(v);
        if (e == null) return;
        synchronized (ENTRIES) {
            if ((e.fields & TRANSLATION_Y) == 0) e.origTranslationY = orig;
            e.fields |= TRANSLATION_Y;
            e.targetTranslationY = target;
        }
        afterRegister(v);
    }

    private static Entry entryFor(View v) {
        if (v == null) return null;
        ensureInstalled();
        synchronized (ENTRIES) {
            Entry e = ENTRIES.get(v);
            if (e == null) {
                e = new Entry();
                ENTRIES.put(v, e);
                activeCount = ENTRIES.size();
            }
            return e;
        }
    }

    private static void afterRegister(View v) {
        // 登记时 view 通常已在树上：把祖先索引补齐，之后任意祖先
        // requestLayout 都能在 measure 前把字段改回。
        refreshAncestors(v);
    }

    // ------------------------------------------------------------ 注销 / 挂起

    /** 注销某 view 的指定字段（还原路径写原值之前调用）。 */
    public static void release(View v, int fieldMask) {
        if (v == null || fieldMask == 0) return;
        synchronized (ENTRIES) {
            Entry e = ENTRIES.get(v);
            if (e == null) return;
            e.fields &= ~fieldMask;
            if (e.fields == 0) {
                ENTRIES.remove(v);
                activeCount = ENTRIES.size();
                removeFromAncestors(v, e);
            }
        }
    }

    /**
     * 注销并把登记字段写回首次登记的原值（评论区打开恢复原生用）：
     * 只 release 不写回的话，延伸改过的 height/margin/padding 还留着，
     * 宿主评论滑动的缩放计算仍被带偏。原值以首次登记为准。
     *
     * @return 是否有登记并已还原。
     */
    public static boolean restoreOrig(View v) {
        if (v == null) return false;
        Entry e;
        synchronized (ENTRIES) {
            e = ENTRIES.remove(v);
            if (e != null) {
                activeCount = ENTRIES.size();
                removeFromAncestors(v, e);
            }
        }
        if (e == null || e.fields == 0) return false;
        try {
            ViewGroup.LayoutParams lp = v.getLayoutParams();
            if (lp != null) {
                boolean dirty = false;
                if ((e.fields & HEIGHT) != 0 && lp.height != e.origHeight) {
                    lp.height = e.origHeight;
                    dirty = true;
                }
                if (lp instanceof ViewGroup.MarginLayoutParams) {
                    ViewGroup.MarginLayoutParams mlp =
                            (ViewGroup.MarginLayoutParams) lp;
                    if ((e.fields & BOTTOM_MARGIN) != 0
                            && mlp.bottomMargin != e.origBottomMargin) {
                        mlp.bottomMargin = e.origBottomMargin;
                        dirty = true;
                    }
                    if ((e.fields & TOP_MARGIN) != 0
                            && mlp.topMargin != e.origTopMargin) {
                        mlp.topMargin = e.origTopMargin;
                        dirty = true;
                    }
                }
                if (dirty) v.setLayoutParams(lp);
            }
            if ((e.fields & PADDING_BOTTOM) != 0
                    && v.getPaddingBottom() != e.origPaddingBottom) {
                v.setPadding(v.getPaddingLeft(), v.getPaddingTop(),
                        v.getPaddingRight(), e.origPaddingBottom);
            }
            if ((e.fields & TRANSLATION_Y) != 0
                    && v.getTranslationY() != e.origTranslationY) {
                v.setTranslationY(e.origTranslationY);
            }
        } catch (Throwable ignored) {
        }
        return true;
    }

    /** 宿主最后想写的高度（动画终值）；没登记 HEIGHT 时返回 fallback。 */
    public static int origHeight(View v, int fallback) {
        if (v == null) return fallback;
        synchronized (ENTRIES) {
            Entry e = ENTRIES.get(v);
            return e != null && (e.fields & HEIGHT) != 0 ? e.origHeight : fallback;
        }
    }

    /** 宿主最后想写的下边距；没登记 BOTTOM_MARGIN 时返回 fallback。 */
    public static int origBottomMargin(View v, int fallback) {
        if (v == null) return fallback;
        synchronized (ENTRIES) {
            Entry e = ENTRIES.get(v);
            return e != null && (e.fields & BOTTOM_MARGIN) != 0
                    ? e.origBottomMargin : fallback;
        }
    }

    /** 注销某 view 的全部字段。 */
    public static void releaseAll(View v) {
        if (v == null) return;
        synchronized (ENTRIES) {
            Entry e = ENTRIES.remove(v);
            if (e != null) {
                activeCount = ENTRIES.size();
                removeFromAncestors(v, e);
            }
        }
    }

    /** 整表注销（detach 兜底：还原路径漏掉的登记不许留到下一任 holder）。 */
    public static void releaseAll() {
        synchronized (ENTRIES) {
            ENTRIES.clear();
            BY_ANCESTOR.clear();
            activeCount = 0;
        }
        allSuspended = false;
    }

    /** 单条挂起：钩子跳过该 view（值由调用方临时接管）。 */
    public static void suspend(View v) {
        if (v == null) return;
        synchronized (ENTRIES) {
            Entry e = ENTRIES.get(v);
            if (e != null) e.suspended = true;
        }
    }

    /** 解除单条挂起并当场 enforce 一次（目标值立刻回到位）。 */
    public static void resume(View v) {
        if (v == null) return;
        Entry e;
        synchronized (ENTRIES) {
            e = ENTRIES.get(v);
            if (e != null) e.suspended = false;
        }
        if (e != null && enforceEntry(v, e, null)) requestLayoutQuiet(v);
    }

    /** 整表挂起（Dock 收起：二级页/弹层/键盘期间宿主改布局不受阻挡）。 */
    public static void suspendAll() {
        allSuspended = true;
    }

    /** 解除整表挂起并当场 enforce 全部（show 时 takeOverBand 登记完最新目标后调）。 */
    public static void resumeAll() {
        allSuspended = false;
        enforceAll();
    }

    /** 复位整表挂起标记（install/detach 时防上一任 holder 的挂起残留）。 */
    public static void resetSuspend() {
        allSuspended = false;
    }

    // ------------------------------------------------------------ enforce

    /**
     * preDraw 兜底网：把全部登记字段核一遍，漂移的改回并 requestLayout。
     * 主路是分发点钩子；这里只接「直接改字段 + 祖先链外 requestLayout」和
     * 「登记时不在树上、祖先索引缺失」两类漏网。条目个位数到几十，每帧
     * 几次字段读，不遍历宿主树。
     */
    public static void enforceAll() {
        if (activeCount == 0 || allSuspended) return;
        List<View> views;
        synchronized (ENTRIES) {
            views = new ArrayList<>(ENTRIES.keySet());
        }
        for (int i = 0, n = views.size(); i < n; i++) {
            View v = views.get(i);
            if (v == null) continue;
            Entry e;
            synchronized (ENTRIES) {
                e = ENTRIES.get(v);
            }
            if (e == null || e.suspended) continue;
            // view 换过父节点（宿主重排/换页复用）：祖先索引跟上。
            ViewParent p = v.getParent();
            View parent = p instanceof View ? (View) p : null;
            if (parent != e.lastParent) refreshAncestors(v);
            if (enforceEntry(v, e, null)) requestLayoutQuiet(v);
        }
    }

    /**
     * 把登记字段改回目标值。incoming 非空时改的是即将赋给 view 的
     * LayoutParams（setLayoutParams 分发点），否则改 view 当前的。
     *
     * @return 是否真的改了值（调用方据此决定要不要补 requestLayout；
     *         requestLayout 钩子内不需要——被钩的那次调用本身会继续）。
     */
    private static boolean enforceEntry(View v, Entry e, ViewGroup.LayoutParams incoming) {
        if (v == null || e == null || e.suspended || allSuspended) return false;
        boolean changed = false;
        try {
            ViewGroup.LayoutParams lp = incoming != null ? incoming : v.getLayoutParams();
            if (lp != null) {
                if ((e.fields & HEIGHT) != 0 && lp.height != e.targetHeight) {
                    lp.height = e.targetHeight;
                    changed = true;
                }
                if (lp instanceof ViewGroup.MarginLayoutParams) {
                    ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) lp;
                    if ((e.fields & BOTTOM_MARGIN) != 0
                            && mlp.bottomMargin != e.targetBottomMargin) {
                        mlp.bottomMargin = e.targetBottomMargin;
                        changed = true;
                    }
                    if ((e.fields & TOP_MARGIN) != 0 && mlp.topMargin != e.targetTopMargin) {
                        mlp.topMargin = e.targetTopMargin;
                        changed = true;
                    }
                }
            }
            if ((e.fields & PADDING_BOTTOM) != 0
                    && v.getPaddingBottom() != e.targetPaddingBottom) {
                IN_GUARD.set(Boolean.TRUE);
                try {
                    v.setPadding(v.getPaddingLeft(), v.getPaddingTop(),
                            v.getPaddingRight(), e.targetPaddingBottom);
                } finally {
                    IN_GUARD.remove();
                }
                changed = true;
            }
            if ((e.fields & TRANSLATION_Y) != 0
                    && v.getTranslationY() != e.targetTranslationY) {
                IN_GUARD.set(Boolean.TRUE);
                try {
                    v.setTranslationY(e.targetTranslationY);
                } finally {
                    IN_GUARD.remove();
                }
                changed = true;
            }
        } catch (Throwable ignored) {
        }
        return changed;
    }

    private static void requestLayoutQuiet(View v) {
        try {
            IN_GUARD.set(Boolean.TRUE);
            try {
                v.requestLayout();
            } finally {
                IN_GUARD.remove();
            }
        } catch (Throwable ignored) {
        }
    }

    // ------------------------------------------------------------ 祖先索引

    private static void refreshAncestors(View v) {
        if (v == null) return;
        synchronized (ENTRIES) {
            Entry e = ENTRIES.get(v);
            if (e == null) return;
            removeFromAncestors(v, e);
            ViewParent p = v.getParent();
            e.lastParent = p instanceof View ? (View) p : null;
            int depth = 0;
            while (p instanceof View && depth++ < 32) {
                View ancestor = (View) p;
                e.ancestors.add(new WeakReference<>(ancestor));
                ArrayList<WeakReference<View>> list = BY_ANCESTOR.get(ancestor);
                if (list == null) {
                    list = new ArrayList<>();
                    BY_ANCESTOR.put(ancestor, list);
                }
                boolean present = false;
                for (int i = 0; i < list.size(); i++) {
                    if (list.get(i).get() == v) {
                        present = true;
                        break;
                    }
                }
                if (!present) list.add(new WeakReference<>(v));
                p = ancestor.getParent();
            }
        }
    }

    /** 调用方须持有 ENTRIES 锁。 */
    private static void removeFromAncestors(View v, Entry e) {
        for (int i = 0; i < e.ancestors.size(); i++) {
            View ancestor = e.ancestors.get(i).get();
            if (ancestor == null) continue;
            ArrayList<WeakReference<View>> list = BY_ANCESTOR.get(ancestor);
            if (list == null) continue;
            for (Iterator<WeakReference<View>> it = list.iterator(); it.hasNext(); ) {
                View ref = it.next().get();
                if (ref == null || ref == v) it.remove();
            }
            if (list.isEmpty()) BY_ANCESTOR.remove(ancestor);
        }
        e.ancestors.clear();
        e.lastParent = null;
    }

    // ------------------------------------------------------------ 分发点钩子

    private static void ensureInstalled() {
        if (installed) return;
        synchronized (KuaishouLayoutGuard.class) {
            if (installed) return;
            // 先置位再挂：挂载失败也不反复重试，登记表 + preDraw 网 +
            // 既有 tick reapply 仍在，行为退回旧轮询语义而不是崩。
            installed = true;
            try {
                // ① setter 分发点：赋值前改参数，宿主原值落不了地。
                XposedInterface.Hooker paddingHook = chain -> {
                    Object[] args = chain.getArgs().toArray();
                    Object[] res = new Object[1];
                    boolean[] skip = new boolean[1];
                    Before: {
                        
                        if (activeCount == 0 || allSuspended
                                || IN_GUARD.get() != null) break Before;
                        if (!(chain.getThisObject() instanceof View)
                                || args == null || args.length != 4
                                || !(args[3] instanceof Integer)) break Before;
                        Entry e = lookup((View) chain.getThisObject());
                        if (e == null || e.suspended
                                || (e.fields & PADDING_BOTTOM) == 0) break Before;
                        if ((Integer) args[3] != e.targetPaddingBottom) {
                            args[3] = e.targetPaddingBottom;
                        }
                        
                    }
                    if (!skip[0]) res[0] = chain.proceed(args);
                    return res[0];
                };
                for (java.lang.reflect.Method hb$343 : View.class.getDeclaredMethods()) { if (!hb$343.getName().equals("setPadding")) continue; Hooks.hook(hb$343).intercept(paddingHook); };
                for (java.lang.reflect.Method hb$344 : View.class.getDeclaredMethods()) { if (!hb$344.getName().equals("setPaddingRelative")) continue; Hooks.hook(hb$344).intercept(paddingHook); };
                for (java.lang.reflect.Method hb$345 : View.class.getDeclaredMethods()) { if (!hb$345.getName().equals("setLayoutParams")) continue; Hooks.hook(hb$345).intercept(chain -> {
                    Object[] args = chain.getArgs().toArray();
                    Object[] res = new Object[1];
                    boolean[] skip = new boolean[1];
                    Before: {
                        
                        if (activeCount == 0 || allSuspended
                                || IN_GUARD.get() != null) break Before;
                        if (!(chain.getThisObject() instanceof View)
                                || args == null || args.length != 1
                                || !(args[0] instanceof ViewGroup.LayoutParams)) break Before;
                        View v = (View) chain.getThisObject();
                        Entry e = lookup(v);
                        if (e == null) break Before;
                        // 只改传入 LP 的登记字段；padding/translationY 各有
                        // 自己的 setter 分发点，这里不重复碰。
                        enforceLpFields(e, (ViewGroup.LayoutParams) args[0]);
                        
                    }
                    if (!skip[0]) res[0] = chain.proceed(args);
                    return res[0];
                }); };
                for (java.lang.reflect.Method hb$346 : View.class.getDeclaredMethods()) { if (!hb$346.getName().equals("setTranslationY")) continue; Hooks.hook(hb$346).intercept(chain -> {
                    Object[] args = chain.getArgs().toArray();
                    Object[] res = new Object[1];
                    boolean[] skip = new boolean[1];
                    Before: {
                        
                        if (activeCount == 0 || allSuspended
                                || IN_GUARD.get() != null) break Before;
                        if (!(chain.getThisObject() instanceof View)
                                || args == null || args.length != 1
                                || !(args[0] instanceof Float)) break Before;
                        Entry e = lookup((View) chain.getThisObject());
                        if (e == null || e.suspended
                                || (e.fields & TRANSLATION_Y) == 0) break Before;
                        if ((Float) args[0] != e.targetTranslationY) {
                            args[0] = e.targetTranslationY;
                        }
                        
                    }
                    if (!skip[0]) res[0] = chain.proceed(args);
                    return res[0];
                }); };
                // ② requestLayout 分发点：宿主直接改 LP 字段后在自己或任意
                // 祖先上 requestLayout，measure 开始前先改回登记字段。
                // 注意 requestLayout 会沿父链向上传播，祖先钩子可能在同一次
                // 传播里命中多次——enforce 只写漂移值，重复命中是几次字段读。
                for (java.lang.reflect.Method hb$347 : View.class.getDeclaredMethods()) { if (!hb$347.getName().equals("requestLayout")) continue; Hooks.hook(hb$347).intercept(chain -> {
                    Object[] args = chain.getArgs().toArray();
                    Object[] res = new Object[1];
                    boolean[] skip = new boolean[1];
                    Before: {
                        
                        if (activeCount == 0 || allSuspended
                                || IN_GUARD.get() != null) break Before;
                        if (!(chain.getThisObject() instanceof View)) break Before;
                        View v = (View) chain.getThisObject();
                        Entry e = lookup(v);
                        if (e != null) enforceEntry(v, e, null);
                        List<View> descendants = null;
                        synchronized (ENTRIES) {
                            ArrayList<WeakReference<View>> list = BY_ANCESTOR.get(v);
                            if (list != null && !list.isEmpty()) {
                                descendants = new ArrayList<>(list.size());
                                for (Iterator<WeakReference<View>> it = list.iterator();
                                     it.hasNext(); ) {
                                    View ref = it.next().get();
                                    if (ref == null) it.remove();
                                    else if (ref != v) descendants.add(ref);
                                }
                            }
                        }
                        if (descendants == null) break Before;
                        for (int i = 0; i < descendants.size(); i++) {
                            View d = descendants.get(i);
                            Entry de = lookup(d);
                            if (de != null) enforceEntry(d, de, null);
                        }
                        
                    }
                    if (!skip[0]) res[0] = chain.proceed(args);
                    return res[0];
                }); };
                Glass.log("Dock:布局守卫分发点已挂上（padding/margin/height/translationY）");
            } catch (Throwable t) {
                Glass.warnOnce("layout-guard-hooks",
                        "Dock:布局守卫钩子没挂上，退回 preDraw+轮询纠正 " + t);
            }
        }
    }

    private static Entry lookup(View v) {
        synchronized (ENTRIES) {
            return ENTRIES.get(v);
        }
    }

    /** 只改 LP 里的登记字段（setLayoutParams 分发点用，不碰 padding）。 */
    private static void enforceLpFields(Entry e, ViewGroup.LayoutParams lp) {
        if (e == null || e.suspended || allSuspended || lp == null) return;
        try {
            // 同 enforceEntry：宿主想写的值记进 orig（动画终值），
            // 还原不写首次登记的半截原值；我们写的是 target 不记。
            if ((e.fields & HEIGHT) != 0) {
                if (lp.height > 0 && lp.height != e.targetHeight) {
                    e.origHeight = lp.height;
                }
                lp.height = e.targetHeight;
            }
            if (lp instanceof ViewGroup.MarginLayoutParams) {
                ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) lp;
                if ((e.fields & BOTTOM_MARGIN) != 0) {
                    if (mlp.bottomMargin != e.targetBottomMargin) {
                        e.origBottomMargin = mlp.bottomMargin;
                    }
                    mlp.bottomMargin = e.targetBottomMargin;
                }
                if ((e.fields & TOP_MARGIN) != 0) {
                    if (mlp.topMargin != e.targetTopMargin) {
                        e.origTopMargin = mlp.topMargin;
                    }
                    mlp.topMargin = e.targetTopMargin;
                }
            }
        } catch (Throwable ignored) {
        }
    }
}
