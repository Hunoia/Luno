package hunoia.luno.recognition

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import hunoia.luno.capability.notify.LunoNotifier
import hunoia.luno.config.model.notification.NotificationKind
import hunoia.luno.config.model.recognition.RecognitionLedgerSpec
import hunoia.luno.config.model.records.LedgerEntry
import hunoia.luno.config.model.records.LedgerEntryError
import hunoia.luno.config.model.records.LedgerEntryPrefill
import hunoia.luno.config.model.records.LedgerRecognitionReject
import hunoia.luno.config.model.records.LedgerWritePorts
import hunoia.luno.config.model.records.LedgerWriteResult
import hunoia.luno.core.domain.JsonSerializer
import hunoia.luno.core.domain.NotificationActionSpec
import hunoia.luno.core.domain.NotificationActionTarget
import hunoia.luno.core.domain.NotificationCategory
import hunoia.luno.core.domain.NotificationContent
import hunoia.luno.core.domain.NotificationSpec
import hunoia.luno.link.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 记账输出的通知：确认 / 已记账（撤销）/ 失败重试。
 *
 * 呈现走 `:capability:notify`；本类只保留记账语义与 action 载荷。
 * 确认与撤销都在主进程接收器里调 [LedgerWritePorts]，与识别执行口同一条写入路径。
 */
internal object LedgerNotifier {

    const val ACTION_CONFIRM = "hunoia.luno.action.LEDGER_CONFIRM"
    const val ACTION_UNDO = "hunoia.luno.action.LEDGER_UNDO"
    const val EXTRA_ENTRY_JSON = "hunoia.luno.extra.LEDGER_ENTRY_JSON"
    const val EXTRA_ENTRY_ID = "hunoia.luno.extra.LEDGER_ENTRY_ID"
    const val EXTRA_NOTIFICATION_ID = "hunoia.luno.extra.LEDGER_NOTIFICATION_ID"
    const val EXTRA_DRAFT_JSON = LedgerNotificationExtras.EXTRA_DRAFT_JSON
    const val EXTRA_OPEN_ENTRY_JSON = LedgerNotificationExtras.EXTRA_OPEN_ENTRY_JSON

    private val notifier: LunoNotifier by lazy { LunoNotifier.get(hunoia.luno.core.AppContext.get()) }

    suspend fun postConfirm(
        context: Context,
        entry: LedgerEntry,
        spec: RecognitionLedgerSpec,
    ): Boolean {
        val id = notificationId(entry, "confirm")
        val entryJson = runCatching { JsonSerializer.encodeToString(entry) }.getOrNull() ?: return false
        val confirmIntent = Intent(context, LedgerConfirmReceiver::class.java).apply {
            action = ACTION_CONFIRM
            putExtra(EXTRA_ENTRY_JSON, entryJson)
            putExtra(EXTRA_NOTIFICATION_ID, id)
        }
        val notification = NotificationSpec(
            kind = NotificationKind.RECOGNITION,
            notificationId = id,
            content = NotificationContent(
                title = spec.notifySpec.title.ifBlank { context.getString(R.string.ledger_notify_confirm_title) },
                text = spec.notifySpec.text.ifBlank { summary(context, entry) },
                capsuleText = spec.notifySpec.capsuleText.ifBlank { amountText(entry.amountMinor) },
                placeholders = mapOf("value" to amountText(entry.amountMinor)),
            ),
            ongoing = false,
            islandOngoing = true,
            autoCancel = true,
            presetIdOverride = spec.notifySpec.presetId,
            category = NotificationCategory.STATUS,
            actions = listOf(
                NotificationActionSpec(
                    key = "confirm",
                    title = context.getString(R.string.ledger_notify_confirm_action),
                    target = NotificationActionTarget.Broadcast(confirmIntent.toUri(Intent.URI_INTENT_SCHEME)),
                    collapseOnClick = true,
                ),
                NotificationActionSpec(
                    key = "ignore",
                    title = context.getString(R.string.ledger_notify_ignore),
                    target = NotificationActionTarget.Dismiss,
                ),
            ),
        )
        return notifier.post(notification).delivered
    }

