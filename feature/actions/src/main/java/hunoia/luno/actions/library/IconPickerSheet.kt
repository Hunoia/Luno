package hunoia.luno.actions.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import hunoia.luno.ui.component.sheet.SheetBottomSearch
import hunoia.luno.ui.icon.BrandIcon
import hunoia.luno.ui.icon.LunoIcon
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.CardInnerSpacing
import hunoia.luno.ui.theme.PageMatchIconSize
import hunoia.luno.ui.theme.SheetContentBottomPadding
import hunoia.luno.ui.theme.SheetContentTopPadding
import hunoia.luno.ui.theme.SmallShape

/** 图标区单选项：key 为 null 表示「默认」图标。icon 是 [LunoIcon] 或品牌 logo `ImageVector`（不归包管）。 */
private data class IconChoiceItem(
    val key: String?,
    val icon: Any,
    /** 可访问性描述（纯图标无文字，用 label 做 contentDescription），也是搜索过滤的语料。 */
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
 * 更换图标弹层：底部 sheet，图标竖向网格（整体随内容滚动）+ 单个输入框
 * （既筛选图标、也是自定义文字/表情）。
 *
 * - 输入非空时**同时**做两件事：过滤图标网格（按 label 包含匹配）+ 充当自定义文字候选。
 * - 确认优先级：输入非空 → 自定义文字（即使没有图标命中）；输入为空 → 选中图标；都无 → 默认。
 * - 点图标只高亮，顶部 ✓ 才生效并关闭；下拉 / 返回 / 点遮罩关闭不提交。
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
    var query by remember(currentKey) {
        mutableStateOf(if (isCustomText) currentKey.orEmpty() else "")
    }

    fun submit() {
        // 输入非空优先（自定义文字 / 表情）；否则选中图标；都无 → 默认。
        onPick(query.trim().takeIf { it.isNotEmpty() } ?: selectedKey)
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
        // 输入（过滤 + 自定义文字）常显在底部悬浮搜索胶囊里，正文只有图标网格。
        bottomBar = { haze ->
            SheetBottomSearch(
                query = query,
                onQueryChange = { query = it },
                placeholder = stringResource(R.string.action_library_icon_custom),
                hazeState = haze,
            )
        },
    ) {
        IconPickerContent(
            selectedKey = selectedKey,
            defaultIcon = defaultIcon,
            onSelect = { selectedKey = it },
            query = query,
            onQueryChange = { query = it },
            showInputField = false,
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(top = SheetContentTopPadding, bottom = SheetContentBottomPadding),
        )
    }
}

/**
 * 图标选择内容（单一实现）：默认项 + 可选品牌前置项 + [IconPalette] 全集，
 * 竖向网格（列数按可用宽度自适应），输入框在网格下方——输入既过滤图标（按 label），
 * 也是自定义文字 / 表情候选。竖向滚动由调用方的滚动容器负责（本组件不自带滚动）。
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
    /** 输入框当前值：非空时过滤网格，确认时优先当作自定义文字。 */
    query: String = "",
    onQueryChange: (String) -> Unit = {},
    /** 是否自带输入框：sheet 把输入放进底部悬浮栏时传 false，正文只留网格。 */
    showInputField: Boolean = true,
    modifier: Modifier = Modifier,
) {
    // 默认图标 label 只在组合期读一次，不进 remember（stringResource 需组合上下文）。
    val defaultLabel = stringResource(R.string.action_library_icon_default)
    val icons = remember(defaultIcon, defaultLabel, leadingIcons) {
        listOf(
            IconChoiceItem(null, defaultIcon, defaultLabel),
        ) + leadingIcons.map { IconChoiceItem(it.key, it.icon, it.label) } +
            IconPalette.all.map { IconChoiceItem(it.key, it.icon, it.label) }
    }
    val filtered = remember(icons, query) {
        val q = query.trim()
        if (q.isEmpty()) icons else icons.filter { it.label.contains(q, ignoreCase = true) }
    }

    // 非 lazy 分块行：图标全集 ~百枚、单枚是纯 Icon，整块组合开销可忽略；
    // 换 LazyVerticalGrid 会嵌进 sheet / 表单的纵向滚动（无界高度崩溃或占满高度挤出输入框），
    // 竖向滚动交给调用方的 scroll 容器（sheet 内容 / 记账表单都是 verticalScroll Column）。
    // 列数按可用宽度自适应，避免固定 6 列在 360dp 手机上横向溢出。
    BoxWithConstraints(modifier = modifier) {
        val cell = PageMatchIconSize * 2
        val columns = ((maxWidth + CardInnerSpacing) / (cell + CardInnerSpacing))
            .toInt()
            .coerceIn(3, 8)
        Column(verticalArrangement = Arrangement.spacedBy(CardInnerSpacing)) {
            filtered.chunked(columns).forEach { rowItems ->
                Row(horizontalArrangement = Arrangement.spacedBy(CardInnerSpacing)) {
                    rowItems.forEach { item ->
                        IconChoice(
                            item = item,
                            selected = item.key == selectedKey,
                            onClick = { onSelect(item.key) },
                        )
                    }
                }
            }
            if (showInputField) {
                LunoDialogField(
                    value = query,
                    onValueChange = onQueryChange,
                    label = stringResource(R.string.action_library_icon_custom),
                    singleLine = true,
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
        // 品牌 logo：多色标识用 Color.Unspecified（保留矢量自带颜色）；单色品牌用其品牌色；
        // 语义图标照旧走主题色。
        val brand = item.icon as? BrandIcon
        val brandTint = brand?.color
        val tint = when {
            brand?.ownColors == true -> Color.Unspecified
            brandTint != null -> brandTint
            selected -> colorScheme.primary
            else -> colorScheme.onSurfaceVariant
        }
        val vector = when (val icon = item.icon) {
            is LunoIcon -> icon.vector
            is BrandIcon -> icon.vector
            is androidx.compose.ui.graphics.vector.ImageVector -> icon
            else -> return
        }
        Icon(
            imageVector = vector,
            contentDescription = item.label,
            tint = tint,
            modifier = Modifier.size(PageMatchIconSize),
        )
    }
}
