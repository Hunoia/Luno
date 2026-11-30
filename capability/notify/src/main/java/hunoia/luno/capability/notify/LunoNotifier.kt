package hunoia.luno.capability.notify

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.os.Build
import androidx.core.app.NotificationManagerCompat
import hunoia.luno.config.ConfigProvider
import hunoia.luno.config.model.NotificationChannelImportance
import hunoia.luno.config.model.NotificationDisplaySettings
import hunoia.luno.config.model.NotificationKind
import hunoia.luno.config.model.NotificationMode
import hunoia.luno.config.model.NotificationStyle
import hunoia.luno.core.LOG_TAG
import hunoia.luno.core.LunoLog
import hunoia.luno.core.domain.IslandActionSpec
import hunoia.luno.core.domain.IslandIntentKind
import hunoia.luno.core.domain.IslandNotificationSpec
import hunoia.luno.core.domain.IslandPublishResult
import hunoia.luno.core.domain.NotificationCategory
import hunoia.luno.core.domain.NotificationChannelSpec
import hunoia.luno.core.domain.NotificationPostResult
import hunoia.luno.core.domain.NotificationSpec
import hunoia.luno.core.domain.NotificationTemplate
import hunoia.luno.core.domain.NotificationVisibility
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 通知投递的**唯一入口**：所有业务通知都经这里发，调用方只交内容与行为。
 *
 * 门面负责（调用方不要再各写一份）：
 * - 读通用通知设置（全局 + 按 [NotificationKind] 覆盖），套标题 / 正文 / 胶囊模板；
 * - 胶囊截断（按类型的 `capsuleMaxChars`）；
 * - 幂等建通道（重要级 / 声音 / 震动只对新建通道生效，见 README）；
 * - 回退链：岛 → 实时 → 标准（[NotificationDeliveryPlan]），每次降级都记日志；
 * - 小图标：调用方级 PNG → 类型设置图标 → Luno 单色默认。
 *
 * 有意**不**负责：常驻语义、动作、点击 Intent、强调色、进度 —— 这些是业务语义，
 * 由调用方在 [NotificationSpec] 里给。门面按 kind 写业务分支是反模式。
 *
 * 进程内单例：多个调用方共享同一个 presenter / 发布器，避免各自实例化。
 * 调用方需在后台线程 / 协程中调用（岛发布含 ~220ms 阻塞校验窗口）。
 */
class LunoNotifier private constructor(context: Context) {

    private val appContext = context.applicationContext
    private val presenter = DefaultNotificationPresenter(appContext)

    /** 投递一条通知；返回实际落地的呈现方式。 */
    suspend fun post(spec: NotificationSpec): NotificationPostResult = withContext(Dispatchers.IO) {
        val app = appContext
        if (!notificationsAllowed(app)) {
            LunoLog.w(LOG_TAG, "notification skipped (disabled or no permission): kind=${spec.kind} id=${spec.notificationId}")
            return@withContext NotificationPostResult.SKIPPED
        }
        val style = spec.style ?: spec.kind?.let { loadStyle(it) } ?: NotificationStyle()
        val placeholders = spec.content.placeholders
        val title = NotificationTemplate.render(style.titleTemplate, spec.content.title, placeholders)
        val text = NotificationTemplate.render(style.textTemplate, spec.content.text, placeholders)
        val capsule =
            NotificationTemplate.capsule(
                style.capsuleTemplate,
                spec.content.capsuleText,
                text,
                style.capsuleMaxChars,
                placeholders,
            )
        val bigText = if (style.textTemplate.isNotBlank()) text else spec.content.bigText ?: text
        ensureChannel(spec, style)
        val mode = spec.modeOverride ?: style.mode
        LunoLog.i(
            LOG_TAG,
            "notification post: kind=${spec.kind} id=${spec.notificationId} mode=$mode " +
                "ongoing=${spec.ongoing} silence=${spec.silent} sdk=${Build.VERSION.SDK_INT}",
        )
        deliver(spec, style, mode, title, text, bigText, capsule)
    }

    /** 撤掉通知；少数 HyperOS 版本会被岛自愈贴回，补一次。 */
    fun cancel(notificationId: Int) {
        val manager = notificationManager() ?: return
        manager.cancel(notificationId)
        if (isActive(notificationId)) manager.cancel(notificationId)
    }

    /** 该 id 当前是否有活动通知。 */
    fun isActive(notificationId: Int): Boolean = runCatching {
        notificationManager()?.activeNotifications?.any { it.id == notificationId } == true
    }.getOrDefault(false)

    /** 焦点鉴权预热（应用启动时按设置是否用到岛调用一次）。 */
    suspend fun warmupIsland(channelId: String) {
        presenter.prewarmIslandAuth(channelId)
    }

    /** 幂等建通道（预热 / 测试等「还没发过通知」的场景用）。 */
    suspend fun ensureChannel(
        channel: NotificationChannelSpec,
        kind: NotificationKind?,
    ) {
        ensureChannel(channel, kind?.let { loadStyle(it) } ?: NotificationStyle(), kind)
    }

