package com.hoverbar.app;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;

import java.util.function.Consumer;
import java.util.function.IntConsumer;

/**
 * 兜底玻璃层：纯 Java + Canvas，不依赖 Compose / Miuix。
 *
 * 用来兜住一种情况：模块进到微信进程里以后，隔离类加载器那套 Compose 渲染器
 * 起不来（宿主 androidx 撞版本、native 库解不出来等等）。那种时候如果什么都不做，
 * 用户看到的就是「模块装了跟没装一样」——这是最糟糕的结果。
 *
 * 这里画的是同一种形状：贴底的胶囊、圆角、背景映射下面那层画面、白色高光描边、
 * 图标 + 文字 + 选中态。效果比 Miuix 那版朴素（折射/色散没有），但保证看得见、
 * 点得动，交互照样转发给微信原生底栏。
 */
public final class FallbackDock implements DockLayer {

    // 角标固定尺寸（用户 2026-12-19，21 家统一）：与 iso/IsoOverlay.kt 同名常量一致。
    // 红点 8dp；数字/文字/图片高 15dp、最小宽 15dp，只变宽不增高；字号 9dp 定值。
    private static final float BADGE_DOT_DP = 8f;
    private static final float BADGE_HEIGHT_DP = 15f;
    private static final float BADGE_DIGIT_CHAR_DP = 6f;
    private static final float BADGE_TEXT_CHAR_DP = 9f;
    private static final float BADGE_FONT_DP = 9f;
    // 角标位置（用户 2026-12-19 对 QQ 原生截图确认，21 家统一）：挨着图标、
    // 压住图标右上角一点点。左边缘压进图标约 1/3 角标宽，顶边高出图标顶 6dp（用户 2026-12-19 定：原 2dp 上移再加 2）；
    // 红点/数字/文字/图片同锚点视觉对齐。与 iso/IsoOverlay.kt 同名常量一致。
    private static final float BADGE_OVERLAP_FRACTION = 1f / 3f;
    private static final float BADGE_TOP_LIFT_DP = 6f;
    // 角标形状（用户 2026-12-19 选定镂空圆环）：红色透明玻璃环、数字红色居中，
    // 红点小镂空环；兜底无 backdrop 模糊，环内淡红半透明。与 iso/IsoOverlay.kt 同口径。
    private static final float BADGE_RING_DP = 2f;
    private static final float BADGE_DOT_RING_DP = 1.5f;
    // 角标锚点跟图标形状（用户 2026-12-19「有的图标不是那样长着的」）：量图标位图
    // 实际墨迹右上角（上半部最右、右半部最上），右上角空的形状不飘空处；
    // 大小 15/8 不变。与 iso/IsoOverlay.kt badgeInkAnchor 同口径。
    private static final java.util.Map<Bitmap, float[]> BADGE_ANCHORS =
            java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    private static float[] badgeInkAnchor(Bitmap bitmap) {
        if (bitmap == null || bitmap.isRecycled()) return new float[]{1f, 0f};
        float[] cached = BADGE_ANCHORS.get(bitmap);
        if (cached != null) return cached;
        float[] anchor = new float[]{1f, 0f};
        try {
            int w = bitmap.getWidth(), h = bitmap.getHeight();
            if (w > 0 && h > 0) {
                int[] px = new int[w * h];
                bitmap.getPixels(px, 0, w, 0, 0, w, h);
                int step = Math.max(1, Math.max(w, h) / 48);
                int minX = w, minY = h, maxX = -1, maxY = -1;
                for (int y = 0; y < h; y += step) {
                    for (int x = 0; x < w; x += step) {
                        if ((px[y * w + x] >>> 24) > 40) {
                            if (x < minX) minX = x;
                            if (x > maxX) maxX = x;
                            if (y < minY) minY = y;
                            if (y > maxY) maxY = y;
                        }
                    }
                }
                if (maxX >= 0) {
                    int inkW = Math.max(1, maxX - minX);
                    int inkH = Math.max(1, maxY - minY);
                    int rightInTop = minX, topInRight = maxY;
                    for (int y = minY; y <= maxY; y += step) {
                        for (int x = minX; x <= maxX; x += step) {
                            if ((px[y * w + x] >>> 24) > 40) {
                                if (y <= minY + inkH * 0.45f && x > rightInTop) rightInTop = x;
                                if (x >= minX + inkW * 0.55f && y < topInRight) topInRight = y;
                            }
                        }
                    }
                    anchor = new float[]{
                            Math.max(0.5f, Math.min(1f, (rightInTop + 1f) / w)),
                            Math.max(0f, Math.min(0.45f, topInRight / (float) h))};
                }
            }
        } catch (Throwable ignored) {
        }
        BADGE_ANCHORS.put(bitmap, anchor);
        return anchor;
    }

