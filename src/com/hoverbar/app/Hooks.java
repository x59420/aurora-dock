package com.hoverbar.app;

import java.lang.reflect.Constructor;
import java.lang.reflect.Executable;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

import io.github.libxposed.api.XposedInterface;

/**
 * 平台机制件：libxposed API 102 的模块句柄 + 反射查找。
 *
 * <p>这里只有两件事，都是「机制」不是「某家的判据」：
 * <ul>
 *   <li>{@link #api()} 当前进程里这一代模块实例（框架在
 *       {@code onPackageReady} 之前就把它交给我们了）。所有钩子都从这个句柄
 *       走 {@code hook(executable).intercept(chain -> ...)}；</li>
 *   <li>{@link #method}/{@link #ctor}/{@link #cls} 沿父类找方法、按名字找类。
 *       走的都是 {@link java.lang.reflect} 原生 API，和旧框架那套
 *       {@code XposedHelpers}/{@code XposedInterface.Hooker} 没有任何继承或包装关系。</li>
 * </ul>
 *
 * <p>语义对齐（迁移前旧框架的行为，逐条保留）：
 * <ul>
 *   <li>{@link #method} 沿父类链往上找，找到第一个声明即返回；找不到抛
 *       {@link NoSuchMethodError}（旧实现同样抛 Error，调用点的
 *       {@code catch (Throwable)} 照旧兜得住）；</li>
 *   <li>{@link #cls}/{@link #clsOrNull} 用 {@code Class.forName(name, false, cl)}
 *       —— 不触发 static 初始化，和旧实现一致；</li>
 *   <li>访问检查一律放开（{@code setAccessible(true)}），宿主私有方法同样能挂。</li>
 * </ul>
 */
public final class Hooks {

    /** 这一代模块实例；{@link #bind} 在 onModuleLoaded 里赋一次，热重载后由新代重新赋。 */
    private static volatile XposedInterface api;
    /** 当前进程名（onModuleLoaded 时框架给的快照，全进程不变）。 */
    private static volatile String processName = "";

    private Hooks() {
    }

    /** 模块装载时绑定本代实例（只由模块入口调用）。 */
    static void bind(XposedInterface module, String process) {
        api = module;
        processName = process == null ? "" : process;
    }

    /** 当前这代模块实例。 */
    public static XposedInterface api() {
        XposedInterface module = api;
        if (module == null) {
            // 只可能在 framework 还没回调 onModuleLoaded 时被调用；宁可炸也别静默挂不上钩子。
            throw new IllegalStateException("Hooks.api() 在模块装载完成前被调用");
        }
        return module;
    }

    /** 当前进程名（宿主子进程判断用，等同旧框架 LoadPackageParam.processName）。 */
    public static String processName() {
        return processName;
    }

    /** 挂一个方法 / 构造器：{@code hook(m).intercept(chain -> ...)}。 */
    public static XposedInterface.HookBuilder hook(Executable executable) {
        return api().hook(executable);
    }

    /**
     * 沿父类链找方法声明（旧 findAndHookMethod 的查找口径）。
     *
     * @throws NoSuchMethodError 找不到时（与旧实现一致，是 Error 不是异常）
     */
    public static Method method(Class<?> clazz, String name, Class<?>... parameterTypes) {
        for (Class<?> k = clazz; k != null; k = k.getSuperclass()) {
            try {
                Method method = k.getDeclaredMethod(name, parameterTypes);
                method.setAccessible(true);
                return method;
            } catch (NoSuchMethodException ignored) {
                // 继续往父类找
            }
        }
        throw new NoSuchMethodError(describe(clazz, name, parameterTypes));
    }

    /** 找构造器（旧 findAndHookConstructor 的查找口径）。 */
    public static Constructor<?> ctor(Class<?> clazz, Class<?>... parameterTypes) {
        try {
            Constructor<?> ctor = clazz.getDeclaredConstructor(parameterTypes);
            ctor.setAccessible(true);
            return ctor;
        } catch (NoSuchMethodException e) {
            throw new NoSuchMethodError(describe(clazz, "<init>", parameterTypes));
        }
    }

    /** 按名字找类（旧 findClass 的口径：不初始化，找不到抛 Error）。 */
    public static Class<?> cls(String name, ClassLoader classLoader) {
        if (name == null) throw new NoSuchMethodError("class name == null");
        try {
            return Class.forName(name, false, classLoader);
        } catch (ClassNotFoundException e) {
            NoClassDefFoundError error = new NoClassDefFoundError(name);
            error.initCause(e);
            throw error;
        }
    }

    /** 按名字找类，找不到返回 null（旧 findClassIfExists 的口径）。 */
    public static Class<?> clsOrNull(String name, ClassLoader classLoader) {
        try {
            return cls(name, classLoader);
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** 静态方法调用（旧 callStaticMethod 的口径）。 */
    public static Object callStatic(Class<?> clazz, String name, Object... args) throws Throwable {
        Class<?>[] types = new Class<?>[args == null ? 0 : args.length];
        for (int i = 0; i < types.length; i++) {
            types[i] = args[i] == null ? Object.class : args[i].getClass();
        }
        Method method = null;
        for (Class<?> k = clazz; k != null && method == null; k = k.getSuperclass()) {
            for (Method candidate : k.getDeclaredMethods()) {
                if (!candidate.getName().equals(name)) continue;
                if (!assignable(candidate.getParameterTypes(), types)) continue;
                method = candidate;
                break;
            }
        }
        if (method == null) throw new NoSuchMethodError(describe(clazz, name, types));
        method.setAccessible(true);
        try {
            return method.invoke(null, args);
        } catch (InvocationTargetException e) {
            throw e.getCause();
        }
    }

    private static boolean assignable(Class<?>[] formal, Class<?>[] actual) {
        if (formal.length != actual.length) return false;
        for (int i = 0; i < formal.length; i++) {
            if (actual[i] == null) return !formal[i].isPrimitive();
            if (formal[i].isPrimitive()) {
                if (!boxed(formal[i]).isAssignableFrom(actual[i])) return false;
            } else if (!formal[i].isAssignableFrom(actual[i])) {
                return false;
            }
        }
        return true;
    }

    private static Class<?> boxed(Class<?> primitive) {
        if (primitive == int.class) return Integer.class;
        if (primitive == long.class) return Long.class;
        if (primitive == boolean.class) return Boolean.class;
        if (primitive == float.class) return Float.class;
        if (primitive == double.class) return Double.class;
        if (primitive == short.class) return Short.class;
        if (primitive == byte.class) return Byte.class;
        if (primitive == char.class) return Character.class;
        return Void.class;
    }

    private static String describe(Class<?> clazz, String name, Class<?>[] types) {
        StringBuilder sb = new StringBuilder();
        sb.append(clazz == null ? "null" : clazz.getName()).append('#').append(name).append('(');
        if (types != null) {
            for (int i = 0; i < types.length; i++) {
                if (i > 0) sb.append(',');
                sb.append(types[i] == null ? "null" : types[i].getName());
            }
        }
        return sb.append(')').toString();
    }
}
