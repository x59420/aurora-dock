package com.hoverbar.app.apps.douyin;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import com.hoverbar.app.Glass;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * 抖音右侧控件竖玻璃条（用户决定，iPhone Duo 式）。
 *
 * 认法（几何+语义，不认 id，混淆版本也稳）：右侧一列带数字计数的控件
 * （点赞/评论/收藏/分享，计数是纯数字/万）就是操作栏；头像和唱片没有计数，
 * 天然排除。找到每颗控件的容器后抓位图（图标+计数），玻璃胶囊罩住整列，
 * 控件本体不动、触摸穿透回原生，所以点击/长按/动画触发都还是原生的。
 *
 * 只在认到 3~5 颗纵向对齐的控件时才成立；消息/我/商城等页面右侧没有
 * 这种数字列，自动不画。诊断日志「Dock:抖音竖玻璃条=N」签名变化才打。
 */
public final class DouyinSideRail {

    private static String lastSig = "";
    private static String lastDiagSig = "";

    // 跟原生控件走（用户 2026-12-17：竖条没固定在画面上、不跟原生控件走）：
    // 旧版位置锁存把玻璃钉死，翻页时原生控件随页面走、玻璃留在原地，
    // 两列控件上下错开就是重影（截图 8302）。现在每扫按原生墨迹现算
    // 矩形，玻璃贴着控件列走。逐帧快跟扫描靠控件缓存：认到的控件
    // View 缓存下来，每扫只读位置/文字，不再全树 BFS；缓存失效
    // （脱离窗口/移出右列/文字变样）才全扫重认。位图按文字+选中态
    // 缓存，没变不重抓、不重算墨迹。
    private static List<View> cachedItems;
    private static List<TextView> cachedCounts;
    private static List<String> cachedSources;
    private static long lastFullScanAt;
    private static Bitmap[] cachedBitmaps;
    private static Rect[] cachedInkOffsets;
    private static String[] cachedBitmapKeys;
    private static long lastSeenAt;
    private static DouyinSideRailData lastGood;
    private static long lastGoodAt;

    private DouyinSideRail() {
    }

    /** 页面切换/点击后强制重认：清保持与全扫节流，下一帧就判新页面。 */
    public static void requestRescan() {
        lastGood = null;
        lastFullScanAt = 0L;
    }

    /** 非视频页撤竖条时清保持，返回视频页重新认，不顶旧位置。 */
    public static void invalidateLastGood() {
        lastGood = null;
    }

    public static DouyinSideRailData scan(Activity act) {
        DouyinSideRailData rail = scanInner(act);
        if (rail == null) {
            // 防闪烁只保持 240ms（约两扫），且缓存控件还活着在右列
            // 才保持；旧版 800ms 无条件保持就是切页后竖条迟迟不撤、
            // 位置还顶着上一页（用户 15:15 显隐不及时）。
            if (lastGood != null
                    && SystemClock.uptimeMillis() - lastGoodAt < 240L
                    && cachedStillInRail(act)) {
                return lastGood;
            }
            // 离开视频页超过 2.5 秒再回来，控件缓存作废重新认。
            if (cachedItems != null
                    && SystemClock.uptimeMillis() - lastSeenAt > 2500L) {
                cachedItems = null;
                cachedCounts = null;
                cachedSources = null;
                cachedBitmaps = null;
                cachedInkOffsets = null;
                cachedBitmapKeys = null;
            }
            return null;
        }
        lastSeenAt = SystemClock.uptimeMillis();
        lastGood = rail;
        lastGoodAt = lastSeenAt;
        return rail;
    }

