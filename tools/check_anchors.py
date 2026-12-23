#!/usr/bin/env python3
"""核对代码里写死的类锚点在宿主包的类型表里是否真的存在。

用法:
    check_anchors.py <源码目录> <apk> [包名前缀]

只读 dex 的类型表（string/type_ids），不反编译、不执行任何东西。
输出：检查了几个、缺哪些（缺的要么是老版本残留候选，要么是写错了，逐条看）。
"""
import os
import re
import struct
import sys
import zipfile

# com.foo.Bar / com.foo.Bar$Inner 这样的全限定类名
CLASS_RE = re.compile(r'"((?:[a-z][\w$]*\.){2,}[A-Z][\w$]*(?:\$[\w$]+)*)"')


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


def dex_types(data):
    if data[:4] != b"dex\n":
        return []
    n_str, off_str = struct.unpack_from("<II", data, 56)
    n_type, off_type = struct.unpack_from("<II", data, 64)
    strings = []
    for i in range(n_str):
        so = struct.unpack_from("<I", data, off_str + i * 4)[0]
        ln, p = uleb(data, so)
        strings.append(data[p:p + ln].decode("utf-8", "replace"))
    out = []
    for i in range(n_type):
        idx = struct.unpack_from("<I", data, off_type + i * 4)[0]
        if idx >= len(strings):
            continue
        d = strings[idx]
        if d.startswith("L") and d.endswith(";"):
            out.append(d[1:-1].replace("/", "."))
    return out


def apk_classes(apk):
    found = set()
    with zipfile.ZipFile(apk) as z:
        for name in sorted(n for n in z.namelist()
                           if n.startswith("classes") and n.endswith(".dex")):
            data = z.read(name)
            found.update(dex_types(data))
            del data
    return found


def source_classes(root):
    found = set()
    for dirpath, _, names in os.walk(root):
        for n in names:
            if not n.endswith((".java", ".kt")):
                continue
            try:
                text = open(os.path.join(dirpath, n), encoding="utf-8", errors="replace").read()
            except OSError:
                continue
            for m in CLASS_RE.finditer(text):
                found.add(m.group(1))
    return found


def main():
    if len(sys.argv) < 3:
        print(__doc__)
        return 2
    src, apk = sys.argv[1], sys.argv[2]
    have = apk_classes(apk)
    want = source_classes(src)
    if len(sys.argv) > 3:
        want = {c for c in want if c.startswith(sys.argv[3])}
    missing = sorted(c for c in want if c not in have)
    # 只报「看起来是宿主的类」缺的；第三方库名不在 APK 里很正常
    missing = [c for c in missing if not c.startswith(
        ("java.", "javax.", "kotlin.", "kotlinx.", "android.", "androidx.", "org.", "io."))]
    print("%s 检查 %d 个类锚点，缺 %d 个" % (os.path.basename(apk), len(want), len(missing)))
    for c in missing:
        print("  MISSING " + c)
    return 0


if __name__ == "__main__":
    sys.exit(main())
