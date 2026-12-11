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
package com.google.maps.android.data.renderer.mapview

import com.google.android.gms.maps.GoogleMap
import com.google.android.gms.maps.model.AdvancedMarkerOptions
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.GroundOverlayOptions
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.MarkerOptions
import com.google.android.gms.maps.model.PinConfig
import com.google.android.gms.maps.model.PolygonOptions
import com.google.android.gms.maps.model.PolylineOptions
import com.google.maps.android.collections.GroundOverlayManager
import com.google.maps.android.collections.MarkerManager
import com.google.maps.android.collections.PolygonManager
import com.google.maps.android.collections.PolylineManager
import com.google.maps.android.data.renderer.DataRenderer
import com.google.maps.android.data.renderer.IconProvider
import com.google.maps.android.data.renderer.model.CompositeStyle
import com.google.maps.android.data.renderer.model.DataLayer
import com.google.maps.android.data.renderer.model.DataScene
import com.google.maps.android.data.renderer.model.Feature
import com.google.maps.android.data.renderer.model.Geometry
import com.google.maps.android.data.renderer.model.GroundOverlay
import com.google.maps.android.data.renderer.model.GroundOverlayStyle
import com.google.maps.android.data.renderer.model.LineString
import com.google.maps.android.data.renderer.model.LineStyle
import com.google.maps.android.data.renderer.model.MultiGeometry
import com.google.maps.android.data.renderer.model.Point
import com.google.maps.android.data.renderer.model.PointGeometry
import com.google.maps.android.data.renderer.model.PointStyle
import com.google.maps.android.data.renderer.model.Polygon
import com.google.maps.android.data.renderer.model.PolygonStyle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.IdentityHashMap

/**
 * A concrete implementation of the [DataRenderer] interface that renders a [DataScene] onto a [GoogleMap].
 *
 * This class is responsible for translating the platform-agnostic [DataScene] and [Feature] models
 * into specific Google Maps SDK objects (e.g., Markers, Polylines, Polygons).
 *
 * @property map The [GoogleMap] instance to render features on.
 */
