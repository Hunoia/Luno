package hunoia.luno.config.model.data

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 设备本地自动备份设置的默认值与读侧收敛。
 *
 * 数据可能来自手改 / 降级安装，越界值不能带进调度（时间越界会算错下一次执行，
 * 份数越界会在清理时删多或保留失控）。
 */
class AutoBackupSettingsTest {
    @Test
    fun `defaults are daily 0300 with 7 files and upgrade backup on`() {
        val defaults = AutoBackupSettings()
        assertEquals(3 * 60, defaults.timeOfDayMinutes)
        assertEquals(7, defaults.keepCount)
        assertEquals(true, defaults.backupOnUpgrade)
        assertEquals("", defaults.lastUpgradeBackupName)
        assertEquals(AutoBackupSettings.DEFAULT_AUTO_FILE_NAME_TEMPLATE, defaults.autoFileNameTemplate)
        assertEquals(AutoBackupSettings.DEFAULT_MANUAL_FILE_NAME_TEMPLATE, defaults.manualFileNameTemplate)
    }

    @Test
    fun `coerced falls back to default templates when blank`() {
        val raw = AutoBackupSettings(autoFileNameTemplate = "   ", manualFileNameTemplate = "").coerced()
        assertEquals(AutoBackupSettings.DEFAULT_AUTO_FILE_NAME_TEMPLATE, raw.autoFileNameTemplate)
        assertEquals(AutoBackupSettings.DEFAULT_MANUAL_FILE_NAME_TEMPLATE, raw.manualFileNameTemplate)
    }

    @Test
    fun `coerced trims templates and keeps custom values`() {
        val raw =
            AutoBackupSettings(
                autoFileNameTemplate = "  我的备份-{yyyyMMdd}  ",
                manualFileNameTemplate = "{name}-{HH}{mm}",
            ).coerced()
        assertEquals("我的备份-{yyyyMMdd}", raw.autoFileNameTemplate)
        assertEquals("{name}-{HH}{mm}", raw.manualFileNameTemplate)
    }

    @Test
    fun `coerced clamps time of day into one day`() {
        assertEquals(0, AutoBackupSettings(timeOfDayMinutes = -5).coerced().timeOfDayMinutes)
        assertEquals(
            AutoBackupSettings.MINUTES_PER_DAY - 1,
            AutoBackupSettings(timeOfDayMinutes = 9_999).coerced().timeOfDayMinutes,
        )
        assertEquals(12 * 60, AutoBackupSettings(timeOfDayMinutes = 12 * 60).coerced().timeOfDayMinutes)
    }

    @Test
    fun `coerced clamps keep count into 1 to 30`() {
        assertEquals(1, AutoBackupSettings(keepCount = 0).coerced().keepCount)
        assertEquals(1, AutoBackupSettings(keepCount = -10).coerced().keepCount)
        assertEquals(30, AutoBackupSettings(keepCount = 99).coerced().keepCount)
        assertEquals(15, AutoBackupSettings(keepCount = 15).coerced().keepCount)
    }

    @Test
    fun `coerced leaves other fields untouched`() {
        val raw = AutoBackupSettings(
            enabled = true,
            treeUri = "content://tree/x",
            backupOnUpgrade = false,
            keepCount = 99,
        ).coerced()
        assertEquals(true, raw.enabled)
        assertEquals("content://tree/x", raw.treeUri)
        assertEquals(false, raw.backupOnUpgrade)
        assertEquals(true, raw.hasTree())
    }
}
