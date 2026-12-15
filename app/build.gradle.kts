buildscript {
    dependencies {
        classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:2.4.21")
        // Only plugin paths still selected by AGP 9.1.1 in the discovery graph.
        classpath("org.bitbucket.b_c:jose4j:0.9.6")
        classpath("org.jdom:jdom2:2.0.6.1")
        classpath("org.apache.commons:commons-lang3:3.18.0")
        classpath("com.google.protobuf:protobuf-java:3.25.8")
        classpath("org.bouncycastle:bcpkix-jdk18on:1.85")
    }
}

plugins {
    id("com.android.application") version "9.1.1"
    id("com.android.legacy-kapt") version "9.1.1"
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.21"
}

// Room 2.6.1 reads metadata up to 2.0. Keep the patched KGP and compiler.
kotlin {
    compilerOptions {
        languageVersion.set(org.jetbrains.kotlin.gradle.dsl.KotlinVersion.KOTLIN_2_0)
    }
}

android {
    namespace = "com.cinebarmix.ratings"
    compileSdk = 34
    buildToolsVersion = "36.0.0"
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
    buildFeatures { compose = true }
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
    add("kapt", "androidx.room:room-compiler:2.6.1")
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
configurations.matching { it.name.contains("kapt", ignoreCase = true) || it.name.endsWith("AnnotationProcessorClasspath") }.configureEach {
    resolutionStrategy.force("com.google.guava:guava:33.7.2-jre")
}
