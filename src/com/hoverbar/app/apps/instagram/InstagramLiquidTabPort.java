package com.hoverbar.app.apps.instagram;
// 平台层拆分回归分类（2026-12-17 用户定）：LiquidTabPort 的Instagram自家一份，只服务本家；liquid 纯显示件不动。

import com.hoverbar.app.Glass;

import android.app.Activity;
import android.graphics.Rect;
import android.os.SystemClock;
import android.view.SurfaceView;
import android.view.TextureView;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Locale;
import java.util.WeakHashMap;

/**
 * LiquidTab 移植层（0.1.69）。
 *
 * 用户的要求：「把那套逻辑移植过来，抖音 / 淘宝 / 拼多多 / 闲鱼 / YouTube 保留我的 dock，
 * 其它全部照他的来（包括去除底色、显隐逻辑等等）」。
 *
 * 所以这里只放**能跨宿主复用、又在 LiquidTab 里真实存在的那几手**，一条一条对着它源码搬：
 *
 * ① 安装时清原生 chrome（GlassInstaller.install 那一段）
 *    · 底栏自己：背景置空、backgroundTintList 置空、底部 padding 归零；
 *    · 外壳：底栏上面那几层壳（高度不超过 196dp、宽度过半屏那种）背景一并置空，
 *      clipChildren / clipToPadding 放开 —— 底栏那一条「色带」很多时候根本不是底栏
 *      自己画的，是它外面那层壳画的；
 *    · 内容容器同样放开裁剪，玻璃的折射边缘才不会被切掉。
 *    我们以前的清扫是按「和底栏同几何的层」去找，漏的正是这几层壳（它们比底栏高）。
 *
 * ② 回收原生底栏占位（XhsNavigationState.removeNativeTabInset /
 *    TiebaNativeChrome.removeTiebaNativeTabInset / XianyuPageChrome.update）
 *    · 宿主把「底栏高度」当成页面根的下边距 / 下内边距留着时，底栏那一带下面是**空的**，
 *      玻璃画上去透出来只能是自己那层底 —— 这就是「底色怎么都去不掉」的另一半。
 *    · LiquidTab 的做法：只动「整宽 + 够高」的页面根，把等于底栏高度的下边距 / 下内边距
 *      归零，并放开 clipToPadding；行内的小控件一个都不碰。
 *    · 它踩过的坑也照搬了：只在几何签名变化时才做结构改动，不然每帧改一次边距，
 *      宿主就一直重排（它注释里写的是「会让玻璃层上下跳」）。
 *
 * ③ 底栏带内几何扫底（TiebaNavigationState.clearBottomBlock）
 *    · 600ms 一轮，从窗口根扫：整宽、落在「底栏上沿往上 72dp → 屏幕底」这一带、
 *      带背景 / 前景的层，摘掉背景（只摘 drawable，不动 alpha、不动子 View）。
 *    · 这一手专治「宿主隔一会儿 new 一个新层」——新的那层只要画在这一带就会被摘。
 *
 * 显隐这一块**没有重写**：我们 0.1.51 起就是「只由原生底栏自己决定」
 * （hostShowsDockSimple：另一个 Activity 压上来 / 原生底栏不在原位 / 被整页盖住），
 * 和 LiquidTab 让玻璃跟着原生底栏走是同一条原则，再叠一套只会互相打架。
 *
 * 通用三手只对 {@link Hosts#liquidPorted(String)} 为真的宿主生效；
 * 微信 / QQ 专用实现一行不碰。抖音声明 skipLiquidTabPort：这里只转发
 * 它的 applyChrome（移植层 DouyinBridge.apply），清外壳 / 回收占位 /
 * 扫底栏带一手都不碰（2026-12-17 审计：此前注释写抖音不碰、实际
 * suppressChrome 与 releaseReserve 还在抖音身上跑，现真关掉）。
 */
public final class InstagramLiquidTabPort {

    private InstagramLiquidTabPort() {
    }

