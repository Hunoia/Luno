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
import hunoia.luno.bridge.ui.loadNotificationIcon
import hunoia.luno.bridge.ui.loadNotificationIconBitmap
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
import hunoia.luno.core.domain.IslandShadeSpec
import hunoia.luno.core.domain.NotificationCategory
import hunoia.luno.core.domain.NotificationPostResult
import hunoia.luno.core.domain.NotificationSpec
import hunoia.luno.core.domain.NotificationTemplate
import hunoia.luno.core.domain.NotificationVisibility
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/**
 * 通知投递的**唯一入口**：所有业务通知都经这里发，调用方只交内容与行为。
 *
 * 门面负责（调用方不要再各写一份）：
 * - 读通用通知设置（全局 + 按 [NotificationKind] 覆盖），套标题 / 正文 / 胶囊模板；
 * - 胶囊截断（按类型的 `capsuleMaxChars`，null = 类型默认）；
 * - 按类型注册表建通道（幂等；通道行为只在创建时生效，见 README）；
 * - 回退链：岛 → 实时 → 标准（[NotificationDeliveryPlan]），每次降级都记日志；
 * - Toast 呈现（[NotificationMode.TOAST]）：系统 Toast 浮层（`Toast.makeText().show()`），
 *   不需要通知权限、不建通道、不进通知栏；
 * - 同类聚合：3+ 活动通知时补一条通知栏摘要（个体与岛不变）；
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

    /** 已告警过的「模板占位缺失」组合，避免共享预设每投一条就刷一次日志。 */
    private val unresolvedLogged = ConcurrentHashMap.newKeySet<String>()

    /** 投递一条通知；返回实际落地的呈现方式。 */
    suspend fun post(spec: NotificationSpec): NotificationPostResult = withContext(Dispatchers.IO) {
        val app = appContext
        val settings = settings()
        val style = spec.style ?: settings.styleFor(spec.kind, spec.presetIdOverride)

        // Toast 模式是系统 Toast 浮层：不需要通知权限（权限关了动作提示照样能弹），
        // 不建通道、不进通知栏、不参与聚合，直接弹完返回。
        if (style.usesToast) {
            return@withContext postToast(spec, style)
        }

        if (!notificationsAllowed(app)) {
            LunoLog.w(LOG_TAG, "notification skipped (disabled or no permission): kind=${spec.kind} id=${spec.notificationId}")
            return@withContext NotificationPostResult.SKIPPED
        }
        val placeholders = spec.content.placeholders
        logUnresolvedTokens(spec, style, placeholders)

        val title = NotificationTemplate.render(style.titleTemplate, spec.content.title, placeholders)
        val text = NotificationTemplate.render(style.textTemplate, spec.content.text, placeholders)
        val capsuleMaxChars = style.capsuleMaxChars
            ?: spec.kind.defaultCapsuleMaxChars
            ?: NotificationStyle.DEFAULT_CAPSULE_MAX_CHARS
        val capsule = NotificationTemplate.capsule(
            style.capsuleTemplate,
            spec.content.capsuleText,
            text,
            capsuleMaxChars,
            placeholders,
        )
        val bigText = if (style.textTemplate.isNotBlank()) text else spec.content.bigText ?: text
        val channel = resolveChannel(spec, style, settings)
        ensureChannel(channel)

        val mode = style.mode
        LunoLog.i(
            LOG_TAG,
            "notification post: kind=${spec.kind} id=${spec.notificationId} mode=$mode " +
                "preset=${spec.presetIdOverride ?: "-"} channel=${channel.id} " +
                "ongoing=${spec.ongoing} silence=${spec.silent} sdk=${Build.VERSION.SDK_INT}",
        )
        val result = deliver(spec, style, mode, channel, title, text, bigText, capsule, placeholders)
        if (result.delivered) syncGroup(spec.kind, style, settings)
        result
    }

    /** 撤掉通知；少数 HyperOS 版本会被岛自愈贴回，补一次。随后重算聚合摘要。 */
    fun cancel(notificationId: Int) {
        val manager = notificationManager() ?: return
        manager.cancel(notificationId)
        if (isActive(notificationId)) manager.cancel(notificationId)
        syncAllGroups()
    }

    /** 该 id 当前是否有活动通知。 */
    fun isActive(notificationId: Int): Boolean = runCatching {
        notificationManager()?.activeNotifications?.any { it.id == notificationId } == true
    }.getOrDefault(false)

    /** 焦点鉴权预热（应用启动时按设置是否用到岛调用一次）。 */
    suspend fun warmupIsland(channelId: String) {
        presenter.prewarmIslandAuth(channelId)
    }

    /** 某个类型当前的通道 id（含「重建通道」版本）。 */
    fun channelId(kind: NotificationKind): String {
        val version = runCatching { settings().channelVersion(kind) }.getOrDefault(0)
        return NotificationChannelRegistry.id(kind, version)
    }

    /** 幂等建通道（预热 / 测试等「还没发过通知」的场景用）。 */
    suspend fun ensureChannel(kind: NotificationKind) {
        val settings = settings()
        ensureChannel(resolveChannel(kind, spec = null, settings = settings))
    }

    fun probeIslandCapability() = presenter.probeIslandCapability()

    /** 通道悬浮探测（只作诊断，不参与决策）。 */
    fun canChannelFloat(channelId: String): Boolean = presenter.canChannelFloat(channelId)

    /**
     * 应用启动时重建聚合摘要：进程被杀后摘要与活动通知可能对不上。
     * 只读本应用的活动通知，无副作用。
     */
    suspend fun resyncGroups() {
        withContext(Dispatchers.IO) {
            val settings = settings()
            NotificationKind.entries.forEach { kind ->
                syncGroup(kind, settings.styleFor(kind), settings)
            }
        }
    }

    private suspend fun deliver(
        spec: NotificationSpec,
        style: NotificationStyle,
        mode: NotificationMode,
        channel: ResolvedChannel,
        title: String,
        text: String,
        bigText: String,
        capsule: String,
        placeholders: Map<String, String>,
    ): NotificationPostResult {
        for (step in NotificationDeliveryPlan.steps(mode)) {
            when (step) {
                NotificationPostResult.ISLAND -> {
                    val result = presenter.publishIsland(
                        islandSpec(spec, style, channel, title, text, capsule, placeholders),
                    )
                    if (result == IslandPublishResult.Posted) return NotificationPostResult.ISLAND
                    LunoLog.w(LOG_TAG, "island not posted (kind=${spec.kind} id=${spec.notificationId}): $result → fallback")
                }

                NotificationPostResult.LIVE -> {
                    val result = postStandard(spec, style, channel, title, text, bigText, capsule, wantLive = true)
                    if (result.delivered) return result
                }

                NotificationPostResult.STANDARD -> {
                    val result = postStandard(spec, style, channel, title, text, bigText, capsule, wantLive = false)
                    if (result.delivered) return result
                }

                NotificationPostResult.TOAST -> {
                    // 回退链不会走到 TOAST（DeliveryPlan 把它当独立呈现，不走 steps()）；
                    // 保留分支只是穷尽 when，真 Toast 已在 post() 入口分流。
                    Unit
                }

                NotificationPostResult.SKIPPED -> Unit
            }
        }
        return NotificationPostResult.SKIPPED
    }

    private fun islandSpec(
        spec: NotificationSpec,
        style: NotificationStyle,
        channel: ResolvedChannel,
        title: String,
        text: String,
        capsule: String,
        placeholders: Map<String, String>,
    ): IslandNotificationSpec {
        val island = style.island
        val timeout = resolveTimeoutSeconds(spec, style)
        val islandOngoing = spec.islandOngoing ?: spec.ongoing
        // 一次性通知（ongoing=false）在 HyperOS 上只会渲染成小胶囊，展开指令被忽略，
        // 所以这里强制关掉自动展开，避免出现「开关开了但没反应」。
        val autoExpand = (spec.autoExpandOverride ?: island.autoExpand) && islandOngoing
        val ticker = NotificationTemplate.render(island.tickerTemplate, "", placeholders)
        return IslandNotificationSpec(
            channelId = channel.id,
            notificationId = spec.notificationId,
            title = title,
            text = text,
            capsuleText = capsule,
            tickerText = ticker,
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
                ?.let { progress -> NotificationProgress.percent(progress.count, progress.target) },
            progress = island.progress,
            islandProperty = island.islandProperty,
            updatable = island.updatable,
            ongoing = islandOngoing,
            accentColor = style.accentColor ?: spec.accentColor,
            contentIntentUri = if (style.shade.openOnClick) spec.contentIntentUri else null,
            actions = spec.actions.map { action ->
                action.copy(
                    collapseOnClick = action.collapseOnClick ?: style.actions.defaultCollapseOnClick,
                )
            },
            shade = IslandShadeSpec(
                category = effectiveCategory(style, spec),
                visibility = effectiveVisibility(style, spec),
                showWhen = style.shade.showTimestamp,
                color = style.shade.color,
                largeIconPath = if (style.shade.largeIcon) spec.iconPath ?: style.iconPath else null,
                groupKey = groupKey(spec.kind, style),
                silent = effectiveSilent(style, spec),
                alertOnce = style.shade.alertOnce,
            ),
            defaultCollapseOnClick = style.actions.defaultCollapseOnClick,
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
        channel: ResolvedChannel,
        title: String,
        text: String,
        bigText: String,
        capsule: String,
        wantLive: Boolean,
    ): NotificationPostResult {
        val app = appContext
        val timeout = resolveTimeoutSeconds(spec, style)
        val builder =
            Notification
                .Builder(app, channel.id)
                .setSmallIcon(smallIcon(spec, style))
                .setContentTitle(title)
                .setContentText(text)
                .setCategory(categoryOf(effectiveCategory(style, spec)))
                .setVisibility(visibilityOf(effectiveVisibility(style, spec)))
                .setShowWhen(style.shade.showTimestamp || style.live.chronometer)
                .setOngoing(spec.ongoing)
                .setAutoCancel(spec.autoCancel || !spec.ongoing)
        applyShade(builder, style, spec)
        val promoted = if (wantLive) promote(builder, spec, style, capsule, timeout) else false
        if (promoted) builder.setOngoing(true)
        val progress = spec.progress
        // ProgressStyle 只在标准模式画得出来：实时 / 岛下系统会按进度卡渲染，把岛和按钮吃掉。
        if (progress != null && !promoted && progress.target > 1) {
            NotificationProgress.apply(builder, progress.count, progress.target, progress.color)
        } else {
            builder.setStyle(Notification.BigTextStyle().bigText(bigText))
        }
        styleActions(spec, builder)
        if (style.shade.openOnClick) contentIntent(spec)?.let(builder::setContentIntent)
        // 常驻提醒的「岛超时」只作用在岛上（README 结论）：通知栏条目要留到用户处理完。
        if ((!spec.ongoing || promoted) && timeout > 0) builder.setTimeoutAfter(timeout * 1000L)
        groupKey(spec.kind, style)?.let(builder::setGroup)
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
     * Toast 呈现 = **系统 Toast 浮层**（`Toast.makeText().show()`），不是通知。
     *
     * - 不需要 POST_NOTIFICATIONS 权限（系统 Toast 不走通知管理），权限关闭照样弹；
     * - 不建通道、不进通知栏、无动作 / 图标 / 进度槽位，也不参与聚合（summary 重算
     *   仍然执行，把该类型的陈旧摘要清掉）；
     * - 时长只有短 / 长两档：预设 `toastSeconds`（2/3/5/10）≤ 3 映射短提示、≥ 5 映射长提示；
     * - 文案取模板渲染后的正文，空则回退标题；两者都空 = 没东西可弹，返回 [NotificationPostResult.SKIPPED]
     *   （`ConfigurableToastPresenter` 据此回退直给原文）。
     */
    private fun postToast(
        spec: NotificationSpec,
        style: NotificationStyle,
    ): NotificationPostResult {
        val placeholders = spec.content.placeholders
        logUnresolvedTokens(spec, style, placeholders)
        val title = NotificationTemplate.render(style.titleTemplate, spec.content.title, placeholders)
        val text = NotificationTemplate.render(style.textTemplate, spec.content.text, placeholders)
        val toastText = text.ifBlank { title }
        if (toastText.isBlank()) {
            LunoLog.w(LOG_TAG, "toast overlay skipped (empty text): kind=${spec.kind} id=${spec.notificationId}")
            return NotificationPostResult.SKIPPED
        }
        val seconds = (spec.timeoutSeconds ?: style.toastSeconds)
            .coerceIn(1, MAX_TOAST_SECONDS)
        runCatching { hunoia.luno.bridge.ui.showToastOverlay(toastText, seconds) }
            .onFailure { LunoLog.w(LOG_TAG, "toast overlay failed: kind=${spec.kind} ${it.message}") }
        return NotificationPostResult.TOAST
    }

    /** 通知栏外观：大图标 / 颜色 / 静默 / 仅一次。 */
    private fun applyShade(
        builder: Notification.Builder,
        style: NotificationStyle,
        spec: NotificationSpec,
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
        capsule: String,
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
        builder.setShortCriticalText(capsule)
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
        builder: Notification.Builder,
    ) {
        val fallback = Icon.createWithResource(appContext, hunoia.luno.core.bridge.R.drawable.ic_notification_luno)
        spec.actions.take(MAX_ACTIONS).forEachIndexed { index, action ->
            val icon = action.iconPath?.let(::loadNotificationIcon) ?: fallback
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
        return loadNotificationIcon(path)
            ?: Icon.createWithResource(appContext, hunoia.luno.core.bridge.R.drawable.ic_notification_luno)
    }

    // ---------------------------------------------------------------------
    // 通道：类型注册表 + 「重建通道」版本
    // ---------------------------------------------------------------------

    private data class ResolvedChannel(
        val id: String,
        val name: String,
        val description: String,
        val importance: NotificationChannelImportance,
        val sound: Boolean,
        val vibration: Boolean,
        val showBadge: Boolean,
    )

    private fun resolveChannel(
        spec: NotificationSpec,
        style: NotificationStyle,
        settings: NotificationDisplaySettings,
    ): ResolvedChannel = resolveChannel(
        kind = if (style.usesToast) NotificationKind.PROMPT else spec.kind,
        spec = spec,
        settings = settings,
    )

    private fun resolveChannel(
        kind: NotificationKind,
        spec: NotificationSpec?,
        settings: NotificationDisplaySettings,
    ): ResolvedChannel {
        val entry = NotificationChannelRegistry.entry(kind)
        val override = spec?.channelOverride
        return ResolvedChannel(
            id = override?.id ?: NotificationChannelRegistry.id(kind, settings.channelVersion(kind)),
            name = override?.name ?: appContext.getString(entry.nameRes),
            description = override?.description ?: appContext.getString(entry.descriptionRes),
            importance = entry.importance,
            sound = entry.sound,
            vibration = entry.vibration,
            showBadge = override?.showBadge ?: entry.showBadge,
        )
    }

    /** 幂等建通道：已存在就不动（通道行为创建后不可变，重建会清掉用户设置）。 */
    private fun ensureChannel(channel: ResolvedChannel) {
        val manager = notificationManager() ?: return
        if (manager.getNotificationChannel(channel.id) != null) return
        val notificationChannel =
            NotificationChannel(
                channel.id,
                channel.name,
                importanceValue(channel.importance),
            ).apply {
                if (channel.description.isNotBlank()) description = channel.description
                setShowBadge(channel.showBadge)
                if (!channel.sound) setSound(null, null)
                if (!channel.vibration) enableVibration(false)
            }
        runCatching { manager.createNotificationChannel(notificationChannel) }
    }

    // ---------------------------------------------------------------------
    // 聚合：只补通知栏摘要，个体与岛不变
    // ---------------------------------------------------------------------

    private fun groupKey(
        kind: NotificationKind,
        style: NotificationStyle,
    ): String? = when {
        style.usesToast -> null
        style.aggregation.from <= 0 -> null
        else -> NotificationGrouping.groupTag(kind)
    }

    private fun syncGroup(
        kind: NotificationKind,
        style: NotificationStyle,
        settings: NotificationDisplaySettings,
    ) {
        val manager = notificationManager() ?: return
        val summaryId = hunoia.luno.config.model.NotificationIds.summary(kind)
        val from = style.aggregation.from
        if (style.usesToast || from <= 0) {
            runCatching { manager.cancel(summaryId) }
            return
        }
        val active = runCatching { manager.activeNotifications }.getOrNull() ?: return
        val group = NotificationGrouping.groupTag(kind)
        val children = active.filter { it.notification.group == group && it.id != summaryId }
        if (!NotificationGrouping.shouldAggregate(from, children.size)) {
            runCatching { manager.cancel(summaryId) }
            return
        }
        val channel = resolveChannel(kind, spec = null, settings = settings)
        ensureChannel(channel)
        val latest = children.maxByOrNull { it.postTime }
        val latestText = latest
            ?.notification
            ?.extras
            ?.getCharSequence(Notification.EXTRA_TEXT)
            ?.toString()
            .orEmpty()
        val (title, text) = NotificationGrouping.summaryContent(
            style = style,
            kindLabel = channel.name,
            count = children.size,
            latestText = latestText,
        )
        val visibility = style.shade.visibility ?: NotificationVisibility.PRIVATE
        val category = style.shade.category ?: NotificationCategory.REMINDER
        val builder =
            Notification
                .Builder(appContext, channel.id)
                .setSmallIcon(smallIconForStyle(style))
                .setContentTitle(title)
                .setContentText(text)
                .setGroup(group)
                .setGroupSummary(true)
                .setGroupAlertBehavior(Notification.GROUP_ALERT_CHILDREN)
                // 摘要永远静默，告警交给子通知（GROUP_ALERT_CHILDREN）。
                .setDefaults(0)
                .setSound(null, null)
                .setVibrate(longArrayOf())
                .setOnlyAlertOnce(true)
                .setAutoCancel(true)
                .setOngoing(false)
                .setShowWhen(false)
                .setCategory(categoryOf(category))
                .setVisibility(visibilityOf(visibility))
                .setStyle(Notification.BigTextStyle().bigText(text))
        runCatching { manager.notify(summaryId, builder.build()) }
            .onFailure { LunoLog.w(LOG_TAG, "aggregation summary failed: kind=$kind ${it.message}") }
    }

    private fun syncAllGroups() {
        val settings = runCatching { settings() }.getOrNull() ?: return
        NotificationKind.entries.forEach { kind ->
            runCatching { syncGroup(kind, settings.styleFor(kind), settings) }
        }
    }

    private fun smallIconForStyle(style: NotificationStyle): Icon =
        loadNotificationIcon(style.iconPath)
            ?: Icon.createWithResource(appContext, hunoia.luno.core.bridge.R.drawable.ic_notification_luno)

    // ---------------------------------------------------------------------

    private fun resolveTimeoutSeconds(
        spec: NotificationSpec,
        style: NotificationStyle,
    ): Int {
        val configured = spec.timeoutSeconds ?: style.timeoutSeconds
        if (configured > 0) return configured
        return if (spec.ongoing) 0 else spec.oneShotTimeoutFallbackSeconds
    }

    private fun effectiveSilent(
        style: NotificationStyle,
        spec: NotificationSpec,
    ): Boolean = style.shade.silent ?: spec.silent

    private fun effectiveCategory(
        style: NotificationStyle,
        spec: NotificationSpec,
    ): NotificationCategory = style.shade.category ?: spec.category

    private fun effectiveVisibility(
        style: NotificationStyle,
        spec: NotificationSpec,
    ): NotificationVisibility = style.shade.visibility ?: spec.visibility

    private fun logUnresolvedTokens(
        spec: NotificationSpec,
        style: NotificationStyle,
        placeholders: Map<String, String>,
    ) {
        val unresolved = buildList {
            addAll(NotificationTemplate.unresolvedTokens(style.titleTemplate, placeholders))
            addAll(NotificationTemplate.unresolvedTokens(style.textTemplate, placeholders))
            addAll(NotificationTemplate.unresolvedTokens(style.capsuleTemplate, placeholders))
        }.distinct()
        if (unresolved.isEmpty()) return
        val key = "${spec.kind}|${style.hashCode()}|${unresolved.joinToString(",")}"
        if (!unresolvedLogged.add(key)) return
        LunoLog.w(
            LOG_TAG,
            "notification template hides unresolved placeholders: kind=${spec.kind} " +
                "preset=${spec.presetIdOverride ?: "-"} tokens=$unresolved",
        )
    }

    private fun settings(): NotificationDisplaySettings = runCatching {
        ConfigProvider.latestAdvancedSettings().notificationDisplay.normalized()
    }.getOrDefault(NotificationDisplaySettings().normalized())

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

        /** Toast 模式上限：再长就不是 Toast 了。 */
        private const val MAX_TOAST_SECONDS = 10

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
            NotificationCategory.PROGRESS -> Notification.CATEGORY_PROGRESS
            NotificationCategory.SERVICE -> Notification.CATEGORY_SERVICE
            NotificationCategory.MESSAGE -> Notification.CATEGORY_MESSAGE
        }

        internal fun visibilityOf(visibility: NotificationVisibility): Int = when (visibility) {
            NotificationVisibility.PUBLIC -> Notification.VISIBILITY_PUBLIC
            NotificationVisibility.PRIVATE -> Notification.VISIBILITY_PRIVATE
            NotificationVisibility.SECRET -> Notification.VISIBILITY_SECRET
        }
    }
}
