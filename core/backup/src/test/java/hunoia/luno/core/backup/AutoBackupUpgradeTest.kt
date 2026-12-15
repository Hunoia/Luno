package hunoia.luno.core.backup

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 更新快照判定回归：
 * - 旧数据 `lastSeenVersionCode == 0` 不能被启动兜底静默播种掉；
 * - 同版本覆盖安装必须由 `MY_PACKAGE_REPLACED` 广播强制触发；
 * - 广播与启动兜底并发时只触发一次。
 */
class AutoBackupUpgradeTest {
    private val none = AutoBackupUpgrade.Decision.NONE

    @Test
    fun `fresh install seeds version without backup`() {
        assertEquals(
            AutoBackupUpgrade.Decision(recordVersion = true, runBackup = false),
            AutoBackupUpgrade.decide(
                seenVersionCode = 0L,
                currentVersionCode = 10700L,
                hasTree = false,
                backupOnUpgrade = true,
                force = false,
                alreadyHandled = false,
            ),
        )
    }

    @Test
    fun `legacy upgrade with tree triggers backup instead of seeding`() {
        assertEquals(
            AutoBackupUpgrade.Decision(recordVersion = true, runBackup = true),
            AutoBackupUpgrade.decide(
                seenVersionCode = 0L,
                currentVersionCode = 10700L,
                hasTree = true,
                backupOnUpgrade = true,
                force = false,
                alreadyHandled = false,
            ),
        )
    }

    @Test
    fun `normal version bump triggers backup`() {
        assertEquals(
            AutoBackupUpgrade.Decision(recordVersion = true, runBackup = true),
            AutoBackupUpgrade.decide(
                seenVersionCode = 10600L,
                currentVersionCode = 10700L,
                hasTree = true,
                backupOnUpgrade = true,
                force = false,
                alreadyHandled = false,
            ),
        )
    }

    @Test
    fun `same version startup fallback is a no-op`() {
        assertEquals(
            none,
            AutoBackupUpgrade.decide(
                seenVersionCode = 10700L,
                currentVersionCode = 10700L,
                hasTree = true,
                backupOnUpgrade = true,
                force = false,
                alreadyHandled = false,
            ),
        )
    }

    @Test
    fun `same version package replaced broadcast forces backup`() {
        assertEquals(
            AutoBackupUpgrade.Decision(recordVersion = true, runBackup = true),
            AutoBackupUpgrade.decide(
                seenVersionCode = 10700L,
                currentVersionCode = 10700L,
                hasTree = true,
                backupOnUpgrade = true,
                force = true,
                alreadyHandled = false,
            ),
        )
    }

    @Test
    fun `already handled version does not trigger twice`() {
        assertEquals(
            none,
            AutoBackupUpgrade.decide(
                seenVersionCode = 10700L,
                currentVersionCode = 10700L,
                hasTree = true,
                backupOnUpgrade = true,
                force = true,
                alreadyHandled = true,
            ),
        )
    }

    @Test
    fun `backup disabled or missing tree still records version`() {
        val disabled =
            AutoBackupUpgrade.decide(
                seenVersionCode = 10600L,
                currentVersionCode = 10700L,
                hasTree = true,
                backupOnUpgrade = false,
                force = false,
                alreadyHandled = false,
            )
        assertEquals(AutoBackupUpgrade.Decision(recordVersion = true, runBackup = false), disabled)

        val noTree =
            AutoBackupUpgrade.decide(
                seenVersionCode = 10600L,
                currentVersionCode = 10700L,
                hasTree = false,
                backupOnUpgrade = true,
                force = false,
                alreadyHandled = false,
            )
        assertEquals(AutoBackupUpgrade.Decision(recordVersion = true, runBackup = false), noTree)
    }
}
