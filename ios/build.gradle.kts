plugins {
    kotlin("multiplatform") version "2.2.21"
    kotlin("plugin.compose") version "2.2.21"
    id("org.jetbrains.compose") version "1.9.3"
}

/** The files of the Android app that only Android has; everything else in ../app/src/main/java is shared. */
val androidOnly = listOf(
    "de/aletschnavi/app/MainActivity.kt",
    "de/aletschnavi/app/AletschApp.kt",
    "de/aletschnavi/app/location/**",
    "de/aletschnavi/app/widget/**",
    "de/aletschnavi/app/work/Alerts.kt",
    "de/aletschnavi/app/work/Workers.kt",
    "de/aletschnavi/app/data/StatusRepository.kt",
    "de/aletschnavi/app/ui/AppViewModel.kt",
    "de/aletschnavi/app/ui/App.kt",
    "**/*Android.kt",
)

/** Where the repository lies, for the tests on the simulator: they read the app's files and the expected results. */
val writePaths by tasks.registering {
    val repo = rootDir.parentFile.absolutePath
    val out = layout.buildDirectory.dir("generated/paths")
    outputs.dir(out)
    doLast {
        val dir = out.get().asFile.resolve("de/aletschnavi/app/ios").apply { mkdirs() }
        dir.resolve("Paths.kt").writeText("package de.aletschnavi.app.ios\n\n/** The repository on the Mac that runs the tests. */\nconst val REPO = \"$repo\"\n")
    }
}

kotlin {
    listOf(iosArm64(), iosSimulatorArm64()).forEach { target ->
        target.binaries.framework {
            baseName = "ComposeApp"
            isStatic = true
        }
    }

    sourceSets {
        iosMain {
            kotlin.srcDir("../app/src/main/java")
            kotlin.exclude(androidOnly)
            dependencies {
                implementation(compose.runtime)
                implementation(compose.foundation)
                implementation(compose.material3)
                implementation(compose.ui)
                implementation("org.jetbrains.compose.material:material-icons-core:1.7.3")
                implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.10.2")
                implementation("org.jetbrains.androidx.lifecycle:lifecycle-runtime-compose:2.9.6")
            }
        }
        iosTest {
            // The parity check that Android writes (app/src/test/.../parity), and the iOS tests.
            kotlin.srcDir("../app/src/test/java")
            kotlin.srcDir(writePaths)
            kotlin.include("de/aletschnavi/app/parity/**", "de/aletschnavi/app/ios/**")
            dependencies {
                implementation(kotlin("test"))
            }
        }
    }
}

// The tests run on this simulator (it is on GitHub's Macs with Xcode 16.4).
tasks.withType<org.jetbrains.kotlin.gradle.targets.native.tasks.KotlinNativeSimulatorTest>().configureEach {
    device.set("iPhone 16")
}
