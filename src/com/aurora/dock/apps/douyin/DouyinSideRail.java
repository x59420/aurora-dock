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

    private DouyinSideRail() {
    }

    public static SideRail scan(Activity act) {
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

            // 4) 玻璃矩形：宽恒 44dp（用户定再小一点点），以控件列中心为中心；
            //    贴右 clamp 后仍保持 44dp 宽，控件矩形整体平移到与玻璃同中心，
            //    图标/计数在竖条里居中（原生容器中心与玻璃中心常差几 dp）。
            Rect column = new Rect(sortedRects.get(0));
            for (Rect r : sortedRects) column.union(r);
            int padY = (int) (12f * d);
            int railW = (int) (44f * d);
            int railRight = Math.min(w - (int) (4f * d), column.centerX() + railW / 2);
            Rect rail = new Rect(railRight - railW,
                    Math.max(0, column.top - padY),
                    railRight,
                    Math.min(h, column.bottom + padY));
            int dx = rail.centerX() - column.centerX();
            if (dx != 0) {
                for (Rect r : sortedRects) r.offset(dx, 0);
            }

            // 5) 抓每颗控件位图（图标+计数原色，画进玻璃里保持清晰）。
            Bitmap[] bitmaps = new Bitmap[sortedItems.size()];
            for (int i = 0; i < sortedItems.size(); i++) {
                bitmaps[i] = capture(sortedItems.get(i));
                if (bitmaps[i] == null) return null;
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
                        + " rect=" + rail + " 计数=" + sortedTexts);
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
