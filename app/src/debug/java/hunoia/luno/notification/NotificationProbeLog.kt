package hunoia.luno.notification

import hunoia.luno.core.LunoLog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/**
 * 通知探针的进程内结果日志（debug-only）。
 *
 * 页面被切到后台（岛必须回桌面才显示）时协程仍在应用级 scope 里跑，结果写这里；
 * 回到探针页直接看到最近记录，同时落 logcat（tag = [TAG]）。
 */
internal object NotificationProbeLog {
    const val TAG = "NotificationProbe"

    private const val MAX_LINES = 60
    private val timeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss")

    private val _lines = MutableStateFlow<List<String>>(emptyList())
    val lines = _lines.asStateFlow()

    fun add(line: String) {
        val stamped = "[${LocalTime.now().format(timeFormatter)}] $line"
        _lines.value = (_lines.value + stamped).takeLast(MAX_LINES)
        LunoLog.i(TAG, line)
    }

    fun clear() {
        _lines.value = emptyList()
    }
}
