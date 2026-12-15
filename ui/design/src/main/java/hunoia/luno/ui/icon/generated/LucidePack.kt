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
 * Lucide 图标包。path 数据来自上游 SVG（版本 / 许可见 icon-packs/README.md）。
 *
 * 生成物只含用到的图标；未列出的 id 返回 null → 由 `IconPacks.resolve` 回退 Material。
 * 门禁 `IconPackBoundaryTest` 要求本包解析 `LunoIcons.all` 全部非空，所以实际不会回退。
 *
 * [strokeWeight] 覆盖 SVG 自带的 stroke-width：Lucide 用它切 Thin / Regular / Bold，Tabler 恒为 2。
 * 一个 `PathSpec` 一份 path 表，`ImageVector` 按缓存的键惰性构建，切包只换查表。
 */
class LucidePack(override val id: IconPackId, private val strokeWeight: Float) : IconPack {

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
                    "m10 20-1.25-2.5L6 18",
                    "M10 4 8.75 6.5 6 6",
                    "m14 20 1.25-2.5L18 18",
                    "m14 4 1.25 2.5L18 6",
                    "m17 21-3-6h-4",
                    "m17 3-3 6 1.5 3",
                    "M2 12h6.5L10 9",
                    "m20 10-1.5 2 1.5 2",
                    "M22 12h-6.5L14 15",
                    "m4 10 1.5 2L4 14",
                    "m7 21 3-6-1.5-3",
                    "m7 3 3 6h4",
                ),
                mirror = false,
            ),
            "accessibility" to PathSpec(
                listOf(
                    "M15.0,4.0 a1.0,1.0 0 1,0 2.0,0 a1.0,1.0 0 1,0 -2.0,0",
                    "m18 19 1-7-6 1",
                    "m5 8 3-3 5.5 3-2.36 3.5",
                    "M4.24 14.5a5 5 0 0 0 6.88 6",
                    "M13.76 17.5a5 5 0 0 0-6.88-6",
                ),
                mirror = false,
            ),
            "add" to PathSpec(
                listOf(
                    "M5 12h14",
                    "M12 5v14",
                ),
                mirror = false,
            ),
            "add_chart" to PathSpec(
                listOf(
                    "M5 21v-6",
                    "M12 21V9",
                    "M19 21V3",
                ),
                mirror = false,
            ),
            "add_task" to PathSpec(
                listOf(
                    "M13 5h8",
                    "M13 12h8",
                    "M13 19h8",
                    "m3 17 2 2 4-4",
                    "m3 7 2 2 4-4",
                ),
                mirror = false,
            ),
            "adjust" to PathSpec(
                listOf(
                    "M11.0,12.0 a1.0,1.0 0 1,0 2.0,0 a1.0,1.0 0 1,0 -2.0,0",
                    "M2.0,12.0 a10.0,10.0 0 1,0 20.0,0 a10.0,10.0 0 1,0 -20.0,0",
                ),
                mirror = false,
            ),
            "airplanemode_active" to PathSpec(
                listOf(
                    "M17.8 19.2 16 11l3.5-3.5C21 6 21.5 4 21 3c-1-.5-3 0-4.5 1.5L13 8 4.8 6.2c-.5-.1-.9.1-1.1.5l-.3.5c-.2.5-.1 1 .3 1.3L9 12l-2 3H4l-1 1 3 2 2 3 1-1v-3l3-2 3.5 5.3c.3.4.8.5 1.3.3l.5-.2c.4-.3.6-.7.5-1.2z",
                ),
                mirror = false,
            ),
            "alarm" to PathSpec(
                listOf(
                    "M4.0,13.0 a8.0,8.0 0 1,0 16.0,0 a8.0,8.0 0 1,0 -16.0,0",
                    "M12 9v4l2 2",
                    "M5 3 2 6",
                    "m22 6-3-3",
                    "M6.38 18.7 4 21",
                    "M17.64 18.67 20 21",
                ),
                mirror = false,
            ),
            "all_inclusive" to PathSpec(
                listOf(
                    "M6 16c5 0 7-8 12-8a4 4 0 0 1 0 8c-5 0-7-8-12-8a4 4 0 1 0 0 8",
                ),
                mirror = false,
            ),
            "android" to PathSpec(
                listOf(
                    "M12 8V4H8",
                    "M6.0,8.0 h12.0 a2.0,2.0 0 0 1 2.0,2.0 v8.0 a2.0,2.0 0 0 1 -2.0,2.0 h-12.0 a2.0,2.0 0 0 1 -2.0,-2.0 v-8.0 a2.0,2.0 0 0 1 2.0,-2.0 z",
                    "M2 14h2",
                    "M20 14h2",
                    "M15 13v2",
                    "M9 13v2",
                ),
                mirror = false,
            ),
            "app_shortcut" to PathSpec(
                listOf(
                    "M4.0,4.0 h16.0 a2.0,2.0 0 0 1 2.0,2.0 v12.0 a2.0,2.0 0 0 1 -2.0,2.0 h-16.0 a2.0,2.0 0 0 1 -2.0,-2.0 v-12.0 a2.0,2.0 0 0 1 2.0,-2.0 z",
                    "M6 8h.01",
                    "M10 8h.01",
                    "M14 8h.01",
                ),
                mirror = false,
            ),
            "apps" to PathSpec(
                listOf(
                    "M4.0,3.0 h5.0 a1.0,1.0 0 0 1 1.0,1.0 v5.0 a1.0,1.0 0 0 1 -1.0,1.0 h-5.0 a1.0,1.0 0 0 1 -1.0,-1.0 v-5.0 a1.0,1.0 0 0 1 1.0,-1.0 z",
                    "M15.0,3.0 h5.0 a1.0,1.0 0 0 1 1.0,1.0 v5.0 a1.0,1.0 0 0 1 -1.0,1.0 h-5.0 a1.0,1.0 0 0 1 -1.0,-1.0 v-5.0 a1.0,1.0 0 0 1 1.0,-1.0 z",
                    "M15.0,14.0 h5.0 a1.0,1.0 0 0 1 1.0,1.0 v5.0 a1.0,1.0 0 0 1 -1.0,1.0 h-5.0 a1.0,1.0 0 0 1 -1.0,-1.0 v-5.0 a1.0,1.0 0 0 1 1.0,-1.0 z",
                    "M4.0,14.0 h5.0 a1.0,1.0 0 0 1 1.0,1.0 v5.0 a1.0,1.0 0 0 1 -1.0,1.0 h-5.0 a1.0,1.0 0 0 1 -1.0,-1.0 v-5.0 a1.0,1.0 0 0 1 1.0,-1.0 z",
                ),
                mirror = false,
            ),
            "assistant" to PathSpec(
                listOf(
                    "M11.017 2.814a1 1 0 0 1 1.966 0l1.051 5.558a2 2 0 0 0 1.594 1.594l5.558 1.051a1 1 0 0 1 0 1.966l-5.558 1.051a2 2 0 0 0-1.594 1.594l-1.051 5.558a1 1 0 0 1-1.966 0l-1.051-5.558a2 2 0 0 0-1.594-1.594l-5.558-1.051a1 1 0 0 1 0-1.966l5.558-1.051a2 2 0 0 0 1.594-1.594z",
                    "M20 2v4",
                    "M22 4h-4",
                    "M2.0,20.0 a2.0,2.0 0 1,0 4.0,0 a2.0,2.0 0 1,0 -4.0,0",
                ),
                mirror = false,
            ),
            "auto_awesome" to PathSpec(
                listOf(
                    "m21.64 3.64-1.28-1.28a1.21 1.21 0 0 0-1.72 0L2.36 18.64a1.21 1.21 0 0 0 0 1.72l1.28 1.28a1.2 1.2 0 0 0 1.72 0L21.64 5.36a1.2 1.2 0 0 0 0-1.72",
                    "m14 7 3 3",
                    "M5 6v4",
                    "M19 14v4",
                    "M10 2v2",
                    "M7 8H3",
                    "M21 16h-4",
                    "M11 3H9",
                ),
                mirror = false,
            ),
            "auto_fix_off" to PathSpec(
                listOf(
                    "M21 21H8a2 2 0 0 1-1.42-.587l-3.994-3.999a2 2 0 0 1 0-2.828l10-10a2 2 0 0 1 2.829 0l5.999 6a2 2 0 0 1 0 2.828L12.834 21",
                    "m5.082 11.09 8.828 8.828",
                ),
                mirror = false,
            ),
            "battery_charging_full" to PathSpec(
                listOf(
                    "m11 7-3 5h4l-3 5",
                    "M14.856 6H16a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2h-2.935",
                    "M22 14v-4",
                    "M5.14 18H4a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2h2.936",
                ),
                mirror = false,
            ),
            "battery_full" to PathSpec(
                listOf(
                    "M10 10v4",
                    "M14 10v4",
                    "M22 14v-4",
                    "M6 10v4",
                    "M4.0,6.0 h12.0 a2.0,2.0 0 0 1 2.0,2.0 v8.0 a2.0,2.0 0 0 1 -2.0,2.0 h-12.0 a2.0,2.0 0 0 1 -2.0,-2.0 v-8.0 a2.0,2.0 0 0 1 2.0,-2.0 z",
                ),
                mirror = false,
            ),
            "block" to PathSpec(
                listOf(
                    "M2.0,12.0 a10.0,10.0 0 1,0 20.0,0 a10.0,10.0 0 1,0 -20.0,0",
                    "M4.929 4.929 19.07 19.071",
                ),
                mirror = false,
            ),
            "bluetooth" to PathSpec(
                listOf(
                    "m7 7 10 10-5 5V2l5 5L7 17",
                ),
                mirror = false,
            ),
            "blur_on" to PathSpec(
                listOf(
                    "M7 16.3c2.2 0 4-1.83 4-4.05 0-1.16-.57-2.26-1.71-3.19S7.29 6.75 7 5.3c-.29 1.45-1.14 2.84-2.29 3.76S3 11.1 3 12.25c0 2.22 1.8 4.05 4 4.05z",
                    "M12.56 6.6A10.97 10.97 0 0 0 14 3.02c.5 2.5 2 4.9 4 6.5s3 3.5 3 5.5a6.98 6.98 0 0 1-11.91 4.97",
                ),
                mirror = false,
            ),
            "brightness_6" to PathSpec(
                listOf(
                    "M8.0,12.0 a4.0,4.0 0 1,0 8.0,0 a4.0,4.0 0 1,0 -8.0,0",
                    "M12 2v2",
                    "M12 20v2",
                    "m4.93 4.93 1.41 1.41",
                    "m17.66 17.66 1.41 1.41",
                    "M2 12h2",
                    "M20 12h2",
                    "m6.34 17.66-1.41 1.41",
                    "m19.07 4.93-1.41 1.41",
                ),
                mirror = false,
            ),
            "brightness_auto" to PathSpec(
                listOf(
                    "M12 2v2",
                    "M14.837 16.385a6 6 0 1 1-7.223-7.222c.624-.147.97.66.715 1.248a4 4 0 0 0 5.26 5.259c.589-.255 1.396.09 1.248.715",
                    "M16 12a4 4 0 0 0-4-4",
                    "m19 5-1.256 1.256",
                    "M20 12h2",
                ),
                mirror = false,
            ),
            "brush" to PathSpec(
                listOf(
                    "m11 10 3 3",
                    "M6.5 21A3.5 3.5 0 1 0 3 17.5a2.62 2.62 0 0 1-.708 1.792A1 1 0 0 0 3 21z",
                    "M9.969 17.031 21.378 5.624a1 1 0 0 0-3.002-3.002L6.967 14.031",
                ),
                mirror = false,
            ),
            "bug_report" to PathSpec(
                listOf(
                    "M12 20v-9",
                    "M14 7a4 4 0 0 1 4 4v3a6 6 0 0 1-12 0v-3a4 4 0 0 1 4-4z",
                    "M14.12 3.88 16 2",
                    "M21 21a4 4 0 0 0-3.81-4",
                    "M21 5a4 4 0 0 1-3.55 3.97",
                    "M22 13h-4",
                    "M3 21a4 4 0 0 1 3.81-4",
                    "M3 5a4 4 0 0 0 3.55 3.97",
                    "M6 13H2",
                    "m8 2 1.88 1.88",
                    "M9 7.13V6a3 3 0 1 1 6 0v1.13",
                ),
                mirror = false,
            ),
            "build" to PathSpec(
                listOf(
                    "M14.7 6.3a1 1 0 0 0 0 1.4l1.6 1.6a1 1 0 0 0 1.4 0l3.106-3.105c.32-.322.863-.22.983.218a6 6 0 0 1-8.259 7.057l-7.91 7.91a1 1 0 0 1-2.999-3l7.91-7.91a6 6 0 0 1 7.057-8.259c.438.12.54.662.219.984z",
                ),
                mirror = false,
            ),
            "camera" to PathSpec(
                listOf(
                    "M13.997 4a2 2 0 0 1 1.76 1.05l.486.9A2 2 0 0 0 18.003 7H20a2 2 0 0 1 2 2v9a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2V9a2 2 0 0 1 2-2h1.997a2 2 0 0 0 1.759-1.048l.489-.904A2 2 0 0 1 10.004 4z",
                    "M9.0,13.0 a3.0,3.0 0 1,0 6.0,0 a3.0,3.0 0 1,0 -6.0,0",
                ),
                mirror = false,
            ),
            "category" to PathSpec(
                listOf(
                    "M8.3 10a.7.7 0 0 1-.626-1.079L11.4 3a.7.7 0 0 1 1.198-.043L16.3 8.9a.7.7 0 0 1-.572 1.1Z",
                    "M4.0,14.0 h5.0 a1.0,1.0 0 0 1 1.0,1.0 v5.0 a1.0,1.0 0 0 1 -1.0,1.0 h-5.0 a1.0,1.0 0 0 1 -1.0,-1.0 v-5.0 a1.0,1.0 0 0 1 1.0,-1.0 z",
                    "M14.0,17.5 a3.5,3.5 0 1,0 7.0,0 a3.5,3.5 0 1,0 -7.0,0",
                ),
                mirror = false,
            ),
            "center_focus_strong" to PathSpec(
                listOf(
                    "M9.0,12.0 a3.0,3.0 0 1,0 6.0,0 a3.0,3.0 0 1,0 -6.0,0",
                    "M3 7V5a2 2 0 0 1 2-2h2",
                    "M17 3h2a2 2 0 0 1 2 2v2",
                    "M21 17v2a2 2 0 0 1-2 2h-2",
                    "M7 21H5a2 2 0 0 1-2-2v-2",
                ),
                mirror = false,
            ),
            "change_history" to PathSpec(
                listOf(
                    "M13.73 4a2 2 0 0 0-3.46 0l-8 14A2 2 0 0 0 4 21h16a2 2 0 0 0 1.73-3Z",
                ),
                mirror = false,
            ),
            "cleaning_services" to PathSpec(
                listOf(
                    "m12 19 8-3",
                    "M14 6h-2",
                    "M18 8.172V5a1 1 0 00-1-1h-2a1 1 0 00-1 1v3.172",
                    "m20 11-8 3",
                    "M20 20a2 2 0 01-2 2h-4a2 2 0 01-2-2v-9a3 3 0 013-3h2a3 3 0 013 3z",
                    "M4 10h.01",
                    "M4 2h.01",
                    "M4 6h.01",
                    "M8 4h.01",
                    "M8 8h.01",
                ),
                mirror = false,
            ),
            "credit_card" to PathSpec(
                listOf(
                    "M4.0,5.0 h16.0 a2.0,2.0 0 0 1 2.0,2.0 v10.0 a2.0,2.0 0 0 1 -2.0,2.0 h-16.0 a2.0,2.0 0 0 1 -2.0,-2.0 v-10.0 a2.0,2.0 0 0 1 2.0,-2.0 z",
                    "M2,10 L22,10",
                    "M6 14h2",
                ),
                mirror = false,
            ),
            "cloud_off" to PathSpec(
                listOf(
                    "M10.94 5.274A7 7 0 0 1 15.71 10h1.79a4.5 4.5 0 0 1 4.222 6.057",
                    "M18.796 18.81A4.5 4.5 0 0 1 17.5 19H9A7 7 0 0 1 5.79 5.78",
                    "m2 2 20 20",
                ),
                mirror = false,
            ),
            "code" to PathSpec(
                listOf(
                    "m16 18 6-6-6-6",
                    "m8 6-6 6 6 6",
                ),
                mirror = false,
            ),
            "dark_mode" to PathSpec(
                listOf(
                    "M20.985 12.486a9 9 0 1 1-9.473-9.472c.405-.022.617.46.402.803a6 6 0 0 0 8.268 8.268c.344-.215.825-.004.803.401",
                ),
                mirror = false,
            ),
            "dashboard" to PathSpec(
                listOf(
                    "M4.0,3.0 h5.0 a1.0,1.0 0 0 1 1.0,1.0 v7.0 a1.0,1.0 0 0 1 -1.0,1.0 h-5.0 a1.0,1.0 0 0 1 -1.0,-1.0 v-7.0 a1.0,1.0 0 0 1 1.0,-1.0 z",
                    "M15.0,3.0 h5.0 a1.0,1.0 0 0 1 1.0,1.0 v3.0 a1.0,1.0 0 0 1 -1.0,1.0 h-5.0 a1.0,1.0 0 0 1 -1.0,-1.0 v-3.0 a1.0,1.0 0 0 1 1.0,-1.0 z",
                    "M15.0,12.0 h5.0 a1.0,1.0 0 0 1 1.0,1.0 v7.0 a1.0,1.0 0 0 1 -1.0,1.0 h-5.0 a1.0,1.0 0 0 1 -1.0,-1.0 v-7.0 a1.0,1.0 0 0 1 1.0,-1.0 z",
                    "M4.0,16.0 h5.0 a1.0,1.0 0 0 1 1.0,1.0 v3.0 a1.0,1.0 0 0 1 -1.0,1.0 h-5.0 a1.0,1.0 0 0 1 -1.0,-1.0 v-3.0 a1.0,1.0 0 0 1 1.0,-1.0 z",
                ),
                mirror = false,
            ),
            "description" to PathSpec(
                listOf(
                    "M6 22a2 2 0 0 1-2-2V4a2 2 0 0 1 2-2h8a2.4 2.4 0 0 1 1.704.706l3.588 3.588A2.4 2.4 0 0 1 20 8v12a2 2 0 0 1-2 2z",
                    "M14 2v5a1 1 0 0 0 1 1h5",
                    "M10 9H8",
                    "M16 13H8",
                    "M16 17H8",
                ),
                mirror = false,
            ),
            "document_scanner" to PathSpec(
                listOf(
                    "M3 7V5a2 2 0 0 1 2-2h2",
                    "M17 3h2a2 2 0 0 1 2 2v2",
                    "M21 17v2a2 2 0 0 1-2 2h-2",
                    "M7 21H5a2 2 0 0 1-2-2v-2",
                    "M7 8h8",
                    "M7 12h10",
                    "M7 16h6",
                ),
                mirror = false,
            ),
            "drag_handle" to PathSpec(
                listOf(
                    "M8.0,12.0 a1.0,1.0 0 1,0 2.0,0 a1.0,1.0 0 1,0 -2.0,0",
                    "M8.0,5.0 a1.0,1.0 0 1,0 2.0,0 a1.0,1.0 0 1,0 -2.0,0",
                    "M8.0,19.0 a1.0,1.0 0 1,0 2.0,0 a1.0,1.0 0 1,0 -2.0,0",
                    "M14.0,12.0 a1.0,1.0 0 1,0 2.0,0 a1.0,1.0 0 1,0 -2.0,0",
                    "M14.0,5.0 a1.0,1.0 0 1,0 2.0,0 a1.0,1.0 0 1,0 -2.0,0",
                    "M14.0,19.0 a1.0,1.0 0 1,0 2.0,0 a1.0,1.0 0 1,0 -2.0,0",
                ),
                mirror = false,
            ),
            "gesture" to PathSpec(
                listOf(
                    "M18 11V6a2 2 0 0 0-2-2a2 2 0 0 0-2 2",
                    "M14 10V4a2 2 0 0 0-2-2a2 2 0 0 0-2 2v2",
                    "M10 10.5V6a2 2 0 0 0-2-2a2 2 0 0 0-2 2v8",
                    "M18 8a2 2 0 1 1 4 0v6a8 8 0 0 1-8 8h-2c-2.8 0-4.5-.86-5.99-2.34l-3.6-3.6a2 2 0 0 1 2.83-2.82L7 15",
                ),
                mirror = false,
            ),
            "grid_on" to PathSpec(
                listOf(
                    "M5.0,3.0 h14.0 a2.0,2.0 0 0 1 2.0,2.0 v14.0 a2.0,2.0 0 0 1 -2.0,2.0 h-14.0 a2.0,2.0 0 0 1 -2.0,-2.0 v-14.0 a2.0,2.0 0 0 1 2.0,-2.0 z",
                    "M3 9h18",
                    "M3 15h18",
                    "M9 3v18",
                    "M15 3v18",
                ),
                mirror = false,
            ),
            "grid_view" to PathSpec(
                listOf(
                    "M4.0,3.0 h5.0 a1.0,1.0 0 0 1 1.0,1.0 v5.0 a1.0,1.0 0 0 1 -1.0,1.0 h-5.0 a1.0,1.0 0 0 1 -1.0,-1.0 v-5.0 a1.0,1.0 0 0 1 1.0,-1.0 z",
                    "M15.0,3.0 h5.0 a1.0,1.0 0 0 1 1.0,1.0 v5.0 a1.0,1.0 0 0 1 -1.0,1.0 h-5.0 a1.0,1.0 0 0 1 -1.0,-1.0 v-5.0 a1.0,1.0 0 0 1 1.0,-1.0 z",
                    "M15.0,14.0 h5.0 a1.0,1.0 0 0 1 1.0,1.0 v5.0 a1.0,1.0 0 0 1 -1.0,1.0 h-5.0 a1.0,1.0 0 0 1 -1.0,-1.0 v-5.0 a1.0,1.0 0 0 1 1.0,-1.0 z",
                    "M4.0,14.0 h5.0 a1.0,1.0 0 0 1 1.0,1.0 v5.0 a1.0,1.0 0 0 1 -1.0,1.0 h-5.0 a1.0,1.0 0 0 1 -1.0,-1.0 v-5.0 a1.0,1.0 0 0 1 1.0,-1.0 z",
                ),
                mirror = false,
            ),
            "highlight" to PathSpec(
                listOf(
                    "m9 11-6 6v3h9l3-3",
                    "m22 12-4.6 4.6a2 2 0 0 1-2.8 0l-5.2-5.2a2 2 0 0 1 0-2.8L14 4",
                ),
                mirror = false,
            ),
            "horizontal_rule" to PathSpec(
                listOf(
                    "M5 12h14",
                ),
                mirror = false,
            ),
            "image" to PathSpec(
                listOf(
                    "M5.0,3.0 h14.0 a2.0,2.0 0 0 1 2.0,2.0 v14.0 a2.0,2.0 0 0 1 -2.0,2.0 h-14.0 a2.0,2.0 0 0 1 -2.0,-2.0 v-14.0 a2.0,2.0 0 0 1 2.0,-2.0 z",
                    "M7.0,9.0 a2.0,2.0 0 1,0 4.0,0 a2.0,2.0 0 1,0 -4.0,0",
                    "m21 15-3.086-3.086a2 2 0 0 0-2.828 0L6 21",
                ),
                mirror = false,
            ),
            "info" to PathSpec(
                listOf(
                    "M2.0,12.0 a10.0,10.0 0 1,0 20.0,0 a10.0,10.0 0 1,0 -20.0,0",
                    "M12 16v-4",
                    "M12 8h.01",
                ),
                mirror = false,
            ),
            "keyboard" to PathSpec(
                listOf(
                    "M10 8h.01",
                    "M12 12h.01",
                    "M14 8h.01",
                    "M16 12h.01",
                    "M18 8h.01",
                    "M6 8h.01",
                    "M7 16h10",
                    "M8 12h.01",
                    "M4.0,4.0 h16.0 a2.0,2.0 0 0 1 2.0,2.0 v12.0 a2.0,2.0 0 0 1 -2.0,2.0 h-16.0 a2.0,2.0 0 0 1 -2.0,-2.0 v-12.0 a2.0,2.0 0 0 1 2.0,-2.0 z",
                ),
                mirror = false,
            ),
            "lightbulb" to PathSpec(
                listOf(
                    "M15 14c.2-1 .7-1.7 1.5-2.5 1-.9 1.5-2.2 1.5-3.5A6 6 0 0 0 6 8c0 1 .2 2.2 1.5 3.5.7.7 1.3 1.5 1.5 2.5",
                    "M9 18h6",
                    "M10 22h4",
                ),
                mirror = false,
            ),
            "account_balance" to PathSpec(
                listOf(
                    "M10 18v-7",
                    "M11.119 2.205a2 2 0 0 1 1.762 0l7.84 3.846A.5.5 0 0 1 20.5 7h-17a.5.5 0 0 1-.22-.949z",
                    "M14 18v-7",
                    "M18 18v-7",
                    "M3 22h18",
                    "M6 18v-7",
                ),
                mirror = false,
            ),
            "account_balance_wallet" to PathSpec(
                listOf(
                    "M19 7V4a1 1 0 0 0-1-1H5a2 2 0 0 0 0 4h15a1 1 0 0 1 1 1v4h-3a2 2 0 0 0 0 4h3a1 1 0 0 0 1-1v-2a1 1 0 0 0-1-1",
                    "M3 5v14a2 2 0 0 0 2 2h15a1 1 0 0 0 1-1v-4",
                ),
                mirror = false,
            ),
            "attach_money" to PathSpec(
                listOf(
                    "M2.0,12.0 a10.0,10.0 0 1,0 20.0,0 a10.0,10.0 0 1,0 -20.0,0",
                    "M16 8h-6a2 2 0 1 0 0 4h4a2 2 0 1 1 0 4H8",
                    "M12 18V6",
                ),
                mirror = false,
            ),
            "currency_exchange" to PathSpec(
                listOf(
                    "M8 3 4 7l4 4",
                    "M4 7h16",
                    "m16 21 4-4-4-4",
                    "M20 17H4",
                ),
                mirror = false,
            ),
            "directions_bus" to PathSpec(
                listOf(
                    "M4 6 2 7",
                    "M10 6h4",
                    "m22 7-2-1",
                    "M6.0,3.0 h12.0 a2.0,2.0 0 0 1 2.0,2.0 v12.0 a2.0,2.0 0 0 1 -2.0,2.0 h-12.0 a2.0,2.0 0 0 1 -2.0,-2.0 v-12.0 a2.0,2.0 0 0 1 2.0,-2.0 z",
                    "M4 11h16",
                    "M8 15h.01",
                    "M16 15h.01",
                    "M6 19v2",
                    "M18 21v-2",
                ),
                mirror = false,
            ),
            "local_atm" to PathSpec(
                listOf(
                    "M4.0,6.0 h16.0 a2.0,2.0 0 0 1 2.0,2.0 v8.0 a2.0,2.0 0 0 1 -2.0,2.0 h-16.0 a2.0,2.0 0 0 1 -2.0,-2.0 v-8.0 a2.0,2.0 0 0 1 2.0,-2.0 z",
                    "M10.0,12.0 a2.0,2.0 0 1,0 4.0,0 a2.0,2.0 0 1,0 -4.0,0",
                    "M6 12h.01M18 12h.01",
                ),
                mirror = false,
            ),
            "local_hospital" to PathSpec(
                listOf(
                    "M4 9a2 2 0 0 0-2 2v2a2 2 0 0 0 2 2h4a1 1 0 0 1 1 1v4a2 2 0 0 0 2 2h2a2 2 0 0 0 2-2v-4a1 1 0 0 1 1-1h4a2 2 0 0 0 2-2v-2a2 2 0 0 0-2-2h-4a1 1 0 0 1-1-1V4a2 2 0 0 0-2-2h-2a2 2 0 0 0-2 2v4a1 1 0 0 1-1 1z",
                ),
                mirror = false,
            ),
            "payments" to PathSpec(
                listOf(
                    "M4.0,6.0 h16.0 a2.0,2.0 0 0 1 2.0,2.0 v8.0 a2.0,2.0 0 0 1 -2.0,2.0 h-16.0 a2.0,2.0 0 0 1 -2.0,-2.0 v-8.0 a2.0,2.0 0 0 1 2.0,-2.0 z",
                    "M10.0,12.0 a2.0,2.0 0 1,0 4.0,0 a2.0,2.0 0 1,0 -4.0,0",
                    "M6 12h.01M18 12h.01",
                ),
                mirror = false,
            ),
            "receipt_long" to PathSpec(
                listOf(
                    "M12 17V7",
                    "M16 8h-6a2 2 0 0 0 0 4h4a2 2 0 0 1 0 4H8",
                    "M4 3a1 1 0 0 1 1-1 1.3 1.3 0 0 1 .7.2l.933.6a1.3 1.3 0 0 0 1.4 0l.934-.6a1.3 1.3 0 0 1 1.4 0l.933.6a1.3 1.3 0 0 0 1.4 0l.933-.6a1.3 1.3 0 0 1 1.4 0l.934.6a1.3 1.3 0 0 0 1.4 0l.933-.6A1.3 1.3 0 0 1 19 2a1 1 0 0 1 1 1v18a1 1 0 0 1-1 1 1.3 1.3 0 0 1-.7-.2l-.933-.6a1.3 1.3 0 0 0-1.4 0l-.934.6a1.3 1.3 0 0 1-1.4 0l-.933-.6a1.3 1.3 0 0 0-1.4 0l-.933.6a1.3 1.3 0 0 1-1.4 0l-.934-.6a1.3 1.3 0 0 0-1.4 0l-.933.6a1.3 1.3 0 0 1-.7.2 1 1 0 0 1-1-1z",
                ),
                mirror = true,
            ),
            "redeem" to PathSpec(
                listOf(
                    "M12 7v14",
                    "M20 11v8a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2v-8",
                    "M7.5 7a1 1 0 0 1 0-5A4.8 8 0 0 1 12 7a4.8 8 0 0 1 4.5-5 1 1 0 0 1 0 5",
                    "M4.0,7.0 h16.0 a1.0,1.0 0 0 1 1.0,1.0 v2.0 a1.0,1.0 0 0 1 -1.0,1.0 h-16.0 a1.0,1.0 0 0 1 -1.0,-1.0 v-2.0 a1.0,1.0 0 0 1 1.0,-1.0 z",
                ),
                mirror = false,
            ),
            "request_quote" to PathSpec(
                listOf(
                    "M6 22a2 2 0 0 1-2-2V4a2 2 0 0 1 2-2h8a2.4 2.4 0 0 1 1.704.706l3.588 3.588A2.4 2.4 0 0 1 20 8v12a2 2 0 0 1-2 2z",
                    "M14 2v5a1 1 0 0 0 1 1h5",
                    "M10 9H8",
                    "M16 13H8",
                    "M16 17H8",
                ),
                mirror = false,
            ),
            "restaurant" to PathSpec(
                listOf(
                    "M3 2v7c0 1.1.9 2 2 2h4a2 2 0 0 0 2-2V2",
                    "M7 2v20",
                    "M21 15V2a5 5 0 0 0-5 5v6c0 1.1.9 2 2 2h3Zm0 0v7",
                ),
                mirror = false,
            ),
            "savings" to PathSpec(
                listOf(
                    "M11 17h3v2a1 1 0 0 0 1 1h2a1 1 0 0 0 1-1v-3a3.16 3.16 0 0 0 2-2h1a1 1 0 0 0 1-1v-2a1 1 0 0 0-1-1h-1a5 5 0 0 0-2-4V3a4 4 0 0 0-3.2 1.6l-.3.4H11a6 6 0 0 0-6 6v1a5 5 0 0 0 2 4v3a1 1 0 0 0 1 1h2a1 1 0 0 0 1-1z",
                    "M16 10h.01",
                    "M2 8v1a2 2 0 0 0 2 2h1",
                ),
                mirror = false,
            ),
            "school" to PathSpec(
                listOf(
                    "M21.42 10.922a1 1 0 0 0-.019-1.838L12.83 5.18a2 2 0 0 0-1.66 0L2.6 9.08a1 1 0 0 0 0 1.832l8.57 3.908a2 2 0 0 0 1.66 0z",
                    "M22 10v6",
                    "M6 12.5V16a6 3 0 0 0 12 0v-3.5",
                ),
                mirror = false,
            ),
            "shopping_bag" to PathSpec(
                listOf(
                    "M16 10a4 4 0 0 1-8 0",
                    "M3.103 6.034h17.794",
                    "M3.4 5.467a2 2 0 0 0-.4 1.2V20a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2V6.667a2 2 0 0 0-.4-1.2l-2-2.667A2 2 0 0 0 17 2H7a2 2 0 0 0-1.6.8z",
                ),
                mirror = false,
            ),
            "sports_esports" to PathSpec(
                listOf(
                    "M6,11 L10,11",
                    "M8,9 L8,13",
                    "M15,12 L15.01,12",
                    "M18,10 L18.01,10",
                    "M17.32 5H6.68a4 4 0 0 0-3.978 3.59c-.006.052-.01.101-.017.152C2.604 9.416 2 14.456 2 16a3 3 0 0 0 3 3c1 0 1.5-.5 2-1l1.414-1.414A2 2 0 0 1 9.828 16h4.344a2 2 0 0 1 1.414.586L17 18c.5.5 1 1 2 1a3 3 0 0 0 3-3c0-1.545-.604-6.584-.685-7.258-.007-.05-.011-.1-.017-.151A4 4 0 0 0 17.32 5z",
                ),
                mirror = false,
            ),
            "palette" to PathSpec(
                listOf(
                    "M12 22a1 1 0 0 1 0-20 10 9 0 0 1 10 9 5 5 0 0 1-5 5h-2.25a1.75 1.75 0 0 0-1.4 2.8l.3.4a1.75 1.75 0 0 1-1.4 2.8z",
                    "M13.0,6.5 a0.5,0.5 0 1,0 1.0,0 a0.5,0.5 0 1,0 -1.0,0",
                    "M17.0,10.5 a0.5,0.5 0 1,0 1.0,0 a0.5,0.5 0 1,0 -1.0,0",
                    "M6.0,12.5 a0.5,0.5 0 1,0 1.0,0 a0.5,0.5 0 1,0 -1.0,0",
                    "M8.0,7.5 a0.5,0.5 0 1,0 1.0,0 a0.5,0.5 0 1,0 -1.0,0",
                ),
                mirror = false,
            ),
            "person" to PathSpec(
                listOf(
                    "M19 21v-2a4 4 0 0 0-4-4H9a4 4 0 0 0-4 4v2",
                    "M8.0,7.0 a4.0,4.0 0 1,0 8.0,0 a4.0,4.0 0 1,0 -8.0,0",
                ),
                mirror = false,
            ),
            "qr_code" to PathSpec(
                listOf(
                    "M4.0,3.0 h3.0 a1.0,1.0 0 0 1 1.0,1.0 v3.0 a1.0,1.0 0 0 1 -1.0,1.0 h-3.0 a1.0,1.0 0 0 1 -1.0,-1.0 v-3.0 a1.0,1.0 0 0 1 1.0,-1.0 z",
                    "M17.0,3.0 h3.0 a1.0,1.0 0 0 1 1.0,1.0 v3.0 a1.0,1.0 0 0 1 -1.0,1.0 h-3.0 a1.0,1.0 0 0 1 -1.0,-1.0 v-3.0 a1.0,1.0 0 0 1 1.0,-1.0 z",
                    "M4.0,16.0 h3.0 a1.0,1.0 0 0 1 1.0,1.0 v3.0 a1.0,1.0 0 0 1 -1.0,1.0 h-3.0 a1.0,1.0 0 0 1 -1.0,-1.0 v-3.0 a1.0,1.0 0 0 1 1.0,-1.0 z",
                    "M21 16h-3a2 2 0 0 0-2 2v3",
                    "M21 21v.01",
                    "M12 7v3a2 2 0 0 1-2 2H7",
                    "M3 12h.01",
                    "M12 3h.01",
                    "M12 16v.01",
                    "M16 12h1",
                    "M21 12v.01",
                    "M12 21v-1",
                ),
                mirror = false,
            ),
            "rectangle" to PathSpec(
                listOf(
                    "M4.0,5.0 h16.0 a2.0,2.0 0 0 1 2.0,2.0 v10.0 a2.0,2.0 0 0 1 -2.0,2.0 h-16.0 a2.0,2.0 0 0 1 -2.0,-2.0 v-10.0 a2.0,2.0 0 0 1 2.0,-2.0 z",
                ),
                mirror = false,
            ),
            "repeat" to PathSpec(
                listOf(
                    "m17 2 4 4-4 4",
                    "M3 11v-1a4 4 0 0 1 4-4h14",
                    "m7 22-4-4 4-4",
                    "M21 13v1a4 4 0 0 1-4 4H3",
                ),
                mirror = false,
            ),
            "screen_lock_portrait" to PathSpec(
                listOf(
                    "M5.0,11.0 h14.0 a2.0,2.0 0 0 1 2.0,2.0 v7.0 a2.0,2.0 0 0 1 -2.0,2.0 h-14.0 a2.0,2.0 0 0 1 -2.0,-2.0 v-7.0 a2.0,2.0 0 0 1 2.0,-2.0 z",
                    "M7 11V7a5 5 0 0 1 10 0v4",
                ),
                mirror = false,
            ),
            "screen_rotation" to PathSpec(
                listOf(
                    "M21 12a9 9 0 1 1-9-9c2.52 0 4.93 1 6.74 2.74L21 8",
                    "M21 3v5h-5",
                ),
                mirror = false,
            ),
            "screenshot" to PathSpec(
                listOf(
                    "M13.997 4a2 2 0 0 1 1.76 1.05l.486.9A2 2 0 0 0 18.003 7H20a2 2 0 0 1 2 2v9a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2V9a2 2 0 0 1 2-2h1.997a2 2 0 0 0 1.759-1.048l.489-.904A2 2 0 0 1 10.004 4z",
                    "M9.0,13.0 a3.0,3.0 0 1,0 6.0,0 a3.0,3.0 0 1,0 -6.0,0",
                ),
                mirror = false,
            ),
            "settings" to PathSpec(
                listOf(
                    "M9.671 4.136a2.34 2.34 0 0 1 4.659 0 2.34 2.34 0 0 0 3.319 1.915 2.34 2.34 0 0 1 2.33 4.033 2.34 2.34 0 0 0 0 3.831 2.34 2.34 0 0 1-2.33 4.033 2.34 2.34 0 0 0-3.319 1.915 2.34 2.34 0 0 1-4.659 0 2.34 2.34 0 0 0-3.32-1.915 2.34 2.34 0 0 1-2.33-4.033 2.34 2.34 0 0 0 0-3.831A2.34 2.34 0 0 1 6.35 6.051a2.34 2.34 0 0 0 3.319-1.915",
                    "M9.0,12.0 a3.0,3.0 0 1,0 6.0,0 a3.0,3.0 0 1,0 -6.0,0",
                ),
                mirror = false,
            ),
            "shield" to PathSpec(
                listOf(
                    "M20 13c0 5-3.5 7.5-7.66 8.95a1 1 0 0 1-.67-.01C7.5 20.5 4 18 4 13V6a1 1 0 0 1 1-1c2 0 4.5-1.2 6.24-2.72a1.17 1.17 0 0 1 1.52 0C14.51 3.81 17 5 19 5a1 1 0 0 1 1 1z",
                ),
                mirror = false,
            ),
            "shuffle" to PathSpec(
                listOf(
                    "m18 14 4 4-4 4",
                    "m18 2 4 4-4 4",
                    "M2 18h1.973a4 4 0 0 0 3.3-1.7l5.454-8.6a4 4 0 0 1 3.3-1.7H22",
                    "M2 6h1.972a4 4 0 0 1 3.6 2.2",
                    "M22 18h-6.041a4 4 0 0 1-3.3-1.8l-.359-.45",
                ),
                mirror = false,
            ),
            "speed" to PathSpec(
                listOf(
                    "m12 14 4-4",
                    "M3.34 19a10 10 0 1 1 17.32 0",
                ),
                mirror = false,
            ),
            "star" to PathSpec(
                listOf(
                    "M11.525 2.295a.53.53 0 0 1 .95 0l2.31 4.679a2.123 2.123 0 0 0 1.595 1.16l5.166.756a.53.53 0 0 1 .294.904l-3.736 3.638a2.123 2.123 0 0 0-.611 1.878l.882 5.14a.53.53 0 0 1-.771.56l-4.618-2.428a2.122 2.122 0 0 0-1.973 0L6.396 21.01a.53.53 0 0 1-.77-.56l.881-5.139a2.122 2.122 0 0 0-.611-1.879L2.16 9.795a.53.53 0 0 1 .294-.906l5.165-.755a2.122 2.122 0 0 0 1.597-1.16z",
                ),
                mirror = false,
            ),
            "star_border" to PathSpec(
                listOf(
                    "M11.525 2.295a.53.53 0 0 1 .95 0l2.31 4.679a2.123 2.123 0 0 0 1.595 1.16l5.166.756a.53.53 0 0 1 .294.904l-3.736 3.638a2.123 2.123 0 0 0-.611 1.878l.882 5.14a.53.53 0 0 1-.771.56l-4.618-2.428a2.122 2.122 0 0 0-1.973 0L6.396 21.01a.53.53 0 0 1-.77-.56l.881-5.139a2.122 2.122 0 0 0-.611-1.879L2.16 9.795a.53.53 0 0 1 .294-.906l5.165-.755a2.122 2.122 0 0 0 1.597-1.16z",
                ),
                mirror = false,
            ),
            "straighten" to PathSpec(
                listOf(
                    "M21.3 15.3a2.4 2.4 0 0 1 0 3.4l-2.6 2.6a2.4 2.4 0 0 1-3.4 0L2.7 8.7a2.41 2.41 0 0 1 0-3.4l2.6-2.6a2.41 2.41 0 0 1 3.4 0Z",
                    "m14.5 12.5 2-2",
                    "m11.5 9.5 2-2",
                    "m8.5 6.5 2-2",
                    "m17.5 15.5 2-2",
                ),
                mirror = false,
            ),
            "swipe" to PathSpec(
                listOf(
                    "M22 14a8 8 0 0 1-8 8",
                    "M18 11v-1a2 2 0 0 0-2-2a2 2 0 0 0-2 2",
                    "M14 10V9a2 2 0 0 0-2-2a2 2 0 0 0-2 2v1",
                    "M10 9.5V4a2 2 0 0 0-2-2a2 2 0 0 0-2 2v10",
                    "M18 11a2 2 0 1 1 4 0v3a8 8 0 0 1-8 8h-2c-2.8 0-4.5-.86-5.99-2.34l-3.6-3.6a2 2 0 0 1 2.83-2.82L7 15",
                ),
                mirror = false,
            ),
            "terminal" to PathSpec(
                listOf(
                    "m7 11 2-2-2-2",
                    "M11 13h4",
                    "M5.0,3.0 h14.0 a2.0,2.0 0 0 1 2.0,2.0 v14.0 a2.0,2.0 0 0 1 -2.0,2.0 h-14.0 a2.0,2.0 0 0 1 -2.0,-2.0 v-14.0 a2.0,2.0 0 0 1 2.0,-2.0 z",
                ),
                mirror = false,
            ),
            "text_fields" to PathSpec(
                listOf(
                    "M12 4v16",
                    "M4 7V5a1 1 0 0 1 1-1h14a1 1 0 0 1 1 1v2",
                    "M9 20h6",
                ),
                mirror = false,
            ),
            "timer" to PathSpec(
                listOf(
                    "M10,2 L14,2",
                    "M12,14 L15,11",
                    "M4.0,14.0 a8.0,8.0 0 1,0 16.0,0 a8.0,8.0 0 1,0 -16.0,0",
                ),
                mirror = false,
            ),
            "today" to PathSpec(
                listOf(
                    "M8 2v3",
                    "M16 2v3",
                    "M5.0,3.0 h14.0 a2.0,2.0 0 0 1 2.0,2.0 v14.0 a2.0,2.0 0 0 1 -2.0,2.0 h-14.0 a2.0,2.0 0 0 1 -2.0,-2.0 v-14.0 a2.0,2.0 0 0 1 2.0,-2.0 z",
                    "M3 9h18",
                ),
                mirror = false,
            ),
            "touch_app" to PathSpec(
                listOf(
                    "M22 14a8 8 0 0 1-8 8",
                    "M18 11v-1a2 2 0 0 0-2-2a2 2 0 0 0-2 2",
                    "M14 10V9a2 2 0 0 0-2-2a2 2 0 0 0-2 2v1",
                    "M10 9.5V4a2 2 0 0 0-2-2a2 2 0 0 0-2 2v10",
                    "M18 11a2 2 0 1 1 4 0v3a8 8 0 0 1-8 8h-2c-2.8 0-4.5-.86-5.99-2.34l-3.6-3.6a2 2 0 0 1 2.83-2.82L7 15",
                ),
                mirror = false,
            ),
            "tune" to PathSpec(
                listOf(
                    "M10 5H3",
                    "M12 19H3",
                    "M14 3v4",
                    "M16 17v4",
                    "M21 12h-9",
                    "M21 19h-5",
                    "M21 5h-7",
                    "M8 10v4",
                    "M8 12H3",
                ),
                mirror = false,
            ),
            "verified_user" to PathSpec(
                listOf(
                    "M3.85 8.62a4 4 0 0 1 4.78-4.77 4 4 0 0 1 6.74 0 4 4 0 0 1 4.78 4.78 4 4 0 0 1 0 6.74 4 4 0 0 1-4.77 4.78 4 4 0 0 1-6.75 0 4 4 0 0 1-4.78-4.77 4 4 0 0 1 0-6.76Z",
                    "m16 9-5.5 5.5L8 12",
                ),
                mirror = false,
            ),
            "widgets" to PathSpec(
                listOf(
                    "M4.0,3.0 h5.0 a1.0,1.0 0 0 1 1.0,1.0 v7.0 a1.0,1.0 0 0 1 -1.0,1.0 h-5.0 a1.0,1.0 0 0 1 -1.0,-1.0 v-7.0 a1.0,1.0 0 0 1 1.0,-1.0 z",
                    "M15.0,3.0 h5.0 a1.0,1.0 0 0 1 1.0,1.0 v3.0 a1.0,1.0 0 0 1 -1.0,1.0 h-5.0 a1.0,1.0 0 0 1 -1.0,-1.0 v-3.0 a1.0,1.0 0 0 1 1.0,-1.0 z",
                    "M15.0,12.0 h5.0 a1.0,1.0 0 0 1 1.0,1.0 v7.0 a1.0,1.0 0 0 1 -1.0,1.0 h-5.0 a1.0,1.0 0 0 1 -1.0,-1.0 v-7.0 a1.0,1.0 0 0 1 1.0,-1.0 z",
                    "M4.0,16.0 h5.0 a1.0,1.0 0 0 1 1.0,1.0 v3.0 a1.0,1.0 0 0 1 -1.0,1.0 h-5.0 a1.0,1.0 0 0 1 -1.0,-1.0 v-3.0 a1.0,1.0 0 0 1 1.0,-1.0 z",
                ),
                mirror = false,
            ),
            "window" to PathSpec(
                listOf(
                    "M4.0,4.0 h16.0 a2.0,2.0 0 0 1 2.0,2.0 v12.0 a2.0,2.0 0 0 1 -2.0,2.0 h-16.0 a2.0,2.0 0 0 1 -2.0,-2.0 v-12.0 a2.0,2.0 0 0 1 2.0,-2.0 z",
                    "M6 8h.01",
                    "M10 8h.01",
                    "M14 8h.01",
                ),
                mirror = false,
            ),
            "arrow_back" to PathSpec(
                listOf(
                    "m12 19-7-7 7-7",
                    "M19 12H5",
                ),
                mirror = true,
            ),
            "arrow_downward" to PathSpec(
                listOf(
                    "M12 5v14",
                    "m19 12-7 7-7-7",
                ),
                mirror = false,
            ),
            "arrow_forward" to PathSpec(
                listOf(
                    "M5 12h14",
                    "m12 5 7 7-7 7",
                ),
                mirror = true,
            ),
            "arrow_outward" to PathSpec(
                listOf(
                    "M7 7h10v10",
                    "M7 17 17 7",
                ),
                mirror = false,
            ),
            "arrow_upward" to PathSpec(
                listOf(
                    "m5 12 7-7 7 7",
                    "M12 19V5",
                ),
                mirror = false,
            ),
            "chevron_right" to PathSpec(
                listOf(
                    "m9 18 6-6-6-6",
                ),
                mirror = true,
            ),
            "compare_arrows" to PathSpec(
                listOf(
                    "M8 3 4 7l4 4",
                    "M4 7h16",
                    "m16 21 4-4-4-4",
                    "M20 17H4",
                ),
                mirror = false,
            ),
            "expand_less" to PathSpec(
                listOf(
                    "m18 15-6-6-6 6",
                ),
                mirror = false,
            ),
            "expand_more" to PathSpec(
                listOf(
                    "m6 9 6 6 6-6",
                ),
                mirror = false,
            ),
            "home" to PathSpec(
                listOf(
                    "M15 21v-8a1 1 0 0 0-1-1h-4a1 1 0 0 0-1 1v8",
                    "M3 10a2 2 0 0 1 .709-1.528l7-6a2 2 0 0 1 2.582 0l7 6A2 2 0 0 1 21 10v9a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z",
                ),
                mirror = false,
            ),
            "swap_horiz" to PathSpec(
                listOf(
                    "M8 3 4 7l4 4",
                    "M4 7h16",
                    "m16 21 4-4-4-4",
                    "M20 17H4",
                ),
                mirror = false,
            ),
            "data_object" to PathSpec(
                listOf(
                    "M8 3H7a2 2 0 0 0-2 2v5a2 2 0 0 1-2 2 2 2 0 0 1 2 2v5c0 1.1.9 2 2 2h1",
                    "M16 21h1a2 2 0 0 0 2-2v-5c0-1.1.9-2 2-2a2 2 0 0 1-2-2V5a2 2 0 0 0-2-2h-1",
                ),
                mirror = false,
            ),
            "format_bold" to PathSpec(
                listOf(
                    "M6 12h9a4 4 0 010 8H7a1 1 0 01-1-1V5a1 1 0 011-1h7a4 4 0 010 8",
                ),
                mirror = false,
            ),
            "format_italic" to PathSpec(
                listOf(
                    "M19,4 L10,4",
                    "M14,20 L5,20",
                    "M15,4 L9,20",
                ),
                mirror = false,
            ),
            "format_quote" to PathSpec(
                listOf(
                    "M16 3a2 2 0 0 0-2 2v6a2 2 0 0 0 2 2 1 1 0 0 1 1 1v1a2 2 0 0 1-2 2 1 1 0 0 0-1 1v2a1 1 0 0 0 1 1 6 6 0 0 0 6-6V5a2 2 0 0 0-2-2z",
                    "M5 3a2 2 0 0 0-2 2v6a2 2 0 0 0 2 2 1 1 0 0 1 1 1v1a2 2 0 0 1-2 2 1 1 0 0 0-1 1v2a1 1 0 0 0 1 1 6 6 0 0 0 6-6V5a2 2 0 0 0-2-2z",
                ),
                mirror = false,
            ),
            "format_strikethrough" to PathSpec(
                listOf(
                    "M16 4H9a3 3 0 0 0-2.83 4",
                    "M14 12a4 4 0 0 1 0 8H6",
                    "M4,12 L20,12",
                ),
                mirror = false,
            ),
            "check" to PathSpec(
                listOf(
                    "M20 6 9 17l-5-5",
                ),
                mirror = false,
            ),
            "check_circle" to PathSpec(
                listOf(
                    "M2.0,12.0 a10.0,10.0 0 1,0 20.0,0 a10.0,10.0 0 1,0 -20.0,0",
                    "m16 9-5.5 5.5L8 12",
                ),
                mirror = false,
            ),
            "checklist" to PathSpec(
                listOf(
                    "M13 5h8",
                    "M13 12h8",
                    "M13 19h8",
                    "m3 17 2 2 4-4",
                    "m3 7 2 2 4-4",
                ),
                mirror = false,
            ),
            "close" to PathSpec(
                listOf(
                    "M18 6 6 18",
                    "m6 6 12 12",
                ),
                mirror = false,
            ),
            "clear_all" to PathSpec(
                listOf(
                    "M16 5H3",
                    "M11 12H3",
                    "M16 19H3",
                    "m15.5 9.5 5 5",
                    "m20.5 9.5-5 5",
                ),
                mirror = false,
            ),
            "content_copy" to PathSpec(
                listOf(
                    "M10.0,8.0 h10.0 a2.0,2.0 0 0 1 2.0,2.0 v10.0 a2.0,2.0 0 0 1 -2.0,2.0 h-10.0 a2.0,2.0 0 0 1 -2.0,-2.0 v-10.0 a2.0,2.0 0 0 1 2.0,-2.0 z",
                    "M4 16c-1.1 0-2-.9-2-2V4c0-1.1.9-2 2-2h10c1.1 0 2 .9 2 2",
                ),
                mirror = false,
            ),
            "content_paste" to PathSpec(
                listOf(
                    "M12 14h8",
                    "M16 4h2a2 2 0 012 2v2.37",
                    "m17 17 3-3-3-3",
                    "M8 4H6a2 2 0 00-2 2v14a2 2 0 002 2h12a2 2 0 002-2v-.37",
                    "M9.0,2.0 h6.0 a1.0,1.0 0 0 1 1.0,1.0 v2.0 a1.0,1.0 0 0 1 -1.0,1.0 h-6.0 a1.0,1.0 0 0 1 -1.0,-1.0 v-2.0 a1.0,1.0 0 0 1 1.0,-1.0 z",
                ),
                mirror = false,
            ),
            "delete" to PathSpec(
                listOf(
                    "M10 11v6",
                    "M14 11v6",
                    "M19 6v14a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V6",
                    "M3 6h18",
                    "M8 6V4a2 2 0 0 1 2-2h4a2 2 0 0 1 2 2v2",
                ),
                mirror = false,
            ),
            "do_not_disturb_on" to PathSpec(
                listOf(
                    "M10.268 21a2 2 0 0 0 3.464 0",
                    "M17 17H4a1 1 0 0 1-.74-1.673C4.59 13.956 6 12.499 6 8a6 6 0 0 1 .258-1.742",
                    "m2 2 20 20",
                    "M8.668 3.01A6 6 0 0 1 18 8c0 2.687.77 4.653 1.707 6.05",
                ),
                mirror = false,
            ),
            "edit" to PathSpec(
                listOf(
                    "M21.174 6.812a1 1 0 0 0-3.986-3.987L3.842 16.174a2 2 0 0 0-.5.83l-1.321 4.352a.5.5 0 0 0 .623.622l4.353-1.32a2 2 0 0 0 .83-.497z",
                    "m15 5 4 4",
                ),
                mirror = false,
            ),
            "favorite_border" to PathSpec(
                listOf(
                    "M2 9.5a5.5 5.5 0 0 1 9.591-3.676.56.56 0 0 0 .818 0A5.49 5.49 0 0 1 22 9.5c0 2.29-1.5 4-3 5.5l-5.492 5.313a2 2 0 0 1-3 .019L5 15c-1.5-1.5-3-3.2-3-5.5",
                ),
                mirror = false,
            ),
            "file_download" to PathSpec(
                listOf(
                    "M6 22a2 2 0 0 1-2-2V4a2 2 0 0 1 2-2h8a2.4 2.4 0 0 1 1.704.706l3.588 3.588A2.4 2.4 0 0 1 20 8v12a2 2 0 0 1-2 2z",
                    "M14 2v5a1 1 0 0 0 1 1h5",
                    "M12 18v-6",
                    "m9 15 3 3 3-3",
                ),
                mirror = false,
            ),
            "file_open" to PathSpec(
                listOf(
                    "m6 14 1.5-2.9A2 2 0 0 1 9.24 10H20a2 2 0 0 1 1.94 2.5l-1.54 6a2 2 0 0 1-1.95 1.5H4a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h3.9a2 2 0 0 1 1.69.9l.81 1.2a2 2 0 0 0 1.67.9H18a2 2 0 0 1 2 2v2",
                ),
                mirror = false,
            ),
            "filter_9_plus" to PathSpec(
                listOf(
                    "M10 20a1 1 0 0 0 .553.895l2 1A1 1 0 0 0 14 21v-7a2 2 0 0 1 .517-1.341L21.74 4.67A1 1 0 0 0 21 3H3a1 1 0 0 0-.742 1.67l7.225 7.989A2 2 0 0 1 10 14z",
                ),
                mirror = false,
            ),
            "fit_screen" to PathSpec(
                listOf(
                    "M8 3H5a2 2 0 0 0-2 2v3",
                    "M21 8V5a2 2 0 0 0-2-2h-3",
                    "M3 16v3a2 2 0 0 0 2 2h3",
                    "M16 21h3a2 2 0 0 0 2-2v-3",
                ),
                mirror = false,
            ),
            "flip_to_front" to PathSpec(
                listOf(
                    "M12.83 2.18a2 2 0 0 0-1.66 0L2.6 6.08a1 1 0 0 0 0 1.83l8.58 3.91a2 2 0 0 0 1.66 0l8.58-3.9a1 1 0 0 0 0-1.83z",
                    "M2 12a1 1 0 0 0 .58.91l8.6 3.91a2 2 0 0 0 1.65 0l8.58-3.9A1 1 0 0 0 22 12",
                    "M2 17a1 1 0 0 0 .58.91l8.6 3.91a2 2 0 0 0 1.65 0l8.58-3.9A1 1 0 0 0 22 17",
                ),
                mirror = false,
            ),
            "format_color_fill" to PathSpec(
                listOf(
                    "M11 7 6 2",
                    "M18.992 12H2.041",
                    "M21.145 18.38A3.34 3.34 0 0 1 20 16.5a3.3 3.3 0 0 1-1.145 1.88c-.575.46-.855 1.02-.855 1.595A2 2 0 0 0 20 22a2 2 0 0 0 2-2.025c0-.58-.285-1.13-.855-1.595",
                    "m8.5 4.5 2.148-2.148a1.205 1.205 0 0 1 1.704 0l7.296 7.296a1.205 1.205 0 0 1 0 1.704l-7.592 7.592a3.615 3.615 0 0 1-5.112 0l-3.888-3.888a3.615 3.615 0 0 1 0-5.112L5.67 7.33",
                ),
                mirror = false,
            ),
            "format_list_bulleted" to PathSpec(
                listOf(
                    "M3 5h.01",
                    "M3 12h.01",
                    "M3 19h.01",
                    "M8 5h13",
                    "M8 12h13",
                    "M8 19h13",
                ),
                mirror = true,
            ),
            "history" to PathSpec(
                listOf(
                    "M3 12a9 9 0 1 0 9-9 9.75 9.75 0 0 0-6.74 2.74L3 8",
                    "M3 3v5h5",
                    "M12 7v5l4 2",
                ),
                mirror = false,
            ),
            "layers" to PathSpec(
                listOf(
                    "M12.83 2.18a2 2 0 0 0-1.66 0L2.6 6.08a1 1 0 0 0 0 1.83l8.58 3.91a2 2 0 0 0 1.66 0l8.58-3.9a1 1 0 0 0 0-1.83z",
                    "M2 12a1 1 0 0 0 .58.91l8.6 3.91a2 2 0 0 0 1.65 0l8.58-3.9A1 1 0 0 0 22 12",
                    "M2 17a1 1 0 0 0 .58.91l8.6 3.91a2 2 0 0 0 1.65 0l8.58-3.9A1 1 0 0 0 22 17",
                ),
                mirror = false,
            ),
            "layers_clear" to PathSpec(
                listOf(
                    "M12.83 2.18a2 2 0 0 0-1.66 0L2.6 6.08a1 1 0 0 0 0 1.83l8.58 3.91a2 2 0 0 0 1.66 0l8.58-3.9a1 1 0 0 0 0-1.83z",
                    "M2 12a1 1 0 0 0 .58.91l8.6 3.91a2 2 0 0 0 1.65 0l8.58-3.9A1 1 0 0 0 22 12",
                    "M2 17a1 1 0 0 0 .58.91l8.6 3.91a2 2 0 0 0 1.65 0l8.58-3.9A1 1 0 0 0 22 17",
                ),
                mirror = false,
            ),
            "library_books" to PathSpec(
                listOf(
                    "m16 6 4 14",
                    "M12 6v14",
                    "M8 8v12",
                    "M4 4v16",
                ),
                mirror = true,
            ),
            "link" to PathSpec(
                listOf(
                    "M10 13a5 5 0 0 0 7.54.54l3-3a5 5 0 0 0-7.07-7.07l-1.72 1.71",
                    "M14 11a5 5 0 0 0-7.54-.54l-3 3a5 5 0 0 0 7.07 7.07l1.71-1.71",
                ),
                mirror = false,
            ),
            "list" to PathSpec(
                listOf(
                    "M3 5h.01",
                    "M3 12h.01",
                    "M3 19h.01",
                    "M8 5h13",
                    "M8 12h13",
                    "M8 19h13",
                ),
                mirror = true,
            ),
            "lock" to PathSpec(
                listOf(
                    "M5.0,11.0 h14.0 a2.0,2.0 0 0 1 2.0,2.0 v7.0 a2.0,2.0 0 0 1 -2.0,2.0 h-14.0 a2.0,2.0 0 0 1 -2.0,-2.0 v-7.0 a2.0,2.0 0 0 1 2.0,-2.0 z",
                    "M7 11V7a5 5 0 0 1 10 0v4",
                ),
                mirror = false,
            ),
            "lock_open" to PathSpec(
                listOf(
                    "M5.0,11.0 h14.0 a2.0,2.0 0 0 1 2.0,2.0 v7.0 a2.0,2.0 0 0 1 -2.0,2.0 h-14.0 a2.0,2.0 0 0 1 -2.0,-2.0 v-7.0 a2.0,2.0 0 0 1 2.0,-2.0 z",
                    "M7 11V7a5 5 0 0 1 9.9-1",
                ),
                mirror = false,
            ),
            "menu" to PathSpec(
                listOf(
                    "M4 5h16",
                    "M4 12h16",
                    "M4 19h16",
                ),
                mirror = false,
            ),
            "more_horiz" to PathSpec(
                listOf(
                    "M11.0,12.0 a1.0,1.0 0 1,0 2.0,0 a1.0,1.0 0 1,0 -2.0,0",
                    "M18.0,12.0 a1.0,1.0 0 1,0 2.0,0 a1.0,1.0 0 1,0 -2.0,0",
                    "M4.0,12.0 a1.0,1.0 0 1,0 2.0,0 a1.0,1.0 0 1,0 -2.0,0",
                ),
                mirror = false,
            ),
            "more_vert" to PathSpec(
                listOf(
                    "M11.0,12.0 a1.0,1.0 0 1,0 2.0,0 a1.0,1.0 0 1,0 -2.0,0",
                    "M11.0,5.0 a1.0,1.0 0 1,0 2.0,0 a1.0,1.0 0 1,0 -2.0,0",
                    "M11.0,19.0 a1.0,1.0 0 1,0 2.0,0 a1.0,1.0 0 1,0 -2.0,0",
                ),
                mirror = false,
            ),
            "open_in_full" to PathSpec(
                listOf(
                    "M15 3h6v6",
                    "m21 3-7 7",
                    "m3 21 7-7",
                    "M9 21H3v-6",
                ),
                mirror = false,
            ),
            "open_in_new" to PathSpec(
                listOf(
                    "M15 3h6v6",
                    "M10 14 21 3",
                    "M18 13v6a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2h6",
                ),
                mirror = true,
            ),
            "open_with" to PathSpec(
                listOf(
                    "M12 2v20",
                    "m15 19-3 3-3-3",
                    "m19 9 3 3-3 3",
                    "M2 12h20",
                    "m5 9-3 3 3 3",
                    "m9 5 3-3 3 3",
                ),
                mirror = false,
            ),
            "push_pin" to PathSpec(
                listOf(
                    "M12 17v5",
                    "M9 10.76a2 2 0 0 1-1.11 1.79l-1.78.9A2 2 0 0 0 5 15.24V16a1 1 0 0 0 1 1h12a1 1 0 0 0 1-1v-.76a2 2 0 0 0-1.11-1.79l-1.78-.9A2 2 0 0 1 15 10.76V7a1 1 0 0 1 1-1 2 2 0 0 0 0-4H8a2 2 0 0 0 0 4 1 1 0 0 1 1 1z",
                ),
                mirror = false,
            ),
            "radio_button_checked" to PathSpec(
                listOf(
                    "M11.0,12.0 a1.0,1.0 0 1,0 2.0,0 a1.0,1.0 0 1,0 -2.0,0",
                    "M2.0,12.0 a10.0,10.0 0 1,0 20.0,0 a10.0,10.0 0 1,0 -20.0,0",
                ),
                mirror = false,
            ),
            "radio_button_unchecked" to PathSpec(
                listOf(
                    "M2.0,12.0 a10.0,10.0 0 1,0 20.0,0 a10.0,10.0 0 1,0 -20.0,0",
                ),
                mirror = false,
            ),
            "redo" to PathSpec(
                listOf(
                    "m15 14 5-5-5-5",
                    "M20 9H9.5A5.5 5.5 0 0 0 4 14.5A5.5 5.5 0 0 0 9.5 20H13",
                ),
                mirror = true,
            ),
            "refresh" to PathSpec(
                listOf(
                    "M3 12a9 9 0 0 1 9-9 9.75 9.75 0 0 1 6.74 2.74L21 8",
                    "M21 3v5h-5",
                    "M21 12a9 9 0 0 1-9 9 9.75 9.75 0 0 1-6.74-2.74L3 16",
                    "M8 16H3v5",
                ),
                mirror = false,
            ),
            "remove" to PathSpec(
                listOf(
                    "M5 12h14",
                ),
                mirror = false,
            ),
            "restart_alt" to PathSpec(
                listOf(
                    "M3 12a9 9 0 1 0 9-9 9.75 9.75 0 0 0-6.74 2.74L3 8",
                    "M3 3v5h5",
                ),
                mirror = false,
            ),
            "restore" to PathSpec(
                listOf(
                    "M3 12a9 9 0 1 0 9-9 9.75 9.75 0 0 0-6.74 2.74L3 8",
                    "M3 3v5h5",
                    "M12 7v5l4 2",
                ),
                mirror = false,
            ),
            "save" to PathSpec(
                listOf(
                    "M15.2 3a2 2 0 0 1 1.4.6l3.8 3.8a2 2 0 0 1 .6 1.4V19a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2z",
                    "M17 21v-7a1 1 0 0 0-1-1H8a1 1 0 0 0-1 1v7",
                    "M7 3v4a1 1 0 0 0 1 1h7",
                ),
                mirror = false,
            ),
            "save_alt" to PathSpec(
                listOf(
                    "M15.2 3a2 2 0 0 1 1.4.6l3.8 3.8a2 2 0 0 1 .6 1.4V19a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2z",
                    "M17 21v-7a1 1 0 0 0-1-1H8a1 1 0 0 0-1 1v7",
                    "M7 3v4a1 1 0 0 0 1 1h7",
                ),
                mirror = false,
            ),
            "search" to PathSpec(
                listOf(
                    "m21 21-4.34-4.34",
                    "M3.0,11.0 a8.0,8.0 0 1,0 16.0,0 a8.0,8.0 0 1,0 -16.0,0",
                ),
                mirror = false,
            ),
            "search_off" to PathSpec(
                listOf(
                    "m13.5 8.5-5 5",
                    "m8.5 8.5 5 5",
                    "M3.0,11.0 a8.0,8.0 0 1,0 16.0,0 a8.0,8.0 0 1,0 -16.0,0",
                    "m21 21-4.3-4.3",
                ),
                mirror = false,
            ),
            "select_all" to PathSpec(
                listOf(
                    "M14 21h1",
                    "M14 3h1",
                    "M19 3a2 2 0 0 1 2 2",
                    "M21 14v1",
                    "M21 19a2 2 0 0 1-2 2",
                    "M21 9v1",
                    "M3 14v1",
                    "M3 9v1",
                    "M5 21a2 2 0 0 1-2-2",
                    "M5 3a2 2 0 0 0-2 2",
                    "M7 12h10",
                    "M7 16h6",
                    "M7 8h8",
                    "M9 21h1",
                    "M9 3h1",
                ),
                mirror = false,
            ),
            "settings_backup_restore" to PathSpec(
                listOf(
                    "M3 12a9 9 0 1 0 9-9 9.75 9.75 0 0 0-6.74 2.74L3 8",
                    "M3 3v5h5",
                    "M12 7v5l4 2",
                ),
                mirror = false,
            ),
            "share" to PathSpec(
                listOf(
                    "M12 2v13",
                    "m16 6-4-4-4 4",
                    "M4 12v8a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2v-8",
                ),
                mirror = false,
            ),
            "shortcut" to PathSpec(
                listOf(
                    "M21 13v6a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h6",
                    "m21 3-9 9",
                    "M15 3h6v6",
                ),
                mirror = true,
            ),
            "sort_by_alpha" to PathSpec(
                listOf(
                    "m3 16 4 4 4-4",
                    "M7 20V4",
                    "M20 8h-5",
                    "M15 10V6.5a2.5 2.5 0 0 1 5 0V10",
                    "M15 14h5l-5 6h5",
                ),
                mirror = false,
            ),
            "undo" to PathSpec(
                listOf(
                    "M9 14 4 9l5-5",
                    "M4 9h10.5a5.5 5.5 0 0 1 5.5 5.5a5.5 5.5 0 0 1-5.5 5.5H11",
                ),
                mirror = true,
            ),
            "upload" to PathSpec(
                listOf(
                    "M12 3v12",
                    "m17 8-5-5-5 5",
                    "M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4",
                ),
                mirror = false,
            ),
            "vertical_align_bottom" to PathSpec(
                listOf(
                    "M7.0,12.0 h10.0 a2.0,2.0 0 0 1 2.0,2.0 v2.0 a2.0,2.0 0 0 1 -2.0,2.0 h-10.0 a2.0,2.0 0 0 1 -2.0,-2.0 v-2.0 a2.0,2.0 0 0 1 2.0,-2.0 z",
                    "M9.0,2.0 h6.0 a2.0,2.0 0 0 1 2.0,2.0 v2.0 a2.0,2.0 0 0 1 -2.0,2.0 h-6.0 a2.0,2.0 0 0 1 -2.0,-2.0 v-2.0 a2.0,2.0 0 0 1 2.0,-2.0 z",
                    "M2 22h20",
                ),
                mirror = false,
            ),
            "vertical_align_top" to PathSpec(
                listOf(
                    "M7.0,16.0 h10.0 a2.0,2.0 0 0 1 2.0,2.0 v2.0 a2.0,2.0 0 0 1 -2.0,2.0 h-10.0 a2.0,2.0 0 0 1 -2.0,-2.0 v-2.0 a2.0,2.0 0 0 1 2.0,-2.0 z",
                    "M9.0,6.0 h6.0 a2.0,2.0 0 0 1 2.0,2.0 v2.0 a2.0,2.0 0 0 1 -2.0,2.0 h-6.0 a2.0,2.0 0 0 1 -2.0,-2.0 v-2.0 a2.0,2.0 0 0 1 2.0,-2.0 z",
                    "M2 2h20",
                ),
                mirror = false,
            ),
            "visibility" to PathSpec(
                listOf(
                    "M2.062 12.348a1 1 0 0 1 0-.696 10.75 10.75 0 0 1 19.876 0 1 1 0 0 1 0 .696 10.75 10.75 0 0 1-19.876 0",
                    "M9.0,12.0 a3.0,3.0 0 1,0 6.0,0 a3.0,3.0 0 1,0 -6.0,0",
                ),
                mirror = false,
            ),
            "visibility_off" to PathSpec(
                listOf(
                    "M10.733 5.076a10.744 10.744 0 0 1 11.205 6.575 1 1 0 0 1 0 .696 10.747 10.747 0 0 1-1.444 2.49",
                    "M14.084 14.158a3 3 0 0 1-4.242-4.242",
                    "M17.479 17.499a10.75 10.75 0 0 1-15.417-5.151 1 1 0 0 1 0-.696 10.75 10.75 0 0 1 4.446-5.143",
                    "m2 2 20 20",
                ),
                mirror = false,
            ),
            "warning" to PathSpec(
                listOf(
                    "m21.73 18-8-14a2 2 0 0 0-3.48 0l-8 14A2 2 0 0 0 4 21h16a2 2 0 0 0 1.73-3",
                    "M12 9v4",
                    "M12 17h.01",
                ),
                mirror = false,
            ),
            "fast_forward" to PathSpec(
                listOf(
                    "M12 6a2 2 0 0 1 3.414-1.414l6 6a2 2 0 0 1 0 2.828l-6 6A2 2 0 0 1 12 18z",
                    "M2 6a2 2 0 0 1 3.414-1.414l6 6a2 2 0 0 1 0 2.828l-6 6A2 2 0 0 1 2 18z",
                ),
                mirror = true,
            ),
            "movie" to PathSpec(
                listOf(
                    "m12.296 3.464 3.02 3.956",
                    "M20.2 6 3 11l-.9-2.4c-.3-1.1.3-2.2 1.3-2.5l13.5-4c1.1-.3 2.2.3 2.5 1.3z",
                    "M3 11h18v8a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z",
                    "m6.18 5.276 3.1 3.899",
                ),
                mirror = false,
            ),
            "music_note" to PathSpec(
                listOf(
                    "M21 16V3a1 1 0 0 0-1.28-.96l-10 2.917a1 1 0 0 0-.72.96V19",
                    "M15.0,16.0 a3.0,3.0 0 1,0 6.0,0 a3.0,3.0 0 1,0 -6.0,0",
                    "M3.0,19.0 a3.0,3.0 0 1,0 6.0,0 a3.0,3.0 0 1,0 -6.0,0",
                ),
                mirror = false,
            ),
            "pause" to PathSpec(
                listOf(
                    "M15.0,3.0 h3.0 a1.0,1.0 0 0 1 1.0,1.0 v16.0 a1.0,1.0 0 0 1 -1.0,1.0 h-3.0 a1.0,1.0 0 0 1 -1.0,-1.0 v-16.0 a1.0,1.0 0 0 1 1.0,-1.0 z",
                    "M6.0,3.0 h3.0 a1.0,1.0 0 0 1 1.0,1.0 v16.0 a1.0,1.0 0 0 1 -1.0,1.0 h-3.0 a1.0,1.0 0 0 1 -1.0,-1.0 v-16.0 a1.0,1.0 0 0 1 1.0,-1.0 z",
                ),
                mirror = false,
            ),
            "photo_library" to PathSpec(
                listOf(
                    "m22 11-1.296-1.296a2.4 2.4 0 0 0-3.408 0L11 16",
                    "M4 8a2 2 0 0 0-2 2v10a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2",
                    "M12.0,7.0 a1.0,1.0 0 1,0 2.0,0 a1.0,1.0 0 1,0 -2.0,0",
                    "M10.0,2.0 h10.0 a2.0,2.0 0 0 1 2.0,2.0 v10.0 a2.0,2.0 0 0 1 -2.0,2.0 h-10.0 a2.0,2.0 0 0 1 -2.0,-2.0 v-10.0 a2.0,2.0 0 0 1 2.0,-2.0 z",
                ),
                mirror = false,
            ),
            "play_arrow" to PathSpec(
                listOf(
                    "M5 5a2 2 0 0 1 3.008-1.728l11.997 6.998a2 2 0 0 1 .003 3.458l-12 7A2 2 0 0 1 5 19z",
                ),
                mirror = false,
            ),
            "playlist_add" to PathSpec(
                listOf(
                    "M16 5H3",
                    "M11 12H3",
                    "M16 19H3",
                    "M18 9v6",
                    "M21 12h-6",
                ),
                mirror = true,
            ),
            "skip_next" to PathSpec(
                listOf(
                    "M21 4v16",
                    "M6.029 4.285A2 2 0 0 0 3 6v12a2 2 0 0 0 3.029 1.715l9.997-5.998a2 2 0 0 0 .003-3.432z",
                ),
                mirror = true,
            ),
            "skip_previous" to PathSpec(
                listOf(
                    "M17.971 4.285A2 2 0 0 1 21 6v12a2 2 0 0 1-3.029 1.715l-9.997-5.998a2 2 0 0 1-.003-3.432z",
                    "M3 20V4",
                ),
                mirror = true,
            ),
            "stop_circle" to PathSpec(
                listOf(
                    "M2.0,12.0 a10.0,10.0 0 1,0 20.0,0 a10.0,10.0 0 1,0 -20.0,0",
                    "M10.0,9.0 h4.0 a1.0,1.0 0 0 1 1.0,1.0 v4.0 a1.0,1.0 0 0 1 -1.0,1.0 h-4.0 a1.0,1.0 0 0 1 -1.0,-1.0 v-4.0 a1.0,1.0 0 0 1 1.0,-1.0 z",
                ),
                mirror = false,
            ),
            "volume_off" to PathSpec(
                listOf(
                    "M11 4.702a.7.7 0 0 0-1.203-.498L6.413 7.587A1.4 1.4 0 0 1 5.416 8H3a1 1 0 0 0-1 1v6a1 1 0 0 0 1 1h2.416a1.4 1.4 0 0 1 .997.413l3.383 3.384A.7.7 0 0 0 11 19.298z",
                    "m16.5 14.5 5-5",
                    "m16.5 9.5 5 5",
                ),
                mirror = true,
            ),
            "volume_up" to PathSpec(
                listOf(
                    "M11 4.702a.705.705 0 0 0-1.203-.498L6.413 7.587A1.4 1.4 0 0 1 5.416 8H3a1 1 0 0 0-1 1v6a1 1 0 0 0 1 1h2.416a1.4 1.4 0 0 1 .997.413l3.383 3.384A.705.705 0 0 0 11 19.298z",
                    "M16 9a5 5 0 0 1 0 6",
                    "M19.364 18.364a9 9 0 0 0 0-12.728",
                ),
                mirror = true,
            ),
            "call" to PathSpec(
                listOf(
                    "M13.832 16.568a1 1 0 0 0 1.213-.303l.355-.465A2 2 0 0 1 17 15h3a2 2 0 0 1 2 2v3a2 2 0 0 1-2 2A18 18 0 0 1 2 4a2 2 0 0 1 2-2h3a2 2 0 0 1 2 2v3a2 2 0 0 1-.8 1.6l-.468.351a1 1 0 0 0-.292 1.233 14 14 0 0 0 6.392 6.384",
                ),
                mirror = false,
            ),
            "mail" to PathSpec(
                listOf(
                    "m22 7-8.991 5.727a2 2 0 0 1-2.009 0L2 7",
                    "M4.0,4.0 h16.0 a2.0,2.0 0 0 1 2.0,2.0 v12.0 a2.0,2.0 0 0 1 -2.0,2.0 h-16.0 a2.0,2.0 0 0 1 -2.0,-2.0 v-12.0 a2.0,2.0 0 0 1 2.0,-2.0 z",
                ),
                mirror = false,
            ),
            "message" to PathSpec(
                listOf(
                    "M2.992 16.342a2 2 0 0 1 .094 1.167l-1.065 3.29a1 1 0 0 0 1.236 1.168l3.413-.998a2 2 0 0 1 1.099.092 10 10 0 1 0-4.777-4.719",
                ),
                mirror = true,
            ),
            "mic" to PathSpec(
                listOf(
                    "M12 19v3",
                    "M19 10v2a7 7 0 0 1-14 0v-2",
                    "M12.0,2.0 h0.0 a3.0,3.0 0 0 1 3.0,3.0 v7.0 a3.0,3.0 0 0 1 -3.0,3.0 h-0.0 a3.0,3.0 0 0 1 -3.0,-3.0 v-7.0 a3.0,3.0 0 0 1 3.0,-3.0 z",
                ),
                mirror = false,
            ),
            "notifications" to PathSpec(
                listOf(
                    "M10.268 21a2 2 0 0 0 3.464 0",
                    "M3.262 15.326A1 1 0 0 0 4 17h16a1 1 0 0 0 .74-1.673C19.41 13.956 18 12.499 18 8A6 6 0 0 0 6 8c0 4.499-1.411 5.956-2.738 7.326",
                ),
                mirror = false,
            ),
            "notifications_active" to PathSpec(
                listOf(
                    "M10.268 21a2 2 0 0 0 3.464 0",
                    "M22 8c0-2.3-.8-4.3-2-6",
                    "M3.262 15.326A1 1 0 0 0 4 17h16a1 1 0 0 0 .74-1.673C19.41 13.956 18 12.499 18 8A6 6 0 0 0 6 8c0 4.499-1.411 5.956-2.738 7.326",
                    "M4 2C2.8 3.7 2 5.7 2 8",
                ),
                mirror = false,
            ),
            "notifications_off" to PathSpec(
                listOf(
                    "M10.268 21a2 2 0 0 0 3.464 0",
                    "M17 17H4a1 1 0 0 1-.74-1.673C4.59 13.956 6 12.499 6 8a6 6 0 0 1 .258-1.742",
                    "m2 2 20 20",
                    "M8.668 3.01A6 6 0 0 1 18 8c0 2.687.77 4.653 1.707 6.05",
                ),
                mirror = false,
            ),
            "public" to PathSpec(
                listOf(
                    "M2.0,12.0 a10.0,10.0 0 1,0 20.0,0 a10.0,10.0 0 1,0 -20.0,0",
                    "M12 2a14.5 14.5 0 0 0 0 20 14.5 14.5 0 0 0 0-20",
                    "M2 12h20",
                ),
                mirror = false,
            ),
            "signal_cellular_alt" to PathSpec(
                listOf(
                    "M2 20h.01",
                    "M7 20v-4",
                    "M12 20v-8",
                    "M17 20V8",
                    "M22 4v16",
                ),
                mirror = false,
            ),
            "web" to PathSpec(
                listOf(
                    "M2.0,12.0 a10.0,10.0 0 1,0 20.0,0 a10.0,10.0 0 1,0 -20.0,0",
                    "M12 2a14.5 14.5 0 0 0 0 20 14.5 14.5 0 0 0 0-20",
                    "M2 12h20",
                ),
                mirror = false,
            ),
            "wifi" to PathSpec(
                listOf(
                    "M12 20h.01",
                    "M2 8.82a15 15 0 0 1 20 0",
                    "M5 12.859a10 10 0 0 1 14 0",
                    "M8.5 16.429a5 5 0 0 1 7 0",
                ),
                mirror = false,
            ),
            "wifi_tethering" to PathSpec(
                listOf(
                    "M12 20h.01",
                    "M2 8.82a15 15 0 0 1 20 0",
                    "M5 12.859a10 10 0 0 1 14 0",
                    "M8.5 16.429a5 5 0 0 1 7 0",
                ),
                mirror = false,
            ),
            "crop" to PathSpec(
                listOf(
                    "M6 2v14a2 2 0 0 0 2 2h14",
                    "M18 22V8a2 2 0 0 0-2-2H2",
                ),
                mirror = false,
            ),
            "crop_32" to PathSpec(
                listOf(
                    "M6 2v14a2 2 0 0 0 2 2h14",
                    "M18 22V8a2 2 0 0 0-2-2H2",
                ),
                mirror = false,
            ),
            "crop_free" to PathSpec(
                listOf(
                    "M6 2v14a2 2 0 0 0 2 2h14",
                    "M18 22V8a2 2 0 0 0-2-2H2",
                ),
                mirror = false,
            ),
            "crop_square" to PathSpec(
                listOf(
                    "M5.0,3.0 h14.0 a2.0,2.0 0 0 1 2.0,2.0 v14.0 a2.0,2.0 0 0 1 -2.0,2.0 h-14.0 a2.0,2.0 0 0 1 -2.0,-2.0 v-14.0 a2.0,2.0 0 0 1 2.0,-2.0 z",
                ),
                mirror = false,
            ),
            "date_range" to PathSpec(
                listOf(
                    "M8 2v3",
                    "M16 2v3",
                    "M5.0,3.0 h14.0 a2.0,2.0 0 0 1 2.0,2.0 v14.0 a2.0,2.0 0 0 1 -2.0,2.0 h-14.0 a2.0,2.0 0 0 1 -2.0,-2.0 v-14.0 a2.0,2.0 0 0 1 2.0,-2.0 z",
                    "M3 9h18",
                    "M8 13h.01",
                    "M12 13h.01",
                    "M16 13h.01",
                    "M8 17h.01",
                    "M12 17h.01",
                    "M16 17h.01",
                ),
                mirror = false,
            ),
            "flashlight_on" to PathSpec(
                listOf(
                    "M12 13v1",
                    "M17 2a1 1 0 0 1 1 1v4a3 3 0 0 1-.6 1.8l-.6.8A4 4 0 0 0 16 12v8a2 2 0 0 1-2 2H10a2 2 0 0 1-2-2v-8a4 4 0 0 0-.8-2.4l-.6-.8A3 3 0 0 1 6 7V3a1 1 0 0 1 1-1z",
                    "M6 6h12",
                ),
                mirror = false,
            ),
            "location_on" to PathSpec(
                listOf(
                    "M20 10c0 4.993-5.539 10.193-7.399 11.799a1 1 0 0 1-1.202 0C9.539 20.193 4 14.993 4 10a8 8 0 0 1 16 0",
                    "M9.0,10.0 a3.0,3.0 0 1,0 6.0,0 a3.0,3.0 0 1,0 -6.0,0",
                ),
                mirror = false,
            ),
            "power_settings_new" to PathSpec(
                listOf(
                    "M12 2v10",
                    "M18.4 6.6a9 9 0 1 1-12.77.04",
                ),
                mirror = false,
            ),
            "splitscreen" to PathSpec(
                listOf(
                    "M5.0,3.0 h14.0 a2.0,2.0 0 0 1 2.0,2.0 v14.0 a2.0,2.0 0 0 1 -2.0,2.0 h-14.0 a2.0,2.0 0 0 1 -2.0,-2.0 v-14.0 a2.0,2.0 0 0 1 2.0,-2.0 z",
                    "M12 3v18",
                ),
                mirror = true,
            ),
            "smartphone" to PathSpec(
                listOf(
                    "M8.0,2.0 h8.0 a2.0,2.0 0 0 1 2.0,2.0 v16.0 a2.0,2.0 0 0 1 -2.0,2.0 h-8.0 a2.0,2.0 0 0 1 -2.0,-2.0 v-16.0 a2.0,2.0 0 0 1 2.0,-2.0 z",
                    "M12 18h.01",
                ),
                mirror = false,
            ),
            "vibration" to PathSpec(
                listOf(
                    "m2 8 2 2-2 2 2 2-2 2",
                    "m22 8-2 2 2 2-2 2 2 2",
                    "M10.0,5.0 h4.0 a2.0,2.0 0 0 1 2.0,2.0 v10.0 a2.0,2.0 0 0 1 -2.0,2.0 h-4.0 a2.0,2.0 0 0 1 -2.0,-2.0 v-10.0 a2.0,2.0 0 0 1 2.0,-2.0 z",
                ),
                mirror = false,
            ),
            "view_carousel" to PathSpec(
                listOf(
                    "M2 3v18",
                    "M8.0,3.0 h8.0 a2.0,2.0 0 0 1 2.0,2.0 v14.0 a2.0,2.0 0 0 1 -2.0,2.0 h-8.0 a2.0,2.0 0 0 1 -2.0,-2.0 v-14.0 a2.0,2.0 0 0 1 2.0,-2.0 z",
                    "M22 3v18",
                ),
                mirror = false,
            ),
            "wallpaper" to PathSpec(
                listOf(
                    "M12 17v4",
                    "M8 21h8",
                    "m9 17 6.1-6.1a2 2 0 0 1 2.81.01L22 15",
                    "M6.0,9.0 a2.0,2.0 0 1,0 4.0,0 a2.0,2.0 0 1,0 -4.0,0",
                    "M4.0,3.0 h16.0 a2.0,2.0 0 0 1 2.0,2.0 v10.0 a2.0,2.0 0 0 1 -2.0,2.0 h-16.0 a2.0,2.0 0 0 1 -2.0,-2.0 v-10.0 a2.0,2.0 0 0 1 2.0,-2.0 z",
                ),
                mirror = false,
            ),
        )
    }
}
