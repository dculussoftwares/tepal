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

Planned for version 1:

| What | From | Licence | Phase | Note |
|---|---|---|---|---|
| Fast scroller | Lumen Photos, `a01d3ea` | Apache 2.0 | 2 | Carry over its `NOTICE` credit |
| Crop tool | ReFra 5.2.2, `libs/cropper` | Apache 2.0 | 7 | Also credit [Compose-Cropper](https://github.com/SmartToolFactory/Compose-Cropper), **MIT**: ReFra's copy has no notice in its folder |
| Crop gestures | ReFra 5.2.2, `libs/gesture` | Apache 2.0 | 7 | From [Compose-Extended-Gestures](https://github.com/SmartToolFactory/Compose-Extended-Gestures), Apache 2.0 |

Normal Gradle libraries are listed automatically by AboutLibraries.

## Do not use

| Project or model | Why |
|---|---|
| Fossify Gallery, Simple Gallery, LavenderPhotos, FairScan | GPL |
| Apple MobileCLIP weights | [Research only](https://github.com/apple/ml-mobileclip/blob/main/LICENSE_MODELS). PicQuery is MIT code, but uses this model |
| InsightFace | No licence detected by GitHub; check its model terms before considering it |
| Ultralytics YOLO models, offered in ReFra | Believed to be AGPL; check before considering them |
| LibRaw, used in Lumen Photos | LGPL; only needed for raw photos |
