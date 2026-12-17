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
package com.google.maps.android.data.renderer

import com.google.android.gms.maps.GoogleMap
import com.google.android.gms.maps.model.AdvancedMarkerOptions
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.GroundOverlayOptions
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.Marker
import com.google.android.gms.maps.model.MarkerOptions
import com.google.android.gms.maps.model.PolygonOptions
import com.google.android.gms.maps.model.Polyline
import com.google.android.gms.maps.model.PolylineOptions
import com.google.maps.android.data.parser.kml.KmlParser
import com.google.maps.android.data.renderer.mapper.KmlMapper
import com.google.maps.android.data.renderer.mapview.MapViewRenderer
import com.google.maps.android.data.renderer.model.Feature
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
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.slot
import io.mockk.unmockkStatic
import io.mockk.verify
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import com.google.android.gms.maps.model.Polygon as MapPolygon

/**
 * Unit tests for [MapViewRenderer] verifying correct translation of platform-agnostic
 * feature models to Google Maps SDK marker options.
 */
class MapViewRendererTest {
    @Before
    fun setUp() {
        mockkStatic(BitmapDescriptorFactory::class)
        every { BitmapDescriptorFactory.defaultMarker(any()) } returns mockk()
        every { BitmapDescriptorFactory.fromPinConfig(any()) } returns mockk()
    }

    @After
    fun tearDown() {
        unmockkStatic(BitmapDescriptorFactory::class)
    }

    @Test
    fun testAddFeaturePoint_setsTitleAndSnippetFromProperties() {
        // Given
        val mockMap = mockk<GoogleMap>(relaxed = true)
        val mockMarker = mockk<Marker>(relaxed = true)
        val mockIconProvider = mockk<IconProvider>(relaxed = true)

        val optionsSlot = slot<MarkerOptions>()
        every { mockMap.addMarker(capture(optionsSlot)) } returns mockMarker

        val renderer = MapViewRenderer(mockMap, mockIconProvider)
        renderer.useAdvancedMarkers = false

        val properties =
            mapOf(
                "title" to "Critical Right Turn",
                "description" to "Be careful here!",
            )
        val feature =
            Feature(
                geometry = PointGeometry(Point(41.942, -111.620)),
                properties = properties,
            )

        // When
        renderer.addFeature(feature)

        // Then
        verify(exactly = 1) { mockMap.addMarker(any<MarkerOptions>()) }

        val capturedOptions = optionsSlot.captured
        assertEquals(LatLng(41.942, -111.620), capturedOptions.position)
        assertEquals("Critical Right Turn", capturedOptions.title)
        assertEquals("Be careful here!", capturedOptions.snippet)
    }

    @Test
    fun testAddFeaturePoint_setsTitleAndSnippetFromAlternativeProperties() {
        // Given
        val mockMap = mockk<GoogleMap>(relaxed = true)
        val mockMarker = mockk<Marker>(relaxed = true)
        val mockIconProvider = mockk<IconProvider>(relaxed = true)

        val optionsSlot = slot<MarkerOptions>()
        every { mockMap.addMarker(capture(optionsSlot)) } returns mockMarker

        val renderer = MapViewRenderer(mockMap, mockIconProvider)
        renderer.useAdvancedMarkers = false

        val properties =
            mapOf(
                "name" to "Water Source",
                "snippet" to "Spring water available.",
            )
        val feature =
            Feature(
                geometry = PointGeometry(Point(41.798, -111.560)),
                properties = properties,
            )

        // When
        renderer.addFeature(feature)

        // Then
        verify(exactly = 1) { mockMap.addMarker(any<MarkerOptions>()) }

        val capturedOptions = optionsSlot.captured
        assertEquals(LatLng(41.798, -111.560), capturedOptions.position)
        assertEquals("Water Source", capturedOptions.title)
        assertEquals("Spring water available.", capturedOptions.snippet)
    }

