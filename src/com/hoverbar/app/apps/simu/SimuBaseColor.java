package com.hoverbar.app.apps.simu;

import android.graphics.Color;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import com.hoverbar.app.Glass;
import com.hoverbar.app.UnifiedDock;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * 丝目底栏底色/卡片位置/采样（2026-12-26 用户真机三条）：
 * 导航栏底色没去除；首页卡片回原生位置；动态和我的被当视频区采样。
 *
 * <p>官方包 5.18.0 主布局（activity_main.xml）结构：根 FrameLayout#rootView
 * 无背景；内容 FrameLayout#container 全屏但 layout_marginBottom=55dp
 * （给原生栏留位）；原生栏 LinearLayout#layoutTabs 55dp、背景
 * @color/mainTabBg 贴底。统一机制铺底会把 container 下边距改成负值
 * 拉到物理屏底，首页卡片被拉伸/下移，不在原生位置；导航栏透明只在
 * 挂载时压一次，宿主切页写回后没人复查；动态/我的页有视频面，
 * painter 采样把视频面画成黑块，玻璃像视频区采样一样发黑。
 *
 * <p>本家做法（只动丝目）：Dock 位置全宿主统一。底色按旧版生效
 * 路子（旧日志实证：内容链停在可见区底、屏底导航栏那截宿主不画，
 * 浅色页透深色窗口底 #100e1c）：祖先链一路拉满到 decor（content
 * 上面那层留的导航栏内边距也要清，只清 content 以下清不到，上一版
 * 就断在这里），content 导航栏 inset 归零（宿主顶掉就重装，认监听器
 * 身份），宿主内容自己铺到物理屏底；container 下边距归零、下内边距
 * 补回 55dp（卡片原生位置不变），container 背景只认实测来源——页根
 * 背景、页根里整页背景层、都没有才用窗口底实测色，不按系统深浅猜
 * 纯色（猜的白/黑条就是用户看到的底色），也不读自己上一页刷的色；
 * 清祖先背景并登记拦截写回；重压导航栏透明。采样垫色只垫动态/我的
 * （视频面黑洞），首页不垫——全页垫色时首页滑卡 Dock 上边缘带颜色。
 * 只看栏的父层、直接兄弟、页根直接子层和格子标签，不扫页面。
 * 每页实测一行日志（格/标签/导航栏色/内容链各层底/decor高/可见区底/
 * 背景来源/垫色），说真话。
 *
 * <p>首页卡片与底色分开（2026-12-26 用户：把首页的卡片和底色区分
 * 好）：首页是整屏卡片，页根直接子层里覆盖整页带背景的那层就是卡片
 * 层本身，上一版把它当「整页背景层」复制到 container 当底色，卡片
 * 底色刷满屏底、卡片边界和底色混成一层；整个 container 一起垫
 * 55dp，卡片底还进 Dock 后面。旧版实证的区分法：背景层铺满屏底、
 * 只抬卡片层。首页改：底色只认页根背景/窗口底实测色，绝不认整页
 * 子层（那是卡片）；container 下内边距归零让页面根/背景层铺满物理
 * 屏底；卡片层单独加下边距，卡片底停在 Dock 上沿上方 4dp（锚底
 * 按钮行在卡片层里跟着走），Dock 后面只透页面底色。切走首页/拆除
 * 还原卡片层原下边距。其它格口径不变。
 */
public final class SimuBaseColor {

    private SimuBaseColor() {}

    private static final class State {
        int generation;
        String bgSource = "?";
        int bgColor;
        int fillColor;
        String cardDesc = "非首页";
        int cardBottom = -1;
        int cardTarget = -1;
    }

    /** 页面背景实测结果：drawable 优先，color 是垫色/纯色兜底，source 进日志。 */
    private static final class PageBg {
        android.graphics.drawable.Drawable drawable;
        int color;
        String source = "无";
    }

    private static final Map<View, State> STATES =
            Collections.synchronizedMap(new WeakHashMap<View, State>());

