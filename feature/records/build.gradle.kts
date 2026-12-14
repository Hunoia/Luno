plugins {
    id("luno.android.library")
    alias(libs.plugins.jetbrains.kotlin.compose)
    alias(libs.plugins.jetbrains.kotlin.serialization)
}

android {
    namespace = "hunoia.luno.records"

    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(project(":core:common"))
    implementation(project(":core:domain"))
    implementation(project(":core:extension"))
    implementation(project(":core:bridge"))
    implementation(project(":core:data"))
    implementation(project(":core:clipboard-store"))
    implementation(project(":ui:design"))
    // 记账分类/支付方式的图标选择复用动作库的单一实现（IconPalette / IconPickerSheet）。
    implementation(project(":feature:actions"))
    implementation(project(":feature:notes"))
    // 提醒只做投递，通知通道/样式/超级岛归 capability:notify。
    implementation(project(":capability:notify"))

    implementation(libs.androidx.compose.runtime)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.material3)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.annotation)
    implementation(libs.kotlinx.coroutines.core)
    // 笔记正文的 Markdown 解析；渲染在 note/markdown/ 里按项目 token 自绘。
    implementation(libs.commonmark)
    implementation(libs.commonmark.ext.gfm.tables)
    implementation(libs.commonmark.ext.gfm.strikethrough)
    implementation(libs.commonmark.ext.task.list.items)
    implementation(libs.commonmark.ext.autolink)
    testImplementation(libs.junit)
}

dependencies {
    implementation(project(":core:config"))
}
