package hunoia.luno.config.repository

import hunoia.luno.config.model.system.recordLaunch
import hunoia.luno.config.store.SettingsStores

internal class AppUsageRepository(
    private val stores: SettingsStores,
) {
    suspend fun recordLaunch(packageName: String) {
        if (packageName.isBlank()) return
        stores._appUsageStats.updateData { old ->
            old.recordLaunch(packageName, System.currentTimeMillis())
        }
    }
}
