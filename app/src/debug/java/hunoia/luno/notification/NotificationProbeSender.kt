package hunoia.luno.notification

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import hunoia.luno.bridge.ui.showActionToast
import hunoia.luno.capability.notify.DefaultNotificationPresenter
import hunoia.luno.capability.notify.IslandRawProbe
import hunoia.luno.capability.notify.LunoNotifier
import hunoia.luno.config.model.notification.IslandCard
import hunoia.luno.config.model.notification.IslandCardIcon
import hunoia.luno.config.model.notification.IslandProgressMode
import hunoia.luno.config.model.notification.IslandProgressStyle
import hunoia.luno.config.model.notification.IslandTextSource
import hunoia.luno.config.model.notification.NotificationActionButtonStyle
import hunoia.luno.config.model.notification.NotificationActionSlot
import hunoia.luno.config.model.notification.NotificationActionSource
import hunoia.luno.config.model.notification.NotificationActionStyle
import hunoia.luno.config.model.notification.NotificationChannelImportance
import hunoia.luno.config.model.notification.NotificationIslandStyle
import hunoia.luno.config.model.notification.NotificationKind
import hunoia.luno.config.model.notification.NotificationMode
import hunoia.luno.config.model.notification.NotificationStyle
import hunoia.luno.core.AppContext
import hunoia.luno.core.domain.IslandCapability
import hunoia.luno.core.domain.IslandHint
import hunoia.luno.core.domain.IslandNotificationSpec
import hunoia.luno.core.domain.IslandPublishResult
import hunoia.luno.core.domain.IslandShareSpec
import hunoia.luno.core.domain.NotificationActionSpec
import hunoia.luno.core.domain.NotificationActionTarget
import hunoia.luno.core.domain.NotificationCategory
import hunoia.luno.core.domain.NotificationChannelSpec
import hunoia.luno.core.domain.NotificationContent
import hunoia.luno.core.domain.NotificationPostResult
import hunoia.luno.core.domain.NotificationProgressSpec
import hunoia.luno.core.domain.NotificationSpec
import hunoia.luno.core.domain.NotificationVisibility
import hunoia.luno.domain.tune.TuneConfig
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 通知探针的投递实现（debug-only）。
 *
 * 标准 / 实时走 [LunoNotifier]，超级岛走 [DefaultNotificationPresenter.publishIsland]：
 * 后者能直接给 `layout` / `backgroundColor` / `accentColor` 这些还没进设置模型的候选参数，
 * 但仍复用生产发布器（payload 组装、XMSF 绕过、校验窗口都一致）。
 *
 * 所有参数只存在页面状态里，不读写用户配置；探针通道统一 `luno_probe_*`，可一键清理。
 */
internal object NotificationProbeSender {

    const val ISLAND_ID = 8801
    const val STANDARD_ID = 8802

    @Suppress("unused")
    private const val CHANNEL_PREFIX = "luno_probe_"
    private const val ISLAND_CHANNEL_ID = "${CHANNEL_PREFIX}island"
    private const val AWAY_DELAY_MS = 1000L
    private const val MATRIX_STEP_MS = 8000L

    /** 探针环境（页面顶部展示）。 */
    data class ProbeStatus(
        val sdk: Int,
        val model: String,
        val island: IslandCapability,
        val promoted: Boolean,
        val notificationsEnabled: Boolean,
        val permissionGranted: Boolean,
    )

    /** 超级岛一次投递的全部候选参数。 */
    data class IslandOptions(
        val label: String,
        val title: String = "探针 · $label",
        val text: String = "探针 $label · 正文第一行\n第二行（岛内会折叠成单行）",
        val capsule: String = label.take(12),
        val card: IslandCard = IslandCard(),
        val progress: IslandProgressStyle = IslandProgressStyle(),
        val progressPercent: Int? = null,
        val autoExpand: Boolean = true,
        val expandSeconds: Int = 5,
        val keepShade: Boolean = true,
        val outerGlow: Boolean = false,
        val dragShare: Boolean = false,
        val timeoutSeconds: Int = 0,
        val disconnectMs: Int = 100,
        val backgroundColor: Int? = null,
        val accentColor: Int? = null,
        val actions: Int = 0,
        /** 底部提示行（hintInfo）；null = 无提示行。 */
        val hint: IslandHint? = null,
        val ongoing: Boolean = true,
    )

