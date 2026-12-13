plugins {
    alias(libs.plugins.jetbrains.kotlin.jvm)
    alias(libs.plugins.jetbrains.kotlin.serialization)
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    jvmToolchain(17)
}

// 纯 JVM 配置 schema 单一归属（architecture §8）：设置模型 / 默认值 / 序列化，
// 不含 Android（Android 派生的默认值 / 资源模型留在 :core:data）。
// 通知呈现契约（NotificationPresenter 等）仍住 :core:domain，其引用的
// config.model.notification 也保留在 :core:domain，避免 domain ↔ config 模块环。
dependencies {
    implementation(project(":core:domain"))
    implementation(libs.jetbrains.kotlin.serialization)
    implementation(libs.androidx.annotation)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.core)
}
