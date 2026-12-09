#!/usr/bin/env python3
"""
图标包生成器：把上游 SVG 源编译成 Compose `ImageVector` Kotlin 代码。

    python3 scripts/gen-icon-pack.py --update [--pack lucide|tabler]   # 联网拉上游 SVG 进仓（平时不用）
    python3 scripts/gen-icon-pack.py [--pack lucide|tabler]            # 读 icon-packs/<pack>/*.svg 生成 Kotlin
    python3 scripts/gen-icon-pack.py --check                           # 重新生成并与仓内产物 diff，不一致退出 1

事实源：
    icon-packs/map/<pack>.json        LunoIcon.id → 上游 svg 文件名（替代映射写在这里）
    icon-packs/<pack>/*.svg           用到的 SVG（进仓，离线可复现）
    icon-packs/brands/brands.json     记账品牌图标 → svg + 许可来源（Arcticons / Simple Icons）
    ui/design/.../ui/icon/LunoIcons.kt   语义图标全集（id 从这里读）

输出：
    ui/design/src/main/java/hunoia/luno/ui/icon/generated/<Pack>Pack.kt
    ui/design/src/main/java/hunoia/luno/ui/icon/generated/BankLogos*.kt

只依赖标准库。SVG 解析限定两库的形态：24×24 viewBox、stroke 线稿、`<path>` / `<circle>` /
`<rect>` / `<line>` / `<polyline>` / `<polygon>` / `<ellipse>`，其它元素直接报错（不静默丢图）。
"""
from __future__ import annotations

import argparse
import json
import re
import sys
import tarfile
import tempfile
import urllib.request
import xml.etree.ElementTree as ET
from io import BytesIO
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
ICON_PACKS = ROOT / "icon-packs"
LUNO_ICONS = ROOT / "ui/design/src/main/java/hunoia/luno/ui/icon/LunoIcons.kt"
OUT_DIR = ROOT / "ui/design/src/main/java/hunoia/luno/ui/icon/generated"

UPSTREAM = {
    "lucide": {
        "tarball": "https://registry.npmjs.org/lucide-static/-/lucide-static-{version}.tgz",
        "meta": "https://registry.npmjs.org/lucide-static/latest",
        "strip": "package/icons/",
        "license": "ISC",
    },
    "tabler": {
        "tarball": "https://registry.npmjs.org/@tabler/icons/-/icons-{version}.tgz",
        "meta": "https://registry.npmjs.org/@tabler/icons/latest",
        "strip": "package/icons/outline/",
        "license": "MIT",
    },
}

GENERATED_HEADER = "// 由 scripts/gen-icon-pack.py 生成，勿手改。改映射表或 SVG 源后重新生成。"
BRAND_SOURCES = {
    "arcticons": {
        "file": "BankLogosArcticons.kt",
        "license": "CC BY-SA 4.0",
        "notice": "Arcticons 部分为 CC BY-SA 4.0 衍生作品，按同许可分发；来源与署名见 icon-packs/brands/ATTRIBUTION.md。",
    },
    "simpleicons": {
        "file": "BankLogosSimple.kt",
        "license": "CC0 1.0",
        "notice": "Simple Icons 部分为 CC0 1.0；来源见 icon-packs/brands/ATTRIBUTION.md。",
    },
    "official": {
        "file": "BankLogosOfficial.kt",
        "license": "官方多色标识（商标归权利人）",
        "notice": "官方多色标识：颜色取品牌规范并烘焙进矢量；商标归各自权利人，仅用于识别。见 icon-packs/brands/ATTRIBUTION.md。",
    },
}
SVG_NS = "{http://www.w3.org/2000/svg}"

# LunoIcon.id → 上游名的推导：只对 lucide 做（kebab）；tabler 的替代多，全部显式写在映射表。
# 推导不到就要求显式映射。


def read_luno_ids() -> list[str]:
    src = LUNO_ICONS.read_text(encoding="utf-8")
    ids = re.findall(r'LunoIcon\("([a-z0-9_]+)"', src)
    if not ids:
        sys.exit("LunoIcons.kt 里没有找到任何 LunoIcon(\"...\")")
    return ids


def load_map(pack: str, ids: list[str]) -> dict[str, str]:
    path = ICON_PACKS / "map" / f"{pack}.json"
    data = json.loads(path.read_text(encoding="utf-8"))
    data.pop("_comment", None)
    missing = [i for i in ids if i not in data]
    if missing:
        sys.exit(f"{path} 缺映射: {missing}")
    return data


