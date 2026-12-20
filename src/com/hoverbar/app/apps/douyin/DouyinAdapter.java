package com.hoverbar.app.apps.douyin;

import com.hoverbar.app.apps.HostAdapter;
import io.github.offlineglass.hook.adapters.douyin.DouyinBridge;

/**
 * 抖音声明：身份/格子/品牌色 + 上游移植层接线 + 竖条。
 * 页面逻辑全在上游公开版基础代码（io.github.offlineglass），
 * 这里不放任何页面判据。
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

    /** 上游播放器纹理钩子（移植层原样）。 */
    @Override
    public void installOwnHooks(ClassLoader cl) {
        DouyinBridge.installHooks(cl);
    }

    /** 视频帧走上游专用采样器。 */
    private static final DouyinVideoSampler SAMPLER = new DouyinVideoSampler() {
        @Override public android.graphics.Bitmap capture(
                android.app.Activity act, android.graphics.Rect region) {
            return DouyinBridge.captureVideo(act, region);
        }
        @Override public void release() {}
    };

    public DouyinVideoSampler videoSampler() { return SAMPLER; }

    /** 右侧竖玻璃条：只在视频频道认。 */
    public DouyinSideRailData sideRail(android.app.Activity act,
                                       android.view.ViewGroup bar) {
        if (!DouyinBridge.sideRailAllowed(act)) return null;
        return DouyinSideRail.scan(act);
    }
}
