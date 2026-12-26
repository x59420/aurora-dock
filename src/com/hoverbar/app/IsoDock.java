package com.hoverbar.app;

import android.app.Activity;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.graphics.Bitmap;
import android.graphics.Rect;
import android.net.Uri;
import android.os.Build;
import android.os.SystemClock;
import android.view.View;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Method;
import java.security.CodeSource;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import dalvik.system.DexClassLoader;
import dalvik.system.PathClassLoader;

/**
 * 玻璃层的外壳：把 Compose + Miuix 那一整套放进**独立类加载器**里跑。
 *
 * 为什么要隔离：
 * 抖音自己的进程里已经带了 androidx（以及可能的 Compose）。LSPosed 把模块的 dex
 * 挂进宿主进程时是父加载器优先，于是模块里的 androidx.lifecycle / savedstate 会被
 * 宿主那份老版本顶掉，ComposeView 一初始化就抛 NoSuchMethodError / ClassCastException。
 * 异常被绘制护栏吞掉之后，用户看到的就是「模块装了，底栏一点没变」。
 *
 * 这里用 DexClassLoader 以**启动类加载器**为父，单独加载模块 APK：
 * 模块自己的 androidx / compose / miuix 全套都是独立的一份，和宿主互不相干，
 * 渲染器仍然是 Kyant LiquidBottomTabs 组件，参数与原版一致。
 *
 * 跨加载器只传框架类型（View / Bitmap / Rect / Context）和 java.util.function 回调，
 * 这两边都能看见，不需要共享任何模块类。
 */
public final class IsoDock implements DockLayer {

    private static final String ISO_CLASS = "com.hoverbar.app.iso.IsoOverlay";
    private static final String OPT_DIR = "hoverbar-iso";
    private static final String LIB_DIR = "hoverbar-iso-lib";
    /** 隔离加载失败后多久允许再试一次：不再「一次失败整进程报废」。 */
    private static final long RETRY_AFTER_MS = 4000L;

    /** LSPosed 在本进程里告诉我们的模块 APK 路径（拿不到时再走别的兜底）。 */
    private static volatile String modulePathHint;
    /** 类加载器建一次就够了：每个 Activity 都 new 一个 DexClassLoader 又慢又费内存。 */
    private static volatile Class<?> isoClass;
    /** 解出来的 native 库目录，APK 里的 .so 用不了时靠它。 */
    private static volatile String libPath;
    private static volatile long lastFailureAt;

    final View view;

    @Override
    public View view() {
        return view;
    }

    private final Method setGeometryMethod;
    private final Method setFanMethod;
    private final Method setBackdropMethod;
    private final Method setBackdropVideoMethod;
    private final Method clearBackdropMethod;
    private final Method setBackdropSuppressedMethod;
    private final Method setBackdropKeepAliveMethod;
    private final Method setTabsMethod;
    private final Method setSelectedOnlyMethod;
    private final Method setTabFillsMethod;
    private final Method setTabAvatarsMethod;
    private final Method setTabKeepLineMethod;
    private final Method setPlusMethod;
    private final Method setBadgesMethod;
    private final Method setBadgeTextsMethod;
    private final Method setBadgeImagesMethod;
    private final Method setPlusCameraMethod;
    private final Method setPlusSquareMethod;
    private final Method setPlusWideMethod;
    private final Method setIconBounceMethod;
    private final Method setIconSizesMethod;
    private final Method setLabelTextSizeSpMethod;
    private final Method setSelectedLabelColorMethod;
    private final Method setUnselectedLabelColorMethod;
    private final Method setCapsuleSurfaceAlphaMethod;
    private final Method setSelectedLabelGradientMethod;
    private final Method setFeedCollapsedMethod;
    private final Method setSideRailMethod;
    private final Method setSideRailBackdropMethod;
    private final Method setAppearanceMethod;
    private final Method setOnDraggingChangedMethod;
    private final Method isBrokenMethod;
    private final Method hasDrawnMethod;
    private final Method disposeMethod;

