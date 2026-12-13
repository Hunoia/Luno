package hunoia.luno.quickaccess.query.catalog

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import hunoia.luno.bridge.launcher.LauncherInfo
import hunoia.luno.bridge.system.PackageChangeReceiver
import hunoia.luno.bridge.system.queryIntentActivitiesCompat
import hunoia.luno.capability.appcatalog.BuildConfig
import hunoia.luno.core.AppContext
import hunoia.luno.core.domain.AppInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import hunoia.luno.core.LunoLog as Log

object AppQuery {
    private const val TAG = "AppQuery"

    private val launcherCache = mutableMapOf<Boolean, List<AppInfo>>()
    private var receiverRegistered = false

    private fun ensureReceiver() {
        if (receiverRegistered) return
        receiverRegistered = true
        // 只作废缓存，不预热重扫（理由同 DisabledAppQuery）
        PackageChangeReceiver.register(AppContext.get()) {
            launcherCache.clear()
        }
        // label 跟着系统语言走：不广播包变更，必须单独作废。
        runCatching {
            AppContext.get().registerReceiver(
                object : android.content.BroadcastReceiver() {
                    override fun onReceive(
                        context: Context?,
                        intent: Intent?,
                    ) {
                        launcherCache.clear()
                    }
                },
                android.content.IntentFilter(Intent.ACTION_LOCALE_CHANGED),
                Context.RECEIVER_NOT_EXPORTED,
            )
        }
    }

    fun invalidateLauncherCache() {
        launcherCache.clear()
    }

    fun queryLauncherActivities(
        context: Context,
        allowRepeatPackage: Boolean = true,
    ): List<AppInfo> {
        launcherCache[allowRepeatPackage]?.let { return it }
        ensureReceiver()

        val list = mutableListOf<AppInfo>()
        val pkgList = mutableListOf<String>()
        val packageManager = context.packageManager
        val intent =
            Intent().apply {
                setAction(Intent.ACTION_MAIN)
                addCategory(Intent.CATEGORY_LAUNCHER)
            }
        val activities = packageManager.queryIntentActivitiesCompat(intent, PackageManager.MATCH_ALL)
        for (resolveInfo in activities) {
            val activityInfo = resolveInfo.activityInfo
            val packageName = activityInfo?.packageName
            if (packageName.isNullOrEmpty()) continue
            if (!allowRepeatPackage && packageName in pkgList) continue
            val item =
                AppInfo(
                    packageName = packageName,
                    className = activityInfo.name,
                    label = activityInfo.loadLabel(packageManager).toString(),
                )
            list.add(item)
            pkgList.add(packageName)
        }
        launcherCache[allowRepeatPackage] = list
        return list
    }

    fun queryCreateShortcutActivities(
        context: Context,
        allowRepeatPackage: Boolean = true,
    ): List<LauncherInfo> {
        val list = mutableListOf<LauncherInfo>()
        val pkgList = mutableListOf<String>()
        val packageManager = context.packageManager
        val intent =
            Intent().apply {
                setAction(Intent.ACTION_CREATE_SHORTCUT)
            }
        val activities = packageManager.queryIntentActivitiesCompat(intent, PackageManager.MATCH_ALL)
        for (resolveInfo in activities) {
            val activityInfo = resolveInfo.activityInfo
            val packageName = activityInfo?.packageName
            if (!activityInfo.exported) continue
            if (packageName.isNullOrEmpty()) continue
            if (!allowRepeatPackage && packageName in pkgList) continue
            val item =
                LauncherInfo(
                    packageName = packageName,
                    className = activityInfo.name,
                    label = activityInfo.loadLabel(packageManager).toString(),
                )
            list.add(item)
            pkgList.add(packageName)
        }
        return list
    }

    suspend fun findLauncherActivity(
        context: Context,
        packageName: String,
        maxRetries: Int = 5,
        retryDelayMs: Long = 200,
    ): AppInfo? {
        repeat(maxRetries) { attempt ->
            if (attempt > 0) delay(retryDelayMs)
            try {
                val pm = context.packageManager
                val intent = pm.getLaunchIntentForPackage(packageName)
                if (intent != null) {
                    val component = intent.component
                    if (component != null) {
                        val ai = pm.getApplicationInfo(packageName, 0)
                        val label =
                            try {
                                pm.getApplicationLabel(ai).toString()
                            } catch (_: Exception) {
                                // 应用刚被卸载 / 禁用（NameNotFoundException 一类）：标签回退包名即可，逐条打日志只是噪音。
                                packageName
                            }
                        return AppInfo(packageName, component.className, label)
                    }
                }
                val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                val resolves = pm.queryIntentActivitiesCompat(mainIntent, 0)
                for (resolve in resolves) {
                    if (resolve.activityInfo.packageName == packageName) {
                        val ai = pm.getApplicationInfo(packageName, 0)
                        val label =
                            try {
                                pm.getApplicationLabel(ai).toString()
                            } catch (_: Exception) {
                                // 应用刚被卸载 / 禁用（NameNotFoundException 一类）：标签回退包名即可，逐条打日志只是噪音。
                                packageName
                            }
                        return AppInfo(packageName, resolve.activityInfo.name, label)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (BuildConfig.DEBUG) Log.w(TAG, "find launcher activity failed, retrying: $packageName", e)
            }
        }
        return null
    }
}
