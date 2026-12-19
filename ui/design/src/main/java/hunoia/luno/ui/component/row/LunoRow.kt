package hunoia.luno.ui.component.row

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActionScope
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldDecorator
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.imageLoader
import hunoia.luno.ui.component.LunoSwitch
import hunoia.luno.ui.component.input.TextEditCommand
import hunoia.luno.ui.component.input.rememberControlledTextFieldState
import hunoia.luno.ui.component.menu.LunoMenuState
import hunoia.luno.ui.component.menu.lunoMenuTrigger
import hunoia.luno.ui.component.pressScale
import hunoia.luno.ui.icon.LunoIcon
import hunoia.luno.ui.theme.DisabledAlpha
import hunoia.luno.ui.theme.LargeShape
import hunoia.luno.ui.theme.ListRowMinHeight
import hunoia.luno.ui.theme.MotionSelection
import hunoia.luno.ui.theme.RowIconSize
import hunoia.luno.ui.theme.SmallShape
import hunoia.luno.ui.theme.cardSurfaceColor
import hunoia.luno.ui.theme.lunoCursorBrush
import hunoia.luno.ui.theme.subtleSurfaceColor

/**
 * 列表行的唯一实现，三种预设共用：内边距由页面 gutter 或 [LunoGroup] 提供，
 * 行高下界 `ListRowMinHeight`，命中区按 ui-guidelines §1 第 6 条三档判据。
 * `leading` 与 icon/iconBitmap/iconModel/textIcon 互斥（自定义优先）；
 * 四种图标参数是唯一允许的图标入口。
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun LunoRowBase(
    modifier: Modifier = Modifier,
    title: String = "",
    shape: Shape = LargeShape,
    enabled: Boolean = true,
    subtitle: String = "",
    subtitleColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    headline: (@Composable () -> Unit)? = null,
    marquee: Boolean = false,
    icon: LunoIcon? = null,
    iconBitmap: androidx.compose.ui.graphics.ImageBitmap? = null,
    iconModel: Any? = null,
    textIcon: hunoia.luno.core.domain.TextIcon? = null,
    /** 图标着色（如冻结行灰度）：只作用于 [iconModel]（AsyncImage）路径。 */
    iconColorFilter: ColorFilter? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    /** 下拉菜单触发器：非空时整行按下即开菜单（替代 [onClick] 的点击语义）。 */
    menuState: LunoMenuState? = null,
    onSelectedChange: ((Boolean) -> Unit)? = null,
    selected: Boolean = false,
    selectionRole: Role = Role.Checkbox,
    /** 整行开关：非空时整行 toggleable(Role.Switch)，内部开关只做视觉展示。 */
    toggleChecked: Boolean? = null,
    onToggleChange: ((Boolean) -> Unit)? = null,
    containerColor: Color? = null,
    selectedContainerColor: Color? = null,
    /** 可展开行等需要播报「已展开 / 已收起」时传入；null = 不额外播报。 */
    stateDescription: String? = null,
    /**
     * 视觉弱化但仍可交互（对象本身已关闭的行）：只改透明度，不摘点击。
     * 与 [enabled] 正交——[enabled] = false 才是真的不可点。
     */
    muted: Boolean = false,
) {
    val colorScheme = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val selectable = onSelectedChange != null
    // 大卡分割线风格：行不画自身底色/圆角，由 LunoGroup 的卡片统一托底；
    // 仅顶部画分割线（首行除外）。选中色保留，保证多选态可见。
    val inDividedCard = LocalInDividedCard.current
    // 分割线左起点：有 leading 时越过图标（对齐文字列），否则对齐行内边距
    // （ListItemStartPadding + 图标 + LeadingContentEndPadding，均为 16dp）。
    val hasLeading = leading != null || textIcon != null || icon != null ||
        iconBitmap != null || iconModel != null
    val dividerStartInset = RowInnerPadding + (if (hasLeading) RowIconSize + 16.dp else 0.dp)

    val background by animateColorAsState(
        targetValue = if (selectable && selected) {
            selectedContainerColor ?: colorScheme.primaryContainer
        } else if (inDividedCard) {
            Color.Transparent
        } else {
            containerColor ?: cardSurfaceColor()
        },
        animationSpec = tween(MotionSelection),
        label = "lunoRowBackground",
    )
    val iconTint = if (selectable && selected) colorScheme.primary else colorScheme.onSurfaceVariant

    val clickableModifier = when {
        // 下拉菜单触发器：按下即开、按住滑选，不再挂 clickable（见 LunoMenuTrigger）。
        menuState != null -> Modifier.lunoMenuTrigger(menuState, enabled = enabled)

        // 整行开关：由行承担 Role.Switch + 开关状态，内部 Switch 清空语义且不可独立点击。
        toggleChecked != null && onToggleChange != null -> Modifier.toggleable(
            value = toggleChecked,
            interactionSource = interactionSource,
            indication = null,
            enabled = enabled,
            role = Role.Switch,
            onValueChange = onToggleChange,
        )

        // 可选行：点击切选中；带长按时也必须保留 selectionRole 与选中态（不能丢进普通组合点击分支）。
        selectable && onLongClick != null -> Modifier.combinedClickable(
            interactionSource = interactionSource,
            indication = null,
            enabled = enabled,
            role = selectionRole,
            onClick = { onSelectedChange(!selected) },
            onLongClick = onLongClick,
        )

        selectable -> Modifier.clickable(
            interactionSource = interactionSource,
            indication = null,
            enabled = enabled,
            role = selectionRole,
            onClick = { onSelectedChange(!selected) },
        )

        onLongClick != null && onClick != null -> Modifier.combinedClickable(
            interactionSource = interactionSource,
            indication = null,
            enabled = enabled,
            onClick = onClick,
            onLongClick = onLongClick,
        )

        onClick != null -> Modifier.clickable(
            interactionSource = interactionSource,
            indication = null,
            enabled = enabled,
            onClick = onClick,
        )

        // 仅长按（单击不做事）：与「长按+单击」共用 combinedClickable，单击给空实现。
        onLongClick != null -> Modifier.combinedClickable(
            interactionSource = interactionSource,
            indication = null,
            enabled = enabled,
            onClick = {},
            onLongClick = onLongClick,
        )

        else -> Modifier
    }

    ListItem(
        modifier = modifier
            // 行高下界走行自己的 token（56，与 FlClash listRowMinHeight 同档）：M3 1.5 的
            // ListItem 自己也按 56 兜底，这里显式写出来，M3 改动时不至于静默变矮。
            .heightIn(min = ListRowMinHeight)
            .alpha(if (enabled && !muted) 1f else DisabledAlpha)
            // 行不加 ripple（§5.3），点击反馈靠按压缩放；菜单触发器按下即开，不加缩放
            // （否则按住滑选期间整行一直缩着）。
            .then(if (menuState == null) Modifier.pressScale(interactionSource) else Modifier)
            .then(clickableModifier)
            .clip(if (inDividedCard) RectangleShape else shape)
            .background(background)
            .then(Modifier.groupItemTopLine(shape, dividerStartInset))
            .semantics(mergeDescendants = true) {
                if (selectable) this.selected = selected
                stateDescription?.let { this.stateDescription = it }
            },
        // M3 1.5.0 起标题参数改名 content（旧 headlineContent 重载已弃用）。
        content = headline ?: {
            Text(
                modifier = if (marquee) Modifier.basicMarquee(velocity = MarqueeVelocity) else Modifier,
                text = title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.titleMedium,
            )
        },
        supportingContent = subtitle.takeIf { it.isNotEmpty() }?.let { s ->
            {
                Text(
                    text = s,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
        leadingContent = leading
            ?: textIcon?.let { ti -> { hunoia.luno.ui.component.TextIconGlyph(text = ti.text, size = RowIconSize, color = iconTint) } }
            ?: icon?.let { iv ->
                {
                    Icon(
                        modifier = Modifier.size(RowIconSize),
                        imageVector = iv.vector,
                        contentDescription = null,
                        tint = iconTint,
                    )
                }
            }
            ?: iconBitmap?.let { bm ->
                {
                    Image(
                        bitmap = bm,
                        modifier = Modifier.size(RowIconSize).clip(SmallShape),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                    )
                }
            }
            ?: iconModel?.let { model ->
                {
                    // Coil 快速滚动时请求被取消 / 内存缓存逐出，AsyncImage 会短暂处于
                    // Empty（加载中）或 Error 态；无占位则整格渲染空白（冻结管理页长列表
                    // 实测：滚到下面个别图标空白，重滚才恢复）。占位/错误用中性色块兜底。
                    val iconPlaceholder = ColorPainter(subtleSurfaceColor())
                    AsyncImage(
                        modifier = Modifier.size(RowIconSize).clip(SmallShape),
                        model = model,
                        contentDescription = null,
                        imageLoader = LocalContext.current.imageLoader,
                        contentScale = ContentScale.Crop,
                        colorFilter = iconColorFilter,
                        placeholder = iconPlaceholder,
                        error = iconPlaceholder,
                    )
                }
            },
        trailingContent = trailing,
        colors = ListItemDefaults.colors(
            containerColor = Color.Transparent,
            headlineColor = colorScheme.onSurface,
            leadingIconColor = iconTint,
            trailingIconColor = colorScheme.onSurfaceVariant,
            supportingColor = subtitleColor,
        ),
    )
}

private val MarqueeVelocity = 50.dp // 跑马灯速度参数（dp/s），非间距令牌

private val chevron: @Composable () -> Unit = { LunoNavChevron() }

/** 导航 / 设置行：有 onClick 且无 trailing 时自动带右箭头。 */
@Composable
fun LunoSettingsRow(
    title: String,
    modifier: Modifier = Modifier,
    icon: LunoIcon? = null,
    iconBitmap: androidx.compose.ui.graphics.ImageBitmap? = null,
    iconModel: Any? = null,
    textIcon: hunoia.luno.core.domain.TextIcon? = null,
    /** 图标着色（如冻结行灰度）：只作用于 [iconModel]（AsyncImage）路径。 */
    iconColorFilter: ColorFilter? = null,
    subtitle: String = "",
    subtitleColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    /** 下拉菜单触发器：非空时整行按下即开菜单（替代 [onClick] 的点击语义）。 */
    menuState: LunoMenuState? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    shape: Shape = LargeShape,
    enabled: Boolean = true,
    /** 可展开行等需要播报「已展开 / 已收起」时传入。 */
    stateDescription: String? = null,
    /**
     * 视觉弱化但仍可交互：用于「对象已关闭、行仍是可点入口」的行（如已停用的规则）。
     * 与 [enabled] 正交——[enabled] = false 才是真的不可点；箭头照常显示。
     */
    muted: Boolean = false,
) {
    LunoRowBase(
        title = title,
        modifier = modifier,
        shape = shape,
        enabled = enabled,
        muted = muted,
        subtitle = subtitle,
        subtitleColor = subtitleColor,
        icon = icon,
        iconBitmap = iconBitmap,
        iconModel = iconModel,
        textIcon = textIcon,
        iconColorFilter = iconColorFilter,
        leading = leading,
        trailing = trailing ?: chevron.takeIf { enabled && (onClick != null || menuState != null) },
        onClick = onClick,
        onLongClick = onLongClick,
        menuState = menuState,
        stateDescription = stateDescription,
    )
}

/**
 * 单次动作行：搜索 / 历史 / 剪贴板 / 创建入口 / 选择器跳转等「点击即执行」的行。
 * 无选择态、无导航箭头，语义保持普通可点击；不要套 [LunoSelectableRow] + `selected = false`
 * 顶替（那会被读屏播报成复选框 / 单选框，ui-guidelines §4.1）。
 */
@Composable
fun LunoActionRow(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String = "",
    subtitleColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    headline: (@Composable () -> Unit)? = null,
    marquee: Boolean = false,
    icon: LunoIcon? = null,
    iconBitmap: androidx.compose.ui.graphics.ImageBitmap? = null,
    iconModel: Any? = null,
    textIcon: hunoia.luno.core.domain.TextIcon? = null,
    iconColorFilter: ColorFilter? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    shape: Shape = LargeShape,
    enabled: Boolean = true,
    containerColor: Color? = null,
    muted: Boolean = false,
) {
    LunoRowBase(
        title = title,
        modifier = modifier,
        shape = shape,
        enabled = enabled,
        muted = muted,
        subtitle = subtitle,
        subtitleColor = subtitleColor,
        headline = headline,
        marquee = marquee,
        icon = icon,
        iconBitmap = iconBitmap,
        iconModel = iconModel,
        textIcon = textIcon,
        iconColorFilter = iconColorFilter,
        leading = leading,
        trailing = trailing,
        onClick = onClick,
        onLongClick = onLongClick,
        containerColor = containerColor,
    )
}

/** 可选中行：用于选择器、快速搜索结果等真正有选中态的场景；单次动作行走 [LunoActionRow]。 */
@Composable
fun LunoSelectableRow(
    selected: Boolean,
    onSelectedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    title: String = "",
    subtitle: String = "",
    subtitleColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    headline: (@Composable () -> Unit)? = null,
    marquee: Boolean = false,
    icon: LunoIcon? = null,
    iconBitmap: androidx.compose.ui.graphics.ImageBitmap? = null,
    iconModel: Any? = null,
    textIcon: hunoia.luno.core.domain.TextIcon? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    shape: Shape = LargeShape,
    enabled: Boolean = true,
    /** true=单选（语义 role 用 RadioButton），false=多选（Checkbox）。 */
    singleSelect: Boolean = false,
    containerColor: Color? = null,
    selectedContainerColor: Color? = null,
) {
    LunoRowBase(
        title = title,
        modifier = modifier,
        shape = shape,
        enabled = enabled,
        subtitle = subtitle,
        subtitleColor = subtitleColor,
        headline = headline,
        marquee = marquee,
        icon = icon,
        iconBitmap = iconBitmap,
        iconModel = iconModel,
        textIcon = textIcon,
        leading = leading,
        trailing = trailing,
        onLongClick = onLongClick,
        onSelectedChange = onSelectedChange,
        selected = selected,
        selectionRole = if (singleSelect) Role.RadioButton else Role.Checkbox,
        containerColor = containerColor,
        selectedContainerColor = selectedContainerColor,
    )
}

/**
 * 开关行。`onClick == null` 时整行即开关：行承担 `Role.Switch` 与开 / 关状态，
 * 行尾 `LunoSwitch` 只做视觉展示（`onCheckedChange = null`，不产生第二个焦点）。
 * 只有给 `onClick`（整行是导航入口）时才拆成「行导航 + 独立开关」两个焦点。
 */
@Composable
fun LunoSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    icon: LunoIcon? = null,
    iconBitmap: androidx.compose.ui.graphics.ImageBitmap? = null,
    iconModel: Any? = null,
    textIcon: hunoia.luno.core.domain.TextIcon? = null,
    subtitle: String = "",
    subtitleColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    onClick: (() -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
    shape: Shape = LargeShape,
    enabled: Boolean = true,
) {
    val wholeRowToggle = onClick == null
    LunoRowBase(
        title = title,
        modifier = modifier,
        shape = shape,
        enabled = enabled,
        subtitle = subtitle,
        subtitleColor = subtitleColor,
        icon = icon,
        iconBitmap = iconBitmap,
        iconModel = iconModel,
        textIcon = textIcon,
        leading = leading,
        trailing = {
            LunoSwitch(
                enabled = enabled,
                checked = checked,
                onCheckedChange = if (wholeRowToggle) null else onCheckedChange,
            )
        },
        onClick = onClick,
        toggleChecked = if (wholeRowToggle) checked else null,
        onToggleChange = if (wholeRowToggle) onCheckedChange else null,
    )
}

/**
 * 行内输入行：标签左、无边框输入右（右对齐），底色与触控高度对齐 [LunoSettingsRow]，
 * 供编辑页把短字段收进 [LunoGroup] 分段卡片。错误态输入值与 [subtitle] 走 error 色。
 *
 * 外形走 [LunoGroupItem]：分段风格是独立圆角块，大卡分割线风格由组卡片托底并补分割线。
 */
@Composable
fun LunoInputRow(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    subtitle: String = "",
    subtitleColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    /** 说明可能是一句话（如「单位只改显示标签」）：允许换行，超过行数才省略。 */
    subtitleMaxLines: Int = 1,
    isError: Boolean = false,
    singleLine: Boolean = true,
    shape: Shape = LargeShape,
    focusRequester: FocusRequester? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    trailing: (@Composable () -> Unit)? = null,
    /** 非空时在光标 / 选区插入一次文本（占位下拉）。 */
    insertRequest: String? = null,
    onInsertRequestConsumed: () -> Unit = {},
) {
    val colorScheme = MaterialTheme.colorScheme
    val fieldState = rememberControlledTextFieldState(value, onValueChange, insertRequest, onInsertRequestConsumed)
    val currentKeyboardActions by rememberUpdatedState(keyboardActions)
    val currentImeAction by rememberUpdatedState(keyboardOptions.imeAction)
    val keyboardActionHandler = remember {
        KeyboardActionHandler { performDefaultAction ->
            val actionScope = object : KeyboardActionScope {
                override fun defaultKeyboardAction(imeAction: ImeAction) = performDefaultAction()
            }
            val action = when (currentImeAction) {
                ImeAction.Done -> currentKeyboardActions.onDone
                ImeAction.Go -> currentKeyboardActions.onGo
                ImeAction.Next -> currentKeyboardActions.onNext
                ImeAction.Previous -> currentKeyboardActions.onPrevious
                ImeAction.Search -> currentKeyboardActions.onSearch
                ImeAction.Send -> currentKeyboardActions.onSend
                else -> null
            }
            if (action != null) action(actionScope) else performDefaultAction()
        }
    }
    LunoGroupItem(shape = shape, modifier = modifier) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = ListRowMinHeight)
                    .padding(horizontal = RowInnerPadding),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleMedium,
                    color = colorScheme.onSurfaceVariant,
                )
                // 占位与输入叠在同一个定宽容器里：宽度必须落在 BasicTextField 本体上
                // （decorator 的核心文本节点拿松约束自适宽，TextAlign.End 不生效）。
                Box(modifier = Modifier.weight(1f)) {
                    if (value.isEmpty() && placeholder.isNotEmpty()) {
                        Text(
                            text = placeholder,
                            style = MaterialTheme.typography.titleMedium.copy(textAlign = TextAlign.End),
                            color = colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    BasicTextField(
                        state = fieldState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier),
                        textStyle = MaterialTheme.typography.titleMedium.copy(
                            textAlign = TextAlign.End,
                            color = if (isError) colorScheme.error else colorScheme.onSurface,
                        ),
                        cursorBrush = lunoCursorBrush(),
                        lineLimits = if (singleLine) {
                            TextFieldLineLimits.SingleLine
                        } else {
                            TextFieldLineLimits.MultiLine()
                        },
                        keyboardOptions = keyboardOptions,
                        onKeyboardAction = keyboardActionHandler,
                    )
                }
                trailing?.invoke()
            }
            if (subtitle.isNotEmpty()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isError) colorScheme.error else subtitleColor,
                    maxLines = subtitleMaxLines,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = RowInnerPadding, end = RowInnerPadding, bottom = 10.dp),
                )
            }
        }
    }
}

