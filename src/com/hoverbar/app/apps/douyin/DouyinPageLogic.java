package com.hoverbar.app.apps.douyin;

import android.graphics.Rect;
import android.os.SystemClock;
import android.text.TextUtils;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;

import com.hoverbar.app.Glass;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * 抖音自家页面逻辑（2026-12-21 用户定：删掉移植代码、自己重新写）。
 * 只保留用户要的：认原生底栏、压原生底色、页面显隐/采样门控、
 * 视频控件固定抬高 Dock 上方 4dp。无顶栏/评论/聊天玻璃、无收起、
 * 无快进提示、无搜索入口。
 *
 * 误伤面先保护：评论框（EditText/发送）永不抬高不遮罩；页脚链接、
 * 悬浮按钮、右侧竖条（窄列）不进控件抬高候选；页面高度不改
 * （只用 translationY 抬控件，不动布局参数）；商城/团购/侧边栏/
 * 评论面板/消息输入时停视频采样并还原控件。
 *
 * 性能：单次扫描预算 4000 节点/深度 16，失败不双扫、不无限重试；
 * 调用方单层 preDraw 节流驱动，本类不自起定时器。
 */
public final class DouyinPageLogic {

    private DouyinPageLogic() {
    }

    /** 页面状态快照，调用方节流刷新。 */
    public static final class State {
        public String channel = "";
        public boolean shop;
        public boolean groupBuy;
        public boolean sidebar;
        public boolean commentPanel;
        public boolean messageComposer;
        /** 聊天会话界面（消息格点进会话）：Dock 收起。 */
        public boolean chatPage;
        /** 消息列表强信号：返回列表时立刻恢复 Dock，不等迟滞。 */
        public boolean messageList;
        public String chatSignals = "";
        public boolean profile;
        /** 他人主页/作品网格页：竖条不出，Dock 照常。 */
        public boolean profilePage;
        /** 主页任一信号（搜作品/作品数/关注钮/获赞粉丝）：锁存解锁门。 */
        public boolean profileSignalAny;
        public String profileSignals = "";
        /** 视频正证据：频道词或视频底部评论入口；主页漏扫时兜底撤竖条/停抬高。 */
        public boolean feedEvidence;
        public String commentSignals = "";
        /** IME 可见（WindowInsets 官方信号）：键盘在就说明输入
         *  界面还在，评论/聊天锁存不许因漏扫解锁。 */
        public boolean imeVisible;
        /** 部分信号还在（标题/面板类/按住说话等）：锁存不许弱解锁。 */
        public boolean commentSignalAny;
        public boolean chatSignalAny;
        /** 主页强信号（搜作品/获赞+粉丝/关注钮+私信）：锁存弱
         *  解锁门。profileSignalAny 含作者关注钮等视频页也有的
         *  弱信号，拿它当门会把 Dock 锁死在视频页不回来。 */
        public boolean profileLatchSignal;
        public long scanCostMs;
        public int scanned;
        public int maxDepth;
        public int depthCapped;
        public int prunedInvisible;
        public int prunedOffscreen;

        /** 视频采样门控：这些页面该停就停。 */
        public boolean blockSampling() {
            return shop || groupBuy || sidebar || commentPanel
                    || messageComposer || chatPage || profile
                    || profilePage;
        }

        /** 右侧竖条只在视频频道。恢复 82c0afda 前口径：频道读空
         *  放行让几何扫描认控件列（历史桥 sideRailAllowed 同理，
         *  频道读空锁存放行防闪没）；82c0afda 改必须有视频正证据
         *  后频道读空竖条整条没了（用户 18:47）。主页/聊天/评论
         *  靠各自判定撤，判定恢复历史强判据（见 scanState）。 */
        public boolean railAllowed(int selectedTab) {
            if (profilePage || chatPage || commentPanel) return false;
            if (blockSampling()) return false;
            if (selectedTab == 1) return true;
            if (selectedTab != 0) return false;
            return channel.isEmpty() || FEED_CHANNELS.contains(channel);
        }

        public String describe() {
            return "频道=" + (channel.isEmpty() ? "无" : channel)
                    + " 商城=" + shop + " 团购=" + groupBuy
                    + " 侧边栏=" + sidebar + " 评论面板=" + commentPanel
                    + " 消息输入=" + messageComposer + " 聊天=" + chatPage
                    + "(" + chatSignals + ") 消息列表=" + messageList
                    + " 主页=" + profile + " 主页作品页=" + profilePage
                    + "(" + profileSignals + ")"
                    + " 视频证据=" + feedEvidence
                    + " 评论信号=(" + commentSignals + ")"
                    + " 扫描=" + scanned + " 深=" + maxDepth
                    + " 截断=" + depthCapped
                    + " 剪不可见=" + prunedInvisible
                    + " 剪屏外=" + prunedOffscreen
                    + " 耗时=" + scanCostMs + "ms"
                    + " 原生页面=(" + DouyinNativePages.source() + ")"
                    + " 评论面板信号=" + DouyinNativePages.commentPanelForeground();
        }
    }

    private static final Set<String> FEED_CHANNELS = new HashSet<>();
    private static final Set<String> TOP_CHANNELS = new HashSet<>();

    static {
        FEED_CHANNELS.add("推荐");
        FEED_CHANNELS.add("关注");
        FEED_CHANNELS.add("同城");
        FEED_CHANNELS.add("直播");
        FEED_CHANNELS.add("热点");
        TOP_CHANNELS.addAll(FEED_CHANNELS);
        TOP_CHANNELS.add("商城");
        TOP_CHANNELS.add("精选");
        TOP_CHANNELS.add("团购");
        TOP_CHANNELS.add("经验");
    }

    private static final String[] TAB_LABELS = {
            "首页", "朋友", "消息", "我",
            "Home", "Friends", "Messages", "Profile"};

    public static String lastFindDiag = "";

    // ------------------------------------------------------------ 认栏

