package hunoia.luno.config.backup

import hunoia.luno.config.model.Backup
import hunoia.luno.config.model.BackupDomain
import hunoia.luno.config.model.BackupVersions
import hunoia.luno.config.model.InitialSettings
import hunoia.luno.config.model.isSupported
import hunoia.luno.config.model.records.HabitConfig
import hunoia.luno.config.model.records.TrendConfig
import hunoia.luno.config.model.records.TrendMetric
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * 备份域扩展点契约：版本、快照投影、空域与大小上限都由域描述符声明，
 * 备份核心不再持有五组硬编码。
 */
class BackupDomainRegistryTest {
    @Test
    fun `every builtin domain is registered exactly once`() {
        // 触发内置域安装（读取版本判定即可）。
        Backup().isSupported()

        BackupDomain.entries.forEach { domain ->
            assertTrue(
                "domain $domain 缺少导出大小上限",
                BackupDomainRegistry.maxExportBytes(domain) > 0,
            )
        }
    }

    @Test
    fun `snapshot keeps only the requested domain sections`() {
        Backup().isSupported()

        val full =
            Backup(
                backupFormatVersion = BackupVersions.FORMAT,
                gestureSchemaVersion = BackupVersions.GESTURE,
                tuneSchemaVersion = BackupVersions.TUNE,
                actionSchemaVersion = BackupVersions.ACTION,
                searchSchemaVersion = BackupVersions.SEARCH,
                initialSettings = InitialSettings(),
            )

        val gesture = BackupDomainRegistry.snapshot(full, BackupDomain.GESTURE)
        assertNotNull(gesture.initialSettings)
        assertNull(gesture.advancedSettings)

        val tune = BackupDomainRegistry.snapshot(full, BackupDomain.TUNE)
        assertNull(tune.initialSettings)
        assertNull(tune.advancedSettings)

        val action = BackupDomainRegistry.snapshot(full, BackupDomain.ACTION)
        assertNull(action.actionSettings)
        assertEquals(BackupVersions.FORMAT, action.backupFormatVersion)
    }

    @Test
    fun `domain validation rejects newer schema and empty domain`() {
        Backup().isSupported()

        val newer = Backup(gestureSchemaVersion = BackupVersions.GESTURE + 1)
        assertNotNull(BackupDomainRegistry.validate(newer, BackupDomain.GESTURE))
        assertFalse(newer.isSupported())

        val empty = Backup()
        assertNotNull(BackupDomainRegistry.validate(empty, BackupDomain.GESTURE))
    }

    @Test
    fun `empty check covers domains beyond the legacy field list`() {
        Backup().isSupported()

        assertTrue(BackupDomainRegistry.isEmpty(Backup()))
        // 旧实现的 Backup.isEmpty 只看前 10 个段，只有习惯/待办/标注/剪贴板的备份会被误判为空。
        assertFalse(
            BackupDomainRegistry.isEmpty(
                Backup(habitSchemaVersion = BackupVersions.HABIT, habitConfig = HabitConfig()),
            ),
        )
    }

    @Test
    fun `domain validation rejects newer backup format`() {
        Backup().isSupported()

        val newer =
            Backup(
                backupFormatVersion = BackupVersions.FORMAT + 1,
                gestureSchemaVersion = BackupVersions.GESTURE,
                initialSettings = InitialSettings(),
            )

        assertNotNull(BackupDomainRegistry.validate(newer, BackupDomain.GESTURE))
        assertFalse(newer.isSupported())
    }

    @Test
    fun `restore verification skips domains absent from an old backup`() {
        Backup().isSupported()

        // 趋势之前的备份：没有 trendConfig。恢复语义是保留本机趋势数据，不应判失败。
        val oldBackup =
            Backup(
                backupFormatVersion = BackupVersions.FORMAT - 1,
                initialSettings = InitialSettings(),
            )
        val restored =
            Backup(
                backupFormatVersion = BackupVersions.FORMAT,
                initialSettings = InitialSettings(),
                trendConfig = TrendConfig(metrics = listOf(TrendMetric(id = "m1", name = "体重"))),
            )
        assertEquals(
            emptyList<BackupDomain>(),
            BackupDomainRegistry.mismatchedAfterRestore(oldBackup, restored),
        )
    }

