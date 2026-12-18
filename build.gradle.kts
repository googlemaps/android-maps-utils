/*
 * Copyright 2026 Google LLC
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

import kotlinx.validation.ExperimentalBCVApi
import java.nio.file.Files
import java.util.Properties

plugins {
    id("com.vanniktech.maven.publish") version libs.versions.gradleMavenPublishPlugin.get() apply false
    alias(libs.plugins.binary.compatibility.validator)
    alias(libs.plugins.spotless)
}

// Guardrail: Android Lint is released from the same tools/base tree as AGP with a +23 major offset
// (e.g., AGP 9.4.1 <-> Lint 32.4.1). Keep them in lockstep so :lint-checks compiles against the
// exact Lint API version that AGP executes at runtime.
run {
    val agpVersion = libs.versions.gradle.get()
    val lintVersion = libs.versions.lint.get()
    val agpMajor = agpVersion.substringBefore('.').toIntOrNull()
    val expectedLintVersion = agpMajor?.let { "${it + 23}.${agpVersion.substringAfter('.')}" }
    check(expectedLintVersion != null && lintVersion == expectedLintVersion) {
        "Android Lint version ($lintVersion) must stay in sync with AGP ($agpVersion): " +
            "expected lint = \"$expectedLintVersion\" (AGP + 23) in gradle/libs.versions.toml."
    }
}

spotless {
    kotlin {
        target("**/*.kt")
        targetExclude("**/build/**")
        ktlint().editorConfigOverride(
            mapOf(
                "indent_size" to "4",
                "ktlint_function_naming_ignore_when_annotated_with" to "Composable",
                "max_line_length" to "120",
                // Keep existing file names (e.g. test Subjects) to avoid renames in this formatting-only change.
                "ktlint_standard_filename" to "disabled",
            ),
        )
        trimTrailingWhitespace()
        endWithNewline()
    }
    java {
        target("**/*.java")
        targetExclude("**/build/**")
        googleJavaFormat()
    }
}

apiValidation {
    ignoredProjects += listOf("demo", "visual-testing", "lint-checks", "maps-utils")

    // Validate the iOS klib ABI of the Kotlin Multiplatform modules (api/<module>.klib.api).
    @OptIn(ExperimentalBCVApi::class)
    klib {
        enabled = true
    }
}

val apiDump = tasks.register("apiDump") {
    group = "verification"
    description = "Dumps public API declarations for all library modules."
}

val apiCheck = tasks.register("apiCheck") {
    group = "verification"
    description = "Checks that public API declarations match the committed .api files."
}

buildscript {
    val kotlinVersion by extra(libs.versions.kotlin.get())

    repositories {
        google()
        mavenCentral()
    }

    dependencies {
        classpath(libs.gradle)
        classpath(libs.baselineprofile.gradle.plugin)
        classpath(libs.kover.gradle.plugin)
        classpath(libs.secrets.gradle.plugin)
        classpath(libs.kotlin.gradle.plugin)
        classpath(libs.dokka.gradle.plugin)
    }
}

tasks.named<Delete>("clean") {
    delete(layout.buildDirectory)
}

tasks.register<Exec>("installAndLaunch") {
    description = "Installs and launches the demo app."
    group = "install"
    dependsOn(":demo:installDebug")
    commandLine("adb", "shell", "am", "start", "-n", "com.google.maps.android.utils.demo/.MainActivity")
}

allprojects {
    group = "com.google.maps.android"
    // {x-release-please-start-version}
    version = "8.0.0"
    // {x-release-please-end}

    plugins.withId("java") {
        configure<JavaPluginExtension> {
            toolchain {
                languageVersion.set(JavaLanguageVersion.of(17))
            }
        }
    }

    tasks.withType<Test>().configureEach {
        val testHome = rootProject.layout.buildDirectory.dir("test-home").get().asFile
        testHome.mkdirs()
        val m2Link = File(testHome, ".m2")
        if (!m2Link.exists()) {
            val realM2 = File(System.getProperty("user.home"), ".m2")
            if (realM2.exists()) {
                try {
                    Files.createSymbolicLink(m2Link.toPath(), realM2.toPath())
                } catch (_: Exception) {}
            }
        }
        systemProperty("user.home", testHome.absolutePath)
        val androidSdkDir = System.getenv("ANDROID_HOME")
            ?: System.getenv("ANDROID_SDK_ROOT")
            ?: rootProject.file("local.properties").takeIf { it.isFile }?.let { localPropsFile ->
                Properties().apply { localPropsFile.inputStream().use(::load) }.getProperty("sdk.dir")
            }
        if (androidSdkDir != null) {
            environment("ANDROID_HOME", androidSdkDir)
        }
    }
}