    @Test
    fun testAddFeaturePoint_advancedMarkers_setsTitleAndSnippetFromProperties() {
        // Given
        val mockMap = mockk<GoogleMap>(relaxed = true)
        val mockMarker = mockk<Marker>(relaxed = true)
        val mockIconProvider = mockk<IconProvider>(relaxed = true)

        val optionsSlot = slot<AdvancedMarkerOptions>()
        every { mockMap.addMarker(capture(optionsSlot)) } returns mockMarker

        val renderer = MapViewRenderer(mockMap, mockIconProvider)
        renderer.useAdvancedMarkers = true

        val properties =
            mapOf(
                "title" to "Critical Right Turn",
                "description" to "Be careful here!",
            )
        val feature =
            Feature(
                geometry = PointGeometry(Point(41.942, -111.620)),
                properties = properties,
            )

        // When
        renderer.addFeature(feature)

        // Then
        verify(exactly = 1) { mockMap.addMarker(any<AdvancedMarkerOptions>()) }

        val capturedOptions = optionsSlot.captured
        assertEquals(LatLng(41.942, -111.620), capturedOptions.position)
        assertEquals("Critical Right Turn", capturedOptions.title)
        assertEquals("Be careful here!", capturedOptions.snippet)
    }

    @Test
    fun testRemoveFeature_multiGeometry_removesAllRenderedObjects() {
        // Given
        val mockMap = mockk<GoogleMap>(relaxed = true)
        val mockIconProvider = mockk<IconProvider>(relaxed = true)

        val addedPolygons = mutableListOf<com.google.android.gms.maps.model.Polygon>()
        every { mockMap.addPolygon(any()) } answers {
            mockk<com.google.android.gms.maps.model.Polygon>(relaxed = true).also { addedPolygons.add(it) }
        }

        val renderer = MapViewRenderer(mockMap, mockIconProvider)
        val feature =
            Feature(
                geometry =
                MultiGeometry(
                    listOf(
                        Polygon(listOf(Point(0.0, 0.0), Point(0.0, 1.0), Point(1.0, 1.0))),
                        Polygon(listOf(Point(2.0, 2.0), Point(2.0, 3.0), Point(3.0, 3.0))),
                    ),
                ),
            )

        // When
        renderer.addFeature(feature)
        renderer.removeFeature(feature)

        // Then: both rendered polygons are removed via the original feature reference.
        assertEquals(2, addedPolygons.size)
        addedPolygons.forEach { polygon -> verify(exactly = 1) { polygon.remove() } }
    }

    @Test
    fun testAddFeature_multiGeometry_addedTwice_doesNotLeakOnRemove() {
        // Given
        val mockMap = mockk<GoogleMap>(relaxed = true)
        val mockIconProvider = mockk<IconProvider>(relaxed = true)

        val addedPolylines = mutableListOf<com.google.android.gms.maps.model.Polyline>()
        every { mockMap.addPolyline(any()) } answers {
            mockk<com.google.android.gms.maps.model.Polyline>(relaxed = true).also { addedPolylines.add(it) }
        }

        val renderer = MapViewRenderer(mockMap, mockIconProvider)
        val feature =
            Feature(
                geometry =
                MultiGeometry(
                    listOf(
                        LineString(listOf(Point(0.0, 0.0), Point(1.0, 1.0))),
                    ),
                ),
            )

        // When: a hide/show cycle (remove + re-add) followed by a final remove.
        renderer.addFeature(feature)
        renderer.removeFeature(feature)
        renderer.addFeature(feature)
        renderer.removeFeature(feature)

        // Then: every polyline ever added has been removed — nothing is left on the map.
        assertEquals(2, addedPolylines.size)
        addedPolylines.forEach { polyline -> verify(exactly = 1) { polyline.remove() } }
    }

