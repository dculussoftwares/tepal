# Tepal: implementation plan

Status on 2026-12-31: **16 of 20 phases are built. The other 4 are on hold.** Written 2026-12-30.

| | Phases | State |
|---|---|---|
| Version 1 | 0 to 10 | Built. Release still needs a real phone check and Play Console |
| Later, built | 11 Clean up, 12 Places, 14 Search, 17 Filters, text and video tools, 19 Themes | Built without AI. Needs a real phone check |
| Being built | 21 Tools tab and its tools, 15 AI features | Approved 2027-01-02, see [IDEAS.md](IDEAS.md) |
| On hold | 13 Locked, 16 Scan, 18 Tepal Plus | Not started, waiting for a decision |

- [RESEARCH.md](RESEARCH.md): what we looked at for each feature, and what we picked
- [ARCHITECTURE.md](ARCHITECTURE.md): shared contracts between parts
- [REUSE.md](REUSE.md): licence rules, and the register of borrowed code and models
- [IDEAS.md](IDEAS.md): new features and the Tools tab: design accepted 2027-01-02, nothing built yet

## Decisions

| Topic | Decision | State |
|---|---|---|
| Name | Tepal | Agreed |
| App ID | `com.dculus.tepal` (permanent after the first Play upload) | Agreed with the name |
| Repo | `dculussoftwares/tepal`, public | Done |
| Licence | Apache 2.0 | Agreed: open, not strict |
| Firebase | Analytics and Crashlytics, off until the person agrees, switch in Settings | Agreed |
| Builds | One app. `google-services.json` is in the repository; debug builds never send anything | Done |
| `design/` folder | Kept out of the public repo | Agreed |
| Trademark check on "Tepal" | Before the first Play upload | **You** |
| Play account | An existing account from 2020, so no closed test with 12 testers is needed | Agreed |

This replaces the earlier GPL-3.0 and two-build (`play` and `foss`) proposal.

## How we work

- One phase at a time: branch, pull request, checks pass, merge to `main`. Version 1 runs without
  stopping between phases; the phone check comes at the end.
- Look for reuse first: library, then adapted Apache/MIT/BSD code, then our own code.
- Stable versions only. Look up current versions and docs again at the start of each phase.
- Every borrowed file or model goes in [REUSE.md](REUSE.md) in the same pull request.
- Every phase runs `./gradlew assembleDebug testDebugUnitTest lintDebug`.

## Version 1

### Phase 0: base
- Build: Android project, version catalog, one theme file with all design tokens, Plus Jakarta Sans, empty Photos and Albums tabs
- Open source files: `LICENSE`, `NOTICE`, `README`, `CONTRIBUTING`, `SECURITY`
- Pipeline: pull request checks for build, unit tests and lint
- Reuse: workflow files from our own `dculussoftwares/lumen` (MIT)
- **Done when:** the app opens on your phone and the checks pass on `main`

### Phase 1: photo access
- All, some or refused; access that changes while the app is open; welcome, limited, refused and empty screens
- Reuse: Android permission APIs only
- **Done when:** all three access states work on Android 11, 14 and the latest version

### Phase 2: Photos
- MediaStore reader, days/months/years, fast scroller, thumbnails at tile size, video length badge
- Reuse: Coil; ideas and parts of the scrollers in ReFra and Lumen Photos
- Test: 20,000 generated items; measure opening time and dropped frames
- **Done when:** scrolling has no visible stutter on a mid-range phone

### Phase 3: safe file operations (tests first, no screens)
- Bin, restore, copy, move, save a copy, permanent delete from the bin only
- A Room journal of running moves, so a killed app can finish or undo them safely
- Reuse: the copy flow in ReFra and Lumen Photos, with the fixes listed in RESEARCH.md section 5
- Test: full disk, removed SD card, source changed midway, app killed at each step, name clash, more than 2,000 items
- **Done when:** no test can lose a photo, a file name, a date or a location

### Phase 4: viewer
- Swipe, zoom, film strip, favourites, share, details with histogram, video player
- More actions: album, print, wallpaper, contact photo, rename
- Reuse: Telephoto, Media3, ExifInterface, AndroidX Print
- **Done when:** a very large photo zooms sharply without running out of memory

