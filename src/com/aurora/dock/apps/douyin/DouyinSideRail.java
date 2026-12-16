package com.aurora.dock.apps.douyin;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import com.aurora.dock.Glass;
import com.aurora.dock.SideRail;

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

    // 位置锁存（用户定：竖条固定在那里，不漂移）：每次扫描都按墨迹重算矩形，
    // 计数变宽、点赞动画、翻页时控件位移都会让玻璃跟着漂。首次认到就钉死
    // 玻璃矩形，之后图标位图整体平移到锁存位置里；只有页面类型真变了
    // （控件列远移/颗数变/宽度明显变，且持续 600ms 不是翻页动画）才重锁。
    // 翻页后原生控件回到同一布局，触摸对齐自动恢复。
    private static Rect latchedRail;
    private static int latchedCount;
    private static int latchedScreenW;
    private static int latchedScreenH;
    private static int latchedActHash;
    private static long lastSeenAt;
    private static String candKey = "";
    private static long candSince;

    private DouyinSideRail() {
    }

    public static SideRail scan(Activity act) {
        SideRail rail = scanInner(act);
        if (rail == null) {
            // 离开视频页超过 2.5 秒再回来，重新认位置（不沿用旧页的钉位）。
            if (latchedRail != null
                    && SystemClock.uptimeMillis() - lastSeenAt > 2500L) {
                latchedRail = null;
                candKey = "";
            }
            return null;
        }
        lastSeenAt = SystemClock.uptimeMillis();
        return rail;
    }

    private static SideRail scanInner(Activity act) {
        try {
            if (act == null || act.getWindow() == null) return null;
            View decor = act.getWindow().getDecorView();
            int w = decor.getWidth();
            int h = decor.getHeight();
            if (w <= 0 || h <= 0) return null;
            float d = act.getResources().getDisplayMetrics().density;

            // 1) 找右侧数字计数 TextView（操作栏每颗控件下面都有计数）。
            List<TextView> counts = new ArrayList<>();
            ArrayDeque<View> queue = new ArrayDeque<>();
            queue.add(decor);
            int budget = 6000;
            int[] loc = new int[2];
            while (!queue.isEmpty() && budget-- > 0) {
                View v = queue.poll();
                if (v.getVisibility() != View.VISIBLE || v.getAlpha() < 0.1f) continue;
                if (v instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) v;
                    for (int i = 0; i < g.getChildCount(); i++) queue.add(g.getChildAt(i));
                }
                if (!(v instanceof TextView) || v.getWidth() <= 0) continue;
                CharSequence cs = ((TextView) v).getText();
                if (cs == null) continue;
                String text = cs.toString().trim();
                if (!isCountText(text)) continue;
                v.getLocationInWindow(loc);
                int cx = loc[0] + v.getWidth() / 2;
                int cy = loc[1] + v.getHeight() / 2;
                // 右侧一列：中心在屏宽 80% 以右；纵向避开顶部频道栏与底栏。
                if (cx < w * 0.80f || cy < h * 0.28f || cy > h * 0.90f) continue;
                counts.add((TextView) v);
            }
            if (counts.size() < 3) return null;

            // 2) 每颗计数往上爬到控件容器（图标+计数那一格），不爬进整列容器。
            List<View> items = new ArrayList<>();
            List<String> texts = new ArrayList<>();
            for (TextView tv : counts) {
                View item = climbToItem(tv, w, d);
                if (item == null || items.contains(item)) continue;
                items.add(item);
                texts.add(tv.getText().toString().trim());
            }
            if (items.size() < 3) return null;

            // 3) 纵向对齐成列才算：中心 x 互相差 <28dp、相邻间距 <150dp。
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
            List<View> sortedItems = new ArrayList<>();
            List<Rect> sortedRects = new ArrayList<>();
            List<String> sortedTexts = new ArrayList<>();
            for (int i : order) {
                Rect r = rects.get(i);
                if (!sortedRects.isEmpty()) {
                    Rect prev = sortedRects.get(sortedRects.size() - 1);
                    // 同一颗控件的重复计数（图标角标+计数）纵向重叠，只留一个。
                    if (r.top < prev.bottom - 4) continue;
                    if (Math.abs(r.centerX() - prev.centerX()) > 28f * d) continue;
                    if (r.top - prev.bottom > 150f * d) continue;
                }
                sortedItems.add(items.get(i));
                sortedRects.add(r);
                sortedTexts.add(texts.get(i));
            }
            if (sortedItems.size() < 3 || sortedItems.size() > 6) return null;

            // 4) 抓每颗控件位图（图标+计数原色，画进玻璃里保持清晰），
            //    并量实际墨迹范围（图标/计数真正画到的地方，不含容器留白）。
            Bitmap[] bitmaps = new Bitmap[sortedItems.size()];
            Rect ink = null;
            for (int i = 0; i < sortedItems.size(); i++) {
                bitmaps[i] = capture(sortedItems.get(i));
                if (bitmaps[i] == null) return null;
                Rect b = alphaBounds(bitmaps[i]);
                if (b == null) continue;
                b.offset(sortedRects.get(i).left, sortedRects.get(i).top);
                if (ink == null) ink = b;
                else ink.union(b);
            }
            if (ink == null) {
                ink = new Rect(sortedRects.get(0));
                for (Rect r : sortedRects) ink.union(r);
            }

            // 5) 玻璃矩形：宽 44dp（用户定再小一点点），以墨迹中心为中心；
            //    上下边距 = 左右离图标/计数的距离（等距内边距，用户定），
            //    不再按容器上下各加 12dp——容器本身带留白，竖条看着过长。
            //    墨迹比 44dp 还宽（长计数）时按最小 4dp 边距撑宽，不让内容溢出玻璃。
            //    贴右 clamp 后控件矩形整体平移到与玻璃同中心，图标/计数居中，
            //    左右边距仍相等（原生容器中心与玻璃中心常差几 dp）。
            int minPad = (int) (4f * d);
            int railW = Math.max((int) (44f * d), ink.width() + minPad * 2);
            int pad = (railW - ink.width()) / 2;
            int railRight = Math.min(w - (int) (4f * d), ink.centerX() + railW / 2);
            Rect rail = new Rect(railRight - railW,
                    Math.max(0, ink.top - pad),
                    railRight,
                    Math.min(h, ink.bottom + pad));
            int dx = rail.centerX() - ink.centerX();
            if (dx != 0) {
                for (Rect r : sortedRects) r.offset(dx, 0);
            }

            // 6) 位置锁存：玻璃矩形钉死，图标整体平移进锁存矩形，不随每次
            //    扫描的墨迹/计数/动画漂移。重锁条件：换 Activity/屏幕尺寸，
            //    或控件列远移（纵 >48dp、横 >24dp）、颗数变、宽高明显变，
            //    且新位置持续 600ms（翻页动画的短暂位移不触发）。
            int actHash = System.identityHashCode(act);
            boolean relatch = latchedRail == null
                    || latchedActHash != actHash
                    || latchedScreenW != w || latchedScreenH != h;
            if (!relatch) {
                boolean far = sortedItems.size() != latchedCount
                        || Math.abs(rail.centerY() - latchedRail.centerY()) > 48f * d
                        || Math.abs(rail.centerX() - latchedRail.centerX()) > 24f * d
                        || rail.width() - latchedRail.width() > 10f * d
                        || Math.abs(rail.height() - latchedRail.height()) > 40f * d;
                if (far) {
                    String key = sortedItems.size() + "@"
                            + Math.round(rail.centerX() / (16f * d)) + ","
                            + Math.round(rail.centerY() / (16f * d)) + ","
                            + Math.round(rail.width() / (8f * d));
                    long now = SystemClock.uptimeMillis();
                    if (!key.equals(candKey)) {
                        candKey = key;
                        candSince = now;
                    } else if (now - candSince >= 600L) {
                        relatch = true;
                    }
                } else {
                    candKey = "";
                }
            }
            if (relatch) {
                latchedRail = new Rect(rail);
                latchedCount = sortedItems.size();
                latchedScreenW = w;
                latchedScreenH = h;
                latchedActHash = actHash;
                candKey = "";
            } else {
                int shiftX = latchedRail.left - rail.left;
                int shiftY = latchedRail.top - rail.top;
                if (shiftX != 0 || shiftY != 0) {
                    for (Rect r : sortedRects) r.offset(shiftX, shiftY);
                }
                rail = new Rect(latchedRail);
            }

            StringBuilder sb = new StringBuilder();
            sb.append(rail).append('|');
            for (int i = 0; i < sortedItems.size(); i++) {
                View it = sortedItems.get(i);
                sb.append(sortedRects.get(i)).append(':').append(sortedTexts.get(i))
                        .append(it.isSelected() ? 'S' : '-')
                        .append(it.isActivated() ? 'A' : '-').append(';');
            }
            // 1 秒一桶：点赞后红心/计数变化最多晚 1 秒同步进玻璃。
            sb.append(SystemClock.uptimeMillis() / 1000L);
            String sig = sb.toString();
            String logSig = sig.substring(0, sig.lastIndexOf('|') + 1)
                    + sortedItems.size();
            if (!logSig.equals(lastSig)) {
                lastSig = logSig;
                Glass.logPublic("Dock:抖音竖玻璃条=" + sortedItems.size()
                        + " rect=" + rail + " 边距=" + Math.round(pad / d)
                        + "dp 计数=" + sortedTexts);
            }
            return new SideRail(rail,
                    sortedRects.toArray(new Rect[0]), bitmaps, sig);
        } catch (Throwable t) {
            return null;
        }
    }

    /** 计数文字：纯数字/小数/万（如 4919、37、1.2万、99+）。 */
    private static boolean isCountText(String text) {
        if (text.isEmpty() || text.length() > 8) return false;
        boolean digit = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c >= '0' && c <= '9') digit = true;
            else if (c != '.' && c != ',' && c != '+' && c != '万' && c != 'w' && c != 'W') {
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
        for (int hop = 0; hop < 5; hop++) {
            if (!(cur.getParent() instanceof View)) break;
            View parent = (View) cur.getParent();
            if (parent.getWidth() <= 0 || parent.getHeight() <= 0) break;
            if (parent.getWidth() > 110f * d || parent.getHeight() > 130f * d) break;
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
