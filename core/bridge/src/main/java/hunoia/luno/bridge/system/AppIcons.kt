package hunoia.luno.bridge.system

import android.content.ComponentName
import android.content.Context
import android.content.pm.LauncherApps
import android.graphics.drawable.Drawable
import android.os.Process
import android.os.UserHandle

/**
 * 应用图标查询：主用户走 PackageManager，分身走 LauncherApps。
 *
 * 分身的包名/Activity 与主应用完全相同，只有用户不同；LauncherApps 会返回
 * MIUI 自带的「分身角标」图标（getBadgedIcon），这也是系统选择器里看到的样式。
 *
 * **单口**：全站应用图标都经 [drawable]——先问 [AppIconPacks]（应用图标包 / 单 App 覆盖），
 * 没有覆盖再走 [systemDrawable]。页面 / feature 不得直接调 PackageManager 取应用图标。
 */
object AppIcons {

    /**
     * 图标包设置 / 包变化的版本号：上层图标缓存（Coil 请求键、Compose 记忆键）带上它，
     * 改包或图标包更新后旧图不会被复用。
     */
    @Volatile
    var iconPackRevision: Int = 0

    fun drawable(
        context: Context,
        packageName: String,
        className: String = "",
        userId: Int = 0,
    ): Drawable? =
        AppIconPacks.resolve(context, packageName, className, userId)
            ?: systemDrawable(context, packageName, className, userId)

    /** 系统图标（不经过图标包）：图标包实现内部的回退路径，业务代码不要直接调。 */
    fun systemDrawable(
        context: Context,
        packageName: String,
        className: String = "",
        userId: Int = 0,
    ): Drawable? = runCatching {
        if (userId == 0 || userId == Process.myUserHandle().hashCode()) {
            val pm = context.packageManager
            if (className.isNotEmpty()) {
                pm.getActivityIcon(ComponentName.createRelative(packageName, className))
            } else {
                pm.getApplicationIcon(packageName)
            }
        } else {
            val launcherApps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
            val user = userHandle(userId) ?: return null
            val activities = launcherApps.getActivityList(packageName, user)
            val activity =
                activities.firstOrNull {
                    className.isEmpty() || it.componentName.className == className
                } ?: activities.firstOrNull() ?: return null
            activity.getBadgedIcon(0)
        }
    }.getOrNull()

    /** 该包在其它用户（分身/工作资料）里是否有可启动入口。 */
    fun hasClone(
        context: Context,
        packageName: String,
    ): Boolean = runCatching {
        val launcherApps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
        val mainUser = Process.myUserHandle()
        launcherApps.profiles.any { profile ->
            profile != mainUser && launcherApps.getActivityList(packageName, profile).isNotEmpty()
        }
    }.getOrDefault(false)

    /** 用户 id → UserHandle；UserHandle 没有公开的 of(int)，uid 换算可用。 */
    fun userHandle(userId: Int): UserHandle? = runCatching {
        UserHandle.getUserHandleForUid(userId * 100000)
    }.getOrNull()
}
