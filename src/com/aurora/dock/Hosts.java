package com.aurora.dock;

import com.aurora.dock.apps.HostAdapter;
import com.aurora.dock.apps.HostRegistry;

/**
 * 宿主清单的**门面**（0.2.0）。
 *
 * 以前这里是九百行「如果是某家 App 就…」，改一家动不动就把另一家带坏。
 * 现在每家的差异都在自己的包里（{@code apps/<app>/<App>Adapter.java}），
 * 这份文件只做三件事：包名常量、清单数组、把问询转给对应的 Profile。
 *
 * 加一家：apps/ 下建包 + 一个 Adapter + {@link HostRegistry} 登记一行，
 * 再补 scope.list 与清单 queries（那是给 LSPosed / 系统的静态声明，没法运行时生成）。
 */
public final class Hosts {

    public static final String WX = com.aurora.dock.apps.wechat.WechatAssets.PKG;
    public static final String QQ = com.aurora.dock.apps.qq.QqAssets.PKG;
    public static final String YT = com.aurora.dock.apps.youtube.YoutubeAssets.PKG;
    public static final String XHS = com.aurora.dock.apps.xhs.XhsAssets.PKG;
    public static final String XIANYU = com.aurora.dock.apps.xianyu.XianyuAssets.PKG;
    public static final String TAOBAO = com.aurora.dock.apps.taobao.TaobaoAssets.PKG;
    public static final String PDD = com.aurora.dock.apps.pdd.PddAssets.PKG;
    public static final String DEWU = com.aurora.dock.apps.dewu.DewuAssets.PKG;
    public static final String TIEBA = com.aurora.dock.apps.tieba.TiebaAssets.PKG;
    public static final String DOUYIN = com.aurora.dock.apps.douyin.DouyinAssets.PKG;
    public static final String KUAISHOU = com.aurora.dock.apps.kuaishou.KuaishouAssets.PKG;
    public static final String ALIYUN = com.aurora.dock.apps.aliyun.AliyunAssets.PKG;
    public static final String TXF = com.aurora.dock.apps.tencentpioneer.TxfAssets.PKG;
    public static final String FANQIE = com.aurora.dock.apps.fanqie.FanqieAssets.PKG;
    public static final String JD = com.aurora.dock.apps.jd.JdAssets.PKG;
    public static final String UNICOM = com.aurora.dock.apps.unicom.UnicomAssets.PKG;
    public static final String TELECOM = com.aurora.dock.apps.telecom.TelecomAssets.PKG;
    public static final String MOMO = com.aurora.dock.apps.momo.MomoAssets.PKG;

    private Hosts() {
    }

    private static HostAdapter p(String pkg) {
        return HostRegistry.of(pkg);
    }

    // ------------------------------------------------------------------ 清单

    public static String[] all() {
        HostAdapter[] ps = HostRegistry.all();
        String[] out = new String[ps.length];
        for (int i = 0; i < ps.length; i++) out[i] = ps[i].pkg();
        return out;
    }

    public static int count() {
        return HostRegistry.all().length;
    }

    public static boolean isHost(String pkg) {
        return HostRegistry.of(pkg).pkg().equals(pkg) && pkg != null;
    }

    /** 微信 / QQ 有自己的专用控制器；其余走通用识别。 */
    public static boolean isDedicated(String pkg) {
        return p(pkg).dedicated();
    }

    public static String label(String pkg) {
        return p(pkg).label();
    }

    public static String shortName(String pkg) {
        return p(pkg).shortName();
    }

    public static String desc(String pkg) {
        return p(pkg).desc();
    }

    public static String categoryOf(String pkg) {
        return p(pkg).category();
    }

    public static String sortKey(String pkg) {
        return p(pkg).sortKey();
    }

    public static String[] categories() {
        return new String[]{HostAdapter.CAT_SOCIAL, HostAdapter.CAT_VIDEO,
                HostAdapter.CAT_SHOP, HostAdapter.CAT_TOOL};
    }

    /** 按分类排好的宿主，分类里按拼音 / 字母首字母排（A→Z）。 */
    public static java.util.List<String> hostsOf(String cat) {
        java.util.ArrayList<String> out = new java.util.ArrayList<String>();
        for (String p : all()) {
            String c = categoryOf(p);
            if (c != null && c.equals(cat)) out.add(p);
        }
        java.util.Collections.sort(out, new java.util.Comparator<String>() {
            @Override
            public int compare(String a, String b) {
                int c = sortKey(a).compareToIgnoreCase(sortKey(b));
                return c != 0 ? c : label(a).compareTo(label(b));
            }
        });
        return out;
    }

