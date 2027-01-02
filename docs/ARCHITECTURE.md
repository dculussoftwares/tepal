# Tepal: architecture

Shared decisions, so separate parts can be built at the same time. Change this file before changing a contract.

## Layers

- `core/media`: reads MediaStore, photo access, and the only code that changes files
- `core/data`: Room (move journal, empty albums, dates read from files) and DataStore (settings)
- `core/ui`: theme tokens and shared components
- `feature/*`: one package per feature, each with its screen, view model and route. Features never import each other;
  they meet only in the app's navigation graph.

Each feature has its own strings file, `strings_<feature>.xml`, and exposes one `NavGraphBuilder` function.

## Themes

- `ThemeChoice` is what the person picked and is saved by name. `TepalLook` (Day, Night, Tepal) is what is drawn.
- Colours come from `MaterialTheme.colorScheme` or `LocalTepalPalette`. Use `TepalColors` directly in a screen only for
  a colour that is the same in every look.
- The viewer is wrapped in `TepalMediaTheme`, which is dark in every look. Its sheets follow the chosen theme.
- A new colour pair goes into `ContrastTest`, which checks every look.

## Reading

- `MediaItem` is a small immutable value: id, URI, name, type, folder, storage volume, dates, size, dimensions, length,
  favourite, and bin expiry. No bitmaps.
- `MediaRepository` exposes the library, albums and bin as flows. One query off the main thread, held in memory.
  A `ContentObserver`, a change of access and returning to the app all refresh it, with bursts merged.
- `PhotoAccess` is `All`, `Partial` or `None`. It is re-read every time the app returns to the front.
- An item can vanish at any time. Every screen must handle that without crashing.

Android ignores an EXIF date without a time zone when it is more than a day from the file's modified date. For photos
with no `DATE_TAKEN`, the date is read from the file while the app is visible, cached in Room by id and modified time,
and merged into `takenAtMillis`. Nothing is written to MediaStore or the file.

## Changing files

- Only `core/media` may insert, update or delete. Features ask for an operation and show its result.
- Bin, restore, favourite and permanent delete use MediaStore requests, at most 2,000 items each. The screen launches the
  system request. A refused request changes nothing and is not an error.
- Permanent delete is accepted only for items already in the bin.
- **One exception to "never delete directly":** we may remove a file Tepal itself created that is still `IS_PENDING`,
  meaning an unfinished copy that was never visible.
- **Copy:** check free space, insert as pending, copy, flush, compare byte count and SHA-256 with the source, check it
  opens, then publish. Keep the name, date taken and favourite where Android allows it.
- **Location:** with `ACCESS_MEDIA_LOCATION`, read the original bytes. Without it, Android hides the location, and on
  Android 11 that can also damage the file in a way no check of the copy can find. So a move always needs the permission,
  and a copy needs it before Android 14 (`needsLocationAccess`). On Android 14 and later a copy without it is allowed: say
  that the location is left out.
- **Move:** copy and verify, record it in the journal, then ask to bin the original. If that is refused or fails, both
  files stay and the person is told. The bin request for a move comes only from `originalsToBinRequests`, which checks
  each copy and original again just before asking.
- **New videos** (trim, make smaller) and saved frames are written to `cache/video`, checked there (opens, length,
  size, sound), and only then saved through `saveCopy`. The cache is emptied after every try and at app start.
- **Journal:** each step is written to Room before it happens. On start, unfinished pending copies are removed and
  finished copies are reported. Recovery never touches an original.
- Work runs in an application-wide scope, not a screen's, with progress and cancel. No foreground service in version 1.

## Remembered facts about photos

`photo_date`, `photo_print` (looks) and `photo_spot` (location) are caches keyed by MediaStore id and modified time. A row
with nulls means "read, nothing there". They are filled off the main thread, in batches, only while needed and the app is
on screen, and can be deleted at any time without losing anything. None of it leaves the phone or enters statistics.

## Places

- `core/places` names points from `assets/places.bin` (made by `tools/places/generate.py`, see [REUSE.md](REUSE.md)). No
  network, statistics or logs: a test reads the sources to keep it so.
- `core/media/SpotFiller` fills `photo_spot` from photos and videos. Only with `ACCESS_MEDIA_LOCATION` and only from the
  untouched original: a blanked file must never be stored as having no location.
