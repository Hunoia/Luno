#!/usr/bin/env python3
"""维护规范文档的“派生事实”与引用检查。

规范文档（architecture.md / ui-guidelines.md）只写不变量与契约，不手写：
模块清单、备份域、UI token 值、UI 组件路径、进程组件清单。

这些事实统一从源码生成到 docs/reference/，规范只链接过去。

用法：
  python3 scripts/spec_docs.py generate   # 重新生成 docs/reference/
  python3 scripts/spec_docs.py check      # 校验生成物是否最新、规范内链接是否有效
"""
from __future__ import annotations

import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
DOCS = ROOT / "docs"
REF = DOCS / "reference"

SPEC_FILES = [
    DOCS / "README.md",
    DOCS / "architecture.md",
    DOCS / "ui-guidelines.md",
    DOCS / "architecture_future.md",
    DOCS / "archive.md",
]

AUTO = (
    "> **AUTO-GENERATED — 不要手工编辑。**\n"
    "> 由 `python3 scripts/spec_docs.py generate` 从源码生成；"
    "`check` 会验证本文与源码一致。\n\n"
)


def read(path: Path) -> str:
    return path.read_text(encoding="utf-8")


def rel(path: Path) -> str:
    return str(path.relative_to(ROOT))


# 尺寸 token 的事实源：Dimension.kt 为主，DockDimension.kt 单独承载双球停靠栏的纯尺寸
# （拆开的原因见该文件头注释：形状库的字节码版本高于单测 JVM）。
TOKEN_SOURCES = (
    "ui/design/src/main/java/hunoia/luno/ui/theme/Dimension.kt",
    "ui/design/src/main/java/hunoia/luno/ui/theme/DockDimension.kt",
    "ui/design/src/main/java/hunoia/luno/ui/theme/PaletteDimension.kt",
    "ui/design/src/main/java/hunoia/luno/ui/theme/SheetDimension.kt",
    "ui/design/src/main/java/hunoia/luno/ui/theme/MenuDimension.kt",
)


def modules_doc() -> str:
    settings = read(ROOT / "settings.gradle.kts")
    modules = re.findall(r'include\("(:[^"]+)"\)', settings)
    lines = [
        "# 模块清单（自动生成）",
        "",
        AUTO + "> 来源：`settings.gradle.kts`、各模块 `build.gradle.kts`。",
        "",
        "| 模块 | 直接依赖 |",
        "|---|---|",
    ]
    for module in modules:
        build_file = ROOT / module.lstrip(":").replace(":", "/") / "build.gradle.kts"
        deps = []
        if build_file.is_file():
            deps = sorted(set(re.findall(r'project\("(:[^"]+)"\)', read(build_file))))
        dep_text = ", ".join(f"`{dep}`" for dep in deps) if deps else "—"
        lines.append(f"| `{module}` | {dep_text} |")
    lines.append("")
    return "\n".join(lines)


def backup_domains_doc() -> str:
    backup = read(ROOT / "core/data/src/main/java/hunoia/luno/config/model/Backup.kt")
    # 枚举可带构造参数（`GESTURE(R.string.backup_domain_gesture)`）：只要常量名。
    enum_match = re.search(r"enum class BackupDomain\b[^{]*\{(.*?)\}", backup, re.S)
    domains = []
    if enum_match:
        body = enum_match.group(1)
        # 枚举常量上允许写 KDoc / 行注释；表格只取常量名，不能把注释带进名称。
        body = re.sub(r"/\*.*?\*/", "", body, flags=re.S)
        body = re.sub(r"//[^\n]*", "", body)
        domains = re.findall(r"(?m)^\s*([A-Z][A-Z0-9_]*)", body)
    versions = dict(re.findall(r"const val (\w+) = (\d+)", backup))

    registry = read(
        ROOT / "core/backup/src/main/java/hunoia/luno/core/backup/BackupDomains.kt"
    )
    registered = set(re.findall(r"domain = BackupDomain\.(\w+)", registry))

    lines = [
        "# 备份域（自动生成）",
        "",
        AUTO + "> 来源：`core/data/.../config/model/Backup.kt`、"
        "`core/backup/.../BackupDomains.kt`。",
        "",
        "| 域 | Schema 版本 | 已注册 |",
        "|---|---|---|",
    ]
    for domain in domains:
        version = versions.get(domain, "—")
        lines.append(
            f"| `{domain}` | `{version}` | {'是' if domain in registered else '否'} |"
        )
    lines.extend(
        [
            "",
            "新增/删除域：修改 `BackupDomain` 与 `Backup`，在 `BuiltinBackupDomains` 注册 `BackupDomainSpec`；"
            "不要改规范文档里的清单。不写旧数据迁移：旧备份照样导入，旧字段丢弃 / 缺字段回默认，"
            "不按版本拒收（见 architecture §11.2）。",
            "",
        ]
    )
    return "\n".join(lines)


