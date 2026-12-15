plugins {
    id("com.android.application") version "8.13.2"
    kotlin("android") version "2.4.21"
    kotlin("kapt") version "2.4.21"
}
android {
    namespace = "probe.compat"
    compileSdk = 35
    buildToolsVersion = "35.0.0"
    defaultConfig { applicationId = "probe.compat"; minSdk = 26; targetSdk = 34 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
dependencies {
    implementation("androidx.room:room-runtime:2.8.5")
    kapt("androidx.room:room-compiler:2.8.5")
    kapt("org.jetbrains.kotlin:kotlin-metadata-jvm:2.4.21")
}
println("D8_SELECTED=" + com.android.tools.r8.Version.getVersionString())
