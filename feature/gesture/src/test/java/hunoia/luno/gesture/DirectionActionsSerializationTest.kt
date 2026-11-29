package hunoia.luno.gesture

import hunoia.luno.config.model.DirectionActions
import hunoia.luno.core.domain.JsonSerializer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 方向动作的存储形态：写盘与读取都用槽位序号，不认的键直接丢弃。
 */
class DirectionActionsSerializationTest {

    @Test
    fun `numeric keys round trip`() {
        val original = DirectionActions(mapOf(2 to hunoia.luno.core.domain.StoredAction.of("x")))
        val json = JsonSerializer.encodeToString(original)
        assertTrue(json.contains("\"2\""))
        val decoded = JsonSerializer.decodeFromString<DirectionActions>(json)
        assertEquals(original, decoded)
    }

    @Test
    fun `unknown keys are dropped`() {
        val decoded = JsonSerializer.decodeFromString<DirectionActions>(
            """{"actions":{"9":{"typeId":"x"},"Sideways":{"typeId":"y"}}}""",
        )
        assertTrue(decoded.actions.isEmpty())
    }
}
