plugins {
    id("luno.android.library")
}

android {
    namespace = "hunoia.luno.capability.notify"
}

dependencies {
    implementation(project(":core:common"))
    implementation(project(":core:domain"))
    implementation(project(":core:bridge"))
    // 偏差（同 capability:launch）：通用通知设置 NotificationDisplaySettings 由门面直接读取，
    // 存储门面 ConfigProvider 当前在 :core:data。为了不让每个调用方各自读配置并把
    // 「全局 + 按类型覆盖」的合并逻辑抄一遍，这里接受这一条 data 依赖。
    implementation(project(":core:data"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.androidx.annotation)
    testImplementation(libs.junit)
}
