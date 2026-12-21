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

import android.content.Intent
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiScrollable
import androidx.test.uiautomator.UiSelector
import androidx.test.uiautomator.Until
import com.google.maps.android.testing.visual.BaseVisualTest
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import java.util.concurrent.TimeUnit

abstract class RendererVisualTestBase : BaseVisualTest() {
    protected fun launchActivity() {
        val intent =
            Intent(context, RendererDemoActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            }
        context.startActivity(intent)
        uiDevice.wait(Until.hasObject(By.pkg(context.packageName).depth(0)), 10000)
        // Wait for map initialization
        TimeUnit.SECONDS.sleep(3)
    }

    protected suspend fun clickButton(label: String) {
        // Ensure bottom sheet is expanded enough to find the button
        expandBottomSheet()

        // Try to find by text first for speed
        val element = uiDevice.findObject(By.textContains(label))
        if (element != null) {
            element.click()
        } else {
            val scrollable = UiScrollable(
                UiSelector().scrollable(true),
            )
            val scrolled = try {
                if (scrollable.exists()) {
                    scrollable.setAsHorizontalList()
                    scrollable.scrollTextIntoView(label)
                } else {
                    false
                }
            } catch (e: Exception) {
                false
            }

            val scrolledElement = uiDevice.findObject(By.textContains(label))
            if (scrolledElement != null) {
                scrolledElement.click()
            } else {
                val apiKey = geminiApiKey
                assumeTrue(
                    "Skipping AI UI action for '$label': GEMINI_API_KEY was not found.",
                    !apiKey.isNullOrBlank(),
                )
                helper.performActionFromPrompt("Click the $label button or chip", uiDevice, apiKey!!)
            }
        }

        // Wait for action to settle (bottom sheet collapse, map render)
        TimeUnit.SECONDS.sleep(2)
    }

    protected fun expandBottomSheet() {
        val bottomSheet = uiDevice.findObject(By.res(context.packageName, "bottom_sheet"))
        if (bottomSheet != null) {
            val startY = uiDevice.displayHeight - 100
            val endY = uiDevice.displayHeight / 2
            uiDevice.swipe(uiDevice.displayWidth / 2, startY, uiDevice.displayWidth / 2, endY, 10)
            TimeUnit.SECONDS.sleep(1)
        }
    }

    protected fun collapseBottomSheet() {
        val bottomSheet = uiDevice.findObject(By.res(context.packageName, "bottom_sheet"))
        if (bottomSheet != null) {
            val startY = uiDevice.displayHeight - 200
            val endY = uiDevice.displayHeight - 100
            uiDevice.swipe(uiDevice.displayWidth / 2, startY, uiDevice.displayWidth / 2, endY, 10)
            TimeUnit.SECONDS.sleep(1)
        }
    }

    protected suspend fun verifyMapContent(description: String) {
        val screenshotBitmap = captureScreenshot("visual_test_${System.currentTimeMillis()}.png")

        val prompt =
            """
            Analyze this screenshot of a map app.
            Check if the following condition is met:
            "$description"

            Also check if the bottom sheet is collapsed (showing only the top "peek" area with "Load File"/"Clear" buttons and "Presets" header, but NOT the full list of chips).

            CRITICAL: Start your response with YES if BOTH the condition is met AND the bottom sheet is collapsed.
            Start your response with NO if ANY condition is not met.
            Then explain your reasoning.
            """.trimIndent()

        val apiKey = geminiApiKey
        assumeTrue(
            "Skipping visual verification for '$description': GEMINI_API_KEY was not found.",
            !apiKey.isNullOrBlank(),
        )
        val response = helper.analyzeImage(screenshotBitmap, prompt, apiKey!!)
        println("Gemini Verification for '$description': $response")

        assertTrue(
            "Visual verification failed. Response: $response",
            response?.trim()?.startsWith("YES", ignoreCase = true) == true,
        )
    }
}
