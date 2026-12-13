package hunoia.luno.ui.component.sheet

import androidx.compose.runtime.Composable

/**
 * 应用选择器的注入点。
 *
 * 动作库不依赖搜索 / 权限模块：选择器由 `:app` 提供，这里只声明它需要什么。
 * 用类而不直接传多个 lambda，避免参数顺序成为隐式契约。
 */
class AppPickerRequest(
    val selectedPackageNames: List<String>,
    val selectedUserId: Int?,
    /** 页面标题；null = 通用「选择应用」。 */
    val title: String? = null,
    /**
     * true = 选择按 `pkg#userId` 区分主应用与分身（最近应用黑名单）。
     * false = 只认裸包名（通知胶囊 / 情景名单 / 显隐规则）。
     */
    val distinguishUsers: Boolean = false,
    /** 单选场景点击即确认；多选（如可见性规则）需要底部确认按钮。 */
    val confirmOnSelect: Boolean = true,
    val onDismiss: () -> Unit,
    val onConfirm: (List<String>) -> Unit,
    /** 单选（含分身 userId）：点击即确认。 */
    val onSelect: ((packageName: String, userId: Int) -> Unit)?,
    /**
     * 结果回传的 [androidx.lifecycle.SavedStateHandle] key。
     *
     * 同一页开多个应用选择器时（如搜索引擎的「目标应用」与「图片目标应用」），各用不同 key，
     * 回页时按 key 各取各的结果，避免串写。单选择器场景用默认即可。
     */
    val resultKey: String = APP_PICKER_RESULT_PACKAGES,
)

typealias AppPickerSlot = @Composable (AppPickerRequest) -> Unit

/** 一次应用选择的结果：选中的包名列表 +（单选克隆应用的）用户 id。 */
class AppPickerResult(
    val packageNames: List<String>,
    /** 单选时保留分身用户 id；多选 / 非克隆为 null。 */
    val userId: Int? = null,
)

/** [AppPicker] 路由回传结果的 [androidx.lifecycle.SavedStateHandle] key（存包名列表）。 */
const val APP_PICKER_RESULT_PACKAGES = "app_picker_result_packages"

/** [AppPicker] 路由回传结果的 [androidx.lifecycle.SavedStateHandle] key（存用户 id；<0 = null）。 */
const val APP_PICKER_RESULT_USER_ID = "app_picker_result_user_id"