    private final GlassView glass;
    private final Consumer<String> log;

    private FallbackDock(GlassView glass, Consumer<String> log) {
        this.glass = glass;
        this.log = log;
    }

    public static FallbackDock create(Context context, Consumer<String> log, IntConsumer onTab) {
        try {
            GlassView view = new GlassView(context, log, onTab);
            log.accept("兜底渲染器已启动（Compose 渲染器这次的加载没成功，先用 Canvas 版）");
            return new FallbackDock(view, log);
        } catch (Throwable t) {
            Glass.warn("兜底渲染器创建失败: " + t);
            return null;
        }
    }

    @Override
    public View view() {
        return glass;
    }

    @Override
    public void setGeometry(Rect region, Rect tabs, Rect plus) {
        glass.setGeometry(region, tabs);
    }

    /** 兜底渲染器不认识扇形：抖音在这一层起不来时，仍旧画原来那一排。 */
    @Override
    public void setFan(boolean enabled, Rect anchor, boolean open) {
    }

    @Override
    public boolean supportsFan() {
        return false;
    }

    @Override
    public void setBackdrop(Bitmap bitmap) {
        glass.setBackdrop(bitmap);
    }

    @Override
    public void clearBackdrop() {
        glass.setBackdrop(null);
    }

    @Override
    public void setAppearance(boolean hideBackground, int themeMode) {
        glass.setAppearance(hideBackground, themeMode);
    }

    @Override
    public void setTabs(String[] labels, Bitmap[] icons, int selected) {
        glass.setTabs(labels, icons, selected);
    }

    @Override
    public void setSelectedOnly(int selected) {
        glass.setSelectedOnly(selected);
    }

    @Override
    public void setTabAvatars(boolean[] avatars) {
        glass.setTabAvatars(avatars);
    }

    @Override
    public void setTabKeepLineColors(boolean[] keepLine) {
        glass.setTabKeepLineColors(keepLine);
    }

    @Override
    public void setSelectedLabelColor(int color) {
        glass.setSelectedLabelColor(color);
    }

    @Override
    public void setUnselectedLabelColor(int color) {
        glass.setUnselectedLabelColor(color);
    }

    @Override
    public void setSelectedLabelGradient(int[] colors) {
        glass.setSelectedLabelGradient(colors);
    }

    // 兜底渲染器没有独立的「＋」；角标照画（落点门在各家控制器，编码与主路径一致：
    // 0 无、-1 纯红点、-2 文字、-3 图片、1~99 数字、100 = 99+）。
    @Override
    public void setPlus(int color, int inlineIndex) {
    }

    @Override
    public void setBadges(int[] counts) {
        glass.setBadges(counts);
    }

    @Override
    public void setBadgeTexts(String[] texts) {
        glass.setBadgeTexts(texts);
    }

    @Override
    public void setBadgeImages(Bitmap[] images) {
        glass.setBadgeImages(images);
    }

    @Override
    public void setOnDraggingChanged(Consumer<Boolean> listener) {
        glass.setOnDraggingChanged(listener);
    }

    @Override
    public boolean isBroken() {
        return false;
    }

    @Override
    public boolean hasDrawn() {
        return glass.hasDrawn;
    }

    @Override
    public void dispose() {
        glass.disposed = true;
    }

    // ---------------------------------------------------------------- 画布

