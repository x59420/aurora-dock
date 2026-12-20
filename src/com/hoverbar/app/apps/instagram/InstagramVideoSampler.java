package com.hoverbar.app.apps.instagram;
// 平台层拆分回归分类（2026-12-17 用户定）：VideoSampler 的Instagram自家一份，只服务本家；liquid 纯显示件不动。

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Rect;

/**
 * 各家自带的视频帧采样器（0.2.7）。
 *
 * 平台通用的 PixelCopy 在部分宿主的播放器缓冲上拿不到帧（抖音就是），
 * 这类宿主在自己的 apps/&lt;app&gt;/ 里实现本接口（例如 SurfaceControl 层捕获），
 * 平台层只通过 {@link Hosts#videoSampler(String)} 分派，不认识任何一家的类名。
 */
public interface InstagramVideoSampler {

    /**
     * 抓一帧「落在玻璃矩形那一条里」的视频像素。
     *
     * @param act    宿主 Activity
     * @param region 玻璃矩形（窗口坐标，含模糊扩边由实现方自行处理）
     * @return 与 region 对齐的位图；抓不到返回 null（平台回退到通用采样）
     */
    Bitmap capture(Activity act, Rect region);

    /**
     * 最近一帧的真实抓取时刻（uptimeMillis），没有就 0。
     * 平台不能拿「capture() 被调用的时刻」当帧龄：capture 返回的是缓存帧，
     * 拿调用时刻刷新会把一帧旧画面多续命 500ms，玻璃里就是延迟。
     */
    default long frameStamp() { return 0L; }

    /** 宿主退场 / Dock 拆除时释放线程与缓冲。 */
    void release();
}
