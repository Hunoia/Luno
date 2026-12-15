package hunoia.luno.ui.icon

// 由 scripts/gen-icon-pack.py 生成，勿手改。改映射表或 SVG 源后重新生成。
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp
import hunoia.luno.config.model.appearance.IconPackId

/**
 * Tabler 图标包。path 数据来自上游 SVG（版本 / 许可见 icon-packs/README.md）。
 *
 * 生成物只含用到的图标；未列出的 id 返回 null → 由 `IconPacks.resolve` 回退 Material。
 * 门禁 `IconPackBoundaryTest` 要求本包解析 `LunoIcons.all` 全部非空，所以实际不会回退。
 *
 * [strokeWeight] 覆盖 SVG 自带的 stroke-width：Lucide 用它切 Thin / Regular / Bold，Tabler 恒为 2。
 * 一个 `PathSpec` 一份 path 表，`ImageVector` 按缓存的键惰性构建，切包只换查表。
 */
class TablerPack(override val id: IconPackId, private val strokeWeight: Float) : IconPack {

    private val cache = HashMap<String, ImageVector>()

    override fun vector(icon: LunoIcon): ImageVector? {
        val spec = Paths.byId[icon.id] ?: return null
        return cache.getOrPut(icon.id) { spec.build(icon.id, strokeWeight) }
    }