public class MapViewRenderer
internal constructor(
    private val map: GoogleMap,
    private val iconProvider: IconProvider,
    internal val markerCollection: MarkerManager.Collection?,
    internal val polygonCollection: PolygonManager.Collection?,
    internal val polylineCollection: PolylineManager.Collection?,
    internal val groundOverlayCollection: GroundOverlayManager.Collection?,
) : DataRenderer {
    @JvmOverloads
    public constructor(
        map: GoogleMap,
        iconProvider: IconProvider,
        markerManager: MarkerManager? = null,
        polygonManager: PolygonManager? = null,
        polylineManager: PolylineManager? = null,
        groundOverlayManager: GroundOverlayManager? = null,
    ) : this(
        map = map,
        iconProvider = iconProvider,
        markerCollection = markerManager?.newCollection(),
        polygonCollection = polygonManager?.newCollection(),
        polylineCollection = polylineManager?.newCollection(),
        groundOverlayCollection = groundOverlayManager?.newCollection(),
    )

    // Scope for all coroutines launched by this renderer.
    // Using SupervisorJob so that failure of one icon load doesn't cancel others.
    private val rendererScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    /**
     * Controls whether to use the new Advanced Markers API (if available) or legacy Markers.
     * Default is false (legacy Markers).
     */
    public var useAdvancedMarkers: Boolean = false

    /**
     * Multiplier applied to [LineStyle.width] and [PolygonStyle.strokeWidth] when building
     * [PolylineOptions] and [PolygonOptions].
     *
     * By default (`1f`), style widths are forwarded to the Maps SDK as raw physical pixels
     * (matching OGC KML 2.2 §12.8). Set this to `resources.displayMetrics.density` (or
     * `LocalDensity.current.density` in Compose) to interpret stroke widths as
     * density-independent pixels (dp) on high-DPI displays for visual parity with iOS points.
     *
     * Changing this property only affects features added afterwards; polylines and polygons
     * already on the map retain their previous stroke widths unless their layer or feature is
     * re-added (for example via [addLayer] or [render]).
     *
     * Must be a finite positive value (`> 0f`).
     */
    public var strokeWidthScale: Float = 1f
        set(value) {
            require(value.isFinite() && value > 0f) {
                "strokeWidthScale must be a finite positive value, but was $value"
            }
            field = value
        }

    // Cache for local images (e.g. from KMZ files)
    private val localImages = mutableMapOf<String, android.graphics.Bitmap>()

    // Cache for pre-constructed BitmapDescriptors (e.g. from legacy GeoJsonPointStyle)
    private val localDescriptors = mutableMapOf<String, com.google.android.gms.maps.model.BitmapDescriptor>()

    /**
     * Caches an image for a specific URL.
     * This is useful for KMZ files or other scenarios where images are loaded locally
     * and should be used instead of fetching from the network.
     *
     * @param url The URL associated with the image.
     * @param bitmap The bitmap to cache.
     */
    public fun cacheImageData(url: String, bitmap: android.graphics.Bitmap) {
        localImages[url] = bitmap
    }

    internal fun cacheIconDescriptor(url: String, descriptor: com.google.android.gms.maps.model.BitmapDescriptor) {
        localDescriptors[url] = descriptor
    }

    // Track rendered map objects for each feature so we can remove them later
    private val renderedFeatures = IdentityHashMap<Feature, MutableList<Any>>()

    public override fun render(scene: DataScene) {
        scene.layers.forEach { renderLayer(it) }
    }

    public override fun addLayer(layer: DataLayer) {
        renderLayer(layer)
    }

    public override fun removeLayer(layer: DataLayer) {
        layer.features.forEach { removeFeature(it) }
    }

    private fun renderLayer(layer: DataLayer) {
        layer.features.forEach { feature ->
            addFeature(feature)
        }
    }

    public override fun addFeature(feature: Feature) {
        removeFeature(feature)
        val mapObjects = mutableListOf<Any>()
        addGeometry(feature.geometry, feature, mapObjects)
        if (mapObjects.isNotEmpty()) {
            renderedFeatures[feature] = mapObjects
        }
    }

    /**
     * Renders a single [geometry] (recursing into [MultiGeometry] members) with [feature]'s style and
     * properties, accumulating every created map object into [mapObjects] so nested geometries stay
     * associated with the original [feature] and can be removed later via [removeFeature].
     */
    private fun addGeometry(geometry: Geometry, feature: Feature, mapObjects: MutableList<Any>) {
        when (geometry) {
            is PointGeometry -> {
                val point = geometry.point
                val style = (feature.style as? PointStyle) ?: (feature.style as? CompositeStyle)?.pointStyle
                if (useAdvancedMarkers) {
                    val markerOptions = createAdvancedMarkerOptions(point, style, feature.properties)
                    val marker = (markerCollection?.addMarker(markerOptions) ?: map.addMarker(markerOptions))!!
                    mapObjects.add(marker)
                    style?.iconUrl?.let { url ->
                        if (localDescriptors.containsKey(url)) return@let
                        val localBitmap = localImages[url]
                        if (localBitmap != null) {
                            marker.setIcon(BitmapDescriptorFactory.fromBitmap(localBitmap))
                        } else {
                            rendererScope.launch {
                                val bitmap = iconProvider.loadIcon(url)
                                if (bitmap != null) {
                                    try {
                                        marker.setIcon(BitmapDescriptorFactory.fromBitmap(bitmap))
                                    } catch (e: Exception) {
                                        // Marker might have been removed or other issue
                                    }
                                }
                            }
                        }
                    }
                } else {
                    val markerOptions = createMarkerOptions(point, style, feature.properties)
                    val marker = (markerCollection?.addMarker(markerOptions) ?: map.addMarker(markerOptions))!!
                    mapObjects.add(marker)
                    style?.iconUrl?.let { url ->
                        if (localDescriptors.containsKey(url)) return@let
                        val localBitmap = localImages[url]
                        if (localBitmap != null) {
                            marker.setIcon(BitmapDescriptorFactory.fromBitmap(localBitmap))
                        } else {
                            rendererScope.launch {
                                val bitmap = iconProvider.loadIcon(url)
                                if (bitmap != null) {
                                    try {
                                        marker.setIcon(BitmapDescriptorFactory.fromBitmap(bitmap))
                                    } catch (e: Exception) {
                                        // Marker might have been removed
                                    }
                                }
                            }
                        }
                    }
                }
            }

            is LineString -> {
                val style = (feature.style as? LineStyle) ?: (feature.style as? CompositeStyle)?.lineStyle
                val polylineOptions = createPolylineOptions(geometry, style)
                val polyline = polylineCollection?.addPolyline(polylineOptions) ?: map.addPolyline(polylineOptions)
                mapObjects.add(polyline)
            }

            is Polygon -> {
                val style = (feature.style as? PolygonStyle) ?: (feature.style as? CompositeStyle)?.polygonStyle
                val polygonOptions = createPolygonOptions(geometry, style)
                val polygon = polygonCollection?.addPolygon(polygonOptions) ?: map.addPolygon(polygonOptions)
                mapObjects.add(polygon)
            }

            is MultiGeometry -> {
                // Recursively render each member into the same list so the rendered objects stay
                // keyed by the original feature rather than by intermediate copies.
                geometry.geometries.forEach { addGeometry(it, feature, mapObjects) }
            }

            is GroundOverlay -> {
                val groundOverlay = geometry
                val style = feature.style as? GroundOverlayStyle
                val options = createGroundOverlayOptions(groundOverlay, style)

                // Maps SDK requires an image on GroundOverlayOptions; skip overlays without an iconUrl.
                style?.iconUrl?.takeIf { it.isNotBlank() }?.let { url ->
                    val localBitmap = localImages[url]
                    if (localBitmap != null) {
                        options.image(BitmapDescriptorFactory.fromBitmap(localBitmap))
                        val mapOverlay =
                            groundOverlayCollection?.addGroundOverlay(options) ?: map.addGroundOverlay(options)
                        if (mapOverlay != null) {
                            mapObjects.add(mapOverlay)
                        }
                    } else {
                        // GroundOverlay requires an image to be set immediately.
                        // Use a transparent placeholder.
                        options.image(BitmapDescriptorFactory.fromBitmap(TRANSPARENT_BITMAP))
                        options.visible(false) // Hide until loaded

                        val mapOverlay =
                            groundOverlayCollection?.addGroundOverlay(options) ?: map.addGroundOverlay(options)
                        if (mapOverlay != null) {
                            mapObjects.add(mapOverlay)
                            rendererScope.launch {
                                val bitmap = iconProvider.loadIcon(url)
                                if (bitmap != null) {
                                    try {
                                        mapOverlay.setImage(BitmapDescriptorFactory.fromBitmap(bitmap))
                                        mapOverlay.isVisible = style.visibility // Restore visibility
                                    } catch (e: Exception) {
                                        // Overlay might be removed
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    public override fun removeFeature(feature: Feature) {
        renderedFeatures[feature]?.forEach { mapObject ->
            removeMapObject(mapObject)
        }
        renderedFeatures.remove(feature)
    }

    /**
     * Finds the model Feature associated with a specific rendered Google Map object.
     */
    public fun getFeatureForMapObject(mapObject: Any): Feature? = renderedFeatures.entries
        .firstOrNull { entry ->
            entry.value.contains(mapObject)
        }?.key

    public override fun clear() {
        rendererScope.cancel()
        renderedFeatures.values.flatten().forEach { mapObject ->
            removeMapObject(mapObject)
        }
        renderedFeatures.clear()
    }

    private fun removeMapObject(mapObject: Any) {
        when (mapObject) {
            is com.google.android.gms.maps.model.Marker -> {
                if (markerCollection == null || !markerCollection.remove(mapObject)) {
                    mapObject.remove()
                }
            }

            is com.google.android.gms.maps.model.Polyline -> {
                if (polylineCollection == null || !polylineCollection.remove(mapObject)) {
                    mapObject.remove()
                }
            }

            is com.google.android.gms.maps.model.Polygon -> {
                if (polygonCollection == null || !polygonCollection.remove(mapObject)) {
                    mapObject.remove()
                }
            }

            is com.google.android.gms.maps.model.GroundOverlay -> {
                if (groundOverlayCollection == null || !groundOverlayCollection.remove(mapObject)) {
                    mapObject.remove()
                }
            }
        }
    }

    /**
     * Creates the [MarkerOptions] for legacy markers.
     *
     * This function extracts standard metadata (e.g. 'title' or 'name' for the marker's title,
     * and 'description' or 'snippet' for its snippet) from the feature's properties. This ensures
     * that the rendered markers are fully interactive and display information on-click.
     */
    private fun createMarkerOptions(point: Point, style: PointStyle?, properties: Map<String, Any>): MarkerOptions {
        val markerOptions = MarkerOptions().position(LatLng(point.lat, point.lng))

        // Sniff out title and description from style or properties to enable click interaction/Info Window
        val title = style?.title ?: (properties["title"] ?: properties["name"])?.toString()
        val snippet = style?.snippet ?: (properties["description"] ?: properties["snippet"])?.toString()
        title?.let { markerOptions.title(it) }
        snippet?.let { markerOptions.snippet(it) }

        style?.let {
            // Use custom icon descriptor if cached under iconUrl, otherwise default marker hue
            val cachedDescriptor = it.iconUrl?.let { url -> localDescriptors[url] }
            markerOptions.icon(cachedDescriptor ?: BitmapDescriptorFactory.defaultMarker(hueFromColor(it.color)))
            it.heading?.let { heading -> markerOptions.rotation(heading) }
            markerOptions.anchor(it.anchorU, it.anchorV)
            markerOptions.infoWindowAnchor(it.infoWindowAnchorU, it.infoWindowAnchorV)
            markerOptions.alpha(android.graphics.Color.alpha(it.color) / 255.0f)
            markerOptions.zIndex(it.zIndex)
            markerOptions.draggable(it.draggable)
            markerOptions.flat(it.flat)
            markerOptions.visible(it.visible)
        }
        return markerOptions
    }

    /**
     * Creates the [AdvancedMarkerOptions] for modern markers.
     *
     * Similarly to legacy markers, we extract the title and snippet from the feature's properties
     * to populate the advanced marker's options so info windows show up when clicked.
     */
    private fun createAdvancedMarkerOptions(
        point: Point,
        style: PointStyle?,
        properties: Map<String, Any>,
    ): AdvancedMarkerOptions {
        val markerOptions = AdvancedMarkerOptions().position(LatLng(point.lat, point.lng))

        // Sniff out title and description from style or properties to enable click interaction/Info Window
        val title = style?.title ?: (properties["title"] ?: properties["name"])?.toString()
        val snippet = style?.snippet ?: (properties["description"] ?: properties["snippet"])?.toString()
        title?.let { markerOptions.title(it) }
        snippet?.let { markerOptions.snippet(it) }

        style?.let {
            // Default pin if not loaded yet
            val pinConfig =
                PinConfig
                    .builder()
                    .setBackgroundColor(it.color)
                    .setBorderColor(android.graphics.Color.WHITE) // Default border
                    .build()
            val cachedDescriptor = it.iconUrl?.let { url -> localDescriptors[url] }
            markerOptions.icon(cachedDescriptor ?: BitmapDescriptorFactory.fromPinConfig(pinConfig))
            markerOptions.zIndex(it.zIndex)
            markerOptions.draggable(it.draggable)
            markerOptions.flat(it.flat)
            markerOptions.visible(it.visible)
            markerOptions.infoWindowAnchor(it.infoWindowAnchorU, it.infoWindowAnchorV)

            // AdvancedMarkerOptions does not support rotation directly in the same way as MarkerOptions for flat icons,
            // but it supports collision behavior etc.
            // Rotation is not directly exposed on AdvancedMarkerOptions builder in the same way, or requires View.
            // For now, we skip rotation for Advanced Markers in this basic implementation.

            // Alpha is also not directly on AdvancedMarkerOptions builder, it's on the Marker object.
            // We can't set it here easily without creating the marker first.
        }
        return markerOptions
    }

    /**
     * Creates the [PolylineOptions] for rendering a [LineString].
     *
     * Applies styling properties from [LineStyle], including color, stroke width,
     * geodesic curvature, and [LineStyle.zIndex] (which determines its draw order
     * relative to other map features).
     */
    private fun createPolylineOptions(lineString: LineString, style: LineStyle?): PolylineOptions {
        val polylineOptions = PolylineOptions()
        lineString.points.map { LatLng(it.lat, it.lng) }.forEach { polylineOptions.add(it) }
        polylineOptions.clickable(style?.clickable ?: true)
        style?.let {
            polylineOptions.color(it.color)
            polylineOptions.width(it.width * strokeWidthScale)
            polylineOptions.geodesic(it.geodesic)
            polylineOptions.zIndex(it.zIndex)
            polylineOptions.visible(it.visible)
        }
        return polylineOptions
    }

    /**
     * Creates the [PolygonOptions] for rendering a [Polygon].
     *
     * Applies styling properties from [PolygonStyle], including fill color, stroke color,
     * stroke width, geodesic curvature, and [PolygonStyle.zIndex] (which determines its draw order
     * relative to other map features).
     */
    private fun createPolygonOptions(polygon: Polygon, style: PolygonStyle?): PolygonOptions {
        val polygonOptions = PolygonOptions()

        polygon.outerBoundary.map { LatLng(it.lat, it.lng) }.forEach { polygonOptions.add(it) }
        polygon.innerBoundaries.forEach { innerBoundary ->
            polygonOptions.addHole(innerBoundary.map { LatLng(it.lat, it.lng) })
        }
        polygonOptions.clickable(style?.clickable ?: true)
        style?.let {
            polygonOptions.fillColor(it.fillColor)
            polygonOptions.strokeColor(it.strokeColor)
            polygonOptions.strokeWidth(it.strokeWidth * strokeWidthScale)
            polygonOptions.geodesic(it.geodesic)
            polygonOptions.zIndex(it.zIndex)
            polygonOptions.visible(it.visible)
        }
        return polygonOptions
    }

    private fun createGroundOverlayOptions(
        groundOverlay: GroundOverlay,
        style: GroundOverlayStyle?,
    ): GroundOverlayOptions {
        val options = GroundOverlayOptions()
        options.positionFromBounds(groundOverlay.latLngBounds)
        options.bearing(groundOverlay.rotation)
        style?.let {
            options.zIndex(it.zIndex)
            options.transparency(it.transparency)
            options.visible(it.visibility)
        }
        return options
    }

    private fun hueFromColor(color: Int): Float {
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(color, hsv)
        return hsv[0]
    }

    public companion object {
        private val TRANSPARENT_BITMAP by lazy {
            android.graphics.Bitmap.createBitmap(1, 1, android.graphics.Bitmap.Config.ARGB_8888)
        }
    }
}
