package hunoia.luno.arch

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 记录域边界门禁（architecture §8.2）。
 *
 * `:feature:records` 承载待办 / 习惯 / 趋势 / 记账的唯一实现，面板模块（`:feature:gridpanel`）
 * 反过来依赖它来渲染面板内嵌小部件。records 一旦 import `hunoia.luno.gridpanel.*`，
 * 两个模块就形成双向依赖，拆分带来的边界就失效了。
 */
class RecordsBoundaryTest {
    private val recordsRoot = "feature/records/src/main/"

    @Test
    fun `records never depends on gridpanel`() {
        val recordsFiles = productionFiles.filter { it.repoPath().startsWith(recordsRoot) }
        assertTrue("records 生产源码为空，Konsist scope 解析失败", recordsFiles.isNotEmpty())

        val offenders =
            recordsFiles
                .filter { "hunoia.luno.gridpanel" in it.codeText() }
                .map { it.repoPath() }

        assertTrue(
            "records 反向依赖面板模块（应改为把共用件下沉或搬进 records）：\n" +
                offenders.joinToString("\n"),
            offenders.isEmpty(),
        )
    }
}
