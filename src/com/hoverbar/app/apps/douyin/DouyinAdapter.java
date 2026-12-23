package com.hoverbar.app.apps.douyin;

import com.hoverbar.app.apps.HostAdapter;

/**
 * 抖音声明：身份/格子/品牌色 + 竖条。页面逻辑全在自家
 * apps/douyin/（DouyinPageLogic/DouyinDockController），无移植层。
 */
public final class DouyinAdapter extends HostAdapter {

    @Override public String pkg() { return DouyinAssets.PKG; }
    @Override public String label() { return DouyinAssets.LABEL; }
    @Override public String category() { return DouyinAssets.category(); }
    @Override public String sortKey() { return DouyinAssets.sortKey(); }
    @Override public String desc() { return DouyinAssets.desc(); }
    @Override public String shortName() { return DouyinAssets.shortName(); }
    @Override public int tabs() { return DouyinAssets.tabs(); }
    @Override public String[] tabLabels() { return DouyinAssets.tabLabels(); }
    @Override public String[] fixedLabels() { return DouyinAssets.fixedLabels(); }
    @Override public int accent() { return DouyinAssets.accent(); }
    @Override public int selectedLabelColor() { return DouyinAssets.selectedLabelColor(); }
    @Override public boolean inlinePlus() { return true; }
    @Override public boolean centerPlusAlways() { return true; }
    @Override public boolean plusWideGlyph() { return true; }
    @Override public boolean plusNoLabel() { return true; }
    @Override public float plusIconSizeDp() { return 40f; }
    @Override public boolean keepsCenterIcon() { return true; }
    @Override public boolean textureLiveBackdrop() { return true; }
    @Override public boolean fastBackdropPump() { return true; }

    /** 自家无播放器钩子：视频帧走 DouyinBackdrop 的 TextureView/PixelCopy。 */
    @Override
    public void installOwnHooks(ClassLoader cl) {
        DouyinSelfMask.installBgWriteHook(cl);
    }

    public DouyinVideoSampler videoSampler() { return null; }

    /** 右侧竖玻璃条：原生控件抓图，频道门控在控制器。 */
    public DouyinSideRailData sideRail(android.app.Activity act,
                                       android.view.ViewGroup bar) {
        return DouyinSideRail.scan(act);
    }
}
