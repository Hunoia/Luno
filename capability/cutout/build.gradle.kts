plugins {
    id("luno.android.library")
}

android {
    namespace = "hunoia.luno.capability.cutout"
}

dependencies {
    implementation(project(":core:common"))
    implementation(project(":core:domain"))
    implementation(libs.androidx.annotation)
    implementation(libs.androidx.core.ktx)
    implementation(libs.kotlinx.coroutines.core)
    // 主体分割：LiteRT CompiledModel（GPU 优先、CPU 兜底），量化显著主体模型随包内置。
    implementation(libs.litert)
    implementation(libs.litert.gpu)
    testImplementation(libs.junit)
}
