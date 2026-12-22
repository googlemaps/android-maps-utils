# Changelog

## [8.1.0](https://github.com/googlemaps/android-maps-utils/compare/v8.0.0...v8.1.0) (2026-12-22)


### Features

* add support for OnInfoWindowCloseListener on MarkerManager and ClusterManager ([#1541](https://github.com/googlemaps/android-maps-utils/issues/1541)) ([20b084e](https://github.com/googlemaps/android-maps-utils/commit/20b084ee033b90145e1472449b5883cb98359571)), closes [#1540](https://github.com/googlemaps/android-maps-utils/issues/1540)
* **clustering:** let renderers set content descriptions for cluster and item markers ([#1885](https://github.com/googlemaps/android-maps-utils/issues/1885)) ([0df8b9e](https://github.com/googlemaps/android-maps-utils/commit/0df8b9e90d682f2c74aa46ab74f0ca387db7ee14)), closes [#1510](https://github.com/googlemaps/android-maps-utils/issues/1510)
* **data:** add strokeWidthScale to MapViewRenderer for density-aware strokes ([#1880](https://github.com/googlemaps/android-maps-utils/issues/1880)) ([384de13](https://github.com/googlemaps/android-maps-utils/commit/384de1353e9225bad79a6f66625cdb16db9ef906))


### Bug Fixes

* **data:** skip GroundOverlay without iconUrl in MapViewRenderer ([#1871](https://github.com/googlemaps/android-maps-utils/issues/1871)) ([0da2851](https://github.com/googlemaps/android-maps-utils/commit/0da28518a1711782efe8f0b3ca137ee8d956bed5)), closes [#1870](https://github.com/googlemaps/android-maps-utils/issues/1870)

## [8.0.0](https://github.com/googlemaps/android-maps-utils/compare/v7.0.1...v8.0.0) (2026-12-09)


### ⚠ BREAKING CHANGES

* **data:** declare IOException on data parser entry points ([#1835](https://github.com/googlemaps/android-maps-utils/issues/1835))

### Bug Fixes

* **data:** bound bitmap decoding resources ([#1844](https://github.com/googlemaps/android-maps-utils/issues/1844)) ([fe4cdd9](https://github.com/googlemaps/android-maps-utils/commit/fe4cdd991a80f6bfd5a9ba5358f832d1c47d69e2))
* **data:** declare IOException on data parser entry points ([#1835](https://github.com/googlemaps/android-maps-utils/issues/1835)) ([6eaa508](https://github.com/googlemaps/android-maps-utils/commit/6eaa508beae5f7eefa36f867509b079114186c10))
* publish library modules with JVM 11 bytecode ([#1867](https://github.com/googlemaps/android-maps-utils/issues/1867)) ([978d59e](https://github.com/googlemaps/android-maps-utils/commit/978d59e71c28c905d8cb7fdff2d97762cfa86e23)), closes [#1849](https://github.com/googlemaps/android-maps-utils/issues/1849)

## [7.0.1](https://github.com/googlemaps/android-maps-utils/compare/v7.0.0...v7.0.1) (2026-11-19)


### Bug Fixes

* publish Kotlin 2.2 compatible metadata so AGP's bundled Kotlin can consume the library ([#1847](https://github.com/googlemaps/android-maps-utils/issues/1847)) ([4ce363e](https://github.com/googlemaps/android-maps-utils/commit/4ce363ee53c805f0100871e676f087b53bb44588)), closes [#1846](https://github.com/googlemaps/android-maps-utils/issues/1846)


### Performance Improvements

* ship Baseline Profiles in the library modules ([#1840](https://github.com/googlemaps/android-maps-utils/issues/1840)) ([56b5c7a](https://github.com/googlemaps/android-maps-utils/commit/56b5c7aeed1972cf5cbcf1b78a76af0a7c868eb2))

## [7.0.0](https://github.com/googlemaps/android-maps-utils/compare/v6.1.0...v7.0.0) (2026-11-03)


### ⚠ BREAKING CHANGES

* the minimum supported Android API level is now 24.

### Features

* add Units API for distance and elevation conversion and formatting ([#1832](https://github.com/googlemaps/android-maps-utils/issues/1832)) ([5249dc7](https://github.com/googlemaps/android-maps-utils/commit/5249dc747943543142550fb60183b4ef4e230f7d))
* **clustering:** add SuperClusterAlgorithm for mega-scale marker clustering and configurable badge formatting ([#1799](https://github.com/googlemaps/android-maps-utils/issues/1799)) ([65c222c](https://github.com/googlemaps/android-maps-utils/commit/65c222c4b23f7a0437515bed120bb4671111ef71))
* raise minSdk to 24 and update Maps SDK to 20.1.0 ([#1829](https://github.com/googlemaps/android-maps-utils/issues/1829)) ([729bcb9](https://github.com/googlemaps/android-maps-utils/commit/729bcb99e124b29944496bfefc04e479516ea552))

## [6.1.0](https://github.com/googlemaps/android-maps-utils/compare/v6.0.0...v6.1.0) (2026-10-21)


### Features

* **clustering:** allow injecting coroutine contexts into ClusterManager ([#1822](https://github.com/googlemaps/android-maps-utils/issues/1822)) ([f1f71f2](https://github.com/googlemaps/android-maps-utils/commit/f1f71f2de9947d134cea686fee62fa188ffc294d))


### Bug Fixes

* **data:** apply StyleMap styles and fix four KML and GeoJSON style bugs ([#1809](https://github.com/googlemaps/android-maps-utils/issues/1809)) ([ab87997](https://github.com/googlemaps/android-maps-utils/commit/ab87997a96f6cef567b568919aa5c283bd1ae7f0))

## [6.0.0](https://github.com/googlemaps/android-maps-utils/compare/v5.2.0...v6.0.0) (2026-09-30)


### ⚠ BREAKING CHANGES

* migrate android-maps-ktx into android-maps-utils (v6.0.0) ([#1716](https://github.com/googlemaps/android-maps-utils/issues/1716))

### Features

* add polygon z-index support ([#1785](https://github.com/googlemaps/android-maps-utils/issues/1785)) ([9056fd9](https://github.com/googlemaps/android-maps-utils/commit/9056fd93b719dcf6a151466dc6e9f2c3db7284d3))
* add z-index support across geometry styles and layer mappers ([#1787](https://github.com/googlemaps/android-maps-utils/issues/1787)) ([c3fa410](https://github.com/googlemaps/android-maps-utils/commit/c3fa4106f55fae2703957c3b5d4ba3b43c6c09db))
* **library:** add flexible polyline encoding and decoding ([#1801](https://github.com/googlemaps/android-maps-utils/issues/1801)) ([50e88c9](https://github.com/googlemaps/android-maps-utils/commit/50e88c9b3a56077fab638ccb63fb617ceb5dfc96))
* migrate android-maps-ktx into android-maps-utils (v6.0.0) ([#1716](https://github.com/googlemaps/android-maps-utils/issues/1716)) ([de264f8](https://github.com/googlemaps/android-maps-utils/commit/de264f8c1866e9694183bc03eab6aeb850d55959))


### Bug Fixes

* **data:** enforce decompression limit and reject payload on KMZ directory entries ([#1792](https://github.com/googlemaps/android-maps-utils/issues/1792)) ([56b3c24](https://github.com/googlemaps/android-maps-utils/commit/56b3c2470e7e0df667b3e4320e066a459b4761b7))
* **library:** match reference rounding and unsigned varints in flexible polyline ([#1803](https://github.com/googlemaps/android-maps-utils/issues/1803)) ([f805f5e](https://github.com/googlemaps/android-maps-utils/commit/f805f5ede925032dfc20fdd65496a51e9ac3c06e))

## [5.2.0](https://github.com/googlemaps/android-maps-utils/compare/v5.1.1...v5.2.0) (2026-08-28)


### Features

* **clustering:** make ClusterManager and its public API open with JvmSuppressWildcards ([#1759](https://github.com/googlemaps/android-maps-utils/issues/1759)) ([bbb66c4](https://github.com/googlemaps/android-maps-utils/commit/bbb66c452fd7bf6631bcd223a2c66fa8a5c22cf1))
* **collections,clustering:** complete Kotlin migration for core modules and apply optimizations ([#1766](https://github.com/googlemaps/android-maps-utils/issues/1766)) ([ca97025](https://github.com/googlemaps/android-maps-utils/commit/ca970251fdf3443f301c23df97737729209204a5))


### Bug Fixes

* **ci:** stop failing external PRs on missing coverage token ([#1765](https://github.com/googlemaps/android-maps-utils/issues/1765)) ([09030dc](https://github.com/googlemaps/android-maps-utils/commit/09030dca11e72627de48f9c1188068e6bbf3c027))
* **data:** prevent SSRF from untrusted KML/GeoJSON icon and GroundOverlay href ([#1758](https://github.com/googlemaps/android-maps-utils/issues/1758)) ([9078c33](https://github.com/googlemaps/android-maps-utils/commit/9078c33f472f52631f1dfce23031d5d7a3a00c29))

## [5.1.1](https://github.com/googlemaps/android-maps-utils/compare/v5.1.0...v5.1.1) (2026-08-11)


### Bug Fixes

* restore isLayerOnMap() as abstract member of Layer ([#1748](https://github.com/googlemaps/android-maps-utils/issues/1748)) ([ddc283c](https://github.com/googlemaps/android-maps-utils/commit/ddc283c52ef239196de65acade2a40ae0b72bf46)), closes [#1746](https://github.com/googlemaps/android-maps-utils/issues/1746)

## [5.1.0](https://github.com/googlemaps/android-maps-utils/compare/v5.0.0...v5.1.0) (2026-08-05)


### Features

* **data:** add support for parsing GroundOverlay with LatLonQuad bounds ([#1739](https://github.com/googlemaps/android-maps-utils/issues/1739)) ([c2a165d](https://github.com/googlemaps/android-maps-utils/commit/c2a165d03b63cdd12ac8abbd06e9717c854cd4d7))


### Bug Fixes

* apply polygon styling to GeoJSON MultiPolygon features ([#1727](https://github.com/googlemaps/android-maps-utils/issues/1727)) ([67d7252](https://github.com/googlemaps/android-maps-utils/commit/67d7252e5c1cdf1556b7fc707e80c8372540036c))
* bound untrusted GeoJSON input to prevent parser resource exhaustion ([#1733](https://github.com/googlemaps/android-maps-utils/issues/1733)) ([1e41aa4](https://github.com/googlemaps/android-maps-utils/commit/1e41aa46ea5c228a43c09dabfda1e3fb43273c41))
* remove MultiGeometry features from the map in removeFeature ([#1725](https://github.com/googlemaps/android-maps-utils/issues/1725)) ([4f796ca](https://github.com/googlemaps/android-maps-utils/commit/4f796cae53717f4c218a43f34c34cf77350fb0d9))
* render legacy bridge point markers visible ([#1726](https://github.com/googlemaps/android-maps-utils/issues/1726)) ([fe802a4](https://github.com/googlemaps/android-maps-utils/commit/fe802a4e04b257ab7fde4462946a8fed34ec80b0))
* stale QuadItem removal after ClusterItem position updates ([#1730](https://github.com/googlemaps/android-maps-utils/issues/1730)) ([c39ba07](https://github.com/googlemaps/android-maps-utils/commit/c39ba07c5229ec71a8ee077422b1c49bb58fa138))
* **visual-testing:** add UiScrollable chip scroll support for robust chip selection ([#1735](https://github.com/googlemaps/android-maps-utils/issues/1735)) ([6104d93](https://github.com/googlemaps/android-maps-utils/commit/6104d938b1e21a731d370974a496bafbed67bf59))

## [5.0.0](https://github.com/googlemaps/android-maps-utils/compare/v4.5.2...v5.0.0) (2026-07-15)


### ⚠ BREAKING CHANGES

* rewrite android maps utils ([#1658](https://github.com/googlemaps/android-maps-utils/issues/1658))

### Features

* rewrite android maps utils ([#1658](https://github.com/googlemaps/android-maps-utils/issues/1658)) ([eeb0156](https://github.com/googlemaps/android-maps-utils/commit/eeb01567e47a118f5cc4ef10f2c81e033b25d147))


### Bug Fixes

* prevent StackOverflowError from deeply nested GeometryCollection in GeoJsonParser ([#1699](https://github.com/googlemaps/android-maps-utils/issues/1699)) ([f513807](https://github.com/googlemaps/android-maps-utils/commit/f513807fb6f21a941b67274148415e15b440f53c))

## [4.5.2](https://github.com/googlemaps/android-maps-utils/compare/v4.5.1...v4.5.2) (2026-07-07)


### Bug Fixes

* prevent StackOverflowError when parsing deeply nested KML containers and multi-geometries ([#1710](https://github.com/googlemaps/android-maps-utils/issues/1710)) ([1463cc5](https://github.com/googlemaps/android-maps-utils/commit/1463cc572da85b8a2317690fa94b0e2432995a96))

## [4.5.1](https://github.com/googlemaps/android-maps-utils/compare/v4.5.0...v4.5.1) (2026-06-17)


### Bug Fixes

* enable filterTouchesWhenObscured on WebView layouts ([#1705](https://github.com/googlemaps/android-maps-utils/issues/1705)) ([3e59470](https://github.com/googlemaps/android-maps-utils/commit/3e59470f718d12bb2269f9ae38ccd2af912adb5a))

## [4.5.0](https://github.com/googlemaps/android-maps-utils/compare/v4.4.1...v4.5.0) (2026-06-16)


### Features

* add manual RC release workflow ([#1695](https://github.com/googlemaps/android-maps-utils/issues/1695)) ([688fc83](https://github.com/googlemaps/android-maps-utils/commit/688fc833ba55235450096546b22d3ac0db73d59b))


### Bug Fixes

* change model name from gemini-2.5-flash to gemini-3.5-flash ([#1696](https://github.com/googlemaps/android-maps-utils/issues/1696)) ([838a2bf](https://github.com/googlemaps/android-maps-utils/commit/838a2bf0621768c7dbdd6daa30db5522d90102ec))
* enable filterTouchesWhenObscured on WebView ([#1703](https://github.com/googlemaps/android-maps-utils/issues/1703)) ([0674d75](https://github.com/googlemaps/android-maps-utils/commit/0674d7504d048e668357e2e9dbd2d923fbea20f5))

## [4.4.1](https://github.com/googlemaps/android-maps-utils/compare/v4.4.0...v4.4.1) (2026-05-26)


### Bug Fixes

* address lint, compiler, and Error Prone warnings ([#1692](https://github.com/googlemaps/android-maps-utils/issues/1692)) ([ce809c7](https://github.com/googlemaps/android-maps-utils/commit/ce809c741ce37611a25efce2b1b95f95d2e108fe))

## [4.4.0](https://github.com/googlemaps/android-maps-utils/compare/v4.3.0...v4.4.0) (2026-05-20)


### Features

* add navigation flavor to demo for SDK 7.x reproduction ([#1680](https://github.com/googlemaps/android-maps-utils/issues/1680)) ([12ac29a](https://github.com/googlemaps/android-maps-utils/commit/12ac29a3db8c96bd34536581f5f5cf665a9c4f76))

## [4.3.0](https://github.com/googlemaps/android-maps-utils/compare/v4.2.0...v4.3.0) (2026-04-24)


### Features

* add constructor parameter for custom Executor in cluster renderers ([#1682](https://github.com/googlemaps/android-maps-utils/issues/1682)) ([b803dc0](https://github.com/googlemaps/android-maps-utils/commit/b803dc0602417806d1b029498c60a7111ffed723))

## [4.2.0](https://github.com/googlemaps/android-maps-utils/compare/v4.1.1...v4.2.0) (2026-04-22)


### Features

* KML URL Sanitizer API ([#1678](https://github.com/googlemaps/android-maps-utils/issues/1678)) ([43855e9](https://github.com/googlemaps/android-maps-utils/commit/43855e9128157959a00fe8797d19b8340b18534e))


### Bug Fixes

* disable XML external entities in KML parser ([#1673](https://github.com/googlemaps/android-maps-utils/issues/1673)) ([4516be3](https://github.com/googlemaps/android-maps-utils/commit/4516be350af570b466adf71cf2521ec4ac1a3f58))
* KMZ zip bomb mitigation by adding entry and size limits ([#1677](https://github.com/googlemaps/android-maps-utils/issues/1677)) ([bae3455](https://github.com/googlemaps/android-maps-utils/commit/bae3455ebe5b1fde99a6bbe37348f5bfef62a429))
* prevent NPE in LatLngBounds.contains by adding null checks for positions ([#1675](https://github.com/googlemaps/android-maps-utils/issues/1675)) ([6b5a2d3](https://github.com/googlemaps/android-maps-utils/commit/6b5a2d32ebb8b4b43db5fa0152e2ca4f7cea73e0))
* restrict KML image downloads to http/https schemes ([#1674](https://github.com/googlemaps/android-maps-utils/issues/1674)) ([898ae8f](https://github.com/googlemaps/android-maps-utils/commit/898ae8f2c754988e55ced509c6cd2b8bd09414ec))

## [4.1.1](https://github.com/googlemaps/android-maps-utils/compare/v4.1.0...v4.1.1) (2026-03-11)


### Bug Fixes

* trigger release for PR [#1661](https://github.com/googlemaps/android-maps-utils/issues/1661) ([#1662](https://github.com/googlemaps/android-maps-utils/issues/1662)) ([8a96267](https://github.com/googlemaps/android-maps-utils/commit/8a9626717455d386f820ab3115b1b20080da8289))

## [4.1.0](https://github.com/googlemaps/android-maps-utils/compare/v4.0.0...v4.1.0) (2026-02-20)


### Features

* Transit Layer Demo & Quality Improvements ([#1653](https://github.com/googlemaps/android-maps-utils/issues/1653)) ([cb074f9](https://github.com/googlemaps/android-maps-utils/commit/cb074f93d3281c3e0b7f0a89b88644b8044db2a4))

## [4.0.0](https://github.com/googlemaps/android-maps-utils/compare/v3.20.1...v4.0.0) (2026-01-23)


### ⚠ BREAKING CHANGES

* update to maps 20.0.0 ([#1644](https://github.com/googlemaps/android-maps-utils/issues/1644))

### Features

* update to maps 20.0.0 ([#1644](https://github.com/googlemaps/android-maps-utils/issues/1644)) ([60adcde](https://github.com/googlemaps/android-maps-utils/commit/60adcde90c9132d7bbf11618690072e4fa593301))
