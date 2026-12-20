package com.hoverbar.app.apps.instagram;
// 平台层拆分回归分类（2026-12-17 用户定）：SideRail 的Instagram自家一份，只服务本家；liquid 纯显示件不动。

import android.graphics.Bitmap;
import android.graphics.Rect;

/**
 * 右侧竖玻璃条的数据（iPhone Duo 式：点赞/评论/收藏/分享外套竖向液态玻璃胶囊）。
 *
 * 各家在自己分类里认原生控件、抓每颗控件的位图（图标+计数），平台层只负责
 * 扩采样区、把矩形换算到覆盖层坐标、推给渲染层。控件本体不动、触摸穿透回原生，
 * 玻璃里重绘的是抓到的位图，所以图标计数保持清晰、不被玻璃模糊糊掉。
 * 结构通用：以后别家（快手/IG/Shorts）要竖条，在自己 Adapter 里覆写
 * HostAdapter.sideRail 即可，平台与渲染层不用改。
 */
public final class InstagramSideRail {
    /** 玻璃胶囊矩形（窗口坐标）。 */
    public final Rect rect;
    /** 每颗控件的矩形（窗口坐标，与 items 一一对应）。 */
    public final Rect[] itemRects;
    /** 每颗控件抓到的位图（图标+计数，原色）。 */
    public final Bitmap[] items;
    /** 内容签名：矩形/计数/状态变了才重推渲染层。 */
    public final String sig;

    public InstagramSideRail(Rect rect, Rect[] itemRects, Bitmap[] items, String sig) {
        this.rect = rect;
        this.itemRects = itemRects;
        this.items = items;
        this.sig = sig;
    }
}
