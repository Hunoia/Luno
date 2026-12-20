package hunoia.luno.settings.notification

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.core.app.NotificationManagerCompat
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hunoia.luno.config.model.notification.NotificationDisplaySettings
import hunoia.luno.config.model.notification.NotificationKind
import hunoia.luno.config.model.notification.NotificationMode
import hunoia.luno.config.model.notification.NotificationPreset
import hunoia.luno.config.model.notification.NotificationStyle
import hunoia.luno.config.model.recognition.RecognitionOutput
import hunoia.luno.domain.tune.TuneConfig
import hunoia.luno.settings.R
import hunoia.luno.ui.component.LunoActionBar
import hunoia.luno.ui.component.LunoActionBarItem
import hunoia.luno.ui.component.page.LunoPage
import hunoia.luno.ui.component.row.LunoGroupScope
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.RowIconBadgeIconSize
import hunoia.luno.ui.theme.RowIconBadgeSize
import hunoia.luno.ui.theme.RowIconSize
import kotlinx.coroutines.launch

/**
 * 通用通知设置页（全局入口）。
 *
 * - 预设列表 / 全局预设 / 按类型引用都在这里；预设行直接进编辑页改样式。
 * - 动作执行提示是 [NotificationKind.PROMPT]，Toast 是它默认预设的呈现方式。
 */
