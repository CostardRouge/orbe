# House Air

The house's temperature and CO₂ and the temperature outside, on Home. This app reads one message from your own MQTT
broker, where Home Assistant publishes it, and hands it to the [Clean Your TV](../../README.md) launcher, which has no
network access of its own. Its own screen lists every room: temperature, humidity, CO₂ and fine particles.

Package `com.costardrouge.houseair`, shown as **House Air** (French: **Air maison**).

## What the launcher shows

With `header_style` `line` and `house_air_provider` `com.costardrouge.houseair`, the header has, left of the buttons:
the house's temperature, its CO₂ (amber from 1000 ppm) and the temperature outside with the weather. A reading over
30 minutes old is not shown, and nothing is made up for a silent sensor.

## The broker

- MQTT 3.1.1 over TLS only, with a certificate the TV trusts for that address (Let's Encrypt, for example).
- A user that may only read `tv/climat`. Not a Home Assistant token: a token opens the whole house.
- One retained message on `tv/climat`, under 4 KB. Times are Unix seconds; `null` where there is no measure:

```json
{"v":2,"maj":1767000000,
 "maison":{"t":21.5,"rh":48,"co2":820,"pm25":6},
 "pieces":[{"nom":"Living room","t":21.8,"rh":47,"co2":820,"pm25":6,"maj":1766999900}],
 "dehors":{"t":12,"etat":"cloudy","min":8,"max":14,"rh":81}}
```

Fill in the address, the port, the user and the password under **Settings**; a long password is easier to paste from
the phone's TV remote app. **Show demo values** tries the display without a broker.

## How it works

Nothing runs in the background. While Home is on screen the launcher asks once a minute; the app connects, reads the
retained message and disconnects. It answers only apps signed with its own key, and the launcher only asks an app
signed with its own, so build and install both from the same computer.

## Permissions

| Permission | Why |
|---|---|
| `INTERNET` | The TLS connection to the broker set in Settings. Nothing else is contacted. |

The password is encrypted with a key held by the Android Keystore, is never shown again, and is dropped when the
broker's address changes. No accounts, telemetry, ads or libraries.

## Build and install

JDK 17 and Android SDK platform 34 with build-tools 34.0.0, as for the launcher:

```bash
cd addons/house-air && ./gradlew assembleRelease
adb install -r app/build/outputs/apk/release/app-release.apk
```
