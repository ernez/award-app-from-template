import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Thin Compose module of the Shopper app (D-01): the app shell and the throwaway scanner test screen
// (plan 01-10). Everything about sign-in lives in :shared; this module only hosts it.
plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.android.kotlin.multiplatform.library)
}

// Compose resources: the generated Res class gets its own package, apart from the shared module's.
compose.resources {
    packageOfResClass = "pl.piomin.services.myaward.shopper.resources"
}

kotlin {
    android {
        namespace = "pl.piomin.services.myaward.shopper.compose"
        // Same compileSdk as :shared (Compose Multiplatform 1.13.0 needs 37.1).
        compileSdk { version = release(37) { minorApiLevel = 1 } }
        minSdk = 24
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
        androidResources { enable = true }
    }

    // The iOS framework is declared so the macOS CI job can link it; no Xcode host project is authored
    // here and nothing iOS is built or run on a Windows machine.
    listOf(iosArm64(), iosSimulatorArm64()).forEach { target ->
        target.binaries.framework {
            baseName = "ComposeAppShopper"
            isStatic = true
        }
    }

    sourceSets {
        commonMain.dependencies {
            implementation(project(":shared"))
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.material3)
            implementation(libs.compose.components.resources)
            implementation(libs.koin.core)
            implementation(libs.koin.compose)
            implementation(libs.koin.compose.viewmodel)
            implementation(libs.androidx.lifecycle.runtime.compose)
            implementation(libs.kmp.oidc.appsupport)
            // QR scanning (D-11): only this module knows KScan; :shared sees the QrScanner interface only.
            implementation(libs.kscan)
        }
        androidMain.dependencies {
            implementation(libs.androidx.activity.compose)
        }
    }
}
