plugins {
    id("codewiththiru.android-library")
    id("codewiththiru.publishing")
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.codewiththiru.ai.platform"
}

dependencies {
    implementation(project(":core"))
    implementation(project(":analytics"))
    implementation(project(":ai-platform")) // Note: Existing ai-platform SDK might be a dependency

    implementation(libs.androidx.core.ktx)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.serialization.json)
}


