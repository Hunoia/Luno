package hunoia.luno.config.store

/**
 * 进程内唯一的 [SettingsStores] 实例。
 *
 * `Context.dataStore(...)` 每次都新建 `MultiProcessDataStoreFactory` 实例，同一文件不应有多份
 * 活动实例；配置读取（[hunoia.luno.config.ConfigProvider]）与备份（`:core:backup`）必须复用
 * 同一份 stores，故把单例所有权收口到这里。
 */
object SettingsStoreRegistry {
    val instance: SettingsStores by lazy { SettingsStores.create() }
}
