# Akash Vatika

A free Android app for rooftop and terrace gardeners: floor-wise plants, feed days and spray days, reminders, pot sizes, soil mixes and pruning notes.

Status: version 0.1, first build. The code has not been compiled yet, so the first build may need fixes.

## What version 0.1 does

- Floors and plants, with 51 plant types from the bundled knowledge base
- Pot picker with a warning when the pot is small for the plant
- Feed days grouped by ingredient, and one neem spray day for the whole garden every 14 days
- Done, Tomorrow and In 3 days on every job
- One reminder at about 7 in the morning on days with work
- Soil mix for the chosen pot size, pruning notes, common pests, harvest range
- Organic or chemical preference
- English, with draft Kannada labels (need a native speaker's review)
- Everything stored on the phone; no account, no internet needed

Not in 0.1: weather and watering, photo check, mix calculator, sign-in, spend log, compost, widget.

## Build the APK on GitHub

1. Upload everything in this folder to the repository, keeping the folder structure. The `.github` folder must be included.
2. Open the **Actions** tab. The "Build APK" job starts on every upload to `main`.
3. When it shows a green tick, open the run and download **AkashVatika-debug-apk** under Artifacts.
4. Unzip it and install `app-debug.apk` on an Android phone (Android 8 or newer).

If the job shows a red cross, open it, copy the error lines, and share them so the code can be fixed.

Note: each GitHub build is signed with a temporary key. To install a newer build over an older one, uninstall the old one first, which removes its data. A fixed signing key will be added before the app is shared with others.

## Build in Android Studio

Open this folder in Android Studio, let it sync, and press Run.

## Website

The site is in `docs/index.html`. To publish it: repository **Settings > Pages > Deploy from a branch > main > /docs**.

## Layout

- `app/src/main/java/com/akashvatika/app/Data.kt`: data, knowledge base loading, storage
- `app/src/main/java/com/akashvatika/app/Scheduler.kt`: scheduling rules and the daily reminder
- `app/src/main/java/com/akashvatika/app/MainActivity.kt`: all screens
- `app/src/main/assets/plant_knowledge_base.json`: draft plant data, not yet expert-reviewed

Weather data in later versions: Open-Meteo.com.
