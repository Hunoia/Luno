package hunoia.luno.bridge.system

import android.app.AppOpsManager
import android.content.Context
import android.os.Process

/**
 * 「使用情况访问」appop 的唯一判断处。
 *
 * 耗电统计的估算路径与曲线时段图标共用这一个口径：读不到就当作未授权，
 * 由调用方降级，不在两个 reader 里各写一份 `unsafeCheckOpNoThrow`。
 */
object UsageAccess {

    fun isGranted(context: Context): Boolean = runCatching {
        val appOps = context.applicationContext.getSystemService(AppOpsManager::class.java)
            ?: return@runCatching false
        val mode = appOps.unsafeCheckOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            context.applicationContext.packageName,
        )
        mode == AppOpsManager.MODE_ALLOWED
    }.getOrDefault(false)
}
