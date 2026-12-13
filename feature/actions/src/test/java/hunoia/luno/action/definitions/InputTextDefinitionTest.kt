package hunoia.luno.action.definitions

import hunoia.luno.action.model.Action
import hunoia.luno.actions.library.NewEditDraft
import hunoia.luno.core.domain.INPUT_TEXT_PARAM_SOURCE
import hunoia.luno.core.domain.InputTextSource
import hunoia.luno.core.extension.ParameterDefinition
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 「输入文本」的动作定义口径（architecture §14.1）。
 *
 * 规则：来源是必填单选，固定文本内容只在来源=固定文本时可见 / 必填；
 * 该类型只从动作库新建（选择页不裸列），建好再以库条目引用。
 */
class InputTextDefinitionTest {

    private val definition = ActionDefinitions.byTypeId(Action.InputText.TYPE_ID)!!

    private fun params(vararg pairs: Pair<String, String>): Map<String, JsonElement> = pairs.associate { (key, value) -> key to JsonPrimitive(value) }

    @Test
    fun `source options match the domain enum`() {
        val source = definition.parameters.filterIsInstance<ParameterDefinition.Choice>()
            .firstOrNull { it.key == INPUT_TEXT_PARAM_SOURCE }
            ?: error("输入文本缺少来源参数")

        assertTrue("来源必须必填：否则选择页会裸列一个没配来源的空动作", source.required)
        assertEquals(InputTextSource.TEXT.id, source.defaultValue)
        assertEquals(InputTextSource.entries.map { it.id }, source.options.map { it.value })
        source.options.forEach { option ->
            assertTrue("来源选项 ${option.value} 缺少文案", option.label.isNotBlank())
        }
    }

    @Test
    fun `text content is only visible for the fixed text source`() {
        val text = definition.parameters.filterIsInstance<ParameterDefinition.TextLarge>()
            .firstOrNull { it.key == "text" }
            ?: error("输入文本缺少文本内容参数")
        val visible = text.visibleWhen ?: error("文本内容必须随来源显隐")

        assertTrue(visible(params()))
        assertTrue(visible(params(INPUT_TEXT_PARAM_SOURCE to InputTextSource.TEXT.id)))
        assertFalse(visible(params(INPUT_TEXT_PARAM_SOURCE to InputTextSource.CLIPBOARD.id)))
        assertFalse(visible(params(INPUT_TEXT_PARAM_SOURCE to InputTextSource.TIME.id)))
    }

    @Test
    fun `dynamic sources do not require the text content`() {
        val clipboard = NewEditDraft(
            typeId = Action.InputText.TYPE_ID,
            name = "粘贴剪贴板",
            params = params(INPUT_TEXT_PARAM_SOURCE to InputTextSource.CLIPBOARD.id),
        )
        assertTrue("剪贴板来源不应要求文本内容", clipboard.isValid)
    }

    @Test
    fun `fixed text source requires the text content`() {
        val blank = NewEditDraft(
            typeId = Action.InputText.TYPE_ID,
            name = "固定文本",
            params = params(INPUT_TEXT_PARAM_SOURCE to InputTextSource.TEXT.id),
        )
        assertFalse("固定文本来源必须填文本内容", blank.isValid)

        val filled = blank.copy(params = params(INPUT_TEXT_PARAM_SOURCE to InputTextSource.TEXT.id, "text" to "你好"))
        assertTrue(filled.isValid)
    }

    @Test
    fun `input text is library-only`() {
        val picker = ActionDefinitions.pickerDefinitions().map { it.typeId }.toSet()
        val library = ActionDefinitions.libraryDefinitions().map { it.typeId }.toSet()

        assertTrue("输入文本必须能从动作库新建", Action.InputText.TYPE_ID in library)
        assertTrue("输入文本不能在选择页裸列", Action.InputText.TYPE_ID !in picker)
    }
}
