pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.PREFER_SETTINGS)
    repositories {
        google()
        // Google's mirror of Maven Central: Android for the unit tests has 150 MB, Maven Central limits such downloads.
        maven("https://maven-central.storage-download.googleapis.com/maven2/") {
            content { includeModule("org.robolectric", "android-all-instrumented") }
        }
        mavenCentral()
        exclusiveContent {
            forRepository {
                ivy("https://github.com/contentauth") {
                    patternLayout {
                        artifact("c2pa-rs/releases/download/c2pa-v[revision]/c2pa-v[revision]-x86_64-unknown-linux-gnu.[ext]")
                        artifact("[artifact]/releases/download/[revision]/c2pa-release.[ext]")
                    }
                    metadataSources { artifact() }
                }
            }
            filter { includeGroup("contentauth") }
        }
    }
}

rootProject.name = "ctc"

include(":app", ":camera", ":api", ":c2pa", ":shared")
