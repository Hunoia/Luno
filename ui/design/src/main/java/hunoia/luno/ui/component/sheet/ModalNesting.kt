package hunoia.luno.ui.component.sheet

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * 当前组合所在的模态弹层深度（ui-guidelines §3.2-5 / §4.4）。
 *
 * 只有 `AnchoredDialog` / `AnchoredDialogContent` / `LunoSheet` 三个唯一入口写入；
 * 默认 0 = 页面层。任何弹层入口在深度 > 0 时再次进入都直接失败：
 * 禁止弹窗 / 底部弹层内再打开第二个弹层。
 */
internal val LocalLunoModalDepth = staticCompositionLocalOf { 0 }

/**
 * 弹层入口的唯一守卫：返回进入本层后的子内容深度。
 *
 * 独立成纯函数便于单测覆盖「禁止嵌套」判据；生产组合里由三个入口直接调用。
 */
internal fun enterModalLayer(parentDepth: Int): Int {
    check(parentDepth == 0) {
        "禁止在弹窗 / 底部弹层内再打开弹层（ui-guidelines §3.2-5 / §4.4）"
    }
    return parentDepth + 1
}

/** 以「当前是模态弹层」的深度提供子树组合。 */
@Composable
internal fun ProvideModalLayer(content: @Composable () -> Unit) {
    val depth = enterModalLayer(LocalLunoModalDepth.current)
    CompositionLocalProvider(LocalLunoModalDepth provides depth, content = content)
}
