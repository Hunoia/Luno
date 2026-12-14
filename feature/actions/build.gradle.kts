plugins {
    id("luno.android.library")
    alias(libs.plugins.jetbrains.kotlin.compose)
    alias(libs.plugins.jetbrains.kotlin.serialization)
}

android {
    namespace = "hunoia.luno.actions"
}

dependencies {
    implementation(project(":core:common"))
    implementation(project(":core:domain"))
    implementation(project(":core:extension"))
    implementation(project(":core:bridge"))
    // 偏差（同 link）：音量刮擦默认值等配置模型在 :core:data。
    implementation(project(":core:data"))
    implementation(project(":core:clipboard-store"))
    implementation(project(":feature:execute"))
    // 动作展示 UI（图标/标题/行内组件）：动作扩展面自带的展示能力。
    implementation(project(":ui:design"))
    implementation(project(":core:runtime"))
    // 冻结/解冻执行器复用能力库的唯一写入点（PackageControl），不另开 Shizuku 旁路。
    implementation(project(":capability:launch"))
    implementation(libs.jetbrains.kotlin.serialization)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.annotation)
    // ActionDefinition 仍带 ImageVector（纯元数据 + 图标映射的拆分留到 Phase 4）。
    implementation(libs.androidx.compose.runtime)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.ui)
    implementation(libs.material3)
    implementation(libs.material.icons.extended)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.coil)
    implementation(libs.coil.compose)
    testImplementation(libs.junit)
}

dependencies {
    implementation(project(":core:config"))
}
