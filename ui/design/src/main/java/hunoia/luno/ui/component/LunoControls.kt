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
import androidx.compose.ui.unit.dp

/**
 * 行内开关的唯一实现（ui-guidelines §4.1）。
 *
 * 整行开关走 `LunoSwitchRow`；自定义布局里要单独放一个开关时用它，不要直接引 M3 `Switch`。
 * 行内开关不占 48dp 最小触控尺寸——命中区由所在行提供。
 */
@Composable
fun LunoSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 0.dp) {
        Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled, modifier = modifier)
    }
}

/** 列表行里的选择态复选框；点击由所在行处理时 `onCheckedChange` 传 null。 */
@Composable
fun LunoCheckbox(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Checkbox(checked = checked, onCheckedChange = onCheckedChange, modifier = modifier)
}

/** 页面内的分隔线（`outlineVariant`）；菜单里的分隔线走 `LunoMenuDivider`。 */
@Composable
fun LunoDivider(modifier: Modifier = Modifier) {
    HorizontalDivider(modifier = modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.outlineVariant)
}
