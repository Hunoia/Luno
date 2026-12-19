package hunoia.luno.config.model.records

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TrendFormulaTest {
    private val ids = listOf("f1", "f2", "f3")

    private fun eval(
        values: Map<String, Double>,
        formula: String,
    ): EntryFormulaResult = evaluateEntryFormula(values, formula, ids)

    @Test
    fun `field reference subtracts values`() {
        val result = eval(mapOf("f1" to 92.0, "f2" to 78.0), "{f1}-{f2}")
        assertEquals(14.0, (result as EntryFormulaResult.Ok).value, 0.0001)
    }

    @Test
    fun `operators and parentheses`() {
        val result = eval(mapOf("f1" to 10.0, "f2" to 4.0, "f3" to 2.0), "({f1}+{f2})/{f3}")
        assertEquals(7.0, (result as EntryFormulaResult.Ok).value, 0.0001)
    }

    @Test
    fun `empty formula is not applicable`() {
        assertEquals(EntryFormulaResult.NotApplicable, eval(emptyMap(), " "))
    }

    @Test
    fun `unknown field is invalid`() {
        assertEquals(EntryFormulaResult.Invalid, eval(mapOf("f1" to 1.0), "{f9}+1"))
        assertEquals(EntryFormulaIssue.UNKNOWN_FIELD, checkEntryFormula("{f9}", ids))
    }

    @Test
    fun `missing value is not applicable`() {
        assertEquals(EntryFormulaResult.NotApplicable, eval(mapOf("f1" to 1.0), "{f1}+{f2}"))
    }

    @Test
    fun `division by zero is not applicable`() {
        assertEquals(EntryFormulaResult.NotApplicable, eval(mapOf("f1" to 1.0, "f2" to 0.0), "{f1}/{f2}"))
    }

    @Test
    fun `syntax error is invalid`() {
        assertEquals(EntryFormulaResult.Invalid, eval(mapOf("f1" to 1.0), "{f1}+"))
        assertEquals(EntryFormulaIssue.SYNTAX, checkEntryFormula("{f1}+", ids))
    }

    @Test
    fun `valid formula has no issue`() {
        assertNull(checkEntryFormula("{f1}-{f2}", ids))
        assertNull(checkEntryFormula("", ids))
    }

    @Test
    fun `rejects a reference to an undeclared field`() {
        assertEquals(EntryFormulaIssue.UNKNOWN_FIELD, checkEntryFormula("{f4}", ids))
    }
}
