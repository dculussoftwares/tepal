# Releasing Tepal

1. Update `whatsnew/whatsnew-en-US` (500 characters at most) and merge it to `main`.
2. Tag a commit on `main`: `git tag v1.0.0-rc1 && git push origin v1.0.0-rc1`.
3. The `release` workflow tests, builds and signs the app, and puts the bundle on a GitHub Release.
4. When Play upload is on, it also creates a draft on Play's internal track. Everything after that is done by a person in
   Play Console.

`v1.2.3-rc4` becomes version code 1020304, and `v1.2.3` becomes 1020399 (`ci/version.sh`).

## Set up once

**Signing.** Create an upload key and keep it, with its passwords, in a password manager. Never commit it.

    keytool -genkeypair -keystore upload.jks -alias upload -keyalg RSA -keysize 4096 -validity 10000

In the GitHub environment `release` (allowed for `v*` tags only), add these secrets:

| Secret | Value |
|---|---|
| `SIGNING_KEY` | `base64 -i upload.jks` |
| `SIGNING_KEY_ALIAS` | `upload` |
| `SIGNING_STORE_PASSWORD`, `SIGNING_KEY_PASSWORD` | The passwords |

**Play.** Play only accepts automatic uploads after the first bundle has been uploaded by hand.

1. Create the app in Play Console with Play App Signing, and upload the first bundle from the GitHub Release.
2. Complete the photo permission declaration, data safety form and content rating.
3. Create a Google Cloud service account that only this repository's `release` environment can use, through Workload
   Identity Federation. Invite it in Play Console with permission to release to testing tracks.
4. Set the repository variables `GCP_WIF_PROVIDER`, `GCP_PLAY_SA`, and finally `PLAY_UPLOAD` = `true`.