def ui_tokens_doc() -> str:
    lines = [
        "# UI token 清单（自动生成）",
        "",
        AUTO + "> 来源：`ui/design/.../theme/*Dimension.kt`（唯一事实源；通用在 `Dimension.kt`，域专用在 `Palette` / `Sheet` / `Menu` / `DockDimension.kt`）。",
        "",
        "| token | 值 | 源码位置 |",
        "|---|---|---|",
    ]
    token_re = re.compile(r"^(?:const )?val\s+(\w+)\s*=\s*(.+?)\s*$")
    for relative in TOKEN_SOURCES:
        source = ROOT / relative
        for lineno, line in enumerate(read(source).splitlines(), start=1):
            match = token_re.match(line)
            if not match:
                continue
            name, value = match.group(1), match.group(2).replace("|", r"\|")
            lines.append(f"| `{name}` | `{value}` | `{source.name}:{lineno}` |")
    lines.append("")
    return "\n".join(lines)


def ui_components_doc() -> str:
    root = ROOT / "ui/design/src/main/java/hunoia/luno/ui/component"
    # 允许 `fun <T> Name(...)`（泛型）与 `fun Modifier.name(...)`（扩展）：只捕获真正的名字，
    # 否则索引会漏泛型（WheelColumn 踩过）或把接收者 `Modifier` / `ColumnScope` 当组件名。
    # `private` 是文件内实现细节，不进组件索引。
    # 只认**行首**的 `@Composable fun`：类 / 作用域内的成员 Composable（如 LunoPageScope.list）
    # 不是页面可复用的顶层组件，不能进索引。
    composable_re = re.compile(
        r"^@Composable\s+(?:(internal|public)\s+)?fun\s+(?:<[^<>]*>\s*)?(?:[\w.<>]+\.)?(\w+)",
        re.MULTILINE,
    )
    lines = [
        "# UI 组件索引（自动生成）",
        "",
        AUTO + "> 来源：`ui/design/src/main/java/hunoia/luno/ui/component/**/*.kt`（只列非 `private` 顶层 Composable）。",
        "",
        "| 文件 | 顶层 Composable |",
        "|---|---|",
    ]
    for path in sorted(root.rglob("*.kt")):
        names = list(dict.fromkeys(name for _vis, name in composable_re.findall(read(path))))
        name_text = ", ".join(f"`{name}`" for name in names) if names else "—"
        lines.append(f"| `{rel(path)}` | {name_text} |")
    lines.append("")
    return "\n".join(lines)


def process_components_doc() -> str:
    manifest = read(ROOT / "app/src/main/AndroidManifest.xml")
    tag_re = re.compile(
        r"<(activity|service|receiver|provider)\b(.*?)(?:/>|>(.*?)</\1>)", re.S
    )
    lines = [
        "# 进程组件（自动生成）",
        "",
        AUTO + "> 来源：`app/src/main/AndroidManifest.xml`。",
        "",
        "| 类型 | 组件 | 进程 |",
        "|---|---|---|",
    ]
    for kind, attrs, _body in tag_re.findall(manifest):
        name_match = re.search(r'android:name="([^"]+)"', attrs)
        if not name_match:
            continue
        process_match = re.search(r'android:process="([^"]+)"', attrs)
        name = name_match.group(1)
        process = process_match.group(1) if process_match else "主进程"
        lines.append(f"| `{kind}` | `{name}` | `{process}` |")
    lines.append("")
    return "\n".join(lines)


def build_files() -> dict[str, str]:
    return {
        "modules.md": modules_doc(),
        "backup-domains.md": backup_domains_doc(),
        "ui-tokens.md": ui_tokens_doc(),
        "ui-components.md": ui_components_doc(),
        "process-components.md": process_components_doc(),
    }


