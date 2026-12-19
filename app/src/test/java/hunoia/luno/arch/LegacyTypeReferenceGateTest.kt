package hunoia.luno.arch

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 旧记录类型引用门禁（统一记录项清理完成后的终态）。
 *
 * 迁移模块与旧 `HabitConfig` / `TrendConfig` / `Habit` / `TrendMetric` / `TrendEntry` /
 * `TrendField` / `HabitCenter` / `TrendCenter` 门面均已删除；生产源码（`feature/`、`app/`、
 * `core/`）里不得再出现这些旧类型引用。命中即失败。
 */
class LegacyTypeReferenceGateTest {

    /** 旧类型 / 旧门面 / 旧迁移所在类名。 */
    private val legacyTokens = listOf(
        "HabitConfig",
        "TrendConfig",
        "HabitCenter",
        "TrendCenter",
        "HabitExtras",
        "TrendExtras",
        "HabitWidgetParams",
        "TrendWidgetParams",
        "TrendMetric",
        "TrendEntry",
        "TrendField",
        "TrendFieldKind",
        "TrendGoalDirection",
        "TrendFieldStats",
        "TrendSample",
        "toEntryView",
        "toEntryConfigView",
        "RecordEntryMigration",
        "RecordEntryMigrationJob",
    )

    @Test
    fun `legacy record types have zero references in production sources`() {
        val offenders = mutableListOf<String>()
        productionFiles.forEach { file ->
            val path = file.repoPath()
            if (!path.startsWith("feature/") && !path.startsWith("app/src/main/") && !path.startsWith("core/")) return@forEach
            val code = file.codeText()
            legacyTokens.forEach { token ->
                if (Regex("""\b$token\b""").containsMatchIn(code)) {
                    offenders += "$path 仍引用旧记录类型 $token（统一记录项清理后必须零引用）"
                }
            }
        }
        assertTrue(
            "旧记录类型仍有引用：\n" + offenders.joinToString("\n"),
            offenders.isEmpty(),
        )
    }
}
