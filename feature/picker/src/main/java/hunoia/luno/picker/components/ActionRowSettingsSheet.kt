package hunoia.luno.picker.components

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hunoia.luno.core.domain.StoredAction
import hunoia.luno.domain.gesture.GestureConfig
import hunoia.luno.picker.R
import hunoia.luno.picker.components.rowsettings.ActionRowSettingsRegistry
import hunoia.luno.picker.components.rowsettings.RowSettingsEditorScope
import hunoia.luno.ui.component.PressIconButton
import hunoia.luno.ui.component.sheet.LunoSheet
import hunoia.luno.ui.theme.ListSpacing
import hunoia.luno.ui.theme.PageGutter
import hunoia.luno.ui.theme.SheetContentTopPadding
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray

/** 参数改在动作选择页行尾「设置」Sheet 里配的动作类型。 */
val RowSettingsActionTypeIds: Set<String> = ActionRowSettingsRegistry.typeIds

/** 行副标题：展示当前生效值；未注册的动作返回空串。 */
fun rowSettingsSubtitle(action: StoredAction, context: Context): String = ActionRowSettingsRegistry.byTypeId(action.typeId)
    ?.subtitle(action.params, context)
    .orEmpty()

/** 当前参数下是否还有可配项（决定行尾齿轮是否显示）。 */
fun rowSettingsHasSettings(action: StoredAction): Boolean = ActionRowSettingsRegistry.byTypeId(action.typeId)?.hasSettings?.invoke(action.params) == true

/**
 * 行尾设置 Sheet：描述符驱动，不再按 typeId 写中心分支。
 *
 * - 底部 Sheet；整个内容只有一个 `verticalScroll`。
 * - 字段草稿是一份 `JsonObject`：改哪个键写哪个键，确认时由描述符规范化。
 * - 校验、标题、副标题、编辑器全部来自 [ActionRowSettingsRegistry]。
 */
@Composable
fun ActionRowSettingsSheet(
    action: StoredAction,
    onDismiss: () -> Unit,
    onConfirm: (StoredAction) -> Unit,
) {
    val descriptor = ActionRowSettingsRegistry.byTypeId(action.typeId) ?: return
    val context = LocalContext.current
    var draft by remember(action) { mutableStateOf(action.params) }
    val buttons by GestureConfig.buttons.collectAsStateWithLifecycle(initialValue = GestureConfig.latestButtons())
    val scrollState = rememberScrollState()

    val scope = RowSettingsEditorScope(
        typeId = action.typeId,
        draft = draft,
        buttons = buttons,
        context = context,
        setStr = { key, value -> draft = JsonObject(draft + (key to JsonPrimitive(value))) },
        setBool = { key, value -> draft = JsonObject(draft + (key to JsonPrimitive(value))) },
        setInt = { key, value -> draft = JsonObject(draft + (key to JsonPrimitive(value))) },
        setLong = { key, value -> draft = JsonObject(draft + (key to JsonPrimitive(value))) },
        setStringArray = { key, values ->
            draft = JsonObject(
                draft + (
                    key to buildJsonArray { values.forEach { add(JsonPrimitive(it)) } }
                    ),
            )
        },
        setParams = { params ->
            draft = JsonObject(draft + params.mapValues { (_, value) -> JsonPrimitive(value) })
        },
    )

    LunoSheet(
        onDismissRequest = onDismiss,
        title = stringResource(descriptor.titleRes),
        actions = {
            PressIconButton(onClick = { draft = descriptor.resetDraft(action.params) }) {
                Icon(
                    imageVector = Icons.Default.Restore,
                    contentDescription = stringResource(R.string.row_settings_reset),
                )
            }
            PressIconButton(
                onClick = {
                    onConfirm(action.copy(params = descriptor.canonicalize(draft)))
                    onDismiss()
                },
                enabled = descriptor.isValid(draft),
            ) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = stringResource(hunoia.luno.design.R.string.confirm),
                )
            }
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(scrollState)
                .padding(top = SheetContentTopPadding, bottom = PageGutter),
            verticalArrangement = Arrangement.spacedBy(ListSpacing),
        ) {
            // 编辑器自己带左右留白：分组标题走 LunoGroup 的 PageGutter，卡片/滑块自己加，
            // 避免外层再套一层 padding 造成双重缩进。
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(ListSpacing),
            ) {
                descriptor.editor(scope)
            }
        }
    }
}
