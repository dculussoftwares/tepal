# Tepal: Android photo gallery

A free, open source, private, on-device gallery for Android. Plan: `docs/PLAN.md`. Research: `docs/RESEARCH.md`.
Stability comes before features: this app must never lose a photo.

## Stack
- Kotlin, Jetpack Compose, Material 3, coroutines and Flow
- One `:app` module, packages by feature: `core/media`, `core/data`, `core/ui`, `feature/photos`, `feature/viewer`, `feature/albums`, `feature/select`, `feature/bin`, `feature/editor`, `feature/settings`
- MediaStore is the source of truth. Room only for things MediaStore cannot hold. DataStore for settings.
- Coil for thumbnails, Telephoto for zoom, Media3 for video, Hilt for injection
- minSdk 30 (needed for the system bin and favourites), latest stable targetSdk
- Stable library versions only: no alpha, beta or RC. Look up current versions and docs before adding a library.
- applicationId and namespace: `com.dculus.tepal`. Ask me before the first Play upload.

## Design
- `design/` is private: it is git-ignored and must never be committed.
- `design/screens/*.png` are the approved screens. Match them. `design/source/*.html` has exact sizes and colours.
- Pictures, names and numbers in the designs are samples.
- Put every token below in one theme file. No hard-coded colours or sizes in screens.

| Token | Value |
|---|---|
| Background | #EDEDEB |
| Ink (text, primary button) | #163D22 |
| Muted text | #56604F |
| Hero green | #2F9A3C |
| Action green (links, active tab) | #1F7A33 |
| Soft green (icon circles) | #E8F5EA |
| Alert red | #C21F26 |
| Media background (viewer, Tepal theme) | #0E2415 |
| Divider | #D3D4D6 |
| Muted text on dark | #A9C2B0 |

- Three themes: Day (the table above), Tepal (deep green) and Night (near black, no green backgrounds). "Phone's setting"
  is the default: Day, or Tepal when the phone is dark. Colours Material has no name for come from `LocalTepalPalette`.
- Font: Plus Jakarta Sans, bundled. 200 for big numbers, 500 body, 700 titles and buttons.
- Radius: cards 30, hero 36, large photo 30. Photo grids have square corners and 2dp gaps, and pinch changes the columns. Buttons 46 high, fully round. Bottom bar 76 high, 30 top corners.
- Touch targets 48dp or more. Support font scaling, TalkBack and all three themes.

## Version 1 scope
In: photo access (all, some, refused), Photos by days, months and years, viewer, video player, albums, new album, copy and move, select, delete, undo, bin, details, favourites, crop, adjust, settings, dark theme.

Built after version 1, without AI: Clean up, Places (offline names, no map), Search by words, editor filters and text,
video trim, save frame and make smaller, and the three themes. `docs/PLAN.md` has the state of every phase. The lists
below are about version 1; do not remove these later features because of them. Still on hold, ask first: Locked, Scan
and Tepal Plus.

The screens also show later features. Leave these out completely, with no dead buttons:
- Bottom bar: only Photos and Albums. No For you or Search.
- Albums: no green Clean up card, no Scan, no Locked. Keep Bin.
- Photos: no "5 alike" stacks.
- Select and More actions: no Lock and no Slideshow.
- Details: no map button.
- Editor: Crop and Adjust only.
- Welcome: do not promise search or clean up. Use: Never uploaded; Never changes your originals; 30 days to undo a delete.
- Limited access banner: do not mention memories, search or Clean up.
- Details: no caption field and no Edit date. Remove location saves a copy. Album page: no Play button. More actions: no "Don't show in For you".
- Video: no Trim or Save frame.
- Place names in Photos and Details: skip in version 1, because looking them up needs internet or an offline place list. Show the date only; Details may show coordinates.
- Settings: only photo access, WhatsApp in Photos, bin, theme, about and licences.

Approved 2027-01-02: a fourth tab, Tools, and new looks for Photos, Albums and Search, with Swipe to clean, a rating
request, On this day, widgets, Private share, Your year, Text in photos, Search by description and Make clearer. See
`docs/IDEAS.md`. Erase, Sticker, Collage and more languages are ideas only: ask first.

Not in this app now: payments, ads, accounts, photo uploads. AI runs only on the phone: face groups, search by
description, text in photos, make clearer, and finding faces to blur in Private share. Nothing else with AI without asking.

## Rules for people's photos
1. Never delete a file directly. Delete always means the system bin, through MediaStore requests.
2. Move = copy, verify size and readability, then bin the original. If any step fails, keep the original.
3. Editing always saves a copy. The original is never changed.
4. Write with IS_PENDING so half-written files never appear.
5. Handle a full disk, a removed SD card, a file changed by another app, and the app being killed midway.
6. Do not request MANAGE_EXTERNAL_STORAGE. INTERNET is only for usage statistics and crash reports: Firebase Analytics and Crashlytics, added in phase 9, and our own OpenPanel for usage statistics, added 2026-12-31. Google Play itself fetches model files, only after the person turns on the feature that needs them. Nothing is sent before the person agrees. Never send photos, file names, album names, paths or locations.
7. Access can be all, partial or refused, and can change while the app is open.

## Performance
- Target: a library of 20,000 items opens quickly and scrolls without visible stutter on a mid-range phone.
- Never load the whole library's images or do MediaStore work on the main thread. Request thumbnails at tile size.
- Use stable keys in lazy grids. Add a baseline profile before release.

## Code reuse and licences
- Tepal is Apache 2.0. Only use Apache 2.0, MIT or BSD code. Follow `docs/REUSE.md` and add everything borrowed to its register.
- Never copy from GPL projects such as Fossify Gallery, Simple Gallery or LavenderPhotos.
- The crop tool may be adapted from ReFra (github.com/IacobIonut01/Gallery, tag 5.2.2, `libs/cropper`, Apache 2.0). Its original is SmartToolFactory/Compose-Cropper (MIT), so keep that notice too. Note changes in the files, and list both in the licences screen.

## Way of working
- Version 1 (phases 0 to 10 in `docs/PLAN.md`) runs without stopping between phases. Each phase is a branch and pull request, merged to `main` once checks pass. At the end, tell me what to check on my phone.
- Follow the contracts in `docs/ARCHITECTURE.md`.
- Write tests for delete, restore, copy, move and save-a-copy before their screens.
- After each step run `./gradlew assembleDebug testDebugUnitTest lintDebug` and fix what fails.
- Say plainly what you could not test. Commit after each finished step.
