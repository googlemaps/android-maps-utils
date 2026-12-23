# Migration Guide: Upgrading from v4.x to v5.x (Modular Kotlin Rewrite)

This guide outlines the major architectural changes, breaking changes, and source migrations required when upgrading the **Google Maps Android Utility Library** from `v4.x` to the new Kotlin-rewritten `v5.x` release.

---

## 1. Multi-Module Architecture

To improve build times and allow modern modular applications to import only what they need, the library has been split from a monolithic structure into several submodules:

* **`android-maps-utils-core` (`:library`)**: The base utility code, including `PolyUtil`, `SphericalUtil`, `MathUtil`, and base collection managers (`MarkerManager`, `PolygonManager`, `PolylineManager`, etc.).
* **`android-maps-utils-data` (`:data`)**: KML and GeoJSON parsing and rendering.
* **`android-maps-utils-clustering` (`:clustering`)**: High-performance marker clustering and algorithm utilities.
* **`android-maps-utils-heatmaps` (`:heatmaps`)**: Heatmap overlay tile providers.
* **`android-maps-utils-ui` (`:ui`)**: Custom markers, bubble drawables, and rotation layouts.

### How to Import:
If your project uses all utilities, you can import the aggregator artifact directly:
```toml
# gradle/libs.versions.toml
[versions]
androidMapsUtils = "8.1.0" # x-release-please-version

[libraries]
android-maps-utils = { group = "com.google.maps.android", name = "android-maps-utils", version.ref = "androidMapsUtils" }
```
This aggregator dynamically and transitively pulls all individual submodules. Alternatively, you can choose to import only the specific submodules your app requires (e.g., `android-maps-utils-core` and `android-maps-utils-clustering`).

> [!IMPORTANT]
> **Google Navigation SDK Compatibility**: If your project integrates the Google Navigation SDK for Android, add an exclusion for `play-services-maps` to prevent duplicate class conflicts:
> ```kotlin
> configurations.configureEach {
>     exclude(group = "com.google.android.gms", module = "play-services-maps")
> }
> ```
> If your app uses separate product flavors for Maps vs. Navigation, scope the `exclude(...)` check to the Navigation flavor configurations (for example, `if (name.contains("navigation", ignoreCase = true))` as in `demo/build.gradle.kts`).

---

## 2. Kotlin Property Syntax Overrides (Breaking Changes for Kotlin Callers)

Many core classes have been rewritten in **idiomatic Kotlin**. Because Kotlin does not synthesize property getter/setter methods for Kotlin-defined functions, **Kotlin callers** must migrate from calling traditional Java-style getter/setter methods to accessing **properties** directly.

### A. `ClusterItem` Property Overrides
The `ClusterItem` interface is now written in Kotlin. Custom cluster item classes (such as data classes) can now directly override the properties in the constructor, eliminating verbose method overrides.

#### **Before (v4.x Workaround):**
```kotlin
data class MyItem(
    val latLng: LatLng, 
    val myTitle: String?, 
    val mySnippet: String?, 
    val myZIndex: Float?
) : ClusterItem {
    override fun getPosition() = latLng
    override fun getTitle() = myTitle
    override fun getSnippet() = mySnippet
    override fun getZIndex() = myZIndex
}
```

#### **After (v5.x Idiomatic Kotlin):**
```kotlin
data class MyItem(
    override val position: LatLng,
    override val title: String?,
    override val snippet: String?,
    override val zIndex: Float?
) : ClusterItem
```

### B. `Layer.features`
The abstract method `getFeatures()` in `Layer` has been migrated to a read-only property `features`.
- **Kotlin callers**: Access `layer.features` instead of `layer.getFeatures()`.
- **Java callers**: Seamlessly continue calling `layer.getFeatures()` (supported via Kotlin JVM bytecode generation).

### C. `GeoJsonFeature` Style Properties
Styles on `GeoJsonFeature` have been converted to first-class properties:
- **Kotlin callers**: Use `.pointStyle`, `.lineStringStyle`, and `.polygonStyle` directly instead of calling `.getPointStyle()` / `.setPointStyle(...)`.

#### **Example:**
```kotlin
// Before
feature.setLineStringStyle(GeoJsonLineStringStyle().apply {
    setColor(Color.RED)
})

// After
feature.lineStringStyle = GeoJsonLineStringStyle().apply {
    color = Color.RED
}
```

---

## 3. Lambda and SAM Conversions for Feature Clicks

The `Layer.OnFeatureClickListener` interface has been converted to a Kotlin **`fun interface`** (functional interface):
```kotlin
public fun interface OnFeatureClickListener {
    public fun onFeatureClick(feature: Feature)
}
```
This enables Kotlin developers to seamlessly pass clean click lambdas using standard SAM conversion:
```kotlin
geoJsonLayer.setOnFeatureClickListener { feature ->
    Toast.makeText(context, "Clicked feature: ${feature.id}", Toast.LENGTH_SHORT).show()
}
```
Unlike the previous version, this SAM conversion is fully supported for native Kotlin callers without requiring anonymous object syntax (`object : Layer.OnFeatureClickListener { ... }`).

---

## 4. Data Renderer Model Style Updates (v6.0.0)

In `v6.0.0`, the `com.google.maps.android.data.renderer.model.Style` hierarchy was expanded to support complete feature styling and heterogeneous multi-geometries:

