package hunoia.luno.arch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 记录域存储边界门禁（architecture §11.4）。
 *
 * 当前只有记账是 Room；趋势 / 习惯 / 待办仍是 DataStore。若第二个记录域要迁 Room，
 * 必须先把共享数据库 / 事务边界抽出来，而不是复制一套单写者实现。本门禁用
 * 「Room `@Database` 唯一」把这条前置条件变成结构约束：新增第二个数据库会直接失败。
 */
class RecordsStorageBoundaryTest {
    private val roomDatabaseSites =
        setOf(
            "core/data/src/main/java/hunoia/luno/core/data/ledger/LedgerDatabase.kt",
        )

    @Test
    fun `Room 数据库保持唯一`() {
        assertTrue("生产源码为空，Konsist scope 解析失败", productionFiles.isNotEmpty())

        val sites =
            productionFiles
                .filter { "@Database" in it.codeText() }
                .map { it.repoPath() }
                .toSet()

        assertEquals(
            "新增第二个 Room 数据库前，先把共享数据库 / 事务边界抽出来（architecture §11.4）：$sites",
            roomDatabaseSites,
            sites,
        )
    }

    @Test
    fun `白名单里的数据库仍然存在`() {
        val missing =
            roomDatabaseSites.filterNot { site ->
                productionFiles.any { it.repoPath() == site && "@Database" in it.codeText() }
            }
        assertTrue("Room 数据库白名单文件不存在或已移除，请同步本门禁：${missing.joinToString()}", missing.isEmpty())
    }
}
