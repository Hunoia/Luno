package hunoia.luno.ui.settings.action

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hunoia.luno.R
import hunoia.luno.bridge.system.LauncherIconSwitcher
import hunoia.luno.bridge.ui.showToast
import hunoia.luno.config.model.LauncherIconSettings
import hunoia.luno.config.model.LauncherIconVariant
import hunoia.luno.config.model.LauncherLabel
import hunoia.luno.domain.tune.TuneConfig
import hunoia.luno.ui.component.page.LunoPage
import hunoia.luno.ui.component.pressClickable
import hunoia.luno.ui.component.sheet.ConfirmDialog
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.shortcut.LauncherShortcuts
import hunoia.luno.ui.theme.CanvasStrokeWidth
import hunoia.luno.ui.theme.CapsuleShape
import hunoia.luno.ui.theme.CardInnerSpacing
import hunoia.luno.ui.theme.ExtraLargeShape
import hunoia.luno.ui.theme.LargeShape
import hunoia.luno.ui.theme.ListSpacing
import hunoia.luno.ui.theme.MinInteractiveSize
import hunoia.luno.ui.theme.PageGutter
import hunoia.luno.ui.theme.RowIconSize
import hunoia.luno.ui.theme.cardSurfaceColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Luno 自己的桌面图标：变体 × 名称 + 隐藏 + 长按快捷方式。
 *
 * Android 不允许运行时改 APK 的 `android:icon`，所以这里只切换预置的 `activity-alias`
 * （见 [LauncherIconSwitcher]）；预览用轻量绘制，不依赖运行时资源解析。
 */
@Composable
fun LauncherIconSettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val advanced by TuneConfig.advanced
        .collectAsStateWithLifecycle(initialValue = TuneConfig.latestAdvanced())
    val settings = advanced.ui.launcherIcon
    var darkPreview by remember { mutableStateOf(false) }
    var showHideConfirm by remember { mutableStateOf(false) }

    fun apply(next: LauncherIconSettings) {
        scope.launch(Dispatchers.IO) { LauncherIconSwitcher.apply(context, next) }
        scope.launch(Dispatchers.IO) { LauncherShortcuts.publish(context, next.showShortcuts) }
        scope.launch {
            TuneConfig.updateAdvanced { it.copy(ui = it.ui.copy(launcherIcon = next)) }
        }
    }

    LunoPage(
        title = stringResource(R.string.launcher_icon_title),
        onBack = onBack,
    ) {
        column {
            block {
                VariantGrid(
                    selected = settings.icon,
                    onSelect = { variant -> apply(settings.copy(icon = variant)) },
                )
            }
            section(title = stringResource(R.string.launcher_icon_name)) {
                LauncherLabel.entries.forEach { label ->
                    row(
                        title = stringResource(labelTitle(label)),
                        stateDescription =
                        if (settings.label == label) {
                            stringResource(R.string.common_selected)
                        } else {
                            null
                        },
                        trailing = {
                            if (settings.label == label) {
                                Icon(
                                    LunoIcons.Check.vector,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(RowIconSize),
                                )
                            }
                        },
                        onClick = { apply(settings.copy(label = label)) },
                    )
                }
            }
            block {
                PreviewSection(
                    icon = settings.icon,
                    dark = darkPreview,
                    onDarkChange = { darkPreview = it },
                )
            }
            section(title = stringResource(R.string.launcher_icon_behavior)) {
                switchRow(
                    title = stringResource(R.string.launcher_icon_shortcuts),
                    subtitle = stringResource(R.string.launcher_icon_shortcuts_hint),
                    checked = settings.showShortcuts,
                    onCheckedChange = { enabled ->
                        apply(settings.copy(showShortcuts = enabled))
                    },
                )
                switchRow(
                    title = stringResource(R.string.launcher_icon_hide),
                    subtitle = stringResource(R.string.launcher_icon_hide_hint),
                    checked = settings.hidden,
                    onCheckedChange = { hidden ->
                        if (!hidden) {
                            apply(settings.copy(hidden = false))
                        } else {
                            val hasEntry =
                                TuneConfig.latestAction().floatBall.enabled ||
                                    TuneConfig.latestInitial().gestureEnabled
                            if (hasEntry) {
                                showHideConfirm = true
                            } else {
                                showToast(R.string.launcher_icon_hide_no_entry)
                            }
                        }
                    },
                )
            }
            block {
                Text(
                    text = stringResource(R.string.launcher_icon_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = PageGutter),
                )
            }
        }
    }

    if (showHideConfirm) {
        ConfirmDialog(
            title = stringResource(R.string.launcher_icon_hide_confirm_title),
            text = stringResource(R.string.launcher_icon_hide_confirm_text),
            destructive = true,
            onDismissRequest = { showHideConfirm = false },
            onConfirm = {
                showHideConfirm = false
                apply(settings.copy(hidden = true))
            },
        )
    }
}

