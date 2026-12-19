package hunoia.luno.arch

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 记录中心版式（结构断言，不判断意图）：
 *
 * - 分区顺序固定：今日摘要 → 记账 + 笔记 → 记录项 → 待办 → 计数；
 * - 方卡网格只放打卡与随记，计数项一律走整行曲线卡（两种录入方式都在那一段）；
 * - 中心页可见性策略只经 domain 纯函数 `centerVisible`（只有打卡是完成即隐藏）。
 *
 * 语义本身的判据在 `EntrySemanticsTest`（`:core:config`），分组在 `EntryGroupsTest`；
 * 本门禁只守「一页里分区与卡片的结构」。
 */
class RecordCenterLayoutGateTest {

    private val center = "feature/records/src/main/java/hunoia/luno/records/RecordCenterScreen.kt"
    private val cards = "feature/records/src/main/java/hunoia/luno/records/record/EntryCards.kt"
    private val countCard = "feature/records/src/main/java/hunoia/luno/records/RecordTrendCard.kt"

    @Test
    fun `记录中心分区顺序固定`() {
        val code = codeOf(center)
        val order = listOf(
            "record_summary",
            "record_ledger_notes",
            "record_entries_header",
            "record_todos_header",
            "record_counts_header",
        )
        var previousIndex = -1
        var previousKey = ""
        order.forEach { key ->
            val index = code.indexOf("\"$key\"")
            assertTrue("$center 少了分区 $key", index >= 0)
            assertTrue(
                "$center 的分区顺序变了：$key 出现在 $previousKey 之前",
                index > previousIndex,
            )
            previousIndex = index
            previousKey = key
        }
    }

    @Test
    fun `方卡网格只放打卡与随记`() {
        val cardsCode = codeOf(cards)
        listOf("EntryCheckTile", "EntryNoteTile", "EntryCenterTile").forEach { name ->
            assertTrue("$cards 缺少 $name：每种记录方式要有自己的卡", cardsCode.contains(name))
        }
        // 方卡不再承载计数项：计数走整行曲线卡。
        assertTrue(
            "$cards 不应再给方卡分派计数项：计数项一律走整行曲线卡",
            !cardsCode.contains("EntryForm.COUNT"),
        )
        val countCode = codeOf(countCard)
        assertTrue("$countCard 缺少计数曲线卡 EntryNumberCard", countCode.contains("EntryNumberCard"))
        // 步进录入的计数卡带步进胶囊（步长要看得见）：胶囊由中心页作为 trailing 槽传进曲线卡。
        assertTrue(
            "$center 没有给计数曲线卡传步进胶囊：步进录入要在中心页能直接 +N",
            codeOf(center).contains("EntryStepCapsule"),
        )
    }

    @Test
    fun `中心页可见性策略走 domain 纯函数`() {
        val code = codeOf(center)
        assertTrue(
            "$center 没有引用 centerVisible：中心页可见性必须走 domain 策略（只有打卡完成即隐藏）",
            code.contains("centerVisible("),
        )
    }

    private fun codeOf(path: String): String = productionFiles
        .firstOrNull { it.repoPath() == path }
        ?.codeText()
        ?: throw AssertionError("找不到 $path，门禁失效")
}
