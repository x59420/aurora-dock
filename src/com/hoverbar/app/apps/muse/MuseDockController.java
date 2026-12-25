package com.hoverbar.app.apps.muse;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Rect;
import android.os.Build;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.FrameLayout;

import com.hoverbar.app.DockLayer;
import com.hoverbar.app.DockPrefs;
import com.hoverbar.app.FallbackDock;
import com.hoverbar.app.Glass;
import com.hoverbar.app.IsoDock;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

/**
 * Muse（com.facebook.aura）Dock 控制器 —— 钩子驱动，不遍历视图树。
 *
 * 底栏不是 View，是整屏 Compose 里画出来的：
 *   · 底栏单格 composable（X/1Fu->A05，testTag hatch-fixed-nav-bar）每格调一次；
 *     参数里有没混淆的 AuraTabRootNavKey（那一格的 key）和两个 Function0（点击 / 长按）。
 *   · 钩子拦到单格时：把 key/点击回调记下来；本层活着的期间**不调原方法**
 *     （原生底栏那几格就不画了，等于藏原生栏），由我们在窗口底部铺玻璃 Dock。
 *   · 点玻璃上的格子：直接调那一格记下来的点击回调，宿主自己切页。
 *
 * 选中态读底栏宿主 composable 的 key 参数（宿主真实选中格）同步。
 */
public final class MuseDockController {

    private MuseDockController() {}

    private static final Map<Activity, Holder> ALL = new java.util.WeakHashMap<Activity, Holder>();

    /** 这一格 tab 的顺序表（按首次 compose 顺序）：key 类名 -> 点击回调。 */
    private static final LinkedHashMap<String, Object> SLOTS = new LinkedHashMap<String, Object>();

    private static final class Holder {
        DockLayer layer;
        View shield;
        Activity act;
        boolean live = true;
        int selected = 0;
    }

    private static volatile Holder CURRENT;

    /**
     * 原生底栏单格要不要压掉：模块一装进 Muse 进程就为 true（首帧就藏原生栏，不等 Dock 挂完）；
     * 真挂不上（渲染器起不来）就置回 false，把原生底栏还给宿主。
     */
    private static volatile boolean SUPPRESS = true;

    static boolean suppressNative() { return SUPPRESS; }

    static void giveUp() { SUPPRESS = false; }

    static boolean live() {
        Holder h = CURRENT;
        return h != null && h.live && h.layer != null;
    }

    /** 钩子拦到一格底栏时喂进来：记 key/点击回调。 */
    static void noteItem(Object[] args) {
        try {
            if (args == null || args.length < 5) return;
            Object key = args[2];
            if (key == null) return;
            String cls = key.getClass().getName();
            synchronized (SLOTS) {
                if (!SLOTS.containsKey(cls) && SLOTS.size() >= 12) return;
                // 回调每轮 compose 都刷新：旧 lambda 捕获的导航状态会过期，
                // 只记第一次会点不动/点错页。LinkedHashMap 更新已有键不改顺序。
                SLOTS.put(cls, args[3]);   // 点击回调（A05 第 4 个参数 Function0）
            }
        } catch (Throwable ignored) {
        }
    }

    private static String[] orderKeys() {
        synchronized (SLOTS) { return SLOTS.keySet().toArray(new String[0]); }
    }

    private static void tapTab(Activity act, int index) {
        try {
            Object lambda;
            synchronized (SLOTS) {
                List<Object> vals = new ArrayList<Object>(SLOTS.values());
                if (index < 0 || index >= vals.size()) {
                    Glass.warnOnce("muse-tap-empty", "Muse:点格子没回调 index=" + index
                            + " 已记=" + vals.size());
                    return;
                }
                lambda = vals.get(index);
            }
            if (lambda == null) return;
            Method invoke = lambda.getClass().getMethod("invoke");
            invoke.setAccessible(true);
            invoke.invoke(lambda);
            Holder h = CURRENT;
            if (h != null) {
                h.selected = index;
                try {
                    h.layer.setTabs(MuseAssets.tabLabels(), officialIcons(act), index);
                } catch (Throwable ignored) {
                }
            }
            Glass.log("Muse:点格子 " + index + " 走原生回调 顺序=" + java.util.Arrays.toString(orderKeys()));
        } catch (Throwable t) {
            Glass.warnOnce("muse-tap-fail", "Muse:点格子回调失败 " + t);
        }
    }

