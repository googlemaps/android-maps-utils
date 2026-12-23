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
import com.google.android.gms.maps.GoogleMap.OnCameraIdleListener
import com.google.android.gms.maps.GoogleMap.OnInfoWindowClickListener
import com.google.android.gms.maps.GoogleMap.OnInfoWindowCloseListener
import com.google.android.gms.maps.GoogleMap.OnMarkerClickListener
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.Marker
import com.google.maps.android.clustering.algo.Algorithm
import com.google.maps.android.clustering.algo.AreaClusterProviderAlgorithm
import com.google.maps.android.clustering.algo.NonHierarchicalDistanceBasedAlgorithm
import com.google.maps.android.clustering.algo.PreCachingAlgorithmDecorator
import com.google.maps.android.clustering.algo.ProgressAwareAlgorithm
import com.google.maps.android.clustering.algo.ScreenBasedAlgorithm
import com.google.maps.android.clustering.algo.ScreenBasedAlgorithmAdapter
import com.google.maps.android.clustering.view.ClusterRenderer
import com.google.maps.android.clustering.view.DefaultClusterRenderer
import com.google.maps.android.collections.MarkerManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.locks.ReadWriteLock
import java.util.concurrent.locks.ReentrantReadWriteLock
import kotlin.coroutines.CoroutineContext
import kotlin.jvm.JvmSuppressWildcards

/**
 * Groups many items on a map based on zoom level.
 *
 * ClusterManager should be added to the map as an:
 * - [com.google.android.gms.maps.GoogleMap.OnCameraIdleListener]
 * - [com.google.android.gms.maps.GoogleMap.OnMarkerClickListener]
 *
 * @param context the context used to create the default renderer.
 * @param map the map the clusters are rendered on.
 * @param markerManager the manager that owns the marker collections used by this ClusterManager.
 * @param mainContext the coroutine context used to deliver clusters to the renderer. It must
 * dispatch on the main thread.
 * @param backgroundContext the coroutine context used to compute clusters off the main thread.
 * Tests can pass a test dispatcher for both contexts to make clustering deterministic.
 */