    private fun PathSpec.build(id: String, weight: Float): ImageVector = ImageVector.Builder(
        name = "$id@$weight",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
        autoMirror = mirror,
    ).apply {
        paths.forEach { d ->
            addPath(
                pathData = PathParser().parsePathString(d).toNodes(),
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = weight,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
    }.build()

    private class PathSpec(val paths: List<String>, val mirror: Boolean)

    private object Paths {
        val byId: Map<String, PathSpec> = hashMapOf(
            "ac_unit" to PathSpec(
                listOf(
                    "M10 4l2 1l2 -1",
                    "M12 2v6.5l3 1.72",
                    "M17.928 6.268l.134 2.232l1.866 1.232",
                    "M20.66 7l-5.629 3.25l.01 3.458",
                    "M19.928 14.268l-1.866 1.232l-.134 2.232",
                    "M20.66 17l-5.629 -3.25l-2.99 1.738",
                    "M14 20l-2 -1l-2 1",
                    "M12 22v-6.5l-3 -1.72",
                    "M6.072 17.732l-.134 -2.232l-1.866 -1.232",
                    "M3.34 17l5.629 -3.25l-.01 -3.458",
                    "M4.072 9.732l1.866 -1.232l.134 -2.232",
                    "M3.34 7l5.629 3.25l2.99 -1.738",
                ),
                mirror = false,
            ),
            "accessibility" to PathSpec(
                listOf(
                    "M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0",
                    "M10 16.5l2 -3l2 3m-2 -3v-2l3 -1m-6 0l3 1",
                    "M11.5 7.5a.5 .5 0 1 0 1 0a.5 .5 0 1 0 -1 0",
                ),
                mirror = false,
            ),
            "add" to PathSpec(
                listOf(
                    "M12 5l0 14",
                    "M5 12l14 0",
                ),
                mirror = false,
            ),
            "add_chart" to PathSpec(
                listOf(
                    "M18 21v-14",
                    "M9 15l3 -3l3 3",
                    "M15 10l3 -3l3 3",
                    "M3 21l18 0",
                    "M12 21l0 -9",
                    "M3 6l3 -3l3 3",
                    "M6 21v-18",
                ),
                mirror = false,
            ),
            "add_task" to PathSpec(
                listOf(
                    "M3.5 5.5l1.5 1.5l2.5 -2.5",
                    "M3.5 11.5l1.5 1.5l2.5 -2.5",
                    "M3.5 17.5l1.5 1.5l2.5 -2.5",
                    "M11 6l9 0",
                    "M11 12l9 0",
                    "M11 18l9 0",
                ),
                mirror = false,
            ),
            "adjust" to PathSpec(
                listOf(
                    "M4 10a2 2 0 1 0 4 0a2 2 0 0 0 -4 0",
                    "M6 4v4",
                    "M6 12v8",
                    "M10 16a2 2 0 1 0 4 0a2 2 0 0 0 -4 0",
                    "M12 4v10",
                    "M12 18v2",
                    "M16 7a2 2 0 1 0 4 0a2 2 0 0 0 -4 0",
                    "M18 4v1",
                    "M18 9v11",
                ),
                mirror = false,
            ),
            "airplanemode_active" to PathSpec(
                listOf(
                    "M16 10h4a2 2 0 0 1 0 4h-4l-4 7h-3l2 -7h-4l-2 2h-3l2 -4l-2 -4h3l2 2h4l-2 -7h3l4 7",
                ),
                mirror = false,
            ),
            "alarm" to PathSpec(
                listOf(
                    "M5 13a7 7 0 1 0 14 0a7 7 0 1 0 -14 0",
                    "M12 10l0 3l2 0",
                    "M7 4l-2.75 2",
                    "M17 4l2.75 2",
                ),
                mirror = false,
            ),
            "all_inclusive" to PathSpec(
                listOf(
                    "M9.828 9.172a4 4 0 1 0 0 5.656a10 10 0 0 0 2.172 -2.828a10 10 0 0 1 2.172 -2.828a4 4 0 1 1 0 5.656a10 10 0 0 1 -2.172 -2.828a10 10 0 0 0 -2.172 -2.828",
                ),
                mirror = false,
            ),
            "android" to PathSpec(
                listOf(
                    "M6 6a2 2 0 0 1 2 -2h8a2 2 0 0 1 2 2v4a2 2 0 0 1 -2 2h-8a2 2 0 0 1 -2 -2l0 -4",
                    "M12 2v2",
                    "M9 12v9",
                    "M15 12v9",
                    "M5 16l4 -2",
                    "M15 14l4 2",
                    "M9 18h6",
                    "M10 8v.01",
                    "M14 8v.01",
                ),
                mirror = false,
            ),
            "app_shortcut" to PathSpec(
                listOf(
                    "M3 7a2 2 0 0 1 2 -2h14a2 2 0 0 1 2 2v10a2 2 0 0 1 -2 2h-14a2 2 0 0 1 -2 -2v-10",
                    "M6 8h.01",
                    "M9 8h.01",
                ),
                mirror = false,
            ),
            "apps" to PathSpec(
                listOf(
                    "M4 5a1 1 0 0 1 1 -1h4a1 1 0 0 1 1 1v4a1 1 0 0 1 -1 1h-4a1 1 0 0 1 -1 -1l0 -4",
                    "M4 15a1 1 0 0 1 1 -1h4a1 1 0 0 1 1 1v4a1 1 0 0 1 -1 1h-4a1 1 0 0 1 -1 -1l0 -4",
                    "M14 15a1 1 0 0 1 1 -1h4a1 1 0 0 1 1 1v4a1 1 0 0 1 -1 1h-4a1 1 0 0 1 -1 -1l0 -4",
                    "M14 7l6 0",
                    "M17 4l0 6",
                ),
                mirror = false,
            ),
            "assistant" to PathSpec(
                listOf(
                    "M16 18a2 2 0 0 1 2 2a2 2 0 0 1 2 -2a2 2 0 0 1 -2 -2a2 2 0 0 1 -2 2m0 -12a2 2 0 0 1 2 2a2 2 0 0 1 2 -2a2 2 0 0 1 -2 -2a2 2 0 0 1 -2 2m-7 12a6 6 0 0 1 6 -6a6 6 0 0 1 -6 -6a6 6 0 0 1 -6 6a6 6 0 0 1 6 6",
                ),
                mirror = false,
            ),
            "auto_awesome" to PathSpec(
                listOf(
                    "M6 21l15 -15l-3 -3l-15 15l3 3",
                    "M15 6l3 3",
                    "M9 3a2 2 0 0 0 2 2a2 2 0 0 0 -2 2a2 2 0 0 0 -2 -2a2 2 0 0 0 2 -2",
                    "M19 13a2 2 0 0 0 2 2a2 2 0 0 0 -2 2a2 2 0 0 0 -2 -2a2 2 0 0 0 2 -2",
                ),
                mirror = false,
            ),
            "auto_fix_off" to PathSpec(
                listOf(
                    "M19 20h-10.5l-4.21 -4.3a1 1 0 0 1 0 -1.41l10 -10a1 1 0 0 1 1.41 0l5 5a1 1 0 0 1 0 1.41l-9.2 9.3",
                    "M18 13.3l-6.3 -6.3",
                ),
                mirror = false,
            ),
            "battery_charging_full" to PathSpec(
                listOf(
                    "M16 7h1a2 2 0 0 1 2 2v.5a.5 .5 0 0 0 .5 .5a.5 .5 0 0 1 .5 .5v3a.5 .5 0 0 1 -.5 .5a.5 .5 0 0 0 -.5 .5v.5a2 2 0 0 1 -2 2h-2",
                    "M8 7h-2a2 2 0 0 0 -2 2v6a2 2 0 0 0 2 2h1",
                    "M12 8l-2 4h3l-2 4",
                ),
                mirror = false,
            ),
            "battery_full" to PathSpec(
                listOf(
                    "M6 7h11a2 2 0 0 1 2 2v.5a.5 .5 0 0 0 .5 .5a.5 .5 0 0 1 .5 .5v3a.5 .5 0 0 1 -.5 .5a.5 .5 0 0 0 -.5 .5v.5a2 2 0 0 1 -2 2h-11a2 2 0 0 1 -2 -2v-6a2 2 0 0 1 2 -2",
                ),
                mirror = false,
            ),
            "block" to PathSpec(
                listOf(
                    "M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0",
                    "M5.7 5.7l12.6 12.6",
                ),
                mirror = false,
            ),
            "bluetooth" to PathSpec(
                listOf(
                    "M7 8l10 8l-5 4l0 -16l5 4l-10 8",
                ),
                mirror = false,
            ),
            "blur_on" to PathSpec(
                listOf(
                    "M4.072 20.3a2.999 2.999 0 0 0 3.856 0a3.002 3.002 0 0 0 .67 -3.798l-2.095 -3.227a.6 .6 0 0 0 -1.005 0l-2.098 3.227a3.003 3.003 0 0 0 .671 3.798",
                    "M16.072 20.3a2.999 2.999 0 0 0 3.856 0a3.002 3.002 0 0 0 .67 -3.798l-2.095 -3.227a.6 .6 0 0 0 -1.005 0l-2.098 3.227a3.003 3.003 0 0 0 .671 3.798",
                    "M10.072 10.3a2.999 2.999 0 0 0 3.856 0a3.002 3.002 0 0 0 .67 -3.798l-2.095 -3.227a.6 .6 0 0 0 -1.005 0l-2.098 3.227a3.003 3.003 0 0 0 .671 3.798l.001 0",
                ),
                mirror = false,
            ),
            "brightness_6" to PathSpec(
                listOf(
                    "M8 12a4 4 0 1 0 8 0a4 4 0 1 0 -8 0",
                    "M3 12h1m8 -9v1m8 8h1m-9 8v1m-6.4 -15.4l.7 .7m12.1 -.7l-.7 .7m0 11.4l.7 .7m-12.1 -.7l-.7 .7",
                ),
                mirror = false,
            ),
            "brightness_auto" to PathSpec(
                listOf(
                    "M14.828 14.828a4 4 0 1 0 -5.656 -5.656a4 4 0 0 0 5.656 5.656",
                    "M6.343 17.657l-1.414 1.414",
                    "M6.343 6.343l-1.414 -1.414",
                    "M17.657 6.343l1.414 -1.414",
                    "M17.657 17.657l1.414 1.414",
                    "M4 12h-2",
                    "M12 4v-2",
                    "M20 12h2",
                    "M12 20v2",
                ),
                mirror = false,
            ),
            "brush" to PathSpec(
                listOf(
                    "M3 21v-4a4 4 0 1 1 4 4h-4",
                    "M21 3a16 16 0 0 0 -12.8 10.2",
                    "M21 3a16 16 0 0 1 -10.2 12.8",
                    "M10.6 9a9 9 0 0 1 4.4 4.4",
                ),
                mirror = false,
            ),
            "bug_report" to PathSpec(
                listOf(
                    "M9 9v-1a3 3 0 0 1 6 0v1",
                    "M8 9h8a6 6 0 0 1 1 3v3a5 5 0 0 1 -10 0v-3a6 6 0 0 1 1 -3",
                    "M3 13l4 0",
                    "M17 13l4 0",
                    "M12 20l0 -6",
                    "M4 19l3.35 -2",
                    "M20 19l-3.35 -2",
                    "M4 7l3.75 2.4",
                    "M20 7l-3.75 2.4",
                ),
                mirror = false,
            ),
            "build" to PathSpec(
                listOf(
                    "M7 10h3v-3l-3.5 -3.5a6 6 0 0 1 8 8l6 6a2 2 0 0 1 -3 3l-6 -6a6 6 0 0 1 -8 -8l3.5 3.5",
                ),
                mirror = false,
            ),
            "camera" to PathSpec(
                listOf(
                    "M5 7h1a2 2 0 0 0 2 -2a1 1 0 0 1 1 -1h6a1 1 0 0 1 1 1a2 2 0 0 0 2 2h1a2 2 0 0 1 2 2v9a2 2 0 0 1 -2 2h-14a2 2 0 0 1 -2 -2v-9a2 2 0 0 1 2 -2",
                    "M9 13a3 3 0 1 0 6 0a3 3 0 0 0 -6 0",
                ),
                mirror = false,
            ),
            "category" to PathSpec(
                listOf(
                    "M4 4h6v6h-6l0 -6",
                    "M14 4h6v6h-6l0 -6",
                    "M4 14h6v6h-6l0 -6",
                    "M14 17a3 3 0 1 0 6 0a3 3 0 1 0 -6 0",
                ),
                mirror = false,
            ),
            "center_focus_strong" to PathSpec(
                listOf(
                    "M11 12a1 1 0 1 0 2 0a1 1 0 1 0 -2 0",
                    "M4 8v-2a2 2 0 0 1 2 -2h2",
                    "M4 16v2a2 2 0 0 0 2 2h2",
                    "M16 4h2a2 2 0 0 1 2 2v2",
                    "M16 20h2a2 2 0 0 0 2 -2v-2",
                ),
                mirror = false,
            ),
            "change_history" to PathSpec(
                listOf(
                    "M10.363 3.591l-8.106 13.534a1.914 1.914 0 0 0 1.636 2.871h16.214a1.914 1.914 0 0 0 1.636 -2.87l-8.106 -13.536a1.914 1.914 0 0 0 -3.274 0",
                ),
                mirror = false,
            ),
            "cleaning_services" to PathSpec(
                listOf(
                    "M3 21v-4a4 4 0 1 1 4 4h-4",
                    "M21 3a16 16 0 0 0 -12.8 10.2",
                    "M21 3a16 16 0 0 1 -10.2 12.8",
                    "M10.6 9a9 9 0 0 1 4.4 4.4",
                ),
                mirror = false,
            ),
            "credit_card" to PathSpec(
                listOf(
                    "M3 8a3 3 0 0 1 3 -3h12a3 3 0 0 1 3 3v8a3 3 0 0 1 -3 3h-12a3 3 0 0 1 -3 -3l0 -8",
                    "M3 10l18 0",
                    "M7 15l.01 0",
                    "M11 15l2 0",
                ),
                mirror = false,
            ),
            "cloud_off" to PathSpec(
                listOf(
                    "M9.58 5.548c.24 -.11 .492 -.207 .752 -.286c1.88 -.572 3.956 -.193 5.444 1c1.488 1.19 2.162 3.007 1.77 4.769h.99c1.913 0 3.464 1.56 3.464 3.486c0 .957 -.383 1.824 -1.003 2.454m-2.997 1.033h-11.343c-2.572 -.004 -4.657 -2.011 -4.657 -4.487c0 -2.475 2.085 -4.482 4.657 -4.482c.13 -.582 .37 -1.128 .7 -1.62",
                    "M3 3l18 18",
                ),
                mirror = false,
            ),
            "code" to PathSpec(
                listOf(
                    "M7 8l-4 4l4 4",
                    "M17 8l4 4l-4 4",
                    "M14 4l-4 16",
                ),
                mirror = false,
            ),
            "dark_mode" to PathSpec(
                listOf(
                    "M12 3c.132 0 .263 0 .393 0a7.5 7.5 0 0 0 7.92 12.446a9 9 0 1 1 -8.313 -12.454l0 .008",
                ),
                mirror = false,
            ),
            "dashboard" to PathSpec(
                listOf(
                    "M10 13a2 2 0 1 0 4 0a2 2 0 1 0 -4 0",
                    "M13.45 11.55l2.05 -2.05",
                    "M6.4 20a9 9 0 1 1 11.2 0l-11.2 0",
                ),
                mirror = false,
            ),
            "description" to PathSpec(
                listOf(
                    "M14 3v4a1 1 0 0 0 1 1h4",
                    "M17 21h-10a2 2 0 0 1 -2 -2v-14a2 2 0 0 1 2 -2h7l5 5v11a2 2 0 0 1 -2 2",
                    "M9 9l1 0",
                    "M9 13l6 0",
                    "M9 17l6 0",
                ),
                mirror = false,
            ),
            "document_scanner" to PathSpec(
                listOf(
                    "M4 8v-2a2 2 0 0 1 2 -2h2",
                    "M4 16v2a2 2 0 0 0 2 2h2",
                    "M16 4h2a2 2 0 0 1 2 2v2",
                    "M16 20h2a2 2 0 0 0 2 -2v-2",
                    "M12 16v-7",
                    "M9 9h6",
                ),
                mirror = false,
            ),
            "drag_handle" to PathSpec(
                listOf(
                    "M8 5a1 1 0 1 0 2 0a1 1 0 1 0 -2 0",
                    "M8 12a1 1 0 1 0 2 0a1 1 0 1 0 -2 0",
                    "M8 19a1 1 0 1 0 2 0a1 1 0 1 0 -2 0",
                    "M14 5a1 1 0 1 0 2 0a1 1 0 1 0 -2 0",
                    "M14 12a1 1 0 1 0 2 0a1 1 0 1 0 -2 0",
                    "M14 19a1 1 0 1 0 2 0a1 1 0 1 0 -2 0",
                ),
                mirror = false,
            ),
            "gesture" to PathSpec(
                listOf(
                    "M8 13v-8.5a1.5 1.5 0 0 1 3 0v7.5",
                    "M11 11.5v-2a1.5 1.5 0 0 1 3 0v2.5",
                    "M14 10.5a1.5 1.5 0 0 1 3 0v1.5",
                    "M17 11.5a1.5 1.5 0 0 1 3 0v4.5a6 6 0 0 1 -6 6h-2h.208a6 6 0 0 1 -5.012 -2.7l-.196 -.3c-.312 -.479 -1.407 -2.388 -3.286 -5.728a1.5 1.5 0 0 1 .536 -2.022a1.867 1.867 0 0 1 2.28 .28l1.47 1.47",
                    "M2.541 5.594a13.487 13.487 0 0 1 2.46 -1.427",
                    "M14 3.458c1.32 .354 2.558 .902 3.685 1.612",
                ),
                mirror = false,
            ),
            "grid_on" to PathSpec(
                listOf(
                    "M3 6h18",
                    "M3 12h18",
                    "M3 18h18",
                    "M6 3v18",
                    "M12 3v18",
                    "M18 3v18",
                ),
                mirror = false,
            ),
            "grid_view" to PathSpec(
                listOf(
                    "M4 5a1 1 0 0 1 1 -1h4a1 1 0 0 1 1 1v4a1 1 0 0 1 -1 1h-4a1 1 0 0 1 -1 -1l0 -4",
                    "M14 5a1 1 0 0 1 1 -1h4a1 1 0 0 1 1 1v4a1 1 0 0 1 -1 1h-4a1 1 0 0 1 -1 -1l0 -4",
                    "M4 15a1 1 0 0 1 1 -1h4a1 1 0 0 1 1 1v4a1 1 0 0 1 -1 1h-4a1 1 0 0 1 -1 -1l0 -4",
                    "M14 15a1 1 0 0 1 1 -1h4a1 1 0 0 1 1 1v4a1 1 0 0 1 -1 1h-4a1 1 0 0 1 -1 -1l0 -4",
                ),
                mirror = false,
            ),
            "highlight" to PathSpec(
                listOf(
                    "M3 19h4l10.5 -10.5a2.828 2.828 0 1 0 -4 -4l-10.5 10.5v4",
                    "M12.5 5.5l4 4",
                    "M4.5 13.5l4 4",
                    "M21 15v4h-8l4 -4l4 0",
                ),
                mirror = false,
            ),
            "horizontal_rule" to PathSpec(
                listOf(
                    "M5 12l14 0",
                ),
                mirror = false,
            ),
            "image" to PathSpec(
                listOf(
                    "M15 8h.01",
                    "M3 6a3 3 0 0 1 3 -3h12a3 3 0 0 1 3 3v12a3 3 0 0 1 -3 3h-12a3 3 0 0 1 -3 -3v-12",
                    "M3 16l5 -5c.928 -.893 2.072 -.893 3 0l5 5",
                    "M14 14l1 -1c.928 -.893 2.072 -.893 3 0l3 3",
                ),
                mirror = false,
            ),
            "info" to PathSpec(
                listOf(
                    "M3 12a9 9 0 1 0 18 0a9 9 0 0 0 -18 0",
                    "M12 9h.01",
                    "M11 12h1v4h1",
                ),
                mirror = false,
            ),
            "keyboard" to PathSpec(
                listOf(
                    "M2 8a2 2 0 0 1 2 -2h16a2 2 0 0 1 2 2v8a2 2 0 0 1 -2 2h-16a2 2 0 0 1 -2 -2l0 -8",
                    "M6 10l0 .01",
                    "M10 10l0 .01",
                    "M14 10l0 .01",
                    "M18 10l0 .01",
                    "M6 14l0 .01",
                    "M18 14l0 .01",
                    "M10 14l4 .01",
                ),
                mirror = false,
            ),
            "lightbulb" to PathSpec(
                listOf(
                    "M3 12h1m8 -9v1m8 8h1m-15.4 -6.4l.7 .7m12.1 -.7l-.7 .7",
                    "M9 16a5 5 0 1 1 6 0a3.5 3.5 0 0 0 -1 3a2 2 0 0 1 -4 0a3.5 3.5 0 0 0 -1 -3",
                    "M9.7 17l4.6 0",
                ),
                mirror = false,
            ),
            "account_balance" to PathSpec(
                listOf(
                    "M3 21l18 0",
                    "M3 10l18 0",
                    "M5 6l7 -3l7 3",
                    "M4 10l0 11",
                    "M20 10l0 11",
                    "M8 14l0 3",
                    "M12 14l0 3",
                    "M16 14l0 3",
                ),
                mirror = false,
            ),
            "account_balance_wallet" to PathSpec(
                listOf(
                    "M17 8v-3a1 1 0 0 0 -1 -1h-10a2 2 0 0 0 0 4h12a1 1 0 0 1 1 1v3m0 4v3a1 1 0 0 1 -1 1h-12a2 2 0 0 1 -2 -2v-12",
                    "M20 12v4h-4a2 2 0 0 1 0 -4h4",
                ),
                mirror = false,
            ),
            "attach_money" to PathSpec(
                listOf(
                    "M16.7 8a3 3 0 0 0 -2.7 -2h-4a3 3 0 0 0 0 6h4a3 3 0 0 1 0 6h-4a3 3 0 0 1 -2.7 -2",
                    "M12 3v3m0 12v3",
                ),
                mirror = false,
            ),
            "currency_exchange" to PathSpec(
                listOf(
                    "M7 10h14l-4 -4",
                    "M17 14h-14l4 4",
                ),
                mirror = false,
            ),
            "directions_bus" to PathSpec(
                listOf(
                    "M4 17a2 2 0 1 0 4 0a2 2 0 1 0 -4 0",
                    "M16 17a2 2 0 1 0 4 0a2 2 0 1 0 -4 0",
                    "M4 17h-2v-11a1 1 0 0 1 1 -1h14a5 7 0 0 1 5 7v5h-2m-4 0h-8",
                    "M16 5l1.5 7l4.5 0",
                    "M2 10l15 0",
                    "M7 5l0 5",
                    "M12 5l0 5",
                ),
                mirror = false,
            ),
            "local_atm" to PathSpec(
                listOf(
                    "M9 12a3 3 0 1 0 6 0a3 3 0 0 0 -6 0",
                    "M3 8a2 2 0 0 1 2 -2h14a2 2 0 0 1 2 2v8a2 2 0 0 1 -2 2h-14a2 2 0 0 1 -2 -2l0 -8",
                    "M18 12h.01",
                    "M6 12h.01",
                ),
                mirror = false,
            ),
            "local_hospital" to PathSpec(
                listOf(
                    "M13 3a1 1 0 0 1 1 1v4.535l3.928 -2.267a1 1 0 0 1 1.366 .366l1 1.732a1 1 0 0 1 -.366 1.366l-3.927 2.268l3.927 2.269a1 1 0 0 1 .366 1.366l-1 1.732a1 1 0 0 1 -1.366 .366l-3.928 -2.269v4.536a1 1 0 0 1 -1 1h-2a1 1 0 0 1 -1 -1v-4.536l-3.928 2.268a1 1 0 0 1 -1.366 -.366l-1 -1.732a1 1 0 0 1 .366 -1.366l3.927 -2.268l-3.927 -2.268a1 1 0 0 1 -.366 -1.366l1 -1.732a1 1 0 0 1 1.366 -.366l3.928 2.267v-4.535a1 1 0 0 1 1 -1h2",
                ),
                mirror = false,
            ),
            "payments" to PathSpec(
                listOf(
                    "M7 15h-3a1 1 0 0 1 -1 -1v-8a1 1 0 0 1 1 -1h12a1 1 0 0 1 1 1v3",
                    "M7 10a1 1 0 0 1 1 -1h12a1 1 0 0 1 1 1v8a1 1 0 0 1 -1 1h-12a1 1 0 0 1 -1 -1l0 -8",
                    "M12 14a2 2 0 1 0 4 0a2 2 0 0 0 -4 0",
                ),
                mirror = false,
            ),
            "receipt_long" to PathSpec(
                listOf(
                    "M5 21v-16a2 2 0 0 1 2 -2h10a2 2 0 0 1 2 2v16l-3 -2l-2 2l-2 -2l-2 2l-2 -2l-3 2m4 -14h6m-6 4h6m-2 4h2",
                ),
                mirror = true,
            ),
            "redeem" to PathSpec(
                listOf(
                    "M3 9a1 1 0 0 1 1 -1h16a1 1 0 0 1 1 1v2a1 1 0 0 1 -1 1h-16a1 1 0 0 1 -1 -1l0 -2",
                    "M12 8l0 13",
                    "M19 12v7a2 2 0 0 1 -2 2h-10a2 2 0 0 1 -2 -2v-7",
                    "M7.5 8a2.5 2.5 0 0 1 0 -5a4.8 8 0 0 1 4.5 5a4.8 8 0 0 1 4.5 -5a2.5 2.5 0 0 1 0 5",
                ),
                mirror = false,
            ),
            "request_quote" to PathSpec(
                listOf(
                    "M14 3v4a1 1 0 0 0 1 1h4",
                    "M17 21h-10a2 2 0 0 1 -2 -2v-14a2 2 0 0 1 2 -2h7l5 5v11a2 2 0 0 1 -2 2",
                    "M9 7l1 0",
                    "M9 13l6 0",
                    "M13 17l2 0",
                ),
                mirror = false,
            ),
            "restaurant" to PathSpec(
                listOf(
                    "M4 11h16a1 1 0 0 1 1 1v.5c0 1.5 -2.517 5.573 -4 6.5v1a1 1 0 0 1 -1 1h-8a1 1 0 0 1 -1 -1v-1c-1.687 -1.054 -4 -5 -4 -6.5v-.5a1 1 0 0 1 1 -1",
                    "M12 4a2.4 2.4 0 0 0 -1 2a2.4 2.4 0 0 0 1 2",
                    "M16 4a2.4 2.4 0 0 0 -1 2a2.4 2.4 0 0 0 1 2",
                    "M8 4a2.4 2.4 0 0 0 -1 2a2.4 2.4 0 0 0 1 2",
                ),
                mirror = false,
            ),
            "savings" to PathSpec(
                listOf(
                    "M15 11v.01",
                    "M5.173 8.378a3 3 0 1 1 4.656 -1.377",
                    "M16 4v3.803a6.019 6.019 0 0 1 2.658 3.197h1.341a1 1 0 0 1 1 1v2a1 1 0 0 1 -1 1h-1.342c-.336 .95 -.907 1.8 -1.658 2.473v2.027a1.5 1.5 0 0 1 -3 0v-.583a6.04 6.04 0 0 1 -1 .083h-4a6.04 6.04 0 0 1 -1 -.083v.583a1.5 1.5 0 0 1 -3 0v-2l0 -.027a6 6 0 0 1 4 -10.473h2.5l4.5 -3",
                ),
                mirror = false,
            ),
            "school" to PathSpec(
                listOf(
                    "M22 9l-10 -4l-10 4l10 4l10 -4v6",
                    "M6 10.6v5.4a6 3 0 0 0 12 0v-5.4",
                ),
                mirror = false,
            ),
            "shopping_bag" to PathSpec(
                listOf(
                    "M6.331 8h11.339a2 2 0 0 1 1.977 2.304l-1.255 8.152a3 3 0 0 1 -2.966 2.544h-6.852a3 3 0 0 1 -2.965 -2.544l-1.255 -8.152a2 2 0 0 1 1.977 -2.304",
                    "M9 11v-5a3 3 0 0 1 6 0v5",
                ),
                mirror = false,
            ),
            "sports_esports" to PathSpec(
                listOf(
                    "M2 8a2 2 0 0 1 2 -2h16a2 2 0 0 1 2 2v8a2 2 0 0 1 -2 2h-16a2 2 0 0 1 -2 -2l0 -8",
                    "M6 12h4m-2 -2v4",
                    "M15 11l0 .01",
                    "M18 13l0 .01",
                ),
                mirror = false,
            ),
            "palette" to PathSpec(
                listOf(
                    "M12 21a9 9 0 0 1 0 -18c4.97 0 9 3.582 9 8c0 1.06 -.474 2.078 -1.318 2.828c-.844 .75 -1.989 1.172 -3.182 1.172h-2.5a2 2 0 0 0 -1 3.75a1.3 1.3 0 0 1 -1 2.25",
                    "M7.5 10.5a1 1 0 1 0 2 0a1 1 0 1 0 -2 0",
                    "M11.5 7.5a1 1 0 1 0 2 0a1 1 0 1 0 -2 0",
                    "M15.5 10.5a1 1 0 1 0 2 0a1 1 0 1 0 -2 0",
                ),
                mirror = false,
            ),
            "person" to PathSpec(
                listOf(
                    "M8 7a4 4 0 1 0 8 0a4 4 0 0 0 -8 0",
                    "M6 21v-2a4 4 0 0 1 4 -4h4a4 4 0 0 1 4 4v2",
                ),
                mirror = false,
            ),
            "qr_code" to PathSpec(
                listOf(
                    "M4 5a1 1 0 0 1 1 -1h4a1 1 0 0 1 1 1v4a1 1 0 0 1 -1 1h-4a1 1 0 0 1 -1 -1l0 -4",
                    "M7 17l0 .01",
                    "M14 5a1 1 0 0 1 1 -1h4a1 1 0 0 1 1 1v4a1 1 0 0 1 -1 1h-4a1 1 0 0 1 -1 -1l0 -4",
                    "M7 7l0 .01",
                    "M4 15a1 1 0 0 1 1 -1h4a1 1 0 0 1 1 1v4a1 1 0 0 1 -1 1h-4a1 1 0 0 1 -1 -1l0 -4",
                    "M17 7l0 .01",
                    "M14 14l3 0",
                    "M20 14l0 .01",
                    "M14 14l0 3",
                    "M14 20l3 0",
                    "M17 17l3 0",
                    "M20 17l0 3",
                ),
                mirror = false,
            ),
            "rectangle" to PathSpec(
                listOf(
                    "M3 7a2 2 0 0 1 2 -2h14a2 2 0 0 1 2 2v10a2 2 0 0 1 -2 2h-14a2 2 0 0 1 -2 -2v-10",
                ),
                mirror = false,
            ),
            "repeat" to PathSpec(
                listOf(
                    "M4 12v-3a3 3 0 0 1 3 -3h13m-3 -3l3 3l-3 3",
                    "M20 12v3a3 3 0 0 1 -3 3h-13m3 3l-3 -3l3 -3",
                ),
                mirror = false,
            ),
            "screen_lock_portrait" to PathSpec(
                listOf(
                    "M5 13a2 2 0 0 1 2 -2h10a2 2 0 0 1 2 2v6a2 2 0 0 1 -2 2h-10a2 2 0 0 1 -2 -2v-6",
                    "M11 16a1 1 0 1 0 2 0a1 1 0 0 0 -2 0",
                    "M8 11v-4a4 4 0 1 1 8 0v4",
                ),
                mirror = false,
            ),
            "screen_rotation" to PathSpec(
                listOf(
                    "M4.05 11a8 8 0 1 1 .5 4m-.5 5v-5h5",
                ),
                mirror = false,
            ),
            "screenshot" to PathSpec(
                listOf(
                    "M5 7h1a2 2 0 0 0 2 -2a1 1 0 0 1 1 -1h6a1 1 0 0 1 1 1a2 2 0 0 0 2 2h1a2 2 0 0 1 2 2v9a2 2 0 0 1 -2 2h-14a2 2 0 0 1 -2 -2v-9a2 2 0 0 1 2 -2",
                    "M9 13a3 3 0 1 0 6 0a3 3 0 0 0 -6 0",
                ),
                mirror = false,
            ),
            "settings" to PathSpec(
                listOf(
                    "M10.325 4.317c.426 -1.756 2.924 -1.756 3.35 0a1.724 1.724 0 0 0 2.573 1.066c1.543 -.94 3.31 .826 2.37 2.37a1.724 1.724 0 0 0 1.065 2.572c1.756 .426 1.756 2.924 0 3.35a1.724 1.724 0 0 0 -1.066 2.573c.94 1.543 -.826 3.31 -2.37 2.37a1.724 1.724 0 0 0 -2.572 1.065c-.426 1.756 -2.924 1.756 -3.35 0a1.724 1.724 0 0 0 -2.573 -1.066c-1.543 .94 -3.31 -.826 -2.37 -2.37a1.724 1.724 0 0 0 -1.065 -2.572c-1.756 -.426 -1.756 -2.924 0 -3.35a1.724 1.724 0 0 0 1.066 -2.573c-.94 -1.543 .826 -3.31 2.37 -2.37c1 .608 2.296 .07 2.572 -1.065",
                    "M9 12a3 3 0 1 0 6 0a3 3 0 0 0 -6 0",
                ),
                mirror = false,
            ),
            "shield" to PathSpec(
                listOf(
                    "M12 3a12 12 0 0 0 8.5 3a12 12 0 0 1 -8.5 15a12 12 0 0 1 -8.5 -15a12 12 0 0 0 8.5 -3",
                ),
                mirror = false,
            ),
            "shuffle" to PathSpec(
                listOf(
                    "M18 4l3 3l-3 3",
                    "M18 20l3 -3l-3 -3",
                    "M3 7h3a5 5 0 0 1 5 5a5 5 0 0 0 5 5h5",
                    "M21 7h-5a4.978 4.978 0 0 0 -3 1m-4 8a4.984 4.984 0 0 1 -3 1h-3",
                ),
                mirror = false,
            ),
            "speed" to PathSpec(
                listOf(
                    "M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0",
                    "M11 12a1 1 0 1 0 2 0a1 1 0 1 0 -2 0",
                    "M13.41 10.59l2.59 -2.59",
                    "M7 12a5 5 0 0 1 5 -5",
                ),
                mirror = false,
            ),
            "star" to PathSpec(
                listOf(
                    "M12 17.75l-6.172 3.245l1.179 -6.873l-5 -4.867l6.9 -1l3.086 -6.253l3.086 6.253l6.9 1l-5 4.867l1.179 6.873l-6.158 -3.245",
                ),
                mirror = false,
            ),
            "star_border" to PathSpec(
                listOf(
                    "M12 17.75l-6.172 3.245l1.179 -6.873l-5 -4.867l6.9 -1l3.086 -6.253l3.086 6.253l6.9 1l-5 4.867l1.179 6.873l-6.158 -3.245",
                ),
                mirror = false,
            ),
            "straighten" to PathSpec(
                listOf(
                    "M5 4h14a1 1 0 0 1 1 1v5a1 1 0 0 1 -1 1h-7a1 1 0 0 0 -1 1v7a1 1 0 0 1 -1 1h-5a1 1 0 0 1 -1 -1v-14a1 1 0 0 1 1 -1",
                    "M4 8l2 0",
                    "M4 12l3 0",
                    "M4 16l2 0",
                    "M8 4l0 2",
                    "M12 4l0 3",
                    "M16 4l0 2",
                ),
                mirror = false,
            ),
            "swipe" to PathSpec(
                listOf(
                    "M7.904 17.563a1.2 1.2 0 0 0 2.228 .308l2.09 -3.093l4.907 4.907a1.067 1.067 0 0 0 1.509 0l1.047 -1.047a1.067 1.067 0 0 0 0 -1.509l-4.907 -4.907l3.113 -2.09a1.2 1.2 0 0 0 -.309 -2.228l-13.582 -3.904l3.904 13.563",
                ),
                mirror = false,
            ),
            "terminal" to PathSpec(
                listOf(
                    "M5 7l5 5l-5 5",
                    "M12 19l7 0",
                ),
                mirror = false,
            ),
            "text_fields" to PathSpec(
                listOf(
                    "M4 20l3 0",
                    "M14 20l7 0",
                    "M6.9 15l6.9 0",
                    "M10.2 6.3l5.8 13.7",
                    "M5 20l6 -16l2 0l7 16",
                ),
                mirror = false,
            ),
            "timer" to PathSpec(
                listOf(
                    "M5 13a7 7 0 1 0 14 0a7 7 0 0 0 -14 0",
                    "M14.5 10.5l-2.5 2.5",
                    "M17 8l1 -1",
                    "M14 3h-4",
                ),
                mirror = false,
            ),
            "today" to PathSpec(
                listOf(
                    "M4 7a2 2 0 0 1 2 -2h12a2 2 0 0 1 2 2v12a2 2 0 0 1 -2 2h-12a2 2 0 0 1 -2 -2v-12",
                    "M16 3v4",
                    "M8 3v4",
                    "M4 11h16",
                ),
                mirror = false,
            ),
            "touch_app" to PathSpec(
                listOf(
                    "M7.904 17.563a1.2 1.2 0 0 0 2.228 .308l2.09 -3.093l4.907 4.907a1.067 1.067 0 0 0 1.509 0l1.047 -1.047a1.067 1.067 0 0 0 0 -1.509l-4.907 -4.907l3.113 -2.09a1.2 1.2 0 0 0 -.309 -2.228l-13.582 -3.904l3.904 13.563",
                ),
                mirror = false,
            ),
            "tune" to PathSpec(
                listOf(
                    "M4 10a2 2 0 1 0 4 0a2 2 0 0 0 -4 0",
                    "M6 4v4",
                    "M6 12v8",
                    "M10 16a2 2 0 1 0 4 0a2 2 0 0 0 -4 0",
                    "M12 4v10",
                    "M12 18v2",
                    "M16 7a2 2 0 1 0 4 0a2 2 0 0 0 -4 0",
                    "M18 4v1",
                    "M18 9v11",
                ),
                mirror = false,
            ),
            "verified_user" to PathSpec(
                listOf(
                    "M5 7.2a2.2 2.2 0 0 1 2.2 -2.2h1a2.2 2.2 0 0 0 1.55 -.64l.7 -.7a2.2 2.2 0 0 1 3.12 0l.7 .7c.412 .41 .97 .64 1.55 .64h1a2.2 2.2 0 0 1 2.2 2.2v1c0 .58 .23 1.138 .64 1.55l.7 .7a2.2 2.2 0 0 1 0 3.12l-.7 .7a2.2 2.2 0 0 0 -.64 1.55v1a2.2 2.2 0 0 1 -2.2 2.2h-1a2.2 2.2 0 0 0 -1.55 .64l-.7 .7a2.2 2.2 0 0 1 -3.12 0l-.7 -.7a2.2 2.2 0 0 0 -1.55 -.64h-1a2.2 2.2 0 0 1 -2.2 -2.2v-1a2.2 2.2 0 0 0 -.64 -1.55l-.7 -.7a2.2 2.2 0 0 1 0 -3.12l.7 -.7a2.2 2.2 0 0 0 .64 -1.55v-1",
                    "M9 12l2 2l4 -4",
                ),
                mirror = false,
            ),
            "widgets" to PathSpec(
                listOf(
                    "M5 4h4a1 1 0 0 1 1 1v6a1 1 0 0 1 -1 1h-4a1 1 0 0 1 -1 -1v-6a1 1 0 0 1 1 -1",
                    "M5 16h4a1 1 0 0 1 1 1v2a1 1 0 0 1 -1 1h-4a1 1 0 0 1 -1 -1v-2a1 1 0 0 1 1 -1",
                    "M15 12h4a1 1 0 0 1 1 1v6a1 1 0 0 1 -1 1h-4a1 1 0 0 1 -1 -1v-6a1 1 0 0 1 1 -1",
                    "M15 4h4a1 1 0 0 1 1 1v2a1 1 0 0 1 -1 1h-4a1 1 0 0 1 -1 -1v-2a1 1 0 0 1 1 -1",
                ),
                mirror = false,
            ),
            "window" to PathSpec(
                listOf(
                    "M3 7a2 2 0 0 1 2 -2h14a2 2 0 0 1 2 2v10a2 2 0 0 1 -2 2h-14a2 2 0 0 1 -2 -2v-10",
                    "M6 8h.01",
                    "M9 8h.01",
                ),
                mirror = false,
            ),
            "arrow_back" to PathSpec(
                listOf(
                    "M5 12l14 0",
                    "M5 12l6 6",
                    "M5 12l6 -6",
                ),
                mirror = true,
            ),
            "arrow_downward" to PathSpec(
                listOf(
                    "M12 5l0 14",
                    "M18 13l-6 6",
                    "M6 13l6 6",
                ),
                mirror = false,
            ),
            "arrow_forward" to PathSpec(
                listOf(
                    "M5 12l14 0",
                    "M13 18l6 -6",
                    "M13 6l6 6",
                ),
                mirror = true,
            ),
            "arrow_outward" to PathSpec(
                listOf(
                    "M17 7l-10 10",
                    "M8 7l9 0l0 9",
                ),
                mirror = false,
            ),
            "arrow_upward" to PathSpec(
                listOf(
                    "M12 5l0 14",
                    "M18 11l-6 -6",
                    "M6 11l6 -6",
                ),
                mirror = false,
            ),
            "chevron_right" to PathSpec(
                listOf(
                    "M9 6l6 6l-6 6",
                ),
                mirror = true,
            ),
            "compare_arrows" to PathSpec(
                listOf(
                    "M21 17l-18 0",
                    "M6 10l-3 -3l3 -3",
                    "M3 7l18 0",
                    "M18 20l3 -3l-3 -3",
                ),
                mirror = false,
            ),
            "expand_less" to PathSpec(
                listOf(
                    "M6 15l6 -6l6 6",
                ),
                mirror = false,
            ),
            "expand_more" to PathSpec(
                listOf(
                    "M6 9l6 6l6 -6",
                ),
                mirror = false,
            ),
            "home" to PathSpec(
                listOf(
                    "M5 12l-2 0l9 -9l9 9l-2 0",
                    "M5 12v7a2 2 0 0 0 2 2h10a2 2 0 0 0 2 -2v-7",
                    "M9 21v-6a2 2 0 0 1 2 -2h2a2 2 0 0 1 2 2v6",
                ),
                mirror = false,
            ),
            "swap_horiz" to PathSpec(
                listOf(
                    "M7 10h14l-4 -4",
                    "M17 14h-14l4 4",
                ),
                mirror = false,
            ),
            "data_object" to PathSpec(
                listOf(
                    "M7 4a2 2 0 0 0 -2 2v3a2 3 0 0 1 -2 3a2 3 0 0 1 2 3v3a2 2 0 0 0 2 2",
                    "M17 4a2 2 0 0 1 2 2v3a2 3 0 0 0 2 3a2 3 0 0 0 -2 3v3a2 2 0 0 1 -2 2",
                ),
                mirror = false,
            ),
            "format_bold" to PathSpec(
                listOf(
                    "M7 5h6a3.5 3.5 0 0 1 0 7h-6l0 -7",
                    "M13 12h1a3.5 3.5 0 0 1 0 7h-7v-7",
                ),
                mirror = false,
            ),
            "format_italic" to PathSpec(
                listOf(
                    "M11 5l6 0",
                    "M7 19l6 0",
                    "M14 5l-4 14",
                ),
                mirror = false,
            ),
            "format_quote" to PathSpec(
                listOf(
                    "M10 11h-4a1 1 0 0 1 -1 -1v-3a1 1 0 0 1 1 -1h3a1 1 0 0 1 1 1v6c0 2.667 -1.333 4.333 -4 5",
                    "M19 11h-4a1 1 0 0 1 -1 -1v-3a1 1 0 0 1 1 -1h3a1 1 0 0 1 1 1v6c0 2.667 -1.333 4.333 -4 5",
                ),
                mirror = false,
            ),
            "format_strikethrough" to PathSpec(
                listOf(
                    "M5 12l14 0",
                    "M16 6.5a4 2 0 0 0 -4 -1.5h-1a3.5 3.5 0 0 0 0 7h2a3.5 3.5 0 0 1 0 7h-1.5a4 2 0 0 1 -4 -1.5",
                ),
                mirror = false,
            ),
            "check" to PathSpec(
                listOf(
                    "M5 12l5 5l10 -10",
                ),
                mirror = false,
            ),
            "check_circle" to PathSpec(
                listOf(
                    "M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0",
                    "M9 12l2 2l4 -4",
                ),
                mirror = false,
            ),
            "checklist" to PathSpec(
                listOf(
                    "M3.5 5.5l1.5 1.5l2.5 -2.5",
                    "M3.5 11.5l1.5 1.5l2.5 -2.5",
                    "M3.5 17.5l1.5 1.5l2.5 -2.5",
                    "M11 6l9 0",
                    "M11 12l9 0",
                    "M11 18l9 0",
                ),
                mirror = false,
            ),
            "close" to PathSpec(
                listOf(
                    "M18 6l-12 12",
                    "M6 6l12 12",
                ),
                mirror = false,
            ),
            "clear_all" to PathSpec(
                listOf(
                    "M13 5h8",
                    "M13 9h5",
                    "M13 15h8",
                    "M13 19h5",
                    "M3 5a1 1 0 0 1 1 -1h4a1 1 0 0 1 1 1v4a1 1 0 0 1 -1 1h-4a1 1 0 0 1 -1 -1l0 -4",
                    "M3 15a1 1 0 0 1 1 -1h4a1 1 0 0 1 1 1v4a1 1 0 0 1 -1 1h-4a1 1 0 0 1 -1 -1l0 -4",
                ),
                mirror = false,
            ),
            "content_copy" to PathSpec(
                listOf(
                    "M7 9.667a2.667 2.667 0 0 1 2.667 -2.667h8.666a2.667 2.667 0 0 1 2.667 2.667v8.666a2.667 2.667 0 0 1 -2.667 2.667h-8.666a2.667 2.667 0 0 1 -2.667 -2.667l0 -8.666",
                    "M4.012 16.737a2.005 2.005 0 0 1 -1.012 -1.737v-10c0 -1.1 .9 -2 2 -2h10c.75 0 1.158 .385 1.5 1",
                ),
                mirror = false,
            ),
            "content_paste" to PathSpec(
                listOf(
                    "M9 5h-2a2 2 0 0 0 -2 2v12a2 2 0 0 0 2 2h10a2 2 0 0 0 2 -2v-12a2 2 0 0 0 -2 -2h-2",
                    "M9 5a2 2 0 0 1 2 -2h2a2 2 0 0 1 2 2a2 2 0 0 1 -2 2h-2a2 2 0 0 1 -2 -2",
                ),
                mirror = false,
            ),
            "delete" to PathSpec(
                listOf(
                    "M4 7l16 0",
                    "M10 11l0 6",
                    "M14 11l0 6",
                    "M5 7l1 12a2 2 0 0 0 2 2h8a2 2 0 0 0 2 -2l1 -12",
                    "M9 7v-3a1 1 0 0 1 1 -1h4a1 1 0 0 1 1 1v3",
                ),
                mirror = false,
            ),
            "do_not_disturb_on" to PathSpec(
                listOf(
                    "M9.346 5.353c.21 -.129 .428 -.246 .654 -.353a2 2 0 1 1 4 0a7 7 0 0 1 4 6v3m-1 3h-13a4 4 0 0 0 2 -3v-3a6.996 6.996 0 0 1 1.273 -3.707",
                    "M9 17v1a3 3 0 0 0 6 0v-1",
                    "M3 3l18 18",
                ),
                mirror = false,
            ),
            "edit" to PathSpec(
                listOf(
                    "M4 20h4l10.5 -10.5a2.828 2.828 0 1 0 -4 -4l-10.5 10.5v4",
                    "M13.5 6.5l4 4",
                ),
                mirror = false,
            ),
            "favorite_border" to PathSpec(
                listOf(
                    "M19.5 12.572l-7.5 7.428l-7.5 -7.428a5 5 0 1 1 7.5 -6.566a5 5 0 1 1 7.5 6.572",
                ),
                mirror = false,
            ),
            "file_download" to PathSpec(
                listOf(
                    "M14 3v4a1 1 0 0 0 1 1h4",
                    "M17 21h-10a2 2 0 0 1 -2 -2v-14a2 2 0 0 1 2 -2h7l5 5v11a2 2 0 0 1 -2 2",
                    "M12 17v-6",
                    "M9.5 14.5l2.5 2.5l2.5 -2.5",
                ),
                mirror = false,
            ),
            "file_open" to PathSpec(
                listOf(
                    "M5 19l2.757 -7.351a1 1 0 0 1 .936 -.649h12.307a1 1 0 0 1 .986 1.164l-.996 5.211a2 2 0 0 1 -1.964 1.625h-14.026a2 2 0 0 1 -2 -2v-11a2 2 0 0 1 2 -2h4l3 3h7a2 2 0 0 1 2 2v2",
                ),
                mirror = false,
            ),
            "filter_9_plus" to PathSpec(
                listOf(
                    "M4 4h16v2.172a2 2 0 0 1 -.586 1.414l-4.414 4.414v7l-6 2v-8.5l-4.48 -4.928a2 2 0 0 1 -.52 -1.345v-2.227",
                ),
                mirror = false,
            ),
            "fit_screen" to PathSpec(
                listOf(
                    "M16 4l4 0l0 4",
                    "M14 10l6 -6",
                    "M8 20l-4 0l0 -4",
                    "M4 20l6 -6",
                    "M16 20l4 0l0 -4",
                    "M14 14l6 6",
                    "M8 4l-4 0l0 4",
                    "M4 4l6 6",
                ),
                mirror = false,
            ),
            "flip_to_front" to PathSpec(
                listOf(
                    "M8 6a2 2 0 0 1 2 -2h8a2 2 0 0 1 2 2v8a2 2 0 0 1 -2 2h-8a2 2 0 0 1 -2 -2l0 -8",
                    "M16 16v2a2 2 0 0 1 -2 2h-8a2 2 0 0 1 -2 -2v-8a2 2 0 0 1 2 -2h2",
                ),
                mirror = false,
            ),
            "format_color_fill" to PathSpec(
                listOf(
                    "M13.58 13.79c.27 .68 .42 1.43 .42 2.21c0 1.77 -.77 3.37 -2 4.46a5.93 5.93 0 0 1 -4 1.54c-3.31 0 -6 -2.69 -6 -6c0 -2.76 1.88 -5.1 4.42 -5.79",
                    "M17.58 10.21c2.54 .69 4.42 3.03 4.42 5.79c0 3.31 -2.69 6 -6 6a5.93 5.93 0 0 1 -4 -1.54",
                    "M6 8a6 6 0 1 0 12 0a6 6 0 1 0 -12 0",
                ),
                mirror = false,
            ),
            "format_list_bulleted" to PathSpec(
                listOf(
                    "M9 6l11 0",
                    "M9 12l11 0",
                    "M9 18l11 0",
                    "M5 6l0 .01",
                    "M5 12l0 .01",
                    "M5 18l0 .01",
                ),
                mirror = true,
            ),
            "history" to PathSpec(
                listOf(
                    "M12 8l0 4l2 2",
                    "M3.05 11a9 9 0 1 1 .5 4m-.5 5v-5h5",
                ),
                mirror = false,
            ),
            "layers" to PathSpec(
                listOf(
                    "M12 4l-8 4l8 4l8 -4l-8 -4",
                    "M4 12l8 4l8 -4",
                    "M4 16l8 4l8 -4",
                ),
                mirror = false,
            ),
            "layers_clear" to PathSpec(
                listOf(
                    "M8 6a2 2 0 0 1 2 -2h8a2 2 0 0 1 2 2v8a2 2 0 0 1 -2 2h-8a2 2 0 0 1 -2 -2l0 -8",
                    "M16 16v2a2 2 0 0 1 -2 2h-8a2 2 0 0 1 -2 -2v-8a2 2 0 0 1 2 -2h2",
                ),
                mirror = false,
            ),
            "library_books" to PathSpec(
                listOf(
                    "M7 5.667a2.667 2.667 0 0 1 2.667 -2.667h8.666a2.667 2.667 0 0 1 2.667 2.667v8.666a2.667 2.667 0 0 1 -2.667 2.667h-8.666a2.667 2.667 0 0 1 -2.667 -2.667l0 -8.666",
                    "M4.012 7.26a2.005 2.005 0 0 0 -1.012 1.737v10c0 1.1 .9 2 2 2h10c.75 0 1.158 -.385 1.5 -1",
                    "M11 7h5",
                    "M11 10h6",
                    "M11 13h3",
                ),
                mirror = true,
            ),
            "link" to PathSpec(
                listOf(
                    "M9 15l6 -6",
                    "M11 6l.463 -.536a5 5 0 0 1 7.071 7.072l-.534 .464",
                    "M13 18l-.397 .534a5.068 5.068 0 0 1 -7.127 0a4.972 4.972 0 0 1 0 -7.071l.524 -.463",
                ),
                mirror = false,
            ),
            "list" to PathSpec(
                listOf(
                    "M9 6l11 0",
                    "M9 12l11 0",
                    "M9 18l11 0",
                    "M5 6l0 .01",
                    "M5 12l0 .01",
                    "M5 18l0 .01",
                ),
                mirror = true,
            ),
            "lock" to PathSpec(
                listOf(
                    "M5 13a2 2 0 0 1 2 -2h10a2 2 0 0 1 2 2v6a2 2 0 0 1 -2 2h-10a2 2 0 0 1 -2 -2v-6",
                    "M11 16a1 1 0 1 0 2 0a1 1 0 0 0 -2 0",
                    "M8 11v-4a4 4 0 1 1 8 0v4",
                ),
                mirror = false,
            ),
            "lock_open" to PathSpec(
                listOf(
                    "M5 13a2 2 0 0 1 2 -2h10a2 2 0 0 1 2 2v6a2 2 0 0 1 -2 2h-10a2 2 0 0 1 -2 -2l0 -6",
                    "M11 16a1 1 0 1 0 2 0a1 1 0 1 0 -2 0",
                    "M8 11v-5a4 4 0 0 1 8 0",
                ),
                mirror = false,
            ),
            "menu" to PathSpec(
                listOf(
                    "M4 8l16 0",
                    "M4 16l16 0",
                ),
                mirror = false,
            ),
            "more_horiz" to PathSpec(
                listOf(
                    "M4 12a1 1 0 1 0 2 0a1 1 0 1 0 -2 0",
                    "M11 12a1 1 0 1 0 2 0a1 1 0 1 0 -2 0",
                    "M18 12a1 1 0 1 0 2 0a1 1 0 1 0 -2 0",
                ),
                mirror = false,
            ),
            "more_vert" to PathSpec(
                listOf(
                    "M11 12a1 1 0 1 0 2 0a1 1 0 1 0 -2 0",
                    "M11 19a1 1 0 1 0 2 0a1 1 0 1 0 -2 0",
                    "M11 5a1 1 0 1 0 2 0a1 1 0 1 0 -2 0",
                ),
                mirror = false,
            ),
            "open_in_full" to PathSpec(
                listOf(
                    "M16 4l4 0l0 4",
                    "M14 10l6 -6",
                    "M8 20l-4 0l0 -4",
                    "M4 20l6 -6",
                    "M16 20l4 0l0 -4",
                    "M14 14l6 6",
                    "M8 4l-4 0l0 4",
                    "M4 4l6 6",
                ),
                mirror = false,
            ),
            "open_in_new" to PathSpec(
                listOf(
                    "M12 6h-6a2 2 0 0 0 -2 2v10a2 2 0 0 0 2 2h10a2 2 0 0 0 2 -2v-6",
                    "M11 13l9 -9",
                    "M15 4h5v5",
                ),
                mirror = true,
            ),
            "open_with" to PathSpec(
                listOf(
                    "M18 9l3 3l-3 3",
                    "M15 12h6",
                    "M6 9l-3 3l3 3",
                    "M3 12h6",
                    "M9 18l3 3l3 -3",
                    "M12 15v6",
                    "M15 6l-3 -3l-3 3",
                    "M12 3v6",
                ),
                mirror = false,
            ),
            "push_pin" to PathSpec(
                listOf(
                    "M9 4v6l-2 4v2h10v-2l-2 -4v-6",
                    "M12 16l0 5",
                    "M8 4l8 0",
                ),
                mirror = false,
            ),
            "radio_button_checked" to PathSpec(
                listOf(
                    "M11 12a1 1 0 1 0 2 0a1 1 0 1 0 -2 0",
                    "M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0",
                ),
                mirror = false,
            ),
            "radio_button_unchecked" to PathSpec(
                listOf(
                    "M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0",
                ),
                mirror = false,
            ),
            "redo" to PathSpec(
                listOf(
                    "M9 14l-4 -4l4 -4",
                    "M5 10h11a4 4 0 1 1 0 8h-1",
                ),
                mirror = true,
            ),
            "refresh" to PathSpec(
                listOf(
                    "M20 11a8.1 8.1 0 0 0 -15.5 -2m-.5 -4v4h4",
                    "M4 13a8.1 8.1 0 0 0 15.5 2m.5 4v-4h-4",
                ),
                mirror = false,
            ),
            "remove" to PathSpec(
                listOf(
                    "M5 12l14 0",
                ),
                mirror = false,
            ),
            "restart_alt" to PathSpec(
                listOf(
                    "M19.95 11a8 8 0 1 0 -.5 4m.5 5v-5h-5",
                ),
                mirror = false,
            ),
            "restore" to PathSpec(
                listOf(
                    "M12 8l0 4l2 2",
                    "M3.05 11a9 9 0 1 1 .5 4m-.5 5v-5h5",
                ),
                mirror = false,
            ),
            "save" to PathSpec(
                listOf(
                    "M6 4h10l4 4v10a2 2 0 0 1 -2 2h-12a2 2 0 0 1 -2 -2v-12a2 2 0 0 1 2 -2",
                    "M10 14a2 2 0 1 0 4 0a2 2 0 1 0 -4 0",
                    "M14 4l0 4l-6 0l0 -4",
                ),
                mirror = false,
            ),
            "save_alt" to PathSpec(
                listOf(
                    "M4 17v2a2 2 0 0 0 2 2h12a2 2 0 0 0 2 -2v-2",
                    "M7 11l5 5l5 -5",
                    "M12 4l0 12",
                ),
                mirror = false,
            ),
            "search" to PathSpec(
                listOf(
                    "M3 10a7 7 0 1 0 14 0a7 7 0 1 0 -14 0",
                    "M21 21l-6 -6",
                ),
                mirror = false,
            ),
            "search_off" to PathSpec(
                listOf(
                    "M5.039 5.062a7 7 0 0 0 9.91 9.89m1.584 -2.434a7 7 0 0 0 -9.038 -9.057",
                    "M3 3l18 18",
                ),
                mirror = false,
            ),
            "select_all" to PathSpec(
                listOf(
                    "M8 9a1 1 0 0 1 1 -1h6a1 1 0 0 1 1 1v6a1 1 0 0 1 -1 1h-6a1 1 0 0 1 -1 -1l0 -6",
                    "M12 20v.01",
                    "M16 20v.01",
                    "M8 20v.01",
                    "M4 20v.01",
                    "M4 16v.01",
                    "M4 12v.01",
                    "M4 8v.01",
                    "M4 4v.01",
                    "M8 4v.01",
                    "M12 4v.01",
                    "M16 4v.01",
                    "M20 4v.01",
                    "M20 8v.01",
                    "M20 12v.01",
                    "M20 16v.01",
                    "M20 20v.01",
                ),
                mirror = false,
            ),
            "settings_backup_restore" to PathSpec(
                listOf(
                    "M12 8l0 4l2 2",
                    "M3.05 11a9 9 0 1 1 .5 4m-.5 5v-5h5",
                ),
                mirror = false,
            ),
            "share" to PathSpec(
                listOf(
                    "M3 12a3 3 0 1 0 6 0a3 3 0 1 0 -6 0",
                    "M15 6a3 3 0 1 0 6 0a3 3 0 1 0 -6 0",
                    "M15 18a3 3 0 1 0 6 0a3 3 0 1 0 -6 0",
                    "M8.7 10.7l6.6 -3.4",
                    "M8.7 13.3l6.6 3.4",
                ),
                mirror = false,
            ),
            "shortcut" to PathSpec(
                listOf(
                    "M12 9v-3.586a1 1 0 0 1 1.707 -.707l6.586 6.586a1 1 0 0 1 0 1.414l-6.586 6.586a1 1 0 0 1 -1.707 -.707v-3.586h-3v-6h3",
                    "M3 9v6",
                    "M6 9v6",
                ),
                mirror = true,
            ),
            "sort_by_alpha" to PathSpec(
                listOf(
                    "M15 10v-5c0 -1.38 .62 -2 2 -2s2 .62 2 2v5m0 -3h-4",
                    "M19 21h-4l4 -7h-4",
                    "M4 15l3 3l3 -3",
                    "M7 6v12",
                ),
                mirror = false,
            ),
            "undo" to PathSpec(
                listOf(
                    "M9 14l-4 -4l4 -4",
                    "M5 10h11a4 4 0 1 1 0 8h-1",
                ),
                mirror = true,
            ),
            "upload" to PathSpec(
                listOf(
                    "M4 17v2a2 2 0 0 0 2 2h12a2 2 0 0 0 2 -2v-2",
                    "M7 9l5 -5l5 5",
                    "M12 4l0 12",
                ),
                mirror = false,
            ),
            "vertical_align_bottom" to PathSpec(
                listOf(
                    "M15 17h2",
                    "M3 5a2 2 0 0 1 2 -2h14a2 2 0 0 1 2 2v14a2 2 0 0 1 -2 2h-14a2 2 0 0 1 -2 -2v-14",
                    "M11 12h6",
                    "M13 7h4",
                ),
                mirror = false,
            ),
            "vertical_align_top" to PathSpec(
                listOf(
                    "M3 5a2 2 0 0 1 2 -2h14a2 2 0 0 1 2 2v14a2 2 0 0 1 -2 2h-14a2 2 0 0 1 -2 -2v-14",
                    "M9 17h-2",
                    "M13 12h-6",
                    "M11 7h-4",
                ),
                mirror = false,
            ),
            "visibility" to PathSpec(
                listOf(
                    "M10 12a2 2 0 1 0 4 0a2 2 0 0 0 -4 0",
                    "M21 12c-2.4 4 -5.4 6 -9 6c-3.6 0 -6.6 -2 -9 -6c2.4 -4 5.4 -6 9 -6c3.6 0 6.6 2 9 6",
                ),
                mirror = false,
            ),
            "visibility_off" to PathSpec(
                listOf(
                    "M10.585 10.587a2 2 0 0 0 2.829 2.828",
                    "M16.681 16.673a8.717 8.717 0 0 1 -4.681 1.327c-3.6 0 -6.6 -2 -9 -6c1.272 -2.12 2.712 -3.678 4.32 -4.674m2.86 -1.146a9.055 9.055 0 0 1 1.82 -.18c3.6 0 6.6 2 9 6c-.666 1.11 -1.379 2.067 -2.138 2.87",
                    "M3 3l18 18",
                ),
                mirror = false,
            ),
            "warning" to PathSpec(
                listOf(
                    "M12 9v4",
                    "M10.363 3.591l-8.106 13.534a1.914 1.914 0 0 0 1.636 2.871h16.214a1.914 1.914 0 0 0 1.636 -2.87l-8.106 -13.536a1.914 1.914 0 0 0 -3.274 0",
                    "M12 16h.01",
                ),
                mirror = false,
            ),
            "fast_forward" to PathSpec(
                listOf(
                    "M3 5v14l8 -7l-8 -7",
                    "M14 5v14l8 -7l-8 -7",
                ),
                mirror = true,
            ),
            "movie" to PathSpec(
                listOf(
                    "M4 6a2 2 0 0 1 2 -2h12a2 2 0 0 1 2 2v12a2 2 0 0 1 -2 2h-12a2 2 0 0 1 -2 -2l0 -12",
                    "M8 4l0 16",
                    "M16 4l0 16",
                    "M4 8l4 0",
                    "M4 16l4 0",
                    "M4 12l16 0",
                    "M16 8l4 0",
                    "M16 16l4 0",
                ),
                mirror = false,
            ),
            "music_note" to PathSpec(
                listOf(
                    "M3 17a3 3 0 1 0 6 0a3 3 0 0 0 -6 0",
                    "M13 17a3 3 0 1 0 6 0a3 3 0 0 0 -6 0",
                    "M9 17v-13h10v13",
                    "M9 8h10",
                ),
                mirror = false,
            ),
            "pause" to PathSpec(
                listOf(
                    "M6 6a1 1 0 0 1 1 -1h2a1 1 0 0 1 1 1v12a1 1 0 0 1 -1 1h-2a1 1 0 0 1 -1 -1l0 -12",
                    "M14 6a1 1 0 0 1 1 -1h2a1 1 0 0 1 1 1v12a1 1 0 0 1 -1 1h-2a1 1 0 0 1 -1 -1l0 -12",
                ),
                mirror = false,
            ),
            "photo_library" to PathSpec(
                listOf(
                    "M15 8h.01",
                    "M3 6a3 3 0 0 1 3 -3h12a3 3 0 0 1 3 3v12a3 3 0 0 1 -3 3h-12a3 3 0 0 1 -3 -3v-12",
                    "M3 16l5 -5c.928 -.893 2.072 -.893 3 0l5 5",
                    "M14 14l1 -1c.928 -.893 2.072 -.893 3 0l3 3",
                ),
                mirror = false,
            ),
            "play_arrow" to PathSpec(
                listOf(
                    "M7 4v16l13 -8l-13 -8",
                ),
                mirror = false,
            ),
            "playlist_add" to PathSpec(
                listOf(
                    "M19 8h-14",
                    "M5 12h9",
                    "M11 16h-6",
                    "M15 16h6",
                    "M18 13v6",
                ),
                mirror = true,
            ),
            "skip_next" to PathSpec(
                listOf(
                    "M4 5v14l12 -7l-12 -7",
                    "M20 5l0 14",
                ),
                mirror = true,
            ),
            "skip_previous" to PathSpec(
                listOf(
                    "M20 5v14l-12 -7l12 -7",
                    "M4 5l0 14",
                ),
                mirror = true,
            ),
            "stop_circle" to PathSpec(
                listOf(
                    "M5 7a2 2 0 0 1 2 -2h10a2 2 0 0 1 2 2v10a2 2 0 0 1 -2 2h-10a2 2 0 0 1 -2 -2l0 -10",
                ),
                mirror = false,
            ),
            "volume_off" to PathSpec(
                listOf(
                    "M15 8a5 5 0 0 1 1.912 4.934m-1.377 2.602a5 5 0 0 1 -.535 .464",
                    "M17.7 5a9 9 0 0 1 2.362 11.086m-1.676 2.299a9 9 0 0 1 -.686 .615",
                    "M9.069 5.054l.431 -.554a.8 .8 0 0 1 1.5 .5v2m0 4v8a.8 .8 0 0 1 -1.5 .5l-3.5 -4.5h-2a1 1 0 0 1 -1 -1v-4a1 1 0 0 1 1 -1h2l1.294 -1.664",
                    "M3 3l18 18",
                ),
                mirror = true,
            ),
            "volume_up" to PathSpec(
                listOf(
                    "M15 8a5 5 0 0 1 0 8",
                    "M17.7 5a9 9 0 0 1 0 14",
                    "M6 15h-2a1 1 0 0 1 -1 -1v-4a1 1 0 0 1 1 -1h2l3.5 -4.5a.8 .8 0 0 1 1.5 .5v14a.8 .8 0 0 1 -1.5 .5l-3.5 -4.5",
                ),
                mirror = true,
            ),
            "call" to PathSpec(
                listOf(
                    "M5 4h4l2 5l-2.5 1.5a11 11 0 0 0 5 5l1.5 -2.5l5 2v4a2 2 0 0 1 -2 2a16 16 0 0 1 -15 -15a2 2 0 0 1 2 -2",
                ),
                mirror = false,
            ),
            "mail" to PathSpec(
                listOf(
                    "M3 7a2 2 0 0 1 2 -2h14a2 2 0 0 1 2 2v10a2 2 0 0 1 -2 2h-14a2 2 0 0 1 -2 -2v-10",
                    "M3 7l9 6l9 -6",
                ),
                mirror = false,
            ),
            "message" to PathSpec(
                listOf(
                    "M8 9h8",
                    "M8 13h6",
                    "M18 4a3 3 0 0 1 3 3v8a3 3 0 0 1 -3 3h-5l-5 3v-3h-2a3 3 0 0 1 -3 -3v-8a3 3 0 0 1 3 -3h12",
                ),
                mirror = true,
            ),
            "mic" to PathSpec(
                listOf(
                    "M9 5a3 3 0 0 1 3 -3a3 3 0 0 1 3 3v5a3 3 0 0 1 -3 3a3 3 0 0 1 -3 -3l0 -5",
                    "M5 10a7 7 0 0 0 14 0",
                    "M8 21l8 0",
                    "M12 17l0 4",
                ),
                mirror = false,
            ),
            "notifications" to PathSpec(
                listOf(
                    "M10 5a2 2 0 1 1 4 0a7 7 0 0 1 4 6v3a4 4 0 0 0 2 3h-16a4 4 0 0 0 2 -3v-3a7 7 0 0 1 4 -6",
                    "M9 17v1a3 3 0 0 0 6 0v-1",
                ),
                mirror = false,
            ),
            "notifications_active" to PathSpec(
                listOf(
                    "M10 5a2 2 0 0 1 4 0a7 7 0 0 1 4 6v3a4 4 0 0 0 2 3h-16a4 4 0 0 0 2 -3v-3a7 7 0 0 1 4 -6",
                    "M9 17v1a3 3 0 0 0 6 0v-1",
                    "M21 6.727a11.05 11.05 0 0 0 -2.794 -3.727",
                    "M3 6.727a11.05 11.05 0 0 1 2.792 -3.727",
                ),
                mirror = false,
            ),
            "notifications_off" to PathSpec(
                listOf(
                    "M9.346 5.353c.21 -.129 .428 -.246 .654 -.353a2 2 0 1 1 4 0a7 7 0 0 1 4 6v3m-1 3h-13a4 4 0 0 0 2 -3v-3a6.996 6.996 0 0 1 1.273 -3.707",
                    "M9 17v1a3 3 0 0 0 6 0v-1",
                    "M3 3l18 18",
                ),
                mirror = false,
            ),
            "public" to PathSpec(
                listOf(
                    "M3 12a9 9 0 1 0 18 0a9 9 0 0 0 -18 0",
                    "M3.6 9h16.8",
                    "M3.6 15h16.8",
                    "M11.5 3a17 17 0 0 0 0 18",
                    "M12.5 3a17 17 0 0 1 0 18",
                ),
                mirror = false,
            ),
            "signal_cellular_alt" to PathSpec(
                listOf(
                    "M6 18l0 -3",
                    "M10 18l0 -6",
                    "M14 18l0 -9",
                    "M18 18l0 -12",
                ),
                mirror = false,
            ),
            "web" to PathSpec(
                listOf(
                    "M3 12a9 9 0 1 0 18 0a9 9 0 0 0 -18 0",
                    "M3.6 9h16.8",
                    "M3.6 15h16.8",
                    "M11.5 3a17 17 0 0 0 0 18",
                    "M12.5 3a17 17 0 0 1 0 18",
                ),
                mirror = false,
            ),
            "wifi" to PathSpec(
                listOf(
                    "M12 18l.01 0",
                    "M9.172 15.172a4 4 0 0 1 5.656 0",
                    "M6.343 12.343a8 8 0 0 1 11.314 0",
                    "M3.515 9.515c4.686 -4.687 12.284 -4.687 17 0",
                ),
                mirror = false,
            ),
            "wifi_tethering" to PathSpec(
                listOf(
                    "M12 18l.01 0",
                    "M9.172 15.172a4 4 0 0 1 5.656 0",
                    "M6.343 12.343a8 8 0 0 1 11.314 0",
                    "M3.515 9.515c4.686 -4.687 12.284 -4.687 17 0",
                ),
                mirror = false,
            ),
            "crop" to PathSpec(
                listOf(
                    "M8 5v10a1 1 0 0 0 1 1h10",
                    "M5 8h10a1 1 0 0 1 1 1v10",
                ),
                mirror = false,
            ),
            "crop_32" to PathSpec(
                listOf(
                    "M8 5v10a1 1 0 0 0 1 1h10",
                    "M5 8h10a1 1 0 0 1 1 1v10",
                ),
                mirror = false,
            ),
            "crop_free" to PathSpec(
                listOf(
                    "M8 5v10a1 1 0 0 0 1 1h10",
                    "M5 8h10a1 1 0 0 1 1 1v10",
                ),
                mirror = false,
            ),
            "crop_square" to PathSpec(
                listOf(
                    "M3 5a2 2 0 0 1 2 -2h14a2 2 0 0 1 2 2v14a2 2 0 0 1 -2 2h-14a2 2 0 0 1 -2 -2v-14",
                ),
                mirror = false,
            ),
            "date_range" to PathSpec(
                listOf(
                    "M4 7a2 2 0 0 1 2 -2h12a2 2 0 0 1 2 2v12a2 2 0 0 1 -2 2h-12a2 2 0 0 1 -2 -2v-12",
                    "M16 3v4",
                    "M8 3v4",
                    "M4 11h16",
                ),
                mirror = false,
            ),
            "flashlight_on" to PathSpec(
                listOf(
                    "M3 12h1m8 -9v1m8 8h1m-15.4 -6.4l.7 .7m12.1 -.7l-.7 .7",
                    "M9 16a5 5 0 1 1 6 0a3.5 3.5 0 0 0 -1 3a2 2 0 0 1 -4 0a3.5 3.5 0 0 0 -1 -3",
                    "M9.7 17l4.6 0",
                ),
                mirror = false,
            ),
            "location_on" to PathSpec(
                listOf(
                    "M9 11a3 3 0 1 0 6 0a3 3 0 0 0 -6 0",
                    "M17.657 16.657l-4.243 4.243a2 2 0 0 1 -2.827 0l-4.244 -4.243a8 8 0 1 1 11.314 0",
                ),
                mirror = false,
            ),
            "power_settings_new" to PathSpec(
                listOf(
                    "M7 6a7.75 7.75 0 1 0 10 0",
                    "M12 4l0 8",
                ),
                mirror = false,
            ),
            "splitscreen" to PathSpec(
                listOf(
                    "M4 6a2 2 0 0 1 2 -2h12a2 2 0 0 1 2 2v12a2 2 0 0 1 -2 2h-12a2 2 0 0 1 -2 -2l0 -12",
                    "M9 4l0 16",
                ),
                mirror = true,
            ),
            "smartphone" to PathSpec(
                listOf(
                    "M6 5a2 2 0 0 1 2 -2h8a2 2 0 0 1 2 2v14a2 2 0 0 1 -2 2h-8a2 2 0 0 1 -2 -2v-14",
                    "M11 4h2",
                    "M12 17v.01",
                ),
                mirror = false,
            ),
            "vibration" to PathSpec(
                listOf(
                    "M21 12h-2c-.894 0 -1.662 -.857 -1.761 -2c-.296 -3.45 -.749 -6 -2.749 -6s-2.5 3.582 -2.5 8s-.5 8 -2.5 8s-2.452 -2.547 -2.749 -6c-.1 -1.147 -.867 -2 -1.763 -2h-2",
                ),
                mirror = false,
            ),
            "view_carousel" to PathSpec(
                listOf(
                    "M7 6a1 1 0 0 1 1 -1h8a1 1 0 0 1 1 1v12a1 1 0 0 1 -1 1h-8a1 1 0 0 1 -1 -1l0 -12",
                    "M22 17h-1a1 1 0 0 1 -1 -1v-8a1 1 0 0 1 1 -1h1",
                    "M2 17h1a1 1 0 0 0 1 -1v-8a1 1 0 0 0 -1 -1h-1",
                ),
                mirror = false,
            ),
            "wallpaper" to PathSpec(
                listOf(
                    "M8 6h10a2 2 0 0 1 2 2v10a2 2 0 0 1 -2 2h-12",
                    "M4 18a2 2 0 1 0 4 0a2 2 0 1 0 -4 0",
                    "M8 18v-12a2 2 0 1 0 -4 0v12",
                ),
                mirror = false,
            ),
        )
    }
}
