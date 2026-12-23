#!/usr/bin/env python3
"""从 apk 的 dex 里抽「像底栏」的类，并带上继承链（只读 class_defs / type_ids，不反编译）。

用途：给「底栏认栏从几何换类名/资源 id」准备候选。真正的定案靠 BarProbe 在真机上
打出来的那一条 `底栏探针 <类名>#<资源 id> …`，这里只做交叉核对与预筛。

输出：类名、父类、本 dex 内能解析到的祖先链、是否继承自 View/ViewGroup（框架类不在 dex 里，
所以只能看到直接父类名）。
"""
import sys
import zipfile
import struct

PATTERNS = ("tabbar", "tab_bar", "bottombar", "bottom_bar", "bottomtab", "bottom_nav",
            "bottomnav", "navigationbar", "navigation_bar", "tablayout", "navbar",
            "tabwidget", "tabhost", "tabview", "tabcontainer", "tab_container")

# 只看宿主自己的包（第三方 SDK / androidx 的底栏不算，认到也会认错）
SKIP_PREFIX = ("android.", "androidx.", "com.google.", "kotlin", "kotlinx", "io.",
               "org.", "com.facebook.", "com.bumptech.", "okhttp3", "retrofit2",
               "okio", "com.squareup.", "j$.")


def uleb(data, p):
    n = 0
    shift = 0
    while p < len(data):
        b = data[p]
        n |= (b & 0x7f) << shift
        p += 1
        if not b & 0x80:
            break
        shift += 7
    return n, p


def strings_and_types(data):
    n_str, off_str = struct.unpack_from("<II", data, 56)
    n_type, off_type = struct.unpack_from("<II", data, 64)
    strings = []
    for i in range(n_str):
        so = struct.unpack_from("<I", data, off_str + i * 4)[0]
        ln, p = uleb(data, so)
        strings.append(data[p:p + ln].decode("utf-8", "replace"))
    types = []
    for i in range(n_type):
        idx = struct.unpack_from("<I", data, off_type + i * 4)[0]
        types.append(strings[idx] if idx < len(strings) else "?")
    return types


def dex_class_map(data):
    """返回 {类名: 父类名}。"""
    if data[:4] != b"dex\n":
        return {}
    types = strings_and_types(data)
    n_def, off_def = struct.unpack_from("<II", data, 96)
    out = {}
    for i in range(n_def):
        base = off_def + i * 32
        if base + 32 > len(data):
            break
        class_idx = struct.unpack_from("<I", data, base)[0]
        super_idx = struct.unpack_from("<I", data, base + 8)[0]
        cname = types[class_idx] if class_idx < len(types) else "?"
        sname = types[super_idx] if super_idx < len(types) else "?"
        out[cname] = sname
    return out


def clean(desc):
    if desc.startswith("L") and desc.endswith(";"):
        return desc[1:-1].replace("/", ".")
    return desc


def main():
    apk = sys.argv[1]
    if len(sys.argv) > 2:
        host_prefix = sys.argv[2]
    else:
        host_prefix = ""
    merged = {}
    with zipfile.ZipFile(apk) as z:
        names = sorted([n for n in z.namelist()
                        if n.startswith("classes") and n.endswith(".dex")],
                       key=lambda n: (len(n), n))
        for name in names:
            data = z.read(name)
            for c, s in dex_class_map(data).items():
                merged.setdefault(clean(c), clean(s))
            del data
    rows = []
    for c, s in merged.items():
        low = c.lower()
        if not any(p in low for p in PATTERNS):
            continue
        if c.startswith(SKIP_PREFIX) and not (host_prefix and c.startswith(host_prefix)):
            continue
        if "$" in c.split(".")[-1]:
            continue
        chain = []
        cur = s
        for _ in range(6):
            chain.append(cur)
            nxt = merged.get(cur)
            if not nxt or nxt == cur:
                break
            cur = nxt
        rows.append((c, s, " -> ".join(chain)))
    for c, s, chain in sorted(rows):
        print("%s | parent=%s | chain=%s" % (c, s, chain))
    print("-- %d 个候选" % len(rows))


if __name__ == "__main__":
    main()
