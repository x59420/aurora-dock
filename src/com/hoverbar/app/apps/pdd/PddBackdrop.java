package com.hoverbar.app.apps.pdd;
// 平台层拆分回归分类（2026-12-17 用户定）：Backdrop 的Pdd自家一份，只服务本家；liquid 纯显示件不动。

import com.hoverbar.app.Glass;
import com.hoverbar.app.DockPrefs;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.PixelCopy;
import android.view.SurfaceView;
import android.view.TextureView;
import android.view.View;
import android.view.ViewGroup;

import java.util.ArrayList;
import java.util.List;

/**
 * 玻璃底下那块真实画面。
 *
 * 取景方式和 Kyant 的 layerBackdrop 是同一个思路：**只画玻璃后面那块内容**，
 * 不截屏、不拍窗口。
 *
 *  - 采集根是 Activity 的 android.R.id.content。dock 挂在 DecorView 上，和 content
 *    是兄弟节点，所以这里画出来的东西永远不含玻璃自己 —— 不存在回授，
 *    也就不会出现「玻璃里套着一层玻璃」的重影。
 *  - 也不含别的界面：画的是这棵内容树的当前状态，翻页了树就变了，
 *    不会把上一页的像素留在缓冲里。
 *  - 只在宿主重绘过、且间隔够久的时候重画一次（泵在 DockController 的轮询里），
 *    费用按区域大小算，不按整屏算。
 *
 * 视频层（SurfaceView / TextureView）的像素不在 View 的绘制里，画树只会得到一块透明。
 * 这部分单独走 PixelCopy 抓**落在底栏那一条里的**像素，并把 UI 层里那块挖空，
 * 两层叠起来才是玻璃后面真实看到的画面。
 */
public final class PddBackdrop {

    /** 采样位图相对屏幕的缩放。33+ 交给 Miuix 在 GPU 上模糊，1:1 采样保证清晰度。 */
    private float downscaleFactor = 4f;
    /** 视频层重新扫描的间隔（有可用帧时）。 */
    private static final long RESCAN_MS = 1500L;
    /** 没有可用视频帧时的重扫间隔：翻页后新视频面出现，旧层还在表里，
     *  按 1500ms 等就是一秒多没采样（日志：未发现→检测到隔 1~7 秒）。 */
    private static final long RESCAN_UNHEALTHY_MS = 100L;
    /** 两次内容树重绘之间的最小间隔（约 10fps）。玻璃后面还压着一层 4dp 模糊，够用且不抢帧。 */
    private static final long UI_GAP_MS = 80L;
    /** 视频层帧多久算过期。过期就不参与合成 —— 换页后残留的旧画面就是「别的界面」。 */
    private static final long LAYER_MAX_AGE_MS = 500L;
    /** 最后一帧好画面的宽限期。日志（0.2.37 17:26 番茄 / 17:28 淘宝）：
     *  视频层认丢或采样器一抖超过 500ms，帧立刻判过期，玻璃掉回纯色
     *  luma240 / 透明透出真画面没模糊，2~3 秒一个循环。宽限期内保留
     *  上一帧好画面垫底模糊（静止的模糊条带几乎看不出），新帧到即替换；
     *  换采集根/换区域尺寸时清掉，不把旧页带到新页。 */
    private static final long FRAME_GRACE_MS = 2500L;

    private final Handler main = new Handler(Looper.getMainLooper());
    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
    private final Paint clear = new Paint();

    private static final class Layer {
        View view;
        Bitmap frame;
        Bitmap pendingFrame;
        Bitmap textureFull;
        Rect dst = new Rect();
        boolean pending;
        long pendingSeq;
        boolean valid;
        long stamp;
        /** 连续抓到几帧「整片黑」。有些机型/播放器上 PixelCopy 抓 SurfaceView 就是黑的。 */
        int blackHits;
        /** 这一帧的亮度（0-255）。黑帧不能算「可用画面」，否则兜底永远不触发。 */
        int luma = 255;
        /** 这一帧的不透明比例（0-100）。用来区分「抓取失败（全透明）」和「真的是暗场视频」。 */
        int opaque = 100;
        /** 这一层还能不能用来做背景：抓到黑帧到一定次数就放弃它。 */
        boolean usable = true;
    }

    private View content;
    private View excluded;

    // 0.2.7：各家自带视频采样器（抖音 SurfaceControl 通道）。平台通用 PixelCopy
    // 在抖音播放器缓冲上拿不到帧；有采样器的宿主走它，普通内容树照常画，
    // 商城页由 videoSamplingBlocked 只停视频采样（照 LiquidTab 原版）。
    private PddVideoSampler sampler;
    private Activity samplerAct;
    private boolean samplerBlocked;
    private Bitmap samplerFrame;
    private long samplerStamp;

    // ---- 领券界面窗口直采（拼多多点我领券）----
    // 这一页三条常规采样路全断：painter 被 skipPainterOnPromo 跳过
    // （画 RN 页闪）、位图画内容树 RN 静默画不出（日志帧 alpha255
    // luma39 就是主色垫底、玻璃后没内容）、视频采样器只抓视频面
    // （领券页视频层=0；视频直切过来时还抓着底下视频面/旧帧，
    // 玻璃后垫的不是领券内容 = 用户报的底色，与不采样同一根因）。
    // 改走窗口 PixelCopy 原位直采：源矩形就是采样区本身，采 Dock
    // 下方领券页真实合成像素，位置与画面一比一对齐。旧版取景整体
    // 上移 342px 采 Dock 上方内容搬进玻璃，用户真机指出采样位置
    // 不对（玻璃里是上方内容的复制、与周围对不上）。原位采会把
    // 玻璃自己拍进去（回授重影），所以合成时玻璃矩形那一块不能
    // 用拍到的像素：上一版把那块挖空透真实内容，用户真机指出
    // 玻璃变透明采样、透出清晰画面没模糊（日志 alpha=164 就是
    // 挖空那块）。改镜像填充：玻璃上半用玻璃上方真实内容翻折、
    // 下半用玻璃下方真实内容翻折，上下边缘与周围原位像素连续，
    // 填满不透明后交给玻璃模糊——有模糊、不是透明透清晰，也不
    // 回授玻璃自己。不重绘内容树（不闪）。
    private boolean couponCapture;
    private android.view.Window couponWindow;
    private int couponDockTop;
    private final Rect couponGlass = new Rect();
    private boolean couponInflight;
    private long couponInflightSince;
    private long lastCouponAt;
    private long lastCouponCostMs;
    private int couponFails;
    private Bitmap couponBmp;
    private boolean couponLoggedOk;
    private int couponContentFails;
    private int couponDiagFrames;
    private long couponDiagCostSum;
    private long couponDiagCostMax;
    private long couponDiagWindowAt;
    private int couponSkippedUnchanged;
    /** 上一帧领券采样签名：帧没变不通知玻璃重绘，防自激（见合成处）。 */
    private long lastCouponSig = Long.MIN_VALUE;
    private int couponSkippedSameFrame;
    private int lastCouponDrawCount = -1;
    private long lastCouponOkAt;

    public void setCouponCapture(boolean on, android.view.Window w, int dockTop,
                                 Rect glassInWindow) {
        couponWindow = w;
        if (dockTop > 0) couponDockTop = dockTop;
        if (glassInWindow != null && !glassInWindow.isEmpty()) {
            couponGlass.set(glassInWindow);
        }
        if (on == couponCapture) return;
        couponCapture = on;
        couponFails = 0;
        couponContentFails = 0;
        couponLoggedOk = false;
        if (on) {
            // 视频页残留的采样器帧不许垫到领券玻璃后面。
            samplerFrame = null;
            samplerStamp = 0;
            force = true;
            Glass.log("Dock:拼多多领券采样切窗口直采（Dock上沿=" + couponDockTop
                    + " 区域=" + region.width() + "x" + region.height() + "@" + region.top
                    + "，原位采 Dock 下方领券内容、玻璃区镜像填充供模糊）");
            // 切格即开始采样：不等下一拍泵（沉降期/隔拍都会让玻璃
            // 先露旧帧/无采样、首帧到时跳一下）。
            lastCouponAt = 0L;
            lastCouponSig = Long.MIN_VALUE;
            lastCouponDrawCount = -1;
            lastCouponOkAt = 0L;
            attachPreDraw();
            captureCouponWindow();
        } else {
            Glass.log("Dock:拼多多领券采样关（离开领券界面，采样源恢复常规）");
        }
    }

    /** 领券采样帧签名：8x4 网格取像素哈希，只判帧变没变。 */
    private static long couponFrameSig(Bitmap bmp) {
        try {
            if (bmp == null || bmp.isRecycled()) return Long.MIN_VALUE;
            long sig = 1469598103934665603L;
            int w = bmp.getWidth(), h = bmp.getHeight();
            for (int gy = 0; gy < 4; gy++) {
                for (int gx = 0; gx < 8; gx++) {
                    int px = bmp.getPixel(Math.min(w - 1, (gx * 2 + 1) * w / 16),
                            Math.min(h - 1, (gy * 2 + 1) * h / 8));
                    sig = (sig ^ (px & 0xffffffffL)) * 1099511628211L;
                }
            }
            return sig;
        } catch (Throwable ignored) {
            return Long.MIN_VALUE;
        }
    }

