plugins {
    id("luno.android.library")
    alias(libs.plugins.jetbrains.kotlin.serialization)
    alias(libs.plugins.ksp)
}

android {
    namespace = "hunoia.luno.core.data"

    buildFeatures {
        aidl = true
    }
}

dependencies {
    implementation(project(":core:common"))
    implementation(project(":core:domain"))
    implementation(project(":core:bridge"))
    implementation(libs.androidx.datastore)
    implementation(libs.androidx.collection)
    implementation(libs.androidx.compose.ui.geometry)
    implementation(libs.jetbrains.kotlin.serialization)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.androidx.annotation)
    // Room（记账域 §11.5）：runtime + ktx（withTransaction），compiler 只进 ksp。
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    testImplementation(libs.junit)
}

dependencies {
    api(project(":core:config"))
}
