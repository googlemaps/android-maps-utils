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
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.GoogleMap
import com.google.android.gms.maps.MapView
import com.google.android.gms.maps.model.AdvancedMarker
import com.google.android.gms.maps.model.AdvancedMarkerOptions
import com.google.android.gms.maps.model.LatLng
import com.google.common.truth.Truth.assertThat
import com.google.maps.android.clustering.Cluster
import com.google.maps.android.clustering.ClusterItem
import com.google.maps.android.clustering.ClusterManager
import com.google.maps.android.collections.MarkerManager
import com.google.maps.android.robolectric.MapsRobolectricTestRunner
import com.google.maps.android.robolectric.createTestMapView
import com.google.maps.android.robolectric.getMapBlocking
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.TestDispatcher
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

/**
 * Robolectric tests verifying info window close listener delegation across
 * [DefaultClusterRenderer], [ClusterRendererMultipleItems], and
 * [DefaultAdvancedMarkersClusterRenderer].
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(MapsRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class ClusterInfoWindowCloseRobolectricTest {

    private data class TestItem(
        val id: String,
        override val position: LatLng,
        override val title: String? = id,
        override val snippet: String? = null,
        override val zIndex: Float? = null,
    ) : ClusterItem

    private lateinit var activity: Activity
    private lateinit var mapView: MapView
    private lateinit var googleMap: GoogleMap
    private lateinit var scheduler: TestCoroutineScheduler
    private lateinit var mainDispatcher: TestDispatcher
    private lateinit var backgroundDispatcher: TestDispatcher

    @Before
    fun setUp() {
        activity = Robolectric.buildActivity(Activity::class.java).create().get()
        mapView = createTestMapView(width = 400, height = 400, activity = activity).apply {
            onStart()
            onResume()
        }
        googleMap = mapView.getMapBlocking()
        googleMap.moveCamera(CameraUpdateFactory.newLatLngZoom(LatLng(0.0, 0.0), 10f))
        ShadowLooper.idleMainLooper()

        scheduler = TestCoroutineScheduler()
        mainDispatcher = StandardTestDispatcher(scheduler)
        backgroundDispatcher = StandardTestDispatcher(scheduler)
    }

    private fun pumpUntilSettled() {
        scheduler.advanceUntilIdle()
        repeat(30) {
            ShadowLooper.idleMainLooper()
            Thread.sleep(5)
        }
        ShadowLooper.idleMainLooper()
    }

    private fun createClusterManager(map: GoogleMap = googleMap): ClusterManager<TestItem> = ClusterManager(
        activity,
        map,
        MarkerManager(map),
        mainDispatcher,
        backgroundDispatcher,
    )

    private fun verifyClusterAndItemInfoWindowClose(
        map: GoogleMap = googleMap,
        rendererFactory: (ClusterManager<TestItem>) -> ClusterRenderer<TestItem>,
    ) {
        val clusterManager = createClusterManager(map)
        val renderer = rendererFactory(clusterManager)
        renderer.setAnimation(false)
        clusterManager.renderer = renderer
        pumpUntilSettled()

        val closedItems = mutableListOf<TestItem>()
        val closedClusters = mutableListOf<Cluster<TestItem>>()
        clusterManager.setOnClusterItemInfoWindowCloseListener { closedItems.add(it) }
        clusterManager.setOnClusterInfoWindowCloseListener { closedClusters.add(it) }

        // Single item far from the cluster (rendered as individual marker).
        val singleItem = TestItem("single", LatLng(0.1, 0.1))
        // Five tightly grouped items (rendered as a cluster marker).
        val clusterItems = (1..5).map { idx ->
            TestItem("cluster-$idx", LatLng(0.0 + idx * 0.0001, 0.0 + idx * 0.0001))
        }
        clusterManager.addItem(singleItem)
        clusterManager.addItems(clusterItems)
        clusterManager.cluster()
        pumpUntilSettled()

        val itemMarkers = clusterManager.markerCollection.getMarkers()
        val clusterMarkers = clusterManager.clusterMarkerCollection.getMarkers()
        assertThat(itemMarkers).hasSize(1)
        assertThat(clusterMarkers).hasSize(1)

        val itemMarker = itemMarkers.first()
        val clusterMarker = clusterMarkers.first()

        clusterManager.onInfoWindowClose(itemMarker)
        assertThat(closedItems).containsExactly(singleItem)
        assertThat(closedClusters).isEmpty()

        clusterManager.onInfoWindowClose(clusterMarker)
        assertThat(closedClusters).hasSize(1)
        assertThat(closedClusters.first().size).isEqualTo(5)

        // Clearing listeners stops further callbacks.
        clusterManager.setOnClusterItemInfoWindowCloseListener(null)
        clusterManager.setOnClusterInfoWindowCloseListener(null)
        clusterManager.onInfoWindowClose(itemMarker)
        clusterManager.onInfoWindowClose(clusterMarker)
        assertThat(closedItems).hasSize(1)
        assertThat(closedClusters).hasSize(1)
    }

    @Test
    fun defaultClusterRenderer_deliversItemAndClusterInfoWindowCloseEvents() {
        verifyClusterAndItemInfoWindowClose { manager ->
            DefaultClusterRenderer(activity, googleMap, manager)
        }
    }

    @Test
    fun clusterRendererMultipleItems_deliversItemAndClusterInfoWindowCloseEvents() {
        verifyClusterAndItemInfoWindowClose { manager ->
            ClusterRendererMultipleItems(activity, googleMap, manager)
        }
    }

    @Test
    fun defaultAdvancedMarkersClusterRenderer_deliversItemAndClusterInfoWindowCloseEvents() {
        val advancedMap = mockk<GoogleMap>(relaxed = true) {
            every { cameraPosition } answers { googleMap.cameraPosition }
            every { projection } answers { googleMap.projection }
            every { addMarker(any<AdvancedMarkerOptions>()) } answers {
                val opts = firstArg<AdvancedMarkerOptions>()
                mockk<AdvancedMarker>(relaxed = true) {
                    every { position } returns (opts.position ?: LatLng(0.0, 0.0))
                }
            }
        }
        verifyClusterAndItemInfoWindowClose(map = advancedMap) { manager ->
            DefaultAdvancedMarkersClusterRenderer(activity, advancedMap, manager)
        }
    }

    @Test
    fun closeListenerRegisteredBeforeRendererSwap_isPreservedOnNewRenderer() {
        val clusterManager = createClusterManager()
        val closedItems = mutableListOf<TestItem>()
        clusterManager.setOnClusterItemInfoWindowCloseListener { closedItems.add(it) }

        val newRenderer = DefaultClusterRenderer(activity, googleMap, clusterManager).apply {
            setAnimation(false)
        }
        clusterManager.renderer = newRenderer
        pumpUntilSettled()

        val item = TestItem("preserved", LatLng(0.0, 0.0))
        clusterManager.addItem(item)
        clusterManager.cluster()
        pumpUntilSettled()

        val itemMarker = clusterManager.markerCollection.getMarkers().first()
        clusterManager.onInfoWindowClose(itemMarker)
        assertThat(closedItems).containsExactly(item)
    }
}
