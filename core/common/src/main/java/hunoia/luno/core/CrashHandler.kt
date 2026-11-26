package hunoia.luno.core

import hunoia.luno.core.Paths
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

object CrashHandler : Thread.UncaughtExceptionHandler {
    private const val ENTRY_SEPARATOR = "luno_CRASH_REPORT"
    private const val CRASH_FILE_NAME = "crashlog"
    private const val MAX_CRASH_ENTRIES = 10

    private val defaultHandler: Thread.UncaughtExceptionHandler? = Thread.getDefaultUncaughtExceptionHandler()

    private val crashDir = "${Paths.AppCache}/crash"
    private val crashFilePath = "$crashDir/$CRASH_FILE_NAME"

    override fun uncaughtException(
        t: Thread,
        e: Throwable,
    ) {
        // 崩溃路径里绝不能抛：IO 失败不能阻断 defaultHandler，否则进程死得不明不白。
        runCatching { saveErrorInfo(e) }
        // 独立故障记录：同步落盘 + 通知；与上面的 cache crashlog（无障碍自愈消费）互不影响。
        runCatching { IncidentLog.recordCrash(e, t) }
        defaultHandler?.uncaughtException(t, e)
    }

    private fun saveErrorInfo(e: Throwable) {
        val builder = StringBuilder()
        val stringWriter = StringWriter()
        val printWriter = PrintWriter(stringWriter)
        e.printStackTrace(printWriter)
        printWriter.close()
        val errorStackInfo = stringWriter.toString()
        val timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))
        builder.append("Time: $timestamp\n")
        builder.append(errorStackInfo)
        builder.append("$ENTRY_SEPARATOR\n")

        if (File(crashFilePath).exists()) {
            val existing = File(crashFilePath).readText()
            val entries =
                existing
                    .split(ENTRY_SEPARATOR)
                    .map { it.trimIndent() }
                    .filter { it.isNotEmpty() }
            val kept =
                if (entries.size >= MAX_CRASH_ENTRIES) {
                    entries.takeLast(MAX_CRASH_ENTRIES - 1)
                } else {
                    entries
                }
            kept.forEach { entry ->
                builder.append(entry)
                builder.append("$ENTRY_SEPARATOR\n")
            }
        }

        File(crashDir).mkdirs()
        File(crashFilePath).createNewFile()
        File(crashFilePath).writeText(builder.toString())
    }
}