    private void captureCouponWindow() {
        if (couponWindow == null || region.isEmpty() || couponDockTop <= 0) return;
        long now = SystemClock.uptimeMillis();
        if (couponInflight && now - couponInflightSince < 600L) return;
        // 领券页卡顿新方式（用户 2026-12-21 18:38 真机 0.2.62；
        // 日志只到 13:17 未覆盖，根因按代码推断）：旧路快泵 25ms
        // 无条件内容根同步 draw，静态页也每秒重画 RN 树约 40 次
        // 全在主线程，页面被采样拖卡。不能只降频——采样又不及时。
        // 改脏区门控：preDraw 计数没变 = 宿主画面没重绘 = Dock
        // 下方像素没变，直接跳过零开销；画面一动（滚动/动画/切页）
        // 计数立刻变，下一快泵拍（25ms 内）就采，只采 Dock 条带
        // 小图（四分之一分辨率、裁剪剔除条带外子节点），位置仍是
        // 正下方原位。Surface 类不触发重绘的内容靠 600ms 心跳兜底。
        // 首帧/无帧恒采，帧间保留上一帧不黑不直透。
        // 背压（日志13:55单帧42-47ms、帧率掉到15fps）：单帧耗时
        // 超过节拍就拉长间隔，宁可玻璃慢半拍不许采样拖卡宿主。
        long minInterval = Math.max(25L,
                Math.min(80L, lastCouponCostMs * 3L / 2L));
        if (now - lastCouponAt < minInterval) return;
        int drawnNow = drawCount.get();
        // 自激真断掉：通知玻璃重绘后整窗计数必涨一格，旧门控
        // 下一泵必然再采一帧、约一半是同帧白采。记录通知时计数，
        // 只涨了自家这一格不算宿主画面变了。
        if (uiValid && !force && drawnNow <= lastCouponDrawCount + 1
                && now - lastCouponOkAt < 600L) {
            couponSkippedUnchanged++;
            return;
        }
        lastCouponAt = now;
        // 采样源改内容根视图（android.R.id.content）手动 draw：只采它
        // 自己的层，正下方领券内容原位进玻璃，Dock 玻璃是 decor 的
        // 兄弟节点不在这棵树里，不回授、不用镜像填充。上一版窗口直采
        // 把玻璃自己拍进来、玻璃区靠上下翻折镜像填，用户真机指出采的
        // 不是正下方那块（2026-12-19）。内容根采不到（连败 3 次）才
        // 回落窗口直采+镜像，保底有模糊。
        Rect src = new Rect(region);
        Rect contentSrc = null;
        View croot = content;
        if (couponContentFails < 3 && croot != null && croot.isAttachedToWindow()
                && croot.getWidth() > 0 && croot.getHeight() > 0) {
            int[] cl = new int[2];
            croot.getLocationInWindow(cl);
            Rect inter = new Rect(region);
            if (inter.intersect(cl[0], cl[1],
                    cl[0] + croot.getWidth(), cl[1] + croot.getHeight())
                    && inter.width() >= region.width() * 0.9f
                    && inter.height() >= region.height() * 0.7f) {
                contentSrc = new Rect(inter);
                contentSrc.offset(-cl[0], -cl[1]);
                src = inter;
            }
        }
        final boolean useContent = contentSrc != null;
        final Rect srcInRegion = new Rect(src);
        srcInRegion.offset(-region.left, -region.top);
        if (useContent) src = contentSrc;
        if (src.width() < 8 || src.height() < 8) return;
        // 领券采样四分之一分辨率：半分辨率 640x234 同步 draw +
        // 三张位图合成仍占主线程；玻璃后面还要 blur8 模糊，
        // 320x117 足够且不直透清晰画面。离开领券常规采集按尺寸
        // 不符自动重建。
        // 六分之一分辨率（旧四分之一320x117软件重画RN树越采越贵；
        // 玻璃后还有blur8，213x78足够不直透）。只领券这一路。
        int sw = Math.max(8, Math.round(region.width() / 6f));
        int sh = Math.max(8, Math.round(region.height() / 6f));
        int dw = Math.max(8, Math.round(src.width() / 6f));
        int dh = Math.max(8, Math.round(src.height() / 6f));
        try {
            if (ui == null || ui.isRecycled() || ui.getWidth() != sw || ui.getHeight() != sh) {
                releaseBitmaps();
                ui = Bitmap.createBitmap(sw, sh, Bitmap.Config.ARGB_8888);
                vid = Bitmap.createBitmap(sw, sh, Bitmap.Config.ARGB_8888);
                out = Bitmap.createBitmap(sw, sh, Bitmap.Config.ARGB_8888);
                uiValid = false;
            }
            if (couponBmp == null || couponBmp.isRecycled()
                    || couponBmp.getWidth() != dw
                    || couponBmp.getHeight() != dh) {
                couponBmp = Bitmap.createBitmap(dw, dh,
                        Bitmap.Config.ARGB_8888);
            }
        } catch (Throwable t) {
            Glass.warnOnce("coupon-bitmap", "领券直采位图建不起来: " + t);
            return;
        }
        final Bitmap dest = couponBmp;
        couponInflight = true;
        couponInflightSince = now;
        try {
            final PixelCopy.OnPixelCopyFinishedListener couponListener =
                    new PixelCopy.OnPixelCopyFinishedListener() {
                        @Override
                        public void onPixelCopyFinished(int result) {
                            couponInflight = false;
                            if (!couponCapture) return;
                            if (result == PixelCopy.SUCCESS) {
                                couponFails = 0;
                                if (useContent) couponContentFails = 0;
                                try {
                                    Canvas uc = new Canvas(ui);
                                    uc.drawColor(0, PorterDuff.Mode.CLEAR);
                                    if (useContent) {
                                        // 内容根原位像素按采样区坐标落位，
                                        // 玻璃正下方就是这块，不镜像。
                                        float kx = ui.getWidth() / (float) region.width();
                                        float ky = ui.getHeight() / (float) region.height();
                                        uc.drawBitmap(dest, null, new Rect(
                                                Math.round(srcInRegion.left * kx),
                                                Math.round(srcInRegion.top * ky),
                                                Math.round(srcInRegion.right * kx),
                                                Math.round(srcInRegion.bottom * ky)), paint);
                                    } else {
                                    uc.drawBitmap(dest, null,
                                            new Rect(0, 0, ui.getWidth(), ui.getHeight()),
                                            paint);
                                    }
                                    // 玻璃自身矩形镜像填充：窗口直采把
                                    // 玻璃自己也拍进来了，直接用是回授
                                    // 重影；挖空则是透明透清晰没模糊
                                    // （用户报的透明采样）。上半翻折
                                    // 玻璃上方真实内容、下半翻折下方
                                    // 真实内容，边缘连续、整块不透明，
                                    // 玻璃模糊糊的是这块镜像内容。
                                    if (!useContent && !couponGlass.isEmpty()) {
                                        float kx = ui.getWidth() / (float) region.width();
                                        float ky = ui.getHeight() / (float) region.height();
                                        float gx0 = (couponGlass.left - region.left) * kx;
                                        float gy0 = (couponGlass.top - region.top) * ky;
                                        float gx1 = (couponGlass.right - region.left) * kx;
                                        float gy1 = (couponGlass.bottom - region.top) * ky;
                                        float mid = (gy0 + gy1) / 2f;
                                        Rect full = new Rect(0, 0,
                                                ui.getWidth(), ui.getHeight());
                                        uc.save();
                                        uc.clipRect(gx0, gy0, gx1, mid);
                                        uc.translate(0f, 2f * gy0);
                                        uc.scale(1f, -1f);
                                        uc.drawBitmap(dest, null, full, paint);
                                        uc.restore();
                                        uc.save();
                                        uc.clipRect(gx0, mid, gx1, gy1);
                                        uc.translate(0f, 2f * gy1);
                                        uc.scale(1f, -1f);
                                        uc.drawBitmap(dest, null, full, paint);
                                        uc.restore();
                                    }
                                    boolean hadValid = uiValid;
                                    uiValid = true;
                                    force = false;
                                    lastCouponDrawCount = drawCount.get();
                                    lastCouponOkAt = SystemClock.uptimeMillis();
                                    lastUiDrawAt = lastCouponOkAt;
                                    compose();
                                    note = useContent ? "领券内容根直采 ok 正下方原位" : "领券窗口直采 ok 原位镜像填充";
                                    if (!couponLoggedOk) {
                                        couponLoggedOk = true;
                                        Glass.log("Dock:拼多多领券采样首帧（" + (useContent ? "内容根正下方" : "窗口镜像") + " 原位"
                                                + " alpha=" + meanAlpha + " luma=" + meanLuma
                                                + " 方差=" + meanVariance + "）");
                                    }
                                    logCaptureState(SystemClock.uptimeMillis());
                                    // 防自激：preDraw 计数是整棵树共用的，
                                    // 玻璃自己重绘也涨计数——采一帧通知
                                    // 玻璃重绘、计数变、下一泵又采，静态
                                    // 领券页也 25ms 恒采拖卡。帧签名与
                                    // 上一帧相同就不通知重绘：自激最多
                                    // 多采一帧就停，宿主画面真变时签名
                                    // 必变、照常通知，及时性不降。
                                    long frameSig = couponFrameSig(ui);
                                    if (hadValid && frameSig == lastCouponSig) {
                                        couponSkippedSameFrame++;
                                    } else {
                                        lastCouponSig = frameSig;
                                        notifyFrame();
                                    }
                                    long costMs = SystemClock.uptimeMillis() - now;
                                    lastCouponCostMs = costMs;
                                    couponDiagFrames++;
                                    couponDiagCostSum += costMs;
                                    if (costMs > couponDiagCostMax) couponDiagCostMax = costMs;
                                    if (couponDiagWindowAt == 0L) couponDiagWindowAt = now;
                                    if (couponDiagFrames >= 20) {
                                        long span = Math.max(1L, SystemClock.uptimeMillis() - couponDiagWindowAt);
                                        Glass.log("Dock:拼多多领券采样诊断 帧=" + couponDiagFrames
                                                + " 约" + Math.round(couponDiagFrames * 1000f / span) + "fps"
                                                + " 单帧耗时均=" + (couponDiagCostSum / couponDiagFrames)
                                                + "ms 峰=" + couponDiagCostMax + "ms"
                                                + " 尺寸=" + ui.getWidth() + "x" + ui.getHeight()
                                                + " 节流=25ms脏区门控 跳过未变=" + couponSkippedUnchanged
                                                + " 同帧跳过通知=" + couponSkippedSameFrame);
                                        couponDiagFrames = 0;
                                        couponDiagCostSum = 0L;
                                        couponDiagCostMax = 0L;
                                        couponDiagWindowAt = 0L;
                                        couponSkippedUnchanged = 0;
                                        couponSkippedSameFrame = 0;
                                    }
                                } catch (Throwable t) {
                                    Glass.warnOnce("coupon-compose",
                                            "领券直采合成失败: " + t);
                                }
                            } else if (useContent && ++couponContentFails < 3) {
                                // 内容根这条路先重试，连败 3 次回落窗口镜像。
                            } else if (++couponFails == 1 || couponFails == 30) {
                                Glass.warn("Dock:拼多多领券窗口直采失败 code=" + result
                                        + " 连败=" + couponFails
                                        + "（玻璃暂用上一帧/主色垫底）");
                            }
                        }
                    };
            if (useContent) {
                // PixelCopy 没有 View 重载（CI 编译实锤），手动把内容根
                // 画进 dest：只画它自己的树，Dock 玻璃不在树里不回授。
                Canvas dc = new Canvas(dest);
                dc.drawColor(0, PorterDuff.Mode.CLEAR);
                dc.scale(dest.getWidth() / (float) src.width(),
                        dest.getHeight() / (float) src.height());
                // 只画采样条带：不裁剪时整棵 RN 树每采一帧全遍历，
                // 主线程被采样占住、画面本身也跟着迟。裁到 src 后
                // 条带外子节点快速剔除。
                dc.clipRect(0, 0, src.width(), src.height());
                dc.translate(-src.left, -src.top);
                croot.draw(dc);
                couponListener.onPixelCopyFinished(PixelCopy.SUCCESS);
            } else {
                PixelCopy.request(couponWindow, src, dest, couponListener, main);
            }
        } catch (Throwable t) {
            couponInflight = false;
            if (useContent) couponContentFails++;
            if (++couponFails == 1) {
                Glass.warn("Dock:拼多多领券窗口直采起不来: " + t);
            }
        }
    }