STRING_KEY_RE = re.compile(r'<string\s+name="([^"]+)"')
QUALIFIED_REF_RE = re.compile(r"([\w.]+?)\.R\.string\.([A-Za-z0-9_]+)")
PLAIN_REF_RE = re.compile(r"(?<![\w.])R\.string\.([A-Za-z0-9_]+)")
ALIAS_IMPORT_RE = re.compile(r"import\s+([\w.]+)\.R\s+as\s+(\w+)")
AT_STRING_RE = re.compile(r"@string/([A-Za-z0-9_]+)")

def _module_namespace(module: Path) -> str | None:
    build = module / "build.gradle.kts"
    if not build.is_file():
        return None
    match = re.search(r'namespace\s*=\s*"([^"]+)"', read(build))
    return match.group(1) if match else None


def _string_keys(path: Path) -> set[str]:
    return set(STRING_KEY_RE.findall(read(path))) if path.is_file() else set()


def _string_refs_by_namespace() -> dict[str, set[str]]:
    """namespace -> 被引用到的 string key。

    三种引用形式都要认：
    - 本模块的 `R.string.x`（`AnnotateR.string.x` 这种别名不算本模块）
    - `import <ns>.R as Foo` 之后写的 `Foo.string.x`
    - XML 里的 `@string/x`（归属所在模块）
    """
    modules = [ROOT / "app"] + [
        p for group in ("core", "feature", "ui", "capability")
        for p in sorted((ROOT / group).glob("*")) if (p / "build.gradle.kts").is_file()
    ]
    namespace_of_file: dict[Path, str] = {}
    for module in modules:
        ns = _module_namespace(module)
        if ns is None:
            continue
        for path in (module / "src/main").rglob("*"):
            if path.is_file() and path.suffix in {".kt", ".xml"} and "/build/" not in path.as_posix():
                namespace_of_file.setdefault(path, ns)

    refs: dict[str, set[str]] = {}
    known = set(namespace_of_file.values())
    for path, own_ns in namespace_of_file.items():
        text = read(path)
        aliases = {alias: ns for ns, alias in ALIAS_IMPORT_RE.findall(text)}
        bucket = refs.setdefault(own_ns, set())
        for qualifier, key in QUALIFIED_REF_RE.findall(text):
            if qualifier in aliases:
                refs.setdefault(aliases[qualifier], set()).add(key)
            elif qualifier in known:
                refs.setdefault(qualifier, set()).add(key)
        for alias, ns in aliases.items():
            if alias.endswith("R"):
                refs.setdefault(ns, set()).update(
                    re.findall(re.escape(alias) + r"\.string\.([A-Za-z0-9_]+)", text),
                )
        bucket.update(PLAIN_REF_RE.findall(text))
        bucket.update(AT_STRING_RE.findall(text))
    return refs


def _unused_strings(module: Path, refs: dict[str, set[str]]) -> list[str]:
    """模块自己的 string 必须被全仓引用，否则就是搬迁后没删的旧副本。"""
    ns = _module_namespace(module)
    if ns is None:
        return []
    keys = _string_keys(module / "src/main/res/values/strings.xml")
    return sorted(keys - refs.get(ns, set()))


def _settings_modules() -> set[str]:
    text = read(ROOT / "settings.gradle.kts")
    return set(re.findall(r'include\("(:[^"]+)"\)', text))


def _test_class_names() -> set[str]:
    names: set[str] = set()
    for group in ("app", "core", "feature", "ui", "capability"):
        base = ROOT / group
        if not base.is_dir():
            continue
        for path in base.rglob("*.kt"):
            posix = path.as_posix()
            if "/src/test/" in posix and "/build/" not in posix:
                names.add(path.stem)
    return names


DOC_ALIASES = {
    "architecture": "architecture",
    "架构": "architecture",
    "ui-guidelines": "ui-guidelines",
    "archive": "archive",
    "归档": "archive",
}


def _headings(path: Path) -> set[str]:
    """章节号集合：`##` / `###` / `####` 的编号，支持多级（如 2.1.1）。"""
    return set(re.findall(r"^#{2,4}\s+(\d+(?:\.\d+)*)", read(path), re.M))