public open class ClusterManager<T : ClusterItem>
public constructor(
    context: Context,
    private val map: GoogleMap,
    public val markerManager: MarkerManager,
    mainContext: CoroutineContext,
    private val backgroundContext: CoroutineContext,
) : OnCameraIdleListener,
    OnMarkerClickListener,
    OnInfoWindowClickListener,
    OnInfoWindowCloseListener {
    public val markerCollection: MarkerManager.Collection = markerManager.newCollection()
    public val clusterMarkerCollection: MarkerManager.Collection = markerManager.newCollection()

    private var mAlgorithm: ScreenBasedAlgorithm<T>
    private var mRenderer: ClusterRenderer<T>

    private var mPreviousCameraPosition: CameraPosition? = null
    private var mClusterTask: Job? = null
    private val mClusterTaskLock: ReadWriteLock = ReentrantReadWriteLock()

    private var mOnClusterItemClickListener: OnClusterItemClickListener<T>? = null
    private var mOnClusterInfoWindowClickListener: OnClusterInfoWindowClickListener<T>? = null
    private var mOnClusterInfoWindowCloseListener: OnClusterInfoWindowCloseListener<T>? = null
    private var mOnClusterInfoWindowLongClickListener: OnClusterInfoWindowLongClickListener<T>? = null
    private var mOnClusterItemInfoWindowClickListener: OnClusterItemInfoWindowClickListener<T>? = null
    private var mOnClusterItemInfoWindowCloseListener: OnClusterItemInfoWindowCloseListener<T>? = null
    private var mOnClusterItemInfoWindowLongClickListener: OnClusterItemInfoWindowLongClickListener<T>? = null
    private var mOnClusterClickListener: OnClusterClickListener<T>? = null

    private val scope = CoroutineScope(mainContext + SupervisorJob())

    /**
     * Creates a ClusterManager that renders on [Dispatchers.Main] and computes clusters on
     * [Dispatchers.Default].
     *
     * @param context the context used to create the default renderer.
     * @param map the map the clusters are rendered on.
     * @param markerManager the manager that owns the marker collections used by this
     * ClusterManager.
     */
    @JvmOverloads
    public constructor(
        context: Context,
        map: GoogleMap,
        markerManager: MarkerManager = MarkerManager(map),
    ) : this(context, map, markerManager, Dispatchers.Main, Dispatchers.Default)

    /**
     * Creates a ClusterManager with a default [MarkerManager] and the given coroutine contexts.
     *
     * @param context the context used to create the default renderer.
     * @param map the map the clusters are rendered on.
     * @param mainContext the coroutine context used to deliver clusters to the renderer. It must
     * dispatch on the main thread.
     * @param backgroundContext the coroutine context used to compute clusters off the main thread.
     */
    public constructor(
        context: Context,
        map: GoogleMap,
        mainContext: CoroutineContext,
        backgroundContext: CoroutineContext,
    ) : this(context, map, MarkerManager(map), mainContext, backgroundContext)

    /**
     * Creates a ClusterManager with a default [MarkerManager] that renders on [Dispatchers.Main]
     * and computes clusters on the given context.
     *
     * @param context the context used to create the default renderer.
     * @param map the map the clusters are rendered on.
     * @param backgroundContext the coroutine context used to compute clusters off the main thread.
     */
    public constructor(
        context: Context,
        map: GoogleMap,
        backgroundContext: CoroutineContext,
    ) : this(context, map, MarkerManager(map), Dispatchers.Main, backgroundContext)

    init {
        mRenderer = DefaultClusterRenderer(context, map, this)
        mAlgorithm =
            ScreenBasedAlgorithmAdapter(
                PreCachingAlgorithmDecorator(
                    NonHierarchicalDistanceBasedAlgorithm(),
                ),
            )
        mRenderer.onAdd()
    }

    public open var renderer: ClusterRenderer<T>
        get() = mRenderer
        set(value) {
            mRenderer.setOnClusterClickListener(null)
            mRenderer.setOnClusterItemClickListener(null)
            clusterMarkerCollection.clear()
            markerCollection.clear()
            mRenderer.onRemove()
            mRenderer = value
            mRenderer.onAdd()
            mRenderer.setOnClusterClickListener(mOnClusterClickListener)
            mRenderer.setOnClusterInfoWindowClickListener(mOnClusterInfoWindowClickListener)
            mRenderer.setOnClusterInfoWindowCloseListener(mOnClusterInfoWindowCloseListener)
            mRenderer.setOnClusterInfoWindowLongClickListener(mOnClusterInfoWindowLongClickListener)
            mRenderer.setOnClusterItemClickListener(mOnClusterItemClickListener)
            mRenderer.setOnClusterItemInfoWindowClickListener(mOnClusterItemInfoWindowClickListener)
            mRenderer.setOnClusterItemInfoWindowCloseListener(mOnClusterItemInfoWindowCloseListener)
            mRenderer.setOnClusterItemInfoWindowLongClickListener(mOnClusterItemInfoWindowLongClickListener)
            cluster()
        }

    public open var algorithm: Algorithm<T>
        get() = mAlgorithm
        set(value) {
            if (value is ScreenBasedAlgorithm<*>) {
                setAlgorithm(value as ScreenBasedAlgorithm<T>)
            } else {
                setAlgorithm(ScreenBasedAlgorithmAdapter(value))
            }
        }

    public open fun setAlgorithm(algorithm: ScreenBasedAlgorithm<T>) {
        algorithm.lock()
        try {
            val oldAlgorithm = this.algorithm
            mAlgorithm = algorithm

            oldAlgorithm.lock()
            try {
                algorithm.addItems(oldAlgorithm.items)
            } finally {
                oldAlgorithm.unlock()
            }
        } finally {
            algorithm.unlock()
        }

        val algo = mAlgorithm
        if (algo is ProgressAwareAlgorithm<*>) {
            algo.onProgressListener = mOnClusteringProgressListener
        }

        if (mAlgorithm.shouldReclusterOnMapMovement()) {
            mAlgorithm.onCameraChange(map.cameraPosition)
        }

        cluster()
    }

    private var mOnClusteringProgressListener: OnClusteringProgressListener? = null

    /**
     * Optional progress listener invoked during intensive spatial indexing passes (e.g. [ProgressAwareAlgorithm]).
     */
    public open var onClusteringProgressListener: OnClusteringProgressListener?
        get() = mOnClusteringProgressListener
        set(value) {
            mOnClusteringProgressListener = value
            val algo = mAlgorithm
            if (algo is ProgressAwareAlgorithm<*>) {
                algo.onProgressListener = value
            }
        }

    public open fun setAnimation(animate: Boolean) {
        mRenderer.setAnimation(animate)
    }

    /**
     * Removes all items from the cluster manager. After calling this method you must invoke
     * [.cluster] for the map to be cleared.
     */
    public open fun clearItems() {
        val algorithm = algorithm
        algorithm.lock()
        try {
            algorithm.clearItems()
        } finally {
            algorithm.unlock()
        }
    }

    /**
     * Adds items to clusters. After calling this method you must invoke [.cluster] for the
     * state of the clusters to be updated on the map.
     * @param items items to add to clusters
     * @return true if the cluster manager contents changed as a result of the call
     */
    public open fun addItems(items: Collection<@JvmSuppressWildcards T>?): Boolean {
        val algorithm = algorithm
        algorithm.lock()
        try {
            return algorithm.addItems(items!!)
        } finally {
            algorithm.unlock()
        }
    }

    /**
     * Adds an item to a cluster. After calling this method you must invoke [.cluster] for
     * the state of the clusters to be updated on the map.
     * @param myItem item to add to clusters
     * @return true if the cluster manager contents changed as a result of the call
     */
    public open fun addItem(myItem: T): Boolean {
        val algorithm = algorithm
        algorithm.lock()
        try {
            return algorithm.addItem(myItem)
        } finally {
            algorithm.unlock()
        }
    }

    public open fun diff(
        add: Collection<@JvmSuppressWildcards T>?,
        remove: Collection<@JvmSuppressWildcards T>?,
        modify: Collection<@JvmSuppressWildcards T>?,
    ) {
        val algorithm = algorithm
        algorithm.lock()
        try {
            // Add items
            if (add != null) {
                for (item in add) {
                    algorithm.addItem(item)
                }
            }

            // Remove items
            if (remove != null) {
                algorithm.removeItems(remove)
            }

            // Modify items
            if (modify != null) {
                for (item in modify) {
                    updateItem(item)
                }
            }
        } finally {
            algorithm.unlock()
        }
    }

    /**
     * Removes items from clusters. After calling this method you must invoke [.cluster] for
     * the state of the clusters to be updated on the map.
     * @param items items to remove from clusters
     * @return true if the cluster manager contents changed as a result of the call
     */
    public open fun removeItems(items: Collection<@JvmSuppressWildcards T>?): Boolean {
        val algorithm = algorithm
        algorithm.lock()
        try {
            return algorithm.removeItems(items!!)
        } finally {
            algorithm.unlock()
        }
    }

    /**
     * Removes an item from clusters. After calling this method you must invoke [.cluster]
     * for the state of the clusters to be updated on the map.
     * @param item item to remove from clusters
     * @return true if the item was removed from the cluster manager as a result of this call
     */
    public open fun removeItem(item: T): Boolean {
        val algorithm = algorithm
        algorithm.lock()
        try {
            return algorithm.removeItem(item)
        } finally {
            algorithm.unlock()
        }
    }

    /**
     * Updates an item in clusters. After calling this method you must invoke [.cluster] for
     * the state of the clusters to be updated on the map.
     * @param item item to update in clusters
     * @return true if the item was updated in the cluster manager, false if the item is not
     * contained within the cluster manager and the cluster manager contents are unchanged
     */
    public open fun updateItem(item: T): Boolean {
        val algorithm = algorithm
        algorithm.lock()
        try {
            return algorithm.updateItem(item)
        } finally {
            algorithm.unlock()
        }
    }

    /**
     * Sets an [AreaClusterProvider] to dynamically query clusters and individual markers based on the
     * visible map viewport and zoom level.
     *
     * @param provider The provider callback, or `null` to clear.
     */
    public open fun setAreaClusterProvider(provider: AreaClusterProvider<T>?) {
        if (provider != null) {
            val algo = AreaClusterProviderAlgorithm(provider)
            val currentBounds = try {
                map.projection.visibleRegion.latLngBounds
            } catch (e: Exception) {
                null
            }
            if (currentBounds != null) {
                algo.setVisibleBounds(currentBounds)
            }
            algorithm = algo
        }
    }

    /**
     * Force a re-cluster on the map. You should call this after adding, removing, updating,
     * or clearing item(s).
     */
    public open fun cluster() {
        mClusterTaskLock.writeLock().lock()
        try {
            // Attempt to cancel the in-flight request.
            mClusterTask?.cancel()
            val currentBounds = try {
                map.projection.visibleRegion.latLngBounds
            } catch (e: Exception) {
                null
            }
            if (currentBounds != null && mAlgorithm is AreaClusterProviderAlgorithm<*>) {
                @Suppress("UNCHECKED_CAST")
                (mAlgorithm as AreaClusterProviderAlgorithm<T>).setVisibleBounds(currentBounds)
            }
            mClusterTask =
                scope.launch {
                    val param = map.cameraPosition.zoom
                    val clusters =
                        withContext(backgroundContext) {
                            val algorithm = this@ClusterManager.algorithm
                            algorithm.lock()
                            try {
                                algorithm.getClusters(param)
                            } finally {
                                algorithm.unlock()
                            }
                        }
                    mRenderer.onClustersChanged(clusters)
                }
        } finally {
            mClusterTaskLock.writeLock().unlock()
        }
    }

    /**
     * Might re-cluster.
     */
    override fun onCameraIdle() {
        if (mRenderer is OnCameraIdleListener) {
            (mRenderer as OnCameraIdleListener).onCameraIdle()
        }

        mAlgorithm.onCameraChange(map.cameraPosition)

        // delegate clustering to the algorithm
        if (mAlgorithm.shouldReclusterOnMapMovement()) {
            cluster()

            // Don't re-compute clusters if the map has just been panned/tilted/rotated.
        } else if (mPreviousCameraPosition == null || mPreviousCameraPosition!!.zoom != map.cameraPosition.zoom) {
            mPreviousCameraPosition = map.cameraPosition
            cluster()
        }
    }

    override fun onMarkerClick(marker: Marker): Boolean = markerManager.onMarkerClick(marker)

    override fun onInfoWindowClick(marker: Marker) {
        markerManager.onInfoWindowClick(marker)
    }

    override fun onInfoWindowClose(marker: Marker) {
        markerManager.onInfoWindowClose(marker)
    }

    /**
     * Sets a callback that's invoked when a Cluster is tapped. Note: For this listener to function,
     * the ClusterManager must be added as a click listener to the map.
     */
    public open fun setOnClusterClickListener(listener: OnClusterClickListener<T>?) {
        mOnClusterClickListener = listener
        mRenderer.setOnClusterClickListener(listener)
    }

    /**
     * Sets a callback that's invoked when a Cluster info window is tapped. Note: For this listener to function,
     * the ClusterManager must be added as a info window click listener to the map.
     */
    public open fun setOnClusterInfoWindowClickListener(listener: OnClusterInfoWindowClickListener<T>?) {
        mOnClusterInfoWindowClickListener = listener
        mRenderer.setOnClusterInfoWindowClickListener(listener)
    }

    /**
     * Sets a callback that's invoked when a Cluster info window is closed.
     */
    public open fun setOnClusterInfoWindowCloseListener(listener: OnClusterInfoWindowCloseListener<T>?) {
        mOnClusterInfoWindowCloseListener = listener
        mRenderer.setOnClusterInfoWindowCloseListener(listener)
    }

    /**
     * Sets a callback that's invoked when a Cluster info window is long-pressed. Note: For this listener to function,
     * the ClusterManager must be added as a info window click listener to the map.
     */
    public open fun setOnClusterInfoWindowLongClickListener(listener: OnClusterInfoWindowLongClickListener<T>?) {
        mOnClusterInfoWindowLongClickListener = listener
        mRenderer.setOnClusterInfoWindowLongClickListener(listener)
    }

    /**
     * Sets a callback that's invoked when an individual ClusterItem is tapped. Note: For this
     * listener to function, the ClusterManager must be added as a click listener to the map.
     */
    public open fun setOnClusterItemClickListener(listener: OnClusterItemClickListener<T>?) {
        mOnClusterItemClickListener = listener
        mRenderer.setOnClusterItemClickListener(listener)
    }

    /**
     * Sets a callback that's invoked when an individual ClusterItem's Info Window is tapped. Note: For this
     * listener to function, the ClusterManager must be added as a info window click listener to the map.
     */
    public open fun setOnClusterItemInfoWindowClickListener(listener: OnClusterItemInfoWindowClickListener<T>?) {
        mOnClusterItemInfoWindowClickListener = listener
        mRenderer.setOnClusterItemInfoWindowClickListener(listener)
    }

    /**
     * Sets a callback that's invoked when an individual ClusterItem's Info Window is closed.
     */
    public open fun setOnClusterItemInfoWindowCloseListener(listener: OnClusterItemInfoWindowCloseListener<T>?) {
        mOnClusterItemInfoWindowCloseListener = listener
        mRenderer.setOnClusterItemInfoWindowCloseListener(listener)
    }

    /**
     * Sets a callback that's invoked when an individual ClusterItem's Info Window is long-pressed. Note: For this
     * listener to function, the ClusterManager must be added as a info window click listener to the map.
     */
    public open fun setOnClusterItemInfoWindowLongClickListener(
        listener: OnClusterItemInfoWindowLongClickListener<T>?,
    ) {
        mOnClusterItemInfoWindowLongClickListener = listener
        mRenderer.setOnClusterItemInfoWindowLongClickListener(listener)
    }

    /**
     * Called when a Cluster is clicked.
     */
    public fun interface OnClusterClickListener<T : ClusterItem> {
        /**
         * Called when cluster is clicked.
         * Return true if click has been handled
         * Return false and the click will dispatched to the next listener
         */
        public fun onClusterClick(cluster: Cluster<T>): Boolean
    }

    /**
     * Called when a Cluster's Info Window is clicked.
     */
    public fun interface OnClusterInfoWindowClickListener<T : ClusterItem> {
        public fun onClusterInfoWindowClick(cluster: Cluster<T>)
    }

    /**
     * Called when a Cluster's Info Window is closed.
     */
    public fun interface OnClusterInfoWindowCloseListener<T : ClusterItem> {
        public fun onClusterInfoWindowClose(cluster: Cluster<T>)
    }

    /**
     * Called when a Cluster's Info Window is long clicked.
     */
    public fun interface OnClusterInfoWindowLongClickListener<T : ClusterItem> {
        public fun onClusterInfoWindowLongClick(cluster: Cluster<T>)
    }

    /**
     * Called when an individual ClusterItem is clicked.
     */
    public fun interface OnClusterItemClickListener<T : ClusterItem> {
        /**
         * Called when `item` is clicked.
         *
         * @param item the item clicked
         *
         * @return true if the listener consumed the event (i.e. the default behavior should not
         * occur), false otherwise (i.e. the default behavior should occur).  The default behavior
         * is for the camera to move to the marker and an info window to appear.
         */
        public fun onClusterItemClick(item: T): Boolean
    }

    /**
     * Called when an individual ClusterItem's Info Window is clicked.
     */
    public fun interface OnClusterItemInfoWindowClickListener<T : ClusterItem> {
        public fun onClusterItemInfoWindowClick(item: T)
    }

    /**
     * Called when an individual ClusterItem's Info Window is closed.
     */
    public fun interface OnClusterItemInfoWindowCloseListener<T : ClusterItem> {
        public fun onClusterItemInfoWindowClose(item: T)
    }

    /**
     * Called when an individual ClusterItem's Info Window is long clicked.
     */
    public fun interface OnClusterItemInfoWindowLongClickListener<T : ClusterItem> {
        public fun onClusterItemInfoWindowLongClick(item: T)
    }

    /**
     * Called during intensive spatial indexing or clustering passes to report progress.
     */
    public fun interface OnClusteringProgressListener {
        /**
         * @param progress Progress ratio between 0.0f and 1.0f.
         */
        public fun onClusteringProgress(progress: Float)
    }
}
