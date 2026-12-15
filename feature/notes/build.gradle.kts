plugins {
    id("luno.android.library")
    alias(libs.plugins.jetbrains.kotlin.compose)
}

android {
    namespace = "hunoia.luno.notes"

    buildFeatures {
        compose = true
    }
}

// 笔记域（原 :feature:records 的 note 包）：编辑 / 归档 / Markdown 预览 + NotesCenter 域门面。
// 从记录中心抽出后，:feature:records 只保留聚合与其他四域，并单向依赖本模块。
dependencies {
    implementation(project(":core:bridge"))
    implementation(project(":core:clipboard-store"))
    implementation(project(":core:config"))
    implementation(project(":core:data"))
    implementation(project(":ui:design"))
    implementation(libs.androidx.compose.runtime)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.material3)
    implementation(libs.commonmark)
    implementation(libs.commonmark.ext.gfm.tables)
    implementation(libs.commonmark.ext.gfm.strikethrough)
    implementation(libs.commonmark.ext.task.list.items)
    implementation(libs.commonmark.ext.autolink)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.annotation)
    implementation(libs.kotlinx.coroutines.core)
    testImplementation(libs.junit)
}
