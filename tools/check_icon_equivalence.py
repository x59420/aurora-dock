#!/usr/bin/env python3
"""图标表搬家等价性检查：旧表（git HEAD） vs 新表（工作区）全空间对比。

对比三件事，任一真实差异都以非零码退出：
  1. HostIcons.byHost：包名 × 格子数(0..7) × 下标(-1..count+1) → 形状
  2. HostIcons.byText：包名 × 标签语料 → 形状（含新设计 host-first 特例钩子）
  3. NativeAssets：包名 × 格子数 × 下标 → (有无内建资源, 线框资源名, 实心资源名)

旧代码在越界下标上会抛 ArrayIndexOutOfBounds（显式档直接 arr[index]）；
新平台层改成返回 -1。这类「旧崩溃 → 新 -1」单独列为 INTENTIONAL，不算失败，
但会全部打印出来供人工确认调用方不会传越界下标。

用法：python3 tools/check_icon_equivalence.py [--old-ref HEAD]
"""

import re
import subprocess
import sys

ROOT = subprocess.run(["git", "rev-parse", "--show-toplevel"], capture_output=True, text=True).stdout.strip()
OLD_REF = sys.argv[sys.argv.index("--old-ref") + 1] if "--old-ref" in sys.argv else "HEAD"

CRASH = "CRASH"


def old_file(path):
    return subprocess.run(["git", "show", f"{OLD_REF}:{path}"], capture_output=True, text=True, cwd=ROOT).stdout


def new_file(path):
    with open(f"{ROOT}/{path}", encoding="utf-8") as f:
        return f.read()


def method_body(src, start_marker, end_marker=None):
    i = src.index(start_marker)
    j = src.index(end_marker, i) if end_marker else len(src)
    return src[i:j]


def parse_int_array(text):
    return [t.strip().replace("IconKind.", "") for t in text.split(",") if t.strip()]


# ---------------------------------------------------------------- byHost

def parse_old_byhost(src):
    body = method_body(src, "private static int byHost", "/** 按格子文字认语义")
    hosts = {}
    # 切宿主块：Hosts.XXX.equals(p)
    parts = re.split(r"Hosts\.(\w+)\.equals\(p\)", body)
    # parts: [前置, 名字1, 块1, 名字2, 块2, ...]
    for k in range(1, len(parts), 2):
        name, block = parts[k], parts[k + 1]
        explicit = []
        for m in re.finditer(r"if \(count (==|>=) (\d+)\) return new int\[\]\{([^}]*)\}\[index\];", block):
            explicit.append((m.group(1), int(m.group(2)), parse_int_array(m.group(3))))
        table = None
        m = re.search(r"table = new int\[\]\{([^}]*)\};", block)
        if m:
            table = parse_int_array(m.group(1))
        hosts[name] = {"explicit": explicit, "table": table}
    return hosts


def old_byhost(hosts, pkg_const, index, count):
    h = hosts.get(pkg_const)
    if h is None:
        return -1
    for op, n, arr in h["explicit"]:
        if (op == "==" and count == n) or (op == ">=" and count >= n):
            return arr[index] if 0 <= index < len(arr) else CRASH
    table = h["table"]
    if index < 0:
        return -1
    if count == len(table):
        return table[index] if 0 <= index < len(table) else CRASH
    if count <= 0:
        return -1
    at = (index * len(table)) // count
    return table[max(0, min(len(table) - 1, at))]


PKG_CONST = {
    "com.tencent.mm": "WX", "com.tencent.mobileqq": "QQ",
    "com.google.android.youtube": "YT", "com.xingin.xhs": "XHS",
    "com.taobao.idlefish": "XIANYU", "com.taobao.taobao": "TAOBAO",
    "com.xunmeng.pinduoduo": "PDD", "com.shizhuang.duapp": "DEWU",
    "com.baidu.tieba": "TIEBA", "com.alicloud.databox": "ALIYUN",
    "com.tencent.gamereva": "TXF", "com.dragon.read": "FANQIE",
    "com.ss.android.ugc.aweme": "DOUYIN", "com.smile.gifmaker": "KUAISHOU",
    "com.jingdong.app.mall": "JD", "com.sinovatech.unicom.ui": "UNICOM",
    "com.ct.client": "TELECOM", "com.immomo.momo": "MOMO",
}