    /** 标准 / 实时一次投递的参数。 */
    data class StandardOptions(
        val mode: NotificationMode,
        val importance: NotificationChannelImportance = NotificationChannelImportance.HIGH,
        val sound: Boolean = true,
        val vibration: Boolean = true,
        val longText: Boolean = false,
        val progress: Boolean = false,
        val actions: Int = 0,
        val ongoing: Boolean = true,
        val card: IslandCard = IslandCard(),
    )

    /** 一个版式 / 视觉变体：点一下就能发。 */
    data class ProbeVariant(
        val id: String,
        val label: String,
        val options: IslandOptions,
    )

    val variants: List<ProbeVariant> = listOf(
        ProbeVariant("default", "默认：左图标 + 标题 + 正文", IslandOptions(label = "默认")),
        ProbeVariant(
            "card_divider",
            "左图标 + 分割线",
            IslandOptions(label = "分割线", card = IslandCard(divider = true)),
        ),
        ProbeVariant(
            "card_hint",
            "左图标 + 分割线 + 底部提示",
            IslandOptions(
                label = "底部提示",
                card = IslandCard(divider = true, hint = "点击结束"),
            ),
        ),
        ProbeVariant(
            "card_right",
            "右功能图标 + 分割线 + 底部提示",
            IslandOptions(
                label = "右图标",
                card = IslandCard(icon = IslandCardIcon.RIGHT, divider = true, hint = "点击结束"),
            ),
        ),
        ProbeVariant(
            "progress_follow",
            "进度条：跟随通知（30%）",
            IslandOptions(label = "进度跟随", progressPercent = 30),
        ),
        ProbeVariant(
            "progress_fixed",
            "进度条：固定 75%",
            IslandOptions(
                label = "进度固定",
                card = IslandCard(divider = true, hint = "点击结束"),
                progress = IslandProgressStyle(mode = IslandProgressMode.FIXED, fixedPercent = 75),
            ),
        ),
        ProbeVariant(
            "card_single_line",
            "单行：副行不显示",
            IslandOptions(label = "单行", card = IslandCard(subtitleSource = IslandTextSource.NONE)),
        ),
        ProbeVariant(
            "card_title_capsule",
            "主行 = 胶囊摘要",
            IslandOptions(label = "主行胶囊", card = IslandCard(titleSource = IslandTextSource.CAPSULE)),
        ),
        ProbeVariant("glow", "外发光", IslandOptions(label = "外发光", outerGlow = true)),
        ProbeVariant("no_shade", "仅岛：不保留通知栏", IslandOptions(label = "仅岛", keepShade = false)),
        ProbeVariant(
            "no_shade_actions",
            "仅岛 + 两动作（maxSize 实验）",
            IslandOptions(label = "仅岛动作", keepShade = false, actions = 2),
        ),
        ProbeVariant(
            "background",
            "背景色：#FF00AA 亮洋红",
            IslandOptions(label = "背景洋红", backgroundColor = 0xFFFF00AA.toInt()),
        ),
        ProbeVariant(
            "background_dark",
            "背景色：#1A2430 深蓝",
            IslandOptions(label = "背景深蓝", backgroundColor = 0xFF1A2430.toInt()),
        ),
        ProbeVariant(
            "accent",
            "强调色：#FF8A00",
            IslandOptions(label = "强调色", accentColor = 0xFFFF8A00.toInt()),
        ),
        ProbeVariant("share", "长按拖拽分享", IslandOptions(label = "拖拽分享", dragShare = true)),
        ProbeVariant("actions", "两个动作（第二个不收起）", IslandOptions(label = "动作", actions = 2)),
        ProbeVariant(
            "hint_action",
            "提示行动作标签",
            IslandOptions(
                label = "提示标签",
                card = IslandCard(divider = true),
                hint = IslandHint(title = "已完成", content = "已完成"),
            ),
        ),
        ProbeVariant(
            "hint_label",
            "提示行文字标签（无动作）",
            IslandOptions(
                label = "提示文字",
                card = IslandCard(divider = true),
                hint = IslandHint(title = "取件码 A-123", content = "进行中"),
            ),
        ),
        ProbeVariant(
            "hint_round_button",
            "组件2 圆头按钮 · 副标题 + 四段文本",
            IslandOptions(
                label = "提示副标题",
                card = IslandCard(divider = true),
                hint = IslandHint(
                    type = IslandHint.TYPE_ROUND_BUTTON,
                    title = "9:20 开场",
                    subTitle = "4 排 6 座",
                    content = "时间",
                    subContent = "座位",
                ),
            ),
        ),
        ProbeVariant(
            "no_expand",
            "不自动展开：只出胶囊 / 小岛",
            IslandOptions(label = "不展开", autoExpand = false),
        ),
        ProbeVariant(
            "timeout_5m",
            "岛超时 5 分钟",
            IslandOptions(label = "超时5分", timeoutSeconds = 300),
        ),
        ProbeVariant(
            "long_text",
            "长文本 / 长胶囊",
            IslandOptions(
                label = "长文本",
                text = "这是一段用于测试岛上单行折叠与长度表现的长文本。".repeat(4),
                capsule = "长胶囊".repeat(8),
            ),
        ),
        ProbeVariant(
            "empty_text",
            "空标题 / 空正文 / 空胶囊",
            IslandOptions(label = "空文案", title = "", text = "", capsule = ""),
        ),
        ProbeVariant(
            "one_shot",
            "一次性：ongoing=false，不展开",
            IslandOptions(label = "一次性", ongoing = false, autoExpand = false),
        ),
        ProbeVariant(
            "disconnect_300",
            "断网 300ms（慢鉴权回包）",
            IslandOptions(label = "断网300", disconnectMs = 300),
        ),
    )

