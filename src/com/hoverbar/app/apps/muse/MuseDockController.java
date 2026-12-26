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
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

/**
 * Muse（com.facebook.aura）Dock 控制器 —— 钩子驱动，不遍历视图树。
 *
 * 底栏不是 View，是整屏 Compose 里画出来的（拆包 21.0.0.28.138 核对）：
 *   · X/1Fu.A05 是整条栏，args[3] 是全局回调不是每格点击——旧版记错，
 *     点哪格都不切页。单格是 X/1Fu.A03，带导航/tab枚举/两个 Function0/选中。
 *   · 整条栏照常 compose，单格绘制与 pill 背景被压掉（底色不画），
 *     每格真回调记下来；点 Dock 调原生 X/1Fu.A07(导航,tab,fn,fn2,选中,false) 切页。
 *   · 侧栏打开原生 pill 右移不消失：Dock 跟 X/1Je.A00() 偏移量同步右移。
 *   · 系统导航栏压透明，日志报实测色值，不宣称没验过的去底色。
 */
public final class MuseDockController {

    private MuseDockController() {}

    private static final Map<Activity, Holder> ALL = new java.util.WeakHashMap<Activity, Holder>();

    private static final class Holder {
        DockLayer layer;
        DockLayer glassUnderlay;
        View shield;
        Activity act;
        boolean live = true;
        int selected = 0;
    }

    private static volatile Holder CURRENT;

    /**
     * 点格后等宿主确认的目标格：宿主切页前会先拿旧选中重画一轮，
     * 不拦的话高亮先跳回旧格（第1格）再到目标格（真机：点5先跳1再到5）。
     * 点格先乐观选中，确认窗口内只认目标格的选中信号。
     */
    private static volatile int pendingIndex = -1;
    private static volatile long pendingUntilMs = 0L;

    private static boolean acceptSelected(int pos) {
        int pending = pendingIndex;
        if (pending < 0) return true;
        if (android.os.SystemClock.uptimeMillis() > pendingUntilMs) {
            pendingIndex = -1;
            return true;
        }
        // 目标格信号到了也不能提前清窗口：宿主随后还会报一轮中间态
        // （点第5格先报第1格），窗口一清高亮就先跳第1格再到第5格。
        // 窗口走满 900ms 为止，期间只认目标格；用户再点别的格会重置窗口。
        if (pos != pending) {
            Glass.log("Muse:点格确认窗口内忽略中间选中信号 格=" + (pos + 1)
                    + " 目标格=" + (pending + 1));
        }
        return pos == pending;
    }

    private static void applySelected(Holder h, int pos) {
        if (h == null || h.layer == null || h.selected == pos) return;
        h.selected = pos;
        pushTabs(h);
    }

    /**
     * 只推图标：Muse 原生底栏没有文字，Dock 不许编造标签
     * （0.2.145/0.2.146 误加文字，用户真机纠正原生没文字，已删）。
     * 未选中=原生线框图、选中/拖动=原生实心图（setTabFills）。
     */
    private static final String[] NO_LABELS = new String[]{"", "", "", "", ""};

    private static void pushTabs(Holder h) {
        if (h == null || h.layer == null) return;
        try {
            if (h.act == null) {
                h.layer.setTabs(NO_LABELS, new Bitmap[5], h.selected);
                return;
            }
            boolean dark = isDark(h.act);
            h.layer.setAppearance(false, dark ? 2 : 1);
            h.layer.setTabs(NO_LABELS, officialIcons(h.act, false), h.selected);
            h.layer.setTabFills(officialIcons(h.act, true), null);
        } catch (Throwable t) {
            Glass.warnOnce("muse-push-tabs", "Muse:Dock图标推送失败 " + t);
        }
    }

