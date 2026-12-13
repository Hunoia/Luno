package hunoia.luno.config.backup

import hunoia.luno.config.model.data.Backup
import hunoia.luno.config.model.data.BackupDomain
import kotlinx.serialization.descriptors.elementNames
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 备份段表门禁（architecture §11.2 / §14.1）。
 *
 * 段表是「解码 / 写入 / 按域投影」的唯一清单，必须与 `Backup` 的内容字段严格一一对应：
 * 加字段忘登记 → 读不回来且不会写盘；登记了不存在的字段 → 门禁编译期就红。
 */
class BackupSectionsTest {
    private val metaKeys = setOf("backupFormatVersion")

    private fun contentFieldNames(): Set<String> = Backup
        .serializer()
        .descriptor
        .elementNames
        .filterNot { it in metaKeys || it.endsWith("SchemaVersion") }
        .toSet()

    @Test
    fun `every Backup content field has exactly one section`() {
        val fields = contentFieldNames()
        val keys = BackupSections.all.map { it.key }.toSet()

        assertEquals("段表缺字段或多出字段", fields, keys)
        assertEquals("段 key 必须唯一", BackupSections.all.size, keys.size)
    }

    @Test
    fun `every section belongs to a registered domain`() {
        BuiltinBackupDomains.ensure()
        BackupSections.all.forEach { section ->
            assertTrue("未注册的域：${section.domain}", BackupDomainRegistry.contains(section.domain))
            assertTrue("域 ${section.domain} 的版本号必须为正", BackupDomainRegistry.schemaVersion(section.domain) > 0)
        }
    }

    @Test
    fun `domain snapshot keeps only its own sections`() {
        BuiltinBackupDomains.ensure()
        val full =
            Backup(
                backupFormatVersion = 1,
                initialSettings = hunoia.luno.config.model.InitialSettings(),
                advancedSettings = hunoia.luno.config.model.AdvancedSettings(),
            )

        for (domain in BackupDomain.entries) {
            val snapshot = BackupDomainRegistry.snapshot(full, domain)
            for (section in BackupSections.all) {
                if (section.domain == domain) continue
                // 若该段属于别的域却出现在投影里，说明按域投影漏清了。
                check(section.readFrom(snapshot) == null) {
                    "域 $domain 的快照里混入了 ${section.key}（属于 ${section.domain}）"
                }
            }
        }

        val gesture = BackupDomainRegistry.snapshot(full, BackupDomain.GESTURE)
        assertNotNull(gesture.initialSettings)
        assertNull(gesture.advancedSettings)
    }
}
