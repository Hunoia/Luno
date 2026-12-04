package hunoia.luno.ui.settings.action

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import hunoia.luno.R
import hunoia.luno.config.model.appearance.ShadowStrength
import hunoia.luno.config.model.appearance.ShapeMode
import hunoia.luno.config.model.appearance.ShapeModeSetting
import hunoia.luno.config.model.appearance.ShapeSetting
import hunoia.luno.config.model.appearance.UiAppearancePresets
import hunoia.luno.config.model.appearance.UiAppearanceSettings
import hunoia.luno.ui.component.row.LunoGroupScope
import hunoia.luno.ui.component.row.group
import hunoia.luno.ui.theme.ContentBottom
import hunoia.luno.ui.theme.ListSpacing
import hunoia.luno.ui.theme.ShapeRole
import hunoia.luno.ui.theme.SheetContentTopPadding
import hunoia.luno.ui.theme.radiusOptions
import kotlin.math.roundToInt

/**
 * 外观页两张高级设置 sheet：圆角与模糊。
 *
 * 它们都是纯 dropdown / 滑杆，点开不会再叠第二层弹层；主题、背景、容器色阶各自会
 * 打开调色板 / 取色器 sheet，按 §3.2「一屏一个弹层」留在页面内联。
 *
 * 父级由组标题承担，行标题只写属性名（「圆角形态」「模糊半径」），不再用
 * `列表与卡片 · 圆角形态` 这种拼接。
 */

/** 圆角 sheet：4 个组件族 + 胶囊形态；每组两行。 */
@Composable
internal fun ShapeSheetContent(
    ui: UiAppearanceSettings,
    onChange: (UiAppearanceSettings) -> Unit,
) {
    val scrollState = rememberScrollState()
    // 两份光是同一张 sheet 里的连续操作：先调列表圆角、在 DataStore 回流前再调弹层圆角时，
    // 后一次不能拿旧 ui 覆盖前一次。草稿保留本 sheet 内的全部改动，落盘后随 ui 回流同步。
    var draft by remember(ui) { mutableStateOf(ui) }
    fun update(next: UiAppearanceSettings) {
        draft = next
        onChange(next)
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(scrollState)
            .padding(top = SheetContentTopPadding, bottom = ContentBottom),
        verticalArrangement = Arrangement.spacedBy(ListSpacing),
    ) {
        group(title = stringResource(R.string.appearance_corner_list)) {
            ShapeGroupRows(
                role = ShapeRole.List,
                setting = draft.list,
                onChange = { next -> update(draft.withRole(ShapeRole.List, next)) },
            )
        }
        group(title = stringResource(R.string.appearance_corner_menu)) {
            ShapeGroupRows(
                role = ShapeRole.Menu,
                setting = draft.menu,
                onChange = { next -> update(draft.withRole(ShapeRole.Menu, next)) },
            )
        }
        group(title = stringResource(R.string.appearance_corner_compact)) {
            ShapeGroupRows(
                role = ShapeRole.Compact,
                setting = draft.compact,
                onChange = { next -> update(draft.withRole(ShapeRole.Compact, next)) },
            )
        }
        group(title = stringResource(R.string.appearance_corner_sheet)) {
            ShapeGroupRows(
                role = ShapeRole.Sheet,
                setting = draft.sheet,
                onChange = { next -> update(draft.withRole(ShapeRole.Sheet, next)) },
            )
        }
        group(title = stringResource(R.string.appearance_corner_capsule)) {
            dropdownRow(
                title = stringResource(R.string.appearance_shape_mode),
                options = shapeModeLabels(),
                selectedIndex = draft.capsule.mode.ordinal,
                onSelect = { index ->
                    update(draft.copy(capsule = ShapeModeSetting(ShapeMode.entries[index])))
                },
            )
        }
    }
}

@Composable
private fun LunoGroupScope.ShapeGroupRows(
    role: ShapeRole,
    setting: ShapeSetting,
    onChange: (ShapeSetting) -> Unit,
) {
    val options = role.radiusOptions(setting.mode)
    val effective = if (setting.radiusDp in options) {
        setting.radiusDp
    } else {
        options.lastOrNull() ?: setting.radiusDp
    }
    dropdownRow(
        title = stringResource(R.string.appearance_shape_mode),
        options = shapeModeLabels(),
        selectedIndex = setting.mode.ordinal,
        onSelect = { index ->
            val mode = ShapeMode.entries[index]
            // 形态换了合法档位也换：越界就明确落到该形态的最大档（不是静默 clamp）。
            val nextOptions = role.radiusOptions(mode)
            val snapped = if (setting.radiusDp in nextOptions) setting.radiusDp else nextOptions.last()
            onChange(setting.copy(mode = mode, radiusDp = snapped))
        },
    )
    dropdownRow(
        title = stringResource(R.string.appearance_radius),
        options = options.map { stringResource(R.string.appearance_radius_value, it) },
        selectedIndex = options.indexOf(effective).coerceAtLeast(0),
        onSelect = { index -> onChange(setting.copy(radiusDp = options[index])) },
    )
}