- Features read `PlaceRepository`, the one interface (search is meant to use it too):
  - `index: StateFlow<PlaceIndex>`: `names` maps item id to `PlaceName`, `places` lists each place with its items
    (newest first), `ready` is false until the library has been read. Empty without the permission.
  - `PlaceName`: `label` as shown ("Munnar, Kerala"), and `place` with `town`, `region`, `country` and `countryCode` to
    match against. `place.id` is stable only for one version of the list, so never store it.
  - `nameAt(coordinates)`: for a file that is not in the index yet.
- A point gets the nearest town within 40 km, a larger one being preferred when nearly as close. Further out it gets no
  name. Near a border the nearest town can be on the other side of it.
- "The person's own country" (state shown, not country) is the language setting's region or the SIM's country.

## People (face groups)

- Off until the person turns it on. Nothing is read, downloaded or stored before that. Photos only, not videos.
- `core/faces` does everything. Like `core/places` it has no network, statistics or useful logs, and a test reads the
  sources to keep it so. The one exception is `PlayFaceModels`, which asks Google Play for the model pack and sends
  nothing about photos.
- **Models:** `face_finder.tflite` (YuNet) and `face_print.tflite` (AuraFace) in the on-demand asset pack `:facemodel`,
  run by LiteRT. Debug builds, and a release built with `-PbundleFaceModel=true`, carry them as ordinary assets. The app
  looks for the asset first, then the pack. `tools/faces/convert.py` makes the files.
- **Numbers, measured on 2,200 LFW pairs:** two faces above 0.30 cosine similarity were never different people; below
  0.25 same-person pairs start to be rare. LFW is mostly adults, so for children the app must join carefully and ask.
- **Facts and decisions are kept apart.** What the models found can be thrown away and read again. Names, joins, "not this
  person", "not the same person", hidden people and main photos are the person's own and must survive a new scan, a
  changed photo, an app update and a photo that is away for a while.
- Rows are removed only when the item is gone from both library and bin, access is `All`, and its volume is mounted.
  MediaStore is asked about those ids once more just before.
  With partial access a missing photo means nothing.
- A photo in the bin keeps its faces but is not shown.
- **When it runs:** in WorkManager while charging (or any time with a healthy battery, if the person allows that), and
  while the app is open: always on the scanning page, on other pages under the same charger and battery rules. Never
  two at once (background work that finds the app checking ends and is asked for again), never on the main thread, and
  it stops between two photos.
- **Reading a photo** (`FaceReader`): the finder sees the whole photo at 640 pixels. If that shows small faces, it looks
  again in four or more overlapping tiles; if it shows nothing, once more from further back, for a face that fills the
  picture. Faces with few pixels are cut from the file again at a larger size. A file that will not open is remembered in
  memory only.
- **Good and poor faces:** the length of the raw print says best how well a face can be seen (0.60 correlation with how
  alike photos of one person come out; sharpness and size said almost nothing). Poor faces never start a group.
- **Grouping** (`Grouping`, plain Kotlin): a new face is compared with up to 32 faces of each person and with all faces
  nobody has yet. It joins when the best likeness is 0.57, the best three average 0.53, nobody else is within 0.07, and
  its average likeness to all of them is at most 0.10 below what they have among themselves. Without that last rule one
  photo that could be either of two sisters let all the others in. A group's own average counts as 0.66 until enough
  faces show otherwise, and never as more. Two loose faces start a group at 0.60. Two groups become one when their best
  likenesses average 0.60 and all of them at most 0.08 below the looser group's own average, but never when both are
  named, when one is hidden, when the person said no, or when a photo shows both. From 0.40 up they are asked about.
- In a batch the surest step comes first, whatever order the photos came in. A face nobody was sure about is tried again
  when a similar face turns up, and during a run when a group it nearly fitted has grown by a quarter.
- **Measured** with that code on LFW. The numbers were set with one half of the names and are given for the other half,
  which has the most alike pair of all, two well-known sisters. (Looking at how those two were still joined
  gave the idea of the 0.66 above, so their rows are not quite blind.) "Mixed" means two people with two or more photos each
  in one group. The rules before were set on all of LFW. 4,000 random orders and batch sizes of each kind of library:

  | Library | Mixed, rules before | Mixed now |
  |---|---|---|
  | The sisters and four others, 14 photos each | 605 | 0 |
  | The sisters and 2 to 8 others, 5 to 40 photos each | 2,327 | 9 (0 in batches of 50, 25 one photo at a time) |
  | One of the 30 most alike pairs and 2 to 8 others | 78 | 0 |
  | A pair made as alike as sisters and 2 to 8 others | 218 | 4 |

  The price is more groups for one person. In these libraries the largest group holds about 70% of a person's photos
  (86% before), 5% of people have several groups (1% before; all but a few of them are asked about), and 10% of those with
  five or more photos have none (5% before). All 13,233 photos in two orders: precision 0.9994 and 0.9995 (0.9989 before),
  recall 0.78 and 0.84 (0.95 and 0.96), no mixed group (2), 42 and 32 pairs to ask about, 36 and 27 of them rightly
  (16 and 14, 9 and 8). On the held-out half alone recall is 0.72 and 0.69 (0.96 and 0.95).
