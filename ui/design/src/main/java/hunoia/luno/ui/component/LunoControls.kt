package hunoia.luno.ui.component

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp

/**
 * 行内开关的唯一实现（ui-guidelines §4.1）。
 *
 * 整行开关走 `LunoSwitchRow`；自定义布局里要单独放一个开关时用它，不要直接引 M3 `Switch`。
 * `onCheckedChange` 为空时开关仅作视觉展示、语义由所在行承担（清空自身语义，避免双焦点）；
 * 独立可交互的开关保留 M3 默认最小触控尺寸。
 */
@Composable
fun LunoSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val interactive = onCheckedChange != null
    val switch: @Composable () -> Unit = {
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            modifier = if (interactive) modifier else modifier.clearAndSetSemantics { },
        )
    }
    if (interactive) {
        switch()
    } else {
        // 点击由所在行处理：缩到视觉尺寸，不占额外 48dp 布局，也不单独成为焦点。
        CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 0.dp) { switch() }
    }
}

/** 列表行里的选择态复选框；点击由所在行处理时 `onCheckedChange` 传 null（清空自身语义，避免双焦点）。 */
@Composable
fun LunoCheckbox(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Checkbox(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = if (onCheckedChange == null) modifier.clearAndSetSemantics { } else modifier,
    )
}

/** 页面内的分隔线（`outlineVariant`）；菜单里的分隔线走 `LunoMenuDivider`。 */
@Composable
fun LunoDivider(modifier: Modifier = Modifier) {
    HorizontalDivider(modifier = modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.outlineVariant)
}