    public void setVideoSampler(PddVideoSampler s, Activity act) {
        sampler = s;
        samplerAct = act;
    }

    public void setVideoSamplingBlocked(boolean blocked) {
        samplerBlocked = blocked;
    }

    public boolean hasSampler() { return sampler != null; }

    /** TextureView 实时路（宿主能力位 textureLiveBackdrop）：painter 画树
     *  实时带视频纹理，位图只垫底；泵也不再等 200ms 轮询，自驱 40ms
     *  一泵（日志判读：IG 已切 TextureView，但位图合成优先于 painter，
     *  pump 又只在 tick 里调，玻璃背景只有 5fps，用户报采样延迟）。 */
    private boolean textureLive;
    /** 抓帧位图宿主的自驱快泵（能力位 fastBackdropPump）：同 40ms 节拍，
     *  但每泵先过 policy 门（needsBackdropPump），采样页外不泵。 */
    private boolean fastPumpEnabled;
    private java.util.function.BooleanSupplier fastPumpGate;
    private final Runnable fastPump = new Runnable() {
        @Override public void run() {
            if (!textureLive && !fastPumpEnabled) return;
            long t0 = SystemClock.uptimeMillis();
            if (liveActive && (fastPumpGate == null
                    || fastPumpGate.getAsBoolean())) pump();
            // 固定节拍：旧写法泵完再等 25ms，单泵耗时全叠进间隔
            // （领券内容根 draw 几十毫秒时实际只有十几 fps）。
            long spent = SystemClock.uptimeMillis() - t0;
            main.postDelayed(this, Math.max(0L, 25L - spent));
        }
    };

    public void setTextureLive(boolean value) {
        if (textureLive == value) return;
        textureLive = value;
        main.removeCallbacks(fastPump);
        if (value || fastPumpEnabled) main.post(fastPump);
    }

    public void setFastPump(boolean enabled,
                            java.util.function.BooleanSupplier gate) {
        fastPumpEnabled = enabled;
        fastPumpGate = gate;
        main.removeCallbacks(fastPump);
        if (enabled || textureLive) main.post(fastPump);
    }

    public boolean textureLive() { return textureLive; }

    /** 采样区里有没有活着的 TextureView 视频层（painter 能实时带出）。 */
    public boolean hasTextureVideoLayer() {
        for (Layer l : layers) {
            View v = l.view;
            if (v instanceof TextureView && v.isAttachedToWindow() && v.isShown()
                    && v.getWidth() > 16 && v.getHeight() > 16
                    && !l.dst.isEmpty()) return true;
        }
        return false;
    }

    /** 采样区里有没有 SurfaceView 视频层（painter 画它只会得到黑块，
     *  停采兜底只该针对它；TextureView 层 painter 能实时带出纹理，
     *  翻页瞬间层还没认到时停采只会让收起圆/竖条一起没画面）。 */
    public boolean hasSurfaceVideoLayer() {
        for (Layer l : layers) {
            View v = l.view;
            if (v instanceof SurfaceView && v.isAttachedToWindow() && v.isShown()
                    && v.getWidth() > 16 && v.getHeight() > 16
                    && !l.dst.isEmpty()) return true;
        }
        return false;
    }


    /** 视频面盖住采样区的比例（0~1）。只盖一部分时（信息流左视频右图片），
     *  位图优先会让视频块有模糊、图片块因软件画树缺硬件图片而透明透出
     *  原图，中间一道竖分界、视频块像发白补丁（用户 2026-12-18 截图）。
     *  部分覆盖改走 painter+位图垫底同一图层，整条 Dock 统一模糊。 */
    public float videoCoverage() {
        if (region.isEmpty()) return 0f;
        long covered = 0L;
        for (Layer l : layers) {
            View v = l.view;
            if (v == null || !v.isAttachedToWindow() || !v.isShown()
                    || v.getWidth() <= 16 || v.getHeight() <= 16) continue;
            int[] loc = new int[2];
            v.getLocationInWindow(loc);
            Rect inter = new Rect();
            if (inter.setIntersect(new Rect(loc[0], loc[1],
                    loc[0] + v.getWidth(), loc[1] + v.getHeight()), region)) {
                covered += (long) inter.width() * inter.height();
            }
        }
        float total = (float) region.width() * region.height();
        return total <= 0f ? 0f : Math.min(1f, covered / total);
    }

    /** 采样区内 SurfaceView 视频面的窗口矩形。painter 画树时挖掉这些区，
     *  让垫底位图里的真视频帧透出来，不被视频面背后的暗容器盖成补丁。 */
    public java.util.List<Rect> surfaceWindowRects() {
        java.util.List<Rect> outRects = new java.util.ArrayList<Rect>();
        for (Layer l : layers) {
            View v = l.view;
            if (!(v instanceof SurfaceView) || !v.isAttachedToWindow()
                    || !v.isShown() || v.getWidth() <= 16 || v.getHeight() <= 16) continue;
            int[] loc = new int[2];
            v.getLocationInWindow(loc);
            Rect inter = new Rect();
            if (inter.setIntersect(new Rect(loc[0], loc[1],
                    loc[0] + v.getWidth(), loc[1] + v.getHeight()), region)) {
                outRects.add(inter);
            }
        }
        return outRects;
    }

    private boolean samplerFresh() {
        return !samplerBlocked && samplerFrame != null && !samplerFrame.isRecycled()
                && SystemClock.uptimeMillis() - samplerStamp <= FRAME_GRACE_MS;
    }

    /** 采样帧龄（诊断日志用）：帧=false 时看是刚过期还是早就没帧。 */
    private long samplerAgeMs() {
        if (samplerFrame == null || samplerStamp <= 0) return -1L;
        return SystemClock.uptimeMillis() - samplerStamp;
    }
    private final Rect region = new Rect();
    private Bitmap ui;
    private Bitmap vid;
    private Bitmap out;

    private final List<Layer> layers = new ArrayList<Layer>();
    private long lastScan;
    private boolean layersScanned;
    /** 同一时刻只允许一个 PixelCopy 在飞：30fps 叠多层视频层会堆几十个请求，
     *  渲染线程被压住之后宿主会直接崩，这里统一收口。 */
    private int inflight;
    private long inflightSeq;
    private long inflightSince;
    private long lastRequestAt;
    private long frameStamp;
    private int lastLoggedLayerCount = -1;
    private int meanAlpha;
    private int meanLuma = 255;
    /** 这一帧的亮度方差：接近 0 就是"一整块纯色"，玻璃后面没有可折的东西。 */
    private int meanVariance;
    /**
     * 取景自动上移。
     *
     * 淘宝购物车 / 得物「我」/ 小红书「我」这些页面，胶囊正对着的那一条本身就是一块
     * 纯色（页面内容到那里就结束了），采回来是一张没有任何细节的纯色图，玻璃看起来
     * 就是"没采到背景"。这里在「连续若干帧都是纯色」时把取景往上挪一个胶囊高度
     * （那里才是真实内容），挪上去还是纯色就放弃，不再来回折腾。
     */
    private int autoShift;
    /**
     * 允不允许「纯色就上移取景」。
     *
     * 这套机制是按「一条横胶囊」设计的：上移一个胶囊高度，画面还能对上。
     * 扇形 Dock 的采样区是一整块方形、球散在上方，挪上去就整块错位了 ——
     * 所以扇形那条路上把它关掉。默认 true，其它宿主行为一点不变。
     */
    private boolean shiftEnabled = true;
    /** 上移了几级（1..3）：一级不够就再往上找，最多三级。 */
    private int autoShiftStep;
    private boolean autoShiftDone;
    private int flatFrames;
    private int shiftedFrames;
    /**
     * 内容树的主色。
     *
     * 抖音的视频是 SurfaceView，画面受保护时 PixelCopy 直接失败（日志里的 code=1），
     * 内容树把视频那一块挖空之后，合成出来的图 alpha 只有 70 多、luma≈0 —— 玻璃后面
     * 就是一块死黑。这张图从内容树本身取平均色，只在「确实没有任何可用视频帧」时垫底，
     * 让玻璃透出界面自身的颜色，而不是黑。开关：设置里的「视频背景兜底」。
     */
    private int uiTint = 0xFF16171B;
    /** 当前这一帧的采样指纹：像素没变就别再往玻璃层推，省一次拷贝也省一次重绘。 */
    private long frameSignature;
    private long lastNotifiedSignature;
    private boolean notified;
    private String note = "未采集";

