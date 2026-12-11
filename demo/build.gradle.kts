/**
 * Copyright 2026 Google LLC
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

import org.gradle.api.GradleException
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    // Builds the release variants that :baselineprofile runs to generate the libraries' profiles.
    id("androidx.baselineprofile")
    id("com.google.android.libraries.mapsplatform.secrets-gradle-plugin")
    id("org.jetbrains.kotlin.plugin.serialization") version libs.versions.kotlin.get()
    alias(libs.plugins.compose.compiler)
}

val secretsFile = rootProject.file("secrets.properties")
if (!secretsFile.exists()) {
    val taskNames = gradle.startParameter.taskNames
    // 1. Allow IDE Sync (which runs with empty tasks)
    if (taskNames.isEmpty()) {
        println("⚠️ Warning: secrets.properties missing. IDE sync will succeed, but builds will fail.")
    } else {
        // 2. Normalize task names to handle ":demo:assembleDebug" -> "assembleDebug"
        val simpleTaskNames = taskNames.map { it.substringAfterLast(":") }

        // 3. Identify if the user is explicitly asking for an app build
        val isExplicitBuild = simpleTaskNames.any {
            it == "build" ||
                    it.startsWith("assemble") ||
                    it.startsWith("install") ||
                    it.startsWith("bundle")
        }

        // 4. Identify if the user is running tests/lint
        //    (We check for "Test" to allow tasks like 'assembleAndroidTest' to proceed if desired)
        val isTestOrLint = simpleTaskNames.any {
            val lower = it.lowercase()
            lower.contains("test") || lower.contains("lint")
        }

        // 5. Fail ONLY if it's a build task that isn't also a test task
        if (isExplicitBuild && !isTestOrLint) {
            throw GradleException("Build Blocked: 'secrets.properties' is missing.\n\n" +
                    "🛑 To build the demo app, you must create the 'secrets.properties' file in the root directory:\n\n" +
                    "  MAPS_API_KEY=AIza...\n" +
                    "  PLACES_API_KEY=AIza...  # Only needed for certain demos (e.g., HeatmapsPlacesDemoActivity.java)\n" +
                    "  MAP_ID=...\n\n" +
                    "Or run unit tests only: ./gradlew test")
        } else {
            println("⚠️ Warning: secrets.properties missing. Building/Running the demo app will fail, but testing is allowed.")
        }
    }
}

android {
    androidResources {
        noCompress += listOf("scbin")
    }

    lint {
        sarifOutput = layout.buildDirectory.file("reports/lint-results.sarif").get().asFile
    }

    compileSdk {
        version = release(libs.versions.compileSdk.get().toInt()) {
            minorApiLevel = libs.versions.compileSdkMinor.get().toInt()
        }
    }

    defaultConfig {
        applicationId = "com.google.maps.android.utils.demo"
        minSdk = libs.versions.minimumSdk.get().toInt()
        targetSdk = libs.versions.targetSdk.get().toInt()
        versionCode = 1
        versionName = "1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // Start every instrumented test from a clean app state.
        testInstrumentationRunnerArguments["clearPackageData"] = "true"
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        // Used by :baselineprofile to generate the libraries' Baseline Profiles and to benchmark them.
        // The androidx.baselineprofile plugin does not add these on this AGP version, so they are
        // declared here, matching what it would create: release, not minified, profileable and
        // signed with the debug key.
        listOf("nonMinifiedRelease", "benchmarkRelease").forEach { name ->
            create(name) {
                initWith(getByName("release"))
                matchingFallbacks += "release"
                isMinifyEnabled = false
                isShrinkResources = false
                isDebuggable = false
                isProfileable = true
                signingConfig = signingConfigs.getByName("debug")
            }
        }
    }

    testOptions {
        // Each test runs in its own process, so a crashing demo does not abort the rest of the run.
        execution = "ANDROIDX_TEST_ORCHESTRATOR"
    }

    buildFeatures {
        viewBinding = true
        compose = true
        buildConfig = true
    }

    compileOptions {
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlin {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
        jvmToolchain(17)
    }

    namespace = "com.google.maps.android.utils.demo"

    flavorDimensions += "sdk"
    productFlavors {
        create("standard") {
            dimension = "sdk"
            isDefault = true
        }
        create("navigation") {
            dimension = "sdk"
        }
    }
}

androidComponents {
    // :baselineprofile only runs against the standard flavor, so skip the unminified/benchmark
    // release variants for the navigation flavor to avoid packaging redundant Navigation SDK APKs.
    beforeVariants(selector().withFlavor("sdk" to "navigation")) { variantBuilder ->
        if (variantBuilder.buildType == "nonMinifiedRelease" || variantBuilder.buildType == "benchmarkRelease") {
            variantBuilder.enable = false
        }
    }
}

configurations.all {
    resolutionStrategy {
        force(libs.kotlinx.coroutines.core)
        force(libs.kotlinx.coroutines.android)
        force(libs.kotlinx.serialization.json)
    }
    exclude(group = "org.chromium.net", module = "cronet-fallback")
    if (name.contains("navigation", ignoreCase = true)) {
        exclude(group = "com.google.android.gms", module = "play-services-maps")
    }
}

// [START maps_android_utils_install_snippet]
dependencies {
    coreLibraryDesugaring(libs.desugar.jdk.libs)
    // [START_EXCLUDE silent]
    // [START_EXCLUDE silent]
    val modules = listOf(":clustering", ":heatmaps", ":ui", ":data")
    modules.forEach { moduleName ->
        "standardImplementation"(project(moduleName))
        "navigationImplementation"(project(moduleName))
    }

    "navigationImplementation"(libs.navigation.sdk)
    
    implementation(libs.appcompat)
    implementation(libs.lifecycle.extensions)
    implementation(libs.lifecycle.viewmodel.ktx)
    implementation(libs.kotlin.stdlib.jdk8)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.material)
    implementation(libs.core.ktx)
    implementation(libs.ktor.client.core)
    implementation(libs.ktor.client.cio)
    implementation(libs.ktor.client.content.negotiation)
    implementation(libs.ktor.serialization.kotlinx.json)
    implementation(libs.kotlinx.serialization.json)

    testImplementation(libs.junit)
    testImplementation(libs.truth)

    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.espresso.core)
    androidTestImplementation(libs.truth)
    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.ui.test.junit4)
    androidTestUtil(libs.androidx.test.orchestrator)

    implementation(project(":visual-testing"))
    implementation(libs.uiautomator)

    implementation(platform(libs.compose.bom))
    implementation(libs.activity.compose)
    implementation(libs.ui)
    implementation(libs.ui.graphics)
    implementation(libs.ui.tooling.preview)
    implementation(libs.material3)
    implementation(libs.material.icons.core)
    debugImplementation(libs.ui.tooling)
    debugImplementation(libs.ui.test.manifest)
    // [END_EXCLUDE]
}
// [END maps_android_utils_install_snippet]

secrets {
    // To add your Maps API key to this project:
    // 1. Create a file ./secrets.properties
    // 2. Add this line, where YOUR_API_KEY is your API key:
    //        MAPS_API_KEY=YOUR_API_KEY
    defaultPropertiesFileName ="local.defaults.properties"
    propertiesFileName = "secrets.properties"
}
