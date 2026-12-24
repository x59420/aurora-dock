package com.hoverbar.app.apps.instagram;

import android.app.Activity;
import android.content.res.Resources;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import android.widget.LinearLayout;

import com.hoverbar.app.Glass;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.WeakHashMap;

/**
 * Instagram 内容铺到屏底：把 pager / 主容器那条链延伸到窗口底边，
 * 同时把 Reels 的 overlay 锚点补回原生位置。
 *
 * 现象一（2026-12-16 用户截图）：Reels 视频下方一大块黑 —— pager 停在原生
 * tab_bar 上沿，tab_bar 被我们 alpha 遮罩后，那一条只剩黑底，Dock 上方留黑带。
 * 现象二（0.2.22 真机）：黑带消了，但 Reels 右侧操作栏 / 文案 / 作者行
 * 跟着下沉到 Dock 背后。根因是延伸把 pager 拉高了原生栏那么一截，
 * Reels item 跟着变高，而 overlay 是锚在 item 底边的（item 内部并没有
 * 替我们预留 tab_bar 的 bottom padding，原生靠 pager 本身停在栏上沿）。
 *
 * 这里照 LiquidTab 的 IG 适配（extendFeedUnderGlassBar）做最小延伸：
 * 只动 swipeable_tab_view_pager 与 layout_container_main 这条祖先链 ——
 * height=MATCH_PARENT、bottomMargin=0、父容器 paddingBottom（<=60dp，
 * 就是给 tab_bar 预留的那截）清零。不归零底栏、不套负边距：
 * feed 只是多露一截列表（不放大），Reels 视频面铺到 Dock 背后。
 *
 * 现象三（0.2.23 真机）：Reels 右侧操作栏 / 文案先出现在最下面再跳回原位，
 * 有时反复跳；顶部控件会消失；首页 feed 的头像 / 名称 / 简介经常不见。
 * 旧补偿是 tick（400ms）轮询 + 按瞬时窗口位置判「贴底」+ 不贴底就还原，
 * 三个毛病都出在这里：
 * ① 首帧下沉：新 item 绑定后 overlay translationY=0，先按延伸后的底边画，
 *    最长等 400ms 下一轮 tick 才拉回 —— 就是「先在最下面再跳回」。
 * ② 反复跳：判据用含 translation 的窗口坐标，补偿后底边上移 ext，
 *    原生底边距大于 ext/2 的组件补偿后跌出判据带，下一轮被还原、
 *    再下一轮又补偿，400ms 周期振荡；上下滑页时 overlay 位置瞬时离开
 *    判据带也会被还原、落定又补偿；hasPrimary 随 item 绑定/回收翻转，
 *    兜底组件跟着反复补偿/还原。
 * ③ feed 误伤：clips_caption/author 兜底 id 在 feed 帖子里也存在，
 *    主组件不在树里时（还没进过 Reels 页）hasPrimary=false，feed 里
 *    贴近屏底的简介/作者行（头像+名称）被上移 ext 压到媒体图下面或被
 *    item 裁掉 —— 头像、名称、简介「消失」，滚动后还原又跳回来。
 *
 * 现在的补偿收窄到只作用 Reels 的主组件（clips_ufi_component /
 * clips_media_info_component，clips item 专属，feed 帖子里没有）：
 * 兜底 id 只在主组件 id 根本解析不到（宿主改名）时才启用，
 * 主组件 id 在，feed 一个像素都不碰，也不再有「还原」分支去动
 * 我们没设过的 translation。相邻 item 的主组件一并预补偿，
 * 滑入时不下沉；它们不在 feed 页，不影响 feed。
 *
 * 同步生效：发现 overlay 时立刻设补偿，并给它挂 attach / layout /
 * draw 同步守卫 —— 宿主绑定、回收、重置 translation 后，
 * 在同一帧绘制前就补回，不再有下沉帧。守卫只在值偏离目标时写：
 * 宿主自己写 translation（动画/隐藏）时按写入方式区分并锁定模式——
 * 绝对值写入（animator/Litho 过渡）就把补偿叠加在宿主值之上跟随，
 * 从当前值渐变的写入（ViewPropertyAnimator）按动画进度斜坡叠加补偿，
 * 回到 0（绑定重置/动画落点）时重新叠加补偿。不与宿主动画互抢。
 *
 * 顶部控件消失：延伸链旧版无条件把每一层祖先 height 拉满，
 * 祖先若是竖排 LinearLayout 且还有可见兄弟（顶部栏一类），
 * MATCH_PARENT 会把后面的兄弟挤出屏外；小尺寸包装层被拉满同理。
 * 现在加两道守卫：竖排 LinearLayout 有可见兄弟时不拉 height
 * （只清 margin/padding 让 weight 分配），已布局且矮于半屏的
 * 祖先层不拉 height、父容器矮于半屏不清 paddingBottom。
 * 另打一行链结构诊断日志，真机再消失时能对着日志看是哪一层。
 *
 * 现象四（0.2.24 真机）：大跳没了，控件还轻微跳动。排查出四个残余来源：
 * ① 发现扫描被 16ms 节流挡在帧外：新 item 绑定那一帧若距上次扫描不足
 *    16ms（120Hz 屏一帧才 8.3ms），扫描推迟到下一帧，首帧下沉 ext 一闪。
 * ② 守卫挂在 pre-draw：宿主若在自己的 pre-draw / layout 回调里写
 *    translation（注册比我们晚、执行在我们之后），那一帧按宿主原值画、
 *    下一帧才被守卫拉回，动画/滚动期间反复一帧下沉。
 * ③ sync 按单帧 delta 大小分类宿主写入且不锁定：相对动画
 *    （ViewPropertyAnimator 从当前补偿值出发）全程跟随不补偿，动画结束
 *    补偿丢失、下沉 ext，直到宿主重置才跳回；delta 在阈值附近翻转时
 *    模式中途切换，一帧跳 ext。
 * ④ 延伸链守卫每轮 tick 按瞬时高度/兄弟可见性重判：宿主重置
 *    LayoutParams/padding 后，若这一轮守卫恰好翻转就不重新延伸，
 *    pager 高度在两轮 tick 间来回，overlay 锚点跟着跳。
 * 对应修法：扫描改在 global-layout 阶段同帧执行（pre-draw 兜底，
 * 不再时间节流）；守卫改挂 draw 阶段（dispatchOnDraw 在一切
 * animator/layout/pre-draw 写入之后、真正绘制之前，是同帧最后写入位）；
 * 宿主动画模式在首帧分类后锁定到动画结束，相对动画按进度斜坡叠加
 * 补偿、结束时已对齐不跳；延伸决策粘性化，延过一层就一直重新断言，
 * 守卫只管第一次。补偿量优先取稳定的 origBarH 而非瞬时栏高。
 *
 * 现象五（0.2.25 真机）：左侧头像/名称/简介刚打开被 Dock 压住，
 * 翻到下一个视频时从底部抬高有过程，右侧操作栏没问题。左侧
 * media_info 异步挂载（作者/文案绑定晚于右侧静态图标），挂载
 * 不在布局阶段时扫描等下一轮 tick 才发现，首帧压在 Dock 下；
 * 宿主入场滑动被补偿跟随，表现为升起过程。补偿量只回原生锚点
 * 也不够：Dock 64dp 与原生栏同中心、上沿更高，底边仍贴 Dock。
 * 修法：media_info 额外上抬到 Dock 上沿上方 4dp（当前 item
 * 几何量出、锁存共用，相邻 item 预补偿同量）；发现扫描加 draw
 * 阶段爆发窗，ufi 在而 media_info 缺席时每帧 draw 前扫，异步
 * 挂载同帧发现同帧补偿；入场滑动（hostBase 正值且不再增大）
 * 钉住固定抬高位不跟随升起，新 item 出现即在抬高位，宿主
 * 下移隐藏（hostBase 持续增大）仍跟随。
 *
 * 现象六（0.2.28 真机）：抬高有的高有的低。旧总量是公式量
 * ext+extra（假设最下控件底边恰在延伸后的屏底、原生锚点恰在
 * rootH-ext），入口路径不同（pager 已满高/未延到位）锚点就偏；
 * extra 又每轮 tick 按瞬时 dockTop/rootH 重算，键盘/导航栏让
 * visibleFrame 一变目标就跳；入场钉住只管 media_info，操作栏/
 * 进度条的入场偏移残留在 hostBase 里逐条视频不一样。改番茄
 * 合并法单次实测：量当前 item 组内控件未抬底边，最下那颗到
 * Dock 上方 4dp 的差就是全组统一上抬量，绝对设定、幂等重算；
 * 测量须连续两扫稳定才接受（滑页途中底边在动，不跟）；入场
 * 钉住扩到全部主组件；dockTop 锁存拒绝键盘式大跳。
 *
 * 现象七（0.2.30 日志 22:23-22:24，用户：控件还是跳、首条左侧消失）：
 * 实测上抬量在 32→279→124→243→312→205px 间反复横跳——量到的
 * 「最下底边」随在场组件变（延伸未落位时量到 2492、media 在场
 * 2739、只有 ufi 时 2584、进度条在场 2772），候选两扫稳定就接受，
 * 量一变全体控件跟着跳；首扫 32px 时左侧 media 底边压进 Dock
 * 玻璃后，看着消失，下一条量到 279 才正常。改法：上抬量以确定
 * 公式 ext+extra（=屏底到 Dock 上方 4dp）为下限锁存，实测只许
 * 往上补、不许往下改，几何基准（rootH/dockTop/ext）大变才重置。
 * 控件位置从此与在场组件无关，首帧即在固定抬高位。
 *
 * 现象八（2026-12-17 01:42 用户）：搜索 / 首页点进的视频控件不需要抬高，
 * 只有 Reels 才抬。日志 01:40:46 起点入视频时「Dock 收起（原生底栏不在
 * 原位）」反复出现——推入的 clips viewer 里原生栏和 Dock 都不在，控件
 * 原生锚点就在屏底，再抬一截只会悬空。旧补偿对 pager 里所有 clips
 * 主组件无条件上抬，分不清入口。区分法：overlay 所在 pager 页 =
 * 当前选中格 + 页根窗口左偏移 / 屏宽（相邻页 ±1，当前页 0）；页号 ==
 * Reels 格（1）才抬，搜索（3）/ 首页（0）/ 个人主页（4）页里推入的
 * viewer 不抬、原样还给宿主 translation；不在 pager 子树里的
 * （推入层挂在 pager 外 / 回收复用）同样不抬。选中格从原生底栏
 * isSelected 中心位置读（与平台 feedCollapse 同一读法，日志里 Reels
 * 收起成按钮证明读得到），scan/sync 时节流刷新，切回 Reels 首帧即抬；
 * 相邻 Reels 页预补偿保留，滑入不下沉。实测上抬量也只量 Reels 页
 * 组件，推入 viewer 的屏底锚点不许把锁存量顶大。
 */
