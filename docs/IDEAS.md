# Tepal: ideas for new features

Written 2027-01-02. **Built the same day, not yet released:** ideas 1, 2, 4, 5, 6, 10, 11 and 12, with the Tools tab and
the new looks for Photos, Albums and Search. The others are only ideas. [PLAN.md](PLAN.md) says what still needs checking. Every idea must keep the app's rules: nothing is uploaded, originals never change, and delete always
means the system bin.

| # | Idea | Size | AI model | State |
|---|---|---|---|---|
| 1 | Swipe to clean | Small to medium | No | Built |
| 2 | Ask for a rating | Small | No | Built, as a plain link to the Play page |
| 3 | More languages | Medium | No | Not decided |
| 4 | On this day and home screen widgets | Medium | No | Built |
| 5 | Private share | Small; medium with face blur | Only for face blur | Built, with face blur |
| 6 | Your year (Recap) | Medium | No | Built |
| 7 | Collage | Medium | No | Not decided |
| 8 | Locked photos | Large | No | On hold: phase 13 |
| 9 | Erase | Medium | Yes | Not decided; needs a model test |
| 10 | Text in photos | Medium | Yes | Built |
| 11 | Search by description | Large | Yes | Built |
| 12 | Make clearer | Medium to large | Yes | Built |
| 13 | Sticker | Medium | Yes | Not decided; needs a model test |

## The Tools tab
- The bottom bar becomes Photos, Albums, Search and Tools. Tools holds the new features, so people can find them.
- From top to bottom: Swipe to clean as the large card; Change a photo (Erase, Make clearer, Sticker, Collage); Look back
  (Your year, On this day); More tools (Clean up, Private share, Text in photos).
- Only finished features are shown: no dead buttons and no "coming soon". The tab arrives with Swipe to clean and Clean up.
- Photos gets an "On this day" row. Albums shows People, and Clean up moves from Albums to Tools. Search gets
  suggestions to tap. The viewer gets "Tools for this photo".
- Use plain words on every button.

## 1. Swipe to clean
- Pick a month and see one photo at a time. Swipe left to bin it, right to keep it. Buttons do the same, for TalkBack.
- Nothing is removed while swiping. At the end, one list to check, one confirmation, the system bin and Undo.
- The last page says how many photos were removed and how much space they used. Space is only free once the bin is emptied.
- Stopping halfway loses nothing, and the month can be continued later.
- Builds on: Clean up, bin, undo.

## 2. Ask for a rating
- Asked rarely, after something went well, such as finishing a clean up. Never after an error.
- To decide: Google's in-app review library is not open source, so it needs an exception to the licence rule in
  [REUSE.md](REUSE.md). A plain link to the Play page needs none.

## 3. More languages
- First: Hindi, Tamil, Spanish, Portuguese and Indonesian, for the app and the Play listing.
- Each needs a check by someone who speaks it, above all the words about deleting.
- Search by date and type has to understand the new words too.

## 4. On this day and home screen widgets
- "On this day": photos from the same date in earlier years, in Photos and on a widget.
- A person, album or date can be hidden from memories, because some memories hurt.
- A widget shows photos to anyone who sees the phone, so the person chooses what it may show.

## 5. Private share
- Share a copy without the location, camera details or original file name. The original stays as it is.
- Later: blur faces before sharing. To check: whether this can work without the face model being downloaded.
- Builds on: remove location, save a copy, the share button.

## 6. Your year (Recap)
- A month or year as story cards: number of photos, top places, people and favourites. Made on the phone.
- People appear only if face groups are on, and the person sees every card before sharing it.
- Cards are saved or shared as pictures, with a small "Made with Tepal" that can be turned off.
- Builds on: places, people, favourites.

## 7. Collage
- Two to nine photos in a grid or film strip, in square, portrait and 9:16 story sizes. Always saved as a new picture.
- Builds on: the editor's text and filters.

## 8. Locked photos
- An album opened by fingerprint or screen lock.
- On hold: a mistake here could lose photos for good. It needs use on real phones and a security review first.

## The AI ideas, 9 to 13
For 10, 11 and 12 the measurements are in [ARCHITECTURE.md](ARCHITECTURE.md). The models for 9 and 13 are untested.
- **Before building any:** test quality, speed, memory and size on a mid-range phone, check the licence of the code and of
  the model itself, and add it to [REUSE.md](REUSE.md).
- **Always:** it runs on the phone, a large model is downloaded only after the person agrees, and edits save a copy.

## 9. Erase
- Paint over something small and remove it. Works best on a simple background.
- Candidate: MI-GAN (MIT, about 16 MB).
- Do not call it "Magic Eraser": that is Google's name.

## 10. Text in photos
- **Built** with a 9.7 MB download. Reads English and other Latin letters well, and printed Hindi, Marathi, Nepali, Tamil
  and Telugu fairly. Kannada, Malayalam, Bengali and Gujarati are not read. Finding photos by their words is not built.
- Copy a phone number, bill or address from a photo. Later, find photos by the words in them.
- Candidate: PP-OCRv6 (Apache 2.0, about 23 MB). To check: which Indian languages it reads well.

## 11. Search by description
- **Built** with PE-Core and a download of about 72 MB. Photos only, English only. About half of the descriptions of
  something that is not there still show a photo.
- Type "cat at the window". Sure matches come first, then "Maybe these", because the model can be wrong.
- Asks first: one download of about 170 MB, then photos are checked while the phone charges. Words typed are never sent.
- Candidate: PE-Core-S16-384 (Apache 2.0, English only). It must be converted to run on Android.
- Other choice: SigLIP 2, for more languages. It is larger, about 236 MB, and its model licence needs checking.

## 12. Make clearer
- **Built** with Real-ESRGAN, 2.4 MB, inside the app. For photos up to 2.1 megapixels; faces are sharpened only a little.
  NAFNet did not help with blur, so blur is left as it is.
- Sharpen small or soft photos, with before and after. Faces must not be redrawn: a changed face is not that person.
- Candidates: Real-ESRGAN x4v3 (BSD, 3.5 MB) and NAFNet (MIT, 38 MB).
- Not allowed: GFPGAN and CodeFormer, because of their licences.

## 13. Sticker
- Cut out a pet or person, choose a background and share it. Model not chosen yet.

## Not planned
- Cloud backup and pictures made from words by AI: they do not fit a private gallery that never uploads.
