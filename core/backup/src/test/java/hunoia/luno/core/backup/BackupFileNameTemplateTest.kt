package hunoia.luno.core.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

/** 文件名模板渲染（纯函数）。 */
class BackupFileNameTemplateTest {
    private val zone = ZoneId.of("Asia/Shanghai")

    private fun now(): Long = ZonedDateTime.of(2026, 11, 8, 3, 15, 47, 0, zone)
        .toInstant()
        .toEpochMilli()

    @Test
    fun `all date tokens expand`() {
        val name =
            BackupFileNameTemplate.render(
                "{yyyy}-{yy}-{MM}-{dd}_{HH}-{mm}-{ss}",
                appName = "Luno",
                nowMs = now(),
                zone = zone,
            )
        assertEquals("2026-26-11-08_03-15-47.zip", name)
    }

    @Test
    fun `name token expands to app name`() {
        val name = BackupFileNameTemplate.render("{name}_{yyyy}", "Luno", now(), zone)
        assertEquals("Luno_2026.zip", name)
    }

    @Test
    fun `unknown token is left literal`() {
        val name = BackupFileNameTemplate.render("keep-{nope}-{yyyy}", "Luno", now(), zone)
        assertEquals("keep-{nope}-2026.zip", name)
    }

    @Test
    fun `literal mm in words is not replaced`() {
        val name = BackupFileNameTemplate.render("summary-{yyyy}", "Luno", now(), zone)
        assertEquals("summary-2026.zip", name)
    }

    @Test
    fun `illegal characters are sanitized`() {
        val name = BackupFileNameTemplate.render("a/b:c*?\"<>|", "Luno", now(), zone)
        assertTrue(name, name.none { it in "\\/:*?\"<>|" })
        assertTrue(name, name.endsWith(".zip"))
    }

    @Test
    fun `blank template falls back and is never empty`() {
        val name = BackupFileNameTemplate.render("   ", "Luno", now(), zone)
        assertTrue(name, name.endsWith(".zip"))
        assertTrue(name, name.length > 4)
    }

    @Test
    fun `zip suffix is not duplicated`() {
        val name = BackupFileNameTemplate.render("my-backup.zip", "Luno", now(), zone)
        assertEquals("my-backup.zip", name)
    }
}