### Phase 5: select, delete, undo and bin
- Drag to select, select all, confirm, undo, bin with days left, restore, empty bin
- Never two confirmations for one delete; optional "media management" access on Android 12+
- Reuse: none; our own drag to select, so it works with the fast scroller and TalkBack
- **Done when:** delete, undo and restore work with and without media management

### Phase 6: albums
- Albums, all albums, album page, new album, copy and move sheet
- Uses phase 3 for every file change
- **Done when:** photos can be copied and moved between phone and SD card

### Phase 7: editor
- Crop, rotate, brightness, contrast, warmth, colour; always saves a copy; unsaved changes warning
- Reuse: none copied in the end; [REUSE.md](REUSE.md) says why
- **Done when:** the original file's bytes are identical before and after every edit

### Phase 8: settings, dark theme and accessibility
- Settings, licences screen, dark theme, TalkBack, large text
- Reuse: AboutLibraries, DataStore
- **Done when:** every screen works with TalkBack and at 200% text size

### Phase 9: Firebase
- Firebase project, consent screen, Settings switch, Analytics and Crashlytics
- Allowed events: screen opened, feature used, error type, counts in ranges
- Never sent: photos, file names, album names, paths, locations, camera details, advertising ID
- **Done when:** a test proves nothing is sent before consent or after switching off

### Phase 10: release
- Baseline profile, R8, signing, tag → signed bundle → Play internal track, privacy policy, store listing
- Reuse: the release workflow of `dculussoftwares/lumen` (keyless Google login)
- You: create the Play app, upload the first bundle, invite the upload account, complete the photo permission and data safety forms
- **Done when:** an internal test build installs from Play

## Later versions

Decided 2026-12-30: no AI models, no online map, no Locked photos, no Scan and no payments for now. Version 1 can still be
released on its own from its tag.

| Phase | Feature | State |
|---|---|---|
| 11 | Clean up: look-alikes, exact copies, old screenshots, large videos | Built; needs a real phone |
| 12 | Places: offline place names, no map | Built; check on a real phone |
| 17 | Editor: filters and text. Video: trim, save a frame, make smaller | Built; needs a real phone, above all for HDR and HEVC video. No Erase (AI) |
| 14 | Search by date, place, album, name and type, without AI | Built; check on a real phone |
| 19 | Themes: Day, Night and Tepal, with a theme button in Photos | Built; check on a real phone |
| 13 | Locked | Waiting: needs use on real phones and a security review first |
| 21 | Tools tab, Swipe to clean, rating, On this day, widgets, Private share, Your year | Built; needs a real phone |
| 15 | AI features: search by description, text in photos, make clearer | Built; needs a real phone and real downloads from Play |
| 16 | Scan | Waiting: ML Kit is not open source |
| 18 | Tepal Plus (paid) | Waiting |

### Changes after phase 14
Made on 2026-12-31, on `main`:
- Photo grids have square corners and thin gaps. Pinch to change the number of columns; the choice is kept
- Viewer: no rounded corners, and the film strip hides after 2 seconds
- Favourites use a heart, which changes at once when Android needs no confirmation
- Albums: two rows in My albums, cards of equal height, short folder labels
- Settings has a gear icon

### Phase 11: Clean up
- The green card on Albums opens one page with four groups. Nothing runs until the page is opened.
- Look-alikes must look nearly the same **and** be taken within a few minutes. Exact copies are proven byte for byte.
- **Nothing is ever selected in advance**, and a favourite is never suggested. One photo is marked "Keep", and "Select extra photos" selects the others.
- Removing always uses the system bin, with the same single confirmation and Undo as everywhere else.
- **Done when:** a test shows that every group always keeps at least one photo when "Select extra photos" is used
- Screenshots are never compared as look-alikes, only as exact copies: pages of text look the same to a hash
- The number on the card counts extra copies and old screenshots, not videos, and appears only after a first look

### Phase 12: Places
- Location is read from photos while the app is on screen, kept on the phone, and named from a bundled GeoNames list.
- Names appear in Photos day headers and Details, and a Places page lists them. No location permission means no names.
- **Done when:** 20,000 photos are named without slowing scrolling, and no network code is involved

