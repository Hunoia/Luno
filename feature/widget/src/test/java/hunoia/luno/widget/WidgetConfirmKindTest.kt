package hunoia.luno.widget

import hunoia.luno.widget.WidgetConfirmDialogActivity.ConfirmKind
import org.junit.Assert.assertEquals
import org.junit.Test

/** 部件点击 → 确认弹窗的 kind 解析回归：解析失败弹窗直接关闭，绝不落到错误动作。 */
class WidgetConfirmKindTest {

    @Test
    fun `known values map to their kind`() {
        assertEquals(ConfirmKind.HABIT_CHECK, ConfirmKind.from("habit_check"))
        assertEquals(ConfirmKind.TODO_COMPLETE, ConfirmKind.from("todo_complete"))
    }

    @Test
    fun `missing kind resolves to null`() {
        assertEquals(null, ConfirmKind.from(null))
    }

    @Test
    fun `unknown or malformed values resolve to null`() {
        assertEquals(null, ConfirmKind.from(""))
        assertEquals(null, ConfirmKind.from("HABIT_CHECK"))
        assertEquals(null, ConfirmKind.from(" habit_check"))
        assertEquals(null, ConfirmKind.from("habit_check "))
        assertEquals(null, ConfirmKind.from("habit"))
        assertEquals(null, ConfirmKind.from(" Habit Check "))
    }

    @Test
    fun `stored values are unique and round trip`() {
        ConfirmKind.entries.forEach { kind ->
            assertEquals(kind, ConfirmKind.from(kind.value))
        }
    }
}