    /**
     * 「打开记一笔」：把预填载荷交给主进程录入页（金额可空）。
     *
     * 由胶囊点击 / 通知确认按钮调用。返回 false = 入口解析不到（桌面图标被隐藏等）。
     */
    fun openEntry(
        context: Context,
        prefill: LedgerEntryPrefill,
    ): Boolean {
        val prefillJson = runCatching { JsonSerializer.encodeToString(prefill) }.getOrNull() ?: return false
        val intent = openLedgerIntent(context, prefillJson = prefillJson) ?: return false
        return runCatching { context.startActivity(intent) }.isSuccess
    }

    /** 通知确认 + 打开录入页：确认按钮直接拉起录入页，不写库。 */
    suspend fun postConfirmOpenEntry(
        context: Context,
        prefill: LedgerEntryPrefill,
        spec: RecognitionLedgerSpec,
    ): Boolean {
        val id = notificationId(prefill, "open")
        val prefillJson = runCatching { JsonSerializer.encodeToString(prefill) }.getOrNull() ?: return false
        val openIntent = openLedgerIntent(context, prefillJson = prefillJson) ?: return false
        val amount = prefill.amountMinor?.let(::amountText)
        val notification = NotificationSpec(
            kind = NotificationKind.RECOGNITION,
            notificationId = id,
            content = NotificationContent(
                title = spec.notifySpec.title.ifBlank { context.getString(R.string.ledger_notify_confirm_title) },
                text = spec.notifySpec.text.ifBlank { summary(context, prefill) },
                capsuleText = spec.notifySpec.capsuleText.ifBlank {
                    amount ?: context.getString(R.string.ledger_notify_open_entry)
                },
                placeholders = mapOf("value" to amount.orEmpty()),
            ),
            ongoing = false,
            islandOngoing = true,
            autoCancel = true,
            presetIdOverride = spec.notifySpec.presetId,
            category = NotificationCategory.STATUS,
            actions = listOf(
                NotificationActionSpec(
                    key = "open",
                    title = context.getString(R.string.ledger_notify_open_entry),
                    target = NotificationActionTarget.Activity(openIntent.toUri(Intent.URI_INTENT_SCHEME)),
                    collapseOnClick = true,
                ),
                NotificationActionSpec(
                    key = "ignore",
                    title = context.getString(R.string.ledger_notify_ignore),
                    target = NotificationActionTarget.Dismiss,
                ),
            ),
        )
        return notifier.post(notification).delivered
    }

    suspend fun postRecorded(
        context: Context,
        entry: LedgerEntry,
        spec: RecognitionLedgerSpec,
    ): Boolean {
        val id = notificationId(entry, "recorded")
        val undoIntent = Intent(context, LedgerUndoReceiver::class.java).apply {
            action = ACTION_UNDO
            putExtra(EXTRA_ENTRY_ID, entry.id)
            putExtra(EXTRA_NOTIFICATION_ID, id)
        }
        val actions = buildList {
            add(
                NotificationActionSpec(
                    key = "undo",
                    title = context.getString(R.string.ledger_notify_undo),
                    target = NotificationActionTarget.Broadcast(undoIntent.toUri(Intent.URI_INTENT_SCHEME)),
                    collapseOnClick = true,
                ),
            )
            openLedgerIntent(context, null)?.let { intent ->
                add(
                    NotificationActionSpec(
                        key = "view",
                        title = context.getString(R.string.ledger_notify_view),
                        target = NotificationActionTarget.Activity(intent.toUri(Intent.URI_INTENT_SCHEME)),
                    ),
                )
            }
        }
        val notification = NotificationSpec(
            kind = NotificationKind.RECOGNITION,
            notificationId = id,
            content = NotificationContent(
                title = spec.notifySpec.title.ifBlank { context.getString(R.string.ledger_notify_recorded_title) },
                text = spec.notifySpec.text.ifBlank { summary(context, entry) },
                capsuleText = spec.notifySpec.capsuleText.ifBlank { amountText(entry.amountMinor) },
                placeholders = mapOf("value" to amountText(entry.amountMinor)),
            ),
            ongoing = false,
            islandOngoing = false,
            autoCancel = true,
            presetIdOverride = spec.notifySpec.presetId,
            category = NotificationCategory.STATUS,
            actions = actions,
        )
        return notifier.post(notification).delivered
    }

