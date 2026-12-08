package hunoia.luno.actions.library

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import hunoia.luno.actions.R
import hunoia.luno.actions.icon.IconPalette
import hunoia.luno.ui.component.feedback.LunoIconButton
import hunoia.luno.ui.component.input.LunoDialogField
import hunoia.luno.ui.component.pressClickable
import hunoia.luno.ui.component.sheet.LunoSheet
import hunoia.luno.ui.icon.LunoIcon
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.CardInnerSpacing
import hunoia.luno.ui.theme.PageGutter
import hunoia.luno.ui.theme.PageMatchIconSize
import hunoia.luno.ui.theme.SheetContentTopPadding
import hunoia.luno.ui.theme.SmallShape

/** 图标区单选项：key 为 null 表示「默认」图标。icon 是 [LunoIcon] 或品牌 logo `ImageVector`（不归包管）。 */
private data class IconChoiceItem(
    val key: String?,
    val icon: Any,
    /** 可访问性描述（纯图标无文字，用 label 做 contentDescription）。 */
    val label: String,
)

/**
 * 额外前置图标（品牌 logo 等，不归 [IconPalette]）。
 *
 * 只由调用方传入；[IconPickerContent] 本身不带品牌图，避免 action library / 通知等
 * 也拿到银行 key。
 */
@Immutable
data class PaletteExtraIcon(
    val key: String,
    val label: String,
    val icon: Any,
)

/**
 * 更换图标弹层：底部 sheet，预设图标两排横滚（纯图标，无文字）+ 自定义文字/表情输入。
 *
 * - 点选图标只高亮，顶部 ✓ 才生效并关闭（与输入共用确认）。
 * - 选中图标时输入框清空，二者互斥：确认时输入非空优先走自定义，否则走选中图标，
 *   都没有则 `null`（默认）。
 * - 当前为自定义文字时输入框回填、图标区无选中。
 * - 预设图标随当前图标包切换（[LunoIcon.vector] 读 [hunoia.luno.ui.icon.LocalIconPack]）。
 */
@Composable
fun IconPickerSheet(
    onDismissRequest: () -> Unit,
    onPick: (String?) -> Unit,
    currentKey: String?,
    /** 「默认」项的图标：包内语义图标，或品牌 logo 等不归包管的 `ImageVector`。 */
    defaultIcon: Any,
) {
    val isCustomText = currentKey != null && !IconPalette.looksLikeKey(currentKey)
    var selectedKey by remember(currentKey) {
        mutableStateOf(if (isCustomText) null else currentKey)
    }
    var customText by remember(currentKey) {
        mutableStateOf(if (isCustomText) currentKey.orEmpty() else "")
    }

    fun submit() {
        // 输入非空优先（自定义文字）；否则选中图标；都无 → 默认。
        onPick(customText.trim().takeIf { it.isNotEmpty() } ?: selectedKey)
    }

    LunoSheet(
        onDismissRequest = onDismissRequest,
        title = stringResource(R.string.action_library_icon_title),
        actions = {
            LunoIconButton(
                icon = LunoIcons.Check,
                contentDescription = stringResource(hunoia.luno.design.R.string.confirm),
                onClick = { submit() },
            )
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(top = SheetContentTopPadding, bottom = PageGutter),
            verticalArrangement = Arrangement.spacedBy(CardInnerSpacing),
        ) {
            IconPickerContent(
                selectedKey = selectedKey,
                defaultIcon = defaultIcon,
                onSelect = {
                    selectedKey = it
                    customText = ""
                },
                customText = customText,
                onCustomTextChange = { customText = it },
                allowCustomText = true,
            )
        }
    }
}

/**
 * 图标选择内容（单一实现）：默认项 + 可选品牌前置项 + [IconPalette] 全集，两排横滚，
 * 纯图标无文字，选中高亮；可选自定义文字输入。
 *
 * - [IconPickerSheet] 用它做 sheet 内容；记账编辑表单直接内联同一份（不另开弹层）。
 * - `key` 为 null 表示「默认」图标；[defaultIcon] 是 [LunoIcon] 或品牌 logo `ImageVector`。
 */
