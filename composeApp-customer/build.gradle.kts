import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Thin Compose module of the Customer app (D-01). Everything about sign-in lives in :shared; this
// module only hosts it for the customer role. It has no QR reading and no resources of its
// own (D-03: the scanner test screen belongs to the Shopper app only).
plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.android.kotlin.multiplatform.library)
}

kotlin {
    android {
        namespace = "pl.piomin.services.myaward.customer.compose"
        // Same compileSdk as :shared (Compose Multiplatform 1.13.0 needs 37.1).
        compileSdk { version = release(37) { minorApiLevel = 1 } }
        minSdk = 24
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
    }

    // The iOS framework is declared so the macOS CI job can link it; no Xcode host project is authored
    // here and nothing iOS is built or run on a Windows machine.
    listOf(iosArm64(), iosSimulatorArm64()).forEach { target ->
        target.binaries.framework {
            baseName = "ComposeAppCustomer"
            isStatic = true
        }
    }

    sourceSets {
        commonMain.dependencies {
            implementation(project(":shared"))
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.material3)
            implementation(libs.koin.core)
            implementation(libs.koin.compose)
            implementation(libs.koin.compose.viewmodel)
            implementation(libs.kmp.oidc.appsupport)
        }
    }
}