@Composable
private fun VariantGrid(
    selected: LauncherIconVariant,
    onSelect: (LauncherIconVariant) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(ListSpacing)) {
        LauncherIconVariant.entries.chunked(2).forEach { rowVariants ->
            Row(horizontalArrangement = Arrangement.spacedBy(ListSpacing)) {
                rowVariants.forEach { variant ->
                    VariantCard(
                        variant = variant,
                        selected = selected == variant,
                        onClick = { onSelect(variant) },
                        modifier = Modifier.weight(1f),
                    )
                }
                if (rowVariants.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun VariantCard(
    variant: LauncherIconVariant,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val borderModifier =
        if (selected) {
            Modifier.border(CanvasStrokeWidth, MaterialTheme.colorScheme.primary, LargeShape)
        } else {
            Modifier
        }
    Column(
        modifier = modifier
            .clip(LargeShape)
            .background(cardSurfaceColor())
            .then(borderModifier)
            .semantics { this.selected = selected }
            .pressClickable(role = Role.RadioButton, onClick = onClick)
            .padding(CardInnerSpacing),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(CardInnerSpacing),
    ) {
        LauncherIconPreview(
            icon = variant,
            dark = false,
            shape = LargeShape,
            size = MinInteractiveSize,
        )
        Text(
            text = stringResource(variantTitle(variant)),
            style = MaterialTheme.typography.titleSmall,
        )
        Text(
            text = stringResource(variantHint(variant)),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
        )
    }
}

@Composable
private fun PreviewSection(
    icon: LauncherIconVariant,
    dark: Boolean,
    onDarkChange: (Boolean) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(ListSpacing)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(R.string.launcher_icon_preview),
                style = MaterialTheme.typography.titleMedium,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(
                        if (dark) R.string.launcher_icon_preview_dark else R.string.launcher_icon_preview_light,
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Switch(checked = dark, onCheckedChange = onDarkChange)
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            PreviewCell(icon, dark, CapsuleShape)
            PreviewCell(icon, dark, LargeShape)
            PreviewCell(icon, dark, ExtraLargeShape)
        }
    }
}

@Composable
private fun PreviewCell(
    icon: LauncherIconVariant,
    dark: Boolean,
    shape: androidx.compose.ui.graphics.Shape,
) {
    LauncherIconPreview(
        icon = icon,
        dark = dark,
        shape = shape,
        size = MinInteractiveSize,
    )
}

@Composable
private fun LauncherIconPreview(
    icon: LauncherIconVariant,
    dark: Boolean,
    shape: androidx.compose.ui.graphics.Shape,
    size: Dp,
) {
    val scheme = MaterialTheme.colorScheme
    val background: Brush? =
        when (icon) {
            LauncherIconVariant.Dynamic ->
                Brush.linearGradient(listOf(scheme.primary, scheme.secondary))
            LauncherIconVariant.System ->
                SolidColor(if (dark) Color.Black else Color.White)
            LauncherIconVariant.Mono, LauncherIconVariant.Thin -> null
        }
    val tint =
        when (icon) {
            LauncherIconVariant.Dynamic -> Color.White
            LauncherIconVariant.System, LauncherIconVariant.Mono, LauncherIconVariant.Thin ->
                if (dark) Color.White else Color.Black
        }
    val vector = if (icon == LauncherIconVariant.Thin) LunoIcons.MarkThin else LunoIcons.Mark
    Box(
        modifier = Modifier
            .size(size)
            .clip(shape)
            .then(if (background != null) Modifier.background(background) else Modifier)
            .border(CanvasStrokeWidth, scheme.outlineVariant, shape),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = rememberVectorPainter(vector),
            contentDescription = null,
            colorFilter = ColorFilter.tint(tint),
            modifier = Modifier.fillMaxSize(0.62f),
        )
    }
}

private fun variantTitle(variant: LauncherIconVariant): Int = when (variant) {
    LauncherIconVariant.Dynamic -> R.string.launcher_icon_variant_dynamic
    LauncherIconVariant.System -> R.string.launcher_icon_variant_system
    LauncherIconVariant.Mono -> R.string.launcher_icon_variant_mono
    LauncherIconVariant.Thin -> R.string.launcher_icon_variant_thin
}

private fun variantHint(variant: LauncherIconVariant): Int = when (variant) {
    LauncherIconVariant.Dynamic -> R.string.launcher_icon_variant_dynamic_hint
    LauncherIconVariant.System -> R.string.launcher_icon_variant_system_hint
    LauncherIconVariant.Mono -> R.string.launcher_icon_variant_mono_hint
    LauncherIconVariant.Thin -> R.string.launcher_icon_variant_thin_hint
}

private fun labelTitle(label: LauncherLabel): Int = when (label) {
    LauncherLabel.Luno -> R.string.launcher_icon_name_luno
    LauncherLabel.Tools -> R.string.launcher_icon_name_tools
    LauncherLabel.Settings -> R.string.launcher_icon_name_settings
}