    private static DouyinSideRailData scanInner(Activity act) {
        try {
            if (act == null || act.getWindow() == null) return null;
            View decor = act.getWindow().getDecorView();
            int w = decor.getWidth();
            int h = decor.getHeight();
            if (w <= 0 || h <= 0) return null;
            float d = act.getResources().getDisplayMetrics().density;
            int[] loc = new int[2];

            // 快跟：缓存控件还活着就直接用，只读当前位置/文字。
            // 一颗失效只丢一颗（旧版整组作废全扫，预算被屏外页吃掉
            // 就整条不出，识别不强）；剩 >=3 颗照常出。
            if (cachedItems != null && cachedCounts != null
                    && cachedItems.size() == cachedCounts.size()
                    && cachedItems.size() >= 3) {
                List<View> items = new ArrayList<>();
                List<String> texts = new ArrayList<>();
                List<String> sources = new ArrayList<>();
                for (int i = 0; i < cachedItems.size(); i++) {
                    View item = cachedItems.get(i);
                    TextView tv = cachedCounts.get(i);
                    String source = cachedSources != null
                            && i < cachedSources.size()
                            ? cachedSources.get(i) : "缓存";
                    if (!item.isAttachedToWindow() || !item.isShown()
                            || item.getAlpha() < 0.1f
                            || item.getWidth() <= 0 || item.getHeight() <= 0) {
                        continue;
                    }
                    CharSequence cs = tv == null ? null : tv.getText();
                    String text = cs == null ? "" : cs.toString().trim();
                    // 计数变样（如分享计数变「分享」文案）不整组作废：
                    // 有语义角色就留，没角色才丢这一颗。
                    if (tv != null && !isCountText(text)
                            && roleOf(source).isEmpty()
                            && roleOfItem(item).isEmpty()) {
                        continue;
                    }
                    item.getLocationInWindow(loc);
                    int cx = loc[0] + item.getWidth() / 2;
                    int cy = loc[1] + item.getHeight() / 2;
                    if (cx < w * 0.78f || cy < h * 0.20f || cy > h * 0.95f) {
                        continue;
                    }
                    items.add(item);
                    texts.add(text);
                    sources.add(source.startsWith("缓存")
                            ? source : "缓存:" + source);
                }
                if (items.size() >= 3) {
                    DouyinSideRailData rail = buildRail(items, texts, sources, w, h, d);
                    if (rail != null) return rail;
                }
                // 缓存凑不齐才全扫；全扫节流防认不到时每帧烧预算，
                // 点击/切页 requestRescan 会清节流立刻重认。
                if (SystemClock.uptimeMillis() - lastFullScanAt < 90L) {
                    return null;
                }
            } else if (SystemClock.uptimeMillis() - lastFullScanAt < 90L
                    && lastFullScanAt != 0L) {
                return null;
            }
            lastFullScanAt = SystemClock.uptimeMillis();

            // 1) 找右侧数字计数 TextView + 语义提示控件（评论计数常
            // 漏扫，contentDescription 带评论/点赞/收藏/分享的也认）。
            List<TextView> counts = new ArrayList<>();
            List<View> geoCands = new ArrayList<>();
            int rightTexts = 0;
            StringBuilder rightSamples = new StringBuilder();
            List<View> semantic = new ArrayList<>();
            List<String> semanticRoles = new ArrayList<>();
            ArrayDeque<View> queue = new ArrayDeque<>();
            queue.add(decor);
            int budget = 4500;
            while (!queue.isEmpty() && budget-- > 0) {
                View v = queue.poll();
                if (v.getVisibility() != View.VISIBLE || v.getAlpha() < 0.1f) continue;
                // 屏外整宽子树整枝剪掉：tab pager 里首页/朋友/消息几页
                // 同时活着，屏外页的计数列吃掉 3000 预算，朋友页的真
                // 控件列还没扫到预算就没了，竖条不出（用户实证）。
                if (v != decor && v instanceof ViewGroup
                        && v.getWidth() >= w * 0.5f) {
                    v.getLocationInWindow(loc);
                    if (loc[0] + v.getWidth() <= 0 || loc[0] >= w) continue;
                }
                if (v instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) v;
                    for (int i = 0; i < g.getChildCount(); i++) queue.add(g.getChildAt(i));
                }
                CharSequence cd = v.getContentDescription();
                String role = cd == null ? "" : roleOf(cd.toString());
                if (role.isEmpty() && v instanceof TextView) {
                    CharSequence lt = ((TextView) v).getText();
                    String label = lt == null ? "" : lt.toString().trim();
                    // 分享等无计数时常只有文案标签，短文案命中角色也认。
                    if (label.length() <= 6) role = roleOf(label);
                }
                if (!role.isEmpty() && v.getWidth() > 0) {
                    v.getLocationInWindow(loc);
                    int scx = loc[0] + v.getWidth() / 2;
                    int scy = loc[1] + v.getHeight() / 2;
                    if (scx >= w * 0.78f && scy >= h * 0.20f
                            && scy <= h * 0.95f) {
                        semantic.add(v);
                        semanticRoles.add(role);
                    }
                }
                // 几何列候选：计数/语义都认不到时（日志 counts
                // 恒0/1、预算余4200不是预算问题，是计数不在
                // TextView 里或形态对不上），右列可点/带图标的
                // 控件格本身成列也可认，抓图墨迹复核把关。
                if (v.getWidth() >= 28f * d && v.getWidth() <= 130f * d
                        && v.getHeight() >= 36f * d
                        && v.getHeight() <= 160f * d
                        && (v.isClickable() || hasImage(v))) {
                    v.getLocationInWindow(loc);
                    int gcx = loc[0] + v.getWidth() / 2;
                    int gcy = loc[1] + v.getHeight() / 2;
                    if (gcx >= w * 0.78f && gcy >= h * 0.20f
                            && gcy <= h * 0.92f) geoCands.add(v);
                }
                if (!(v instanceof TextView) || v.getWidth() <= 0) continue;
                CharSequence cs = ((TextView) v).getText();
                if (cs == null) continue;
                String text = cs.toString().trim();
                v.getLocationInWindow(loc);
                if (loc[0] + v.getWidth() / 2 >= w * 0.78f
                        && !text.isEmpty()) {
                    rightTexts++;
                    if (rightSamples.length() < 160) {
                        rightSamples.append(' ').append(text)
                                .append('@').append(loc[0])
                                .append(',').append(loc[1]);
                    }
                }
                if (!isCountText(text)) continue;
                int cx = loc[0] + v.getWidth() / 2;
                int cy = loc[1] + v.getHeight() / 2;
                // 右侧一列：中心在屏宽 80% 以右；纵向避开顶部频道栏与底栏。
                if (cx < w * 0.78f || cy < h * 0.24f || cy > h * 0.92f) continue;
                counts.add((TextView) v);
            }
            if (counts.size() < 4 && semantic.size() < 4) {
                DouyinSideRailData geo = buildGeoRail(geoCands, w, h, d);
                if (geo != null) return geo;
                String diag = "counts=" + counts.size()
                        + " semantic=" + semantic.size()
                        + " 几何候选=" + geoCands.size()
                        + " 右列文字=" + rightTexts + rightSamples
                        + " 预算余=" + budget;
                if (!diag.equals(lastDiagSig)) {
                    lastDiagSig = diag;
                    Glass.logPublic("Dock:抖音竖玻璃条未认到 " + diag);
                }
                return null;
            }

            // 2) 每颗计数往上爬到控件容器（图标+计数那一格），不爬进整列容器。
            List<View> items = new ArrayList<>();
            List<TextView> itemCounts = new ArrayList<>();
            List<String> texts = new ArrayList<>();
            List<String> sources = new ArrayList<>();
            for (TextView tv : counts) {
                View item = climbToItem(tv, w, d);
                if (item == null || items.contains(item)) continue;
                items.add(item);
                itemCounts.add(tv);
                texts.add(tv.getText().toString().trim());
                String role = roleOfItem(item);
                sources.add("计数" + (role.isEmpty() ? "" : ":" + role));
            }
            for (int si = 0; si < semantic.size(); si++) {
                View sv = semantic.get(si);
                View item = sv;
                // 语义节点可能是图标本身，爬一层到控件格。
                if (item.getParent() instanceof View) {
                    View parent = (View) item.getParent();
                    if (parent.getWidth() <= 130f * d
                            && parent.getHeight() <= 160f * d
                            && parent.getWidth() >= 28f * d) item = parent;
                }
                if (items.contains(item)) continue;
                boolean overlap = false;
                int[] il = new int[2];
                item.getLocationInWindow(il);
                for (View exist : items) {
                    int[] el = new int[2];
                    exist.getLocationInWindow(el);
                    if (Math.abs((il[1] + item.getHeight() / 2)
                            - (el[1] + exist.getHeight() / 2)) < 36f * d) {
                        overlap = true;
                        break;
                    }
                }
                if (overlap) continue;
                items.add(item);
                itemCounts.add(null);
                texts.add("");
                sources.add("语义cd:" + semanticRoles.get(si));
            }
            if (items.size() < 3) {
                String diag = "竖条缺颗不罩玻璃 counts=" + counts.size()
                        + " semantic=" + semantic.size()
                        + " items=" + items.size();
                if (!diag.equals(lastDiagSig)) {
                    lastDiagSig = diag;
                    Glass.logPublic("Dock:抖音" + diag);
                }
                return null;
            }

            // 3) 纵向对齐成列才算：从每颗起链选最优列（旧版贪心
            // 第一颗是杂计数就把真列全跳过、超 6 颗整条放弃，
            // 识别不强）。链评分：颗数优先、角色齐次之、间距匀。
            List<Rect> rects = new ArrayList<>();
            for (View item : items) {
                item.getLocationInWindow(loc);
                rects.add(new Rect(loc[0], loc[1],
                        loc[0] + item.getWidth(), loc[1] + item.getHeight()));
            }
            List<Integer> order = new ArrayList<>();
            for (int i = 0; i < items.size(); i++) order.add(i);
            Collections.sort(order, new Comparator<Integer>() {
                @Override public int compare(Integer a, Integer b) {
                    return rects.get(a).top - rects.get(b).top;
                }
            });
            List<Integer> bestChain = null;
            int bestScore = -1;
            for (int startAt = 0; startAt < order.size(); startAt++) {
                List<Integer> chain = new ArrayList<>();
                for (int oi = startAt; oi < order.size(); oi++) {
                    int idx = order.get(oi);
                    Rect r = rects.get(idx);
                    if (!chain.isEmpty()) {
                        Rect prev = rects.get(chain.get(chain.size() - 1));
                        if (r.top < prev.bottom - 4) continue;
                        if (Math.abs(r.centerX() - prev.centerX()) > 36f * d) continue;
                        if (r.top - prev.bottom > 190f * d) continue;
                    }
                    chain.add(idx);
                }
                if (chain.size() < 3) continue;
                // 超 5 颗取角色最齐的连续 5 颗窗口，不整条放弃。
                for (int win = 0; win + 3 <= chain.size(); win++) {
                    int len = Math.min(5, chain.size() - win);
                    if (len < 3) break;
                    java.util.Set<String> roles = new java.util.HashSet<>();
                    for (int k = win; k < win + len; k++) {
                        String role = roleOf(sources.get(chain.get(k)));
                        if (!role.isEmpty()) roles.add(role);
                    }
                    int score = len * 10 + roles.size() * 6;
                    if (score > bestScore) {
                        bestScore = score;
                        bestChain = new ArrayList<>(
                                chain.subList(win, win + len));
                    }
                    if (len == chain.size()) break;
                }
            }
            List<View> sortedItems = new ArrayList<>();
            List<TextView> sortedCounts = new ArrayList<>();
            List<Rect> sortedRects = new ArrayList<>();
            List<String> sortedTexts = new ArrayList<>();
            List<String> sortedSources = new ArrayList<>();
            if (bestChain != null) {
                for (int i : bestChain) {
                    sortedItems.add(items.get(i));
                    sortedCounts.add(itemCounts.get(i));
                    sortedRects.add(rects.get(i));
                    sortedTexts.add(texts.get(i));
                    sortedSources.add(sources.get(i));
                }
            }
            if (sortedItems.size() < 3) return null;

            // 缺颗补认（截图 8302/8303：竖条只有赞/收藏/分享，评论不见）：
            // 评论计数常被扫描漏掉（文字形态/容器尺寸对不上判据），列里
            // 留一个大空档。空档里按几何补认一颗：右列对齐、可点或带
            // 图标的容器，抓位图照常进玻璃，计数文字有没有都不强求。
            if (sortedItems.size() == 3) {
                for (int i = 1; i < sortedRects.size(); i++) {
                    Rect prev = sortedRects.get(i - 1);
                    Rect next = sortedRects.get(i);
                    if (next.top - prev.bottom < 64f * d) continue;
                    View missing = findMissingItem(decor, prev, next, w, d);
                    if (missing != null && !sortedItems.contains(missing)) {
                        sortedItems.add(i, missing);
                        sortedCounts.add(i, null);
                        sortedTexts.add(i, "");
                        sortedSources.add(i, "补认空档"
                                + (roleOfItem(missing).isEmpty() ? ""
                                        : ":" + roleOfItem(missing)));
                        int[] ml = new int[2];
                        missing.getLocationInWindow(ml);
                        sortedRects.add(i, new Rect(ml[0], ml[1],
                                ml[0] + missing.getWidth(),
                                ml[1] + missing.getHeight()));
                        Glass.logPublic("Dock:抖音竖玻璃条补认缺颗 rect="
                                + sortedRects.get(i));
                    }
                    break;
                }
            }
            if (sortedItems.size() < 3) {
                String diag = "竖条缺颗不罩玻璃 counts=" + counts.size()
                        + " items=" + items.size()
                        + " sorted=" + sortedItems.size() + " texts=" + sortedTexts;
                if (!diag.equals(lastDiagSig)) {
                    lastDiagSig = diag;
                    Glass.logPublic("Dock:抖音" + diag);
                }
                return null;
            }
            cachedItems = sortedItems;
            cachedCounts = sortedCounts;
            cachedSources = sortedSources;
            cachedBitmaps = null;
            cachedInkOffsets = null;
            cachedBitmapKeys = null;
            return buildRail(sortedItems, sortedTexts, sortedSources, w, h, d);
        } catch (Throwable t) {
            return null;
        }
    }

    /** 几何列兜底：右列控件格去重叠、纵向成列、四颗齐才组。 */
    private static DouyinSideRailData buildGeoRail(List<View> cands,
                                                   int w, int h, float d) {
        if (cands.size() < 4) return null;
        int[] loc = new int[2];
        List<View> uniq = new ArrayList<>();
        for (View v : cands) {
            v.getLocationInWindow(loc);
            int cy = loc[1] + v.getHeight() / 2;
            View clash = null;
            for (View u : uniq) {
                int[] ul = new int[2];
                u.getLocationInWindow(ul);
                if (Math.abs(cy - (ul[1] + u.getHeight() / 2)) < 36f * d) {
                    clash = u;
                    break;
                }
            }
            if (clash == null) {
                uniq.add(v);
            } else if (v.getWidth() * v.getHeight()
                    < clash.getWidth() * clash.getHeight()) {
                uniq.remove(clash);
                uniq.add(v);
            }
        }
        Collections.sort(uniq, (a, b) -> {
            int[] la = new int[2];
            int[] lb = new int[2];
            a.getLocationInWindow(la);
            b.getLocationInWindow(lb);
            return la[1] - lb[1];
        });
        // 取间距匀、四颗以上的最长连续列（头像在最上也算一颗，
        // 抓图墨迹复核；列外杂控件间距不对自动断链）。
        List<View> best = null;
        for (int start = 0; start < uniq.size(); start++) {
            List<View> chain = new ArrayList<>();
            for (int i = start; i < uniq.size(); i++) {
                View v = uniq.get(i);
                if (!chain.isEmpty()) {
                    View prev = chain.get(chain.size() - 1);
                    int[] vl = new int[2];
                    int[] pl = new int[2];
                    v.getLocationInWindow(vl);
                    prev.getLocationInWindow(pl);
                    int gap = vl[1] - (pl[1] + prev.getHeight());
                    if (gap < -4 || gap > 120f * d) continue;
                    if (Math.abs((vl[0] + v.getWidth() / 2)
                            - (pl[0] + prev.getWidth() / 2)) > 36f * d) {
                        continue;
                    }
                }
                chain.add(v);
            }
            if (chain.size() >= 4 && (best == null
                    || chain.size() > best.size())) best = chain;
        }
        if (best == null) return null;
        if (best.size() > 5) best = best.subList(best.size() - 5, best.size());
        List<String> texts = new ArrayList<>();
        List<String> sources = new ArrayList<>();
        for (int i = 0; i < best.size(); i++) {
            texts.add("");
            String role = roleOfItem(best.get(i));
            sources.add("几何列" + (role.isEmpty() ? "" : ":" + role));
        }
        cachedItems = new ArrayList<>(best);
        cachedCounts = new ArrayList<>();
        for (int i = 0; i < best.size(); i++) cachedCounts.add(null);
        cachedSources = sources;
        cachedBitmaps = null;
        cachedInkOffsets = null;
        cachedBitmapKeys = null;
        Glass.logPublic("Dock:抖音竖条几何列认到=" + best.size());
        return buildRail(new ArrayList<>(best), texts, sources, w, h, d);
    }

    /**
     * 按控件当前位置组竖条：玻璃矩形贴原生墨迹现算，翻页时随控件走。
     * 位图按文字+选中/激活态+尺寸缓存，没变不重抓（逐帧快跟不烧主线程）。
     */
    private static DouyinSideRailData buildRail(List<View> sortedItems, List<String> sortedTexts,
                                      List<String> sortedSources,
                                      int w, int h, float d) {
        int n = sortedItems.size();
        // 四项齐认才罩玻璃（赞/评论/收藏/分享），缺颗不罩、
        // 原生完整露出，不罩半截。
        if (n < 4 || n > 6) return null;
        int[] loc = new int[2];
        // 纵向对齐复核（缓存路径控件可能已散开/换页）：一颗对不齐
        // 只丢这一颗、剩 >=3 照常出。旧写法整条 return null 且不打
        // 日志——日志里补认缺颗 24 次、建成 0 次，竖条就是死在这
        // 一步看不见。补认的容器矩形常和邻居重叠，拖死整条。
        List<View> alignedItems = new ArrayList<>();
        List<String> alignedTexts = new ArrayList<>();
        List<String> alignedSources = new ArrayList<>();
        List<Rect> sortedRects = new ArrayList<>();
        int dropped = 0;
        for (int i = 0; i < n; i++) {
            View item = sortedItems.get(i);
            item.getLocationInWindow(loc);
            Rect r = new Rect(loc[0], loc[1],
                    loc[0] + item.getWidth(), loc[1] + item.getHeight());
            if (!sortedRects.isEmpty()) {
                Rect prev = sortedRects.get(sortedRects.size() - 1);
                if (r.top < prev.bottom - 4
                        || Math.abs(r.centerX() - prev.centerX()) > 36f * d
                        || r.top - prev.bottom > 190f * d) {
                    dropped++;
                    continue;
                }
            }
            alignedItems.add(item);
            alignedTexts.add(i < sortedTexts.size() ? sortedTexts.get(i) : "");
            alignedSources.add(i < sortedSources.size()
                    ? sortedSources.get(i) : "未知");
            sortedRects.add(r);
        }
        if (alignedItems.size() < 4) {
            String diag = "竖条对齐后不足四颗 认到=" + n
                    + " 丢弃=" + dropped + " 矩形=" + sortedRects;
            if (!diag.equals(lastDiagSig)) {
                lastDiagSig = diag;
                Glass.logPublic("Dock:抖音" + diag);
            }
            return null;
        }
        sortedItems = alignedItems;
        sortedTexts = alignedTexts;
        sortedSources = alignedSources;
        n = sortedItems.size();
        if (cachedBitmaps == null || cachedBitmaps.length != n) {
            cachedBitmaps = new Bitmap[n];
            cachedInkOffsets = new Rect[n];
            cachedBitmapKeys = new String[n];
        }
        List<Bitmap> keptBitmaps = new ArrayList<>();
        List<Rect> keptRects = new ArrayList<>();
        List<String> keptTexts = new ArrayList<>();
        List<String> keptSources = new ArrayList<>();
        Rect ink = null;
        for (int i = 0; i < n; i++) {
            View item = sortedItems.get(i);
            String key = sortedTexts.get(i)
                    + (item.isSelected() ? "S" : "-")
                    + (item.isActivated() ? "A" : "-")
                    + item.getWidth() + "x" + item.getHeight();
            if (cachedBitmaps[i] == null || cachedBitmaps[i].isRecycled()
                    || !key.equals(cachedBitmapKeys[i])) {
                cachedBitmaps[i] = capture(item);
                if (cachedBitmaps[i] == null) continue;
                cachedInkOffsets[i] = alphaBounds(cachedBitmaps[i]);
                if (cachedInkOffsets[i] == null
                        || cachedInkOffsets[i].width() < 4
                        || cachedInkOffsets[i].height() < 4) {
                    Glass.logPublic("Dock:抖音竖条第" + i
                            + "颗抓图墨迹为空，该颗不罩其余照罩 text="
                            + sortedTexts.get(i));
                    cachedBitmaps[i] = null;
                    continue;
                }
                cachedBitmapKeys[i] = key;
            }
            if (cachedBitmaps[i] == null) continue;
            Rect b = cachedInkOffsets[i];
            if (b == null) continue;
            keptBitmaps.add(cachedBitmaps[i]);
            keptRects.add(sortedRects.get(i));
            keptTexts.add(sortedTexts.get(i));
            keptSources.add(i < sortedSources.size()
                    ? sortedSources.get(i) : "未知");
            Rect placed = new Rect(b);
            placed.offset(sortedRects.get(i).left, sortedRects.get(i).top);
            if (ink == null) ink = placed;
            else ink.union(placed);
        }
        if (keptBitmaps.size() < 4) {
            // 四颗齐且抓图全非空才罩，缺一颗原生完整露出。
            String diag = "竖条抓图后不足四颗 认到=" + n
                    + " 抓到=" + keptBitmaps.size() + " 计数=" + sortedTexts;
            if (!diag.equals(lastDiagSig)) {
                lastDiagSig = diag;
                Glass.logPublic("Dock:抖音" + diag);
            }
            return null;
        }
        if (ink == null) {
            ink = new Rect(keptRects.get(0));
            for (Rect r : keptRects) ink.union(r);
        }
        // 玻璃矩形：以墨迹中心为中心，上下边距=左右边距（等距）。
        // 四边距离稍远一点（用户 2026-12-17，截图 8303）：宽 44->50dp、
        // 最小边距 4->7dp，上下随 pad 同量加长。
        int minPad = (int) (7f * d);
        int railW = Math.max((int) (50f * d), ink.width() + minPad * 2);
        int pad = (railW - ink.width()) / 2;
        int railRight = Math.min(w - (int) (4f * d), ink.centerX() + railW / 2);
        Rect rail = new Rect(railRight - railW,
                Math.max(0, ink.top - pad),
                railRight,
                Math.min(h, ink.bottom + pad));
        // 锚定原生坐标：玻璃矩形贴墨迹算，控件矩形不平移（平移即偏移、
        // 与原生触摸位错开，用户 2026-12-21 竖条位置偏移）。
        StringBuilder sb = new StringBuilder();
        sb.append(rail).append('|');
        for (int i = 0; i < keptRects.size(); i++) {
            sb.append(keptRects.get(i)).append(':').append(keptTexts.get(i))
                    .append(';');
        }
        // 1 秒一桶：点赞后红心/计数变化最多晚 1 秒同步进玻璃。
        sb.append(SystemClock.uptimeMillis() / 1000L);
        String sig = sb.toString();
        String logSig = sig.substring(0, sig.lastIndexOf('|') + 1) + n;
        if (!logSig.equals(lastSig)) {
            lastSig = logSig;
            Glass.logPublic("Dock:抖音竖玻璃条=" + keptBitmaps.size()
                    + "/" + n + " rect=" + rail + " 边距=" + Math.round(pad / d)
                    + "dp 计数=" + keptTexts + " 来源=" + keptSources
                    + " 坐标=" + keptRects);
        }
        return new DouyinSideRailData(rail,
                keptRects.toArray(new Rect[0]),
                keptBitmaps.toArray(new Bitmap[0]), sig,
                "来源=" + keptSources + " 计数=" + keptTexts);
    }

    /** 空档里补认缺的那颗控件（评论）：右列对齐、可点或带图标。 */
    private static View findMissingItem(View decor, Rect prev, Rect next,
                                        int screenW, float d) {
        View best = null;
        int bestScore = -1;
        ArrayDeque<View> queue = new ArrayDeque<>();
        queue.add(decor);
        int budget = 3000;
        int[] loc = new int[2];
        int colCx = (prev.centerX() + next.centerX()) / 2;
        while (!queue.isEmpty() && budget-- > 0) {
            View v = queue.poll();
            if (v.getVisibility() != View.VISIBLE || v.getAlpha() < 0.1f) continue;
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) queue.add(g.getChildAt(i));
            }
            if (v.getWidth() < 28f * d || v.getWidth() > 130f * d) continue;
            if (v.getHeight() < 36f * d || v.getHeight() > 160f * d) continue;
            v.getLocationInWindow(loc);
            int cx = loc[0] + v.getWidth() / 2;
            int cy = loc[1] + v.getHeight() / 2;
            if (Math.abs(cx - colCx) > 36f * d) continue;
            if (cy <= prev.bottom || cy >= next.top) continue;
            // 矩形本身不许和上下邻居重叠：只看中心时补认到的是
            // 一颗大容器（日志 rect 高 228px），组装对齐复核整条
            // 被拖死、竖条永远不出。
            if (loc[1] < prev.bottom - 4
                    || loc[1] + v.getHeight() > next.top + 4) continue;
            int score = 0;
            if (!roleOfItem(v).isEmpty()) score += 3;
            if (v.isClickable()) score += 2;
            if (hasImage(v)) score += 2;
            if (v instanceof ViewGroup) score += 1;
            if (score < 3) continue;
            // 同分取更小的一颗（控件格本身，不是整列容器）。
            if (score > bestScore || (score == bestScore && best != null
                    && v.getWidth() * v.getHeight()
                            < best.getWidth() * best.getHeight())) {
                best = v;
                bestScore = score;
            }
        }
        return best;
    }

    private static boolean hasImage(View v) {
        if (v instanceof android.widget.ImageView) return true;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                if (hasImage(g.getChildAt(i))) return true;
            }
        }
        return false;
    }

    /** 角色语义：点赞/评论/收藏/分享（含英文与 cd 里的计数后缀）。 */
    private static String roleOf(String text) {
        if (text == null) return "";
        String t = text.toLowerCase(java.util.Locale.ROOT);
        if (t.contains("点赞") || t.contains("like")) return "点赞";
        if (t.contains("评论") || t.contains("comment")) return "评论";
        if (t.contains("收藏") || t.contains("favorite")
                || t.contains("favourite") || t.contains("collect")) return "收藏";
        if (t.contains("分享") || t.contains("share")) return "分享";
        return "";
    }

    /** 控件格内找角色：自身/子孙的 contentDescription 与短文案。 */
    private static String roleOfItem(View item) {
        if (item == null) return "";
        ArrayDeque<View> queue = new ArrayDeque<>();
        queue.add(item);
        int budget = 40;
        while (!queue.isEmpty() && budget-- > 0) {
            View v = queue.poll();
            CharSequence cd = v.getContentDescription();
            String role = cd == null ? "" : roleOf(cd.toString());
            if (!role.isEmpty()) return role;
            if (v instanceof TextView) {
                CharSequence cs = ((TextView) v).getText();
                String label = cs == null ? "" : cs.toString().trim();
                if (label.length() <= 6) {
                    role = roleOf(label);
                    if (!role.isEmpty()) return role;
                }
            }
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) {
                    queue.add(g.getChildAt(i));
                }
            }
        }
        return "";
    }

    /** 保持上次好竖条前复核：缓存控件还活着且仍在右列。 */
    private static boolean cachedStillInRail(Activity act) {
        try {
            if (act == null || act.getWindow() == null
                    || cachedItems == null || cachedItems.size() < 3) {
                return false;
            }
            View decor = act.getWindow().getDecorView();
            int w = decor.getWidth();
            int h = decor.getHeight();
            if (w <= 0 || h <= 0) return false;
            int alive = 0;
            int[] loc = new int[2];
            for (View item : cachedItems) {
                if (!item.isAttachedToWindow() || !item.isShown()
                        || item.getAlpha() < 0.1f) continue;
                item.getLocationInWindow(loc);
                int cx = loc[0] + item.getWidth() / 2;
                int cy = loc[1] + item.getHeight() / 2;
                if (cx >= w * 0.78f && cy >= h * 0.20f && cy <= h * 0.95f) {
                    alive++;
                }
            }
            return alive >= 3;
        } catch (Throwable t) {
            return false;
        }
    }

    /** 计数文字：纯数字/小数/万/亿（如 4919、37、1.2万、1.2亿、99+）。 */
    private static boolean isCountText(String text) {
        if (text.isEmpty() || text.length() > 8) return false;
        boolean digit = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c >= '0' && c <= '9') digit = true;
            else if (c != '.' && c != ',' && c != '+' && c != '万' && c != '亿'
                    && c != 'w' && c != 'W' && c != 'k' && c != 'K') {
                return false;
            }
        }
        return digit;
    }

    /** 从计数文字爬到控件容器：宽 ≤110dp、高 ≤130dp、仍在右侧的那一格。 */
    private static View climbToItem(TextView tv, int screenW, float d) {
        View best = tv;
        View cur = tv;
        int[] loc = new int[2];
        for (int hop = 0; hop < 8; hop++) {
            if (!(cur.getParent() instanceof View)) break;
            View parent = (View) cur.getParent();
            if (parent.getWidth() <= 0 || parent.getHeight() <= 0) break;
            if (parent.getWidth() > 130f * d || parent.getHeight() > 160f * d) break;
            parent.getLocationInWindow(loc);
            int cx = loc[0] + parent.getWidth() / 2;
            if (cx < screenW * 0.78f) break;
            best = parent;
            cur = parent;
            if (parent.isClickable()) break;
        }
        // 只爬到文字本身（没找到图标容器）不算一颗控件。
        if (best == tv) return null;
        if (best.getWidth() < 28f * d || best.getHeight() < 36f * d) return null;
        return best;
    }

    /** 位图实际墨迹范围（alpha 超过阈值的像素），全透明返回 null。 */
    private static Rect alphaBounds(Bitmap bmp) {
        int w = bmp.getWidth();
        int h = bmp.getHeight();
        if (w <= 0 || h <= 0) return null;
        int[] pixels = new int[w * h];
        bmp.getPixels(pixels, 0, w, 0, 0, w, h);
        int left = w;
        int top = h;
        int right = -1;
        int bottom = -1;
        for (int y = 0; y < h; y++) {
            int row = y * w;
            for (int x = 0; x < w; x++) {
                if ((pixels[row + x] >>> 24) <= 32) continue;
                if (x < left) left = x;
                if (x > right) right = x;
                if (y < top) top = y;
                if (y > bottom) bottom = y;
            }
        }
        if (right < 0) return null;
        return new Rect(left, top, right + 1, bottom + 1);
    }

    private static Bitmap capture(View v) {
        try {
            int w = v.getWidth();
            int h = v.getHeight();
            if (w <= 0 || h <= 0) return null;
            Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(bmp);
            v.draw(canvas);
            return bmp;
        } catch (Throwable t) {
            return null;
        }
    }
}
