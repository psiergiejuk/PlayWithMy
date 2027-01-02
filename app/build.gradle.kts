plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    jacoco
}

base {
    archivesName.set("PlayWithMy-v2.0.5")
}

android {
    namespace = "com.playwithmy.app"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.playwithmy.app"
        minSdk = 26
        targetSdk = 34
        versionCode = 18
        versionName = "v2.0.5"
    }

    signingConfigs {
        create("release") {
            val ksPath = System.getenv("ANDROID_KEYSTORE_FILE")
            if (!ksPath.isNullOrBlank() && file(ksPath).exists()) {
                storeFile = file(ksPath)
                storePassword = System.getenv("ANDROID_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("ANDROID_KEY_ALIAS")
                keyPassword = System.getenv("ANDROID_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            enableUnitTestCoverage = true
        }
        release {
            val ksPath = System.getenv("ANDROID_KEYSTORE_FILE")
            val ksConfigured = !ksPath.isNullOrBlank() && file(ksPath).exists()
            signingConfig = if (ksConfigured) {
                signingConfigs.getByName("release")
            } else if (System.getenv("PWM_ALLOW_DEBUG_RELEASE_SIGNING") == "1") {
                // Explicit opt-in for local/CI builds without a keystore. Never set this on tag builds:
                // a debug-signed APK cannot be installed over a real release build.
                logger.lifecycle(
                    "WARNING: Building release APK with DEBUG signing (PWM_ALLOW_DEBUG_RELEASE_SIGNING=1)"
                )
                signingConfigs.getByName("debug")
            } else {
                // No keystore and no debug-signing opt-in: leave signing unset so test/debug
                // builds still configure. The actual release assembler enforces the requirement
                // at execution time (see assembleRelease doFirst below).
                null
            }
            isMinifyEnabled = false
            isShrinkResources = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(21))
    }
}

dependencies {
    implementation(project(":core-sudoku"))
    implementation(project(":core-words"))
    implementation(project(":core-four"))
    implementation(project(":core-checkers"))
    implementation(project(":core-chess"))
    implementation(project(":core-jump"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)

    implementation(libs.androidx.datastore.preferences)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.okhttp)
    implementation(libs.stream.webrtc.android)
    implementation(libs.androidx.work.runtime.ktx)

    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)

    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.junit4)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.okhttp.mockwebserver)
}

tasks.withType<Test>().configureEach {
    forkEvery = 1
    extensions.configure<JacocoTaskExtension> {
        isIncludeNoLocationClasses = true
        excludes = listOf("jdk.internal.*")
    }
}

// Enforce release signing only when actually assembling the release APK.
// Configuration-time throws break `./gradlew test` and other non-release tasks.
tasks.matching { it.name == "assembleRelease" }.configureEach {
    doFirst {
        val ksPath = System.getenv("ANDROID_KEYSTORE_FILE")
        val ksConfigured = !ksPath.isNullOrBlank() && file(ksPath).exists()
        if (!ksConfigured && System.getenv("PWM_ALLOW_DEBUG_RELEASE_SIGNING") != "1") {
            throw GradleException(
                "Release APK signing is not configured. Provide ANDROID_KEYSTORE_FILE, " +
                    "ANDROID_KEYSTORE_PASSWORD, ANDROID_KEY_ALIAS and ANDROID_KEY_PASSWORD " +
                    "(or PWM_ALLOW_DEBUG_RELEASE_SIGNING=1 for local builds only)."
            )
        }
    }
}

tasks.register<JacocoReport>("jacocoDebugUnitTestReport") {
    dependsOn("testDebugUnitTest")
    reports {
        xml.required.set(true)
        html.required.set(true)
    }
    val excludes = listOf(
        "**/R.class",
        "**/R$*.class",
        "**/BuildConfig.*",
        "**/Manifest*.*",
        "**/*Test*.*"
    )
    classDirectories.setFrom(
        files(
            fileTree(layout.buildDirectory.dir("intermediates/built_in_kotlinc/debug/compileDebugKotlin/classes")) { exclude(excludes) },
            fileTree(layout.buildDirectory.dir("tmp/kotlin-classes/debug")) { exclude(excludes) }
        )
    )
    sourceDirectories.setFrom(files("src/main/kotlin"))
    executionData.setFrom(
        fileTree(layout.buildDirectory) {
            include("outputs/unit_test_code_coverage/debugUnitTest/testDebugUnitTest.exec", "jacoco/testDebugUnitTest.exec")
        }
    )
}