    private boolean disposed;

    private IsoDock(View view, Class<?> iso) throws NoSuchMethodException {
        this.view = view;
        this.setGeometryMethod = iso.getMethod("setGeometry", Rect.class, Rect.class, Rect.class);
        this.setFanMethod = iso.getMethod("setFan", boolean.class, Rect.class, boolean.class);
        this.setBackdropMethod = iso.getMethod("setBackdrop", Bitmap.class);
        Method backdropVideo = null;
        try {
            backdropVideo = iso.getMethod("setBackdrop", Bitmap.class, boolean.class);
        } catch (Throwable ignored) {
        }
        this.setBackdropVideoMethod = backdropVideo;
        this.clearBackdropMethod = iso.getMethod("clearBackdrop");
        Method suppressed = null;
        try {
            suppressed = iso.getMethod("setBackdropSuppressed", boolean.class);
        } catch (Throwable ignored) {
        }
        this.setBackdropSuppressedMethod = suppressed;
        Method keepAlive = null;
        try {
            keepAlive = iso.getMethod("setBackdropKeepAlive", boolean.class);
        } catch (Throwable ignored) {
        }
        this.setBackdropKeepAliveMethod = keepAlive;
        this.setTabsMethod = iso.getMethod("setTabs", String[].class, Bitmap[].class, int.class);
        Method selectedOnly = null;
        try {
            selectedOnly = iso.getMethod("setSelectedOnly", int.class);
        } catch (Throwable ignored) {
        }
        this.setSelectedOnlyMethod = selectedOnly;
        this.setTabFillsMethod = iso.getMethod("setTabFills", Bitmap[].class, boolean[].class);
        Method avatars = null;
        try {
            avatars = iso.getMethod("setTabAvatars", boolean[].class);
        } catch (Throwable ignored) {
        }
        this.setTabAvatarsMethod = avatars;
        Method keepLine = null;
        try {
            keepLine = iso.getMethod("setTabKeepLineColors", boolean[].class);
        } catch (Throwable ignored) {
        }
        this.setTabKeepLineMethod = keepLine;
        this.setPlusMethod = iso.getMethod("setPlus", int.class, int.class);
        this.setBadgesMethod = iso.getMethod("setBadges", int[].class);
        Method badgeTexts = null;
        try {
            badgeTexts = iso.getMethod("setBadgeTexts", String[].class);
        } catch (Throwable ignored) {
        }
        this.setBadgeTextsMethod = badgeTexts;
        Method badgeImages = null;
        try {
            badgeImages = iso.getMethod("setBadgeImages", Bitmap[].class);
        } catch (Throwable ignored) {
        }
        this.setBadgeImagesMethod = badgeImages;
        Method cam = null;
        try {
            cam = iso.getMethod("setPlusCamera", boolean.class);
        } catch (Throwable ignored) {
        }
        this.setPlusCameraMethod = cam;
        Method sq = null;
        try {
            sq = iso.getMethod("setPlusSquare", boolean.class);
        } catch (Throwable ignored) {
        }
        this.setPlusSquareMethod = sq;
        Method wide = null;
        try {
            wide = iso.getMethod("setPlusWide", boolean.class);
        } catch (Throwable ignored) {
        }
        this.setPlusWideMethod = wide;
        Method bounce = null;
        try {
            bounce = iso.getMethod("setIconBounce", boolean.class);
        } catch (Throwable ignored) {
        }
        this.setIconBounceMethod = bounce;
        Method sizes = null;
        try {
            sizes = iso.getMethod("setIconSizes", float[].class);
        } catch (Throwable ignored) {
        }
        this.setIconSizesMethod = sizes;
        Method labelSize = null;
        try {
            labelSize = iso.getMethod("setLabelTextSizeSp", float.class);
        } catch (Throwable ignored) {
        }
        this.setLabelTextSizeSpMethod = labelSize;
        Method selLabel = null;
        try {
            selLabel = iso.getMethod("setSelectedLabelColor", int.class);
        } catch (Throwable ignored) {
        }
        this.setSelectedLabelColorMethod = selLabel;
        Method unselLabel = null;
        try {
            unselLabel = iso.getMethod("setUnselectedLabelColor", int.class);
        } catch (Throwable ignored) {
        }
        this.setUnselectedLabelColorMethod = unselLabel;
        Method capAlpha = null;
        try {
            capAlpha = iso.getMethod("setCapsuleSurfaceAlpha", float.class);
        } catch (Throwable ignored) {
        }
        this.setCapsuleSurfaceAlphaMethod = capAlpha;
        Method selGrad = null;
        try {
            selGrad = iso.getMethod("setSelectedLabelGradient", int[].class);
        } catch (Throwable ignored) {
        }
        this.setSelectedLabelGradientMethod = selGrad;
        Method feed = null;
        try {
            feed = iso.getMethod("setFeedCollapsed", boolean.class);
        } catch (Throwable ignored) {
        }
        this.setFeedCollapsedMethod = feed;
        Method rail = null;
        try {
            rail = iso.getMethod("setSideRail", Rect.class, Rect[].class, Bitmap[].class);
        } catch (Throwable ignored) {
        }
        this.setSideRailMethod = rail;
        Method railBackdrop = null;
        try {
            railBackdrop = iso.getMethod("setSideRailBackdrop", Bitmap.class, Rect.class, boolean.class);
        } catch (Throwable ignored) {
        }
        this.setSideRailBackdropMethod = railBackdrop;
        this.setAppearanceMethod = iso.getMethod("setAppearance", boolean.class, int.class);
        Method dragging = null;
        try {
            dragging = iso.getMethod("setOnDraggingChanged", Consumer.class);
        } catch (Throwable ignored) {
        }
        this.setOnDraggingChangedMethod = dragging;
        this.isBrokenMethod = iso.getMethod("isBroken");
        this.hasDrawnMethod = iso.getMethod("hasDrawn");
        this.disposeMethod = iso.getMethod("dispose");
    }

