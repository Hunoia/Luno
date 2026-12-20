package hunoia.luno.settings.notification

import hunoia.luno.config.model.notification.NotificationKind
import hunoia.luno.config.model.notification.NotificationStyle
import hunoia.luno.core.domain.IslandShareSpec
import hunoia.luno.core.domain.NotificationActionSpec
import hunoia.luno.core.domain.NotificationActionTarget
import hunoia.luno.core.domain.NotificationCategory
import hunoia.luno.core.domain.NotificationContent
import hunoia.luno.core.domain.NotificationPostResult
import hunoia.luno.core.domain.NotificationProgressSpec
import hunoia.luno.core.domain.NotificationSpec

/** 试发参数里的占位键值对（可增删改）。 */
internal data class TestPlaceholder(
    val key: String,
    val value: String,
)

/** 试发动作的点击行为：只做通知本地动作。 */
internal enum class TestActionBehavior {
    Dismiss,
    Collapse,
}

internal data class TestAction(
    val title: String,
    val behavior: TestActionBehavior = TestActionBehavior.Dismiss,
)

/**
 * 试发时模拟调用方传入的参数（不写入配置，仅当前编辑会话有效）。
 *
 * 模板里的 `{name}` / `{count}` / `{value}` 等占位由这里渲染；进度、动作、常驻语义、
 * 分享内容都由调用方参数决定，而不是固定的一套测试模板。
 */
internal data class NotificationTestPayload(
    val kind: NotificationKind = NotificationKind.REMINDER,
    val title: String = "记录提醒",
    val text: String = "今天的目标进度 1/3",
    val capsule: String = "1/3 · 提醒",
    val bigText: String = "",
    val placeholders: List<TestPlaceholder> = defaultPlaceholders(),
    val ongoing: Boolean = true,
    val progressEnabled: Boolean = false,
    val progressCount: Int = 1,
    val progressTarget: Int = 3,
    val actions: List<TestAction> = defaultActions(),
    val timeoutSeconds: Int = 60,
    val silent: Boolean = false,
    val shareEnabled: Boolean = false,
    val shareTitle: String = "记录提醒",
    val shareContent: String = "今天的目标进度 1/3",
    val shareText: String = "记录提醒：今天的目标进度 1/3",
) {
    val placeholderMap: Map<String, String>
        get() = placeholders
            .filter { it.key.isNotBlank() }
            .associate { it.key.trim() to it.value }

    companion object {
        fun defaultPlaceholders(): List<TestPlaceholder> = listOf(
            TestPlaceholder("name", "记录提醒"),
            TestPlaceholder("count", "1"),
            TestPlaceholder("target", "3"),
            TestPlaceholder("streak", "5"),
            TestPlaceholder("value", "A-1234"),
            TestPlaceholder("rule", "取餐码"),
            TestPlaceholder("host", "example.com"),
        )

        fun defaultActions(): List<TestAction> = listOf(
            TestAction("完成", TestActionBehavior.Dismiss),
            TestAction("稍后", TestActionBehavior.Collapse),
        )

        /** 各形态对应的默认示例参数：让预览 / 试发一眼看出当前形态的效果。 */
        fun forForm(form: IslandFormId): NotificationTestPayload = when (form) {
            IslandFormId.Info -> NotificationTestPayload(
                title = "取餐码 A-1234",
                text = "品牌门店 · 一楼取餐台",
                capsule = "A-1234",
                actions = emptyList(),
            )

            IslandFormId.Action -> NotificationTestPayload(
                title = "记录提醒",
                text = "今天的目标进度 1/3",
                capsule = "1/3 · 提醒",
                actions = defaultActions(),
            )

            IslandFormId.HintAction -> NotificationTestPayload(
                title = "取餐码 A-1234",
                text = "品牌门店 · 一楼取餐台",
                capsule = "A-1234",
                actions = listOf(TestAction("已完成", TestActionBehavior.Dismiss)),
            )

            IslandFormId.Progress -> NotificationTestPayload(
                title = "记录提醒",
                text = "今天的目标进度 1/3",
                capsule = "1/3 · 提醒",
                progressEnabled = true,
                progressCount = 1,
                progressTarget = 3,
                actions = emptyList(),
            )

            IslandFormId.Custom -> NotificationTestPayload()
        }
    }
}

/**
 * 试发调用方：把「当前预设样式 + 用户可编辑的调用参数」组装成一条真实 [NotificationSpec]。
 *
 * 纯函数，不碰 Android；投递由 [NotificationPresetEditorUseCase.sendTrial] 经 `LunoNotifier` 完成。
 */
internal object NotificationTestCaller {

    const val TEST_NOTIFICATION_ID = 0x7F0A0001

    fun buildSpec(
        style: NotificationStyle,
        payload: NotificationTestPayload,
    ): NotificationSpec = NotificationSpec(
        kind = payload.kind,
        notificationId = TEST_NOTIFICATION_ID,
        content = NotificationContent(
            title = payload.title,
            text = payload.text,
            capsuleText = payload.capsule,
            placeholders = payload.placeholderMap,
            bigText = payload.bigText.ifBlank { null },
        ),
        ongoing = payload.ongoing,
        islandOngoing = payload.ongoing,
        autoCancel = !payload.ongoing,
        timeoutSeconds = payload.timeoutSeconds.takeIf { it > 0 },
        oneShotTimeoutFallbackSeconds = 0,
        share = if (payload.shareEnabled) {
            IslandShareSpec(
                title = payload.shareTitle,
                content = payload.shareContent,
                shareContent = payload.shareText,
            )
        } else {
            null
        },
        actions = payload.actions
            .filter { it.title.isNotBlank() }
            .take(2)
            .mapIndexed { index, action ->
                NotificationActionSpec(
                    key = "trial_$index",
                    title = action.title,
                    target = when (action.behavior) {
                        TestActionBehavior.Dismiss -> NotificationActionTarget.Dismiss
                        TestActionBehavior.Collapse -> NotificationActionTarget.Collapse
                    },
                    collapseOnClick = action.behavior == TestActionBehavior.Collapse,
                )
            },
        progress = if (payload.progressEnabled && payload.progressTarget > 0) {
            NotificationProgressSpec(
                count = payload.progressCount.coerceIn(0, payload.progressTarget),
                target = payload.progressTarget,
            )
        } else {
            null
        },
        silent = payload.silent,
        category = NotificationCategory.REMINDER,
        style = style,
    )
}

/** 试发结果的中文标签（UI 直接展示）。 */
internal fun NotificationPostResult.trialResultLabel(): String = when (this) {
    NotificationPostResult.ISLAND -> "超级岛"
    NotificationPostResult.LIVE -> "实时活动"
    NotificationPostResult.STANDARD -> "标准通知"
    NotificationPostResult.TOAST -> "Toast"
    NotificationPostResult.SKIPPED -> "未发送（无权限 / 已关闭 / 构造失败）"
}
