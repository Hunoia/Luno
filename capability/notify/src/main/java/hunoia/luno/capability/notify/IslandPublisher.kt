package hunoia.luno.capability.notify

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import hunoia.luno.config.model.notification.IslandCard
import hunoia.luno.config.model.notification.IslandCardIcon
import hunoia.luno.config.model.notification.IslandLayout
import hunoia.luno.config.model.notification.IslandLayoutSlot
import hunoia.luno.config.model.notification.IslandLogoAnim
import hunoia.luno.config.model.notification.IslandProgressMode
import hunoia.luno.config.model.notification.IslandPropertyMode
import hunoia.luno.config.model.notification.IslandTextSource
import hunoia.luno.core.domain.IslandHint
import hunoia.luno.core.domain.IslandNotificationSpec
import hunoia.luno.core.domain.NotificationActionSpec
import hunoia.luno.core.domain.NotificationActionTarget
import org.json.JSONArray
import org.json.JSONObject

/**
 * `miui.focus.param`（FocusTemplate V3）payload 构建 + 焦点通知投递事务（切 XMSF → notify → 校验窗口 → 恢复）。
 *
 * payload 约束（见 capability/notify/README.md，全部在此强制，调用方无感）：
 * - `miui.focus.param` 总长 ≤ 3072 字节（超长抛 [IllegalArgumentException]）；
 * - 布尔字段必须是 JSON 布尔（protocol=3 严格反序列化，0/1 会解析失败——实测坑）；
 * - 文本经 HTML 转义；图片默认用 app 图标，`IslandNotificationSpec.iconPath` 非空时
 *   用该 PNG（每规则提示图标），解码失败静默回退 app 图标。
 *
 * 结构参照 Xiaomi-SuperIsland-Playground / InstallerX-Revived（均已核对源码）。
 * 展开大岛卡片的排版见 [IslandCard]（图标位置 / 文本行 / 分割线 / 底部提示）。
 */