    /** 首页卡片层原下边距记账（切走首页/拆除还原，防串格）。 */
    private static final Map<View, Integer> CARD_ORIG_MARGIN =
            Collections.synchronizedMap(new WeakHashMap<View, Integer>());
    /** 首页卡片层原高度记账（边距不生效时改高度让位，拆除还原）。 */
    private static final Map<View, Integer> CARD_ORIG_HEIGHT =
            Collections.synchronizedMap(new WeakHashMap<View, Integer>());
    /** 当前被抬的卡片层（每栏一份，换层先还原旧层）。 */
    private static final Map<View, View> CARD_OF_BAR =
            Collections.synchronizedMap(new WeakHashMap<View, View>());

    /** 切页（或挂载验真通过）后调用：有界逐帧复查，帧数用完就停。 */
    public static void onSelectedChanged(View bar, ViewGroup decor, int selected) {
        if (bar == null || decor == null) return;
        State st = STATES.get(bar);
        if (st == null) {
            st = new State();
            STATES.put(bar, st);
        }
        final State state = st;
        final int gen = ++state.generation;
        recheck(bar, decor, selected, state, gen, selected == 0 ? 180 : 60);
    }

    /** 自家导航 inset 监听器（认身份，宿主顶掉就重装）。 */
    private static View.OnApplyWindowInsetsListener navInsetListener;

    /**
     * content 的导航栏下内边距归零：宿主算内容高度时减掉导航栏那条，
     * 屏底永远留一条谁也画不到的带，Dock 后面透出的就是它（底色）。
     * 归零后宿主内容自己铺到物理屏底。只动 navigationBars 一种，
     * 状态栏/刘海/输入法不碰。宿主之后给 content 装自己的监听器会
     * 顶掉自家的，逐帧复查时认身份、不是自家的就重装。
     */
    private static void ensureNavInsetZero(ViewGroup decor) {
        try {
            View content = decor.findViewById(android.R.id.content);
            if (content == null) return;
            if (navInsetListener == null) {
                navInsetListener = new View.OnApplyWindowInsetsListener() {
                    @Override
                    public android.view.WindowInsets onApplyWindowInsets(
                            View v, android.view.WindowInsets insets) {
                        try {
                            if (android.os.Build.VERSION.SDK_INT >= 30) {
                                int nav = android.view.WindowInsets.Type.navigationBars();
                                android.graphics.Insets in = insets.getInsets(nav);
                                android.graphics.Insets zero =
                                        android.graphics.Insets.of(in.left, in.top, in.right, 0);
                                return new android.view.WindowInsets.Builder(insets)
                                        .setInsets(nav, zero)
                                        .setInsetsIgnoringVisibility(nav, zero)
                                        .build();
                            }
                        } catch (Throwable ignored) {
                        }
                        return insets;
                    }
                };
            }
            if (currentInsetListener(content) != navInsetListener) {
                content.setOnApplyWindowInsetsListener(navInsetListener);
                content.requestApplyInsets();
            }
        } catch (Throwable ignored) {
        }
    }

