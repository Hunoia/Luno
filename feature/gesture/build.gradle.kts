plugins {
    id("luno.android.library")
    alias(libs.plugins.jetbrains.kotlin.compose)
    alias(libs.plugins.jetbrains.kotlin.serialization)
}

android {
    // namespace 故意取子包 .settings.ui：代码在 hunoia.luno.gesture.settings 包，
    // R / BuildConfig 生成在 .settings.ui 下，避免与本包内对 hunoia.luno.gesture.R 的显式引用同名冲突。
    namespace = "hunoia.luno.gesture.settings.ui"

    buildFeatures {
        compose = true
    }
}

// 手势 / 触钮**设置 UI**（主进程）。运行时（overlay / gesturepanel / 触摸管线 / 识别内核）仍在
// :feature:gesture-runtime（服务进程），本模块单向依赖它；设置页通过继承来的 hunoia.luno.gesture.R 复用资源。
dependencies {
    implementation(project(":feature:gesture-runtime"))
    implementation(project(":feature:actions"))
    implementation(project(":core:common"))
    implementation(project(":core:extension"))
    implementation(project(":core:facade"))
    implementation(project(":feature:alert"))
    implementation(project(":core:domain"))
    implementation(project(":core:config"))
    implementation(project(":core:data"))
    implementation(project(":core:bridge"))
    implementation(project(":core:runtime"))
    implementation(project(":ui:design"))
    implementation(libs.androidx.compose.runtime)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.material3)
    implementation(libs.material.icons.extended)
    implementation(libs.coil)
    implementation(libs.coil.compose)
    implementation(libs.com.aaronzzx.fastcompose.compose) {
        exclude(group = "androidx.hilt")
        exclude(group = "com.google.dagger")
        exclude(group = "com.google.accompanist")
        exclude(group = "net.engawapg.lib")
    }
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel)
    implementation(libs.androidx.savedstate)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.annotation)
    implementation(libs.kotlinx.coroutines.core)
    testImplementation(libs.junit)
}
