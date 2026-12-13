package hunoia.luno.action.executor

import hunoia.luno.action.controller.AccessibilityController
import hunoia.luno.action.controller.AudioController
import hunoia.luno.action.controller.ClipboardController
import hunoia.luno.action.controller.IntentController
import hunoia.luno.action.controller.TextInserter
import hunoia.luno.core.extension.ActionExecutor
import hunoia.luno.core.extension.ActionHost

/**
 * 内置执行器的唯一装配点。
 *
 * 手势链路与 Surface 直派发链路都从这里取执行器：差异只有 [ActionHost.accessibilityService]
 * （Surface 上下文没有无障碍服务，无障碍执行器不构造、能力闸按需授权收口）。
 * 新增内置执行器只改本文件，不再改两处 Dispatcher 构造。
 */
object BuiltinExecutors {

    fun create(host: ActionHost): List<ActionExecutor> = buildList {
        add(AppExecutors())
        add(IntentExecutors(IntentController(host.appContext)))
        add(SystemExecutors(AudioController(host.appContext), ClipboardController(host.appContext)))
        val accessibility = host.accessibilityService
        if (accessibility != null) {
            add(AccessibilityExecutors(AccessibilityController(accessibility)))
        }
        add(
            ShellExecutor(
                accessibility?.let { service ->
                    { text: String -> TextInserter.insertFocused(service, text) }
                },
            ),
        )
        add(MiscActionExecutors())
        add(AppControlExecutors())
        add(InternalExecutors())
    }
}
