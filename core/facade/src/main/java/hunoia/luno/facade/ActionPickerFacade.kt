package hunoia.luno.facade

import android.content.Context

/**
 * 「挑一个动作」的页面入口门面。
 *
 * 选择页是独立 Activity（`:service` 进程，供浮层与识别器共用），结果经进程内事件回传，
 * 因此没有 Activity Result 通道。起页实现留在 `:app`（它认识 Activity 与进程边界），
 * 识别规则页只经门面拿到本次挑选的 token。
 */
interface ActionPickerFacade {
    /** 起选择页并返回本次挑选的 token；`null` = 起不来（调用方给个提示即可）。 */
    fun launch(context: Context): String?
}
