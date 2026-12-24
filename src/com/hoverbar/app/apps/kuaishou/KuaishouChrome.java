package com.hoverbar.app.apps.kuaishou;

import android.app.Activity;
import android.graphics.Typeface;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.TextView;

import com.hoverbar.app.Glass;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.WeakHashMap;

/**
 * 快手页面规则（用户真机反馈，0.2.28 四处仍不生效后重做）：
 *
 * 1. 选中态：打开内容是「精选」、Dock 选中画在「首页」。旧探针逐格取
 *    第一个 TextView 的颜色——格子里先撞到的可能是角标/占位文字，
 *    取不到 3 格就恒 -1、平台兜底恒 0。改京东同法：全底栏按标签名
 *    （首页/精选/发现/消息/我）收集颜色+粗体+字号，品牌橙/离群色/
 *    亮度（含 alpha）/唯一粗体/字号离群任一认；失败也打诊断行。
 * 2. 频道底色：精选/商城底色没去。旧法是抖音频道法的窄判据拷贝
 *    （BFS 1600、宽≥90%、高≥50%、gap 24~160dp、清带高 20~120 且
 *    有文字/可点就放过），抖音那边已证没命中并放宽——这里同步放宽版：
 *    深搜+屏外剪枝预算 9000、宽≥80%、高≥35%、gap 12~220dp、
 *    贴底 padding 裁切类、清带高 12~160 gap -16~24 且只有「可点+有
 *    文字」的真底栏保留；顶栏裁剪保留（releaseBottomClip 同抖音）。
 *    零命中也打近失诊断行。
 * 3. 控件抬高（2026-12-18 用户定：精选不要抬高了，精选分支不进
 *    liftControls、已抬的还原原生位；其它频道照常）：旧判据把祖先含 ViewPager/RecyclerView
 *    的控件全排除——视频页控件恰恰住在 pager（ViewPager2 本身就是
 *    RecyclerView）里，恒不命中。改：整屏量级的 RecyclerView 按
 *    pager 看待不排除；rawBottom 改单次实测（当前底边−自身
 *    translationY），删记账 prev 防棘轮叠加（拼多多/贴吧同坑）；
 *    成组加纵向相邻条件防带抬过高；零命中打诊断行。
 *    后续：候选窗 80dp 截断右侧竖列、只有最下几个被抬撞进上半截
 *    （截图分享/收藏重叠），窗放宽 440dp 整列同组同量，80dp 以上
 *    只认窄控件；还原只认自己写的 translationY，宿主重置过不下推。
 * 4. 展开抽屉：左右上角展开 Dock 没收。旧判据深度≤3/预算400/
 *    高>50%/顶边≤25%，右上角菜单多半是顶部下拉面板（高不够 50%）
 *    或层级更深。放宽：深度 5、预算 1500、宽 25%~96%，侧抽屉
 *    （高>45%）与顶部菜单（顶边≤18%、高 28%~92%、贴边、含文字/
 *    可点内容）两类都认；整宽 feed/Pager/含底栏层不认。
 * 另：scan 不再因 bar 坐标/高度异常整轮放弃（京东同坑），dockTop
 * 走实际定位公式，bar 异常用 56dp 兜底。
 * 2026-12-17 商城 Dock 闪现+底色（日志 17:31 上传无快手段、
 * 反馈 17:57，属代码推断）：抽屉判据此前放宽到宽 98%+全高
 * 不因 pager 排除，商城分类栏/频道内容层被认成抽屉、强信号
 * 当帧收 Dock，几何一变又回来，商城和其它页面都闪。收紧：
 * 宽上限 92%、必须叠在先行兄弟层之上（浮层 vs 并排布局）、
 * 同一候选持续 100ms 才确认。商城底色：带层只在有底色时
 * 登记守卫，宿主写回后要等扫描才摘；改 guardBackground
 * 预登记（当下无底色也登记）逐帧同帧摘，带高上限 280dp。
 */
public final class KuaishouChrome {

    private KuaishouChrome() {}

    private static final class State {
        final WeakHashMap<View, Float> lifted = new WeakHashMap<View, Float>();
        boolean layoutHooked;
        boolean preDrawHooked;
        long lastScanAt;
        String bandSig = "";
        String liftSig = "";
        String scanSig = "";
        String stripSig = "";
        final WeakHashMap<View, Float> stripLifted = new WeakHashMap<View, Float>();
        // 装着底栏的整宽包装层（日志 ConstraintLayout 1280x248）：宿主切频道
        // 就把底色写回来，200ms 轮询摘一次 = 底色闪、Dock 忽隐忽现。
        // 登记后绘制前每帧摘，画出来之前就是干净的。
        final WeakHashMap<View, Boolean> bandWrappers = new WeakHashMap<View, Boolean>();
        String videoStretchSig;
        String imageStretchSig;
        // 延伸打架熔断：同一容器扩了又被宿主写回，4 趟停手 30 秒
        // （番茄同法），不然逐趟 requestLayout 把页面抖闪。
        final WeakHashMap<View, long[]> expandFight = new WeakHashMap<View, long[]>();
        String navFixSig = "";
        // 频道延伸动过的层（高度/边距/父 padding/clip）：评论区打开时
        // 按原值还原恢复原生，关掉后扫描重新延伸。clip 原值单独记。
        final WeakHashMap<View, Boolean> extended = new WeakHashMap<View, Boolean>();
        final WeakHashMap<View, Boolean> clipOrig = new WeakHashMap<View, Boolean>();
        boolean commentNative;
        /** 商城列表尾部安全内边距（新法，见 clearChannelBand 商城段）。 */
        View mallTailView;
        int mallTailOrigPad;
        boolean mallTailOrigClip;
        int mallTailApplied = -1;
        String mallTailSig = "";
        /** 商城回顶钮布局边距原值（bottomMargin 抬法记账）。 */
        final WeakHashMap<View, Integer> mallTopMarginOrig =
                new WeakHashMap<View, Integer>();
        String mallTopSig = "";
    }

    /** 商城尾距容器登记表：控制器通用归零查这里豁免，不再守卫对抗。 */
    private static final WeakHashMap<View, Boolean> MALL_TAIL =
            new WeakHashMap<View, Boolean>();

    public static boolean isMallTail(View v) {
        return v != null && MALL_TAIL.containsKey(v);
    }

    private static final WeakHashMap<Activity, State> STATES =
            new WeakHashMap<Activity, State>();
    private static String probeSig = "";
    private static ViewGroup probeBar;
    private static int probeCache = -1;
    private static long probeCacheAt;
    private static String drawerSig = "";
    // 抽屉确认迟滞：同一候选（类名+几何签名）持续 ≥100ms 才认。
    // 0.2.37 信号 tick 最小间隔 50ms、抽屉又是强信号当帧收，
    // 滚动/转场里一闪而过的几何命中直接把 Dock 打掉、下一拍
    // 又回来——商城和其它页面的 Dock 闪现就是这一类。
    private static String drawerCandSig = "";
    /** 评论面板锁存：确认开后，证据消失须持续 ≥500ms 才释放。 */
    private static boolean commentLatched;
    private static long commentAbsentSince;
    private static String commentLatchSig = "";
    private static long drawerCandSince;

    // ------------------------------------------------------------ 选中探针

    /** 显示格序 首页/精选/消息/我；原生第二格叫「发现」时映射到精选位。 */
    private static final String[][] TAB_NAMES = {
            {"首页"}, {"精选", "发现"}, {"消息"}, {"我", "我的"}};

    /** 按底栏标签名收集颜色/粗体/字号认选中格；认不出 -1，失败也打诊断。 */
    public static int probeSelected(ViewGroup bar) {
        // 收起探针每次按下/刷新都会问，60ms 内复用上次结果，别反复扫树。
        // 缓存不能长：点击后胶囊已滑到新格，探针还报旧选中 300ms，
        // 旧格实心橙 + 新格胶囊高亮同时在 = 用户报的选中重影。
        long now = android.os.SystemClock.uptimeMillis();
        if (bar != null && bar == probeBar && now - probeCacheAt < 60L) {
            return probeCache;
        }
        int result = probeSelectedFresh(bar);
        probeBar = bar;
        probeCache = result;
        probeCacheAt = now;
        return result;
    }

    private static int probeSelectedFresh(ViewGroup bar) {
        int n = TAB_NAMES.length;
        int[] colors = new int[n];
        boolean[] found = new boolean[n];
        boolean[] bold = new boolean[n];
        float[] sizes = new float[n];
        try {
            if (bar != null) collectLabels(bar, colors, found, bold, sizes, 0, new int[]{3000});
            int got = 0;
            for (boolean f : found) if (f) got++;
            if (got >= 3) {
                // 品牌橙（accent #FF4906 一带）直接认。
                for (int i = 0; i < n; i++) {
                    if (!found[i]) continue;
                    int c = colors[i];
                    int a = (c >>> 24) & 0xFF;
                    int r = (c >> 16) & 0xFF, g = (c >> 8) & 0xFF, b = c & 0xFF;
                    if (a > 160 && r > 200 && g > 40 && g < 140 && b < 90) {
                        return logProbe(i, colors, found, bold);
                    }
                }
                // 离群色（含 alpha）：其余同色、只有一格不同。
                for (int i = 0; i < n; i++) {
                    if (!found[i]) continue;
                    int same = 0, diff = 0;
                    for (int j = 0; j < n; j++) {
                        if (j == i || !found[j]) continue;
                        if (nearColor(colors[i], colors[j])) same++; else diff++;
                    }
                    if (diff >= 2 && same == 0) return logProbe(i, colors, found, bold);
                }
                // 唯一粗体。
                int boldCount = 0, boldIdx = -1;
                for (int i = 0; i < n; i++) if (found[i] && bold[i]) { boldCount++; boldIdx = i; }
                if (boldCount == 1) return logProbe(boldIdx, colors, found, bold);
                // 亮度×alpha 离群：选中白/实、未选中灰/淡。
                int best = -1, bestScore = -1, secondScore = -1;
                for (int i = 0; i < n; i++) {
                    if (!found[i]) continue;
                    int score = luminance(colors[i]) * (((colors[i] >>> 24) & 0xFF) + 1) / 256;
                    if (score > bestScore) { secondScore = bestScore; bestScore = score; best = i; }
                    else if (score > secondScore) secondScore = score;
                }
                if (best >= 0 && bestScore - secondScore >= 40) {
                    return logProbe(best, colors, found, bold);
                }
                // 字号离群：选中格字明显大一号。
                int big = -1; float bigSize = 0, secondSize = 0;
                for (int i = 0; i < n; i++) {
                    if (!found[i] || sizes[i] <= 0) continue;
                    if (sizes[i] > bigSize) { secondSize = bigSize; bigSize = sizes[i]; big = i; }
                    else if (sizes[i] > secondSize) secondSize = sizes[i];
                }
                if (big >= 0 && secondSize > 0 && bigSize >= secondSize * 1.15f) {
                    return logProbe(big, colors, found, bold);
                }
            }
        } catch (Throwable ignored) {
        }
        logProbe(-1, colors, found, bold);
        return -1;
    }