    /**
     * 热重载：把隔离渲染器的缓存（类 + 解出的 native 库路径）丢掉。
     *
     * 这一个类加载器里装着 Compose/Miuix 那一整套，旧代不释放的话会一直挂着
     * 旧模块类加载器的引用，新代再解一份，内存里就有两套渲染器（双份挂载的根）。
     * modulePathHint 属于「模块 APK 在哪」，换代后仍有效，保留。
     */
    static void resetForReload() {
        isoClass = null;
        libPath = null;
        lastFailureAt = 0L;
    }

    public static void setModulePath(String path) {
        if (path != null && !path.isEmpty()) modulePathHint = path;
    }

    /**
     * 建一个在隔离类加载器里跑的玻璃层。任何一步失败都返回 null，
     * 由调用方保留抖音原生底栏，绝不在宿主里硬塞一套可能撞版本的 Compose。
     */
    public static IsoDock create(Context context, Consumer<String> log, IntConsumer onTab, Runnable onPlus,
                          Runnable onLongPress, Runnable onFanToggle, Runnable onFeedExpand,
                          Consumer<android.graphics.Canvas> hostPainter) {
        if (context == null) return null;
        Class<?> iso = isoClass;
        if (iso == null) {
            // 刚失败过就别每次都重撞一遍：抖音切页面很频繁，重试要节流。
            long now = SystemClock.uptimeMillis();
            if (lastFailureAt != 0L && now - lastFailureAt < RETRY_AFTER_MS) return null;
            String apk = moduleApk(context);
            if (apk == null) {
                lastFailureAt = now;
                log.accept("找不到模块 APK 路径，无法启动隔离渲染");
                return null;
            }
            try {
                File opt = new File(context.getCodeCacheDir(), OPT_DIR);
                if (!opt.isDirectory() && !opt.mkdirs()) {
                    log.accept("隔离加载目录不可写：" + opt);
                }
                String libs = nativeLibraryDir(context, apk, opt, log);
                iso = loadClass(apk, opt, libs, log);
                if (iso == null) {
                    lastFailureAt = now;
                    return null;
                }
                isoClass = iso;
                lastFailureAt = 0L;
            } catch (Throwable t) {
                lastFailureAt = now;
                log.accept("隔离加载失败：" + t);
                return null;
            }
        }
        try {
            Method create = iso.getMethod("create", Context.class,
                    Consumer.class, IntConsumer.class, Runnable.class, Runnable.class,
                    Runnable.class, Runnable.class, Consumer.class);
            Object overlay = create.invoke(null, context, log, onTab, onPlus, onLongPress,
                    onFanToggle, onFeedExpand, hostPainter);
            if (!(overlay instanceof View)) {
                log.accept("隔离类没有返回 View：" + overlay);
                return null;
            }
            return new IsoDock((View) overlay, iso);
        } catch (Throwable t) {
            log.accept("玻璃层创建失败：" + t);
            return null;
        }
    }

