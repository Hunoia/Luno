package hunoia.luno.arch

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 记录项写入口单口（结构断言，不判断意图）：
 *
 * 「记一笔」只有一个写入口 [hunoia.luno.records.domain.EntryCenter.record]，写入什么值由
 * 记录项自己决定（打卡 +1 / 步进 +一步 / 直接录入的计数项不自动写）。
 * 页面、通知、面板部件、桌面部件都调它——各写各的会打出「计数项被记成 1.0」这类偏差。
 *
 * 允许直接 `addEvent` 的只有「写入测量值 / 文本事件」那几处（录入弹层、随记快速输入），
 * 它们记的不是「记一笔」，白名单在下表。
 */
class EntryWriteSinglePortTest {

    /** 允许直接写事件的位置：写入测量值 / 文本，不是「记一笔」。 */
    private val directWriteAllowlist = listOf(
        "feature/records/src/main/java/hunoia/luno/records/RecordCenterScreen.kt",
        "feature/records/src/main/java/hunoia/luno/records/record/EntryListContent.kt",
        "feature/records/src/main/java/hunoia/luno/records/record/EntryListScreen.kt",
        "feature/records/src/main/java/hunoia/luno/records/record/EntryQuantityDetail.kt",
        "feature/records/src/main/java/hunoia/luno/records/record/EntryNoteDetail.kt",
    )

    /** 「记一笔」的入口：必须走 record()。 */
    private val recordCallSites = listOf(
        "feature/records/src/main/java/hunoia/luno/records/RecordCenterScreen.kt",
        "feature/records/src/main/java/hunoia/luno/records/record/EntryListContent.kt",
        "feature/records/src/main/java/hunoia/luno/records/record/EntryDetailScreen.kt",
        "feature/records/src/main/java/hunoia/luno/records/reminder/habit/HabitReminderReceiver.kt",
        "feature/gridpanel/src/main/java/hunoia/luno/gridpanel/internal/InternalEntryWidget.kt",
        "feature/gridpanel/src/main/java/hunoia/luno/gridpanel/internal/InternalEntryHeatmapWidget.kt",
        "feature/widget/src/main/java/hunoia/luno/widget/WidgetConfirmDialogActivity.kt",
    )

    @Test
    fun `记一笔的入口都走 EntryCenter record`() {
        recordCallSites.forEach { path ->
            val code = codeOf(path)
            assertTrue(
                "$path 没有调用 EntryCenter.record：记一笔必须走域门面的单口",
                code.contains("EntryCenter.record("),
            )
        }
    }

    /**
     * 只做「记一笔」的文件不得自己拼事件。
     *
     * 混着写测量值 / 文本的文件（录入弹层、随记快速输入）不在此列——它们写的不是「记一笔」。
     */
    @Test
    fun `只做记一笔的入口不自己拼事件`() {
        val pureRecordCallSites = recordCallSites - directWriteAllowlist.toSet()
        pureRecordCallSites.forEach { path ->
            val code = codeOf(path)
            assertTrue(
                "$path 自己拼了 EntryEvent：记一笔的值由 record() 决定",
                !code.contains("EntryEvent.of("),
            )
        }
    }

    @Test
    fun `通知的自动写入动作按记录方式判定`() {
        val code = codeOf("feature/records/src/main/java/hunoia/luno/records/reminder/entry/EntryReminderNotifier.kt")
        assertTrue(
            "通知没有按 recordAction 判定能否自动写：计数项点 +1 会写进假测量值",
            code.contains("recordAction"),
        )
    }

    private fun codeOf(path: String): String = productionFiles
        .firstOrNull { it.repoPath() == path }
        ?.codeText()
        ?: throw AssertionError("找不到 $path，门禁失效")
}
