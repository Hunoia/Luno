plugins {
    id("luno.android.library")
}

android {
    namespace = "hunoia.luno.core.extension"
}

dependencies {
    implementation(project(":core:common"))
    implementation(project(":core:domain"))
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.androidx.annotation)
    testImplementation(libs.junit)
}
