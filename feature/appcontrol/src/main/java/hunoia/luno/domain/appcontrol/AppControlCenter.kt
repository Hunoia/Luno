package hunoia.luno.domain.appcontrol

import hunoia.luno.config.ConfigProvider
import hunoia.luno.config.model.data.AppControlSettings
import hunoia.luno.core.domain.barePackageName
import kotlinx.coroutines.flow.Flow

/**
 * 应用冻结域的配置门面（feature UI 唯一入口）。
 *
 * 页面不直连 ConfigProvider；这里只做配置流的读写投影。冻结/解冻与系统状态查询
 * 在 `:capability:launch`，不经过本门面。
 */
object AppControlCenter {

    val settings: Flow<AppControlSettings> = ConfigProvider.appControlSettings

    /** 选择器确认：用选择结果整体替换名单（选择器已预选现有成员）。 */
    suspend fun setOneKeyList(packageNames: Collection<String>) {
        ConfigProvider.updateAppControlSettings { settings ->
            settings.copy(oneKeyFreezePackageNames = packageNames.toSet())
        }
    }

    suspend fun setOneKey(packageName: String, included: Boolean) {
        ConfigProvider.updateAppControlSettings { settings ->
            val next = if (included) {
                settings.oneKeyFreezePackageNames + packageName
            } else {
                settings.oneKeyFreezePackageNames - packageName
            }
            if (next == settings.oneKeyFreezePackageNames) {
                settings
            } else {
                settings.copy(oneKeyFreezePackageNames = next)
            }
        }
    }

    /** 批量移出名单（一次落盘，保留其余成员，幂等）。 */
    suspend fun removeOneKey(packageNames: Collection<String>) {
        if (packageNames.isEmpty()) return
        ConfigProvider.updateAppControlSettings { settings ->
            val next = settings.oneKeyFreezePackageNames - packageNames
            if (next == settings.oneKeyFreezePackageNames) {
                settings
            } else {
                settings.copy(oneKeyFreezePackageNames = next)
            }
        }
    }

    /**
     * 把历史误存的 `pkg#userId` 键归一成裸包名（应用选择器曾把实例键当包名回传）。
     *
     * 必须在 `PackageControl.pruneUninstalledFromOneKey()` 之前跑：后者会把
     * `pkg#userId` 当成未安装包直接删掉，先归一才能把用户原本选中的应用找回来。
     * 只做减法后的合并，不覆盖并发编辑。
     */
    suspend fun normalizeOneKeyPackageNames() {
        ConfigProvider.updateAppControlSettings { settings ->
            val normalized = settings.oneKeyFreezePackageNames
                .mapTo(LinkedHashSet()) { barePackageName(it) }
            if (normalized == settings.oneKeyFreezePackageNames) {
                settings
            } else {
                settings.copy(oneKeyFreezePackageNames = normalized)
            }
        }
    }
}