@Composable
fun IconPickerContent(
    selectedKey: String?,
    defaultIcon: Any,
    onSelect: (String?) -> Unit,
    /** 品牌 logo 等额外前置项；为空时与旧行为一致。 */
    leadingIcons: List<PaletteExtraIcon> = emptyList(),
    customText: String = "",
    onCustomTextChange: (String) -> Unit = {},
    allowCustomText: Boolean = false,
) {
    IconPaletteStrip(
        selectedKey = selectedKey,
        defaultIcon = defaultIcon,
        onSelect = onSelect,
        leadingIcons = leadingIcons,
    )
    if (allowCustomText) {
        LunoDialogField(
            value = customText,
            onValueChange = onCustomTextChange,
            label = stringResource(R.string.action_library_icon_custom),
            singleLine = true,
        )
    }
}

/**
 * 默认项 + [IconPalette] 全集 + [leadingIcons]，两排横滚，纯图标无文字，选中高亮。
 * 只由 [IconPickerContent] 调用，页面不要另写一份图标网格。
 */
@Composable
private fun IconPaletteStrip(
    selectedKey: String?,
    defaultIcon: Any,
    onSelect: (String?) -> Unit,
    leadingIcons: List<PaletteExtraIcon> = emptyList(),
) {
    // 默认图标 label 只在组合期读一次，不进 remember（stringResource 需组合上下文）。
    val defaultLabel = stringResource(R.string.action_library_icon_default)
    val icons = remember(defaultIcon, defaultLabel, leadingIcons) {
        listOf(
            IconChoiceItem(null, defaultIcon, defaultLabel),
        ) + leadingIcons.map { IconChoiceItem(it.key, it.icon, it.label) } +
            IconPalette.all.map { IconChoiceItem(it.key, it.icon, it.label) }
    }
    IconStrip(
        icons = icons,
        selectedKey = selectedKey,
        onSelect = onSelect,
    )
}

/**
 * 两排图标横滚：一个横滚容器放两行（同一 ScrollState，两行同步滚动）。
 * 纯图标无文字；选中项 primaryContainer 背景高亮。
 */
@Composable
private fun IconStrip(
    icons: List<IconChoiceItem>,
    selectedKey: String?,
    onSelect: (String?) -> Unit,
) {
    val scrollState = rememberScrollState()
    val half = (icons.size + 1) / 2
    // 不 fillMaxWidth：横滚容器宽度由内容决定（行超出视口才可横滚）。
    Column(
        modifier = Modifier.horizontalScroll(scrollState),
        verticalArrangement = Arrangement.spacedBy(CardInnerSpacing),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(CardInnerSpacing)) {
            icons.take(half).forEach { item ->
                IconChoice(
                    item = item,
                    selected = item.key == selectedKey,
                    onClick = { onSelect(item.key) },
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(CardInnerSpacing)) {
            icons.drop(half).forEach { item ->
                IconChoice(
                    item = item,
                    selected = item.key == selectedKey,
                    onClick = { onSelect(item.key) },
                )
            }
        }
    }
}

@Composable
private fun IconChoice(
    item: IconChoiceItem,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .size(PageMatchIconSize * 2)
            .clip(SmallShape)
            .background(if (selected) colorScheme.primaryContainer else Color.Transparent)
            .pressClickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        val vector = when (val icon = item.icon) {
            is LunoIcon -> icon.vector
            is androidx.compose.ui.graphics.vector.ImageVector -> icon
            else -> return
        }
        Icon(
            imageVector = vector,
            contentDescription = item.label,
            tint = if (selected) colorScheme.primary else colorScheme.onSurfaceVariant,
            modifier = Modifier.size(PageMatchIconSize),
        )
    }
}
