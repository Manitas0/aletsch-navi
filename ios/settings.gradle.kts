// The iOS app: Compose Multiplatform around the same Kotlin code as the Android app (../app/src/main/java).
// Built on a Mac, as the workflow .github/workflows/ios.yml does: ./gradlew -p ios ...

pluginManagement {
    repositories {
        gradlePluginPortal()
        google()
        mavenCentral()
    }
}

dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "AletschNaviIos"
