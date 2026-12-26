package com.hoverbar.app.apps.muse;

import android.graphics.Rect;

import com.hoverbar.app.Glass;

/**
 * Muse 对话框液态玻璃状态机（只 Muse 分类，不扩大到其它宿主）。
 *
 * 山口定准口径：对话框背景完全压透明、底下垫和 Dock 同一套 Kyant
 * 玻璃；挡住玻璃的页面底色层也只压透明，不动布局高度、不动内容
 * 位置、不靠改高度或铺底延伸。半透明时内容已能从对话框后面过去，
 * 说明压透明不会影响高度。
 *
 * 顺序写死，防假成功：
 *   1. 背景节点绘制时实测对话框矩形/原形状半径（MuseBarHook 钩
 *      X.39q.AEO），没实测到就不挂面板、保持原形状 40% 半透明；
 *   2. 控制器把玻璃面板垫到宿主 ComposeView 下面并推矩形/半径；
 *   3. 面板确认画出来（IsoOverlay 回报）后 panelActive=true，
 *      对话框外框背景与页面底色层才压到 0% 完全透明；
 *   4. 实测过期（离开聊天页/键盘收起后节点不再画）立刻回退
 *      40% 半透明并记警告，不拿半透明冒充液态玻璃。
 */
final class MuseComposerGlass {

    private MuseComposerGlass() {}

    interface Listener {
        void onMeasured(Rect rect, float[] radiiPx);
        void onStale(String why);
    }

    private static volatile Listener listener;
    private static volatile Rect rect;
    private static volatile float[] radiiPx;
    private static volatile Object outerShape;
    private static volatile String outerShapeClass = "";
    private static volatile String outerPath = "";
    private static volatile String outerColorDesc = "";
    private static volatile boolean panelPushed = false;
    private static volatile long lastMeasuredAt = 0L;
    private static volatile boolean panelActive = false;
    private static volatile int screenW = 0;
    private static volatile int screenH = 0;
    private static volatile float density = 1f;
    private static final java.util.Set<String> PRESSED_LAYERS =
            java.util.Collections.synchronizedSet(new java.util.HashSet<String>());

    static void setListener(Listener l) {
        listener = l;
        // 实测可能先于 underlay/监听就绪（对话框先画、Dock 后挂），
        // 静态页面节点不再重画时旧实测永远没人推，面板就一直没画。
        // 监听一挂上立刻重放新鲜实测。
        Rect r = rect;
        if (l != null && r != null && fresh()) {
            Glass.log("Muse:对话框玻璃监听挂上重放实测 矩形=" + r.left + ","
                    + r.top + "-" + r.right + "," + r.bottom);
            l.onMeasured(new Rect(r), radiiPx());
        } else if (l != null) {
            Glass.log("Muse:对话框玻璃监听已挂 等背景节点实测矩形");
        }
    }

    static void notePanelPushed(Rect local) {
        panelPushed = local != null && local.width() > 0 && local.height() > 0;
        if (panelPushed) {
            Glass.log("Muse:对话框玻璃面板已推给underlay 矩形=" + local.left
                    + "," + local.top + "-" + local.right + "," + local.bottom
                    + " 等面板画出回报");
        }
    }

    static boolean panelPushed() { return panelPushed; }

    static void noteScreen(int w, int h, float d) {
        if (w > 0) screenW = w;
        if (h > 0) screenH = h;
        if (d > 0f) density = d;
    }

    static int screenW() { return screenW; }
    static int screenH() { return screenH; }
    static float density() { return density; }
    static boolean panelActive() { return panelActive; }
    static Rect rect() { Rect r = rect; return r == null ? null : new Rect(r); }
    static float[] radiiPx() { float[] r = radiiPx; return r == null ? null : r.clone(); }
    static boolean isOuterShape(Object shape) {
        return isOuterShape(shape, null);
    }

    /**
     * 外框认领：只认同一对象会漏——Compose 重组时 Shape 常是新对象，
     * 节点实测的 shape 和背景工厂传进来的 shape 不是同一引用，
     * 外框就一直停在 40% 半透明盖住玻璃。同类 + 颜色一致也认。
     */
    static boolean isOuterShape(Object shape, String colorDesc) {
        if (shape == null) return false;
        if (shape == outerShape) return true;
        return shape.getClass().getName().equals(outerShapeClass)
                && colorDesc != null && colorDesc.equals(outerColorDesc);
    }

    /** 实测是否新鲜：节点还在画（聊天页对话框还在）才算。 */
    static boolean fresh() {
        return lastMeasuredAt > 0L
                && android.os.SystemClock.uptimeMillis() - lastMeasuredAt < 2500L;
    }

