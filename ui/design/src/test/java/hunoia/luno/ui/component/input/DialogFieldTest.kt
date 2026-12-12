package hunoia.luno.ui.component.input

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

/**
 * 弹窗输入框（ui-guidelines §4.1）的 String 重载回写规则。
 *
 * 回归点：每次重组都用 `TextFieldValue(value)` 重建会把光标重置到开头，输入会倒序。
 */
class DialogFieldTest {
    @Test
    fun `same text keeps the exact field value`() {
        val current = TextFieldValue("12", TextRange(1))

        val next = syncTextFieldValue(current, "12")

        assertSame(current, next)
        assertEquals(TextRange(1), next.selection)
    }

    @Test
    fun `same length external rewrite keeps the caret`() {
        val current = TextFieldValue("ab", TextRange(1))

        val next = syncTextFieldValue(current, "AB")

        assertEquals("AB", next.text)
        assertEquals(TextRange(1), next.selection)
    }

    @Test
    fun `sequential typing stays in order`() {
        var state = TextFieldValue("", TextRange(0))
        "123".forEach { char ->
            val caret = state.selection.start
            val text = state.text.substring(0, caret) + char + state.text.substring(state.selection.end)
            val typed = TextFieldValue(text, TextRange(caret + 1))
            state = syncTextFieldValue(typed, typed.text)
        }

        assertEquals("123", state.text)
        assertEquals(TextRange(3), state.selection)
    }

    @Test
    fun `longer or shorter external rewrite puts the caret at the end`() {
        val current = TextFieldValue("123", TextRange(1))

        val shorter = syncTextFieldValue(current, "12")

        assertEquals("12", shorter.text)
        assertEquals(TextRange(2), shorter.selection)
    }

    @Test
    fun `selection is clamped when the text is rewritten in place`() {
        val current = TextFieldValue("abc", TextRange(3))

        val next = syncTextFieldValue(current, "xy")

        assertEquals("xy", next.text)
        assertEquals(TextRange(2), next.selection)
    }
}
