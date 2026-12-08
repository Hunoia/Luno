# icon-packs

> 这里只放 **Luno 自身 UI 图标包**（Lucide / Tabler）。给其他 App 换图标的**应用图标包**是另一套：
> 读系统里已安装的 ADW / Nova / GO 兼容包（`appfilter.xml`），见 `ui-guidelines` §2.5「应用图标包」。

内置图标包的 SVG 源与映射表。由 `scripts/gen-icon-pack.py` 编译成
`ui/design/src/main/java/hunoia/luno/ui/icon/generated/` 下的 Kotlin `ImageVector`。

## 目录

```
icon-packs/
  map/lucide.json    LunoIcon.id → lucide-static 图标名（语义替代写在这里）
  map/tabler.json    LunoIcon.id → @tabler/icons outline 图标名
  lucide/*.svg       用到的 Lucide SVG（进仓，离线可复现）
  tabler/*.svg       用到的 Tabler outline SVG
  brands/            记账账户品牌图标（Arcticons / Simple Icons）
  <pack>.version     当前上游版本号
```

`brands/` 单独一套：key 以 `bank_` / `pay_` 开头，不进 `LunoIcons` 与图标包，只由记账账户选择器使用；生成物为 `generated/BankLogosArcticons.kt` / `BankLogosSimple.kt`，来源、固定提交与许可见 `brands/ATTRIBUTION.md`。

## 当前版本与许可

| 包 | 上游 | 版本 | 许可 |
|---|---|---|---|
| Lucide | npm `lucide-static` | 1.84.0 | ISC |
| Tabler | npm `@tabler/icons`（icons/outline） | 3.53.0 | MIT |
| Arcticons（brands） | GitHub `Arcticons-Team/Arcticons` | commit `9eaf5af2` | CC BY-SA 4.0 |
| Simple Icons（brands） | npm `simple-icons` | 16.40.0 | CC0 1.0 |

## 命令

```bash
# 只读仓内 SVG 重新生成 Kotlin（改映射表后跑）
python3 scripts/gen-icon-pack.py

# 联网拉上游最新版并重生成（平时不用）
python3 scripts/gen-icon-pack.py --update

# CI 校验：重新生成并与仓内产物 diff，不一致退出 1
python3 scripts/gen-icon-pack.py --check
```

## 映射表规则

- key 是 `LunoIcon.id`（Material snake_case 名），value 是上游 SVG 文件名（不含 `.svg`）。
- 值可以指向语义相近的**替代**图标（Tabler 缺 `timer` → `stopwatch`、缺手电筒 → `bulb`）；
  门禁 `IconPackBoundaryTest` 禁止任何包缺映射（缺图先找替代，不允许回退 Material）。
- `LunoIcons` 新增图标后：两个映射表各补一行（同名的也要写，生成器要求全显式）→
  `python3 scripts/gen-icon-pack.py` → 提交生成的 `generated/*.kt` 与新 SVG。

## 上游更新

`--update` 重新拉 tarball 时会核对映射表里每个 SVG 都存在；上游改名 / 删图标会直接报错，
在映射表里换成新名字（或语义替代）再跑一次即可。版本号写入 `<pack>.version`，
同步更新上表与 `ui-guidelines.md` §2.5 的「图标风格」行。

## 不上 MD5/哈希锁定

个人工具，SVG 与生成物同仓可审，`--check` 保证产物与源一致；上游漂移靠版本号 + diff 评审。
