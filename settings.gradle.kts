pluginManagement {
    buildscript {
        repositories { google(); mavenCentral() }
        dependencies { classpath("com.android.tools:r8:9.1.57") }
    }
    repositories { google(); mavenCentral(); gradlePluginPortal() }
}
dependencyResolutionManagement {
    // Lint resolves its own detached graph. Limit these constraints to its entry point.
    components.withModule("com.android.tools.lint:lint-gradle") {
        allVariants {
            withDependencyConstraints {
                add("org.bouncycastle:bcprov-jdk18on:1.85")
                add("org.bouncycastle:bcpkix-jdk18on:1.85")
                add("com.google.guava:guava:33.7.2-jre")
                add("org.apache.httpcomponents:httpclient:4.5.14")
                add("commons-io:commons-io:2.16.1")
                add("org.apache.commons:commons-lang3:3.18.0")
                add("org.apache.commons:commons-compress:1.26.2")
                add("com.google.protobuf:protobuf-java:3.25.8")
            }
        }
    }
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories { google(); mavenCentral() }
}
rootProject.name = "CINEBARMIX"
include(":app")

// The plugin classpath is also copied without its resolution strategy.
// Explicit module requests travel with the dependencies in both resolutions.
gradle.beforeProject {
    if (path == ":app") {
        listOf(
            "io.netty:netty-codec-http2:4.1.142.Final",
            "io.netty:netty-handler-proxy:4.1.142.Final",
            "org.bouncycastle:bcpkix-jdk18on:1.85",
            "org.bouncycastle:bcprov-jdk18on:1.85",
            "org.bitbucket.b_c:jose4j:0.9.6",
            "org.jdom:jdom2:2.0.6.1",
            "commons-io:commons-io:2.16.1",
            "org.apache.commons:commons-lang3:3.18.0",
            "org.apache.commons:commons-compress:1.26.2",
            "com.google.protobuf:protobuf-java:3.25.8",
            "com.google.guava:guava:33.7.2-jre"
        ).forEach { buildscript.dependencies.add("classpath", it) }
    }
}
