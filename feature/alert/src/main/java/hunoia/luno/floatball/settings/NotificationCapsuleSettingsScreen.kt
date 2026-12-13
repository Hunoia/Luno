package hunoia.luno.floatball.settings.alert

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hunoia.luno.bridge.system.canDrawOverlays
import hunoia.luno.bridge.system.gotoOverlaySettings
import hunoia.luno.config.model.CapsuleGestureBehavior
import hunoia.luno.config.model.FloatBallDefaults
import hunoia.luno.config.model.FloatBallSettings
import hunoia.luno.config.model.NotificationAlertSettings
import hunoia.luno.domain.tune.TuneConfig
import hunoia.luno.facade.LocalFacades
import hunoia.luno.floatball.settings.BallCustomIconRows
import hunoia.luno.floatball.settings.BallCustomIconSheet
import hunoia.luno.floatball.settings.CapsuleColorRows
import hunoia.luno.floatball.settings.CapsuleMaxWidthRow
import hunoia.luno.floatball.settings.CapsuleOpacityRow
import hunoia.luno.floatball.settings.GestureBehaviorRow
import hunoia.luno.floatball.settings.alert.displayName
import hunoia.luno.floatball.settings.alert.selectedPreset
import hunoia.luno.floatball.settings.rememberBallIconPickerState
import hunoia.luno.floatball.settings.resetBallIcon
import hunoia.luno.ui.component.page.LunoPage
import hunoia.luno.ui.component.row.group
import hunoia.luno.ui.component.sheet.ColorPickerBottomSheet
import hunoia.luno.ui.component.sheet.toColorSpec
import hunoia.luno.ui.component.sheet.toInitialSelection
import hunoia.luno.ui.icon.LunoIcons
import kotlinx.coroutines.launch
import hunoia.luno.floatball.R as FloatBallR

/**
 * 通知胶囊设置页：显示/跟手/停留时长/队列/同屏条数/行高与黑名单。
 *
 * 与悬浮球、结果胶囊并列，只负责通知球自己的行为。
 */
