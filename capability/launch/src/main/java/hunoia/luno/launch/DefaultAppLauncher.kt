package hunoia.luno.launch

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import hunoia.luno.bridge.launcher.ShortcutQuery
import hunoia.luno.bridge.system.queryIntentActivitiesCompat
import hunoia.luno.capability.launch.R
import hunoia.luno.config.model.AdvancedSettings
import hunoia.luno.config.model.OpenAppOrUrlData
import hunoia.luno.config.model.OpenUrlQueryParameter
import hunoia.luno.config.model.miniWindowSettings
import hunoia.luno.core.LOG_TAG
import hunoia.luno.core.domain.ActionFailure
import hunoia.luno.core.domain.ActionResult
import hunoia.luno.core.domain.AppLauncher
import hunoia.luno.core.domain.LaunchSpec
import hunoia.luno.core.domain.QueryParam
import hunoia.luno.quickaccess.launch.Launcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import hunoia.luno.bridge.ui.showActionToast as showToast
import hunoia.luno.core.LunoLog as Log

/**
 * `AppLauncher` 的默认实现（`:capability:launch`）。
 *
 * 装配参数都是调用方持有的能力：
 * - [advancedSettings]：小窗设置来源（配置快照，只读）；
 * - [unfreezePackage]：请求解冻被禁用应用（无障碍/Shizuku 侧实现，`:app` 提供）。
 *
 * 统计经 [LaunchCapability] 注入的 `LaunchTelemetry` 落库，本类不碰配置写入。
 */
