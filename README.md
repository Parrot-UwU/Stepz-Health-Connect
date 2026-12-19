# Stepz

A small Android app that shows live step-sensor status and lets you log steps into **Health Connect**.

## Features
- Live status of the hardware step counter and step detector sensors.
- Manual step entry saved to Health Connect.
- One-tap permission fix for Activity Recognition and Health Connect.

## Tech
Kotlin, Jetpack Compose, Android Sensor API, Health Connect client. Min SDK 26.

## Install (no coding needed)
Download the latest APK from the **Releases** page of this repository, open it on your Android phone and allow "Install unknown apps" when asked. Only install APKs from sources you trust.

## Build it yourself (for developers)
1. Install [Android Studio](https://developer.android.com/studio) and open this folder.
2. Let Gradle sync, then press **Run** on a device or emulator.
3. Or from a terminal: `./gradlew assembleDebug` (APK ends up in `app/build/outputs/apk/debug/`).

## About
Built by **Ansh**, founder of [Ansh Infotech](https://anshinfotech.odoo.com), a laptop and PC repair shop in Ghaziabad. I design the product, test it on real devices and make the decisions; AI coding tools help me write the code.

<!-- CHECK: draft text, edit so it is true for you -->
## Why I built it
To learn how Android exposes step data and how Health Connect permissions work, and to debug sensors that report wrong counts.

## Disclaimer
This project is provided "as is", without warranty of any kind. It is made by an individual for learning and personal use. If anything goes wrong, including bugs, data loss, device or account problems, or misuse, the author is not responsible. Use it at your own risk and keep backups of anything important.
