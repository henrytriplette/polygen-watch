# polygen·watch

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

Each face is resizable and redraws its layout for the exact size the launcher reports. Long-press
a placed widget → reconfigure to set its theme (system / light / dark), background (solid / clear),
hour format and whether the accent is red or ink.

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

Tabs: **Alarm** (repeat days, label, sound, vibrate, 10-minute snooze, full-screen ring over the
lock screen), **World** (saved cities with offsets), **Timer** (keypad, presets, dot ring,
notification countdown), **Watch** (stopwatch with laps) and **Faces** (widget gallery and
settings). Alarms use `setAlarmClock`; ringing runs in a media-playback foreground service.

## Build

Requirements: Android SDK (platform 36) and a JDK 17+. The project uses Android Studio's bundled
JBR (`gradle.properties` → `org.gradle.java.home`); edit that line if yours lives elsewhere.

```sh
./gradlew assembleDebug testDebugUnitTest   # also renders app/build/face-previews/faces-{dark,light}.png
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

minSdk 31 (Android 12): the faces rely on API 31 widget features (exact-size layouts, runtime
layout sizing, day/night colour pairs, live previews in the picker).

## Credits

- Style: [triplet·design / antigrav-style](https://github.com/henrytriplette/antigrav-style).
- Fonts (SIL Open Font License 1.1, texts in `app/src/main/res/raw/licenses.txt`):
  [Doto](https://github.com/oliverlalan/Doto) (static Black/round instance),
  Space Mono and Space Grotesk (static Medium/Bold instances). The Pixel face uses a square-dot
  static instance of Doto.
- Inspired by Nothing OS clock faces; not affiliated with or endorsed by Nothing.