    @Test
    fun testAddFeatureMultiPolygon_appliesPolygonStyleToChildPolygons() {
        // Given
        val mockMap = mockk<GoogleMap>(relaxed = true)
        val mockPolygon = mockk<com.google.android.gms.maps.model.Polygon>(relaxed = true)
        val mockIconProvider = mockk<IconProvider>(relaxed = true)

        val optionsSlot = slot<PolygonOptions>()
        every { mockMap.addPolygon(capture(optionsSlot)) } returns mockPolygon

        val renderer = MapViewRenderer(mockMap, mockIconProvider)

        val childPolygon = Polygon(
            outerBoundary = listOf(Point(0.0, 0.0), Point(1.0, 0.0), Point(1.0, 1.0), Point(0.0, 0.0)),
            innerBoundaries = emptyList(),
        )
        val multiGeometry = MultiGeometry(geometries = listOf(childPolygon))
        val style = PolygonStyle(
            fillColor = 0x3F00FF00,
            strokeColor = 0xFFFF0000.toInt(),
            strokeWidth = 2.0f,
            zIndex = 7.5f,
        )
        val feature = Feature(geometry = multiGeometry, style = style)

        // When
        renderer.addFeature(feature)

        // Then
        verify(exactly = 1) { mockMap.addPolygon(any()) }
        val capturedOptions = optionsSlot.captured
        assertEquals(0x3F00FF00, capturedOptions.fillColor)
        assertEquals(0xFFFF0000.toInt(), capturedOptions.strokeColor)
        assertEquals(2.0f, capturedOptions.strokeWidth, 0.001f)
        assertEquals(7.5f, capturedOptions.zIndex, 0.001f)
    }

    @Test
    fun testAddFeatureMultiLineString_appliesLineStyleToChildLines() {
        // Given
        val mockMap = mockk<GoogleMap>(relaxed = true)
        val mockPolyline = mockk<Polyline>(relaxed = true)
        val mockIconProvider = mockk<IconProvider>(relaxed = true)

        val optionsSlot = slot<PolylineOptions>()
        every { mockMap.addPolyline(capture(optionsSlot)) } returns mockPolyline

        val renderer = MapViewRenderer(mockMap, mockIconProvider)

        val childLine = LineString(points = listOf(Point(0.0, 0.0), Point(1.0, 1.0)))
        val multiGeometry = MultiGeometry(geometries = listOf(childLine))
        val style = LineStyle(color = 0xFF0000FF.toInt(), width = 3.0f, zIndex = 4.2f)
        val feature = Feature(geometry = multiGeometry, style = style)

        // When
        renderer.addFeature(feature)

        // Then
        verify(exactly = 1) { mockMap.addPolyline(any()) }
        val capturedOptions = optionsSlot.captured
        assertEquals(0xFF0000FF.toInt(), capturedOptions.color)
        assertEquals(3.0f, capturedOptions.width, 0.001f)
        assertEquals(4.2f, capturedOptions.zIndex, 0.001f)
    }

    @Test
    fun testAddFeaturePoint_legacyMarker_appliesPointStyleZIndex() {
        // Given
        val mockMap = mockk<GoogleMap>(relaxed = true)
        val mockMarker = mockk<Marker>(relaxed = true)
        val mockIconProvider = mockk<IconProvider>(relaxed = true)

        val optionsSlot = slot<MarkerOptions>()
        every { mockMap.addMarker(capture(optionsSlot)) } returns mockMarker

        val renderer = MapViewRenderer(mockMap, mockIconProvider)
        renderer.useAdvancedMarkers = false

        val feature =
            Feature(
                geometry = PointGeometry(Point(41.942, -111.620)),
                style = PointStyle(zIndex = 3.5f),
            )

        // When
        renderer.addFeature(feature)

        // Then
        verify(exactly = 1) { mockMap.addMarker(any<MarkerOptions>()) }
        val capturedOptions = optionsSlot.captured
        assertEquals(3.5f, capturedOptions.zIndex, 0.001f)
    }