    /** 先用 DexClassLoader（可指定 native 库目录），不行再用 PathClassLoader 兜一次。 */
    private static Class<?> loadClass(String apk, File opt, String libs, Consumer<String> log) {
        Throwable first = null;
        try {
            ClassLoader loader = new DexClassLoader(apk, opt.getAbsolutePath(), libs, null);
            return Class.forName(ISO_CLASS, true, loader);
        } catch (Throwable t) {
            first = t;
        }
        try {
            ClassLoader loader = new PathClassLoader(apk, null);
            Class<?> found = Class.forName(ISO_CLASS, true, loader);
            log.accept("DexClassLoader 失败（" + first + "），PathClassLoader 已装载成功");
            return found;
        } catch (Throwable second) {
            log.accept("隔离加载失败：DexClassLoader=" + first + "；PathClassLoader=" + second);
            return null;
        }
    }

    /**
     * Compose 的 androidx.graphics.path 需要 libandroidx.graphics.path.so。
     *
     * DexClassLoader 的 librarySearchPath 只认**真实目录**，`apk!/lib/abi` 这种写法
     * 在 ART 上是无效路径，System.loadLibrary 会直接 UnsatisfiedLinkError，
     * 而这个错误发生在第一帧绘制里，表现就是「玻璃自己消失」。
     * 所以这里把 APK 里的 .so 解到缓存目录，拿目录路径交给加载器。
     */
    private static String nativeLibraryDir(Context context, String apk, File opt,
                                           Consumer<String> log) {
        String cached = libPath;
        if (cached != null) return cached;

        // 1) 优先用系统已经给模块装好的 nativeLibraryDir。
        try {
            ApplicationInfo info = context.getPackageManager().getApplicationInfo(Glass.PKG, 0);
            if (info != null && info.nativeLibraryDir != null) {
                File dir = new File(info.nativeLibraryDir);
                if (dir.isDirectory()) {
                    libPath = dir.getAbsolutePath();
                    return libPath;
                }
            }
        } catch (Throwable ignored) {
            // Android 11+ 包可见性限制，查不到就自己解。
        }

        // 2) 自己从 APK 里解出来。
        File outDir = new File(opt, LIB_DIR);
        try {
            if (!outDir.isDirectory() && !outDir.mkdirs()) {
                log.accept("native 库目录不可写：" + outDir);
                return null;
            }
            String abi = primaryAbi();
            ZipFile zip = new ZipFile(apk);
            try {
                String prefix = "lib/" + abi + "/";
                java.util.Enumeration<? extends ZipEntry> entries = zip.entries();
                int count = 0;
                while (entries.hasMoreElements()) {
                    ZipEntry entry = entries.nextElement();
                    String name = entry.getName();
                    if (!name.startsWith(prefix) || !name.endsWith(".so")) continue;
                    File target = new File(outDir, new File(name).getName());
                    if (target.isFile() && target.length() > 0) {
                        count++;
                        continue;
                    }
                    InputStream in = zip.getInputStream(entry);
                    OutputStream out = new FileOutputStream(target);
                    try {
                        byte[] buffer = new byte[8192];
                        int read;
                        while ((read = in.read(buffer)) > 0) out.write(buffer, 0, read);
                    } finally {
                        try {
                            out.close();
                        } catch (Throwable ignored) {
                        }
                        try {
                            in.close();
                        } catch (Throwable ignored) {
                        }
                    }
                    count++;
                }
                if (count > 0) log.accept("已从模块 APK 解出 " + count + " 个 native 库");
            } finally {
                try {
                    zip.close();
                } catch (Throwable ignored) {
                }
            }
            libPath = outDir.getAbsolutePath();
            return libPath;
        } catch (Throwable t) {
            log.accept("解 native 库失败：" + t);
            return null;
        }
    }

