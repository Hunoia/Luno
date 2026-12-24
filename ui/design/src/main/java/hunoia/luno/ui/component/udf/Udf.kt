package hunoia.luno.ui.component.udf

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hunoia.luno.bridge.ui.showToast
import hunoia.luno.design.navigation.LocalNavController
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** 组件内部的基础事件：收页与页面 Toast；页面可先自行拦截处理。 */
sealed interface UiBaseEvent {
    data object Finish : UiBaseEvent

    data class ResToast(
        @StringRes val res: Int,
    ) : UiBaseEvent

    data class StringToast(
        val text: String,
    ) : UiBaseEvent
}

/**
 * 页面状态与事件的只读视图，交给 [UDFComponent] 订阅。
 * 仅替代外部 UDF 库的最小集合，不引入额外框架语义。
 */
class UdfComponent<S : Any, E : Any>(
    internal val state: StateFlow<S>,
    internal val events: SharedFlow<E>,
    internal val baseEvents: SharedFlow<UiBaseEvent>,
)

/**
 * 轻量页面 VM 基类：持有单一状态流、事件流与基础收页/提示入口。
 * 只保留 `:feature:home` / `:feature:picker` / `:feature:gesture` 现有 4 个页面使用的契约。
 */
abstract class UdfViewModel<S : Any, E : Any>(
    initialState: S,
) : ViewModel() {
    private val stateFlow = MutableStateFlow(initialState)
    private val eventFlow = MutableSharedFlow<E>(extraBufferCapacity = 16)
    private val baseEventFlow = MutableSharedFlow<UiBaseEvent>(extraBufferCapacity = 16)

    val uiState: S get() = stateFlow.value

    val udfComponent: UdfComponent<S, E> =
        UdfComponent(
            state = stateFlow.asStateFlow(),
            events = eventFlow.asSharedFlow(),
            baseEvents = baseEventFlow.asSharedFlow(),
        )

    protected fun updateUiState(transform: (S) -> S) {
        stateFlow.update(transform)
    }

    fun toast(
        @StringRes res: Int,
    ) {
        baseEventFlow.tryEmit(UiBaseEvent.ResToast(res))
    }

    fun toast(text: String) {
        baseEventFlow.tryEmit(UiBaseEvent.StringToast(text))
    }

    fun finish() {
        baseEventFlow.tryEmit(UiBaseEvent.Finish)
    }
}

/**
 * 订阅 [component] 的状态并渲染；未拦截的基础事件按默认口径处理：
 * Finish 回退导航，Toast 走系统 Toast。
 */
@Composable
fun <S : Any, E : Any> UDFComponent(
    component: UdfComponent<S, E>,
    onEvent: suspend (E) -> Unit,
    onBaseEvent: suspend (UiBaseEvent) -> Boolean = { false },
    content: @Composable (S) -> Unit,
) {
    val state by component.state.collectAsStateWithLifecycle()
    val navController = LocalNavController.current
    LaunchedEffect(component) {
        launch {
            component.events.collect { onEvent(it) }
        }
        launch {
            component.baseEvents.collect { event ->
                if (!onBaseEvent(event)) {
                    when (event) {
                        UiBaseEvent.Finish -> navController.navigateUp()
                        is UiBaseEvent.ResToast -> showToast(event.res)
                        is UiBaseEvent.StringToast -> showToast(event.text)
                    }
                }
            }
        }
    }
    content(state)
}
