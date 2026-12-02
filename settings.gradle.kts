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
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        maven { url = uri("https://jitpack.io") }
        maven { url = uri("https://repo.opencollab.dev/maven-snapshots") }
        maven { url = uri("https://repo.opencollab.dev/maven-releases") }
    }
}

rootProject.name = "pelauncher"
include(":app")
include(":minecraft")
//include(":httpclient")
//include(":microsoft:xal")
//include(":microsoft:xbox")
//include(":fmod")
//include (":pairip")

