# Play Console forms

Draft answers. A person checks them against the build being submitted, fills in the forms and submits them.

## Photo and video permissions

Play allows broad access (`READ_MEDIA_IMAGES`, `READ_MEDIA_VIDEO`) only when it is needed for the app's core purpose.

- **Core purpose:** gallery app.
- **Why the photo picker is not enough:** "Tepal is a gallery. Its main screen shows all photos and videos on the device by day, month and year, and its albums show the device's folders. People browse, organise, move, delete and restore their whole library, which the system photo picker cannot do. People can also give access to selected photos only, and the app then works with those."
- **If a video is asked for:** first start, giving access, scrolling Photos, opening an album, moving a photo, deleting and restoring it.

## Data safety

`docs/ANALYTICS.md` lists every event and what the Firebase SDKs collect. Statistics and crash reports are two separate
choices. Tepal asks once, with both switches on, and nothing is sent until the person has answered.

| Question | Answer |
|---|---|
| Does the app collect or share user data? | Collects, shares none (Google processes it for us; OpenPanel is our own server) |
| Is it encrypted in transit? | Yes |
| Can people ask for deletion? | Yes, by writing to support@dculus.com. Turning a choice off also resets the app's ID |
| App interactions | Collected, optional, for analytics |
| Crash logs, diagnostics | Collected, optional, for analytics |
| Device or other IDs (Firebase installation ID, app instance ID) | Collected, optional, for analytics |
| Approximate location (country and city, from the IP address) | Collected, optional, for analytics |
| Photos and videos, files, precise location | Not collected: they never leave the phone |
| What photos show (search by description), text in photos | Not collected: worked out on the phone and never uploaded. Search by description keeps numbers for each photo on the phone until it is turned off; text is not kept |
| Face data and people's names (face groups) | Not collected: worked out and kept only on the phone, never uploaded or backed up, deleted when face groups are turned off. Data processed only on the device does not count as collected |

## Face groups

New since version 1. Optional, off until the person turns it on, and all on the phone. Google Play downloads the model
file (the on-demand asset pack `facemodel`), so nothing about photos is sent to get it. Before submitting, check Play's
current user data policy on biometric data, and that the privacy policy on the site has the face groups section.

## Foreground service permissions

The bundle asks for `FOREGROUND_SERVICE` and `FOREGROUND_SERVICE_DATA_SYNC`. They come from Google's Play Asset Delivery
library, which uses a data sync service to unpack a downloaded asset pack. Play Console asks for a declaration under
App content, Foreground service permissions.

| Question | Draft answer |
|---|---|
| Type | Data sync |
| What it is used for | Google's Play Asset Delivery library unpacks the model files that the person asked for by turning on face groups or search by description, or by reading the text in a photo |
| What happens if the system defers or stops it | The feature waits until the model is ready. No photo is changed or lost |
| Video, if asked for | Albums, People, turn on face groups, then the download and unpacking |

`RECEIVE_BOOT_COMPLETED` (WorkManager, so that checking photos carries on after a restart) needs no declaration.

## Other declarations

| Form | Answer |
|---|---|
| Ads | None |
| Advertising ID | Not used; the permission is removed |
| App access | Everything works without signing in |
| Content rating | Utility. No user content is shared or published by the app |
| Target audience | 13 and over; not made for children |
| News, health, finance, government | No |
