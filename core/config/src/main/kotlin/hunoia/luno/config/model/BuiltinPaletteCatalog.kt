package hunoia.luno.config.model

import hunoia.luno.config.model.alert.AlertPalette
import hunoia.luno.config.model.alert.BuiltinAlertPalettes
import hunoia.luno.config.model.alert.GradientMode

/**
 * 内置调色板分类：只服务浏览 / 搜索与主题选择器，不写进 [AlertPalette]。
 * 自定义调色板统一归 [Custom]；彩虹是一条普通色表，归 [Mood]。
 */
enum class PaletteCategory {
    Terminal,
    ChineseTraditional,
    Museum,
    Nature,
    Mood,
    Custom,
}

/** 内置灵感库（中国传统色 / 名画 / 自然 / 泛化电影氛围），16 套终端主题之外的补充。 */
private fun extraBuiltinPalettes(): List<AlertPalette> = listOf(
    // 中国传统色：同一色系的明暗，走渐变；色数按风格收在 3–4。
    AlertPalette(
        "builtin_chinese_rouge",
        "胭脂",
        listOf(0xFFF2B8C1.toInt(), 0xFFE07A8B.toInt(), 0xFFA83E52.toInt(), 0xFF7E2A3A.toInt()),
        gradientMode = GradientMode.Srgb,
    ),
    AlertPalette(
        "builtin_chinese_moon",
        "月白",
        listOf(0xFFF4F8FB.toInt(), 0xFFDCE8F2.toInt(), 0xFF8FB3CC.toInt(), 0xFF6A8FA8.toInt()),
        gradientMode = GradientMode.Srgb,
    ),
    AlertPalette(
        "builtin_chinese_dai",
        "黛蓝",
        listOf(0xFFA8C0D6.toInt(), 0xFF6F93B8.toInt(), 0xFF456A94.toInt(), 0xFF2F4B6E.toInt()),
        gradientMode = GradientMode.Srgb,
    ),
    AlertPalette(
        "builtin_chinese_bamboo",
        "竹青",
        listOf(0xFFD3E3B8.toInt(), 0xFFA7C98B.toInt(), 0xFF7FAE6B.toInt(), 0xFF3E6340.toInt()),
        gradientMode = GradientMode.Srgb,
    ),
    AlertPalette(
        "builtin_chinese_qiuxiang",
        "秋香",
        listOf(0xFFE8DCA0.toInt(), 0xFFD6C56A.toInt(), 0xFF6E6126.toInt()),
        gradientMode = GradientMode.Srgb,
    ),
    AlertPalette(
        "builtin_chinese_lotus",
        "藕荷",
        listOf(0xFFF3E4F0.toInt(), 0xFFE2C6DE.toInt(), 0xFFA87FA8.toInt(), 0xFF8C5F8C.toInt()),
        gradientMode = GradientMode.Srgb,
    ),
    AlertPalette(
        "builtin_chinese_jiang",
        "绛紫",
        listOf(0xFFD7A9C8.toInt(), 0xFFB26A9B.toInt(), 0xFF8E427A.toInt(), 0xFF4A1E40.toInt()),
        gradientMode = GradientMode.Srgb,
    ),
    AlertPalette(
        "builtin_chinese_songhua",
        "松花",
        listOf(0xFFFBF3C8.toInt(), 0xFFF2E39A.toInt(), 0xFFA38C33.toInt()),
        gradientMode = GradientMode.Srgb,
    ),
    // 名画 / 博物馆（公有领域作品；名字只取画面意象）。构成是几何色块，保留硬分段。
    AlertPalette(
        "builtin_museum_starry",
        "星夜",
        listOf(
            0xFF10233F.toInt(),
            0xFF1B3A6B.toInt(),
            0xFF2E5A9A.toInt(),
            0xFF3B6FA8.toInt(),
            0xFF5B8BC9.toInt(),
            0xFFF2C94C.toInt(),
        ),
        gradientMode = GradientMode.Srgb,
    ),
    AlertPalette(
        "builtin_museum_waterlilies",
        "睡莲",
        listOf(0xFFE8D8C9.toInt(), 0xFFC7D8DF.toInt(), 0xFF9BB8C9.toInt(), 0xFF7A9E7E.toInt()),
        gradientMode = GradientMode.Srgb,
    ),
    AlertPalette(
        "builtin_museum_sunflowers",
        "向日葵",
        listOf(0xFFF7E6A8.toInt(), 0xFFF2C94C.toInt(), 0xFFE0A526.toInt(), 0xFF6E7F3A.toInt()),
        gradientMode = GradientMode.Srgb,
    ),
    AlertPalette(
        "builtin_museum_wave",
        "巨浪",
        listOf(
            0xFFF2E8D5.toInt(),
            0xFF7FB3D5.toInt(),
            0xFF3C7AB5.toInt(),
            0xFF1D4E89.toInt(),
            0xFF0E2A4A.toInt(),
        ),
        gradientMode = GradientMode.Srgb,
    ),
    AlertPalette(
        "builtin_museum_pearl",
        "珍珠少女",
        listOf(0xFFF2E9D8.toInt(), 0xFFD9C7A8.toInt(), 0xFF8FA6B8.toInt(), 0xFF556B7E.toInt()),
        gradientMode = GradientMode.Srgb,
    ),
    AlertPalette(
        "builtin_museum_mona",
        "旧画肖像",
        listOf(0xFFB8A37A.toInt(), 0xFF8C7A5A.toInt(), 0xFF6E5A3E.toInt(), 0xFF2A2418.toInt()),
        gradientMode = GradientMode.Srgb,
    ),
    AlertPalette(
        "builtin_museum_scream",
        "呐喊",
        listOf(
            0xFFF7D9A8.toInt(),
            0xFFF2A65A.toInt(),
            0xFFE07A3A.toInt(),
            0xFFB84A2E.toInt(),
            0xFF3A5A6E.toInt(),
        ),
        gradientMode = GradientMode.Srgb,
    ),
    AlertPalette(
        "builtin_museum_composition",
        "构成",
        listOf(0xFF1E1E1E.toInt(), 0xFFE04A3A.toInt(), 0xFFF2C94C.toInt(), 0xFF3A6EA5.toInt(), 0xFFF2F2F2.toInt()),
        gradientMode = GradientMode.HardBands,
    ),
    // 自然 / 季节：连续过渡为主。
    AlertPalette(
        "builtin_nature_sunset",
        "日落",
        listOf(
            0xFF2E1E3A.toInt(),
            0xFF6B3E5A.toInt(),
            0xFFFF6B35.toInt(),
            0xFFFFA45B.toInt(),
            0xFFF7C59F.toInt(),
        ),
        gradientMode = GradientMode.Srgb,
    ),
    AlertPalette(
        "builtin_nature_forest",
        "森林",
        listOf(
            0xFFD9E8C9.toInt(),
            0xFFA7C98B.toInt(),
            0xFF5C8A5A.toInt(),
            0xFF2F5A3E.toInt(),
            0xFF1E3B2A.toInt(),
        ),
        gradientMode = GradientMode.Srgb,
    ),
    AlertPalette(
        "builtin_nature_ocean",
        "海洋",
        listOf(
            0xFFE0F2F2.toInt(),
            0xFF8FD0D9.toInt(),
            0xFF4A9AB5.toInt(),
            0xFF1E6A8A.toInt(),
            0xFF0A3A5A.toInt(),
        ),
        gradientMode = GradientMode.Srgb,
    ),
    AlertPalette(
        "builtin_nature_desert",
        "沙漠",
        listOf(0xFFF7E6C9.toInt(), 0xFFF2C98A.toInt(), 0xFFD9A46A.toInt(), 0xFF8C5A3A.toInt()),
        gradientMode = GradientMode.Srgb,
    ),
    AlertPalette(
        "builtin_nature_aurora",
        "极光",
        listOf(
            0xFF0A2A3A.toInt(),
            0xFF1E6B5A.toInt(),
            0xFF2E9E86.toInt(),
            0xFF4AC9A0.toInt(),
            0xFF8A6AD9.toInt(),
            0xFFE0F2F2.toInt(),
        ),
        gradientMode = GradientMode.Srgb,
    ),
    AlertPalette(
        "builtin_nature_sakura",
        "樱花",
        listOf(0xFFF7D9E2.toInt(), 0xFFF2B8C9.toInt(), 0xFFE88AA8.toInt(), 0xFFC95A7A.toInt()),
        gradientMode = GradientMode.Srgb,
    ),
    AlertPalette(
        "builtin_nature_snow",
        "雪原",
        listOf(0xFFE8F2F7.toInt(), 0xFFC7D9E2.toInt(), 0xFF9AB5C7.toInt(), 0xFF6A8FA8.toInt()),
        gradientMode = GradientMode.Srgb,
    ),
    // 泛化电影 / 动漫氛围（不引用作品专名）。霓虹 / 波普保留块感，电影感走渐变。
    AlertPalette(
        "builtin_mood_cyber",
        "赛博霓虹",
        listOf(0xFFFF2A6D.toInt(), 0xFF00E5FF.toInt(), 0xFF7A2AFF.toInt(), 0xFF0A0A1A.toInt(), 0xFFFFD600.toInt()),
        gradientMode = GradientMode.HardBands,
    ),
    AlertPalette(
        "builtin_mood_midnight",
        "午夜都市",
        listOf(0xFF0A1A2A.toInt(), 0xFF1E3A5A.toInt(), 0xFF00C2A8.toInt(), 0xFFFF3A7A.toInt()),
        gradientMode = GradientMode.Srgb,
    ),
    AlertPalette(
        "builtin_mood_film",
        "复古胶片",
        listOf(0xFFF2E2C9.toInt(), 0xFFE0C9A8.toInt(), 0xFFC9A46A.toInt(), 0xFF8C5A3A.toInt()),
        gradientMode = GradientMode.Srgb,
    ),
    AlertPalette(
        "builtin_mood_coldwar",
        "冷冽谍战",
        listOf(0xFF1E2A33.toInt(), 0xFF3A4A55.toInt(), 0xFF6E7F8A.toInt(), 0xFFB8C2C9.toInt(), 0xFFE04A3A.toInt()),
        gradientMode = GradientMode.HardBands,
    ),
    AlertPalette(
        "builtin_mood_summer",
        "夏日青春",
        listOf(0xFF4AC9E0.toInt(), 0xFFF2E04A.toInt(), 0xFFFF6B6B.toInt(), 0xFF4AE08A.toInt(), 0xFFF2F7FF.toInt()),
        gradientMode = GradientMode.HardBands,
    ),
    AlertPalette(
        "builtin_mood_darkfairy",
        "暗黑童话",
        listOf(0xFFE0A0C9.toInt(), 0xFF9A4A8A.toInt(), 0xFF5A2E6E.toInt(), 0xFF2A1E3A.toInt()),
        gradientMode = GradientMode.Srgb,
    ),
    AlertPalette(
        "builtin_mood_vapor",
        "蒸汽波",
        listOf(0xFFFF6AD9.toInt(), 0xFF6A4AE0.toInt(), 0xFF00C2FF.toInt(), 0xFF2A1E4A.toInt(), 0xFFF2E0FF.toInt()),
        gradientMode = GradientMode.HardBands,
    ),
)

