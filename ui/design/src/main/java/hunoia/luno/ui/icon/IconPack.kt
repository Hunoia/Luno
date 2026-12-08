package hunoia.luno.ui.icon

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.vector.ImageVector
import hunoia.luno.config.model.appearance.IconPackId
import hunoia.luno.ui.theme.UiAppearance

/**
 * 图标包：把语义图标 [LunoIcon] 解析成矢量。
 *
 * 一个包 = 一套视觉风格。Material 四种形态直接取 `material-icons-extended`（[MaterialIconPack]）；
 * Lucide / Tabler 由 `scripts/gen-icon-pack.py` 从 SVG 源生成（`generated/` 目录）。
 *
 * 实现约束：
 * - 返回 null 表示该包没有此图标，由 [IconPacks.resolve] 回退 Material；**生成包不允许回退**
 *   （门禁 `IconPackBoundaryTest` 要求每个包解析 `LunoIcons.all` 全部非空，缺图先找替代再补映射）。
 * - 必须无状态、可缓存：`ImageVector` 单例由包内 `lazy` 持有，切包只换查表不重建。
 */
interface IconPack {
    val id: IconPackId

    fun vector(icon: LunoIcon): ImageVector?
}

/**
 * 图标包注册表（纯查表，不承载逻辑）。
 *
 * - 组合期：页面经 [LunoIcon.vector] 读 [LocalIconPack]，由 `AppTheme` 提供当前包。
 * - 非组合：通知 / 岛的位图光栅化、面板底栏目录这类没有组合上下文的消费方走 [current]，
 *   读进程级 [UiAppearance.settings]——两进程各自订阅同一份配置流，不新增 IPC。
 */
object IconPacks {

    private val packs: Map<IconPackId, IconPack> = mapOf(
        IconPackId.Material to MaterialIconPack(IconPackId.Material, MaterialStyle.Filled),
        IconPackId.MaterialOutlined to MaterialIconPack(IconPackId.MaterialOutlined, MaterialStyle.Outlined),
        IconPackId.MaterialRounded to MaterialIconPack(IconPackId.MaterialRounded, MaterialStyle.Rounded),
        IconPackId.MaterialSharp to MaterialIconPack(IconPackId.MaterialSharp, MaterialStyle.Sharp),
        IconPackId.LucideThin to LucidePack(IconPackId.LucideThin, strokeWeight = 1f),
        IconPackId.Lucide to LucidePack(IconPackId.Lucide, strokeWeight = 2f),
        IconPackId.LucideBold to LucidePack(IconPackId.LucideBold, strokeWeight = 2.5f),
        IconPackId.Tabler to TablerPack(IconPackId.Tabler, strokeWeight = 2f),
    )

    /** 当前生效的图标包 id（进程级外观设置）。 */
    val currentId: IconPackId get() = UiAppearance.settings.iconPack

    /** 组合期解析：按 [LocalIconPack] 指定的包取矢量，缺图回退 Material 填充。 */
    fun resolve(pack: IconPackId, icon: LunoIcon): ImageVector = packs.getValue(pack).vector(icon) ?: packs.getValue(IconPackId.Material).vector(icon)
        ?: error("Material 图标包缺 ${icon.id}，它是所有包的回退基线")

    /** 非组合解析：按当前外观设置取矢量（给光栅化 / 纯函数消费方）。 */
    fun current(icon: LunoIcon): ImageVector = resolve(currentId, icon)

    /** 某个包能否解析该图标（门禁与设置页预览用）。 */
    fun supports(pack: IconPackId, icon: LunoIcon): Boolean = packs.getValue(pack).vector(icon) != null
}

/** 当前图标包；`AppTheme` 在组合根部 provide，页面只读。 */
val LocalIconPack = staticCompositionLocalOf<IconPackId> { IconPackId.Material }

/** 取当前包下某图标的矢量（页面在非 `LunoIcon.vector` 场景直接用）。 */
@Composable
@ReadOnlyComposable
fun rememberIconVector(icon: LunoIcon): ImageVector = IconPacks.resolve(LocalIconPack.current, icon)

/**
 * 品牌 logo / 语义图标混用时的统一入口：品牌 [ImageVector] 原样返回，[LunoIcon] 走当前图标包解析。
 * 记账账户把银行 logo 的 key 落盘成 iconKey，渲染侧由 `BankLogos` 还原成 [ImageVector] 后走这里。
 */
@Composable
@ReadOnlyComposable
fun rememberIconVector(icon: Any): ImageVector = when (icon) {
    is LunoIcon -> rememberIconVector(icon)
    is ImageVector -> icon
    else -> error("不支持的图标类型: ${icon::class}")
}
