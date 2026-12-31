pluginManagement {
    // The R8 that comes with the Android plugin 9.3.0 (9.3.16) mixes up values in very long
    // functions: the main screen's was refused at start, or drawn without its title and tabs.
    // 9.3.33 and 9.3.34 mend that. Goes when the plugin itself brings 9.3.34 or newer.
    buildscript {
        repositories { google() }
        dependencies { classpath("com.android.tools:r8:9.3.38") }
    }
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        // Each asked only for its own: when one is down, it cannot stand in the way of the others.
        maven {
            url = uri("https://mudita.jfrog.io/artifactory/mmd-release")
            content { includeGroupByRegex("com\\.mudita.*") }
        }
        maven {
            url = uri("https://jitpack.io")
            content { includeGroupByRegex("com\\.github.*") }
        }
    }
}

rootProject.name = "jimeikin"
include(":app")
