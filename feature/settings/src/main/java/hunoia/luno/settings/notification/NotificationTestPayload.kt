package hunoia.luno.settings.notification

import android.content.res.Resources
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
    val title: String = "",
    val text: String = "",
    val capsule: String = "",
    val bigText: String = "",
    val placeholders: List<TestPlaceholder> = emptyList(),
    val ongoing: Boolean = true,
    val progressEnabled: Boolean = false,
    val progressCount: Int = 1,
    val progressTarget: Int = 3,
    val actions: List<TestAction> = emptyList(),
    val timeoutSeconds: Int = 60,
    val silent: Boolean = false,
    val shareEnabled: Boolean = false,
    val shareTitle: String = "",
    val shareContent: String = "",
    val shareText: String = "",
) {
    val placeholderMap: Map<String, String>
        get() = placeholders
            .filter { it.key.isNotBlank() }
            .associate { it.key.trim() to it.value }

    companion object {
        fun defaultPlaceholders(res: Resources? = null): List<TestPlaceholder> = listOf(
            TestPlaceholder("name", res?.getString(hunoia.luno.settings.R.string.notification_trial_default_title).orEmpty()),
            TestPlaceholder("count", "1"),
            TestPlaceholder("target", "3"),
            TestPlaceholder("streak", "5"),
            TestPlaceholder("value", "A-1234"),
            TestPlaceholder("rule", res?.getString(hunoia.luno.settings.R.string.notification_trial_placeholder_rule).orEmpty()),
            TestPlaceholder("host", "example.com"),
        )

        fun defaultActions(res: Resources? = null): List<TestAction> = listOf(
            TestAction(
                res?.getString(hunoia.luno.settings.R.string.notification_trial_action_done).orEmpty(),
                TestActionBehavior.Dismiss,
            ),
            TestAction(
                res?.getString(hunoia.luno.settings.R.string.notification_trial_action_later).orEmpty(),
                TestActionBehavior.Collapse,
            ),
        )

        private fun localizedDefaults(res: Resources?): NotificationTestPayload {
            val title = res?.getString(hunoia.luno.settings.R.string.notification_trial_default_title).orEmpty()
            val text = res?.getString(hunoia.luno.settings.R.string.notification_trial_default_text).orEmpty()
            return NotificationTestPayload(
                title = title,
                text = text,
                capsule = res?.getString(hunoia.luno.settings.R.string.notification_trial_default_capsule).orEmpty(),
                placeholders = defaultPlaceholders(res),
                actions = defaultActions(res),
                shareTitle = title,
                shareContent = text,
                shareText = res?.getString(hunoia.luno.settings.R.string.notification_trial_default_share_text).orEmpty(),
            )
        }

        /** 各形态对应的默认示例参数：让预览 / 试发一眼看出当前形态的效果。 */
        fun forForm(form: IslandFormId, res: Resources? = null): NotificationTestPayload {
            val base = localizedDefaults(res)
            val pickupTitle = res?.getString(hunoia.luno.settings.R.string.notification_trial_sample_pickup_title).orEmpty()
            val pickupText = res?.getString(hunoia.luno.settings.R.string.notification_trial_sample_pickup_text).orEmpty()
            return when (form) {
                IslandFormId.Info -> base.copy(
                    title = pickupTitle,
                    text = pickupText,
                    capsule = "A-1234",
                    actions = emptyList(),
                )

                IslandFormId.Action -> base

                IslandFormId.HintAction -> base.copy(
                    title = pickupTitle,
                    text = pickupText,
                    capsule = "A-1234",
                    actions = listOf(
                        TestAction(
                            res?.getString(hunoia.luno.settings.R.string.notification_trial_action_done_short).orEmpty(),
                            TestActionBehavior.Dismiss,
                        ),
                    ),
                )

                IslandFormId.Progress -> base.copy(
                    progressEnabled = true,
                    progressCount = 1,
                    progressTarget = 3,
                    actions = emptyList(),
                )

                IslandFormId.Custom -> base
            }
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

/** 试发结果标签（走字符串资源，按当前语言展示）。 */
internal fun NotificationPostResult.trialResultLabel(res: Resources): String = when (this) {
    NotificationPostResult.ISLAND -> res.getString(hunoia.luno.settings.R.string.notification_trial_result_island)
    NotificationPostResult.LIVE -> res.getString(hunoia.luno.settings.R.string.notification_trial_result_live)
    NotificationPostResult.STANDARD -> res.getString(hunoia.luno.settings.R.string.notification_trial_result_standard)
    NotificationPostResult.TOAST -> res.getString(hunoia.luno.settings.R.string.notification_trial_result_toast)
    NotificationPostResult.SKIPPED -> res.getString(hunoia.luno.settings.R.string.notification_trial_result_skipped)
}