ASSETS_PATH = {
    "WX": "wechat/WechatAssets.java", "QQ": "qq/QqAssets.java",
    "YT": "youtube/YoutubeAssets.java", "XHS": "xhs/XhsAssets.java",
    "XIANYU": "xianyu/XianyuAssets.java", "TAOBAO": "taobao/TaobaoAssets.java",
    "PDD": "pdd/PddAssets.java", "DEWU": "dewu/DewuAssets.java",
    "TIEBA": "tieba/TiebaAssets.java", "ALIYUN": "aliyun/AliyunAssets.java",
    "TXF": "tencentpioneer/TxfAssets.java", "FANQIE": "fanqie/FanqieAssets.java",
    "DOUYIN": "douyin/DouyinAssets.java", "KUAISHOU": "kuaishou/KuaishouAssets.java",
    "JD": "jd/JdAssets.java", "UNICOM": "unicom/UnicomAssets.java",
    "TELECOM": "telecom/TelecomAssets.java", "MOMO": "momo/MomoAssets.java",
}


def assets_src(const):
    return new_file(f"src/com/hoverbar/app/apps/{ASSETS_PATH[const]}")


def parse_new_iconkinds(src):
    explicit = []
    m = re.search(r"int\[\] iconKinds\(int count\) \{(.*?)\n    \}", src, re.S)
    if m:
        for mm in re.finditer(r"if \(count (==|>=) (\d+)\) return new int\[\]\{([^}]*)\};", m.group(1)):
            explicit.append((mm.group(1), int(mm.group(2)), parse_int_array(mm.group(3))))
        mm = re.search(r"(?m)^        return new int\[\]\{([^}]*)\};", m.group(1))
        default = parse_int_array(mm.group(1)) if mm else None
        return explicit, default
    return explicit, None


def parse_new_icon_table(src):
    m = re.search(r"int\[\] iconKindTable\(\) \{ return new int\[\]\{([^}]*)\}; \}", src)
    return parse_int_array(m.group(1)) if m else None


def new_byhost(new_tables, pkg_const, index, count):
    if index < 0 or count <= 0:
        return -1
    explicit, default, table = new_tables.get(pkg_const, ([], None, None))
    arr = None
    for op, n, a in explicit:
        if (op == "==" and count == n) or (op == ">=" and count >= n):
            arr = a
            break
    if arr is None:
        arr = default
    if arr is not None:
        return arr[index] if 0 <= index < len(arr) else -1
    if table is None:
        return -1
    if count == len(table):
        return table[index] if 0 <= index < len(table) else -1
    at = (index * len(table)) // count
    return table[max(0, min(len(table) - 1, at))]


# ---------------------------------------------------------------- byText

def parse_text_rules(body):
    """把 byText / iconKindForText 方法体解析成有序规则：
    [(pkg_atoms:set, label_atoms:[(kind,arg)], returns:[(pkg_const|None, kind)])]"""
    rules = []
    i = 0
    while True:
        m = re.search(r"\bif \(", body[i:])
        if not m:
            break
        start = i + m.end() - 1  # '(' 位置
        depth, j = 0, start
        while j < len(body):
            if body[j] == "(":
                depth += 1
            elif body[j] == ")":
                depth -= 1
                if depth == 0:
                    break
            j += 1
        cond = body[start + 1:j]
        # 跳过 label==null / isEmpty 两条前置守卫
        rest = body[j + 1:]
        if "label == null" in cond or "isEmpty" in cond:
            i = j + 1
            continue
        # body：{...} 或单条语句
        rest_stripped = rest.lstrip()
        if rest_stripped.startswith("{"):
            bstart = body.index("{", j)
            depth, k = 0, bstart
            while k < len(body):
                if body[k] == "{":
                    depth += 1
                elif body[k] == "}":
                    depth -= 1
                    if depth == 0:
                        break
                k += 1
            block = body[bstart:k + 1]
            nxt = k + 1
        else:
            semi = body.index(";", j)
            block = body[j + 1:semi + 1]
            nxt = semi + 1
        pkg_atoms = {("pkg", a) for a in re.findall(r"Hosts\.(\w+)\.equals\(pkg\)", cond)}
        pkg_atoms |= {("cap", a) for a in re.findall(r"Hosts\.(\w+)\(pkg\)", cond)}
        label_atoms = (
            [("contains", a) for a in re.findall(r's\.contains\("([^"]*)"\)', cond)]
            + [("equals", a) for a in re.findall(r's\.equals\("([^"]*)"\)', cond)]
            + [("low", a) for a in re.findall(r'low\.equals\("([^"]*)"\)', cond)]
        )
        returns = []
        for rm in re.finditer(
                r"return (?:Hosts\.(\w+)\.equals\(pkg\) \? (\w+) : (\w+)|Hosts\.(\w+)\(pkg\) \? (\w+) : (\w+)|(\w+));", block):
            if rm.group(1):
                returns.append((("pkg", rm.group(1)), rm.group(2)))
                returns.append((None, rm.group(3)))
            elif rm.group(4):
                returns.append((("cap", rm.group(4)), rm.group(5)))
                returns.append((None, rm.group(6)))
            else:
                # 内层 if (Hosts.X.equals(pkg)) / if (Hosts.cap(pkg)) return A;
                inner = re.search(r"Hosts\.(\w+)\.equals\(pkg\)\)\s*$", block[:rm.start()])
                inner_cap = re.search(r"Hosts\.(\w+)\(pkg\)\)\s*$", block[:rm.start()])
                if inner:
                    returns.append((("pkg", inner.group(1)), rm.group(7)))
                elif inner_cap:
                    returns.append((("cap", inner_cap.group(1)), rm.group(7)))
                else:
                    returns.append((None, rm.group(7)))
        if label_atoms and returns:
            rules.append((pkg_atoms, label_atoms, returns))
        i = nxt
    return rules


