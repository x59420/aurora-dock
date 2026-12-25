package com.hoverbar.app.apps.douyin;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.ViewTreeObserver;

import com.hoverbar.app.DockPrefs;
import com.hoverbar.app.Glass;
import com.hoverbar.app.Hooks;
import com.hoverbar.app.Reload;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.lang.ref.WeakReference;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * 抖音右侧竖条（干净重写版）。
 *
 * <p>旧版靠全树扫描 + 几何猜列 + 抓位图重绘，已随旧控制器删除。本版只认
 * 抖音 41.7.0 官方包里未混淆的类名：
 * <ul>
 *   <li>竖条根：{@code feed.ui.FeedRightScaleView}；</li>
 *   <li>四颗控件容器：{@code flux.register.right.Feed{Digg,Comment,Collect,Share}
 *       ComponentRegister} 返回容器的那个方法（方法名混淆，按
 *       “返回 ViewGroup + 一个参数”签名认，不写死混淆名/数字 id）；</li>
 *   <li>兜底：{@code feed.quick.uimodule.function.Feed{Digg,Comment,Collect,Share}Module}
 *       的 onCreateView/onViewCreated 给出的原生控件 View。</li>
 * </ul>
 *
 * <p>玻璃只作为竖条根的背景画在原生控件后面：图标、计数、点赞动画、点击、
 * 长按、显隐全是原生自己的，不抓图、不重绘、不吃触摸。四颗（点赞/评论/
 * 收藏/分享）没齐、任一颗隐藏或尺寸为空时整条不画，原生完整露出；
 * 头像和唱片不在四颗里，天然不进玻璃。
 */
public final class DouyinSideRail {

    private static final String ROOT_CLASS =
            "com.ss.android.ugc.aweme.feed.ui.FeedRightScaleView";
    private static final String REGISTER_PREFIX =
            "com.ss.android.ugc.aweme.flux.register.right.Feed";
    private static final String MODULE_PREFIX =
            "com.ss.android.ugc.aweme.feed.quick.uimodule.function.Feed";

    private enum Role { DIGG, COMMENT, COLLECT, SHARE }

    private static final String[] REGISTER_NAMES = {
            "DiggComponentRegister", "CommentComponentRegister",
            "CollectComponentRegister", "ShareComponentRegister"
    };
    private static final String[] MODULE_NAMES = {
            "DiggModule", "CommentModule", "CollectModule", "ShareModule"
    };

    private static volatile boolean installed;
    private static final Map<View, Holder> HOLDERS =
            Collections.synchronizedMap(new WeakHashMap<View, Holder>());
    /** 容器先到、竖条根还没挂上时的暂存（按角色，只留最新一颗）。 */
    private static final class Pending {
        final WeakReference<View> view;
        final boolean authoritative;
        Pending(View view, boolean authoritative) {
            this.view = new WeakReference<>(view);
            this.authoritative = authoritative;
        }
    }
    private static final Map<Role, Pending> PENDING =
            Collections.synchronizedMap(new EnumMap<Role, Pending>(Role.class));
    /** 全部登记过的根（含已摘下待回收的），热重载拆除时一个不漏。 */
    private static final java.util.Set<Holder> ALL_HOLDERS =
            Collections.newSetFromMap(new WeakHashMap<Holder, Boolean>());
    private static final java.util.Set<View> PENDING_LISTENERS =
            Collections.newSetFromMap(new WeakHashMap<View, Boolean>());
    private static final java.util.Set<View> ITEM_LISTENERS =
            Collections.newSetFromMap(new WeakHashMap<View, Boolean>());

    private DouyinSideRail() {}

    private static final class Holder {
        ViewGroup root;
        final EnumMap<Role, View> items = new EnumMap<>(Role.class);
        Drawable originalBackground;
        RailDrawable drawable;
        boolean applied;
        String lastSignature = "";
        ViewTreeObserver.OnPreDrawListener preDraw;
        View.OnAttachStateChangeListener attachListener;
        View.OnLayoutChangeListener layoutListener;
    }

