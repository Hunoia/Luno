package hunoia.luno.settings.notification

import android.content.res.Resources
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import hunoia.luno.config.model.notification.NotificationPreset
import hunoia.luno.config.model.notification.NotificationStyle
import hunoia.luno.ui.component.page.EditDraftState

/** 一次占位插入请求：目标字段键 + 待插入 token。 */
internal data class TemplateInsert(
    val key: String,
    val token: String,
)

/** 编辑页当前打开的取色目标（统一一个 ColorPicker 弹层）。 */
internal sealed interface NotificationColorTarget {
    data object Accent : NotificationColorTarget

    data object Background : NotificationColorTarget

    data object Shade : NotificationColorTarget

    data object CardTitle : NotificationColorTarget

    data object CardContent : NotificationColorTarget

    data object HintBg : NotificationColorTarget

    data object ProgressReach : NotificationColorTarget

    data object ProgressUnreach : NotificationColorTarget

    data class ButtonBackground(val index: Int) : NotificationColorTarget

    data class ButtonText(val index: Int) : NotificationColorTarget
}

/** 编辑页当前打开的图标选择目标（预设图标 / 按钮槽位 / 预设动作）。 */
internal sealed interface NotificationIconTarget {
    data object Preset : NotificationIconTarget

    data class Slot(val index: Int) : NotificationIconTarget

    data class PresetAction(val index: Int) : NotificationIconTarget
}

/** 编辑页的瞬态界面状态：收在一个状态对象里，避免页面散落大量独立 remember。 */
private data class EditorUiState(
    val saving: Boolean = false,
    val pendingIconPaths: Set<String> = emptySet(),
    val templateInsert: TemplateInsert? = null,
    val colorTarget: NotificationColorTarget? = null,
    val iconTarget: NotificationIconTarget? = null,
    val showDeleteConfirm: Boolean = false,
    val previewField: IslandPreviewField? = null,
    val previewCollapsed: Boolean = false,
    val lastAdjustField: IslandPreviewField? = null,
    val formId: IslandFormId,
    val testPayload: NotificationTestPayload,
    val showTrialSheet: Boolean = false,
    val trialResult: String? = null,
    val trialSending: Boolean = false,
)

/**
 * 通知预设编辑页的唯一状态持有者（architecture §8.4）。
 *
 * 页面级状态（草稿、弹层目标、占位插入、折叠分区、预览选中）全部收在这里；
 * 分区行收集仍在页面 `section { }` 内联作用域里读取，保证状态变化会让页面重新收集行。
 */
