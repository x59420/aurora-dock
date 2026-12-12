package com.aurora.dock;

import java.util.HashMap;
import java.util.Map;

/**
 * 宿主策略注册表（0.1.113）。
 *
 * 加一家：写一个 {@link HostPolicy} 子类，在这里 put 一行。通用代码不改。
 */
final class HostPolicies {

    private HostPolicies() {}

    private static final HostPolicy GENERIC = new HostPolicy() { };

    private static final Map<String, HostPolicy> TABLE = new HashMap<String, HostPolicy>();

    static {
        TABLE.put(Hosts.PDD, new PddHostPolicy());
        TABLE.put(Hosts.TXF, new TxfHostPolicy());
    }

    static HostPolicy of(String pkg) {
        if (pkg == null) return GENERIC;
        HostPolicy p = TABLE.get(pkg);
        return p == null ? GENERIC : p;
    }
}
