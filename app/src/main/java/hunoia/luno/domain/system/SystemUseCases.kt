package hunoia.luno.domain.system

import android.content.Context
import hunoia.luno.config.model.alert.AlertPreset
import hunoia.luno.config.model.alert.CoverPreset
import hunoia.luno.core.effect.AlertEffectHandle
import hunoia.luno.core.effect.AlertEffectRequest
import hunoia.luno.facade.HomePermissionState
import hunoia.luno.facade.PrivilegedGrantSummary
import hunoia.luno.facade.PrivilegedPermission
import hunoia.luno.facade.PrivilegedPermissionStatus
import hunoia.luno.facade.SystemFacade
import kotlinx.coroutines.flow.Flow

object SystemUseCases : SystemFacade {
    override suspend fun setKeepAliveEnabled(
        context: Context,
        enabled: Boolean,
        onPermissionRequired: (Int) -> Unit,
    ): Boolean = KeepAliveUseCase.setEnabled(context, enabled, onPermissionRequired)

    override suspend fun enableAccessibility(context: Context): Boolean = EnableAccessibilityUseCase.enable(context, forceRebind = true)

    override suspend fun setAccessibilityEnabled(
        context: Context,
        enabled: Boolean,
    ): Boolean = SetAccessibilityEnabledUseCase.setEnabled(context, enabled)

    override fun setFloatBallEnabled(
        context: Context,
        enabled: Boolean,
    ) = FloatBallUseCase.setEnabled(context, enabled)

    override fun refreshFloatBall(context: Context) = FloatBallUseCase.refresh(context)

    override fun previewFloatBallAlert(
        context: Context,
        layerId: String?,
    ) = FloatBallUseCase.previewAlert(context, layerId)

    override fun previewFloatBallAlertPreset(
        context: Context,
        preset: AlertPreset,
        layerId: String?,
        intensityPercent: Int?,
        speedPercent: Int?,
    ) = FloatBallUseCase.previewPreset(context, preset, layerId, intensityPercent, speedPercent)

    override fun previewFloatBallCover(context: Context, preset: CoverPreset) = FloatBallUseCase.previewCover(context, preset)

    override fun playAlertEffect(
        context: Context,
        request: AlertEffectRequest,
    ): AlertEffectHandle? = FloatBallUseCase.playAlertEffect(context, request)

    override suspend fun restoreFloatBall(context: Context) = FloatBallUseCase.restoreIfEnabled(context)

    override fun isNotificationAccessGranted(context: Context): Boolean = hunoia.luno.bridge.system.NotificationAccess
        .isGranted(context)

    override val dispatchReadyFlow: kotlinx.coroutines.flow.StateFlow<Boolean>
        get() = PermissionStateUseCase.dispatchReadyFlow

    override suspend fun loadHomePermissionState(context: Context): HomePermissionState = PermissionStateUseCase.loadHomePermissionState(context)

    override fun privilegedPermissionStatus(context: Context): List<PrivilegedPermissionStatus> = PrivilegedPermissionUseCase.status(context)

    override fun privilegedPermissionIntent(
        context: Context,
        permission: PrivilegedPermission,
    ): android.content.Intent? = PrivilegedPermissionUseCase.settingsIntent(context, permission)

    override suspend fun grantPrivilegedPermission(
        context: Context,
        permission: PrivilegedPermission,
    ): Boolean = PrivilegedPermissionUseCase.grant(context, permission)

    override suspend fun grantAllPrivilegedPermissions(context: Context): PrivilegedGrantSummary = PrivilegedPermissionUseCase.grantAll(context)

    override suspend fun grantPrivilegedPermissions(
        context: Context,
        permissions: List<PrivilegedPermission>,
    ): PrivilegedGrantSummary = PrivilegedPermissionUseCase.grant(context, permissions)

    override fun fontScale(context: Context): Float = hunoia.luno.bridge.system.SystemFontScale
        .get(context)

    override fun canWriteSystemSettings(context: Context): Boolean = hunoia.luno.bridge.system.SystemFontScale
        .canWrite(context)

    override fun setFontScale(
        context: Context,
        scale: Float,
    ): Boolean = hunoia.luno.bridge.system.SystemFontScale
        .set(context, scale)

    override val hideLunoFromRecents: Flow<Boolean> = LunoRecentsUseCase.hideFromRecents

    override suspend fun setHideLunoFromRecents(hidden: Boolean) = LunoRecentsUseCase.setHidden(hidden)

    override fun applyHideLunoFromRecents(
        context: Context,
        taskId: Int,
        hidden: Boolean,
    ): Boolean = LunoRecentsUseCase.apply(context, taskId, hidden)
}
