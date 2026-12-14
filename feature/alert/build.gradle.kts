plugins {
    id("luno.android.library")
    alias(libs.plugins.jetbrains.kotlin.compose)
    alias(libs.plugins.jetbrains.kotlin.serialization)
}

android {
    // 代码仍在 hunoia.luno.floatball.settings(.alert) 包；namespace 独立，R/BuildConfig 生成在
    // hunoia.luno.feature.alert 下。设置页通过 `import hunoia.luno.floatball.R as FloatBallR` 复用手势/悬浮球资源。
    namespace = "hunoia.luno.feature.alert"

    buildFeatures {
        compose = true
    }
}

// 到达提示 / 动作动效 / 锁屏 Cover / 滑动指示的**设置编辑器**（主进程）。
// 渲染引擎在 :capability:alert-effects；宿主在 :feature:floatball；本模块只做设置 UI，单向依赖二者。
dependencies {
    implementation(project(":capability:alert-effects"))
    implementation(project(":feature:floatball"))
    implementation(project(":feature:actions"))
    implementation(project(":feature:clipboard"))
    implementation(project(":core:common"))
    implementation(project(":core:domain"))
    implementation(project(":core:extension"))
    implementation(project(":core:config"))
    implementation(project(":core:data"))
    implementation(project(":core:clipboard-store"))
    implementation(project(":core:bridge"))
    implementation(project(":core:facade"))
    implementation(project(":ui:design"))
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
    testImplementation(libs.junit)
}