    /** 官方图标：运行时取宿主资源 aura_tab_*_outline_24 原图画成位图，不自绘。 */
    private static Bitmap[] officialIcons(Activity act) {
        Bitmap[] out = new Bitmap[5];
        try {
            android.content.res.Resources res = act.getResources();
            String[] names = MuseAssets.iconNames();
            float d = res.getDisplayMetrics().density;
            int px = Math.max(1, (int) (24 * d));
            for (int i = 0; i < names.length && i < out.length; i++) {
                int id = res.getIdentifier(names[i] + "_outline_24", "drawable", MuseAssets.PKG);
                if (id == 0) continue;
                android.graphics.drawable.Drawable dr = res.getDrawable(id, act.getTheme());
                if (dr == null) continue;
                Bitmap bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
                dr.setBounds(0, 0, px, px);
                dr.draw(new android.graphics.Canvas(bmp));
                out[i] = bmp;
            }
        } catch (Throwable t) {
            Glass.warnOnce("muse-icons", "Muse:官方图标取不到 " + t);
        }
        return out;
    }

    /** 原生 pill 是否该显示（跟随宿主信号：pillVisible 且侧栏没把它藏掉）。 */
    private static volatile boolean nativeVisible = true;
    private static volatile boolean visKnown = false;

    /** 宿主 pill 状态变化（侧栏打开/关闭、二级页等）：Dock 跟原生显隐。 */
    static void noteNativeVisible(boolean visible, String why) {
        if (visKnown && nativeVisible == visible) return;
        visKnown = true;
        nativeVisible = visible;
        Glass.log("Muse:原生pill显隐=" + (visible ? "显示" : "隐藏") + " 原因=" + why
                + " Dock跟随" + (visible ? "显示" : "隐藏"));
        Holder h = CURRENT;
        if (h != null) applyVisibility(h);
    }