@Composable
fun NotificationCapsuleSettingsScreen(
    onBack: () -> Unit,
    onNavToNotificationBlocklist: () -> Unit = {},
    onNavToAlert: () -> Unit = {},
    onNavToAlertBlocklist: () -> Unit = {},
) {
    val facades = LocalFacades.current
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val listState = rememberLazyListState()
    val actionSettings by TuneConfig.action
        .collectAsStateWithLifecycle(initialValue = TuneConfig.latestAction())
    val floatBall = actionSettings.floatBall
    val capsule = floatBall.notificationCapsule
    // 动效子树有自己的本地即显状态：从预设选择 / 预设库返回时配置流不保证回推，
    // 主页面入口的副标题（当前预设）必须跟手刷新。
    var alertState by remember { mutableStateOf(capsule.alert) }
    LifecycleResumeEffect(Unit) {
        alertState = TuneConfig.latestAction().floatBall.notificationCapsule.alert
        onPauseOrDispose { }
    }

    var localAutoHide by remember(capsule.autoHideMs) {
        mutableFloatStateOf(capsule.autoHideMs.toFloat())
    }
    var localIdleDim by remember(capsule.idleDimDelayMs) {
        mutableFloatStateOf(capsule.idleDimDelayMs.toFloat())
    }
    var localSuppressMs by remember(capsule.dismissSuppressMs) {
        mutableFloatStateOf(capsule.dismissSuppressMs.toFloat())
    }
    var localTtl by remember(floatBall.inbox.notificationTtlMs) {
        mutableFloatStateOf(floatBall.inbox.notificationTtlMs.toFloat())
    }
    var localCapacity by remember(floatBall.inbox.notificationCapacity, floatBall.inbox.capacity) {
        mutableFloatStateOf((floatBall.inbox.notificationCapacity ?: floatBall.inbox.capacity).toFloat())
    }
    var localVisibleRows by remember(capsule.visibleRows) {
        mutableFloatStateOf(capsule.visibleRows.toFloat())
    }
    var localRowHeight by remember(capsule.rowHeightDp) {
        mutableFloatStateOf(capsule.rowHeightDp.toFloat())
    }
    var localOpacity by remember(capsule.opacityPercent) {
        mutableFloatStateOf(capsule.opacityPercent.toFloat())
    }
    var localMaxWidth by remember(capsule.maxWidthDp) {
        mutableFloatStateOf(capsule.maxWidthDp.toFloat())
    }

    var overlayGranted by remember { mutableStateOf(context.canDrawOverlays()) }
    // 通知球自己的图标：未设置时仍显示通知应用图标 / 铃铛，不再继承主球。
    val iconPicker = rememberBallIconPickerState()
    var showBallColorPicker by remember { mutableStateOf(false) }
    var showBackgroundColorPicker by remember { mutableStateOf(false) }
    var notifAccessGranted by remember {
        mutableStateOf(facades.system.isNotificationAccessGranted(context))
    }

    // 授权与撤销都要跟手：撤销时服务已摘窗，需要 nudge 才能回收可见状态。
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val granted = context.canDrawOverlays()
                if (granted != overlayGranted) {
                    overlayGranted = granted
                    facades.system.refreshFloatBall(context)
                }
                val notifGranted = facades.system.isNotificationAccessGranted(context)
                if (notifGranted != notifAccessGranted) notifAccessGranted = notifGranted
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun update(transform: (FloatBallSettings) -> FloatBallSettings) {
        scope.launch {
            TuneConfig.updateAction { current ->
                current.copy(floatBall = transform(current.floatBall))
            }
        }
    }

    /** 动效子树：先改本地即显状态，再异步落盘（同屏刷新不依赖配置流回推）。 */
    fun updateAlert(transform: (NotificationAlertSettings) -> NotificationAlertSettings) {
        val next = transform(alertState)
        alertState = next
        update {
            it.copy(notificationCapsule = it.notificationCapsule.copy(alert = next))
        }
    }

    LunoPage(
        title = stringResource(FloatBallR.string.float_ball_notification_group),
        onBack = onBack,
        sheets = {
            BallCustomIconSheet(
                context = context,
                picker = iconPicker,
                current = capsule.customIcon,
                onChange = { icon ->
                    update { it.copy(notificationCapsule = it.notificationCapsule.copy(customIcon = icon)) }
                },
            )
            if (showBallColorPicker) {
                val scheme = MaterialTheme.colorScheme
                ColorPickerBottomSheet(
                    onDismissRequest = { showBallColorPicker = false },
                    onCopyColor = { hex ->
                        hunoia.luno.clipboard.ClipboardCenter.writeTextImmediate(hex, "Luno color")
                    },
                    initialSelection = capsule.ballColor.toInitialSelection(
                        scheme = scheme,
                        primaryFallback = true,
                    ),
                    onColorSelected = { selection ->
                        update {
                            it.copy(
                                notificationCapsule = it.notificationCapsule.copy(
                                    ballColor = selection.toColorSpec(scheme),
                                ),
                            )
                        }
                        showBallColorPicker = false
                    },
                )
            }
            if (showBackgroundColorPicker) {
                val scheme = MaterialTheme.colorScheme
                ColorPickerBottomSheet(
                    onDismissRequest = { showBackgroundColorPicker = false },
                    onCopyColor = { hex ->
                        hunoia.luno.clipboard.ClipboardCenter.writeTextImmediate(hex, "Luno color")
                    },
                    initialSelection = capsule.backgroundColor.toInitialSelection(
                        scheme = scheme,
                        primaryFallback = true,
                    ),
                    onColorSelected = { selection ->
                        update {
                            it.copy(
                                notificationCapsule = it.notificationCapsule.copy(
                                    backgroundColor = selection.toColorSpec(scheme),
                                ),
                            )
                        }
                        showBackgroundColorPicker = false
                    },
                )
            }
        },
    ) {
        list(state = listState) {
            lazy {
                if (!overlayGranted) {
                    item(key = "permission") {
                        group {
                            row(
                                title = stringResource(FloatBallR.string.float_ball_permission_required),
                                icon = LunoIcons.OpenInNew,
                                onClick = {
                                    context.gotoOverlaySettings()
                                    overlayGranted = context.canDrawOverlays()
                                },
                            )
                        }
                    }
                }

                if (capsule.enabled && !notifAccessGranted) {
                    item(key = "notification_access") {
                        group {
                            row(
                                title = stringResource(FloatBallR.string.float_ball_capsule_need_permission),
                                subtitle = stringResource(FloatBallR.string.float_ball_capsule_need_permission_hint),
                                icon = LunoIcons.OpenInNew,
                                onClick = {
                                    context.startActivity(
                                        Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS),
                                    )
                                },
                            )
                        }
                    }
                }

                item(key = "icon") {
                    group(title = stringResource(FloatBallR.string.float_ball_appearance)) {
                        BallCustomIconRows(
                            context = context,
                            icon = capsule.customIcon,
                            onPick = iconPicker::pick,
                            onReset = {
                                resetBallIcon(scope, capsule.customIcon) { icon ->
                                    update {
                                        it.copy(notificationCapsule = it.notificationCapsule.copy(customIcon = icon))
                                    }
                                }
                            },
                        )
                        CapsuleColorRows(
                            ballSpec = capsule.ballColor,
                            backgroundSpec = capsule.backgroundColor,
                            defaultColor = MaterialTheme.colorScheme.primary,
                            onBallClick = { showBallColorPicker = true },
                            onBackgroundClick = { showBackgroundColorPicker = true },
                        )
                        CapsuleOpacityRow(
                            percent = localOpacity,
                            onPercentChange = { value -> localOpacity = value },
                            onPercentChangeFinished = {
                                update {
                                    it.copy(
                                        notificationCapsule = it.notificationCapsule.copy(
                                            opacityPercent = localOpacity.toInt(),
                                        ),
                                    )
                                }
                            },
                        )
                        CapsuleMaxWidthRow(
                            widthDp = localMaxWidth,
                            onWidthChange = { value -> localMaxWidth = value },
                            onWidthChangeFinished = {
                                update {
                                    it.copy(
                                        notificationCapsule = it.notificationCapsule.copy(
                                            maxWidthDp = localMaxWidth.toInt(),
                                        ),
                                    )
                                }
                            },
                        )
                    }
                }

                item(key = "behavior") {
                    val suppress = capsule.dismissSuppressEnabled
                    // 抑制时长只在开关打开时出现：开关驱动条件行，段形自动算。
                    group(title = stringResource(FloatBallR.string.float_ball_notification_group)) {
                        switchRow(
                            title = stringResource(FloatBallR.string.float_ball_notification_enabled),
                            subtitle = stringResource(FloatBallR.string.float_ball_notification_enabled_subtitle),
                            checked = capsule.enabled,
                            onCheckedChange = { checked ->
                                update { it.copy(notificationCapsule = it.notificationCapsule.copy(enabled = checked)) }
                                // 开关兼服务启停：开 = 拉起，关 = nudge 重评。
                                facades.system.setFloatBallEnabled(context, checked)
                            },
                        )
                        switchRow(
                            title = stringResource(FloatBallR.string.float_ball_notification_follow_hand),
                            subtitle = stringResource(FloatBallR.string.float_ball_notification_follow_hand_subtitle),
                            checked = capsule.followHand,
                            onCheckedChange = { checked ->
                                update {
                                    it.copy(notificationCapsule = it.notificationCapsule.copy(followHand = checked))
                                }
                            },
                        )
                        switchRow(
                            title = stringResource(FloatBallR.string.float_ball_capsule_hide_system),
                            subtitle = stringResource(FloatBallR.string.float_ball_capsule_hide_system_subtitle),
                            checked = capsule.hideSystemNotification,
                            onCheckedChange = { checked ->
                                update {
                                    it.copy(
                                        notificationCapsule = it.notificationCapsule.copy(
                                            hideSystemNotification = checked,
                                        ),
                                    )
                                }
                            },
                        )
                        sliderRow(
                            value = localIdleDim,
                            onValueChange = { value -> localIdleDim = value },
                            onValueChangeFinished = {
                                update {
                                    it.copy(
                                        notificationCapsule = it.notificationCapsule.copy(
                                            idleDimDelayMs = localIdleDim.toLong(),
                                        ),
                                    )
                                }
                            },
                            text = stringResource(FloatBallR.string.float_ball_idle_dim_delay),
                            valueDisplay = { if (it <= 0f) stringResource(FloatBallR.string.float_ball_off) else "${it.toInt()} ms" },
                            valueRange = FloatBallDefaults.IdleDimDelayMsMin.toFloat()..FloatBallDefaults.IdleDimDelayMsMax.toFloat(),
                        )
                        sliderRow(
                            value = localAutoHide,
                            onValueChange = { value -> localAutoHide = value },
                            onValueChangeFinished = {
                                update {
                                    it.copy(
                                        notificationCapsule = it.notificationCapsule.copy(
                                            autoHideMs = localAutoHide.toLong(),
                                        ),
                                    )
                                }
                            },
                            text = stringResource(FloatBallR.string.float_ball_capsule_auto_hide),
                            valueDisplay = { "${(it / 1000).toInt()} s" },
                            valueRange = FloatBallDefaults.CapsuleAutoHideMsMin.toFloat()..FloatBallDefaults.CapsuleAutoHideMsMax.toFloat(),
                        )
                        sliderRow(
                            value = localTtl,
                            onValueChange = { value -> localTtl = value },
                            onValueChangeFinished = {
                                update {
                                    it.copy(inbox = it.inbox.copy(notificationTtlMs = localTtl.toLong()))
                                }
                            },
                            text = stringResource(FloatBallR.string.float_ball_notification_ttl),
                            valueDisplay = { "${(it / 1000).toInt()} s" },
                            valueRange = FloatBallDefaults.InboxNotificationTtlMsMin.toFloat()..FloatBallDefaults.InboxNotificationTtlMsMax.toFloat(),
                        )
                        sliderRow(
                            value = localCapacity,
                            onValueChange = { value -> localCapacity = value },
                            onValueChangeFinished = {
                                update {
                                    it.copy(
                                        inbox = it.inbox.copy(
                                            notificationCapacity = localCapacity.toInt(),
                                        ),
                                    )
                                }
                            },
                            text = stringResource(FloatBallR.string.float_ball_notification_capacity),
                            valueDisplay = { "${it.toInt()}" },
                            valueRange = FloatBallDefaults.InboxCapacityMin.toFloat()..FloatBallDefaults.InboxCapacityMax.toFloat(),
                        )
                        sliderRow(
                            value = localVisibleRows,
                            onValueChange = { value -> localVisibleRows = value },
                            onValueChangeFinished = {
                                update {
                                    it.copy(
                                        notificationCapsule = it.notificationCapsule.copy(
                                            visibleRows = localVisibleRows.toInt(),
                                        ),
                                    )
                                }
                            },
                            text = stringResource(FloatBallR.string.float_ball_capsule_visible_rows),
                            valueDisplay = { "${it.toInt()}" },
                            valueRange = FloatBallDefaults.CapsuleVisibleRowsMin.toFloat()..FloatBallDefaults.CapsuleVisibleRowsMax.toFloat(),
                        )
                        sliderRow(
                            value = localRowHeight,
                            onValueChange = { value -> localRowHeight = value },
                            onValueChangeFinished = {
                                update {
                                    it.copy(
                                        notificationCapsule = it.notificationCapsule.copy(
                                            rowHeightDp = localRowHeight.toInt(),
                                        ),
                                    )
                                }
                            },
                            text = stringResource(FloatBallR.string.float_ball_capsule_row_height),
                            valueDisplay = { "${it.toInt()} dp" },
                            valueRange = FloatBallDefaults.CapsuleRowHeightDpMin.toFloat()..FloatBallDefaults.CapsuleRowHeightDpMax.toFloat(),
                        )
                        switchRow(
                            title = stringResource(FloatBallR.string.float_ball_capsule_suppress_dismiss),
                            checked = suppress,
                            onCheckedChange = { checked ->
                                update {
                                    it.copy(
                                        notificationCapsule = it.notificationCapsule.copy(
                                            dismissSuppressEnabled = checked,
                                        ),
                                    )
                                }
                            },
                        )
                        if (suppress) {
                            sliderRow(
                                value = localSuppressMs,
                                onValueChange = { value -> localSuppressMs = value },
                                onValueChangeFinished = {
                                    update {
                                        it.copy(
                                            notificationCapsule = it.notificationCapsule.copy(
                                                dismissSuppressMs = localSuppressMs.toLong(),
                                            ),
                                        )
                                    }
                                },
                                text = stringResource(FloatBallR.string.float_ball_capsule_suppress_duration),
                                valueDisplay = { "${(it / 1000).toInt()} s" },
                                valueRange = FloatBallDefaults.CapsuleDismissSuppressMsMin.toFloat()..FloatBallDefaults.CapsuleDismissSuppressMsMax.toFloat(),
                            )
                        }
                        row(
                            title = stringResource(FloatBallR.string.float_ball_capsule_blocklist),
                            trailing = {
                                if (capsule.blocklist.isNotEmpty()) {
                                    Text(
                                        text = pluralStringResource(
                                            FloatBallR.plurals.float_ball_capsule_blocklist_count,
                                            capsule.blocklist.size,
                                            capsule.blocklist.size,
                                        ),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            },
                            onClick = onNavToNotificationBlocklist,
                        )
                    }
                }

                // 手势：球长按与行级手势仅在内置行为间互选；默认值 = 出厂行为（零破坏）。
                item(key = "gestures") {
                    group(title = stringResource(FloatBallR.string.float_ball_capsule_gestures)) {
                        item { shape ->
                            GestureBehaviorRow(
                                title = stringResource(FloatBallR.string.float_ball_ball_long_press),
                                current = capsule.ballLongPressBehavior,
                                options = listOf(
                                    CapsuleGestureBehavior.NONE,
                                    CapsuleGestureBehavior.CLEAR_QUEUE,
                                    CapsuleGestureBehavior.MANAGE,
                                ),
                                onSelect = { value ->
                                    update {
                                        it.copy(
                                            notificationCapsule = it.notificationCapsule.copy(
                                                ballLongPress = value,
                                            ),
                                        )
                                    }
                                },
                                shape = shape,
                            )
                        }
                        item { shape ->
                            GestureBehaviorRow(
                                title = stringResource(FloatBallR.string.float_ball_row_long_press),
                                current = capsule.rowLongPressBehavior,
                                options = listOf(
                                    CapsuleGestureBehavior.NONE,
                                    CapsuleGestureBehavior.IGNORE_ROW,
                                ),
                                onSelect = { value ->
                                    update {
                                        it.copy(
                                            notificationCapsule = it.notificationCapsule.copy(
                                                rowLongPress = value,
                                            ),
                                        )
                                    }
                                },
                                shape = shape,
                            )
                        }
                        item { shape ->
                            GestureBehaviorRow(
                                title = stringResource(FloatBallR.string.float_ball_row_swipe_away),
                                current = capsule.rowSwipeAwayBehavior,
                                options = listOf(
                                    CapsuleGestureBehavior.IGNORE_ROW,
                                    CapsuleGestureBehavior.COLLAPSE,
                                    CapsuleGestureBehavior.NONE,
                                ),
                                onSelect = { value ->
                                    update {
                                        it.copy(
                                            notificationCapsule = it.notificationCapsule.copy(
                                                rowSwipeAway = value,
                                            ),
                                        )
                                    }
                                },
                                shape = shape,
                            )
                        }
                        item { shape ->
                            GestureBehaviorRow(
                                title = stringResource(FloatBallR.string.float_ball_row_swipe_toward),
                                current = capsule.rowSwipeTowardBehavior,
                                options = listOf(
                                    CapsuleGestureBehavior.COLLAPSE,
                                    CapsuleGestureBehavior.IGNORE_ROW,
                                    CapsuleGestureBehavior.NONE,
                                ),
                                onSelect = { value ->
                                    update {
                                        it.copy(
                                            notificationCapsule = it.notificationCapsule.copy(
                                                rowSwipeToward = value,
                                            ),
                                        )
                                    }
                                },
                                shape = shape,
                            )
                        }
                    }
                }

                // 交互：拖拽删除 / 点外部收起 / 气泡堆叠 / 按应用分组（默认全开）。
                item(key = "interaction") {
                    group(title = stringResource(FloatBallR.string.float_ball_capsule_interaction)) {
                        switchRow(
                            title = stringResource(FloatBallR.string.float_ball_capsule_drag_to_dismiss),
                            subtitle = stringResource(FloatBallR.string.float_ball_capsule_drag_to_dismiss_subtitle),
                            checked = capsule.dragToDismiss,
                            onCheckedChange = { checked ->
                                update {
                                    it.copy(notificationCapsule = it.notificationCapsule.copy(dragToDismiss = checked))
                                }
                            },
                        )
                        switchRow(
                            title = stringResource(FloatBallR.string.float_ball_capsule_close_outside_tap),
                            subtitle = stringResource(FloatBallR.string.float_ball_capsule_close_outside_tap_subtitle),
                            checked = capsule.closeOnOutsideTap,
                            onCheckedChange = { checked ->
                                update {
                                    it.copy(
                                        notificationCapsule = it.notificationCapsule.copy(
                                            closeOnOutsideTap = checked,
                                        ),
                                    )
                                }
                            },
                        )
                        switchRow(
                            title = stringResource(FloatBallR.string.float_ball_capsule_group_by_app),
                            subtitle = stringResource(FloatBallR.string.float_ball_capsule_group_by_app_subtitle),
                            checked = capsule.groupByApp,
                            onCheckedChange = { checked ->
                                update {
                                    it.copy(notificationCapsule = it.notificationCapsule.copy(groupByApp = checked))
                                }
                            },
                        )
                    }
                }

                // 到达提示动效：这里只留入口（开关 / 预设 / 全局旋钮在独立页）。
                if (capsule.enabled) {
                    item(key = "alert") {
                        val selected = alertState.selectedPreset(capsule.alertLibrary)
                        group {
                            row(
                                title = stringResource(FloatBallR.string.float_ball_capsule_alert_group),
                                subtitle = when {
                                    !alertState.enabled ->
                                        stringResource(FloatBallR.string.float_ball_alert_summary_off)

                                    selected != null -> selected.displayName()

                                    alertState.presetId == null ->
                                        stringResource(FloatBallR.string.float_ball_alert_preset_none)

                                    else -> stringResource(FloatBallR.string.float_ball_alert_preset_missing)
                                },
                                onClick = onNavToAlert,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** 到达提示全局强度 / 速度滑杆（范围由 [AlertLimits] 统一给出）。 */
private val AlertIntensityRange =
    hunoia.luno.config.model.alert.AlertLimits.IntensityMin..hunoia.luno.config.model.alert.AlertLimits.IntensityMax
private val AlertSpeedRange =
    hunoia.luno.config.model.alert.AlertLimits.SpeedMin..hunoia.luno.config.model.alert.AlertLimits.SpeedMax