    fun findVariant(id: String): ProbeVariant? = variants.firstOrNull { it.id == id }

    /** 官方 HyperNotification README 的 V3 最小样例（无 business / 无 baseInfo 额外槽）。 */
    val rawOfficialSample: String = """
        {
          "protocol": 1,
          "enableFloat": true,
          "islandFirstFloat": true,
          "ticker": "超级岛通知",
          "baseInfo": {
            "type": 1,
            "title": "行程进行中",
            "content": "预计 10 分钟到达"
          },
          "param_island": {
            "islandProperty": 1,
            "bigIslandArea": {
              "imageTextInfoLeft": {
                "type": 1,
                "picInfo": { "type": 1, "pic": "miui.focus.pic_island_logo" }
              },
              "imageTextInfoRight": {
                "type": 2,
                "textInfo": { "title": "预计 10 分钟到达" }
              }
            }
          }
        }
    """.trimIndent()

    suspend fun sendRawIsland(
        context: Context,
        rawParamV2: String,
    ): String {
        val app = context.applicationContext
        cancelIsland(app)
        // 同 id 的更新不会重新浮出，先撤掉 raw 通知再发，才能看到首次发布的岛。
        runCatching {
            app.getSystemService(NotificationManager::class.java)?.cancel(IslandRawProbe.NOTIFICATION_ID)
        }
        delay(400)
        ensureProbeChannel(
            app,
            IslandRawProbe.CHANNEL_ID,
            NotificationChannelImportance.HIGH,
            sound = false,
            vibration = false,
            rebuild = true,
        )
        val result = runCatching { IslandRawProbe.publish(app, rawParamV2) }
            .getOrElse { IslandPublishResult.Failed(it.message ?: it.javaClass.simpleName) }
        val line = "Raw → $result"
        NotificationProbeLog.add(line)
        return line
    }

