package hunoia.luno.config.backup

import hunoia.luno.config.model.InitialSettings
import hunoia.luno.config.model.data.Backup
import hunoia.luno.config.model.data.BackupDomain
import hunoia.luno.config.model.data.BackupVersions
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
 * 备份域扩展点契约：版本、空域与大小上限由域声明，段清单由 [BackupSections] 唯一维护。
 *
 * 恢复可行性统一走 [BackupDomainRegistry.plan]：版本更高的域跳过并列入 `skipped`，
 * 其余域照常恢复；不再有「整份拒绝」和「静默丢弃」两种语义并存。
 */
class BackupDomainRegistryTest {
    private fun ensureBuiltins() = BuiltinBackupDomains.ensure()

    @Test
    fun `every builtin domain is registered exactly once`() {
        ensureBuiltins()

        BackupDomain.entries.forEach { domain ->
            assertTrue(
                "domain $domain 缺少导出大小上限",
                BackupDomainRegistry.maxExportBytes(domain) > 0,
            )
        }
    }

    @Test
    fun `snapshot keeps only the requested domain sections`() {
        ensureBuiltins()

        val full =
            Backup(
                backupFormatVersion = BackupVersions.FORMAT,
                gestureSchemaVersion = BackupVersions.GESTURE,
                tuneSchemaVersion = BackupVersions.TUNE,
                initialSettings = InitialSettings(),
            )

        val gesture = BackupDomainRegistry.snapshot(full, BackupDomain.GESTURE)
        assertNotNull(gesture.initialSettings)
        assertNull(gesture.advancedSettings)

        val tune = BackupDomainRegistry.snapshot(full, BackupDomain.TUNE)
        assertNull(tune.initialSettings)
        assertNull(tune.advancedSettings)

        // 版本元信息不是内容，按域投影后仍保留（导出文件要能自描述）。
        assertEquals(BackupVersions.FORMAT, tune.backupFormatVersion)
    }

    @Test
    fun `plan skips a newer-schema domain and keeps the rest`() {
        ensureBuiltins()

        val backup =
            Backup(
                backupFormatVersion = BackupVersions.FORMAT,
                gestureSchemaVersion = BackupVersions.GESTURE,
                trendSchemaVersion = BackupVersions.TREND + 1,
                initialSettings = InitialSettings(),
                trendConfig = TrendConfig(metrics = listOf(TrendMetric(id = "m1", name = "体重"))),
            )

        val plan = BackupDomainRegistry.plan(backup)
        assertNotNull("可恢复域必须保留", plan.allowed.initialSettings)
        assertNull("更高版本的趋势域必须整域丢弃", plan.allowed.trendConfig)
        assertEquals(
            listOf(RestoreSkip(BackupDomain.TREND, RestoreSkipReason.VersionTooNew)),
            plan.skipped,
        )
        assertFalse(plan.isEmpty)
    }

    @Test
    fun `plan skips every non-empty domain when the backup format is newer`() {
        ensureBuiltins()

        val backup =
            Backup(
                backupFormatVersion = BackupVersions.FORMAT + 1,
                gestureSchemaVersion = BackupVersions.GESTURE,
                initialSettings = InitialSettings(),
            )

        val plan = BackupDomainRegistry.plan(backup)
        assertTrue(plan.isEmpty)
        assertEquals(
            listOf(RestoreSkip(BackupDomain.GESTURE, RestoreSkipReason.VersionTooNew)),
            plan.skipped,
        )
    }

    @Test
    fun `plan reports an unreadable domain but keeps the readable sections`() {
        ensureBuiltins()

        // 段读不回来时 BackupCodec 已把该段置空，这里只剩「报告」职责。
        val backup =
            Backup(
                backupFormatVersion = BackupVersions.FORMAT,
                initialSettings = InitialSettings(),
            )
        val plan = BackupDomainRegistry.plan(backup, unreadable = setOf(BackupDomain.GESTURE))

        assertNotNull(plan.allowed.initialSettings)
        assertEquals(
            listOf(RestoreSkip(BackupDomain.GESTURE, RestoreSkipReason.Unreadable)),
            plan.skipped,
        )
    }

