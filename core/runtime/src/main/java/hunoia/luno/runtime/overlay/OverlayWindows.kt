package hunoia.luno.runtime.overlay

import android.view.View
import android.view.WindowManager
import hunoia.luno.core.LOG_TAG
import hunoia.luno.core.LunoLog as Log

/**
 * 悬浮窗窗口操作的安全封装（Surface 基础设施）。
 *
 * 放在 `:core:runtime`：所有 Surface（面板、球、取点、识屏）共用同一套竞态处理，
 * 不允许每个 Surface 各写一份 try/catch。
 */
fun WindowManager.safeAddView(view: View?, params: WindowManager.LayoutParams): Boolean {
    val target = view ?: return false
    return runCatching { addView(target, params) }
        .onFailure { error ->
            // 带上 type：`TYPE_ACCESSIBILITY_OVERLAY` 的 token 会随无障碍服务解绑立刻作废，
            // 借它的调用方（`AlertStageWindow`）必须回落重挂，日志里能一眼分辨。
            Log.e(
                LOG_TAG,
                "overlay addView failed: type=${params.type} " +
                    "${error::class.simpleName} ${error.message}",
            )
        }
        .isSuccess
}

/** updateViewLayout 在窗口已被系统移除（服务销毁竞态、权限被撤销）时会抛异常；这是预期竞态，记日志而非静默吞掉。 */
fun WindowManager.safeUpdateViewLayout(view: View, params: WindowManager.LayoutParams) {
    runCatching { updateViewLayout(view, params) }
        .onFailure { error ->
            Log.w(LOG_TAG, "overlay updateViewLayout failed: ${error::class.simpleName} ${error.message}")
        }
}

/**
 * 与 [WindowManager.updateViewLayout] 相关的 LP 字段快照，用于「位置没变就别再付这笔 IPC」。
 *
 * 逐帧改窗口 LP 会走一次 WindowManager 跨进程调用（拖动跟手、悬浮窗移位都是每帧一次）；
 * 调用方在改动前后各取一次快照，字段全等就跳过。Surface 之间统一用这一份，不各自私藏。
 */
fun WindowManager.LayoutParams.changeSnapshot(): IntArray = intArrayOf(flags, width, height, x, y)
