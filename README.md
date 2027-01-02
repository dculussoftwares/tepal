# Tepal

Tepal is a free, private photo gallery for Android. It shows the photos and videos on your phone by day, month and year
and in albums, and it has a viewer, a video player, crop and adjust, and a bin that keeps deleted photos for 30 days.

Website: <https://tepal.dculus.com>

<p>
<img src="docs/play/graphics/1-photos.png" width="180" alt="Photos by day">
<img src="docs/play/graphics/2-viewer.png" width="180" alt="One photo, with edit, share and delete">
<img src="docs/play/graphics/4-albums.png" width="180" alt="Albums">
<img src="docs/play/graphics/6-dark.png" width="180" alt="Photos in the dark theme">
</p>

**[Get Tepal on Google Play](https://play.google.com/store/apps/details?id=com.dculus.tepal).** It runs on Android 11 and
newer, and has been tested on emulators with Android 11 to 17.

Coming in the next version: a Tools tab with swipe to clean, private share, text in photos, your year and make clearer,
"On this day" with widgets, and search by description. All of it works on the phone itself.

The [plan](docs/PLAN.md) lists what comes first and what may come later. Stability comes before features: the app must never lose a photo.

## Privacy

- Your photos never leave your phone.
- The internet is only used for the two choices below. Before you answer, nothing is sent.
- Usage statistics and crash reports are optional. Tepal asks once, with both switches on, and you can turn
  off either or choose Not now. [What they contain](docs/ANALYTICS.md).

## Build

You need:

- Android SDK platform 37.1
- JDK 17 or newer

```sh
./gradlew assembleDebug
./gradlew testDebugUnitTest lintDebug
```

## Documents

- [Implementation plan](docs/PLAN.md)
- [Research](docs/RESEARCH.md)
- [Reuse rules and register](docs/REUSE.md)
- [Statistics and crash reports](docs/ANALYTICS.md)
- [Releasing](docs/RELEASING.md)
- [Contributing](CONTRIBUTING.md)
- [Security](SECURITY.md)

## Licence

The code is licensed under the [Apache License 2.0](LICENSE). See [NOTICE](NOTICE) for third-party material.

The licence covers the code. It gives you no right to use the Tepal name or icon as the brand of your own app (Apache 2.0, section 6).
