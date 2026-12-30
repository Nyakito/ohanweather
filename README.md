# OhanWeather

**The weather in big dots.** Now, the next 24 hours and the next 7 days, at a glance, for where you are or any city you choose. No account and no ads.

<p align="center">
  <img src="docs/screenshots/now.png" width="23%" alt="Now, the next 24 hours and the week" />
  <img src="docs/screenshots/details.png" width="23%" alt="The week and the details" />
  <img src="docs/screenshots/search.png" width="23%" alt="Searching for a city" />
  <img src="docs/screenshots/units.png" width="23%" alt="Units" />
</p>

**Status: Phase 1 is out.** [Download the latest release](https://github.com/Nyakito/ohanweather/releases/latest).

## How to use it

- **Tap the place name** to search for a city or use your location.
- **Pull down** to refresh. The line under the name says how old the forecast is; without a connection the last one stays on screen.
- **The slider button** switches °C/°F and km/h/mph.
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

- [ ] Saved cities: swipe between them.
- [ ] Sunrise and sunset on an arc (Phase 1 shows the times).
- [ ] Rain in the next hours as a dot chart.
- [ ] Air quality.
- [ ] Visibility, dew point and cloud cover.
- [ ] Animated dot-matrix sky that follows the weather.

### Phase 3: without opening the app

- [ ] Home-screen widget.
- [ ] Morning forecast notification, at a time you choose.
- [ ] Rain alert: a notice when rain is about to start where you are.
- [ ] Open a forecast for any place shared from OhanCompass.

## Privacy and network

OhanWeather needs the internet to fetch forecasts. It asks [Open-Meteo](https://open-meteo.com) (free, no key, no account) for the forecast at a latitude and longitude, and for city names when you search. Nothing else is sent: no accounts, ads, analytics or device identifiers. Location is approximate, and only used after you allow it.

## Install

You need an Android phone running **Android 10 or newer**.

1. Download `OhanWeather-<version>.apk` from the [latest release](https://github.com/Nyakito/ohanweather/releases/latest) on your phone.
2. Open it, allow installs from your browser or file manager when Android asks, and tap **Install**.

## Build

You need JDK 17 or newer and the Android SDK with platform 37.1.

```bash
./gradlew :core:test            # forecast parsing, units and condition tests
./gradlew :app:installDebug     # to a phone connected by USB
./gradlew :app:assembleRelease  # app/build/outputs/apk/release/app-release.apk
```

Parsing, conditions and units live in `core/` as plain Kotlin, tested against saved Open-Meteo responses. The app has no network or JSON libraries: one `HttpURLConnection` and a small parser.

Weather data by [Open-Meteo.com](https://open-meteo.com), under [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/).

## License

[GNU General Public License v3.0](LICENSE).
