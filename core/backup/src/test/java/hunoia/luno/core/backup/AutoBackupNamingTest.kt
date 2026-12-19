package hunoia.luno.core.backup

import hunoia.luno.config.model.data.AutoBackupSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * 自动备份命名 / 保留策略回归。
 *
 * 自动备份落在受管子目录里，文件名可完全自定义（模板），清理只按修改时间在子目录内滚动；
 * 根部旧命名（`luno-backup-*.zip`）仅只读列出、不参与清理。这里锁定这几条边界。
 */
class AutoBackupNamingTest {
    private val zone = ZoneId.of("Asia/Shanghai")

    private fun at(
        month: Int,
        day: Int,
        hour: Int,
        minute: Int,
        second: Int = 0,
    ): Long = ZonedDateTime.of(2026, month, day, hour, minute, second, 0, zone)
        .toInstant()
        .toEpochMilli()

    @Test
    fun `default template renders a zip name with timestamp`() {
        val name =
            AutoBackupRepository.newDisplayName(
                AutoBackupSettings.DEFAULT_AUTO_FILE_NAME_TEMPLATE,
                "Luno",
                at(11, 8, 3, 15, 0),
                zone,
            )
        assertEquals("luno-backup-20261108-031500.zip", name)
    }

    @Test
    fun `custom template supports name and date tokens`() {
        val name =
            AutoBackupRepository.newDisplayName(
                "{name}_{yyyy}{MM}{dd}_{HH}{mm}",
                "Luno",
                at(11, 8, 3, 15, 0),
                zone,
            )
        assertEquals("Luno_20261108_0315.zip", name)
    }

    @Test
    fun `illegal file name characters are sanitized`() {
        val name =
            AutoBackupRepository.newDisplayName(
                "a/b:c*?\"{yyyy}",
                "x",
                at(11, 8, 3, 15, 0),
                zone,
            )
        assertTrue(name, name.none { it in "\\/:*?\"<>|" })
        assertTrue(name, name.endsWith(".zip"))
    }

    @Test
    fun `blank template falls back to a timestamped name`() {
        val name = AutoBackupRepository.newDisplayName("   ", "x", at(11, 8, 3, 15, 0), zone)
        assertTrue(name, name.endsWith(".zip"))
        assertTrue(name, name.length > 4)
    }

    @Test
    fun `legacy names are recognized but foreign names are not`() {
        assertTrue(AutoBackupRepository.isLegacyAutoBackupName("luno-backup-20261108-031500.zip"))
        assertTrue(AutoBackupRepository.isLegacyAutoBackupName("luno-backup-20261108-031500-1.zip"))
        val rejected =
            listOf(
                "Luno_20261108_031500.zip", // 手动备份的命名
                "luno-backup.zip", // 缺时间戳
                "luno-backup-20261108.zip", // 只有日期
                "luno-backup-20261108-0315.zip", // 时间不足 6 位
                "luno-backup-20261108-031500-x.zip", // 序号不是数字
                "luno-backup-20261108-031500.zip.bak",
                "notes.txt",
            )
        rejected.forEach { assertFalse(it, AutoBackupRepository.isLegacyAutoBackupName(it)) }
    }

    @Test
    fun `prune keeps newest by modified time and only touches zip`() {
        val entries =
            listOf(
                AutoBackupRepository.BackupEntry("a.zip", 100),
                AutoBackupRepository.BackupEntry("b.zip", 200),
                AutoBackupRepository.BackupEntry("c.zip", 300),
                AutoBackupRepository.BackupEntry("d.zip", 400),
                AutoBackupRepository.BackupEntry("keep.txt", 50),
            )
        // 保留最新 3 份（d / c / b），最旧的 a 被删；非 zip 永不删。
        assertEquals(listOf("a.zip"), AutoBackupRepository.selectPrunable(entries, keep = 3))
        assertFalse("keep.txt" in AutoBackupRepository.selectPrunable(entries, keep = 0))
    }

    @Test
    fun `prune keeps everything while at or below the limit`() {
        val entries = (1..3).map { AutoBackupRepository.BackupEntry("$it.zip", it.toLong()) }
        assertEquals(emptyList<String>(), AutoBackupRepository.selectPrunable(entries, keep = 3))
        assertEquals(emptyList<String>(), AutoBackupRepository.selectPrunable(emptyList(), keep = 3))
    }

    @Test
    fun `unique name never overwrites an existing file`() {
        val base = "luno-backup-20261108-031500.zip"
        val first = "luno-backup-20261108-031500-1.zip"
        val second = "luno-backup-20261108-031500-2.zip"

        assertEquals(base, AutoBackupRepository.uniqueName(base, emptyList()))
        assertEquals(first, AutoBackupRepository.uniqueName(base, listOf(base)))
        assertEquals(second, AutoBackupRepository.uniqueName(base, listOf(base, first)))
    }
}