    @Test
    fun testAddFeaturePoint_advancedMarker_appliesPointStyleZIndex() {
        // Given
        val mockMap = mockk<GoogleMap>(relaxed = true)
        val mockMarker = mockk<Marker>(relaxed = true)
        val mockIconProvider = mockk<IconProvider>(relaxed = true)

        val optionsSlot = slot<AdvancedMarkerOptions>()
        every { mockMap.addMarker(capture(optionsSlot)) } returns mockMarker

        val renderer = MapViewRenderer(mockMap, mockIconProvider)
        renderer.useAdvancedMarkers = true

        val feature =
            Feature(
                geometry = PointGeometry(Point(41.942, -111.620)),
                style = PointStyle(zIndex = 6.0f),
            )

        // When
        renderer.addFeature(feature)

        // Then
        verify(exactly = 1) { mockMap.addMarker(any<AdvancedMarkerOptions>()) }
        val capturedOptions = optionsSlot.captured
        assertEquals(6.0f, capturedOptions.zIndex, 0.001f)
    }

    @Test
    fun testRemoveFeature_removesRenderedObjects() {
        // Given
        val mockMap = mockk<GoogleMap>(relaxed = true)
        val mockPolygon = mockk<com.google.android.gms.maps.model.Polygon>(relaxed = true)
        val mockIconProvider = mockk<IconProvider>(relaxed = true)

        every { mockMap.addPolygon(any()) } returns mockPolygon

        val renderer = MapViewRenderer(mockMap, mockIconProvider)

        val childPolygon = Polygon(
            outerBoundary = listOf(Point(0.0, 0.0), Point(1.0, 0.0), Point(1.0, 1.0), Point(0.0, 0.0)),
            innerBoundaries = emptyList(),
        )
        val multiGeometry = MultiGeometry(geometries = listOf(childPolygon))
        val feature = Feature(geometry = multiGeometry, style = PolygonStyle(fillColor = 0xFF00FF00.toInt()))

        renderer.addFeature(feature)

        // When
        renderer.removeFeature(feature)

        // Then
        verify(exactly = 1) { mockPolygon.remove() }
    }

    @Test
    fun nestedMultiGeometry_childrenBelongToParentFeature() {
        val map = mockk<GoogleMap>(relaxed = true)
        val firstPolygon = mockk<MapPolygon>(relaxed = true)
        val secondPolygon = mockk<MapPolygon>(relaxed = true)
        every { map.addPolygon(any<PolygonOptions>()) } returnsMany listOf(firstPolygon, secondPolygon)
        val renderer = MapViewRenderer(map, mockk(relaxed = true))
        val polygon =
            Polygon(
                listOf(
                    Point(0.0, 0.0),
                    Point(0.0, 1.0),
                    Point(1.0, 1.0),
                    Point(0.0, 0.0),
                ),
            )
        val feature =
            Feature(
                MultiGeometry(
                    listOf(
                        polygon,
                        MultiGeometry(listOf(polygon.copy())),
                    ),
                ),
            )

        renderer.addFeature(feature)

        assertSame(feature, renderer.getFeatureForMapObject(firstPolygon))
        assertSame(feature, renderer.getFeatureForMapObject(secondPolygon))

        renderer.removeFeature(feature)

        verify(exactly = 1) { firstPolygon.remove() }
        verify(exactly = 1) { secondPolygon.remove() }
    }

    @Test
    fun testAddFeatureGroundOverlay_withoutIconUrl_isSkipped() {
        val mockMap = mockk<GoogleMap>(relaxed = true)
        val mockIconProvider = mockk<IconProvider>(relaxed = true)
        val renderer = MapViewRenderer(mockMap, mockIconProvider)

        val overlay = GroundOverlay(north = 37.425, south = 37.420, east = -122.080, west = -122.088)
        renderer.addFeature(Feature(geometry = overlay, style = GroundOverlayStyle(iconUrl = null)))
        renderer.addFeature(Feature(geometry = overlay, style = null))

        verify(exactly = 0) { mockMap.addGroundOverlay(any()) }
    }

