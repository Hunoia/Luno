package hunoia.luno.plugin

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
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
import hunoia.luno.design.navigation.NavContributor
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
        apply(
            GeneratedPlugins.all
                .filter { it.process == FeatureProcess.BOTH || it.process == process }
                .map { it.factory() },
        )
    }

    /**
     * 组装根自己的贡献者（`:app` 拥有的页面）：与插件走同一套聚合。
     *
     * `:app` 是组合根，它自己也贡献页面（主页 / 应用选择器 / 未下沉的设置页）；
     * 不另开一条安装路径，否则「一个聚合点」就名不副实。
     */
    @Synchronized
    fun register(appContributors: List<FeatureContributor>) {
        apply(appContributors)
    }

    private fun apply(newContributors: List<FeatureContributor>) {
        contributors += newContributors
        PageCatalog.install(newContributors.filterIsInstance<PageContributor>().flatMap { it.pages })
        // 页面可能在定义表首次构建之后才灌入：刷新 openPage 变体。
        hunoia.luno.action.definitions.ActionDefinitions.refreshOpenPageVariants()
        FeatureCatalog.install(newContributors.mapNotNull { it.entry })

        newContributors.filterIsInstance<ActionContributor>().forEach { contributor ->
            ActionDefinitionRegistry.registerAll(contributor.definitions())
            contributor.decoders().forEach { (typeId, decoder) ->
                ActionMappingRegistry.register(typeId, decoder)
            }
        }
    }

    /** 模块声明的导航片段：`:app` 的 NavHost 只调用这一处。 */
    fun nav(builder: NavGraphBuilder, navController: NavHostController) {
        contributors.filterIsInstance<NavContributor>().forEach { contributor ->
            with(contributor) { builder.graph(navController) }
        }
    }

    /** 内置执行器 + 各插件贡献的执行器；两条 Dispatcher 装配链路共用。 */
    fun executors(host: ActionHost): List<ActionExecutor> = BuiltinExecutors.create(host) +
        contributors.filterIsInstance<ActionContributor>().flatMap { it.executors(host) }
}