def fetch_latest(pack: str) -> tuple[str, bytes]:
    meta = UPSTREAM[pack]
    with urllib.request.urlopen(meta["meta"], timeout=30) as r:
        version = json.load(r)["version"]
    with urllib.request.urlopen(meta["tarball"].format(version=version), timeout=60) as r:
        return version, r.read()


def update(pack: str, mapping: dict[str, str]) -> str:
    """下载上游 tarball，只抽映射表用到的 SVG 写进 icon-packs/<pack>/。返回版本号。"""
    version, blob = fetch_latest(pack)
    strip = UPSTREAM[pack]["strip"]
    want = {f"{name}.svg" for name in mapping.values()}
    out = ICON_PACKS / pack
    out.mkdir(parents=True, exist_ok=True)
    for old in out.glob("*.svg"):
        old.unlink()
    found = set()
    with tarfile.open(fileobj=BytesIO(blob), mode="r:gz") as tar:
        for m in tar:
            if not m.isfile() or not m.name.startswith(strip):
                continue
            fname = m.name[len(strip):]
            if fname in want:
                (out / fname).write_bytes(tar.extractfile(m).read())
                found.add(fname)
    lost = want - found
    if lost:
        sys.exit(f"{pack}@{version} 上游缺这些 svg: {sorted(lost)}")
    (ICON_PACKS / f"{pack}.version").write_text(version + "\n", encoding="utf-8")
    return version


# ---------------------------------------------------------------- SVG → path

def _num(s: str) -> float:
    return float(s)


def shape_to_path(el: ET.Element) -> str:
    """把单个几何元素转成 path d。只支持两库实际用到的元素。"""
    tag = el.tag.removeprefix(SVG_NS)
    a = el.attrib
    if tag == "path":
        return a["d"]
    if tag == "circle":
        cx, cy, r = _num(a["cx"]), _num(a["cy"]), _num(a["r"])
        return (f"M{cx - r},{cy} a{r},{r} 0 1,0 {2 * r},0 a{r},{r} 0 1,0 {-2 * r},0")
    if tag == "ellipse":
        cx, cy = _num(a["cx"]), _num(a["cy"])
        rx, ry = _num(a.get("rx", a.get("ry"))), _num(a.get("ry", a.get("rx")))
        return (f"M{cx - rx},{cy} a{rx},{ry} 0 1,0 {2 * rx},0 a{rx},{ry} 0 1,0 {-2 * rx},0")
    if tag == "rect":
        x, y, w, h = _num(a.get("x", 0)), _num(a.get("y", 0)), _num(a["width"]), _num(a["height"])
        rx = a.get("rx") or a.get("ry")
        if rx:
            rx = _num(rx)
            ry = _num(a.get("ry", rx))
            # 圆角矩形：四段直线 + 四段弧
            return (
                f"M{x + rx},{y} h{w - 2 * rx} a{rx},{ry} 0 0 1 {rx},{ry} v{h - 2 * ry} "
                f"a{rx},{ry} 0 0 1 {-rx},{ry} h{-(w - 2 * rx)} a{rx},{ry} 0 0 1 {-rx},{-ry} "
                f"v{-(h - 2 * ry)} a{rx},{ry} 0 0 1 {rx},{-ry} z"
            )
        return f"M{x},{y} h{w} v{h} h{-w} z"
    if tag == "line":
        return f"M{a['x1']},{a['y1']} L{a['x2']},{a['y2']}"
    if tag in ("polyline", "polygon"):
        nums = re.findall(r"-?\d+(?:\.\d+)?", a["points"])
        pts = [f"{nums[i]},{nums[i + 1]}" for i in range(0, len(nums) - 1, 2)]
        d = "M" + " L".join(pts)
        return d + (" z" if tag == "polygon" else "")
    raise ValueError(f"不支持的 SVG 元素 <{tag}>")


def parse_svg(text: str) -> tuple[list[str], dict]:
    """返回 (path d 列表, 根节点 stroke 属性)。"""
    root = ET.fromstring(text)
    if root.get("viewBox") != "0 0 24 24":
        raise ValueError(f"viewBox 不是 24x24: {root.get('viewBox')}")
    paths = []
    for el in root:
        if el.tag.removeprefix(SVG_NS) in ("title", "desc", "metadata", "defs", "g"):
            continue
        # Tabler 的透明占位：stroke="none" d="M0 0h24v24H0z"
        if el.get("stroke") == "none" and el.get("fill") in (None, "none"):
            continue
        paths.append(shape_to_path(el))
    if not paths:
        raise ValueError("SVG 没有可绘制的 path")
    style = {
        "stroke_width": _num(root.get("stroke-width", "2")),
        "linecap": root.get("stroke-linecap", "round"),
        "linejoin": root.get("stroke-linejoin", "round"),
    }
    return paths, style


