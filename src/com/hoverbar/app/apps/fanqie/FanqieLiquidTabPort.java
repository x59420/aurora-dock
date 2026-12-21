package com.hoverbar.app.apps.fanqie;
// 平台层拆分回归分类（2026-12-17 用户定）：LiquidTabPort 的Fanqie自家一份，只服务本家；liquid 纯显示件不动。

import com.hoverbar.app.Glass;

import android.app.Activity;
import android.graphics.Rect;
import android.os.SystemClock;
import android.view.SurfaceView;
import android.view.TextureView;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Locale;
import java.util.WeakHashMap;

/**
 * LiquidTab 移植层（0.1.69）。
 *
 * 用户的要求：「把那套逻辑移植过来，抖音 / 淘宝 / 拼多多 / 闲鱼 / YouTube 保留我的 dock，
 * 其它全部照他的来（包括去除底色、显隐逻辑等等）」。
 *
 * 所以这里只放**能跨宿主复用、又在 LiquidTab 里真实存在的那几手**，一条一条对着它源码搬：
 *
 * ① 安装时清原生 chrome（GlassInstaller.install 那一段）
 *    · 底栏自己：背景置空、backgroundTintList 置空、底部 padding 归零；
 *    · 外壳：底栏上面那几层壳（高度不超过 196dp、宽度过半屏那种）背景一并置空，
 *      clipChildren / clipToPadding 放开 —— 底栏那一条「色带」很多时候根本不是底栏
 *      自己画的，是它外面那层壳画的；
 *    · 内容容器同样放开裁剪，玻璃的折射边缘才不会被切掉。
 *    我们以前的清扫是按「和底栏同几何的层」去找，漏的正是这几层壳（它们比底栏高）。
 *
 * ② 回收原生底栏占位（XhsNavigationState.removeNativeTabInset /
 *    TiebaNativeChrome.removeTiebaNativeTabInset / XianyuPageChrome.update）
 *    · 宿主把「底栏高度」当成页面根的下边距 / 下内边距留着时，底栏那一带下面是**空的**，
 *      玻璃画上去透出来只能是自己那层底 —— 这就是「底色怎么都去不掉」的另一半。
 *    · LiquidTab 的做法：只动「整宽 + 够高」的页面根，把等于底栏高度的下边距 / 下内边距
 *      归零，并放开 clipToPadding；行内的小控件一个都不碰。
 *    · 它踩过的坑也照搬了：只在几何签名变化时才做结构改动，不然每帧改一次边距，
 *      宿主就一直重排（它注释里写的是「会让玻璃层上下跳」）。
 *
 * ③ 底栏带内几何扫底（TiebaNavigationState.clearBottomBlock）
 *    · 600ms 一轮，从窗口根扫：整宽、落在「底栏上沿往上 72dp → 屏幕底」这一带、
 *      带背景 / 前景的层，摘掉背景（只摘 drawable，不动 alpha、不动子 View）。
 *    · 这一手专治「宿主隔一会儿 new 一个新层」——新的那层只要画在这一带就会被摘。
 *
 * 显隐这一块**没有重写**：我们 0.1.51 起就是「只由原生底栏自己决定」
 * （hostShowsDockSimple：另一个 Activity 压上来 / 原生底栏不在原位 / 被整页盖住），
 * 和 LiquidTab 让玻璃跟着原生底栏走是同一条原则，再叠一套只会互相打架。
 *
 * 通用三手只对 {@link Hosts#liquidPorted(String)} 为真的宿主生效；
 * 微信 / QQ 专用实现一行不碰。抖音不走这里：清外壳 / 回收占位 /
 * 扫底栏带一手都不碰（2026-12-17 审计：此前注释写抖音不碰、实际
 * suppressChrome 与 releaseReserve 还在抖音身上跑，现真关掉）。
 */
public final class FanqieLiquidTabPort {

    private FanqieLiquidTabPort() {
    }


    /**
     * 每轮的维护入口：清 chrome → 回收占位 → 扫底栏带。
     *
     * 全都是幂等的、都带节流，失败了就安静跳过 —— 这一层绝不能把宿主弄崩。
     */
    public static void maintain(Activity act, ViewGroup bar, int origBarH,
                         boolean keepNativeVideo) {
        maintain(act, bar, origBarH, keepNativeVideo, false);
    }

