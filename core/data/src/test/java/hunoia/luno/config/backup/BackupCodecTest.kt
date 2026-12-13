package hunoia.luno.config.backup

import hunoia.luno.config.model.data.BackupDomain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

/**
 * 段级容错解码：一个字段写坏只丢该段，不再让整份备份被拒。
 *
 * 外层结构（Base64 / JSON 对象 / 版本字段）坏了仍整份失败——那时任何段的语义都不可信。
 */
class BackupCodecTest {
    private fun decode(json: String): DecodedBackup? = BackupCodec.decode(Base64.getEncoder().encode(json.toByteArray()))

    @Test
    fun `valid backup decodes without unreadable domains`() {
        val decoded = decode("""{"backupFormatVersion":3,"initialSettings":{},"habitConfig":{}}""")
        assertNotNull(decoded)
        assertNotNull(decoded!!.backup.initialSettings)
        assertNotNull(decoded.backup.habitConfig)
        assertTrue(decoded.unreadableDomains.isEmpty())
    }

    @Test
    fun `broken section is dropped without touching the others`() {
        // habitConfig 期望对象，给了数字：整份解不出，但只有这一段坏。
        val decoded = decode("""{"backupFormatVersion":3,"initialSettings":{},"habitConfig":123}""")
        assertNotNull(decoded)
        assertNotNull("可读段必须保留", decoded!!.backup.initialSettings)
        assertNull("坏段必须置空", decoded.backup.habitConfig)
        assertEquals(setOf(BackupDomain.HABIT), decoded.unreadableDomains)
    }

    @Test
    fun `explicit null section is not a decode failure`() {
        val decoded = decode("""{"backupFormatVersion":3,"initialSettings":{},"habitConfig":null}""")
        assertNotNull(decoded)
        assertNull(decoded!!.backup.habitConfig)
        assertTrue(decoded.unreadableDomains.isEmpty())
    }

    @Test
    fun `unknown keys are ignored`() {
        val decoded = decode("""{"backupFormatVersion":3,"initialSettings":{},"futureSection":{"a":1}}""")
        assertNotNull(decoded)
        assertNotNull(decoded!!.backup.initialSettings)
        assertTrue(decoded.unreadableDomains.isEmpty())
    }

    @Test
    fun `notes section decodes with content`() {
        val decoded =
            decode(
                """{"backupFormatVersion":3,"initialSettings":{},"notesConfig":{"notes":[""" +
                    """{"id":"n1","title":"标题","body":"正文","createdAtMillis":1,"updatedAtMillis":2,"archived":false}]}}""",
            )
        assertNotNull(decoded)
        val notes = decoded!!.backup.notesConfig?.notes
        assertNotNull("NOTES 段必须解出内容", notes)
        assertEquals(1, notes!!.size)
        assertEquals("标题", notes.first().title)
        assertEquals("正文", notes.first().body)
        assertEquals(false, notes.first().archived)
    }

    @Test
    fun `broken notes section is dropped alone`() {
        // notesConfig 期望对象，给了数字：只丢 NOTES 段。
        val decoded = decode("""{"backupFormatVersion":3,"initialSettings":{},"notesConfig":{"notes":123}}""")
        assertNotNull(decoded)
        assertNotNull("可读段必须保留", decoded!!.backup.initialSettings)
        assertNull("坏段必须置空", decoded.backup.notesConfig)
        assertEquals(setOf(BackupDomain.NOTES), decoded.unreadableDomains)
    }

    @Test
    fun `malformed root rejects the whole file`() {
        assertNull(decode("not json at all"))
        assertNull(decode("[]"))
        assertNull("版本字段本身坏了无法判断任何段", decode("""{"backupFormatVersion":"three","initialSettings":{}}"""))
    }

    @Test
    fun `non base64 bytes reject the whole file`() {
        assertNull(BackupCodec.decode(byteArrayOf(0, 1, 2, 3)))
    }
}
