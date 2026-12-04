package hunoia.luno.bridge.system

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import hunoia.luno.config.model.appearance.LauncherIconSettings
import hunoia.luno.config.model.appearance.LauncherIconVariant
import hunoia.luno.config.model.appearance.LauncherLabel

/**
 * Luno 自己的桌面图标切换：manifest 里每个「变体 × 名称」组合是一个 `activity-alias`，
 * 同一时刻最多启用两个（主入口 + 第二入口）；隐藏 = 全部禁用。
 *
 * Android 不允许运行时改 APK 里的 `android:icon`，所以只能预置 alias 组合。
 * 组件启用状态由系统持久化，配置只做事实源与自愈（清数据 / 系统重置后重新对齐）。
 */
object LauncherIconSwitcher {

    /**
     * alias 的**类名**前缀。manifest 里写的是相对名（`.Launcher…`），合并时按 namespace
     * `hunoia.luno` 展开，不随 debug 的 `applicationId` 后缀（`.debug`）变化；因此这里
     * 不能拼 `context.packageName`，否则 debug 包会找不到组件。改 namespace 必须同步这里。
     */
    private const val ALIAS_CLASS_PREFIX = "hunoia.luno.Launcher"

    /** alias 类名：`hunoia.luno.Launcher<Icon><Label>`，与 AndroidManifest 一一对应。 */
    fun componentName(
        icon: LauncherIconVariant,
        label: LauncherLabel,
    ): String = "$ALIAS_CLASS_PREFIX${icon.name}${label.name}"

    /** 当前应启用的 alias 类名集合；空 = 隐藏（全部禁用）。 */
    fun targetComponents(settings: LauncherIconSettings): Set<String> = settings.enabledEntries().mapTo(linkedSetOf()) { componentName(it.icon, it.label) }

    /** 按设置对齐 alias 状态；状态已一致时不重复写（避免每次启动都惊动桌面）。 */
    fun apply(
        context: Context,
        settings: LauncherIconSettings,
    ) {
        val pm = context.packageManager
        val targets = targetComponents(settings)
        for (icon in LauncherIconVariant.entries) {
            for (label in LauncherLabel.entries) {
                val name = componentName(icon, label)
                // 包名必须是运行时 applicationId（debug 带 .debug 后缀），类名是 manifest 展开后的别名。
                val component = ComponentName(context.packageName, name)
                val desired =
                    if (name in targets) {
                        PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                    } else {
                        PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                    }
                val current =
                    runCatching { pm.getComponentEnabledSetting(component) }
                        .getOrDefault(PackageManager.COMPONENT_ENABLED_STATE_DEFAULT)
                if (current == desired) continue
                runCatching {
                    pm.setComponentEnabledSetting(component, desired, PackageManager.DONT_KILL_APP)
                }
            }
        }
    }
}
