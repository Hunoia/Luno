package hunoia.luno.bridge.ui

import android.view.View
import android.view.WindowManager
import androidx.compose.ui.unit.IntSize
import androidx.core.content.ContextCompat
import hunoia.luno.core.LOG_TAG
import hunoia.luno.core.LunoLog as Log

val rootSize: IntSize
    get() = IntSize(DensityProvider.screenWidthPx, DensityProvider.screenHeightPx)

fun android.content.Context.removeWindow(view: View) {
    val wm = ContextCompat.getSystemService(this, WindowManager::class.java) ?: return
    // 窗口可能已被系统移除（服务销毁竞态、触钮增删 / 显隐）：视图已不在窗口上属常规路径，
    // 记 DEBUG；还挂着却摘不掉才是真异常，记 WARN。
    // 加固：removeViewImmediate 在部分 ROM（MIUI）上对全屏可获焦窗口可能不立即生效，
    // 移除后仍 attached 则用普通 removeView 重试一次，避免残留挡触摸。
    runCatching { wm.removeViewImmediate(view) }
        .onFailure { error ->
            val message = "removeWindow failed: ${error::class.simpleName} ${error.message}"
            if (view.isAttachedToWindow) {
                Log.w(LOG_TAG, message)
            } else {
                Log.d(LOG_TAG, "$message (already detached, expected race)")
            }
        }
    if (view.isAttachedToWindow) {
        runCatching { wm.removeView(view) }
            .onFailure { error ->
                Log.w(LOG_TAG, "removeWindow retry failed: ${error::class.simpleName} ${error.message}")
            }
    }
}

fun android.content.Context.removeWindows(views: Collection<View>) {
    views.forEach { view ->
        removeWindow(view)
    }
}
