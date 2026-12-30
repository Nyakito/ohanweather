# OhanWeather

**The weather in big dots.** Now, the next 24 hours and the next 7 days, at a glance, for where you are and every city you care about. Rain as a dot chart, the sun on its arc, air quality, and a dot-matrix sky that moves with the weather. A home-screen widget, a morning forecast and a rain alert. No account and no ads.

<p align="center">
  <a href="https://github.com/Nyakito/ohanweather/releases/latest/download/OhanWeather.apk"><b>Download OhanWeather (APK)</b></a> · <a href="https://github.com/Nyakito/ohanweather/releases/latest">What's new</a>
</p>

<p align="center">
  <img src="docs/screenshots/now.png" width="23%" alt="Now, the next 24 hours and the rain chart" />
  <img src="docs/screenshots/sun.png" width="23%" alt="The sun's arc and air quality" />
  <img src="docs/screenshots/details.png" width="23%" alt="Details: wind, humidity, UV, pressure, visibility, dew point, cloud and rain" />
  <img src="docs/screenshots/night.png" width="23%" alt="A clear night in Tokyo, with twinkling stars" />
</p>
<p align="center">
  <img src="docs/screenshots/places.png" width="23%" alt="Saved places" />
  <img src="docs/screenshots/widget.png" width="23%" alt="The home-screen widget, large and small" />
  <img src="docs/screenshots/shared.png" width="23%" alt="A place shared from OhanCompass, ready to save" />
  <img src="docs/screenshots/alerts.png" width="23%" alt="Settings: units, the morning forecast and the rain alert" />
</p>

**Status: all three phases are out.** [Download the latest release](https://github.com/Nyakito/ohanweather/releases/latest).

## How to use it

- **Swipe sideways** between your places. The dots under the name show where you are; a pin marks your own location, which always comes first.
- **Tap the place name or +** to add a city, use your location, jump to a place or remove one.
- **Pull down** to refresh. The line under the name says how old the forecast is; without a connection the last one stays on screen.
- **The slider button** switches °C/°F, and km/h, km and mm or mph, miles and inches. It also turns on the **morning forecast** (a notification at the time you choose, 07:00 unless you change it) and the **rain alert**.
- **The rain alert** looks at rain in 15-minute steps and tells you when it's about to start, within the hour, at most once every three hours. It's for your location as the app last found it, or your first place. It never tracks you in the background.
- **The widget** shows your first place: now, today's high and low and the next five hours. Shrink it to two cells for just the temperature. It refreshes about once an hour, and every time you open the app.
- **Shared places**: tap *Weather here* in OhanCompass, or open a `geo:` link from a maps app, and OhanWeather shows that place's forecast with a **Save place** button. A place within 5 km of one you've saved opens that one instead.
- On HyperOS, alerts and widget updates only arrive if OhanWeather may start by itself. Settings shows a **Turn on Autostart** card when it can't, and **Open** takes you to the switch. Battery saver → No restrictions helps too.
- **Rain** dots: taller is heavier, white is likely (half or more), grey is possible.
- **Air quality** uses the US AQI scale. It turns red only when the air is very unhealthy.
- The sliders button opens **Settings**: pick the app's name (OhanWeather, Weather, Forecast or Sky), units, the morning forecast and rain alerts.
- Rain chance shows under an hour or a day when it's 20% or more. The dots on each day run from the week's lowest to its highest temperature.

## Roadmap

Each phase ships as its own release, and each item is ticked off as it lands.

### Phase 1: the forecast

- [x] Now: temperature in big dot-matrix digits, conditions, feels like, high and low.
- [x] Next 24 hours, hour by hour, with rain chance.
- [x] Next 7 days.
- [x] Details: wind, humidity, UV index and pressure.
- [x] Your location (approximate is enough) or a city you search for.
- [x] °C or °F, km/h or mph.
- [x] The last forecast is kept, so it still opens without a connection and says how old it is.
- [x] Pull down to refresh.

### Phase 2: more places, more detail

- [x] Saved cities: swipe between them.
- [x] Sunrise and sunset on an arc (Phase 1 shows the times).
- [x] Rain in the next hours as a dot chart.
- [x] Air quality.
- [x] Visibility, dew point and cloud cover.
- [x] Animated dot-matrix sky that follows the weather.

### Phase 3: without opening the app

- [x] Home-screen widget.
- [x] Morning forecast notification, at a time you choose.
- [x] Rain alert: a notice when rain is about to start where you are.
- [x] Open a forecast for any place shared from OhanCompass.

## Privacy and network

OhanWeather needs the internet to fetch forecasts. It asks [Open-Meteo](https://open-meteo.com) (free, no key, no account) for the forecast and the air quality at a latitude and longitude, and for city names when you search. Nothing else is sent: no accounts, ads, analytics or device identifiers. Location is approximate, and only used while the app is open, after you allow it. The widget and the alerts reuse the last place the app found and never ask for your location in the background. Your places stay on the phone.

## Install

You need an Android phone running **Android 10 or newer**.

1. On your phone, tap **[Download OhanWeather.apk](https://github.com/Nyakito/ohanweather/releases/latest/download/OhanWeather.apk)**. It's always the newest version.
2. Open it, allow installs from your browser or file manager when Android asks, and tap **Install**.

## Build

You need JDK 17 or newer and the Android SDK with platform 37.1.

```bash
./gradlew :core:test            # parsing, units, rain, rain alert, morning words, geo links, sun arc, air and sky tests
./gradlew :app:installDebug     # to a phone connected by USB
./gradlew :app:assembleRelease  # app/build/outputs/apk/release/app-release.apk
```

Parsing, conditions, units, the rain summary, the sun's arc, saved places and the dot-matrix sky (every frame of it) live in `core/` as plain Kotlin, tested against saved Open-Meteo responses. The app has no network or JSON libraries: one `HttpURLConnection` and a small parser. The widget (`Widget.kt`) is built from `RemoteViews`, with the dot-matrix temperature and sky drawn into pictures so they match the app. The morning forecast uses an inexact alarm, so it needs no special alarm permission. The hourly refresh (half-hourly with the rain alert on) is a `JobScheduler` job that waits for a connection. Both are set again after a restart (`Alerts.kt`).

For screenshots, a debug build can show a fixed set of cities and save nothing:

```bash
adb shell am start -n com.ohansoftwares.ohanweather/.MainActivity --ez demo true
adb shell am start -n com.ohansoftwares.ohanweather/.MainActivity --ez widget true   # the widget, as the home screen shows it
```

Weather data by [Open-Meteo.com](https://open-meteo.com), under [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/).

## License

[GNU General Public License v3.0](LICENSE).
