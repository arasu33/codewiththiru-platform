plugins {
    id("codewiththiru.android-library")
    id("codewiththiru.publishing")
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.codewiththiru.platform.gamification"
}

dependencies {
    implementation(project(":core"))
    implementation(project(":analytics-api"))
    implementation(project(":remote-config-api"))
    implementation(project(":notifications-api"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.serialization.json)
    
    // DataStore for offline gamification state
    implementation(libs.androidx.datastore.preferences)

    // WorkManager for background syncing/recovering
    implementation(libs.androidx.work.runtime.ktx)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.mockk)
    androidTestImplementation(libs.androidx.test.ext.junit)
}
