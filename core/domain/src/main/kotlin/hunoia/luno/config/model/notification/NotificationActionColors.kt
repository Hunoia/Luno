package hunoia.luno.config.model.notification

import kotlin.math.pow

/**
 * 解析后的一条岛按钮配色；两个字段都为 null = 不写颜色键（跟随系统）。
 *
 * 只服务超级岛的 `textButton`：通知栏按钮由 SystemUI 绘制图标 + 文案，没有底色。
 */
data class ActionButtonColors(
    val background: Int? = null,
    val title: Int? = null,
)

/**
 * 按钮配色的唯一解析处（纯函数，JVM 单测直接断言）。
 *
 * 协议只吃「底色 + 文字色」这一对，所以「样式」最终都归到这两个值：
 * - [NotificationActionButtonStyle.PLAIN]：不染色；
 * - [NotificationActionButtonStyle.TEXT_COLOR]：只给文字色（没选就跟随系统）；
 * - [NotificationActionButtonStyle.FILLED_SYSTEM]：固定系统蓝 + 白字；
 * - [NotificationActionButtonStyle.FILLED_ACCENT]：底色取通知强调色，文字按对比度自动黑 / 白，
 *   没有强调色时回退系统蓝；
 * - [NotificationActionButtonStyle.FILLED_CUSTOM]：用户自选，缺省回退系统蓝 / 自动文字色。
 */
object NotificationActionPalette {
    /** 系统蓝：改造前「实底高亮」写死的底色。 */
    val SYSTEM_BACKGROUND: Int = 0xFF006EFF.toInt()

    /** 系统蓝上的文字色。 */
    val SYSTEM_TITLE: Int = 0xFFFFFFFF.toInt()

    private val TITLE_DARK: Int = 0xFF000000.toInt()
    private val TITLE_LIGHT: Int = 0xFFFFFFFF.toInt()

    fun resolve(
        style: NotificationActionButtonStyle,
        backgroundColor: Int?,
        textColor: Int?,
        accentColor: Int?,
    ): ActionButtonColors = when (style) {
        NotificationActionButtonStyle.PLAIN -> ActionButtonColors()

        NotificationActionButtonStyle.TEXT_COLOR -> ActionButtonColors(title = textColor)

        NotificationActionButtonStyle.FILLED_SYSTEM ->
            ActionButtonColors(SYSTEM_BACKGROUND, SYSTEM_TITLE)

        NotificationActionButtonStyle.FILLED_ACCENT -> {
            val background = accentColor ?: SYSTEM_BACKGROUND
            ActionButtonColors(background, titleOn(background))
        }

        NotificationActionButtonStyle.FILLED_CUSTOM -> {
            val background = backgroundColor ?: SYSTEM_BACKGROUND
            ActionButtonColors(background, textColor ?: titleOn(background))
        }
    }

    /** 在给定底色上可读的文字色：亮底用黑字、暗底用白字。 */
    fun titleOn(background: Int): Int = if (relativeLuminance(background) > 0.5f) TITLE_DARK else TITLE_LIGHT

    /** sRGB 相对亮度（WCAG 口径，忽略 alpha）。 */
    private fun relativeLuminance(color: Int): Float {
        fun channel(shift: Int): Float {
            val value = ((color shr shift) and 0xFF) / 255f
            return if (value <= 0.04045f) value / 12.92f else ((value + 0.055f) / 1.055f).pow(2.4f)
        }
        return 0.2126f * channel(16) + 0.7152f * channel(8) + 0.0722f * channel(0)
    }
}