    @Override
    public void setGeometry(Rect region, Rect tabs, Rect plus) {
        invoke(setGeometryMethod, "setGeometry", region, tabs, plus);
    }

    @Override
    public boolean supportsFan() {
        return true;
    }

    @Override
    public void setFan(boolean enabled, Rect anchor, boolean open) {
        if (setFanMethod == null) return;
        invoke(setFanMethod, "setFan", enabled, anchor, open);
    }

    @Override
    public void setBackdrop(Bitmap bitmap) {
        invoke(setBackdropMethod, "setBackdrop", bitmap);
    }

    @Override
    public void setBackdrop(Bitmap bitmap, boolean videoComposite) {
        if (setBackdropVideoMethod == null) {
            setBackdrop(bitmap);
            return;
        }
        invoke(setBackdropVideoMethod, "setBackdrop", bitmap, videoComposite);
    }

    /** 采样整片发黑时清掉背景图，别让玻璃变成一块黑玻璃。 */
    @Override
    public void clearBackdrop() {
        invoke(clearBackdropMethod, "clearBackdrop");
    }

    @Override
    public void setBackdropSuppressed(boolean suppressed) {
        if (setBackdropSuppressedMethod == null) return;
        invoke(setBackdropSuppressedMethod, "setBackdropSuppressed", suppressed);
    }

    @Override
    public void setBackdropKeepAlive(boolean keepAlive) {
        if (setBackdropKeepAliveMethod == null) return;
        invoke(setBackdropKeepAliveMethod, "setBackdropKeepAlive", keepAlive);
    }

    /** 隐藏玻璃背景 / 深浅模式：玻璃浓淡固定为默认那一档。 */
    @Override
    public void setAppearance(boolean hideBackground, int themeMode) {
        invoke(setAppearanceMethod, "setAppearance", hideBackground, themeMode);
    }

    @Override
    public void setTabs(String[] labels, Bitmap[] icons, int selected) {
        invoke(setTabsMethod, "setTabs", labels, icons, selected);
    }

    @Override
    public void setSelectedOnly(int selected) {
        if (setSelectedOnlyMethod == null) return;
        invoke(setSelectedOnlyMethod, "setSelectedOnly", selected);
    }

    @Override
    public void setTabFills(Bitmap[] fills, boolean[] keepColor) {
        invoke(setTabFillsMethod, "setTabFills", fills, keepColor);
    }

    @Override
    public void setTabAvatars(boolean[] avatars) {
        if (setTabAvatarsMethod == null) return;
        invoke(setTabAvatarsMethod, "setTabAvatars", (Object) avatars);
    }

    @Override
    public void setTabKeepLineColors(boolean[] keepLine) {
        if (setTabKeepLineMethod == null) return;
        invoke(setTabKeepLineMethod, "setTabKeepLineColors", (Object) keepLine);
    }

