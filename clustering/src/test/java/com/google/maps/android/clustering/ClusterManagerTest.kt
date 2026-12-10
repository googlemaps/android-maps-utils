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

package com.google.maps.android.clustering

import android.content.Context
import com.google.android.gms.maps.GoogleMap
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.Marker
import com.google.common.truth.Truth.assertThat
import com.google.maps.android.clustering.algo.GridBasedAlgorithm
import com.google.maps.android.clustering.algo.ScreenBasedAlgorithmAdapter
import com.google.maps.android.clustering.view.ClusterRenderer
import com.google.maps.android.clustering.view.ClusterRendererMultipleItems
import com.google.maps.android.clustering.view.DefaultAdvancedMarkersClusterRenderer
import com.google.maps.android.collections.MarkerManager
import io.mockk.clearMocks
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/**
 * Unit tests for [ClusterManager].
 */
@RunWith(RobolectricTestRunner::class)
class ClusterManagerTest {

    private class TestItem(lat: Double, lng: Double) : ClusterItem {
        override val position: LatLng = LatLng(lat, lng)
        override val title: String? = null
        override val snippet: String? = null
        override val zIndex: Float? = null
    }

    private lateinit var context: Context
    private lateinit var map: GoogleMap
    private lateinit var markerManager: MarkerManager
    private lateinit var clusterManager: ClusterManager<TestItem>

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        map = mockk(relaxed = true)
        markerManager = MarkerManager(map)
        clusterManager = ClusterManager(context, map, markerManager)
    }

    @Test
    fun testItemLifecycle() {
        val item1 = TestItem(10.0, 10.0)
        val item2 = TestItem(20.0, 20.0)

        assertThat(clusterManager.addItem(item1)).isTrue()
        assertThat(clusterManager.addItems(listOf(item2))).isTrue()

        assertThat(clusterManager.updateItem(item1)).isTrue()

        assertThat(clusterManager.removeItem(item1)).isTrue()
        assertThat(clusterManager.removeItems(listOf(item2))).isTrue()

        clusterManager.addItem(item1)
        clusterManager.clearItems()
    }

    @Test
    fun testAlgorithmAndRendererCustomization() {
        val customScreenAlgo = ScreenBasedAlgorithmAdapter(GridBasedAlgorithm<TestItem>())
        clusterManager.setAlgorithm(customScreenAlgo)
        assertThat(clusterManager.algorithm).isEqualTo(customScreenAlgo)

        val customBaseAlgo = GridBasedAlgorithm<TestItem>()
        clusterManager.algorithm = customBaseAlgo
        assertThat(clusterManager.algorithm).isInstanceOf(ScreenBasedAlgorithmAdapter::class.java)

        val customRenderer = mockk<ClusterRenderer<TestItem>>(relaxed = true)
        clusterManager.renderer = customRenderer
        assertThat(clusterManager.renderer).isEqualTo(customRenderer)
        verify { customRenderer.onAdd() }

        clusterManager.setAnimation(true)
    }

    @Test
    fun testDelegatedMapEvents() {
        val mockMarker = mockk<Marker>(relaxed = true)

        clusterManager.onCameraIdle()
        clusterManager.onMarkerClick(mockMarker)
        clusterManager.onInfoWindowClick(mockMarker)
        clusterManager.onInfoWindowClose(mockMarker)
    }

    @Test
    fun testListenerSetters() {
        val clusterClickListener = ClusterManager.OnClusterClickListener<TestItem> { true }
        val itemClickListener = ClusterManager.OnClusterItemClickListener<TestItem> { true }
        val clusterInfoClickListener = ClusterManager.OnClusterInfoWindowClickListener<TestItem> {}
        val clusterInfoCloseListener = ClusterManager.OnClusterInfoWindowCloseListener<TestItem> {}
        val itemInfoClickListener = ClusterManager.OnClusterItemInfoWindowClickListener<TestItem> {}
        val itemInfoCloseListener = ClusterManager.OnClusterItemInfoWindowCloseListener<TestItem> {}

        clusterManager.setOnClusterClickListener(clusterClickListener)
        clusterManager.setOnClusterItemClickListener(itemClickListener)
        clusterManager.setOnClusterInfoWindowClickListener(clusterInfoClickListener)
        clusterManager.setOnClusterInfoWindowCloseListener(clusterInfoCloseListener)
        clusterManager.setOnClusterItemInfoWindowClickListener(itemInfoClickListener)
        clusterManager.setOnClusterItemInfoWindowCloseListener(itemInfoCloseListener)
    }

    @Test
    fun testClusterRunsOnInjectedContexts() {
        val scheduler = TestCoroutineScheduler()
        val mainDispatcher = StandardTestDispatcher(scheduler)
        val backgroundDispatcher = StandardTestDispatcher(scheduler)
        every { map.cameraPosition } returns CameraPosition(LatLng(0.0, 0.0), 10f, 0f, 0f)
        val manager =
            ClusterManager<TestItem>(
                context,
                map,
                markerManager,
                mainDispatcher,
                backgroundDispatcher,
            )
        val renderer = mockk<ClusterRenderer<TestItem>>(relaxed = true)
        manager.renderer = renderer
        scheduler.advanceUntilIdle()
        clearMocks(renderer)

        manager.addItem(TestItem(10.0, 10.0))
        manager.cluster()
        verify(exactly = 0) { renderer.onClustersChanged(any()) }

        scheduler.advanceUntilIdle()
        verify(exactly = 1) { renderer.onClustersChanged(match { it.size == 1 }) }
    }

    private class MutableTestItem(
        override var position: LatLng,
        override var title: String?,
        override var snippet: String?,
        override var zIndex: Float?,
    ) : ClusterItem

    private class TestableDefaultClusterRenderer(
        context: Context,
        map: GoogleMap,
        clusterManager: ClusterManager<MutableTestItem>,
    ) : com.google.maps.android.clustering.view.DefaultClusterRenderer<MutableTestItem>(context, map, clusterManager) {
        fun invokeOnClusterItemUpdated(item: MutableTestItem, marker: Marker) {
            onClusterItemUpdated(item, marker)
        }
    }

    @Test
    fun testOnClusterItemUpdated_clearsNullSnippetAndUpdatesZIndex() {
        val mutableClusterManager = ClusterManager<MutableTestItem>(context, map, markerManager)
        val renderer = TestableDefaultClusterRenderer(context, map, mutableClusterManager)
        val mockMarker = mockk<Marker>(relaxed = true)
        var markerPosition = LatLng(37.7749, -122.4194)
        var markerTitle: String? = "Initial Title"
        var markerSnippet: String? = "Initial Snippet"
        var markerZIndex = 1.0f

        every { mockMarker.position } answers { markerPosition }
        every { mockMarker.setPosition(any()) } answers { markerPosition = firstArg() }
        every { mockMarker.title } answers { markerTitle }
        every { mockMarker.setTitle(any()) } answers { markerTitle = firstArg() }
        every { mockMarker.snippet } answers { markerSnippet }
        every { mockMarker.setSnippet(any()) } answers { markerSnippet = firstArg() }
        every { mockMarker.zIndex } answers { markerZIndex }
        every { mockMarker.setZIndex(any()) } answers { markerZIndex = firstArg() }
        every { mockMarker.isInfoWindowShown } returns false

        val item = MutableTestItem(LatLng(37.7749, -122.4194), "Initial Title", null, 10.0f)
        renderer.invokeOnClusterItemUpdated(item, mockMarker)

        assertThat(markerSnippet).isNull()
        assertThat(markerZIndex).isEqualTo(10.0f)
    }

    @Test
    fun testInfoWindowCloseListener_doesNotHijackMapListenerUntilRegistered() {
        // DefaultClusterRenderer.onAdd() ran in setUp() without a close listener.
        verify(exactly = 0) { map.setOnInfoWindowCloseListener(any()) }

        // Swapping to ClusterRendererMultipleItems and DefaultAdvancedMarkersClusterRenderer
        // without setting a close listener must still not register on GoogleMap.
        clusterManager.renderer = ClusterRendererMultipleItems(context, map, clusterManager)
        verify(exactly = 0) { map.setOnInfoWindowCloseListener(any()) }

        clusterManager.renderer = DefaultAdvancedMarkersClusterRenderer(context, map, clusterManager)
        verify(exactly = 0) { map.setOnInfoWindowCloseListener(any()) }

        // Clearing with null must also not register on GoogleMap.
        clusterManager.setOnClusterInfoWindowCloseListener(null)
        clusterManager.setOnClusterItemInfoWindowCloseListener(null)
        verify(exactly = 0) { map.setOnInfoWindowCloseListener(any()) }

        // Registering a non-null close listener lazily registers MarkerManager on GoogleMap.
        clusterManager.setOnClusterItemInfoWindowCloseListener {}
        verify(exactly = 1) { map.setOnInfoWindowCloseListener(markerManager) }
    }

    @Test
    fun testCustomClusterRenderer_withoutCloseOverrides_remainsCompatible() {
        val legacyRenderer = object : ClusterRenderer<TestItem> {
            override fun onClustersChanged(clusters: Set<Cluster<TestItem>>) {}
            override fun setOnClusterClickListener(listener: ClusterManager.OnClusterClickListener<TestItem>?) {}
            override fun setOnClusterInfoWindowClickListener(
                listener: ClusterManager.OnClusterInfoWindowClickListener<TestItem>?,
            ) {}
            override fun setOnClusterInfoWindowLongClickListener(
                listener: ClusterManager.OnClusterInfoWindowLongClickListener<TestItem>?,
            ) {}
            override fun setOnClusterItemClickListener(
                listener: ClusterManager.OnClusterItemClickListener<TestItem>?,
            ) {}
            override fun setOnClusterItemInfoWindowClickListener(
                listener: ClusterManager.OnClusterItemInfoWindowClickListener<TestItem>?,
            ) {}
            override fun setOnClusterItemInfoWindowLongClickListener(
                listener: ClusterManager.OnClusterItemInfoWindowLongClickListener<TestItem>?,
            ) {}
            override fun setAnimation(animate: Boolean) {}
            override fun setAnimationDuration(animationDurationMs: Long) {}
            override fun onAdd() {}
            override fun onRemove() {}
            override fun getColor(clusterSize: Int): Int = 0
            override fun getClusterTextAppearance(clusterSize: Int): Int = 0
        }

        clusterManager.renderer = legacyRenderer
        clusterManager.setOnClusterInfoWindowCloseListener {}
        clusterManager.setOnClusterItemInfoWindowCloseListener {}
        verify(exactly = 0) { map.setOnInfoWindowCloseListener(any()) }
    }
}