    public static synchronized void install(String pkg, ClassLoader cl) {
        if (!DouyinSpec.PKG.equals(pkg) || installed) return;
        installed = true;
        Reload.register(DouyinSideRail::teardownAll);

        int hooks = 0;
        hooks += hookRootConstructors(cl);
        Role[] roles = Role.values();
        for (int i = 0; i < roles.length; i++) {
            hooks += hookRegister(cl, roles[i], REGISTER_PREFIX + REGISTER_NAMES[i]);
            hooks += hookModule(cl, roles[i], MODULE_PREFIX + MODULE_NAMES[i]);
        }
        if (hooks == 0) {
            Glass.warn("抖音:竖条钩子一条没挂上，竖条不生效");
        } else {
            Glass.log("抖音:竖条精确钩子 挂上 " + hooks + " 条（FeedRightScaleView + 四颗控件）");
        }
    }

    /** 热重载后当前页竖条重新对齐（已登记的根还在表里时）。 */
    public static void attach() {
        synchronized (HOLDERS) {
            for (Holder h : HOLDERS.values()) {
                if (h != null) refresh(h, true);
            }
        }
    }

    // ------------------------------------------------------------------ hooks

    private static int hookRootConstructors(ClassLoader cl) {
        Class<?> root = Hooks.clsOrNull(ROOT_CLASS, cl);
        if (root == null) {
            Glass.warnOnce("douyin-rail-root", "抖音:竖条根类找不到 " + ROOT_CLASS);
            return 0;
        }
        int n = 0;
        for (Constructor<?> ctor : root.getDeclaredConstructors()) {
            try {
                ctor.setAccessible(true);
                Hooks.hook(ctor).intercept(chain -> {
                    Object r = chain.proceed(chain.getArgs().toArray());
                    try {
                        Object self = chain.getThisObject();
                        if (self instanceof ViewGroup) registerRoot((ViewGroup) self);
                    } catch (Throwable ignored) {}
                    return r;
                });
                n++;
            } catch (Throwable ignored) {}
        }
        return n;
    }

    /**
     * 注册类定位容器的方法名是混淆的，但签名稳定：返回 ViewGroup、一个参数。
     * 同签名还有一个返回 null 的空实现，捕获时只认非空结果。
     */
    private static int hookRegister(ClassLoader cl, final Role role, String className) {
        Class<?> cls = Hooks.clsOrNull(className, cl);
        if (cls == null) {
            Glass.warnOnce("douyin-rail-reg-" + role, "抖音:竖条注册类找不到 " + className);
            return 0;
        }
        int n = 0;
        for (Method m : cls.getDeclaredMethods()) {
            if (m.getReturnType() != ViewGroup.class
                    || m.getParameterTypes().length != 1) continue;
            try {
                m.setAccessible(true);
                Hooks.hook(m).intercept(chain -> {
                    Object r = chain.proceed(chain.getArgs().toArray());
                    try {
                        if (r instanceof View) captureItem(role, (View) r, true);
                    } catch (Throwable ignored) {}
                    return r;
                });
                n++;
            } catch (Throwable ignored) {}
        }
        return n;
    }

    /** 模块兜底：onCreateView 返回的 / onViewCreated 收到的就是原生控件本体。 */
    private static int hookModule(ClassLoader cl, final Role role, String className) {
        Class<?> cls = Hooks.clsOrNull(className, cl);
        if (cls == null) return 0;
        int n = 0;
        for (Method m : cls.getDeclaredMethods()) {
            boolean create = "onCreateView".equals(m.getName())
                    && View.class.isAssignableFrom(m.getReturnType())
                    && m.getParameterTypes().length == 2;
            boolean created = "onViewCreated".equals(m.getName())
                    && m.getParameterTypes().length == 1
                    && View.class.isAssignableFrom(m.getParameterTypes()[0]);
            if (!create && !created) continue;
            try {
                m.setAccessible(true);
                Hooks.hook(m).intercept(chain -> {
                    Object r = chain.proceed(chain.getArgs().toArray());
                    try {
                        Object view = create ? r
                                : (chain.getArgs().isEmpty() ? null : chain.getArgs().get(0));
                        if (view instanceof View) captureItem(role, (View) view, false);
                    } catch (Throwable ignored) {}
                    return r;
                });
                n++;
            } catch (Throwable ignored) {}
        }
        return n;
    }