public final class InstagramExtend {

    private InstagramExtend() {}

    private static int pagerId;
    private static int mainId;
    /** Reels overlay 组件 id（右侧操作栏 / 左下媒体信息 / 兜底文案 / 作者），0 = 还没解析。 */
    private static int[] overlayIds;
    private static boolean logged;
    private static boolean loggedComp;
    private static int chainLogs;
    private static boolean loggedFeedSkip;

    /** 延伸量（原生栏高度）锁存：栏高瞬时波动不许让补偿目标跟着跳。 */
    private static int extLatch;
    private static int extCandidate;
    private static int extCandidateHits;
    private static int rootHCache;
    private static int rootWCache;
    private static int prevRootH;
    private static WeakReference<View> pagerRef;
    private static long lastScanAt;
    private static boolean layoutDirty;
    /** Dock 上沿（窗口坐标）与密度：media_info 额外上抬的几何基准。 */
    private static int dockTopLatch;
    private static float densityCache = 1f;
    /** 公式额外上抬量：实测未出结果前的兜底。 */
    private static int mediaExtraLatch;
    /** 实测统一上抬量（组内最下底边 -> Dock 上方 4dp），0 = 未测到。 */
    private static int liftLatch;
    private static int liftCandidate;
    private static int liftCandidateHits;
    private static int liftGeomRootH;
    private static int liftGeomDockTop;
    private static int liftGeomExt;
    private static int loggedLift;
    /** draw 阶段发现爆发窗：布局后一段时间内 media_info 缺席就每帧扫。 */
    private static long scanBurstUntil;
    private static boolean mediaMissing;
    /** Reels 格号（主页 / Reels / 私信 / 搜索 / 个人主页），与 InstagramPages 一致。 */
    private static final int REELS_TAB = 1;
    private static final int TAB_COUNT = 5;
    /** 原生底栏（读选中格用）与选中格缓存：-1 = 还没读到。 */
    private static WeakReference<View> barRef;
    private static int selectedTab = -1;
    private static long selectedReadAt;
    /** 原生底栏还在原位（选中格读不到时的兜底信号：推入 viewer 里栏不在原位）。 */
    private static boolean barInPlace = true;
    /** 上下文诊断日志签名（选中格 + 栏在位），变了才打一行。 */
    private static int loggedContext = Integer.MIN_VALUE;

    /** 宿主动画模式：无 / 绝对值写入（补偿叠加跟随）/ 相对渐变（斜坡叠加）。 */
    private static final int MODE_NONE = 0;
    private static final int MODE_ABS = 1;
    private static final int MODE_REL = 2;
    /** 宿主两次写入间隔超过它视为动画已结束（约 8 帧 @120Hz / 4 帧 @60Hz）。 */
    private static final long ANIM_GAP_MS = 70L;