### Phase 17: editor and video
- Filters and text join Crop and Adjust. Video gets trim, save a frame, and make smaller. All of them save a copy.
- Filters and text are built. Colours are changed by Adjust, then the filter. Text is measured on the upright photo as
  opened, so it turns and is cropped with the picture, and it keeps its own colour.
- Video (`feature/video`, Media3 Transformer): **built and tested on an emulator; not yet tried on a real phone**
  (HDR, HEVC, 4K60, slow motion, very large files). A trim that starts at the beginning copies the picture as it is.
  A later start is encoded again, so it begins on exactly the frame shown, not on the key frame before it. If the phone
  cannot encode the full size, the result is thrown away and the person is told.
- **Done when:** the original's bytes are identical before and after every edit

### Phase 14: Search
- One box and suggestions; matches place, album, file name, date words, and type. Everything stays on the phone.
- A third tab. Words narrow each other and match the start of a word. Nothing typed is stored (beyond the screen's own
  saved state), logged or sent.
- **Done when:** a search of 20,000 items answers without visible delay

### Phase 19: themes
Decided 2026-12-31. Three themes, each with one fixed look:

| Theme | Look |
|---|---|
| Day | Today's light look, unchanged |
| Tepal | Today's dark look, deep green, unchanged |
| Night | New: near black, with no green background |

- "Phone's setting" stays the default: Day, or Tepal when the phone is dark. Nobody's look changes after the update.
- A saved choice of Light becomes Day, and Dark becomes Tepal.
- A theme button in the Photos header, left of the select button, opens the theme list. Its icon shows the theme in use:
  a sun, a moon or the Tepal flower. The same list stays in Settings.
- The viewer and editor stay dark in every theme: deep green in Day and Tepal, near black in Night.
- Night's colours are in the one theme file, like all the others. Colours Material has no name for are in `TepalPalette`.
- The statistics choice screen uses the darker green in Tepal, as the welcome screen already did, so its small text can be read.
- Android 11 cannot be told the theme before the app opens, so its start screen follows the phone.
- **Done when:** every screen is readable in all three themes, and a test shows that saved Light and Dark choices keep
  their look

### Phase 20: People
Approved 2026-12-31, the first use of AI in Tepal. Photos of the same face are grouped, on the phone only.

- Off until turned on. Google Play downloads the 58 MB face model at that moment, so the app itself stays small.
- The screens: introduction, scanning, naming, all people, one person, "Same person?", hidden people, settings, turning
  off. A card on Search tells people about it, and typing a name finds that person's photos.
- A card on Photos also tells them, from the second visit, once there are 50 photos and all of them are shared. It
  asks once: "Not now" closes it and the Search card, "See how" opens the introduction.
- Joining two different people is the worse mistake, so doubtful pairs are asked about, never joined.
- **State:** built, and tried on an emulator with public test photos, including the download through Google's local test
  mode. Not yet tried: a real phone's speed, a real download from Play, and children's faces.
- **Done when:** names and corrections survive a new scan, turning it off leaves no face data, a library of 20,000
  photos still scrolls smoothly, and groups have been checked by the owner on real family photos

### Phases 21 and 15: the Tools tab and its AI features
Approved and built 2027-01-02. What each does is in [IDEAS.md](IDEAS.md), how it works in [ARCHITECTURE.md](ARCHITECTURE.md).

- **Checked:** unit tests, all device tests on an Android 14 emulator, and each feature by hand on Android 11 or 14,
  the AI ones also in a shrunk release build.
- **Not yet checked:** speed, heat and battery on a real phone; the downloads of the text and description models from
  Play; the album widget on a home screen; TalkBack by ear; text and search quality on the owner's own photos.

## Biggest risks

1. **Losing a photo.** Phase 3 comes before every screen that changes files.
2. **Play rejects broad photo access.** Google allows it for galleries, but it needs a declaration.
3. **Phone differences.** The emulator doesn't show how Samsung, Xiaomi and others handle the bin and SD cards.
4. **Borrowed code changes upstream.** We pin exact versions and own what we copy.
