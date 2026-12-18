package hunoia.luno.ui.theme

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import hunoia.luno.config.model.alert.BuiltinAlertPalettes
import hunoia.luno.home.HomeStatusGallery
import hunoia.luno.records.todo.TodoSwipeGallery
import hunoia.luno.ui.component.PressTextButton
import hunoia.luno.ui.component.feedback.EmptyState
import hunoia.luno.ui.component.feedback.LoadingState
import hunoia.luno.ui.component.feedback.LunoLoadingIndicator
import hunoia.luno.ui.component.menu.LunoDropdownMenu
import hunoia.luno.ui.component.menu.LunoDropdownMenuItem
import hunoia.luno.ui.component.menu.LunoMenuIconButton
import hunoia.luno.ui.component.menu.rememberLunoMenuState
import hunoia.luno.ui.component.page.LunoPage
import hunoia.luno.ui.component.page.LunoPageList
import hunoia.luno.ui.component.row.group
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.LoadingIndicatorSize

/**
 * 组件画廊（**仅 debug 变体**）：新页面前先在这里对照一套行 / 组 / 按钮 / 状态 / 色板。
 *
 * ```
 * adb shell am start -n hunoia.luno.debug/hunoia.luno.ui.theme.DesignGalleryActivity
 * ```
 */
class DesignGalleryActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            SideGestureTheme {
                DesignGalleryScreen()
            }
        }
    }
}

@Composable
private fun DesignGalleryScreen() {
    var checked by remember { mutableStateOf(true) }
    var selected by remember { mutableIntStateOf(1) }
    var slider by remember { mutableFloatStateOf(0.4f) }
    var text by remember { mutableStateOf("Luno") }
    var showMore by remember { mutableStateOf(false) }
    LunoPage(title = "组件画廊") {
        LunoPageList {
            block { HomeStatusGallery() }
            block { TodoSwipeGallery() }
            section(title = "行") {
                row(
                    title = "设置行",
                    subtitle = "一行说明",
                    icon = LunoIcons.Settings,
                    onClick = {},
                )
                switchRow(
                    title = "开关行",
                    subtitle = "整行即开关",
                    checked = checked,
                    onCheckedChange = { checked = it },
                )
                dropdownRow(
                    title = "下拉行",
                    options = listOf("连续曲率", "标准圆弧", "跟随全局"),
                    selectedIndex = selected,
                    onSelect = { selected = it },
                )
                sliderRow(
                    text = "滑杆行",
                    value = slider,
                    onValueChange = { slider = it },
                    valueDisplay = { "${(it * 100).toInt()}%" },
                    valueRange = 0f..1f,
                )
                inputRow(
                    label = "输入行",
                    value = text,
                    onValueChange = { text = it },
                    placeholder = "输入内容",
                )
            }
            section(title = "菜单") {
                dropdownRow(
                    title = "短菜单",
                    options = listOf("开", "关"),
                    selectedIndex = selected,
                    onSelect = { selected = it },
                )
                dropdownRow(
                    title = "长菜单（滚动）",
                    options = List(12) { "选项 ${it + 1}" },
                    selectedIndex = 0,
                    onSelect = {},
                )
                dropdownRow(
                    title = "禁用",
                    subtitle = "条件未满足时不展开",
                    options = listOf("不可选"),
                    selectedIndex = 0,
                    onSelect = {},
                    enabled = false,
                )
            }
            block {
                MenuTriggerRow()
            }
            section(title = "状态") {
                item {
                    EmptyState(message = "这里是一条空态说明", action = {
                        PressTextButton(onClick = {}) { Text("新建") }
                    })
                }
                item {
                    LoadingState(message = "正在加载")
                }
            }
            // 加载组件（M3E 形状变形）：常驻演示，进页面就能看清形状序列；
            // 正式页面加载太快往往只播前一两帧，看起来像普通圆圈。
            section(title = "加载（M3E 形状变形）") {
                item {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        LunoLoadingIndicator(modifier = Modifier.size(LoadingIndicatorSize))
                        Text(
                            text = "默认 60dp · primary",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }
                item {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(32.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            LunoLoadingIndicator(modifier = Modifier.size(32.dp))
                            Text(
                                text = "小 32dp",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 8.dp),
                            )
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            LunoLoadingIndicator(
                                modifier = Modifier.size(LoadingIndicatorSize),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = "中性色",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 8.dp),
                            )
                        }
                    }
                }
            }
            block {
                Text(
                    text = "主题色板",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(
                        start = PageGutter,
                        top = CardInnerSpacing,
                        bottom = CardInnerSpacing,
                    ),
                )
            }
            block {
                PaletteRow()
            }
            // 回归用例：分区体里的状态读取必须让页面重建（开关立刻变、展开立刻长）。
            // 曾把行收集抽成有返回值的中间 Composable，读取被锁进子作用域 →
            // 开关点了不响应、展开只动箭头不动内容。
            section(title = "状态回写（回归）") {
                switchRow(
                    title = "开关行",
                    subtitle = "点了必须立刻变",
                    checked = checked,
                    onCheckedChange = { checked = it },
                )
                row(
                    title = "展开更多",
                    subtitle = "箭头与内容必须同时变",
                    onClick = { showMore = !showMore },
                    trailing = {
                        Icon(
                            imageVector = if (showMore) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = null,
                        )
                    },
                )
                if (showMore) {
                    row(title = "展开后的第一行", onClick = {})
                    switchRow(
                        title = "展开后的开关",
                        checked = checked,
                        onCheckedChange = { checked = it },
                    )
                }
            }
            // 回归用例：block / item 里的 group 必须**当场渲染**（曾解析到页面作用域，整块静默消失），
            // 且组体里的开关必须能重组（行收集不能抽成返回值子作用域）。
            block {
                group(title = "嵌套位置（block）") {
                    row(title = "block 里的组", subtitle = "当场渲染", onClick = {})
                    switchRow(
                        title = "开关行",
                        checked = checked,
                        onCheckedChange = { checked = it },
                    )
                }
            }
            lazy {
                item(key = "gallery_nested_item") {
                    group(title = "嵌套位置（item）") {
                        row(title = "item 里的组", subtitle = "当场渲染", onClick = {})
                        switchRow(
                            title = "开关行",
                            checked = checked,
                            onCheckedChange = { checked = it },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MenuTriggerRow() {
    val menu = rememberLunoMenuState()
    var multi by remember { mutableStateOf(true) }
    Row(
        modifier = Modifier.padding(horizontal = PageGutter),
        horizontalArrangement = Arrangement.spacedBy(CardInnerSpacing),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LunoMenuIconButton(
            state = menu,
            icon = LunoIcons.MoreVert,
            contentDescription = "菜单",
        )
        LunoDropdownMenu(state = menu) {
            LunoDropdownMenuItem(text = "普通项", onClick = {})
            LunoDropdownMenuItem(
                text = "连续切换",
                selected = multi,
                keepsOpen = true,
                onClick = { multi = !multi },
            )
            LunoDropdownMenuItem(text = "禁用项", enabled = false, onClick = {})
            LunoDropdownMenuItem(text = "删除", isError = true, onClick = {})
        }
        Text(
            text = "图标按钮按下即开 + 滑选",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun PaletteRow() {
    Row(
        modifier = Modifier.padding(horizontal = PageGutter),
        horizontalArrangement = Arrangement.spacedBy(CardInnerSpacing),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BuiltinAlertPalettes.all.take(6).forEach { palette ->
            val colors = palette.colors.ifEmpty { listOf(MaterialTheme.colorScheme.primary.value.toInt()) }
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .background(Color(colors.first()), CircleShape),
            )
        }
    }
}