    @Test
    fun `restore verification still reports a carried domain mismatch`() {
        Backup().isSupported()

        val backup =
            Backup(
                backupFormatVersion = BackupVersions.FORMAT,
                trendSchemaVersion = BackupVersions.TREND,
                trendConfig = TrendConfig(metrics = listOf(TrendMetric(id = "m1", name = "体重"))),
            )
        val restored =
            Backup(
                backupFormatVersion = BackupVersions.FORMAT,
                trendSchemaVersion = BackupVersions.TREND,
                trendConfig = TrendConfig(metrics = listOf(TrendMetric(id = "m1", name = "腰围"))),
            )
        assertEquals(
            listOf(BackupDomain.TREND),
            BackupDomainRegistry.mismatchedAfterRestore(backup, restored),
        )
    }

    @Test
    fun `ledger domain snapshot projects only ledger section`() {
        Backup().isSupported()

        val config = hunoia.luno.config.model.records.LedgerDefaults.seed()
        val full = Backup(
            backupFormatVersion = BackupVersions.FORMAT,
            ledgerSchemaVersion = BackupVersions.LEDGER,
            ledgerConfig = config,
            trendConfig = TrendConfig(),
        )
        val ledger = BackupDomainRegistry.snapshot(full, BackupDomain.LEDGER)
        assertEquals(config, ledger.ledgerConfig)
        assertNull(ledger.trendConfig)
        assertNull(
            BackupDomainRegistry.validate(
                Backup(
                    backupFormatVersion = BackupVersions.FORMAT,
                    ledgerSchemaVersion = BackupVersions.LEDGER,
                    ledgerConfig = config,
                ),
                BackupDomain.LEDGER,
            ),
        )
        assertNotNull(
            BackupDomainRegistry.validate(
                Backup(
                    backupFormatVersion = BackupVersions.FORMAT,
                    ledgerSchemaVersion = BackupVersions.LEDGER + 1,
                    ledgerConfig = config,
                ),
                BackupDomain.LEDGER,
            ),
        )
        // v1（支付方式旧模型）读不进 v2 账户体系：不拒整份备份，旧字段丢弃、该域回默认。
        assertNull(
            BackupDomainRegistry.validate(
                Backup(
                    backupFormatVersion = BackupVersions.FORMAT,
                    ledgerSchemaVersion = BackupVersions.LEDGER - 1,
                    ledgerConfig = config,
                ),
                BackupDomain.LEDGER,
            ),
        )
        // 空域（无记账段）：旧备份缺 LEDGER 段是合法形态。
        assertTrue(BackupDomainRegistry.isEmpty(Backup()))
    }

    @Test
    fun `older schema backup still imports with old fields discarded`() {
        Backup().isSupported()

        // 1.7 起不写旧数据迁移，也不按版本拒收旧备份：v1 趋势段照常通过校验，
        // 只是旧字段读不回来、该域回默认，其它域仍可恢复。
        val oldTrend = Backup(
            backupFormatVersion = BackupVersions.FORMAT,
            trendSchemaVersion = BackupVersions.TREND - 1,
            trendConfig = TrendConfig(metrics = listOf(TrendMetric(id = "m1", name = "腰围"))),
        )
        assertNull(BackupDomainRegistry.validate(oldTrend, BackupDomain.TREND))
        assertTrue(oldTrend.isSupported())

        // 没带趋势段的旧备份同样是合法形态。
        val noTrend = Backup(backupFormatVersion = BackupVersions.FORMAT)
        assertTrue(BackupDomainRegistry.isEmpty(noTrend))
        assertTrue(noTrend.isSupported())
    }

    @Test
    fun `duplicate domain registration fails fast`() {
        Backup().isSupported()
        try {
            BackupDomainRegistry.register(
                object : BackupDomainSpec {
                    override val domain = BackupDomain.GESTURE
                    override val schemaVersion = 1
                    override val maxExportBytes = 1L

                    override fun snapshot(full: Backup) = full

                    override fun isEmpty(backup: Backup) = true

                    override fun validate(backup: Backup): String? = null
                },
            )
            fail("重复注册备份域应直接失败")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message.orEmpty().contains("duplicate"))
        }
    }
}
