package hunoia.luno.capability.notify

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import androidx.core.app.NotificationManagerCompat
import hunoia.luno.bridge.ui.loadNotificationIcon
import hunoia.luno.bridge.ui.loadNotificationIconBitmap
import hunoia.luno.config.model.notification.NotificationActionPlace
import hunoia.luno.config.model.notification.NotificationStyle
import hunoia.luno.core.LunoLog
import hunoia.luno.core.domain.NotificationPostResult
import hunoia.luno.core.domain.NotificationSpec

/**
 * 标准 / 实时通知的 Builder 构建与投递（不含岛 / Toast / 通道 / 聚合）。
 *
 * 门面负责解析样式、通道与文案后调用这里；`wantLive` 时尝试 Android 16+ promotedOngoing，
 * 失败保持标准通知。
 */
internal class StandardNotificationBuilder(
    private val appContext: Context,
) {

    /**
     * 通知栏路径；[wantLive] 时尝试 Android 16+ promotedOngoing，失败保持标准。
     *
     * 权限在门面 `post` 入口统一检查（`areNotificationsEnabled` + POST_NOTIFICATIONS），
     * 这里再包一层 runCatching 吞掉系统拒绝；lint 不建模这两个前置条件，故显式抑制。
     */
    @SuppressLint("MissingPermission")
    fun post(
        spec: NotificationSpec,
        style: NotificationStyle,
        channelId: String,
        content: ResolvedNotificationContent,
        placeholders: Map<String, String>,
        wantLive: Boolean,
        groupKey: String?,
    ): NotificationPostResult {
        val app = appContext
        val builder =
            Notification
                .Builder(app, channelId)
                .setSmallIcon(smallIcon(spec, style))
                .setContentTitle(content.title)
                .setContentText(content.text)
                .setCategory(LunoNotifier.categoryOf(effectiveCategory(style, spec)))
                .setVisibility(LunoNotifier.visibilityOf(effectiveVisibility(style, spec)))
                .setOngoing(spec.ongoing)
                .setAutoCancel(spec.autoCancel || !spec.ongoing)
        applyShade(builder = builder, style = style, spec = spec, subText = content.subText)
        val promoted = if (wantLive) {
            promote(builder, spec, style, content.liveCriticalText, content.timeoutSeconds)
        } else {
            false
        }
        // 只有真正升舱成实时活动时才让计时器影响时间戳；标准模式残留的 live 配置不生效。
        builder.setShowWhen(style.shade.showTimestamp || (promoted && style.live.chronometer))
        if (promoted) builder.setOngoing(true)
        val progress = spec.progress
        // ProgressStyle 只在标准模式画得出来：实时 / 岛下系统会按进度卡渲染，把岛和按钮吃掉。
        if (progress != null && !promoted && progress.target > 1) {
            NotificationProgress.apply(builder, progress.count, progress.target, progress.color)
        } else {
            builder.setStyle(Notification.BigTextStyle().bigText(content.bigText))
        }
        styleActions(spec, style, builder, placeholders)
        if (style.shade.openOnClick) contentIntent(spec)?.let(builder::setContentIntent)
        // 常驻提醒的「岛超时」只作用在岛上（README 结论）：通知栏条目要留到用户处理完。
        if ((!spec.ongoing || promoted) && content.timeoutSeconds > 0) {
            builder.setTimeoutAfter(content.timeoutSeconds * 1000L)
        }
        groupKey?.let(builder::setGroup)
        val posted =
            runCatching {
                NotificationManagerCompat.from(app).notify(spec.notificationId, builder.build())
                true
            }.onFailure { LunoLog.w(LOG_TAG, "notification notify failed: kind=${spec.kind} ${it.message}") }
                .getOrDefault(false)
        return when {
            !posted -> NotificationPostResult.SKIPPED
            promoted -> NotificationPostResult.LIVE
            else -> NotificationPostResult.STANDARD
        }
    }

    /** 通知栏外观：大图标 / 颜色 / 静默 / 仅一次 / 头部小字 / 数量 / 着色 / 仅本机 / 角标图标。 */
    private fun applyShade(
        builder: Notification.Builder,
        style: NotificationStyle,
        spec: NotificationSpec,
        subText: String,
    ) {
        if (style.shade.largeIcon) {
            val path = spec.iconPath ?: style.iconPath
            loadNotificationIconBitmap(path)?.let(builder::setLargeIcon)
        }
        style.shade.color?.let(builder::setColor)
        val silent = effectiveSilent(style, spec)
        // 平台 Builder 没有 setSilent（那是 NotificationCompat 的）：静默首次投递直接
        // 清 defaults / 声音 / 震动，效果一致（通道声音已按注册表关掉的类型本来就静）。
        if (silent) {
            builder.setDefaults(0)
            builder.setSound(null, null)
            builder.setVibrate(longArrayOf())
        }
        if (style.shade.alertOnce) builder.setOnlyAlertOnce(true)
        if (subText.isNotBlank()) builder.setSubText(subText)
        if (style.shade.colorized) builder.setColorized(true)
        style.shade.number?.let { builder.setNumber(it) }
        if (style.shade.localOnly) builder.setLocalOnly(true)
        style.shade.badgeIcon?.let { builder.setBadgeIconType(LunoNotifier.badgeIconValue(it)) }
    }

    /**
     * LIVE 升舱：Android 16+ 且授予 promoted 权限才升。
     *
     * **必须先 `setOngoing(true)`**：`setRequestPromotedOngoing(true)` 要求通知是 ongoing，
     * 否则系统忽略升舱标志、静默落回标准（「设了实时仍是标准」的根因）。未授权时保持
     * 非 ongoing 标准，且绝不强行 request —— 未授权强改会被系统整条撤回。
     */
    // setRequestPromotedOngoing 是 36.1 扩展 API，常量还没进 SDK；能否用只看
    // canPostPromotedNotifications()（36+ 才有，已在下面探过），所以按 36 守卫 + 抑制。
    @SuppressLint("NewApi")
    private fun promote(
        builder: Notification.Builder,
        spec: NotificationSpec,
        style: NotificationStyle,
        shortCriticalText: String,
        timeoutSeconds: Int,
    ): Boolean {
        if (Build.VERSION.SDK_INT < 36) return false
        val manager = notificationManager()
        val granted = runCatching { manager?.canPostPromotedNotifications() == true }.getOrDefault(false)
        if (!granted) {
            LunoLog.i(LOG_TAG, "live update not granted, stay standard: kind=${spec.kind}")
            return false
        }
        builder.setOngoing(true)
        runCatching { builder.setRequestPromotedOngoing(true) }
        if (shortCriticalText.isNotBlank()) builder.setShortCriticalText(shortCriticalText)
        if (style.live.chronometer) {
            builder.setUsesChronometer(true)
            builder.setChronometerCountDown(style.live.countDown)
            builder.setWhen(
                if (style.live.countDown && timeoutSeconds > 0) {
                    System.currentTimeMillis() + timeoutSeconds * 1000L
                } else {
                    System.currentTimeMillis()
                },
            )
        }
        return true
    }

    private fun styleActions(
        spec: NotificationSpec,
        style: NotificationStyle,
        builder: Notification.Builder,
        placeholders: Map<String, String>,
    ) {
        val fallback = Icon.createWithResource(appContext, hunoia.luno.core.bridge.R.drawable.ic_notification_luno)
        NotificationActionResolver.resolve(appContext, spec, style, placeholders)
            .filter { it.place == NotificationActionPlace.ROW }
            .take(MAX_ACTIONS)
            .forEachIndexed { index, resolved ->
                val action = resolved.action
                val icon = action.iconPath?.let(::loadNotificationIcon) ?: fallback
                val pending = NotificationActionIntents.pendingIntent(appContext, spec.notificationId, index, action)
                    ?: return@forEachIndexed
                builder.addAction(Notification.Action.Builder(icon, action.title, pending).build())
            }
    }

    private fun contentIntent(spec: NotificationSpec): PendingIntent? {
        val uri = spec.contentIntentUri ?: return null
        return runCatching {
            PendingIntent.getActivity(
                appContext,
                spec.notificationId,
                Intent
                    .parseUri(uri, Intent.URI_INTENT_SCHEME)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }.getOrNull()
    }

    /** 小图标：调用方 PNG → 类型设置 PNG → Luno 单色默认（自适应 launcher 图标不作小图标）。 */
    private fun smallIcon(
        spec: NotificationSpec,
        style: NotificationStyle,
    ): Icon {
        val path = spec.iconPath ?: style.iconPath
        return loadNotificationIcon(path)
            ?: Icon.createWithResource(appContext, hunoia.luno.core.bridge.R.drawable.ic_notification_luno)
    }

    private fun notificationManager(): NotificationManager? = appContext.getSystemService(NotificationManager::class.java)

    private fun effectiveSilent(style: NotificationStyle, spec: NotificationSpec): Boolean = style.shade.silent ?: spec.silent

    private fun effectiveCategory(style: NotificationStyle, spec: NotificationSpec) = style.shade.category ?: spec.category

    private fun effectiveVisibility(style: NotificationStyle, spec: NotificationSpec) = style.shade.visibility ?: spec.visibility

    private companion object {
        const val LOG_TAG = "LunoNotifier"
        const val MAX_ACTIONS = 2
    }
}
