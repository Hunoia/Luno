package hunoia.luno.config.model.notification

import androidx.annotation.Keep
import hunoia.luno.core.domain.NotificationCategory
import hunoia.luno.core.domain.NotificationVisibility
import kotlinx.serialization.Serializable

/**
 * 通知栏外观（标准 / 实时 / 岛的通知栏条目共用）。
 *
 * null = 跟随调用方（业务语义）；非空 = 用户显式覆盖。**角标不在这里**：它是通道属性，
 * 创建后不可变，归 `:capability:notify` 的通道注册表。
 */
@Serializable
@Keep
data class NotificationShadeStyle(
    /** 通知栏标题模板；空 = 不显示标题。 */
    val titleTemplate: String = "{title}",
    /** 通知栏正文模板；空 = 不显示正文。 */
    val textTemplate: String = "{body}",
    /** 用预设 / 调用方图标作为大图标。 */
    val largeIcon: Boolean = false,
    /** 通知栏强调色（`setColor`）；null = 不染。 */
    val color: Int? = null,
    /** 显示时间戳。 */
    val showTimestamp: Boolean = true,
    /** 锁屏可见性；null = 跟随调用方。 */
    val visibility: NotificationVisibility? = null,
    /** 系统分类；null = 跟随调用方。 */
    val category: NotificationCategory? = null,
    /** 点击通知主体是否响应；关掉 = 去掉 contentIntent。 */
    val openOnClick: Boolean = true,
    /** 强制静默（不响铃 / 震动）；null = 跟随调用方。 */
    val silent: Boolean? = null,
    /** 仅提醒一次（同 id 更新不再响）。 */
    val alertOnce: Boolean = false,
    /** 通知头部小字模板（`setSubText`）；空 = 不写。 */
    val subTextTemplate: String = "",
    /** 通知着色（`setColorized`）。 */
    val colorized: Boolean = false,
    /** 通知数量（`setNumber`）；null = 不写。 */
    val number: Int? = null,
    /** 仅本机（`setLocalOnly`）。 */
    val localOnly: Boolean = false,
    /** 角标图标样式（`setBadgeIconType`）；null = 跟随系统。 */
    val badgeIcon: NotificationBadgeIconStyle? = null,
) {
    companion object {
        /** 通知数量可选档位。 */
        val NUMBER_OPTIONS = listOf<Int?>(null, 1, 2, 3, 5, 10)
    }
}

/** `setBadgeIconType` 的预设档位；null = 不覆盖系统默认。 */
@Serializable
@Keep
enum class NotificationBadgeIconStyle {
    /** 系统默认角标图标。 */
    DEFAULT,

    /** 小图标角标。 */
    SMALL,

    /** 大图标角标。 */
    LARGE,
}

/** 实时活动（Android 16+ promotedOngoing）专属外观。 */
@Serializable
@Keep
data class NotificationLiveStyle(
    /** 显示计时器（`setUsesChronometer`）；从投递时刻开始。 */
    val chronometer: Boolean = false,
    /** 倒计时到超时（仅在 `chronometer=true` 且设置了超时时生效）。 */
    val countDown: Boolean = false,
    /**
     * 状态栏 / 灵动胶囊的短文案（`android.shortCriticalText`）模板；空 = 不写。
     * 占位与标题 / 正文同表（内置 `{title}` / `{body}` / `{capsule}`）。
     */
    val shortCriticalTextTemplate: String = "{capsule}",
)