    /**
     * 背景节点实测回报。矩形/半径任一没定准（空矩形、半径全零且
     * 形状不是直角）就不挂面板，记警告回退半透明。
     */
    static void noteMeasured(Rect r, float[] radii, Object shape,
                             String path, String colorDesc, String outlineDesc) {
        try {
            if (r == null || r.width() <= 0 || r.height() <= 0) {
                Glass.warnOnce("muse-composer-rect",
                        "Muse:对话框玻璃矩形没实测到 回退原形状半透明 路径=" + path);
                return;
            }
            Rect prev = rect;
            boolean changed = prev == null || !prev.equals(r)
                    || !java.util.Arrays.equals(radiiPx, radii);
            rect = new Rect(r);
            radiiPx = radii == null ? null : radii.clone();
            outerShape = shape;
            outerShapeClass = shape == null ? "null" : shape.getClass().getName();
            outerPath = path;
            outerColorDesc = colorDesc == null ? "" : colorDesc;
            lastMeasuredAt = android.os.SystemClock.uptimeMillis();
            if (changed) {
                Glass.log("Muse:对话框实测 矩形=" + r.left + "," + r.top
                        + "-" + r.right + "," + r.bottom
                        + " 宽高=" + r.width() + "x" + r.height()
                        + " 半径px=" + radiiDesc(radii)
                        + " 形状类=" + outerShapeClass
                        + " 外框背景路径=" + path + " 颜色=" + colorDesc
                        + " outline=" + outlineDesc
                        + " 高度位置未改（只压透明不动布局）");
            }
            Listener l = listener;
            if (l != null) {
                l.onMeasured(new Rect(r), radii == null ? null : radii.clone());
            } else {
                Glass.warnOnce("muse-composer-no-listener",
                        "Muse:对话框矩形已实测但玻璃监听还没挂 矩形=" + r.left
                                + "," + r.top + "-" + r.right + "," + r.bottom
                                + " 监听挂上会重放");
            }
        } catch (Throwable t) {
            Glass.warnOnce("muse-composer-measure", "Muse:对话框实测回报失败 " + t);
        }
    }

    /** 面板确认画出来后才允许压 0% 透明；偏差由控制器核对后回报。 */
    static void notePanelDrawn(Rect panelRect) {
        Rect r = rect;
        if (r == null || panelRect == null) return;
        int dev = Math.max(
                Math.max(Math.abs(panelRect.left - r.left),
                        Math.abs(panelRect.top - r.top)),
                Math.max(Math.abs(panelRect.right - r.right),
                        Math.abs(panelRect.bottom - r.bottom)));
        if (dev != 0) {
            panelActive = false;
            Glass.warnOnce("muse-composer-panel-dev",
                    "Muse:对话框玻璃面板与对话框矩形偏差=" + dev
                            + "px 不压完全透明 回退原形状半透明");
            return;
        }
        if (!panelActive) {
            panelActive = true;
            Glass.log("Muse:对话框玻璃面板已垫在宿主下面并画出 面板矩形="
                    + panelRect.left + "," + panelRect.top + "-"
                    + panelRect.right + "," + panelRect.bottom
                    + " 偏差=0px 半径px=" + radiiDesc(radiiPx)
                    + " 现在起对话框外框与页面底色层压0%完全透明"
                    + " 文字按钮输入留在上面");
        }
    }

    /** 实测过期/离开聊天页：回退半透明，页面底色下轮 compose 自动恢复。 */
    static void noteStale(String why) {
        if (!panelActive && rect == null) return;
        panelActive = false;
        panelPushed = false;
        rect = null;
        radiiPx = null;
        outerShape = null;
        PRESSED_LAYERS.clear();
        Glass.warnOnce("muse-composer-stale-" + why,
                "Muse:对话框玻璃回退原形状半透明 原因=" + why
                        + " 页面底色恢复原样 高度位置未改");
        Listener l = listener;
        if (l != null) l.onStale(why);
    }

    /** 压透明的层登记：每种层只记一行，证明压的是哪几层。 */
    static void notePressedLayer(String layerDesc) {
        if (PRESSED_LAYERS.add(layerDesc) && PRESSED_LAYERS.size() <= 24) {
            Glass.log("Muse:压完全透明层 " + layerDesc
                    + "（只压透明 高度位置未改）");
        }
    }

    static String radiiDesc(float[] radii) {
        if (radii == null) return "没定准";
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < radii.length; i++) {
            if (i > 0) sb.append(',');
            sb.append(Math.round(radii[i]));
        }
        return sb.append(']').toString();
    }
}
