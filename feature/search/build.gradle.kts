plugins {
    id("luno.android.library")
    alias(libs.plugins.jetbrains.kotlin.compose)
    alias(libs.plugins.jetbrains.kotlin.serialization)
}

android {
    namespace = "hunoia.luno.search"

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
    buildFeatures {
        buildConfig = true
    }
}

dependencies {
    implementation(project(":core:common"))
    implementation(project(":core:domain"))
    implementation(project(":core:bridge"))
    implementation(project(":core:data"))
    // 图标原子组件（TextIconGlyph 等）；搜索本身不依赖动作模块，动作条目走 ActionSearchSource 契约。
    implementation(project(":ui:design"))
    implementation(project(":capability:launch"))
    implementation(project(":capability:appcatalog"))
    implementation(libs.androidx.compose.runtime)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.material.icons.extended)
    implementation(libs.material3)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.collection)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.annotation)
    implementation(libs.coil)
    implementation(libs.coil.compose)
    implementation(libs.houbb.pinyin)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.jetbrains.kotlin.serialization)
    testImplementation(libs.junit)
}

dependencies {
    implementation(project(":core:config"))
}
