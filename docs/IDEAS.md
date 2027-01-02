# Tepal: ideas for new features

Written 2027-01-02. **These are ideas, not promises. None is approved or started.** An approved idea becomes a phase in
[PLAN.md](PLAN.md). Every idea must keep the app's rules: nothing is uploaded, originals never change, and delete always
means the system bin.

| # | Idea | Size | Suggested for |
|---|---|---|---|
| 1 | Swipe to clean | Small to medium | 1.1 |
| 2 | Ask for a rating | Small | 1.1 |
| 3 | More languages | Medium | 1.1 |
| 4 | Memories and a home screen widget | Medium | 1.2 |
| 5 | Private share | Small; medium with face blur | 1.2 |
| 6 | Tepal Recap | Medium | 1.3, before December |
| 7 | Collage maker | Medium | Not decided |
| 8 | Locked photos | Large | On hold: phase 13 |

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

## 4. Memories and a home screen widget
- "On this day": photos from the same date in earlier years, in Photos and on a widget.
- A person, album or date can be hidden from memories, because some memories hurt.
- A widget shows photos to anyone who sees the phone, so the person chooses what it may show.

## 5. Private share
- Share a copy without the location, camera details or original file name. The original stays as it is.
- Later: blur faces before sharing. To check: whether this can work without the face model being downloaded.
- Builds on: remove location, save a copy, the share button.

## 6. Tepal Recap
- A month or year as story cards: number of photos, top places, people and favourites. Made on the phone.
- People appear only if face groups are on, and the person sees every card before sharing it.
- Cards are saved or shared as pictures, with a small "Made with Tepal" that can be turned off.
- Builds on: places, people, favourites.

## 7. Collage maker
- Two to nine photos in a grid or film strip, in square, portrait and 9:16 story sizes. Always saved as a new picture.
- Builds on: the editor's text and filters.

## 8. Locked photos
- An album opened by fingerprint or screen lock.
- On hold: a mistake here could lose photos for good. It needs use on real phones and a security review first.

## Not planned
- Cloud backup and pictures made by AI: they do not fit a private gallery that never uploads.
