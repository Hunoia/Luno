import com.diffplug.gradle.spotless.SpotlessExtension

/**
 * 统一格式化门禁（Spotless + ktlint）。
 *
 * Root 唯一入口：`id("luno.spotless")` 后对本 build 的每个真实模块
 * （有 `build.gradle.kts` 的子项目）注册 `spotlessApply` / `spotlessCheck`。
 * 规则与 `.editorconfig` 一致：4 空格缩进、多行调用保留尾逗号、不强制行宽。
 *
 * 门禁节奏：
 * - 本地/CI 跑 `spotlessCheck`，改动不合规直接失败；
 * - 修复跑 `spotlessApply`，一次全仓归一化。
 */
apply(plugin = "com.diffplug.spotless")

fun org.gradle.api.Project.isRealModule(): Boolean =
    java.io.File(projectDir, "build.gradle.kts").isFile

// 意见性 lint 规则：spotless ktlint 不读根 `.editorconfig` 的 `[*.kt]` / `[*.{kt,kts}]`
// 分段禁用（CLI 读得到，spotless 读不到），所以这里用 `editorConfigOverride` 显式关闭。
// 这些是**非格式化**规则，`spotlessApply` 不会自动修，只会在 `spotlessCheck` 报错：
// - property-naming：代码库约定 const val 用 camelCase（631 处，全仓一致），不是格式债；
// - kdoc：模块头部 `/** 模块用途 */` KDoc / class_body KDoc 是代码库既有约定；
// - no-consecutive-comments：`// 说明` + `/** KDoc */` 紧邻是代码库常见注释风格；
// - max-line-length：仓库里 >120 字符的行是既有常态，不强制行宽。
// Compose 约定 `@Composable` 用 PascalCase：function-naming 对 Composable 是误报，
// 用 ignore_when_annotated_with 忽略该注解（规则本身仍启用）。ktlint 按简单名匹配。
// 格式化规则（缩进 / 换行 / 尾逗号 / import 排序等）全部保持启用。
private val KTLINT_EDITOR_CONFIG = mapOf(
    "ktlint_standard_property-naming" to "disabled",
    "ktlint_standard_kdoc" to "disabled",
    "ktlint_standard_no-consecutive-comments" to "disabled",
    "ktlint_standard_max-line-length" to "disabled",
    "ktlint_function_naming_ignore_when_annotated_with" to "Composable",
)

// ktlint 版本只认 version catalog（gradle/libs.versions.toml），避免升级时这里漏改。
val KTLINT_VERSION: String =
    extensions.getByType<org.gradle.api.artifacts.VersionCatalogsExtension>()
        .named("libs").findVersion("ktlint").get().toString()

subprojects {
    if (!isRealModule()) return@subprojects
    apply(plugin = "com.diffplug.spotless")
    extensions.configure<SpotlessExtension> {
        kotlin {
            target("**/*.kt")
            targetExclude("**/build/**")
            ktlint(KTLINT_VERSION).editorConfigOverride(KTLINT_EDITOR_CONFIG)
        }
        kotlinGradle {
            target("**/*.kts")
            targetExclude("**/build/**")
            ktlint(KTLINT_VERSION).editorConfigOverride(KTLINT_EDITOR_CONFIG)
        }
    }
}
