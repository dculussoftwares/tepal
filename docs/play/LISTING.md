# Play Store listing

Draft. A person reviews it and pastes it into Play Console. Every line must be true of the build being submitted.
Play may not promote an app whose title or short description talks about price or promotion ("free", "no ads", "best").

| Field | Limit | Text |
|---|---|---|
| App name | 30 | Tepal: Private Photo Gallery |
| Short description | 80 | Your photos by day, in albums and in a bin you can undo. All on your phone. |
| Category | | Photography |
| Contact | | support@dculus.com |
| Website | | https://dculussoftwares.github.io/tepal/ |
| Privacy policy | | https://dculussoftwares.github.io/tepal/privacy/ |

## Full description (4,000)

Tepal is a calm gallery for the photos and videos already on your phone. It has no account and no server, so your photos are never uploaded.

See your photos
• By day, month or year, with fast scrolling through large libraries
• Zoom into full detail, play videos, and see when a photo was taken and with which camera
• Light and dark theme

Find people (only if you turn it on)
• Tepal can group photos of the same face, and you can name people and search for them
• It all happens on your phone: faces and names are never uploaded

Keep them in order
• Albums for the folders on your phone, and new albums of your own
• Copy or move photos between albums. Each copy is checked before the original goes to the bin
• Mark favourites, share, or select many photos at once by dragging

Change your mind
• Deleted photos go to your phone's bin for 30 days. Undo right away, or restore them later
• Crop, rotate and adjust. Tepal saves a copy, and the original is never changed

Private by design
• No ads, no account, no advertising ID
• Usage statistics and crash reports are off until you turn them on, and never include photos, file names, album names or places
• You can give access to all your photos or only to some

Free and open source under the Apache 2.0 licence. Read the code or report a problem at github.com/dculussoftwares/tepal.

Permissions, and why Tepal asks
• Photos and videos: to show and organise them
• Places in photos: so that a photo keeps its place when you copy or move it, and shows it in the details
• Media management (optional): so that Android does not ask again for every delete or restore
• Internet: only for the statistics and crash reports you agreed to, and to delete their ID when you turn them off
• Running after a restart and in the foreground: only for face groups, to carry on checking photos and to unpack the model Google Play downloads

## Graphics

In `docs/play/graphics/`, made from a release build with pictures drawn for this purpose. Never use the private design files.

| Asset | Size |
|---|---|
| `icon-512.png` | 512 × 512 |
| `feature-1024x500.png` | 1024 × 500, no transparency |
| `1-photos.png` to `6-dark.png` | 1080 × 1920. Play takes 2 to 8 |
