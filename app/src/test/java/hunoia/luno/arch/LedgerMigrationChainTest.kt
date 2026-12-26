package hunoia.luno.arch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Room 迁移只保留最近一跳（architecture §11.5）。
 *
 * 默认用户是全新安装 / 每次更新，故不维护 v4→v9 全链：迁移集合必须恰好是
 * `{当前版本-1 → 当前版本}`。抬版本时同步删掉旧的一跳，否则本门禁失败——
 * 停在更早版本的库会因缺少迁移路径直接崩，这是有意取舍，不能靠悄悄堆链掩盖。
 */
class LedgerMigrationChainTest {

    private val path = "core/data/src/main/java/hunoia/luno/core/data/ledger/LedgerDatabase.kt"

    @Test
    fun `迁移集合恰好是最近一跳`() {
        val code = codeOf(path)
        val version =
            Regex("""version\s*=\s*(\d+)""").find(code)?.groupValues?.get(1)?.toInt()
                ?: error("LedgerDatabase.kt 里找不到 version = N")
        val hops =
            Regex("""Migration\((\d+),\s*(\d+)\)""").findAll(code)
                .map { it.groupValues[1].toInt() to it.groupValues[2].toInt() }
                .toList()
        assertTrue("迁移集合必须恰好一跳，实际 $hops", hops.size == 1)
        assertEquals("迁移必须是从上一版到当前版 $version", listOf(version - 1 to version), hops)
    }

    private fun codeOf(path: String): String = productionFiles
        .firstOrNull { it.repoPath() == path }
        ?.codeText()
        ?: error("找不到生产源码 $path")
}
