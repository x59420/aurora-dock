package com.hoverbar.app.apps.youtube;

import android.app.Activity;
import android.view.View;
import android.view.ViewGroup;

/**
 * YouTube Shorts 保留原生（用户 2026-12-17 定，七家视频区同口径）：
 * 不延伸铺底、不抬控件/进度条、不摘底色带，页面布局原样交给宿主。
 * 旧的延伸+补偿+摘带整套已删除（不再需要的东西不留）。
 *
 * 这里只剩一件事：Shorts 根在屏上时扫一遍视频面换 TextureView，
 * 玻璃采样模糊照常（采样不在取消范围）。原生底栏 alpha/背景由
 * 平台层照常压（Dock 还在替换它），Dock 上滑收起照常。
 */
public final class YoutubeExtend {

    private YoutubeExtend() {}

    private static String resolvedPkg;
    private static int rootId;

    public static void apply(Activity act, ViewGroup bar, int origBarH) {
        if (act == null || bar == null) return;
        try {
            String pkg = act.getPackageName();
            if (!pkg.equals(resolvedPkg)) {
                resolvedPkg = pkg;
                rootId = act.getResources().getIdentifier(
                        "reel_watch_fragment_root", "id", pkg);
            }
            if (rootId == 0) return;
            View decor = bar.getRootView();
            if (!(decor instanceof ViewGroup)) return;
            View root = decor.findViewById(rootId);
            if (root instanceof ViewGroup && root.isShown()
                    && root.getHeight() > 0
                    && root.getWidth() >= decor.getWidth() * 0.9f
                    && root.getHeight() >= decor.getHeight() * 0.5f) {
                YoutubeTexture.scanRoot(root);
            }
        } catch (Throwable ignored) {
        }
    }
}
