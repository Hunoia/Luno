package hunoia.luno.settings.notification

import hunoia.luno.ui.icon.LunoIcon
import hunoia.luno.ui.icon.LunoIcons

/** 预设预览里可点选、并在下方快捷调整卡高亮的字段。 */
internal enum class IslandPreviewField {
    Capsule,
    Title,
    Subtitle,
    ShadeTitle,
    ShadeText,
    ToastText,
    Divider,
    Hint,
    Action,
    Progress,
    Extras,
    Icon,
}

/** 调整卡标题行展示的字段图标，帮助确认当前正在改哪一块。 */
internal val IslandPreviewField.icon: LunoIcon
    get() = when (this) {
        IslandPreviewField.Capsule -> LunoIcons.Crop32
        IslandPreviewField.Title -> LunoIcons.TextFields
        IslandPreviewField.Subtitle -> LunoIcons.Description
        IslandPreviewField.ShadeTitle -> LunoIcons.Notifications
        IslandPreviewField.ShadeText -> LunoIcons.Description
        IslandPreviewField.ToastText -> LunoIcons.Message
        IslandPreviewField.Divider -> LunoIcons.HorizontalRule
        IslandPreviewField.Hint -> LunoIcons.Message
        IslandPreviewField.Action -> LunoIcons.TouchApp
        IslandPreviewField.Progress -> LunoIcons.Speed
        IslandPreviewField.Extras -> LunoIcons.List
        IslandPreviewField.Icon -> LunoIcons.Image
    }
