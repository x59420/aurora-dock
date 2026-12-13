package com.aurora.dock;

import com.aurora.dock.apps.HostPolicy;
import com.aurora.dock.apps.HostRegistry;

/**
 * 宿主策略的门面。
 *
 * 以前这里是一张 Map + 一行 {@code put(Hosts.PDD, new PddHostPolicy())}，
 * 等于在平台层又留了一份「按包名认人」的表。现在只问 {@link HostRegistry}：
 * 每家的策略写在它自己的包里（例如 {@code apps/pdd/PddPolicy.java}）。
 */
final class HostPolicies {

    private HostPolicies() {}

    static HostPolicy of(String pkg) {
        return HostRegistry.of(pkg).policy();
    }
}