- **Undo** (`FaceStore.Change`) keeps the small tables from before and after a change, and turns back what the change did
  and what became of taken out faces since. Later photos, names and answers stay.
- **Decisions survive** because a face row is replaced, not deleted: when a photo is read again, the new face takes over
  the person of the old one in the same place, or in a changed photo of the one that looks the same. After new models
  (`FaceStore.MODEL`) every photo is read again this way. A copy or a moved file is known by its print, and
  "not this person" is handed on to it; so a photo that is gone keeps its rows while an unread one has the same size.
- LiteRT 2.5.0 runs XNNPACK on one thread whatever it is told. The print model therefore runs without it.
- Turning it off deletes every row, the model pack and the pending work, after one confirmation. `secure_delete` is on.
- Face pictures are cut from the photo when shown and held only in the memory cache.
- Features use `FaceRepository` and nothing else from `core/faces`, except `FaceImage` in `core/ui` to draw a face.
- The viewer gets person ids (`ViewerSource.People`) and shows the photos that have all of them.
- The People screens are not counted by `TrackScreens`, and `feature/people` does not use `core/stats`.
- Never logged, counted or sent: names, number of people, that somebody was found, or that the feature is on.

## Search

- `core/search` is the engine: `SearchIndex` is one reading of the library, `PlaceRepository.index` and the named,
  not hidden people of `FaceRepository.index` made ready to search, built off the main thread only while
  `SearchRepository.index` is collected, and held in memory only. It never waits for faces.
- The viewer gets the words (`ViewerSource.Search`), not the ids, and searches again, so it survives the app being
  killed. The words are never stored elsewhere, logged or counted.
- Photos found by description open with `ViewerSource.Described`, which carries the ids in the order shown (at most 400).
  Searching again could give other photos, because more are checked all the time.
- What is sure comes first: places, albums, people, dates and types. `SearchRepository.mayDescribe` says whether words
  are worth describing at all; "last week" or a person's name alone are not.
- Search finds everything the app may see, whatever the WhatsApp-in-Photos setting says.
- Month and weekday names are the phone language's and English. "today", "yesterday", "last week" and the type words
  are English, like the rest of the app. "Last week" is the calendar week before this one.

## Search by description

- `core/describe` does everything, photos only. Off until turned on, no network, statistics or useful logs, not even that
  it is on; `DescribeStaysHereTest` reads the sources to keep it so. The words are never stored by it.
- **Model:** PE-Core-S16-384 by Meta (Apache 2.0, English) in the on-demand pack `:describemodel`: `see.tflite` turns a
  photo into 512 numbers, `read.tflite` does the same with words, and alike numbers mean alike content. `pieces.txt` cuts
  words up, `limits.bin` sets the limits. 90 MB on the phone, about 72 MB to download. `tools/describe/convert.py` makes
  the files, `measure.py` the limits and the numbers below. `-PbundleFaceModel=true` puts this pack in an APK too.
- `photo_meaning` keeps 512 bytes a photo, about 10 MB for 20,000. Its rows follow the same rules as faces: read again
  when the file changed, removed only when the photo is really gone, and a file that will not open is not tried forever.
- **One at a time:** `core/models/ScanTurn`. Face groups run in `first {}`; describing runs in `after {}` and gives way
  between two photos. Anything new that goes through all photos with a model must take its turn there.
- **Limits:** likeness scores are small and differ with the words, so a fixed limit does not work. `Limits` foretells from
  the words what a fitting photo is likely to score, and `Table.find` also compares with the best photo found. The
  constants in `Meanings.kt` and `measure.py` must stay the same.
- The example words on the Search page never concern people's looks, origin, religion, health or nudity, and are shown only
  when they find something.