    @SuppressLint("NewApi")
    fun probeStatus(context: Context): ProbeStatus {
        val app = context.applicationContext
        val manager = app.getSystemService(NotificationManager::class.java)
        val permission = ContextCompat.checkSelfPermission(app, Manifest.permission.POST_NOTIFICATIONS) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
        val promoted = Build.VERSION.SDK_INT >= 36 &&
            runCatching { manager?.canPostPromotedNotifications() == true }.getOrDefault(false)
        val island = runCatching { LunoNotifier.get(app).probeIslandCapability() }
            .getOrDefault(IslandCapability.OTHER_ANDROID)
        return ProbeStatus(
            sdk = Build.VERSION.SDK_INT,
            model = "${Build.MANUFACTURER} ${Build.MODEL}",
            island = island,
            promoted = promoted,
            notificationsEnabled = NotificationManagerCompat.from(app).areNotificationsEnabled(),
            permissionGranted = permission,
        )
    }

    /** 投递一条超级岛；返回可直接展示的结果行。 */
    suspend fun sendIsland(
        context: Context,
        options: IslandOptions,
        presenter: DefaultNotificationPresenter,
    ): String {
        val app = context.applicationContext
        cancelIsland(app)
        ensureProbeChannel(
            app,
            ISLAND_CHANNEL_ID,
            NotificationChannelImportance.HIGH,
            sound = false,
            vibration = false,
            rebuild = true,
        )
        val result = runCatching { presenter.publishIsland(options.toIslandSpec(app)) }
            .getOrElse { IslandPublishResult.Failed(it.message ?: it.javaClass.simpleName) }
        val line = "岛·${options.label} → $result"
        NotificationProbeLog.add(line)
        return line
    }

    /** 投递一条标准 / 实时通知；返回门面真实落地的结果。 */
    suspend fun sendStandard(
        context: Context,
        options: StandardOptions,
        notifier: LunoNotifier,
    ): NotificationPostResult {
        val app = context.applicationContext
        val channelId = standardChannelId(options)
        ensureProbeChannel(app, channelId, options.importance, options.sound, options.vibration, rebuild = true)
        val text = if (options.longText) {
            "长正文测试：".repeat(10) + "\n第二段用于 BigText 展开。"
        } else {
            "探针正文：${options.mode.name}"
        }
        val capsule = if (options.longText) "长胶囊".repeat(10) else "探针 · ${options.mode.name}"
        val style = NotificationStyle(
            mode = options.mode,
            island = NotificationIslandStyle(
                autoExpand = true,
                expandSeconds = 5,
                keepShadeNotification = true,
                card = options.card,
            ),
            // 探针固定「第 2 个跟随强调色」：验证颜色只对岛生效，通知栏只换图标 / 文案。
            actions = NotificationActionStyle(
                slots = listOf(
                    NotificationActionSlot(source = NotificationActionSource.CALLER_FIRST),
                    NotificationActionSlot(
                        source = NotificationActionSource.CALLER_SECOND,
                        buttonStyle = NotificationActionButtonStyle.FILLED_ACCENT,
                    ),
                ),
            ),
        )
        val spec = NotificationSpec(
            kind = NotificationKind.REMINDER,
            channelOverride = NotificationChannelSpec(id = channelId, name = "通知探针"),
            notificationId = STANDARD_ID,
            content = NotificationContent(
                title = "探针 · ${options.mode.name}",
                text = text,
                capsuleText = capsule,
                bigText = if (options.longText) text else null,
            ),
            ongoing = options.ongoing,
            islandOngoing = options.ongoing,
            autoCancel = !options.ongoing,
            actions = probeActions(app, options.actions),
            progress = if (options.progress) {
                NotificationProgressSpec(count = 1, target = 3, color = 0xFFFF8A00.toInt())
            } else {
                null
            },
            category = NotificationCategory.REMINDER,
            visibility = NotificationVisibility.PRIVATE,
            showWhen = true,
            style = style,
        )
        val result = notifier.post(spec)
        NotificationProbeLog.add(
            "门面·${options.mode.name}·${options.importance.name}·sound=${options.sound}·vib=${options.vibration} → $result",
        )
        return result
    }

