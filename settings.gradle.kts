pluginManagement {
    repositories { google(); mavenCentral(); gradlePluginPortal() }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories { google(); mavenCentral() }
}
rootProject.name = "CINEBARMIX"
include(":app")

// Apply before plugin resolution, including Kotlin DSL's first classpath resolution.
gradle.beforeProject {
    buildscript.configurations.getByName("classpath").resolutionStrategy.eachDependency {
        when {
            requested.group == "io.netty" && requested.version == "4.1.93.Final" -> useVersion("4.1.142.Final")
            requested.group == "org.bitbucket.b_c" && requested.name == "jose4j" -> useVersion("0.9.6")
            requested.group == "org.jdom" && requested.name == "jdom2" -> useVersion("2.0.6.1")
            requested.group == "com.google.guava" && requested.name == "guava" -> useVersion("33.7.2-jre")
        }
    }
}