- **Measured** on 5,000 COCO val2017 photos with 25,000 captions, on a Mac:

  | | Original | As shipped (8 bits) |
  |---|---|---|
  | Right photo first, in the first 5, in the first 10 | 41.4, 67.7, 77.2% | 41.2, 67.4, 77.2% |
  | Likeness to the original, photos | | mean 0.994, lowest 0.967 |
  | Likeness to the original, captions | | mean 0.995, lowest 0.956 |

  | Limits | Best that fit | Maybes that fit | A best match although nothing fits |
  |---|---|---|---|
  | 80 things ("cat") | 99% | 85% | 12% of searches |
  | 22 descriptions ("cat at the window") | 95% | 73% | 45%, usually 1 photo |
  | Nonsense words | | | 12% |

  The limits were learnt from 10,000 train2017 photos. With the test words kept out of the learning the first two rows are
  99, 80, 21% and 93, 66, 55%. The constants were chosen while looking at these same test searches, so expect a little less
  on other photos. Whether a photo fits was read from COCO's captions and marked things.
- **Speed:** a photo took 173 ms and words 8 ms on an emulator on that Mac, and comparing 20,000 photos 3 ms on the Mac
  itself. Not measured on a real phone. LiteRT must keep XNNPACK: without it a photo takes over a second. 346 photos read
  on the emulator were 0.993 alike (lowest 0.978) to the unshrunk model on the Mac.

## Tools

- The Tools tab (`feature/tools`) only lays out what the app's navigation hands it in `Tools`: one large card, picture
  cards, "Look back" cards and `ToolRow` lines. Each belongs to its own feature. What is not built is left out.
- `PickPhotosRoute` chooses photos for a tool opened from the tab. An open photo offers the same tools through
  `PhotoTool`, under "Tools for this photo" in the viewer's More sheet.
- **Model packs** (`core/models`): `ModelPack` is a set of model files that Google Play downloads after the person agreed.
  Debug builds carry them as ordinary assets. Face groups have an older version of the same, `PlayFaceModels`.
- Every AI feature runs on the phone, has no network, statistics or useful logs of its own, and a test that reads its
  sources to keep it so. What is counted is at most that a tool was used, never on what or with what result.
- `swipe_choice` and `photo_meaning` are tables of version 5. The first holds only notes about what to keep or bin; the
  second can be thrown away and read again, and is emptied when search by description is turned off.

## Swipe to clean

- Deciding only writes a row in `swipe_choice` (id, keep or bin, when, storage volume). Nothing is touched until the list
  at the end is confirmed with its button.
- A row whose item is gone is ignored. It is removed only with access to all photos, a library and bin that have been
  still for a moment, and its volume mounted. A "bin" row is also removed once its item is in the bin.
- The app asks for a rating at most once, with a plain link to the Play page; see `feature/swipe/Rating.kt`.

## Private share

- `feature/privateshare` writes clean copies into `cache/share/private/`. `ShareProvider` can give other apps only what is in `cache/share/`.
  Nothing is added to the library. Copies are deleted when the next share starts, and at app start once an hour old,
  because the app that got them may still be reading.
- A copy is decoded and written anew; only the details the person chose to keep are put back, from a list of tags. It is
  read back before sharing. A photo that fails is left out and named; the original is never used in its place. The file
  itself is shared only when every switch that removes something is off and Android lets Tepal read the place.
- Videos, moving pictures and RAW are left out. HDR gain maps are dropped.
- Face blur uses `core/faces` `openFaceFinder`: only the finder, built into the app at `assets/share/`. It does not
  touch face groups.

## On this day and widgets

- `core/memories` works out the memories. `MemoriesRepository` is the only place that applies what was hidden, so the
  row on Photos, the story, the card on Tools and the "On this day" widget always agree. Anything else that shows
  memories must take them from there.
- A hidden place or person also keeps the ids it covered then, so it stays hidden without location access or face
  groups. Hidden things are in a DataStore file of their own; if it cannot be read, no memory is shown.
