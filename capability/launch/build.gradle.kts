plugins {
    id("luno.android.library")
    alias(libs.plugins.jetbrains.kotlin.serialization)
}

android {
    namespace = "hunoia.luno.capability.launch"

    buildFeatures {
        buildConfig = true
    }
}

dependencies {
    implementation(project(":core:common"))
    implementation(project(":core:domain"))
    implementation(project(":core:bridge"))
    // 启动参数模型（MiniWindowSettings / OpenAppOrUrlData）当前在 :core:data；
    // architecture §1.4 把契约部分归位 domain 后，这里只留实现侧依赖。
    implementation(project(":core:data"))
    implementation(project(":capability:appcatalog"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.androidx.annotation)
    implementation(libs.androidx.collection)
    implementation(libs.coil)
    implementation(libs.jetbrains.kotlin.serialization)
    testImplementation(libs.junit)
}

dependencies {
    implementation(project(":core:config"))
}
