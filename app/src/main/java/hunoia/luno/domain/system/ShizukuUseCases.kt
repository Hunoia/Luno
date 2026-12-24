package hunoia.luno.domain.system

import hunoia.luno.facade.ShizukuFacade
import hunoia.luno.facade.ShizukuState
import hunoia.luno.shizuku.ShizukuManager
import hunoia.luno.shizuku.ShizukuStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

object ShizukuUseCases : ShizukuFacade {
    override val statusFlow: Flow<ShizukuState> = ShizukuManager.statusFlow.map { it.toState() }

    override fun currentStatus(): ShizukuState = ShizukuManager.currentStatus().toState()

    override fun updateStatus() = ShizukuManager.updateStatus()

    override suspend fun autoRequestPermissionIfNeeded(): Boolean = ShizukuManager.autoRequestPermissionIfNeeded()

    override suspend fun requestPermission(): Boolean = ShizukuManager.requestPermission()

    override suspend fun requestOrLaunch(): Boolean = ShizukuManager.requestOrLaunch()

    override suspend fun ensureWriteSecureSettings() = ShizukuManager.ensureWriteSecureSettings()

    private fun ShizukuStatus.toState(): ShizukuState = ShizukuState(
        binderAlive = binderAlive,
        permissionGranted = permissionGranted,
    )
}
