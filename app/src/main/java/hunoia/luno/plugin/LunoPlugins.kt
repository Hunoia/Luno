package hunoia.luno.plugin

import hunoia.luno.action.definitions.ActionDefinitionRegistry
import hunoia.luno.action.executor.BuiltinExecutors
import hunoia.luno.action.model.ActionMappingRegistry
import hunoia.luno.core.extension.ActionContributor
import hunoia.luno.core.extension.ActionExecutor
import hunoia.luno.core.extension.ActionHost
import hunoia.luno.core.extension.FeatureCatalog
import hunoia.luno.core.extension.FeatureContributor
import hunoia.luno.core.extension.FeatureProcess
import hunoia.luno.core.extension.PageCatalog
import hunoia.luno.core.extension.PageContributor
import hunoia.luno.generated.GeneratedPlugins

/**
 * 插件安装单点：把生成的插件注册表灌进各扩展点注册表。
 *
 * 两个进程各调用一次（`App.onCreate`）；按 [FeatureProcess] 过滤，`:service` 不实例化
 * 只属于主进程的插件。安装只做注册，不实例化页面 / 执行器，避免拖慢启动。
 */
object LunoPlugins {

    private var installed = false
    private val contributors = mutableListOf<FeatureContributor>()

    @Synchronized
    fun install(process: FeatureProcess) {
        if (installed) return
        installed = true
        GeneratedPlugins.all.forEach { ref ->
            if (ref.process == FeatureProcess.BOTH || ref.process == process) {
                contributors += ref.factory()
            }
        }

        PageCatalog.install(contributors.filterIsInstance<PageContributor>().flatMap { it.pages })
        // 页面可能在定义表首次构建之后才灌入：刷新 openPage 变体。
        hunoia.luno.action.definitions.ActionDefinitions.refreshOpenPageVariants()
        FeatureCatalog.install(contributors.mapNotNull { it.entry })

        contributors.filterIsInstance<ActionContributor>().forEach { contributor ->
            ActionDefinitionRegistry.registerAll(contributor.definitions())
            contributor.decoders().forEach { (typeId, decoder) ->
                ActionMappingRegistry.register(typeId, decoder)
            }
        }
    }

    /** 内置执行器 + 各插件贡献的执行器；两条 Dispatcher 装配链路共用。 */
    fun executors(host: ActionHost): List<ActionExecutor> = BuiltinExecutors.create(host) +
        contributors.filterIsInstance<ActionContributor>().flatMap { it.executors(host) }
}