    @Override
    public void setPlus(int color, int inlineIndex) {
        invoke(setPlusMethod, "setPlus", color, inlineIndex);
    }

    @Override
    public void setBadges(int[] counts) {
        invoke(setBadgesMethod, "setBadges", (Object) counts);
    }

    @Override
    public void setBadgeTexts(String[] texts) {
        if (setBadgeTextsMethod == null) return;
        invoke(setBadgeTextsMethod, "setBadgeTexts", (Object) texts);
    }

    @Override
    public void setBadgeImages(Bitmap[] images) {
        if (setBadgeImagesMethod == null) return;
        invoke(setBadgeImagesMethod, "setBadgeImages", (Object) images);
    }

    @Override
    public void setPlusCamera(boolean on) {
        if (setPlusCameraMethod == null) return;
        invoke(setPlusCameraMethod, "setPlusCamera", on);
    }

    @Override
    public void setPlusSquare(boolean on) {
        if (setPlusSquareMethod == null) return;
        invoke(setPlusSquareMethod, "setPlusSquare", on);
    }

    @Override
    public void setPlusWide(boolean on) {
        if (setPlusWideMethod == null) return;
        invoke(setPlusWideMethod, "setPlusWide", on);
    }

    @Override
    public void setIconBounce(boolean on) {
        if (setIconBounceMethod == null) return;
        invoke(setIconBounceMethod, "setIconBounce", on);
    }

    @Override
    public void setIconSizes(float[] sizesDp) {
        if (setIconSizesMethod == null) return;
        invoke(setIconSizesMethod, "setIconSizes", sizesDp);
    }

    @Override
    public void setLabelTextSizeSp(float sizeSp) {
        if (setLabelTextSizeSpMethod == null) return;
        invoke(setLabelTextSizeSpMethod, "setLabelTextSizeSp", sizeSp);
    }

    @Override
    public void setSelectedLabelColor(int color) {
        if (setSelectedLabelColorMethod == null) return;
        invoke(setSelectedLabelColorMethod, "setSelectedLabelColor", color);
    }

    @Override
    public void setUnselectedLabelColor(int color) {
        if (setUnselectedLabelColorMethod == null) return;
        invoke(setUnselectedLabelColorMethod, "setUnselectedLabelColor", color);
    }

    @Override
    public void setCapsuleSurfaceAlpha(float alpha) {
        if (setCapsuleSurfaceAlphaMethod == null) return;
        invoke(setCapsuleSurfaceAlphaMethod, "setCapsuleSurfaceAlpha", alpha);
    }

    @Override
    public void setSelectedLabelGradient(int[] colors) {
        if (setSelectedLabelGradientMethod == null) return;
        invoke(setSelectedLabelGradientMethod, "setSelectedLabelGradient",
                new Object[]{colors});
    }

    @Override
    public void setFeedCollapsed(boolean collapsed) {
        if (setFeedCollapsedMethod == null) return;
        invoke(setFeedCollapsedMethod, "setFeedCollapsed", collapsed);
    }



    @Override
    public void setSideRail(Rect rect, Rect[] itemRects, Bitmap[] items) {
        if (setSideRailMethod == null) return;
        invoke(setSideRailMethod, "setSideRail", rect, itemRects, items);
    }

    @Override
    public void setSideRailBackdrop(Bitmap bitmap, Rect rect, boolean videoComposite) {
        if (setSideRailBackdropMethod == null) return;
        invoke(setSideRailBackdropMethod, "setSideRailBackdrop", bitmap, rect, videoComposite);
    }

    @Override
    public void setOnDraggingChanged(Consumer<Boolean> listener) {
        if (setOnDraggingChangedMethod == null) return;
        invoke(setOnDraggingChangedMethod, "setOnDraggingChanged", listener);
    }