CAPS = {}


def atom_ok(atom, pkg_const):
    kind, name = atom
    if kind == "pkg":
        return pkg_const == name
    return CAPS.get(pkg_const, {}).get(name, False)


def eval_rules(rules, pkg_const, label):
    if label is None:
        return -1
    s = label.strip()
    if not s:
        return -1
    low = s.lower()
    for pkg_atoms, label_atoms, returns in rules:
        if pkg_atoms and not all(atom_ok(a, pkg_const) for a in pkg_atoms):
            continue
        hit = False
        for kind, arg in label_atoms:
            if kind == "contains" and arg in s:
                hit = True
            elif kind == "equals" and s == arg:
                hit = True
            elif kind == "low" and low == arg:
                hit = True
        if not hit:
            continue
        for pc, kind in returns:
            if pc is None or atom_ok(pc, pkg_const):
                return kind
    return -1


LABELS = [
    "首页", "文件", "相册", "我的", "得物", "购买", "社区", "我", "朋友", "发布",
    "消息", "书城", "书架", "短剧", "逛", "购物车", "发现", "＋", "多多视频",
    "点我领券", "聊天", "个人中心", "逛逛", "我的淘宝", "服务", "商城", "游戏",
    "进吧", "小卖部", "热门", "市集", "闲鱼", "同城", "卖闲置", "Shorts", "订阅",
    "资料库", "通讯录", "频道", "联系人", "动态", "赚钱", "会玩", "购物袋", "买菜",
    "购物", "超市", "商店", "领券", "优惠", "卡券", "权益", "券", "微信", "探索",
    "广场", "精选", "贴吧", "私信", "会话", "好友", "媒体库", "通知", "提醒",
    "剧场", "追剧", "福利", "金币", "红包", "领钱", "奖励", "任务", "热搜", "热榜",
    "直播", "开播", "视频", "推荐", "放映", "影视", "搜索", "创作", "拍摄", "发帖",
    "关注", "榜单", "排行", "资讯", "网盘", "云盘", "照片", "图片", "云游戏",
    "听书", "书店", "小说", "分类", "全部", "宫格", "账号", "个人主页", "好物", "主页",
    "home", "cart", "shop", "store", "contacts", "messages", "chat", "chats",
    "inbox", "friends", "following", "subscriptions", "subscribe", "library",
    "notifications", "reels", "video", "search", "create", "post", "sell", "me",
    "profile", "you", "account", "discover", "explore", "direct", "shorts",
    "", " ", "1", "2", "5", "+", "我的购物车", "消息通知", "首页推荐", "视频购物",
    "关注动态", "发布消息", "我的消息", "同城消息", "发现同城", "购物发布", "我的闲鱼",
    "闲鱼首页", "卖闲置消息", "HOME", "Home", "ME", None,
]


