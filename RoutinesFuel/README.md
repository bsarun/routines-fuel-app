# Routines and Fuel (Android, Kotlin) - version 0.1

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

## What version 0.1 does

- Today: next activity, today's tasks and prep steps with tick boxes, documents needing attention
- Recurring tasks on chosen weekdays, with an optional time
- Prep steps attached to a task and shown on the right earlier day (for example calls the day before)
- Call tasks: pick the number from contacts, tap Call, then answer Done or No answer (reminds in 1 hour)
- Alarm that rings until dismissed, with a 5 minute snooze; alarms survive a phone restart
- 8 pm summary of tomorrow, with a week count on Sundays and document expiry warnings
- Upcoming: tomorrow, next 7 days, next 30 days
- Skip the next occurrence of a task
- Vehicles: type, name, odometer, mileage, bought date, tyre date; odometer correction
- Vehicle report by date range: service, parts and other costs
- Add a cost: service, spare part, tyres, insurance, PUC, other
- Documents: driving licence, plus insurance and PUC per vehicle, with valid / days left / expired
- Driver profile with a break plan

## Not in this version (planned for version 2)

- Automatic ride detection, live odometer, maps and journeys
- Fuel station prompt and fuel log (so reports show no fuel cost, driving time or distance yet)
- Break and water reminders while driving
- Travel history
- Google Drive sync
- More than one driver

## Where things are

- app/src/main/java/com/routinesfuel/app/Models.kt        data and saving to a JSON file
- app/src/main/java/com/routinesfuel/app/Schedule.kt      which tasks fall on which day
- app/src/main/java/com/routinesfuel/app/Alarms.kt        alarms, notifications, 8 pm summary
- app/src/main/java/com/routinesfuel/app/AlarmActivity.kt full-screen alarm
- app/src/main/java/com/routinesfuel/app/MainActivity.kt  app shell and navigation
- app/src/main/java/com/routinesfuel/app/TaskScreens.kt   Today, Upcoming, task detail, task editor
- app/src/main/java/com/routinesfuel/app/VehicleScreens.kt vehicles, report, costs, documents, driver
- app/src/main/java/com/routinesfuel/app/Ui.kt            colours and shared pieces

Versions: Android Gradle Plugin 8.7.3, Kotlin 2.0.21, Gradle 8.9, Compose BOM 2024.12.01,
minimum Android 8.0 (API 26).
