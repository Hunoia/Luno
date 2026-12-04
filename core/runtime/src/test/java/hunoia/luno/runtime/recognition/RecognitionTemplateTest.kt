package hunoia.luno.runtime.recognition

import hunoia.luno.config.model.recognition.RecognitionBuiltin
import hunoia.luno.config.model.recognition.RecognitionOutput
import org.junit.Assert.assertEquals
import org.junit.Test

class RecognitionTemplateTest {

    private fun item(
        value: String = "123456",
        ruleName: String = "取件码",
        urls: List<String> = emptyList(),
    ) = RecognizedItem(
        ruleId = "r1",
        ruleName = ruleName,
        value = value,
        urls = urls,
        output = RecognitionOutput.Builtin(RecognitionBuiltin.Copy),
    )

    @Test
    fun `replaces all supported placeholders`() {
        val text = resolveRecognitionTemplate(
            "{rule}: {value} @ {host}",
            item(urls = listOf("https://example.com/a/b?c=1")),
        )

        assertEquals("取件码: 123456 @ example.com", text)
    }

    @Test
    fun `host is empty when there is no link`() {
        assertEquals("value=1 host=", resolveRecognitionTemplate("value={value} host={host}", item(value = "1")))
    }

    @Test
    fun `rule placeholder falls back to id and unknown placeholders are hidden`() {
        val text = resolveRecognitionTemplate("{rule}|{unknown}", item(ruleName = ""))

        assertEquals("r1|", text)
    }
}
