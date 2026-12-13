# Jarvis for Android

A native Kotlin app with a Jarvis-inspired Compose interface, voice input, spoken replies, and Android device actions.

## Run

Open this directory in Android Studio, let Gradle sync, then run the `app` configuration on an Android 8.0+ device or emulator. The project compiles against Android SDK 35. From a terminal, run `./gradlew testDebugUnitTest` and `./gradlew assembleDebug`.

Voice recognition uses the speech-recognition service available on the device. Tap `EN`/`HI` in the header to choose English or Hindi recognition. Commands are handled locally; web searches and weather open in a browser. Calls and texts only open the system dialer or a prefilled message so you can review before taking action.

Supported commands include time, date, arithmetic, alarms, timers, web search, weather, directions, opening camera/settings/calculator, launching installed apps by name, starting a call or SMS draft, and adding a calendar event.

Free-form AI chat is not included: it requires a configured AI service and credentials. This project does not embed an API key.