    /** 作用域字符串（manifest 的 queries 与 scope.list 用同一份）。 */
    public static String scope() {
        StringBuilder sb = new StringBuilder();
        for (String p : all()) {
            if (sb.length() > 0) sb.append(',');
            sb.append(p);
        }
        return sb.toString();
    }

    // ------------------------------------------------------------------ 全部转给 Profile

    public static int tabs(String pkg) { return p(pkg).tabs(); }

    public static String[] tabLabels(String pkg) { return p(pkg).tabLabels(); }

    public static String[] splitLabels(String pkg) { return p(pkg).splitLabels(); }

    public static String[] fixedLabels(String pkg) { return p(pkg).fixedLabels(); }

    public static int forcedTabs(String pkg) { return p(pkg).forcedTabs(); }

    public static boolean nativeLabels(String pkg) { return p(pkg).nativeLabels(); }

    public static boolean splitPlus(String pkg) { return p(pkg).splitPlus(); }

    public static boolean inlinePlus(String pkg) { return p(pkg).inlinePlus(); }

    public static boolean syntheticCenterPlus(String pkg) { return p(pkg).syntheticCenterPlus(); }

    public static boolean noCenterPlusSlot(String pkg) { return p(pkg).noCenterPlusSlot(); }

    public static boolean centerPlusAlways(String pkg) { return p(pkg).centerPlusAlways(); }

    public static boolean clickFirst(String pkg) { return p(pkg).clickFirst(); }

    public static boolean tapRealCellOnly(String pkg) { return p(pkg).tapRealCellOnly(); }

    public static boolean looseGrow(String pkg) { return p(pkg).looseGrow(); }

    public static boolean growAnchorExempt(String pkg) { return p(pkg).growAnchorExempt(); }

    public static boolean frameVisibility(String pkg) { return p(pkg).frameVisibility(); }

    public static Boolean frameRowReady(String pkg, android.app.Activity act) { return p(pkg).frameRowReady(act); }

    public static boolean collapseAnimation(String pkg) { return p(pkg).collapseAnimation(); }

    public static boolean scrollFlipping(String pkg, android.app.Activity act) { return p(pkg).scrollFlipping(act); }

    public static VideoSampler videoSampler(String pkg) { return p(pkg).videoSampler(); }

    public static boolean textureLiveBackdrop(String pkg) { return p(pkg).textureLiveBackdrop(); }

    public static boolean fastBackdropPump(String pkg) { return p(pkg).fastBackdropPump(); }

    public static boolean videoSamplingBlocked(String pkg, android.app.Activity act) { return p(pkg).videoSamplingBlocked(act); }


    public static SideRail sideRail(String pkg, android.app.Activity act,
                                    android.view.ViewGroup bar) { return p(pkg).sideRail(act, bar); }

    public static boolean keepsIconFill(String pkg) { return p(pkg).keepsIconFill(); }
    public static boolean keepsIconLine(String pkg) { return p(pkg).keepsIconLine(); }

    public static boolean keepsCenterIcon(String pkg) { return p(pkg).keepsCenterIcon(); }

    public static boolean iconBounce(String pkg) { return p(pkg).iconBounce(); }

    public static boolean lastTabAvatar(String pkg) { return p(pkg).lastTabAvatar(); }

    public static boolean popupSlot(String pkg, int index) { return p(pkg).popupSlot(index); }

    public static boolean slowPushConfirm(String pkg) { return p(pkg).slowPushConfirm(); }

    public static boolean contentSwapCollapses(String pkg) { return p(pkg).contentSwapCollapses(); }

    public static boolean selectionSelfDrawn(String pkg) { return p(pkg).selectionSelfDrawn(); }

    public static int selectedTabProbe(String pkg, android.app.Activity act,
                                       android.view.ViewGroup bar,
                                       java.util.List<android.view.View> tabs) {
        return p(pkg).selectedTabProbe(act, bar, tabs);
    }

    public static boolean brandAccentFirst(String pkg) { return p(pkg).brandAccentFirst(); }

    public static boolean leftSheetHides(String pkg) { return p(pkg).leftSheetHides(); }

    public static boolean hasDramaPage(String pkg) { return p(pkg).hasDramaPage(); }

    public static int feedCollapseTab(String pkg) { return p(pkg).feedCollapseTab(); }

    public static String[] feedCollapseNames(String pkg) { return p(pkg).feedCollapseNames(); }

