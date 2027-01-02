# Releasing Tepal

1. Update `whatsnew/whatsnew-en-US` (500 characters at most) and merge it to `main`.
2. Tag a commit on `main`: `git tag v1.0.0-rc2 && git push origin v1.0.0-rc2`.
3. The `release` workflow tests, builds and signs the app, and puts the bundle on a GitHub Release.
4. When Play upload is on, it also creates a draft on Play's internal track. Everything after that is done by a person in
   Play Console. If Play refuses because other changes there wait for review, the workflow uploads again without
   sending anything for review; send it from Publishing overview.

`v1.2.3-rc4` becomes version code 1020304, and `v1.2.3` becomes 1020399 (`ci/version.sh`).

Now and then, and after big changes to the start or to Photos, record the baseline profile again, so that Android compiles
the right code when the app is installed: `./gradlew :app:generateReleaseBaselineProfile`, with one emulator with Android
13 or later that has a few hundred photos. It takes about a quarter of an hour. Commit what changes in
`app/src/release/generated`.

## Set up once

**Signing (done).** The upload key and its passwords are kept outside the repository. The GitHub environment `release`,
which only `v*` tags may use, holds them as secrets:

| Secret | Value |
|---|---|
| `SIGNING_KEY` | The key file, as base64 |
| `SIGNING_KEY_ALIAS` | `upload` |
| `SIGNING_STORE_PASSWORD`, `SIGNING_KEY_PASSWORD` | The passwords |

**Google Cloud (done).** The project `tepal-gallery-e42e` holds Firebase and the account that uploads to Play. That
account has no key: only this repository's `release` environment can use it, through Workload Identity Federation. The
repository variables `GCP_WIF_PROVIDER` and `GCP_PLAY_SA` name them.

**Play (a person does this).** Play only accepts automatic uploads after the first bundle has been uploaded by hand.

1. Create the app in Play Console with Play App Signing, and upload the first bundle from the GitHub Release.
2. Add the certificate of Play's own app signing key to the restrictions of the Android API key in Google Cloud.
   Without it, builds installed from Play can't send statistics or crash reports.
3. Complete the forms with `docs/play/FORMS.md` and the listing with `docs/play/LISTING.md`.
4. Invite the account in `GCP_PLAY_SA` in Play Console, with permission to release to testing tracks.
5. Set the repository variable `PLAY_UPLOAD` to `true`.

**Website.** <https://tepal.dculus.com> is `site/`, an Astro site on Cloudflare Workers, set up like Lumen's and Vesper's.

1. Merge the Tepal change in `dculus-infra`. It creates the Worker, the domain and the `/_e` route for statistics.
2. Create the GitHub environment `prod`, limited to `main`, with the secret `CLOUDFLARE_API_TOKEN` (Workers Scripts: Edit).
3. Merge to `main`. The `web` workflow builds and deploys the site.
4. Optional statistics: create the project `tepal` in OpenPanel and put its client ID in `site/src/lib/site.ts`. The
   privacy policy changes with it.
5. Turn off GitHub Pages in the repository settings, so that the old copy at `dculussoftwares.github.io/tepal` is gone.

**On the day Tepal is on Google Play:** set `ON_PLAY` to `true` in `site/src/lib/site.ts`. That turns on every download
button, the store links in the structured data, and the text in `llms.txt`. Then send the sitemap to Google Search
Console and Bing Webmaster Tools.

## The first release with text in photos

- The bundle has a second on-demand asset pack, `textmodel`. `-PbundleFaceModel=true` puts it inside an APK as well. Test
  the download, the wait for Wi-Fi and Remove in Settings from the internal track: a debug build has the files inside
  and never downloads.

## The first release with face groups

- The bundle has a new on-demand asset pack, `facemodel`. It is delivered only through Play: an APK from a GitHub
  Release has no pack unless it was built with `-PbundleFaceModel=true`. Test the download from the internal track.
- New permissions: `RECEIVE_BOOT_COMPLETED`, `FOREGROUND_SERVICE` and `FOREGROUND_SERVICE_DATA_SYNC`. The last two come
  from Google's asset delivery library, which unpacks the model, and need the foreground service declaration in Play
  Console. The draft is in `docs/play/FORMS.md`.
- Publish the updated privacy policy (`site/src/pages/privacy.astro`) before submitting, and check the Data safety answers in
  `docs/play/FORMS.md`.

## The first release with search by description

- One more on-demand asset pack, `describemodel`. `-PbundleFaceModel=true` puts both packs into an APK for outside Play.
- Check what Play says the download is. The app says "about 72 MB", which is the pack compressed with gzip on a computer.
