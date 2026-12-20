package com.hoverbar.app.apps.instagram;
// 平台层拆分回归分类（2026-12-17 用户定）：DexContract 的Instagram自家一份，只服务本家；liquid 纯显示件不动。

import com.hoverbar.app.Glass;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * DEX 语义契约解析（抗宿主改名/混淆，LiquidTab 第 15 项借鉴方法自研实现）。
 *
 * <p>问题：少数宿主锚点必须 hook 宿主自己的类（播放器容器、实验管理器等），
 * 类名写死后宿主一改名/换混淆规则就失效，只能回落帧捕获/几何压制。
 * 本机制把「写死类名」换成「声明语义契约，运行时反推」：
 *
 * <ol>
 *   <li><b>快路</b>：契约声明的已知类名直接 {@code Class.forName(name, false, cl)}
 *       （不触发 static init），命中即返回——与改版前行为完全一致，零扫描开销。
 *       只有已知名全部落空（今天必然失效的情形）才进扫描路。</li>
 *   <li><b>枚举</b>：从宿主 ClassLoader 的 DexPathList 取全部 dex（含 split），
 *       只读类名字符串（DexFile.entries），不加载任何类、不触发 static init。</li>
 *   <li><b>名字打分预筛</b>：包前缀 / 简单名精确 / 简单名包含 / 驼峰词元重叠
 *       多信号打分，取前 {@link #POOL_MAX} 个候选进结构校验；
 *       排除名单、内部类惩罚在这一层生效。</li>
 *   <li><b>结构校验（门控）</b>：候选才 findClass（initialize=false），逐项核
 *       父类链 / 接口 / 方法名+签名 / 方法形状 / 字段名+类型 / 构造器形状 /
 *       枚举常量 / 自定义校验器。门控项必须全过，任一不过即淘汰；
 *       过门控再按信号强度计分。</li>
 *   <li><b>歧义拒选</b>：最高分须过最低分线，且与第二名拉开
 *       {@link #AMBIGUITY_MARGIN} 分，否则宁可返回 null 回落现有
 *       结构锚点/几何/帧捕获，也绝不挂错类——挂错类的代价（拨错参数、
 *       改错开关）远大于不生效。</li>
 *   <li><b>预算封顶</b>：类名枚举上限、总时长上限、候选加载上限三重封顶，
 *       超限即停并用已评估结果判定（日志注明不完整）；全程吞异常，
 *       任何失败都只是「没认到」，绝不连累宿主。</li>
 *   <li><b>缓存</b>：按 ClassLoader + 契约 id 缓存；正结果进程内永久，
 *       负结果 {@link #NEGATIVE_TTL_MS} 后可重试（给晚加载的 dex 留机会，
 *       又不在热路径反复扫）。</li>
 * </ol>
 *
 * <p>契约由各家在自己 {@code apps/<app>/} 文件里声明（分类不破、平台层
 * 无包名分支）；没有写死类名 hook 的宿主不需要声明——底栏识别靠几何/
 * 文字/结构锚点，未来若新增类名锚点，在自家文件里声明一份契约即可接入。
 *
 * <p>已知边界（如实）：类名与包名被同时全量混淆成无意义短名时，名字
 * 预筛无法把目标排进候选池，结构信号再强也轮不到校验——此时返回 null
 * 回落，与改版前等价，不更差。保留名锚点被改名/挪包/改混淆规则的
 * 常见情形（包或简单名至少一侧留痕、结构不变）可被反推认回。
 */
public final class InstagramDexContract {

    /** 类名枚举上限（超大宿主防失控；抖音量级约数十万，留足余量）。 */
    private static final int MAX_NAMES = 800_000;
    /** 单次扫描总时长上限（只在已知名落空、今天已失效时才付出）。 */
    private static final long TIME_BUDGET_MS = 4_000L;
    /** 进结构校验的候选上限（即最多 findClass 这么多类，均为 initialize=false）。 */
    private static final int POOL_MAX = 256;
    /** 最高分与第二名的最小分差，不足视为歧义拒选。 */
    private static final int AMBIGUITY_MARGIN = 12;
    /** 负结果缓存时长。 */
    private static final long NEGATIVE_TTL_MS = 30_000L;

    private InstagramDexContract() {
    }

    /** 自定义结构校验器（声明式信号表达不了的宿主特有结构）。 */
    public interface Verifier {
        boolean test(Class<?> candidate);
    }

    /** 一份语义契约：已知名（快路）+ 名字信号 + 结构门控。不可变，builder 构造。 */
    public static final class Contract {
        final String id;
        final String[] known;
        final String[] prefixes;
        final String[] simpleNames;
        final String[] simpleContains;
        final String[] excludeNames;
        final String[] excludeContains;
        final String extendsName;      // 父类链须含此名（全名或简单名）
        final String[] interfaceNames; // 接口（含父类接口）须含
        final List<MethodSpec> methods;
        final List<FieldSpec> fields;
        final List<String[]> ctors;    // 每组为参数类型名序列，任一构造器全匹配即过
        final int ctorMinParams;       // >0 时另要求存在首参匹配且参数数>=此值的构造器
        final String ctorFirstParam;
        final String[] enumConstants;
        final String[] annotations;    // 加分信号，非门控
        final Verifier verifier;
        final boolean concrete;        // 要求非抽象/非接口
        final int minScore;

        private Contract(Builder b) {
            id = b.id;
            known = b.known.toArray(new String[0]);
            prefixes = b.prefixes.toArray(new String[0]);
            simpleNames = b.simpleNames.toArray(new String[0]);
            simpleContains = b.simpleContains.toArray(new String[0]);
            excludeNames = b.excludeNames.toArray(new String[0]);
            excludeContains = b.excludeContains.toArray(new String[0]);
            extendsName = b.extendsName;
            interfaceNames = b.interfaceNames.toArray(new String[0]);
            methods = new ArrayList<>(b.methods);
            fields = new ArrayList<>(b.fields);
            ctors = new ArrayList<>(b.ctors);
            ctorMinParams = b.ctorMinParams;
            ctorFirstParam = b.ctorFirstParam;
            enumConstants = b.enumConstants.toArray(new String[0]);
            annotations = b.annotations.toArray(new String[0]);
            verifier = b.verifier;
            concrete = b.concrete;
            minScore = b.minScore;
        }

        public static Builder builder(String id) {
            return new Builder(id);
        }
    }

    private static final class MethodSpec {
        final String name;        // 精确名；null 表示只看形状
        final String namePrefix;  // 名前缀；与 name 二选一
        final String returnType;  // 类型名（全名/简单名/void/int/boolean…）
        final String[] params;
        final boolean staticOnly;
        final int minCount;

        MethodSpec(String name, String namePrefix, String returnType,
                   String[] params, boolean staticOnly, int minCount) {
            this.name = name;
            this.namePrefix = namePrefix;
            this.returnType = returnType;
            this.params = params;
            this.staticOnly = staticOnly;
            this.minCount = minCount;
        }
    }

    private static final class FieldSpec {
        final String name; // null 表示只看类型
        final String type;

        FieldSpec(String name, String type) {
            this.name = name;
            this.type = type;
        }
    }

    public static final class Builder {
        private final String id;
        private final List<String> known = new ArrayList<>();
        private final List<String> prefixes = new ArrayList<>();
        private final List<String> simpleNames = new ArrayList<>();
        private final List<String> simpleContains = new ArrayList<>();
        private final List<String> excludeNames = new ArrayList<>();
        private final List<String> excludeContains = new ArrayList<>();
        private String extendsName;
        private final List<String> interfaceNames = new ArrayList<>();
        private final List<MethodSpec> methods = new ArrayList<>();
        private final List<FieldSpec> fields = new ArrayList<>();
        private final List<String[]> ctors = new ArrayList<>();
        private int ctorMinParams;
        private String ctorFirstParam;
        private final List<String> enumConstants = new ArrayList<>();
        private final List<String> annotations = new ArrayList<>();
        private Verifier verifier;
        private boolean concrete = true;
        private int minScore = 60;

        private Builder(String id) {
            this.id = id;
        }

        /** 已知类名（快路，按序试）。 */
        public Builder known(String... names) {
            Collections.addAll(known, names);
            return this;
        }

        /** 包前缀信号（类名以此开头加分，越长越可信）。 */
        public Builder prefixes(String... ps) {
            Collections.addAll(prefixes, ps);
            return this;
        }

        /** 简单名精确信号。 */
        public Builder simple(String... names) {
            Collections.addAll(simpleNames, names);
            return this;
        }

        /** 简单名包含信号。 */
        public Builder simpleContains(String... tokens) {
            Collections.addAll(simpleContains, tokens);
            return this;
        }

        /** 明确排除的类名（如同族其它容器，防串认）。 */
        public Builder excludeNames(String... names) {
            Collections.addAll(excludeNames, names);
            return this;
        }

        /** 简单名含此词即排除（如 GL/Secure 面）。 */
        public Builder excludeContains(String... tokens) {
            Collections.addAll(excludeContains, tokens);
            return this;
        }

        /** 门控：父类链（含自身）须含此类型（全名或简单名）。 */
        public Builder extendsName(String name) {
            extendsName = name;
            return this;
        }

        /** 门控：接口集（含父类接口）须含此接口。 */
        public Builder interfaceName(String name) {
            interfaceNames.add(name);
            return this;
        }

        /** 门控：存在名为 name、返回/参数形状匹配的方法（声明或继承）。 */
        public Builder method(String name, String returnType, String... params) {
            methods.add(new MethodSpec(name, null, returnType, params, false, 1));
            return this;
        }

        /** 门控：存在返回/参数形状匹配的方法（名字可被混淆时用）。 */
        public Builder methodShape(String returnType, String... params) {
            methods.add(new MethodSpec(null, null, returnType, params, false, 1));
            return this;
        }

        /** 门控：静态方法名以 prefix 开头、首参形状匹配（后续参数可增）的至少 minCount 个。 */
        public Builder staticMethodPrefix(String prefix, String returnType,
                                          int minCount, String... params) {
            methods.add(new MethodSpec(null, prefix, returnType, params, true, minCount));
            return this;
        }

        /** 门控：存在名为 name、类型匹配的字段（声明或继承）。 */
        public Builder field(String name, String type) {
            fields.add(new FieldSpec(name, type));
            return this;
        }

        /** 门控：存在类型匹配的字段（字段名可被混淆时用）。 */
        public Builder fieldType(String type) {
            fields.add(new FieldSpec(null, type));
            return this;
        }

        /** 门控：存在参数形状全匹配的构造器。 */
        public Builder ctor(String... params) {
            ctors.add(params);
            return this;
        }

        /** 门控：存在首参为 firstParam 且参数数 >= minParams 的构造器。 */
        public Builder ctorFirstParam(String firstParam, int minParams) {
            ctorFirstParam = firstParam;
            ctorMinParams = minParams;
            return this;
        }

        /** 门控：枚举类且含此常量名。 */
        public Builder enumConstant(String name) {
            enumConstants.add(name);
            return this;
        }

        /** 加分：类上带此注解（全名或简单名）。非门控。 */
        public Builder annotation(String name) {
            annotations.add(name);
            return this;
        }

        /** 门控：宿主特有结构校验器。 */
        public Builder verifier(Verifier v) {
            verifier = v;
            return this;
        }

        /** 允许抽象类/接口（默认要求具体类）。 */
        public Builder allowAbstract() {
            concrete = false;
            return this;
        }

        /** 最低总分线（默认 60）。 */
        public Builder minScore(int score) {
            minScore = score;
            return this;
        }

        public Contract build() {
            return new Contract(this);
        }
    }

    // ---------------------------------------------------------------- 缓存

    private static final class Entry {
        final Class<?> cls;   // null = 负结果
        final long at;

        Entry(Class<?> cls, long at) {
            this.cls = cls;
            this.at = at;
        }
    }

    private static final Map<ClassLoader, Map<String, Entry>> CACHE =
            Collections.synchronizedMap(new WeakHashMap<>());

    private static Entry cacheGet(ClassLoader cl, String id) {
        synchronized (CACHE) {
            Map<String, Entry> byId = CACHE.get(cl);
            return byId == null ? null : byId.get(id);
        }
    }

    private static void cachePut(ClassLoader cl, String id, Class<?> cls) {
        synchronized (CACHE) {
            Map<String, Entry> byId = CACHE.get(cl);
            if (byId == null) {
                byId = new HashMap<>();
                CACHE.put(cl, byId);
            }
            byId.put(id, new Entry(cls, System.currentTimeMillis()));
        }
    }

    // ---------------------------------------------------------------- 解析

    /**
     * 按契约解析宿主类。已知名命中走快路；落空才扫 DEX 反推。
     * 找不到/歧义/预算耗尽一律返回 null，调用方回落现有兜底。
     * 永不抛异常，永不触发候选类的 static init。
     */
    public static synchronized Class<?> resolve(ClassLoader cl, Contract contract) {
        if (cl == null || contract == null) return null;
        try {
            Entry hit = cacheGet(cl, contract.id);
            if (hit != null) {
                if (hit.cls != null) return hit.cls;
                if (System.currentTimeMillis() - hit.at < NEGATIVE_TTL_MS) return null;
            }
            // 快路：已知名。加载不初始化，与改版前 findClass 行为一致。
            for (String name : contract.known) {
                try {
                    Class<?> cls = Class.forName(name, false, cl);
                    cachePut(cl, contract.id, cls);
                    return cls;
                } catch (Throwable ignored) {
                    // 落空继续：试下一个已知名，全落空进扫描路。
                }
            }
            Class<?> found = scan(cl, contract);
            cachePut(cl, contract.id, found);
            return found;
        } catch (Throwable t) {
            Glass.log("Dock:DexContract " + contract.id + " 解析异常，回落兜底 " + t);
            return null;
        }
    }

    /** 只需要类名的锚点（调用栈/祖先链比对）：解析不到返回首个已知名，保旧行为。 */
    public static String resolveName(ClassLoader cl, Contract contract) {
        Class<?> cls = resolve(cl, contract);
        if (cls != null) return cls.getName();
        return contract.known.length > 0 ? contract.known[0] : null;
    }

    private static Class<?> scan(ClassLoader cl, Contract contract) {
        long start = System.currentTimeMillis();
        long deadline = start + TIME_BUDGET_MS;
        List<String> dexNames = new ArrayList<>();
        int scanned = enumerateDexNames(cl, deadline, dexNames);
        if (dexNames.isEmpty()) {
            Glass.log("Dock:DexContract " + contract.id
                    + " 已知名落空且 DEX 枚举为空（scanned=" + scanned + "），回落兜底");
            return null;
        }
        // 名字打分预筛：只碰字符串，不加载类。
        Set<String> excluded = new HashSet<>();
        Collections.addAll(excluded, contract.excludeNames);
        Collections.addAll(excluded, contract.known); // 已知名已落空，勿重复加载
        List<Scored> pool = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (String name : dexNames) {
            if (!seen.add(name) || excluded.contains(name)) continue;
            int score = nameScore(contract, name);
            if (score > 0) pool.add(new Scored(name, score));
        }
        pool.sort(Comparator.comparingInt((Scored s) -> s.score).reversed());
        if (pool.size() > POOL_MAX) pool = new ArrayList<>(pool.subList(0, POOL_MAX));

        // 结构校验：候选才 findClass（initialize=false）。
        Scored best = null;
        Scored second = null;
        int evaluated = 0;
        boolean incomplete = false;
        for (Scored cand : pool) {
            if (System.currentTimeMillis() > deadline) {
                incomplete = true;
                break;
            }
            evaluated++;
            Class<?> cls;
            try {
                cls = Class.forName(cand.name, false, cl);
            } catch (Throwable ignored) {
                continue; // 缺依赖/校验失败：淘汰，不连累宿主
            }
            int structural = structuralScore(contract, cls);
            if (structural < 0) continue; // 门控未全过
            cand.cls = cls;
            cand.score += structural;
            if (best == null || cand.score > best.score) {
                second = best;
                best = cand;
            } else if (second == null || cand.score > second.score) {
                second = cand;
            }
        }
        long elapsed = System.currentTimeMillis() - start;
        if (best == null) {
            Glass.log("Dock:DexContract " + contract.id + " 已知名落空，扫 " + scanned
                    + " 类名/验 " + evaluated + " 候选无一过门控（" + elapsed
                    + "ms" + (incomplete ? "，预算截断" : "") + "），回落兜底");
            return null;
        }
        if (best.score < contract.minScore) {
            Glass.log("Dock:DexContract " + contract.id + " 最佳候选 " + best.name
                    + " 仅 " + best.score + " 分 < " + contract.minScore
                    + "，拒选回落兜底（扫 " + scanned + "/验 " + evaluated
                    + "，" + elapsed + "ms）");
            return null;
        }
        if (second != null && best.score - second.score < AMBIGUITY_MARGIN) {
            Glass.log("Dock:DexContract " + contract.id + " 歧义拒选：" + best.name
                    + " " + best.score + " 分 vs " + second.name + " " + second.score
                    + " 分（差 < " + AMBIGUITY_MARGIN + "），回落兜底（扫 " + scanned
                    + "/验 " + evaluated + "，" + elapsed + "ms）");
            return null;
        }
        Glass.log("Dock:DexContract " + contract.id + " 已知名落空，契约反推认到 "
                + best.name + "（" + best.score + " 分"
                + (second == null ? "，无竞争者"
                        : "，次名 " + second.name + " " + second.score + " 分")
                + "；扫 " + scanned + " 类名/验 " + evaluated + " 候选，"
                + elapsed + "ms" + (incomplete ? "，预算截断" : "") + "）");
        return best.cls;
    }

    private static final class Scored {
        final String name;
        int score;
        Class<?> cls;

        Scored(String name, int score) {
            this.name = name;
            this.score = score;
        }
    }

    // ---------------------------------------------------------------- 名字打分

    private static int nameScore(Contract c, String name) {
        String simple = simpleName(name);
        for (String token : c.excludeContains) {
            if (simple.contains(token)) return 0;
        }
        int score = 0;
        // 包前缀：命中最长者计分（包越具体越可信）。
        int bestPrefix = 0;
        for (String prefix : c.prefixes) {
            if (name.startsWith(prefix)) {
                bestPrefix = Math.max(bestPrefix, 30 + Math.min(10, prefix.length() / 8));
            }
        }
        score += bestPrefix;
        // 包名与声明前缀精确相等（类就在那个包里、不是子包/旁支包）：
        // 同族旁支包里的同结构 decoy 靠这一项拉开分差。
        int dot = name.lastIndexOf('.');
        String pkg = dot < 0 ? "" : name.substring(0, dot);
        for (String prefix : c.prefixes) {
            if (pkg.equals(prefix)) {
                score += 12;
                break;
            }
        }
        // 简单名：精确 > 包含 > 驼峰词元重叠。
        boolean exact = false;
        for (String s : c.simpleNames) {
            if (simple.equals(s)) exact = true;
        }
        if (exact) {
            score += 50;
        } else {
            boolean contains = false;
            for (String token : c.simpleContains) {
                if (simple.contains(token)) contains = true;
            }
            if (contains) {
                score += 25;
            } else {
                score += tokenOverlap(c, simple);
            }
        }
        // 内部类/匿名类几乎不可能是锚点本体，惩罚但不一票否决
        // （结构门控极强时仍可胜出）。
        if (simple.contains("$")) score -= 20;
        return score;
    }

    /** 与声明简单名的驼峰词元重叠（改名后留痕的弱信号，每词 6 分封顶 24）。 */
    private static int tokenOverlap(Contract c, String simple) {
        Set<String> mine = camelTokens(simple);
        if (mine.isEmpty()) return 0;
        int best = 0;
        for (String declared : c.simpleNames) {
            int hit = 0;
            for (String token : camelTokens(declared)) {
                if (token.length() >= 3 && mine.contains(token)) hit++;
            }
            best = Math.max(best, Math.min(24, hit * 6));
        }
        return best;
    }

    private static Set<String> camelTokens(String simple) {
        Set<String> out = new HashSet<>();
        StringBuilder cur = new StringBuilder();
        for (int i = 0; i < simple.length(); i++) {
            char ch = simple.charAt(i);
            if (Character.isUpperCase(ch) && cur.length() > 0) {
                out.add(cur.toString());
                cur.setLength(0);
            }
            if (ch != '$') cur.append(ch);
        }
        if (cur.length() > 0) out.add(cur.toString());
        return out;
    }

    private static String simpleName(String name) {
        int dot = name.lastIndexOf('.');
        return dot < 0 ? name : name.substring(dot + 1);
    }

    // ---------------------------------------------------------------- 结构门控

    /** 门控全过返回结构分，任一不过返回 -1。反射异常一律按不过处理。 */
    private static int structuralScore(Contract c, Class<?> cls) {
        try {
            if (c.concrete && (cls.isInterface()
                    || Modifier.isAbstract(cls.getModifiers()))) {
                return -1;
            }
            int score = 0;
            if (c.extendsName != null) {
                if (!inHierarchy(cls, c.extendsName)) return -1;
                score += 15;
            }
            for (String iface : c.interfaceNames) {
                if (!hasInterface(cls, iface)) return -1;
                score += 15;
            }
            for (MethodSpec spec : c.methods) {
                if (countMatchingMethods(cls, spec) < spec.minCount) return -1;
                score += 15;
            }
            for (FieldSpec spec : c.fields) {
                if (!hasField(cls, spec)) return -1;
                score += 15;
            }
            for (String[] params : c.ctors) {
                if (!hasCtor(cls, params)) return -1;
                score += 15;
            }
            if (c.ctorFirstParam != null) {
                if (!hasCtorFirstParam(cls, c.ctorFirstParam, c.ctorMinParams)) return -1;
                score += 15;
            }
            for (String constant : c.enumConstants) {
                if (!hasEnumConstant(cls, constant)) return -1;
                score += 15;
            }
            if (c.verifier != null) {
                boolean ok;
                try {
                    ok = c.verifier.test(cls);
                } catch (Throwable ignored) {
                    ok = false;
                }
                if (!ok) return -1;
                score += 20;
            }
            // 注解只是加分信号：读不到不淘汰。
            for (String ann : c.annotations) {
                if (hasAnnotation(cls, ann)) score += 10;
            }
            return score;
        } catch (Throwable ignored) {
            return -1;
        }
    }

    /** 类型名匹配：全名/简单名相等，或实际类型的父类链含声明名（返回 View 匹配 TextureView）。 */
    private static boolean typeMatches(Class<?> actual, String spec) {
        if (actual == null || spec == null) return false;
        if (spec.equals(actual.getName()) || spec.equals(actual.getSimpleName())) return true;
        if (actual.isPrimitive() || actual == void.class) return false;
        return inHierarchy(actual, spec);
    }

    private static boolean inHierarchy(Class<?> cls, String name) {
        for (Class<?> cur = cls; cur != null; cur = cur.getSuperclass()) {
            if (name.equals(cur.getName()) || name.equals(cur.getSimpleName())) return true;
        }
        return false;
    }

    private static boolean hasInterface(Class<?> cls, String name) {
        for (Class<?> cur = cls; cur != null; cur = cur.getSuperclass()) {
            for (Class<?> iface : cur.getInterfaces()) {
                if (interfaceMatches(iface, name)) return true;
            }
        }
        return false;
    }

    private static boolean interfaceMatches(Class<?> iface, String name) {
        if (name.equals(iface.getName()) || name.equals(iface.getSimpleName())) return true;
        for (Class<?> parent : iface.getInterfaces()) {
            if (interfaceMatches(parent, name)) return true;
        }
        return false;
    }

    private static int countMatchingMethods(Class<?> cls, MethodSpec spec) {
        int count = 0;
        Set<String> seen = new HashSet<>();
        for (Class<?> cur = cls; cur != null && cur != Object.class;
             cur = cur.getSuperclass()) {
            Method[] declared;
            try {
                declared = cur.getDeclaredMethods();
            } catch (Throwable ignored) {
                continue;
            }
            for (Method m : declared) {
                if (spec.name != null && !spec.name.equals(m.getName())) continue;
                if (spec.namePrefix != null && !m.getName().startsWith(spec.namePrefix)) {
                    continue;
                }
                if (spec.staticOnly && !Modifier.isStatic(m.getModifiers())) continue;
                if (!typeMatches(m.getReturnType(), spec.returnType)) continue;
                // 前缀方法（如 isHit*）只核首参形状，后续参数增删不失效；
                // 精确名/形状方法核全部参数。
                boolean paramsOk = spec.namePrefix != null
                        ? leadingParamsMatch(m.getParameterTypes(), spec.params)
                        : paramsMatch(m.getParameterTypes(), spec.params);
                if (!paramsOk) continue;
                // 同签名覆写只算一次。
                String sig = m.getName() + "/" + m.getParameterTypes().length;
                if (seen.add(sig)) count++;
            }
        }
        return count;
    }

    private static boolean paramsMatch(Class<?>[] actual, String[] specs) {
        if (actual.length != specs.length) return false;
        for (int i = 0; i < actual.length; i++) {
            if (!typeMatches(actual[i], specs[i])) return false;
        }
        return true;
    }

    private static boolean leadingParamsMatch(Class<?>[] actual, String[] specs) {
        if (actual.length < specs.length) return false;
        for (int i = 0; i < specs.length; i++) {
            if (!typeMatches(actual[i], specs[i])) return false;
        }
        return true;
    }

    private static boolean hasField(Class<?> cls, FieldSpec spec) {
        for (Class<?> cur = cls; cur != null && cur != Object.class;
             cur = cur.getSuperclass()) {
            Field[] declared;
            try {
                declared = cur.getDeclaredFields();
            } catch (Throwable ignored) {
                continue;
            }
            for (Field f : declared) {
                if (spec.name != null && !spec.name.equals(f.getName())) continue;
                if (typeMatches(f.getType(), spec.type)) return true;
            }
        }
        return false;
    }

    private static boolean hasCtor(Class<?> cls, String[] params) {
        try {
            for (Constructor<?> ctor : cls.getDeclaredConstructors()) {
                if (paramsMatch(ctor.getParameterTypes(), params)) return true;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static boolean hasCtorFirstParam(Class<?> cls, String first, int minParams) {
        try {
            for (Constructor<?> ctor : cls.getDeclaredConstructors()) {
                Class<?>[] p = ctor.getParameterTypes();
                if (p.length >= minParams && p.length > 0 && typeMatches(p[0], first)) {
                    return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static boolean hasEnumConstant(Class<?> cls, String name) {
        try {
            Object[] constants = cls.getEnumConstants();
            if (constants == null) return false;
            for (Object o : constants) {
                if (o instanceof Enum && name.equals(((Enum<?>) o).name())) return true;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static boolean hasAnnotation(Class<?> cls, String name) {
        try {
            for (java.lang.annotation.Annotation a : cls.getDeclaredAnnotations()) {
                Class<?> type = a.annotationType();
                if (name.equals(type.getName()) || name.equals(type.getSimpleName())) {
                    return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    // ---------------------------------------------------------------- DEX 枚举

    /**
     * 从 ClassLoader 链的 DexPathList 枚举全部类名（只读字符串）。
     * 主路：dexElements[].dexFile.entries()（含 split 与内存 dex）；
     * 备路：element.file 重新打开 DexFile 枚举。返回枚举到的类名数。
     */
    private static int enumerateDexNames(ClassLoader cl, long deadline, List<String> out) {
        int total = 0;
        for (ClassLoader cur = cl; cur != null; cur = cur.getParent()) {
            Object pathList = fieldValue(cur, "pathList");
            if (pathList == null) continue;
            Object elements = fieldValue(pathList, "dexElements");
            if (!(elements instanceof Object[])) continue;
            for (Object element : (Object[]) elements) {
                if (element == null || total >= MAX_NAMES
                        || System.currentTimeMillis() > deadline) {
                    return total;
                }
                total += enumerateElement(element, deadline, out, total);
            }
        }
        return total;
    }

    private static int enumerateElement(Object element, long deadline,
                                        List<String> out, int already) {
        int added = 0;
        Object dexFile = fieldValue(element, "dexFile");
        if (dexFile != null) {
            added = drainEntries(dexFile, deadline, out, already);
            if (added > 0) return added;
        }
        // 备路：按 element 的文件路径重开 DexFile（只读枚举，用完即关）。
        Object file = fieldValue(element, "file");
        String path = null;
        if (file instanceof java.io.File) path = ((java.io.File) file).getPath();
        if (path == null) {
            Object p = fieldValue(element, "path");
            if (p instanceof String) path = (String) p;
        }
        if (path == null) return 0;
        Object opened = null;
        try {
            Class<?> dexFileClass = Class.forName("dalvik.system.DexFile");
            opened = dexFileClass.getConstructor(String.class).newInstance(path);
            return drainEntries(opened, deadline, out, already);
        } catch (Throwable ignored) {
            return 0;
        } finally {
            if (opened != null) {
                try {
                    opened.getClass().getMethod("close").invoke(opened);
                } catch (Throwable ignored) {
                }
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static int drainEntries(Object dexFile, long deadline,
                                    List<String> out, int already) {
        int added = 0;
        try {
            Object entries = dexFile.getClass().getMethod("entries").invoke(dexFile);
            if (!(entries instanceof Enumeration)) return 0;
            Enumeration<String> e = (Enumeration<String>) entries;
            while (e.hasMoreElements()) {
                String name = e.nextElement();
                if (name != null) out.add(name);
                added++;
                if (already + added >= MAX_NAMES) break;
                if ((added & 0x7FF) == 0 && System.currentTimeMillis() > deadline) break;
            }
        } catch (Throwable ignored) {
            // 单个 dex 枚举失败只丢这一份，其余 dex 继续。
        }
        return added;
    }

    /** 沿类层次找字段并读值（pathList/dexElements/dexFile 均为隐藏字段）。 */
    private static Object fieldValue(Object target, String fieldName) {
        for (Class<?> cur = target.getClass(); cur != null; cur = cur.getSuperclass()) {
            try {
                Field f = cur.getDeclaredField(fieldName);
                f.setAccessible(true);
                return f.get(target);
            } catch (Throwable ignored) {
                // 本层没有就往父类找。
            }
        }
        return null;
    }
}
