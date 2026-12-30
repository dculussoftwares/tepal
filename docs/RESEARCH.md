# Tepal: feature research

Checked 2026-12-30 against GitHub, Maven repositories, Hugging Face and Android's documentation.
"Read" means we read the source. "Listed" means we only checked its licence, activity or documentation.
Nothing here has been built or run yet.

## 1. Galleries we can learn from

| Project | Licence | Use |
|---|---|---|
| [ReFra](https://github.com/IacobIonut01/Gallery) (5.2.2 reviewed, 6.0.1 is newest) | Apache 2.0 | **Reuse code.** Closest to our stack |
| [Lumen Photos](https://github.com/subhashhhhhh/Lumen) (commit `a01d3ea`) | Apache 2.0 | **Reuse code.** Strong editor, places and AI. Not our own Lumen app |
| [Iris Gallery](https://github.com/MohamadOday/iris-gallery), [googol-apps/Gallery](https://github.com/googol-apps/Gallery), [UhuruPhotos](https://github.com/savvasdalkitsis/uhuruphotos-android) | Apache 2.0 | Second opinion; listed only |
| [Aves](https://github.com/deckerst/aves) | BSD 3-Clause | Ideas only: it's Flutter |
| [Fossify Gallery](https://github.com/FossifyOrg/Gallery), [LavenderPhotos](https://github.com/kaii-lb/LavenderPhotos) | GPL 3.0 | **Don't copy** |

We don't fork either app. Both are much larger than version 1, use pre-release libraries, and include file handling that
breaks our safety rules (section 5). We take single, tested parts.

## 2. Base libraries

| Need | Pick | Version |
|---|---|---|
| Build | Android Gradle Plugin / Gradle / Kotlin / KSP | 9.5.3 / 9.9.4 / 2.5.0 / 2.3.16 |
| UI | Compose BOM / Material 3 | 2026.12.00 / 1.5.0 |
| Navigation | Navigation Compose | 2.10.2 |
| Injection | Hilt | 2.61 |
| Storage | Room / DataStore | 2.8.5 / 1.3.0 |
| Tests | Robolectric / Turbine / Roborazzi | 4.18.1 / 1.2.1 / 1.85.0 |

Room 3 is stable (3.0.3) but new, so we stay on 2.8.5.

Proven in phase 0: Android Gradle Plugin, Gradle, Kotlin, KSP, Compose, Navigation and Hilt build together. Compose needs
compileSdk 37.1, and Hilt 2.61 needs `kotlin-metadata-jvm` 2.5.0 beside its compiler to read Kotlin 2.5.

## 3. Photos grid

- **Thumbnails: Coil 3.7.0** (Apache 2.0). Telephoto supports it directly.
- **Data:** one light MediaStore query kept in memory, not Paging. Day headers and the fast scroller need the full list.
  To be proven with 20,000 items.
- **Fast scroller:** adapt from Lumen Photos `FastScroller.kt` (198 lines, read in part). ReFra's version depends on more
  of its own app.
- **Rejected:** LazyColumnScrollbar (MIT), because it isn't on Maven Central.

## 4. Viewer, video and details

- **Zoom: Telephoto 0.19.0** (Apache 2.0). It loads large photos in tiles and handles local files.
  Fallback: ZoomImage (Apache 2.0), which ReFra uses.
- **Video: Media3 1.11.2** with `media3-ui-compose`. It gives the surface and state, and we draw our own controls to match
  the design.
- **Details: AndroidX ExifInterface 1.4.2.** Add metadata-extractor (Apache 2.0) only if a format needs it.
- **Histogram:** small enough to write ourselves; Lumen Photos `EditHistogram.kt` (56 lines, read) shows a good method.
- **Location:** Android hides it from apps without `ACCESS_MEDIA_LOCATION`.

## 5. Delete, copy and move

This is the most important section. We read the copy code in both projects.

| Behaviour | ReFra `MediaCopyWorker` | Lumen Photos `MediaFiles` | Tepal |
|---|---|---|---|
| Hidden until finished (`IS_PENDING`) | Yes | Yes | Yes |
| Checks the size after copying | Yes | No | Yes, and checks that it opens |
| Keeps the file name | No: uses the last part of the address, normally a number | Yes | Yes |
| Keeps the location inside the photo | No: never asks for the original file | Yes, with permission | Yes, or warns first |
| Removes the original on a move | Not in this file | Deletes permanently when moving between storages | **System bin only** |
| "All files access" | Not checked | Uses it when granted | Never |

So we take the structure, not the files, and write our own tests first.

**Android facts that shape the design**
- [Bin, write and delete requests](https://developer.android.com/reference/android/provider/MediaStore) take at most
  2,000 items each when targeting Android 16 or later. We split larger jobs.
- Android asks for confirmation on delete and on undo. `MANAGE_MEDIA` (Android 12+) skips it if the person turns it on;
  write requests also need `ACCESS_MEDIA_LOCATION`.
- An empty folder isn't visible in MediaStore, so a new empty album is remembered in Room.

**Open question:** within one storage, Android can move a file by changing its folder, with no copy at all. It is faster and
needs no extra space, but leaves nothing in the bin. `CLAUDE.md` says copy, verify, then bin. We follow that rule in version 1.

## 6. Selection

- **`com.dragselectcompose:dragselect` 4.0.0** (MIT, active): Google Photos style drag selection for Compose grids.

## 7. Editor

| Option for crop | Licence | Verdict |
|---|---|---|
| ReFra `libs/cropper` + `libs/gesture`, 5.2.2 | Apache 2.0, from MIT and Apache 2.0 originals | **Pick**, as `CLAUDE.md` says |
| [Krop](https://github.com/tamimattafi/krop) 0.2.0 | Apache 2.0 | Fallback |
| [Android-Image-Cropper](https://github.com/CanHub/Android-Image-Cropper) | Apache 2.0 | Mature, but built on Views |
| [uCrop](https://github.com/Yalantis/uCrop) | Not detected by GitHub | Views, less active |

- **Adjust:** four sliders need only a colour matrix, so no image library. Lumen Photos `EditColor.kt` is the reference if
  we want finer control.
- **Rejected:** android-gpuimage, with no activity since 2022.
- **Known limits to test:** very large photos and memory, and keeping Ultra HDR data in the saved copy.

## 8. Settings, analytics and release

- **Licences screen: AboutLibraries 15.3.0** (Apache 2.0).
- **Firebase BOM 35.3.0.** Crashlytics is Apache 2.0. Analytics is under Google's Android SDK licence, not open source.
  That is allowed, but we say so in the README.
- [Analytics can start switched off](https://firebase.google.com/docs/analytics/android/configure-data-collection) and be
  enabled after consent.
- **Play upload:** `r0adkll/upload-google-play` 1.1.5 (MIT), already used by our Lumen and Vesper.
- Google Play requires target API 36 or higher; we target 37.

## 9. Later features

### Search, text and people
| Need | Pick | Licence | Size |
|---|---|---|---|
| Search by description | [SigLIP 2](https://huggingface.co/litert-community/SigLIP2-base-patch16-224) on LiteRT 2.5.0 | Apache 2.0 | 185 MB for this file |
| Text in photos | PP-OCRv6 small | Apache 2.0 | about 23 MB |
| Tamil text | Tesseract `tam` data | Apache 2.0 | 3 MB plus the engine |
| Find faces | YuNet (OpenCV Zoo) | MIT | small |
| Tell faces apart | SFace, int8 (OpenCV Zoo) | Apache 2.0 | 10 MB |

- [lumen-ai](https://github.com/subhashhhhhh/lumen-ai) (Apache 2.0) already joins most of these in one library. It's
  version 0.1.7 and its API may change, so we look again when we reach phase 14.
- ML Kit text recognition covers Latin, Chinese, Devanagari, Japanese and Korean, **not Tamil**.
- We still need to check whether PP-OCRv6 reads Tamil well.
- Models are too big for the first install. They would be downloaded only when someone turns a feature on.

### Clean up
- Write our own small image hash. JImageHash (MIT) is built for desktop Java and hasn't changed since March 2024.
- Media3 Transformer for making large videos smaller.

### Places
- Adapt Lumen Photos `PlaceLookup.kt`: fully offline, using a GeoNames town list that needs its own credit.
- MapLibre Compose 0.22.0 (BSD 3-Clause) for a map. The map images need internet or a bundled file.

### Locked
- Tink 1.24.0 (Apache 2.0), Android Keystore and AndroidX Biometric 1.4.0.
- Lumen Photos `VaultCrypto.kt` has a clear file format to learn from. Get a security review before release.

### Scan
- ML Kit document scanner 16.0.0: easiest, but needs Google Play services and
  [at least 1.7 GB of memory](https://developers.google.com/ml-kit/vision/doc-scanner/android), and isn't open source.
- FairScan is GPL 3.0, so we can't copy it.

### Erase
- [MI-GAN](https://huggingface.co/litert-community/MI-GAN-512-Places2-LiteRT) (MIT, 16 MB), made for phones.
- LaMa (Apache 2.0) is 208 MB, so it's only a fallback.

## 10. Not checked yet

- Whether all versions in section 2 build together
- Speed and memory on a real mid-range phone
- Quality of every model on real photos, including Indian faces and Tamil text
- Terms of the data the models were trained on
