package hunoia.luno.ui.component.row

import org.junit.Assert.assertEquals
import org.junit.Test

class LunoGroupDslTest {

    private fun LunoGroupScope.rowSpecs(): List<LunoRowSpec> = nodes.filterIsInstance<LunoGroupNode.Row>().map { it.spec }

    @Test
    fun `conditional rows participate in the group count`() {
        val scope = LunoGroupScope()
        var showAdvanced = false
        scope.row(title = "always", onClick = {})
        if (showAdvanced) scope.row(title = "advanced", onClick = {})
        assertEquals(1, scope.rowSpecs().size)

        showAdvanced = true
        val next = LunoGroupScope()
        next.row(title = "always", onClick = {})
        if (showAdvanced) next.row(title = "advanced", onClick = {})
        assertEquals(2, next.rowSpecs().size)
    }

    @Test
    fun `keys are preserved for row identity`() {
        val scope = LunoGroupScope()
        scope.row(title = "a", key = "row-a", onClick = {})
        scope.switchRow(
            title = "b",
            checked = false,
            onCheckedChange = {},
            key = "row-b",
        )
        assertEquals(listOf("row-a", "row-b"), scope.rowSpecs().map { it.key })
    }

    @Test
    fun `chunking never splits a fold block`() {
        val row = { key: String -> LunoGroupNode.Row(LunoRowSpec(key = key, content = {})) }
        val nodes = listOf(
            row("a"),
            row("b"),
            LunoGroupNode.Fold(
                expanded = true,
                rows = (0 until 5).map { LunoRowSpec(key = "f$it", content = {}) },
            ),
            row("c"),
        )
        // 上限 4 行：a/b 占 2 行，折叠块 5 行放不进当前块 → 整块进下一块，c 再进第三块。
        val chunks = chunkGroupNodes(nodes, maxRows = 4)
        assertEquals(3, chunks.size)
        assertEquals(listOf("a", "b"), chunks[0].map { (it as LunoGroupNode.Row).spec.key })
        assertEquals(1, chunks[1].size)
        assertEquals(5, (chunks[1][0] as LunoGroupNode.Fold).rows.size)
        assertEquals(listOf("c"), chunks[2].map { (it as LunoGroupNode.Row).spec.key })
    }

    @Test
    fun `selectable rows carry their selected flag`() {
        val scope = LunoGroupScope()
        scope.selectableRow(selected = true, onSelectedChange = {}, title = "a")
        scope.selectableRow(selected = false, onSelectedChange = {}, title = "b")
        assertEquals(listOf<Boolean?>(true, false), scope.rowSpecs().map { it.segmentFlag })
    }

    @Test
    fun `plain rows carry no segment flag`() {
        val scope = LunoGroupScope()
        scope.row(title = "a", onClick = {})
        scope.item { }
        assertEquals(listOf<Boolean?>(null, null), scope.rowSpecs().map { it.segmentFlag })
    }

    @Test
    fun `item escape hatch can opt into selected segments`() {
        val scope = LunoGroupScope()
        scope.item(segmentFlag = true) { }
        assertEquals(listOf<Boolean?>(true), scope.rowSpecs().map { it.segmentFlag })
    }
}