    /**
     * 认原生底栏本身：语义优先（id 提示 root_view/ctu/cta、五格文案、
     * 五格可点），几何只做贴底校验不单独定罪。预算 4000/深度 16，
     * 一遍打分取最高，失败不双扫。
     */
    public static View findBar(View root) {
        long t0 = SystemClock.uptimeMillis();
        if (root == null || root.getWidth() <= 0 || root.getHeight() <= 0) {
            lastFindDiag = "根尺寸0";
            return null;
        }
        float density = root.getResources().getDisplayMetrics().density;
        ArrayDeque<View> stack = new ArrayDeque<>();
        ArrayDeque<Integer> depths = new ArrayDeque<>();
        stack.push(root);
        depths.push(0);
        int visited = 0;
        int[] loc = new int[2];
        View best = null;
        int bestScore = -1;
        String bestDesc = "";
        while (!stack.isEmpty() && visited < 4000) {
            View v = stack.pop();
            int depth = depths.pop();
            visited++;
            if (v != root && (v.getVisibility() != View.VISIBLE
                    || v.getAlpha() <= 0.01f)) {
                continue;
            }
            if (!(v instanceof ViewGroup)) continue;
            ViewGroup g = (ViewGroup) v;
            if (depth < 16) {
                for (int i = g.getChildCount() - 1; i >= 0; i--) {
                    stack.push(g.getChildAt(i));
                    depths.push(depth + 1);
                }
            }
            if (v == root || !v.isAttachedToWindow()) continue;
            int childCount = g.getChildCount();
            if (childCount < 4 || childCount > 12) continue;
            if (v.getWidth() < root.getWidth() * 0.8f) continue;
            if (v.getHeight() < 30f * density
                    || v.getHeight() > 140f * density) continue;
            v.getLocationInWindow(loc);
            if (loc[1] + v.getHeight()
                    < root.getHeight() - 170f * density) continue;
            // 0.2.84 探针实测锚点：android.widget.LinearLayout#root_view，
            // 五格 = BottomTab x4 + PublishButton（子类 BottomTab >= 3 才认，防误认普通 LinearLayout）。
            String anchorEntry = entryName(v);
            if (childCount == 5 && "root_view".equals(anchorEntry) && bottomTabChildren(g) >= 3) {
                lastFindDiag = "锚点认到 " + describe(v) + " 遍历=" + visited
                        + " 耗时=" + (SystemClock.uptimeMillis() - t0) + "ms";
                com.hoverbar.app.BarProbe.onBar(v);
                return v;
            }
            int score = 0;
            String entry = entryName(v);
            if ("root_view".equals(entry)) score += 50;
            else if ("ctu".equals(entry) || "cta".equals(entry)) score += 30;
            int hits = labelHits(g);
            score += hits * 20;
            int clickable = 0;
            boolean equalCells = childCount == 5;
            for (int i = 0; i < childCount; i++) {
                View cell = g.getChildAt(i);
                if (cell.isClickable()) clickable++;
                float ratio = (float) cell.getWidth() / root.getWidth();
                if (cell.getVisibility() != View.VISIBLE
                        || ratio < 0.12f || ratio > 0.28f) {
                    equalCells = false;
                }
            }
            if (childCount == 5 && clickable >= 4) score += 25;
            if (equalCells && clickable >= 4) score += 15;
            if (score > bestScore) {
                bestScore = score;
                best = v;
                bestDesc = describe(v) + " 格=" + childCount
                        + " 标签=" + hits + " 可点=" + clickable
                        + " id=" + (entry == null ? "无" : entry)
                        + " 分=" + score;
            }
        }
        long cost = SystemClock.uptimeMillis() - t0;
        // 门槛：id 命中+五格可点，或标签至少三格，或等宽五格+标签两格。
        if (best != null && bestScore >= 60) {
            lastFindDiag = "认到 " + bestDesc + " 遍历=" + visited
                    + " 耗时=" + cost + "ms";
            com.hoverbar.app.BarProbe.onBar(best);
            return best;
        }
        lastFindDiag = "没认到 最佳=" + (bestDesc.isEmpty() ? "无候选" : bestDesc)
                + " 遍历=" + visited + " 耗时=" + cost + "ms";
        com.hoverbar.app.BarProbe.onMiss(com.hoverbar.app.Hosts.DOUYIN, root,
                "锚点=未命中 打分未过 " + lastFindDiag);
        return null;
    }


    /** 五格里 BottomTab 子类的个数（抖音底栏锚点校验：探针实测 BottomTab x4 + PublishButton）。 */
    private static int bottomTabChildren(ViewGroup g) {
        int n = 0;
        for (int i = 0; i < g.getChildCount(); i++) {
            View c = g.getChildAt(i);
            if (c != null && c.getClass().getSimpleName().contains("BottomTab")) n++;
        }
        return n;
    }

