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
import com.google.android.gms.maps.CameraUpdateFactory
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

    /** Equal by [id] and [position] only, so a title change keeps the item equal, like an update. */
    private data class Item(val id: Int, override val position: LatLng, override val zIndex: Float? = null) :
        ClusterItem {
        override var title: String? = null
        override val snippet: String? = null
    }

    /** Records the options of every marker the renderer creates and every call to the hooks. */
    private class Capture {
        val clusterOptions = mutableMapOf<Cluster<Item>, MarkerOptions>()
        val itemOptions = mutableMapOf<Item, MarkerOptions>()
        val itemZIndexBeforeHook = mutableMapOf<Item, Float>()
        val clusterDescriptionCalls = mutableListOf<Cluster<Item>>()
        val itemDescriptionCalls = mutableListOf<Item>()
    }

    private class DescribingRenderer(
        context: Context,
        map: GoogleMap,
        clusterManager: ClusterManager<Item>,
        executor: Executor,
        private val capture: Capture,
        private val clusterDescription: ((Cluster<Item>) -> String?)? = null,
        private val itemDescription: ((Item) -> String?)? = null,
        private val presetClusterDescription: String? = null,
        private val presetItemDescription: String? = null,
    ) : DefaultClusterRenderer<Item>(context, map, clusterManager, executor) {
        override fun onBeforeClusterRendered(cluster: Cluster<Item>, markerOptions: MarkerOptions) {
            super.onBeforeClusterRendered(cluster, markerOptions)
            presetClusterDescription?.let { markerOptions.contentDescription(it) }
            capture.clusterOptions[cluster] = markerOptions
        }

        override fun onBeforeClusterItemRendered(item: Item, markerOptions: MarkerOptions) {
            // Does not call super, like many apps that only set a custom icon.
            presetItemDescription?.let { markerOptions.contentDescription(it) }
            capture.itemOptions[item] = markerOptions
        }

        override fun getClusterContentDescription(cluster: Cluster<Item>): String? {
            capture.clusterDescriptionCalls += cluster
            return clusterDescription?.invoke(cluster) ?: super.getClusterContentDescription(cluster)
        }

        override fun getClusterItemContentDescription(item: Item): String? {
            capture.itemDescriptionCalls += item
            return itemDescription?.invoke(item) ?: super.getClusterItemContentDescription(item)
        }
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
            capture.itemZIndexBeforeHook[item] = markerOptions.zIndex
            super.onBeforeClusterItemRendered(item, markerOptions)
            capture.itemOptions[item] = markerOptions
        }

        override fun getClusterContentDescription(cluster: Cluster<Item>): String {
            capture.clusterDescriptionCalls += cluster
            return "Cluster of ${cluster.size} places"
        }

        override fun getClusterItemContentDescription(item: Item): String {
            capture.itemDescriptionCalls += item
            return "Place ${item.id}"
        }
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
    private val singleItem = Item(id = 42, position = LatLng(38.0, -122.0)).apply { title = "Ferry Building" }

    /** Clustered into one cluster at zoom 10 and split into six markers at zoom 20. */
    private val spreadItems = (1..6).map {
        Item(100 + it, LatLng(center.latitude + it * 0.0001, center.longitude + it * 0.0001))
    }

    private val cluster = StaticCluster<Item>(center).apply { clusteredItems.forEach { add(it) } }
    private val singleItemCluster = singletonCluster(singleItem)

    private fun singletonCluster(item: Item) = StaticCluster<Item>(item.position).apply { add(item) }

    private fun describe(cluster: Cluster<Item>) = "Cluster of ${cluster.size} places"

    private fun describe(item: Item) = "Place ${item.id}"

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

    private fun ClusterRenderer<Item>.renderAndIdle(clusters: Set<Cluster<Item>>, animate: Boolean = false) {
        setAnimation(animate)
        activeRenderLatch.set(null)
        onClustersChanged(clusters)
        ShadowLooper.idleMainLooper()
        val latch = activeRenderLatch.get() ?: return
        val deadlineNanos = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
        while (!latch.await(1, TimeUnit.MILLISECONDS)) {
            // Advance the clock too, so marker animations and delayed marker work can finish.
            ShadowLooper.idleMainLooper(FRAME_MS, TimeUnit.MILLISECONDS)
            check(System.nanoTime() < deadlineNanos) { "Timed out waiting for the render task" }
        }
        ShadowLooper.idleMainLooper(1, TimeUnit.SECONDS)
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
            clusterDescription = { describe(it) },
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
    fun nullDescription_keepsValueSetInOnBeforeClusterRendered() {
        val capture = Capture()
        val renderer = DescribingRenderer(
            activity,
            googleMap,
            clusterManager,
            executor,
            capture,
            presetClusterDescription = "Cluster set by the app",
        )
        clusterManager.renderer = renderer

        renderer.renderAndIdle(setOf(cluster))

        assertThat(capture.clusterDescriptionCalls).containsExactly(cluster)
        assertThat(capture.clusterOptions.getValue(cluster).contentDescription()).isEqualTo("Cluster set by the app")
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
    fun zoomInAndOut_describesEveryMarkerCreatedByTheRecluster() {
        val capture = Capture()
        val renderer = DescribingRenderer(
            activity,
            googleMap,
            clusterManager,
            executor,
            capture,
            clusterDescription = { describe(it) },
            itemDescription = { describe(it) },
        )
        clusterManager.renderer = renderer
        clusterManager.addItems(spreadItems)

        googleMap.moveCamera(CameraUpdateFactory.newLatLngZoom(center, 10f))
        val lowZoomCluster = clusterManager.algorithm.getClusters(10f).single()
        renderer.renderAndIdle(setOf(lowZoomCluster))

        assertThat(capture.clusterOptions.getValue(lowZoomCluster).contentDescription())
            .isEqualTo("Cluster of 6 places")

        googleMap.moveCamera(CameraUpdateFactory.newLatLngZoom(center, 20f))
        val highZoomClusters = clusterManager.algorithm.getClusters(20f)
        assertThat(highZoomClusters).hasSize(spreadItems.size)
        renderer.renderAndIdle(highZoomClusters)

        assertThat(capture.itemDescriptionCalls).containsExactlyElementsIn(spreadItems)
        spreadItems.forEach { item ->
            assertThat(renderer.getMarker(item)).isNotNull()
            assertThat(capture.itemOptions.getValue(item).contentDescription()).isEqualTo(describe(item))
        }
        assertThat(renderer.getMarker(lowZoomCluster)).isNull()

        // Zooming back out creates a new marker for the cluster, so the hook runs again.
        capture.clusterOptions.clear()
        googleMap.moveCamera(CameraUpdateFactory.newLatLngZoom(center, 10f))
        val zoomedOutCluster = clusterManager.algorithm.getClusters(10f).single()
        renderer.renderAndIdle(setOf(zoomedOutCluster))

        assertThat(capture.clusterDescriptionCalls).hasSize(2)
        assertThat(renderer.getMarker(zoomedOutCluster)).isNotNull()
        assertThat(capture.clusterOptions.getValue(zoomedOutCluster).contentDescription())
            .isEqualTo("Cluster of 6 places")
    }

    @Test
    fun clusterWhoseSizeChanges_getsNewMarkerWithFreshDescription() {
        val capture = Capture()
        val renderer = DescribingRenderer(
            activity,
            googleMap,
            clusterManager,
            executor,
            capture,
            clusterDescription = { describe(it) },
        )
        clusterManager.renderer = renderer

        renderer.renderAndIdle(setOf(cluster))
        val oldMarker = renderer.getMarker(cluster)

        val grownCluster = StaticCluster<Item>(center).apply {
            clusteredItems.forEach { add(it) }
            add(Item(6, LatLng(center.latitude + 0.0006, center.longitude)))
        }
        renderer.renderAndIdle(setOf(grownCluster))

        assertThat(capture.clusterDescriptionCalls).containsExactly(cluster, grownCluster).inOrder()
        assertThat(renderer.getMarker(grownCluster)).isNotSameInstanceAs(oldMarker)
        assertThat(capture.clusterOptions.getValue(grownCluster).contentDescription())
            .isEqualTo("Cluster of 6 places")
    }

    @Test
    fun reusedItemMarker_keepsFirstDescriptionAndDoesNotCallHookAgain() {
        val capture = Capture()
        val renderer = DescribingRenderer(
            activity,
            googleMap,
            clusterManager,
            executor,
            capture,
            itemDescription = { "Place ${it.id}: ${it.title}" },
        )
        clusterManager.renderer = renderer

        renderer.renderAndIdle(setOf(cluster, singleItemCluster))
        val marker = checkNotNull(renderer.getMarker(singleItem))
        val firstOptions = capture.itemOptions.getValue(singleItem)

        // Like ClusterManager.updateItem: the item stays equal, only its title changes.
        singleItem.title = "Ferry Building (closed)"
        renderer.renderAndIdle(setOf(singleItemCluster))

        assertThat(capture.itemDescriptionCalls).containsExactly(singleItem)
        assertThat(renderer.getMarker(singleItem)).isSameInstanceAs(marker)
        // onClusterItemUpdated refreshed the title, but the description stays the first one.
        assertThat(marker.title).isEqualTo("Ferry Building (closed)")
        assertThat(capture.itemOptions.getValue(singleItem)).isSameInstanceAs(firstOptions)
        assertThat(firstOptions.contentDescription()).isEqualTo("Place 42: Ferry Building")
    }

    @Test
    fun animatedZoomIn_describesMarkersCreatedAtTheClusterPosition() {
        val capture = Capture()
        val renderer = DescribingRenderer(
            activity,
            googleMap,
            clusterManager,
            executor,
            capture,
            clusterDescription = { describe(it) },
            itemDescription = { describe(it) },
        )
        clusterManager.renderer = renderer
        clusterManager.addItems(spreadItems)

        googleMap.moveCamera(CameraUpdateFactory.newLatLngZoom(center, 10f))
        renderer.renderAndIdle(clusterManager.algorithm.getClusters(10f), animate = true)
        googleMap.moveCamera(CameraUpdateFactory.newLatLngZoom(center, 20f))
        renderer.renderAndIdle(clusterManager.algorithm.getClusters(20f), animate = true)

        // Markers that animate out of the old cluster are created at its position, not their own.
        val animatedItems = spreadItems.filter { capture.itemOptions.getValue(it).position != it.position }
        assertThat(animatedItems).isNotEmpty()
        spreadItems.forEach { item ->
            assertThat(renderer.getMarker(item)).isNotNull()
            assertThat(capture.itemOptions.getValue(item).contentDescription()).isEqualTo(describe(item))
        }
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
    fun multipleItemsRenderer_describesItemMarkersPositionedFromTheClusterCache() {
        val items = (1..4).map { Item(200 + it, LatLng(center.latitude + it * 0.0001, center.longitude), 7f) }
        val itemsCluster = StaticCluster<Item>(center).apply { items.forEach { add(it) } }
        val capture = Capture()
        val renderer = DescribingMultipleItemsRenderer(activity, googleMap, clusterManager, executor, capture)
        clusterManager.renderer = renderer

        renderer.renderAndIdle(setOf(itemsCluster))
        renderer.renderAndIdle(items.map { singletonCluster(it) }.toSet())

        items.forEach { item ->
            // The cluster cache branch positions the marker but, unlike the plain branch, does not
            // copy the item zIndex before onBeforeClusterItemRendered, so this proves which ran.
            assertThat(capture.itemZIndexBeforeHook.getValue(item)).isEqualTo(0f)
            assertThat(capture.itemOptions.getValue(item).position).isEqualTo(item.position)
            assertThat(capture.itemOptions.getValue(item).contentDescription()).isEqualTo(describe(item))
            assertThat(renderer.getMarker(item)).isNotNull()
        }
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
        const val FRAME_MS = 16L

        /**
         * [MarkerOptions] has no public getter for the content description, and the fake map from
         * maps-testing does not keep it on the marker, so the tests read the private field that
         * holds it. The field name is obfuscated in Play services, so the field is found by the
         * value it holds after setting a probe. If an SDK update changes how the value is stored,
         * this fails with a clear message instead of making the assertions pass or fail silently.
         */
        val contentDescriptionField: Field by lazy {
            val probe = MarkerOptions().contentDescription(PROBE)
            val matches = MarkerOptions::class.java.declaredFields
                .filter { it.type == String::class.java }
                .onEach { it.isAccessible = true }
                .filter { it.get(probe) == PROBE }
            check(matches.size == 1) {
                "Expected exactly one String field of MarkerOptions to hold the content description, " +
                    "found ${matches.map { it.name }}. Update this helper for the current Play services SDK."
            }
            matches.single()
        }

        fun MarkerOptions.contentDescription(): String? = contentDescriptionField.get(this) as String?
    }
}