@Composable
fun NotificationSettingsScreen(
    onBack: () -> Unit,
    onOpenPreset: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val advanced by TuneConfig.advanced.collectAsStateWithLifecycle(initialValue = TuneConfig.latestAdvanced())
    val action by TuneConfig.action.collectAsStateWithLifecycle(initialValue = TuneConfig.latestAction())
    val display = advanced.notificationDisplay
    var resumeTick by remember { mutableIntStateOf(0) }
    var showCreateSheet by remember { mutableStateOf(false) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) resumeTick++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notificationsEnabled = remember(resumeTick) {
        NotificationManagerCompat.from(context).areNotificationsEnabled()
    }
    val exactAlarmEnabled = remember(resumeTick) { canScheduleExactAlarms(context) }
    val liveUpdateSupported = Build.VERSION.SDK_INT >= 36
    val liveUpdateEnabled = remember(resumeTick) {
        liveUpdateSupported && canPostPromotedNotifications(context)
    }

    fun update(transform: (NotificationDisplaySettings) -> NotificationDisplaySettings) {
        // 基于当前配置变换，不闭包捕获组合期快照：连续点击不会用旧值覆盖上一步。
        scope.launch {
            TuneConfig.updateAdvanced { current ->
                current.copy(notificationDisplay = transform(current.notificationDisplay))
            }
        }
    }

    val globalPreset = display.effectivePreset(display.globalPresetId)
    val ruleUsage = action.recognition.rules
        .mapNotNull { rule -> (rule.output as? RecognitionOutput.Notify)?.spec?.presetId }
        .groupingBy { it }
        .eachCount()
    val nextName = stringResource(
        R.string.notification_preset_new_name,
        display.presets.count {
            it.id != NotificationDisplaySettings.DEFAULT_PRESET_ID &&
                it.id != NotificationDisplaySettings.PROMPT_PRESET_ID
        } + 1,
    )

    fun createPreset(style: NotificationStyle) {
        val id = "p${System.currentTimeMillis()}"
        val preset = NotificationPreset(
            id = id,
            name = nextName,
            style = style,
        )
        // 先落库再导航：编辑页按 id 取预设，id 还没写入时会回退默认预设，
        // 这时任何编辑都会写进默认（串档）。
        scope.launch {
            TuneConfig.updateAdvanced { current ->
                current.copy(notificationDisplay = current.notificationDisplay.addPreset(preset))
            }
            onOpenPreset(id)
        }
    }

    LunoPage(
        title = stringResource(R.string.notification_display_settings_title),
        onBack = onBack,
        dialogs = {
            if (showCreateSheet) {
                NotificationPresetCreateSheet(
                    onDismiss = { showCreateSheet = false },
                    onCreateFromForm = { form ->
                        showCreateSheet = false
                        createPreset(IslandFormTemplates.initialStyle(form))
                    },
                    onCopyGlobal = {
                        showCreateSheet = false
                        createPreset(display.effectivePreset(display.globalPresetId).style)
                    },
                )
            }
        },
        // 新建入口固定底栏（与原预设库页一致）：不随预设数量被顶到列表末尾。
        bottomBar = { hazeState ->
            LunoActionBar(hazeState) {
                LunoActionBarItem(
                    onClick = { showCreateSheet = true },
                    icon = LunoIcons.Add,
                    contentDescription = stringResource(R.string.notification_preset_library_add),
                )
            }
        },
    ) {
        column {
            section(title = stringResource(R.string.notification_preset_group)) {
                presetDropdown(
                    title = stringResource(R.string.notification_preset_global),
                    display = display,
                    selectedId = display.globalPresetId,
                    followGlobal = false,
                    onSelect = { id ->
                        if (id != null) update { it.copy(globalPresetId = id) }
                    },
                    subtitle = stringResource(
                        R.string.notification_preset_global_hint,
                        stringResource(globalPreset.style.mode.labelRes),
                        globalPreset.name,
                    ),
                )
                display.presets.forEach { preset ->
                    val accent = preset.style.accentColor?.let { Color(it) }
                        ?: MaterialTheme.colorScheme.primary
                    row(
                        title = preset.name,
                        subtitle = pluralStringResource(
                            R.plurals.notification_preset_library_usage,
                            usageCount(display, preset.id) + (ruleUsage[preset.id] ?: 0),
                            stringResource(preset.style.mode.labelRes),
                            presetLayoutSummary(preset.style),
                            usageCount(display, preset.id) + (ruleUsage[preset.id] ?: 0),
                        ),
                        leading = {
                            Box(
                                modifier = Modifier
                                    .size(RowIconBadgeSize)
                                    .clip(CircleShape)
                                    .background(accent.copy(alpha = 0.12f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                NotificationIconBadge(
                                    iconKey = preset.style.icon,
                                    iconPath = preset.style.iconPath,
                                    size = RowIconBadgeIconSize,
                                    tint = accent,
                                )
                            }
                        },
                        onClick = { onOpenPreset(preset.id) },
                    )
                }
            }
            val overrideCount = display.overriddenKinds().size
            section(
                title = stringResource(R.string.notification_display_override_group),
                subtitle = pluralStringResource(R.plurals.notification_display_override_hint, NotificationKind.entries.size, NotificationKind.entries.size),
                badgeText = if (overrideCount > 0) {
                    pluralStringResource(R.plurals.notification_display_override_badge, overrideCount, overrideCount)
                } else {
                    null
                },
            ) {
                NotificationKind.entries.forEach { kind ->
                    val assigned = display.kindPresetIds[kind]
                    val isPrompt = kind == NotificationKind.PROMPT
                    val preset = display.presetFor(kind)
                    presetDropdown(
                        title = notificationKindLabel(kind),
                        display = display,
                        selectedId = assigned,
                        followGlobal = true,
                        followLabel = stringResource(
                            if (isPrompt) {
                                R.string.notification_preset_follow_prompt
                            } else {
                                R.string.notification_preset_follow_global
                            },
                        ),
                        onSelect = { id -> update { it.assignPreset(kind, id) } },
                        subtitle = stringResource(
                            if (assigned == null) {
                                if (isPrompt) {
                                    R.string.notification_style_kind_prompt_default
                                } else {
                                    R.string.notification_style_kind_following
                                }
                            } else {
                                R.string.notification_style_kind_overridden
                            },
                            stringResource(preset.style.mode.labelRes),
                            preset.name,
                        ),
                    )
                }
            }
            section(
                title = stringResource(R.string.notification_channel_group),
                subtitle = stringResource(R.string.notification_channel_group_hint),
            ) {
                NotificationKind.entries.forEach { kind ->
                    row(
                        title = notificationKindLabel(kind),
                        trailing = {
                            Icon(
                                imageVector = LunoIcons.OpenInNew.vector,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(RowIconSize),
                            )
                        },
                        onClick = { openChannelSettings(context, kind) },
                    )
                }
            }
            val needNotifPerm = !notificationsEnabled
            val needExactAlarm = !exactAlarmEnabled
            val needLiveUpdate = liveUpdateSupported && !liveUpdateEnabled
            if (needNotifPerm || needExactAlarm || needLiveUpdate) {
                section(title = stringResource(R.string.notification_display_perm_group)) {
                    if (needNotifPerm) {
                        row(
                            title = stringResource(R.string.habit_reminder_perm_notification),
                            subtitle = stringResource(R.string.habit_reminder_perm_notification_off_hint),
                            icon = LunoIcons.NotificationsOff,
                            onClick = { openAppNotificationSettings(context) },
                        )
                    }
                    if (needExactAlarm) {
                        row(
                            title = stringResource(R.string.habit_reminder_perm_exact_alarm),
                            subtitle = stringResource(R.string.habit_reminder_perm_exact_off_hint),
                            icon = LunoIcons.Alarm,
                            onClick = { openExactAlarmSettings(context) },
                        )
                    }
                    if (needLiveUpdate) {
                        row(
                            title = stringResource(R.string.habit_reminder_perm_live_update),
                            subtitle = stringResource(R.string.habit_reminder_perm_live_off_hint),
                            icon = LunoIcons.NotificationsActive,
                            onClick = { openAppNotificationSettings(context) },
                        )
                    }
                }
            }
        }
    }
}

/** 通知类型的中文标签（主列表与样式页共用）。 */
@Composable
internal fun notificationKindLabel(kind: NotificationKind): String = stringResource(
    when (kind) {
        NotificationKind.REMINDER -> R.string.notification_display_kind_reminder
        NotificationKind.SYSTEM -> R.string.notification_display_kind_system
        NotificationKind.RECOGNITION -> R.string.notification_display_kind_recognition
        NotificationKind.PROMPT -> R.string.notification_display_kind_prompt
    },
)

/** 呈现模式的标签。 */
internal val NotificationMode.labelRes: Int
    get() = when (this) {
        NotificationMode.STANDARD -> R.string.notification_display_mode_standard
        NotificationMode.LIVE -> R.string.notification_display_mode_live
        NotificationMode.ISLAND -> R.string.notification_display_mode_island
        NotificationMode.TOAST -> R.string.notification_display_mode_toast
    }

private fun canScheduleExactAlarms(context: Context): Boolean {
    val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
    return runCatching { am.canScheduleExactAlarms() }.getOrDefault(false)
}

private fun canPostPromotedNotifications(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < 36) return false
    val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return false
    return runCatching { nm.canPostPromotedNotifications() }.getOrDefault(false)
}

private fun openAppNotificationSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
        .onFailure { openAppDetails(context) }
}

