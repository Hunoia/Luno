plugins {
    id("luno.android.library")
}

android {
    // 代码包仍是 hunoia.luno.clipboard；namespace 与 feature/clipboard 区分（后者生成 hunoia.luno.clipboard.R）。
    namespace = "hunoia.luno.core.clipboard"
}

// 剪贴板读写与本地图片存储的唯一实现（原在 :core:data 的 clipboard 包）。
// 从 :core:data 抽出后，任何读剪贴板的模块只依赖本模块，而非整包数据层。
dependencies {
    implementation(project(":core:common"))
    implementation(project(":core:domain"))
    implementation(project(":core:config"))
    implementation(project(":core:data"))
    implementation(project(":core:bridge"))
    implementation(libs.androidx.annotation)
    implementation(libs.kotlinx.coroutines.core)
    testImplementation(libs.junit)
}
