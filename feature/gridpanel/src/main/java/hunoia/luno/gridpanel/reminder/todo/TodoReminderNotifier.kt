package hunoia.luno.gridpanel.reminder.todo

import android.content.Context
import android.content.Intent
import hunoia.luno.capability.notify.LunoNotifier
import hunoia.luno.config.model.NotificationKind
import hunoia.luno.config.model.TODO_REMINDER_CHANNEL_ID
import hunoia.luno.config.model.TodoConfig
import hunoia.luno.config.model.TodoItem
import hunoia.luno.config.model.TodoMaxSnoozeMinutes
import hunoia.luno.config.model.TodoReminder
import hunoia.luno.core.LOG_TAG
import hunoia.luno.core.LunoLog
import hunoia.luno.core.domain.IslandActionSpec
import hunoia.luno.core.domain.IslandIntentKind
import hunoia.luno.core.domain.IslandShareSpec
import hunoia.luno.core.domain.NotificationChannelSpec
import hunoia.luno.core.domain.NotificationContent
import hunoia.luno.core.domain.NotificationSpec
import hunoia.luno.gridpanel.R
import hunoia.luno.gridpanel.TodoExtras
import hunoia.luno.gridpanel.TodoReminderFormat

/**
 * 待办提醒通知。
 *
 * 呈现机制（模式、岛细节、通道、图标、模板、回退链）统一由 [LunoNotifier] 处理；
 * 本通知器只保留待办语义：标题 / 状态正文、完成与推迟动作、点击打开编辑、分享文案。
 *
 * 常驻不可划掉：提醒一直保留到用户完成 / 推迟 / 删除待办。调用方需在后台线程
 * （岛发布含阻塞事务）。
 */
object TodoReminderNotifier {

    private const val CHANNEL_ID = TODO_REMINDER_CHANNEL_ID

    private val notifier: LunoNotifier by lazy { LunoNotifier.get(hunoia.luno.core.AppContext.get()) }

    /**
     * 发布 / 刷新一条待办提醒。
     *
     * @param overdue true = 补弹（提醒时间早已过去，正文显示「已过期 · …」）。
     * @param silent true = 补弹静默：不重新响铃 / 震动（错过提醒不该在开机时突然炸响）。
     */
    suspend fun show(
        context: Context,
        todo: TodoItem,
        reminder: TodoReminder,
        snoozeMinutes: Int,
        overdue: Boolean,
        silent: Boolean,
    ): Boolean {
        val app = context.applicationContext
        val notificationId = TodoReminderScheduler.notificationId(todo.id)
        LunoLog.i(
            LOG_TAG,
            "todo reminder show: todo=${todo.id} overdue=$overdue silent=$silent id=$notificationId",
        )
        val body = TodoReminderFormat.notificationBody(app, reminder, overdue)
        val title = todo.text.ifBlank { app.getString(R.string.todo_reminder_title) }
        val spec =
            NotificationSpec(
                kind = NotificationKind.TODO,
                channel = NotificationChannelSpec(
                    id = CHANNEL_ID,
                    name = app.getString(R.string.todo_reminder_channel),
                ),
                notificationId = notificationId,
                content = NotificationContent(
                    title = title,
                    text = body,
                    capsuleText = title,
                    placeholders = mapOf(
                        "text" to title,
                        "due" to TodoReminderFormat.notificationBody(app, reminder, false),
                    ),
                ),
                ongoing = true,
                autoExpandOverride = if (silent) false else null,
                contentIntentUri = editIntentUri(app, todo.id),
                share = IslandShareSpec(
                    title = title,
                    content = body,
                    shareContent = app.getString(R.string.todo_reminder_share_content, title, body),
                ),
                actions = buildActions(app, todo.id, snoozeMinutes),
                silent = silent,
            )
        val result = notifier.post(spec)
        LunoLog.i(LOG_TAG, "todo reminder posted: id=$notificationId result=$result silent=$silent")
        return result.delivered
    }

    private fun buildActions(
        app: Context,
        todoId: String,
        snoozeMinutes: Int,
    ): List<IslandActionSpec> = buildList {
        actionIntentUri(app, todoId, TodoReminderScheduler.ACTION_COMPLETE)?.let {
            add(
                IslandActionSpec(
                    key = ACTION_KEY_DONE,
                    title = app.getString(R.string.todo_reminder_done),
                    intentUri = it,
                    intentKind = IslandIntentKind.BROADCAST,
                    highlighted = true,
                ),
            )
        }
        actionIntentUri(app, todoId, TodoReminderScheduler.ACTION_SNOOZE)?.let {
            add(
                IslandActionSpec(
                    key = ACTION_KEY_SNOOZE,
                    title = TodoReminderFormat.snoozeActionLabel(app, snoozeMinutes),
                    intentUri = it,
                    intentKind = IslandIntentKind.BROADCAST,
                ),
            )
        }
    }

    /** 当前是否已有该待办的通知在通知栏（避免配置流重排时重复补弹 / 覆盖在屏通知）。 */
    fun isShowing(context: Context, todoId: String): Boolean = notifier.isActive(TodoReminderScheduler.notificationId(todoId))

    /** 收起通知（完成 / 删除 / 提醒被清除时）。 */
    fun cancel(context: Context, todoId: String) {
        notifier.cancel(TodoReminderScheduler.notificationId(todoId))
    }

    private fun editIntentUri(app: Context, todoId: String): String? = runCatching { TodoExtras.editIntent(app, todoId).toUri(Intent.URI_INTENT_SCHEME) }.getOrNull()

    private fun actionIntentUri(app: Context, todoId: String, action: String): String? {
        val intent = Intent(app, TodoReminderReceiver::class.java).apply {
            this.action = action
            putExtra(TodoReminderScheduler.EXTRA_TODO_ID, todoId)
        }
        return runCatching { intent.toUri(Intent.URI_INTENT_SCHEME) }.getOrNull()
    }

    private const val ACTION_KEY_DONE = "todo_done"
    private const val ACTION_KEY_SNOOZE = "todo_snooze"
}

/** 配置里的推迟时长安全值。 */
internal fun TodoConfig.safeReminderSnoozeMinutes(): Int = reminderSnoozeMinutes.coerceIn(1, TodoMaxSnoozeMinutes)