def check_spec_section_refs() -> list[str]:
    """ui-guidelines / archive 的 `§N` 引用校验。

    规则：同一行出现了文档名（architecture / ui-guidelines / archive）时，
    该行的引用按「本文档 + 被点名文档」的并集校验（跨文档引用）；否则只认本文档的章节。
    这样既能抓住「§2.2 其实是 §1 第 1 条」这类错引，也不会误伤
    「见 architecture §7.2」这种合法跨文档引用。
    """
    paths = [p for p in SPEC_FILES if p.stem != "architecture"]
    heading_sets = {p.stem: _headings(p) for p in paths}
    heading_sets.update({p.stem: _headings(p) for p in SPEC_FILES if p.is_file()})
    errors: list[str] = []
    for path in paths:
        if not path.is_file():
            continue
        for lineno, line in enumerate(read(path).splitlines(), 1):
            named = {stem for alias, stem in DOC_ALIASES.items() if alias in line}
            # 本文档的章节永远有效：一行里提到别的文档，不代表这行其它 § 引用都指向它
            allowed: set[str] = set(heading_sets.get(path.stem, set()))
            for name in named:
                allowed |= heading_sets.get(name, set())
            for ref in re.findall(r"§(\d+(?:\.\d+)*)", line):
                if ref not in allowed:
                    errors.append(
                        f"{rel(path)}:{lineno}：引用了不存在的章节 §{ref}"
                        + ("（跨文档）" if named else "")
                    )
    return errors


def check_architecture_drift() -> list[str]:
    """规范正文漂移检查：实现路径、模块名、门禁类、章节引用。"""
    path = DOCS / "architecture.md"
    text = read(path)
    errors: list[str] = []

    # 正文不写实现文件路径；事实源用模块名 / 链接指代。
    for match in sorted(set(re.findall(r"`([^`]+\.kts?)`", text))):
        errors.append(f"{rel(path)}：正文出现实现文件路径 `{match}`")

    modules = _settings_modules()
    # 只校验真实模块组，避免把进程名（:service）和反例（:shared:*）当模块。
    module_re = re.compile(r":(?:core|feature|capability|ui|app)(?::[a-z][a-z0-9-]*)?(?![\w*:])")
    for module in sorted(set(module_re.findall(text))):
        if module not in modules:
            errors.append(f"{rel(path)}：引用了不存在的模块 {module}")

    headings = set(re.findall(r"^#{2,3}\s+(\d+(?:\.\d+)?)", text, re.M))
    for ref in sorted(set(re.findall(r"§(\d+(?:\.\d+)?)", text))):
        if ref not in headings:
            errors.append(f"{rel(path)}：引用了不存在的章节 §{ref}")
    return errors


def generate() -> int:
    REF.mkdir(parents=True, exist_ok=True)
    for name, content in build_files().items():
        (REF / name).write_text(content, encoding="utf-8")
        print(f"wrote {rel(REF / name)}")
    return 0


def check_no_pending_gate_markers() -> list[str]:
    """规范里不得留下 `[待补门禁]`：每条规则必须归入自动门禁或 `[人工]` + 判断要点。"""
    errors: list[str] = []
    for path in SPEC_FILES:
        if path.stem == "archive" or not path.is_file():
            continue
        for lineno, line in enumerate(read(path).splitlines(), 1):
            if "[待补门禁]" in line:
                errors.append(f"{rel(path)}:{lineno}：未归类门禁标记（改 [gate: ...] 或 [人工] 并写判断要点）")
    return errors


def check_gate_names() -> list[str]:
    """门禁登记双向校验（architecture §14.1）。

    - 规范里点名的门禁测试类必须存在（archive 是历史记录，不校验）；
    - `app/src/test/.../arch/` 下每个门禁测试都必须在 architecture.md 登记，否则它守的规则无人知晓。
    """
    errors: list[str] = []
    tests = _test_class_names()
    for path in SPEC_FILES:
        if path.stem not in ("architecture", "ui-guidelines") or not path.is_file():
            continue
        for name in sorted(set(re.findall(r"\b([A-Z][A-Za-z0-9]*Test)\b", read(path)))):
            if name not in tests:
                errors.append(f"{rel(path)}：门禁测试不存在 {name}")

    architecture = read(DOCS / "architecture.md") if (DOCS / "architecture.md").is_file() else ""
    for path in sorted((ROOT / "app/src/test/java/hunoia/luno/arch").glob("*Test.kt")):
        if path.stem not in architecture:
            errors.append(f"{rel(path)}：门禁未在 architecture.md §14.1 登记")
    return errors


