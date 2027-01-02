# Usage statistics and crash reports

What Tepal sends, when, and how to stop it. The code is in `core/stats`, the only package that may import Firebase.

## The two choices

"Usage statistics" (Firebase Analytics and our own OpenPanel) and "Crash reports" (Firebase Crashlytics) are separate. Both switches start on in the
question, which is asked once, after the welcome screen. Nothing is sent until the person taps "Save choices", and
"Not now" refuses both.

Before anyone agrees, Firebase is not initialised: the manifest removes its automatic start, so there is no
installation ID, no file and no network request. **Debug builds never send anything**, whatever was chosen.

## Events

Every parameter is a Kotlin enum (`StatsEvent.kt`), so free text cannot be passed.

| Event | Parameter | Values |
|---|---|---|
| `screen_opened` | `screen` | `photos`, `albums`, `all_albums`, `album`, `add_photos`, `copy_move`, `viewer`, `details`, `editor`, `bin`, `settings`, `clean_up`, `places`, `search`, `video_editor`, `tools`, `swipe`, `on_this_day`, `recap`, `private_share`, `photo_text`, `clearer` |
| `feature_used` | `feature` | `copy`, `move`, `new_album`, `edit_saved`, `favourite`, `share`, `delete`, `restore`, `rename`, `remove_location`, `video_trimmed`, `video_made_smaller`, `frame_saved`, `swipe_cleaned`, `private_shared`, `recap_shared`, `text_copied`, `made_clearer` |
| `feature_used` | `count` | `1`, `2-9`, `10-99`, `100-999`, `1000+` |
| `error_seen` | `error` | `no_space`, `no_memory`, `storage_removed`, `source_missing`, `source_changed`, `unreadable`, `could_not_write`, `not_verified`, `location_hidden`, `could_not_bin`, `folder_not_allowed`, `already_there`, `interrupted`, `name_taken`, `other` |
| `error_seen` | `count` | as above |

## OpenPanel

With usage statistics on, the events above also go to our self-hosted OpenPanel (`OpenPanel.kt`), project `tepal`,
through `https://tepal.dculus.com/_e/track` (a Worker in `dculus-infra` forwards to `analytics.dculus.com`). It uses the
website's client ID. Each event adds only `platform`, the app version and the time; the user agent gives the app and
Android version. No ID is made or sent. OpenPanel works out country, region and city from the IP address, and a daily
device code from the IP address and user agent. Nothing is queued on the phone: offline events are lost, and switching
off drops what is waiting. No deletion limit yet: add `tepal` to `retention.sh` in `dculus-infra`, then state it in the privacy page.

## What the SDKs collect by themselves

**Usage statistics**, with that choice on:

- Events: `first_open`, `session_start`, `user_engagement`, `app_update`, `os_update`, `app_remove`,
  `app_clear_data`, `app_exception` (that a crash happened, not what it was).
- With each upload: a random app instance ID, the Firebase installation ID, app and SDK version, device model, Android
  version, language, time zone offset, session number and time in the app.
- Google works out the country, and roughly the region, from the IP address.

**Crash reports**, with that choice on:

- The class names of the exception and its causes, and the stack trace of every thread. **No messages**: they can hold
  paths, file names and URIs, so `CrashSanitizer.kt` replaces each with its class name before Crashlytics sees it. In the
  console the type reads `StrippedThrowable`, and the message is the real class.
- Device model and maker, processor type and core count, total and used memory and storage, battery level, orientation,
  whether it looks rooted or is an emulator, app and Android version, and the time.
- A random Crashlytics installation UUID, a session ID, and the Firebase installation ID.
- With usage statistics also on: the events above, as the trail that led to the crash.
- Small "session started" records from Firebase Sessions, used for crash-free rates.
- **ANRs** (the app stopped responding): Android's own thread dump, with stack traces, thread names, lock and memory
  statistics, the package name and paths of loaded code. It holds no exception messages.
- **Native crashes** are not collected: the Crashlytics NDK library is not included.

Tepal sets no user ID, custom keys or logs, and records no non-fatal exceptions.

**Never sent:** photos, videos, file names, album names, folders, paths, URIs, places in photos, camera details, search
text, exact counts or sizes of the library, the advertising ID. The advertising ID permission is removed, ad storage, ad
user data and ad personalisation are always denied, and Android ID (SSAID) collection and automatic screen reporting are
off.

Uploads go to Google over HTTPS. On phones with Google Play services, Analytics hands its events to Play services, which
uploads them on the app's behalf.

## How long it is kept

| Data | Kept |
|---|---|
| Crash reports and their identifiers | 90 days |
| Analytics data tied to an installation | 2 or 14 months, as set in the Analytics property |
| Analytics totals | Longer; not tied to an installation |
| Firebase installation ID | Until deleted; gone from Google's systems within 180 days of the deletion request |

## Face groups

Face groups add nothing here. No screen of theirs is counted, no event says that they are on or used, and no name, face,
number of people or photo is ever sent (`ScreenStats.kt`, checked by `PeopleStatsTest`). Faces and names are worked out
and kept on the phone, are in no backup, and are deleted when face groups are turned off.

## Switching off

Change either choice in Settings. At once:

- nothing more of that kind is logged or reported;
- usage statistics: unsent events are dropped and the analytics ID is reset;
- crash reports: unsent reports and queued uploads are deleted, and crashes go to Android alone;
- the Firebase installation is deleted. That needs one request to Google. Offline, it is tried at every start until it
  succeeds.

Uninstalling Tepal removes everything on the phone.

## Settings that must stay as they are

In the Firebase and Analytics consoles:

- Data retention: 2 or 14 months, never more (the privacy policy says at most 14).
- Google signals, advertising features, granular location and device data for ads, and links to ad products: off.
- Data sharing with Google products and services: off.
- Crashlytics heap dump collection: off.

In the build: Firebase stays on BoM 34. From Crashlytics 21.1 (BoM 35), switching on heap dump collection in the console
makes Android 17 phones upload copies of the app's memory, which would hold pictures, file names and paths. No setting in
the app turns that off. Do not update past 34 without first finding a way to.

The R8 mapping file is uploaded only by the release workflow (`-PuploadCrashlyticsMapping=true`).

## Play Data safety form

"Does your app collect or share any of the required user data types?" Yes. All of it is optional (the person chooses),
encrypted in transit, and can be deleted on request (support@dculus.com), except OpenPanel events, which carry no ID. Google processes it for us as a service
provider, so none of it counts as shared.

| Data type | Collected | Shared | Optional | Purposes | From |
|---|---|---|---|---|---|
| Location: approximate location | Yes | No | Yes | Analytics | Country and city from the IP address |
| App activity: app interactions | Yes | No | Yes | Analytics | Events, sessions |
| App info and performance: crash logs | Yes | No | Yes | Analytics | Crashlytics |
| App info and performance: diagnostics | Yes | No | Yes | Analytics | ANRs, device state |
| Device or other IDs | Yes | No | Yes | Analytics | App instance, installation and Crashlytics IDs |
| Photos and videos, Files and docs | No | No | | | Never leave the phone |
| Precise location | No | No | | | |
| Face data and people's names | No | No | | | Processed and kept on the phone only |

Not processed ephemerally. Check the form against Google's current guidance for Firebase when filling it in.
