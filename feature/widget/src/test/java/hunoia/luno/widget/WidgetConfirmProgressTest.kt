package hunoia.luno.widget

import hunoia.luno.config.model.records.Entry
import hunoia.luno.config.model.records.EntryForm
import hunoia.luno.config.model.records.EntryStep
import hunoia.luno.config.model.records.EntryTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 部件确认弹窗的进度文案回归：数量型保留小数 / 单位，单目标不显示进度。 */
class WidgetConfirmProgressTest {

    @Test
    fun `quantity target keeps unit and decimals`() {
        val water = Entry(
            id = "w",
            name = "喝水",
            form = EntryForm.COUNT,
            target = EntryTarget.TARGET,
            dailyTarget = 2000.0,
            unit = "ml",
            decimals = 0,
            steps = listOf(EntryStep(250.0)),
        )
        assertEquals("2000ml/2000ml", widgetConfirmProgressText(water, 1750.0, 2000.0))
        assertEquals("1500ml/2000ml", widgetConfirmProgressText(water, 1250.0, 2000.0))
    }

    @Test
    fun `decimal target is not truncated`() {
        val weight = Entry(
            id = "b",
            name = "体重",
            form = EntryForm.COUNT,
            target = EntryTarget.TARGET,
            dailyTarget = 62.5,
            unit = "kg",
            decimals = 1,
        )
        assertEquals("62.5kg/62.5kg", widgetConfirmProgressText(weight, 62.0, 62.5))
    }

    @Test
    fun `single target hides progress`() {
        val check = Entry(id = "c", name = "早起", form = EntryForm.CHECK, target = EntryTarget.DONE)
        assertNull(widgetConfirmProgressText(check, 0.0, 1.0))
    }
}
