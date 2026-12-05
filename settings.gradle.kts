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
        // usbdac (dev.usbdac) is distributed through GitHub Packages; it needs a classic
        // personal access token with `read:packages` even for public packages.
        // Create the token, put gpr.user / gpr.token into ~/.gradle/gradle.properties,
        // then uncomment this block (see README "Development setup"):
        // maven("https://maven.pkg.github.com/johnneerdael/usbdac") {
        //     name = "Usbdac"
        //     credentials {
        //         username = providers.gradleProperty("gpr.user").get()
        //         password = providers.gradleProperty("gpr.token").get()
        //     }
        // }
    }
}

rootProject.name = "bitperfect-player"

include(":app")
