package hunoia.luno.runtime.floatball

import hunoia.luno.runtime.floatball.inbox.NotificationItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** [pruneExpandedGroups]：组消失（该应用只剩一条）后不再自动展开。 */
class CapsuleGroupsTest {

    private fun notification(pkg: String, key: String) = NotificationItem(
        notificationKey = key,
        packageName = pkg,
        title = "t",
        text = "b",
        receivedAtElapsedMs = 0L,
    )

    @Test
    fun `empty stays empty`() {
        assertTrue(pruneExpandedGroups(emptySet(), emptyList()).isEmpty())
    }

    @Test
    fun `keeps packages that still have more than one notification`() {
        val items = listOf(
            notification("a", "1"),
            notification("a", "2"),
            notification("b", "3"),
        )

        assertEquals(setOf("a"), pruneExpandedGroups(setOf("a", "b"), items))
    }

    @Test
    fun `drops a package that fell back to a single notification`() {
        val items = listOf(
            notification("a", "1"),
            notification("a", "2"),
        )

        assertEquals(setOf("a"), pruneExpandedGroups(setOf("a", "b"), items))
    }
}
