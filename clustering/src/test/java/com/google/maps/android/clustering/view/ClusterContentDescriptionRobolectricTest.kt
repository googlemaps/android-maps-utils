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
package com.google.maps.android.clustering.view

import android.app.Activity
import android.content.Context
import com.google.android.gms.maps.GoogleMap
import com.google.android.gms.maps.model.AdvancedMarker
import com.google.android.gms.maps.model.AdvancedMarkerOptions
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.MarkerOptions
import com.google.common.truth.Truth.assertThat
import com.google.maps.android.clustering.Cluster
import com.google.maps.android.clustering.ClusterItem
import com.google.maps.android.clustering.ClusterManager
import com.google.maps.android.clustering.algo.StaticCluster
import com.google.maps.android.robolectric.MapsRobolectricTestRunner
import com.google.maps.android.robolectric.createTestMapView
import com.google.maps.android.robolectric.getMapBlocking
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.lang.reflect.Field
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executor
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * Verifies that [DefaultClusterRenderer], [DefaultAdvancedMarkersClusterRenderer] and
 * [ClusterRendererMultipleItems] apply the content
 * descriptions returned by `getClusterContentDescription` and `getClusterItemContentDescription`
 * to the markers they create, so accessibility services can announce clusters and items.
 */
@RunWith(MapsRobolectricTestRunner::class)
@Config(sdk = [34])
class ClusterContentDescriptionRobolectricTest {

    private data class Item(
        val id: Int,
        override val position: LatLng,
        override val title: String? = null,
        override val snippet: String? = null,
        override val zIndex: Float? = null,
    ) : ClusterItem

    /** Records the options of every marker the renderer creates. */
    private class Capture {
        val clusterOptions = mutableMapOf<Cluster<Item>, MarkerOptions>()
        val itemOptions = mutableMapOf<Item, MarkerOptions>()
    }

    private class DescribingRenderer(
        context: Context,
        map: GoogleMap,
        clusterManager: ClusterManager<Item>,
        executor: Executor,
        private val capture: Capture,
        private val clusterDescription: ((Cluster<Item>) -> String?)? = null,
        private val itemDescription: ((Item) -> String?)? = null,
        private val presetItemDescription: String? = null,
    ) : DefaultClusterRenderer<Item>(context, map, clusterManager, executor) {
        override fun onBeforeClusterRendered(cluster: Cluster<Item>, markerOptions: MarkerOptions) {
            super.onBeforeClusterRendered(cluster, markerOptions)
            capture.clusterOptions[cluster] = markerOptions
        }

        override fun onBeforeClusterItemRendered(item: Item, markerOptions: MarkerOptions) {
            // Does not call super, like many apps that only set a custom icon.
            presetItemDescription?.let { markerOptions.contentDescription(it) }
            capture.itemOptions[item] = markerOptions
        }

        override fun getClusterContentDescription(cluster: Cluster<Item>): String? =
            clusterDescription?.invoke(cluster) ?: super.getClusterContentDescription(cluster)

        override fun getClusterItemContentDescription(item: Item): String? =
            itemDescription?.invoke(item) ?: super.getClusterItemContentDescription(item)
    }

    private class DescribingMultipleItemsRenderer(
        context: Context,
        map: GoogleMap,
        clusterManager: ClusterManager<Item>,
        executor: Executor,
        private val capture: Capture,
    ) : ClusterRendererMultipleItems<Item>(context, map, clusterManager, executor) {
        override fun onBeforeClusterRendered(cluster: Cluster<Item>, markerOptions: MarkerOptions) {
            super.onBeforeClusterRendered(cluster, markerOptions)
            capture.clusterOptions[cluster] = markerOptions
        }

        override fun onBeforeClusterItemRendered(item: Item, markerOptions: MarkerOptions) {
            super.onBeforeClusterItemRendered(item, markerOptions)
            capture.itemOptions[item] = markerOptions
        }

        override fun getClusterContentDescription(cluster: Cluster<Item>): String = "Cluster of ${cluster.size} places"

        override fun getClusterItemContentDescription(item: Item): String = "Place ${item.id}"
    }

