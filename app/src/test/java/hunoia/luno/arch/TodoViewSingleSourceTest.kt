package hunoia.luno.arch

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 待办双视图同源（结构断言，不判断意图）：
 *
 * 列表与矩阵读同一份未完成卡投影（普通单条 + 组卡），分组 / 象限投影只能来自纯函数
 * （`TodoGrouping` 的 `groupPendingUnits` / `quadrantTodoUnits`）。
 * 矩阵页一旦自己写排序或分组，就会出现「列表和矩阵顺序不一致」——这正是要防的。
 */
class TodoViewSingleSourceTest {

    private val matrix = "feature/records/src/main/java/hunoia/luno/records/todo/TodoMatrix.kt"
    private val list = "feature/records/src/main/java/hunoia/luno/records/todo/TodoListContent.kt"

    @Test
    fun `象限投影只在列表页算一次`() {
        val listCode = codeOf(list)
        assertTrue(
            "$list 没有引用 quadrantTodoUnits：象限投影必须走 TodoGrouping 的纯函数",
            listCode.contains("quadrantTodoUnits"),
        )
        val matrixCode = codeOf(matrix)
        assertTrue(
            "$matrix 不应自己再算象限投影：应复用列表页算好的分组",
            !matrixCode.contains("quadrantTodoUnits") && !matrixCode.contains("quadrantTodos"),
        )
    }

    @Test
    fun `矩阵不自己排序或分组`() {
        val code = codeOf(matrix)
        val offenders = listOf("sortedBy", "sortedWith", "groupBy").filter { code.contains(it) }
        assertTrue("$matrix 自带了排序 / 分组 $offenders：应复用 domain 投影", offenders.isEmpty())
    }

    @Test
    fun `列表用 domain 的紧迫度分组`() {
        val code = codeOf(list)
        assertTrue(
            "$list 没有引用 groupPendingUnits：列表分组必须走 domain 纯函数（含组卡投影）",
            code.contains("groupPendingUnits"),
        )
    }

    private fun codeOf(path: String): String = productionFiles
        .firstOrNull { it.repoPath() == path }
        ?.codeText()
        ?: throw AssertionError("找不到 $path，门禁失效")
}
