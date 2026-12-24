package hunoia.luno.core.backup

import hunoia.luno.config.model.ClipKind
import hunoia.luno.config.model.ClipboardEntry
import hunoia.luno.config.model.InitialSettings
import hunoia.luno.config.model.data.Backup
import hunoia.luno.config.model.data.BackupDomain
import hunoia.luno.config.model.data.BackupVersions
import hunoia.luno.config.model.records.Entry
import hunoia.luno.config.model.records.EntryConfig
import hunoia.luno.config.model.records.EntryForm
import hunoia.luno.config.model.records.EntryTarget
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

    private fun entryConfigWith(name: String = "体重") = EntryConfig(
        entries = listOf(Entry(id = "m1", name = name, form = EntryForm.COUNT, target = EntryTarget.LOG_ONLY)),
    )

    @Test
    fun `plan skips a newer-schema domain and keeps the rest`() {
        ensureBuiltins()

        val backup =
            Backup(
                backupFormatVersion = BackupVersions.FORMAT,
                gestureSchemaVersion = BackupVersions.GESTURE,
                entrySchemaVersion = BackupVersions.ENTRY + 1,
                initialSettings = InitialSettings(),
                entryConfig = entryConfigWith(),
            )

        val plan = BackupDomainRegistry.plan(backup)
        assertNotNull("可恢复域必须保留", plan.allowed.initialSettings)
        assertNull("更高版本的记录项域必须整域丢弃", plan.allowed.entryConfig)
        assertEquals(
            listOf(RestoreSkip(BackupDomain.ENTRY, RestoreSkipReason.VersionTooNew)),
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
    fun `plan reports a single-section unreadable domain even after pruning emptied it`() {
        ensureBuiltins()

        // NOTES 是单段域：坏段被剪掉后 notesConfig == null，但必须报告 Unreadable，
        // 否则用户会以为恢复完整而笔记数据实际没回来。
        val plan =
            BackupDomainRegistry.plan(
                Backup(backupFormatVersion = BackupVersions.FORMAT),
                unreadable = setOf(BackupDomain.NOTES),
            )
        assertTrue(plan.isEmpty)
        assertEquals(
            listOf(RestoreSkip(BackupDomain.NOTES, RestoreSkipReason.Unreadable)),
            plan.skipped,
        )
    }

    @Test
    fun `restore verification accepts clipboard pinned merged with local entries`() {
        ensureBuiltins()

        val backup =
            Backup(
                backupFormatVersion = BackupVersions.FORMAT,
                clipboardSchemaVersion = BackupVersions.CLIPBOARD,
                clipboardPinned =
                listOf(
                    ClipboardEntry(id = "backup-id", kind = ClipKind.TEXT, text = "备份固定项", pinned = true, time = 1),
                ),
            )
        val restored =
            Backup(
                backupFormatVersion = BackupVersions.FORMAT,
                clipboardSchemaVersion = BackupVersions.CLIPBOARD,
                clipboardPinned =
                listOf(
                    ClipboardEntry(id = "local-id", kind = ClipKind.TEXT, text = "本机原有固定项", pinned = true, time = 2),
                    ClipboardEntry(id = "backup-id", kind = ClipKind.TEXT, text = "备份固定项", pinned = true, time = 1),
                ),
            )
        assertEquals(
            emptyList<BackupDomain>(),
            BackupDomainRegistry.mismatchedAfterRestore(backup, restored),
        )
    }

    @Test
    fun `restore verification still reports a missing clipboard pinned entry`() {
        ensureBuiltins()

        val backup =
            Backup(
                backupFormatVersion = BackupVersions.FORMAT,
                clipboardSchemaVersion = BackupVersions.CLIPBOARD,
                clipboardPinned =
                listOf(ClipboardEntry(id = "b1", kind = ClipKind.TEXT, text = "备份固定项", pinned = true)),
            )
        val restored =
            Backup(
                backupFormatVersion = BackupVersions.FORMAT,
                clipboardSchemaVersion = BackupVersions.CLIPBOARD,
                clipboardPinned = listOf(ClipboardEntry(id = "l1", kind = ClipKind.TEXT, text = "本机固定项", pinned = true)),
            )
        assertEquals(
            listOf(BackupDomain.CLIPBOARD),
            BackupDomainRegistry.mismatchedAfterRestore(backup, restored),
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
        // 旧实现的 Backup.isEmpty 只看前 10 个段，只有记录项 / 待办 / 标注 / 剪贴板的备份会被误判为空。
        assertFalse(
            BackupDomainRegistry.isEmpty(
                Backup(entrySchemaVersion = BackupVersions.ENTRY, entryConfig = EntryConfig()),
            ),
        )
    }

    @Test
    fun `restore verification skips domains absent from an old backup`() {
        ensureBuiltins()

        // 旧备份：没有 entryConfig。恢复语义是保留本机记录项数据，不应判失败。
        val oldBackup =
            Backup(
                backupFormatVersion = BackupVersions.FORMAT - 1,
                initialSettings = InitialSettings(),
            )
        val restored =
            Backup(
                backupFormatVersion = BackupVersions.FORMAT,
                initialSettings = InitialSettings(),
                entryConfig = entryConfigWith(),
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
                entrySchemaVersion = BackupVersions.ENTRY,
                entryConfig = entryConfigWith("体重"),
            )
        val restored =
            Backup(
                backupFormatVersion = BackupVersions.FORMAT,
                entrySchemaVersion = BackupVersions.ENTRY,
                entryConfig = entryConfigWith("腰围"),
            )
        assertEquals(
            listOf(BackupDomain.ENTRY),
            BackupDomainRegistry.mismatchedAfterRestore(backup, restored),
        )
    }

    @Test
    fun `restore verification ignores entry schema version metadata`() {
        ensureBuiltins()

        val config = hunoia.luno.config.model.records.EntryConfig()
        val backup =
            Backup(
                backupFormatVersion = BackupVersions.FORMAT,
                entrySchemaVersion = BackupVersions.ENTRY,
                entryConfig = config,
            )
        // 恢复后的快照版本元信息按本机当前版本填，不得因版本字段差异误报 ENTRY 不一致。
        val restored =
            Backup(
                backupFormatVersion = BackupVersions.FORMAT,
                entrySchemaVersion = BackupVersions.ENTRY + 1,
                entryConfig = config,
            )

        assertEquals(
            emptyList<BackupDomain>(),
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
                entryConfig = EntryConfig(),
            )
        val ledger = BackupDomainRegistry.snapshot(full, BackupDomain.LEDGER)
        assertEquals(config, ledger.ledgerConfig)
        assertNull(ledger.entryConfig)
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

        // 不按版本拒收旧备份：更旧版本的记录项段照常通过。
        val oldEntry =
            Backup(
                backupFormatVersion = BackupVersions.FORMAT,
                entrySchemaVersion = 0,
                entryConfig = entryConfigWith("腰围"),
            )
        val plan = BackupDomainRegistry.plan(oldEntry)
        assertTrue("更旧的版本不是跳过理由", plan.skipped.isEmpty())
        assertNotNull(plan.allowed.entryConfig)

        // 没带记录项段的旧备份同样是合法形态。
        val noEntry = Backup(backupFormatVersion = BackupVersions.FORMAT)
        assertTrue(BackupDomainRegistry.isEmpty(noEntry))
        assertTrue(BackupDomainRegistry.plan(noEntry).skipped.isEmpty())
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
