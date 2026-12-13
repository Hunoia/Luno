package hunoia.luno.config.model.data

import hunoia.luno.core.domain.JsonSerializer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 「回滑取消」是默认开启的行为修正：存量配置里没有这个键，读出来必须是 true；
 * 显式关掉的值要能原样往返。
 */
class HoldRetreatDefaultsTest {

    @Test
    fun `legacy button json defaults to cancel on retreat`() {
        val decoded = JsonSerializer.decodeFromString<GestureButton>("""{"id":"1"}""")
        assertTrue(decoded.holdCancelOnRetreat)
    }

    @Test
    fun `legacy sub gesture json defaults to cancel on retreat`() {
        val decoded = JsonSerializer.decodeFromString<SubGesture>("""{"id":"sg"}""")
        assertTrue(decoded.holdCancelOnRetreat)
    }

    @Test
    fun `hold retreat flag round trips`() {
        val original = GestureButton(id = "1", holdCancelOnRetreat = false)
        val decoded = JsonSerializer.decodeFromString<GestureButton>(
            JsonSerializer.encodeToString(original),
        )
        assertEquals(original, decoded)
        assertFalse(decoded.holdCancelOnRetreat)
    }
}
