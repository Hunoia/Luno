package hunoia.luno.core.extension

import android.accessibilityservice.AccessibilityService
import android.content.Context
import hunoia.luno.action.model.Action
import hunoia.luno.core.domain.ActionResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.serialization.json.JsonObject

/**
 * 动作执行体契约：只执行，不校验、不鉴权、不碰 UI、不查找 Action。
 *
 * 从 `:feature:execute` 上移到契约层，贡献动作的模块只需依赖本模块，
 * 不必依赖整个执行内核或动作库。
 */
interface ActionExecutor {
    val supportedTypes: Set<String>
    suspend fun execute(action: Action, context: ExecutorContext): ActionResult
}

/** `StoredAction → Action` 的解码契约。 */
fun interface ActionDecoder {
    fun decode(params: JsonObject): Action
}

/**
 * 构造 Executor 需要的最小宿主。
 *
 * [accessibilityService] 为 null = 直派发上下文（Surface 链路），此时无障碍类执行器不构造。
 */
interface ActionHost {
    val appContext: Context
    val accessibilityService: AccessibilityService?
}

/** 动作贡献：定义（展示投影）+ 解码 + 执行器。 */
interface ActionContributor : FeatureContributor {
    fun definitions(): List<ActionDefinition>

    /** `typeId → 解码器`；与 [definitions] 一一对应。 */
    fun decoders(): Map<String, ActionDecoder> = emptyMap()

    /** 执行器（工厂）：按宿主构造，允许返回空（只声明定义、由别的模块执行）。 */
    fun executors(host: ActionHost): List<ActionExecutor> = emptyList()
}

/**
 * 执行器运行上下文：只携带执行真正需要的东西。
 *
 * 宿主能力全部经 [environment] / [surfaces] / [messages] 端口读取，不再把同一组函数
 * 复制成字段；新增一个端口只需改端口接口与实现。
 *
 * 不持有配置模型（`config.model.*`）：需要全局设置时走端口（启动、面板、音量刮擦），
 * 这是 `execute → data / runtime` 禁令的落地方式。
 */
data class ExecutorContext(
    val environment: ExecuteEnvironment,
    val surfaces: SurfaceHost,
    val messages: ExecuteMessages,
    val scope: CoroutineScope,
    val touchPosition: Pair<Int, Int>? = null,
    /** 启动类动作的小窗落点：与 [touchPosition] 分离，面板打开后手指移走也不影响落点。 */
    val launchAnchor: Pair<Int, Int>? = null,
    /** 面板打开时的前台应用快照（空串 = 桌面/无应用，null = 未采集）。 */
    val foregroundHint: String? = null,
    /** 触发按钮 id：`internal.buttonsVisibility` 的临时隐藏作用于它。 */
    val sourceButtonId: String? = null,
    /** 触发上下文（全屏手势锚点 / 会话 id）；非全屏手势链路为 null。 */
    val triggerContext: hunoia.luno.core.domain.TriggerContext? = null,
) {
    /** 临时隐藏触发本次动作的触钮；非手势按钮链路没有来源时静默跳过。 */
    fun hideTriggerButton() {
        sourceButtonId?.let { surfaces.hideTriggerButton(it) }
    }

    /** 只对触发钮生效的临时隐藏（无障碍点击等内部用途）；非手势链路没有来源按钮时静默跳过。 */
    fun hideGestureButton(delayMs: Long) {
        sourceButtonId?.let { surfaces.hideGestureButton(it, delayMs) }
    }
}
