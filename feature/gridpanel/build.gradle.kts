plugins {
    id("luno.android.library")
    alias(libs.plugins.jetbrains.kotlin.compose)
    alias(libs.plugins.jetbrains.kotlin.serialization)
}

android {
    namespace = "hunoia.luno.gridpanel"

    buildFeatures {
        buildConfig = true
    }
}

dependencies {
    implementation(project(":core:common"))
    implementation(project(":core:extension"))
    implementation(project(":core:domain"))
    implementation(project(":core:bridge"))
    implementation(project(":core:data"))
    implementation(project(":core:clipboard-store"))
    implementation(project(":core:runtime"))
    implementation(project(":ui:design"))
    implementation(project(":feature:execute"))
    implementation(project(":feature:actions"))
    // 面板内嵌的记录小部件（待办/习惯/趋势）复用记录域门面与可视化原语。
    implementation(project(":feature:records"))
    implementation(project(":feature:quickaccess"))
    implementation(project(":feature:search"))
    implementation(project(":capability:launch"))
    implementation(project(":capability:notify"))
    implementation(project(":capability:appcatalog"))
    implementation(libs.androidx.compose.runtime)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.material3)
    implementation(libs.material.icons.extended)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.annotation)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.coil.compose)
    // coil3.imageLoader / Keyer / ImageLoader 在单例包（coil），coil-compose 不带
    implementation(libs.coil)
    implementation(libs.com.aaronzzx.fastcompose.compose) {
        exclude(group = "androidx.hilt")
        exclude(group = "com.google.dagger")
        exclude(group = "com.google.accompanist")
        exclude(group = "net.engawapg.lib")
    }
    testImplementation(libs.junit)
}

dependencies {
    implementation(project(":core:config"))
}