    // ------------------------------------------------------------------ 登记

    private static Holder registerRoot(ViewGroup root) {
        Holder existing = HOLDERS.get(root);
        if (existing != null) return existing;
        Holder h = new Holder();
        h.root = root;
        h.drawable = new RailDrawable(h);
        h.layoutListener = (v, l, t, r, b, ol, ot, or, ob) -> refresh(h, false);
        h.attachListener = new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View v) {
                HOLDERS.put(h.root, h);
                attachPreDraw(h);
                refresh(h, true);
            }
            @Override public void onViewDetachedFromWindow(View v) {
                detachPreDraw(h);
                // 摘下就出登记表（回收的 feed 根不攒着）；监听还在，
                // 重新挂上时自己登记回来，四颗控件的认领不丢。
                if (HOLDERS.get(h.root) == h) HOLDERS.remove(h.root);
            }
        };
        root.addOnLayoutChangeListener(h.layoutListener);
        root.addOnAttachStateChangeListener(h.attachListener);
        HOLDERS.put(root, h);
        ALL_HOLDERS.add(h);
        // 容器比根先到时暂存在 PENDING，根一登记就认领属于自己的那几颗。
        synchronized (PENDING) {
            for (Map.Entry<Role, Pending> e : PENDING.entrySet()) {
                Pending pending = e.getValue();
                View item = pending == null ? null : pending.view.get();
                if (item != null && isDescendantOf(item, root)) {
                    putItem(h, e.getKey(), item, pending.authoritative);
                }
            }
        }
        if (root.isAttachedToWindow()) attachPreDraw(h);
        refresh(h, true);
        return h;
    }

    private static void captureItem(Role role, View item, boolean authoritative) {
        ViewGroup root = findRoot(item);
        if (root == null) {
            // 还没挂进竖条根：先暂存，并等它挂上窗口时再认领。
            PENDING.put(role, new Pending(item, authoritative));
            if (PENDING_LISTENERS.add(item)) {
                item.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                    @Override public void onViewAttachedToWindow(View v) {
                        v.removeOnAttachStateChangeListener(this);
                        PENDING_LISTENERS.remove(v);
                        ViewGroup r = findRoot(v);
                        if (r != null) putItem(registerRoot(r), role, v, authoritative);
                    }
                    @Override public void onViewDetachedFromWindow(View v) {}
                });
            }
            return;
        }
        putItem(registerRoot(root), role, item, authoritative);
    }

    private static void putItem(Holder h, Role role, View item, boolean authoritative) {
        View old = h.items.get(role);
        // 注册类给的容器是权威的；模块兜底不许覆盖已认到的容器。
        if (old != null && old != item && !authoritative) return;
        if (old != item) {
            h.items.put(role, item);
            if (ITEM_LISTENERS.add(item)) {
                item.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) ->
                        refresh(h, false));
            }
        }
        refresh(h, true);
    }

    private static ViewGroup findRoot(View item) {
        View cur = item;
        while (cur != null) {
            if (ROOT_CLASS.equals(cur.getClass().getName())
                    && cur instanceof ViewGroup) {
                return (ViewGroup) cur;
            }
            ViewParent parent = cur.getParent();
            cur = parent instanceof View ? (View) parent : null;
        }
        return null;
    }

    private static boolean isDescendantOf(View item, ViewGroup root) {
        View cur = item;
        while (cur != null) {
            if (cur == root) return true;
            ViewParent parent = cur.getParent();
            cur = parent instanceof View ? (View) parent : null;
        }
        return false;
    }

    // ------------------------------------------------------------------ 绘制

    private static void attachPreDraw(Holder h) {
        if (h.preDraw != null) return;
        h.preDraw = () -> {
            // 只看已认到的四颗控件状态（不扫描）：状态变了才重画。
            String sig = signature(h);
            if (!sig.equals(h.lastSignature)) {
                h.lastSignature = sig;
                ensureBackground(h);
                h.root.invalidate();
            }
            return true;
        };
        try {
            h.root.getViewTreeObserver().addOnPreDrawListener(h.preDraw);
        } catch (Throwable ignored) {}
    }

    private static void detachPreDraw(Holder h) {
        if (h.preDraw == null) return;
        try {
            ViewTreeObserver observer = h.root.getViewTreeObserver();
            if (observer.isAlive()) observer.removeOnPreDrawListener(h.preDraw);
        } catch (Throwable ignored) {}
        h.preDraw = null;
    }

    private static void refresh(Holder h, boolean force) {
        try {
            ensureBackground(h);
            String sig = signature(h);
            if (force || !sig.equals(h.lastSignature)) {
                h.lastSignature = sig;
                h.root.invalidate();
            }
        } catch (Throwable ignored) {}
    }

    /** 把玻璃 drawable 装成竖条根背景；宿主改了背景就重新包住它，不吞原生底。 */
    private static void ensureBackground(Holder h) {
        Context ctx = h.root.getContext();
        if (ctx == null || !DockPrefs.enabled(ctx)
                || !DockPrefs.hostEnabled(ctx, DouyinSpec.PKG)) {
            if (h.applied && h.root.getBackground() == h.drawable) {
                h.root.setBackground(h.originalBackground);
                h.applied = false;
            }
            return;
        }
        Drawable current = h.root.getBackground();
        if (current != h.drawable) {
            h.originalBackground = current;
            h.drawable.setOriginal(current);
            h.root.setBackground(h.drawable);
            h.applied = true;
        }
    }

    private static String signature(Holder h) {
        StringBuilder sb = new StringBuilder();
        sb.append(h.root.getVisibility()).append('/')
                .append(Math.round(h.root.getAlpha() * 20f)).append('/')
                .append(h.root.getWidth()).append('x').append(h.root.getHeight());
        for (Role role : Role.values()) {
            View item = h.items.get(role);
            sb.append('|').append(role.ordinal()).append(':');
            if (item == null) {
                sb.append('-');
                continue;
            }
            Rect r = rectInRoot(h.root, item);
            sb.append(item.getVisibility()).append(',')
                    .append(Math.round(item.getAlpha() * 20f)).append(',')
                    .append(r == null ? "null" : r.toShortString());
        }
        return sb.toString();
    }

    /** 控件在竖条根坐标系里的矩形（沿父链累加，不受根缩放影响）。 */
    private static Rect rectInRoot(ViewGroup root, View item) {
        if (item == null || item == root) return null;
        int left = 0;
        int top = 0;
        View cur = item;
        while (cur != null && cur != root) {
            left += cur.getLeft();
            top += cur.getTop();
            ViewParent parent = cur.getParent();
            if (!(parent instanceof View)) return null;
            View parentView = (View) parent;
            if (parentView != root) {
                left -= parentView.getScrollX();
                top -= parentView.getScrollY();
            }
            cur = parentView;
        }
        if (cur != root) return null;
        return new Rect(left, top, left + item.getWidth(), top + item.getHeight());
    }

    /**
     * 四颗齐、都可见、尺寸非空才给出玻璃矩形；缺一颗返回 null（原生完整露出）。
     * 宽按旧竖条口径：至少 50dp、左右至少留 7dp；高为四颗并集上下各留同量边距。
     */
    private static RectF railRect(Holder h) {
        if (h.root.getVisibility() != View.VISIBLE || h.root.getAlpha() < 0.05f
                || h.root.getWidth() <= 0 || h.root.getHeight() <= 0) {
            return null;
        }
        Rect union = null;
        for (Role role : Role.values()) {
            View item = h.items.get(role);
            if (item == null || !item.isAttachedToWindow() || !item.isShown()
                    || item.getAlpha() < 0.05f
                    || item.getWidth() <= 0 || item.getHeight() <= 0) {
                return null;
            }
            Rect r = rectInRoot(h.root, item);
            if (r == null || r.width() <= 0 || r.height() <= 0) return null;
            if (union == null) union = new Rect(r);
            else union.union(r);
        }
        if (union == null) return null;
        float d = h.root.getResources().getDisplayMetrics().density;
        float minPad = 7f * d;
        float width = Math.max(50f * d, union.width() + minPad * 2f);
        float pad = (width - union.width()) / 2f;
        float cx = union.centerX();
        float left = Math.max(0f, Math.min(cx - width / 2f, h.root.getWidth() - width));
        float top = Math.max(0f, union.top - pad);
        float bottom = Math.min(h.root.getHeight(), union.bottom + pad);
        if (bottom - top < width) return null;
        return new RectF(left, top, left + width, bottom);
    }

    /** 玻璃胶囊：只画底，不画图标计数（原生控件在它上面自己画）。 */
    private static final class RailDrawable extends Drawable {
        private final Holder holder;
        private final Paint glass = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);
        private Drawable original;
        private int alpha = 255;
        private ColorFilter colorFilter;

        RailDrawable(Holder holder) {
            this.holder = holder;
            glass.setStyle(Paint.Style.FILL);
            edge.setStyle(Paint.Style.STROKE);
        }

        void setOriginal(Drawable original) {
            this.original = original;
            if (original != null) {
                original.setCallback(getCallback());
                original.setBounds(getBounds());
            }
        }

        @Override public void draw(Canvas canvas) {
            if (original != null) {
                original.setCallback(getCallback());
                original.setBounds(getBounds());
                original.setAlpha(alpha);
                original.setColorFilter(colorFilter);
                original.draw(canvas);
            }
            RectF rect = railRect(holder);
            if (rect == null) return;
            float d = holder.root.getResources().getDisplayMetrics().density;
            boolean dark = (holder.root.getResources().getConfiguration().uiMode
                    & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
            float radius = rect.width() / 2f;
            int glassAlpha = Math.round((dark ? 0x99 : 0x99) * alpha / 255f);
            glass.setColor((glassAlpha << 24) | (dark ? 0x2A2A2E : 0xFFFFFF));
            canvas.drawRoundRect(rect, radius, radius, glass);
            int edgeAlpha = Math.round((dark ? 0x40 : 0x30) * alpha / 255f);
            edge.setColor((edgeAlpha << 24) | (dark ? 0xFFFFFF : 0x000000));
            edge.setStrokeWidth(d);
            RectF inset = new RectF(rect.left + d / 2f, rect.top + d / 2f,
                    rect.right - d / 2f, rect.bottom - d / 2f);
            canvas.drawRoundRect(inset, radius, radius, edge);
        }

        @Override public void setAlpha(int alpha) {
            this.alpha = alpha;
            invalidateSelf();
        }

        @Override public void setColorFilter(ColorFilter colorFilter) {
            this.colorFilter = colorFilter;
            invalidateSelf();
        }

        @Override public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }

        @Override public boolean getPadding(Rect padding) {
            return original != null && original.getPadding(padding);
        }

        @Override public boolean isStateful() {
            return original != null && original.isStateful();
        }

        @Override protected boolean onStateChange(int[] state) {
            return original != null && original.setState(state);
        }

        @Override protected void onBoundsChange(Rect bounds) {
            if (original != null) original.setBounds(bounds);
        }
    }

    private static void teardownAll() {
        synchronized (ALL_HOLDERS) {
            for (Holder h : ALL_HOLDERS) {
                if (h == null) continue;
                try {
                    detachPreDraw(h);
                    if (h.layoutListener != null) {
                        h.root.removeOnLayoutChangeListener(h.layoutListener);
                    }
                    if (h.attachListener != null) {
                        h.root.removeOnAttachStateChangeListener(h.attachListener);
                    }
                    if (h.applied && h.root.getBackground() == h.drawable) {
                        h.root.setBackground(h.originalBackground);
                    }
                    h.root.invalidate();
                } catch (Throwable ignored) {}
            }
            HOLDERS.clear();
            ALL_HOLDERS.clear();
        }
        PENDING.clear();
        PENDING_LISTENERS.clear();
        ITEM_LISTENERS.clear();
    }
}
