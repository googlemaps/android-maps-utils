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
package com.google.maps.android.projection

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import com.google.maps.android.geometry.Point as GeometryPoint

class PointTest {
    @Test
    fun testPointConstruction() {
        val point = Point(1.0, 2.0)
        assertNotNull(point)
        assertEquals(1.0, point.x)
        assertEquals(2.0, point.y)
    }

    @Test
    fun testPointIsInstanceOfGeometryPoint() {
        val point: Any = Point(1.0, 2.0)
        assertIs<GeometryPoint>(point)
    }
}