    /** 每个 Activity 上次做「占位回收」时的几何签名（LiquidTab 也是这么防布局回环的）。 */
    private static final WeakHashMap<Activity, long[]> RESERVE_SIG = new WeakHashMap<Activity, long[]>();
    /** 每个 Activity 上次扫底栏带的时间。 */
    private static final WeakHashMap<Activity, Long> LAST_SWEEP = new WeakHashMap<Activity, Long>();
    /** 已经打过日志的宿主（同一个包只打一次，日志不至于刷屏）。 */
    private static final HashSet<String> LOGGED = new HashSet<String>();
    /** 扫底日志的节流：清一次打一行就够了，不然 600ms 一行会把日志刷满。 */
    private static final WeakHashMap<Activity, Long> LAST_CLEAR_LOG = new WeakHashMap<Activity, Long>();
    /** 占位回收/clip/底栏 padding 动过的原值（Reels 保留原生时还原）。
     *  旧版 releaseReserve 归零 bottomMargin/paddingBottom 不记账、
     *  suppressChrome 关 clip/清底栏 padding 不还原，进 Reels 只停跑，
     *  首页改的值残留进 Reels——底色/控件比原生高一截的一环。 */
    private static final WeakHashMap<View, int[]> RESERVE_ORIG = new WeakHashMap<View, int[]>();
    private static final WeakHashMap<View, boolean[]> CLIP_ORIG = new WeakHashMap<View, boolean[]>();
    private static final WeakHashMap<View, Integer> BAR_PAD_ORIG = new WeakHashMap<View, Integer>();

    private static void recordReserve(View v) {
        if (RESERVE_ORIG.containsKey(v)) return;
        ViewGroup.LayoutParams lp = v.getLayoutParams();
        int m = lp instanceof ViewGroup.MarginLayoutParams
                ? ((ViewGroup.MarginLayoutParams) lp).bottomMargin : 0;
        int clip = v instanceof ViewGroup
                ? (((ViewGroup) v).getClipToPadding() ? 1 : 0) : 0;
        RESERVE_ORIG.put(v, new int[]{m, v.getPaddingBottom(), clip});
    }

    /** Reels 保留原生：占位/clip/底栏 padding 按原值还原并清签名，
     *  离开 Reels 后 maintain 重新回收（与窗口链还原对称）。 */
    private static void restoreReserveNative(Activity act, ViewGroup bar) {
        boolean any = false;
        for (View v : new ArrayList<View>(RESERVE_ORIG.keySet())) {
            int[] o = RESERVE_ORIG.get(v);
            if (v == null || o == null || !v.isAttachedToWindow()) continue;
            try {
                ViewGroup.LayoutParams lp = v.getLayoutParams();
                if (lp instanceof ViewGroup.MarginLayoutParams
                        && ((ViewGroup.MarginLayoutParams) lp).bottomMargin != o[0]) {
                    ((ViewGroup.MarginLayoutParams) lp).bottomMargin = o[0];
                    v.setLayoutParams(lp);
                    any = true;
                }
                if (v.getPaddingBottom() != o[1]) {
                    v.setPadding(v.getPaddingLeft(), v.getPaddingTop(),
                            v.getPaddingRight(), o[1]);
                    any = true;
                }
                if (v instanceof ViewGroup
                        && ((ViewGroup) v).getClipToPadding() != (o[2] != 0)) {
                    ((ViewGroup) v).setClipToPadding(o[2] != 0);
                    any = true;
                }
            } catch (Throwable ignored) {
            }
        }
        RESERVE_ORIG.clear();
        for (View v : new ArrayList<View>(CLIP_ORIG.keySet())) {
            boolean[] o = CLIP_ORIG.get(v);
            if (v == null || o == null || !(v instanceof ViewGroup)
                    || !v.isAttachedToWindow()) continue;
            try {
                ViewGroup g = (ViewGroup) v;
                if (g.getClipChildren() != o[0]) { g.setClipChildren(o[0]); any = true; }
                if (g.getClipToPadding() != o[1]) { g.setClipToPadding(o[1]); any = true; }
            } catch (Throwable ignored) {
            }
        }
        CLIP_ORIG.clear();
        Integer barPad = BAR_PAD_ORIG.remove(bar);
        if (barPad != null && bar.getPaddingBottom() != barPad) {
            bar.setPadding(bar.getPaddingLeft(), bar.getPaddingTop(),
                    bar.getPaddingRight(), barPad);
            any = true;
        }
        RESERVE_SIG.remove(act);
        if (any) Glass.log("Dock:Instagram 占位/clip 已还原（Reels 保留原生）");
    }