/** 模糊 sheet：顶栏 / 顶栏按钮 / 悬浮元素；模糊与不透明度共用同一套滑杆行。 */
@Composable
internal fun BlurSheetContent(
    ui: UiAppearanceSettings,
    onChange: (UiAppearanceSettings) -> Unit,
) {
    val scrollState = rememberScrollState()
    // 同圆角 sheet：三组模糊共用一份草稿，避免连续调整时后一次用旧 ui 覆盖前一次。
    var draft by remember(ui) { mutableStateOf(ui) }
    fun update(next: UiAppearanceSettings) {
        draft = next
        onChange(next)
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(scrollState)
            .padding(top = SheetContentTopPadding, bottom = ContentBottom),
        verticalArrangement = Arrangement.spacedBy(ListSpacing),
    ) {
        val topBar = draft.topBarBlur
        group(title = stringResource(R.string.appearance_top_bar_blur)) {
            BlurRadiusRow(
                value = topBar.blurDp,
                onCommit = { update(draft.copy(topBarBlur = draft.topBarBlur.copy(blurDp = it))) },
            )
            BlurOpacityRow(
                blurDp = topBar.blurDp,
                alpha = topBar.alpha,
                onCommit = { update(draft.copy(topBarBlur = draft.topBarBlur.copy(alpha = it))) },
            )
        }

        val capsule = draft.topBarCapsuleBlur
        group(title = stringResource(R.string.appearance_top_bar_capsule_blur)) {
            BlurRadiusRow(
                value = capsule.blurDp,
                onCommit = {
                    update(draft.copy(topBarCapsuleBlur = draft.topBarCapsuleBlur.copy(blurDp = it)))
                },
            )
            BlurOpacityRow(
                blurDp = capsule.blurDp,
                alpha = capsule.alpha,
                onCommit = {
                    update(draft.copy(topBarCapsuleBlur = draft.topBarCapsuleBlur.copy(alpha = it)))
                },
            )
        }

        val floating = draft.floatingBlur
        group(title = stringResource(R.string.appearance_floating_blur)) {
            BlurRadiusRow(
                value = floating.blurDp,
                onCommit = { update(draft.copy(floatingBlur = draft.floatingBlur.copy(blurDp = it))) },
            )
            BlurOpacityRow(
                blurDp = floating.blurDp,
                alpha = floating.alpha,
                onCommit = { update(draft.copy(floatingBlur = draft.floatingBlur.copy(alpha = it))) },
            )
            dropdownRow(
                title = stringResource(R.string.appearance_blur_shadow),
                options = shadowLabels(),
                selectedIndex = floating.shadow.ordinal,
                onSelect = { index ->
                    update(
                        draft.copy(
                            floatingBlur = draft.floatingBlur.copy(
                                shadow = ShadowStrength.entries[index],
                            ),
                        ),
                    )
                },
            )
        }
    }
}

@Composable
private fun LunoGroupScope.BlurRadiusRow(
    value: Int,
    onCommit: (Int) -> Unit,
) {
    var draft by remember(value) { mutableFloatStateOf(value.toFloat()) }
    val blurOff = stringResource(R.string.appearance_blur_off)
    sliderRow(
        value = draft,
        onValueChange = { draft = it },
        onValueChangeFinished = { onCommit(draft.roundToInt()) },
        text = stringResource(R.string.appearance_blur_radius),
        valueDisplay = { v -> if (v <= 0f) blurOff else "${v.roundToInt()} dp" },
        valueRange = UiAppearancePresets.BlurDp.first.toFloat()..UiAppearancePresets.BlurDp.last.toFloat(),
        steps = 0,
    )
}

@Composable
private fun LunoGroupScope.BlurOpacityRow(
    blurDp: Int,
    alpha: Float,
    onCommit: (Float) -> Unit,
) {
    var draft by remember(alpha) { mutableFloatStateOf(alpha) }
    sliderRow(
        value = draft,
        onValueChange = { draft = it },
        onValueChangeFinished = { onCommit(draft) },
        enabled = blurDp > 0,
        text = stringResource(R.string.appearance_blur_alpha),
        valueDisplay = { "${(it * 100).roundToInt()}%" },
        valueRange = 0.4f..0.9f,
        steps = 0,
    )
}

/** 角色 → 写回对应分组（CompactMedium / SheetTop 跟随各自母组；工具条与菜单同源）。 */
private fun UiAppearanceSettings.withRole(
    role: ShapeRole,
    next: ShapeSetting,
): UiAppearanceSettings = when (role) {
    ShapeRole.List -> copy(list = next)
    ShapeRole.Menu, ShapeRole.Toolbar, ShapeRole.MenuInner -> copy(menu = next)
    ShapeRole.Compact, ShapeRole.CompactMedium -> copy(compact = next)
    ShapeRole.Sheet, ShapeRole.SheetTop -> copy(sheet = next)
    ShapeRole.Capsule -> this
}

/** 圆角组重置：只回默认圆角与胶囊形态，不动其他外观。 */
internal fun UiAppearanceSettings.resetShapeDefaults(): UiAppearanceSettings {
    val defaults = UiAppearanceSettings()
    return copy(
        list = defaults.list,
        menu = defaults.menu,
        compact = defaults.compact,
        sheet = defaults.sheet,
        capsule = defaults.capsule,
    )
}

/** 模糊组重置：只回三组模糊，不动其他外观。 */
internal fun UiAppearanceSettings.resetBlurDefaults(): UiAppearanceSettings {
    val defaults = UiAppearanceSettings()
    return copy(
        topBarBlur = defaults.topBarBlur,
        topBarCapsuleBlur = defaults.topBarCapsuleBlur,
        floatingBlur = defaults.floatingBlur,
    )
}

@Composable
private fun shapeModeLabels(): List<String> = listOf(
    stringResource(R.string.appearance_shape_mode_continuous),
    stringResource(R.string.appearance_shape_mode_standard),
)

@Composable
private fun shadowLabels(): List<String> = listOf(
    stringResource(R.string.appearance_shadow_none),
    stringResource(R.string.appearance_shadow_subtle),
    stringResource(R.string.appearance_shadow_strong),
)