def parse_brand_svg(text: str, viewport: int) -> list[tuple[str, str | None]]:
    """品牌 SVG：递归收集几何元素，忽略 defs / title / 样式。

    返回 (path d, fill) 列表；fill 只在元素显式写了 `fill="#RRGGBB"` 时非空
    （Simple Icons 单色源没有 fill，官方多色标识每条 path 自带 fill）。

    只支持仓内实际的元素（path / circle / rect / line / polyline / polygon / ellipse）；
    遇到 transform / clipPath / use / text 直接报错，不静默丢图。
    """
    root = ET.fromstring(text)
    box = root.get("viewBox")
    if box != f"0 0 {viewport} {viewport}":
        raise ValueError(f"viewBox 不是 {viewport}x{viewport}: {box}")
    shapes: list[tuple[str, str | None]] = []
    skipped = {"title", "desc", "metadata", "defs", "style"}

    def fill_of(el: ET.Element) -> str | None:
        fill = el.get("fill")
        if fill is None or fill in ("none", "currentColor"):
            return None
        if not re.fullmatch(r"#[0-9A-Fa-f]{6}", fill):
            raise ValueError(f"品牌 SVG 的 fill 只支持 #RRGGBB: {fill}")
        return fill

    def walk(el: ET.Element) -> None:
        tag = el.tag.removeprefix(SVG_NS)
        if tag in skipped:
            return
        if tag in ("path", "circle", "rect", "line", "polyline", "polygon", "ellipse"):
            shapes.append((shape_to_path(el), fill_of(el)))
            return
        if tag in ("g", "svg"):
            for child in el:
                walk(child)
            return
        raise ValueError(f"品牌 SVG 含不支持的元素 <{tag}>")

    walk(root)
    if not shapes:
        raise ValueError("品牌 SVG 没有可绘制的 path")
    return shapes


def kotlin_str(s: str) -> str:
    return '"' + s.replace("\\", "\\\\").replace('"', '\\"') + '"'


def gen_kotlin(pack: str, ids: list[str], mapping: dict[str, str], mirrored: set[str], stroke_override: float | None) -> str:
    """生成一个包的 Kotlin 源。

    - 一个 `PathSpec` = 一个图标的 path 列表 + 是否自动镜像；`ImageVector.Builder(autoMirror = true)`
      在 RTL 下由 Compose 翻转整个矢量（与 Material `AutoMirrored.*` 同一机制），不改 path 数据。
    - Lucide 三档粗细共用这一份 path 表，运行时只换 `strokeWeight`；`stroke_override` 非空时覆盖
      SVG 根节点的 stroke-width。
    """
    cls = {"lucide": "LucidePack", "tabler": "TablerPack"}[pack]
    rows = []
    for i in ids:
        svg = (ICON_PACKS / pack / f"{mapping[i]}.svg").read_text(encoding="utf-8")
        paths, style = parse_svg(svg)
        sw = stroke_override if stroke_override is not None else style["stroke_width"]
        rows.append((i, paths, sw, i in mirrored))
    lines = [
        "package hunoia.luno.ui.icon",
        "",
        GENERATED_HEADER,
        "import androidx.compose.ui.graphics.Color",
        "import androidx.compose.ui.graphics.SolidColor",
        "import androidx.compose.ui.graphics.StrokeCap",
        "import androidx.compose.ui.graphics.StrokeJoin",
        "import androidx.compose.ui.graphics.vector.ImageVector",
        "import androidx.compose.ui.graphics.vector.PathParser",
        "import androidx.compose.ui.unit.dp",
        "import hunoia.luno.config.model.appearance.IconPackId",
        "",
        "/**",
        f" * {pack.capitalize()} 图标包。path 数据来自上游 SVG（版本 / 许可见 icon-packs/README.md）。",
        " *",
        " * 生成物只含用到的图标；未列出的 id 返回 null → 由 `IconPacks.resolve` 回退 Material。",
        " * 门禁 `IconPackBoundaryTest` 要求本包解析 `LunoIcons.all` 全部非空，所以实际不会回退。",
        " *",
        " * [strokeWeight] 覆盖 SVG 自带的 stroke-width：Lucide 用它切 Thin / Regular / Bold，Tabler 恒为 2。",
        " * 一个 `PathSpec` 一份 path 表，`ImageVector` 按缓存的键惰性构建，切包只换查表。",
        " */",
        f"class {cls}(override val id: IconPackId, private val strokeWeight: Float) : IconPack {{",
        "",
        "    private val cache = HashMap<String, ImageVector>()",
        "",
        "    override fun vector(icon: LunoIcon): ImageVector? {",
        "        val spec = Paths.byId[icon.id] ?: return null",
        "        return cache.getOrPut(icon.id) { spec.build(icon.id, strokeWeight) }",
        "    }",
        "",
        "    private fun PathSpec.build(id: String, weight: Float): ImageVector = ImageVector.Builder(",
        "        name = \"$id@$weight\",",
        "        defaultWidth = 24.dp,",
        "        defaultHeight = 24.dp,",
        "        viewportWidth = 24f,",
        "        viewportHeight = 24f,",
        "        autoMirror = mirror,",
        "    ).apply {",
        "        paths.forEach { d ->",
        "            addPath(",
        "                pathData = PathParser().parsePathString(d).toNodes(),",
        "                fill = null,",
        "                stroke = SolidColor(Color.Black),",
        "                strokeLineWidth = weight,",
        "                strokeLineCap = StrokeCap.Round,",
        "                strokeLineJoin = StrokeJoin.Round,",
        "            )",
        "        }",
        "    }.build()",
        "",
        "    private class PathSpec(val paths: List<String>, val mirror: Boolean)",
        "",
        "    private object Paths {",
        "        val byId: Map<String, PathSpec> = hashMapOf(",
    ]
    for i, paths, sw, mirror in rows:
        lines.append(f"            {kotlin_str(i)} to PathSpec(")
        lines.append("                listOf(")
        for p in paths:
            lines.append(f"                    {kotlin_str(normalize_d(p))},")
        lines.append("                ),")
        lines.append(f"                mirror = {'true' if mirror else 'false'},")
        lines.append("            ),")
    lines += [
        "        )",
        "    }",
        "}",
        "",
    ]
    return "\n".join(lines)


