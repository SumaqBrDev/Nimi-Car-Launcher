# User guide (no programming experience needed)

This guide takes you from nothing to Nimi running on your car's Android screen. You can follow it yourself or let an AI assistant (Claude, ChatGPT or similar) walk you through it.

## Let an AI assistant guide you

Copy one of these messages into your assistant. If it cannot open links, also paste or attach this file.

**English**

> I want to install and configure Nimi Car Launcher on my car's Android head unit. Read https://github.com/SumaqBrDev/Nimi-Car-Launcher/blob/main/docs/USER_GUIDE.md and guide me. I am not a programmer. Give me one step at a time, wait for my confirmation before the next one, and start by asking for my head unit's Android version and what computer I have. If you cannot open the link, tell me instead of guessing.

**Español**

> Quiero instalar y configurar Nimi Car Launcher en la pantalla Android de mi auto. Lee https://github.com/SumaqBrDev/Nimi-Car-Launcher/blob/main/docs/USER_GUIDE.md y guíame. No soy programador. Dame un paso a la vez, espera mi confirmación antes del siguiente y empieza preguntando qué versión de Android tiene mi pantalla y qué computadora tengo. Si no puedes abrir el enlace, dímelo en lugar de adivinar.

**Notes for the assistant:** use only the menu names in this guide for Nimi's own settings. The head unit's system menus vary by brand. Start without API keys. Never ask the user to share API keys, passwords or keystore files in the chat.

## 1. Check compatibility

- The screen must run **Android 10 or newer**. Look in the head unit's Settings > About. Some units advertise a newer version than they really run.
- It must be an Android device where you can install apps. A factory screen that only offers Android Auto or CarPlay is not compatible.
- The processor must be ARM, as in most head units.

## 2. Get the app file (APK)

Open the [Releases page](https://github.com/SumaqBrDev/Nimi-Car-Launcher/releases). If it lists an APK, download it and go to step 3.

If there is no APK, build it on a computer. No keys or accounts are needed:

1. Install [Android Studio](https://developer.android.com/studio) with the default options.
2. On the [project page](https://github.com/SumaqBrDev/Nimi-Car-Launcher), choose Code > Download ZIP and extract it to a short path, for example `C:\Nimi`.
3. In Android Studio choose Open and select the extracted folder that contains `settings.gradle.kts`. Wait for the sync to finish, and accept any SDK components it offers to install.
4. Open the Terminal panel in Android Studio and run:
   - Windows: `.\gradlew.bat assembleDebug`
   - macOS or Linux: `sh ./gradlew assembleDebug`
5. When it prints `BUILD SUCCESSFUL`, the file is `app/build/outputs/apk/debug/app-debug.apk`.

If it says that Java or `JAVA_HOME` is missing, install JDK 17 or point `JAVA_HOME` to the JDK bundled with Android Studio. For any other error, give the complete message to your assistant.

## 3. Install it on the head unit

Do this with the car parked.

1. Copy the APK to a USB drive and plug it into the head unit.
2. Open the head unit's file manager and tap the APK.
3. If Android blocks it, allow that file manager to install unknown apps, then tap the APK again.
4. Open **Nimi Launcher**.

## 4. Configure it

Everything is inside Nimi's own **Settings**:

| What | Where |
| --- | --- |
| Language (English or Spanish) and units | General |
| Set as default launcher (opens with the home button) | General |
| Permissions | About and status > Permissions |
| Home layout and theme | Appearance |
| Navigation engine, Home and Work addresses | Navigation |
| Floating button, pinned apps, open at start | Apps |
| Maintenance records and OBD-II adapter | Vehicle |

Grant only the permissions you need:

- **Precise location**: speed, weather and navigation.
- **Notification access (media)**: shows and controls music from other apps.
- **Display over other apps**: floating button and open at start.
- **Contacts**, **Phone calls**, **Bluetooth**, **Music and audio files**: only for those features.

Try Nimi for a while before setting it as the default launcher.

## 5. What works without extra setup

Speedometer, trip timer, weather, radio, local music, controls for other music apps, themes, phone and app shortcuts work without keys. Weather and radio need an internet connection. Destinations open in an external navigation app such as Google Maps or Waze, which must be installed.

These need keys that are **added when the APK is built**. They cannot be typed into the installed app, so you must build it yourself (step 2):

| Extra | Needs |
| --- | --- |
| Built-in Google map and navigation | [Google Cloud project with billing](SETUP.md#3-google-maps-navigation-and-places). Google may charge for usage |
| Spotify library browsing | [Spotify developer app](SETUP.md#4-spotify) |
| Google sign-in | [Firebase project](SETUP.md#2-firebase-account-optional) |

Keep your keys private, and do not share an APK built with them.

## Common problems

| Problem | Try this |
| --- | --- |
| "App not installed" or "problem parsing the package" | Check the Android version (step 1) and copy the APK again. If another build of Nimi is installed, uninstall it first; this erases its settings |
| Notification access is greyed out (Android 13 or newer) | Open Android's app info for Nimi, tap the three-dot menu and choose Allow restricted settings |
| "This settings screen is not available on this device" | The head unit hides that page. Look in Nimi's Settings > Workarounds and in the unit's own settings |
| "Google Maps API key missing" | Expected without a key. Use the external navigation app |
| Speed shows nothing | Grant precise location and test outdoors with a clear view of the sky |
| You want your old home screen back | In Android's settings, find Default apps > Home app and choose the previous launcher, or uninstall Nimi |

Still stuck? [Open an issue](https://github.com/SumaqBrDev/Nimi-Car-Launcher/issues) with the head unit model, Android version and a photo of the message.
