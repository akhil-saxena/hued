# Publishing an update to Google Play

hued is already in production, so an update can go straight to the production track. Testing
tracks are optional.

## 1. Build the bundle

1. Raise `versionCode` in `app/build.gradle.kts`. Play rejects a code it has seen before, on any
   track. Raise `versionName` to match.
2. Make sure `keystore.properties` is in the repo root and points at the upload keystore. It is
   gitignored and must stay that way.
3. Build:

   ```
   ./gradlew clean testDebugUnitTest bundleRelease
   ```

4. The bundle is at `app/build/outputs/bundle/release/app-release.aab`.

Before uploading, install the release build on a device and go through onboarding once. The release
build is minified, so it can fail in ways the debug build does not:

```
./gradlew assembleRelease
adb install app/build/outputs/apk/release/app-release.apk
```

A debug build must be uninstalled first; it is signed with a different key.

## 2. Create the release

In Play Console, open hued, then **Test and release → Production → Create new release**.

1. Upload the `.aab`.
2. Paste the release notes from `publishing/release-notes/<version>.txt` (500 characters at most).
3. **Next**, then read every warning on the review page before going on.
4. Choose a rollout percentage. For a large update, start at 20% and raise it after a day or two
   with no new crashes in **Monitor and improve → Android vitals**.
5. **Save**, then go to **Publishing overview** and **Send for review**.

Review usually takes from a few hours to a couple of days. The update goes live on its own when it
passes, unless managed publishing is switched on.

## 3. Things Play may ask about

- **Target API level.** Updates must target the level Play currently requires. If the upload is
  refused for this, raise `targetSdk` and `compileSdk`.
- **Photo and video permissions.** hued asks for `READ_MEDIA_IMAGES`. Play requires a declaration
  that broad photo access is core to the app (**Policy → App content**). Reading the whole gallery
  to build palettes is the app's purpose; say so in those words.
- **Foreground service.** The first read of the gallery runs as a `dataSync` foreground service,
  which is also declared under **App content**.
- **Data safety.** hued collects and shares nothing. If a dependency ever adds a network
  permission, this answer changes; check the merged manifest before each release.

## 4. Store listing

Text and the list of graphics are in `publishing/play-store-listing.md`. The icon, feature graphic
and screenshots for phones, tablets, foldables and Chromebooks are in `publishing/`; see
`publishing/screenshot-guide.md` for how they are built. Listing changes are reviewed separately
from the release and can be sent at the same time.

## 5. If something goes wrong after release

A release cannot be rolled back. Halt the rollout from the production track to stop more people
getting it, fix the problem, and publish a new release with a higher `versionCode`.
