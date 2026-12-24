package hunoia.luno.arch

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 打卡的「每日 N 次」结构门禁。
 *
 * 判据本身在 `:core:config` 的 `EntryCountTimesTest`（达标 / 部分进度 / 整数展示）；
 * 本门禁只守「这条能力在结构上可达」，防止又被收编成只能记一次：
 * - 编辑页的打卡分支能选到「每日 N 次」（`EntryTarget.TARGET`）；
 * - 补卡走 `record(day = …)`（+1，次数型按天钳到目标），不再一次写满；
 * - 「记一笔」对次数型打卡按天钳到目标（达标后再点不累加）。
 */
class EntryCountTimesGateTest {

    private val editScreen = "feature/records/src/main/java/hunoia/luno/records/record/EntryEditScreen.kt"
    private val detailScreen = "feature/records/src/main/java/hunoia/luno/records/record/EntryDetailScreen.kt"
    private val entryCenter = "feature/records/src/main/java/hunoia/luno/records/domain/EntryCenter.kt"

    @Test
    fun `打卡分支能配置每日次数`() {
        val code = codeOf(editScreen)
        val checkBranch = code
            .substringAfter("if (shownForm == EntryForm.CHECK) {")
            .substringBefore("if (shownForm == EntryForm.COUNT) {")
        assertTrue(
            "$editScreen 的打卡分支没有「每日 N 次」目标（EntryTarget.TARGET）：打卡只能记一次",
            checkBranch.contains("EntryTarget.TARGET.name"),
        )
    }

    @Test
    fun `补卡只记一笔且按天钳到目标`() {
        val code = codeOf(detailScreen)
        assertTrue(
            "$detailScreen 的补卡没有走 EntryCenter.setDayState(CHECKED)：补卡 / 跳过 / 清除应收敛到同一写入口",
            code.contains("EntryCenter.setDayState(") && code.contains("EntryDayStateTarget.CHECKED"),
        )
        val centerCode = codeOf(entryCenter)
        val setDayStateBody = centerCode.substringAfter("suspend fun setDayState(").substringBefore("private suspend fun addSkipEvent")
        assertTrue(
            "$entryCenter 的 setDayState(CHECKED) 没有走 record(day = …)：补卡应与记一笔同口径（+1）",
            setDayStateBody.contains("record(entryId, day = day, note = note)"),
        )
        assertTrue(
            "$entryCenter 还留着 markDone：补卡不应一次写满目标次数",
            !centerCode.contains("suspend fun markDone("),
        )
    }

    @Test
    fun `记一笔对次数型打卡钳到目标`() {
        val code = codeOf(entryCenter)
        val recordBody = code
            .substringAfter("suspend fun record(")
            .substringBefore("suspend fun undoLast(")
        // 只断言「按天读取当前次数」这件事，不锁死具体 helper 名字：
        // 旧实现走 config.dayCountOf，优化后走 eventsOnDayOnce + dayLedgerOf().countOf，
        // 两种都是同一口径，不应因为合法重构被迫保留旧符号。
        val readsDayCount =
            recordBody.contains("dayCountOf") ||
                (recordBody.contains("eventsOnDayOnce") && recordBody.contains("dayLedgerOf") && recordBody.contains("countOf("))
        assertTrue(
            "$entryCenter 的 record() 没有按天钳到目标：次数型打卡达标后还会继续累加",
            readsDayCount,
        )
    }

    private fun codeOf(path: String): String = productionFiles
        .firstOrNull { it.repoPath() == path }
        ?.codeText()
        ?: throw AssertionError("找不到 $path，门禁失效")
}