class DefaultAppLauncher(
    private val context: Context,
    private val advancedSettings: () -> AdvancedSettings,
    private val unfreezePackage: suspend (String) -> Boolean,
) : AppLauncher {
    override suspend fun launch(spec: LaunchSpec): Boolean {
        if (!ensureEnabled(spec.packageName)) return false
        val launched =
            Launcher.launchApp(
                context = context,
                packageName = spec.packageName,
                className = spec.className,
                miniWindow = spec.miniWindow,
                miniWindowSettings = advancedSettings().miniWindowSettings(),
                intentAction = spec.intentAction,
                data = spec.data,
                extras = spec.extras,
                userId = spec.userId,
                anchor = spec.anchor,
                // app.launch 的小窗 = 「小窗打开应用」：打开目标为小窗，不动已有小窗。
                // 互换只归「小窗当前应用」（app.popup，见 launchInPopup）。
                swapExisting = false,
            )
        if (launched) LaunchCapability.recordLaunch(spec.packageName)
        return launched
    }

    /** 应用被禁用时先解冻再启动；解冻失败弹提示并返回 false。 */
    private suspend fun ensureEnabled(packageName: String): Boolean {
        // suspend 是厂商冻结：enablePackage 清的是 enabled 位，对它无效。必须显式拒绝，
        // 否则会「解冻成功 → 启动失败」且没有任何提示。
        if (DisabledApps.isSuspended(packageName)) {
            showToast(R.string.app_suspended_cannot_enable)
            return false
        }
        if (!DisabledApps.isDisabled(packageName)) return true
        if (!unfreezePackage(packageName)) {
            showToast(R.string.enable_disabled_app_failed)
            return false
        }
        DisabledApps.markEnabled(packageName)
        DisabledApps.invalidateLauncherCache()
        return true
    }

    override suspend fun launchShortcut(dataJson: String): Boolean {
        val shortcut =
            runCatching {
                hunoia.luno.core.domain.JsonSerializer
                    .decodeFromString<ShortcutIntents>(dataJson)
            }.getOrNull() ?: return false
        if (!ensureEnabled(shortcut.packageName)) return false
        // 旧落库数据可能只存了 component（快捷方式定义后来才补 action/data），
        // 直接启动就会报“参数无效”。启动前按当前安装包刷新一次定义。
        // 动态导入的入口没有公开 intent，intents 为空时不必白跑一次 XML 查询。
        val freshIntents =
            if (shortcut.intents.isEmpty()) {
                emptyList()
            } else {
                withContext(Dispatchers.IO) {
                    ShortcutQuery
                        .findShortcut(
                            context,
                            shortcut.packageName,
                            shortcut.shortcutId.orEmpty(),
                        )?.intents
                        .orEmpty()
                }
            }
        val intentUris = freshIntents.ifEmpty { shortcut.intents }
        if (freshIntents.isNotEmpty() && freshIntents != shortcut.intents) {
            Log.i(
                LOG_TAG,
                "shortcut intents refreshed pkg=${shortcut.packageName} id=${shortcut.shortcutId} " +
                    "stored=${shortcut.intents.size} fresh=${freshIntents.size}",
            )
        }
        val launched =
            Launcher.launchShortcutWithFallback(
                context = context,
                packageName = shortcut.packageName,
                shortcutId = shortcut.shortcutId,
                intentUris = intentUris,
                label = "",
                userSerial = shortcut.userSerial,
            )
        if (launched) LaunchCapability.recordLaunch(shortcut.packageName)
        return launched
    }

    override suspend fun launchInPopup(
        packageName: String,
        anchor: Pair<Int, Int>?,
    ): ActionResult {
        if (packageName.isBlank()) return ActionResult.Failed(ActionFailure.ExecutionFailed)
        val intent =
            Intent().apply {
                setPackage(packageName)
                setAction(Intent.ACTION_MAIN)
                addCategory(Intent.CATEGORY_LAUNCHER)
            }
        // MATCH_ALL 是 PMS 重查询（几十 ms 级），别占手势收尾的主线程。
        val resolveInfo =
            withContext(Dispatchers.IO) {
                context.packageManager
                    .queryIntentActivitiesCompat(intent, PackageManager.MATCH_ALL)
                    .firstOrNull()
            }
        val className = resolveInfo?.activityInfo?.name
        if (className.isNullOrEmpty()) return ActionResult.Failed(ActionFailure.ExecutionFailed)
        val userId = Launcher.currentUserIdForPackage(context, packageName)
        val launched =
            Launcher.launchAppInPopup(
                context = context,
                packageName = packageName,
                className = className,
                miniWindowSettings = advancedSettings().miniWindowSettings(),
                userId = userId,
                anchor = anchor,
            )
        return if (launched) ActionResult.Success() else ActionResult.Failed(ActionFailure.ExecutionFailed)
    }

    override suspend fun launchMiniWindow(
        packageName: String,
        anchor: Pair<Int, Int>?,
    ): ActionResult {
        if (packageName.isBlank()) return ActionResult.Failed(ActionFailure.ExecutionFailed)
        val userId = Launcher.currentUserIdForPackage(context, packageName)
        val launched =
            Launcher.launchMiniWindow(
                context = context,
                packageName = packageName,
                miniFreeform = advancedSettings().miniWindowSettings().miniFreeform,
                userId = userId,
                anchor = anchor,
            )
        return if (launched) ActionResult.Success() else ActionResult.Failed(ActionFailure.ExecutionFailed)
    }

    override suspend fun openUrl(
        url: String,
        miniWindow: Boolean,
        queryParameters: List<QueryParam>,
        anchor: Pair<Int, Int>?,
    ): Boolean = Launcher.launchUrl(
        context = context,
        data =
        OpenAppOrUrlData(
            type = OpenAppOrUrlData.TYPE_URL,
            url = url,
            miniWindow = miniWindow,
            queryParameters =
            queryParameters.map {
                OpenUrlQueryParameter(name = it.name, value = it.value, enabled = it.enabled)
            },
        ),
        miniWindowSettings = advancedSettings().miniWindowSettings(),
        anchor = anchor,
    )

    override suspend fun openAppDetails(
        packageName: String,
        userId: Int,
    ): ActionResult = if (Launcher.openAppDetails(context, packageName, userId)) {
        ActionResult.Success()
    } else {
        ActionResult.Failed(ActionFailure.ExecutionFailed)
    }
}

/**
 * 落库的快捷方式 JSON 里启动只需要 `intents`；`ignoreUnknownKeys` 让查询侧模型
 * （带 icon 字段）与这里解耦，不必把带 Bitmap 的模型挪进契约层。
 */
@kotlinx.serialization.Serializable
private data class ShortcutIntents(
    val packageName: String = "",
    val shortcutId: String? = null,
    /** 动态导入入口的资料空间；-1 = 主用户（旧落库 JSON 的默认值）。 */
    val userSerial: Long = -1L,
    val intents: List<String> = emptyList(),
)