    /**
     * 每轮的维护入口：清 chrome → 回收占位 → 扫底栏带。
     *
     * 全都是幂等的、都带节流，失败了就安静跳过 —— 这一层绝不能把宿主弄崩。
     */
    public static void maintain(Activity act, ViewGroup bar, int origBarH,
                         boolean keepNativeVideo) {
        maintain(act, bar, origBarH, keepNativeVideo, false);
    }

    /** force=底色急扫窗：扫带节流 600ms→200ms，出现即定。 */
    public static void maintain(Activity act, ViewGroup bar, int origBarH,
                         boolean keepNativeVideo, boolean force) {
        if (act == null || bar == null) return;
        String pkg;
        try {
            pkg = act.getPackageName();
        } catch (Throwable t) {
            return;
        }
        if (!(!new InstagramAdapter().dedicated() && !new InstagramAdapter().skipLiquidTabPort())) {
            // 不走通用三手的宿主（抖音）：只转发自家页面规则，节拍与
            // 此前一致（tick%2 与换底栏节点时各一轮），其余不碰。
            if (new InstagramAdapter().hasLiquidTabRules()) {
                try {
                    com.hoverbar.app.apps.instagram.InstagramHostChrome.apply(act, bar, origBarH);
                } catch (Throwable ignored) {
                }
            }
            return;
        }
        // 视频区保留原生（用户 2026-12-17 定七家）：外壳底色不摘、占位不
        // 回收、底栏带不扫；自家页面规则照跑（各家自己停抬高并还原）。
        // 只停跑不还原，首页回收的占位/clip 残留进 Reels（底色比原生
        // 高一点），进 Reels 先按原值还原。
        if (keepNativeVideo) {
            try {
                restoreReserveNative(act, bar);
            } catch (Throwable ignored) {
            }
        }
        try {
            suppressChrome(act, bar, keepNativeVideo);
        } catch (Throwable ignored) {
        }
        // 0.1.71（用户第 5 条：拼多多「错过等一年」还是闪）：
        // 拼多多的页面是 RN(Yoga) 渲染、每帧成批换实例，**只要有人动它的布局或树它就重排一次**。
        // LiquidTab 那份 pdd 适配也只做三件事：压底栏本身、压那条分隔线、
        // 给「聊天 / 领券 / 个人中心」把主内容的下边距还回去。
        // 所以这一家不再走「回收占位」和「扫底栏带」这两条通用路（它们每 600ms 改一次边距 /
        // 摘一次背景），页面结构只由 apps/pdd/PddChrome 管。
        // 0.2.3：收进能力位（layoutSensitive）—— 平台层不再点名拼多多。
        boolean pddHost = new InstagramAdapter().layoutSensitive();
        if (!pddHost && !keepNativeVideo) {
            try {
                releaseReserve(act, bar, origBarH);
            } catch (Throwable ignored) {
            }
        }
        // 0.1.70：抖音 / 淘宝 / 拼多多 / 闲鱼 / YouTube 这五家的**页面结构**按 LiquidTab
        // 各自的适配目录处理（拼多多的聊天/领券页占位、闲鱼的 pager 页根、YouTube 的 Shorts）。
        // 只有页面结构，渲染和 dock 还是我们自己的。
        if (new InstagramAdapter().hasLiquidTabRules()) {
            try {
                com.hoverbar.app.apps.instagram.InstagramHostChrome.apply(act, bar, origBarH);
            } catch (Throwable ignored) {
            }
        }
        if (!pddHost && !keepNativeVideo) {
            try {
                sweepBand(act, bar, origBarH, force);
            } catch (Throwable ignored) {
            }
        }
    }

