# OhanWeather

**The weather in big dots.** Now, the next 24 hours and the next 7 days, at a glance, for where you are or any city you choose. No account and no ads.

> **Status: planning.** The roadmap below is the plan. Screenshots and the first download come with Phase 1.

## Roadmap

Each phase ships as its own release, and each item is ticked off as it lands.

### Phase 1: the forecast

- [ ] Now: temperature in big dot-matrix digits, conditions, feels like, high and low.
- [ ] Next 24 hours, hour by hour, with rain chance.
- [ ] Next 7 days.
- [ ] Details: wind, humidity, UV index and pressure.
- [ ] Your location (approximate is enough) or a city you search for.
- [ ] °C or °F, km/h or mph.
- [ ] The last forecast is kept, so it still opens without a connection and says how old it is.
- [ ] Pull down to refresh.

### Phase 2: more places, more detail

- [ ] Saved cities: swipe between them.
- [ ] Sunrise and sunset on an arc.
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

## Build

You need JDK 17 or newer and the Android SDK with platform 37.1.

```bash
./gradlew :core:test            # forecast parsing, units and condition tests
./gradlew :app:installDebug     # to a phone connected by USB
```

Weather data by [Open-Meteo.com](https://open-meteo.com), under [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/).

## License

[GNU General Public License v3.0](LICENSE).
