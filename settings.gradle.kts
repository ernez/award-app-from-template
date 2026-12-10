rootProject.name = "myaward"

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
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
    }
}

// A module is part of the build only when its directory exists, so the two apps
// (plans 01-10 and 01-11) join the build without any further edit of this file.
listOf(
    "shared",
    "composeApp-customer",
    "composeApp-shopper",
    "androidApp-customer",
    "androidApp-shopper",
).forEach { module ->
    if (file(module).isDirectory) {
        include(":$module")
    }
}