# 形似 token 但属于平台 / Compose 的类型，不属于 ui:design。
PLATFORM_LOOKALIKE_TOKENS = {"MotionDurationScale"}


def check_ui_token_names() -> list[str]:
    """ui-guidelines 正文点名的动效 token（`Motion*`）与按压组件（`Press*`）必须在 ui:design 存在。"""
    path = DOCS / "ui-guidelines.md"
    if not path.is_file():
        return []
    sources = [
        read(p)
        for p in sorted((ROOT / "ui/design/src/main").rglob("*.kt"))
        if "/build/" not in p.as_posix()
    ]
    joined = "\n".join(sources)
    errors: list[str] = []
    for name in sorted(set(re.findall(r"`((?:Motion|Press)[A-Z][A-Za-z0-9]*)`", read(path))) - PLATFORM_LOOKALIKE_TOKENS):
        if not any(name in text for text in sources):
            errors.append(f"{rel(path)}：正文引用的 token / 组件 {name} 在 ui:design 不存在")
    return errors


def check_heading_order() -> list[str]:
    """同级编号标题必须递增：防止 §2.5 插在 §2.2 之前这类结构性错位。"""
    errors: list[str] = []
    for path in SPEC_FILES:
        if not path.is_file() or path.stem == "archive":
            continue
        last: dict[str, int] = {}
        for lineno, line in enumerate(read(path).splitlines(), 1):
            match = re.match(r"#{2,4}\s+(\d+(?:\.\d+)*)\.?\s", line)
            if not match:
                continue
            parts = match.group(1).split(".")
            parent, current = ".".join(parts[:-1]), int(parts[-1])
            if current <= last.get(parent, 0):
                errors.append(f"{rel(path)}:{lineno}：标题编号 {match.group(1)} 未递增（同级上一个为 {last[parent]}）")
            last[parent] = current
    return errors


# 规范体量（字节）：**基线 + 登记增量**，不再「只降不升」的硬封顶。
#
# 规范只写跨页面不变量，实现叙述下沉到模块 README / archive——这条纪律靠「登记」维持，
# 不靠总量冻结：应用持续加功能，规范必然要长，硬封顶只会逼着把规则写坏或塞进注释。
#
# 改法：
# - 瘦完规范后，把 SPEC_SIZE_BASELINE 调低（基线棘轮，只降不升）。
# - 新增功能域带来的规范增量登记在 SPEC_SIZE_ALLOWANCE（写明这次为什么长），
#   用完把额度调回，或把实现叙述下沉后再把基线调低。
SPEC_SIZE_BASELINE = {
    "architecture.md": 125161,
    "ui-guidelines.md": 155966,
}
# 登记增量：额度与理由必须成对出现（改了要同步改理由）。
SPEC_SIZE_ALLOWANCE = {
    "architecture.md": 8_000,
    "ui-guidelines.md": 12_000,
}
# 每份额度的理由（必须非空；`check_spec_budget` 会校验额度与理由成对）。
SPEC_SIZE_ALLOWANCE_REASONS = {
    "architecture.md": (
        "2026-12-19 记录域分类学收口 + 整合提交丢失项恢复：新增三类记录方式与录入方式的"
        "判据、写入口径、日聚合口径、回顾页、减少型目标，以及打卡的「每日 N 次」与批量记录——"
        "都是跨页面的不变量，必须写在规范里；实现叙述已下沉到模块 README 与 archive。"
    ),
    "ui-guidelines.md": (
        "2026-12-19 记录域分类学收口 + 整合提交丢失项恢复：新增记录域交互与版式判据，"
        "与 architecture.md 同批登记；实现叙述已下沉到模块 README 与 archive。"
    ),
}
# 单行长度上限：超长行是「一段实现流水账塞进一个 bullet」的信号
SPEC_LINE_LIMIT = 2000