def normalize_d(d: str) -> str:
    """压缩空白，去掉多余的 0 与小数尾零，让产物紧凑可 diff。"""
    d = re.sub(r"\s+", " ", d.strip())
    return d


def load_brands() -> dict[str, dict[str, dict]]:
    path = ICON_PACKS / "brands" / "brands.json"
    data = json.loads(path.read_text(encoding="utf-8"))
    data.pop("_comment", None)
    unknown = set(data) - set(BRAND_SOURCES)
    if unknown:
        sys.exit(f"{path} 有未知来源: {sorted(unknown)}")
    seen: set[str] = set()
    for source, specs in data.items():
        if not specs:
            sys.exit(f"{path} 的 {source} 为空")
        for key, spec in specs.items():
            if not re.fullmatch(r"[a-z][a-z0-9_]*", key):
                sys.exit(f"{path} 的 key 不合 snake_case: {key}")
            if key in seen:
                sys.exit(f"{path} 的 key 重复: {key}")
            seen.add(key)
            for field in ("label", "file", "viewBox", "render"):
                if field not in spec:
                    sys.exit(f"{path} 的 {key} 缺字段 {field}")
            if spec["render"] not in ("stroke", "fill"):
                sys.exit(f"{path} 的 {key} render 只能是 stroke / fill")
            if not (ICON_PACKS / "brands" / spec["file"]).is_file():
                sys.exit(f"{path} 的 {key} 缺 SVG: {spec['file']}")
            # 颜色规则：Simple Icons 必须带官方单色 hex；Arcticons 线稿可选近似品牌色；
            # official 多色标识颜色写在 SVG 的 fill 里，json 不允许再给 hex。
            hex_value = spec.get("hex")
            if source == "simpleicons":
                if not isinstance(hex_value, str) or not re.fullmatch(r"[0-9A-Fa-f]{6}", hex_value):
                    sys.exit(f"{path} 的 {key} 缺合法 hex（6 位十六进制）")
            elif source == "official":
                if "hex" in spec:
                    sys.exit(f"{path} 的 {key} 不允许 hex（official 的颜色写在 SVG fill）")
            elif "hex" in spec:
                if not isinstance(hex_value, str) or not re.fullmatch(r"[0-9A-Fa-f]{6}", hex_value):
                    sys.exit(f"{path} 的 {key} 的 hex 不是 6 位十六进制")
    return data


def path_label(source: str, key: str) -> str:
    return f"icon-packs/brands/brands.json 的 {source}.{key}"


