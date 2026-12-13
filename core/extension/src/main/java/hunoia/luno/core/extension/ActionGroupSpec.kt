package hunoia.luno.core.extension

/**
 * 选择页里可展开的动作组。
 *
 * 组只做展示收拢：组头是一行可展开行（与动作行同规格、不可选中），
 * 点按展开/收起，子项仍是具体 [hunoia.luno.core.domain.StoredAction]。
 * [order] 是同一分类内的排序，组按升序排在单动作之前。
 *
 * [label] 用中文常量而不是资源 id：契约层不持资源（与 `ActionDefinition.name` 同口径）。
 */
enum class ActionGroupSpec(
    val key: String,
    val label: String,
    val order: Int,
) {
    QuickToggle("quick_toggle", "快捷开关", 0),
    OpenSettings("open_settings", "打开设置页", 1),

    MediaControl("media_control", "媒体控制", 0),
    VolumeUp("volume_up", "音量增加", 1),
    VolumeDown("volume_down", "音量减小", 2),

    Scroll("scroll", "滚动", 0),

    /** 打开 Luno 自身页面（`internal.openPage` 的变体组）。 */
    Pages("pages", "打开页面", 0),
    ;

    companion object {
        fun byKey(key: String): ActionGroupSpec? = entries.firstOrNull { it.key == key }
    }
}