    fun probeIslandCapability() = presenter.probeIslandCapability()

    /** 通道悬浮探测（只作诊断，不参与决策）。 */
    fun canChannelFloat(channelId: String): Boolean = presenter.canChannelFloat(channelId)

    private suspend fun deliver(
        spec: NotificationSpec,
        style: NotificationStyle,
        mode: NotificationMode,
        title: String,
        text: String,
        bigText: String,
        capsule: String,
    ): NotificationPostResult {
        for (step in NotificationDeliveryPlan.steps(mode)) {
            when (step) {
                NotificationPostResult.ISLAND -> {
                    val result = presenter.publishIsland(islandSpec(spec, style, title, text, capsule))
                    if (result == IslandPublishResult.Posted) return NotificationPostResult.ISLAND
                    LunoLog.w(LOG_TAG, "island not posted (kind=${spec.kind} id=${spec.notificationId}): $result → fallback")
                }

                NotificationPostResult.LIVE -> {
                    val result = postStandard(spec, style, title, text, bigText, capsule, wantLive = true)
                    if (result.delivered) return result
                }

                NotificationPostResult.STANDARD -> {
                    val result = postStandard(spec, style, title, text, bigText, capsule, wantLive = false)
                    if (result.delivered) return result
                }

                NotificationPostResult.SKIPPED -> Unit
            }
        }
        return NotificationPostResult.SKIPPED
    }

    private fun islandSpec(
        spec: NotificationSpec,
        style: NotificationStyle,
        title: String,
        text: String,
        capsule: String,
    ): IslandNotificationSpec {
        val island = style.island
        val timeout = resolveTimeoutSeconds(spec, style)
        val islandOngoing = spec.islandOngoing ?: spec.ongoing
        // 一次性通知（ongoing=false）在 HyperOS 上只会渲染成小胶囊，展开指令被忽略，
        // 所以这里强制关掉自动展开，避免出现「开关开了但没反应」。
        val autoExpand = (spec.autoExpandOverride ?: island.autoExpand) && islandOngoing
        return IslandNotificationSpec(
            channelId = spec.channel.id,
            notificationId = spec.notificationId,
            title = title,
            text = text,
            capsuleText = capsule,
            iconPath = spec.iconPath ?: style.iconPath,
            autoExpand = autoExpand,
            expandedSeconds = spec.expandedSecondsOverride ?: island.expandSeconds,
            outerGlow = island.outerGlow,
            showInShade = island.keepShadeNotification,
            share = if (island.dragShare) spec.share else null,
            blockWindowMs = island.disconnectMs,
            timeoutSeconds = timeout,
            layout = island.layout,
            card = island.card,
            progressPercent = spec.progress
                ?.takeIf { it.target > 1 }
                ?.let { progress -> (progress.count * 100 / progress.target).coerceIn(0, 100) },
            progress = island.progress,
            ongoing = islandOngoing,
            accentColor = style.accentColor ?: spec.accentColor,
            contentIntentUri = spec.contentIntentUri,
            actions = spec.actions,
        )
    }

    /**
     * 通知栏路径；[wantLive] 时尝试 Android 16+ promotedOngoing，失败保持标准。
     *
     * 权限在 [post] 入口统一检查（`areNotificationsEnabled` + POST_NOTIFICATIONS），
     * 这里再包一层 runCatching 吞掉系统拒绝；lint 不建模这两个前置条件，故显式抑制。
     */
    @SuppressLint("MissingPermission")
    private fun postStandard(
        spec: NotificationSpec,
        style: NotificationStyle,
        title: String,
        text: String,
        bigText: String,
        capsule: String,
        wantLive: Boolean,
    ): NotificationPostResult {
        val app = appContext
        val builder =
            Notification
                .Builder(app, spec.channel.id)
                .setSmallIcon(smallIcon(spec, style))
                .setContentTitle(title)
                .setContentText(text)
                .setCategory(categoryOf(spec.category))
                .setVisibility(visibilityOf(spec.visibility))
                .setShowWhen(spec.showWhen)
                .setOnlyAlertOnce(spec.silent)
                .setOngoing(spec.ongoing)
                .setAutoCancel(spec.autoCancel || !spec.ongoing)
        val promoted = if (wantLive) promote(builder, spec, capsule) else false
        if (promoted) builder.setOngoing(true)
        val progress = spec.progress
        // ProgressStyle 只在标准模式画得出来：实时 / 岛下系统会按进度卡渲染，把岛和按钮吃掉。
        if (progress != null && !promoted && progress.target > 1) {
            NotificationProgress.apply(builder, progress.count, progress.target, progress.color)
        } else {
            builder.setStyle(Notification.BigTextStyle().bigText(bigText))
        }
        styleActions(spec, builder)
        contentIntent(spec)?.let(builder::setContentIntent)
        val timeout = resolveTimeoutSeconds(spec, style)
        // 常驻提醒的「岛超时」只作用在岛上（README 结论）：通知栏条目要留到用户处理完。
        if ((!spec.ongoing || promoted) && timeout > 0) builder.setTimeoutAfter(timeout * 1000L)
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
        capsule: String,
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
        builder.setShortCriticalText(capsule)
        return true
    }

