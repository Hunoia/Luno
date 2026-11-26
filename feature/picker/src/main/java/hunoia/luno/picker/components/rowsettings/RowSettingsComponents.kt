package hunoia.luno.picker.components.rowsettings

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import hunoia.luno.ui.component.input.LunoTextSlider
import hunoia.luno.ui.component.row.LunoSelectableRow
import hunoia.luno.ui.component.row.group
import hunoia.luno.ui.component.row.selectedSegmentedShape
import hunoia.luno.ui.theme.PageGutter

/**
 * 行设置的统一排版：一个参数 = 一个控件，参数名只出现一次。
 *
 * - 4 个以上互斥选项：[SettingChoiceList]（分组标题 + 单选列表）。
 * - 多选列表：[SettingMultiChoiceList]（同上，选中态表达多选）。
 * - 数值 / 时长：[SettingSlider]（复用 [LunoTextSlider]）。
 *
 * 弹层内容由这些组件自己带 [PageGutter] 左右留白：分组标题由 [LunoGroup] 提供，
 * 卡片与滑块自己加，避免外层再套一层 padding 造成双重缩进。
 */

@Composable
internal fun SettingChoiceList(
    title: String,
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
) {
    val flags = List(options.size) { it == selectedIndex }
    group(title = title) {
        options.forEachIndexed { index, label ->
            // DSL selectableRow 只注入位置形状；单选仍要「选中段切角」（相邻同状态
            // 连成一段），走 item 逃生口保留 selectedSegmentedShape 的选中态合并。
            item { _ ->
                LunoSelectableRow(
                    modifier = Modifier.fillMaxWidth(),
                    title = label,
                    selected = index == selectedIndex,
                    onSelectedChange = { checked -> if (checked) onSelect(index) },
                    singleSelect = true,
                    shape = selectedSegmentedShape(index, options.size, flags),
                )
            }
        }
    }
}

@Composable
internal fun SettingMultiChoiceList(
    title: String,
    options: List<Pair<String, String>>,
    selectedIds: Set<String>,
    onToggle: (id: String, checked: Boolean) -> Unit,
) {
    val flags = options.map { it.first in selectedIds }
    group(title = title) {
        options.forEachIndexed { index, (id, label) ->
            // 同 SettingChoiceList：多选也走选中段切角，item 逃生口保留手算形状。
            item { _ ->
                LunoSelectableRow(
                    modifier = Modifier.fillMaxWidth(),
                    title = label,
                    selected = id in selectedIds,
                    onSelectedChange = { checked -> onToggle(id, checked) },
                    shape = selectedSegmentedShape(index, options.size, flags),
                )
            }
        }
    }
}

@Composable
internal fun SettingSlider(
    value: Float,
    title: String,
    valueRange: ClosedFloatingPointRange<Float>,
    valueDisplay: @Composable (Float) -> String,
    onValueChange: (Float) -> Unit,
) {
    LunoTextSlider(
        value = value,
        onValueChange = onValueChange,
        text = title,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = PageGutter),
        valueDisplay = valueDisplay,
        valueRange = valueRange,
    )
}