- **`PointStyle`**, **`LineStyle`**, and **`PolygonStyle`**: Added default-valued constructor properties (`title`, `snippet`, `draggable`, `flat`, `visible`, `infoWindowAnchorU`, and `infoWindowAnchorV` on `PointStyle`; `clickable` and `visible` on `LineStyle` and `PolygonStyle`). Source calls with named or positional arguments continue to compile unchanged, though recompilation is required against the updated data class `copy()` and constructor signatures.
- **`CompositeStyle`**: Added `CompositeStyle(pointStyle, lineStyle, polygonStyle)` as a new subtype of the `sealed interface Style` to support heterogeneous `MultiGeometry` features. Exhaustive `when (style)` expressions over `Style` in consumer code should add a `is CompositeStyle ->` branch (or an `else ->` branch).


---

## 5. Minimum SDK Raised to API 24

Starting with `v7.0.0`, every module requires **Android API level 24** (Android 7.0) or higher. Maps SDK for Android `20.1.0`, which the library exposes as an `api` dependency, declares `minSdk 24`, so apps can no longer target API 23 while depending on this library.

If your app still declares `minSdk = 23`, the manifest merger fails with:

```
uses-sdk:minSdkVersion 23 cannot be smaller than version 24 declared in library [com.google.android.gms:play-services-maps:20.1.0]
```

Raise your app's `minSdk` to `24`. Overriding the check with `tools:overrideLibrary` is not supported and may crash on API 23 devices.

---

## 6. Data Parsers Declare `IOException` for Java Callers

Starting with `v8.0.0`, `KmzParser.parse`, `KmlParser.parse`, `KmlParser.parseAsKml`, `GpxParser.parse` and `GeoJsonParser.parse` are annotated with `@Throws(IOException::class)`. These methods always propagated `IOException` at runtime (stream failures and the KMZ entry count and size limits), but the Java signatures did not declare it, so Java callers could not write `catch (IOException e)`.

Kotlin callers are unaffected, and so is binary compatibility. Java callers that recompile must now catch or declare `IOException`:

```java
try {
    Kml kml = new KmzParser().parse(inputStream);
} catch (IOException e) {
    // Handle the read failure or rejected KMZ
}
```

---

## 7. Migrating from `android-maps-utils-visual-testing` to `maps-testing-visual`

`com.google.maps.android:android-maps-utils-visual-testing` is **deprecated** and will be removed in a future major release. The visual testing library has graduated to its own dedicated repository, [android-maps-testing](https://github.com/googlemaps/android-maps-testing), and is published on Maven Central as [`com.google.maps.android:maps-testing-visual`](https://central.sonatype.com/artifact/com.google.maps.android/maps-testing-visual).

### 1. Update Your Gradle Dependency

Replace `android-maps-utils-visual-testing` with `maps-testing-visual` in your `androidTestImplementation` configuration:

```kotlin
dependencies {
    // Remove:
    // androidTestImplementation("com.google.maps.android:android-maps-utils-visual-testing:<version>")

    // Add:
    androidTestImplementation("com.google.maps.android:maps-testing-visual:1.0.0")
}
```

Or with a Gradle version catalog (`gradle/libs.versions.toml`):

```toml
[versions]
mapsTesting = "1.0.0"

[libraries]
maps-testing-visual = { module = "com.google.maps.android:maps-testing-visual", version.ref = "mapsTesting" }
```

### 2. Update Package Imports

Rename imports from `com.google.maps.android.visualtesting` to `com.google.maps.android.testing.visual`:

```kotlin
// Before
import com.google.maps.android.visualtesting.GeminiVisualTestHelper

// After
import com.google.maps.android.testing.visual.BaseVisualTest
import com.google.maps.android.testing.visual.GeminiVisualTestHelper
```

### 3. Use the Built-in `BaseVisualTest` and Updated APIs

`maps-testing-visual` includes a ready-to-use `BaseVisualTest` base class and several improvements over the deprecated module:

| Deprecated (`android-maps-utils-visual-testing`) | Replacement (`maps-testing-visual`) |
| :--- | :--- |
| Custom copy of `BaseVisualTest` in each project | Built-in `com.google.maps.android.testing.visual.BaseVisualTest` with `captureScreenshot`, frame-stability `waitForMapRendering`, and hybrid golden fallback (`verifyScreenshotWithGoldenFallback`) |
| `geminiApiKey: String` (BuildConfig only) | `geminiApiKey: String?` (resolves instrumentation args -> system property -> environment variable -> `BuildConfig.GEMINI_API_KEY`) |
| `GeminiVisualTestHelper.listAvailableModels(apiKey)` | `GeminiVisualTestHelper.queryLatestStableFlashModel(apiKey)` / `getOrResolveModel(apiKey)` (uses a pinned default model unless `LATEST_MODEL` is requested) |
| `ModelsListResponse` | `ModelListResponse` |
| Suspend-only helpers | Also provides Java-friendly `analyzeImageBlocking`, `performActionFromPromptBlocking`, and `verifyScreenshotWithGoldenFallbackBlocking` |

For full documentation, hybrid golden baseline setup, and CI emulator tips, see the [`maps-testing-visual` README](https://github.com/googlemaps/android-maps-testing/blob/main/visual-testing/README.md).