    /** 0.1.89：给拼多多的探针用 —— 采到没有、亮度多少、上移了几级。 */
    public String stateNote() {
        return (hasFrame() ? "有帧" : "无帧") + " 亮度=" + meanLuma
                + " 上移=" + autoShift + (autoShiftDone ? "(已放弃)" : "")
                + " 说明=" + note;
    }
    private String lastDiagnostic = "";
    private long lastDiagnosticAt;

    /** 宿主这一页重绘了多少次：没重绘就说明画面没变，不用再画一遍树。 */
    private final java.util.concurrent.atomic.AtomicInteger drawCount =
            new java.util.concurrent.atomic.AtomicInteger();
    private int lastPumpedDrawCount = -1;
    private long lastUiAt;
    private long lastUiDrawAt;
    private boolean force;
    private boolean uiValid;
    private android.view.ViewTreeObserver registeredVto;
    private final android.view.ViewTreeObserver.OnPreDrawListener preDrawListener =
            new android.view.ViewTreeObserver.OnPreDrawListener() {
                @Override
                public boolean onPreDraw() {
                    drawCount.incrementAndGet();
                    return true;
                }
            };

    public PddBackdrop() {
        clear.setXfermode(new android.graphics.PorterDuffXfermode(PorterDuff.Mode.CLEAR));
    }

    /** 模糊全部由 Miuix 的 GPU 着色器完成，这里只需要决定采样分辨率。 */
    public void setSampleScale() {
        downscaleFactor = android.os.Build.VERSION.SDK_INT >= 33 ? 1f : 4f;
    }

    public float downscaleFactor() {
        return downscaleFactor;
    }

    // ------------------------------------------------------------------ 窗口直采
    //
    // 微信这边不需要"画内容树"：那套是为抖音视频页写的，代价是把整棵视图树按 10fps
    // 软件重画一遍，滚动时不跟手、看起来就是一张静态图。
    // 这里直接对窗口做 PixelCopy，只抓 Dock 那一条 —— 拿到的就是屏幕合成之后
    // 的真画面（含图片、视频、滚动的列表），一帧的代价只有一条窄图的拷贝。

    /** 30fps：再高对玻璃后面的模糊没有意义，还白烧电。 */
    private static final long LIVE_INTERVAL_MS = 33L;
    /** 连续失败多少次就退回"画内容树"的老路子。 */
    private static final int LIVE_FAIL_LIMIT = 30;

    private android.view.Window window;
    private boolean liveActive;
    private int liveFails;
    private final Rect liveSrc = new Rect();

    private final Runnable liveTick = new Runnable() {
        @Override
        public void run() {
            if (!liveActive || window == null) return;
            captureLive();
            main.postDelayed(this, LIVE_INTERVAL_MS);
        }
    };

    /** 换用窗口直采。传 null 就退回画内容树。 */
    public void setWindow(android.view.Window w) {
        if (window == w) return;
        window = w;
        liveFails = 0;
        if (window == null) {
            main.removeCallbacks(liveTick);
            liveActive = false;
        } else if (liveActive) {
            // 0.1.94：已经 active 的情况下补一个窗口，原来不会重新启动 liveTick
            // （setActive 是幂等的，第二次调用直接 return）—— 结果就是「设了窗口但没人采」。
            main.removeCallbacks(liveTick);
            main.post(liveTick);
        }
        force = true;
    }

    /** Dock 显示 / 收起：收起时停掉采样，省电也省帧。 */
    public void setActive(boolean active) {
        if (liveActive == active) return;
        liveActive = active;
        main.removeCallbacks(liveTick);
        if (active && window != null) main.post(liveTick);
    }

    private void captureLive() {
        if (window == null || region.isEmpty()) return;
        if (inflight > 0
                && SystemClock.uptimeMillis() - inflightSince > 600L) {
            inflight = 0;
            inflightSeq++;
            for (Layer o : layers) o.pending = false;
        }
        if (inflight > 0) return;
        int sw = region.width();
        int sh = region.height();
        if (sw < 8 || sh < 8) return;
        try {
            if (ui == null || ui.isRecycled()
                    || ui.getWidth() != sw || ui.getHeight() != sh) {
                releaseBitmaps();
                ui = Bitmap.createBitmap(sw, sh, Bitmap.Config.ARGB_8888);
                vid = Bitmap.createBitmap(sw, sh, Bitmap.Config.ARGB_8888);
                out = Bitmap.createBitmap(sw, sh, Bitmap.Config.ARGB_8888);
                uiValid = false;
            }
        } catch (Throwable t) {
            Glass.warnOnce("live-bitmap", "直采位图建不起来: " + t);
            window = null;
            return;
        }
        final Bitmap dest = ui;
        final Rect src = new Rect(region);
        int up = Math.max(0, autoShift);
        if (up > 0) {
            src.offset(0, -up);
            if (src.top < 0) src.offset(0, -src.top);
        }
        liveSrc.set(src);
        inflight++;
        inflightSince = SystemClock.uptimeMillis();
        final long liveSeq = ++inflightSeq;
        try {
            android.view.PixelCopy.request(window, src, dest,
                    new android.view.PixelCopy.OnPixelCopyFinishedListener() {
                        @Override
                        public void onPixelCopyFinished(int result) {
                            if (liveSeq == inflightSeq && inflight > 0) inflight--;
                            if (!liveActive) return;
                            if (result == android.view.PixelCopy.SUCCESS) {
                                liveFails = 0;
                                uiValid = true;
                                try {
                                    compose();
                                    noteFrameFlatness();
                                    notifyFrame();
                                    note = "live ok";
                                } catch (Throwable t) {
                                    Glass.warnOnce("live-compose", "直采合成失败: " + t);
                                }
                            } else if (++liveFails > LIVE_FAIL_LIMIT) {
                                Glass.warn("窗口直采连续失败（" + result
                                        + "），退回画内容树");
                                window = null;
                                main.removeCallbacks(liveTick);
                                force = true;
                            }
                        }
                    }, main);
        } catch (Throwable t) {
            inflight--;
            if (++liveFails > LIVE_FAIL_LIMIT) {
                window = null;
                Glass.warnOnce("live-fail", "窗口直采起不来，退回画内容树: " + t);
            }
        }
    }

    public void setContent(View v) {
        if (v == content) return;
        detachPreDraw();
        content = v;
        samplerFrame = null;
        samplerStamp = 0;
        releaseLayers();
        releaseBitmaps();
        uiValid = false;
        force = true;
        attachPreDraw();
        note = "换采集根";
    }

    /**
     * 不属于「玻璃后面的画面」的视图：抖音原生底栏。
     *
     * 正常情况下它已经被隐藏了，这里只是兜一层：万一宿主又把它设回可见，
     * 宁可这一帧不画树，也不能把一条原生底栏画进玻璃里。
     */
    public void setExcluded(View v) {
        excluded = v;
    }

    public View content() {
        return content;
    }

    /** 采集区域（窗口坐标，px） */
    public void setRegion(Rect r) {
        if (r == null || r.isEmpty()) return;
        if (r.equals(region)) return;
        // 0.1.90（日志：`采样=无帧 … 说明=换区域 1280x468` 与 `1280x429` 交替）：
        // 采样区每拍差个几十像素就当成「换区域」，一换就 releaseBitmaps + force，
        // 位图永远重建、永远采不满一帧 —— 玻璃于是画自己的回退色（纯白），
        // 用户看到的「底色」就是那块回退面板。
        // 这里给个容差：位置差 < 3px、尺寸差 < 8px 一律当作没变，不重置、不强采。
        int dx = Math.abs(r.left - region.left);
        int dy = Math.abs(r.top - region.top);
        int dw = Math.abs(r.width() - region.width());
        int dh = Math.abs(r.height() - region.height());
        if (!region.isEmpty() && dx < 3 && dy < 3 && dw < 8 && dh < 8) return;
        // 0.1.92：只差底边、而且差得不多（< 60px）时钉住上一次的值。
        // 日志里 468 ↔ 429 就是底边在跳（`min(overlayHeight, top+pill+pad)` 两头取到不同值）——
        // 宽度没变、只有高度差 39px 的这种，一律沿用旧底边，采样区就稳了。
        if (!region.isEmpty() && dx < 3 && dw < 8 && dh > 0 && dh < 60) return;
        boolean sizeChanged = dw > 0 || dh > 0;
        region.set(r);
        // 0.1.92（日志：采样区 468 ↔ 429 来回跳 39px）：原来这里一变化就 releaseBitmaps +
        // uiValid=false，等于把已经采到的那一帧扔掉 —— 玻璃当场变「无帧」，画回退白，
        // 然后下一次采样又被打断，永远补不回来。
        // 位图不在这里动：capture() 自己会按新尺寸重建（它本来就有 size 检查）。
        // 这里只失效一次重采标记，旧帧继续用，直到新帧出来为止。
        if (sizeChanged) {
            force = true;
            // 区域尺寸变（收起/展开/几何抖动）不清采样帧：compose 把旧帧
            // 缩放到新区域垫着，新尺寸帧下一轮采样到即替换。清掉等于
            // 每次形态变化采样必断一截，玻璃回退透出画面没模糊。
        }
        // 换了页面 / 换了位置：自动上移那套重新判断一次。
        autoShift = 0;
        autoShiftStep = 0;
        autoShiftDone = false;
        flatFrames = 0;
        shiftedFrames = 0;
        force = true;
        note = "换区域 " + r.width() + "x" + r.height();
    }

    /** 纯色上移取景：扇形 Dock 关掉（整块方形区域挪上去就对不上了）。 */
    public void setShiftEnabled(boolean value) {
        if (shiftEnabled == value) return;
        shiftEnabled = value;
        if (!value) {
            autoShift = 0;
            autoShiftStep = 0;
            flatFrames = 0;
            shiftedFrames = 0;
        }
    }