    /** 读 View 当前的 inset 监听器认身份（反射 mListenerInfo，读不到返回 null）。 */
    private static Object currentInsetListener(View v) {
        try {
            java.lang.reflect.Field f = View.class.getDeclaredField("mListenerInfo");
            f.setAccessible(true);
            Object info = f.get(v);
            if (info == null) return null;
            java.lang.reflect.Field lf =
                    info.getClass().getDeclaredField("mOnApplyWindowInsetsListener");
            lf.setAccessible(true);
            return lf.get(info);
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static void onTeardown(View bar) {
        State st = STATES.remove(bar);
        if (st != null) st.generation++;
        restoreCardMargin(bar);
        UnifiedDock.setBackdropSuppressedExternal(bar, false);
        UnifiedDock.setPaintFillExternal(bar, 0);
    }

    private static void recheck(View bar, ViewGroup decor, int selected,
                                State state, int gen, int framesLeft) {
        if (gen != state.generation || !bar.isAttachedToWindow()) return;
        apply(bar, decor, selected, state);
        if (framesLeft <= 1) {
            logTruth(bar, decor, selected, state);
            return;
        }
        decor.postOnAnimation(() ->
                recheck(bar, decor, selected, state, gen, framesLeft - 1));
    }

    private static void apply(View bar, ViewGroup decor, int selected, State state) {
        try {
            float density = bar.getResources().getDisplayMetrics().density;
            int barH = (int) (55 * density);
            // 底色根因：窗口链在 content 上面那层留导航栏内边距，内容链
            // 短一截，屏底那条透窗口深色底。inset 归零 + 祖先链一路拉满
            // 到 decor，宿主内容自己铺到物理屏底。
            ensureNavInsetZero(decor);
            if (decor.getPaddingBottom() > 0) {
                UnifiedDock.clearBottomPaddingExternal(bar, decor,
                        (int) (120 * density));
            }
            View container = containerOf(bar);
            boolean home = selected == 0;
            PageBg bg = resolvePageBg(container, decor, home);
            state.bgSource = bg.source;
            state.bgColor = bg.color;
            if (container != null) {
                if (home) {
                    // 首页区分卡片/底色：container 不再整层垫 55dp，
                    // 下内边距归零，页面根/背景层铺满物理屏底，底色
                    // 只认页根/窗口底（bg 已按首页口径解析，整页卡片
                    // 层不算底色来源）；卡片层下面单独让位。
                    if (bg.drawable != null) {
                        UnifiedDock.paveContentWithPaddingExternal(bar, container, 0, 0);
                        UnifiedDock.setBgDrawableExternal(bar, container, bg.drawable);
                    } else {
                        UnifiedDock.paveContentWithPaddingExternal(bar, container, 0, bg.color);
                    }
                    liftHomeCard(bar, container, decor, state);
                } else {
                    restoreCardMargin(bar);
                    state.cardDesc = "非首页";
                    state.cardBottom = -1;
                    state.cardTarget = -1;
                    // 其它格：container 伸到屏底、下内边距补回 55dp，
                    // 子页面高度不变。背景只认实测来源（页根/整页
                    // 背景层/窗口底），不猜纯色、不读上一页刷的色。
                    if (bg.drawable != null) {
                        UnifiedDock.paveContentWithPaddingExternal(bar, container, barH, 0);
                        UnifiedDock.setBgDrawableExternal(bar, container, bg.drawable);
                    } else {
                        UnifiedDock.paveContentWithPaddingExternal(bar, container, barH, bg.color);
                    }
                }
            }
            // 祖先链拉满：rootView/content 以及 content 上面那层都算，
            // 一路到 decor 为止（上一版在 content 就停，上面那层导航栏
            // 内边距没清，内容链还是短一截）。只拉整屏级的大层。
            Object po = bar.getParent();
            int hops = 0;
            while (po instanceof ViewGroup && po != decor && hops++ < 8) {
                ViewGroup a = (ViewGroup) po;
                Object parent = a.getParent();
                int parentH = parent instanceof View ? ((View) parent).getHeight() : 0;
                if (parentH > 0 && a.getHeight() > parentH * 0.5f
                        && (a.getTop() + a.getHeight() < parentH - 2
                                || a.getPaddingBottom() > 0)) {
                    UnifiedDock.stretchToParentBottomExternal(bar, a);
                }
                if (a.getBackground() != null && a != container) {
                    UnifiedDock.clearBgExternal(bar, a);
                }
                po = parent;
            }
            UnifiedDock.reapplyTransparentNavExternal(bar);
            // 模糊不能停（停采玻璃没模糊透画面）。采样垫色只垫动态/我的：
            // 那两页视频面画进采样层是黑洞，先垫实测页面底色玻璃不发黑；
            // 首页不垫，全页垫色时滑卡 Dock 上边缘带垫色（用户真机）。
            String label = cellLabel(bar, selected);
            boolean videoPage = "动态".equals(label) || "我的".equals(label);
            state.fillColor = videoPage ? bg.color : 0;
            UnifiedDock.setBackdropSuppressedExternal(bar, false);
            UnifiedDock.setPaintFillExternal(bar, state.fillColor);
        } catch (Throwable ignored) {}
    }


    /**
     * 首页卡片层单独让位：背景层已铺满屏底（container 内边距归零），
     * 只给卡片层加下边距，卡片底停 Dock 上沿上方 4dp，Dock 后面只
     * 透页面底色，卡片和底色分开。认不到卡片层就明说（日志警告），
     * 不拿整页层冒充。原下边距记账，切走/拆除还原。
     */
    private static void liftHomeCard(View bar, View container,
                                     ViewGroup decor, State state) {
        try {
            float density = bar.getResources().getDisplayMetrics().density;
            View pageRoot = largestVisibleChild(container, decor.getWidth(),
                    decor.getHeight());
            View card = pageRoot instanceof ViewGroup
                    ? findCardLayer((ViewGroup) pageRoot, decor.getWidth(),
                            decor.getHeight())
                    : null;
            if (card == null
                    || !(card.getLayoutParams()
                            instanceof ViewGroup.MarginLayoutParams)) {
                restoreCardMargin(bar);
                state.cardDesc = "没认到";
                state.cardBottom = -1;
                state.cardTarget = -1;
                return;
            }
            View prev = CARD_OF_BAR.get(bar);
            if (prev != null && prev != card) restoreCardMargin(bar);
            CARD_OF_BAR.put(bar, card);
            ViewGroup.MarginLayoutParams mlp =
                    (ViewGroup.MarginLayoutParams) card.getLayoutParams();
            if (!CARD_ORIG_MARGIN.containsKey(card)) {
                CARD_ORIG_MARGIN.put(card, mlp.bottomMargin);
            }
            int orig = CARD_ORIG_MARGIN.get(card);
            android.graphics.Rect visible = new android.graphics.Rect();
            decor.getWindowVisibleDisplayFrame(visible);
            int visibleBottom = visible.bottom > 0
                    ? visible.bottom : decor.getHeight();
            // Dock 上沿 = 可见区底 - 离底8dp - 高64dp，卡片底停它上方4dp。
            int target = visibleBottom - (int) ((8 + 64 + 4) * density);
            int curBottom = windowBottom(card);
            // 当前底含自家已加的边距，还原成原边距下的自然底再算缺口，
            // 逐帧复查不叠加。
            int naturalBottom = curBottom + (mlp.bottomMargin - orig);
            int need = naturalBottom - target;
            if (need > (int) (220 * density)) {
                // 缺口大得不像卡片让位，多半认错层，不硬抬。
                state.cardDesc = card.getClass().getSimpleName() + "(缺口过大不抬)";
                state.cardBottom = curBottom;
                state.cardTarget = target;
                return;
            }
            int want = orig + Math.max(0, need);
            if (!CARD_ORIG_HEIGHT.containsKey(card)) {
                CARD_ORIG_HEIGHT.put(card, mlp.height);
            }
            int origH = CARD_ORIG_HEIGHT.get(card);
            // 真机日志（0.2.152）：下边距设到 96dp、60 帧后卡片底仍
            // 2772 没动，父层不吃这个边距。边距已设满仍贴屏底时改
            // 高度让位：顶不动、底停目标位，原高度记账还原。
            boolean marginDead = need > 0 && mlp.bottomMargin >= want
                    && curBottom > target + 2;
            if (marginDead && card.getHeight() > need) {
                int wantH = card.getHeight() - (curBottom - target);
                if (mlp.height != wantH) {
                    mlp.height = wantH;
                    card.setLayoutParams(mlp);
                }
            } else if (mlp.bottomMargin != want) {
                mlp.bottomMargin = want;
                card.setLayoutParams(mlp);
            }
            Object parent = card.getParent();
            state.cardDesc = card.getClass().getSimpleName()
                    + " 下边距=" + Math.round(want / density) + "dp"
                    + " 父层=" + (parent == null ? "无"
                            : parent.getClass().getSimpleName())
                    + " 原高=" + origH + " 现高=" + mlp.height;
            state.cardBottom = windowBottom(card);
            state.cardTarget = target;
        } catch (Throwable ignored) {}
    }

    /** 还原被抬卡片层的原下边距（切走首页/换层/拆除）。 */
    private static void restoreCardMargin(View bar) {
        try {
            View card = CARD_OF_BAR.remove(bar);
            if (card == null) return;
            Integer orig = CARD_ORIG_MARGIN.remove(card);
            Integer origH = CARD_ORIG_HEIGHT.remove(card);
            if ((orig != null || origH != null)
                    && card.getLayoutParams()
                            instanceof ViewGroup.MarginLayoutParams) {
                ViewGroup.MarginLayoutParams mlp =
                        (ViewGroup.MarginLayoutParams) card.getLayoutParams();
                boolean changed = false;
                if (orig != null && mlp.bottomMargin != orig) {
                    mlp.bottomMargin = orig;
                    changed = true;
                }
                if (origH != null && mlp.height != origH) {
                    mlp.height = origH;
                    changed = true;
                }
                if (changed) card.setLayoutParams(mlp);
            }
        } catch (Throwable ignored) {}
    }

    /** 页面根：container 里整宽够高的最大可见子层（跳过小浮层）。 */
    private static View largestVisibleChild(View container, int rootW,
                                            int rootH) {
        if (!(container instanceof ViewGroup)) return null;
        ViewGroup g = (ViewGroup) container;
        View best = null;
        int bestArea = 0;
        for (int i = 0; i < g.getChildCount(); i++) {
            View c = g.getChildAt(i);
            if (c == null || c.getVisibility() != View.VISIBLE) continue;
            if (c.getWidth() < rootW * 0.8f
                    || c.getHeight() < rootH * 0.5f) continue;
            int area = c.getWidth() * c.getHeight();
            if (area > bestArea) {
                bestArea = area;
                best = c;
            }
        }
        return best;
    }

    /**
     * 首页卡片层：页根里整宽、够高、底边贴页根底的子层；背景层通常
     * 铺满整页，卡片层是其中底边贴底的最小一层。直接子层找不到就
     * 往最大子层里再找，最多三层，不扫页面（旧版实证认法）。
     */
    private static View findCardLayer(ViewGroup pageRoot, int rootW,
                                      int rootH) {
        ViewGroup level = pageRoot;
        for (int depth = 0; depth < 3 && level != null; depth++) {
            View best = null;
            int bestArea = Integer.MAX_VALUE;
            View largest = null;
            int largestArea = 0;
            for (int i = 0; i < level.getChildCount(); i++) {
                View c = level.getChildAt(i);
                if (c == null || c.getVisibility() != View.VISIBLE) continue;
                int w = c.getWidth();
                int h = c.getHeight();
                if (w < rootW * 0.8f || h < rootH * 0.4f) continue;
                int area = w * h;
                if (area > largestArea) {
                    largestArea = area;
                    largest = c;
                }
                int bottomGap = (level.getTop() + level.getHeight())
                        - (c.getTop() + h);
                if (bottomGap <= rootH * 0.05f && area < bestArea) {
                    bestArea = area;
                    best = c;
                }
            }
            if (best != null && best != largest) return best;
            if (best != null && depth == 2) return best;
            level = largest instanceof ViewGroup ? (ViewGroup) largest : null;
            if (best != null && level == null) return best;
        }
        return null;
    }

    private static int windowBottom(View v) {
        int[] loc = new int[2];
        v.getLocationInWindow(loc);
        return loc[1] + v.getHeight();
    }

    /** 内容层 container：栏的最大直接兄弟。 */
    private static View containerOf(View bar) {
        Object po = bar.getParent();
        if (!(po instanceof ViewGroup)) return null;
        ViewGroup root = (ViewGroup) po;
        View best = null;
        for (int i = 0; i < root.getChildCount(); i++) {
            View c = root.getChildAt(i);
            if (c == null || c == bar || c.getVisibility() != View.VISIBLE) continue;
            if (best == null || c.getHeight() > best.getHeight()) best = c;
        }
        return best;
    }

    /**
     * 页面背景实测来源，依次认：页根自己的背景 → 页根里整页背景层
     * （直接子层、覆盖九成宽八成五高、带背景）→ 窗口底实测色。
     * 不按系统深浅猜纯色（丝目是深色应用，系统浅色时猜白条就是
     * 用户看到的底色），不读 container 自己上一页刷的色（串页）。
     */
    private static PageBg resolvePageBg(View container, ViewGroup decor,
                                        boolean home) {
        PageBg out = new PageBg();
        out.color = windowBgColor(decor);
        try {
            View pageRoot = pageRootOf(container);
            if (pageRoot != null && pageRoot.getBackground() != null) {
                out.drawable = copyForContainer(container, pageRoot.getBackground());
                int c = solidBg(pageRoot);
                if (c != 0) out.color = c;
                out.source = "页根背景";
                return out;
            }
            // 首页整页子层就是卡片层本身，拿它当底色复制到 container
            // 会把卡片底色刷满屏底、卡片和底色混成一层，首页跳过这
            // 一来源，只认页根背景/窗口底。
            if (!home && pageRoot instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) pageRoot;
                View best = null;
                int bestArea = 0;
                for (int i = 0; i < g.getChildCount(); i++) {
                    View c = g.getChildAt(i);
                    if (c == null || c.getVisibility() != View.VISIBLE) continue;
                    if (c.getBackground() == null) continue;
                    if (pageRoot.getWidth() > 0
                            && c.getWidth() < pageRoot.getWidth() * 0.9f) continue;
                    if (pageRoot.getHeight() > 0
                            && c.getHeight() < pageRoot.getHeight() * 0.85f) continue;
                    int area = c.getWidth() * c.getHeight();
                    if (area > bestArea) {
                        bestArea = area;
                        best = c;
                    }
                }
                if (best != null) {
                    out.drawable = copyForContainer(container, best.getBackground());
                    int c = solidBg(best);
                    if (c != 0) out.color = c;
                    out.source = "整页背景层";
                    return out;
                }
            }
        } catch (Throwable ignored) {}
        out.source = out.color != 0 ? "窗口底" : "无";
        return out;
    }

    /** 当前页根：container 最上面一层可见子层（fragment 根）。 */
    private static View pageRootOf(View container) {
        if (!(container instanceof ViewGroup)) return null;
        ViewGroup g = (ViewGroup) container;
        for (int i = g.getChildCount() - 1; i >= 0; i--) {
            View c = g.getChildAt(i);
            if (c != null && c.getVisibility() == View.VISIBLE) return c;
        }
        return null;
    }

    /**
     * 背景 drawable 复制一份给 container 延伸到 Dock 后面（渐变/图片
     * 原样）。container 已是这份复制就不重复换（防闪、防逐帧换背景）。
     */
    private static android.graphics.drawable.Drawable copyForContainer(
            View container, android.graphics.drawable.Drawable bg) {
        if (bg == null) return null;
        android.graphics.drawable.Drawable cur =
                container == null ? null : container.getBackground();
        if (cur != null && cur != bg && cur.getConstantState() != null
                && cur.getConstantState() == bg.getConstantState()) {
            return cur;
        }
        android.graphics.drawable.Drawable copy =
                bg.getConstantState() == null ? bg
                        : bg.getConstantState().newDrawable();
        return copy.mutate();
    }

    /** 窗口底实测色：decor 背景纯色（主题 windowBackground），取不到 0。 */
    private static int windowBgColor(ViewGroup decor) {
        try {
            return solidBg(decor);
        } catch (Throwable ignored) {
            return 0;
        }
    }

    private static int solidBg(View v) {
        android.graphics.drawable.Drawable bg = v.getBackground();
        if (bg instanceof android.graphics.drawable.ColorDrawable) {
            int c = ((android.graphics.drawable.ColorDrawable) bg).getColor();
            if (Color.alpha(c) > 200) return c;
        }
        return 0;
    }

    /** 选中格标签：只看底栏直接子格内的 TextView，不扫页面。 */
    private static String cellLabel(View bar, int selected) {
        if (!(bar instanceof ViewGroup)) return "";
        ViewGroup g = (ViewGroup) bar;
        int idx = 0;
        for (int i = 0; i < g.getChildCount(); i++) {
            View c = g.getChildAt(i);
            if (c == null || c.getVisibility() == View.GONE) continue;
            if (idx++ != selected) continue;
            return firstText(c, 0);
        }
        return "";
    }

    private static String firstText(View v, int depth) {
        if (v == null || depth > 3) return "";
        if (v instanceof TextView) {
            CharSequence cs = ((TextView) v).getText();
            if (cs != null && cs.length() > 0) return cs.toString().trim();
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                String t = firstText(g.getChildAt(i), depth + 1);
                if (!t.isEmpty()) return t;
            }
        }
        return "";
    }

