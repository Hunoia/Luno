package hunoia.luno.config.model.notification

import androidx.annotation.Keep

/**
 * 通知呈现模式（通用通知设置）。
 *
 * - [STANDARD]：普通通知，全设备可用。
 * - [LIVE]：Android 16+ promotedOngoing（Live Update / 状态栏胶囊）；
 *   HyperOS 4 上即系统渲染的岛。权限或系统不支持时回退 [STANDARD]。
 * - [ISLAND]：小米超级岛，`miui.focus.param`（FocusTemplate V3）+ XMSF 鉴权绕过。
 *   探测或发布失败回退 [LIVE]（满足 Android 16+ promoted 条件时）否则 [STANDARD]。
 *   非 Xiaomi 设备可选但运行时回退。
 * - [TOAST]：3 秒浮层提示（固定走 Toast 通道、静默、不进通知栏常驻）。
 *   任意类型都可以选；[NotificationKind.PROMPT] 默认就用它。
 */
@Keep
enum class NotificationMode {
    STANDARD,
    LIVE,
    ISLAND,
    TOAST,
    ;

    companion object {
        val DEFAULT = STANDARD
    }
}

/**
 * 受通用通知设置管理的通知类型（封闭枚举）。
 *
 * 类型按「用户能否分别调呈现 / 通道」收敛为 4 个：
 * - [REMINDER]：记录提醒（习惯 / 待办 / 趋势共用一份预设与一个通道）；
 * - [SYSTEM]：系统事件（自动备份失败 / 运行故障共用）；
 * - [RECOGNITION]：识别规则通知；
 * - [PROMPT]：动作执行等非页面操作的短提示（默认预设呈现方式是 [NotificationMode.TOAST]）。
 *
 * **Toast 是呈现方式，不是类型**。
 *
 * **加类型时回归 `NotificationDisplaySettingsTest`**：默认重要级、设置页标签都要补齐。
 * 枚举本身可以安全追加（旧数据里没有该键，落默认），删值会让旧配置整域重置。
 */
@Keep
enum class NotificationKind {
    REMINDER,
    SYSTEM,
    RECOGNITION,
    PROMPT,
    ;

    /**
     * 该类型的默认通道重要级（通道注册表用它）。
     *
     * 记录提醒 / 识别提醒 / 动作执行提示需要 heads-up / 岛悬浮，用 HIGH；
     * 系统事件用 DEFAULT，避免打扰。
     */
    val defaultImportance: NotificationChannelImportance
        get() = when (this) {
            REMINDER, RECOGNITION, PROMPT -> NotificationChannelImportance.HIGH
            SYSTEM -> NotificationChannelImportance.DEFAULT
        }

    /** 该类型未显式设置胶囊长度时的默认值；动作执行提示是一句话，放宽到 20 字。 */
    val defaultCapsuleMaxChars: Int
        get() = if (this == PROMPT) {
            PROMPT_DEFAULT_CAPSULE_MAX_CHARS
        } else {
            NotificationStyle.DEFAULT_CAPSULE_MAX_CHARS
        }

    /** 该类型未显式设置通道行为时的默认提示音；动作执行提示默认静音。 */
    val defaultSound: Boolean
        get() = this != PROMPT

    /** 该类型未显式设置通道行为时的默认震动；动作执行提示默认不震。 */
    val defaultVibration: Boolean
        get() = this != PROMPT

    companion object {
        /** 动作执行提示默认胶囊长度：一句话提示按 8 字裁会只剩半句。 */
        const val PROMPT_DEFAULT_CAPSULE_MAX_CHARS = 20
    }
}

/** 通道重要级档位；映射到 `NotificationManager.IMPORTANCE_*` 由 `:capability:notify` 做。 */
@Keep
enum class NotificationChannelImportance { HIGH, DEFAULT, LOW }
