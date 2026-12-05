plugins {
    id("luno.android.library")
}

android {
    namespace = "hunoia.luno.capability.inpaint"
}

dependencies {
    implementation(project(":core:common"))
    implementation(libs.androidx.annotation)
    implementation(libs.kotlinx.coroutines.core)
    testImplementation(libs.junit)
}