    /** Toast：走真实的可配置呈现器；Toast 类型预设为岛时先回桌面。 */
    fun sendToast(context: Context) {
        val text = "探针 Toast"
        val mode = runCatching {
            TuneConfig.latestAdvanced().notificationDisplay
                .styleFor(NotificationKind.PROMPT).mode
        }.getOrDefault(NotificationMode.STANDARD)
        val away = mode != NotificationMode.STANDARD
        if (away) goHome(context)
        val scope = AppContext.applicationScope
        if (scope == null) {
            NotificationProbeLog.add("Toast → 无应用级 scope")
            return
        }
        scope.launch {
            if (away) delay(AWAY_DELAY_MS)
            showActionToast(text)
            NotificationProbeLog.add("Toast·$mode → 已调用")
        }
    }

    /**
     * 验证「Toast 岛」能否展开：Toast 类型预设为超级岛时，呈现器用 `islandOngoing=true`
     * 让门面允许首发展开；这里用显式样式 + `autoExpandOverride` 单独探一次。
     */
    suspend fun sendToastIslandExpanded(
        context: Context,
        notifier: LunoNotifier,
    ): NotificationPostResult {
        val app = context.applicationContext
        val channelId = "${CHANNEL_PREFIX}toast_expanded"
        ensureProbeChannel(
            app,
            channelId,
            NotificationChannelImportance.HIGH,
            sound = false,
            vibration = false,
            rebuild = true,
        )
        val style = NotificationStyle(
            mode = NotificationMode.ISLAND,
            island = NotificationIslandStyle(
                autoExpand = true,
                expandSeconds = 3,
                keepShadeNotification = true,
            ),
        )
        val spec = NotificationSpec(
            kind = NotificationKind.PROMPT,
            channelOverride = NotificationChannelSpec(id = channelId, name = "通知探针 Toast"),
            notificationId = 8803,
            content = NotificationContent(
                title = "提示",
                text = "探针 Toast · 展开岛（islandOngoing=true）",
                capsuleText = "探针 Toast · 展开岛",
            ),
            ongoing = false,
            islandOngoing = true,
            autoExpandOverride = true,
            expandedSecondsOverride = 3,
            timeoutSeconds = 3,
            style = style,
        )
        val result = notifier.post(spec)
        NotificationProbeLog.add("Toast·展开岛 → $result")
        return result
    }

    /** 连播矩阵：每 8 秒换一个变体，发下一个前先撤掉上一个。 */
    suspend fun runMatrix(
        context: Context,
        presenter: DefaultNotificationPresenter,
    ) {
        val app = context.applicationContext
        NotificationProbeLog.add("矩阵开始：${variants.size} 个变体")
        try {
            variants.forEachIndexed { index, variant ->
                NotificationProbeLog.add("矩阵 ${index + 1}/${variants.size}：${variant.label}")
                sendIsland(app, variant.options, presenter)
                delay(MATRIX_STEP_MS)
            }
        } finally {
            cancelIsland(app)
            NotificationProbeLog.add("矩阵结束")
        }
    }

    fun cancelIsland(context: Context) {
        runCatching { context.getSystemService(NotificationManager::class.java)?.cancel(ISLAND_ID) }
    }

