package hunoia.luno.capability.notify

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.os.Build
import androidx.core.app.NotificationManagerCompat
import hunoia.luno.bridge.ui.loadNotificationIcon
import hunoia.luno.capability.notify.R
import hunoia.luno.config.ConfigProvider
import hunoia.luno.config.model.notification.NotificationActionPlace
import hunoia.luno.config.model.notification.NotificationBadgeIconStyle
import hunoia.luno.config.model.notification.NotificationChannelImportance
import hunoia.luno.config.model.notification.NotificationDisplaySettings
import hunoia.luno.config.model.notification.NotificationKind
import hunoia.luno.config.model.notification.NotificationMode
import hunoia.luno.config.model.notification.NotificationStyle
import hunoia.luno.core.LOG_TAG
import hunoia.luno.core.LunoLog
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
    private val standardBuilder = StandardNotificationBuilder(appContext)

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
        val capsuleMaxChars = style.capsuleMaxChars ?: spec.kind.defaultCapsuleMaxChars
        val tokens = NotificationTextRenderer.tokens(spec.content, capsuleMaxChars)
        logUnresolvedTokens(spec, style, tokens)
        val content = NotificationContentResolver.resolve(spec, style)
        val channel = resolveChannel(spec, style)
        ensureChannel(channel)

        val mode = style.mode
        LunoLog.i(
            LOG_TAG,
            "notification post: kind=${spec.kind} id=${spec.notificationId} mode=$mode " +
                "preset=${spec.presetIdOverride ?: "-"} channel=${channel.id} " +
                "ongoing=${spec.ongoing} silence=${spec.silent} sdk=${Build.VERSION.SDK_INT}",
        )
        val result = deliver(spec, style, mode, channel, content, placeholders)
        if (result.delivered) syncGroup(spec.kind, style, settings)
        result
    }

    /**
     * 撤掉通知；少数 HyperOS 版本会被岛自愈贴回，补一次。随后重算聚合摘要。
     *
     * 同时取消进度类通知的「点击后到时移除」排程：用户手动撤掉（划掉 / 预设按钮）后，残留
     * 的闹钟会在几十秒后把同 id 的**新**通知误撤。
     */
    fun cancel(notificationId: Int) {
        ProgressNotificationDismisser.cancel(appContext, notificationId)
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

    /** 某个类型的通道 id。 */
    fun channelId(kind: NotificationKind): String = NotificationChannelRegistry.id(kind)

    /** 幂等建通道（预热 / 测试等「还没发过通知」的场景用）。 */
    suspend fun ensureChannel(kind: NotificationKind) {
        ensureChannel(resolveChannel(kind, spec = null))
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
            // 类型合并后，按旧 ordinal 算出的摘要 id（4004..4006）已不在新序列里：
            // 启动时清一次，否则通知栏会留一条永远不会更新的摘要。
            val live = NotificationKind.entries
                .mapTo(mutableSetOf()) { hunoia.luno.config.model.notification.NotificationIds.summary(it) }
            for (offset in 0..16) {
                val id = hunoia.luno.config.model.notification.NotificationIds.SUMMARY_BASE + offset
                if (id !in live) runCatching { notificationManager()?.cancel(id) }
            }
        }
    }

    private suspend fun deliver(
        spec: NotificationSpec,
        style: NotificationStyle,
        mode: NotificationMode,
        channel: ResolvedChannel,
        content: ResolvedNotificationContent,
        placeholders: Map<String, String>,
    ): NotificationPostResult {
        for (step in NotificationDeliveryPlan.steps(mode)) {
            when (step) {
                NotificationPostResult.ISLAND -> {
                    val result = presenter.publishIsland(
                        islandSpec(spec, style, channel, content, placeholders),
                    )
                    if (result == IslandPublishResult.Posted) return NotificationPostResult.ISLAND
                    LunoLog.w(LOG_TAG, "island not posted (kind=${spec.kind} id=${spec.notificationId}): $result → fallback")
                }

                NotificationPostResult.LIVE -> {
                    val result = standardBuilder.post(
                        spec = spec,
                        style = style,
                        channelId = channel.id,
                        content = content,
                        placeholders = placeholders,
                        wantLive = true,
                        groupKey = groupKey(spec.kind, style),
                    )
                    if (result.delivered) return result
                }

                NotificationPostResult.STANDARD -> {
                    val result = standardBuilder.post(
                        spec = spec,
                        style = style,
                        channelId = channel.id,
                        content = content,
                        placeholders = placeholders,
                        wantLive = false,
                        groupKey = groupKey(spec.kind, style),
                    )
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
        content: ResolvedNotificationContent,
        placeholders: Map<String, String>,
    ): IslandNotificationSpec {
        val island = style.island
        val timeout = content.timeoutSeconds
        val islandOngoing = spec.islandOngoing ?: spec.ongoing
        // 一次性通知（ongoing=false）在 HyperOS 上只会渲染成小胶囊，展开指令被忽略，
        // 所以这里强制关掉自动展开，避免出现「开关开了但没反应」。
        val autoExpand = (spec.autoExpandOverride ?: island.autoExpand) && islandOngoing
        val tokens = NotificationTextRenderer.tokens(spec.content, content.capsuleMaxChars)
        val percent = spec.progress
            ?.takeIf { it.target > 1 }
            ?.let { progress -> NotificationProgress.percent(progress.count, progress.target) }
        val progressExtra = mapOf("percent" to (percent ?: 0).toString())
        fun render(template: String, extra: Map<String, String> = emptyMap()): String = NotificationTextRenderer.render(template, tokens, extra)

        val layout = island.layout.copy(
            left = island.layout.left.copy(
                titleTemplate = render(island.layout.left.titleTemplate),
                subtitleTemplate = render(island.layout.left.subtitleTemplate),
                frontTitleTemplate = render(island.layout.left.frontTitleTemplate),
            ),
            right = island.layout.right.copy(
                titleTemplate = render(island.layout.right.titleTemplate),
                subtitleTemplate = render(island.layout.right.subtitleTemplate),
                frontTitleTemplate = render(island.layout.right.frontTitleTemplate),
            ),
        )
        val card = island.card.copy(
            titleTemplate = render(island.card.titleTemplate),
            subtitleTemplate = render(island.card.subtitleTemplate),
            hintTemplate = render(island.card.hintTemplate),
            hintSubtitleTemplate = render(island.card.hintSubtitleTemplate),
            hintContentTemplate = render(island.card.hintContentTemplate),
            hintSubContentTemplate = render(island.card.hintSubContentTemplate),
            subTitleTemplate = render(island.card.subTitleTemplate),
            extraTitleTemplate = render(island.card.extraTitleTemplate),
            specialTitleTemplate = render(island.card.specialTitleTemplate),
        )
        val progress = island.progress.copy(
            frontTitleTemplate = render(island.progress.frontTitleTemplate, progressExtra),
            textTitleTemplate = render(island.progress.textTitleTemplate, progressExtra),
            contentTemplate = render(island.progress.contentTemplate, progressExtra),
        )
        val smallArea = island.smallArea.copy(
            textTemplate = render(island.smallArea.textTemplate),
        )
        val renderedIsland = island.copy(
            layout = layout,
            card = card,
            progress = progress,
            smallArea = smallArea,
            tickerTemplate = render(island.tickerTemplate),
            aodTitleTemplate = render(island.aodTitleTemplate),
        )
        return IslandNotificationSpec(
            channelId = channel.id,
            notificationId = spec.notificationId,
            title = content.title,
            text = content.text,
            capsuleText = content.capsule,
            tickerText = renderedIsland.tickerTemplate,
            aodTitle = renderedIsland.aodTitleTemplate,
            iconPath = spec.iconPath ?: style.iconPath,
            autoExpand = autoExpand,
            expandedSeconds = spec.expandedSecondsOverride ?: island.expandSeconds,
            outerGlow = island.outerGlow,
            showInShade = island.keepShadeNotification,
            share = if (island.dragShare) spec.share else null,
            blockWindowMs = island.disconnectMs,
            timeoutSeconds = timeout,
            layout = layout,
            card = card,
            progressPercent = percent,
            progress = progress,
            islandProperty = island.islandProperty,
            smallArea = smallArea,
            islandOrder = island.islandOrder,
            maxSize = island.maxSize,
            dismissIsland = island.dismissIsland,
            needCloseAnimation = island.needCloseAnimation,
            logoAnim = island.logoAnim,
            updatable = island.updatable,
            ongoing = islandOngoing,
            accentColor = style.accentColor ?: spec.accentColor,
            backgroundColor = style.backgroundColor,
            contentIntentUri = if (style.shade.openOnClick) spec.contentIntentUri else null,
            actions = NotificationActionResolver.resolve(appContext, spec, style, tokens)
                .filter { it.place == NotificationActionPlace.ROW }
                .map { it.action },
            hint = NotificationActionResolver.islandHint(appContext, spec, style, tokens, renderedIsland),
            shade = IslandShadeSpec(
                category = effectiveCategory(style, spec),
                visibility = effectiveVisibility(style, spec),
                showWhen = style.shade.showTimestamp,
                color = style.shade.color,
                largeIconPath = if (style.shade.largeIcon) spec.iconPath ?: style.iconPath else null,
                groupKey = groupKey(spec.kind, style),
                silent = effectiveSilent(style, spec),
                alertOnce = style.shade.alertOnce,
                subText = content.subText,
                colorized = style.shade.colorized,
                number = style.shade.number,
                localOnly = style.shade.localOnly,
                badgeIcon = style.shade.badgeIcon,
            ),
            defaultCollapseOnClick = style.actions.defaultCollapseOnClick,
            filterWhenNoPermission = island.filterWhenNoPermission,
            islandPriority = island.islandPriority,
            reopen = island.reopen,
            tickerIcon = island.tickerIcon,
            aodIcon = island.aodIcon,
            cardSubTitle = card.subTitleTemplate,
            cardExtraTitle = card.extraTitleTemplate,
            cardSpecialTitle = card.specialTitleTemplate,
        )
    }

    /**
     * Toast 呈现 = **系统 Toast 浮层**（`Toast.makeText().show()`），不是通知。
     *
     * - 不需要 POST_NOTIFICATIONS 权限（系统 Toast 不走通知管理），权限关闭照样弹；
     * - 不建通道、不进通知栏、无动作 / 图标 / 进度槽位，也不参与聚合（summary 重算
     *   仍然执行，把该类型的陈旧摘要清掉）；
     * - 时长只有短 / 长两档：预设 `toastSeconds`（2/3/5/10）≤ 3 映射短提示、≥ 5 映射长提示；
     * - 文案取 `toastTextTemplate` 渲染结果；空 = 没东西可弹，返回 [NotificationPostResult.SKIPPED]
     *   （`ConfigurableToastPresenter` 据此回退直给原文）。
     */
    private fun postToast(
        spec: NotificationSpec,
        style: NotificationStyle,
    ): NotificationPostResult {
        val placeholders = spec.content.placeholders
        val capsuleMaxChars = style.capsuleMaxChars ?: spec.kind.defaultCapsuleMaxChars
        val tokens = NotificationTextRenderer.tokens(spec.content, capsuleMaxChars)
        logUnresolvedTokens(spec, style, tokens)
        val content = NotificationContentResolver.resolve(spec, style)
        val toastText = content.toastText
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

    // ---------------------------------------------------------------------
    // 通道：类型注册表 + 历史版本兼容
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
    ): ResolvedChannel = resolveChannel(
        kind = if (style.usesToast) NotificationKind.PROMPT else spec.kind,
        spec = spec,
    )

    private fun resolveChannel(
        kind: NotificationKind,
        spec: NotificationSpec?,
    ): ResolvedChannel {
        val entry = NotificationChannelRegistry.entry(kind)
        val override = spec?.channelOverride
        return ResolvedChannel(
            id = override?.id ?: NotificationChannelRegistry.id(kind),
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
        val summaryId = hunoia.luno.config.model.notification.NotificationIds.summary(kind)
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
        val channel = resolveChannel(kind, spec = null)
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

    private fun smallIconForStyle(style: NotificationStyle): Icon = loadNotificationIcon(style.iconPath)
        ?: Icon.createWithResource(appContext, hunoia.luno.core.bridge.R.drawable.ic_notification_luno)

    // ---------------------------------------------------------------------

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
        tokens: Map<String, String>,
    ) {
        val island = style.island
        val templates = buildList {
            add(style.shade.titleTemplate)
            add(style.shade.textTemplate)
            add(style.shade.subTextTemplate)
            add(style.toastTextTemplate)
            add(style.live.shortCriticalTextTemplate)
            add(island.tickerTemplate)
            add(island.aodTitleTemplate)
            add(island.layout.left.titleTemplate)
            add(island.layout.left.subtitleTemplate)
            add(island.layout.left.frontTitleTemplate)
            add(island.layout.right.titleTemplate)
            add(island.layout.right.subtitleTemplate)
            add(island.layout.right.frontTitleTemplate)
            add(island.card.titleTemplate)
            add(island.card.subtitleTemplate)
            add(island.card.hintTemplate)
            add(island.card.hintSubtitleTemplate)
            add(island.card.hintContentTemplate)
            add(island.card.hintSubContentTemplate)
            add(island.card.subTitleTemplate)
            add(island.card.extraTitleTemplate)
            add(island.card.specialTitleTemplate)
            add(island.smallArea.textTemplate)
            add(island.progress.frontTitleTemplate)
            add(island.progress.textTitleTemplate)
            add(island.progress.contentTemplate)
            style.actions.slots.forEach { add(it.titleTemplate) }
        }
        val unresolved = templates
            .flatMap { NotificationTemplate.unresolvedTokens(it, tokens) }
            .distinct()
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
        ConfigProvider.latestAdvancedSettings().notificationDisplay
    }.getOrDefault(NotificationDisplaySettings())

    private fun notificationsAllowed(app: Context): Boolean {
        if (!NotificationManagerCompat.from(app).areNotificationsEnabled()) return false
        // minSdk 33 起 POST_NOTIFICATIONS 一定存在，不需要再判平台版本。
        return app.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    }

    private fun notificationManager(): NotificationManager? = appContext.getSystemService(NotificationManager::class.java)

    companion object {
        private const val LOG_TAG = "LunoNotifier"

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

        internal fun badgeIconValue(badgeIcon: NotificationBadgeIconStyle): Int = when (badgeIcon) {
            NotificationBadgeIconStyle.DEFAULT -> Notification.BADGE_ICON_SMALL
            NotificationBadgeIconStyle.SMALL -> Notification.BADGE_ICON_SMALL
            NotificationBadgeIconStyle.LARGE -> Notification.BADGE_ICON_LARGE
        }
    }
}
