package hunoia.luno.arch

import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import java.nio.file.Path

/**
 * 品牌图标单口门禁（ui-guidelines §2.5「图标风格」；architecture §14.1「品牌图标单口」）。
 *
 * - 品牌 logo 不进 `LunoIcons` / 图标包：key 不得与语义图标冲突，且只能带 `bank_` / `pay_` 前缀；
 * - 每个品牌都必须有 SVG + 生成物条目（生成物与映射表一致由 `gen-icon-pack.py --check` 兜住）；
 * - `BankLogos` 只允许出现在 `ui/design` 的 icon 目录与记账 UI，避免品牌 key 漏进动作库 / 通知。
 */
class BankLogoBoundaryTest {

    private val repo: Path = Path.of("..")

    private val brandsPath = repo.resolve("icon-packs/brands/brands.json")

    private fun brandSources(): Map<String, Map<String, String>> {
        val data = kotlinx.serialization.json.Json
            .parseToJsonElement(Files.readString(brandsPath))
            .jsonObject
        return data
            .filterKeys { it != "_comment" }
            .mapValues { (_, source) ->
                source.jsonObject.mapValues { (_, spec) ->
                    spec.jsonObject.getValue("file").jsonPrimitive.content
                }
            }
    }

    @Test
    fun `brand keys do not collide with LunoIcons`() {
        val declared = Regex("""LunoIcon\("([a-z0-9_]+)""")
            .findAll(Files.readString(repo.resolve("ui/design/src/main/java/hunoia/luno/ui/icon/LunoIcons.kt")))
            .map { it.groupValues[1] }
            .toSet()
        val brands = brandSources().values.flatMap { it.keys }
        assertTrue("品牌 key 与 LunoIcons 冲突: ${brands.intersect(declared)}", brands.intersect(declared).isEmpty())
    }

    @Test
    fun `brand keys are unique and prefixed`() {
        val brands = brandSources().values.flatMap { it.keys }
        assertEquals("品牌 key 有重复", brands.size, brands.toSet().size)
        val invalid = brands.filter { !it.startsWith("bank_") && !it.startsWith("pay_") }
        assertTrue("品牌 key 必须以 bank_ / pay_ 开头: $invalid", invalid.isEmpty())
    }

    @Test
    fun `brand color rules`() {
        val data = kotlinx.serialization.json.Json
            .parseToJsonElement(Files.readString(brandsPath))
            .jsonObject
        for ((source, specs) in data) {
            if (source == "_comment") continue
            for ((key, spec) in specs.jsonObject) {
                val hex = spec.jsonObject["hex"]?.jsonPrimitive?.content
                when (source) {
                    // Simple Icons 是单色图标库：必须有官方单色 hex。
                    "simpleicons" -> assertTrue(
                        "$key 缺官方品牌色 hex",
                        hex != null && hex.matches(Regex("[0-9A-Fa-f]{6}")),
                    )

                    // official 多色：颜色写在 SVG fill，json 不允许再给 hex。
                    "official" -> assertTrue("$key（official）颜色必须写在 SVG fill，不允许 hex", hex == null)

                    // Arcticons 线稿：hex 可选（近似品牌色），有就必须合法。
                    else -> assertTrue(
                        "$key（$source）的 hex 不合法",
                        hex == null || hex.matches(Regex("[0-9A-Fa-f]{6}")),
                    )
                }
            }
        }
    }

    @Test
    fun `every brand has svg and generated entry`() {
        val brandsDir = repo.resolve("icon-packs/brands")
        val generated = repo.resolve("ui/design/src/main/java/hunoia/luno/ui/icon/generated")
        val sources = mapOf(
            "arcticons" to "BankLogosArcticons.kt",
            "simpleicons" to "BankLogosSimple.kt",
            "official" to "BankLogosOfficial.kt",
        )
        for ((source, specs) in brandSources()) {
            val generatedFile = generated.resolve(sources.getValue(source))
            val code = Files.readString(generatedFile)
            for ((key, file) in specs) {
                assertTrue("$source 缺 SVG: $file", Files.isRegularFile(brandsDir.resolve(file)))
                assertTrue("生成物 $generatedFile 缺 $key", code.contains("\"$key\""))
            }
        }
    }

    @Test
    fun `BankLogos stays in icon and ledger`() {
        val allowed = listOf(
            "ui/design/src/main/java/hunoia/luno/ui/icon/",
            "feature/records/src/main/java/hunoia/luno/records/ledger/",
        )
        val pattern = Regex("""\bBankLogos\b""")
        val problems = productionFiles
            .filter { file -> allowed.none { file.repoPath().startsWith(it) } }
            .flatMap { file ->
                file.text.lines().mapIndexedNotNull { index, line ->
                    val code = line.substringBefore("//")
                    if (pattern.containsMatchIn(code)) "${file.repoPath()}:${index + 1} 引用了 BankLogos" else null
                }
            }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }
}