    /** 内容层（container）：栏的最大直接兄弟的下边距实测。 */
    private static int containerBottomMargin(View bar) {
        Object po = bar.getParent();
        if (!(po instanceof ViewGroup)) return -1;
        ViewGroup root = (ViewGroup) po;
        View best = null;
        for (int i = 0; i < root.getChildCount(); i++) {
            View c = root.getChildAt(i);
            if (c == null || c == bar || c.getVisibility() != View.VISIBLE) continue;
            if (best == null || c.getHeight() > best.getHeight()) best = c;
        }
        if (best == null) return -1;
        ViewGroup.LayoutParams lp = best.getLayoutParams();
        if (lp instanceof ViewGroup.MarginLayoutParams) {
            return ((ViewGroup.MarginLayoutParams) lp).bottomMargin;
        }
        return -1;
    }

    /** 每页实测一行：只报量到的数，没铺满/导航栏没透明就明说。 */
    private static void logTruth(View bar, ViewGroup decor, int selected, State state) {
        try {
            int nav = UnifiedDock.reapplyTransparentNavExternal(bar);
            String label = cellLabel(bar, selected);
            int margin = containerBottomMargin(bar);
            View container = containerOf(bar);
            int pad = container == null ? -1 : container.getPaddingBottom();
            float density = bar.getResources().getDisplayMetrics().density;
            int containerBottom = bottomInDecor(container, decor);
            int rootBottom = bar.getParent() instanceof View
                    ? bottomInDecor((View) bar.getParent(), decor) : -1;
            View content = decor.findViewById(android.R.id.content);
            int contentBottom = bottomInDecor(content, decor);
            int screenH = decor.getHeight();
            android.graphics.Rect visible = new android.graphics.Rect();
            decor.getWindowVisibleDisplayFrame(visible);
            int navInset = 0;
            if (android.os.Build.VERSION.SDK_INT >= 30
                    && decor.getRootWindowInsets() != null) {
                navInset = decor.getRootWindowInsets()
                        .getInsets(android.view.WindowInsets.Type.navigationBars())
                        .bottom;
            }
            boolean paved = containerBottom >= 0
                    && screenH - containerBottom <= 2 * density;
            // decor 本身没到物理屏底时，内容底=decor高也是假铺满，明说。
            boolean decorPhysical = navInset <= 0
                    || screenH > visible.bottom + navInset / 2;
            String detail = "格=" + selected
                    + " 标签=" + (label.isEmpty() ? "?" : label)
                    + " 导航栏=" + (nav == Color.TRANSPARENT ? "透明"
                            : "未透明(0x" + Integer.toHexString(nav) + ")")
                    + " container底=" + containerBottom + "/" + screenH
                    + " root底=" + rootBottom
                    + " content底=" + contentBottom
                    + " 可见区底=" + visible.bottom
                    + " 导航inset=" + navInset
                    + " 内容下边距=" + Math.round(margin / density) + "dp"
                    + " 内容下内边距=" + Math.round(pad / density) + "dp"
                    + " 背景来源=" + state.bgSource
                    + " 背景色=0x" + Integer.toHexString(state.bgColor)
                    + " 采样垫色=" + (state.fillColor == 0 ? "不垫"
                            : "0x" + Integer.toHexString(state.fillColor))
                    + " 首页卡片层=" + state.cardDesc
                    + " 卡片底=" + state.cardBottom
                    + " 卡片目标底=" + state.cardTarget
                    + " 停采=否";
            boolean cardOk = selected != 0
                    || (state.cardBottom >= 0 && state.cardTarget >= 0
                            && state.cardBottom <= state.cardTarget + 2 * density);
            if (nav == Color.TRANSPARENT && paved && decorPhysical && cardOk) {
                Glass.log("丝目:底色复查 " + detail);
            } else {
                Glass.warn("丝目:底色复查没去净 " + detail
                        + (decorPhysical ? "" : " decor没到物理屏底"));
            }
        } catch (Throwable ignored) {}
    }

    /** 一层底边在 decor 坐标里的实测位置，量不到 -1。 */
    private static int bottomInDecor(View v, ViewGroup decor) {
        if (v == null) return -1;
        int[] loc = new int[2];
        v.getLocationInWindow(loc);
        int[] dloc = new int[2];
        decor.getLocationInWindow(dloc);
        return loc[1] - dloc[1] + v.getHeight();
    }
}
