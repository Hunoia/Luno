plugins {
    id("luno.android.library")
}

android {
    namespace = "hunoia.luno.core.facade"
}

// UI 可见的门面契约（architecture §8.1「domain 门面」的 Android 变体）。
// `:core:domain` 是纯 JVM，放不下带 `Context` / `Uri` 的门面签名；本模块只放**契约与 DTO**，
// 实现一律在 `:app`，由本模块的 `LocalFacades` 注入到页面；`:ui:design` 不依赖本模块。
dependencies {
    api(project(":core:common"))
    api(project(":core:domain"))
    api(project(":core:data"))
    implementation(project(":core:backup"))
    api(libs.kotlinx.coroutines.core)
    // 只为 LocalFacades（staticCompositionLocalOf）；本模块没有 @Composable
    api(libs.androidx.compose.runtime)
    implementation(libs.androidx.annotation)
}

dependencies {
    api(project(":core:config"))
}