    suspend fun postFailure(
        context: Context,
        entry: LedgerEntry?,
        reason: String,
    ): Boolean {
        val id = (entry?.let { notificationId(it, "failed") }) ?: ("ledger-failed:" + reason).hashCode() and 0x7FFFFFFF
        val draftJson = entry?.let { runCatching { JsonSerializer.encodeToString(it) }.getOrNull() }
        val actions = buildList {
            openLedgerIntent(context, draftJson)?.let { intent ->
                add(
                    NotificationActionSpec(
                        key = "manual",
                        title = context.getString(R.string.ledger_notify_manual),
                        target = NotificationActionTarget.Activity(intent.toUri(Intent.URI_INTENT_SCHEME)),
                    ),
                )
            }
            add(
                NotificationActionSpec(
                    key = "ignore",
                    title = context.getString(R.string.ledger_notify_ignore),
                    target = NotificationActionTarget.Dismiss,
                ),
            )
        }
        val notification = NotificationSpec(
            kind = NotificationKind.RECOGNITION,
            notificationId = id,
            content = NotificationContent(
                title = context.getString(R.string.ledger_notify_failed_title),
                text = entry?.let { summary(context, it) + " · " + reason } ?: reason,
                capsuleText = context.getString(R.string.ledger_notify_failed_title),
            ),
            ongoing = false,
            islandOngoing = false,
            autoCancel = true,
            category = NotificationCategory.STATUS,
            actions = actions,
        )
        return notifier.post(notification).delivered
    }

