pluginManagement {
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
        maven {
            url = uri("https://raw.githubusercontent.com/cayde-6/TinyASRAndroid/maven")
            content { includeGroup("io.github.cayde-6") }
        }
    }
}

rootProject.name = "Vendi"
include(":app")