    fun clearChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        runCatching {
            manager.notificationChannels
                ?.filter { it.id.startsWith(CHANNEL_PREFIX) }
                ?.forEach { manager.deleteNotificationChannel(it.id) }
        }
        cancelIsland(context)
        NotificationProbeLog.add("已清理探针通道")
    }

    fun goHome(context: Context) {
        val started = runCatching {
            context.startActivity(
                Intent(Intent.ACTION_MAIN)
                    .addCategory(Intent.CATEGORY_HOME)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }.isSuccess
        if (!started) NotificationProbeLog.add("切桌面失败（后台启动被系统拒绝）")
    }

    private fun IslandOptions.toIslandSpec(context: Context): IslandNotificationSpec = IslandNotificationSpec(
        channelId = ISLAND_CHANNEL_ID,
        notificationId = ISLAND_ID,
        title = title,
        text = text,
        capsuleText = capsule,
        autoExpand = autoExpand && ongoing,
        expandedSeconds = expandSeconds,
        outerGlow = outerGlow,
        showInShade = keepShade,
        share = if (dragShare) {
            IslandShareSpec(
                title = "探针分享",
                content = "长按拖拽测试",
                shareContent = "Luno 通知探针分享文本",
            )
        } else {
            null
        },
        blockWindowMs = disconnectMs,
        timeoutSeconds = timeoutSeconds,
        card = card,
        progress = progress,
        progressPercent = progressPercent,
        ongoing = ongoing,
        accentColor = accentColor,
        backgroundColor = backgroundColor,
        contentIntentUri = Intent(context, NotificationProbeActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .toUri(Intent.URI_INTENT_SCHEME),
        actions = probeActions(context, actions),
        hint = hint?.withProbeAction(context),
    )

    private fun probeActions(context: Context, count: Int): List<NotificationActionSpec> {
        if (count <= 0) return emptyList()
        val app = context.applicationContext
        return (0 until count.coerceAtMost(2)).map { index ->
            val intent = Intent(app, NotificationProbeReceiver::class.java)
                .setAction(NotificationProbeReceiver.ACTION_CLICK)
                .putExtra(NotificationProbeReceiver.EXTRA_ACTION_INDEX, index)
            NotificationActionSpec(
                // 与真实调用方同名：系统动作形态会映射成 `miui.focus.action_done` / `_snooze`，
                // 探针才验得到 SystemUI 是否认这一族 key。
                key = if (index == 0) "done" else "snooze",
                title = if (index == 0) "动作 A" else "动作 B",
                target = NotificationActionTarget.Broadcast(intent.toUri(Intent.URI_INTENT_SCHEME)),
                // 第一个点完收起；第二个保持，验证「不收起」是否符合预期。
                collapseOnClick = index == 0,
            )
        }
    }

    /** 提示行统一挂一个探针动作：点一下广播回接收器（`hintInfo.actionInfo` 必须能落地）。 */
    private fun IslandHint.withProbeAction(context: Context): IslandHint {
        val app = context.applicationContext
        val intent = Intent(app, NotificationProbeReceiver::class.java)
            .setAction(NotificationProbeReceiver.ACTION_CLICK)
            .putExtra(NotificationProbeReceiver.EXTRA_ACTION_INDEX, 9)
        return copy(
            action = NotificationActionSpec(
                key = "miui.focus.action_hint",
                title = title,
                target = NotificationActionTarget.Broadcast(intent.toUri(Intent.URI_INTENT_SCHEME)),
                collapseOnClick = false,
            ),
        )
    }

    private fun standardChannelId(options: StandardOptions): String = "${CHANNEL_PREFIX}std_${options.importance.name.lowercase()}_${options.sound}_${options.vibration}"

    private fun ensureProbeChannel(
        context: Context,
        id: String,
        importance: NotificationChannelImportance,
        sound: Boolean,
        vibration: Boolean,
        rebuild: Boolean,
    ) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (rebuild) runCatching { manager.deleteNotificationChannel(id) }
        if (manager.getNotificationChannel(id) != null) return
        val channel = NotificationChannel(id, "通知探针", importance.toPlatform()).apply {
            description = "Luno debug notification probe"
            setShowBadge(false)
            if (!sound) setSound(null, null)
            if (!vibration) enableVibration(false)
        }
        runCatching { manager.createNotificationChannel(channel) }
    }

    private fun NotificationChannelImportance.toPlatform(): Int = when (this) {
        NotificationChannelImportance.HIGH -> NotificationManager.IMPORTANCE_HIGH
        NotificationChannelImportance.DEFAULT -> NotificationManager.IMPORTANCE_DEFAULT
        NotificationChannelImportance.LOW -> NotificationManager.IMPORTANCE_LOW
    }
}
