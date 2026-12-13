package hunoia.luno.actions.select

import androidx.annotation.Keep
import hunoia.luno.config.model.GestureTriggerType
import kotlinx.serialization.Serializable

/**
 * 动作选择器的输入：要配哪个动作位，或只做一次挑选。
 *
 * 放在 `:feature:actions` 而不是选择器实现 `:feature:picker`：所有动作消费方
 * （手势 / 悬浮球 / 面板 / 识别）都要打开它，而 picker 反过来要读这些模块的数据，
 * 路由若留在 picker 就会形成环。路由是契约，实现留在 picker。
 */
@Keep
@Serializable
data class ActionSelect(
    val gestureButtonId: String = "",
    /** 方向槽序号（0..count-1）；点按 / 长按类动作不使用。 */
    val slot: Int = 0,
    /** 进入时的方向文案（罗盘名 + 角度），只用于标题展示。 */
    val directionLabel: String = "",
    val triggerType: GestureTriggerType = GestureTriggerType.Slide,
    val subGestureId: String = "",
    /** 非空 = 在配识别区里的这条触发。 */
    val globalGestureTriggerId: String = "",
    /** 非空 = 本次不配触钮/子手势，而是在这个动作面板里挑一个面板项。 */
    val actionPanelId: String = "",
    /** true = 只选动作并复制其 Deep Link，不写入任何配置。 */
    val copyDeepLink: Boolean = false,
    /**
     * >=0 = 在改 `actionPanelId` 面板里第 N 项的**长按变体**，否则是新增面板项。
     * 长按变体是面板专属机制：面板自带 500ms 长按判定，见 ActionPanelState。
     */
    val actionPanelItemIndex: Int = -1,
    /** 非空 = 配网格面板：加项只进不出，想换动作就删了重加，所以没有「改已有项」的分支。 */
    val gridPanelId: String = "",
    /** 加项落到的页（派生页数可为最大页 +1，即编辑态虚页，落项即建页）。 */
    val gridPanelPageIndex: Int = 0,
    /**
     * 非空 = 网格面板里要**原位替换**的项 id（如习惯部件删后重选）：
     * 落盘只改该项的 kind/params，保留位置与 span；找不到则回退新增。
     */
    val gridPanelReplaceItemId: String = "",
    /** 非空 = 在配悬浮球的这个槽（见 [FloatBallSlot]），与上面各 id 字段互斥。 */
    val floatBallSlot: String = "",
    /**
     * 非空 = 在配这条显隐场景的触发动作：所选动作**追加**进该场景的
     * [visibilityEnter] 对应方向列表（进入/退出），与上面各 id 字段互斥。
     * 想换动作就删了重加，与网格面板同款只进不出语义。
     */
    val visibilityProfileId: String = "",
    /** [visibilityProfileId] 非空时的触发方向：true = 进入场景，false = 退出场景。 */
    val visibilityEnter: Boolean = true,
    /**
     * 非空 = 只挑一个动作交回调用方，不写入任何配置（识别器「执行动作」输出用）。
     *
     * 选中后发 [hunoia.luno.core.runtime.ActionPickedEvent]（带同一个 token）并收页，
     * 由调用方自己决定把动作存在哪里；不落盘，因此不会写出一份悬空配置。
     */
    val pickActionToken: String = "",
    /**
     * 非空 = 选择结果额外写回**上一个 back stack entry** 的 `SavedStateHandle`（JSON）。
     *
     * 主进程内的导航式调用方（如显隐场景的胶囊点击动作）用它对上 `ConsumePickedAction`；
     * 仍会同时发 [hunoia.luno.core.runtime.ActionPickedEvent]，服务侧宿主可继续走事件。
     * 两个字段都为空时行为不变。
     */
    val pickActionResultKey: String = "",
) {
    /**
     * 本调用方是否支持多选：只对「加项」开放（动作面板新增、网格面板新增）。
     * 长按变体编辑、网格原位替换、手势槽、悬浮球、显隐场景触发动作、复制链接、
     * pick token 均不支持。
     */
    val supportsMultiSelect: Boolean
        get() = (actionPanelId.isNotBlank() && actionPanelItemIndex < 0) ||
            (gridPanelId.isNotBlank() && gridPanelReplaceItemId.isBlank())
}

/** 悬浮球的动作槽：单击 / 长按 / 拖至中央松手（彩蛋）。滑动固定读面板引用，不占槽。 */
object FloatBallSlot {
    const val TAP = "tap"
    const val LONG_PRESS = "longPress"
    const val DROP_CENTER = "dropCenter"

    fun isValid(slot: String): Boolean = slot == TAP || slot == LONG_PRESS || slot == DROP_CENTER
}
