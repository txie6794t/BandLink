# BandLink (Android app)

Android companion app for the Xiaomi Smart Band 11 / 11 NFC. See the README in the repo root.

Parts of this code are ported from [Gadgetbridge](https://codeberg.org/Freeyourgadget/Gadgetbridge)
(AGPL-3.0); every ported file keeps a header naming its upstream source.

## Build

From the repo root (Windows):

```powershell
powershell -ExecutionPolicy Bypass -File .\tools\gradle.ps1 assembleDebug
```

Or open this `android` folder in Android Studio. The path must stay ASCII-only: protoc and other
native build tools fail on non-ASCII paths on Windows.

## Layout

- `proto/` – Xiaomi protobuf definitions (ported from Gadgetbridge), compiled with protobuf-lite
- `app/` – the Android app (Java, minSdk 31), package `tw.bandlink`

## Never commit

The band auth key. It goes in app settings (or `local.properties`, which is gitignored).
