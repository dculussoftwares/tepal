# Tepal

Tepal is going to be a free, private photo gallery for Android that works on the device.

**Status: early development. It is not released, and it is not ready to use.**

The [plan](docs/PLAN.md) lists what comes first and what may come later. Stability comes before features: the app must never lose a photo.

## Privacy

- Your photos never leave your phone.
- Today the app does not request the internet permission.
- Usage statistics and crash reports are optional and off until you turn them on. [What they contain](docs/ANALYTICS.md).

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
- [Contributing](CONTRIBUTING.md)
- [Security](SECURITY.md)

## Licence

The code is licensed under the [Apache License 2.0](LICENSE). See [NOTICE](NOTICE) for third-party material.

The licence covers the code. It gives you no right to use the Tepal name or icon as the brand of your own app (Apache 2.0, section 6).