    @Test
    fun `empty domain is not reported as skipped`() {
        ensureBuiltins()

        val plan = BackupDomainRegistry.plan(Backup(backupFormatVersion = BackupVersions.FORMAT))
        assertTrue(plan.isEmpty)
        assertTrue("没有内容可丢，不该产生跳过项", plan.skipped.isEmpty())
    }

    @Test
    fun `empty check covers domains beyond the legacy field list`() {
        ensureBuiltins()

        assertTrue(BackupDomainRegistry.isEmpty(Backup()))
        // 旧实现的 Backup.isEmpty 只看前 10 个段，只有习惯/待办/标注/剪贴板的备份会被误判为空。
        assertFalse(
            BackupDomainRegistry.isEmpty(
                Backup(habitSchemaVersion = BackupVersions.HABIT, habitConfig = HabitConfig()),
            ),
        )
    }

    @Test
    fun `restore verification skips domains absent from an old backup`() {
        ensureBuiltins()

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
        ensureBuiltins()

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
        ensureBuiltins()

        val config = hunoia.luno.config.model.records.LedgerDefaults.seed()
        val full =
            Backup(
                backupFormatVersion = BackupVersions.FORMAT,
                ledgerSchemaVersion = BackupVersions.LEDGER,
                ledgerConfig = config,
                trendConfig = TrendConfig(),
            )
        val ledger = BackupDomainRegistry.snapshot(full, BackupDomain.LEDGER)
        assertEquals(config, ledger.ledgerConfig)
        assertNull(ledger.trendConfig)
        // v1（支付方式旧模型）读不进 v2 账户体系：该域跳过，不拒整份备份。
        assertNull(
            BackupDomainRegistry
                .plan(
                    Backup(
                        backupFormatVersion = BackupVersions.FORMAT,
                        ledgerSchemaVersion = BackupVersions.LEDGER + 1,
                        ledgerConfig = config,
                    ),
                ).allowed.ledgerConfig,
        )
        // 空域（无记账段）：旧备份缺 LEDGER 段是合法形态。
        assertTrue(BackupDomainRegistry.isEmpty(Backup()))
    }

    @Test
    fun `older schema backup still imports with old fields discarded`() {
        ensureBuiltins()

        // 1.7 起不写旧数据迁移，也不按版本拒收旧备份：v1 趋势段照常通过，只是旧字段回默认。
        val oldTrend =
            Backup(
                backupFormatVersion = BackupVersions.FORMAT,
                trendSchemaVersion = BackupVersions.TREND - 1,
                trendConfig = TrendConfig(metrics = listOf(TrendMetric(id = "m1", name = "腰围"))),
            )
        val plan = BackupDomainRegistry.plan(oldTrend)
        assertTrue("更旧的版本不是跳过理由", plan.skipped.isEmpty())
        assertNotNull(plan.allowed.trendConfig)

        // 没带趋势段的旧备份同样是合法形态。
        val noTrend = Backup(backupFormatVersion = BackupVersions.FORMAT)
        assertTrue(BackupDomainRegistry.isEmpty(noTrend))
        assertTrue(BackupDomainRegistry.plan(noTrend).skipped.isEmpty())
    }

    @Test
    fun `duplicate domain registration fails fast`() {
        ensureBuiltins()
        try {
            BackupDomainRegistry.register(
                object : BackupDomainSpec {
                    override val domain = BackupDomain.GESTURE
                    override val schemaVersion = 1
                    override val maxExportBytes = 1L

                    override fun isEmpty(backup: Backup) = true
                },
            )
            fail("重复注册备份域应直接失败")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message.orEmpty().contains("duplicate"))
        }
    }
}