    /** force=底色急扫窗：扫带节流 600ms→200ms，出现即定。 */
    public static void maintain(Activity act, ViewGroup bar, int origBarH,
                         boolean keepNativeVideo, boolean force) {
        if (act == null || bar == null) return;
        // 番茄简化（2026-12-21）：只剩清原生 chrome + 自家页面规则
        // （FanqieChrome 铺底/insets/抬高）。回收占位、扫底栏带与
        // Chrome 铺底、控制器 maskBandLayers 重复做同一带，竞态源，
        // 整段删掉。去底色靠 suppressChrome 摘壳 + maskBandLayers。
        try {
            suppressChrome(act, bar, keepNativeVideo);
        } catch (Throwable ignored) {
        }
        try {
            com.hoverbar.app.apps.fanqie.FanqieHostChrome.apply(act, bar, origBarH);
        } catch (Throwable ignored) {
        }
    }

    // ---------------------------------------------------------------- ① 清原生 chrome

    private static void suppressChrome(Activity act, ViewGroup bar,
                                       boolean keepNativeVideo) {
        View contentV = act.findViewById(android.R.id.content);
        if (contentV instanceof ViewGroup) {
            ViewGroup content = (ViewGroup) contentV;
            // 玻璃的折射 / 内阴影会溢出底栏边界，容器必须放开裁剪（LiquidTab 装完必做的一步）。
            if (content.getClipChildren() && content.getChildCount() > 0) content.setClipChildren(false);
            FanqieChrome.relaxClipToPaddingBottom(content);
        }

        // 底栏自己：底色 / 着色。
        if (bar.getBackground() != null) FanqieSelfMask.clearBackground(bar);
        try {
            if (bar.getBackgroundTintList() != null) bar.setBackgroundTintList(null);
        } catch (Throwable ignored) {
        }
        // 底栏的下内边距归零：LiquidTab 是给「底栏自己就是一条纯色胶囊」那种布局做的。
        // 我们这五家（抖音 / 淘宝 / 拼多多 / 闲鱼 / YouTube）的图标位置是从原生底栏里抓的，
        // 动它内边距会让图标整体往上跳，所以这几家不碰 —— 底色照清，几何不动。
        if (!keepNativeVideo && bar.getPaddingBottom() != 0
                && !keepsNativeBarPadding(act.getPackageName())) {
            bar.setPadding(bar.getPaddingLeft(), bar.getPaddingTop(), bar.getPaddingRight(), 0);
        }

        // 视频区保留原生：外壳底色不摘（底栏自己上面已摘，Dock 替换需要）。
        if (keepNativeVideo) return;
        // 外壳：底栏和内容之间那几层「只有底栏那么高」的壳，底色常常是它们画的。
        float d = act.getResources().getDisplayMetrics().density;
        int maxShellH = (int) (196f * d);
        int contentW = contentV != null && contentV.getWidth() > 0 ? contentV.getWidth() : bar.getWidth();
        ViewGroup parent = bar.getParent() instanceof ViewGroup ? (ViewGroup) bar.getParent() : null;
        int hops = 0;
        while (parent != null && hops < 4) {
            boolean isContent = parent.getId() == android.R.id.content
                    || (contentV != null && parent == contentV);
            if (!isContent && parent.getHeight() > 0 && parent.getHeight() <= maxShellH
                    && parent.getWidth() >= contentW * 0.5f) {
                if (parent.getBackground() != null) FanqieSelfMask.clearBackground(parent);
                try {
                    if (parent.getBackgroundTintList() != null) parent.setBackgroundTintList(null);
                } catch (Throwable ignored) {
                }
                if (!FanqieChrome.isVerticalScroll(parent)
                        && parent.getClipChildren()) parent.setClipChildren(false);
                FanqieChrome.relaxClipToPaddingBottom(parent);
            }
            ViewParent up = parent.getParent();
            parent = up instanceof ViewGroup ? (ViewGroup) up : null;
            hops++;
        }
    }

    /**
     * 这五家的原生底栏里，图标位置是从宿主那儿抓的，底栏自己的下内边距不能动
     * （动了整排图标会往上跳）。番茄不在这条里 —— 它的底栏是我们自己接管的那几家里
     * 最依赖「padding 归零」的，照旧清。
     */
    private static boolean keepsNativeBarPadding(String pkg) {
        // 0.1.76（用户第 8 条）：抖音退出移植层 —— 它的页面逻辑只跑 LiquidTab 那份控制器。
        // 0.2.3：这四家各自在 Adapter 里声明（keepsBarPadding）。
        return new FanqieAdapter().keepsBarPadding();
    }

}
