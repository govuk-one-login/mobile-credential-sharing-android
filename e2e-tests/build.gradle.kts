plugins {
    listOf(
        libs.plugins.templates.kotlin.library
    ).forEach { alias(it) }
}

// End-to-end tests need two emulators, so they have their own suite and task. Gradle doesn't add
// custom suites to `check` or `build`, so the normal test run and the Sonar build skip them.
// Run them with `./scripts/test/e2e/debug`.
testing {
    suites {
        register<JvmTestSuite>("e2e") {
            useJUnit(libs.versions.junit)

            dependencies {
                implementation(projects.exchangeFormat)
                implementation(libs.kotlin.test)
                implementation(libs.zxing.core)
            }

            targets.configureEach {
                testTask.configure {
                    dependsOn(":app:assembleDebug")

                    systemProperty("e2e.rootDir", rootProject.projectDir.absolutePath)
                    systemProperty(
                        "e2e.outputDir",
                        rootProject.layout.buildDirectory.dir("e2e").get().asFile.absolutePath
                    )

                    // Always run: the result depends on emulators, not on Gradle's inputs.
                    outputs.upToDateWhen { false }

                    testLogging {
                        events("passed", "failed")
                        showStandardStreams = true
                        showExceptions = true
                        showCauses = true
                    }
                }
            }
        }
    }
}
