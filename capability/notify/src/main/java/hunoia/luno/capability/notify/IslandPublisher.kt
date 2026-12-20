package hunoia.luno.capability.notify

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import hunoia.luno.bridge.ui.assertNotMainThread
import hunoia.luno.config.model.notification.IslandCard
import hunoia.luno.core.domain.IslandNotificationSpec
import hunoia.luno.core.domain.NotificationActionSpec
import hunoia.luno.core.domain.NotificationActionTarget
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
    ): Result = synchronized(PROCESS_LOCK) {
        assertNotMainThread("IslandPublisher.postWithValidation") // 登记例外：鉴权事务靠 sleep 等待，只能跑在后台线程
        val blockMs = blockWindowMs(spec.blockWindowMs, validationWindowMs)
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
        assertNotMainThread("IslandPublisher.warmup")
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

        val includeTextButton = builtActions != null && spec.actions.isNotEmpty()
        val generatedParamV2 = IslandPayloadBuilder.paramV2(spec, accentHtml, includeTextButton)

        val paramV2 = rawParamV2?.let(::JSONObject) ?: generatedParamV2
        val payload = IslandPayloadBuilder.focusParam(paramV2)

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
                if (spec.shade.subText.isNotBlank()) setSubText(spec.shade.subText)
                if (spec.shade.colorized) setColorized(true)
                spec.shade.number?.let { setNumber(it) }
                if (spec.shade.localOnly) setLocalOnly(true)
                spec.shade.badgeIcon?.let { setBadgeIconType(LunoNotifier.badgeIconValue(it)) }
            }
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
        const val KEY_LOGO = IslandPayloadBuilder.KEY_LOGO
        const val ISLAND_UPDATE_NO_FLOAT = "miui.island.updateNoFloat"
        const val ISLAND_FIRST_FLOAT = "miui.island.firstFloat"
        const val MIUI_ENABLE_FLOAT = "miui.enableFloat"

        const val VALIDATION_WINDOW_MS = 220L

        /** 恢复网络后的校验等待：抓「SystemUI 有没有撤回」。 */
        const val AFTER_RESTORE_VALIDATION_MS = 120L

        const val MIN_BLOCK_WINDOW_MS = 50L
        const val MAX_BLOCK_WINDOW_MS = 2_000L

        /** 预热事务的驻留窗口：够 SystemUI 发起鉴权，又不至于真被用户看到。 */
        const val WARMUP_WINDOW_MS = 120L
        const val MAX_FOCUS_PARAM_BYTES = IslandPayloadBuilder.MAX_FOCUS_PARAM_BYTES
        const val MAX_ISLAND_ACTIONS = IslandPayloadBuilder.MAX_ISLAND_ACTIONS
        const val BASE_INFO_TYPE = IslandPayloadBuilder.BASE_INFO_TYPE
        const val HINT_TYPE_TEXT = IslandPayloadBuilder.HINT_TYPE_TEXT

        /** `hintInfo.actionInfo.actionIntentType`：1 = 拉起 Activity，2 = 发广播。 */
        const val ACTION_INTENT_TYPE_ACTIVITY = 1
        const val ACTION_INTENT_TYPE_BROADCAST = 2

        const val DEFAULT_PROGRESS_COLOR = IslandPayloadBuilder.DEFAULT_PROGRESS_COLOR
        const val DEFAULT_PROGRESS_UNREACH_COLOR = IslandPayloadBuilder.DEFAULT_PROGRESS_UNREACH_COLOR
    }
}