    /** 单个 overlay 的补偿状态。hostBase = 宿主意图的 translationY，目标 = hostBase - ext。 */
    private static final class Comp {
        float hostBase;
        boolean known;
        float lastSet;
        boolean hasSet;
        boolean primary;
        boolean raise = false; // 保留原生后一律不抬（2026-12-17）
        int pageIndex = -2;   // overlay 所在 pager 页号，-1 = 不在 pager 里
        boolean hostIncreasing; // 宿主 translation 正在增大（下移隐藏），不钉住
        boolean classified; // 兜底组件已确认是 Reels overlay（粘性，不再翻转）
        boolean hooked;
        ViewTreeObserver observer;
        ViewTreeObserver.OnDrawListener drawGuard;
        // 宿主动画锁定状态：模式在动画首帧分类后不再翻转，结束才解锁。
        int mode;
        float animS;        // 相对动画起点（我们补偿后的渲染值）
        float animHostBase; // 相对动画开始时的宿主意图
        float lastHostValue; // 宿主最近一次写入的值
        long lastHostWriteAt;
        float lastLift; // 上次我们叠加的上抬量，0 = 没抬过（sync 不写）
    }

    private static final WeakHashMap<View, Comp> COMPS = new WeakHashMap<View, Comp>();
    private static final WeakHashMap<View, ViewTreeObserver> PAGER_HOOKED =
            new WeakHashMap<View, ViewTreeObserver>();
    /** 延伸决策粘性：延过 height / 清过 padding 的层，之后每轮无条件重新断言。 */
    private static final WeakHashMap<View, Boolean> HEIGHT_STICKY =
            new WeakHashMap<View, Boolean>();
    private static final WeakHashMap<View, Boolean> PAD_STICKY =
            new WeakHashMap<View, Boolean>();
    /** 延伸前原值记账（进 Reels 保留原生时还原）：height/bottomMargin/paddingBottom。 */
    private static final WeakHashMap<View, int[]> CHAIN_ORIG =
            new WeakHashMap<View, int[]>();

    private static void recordOrig(View v) {
        if (CHAIN_ORIG.containsKey(v)) return;
        ViewGroup.LayoutParams lp = v.getLayoutParams();
        int h = lp == null ? ViewGroup.LayoutParams.WRAP_CONTENT : lp.height;
        int m = lp instanceof ViewGroup.MarginLayoutParams
                ? ((ViewGroup.MarginLayoutParams) lp).bottomMargin : 0;
        CHAIN_ORIG.put(v, new int[]{h, m, v.getPaddingBottom()});
    }

    /** 把延伸链按原值还原（Reels 保留原生）。记账保留，离开 Reels 重新延伸。 */
    private static void restoreChain() {
        for (View v : new ArrayList<View>(CHAIN_ORIG.keySet())) {
            int[] o = CHAIN_ORIG.get(v);
            // 还原先注销守卫（第7项），否则写回原值被分发点改回目标。
            if (v != null) InstagramLayoutGuard.release(v, InstagramLayoutGuard.HEIGHT
                    | InstagramLayoutGuard.BOTTOM_MARGIN | InstagramLayoutGuard.PADDING_BOTTOM);
            if (v == null || o == null || !v.isAttachedToWindow()) continue;
            try {
                ViewGroup.LayoutParams lp = v.getLayoutParams();
                if (lp != null) {
                    boolean dirty = false;
                    if (lp.height != o[0]) { lp.height = o[0]; dirty = true; }
                    if (lp instanceof ViewGroup.MarginLayoutParams
                            && ((ViewGroup.MarginLayoutParams) lp).bottomMargin != o[1]) {
                        ((ViewGroup.MarginLayoutParams) lp).bottomMargin = o[1];
                        dirty = true;
                    }
                    if (dirty) v.setLayoutParams(lp);
                }
                if (v.getPaddingBottom() != o[2]) {
                    v.setPadding(v.getPaddingLeft(), v.getPaddingTop(),
                            v.getPaddingRight(), o[2]);
                }
            } catch (Throwable ignored) {
            }
        }
    }

    /** 当前是不是 Reels 格（适配器跳过通用延伸用）。 */
    public static boolean onReelsPage(ViewGroup bar) {
        try {
            if (bar == null) return false;
            barRef = new WeakReference<View>(bar);
            refreshSelected(true);
            return selectedTab == REELS_TAB;
        } catch (Throwable t) {
            return false;
        }
    }