    private class DescribingAdvancedRenderer(
        context: Context,
        map: GoogleMap,
        clusterManager: ClusterManager<Item>,
        executor: Executor,
        private val capture: Capture,
    ) : DefaultAdvancedMarkersClusterRenderer<Item>(context, map, clusterManager, executor) {
        override fun onBeforeClusterRendered(cluster: Cluster<Item>, advancedMarkerOptions: AdvancedMarkerOptions) {
            super.onBeforeClusterRendered(cluster, advancedMarkerOptions)
            capture.clusterOptions[cluster] = advancedMarkerOptions
        }

        override fun onBeforeClusterItemRendered(item: Item, advancedMarkerOptions: AdvancedMarkerOptions) {
            super.onBeforeClusterItemRendered(item, advancedMarkerOptions)
            capture.itemOptions[item] = advancedMarkerOptions
        }

        override fun getClusterContentDescription(cluster: Cluster<Item>): String = "Cluster of ${cluster.size} places"

        override fun getClusterItemContentDescription(item: Item): String = "Place ${item.id}"
    }

    private lateinit var activity: Activity
    private lateinit var googleMap: GoogleMap
    private lateinit var clusterManager: ClusterManager<Item>
    private lateinit var renderExecutor: ExecutorService
    private val activeRenderLatch = AtomicReference<CountDownLatch?>()

    private val executor = Executor { command ->
        val latch = CountDownLatch(1)
        activeRenderLatch.set(latch)
        renderExecutor.execute {
            try {
                command.run()
            } finally {
                latch.countDown()
            }
        }
    }

    private val center = LatLng(37.7749, -122.4194)
    private val clusteredItems = (1..5).map { Item(it, LatLng(center.latitude + it * 0.0001, center.longitude)) }
    private val singleItem = Item(id = 42, position = LatLng(38.0, -122.0), title = "Ferry Building")

    private val cluster = StaticCluster<Item>(center).apply { clusteredItems.forEach { add(it) } }
    private val singleItemCluster = StaticCluster<Item>(singleItem.position).apply { add(singleItem) }

    @Before
    fun setUp() {
        activity = Robolectric.buildActivity(Activity::class.java).create().get()
        val mapView = createTestMapView(width = 400, height = 400, activity = activity).apply {
            onStart()
            onResume()
        }
        googleMap = mapView.getMapBlocking()
        clusterManager = ClusterManager(activity, googleMap, UnconfinedTestDispatcher(), UnconfinedTestDispatcher())
        renderExecutor = Executors.newSingleThreadExecutor()
        ShadowLooper.idleMainLooper()
    }

    @After
    fun tearDown() {
        renderExecutor.shutdownNow()
    }

    private fun ClusterRenderer<Item>.renderAndIdle(clusters: Set<Cluster<Item>>) {
        setAnimation(false)
        activeRenderLatch.set(null)
        onClustersChanged(clusters)
        ShadowLooper.idleMainLooper()
        val latch = activeRenderLatch.get() ?: return
        val deadlineNanos = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
        while (!latch.await(1, TimeUnit.MILLISECONDS)) {
            ShadowLooper.idleMainLooper()
            check(System.nanoTime() < deadlineNanos) { "Timed out waiting for the render task" }
        }
        ShadowLooper.idleMainLooper()
    }

    @Test
    fun defaultRenderer_leavesContentDescriptionsUnset() {
        val capture = Capture()
        val renderer = DescribingRenderer(activity, googleMap, clusterManager, executor, capture)
        clusterManager.renderer = renderer

        renderer.renderAndIdle(setOf(cluster, singleItemCluster))

        assertThat(capture.clusterOptions.keys).containsExactly(cluster)
        assertThat(capture.itemOptions.keys).containsExactly(singleItem)
        assertThat(capture.clusterOptions.getValue(cluster).contentDescription()).isNull()
        assertThat(capture.itemOptions.getValue(singleItem).contentDescription()).isNull()
    }

