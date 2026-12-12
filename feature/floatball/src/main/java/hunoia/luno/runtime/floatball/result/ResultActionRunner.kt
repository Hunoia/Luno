package hunoia.luno.runtime.floatball.result

import hunoia.luno.config.model.recognition.RecognitionSettings
import hunoia.luno.core.LOG_TAG
import hunoia.luno.core.LunoLog
import hunoia.luno.core.domain.DispatchOrigin
import hunoia.luno.core.domain.StoredAction
import hunoia.luno.runtime.floatball.ResultAction
import hunoia.luno.runtime.floatball.inbox.CapsuleSlot
import hunoia.luno.runtime.floatball.inbox.ResultItem
import hunoia.luno.runtime.recognition.RecognitionExecutor
import hunoia.luno.runtime.recognition.RecognizedItem
import hunoia.luno.runtime.surface.GestureCommand
import hunoia.luno.runtime.surface.SurfaceDispatch
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * 结果胶囊的动作编排：识别结果的主动作 / 场景胶囊的点击动作 / 弹窗入队。
 *
 * 从 [hunoia.luno.runtime.floatball.FloatBallService] 抽出，一是让服务只留接线，
 * 二是给「场景胶囊」一个不经过识别器的入口。这里不判规则、不判链接：
 * 识别结果仍交 [RecognitionExecutor]，场景点击动作仍经 [SurfaceDispatch]（统一执行口）。
 */
internal class ResultActionRunner(
    private val resultSlot: CapsuleSlot,
    private val scope: CoroutineScope,
    private val recognition: () -> RecognitionSettings,
    private val recognitionExecutor: () -> RecognitionExecutor,
) {

    fun onAction(itemId: String, action: ResultAction) {
        val item = resultSlot.state.items.firstOrNull { it.id == itemId } as? ResultItem
            ?: return
        when (action) {
            ResultAction.CLOSE -> Unit

            ResultAction.IGNORE -> resultSlot.removeRow(itemId)

            ResultAction.COPY -> runResult(item) { it.asCopyOutcome() }

            ResultAction.SHARE -> runResult(item) { it.asShareOutcome() }

            // OPEN / RECORD / INSERT：直接跑规则声明的输出（动作 / 记账 / 输入文本也走这里）。
            ResultAction.OPEN, ResultAction.RECORD, ResultAction.INSERT -> runResult(item) { it }
        }
    }

    /**
     * 场景胶囊点击：动作已由场景配置，这里只负责提交统一执行口并收行。
     *
     * 手势容器的执行口带无障碍执行器，`accessibility.*` 动作只有它跑得动；服务未运行时
     * 回落到进程级 Surface 执行口（启动 / 打开链接等仍可用）。
     */
    fun runCapsuleAction(itemId: String, action: StoredAction) {
        val key = "capsule.action:$itemId"
        val gestureDispatch = GestureCommand.dispatchCapsuleAction
        if (gestureDispatch != null) {
            gestureDispatch(action, key) { ok ->
                if (ok) resultSlot.removeRow(itemId)
            }
        } else {
            SurfaceDispatch.dispatch(
                action = action,
                origin = DispatchOrigin.CAPSULE,
                idempotencyKey = key,
            ) { ok ->
                if (ok) resultSlot.removeRow(itemId)
            }
        }
    }

    /** 场景胶囊入队：文案已由 Surface 侧替换；返回是否受理。 */
    fun showCapsule(text: String, clickAction: StoredAction?): Boolean {
        if (text.isBlank()) return false
        val item = ResultFactory.popupItem(
            text = text,
            clickAction = clickAction,
            sourceKey = "popup:${UUID.randomUUID()}",
            nowMs = android.os.SystemClock.elapsedRealtime(),
        )
        resultSlot.enqueueAll(listOf(item), makeCurrent = true)
        return true
    }

    /**
     * 条件胶囊（收起圆）点按：提交配置动作，不回收任何行。
     *
     * 与 [runCapsuleAction] 同一条执行口（手势容器优先，回落进程级 Surface），区别只在于
     * 条件胶囊不是队列里的一行，执行成功也不删行。
     */
    fun runSceneCapsuleAction(action: StoredAction) {
        val key = "scene-capsule:${UUID.randomUUID()}"
        val gestureDispatch = GestureCommand.dispatchCapsuleAction
        if (gestureDispatch != null) {
            gestureDispatch(action, key) { }
        } else {
            SurfaceDispatch.dispatch(
                action = action,
                origin = DispatchOrigin.CAPSULE,
                idempotencyKey = key,
            ) { }
        }
    }

    /**
     * 胶囊动作统一入口：把条目还原成识别结果，交给 [RecognitionExecutor] 落地。
     *
     * 这里不判规则、不判链接、不写链接回退——那些都是识别器与执行口的职责，
     * 胶囊只负责「用户点了哪个动作」。
     */
    private fun runResult(item: ResultItem, transform: (RecognizedItem) -> RecognizedItem) {
        if (item.recognized == null) return
        scope.launch {
            val recognized = transform(item.recognized)
            val ok = recognitionExecutor().execute(
                item = recognized,
                settings = recognition(),
                label = item.title.ifBlank { null },
                idempotencyKey = "capsule:${item.id}",
            )
            if (ok) {
                resultSlot.removeRow(item.id)
                if (recognized.isCopyOutcome()) {
                    resultSlot.onCopied(item)
                    hunoia.luno.bridge.ui.showActionToast(hunoia.luno.design.R.string.copied)
                } else if (recognized.isRecordOutcome()) {
                    hunoia.luno.bridge.ui.showActionToast(hunoia.luno.floatball.R.string.result_recorded)
                }
            } else {
                LunoLog.w(LOG_TAG, "result action failed rule=${item.ruleId}")
                if (recognized.isCopyOutcome()) {
                    hunoia.luno.bridge.ui.showActionToast(hunoia.luno.floatball.R.string.clip_float_copy_failed)
                }
                resultSlot.showCurrent()
            }
        }
    }
}
