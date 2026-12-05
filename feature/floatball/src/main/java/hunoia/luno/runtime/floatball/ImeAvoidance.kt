package hunoia.luno.runtime.floatball

import android.view.WindowManager
import hunoia.luno.runtime.surface.SurfaceVisibilityState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * 键盘让位：运行态事件驱动 + 低频固定兜底（非退避）。
 *
 * 键盘状态只从运行态快照读（`GestureRuntimeState.isKeyboardInputActive`，`:core:runtime`
 * 的 `EnvironmentTracker` 以 a11y TYPE_INPUT_METHOD 窗口驱动）——与显隐设置的 KEYBOARD_INPUT
 * 维度同一份判定，不在悬浮球里另写一套。翻转即采一次 IME 高度，键盘弹出球立即上抬。
 *
 * 轮询只兜「a11y 事件与 insets 事件都漏派发」的极端 ROM，**固定低频、不指数退避**：
 * 退避会把「键盘弹出避让」延迟到 30s，功能等于没有。10s 一次、仅球可见，空闲 CPU 可忽略
 * （simpleperf 实测：500ms 高频轮询占主线程样本 ~36%、空闲 ~4% CPU，元凶就是它）。
 */
internal class ImeAvoidance(
    private val scope: CoroutineScope,
    private val windowManager: () -> WindowManager?,
    private val visibility: SurfaceVisibilityState,
    /** 有浮层需要让位：主球可见，或任一胶囊在屏上。 */
    private val watchNeeded: () -> Boolean,
    /** 软隐藏 / 界面隐藏时不采样。 */
    private val suspended: () -> Boolean,
    /** 把新的键盘底部高度下发给球与各胶囊。 */
    private val applyIme: (Int) -> Unit,
    private val pollFallbackMs: Long,
    private val confirmHints: Int,
) {
    private var pollJob: Job? = null
    private var hintJob: Job? = null
    private var confirmed = false
    private var hintCount = 0

    private fun observing(): Boolean = !suspended() && watchNeeded()

    private fun observe() {
        pollJob?.cancel()
        pollJob =
            scope.launch {
                while (isActive) {
                    delay(pollFallbackMs)
                    if (!observing() || visibility.isHidden) continue
                    // 兜底只复测，不参与「事件路径可靠」的确认 —— 确认后要停的就是本轮询，
                    // 若自己给自己确认，事件不可靠的 ROM 会把唯一兜底也停掉，球再抬不起。
                    sample()
                }
            }
    }

    /** insets 事件路径：合并成一次复测（32ms 内只跑一次）。 */
    fun onInsetsHinted() {
        if (hintJob?.isActive == true) return
        hintJob =
            scope.launch {
                delay(32)
                if (!observing() || visibility.isHidden) return@launch
                if (sample() > 0) confirm()
            }
    }

    /** 事件驱动路径与兜底轮询共用的让位采样，主线程。返回键盘底部高度（0 = 无需让位）。 */
    fun sample(): Int {
        if (!observing() || visibility.isHidden) return 0
        val imeBottom =
            runCatching {
                windowManager()?.currentWindowMetrics
                    ?.windowInsets
                    ?.getInsets(android.view.WindowInsets.Type.ime())
                    ?.bottom
            }.getOrNull() ?: 0
        // 主球与每个胶囊各自让位：胶囊有自己的低位，不跟着球的位置抬。
        applyIme(imeBottom)
        return imeBottom
    }

    /** 采样并记账：连续若干次事件确认「事件路径可靠」后停掉兜底轮询——事件已够，轮询纯省电。 */
    fun sampleAndConfirm() {
        if (sample() > 0) confirm()
    }

    fun ensure() {
        if (confirmed) return
        if (pollJob?.isActive == true) return
        if (!watchNeeded()) return
        observe()
    }

    fun resetConfirmation() {
        confirmed = false
        hintCount = 0
    }

    fun cancel() {
        pollJob?.cancel()
        pollJob = null
        hintJob?.cancel()
        hintJob = null
    }

    private fun confirm() {
        hintCount++
        if (!confirmed && hintCount >= confirmHints) {
            confirmed = true
            pollJob?.cancel()
            pollJob = null
        }
    }
}
