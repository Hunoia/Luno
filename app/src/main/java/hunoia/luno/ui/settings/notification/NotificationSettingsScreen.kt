package hunoia.luno.ui.settings.notification

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hunoia.luno.R
import hunoia.luno.bridge.ui.showActionToast
import hunoia.luno.config.model.NotificationDisplaySettings
import hunoia.luno.config.model.NotificationKind
import hunoia.luno.config.model.NotificationMode
import hunoia.luno.core.AppContext
import hunoia.luno.domain.tune.TuneConfig
import hunoia.luno.gridpanel.reminder.habit.HabitReminderNotifier
import hunoia.luno.ui.component.page.LunoPage
import hunoia.luno.ui.component.row.LunoGroupScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 通用通知设置页（全局入口）。
 *
 * - 预设库 / 全局预设 / 按类型引用都在这里；样式细节只在预设编辑页改。
 * - 动作提示是 [NotificationKind.PROMPT]，Toast 是它默认预设的呈现方式。
 * - 「发送测试通知」走真实发布链路（含绕过事务）；非标准模式下发完切桌面看岛效果。
 */
/**
 * 切到桌面后再发通知的间隔：等桌面切换动画完成，岛才会浮出。
 * 首帧浮出判定发生在**投递瞬间**——应用在前台时 SystemUI 连胶囊都不给（2026-12 真机验证），
 * 且投递时桌面切换必须已结束；1s 足够 HOME 动画（约 300-500ms）完成。
 */
internal const val TEST_AWAY_DELAY_MS = 1000L

/** 进度类通知点击后的自动移除延时（秒）；0 = 不移除。 */
private val PROGRESS_DISMISS_OPTIONS = NotificationDisplaySettings.PROGRESS_DISMISS_SECONDS_OPTIONS