- The album widget shows the album the person chose, and does not follow what was hidden from On this day.
- The widgets are plain `RemoteViews` (Glance cannot use the app's font). A phone without a widget must not start
  WorkManager for them or read anything for them.
- A widget asks for a page through `OpenRequests`, which the app's navigation takes.
- No network, statistics (beyond the screen being opened) or logs: a test reads the sources to keep it so.

## Text in photos

- **Where** (`core/text`, `feature/phototext`): `TextInPhotos.read` reads one photo when somebody asks, one at a
  time, and lets the models go afterwards. Nothing is stored. The pack is `:textmodel`, 9.7 MB: one finder and a reader
  each for Latin letters, Devanagari, Tamil and Telugu. Kannada, Malayalam, Bengali and Gujarati are not read.
  - Steps: look at the whole photo, and closer in overlapping squares when the letters are small; read each line with the
    reader that is surest; leave out what is below 0.8; put the lines in rows. A paper on its side or upside down is fine.
  - Only the Telugu reader knows the sign ₹; the others drop it or make ₹80 into 780. So lines with a number and no
    sign are read by it too, and only amounts that agree are changed.
  - Measured with test pictures, wrong letters in 100: 11 openly licensed photos in English 1.5 (the same on the Mac and
    the emulator); 51 scanned blocks of print in each language: English 0.8, Hindi 22 (median 6), Marathi 17 (5.5),
    Nepali 7, Tamil 14 (7), Telugu 13 (9). Painted shop signs in Hindi and Telugu: only a third to a half of the words.
  - Emulator with four cores: 0.3 to 6 seconds a photo, and up to about 350 MB more memory while it reads. Not measured
    on a phone yet.

## Make clearer

- `core/clearer` makes a photo twice as wide and high with Real-ESRGAN (`assets/clearer/clearer.tflite`, 2.4 MB, made by
  `tools/clearer/convert.py`). `feature/clearer` shows one part before and after, and saves a copy. Features use `Clearer`
  and nothing else from `core/clearer`. No network, statistics or logs: a test reads the sources to keep it so.
- **Faces** are found with `openFaceFinder`, in a picture of twice the size so that small ones are seen. The model is used
  at 0.8 (the rest is plain enlarging), but only 0.3 on faces up to 56 pixels, rising to 0.65 at 96. If the finder does
  not run, 0.3 everywhere. At 0.8 it invents eyebrows and noses on small faces, so never raise this without measuring.
- **Tiles** of 192 pixels; 16 on each side are thrown away and 8 fade into the next. LiteRT runs without XNNPACK here,
  because XNNPACK stays on one thread: one model with half the cores (at most 4) instead of several models.
- One at a time. It can be cancelled between tiles, rests 0.5 s per tile on a warm phone and waits on a hot one.
- Saving follows the editor: a private snapshot of the original, a new file through `MediaChanges.saveCopy`, date and
  place copied. Colour space and, from Android 14, the HDR gain map are kept. Moving pictures, raw photos and pictures
  with see-through parts are refused. Photos over 2.1 megapixels are told that they are already large.
- **Measured** on a Mac with the original network, on 31 free photos from Wikimedia Commons: made half as large, saved as
  JPEG 75, enlarged again and compared with the real photo. Plain enlarging: PSNR 29.3 dB, LPIPS 0.31. The model at 0.8:
  29.1 dB, 0.18 (lower is closer to what people see). So it looks sharper, but is not closer pixel by pixel. The
  converted file is at least 62.6 dB from the original network; 8-bit weights were faster, but left seams.
- **Who is it still?** 71 faces, the face model's likeness to the same face in the real photo, against plain enlarging:
  at 0.3 between 0.005 and 0.021 better on average (worst face 0.08 worse), at 0.8 up to 0.03 worse (worst 0.21).
- **Is it worth it?** 20 photos seen at 1440 pixels: LPIPS 0.44 to 0.27 when the photo was 480 pixels long, 0.16 to 0.14
  at 960, and worse than leaving it alone from 1280. At 1:1 on a large screen or in print larger ones still gain.
- **Blur** is not offered. NAFNet (GoPro) was worse than leaving the photo alone for lack of focus and light shake,
  helped only a little with strong shake, and damaged some sharp photos.
- **Times:** on an Android 14 emulator with 4 cores on a busy Mac, 0.6 s per tile: a 640 x 800 photo in 19 s, 1600 x 1200
  in 61 s, with about 340 MB for the whole app. Not measured on a phone. The app times the preview and tells how long
  the whole photo may take.

## Delete and undo

- A screen may hand `SelectionScaffold` a `beforeDelete` check that holds items back just before Android is asked.
  Clean up uses it to read copies again.

- Without media management access, Android's own confirmation is the only one shown.
- With it, we show our confirmation sheet (screen 08), because Android shows none.
- Swipe to clean is the exception: its list, with "Move N to the bin", is our confirmation, so there is no sheet.

## Testing

- File rules sit behind a small gateway interface, so tests can fail any single step.
- Unit tests use a fake gateway; device tests repeat the main cases against the real MediaStore, using only files the test
  created itself.

## Sharing files made by Tepal

- The one `FileProvider` (`${applicationId}.share`) reads only `cache/share/` (`res/xml/share_paths.xml`). It is not
  exported; the chooser gets read access to the files in that one share.
- Each feature writes to a folder of its own under it (`cache/share/recap/`), removes its old files there at app start
  and when a new share begins, and writes files without location or camera details.