    public static boolean videoPageKeepNative(String pkg) { return p(pkg).videoPageKeepNative(); }

    public static boolean onFeedCollapsePage(String pkg, android.app.Activity act,
                                             android.view.ViewGroup bar) {
        return p(pkg).onFeedCollapsePage(act, bar);
    }

    public static boolean rejectBarCandidate(String pkg, android.view.ViewGroup candidate) {
        return p(pkg).rejectBarCandidate(candidate);
    }

    public static boolean directTapCell(String pkg) { return p(pkg).directTapCell(); }

    public static boolean keepsPlusName(String pkg) { return p(pkg).keepsPlusName(); }
    public static boolean plusNoLabel(String pkg) { return p(pkg).plusNoLabel(); }
    public static float plusIconSizeDp(String pkg) { return p(pkg).plusIconSizeDp(); }

    public static boolean separateBandPath(String pkg) { return p(pkg).separateBandPath(); }

    public static boolean keepsBarPadding(String pkg) { return p(pkg).keepsBarPadding(); }

    public static boolean layoutSensitive(String pkg) { return p(pkg).layoutSensitive(); }

    public static boolean liquidTabPort(String pkg) { return p(pkg).liquidTabPort(); }
    public static boolean zeroNavInset(String pkg) { return p(pkg).zeroNavInset(); }

    public static int accent(String pkg) { return p(pkg).accent(); }

    public static boolean bandHardClear(String pkg) { return p(pkg).bandHardClear(); }

    public static boolean forceBandClear(String pkg) { return p(pkg).forceBandClear(); }

    public static boolean stripGuard(String pkg) { return p(pkg).stripGuard(); }

    public static boolean bandColorFix(String pkg) { return p(pkg).bandColorFix(); }

    public static boolean zeroBarHeight(String pkg) { return p(pkg).zeroBarHeight(); }

    public static boolean minimalSweep(String pkg) { return p(pkg).minimalSweep(); }

    public static boolean noContentPull(String pkg) { return p(pkg).noContentPull(); }

    /** 内容容器被宿主算死成「屏高 − 底栏高」时，按高度补到屏底（0.2.2）。 */
    public static boolean bandFill(String pkg) { return p(pkg).bandFill(); }
    public static float labelTextSizeSp(String pkg) { return p(pkg).labelTextSizeSp(); }

    public static boolean legacyLayout(String pkg) { return p(pkg).legacyLayout(); }

    public static boolean collapsesOnFullPage(String pkg) { return p(pkg).collapsesOnFullPage(); }

    public static boolean coversBarHides(String pkg) { return p(pkg).coversBarHides(); }

    public static boolean ignoresBarVisibility(String pkg) { return p(pkg).ignoresBarVisibility(); }

    public static boolean backMeansPushed(String pkg) { return p(pkg).backMeansPushed(); }

    public static boolean sheetsHide(String pkg) { return p(pkg).sheetsHide(); }

    public static boolean swapsInContent(String pkg) { return p(pkg).swapsInContent(); }

    public static boolean pagedPushCounts(String pkg) { return p(pkg).pagedPushCounts(); }

    public static boolean noContentSwap(String pkg) { return p(pkg).noContentSwap(); }

    public static boolean stickyDisplay(String pkg) { return p(pkg).stickyDisplay(); }

    public static boolean isVideoHost(String pkg) { return p(pkg).isVideoHost(); }


    public static boolean hidesInVideo(String pkg) { return p(pkg).hidesInVideo(); }

    public static int videoTabIndex(String pkg) { return p(pkg).videoTabIndex(); }

    public static String[] videoTabNames(String pkg) { return p(pkg).videoTabNames(); }

    public static boolean hasLiquidTabRules(String pkg) { return p(pkg).hasLiquidTabRules(); }

    public static boolean frameEnforce(String pkg) { return p(pkg).frameEnforce(); }

    public static boolean skipStructuralChrome(String pkg) { return p(pkg).skipStructuralChrome(); }

    public static boolean plusSquareGlyph(String pkg) { return p(pkg).plusSquareGlyph(); }

    public static boolean plusWideGlyph(String pkg) { return p(pkg).plusWideGlyph(); }

    public static boolean fourTabsWithoutPlus(String pkg) { return p(pkg).fourTabsWithoutPlus(); }

    public static boolean dumpsBand(String pkg) { return p(pkg).dumpsBand(); }

    /** 这一家只许动底栏自己那一支（抖音），页面树的节点一个都不碰。 */
    public static boolean onlyOwnBar(String pkg) { return p(pkg).onlyOwnBar(); }