@Composable
fun NotificationSettingsScreen(
    onBack: () -> Unit,
    onOpenPresets: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val advanced by TuneConfig.advanced.collectAsStateWithLifecycle(initialValue = TuneConfig.latestAdvanced())
    val display = advanced.notificationDisplay
    var resumeTick by remember { mutableIntStateOf(0) }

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

    // 测试通知复用习惯提醒链路（与待办提醒同样带按钮）；非标准模式发完切最近任务看岛。
    val testMode = display.styleFor(NotificationKind.HABIT).mode
    val globalPreset = display.effectivePreset(display.globalPresetId)
    var kindGroupExpanded by rememberSaveable { mutableStateOf(display.kindPresetIds.isNotEmpty()) }

    // 测试通知发前先切走：应用在前台时 SystemUI 不建岛，首帧浮出判定在投递瞬间。
    // goHome 必须在主线程 + activity context（后台线程发 HOME 会被系统拒；applicationContext
    // 在「隐藏 Luno 后台」下是受限后台启动，切不出去）——用户点击回调即主线程，直接先切走。
    // delay + showTest 挂进程级 scope：回桌面后 task/Activity 销毁不取消（前台服务保活），
    // 岛照常浮出；且发布用 applicationContext，不依赖 Activity 存活。
    fun sendTestNotification(progress: Boolean) {
        val app = context.applicationContext
        val away = testMode != NotificationMode.STANDARD
        if (away) goHome(context)
        AppContext.applicationScope?.launch {
            if (away) delay(TEST_AWAY_DELAY_MS)
            HabitReminderNotifier.showTest(app, progress = progress)
        }
    }

    // 测试动作提示：走非页面链路 showActionToast（PROMPT 类型预设呈现），与通知测试分开。
    // 这条链路只服务动作执行等非页面操作提示（见 showActionToast），页面操作恒系统 Toast、
    // 不经此设置，故这里用 showActionToast 才测得到设置的效果。
    fun sendTestToast() {
        val app = context.applicationContext
        val toastMode = display.styleFor(NotificationKind.PROMPT).mode
        val away = toastMode != NotificationMode.STANDARD
        if (away) goHome(context)
        AppContext.applicationScope?.launch {
            if (away) delay(TEST_AWAY_DELAY_MS)
            showActionToast(R.string.notification_display_test_toast_sent)
        }
    }

    LunoPage(
        title = stringResource(R.string.notification_display_settings_title),
        onBack = onBack,
    ) {
        column {
            section(
                title = stringResource(R.string.notification_preset_group),
                subtitle = stringResource(R.string.notification_preset_group_hint),
            ) {
                row(
                    title = stringResource(R.string.notification_preset_library_entry),
                    subtitle = stringResource(
                        R.string.notification_preset_library_entry_hint,
                        display.presets.size,
                    ),
                    onClick = onOpenPresets,
                )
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
            }
            val overrideCount = display.kindPresetIds.size
            section(
                title = stringResource(R.string.notification_display_override_group),
                subtitle = stringResource(R.string.notification_display_override_hint, NotificationKind.entries.size),
                badgeText = if (overrideCount > 0) {
                    stringResource(R.string.notification_display_override_badge, overrideCount)
                } else {
                    null
                },
                collapsible = true,
                expanded = kindGroupExpanded,
                onToggle = { kindGroupExpanded = !kindGroupExpanded },
            ) {
                NotificationKind.entries.forEach { kind ->
                    val assigned = display.kindPresetIds[kind]
                    val preset = display.effectivePreset(assigned ?: display.globalPresetId)
                    presetDropdown(
                        title = notificationKindLabel(kind),
                        display = display,
                        selectedId = assigned,
                        followGlobal = true,
                        onSelect = { id -> update { it.assignPreset(kind, id) } },
                        subtitle = stringResource(
                            if (assigned == null) {
                                R.string.notification_style_kind_following
                            } else {
                                R.string.notification_style_kind_overridden
                            },
                            stringResource(preset.style.mode.labelRes),
                            preset.name,
                        ),
                    )
                }
            }
            section(title = stringResource(R.string.notification_display_progress_group)) {
                dropdownRow(
                    title = stringResource(R.string.notification_display_progress_dismiss),
                    subtitle = stringResource(R.string.notification_display_progress_dismiss_hint),
                    options = PROGRESS_DISMISS_OPTIONS.map {
                        if (it == 0) {
                            stringResource(R.string.notification_display_progress_dismiss_none)
                        } else {
                            stringResource(R.string.notification_display_progress_dismiss_value, it)
                        }
                    },
                    selectedIndex = PROGRESS_DISMISS_OPTIONS
                        .indexOf(display.progressDismissSeconds).coerceAtLeast(0),
                    onSelect = { index ->
                        update { it.copy(progressDismissSeconds = PROGRESS_DISMISS_OPTIONS[index]) }
                    },
                )
            }
            section(title = stringResource(R.string.notification_display_test_group)) {
                row(
                    title = stringResource(R.string.notification_display_test_send),
                    subtitle = stringResource(R.string.notification_display_test_send_hint),
                    onClick = { sendTestNotification(progress = false) },
                )
                row(
                    title = stringResource(R.string.notification_display_test_progress),
                    subtitle = stringResource(R.string.notification_display_test_progress_hint),
                    onClick = { sendTestNotification(progress = true) },
                )
                row(
                    title = stringResource(R.string.notification_display_test_toast),
                    subtitle = stringResource(R.string.notification_display_test_toast_hint),
                    onClick = { sendTestToast() },
                )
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
                            onClick = { openAppNotificationSettings(context) },
                        )
                    }
                    if (needExactAlarm) {
                        row(
                            title = stringResource(R.string.habit_reminder_perm_exact_alarm),
                            subtitle = stringResource(R.string.habit_reminder_perm_exact_off_hint),
                            onClick = { openExactAlarmSettings(context) },
                        )
                    }
                    if (needLiveUpdate) {
                        row(
                            title = stringResource(R.string.habit_reminder_perm_live_update),
                            subtitle = stringResource(R.string.habit_reminder_perm_live_off_hint),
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
        NotificationKind.HABIT -> R.string.notification_display_kind_habit
        NotificationKind.TODO -> R.string.notification_display_kind_todo
        NotificationKind.BACKUP -> R.string.notification_display_kind_backup
        NotificationKind.RECOGNITION -> R.string.notification_display_kind_recognition
        NotificationKind.TREND -> R.string.notification_display_kind_trend
        NotificationKind.INCIDENT -> R.string.notification_display_kind_incident
        NotificationKind.PROMPT -> R.string.notification_display_kind_toast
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
    if (Build.VERSION.SDK_INT < 31) return true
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
    if (Build.VERSION.SDK_INT < 31) return
    val intent = Intent(
        Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
        Uri.parse("package:${context.packageName}"),
    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
        .onFailure { openAppDetails(context) }
}

private fun openAppDetails(context: Context) {
    val intent = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.parse("package:${context.packageName}"),
    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
}

/**
 * 发完测试通知后回桌面。
 *
 * 直接发 HOME intent 切走前台；应用在前台时 SystemUI 不建岛，回桌面后岛才浮出。
 * 必须在主线程 + activity context 调用（后台线程发 startActivity 会被系统拒）。
 */
internal fun goHome(context: Context) {
    runCatching {
        context.startActivity(
            Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_HOME)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}

/**
 * 预设选择行：`followGlobal = true` 时首项是「跟随全局」（写 null），其余为预设 id。
 * 选项文案只取预设名：样式细节在预设库编辑，不在引用处展示（单处编辑）。
 */
@Composable
private fun LunoGroupScope.presetDropdown(
    title: String,
    display: NotificationDisplaySettings,
    selectedId: String?,
    followGlobal: Boolean,
    onSelect: (String?) -> Unit,
    subtitle: String = "",
) {
    val presets = display.presets
    val options = if (followGlobal) {
        listOf(stringResource(R.string.notification_preset_follow_global)) + presets.map { it.name }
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