def check_spec_budget() -> list[str]:
    errors: list[str] = []
    for name, allowance in SPEC_SIZE_ALLOWANCE.items():
        if name not in SPEC_SIZE_BASELINE:
            errors.append(f"SPEC_SIZE_ALLOWANCE 登记了不存在的规范文件：{name}")
        if allowance < 0:
            errors.append(f"SPEC_SIZE_ALLOWANCE[{name}] 不能为负数：{allowance}")
        if allowance > 0 and not SPEC_SIZE_ALLOWANCE_REASONS.get(name, "").strip():
            errors.append(f"SPEC_SIZE_ALLOWANCE[{name}] = {allowance} 缺少非空理由（补 SPEC_SIZE_ALLOWANCE_REASONS）")
    for name in SPEC_SIZE_ALLOWANCE_REASONS:
        if name not in SPEC_SIZE_ALLOWANCE:
            errors.append(f"SPEC_SIZE_ALLOWANCE_REASONS 登记了没有额度的文件：{name}")
    for name, baseline in SPEC_SIZE_BASELINE.items():
        path = DOCS / name
        if not path.is_file():
            continue
        allowance = SPEC_SIZE_ALLOWANCE.get(name, 0)
        limit = baseline + allowance
        size = path.stat().st_size
        if size > limit:
            errors.append(
                f"{name}：{size} 字节，超过基线 {baseline} + 登记增量 {allowance} = {limit}"
                "（规范只写不变量；实现叙述下沉到模块 README / archive；"
                "确需扩容就在 SPEC_SIZE_ALLOWANCE 里登记本次增量并写明理由）"
            )
    for path in SPEC_FILES:
        if not path.is_file():
            continue
        for lineno, line in enumerate(read(path).splitlines(), 1):
            if len(line) > SPEC_LINE_LIMIT:
                errors.append(f"{rel(path)}:{lineno}：单行 {len(line)} 字符，超过 {SPEC_LINE_LIMIT}（拆成判据 + 指针）")
                break
    return errors


def check() -> int:
    errors: list[str] = []
    for name, expected in build_files().items():
        path = REF / name
        if not path.is_file():
            errors.append(f"缺少生成文件：{rel(path)}（运行 generate）")
        elif read(path) != expected:
            errors.append(f"生成文件已过期：{rel(path)}（运行 generate）")

    link_re = re.compile(r"\]\(([^)]+)\)")
    for path in SPEC_FILES:
        if not path.is_file():
            errors.append(f"缺少规范文件：{rel(path)}")
            continue
        for target in link_re.findall(read(path)):
            target = target.strip()
            if not target or target.startswith(("#", "http://", "https://", "mailto:")):
                continue
            relative = target.split("#", 1)[0]
            if relative and not (path.parent / relative).exists():
                errors.append(f"{rel(path)}：链接不存在 -> {target}")


    # 资源去重：字符串只在真正使用它的模块里定义。
    # 页面搬到 feature 后，app 里那份必须删掉，否则改一处漏一处。
    modules = [ROOT / "app"]
    for group in ("core", "feature", "ui", "capability"):
        modules += sorted(p for p in (ROOT / group).glob("*") if (p / "build.gradle.kts").is_file())
    string_refs = _string_refs_by_namespace()
    for module in modules:
        unused = _unused_strings(module, string_refs)
        if unused:
            errors.append(
                f"{rel(module)}：strings.xml 里有未被本模块引用的条目 {len(unused)} 个"
                f"（示例：{', '.join(unused[:5])}）——搬到 feature 后 app 的旧副本要删掉",
            )

    if errors:
        print("\n".join(errors))
        print("\nspec docs check FAILED")
        return 1

    drift = check_architecture_drift()
    if drift:
        print("\n".join(drift))
        print("\nspec docs check FAILED")
        return 1

    problems = (
        check_spec_section_refs()
        + check_no_pending_gate_markers()
        + check_gate_names()
        + check_ui_token_names()
        + check_heading_order()
        + check_spec_budget()
    )
    if problems:
        print("\n".join(problems))
        print("\nspec docs check FAILED")
        return 1
    print("spec docs check OK")
    return 0


def main() -> int:
    command = sys.argv[1] if len(sys.argv) > 1 else "check"
    if command == "generate":
        return generate()
    if command == "check":
        return check()
    print(__doc__)
    return 2


if __name__ == "__main__":
    raise SystemExit(main())
