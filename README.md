# OpenStandby

Standby, but open source.

A desk and night clock and screensaver for Android, where everything on screen is a widget.

![Screensavers](docs/screensavers.png)

## Features

- **Widgets:** clock, date, battery, next alarm, countdown, city time, moon, focus timer, note, calendar, sleep left, time to full, charging power,
  battery temperature, photo, year and day progress, week number, days to the weekend and free space.
  Drag to move, pinch to resize; a sidebar zooms in on each one and holds its own settings.
- **Clock styles:** Bubble, Tall, Flip, Pixel, Thin and Analog.
- **Layouts:** Classic, Minimal, Desk, Bedside and Travel.
- **Screensavers:** Plain, City, Rain, Waves, Colors, Photos and Aquarium, all behind your widgets,
  in the app and as the phone's own screensaver.
- **Night and power:** red night colors by schedule or light sensor, a low-power look while charging
  or in Battery Saver, and brightness that follows the light in the room.
- **Bare clock while charging:** optional; only a dim clock, then the screen off, while plugged in.
- **On top:** shows over the lock screen, plus an optional floating clock.

## Install

Download `duskdial.apk` from [Releases](https://github.com/XSamuraiCoder/duskdial/releases/latest)
and open it. After that the app updates itself: it checks each time you open it, downloads a newer release,
verifies it and asks Android to install it.

In the clock: swipe sideways to change screensaver, up or down to change colors, tap for the menu,
press and hold to edit widgets.

## Build

In Termux: `pkg install openjdk-17 aapt2 d8 apksigner`, then `./build.sh`.
With the Android SDK: set `ANDROID_HOME`, then `./build.sh`. See the top of `build.sh` for options.

GitHub Actions builds every push. To have it publish releases on `v*` tags too, add your signing key
as the `KEYSTORE_BASE64` and `KEYSTORE_PASS` repository secrets (key alias `duskdial`).

`tools/preview.sh OUTDIR` renders the screens to PNG files on the phone.

## Notes

See [PRIVACY.md](PRIVACY.md) and [PLAY_STORE.md](PLAY_STORE.md).

## License

OpenStandby is free software under the [GNU GPL, version 3](LICENSE). The bundled Fredoka font has its
own license, the [SIL Open Font License](assets/OFL.txt).
