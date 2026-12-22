package hunoia.luno.arch

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 记录中心版式（结构断言，不判断意图）：
 *
 * - 分区顺序固定：今日摘要 → 记账 + 笔记 → 记录项 → 待办 → 计数；
 * - 方卡网格只放打卡；随记走整行卡（显示最近几条正文），计数项一律走整行曲线卡；
 * - 中心页可见性策略只经 domain 纯函数 `centerVisible`（只有打卡是完成即隐藏）。
 *
 * 语义本身的判据在 `EntrySemanticsTest`（`:core:config`），分组在 `EntryGroupsTest`；
 * 本门禁只守「一页里分区与卡片的结构」。
 */
class RecordCenterLayoutGateTest {

    /**
     * 按声明 / 内容定位文件，而不是锁死路径：正常拆分 / 移动文件不应触发门禁失败，
     * 真正要守的是「这些结构存在且接在一起」。
     */
    private fun recordsFile(description: String, predicate: (String) -> Boolean): Pair<String, String> {
        val file = productionFiles.firstOrNull { it.repoPath().startsWith("feature/records/") && predicate(it.codeText()) }
            ?: throw AssertionError("找不到 $description，门禁失效")
        return file.repoPath() to file.codeText()
    }

    private fun centerFile(): Pair<String, String> = recordsFile("记录中心页（含 record_summary 分区）") {
        "\"record_summary\"" in it && "EntryCheckTile(" in it
    }

    private fun cardsFile(): Pair<String, String> = recordsFile("打卡 / 随记卡（EntryCheckTile + EntryNoteCard）") {
        Regex("""\bfun\s+EntryCheckTile\s*\(""").containsMatchIn(it) && Regex("""\bfun\s+EntryNoteCard\s*\(""").containsMatchIn(it)
    }

    private fun countCardFile(): Pair<String, String> = recordsFile("计数曲线卡（EntryNumberCard）") {
        Regex("""\bfun\s+EntryNumberCard\s*\(""").containsMatchIn(it)
    }

    @Test
    fun `记录中心分区顺序固定`() {
        val (center, code) = centerFile()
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
    fun `随记走整行卡且方卡网格只放打卡`() {
        val (cards, cardsCode) = cardsFile()
        // 打卡仍走方卡；随记走整行卡（要能平铺最近几条正文，方卡两列放不下）。
        listOf("EntryCheckTile", "EntryNoteCard").forEach { name ->
            assertTrue("$cards 缺少 $name：每种记录方式要有自己的卡", cardsCode.contains(name))
        }
        // 方卡不再承载计数项：计数走整行曲线卡。
        assertTrue(
            "$cards 不应再给方卡分派计数项：计数项一律走整行曲线卡",
            !cardsCode.contains("EntryForm.COUNT"),
        )
        // 中心页只把打卡放进方卡网格，随记走整行 EntryNoteCard。
        val (center, centerCode) = centerFile()
        assertTrue("$center 没有把随记渲染成整行卡 EntryNoteCard", centerCode.contains("EntryNoteCard("))
        assertTrue("$center 没有用打卡方卡 EntryCheckTile 渲染方卡网格", centerCode.contains("EntryCheckTile("))
        val (countCard, countCode) = countCardFile()
        assertTrue("$countCard 缺少计数曲线卡 EntryNumberCard", countCode.contains("EntryNumberCard"))
        // 步进录入的计数卡带步进胶囊（步长要看得见）：胶囊由中心页作为 trailing 槽传进曲线卡。
        assertTrue(
            "$center 没有给计数曲线卡传步进胶囊：步进录入要在中心页能直接 +N",
            centerCode.contains("EntryStepCapsule"),
        )
    }

    @Test
    fun `中心页可见性策略走 domain 纯函数`() {
        val (center, code) = centerFile()
        assertTrue(
            "$center 没有引用 centerVisible：中心页可见性必须走 domain 策略（只有打卡完成即隐藏）",
            code.contains("centerVisible("),
        )
    }

    @Test
    fun `打卡卡用大号打卡圆且完成动效期间保留卡片`() {
        val (cards, cardsCode) = cardsFile()
        // 打卡圆是主视觉：独立的大号 EntryCheckDial，不是 30dp 的小按钮。
        assertTrue("$cards 缺少大号打卡圆 EntryCheckDial", cardsCode.contains("EntryCheckDial"))
        // 完成动效用粒子爆发，且只在打卡卡里触发。
        assertTrue("$cards 缺少完成粒子动效 CompletionBurst", cardsCode.contains("CompletionBurst("))
        val (center, centerCode) = centerFile()
        // 「播完再收起」：中心页必须靠 celebrating 集合在动效期间保留已完成的卡片，
        // 否则打卡圆一达标就被 centerVisible 隐藏，粒子动画看不到。
        assertTrue(
            "$center 没有 celebrating 保留逻辑：打卡完成动效需要先把卡片留在页面上，播完再收起",
            centerCode.contains("celebratingEntryIds"),
        )
        assertTrue(
            "$center 没有把 celebrate 传给打卡卡：完成动效拿不到触发信号",
            centerCode.contains("celebrate ="),
        )
    }
}
