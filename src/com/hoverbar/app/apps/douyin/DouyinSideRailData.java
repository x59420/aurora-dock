package com.hoverbar.app.apps.douyin;
// 平台层拆分回归分类（2026-12-17 用户定）：SideRail 的Douyin自家一份，只服务本家；liquid 纯显示件不动。

import android.graphics.Bitmap;
import android.graphics.Rect;

/**
 * 右侧竖玻璃条的数据（iPhone Duo 式：点赞/评论/收藏/分享外套竖向液态玻璃胶囊）。
 *
 * 各家在自己分类里认原生控件、抓每颗控件的位图（图标+计数），平台层只负责
 * 扩采样区、把矩形换算到覆盖层坐标、推给渲染层。控件本体不动、触摸穿透回原生，
 * 玻璃里重绘的是抓到的位图，所以图标计数保持清晰、不被玻璃模糊糊掉。
 * 只服务抖音竖条。
 */
public final class DouyinSideRailData {
    /** 玻璃胶囊矩形（窗口坐标）。 */
    public final Rect rect;
    /** 每颗控件的矩形（窗口坐标，与 items 一一对应）。 */
    public final Rect[] itemRects;
    /** 每颗控件抓到的位图（图标+计数，原色）。 */
    public final Bitmap[] items;
    /** 内容签名：矩形/计数/状态变了才重推渲染层。 */
    public final String sig;
    /** 每颗命中来源诊断（计数/语义cd/补认空档+角色），日志判认颗强弱。 */
    public final String diag;

    public DouyinSideRailData(Rect rect, Rect[] itemRects, Bitmap[] items, String sig) {
        this(rect, itemRects, items, sig, "");
    }

    public DouyinSideRailData(Rect rect, Rect[] itemRects, Bitmap[] items, String sig,
                              String diag) {
        this.rect = rect;
        this.itemRects = itemRects;
        this.items = items;
        this.sig = sig;
        this.diag = diag == null ? "" : diag;
    }
}