    // ---------------------------------------------------------------- ① 清原生 chrome

    private static void suppressChrome(Activity act, ViewGroup bar,
                                       boolean keepNativeVideo) {
        View contentV = act.findViewById(android.R.id.content);
        if (contentV instanceof ViewGroup && !keepNativeVideo) {
            ViewGroup content = (ViewGroup) contentV;
            // 玻璃的折射 / 内阴影会溢出底栏边界，容器必须放开裁剪（LiquidTab 装完必做的一步）。
            // 原值记账，Reels 还原（旧版不记，进 Reels clip 一直关着）。
            if (!CLIP_ORIG.containsKey(content)) {
                CLIP_ORIG.put(content, new boolean[]{
                        content.getClipChildren(), content.getClipToPadding()});
            }
            if (content.getClipChildren() && content.getChildCount() > 0) content.setClipChildren(false);
            if (content.getClipToPadding()) content.setClipToPadding(false);
        }

        // 底栏自己：底色 / 着色。
        if (bar.getBackground() != null) InstagramSelfMask.clearBackground(bar);
        try {
            if (bar.getBackgroundTintList() != null) bar.setBackgroundTintList(null);
        } catch (Throwable ignored) {
        }
        // 底栏的下内边距归零：LiquidTab 是给「底栏自己就是一条纯色胶囊」那种布局做的。
        // 我们这五家（抖音 / 淘宝 / 拼多多 / 闲鱼 / YouTube）的图标位置是从原生底栏里抓的，
        // 动它内边距会让图标整体往上跳，所以这几家不碰 —— 底色照清，几何不动。
        if (!keepNativeVideo && bar.getPaddingBottom() != 0
                && !keepsNativeBarPadding(act.getPackageName())) {
            if (!BAR_PAD_ORIG.containsKey(bar)) {
                BAR_PAD_ORIG.put(bar, bar.getPaddingBottom());
            }
            bar.setPadding(bar.getPaddingLeft(), bar.getPaddingTop(), bar.getPaddingRight(), 0);
        }

        // 视频区保留原生：外壳底色不摘（底栏自己上面已摘，Dock 替换需要）。
        if (keepNativeVideo) return;
        // 外壳：底栏和内容之间那几层「只有底栏那么高」的壳，底色常常是它们画的。
        float d = act.getResources().getDisplayMetrics().density;
        int maxShellH = (int) (196f * d);
        int contentW = contentV != null && contentV.getWidth() > 0 ? contentV.getWidth() : bar.getWidth();
        ViewGroup parent = bar.getParent() instanceof ViewGroup ? (ViewGroup) bar.getParent() : null;
        int hops = 0;
        while (parent != null && hops < 4) {
            boolean isContent = parent.getId() == android.R.id.content
                    || (contentV != null && parent == contentV);
            if (!isContent && parent.getHeight() > 0 && parent.getHeight() <= maxShellH
                    && parent.getWidth() >= contentW * 0.5f) {
                if (parent.getBackground() != null) InstagramSelfMask.clearBackground(parent);
                try {
                    if (parent.getBackgroundTintList() != null) parent.setBackgroundTintList(null);
                } catch (Throwable ignored) {
                }
                if (!CLIP_ORIG.containsKey(parent)) {
                    CLIP_ORIG.put(parent, new boolean[]{
                            parent.getClipChildren(), parent.getClipToPadding()});
                }
                if (parent.getClipChildren()) parent.setClipChildren(false);
                if (parent.getClipToPadding()) parent.setClipToPadding(false);
            }
            ViewParent up = parent.getParent();
            parent = up instanceof ViewGroup ? (ViewGroup) up : null;
            hops++;
        }
    }

