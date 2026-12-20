plugins {
    id("luno.android.library")
    alias(libs.plugins.jetbrains.kotlin.compose)
}

android {
    namespace = "hunoia.luno.annotate"

    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(project(":core:common"))
    implementation(project(":core:domain"))
    implementation(project(":core:bridge"))
    implementation(project(":core:data"))
    implementation(project(":ui:design"))

    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.compose.runtime)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.text)
    implementation(libs.material3)
    implementation(libs.material.icons.extended)
    implementation(libs.androidx.annotation)
    implementation(libs.androidx.core.ktx)
    // 主体分割：LiteRT 推理（GPU 优先、CPU 兜底）。
    implementation(libs.litert)
    implementation(libs.litert.gpu)
    implementation(libs.kotlinx.coroutines.core)

    testImplementation(libs.junit)
}
