package hunoia.luno.config.model.notification

import androidx.annotation.Keep
import hunoia.luno.core.domain.NotificationActionSpec
import hunoia.luno.core.domain.NotificationActionTarget
import kotlinx.serialization.Serializable

/**
 * 按钮的预设级策略：**呈现与槽位全在这里**，调用方只给动作语义。
 *
 * 固定两个槽位（岛 / 通知栏都最多 2 个按钮），每个槽位从「调用方第 1/2 个动作」或
 * 「预设动作 1/2」里取一个来源，因此显隐、排序、样式、图标、文案模板、收起行为都由
 * 预设决定。默认槽位 = 调用方原顺序（无底色）。
 */
@Serializable
@Keep
data class NotificationActionStyle(
    /** 动作没有声明 `collapseOnClick`、槽位也没指定时的默认值。 */
    val defaultCollapseOnClick: Boolean = true,
    /** 两个槽位（不足/多余都按 2 截断）；空 = 不显示按钮。 */
    val slots: List<NotificationActionSlot> = DEFAULT_SLOTS,
    /** 预设自带动作（关闭通知 / 收起岛），供槽位引用；最多 2 个。 */
    val presetActions: List<PresetAction> = emptyList(),
) {
    companion object {
        /** 通知栏与岛最多都只放 2 个按钮。 */
        const val MAX_SLOTS = 2

        /** 预设自带动作上限。 */
        const val MAX_PRESET_ACTIONS = 2

        /** 默认槽位：调用方第 1 / 第 2 个，都不加实底（样式只在预设里显式开）。 */
        val DEFAULT_SLOTS: List<NotificationActionSlot> = listOf(
            NotificationActionSlot(source = NotificationActionSource.CALLER_FIRST),
            NotificationActionSlot(source = NotificationActionSource.CALLER_SECOND),
        )
    }
}

/** 胶囊按钮的呈现样式；颜色只对超级岛生效，通知栏只换图标 / 文案。 */
@Serializable
@Keep
enum class NotificationActionButtonStyle {
    /** 无底色文字。 */
    PLAIN,

    /** 无底色 + 自定义文字色。 */
    TEXT_COLOR,

    /** 实底 + 固定系统蓝 / 白字。 */
    FILLED_SYSTEM,

    /** 实底，底色跟随通知强调色（习惯色），文字按对比度自动黑 / 白。 */
    FILLED_ACCENT,

    /** 实底 + 自定义底色 / 文字色。 */
    FILLED_CUSTOM,
}

/** 按钮槽位的来源。 */
@Serializable
@Keep
enum class NotificationActionSource {
    /** 调用方声明的第 1 个动作。 */
    CALLER_FIRST,

    /** 调用方声明的第 2 个动作。 */
    CALLER_SECOND,

    /** 预设动作 1（关闭通知 / 收起岛）。 */
    PRESET_FIRST,

    /** 预设动作 2。 */
    PRESET_SECOND,
}

/** 一个按钮槽位的呈现配置。 */
@Serializable
@Keep
data class NotificationActionSlot(
    /** 该槽位显示哪个动作。 */
    val source: NotificationActionSource = NotificationActionSource.CALLER_FIRST,
    /**
     * 动作放在岛的哪一行：整行按钮（[NotificationActionPlace.ROW]）或底部提示行的图文标签
     * （[NotificationActionPlace.HINT]）。提示行只能放一个动作，多个 HINT 槽位只取第一个。
     */
    val place: NotificationActionPlace = NotificationActionPlace.ROW,
    /** 关闭后该槽位不占位（后面的槽位顺位上移）。 */
    val visible: Boolean = true,
    /** 按钮样式；颜色只对超级岛生效，通知栏按钮只有图标与文案。 */
    val buttonStyle: NotificationActionButtonStyle = NotificationActionButtonStyle.PLAIN,
    /** [NotificationActionButtonStyle.FILLED_CUSTOM] 的底色（ARGB）；null = 系统蓝。 */
    val backgroundColor: Int? = null,
    /** [NotificationActionButtonStyle.TEXT_COLOR] / [NotificationActionButtonStyle.FILLED_CUSTOM] 的文字色；null = 自动。 */
    val textColor: Int? = null,
    /** 按钮图标 PNG；null = 用来源动作自己的图标。 */
    val iconPath: String? = null,
    /** 按钮文案模板；空 = 不显示该按钮。默认引用动作自身标题。 */
    val titleTemplate: String = "{actionTitle}",
    /**
     * 点击后是否收起岛：`null` = 跟随动作自身语义（再回退
     * [NotificationActionStyle.defaultCollapseOnClick]）。系统动作形态下不生效。
     */
    val collapseOnClick: Boolean? = null,
)