/** 内置分类表：id → 分类。终端主题的 16 套在 [BuiltinAlertPalettes.all] 里统一归 [PaletteCategory.Terminal]。 */
private val extraPaletteCategory: Map<String, PaletteCategory> =
    buildMap {
        listOf(
            "chinese_rouge",
            "chinese_moon",
            "chinese_dai",
            "chinese_bamboo",
            "chinese_qiuxiang",
            "chinese_lotus",
            "chinese_jiang",
            "chinese_songhua",
        ).forEach { put("builtin_$it", PaletteCategory.ChineseTraditional) }
        listOf(
            "museum_starry",
            "museum_waterlilies",
            "museum_sunflowers",
            "museum_wave",
            "museum_pearl",
            "museum_mona",
            "museum_scream",
            "museum_composition",
        ).forEach { put("builtin_$it", PaletteCategory.Museum) }
        listOf(
            "nature_sunset",
            "nature_forest",
            "nature_ocean",
            "nature_desert",
            "nature_aurora",
            "nature_sakura",
            "nature_snow",
        ).forEach { put("builtin_$it", PaletteCategory.Nature) }
        listOf(
            "mood_cyber",
            "mood_midnight",
            "mood_film",
            "mood_coldwar",
            "mood_summer",
            "mood_darkfairy",
            "mood_vapor",
        ).forEach { put("builtin_$it", PaletteCategory.Mood) }
        // 彩虹是一条普通色相环色表，归氛围。
        put(BuiltinAlertPalettes.Rainbow.id, PaletteCategory.Mood)
    }

/** 调色板分类：内置按表查（缺省 [PaletteCategory.Terminal]）；自定义 → [PaletteCategory.Custom]。 */
fun categoryOf(palette: AlertPalette): PaletteCategory = when {
    !palette.id.startsWith("builtin_") -> PaletteCategory.Custom
    else -> extraPaletteCategory[palette.id] ?: PaletteCategory.Terminal
}

/** 内置候选的入口（[BuiltinAlertPalettes.all] 通过它拼进 30 套灵感库）。 */
internal fun builtinExtraPalettes(): List<AlertPalette> = extraBuiltinPalettes()