    public Rect region() {
        return region;
    }

    public Bitmap bitmap() {
        if (out == null || out.isRecycled()) return null;
        if (meanAlpha < 8 && !hasVideo()) return null;
        return out;
    }

    /** 抽 8x8 个点估「有多少像素是不透明的」（0-100）。抓取失败的帧是全透明的。 */
    private static int quickOpaque(Bitmap b) {
        if (b == null || b.isRecycled()) return 0;
        int w = b.getWidth();
        int h = b.getHeight();
        if (w <= 0 || h <= 0) return 0;
        int solid = 0;
        int count = 0;
        int stepX = Math.max(1, w / 8);
        int stepY = Math.max(1, h / 8);
        for (int y = 0; y < h; y += stepY) {
            for (int x = 0; x < w; x += stepX) {
                if (((b.getPixel(x, y) >>> 24) & 0xFF) >= 64) solid++;
                count++;
            }
        }
        return count == 0 ? 0 : solid * 100 / count;
    }

    /** 快速估一张图黑不黑（抽 8x8 个点，别用 getPixels 整张读）。 */
    private static int quickLuma(Bitmap b) {
        if (b == null || b.isRecycled()) return 0;
        int w = b.getWidth();
        int h = b.getHeight();
        if (w <= 0 || h <= 0) return 0;
        long sum = 0;
        int count = 0;
        int stepX = Math.max(1, w / 8);
        int stepY = Math.max(1, h / 8);
        for (int y = 0; y < h; y += stepY) {
            for (int x = 0; x < w; x += stepX) {
                int p = b.getPixel(x, y);
                sum += ((p >> 16 & 0xFF) * 299 + (p >> 8 & 0xFF) * 587 + (p & 0xFF) * 114) / 1000;
                count++;
            }
        }
        return count == 0 ? 0 : (int) (sum / count);
    }

    /** 有没有正在播放的视频层（SurfaceView / TextureView 都算）。 */
    private boolean hasLiveVideoLayer() {
        for (Layer l : layers) {
            View v = l.view;
            if (v != null && v.isAttachedToWindow() && v.isShown()
                    && v.getWidth() > 16 && v.getHeight() > 16) return true;
        }
        return false;
    }

    private boolean hasVideo() {
        for (Layer l : layers) {
            if (l.usable && l.valid) return true;
        }
        return false;
    }

    /** 有没有一帧可用的画面（没有就别指望玻璃透出东西来） */
    public boolean hasFrame() {
        return bitmap() != null;
    }

    int luma() { return meanLuma; }

    /**
     * 这一帧采出来是不是整片发黑。
     *
     * 有视频层帧时不判黑（暗场视频属于画面内容）；只有在视频层也没有、采样又几乎全黑时，
     * 才说明底下根本没画出东西，这时候把背景图丢掉，玻璃只保留自己的模糊。
     */
    public boolean looksBlack() {
        if (meanLuma >= 12) return false;
        // 整片黑：只有在「有视频层但采不到」的时候才认定是采样失败，玻璃改用半透明回退。
        // 纯粹的暗色页面照旧用真实画面，不会被误判。
        for (Layer l : layers) {
            if (!l.usable) return true;
        }
        return false;
    }

    /**
     * 有没有「视频层，但一帧都没抓到」（0.2.1）。
     *
     * 抖音这类宿主：窗口直采 / PixelCopy 拿到的是一张发暗的整屏图，视频本身抓不到
     * （日志里那句「抓视频画面失败 code=1」）。这种帧画到玻璃里就是一块黑 ——
     * 用户报的「抖音黑屏」有一半是它。检测到这条就干脆不用这张图，玻璃只留材质。
     */
    public boolean videoOnlyWithoutFrame() {
        if (samplerFresh()) return false;
        if (layers.isEmpty()) return false;
        return !hasFrameLayer();
    }

    private boolean hasFrameLayer() {
        for (Layer l : layers) {
            if (l.usable && l.valid && l.frame != null && !l.frame.isRecycled()) return true;
        }
        return false;
    }

    public long frameStamp() {
        return frameStamp;
    }

    public String desc() {
        return note + " · " + region.width() + "x" + region.height()
                + " · 视频层 " + layers.size()
                + " · alpha " + meanAlpha + " · luma " + meanLuma
                + (autoShift > 0 ? " · 取景上移 " + autoShift : "")
                + (sampler != null ? " · 采样帧龄 " + samplerAgeMs() + "ms" : "");
    }

    public void setOnFrame(Runnable r) {
        onFrame = r;
    }

    private Runnable onFrame;

    // ------------------------------------------------------------------ 泵

    /**
     * 外部按帧（DockController 的可见性轮询）调。
     *
     * 只在「宿主重绘过」或者「区域/采集根换过」的时候才真的重画，
     * 静态页面（比如个人页）不会每秒画十遍树。
     */
    public void pump() {
        if (couponCapture) {
            attachPreDraw();
            captureCouponWindow();
            return;
        }
        if (window != null) return; // 窗口直采模式：帧由 liveTick 自驱
        if (content == null || region.isEmpty()) return;
        attachPreDraw();
        int drawn = drawCount.get();
        boolean changed = drawn != lastPumpedDrawCount;
        // 0.1.91：还没采到过帧就必须采一次。静态页面不重绘，drawCount 不变，
        // 光靠「变化检测」会一直不采 —— 日志里 `采样=无帧` 从头挂到尾就是这个。
        if (!hasFrame()) changed = true;
        // 播放中的视频层不会让 View 树重绘，只看「重绘次数」的话画面会冻在第一帧，
        // 玻璃里就是一张不动的旧截图。有活着的视频层时按固定节奏重新抓。
        boolean videoHost = textureLive || fastPumpEnabled;
        boolean hasLive = hasLiveVideoLayer() || sampler != null;
        // 视频宿主但还没采到可用帧（层没认到/帧全失效）：树不重绘也不能停泵，
        // 停了就永远等不到重扫 —— 日志里「未发现视频层」能挂好几秒就是它。
        boolean live = hasLive || (videoHost && !hasUsableVideoFrame());
        if (!changed && !force && !live) return;
        long now = SystemClock.uptimeMillis();
        long gap = hasLive
                ? ((textureLive || fastPumpEnabled) ? 25L : UI_GAP_MS)
                : (videoHost ? 120L : UI_GAP_MS);
        if (now - lastUiAt < gap) return;
        lastUiAt = now;
        lastPumpedDrawCount = drawn;
        force = false;
        capture();
    }

    // ------------------------------------------------------------------ 采集

    /** 重采一帧：内容树 + 视频层。开销按区域算，别每帧都调（走 pump）。 */
    public boolean capture() {
        View c = content;
        if (c == null || region.isEmpty()) {
            note = "没根视图或没区域";
            return false;
        }
        int w = c.getWidth();
        int h = c.getHeight();
        if (w < 16 || h < 16 || !c.isShown()) {
            note = "根视图 " + w + "x" + h;
            return false;
        }

        int sw = Math.max(8, Math.round(region.width() / downscaleFactor));
        int sh = Math.max(8, Math.round(region.height() / downscaleFactor));
        float kx = sw / (float) region.width();
        float ky = sh / (float) region.height();

        try {
            if (ui == null || ui.isRecycled()
                    || ui.getWidth() != sw || ui.getHeight() != sh) {
                releaseBitmaps();
                ui = Bitmap.createBitmap(sw, sh, Bitmap.Config.ARGB_8888);
                vid = Bitmap.createBitmap(sw, sh, Bitmap.Config.ARGB_8888);
                out = Bitmap.createBitmap(sw, sh, Bitmap.Config.ARGB_8888);
                uiValid = false;
            }
        } catch (Throwable t) {
            Glass.error("建背景位图", t);
            releaseBitmaps();
            return false;
        }

        long now = SystemClock.uptimeMillis();
        long rescanGap = (layers.isEmpty() || !hasUsableVideoFrame())
                ? RESCAN_UNHEALTHY_MS : RESCAN_MS;
        if (now - lastScan > rescanGap) {
            rescanLayers(c, now);
        }

        // 1. 先算视频层落在哪
        for (Layer l : layers) {
            updateDst(l, c, kx, ky);
        }

        // 2. 内容树。视频已经把这一条铺满的时候就不用画树了 ——
        //    抖音首页每 1.2 秒重画一遍整棵信息流，卡顿就是这么来的
        boolean covered = videoCoversAll(sw, sh);
        // excluded 是玻璃层（DecorView 子节点、content 的兄弟）时不在内容树里，
        // 画树不会把玻璃画进去，不能因此整棵跳过 —— 以前 skipTree 恒真，
        // 位图里永远没有 UI 画面，painter 静默画不出/抛错的页面就整页没模糊。
        // 只有 excluded 真在内容树内（会被画进去）才跳过；已有可用视频帧时
        // 也不画树（视频合成够用，省整树重绘）。
        boolean excludedInTree = false;
        for (View v = excluded; v != null; v = v.getParent() instanceof View
                ? (View) v.getParent() : null) {
            if (v == c) { excludedInTree = true; break; }
        }
        // 有可用视频帧时可以少画树，但 ui 层不能无限期停在旧帧：
        // 视频帧一过期，合成只剩旧 ui/透明，玻璃当场回退。1 秒刷一次树。
        boolean skipTree = (excludedInTree && excluded.isShown())
                || (hasUsableVideoFrame() && now - lastUiDrawAt < 1000L);
        if (!covered && !skipTree) {
            try {
                Canvas uc = new Canvas(ui);
                uc.drawColor(0, PorterDuff.Mode.CLEAR);
                uc.scale(kx, ky);
                int[] cl = new int[2];
                c.getLocationInWindow(cl);
                uc.translate(cl[0] - region.left, cl[1] - region.top);
                // 只画采样条带，树外子节点靠 clip 快速剔除，不整页重绘。
                uc.clipRect(0, 0, region.width(), region.height());
                c.draw(uc);
                uiValid = true;
                lastUiDrawAt = now;
            } catch (Throwable t) {
                // 宿主树里常有 SurfaceView / 硬件位图，软件画布画到一半失败是常态
                Glass.warnOnce("ui-draw", "内容树绘制中断（通常无害）: " + t);
            }
        } else if (covered) {
            try {
                Canvas uc = new Canvas(ui);
                uc.drawColor(0, PorterDuff.Mode.CLEAR);
                uiValid = true;
            } catch (Throwable ignored) {
            }
        }

        // 3. 请求新帧。采样器（SurfaceControl 通道）与层抓帧（PixelCopy/
        // TextureView）双通道并行：旧写法二选一，采样器探针认丢那一轮
        // 层抓帧根本不发，采样必断、玻璃回退没模糊。采样器已出新鲜帧时
        // 不重复抓层（省主线程拷贝），没出帧时层通道照常抓。
        if (sampler != null && !samplerBlocked && samplerAct != null) {
            try {
                Rect srcRegion = new Rect(region);
                Bitmap sf = sampler.capture(samplerAct, srcRegion);
                if (sf != null && !sf.isRecycled() && quickOpaque(sf) >= 12) {
                    samplerFrame = sf;
                    long fs = sampler.frameStamp();
                    samplerStamp = fs > 0 ? fs : SystemClock.uptimeMillis();
                }
            } catch (Throwable ignored) {
            }
        }
        if (!samplerFresh()) {
            for (Layer l : layers) {
                if (!l.pending) requestFrame(l);
            }
        }

        // 4. UI 层里视频所在的那块挖空，否则视频会被容器自己的深色底盖住 —— 就是黑块
        try {
            Canvas uc = new Canvas(ui);
            for (Layer l : layers) {
                // 有采样器真帧垫底时视频区一律挖空：UI 树里那块深色容器
                // 盖在真帧上就是灰板分层（usable 判黑降级后尤其如此）。
                if (l.dst.isEmpty() || (!l.usable && !samplerFresh())) continue;
                uc.drawRect(l.dst.left, l.dst.top, l.dst.right, l.dst.bottom, clear);
            }
        } catch (Throwable t) {
            Glass.warnOnce("ui-erase", "挖空视频区失败: " + t);
        }

        compose();
        // 0.1.93（日志：`采样=有帧 亮度=39` —— 采到了，但采的是一片深色）：
        // 「纯色就上移取景」这套以前只挂在 PixelCopy 的回调里（见 captureLive），
        // 而我们这条「画内容树」的路径根本没调它 —— 于是底栏后面是纯色时，
        // 玻璃就一直对着那块纯色，亮度永远上不去，看起来就是一条死色带。
        // 这里在每次画树采集后也判一次：连续几帧纯色就把取景上移一级（最多四级）。
        noteFrameFlatness();
        notifyFrame();
        note = "ok" + (autoShift > 0 ? " · 取景上移 " + autoShift : "");
        logCaptureState(now);
        return true;
    }

