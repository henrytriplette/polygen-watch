# polygen·watch privacy policy

_Last updated: 30 October 2026_

polygen·watch is a clock app with home-screen widgets. It has no accounts, no analytics, no ads
and no servers of its own. Everything it stores stays on your phone.

## What the app reads, and why

| Data | Permission | Used for | Leaves the phone? |
|---|---|---|---|
| Approximate location | `ACCESS_COARSE_LOCATION` (optional) | Current weather on some faces | Yes, rounded to about 1 km (two decimal places of latitude and longitude), sent to [Open-Meteo](https://open-meteo.com) to fetch the forecast. Read only while the app is open; never in the background. |
| Calendar events | `READ_CALENDAR` (optional) | "Next event" on Micrographics and Modular | No. Read on the phone and shown on the widget only. |
| Alarms, timers, world clocks, settings | none | The clock features | No. Stored in the app's private storage. Android's own backup may include them if you have device backup turned on. |
| Wallpaper colours | none | The "wallpaper" accent option | No. Read on the phone to pick a colour. |
| Battery level, light sensor, accelerometer | none | Battery read-outs, stand-by night mode, shake-to-dismiss | No. |

Both optional permissions can be refused or withdrawn at any time in Android's settings. The app
keeps working without them; the weather and calendar slots simply stay empty or show something
else.

## Third parties

The only network request the app makes is the weather request to Open-Meteo
(`api.open-meteo.com`), carrying the rounded coordinates and nothing that identifies you. See
[Open-Meteo's terms](https://open-meteo.com/en/terms). No other data is shared, sold or used for
advertising.

## Children

The app doesn't knowingly collect personal data from anyone, children included.

## Contact

Questions about this policy: open an issue at
[github.com/henrytriplette/polygen-watch](https://github.com/henrytriplette/polygen-watch/issues).