/**
 * 卡内无边框输入：组标题作标签，卡内只有输入与常驻提示行，网址模板这类长内容用。
 * 底色与行组件一致；错误态输入值与 [supportingText] 走 error 色。
 * 外形走 [LunoGroupItem]，与 [LunoInputRow] 同一套分段 / 大卡两风格规则。
 */
@Composable
fun LunoCardInput(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String = "",
    placeholder: String = "",
    supportingText: String = "",
    isError: Boolean = false,
    enabled: Boolean = true,
    singleLine: Boolean = true,
    minLines: Int = 1,
    shape: Shape = LargeShape,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    trailing: (@Composable () -> Unit)? = null,
    /** 外部请求正文焦点（点格式工具条时把光标送回正文）。 */
    focusRequester: FocusRequester? = null,
    /** 非空时在光标 / 选区插入一次文本（占位下拉）。 */
    insertRequest: String? = null,
    onInsertRequestConsumed: () -> Unit = {},
    /** 选中文字时把 [insertRequest] 当对称标记包裹选区（笔记的粗体 / 斜体等）。 */
    insertWrapsSelection: Boolean = false,
    /** 非空时读取当前文本 / 选区并应用一次外部编辑（笔记的整行格式切换）。 */
    textEditCommand: TextEditCommand? = null,
    onTextEditCommandConsumed: () -> Unit = {},
    /** 输入层变换（写回文本）：笔记的回车续列表走这一口；null = 默认行为。 */
    inputTransformation: InputTransformation? = null,
    /** 输入正文样式；默认 titleMedium，长文编辑（笔记）传 bodyLarge 降低字重。 */
    textStyle: TextStyle = MaterialTheme.typography.titleMedium,
    /**
     * 显示层变换（不写回文本）：笔记的 Markdown 语法着色 / 标记隐藏走这一口，
     * 不新建第二套输入框（ui-guidelines §1 第 1 条）。
     */
    outputTransformation: OutputTransformation? = null,
) {
    val colorScheme = MaterialTheme.colorScheme
    // 禁用态与行组件同口径（0.38 透明度），避免看起来还能输入。
    val valueColor = when {
        !enabled -> colorScheme.onSurface.copy(alpha = 0.38f)
        isError -> colorScheme.error
        else -> colorScheme.onSurface
    }
    val fieldState = rememberControlledTextFieldState(
        value = value,
        onValueChange = onValueChange,
        insertRequest = insertRequest,
        onInsertRequestConsumed = onInsertRequestConsumed,
        insertWrapsSelection = insertWrapsSelection,
        textEditCommand = textEditCommand,
        onTextEditCommandConsumed = onTextEditCommandConsumed,
    )
    LunoGroupItem(shape = shape, modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = RowInnerPadding, vertical = 12.dp),
        ) {
            // 组标题能充当标签时留空；组里混有多种输入（如「排除内容」）时必须显式给。
            if (label.isNotEmpty()) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(bottom = 4.dp),
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                BasicTextField(
                    state = fieldState,
                    modifier = Modifier
                        .weight(1f)
                        .then(
                            if (focusRequester != null) {
                                Modifier.focusRequester(focusRequester)
                            } else {
                                Modifier
                            },
                        ),
                    enabled = enabled,
                    textStyle = textStyle.copy(color = valueColor),
                    cursorBrush = lunoCursorBrush(),
                    lineLimits = if (singleLine) {
                        TextFieldLineLimits.SingleLine
                    } else {
                        TextFieldLineLimits.MultiLine(minHeightInLines = minLines)
                    },
                    keyboardOptions = keyboardOptions,
                    inputTransformation = inputTransformation,
                    outputTransformation = outputTransformation,
                    decorator = TextFieldDecorator { innerField ->
                        Box(Modifier.fillMaxWidth()) {
                            if (value.isEmpty() && placeholder.isNotEmpty()) {
                                Text(
                                    text = placeholder,
                                    style = textStyle,
                                    color = colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            innerField()
                        }
                    },
                )
                trailing?.invoke()
            }
            if (supportingText.isNotEmpty()) {
                Text(
                    text = supportingText,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isError) colorScheme.error else colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
    }
}