    /** 视频层是不是已经把这一条铺满了（以新鲜帧为准） */
    private boolean videoCoversAll(int sw, int sh) {
        if (layers.isEmpty()) return false;
        long now = SystemClock.uptimeMillis();
        long total = (long) sw * sh;
        long sum = 0;
        for (Layer l : layers) {
            if (!l.usable || !l.valid || l.dst.isEmpty()
                    || l.frame == null || l.frame.isRecycled()) return false;
            if (now - l.stamp > LAYER_MAX_AGE_MS) return false;
            sum += (long) l.dst.width() * l.dst.height();
        }
        return sum >= total * 0.94f;
    }

    private void logCaptureState(long now) {
        // desc() 里带着 alpha / luma 这类每帧都在变的数值，拿整串去比会变成"每帧都不一样，
        // 每帧都记一条"。这里只用结构性信息判断要不要记（有没有帧 / 尺寸 / 视频层数），
        // 具体数值放进消息里，最多 5 秒一条。
        int w = 0, h = 0;
        try {
            if (out != null) {
                w = out.getWidth();
                h = out.getHeight();
            }
        } catch (Throwable ignored) {
        }
        String key = (hasFrame() ? "frame" : "no-frame") + "|" + w + "x" + h
                + "|" + layers.size();
        if (key.equals(lastDiagnostic) && now - lastDiagnosticAt < 5000L) return;
        lastDiagnostic = key;
        lastDiagnosticAt = now;
        Glass.log("背景采样: " + (hasFrame() ? "frame" : "no-frame") + " · " + desc()
                + (layers.isEmpty() ? " · 当前只画内容树，未发现视频 Surface/Texture 层" : ""));
    }

    private void compose() {
        if (out == null || ui == null || vid == null) return;
        long now = SystemClock.uptimeMillis();
        try {
            Canvas vc = new Canvas(vid);
            vc.drawColor(0, PorterDuff.Mode.CLEAR);
            // 自带采样器的帧垫底（已按玻璃矩形对齐），再叠各层 PixelCopy 帧。
            if (samplerFresh()) {
                vc.drawBitmap(samplerFrame, null,
                        new Rect(0, 0, vid.getWidth(), vid.getHeight()), paint);
            }
            for (Layer l : layers) {
                if (!l.usable || !l.valid || l.frame == null || l.frame.isRecycled()) continue;
                if (l.dst.isEmpty()) continue;
                // 过期的视频帧直接丢：换页之后残留的那一帧就是「别的界面」的来源。
                // 层还活着（挂窗口+可见+与采样区相交）时给宽限期垫底模糊，
                // 认层/抓帧一抖不立刻掉回纯色（淘宝/番茄回退没模糊，日志
                // 17:26~17:29 层 1→0 与帧过期同拍）；层真没了照旧立刻丢。
                long age = now - l.stamp;
                if (age > LAYER_MAX_AGE_MS
                        && (age > FRAME_GRACE_MS || !layerAlive(l))) {
                    l.valid = false;
                    continue;
                }
                vc.drawBitmap(l.frame, null, l.dst, paint);
            }

            Canvas oc = new Canvas(out);
            oc.drawColor(0, PorterDuff.Mode.CLEAR);
            oc.drawBitmap(ui, 0f, 0f, paint);
            oc.drawBitmap(vid, 0f, 0f, paint);
        } catch (Throwable t) {
            Glass.error("合成背景", t);
            return;
        }

        measure();
        // 抓不到任何视频帧、合成结果又几乎透明/全黑：用内容树主色垫一层不透明底。
        // 只在「没有可用视频帧」时做，正常能抓到画面的页面完全不受影响（外观不变）。
        // 领券原位直采玻璃区镜像填充不透明，正常不会走到主色垫底；
        // 仍豁免，免得镜像填充失败那帧被主色盖成纯色块。
        if (!couponCapture && needsTint() && tintEnabled() && tintUnderlay()) {
            measure();
        }
        frameStamp = System.nanoTime();
    }

    /** 有没有一帧真正可用、且不是黑的视频画面。 */
    public boolean hasUsableVideoFrame() {
        if (samplerFresh()) return true;
        long now = SystemClock.uptimeMillis();
        for (Layer l : layers) {
            if (l.usable && l.valid && l.frame != null && !l.frame.isRecycled()
                    // 暗场视频（夜景/黑背景）也是真实画面：只要不是整帧全透明就算可用，
                    // 阈值和 noteFrameLuma 里判断「抓取失败」的阈值保持一致。
                    && (l.luma >= 14 || l.opaque >= 12)
                    && (now - l.stamp <= LAYER_MAX_AGE_MS
                            || (now - l.stamp <= FRAME_GRACE_MS
                                    && layerAlive(l)))) {
                return true;
            }
        }
        return false;
    }

    /**
     * 采样区里真有一块视频面吗。视频格判定（下标/频道探针）会误判非视频页
     * （商城/精选静态频道、格序读错），那时停采 painter 就整页没模糊；
     * 只有真有 Surface/Texture 面且抓不到帧，才需要透明兜底防黑块。
     * 还没扫过时按有面算，避免首帧 painter 把视频面画成黑块。
     */
    public boolean hasVideoSurfaceInRegion() {
        if (!layersScanned) return true;
        for (Layer l : layers) {
            View v = l.view;
            if (v != null && v.isAttachedToWindow() && v.isShown()
                    && v.getWidth() > 16 && v.getHeight() > 16
                    && !l.dst.isEmpty()) return true;
        }
        return false;
    }

    /** 该不该垫底色：没有可用视频帧，而且合成出来又透又黑。 */
    private boolean needsTint() {
        if (hasUsableVideoFrame()) return false;
        return meanAlpha < 160 || meanLuma < 18;
    }

    private boolean tintEnabled() {
        try {
            if (content == null) return true;
            return DockPrefs.videoTintFallback(content.getContext());
        } catch (Throwable t) {
            return true;
        }
    }

