package hunoia.luno.core.backup

import hunoia.luno.config.model.InitialSettings
import hunoia.luno.config.model.data.Backup
import hunoia.luno.config.model.data.BackupDomain
import hunoia.luno.config.model.data.BackupVersions
import hunoia.luno.config.model.records.Entry
import hunoia.luno.config.model.records.EntryConfig
import hunoia.luno.config.model.records.EntryForm
import hunoia.luno.config.model.records.EntryTarget
import hunoia.luno.config.model.records.LedgerConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 恢复时选域：检查结果只列实际存在的域，并标出可否恢复。 */
class RestoreInspectionTest {
    private fun ensure() = BuiltinBackupDomains.ensure()

    private fun entryConfig() = EntryConfig(
        entries =
        listOf(
            Entry(id = "m1", name = "体重", form = EntryForm.COUNT, target = EntryTarget.LOG_ONLY),
        ),
    )

    @Test
    fun `inspect lists only present domains and marks them restorable`() {
        ensure()
        val backup =
            Backup(
                backupFormatVersion = BackupVersions.FORMAT,
                gestureSchemaVersion = BackupVersions.GESTURE,
                ledgerSchemaVersion = BackupVersions.LEDGER,
                initialSettings = InitialSettings(),
                ledgerConfig = LedgerConfig(),
            )
        val inspection = BackupOperator.inspectDecoded(DecodedBackup(backup, emptySet()))

        assertNull(inspection.failure)
        assertEquals(
            listOf(BackupDomain.GESTURE, BackupDomain.LEDGER),
            inspection.domains.map { it.domain },
        )
        assertTrue(inspection.domains.all { it.restorable })
        assertTrue(inspection.domains.any { it.restorable })
    }

    @Test
    fun `inspect marks a too-new domain as not restorable`() {
        ensure()
        val backup =
            Backup(
                backupFormatVersion = BackupVersions.FORMAT,
                gestureSchemaVersion = BackupVersions.GESTURE,
                entrySchemaVersion = BackupVersions.ENTRY + 1,
                initialSettings = InitialSettings(),
                entryConfig = entryConfig(),
            )
        val inspection = BackupOperator.inspectDecoded(DecodedBackup(backup, emptySet()))

        val entry = inspection.domains.first { it.domain == BackupDomain.ENTRY }
        assertFalse(entry.restorable)
        assertEquals(RestoreSkipReason.VersionTooNew, entry.skipReason)
        assertTrue(inspection.domains.first { it.domain == BackupDomain.GESTURE }.restorable)
    }

    @Test
    fun `inspect lists an unreadable single-section domain as not restorable`() {
        ensure()
        val backup = Backup(backupFormatVersion = BackupVersions.FORMAT, initialSettings = InitialSettings())
        val inspection =
            BackupOperator.inspectDecoded(
                DecodedBackup(backup, unreadableDomains = setOf(BackupDomain.NOTES)),
            )
        assertNull(inspection.failure)
        val notes = inspection.domains.first { it.domain == BackupDomain.NOTES }
        assertFalse(notes.restorable)
        assertEquals(RestoreSkipReason.Unreadable, notes.skipReason)
    }

    @Test
    fun `inspect reports empty backup as failure`() {
        ensure()
        val inspection =
            BackupOperator.inspectDecoded(
                DecodedBackup(Backup(backupFormatVersion = BackupVersions.FORMAT), emptySet()),
            )
        assertTrue(inspection.isFailure)
        assertEquals(RestorePrecheckFailure.EmptyBackup, inspection.failure)
        assertFalse(inspection.domains.any { it.restorable })
    }

    @Test
    fun `snapshotOf domains keeps only selected domains`() {
        ensure()
        val full =
            Backup(
                backupFormatVersion = BackupVersions.FORMAT,
                gestureSchemaVersion = BackupVersions.GESTURE,
                ledgerSchemaVersion = BackupVersions.LEDGER,
                initialSettings = InitialSettings(),
                ledgerConfig = LedgerConfig(),
            )
        val scoped = BackupSections.snapshotOf(setOf(BackupDomain.LEDGER), full)
        assertNull("未勾选的域必须被裁掉", scoped.initialSettings)
        assertNotNull("勾选的域保留", scoped.ledgerConfig)
    }
}
