package hunoia.luno.arch

import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import java.nio.file.Path

/**
 * 图标单口门禁（ui-guidelines §1 原则 1、§2.5「图标风格」；architecture §14.1「图标单口」）。
 *
 * - 全站单色 UI 图标只经 `LunoIcons` 引用；`androidx.compose.material.icons.*` 的 import
 *   只允许出现在 `ui:design` 的 `ui/icon/` 目录（`MaterialIconPack` 与品牌 logo）。
 * - 每个语义图标在每个包里都必须有映射（缺图先找替代再补映射，不允许静默回退；
 *   `IconPacks.resolve` 的 Material 兜底只是防崩的最后一道，不该被触发）。
 */
class IconPackBoundaryTest {

    /** Material icons 的 import 只允许出现在这些目录（品牌 logo / 包实现）。 */
    private val materialIconsAllowedRoots =
        listOf(
            "ui/design/src/main/java/hunoia/luno/ui/icon/",
        )

    /** 单测工作目录是 `app/`，仓库相关路径一律经这里解析。 */
    private val repo: Path = Path.of("..")

    @Test
    fun `material icons stay inside ui icon`() {
        val problems =
            productionFiles
                .filter { file -> materialIconsAllowedRoots.none { file.repoPath().startsWith(it) } }
                .filter { file -> file.imports.any { it.name.startsWith("androidx.compose.material.icons") } }
                .map { "${it.repoPath()} import 了 androidx.compose.material.icons，改用 hunoia.luno.ui.icon.LunoIcons" }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    @Test
    fun `pages reference icons only through LunoIcons`() {
        // import 已被上一条拦截；这里兜住同文件内残留的 Icons.* 短引用（别名等漏网）。
        val pattern = Regex("""\bIcons\.(Default|Filled|Outlined|Rounded|Sharp|TwoTone)\b""")
        val problems =
            productionFiles
                .filter { file -> materialIconsAllowedRoots.none { file.repoPath().startsWith(it) } }
                .flatMap { file ->
                    file.text.lines().mapIndexedNotNull { index, line ->
                        val code = line.substringBefore("//")
                        if (pattern.containsMatchIn(code)) "${file.repoPath()}:${index + 1} 直接引用 Material Icons" else null
                    }
                }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    @Test
    fun `every icon is declared and registered`() {
        val src = Files.readString(repo.resolve("ui/design/src/main/java/hunoia/luno/ui/icon/LunoIcons.kt"))
        val declared = Regex("""LunoIcon\("([a-z0-9_]+)"""").findAll(src).map { it.groupValues[1] }.toList()
        assertTrue("LunoIcons.kt 里没有语义图标", declared.isNotEmpty())
        assertEquals("语义图标 id 有重复", declared.size, declared.toSet().size)
        // all 列表登记数与声明数一致（防止加了常量忘了登记，门禁就漏了它）。
        val allBlock = src.substringAfter("val all: List<LunoIcon> = buildList {").substringBefore("}").substringBefore(")")
        val registered = Regex("""\b([A-Z][A-Za-z0-9]*)\b""")
            .findAll(allBlock)
            .map { it.groupValues[1] }
            .filter { it !in setOf("List", "LunoIcon", "buildList") }
            .toList()
        assertEquals(
            "LunoIcons.all 未登记全部常量（声明 ${declared.size} / 登记 ${registered.size}，新增图标要同步登记）",
            declared.size,
            registered.size,
        )
    }

    @Test
    fun `generated packs exist and match map keys`() {
        val generated = repo.resolve("ui/design/src/main/java/hunoia/luno/ui/icon/generated")
        assertTrue("生成目录缺失，先跑 scripts/gen-icon-pack.py", Files.isDirectory(generated))
        val lucideKt = generated.resolve("LucidePack.kt")
        val tablerKt = generated.resolve("TablerPack.kt")
        assertTrue("LucidePack.kt 缺失", Files.isRegularFile(lucideKt))
        assertTrue("TablerPack.kt 缺失", Files.isRegularFile(tablerKt))

        for ((pack, kt) in listOf("lucide" to lucideKt, "tabler" to tablerKt)) {
            val mapFile = repo.resolve("icon-packs/map/$pack.json")
            assertTrue("映射表缺失：$pack", Files.isRegularFile(mapFile))
            val map = kotlinx.serialization.json.Json
                .parseToJsonElement(Files.readString(mapFile))
                .jsonObject
            val svgDir = repo.resolve("icon-packs/$pack")
            assertTrue("SVG 目录缺失：$pack", Files.isDirectory(svgDir))

            val code = Files.readString(kt)
            val keysInCode = Regex("""(\w+) to PathSpec\(""").findAll(code).map { it.groupValues[1] }.toSet()
            val keysInMap = map.keys.filter { it != "_comment" }.toSet()
            // 生成物按 LunoIcons 的 id 过滤，所以 map 是 code 的超集（多出的条目是已合并的旧 key，无害）。
            assertTrue(
                "生成物 $pack 缺这些映射: ${(keysInMap - keysInCode).take(8)}",
                keysInMap.containsAll(keysInCode),
            )
            for ((key, value) in map) {
                if (key == "_comment") continue
                val name = value.jsonPrimitive.content
                val svg = svgDir.resolve("$name.svg")
                assertNotNull("$pack 缺 SVG 文件：$name.svg", Files.isRegularFile(svg).takeIf { it })
            }
        }
    }

    @Test
    fun `material baseline covers every declared icon`() {
        // Material 是所有包的回退基线（IconPacks.resolve 缺图回退它，再缺就 error 崩）。
        // 注释承诺「覆盖 LunoIcons.all 全集」，这里把承诺变成门禁：四张形态 map 各自都要
        // 收录全部语义 id，漏一条就是设备上「Material 图标包缺 X」的崩溃（曾漏 center_focus_strong）。
        // 新增映射可落在 MaterialIconPackExtra.kt（体量棘轮存量文件只减不增），两处一起算。
        val declared = Regex("""LunoIcon\("([a-z0-9_]+)"""")
            .findAll(Files.readString(repo.resolve("ui/design/src/main/java/hunoia/luno/ui/icon/LunoIcons.kt")))
            .map { it.groupValues[1] }
            .toSet()
        assertTrue("LunoIcons.kt 里没有语义图标", declared.isNotEmpty())

        val entry = Regex("""\"([a-z0-9_]+)\" to Icons\.(?:AutoMirrored\.)?(Filled|Outlined|Rounded|Sharp)\.""")
        val covered = listOf("MaterialIconPack.kt", "MaterialIconPackExtra.kt")
            .flatMap { name ->
                entry
                    .findAll(Files.readString(repo.resolve("ui/design/src/main/java/hunoia/luno/ui/icon/$name")))
                    .map { it.groupValues[1].lowercase() to it.groupValues[2] }
                    .toList()
            }
        val missing = listOf("Filled", "Outlined", "Rounded", "Sharp").flatMap { style ->
            val ids = covered.filter { it.second == style }.map { it.first }.toSet()
            (declared - ids).map { id -> "$style map 缺 $id（回退基线必须覆盖全集）" }
        }
        assertTrue(
            "Material 基线未覆盖全部语义图标（IconPack.kt resolve 缺图会崩）：\n" +
                missing.joinToString("\n"),
            missing.isEmpty(),
        )
    }

    @Test
    fun `palette keys point to declared icons`() {
        val palette = Files.readString(repo.resolve("feature/actions/src/main/java/hunoia/luno/actions/icon/IconPalette.kt"))
        val lunoIcons = Files.readString(repo.resolve("ui/design/src/main/java/hunoia/luno/ui/icon/LunoIcons.kt"))
        val declared = Regex("""val (\w+) = LunoIcon\(""").findAll(lunoIcons).map { it.groupValues[1] }.toSet()
        val usedList = Regex("""PaletteIcon\(LunoIcons\.(\w+)""").findAll(palette).map { it.groupValues[1] }.toList()
        val used = usedList.toSet()
        val unknown = used - declared
        assertTrue("IconPalette 引用了不存在的 LunoIcons 常量: $unknown", unknown.isEmpty())
        // key 重复会让选择器出现重复项，且 byKey 只命中其一（图标与预期不符）。
        val duplicated = usedList.groupingBy { it }.eachCount().filterValues { it > 1 }.keys
        assertTrue("IconPalette 有重复 key: $duplicated", duplicated.isEmpty())
    }
}