    @Test
    fun testAddFeatureGroundOverlay_withBlankIconUrl_isSkipped() {
        val mockMap = mockk<GoogleMap>(relaxed = true)
        val mockIconProvider = mockk<IconProvider>(relaxed = true)
        val renderer = MapViewRenderer(mockMap, mockIconProvider)

        val overlay = GroundOverlay(north = 37.425, south = 37.420, east = -122.080, west = -122.088)
        renderer.addFeature(Feature(geometry = overlay, style = GroundOverlayStyle(iconUrl = "")))
        renderer.addFeature(Feature(geometry = overlay, style = GroundOverlayStyle(iconUrl = "   ")))

        verify(exactly = 0) { mockMap.addGroundOverlay(any()) }
    }

    @Test
    fun testAddLayer_kmlGroundOverlayWithoutIcon_skipsOverlayAndRendersOtherFeatures() {
        val mockMap = mockk<GoogleMap>(relaxed = true)
        val mockMarker = mockk<Marker>(relaxed = true)
        val mockIconProvider = mockk<IconProvider>(relaxed = true)
        every { mockMap.addMarker(any<MarkerOptions>()) } returns mockMarker
        every { mockMap.addGroundOverlay(any()) } answers {
            val options = firstArg<GroundOverlayOptions>()
            if ((options.image as Any?) == null) {
                throw NullPointerException("BitmapDescriptor must not be null")
            }
            mockk(relaxed = true)
        }

        val kml =
            """
            <kml xmlns="http://www.opengis.net/kml/2.2">
              <Document>
                <GroundOverlay>
                  <name>Campus Overlay</name>
                  <LatLonBox>
                    <north>37.425</north>
                    <south>37.420</south>
                    <east>-122.080</east>
                    <west>-122.088</west>
                  </LatLonBox>
                </GroundOverlay>
                <Placemark>
                  <name>Campus Pin</name>
                  <Point>
                    <coordinates>-122.084,37.422,0</coordinates>
                  </Point>
                </Placemark>
              </Document>
            </kml>
            """.trimIndent()

        val layer = KmlMapper.toLayer(KmlParser().parse(kml.byteInputStream()))
        val renderer = MapViewRenderer(mockMap, mockIconProvider)
        renderer.addLayer(layer)

        verify(exactly = 0) { mockMap.addGroundOverlay(any()) }
        verify(exactly = 1) { mockMap.addMarker(any<MarkerOptions>()) }
    }

    @Test
    fun testStrokeWidthScale_defaultsToRawPixelWidths() {
        val mockMap = mockk<GoogleMap>(relaxed = true)
        val mockIconProvider = mockk<IconProvider>(relaxed = true)
        val polylineSlot = slot<PolylineOptions>()
        val polygonSlot = slot<PolygonOptions>()
        every { mockMap.addPolyline(capture(polylineSlot)) } returns mockk<Polyline>(relaxed = true)
        every { mockMap.addPolygon(capture(polygonSlot)) } returns mockk<MapPolygon>(relaxed = true)

        val renderer = MapViewRenderer(mockMap, mockIconProvider)
        assertEquals(1f, renderer.strokeWidthScale, 0.001f)

        val line = LineString(listOf(Point(0.0, 0.0), Point(1.0, 1.0)))
        val polygon = Polygon(
            outerBoundary = listOf(Point(0.0, 0.0), Point(1.0, 0.0), Point(1.0, 1.0), Point(0.0, 0.0)),
            innerBoundaries = emptyList(),
        )
        renderer.addFeature(Feature(geometry = line, style = LineStyle(width = 2.5f)))
        renderer.addFeature(Feature(geometry = polygon, style = PolygonStyle(strokeWidth = 3.0f)))

        assertEquals(2.5f, polylineSlot.captured.width, 0.001f)
        assertEquals(3.0f, polygonSlot.captured.strokeWidth, 0.001f)
    }

