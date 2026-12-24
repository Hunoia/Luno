package hunoia.luno.core.common

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets

class HttpTest {
    @Test
    fun `httpCharsetOf parses charset and falls back to utf-8`() {
        assertEquals(StandardCharsets.ISO_8859_1, httpCharsetOf("text/html; charset=ISO-8859-1"))
        assertEquals(StandardCharsets.UTF_8, httpCharsetOf("text/html; charset=\"utf-8\""))
        assertEquals(StandardCharsets.UTF_8, httpCharsetOf("text/html"))
        assertEquals(StandardCharsets.UTF_8, httpCharsetOf(null))
        assertEquals(StandardCharsets.UTF_8, httpCharsetOf("text/html; charset=not-a-charset"))
    }

    @Test
    fun `readLimitedBytes reads within limit and rejects overflow`() {
        val bytes = "0123456789".toByteArray()
        assertArrayEquals(bytes, ByteArrayInputStream(bytes).readLimitedBytes(10))
        assertThrows(HttpTooLargeException::class.java) {
            ByteArrayInputStream(bytes).readLimitedBytes(9)
        }
    }

    @Test
    fun `copyLimitedTo reports progress and rejects overflow`() {
        val bytes = "0123456789".toByteArray()
        val output = ByteArrayOutputStream()
        val progress = mutableListOf<Long>()
        ByteArrayInputStream(bytes).copyLimitedTo(output, maxBytes = 10) { progress += it }
        assertArrayEquals(bytes, output.toByteArray())
        assertEquals(listOf(10L), progress)

        assertThrows(HttpTooLargeException::class.java) {
            ByteArrayInputStream(bytes).copyLimitedTo(ByteArrayOutputStream(), maxBytes = 9)
        }
    }
}
