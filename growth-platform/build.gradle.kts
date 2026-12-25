plugins {
    id("codewiththiru.android-library")
    id("codewiththiru.publishing")
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.codewiththiru.platform.growth"
}

dependencies {
    implementation(project(":core"))
    implementation(project(":analytics"))
    implementation(project(":remote-config"))
    implementation(project(":billing"))
    implementation(project(":coupons"))
    implementation(project(":notifications"))
    implementation(project(":gamification"))
    implementation(project(":ai-platform"))
    implementation(project(":sync-backup"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.serialization.json)
    
    // Preferences for offline state tracking
    implementation(libs.androidx.datastore.preferences)

    // For automation rules / periodic checks
    implementation(libs.androidx.work.runtime.ktx)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.mockk)
}
