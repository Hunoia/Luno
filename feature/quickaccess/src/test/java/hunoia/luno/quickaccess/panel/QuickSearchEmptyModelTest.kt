package hunoia.luno.quickaccess.panel

import hunoia.luno.config.model.ClipKind
import hunoia.luno.config.model.ClipboardEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 空态数据组织：当前剪贴与历史投影合成一份、按 trim 去重；样式只决定条数上限。
 */
class QuickSearchEmptyModelTest {
    private fun text(
        value: String,
        pinned: Boolean = false,
        id: String = value,
    ) = ClipboardEntry(id = id, kind = ClipKind.TEXT, text = value, pinned = pinned)

    @Test
    fun `live clipboard leads and dedupes against history by trimmed text`() {
        val items =
            buildEmptyClipItems(
                liveText = "  hello  ",
                recent = listOf(text("hello", pinned = true, id = "old"), text("other", id = "other")),
                pinnedKeys = setOf("hello"),
            )

        // 实时项在前、拿到历史里的固定标记；同 trim 的历史条目不再重复出现。
        assertEquals(listOf("  hello  ", "other"), items.map { it.text })
        assertTrue(items.first().pinned)
        assertEquals(listOf("c#hello", "c#other"), items.map { it.key })
    }

    @Test
    fun `blank entries are ignored`() {
        val items = buildEmptyClipItems("   ", listOf(text("a"), text("  ", id = "blank")), emptySet())
        assertEquals(listOf("a"), items.map { it.text })
    }

    @Test
    fun `sections apply per-style caps and keep grant cards separate`() {
        val grants = listOf(GrantSpec("contacts", "联系人", hunoia.luno.ui.icon.LunoIcons.Person, "授权", {}))
        val clips =
            (1..5).map { EmptyEntry.Clip(text = "c$it", pinned = false, key = "c#c$it") }

        val flat =
            buildEmptySections(
                clipItems = clips,
                clipLocked = false,
                history = (1..5).map { "h$it" },
                used = emptyList(),
                grants = grants,
                clipTitle = "剪贴板",
                historyTitle = "历史",
                appsTitle = "最近应用",
                clipLimit = 1,
                historyLimit = 3,
                appLimit = 5,
            )
        assertEquals(listOf("clips", "history", "grant-contacts"), flat.map { it.key })
        assertEquals(listOf("c#c1"), flat.first().entries.map { it.key })
        assertEquals(listOf("h#h1", "h#h2", "h#h3"), flat[1].entries.map { it.key })

        val cards =
            buildEmptySections(
                clipItems = clips,
                clipLocked = false,
                history = (1..5).map { "h$it" },
                used = emptyList(),
                grants = grants,
                clipTitle = "剪贴板",
                historyTitle = "历史",
                appsTitle = "最近应用",
                clipLimit = 8,
                historyLimit = 8,
                appLimit = 8,
            )
        assertEquals(5, cards.first().entries.size)
        assertEquals(5, cards[1].entries.size)
    }

    @Test
    fun `locked clipboard renders a single placeholder entry`() {
        val sections =
            buildEmptySections(
                clipItems = emptyList(),
                clipLocked = true,
                history = emptyList(),
                used = emptyList(),
                grants = emptyList(),
                clipTitle = "剪贴板",
                historyTitle = "历史",
                appsTitle = "最近应用",
                clipLimit = 8,
                historyLimit = 8,
                appLimit = 8,
            )
        assertEquals(listOf(EmptyEntry.Locked), sections.single().entries)
    }
}