    private fun openLedgerIntent(
        context: Context,
        draftJson: String? = null,
        prefillJson: String? = null,
    ): Intent? {
        // 显式组件 + 包名限定：桌面图标隐藏（alias 全禁用）时 getLaunchIntent 拿不到入口，
        // 而隐式 Action 会给已导出的 MainActivity 多开一个外部可构造的入口。
        val launch = Intent()
            .setClassName(context.packageName, LedgerNotificationExtras.MAIN_ACTIVITY_CLASS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        draftJson?.let { launch.putExtra(EXTRA_DRAFT_JSON, it) }
        prefillJson?.let { launch.putExtra(EXTRA_OPEN_ENTRY_JSON, it) }
        return launch.takeIf { it.resolveActivity(context.packageManager) != null }
    }

    private fun notificationId(entry: LedgerEntry, suffix: String): Int = ("ledger:${entry.id}:$suffix").hashCode() and 0x7FFFFFFF

    private fun notificationId(prefill: LedgerEntryPrefill, suffix: String): Int = ("ledger-open:${prefill.direction}:${prefill.note}:${prefill.amountMinor}:$suffix").hashCode() and 0x7FFFFFFF

    private fun summary(context: Context, entry: LedgerEntry): String {
        val note = entry.note.take(40).ifBlank { context.getString(R.string.ledger_notify_unnamed) }
        return "${amountText(entry.amountMinor)} · $note"
    }

    private fun summary(context: Context, prefill: LedgerEntryPrefill): String {
        val amount = prefill.amountMinor?.let(::amountText)
            ?: context.getString(R.string.ledger_notify_amount_unknown)
        val note = prefill.note.take(40).ifBlank { context.getString(R.string.ledger_notify_unnamed) }
        return "$amount · $note"
    }

    private fun amountText(minor: Long): String = String.format(java.util.Locale.ROOT, "%d.%02d", minor / 100, minor % 100)
}

/**
 * 写入失败码 → 用户可读文案。
 *
 * 失败码来自 `LedgerConfig.validateRecognitionEntry` / `LedgerWriteClient`（跨 AIDL 只能是
 * 字符串），内部枚举名不该直接出现在通知里；未知码统一回落「记账失败」，细节留在日志。
 */
internal fun ledgerFailureText(context: Context, reason: String): String = when (reason) {
    LedgerEntryError.CATEGORY_MISSING.name,
    LedgerEntryError.CATEGORY_DIRECTION_MISMATCH.name,
    LedgerRecognitionReject.CATEGORY_ARCHIVED.name,
    -> context.getString(R.string.ledger_fail_category)

    LedgerEntryError.ACCOUNT_MISSING.name,
    LedgerRecognitionReject.ACCOUNT_ARCHIVED.name,
    -> context.getString(R.string.ledger_fail_account)

    LedgerEntryError.TRANSFER_ACCOUNT_MISSING.name,
    LedgerEntryError.TRANSFER_SAME_ACCOUNT.name,
    LedgerRecognitionReject.TRANSFER_ACCOUNT_ARCHIVED.name,
    -> context.getString(R.string.ledger_fail_transfer)

    LedgerEntryError.AMOUNT_INVALID.name -> context.getString(R.string.ledger_notify_amount_invalid)

    "ledger write port not installed",
    "ledger encode failed",
    "ledger entry decode failed",
    "ledger write service timeout",
    "ledger write service bind failed",
    "ledger write service disconnected",
    "ledger write service binding died",
    "ledger call failed",
    -> context.getString(R.string.ledger_fail_unavailable)

    else -> context.getString(R.string.ledger_fail_generic)
}

/** 「确认记账」：主进程接收器，点确认后写账。 */
class LedgerConfirmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != LedgerNotifier.ACTION_CONFIRM) return
        val entryJson = intent.getStringExtra(LedgerNotifier.EXTRA_ENTRY_JSON) ?: return
        val notificationId = intent.getIntExtra(LedgerNotifier.EXTRA_NOTIFICATION_ID, -1)
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val entry = runCatching { JsonSerializer.decodeFromString<LedgerEntry>(entryJson) }.getOrNull()
                val result = if (entry == null) {
                    LedgerWriteResult.Failure("ledger entry decode failed")
                } else {
                    LedgerWritePorts.current.record(entry, "confirm:${entry.id}")
                }
                withContext(Dispatchers.Main) {
                    when (result) {
                        is LedgerWriteResult.Success -> {
                            if (notificationId >= 0) {
                                runCatching { LunoNotifier.get(context.applicationContext).cancel(notificationId) }
                            }
                        }

                        is LedgerWriteResult.Failure ->
                            LedgerNotifier.postFailure(context, entry, ledgerFailureText(context, result.reason))
                    }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                hunoia.luno.core.LunoLog.w("LunoLedger", "ledger confirm receiver failed: ${e.message}")
            } finally {
                pending.finish()
            }
        }
    }
}

/** 「撤销」：主进程接收器，按 entryId 删除并撤通知。 */
class LedgerUndoReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != LedgerNotifier.ACTION_UNDO) return
        val entryId = intent.getStringExtra(LedgerNotifier.EXTRA_ENTRY_ID) ?: return
        val notificationId = intent.getIntExtra(LedgerNotifier.EXTRA_NOTIFICATION_ID, -1)
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val ok = LedgerWritePorts.current.undo(entryId)
                withContext(Dispatchers.Main) {
                    if (ok && notificationId >= 0) {
                        runCatching { LunoNotifier.get(context.applicationContext).cancel(notificationId) }
                    }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                hunoia.luno.core.LunoLog.w("LunoLedger", "ledger undo receiver failed: ${e.message}")
            } finally {
                pending.finish()
            }
        }
    }
}
