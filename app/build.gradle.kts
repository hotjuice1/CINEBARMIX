plugins {
    id("com.android.application") version "8.3.2"
    kotlin("android") version "1.9.24"
    kotlin("kapt") version "1.9.24"
}

android {
    namespace = "com.cinebarmix.ratings"
    compileSdk = 34
    defaultConfig {
        applicationId = "com.cinebarmix"
        minSdk = 26
        targetSdk = 34
        versionCode = providers.gradleProperty("testVersionCode").orNull?.toInt() ?: 1
        versionName = "0.1.0-dev"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
    composeOptions { kotlinCompilerExtensionVersion = "1.5.14" }
}

dependencies {
    constraints { implementation("com.google.guava:guava:33.7.2-android") }
    implementation(platform("androidx.compose:compose-bom:2024.06.00"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.2")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    kapt("androidx.room:room-compiler:2.6.1")
    implementation("io.coil-kt:coil-compose:2.6.0")
    implementation("com.google.code.gson:gson:2.11.0")
    implementation("androidx.media3:media3-exoplayer:1.3.1")
    implementation("androidx.media3:media3-ui:1.3.1")
    testImplementation("junit:junit:4.13.2")
}

tasks.withType<Test>().configureEach {
    testLogging { showStandardStreams = true }
}

// Distinguish the app's selected graph from build, plugin and test dependencies.
tasks.register("reportDebugRuntime") {
    doLast {
        val modules = configurations.getByName("debugRuntimeClasspath")
            .incoming.resolutionResult.allComponents.mapNotNull {
                it.id as? org.gradle.api.artifacts.component.ModuleComponentIdentifier
            }.map { "${it.group}:${it.module}:${it.version}" }.sorted()
        check(modules.isNotEmpty())
        val report = layout.buildDirectory.file("reports/debug-runtime.txt").get().asFile
        report.parentFile.mkdirs()
        report.writeText(modules.joinToString("\n", postfix = "\n"))
        println("Debug runtime modules: ${modules.size}")
    }
}

// Room annotation processing only. Never force JRE Guava onto Android runtime.
configurations.matching { it.name.contains("kapt", ignoreCase = true) }.configureEach {
    resolutionStrategy.force("com.google.guava:guava:33.7.2-jre")
}