private fun openExactAlarmSettings(context: Context) {
    val intent = Intent(
        Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
        "package:${context.packageName}".toUri(),
    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
        .onFailure { openAppDetails(context) }
}

private fun openAppDetails(context: Context) {
    val intent = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        "package:${context.packageName}".toUri(),
    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
}

/**
 * 预设选择行：`followGlobal = true` 时首项是「跟随全局」（写 null），其余为预设 id。
 * 选项文案只取预设名：样式细节在预设编辑页改，不在引用处展示（单处编辑）。
 */
@Composable
private fun LunoGroupScope.presetDropdown(
    title: String,
    display: NotificationDisplaySettings,
    selectedId: String?,
    followGlobal: Boolean,
    onSelect: (String?) -> Unit,
    subtitle: String = "",
    followLabel: String? = null,
) {
    val presets = display.presets
    val firstLabel = followLabel ?: stringResource(R.string.notification_preset_follow_global)
    val options = if (followGlobal) {
        listOf(firstLabel) + presets.map { it.name }
    } else {
        presets.map { it.name }
    }
    val index = if (followGlobal) {
        if (selectedId == null) 0 else presets.indexOfFirst { it.id == selectedId } + 1
    } else {
        presets.indexOfFirst { it.id == selectedId }
    }
    dropdownRow(
        title = title,
        subtitle = subtitle,
        options = options,
        selectedIndex = index.coerceAtLeast(0),
        onSelect = { picked ->
            if (followGlobal && picked == 0) {
                onSelect(null)
            } else {
                onSelect(presets[(if (followGlobal) picked - 1 else picked).coerceIn(presets.indices)].id)
            }
        },
    )
}