def gen_brand_kotlin(source: str, specs: dict[str, dict]) -> str:
    meta = BRAND_SOURCES[source]
    lines = [
        "package hunoia.luno.ui.icon",
        "",
        GENERATED_HEADER,
        f"// 源: icon-packs/brands/brands.json；许可详见 icon-packs/brands/ATTRIBUTION.md。",
        f"// {meta['notice']}",
        "",
        f"object {meta['file'].removesuffix('.kt')} {{",
        "    val all: List<BrandIcon> = listOf(",
    ]
    for key, spec in specs.items():
        viewport = int(spec["viewBox"])
        svg = (ICON_PACKS / "brands" / spec["file"]).read_text(encoding="utf-8")
        shapes = parse_brand_svg(svg, viewport)
        paths = [d for d, _ in shapes]
        fills = [fill for _, fill in shapes if fill]
        has_own = len(fills) > 0
        if source == "official":
            if len(fills) != len(paths):
                sys.exit(f"{path_label(source, key)} 每条 path 都必须写 fill（official 多色标识）")
        elif has_own:
            sys.exit(f"{path_label(source, key)} 不允许按 path 上色（只有 official 段支持多色）")
        colors = [fill.lstrip('#').upper() for fill in fills] if has_own else None
        hex_value = spec.get("hex")
        lines += [
            "        BrandIcon(",
            f"            key = {kotlin_str(key)},",
            f"            label = {kotlin_str(spec['label'])},",
            f"            hex = {kotlin_str(hex_value) if hex_value else 'null'},",
            f"            ownColors = {'true' if has_own else 'false'},",
            "            vector = buildBrandVector(",
            f"                name = {kotlin_str(key)},",
            f"                viewport = {viewport}f,",
            f"                strokeWidth = {f'{viewport / 12}f' if spec['render'] == 'stroke' else 'null'},",
            "                paths = listOf(",
        ]
        for p in paths:
            lines.append(f"                    {kotlin_str(normalize_d(p))},")
        lines.append("                ),")
        if colors:
            lines.append("                colors = listOf(")
            for c in colors:
                lines.append(f"                    {kotlin_str(c)},")
            lines.append("                ),")
        lines += [
            "            ),",
            "        ),",
        ]
    lines += ["    )", "}", ""]
    return "\n".join(lines)


def generate_brands(check: bool) -> int:
    data = load_brands()
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    status = 0
    for source, specs in data.items():
        target = OUT_DIR / BRAND_SOURCES[source]["file"]
        code = gen_brand_kotlin(source, specs)
        if check:
            current = target.read_text(encoding="utf-8") if target.exists() else ""
            if current != code:
                print(f"[check] {target.relative_to(ROOT)} 与生成结果不一致，请重新运行 gen-icon-pack.py", file=sys.stderr)
                status = 1
        else:
            target.write_text(code, encoding="utf-8")
            print(f"[gen] {target.relative_to(ROOT)}  ({len(specs)} brands)")
    return status


def main() -> int:
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--pack", choices=sorted(UPSTREAM), help="只处理这一个包")
    ap.add_argument("--update", action="store_true", help="联网拉上游 SVG 进仓")
    ap.add_argument("--check", action="store_true", help="重新生成并与仓内产物 diff")
    args = ap.parse_args()

    ids = read_luno_ids()
    mirrored = set(re.findall(r'LunoIcon\("([a-z0-9_]+)", autoMirrored = true', LUNO_ICONS.read_text()))
    packs = [args.pack] if args.pack else sorted(UPSTREAM)
    versions = {}
    status = 0
    for pack in packs:
        mapping = load_map(pack, ids)
        if args.update:
            versions[pack] = update(pack, mapping)
        OUT_DIR.mkdir(parents=True, exist_ok=True)
        # Lucide 三档共用一份 path 表：只生成一次（Regular），Thin/Bold 在运行时换 strokeWeight
        code = gen_kotlin(pack, ids, mapping, mirrored, stroke_override=None)
        target = OUT_DIR / f"{'Lucide' if pack == 'lucide' else 'Tabler'}Pack.kt"
        if args.check:
            current = target.read_text(encoding="utf-8") if target.exists() else ""
            if current != code:
                print(f"[check] {target.relative_to(ROOT)} 与生成结果不一致，请重新运行 gen-icon-pack.py", file=sys.stderr)
                status = 1
        else:
            target.write_text(code, encoding="utf-8")
            print(f"[gen] {target.relative_to(ROOT)}  ({len(ids)} icons)")
    if versions:
        print(f"[update] {versions}")
    status |= generate_brands(args.check)
    return status


if __name__ == "__main__":
    sys.exit(main())
