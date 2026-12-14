plugins {
    id("luno.android.library")
    alias(libs.plugins.jetbrains.kotlin.compose)
    alias(libs.plugins.jetbrains.kotlin.serialization)
}

android {
    namespace = "hunoia.luno.settings"

    buildFeatures {
        compose = true
        // 运行日志页按构建类型裁日志档位（release 只留 WARN / ERROR）。
        buildConfig = true
    }
}

// 通用设置页：通知 / 权限 / 状态栏 / 小窗 / 指针 / 图标包 / 模型 / 日志。
// 页面只经门面读写（`LocalFacades`），不触达 `:app` 的 domain 组装。
dependencies {
    implementation(project(":core:common"))
    implementation(project(":core:config"))
    implementation(project(":core:domain"))
    implementation(project(":core:extension"))
    implementation(project(":core:bridge"))
    implementation(project(":core:data"))
    implementation(project(":core:backup"))
    implementation(project(":core:runtime"))
    implementation(project(":core:facade"))
    implementation(project(":ui:design"))
    implementation(project(":feature:actions"))
    implementation(project(":feature:records"))
    implementation(project(":feature:link"))
    implementation(project(":feature:quickaccess"))
    implementation(project(":feature:search"))
    implementation(project(":capability:appcatalog"))
    implementation(project(":capability:notify"))
    implementation(project(":feature:gesture-runtime"))

    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.annotation)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.compose.runtime)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.ui)
    implementation(libs.material3)
    implementation(libs.material.icons.extended)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.coil.compose)
    implementation(libs.com.aaronzzx.fastcompose.compose) {
        exclude(group = "androidx.hilt")
        exclude(group = "com.google.dagger")
        exclude(group = "com.google.accompanist")
        exclude(group = "net.engawapg.lib")
    }

    testImplementation(libs.junit)
}
