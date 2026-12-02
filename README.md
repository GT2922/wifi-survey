# Pepperwood Survey

Offline Wi-Fi site survey for 41 Mid Dural Road, Middle Dural. Milestone 1 logs scans, checks 802.11mc ranging, and exports a CSV. There is no analytics and no cloud. The app does not use the network.

Debug builds sign with the automatic debug keystore. A release keystore is only read from GitHub Actions secrets and is never committed.

## Build

JDK 17 or newer, and Android SDK platform 37.1.

```bash
bash tools/setup-android-sdk.sh
./gradlew assembleDebug test lint
```

The debug APK is `app/build/outputs/apk/debug/app-debug.apk`.

## Sideload

On the Pixel, enable Developer options and USB debugging. Then:

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

You can also download the `pepperwood-survey-debug` artifact from the GitHub Actions run for this branch and install that file the same way. The application id of a debug build is `com.pepperwood.sitesurvey.debug`.

After install:

1. Open the app and allow precise location, nearby Wi-Fi devices, activity recognition, and notifications. Turn location services on. Android hides scan results while they are off.
2. Turn off **Developer options > Wi-Fi scan throttling**. Until you do, the survey is limited to about one scan every 30 seconds and the app keeps a blocking banner up.
3. Start a survey. The ongoing notification means logging is still running if you leave the app. Stop it from the notification or the Stop button.
4. Export a run from Runs with Share or Save. The CSV is UTF-8.

## Access points

| AP | Radios | z | Mount |
| --- | --- | --- | --- |
| MDRAP1 | `60:32:b1:37:0f:ba`, `60:32:b1:37:0f:bb` | 2.4 m | Ceiling, hall outside Bed 3 |
| MDRAP2 | `60:32:b1:37:0f:a6`, `60:32:b1:37:0f:a7` | 2.4 m | Ceiling, between master bedroom and the garage door |
| MDRAP3 | `60:32:b1:37:0f:ce`, `60:32:b1:37:0f:cf` | 2.4 m | Ceiling, dining/foyer wall |
| MDROAP1 | `f6:a7:31:50:17:b6`, `f6:a7:31:50:17:b7` | 1.7 m | Wall, outside the garage |

`66:32:b1:37:0f:cf` is an alias of MDRAP3 (empty SSID, 5180 MHz), not a fifth AP. Names, BSSIDs, aliases, and heights can be edited in the app. Band comes from the scan frequency.

WifiRttScanX on a Pixel 8 Pro saw 802.11mc on `…:bb`, `…:a7`, `…:cf` (5 GHz) and `f6:…:b6` (outdoor 2.4 GHz). The indoor 2.4 GHz radios did not. MDRAP1 5 GHz (`…:bb`) has been ranged: about 3.81 m under the AP and 8.69 m at 5 m horizontal, against true slants of about 1.4 m and 5.2 m (ceiling 2.4 m, phone 1.0 m). The prior correction is `range_true = 1.0 × measured − 2.4`. Two gated captures (at least 4 of 8 successes, SD ≤ 1 m) refit `a` and `b`. The filter uses that corrected 3D slant.

## Release signing

The Release workflow expects these GitHub Actions secrets and does not print them:

- `WIFI_SURVEY_KEYSTORE_BASE64`
- `WIFI_SURVEY_KEYSTORE_PASSWORD`
- `WIFI_SURVEY_KEY_ALIAS`
- `WIFI_SURVEY_KEY_PASSWORD`

## Map

The Map tab shows the marked floor plan, the floor plan with the site plan, a close satellite view, and a wide satellite view. Import adds another image from the phone. The satellite files are cropped out of the Maps chrome and stored as JPEG.

The floor plan starts scaled from the printed 0–5 m bar (162 px on the cropped image). Choose **scale**, tap two points, and enter the metres to replace that. Pins start on the red X marks and can be dragged in **pins** mode. Heights stay 2.4 m for the ceiling APs and 1.7 m for the outdoor garage AP.

**anchor** stores the current GPS fix on the layer you are viewing. Two or more anchors fit a similarity from that image to WGS84. Floor-plan anchors and satellite anchors then share a datum, so the pins and the blue dot can be drawn on either layer. The dot is the particle filter with gated 802.11mc ranges and GPS. The circle is the horizontal uncertainty. Slant uses a phone height of 0.8 m (seated, phone in the hand or on a mount). Change it under the gear menu **Settings**, field **Phone height (m)**. **Mobility: wheelchair** is on by default.

**I'm here** is the large button at the bottom of the map. Stop, tap that button, then tap the spot you can reach on the floor plan. You do not need to be under an access point. With **Hands-free capture** on, the phone averages for **Hold still (seconds)** and then vibrates and beeps. The slant uses that map spot, the phone height, and the access-point height.

The owner surveys from a wheelchair. Step detection is not the motion model. See [docs/DESIGN.md](docs/DESIGN.md).

## Later

Milestone 3 is heat maps (per AP and band, strongest AP, dead zone at −75 dBm) on the floor plan or satellite, plus fingerprint taps. Milestone 4 is the wheelchair motion model in [docs/DESIGN.md](docs/DESIGN.md): rotation-vector heading, accelerometer moving/still detection, and constant-velocity particles whose speed stays about 0.5–1.2 m/s and is learned from RTT and fingerprint fixes. With **Mobility: wheelchair** on, a step detector is not used for distance. It is an optional walking mode only. The LAN throughput test is also later. The dot does not use the pedometer.
