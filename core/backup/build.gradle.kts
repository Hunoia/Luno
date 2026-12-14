plugins {
    id("luno.android.library")
}

android {
    namespace = "hunoia.luno.core.backup"
}

// 备份/恢复协议与实现（原在 :core:data 的 config/backup 包）。
// 迁出后 :core:data 不再持有备份实现；依赖方向单向 :core:backup → :core:data。
dependencies {
    implementation(project(":core:common"))
    implementation(project(":core:domain"))
    implementation(project(":core:config"))
    implementation(project(":core:data"))
    implementation(libs.androidx.datastore)
    implementation(libs.androidx.annotation)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.jetbrains.kotlin.serialization)
    testImplementation(libs.junit)
}
