package hunoia.luno.settings.notification

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import hunoia.luno.config.model.notification.NotificationKind
import hunoia.luno.settings.R
import hunoia.luno.ui.component.PressButton
import hunoia.luno.ui.component.PressTextButton
import hunoia.luno.ui.component.row.group
import hunoia.luno.ui.component.sheet.LunoSheet
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.CardInnerSpacing
import hunoia.luno.ui.theme.ListSpacing
import hunoia.luno.ui.theme.NotificationPreviewHeaderIconSize
import hunoia.luno.ui.theme.PageGutter
import hunoia.luno.ui.theme.SheetContentTopPadding
import hunoia.luno.ui.theme.SmallShape

/**
 * 试发参数弹层：把「测试」当成一次真实调用方，所有参数都可改。
 *
 * 参数只在当前编辑会话有效；顶部的可视化预览直接使用这里的值渲染。
 */
@Composable
internal fun NotificationTrialSheet(
    state: NotificationPresetEditorState,
    onDismiss: () -> Unit,
    onSend: () -> Unit,
) {
    val payload = state.testPayload
    LunoSheet(
        onDismissRequest = onDismiss,
        title = stringResource(R.string.notification_trial_sheet_title),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(top = SheetContentTopPadding, bottom = PageGutter),
            verticalArrangement = Arrangement.spacedBy(ListSpacing),
        ) {
            Text(
                text = stringResource(R.string.notification_trial_sheet_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            group(title = stringResource(R.string.notification_trial_group_content)) {
                dropdownRow(
                    title = stringResource(R.string.notification_trial_kind),
                    options = NotificationKind.entries.map { notificationKindLabel(it) },
                    selectedIndex = NotificationKind.entries.indexOf(payload.kind).coerceAtLeast(0),
                    onSelect = { index ->
                        state.updatePayload { it.copy(kind = NotificationKind.entries[index]) }
                    },
                )
                inputRow(
                    label = stringResource(R.string.notification_trial_title),
                    value = payload.title,
                    onValueChange = { value -> state.updatePayload { it.copy(title = value) } },
                    singleLine = true,
                )
                inputRow(
                    label = stringResource(R.string.notification_trial_text),
                    value = payload.text,
                    onValueChange = { value -> state.updatePayload { it.copy(text = value) } },
                    singleLine = false,
                )
                inputRow(
                    label = stringResource(R.string.notification_trial_capsule),
                    value = payload.capsule,
                    onValueChange = { value -> state.updatePayload { it.copy(capsule = value) } },
                    singleLine = true,
                )
                inputRow(
                    label = stringResource(R.string.notification_trial_big_text),
                    value = payload.bigText,
                    onValueChange = { value -> state.updatePayload { it.copy(bigText = value) } },
                    singleLine = false,
                )
            }

            if (payload.placeholders.isNotEmpty()) {
                group(title = stringResource(R.string.notification_trial_placeholders)) {
                    payload.placeholders.forEachIndexed { index, placeholder ->
                        inputRow(
                            label = stringResource(R.string.notification_trial_placeholder_key),
                            value = placeholder.key,
                            onValueChange = { value ->
                                state.updatePayload { current ->
                                    current.copy(
                                        placeholders = current.placeholders.mapIndexed { i, item ->
                                            if (i == index) item.copy(key = value) else item
                                        },
                                    )
                                }
                            },
                            singleLine = true,
                        )
                        inputRow(
                            label = stringResource(R.string.notification_trial_placeholder_value),
                            value = placeholder.value,
                            onValueChange = { value ->
                                state.updatePayload { current ->
                                    current.copy(
                                        placeholders = current.placeholders.mapIndexed { i, item ->
                                            if (i == index) item.copy(value = value) else item
                                        },
                                    )
                                }
                            },
                            singleLine = true,
                        )
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(CardInnerSpacing)) {
                PressTextButton(
                    onClick = {
                        state.updatePayload {
                            it.copy(placeholders = it.placeholders + TestPlaceholder("", ""))
                        }
                    },
                ) {
                    Text(stringResource(R.string.notification_trial_placeholder_add))
                }
                if (payload.placeholders.isNotEmpty()) {
                    PressTextButton(
                        onClick = {
                            state.updatePayload {
                                it.copy(placeholders = it.placeholders.dropLast(1))
                            }
                        },
                    ) {
                        Text(stringResource(R.string.notification_trial_placeholder_remove))
                    }
                }
            }

            group(title = stringResource(R.string.notification_trial_group_state)) {
                switchRow(
                    title = stringResource(R.string.notification_trial_ongoing),
                    checked = payload.ongoing,
                    onCheckedChange = { checked -> state.updatePayload { it.copy(ongoing = checked) } },
                )
                switchRow(
                    title = stringResource(R.string.notification_trial_progress),
                    checked = payload.progressEnabled,
                    onCheckedChange = { checked ->
                        state.updatePayload { it.copy(progressEnabled = checked) }
                    },
                )
                if (payload.progressEnabled) {
                    inputRow(
                        label = stringResource(R.string.notification_trial_progress_count),
                        value = payload.progressCount.toString(),
                        onValueChange = { value ->
                            value.toIntOrNull()?.let { count ->
                                state.updatePayload { it.copy(progressCount = count.coerceAtLeast(0)) }
                            }
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    )
                    inputRow(
                        label = stringResource(R.string.notification_trial_progress_target),
                        value = payload.progressTarget.toString(),
                        onValueChange = { value ->
                            value.toIntOrNull()?.let { target ->
                                state.updatePayload { it.copy(progressTarget = target.coerceAtLeast(1)) }
                            }
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    )
                }
                inputRow(
                    label = stringResource(R.string.notification_trial_timeout),
                    value = payload.timeoutSeconds.toString(),
                    onValueChange = { value ->
                        value.toIntOrNull()?.let { seconds ->
                            state.updatePayload { it.copy(timeoutSeconds = seconds.coerceAtLeast(0)) }
                        }
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                switchRow(
                    title = stringResource(R.string.notification_trial_silent),
                    checked = payload.silent,
                    onCheckedChange = { checked -> state.updatePayload { it.copy(silent = checked) } },
                )
            }

            group(title = stringResource(R.string.notification_trial_actions)) {
                repeat(2) { index ->
                    val action = payload.actions.getOrNull(index) ?: TestAction("")
                    inputRow(
                        label = stringResource(R.string.notification_trial_action_title, index + 1),
                        value = action.title,
                        onValueChange = { value ->
                            state.updatePayload { current ->
                                val actions = List(2) { i ->
                                    current.actions.getOrNull(i) ?: TestAction("")
                                }.toMutableList()
                                actions[index] = actions[index].copy(title = value)
                                current.copy(actions = actions)
                            }
                        },
                        singleLine = true,
                    )
                    dropdownRow(
                        title = stringResource(R.string.notification_trial_action_behavior),
                        options = listOf(
                            stringResource(R.string.notification_trial_action_dismiss),
                            stringResource(R.string.notification_trial_action_collapse),
                        ),
                        selectedIndex = action.behavior.ordinal,
                        onSelect = { selected ->
                            state.updatePayload { current ->
                                val actions = List(2) { i ->
                                    current.actions.getOrNull(i) ?: TestAction("")
                                }.toMutableList()
                                actions[index] = actions[index].copy(
                                    behavior = TestActionBehavior.entries[selected],
                                )
                                current.copy(actions = actions)
                            }
                        },
                    )
                }
            }

            group(title = stringResource(R.string.notification_trial_group_share)) {
                switchRow(
                    title = stringResource(R.string.notification_trial_share),
                    checked = payload.shareEnabled,
                    onCheckedChange = { checked -> state.updatePayload { it.copy(shareEnabled = checked) } },
                )
                if (payload.shareEnabled) {
                    inputRow(
                        label = stringResource(R.string.notification_trial_share_title),
                        value = payload.shareTitle,
                        onValueChange = { value -> state.updatePayload { it.copy(shareTitle = value) } },
                        singleLine = true,
                    )
                    inputRow(
                        label = stringResource(R.string.notification_trial_share_content),
                        value = payload.shareContent,
                        onValueChange = { value -> state.updatePayload { it.copy(shareContent = value) } },
                        singleLine = true,
                    )
                    inputRow(
                        label = stringResource(R.string.notification_trial_share_text),
                        value = payload.shareText,
                        onValueChange = { value -> state.updatePayload { it.copy(shareText = value) } },
                        singleLine = true,
                    )
                }
            }

            state.trialResult?.let { result ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(SmallShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f))
                        .padding(CardInnerSpacing),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(CardInnerSpacing),
                ) {
                    Icon(
                        imageVector = LunoIcons.CheckCircle.vector,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(NotificationPreviewHeaderIconSize),
                    )
                    Text(
                        text = stringResource(R.string.notification_trial_result, result),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            PressButton(
                onClick = onSend,
                modifier = Modifier.fillMaxWidth(),
                enabled = !state.trialSending,
            ) {
                Icon(
                    imageVector = LunoIcons.NotificationsActive.vector,
                    contentDescription = null,
                    modifier = Modifier.size(NotificationPreviewHeaderIconSize),
                )
                Text(
                    modifier = Modifier.padding(start = CardInnerSpacing),
                    text = if (state.trialSending) {
                        stringResource(R.string.notification_trial_sending)
                    } else {
                        stringResource(R.string.notification_preset_trial)
                    },
                )
            }
        }
    }
}
