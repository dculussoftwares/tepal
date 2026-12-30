# Contributing to Tepal

## Build and test

You need Android SDK platform 37.1 and JDK 17 or newer. Before you open a pull request, run:

```sh
./gradlew assembleDebug testDebugUnitTest lintDebug
```

The pull request checks also build the release variant.

## Pull requests

- One topic per pull request.
- Say what changed and how you tested it.
- Check the [plan](docs/PLAN.md) first. Open an issue before you start on something large.

## Photo safety rules

A change that breaks one of these will not be merged.

1. Never delete a file directly. Delete always means the system bin, through MediaStore requests. Permanent delete is offered only from inside the bin.
2. Move means copy, verify size and readability, then bin the original. If any step fails, keep the original.
3. Editing always saves a copy. The original is never changed.
4. Write with `IS_PENDING`, so half-written files never appear.
5. Handle a full disk, a removed SD card, a file changed by another app, and the app being killed midway.
6. Do not request `MANAGE_EXTERNAL_STORAGE`. `INTERNET` is only for the optional Firebase statistics and crash reports: nothing else may use it, and nothing is sent before the person agrees. See `docs/ANALYTICS.md`.
7. Photo access can be all, partial or refused, and can change while the app is open.

Changes to delete, restore, copy, move or save-a-copy need tests.

## Borrowed code

Read [docs/REUSE.md](docs/REUSE.md) before you copy anything.

- Apache 2.0, MIT and BSD code is fine. Keep its notices and add it to the register in the same pull request.
- **Never copy GPL or AGPL code**, including from other gallery apps.
- Add only stable versions of libraries: no alpha, beta or release candidates.

## Licence of contributions

Contributions are accepted under the [Apache License 2.0](LICENSE), as described in section 5 of the licence.
