import com.android.build.api.variant.BuildConfigField
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Android application module of the Customer app (D-01). It only hosts :composeApp-customer; the
// identity values below must equal AppIdentity.CUSTOMER and the realm file (checked by
// CustomerAppConfigTest in :shared).
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// Issuer and API origin come from the build environment (deploy-portability rule 2). They have no
// default in a release build: the provider below fails when the variable is unset, which makes
// assembleRelease fail with a clear message. Debug defaults point at localhost, reached on a device
// through `adb reverse tcp:8080 tcp:8080` and `adb reverse tcp:8081 tcp:8081`.
fun releaseValue(name: String): Provider<String> =
    providers.environmentVariable(name).orElse(
        providers.provider<String> {
            throw GradleException("$name must be set in the environment for a release build (no default)")
        },
    )

fun debugValue(
    name: String,
    fallback: String,
): Provider<String> = providers.environmentVariable(name).orElse(fallback)

android {
    namespace = "pl.piomin.services.myaward.customer"
    // Same compileSdk as :shared (Compose Multiplatform 1.13.0 needs 37.1).
    compileSdk { version = release(37) { minorApiLevel = 1 } }

    defaultConfig {
        applicationId = "pl.piomin.services.myaward.customer"
        minSdk = 24
        targetSdk = 36
        versionCode = providers.environmentVariable("VERSION_CODE").map { it.toInt() }.orElse(1).get()
        versionName = "1.0.0"
        // Must equal the scheme of the redirect URI registered for myaward-customer in the realm.
        manifestPlaceholders["oidcRedirectScheme"] = "pl.piomin.services.myaward.customer"
    }

    buildFeatures {
        buildConfig = true
    }

    // No signing configuration is committed; CI supplies signing for store builds.

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

// The two build-time values are build config fields set per variant, lazily: the release variant reads
// them through the failing provider, so only a release build without the variables fails.
androidComponents {
    onVariants { variant ->
        val release = variant.buildType == "release"
        val issuer = if (release) releaseValue("OIDC_ISSUER") else debugValue("OIDC_ISSUER", "http://localhost:8080/realms/myaward")
        val apiBaseUrl = if (release) releaseValue("API_BASE_URL") else debugValue("API_BASE_URL", "http://localhost:8081")
        variant.buildConfigFields?.put("OIDC_ISSUER", issuer.map { BuildConfigField("String", "\"$it\"", "OIDC issuer") })
        variant.buildConfigFields?.put("API_BASE_URL", apiBaseUrl.map { BuildConfigField("String", "\"$it\"", "API origin") })
    }
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

dependencies {
    implementation(project(":composeApp-customer"))
    implementation(project(":shared"))
    implementation(libs.androidx.activity.compose)
    implementation(libs.koin.core)
    implementation(libs.koin.android)
    implementation(libs.koin.compose.viewmodel)
    implementation(libs.kmp.oidc.appsupport)
}
