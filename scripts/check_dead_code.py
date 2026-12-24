#!/usr/bin/env python3
"""无入口 / 未引用顶层声明门禁。

不只按「被谁调用」看死代码，而是从「发布源码里有没有任何引用」这一层兜底：

- 扫描各模块 `src/main` 的 Kotlin 顶层非 private 声明（fun/val/var/class/object/interface）；
- 若某声明的名字在整个 `src/main` 里只出现一次（就是它自己的声明），判为「无引用」；
- 白名单只放**天然零源码引用**的入口：
  * AndroidManifest 里的组件类（Activity / Service / Receiver / Provider，只被 XML 引用）；
  * `ModuleRules.plugins` 登记的插件 contributor 对象（由生成的 `GeneratedPlugins.kt` 反射装配，
    生成物在 build/，源码里看不到直接引用）；
  * 代码生成器模板引用的类型（`PluginRef`）；
  * 两个被 arch 门禁测试（`SettingsCatalogGateTest` / `LibraryCategoryTest`）单独引用的辅助符号。

注释里提到名字不算引用（先剥注释再数）；字符串字面量里的引用算引用（反射 / id 语义）。
与 `check_unused_imports.py` 同类：结构扫描 + 显式白名单，命中即失败。
"""
import glob
import os
import re
import sys
from collections import Counter

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
os.chdir(ROOT)

MAIN_ROOTS = (
    "app/src/main/**/*.kt",
    "capability/*/src/main/**/*.kt",
    "core/*/src/main/**/*.kt",
    "feature/*/src/main/**/*.kt",
    "ui/*/src/main/**/*.kt",
)
DEBUG_ROOTS = (
    "app/src/debug/**/*.kt",
    "capability/*/src/debug/**/*.kt",
    "core/*/src/debug/**/*.kt",
    "feature/*/src/debug/**/*.kt",
    "ui/*/src/debug/**/*.kt",
)

# 天然零源码引用的入口 / 生成物支撑 / 门禁测试辅助（改动需在此写清理由）。
ALLOW = {
    # 生成注册表 GeneratedPlugins.kt 的反序列化目标类型（由 GeneratePluginRegistry 产出）。
    "PluginRef",
    # 以下两个被 arch 门禁测试单独引用，不是生产调用。
    "knownPreviewKeys",  # SettingsCatalogGateTest：校验首页卡 previewKey 有实现
    "registeredLibraryTypeIds",  # LibraryCategoryTest：校验分类登记表无残留
}

WORD = re.compile(r"[A-Za-z_][A-Za-z0-9_]*")
DECL = re.compile(
    r"^(?:@\w+(?:\([^)]*\))?\s*)*"
    r"(?:internal\s+|public\s+|abstract\s+|open\s+|sealed\s+|data\s+|enum\s+|inline\s+|suspend\s+|operator\s+|value\s+|annotation\s+)*"
    r"(fun|val|var|class|object|interface)\s+(?:<[^>]+>\s*)?([A-Za-z_][A-Za-z0-9_]*)"
)


def strip_comments(text: str) -> str:
    """去掉 // 与 /* */ 注释，保留字符串字面量（与 ArchScope.codeText 同口径，粗略版）。"""
    out = []
    i, n = 0, len(text)
    while i < n:
        c = text[i]
        if c == "/" and i + 1 < n and text[i + 1] == "/":
            while i < n and text[i] != "\n":
                i += 1
        elif c == "/" and i + 1 < n and text[i + 1] == "*":
            i += 2
            while i < n and not (text[i] == "*" and i + 1 < n and text[i + 1] == "/"):
                i += 1
            i += 2
        elif c in ('"', "'"):
            q = c
            out.append(c)
            i += 1
            while i < n:
                out.append(text[i])
                if text[i] == "\\" and i + 1 < n:
                    out.append(text[i + 1])
                    i += 2
                    continue
                if text[i] == q:
                    i += 1
                    break
                i += 1
        else:
            out.append(c)
            i += 1
    return "".join(out)


def plugin_simple_names() -> set:
    path = "build-logic/src/main/kotlin/luno/arch/ModuleRules.kt"
    if not os.path.exists(path):
        return set()
    txt = open(path, encoding="utf-8").read()
    return {fqn.split(".")[-1] for fqn in re.findall(r'PluginSpec\("([^"]+)"', txt)}


def manifest_component_names() -> set:
    names = set()
    for mf in glob.glob("**/AndroidManifest.xml", recursive=True):
        if "/build/" in mf:
            continue
        txt = open(mf, encoding="utf-8").read()
        for full in re.findall(r'android:name="([^"]+)"', txt):
            names.add(full.split(".")[-1])
    return names


def main() -> int:
    files = sorted({p for g in MAIN_ROOTS for p in glob.glob(g, recursive=True)})
    # 声明只在 src/main 里找；引用（是否被用到）把 src/debug 也算上——debug 设计画廊等开发工具
    # 引用到的组件不算「生产没用」的死代码。
    ref_files = sorted(set(files) | {p for g in DEBUG_ROOTS for p in glob.glob(g, recursive=True)})
    texts = {p: strip_comments(open(p, encoding="utf-8").read()) for p in files}
    ref_texts = {p: strip_comments(open(p, encoding="utf-8").read()) for p in ref_files}
    counts = Counter()
    for t in ref_texts.values():
        counts.update(WORD.findall(t))

    allow = set(ALLOW) | plugin_simple_names() | manifest_component_names()

    problems = []
    for p in files:
        if "@Preview" in texts[p]:
            continue
        for lineno, line in enumerate(texts[p].split("\n"), 1):
            if line[:1] in (" ", "\t"):
                continue
            m = DECL.match(line)
            if not m:
                continue
            name = m.group(2)
            if name in ("get", "set", "invoke", "provideDelegate", "component1", "component2"):
                continue
            if counts.get(name, 0) <= 1 and name not in allow:
                problems.append(f"{os.path.relpath(p)}:{lineno}: {m.group(1)} {name} 在 src/main 里没有任何引用（疑似无入口死代码）")

    for line in problems:
        print(line)
    print("TOTAL orphan declarations:", len(problems))
    return 1 if problems else 0


if __name__ == "__main__":
    sys.exit(main())
