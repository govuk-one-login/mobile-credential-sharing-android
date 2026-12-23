import uk.gov.onelogin.sharing.plugins.Filters.licenseFilters

// Debug-only tester build that runs the real Holder UI against a scripted fake orchestrator.
//
// No BLE, crypto or credential logic runs in this app. It exists so testers (and Maestro flows)
// can reach any Holder screen on a single device.
plugins {
    listOf(
        libs.plugins.android.application,
        libs.plugins.kotlin.android,
        libs.plugins.kotlin.compose,
        libs.plugins.custom.language.config,
        libs.plugins.android.lint.config,
        libs.plugins.spotless.config,
        libs.plugins.detekt.config,
        libs.plugins.metro.di
    ).forEach { alias(it) }
}

val androidCompileSdk: Int by rootProject.extra
val androidMinSdk: Int by rootProject.extra
val androidTargetSdk: Int by rootProject.extra
val androidVersionCode: Int by rootProject.extra
val namespacePrefix: String by rootProject.extra

private val appId = "$namespacePrefix.holderuiharness"

android {
    namespace = appId
    compileSdk = androidCompileSdk

    defaultConfig {
        applicationId = appId
        minSdk = androidMinSdk
        targetSdk = androidTargetSdk
        versionCode = androidVersionCode
        versionName = project.version.toString()
    }
    buildFeatures {
        compose = true
    }
    packaging {
        licenseFilters.forEach(resources.excludes::plusAssign)
    }
}

// This app depends on test fixtures and must never be released. Only the debug variant exists.
androidComponents {
    beforeVariants(selector().withBuildType("release")) { variantBuilder ->
        variantBuilder.enable = false
    }
}

// Test fixtures bring in mocking libraries that the harness never uses. ByteBuddy references JDK
// packages that don't exist on Android, which fails lint's InvalidPackage check.
configurations.configureEach {
    exclude(group = "io.mockk")
    exclude(group = "net.bytebuddy")
}

dependencies {
    // Test fixtures bring in JUnit, which depends on the deprecated hamcrest modules
    modules {
        listOf(
            "hamcrest-library",
            "hamcrest-core"
        ).forEach { dependency ->
            module("org.hamcrest:$dependency") {
                replacedBy(
                    "org.hamcrest:hamcrest",
                    "Deprecated by the JavaHamcrest team"
                )
            }
        }
    }

    listOf(
        platform(libs.androidx.compose.bom),
        libs.bundles.android.baseline,
        libs.uk.gov.logging.api,
        libs.uk.gov.logging.impl,
        libs.uk.gov.ui.android.theme,
        projects.analytics,
        projects.orchestration,
        projects.sdk,
        projects.ui.uiImpl,
        // Provides the session state stubs and fake orchestrator the scenarios are built from
        testFixtures(projects.orchestration),
        testFixtures(projects.sdk)
    ).forEach(::implementation)

    listOf(
        libs.bundles.debug.tooling
    ).forEach(::debugImplementation)
}
