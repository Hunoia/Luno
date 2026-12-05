package hunoia.luno.bridge.ui

import android.view.View
import android.view.WindowManager
import hunoia.luno.core.LOG_TAG
import hunoia.luno.core.LunoLog as Log

/**
 * 悬浮窗窗口操作的安全封装（Surface 基础设施）。
 *
 * 放在 `:core:bridge`（与 `removeWindow` 同模块）：所有 Surface（面板、球、取点、识屏）
 * 共用同一套竞态处理，不允许每个 Surface 各写一份 try/catch。
 */
fun WindowManager.safeAddView(view: View?, params: WindowManager.LayoutParams): Boolean {
    val target = view ?: return false
    return runCatching { addView(target, params) }
        .onFailure { error ->
            // 带上 type：`TYPE_ACCESSIBILITY_OVERLAY` 的 token 会随无障碍服务解绑立刻作废，
            // 借它的调用方（`AlertStageWindow`）必须回落重挂，日志里能一眼分辨。
            //
            // **WARN 而不是 ERROR**：这里是挂窗失败的唯一收口，绝大多数是权限被撤 / 服务重绑 /
            // 重装后 token 作废这类**预期竞态**，不是代码缺陷。ERROR 会经 `LunoLog` 无条件进
            // `IncidentLog` 并弹「Luno 运行故障」通知——每次 `install -r` 必弹一次，正是这个原因。
            // WARN 在 release 仍落盘（日志级别下限是 WARN），排查信息不丢。
            Log.w(
                LOG_TAG,
                "overlay addView failed: type=${params.type} " +
                    "${error::class.simpleName} ${error.message}",
            )
        }
        .isSuccess
}

/**
 * updateViewLayout 在窗口已被系统移除（服务销毁竞态、权限被撤销）时会抛异常。
 *
 * **分级**：这是**触钮显隐 / 软隐藏 / 服务重绑**的常规路径，绝大多数失败都是预期竞态
 * （视图已摘、或窗口 token 随无障碍解绑作废），不是代码缺陷——这类记 DEBUG；只有视图
 * 还挂着、异常也不是 token 类问题时才是真异常，记 WARN。否则每次触钮显示 / 隐藏都会往
 * release 日志里刷一条 WARN，把真正的告警淹掉。
 */
fun WindowManager.safeUpdateViewLayout(view: View, params: WindowManager.LayoutParams) {
    runCatching { updateViewLayout(view, params) }
        .onFailure { error ->
            val message = "overlay updateViewLayout failed: ${error::class.simpleName} ${error.message}"
            if (view.isAttachedToWindow && error !is WindowManager.BadTokenException) {
                Log.w(LOG_TAG, message)
            } else {
                Log.d(LOG_TAG, "$message (detached / stale token, expected race)")
            }
        }
}

/**
 * 与 [WindowManager.updateViewLayout] 相关的 LP 字段快照，用于「位置没变就别再付这笔 IPC」。
 *
 * 逐帧改窗口 LP 会走一次 WindowManager 跨进程调用（拖动跟手、悬浮窗移位都是每帧一次）；
 * 调用方在改动前后各取一次快照，字段全等就跳过。Surface 之间统一用这一份，不各自私藏。
 */
fun WindowManager.LayoutParams.changeSnapshot(): IntArray = intArrayOf(flags, width, height, x, y)
