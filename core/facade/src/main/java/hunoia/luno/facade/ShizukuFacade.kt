package hunoia.luno.facade

import kotlinx.coroutines.flow.Flow

/** Shizuku 连接态快照（门面 DTO，不暴露 `:core:bridge` 的运行时类型）。 */
data class ShizukuState(
    val binderAlive: Boolean = false,
    val permissionGranted: Boolean = false,
) {
    val isReady: Boolean get() = binderAlive && permissionGranted
}

/**
 * Shizuku 状态与授权门面：页面 / 状态持有者只经这里读状态与发起授权，
 * 不直接依赖 `hunoia.luno.shizuku.ShizukuManager` 实现。
 */
interface ShizukuFacade {
    val statusFlow: Flow<ShizukuState>

    fun currentStatus(): ShizukuState

    fun updateStatus()

    suspend fun autoRequestPermissionIfNeeded(): Boolean

    suspend fun requestPermission(): Boolean

    suspend fun requestOrLaunch(): Boolean

    suspend fun ensureWriteSecureSettings()
}