    @Test
    fun testStrokeWidthScale_scalesPolylineAndPolygonStrokeWidthsByDensity() {
        val mockMap = mockk<GoogleMap>(relaxed = true)
        val mockIconProvider = mockk<IconProvider>(relaxed = true)
        val polylineSlot = slot<PolylineOptions>()
        val polygonSlot = slot<PolygonOptions>()
        every { mockMap.addPolyline(capture(polylineSlot)) } returns mockk<Polyline>(relaxed = true)
        every { mockMap.addPolygon(capture(polygonSlot)) } returns mockk<MapPolygon>(relaxed = true)

        val renderer = MapViewRenderer(mockMap, mockIconProvider)
        renderer.strokeWidthScale = 3.0f

        val line = LineString(listOf(Point(0.0, 0.0), Point(1.0, 1.0)))
        val polygon = Polygon(
            outerBoundary = listOf(Point(0.0, 0.0), Point(1.0, 0.0), Point(1.0, 1.0), Point(0.0, 0.0)),
            innerBoundaries = emptyList(),
        )
        renderer.addFeature(Feature(geometry = line, style = LineStyle(width = 2.0f)))
        renderer.addFeature(Feature(geometry = polygon, style = PolygonStyle(strokeWidth = 1.5f)))

        assertEquals(6.0f, polylineSlot.captured.width, 0.001f)
        assertEquals(4.5f, polygonSlot.captured.strokeWidth, 0.001f)
    }

    @Test
    fun testStrokeWidthScale_preservesZeroStrokeWidth() {
        val mockMap = mockk<GoogleMap>(relaxed = true)
        val mockIconProvider = mockk<IconProvider>(relaxed = true)
        val polygonSlot = slot<PolygonOptions>()
        every { mockMap.addPolygon(capture(polygonSlot)) } returns mockk<MapPolygon>(relaxed = true)

        val renderer = MapViewRenderer(mockMap, mockIconProvider)
        renderer.strokeWidthScale = 3.5f

        val polygon = Polygon(
            outerBoundary = listOf(Point(0.0, 0.0), Point(1.0, 0.0), Point(1.0, 1.0), Point(0.0, 0.0)),
            innerBoundaries = emptyList(),
        )
        renderer.addFeature(Feature(geometry = polygon, style = PolygonStyle(strokeWidth = 0f)))

        assertEquals(0f, polygonSlot.captured.strokeWidth, 0.001f)
    }

    @Test
    fun testStrokeWidthScale_scalesKmlLineStringWidthEndToEnd() {
        val mockMap = mockk<GoogleMap>(relaxed = true)
        val mockIconProvider = mockk<IconProvider>(relaxed = true)
        val polylineSlot = slot<PolylineOptions>()
        every { mockMap.addPolyline(capture(polylineSlot)) } returns mockk<Polyline>(relaxed = true)

        val kml =
            """
            <kml xmlns="http://www.opengis.net/kml/2.2">
              <Document>
                <Placemark>
                  <name>Trail</name>
                  <Style>
                    <LineStyle>
                      <width>2.0</width>
                    </LineStyle>
                  </Style>
                  <LineString>
                    <coordinates>-122.084,37.422,0 -122.080,37.425,0</coordinates>
                  </LineString>
                </Placemark>
              </Document>
            </kml>
            """.trimIndent()

        val layer = KmlMapper.toLayer(KmlParser().parse(kml.byteInputStream()))
        val renderer = MapViewRenderer(mockMap, mockIconProvider)
        renderer.strokeWidthScale = 3.0f
        renderer.addLayer(layer)

        assertEquals(6.0f, polylineSlot.captured.width, 0.001f)
    }

    @Test
    fun testStrokeWidthScale_rejectsNonPositiveOrNonFiniteValues() {
        val renderer = MapViewRenderer(mockk<GoogleMap>(relaxed = true), mockk<IconProvider>(relaxed = true))
        renderer.strokeWidthScale = 2.0f

        val invalidValues = listOf(0f, -1f, Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY)
        for (invalid in invalidValues) {
            assertThrows(IllegalArgumentException::class.java) {
                renderer.strokeWidthScale = invalid
            }
        }
        assertEquals(2.0f, renderer.strokeWidthScale, 0.001f)
    }
}
