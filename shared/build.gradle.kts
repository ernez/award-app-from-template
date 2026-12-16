import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.tasks.KotlinCompilationTask

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.android.kotlin.multiplatform.library)
    alias(libs.plugins.openapi.generator)
    alias(libs.plugins.kover)
}

// Compose resources: the generated Res class lives in its own package so it can be named in the coverage filter.
compose.resources {
    packageOfResClass = "pl.piomin.services.myaward.shared.resources"
}

// The generated package is never committed and never hand-edited (api-contract-sync).
val generatedPackage = "pl.piomin.services.myaward.api.generated"
val generatedDir = layout.buildDirectory.dir("generated/openapi")

// Spec-first: the Kotlin client is generated from the hand-written contract on every build.
openApiGenerate {
    generatorName.set("kotlin")
    library.set("multiplatform")
    inputSpec.set(rootProject.layout.projectDirectory.file("contract/openapi.json").asFile.path)
    outputDir.set(generatedDir.get().asFile.path)
    packageName.set(generatedPackage)
    apiPackage.set("$generatedPackage.apis")
    modelPackage.set("$generatedPackage.models")
    configOptions.set(
        mapOf(
            "dateLibrary" to "kotlinx-datetime",
            "omitGradleWrapper" to "true",
        ),
    )
    // Only sources are used; the generator's own build files and test stubs target the Ktor iOS
    // engine and JS and are ignored (only src/commonMain/kotlin below is compiled).
    globalProperties.set(
        mapOf(
            "apis" to "",
            "models" to "",
            "supportingFiles" to "",
        ),
    )
    generateApiTests.set(false)
    generateModelTests.set(false)
    generateApiDocumentation.set(false)
    generateModelDocumentation.set(false)
}

kotlin {
    jvm {
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
    }

    android {
        namespace = "pl.piomin.services.myaward.shared"
        compileSdk { version = release(37) { minorApiLevel = 1 } }
        minSdk = 24
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
        // Compose resources (strings) are packaged as Android resources by the KMP library plugin.
        androidResources { enable = true }
    }

    iosArm64()
    iosSimulatorArm64()

    sourceSets {
        commonMain {
            // builtBy makes every task that reads these sources (compile, sources jar, Kover) run the generator first.
            kotlin.srcDir(
                files(generatedDir.map { it.dir("src/commonMain/kotlin") }).builtBy(tasks.named("openApiGenerate")),
            )
            dependencies {
                implementation(libs.ktor.client.core)
                implementation(libs.ktor.client.content.negotiation)
                implementation(libs.ktor.serialization.kotlinx.json)
                implementation(libs.kotlinx.serialization.json)
                implementation(libs.kotlinx.coroutines.core)
                implementation(libs.kotlinx.datetime)
                implementation(libs.ktor.client.auth)
                // kmp-oidc: pre-1.0, verified against Kotlin 2.4.21 and Ktor 3.6.2 by the plan 01-09 spike (D-16).
                implementation(libs.kmp.oidc.appsupport)
                implementation(libs.kmp.oidc.ktor)
                implementation(libs.androidx.lifecycle.viewmodel)
                implementation(libs.koin.core)
                implementation(libs.koin.core.viewmodel)
                implementation(libs.kermit)
                // api: the public QrScanner signature uses Composable and Modifier.
                api(libs.compose.runtime)
                api(libs.compose.foundation)
                // Shared screens (plan 01-15): Material 3, string resources, previews, lifecycle-aware state.
                implementation(libs.compose.material3)
                implementation(libs.compose.components.resources)
                implementation(libs.compose.ui.tooling.preview)
                implementation(libs.androidx.lifecycle.runtime.compose)
            }
        }
        androidMain.dependencies {
            implementation(libs.ktor.client.okhttp)
        }
        iosMain.dependencies {
            implementation(libs.ktor.client.darwin)
        }
        jvmMain.dependencies {
            implementation(libs.ktor.client.okhttp)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
            implementation(libs.ktor.client.mock)
            implementation(libs.turbine)
        }
    }
}

// Every Kotlin compile task needs the generated sources first (belt and braces next to builtBy).
tasks.withType<KotlinCompilationTask<*>>().configureEach {
    dependsOn(tasks.named("openApiGenerate"))
}

// The Android art-profile task scans the generated source directory as an input; declare the dependency
// explicitly (Gradle rejects the implicit one when the Android library is assembled).
tasks.matching { it.name.endsWith("ArtProfile") }.configureEach {
    dependsOn(tasks.named("openApiGenerate"))
}

// Coverage gate (D-15): at least 70 percent line coverage of this module, measured on the JVM tests.
kover {
    reports {
        filters {
            excludes {
                // Exclusion 1 of 3: the client generated from contract/openapi.json is not our code
                // and is never hand-edited (research Pitfall 10). Everything hand-written is measured.
                packages("pl.piomin.services.myaward.api.generated")

                // The composables are stateless renderers of a SessionUiModel value: the logic lives in
                // `uimodel` and `session`, which stay measured. The apps are assembled in CI and the
                // screens are checked by the manual UAT, not by unit coverage.
                packages("pl.piomin.services.myaward.shared.ui")

                // Res and the string accessors are generated by the Compose resources plugin from the
                // string catalogs and are never hand-edited; the catalogs are checked by StringsParityTest.
                packages("pl.piomin.services.myaward.shared.resources")
            }
        }
        verify {
            rule {
                minBound(70)
            }
        }
    }
}
