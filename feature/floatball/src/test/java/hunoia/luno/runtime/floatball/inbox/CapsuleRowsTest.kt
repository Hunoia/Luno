package hunoia.luno.runtime.floatball.inbox

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [CapsuleRows] 投影：扁平队列 → 展示行。
 *
 * 只断言结构（行的种类 / 顺序 / id / 条目归属），不碰 reducer 队列——分组是纯投影，
 * 收编 / 展开都不改队列本身。
 */
class CapsuleRowsTest {

    private fun notification(key: String, pkg: String = "app.a") = NotificationItem(
        notificationKey = key,
        packageName = pkg,
        title = "title-$key",
        text = "body-$key",
        receivedAtElapsedMs = 0L,
    )

    private fun result(text: String) = ResultItem(
        sourceKey = "hash-$text",
        title = "链接",
        text = "https://example.com/$text",
        receivedAtElapsedMs = 0L,
        urls = listOf("https://example.com/$text"),
    )

    @Test
    fun `grouping off keeps every item flat`() {
        val items = listOf(
            notification("a"),
            notification("b"),
            notification("c"),
        )

        val rows = CapsuleRows.project(items, groupByApp = false, expandedGroups = emptySet())

        assertEquals(items.size, rows.size)
        assertTrue(rows.all { it is CapsuleRow.Single })
        assertEquals(items.map { it.id }, rows.map { it.id })
    }

    @Test
    fun `same package notifications fold into one group header`() {
        val items = listOf(
            notification("a", "app.x"),
            notification("b", "app.x"),
            notification("c", "app.y"),
        )

        val rows = CapsuleRows.project(items, groupByApp = true, expandedGroups = emptySet())

        assertEquals(2, rows.size)
        val group = rows[0] as CapsuleRow.Group
        assertEquals("app.x", group.packageName)
        assertEquals(2, group.count)
        assertEquals("group:app.x", group.id)
        assertNull(group.item)
        assertTrue("同包单条不折叠", rows[1] is CapsuleRow.Single)
    }

    @Test
    fun `expanded group emits header then its members in place`() {
        val items = listOf(
            notification("a", "app.x"),
            result("r1"),
            notification("b", "app.x"),
        )

        val rows = CapsuleRows.project(items, groupByApp = true, expandedGroups = setOf("app.x"))

        // 组头占首次出现的位置，成员紧跟其后（展开时按组聚拢，不回到各自原位）。
        assertEquals(4, rows.size)
        assertEquals("group:app.x", rows[0].id)
        assertEquals("notif:a", rows[1].id)
        assertEquals("notif:b", rows[2].id)
        assertEquals(items[1].id, rows[3].id)
        assertTrue((rows[0] as CapsuleRow.Group).expanded)
    }

    @Test
    fun `single notification package stays a plain row`() {
        val rows = CapsuleRows.project(
            listOf(notification("a", "app.only")),
            groupByApp = true,
            expandedGroups = emptySet(),
        )

        assertEquals(1, rows.size)
        assertTrue(rows[0] is CapsuleRow.Single)
        assertEquals("notif:a", rows[0].id)
    }

    @Test
    fun `results are never grouped`() {
        val items = listOf(result("r1"), result("r2"), notification("a", "app.x"), notification("b", "app.x"))

        val rows = CapsuleRows.project(items, groupByApp = true, expandedGroups = emptySet())

        assertEquals(3, rows.size)
        assertTrue(rows[0] is CapsuleRow.Single)
        assertTrue(rows[1] is CapsuleRow.Single)
        // 只有通知按包折叠。
        assertTrue(rows[2] is CapsuleRow.Group)
    }

    @Test
    fun `group keeps first appearance order`() {
        val items = listOf(
            notification("a", "app.b"),
            notification("b", "app.a"),
            notification("c", "app.b"),
        )

        val rows = CapsuleRows.project(items, groupByApp = true, expandedGroups = emptySet())

        // app.b 有两条 → 组头占首次出现位置；app.a 只有一条 → 保持普通行。
        assertEquals(listOf("group:app.b", "notif:b"), rows.map { it.id })
    }
}