    private static int labelHits(ViewGroup row) {
        Set<String> hits = new HashSet<>();
        ArrayDeque<View> stack = new ArrayDeque<>();
        stack.push(row);
        int visited = 0;
        while (!stack.isEmpty() && visited++ < 300) {
            View v = stack.pop();
            CharSequence cd = v.getContentDescription();
            if (cd != null) matchLabel(cd.toString().trim(), hits);
            if (v instanceof TextView) {
                CharSequence t = ((TextView) v).getText();
                if (t != null) matchLabel(t.toString().trim(), hits);
            }
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = g.getChildCount() - 1; i >= 0; i--) {
                    stack.push(g.getChildAt(i));
                }
            }
        }
        return hits.size();
    }

    private static void matchLabel(String text, Set<String> hits) {
        if (text.isEmpty() || text.length() > 12) return;
        for (String label : TAB_LABELS) {
            if (text.equalsIgnoreCase(label) || text.startsWith(label)) {
                hits.add(label);
                return;
            }
        }
    }

    // ------------------------------------------------------------ 压底色

    private static final WeakHashMap<View, Float> CHROME_ALPHA =
            new WeakHashMap<>();
    private static final WeakHashMap<View, android.graphics.drawable.Drawable>
            CHROME_BG = new WeakHashMap<>();

    /**
     * 压原生底栏底色带：栏本体与两层父壳背景摘掉，整宽矮兄弟层
     * （底色装饰）alpha 压零并登记还原。保护：带文字/可点子项的
     * 兄弟层不压（那是内容不是底色），高过栏 1.5 倍的不压。
     */
    public static String lastChromeDiag = "";

    public static void suppressChrome(View bar) {
        if (bar == null) return;
        int cleared = 0;
        int suppressed = 0;
        try {
            if (bar.getBackground() != null) cleared++;
            clearBg(bar);
            View cur = bar;
            // 底色只摘原生底栏层：栏本体+祖先壳背景全摘（视频铺到
            // Dock 后面透出来），兄弟整宽底色带压零；带文字/可点的
            // 兄弟是控件内容不压，视频画面本身不在栏祖先链上不动。
            for (int level = 0; level < 10; level++) {
                if (!(cur.getParent() instanceof ViewGroup)) break;
                ViewGroup parent = (ViewGroup) cur.getParent();
                if (parent.getBackground() != null) cleared++;
                clearBg(parent);
                for (int i = 0; i < parent.getChildCount(); i++) {
                    View child = parent.getChildAt(i);
                    if (child == cur) continue;
                    if (child.getWidth() < bar.getWidth() * 0.8f) continue;
                    if (child.getHeight() > bar.getHeight() * 2.5f) continue;
                    if (hasTextOrClickable(child, 0)) continue;
                    if (!CHROME_ALPHA.containsKey(child)) {
                        CHROME_ALPHA.put(child, child.getAlpha());
                    }
                    if (child.getAlpha() != 0f) {
                        child.setAlpha(0f);
                        suppressed++;
                    }
                }
                cur = parent;
            }
            lastChromeDiag = "摘背景=" + cleared + " 压底色带=" + suppressed;
        } catch (Throwable ignored) {
        }
    }

    private static void clearBg(View v) {
        try {
            if (v.getBackground() != null) {
                if (!CHROME_BG.containsKey(v)) {
                    CHROME_BG.put(v, v.getBackground());
                }
                v.setBackground(null);
            }
        } catch (Throwable ignored) {
        }
    }

    private static boolean hasText(View v, int depth) {
        if (depth > 4) return false;
        if (v instanceof TextView
                && !TextUtils.isEmpty(((TextView) v).getText())) return true;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                if (hasText(g.getChildAt(i), depth + 1)) return true;
            }
        }
        return false;
    }

    private static boolean hasTextOrClickable(View v, int depth) {
        if (depth > 4) return false;
        if (v.isClickable()) return true;
        if (v instanceof TextView
                && !TextUtils.isEmpty(((TextView) v).getText())) return true;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                if (hasTextOrClickable(g.getChildAt(i), depth + 1)) return true;
            }
        }
        return false;
    }

    /**
     * 历史底带清除（旧桥 clearChannelBottomBand，0.2.28-0.2.36
     * 实证）：整宽底带高 12dp~max(160dp,2.6 倍栏高)、底边距屏底
     * -16dp~栏高+48dp，背景/前景清掉登记还原；可点+有文字的真
     * 底栏不动。视频页只清底带背景、绝不延伸容器（延伸把翻页
     * pager 顶没，0.2.33 实证）。深搜剪不可见/屏外，预算 9000。
     */
    public static String lastBandDiag = "";

    public static String clearBottomBand(View root, View bar) {
        if (root == null || bar == null) return lastBandDiag;
        float density = root.getResources().getDisplayMetrics().density;
        int w = root.getWidth();
        int h = root.getHeight();
        if (w <= 0 || h <= 0) return lastBandDiag;
        int barH = Math.max(bar.getHeight(), (int) (48f * density));
        int bandMaxH = Math.max((int) (160f * density),
                (int) (barH * 2.6f));
        int bandGapMax = barH + (int) (48f * density);
        int cleared = 0;
        // 近失诊断：日志清底带恒 0 时分不清卡在哪一项。只记计数+
        // 最大的一颗受保护候选（类/几何/间隙），不改判据本身。
        int nearProtected = 0;
        int nearNoBg = 0;
        int nearHeight = 0;
        int nearGap = 0;
        String nearDesc = "";
        long nearArea = -1L;
        int clearedProtectedBg = 0;
        StringBuilder bandSamples = new StringBuilder();
        int[] loc = new int[2];
        int[] rootLoc = new int[2];
        root.getLocationInWindow(rootLoc);
        int rootBottom = rootLoc[1] + h;
        ArrayDeque<View> stack = new ArrayDeque<>();
        stack.push(root);
        int visited = 0;
        while (!stack.isEmpty() && visited < 9000) {
            View v = stack.pop();
            visited++;
            if (v != root && (v.getVisibility() != View.VISIBLE
                    || v.getAlpha() <= 0.01f)) continue;
            v.getLocationInWindow(loc);
            if (v != root && v.getWidth() > 0
                    && (loc[0] + v.getWidth() <= 0 || loc[0] >= w)) {
                continue;
            }
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = g.getChildCount() - 1; i >= 0; i--) {
                    stack.push(g.getChildAt(i));
                }
            }
            if (v == root || v == bar || isDescendantOf(v, bar)) continue;
            if (v.getWidth() < w * 0.8f) continue;
            int gapBelow = rootBottom - (loc[1] + v.getHeight());
            if (v.getHeight() < 12f * density
                    || v.getHeight() > bandMaxH) {
                if (v.getBackground() != null
                        || v.getForeground() != null) nearHeight++;
                continue;
            }
            if (gapBelow < -16f * density || gapBelow > bandGapMax) {
                if (v.getBackground() != null
                        || v.getForeground() != null) nearGap++;
                continue;
            }
            if (bandSamples.length() < 220) {
                bandSamples.append(' ').append(describe(v))
                        .append("间隙=").append(gapBelow)
                        .append("bg=").append(v.getBackground() != null)
                        .append("fg=").append(v.getForeground() != null)
                        .append("文=").append(hasText(v, 0))
                        .append("点=").append(hasClickable(v, 0));
            }
            if (v.getBackground() == null && v.getForeground() == null) {
                nearNoBg++;
                continue;
            }
            // 可点+有文字是真底栏/控件，不清；纯底色带清。
            if (hasText(v, 0) && hasClickable(v, 0)) {
                // 受保护的是控件内容本身，但它自带的整宽背景就是
                // Dock 后面那条底色（日志最大保护候选 1280x159/
                // 176 bg=true）：只摘背景登记还原，文字/可点/前景
                // 不动。限栏高1.6倍内矮带，整页容器不摘。
                if (v.getBackground() != null
                        && v.getHeight() <= barH * 1.6f) {
                    clearBg(v);
                    clearedProtectedBg++;
                }
                nearProtected++;
                long area = (long) v.getWidth() * v.getHeight();
                if (area > nearArea) {
                    nearArea = area;
                    nearDesc = describe(v) + " 间隙=" + gapBelow
                            + " bg=" + (v.getBackground() != null)
                            + " fg=" + (v.getForeground() != null);
                }
                continue;
            }
            clearBg(v);
            try {
                if (v.getForeground() != null) v.setForeground(null);
            } catch (Throwable ignored) {
            }
            cleared++;
        }
        lastBandDiag = "清底带=" + cleared + " 摘保护带bg="
                + clearedProtectedBg + " 遍历=" + visited
                + " 近失(保护=" + nearProtected + " 无背景=" + nearNoBg
                + " 高不对=" + nearHeight + " 间隙不对=" + nearGap + ")"
                + (nearDesc.isEmpty() ? "" : " 最大保护候选=" + nearDesc)
                + (bandSamples.length() == 0 ? ""
                        : " 底带样本=" + bandSamples);
        return lastBandDiag;
    }

    private static boolean hasClickable(View v, int depth) {
        if (depth > 4) return false;
        if (v.isClickable()) return true;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                if (hasClickable(g.getChildAt(i), depth + 1)) return true;
            }
        }
        return false;
    }

    public static void restoreChrome() {
        CHROME_ALPHA.clear();
        for (java.util.Map.Entry<View, android.graphics.drawable.Drawable> e
                : new ArrayList<>(CHROME_BG.entrySet())) {
            try {
                e.getKey().setBackground(e.getValue());
            } catch (Throwable ignored) {
            }
        }
        CHROME_BG.clear();
    }

    // ------------------------------------------------------------ 页面状态

    /**
     * 一遍扫描判页面：顶部频道文案、商城/团购、侧边栏、评论面板、
     * 消息输入。预算 3000/深度 14，只认文案与输入框语义。
     */
    private static String activityName(View root) {
        try {
            android.content.Context ctx = root.getContext();
            for (int i = 0; i < 6 && ctx != null; i++) {
                String n = ctx.getClass().getName();
                if (ctx instanceof android.app.Activity) return n;
                if (ctx instanceof android.content.ContextWrapper) {
                    ctx = ((android.content.ContextWrapper) ctx)
                            .getBaseContext();
                } else {
                    break;
                }
            }
        } catch (Throwable ignored) {
        }
        // 2026-12-22：root 的 Context 多数是 ContextImpl（不挂 Activity），
        // 以前这里直接返回 "android.app.ContextImpl" —— 评论页/他人主页/
        // 聊天页的类名判据于是永远 false，Dock 该隐藏的地方全都没隐藏
        // （日志满屏 类名=android.app.ContextImpl）。拿不到就退回当前顶层
        // Activity 的类名。
        try {
            android.app.Activity act = Glass.topActivity();
            if (act != null) return act.getClass().getName();
        } catch (Throwable ignored) {
        }
        return "";
    }

    private static boolean onScreenX(View v, int w, int[] loc) {
        v.getLocationInWindow(loc);
        return loc[0] + v.getWidth() > 0 && loc[0] < w;
    }

    /** 评论信号纵向也在屏：面板关闭后残留的屏下标题/输入框/
     *  回复文案不许继续喂锁存，否则 Dock 永不回来（深扫后
     *  屏下残留够得着，旧深度够不着）。loc 须已取过。 */
    private static boolean onScreenY(View v, int h, int[] loc) {
        return loc[1] + v.getHeight() > 0 && loc[1] < h;
    }

    public static State scanState(View root, int selectedTab) {
        State st = new State();
        long t0 = SystemClock.uptimeMillis();
        if (root == null || root.getWidth() <= 0) return st;
        int w = root.getWidth();
        int h = root.getHeight();
        // 历史有效路子（旧自研桥 detectChat/detectOtherProfile/
        // detectLayoutFreeze，0.2.38 前）：深搜+剪不可见/横向屏外
        // 子树、预算 9000。重写后预算砍到 3000，抖音大树里常耗尽
        // 在到达面板/输入框之前，三处判定一起漏（用户 18:44）。
        ArrayDeque<View> stack = new ArrayDeque<>();
        ArrayDeque<Integer> depths = new ArrayDeque<>();
        stack.push(root);
        depths.push(0);
        int[] loc = new int[2];
        String bestChannel = "";
        float bestChannelScore = -1f;
        boolean commentInput = false;
        boolean commentSend = false;
        boolean sidebarHit = false;
        boolean chatInput = false;
        boolean holdTalk = false;
        boolean chatSend = false;
        int listSignals = 0;
        boolean commentTitle = false;
        boolean searchWorks = false;
        boolean worksCount = false;
        boolean followBtn = false;
        boolean profileStats = false;
        boolean commentWeakTitle = false;
        int replySignals = 0;
        boolean commentComposer = false;
        boolean commentClassPanel = false;
        boolean videoShrunk = false;
        boolean likes = false;
        boolean fans = false;
        boolean followButton = false;
        boolean bareFollow = false;
        boolean privateMsg = false;
        boolean profileVeto = false;
        while (!stack.isEmpty() && st.scanned < 9000) {
            View v = stack.pop();
            int depth = depths.pop();
            st.scanned++;
            if (depth > st.maxDepth) st.maxDepth = depth;
            if (v != root && (v.getVisibility() != View.VISIBLE
                    || v.getAlpha() <= 0.01f)) {
                st.prunedInvisible++;
                continue;
            }
            // 深度上限 40（与树转储 DUMP_MAX_DEPTH 同口径）：旧上限
            // 14 时日志扫描恒 88~197 节点、频道恒无、视频证据恒
            // false、聊天/主页信号全 false —— 抖音 feed/面板/输入框
            // 都埋在 14 层以下，预算 9000 根本用不上。无深度限制的
            // 底带扫描同机遍历 780，证明树本身够得着。预算仍 9000
            // 封顶，剪不可见/屏外照旧，误伤面不变。
            if (v instanceof ViewGroup && depth >= 40
                    && ((ViewGroup) v).getChildCount() > 0) {
                st.depthCapped++;
            }
            if (v instanceof ViewGroup && depth < 40) {
                ViewGroup g = (ViewGroup) v;
                // 屏外整宽子树剪枝（pager 邻页不算当前页）。
                if (v != root && v.getWidth() >= w * 0.5f) {
                    v.getLocationInWindow(loc);
                    if (loc[0] + v.getWidth() <= 0 || loc[0] >= w) {
                        st.prunedOffscreen++;
                        continue;
                    }
                }
                for (int i = g.getChildCount() - 1; i >= 0; i--) {
                    stack.push(g.getChildAt(i));
                    depths.push(depth + 1);
                }
            }
            // 评论面板类名（历史判据）：Comment 整宽面板直接认。
            if (v instanceof ViewGroup && v.isShown()
                    && v.getClass().getSimpleName().contains("Comment")
                    && v.getWidth() >= w * 0.85f
                    && v.getHeight() >= h * 0.2f) {
                // 深扫后邻页面板也够得着：横向不在屏的不算当前页。
                v.getLocationInWindow(loc);
                if (loc[0] + v.getWidth() > 0 && loc[0] < w
                        && onScreenY(v, h, loc)) {
                    commentClassPanel = true;
                }
            }
            // 视频面被宿主缩到屏高 40%~85%（历史几何兜底）：评论/
            // 长按展开时宿主动画缩小视频面，正常 feed 满高。
            if ((v instanceof android.view.SurfaceView
                    || v instanceof android.view.TextureView)
                    && v.isShown() && v.getWidth() >= w * 0.9f) {
                v.getLocationInWindow(loc);
                if (loc[1] <= h * 0.3f
                        && v.getHeight() >= h * 0.4f
                        && v.getHeight() <= h * 0.85f) {
                    videoShrunk = true;
                }
            }
            if (v instanceof EditText && v.isShown()
                    && onScreenX(v, w, loc)) {
                CharSequence hint = ((EditText) v).getHint();
                String hs = hint == null ? "" : hint.toString();
                if (hs.contains("说点什么") || hs.contains("评论")
                        || hs.contains("发消息") || hs.contains("发送")) {
                    commentInput = true;
                }
                // 评论面板输入框占位（截图 18:44「发条评论，和大家
                // 一起讨论」）：视频底部入口是「说点什么」，发条评论
                // 只在面板里，强信号。旧判据没认这个文案。
                if ((hs.contains("发条评论")
                        || hs.contains("和大家一起讨论"))
                        && onScreenY(v, h, loc)) {
                    commentComposer = true;
                    commentInput = true;
                }
                // 历史聊天判据：宽输入框 hint 发消息/按住说话不限
                // 位置；屏下 35% 以下 hint 发送/消息/空也认。
                if (v.getWidth() >= w * 0.3f) {
                    if (hs.contains("发消息") || hs.contains("按住说话")) {
                        chatInput = true;
                    } else {
                        v.getLocationInWindow(loc);
                        if (loc[1] >= h * 0.35f && loc[1] < h
                                && (hs.contains("发送")
                                || hs.contains("消息") || hs.isEmpty())
                                && !hs.contains("评论")
                                && !hs.contains("说点什么")) {
                            chatInput = true;
                        }
                    }
                }
                // 聊天会话输入框语义（评论框的说点什么/评论不算）。
                if (hs.contains("搜索") && hs.contains("作品")) {
                    searchWorks = true;
                }
                if ((hs.contains("留下你的精彩评论")
                        || hs.contains("善语结善缘"))
                        && onScreenY(v, h, loc)) {
                    commentComposer = true;
                }
            }
            CharSequence cd = v.getContentDescription();
            if (cd != null && v.isShown() && onScreenX(v, w, loc)) {
                String cds = cd.toString().trim();
                if (cds.contains("按住说话")) holdTalk = true;
                if (cds.contains("发送消息") || cds.contains("发消息")) {
                    chatSend = true;
                }
                if (cds.contains("搜索") && cds.contains("作品")) {
                    searchWorks = true;
                }
                if (cds.contains("关注他") || cds.contains("关注她")
                        || cds.contains("已关注")) {
                    followBtn = true;
                }
                if (cds.contains("发条评论") && onScreenY(v, h, loc)) {
                    commentComposer = true;
                }
            }
            // 语义节点认自绘输入框（官方 AccessibilityNodeInfo：
            // isEditable/getHintText）：宿主自绘 composer 不是
            // EditText 时，几何/类名猜不到，语义树里它就是可编辑
            // 节点带 hint。只对宽幅下半屏候选建节点，成本有界。
            if (!(v instanceof EditText) && v.isShown()
                    && v.getWidth() >= w * 0.3f) {
                String cn = v.getClass().getSimpleName();
                if (cn.contains("Edit") || cn.contains("Input")
                        || cn.contains("Composer")) {
                    try {
                        android.view.accessibility.AccessibilityNodeInfo
                                node = v.createAccessibilityNodeInfo();
                        if (node != null) {
                            if (node.isEditable()) {
                                CharSequence hint = node.getHintText();
                                String hs = hint == null ? ""
                                        : hint.toString();
                                v.getLocationInWindow(loc);
                                if ((hs.contains("发条评论")
                                        || hs.contains("留下你的精彩评论"))
                                        && onScreenY(v, h, loc)) {
                                    commentComposer = true;
                                    commentInput = true;
                                } else if (hs.contains("发消息")
                                        || hs.contains("按住说话")) {
                                    chatInput = true;
                                }
                            }
                            node.recycle();
                        }
                    } catch (Throwable ignored) {
                    }
                }
            }
            if (!(v instanceof TextView) || !v.isShown()) continue;
            CharSequence cs = ((TextView) v).getText();
            if (cs == null) continue;
            String text = cs.toString().trim();
            if (text.isEmpty() || text.length() > 16) continue;
            v.getLocationInWindow(loc);
            if (loc[0] + v.getWidth() <= 0 || loc[0] >= w) continue;
            if (TOP_CHANNELS.contains(text) && loc[1] >= 0
                    && loc[1] <= h * 0.16f) {
                float score = ((TextView) v).getTextSize();
                if (v.isSelected()) score += 1000f;
                if (((TextView) v).getTypeface() != null
                        && ((TextView) v).getTypeface().isBold()) score += 30f;
                if (score > bestChannelScore) {
                    bestChannelScore = score;
                    bestChannel = text;
                }
            }
            if ("发送".equals(text) && loc[1] > h * 0.5f) commentSend = true;
            if (text.contains("按住说话")) holdTalk = true;
            if (text.contains("搜索") && text.contains("作品")) {
                searchWorks = true;
            }
            // 作品数常拆成「作品」+数字两个 TextView，精确词也算。
            if (loc[1] < h * 0.6f && ("作品".equals(text)
                    || (text.startsWith("作品")
                    && text.replaceAll("[^0-9]", "").length() > 0))) {
                worksCount = true;
            }
            // 关注钮排除频道词「关注」本身（视频顶部频道就是它，
            // 旧判据让视频页主页信号恒真）；主页是 +关注/已关注。
            if (loc[1] < h * 0.35f && !"关注".equals(text)
                    && (text.contains("关注") && text.length() <= 6)) {
                followBtn = true;
            }
            if ("获赞".equals(text) || "粉丝".equals(text)
                    || "喜欢".equals(text)) {
                profileStats = true;
            }
            if ((text.contains("全部评论") || text.contains("热门评论")
                    || text.contains("最新评论") || text.endsWith("条评论")
                    // 面板头常是「评论 984」（截图 18:44），旧判据
                    // 只认强标题整词与弱标题精确「评论」，这个形态
                    // 两边都不中，评论判定整条漏掉。
                    || text.matches("评论\\s*[0-9][0-9.,]*[万亿kK+]?"))
                    && onScreenY(v, h, loc)) {
                commentTitle = true;
            }
            if ((text.contains("发条评论")
                    || text.contains("和大家一起讨论"))
                    && onScreenY(v, h, loc)) {
                commentComposer = true;
                commentInput = true;
            }
            // 历史主页判据（旧桥 detectOtherProfile）：获赞+粉丝
            // 双现+关注钮形（裸关注须另有私信），编辑资料/我的订单/
            // 我的钱包一票否决（自己页）。作品/抖音号不单独凑数。
            if ("编辑资料".equals(text) || "我的订单".equals(text)
                    || "我的钱包".equals(text)) profileVeto = true;
            // 主页统计常是合并文案（获赞1.2万/粉丝3万）或语义节点，
            // 精确相等整组漏认、别人主页 Dock 不隐藏。改包含匹配，
            // 仍须获赞+粉丝+关注/私信组合才触发，视频页不误认。
            if (text.contains("获赞")) likes = true;
            if (text.contains("粉丝")) fans = true;
            if (text.contains("私信")) privateMsg = true;
            if (text.contains("+关注") || text.contains("+ 关注")
                    || text.contains("＋关注") || text.contains("已关注")
                    || text.contains("互相关注") || text.contains("回关")
                    || text.contains("关注TA") || text.contains("关注 Ta")
                    || text.contains("关注他") || text.contains("关注她")) {
                followButton = true;
            }
            if ("关注".equals(text)) bareFollow = true;
            // 历史聊天文字判据：发消息/按住说话不限位置。
            if (text.startsWith("发消息") || text.contains("按住说话")) {
                chatInput = true;
            }
            if ((text.contains("留下你的精彩评论")
                    || text.contains("善语结善缘"))
                    && onScreenY(v, h, loc)) {
                commentComposer = true;
            }
            // 评论面板弱标题：面板头常只有「评论」/热门/最新，
            // 旧判据只认全部评论等强标题，没打字没发送钮时漏判，
            // 抬高就误伤评论区（用户 15:13）。
            if (loc[1] > h * 0.12f && loc[1] < h * 0.8f
                    && ("评论".equals(text) || "热门".equals(text)
                    || "最新".equals(text))) {
                commentWeakTitle = true;
            }
            if (("回复".equals(text) || text.startsWith("回复 ")
                    || text.matches("展开[0-9]+条回复"))
                    && onScreenY(v, h, loc)) {
                replySignals++;
            }
            // 消息列表强信号（会话列表页才有，聊天页没有）。
            if ("互动消息".equals(text) || "私信助手".equals(text)
                    || "消息通知".equals(text) || "搜索联系人".equals(text)
                    || "朋友私信".equals(text)) {
                listSignals++;
            }
            if (loc[0] < w * 0.7f && ("我的订单".equals(text)
                    || "设置".equals(text) && loc[1] > h * 0.6f
                    || "观看历史".equals(text) || "离线缓存".equals(text))) {
                sidebarHit = true;
            }
        }
        st.channel = bestChannel;
        st.shop = "商城".equals(bestChannel);
        st.groupBuy = "团购".equals(bestChannel);
        st.sidebar = sidebarHit;
        String actName = activityName(root);
        boolean commentAct = actName.contains("Comment");
        // 视频缩单独不算评论（2026-12-22 日志：正常视频面高
        // 40%~85% 恒真、其余信号全 false，却判评论面板，Dock
        // 反复隐藏恢复原生=原生栏闪、控件全停、底色回来）。
        // 视频缩只作佐证：须另有弱标题/回复/评论输入框之一。
        // 真评论（强标题/面板类/面板输入框齐全）路径不变。
        st.commentPanel = !chatInput && (commentTitle || commentComposer
                || commentClassPanel || commentAct
                || (videoShrunk && (commentWeakTitle
                || replySignals >= 1 || commentInput))
                || (commentInput && (commentSend || commentWeakTitle
                || replySignals >= 2)));
        // 评论面板精确信号（Fragment.performResume，类名含 comment）：面板一开就认，
        // 面板翻动导致文本节点换掉、判据漏一拍时，Dock 不再冒出来。
        if (DouyinNativePages.commentPanelForeground()) st.commentPanel = true;
        st.commentSignals = "输入=" + commentInput + " 发送=" + commentSend
                + " 强标题=" + commentTitle + " 弱标题=" + commentWeakTitle
                + " 面板输入框=" + commentComposer
                + " 面板类=" + commentClassPanel + " 视频缩=" + videoShrunk
                + " 回复=" + replySignals;
        // 弱标题（热门/最新）视频页也可能有，不算锁存保持信号；
        // 发送语义消息列表也可能有，聊天只认按住说话保持。
        st.commentSignalAny = commentTitle || commentComposer
                || commentClassPanel || replySignals >= 2;
        st.chatSignalAny = holdTalk;
        st.profileLatchSignal = searchWorks || worksCount
                || (likes && fans) || (followButton && privateMsg);
        st.messageComposer = selectedTab == 3 && commentInput;
        // 聊天判据认会话本身：聊天输入框语义，或按住说话+发送语义；
        // 评论面板（说点什么）不算聊天；从别处进会话同样收。
        // 历史：Activity 类名带 Chat/Conversation 直接认聊天。
        st.chatPage = !st.commentPanel
                && (chatInput || actName.contains("Chat")
                || actName.contains("Conversation")
                || (holdTalk && (chatSend || commentSend)));
        st.messageList = selectedTab == 3 && listSignals > 0 && !st.chatPage;
        st.chatSignals = "输入=" + chatInput + " 按住说话=" + holdTalk
                + " 发送=" + (chatSend || commentSend)
                + " 列表信号=" + listSignals;
        st.profile = selectedTab == 4;
        // 历史主页判据恢复（见上）：获赞+粉丝+关注钮形/裸关注+
        // 私信，否决字样在就不认；Activity 带 Profile 直接认
        // （自己主页走底栏格不开新 Activity）。搜作品是 14:09
        // 作品网格截图实证，保留。
        boolean profileAct = actName.contains("Profile")
                && !actName.contains("Main");
        // 进主页第一拍常只有「作品」格、获赞/粉丝/私信还没
        // 加载或在折叠区下，翻动后才齐（2026-12-22 日志
        // 21:00:40 作品数先 true、其余后到）。视频格+频道词
        // 读空+作品格=已离开视频流进主页作品页，当场认；
        // 自己主页格4排除、否决字样排除，视频页频道词在不误认。
        boolean worksEntry = worksCount && bestChannel.isEmpty()
                && (selectedTab == 0 || selectedTab == 1);
        st.profilePage = selectedTab != 4 && !profileVeto
                && (profileAct || searchWorks || worksEntry
                || (likes && fans
                && (followButton || (bareFollow && privateMsg))));
        // 精确页面信号（DouyinNativePages，官方包 41.7.0 三个未混淆 Activity）：
        // 别人主页当拍就认，不用等「搜作品 / 获赞+粉丝 / 关注钮」文字凑齐
        // （用户报「进主页 Dock 不立刻消失、翻动才收」）。反过来，详情页在
        // 前台且没有任何主页强信号时，一条「作品数」弱判据不再把视频页
        // 误判成主页/作品页（用户报「竖列翻页瞬间消失」）。
        boolean nvProfile = DouyinNativePages.otherProfileForeground();
        boolean nvDetail = DouyinNativePages.videoDetailForeground();
        if (nvProfile) {
            st.profilePage = true;
        } else if (nvDetail && !(searchWorks || (likes && fans))) {
            st.profilePage = false;
        }
        st.profileSignalAny = searchWorks || worksCount || followBtn
                || profileStats;
        st.profileSignals = "搜作品=" + searchWorks + " 作品数=" + worksCount
                + " 关注钮=" + followBtn + " 获赞=" + likes
                + " 粉丝=" + fans + " 私信=" + privateMsg
                + " 关注钮形=" + followButton + " 否决=" + profileVeto
                + " 类名=" + actName;
        // 视频正证据：顶部频道词（商城/团购除外），或视频底部
        // 评论入口（说点什么）且不在评论面板/主页/聊天。别人主页
        // 两样都没有，判定漏扫时竖条与抬高也兜底停。
        st.feedEvidence = (TOP_CHANNELS.contains(bestChannel)
                && !st.shop && !st.groupBuy)
                // 视频详情页前台 = 视频正在放，翻页瞬间频道词读空也不再
                // 把整页判成「不是视频页」（竖列消失的根）。
                || (nvDetail && !st.profilePage && !st.chatPage
                && !st.commentPanel && !st.profileSignalAny)
                || (commentInput && !st.commentPanel && !st.profilePage
                && !st.profileSignalAny && !st.chatPage
                && (selectedTab == 0 || selectedTab == 1));
        try {
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                android.view.WindowInsets insets =
                        root.getRootWindowInsets();
                st.imeVisible = insets != null && insets.isVisible(
                        android.view.WindowInsets.Type.ime());
            }
        } catch (Throwable ignored) {
        }
        st.scanCostMs = SystemClock.uptimeMillis() - t0;
        return st;
    }

    // ------------------------------------------------------------ 控件抬高

    private static final WeakHashMap<View, Float> RAISED =
            new WeakHashMap<>();
    /** true=bottomMargin 路，false=translationY 路。margin 对
     *  顶锚/双约束容器不挪底边，只会越加越大（棘轮），实测
     *  不生效就换 translationY 并记下，不再反复试 margin。 */
    private static final WeakHashMap<View, Boolean> RAISED_MARGIN_MODE =
            new WeakHashMap<>();
    private static final java.util.Map<View, Integer> RAISED_MISS =
            new java.util.WeakHashMap<>();
    private static String lastRaiseDiag = "";

    /**
     * 视频控件固定抬高：控件容器底边对齐 Dock 顶上方 4dp，出现即在
     * 抬高位（preDraw 里调用、画前生效，无升起过程），translationY
     * 移动触摸跟着走仍可点击。候选保护：不碰原生栏子树、不碰评论框
     * （含 EditText 的容器）、不碰右侧竖条窄列、不碰页脚小链接行
     * （高 <24dp）、不碰悬浮按钮（宽 <50% 屏）。
     *
     * @return 诊断串（目标线/抬高数），变化时调用方打日志
     */
    public static String applyControls(View root, View bar, int dockTopPx,
                                       boolean videoPage) {
        if (root == null || dockTopPx <= 0) return lastRaiseDiag;
        float density = root.getResources().getDisplayMetrics().density;
        int targetBottom = dockTopPx - (int) (4f * density);
        if (!videoPage) {
            restoreControls();
            lastRaiseDiag = "非视频页已还原 目标底边=" + targetBottom;
            return lastRaiseDiag;
        }
        int w = root.getWidth();
        int h = root.getHeight();
        List<View> candidates = new ArrayList<>();
        ArrayDeque<View> stack = new ArrayDeque<>();
        ArrayDeque<Integer> depths = new ArrayDeque<>();
        stack.push(root);
        depths.push(0);
        int visited = 0;
        int depthCapped = 0;
        int nearBottom = 0;
        int nearTop = 0;
        int nearComment = 0;
        int nearNoText = 0;
        String nearDesc = "";
        int[] loc = new int[2];
        // 深度上限 40 同 scanState：旧上限 16 时日志遍历恒 127、
        // 候选恒 0，控件容器埋在 16 层以下根本扫不到。
        while (!stack.isEmpty() && visited < 9000) {
            View v = stack.pop();
            int depth = depths.pop();
            visited++;
            if (v != root && (v.getVisibility() != View.VISIBLE
                    || v.getAlpha() <= 0.01f)) {
                continue;
            }
            if (v == bar || isDescendantOf(v, bar)) continue;
            if (v instanceof ViewGroup && depth >= 40
                    && ((ViewGroup) v).getChildCount() > 0) depthCapped++;
            if (v instanceof ViewGroup && depth < 40) {
                ViewGroup g = (ViewGroup) v;
                if (v != root && v.getWidth() >= w * 0.5f) {
                    v.getLocationInWindow(loc);
                    if (loc[0] + v.getWidth() <= 0 || loc[0] >= w) continue;
                }
                for (int i = g.getChildCount() - 1; i >= 0; i--) {
                    stack.push(g.getChildAt(i));
                    depths.push(depth + 1);
                }
            }
            if (v == root || !(v instanceof ViewGroup)) continue;
            if (v.getWidth() < w * 0.35f) continue;
            if (v.getHeight() < 24f * density
                    || v.getHeight() > 260f * density) continue;
            v.getLocationInWindow(loc);
            if (loc[0] + v.getWidth() <= 0 || loc[0] >= w) continue;
            int bottom = loc[1] + v.getHeight();
            // 已抬控件的 bottom 已含位移、恰停目标线：按自然底边
            // （扣掉我们加的位移）判候选，否则抬到位就被过滤掉、
            // 下一帧还原再抬，反复抬高抬下（刚刚看过/评论同因）。
            Float raisedOrig = RAISED.get(v);
            float shift = 0f;
            if (raisedOrig != null) {
                Boolean marginMode = RAISED_MARGIN_MODE.get(v);
                shift = Boolean.TRUE.equals(marginMode)
                        ? marginOf(v) - raisedOrig
                        : raisedOrig - v.getTranslationY();
            }
            // shift 是已抬量：现底边=自然底边-shift，故自然底边
            // =现底边+shift。旧写法减 shift 把已抬到位（底2460）
            // 算成自然底2148、候选被过滤，漏认3拍还原再抬，
            // 控件永远固定不住（2026-12-22 日志实证）。
            float naturalBottom = bottom + shift;
            float naturalTop = loc[1] + shift;
            // 控件容器自然底边落在 Dock 区附近才抬；自然底边已在
            // 目标线以上的不动（原生已避让），沉到屏底以下的整页
            // 容器不算控件。
            if (naturalBottom <= targetBottom) {
                // 自然底边已在目标线以上：原生已避让或候选认错层，
                // 记最大的一颗近失，下份日志能判控件到底停在哪。
                if (naturalBottom > targetBottom - 160f * density) {
                    nearBottom++;
                    if (nearDesc.isEmpty()) {
                        nearDesc = describe(v) + "自然底="
                                + Math.round(naturalBottom);
                    }
                }
                continue;
            }
            if (naturalBottom > h + 4f * density) continue;
            if (naturalTop < h * 0.40f) { nearTop++; continue; }
            // 含评论入口 EditText 的视频控件容器不能整棵排除——
            // 旧版就是这样视频控件永远抬不起来（用户 15:13）；
            // 只排除评论面板量级的大容器（高>120dp 且含输入框），
            // 评论区本体靠 commentPanel 门控全停。
            if (v.getHeight() > 120f * density
                    && containsEditText(v, 0)) { nearComment++; continue; }
            if (containsCommentText(v, 0)) { nearComment++; continue; }
            if (!containsText(v, 0) && !v.isClickable()) {
                nearNoText++;
                continue;
            }
            candidates.add(v);
        }
        // 只抬最外层候选，嵌套候选跟外层一起走不重复抬。按面积
        // 从大到小取、只和已取的外层比祖先关系：深度放开后候选
        // 变多，旧 O(n^2) 全对全比每帧跑会烧主线程。
        candidates.sort((a, b) -> Long.compare(
                (long) b.getWidth() * b.getHeight(),
                (long) a.getWidth() * a.getHeight()));
        List<View> outer = new ArrayList<>();
        for (View c : candidates) {
            boolean nested = false;
            for (View o : outer) {
                if (isDescendantOf(c, o)) { nested = true; break; }
            }
            if (!nested) outer.add(c);
        }
        Set<View> keep = new HashSet<>(outer);
        // 身份迟滞（用户13:53控件一直反复抬高）：翻页动画中候选
        // alpha/底边抖动，一拍没扫到就立刻还原、下一拍再抬，
        // 就是反复抬高。已抬控件连续漏认3拍（约240ms）或脱离
        // 窗口才还原；评论/聊天/主页门控走 restoreControls 立即
        // 全停，不受迟滞影响，评论区不被抬住。
        for (View old : new ArrayList<>(RAISED.keySet())) {
            if (keep.contains(old)) {
                RAISED_MISS.remove(old);
                continue;
            }
            int miss = RAISED_MISS.containsKey(old)
                    ? RAISED_MISS.get(old) + 1 : 1;
            if (miss >= 3 || !old.isAttachedToWindow()) {
                RAISED_MISS.remove(old);
                restoreOne(old);
            } else {
                RAISED_MISS.put(old, miss);
            }
        }
        int raised = 0;
        StringBuilder detail = new StringBuilder();
        for (View c : outer) {
            // 抬高只挪控件本身不带底色层：候选容器自带整宽底色摘掉
            // 登记还原，控件浮在铺到底的视频上、间隙透视频。底色
            // 常挂在候选上一两层矮壳上（清底带受保护候选就是它），
            // 只摘同带矮壳（整宽、高<=260dp、底边在 Dock 带内、
            // 顶在屏下半），不碰整页容器背景、不延伸布局。
            clearBg(c);
            View shell = c;
            for (int level = 0; level < 2; level++) {
                if (!(shell.getParent() instanceof View)) break;
                shell = (View) shell.getParent();
                if (shell == bar || shell.getWidth() < w * 0.8f) continue;
                if (shell.getHeight() > 260f * density) continue;
                shell.getLocationInWindow(loc);
                int shellBottom = loc[1] + shell.getHeight();
                if (loc[1] < h * 0.40f
                        || shellBottom <= targetBottom
                        || shellBottom > h + 4f * density) continue;
                clearBg(shell);
            }
            c.getLocationInWindow(loc);
            int bottom = loc[1] + c.getHeight();
            // 历史有效路子 bottomMargin（LiquidTab 口径，STATUS
            // 实证）：translationY 会被抖音逐帧动画重写回去，控件
            // 抬不起来；bottomMargin+requestLayout 宿主不重写。
            // 每帧复核：宿主改写 margin 就再顶回去。无 margin 的
            // 布局参数才退 translationY。
            boolean hasMargin = c.getLayoutParams()
                    instanceof ViewGroup.MarginLayoutParams;
            Boolean mode = RAISED_MARGIN_MODE.get(c);
            boolean marginMode = mode != null ? mode : hasMargin;
            float orig = RAISED.containsKey(c)
                    ? RAISED.get(c)
                    : (marginMode ? marginOf(c) : c.getTranslationY());
            // margin 路：底边距加大把控件顶上去；translationY 兜底
            // 路方向相反。shift 统一记「已抬量」= margin-原值 /
            // 原 translationY-现 translationY，候选自然底边据此算。
            float curShift = marginMode ? marginOf(c) - orig
                    : orig - c.getTranslationY();
            // margin 已加够量、底边却还压在目标线下：这颗是顶锚/
            // 双约束容器，bottomMargin 不挪底边，旧写法每帧把
            // margin 再加一截棘轮涨、控件纹丝不动。还原 margin、
            // 换 translationY 顶，并记下模式不再试 margin。
            // 部分生效也换位移（抬得不够高）：margin 只挪半截时
            // 旧条件 curShift>=缺口永远不成立、一直加 margin 停
            // 不到目标线。已加量达到缺口一半、底边仍压线下就换。
            if (marginMode && curShift > 4f * density
                    && bottom > targetBottom + 2f * density
                    && curShift >= (bottom - targetBottom) * 0.5f) {
                DouyinLayoutGuard.release(c, DouyinLayoutGuard.BOTTOM_MARGIN);
                setMargin(c, Math.round(orig));
                orig = c.getTranslationY();
                marginMode = false;
                RAISED.put(c, orig);
                RAISED_MARGIN_MODE.put(c, false);
                curShift = 0f;
                detail.append(" margin无效换位移");
            }
            float wantShift = curShift + (bottom - targetBottom);
            if (Math.abs(wantShift - curShift) > 1f) {
                RAISED.put(c, orig);
                RAISED_MARGIN_MODE.put(c, marginMode);
                if (marginMode) {
                    // 0.2.99：抬高写入登记到本家守卫（setter/requestLayout 分发点），
                    // 宿主逐帧动画改写 translationY / margin 时当场改回目标值，
                    // 不再靠每帧重扫重写（抖音的 tick 抬升这条路留着，守卫是主路）。
                    DouyinLayoutGuard.ownBottomMargin(c, Math.round(orig),
                            Math.round(orig + wantShift));
                    setMargin(c, Math.round(orig + wantShift));
                } else {
                    DouyinLayoutGuard.ownTranslationY(c, orig, orig - wantShift);
                    c.setTranslationY(orig - wantShift);
                }
            }
            raised++;
            detail.append(' ').append(describe(c))
                    .append(marginMode ? "[margin]" : "[位移]")
                    .append("底").append(bottom).append("->").append(targetBottom);
        }
        lastRaiseDiag = "目标底边=" + targetBottom + " Dock顶=" + dockTopPx
                + " 抬高=" + raised + " 候选=" + candidates.size()
                + " 遍历=" + visited + " 截断=" + depthCapped
                + " 近失(底已避让=" + nearBottom + " 顶太高=" + nearTop
                + " 评论保护=" + nearComment + " 无文案=" + nearNoText + ")"
                + (nearDesc.isEmpty() ? "" : " 近失例=" + nearDesc)
                + detail;
        return lastRaiseDiag;
    }

    private static boolean containsEditText(View v, int depth) {
        if (depth > 8) return false;
        if (v instanceof EditText) return true;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                if (containsEditText(g.getChildAt(i), depth + 1)) return true;
            }
        }
        return false;
    }

    /**
     * 内容保护：带评论标题的容器、别人主页「刚刚看过」浮动控件
     * 永不进抬高候选、不许被位移（用户 2026-12-21 14:11）。
     */
    private static boolean containsCommentText(View v, int depth) {
        if (depth > 8) return false;
        CharSequence cd = v.getContentDescription();
        if (cd != null && cd.toString().contains("刚刚看过")) return true;
        // 评论面板输入框（发条评论占位）永不抬：面板判定万一漏扫，
        // 输入框也停原生位，不被抬到评论上面（截图 18:44）。
        // 视频入口「说点什么」不在此列，控件照常抬。
        if (v instanceof EditText) {
            CharSequence hint = ((EditText) v).getHint();
            if (hint != null && (hint.toString().contains("发条评论")
                    || hint.toString().contains("和大家一起讨论"))) {
                return true;
            }
        }
        if (v instanceof TextView) {
            CharSequence t = ((TextView) v).getText();
            if (t != null) {
                String text = t.toString();
                if (text.contains("全部评论") || text.contains("热门评论")
                        || text.contains("最新评论")
                        || text.endsWith("条评论")
                        || text.trim().matches(
                                "评论\\s*[0-9][0-9.,]*[万亿kK+]?")
                        || text.contains("发条评论")
                        || text.contains("和大家一起讨论")
                        || "回复".equals(text)
                        || text.contains("刚刚看过")) return true;
            }
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                if (containsCommentText(g.getChildAt(i), depth + 1)) return true;
            }
        }
        return false;
    }

    private static boolean containsText(View v, int depth) {
        if (depth > 8) return false;
        if (v instanceof TextView
                && !TextUtils.isEmpty(((TextView) v).getText())) return true;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                if (containsText(g.getChildAt(i), depth + 1)) return true;
            }
        }
        return false;
    }

    private static boolean isDescendantOf(View v, View ancestor) {
        if (v == null || ancestor == null) return false;
        View cur = v;
        // 深度放开到 40 后祖先链也可能超过旧 24 跳：跳数不够会
        // 把嵌套候选当外层重复抬、或把底栏子层当底带清。
        for (int i = 0; i < 48 && cur != null; i++) {
            if (cur == ancestor) return true;
            cur = cur.getParent() instanceof View
                    ? (View) cur.getParent() : null;
        }
        return false;
    }

    private static float marginOf(View v) {
        ViewGroup.LayoutParams lp = v.getLayoutParams();
        if (lp instanceof ViewGroup.MarginLayoutParams) {
            return ((ViewGroup.MarginLayoutParams) lp).bottomMargin;
        }
        return v.getTranslationY();
    }

    private static void setMargin(View v, int margin) {
        ViewGroup.LayoutParams lp = v.getLayoutParams();
        if (lp instanceof ViewGroup.MarginLayoutParams) {
            ((ViewGroup.MarginLayoutParams) lp).bottomMargin = margin;
            v.setLayoutParams(lp);
            v.requestLayout();
        } else {
            v.setTranslationY(margin);
        }
    }

    private static void restoreOne(View v) {
        Float orig = RAISED.remove(v);
        Boolean marginMode = RAISED_MARGIN_MODE.remove(v);
        // 0.2.99：先撤守卫再写原值，否则守卫会把还原值当宿主改写改回去。
        DouyinLayoutGuard.release(v,
                DouyinLayoutGuard.BOTTOM_MARGIN | DouyinLayoutGuard.TRANSLATION_Y);
        if (orig != null) {
            try {
                if (Boolean.FALSE.equals(marginMode)) {
                    v.setTranslationY(orig);
                } else {
                    setMargin(v, Math.round(orig));
                }
            } catch (Throwable ignored) {
            }
        }
    }

    public static void restoreControls() {
        for (View v : new ArrayList<>(RAISED.keySet())) restoreOne(v);
    }

    // ------------------------------------------------------------ 工具

    private static String entryName(View v) {
        try {
            if (v.getId() == View.NO_ID) return null;
            return v.getResources().getResourceEntryName(v.getId());
        } catch (Throwable t) {
            return null;
        }
    }

    public static String describe(View v) {
        if (v == null) return "无";
        int[] loc = new int[2];
        v.getLocationInWindow(loc);
        return v.getClass().getSimpleName() + " " + v.getWidth() + "x"
                + v.getHeight() + "@" + loc[0] + "," + loc[1];
    }

    public static void logDiag(String line) {
        Glass.log("抖音:" + line);
    }

    public static Rect rectOf(View v) {
        int[] loc = new int[2];
        v.getLocationInWindow(loc);
        return new Rect(loc[0], loc[1],
                loc[0] + v.getWidth(), loc[1] + v.getHeight());
    }
}