    private fun styleActions(
        spec: NotificationSpec,
        builder: Notification.Builder,
    ) {
        val icon = Icon.createWithResource(appContext, hunoia.luno.core.bridge.R.drawable.ic_notification_luno)
        spec.actions.take(MAX_ACTIONS).forEachIndexed { index, action ->
            val pending = actionPendingIntent(spec.notificationId, index, action)
            builder.addAction(Notification.Action.Builder(icon, action.title, pending).build())
        }
    }

    private fun actionPendingIntent(
        notificationId: Int,
        index: Int,
        action: IslandActionSpec,
    ): PendingIntent {
        val intent = Intent.parseUri(action.intentUri, Intent.URI_INTENT_SCHEME)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        return when (action.intentKind) {
            IslandIntentKind.ACTIVITY -> PendingIntent.getActivity(appContext, notificationId + index, intent, flags)
            IslandIntentKind.BROADCAST -> PendingIntent.getBroadcast(appContext, notificationId + index, intent, flags)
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
        return hunoia.luno.bridge.ui.loadNotificationIcon(path)
            ?: Icon.createWithResource(appContext, hunoia.luno.core.bridge.R.drawable.ic_notification_luno)
    }

    /** 幂等建通道：已存在就不动（通道行为创建后不可变，重建会清掉用户设置）。 */
    private fun ensureChannel(
        spec: NotificationSpec,
        style: NotificationStyle,
    ) = ensureChannel(spec.channel, style, spec.kind)

    private fun ensureChannel(
        channelSpec: NotificationChannelSpec,
        style: NotificationStyle,
        kind: NotificationKind?,
    ) {
        val manager = notificationManager() ?: return
        if (manager.getNotificationChannel(channelSpec.id) != null) return
        val channelStyle = style.channel
        val channel =
            NotificationChannel(
                channelSpec.id,
                channelSpec.name,
                importanceValue(channelStyle.importance ?: kind?.defaultImportance ?: NotificationChannelImportance.DEFAULT),
            ).apply {
                if (channelSpec.description.isNotBlank()) description = channelSpec.description
                setShowBadge(channelSpec.showBadge)
                if (channelStyle.sound == false) setSound(null, null)
                if (channelStyle.vibration == false) enableVibration(false)
            }
        runCatching { manager.createNotificationChannel(channel) }
    }

    private fun resolveTimeoutSeconds(
        spec: NotificationSpec,
        style: NotificationStyle,
    ): Int {
        val configured = spec.timeoutSeconds ?: style.island.timeoutSeconds
        if (configured > 0) return configured
        return if (spec.ongoing) 0 else spec.oneShotTimeoutFallbackSeconds
    }

    private suspend fun loadStyle(kind: NotificationKind): NotificationStyle {
        val settings =
            runCatching { ConfigProvider.getAdvancedSettings().notificationDisplay }
                .getOrDefault(NotificationDisplaySettings())
        return settings.styleFor(kind)
    }

    private fun notificationsAllowed(app: Context): Boolean {
        if (!NotificationManagerCompat.from(app).areNotificationsEnabled()) return false
        // minSdk 33 起 POST_NOTIFICATIONS 一定存在，不需要再判平台版本。
        return app.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    }

    private fun notificationManager(): NotificationManager? = appContext.getSystemService(NotificationManager::class.java)

    companion object {
        private const val LOG_TAG = "LunoNotifier"

        /** 岛 / 通知动作上限（系统侧也按 2 个渲染）。 */
        private const val MAX_ACTIONS = 2

        @Volatile
        private var instance: LunoNotifier? = null

        /** 进程内单例：所有调用方共用同一套 presenter / 发布器。 */
        fun get(context: Context): LunoNotifier = instance ?: synchronized(this) {
            instance ?: LunoNotifier(context).also { instance = it }
        }

        internal fun importanceValue(importance: NotificationChannelImportance): Int = when (importance) {
            NotificationChannelImportance.HIGH -> NotificationManager.IMPORTANCE_HIGH
            NotificationChannelImportance.DEFAULT -> NotificationManager.IMPORTANCE_DEFAULT
            NotificationChannelImportance.LOW -> NotificationManager.IMPORTANCE_LOW
        }

        internal fun categoryOf(category: NotificationCategory): String = when (category) {
            NotificationCategory.REMINDER -> Notification.CATEGORY_REMINDER
            NotificationCategory.ERROR -> Notification.CATEGORY_ERROR
            NotificationCategory.STATUS -> Notification.CATEGORY_STATUS
        }

        internal fun visibilityOf(visibility: NotificationVisibility): Int = when (visibility) {
            NotificationVisibility.DEFAULT -> Notification.VISIBILITY_PRIVATE
            NotificationVisibility.PRIVATE -> Notification.VISIBILITY_PRIVATE
            NotificationVisibility.SECRET -> Notification.VISIBILITY_SECRET
        }
    }
}
