package hunoia.luno.ui.component.menu

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * 菜单内的分组分割线（ui-guidelines §4.4.1）。
 *
 * 菜单条目默认连成一片；当一组条目语义上要分开（如「设置 / 显示开关」与「导入导出 /
 * 破坏性操作」）时，在两组之间插一条本分割线。只画线、不参与命中登记：落在线上的按下
 * 不会提交任何条目，也不会关闭菜单。
 *
 * 颜色用 `outlineVariant`（描边档），左右内距 4dp（比菜单项内衬更短，避免分割线两端留白过长），
 * 不拉通整张卡片，避免分割线顶到圆角。
 */
@Composable
fun LunoMenuDivider(modifier: Modifier = Modifier) {
    HorizontalDivider(
        modifier = modifier.padding(horizontal = 4.dp),
        color = MaterialTheme.colorScheme.outlineVariant,
    )
}
