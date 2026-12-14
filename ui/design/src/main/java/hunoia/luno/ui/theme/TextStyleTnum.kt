package hunoia.luno.ui.theme

import androidx.compose.ui.text.TextStyle

/** 等宽数字（表格对齐用）：加性字体特性，不改字号 / 字重。 */
fun TextStyle.tnum(): TextStyle = copy(fontFeatureSettings = "tnum")