    private static boolean isDark(Activity act) {
        try {
            return (act.getResources().getConfiguration().uiMode
                    & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                    == android.content.res.Configuration.UI_MODE_NIGHT_YES;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /**
     * 原生格子/pill背景要不要压掉：模块装进 Muse 就为 true；
     * 渲染器起不来置回 false，把原生底栏完整还给宿主。
     */
    private static volatile boolean SUPPRESS = true;

    static boolean suppressNative() { return SUPPRESS; }

    static void giveUp() { SUPPRESS = false; }

    static boolean live() {
        Holder h = CURRENT;
        return h != null && h.live && h.layer != null;
    }

    /** 每格原生点击数据（A03 单格参数），按 Dock 格号存，每轮 compose 刷新。 */
    private static final class Cell {
        Object haptic;   // C0OE
        Object nav;      // X/15o
        Object tab;      // X/1DA 枚举（space 格为 null）
        Object fn;       // Function0（A07 第3参）
        Object fn2;      // Function0（A07 第4参）
        Object spaceClick; // space 格原生点击 lambda（X/2Lz），非 space 为 null
        String label;
        String tabName;
        int selectedIconRes;
        int unselectedIconRes;
        boolean selected;
    }

    private static final Cell[] CELLS = new Cell[5];

    private static final java.util.concurrent.atomic.AtomicBoolean SPACE_LOGGED =
            new java.util.concurrent.atomic.AtomicBoolean();

    /** 每格图标签名：变了才重推渲染层，避免每轮 compose 重建位图。 */
    private static final String[] CELL_SIG = new String[5];

    private static void noteCellVisual(int pos, Cell c) {
        String sig = c.tabName + "|" + c.selectedIconRes
                + "|" + c.unselectedIconRes + "|" + (c.spaceClick != null);
        boolean changed;
        synchronized (CELL_SIG) {
            changed = !sig.equals(CELL_SIG[pos]);
            if (changed) CELL_SIG[pos] = sig;
        }
        if (changed) {
            Glass.log("Muse:第" + (pos + 1) + "格原生图标 tab=" + c.tabName
                    + " 线框图=" + c.unselectedIconRes
                    + " 实心图=" + c.selectedIconRes);
            pushTabs(CURRENT);
        }
    }

    private static int intField(Object o, String name) {
        try {
            java.lang.reflect.Field f = o.getClass().getField(name);
            f.setAccessible(true);
            Object v = f.get(o);
            return v instanceof Number ? ((Number) v).intValue() : 0;
        } catch (Throwable ignored) {
            return 0;
        }
    }

    /**
     * A03 单格 compose 时喂进来：按原生栏内顺序（pos）记这一格的原生点击数据。
     * 原生 tab 可自定义/置顶 space，固定枚举下标对不上时第5格点了没反应，
     * 所以格号认顺序不认枚举。
     */
    static void noteCell(Object[] args, int pos) {
        try {
            if (args == null || args.length < 13 || pos < 0 || pos >= CELLS.length) return;
            Cell c = new Cell();
            c.haptic = args[2];
            c.nav = args[3];
            c.tab = args[4];
            c.fn = args[7];
            c.fn2 = args[8];
            // 图标认这一格自己的原生 tab 枚举字段（selectedIconRes/
            // unselectedIconRes，拆包 X/1DA 实测），不按位置套固定顺序：
            // 自定义 tab/置顶后位置和 tab 对不上，套固定顺序图标就是错的。
            try { c.tabName = ((Enum<?>) args[4]).name(); } catch (Throwable ignored) {}
            c.selectedIconRes = intField(args[4], "selectedIconRes");
            c.unselectedIconRes = intField(args[4], "unselectedIconRes");
            c.selected = Boolean.TRUE.equals(args[12]);
            synchronized (CELLS) { CELLS[pos] = c; }
            noteCellVisual(pos, c);
            if (c.selected && acceptSelected(pos)) {
                applySelected(CURRENT, pos);
            }
        } catch (Throwable ignored) {
        }
    }

    /**
     * A04 space 格 compose 时喂进来：原生点击 lambda 按原样构造记下，
     * 点 Dock 时直接 invoke，宿主自己切页。构造参数照拆包 A04 调用点：
     * new X/2Lz(scope, fn03, z2, z4, str, fn02, nav, str5, c0oe, 1)，
     * scope = X/002.A0j(composer)。
     */
    static void noteSpaceCell(Object[] args, int pos, ClassLoader cl) {
        try {
            if (args == null || args.length < 19 || pos < 0 || pos >= CELLS.length) return;
            Cell c = new Cell();
            c.haptic = args[2];
            c.nav = args[3];
            c.label = args[5] instanceof String ? (String) args[5] : null;
            c.selected = Boolean.TRUE.equals(args[18]);
            try {
                Class<?> util = Class.forName("X.002", false, cl);
                Method a0j = null;
                for (Method m : util.getDeclaredMethods()) {
                    if (m.getParameterCount() == 1
                            && m.getParameterTypes()[0].getName().equals("X.3FT")) {
                        a0j = m;
                        break;
                    }
                }
                Object scope = null;
                if (a0j != null) {
                    a0j.setAccessible(true);
                    scope = a0j.invoke(null, args[0]);
                }
                Class<?> lz = Class.forName("X.2Lz", false, cl);
                java.lang.reflect.Constructor<?> ctor = null;
                for (java.lang.reflect.Constructor<?> k : lz.getDeclaredConstructors()) {
                    if (k.getParameterCount() == 10
                            && k.getParameterTypes()[9] == int.class) {
                        ctor = k;
                        break;
                    }
                }
                if (ctor != null) {
                    ctor.setAccessible(true);
                    c.spaceClick = ctor.newInstance(scope, args[11], args[16], args[18],
                            args[4], args[10], args[3], args[8], args[2], 1);
                } else {
                    Glass.warnOnce("muse-space-ctor", "Muse:space格点击lambda构造签名对不上 第"
                            + (pos + 1) + "格点了可能没反应");
                }
            } catch (Throwable t) {
                Glass.warnOnce("muse-space-click", "Muse:space格点击lambda构造失败 " + t);
            }
            c.tabName = "SPACE";
            synchronized (CELLS) { CELLS[pos] = c; }
            noteCellVisual(pos, c);
            if (SPACE_LOGGED.compareAndSet(false, true)) {
                Glass.log("Muse:第" + (pos + 1) + "格是space格 标签=" + c.label
                        + " 点击已记=" + (c.spaceClick != null));
            }
            if (c.selected && acceptSelected(pos)) {
                applySelected(CURRENT, pos);
            }
        } catch (Throwable ignored) {
        }
    }

    static int cellsRecorded() {
        int n = 0;
        synchronized (CELLS) {
            for (Cell c : CELLS) if (c != null) n++;
        }
        return n;
    }

    /** 点 Dock 格子：走原生点击逻辑 C0OE.Anw(26) + X/1Fu.A07(...)，宿主自己切页。 */
    private static void tapTab(Activity act, int index) {
        // 先乐观选中再走原生：等宿主回信号才动高亮会先跳回旧格再到目标格。
        pendingIndex = index;
        pendingUntilMs = android.os.SystemClock.uptimeMillis() + 900L;
        applySelected(CURRENT, index);
        try {
            Cell c;
            synchronized (CELLS) {
                c = (index >= 0 && index < CELLS.length) ? CELLS[index] : null;
            }
            if (c == null) {
                Glass.warn("Muse:点格子" + index + " 没记到原生回调（已记=" + cellsRecorded() + "/5）切不了页");
                return;
            }
            if (c.spaceClick != null) {
                Method invoke = c.spaceClick.getClass().getMethod("invoke");
                invoke.setAccessible(true);
                invoke.invoke(c.spaceClick);
                Glass.log("Muse:点格子" + index + " 走原生space点击 标签=" + c.label);
                return;
            }
            if (c.nav == null || c.tab == null) {
                Glass.warn("Muse:点格子" + index + " 没记到原生回调（已记=" + cellsRecorded() + "/5）切不了页");
                return;
            }
            try {
                Method anw = c.haptic.getClass().getMethod("Anw", int.class);
                anw.setAccessible(true);
                anw.invoke(c.haptic, 26);
            } catch (Throwable ignored) {
            }
            Class<?> bar = Class.forName("X.1Fu", false, act.getClassLoader());
            Method a07 = null;
            for (Method m : bar.getDeclaredMethods()) {
                Class<?>[] pt = m.getParameterTypes();
                if (pt.length == 6 && pt[1].getName().equals("X.1DA")
                        && pt[4] == boolean.class && pt[5] == boolean.class) {
                    a07 = m;
                    break;
                }
            }
            if (a07 == null) {
                Glass.warn("Muse:点格子" + index + " 找不到原生A07 切不了页");
                return;
            }
            a07.setAccessible(true);
            a07.invoke(null, c.nav, c.tab, c.fn, c.fn2, c.selected, false);
            Glass.log("Muse:点格子" + index + " 走原生A07 tab=" + ((Enum<?>) c.tab).name()
                    + " 原选中=" + c.selected);
        } catch (Throwable t) {
            Glass.warn("Muse:点格子" + index + " 原生回调失败 " + t);
        }
    }

    /**
     * 官方图标：每格用自己原生 tab 的图标资源（线框/实心两态），
     * 运行时取宿主原图，不自绘。还没记到格子时才按默认顺序兜底；
     * space 格原生是头像图、没有图标资源，不套错图标（原生也没文字）。
     * 原图不带色（原生靠 Compose tint 着色），直接画是黑的：
     * 深色玻璃上黑图标看不见，所以按玻璃深浅着色，
     * 选中全色、未选中七成，和原生两态口径一致。
     */
    private static Bitmap[] officialIcons(Activity act, boolean filled) {
        Bitmap[] out = new Bitmap[5];
        try {
            android.content.res.Resources res = act.getResources();
            String[] names = MuseAssets.iconNames();
            float d = res.getDisplayMetrics().density;
            int px = Math.max(1, (int) (24 * d));
            boolean dark = isDark(act);
            int tint = filled
                    ? (dark ? 0xFFFFFFFF : 0xFF161616)
                    : (dark ? 0xB3FFFFFF : 0xB3161616);
            Cell[] cells;
            synchronized (CELLS) { cells = CELLS.clone(); }
            for (int i = 0; i < out.length; i++) {
                int id = 0;
                Cell c = cells[i];
                if (c != null) {
                    id = filled ? c.selectedIconRes : c.unselectedIconRes;
                    if (id == 0 && c.spaceClick == null && c.tabName != null) {
                        // 枚举字段读不到才退回按 tab 名拼官方资源名。
                        String base = iconBaseOfTab(c.tabName);
                        if (base != null) {
                            id = res.getIdentifier(base + (filled ? "_filled_24" : "_outline_24"),
                                    "drawable", MuseAssets.PKG);
                        }
                    }
                } else if (i < names.length) {
                    id = res.getIdentifier(names[i] + (filled ? "_filled_24" : "_outline_24"),
                            "drawable", MuseAssets.PKG);
                }
                if (id == 0) continue;
                android.graphics.drawable.Drawable dr = res.getDrawable(id, act.getTheme());
                if (dr == null) continue;
                dr = dr.mutate();
                dr.setTint(tint);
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

    private static String iconBaseOfTab(String tabName) {
        if ("CHAT".equals(tabName)) return "aura_tab_chat";
        if ("FEED".equals(tabName)) return "aura_tab_feed";
        if ("IDEAS".equals(tabName)) return "aura_tab_ideas";
        if ("GOALS".equals(tabName)) return "aura_tab_goals";
        if ("LIBRARY".equals(tabName)) return "aura_tab_library";
        return null;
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

    /** 整条栏 key = 宿主真实选中格，按 key 类名同步高亮。 */
    static void noteHostKey(Object key) {
        if (key == null) return;
        String cls = key.getClass().getSimpleName();
        int idx = -1;
        if (cls.startsWith("ConversationTab")) idx = 0;
        else if (cls.startsWith("FeedScreen") || cls.startsWith("FeedModal")) idx = 1;
        else if (cls.startsWith("Explore")) idx = 2;
        else if (cls.startsWith("HatchGoals")) idx = 3;
        else if (cls.startsWith("Library")) idx = 4;
        else if (cls.startsWith("SpaceTab")) {
            synchronized (CELLS) {
                for (int i = 0; i < CELLS.length; i++) {
                    if (CELLS[i] != null && CELLS[i].spaceClick != null) { idx = i; break; }
                }
            }
        }
        if (idx < 0) return;
        if (!acceptSelected(idx)) return;
        applySelected(CURRENT, idx);
    }

    /** 侧栏右移量（px，原生 X/1Je.A00()）：Dock+挡板同步右移，不消失。 */
    private static volatile float panelOffsetPx = 0f;

    static void notePanelOffset(final float px) {
        if (Math.abs(px - panelOffsetPx) < 0.5f) return;
        boolean wasZero = Math.abs(panelOffsetPx) < 0.5f;
        panelOffsetPx = px;
        final Holder h = CURRENT;
        if (h == null || h.layer == null) return;
        if (wasZero || Math.abs(px) < 0.5f) {
            Glass.log("Muse:侧栏偏移=" + Math.round(px) + "px Dock同步右移");
        }
        final View v = h.layer.view();
        Runnable apply = new Runnable() {
            @Override public void run() {
                try {
                    v.setTranslationX(px);
                    if (h.shield != null) h.shield.setTranslationX(px);
                } catch (Throwable ignored) {}
            }
        };
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) apply.run();
        else v.post(apply);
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
            Holder existing = ALL.get(act);
            if (existing != null) {
                // 回前台（onResume 每次都调 attach）：已有 Dock 不重挂，
                // 但把图标重推一遍（原生没文字，只推图标）。
                CURRENT = existing;
                existing.act = act;
                pushTabs(existing);
                return;
            }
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

            // 对话框玻璃 underlay：第二块隔离玻璃层垫到 decor 最下面
            // （宿主 ComposeView 下面），只画对话框那块背景面板；
            // Dock 覆盖层和挡板顺序不动。面板矩形/半径由背景节点
            // 实测喂进来，没实测到就不画、对话框保持半透明回退。
            try {
                MuseComposerGlass.noteScreen(
                        act.getResources().getDisplayMetrics().widthPixels,
                        act.getResources().getDisplayMetrics().heightPixels,
                        act.getResources().getDisplayMetrics().density);
                final Holder[] href = new Holder[1];
                Consumer<String> panelLog = new Consumer<String>() {
                    @Override public void accept(String m) {
                        Glass.log("Muse玻璃 " + m);
                        if (m != null && m.startsWith("玻璃面板已画出")) {
                            // 面板实际画的矩形从 IsoOverlay 回报里解析，
                            // 和对话框实测矩形比偏差，不拿实测值冒充面板值。
                            try {
                                String tail = m.substring(m.indexOf("rect=") + 5);
                                String[] ab = tail.split("-");
                                String[] lt = ab[0].split(",");
                                String[] rb = ab[1].split(",");
                                Rect drawn = new Rect(
                                        Integer.parseInt(lt[0].trim()),
                                        Integer.parseInt(lt[1].trim()),
                                        Integer.parseInt(rb[0].trim()),
                                        Integer.parseInt(rb[1].trim()));
                                // 面板是 underlay 坐标，实测是窗口坐标：
                                // underlay 全屏垫底，两坐标原点差由推送时
                                // 已扣除；这里把 drawn 换回窗口坐标再比。
                                Holder hh = href[0];
                                if (hh != null && hh.glassUnderlay != null) {
                                    int[] loc = new int[2];
                                    hh.glassUnderlay.view()
                                            .getLocationInWindow(loc);
                                    drawn.offset(loc[0], loc[1]);
                                }
                                MuseComposerGlass.notePanelDrawn(drawn);
                            } catch (Throwable t) {
                                Glass.warnOnce("muse-glass-drawn-parse",
                                        "Muse:玻璃面板画出回报解析失败 回退半透明 " + t);
                            }
                        }
                    }
                };
                final java.util.concurrent.atomic.AtomicBoolean painterLogged =
                        new java.util.concurrent.atomic.AtomicBoolean();
                Consumer<android.graphics.Canvas> panelPainter = canvas -> {
                    if (painterLogged.compareAndSet(false, true)) {
                        Glass.log("Muse:对话框玻璃采样已挂 面板backdrop开始采宿主画面");
                    }
                    Holder hh = href[0];
                    if (hh != null && hh.live) {
                        paintHostExcluding(root, hh, canvas);
                    }
                };
                DockLayer underlay = IsoDock.create(act, panelLog,
                        new IntConsumer() {
                            @Override public void accept(int i) { }
                        }, noop, noop, noop, noop, panelPainter);
                if (underlay != null) {
                    underlay.view().setClickable(false);
                    underlay.view().setFocusable(false);
                    root.addView(underlay.view(), 0,
                            new FrameLayout.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT));
                    h.glassUnderlay = underlay;
                    href[0] = h;
                    underlay.setAppearance(false, isDark(act) ? 2 : 1);
                    logDecorOrder(root);
                    MuseComposerGlass.setListener(new MuseComposerGlass.Listener() {
                        @Override public void onMeasured(Rect rect, float[] radii) {
                            pushGlassPanel(h, rect, radii);
                        }
                        @Override public void onStale(String why) {
                            pushGlassPanel(h, new Rect(), null);
                        }
                    });
                } else {
                    Glass.warnOnce("muse-glass-underlay",
                            "Muse:对话框玻璃underlay没起来 回退原形状半透明");
                }
            } catch (Throwable t) {
                Glass.warnOnce("muse-glass-underlay-attach",
                        "Muse:对话框玻璃underlay挂载失败 回退半透明 " + t);
            }

            try {
                layer.setAppearance(false, isDark(act) ? 2 : 1);
                Holder init = new Holder();
                init.layer = layer;
                init.act = act;
                pushTabs(init);
            } catch (Throwable t) {
                Glass.warnOnce("muse-setup", "Muse:玻璃层初始化失败 " + t);
            }

            applyTransparentNav(act);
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
                        // 玻璃真画出来后再推一遍图标。
                        pushTabs(h);
                        Glass.log("Muse:Dock 已挂上(验真通过) 玻璃=" + fl.getClass().getSimpleName()
                                + " 格数=" + MuseAssets.tabs() + " 回调已记=" + cellsRecorded() + "/5"
                                + " pill背景剥=" + MuseBarHook.bgStripped() + "次"
                                + " 宿主背景剥=" + MuseBarHook.hostBgStripped() + "次"
                                + " 渐变剥=" + MuseBarHook.brushStripped() + "次"
                                + " 链背景摘=" + MuseBarHook.hostChainStripped() + "个"
                                + " 对话框玻璃=" + MuseBarHook.composerGlass() + "次"
                                + " 对话框整框抬=" + MuseBarHook.composerRaised() + "次"
                                + " 导航栏色=" + navColorHex(act)
                                + " 文字=无（原生没文字）");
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


    /** underlay 采样画宿主树：排除 Dock 层、挡板和 underlay 自己。 */
    private static void paintHostExcluding(ViewGroup decor, Holder h,
                                           android.graphics.Canvas canvas) {
        int[] decorLoc = new int[2];
        decor.getLocationInWindow(decorLoc);
        for (int i = 0; i < decor.getChildCount(); i++) {
            View child = decor.getChildAt(i);
            if (child == null || child == h.shield) continue;
            if (h.layer != null && child == h.layer.view()) continue;
            if (h.glassUnderlay != null && child == h.glassUnderlay.view()) continue;
            if (child.getVisibility() != View.VISIBLE) continue;
            int[] loc = new int[2];
            child.getLocationInWindow(loc);
            int save = canvas.save();
            canvas.translate(loc[0] - decorLoc[0], loc[1] - decorLoc[1]);
            try {
                child.draw(canvas);
            } catch (Throwable ignored) {
            }
            canvas.restoreToCount(save);
        }
    }

    private static final java.util.concurrent.atomic.AtomicBoolean DECOR_LOGGED =
            new java.util.concurrent.atomic.AtomicBoolean();

    /** decor 子 View 顺序实测一行：underlay 在最下面、宿主 ComposeView 在哪。 */
    private static void logDecorOrder(ViewGroup root) {
        if (!DECOR_LOGGED.compareAndSet(false, true)) return;
        try {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < root.getChildCount(); i++) {
                View c = root.getChildAt(i);
                if (sb.length() > 0) sb.append(" | ");
                sb.append(i).append(':')
                        .append(c == null ? "null" : c.getClass().getName())
                        .append(' ').append(c == null ? 0 : c.getWidth())
                        .append('x').append(c == null ? 0 : c.getHeight());
            }
            Glass.log("Muse:decor子View顺序 [" + sb + "]"
                    + " underlay垫最下面 Dock覆盖层和挡板顺序未动"
                    + " 窗口底色=透明");
        } catch (Throwable ignored) {
        }
    }

    private static final android.os.Handler MAIN =
            new android.os.Handler(android.os.Looper.getMainLooper());
    private static Runnable staleCheck;

    /**
     * 实测矩形推给 underlay 面板（窗口坐标转 underlay 坐标），并排
     * 过期检查：节点 2.5 秒没再画（离开聊天页）就回退半透明。
     * 键盘弹起/多行变高时节点每帧实测，面板跟着变。
     */
    private static void pushGlassPanel(final Holder h, final Rect rect,
                                       final float[] radii) {
        if (h == null || h.glassUnderlay == null) return;
        Runnable apply = new Runnable() {
            @Override public void run() {
                try {
                    if (!h.live || h.glassUnderlay == null) return;
                    Rect local = new Rect(rect);
                    if (local.width() > 0 && local.height() > 0) {
                        int[] loc = new int[2];
                        h.glassUnderlay.view().getLocationInWindow(loc);
                        local.offset(-loc[0], -loc[1]);
                    }
                    h.glassUnderlay.setGlassPanel(local, radii);
                    MuseComposerGlass.notePanelPushed(local);
                    if (local.width() > 0 && local.height() > 0) {
                        final Rect pushed = new Rect(local);
                        MAIN.postDelayed(new Runnable() {
                            @Override public void run() {
                                if (h.live && MuseComposerGlass.fresh()
                                        && !MuseComposerGlass.panelActive()) {
                                    Glass.warnOnce("muse-glass-panel-nodraw",
                                            "Muse:对话框玻璃面板推了但没画出回报 矩形="
                                                    + pushed.left + "," + pushed.top
                                                    + "-" + pushed.right + ","
                                                    + pushed.bottom
                                                    + " underlay在窗口="
                                                    + h.glassUnderlay.view()
                                                            .isAttachedToWindow()
                                                    + " 可见=" + h.glassUnderlay.view()
                                                            .getVisibility()
                                                    + " 尺寸=" + h.glassUnderlay.view()
                                                            .getWidth() + "x"
                                                    + h.glassUnderlay.view().getHeight());
                                }
                            }
                        }, 1200L);
                    }
                } catch (Throwable t) {
                    Glass.warnOnce("muse-glass-push",
                            "Muse:对话框玻璃面板推送失败 回退半透明 " + t);
                }
            }
        };
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
            apply.run();
        } else {
            MAIN.post(apply);
        }
        if (rect != null && rect.width() > 0) {
            if (staleCheck != null) MAIN.removeCallbacks(staleCheck);
            staleCheck = new Runnable() {
                @Override public void run() {
                    if (!MuseComposerGlass.fresh()) {
                        MuseComposerGlass.noteStale("实测过期离开聊天页");
                    }
                }
            };
            MAIN.postDelayed(staleCheck, 2600L);
        }
    }

    private static final java.util.concurrent.atomic.AtomicInteger
            NAV_WRITEBACKS = new java.util.concurrent.atomic.AtomicInteger();

    /** 系统导航栏压透明（底色那一条），实测色值进日志。 */
    private static void applyTransparentNav(Activity act) {
        try {
            android.view.Window w = act.getWindow();
            if (w == null) return;
            int before = w.getNavigationBarColor();
            if (before != android.graphics.Color.TRANSPARENT) {
                int n = NAV_WRITEBACKS.incrementAndGet();
                if (n == 1 || n % 20 == 0) {
                    Glass.log("Muse:导航栏被写回不透明色 直接重压透明 第" + n
                            + "次 原色=" + String.format("#%08X", before));
                }
                w.setNavigationBarColor(android.graphics.Color.TRANSPARENT);
            }
            // 窗口底色也清掉：内容没铺到的底部那条不许露窗口黑底。
            try { w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(
                    android.graphics.Color.TRANSPARENT)); } catch (Throwable ignored) {}
            if (Build.VERSION.SDK_INT >= 28) w.setNavigationBarDividerColor(android.graphics.Color.TRANSPARENT);
            if (Build.VERSION.SDK_INT >= 29) w.setNavigationBarContrastEnforced(false);
        } catch (Throwable t) {
            Glass.warnOnce("muse-nav", "Muse:导航栏压透明失败 " + t);
        }
    }

    private static String navColorHex(Activity act) {
        try {
            int c = act.getWindow().getNavigationBarColor();
            return String.format("#%08X", c);
        } catch (Throwable ignored) {
            return "?";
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
        applyTransparentNav(act);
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
