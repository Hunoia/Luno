package hunoia.luno.gesture.settings.visibility

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import hunoia.luno.config.model.VisibilityCapsule
import hunoia.luno.core.domain.ActionLibraryEntry
import hunoia.luno.ui.component.actions.actionText
import hunoia.luno.ui.component.feedback.LunoIconButton
import hunoia.luno.ui.component.row.group
import hunoia.luno.ui.component.sheet.LunoSheet
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.PageGutter
import hunoia.luno.ui.theme.SheetContentTopPadding
import hunoia.luno.gesture.R as GestureR

/**
 * 场景胶囊编辑 sheet：启用 / 文案 / 点击动作。
 *
 * 文案单行（结果胶囊行只展示一行），支持 `{app}` / `{screen}`；启用后文案必填，
 * 由调用方在保存按钮上做同样的校验。点击动作可空，为空时点胶囊行收起胶囊。
 */
@Composable
internal fun VisibilityCapsuleSheet(
    title: String,
    capsule: VisibilityCapsule?,
    actionLibraryEntries: List<ActionLibraryEntry>,
    onChange: (VisibilityCapsule?) -> Unit,
    onPickClickAction: () -> Unit,
    onDismissRequest: () -> Unit,
) {
    LunoSheet(onDismissRequest = onDismissRequest, title = title) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = SheetContentTopPadding, bottom = PageGutter),
        ) {
            group {
                switchRow(
                    title = stringResource(GestureR.string.button_visibility_capsule_enabled),
                    checked = capsule != null,
                    onCheckedChange = { checked ->
                        onChange(if (checked) VisibilityCapsule() else null)
                    },
                )
                if (capsule != null) {
                    inputRow(
                        label = stringResource(GestureR.string.button_visibility_capsule_text),
                        value = capsule.text,
                        onValueChange = { value -> onChange(capsule.copy(text = value)) },
                        placeholder = stringResource(GestureR.string.button_visibility_capsule_text_hint),
                        subtitle = if (capsule.text.isBlank()) {
                            stringResource(GestureR.string.button_visibility_capsule_text_required)
                        } else {
                            stringResource(GestureR.string.button_visibility_capsule_text_hint)
                        },
                        isError = capsule.text.isBlank(),
                        singleLine = true,
                    )
                    val clickAction = capsule.clickAction
                    val clickLabel = if (clickAction != null) {
                        actionText(
                            clickAction,
                            emptyIfNone = false,
                            actionLibraryEntries = actionLibraryEntries,
                        )
                    } else {
                        stringResource(GestureR.string.button_visibility_capsule_click_none)
                    }
                    val clearButton: (@Composable () -> Unit)? = if (clickAction != null) {
                        {
                            LunoIconButton(
                                icon = LunoIcons.Close,
                                contentDescription = stringResource(
                                    GestureR.string.button_visibility_capsule_click_clear,
                                ),
                                tint = MaterialTheme.colorScheme.error,
                                onClick = { onChange(capsule.copy(clickAction = null)) },
                            )
                        }
                    } else {
                        null
                    }
                    row(
                        title = stringResource(GestureR.string.button_visibility_capsule_click_action),
                        subtitle = clickLabel,
                        onClick = onPickClickAction,
                        trailing = clearButton,
                    )
                }
            }
        }
    }
}