    public static boolean selfDrawn(String pkg) { return p(pkg).selfDrawn(); }

    public static void suppressShellChrome(String pkg, android.view.View bar) { p(pkg).suppressShellChrome(bar); }

    public static boolean directTap(String pkg, android.view.View bar, int index, int barOrigH, int barZeroBottom) { return p(pkg).directTap(bar, index, barOrigH, barZeroBottom); }

    public static android.view.View popupTarget(String pkg, android.view.View bar) { return p(pkg).popupTarget(bar); }

    public static boolean drawerOpen(String pkg, android.app.Activity act, android.view.View decor, android.view.View bar,
                                     android.view.View shield, android.view.View layerView) { return p(pkg).drawerOpen(act, decor, bar, shield, layerView); }

    public static boolean pushedPageOpen(String pkg, android.app.Activity act, android.view.View decor,
                                         android.view.View bar, android.view.View shield,
                                         android.view.View layerView) {
        return p(pkg).pushedPageOpen(act, decor, bar, shield, layerView);
    }

    public static boolean sheetOpen(String pkg, android.app.Activity act, android.view.View decor, android.view.View bar,
                                    android.view.View shield, android.view.View layerView) { return p(pkg).sheetOpen(act, decor, bar, shield, layerView); }

    public static Boolean retainWhenNativeHidden(String pkg, android.view.View decor, android.view.View bar) { return p(pkg).retainWhenNativeHidden(decor, bar); }

    public static boolean onFrozenPage(String pkg, com.aurora.dock.GlassDockController.Holder h) { return p(pkg).onFrozenPage(h); }

    public static boolean takeOverBand(String pkg, android.app.Activity act, com.aurora.dock.GlassDockController.Holder h) { return p(pkg).takeOverBand(act, h); }

    public static boolean stripGuardEveryFrame(String pkg) { return p(pkg).stripGuardEveryFrame(); }

    public static int bandSweepTickMod(String pkg) { return p(pkg).bandSweepTickMod(); }

    public static boolean navBarLightOnly(String pkg) { return p(pkg).navBarLightOnly(); }

    public static boolean keepNavTransparentOnHide(String pkg) { return p(pkg).keepNavTransparentOnHide(); }

    public static boolean darkGlass(String pkg) { return p(pkg).darkGlass(); }

    public static void contentInset(String pkg, android.app.Activity act, com.aurora.dock.GlassDockController.Holder h) { p(pkg).contentInset(act, h); }

    public static boolean onPromoPage(String pkg, com.aurora.dock.GlassDockController.Holder h) { return p(pkg).onPromoPage(h); }

    public static void installOwnHooks(String pkg, ClassLoader cl) { p(pkg).installOwnHooks(cl); }

    public static void applySettings(String pkg) { p(pkg).applySettings(); }

    public static int[] nativeIconLine(String pkg) { return p(pkg).nativeIconLine(); }

    public static int[] nativeIconFill(String pkg) { return p(pkg).nativeIconFill(); }

    public static int[] nativeIconSlots(String pkg, int count) { return p(pkg).nativeIconSlots(count); }

    public static int[] iconKinds(String pkg, int count) { return p(pkg).iconKinds(count); }

    public static int[] iconKindTable(String pkg) { return p(pkg).iconKindTable(); }

    public static boolean shopIconIsCart(String pkg) { return p(pkg).shopIconIsCart(); }

    public static boolean contactsIconIsBook(String pkg) { return p(pkg).contactsIconIsBook(); }

    public static boolean cityIconIsPin(String pkg) { return p(pkg).cityIconIsPin(); }

    public static boolean messageIconIsBubble(String pkg) { return p(pkg).messageIconIsBubble(); }

    public static int iconKindForLabel(String pkg, String label) {
        return p(pkg).iconKindForLabel(label);
    }

    public static boolean plusIconIsSell(String pkg) { return p(pkg).plusIconIsSell(); }

    public static boolean plusIconIsSquare(String pkg) { return p(pkg).plusIconIsSquare(); }

    public static boolean personIconIsFace(String pkg) { return p(pkg).personIconIsFace(); }

    public static boolean homeIconIsXy(String pkg) { return p(pkg).homeIconIsXy(); }

    /** 微信 / QQ 之外、登记在案的宿主都走 LiquidTab 移植层。 */
    public static boolean liquidPorted(String pkg) {
        if (pkg == null) return false;
        if (isDedicated(pkg)) return false;
        return isHost(pkg);
    }
}
