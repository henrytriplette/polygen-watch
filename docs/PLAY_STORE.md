# Publishing polygen·watch on Google Play

A checklist for the first upload. The app builds and runs without any of this; it's what Play
asks for.

## 1. Signing key

Create an upload key once and keep it, and its passwords, out of the repository:

```sh
keytool -genkeypair -v -keystore polygen-upload.jks -alias upload -keyalg RSA -keysize 4096 -validity 10000
```

Then either put a `keystore.properties` in the project root (it's git-ignored):

```properties
storeFile=polygen-upload.jks
storePassword=…
keyAlias=upload
keyPassword=…
```

or set `POLYGEN_KEYSTORE`, `POLYGEN_KEYSTORE_PASSWORD`, `POLYGEN_KEY_ALIAS` and
`POLYGEN_KEY_PASSWORD`. In GitHub Actions, add the keystore as a base64 secret named
`POLYGEN_KEYSTORE_BASE64` plus the three password/alias secrets; the workflow then signs the
release APK. Use Play App Signing, so this is only the upload key.

Build the bundle Play wants with `./gradlew bundleRelease` (output in
`app/build/outputs/bundle/release/`).

## 2. Store listing

- Category: **Tools** (or Personalization).
- Privacy policy URL: link to [`PRIVACY.md`](../PRIVACY.md) on GitHub, or host the same text.
- Screenshots: the `app/build/face-previews/*.png` renders from the unit tests make a good start
  for the widget gallery.

## 3. Sensitive permissions and their declarations

| Permission | Play declaration | What to say |
|---|---|---|
| `USE_EXACT_ALARM` | Exact alarm, core functionality | polygen·watch is an alarm clock: user-set alarms and timers must ring at the exact minute. It also redraws clock widgets at each minute boundary. (Play allows `USE_EXACT_ALARM` only for alarm/clock and calendar apps.) |
| `USE_FULL_SCREEN_INTENT` | Full-screen intent | Ringing alarms and finished timers show a full-screen ring screen over the lock screen. Play grants this by default to alarm-clock apps. |
| `FOREGROUND_SERVICE_MEDIA_PLAYBACK` | Foreground service, media playback | The ring service plays the alarm or timer sound until it's snoozed or dismissed (at most 10 minutes). Provide a short video of an alarm ringing. |
| `ACCESS_COARSE_LOCATION` | Location (foreground only) | Optional weather on clock faces. Read only while the app is open, rounded to ~1 km, sent to Open-Meteo. No background location. |
| `READ_CALENDAR` | (no form) | Optional next-event slot on two widgets; on-device only. |

## 4. Data safety form

- **Data collected:** Approximate location. Purpose: App functionality (weather). Not shared
  for advertising; sent to a service provider (Open-Meteo) only to answer the request. Not
  linked to an identity. Optional.
- **Calendar:** accessed on device, not collected (it never leaves the phone).
- **Data encrypted in transit:** yes (HTTPS).
- **Deletion:** no account; uninstalling removes everything.

## 5. Content rating and target audience

No user-generated content, no ads, no purchases. Target audience: everyone (13+ is the simplest
choice for a utility).

## 6. Before each release

1. Bump `versionCode` and `versionName` in `app/build.gradle.kts`.
2. Let CI pass (build, unit tests, lint, release minification).
3. Install the release build on a real device and check: an alarm ringing on the lock screen,
   snooze and dismiss, a timer finishing, and a few widgets updating at the minute.