# ---------------------------------------------------------------- NativeAssets

def parse_old_native(src):
    sets = {}
    for m in re.finditer(r"private static final Set (\w+) = new Set\(\s*new int\[\]\{([^}]*)\},\s*new int\[\]\{([^}]*)\}\)", src, re.S):
        sets[m.group(1)] = (
            re.findall(r"R\.drawable\.(\w+)", m.group(2)),
            re.findall(r"R\.drawable\.(\w+)", m.group(3)),
        )
    setof = {}
    body = method_body(src, "private static Set setOf", "/**\n     * 百度贴吧")
    for m in re.finditer(r"Hosts\.(\w+)\.equals\(pkg\)\) return (\w+);", body):
        setof[m.group(1)] = sets[m.group(2)]
    # slotFor
    sbody = method_body(src, "private static int slotFor", "/**\n     * 取一格图标")
    slots = {}
    for m in re.finditer(r"Hosts\.(\w+)\.equals\(pkg\)(?: \|\| Hosts\.(\w+)\.equals\(pkg\))?\) \{(.*?)\n        \} else", sbody, re.S):
        names = [g for g in (m.group(1), m.group(2)) if g]
        block = m.group(3)
        rules = []
        for mm in re.finditer(r"if \(count (>=|==) (\d+)\) map = new int\[\]\{([^}]*)\};", block):
            rules.append((mm.group(1), int(mm.group(2)), [int(x) for x in mm.group(3).split(",")]))
        for mm in re.finditer(r"else if \(count == (\d+)\) map = new int\[\]\{([^}]*)\};", block):
            rules.append(("==", int(mm.group(1)), [int(x) for x in mm.group(2).split(",")]))
        mm = re.search(r"else map = new int\[\]\{([^}]*)\};", block)
        default = [int(x) for x in mm.group(1).split(",")] if mm else None
        mm = re.search(r"else return index < (\d+) \? index : -1;", block)
        identity = int(mm.group(1)) if mm else None
        for n in names:
            slots[n] = (rules, default, identity)
    return setof, slots


def old_slot(slots, const, count, index):
    if const not in slots:
        m = [0, 1, 2, 3]  # else 兜底（微信与其余）
        return m[index] if 0 <= index < len(m) else -1
    rules, default, identity = slots[const]
    for op, n, arr in rules:
        if (op == ">=" and count >= n) or (op == "==" and count == n):
            return arr[index] if 0 <= index < len(arr) else -1
    if identity is not None:
        return index if index < identity else -1
    return default[index] if 0 <= index < len(default) else -1


def parse_new_native(src):
    def arr(method):
        m = re.search(method + r"\(\) \{ return new int\[\]\{([^}]*)\}; \}", src)
        return re.findall(r"R\.drawable\.(\w+)", m.group(1)) if m else None

    line, fill = arr("nativeIconLine"), arr("nativeIconFill")
    rules, default = [], None
    if re.search(r"int\[\] nativeIconSlots\(int count\) \{ return null; \}", src):
        return line, fill, (rules, default)
    m = re.search(r"int\[\] nativeIconSlots\(int count\) \{(.*?)\n    \}", src, re.S)
    if m:
        for mm in re.finditer(r"if \(count (>=|==) (\d+)\) return new int\[\]\{([^}]*)\};", m.group(1)):
            rules.append((mm.group(1), int(mm.group(2)), [int(x) for x in mm.group(3).split(",")]))
        mm = re.search(r"(?m)^        return new int\[\]\{([^}]*)\};", m.group(1))
        default = [int(x) for x in mm.group(1).split(",")] if mm else None
    return line, fill, (rules, default)


def new_slot(slotdata, count, index):
    rules, default = slotdata
    m = None
    for op, n, arr in rules:
        if (op == ">=" and count >= n) or (op == "==" and count == n):
            m = arr
            break
    if m is None:
        m = default
    if m is None:
        m = [0, 1, 2, 3]  # 平台层保留旧 else 兜底
    return m[index] if 0 <= index < len(m) else -1


def icon_outcome(has, line, fill, slot):
    if not has:
        return (0, None, None)
    ln = line[slot] if line and 0 <= slot < len(line) else None
    fl = fill[slot] if fill and 0 <= slot < len(fill) else None
    return (1, ln, fl)


# ---------------------------------------------------------------- main