    private static void collectLabels(View v, int[] colors, boolean[] found,
                                      boolean[] bold, float[] sizes,
                                      int depth, int[] budget) {
        if (v == null || depth > 10 || budget[0]-- <= 0) return;
        if (v instanceof TextView && v.getVisibility() == View.VISIBLE) {
            TextView tv = (TextView) v;
            CharSequence t = tv.getText();
            if (t != null) {
                String s = t.toString().trim();
                for (int i = 0; i < TAB_NAMES.length; i++) {
                    if (found[i]) continue;
                    for (String name : TAB_NAMES[i]) {
                        if (name.equals(s)) {
                            found[i] = true;
                            colors[i] = tv.getCurrentTextColor();
                            Typeface tf = tv.getTypeface();
                            bold[i] = tf != null && tf.isBold();
                            sizes[i] = tv.getTextSize();
                        }
                    }
                }
            }
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                collectLabels(g.getChildAt(i), colors, found, bold, sizes, depth + 1, budget);
            }
        }
    }

    private static int logProbe(int idx, int[] colors, boolean[] found, boolean[] bold) {
        StringBuilder sb = new StringBuilder();
        sb.append(idx).append(':');
        for (int i = 0; i < colors.length; i++) {
            sb.append(found[i] ? Integer.toHexString(colors[i]) : "-");
            if (bold[i]) sb.append('B');
            sb.append(',');
        }
        if (!sb.toString().equals(probeSig)) {
            probeSig = sb.toString();
            Glass.log("Dock:快手选中探针=" + idx + " 标签色=" + sb);
        }
        return idx;
    }

    private static boolean nearColor(int a, int b) {
        return Math.abs(((a >>> 24) & 0xFF) - ((b >>> 24) & 0xFF)) <= 24
                && Math.abs(((a >> 16) & 0xFF) - ((b >> 16) & 0xFF)) <= 24
                && Math.abs(((a >> 8) & 0xFF) - ((b >> 8) & 0xFF)) <= 24
                && Math.abs((a & 0xFF) - (b & 0xFF)) <= 24;
    }

    private static int luminance(int c) {
        return (((c >> 16) & 0xFF) * 3 + ((c >> 8) & 0xFF) * 6 + (c & 0xFF)) / 10;
    }

    // ------------------------------------------------------------ 页面规则

    public static void apply(Activity act, ViewGroup bar, int origBarH) {
        if (act == null || bar == null) return;
        State st = STATES.get(act);
        if (st == null) {
            st = new State();
            STATES.put(act, st);
        }
        scan(act, bar, origBarH, st);
        hookLayout(act, bar, origBarH, st);
    }

    private static void hookLayout(final Activity act, final ViewGroup bar,
                                   final int origBarH, final State st) {
        if (st.layoutHooked) return;
        View decor = act.getWindow() == null ? null : act.getWindow().getDecorView();
        if (decor == null) return;
        st.layoutHooked = true;
        if (!st.preDrawHooked) {
            st.preDrawHooked = true;
            try {
                decor.getViewTreeObserver().addOnPreDrawListener(
                        new android.view.ViewTreeObserver.OnPreDrawListener() {
                            @Override public boolean onPreDraw() {
                                enforceNavBar(act, bar, st);
                                // 点击动画把控件往上带时绘制前压回钉定位；
                                // 只防上跑，宿主下沉隐藏不打架。
                                for (View w : new ArrayList<View>(st.bandWrappers.keySet())) {
                                    if (w != null && w.isAttachedToWindow()) {
                                        // 评论输入层误登记救援：这条绘制前
                                        // 直摘绕过 SelfMask 中央闸，必须同闸
                                        // （输入框背景被逐帧摘掉就变透明）。
                                        if (KuaishouSelfMask.isCommentInputLayer(w)) {
                                            st.bandWrappers.remove(w);
                                            KuaishouSelfMask.restoreBackground(w);
                                            continue;
                                        }
                                        // 领券条整棵同闸（2026-12-20 抬高仍透明）：
                                        // 这条绘制前直摘不记原值，还原完下一帧
                                        // 又摘、之后无原值可还，横条永久透明。
                                        if (KuaishouSelfMask.isCouponProtected(w)) {
                                            st.bandWrappers.remove(w);
                                            KuaishouSelfMask.restoreBackground(w);
                                            continue;
                                        }
                                        if (w.getBackground() != null) w.setBackground(null);
                                        if (w.getForeground() != null) w.setForeground(null);
                                    }
                                }
                                for (java.util.Map.Entry<View, Float> e
                                        : new ArrayList<java.util.Map.Entry<View, Float>>(
                                                st.lifted.entrySet())) {
                                    View v = e.getKey();
                                    if (v != null && e.getValue() != null
                                            && v.getTranslationY() < -e.getValue() - 2f) {
                                        v.setTranslationY(-e.getValue());
                                    }
                                }
                                return true;
                            }
                        });
            } catch (Throwable ignored) {
            }
        }
        try {
            decor.getViewTreeObserver().addOnGlobalLayoutListener(
                    new android.view.ViewTreeObserver.OnGlobalLayoutListener() {
                        @Override public void onGlobalLayout() {
                            scan(act, bar, origBarH, st);
                        }
                    });
        } catch (Throwable ignored) {
        }
    }

    /**
     * 导航栏绘制前守卫（2026-12-20 用户报：关注/发现/同城/热门切换
     * 频道时系统导航栏底色跳一下）。颜色/分隔线/对比度/setSystemUi
     * Visibility 已有入口钩子在写之前截，但宿主切频道还有别的写
     * 法（WindowInsetsController、decorFitsSystemWindows 等不经那
     * 些入口），控制器 applyNavBar 又是 200ms 轮询、切频道后还有
     * 450ms 沉降，中间几帧导航栏那条就露出底色闪一下。绘制前每帧
     * 复查：值不对当帧压回透明+补 LAYOUT_HIDE_NAVIGATION，画出来
     * 之前就是干净的。只在底栏还挂在屏上时管（Dock 在的页面），
     * 值都对时零写入。纠正了什么打诊断行，下轮日志能对是哪一项
     * 被宿主刷回。
     */
    private static void enforceNavBar(Activity act, ViewGroup bar, State st) {
        try {
            if (act == null || bar == null || !bar.isShown()
                    || !bar.isAttachedToWindow()) return;
            android.view.Window w = act.getWindow();
            if (w == null) return;
            StringBuilder fixed = new StringBuilder();
            if (w.getNavigationBarColor() != android.graphics.Color.TRANSPARENT) {
                fixed.append("color=").append(
                        Integer.toHexString(w.getNavigationBarColor())).append(' ');
                w.setNavigationBarColor(android.graphics.Color.TRANSPARENT);
            }
            if (android.os.Build.VERSION.SDK_INT >= 28
                    && w.getNavigationBarDividerColor()
                            != android.graphics.Color.TRANSPARENT) {
                fixed.append("divider ");
                w.setNavigationBarDividerColor(android.graphics.Color.TRANSPARENT);
            }
            if (android.os.Build.VERSION.SDK_INT >= 29
                    && w.isNavigationBarContrastEnforced()) {
                fixed.append("contrast ");
                w.setNavigationBarContrastEnforced(false);
            }
            View decor = w.getDecorView();
            int f = decor.getSystemUiVisibility();
            int want = f | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
            if (want != f) {
                fixed.append("flags=").append(Integer.toHexString(f)).append(' ');
                decor.setSystemUiVisibility(want);
            }
            if (fixed.length() > 0 && !fixed.toString().equals(st.navFixSig)) {
                st.navFixSig = fixed.toString();
                Glass.log("Dock:快手导航栏绘制前纠正 " + fixed);
            }
        } catch (Throwable ignored) {
        }
    }

    private static void scan(Activity act, ViewGroup bar, int origBarH, State st) {
        try {
            long now = android.os.SystemClock.uptimeMillis();
            if (now - st.lastScanAt < 120) return;
            st.lastScanAt = now;
            View decor = act.getWindow() == null ? null : act.getWindow().getDecorView();
            if (!(decor instanceof ViewGroup)) return;
            ViewGroup root = (ViewGroup) decor;
            int rootW = root.getWidth(), rootH = root.getHeight();
            if (rootW <= 0 || rootH <= 0) return;
            float d = act.getResources().getDisplayMetrics().density;
            // bar 坐标/高度异常不整轮放弃（京东同坑）：dockTop 走实际定位，
            // barTop 兜底只作 Glass.dockTop 的 fallback。
            int[] barLoc = new int[2];
            bar.getLocationInWindow(barLoc);
            int barH = origBarH > 0 ? origBarH : bar.getHeight();
            if (barH <= 0) barH = (int) (56f * d);
            int barTop = barLoc[1] > 0
                    ? barLoc[1] + bar.getHeight() - barH
                    : rootH - barH;
            int dockTop = Glass.dockTop(act, decor, rootH, d,
                    barTop + (barH - (int) (64f * d)) / 2);
            String sig = dockTop + "/" + barLoc[1] + "/" + barH + "/" + rootH;
            if (!sig.equals(st.scanSig)) {
                st.scanSig = sig;
                Glass.log("Dock:快手Chrome扫描 dockTop=" + dockTop
                        + " barLocY=" + barLoc[1] + " barH=" + barH + " rootH=" + rootH);
            }
            // 页判据用选中探针（与收起判定同一证据）：精选=1、我=3。
            int probe = probeSelected(bar);
            if (probe == 3) {
                // 我的页原生内容消失（2026-12-18 截图：头像/关注/粉丝/
                // 获赞资料区整块没了、卡片间距被拉大中间大片黑）：
                // 频道延伸（整宽高容器改 MATCH_PARENT+清 padding/clip）
                // 与底带 guardBackground 预登记都是几何大扫，资料页
                // 滚动容器正中判据。我的页整段不扫、不抬，只还原已抬
                // 控件；底栏底色仍由控制器底栏外壳清扫处理。
                restoreMallTail(st);
                restoreLifted(st);
                String msig = "mine/" + probe;
                if (!msig.equals(st.liftSig)) {
                    st.liftSig = msig;
                    Glass.log("Dock:快手我的页不扫不抬 probe=" + probe);
                }
                return;
            }
            if (probe == 1) {
                // 精选整页恢复原生、只不动采样（用户 2026-12-20 21:08
                // 「恢复原生」，同拼多多多多视频口径）：频道延伸/摘底色
                // 整段不跑，已延伸/已摘/已抬的当场按原值还原并注销
                // 登记（绘制前 bandWrappers 直摘一并停），Dock 后露出
                // 原生底色带是已知代价、用户已接受。评论恢复原生与
                // Dock 收起走 sheetOpen，不受影响；采样不走这里。
                // 其它频道（首页/商城/消息）延伸摘底色抬高照常。
                int restored = restoreFeedNative(st);
                String fsig = "feed-native/" + probe;
                if (!fsig.equals(st.liftSig)) {
                    st.liftSig = fsig;
                    Glass.log("Dock:快手精选整页恢复原生不延伸不摘底色 还原="
                            + restored + " probe=" + probe);
                }
                return;
            }
            clearChannelBand(root, bar, dockTop, d, st);
            liftCouponStrip(root, bar, dockTop, d, st);
            liftControls(root, bar, dockTop, d, st);
        } catch (Throwable ignored) {
        }
    }

    /**
     * 频道底色带（抖音放宽版同步）：整宽容器延伸到底、贴底 padding
     * 裁切关 clip、贴底纯底色带清背景。零命中也打近失诊断。
     */
    private static void clearChannelBand(ViewGroup root, ViewGroup bar, int dockTop, float d, State st) {
        int rootW = root.getWidth(), rootH = root.getHeight();
        int[] rootLoc = new int[2];
        root.getLocationInWindow(rootLoc);
        int rootBottom = rootLoc[1] + rootH;
        ArrayDeque<View> stack = new ArrayDeque<View>();
        stack.add(root);
        int[] loc = new int[2];
        // 先收集再处理：评论区/商城判据要全树证据，处理中途才认到
        // 评论层时前面几层已经延伸完了（评论 recycler 本身就被延伸过，
        // 日志 13:36:16）。收集一遍顺带认页，处理走同一份名单。
        ArrayList<View> all = new ArrayList<View>();
        boolean commentOpen = false;
        int commentPanelH = 0, commentPanelTop = 0;
        boolean mallPage = false;
        int collectBudget = 9000;
        while (!stack.isEmpty() && collectBudget-- > 0) {
            View v = stack.pollLast();
            v.getLocationInWindow(loc);
            if (v != root && (loc[0] + v.getWidth() <= 0 || loc[0] >= rootW)) continue;
            all.add(v);
            String cn = v.getClass().getSimpleName();
            if (v.isShown() && (cn.contains("CommentSlide")
                    || cn.contains("CommentBottomEditor"))) {
                commentOpen = true;
                if (cn.contains("CommentSlide")) {
                    commentPanelH = v.getHeight();
                    commentPanelTop = loc[1];
                }
            }
            if (cn.contains("MerchantHome") || cn.contains("MallRoot")) {
                mallPage = true;
            }
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = g.getChildCount() - 1; i >= 0; i--) stack.add(g.getChildAt(i));
            }
        }
        if (commentOpen) {
            // 精选点开评论区画面变窄（2026-12-20 用户报，日志覆盖：
            // 13:36:16 CommentSlideOptRecyclerView h=1313 被延伸，
            // 此前 feed 链含 ScaleHelpView h=2629 gap=143 被延伸改
            // MATCH_PARENT 并登记守卫）。ScaleHelpView 是宿主评论滑动
            // 时缩放画面的层，高度被我们钉死、守卫不许宿主改，缩放
            // 计算带偏，画面比原生窄。评论区开着整段不扫：已延伸的
            // 层按原值还原（高度/边距/padding/clip），画面恢复原生；
            // 评论区盖住底部，底色带这时不露。关掉后扫描重新延伸。
            int restored = 0;
            for (View v : new ArrayList<View>(st.extended.keySet())) {
                if (KuaishouLayoutGuard.restoreOrig(v)) restored++;
                Boolean clip = st.clipOrig.remove(v);
                if (clip != null && v instanceof ViewGroup) {
                    ((ViewGroup) v).setClipToPadding(clip.booleanValue());
                }
                v.requestLayout();
            }
            st.extended.clear();
            st.clipOrig.clear();
            restoreMallTail(st);
            // 评论输入层若被底带清扫登记进 bandWrappers，绘制前直摘
            // 会把输入框背景逐帧摘掉：认到评论开着当场注销+还原。
            for (View w : new ArrayList<View>(st.bandWrappers.keySet())) {
                if (w != null && KuaishouSelfMask.isCommentInputLayer(w)) {
                    st.bandWrappers.remove(w);
                    KuaishouSelfMask.restoreBackground(w);
                    KuaishouSelfMask.restore(w);
                }
            }
            if (!st.commentNative) {
                st.commentNative = true;
                Glass.log("Dock:快手评论区开着恢复原生不延伸 还原=" + restored
                        + " 评论列表高=" + commentPanelH
                        + " 顶=" + commentPanelTop + "/" + rootH);
            }
            return;
        }
        st.commentNative = false;
        int expanded = 0, cleared = 0, budget = 9000;
        StringBuilder names = new StringBuilder();
        // 拉伸诊断（2026-12-18 用户报快手画面拉伸，日志未覆盖该时段）：
        // 记录被延伸容器的类/原高/底部空档/是否含视频面，区分是内容
        // 容器被改高连带视频面拉伸，还是采样位图比例问题（后者只
        // 影响 Dock 玻璃内画面，不进这条日志）。
        StringBuilder stretchDiag = new StringBuilder();
        String nearMiss = "";
        for (int ai = 0; ai < all.size() && budget-- > 0; ai++) {
            View v = all.get(ai);
            v.getLocationInWindow(loc);
            if (v == root || v == bar || !v.isShown()) continue;
            if (v.getWidth() < rootW * 0.8f) continue;
            // 装底栏的整宽包装层：只摘背景/前景并登记绘制前守卫，
            // 不动 alpha/子 View。平台 stripGuard 上限 1.4 倍底栏高，
            // 这层 248px（1.73 倍）够不着，宿主写回就闪一拍。
            if (containsView(v, bar) && v.getHeight() <= Math.max(
                            Math.max(bar.getHeight(), (int) (56f * d)) * 4f, 320f * d)
                    && loc[1] + v.getHeight() >= rootBottom - 24f * d) {
                if (v.getBackground() != null || v.getForeground() != null) {
                    cleared++;
                    if (names.length() < 120) names.append(v.getClass().getSimpleName()).append("(wrap) ");
                }
                // 预登记逐帧守卫（支付宝/丝目同法）：当下没底色也登记，
                // 宿主切频道/重建后写回的底色绘制前同帧摘掉，不等
                // 120ms 扫描/200ms 轮询——商城底色清了又回来就是这一拍。
                KuaishouSelfMask.guardBackground(v);
                st.bandWrappers.put(v, Boolean.TRUE);
                continue;
            }
            if (loc[0] + v.getWidth() <= rootW / 2 || loc[0] >= rootW / 2) continue;
            int gapBelow = rootBottom - (loc[1] + v.getHeight());
            boolean tall = v.getHeight() >= rootH * 0.35f;
            if (tall && gapBelow >= 12f * d && gapBelow <= 220f * d && expandStopped(st, v)) {
                // 延伸停手期间守卫一并注销（第7项），不替我们和宿主打架。
                KuaishouLayoutGuard.release(v, KuaishouLayoutGuard.HEIGHT | KuaishouLayoutGuard.BOTTOM_MARGIN);
            } else if (tall && gapBelow >= 12f * d && gapBelow <= 220f * d) {
                if (containsView(v, bar)) continue;
                // 缩放辅助层/评论层永不延伸：ScaleHelpView 的高度是
                // 宿主评论滑动缩放画面的计算基准，钉成 MATCH_PARENT
                // 画面就比原生窄（见上 commentOpen 还原）。它不带
                // 内容铺底，播放器链照常延伸，底色不受影响。
                String vcn = v.getClass().getSimpleName();
                if (vcn.contains("ScaleHelp") || vcn.contains("Comment")) {
                    continue;
                }
                // 画面拉伸（2026-12-20 用户仍报，日志 video=1 的
                // KwaiPlayerKitView/PlayerKitContentFrame h=2629 gap=143
                // 被延伸 MATCH_PARENT）：播放器容器改高，Surface 跟着
                // 填满 taller 容器，画面纵向拉长约一个底栏高。含视频面
                // 的容器不改高/边距/padding，只摘背景；已延伸的还原原值。
                if (hasVideoSurface(v)) {
                    // 偶发条件诊断（2026-12-20 用户：非全屏、不是所有、
                    // 偶尔有）：只有视频面填满容器的视频被改高才拉伸，
                    // 定比例居中的不拉。打容器/视频面尺寸，下轮日志对
                    // 是哪种比例/层触发。
                    String vsig = vcn + "/" + v.getHeight() + "/" + gapBelow;
                    if (!vsig.equals(st.videoStretchSig)) {
                        st.videoStretchSig = vsig;
                        Glass.log("Dock:快手视频容器不延伸防拉伸 类=" + vcn
                                + " h=" + v.getHeight() + " gap=" + gapBelow
                                + " mall=" + (mallPage ? 1 : 0));
                    }
                    if (st.extended.containsKey(v)) {
                        KuaishouLayoutGuard.restoreOrig(v);
                        st.extended.remove(v);
                        v.requestLayout();
                    }
                    if (v.getBackground() != null
                            && !KuaishouSelfMask.isCouponProtected(v)) {
                        KuaishouSelfMask.guardBackground(v);
                        st.bandWrappers.put(v, Boolean.TRUE);
                        cleared++;
                    }
                    continue;
                }
                // 图文拉伸（2026-12-20 21:00 用户补充：图的那种也会
                // 拉伸）：精选图文帖图片层填满容器，容器延伸改高后
                // 图片跟着填满 taller 容器纵向拉长，与视频面同理。
                // 含整宽大图的容器不改高/边距/padding，只摘背景；
                // 已延伸的还原原值。判据只认整宽大图（宽≥75%屏、
                // 高≥35%屏），商城商品图/头像/双列卡片图够不着，
                // 不误伤那些页的延伸铺底。
                if (hasLargeImage(v, rootW, rootH)) {
                    String isig = vcn + "/" + v.getHeight() + "/" + gapBelow;
                    if (!isig.equals(st.imageStretchSig)) {
                        st.imageStretchSig = isig;
                        Glass.log("Dock:快手图文容器不延伸防拉伸 类=" + vcn
                                + " h=" + v.getHeight() + " gap=" + gapBelow
                                + " mall=" + (mallPage ? 1 : 0));
                    }
                    if (st.extended.containsKey(v)) {
                        KuaishouLayoutGuard.restoreOrig(v);
                        st.extended.remove(v);
                        v.requestLayout();
                    }
                    if (v.getBackground() != null
                            && !KuaishouSelfMask.isCouponProtected(v)) {
                        KuaishouSelfMask.guardBackground(v);
                        st.bandWrappers.put(v, Boolean.TRUE);
                        cleared++;
                    }
                    continue;
                }
                // 评论面板容器（装 CommentSlide 的那层 FrameLayout，
                // 日志 13:36:16 与列表一起被延伸 h=1313）永不延伸：
                // 它高度是宿主滑动动画的，延伸登记的原值是动画中途
                // 的半截高，还原写回去面板就只有半截（2026-12-20
                // 用户报）。只认直接子层是评论层，不误伤 feed 祖先链。
                if (v instanceof ViewGroup) {
                    ViewGroup vg = (ViewGroup) v;
                    boolean panelBox = false;
                    for (int ci = 0; ci < vg.getChildCount(); ci++) {
                        String ccn = vg.getChildAt(ci).getClass().getSimpleName();
                        if (ccn.contains("CommentSlide")
                                || ccn.contains("CommentBottomEditor")) {
                            panelBox = true;
                            break;
                        }
                    }
                    if (panelBox) continue;
                }
                // 商城白色底色（2026-12-20 真机仍在，日志 MallRootListContainer
                // h=2226 gap=124 近失、清带=0）：列表容器底边停在 Dock 带
                // 中间，它和父链高容器的白底就是 Dock 后白带；延伸
                // MATCH_PARENT 被父约束顶住够不着屏底。商城页高容器
                // 只摘背景/前景并登记守卫，子卡片照常画（卡片自带底），
                // 领券条整棵保护闸在 guardBackground 内放行。
                if (mallPage && v.getBackground() != null
                        && !KuaishouSelfMask.isCouponProtected(v)
                        && !hasCouponText(v)) {
                    KuaishouSelfMask.guardBackground(v);
                    st.bandWrappers.put(v, Boolean.TRUE);
                    cleared++;
                    if (names.length() < 120) {
                        names.append(v.getClass().getSimpleName()).append("(mallbg) ");
                    }
                }
                boolean changed = false;
                ViewParent p = v.getParent();
                if (p instanceof ViewGroup && p != root) {
                    ViewGroup parent = (ViewGroup) p;
                    if (parent.getPaddingBottom() != 0 && !isMallTail(parent)) {
                        st.extended.put(parent, Boolean.TRUE);
                        KuaishouLayoutGuard.ownPaddingBottom(parent,
                                parent.getPaddingBottom(), 0);
                        parent.setPadding(parent.getPaddingLeft(), parent.getPaddingTop(),
                                parent.getPaddingRight(), 0);
                        changed = true;
                    }
                    if (releaseBottomClip(parent, st)) changed = true;
                }
                if (v instanceof ViewGroup && releaseBottomClip((ViewGroup) v, st)) changed = true;
                // padding 带白底（丝目/电信同病）：容器延伸到屏底但
                // paddingBottom 还留着，非滚动容器那截带里只有它自己
                // 的白背景、没有真内容，Dock 后就是白底。真滚动容器
                // 保留 padding+clipToPadding=false 让末项滚出 Dock；
                // 非滚动容器清 padding 让内容真铺到屏底。
                if (v instanceof ViewGroup && !isScrollContainer(v)
                        && v.getPaddingBottom() > 0) {
                    KuaishouLayoutGuard.ownPaddingBottom(v, v.getPaddingBottom(), 0);
                    v.setPadding(v.getPaddingLeft(), v.getPaddingTop(),
                            v.getPaddingRight(), 0);
                    changed = true;
                }
                // 守卫每轮都登记（ownHeight/ownBottomMargin 无条件调），
                // extended 必须无条件记：只记 changed 的话，首轮已是
                // MATCH_PARENT 的层评论打开时不在还原名单里，守卫继续
                // 钉高和宿主缩放打架，画面横向压窄人细长。
                st.extended.put(v, Boolean.TRUE);
                ViewGroup.LayoutParams lp = v.getLayoutParams();
                if (lp instanceof ViewGroup.MarginLayoutParams) {
                    ViewGroup.MarginLayoutParams mp = (ViewGroup.MarginLayoutParams) lp;
                    // 守卫登记（第7项）：延伸高/下边距目标登记，宿主切
                    // 频道写回在分发点改回；expandFight 停手保留作兜底。
                    KuaishouLayoutGuard.ownBottomMargin(v, mp.bottomMargin, 0);
                    KuaishouLayoutGuard.ownHeight(v, mp.height,
                            ViewGroup.LayoutParams.MATCH_PARENT);
                    if (mp.bottomMargin != 0
                            || mp.height != ViewGroup.LayoutParams.MATCH_PARENT) {
                        mp.bottomMargin = 0;
                        mp.height = ViewGroup.LayoutParams.MATCH_PARENT;
                        v.setLayoutParams(mp);
                        changed = true;
                    }
                }
                if (changed) { noteExpand(st, v);
                    st.extended.put(v, Boolean.TRUE);
                    v.requestLayout();
                    expanded++;
                    if (names.length() < 120) names.append(v.getClass().getSimpleName()).append(' ');
                    if (stretchDiag.length() < 240) {
                        stretchDiag.append(v.getClass().getSimpleName())
                                .append(" h=").append(v.getHeight())
                                .append(" gap=").append(gapBelow)
                                .append(" video=").append(hasVideoSurface(v) ? 1 : 0)
                                .append(" padB=").append(v.getPaddingBottom()).append("; ");
                    }
                } else if (nearMiss.isEmpty()) {
                    nearMiss = v.getClass().getSimpleName() + " gap=" + gapBelow
                            + " h=" + v.getHeight() + " padB=" + v.getPaddingBottom();
                }
            } else if (tall && gapBelow >= -16f * d && gapBelow <= 12f * d) {
                // 已贴屏底但 padding 裁切：关 clip 让内容进 Dock 后面。
                if (containsView(v, bar)) continue;
                boolean changed = false;
                // 图文帖已贴屏底时清 padding/关 clip 同样会把填满
                // 容器的图片撑高拉长：含整宽大图只摘底板背景，
                // padding/clip 一概不动（已清的在 extended 还原名单
                // 里，评论打开/切页时按原值还原）。
                boolean largeImage = hasLargeImage(v, rootW, rootH);
                // 商城底色还是没去除（2026-12-20 日志覆盖：商城页每轮
                // 近失=SelectShapeView gap=0 h=2350 w=1280 bg=true，从未
                // 被清）：整宽高层已贴屏底、自己带一层纯底色（商城内容
                // 底板），旧分支只关 clip/清 padding，背景原样留着，
                // Dock 后就是一整块白。纯底板层（无可点+文字的真内容、
                // 或类名就是 ShapeView 底板）只摘背景/前景并预登记逐帧
                // 守卫，子 View 照常画；内容卡片照旧保护不摘。
                boolean shapeSheet = v.getClass().getSimpleName()
                        .contains("ShapeView");
                if ((v.getBackground() != null || v.getForeground() != null)
                        && !KuaishouSelfMask.isCouponStrip(v)
                        && ((shapeSheet && !(mallPage && hasInteractiveContent(v)))
                                || (!isContentCard(v, bar, d)
                                && !hasInteractiveContent(v)))) {
                    KuaishouSelfMask.guardBackground(v);
                    st.bandWrappers.put(v, Boolean.TRUE);
                    cleared++;
                    if (names.length() < 120) {
                        names.append(v.getClass().getSimpleName())
                                .append("(sheet) ");
                    }
                    changed = true;
                }
                if (!largeImage && v instanceof ViewGroup && v.getPaddingBottom() >= 16f * d
                        && releaseBottomClip((ViewGroup) v, st)) changed = true;
                // 已贴屏底的非滚动容器同理：padding 带只有白背景。
                if (!largeImage && !isScrollContainer(v) && v.getPaddingBottom() > 0) {
                    // 同 tall 分支：登记守卫就要进 extended 还原名单，
                    // 贴屏底分支此前漏记，评论打开 padding 还原不回来。
                    st.extended.put(v, Boolean.TRUE);
                    KuaishouLayoutGuard.ownPaddingBottom(v, v.getPaddingBottom(), 0);
                    v.setPadding(v.getPaddingLeft(), v.getPaddingTop(),
                            v.getPaddingRight(), 0);
                    changed = true;
                }
                ViewParent p = v.getParent();
                if (!largeImage && p instanceof ViewGroup && p != root
                        && ((ViewGroup) p).getPaddingBottom() >= 16f * d
                        && releaseBottomClip((ViewGroup) p, st)) changed = true;
                if (changed) {
                    expanded++;
                    if (names.length() < 120) {
                        names.append(v.getClass().getSimpleName()).append("(clip) ");
                    }
                }
            } else if (v.getHeight() >= 12f * d && v.getHeight() <= 280f * d
                    && gapBelow >= -24f * d && gapBelow <= 32f * d) {
                if (containsView(v, bar) || containsView(bar, v)) continue;
                // 商城/精选底色没去除：这条带常常带可点文字（商城底部条），
                // 旧判据整条放过、底色留着。只摘背景/前景不动子 View，
                // 内容照常画、照常点。带高上限 200→280dp：商城底部
                // 容器比精选带高，旧上限够不着。当下没底色也预登记
                // 逐帧守卫（guardBackground），宿主之后写上的底色
                // 绘制前同帧摘，不上屏——只在有底色时登记正是
                // 「清掉、切回来又出现」的空档（丝目/支付宝同病）。
                // 领券条本体不摘（原生不透明）；装着领券条的高包装层
                // 不受内容卡片保护——它的白底正是商城 Dock 后白带，
                // 只摘包装层背景，横条本体在 SelfMask 中央闸放行。
                if (KuaishouSelfMask.isCouponStrip(v)) continue;
                // 商城卡片保持抬高但变透明（2026-12-20 用户报，原生
                // 不透明）：底带清扫把带文字/可点的卡片层背景摘了，
                // 卡片就透。商城页带真内容的层不摘（底板/包装层无
                // 内容照摘，商城底色照去），已摘的在抬高处还原。
                if (mallPage && (hasCouponText(v) || hasInteractiveContent(v))) {
                    continue;
                }
                if (isContentCard(v, bar, d)
                        && !(v.getHeight() <= 280f * d
                                && KuaishouSelfMask.hasCouponText(v))) continue;
                boolean hadBg = v.getBackground() != null || v.getForeground() != null;
                boolean interactive = hadBg && hasInteractiveContent(v);
                KuaishouSelfMask.guardBackground(v);
                st.bandWrappers.put(v, Boolean.TRUE);
                if (hadBg) {
                    cleared++;
                    if (names.length() < 120) names.append(v.getClass().getSimpleName())
                            .append(interactive ? "(band-i) " : "(band) ");
                }
            } else if (tall && nearMiss.isEmpty()
                    && gapBelow >= -16f * d && gapBelow <= 300f * d) {
                nearMiss = v.getClass().getSimpleName() + " gap=" + gapBelow
                        + " h=" + v.getHeight() + " w=" + v.getWidth()
                        + " padB=" + v.getPaddingBottom()
                        + " bg=" + (v.getBackground() != null);
            }
        }
        // 商城末排卡片被 Dock 盖半截——新法（不原样加回 0.2.63 那套）：
        // 旧法对商城所有整宽滚动容器每趟补尾距+守卫登记，通用铺底
        // 又把 paddingBottom 归零登记守卫，两边目标值每趟互改、
        // 列表持续 relayout，底色被抢回来。新法四点不同：
        // ①只认商城根（MerchantHome/MallRoot）子树内最大的那一个
        //   滚动容器，分类子列表不补、不多一截空白；
        // ②尾距只在实例/目标值变化时写一次并登记守卫目标=safe，
        //   不每趟重写不每趟 requestLayout；
        // ③该容器登记 MALL_TAIL，控制器通用归零（relaxScrollInsets
        //   等三处）与本类父 padding 归零都豁免它，守卫目标只有一个；
        // ④离开商城/进精选/评论打开按原值还原并注销。
        // 内容照常从 Dock 后透过（clipToPadding=false），末卡滚到底
        // 完整停 Dock 上方 4dp。
        if (mallPage && dockTop > 0) {
            View tail = null;
            long tailArea = 0;
            for (View v : all) {
                if (v == root || v == bar || !v.isShown()
                        || !(v instanceof ViewGroup) || !isScrollContainer(v)) continue;
                if (v.getWidth() < rootW * 0.8f || v.getHeight() < rootH * 0.35f) continue;
                if (containsView(v, bar)) continue;
                if (!insideMallRoot(v, root)) continue;
                long area = (long) v.getWidth() * v.getHeight();
                if (area > tailArea) { tailArea = area; tail = v; }
            }
            int safe = Math.max(0, rootBottom - dockTop) + (int) (4f * d);
            if (tail != null) {
                if (st.mallTailView != tail) {
                    restoreMallTail(st);
                    st.mallTailView = tail;
                    st.mallTailOrigPad = tail.getPaddingBottom();
                    st.mallTailOrigClip = ((ViewGroup) tail).getClipToPadding();
                    st.mallTailApplied = -1;
                    MALL_TAIL.put(tail, Boolean.TRUE);
                }
                if (st.mallTailApplied != safe
                        || tail.getPaddingBottom() != safe) {
                    KuaishouLayoutGuard.ownPaddingBottom(tail,
                            st.mallTailOrigPad, safe);
                    if (tail.getPaddingBottom() != safe) {
                        tail.setPadding(tail.getPaddingLeft(),
                                tail.getPaddingTop(), tail.getPaddingRight(), safe);
                    }
                    if (((ViewGroup) tail).getClipToPadding()) {
                        ((ViewGroup) tail).setClipToPadding(false);
                    }
                    st.mallTailApplied = safe;
                    tail.requestLayout();
                }
                String msig = tail.getClass().getSimpleName() + "/" + safe
                        + "/" + dockTop;
                if (!msig.equals(st.mallTailSig)) {
                    st.mallTailSig = msig;
                    Glass.log("Dock:快手商城末排尾距(新法单容器只写一次) 容器="
                            + tail.getClass().getSimpleName()
                            + " padB=" + tail.getPaddingBottom()
                            + " safe=" + safe + " dockTop=" + dockTop);
                }
            } else if (!"none".equals(st.mallTailSig)) {
                st.mallTailSig = "none";
                Glass.log("Dock:快手商城末排尾距 未认到商城根内滚动容器");
            }
        } else if (st.mallTailView != null) {
            restoreMallTail(st);
        }
        String sig = expanded + "/" + cleared + " " + names + "|" + nearMiss + "|" + stretchDiag;
        if (!sig.equals(st.bandSig)) {
            st.bandSig = sig;
            Glass.log("Dock:快手频道底色带 延伸=" + expanded + " 清带=" + cleared
                    + " 类=" + names + " 近失=" + nearMiss + " 延伸诊断=" + stretchDiag);
        }
    }

    /** 商城根子树内（含商城列表容器本身）。 */
    private static boolean insideMallRoot(View v, View root) {
        View cur = v;
        int hops = 0;
        while (cur != null && cur != root && hops++ < 16) {
            String cn = cur.getClass().getSimpleName();
            if (cn.contains("MerchantHome") || cn.contains("MallRoot")) return true;
            ViewParent par = cur.getParent();
            cur = par instanceof View ? (View) par : null;
        }
        return false;
    }

    /** 商城尾距还原：注销守卫+豁免登记，padding/clip 写回原值。 */
    private static void restoreMallTail(State st) {
        View tail = st.mallTailView;
        if (tail == null) return;
        st.mallTailView = null;
        st.mallTailApplied = -1;
        MALL_TAIL.remove(tail);
        try {
            KuaishouLayoutGuard.release(tail,
                    KuaishouLayoutGuard.PADDING_BOTTOM);
            if (tail.getPaddingBottom() != st.mallTailOrigPad) {
                tail.setPadding(tail.getPaddingLeft(), tail.getPaddingTop(),
                        tail.getPaddingRight(), st.mallTailOrigPad);
            }
            if (tail instanceof ViewGroup) {
                ((ViewGroup) tail).setClipToPadding(st.mallTailOrigClip);
            }
            tail.requestLayout();
        } catch (Throwable ignored) {
        }
    }

    /** 真滚动容器（padding 是滚动补偿，保留）；pager 不算。 */
    private static boolean isScrollContainer(View v) {
        String n = v.getClass().getName().toLowerCase(java.util.Locale.ROOT);
        return n.contains("recyclerview") || n.contains("nestedscroll")
                || n.contains("scrollview") || n.contains("listview")
                || n.contains("gridview");
    }

    /** 子树里有没有视频面（拉伸诊断用，预算封顶防大树拖慢扫描）。 */
    private static boolean hasVideoSurface(View root) {
        ArrayDeque<View> stack = new ArrayDeque<View>();
        stack.add(root);
        int budget = 2000;
        while (!stack.isEmpty() && budget-- > 0) {
            View v = stack.pollLast();
            if (v instanceof android.view.SurfaceView
                    || v instanceof android.view.TextureView) return true;
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = g.getChildCount() - 1; i >= 0; i--) stack.add(g.getChildAt(i));
            }
        }
        return false;
    }

    /**
     * 子树里有没有整宽大图（图文拉伸守卫，预算封顶）：精选图文帖
     * 图片填满容器，容器改高图片跟着纵向拉长。只认宽≥75%屏、
     * 高≥35%屏的图片层，商城商品图/头像/双列卡片图够不着；
     * 自定义图片控件按类名兜底（Fresco Drawee/PhotoView 等）。
     */
    private static boolean hasLargeImage(View root, int rootW, int rootH) {
        ArrayDeque<View> stack = new ArrayDeque<View>();
        stack.add(root);
        int budget = 2000;
        while (!stack.isEmpty() && budget-- > 0) {
            View v = stack.pollLast();
            if (v.isShown() && v.getWidth() >= rootW * 0.75f
                    && v.getHeight() >= rootH * 0.35f) {
                if (v instanceof android.widget.ImageView) return true;
                String cn = v.getClass().getSimpleName();
                if (cn.contains("ImageView") || cn.contains("Drawee")
                        || cn.contains("PhotoView")) return true;
            }
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = g.getChildCount() - 1; i >= 0; i--) stack.add(g.getChildAt(i));
            }
        }
        return false;
    }

    private static boolean expandStopped(State st, View v) {
        long[] f = st.expandFight.get(v);
        return f != null && android.os.SystemClock.uptimeMillis() < f[2];
    }

    private static void noteExpand(State st, View v) {
        long now = android.os.SystemClock.uptimeMillis();
        long[] f = st.expandFight.get(v);
        if (f == null) { f = new long[]{0L, now, 0L}; st.expandFight.put(v, f); }
        if (now - f[1] > 10000L) { f[0] = 0L; f[1] = now; }
        if (++f[0] >= 4L) {
            f[0] = 0L; f[1] = now; f[2] = now + 30000L;
            Glass.log("Dock:快手频道延伸停手30s " + v.getClass().getSimpleName());
        }
    }

    /** 开底边裁剪但保留顶栏裁剪（抖音 releaseBottomClip 同法，防透顶栏）。 */
    private static boolean releaseBottomClip(ViewGroup v, State st) {
        if (v.getPaddingTop() > 0) {
            boolean changed = false;
            if (!v.getClipToPadding()) {
                if (!st.clipOrig.containsKey(v)) {
                    st.clipOrig.put(v, Boolean.FALSE);
                    st.extended.put(v, Boolean.TRUE);
                }
                v.setClipToPadding(true);
                changed = true;
            }
            if (v.getPaddingBottom() != 0) {
                st.extended.put(v, Boolean.TRUE);
                KuaishouLayoutGuard.ownPaddingBottom(v, v.getPaddingBottom(), 0);
                v.setPadding(v.getPaddingLeft(), v.getPaddingTop(),
                        v.getPaddingRight(), 0);
                changed = true;
            }
            return changed;
        }
        if (v.getClipToPadding()) {
            if (!st.clipOrig.containsKey(v)) {
                st.clipOrig.put(v, Boolean.TRUE);
                st.extended.put(v, Boolean.TRUE);
            }
            v.setClipToPadding(false);
            return true;
        }
        return false;
    }

    /**
     * 商城底部领券条（领190元…立即领取）：整宽底栏被 isControl 的
     * 全宽排除挡住、又被底色清除当真底栏保留，所以一直压在 Dock 下。
     * 按领券语义认整宽横条，固定抬到 Dock 上方 4dp（单次实测幂等）。
     * 横条原生不透明、本体背景保留（2026-12-18 用户纠正，此前摘掉
     * 变透明）；只摘比横条高出一截的包装层白底，Dock 后透内容。
     * 绘制前守卫防宿主刷回 translationY 出现升起过程。
     */
    private static void liftCouponStrip(ViewGroup root, ViewGroup bar, int dockTop,
                                        float d, State st) {
        int rootW = root.getWidth(), rootH = root.getHeight();
        int targetBottom = dockTop - (int) (4f * d);
        View best = null;
        ArrayDeque<View> stack = new ArrayDeque<View>();
        stack.add(root);
        int budget = 9000;
        int[] loc = new int[2];
        while (!stack.isEmpty() && budget-- > 0) {
            View v = stack.pollLast();
            v.getLocationInWindow(loc);
            if (v != root && (loc[0] + v.getWidth() <= 0 || loc[0] >= rootW)) continue;
            if (v instanceof ViewGroup && v != bar) {
                ViewGroup g = (ViewGroup) v;
                for (int i = g.getChildCount() - 1; i >= 0; i--) stack.add(g.getChildAt(i));
            }
            if (v == root || v == bar || !v.isShown()) continue;
            if (v.getWidth() < rootW * 0.85f) continue;
            if (v.getHeight() < 28f * d || v.getHeight() > 100f * d) continue;
            int bottom = rawBottom(v);
            if (bottom < rootH - 24f * d || bottom > rootH + 8f * d) continue;
            if (containsView(v, bar) || containsView(bar, v)) continue;
            if (!hasCouponText(v)) continue;
            // 取最矮的整宽层（横条本体），不取更高包装层。
            if (best == null || v.getHeight() < best.getHeight()) best = v;
        }
        HashSet<View> matched = new HashSet<View>();
        int lift = 0;
        if (best != null) {
            lift = rawBottom(best) - targetBottom;
            if (lift > 0) {
                KuaishouLayoutGuard.ownTranslationY(best, 0f, -lift);
                if (best.getTranslationY() != -lift) best.setTranslationY(-lift);
                st.stripLifted.put(best, (float) lift);
                matched.add(best);
                guardStrip(best, -lift);
                // 横条原生不透明（2026-12-18 用户截图纠正）：本体背景
                // 不摘、已摘的还原；只摘比横条高出一截的包装层——那层
                // 白底延伸到 Dock 后才是白带。等高包装层可能是横条的
                // 不透明背板，同样保留。
                KuaishouSelfMask.restoreBackground(best);
                // 卡片不透明底可能是子层画的（日志本体 bg=0）：子树里
                // 被底带清扫摘掉的背景一并还原，卡片恢复原生不透明。
                KuaishouSelfMask.restoreBackgroundsUnder(best);
                // 整棵登记保护+移出 bandWrappers：只还原不注销，绘制前
                // 直摘下一帧又摘且不记原值，横条永久透明（0.2.54 实锤）。
                KuaishouSelfMask.protectCouponTree(best);
                st.bandWrappers.remove(best);
                View cur = best.getParent() instanceof View
                        ? (View) best.getParent() : null;
                for (int hop = 0; hop < 4 && cur != null; hop++) {
                    if (cur.getHeight() > best.getHeight() + 24f * d
                            && cur.getHeight() <= 320f * d
                            && !containsView(cur, bar)) {
                        KuaishouSelfMask.guardBackground(cur);
                        st.bandWrappers.put(cur, Boolean.TRUE);
                    } else if (cur.getHeight() <= best.getHeight() + 24f * d
                            && !containsView(cur, bar)) {
                        // 与卡片等高的祖先是卡片背板，不是底色带：
                        // 摘了卡片就变透明，还原不透明（原生如此）。
                        KuaishouSelfMask.restoreBackground(cur);
                        KuaishouSelfMask.protectCouponView(cur);
                        st.bandWrappers.remove(cur);
                    }
                    ViewParent parent = cur.getParent();
                    cur = parent instanceof View ? (View) parent : null;
                    if (cur == root) break;
                }
            }
        }
        ArrayList<View> restore = new ArrayList<View>();
        for (View v : st.stripLifted.keySet()) {
            if (!matched.contains(v)) restore.add(v);
        }
        for (View v : restore) {
            Float prev = st.stripLifted.remove(v);
            STRIP_GUARD.remove(v);
            KuaishouLayoutGuard.release(v, KuaishouLayoutGuard.TRANSLATION_Y);
            if (prev != null && v.getTranslationY() != 0f) {
                v.setTranslationY(v.getTranslationY() + prev.floatValue());
            }
        }
        String sig = (best == null ? 0 : 1) + "@" + lift + "/" + targetBottom;
        if (!sig.equals(st.stripSig)) {
            st.stripSig = sig;
            Glass.log("Dock:快手商城领券条上抬=" + (best == null ? 0 : 1)
                    + " 量=" + lift + " target=" + targetBottom
                    + " 本体bg=" + (best != null && best.getBackground() != null ? 1 : 0)
                    + " 高=" + (best == null ? 0 : best.getHeight()));
            if (best != null) {
                com.hoverbar.app.Evidence.ok("抬高", 0L, "hook:raise",
                        "快手商城领券条 控件=" + best.getClass().getSimpleName()
                                + " 量=" + lift + " target=" + targetBottom);
            }
        }
    }

    private static final WeakHashMap<View, Float> STRIP_GUARD =
            new WeakHashMap<View, Float>();

    /** 绘制前写回期望位移：出现即在抬高位，无升起过程。 */
    private static void guardStrip(final View strip, float ty) {
        boolean first = !STRIP_GUARD.containsKey(strip);
        STRIP_GUARD.put(strip, ty);
        if (!first) return;
        try {
            strip.getViewTreeObserver().addOnPreDrawListener(
                    new android.view.ViewTreeObserver.OnPreDrawListener() {
                        @Override public boolean onPreDraw() {
                            Float want = STRIP_GUARD.get(strip);
                            if (want != null && strip.isShown()
                                    && strip.getTranslationY() < want.floatValue() - 2f) {
                                strip.setTranslationY(want.floatValue());
                            }
                            return true;
                        }
                    });
        } catch (Throwable ignored) {
        }
    }

    private static boolean hasCouponText(View v) {
        int budget = 200;
        ArrayDeque<View> queue = new ArrayDeque<View>();
        queue.add(v);
        while (!queue.isEmpty() && budget-- > 0) {
            View cur = queue.poll();
            CharSequence t = null;
            if (cur instanceof TextView) t = ((TextView) cur).getText();
            if (t == null) t = cur.getContentDescription();
            if (t != null) {
                String s = t.toString();
                if (s.contains("立即领取") || s.contains("消费券")
                        || s.contains("优惠券") || s.contains("领券")
                        || (s.contains("领") && s.contains("元"))) return true;
            }
            if (cur instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) cur;
                for (int i = 0; i < g.getChildCount(); i++) queue.add(g.getChildAt(i));
            }
        }
        return false;
    }

    /**
     * 控件固定抬高：种子（底边压进 Dock 带）+ 横向重叠且纵向相邻成组同量，
     * 组内最下底边固定在 Dock 上方 4dp，间距不变、出现即在抬高位。
     * 收集窗必须盖住整条右侧竖列（头像/赞/评论/分享/收藏/唱片，底边
     * 跨度约 400dp）：旧窗只有目标线往上 80dp，只有最下几个进组被抬、
     * 上面的没抬，下半截撞进上半截（用户截图分享与收藏图标计数重叠）。
     * 窗放宽到 440dp，80dp 以上的链成员只认窄控件（竖列项），宽卡片/
     * 文案块不靠链带抬；组里没有压进 Dock 带的种子就不抬（lift<4dp 跳过），
     * 高处无关控件不会被带走。
     */
    private static void liftControls(ViewGroup root, ViewGroup bar, int dockTop,
                                     float d, State st) {
        int rootW = root.getWidth(), rootH = root.getHeight();
        int targetBottom = dockTop - (int) (4f * d);
        int nearTop = targetBottom - (int) (440f * d);
        int seedTop = targetBottom - (int) (80f * d);
        ArrayList<View> cands = new ArrayList<View>();
        ArrayDeque<View> stack = new ArrayDeque<View>();
        stack.add(root);
        int budget = 9000;
        int[] loc = new int[2];
        boolean mallPage = false;
        while (!stack.isEmpty() && budget-- > 0) {
            View v = stack.pollLast();
            v.getLocationInWindow(loc);
            if (v != root && (loc[0] + v.getWidth() <= 0 || loc[0] >= rootW)) continue;
            // 商城卡片保持抬高（2026-12-20 用户定：卡片抬高没问题，
            // 问题是变透明、原生不透明）。上一轮整页不抬撤回：商城
            // 控件照常抬，改的是抬起的卡片/祖先不摘背景（见下）。
            String cn = v.getClass().getSimpleName();
            if (cn.contains("MerchantHome") || cn.contains("MallRoot")) {
                mallPage = true;
            }
            if (v != root && v != bar && v.isShown()
                    && isControl(v, root, bar, targetBottom, nearTop, seedTop, rootH, d)) {
                cands.add(v);
                continue; // 最外层命中不再下钻，防子控件二次抬高
            }
            if (v instanceof ViewGroup && v != bar) {
                ViewGroup g = (ViewGroup) v;
                for (int i = g.getChildCount() - 1; i >= 0; i--) stack.add(g.getChildAt(i));
            }
        }
        // 单次实测快照：成组/抬高量全用同一份未抬几何，不逐对重测
        // （窗放宽后候选变多，逐对 getLocationInWindow 又慢又可能
        // 测到宿主动画中间位、组内量不一致）。
        int n = cands.size();
        int[] lefts = new int[n];
        int[] bottoms = new int[n];
        for (int i = 0; i < n; i++) {
            View v = cands.get(i);
            v.getLocationInWindow(loc);
            lefts[i] = loc[0];
            bottoms[i] = loc[1] + v.getHeight() - (int) v.getTranslationY();
        }
        // 成组：横向重叠且纵向相邻（间距 ≤32dp）的候选同组，
        // 组抬高量 = 组内最下未抬底边 − 目标线，间距不变。
        int[] group = new int[n];
        for (int i = 0; i < n; i++) group[i] = i;
        for (int i = 0; i < n; i++) {
            for (int j = i + 1; j < n; j++) {
                boolean xOverlap = lefts[i] < lefts[j] + cands.get(j).getWidth()
                        && lefts[j] < lefts[i] + cands.get(i).getWidth();
                int gap = Math.max(
                        (bottoms[j] - cands.get(j).getHeight()) - bottoms[i],
                        (bottoms[i] - cands.get(i).getHeight()) - bottoms[j]);
                if (xOverlap && gap <= 32f * d) union(group, i, j);
            }
        }
        HashSet<View> matched = new HashSet<View>();
        HashSet<Integer> liftedGroups = new HashSet<Integer>();
        int liftedCount = 0;
        int liftSample = 0;
        int topLiftedBottom = Integer.MAX_VALUE;
        for (int i = 0; i < n; i++) {
            int lift = 0;
            for (int j = 0; j < n; j++) {
                if (find(group, j) != find(group, i)) continue;
                lift = Math.max(lift, bottoms[j] - targetBottom);
            }
            if (lift < 4f * d) continue;
            if (lift > 120f * d) lift = (int) (120f * d);
            View v = cands.get(i);
            // 绝对设定恒钉目标线。旧条件 ty <= -lift+24dp 在 ty=0
            // （原生位）时恒假（lift>24dp 时右边为负），量算出来却
            // 从没写进 translationY，控件一直停在原生位被 Dock 压着
            // （拼多多同坑，日志量在变、位置没动）。只有宿主明显下沉
            // 隐藏（ty 正向 >24dp）才不硬拽回，记账保留待其回来；
            // 点击小位移直接压回，不跑高。
            if (v.getTranslationY() <= 24f * d) {
                // 守卫登记（第7项）：控件抬高位移登记；宿主明显下沉
                // 隐藏（ty>24dp）时注销放行，回来扫描重新登记。
                KuaishouLayoutGuard.ownTranslationY(v, 0f, -lift);
                if (v.getTranslationY() != -lift) {
                    v.setTranslationY(-lift);
                }
            } else {
                KuaishouLayoutGuard.release(v, KuaishouLayoutGuard.TRANSLATION_Y);
            }
            st.lifted.put(v, (float) lift);
            matched.add(v);
            liftedGroups.add(find(group, i));
            liftedCount++;
            liftSample = lift;
            topLiftedBottom = Math.min(topLiftedBottom, bottoms[i]);
            // 精选控件底色（用户 2026-12-17，按抖音视频区方法）：
            // 抖音那边控件抬高不带底色——控件容器/底色带层登记后
            // 每泵复摘背景/前景，宿主写回绘制前就没了。快手此前
            // 只 translationY 抬控件，容器自带的渐变/实底跟着一起
            // 上去（或留在 Dock 后成一条带）。照抖音：抬起的控件
            // 容器（叶子图标不动，圆形底是图标本体）+ 整宽矮祖先
            // 层（底部信息区 scrim 一类）guardBackground 预登记
            // 逐帧摘，只摘 drawable 不碰 alpha/子 View/点击。
            if (mallPage) {
                // 商城卡片保持抬高且不透明：抬起的卡片本体+子层背景
                // 不摘、已摘的还原（原生不透明，摘了文字压商品图上）。
                KuaishouSelfMask.restoreBackground(v);
                KuaishouSelfMask.restoreBackgroundsUnder(v);
                if (hasCouponText(v)) {
                    KuaishouSelfMask.protectCouponTree(v);
                    st.bandWrappers.remove(v);
                }
            } else if (v instanceof ViewGroup && !isContentCard(v, bar, d)) {
                KuaishouSelfMask.guardBackground(v);
            }
            ViewParent anc = v.getParent();
            for (int hop = 0; hop < 4 && anc instanceof View; hop++) {
                View a = (View) anc;
                if (a == root || a == bar) break;
                if (a.getWidth() >= rootW * 0.8f
                        && a.getHeight() <= 320f * d
                        && !containsView(a, bar)
                        && !isContentCard(a, bar, d)) {
                    if (mallPage) {
                        // 商城卡片祖先可能是卡片背板，摘了卡片变透明。
                        KuaishouSelfMask.restoreBackground(a);
                        if (hasCouponText(a)) {
                            KuaishouSelfMask.protectCouponView(a);
                            st.bandWrappers.remove(a);
                        }
                    } else {
                        KuaishouSelfMask.guardBackground(a);
                        st.bandWrappers.put(a, Boolean.TRUE);
                    }
                }
                anc = a.getParent();
            }
        }
        // 商城回顶部按钮半截——新法（不原样加回旧几何认钮）：只认
        // 语义（类名/描述/id 含回顶/backtop/totop/顶部）的可点钮，
        // 抬法改布局 bottomMargin（宿主显隐动画走 translationY 时
        // 不打架、位置由布局恒定）；父级是滚动容器或无边距参数时
        // 才退回 translationY 记账。认不到只打近失诊断（右缘窄可点
        // 件类名/描述），不按几何猜着抬别的钮。
        if (mallPage) {
            liftMallBackTop(root, bar, targetBottom, rootW, rootH, d, st, matched);
        } else {
            restoreMallTop(st);
        }
        // 不再命中的还原：只有 translationY 还是我们写的值才归零。
        // 宿主已重置/回收复用（ty 变了）就别再加 prev——旧写法
        // ty+prev 会把已归位的控件再往下推一截，压到下面控件上。
        ArrayList<View> restore = new ArrayList<View>();
        for (java.util.Map.Entry<View, Float> e : st.lifted.entrySet()) {
            if (!matched.contains(e.getKey())) restore.add(e.getKey());
        }
        restoreViews(st, restore);
        String sig = liftedCount + "@" + targetBottom + "/" + n
                + "/" + liftedGroups.size() + "/" + liftSample;
        if (!sig.equals(st.liftSig)) {
            st.liftSig = sig;
            StringBuilder candNames = new StringBuilder();
            for (int i = 0; i < n && candNames.length() < 100; i++) {
                candNames.append(cands.get(i).getClass().getSimpleName())
                        .append(' ');
            }
            Glass.log("Dock:快手控件上抬=" + liftedCount + " 候选=" + n
                    + " 组=" + liftedGroups.size()
                    + " 量=" + liftSample + " dockTop=" + dockTop
                    + " target=" + targetBottom
                    + " 最上底边=" + (topLiftedBottom == Integer.MAX_VALUE
                            ? -1 : topLiftedBottom)
                    + " 类=" + candNames);
            if (liftedCount > 0) {
                com.hoverbar.app.Evidence.ok("抬高", 0L, "hook:raise",
                        "快手控件上抬=" + liftedCount + " 量=" + liftSample
                                + " target=" + targetBottom
                                + " 明细=" + candNames.toString().trim());
            }
        }
    }


    private static void liftMallBackTop(ViewGroup root, ViewGroup bar,
            int targetBottom, int rootW, int rootH, float d, State st,
            HashSet<View> matched) {
        View cand = null;
        String near = "";
        ArrayDeque<View> stack = new ArrayDeque<View>();
        stack.add(root);
        int budget = 9000;
        int[] loc = new int[2];
        while (!stack.isEmpty() && budget-- > 0) {
            View v = stack.pollLast();
            if (v == null || v == bar) continue;
            if (v.getClass().getName().startsWith("com.hoverbar.app")) continue;
            if (v != root && v.getVisibility() == View.GONE) continue;
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = g.getChildCount() - 1; i >= 0; i--) stack.add(g.getChildAt(i));
            }
            if (v == root || !v.isShown() || !v.isClickable()) continue;
            int w = v.getWidth(), h = v.getHeight();
            // 尺寸窗口放宽到 16~120dp：快手商城回顶钮有 40dp 小圆钮和带文字的
            // 长条两种形态，旧的 20~96dp 会把长条直接筛掉（用户报「被 Dock 挡一半」）。
            if (w < 16f * d || w > 120f * d || h < 16f * d || h > 120f * d) continue;
            v.getLocationInWindow(loc);
            if (loc[0] + w < rootW * 0.7f) continue;
            int rawB = loc[1] + h - (int) v.getTranslationY();
            // 已用边距抬到位的钮底边=目标线，不因不压带被判不命中
            // 又还原沉回去（抬/还原循环闪）。
            if ((rawB <= targetBottom
                    && !st.mallTopMarginOrig.containsKey(v))
                    || rawB > rootH + 8f * d) continue;
            if (containsView(v, bar) || containsView(bar, v)) continue;
            CharSequence desc = v.getContentDescription();
            // 资源 id 也是语义（2026-12-23）：回顶钮越来越多是纯图标 + android:id，
            // 既没有 contentDescription 也没有能看懂的类名，只按前两者会一直认不到。
            String idName = "";
            try {
                if (v.getId() != View.NO_ID) {
                    idName = v.getResources().getResourceEntryName(v.getId());
                }
            } catch (Throwable ignored) {
            }
            String sem = (desc == null ? "" : desc.toString())
                    + " " + idName + " " + v.getClass().getSimpleName();
            String semLow = sem.toLowerCase(java.util.Locale.ROOT);
            boolean semantic = sem.contains("回顶") || sem.contains("顶部")
                    || semLow.contains("backtop") || semLow.contains("totop")
                    || semLow.contains("back_top") || semLow.contains("to_top");
            if (!semantic) {
                if (near.length() < 140 && loc[0] + w >= rootW * 0.85f
                        && !hasInteractiveContent(v)) {
                    near += v.getClass().getSimpleName()
                            + "[" + (desc == null ? "" : desc) + "]"
                            + w + "x" + h + "@" + rawB + " ";
                }
                continue;
            }
            cand = v;
            break;
        }
        if (cand == null) {
            restoreMallTop(st);
            String sig = "none|" + near;
            if (!sig.equals(st.mallTopSig)) {
                st.mallTopSig = sig;
                Glass.log("Dock:快手商城回顶钮 语义未认到 近失=" + near);
            }
            return;
        }
        int[] cl = new int[2];
        cand.getLocationInWindow(cl);
        int rawB = cl[1] + cand.getHeight() - (int) cand.getTranslationY();
        int lift = Math.min(rawB - targetBottom, (int) (120f * d));
        Integer appliedOrig = st.mallTopMarginOrig.get(cand);
        if (appliedOrig != null
                && cand.getLayoutParams() instanceof ViewGroup.MarginLayoutParams) {
            // 已抬实例：lift 以已施加边距为准保持，不按抬后底边重算成 0。
            lift = ((ViewGroup.MarginLayoutParams) cand.getLayoutParams())
                    .bottomMargin - appliedOrig.intValue();
        }
        ViewParent par = cand.getParent();
        boolean parentScroll = par instanceof View
                && isScrollContainer((View) par);
        ViewGroup.LayoutParams lp = cand.getLayoutParams();
        if (!parentScroll && lp instanceof ViewGroup.MarginLayoutParams
                && lift > 0) {
            ViewGroup.MarginLayoutParams mp =
                    (ViewGroup.MarginLayoutParams) lp;
            Integer orig = st.mallTopMarginOrig.get(cand);
            if (orig == null) {
                orig = Integer.valueOf(mp.bottomMargin);
                st.mallTopMarginOrig.put(cand, orig);
            }
            int want = orig.intValue() + lift;
            if (mp.bottomMargin != want) {
                mp.bottomMargin = want;
                cand.setLayoutParams(mp);
            }
            matched.add(cand);
            String sig = "margin/" + cand.getClass().getSimpleName()
                    + "/" + lift;
            if (!sig.equals(st.mallTopSig)) {
                st.mallTopSig = sig;
                Glass.log("Dock:快手商城回顶钮 布局边距抬 类="
                        + cand.getClass().getSimpleName()
                        + " lift=" + lift + " 底边目标=" + targetBottom);
            }
        } else if (lift > 0) {
            // 父级滚动容器/无边距参数：translationY 记账抬（语义认钮
            // 仍是新判据），还原走 st.lifted 既有路。
            if (cand.getTranslationY() <= 24f * d) {
                KuaishouLayoutGuard.ownTranslationY(cand, 0f, -lift);
                if (cand.getTranslationY() != -lift) {
                    cand.setTranslationY(-lift);
                }
            }
            st.lifted.put(cand, (float) lift);
            matched.add(cand);
            String sig = "ty/" + cand.getClass().getSimpleName() + "/" + lift;
            if (!sig.equals(st.mallTopSig)) {
                st.mallTopSig = sig;
                Glass.log("Dock:快手商城回顶钮 位移抬(父级滚动/无边距) 类="
                        + cand.getClass().getSimpleName() + " lift=" + lift);
            }
        }
    }

    /** 商城回顶钮边距还原原值。 */
    private static void restoreMallTop(State st) {
        if (st.mallTopMarginOrig.isEmpty()) return;
        for (java.util.Map.Entry<View, Integer> e
                : new ArrayList<java.util.Map.Entry<View, Integer>>(
                        st.mallTopMarginOrig.entrySet())) {
            View v = e.getKey();
            try {
                ViewGroup.LayoutParams lp = v.getLayoutParams();
                if (lp instanceof ViewGroup.MarginLayoutParams) {
                    ViewGroup.MarginLayoutParams mp =
                            (ViewGroup.MarginLayoutParams) lp;
                    if (mp.bottomMargin != e.getValue().intValue()) {
                        mp.bottomMargin = e.getValue().intValue();
                        v.setLayoutParams(mp);
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        st.mallTopMarginOrig.clear();
    }

    /**
     * 进精选整页恢复原生：把频道延伸动过的层（高度/边距/padding/clip）、
     * 底带清扫摘过背景登记守卫的层、抬高过的控件全部按原值还原并注销
     * 登记，之后精选页一手不动（采样除外）。与评论打开时的还原同一
     * 口径，只是多 bandWrappers 整表注销——绘制前直摘不注销的话，
     * 还原完下一帧又被摘掉。返回还原层数供诊断。
     */
    private static int restoreFeedNative(State st) {
        int restored = 0;
        for (View v : new ArrayList<View>(st.extended.keySet())) {
            if (KuaishouLayoutGuard.restoreOrig(v)) restored++;
            Boolean clip = st.clipOrig.remove(v);
            if (clip != null && v instanceof ViewGroup) {
                ((ViewGroup) v).setClipToPadding(clip.booleanValue());
            }
            v.requestLayout();
        }
        st.extended.clear();
        st.clipOrig.clear();
        for (View w : new ArrayList<View>(st.bandWrappers.keySet())) {
            if (w != null) {
                KuaishouSelfMask.restoreBackground(w);
                restored++;
            }
        }
        st.bandWrappers.clear();
        restoreMallTail(st);
        restoreLifted(st);
        return restored;
    }

    /** 已抬控件全部还原原生位（精选恢复原生/我的页不抬时用）。 */
    private static void restoreLifted(State st) {
        restoreMallTop(st);
        if (st.lifted.isEmpty()) return;
        restoreViews(st, new ArrayList<View>(st.lifted.keySet()));
    }

    private static void restoreViews(State st, ArrayList<View> restore) {
        for (View v : restore) {
            Float prev = st.lifted.remove(v);
            KuaishouLayoutGuard.release(v, KuaishouLayoutGuard.TRANSLATION_Y);
            if (prev != null
                    && Math.abs(v.getTranslationY() + prev.floatValue()) <= 2f) {
                v.setTranslationY(0f);
            }
        }
    }

    /**
     * 内容卡片：高过 Dock（72dp）、带文字/图标/可点子项、非底栏祖先。
     * 我的页资料卡/入口卡滚进底带时几何上整宽贴底，旧判据当底色层
     * guardBackground 预登记逐帧摘背景/前景，卡片背景没了、滚回去
     * 不恢复（得物 2026-12-18 同病）。这类层一律不摘不登记。
     */
    private static boolean isContentCard(View v, View bar, float d) {
        try {
            if (!(v instanceof ViewGroup) || v.getHeight() <= 72f * d) return false;
            if (v == bar || containsView(v, bar) || containsView(bar, v)) return false;
            ArrayDeque<View> q = new ArrayDeque<View>();
            q.add(v);
            int budget = 160;
            while (!q.isEmpty() && budget-- > 0) {
                View c = q.poll();
                if (c != v && (c instanceof TextView
                        || c instanceof android.widget.ImageView || c.isClickable())) {
                    return true;
                }
                if (c instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) c;
                    for (int i = 0; i < g.getChildCount(); i++) q.add(g.getChildAt(i));
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static boolean isControl(View v, ViewGroup root, ViewGroup bar,
                                     int targetBottom, int nearTop, int seedTop,
                                     int rootH, float d) {
        int w = v.getWidth(), h = v.getHeight();
        if (w < 24f * d || h < 2f * d || h > 120f * d) return false;
        int bottom = rawBottom(v);
        if (bottom <= nearTop || bottom > rootH + 8f * d) return false;
        // 种子带（目标线往上 80dp）之外只认窄控件：右侧竖列项靠
        // 相邻链整列进组同量抬，宽卡片/文案块高处不进候选，
        // 防被竖列或底条链带抬、和别的控件撞位。
        if (bottom <= seedTop && w > 110f * d) return false;
        // 全宽薄条（进度条）照认；整宽矮工具条（关注页底部条一类）
        // 带可点内容也认——旧判据整条排除，它固定在屏底被 Dock 盖住
        // 点不到。无内容整宽层是底色带，归 clearChannelBand，不抬。
        if (w >= root.getWidth() * 0.9f && h > 16f * d
                && !(h <= 80f * d && bottom > targetBottom
                        && hasInteractiveContent(v))) return false;
        if (containsView(v, bar) || containsView(bar, v)) return false;
        if (inScrollContainer(v, root)) return false;
        return v.isClickable() || hasAnyContent(v);
    }

    /** 未抬底边（单次实测）：当前底边含自身 translationY，减掉即原始位。 */
    private static int rawBottom(View v) {
        int[] loc = new int[2];
        v.getLocationInWindow(loc);
        return loc[1] + v.getHeight() - (int) v.getTranslationY();
    }

    private static int find(int[] g, int i) {
        while (g[i] != i) { g[i] = g[g[i]]; i = g[i]; }
        return i;
    }

    private static void union(int[] g, int a, int b) {
        g[find(g, a)] = find(g, b);
    }

    /**
     * 滚动列表内的行不抬；视频页控件住在 ViewPager2 的横向 RecyclerView
     * 里，不能按列表排除。旧判据拿「整屏量级」认 pager：关注/消息页的
     * 纵向列表同样整屏高，底部行被当控件误抬、盖住/顶掉别的内容
     * （用户报关注、消息两页同病）。改按滚动方向分：纵向滚的
     * RecyclerView 是列表（排除），横向滚的是 pager 本体（放行）；
     * 反射读不到方向才退回整屏量级判据。
     */
    private static boolean inScrollContainer(View v, View root) {
        ViewParent p = v.getParent();
        int hops = 0;
        while (p instanceof View && p != root && hops++ < 12) {
            View pv = (View) p;
            String n = pv.getClass().getName();
            if (n.contains("RecyclerView")) {
                Boolean vertical = recyclerScrollsVertical(pv);
                if (vertical != null) {
                    if (vertical) return true;
                } else {
                    boolean pagerSized = pv.getHeight() >= root.getHeight() * 0.8f
                            && pv.getWidth() >= root.getWidth() * 0.9f;
                    if (!pagerSized) return true;
                }
            } else if (n.contains("ScrollView") || n.contains("ListView")) {
                return true;
            }
            p = pv.getParent();
        }
        return false;
    }

    /** RecyclerView 布局管理器滚动方向：true=纵向列表，false=横向 pager，null=读不到。 */
    private static Boolean recyclerScrollsVertical(View rv) {
        try {
            Object lm = rv.getClass().getMethod("getLayoutManager").invoke(rv);
            if (lm == null) return null;
            boolean vert = (Boolean) lm.getClass()
                    .getMethod("canScrollVertically").invoke(lm);
            boolean horiz = (Boolean) lm.getClass()
                    .getMethod("canScrollHorizontally").invoke(lm);
            if (vert && !horiz) return Boolean.TRUE;
            if (horiz && !vert) return Boolean.FALSE;
            return null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** 真底栏判据：可点且有文字；只有其一按纯底色带处理。 */
    private static boolean hasInteractiveContent(View v) {
        int budget = 120;
        boolean clickable = false, text = false;
        ArrayDeque<View> queue = new ArrayDeque<View>();
        queue.add(v);
        while (!queue.isEmpty() && budget-- > 0) {
            View cur = queue.poll();
            if (cur.isClickable()) clickable = true;
            if (cur instanceof TextView) {
                CharSequence t = ((TextView) cur).getText();
                if (t != null && t.length() > 0) text = true;
            }
            if (clickable && text) return true;
            if (cur instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) cur;
                for (int i = 0; i < g.getChildCount(); i++) queue.add(g.getChildAt(i));
            }
        }
        return false;
    }

    private static boolean hasAnyContent(View v) {
        int budget = 60;
        ArrayDeque<View> queue = new ArrayDeque<View>();
        queue.add(v);
        while (!queue.isEmpty() && budget-- > 0) {
            View cur = queue.poll();
            if (cur.isClickable()) return true;
            if (cur instanceof TextView) {
                CharSequence t = ((TextView) cur).getText();
                if (t != null && t.length() > 0) return true;
            }
            if (cur instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) cur;
                for (int i = 0; i < g.getChildCount(); i++) queue.add(g.getChildAt(i));
            }
        }
        return false;
    }

    private static boolean containsView(View parent, View child) {
        View cur = child;
        int hops = 0;
        while (cur != null && hops++ < 24) {
            if (cur == parent) return true;
            ViewParent p = cur.getParent();
            cur = p instanceof View ? (View) p : null;
        }
        return false;
    }

    // ------------------------------------------------------------ 展开抽屉

    /**
     * 首页左上角 / 我右上角展开的侧抽屉或顶部菜单是不是开着。
     * 两类几何认（只判不改，不动布局）：
     *  · 侧抽屉：贴左/右、宽 25%~96%、高 >45%、顶边在屏上部；
     *  · 顶部菜单：贴左/右、宽 25%~92%、高 28%~92%、顶边 ≤18%、
     *    含文字/可点内容（右上角下拉菜单多半是这种，旧判据高>50% 漏认）。
     * 整宽 feed（≥96%）/Pager/含原生底栏/Dock 层/shield 的容器不认。
     * 深度 ≤5、预算 1500（旧深度 3/预算 400 在大树里够不着面板）。
     */
    /** 频道页里的分类栏/列表住在 pager 里，不是抽屉；真抽屉挂在 decor 浅层。 */
    private static boolean insidePagerOrScroll(View v, View decor) {
        ViewParent p = v.getParent();
        int hops = 0;
        while (p instanceof View && p != decor && hops++ < 12) {
            String n = ((View) p).getClass().getName();
            if (n.contains("ViewPager") || n.contains("RecyclerView")
                    || n.contains("ScrollView")) return true;
            p = ((View) p).getParent();
        }
        return false;
    }

    /**
     * 评论面板开着没（2026-12-20 用户：点开评论 Dock 没有收起来）。
     * 快手没接 sheetOpen 能力位，显隐主路径评论判据恒假，精选视频格
     * 保留 Dock 直接返回，Dock 压在评论面板上。按评论类名+在屏几何认：
     * CommentSlide/CommentBottomEditor 可见且与屏幕相交（日志列表顶
     * 3032 在屏外是预置位，只认输入层/面板在屏内那一份）。
     */
    public static boolean commentSheetOpen(View decor) {
        boolean found = false;
        String foundInfo = "";
        try {
            if (decor instanceof ViewGroup
                    && decor.getWidth() > 0 && decor.getHeight() > 0) {
                int rootW = decor.getWidth(), rootH = decor.getHeight();
                // DFS 深优先+剪 GONE/自家玻璃：旧 BFS 6000 预算在大树里
                // 常在浅层耗尽、深层评论层时认到时认不到，Dock 闪现消失。
                ArrayDeque<View> stack = new ArrayDeque<View>();
                stack.add(decor);
                int budget = 9000;
                int[] loc = new int[2];
                while (!stack.isEmpty() && budget-- > 0 && !found) {
                    View v = stack.pollLast();
                    if (v == null) continue;
                    if (v.getClass().getName().startsWith("com.hoverbar.app")) continue;
                    if (v != decor && v.getVisibility() == View.GONE) continue;
                    String cn = v.getClass().getSimpleName();
                    if (v.isShown() && (cn.contains("CommentSlide")
                            || cn.contains("CommentBottomEditor"))) {
                        v.getLocationInWindow(loc);
                        if (loc[0] + v.getWidth() > 0 && loc[0] < rootW
                                && loc[1] < rootH
                                && loc[1] + v.getHeight() > rootH * 0.4f) {
                            found = true;
                            foundInfo = cn + " 顶=" + loc[1]
                                    + " 底=" + (loc[1] + v.getHeight())
                                    + "/" + rootH;
                            break;
                        }
                    }
                    if (v instanceof ViewGroup) {
                        ViewGroup g = (ViewGroup) v;
                        for (int i = g.getChildCount() - 1; i >= 0; i--) {
                            stack.add(g.getChildAt(i));
                        }
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        // 锁存稳定收起：面板滑动动画/回收重建期间证据会瞬时消失，
        // 旧判据当帧放行 Dock 闪现、下一拍又收起。确认开后证据
        // 消失须持续 ≥500ms（真关闭动画走完）才释放恢复 Dock；
        // 证据回来立刻续锁。恢复原生走同一判据（控制器委托本函数）。
        long now = android.os.SystemClock.uptimeMillis();
        boolean open;
        if (found) {
            commentLatched = true;
            commentAbsentSince = 0L;
            open = true;
        } else if (commentLatched) {
            if (commentAbsentSince == 0L) commentAbsentSince = now;
            if (now - commentAbsentSince >= 500L) {
                commentLatched = false;
                commentAbsentSince = 0L;
                open = false;
            } else {
                open = true;
            }
        } else {
            open = false;
        }
        String sig = open + "|" + found + "|" + foundInfo;
        if (!sig.equals(commentLatchSig)) {
            commentLatchSig = sig;
            Glass.log("Dock:快手评论面板=" + open
                    + (found ? " 证据=" + foundInfo
                            : commentLatched ? " 锁存保持(证据暂失)" : " 已释放"));
        }
        return open;
    }

    public static boolean drawerOpen(View decor, View bar, View shield, View layerView) {
        boolean open = false;
        String detail = "";
        String candKey = "";
        String near = "";
        try {
            if (decor instanceof ViewGroup && decor.getWidth() > 0 && decor.getHeight() > 0) {
                int sw = decor.getWidth(), sh = decor.getHeight();
                int[] dLoc = new int[2];
                decor.getLocationInWindow(dLoc);
                ArrayDeque<View> queue = new ArrayDeque<View>();
                ArrayDeque<Integer> depths = new ArrayDeque<Integer>();
                queue.add(decor); depths.add(0);
                int budget = 3000;
                while (!queue.isEmpty() && budget-- > 0 && !open) {
                    View v = queue.poll();
                    int depth = depths.poll();
                    // 首页左上角按钮开的抽屉没收（用户报）曾把候选放宽到
                    // 6 层/98% 宽 + 全高不因 pager 祖先排除，结果商城
                    // 分类栏/频道内容层（贴边、全高、宽近整屏）也被认
                    // 成抽屉，Dock 一下消失一下出现、其它页面也闪。
                    // 收紧两条：宽上限 92%（真抽屉/菜单不会近整屏宽，
                    // 内容层会）；必须叠在先行兄弟层之上（抽屉是盖
                    // 上去的浮层，分类栏/内容层是并排布局、不叠兄弟）。
                    if (v != decor && depth <= 6 && v.getVisibility() == View.VISIBLE
                            && (!insidePagerOrScroll(v, decor)
                                    || v.getHeight() > sh * 0.8f)
                            && v.getWidth() >= sw * 0.25f && v.getWidth() <= sw * 0.92f
                            && v.getHeight() > sh * 0.28f
                            && overlaysSibling(v)
                            && !v.getClass().getName().contains("ViewPager")
                            && !containsView(v, bar) && !containsView(v, layerView)
                            && !containsView(v, shield)
                            && (layerView == null || !containsView(layerView, v))) {
                        int[] loc = new int[2];
                        v.getLocationInWindow(loc);
                        int left = loc[0] - dLoc[0];
                        int right = left + v.getWidth();
                        int top = loc[1] - dLoc[1];
                        boolean stickLeft = left <= sw * 0.08f;
                        boolean stickRight = right >= sw * 0.92f;
                        boolean sideDrawer = v.getHeight() > sh * 0.45f
                                && top <= sh * 0.25f;
                        boolean topMenu = top <= sh * 0.18f
                                && v.getHeight() <= sh * 0.92f
                                && v.getWidth() <= sw * 0.92f
                                && hasAnyContent(v);
                        if ((stickLeft || stickRight) && (sideDrawer || topMenu)) {
                            open = true;
                            candKey = v.getClass().getSimpleName()
                                    + (stickLeft ? "L" : "R")
                                    + (sideDrawer ? "D" : "M");
                            detail = " 侧=" + (stickLeft ? "左" : "右")
                                    + " 类别=" + (sideDrawer ? "抽屉" : "菜单")
                                    + " 宽=" + v.getWidth() + "/" + sw
                                    + " 高=" + v.getHeight() + "/" + sh
                                    + " 类=" + v.getClass().getSimpleName();
                        } else if (near.isEmpty() && (stickLeft || stickRight)) {
                            near = v.getClass().getSimpleName()
                                    + " w=" + v.getWidth() + "/" + sw
                                    + " h=" + v.getHeight() + "/" + sh
                                    + " top=" + top;
                        }
                    }
                    if (!open && depth < 8 && v instanceof ViewGroup
                            && v.getVisibility() == View.VISIBLE) {
                        ViewGroup g = (ViewGroup) v;
                        for (int i = 0; i < g.getChildCount(); i++) {
                            queue.add(g.getChildAt(i));
                            depths.add(depth + 1);
                        }
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        // 迟滞确认：同一候选持续 ≥100ms 才真认（见 drawerCandSig）。
        // 候选消失立刻清账，关抽屉不延迟恢复。
        boolean confirmed = false;
        if (open) {
            long now = android.os.SystemClock.uptimeMillis();
            if (!candKey.equals(drawerCandSig)) {
                drawerCandSig = candKey;
                drawerCandSince = now;
            }
            confirmed = now - drawerCandSince >= 100L;
        } else {
            drawerCandSig = "";
            drawerCandSince = 0L;
        }
        String sig = confirmed + detail + "|" + near;
        if (!sig.equals(drawerSig)) {
            drawerSig = sig;
            Glass.log("Dock:快手抽屉/菜单展开=" + confirmed
                    + (open && !confirmed ? "(候选待确认)" : "")
                    + detail + " 近失=" + near);
        }
        return confirmed;
    }

    /**
     * 候选是不是盖在先行兄弟层之上的浮层：与某个先行可见兄弟
     * 重叠面积 ≥ 候选面积 40%。真抽屉/顶部菜单是后加的浮层，
     * 必然压住内容；商城分类栏、频道内容层与兄弟并排布局，
     * 重叠≈0。父层就是 decor 时先行兄弟是内容根（整屏），
     * 抽屉照样命中。
     */
    private static boolean overlaysSibling(View v) {
        ViewParent p = v.getParent();
        if (!(p instanceof ViewGroup)) return false;
        ViewGroup parent = (ViewGroup) p;
        int[] loc = new int[2];
        v.getLocationInWindow(loc);
        int left = loc[0], top = loc[1];
        int right = left + v.getWidth(), bottom = top + v.getHeight();
        long area = (long) v.getWidth() * v.getHeight();
        if (area <= 0) return false;
        int[] sLoc = new int[2];
        for (int i = 0; i < parent.getChildCount(); i++) {
            View s = parent.getChildAt(i);
            if (s == v) break;
            if (s.getVisibility() != View.VISIBLE
                    || s.getWidth() <= 0 || s.getHeight() <= 0) continue;
            s.getLocationInWindow(sLoc);
            int ow = Math.min(right, sLoc[0] + s.getWidth())
                    - Math.max(left, sLoc[0]);
            int oh = Math.min(bottom, sLoc[1] + s.getHeight())
                    - Math.max(top, sLoc[1]);
            if (ow > 0 && oh > 0 && (long) ow * oh >= area * 2 / 5) return true;
        }
        return false;
    }
}
