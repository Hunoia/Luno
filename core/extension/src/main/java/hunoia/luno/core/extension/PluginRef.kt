package hunoia.luno.core.extension

/**
 * 一条插件引用：进程归属 + 构造器。
 *
 * 生成代码只持有 `process` 与工厂，不直接引用插件对象——`:service` 进程可以据此
 * **跳过**只属于主进程的插件，不把 UI 类拉进服务进程。
 */
class PluginRef(
    val process: FeatureProcess,
    val factory: () -> FeatureContributor,
)
