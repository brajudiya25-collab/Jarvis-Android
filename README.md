# Jarvis for Android

A native Kotlin app with a Jarvis-inspired Compose interface, voice input, spoken replies, and Android device actions.

## Run

Open this directory in Android Studio, let Gradle sync, then run the `app` configuration on an Android 8.0+ device or emulator. The project compiles against Android SDK 35. From a terminal, run `./gradlew testDebugUnitTest` and `./gradlew assembleDebug`.

Voice recognition uses the speech-recognition service available on the device. Tap `EN`/`HI` in the header to choose English or Hindi recognition. Commands are handled locally; web searches and weather open in a browser. Calls and texts only open the system dialer or a prefilled message so you can review before taking action.

Tap `HANDS-FREE` once and grant microphone and notification permissions to enable background wake-word listening. Set the name Jarvis should use by tapping your name in the header; the default is “Boss”. Say “Jarvis” followed by a command, or say “Jarvis”, wait for its greeting, then give a command. Jarvis speaks a completion/status reply and shows it in the ongoing notification. Hands-free uses the Android on-device speech recognizer and works without internet when the selected English/Hindi offline speech pack is installed. It requires Android 12+ with on-device recognition support. An ongoing notification shows when the microphone is active; use its Stop action or the app toggle to turn listening off. Android may stop the service after a force-stop, reboot, or battery restriction, in which case open Jarvis and enable it again. Web search, weather results, maps, and opening other apps require those apps or an internet connection.

Supported commands include time, date, arithmetic, alarms, timers, web search, weather, directions, opening camera/settings/calculator, launching installed apps by name, starting a call or SMS draft, and adding a calendar event.

Free-form AI chat is not included: it requires a configured AI service and credentials. This project does not embed an API key.
