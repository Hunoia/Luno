// 国内镜像开关，语义同根 settings.gradle.kts（构建与 build-logic 两处解析插件 / 依赖）。

pluginManagement {
    // pluginManagement / dependencyResolutionManagement 先于脚本其余部分求值，取值必须写在本块内
    val CN_MIRROR: Boolean = (providers.gradleProperty("LUNO_CN_MIRROR").orNull ?: System.getenv("LUNO_CN_MIRROR"))
        ?.trim()?.lowercase() !in setOf("0", "false")
    repositories {
        if (CN_MIRROR) {
            maven("https://maven.aliyun.com/repository/gradle-plugin")
        }
        gradlePluginPortal()
        google()
        mavenCentral()
    }
}

dependencyResolutionManagement {
    // pluginManagement / dependencyResolutionManagement 先于脚本其余部分求值，取值必须写在本块内
    val CN_MIRROR: Boolean = (providers.gradleProperty("LUNO_CN_MIRROR").orNull ?: System.getenv("LUNO_CN_MIRROR"))
        ?.trim()?.lowercase() !in setOf("0", "false")
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        if (CN_MIRROR) {
            maven("https://maven.aliyun.com/repository/google")
        }
        if (CN_MIRROR) {
            maven("https://maven.aliyun.com/repository/public")
        }
        google()
        mavenCentral()
    }
    versionCatalogs {
        create("libs") { from(files("../gradle/libs.versions.toml")) }
    }
}

rootProject.name = "build-logic"
