# Play Console forms

Draft answers. A person checks them against the build being submitted, fills in the forms and submits them.

## Photo and video permissions

Play allows broad access (`READ_MEDIA_IMAGES`, `READ_MEDIA_VIDEO`) only when it is needed for the app's core purpose.

- **Core purpose:** gallery app.
- **Why the photo picker is not enough:** "Tepal is a gallery. Its main screen shows all photos and videos on the device by day, month and year, and its albums show the device's folders. People browse, organise, move, delete and restore their whole library, which the system photo picker cannot do. People can also give access to selected photos only, and the app then works with those."
- **If a video is asked for:** first start, giving access, scrolling Photos, opening an album, moving a photo, deleting and restoring it.

## Data safety

`docs/ANALYTICS.md` lists every event and what the Firebase SDKs collect. Statistics and crash reports are two separate
choices, both off at first.

| Question | Answer |
|---|---|
| Does the app collect or share user data? | Collects, shares none (Google processes it for us) |
| Is it encrypted in transit? | Yes |
| Can people ask for deletion? | Yes, by writing to support@dculus.com. Turning a choice off also resets the app's ID |
| App interactions | Collected, optional, for analytics |
| Crash logs, diagnostics | Collected, optional, for analytics |
| Device or other IDs (Firebase installation ID, app instance ID) | Collected, optional, for analytics |
| Approximate location (country, from the IP address) | Collected, optional, for analytics |
| Photos and videos, files, precise location | Not collected: they never leave the phone |

## Other declarations

| Form | Answer |
|---|---|
| Ads | None |
| Advertising ID | Not used; the permission is removed |
| App access | Everything works without signing in |
| Content rating | Utility. No user content is shared or published by the app |
| Target audience | 13 and over; not made for children |
| News, health, finance, government | No |