@Stable
internal class NotificationPresetEditorState(
    val presetId: String,
    val draftState: EditDraftState<NotificationPreset>,
    private val resources: Resources,
) {
    val draft: NotificationPreset get() = draftState.draft
    val style: NotificationStyle get() = draftState.draft.style
    val initial: NotificationPreset get() = draftState.initial
    val dirty: Boolean get() = draftState.dirty

    private var ui by mutableStateOf(
        IslandFormTemplates.detect(draftState.initial.style).let { form ->
            EditorUiState(
                formId = form,
                testPayload = NotificationTestPayload.forForm(form, resources),
            )
        },
    )

    var saving: Boolean
        get() = ui.saving
        set(value) {
            ui = ui.copy(saving = value)
        }

    var pendingIconPaths: Set<String>
        get() = ui.pendingIconPaths
        set(value) {
            ui = ui.copy(pendingIconPaths = value)
        }

    var templateInsert: TemplateInsert?
        get() = ui.templateInsert
        set(value) {
            ui = ui.copy(templateInsert = value)
        }

    var colorTarget: NotificationColorTarget?
        get() = ui.colorTarget
        set(value) {
            ui = ui.copy(colorTarget = value)
        }

    var iconTarget: NotificationIconTarget?
        get() = ui.iconTarget
        set(value) {
            ui = ui.copy(iconTarget = value)
        }

    var showDeleteConfirm: Boolean
        get() = ui.showDeleteConfirm
        set(value) {
            ui = ui.copy(showDeleteConfirm = value)
        }

    var previewField: IslandPreviewField?
        get() = ui.previewField
        set(value) {
            ui = ui.copy(previewField = value)
        }

    var previewCollapsed: Boolean
        get() = ui.previewCollapsed
        set(value) {
            ui = ui.copy(previewCollapsed = value)
        }

    var lastAdjustField: IslandPreviewField?
        get() = ui.lastAdjustField
        set(value) {
            ui = ui.copy(lastAdjustField = value)
        }

    var formId: IslandFormId
        get() = ui.formId
        set(value) {
            ui = ui.copy(formId = value)
        }

    var testPayload: NotificationTestPayload
        get() = ui.testPayload
        set(value) {
            ui = ui.copy(testPayload = value)
        }

    var showTrialSheet: Boolean
        get() = ui.showTrialSheet
        set(value) {
            ui = ui.copy(showTrialSheet = value)
        }

    var trialResult: String?
        get() = ui.trialResult
        set(value) {
            ui = ui.copy(trialResult = value)
        }

    var trialSending: Boolean
        get() = ui.trialSending
        set(value) {
            ui = ui.copy(trialSending = value)
        }

    /** 切换岛形态：只重置结构字段，保留已填内容；自由组合不覆盖任何字段。 */
    fun selectForm(id: IslandFormId) {
        if (id == formId) return
        formId = id
        if (id != IslandFormId.Custom) {
            write { IslandFormTemplates.apply(id, it) }
        }
        // 只补齐该形态预览必需的调用参数，不覆盖用户已填的文案 / 占位。
        val sample = NotificationTestPayload.forForm(id, resources)
        testPayload = when (id) {
            IslandFormId.Action -> testPayload.copy(
                actions = testPayload.actions.ifEmpty { sample.actions },
            )

            IslandFormId.HintAction -> testPayload.copy(
                actions = testPayload.actions.filter { it.title.isNotBlank() }.take(1).ifEmpty {
                    sample.actions.take(1)
                },
            )

            IslandFormId.Progress -> testPayload.copy(
                progressEnabled = true,
                progressTarget = testPayload.progressTarget.coerceAtLeast(1),
            )

            IslandFormId.Info, IslandFormId.Custom -> testPayload
        }
    }

    fun updatePayload(transform: (NotificationTestPayload) -> NotificationTestPayload) {
        testPayload = transform(testPayload)
    }

    fun write(transform: (NotificationStyle) -> NotificationStyle) {
        if (!saving) draftState.update { it.copy(style = transform(it.style)) }
    }

    fun rename(name: String) {
        if (!saving) draftState.update { it.copy(name = name) }
    }

    fun resetPresetIcon() {
        write { it.copy(icon = null, iconPath = null) }
    }

    fun insertRequest(key: String): String? = templateInsert?.takeIf { it.key == key }?.token

    fun requestInsert(key: String, token: String) {
        templateInsert = TemplateInsert(key, token)
    }

    fun consumeInsert() {
        templateInsert = null
    }

    /** 取色弹层的初始颜色。 */
    fun colorFor(target: NotificationColorTarget): Int? = when (target) {
        NotificationColorTarget.Accent -> style.accentColor
        NotificationColorTarget.Background -> style.backgroundColor
        NotificationColorTarget.Shade -> style.shade.color
        NotificationColorTarget.CardTitle -> style.island.card.titleColor
        NotificationColorTarget.CardContent -> style.island.card.contentColor
        NotificationColorTarget.HintBg -> style.island.card.hintBgColor
        NotificationColorTarget.ProgressReach -> style.island.progress.reachColor
        NotificationColorTarget.ProgressUnreach -> style.island.progress.unreachColor
        is NotificationColorTarget.ButtonBackground -> style.actionSlots()[target.index].backgroundColor
        is NotificationColorTarget.ButtonText -> style.actionSlots()[target.index].textColor
    }

    /** 应用取色结果（颜色弹层确认后调用）。 */
    fun applyColor(target: NotificationColorTarget, argb: Int) {
        write { current ->
            when (target) {
                NotificationColorTarget.Accent -> current.copy(accentColor = argb)

                NotificationColorTarget.Background -> current.copy(backgroundColor = argb)

                NotificationColorTarget.Shade -> current.copy(shade = current.shade.copy(color = argb))

                NotificationColorTarget.CardTitle ->
                    current.copy(island = current.island.copy(card = current.island.card.copy(titleColor = argb)))

                NotificationColorTarget.CardContent ->
                    current.copy(island = current.island.copy(card = current.island.card.copy(contentColor = argb)))

                NotificationColorTarget.HintBg ->
                    current.copy(island = current.island.copy(card = current.island.card.copy(hintBgColor = argb)))

                NotificationColorTarget.ProgressReach ->
                    current.copy(
                        island = current.island.copy(
                            progress = current.island.progress.copy(reachColor = argb),
                        ),
                    )

                NotificationColorTarget.ProgressUnreach ->
                    current.copy(
                        island = current.island.copy(
                            progress = current.island.progress.copy(unreachColor = argb),
                        ),
                    )

                is NotificationColorTarget.ButtonBackground ->
                    current.withSlot(target.index) { it.copy(backgroundColor = argb) }

                is NotificationColorTarget.ButtonText ->
                    current.withSlot(target.index) { it.copy(textColor = argb) }
            }
        }
    }
}
