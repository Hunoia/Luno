// 国内镜像开关（默认开：国内直连官方源常超时）。
// 关掉只用官方源：Gradle 属性 LUNO_CN_MIRROR=0（-P 或 gradle.properties）或同名环境变量，取值 0 / false。
// 环境变量排后：命令行 / gradle.properties 显式设置优先于 shell 里遗留的值。

pluginManagement {
    // pluginManagement / dependencyResolutionManagement 先于脚本其余部分求值，取值必须写在本块内
    val CN_MIRROR: Boolean = (providers.gradleProperty("LUNO_CN_MIRROR").orNull ?: System.getenv("LUNO_CN_MIRROR"))
        ?.trim()?.lowercase() !in setOf("0", "false")
    includeBuild("build-logic")
    repositories {
        // 国内镜像优先，原仓库兜底
        if (CN_MIRROR) {
            maven {
                setUrl("https://maven.aliyun.com/repository/google")
                content {
                    includeGroupByRegex("com\\.android.*")
                    includeGroupByRegex("com\\.google.*")
                    includeGroupByRegex("androidx.*")
                }
            }
        }
        if (CN_MIRROR) {
            maven("https://maven.aliyun.com/repository/gradle-plugin")
            maven("https://maven.aliyun.com/repository/public")
        }
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    // pluginManagement / dependencyResolutionManagement 先于脚本其余部分求值，取值必须写在本块内
    val CN_MIRROR: Boolean = (providers.gradleProperty("LUNO_CN_MIRROR").orNull ?: System.getenv("LUNO_CN_MIRROR"))
        ?.trim()?.lowercase() !in setOf("0", "false")
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        // 与 pluginManagement 一致：google 镜像只接 Android/Google/AndroidX 的坐标。
        // 不加 content 过滤时，Gradle 会把 org.jetbrains.kotlin 之类的坐标也 HEAD 到 google 镜像上，
        // 该镜像对不存在的路径常直接掐 TLS，导致整条解析链（如 kotlin-compiler-embeddable）失败。
        if (CN_MIRROR) {
            maven {
                setUrl("https://maven.aliyun.com/repository/google")
                content {
                    includeGroupByRegex("com\\.android.*")
                    includeGroupByRegex("com\\.google.*")
                    includeGroupByRegex("androidx.*")
                }
            }
        }
        if (CN_MIRROR) {
            maven("https://maven.aliyun.com/repository/public")
        }
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        maven { setUrl("https://jitpack.io") }
    }
}

rootProject.name = "Luno"
include(":app")
include(":core:common")
include(":core:domain")
include(":core:config")
include(":core:bridge")
include(":core:data")
include(":core:clipboard-store")
include(":core:backup")
include(":core:runtime")
include(":core:facade")
include(":core:extension")
include(":feature:execute")
include(":feature:actions")
include(":feature:alert")
include(":feature:link")
include(":ui:design")
include(":capability:launch")
include(":capability:notify")
include(":capability:ocr")
include(":capability:qr")
include(":capability:cutout")
include(":capability:inpaint")
include(":capability:appcatalog")
include(":capability:alert-effects")
include(":feature:search")
include(":feature:quickaccess")
include(":feature:picker")
include(":feature:gesture-runtime")
include(":feature:gesture")
include(":feature:floatball")
include(":feature:gridpanel")
include(":feature:records")
include(":feature:notes")
include(":feature:widget")
include(":feature:annotate")
include(":feature:appcontrol")
include(":feature:settings")
include(":feature:home")
include(":feature:clipboard")
 