    @Test
    fun overriddenDescriptions_areAppliedToClusterAndItemMarkers() {
        val capture = Capture()
        val renderer = DescribingRenderer(
            activity,
            googleMap,
            clusterManager,
            executor,
            capture,
            clusterDescription = { "Cluster of ${it.size} places" },
            itemDescription = { "Place ${it.id}: ${it.title}" },
        )
        clusterManager.renderer = renderer

        renderer.renderAndIdle(setOf(cluster, singleItemCluster))

        assertThat(capture.clusterOptions.getValue(cluster).contentDescription()).isEqualTo("Cluster of 5 places")
        assertThat(capture.itemOptions.getValue(singleItem).contentDescription())
            .isEqualTo("Place 42: Ferry Building")
        assertThat(renderer.getMarker(cluster)).isNotNull()
        assertThat(renderer.getMarker(singleItem)).isNotNull()
    }

    @Test
    fun nullDescription_keepsValueSetInOnBeforeClusterItemRendered() {
        val capture = Capture()
        val renderer = DescribingRenderer(
            activity,
            googleMap,
            clusterManager,
            executor,
            capture,
            presetItemDescription = "Set by the app",
        )
        clusterManager.renderer = renderer

        renderer.renderAndIdle(setOf(singleItemCluster))

        assertThat(capture.itemOptions.getValue(singleItem).contentDescription()).isEqualTo("Set by the app")
    }

    @Test
    fun overriddenItemDescription_winsOverValueSetInOnBeforeClusterItemRendered() {
        val capture = Capture()
        val renderer = DescribingRenderer(
            activity,
            googleMap,
            clusterManager,
            executor,
            capture,
            itemDescription = { "From getClusterItemContentDescription" },
            presetItemDescription = "Set by the app",
        )
        clusterManager.renderer = renderer

        renderer.renderAndIdle(setOf(singleItemCluster))

        assertThat(capture.itemOptions.getValue(singleItem).contentDescription())
            .isEqualTo("From getClusterItemContentDescription")
    }

    @Test
    fun multipleItemsRenderer_appliesDescriptions() {
        val capture = Capture()
        val renderer = DescribingMultipleItemsRenderer(activity, googleMap, clusterManager, executor, capture)
        clusterManager.renderer = renderer

        renderer.renderAndIdle(setOf(cluster, singleItemCluster))

        assertThat(capture.clusterOptions.getValue(cluster).contentDescription()).isEqualTo("Cluster of 5 places")
        assertThat(capture.itemOptions.getValue(singleItem).contentDescription()).isEqualTo("Place 42")
    }

    @Test
    fun advancedMarkersRenderer_appliesDescriptions() {
        // The fake map from maps-testing cannot create AdvancedMarker instances, so use a mock.
        val mockMap = mockk<GoogleMap>(relaxed = true)
        every { mockMap.addMarker(any()) } answers { mockk<AdvancedMarker>(relaxed = true) }
        val advancedClusterManager = ClusterManager<Item>(activity, mockMap)
        val capture = Capture()
        val renderer = DescribingAdvancedRenderer(activity, mockMap, advancedClusterManager, executor, capture)
        advancedClusterManager.renderer = renderer

        renderer.renderAndIdle(setOf(cluster, singleItemCluster))

        assertThat(capture.clusterOptions.getValue(cluster).contentDescription()).isEqualTo("Cluster of 5 places")
        assertThat(capture.itemOptions.getValue(singleItem).contentDescription()).isEqualTo("Place 42")
    }

    private companion object {
        const val PROBE = "content-description-probe"

        /**
         * [MarkerOptions] has no public getter for the content description, so find the private
         * field that holds it by setting a probe value.
         */
        val contentDescriptionField: Field by lazy {
            val probe = MarkerOptions().contentDescription(PROBE)
            MarkerOptions::class.java.declaredFields
                .filter { it.type == String::class.java }
                .onEach { it.isAccessible = true }
                .single { it.get(probe) == PROBE }
        }

        fun MarkerOptions.contentDescription(): String? = contentDescriptionField.get(this) as String?
    }
}