    /**
     * 这五家的原生底栏里，图标位置是从宿主那儿抓的，底栏自己的下内边距不能动
     * （动了整排图标会往上跳）。番茄不在这条里 —— 它的底栏是我们自己接管的那几家里
     * 最依赖「padding 归零」的，照旧清。
     */
    private static boolean keepsNativeBarPadding(String pkg) {
        // 0.1.76（用户第 8 条）：抖音退出移植层 —— 它的页面逻辑只跑 LiquidTab 那份控制器。
        // 0.2.3：这四家各自在 Adapter 里声明（keepsBarPadding）。
        return new InstagramAdapter().keepsBarPadding();
    }

    // ---------------------------------------------------------------- ② 回收原生占位

    private static void releaseReserve(Activity act, ViewGroup bar, int origBarH) {
        View contentV = act.findViewById(android.R.id.content);
        if (!(contentV instanceof ViewGroup)) return;
        ViewGroup content = (ViewGroup) contentV;

        // 我们自己把底栏高度归零过的（小红书 / 闲鱼 / 番茄 / 阿里云盘那四家），
        // 布局那边已经由 applyZeroBar 处理，这里再动一次就是重复手术，跳过。
        try {
            ViewGroup.LayoutParams blp = bar.getLayoutParams();
            if (blp != null && blp.height == 0) return;
        } catch (Throwable ignored) {
        }

        int reserve = bar.getHeight() > 0 ? bar.getHeight() : origBarH;
        if (reserve <= 0) return;

        Rect band = bandRect(bar, origBarH);
        if (band.height() <= 0) return;

        long sig = (((long) content.getWidth() * 31L + content.getHeight()) * 31L + reserve) * 31L + band.top;
        long[] prev = RESERVE_SIG.get(act);
        if (prev != null && prev.length > 0 && prev[0] == sig) return;

        int[] fixed = new int[1];
        scanReserve(content, bar, reserve, fixed, 0);
        RESERVE_SIG.put(act, new long[]{sig});

        if (fixed[0] > 0) {
            Glass.log("Dock:LiquidTab移植 —— 回收原生底栏占位 " + fixed[0] + " 处（"
                    + new InstagramAdapter().shortName() + "）");
            if (LOGGED.add("reserve:" + act.getPackageName())) {
                Glass.log("Dock:LiquidTab移植 —— " + new InstagramAdapter().label()
                        + " 走移植层（清 chrome / 回收占位 / 扫底栏带）");
            }
        }
    }

    private static void scanReserve(ViewGroup parent, View bar, int reserve, int[] fixed, int depth) {
        if (depth > 3) return;
        float d = parent.getResources().getDisplayMetrics().density;
        int tolerance = Math.max(2, (int) (2f * d));
        int parentW = parent.getWidth();
        if (parentW <= 0) return;
        int count = parent.getChildCount();
        for (int i = 0; i < count; i++) {
            View child = parent.getChildAt(i);
            if (child == null || child == bar) continue;
            if (child.getVisibility() != View.VISIBLE) continue;
            int w = child.getWidth();
            // 只碰整宽的那几层：页面根 / 分页容器。行内控件、卡片、按钮一律不动。
            boolean fullWidth = w > 0 && w >= parentW * 0.86f;
            if (fullWidth) {
                try {
                    ViewGroup.LayoutParams lp = child.getLayoutParams();
                    if (lp instanceof ViewGroup.MarginLayoutParams) {
                        ViewGroup.MarginLayoutParams m = (ViewGroup.MarginLayoutParams) lp;
                        if (m.bottomMargin >= reserve - tolerance && m.bottomMargin <= reserve + tolerance) {
                            recordReserve(child);
                            m.bottomMargin = 0;
                            child.setLayoutParams(m);
                            fixed[0]++;
                        }
                    }
                    // 页面根把底栏高度当下内边距留着：只在「整宽 + 够高」的页根上归零。
                    int pb = child.getPaddingBottom();
                    if (depth <= 1 && child instanceof ViewGroup
                            && pb >= reserve - tolerance && pb <= reserve + tolerance
                            && child.getHeight() >= parent.getHeight() * 0.5f) {
                        recordReserve(child);
                        child.setPadding(child.getPaddingLeft(), child.getPaddingTop(),
                                child.getPaddingRight(), 0);
                        ((ViewGroup) child).setClipToPadding(false);
                        fixed[0]++;
                    }
                } catch (Throwable ignored) {
                }
            }
            if (child instanceof ViewGroup && (fullWidth || depth == 0)) {
                scanReserve((ViewGroup) child, bar, reserve, fixed, depth + 1);
            }
        }
    }

