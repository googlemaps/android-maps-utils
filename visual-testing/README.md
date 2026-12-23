# Visual Testing (Deprecated)

> [!WARNING]
> **`com.google.maps.android:android-maps-utils-visual-testing` is deprecated** and will be removed in a future major release.

This module has been superseded by [`com.google.maps.android:maps-testing-visual`](https://central.sonatype.com/artifact/com.google.maps.android/maps-testing-visual) in the dedicated [android-maps-testing](https://github.com/googlemaps/android-maps-testing) repository.

## Quick Migration

1. Replace the dependency:
   ```kotlin
   dependencies {
       androidTestImplementation("com.google.maps.android:maps-testing-visual:1.0.0")
   }
   ```
2. Update imports from `com.google.maps.android.visualtesting.*` to `com.google.maps.android.testing.visual.*`.
3. Extend `com.google.maps.android.testing.visual.BaseVisualTest` instead of maintaining a custom base class.

See the [Migration Guide](../MIGRATION.md#7-migrating-from-android-maps-utils-visual-testing-to-maps-testing-visual) and the [`maps-testing-visual` documentation](https://github.com/googlemaps/android-maps-testing/blob/main/visual-testing/README.md) for full details.
