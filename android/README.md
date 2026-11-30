# Ring Splash for Android: build and release

The game is one web page, `../index.html`, the same file GitHub Pages serves. This folder is a
small Android Studio project that shows that page full screen and connects it to the phone:

- the gravity sensor drives the tilt (`window.ringSplashGravity`)
- the back button pauses, then goes to the level list, then closes the app (`window.ringSplashBack`)
- the game pauses when the app goes to the background (`window.ringSplashPause`)
- donations go through Google Play Billing (`Donations.kt`; the page's "Support Ring Splash" button only appears inside the app)

The page is copied into the app at build time, so game changes only ever happen in `index.html`.

The release flow is the same as baobao's (`baobao/docs/build_deploy.md`); only the build tool
differs: Android Studio here instead of Godot.

| | |
|---|---|
| Package name | `com.piniagames.ringsplash` (permanent once uploaded) |
| Target SDK | 36 (Play requires 36 for new apps and updates since 31 August 2026) |
| Min SDK | 24 (Android 7.0) |
| Donation products | `donation_small`, `donation_medium`, `donation_large` |

## 1. One-time setup

1. Install Android Studio (it brings the SDK and a JDK 17).
2. Open the `android/` folder (not the repo root) in Android Studio and let Gradle sync.

## 2. Test on your phone

- **Fastest:** plug the phone in with USB debugging on (`adb devices` should list it), pick it in
  Android Studio's device menu and press Run. This installs a debug build.
- **Without a computer:** every push to GitHub that touches the game or this folder runs the
  "Android build" workflow. Open the run under Actions and download `ring-splash-debug-apk`.
- Donations do not work in a debug build that is not installed from Play. Test them from an
  Internal testing install (step 5).

## 3. Upload key (once, and keep it safe)

Play needs every upload signed with your upload key. Create one for this app:

```
keytool -genkeypair -v -keystore ringsplash-upload.jks -alias ringsplash -keyalg RSA -keysize 2048 -validity 10000
```

Keep the `.jks` file and its password somewhere safe and outside the repo. Then create
`android/keystore.properties` (ignored by git):

```
storeFile=C:/Users/you/keys/ringsplash-upload.jks
storePassword=...
keyAlias=ringsplash
keyPassword=...
```

On the first upload, Play Console sets up Play App Signing: Google keeps the real signing key, and
your key is only the upload key. If the upload key is ever lost, Play support can reset it.

## 4. Build a release

1. In `app/build.gradle.kts`, raise `versionCode` by 1 (it must be higher than every earlier
   upload) and set `versionName` (what players see, such as `1.0.1`).
2. Build the bundle: Android Studio > Build > Generate Signed App Bundle, or from `android/`:
   `gradlew bundleRelease`
3. The file to upload is `app/build/outputs/bundle/release/app-release.aab`.

Use the `.aab` for Play and an `.apk` for sideloading, the same rule as baobao.

## 5. First release on Play

1. Play Console > Create app: name "Ring Splash", Game, Free.
2. Store listing: use the files in `../store/` (512 icon, 1024x500 feature graphic,
   1920x1080 screenshots). Category: Casual.
3. Privacy policy URL: `https://cwhcgit.github.io/ring-splash/privacy.html`
4. App content:
   - Data safety: no data collected, no data shared. Donations are processed by Google Play.
   - Ads: no ads.
   - Content rating questionnaire: fill it in (expect an Everyone or 3+ rating).
   - Target audience: pick the age groups you want. If you include children under 13, the app
     falls under the Families policy; the game already has no ads, tracking or accounts.
5. Upload the `.aab` to Test and release > Testing > Internal testing, and roll it out to yourself.
6. Monetize > Products > In-app products: create `donation_small`, `donation_medium` and
   `donation_large` as one-time products with the prices you want, and activate them. (Play only
   lets you create them after a build with the billing library has been uploaded, which step 5 did.)
7. Install from the internal testing link and try a donation. Testers you add under
   Settings > License testing are not charged.
8. **Closed test.** If your developer account is a personal account created after 13 November
   2023, Play requires a closed test with at least 12 testers opted in for 14 days in a row
   before production unlocks, for each new app. Start it early.
9. Production: Test and release > Production > Create new release, upload the same or a newer
   `.aab`, pick countries/regions, review and roll out.

## 6. Every update after that

Same as baobao: change `index.html`, raise `versionCode`, build the `.aab`, upload to Internal
testing, check it on the phone, then promote it to Production.

## Troubleshooting

- **"Version code already used"**: raise `versionCode`.
- **"Your app must target API 36"**: `targetSdk` is already 36; check you uploaded a new build.
- **Tilt does nothing**: open Pause; the line under the buttons says whether the sensor is
  reaching the game. In a browser, `?debug` on the URL shows the raw readout.
- **Donation buttons missing**: they only appear inside the app, and the prices only load in a
  build installed from Play with the products active.