    @Override
    public boolean isBroken() {
        Object value = invoke(isBrokenMethod, "isBroken");
        return value instanceof Boolean && (Boolean) value;
    }

    @Override
    public boolean hasDrawn() {
        Object value = invoke(hasDrawnMethod, "hasDrawn");
        return value instanceof Boolean && (Boolean) value;
    }

    @Override
    public void dispose() {
        if (disposed) return;
        disposed = true;
        invoke(disposeMethod, "dispose");
    }

    private Object invoke(Method method, String what, Object... args) {
        if (method == null || disposed && !"dispose".equals(what)) return null;
        try {
            return method.invoke(view, args);
        } catch (Throwable t) {
            Glass.warnOnce("iso-" + what, "玻璃层调用 " + what + " 失败: " + t);
            return null;
        }
    }

    /** 模块 APK 在哪：先问 LSPosed，再翻自己的类加载器，再看类来源，最后问包管理器。 */
    /** 给图标资源加载用：拿模块本体的 APK 路径。 */
    public static String moduleApkPath(Context context) {
        return moduleApk(context);
    }

    private static String moduleApk(Context context) {
        String hint = modulePathHint;
        if (isFile(hint)) return hint;

        // LSPosed 的 modulePath 字段在个别版本上没有 / 名字不同。
        // 模块自己的类是从「装进本进程的模块 APK」里加载的，
        // 顺着自己的 BaseDexClassLoader 一定能把那个 APK 翻出来。
        String fromLoader = findInOwnClassLoader();
        if (fromLoader != null) return fromLoader;

        try {
            CodeSource source = Glass.class.getProtectionDomain().getCodeSource();
            if (source != null && source.getLocation() != null) {
                String path = Uri.decode(source.getLocation().getPath());
                if (isFile(path)) return path;
            }
        } catch (Throwable ignored) {
        }

        try {
            ApplicationInfo info = context.getPackageManager()
                    .getApplicationInfo(Glass.PKG, 0);
            if (info != null && isFile(info.sourceDir)) return info.sourceDir;
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static String findInOwnClassLoader() {
        try {
            ClassLoader loader = Glass.class.getClassLoader();
            java.lang.reflect.Field pathListField = Class
                    .forName("dalvik.system.BaseDexClassLoader")
                    .getDeclaredField("pathList");
            pathListField.setAccessible(true);
            Object pathList = pathListField.get(loader);
            if (pathList == null) return null;
            java.lang.reflect.Field elementsField =
                    pathList.getClass().getDeclaredField("dexElements");
            elementsField.setAccessible(true);
            Object[] elements = (Object[]) elementsField.get(pathList);
            if (elements == null) return null;
            for (Object element : elements) {
                String path = elementPath(element);
                if (path != null && path.endsWith(".apk") && isFile(path)) return path;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static String elementPath(Object element) {
        if (element == null) return null;
        try {
            java.lang.reflect.Field field = element.getClass().getDeclaredField("path");
            field.setAccessible(true);
            Object value = field.get(element);
            if (value instanceof File) return ((File) value).getAbsolutePath();
        } catch (Throwable ignored) {
        }
        try {
            java.lang.reflect.Field field = element.getClass().getDeclaredField("dexFile");
            field.setAccessible(true);
            Object dex = field.get(element);
            if (dex != null) {
                Method getName = dex.getClass().getDeclaredMethod("getName");
                getName.setAccessible(true);
                Object value = getName.invoke(dex);
                if (value instanceof String) return (String) value;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static boolean isFile(String path) {
        if (path == null || path.isEmpty()) return false;
        try {
            File file = new File(path);
            return file.isFile() && file.length() > 0;
        } catch (Throwable t) {
            return false;
        }
    }

    private static String primaryAbi() {
        String[] abis = Build.SUPPORTED_ABIS;
        return abis != null && abis.length > 0 && abis[0] != null ? abis[0] : "arm64-v8a";
    }
}
