package io.github.offlineglass.hook.compat;

import android.util.Log;
import java.lang.reflect.Executable;
import java.lang.reflect.Member;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * LiquidTab v2.2.0 compat 桥的 HoverBar 后端：上游本体走 libxposed API 101，
 * HoverBar 宿主是 de.robv API 82，这里把同一套 hookMethod/hookAllMethods/log
 * 语义转到 de.robv XposedBridge，移植文件 import 与调用一字不改。
 */
public final class XposedBridge {
    private XposedBridge() {}

    public static Set<XC_MethodHook.Unhook> hookAllMethods(Class<?> type, String name, XC_MethodHook callback) {
        Set<XC_MethodHook.Unhook> handles = new LinkedHashSet<>();
        for (java.lang.reflect.Method method : type.getDeclaredMethods()) {
            if (method.getName().equals(name)) handles.add(hook(method, callback));
        }
        return handles;
    }

    public static Set<XC_MethodHook.Unhook> hookAllConstructors(Class<?> type, XC_MethodHook callback) {
        Set<XC_MethodHook.Unhook> handles = new LinkedHashSet<>();
        for (java.lang.reflect.Constructor<?> constructor : type.getDeclaredConstructors()) {
            handles.add(hook(constructor, callback));
        }
        return handles;
    }

    public static XC_MethodHook.Unhook hookMethod(Member member, XC_MethodHook callback) {
        if (!(member instanceof Executable)) {
            throw new IllegalArgumentException("Only methods and constructors can be hooked");
        }
        return hook((Executable) member, callback);
    }

    private static XC_MethodHook.Unhook hook(Executable executable, XC_MethodHook callback) {
        de.robv.android.xposed.XC_MethodHook.Unhook handle =
                de.robv.android.xposed.XposedBridge.hookMethod(executable,
                        new de.robv.android.xposed.XC_MethodHook() {
                            @Override
                            protected void beforeHookedMethod(MethodHookParam param) throws Throwable {
                                XC_MethodHook.MethodHookParam p = wrap(param);
                                try {
                                    callback.beforeHookedMethod(p);
                                } catch (Throwable error) {
                                    log("before callback failed: " + error);
                                    return;
                                }
                                param.args = p.args;
                                if (p.returnEarly) {
                                    if (p.hasThrowable()) param.setThrowable(p.getThrowable());
                                    else param.setResult(p.getResult());
                                }
                            }

                            @Override
                            protected void afterHookedMethod(MethodHookParam param) throws Throwable {
                                XC_MethodHook.MethodHookParam p = wrap(param);
                                p.outcome(param.getResult(), param.getThrowable());
                                Object previous = p.getResult();
                                Throwable previousError = p.getThrowable();
                                try {
                                    callback.afterHookedMethod(p);
                                } catch (Throwable error) {
                                    log("after callback failed: " + error);
                                    p.outcome(previous, previousError);
                                }
                                if (p.hasThrowable()) param.setThrowable(p.getThrowable());
                                else param.setResult(p.getResult());
                            }

                            private XC_MethodHook.MethodHookParam wrap(MethodHookParam param) {
                                XC_MethodHook.MethodHookParam p = new XC_MethodHook.MethodHookParam();
                                p.thisObject = param.thisObject;
                                p.args = param.args;
                                return p;
                            }
                        });
        return new XC_MethodHook.Unhook(handle::unhook);
    }

    public static void log(String message) {
        Log.i("LiquidTab", message);
        try {
            com.hoverbar.app.Glass.logPublic("抖音上游:" + message);
        } catch (Throwable ignored) {
        }
    }
}