    private static final class GlassView extends View {

        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Paint image = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path clip = new Path();
        private final RectF box = new RectF();
        private final RectF iconBox = new RectF();

        private final Consumer<String> log;
        private final IntConsumer onTab;

        private Bitmap raw;
        private Bitmap blurred;
        private Rect tabs = new Rect();
        private String[] labels = new String[0];
        private int[] badges = new int[0];
        private String[] badgeTexts = new String[0];
        private Bitmap[] badgeImages = new Bitmap[0];
        private Bitmap[] icons = new Bitmap[0];
        private boolean[] avatars = new boolean[0];
        private boolean[] keepLines = new boolean[0];
        private int selectedLabelColor;
        private int unselectedLabelColor;
        private int[] selectedLabelGradient;
        private int selected;
        private boolean hideBackground;
        private boolean dark = true;
        private float downX = -1f;
        private float downY = -1f;
        private int dragStartIndex = -1;
        private float dragIndex = -1f;
        private float grabOffset;
        private boolean dragTakenOver;
        private Consumer<Boolean> draggingListener;

        void setOnDraggingChanged(Consumer<Boolean> listener) {
            draggingListener = listener;
        }

        private void notifyDragging(boolean value) {
            if (draggingListener != null) {
                try { draggingListener.accept(value); } catch (Throwable ignored) { }
            }
        }

        boolean hasDrawn;
        boolean disposed;

        GlassView(Context context, Consumer<String> log, IntConsumer onTab) {
            super(context);
            this.log = log;
            this.onTab = onTab;
            setWillNotDraw(false);
            text.setTextAlign(Paint.Align.CENTER);
            stroke.setStyle(Paint.Style.STROKE);
        }

        public void setGeometry(Rect region, Rect tabs) {
            if (tabs != null) this.tabs.set(tabs);
            invalidate();
        }

        public void setBackdrop(Bitmap bitmap) {
            if (bitmap == raw) return;
            raw = bitmap;
            blurred = null;
            invalidate();
        }

        public void setAppearance(boolean hideBackground, int themeMode) {
            this.hideBackground = hideBackground;
            this.dark = themeMode != 1;
            invalidate();
        }

        public void setBadges(int[] counts) {
            this.badges = counts == null ? new int[0] : counts.clone();
            invalidate();
        }

        public void setBadgeTexts(String[] texts) {
            this.badgeTexts = texts == null ? new String[0] : texts.clone();
            invalidate();
        }

        public void setBadgeImages(Bitmap[] images) {
            this.badgeImages = images == null ? new Bitmap[0] : images.clone();
            invalidate();
        }

        public void setTabAvatars(boolean[] avatars) {
            this.avatars = avatars == null ? new boolean[0] : avatars.clone();
            invalidate();
        }

        public void setTabKeepLineColors(boolean[] keepLine) {
            this.keepLines = keepLine == null ? new boolean[0] : keepLine.clone();
            invalidate();
        }

        public void setSelectedLabelColor(int color) {
            this.selectedLabelColor = color;
            invalidate();
        }

        public void setUnselectedLabelColor(int color) {
            this.unselectedLabelColor = color;
            invalidate();
        }

        public void setSelectedLabelGradient(int[] colors) {
            this.selectedLabelGradient = colors == null ? null : colors.clone();
            invalidate();
        }

        // 未选中方式2（用户 2026-12-19 选定，21 家同步，只动未选中态）：
        // 逐像素只翻黑/白/灰、彩色保留，只翻和玻璃同侧看不清的那一侧，
        // alpha 原样。同 iso/IsoOverlay.kt flipAchromatic 口径。
        private final java.util.IdentityHashMap<Bitmap, Bitmap[]> flipCache =
                new java.util.IdentityHashMap<>();

        private static int flipGreyValue(int v, boolean dark) {
            if (dark && v < 128) return Math.min(237, 255 - v);
            if (!dark && v > 128) return Math.max(22, 255 - v);
            return v;
        }

