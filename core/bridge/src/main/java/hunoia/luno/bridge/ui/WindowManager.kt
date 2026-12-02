package hunoia.luno.bridge.ui

import android.view.View
import android.view.WindowManager
import androidx.compose.ui.unit.IntSize
import androidx.core.content.ContextCompat
import hunoia.luno.bridge.ui.DensityProvider
import hunoia.luno.core.LOG_TAG
import hunoia.luno.core.LunoLog as Log

val rootSize: IntSize
    get() = IntSize(DensityProvider.screenWidthPx, DensityProvider.screenHeightPx)

fun android.content.Context.removeWindow(view: View) {
    val wm = ContextCompat.getSystemService(this, WindowManager::class.java) ?: return
    // 窗口可能已被系统移除（服务销毁竞态、触钮增删 / 显隐）：视图已不在窗口上属常规路径，
    // 记 DEBUG；还挂着却摘不掉才是真异常，记 WARN。
    runCatching { wm.removeViewImmediate(view) }
        .onFailure { error ->
            val message = "removeWindow failed: ${error::class.simpleName} ${error.message}"
            if (view.isAttachedToWindow) {
                Log.w(LOG_TAG, message)
            } else {
                Log.d(LOG_TAG, "$message (already detached, expected race)")
            }
        }
}

fun android.content.Context.removeWindows(views: Collection<View>) {
    views.forEach { view ->
        removeWindow(view)
    }
}
