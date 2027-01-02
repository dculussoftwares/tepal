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
| Website: layout, styles, page components and its workflow | `dculussoftwares/lumen` `site/` | MIT | `site/`, `.github/workflows/web.yml` | Our own project. Each borrowed file says so |
| Sample photos on the website and in the store pictures | [StockSnap](https://stocksnap.io) | CC0 | `site/public/photos`, `site/public/screens`, `docs/play/graphics` | Cropped and made smaller |
| Website photo of pressed flowers | [Merve Bayar on Pexels](https://www.pexels.com/photo/dried-flowers-on-a-book-11001424/) | Pexels licence: free to use and change, but not to sell or offer again as a stock photo | `site/public/photos/pressed-flowers.webp` | Made smaller. Not covered by Tepal's Apache licence |
| Place names (data) | [GeoNames](https://download.geonames.org/export/dump/), downloaded 2026-12-30: `cities5000`, `cities1000`, `admin1CodesASCII`, `countryInfo` | CC BY 4.0 | `app/src/main/assets/places.bin` | Changed by `tools/places/generate.py`: towns of 5,000 people (1,000 in India), no city districts or vanished places; only name, state, country, position and rough size; Indian names without accent marks. Credit shown on the Places page and the licences screen |
| Face model: AuraFace v1, `glintr100.onnx` only | [fal/AuraFace-v1](https://huggingface.co/fal/AuraFace-v1), commit `af6d057`, SHA-256 `a7933ea5…5c60` | Apache 2.0 | `facemodel/src/main/assets/faces/face_print.tflite` | Changed by `tools/faces/convert.py`: LiteRT format, weights in 8 bits. Its makers say it was trained on commercially and publicly available data; they do not name the data |
| Face finder: YuNet `face_detection_yunet_2023mar.onnx` | [OpenCV Zoo](https://github.com/opencv/opencv_zoo/tree/main/models/face_detection_yunet), SHA-256 `8f2383e4…2fa4` | MIT | `facemodel/src/main/assets/faces/face_finder.tflite`, and the same file in `app/src/main/assets/share/` for Private share and Make clearer (a test checks they match) | Changed by `tools/faces/convert.py`: LiteRT format, one output table |
| Text finder: PP-OCRv6 tiny detection | [PaddlePaddle/PP-OCRv6_tiny_det_onnx](https://huggingface.co/PaddlePaddle/PP-OCRv6_tiny_det_onnx), commit `2ba1506c` | Apache 2.0 | `textmodel/src/main/assets/text/text_finder.tflite` | Changed by `tools/text/convert.py`, which has the full commits and checksums: LiteRT format, 16-bit weights. Its makers do not name the training data |
| Text readers: PP-OCRv5 mobile recognition for Latin letters, Devanagari, Tamil and Telugu | PaddlePaddle on Hugging Face: [Latin](https://huggingface.co/PaddlePaddle/latin_PP-OCRv5_mobile_rec_onnx) `89d3a50e`, [Devanagari](https://huggingface.co/PaddlePaddle/devanagari_PP-OCRv5_mobile_rec_onnx) `251aec19`, [Tamil](https://huggingface.co/PaddlePaddle/ta_PP-OCRv5_mobile_rec_onnx) `0db89798`, [Telugu](https://huggingface.co/PaddlePaddle/te_PP-OCRv5_mobile_rec_onnx) `f1197c83` | Apache 2.0 | `textmodel/src/main/assets/text/read_*` | Changed by `tools/text/convert.py`: LiteRT format, 8-bit weights, the lists of letters as plain text. The steps in `core/text` that make boxes and words of the answers are written here, after the settings published with the models |
| Search by description: Perception Encoder PE-Core-S16-384 (Daniel Bolya and others, Meta FAIR, 2025) | [facebook/PE-Core-S16-384](https://huggingface.co/facebook/PE-Core-S16-384), commit `aabf3b9`, SHA-256 `ccc8340a…5ffb`; code read at [perception_models](https://github.com/facebookresearch/perception_models) | Apache 2.0, code and weights (only the PLM models there are for research) | `describemodel/src/main/assets/describe/see.tflite`, `read.tflite` | Changed by `tools/describe/convert.py`: LiteRT format, one file for photos and one for words, weights in 8 bits |
| Word pieces of OpenAI's CLIP, which the model above uses | `merges.txt` from [timm/PE-Core-S-16-384](https://huggingface.co/timm/PE-Core-S-16-384), commit `3249a38`, SHA-256 `9fd691f7…051a`; the same list as in [openai/CLIP](https://github.com/openai/CLIP) | MIT, Copyright (c) 2021 OpenAI | `describemodel/src/main/assets/describe/pieces.txt` | The list without its first line. `core/describe/Pieces.kt` does what CLIP's `simple_tokenizer.py` does, written anew |
| COCO captions (data) | [cocodataset.org](https://cocodataset.org), captions of 2017 | CC BY 4.0 | `describemodel/src/main/assets/describe/limits.bin` | 513 numbers learnt by `tools/describe/measure.py` from the captions of 10,000 photos under open licences. No caption or photo is in the repository or the app |
| Make clearer: Real-ESRGAN `realesr-general-wdn-x4v3.pth` | [xinntao/Real-ESRGAN](https://github.com/xinntao/Real-ESRGAN), release v0.2.5.0, SHA-256 `1641f8c4…9dca`; code read at commit `a4abfb2` | BSD 3-Clause, code and weights | `app/src/main/assets/clearer/clearer.tflite` | Changed by `tools/clearer/convert.py`: LiteRT format, 16-bit floats, twice instead of four times as large, a correction that keeps colours, and a second input for how much to change at each place |

Looked at and not used:

| What | Why |
|---|---|
| ReFra 5.2.2 `libs/cropper` and `libs/gesture` (commit `43facd9`) | About 6,500 lines for a frame that keeps its position in screen pixels (so it cannot be saved), crops the on-screen bitmap and has no accessibility support. The editor has its own crop frame instead; no code was copied |

Normal Gradle libraries are listed automatically by AboutLibraries.

**One exception to the rules above:** Firebase Analytics needs Google Play services libraries that are not open source
(Android Software Development Kit License). They come as ordinary dependencies, none of their code is in this repository,
and they do nothing until the person turns on usage statistics. The licences screen names them. Firebase Crashlytics is
Apache 2.0.

**A second exception, agreed 2026-12-31:** Google's Play Asset Delivery library (Play Core Software Development Kit Terms
of Service, not open source). It downloads models from Google Play when someone turns on face groups or search by
description, or asks for the text in a photo, so that everyone else's app stays small. It is an ordinary dependency and
does nothing before that.

## Do not use

| Project or model | Why |
|---|---|
| Fossify Gallery, Simple Gallery, LavenderPhotos, FairScan | GPL |
| Apple MobileCLIP weights | [Research only](https://github.com/apple/ml-mobileclip/blob/main/LICENSE_MODELS). PicQuery is MIT code, but uses this model |
| InsightFace models (buffalo, antelope) | Non-commercial research only |
| OpenCV Zoo SFace | Labelled Apache 2.0, but nobody will say what it was trained on; the [question](https://github.com/opencv/opencv_zoo/issues/313) has had no answer from a maintainer |
| InsightFace code | No licence detected by GitHub; check its model terms before considering it |
| GFPGAN, CodeFormer | They draw new faces, and CodeFormer is for non-commercial use only |
| NAFNet (GoPro, width 32), for blur | MIT, so allowed, but measured worse than leaving the photo alone for most blur, it damaged some sharp photos, and it is 68 MB |
| Ultralytics YOLO models, offered in ReFra | Believed to be AGPL; check before considering them |
| LibRaw, used in Lumen Photos | LGPL; only needed for raw photos |
