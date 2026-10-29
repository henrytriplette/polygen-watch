# polygen·watch

Android home-screen clock widgets inspired by the Nothing OS 5.0 clock faces, set in the
[triplet·design / antigrav-style](https://github.com/henrytriplette/antigrav-style) language:
pure black (or white) ground, 1px hairlines over a 22dp dot grid, one red accent, mono labels,
Doto dot-matrix numerals and corner brackets.

## Faces

| Face | What it shows | Data |
|---|---|---|
| **Dot Matrix** | `HH:mm` in Doto with a red colon | none |
| **Dot Matrix · Date** | Same, plus a `THU · 29 OCT` kicker and the red-overhang rule | none |
| **Micrographics** | Hairline grid: time, date, next calendar event, 24-dot day bar, battery | calendar (optional), battery |

Each face is resizable and redraws its layout for the exact size the launcher reports. Long-press
a placed widget → reconfigure to set its theme (system / light / dark), background (solid / clear),
hour format and whether the accent is red or ink.

## How it works

- **The clocks tick themselves.** Widgets are classic `RemoteViews` built around `TextClock`, so
  the minute advances with no alarms, services or battery cost. Hours and minutes are separate
  clocks so the colon can carry the accent.
- **One renderer.** `widget/FaceRenderer.kt` builds every face. The widgets, the in-app previews
  and the configure screen all use it, so the previews always match the widget.
- **Theming.** Layouts are white in XML and tinted at runtime from `design/Tokens.kt` (a port of
  `tokens.css`). "System" passes light/night colour pairs and the launcher picks.
- **Micrographics refresh.** WorkManager refreshes it every 15 min (battery, day bar), when the
  calendar provider changes, and at the next event's start or end. `SystemEventsReceiver` covers
  time, zone, locale and 12/24h changes.

## Build

Requirements: Android SDK (platform 36) and a JDK 17+. The project uses Android Studio's bundled
JBR (`gradle.properties` → `org.gradle.java.home`); edit that line if yours lives elsewhere.

```sh
./gradlew assembleDebug testDebugUnitTest
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

minSdk 31 (Android 12): the faces rely on API 31 widget features (exact-size layouts, runtime
layout sizing, day/night colour pairs, live previews in the picker).

## Credits

- Style: [triplet·design / antigrav-style](https://github.com/henrytriplette/antigrav-style).
- Fonts (SIL Open Font License 1.1, texts in `app/src/main/res/raw/licenses.txt`):
  [Doto](https://github.com/oliverlalan/Doto) (static Black/round instance),
  Space Mono and Space Grotesk (static Medium/Bold instances).
- Inspired by Nothing OS clock faces; not affiliated with or endorsed by Nothing.
