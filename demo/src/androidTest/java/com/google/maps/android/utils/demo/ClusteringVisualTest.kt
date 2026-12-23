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
package com.google.maps.android.utils.demo

import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import com.google.maps.android.testing.visual.BaseVisualTest
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertNotNull
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
class ClusteringVisualTest : BaseVisualTest() {
    @Before
    fun setup() {
        // Launch the app
        val intent = context.packageManager.getLaunchIntentForPackage(context.packageName)
        context.startActivity(intent)
        uiDevice.wait(Until.hasObject(By.pkg(context.packageName).depth(0)), 10000)
    }

    @Test
    fun naturalLanguageClickTest() = runBlocking {
        val apiKey = geminiApiKey
        assumeTrue(
            "Skipping naturalLanguageClickTest: GEMINI_API_KEY was not found.",
            !apiKey.isNullOrBlank(),
        )
        // Use a natural language prompt to perform the click action
        helper.performActionFromPrompt("Click the CLUSTERING button", uiDevice, apiKey!!)

        // Wait for the clustering screen to load and map to render
        TimeUnit.SECONDS.sleep(5)

        // Capture a screenshot to verify the result of the action
        val screenshotBitmap = captureScreenshot("natural_lang_click_screenshot.png")

        // --- Perform a visual assertion on the new screen ---
        val prompt =
            "Does this image show a map with several markers clustered together? Answer only YES or NO."
        verifyScreenshotWithGoldenFallback(
            testName = "Clustering_NaturalLanguageClick",
            screenshotBitmap = screenshotBitmap,
            prompt = prompt,
            passCondition = { it.contains("YES", ignoreCase = true) },
        )
    }

    @Test
    fun verifyClusteringScreenContent() = runBlocking {
        // Wait for the app to load and find the "Clustering" button
        val clusteringButton = uiDevice.wait(Until.findObject(By.text("CLUSTERING")), 10000)

        if (clusteringButton == null) {
            // Dump window hierarchy to logcat for debugging
            val outputStream = ByteArrayOutputStream()
            uiDevice.dumpWindowHierarchy(outputStream)
            Log.e(
                "ClusteringVisualTest",
                "Could not find clustering button. UI Hierarchy:\n${outputStream.toString("UTF-8")}",
            )

            // Take a screenshot for visual inspection
            val screenshotFile = File(context.cacheDir, "test_failure_screenshot.png")
            uiDevice.takeScreenshot(screenshotFile)
            Log.e("ClusteringVisualTest", "Debug screenshot saved to device cache.")
        }

        assertNotNull(
            "Clustering button not found. Check logcat for UI hierarchy dump and debug screenshot.",
            clusteringButton,
        )
        clusteringButton.click()

        // Wait for the clustering screen to load and map to render
        TimeUnit.SECONDS.sleep(5)

        // Capture a screenshot
        val screenshotBitmap = captureScreenshot("clustering_screenshot.png")

        // --- STEP 2: Define your verification prompt ---
        val prompt =
            """
                Please act as a UI tester and analyze this screenshot to verify the application is rendering correctly. Check the image against the following three acceptance criteria:
                Geographic Bounds: Confirm the map is centered on North London and Hertfordshire, specifically showing landmarks like St Albans, Enfield, and the M25 ring road.
                Primary Cluster: Verify the presence of either a Red cluster marker labeled '200+' or a Green cluster marker labeled '100+' located centrally over the North London area.
                Secondary Cluster: Verify the presence of a Blue cluster marker labeled '10+' located to the southwest of the green marker.
                If all three elements are present and legible, just confirm that the visual test has PASSED. If any element is missing or incorrect, please detail the discrepancy.
            """.trimIndent()

        verifyScreenshotWithGoldenFallback(
            testName = "Clustering_ScreenContent",
            screenshotBitmap = screenshotBitmap,
            prompt = prompt,
            passCondition = { it.contains("PASSED", ignoreCase = true) },
        )
    }
}
