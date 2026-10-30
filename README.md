# polygen·watch

[![Android](https://github.com/henrytriplette/polygen-watch/actions/workflows/android.yml/badge.svg)](https://github.com/henrytriplette/polygen-watch/actions/workflows/android.yml)

An Android clock app (alarms, world clock, timer, stopwatch) with home-screen clock widgets
inspired by the Nothing OS 5.0 clock faces, set in the
[triplet·design / antigrav-style](https://github.com/henrytriplette/antigrav-style) language:
pure black (or white) ground, 1px hairlines over a 22dp dot grid, one red accent, mono labels,
Doto dot-matrix numerals and corner brackets.

## Faces

| Face | What it shows | Data |
|---|---|---|
| **Dot Matrix** | `HH:mm` in Doto with a red colon | none |
| **Dot Matrix · Date** | Same, plus a `THU · 29 OCT` kicker, the red-overhang rule and weather | weather (optional) |
| **Micrographics** | Hairline grid: time, date, next calendar event, 24-dot day bar, next alarm, battery | calendar (optional), battery |
| **Analog Minimal** | Tick dial, white hands, red seconds | none |
| **Typographic** | Big stacked hours/minutes with a red full stop | none |
| **Modular** | Tiles: time, weather (or next alarm), battery ring, 24-bar day | weather, battery |
| **Circular Progress** | Hands in a ring: red minute arc, ink hour arc | none |
| **Vertical** | Doto hours over minutes, date and weather | weather |
| **Abstract** | Thin hands over two overlapping pills | none |
| **Circle Dots** | Ring of minute dots, red at now, time inside | none |
| **Flip** | Split cards with bold digits | none |
| **Rail** | Hours and minutes as filling rails | weather |
| **Orbital** | Hour as a planet, minute as a red moon | none |
| **Pixel** | Square-dot read-out, date and weather | weather |
| **Dual Time** | Here and a second city, with the offset and day | none |

Each face is resizable and redraws for the exact size the launcher reports, portrait and
landscape. Long-press a placed widget → reconfigure to set its theme (system / light / dark),
background (solid / clear), hour format and accent (red, ink, or taken from the wallpaper), plus
per-face options: the analog second hand, Modular's info tile (weather / alarm / event) and Dual
Time's second city.

## How it works

- **Layout faces** (Dot Matrix, Dot Matrix · Date, Micrographics) are classic `RemoteViews`. In
  *Font* mode their digits are self-ticking `TextClock`s; in *Drawn* mode (the default) the digits
  are rendered as Doto bitmaps and redrawn each minute, because some launchers (HyperOS) replace
  app fonts inside widgets.
- **Canvas faces** (the other eleven) are painted per minute by `widget/canvas/Painters.kt` into
  alpha-mask layers, one per colour role, which the widget stacks and tints, so theming keeps
  working. Analog faces put a real `AnalogClock` with our hand drawables over the painted dial.
- **Minute ticks** come from a non-waking exact alarm (`USE_EXACT_ALARM`, legitimate for a clock
  app): on time while the screen is on, idle while it's off.
- **One renderer.** `widget/FaceRenderer.kt` builds every face. The widgets, the in-app previews
  and the configure screen all use it, so the previews always match the widget.
- **Theming.** Layouts are white in XML and tinted at runtime from `design/Tokens.kt` (a port of
  `tokens.css`). "System" passes light/night colour pairs and the launcher picks.
- **Live data.** WorkManager refreshes live faces every 15 min (battery, day bar, weather), when
  the calendar provider changes, and at the next event's start or end. `SystemEventsReceiver`
  covers boot, time, zone, locale, 12/24h and next-alarm changes.
- **Weather** comes from [Open-Meteo](https://open-meteo.com) (no key). The position is read only
  while the app is open (coarse location, no background permission) and reused for refreshes.
- **Picker previews.** On Android 15+ the app publishes rendered previews with
  `setWidgetPreview`; older launchers show the static layout.

## Clock

- **Alarm:** repeat days, label, sound, vibration that ramps up with the sound, snooze length,
  skip next, and an optional challenge to dismiss (a sum or 20 shakes). A quiet heads-up 30
  minutes before offers "Dismiss now". Rings full-screen over the lock screen.
- **World:** saved cities with offsets and day.
- **Timer:** any number of named timers, keypad entry, presets you can add and remove.
- **Watch:** stopwatch with laps and a live notification.
- **Faces:** the widget gallery and settings.

Assistants and other apps can set alarms and timers through the standard `AlarmClock` intents.
Quick Settings tiles control the timer and stopwatch.

## Stand-by

A full-screen face for the nightstand, from the Faces tab, the launcher icon's long-press menu,
or Android's screen saver while charging. A dim red night look switches on late at night or in a
dark room, the face drifts a few dp every minute against OLED burn-in, and an optional wind-down
reminder arrives before your sleep window for the next alarm.

## Xiaomi / HyperOS

HyperOS adds its own permissions on top of Android's. Until **App info → Other permissions →
Show on lock screen** and **Display pop-up windows while running in the background** are on,
alarms ring only as a notification instead of the full-screen ring screen; the Alarm tab shows a
card that opens App info. Turning off **Pause app activity if unused** and setting battery use to
**No restrictions** keeps alarms reliable. HyperOS also replaces app fonts inside widgets: keep
Faces → Digits on *Drawn* for the dot-matrix look on the layout faces.

## Build

Requirements: Android SDK (platform 37) and a JDK 17+ in `JAVA_HOME` (Android Studio's bundled
JBR works).

```sh
./gradlew assembleDebug testDebugUnitTest lintDebug   # also renders app/build/face-previews/*.png
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

CI (`.github/workflows/android.yml`) runs the same on every push, builds a minified release, and
uploads the release APK and face renders (kept 7 days), plus reports when something fails. Release signing reads `keystore.properties` or
`POLYGEN_*` variables; see [docs/PLAY_STORE.md](docs/PLAY_STORE.md), which also covers the Play
declarations. Privacy: [PRIVACY.md](PRIVACY.md).

minSdk 31 (Android 12): the faces rely on API 31 widget features (exact-size layouts, runtime
layout sizing, day/night colour pairs, live previews in the picker).

## Credits

- Style: [triplet·design / antigrav-style](https://github.com/henrytriplette/antigrav-style).
- Fonts (SIL Open Font License 1.1, texts in `app/src/main/res/raw/licenses.txt`):
  [Doto](https://github.com/oliverlalan/Doto) (static Black/round instance),
  Space Mono and Space Grotesk (static Medium/Bold instances). The Pixel face uses a square-dot
  static instance of Doto.
- Inspired by Nothing OS clock faces; not affiliated with or endorsed by Nothing.