    /** 用内容树主色重新合成一版，返回是否真的改了。 */
    private boolean tintUnderlay() {
        if (ui == null || ui.isRecycled() || out == null || out.isRecycled()) return false;
        try {
            updateUiTint();
            Canvas oc = new Canvas(out);
            oc.drawColor(0, PorterDuff.Mode.CLEAR);
            oc.drawColor(uiTint);
            oc.drawBitmap(ui, 0f, 0f, paint);
            if (vid != null && !vid.isRecycled()) oc.drawBitmap(vid, 0f, 0f, paint);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * 从内容树那一层估一个主色（抽 10x8 个点，跳过完全透明的像素）。
     * 估不出来就沿用上一次的值，至少不是纯黑。
     */
    private void updateUiTint() {
        if (ui == null || ui.isRecycled()) return;
        try {
            int w = ui.getWidth();
            int h = ui.getHeight();
            if (w <= 0 || h <= 0) return;
            int stepX = Math.max(1, w / 10);
            int stepY = Math.max(1, h / 8);
            long r = 0, g = 0, b = 0;
            int n = 0;
            for (int y = 0; y < h; y += stepY) {
                for (int x = 0; x < w; x += stepX) {
                    int p = ui.getPixel(x, y);
                    if (((p >>> 24) & 0xFF) < 24) continue;
                    r += (p >> 16) & 0xFF;
                    g += (p >> 8) & 0xFF;
                    b += p & 0xFF;
                    n++;
                }
            }
            if (n < 4) {
                // 整棵内容树都画不出东西（淘宝购物车那种：列表挂在硬件层 / WebView 上，
                // 软件画布画下来是空的）。这时候不能再留着上一次的颜色 —— 那就是用户说的
                // 「dock 取不到背景，一块死色」。按深浅模式给一层接近页面底色的中性色，
                // 玻璃至少还是「一层磨砂」，不是一块黑板。
                boolean darkUi = false;
                try {
                    if (content != null) {
                        int mode = content.getContext().getResources().getConfiguration().uiMode
                                & android.content.res.Configuration.UI_MODE_NIGHT_MASK;
                        darkUi = mode == android.content.res.Configuration.UI_MODE_NIGHT_YES;
                    }
                } catch (Throwable ignored) {
                }
                uiTint = darkUi ? 0xFF26282D : 0xFFEFF1F5;
                return;
            }
            int cr = (int) (r / n), cg = (int) (g / n), cb = (int) (b / n);
            // 太暗的界面（纯黑视频页）抬一点亮度，别让兜底色看起来还是一块黑。
            int luma = (cr * 299 + cg * 587 + cb * 114) / 1000;
            if (luma < 30) {
                int lift = 30 - luma;
                cr = Math.min(255, cr + lift);
                cg = Math.min(255, cg + lift);
                cb = Math.min(255, cb + lift);
            }
            uiTint = 0xFF000000 | (cr << 16) | (cg << 8) | cb;
        } catch (Throwable ignored) {
        }
    }

    private void onVideoFrame() {
        compose();
        notifyFrame();
    }

    /** 有新的一帧：把图推给玻璃层。视频帧和内容树帧走同一条出口。 */
    private void notifyFrame() {
        Runnable cb = onFrame;
        if (cb == null) return;
        // 画面没变（静态页面）就不推：否则「推一帧 → 玻璃重绘 → 又触发采样」会自激成 10fps 空转。
        if (notified && frameSignature == lastNotifiedSignature) return;
        notified = true;
        lastNotifiedSignature = frameSignature;
        try {
            cb.run();
        } catch (Throwable t) {
            Glass.error("玻璃刷新", t);
        }
    }

    private void attachPreDraw() {
        View c = content;
        if (c == null) return;
        try {
            android.view.ViewTreeObserver vto = c.getViewTreeObserver();
            if (vto == registeredVto && vto.isAlive()) return;
            detachPreDraw();
            vto.addOnPreDrawListener(preDrawListener);
            registeredVto = vto;
        } catch (Throwable ignored) {
        }
    }

    private void detachPreDraw() {
        try {
            if (registeredVto != null && registeredVto.isAlive()) {
                registeredVto.removeOnPreDrawListener(preDrawListener);
            }
        } catch (Throwable ignored) {
        }
        registeredVto = null;
    }

    /**
     * 胶囊正对的那一条是不是"一整块纯色"。
     *
     * 是的话（淘宝购物车、得物「我」、小红书「我」这类页面的底边就是一片纯色），
     * 玻璃采到的图没有任何细节，看起来就是"没采到背景"。这里把取景往上挪一个
     * 胶囊高度再采；挪上去还是纯色就放弃，避免来回翻。
     */
    private void noteFrameFlatness() {
        try {
            if (!shiftEnabled) {
                flatFrames = 0;
                shiftedFrames = 0;
                return;
            }
            // 有活着的视频面/采样器时纯色是视频条带本身没采到帧，上移取景
            // 采到的还是同一条带，只会一级级空转几秒再复位、区域一变又重来
            // （日志：抖音纯色上移循环，luma 恒 39）。视频页不上移。
            if (hasVideo() || hasLiveVideoLayer() || sampler != null) {
                autoShift = 0;
                autoShiftStep = 0;
                flatFrames = 0;
                shiftedFrames = 0;
                return;
            }
            boolean flat = meanVariance <= 4 && meanAlpha >= 16;
            if (!flat) {
                flatFrames = 0;
                shiftedFrames = 0;
                return;
            }
            if (autoShift == 0) {
                if (autoShiftDone) return;
                // 0.1.54：10 帧（≈0.3s）太久。底栏那一条是宿主自己的纯色带时，
                // 这 0.3 秒里玻璃就是一块死色 —— 用户报的「底色还是没去掉」有一半是它。
                // 4 帧就够确认「这不是画面细节，是一条纯色」，立刻上移取景。
                if (++flatFrames < 4) return;
                autoShiftStep = 1;
                autoShift = Math.max(8, region.height()) * autoShiftStep;
                flatFrames = 0;
                force = true;
                Glass.log("背景采样:这条是纯色，取景上移 " + autoShift + "px 再采");
            } else if (++shiftedFrames >= 12) {
                // 还是纯色：再往上挪一级。淘宝购物车这种页面，底部那一块白得挺高，
                // 只挪一个胶囊高度还在白区里（用户说的「购物车 tab 还是采不到背景」）。
                // 最多挪三级，再多就要采到顶栏 / 状态栏了。
                if (autoShiftStep < 4 && region.top - autoShift > 0) {
                    autoShiftStep++;
                    autoShift = Math.max(8, region.height()) * autoShiftStep;
                    shiftedFrames = 0;
                    force = true;
                    Glass.log("背景采样:还是纯色，再上移一级到 " + autoShift + "px");
                } else {
                    autoShift = 0;
                    autoShiftStep = 0;
                    autoShiftDone = true;
                    flatFrames = 0;
                    shiftedFrames = 0;
                    force = true;
                    Glass.log("背景采样:上移之后还是纯色，保持原取景");
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private void measure() {
        if (out == null || out.isRecycled()) return;
        int w = out.getWidth();
        int h = out.getHeight();
        int stepX = Math.max(1, w / 20);
        int stepY = Math.max(1, h / 12);
        long alphaSum = 0L;
        long lumaSum = 0L;
        long lumaSq = 0L;
        long signature = 1125899906842597L;
        int count = 0;
        for (int y = 0; y < h; y += stepY) {
            for (int x = 0; x < w; x += stepX) {
                int pixel = out.getPixel(x, y);
                alphaSum += (pixel >>> 24) & 0xFF;
                int luma = ((pixel >> 16 & 0xFF) * 299
                        + (pixel >> 8 & 0xFF) * 587
                        + (pixel & 0xFF) * 114) / 1000;
                lumaSum += luma;
                lumaSq += (long) luma * luma;
                signature = signature * 31 + pixel;
                count++;
            }
        }
        if (count > 0) {
            meanAlpha = (int) (alphaSum / count);
            meanLuma = (int) (lumaSum / count);
            long mean = lumaSum / count;
            long var = lumaSq / count - mean * mean;
            meanVariance = (int) Math.max(0, var);
            frameSignature = signature;
        }
    }

    // ------------------------------------------------------------------ 视频层

    /** 这一层还真在屏上吗（挂窗口+可见+与采样区相交）。 */
    private boolean layerAlive(Layer l) {
        View v = l.view;
        return v != null && v.isAttachedToWindow() && v.isShown()
                && v.getWidth() > 16 && v.getHeight() > 16
                && overlapsRegion(v);
    }

    private void rescanLayers(View root, long now) {
        lastScan = now;
        layersScanned = true;
        List<View> found = new ArrayList<View>();
        collect(root, found, 0, new int[]{8000});
        // 按 View 身份保留已有 Layer（帧/usable/pending 都留着）：旧写法只要
        // 层数或顺序一变就把所有帧回收重采，翻页时层数 0/1/2 来回翻，
        // 玻璃就反复掉回无帧 ——「经常没有采样」有一半是它。
        // 认层迟滞：大树扫描预算（8000 节点）会被信息流子项吃掉，同一
        // 视频面这次扫到、下次扫不到（日志淘宝 DWTextureView / 番茄 t
        // 层数 1→0 每 2~3 秒翻一次），扫不到就 releaseLayer 把帧回收，
        // 玻璃当场掉回纯色。旧层只要还活在屏上就保留，不因一次扫描
        // 落空被误杀；真离屏/隐藏/不相交的照旧释放。
        for (Layer l : layers) {
            if (!found.contains(l.view) && layerAlive(l)
                    && found.size() < 3) {
                found.add(l.view);
            }
        }
        List<Layer> next = new ArrayList<Layer>();
        for (View v : found) {
            Layer keep = null;
            for (Layer l : layers) {
                if (l.view == v) { keep = l; break; }
            }
            if (keep == null) {
                keep = new Layer();
                keep.view = v;
            }
            next.add(keep);
        }
        for (Layer l : layers) {
            if (!next.contains(l)) releaseLayer(l);
        }
        layers.clear();
        layers.addAll(next);
        if (layers.size() != lastLoggedLayerCount) {
            lastLoggedLayerCount = layers.size();
            if (layers.isEmpty()) {
                Glass.warn("背景采样：当前 Dock 区域未发现 SurfaceView/TextureView，玻璃将暂用半透明回退");
            } else {
                Glass.log("背景采样：检测到视频层 " + layers.size() + " 个（"
                        + layers.get(0).view.getClass().getSimpleName() + "）");
            }
        }
    }

    private void collect(View v, List<View> outList, int depth, int[] budget) {
        if (v == null || depth > 40 || outList.size() >= 3) return;
        if (budget[0]-- <= 0) return;
        if (v.getVisibility() != View.VISIBLE || !v.isShown()) return;
        if (v instanceof ViewGroup && ((ViewGroup) v).getClipChildren()
                && v.getWidth() > 0 && v.getHeight() > 0) {
            // 整块在采样区上方/下方且裁剪子孙的容器：里面不可能有落进
            // 采样区的视频面，整棵剪掉。信息流大树预算全耗在屏外子项上、
            // 视频面扫不到，就是采样层 1→0 翻的根子之一。
            int[] loc = new int[2];
            v.getLocationInWindow(loc);
            if (loc[1] + v.getHeight() <= region.top
                    || loc[1] >= region.bottom) return;
        }
        if (v instanceof SurfaceView || v instanceof TextureView) {
            if (overlapsRegion(v)) outList.add(v);
            return;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                collect(g.getChildAt(i), outList, depth + 1, budget);
            }
        }
    }

    private boolean overlapsRegion(View v) {
        int[] wl = new int[2];
        v.getLocationInWindow(wl);
        Rect r = new Rect(wl[0], wl[1], wl[0] + v.getWidth(), wl[1] + v.getHeight());
        return Rect.intersects(r, region) && v.getWidth() > 16 && v.getHeight() > 16;
    }

    private void updateDst(Layer l, View root, float kx, float ky) {
        try {
            int[] vl = new int[2];
            l.view.getLocationInWindow(vl);
            Rect r = new Rect(vl[0], vl[1], vl[0] + l.view.getWidth(), vl[1] + l.view.getHeight());
            if (!Rect.intersects(r, region)) {
                l.dst.setEmpty();
                return;
            }
            Rect inter = new Rect(Math.max(r.left, region.left), Math.max(r.top, region.top),
                    Math.min(r.right, region.right), Math.min(r.bottom, region.bottom));
            l.dst.set(
                    Math.round((inter.left - region.left) * kx),
                    Math.round((inter.top - region.top) * ky),
                    Math.round((inter.right - region.left) * kx),
                    Math.round((inter.bottom - region.top) * ky));
        } catch (Throwable t) {
            l.dst.setEmpty();
        }
    }

    private void requestFrame(final Layer l) {
        try {
            if (l.dst.isEmpty()) return;
            // 视图已经不在窗口上/被隐藏：立刻丢掉旧帧，绝不让它留在合成里。
            if (!l.view.isAttachedToWindow() || !l.view.isShown()) {
                l.valid = false;
                return;
            }

            if (l.view instanceof TextureView) {
                TextureView tv = (TextureView) l.view;
                // 纹理瞬时不可用（翻页重建）不丢上一帧：丢了采样必断一截；
                // 旧帧由 compose 的宽限+活层判据决定去留。
                if (!tv.isAvailable()) return;
                // 整幅纹理只取底下一条，玻璃后还有 8dp 模糊：四分之一
                // 分辨率足够。原来 1:1 整幅 getBitmap 在主线程每泵拷贝
                // 1280x2772，泵本身就把帧拖慢了。
                float texScale = Math.max(downscaleFactor, 4f);
                int fullW = Math.max(4, Math.round(tv.getWidth() / texScale));
                int fullH = Math.max(4, Math.round(tv.getHeight() / texScale));
                if (l.textureFull == null || l.textureFull.isRecycled()
                        || l.textureFull.getWidth() != fullW
                        || l.textureFull.getHeight() != fullH) {
                    l.textureFull = recycle(l.textureFull);
                    l.textureFull = Bitmap.createBitmap(fullW, fullH, Bitmap.Config.ARGB_8888);
                }
                Bitmap got = tv.getBitmap(l.textureFull);
                if (got == null) return; // 瞬时失败保留旧帧，下一泵重试
                int[] vl = new int[2];
                tv.getLocationInWindow(vl);
                float sourceScaleX = l.textureFull.getWidth() / (float) tv.getWidth();
                float sourceScaleY = l.textureFull.getHeight() / (float) tv.getHeight();
                Rect src = new Rect(
                        Math.round(Math.max(0, region.left - vl[0]) * sourceScaleX),
                        Math.round(Math.max(0, region.top - vl[1]) * sourceScaleY),
                        Math.round(Math.min(tv.getWidth(), region.right - vl[0]) * sourceScaleX),
                        Math.round(Math.min(tv.getHeight(), region.bottom - vl[1]) * sourceScaleY));
                if (src.isEmpty()) return;
                int w = Math.max(4, l.dst.width());
                int h = Math.max(4, l.dst.height());
                if (l.frame == null || l.frame.isRecycled()
                        || l.frame.getWidth() != w || l.frame.getHeight() != h) {
                    l.frame = recycle(l.frame);
                    l.frame = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                }
                Canvas crop = new Canvas(l.frame);
                crop.drawColor(0, PorterDuff.Mode.CLEAR);
                crop.drawBitmap(l.textureFull, src, new Rect(0, 0, w, h), paint);
                l.valid = true;
                l.stamp = SystemClock.uptimeMillis();
                noteFrameLuma(l);
                onVideoFrame();
                return;
            }

            if (!(l.view instanceof SurfaceView)) return;
            SurfaceView sv = (SurfaceView) l.view;
            if (!sv.getHolder().getSurface().isValid()) return;

            int w = Math.max(4, l.dst.width());
            int h = Math.max(4, l.dst.height());
            // 尺寸变（收起/翻页）不把旧帧换成空位图：新 dest 单独放，
            // PixelCopy 成功才换上，失败旧帧照常垫着，采样不断截。
            Bitmap dest = l.frame;
            if (dest == null || dest.isRecycled()
                    || dest.getWidth() != w || dest.getHeight() != h) {
                dest = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            }
            l.pendingFrame = dest;

            // 只抓「底栏那一条」在视频里的那一块
            int[] vl = new int[2];
            sv.getLocationInWindow(vl);
            Rect svRect = new Rect(0, 0, sv.getWidth(), sv.getHeight());
            Rect inter = new Rect(
                    Math.max(region.left, vl[0]) - vl[0],
                    Math.max(region.top, vl[1]) - vl[1],
                    Math.min(region.right, vl[0] + sv.getWidth()) - vl[0],
                    Math.min(region.bottom, vl[1] + sv.getHeight()) - vl[1]);
            if (inter.isEmpty() || !Rect.intersects(inter, svRect)) return;

            long nowMs = SystemClock.uptimeMillis();
            // 看门狗：回调丢了（面被销毁等）inflight 会永远 >0，之后一帧都
            // 不再请求 —— 无声地永久没采样。超过 600ms 就作废那一发。
            if (inflight > 0 && nowMs - inflightSince > 600L) {
                inflight = 0;
                inflightSeq++;
                for (Layer o : layers) o.pending = false;
            }
            if (inflight > 0 || nowMs - lastRequestAt < 8L) return;
            lastRequestAt = nowMs;
            inflight++;
            inflightSince = nowMs;
            final long seq = ++inflightSeq;
            l.pending = true;
            l.pendingSeq = seq;
            PixelCopy.request(sv, inter, dest, new PixelCopy.OnPixelCopyFinishedListener() {
                @Override
                public void onPixelCopyFinished(int result) {
                    if (l.pendingSeq == seq) l.pending = false;
                    synchronized (PddBackdrop.this) {
                        if (seq == inflightSeq && inflight > 0) inflight--;
                    }
                    if (result == PixelCopy.SUCCESS) {
                        if (l.pendingFrame != null) l.frame = l.pendingFrame;
                        l.valid = true;
                        l.stamp = SystemClock.uptimeMillis();
                        noteFrameLuma(l);
                        onVideoFrame();
                    } else {
                        // 单次失败不丢旧帧、立刻排下一泵重试抓帧，
                        // 不等帧过期才发现没采样。
                        Glass.warnOnce("pixelcopy", "抓视频画面失败 code=" + result
                                + "（画面受保护时玻璃退回内容树采样）");
                        if (liveActive) main.postDelayed(new Runnable() {
                            @Override public void run() { pump(); }
                        }, 40L);
                    }
                }
            }, main);
        } catch (Throwable t) {
            if (l.pending) {
                l.pending = false;
                synchronized (PddBackdrop.this) {
                    if (l.pendingSeq == inflightSeq && inflight > 0) inflight--;
                }
            }
            Glass.warnOnce("pixelcopy-err", "抓视频画面异常: " + t);
        }
    }

    /**
     * 记一次「这一帧是不是黑的」。
     *
     * 视频层在切帧/首帧阶段可能短暂返回黑图；连续多帧才降级，避免单帧黑屏变成黑块。
     * 持续近乎全黑时不再挖空 UI 内容树，改用宿主原有内容作为安全回退。
     */
    private static void noteFrameLuma(Layer l) {
        if (l == null || l.frame == null) return;
        l.luma = quickLuma(l.frame);
        l.opaque = quickOpaque(l.frame);
        // 真正抓取失败的帧是「全透明」；暗场视频（夜景、黑屏画面）是「黑但有不透明像素」，
        // 后者属于真实画面，不能当成失败，否则玻璃会拿界面主色把用户的视频盖掉。
        boolean captureFailed = l.opaque < 12;
        if (l.luma < 12 && captureFailed) {
            l.blackHits++;
            if (l.blackHits >= 8 && l.usable) {
                l.usable = false;
                Glass.warnOnce("video-dark-frame", "视频层连续多帧采样接近全黑，已停止挖空该区域并回退内容树背景");
            }
        } else {
            l.blackHits = 0;
            l.usable = true;
        }
    }

    // ------------------------------------------------------------------ 释放

    private void releaseLayer(Layer l) {
        if (l.frame != null && !l.frame.isRecycled() && !l.pending) {
            try {
                l.frame.recycle();
            } catch (Throwable ignored) {
            }
        }
        if (l.textureFull != null && !l.textureFull.isRecycled()) {
            try {
                l.textureFull.recycle();
            } catch (Throwable ignored) {
            }
        }
        l.frame = null;
        l.textureFull = null;
        l.valid = false;
    }

    private void releaseLayers() {
        for (Layer l : layers) releaseLayer(l);
        layers.clear();
    }

    private void releaseBitmaps() {
        ui = recycle(ui);
        vid = recycle(vid);
        out = recycle(out);
        uiValid = false;
        notified = false;
    }

    private static Bitmap recycle(Bitmap b) {
        if (b != null && !b.isRecycled()) {
            try {
                b.recycle();
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    public void release() {
        liveActive = false;
        window = null;
        main.removeCallbacksAndMessages(null);
        detachPreDraw();
        releaseLayers();
        releaseBitmaps();
        content = null;
        excluded = null;
    }
}
