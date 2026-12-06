# KL Cooking (Android)

Your own recipes with photos, step-by-step cook mode with timers, Google Drive backup, sharing, and import from pasted text, web links and Google Sheets.

- Kotlin + Jetpack Compose, minSdk 26. Current version: see `CHANGELOG.md`.
- Build: `./gradlew assembleDebug` (needs the Android SDK). APK: `app/build/outputs/apk/debug/`.
- Setup guide for Google Drive backup and sharing: `docs/SETUP.md`.
- The signing key is not in this repo. Without `keystore/klcooking.jks` the app is signed with the default debug key.
- Cookbook file: Settings, Cookbook, Import / Export.

The iOS version lives in a separate repo, [KLCooking-iOS](https://github.com/poleman16ft-dev/KLCooking-iOS). Every change made to one app is made to the other.