internal class IslandPublisher(
    private val appContext: Context,
    private val gate: XmsfGate,
    /** 校验窗口毫秒数；默认 220，调试可调（HyperOS 鉴权回包时序实测可变）。 */
    private val validationWindowMs: Long = VALIDATION_WINDOW_MS,
) {
    /**
     * 投递事务：block XMSF → notify → [VALIDATION_WINDOW_MS] 校验 → restore。
     * 全程阻塞，调用方保证不在主线程；[PROCESS_LOCK] 保证进程内（即使有多个 presenter 实例）
     * 同一时刻只有一个绕过事务，否则一个事务的 restore 会在另一个事务发布中途放开网络。
     * 校验窗口内通知被撤回 → [Result.Rejected]。
     */
    fun postWithValidation(spec: IslandNotificationSpec): Result = postWithValidationInternal(spec, rawParamV2 = null)

    /** debug 探针专用：用原始 `param_v2` 走同一套绕过 / 校验事务。 */
    internal fun postWithValidationRaw(
        spec: IslandNotificationSpec,
        rawParamV2: String,
    ): Result = postWithValidationInternal(spec, rawParamV2)

    private fun postWithValidationInternal(
        spec: IslandNotificationSpec,
        rawParamV2: String?,
    ): Result {
        synchronized(PROCESS_LOCK) {
            val blockMs = resolveBlockWindowMs(spec)
            if (!gate.block()) return Result.BypassUnavailable
            var restored = false
            try {
                notificationManager().notify(
                    spec.notificationId,
                    if (rawParamV2 == null) buildNotification(spec) else buildNotificationRaw(spec, rawParamV2),
                )
                // 断网只服务 SystemUI 的鉴权：够它发起并失败就行，不必一直断着。
                Thread.sleep(blockMs)
                restoreOrThrow()
                restored = true
                // 恢复网络后再等一小段：鉴权回包与「撤回」都要在这段里落定，否则会把
                // 被撤回的岛误判成 Posted（或把正常岛误判成 Rejected）。
                Thread.sleep(AFTER_RESTORE_VALIDATION_MS)
                return if (isActive(spec.notificationId)) Result.Posted else Result.Rejected
            } catch (error: InterruptedException) {
                Thread.currentThread().interrupt()
                throw error
            } finally {
                if (!restored) restoreOrThrow()
            }
        }
    }

    private fun resolveBlockWindowMs(spec: IslandNotificationSpec): Long = blockWindowMs(spec.blockWindowMs, validationWindowMs)

    private fun restoreOrThrow() {
        if (!gate.restore()) {
            throw IllegalStateException("xmsf gate restore failed; global net rule may be left blocked")
        }
    }

    /**
     * 鉴权预热事务：block → notify → 短睡 → cancel → restore（不走校验窗口）。
     *
     * 目的不是让用户看到通知，而是逼 SystemUI 跑完一次焦点鉴权并把结果缓住，
     * 之后真实提醒不必再等 XMSF 回包（首次投递常因鉴权慢而被当成撤回）。
     * 返回 false = 绕过不可用或发布失败（非致命，调用方忽略）。
     */
    fun warmup(spec: IslandNotificationSpec): Boolean = synchronized(PROCESS_LOCK) {
        transact {
            notificationManager().notify(spec.notificationId, buildNotification(spec))
            Thread.sleep(WARMUP_WINDOW_MS)
            notificationManager().cancel(spec.notificationId)
            true
        } == true
    }

    /**
     * 绕过事务骨架：block → [block] → restore；返回 null = 绕过不可用。
     *
     * restore 失败抛错（调用方映射为 Failed）：投递结果不可信，且不留全局断网继续发布。
     */
    private inline fun <T : Any> transact(block: () -> T): T? {
        if (!gate.block()) return null
        return try {
            block()
        } catch (error: InterruptedException) {
            Thread.currentThread().interrupt()
            throw error
        } finally {
            if (!gate.restore()) {
                throw IllegalStateException("xmsf gate restore failed; global net rule may be left blocked")
            }
        }
    }

    private fun notificationManager() = appContext.getSystemService(android.app.NotificationManager::class.java)!!

    private fun isActive(id: Int): Boolean = runCatching {
        notificationManager().activeNotifications.any { it.id == id }
    }.getOrDefault(false)

    internal fun buildNotification(spec: IslandNotificationSpec): Notification = buildNotification(spec, rawParamV2 = null)

    /** debug 探针专用：直接把 `param_v2` 换成原始 JSON（不再组装内置组件）。 */
    internal fun buildNotificationRaw(
        spec: IslandNotificationSpec,
        rawParamV2: String,
    ): Notification = buildNotification(spec, rawParamV2)

    private fun buildNotification(
        spec: IslandNotificationSpec,
        rawParamV2: String?,
    ): Notification {
        val accent = spec.accentColor
        val accentHtml = accent?.let(::colorToHtml)
        val customIcon = hunoia.luno.bridge.ui.loadNotificationIcon(spec.iconPath)
        val logoIcon = customIcon ?: Icon.createWithResource(appContext, appIconRes())
        val logoKey = KEY_LOGO
        // 按钮（textButton + miui.focus.actions）一次构建。
        val builtActions = actionsBundle(spec)

        val generatedParamV2 =
            JSONObject()
                .put("protocol", 1)
                .put("business", BUSINESS_NAME)
                .put("ticker", escapeHtml(spec.tickerText.ifBlank { spec.capsuleText.ifBlank { spec.title } }))
                .put("tickerPic", logoKey)
                .apply {
                    if (spec.aodTitle.isNotBlank()) {
                        put("aodTitle", escapeHtml(spec.aodTitle))
                        put("aodPic", logoKey)
                    }
                }
                // 保持通知可更新：不可更新的焦点通知被 SystemUI 视为一次性，点击即收走。
                .put("updatable", spec.updatable)
                .put("reopen", "close")
                // 浮出开关必须同值（README「浮出开关必须同值」）：enableFloat / islandFirstFloat
                // （及 extras 的 miui.enableFloat / miui.island.firstFloat）都写 spec.autoExpand。
                // enableFloat=false 时小岛胶囊照常出现、只是不展开（真机复核；旧结论
                // 「首发 noFloat 就不出胶囊」不成立）。曾把 enableFloat 恒 true 只让
                // islandFirstFloat 跟随开关 → 自动展开开关拨了没反应。
                .put("enableFloat", spec.autoExpand)
                .put("islandFirstFloat", spec.autoExpand)
                // 焦点通知默认可能不进通知栏；习惯提醒的正文与「完成」按钮还要在那里。
                .put("isShowNotification", spec.showInShade)
                .apply {
                    if (spec.outerGlow) put("outEffectSrc", OUT_EFFECT_OUTER_GLOW)
                    if (spec.timeoutSeconds > 0) {
                        // `timeout` 单位是分钟（islandTimeout 才是秒），统一按秒值换算。
                        put("timeout", islandTimeoutMinutes(spec.timeoutSeconds))
                    }
                    // 背景只认 backgroundColor：强调色（习惯色）只用于标题 / 高亮，不当背景。
                    spec.backgroundColor?.let { bg ->
                        put(
                            "bgInfo",
                            JSONObject().put("type", 1).put("colorBg", colorToHtml(bg)),
                        )
                    }
                }.apply {
                    // 主卡组件：左图标 = `iconTextInfo`，右图标 / 分割线 / 底部提示 / 进度 = `baseInfo`
                    // + `hintInfo` + `progressInfo`（纯函数组装，JVM 单测直接断言 JSON）。
                    val card = islandCardJson(spec, accentHtml, logoKey)
                    card.keys().forEach { key -> put(key, card.get(key)) }
                }.put("param_island", islandPayload(spec, accentHtml))
                .apply {
                    // 只有整行动作才写 textButton；仅提示行标签时整行必须留空，
                    // 否则空数组会把岛撑成一行空按钮。
                    if (builtActions != null && spec.actions.isNotEmpty()) {
                        put("textButton", actionsPayload(spec))
                    }
                }

        val paramV2 = rawParamV2?.let(::JSONObject) ?: generatedParamV2

        val payload =
            JSONObject()
                .put("type", FOCUS_V3_SERIAL_NAME)
                .put("param_v2", paramV2)
                .toString()
        val bytes = payload.toByteArray(Charsets.UTF_8)
        require(bytes.size <= MAX_FOCUS_PARAM_BYTES) {
            "focus payload too large: $bytes bytes (limit $MAX_FOCUS_PARAM_BYTES)"
        }

        val pics =
            android.os.Bundle().apply {
                putParcelable(logoKey, logoIcon)
            }

        val builder = Notification
            .Builder(appContext, spec.channelId)
            .setSmallIcon(logoIcon)
            .setContentTitle(spec.title)
            .setContentText(spec.text.ifBlank { " " })
            .setContentIntent(contentIntent(spec))
            .setCategory(LunoNotifier.categoryOf(spec.shade.category))
            .setVisibility(LunoNotifier.visibilityOf(spec.shade.visibility))
            .setOngoing(spec.ongoing)
            .setOnlyAlertOnce(spec.shade.alertOnce)
            .setShowWhen(spec.shade.showWhen)
            .setAutoCancel(!spec.ongoing)
            .apply {
                // 一次性事件在岛超时后把通知也收走，避免通知栏留一条不可点的旧失败。
                if (!spec.ongoing && spec.timeoutSeconds > 0) {
                    setTimeoutAfter(spec.timeoutSeconds * 1000L)
                }
                // 静默首次投递（开机补弹）：清掉声音与震动。setOnlyAlertOnce 只抑制
                // 同 id 的重复提醒，首次仍会响；平台 Builder 没有 setSilent，
                // 直接拆 defaults / 声音 / 震动三处。
                if (spec.shade.silent) {
                    setDefaults(0)
                    setSound(null, null)
                    setVibrate(longArrayOf())
                }
                spec.shade.groupKey?.let { setGroup(it) }
                spec.shade.color?.let { setColor(it) } ?: accent?.let { setColor(it) }
                hunoia.luno.bridge.ui
                    .loadNotificationIconBitmap(spec.shade.largeIconPath)
                    ?.let { setLargeIcon(it) }
            }
            .addExtras(
                android.os.Bundle().apply {
                    putString(FOCUS_PARAM, payload)
                    putBundle(FOCUS_PICS, pics)
                    builtActions?.let { putBundle(FOCUS_ACTIONS, it) }
                    putBoolean(ISLAND_UPDATE_NO_FLOAT, !spec.autoExpand)
                    putBoolean(ISLAND_FIRST_FLOAT, spec.autoExpand)
                    // 与 param_v2.enableFloat 同口径（浮出开关必须同值）。
                    putBoolean(MIUI_ENABLE_FLOAT, spec.autoExpand)
                },
            )
        return builder.build()
    }

    private fun islandPayload(
        spec: IslandNotificationSpec,
        accentHtml: String?,
    ): JSONObject = JSONObject()
        // 「操作为主」：岛上有按钮时用 2；信息展示为主（无按钮，如备份失败）时用 1。
        // 预设可以把 islandProperty 固定成 1 / 2（实验项）。
        .put("islandProperty", islandProperty(spec))
        .put("islandOrder", spec.islandOrder)
        .put("islandPriority", 2)
        .put("dismissIsland", spec.dismissIsland)
        .put("needCloseAnimation", spec.needCloseAnimation)
        .put("maxSize", spec.maxSize)
        // 首帧展开后大岛停留秒数；0 = 不展开（此时 islandFirstFloat 也是 false）。
        .put("expandedTime", if (spec.autoExpand) expandedSeconds(spec.expandedSeconds) else 0)
        // 长按岛卡片拖拽分享：三段纯文本（预览卡 + 最终插入文本）。
        .apply {
            spec.share?.let { share ->
                put(
                    "shareData",
                    JSONObject()
                        .put("title", share.title.take(SHARE_TEXT_MAX))
                        .put("content", share.content.take(SHARE_CONTENT_MAX))
                        .put("shareContent", share.shareContent.take(SHARE_TEXT_MAX * 5)),
                )
            }
        }.apply { accentHtml?.let { put("highlightColor", it) } }
        .put("bigIslandArea", islandCollapsedArea(spec, KEY_LOGO))
        .put("smallIslandArea", islandSmallArea(spec, KEY_LOGO)).apply {
            if (spec.timeoutSeconds > 0) {
                put("islandTimeout", islandTimeoutSeconds(spec.timeoutSeconds))
            }
        }

    /** `islandProperty`：预设固定值优先，AUTO 时按有无按钮推断。 */
    private fun islandProperty(spec: IslandNotificationSpec): Int = when (spec.islandProperty) {
        IslandPropertyMode.INFO -> 1
        IslandPropertyMode.ACTION -> 2
        IslandPropertyMode.AUTO -> if (spec.actions.isEmpty()) 1 else 2
    }

    private fun actionsPayload(spec: IslandNotificationSpec): JSONArray = JSONArray().apply {
        spec.actions.take(MAX_ISLAND_ACTIONS).forEach { action ->
            put(
                JSONObject()
                    // `action` 引用 miui.focus.actions Bundle 里的 [Notification.Action]（键同名）。
                    .put("type", ACTION_TYPE_TEXT)
                    .put("action", action.key)
                    .put("actionTitle", escapeHtml(action.title))
                    // SystemUI 按这个值决定用 action 的 PendingIntent 拉起（而不是把 actionIntent 当 URI）。
                    .put("actionIntentType", ACTION_INTENT_TYPE_PENDING)
                    // 动作可以声明「不收起岛」：+1 这类要留在原地展示进度变化。
                    .put("clickWithCollapse", action.collapseOnClick ?: spec.defaultCollapseOnClick)
                    .apply {
                        // 颜色只对超级岛生效；两个主题用同一值（协议没有按主题分别取样的入口）。
                        action.bgColor?.let {
                            put("actionBgColor", colorToHtml(it))
                            put("actionBgColorDark", colorToHtml(it))
                        }
                        action.titleColor?.let {
                            put("actionTitleColor", colorToHtml(it))
                            put("actionTitleColorDark", colorToHtml(it))
                        }
                    },
            )
        }
    }

    /**
     * `miui.focus.actions`：[Notification.Action] 与 `textButton[i].action` 同名对应。
     *
     * **必须是 `Notification.Action`（含有效 Icon），不能是裸 PendingIntent**——
     * SystemUI 按 Action 取 `actionIntent` 落地；直接放 PendingIntent 时按钮渲染正常
     * 但点击无任何反应（实测无广播、无异常日志）。
     */
    private fun actionsBundle(spec: IslandNotificationSpec): android.os.Bundle? {
        val taken = spec.actions.take(MAX_ISLAND_ACTIONS)
        if (taken.isEmpty() && spec.hint?.action == null) return null
        val fallback = Icon.createWithResource(appContext, appIconRes())
        val bundle = android.os.Bundle()
        taken.forEachIndexed { index, action ->
            val icon = action.iconPath?.let { hunoia.luno.bridge.ui.loadNotificationIcon(it) } ?: fallback
            val pending = actionPendingIntent(spec.notificationId, index, action)
                ?: return@forEachIndexed
            bundle.putParcelable(
                action.key,
                Notification.Action.Builder(icon, action.title, pending).build(),
            )
        }
        // 提示行标签动作（hintInfo.actionInfo）与 textButton 同一 Bundle 查找；下标顺延，
        // 避免与整行动作的 requestCode 撞车。
        spec.hint?.action?.let { action ->
            val icon = action.iconPath?.let { hunoia.luno.bridge.ui.loadNotificationIcon(it) } ?: fallback
            val pending = actionPendingIntent(spec.notificationId, taken.size, action) ?: return@let
            bundle.putParcelable(
                action.key,
                Notification.Action.Builder(icon, action.title, pending).build(),
            )
        }
        return bundle.takeIf { it.isEmpty().not() }
    }

    /** 契约层不携带 PendingIntent（见 [NotificationActionTarget]），统一由编码器构建。 */
    private fun actionPendingIntent(
        notificationId: Int,
        index: Int,
        action: NotificationActionSpec,
    ): PendingIntent? = NotificationActionIntents.pendingIntent(appContext, notificationId, index, action)

    private fun contentIntent(spec: IslandNotificationSpec): PendingIntent? {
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

    private fun appIconRes(): Int = appContext.applicationInfo.icon.takeIf { it != 0 }
        ?: android.R.drawable.sym_def_app_icon

    private fun escapeHtml(value: String): String = islandEscapeHtml(value)

    private fun colorToHtml(color: Int): String = islandColorHtml(color)

    internal sealed interface Result {
        data object Posted : Result

        data object Rejected : Result

        data object BypassUnavailable : Result
    }

    internal companion object {
        /** 进程内事务锁：跨 presenter 实例串行化 XMSF 绕过（block → notify → restore）。 */
        val PROCESS_LOCK = Any()

        const val FOCUS_PARAM = "miui.focus.param"
        const val FOCUS_PICS = "miui.focus.pics"
        const val FOCUS_ACTIONS = "miui.focus.actions"
        const val KEY_LOGO = "miui.focus.pic_island_logo"
        const val BUSINESS_NAME = "custom_island"
        const val ISLAND_UPDATE_NO_FLOAT = "miui.island.updateNoFloat"
        const val ISLAND_FIRST_FLOAT = "miui.island.firstFloat"
        const val MIUI_ENABLE_FLOAT = "miui.enableFloat"

        /** protocol=3 严格反序列化的 V3 模板序列名（xzakota focus-api 同值镜像）。 */
        const val FOCUS_V3_SERIAL_NAME =
            "com.xzakota.hyper.notification.focus.FocusNotification.FocusTemplateFactory.V3"

        const val VALIDATION_WINDOW_MS = 220L

        /** 恢复网络后的校验等待：抓「SystemUI 有没有撤回」。 */
        const val AFTER_RESTORE_VALIDATION_MS = 120L

        const val MIN_BLOCK_WINDOW_MS = 50L
        const val MAX_BLOCK_WINDOW_MS = 2_000L

        /** 预热事务的驻留窗口：够 SystemUI 发起鉴权，又不至于真被用户看到。 */
        const val WARMUP_WINDOW_MS = 120L
        const val MAX_FOCUS_PARAM_BYTES = 3_072
        const val MAX_ISLAND_ACTIONS = 2

        /** `baseInfo.type`：2 = 主要文本在前（标题在上、正文在下）。 */
        const val BASE_INFO_TYPE = 2

        /** `hintInfo.type`：1 = 显示次要文本（卡片底部提示行）。 */
        const val HINT_TYPE_TEXT = 1

        /** actionIntentType：1 = 用 `miui.focus.actions` 里的 PendingIntent（2 = 用 actionIntent URI）。 */
        const val ACTION_INTENT_TYPE_PENDING = 1

        /** `hintInfo.actionInfo.actionIntentType`：1 = 拉起 Activity，2 = 发广播。 */
        const val ACTION_INTENT_TYPE_ACTIVITY = 1
        const val ACTION_INTENT_TYPE_BROADCAST = 2

        /** textButton 组件类型：2 = 文字按钮。 */
        const val ACTION_TYPE_TEXT = 2

        /** 进度条默认颜色（`colorProgress` 必填；没有强调色时用它）。 */
        const val DEFAULT_PROGRESS_COLOR = "#FF3D7EFF"

        /** 外发光 effect 名（SystemUI 侧图片预置）。 */
        const val OUT_EFFECT_OUTER_GLOW = "outer_glow"

        /** 拖拽分享文本上限（与 LinkGo 同口径：title 32 / content 80 / shareContent 500）。 */
        const val SHARE_TEXT_MAX = 32
        const val SHARE_CONTENT_MAX = 80
    }
}

/** 岛超时上限 12 小时：小时级 payload 字段（秒 / 分钟）共用同一封顶。 */
private const val MAX_ISLAND_TIMEOUT_SECONDS = 43_200

/**
 * 按 [IslandTextSource] 取该来源的原文（不回退）；调用方决定缺文案的处理：
 * 主行走「来源 → 胶囊摘要 → 标题」链（现状口径 `capsuleText.ifBlank { title }` 的推广），
 * 副行缺文案直接省略（回退胶囊摘要会与主行重复，是噪音）。
 */
internal fun islandSourceText(
    source: IslandTextSource,
    spec: IslandNotificationSpec,
): String = when (source) {
    IslandTextSource.CAPSULE -> spec.capsuleText
    IslandTextSource.TITLE -> spec.title
    IslandTextSource.TEXT -> spec.text
    IslandTextSource.NONE -> ""
}

/** 主行的缺文案回退链：选定来源 → 胶囊摘要 → 标题（现状口径的推广）。 */
internal fun islandTitleText(source: IslandTextSource, spec: IslandNotificationSpec): String {
    val chosen = islandSourceText(source, spec)
    if (chosen.isNotBlank()) return chosen
    return spec.capsuleText.ifBlank { spec.title }
}

/**
 * 主卡组件 JSON（`iconTextInfo` / `baseInfo` / `hintInfo`）：文件级纯函数，JVM 单测直接断言。
 *
 * 实测约束（2026-12 HyperOS 4）：卡片正文由这两个主卡组件渲染，`bigIslandArea` 的左右
 * 图文块只决定「出不出浮岛」。`iconTextInfo` 带左应用图标；`baseInfo` 才能放
 * `picFunction`（右侧功能图标）、`showDivider` 与副行配色，两者同写会互相压制图标槽，
 * 因此按 [IslandCard.icon] 三选一（左 / 右 / 无图标纯文本）。默认排版（左图标 / 无分割线 /
 * 无提示）不写 `baseInfo`。
 */
internal fun islandCardJson(
    spec: IslandNotificationSpec,
    accentHtml: String?,
    logoKey: String,
): JSONObject {
    val card = spec.card
    val progress = islandProgressJson(spec, accentHtml)
    val json = JSONObject()
    when (card.icon) {
        IslandCardIcon.LEFT -> {
            json.put("iconTextInfo", islandIconTextInfoJson(spec, accentHtml, logoKey))
            // 进度条要 `baseInfo` 卡才会渲染（实测：只有 iconTextInfo 时顶层 progressInfo 不出）。
            if (card.divider || card.hint.isNotBlank() || progress != null) {
                json.put("baseInfo", islandBaseInfoJson(spec, accentHtml, logoKey))
            }
        }

        IslandCardIcon.RIGHT, IslandCardIcon.NONE -> json.put("baseInfo", islandBaseInfoJson(spec, accentHtml, logoKey))
    }
    progress?.let { json.put("progressInfo", it) }
    val hint = spec.hint
    if (hint != null) {
        json.put("hintInfo", islandHintJson(hint, logoKey))
    } else if (card.hint.isNotBlank()) {
        json.put(
            "hintInfo",
            JSONObject().put("type", IslandPublisher.HINT_TYPE_TEXT).put("title", islandEscapeHtml(card.hint)),
        )
    }
    return json
}

/**
 * `hintInfo`：底部提示行（字段见官方《小米超级岛模板库》「按钮组件 2 / 3」）。
 *
 * - [IslandHint.TYPE_TAG]（1）：主要文本 + 图文特殊标签（`content` 标签文字、
 *   `picContent` 图标、`colorContentBg` 底色）+ 动作；
 * - [IslandHint.TYPE_ROUND_BUTTON]（2）：`title` / `subTitle` 两行主要文本 +
 *   `content` / `subContent` 两段前置文本 + 动作。
 *
 * 底色两条口径（`colorContentBg` 与 `actionInfo.actionBgColor`）同值时都写，避免押错。
 */
internal fun islandHintJson(hint: IslandHint, logoKey: String): JSONObject = JSONObject()
    .put("type", hint.type)
    .put("title", islandEscapeHtml(hint.title))
    .apply {
        val action = hint.action
        val hintBg = hint.bgColor
        if (hint.type == IslandHint.TYPE_ROUND_BUTTON) {
            if (hint.subTitle.isNotBlank()) put("subTitle", islandEscapeHtml(hint.subTitle))
            if (hint.content.isNotBlank()) put("content", islandEscapeHtml(hint.content))
            if (hint.subContent.isNotBlank()) put("subContent", islandEscapeHtml(hint.subContent))
            if (hintBg != null) {
                put("colorContentBg", islandColorHtml(hintBg))
            }
        } else {
            // 标签只写 `content` 文本 + `colorContentBg`，**不带 `picContent`**
            // （带图标会走另一条渲染路径）。
            if (hint.content.isNotBlank()) put("content", islandEscapeHtml(hint.content))
            if (hintBg != null) {
                val bg = islandColorHtml(hintBg)
                put("colorContentBg", bg)
                // 标签文字色：深底配白字，动作自带文字色优先。
                val text = action?.titleColor ?: 0xFFFFFFFF.toInt()
                put("colorContent", islandColorHtml(text))
                put("colorContentDark", islandColorHtml(text))
            }
        }
        action?.let {
            put(
                "actionInfo",
                JSONObject().put("action", it.key)
                    .put("actionTitle", islandEscapeHtml(it.title))
                    .put("actionIntentType", IslandPublisher.ACTION_INTENT_TYPE_PENDING)
                    .apply {
                        hintBg?.let {
                            val bg = islandColorHtml(it)
                            put("actionBgColor", bg)
                            put("actionBgColorDark", bg)
                        }
                        it.titleColor?.let {
                            val text = islandColorHtml(it)
                            put("actionTitleColor", text)
                            put("actionTitleColorDark", text)
                        }
                    },
            )
        }
    }

/** 卡片主行颜色：显式 `titleColor` 优先，否则跟随强调色（都没设就不写键）。 */
private fun JSONObject.putTitleColors(card: IslandCard, accentHtml: String?) {
    card.titleColor?.let {
        val html = islandColorHtml(it)
        put("colorTitle", html)
        put("colorTitleDark", html)
    } ?: accentHtml?.let { put("colorTitle", it).put("colorTitleDark", it) }
}

/** 卡片副行颜色（`colorContent`）；只显式设置时才写。 */
private fun JSONObject.putContentColors(card: IslandCard) {
    card.contentColor?.let {
        val html = islandColorHtml(it)
        put("colorContent", html)
        put("colorContentDark", html)
    }
}

/** 岛内颜色统一 `#RRGGBB`（SystemUI 只认这一种写法）。 */
internal fun islandColorHtml(color: Int): String = "#%02X%02X%02X".format(
    java.util.Locale.US,
    (color shr 16) and 0xFF,
    (color shr 8) and 0xFF,
    color and 0xFF,
)

/** `iconTextInfo`：左应用图标 + 主行 + 副行。 */
private fun islandIconTextInfoJson(
    spec: IslandNotificationSpec,
    accentHtml: String?,
    logoKey: String,
): JSONObject = JSONObject()
    .put("title", islandEscapeHtml(islandTitleText(spec.card.titleSource, spec)))
    .apply {
        val subtitle = islandSubtitleText(spec)
        if (subtitle.isNotBlank()) put("content", islandEscapeHtml(subtitle))
    }
    .put("animIconInfo", JSONObject().put("type", 0).put("src", logoKey))
    .apply {
        putTitleColors(spec.card, accentHtml)
        putContentColors(spec.card)
    }

/**
 * 岛内进度条（`param_v2.progressInfo`）：只有**顶层**组件会渲染（2026-12 实测），
 * 挂到 `bigIslandArea` 下不出。颜色跟随强调色（未设则不染色）。
 */
internal fun islandProgressJson(
    spec: IslandNotificationSpec,
    accentHtml: String?,
): JSONObject? {
    val progress = spec.progress
    val percent = when (progress.mode) {
        IslandProgressMode.OFF -> return null
        IslandProgressMode.FIXED -> progress.fixedPercent
        IslandProgressMode.FOLLOW -> spec.progressPercent ?: return null
    }.coerceIn(0, 100)
    // `colorProgress` 是必填项：缺失时整个 progressInfo 被 SystemUI 丢掉（实测不报错、不渲染），
    // 所以没有强调色也必须给默认色。
    return JSONObject()
        .put("progress", percent)
        .put("colorProgress", accentHtml ?: IslandPublisher.DEFAULT_PROGRESS_COLOR)
}

/** `baseInfo{type:2}`：标题在上、正文在下；可选右侧功能图标与分割线（[IslandCardIcon.NONE] 为纯文本卡）。 */
private fun islandBaseInfoJson(
    spec: IslandNotificationSpec,
    accentHtml: String?,
    logoKey: String,
): JSONObject = JSONObject()
    .put("type", IslandPublisher.BASE_INFO_TYPE)
    .put("title", islandEscapeHtml(islandTitleText(spec.card.titleSource, spec)))
    .apply {
        val subtitle = islandSubtitleText(spec)
        if (subtitle.isNotBlank()) put("content", islandEscapeHtml(subtitle))
    }
    .apply {
        // 纯文本卡（NONE）不写 picFunction：baseInfo 不带图标槽，即「无图标」。
        if (spec.card.icon == IslandCardIcon.RIGHT) put("picFunction", logoKey)
        if (spec.card.divider) put("showDivider", true)
        if (spec.card.divider && spec.card.contentDivider) put("showContentDivider", true)
    }
    .apply {
        putTitleColors(spec.card, accentHtml)
        putContentColors(spec.card)
    }

/**
 * 收起态浮岛（`param_island.bigIslandArea`）：按 [IslandLayout] 逐槽组装
 * `imageTextInfoLeft` / `imageTextInfoRight`。
 *
 * - 左块 `type:1`（图标 + 可选 `textInfo`）；右块 `TEXT` 用 `type:3`，`ICON` 用 `type:2`。
 * - 左右都为空时回退默认版式：空 `bigIslandArea` 会让浮岛拿不到图文组件。
 * - 文本行按 [IslandLayout.titleSource] / [IslandLayout.subtitleSource] 取；主行缺文案
 *   回退「胶囊摘要 → 标题」，副行缺文案直接省略；文本一律单行化。
 * - **只管收起态**：展开大卡由 [islandCardJson] 的主卡组件渲染。
 */
internal fun islandCollapsedArea(spec: IslandNotificationSpec, logoKey: String): JSONObject {
    val layout = spec.layout
    val effective = if (layout.left == IslandLayoutSlot.NONE && layout.right == IslandLayoutSlot.NONE) {
        IslandLayout.DEFAULT
    } else {
        layout
    }
    val title = islandSingleLine(islandTitleText(effective.titleSource, spec))
    return JSONObject().apply {
        if (effective.left != IslandLayoutSlot.NONE) {
            put("imageTextInfoLeft", islandCollapsedLeftBlock(effective, spec, title, logoKey))
        }
        if (effective.right != IslandLayoutSlot.NONE) {
            put("imageTextInfoRight", islandCollapsedRightBlock(effective, spec, title, logoKey))
        }
    }
}

/** 左块：`type:1` 图文块；ICON 只给 `picInfo`，ICON_TEXT / TEXT 给 `textInfo`。 */
private fun islandCollapsedLeftBlock(
    layout: IslandLayout,
    spec: IslandNotificationSpec,
    title: String,
    logoKey: String,
): JSONObject = JSONObject()
    .put("type", 1)
    .apply {
        if (layout.left == IslandLayoutSlot.ICON || layout.left == IslandLayoutSlot.ICON_TEXT) {
            put("picInfo", islandPicInfo(logoKey, spec.logoAnim))
        }
        if (layout.left == IslandLayoutSlot.ICON_TEXT || layout.left == IslandLayoutSlot.TEXT) {
            put("textInfo", islandCollapsedTextInfo(layout, spec, title))
        }
    }

/** 右块：TEXT 用 `type:3`（纯文本）；ICON 用 `type:2` + `picInfo`。 */
private fun islandCollapsedRightBlock(
    layout: IslandLayout,
    spec: IslandNotificationSpec,
    title: String,
    logoKey: String,
): JSONObject = when (layout.right) {
    IslandLayoutSlot.ICON -> JSONObject()
        .put("type", 2)
        .put("picInfo", JSONObject().put("type", 1).put("pic", logoKey))

    else -> JSONObject()
        .put("type", 3)
        .put("textInfo", islandCollapsedTextInfo(layout, spec, title))
}

/** 收起态图文块内的文本行：主行 [title] + 可选副行（`content`，单行化）。 */
private fun islandCollapsedTextInfo(
    layout: IslandLayout,
    spec: IslandNotificationSpec,
    title: String,
): JSONObject = JSONObject()
    .apply {
        if (layout.frontTitle.isNotBlank()) put("frontTitle", islandEscapeHtml(layout.frontTitle))
    }
    .put("title", islandEscapeHtml(title))
    .apply {
        if (spec.card.narrowFont) put("narrowFont", true)
        if (layout.highlightColor) put("showHighlightColor", true)
        val subtitle = layout.subtitleSource
            .takeIf { it != IslandTextSource.NONE }
            ?.let { islandSingleLine(islandSourceText(it, spec)) }
            .orEmpty()
        if (subtitle.isNotBlank()) put("content", islandEscapeHtml(subtitle))
    }

/** 副行文案：按 [IslandCard.subtitleSource] 取并单行化；`NONE` = 空（卡内单行）。 */
internal fun islandSubtitleText(spec: IslandNotificationSpec): String {
    val source = spec.card.subtitleSource
    if (source == IslandTextSource.NONE) return ""
    return islandSingleLine(islandSourceText(source, spec))
}

/** 岛上文本一律单行：连续空白（含换行）折成单个空格（archive §15「岛上单行文案」）。 */
private fun islandSingleLine(text: String): String = text.replace(Regex("\\s+"), " ").trim()

/** HTML 转义（payload 内文本统一走它；类内 `escapeHtml` 也委托这里，单一实现）。 */
private fun islandEscapeHtml(value: String): String = value
    .replace("&", "&amp;")
    .replace("<", "&lt;")
    .replace(">", "&gt;")

/**
 * `param_island.islandTimeout`：秒，0 = 不设超时。
 *
 * 超过上限的配置按上限算，不向少量超时的调用方报错（超时不是安全边界）。
 */
internal fun islandTimeoutSeconds(configuredSeconds: Int): Int = configuredSeconds.coerceIn(0, MAX_ISLAND_TIMEOUT_SECONDS)

/**
 * `param_v2.timeout`：**分钟**（系统按分钟读）。向上取整，不缩短用户选定的超时。
 *
 * 两个字段必须同源换算：曾直接对秒值做分钟封顶，13 分钟以上的配置全被截成
 * 12 分钟，与 `islandTimeout` 不一致。
 */
internal fun islandTimeoutMinutes(configuredSeconds: Int): Long = (islandTimeoutSeconds(configuredSeconds) + 59) / 60L

/** 大岛停留秒数：限制在可感知且有界的区间（0 = 不展开）。 */
internal fun expandedSeconds(configuredSeconds: Int): Int = configuredSeconds.coerceIn(1, 60)

/**
 * 断网时长：spec 值优先（设置页「断网时间」），否则用发布器构造参数（调试窗口）。
 * 限制在 50..2000ms：低于 50 基本赶不上鉴权，高于 2s 只是白断网。
 */
internal fun blockWindowMs(
    configuredMs: Int,
    fallbackMs: Long,
): Long = configuredMs
    .takeIf { it > 0 }
    ?.toLong()
    ?.coerceIn(IslandPublisher.MIN_BLOCK_WINDOW_MS, IslandPublisher.MAX_BLOCK_WINDOW_MS)
    ?: fallbackMs

/**
 * 最小化小岛（`param_island.smallIslandArea`）：默认只有图标；配了右侧文字 / 图标时改走
 * `imageTextInfoRight{type:6}`（文字 + `picInfo{type:4}`）。
 */
internal fun islandSmallArea(spec: IslandNotificationSpec, logoKey: String): JSONObject {
    val area = spec.smallArea
    if (area.titleSource == IslandTextSource.NONE && !area.showIcon) {
        return JSONObject().put("picInfo", islandPicInfo(logoKey, spec.logoAnim))
    }
    val text = islandSingleLine(islandSourceText(area.titleSource, spec))
    return JSONObject().put(
        "imageTextInfoRight",
        JSONObject()
            .put("type", 6)
            .apply {
                if (text.isNotBlank()) {
                    put(
                        "textInfo",
                        JSONObject()
                            .put("title", islandEscapeHtml(text))
                            .put("showHighlightColor", spec.layout.highlightColor)
                            .put("narrowFont", spec.card.narrowFont),
                    )
                }
                if (area.showIcon) put("picInfo", JSONObject().put("type", 4).put("pic", logoKey))
            },
    )
}

/** `picInfo`：图标 + 可选动效（`loop` / `autoplay` / `number`）。 */
internal fun islandPicInfo(logoKey: String, anim: IslandLogoAnim): JSONObject = JSONObject()
    .put("type", 1)
    .put("pic", logoKey)
    .apply {
        if (anim.loop) put("loop", true)
        if (anim.autoplay) put("autoplay", true)
        if (anim.frames > 0) put("number", anim.frames)
    }
