package com.hoverbar.app;

import com.hoverbar.app.apps.HostRegistry;

import java.util.ArrayList;
import java.util.List;

/**
 * 宿主清单门面：只给设置页/日志/作用域用。
 * 干净重写后没有能力位转发——宿主判据在各家 Spec，机制在 NativeBarDock。
 */
public final class Hosts {

    public static final String WX = "com.tencent.mm";
    public static final String QQ = "com.tencent.mobileqq";

    private Hosts() {}

    public static String[] all() {
        NativeBarDock.Spec[] ps = HostRegistry.all();
        String[] out = new String[ps.length];
        for (int i = 0; i < ps.length; i++) out[i] = ps[i].pkg();
        return out;
    }

    public static int count() { return HostRegistry.all().length; }

    public static boolean isHost(String pkg) {
        return pkg != null && HostRegistry.of(pkg).pkg().equals(pkg);
    }

    public static String label(String pkg) { return HostRegistry.of(pkg).label(); }
    public static String shortName(String pkg) { return HostRegistry.of(pkg).shortName(); }
    public static String desc(String pkg) { return HostRegistry.of(pkg).desc(); }
    public static int accent(String pkg) { return HostRegistry.of(pkg).accent(); }

    public static String[] categories() {
        List<String> out = new ArrayList<>();
        for (NativeBarDock.Spec s : HostRegistry.all()) {
            if (!out.contains(s.category())) out.add(s.category());
        }
        return out.toArray(new String[0]);
    }

    public static String[] hostsOf(String category) {
        List<String> out = new ArrayList<>();
        for (NativeBarDock.Spec s : HostRegistry.all()) {
            if (s.category().equals(category)) out.add(s.pkg());
        }
        return out.toArray(new String[0]);
    }
}
