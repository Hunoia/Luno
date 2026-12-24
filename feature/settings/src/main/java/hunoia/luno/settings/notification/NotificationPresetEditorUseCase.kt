package hunoia.luno.settings.notification

import android.content.Context
import android.content.Intent
import hunoia.luno.actions.icon.IconPalette
import hunoia.luno.capability.notify.LunoNotifier
import hunoia.luno.config.model.notification.NotificationMode
import hunoia.luno.config.model.notification.NotificationPreset
import hunoia.luno.config.model.notification.NotificationStyle
import hunoia.luno.config.model.recognition.RecognitionOutput
import hunoia.luno.core.AppContext
import hunoia.luno.core.common.LocalImageFiles
import hunoia.luno.core.domain.NotificationPostResult
import hunoia.luno.domain.tune.TuneConfig
import hunoia.luno.ui.component.IconRasterizer
import hunoia.luno.ui.icon.IconPacks
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 通知预设编辑页的副作用（保存 / 复制 / 删除 / 图标落盘 / 试发）。
 *
 * 页面只持有状态与事件；跨域写入（advanced + action recognition 规则）收在这里，
 * 避免和 Compose 组合逻辑缠在一起。
 */
internal object NotificationPresetEditorUseCase {

    /** 试发 / 切桌面后等通知投递的间隔：等桌面切换动画完成，岛才会浮出。 */
    const val TEST_AWAY_DELAY_MS = 1000L

    /**
     * 试发前回桌面。
     *
     * 直接发 HOME intent 切走前台；应用在前台时 SystemUI 不建岛，回桌面后岛才浮出。
     * 必须在主线程 + activity context 调用（后台线程发 startActivity 会被系统拒）。
     */
    fun goHome(context: Context) {
        runCatching {
            context.startActivity(
                Intent(Intent.ACTION_MAIN)
                    .addCategory(Intent.CATEGORY_HOME)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }

    /**
     * 试发：以「调用方」身份用可自定义参数构造 [hunoia.luno.core.domain.NotificationSpec]，
     * 经 [LunoNotifier] 走真实回退链；岛 / 胶囊要先切桌面才浮出。
     */
    fun sendTrial(
        context: Context,
        style: NotificationStyle,
        payload: NotificationTestPayload,
        onResult: (NotificationPostResult?) -> Unit = {},
    ) {
        val app = context.applicationContext
        val away = style.mode != NotificationMode.STANDARD
        if (away) goHome(context)
        val scope = AppContext.applicationScope
        if (scope == null) {
            onResult(null)
            return
        }
        scope.launch {
            if (away) delay(TEST_AWAY_DELAY_MS)
            val result = runCatching {
                LunoNotifier.get(app).post(NotificationTestCaller.buildSpec(style, payload))
            }.getOrNull()
            withContext(Dispatchers.Main) { onResult(result) }
        }
    }

    suspend fun savePreset(presetId: String, target: NotificationPreset) {
        TuneConfig.updateAdvanced { currentSettings ->
            val display = currentSettings.notificationDisplay
            val presets = if (display.preset(presetId) != null) {
                display.presets.map { if (it.id == presetId) target else it }
            } else {
                display.presets + target
            }
            currentSettings.copy(notificationDisplay = display.copy(presets = presets))
        }
    }

    /** 另存为副本：完整复制当前草稿样式，已有引用不动；返回新预设 id。 */
    suspend fun duplicatePreset(
        presetId: String,
        draft: NotificationPreset,
        initialName: String,
        copyName: String,
    ): String {
        val id = "p${System.currentTimeMillis()}"
        val source = draft.copy(name = draft.name.trim().ifEmpty { initialName })
        TuneConfig.updateAdvanced { current ->
            val display = current.notificationDisplay
            val withSource = display.copy(
                presets = display.presets.map { if (it.id == presetId) source else it },
            )
            current.copy(
                notificationDisplay = withSource.duplicatePreset(presetId, id, copyName),
            )
        }
        return id
    }

    suspend fun deletePreset(presetId: String) {
        TuneConfig.updateAdvanced { current ->
            current.copy(
                notificationDisplay = current.notificationDisplay.deletePreset(presetId),
            )
        }
        // 规则引用跨域存在 ActionSettings 里：删预设时一起清成「跟随识别类型」，
        // 否则规则会留下悬空 id（读时虽能兜底，但使用数 / 删除确认都会失真）。
        TuneConfig.updateAction { current ->
            val recognition = current.recognition
            current.copy(
                recognition = recognition.copy(
                    rules = recognition.rules.map { rule ->
                        val output = rule.output
                        if (output is RecognitionOutput.Notify && output.spec.presetId == presetId) {
                            rule.copy(output = RecognitionOutput.Notify(output.spec.copy(presetId = null)))
                        } else {
                            rule
                        }
                    },
                ),
            )
        }
    }

    /** 图标选择结果落盘，返回 PNG 路径；失败返回 null。 */
    suspend fun saveIcon(context: Context, key: String): String? = withContext(Dispatchers.IO) {
        val bitmap = IconPalette.byKey(key)
            ?.let { IconRasterizer.vector(IconPacks.current(it)) }
            ?: IconRasterizer.text(key)
        LocalImageFiles.saveBitmap(context, "notification_icon", bitmap, key, stableName = false)
    }

    suspend fun deleteIcons(paths: Set<String>) {
        if (paths.isEmpty()) return
        withContext(Dispatchers.IO) {
            paths.forEach { LocalImageFiles.delete(it) }
        }
    }
}
