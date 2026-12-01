package hunoia.luno.core.domain

import androidx.annotation.StringRes

/**
 * 通知模板里可由调用方替换的一个占位。
 *
 * [token] 不带花括号（如 `name`）；[labelRes] 是**调用方模块**里的本地化含义，
 * 设置页只把含义摆进菜单，不把 `{name}` 直接暴露给用户。
 *
 * 占位清单由调用方声明：记录提醒（习惯 / 待办 / 趋势）/ 识别各自维护自己的列表，设置页只按
 * 通知类型取清单，不再维护一张所有类型的静态大表。
 */
data class NotificationPlaceholder(
    val token: String,
    @StringRes val labelRes: Int,
) {
    /** 插入模板时用的完整 token，如 `{name}`。 */
    val templateToken: String get() = "{$token}"
}
