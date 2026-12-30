# Tepal: reuse rules and register

Tepal is Apache 2.0. This file says what we may borrow and records what we did.

## Rules

| Licence | May we use it? |
|---|---|
| Apache 2.0, MIT, BSD | Yes. Keep the notice and add it to the register |
| CC BY 4.0 (data) | Yes, with visible credit |
| LGPL | Ask first |
| GPL, AGPL | **No.** Copying it would force Tepal to change licence |
| "Research only" or "non-commercial" | **No** |
| No licence found | **No**, until the author gives one |

A permissive licence for Tepal doesn't open up GPL code. It lets others use ours; GPL code still can't come in.

## Each time we borrow code

1. Pin the exact tag or commit.
2. Keep the original copyright and licence notices.
3. Add a line at the top of the file: where it came from and what we changed.
4. Add it to the register below, `NOTICE` and the in-app licences screen.
5. Add our own tests, even if the original had some.
6. For models, check the licence of the **weights**, not just the code.

## Register

In use:

| What | From | Licence | Where | Note |
|---|---|---|---|---|
| Plus Jakarta Sans | Font project | OFL 1.1 | `app/src/main/res/font` | Licence in `docs/licenses/` |
| Pull request checks | `dculussoftwares/lumen` | MIT | `.github/workflows/ci.yml` | Our own project |
| Release workflow | `dculussoftwares/lumen` | MIT | `.github/workflows/release.yml` | Our own project |
| Place names (data) | [GeoNames](https://download.geonames.org/export/dump/), downloaded 2026-12-30: `cities5000`, `cities1000`, `admin1CodesASCII`, `countryInfo` | CC BY 4.0 | `app/src/main/assets/places.bin` | Changed by `tools/places/generate.py`: towns of 5,000 people (1,000 in India), no city districts or vanished places; only name, state, country, position and rough size; Indian names without accent marks. Credit shown on the Places page and the licences screen |

Looked at and not used:

| What | Why |
|---|---|
| ReFra 5.2.2 `libs/cropper` and `libs/gesture` (commit `43facd9`) | About 6,500 lines for a frame that keeps its position in screen pixels (so it cannot be saved), crops the on-screen bitmap and has no accessibility support. The editor has its own crop frame instead; no code was copied |

Normal Gradle libraries are listed automatically by AboutLibraries.

**One exception to the rules above:** Firebase Analytics needs Google Play services libraries that are not open source
(Android Software Development Kit License). They come as ordinary dependencies, none of their code is in this repository,
and they do nothing until the person turns on usage statistics. The licences screen names them. Firebase Crashlytics is
Apache 2.0.

## Do not use

| Project or model | Why |
|---|---|
| Fossify Gallery, Simple Gallery, LavenderPhotos, FairScan | GPL |
| Apple MobileCLIP weights | [Research only](https://github.com/apple/ml-mobileclip/blob/main/LICENSE_MODELS). PicQuery is MIT code, but uses this model |
| InsightFace | No licence detected by GitHub; check its model terms before considering it |
| Ultralytics YOLO models, offered in ReFra | Believed to be AGPL; check before considering them |
| LibRaw, used in Lumen Photos | LGPL; only needed for raw photos |