    public static void apply(Activity act, ViewGroup bar, int origBarH) {
        try {
            if (act == null || bar == null) return;
            View root = bar.getRootView();
            if (!(root instanceof ViewGroup)) return;
            ViewGroup rootGroup = (ViewGroup) root;
            Resources res = act.getResources();
            String pkg = act.getPackageName();
            if (pagerId == 0) {
                pagerId = res.getIdentifier("swipeable_tab_view_pager", "id", pkg);
            }
            if (mainId == 0) {
                mainId = res.getIdentifier("layout_container_main", "id", pkg);
            }
            if (overlayIds == null) {
                overlayIds = new int[]{
                        res.getIdentifier("clips_ufi_component", "id", pkg),
                        res.getIdentifier("clips_media_info_component", "id", pkg),
                        res.getIdentifier("clips_attached_scrubber_container", "id", pkg),
                        res.getIdentifier("clips_caption_component", "id", pkg),
                        res.getIdentifier("clips_author_info_component", "id", pkg),
                };
            }
            rootHCache = rootGroup.getHeight();
            rootWCache = rootGroup.getWidth();
            barRef = new WeakReference<View>(bar);
            densityCache = res.getDisplayMetrics().density;
            refreshSelected(true);
            updateBarInPlace(bar);
            // Reels 保留原生（用户 2026-12-17 定）：延伸链还原、控件
            // 位移还给宿主，不再延伸/扫描。采样/收起不在这里，照常。
            if (selectedTab == REELS_TAB) {
                restoreChain();
                for (View v : new ArrayList<View>(COMPS.keySet())) {
                    Comp c = COMPS.get(v);
                    if (c != null && v.isAttachedToWindow()) sync(v, c);
                }
                return;
            }
            boolean changed = false;
            View pager = null;
            if (pagerId != 0) {
                pager = rootGroup.findViewById(pagerId);
                if (pager != null) changed |= extendChain(pager, rootGroup, bar);
            }
            if (mainId != 0) {
                View main = rootGroup.findViewById(mainId);
                if (main != null) changed |= extendChain(main, rootGroup, bar);
            }
            if (changed && !logged) {
                logged = true;
                Glass.log("Dock:Instagram 内容链已延伸到屏底（pager/main 容器）");
            }
            // 延伸量 = 原生栏高度：pager 底边从栏上沿下移到窗口底边的距离。
            // 优先 origBarH（捕获的原生栏高，稳定），瞬时 bar 高度可能正被
            // 遮罩/折叠动画改动，拿它当补偿量会让目标跟着测量抖。
            int ext = origBarH > 0 ? origBarH : bar.getHeight();
            updateExt(ext);
            densityCache = res.getDisplayMetrics().density;
            if (ext > 0) {
                int[] barLoc = new int[2];
                bar.getLocationInWindow(barLoc);
                // 底栏压成 0 高时 barLoc 是底边：按「底边 − 原栏高」还原上沿。
                int dockTop = Glass.dockTop(act, root, rootHCache, densityCache,
                        barLoc[1] + bar.getHeight() - ext
                                + (ext - Math.round(64f * densityCache)) / 2);
                // dockTop 锁存：键盘/评论框让 visibleFrame 大跳时拒绝
                // （Dock 本身那时不在，目标不许跟着跳）；rootH 大变
                // （旋转）才接受新基准。
                if (dockTop > 0 && (dockTopLatch == 0
                        || Math.abs(dockTop - dockTopLatch)
                                <= Math.round(40f * densityCache)
                        || Math.abs(rootHCache - prevRootH)
                                > Math.round(40f * densityCache))) {
                    dockTopLatch = dockTop;
                }
                prevRootH = rootHCache;
            }
            // 额外上抬统一公式（与 YouTube/番茄一致）：原生锚点底边
            // (rootH-ext) 到 Dock 上沿上方 4dp 的差，确定值不锁存取大。
            // 旧法只量 media_info 且只增不减：量到大值后一直太高，
            // 没量到时又不够高，操作栏/进度条还没这截。
            if (dockTopLatch > 0 && rootHCache > 0 && extLatch > 0) {
                int extra = (rootHCache - extLatch)
                        - (dockTopLatch - Math.round(4f * densityCache));
                mediaExtraLatch = Math.max(0,
                        Math.min(Math.round(32f * densityCache), extra));
            }
            if (extLatch > 0 && pager != null) {
                pagerRef = new WeakReference<View>(pager);
                hookPager(pager);
                scanAndCompensate(pager);
                // tick 兜底同步已注册组件（observer 失效等极端情况）。
                for (View v : new ArrayList<View>(COMPS.keySet())) {
                    Comp c = COMPS.get(v);
                    if (c != null && v.isAttachedToWindow()) sync(v, c);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    /** ext 锁存：首次取值直接用；之后变化超过 4px 且连续三轮一致才接受（旋转/栏高真变）。 */
    private static void updateExt(int ext) {
        if (ext <= 0) return;
        if (extLatch == 0 || Math.abs(ext - extLatch) <= 4) {
            if (extLatch == 0) extLatch = ext;
            extCandidate = 0;
            extCandidateHits = 0;
            return;
        }
        if (ext == extCandidate) {
            if (++extCandidateHits >= 3) {
                extLatch = ext;
                extCandidate = 0;
                extCandidateHits = 0;
            }
        } else {
            extCandidate = ext;
            extCandidateHits = 1;
        }
    }

    /**
     * 给 pager 挂 global-layout 扫描 + pre-draw 兜底：新 item 绑定触发布局后，
     * 在布局阶段同一帧就发现并补偿新 overlay，不等 tick、不出下沉帧。
     * 旧版只在 pre-draw 扫且带 16ms 节流，120Hz 屏上一帧 8.3ms，
     * 新 item 首帧常被节流挡到下一帧才补偿，下沉一闪就是轻微跳动来源之一。
     * 现在 global-layout 直接扫（4ms 内重复布局合并，漏掉的由同帧
     * pre-draw 无节流兜底），每帧至多扫一次。observer 换了就在 tick 补挂。
     */
    private static void hookPager(final View pager) {
        try {
            ViewTreeObserver ob = pager.getViewTreeObserver();
            if (ob == null || !ob.isAlive()) return;
            if (PAGER_HOOKED.get(pager) == ob) return;
            PAGER_HOOKED.put(pager, ob);
            ob.addOnGlobalLayoutListener(new ViewTreeObserver.OnGlobalLayoutListener() {
                @Override public void onGlobalLayout() {
                    try {
                        layoutDirty = true;
                        long now = android.os.SystemClock.uptimeMillis();
                        // 布局后开爆发窗：media_info 异步挂载不在布局阶段时，
                        // draw 阶段每帧扫到它出现为止（见下方 draw 监听）。
                        scanBurstUntil = now + 700L;
                        if (now - lastScanAt < 4L) return; // 同帧 pre-draw 兜底
                        layoutDirty = false;
                        View p = pagerRef == null ? null : pagerRef.get();
                        if (p != null && extLatch > 0) scanAndCompensate(p);
                    } catch (Throwable ignored) {
                    }
                }
            });
            ob.addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
                @Override public boolean onPreDraw() {
                    try {
                        if (!layoutDirty) return true;
                        layoutDirty = false;
                        View p = pagerRef == null ? null : pagerRef.get();
                        if (p != null && extLatch > 0) scanAndCompensate(p);
                    } catch (Throwable ignored) {
                    }
                    return true;
                }
            });
            // draw 阶段发现：media_info 异步挂载可能发生在 layout/pre-draw
            // 之后（绑定回调/动画帧里），等下一轮布局或 tick 就先画一帧
            // 压在 Dock 下。爆发窗内且 media_info 缺席（ufi 已在）时，
            // 每帧 dispatchOnDraw 先扫一遍：挂载当帧发现、当帧补偿，
            // 绘制时已在抬高位。缺席判定由 scanAndCompensate 更新；
            // feed 无 ufi 不触发，爆发窗过期自动停，不常驻遍历。
            ob.addOnDrawListener(new ViewTreeObserver.OnDrawListener() {
                @Override public void onDraw() {
                    try {
                        if (!mediaMissing || extLatch <= 0) return;
                        long now = android.os.SystemClock.uptimeMillis();
                        if (now > scanBurstUntil || now - lastScanAt < 8L) return;
                        View p = pagerRef == null ? null : pagerRef.get();
                        if (p != null) scanAndCompensate(p);
                    } catch (Throwable ignored) {
                    }
                }
            });
        } catch (Throwable ignored) {
        }
    }

    /**
     * 刷新选中格缓存：原生底栏里 isSelected 的 View 中心落在第几格
     * （与平台 selectedIndexOf 同一读法；整条栏/宽过两格的容器不算证据，
     * 多个命中取中位中心）。读不到保持旧值，不许一帧读空就翻转上下文。
     * force=false 时 50ms 节流，scan/sync 高频调用不重复扫底栏。
     */
    private static void refreshSelected(boolean force) {
        try {
            long now = android.os.SystemClock.uptimeMillis();
            if (!force && now - selectedReadAt < 50L) return;
            selectedReadAt = now;
            View bar = barRef == null ? null : barRef.get();
            if (bar == null || bar.getWidth() <= 0) return;
            ArrayList<Integer> centers = new ArrayList<Integer>();
            collectSelectedCenters(bar, bar, centers, 0);
            if (centers.isEmpty()) return;
            java.util.Collections.sort(centers);
            int center = centers.get(centers.size() / 2);
            int[] barLoc = new int[2];
            bar.getLocationInWindow(barLoc);
            int idx = (center - barLoc[0]) * TAB_COUNT / bar.getWidth();
            if (idx < 0) idx = 0;
            if (idx > TAB_COUNT - 1) idx = TAB_COUNT - 1;
            selectedTab = idx;
            logContext();
        } catch (Throwable ignored) {
        }
    }

    private static void collectSelectedCenters(View bar, View v,
                                               ArrayList<Integer> centers, int depth) {
        if (v == null || depth > 4) return;
        if (v != bar && v.isSelected() && v.getWidth() > 0
                && v.getWidth() <= bar.getWidth() * 2 / TAB_COUNT) {
            int[] loc = new int[2];
            v.getLocationInWindow(loc);
            centers.add(loc[0] + v.getWidth() / 2);
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                collectSelectedCenters(bar, g.getChildAt(i), centers, depth + 1);
            }
        }
    }

    /** 原生底栏还在屏底原位吗（推入 viewer 时宿主把它藏掉/挪走，Dock 跟着收）。 */
    private static void updateBarInPlace(View bar) {
        try {
            if (bar == null || rootHCache <= 0) return;
            int[] loc = new int[2];
            bar.getLocationInWindow(loc);
            int bottom = loc[1] + bar.getHeight();
            int tol = Math.max(8, Math.round(12f * densityCache));
            boolean inPlace = bar.getVisibility() == View.VISIBLE
                    && bar.getHeight() > 0
                    && bottom >= rootHCache - tol && bottom <= rootHCache + tol;
            if (inPlace != barInPlace) {
                barInPlace = inPlace;
                logContext();
            }
        } catch (Throwable ignored) {
        }
    }

    private static void logContext() {
        int sig = selectedTab * 2 + (barInPlace ? 1 : 0);
        if (sig == loggedContext) return;
        loggedContext = sig;
        Glass.log("Dock:Instagram 上下文 选中格=" + selectedTab
                + " 底栏在位=" + barInPlace
                + "（Reels 保留原生，控件不抬）");
    }

    /**
     * 控件一律不抬（用户 2026-12-17 定：Reels 保留原生，搜索/首页
     * 点入的 viewer 本来就不抬）。sync 据此把位移还给宿主意图。
     * 旧的按 pager 页号分类整套已删。
     */
    private static boolean classifyRaise(View v, Comp c) {
        c.raise = false;
        return false;
    }

    /**
     * 在 pager 子树里找 Reels overlay 并同步补偿。
     * 主组件只在 Reels 页补偿（classifyRaise 按所在 pager 页分入口：
     * 搜索/首页点入的 viewer 在各自页里，注册但不抬、还给宿主；
     * Reels 页滑页途中、隐藏待显、相邻 item 都预先设好，第一帧就是原生位）。
     * 兜底组件仅当主组件 id 解析不到时才按贴底判据启用，
     * 判据用去掉自身 translation 的坐标，与补偿状态无关，不振荡；
     * 一旦确认粘性保持。主组件 id 在时兜底一律不碰 —— feed 帖子的
     * 简介/作者行（头像+名称）从此不会被上移压没。
     */
    private static void scanAndCompensate(View pager) {
        lastScanAt = android.os.SystemClock.uptimeMillis();
        if (!pager.isShown()) return; // 不在屏上就没有首帧问题，省掉整树遍历
        ArrayList<View> hits = new ArrayList<View>();
        int[] budget = new int[]{8000};
        collect(pager, hits, budget, 0);
        measureGroupLift(hits);
        boolean primaryIdsResolved = overlayIds[0] != 0 || overlayIds[1] != 0;
        int n = 0;
        int feedSkipped = 0;
        int ufiCount = 0;
        int mediaCount = 0;
        int[] loc = new int[2];
        for (View v : hits) {
            if (hasHitAncestor(v, hits)) continue;
            boolean primary = v.getId() == overlayIds[0] || v.getId() == overlayIds[1];
            // 进度条（scrubber）单独认：它必须在 Dock 上方能拖。feed 视频
            // 里也可能有同 id，只补偿底边贴屏底的那种（Reels），feed 中段
            // 的不碰。已注册的粘性保持，不随滚动翻转。
            if (overlayIds.length > 2 && v.getId() == overlayIds[2] && overlayIds[2] != 0) {
                Comp existing = COMPS.get(v);
                if ((existing == null || !existing.classified)
                        && !isAnchoredFallback(v, loc)) continue;
                Comp c = register(v, true);
                c.classified = true;
                if (classifyRaise(v, c)) n++;
                sync(v, c);
                continue;
            }
            if (!primary) {
                if (primaryIdsResolved) {
                    feedSkipped++;
                    continue;
                }
                Comp existing = COMPS.get(v);
                if (existing == null || !existing.classified) {
                    if (!isAnchoredFallback(v, loc)) continue;
                }
            }
            Comp c = register(v, primary);
            if (!primary) c.classified = true;
            boolean raise = classifyRaise(v, c);
            // 爆发窗只盯 Reels 页：推入 viewer 的 media 缺席不触发整树扫。
            if (raise && overlayIds[0] != 0 && v.getId() == overlayIds[0]) ufiCount++;
            if (raise && overlayIds[1] != 0 && v.getId() == overlayIds[1]) {
                mediaCount++;
            }
            sync(v, c);
            if (raise) n++;
        }
        // ufi 在而 media_info 缺席 = 左侧还没异步挂载完，draw 爆发窗继续扫。
        mediaMissing = ufiCount > 0 && mediaCount < ufiCount;
        if (feedSkipped > 0 && !loggedFeedSkip) {
            loggedFeedSkip = true;
            Glass.log("Dock:Instagram 兜底组件 " + feedSkipped
                    + " 个未碰（主组件 id 在，feed 简介/作者行不误伤）");
        }
        if (n > 0 && !loggedComp) {
            loggedComp = true;
            Glass.log("Dock:Instagram Reels overlay 同步补偿 " + extLatch
                    + "px（" + n + " 个主组件，attach/layout/draw 守卫）");
        }
    }

    /** 兜底判据（仅主组件改名时用）：去掉自身 translation 后底边贴近窗口底。 */
    private static boolean isAnchoredFallback(View v, int[] loc) {
        if (rootHCache <= 0 || !v.isShown() || v.getHeight() <= 0) return false;
        v.getLocationInWindow(loc);
        int uncompTop = loc[1] - Math.round(v.getTranslationY());
        int uncompBottom = uncompTop + v.getHeight();
        return uncompBottom >= rootHCache - extLatch - extLatch / 2
                && uncompBottom <= rootHCache + extLatch
                && uncompTop > rootHCache / 3;
    }

    /**
     * 统一上抬量：优先实测组量（最下底边精确停 Dock 上方 4dp），
     * 未测到时公式兜底 ext+extra。全控件同量，相对间距不变。
     */
    private static float lift(Comp c) {
        // 公式量是下限：实测小量（延伸未落位/组件缺席时量到的）不许
        // 把控件放回 Dock 后面，实测大量只许往上补。两者取大且实测
        // 锁存只增不减，上抬量不随在场组件横跳。
        return Math.max(extLatch + mediaExtraLatch, liftLatch);
    }

    /**
     * 单次实测统一上抬（番茄合并法）：量当前 item 主组件/进度条
     * 未抬底边（窗口坐标减自身 translation，与我们设过多少无关，
     * 幂等），组内最下那颗到目标底边（Dock 上方 4dp）的差即全组
     * 上抬量。只认在屏内、底边落底带、顶边在屏下部的组件——相邻
     * item（上下滑页/横向 tab 外）几何不在带内，天然排除；滑页
     * 途中底边持续移动，候选须连续两扫稳定（±2px）才接受，
     * 控件不被测量反向钉住。入口路径锚点偏多少，实测就补多少。
     */
    private static void measureGroupLift(ArrayList<View> hits) {
        try {
            if (dockTopLatch <= 0 || rootHCache <= 0 || extLatch <= 0) return;
            int targetBottom = dockTopLatch - Math.round(4f * densityCache);
            int maxBottom = 0;
            int[] loc = new int[2];
            for (View v : hits) {
                int id = v.getId();
                boolean anchor = (overlayIds[0] != 0 && id == overlayIds[0])
                        || (overlayIds[1] != 0 && id == overlayIds[1])
                        || (overlayIds.length > 2 && overlayIds[2] != 0
                                && id == overlayIds[2]);
                if (!anchor || !v.isShown() || v.getHeight() <= 0) continue;
                // 只量 Reels 页：搜索/首页点入的 viewer 锚点在屏底，
                // 量进来会把锁存上抬量顶大，回到 Reels 控件悬空。
                Comp comp = COMPS.get(v);
                if (comp == null) comp = register(v, true);
                if (!classifyRaise(v, comp)) continue;
                v.getLocationInWindow(loc);
                int centerX = loc[0] + v.getWidth() / 2;
                if (rootWCache > 0 && (centerX < 0 || centerX > rootWCache)) continue;
                int unliftedTop = loc[1] - Math.round(v.getTranslationY());
                int unliftedBottom = unliftedTop + v.getHeight();
                if (unliftedBottom <= targetBottom
                        || unliftedBottom > rootHCache + Math.round(4f * densityCache)
                        || unliftedBottom < rootHCache - extLatch
                                - Math.round(24f * densityCache)
                        || unliftedTop <= rootHCache * 35 / 100) continue;
                if (unliftedBottom > maxBottom) maxBottom = unliftedBottom;
            }
            if (maxBottom <= 0) return;
            // 几何基准大变（旋转/改 Dock 设置/栏高真变）才重置锁存，
            // 平时实测只增不减：在场组件变化量到的小量一律忽略，
            // 控件不被测量带着上下跳（日志 32/124/205 都是这么来的）。
            if (Math.abs(rootHCache - liftGeomRootH) > Math.round(40f * densityCache)
                    || Math.abs(dockTopLatch - liftGeomDockTop)
                            > Math.round(40f * densityCache)
                    || Math.abs(extLatch - liftGeomExt)
                            > Math.round(16f * densityCache)) {
                liftLatch = 0;
                liftCandidate = 0;
                liftCandidateHits = 0;
                liftGeomRootH = rootHCache;
                liftGeomDockTop = dockTopLatch;
                liftGeomExt = extLatch;
            }
            int candidate = maxBottom - targetBottom;
            int cap = extLatch + Math.round(48f * densityCache);
            if (candidate < 0) candidate = 0;
            if (candidate > cap) candidate = cap;
            if (candidate <= liftLatch + 2) {
                liftCandidate = 0;
                liftCandidateHits = 0;
                return;
            } else if (Math.abs(candidate - liftCandidate) <= 2) {
                if (++liftCandidateHits >= 2) {
                    liftLatch = candidate;
                    liftCandidate = 0;
                    liftCandidateHits = 0;
                } else {
                    return;
                }
            } else {
                liftCandidate = candidate;
                liftCandidateHits = 1;
                return;
            }
            if (liftLatch != loggedLift) {
                loggedLift = liftLatch;
                Glass.log("Dock:Instagram Reels 控件统一实测上抬=" + liftLatch
                        + "px 目标底边=" + targetBottom
                        + " 最下底边=" + maxBottom);
                if (liftLatch > 0) {
                    StringBuilder names = new StringBuilder();
                    for (View hv : hits) {
                        if (hv == null || names.length() >= 120) continue;
                        if (!hv.isShown()) continue;
                        names.append(hv.getClass().getSimpleName()).append(' ');
                    }
                    com.hoverbar.app.Evidence.ok("抬高", 0L, "hook:raise",
                            "Instagram Reels 上抬=" + liftLatch
                                    + " 目标底边=" + targetBottom
                                    + " 明细=" + names.toString().trim());
                }
            }
        } catch (Throwable ignored) {
        }
    }

    /** 注册 overlay：立刻补偿 + 挂 attach/layout/draw 同步守卫（只挂一次）。 */
    private static Comp register(final View v, boolean primary) {
        Comp c = COMPS.get(v);
        if (c == null) {
            c = new Comp();
            COMPS.put(v, c);
        }
        c.primary = primary;
        if (!c.hooked) {
            c.hooked = true;
            final Comp comp = c;
            v.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                @Override public void onViewAttachedToWindow(View view) {
                    ensureDrawGuard(view, comp);
                    // 回收复用后重新 attach：绑定写入是绝对值，
                    // 不按 delta 猜模式，避免旧 item 的 hostBase 残留误判。
                    sync(view, comp, true);
                }
                @Override public void onViewDetachedFromWindow(View view) {
                    try {
                        if (comp.observer != null && comp.observer.isAlive()
                                && comp.drawGuard != null) {
                            comp.observer.removeOnDrawListener(comp.drawGuard);
                        }
                    } catch (Throwable ignored) {
                    }
                    comp.observer = null;
                    // detach 打断动画：相对动画以宿主最后写入值为落点对齐，
                    // 模式解锁，复用时不带旧动画状态。
                    if (comp.mode == MODE_REL) comp.hostBase = comp.lastHostValue;
                    comp.mode = MODE_NONE;
                    comp.hostIncreasing = false;
                }
            });
            v.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
                @Override public void onLayoutChange(View view, int l, int t, int r, int b,
                                                     int ol, int ot, int orr, int ob) {
                    sync(view, comp);
                }
            });
        }
        ensureDrawGuard(v, c);
        return c;
    }

    /**
     * draw 阶段守卫：dispatchOnDraw 在 animator / layout / pre-draw 一切
     * 宿主写入之后、根视图真正绘制之前触发，是同帧最后写入位。
     * 旧版 pre-draw 守卫排在宿主自己的 pre-draw 回调之前时，宿主后写的值
     * 那一帧按原样画出（下沉 ext）、下一帧才被拉回，动画期间反复跳。
     * 这里写 translationY 直接更新 RenderNode 属性，本帧绘制即生效；
     * 只在偏离目标时写，写后多一帧遍历自检即 settle，不自激振荡。
     */
    private static void ensureDrawGuard(final View v, final Comp c) {
        try {
            ViewTreeObserver ob = v.getViewTreeObserver();
            if (ob == null || !ob.isAlive() || c.observer == ob) return;
            if (c.drawGuard == null) {
                final WeakReference<View> ref = new WeakReference<View>(v);
                c.drawGuard = new ViewTreeObserver.OnDrawListener() {
                    @Override public void onDraw() {
                        View view = ref.get();
                        if (view != null) sync(view, c);
                    }
                };
            }
            ob.addOnDrawListener(c.drawGuard);
            c.observer = ob;
        } catch (Throwable ignored) {
        }
    }

    private static void sync(View v, Comp c) {
        sync(v, c, false);
    }

    /**
     * 把 overlay 的 translation 同步到「宿主意图 - ext」，只在偏离目标时写。
     * 宿主写入（当前值 != 我们上次设的值）按动画首帧分类并锁定模式，
     * 动画期间不再翻转（旧版逐帧按 delta 分类，阈值附近一翻转就跳 ext）：
     * 绝对值写入（animator/Litho 过渡，首帧跳变大）→ 补偿叠加在宿主值上
     * 跟随；相对渐变（ViewPropertyAnimator 从补偿后的当前值出发，首帧
     * 小步）→ 按进度斜坡叠加补偿，动画结束时补偿已全量对齐、不跳回
     * （旧版全程跟随不补偿，结束下沉 ext 直到宿主重置才跳回）。
     * 回到 0 / hostBase = 绑定重置或动画落点，直接重新叠加。
     * absoluteHint = attach 时的绑定写入，无条件按绝对值处理。
     */
    private static void sync(View v, Comp c, boolean absoluteHint) {
        try {
            if (extLatch <= 0) return;
            // 入口上下文每帧重判：同一组件回收复用到搜索/首页推入的
            // viewer 时立刻停抬并还给宿主，切回 Reels 页立刻恢复抬高，
            // 不等 tick。分类只走祖先链 + 节流读选中格，开销可忽略。
            classifyRaise(v, c);
            float liftAmt = c.raise ? lift(c) : 0f;
            long now = android.os.SystemClock.uptimeMillis();
            float cur = v.getTranslationY();
            // 不抬且从没抬过：translation 完全不写。旧版 lift=0 时
            // target=hostBase 照样写回，hostBase 若在组件回收/动画
            // 中途记偏，控件就被钉在偏离原生的位置（Reels 抬高
            // 一点）。只记账跟随宿主值，宿主写什么画什么。
            if (liftAmt == 0f && c.lastLift == 0f) {
                c.hostBase = cur;
                c.lastHostValue = cur;
                c.lastSet = cur;
                c.hasSet = true;
                c.known = true;
                c.mode = MODE_NONE;
                return;
            }
            if (!c.known) {
                c.hostBase = cur;
                c.lastHostValue = cur;
                c.known = true;
            } else {
                boolean hostWrote = !c.hasSet || Math.abs(cur - c.lastSet) > 0.5f;
                boolean animOver = c.mode != MODE_NONE
                        && now - c.lastHostWriteAt > ANIM_GAP_MS;
                if (animOver && c.mode == MODE_REL) {
                    // 上一段相对动画已结束：以宿主最后写入值为意图对齐，
                    // 再处理这次的新写入，分类基准回到对齐后的渲染值。
                    c.hostBase = c.lastHostValue;
                    c.lastSet = c.hostBase - liftAmt;
                    c.mode = MODE_NONE;
                } else if (animOver) {
                    c.mode = MODE_NONE;
                }
                if (hostWrote) {
                    // 宿主值持续增大 = 下移隐藏（跟随）；减小/静止 = 入场
                    // 滑动或绑定偏移（media_info 钉住）。从 0 一步跳到
                    // 入场偏移不算增大动画，那是绑定写入，直接钉住。
                    c.hostIncreasing = cur > c.lastHostValue + 0.5f
                            && !(Math.abs(c.lastHostValue) <= 0.5f
                                    && cur > 8f * densityCache);
                    float delta = c.hasSet ? cur - c.lastSet : 0f;
                    boolean continuing = c.mode != MODE_NONE;
                    if (absoluteHint || Math.abs(cur) <= 0.5f
                            || Math.abs(cur - c.hostBase) <= 0.5f) {
                        c.mode = MODE_NONE;
                        c.hostBase = cur;
                    } else if (continuing) {
                        if (c.mode == MODE_ABS) c.hostBase = cur;
                        // MODE_REL：hostBase 保持 animHostBase，目标走斜坡。
                    } else if (Math.abs(delta) > lift(c) * 0.75f) {
                        c.mode = MODE_ABS;
                        c.hostBase = cur;
                    } else {
                        c.mode = MODE_REL;
                        c.animS = c.lastSet;
                        c.animHostBase = c.hostBase;
                    }
                    c.lastHostValue = cur;
                    c.lastHostWriteAt = now;
                }
            }
            float target;
            if (c.mode == MODE_REL) {
                target = c.lastHostValue - liftAmt * relProgress(c);
            } else {
                float effectiveBase = c.hostBase;
                // 固定抬高（全部主组件）：入场滑动期间 hostBase 为正且
                // 不再增大时按 0 算，目标恒为 -lift，新 item 出现即在
                // 抬高位、无升起过程，入场偏移不逐条残留成高低差。
                // 宿主下移隐藏（持续增大）不钉，跟随。不抬时 liftAmt=0，
                // 也不钉入场偏移，目标恒等于宿主意图，原样还给宿主。
                if (liftAmt > 0f && effectiveBase > 0f && effectiveBase <= liftAmt
                        && !c.hostIncreasing) {
                    effectiveBase = 0f;
                }
                target = effectiveBase - liftAmt;
            }
            if (Math.abs(cur - target) > 0.5f) {
                v.setTranslationY(target);
            }
            c.lastSet = target;
            c.hasSet = true;
            c.lastLift = liftAmt;
        } catch (Throwable ignored) {
        }
    }

    /**
     * 相对动画进度估计：动画从 animS（补偿后渲染值）渐变到宿主目标 T，
     * 理想渲染 = 宿主值 - ext * 进度（起点补偿已含在 animS 里、终点
     * 需全量补偿，中间斜坡过渡，全程连续不跳）。T 猜测：朝 0 移动且
     * 原意图非 0（从隐藏位显示）猜 T=0；其余（回静止位/隐藏）猜
     * T=animHostBase——隐藏时进度先于宿主值到达 1 并钳住，表现为
     * 控件晚 ext 距离才开始下移，连续无跳。猜错的残差在动画结束
     * 对齐时一次补齐，上限 ext * (1 - 末帧进度)。
     */
    private static float relProgress(Comp c) {
        float s = c.animS;
        float cur = c.lastHostValue;
        float tGuess = c.animHostBase;
        if (c.animHostBase != 0f && Math.abs(cur) < Math.abs(s)
                && (cur - s) * (0f - s) > 0f) {
            tGuess = 0f;
        }
        float denom = tGuess - s;
        if (Math.abs(denom) <= 0.5f) return 1f;
        float p = (cur - s) / denom;
        if (p < 0f) return 0f;
        if (p > 1f) return 1f;
        return p;
    }

    private static void collect(View view, ArrayList<View> hits, int[] budget, int depth) {
        if (view == null || budget[0]-- <= 0 || depth > 24) return;
        // GONE 子树不画、没有首帧问题，剪掉省遍历；变可见会触发布局重新扫描。
        if (view.getVisibility() == View.GONE) return;
        int id = view.getId();
        if (id != View.NO_ID) {
            for (int oid : overlayIds) {
                if (oid != 0 && id == oid) {
                    hits.add(view);
                    break;
                }
            }
        }
        if (view instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) view;
            for (int i = 0; i < g.getChildCount(); i++) {
                collect(g.getChildAt(i), hits, budget, depth + 1);
            }
        }
    }

    private static boolean hasHitAncestor(View view, ArrayList<View> hits) {
        ViewParent p = view.getParent();
        while (p instanceof View) {
            if (hits.contains(p)) return true;
            p = ((View) p).getParent();
        }
        return false;
    }

    /**
     * 沿祖先链往上：每层 height 拉满、bottomMargin 清零、父 paddingBottom 清零。
     * 两道防挤守卫（顶部控件消失）：竖排 LinearLayout 里还有可见兄弟时
     * 不拉 height（MATCH_PARENT 会把后面的兄弟挤出屏外，只清 margin/padding
     * 让 weight 分配）；已布局且矮于半屏的祖先层不是内容链，不拉 height，
     * 父容器矮于半屏不清 paddingBottom。链结构打一行诊断日志。
     */
    private static boolean extendChain(View view, ViewGroup root, View bar) {
        boolean changed = false;
        int rootH = root.getHeight();
        int maxPad = (int) (view.getResources().getDisplayMetrics().density * 60f);
        StringBuilder diag = chainLogs >= 2 ? null : new StringBuilder();
        View cur = view;
        for (int depth = 0; depth < 12; depth++) {
            ViewParent parent = cur.getParent();
            if (!(parent instanceof ViewGroup)) break;
            ViewGroup parentGroup = (ViewGroup) parent;
            if (diag != null) {
                diag.append(depth == 0 ? "" : " <- ")
                        .append(cur.getClass().getSimpleName())
                        .append("(h=").append(cur.getHeight())
                        .append(",padB=").append(cur.getPaddingBottom())
                        .append(",parent=").append(parentGroup.getClass().getSimpleName())
                        .append(",kids=").append(parentGroup.getChildCount()).append(")");
            }
            boolean stickyH = HEIGHT_STICKY.containsKey(cur);
            boolean stickyP = PAD_STICKY.containsKey(parentGroup);
            // 这一层底边已到窗口底且从没延过它：延伸已达成，上面的层不碰。
            // 延过的层不走这个出口——底边位置含祖先 translation，切页动画
            // 期间会误判达成而跳过上层重新断言，宿主重置的 padding/margin
            // 就留一轮 tick，pager 高度来回跳。
            if (depth > 0 && rootH > 0 && cur.getHeight() > 0 && !stickyH && !stickyP) {
                int[] loc = new int[2];
                cur.getLocationInWindow(loc);
                if (loc[1] + cur.getHeight() >= rootH - 1) break;
            }
            boolean smallAncestor = depth > 0 && rootH > 0
                    && cur.getHeight() > 0 && cur.getHeight() < rootH / 2;
            boolean squeezeRisk = parentGroup instanceof LinearLayout
                    && ((LinearLayout) parentGroup).getOrientation() == LinearLayout.VERTICAL
                    && hasVisibleSiblingAfter(parentGroup, cur, bar);
            ViewGroup.LayoutParams lp = cur.getLayoutParams();
            if (lp != null) {
                boolean dirty = false;
                // 守卫只管第一次延伸；延过就粘性重新断言，宿主重置
                // LayoutParams 后不因这一轮守卫翻转而漏延一轮。
                // 只记我们真改过的层，不扩大到宿主本来就 MATCH_PARENT 的祖先。
                if ((stickyH || (!smallAncestor && !squeezeRisk))
                        && lp.height != ViewGroup.LayoutParams.MATCH_PARENT) {
                    recordOrig(cur);
                    HEIGHT_STICKY.put(cur, Boolean.TRUE);
                    // 守卫登记（第7项）：延伸链高/下边距目标登记，宿主
                    // 重置 LayoutParams 在分发点改回，与粘性重断言同口径。
                    // overlay translationY 不登记：目标随宿主意图动态
                    // 跟随（动画分类），且 raise 已关，自有 draw 守卫保留。
                    InstagramLayoutGuard.ownHeight(cur, CHAIN_ORIG.get(cur)[0],
                            ViewGroup.LayoutParams.MATCH_PARENT);
                    lp.height = ViewGroup.LayoutParams.MATCH_PARENT;
                    dirty = true;
                }
                if (lp instanceof ViewGroup.MarginLayoutParams) {
                    ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) lp;
                    if (mlp.bottomMargin != 0) {
                        recordOrig(cur);
                        InstagramLayoutGuard.ownBottomMargin(cur, CHAIN_ORIG.get(cur)[1], 0);
                        mlp.bottomMargin = 0;
                        dirty = true;
                    }
                }
                if (dirty) {
                    cur.setLayoutParams(lp);
                    changed = true;
                }
            }
            if (parentGroup != root
                    && (stickyP || !(rootH > 0 && parentGroup.getHeight() > 0
                            && parentGroup.getHeight() < rootH / 2))) {
                int padBottom = parentGroup.getPaddingBottom();
                if (padBottom >= 1 && padBottom <= maxPad) {
                    recordOrig(parentGroup);
                    PAD_STICKY.put(parentGroup, Boolean.TRUE);
                    InstagramLayoutGuard.ownPaddingBottom(parentGroup,
                            CHAIN_ORIG.get(parentGroup)[2], 0);
                    parentGroup.setPadding(parentGroup.getPaddingLeft(),
                            parentGroup.getPaddingTop(),
                            parentGroup.getPaddingRight(), 0);
                    changed = true;
                }
            }
            if (parentGroup == root) break;
            if (parentGroup.getHeight() > 0 && rootH > 0
                    && parentGroup.getHeight() >= rootH - 1
                    && !HEIGHT_STICKY.containsKey(parentGroup)) break;
            cur = parentGroup;
        }
        if (diag != null && diag.length() > 0) {
            chainLogs++;
            Glass.log("Dock:Instagram 延伸链 rootH=" + rootH + " " + diag);
        }
        return changed;
    }

    /**
     * cur 后面还有可见兄弟（底栏除外，它本来就该被内容盖住）时，
     * MATCH_PARENT 会把那个兄弟挤出屏外 —— 顶部控件若声明在内容之后
     * 就是这么消失的。兄弟在 cur 之前时 LinearLayout 先量它，不受影响。
     */
    private static boolean hasVisibleSiblingAfter(ViewGroup parent, View cur, View bar) {
        boolean past = false;
        for (int i = 0; i < parent.getChildCount(); i++) {
            View kid = parent.getChildAt(i);
            if (kid == cur) {
                past = true;
            } else if (past && kid != bar && kid.getVisibility() != View.GONE) {
                return true;
            }
        }
        return false;
    }
}