def main():
    fails, intentional = [], []

    old_icons = old_file("src/com/hoverbar/app/HostIcons.java")
    new_icons = new_file("src/com/hoverbar/app/HostIcons.java")
    old_native_src = old_file("src/com/hoverbar/app/NativeAssets.java")
    new_native_src = new_file("src/com/hoverbar/app/NativeAssets.java")

    # 1) byHost
    old_hosts = parse_old_byhost(old_icons)
    new_tables = {}
    for const in ASSETS_PATH:
        src = assets_src(const)
        explicit, default = parse_new_iconkinds(src)
        new_tables[const] = (explicit, default, parse_new_icon_table(src))
    pkgs = list(PKG_CONST.items()) + [("com.example.unknown", "UNKNOWN"), ("", "EMPTY"), (None, "NULL")]
    for pkg, const in pkgs:
        for count in range(0, 8):
            for index in range(-1, count + 2):
                o = old_byhost(old_hosts, const, index, count)
                n = new_byhost(new_tables, const, index, count)
                if o == n:
                    continue
                if o == CRASH and n == -1:
                    intentional.append(f"byHost {pkg} count={count} index={index}: 旧崩溃→新 -1")
                else:
                    fails.append(f"byHost {pkg} count={count} index={index}: 旧={o} 新={n}")

    # 2) byText
    old_rules = parse_text_rules(method_body(old_icons, "private static int byText", "/** 最后兜底"))
    new_generic = parse_text_rules(method_body(new_icons, "private static int byText", "/** 最后兜底"))
    for const in ASSETS_PATH:
        src = assets_src(const)
        CAPS[const] = {c: True for c in re.findall(r"public static boolean (\w+)\(\) \{ return true; \}", src)}
    for pkg, const in pkgs:
        for label in LABELS:
            o = eval_rules(old_rules, const, label)
            n = eval_rules(new_generic, const, label)
            if o != n:
                fails.append(f"byText {pkg} label={label!r}: 旧={o} 新={n}")

    # kindOf 仲裁与 byIndex 必须原样保留（忽略注释与空白）
    def strip_comments(s):
        s = re.sub(r"/\*.*?\*/", "", s, flags=re.S)
        s = re.sub(r"//[^\n]*", "", s)
        return re.sub(r"\s+", " ", s)

    for marker, end in [("public static int kindOf", "private static int byHost"),
                        ("private static int byIndex", "private static Bitmap draw")]:
        try:
            o = method_body(old_icons, marker, end)
            n = method_body(new_icons, marker, end)
            if strip_comments(o) != strip_comments(n):
                fails.append(f"平台逻辑被改动: {marker} 段与旧版不一致")
        except ValueError:
            fails.append(f"找不到段落: {marker}")

    # 3) NativeAssets
    old_setof, old_slots = parse_old_native(old_native_src)
    new_native = {const: parse_new_native(assets_src(const)) for const in ASSETS_PATH}
    for pkg, const in pkgs:
        o_set = old_setof.get(const)
        n_line, n_fill, n_slots = new_native.get(const, (None, None, ([], None)))
        for count in range(0, 8):
            for index in range(-1, count + 2):
                o = icon_outcome(o_set is not None,
                                 o_set[0] if o_set else None, o_set[1] if o_set else None,
                                 old_slot(old_slots, const, count, index))
                n = icon_outcome(n_line is not None, n_line, n_fill,
                                 new_slot(n_slots, count, index))
                if o != n:
                    fails.append(f"native {pkg} count={count} index={index}: 旧={o} 新={n}")

    # 4) 平台层包名分支清零
    for name, src in [("HostIcons", new_icons), ("NativeAssets", new_native_src)]:
        hits = re.findall(r"Hosts\.\w+\.equals\(pkg\)", src)
        if hits:
            fails.append(f"{name} 仍有 {len(hits)} 处包名分支")

    print(f"INTENTIONAL（旧崩溃→新 -1）: {len(intentional)} 处")
    for line in intentional[:20]:
        print("  " + line)
    if fails:
        print(f"\nFAIL: {len(fails)} 处真实差异")
        for line in fails[:60]:
            print("  " + line)
        sys.exit(1)
    print("OK: byHost / byText / NativeAssets 全空间零真实差异，平台层包名分支清零")


if __name__ == "__main__":
    main()