    private static void applyVisibility(final Holder h) {
        try {
            final int vis = nativeVisible ? View.VISIBLE : View.GONE;
            View v = h.layer == null ? null : h.layer.view();
            if (v != null) {
                if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
                    v.setVisibility(vis);
                    if (h.shield != null) h.shield.setVisibility(vis);
                } else {
                    v.post(new Runnable() {
                        @Override public void run() {
                            try {
                                if (h.layer != null) h.layer.view().setVisibility(vis);
                                if (h.shield != null) h.shield.setVisibility(vis);
                            } catch (Throwable ignored) {}
                        }
                    });
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static volatile String pendingSelectedKey;

    /** 底栏宿主 composable 的 key 参数 = 宿主真实选中格，同步高亮（不点按冒充）。 */
    static void noteHostKey(Object key) {
        if (key == null) return;
        String cls = key.getClass().getName();
        pendingSelectedKey = cls;
        String[] keys = orderKeys();
        for (int i = 0; i < keys.length; i++) {
            if (keys[i].equals(cls)) {
                Holder h = CURRENT;
                if (h != null && h.layer != null && h.selected != i) {
                    h.selected = i;
                    try {
                        h.layer.setTabs(MuseAssets.tabLabels(),
                                h.act == null ? new Bitmap[5] : officialIcons(h.act), i);
                    } catch (Throwable ignored) {}
                }
                return;
            }
        }
    }

    // ------------------------------------------------------------------ attach

    public static void attach(final Activity act) {
        if (act == null) return;
        try {
            if (!MuseAssets.PKG.equals(act.getPackageName())) return;
        } catch (Throwable ignored) {
            return;
        }
        synchronized (ALL) {
            if (ALL.containsKey(act)) return;
        }
        try {
            final View decor = act.getWindow() == null ? null : act.getWindow().getDecorView();
            if (!(decor instanceof ViewGroup)) return;
            final ViewGroup root = (ViewGroup) decor;

            Consumer<String> log = new Consumer<String>() {
                @Override public void accept(String m) { Glass.log("Muse玻璃 " + m); }
            };
            IntConsumer onTab = new IntConsumer() {
                @Override public void accept(int i) { tapTab(act, i); }
            };
            Runnable noop = new Runnable() { @Override public void run() { } };

            final Holder[] ref = new Holder[1];
            Consumer<android.graphics.Canvas> painter = canvas -> {
                Holder hh = ref[0];
                if (hh != null && hh.live) {
                    com.hoverbar.app.UnifiedDock.paintHost(root,
                            hh.layer == null ? null : hh.layer.view(), hh.shield, canvas);
                }
            };
            DockLayer layer = IsoDock.create(act, log, onTab, noop, noop, noop, noop, painter);
            if (layer == null) {
                Glass.warn("Muse:Compose 渲染器没起来，改用兜底玻璃层");
                layer = FallbackDock.create(act, log, onTab);
            }
            if (layer == null) {
                Glass.warn("Muse:两套渲染器都没起来，保留原生底栏");
                giveUp();
                return;
            }
            final Holder h = new Holder();
            h.layer = layer;
            h.act = act;

            try {
                root.addView(layer.view(), new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            } catch (Throwable t) {
                Glass.error("Muse:玻璃层挂不上窗口", t);
                try { layer.dispose(); } catch (Throwable ignored) { }
                giveUp();
                return;
            }

            // 挡板：整条底部底栏带吃触摸，盖住（已不画的）原生底栏区域。
            try {
                View shield = new View(act);
                shield.setBackgroundColor(android.graphics.Color.TRANSPARENT);
                shield.setClickable(true);
                FrameLayout.LayoutParams slp = new FrameLayout.LayoutParams(0, 0);
                root.addView(shield, slp);
                h.shield = shield;
                // 挡板后加会盖在玻璃层上面吃掉所有点击（真机：Dock 显示但点不动）。
                // 玻璃层必须在挡板之上，挡板只挡 Dock 外面的底栏带。
                layer.view().bringToFront();
            } catch (Throwable ignored) {
            }

            try {
                boolean dark = (act.getResources().getConfiguration().uiMode
                        & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                        == android.content.res.Configuration.UI_MODE_NIGHT_YES;
                layer.setAppearance(false, dark ? 2 : 1);
                layer.setTabs(MuseAssets.tabLabels(), officialIcons(act), 0);
            } catch (Throwable t) {
                Glass.warnOnce("muse-setup", "Muse:玻璃层初始化失败 " + t);
            }

            ref[0] = h;
            synchronized (ALL) { ALL.put(act, h); }
            CURRENT = h;
            if (visKnown) applyVisibility(h);

            // 布局没出来前先 post 一次；decor 尺寸变了也重算。
            root.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
                @Override public void onLayoutChange(View v, int l, int t, int r, int b,
                                                     int ol, int ot, int or, int ob) {
                    if (h.live) applyGeometry(act, h);
                }
            });
            layer.view().post(new Runnable() {
                @Override public void run() { applyGeometry(act, h); }
            });
            applyGeometry(act, h);

            // 成功验真后再记，不许假成功：玻璃层真挂到窗口、可见、有尺寸才算。
            final DockLayer fl = layer;
            fl.view().postOnAnimation(new Runnable() {
                int checks;
                @Override public void run() {
                    View v = fl.view();
                    boolean ok = h.live && v.isAttachedToWindow()
                            && (v.getVisibility() == View.VISIBLE || !nativeVisible)
                            && v.getWidth() > 0 && v.getHeight() > 0;
                    if (ok) {
                        Glass.log("Muse:Dock 已挂上(验真通过) 玻璃=" + fl.getClass().getSimpleName()
                                + " 格数=" + MuseAssets.tabs() + " 回调已记=" + orderKeys().length);
                        com.hoverbar.app.Evidence.ok("替换", 0L, "attach", "Muse 钩子底栏");
                    } else if (++checks < 90 && h.live) {
                        v.postOnAnimation(this);
                    } else if (h.live) {
                        Glass.warn("Muse:Dock 挂载失败，原因=玻璃层没在窗口里显示");
                        com.hoverbar.app.Evidence.fail("替换", 0L, "attach", "Muse 玻璃层没显示");
                    }
                }
            });
        } catch (Throwable t) {
            Glass.warnOnce("muse-attach", "Muse:Dock 挂载失败 " + t);
            giveUp();
        }
    }

    private static int navBottom(Activity act) {
        try {
            View decor = act.getWindow().getDecorView();
            if (Build.VERSION.SDK_INT >= 30) {
                WindowInsets wi = decor.getRootWindowInsets();
                if (wi != null) return wi.getInsets(WindowInsets.Type.navigationBars()).bottom;
            } else {
                WindowInsets wi = decor.getRootWindowInsets();
                if (wi != null) return wi.getSystemWindowInsetBottom();
            }
        } catch (Throwable ignored) {
        }
        return 0;
    }

    private static void applyGeometry(Activity act, Holder h) {
        DockLayer iso = h.layer;
        if (iso == null) return;
        try {
            View overlay = iso.view();
            int[] overlayLoc = new int[2];
            overlay.getLocationInWindow(overlayLoc);
            float density = act.getResources().getDisplayMetrics().density;
            int overlayW = overlay.getWidth();
            int overlayH = overlay.getHeight();
            if (overlayW <= 0) overlayW = act.getResources().getDisplayMetrics().widthPixels;
            if (overlayH <= 0) overlayH = act.getResources().getDisplayMetrics().heightPixels;

            int count = MuseAssets.tabs();
            int edge = (int) (DockPrefs.sideMarginDp(count) * density);
            int pill = (int) (DockPrefs.HEIGHT_DP * density);
            int gapPx = (int) (DockPrefs.BOTTOM_GAP_DP * density);
            int available = overlayW - edge * 2;
            if (available <= 0) return;
            int tabsWidth = available;
            int left = edge;

            int bottom = overlayH;
            try {
                Rect visible = new Rect();
                View decor = act.getWindow().getDecorView();
                decor.getWindowVisibleDisplayFrame(visible);
                int vb = visible.bottom - overlayLoc[1];
                int nb = navBottom(act);
                int hard = nb > 0 ? overlayH - nb : 0;
                if (hard > 0 && (vb <= 0 || vb > hard)) vb = hard;
                if (vb > 0) bottom = vb;
            } catch (Throwable ignored) {
            }

            int top = bottom - gapPx - pill;
            Rect tabsRect = new Rect(left, top, left + tabsWidth, top + pill);
            int pad = (int) (40f * density);
            Rect region = new Rect(
                    Math.max(0, left - pad),
                    Math.max(0, top - pad),
                    Math.min(overlayW, left + tabsWidth + pad),
                    Math.min(overlayH, top + pill + pad));
            iso.setGeometry(region, tabsRect, new Rect());

            if (h.shield != null) {
                FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) h.shield.getLayoutParams();
                int shTop = Math.max(0, top - gapPx);
                int shHeight = Math.min(overlayH - shTop, pill + gapPx * 2);
                if (lp.width != overlayW || lp.height != shHeight
                        || lp.topMargin != shTop || lp.leftMargin != 0) {
                    lp.width = overlayW;
                    lp.height = shHeight;
                    lp.topMargin = shTop;
                    lp.leftMargin = 0;
                    h.shield.setLayoutParams(lp);
                }
            }
        } catch (Throwable t) {
            Glass.warnOnce("muse-geom", "Muse:几何计算失败 " + t);
        }
    }
}