/**
 * 预设自带的按钮动作：**只做通知本地动作**，不绑定动作库。
 *
 * - [PresetActionKind.DISMISS]：撤掉这条通知；
 * - [PresetActionKind.COLLAPSE]：只收起岛（`clickWithCollapse`），通知留在通知栏。
 */
@Serializable
@Keep
data class PresetAction(
    val title: String = "",
    val iconPath: String? = null,
    val kind: PresetActionKind = PresetActionKind.DISMISS,
)

/** 预设动作放在岛的哪一行。 */
@Serializable
@Keep
enum class NotificationActionPlace {
    /** `textButton` 整行按钮（默认）。 */
    ROW,

    /**
     * 底部提示行的图文标签（`hintInfo`）：不占整行，和提示文字并排；
     * 无法自定义底色（真机验证 `colorContentBg` / `actionBgColor` 均不生效）。
     */
    HINT,
}

/** 预设动作能做的事；扩展时同步设置页的选项文案与 [resolveActions]。 */
@Serializable
@Keep
enum class PresetActionKind {
    /** 关闭通知。 */
    DISMISS,

    /** 收起岛，通知留在通知栏。 */
    COLLAPSE,
}

/** 预设槽位解析后的一条按钮（门面据此渲染，不再回看调用方顺序）。 */
data class ResolvedNotificationAction(
    val action: NotificationActionSpec,
    /** 预设槽位的按钮样式。 */
    val buttonStyle: NotificationActionButtonStyle,
    /** 自定义底色（仅 FILLED_CUSTOM 读）。 */
    val backgroundColor: Int?,
    /** 自定义文字色（TEXT_COLOR / FILLED_CUSTOM 读）。 */
    val textColor: Int?,
    /** 预设槽位的文案模板；空 = 用 [action] 的文案。 */
    val titleTemplate: String,
    /** 预设槽位覆盖后的图标；null = 用动作自带图标。 */
    val iconPath: String?,
    /** 预设槽位强制的收起行为；null = 跟随动作语义。 */
    val collapseOnClick: Boolean?,
    /** 该动作放在整行还是底部提示行。 */
    val place: NotificationActionPlace,
)

/**
 * 按预设槽位解析最终按钮列表：可见槽位 → 取来源 → 丢弃缺失来源 → 同来源去重 → 截断到 2 个。
 *
 * 纯函数，不碰模板渲染（文案模板要用调用方的占位表，由门面渲染）。
 */
fun NotificationActionStyle.resolveActions(
    callerActions: List<NotificationActionSpec>,
): List<ResolvedNotificationAction> {
    val presetSpecs = presetActions.take(NotificationActionStyle.MAX_PRESET_ACTIONS).mapIndexed { index, preset ->
        NotificationActionSpec(
            key = "preset_$index",
            title = preset.title,
            target = when (preset.kind) {
                PresetActionKind.DISMISS -> NotificationActionTarget.Dismiss
                PresetActionKind.COLLAPSE -> NotificationActionTarget.Collapse
            },
            iconPath = preset.iconPath,
            // 「收起岛」靠 SystemUI 收尾：动作本身是空操作，必须让它收起。
            collapseOnClick = if (preset.kind == PresetActionKind.COLLAPSE) true else null,
        )
    }
    val used = mutableSetOf<NotificationActionSource>()
    return buildList {
        for (slot in slots.take(NotificationActionStyle.MAX_SLOTS)) {
            if (!slot.visible) continue
            if (!used.add(slot.source)) continue
            val source = when (slot.source) {
                NotificationActionSource.CALLER_FIRST -> callerActions.getOrNull(0)
                NotificationActionSource.CALLER_SECOND -> callerActions.getOrNull(1)
                NotificationActionSource.PRESET_FIRST -> presetSpecs.getOrNull(0)
                NotificationActionSource.PRESET_SECOND -> presetSpecs.getOrNull(1)
            } ?: continue
            add(
                ResolvedNotificationAction(
                    action = source,
                    buttonStyle = slot.buttonStyle,
                    backgroundColor = slot.backgroundColor,
                    textColor = slot.textColor,
                    titleTemplate = slot.titleTemplate,
                    iconPath = slot.iconPath ?: source.iconPath,
                    collapseOnClick = slot.collapseOnClick,
                    place = slot.place,
                ),
            )
            if (size == NotificationActionStyle.MAX_SLOTS) break
        }
    }
}
