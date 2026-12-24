package hunoia.luno.config.model.records

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 新建模板预设：字段合法、归一化幂等、key 唯一；关键模板口径覆盖主要记录形态。 */
class EntryTemplatesTest {

    @Test
    fun `presets are valid and normalized idempotently`() {
        assertTrue(entryTemplates.isNotEmpty())
        assertEquals(entryTemplates.size, entryTemplates.map { it.key }.toSet().size)
        entryTemplates.forEach { template ->
            val entry = template.entry
            assertEquals("template ${template.key} should already be normalized", entry, entry.normalized())
            assertTrue(template.key, entry.name.isNotBlank())
        }
    }

    @Test
    fun `presets cover daily check quantity and lower is better forms`() {
        assertTrue(entryTemplates.any { it.entry.form == EntryForm.CHECK && it.entry.target == EntryTarget.DONE })
        val water = entryTemplates.first { it.key == "water" }.entry
        assertEquals(EntryForm.COUNT, water.form)
        assertEquals(2000.0, water.safeDailyTarget, 0.0)
        assertEquals(EntryDailyAggregate.Sum, water.dailyAggregate)
        val weight = entryTemplates.first { it.key == "weight" }.entry
        assertEquals(EntryGoalDirection.LOWER_IS_BETTER, weight.goalDirection)
        assertEquals(62.5, weight.safeDailyTarget, 0.0)
        assertTrue(entryTemplates.any { it.entry.inputMode == EntryInputMode.Step })
    }
}