    // ---------------------------------------------------------------- ③ 扫底栏带

    private static void sweepBand(Activity act, ViewGroup bar, int origBarH, boolean force) {
        // onlyOwnBar 的宿主（抖音/Instagram）页面节点一个都不碰：这一扫
        // 按几何摘「整宽+贴底」的层，信息流帖子下方滚过底栏带时正中判据，
        // 摘完登记、宿主重绑刷回后又被改压 alpha，点赞/评论/简介整块消失
        // （IG 2026-12-17 用户报）。底栏自己在 chain 里本来就被排除，
        // 这一扫对这类宿主只会误伤内容，整段跳过。
        try {
            if (new InstagramAdapter().onlyOwnBar()) return;
        } catch (Throwable ignored) {
        }
        long now = SystemClock.uptimeMillis();
        // 0.2.3：整屏长列表的宿主（番茄那类）扫得太重，靠 looseGrow 那一档降频。
        boolean novel = new InstagramAdapter().looseGrow();
        // 番茄小说这一类「一屏幕长列表」的宿主，整棵树扫一遍太重（用户报的卡顿）。
        // 底色那一带又是静态的，没必要 600ms 一轮 —— 放到 1.5 秒，并且节点上限砍到 700。
        long interval = force ? 200L : (novel ? 2200L : 600L);
        Long last = LAST_SWEEP.get(act);
        if (last != null && now - last < interval) return;
        LAST_SWEEP.put(act, now);

        View rootV = bar.getRootView();
        if (!(rootV instanceof ViewGroup)) return;
        ViewGroup root = (ViewGroup) rootV;
        int rw = root.getWidth();
        int rh = root.getHeight();
        if (rw <= 0 || rh <= 0) return;

        Rect band = bandRect(bar, origBarH);
        if (band.height() <= 0) return;

        float d = act.getResources().getDisplayMetrics().density;
        int widthSlack = (int) (144f * d);      // 左右各差 144dp 以内仍算整宽
        // 起算线：底栏上沿再往上「一个底栏高度」。
        // LiquidTab 的 clearBottomBlock 收得更紧（只从底栏下沿 -48dp 起算），但那一条只够
        // 清系统导航栏那一带；用户报的色带是跟着底栏一起上来的一条，所以往上放一个底栏高度，
        // 再高就属于页面容器了 —— 那种整块白的页根摘掉背景会把整页弄花。
        int above = band.height() > 0 ? band.height() : (int) (72f * d);
        int bottomSlack = (int) (56f * d);      // 底边必须贴到屏底附近
        int minH = (int) (18f * d);
        int maxH = Math.max(band.height() * 3, (int) (160f * d));

        // 底栏自己那条链（底栏 + 它的祖先）不碰：那是给玻璃让位的地方，不是要摘的装饰层。
        HashSet<View> chain = new HashSet<View>();
        View cur = bar;
        int guard = 0;
        while (cur != null && guard++ < 40) {
            chain.add(cur);
            ViewParent p = cur.getParent();
            cur = p instanceof View ? (View) p : null;
        }

        ArrayList<View> stack = new ArrayList<View>();
        stack.add(root);
        int visited = 0;
        int cleared = 0;
        int maxVisited = novel ? 500 : 1500;
        while (!stack.isEmpty() && visited++ < maxVisited) {
            View v = stack.remove(stack.size() - 1);
            if (v == null || chain.contains(v)) continue;
            if (v.getVisibility() != View.VISIBLE) continue;
            // 这一层（以及它下面所有东西）的可见矩形：整棵子树都落在这一带以外就直接剪掉，
            // 大页面上这一步能把一次扫描从两千多个节点砍到几十个。
            Rect r = new Rect();
            if (!v.getGlobalVisibleRect(r)) continue;
            if (r.bottom < band.top - above) continue;
            if (r.top > rh) continue;
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                int n = g.getChildCount();
                for (int i = 0; i < n; i++) stack.add(g.getChildAt(i));
            }
            if (v == root) continue;
            if (v.getBackground() == null && v.getForeground() == null) continue;
            if (r.width() < rw - widthSlack) continue;
            if (r.top < band.top - above) continue;
            if (r.bottom < rh - bottomSlack) continue;
            if (r.height() < minH || r.height() > maxH) continue;
            if (isContentLike(v)) continue;
            InstagramSelfMask.clearBackground(v);
            cleared++;
        }
        if (cleared > 0) {
            Long prevLog = LAST_CLEAR_LOG.get(act);
            if (prevLog == null || now - prevLog > 5000L) {
                LAST_CLEAR_LOG.put(act, now);
                Glass.log("Dock:LiquidTab移植 —— 底栏带内清掉 " + cleared + " 层底色（"
                        + new InstagramAdapter().shortName() + "）");
            }
        }
    }

    /**
     * 这些层是内容 / 画面 / 播放器：整宽贴底也不能摘（摘了就是画面缺一块）。
     * LiquidTab 的 clearBottomBlock 同样只处理「装饰块」，这里把它那条判断写细一点。
     */
    private static boolean isContentLike(View v) {
        if (v instanceof EditText || v instanceof TextView || v instanceof ImageView) return true;
        if (v instanceof SurfaceView || v instanceof TextureView) return true;
        String name = v.getClass().getName();
        String low = name.toLowerCase(Locale.US);
        return low.contains("surface") || low.contains("texture") || low.contains("player")
                || low.contains("video") || low.contains("webview") || low.contains("recycler")
                || low.contains("listview") || low.contains("scroll") || low.contains("pager")
                || low.contains("image") || low.contains("compose") || low.contains("canvas")
                || low.contains("edit");
    }

    /**
     * 底栏所在的「那一条」，窗口坐标。
     *
     * 小红花 / 闲鱼 / 番茄 / 阿里云盘这几家被我们做过「高度归零」（宿主以为这一页没有底栏），
     * 这时 bar 的实际高度是 0；但那一带该清扫的范围还是原来的高度，所以用记下来的
     * origBarH 从底边往上还原（GlassDockController.barGeometryOk 也是同一个还原方式）。
     */
    private static Rect bandRect(View bar, int origBarH) {
        Rect r = windowRect(bar);
        if (r.height() > 0) return r;
        if (origBarH <= 0) return r;
        int bottom = r.bottom;
        try {
            int[] loc = new int[2];
            bar.getLocationInWindow(loc);
            bottom = loc[1] + Math.max(bar.getHeight(), 0);
        } catch (Throwable ignored) {
        }
        r.set(r.left, bottom - origBarH, r.right, bottom);
        return r;
    }

    private static Rect windowRect(View v) {
        Rect r = new Rect();
        if (v == null) return r;
        try {
            int[] loc = new int[2];
            v.getLocationInWindow(loc);
            r.set(loc[0], loc[1], loc[0] + v.getWidth(), loc[1] + v.getHeight());
        } catch (Throwable ignored) {
        }
        return r;
    }
}