        private static boolean isAchromatic(int r, int g, int b) {
            return Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b)) <= 24;
        }

        private static int flipInk(int color, boolean dark) {
            if (color == 0) return 0;
            int r = (color >> 16) & 0xFF, g = (color >> 8) & 0xFF, b = color & 0xFF;
            if (!isAchromatic(r, g, b)) return color;
            int v = flipGreyValue((r + g + b) / 3, dark);
            return 0xFF000000 | (v << 16) | (v << 8) | v;
        }

        private Bitmap flipAchromatic(Bitmap src, boolean dark) {
            if (src == null || src.isRecycled()) return src;
            int slot = dark ? 0 : 1;
            Bitmap[] arr = flipCache.get(src);
            if (arr != null && arr[slot] != null) return arr[slot];
            Bitmap out = src;
            try {
                int w = src.getWidth(), h = src.getHeight();
                if (w > 0 && h > 0) {
                    int[] px = new int[w * h];
                    src.getPixels(px, 0, w, 0, 0, w, h);
                    boolean changed = false;
                    for (int i = 0; i < px.length; i++) {
                        int c = px[i];
                        int a = c >>> 24;
                        if (a == 0) continue;
                        int r = (c >> 16) & 0xFF, g = (c >> 8) & 0xFF, b = c & 0xFF;
                        if (!isAchromatic(r, g, b)) continue;
                        int v = (r + g + b) / 3;
                        int nv = flipGreyValue(v, dark);
                        if (nv != v) {
                            px[i] = (a << 24) | (nv << 16) | (nv << 8) | nv;
                            changed = true;
                        }
                    }
                    if (changed) {
                        out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                        out.setPixels(px, 0, w, 0, 0, w, h);
                    }
                }
            } catch (Throwable ignored) {
                out = src;
            }
            if (flipCache.size() > 96) flipCache.clear();
            if (arr == null) arr = new Bitmap[2];
            arr[slot] = out;
            flipCache.put(src, arr);
            return out;
        }

        public void setTabs(String[] labels, Bitmap[] icons, int selected) {
            this.labels = labels == null ? new String[0] : labels;
            this.icons = icons == null ? new Bitmap[0] : icons;
            this.selected = selected;
            invalidate();
        }

        public void setSelectedOnly(int selected) {
            if (this.selected == selected) return;
            this.selected = selected;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            if (tabs.width() <= 0 || tabs.height() <= 0) return;

            float radius = Math.min(tabs.height() / 2f, tabs.width() / 8f);
            box.set(tabs);
            clip.reset();
            clip.addRoundRect(box, radius, radius, Path.Direction.CW);

            canvas.save();
            canvas.clipPath(clip);
            Bitmap bg = hideBackground ? null : blurredBitmap();
            if (bg != null) {
                canvas.drawBitmap(bg, null, box, image);
                // 蒙一层，保证图标和文字在亮画面上也看得清
                fill.setStyle(Paint.Style.FILL);
                fill.setColor(dark ? 0x33000000 : 0x22FFFFFF);
                canvas.drawRect(box, fill);
            } else {
                fill.setStyle(Paint.Style.FILL);
                fill.setColor(dark ? 0xE6262626 : 0xE6F2F2F2);
                canvas.drawRoundRect(box, radius, radius, fill);
            }
            // 上亮下暗，做出玻璃的体积感
            fill.setShader(new android.graphics.LinearGradient(
                    0f, box.top, 0f, box.bottom,
                    new int[]{dark ? 0x33FFFFFF : 0x55FFFFFF, 0x00000000},
                    null, android.graphics.Shader.TileMode.CLAMP));
            canvas.drawRoundRect(box, radius, radius, fill);
            fill.setShader(null);

            canvas.restore();

            stroke.setStrokeWidth(dp(1f));
            stroke.setColor(0x40FFFFFF);
            canvas.drawRoundRect(box, radius, radius, stroke);

            // 选中/拖动高亮胶囊：拖动时按手指绝对位置跟随。
            if (labels.length > 0) {
                float cellW = tabs.width() / (float) labels.length;
                float shown = dragIndex >= 0f ? dragIndex : selected;
                float left = tabs.left + shown * cellW + dp(4f);
                float top = tabs.top + dp(4f);
                RectF capsule = new RectF(left, top,
                        left + cellW - dp(8f), tabs.bottom - dp(4f));
                fill.setStyle(Paint.Style.FILL);
                fill.setColor(dark ? 0x2EFFFFFF : 0x1A000000);
                float cr = capsule.height() / 2f;
                canvas.drawRoundRect(capsule, cr, cr, fill);
            }

            drawTabs(canvas);

            hasDrawn = true;
        }

        /** 图标原图主色（同 IsoOverlay.dominantInk 口径），按位图身份缓存。 */
        private final java.util.IdentityHashMap<Bitmap, Integer> inkCache =
                new java.util.IdentityHashMap<>();

        private int dominantInk(Bitmap bitmap) {
            if (bitmap == null || bitmap.isRecycled()) return 0;
            Integer cached = inkCache.get(bitmap);
            if (cached != null) return cached;
            int result = 0;
            try {
                int w = bitmap.getWidth(), h = bitmap.getHeight();
                if (w > 0 && h > 0) {
                    int[] px = new int[w * h];
                    bitmap.getPixels(px, 0, w, 0, 0, w, h);
                    int step = Math.max(1, Math.max(w, h) / 64);
                    int[] counts = new int[4096];
                    long[] sums = new long[4096 * 3];
                    for (int y = 0; y < h; y += step) {
                        for (int x = 0; x < w; x += step) {
                            int c = px[y * w + x];
                            if ((c >>> 24) > 128) {
                                int r = (c >> 16) & 0xFF;
                                int g = (c >> 8) & 0xFF;
                                int b = c & 0xFF;
                                int bucket = ((r >> 4) << 8) | ((g >> 4) << 4) | (b >> 4);
                                counts[bucket]++;
                                sums[bucket * 3] += r;
                                sums[bucket * 3 + 1] += g;
                                sums[bucket * 3 + 2] += b;
                            }
                        }
                    }
                    int best = -1, bestCount = 0;
                    for (int i = 0; i < counts.length; i++) {
                        if (counts[i] > bestCount) { bestCount = counts[i]; best = i; }
                    }
                    if (best >= 0 && bestCount > 0) {
                        int r = (int) (sums[best * 3] / bestCount);
                        int g = (int) (sums[best * 3 + 1] / bestCount);
                        int b = (int) (sums[best * 3 + 2] / bestCount);
                        result = 0xFF000000 | (r << 16) | (g << 8) | b;
                    }
                }
            } catch (Throwable ignored) {
            }
            if (inkCache.size() > 64) inkCache.clear();
            inkCache.put(bitmap, result);
            return result;
        }

        private void drawTabs(Canvas canvas) {
            int count = Math.max(1, labels.length);
            if (count == 0) return;
            float cell = tabs.width() / (float) count;
            float iconSize = Math.min(dp(24f), tabs.height() * 0.42f);
            float labelSize = Math.min(dp(11f), tabs.height() * 0.22f);
            text.setTextSize(labelSize);

            for (int i = 0; i < count; i++) {
                float cx = tabs.left + cell * (i + 0.5f);
                boolean on = i == (dragIndex >= 0f
                        ? Math.round(dragIndex) : selected);
                Bitmap icon = i < icons.length ? icons[i] : null;
                // 选中格/头像/保留原色格不动；未选中翻黑白灰（方式2）。
                boolean exempt = on || (i < avatars.length && avatars[i])
                        || (i < keepLines.length && keepLines[i]);
                Bitmap shownIcon = exempt ? icon : flipAchromatic(icon, dark);
                float centerY = tabs.centerY() - (labelSize > 0 ? labelSize * 0.2f : 0f);

                if (shownIcon != null && !shownIcon.isRecycled()) {
                    float half = iconSize / 2f;
                    iconBox.set(cx - half, centerY - half, cx + half, centerY + half);
                    image.setAlpha(255);
                    image.setColorFilter(null);
                    canvas.drawBitmap(shownIcon, null, iconBox, image);
                    image.setAlpha(255);
                    image.setColorFilter(null);
                }

                String label = i < labels.length ? labels[i] : "";
                if (label != null && label.length() > 0) {
                    text.setFakeBoldText(on);
                    // 文字跟随图标主色（未选中取翻完后的）；取不到退回玻璃内容色。
                    int ink = on && selectedLabelColor != 0 ? selectedLabelColor
                            : !on && unselectedLabelColor != 0 ? unselectedLabelColor
                            : i < avatars.length && avatars[i] ? 0
                            : (exempt ? dominantInk(icon)
                            : flipInk(dominantInk(icon), dark));
                    text.setColor(ink != 0 ? ink
                            : (dark ? 0xFFEDEDED : 0xFF161616));
                    // 选中标签渐变（Instagram 官方图标渐变，左下→右上）。
                    if (on && selectedLabelGradient != null
                            && selectedLabelGradient.length > 1) {
                        float tw = Math.max(1f, text.measureText(label));
                        float th = labelSize;
                        text.setShader(new android.graphics.LinearGradient(
                                cx - tw / 2f, tabs.bottom - labelSize * 0.55f,
                                cx + tw / 2f, tabs.bottom - labelSize * 0.55f - th,
                                selectedLabelGradient, null,
                                android.graphics.Shader.TileMode.CLAMP));
                    } else {
                        text.setShader(null);
                    }
                    canvas.drawText(label, cx, tabs.bottom - labelSize * 0.55f, text);
                    text.setShader(null);
                }

                int badge = i < badges.length ? badges[i] : 0;
                if (badge != 0) {
                    String badgeText = badge == -2
                            ? (i < badgeTexts.length && badgeTexts[i] != null ? badgeTexts[i] : "")
                            : (badge < 0 ? "" : (badge > 99 ? "99+" : String.valueOf(badge)));
                    Bitmap badgeImage = badge == -3 && i < badgeImages.length
                            ? badgeImages[i] : null;
                    float bh = badge == -1 ? dp(BADGE_DOT_DP) : dp(BADGE_HEIGHT_DP);
                    float bw = badge == -1 ? dp(BADGE_DOT_DP)
                            : (badge == -3 ? dp(BADGE_HEIGHT_DP)
                            : dp(BADGE_HEIGHT_DP) + Math.max(0, badgeText.length() - 1)
                                    * dp(badge == -2 ? BADGE_TEXT_CHAR_DP : BADGE_DIGIT_CHAR_DP));
                    // 锚点同玻璃层：跟墨迹右上角，左边缘压进 1/3 角标宽，顶边高出 6dp。
                    float[] anchor = badgeInkAnchor(icon);
                    float iconRight = cx - iconSize / 2f + iconSize * anchor[0];
                    float iconTop = centerY - iconSize / 2f + iconSize * anchor[1];
                    float bx = iconRight - bw * BADGE_OVERLAP_FRACTION + bw / 2f;
                    float by = iconTop - dp(BADGE_TOP_LIFT_DP) + bh / 2f;
                    RectF badgeRect = new RectF(bx - bw / 2f, by - bh / 2f,
                            bx + bw / 2f, by + bh / 2f);
                    if (badge == -3) {
                        if (badgeImage != null && !badgeImage.isRecycled()) {
                            canvas.drawBitmap(badgeImage, null, badgeRect, null);
                        }
                    } else {
                        // 镂空环：环内淡红半透明透出玻璃，环身红色半透明描边。
                        fill.setStyle(Paint.Style.FILL);
                        fill.setColor(0x24FE2C55);
                        canvas.drawRoundRect(badgeRect, bh / 2f, bh / 2f, fill);
                    }
                    float ring = dp(badge == -1 ? BADGE_DOT_RING_DP : BADGE_RING_DP);
                    fill.setStyle(Paint.Style.STROKE);
                    fill.setStrokeWidth(ring);
                    fill.setColor(0xD9FE2C55);
                    RectF ringRect = new RectF(badgeRect.left + ring / 2f,
                            badgeRect.top + ring / 2f, badgeRect.right - ring / 2f,
                            badgeRect.bottom - ring / 2f);
                    canvas.drawRoundRect(ringRect, bh / 2f, bh / 2f, fill);
                    fill.setStyle(Paint.Style.FILL);
                    if (badgeText.length() > 0) {
                        text.setFakeBoldText(false);
                        text.setColor(0xFFFE2C55);
                        text.setTextSize(dp(BADGE_FONT_DP));
                        Paint.FontMetrics fm = text.getFontMetrics();
                        canvas.drawText(badgeText, bx,
                                by - (fm.ascent + fm.descent) / 2f, text);
                        text.setTextSize(labelSize);
                    }
                }
            }
        }

        /** 1/12 缩放再拉回来，够用的模糊，比 RenderScript 省事也不会在宿主里崩。 */
        private Bitmap blurredBitmap() {
            Bitmap src = raw;
            if (src == null || src.isRecycled() || src.getWidth() <= 0 || src.getHeight() <= 0) {
                return null;
            }
            if (blurred != null && !blurred.isRecycled()) return blurred;
            try {
                int w = Math.max(1, src.getWidth() / 12);
                int h = Math.max(1, src.getHeight() / 12);
                blurred = Bitmap.createScaledBitmap(src, w, h, true);
                return blurred;
            } catch (Throwable t) {
                return null;
            }
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            int count = Math.max(1, labels.length);
            float cell = tabs.width() / (float) count;
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downX = event.getX();
                    downY = event.getY();
                    if (!inside(downX, downY) || cell <= 0f) return false;
                    dragStartIndex = selected;
                    int pressed = Math.max(0, Math.min(count - 1,
                            (int) ((downX - tabs.left) / cell)));
                    dragIndex = pressed;
                    grabOffset = downX - (tabs.left + pressed * cell);
                    dragTakenOver = false;
                    notifyDragging(true);
                    invalidate();
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (downX < 0f || cell <= 0f) return false;
                    if (!dragTakenOver
                            && Math.abs(event.getX() - downX)
                                    < android.view.ViewConfiguration.get(getContext())
                                            .getScaledTouchSlop()) {
                        return true;
                    }
                    if (!dragTakenOver) {
                        dragTakenOver = true;
                        log.accept("长按拖动高亮跟手触发 按下格="
                                + Math.round(dragIndex) + " 原选中格=" + dragStartIndex
                                + " 渲染器=FallbackDock");
                    }
                    float chipLeft = Math.max(tabs.left, Math.min(
                            tabs.left + (count - 1) * cell,
                            event.getX() - grabOffset));
                    dragIndex = (chipLeft - tabs.left) / cell;
                    invalidate();
                    return true;
                case MotionEvent.ACTION_UP: {
                    boolean wasDown = downX >= 0f;
                    boolean taken = dragTakenOver;
                    int target = Math.max(0, Math.min(count - 1,
                            Math.round(dragIndex >= 0f ? dragIndex : selected)));
                    downX = -1f;
                    downY = -1f;
                    dragIndex = -1f;
                    dragTakenOver = false;
                    notifyDragging(false);
                    invalidate();
                    if (wasDown && inside(event.getX(), event.getY())) {
                        if (taken) {
                            log.accept("长按拖动高亮跟手松手切页 落点格=" + target
                                    + " 原选中格=" + dragStartIndex);
                        }
                        onTab.accept(target);
                    } else if (taken) {
                        log.accept("长按拖动高亮跟手取消恢复 原选中格="
                                + dragStartIndex + " 原因=抬起滑出Dock");
                    }
                    dragStartIndex = -1;
                    return true;
                }
                case MotionEvent.ACTION_CANCEL:
                    if (dragTakenOver) {
                        log.accept("长按拖动高亮跟手取消恢复 原选中格="
                                + dragStartIndex + " 原因=手势取消");
                    }
                    downX = -1f;
                    downY = -1f;
                    dragIndex = -1f;
                    dragTakenOver = false;
                    dragStartIndex = -1;
                    notifyDragging(false);
                    invalidate();
                    return false;
                default:
                    return true;
            }
        }

        private boolean inside(float x, float y) {
            return tabs.contains((int) x, (int) y);
        }

        private float dp(float value) {
            return value * getResources().getDisplayMetrics().density;
        }
    }
}
