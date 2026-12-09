# Routines and Fuel (Android, Kotlin) - version 0.2

Core features first. Written in Kotlin with Jetpack Compose. All data stays on the phone.

IMPORTANT: this code has not been compiled or run. It was written without access to
the Android build tools, so expect a few build errors on the first try. Send the error
text back and they can be fixed quickly.

## Build the APK with Android Studio (on your Mac)

1. Install Android Studio (free) if you do not have it.
2. File > Open, and choose this folder (the one containing settings.gradle.kts).
3. Wait for "Gradle sync" to finish. It downloads what it needs the first time.
4. Menu: Build > Build App Bundle(s) / APK(s) > Build APK(s).
5. The APK appears at: app/build/outputs/apk/debug/app-debug.apk
6. Copy it to your phone and open it. Android will ask you to allow installing
   from this source.

Or from a terminal in this folder: ./gradlew assembleDebug

## Build the APK with GitHub instead

Upload this whole folder to a GitHub repository. The file .github/workflows/build.yml
builds the APK on every push. Download it from the repository's Actions tab, under the
latest run, in the "Artifacts" section.

## What is in version 0.2

Everything from version 0.1 (tasks, prep steps, call tasks, alarms, 8 pm summary, vehicles,
costs, documents, driver profile), plus:

- Ride recording in the background with a live odometer per vehicle
- Automatic movement detection: a notification asks which vehicle, one tap starts the ride
- "Start a ride now" in the Vehicles tab, for when detection misses
- Ride ends by itself after 5 minutes stopped, or with End ride
- Start journey on "Go somewhere" tasks, with the last journey's distance, time and fuel shown
- Map of the route (OpenStreetMap), live during a ride and in Travel
- Fuel station prompt: when a ride stops for a minute at a fuel station on the map,
  the app asks for the amount; litres, odometer, location and time are filled in
- Fuel log (read-only) with mileage worked out from fill-ups
- Travel tab: day, week, month and year, with distance, time, money spent, split by vehicle
- Vehicle report now includes fuel, driving time, distance, odometer range and cost per km
- Break and water reminders during rides, spoken aloud, timed from the driver profile

IMPORTANT: version 0.2 is signed with a fixed key (app/debug.keystore) so later versions
install over it. Version 0.1 used a different key, so uninstall 0.1 from the phone once
before installing 0.2. Its data will be lost.

The phase 2 code has not been compiled or run yet. Send any build errors back.

## Permissions the app asks for

- Notifications: alarms, summaries and prompts
- Location: to measure distance and draw the route while a ride is recording
- Physical activity: to notice when you start driving

## Not in this version

- Google Drive sync (phase 3)
- Fetching the petrol price automatically (you type it once on the fuel prompt)
- More than one driver
- A route estimate before a journey starts (the last journey for that task is shown instead)
- Recording that starts with no tap at all

## Where things are

- app/src/main/java/com/routinesfuel/app/Models.kt        data and saving to a JSON file
- app/src/main/java/com/routinesfuel/app/Schedule.kt      which tasks fall on which day
- app/src/main/java/com/routinesfuel/app/Alarms.kt        alarms, notifications, 8 pm summary
- app/src/main/java/com/routinesfuel/app/AlarmActivity.kt full-screen alarm
- app/src/main/java/com/routinesfuel/app/MainActivity.kt  app shell and navigation
- app/src/main/java/com/routinesfuel/app/TaskScreens.kt   Today, Upcoming, task detail, task editor
- app/src/main/java/com/routinesfuel/app/VehicleScreens.kt vehicles, report, costs, documents, driver
- app/src/main/java/com/routinesfuel/app/Ui.kt            colours and shared pieces
- app/src/main/java/com/routinesfuel/app/Ride.kt          ride recording service, movement detection, fuel station lookup
- app/src/main/java/com/routinesfuel/app/RideScreens.kt   vehicle question, live ride, fuel prompt, fuel log, Travel

Versions: Android Gradle Plugin 8.7.3, Kotlin 2.0.21, Gradle 8.9, Compose BOM 2024.12.01,
minimum Android 8.0 (API 26).
