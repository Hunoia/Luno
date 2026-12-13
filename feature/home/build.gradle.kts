plugins {
    id("luno.android.library")
    alias(libs.plugins.jetbrains.kotlin.compose)
    alias(libs.plugins.jetbrains.kotlin.serialization)
}

android {
    namespace = "hunoia.luno.home"

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

// 主页与「设置」tab：首页卡片 / 底栏编排 / 外观 / 越界入口的页面与状态。
// 它是跨 feature 的聚合页（每张卡片都指向某个功能模块），因此单向依赖各 feature；
// 任何 feature 都不得反向依赖本模块。
dependencies {
    implementation(project(":core:common"))
    implementation(project(":core:config"))
    implementation(project(":core:domain"))
    implementation(project(":core:extension"))
    implementation(project(":core:bridge"))
    implementation(project(":core:data"))
    implementation(project(":core:runtime"))
    implementation(project(":core:facade"))
    implementation(project(":ui:design"))

    implementation(project(":feature:actions"))
    implementation(project(":feature:alert"))
    implementation(project(":feature:appcontrol"))
    implementation(project(":feature:clipboard"))
    implementation(project(":feature:floatball"))
    implementation(project(":feature:gesture-settings"))
    implementation(project(":feature:gesture"))
    implementation(project(":feature:gridpanel"))
    implementation(project(":feature:link"))
    implementation(project(":feature:quickaccess"))
    implementation(project(":feature:records"))
    implementation(project(":feature:search"))
    implementation(project(":feature:settings"))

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
    implementation(libs.androidx.lifecycle.viewmodel)
    implementation(libs.androidx.savedstate)
    implementation(libs.coil.compose)
    implementation(libs.coil)
    implementation(libs.com.aaronzzx.fastcompose.compose) {
        exclude(group = "androidx.hilt")
        exclude(group = "com.google.dagger")
        exclude(group = "com.google.accompanist")
        exclude(group = "net.engawapg.lib")
    }

    testImplementation(libs.junit)
}
