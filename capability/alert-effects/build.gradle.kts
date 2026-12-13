plugins {
    id("luno.android.library")
    alias(libs.plugins.jetbrains.kotlin.compose)
}

android {
    namespace = "hunoia.luno.capability.alert"

    buildFeatures {
        compose = true
    }
}

// 到达提示 / 锁屏 Cover / 滑动指示的**渲染引擎**（host 无关，纯由 config 驱动）。
// 从 :feature:floatball 抽出：宿主（AlertStageWindow / *LocalHost / AlertMoments）仍留
// :feature:floatball，floatball → 本模块单向依赖。未来任何进程 / 宿主都能复用这套渲染。
dependencies {
    implementation(project(":core:config"))
    implementation(project(":core:domain"))
    implementation(project(":core:bridge"))
    implementation(project(":ui:design"))
    implementation(libs.androidx.compose.runtime)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.annotation)
    implementation(libs.kotlinx.coroutines.core)
    testImplementation(libs.junit)
}
