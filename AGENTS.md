# Instructions for AI agents

Nimi Car Launcher is an Android launcher for car head units. It is published as source code only: **every user builds and signs a personal APK**. There is no APK to download, and nobody shares keys.

Pick the job that matches the request:

- **The user wants to use the app** (build, install, configure or update it): follow this file from top to bottom.
- **The user wants to change the code or contribute**: go to [Working on the code](#working-on-the-code).

## How to work with the user

Assume a complete beginner who has never opened a terminal.

1. Speak the user's language. Avoid jargon, or explain it in a few words.
2. **Do everything you can yourself.** Run the commands, create the files and read the errors. Ask the user only for what needs their hands, their accounts or their decision.
3. When the user has to act, give **one step at a time**: the exact link, the exact button and what they should see afterwards. Wait for confirmation.
4. Verify every step with its **Check** before moving on. Do not continue after a failed check.
5. Ask before installing software, spending money or uninstalling anything.
6. **Build first without optional keys.** Offer them once the basic app works, or earlier if the user asks.
7. Tool versions and web consoles change. If a screen or command differs from this file, check the official documentation instead of guessing, and say so.

**If you cannot run commands** (a web chat, for example), say so at the start. Give the user each command to paste, tell them where to paste it and ask for the output. Suggest an agent that can use their computer, such as Claude Code or Codex, because it can do most of this alone.

### Secrets

- Never ask for passwords or keys in the chat, and never print them. Have the user type or paste them directly into the file; open it for them.
- To check a value, report only whether it is set.
- Never commit `local.properties`, `keystore.properties`, `app/google-services.json` or any `.jks` file. Git already ignores them; do not change that.
- Never publish or send the finished APK to anyone. It contains the user's keys.

### Who does what

| Task | Agent | User |
| --- | --- | --- |
| Install tools, download the source, create files, build, verify | Yes | Approves installation prompts |
| Accept the Android SDK license | Runs the command | Reads and accepts |
| Create the signing key | Yes | Backs it up |
| Google Cloud, Firebase and Spotify accounts | Guides, and runs the CLI after sign-in | Signs in, adds billing, accepts terms |
| Copy the APK to a USB drive | Yes, if the drive is connected | Plugs it in |
| Install and grant permissions on the head unit | Guides (or uses `adb`) | Taps the screen |

### Where each file goes

`<project>` is the folder that contains `settings.gradle.kts`.

| File | Location | Required | Purpose |
| --- | --- | --- | --- |
| `local.properties` | `<project>/local.properties` | Yes | Android SDK path and optional keys |
| `keystore.properties` | `<project>/keystore.properties` | Yes, for the signed build | Path and passwords of the signing key |
| `release.jks` | **Outside** the project, for example `Nimi-keys` in the user's home folder | Yes, for the signed build | The user's signing key |
| `google-services.json` | `<project>/app/google-services.json` | No | Google sign-in through Firebase |

## Step 0. Ask these questions

Ask them one at a time:

1. What Android version does the car screen report (Settings > About)? It must be **10 or newer**, on a device that can install apps. A factory screen that only offers Android Auto or CarPlay will not work: stop here.
2. Is Nimi already installed on it? If so, updates need the same signing key. See [Updating](#updating).
3. After the basic app works, do they want the map inside Nimi or their Spotify library? Explain the cost from [Step 5](#step-5-optional-keys) first.

Detect the operating system, the free disk space (about 10 GB is comfortable) and the installed tools yourself.

## Step 1. Install the tools

Variables such as `$sdk`, `JAVA_HOME` and `NIMI_PASS` last only for one terminal session. If your tool opens a new session for each command, set them again every time.

Needed: Git, JDK 17 and the Android SDK with `platforms/android-36`, `build-tools/36.0.0` and `platform-tools`. Reuse what is already installed. Android Studio is not required; if it is present, its SDK and its bundled JDK (`jbr` folder) work.

### Windows (PowerShell)

```powershell
winget install --id Git.Git -e
winget install --id EclipseAdoptium.Temurin.17.JDK -e
```

Open a new terminal afterwards, then set these for the session:

```powershell
$env:JAVA_HOME = (Get-ChildItem 'C:\Program Files\Eclipse Adoptium\jdk-17*' | Select-Object -Last 1).FullName
$sdk = 'C:\Android\sdk'
```

Use an SDK path **without spaces**; user folders with a space in the name break some SDK scripts. Download the command line tools:

```powershell
New-Item -ItemType Directory -Force "$sdk\cmdline-tools" | Out-Null
$zip = "$env:TEMP\commandlinetools.zip"; $tmp = "$env:TEMP\nimi-clt"
curl.exe -L -o $zip https://dl.google.com/android/repository/commandlinetools-win_latest.zip
Expand-Archive $zip $tmp -Force
Move-Item "$tmp\cmdline-tools" "$sdk\cmdline-tools\latest"
```

The user must read and accept the licenses, so have them run this in their own terminal window (set `JAVA_HOME` there too) and answer `y`:

```powershell
C:\Android\sdk\cmdline-tools\latest\bin\sdkmanager.bat --licenses
```

Then install the packages:

```powershell
& "$sdk\cmdline-tools\latest\bin\android.exe" --sdk=$sdk sdk install platform-tools platforms/android-36 build-tools/36.0.0
```

Do not install packages with `sdkmanager.bat` from PowerShell: it splits names such as `platforms;android-36` at the semicolon, installs nothing and still reports success.

### macOS and Linux

Install Git and JDK 17 with the system's package manager (macOS: `brew install git temurin@17`, then `export JAVA_HOME=$(/usr/libexec/java_home -v 17)`). Download `commandlinetools-mac_arm64_latest.zip` (Apple silicon), `commandlinetools-mac_x86_64_latest.zip` (Intel) or `commandlinetools-linux_latest.zip` from `https://dl.google.com/android/repository/`, and place its contents in `$HOME/Android/sdk/cmdline-tools/latest`. Then:

```bash
SDK="$HOME/Android/sdk"
"$SDK/cmdline-tools/latest/bin/sdkmanager" --licenses     # the user reads and accepts
"$SDK/cmdline-tools/latest/bin/sdkmanager" "platform-tools" "platforms;android-36" "build-tools;36.0.0"
```

If `sdkmanager` is no longer available, use the `android sdk install` command shown for Windows.

**Check:** the folders `platforms/android-36` and `build-tools/36.0.0` exist inside the SDK, and `java -version` from `JAVA_HOME` reports 17 or the Android Studio JDK.

## Step 2. Download the source

Use a short path outside OneDrive, Dropbox or similar.

```powershell
git clone https://github.com/SumaqBrDev/Nimi-Car-Launcher.git C:\Nimi      # macOS and Linux: ~/Nimi
```

**Check:** `settings.gradle.kts` is in that folder. Run every following command from it.

## Step 3. Create `local.properties`

Create it with the SDK path, using forward slashes. Every other key is optional and can stay empty.

```properties
sdk.dir=C:/Android/sdk
MAPS_API_KEY=
SPOTIFY_CLIENT_ID=
posthog.apiKey=
```

Write it as **UTF-8 without BOM**. Windows PowerShell's `Out-File` and `>` do not do that and make Gradle ignore the file; use your own file tool or `[IO.File]::WriteAllText`.

## Step 4. Create the user's signing key

Do this once. Android accepts an update only if it is signed with the same key, so **never recreate or overwrite an existing key**. The scripts stop if one exists. They generate a random password and store it in `keystore.properties` without showing it.

Windows (PowerShell, from the project folder, with `JAVA_HOME` set):

```powershell
$dir = "$HOME\Nimi-keys"; $jks = "$dir\release.jks"
if ((Test-Path $jks) -or (Test-Path keystore.properties)) { throw 'A signing key already exists. Reuse it.' }
New-Item -ItemType Directory -Force $dir | Out-Null
$bytes = New-Object byte[] 24
[Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
$env:NIMI_PASS = -join ($bytes | ForEach-Object { $_.ToString('x2') })
& "$env:JAVA_HOME\bin\keytool.exe" -genkeypair -keystore $jks -alias nimi -keyalg RSA -keysize 4096 -validity 10000 -dname 'CN=Nimi personal build' -storepass:env NIMI_PASS -keypass:env NIMI_PASS
$text = "storeFile=$($jks -replace '\\','/')`nstorePassword=$env:NIMI_PASS`nkeyAlias=nimi`nkeyPassword=$env:NIMI_PASS`n"
[IO.File]::WriteAllText("$PWD\keystore.properties", $text)
```

macOS and Linux:

```bash
dir="$HOME/Nimi-keys"; jks="$dir/release.jks"
if [ -e "$jks" ] || [ -e keystore.properties ]; then echo "A signing key already exists. Reuse it."; else
  mkdir -p "$dir"
  export NIMI_PASS="$(openssl rand -hex 24)"
  "$JAVA_HOME/bin/keytool" -genkeypair -keystore "$jks" -alias nimi -keyalg RSA -keysize 4096 -validity 10000 \
    -dname 'CN=Nimi personal build' -storepass:env NIMI_PASS -keypass:env NIMI_PASS
  printf 'storeFile=%s\nstorePassword=%s\nkeyAlias=nimi\nkeyPassword=%s\n' "$jks" "$NIMI_PASS" "$NIMI_PASS" > keystore.properties
  chmod 600 keystore.properties "$jks"
fi
```

**Check:** both files exist. Then tell the user to back up `release.jks` **and** `keystore.properties` together somewhere private, such as a personal USB drive or a password manager. Without them they can never update the app without losing its settings.

Go to [Step 6](#step-6-build) to get a working app first. Come back to Step 5 only for the extras the user wants.

## Step 5. Optional keys

Keys are compiled into the APK. After adding any of them, repeat Steps 6 and 7; the new APK installs over the old one.

| Extra | What it adds | Without it | Cost and requirements |
| --- | --- | --- | --- |
| Google Maps | Map, search and guidance inside Nimi | Destinations open in Google Maps or Waze | Google Cloud account with a **payment method**; Google may charge for usage |
| Spotify | Browse the user's library | Playback controls still work | The user who creates the Spotify app needs **Premium** |
| Firebase | Google sign-in and a monthly navigation count | Account section hidden | Little benefit for one person: recommend skipping it |
| PostHog | Usage analytics | Nothing is sent | For developers: recommend skipping it |

### SHA-1 of the signing key

Google needs it for Maps and Firebase. With `NIMI_PASS` still set from Step 4 (otherwise load it from `keystore.properties` without printing it):

```powershell
& "$env:JAVA_HOME\bin\keytool.exe" -list -v -keystore "$HOME\Nimi-keys\release.jks" -alias nimi -storepass:env NIMI_PASS | Select-String 'SHA1:'
```

The SHA-1 is not secret. The package name is always `com.antigravity.nimilauncher`.

### Google Maps

Before starting, tell the user that Google asks for a card, that usage beyond the free allowance is charged to them, and that you will help them set a budget alert. Continue only if they agree.

1. **User:** sign in at <https://console.cloud.google.com>, create a project (for example "Nimi") and link a billing account at <https://console.cloud.google.com/billing>. Without billing the map stays black.
2. **Agent, if the user agrees to install the Google Cloud CLI** (`winget install --id Google.CloudSDK -e`): the user signs in through the browser with `gcloud auth login`, then run the following. Quote the arguments that contain commas in PowerShell.

   ```bash
   gcloud services enable apikeys.googleapis.com maps-android-backend.googleapis.com places.googleapis.com navigationsdk.googleapis.com --project PROJECT_ID
   gcloud services api-keys create --project PROJECT_ID --display-name "Nimi" "--allowed-application=sha1_fingerprint=SHA1,package_name=com.antigravity.nimilauncher" "--api-target=service=maps-android-backend.googleapis.com" "--api-target=service=places.googleapis.com" "--api-target=service=navigationsdk.googleapis.com"
   ```

   The second command can print the key, so capture its output instead of displaying it. Find the key's resource name with `gcloud services api-keys list`, read the value with `gcloud services api-keys get-key-string KEY_NAME` and write it straight into `local.properties`.
3. **Without the CLI**, guide the user through the console:
   - APIs & Services > Library: enable **Maps SDK for Android**, **Places API (New)** and **Navigation SDK for Android**.
   - APIs & Services > Credentials > Create credentials > API key.
   - Edit the key. Application restrictions: **Android apps**, with the package name and the SHA-1. API restrictions: only those three APIs.
   - Open `local.properties` for the user so they paste the key after `MAPS_API_KEY=`.
4. **User:** create a budget with an alert at Billing > Budgets & alerts. An alert warns; it does not stop charges.

**Check:** `MAPS_API_KEY` is set (do not print it). After installing, the map shows streets. A black map means billing is not linked, an API is not enabled, or the SHA-1 or package does not match.

### Spotify

1. **User:** open <https://developer.spotify.com/dashboard>, sign in and choose **Create app**.
2. Any name and description. Redirect URI, exactly: `nimilauncher://spotify-callback`. API: **Web API**. Accept the terms and save.
3. Copy the **Client ID** into `local.properties` after `SPOTIFY_CLIENT_ID=`. The client secret is not used: never copy it.
4. If someone else will sign in, add their account under User Management.

**Check:** after installing, Music > Spotify > **Connect Spotify** opens the login page and returns to Nimi.

### Firebase and PostHog

Only if the user insists. Follow [docs/SETUP.md](docs/SETUP.md#2-firebase-account-optional), using the SHA-1 from above, and place the downloaded file at `app/google-services.json`.

## Step 6. Build

```powershell
.\gradlew.bat :app:assembleRelease --no-daemon      # macOS and Linux: sh ./gradlew :app:assembleRelease --no-daemon
```

The first build downloads several hundred MB and can take many minutes. Tell the user so, and allow a timeout of at least 20 minutes or run it in the background. Keep `--no-daemon`: without it, Gradle leaves a process running that can hang an agent's terminal on Windows after the build has finished.

**Check:** it prints `BUILD SUCCESSFUL`, and the signature is valid:

```powershell
& "$sdk\build-tools\36.0.0\apksigner.bat" verify --print-certs app\build\outputs\apk\release\app-release.apk
```

The certificate must be `CN=Nimi personal build` (or the user's own key). If the file is called `app-release-unsigned.apk`, `keystore.properties` was missing or in the wrong folder: redo Step 4.

## Step 7. Install on the head unit

With the car parked:

1. Copy `app-release.apk` to a USB drive, renamed to `Nimi.apk`. If the drive is connected to the computer, do it yourself after confirming the drive letter with the user.
2. **User:** plug it into the head unit, open the file manager and tap `Nimi.apk`.
3. **User:** if Android blocks it, allow the file manager to install unknown apps and tap the APK again.
4. **User:** open **Nimi Launcher**.

If the head unit has USB or wireless debugging and the user wants it, you can install with `adb install -r` instead.

**If Android reports a signature conflict**, stop. Uninstalling erases Nimi's settings, trips and maintenance records. First look for the original signing key; uninstall only if the user accepts the loss.

## Step 8. Configure

Guide the user on the head unit with [section 4 of the user guide](docs/USER_GUIDE.md#4-configure-it), one item at a time: language, permissions, layout and theme, navigation app. Set Nimi as the default launcher last, once they are happy with it. Use the menu names from that guide; the head unit's own system menus vary by brand.

**Finished when** the speedometer reacts outdoors, a destination opens in the chosen navigation app, and the user knows where their signing key backup is.

## Updating

1. In the project folder run `git pull`. The private files stay in place.
2. Confirm that `keystore.properties` and the `.jks` file it names still exist. On a new computer, restore both from the backup and correct `storeFile`.
3. Repeat Steps 6 and 7. Install over the existing app; do not uninstall it.

## Troubleshooting

| Symptom | Cause and fix |
| --- | --- |
| `JAVA_HOME is not set` or an unsupported Java version | Set `JAVA_HOME` to JDK 17 in the same terminal |
| `SDK location not found` | `local.properties` is missing, in the wrong folder, or was saved with a BOM |
| Licenses not accepted | The user runs `sdkmanager --licenses` |
| Package `platforms` or `android-36` not found | `sdkmanager.bat` was called from PowerShell. Use `android.exe sdk install` |
| Out of memory while building | Close other programs. The build uses up to 3 GB, set in `gradle.properties` |
| The build finished but the command never returns | Gradle's background process holds the output. Run with `--no-daemon` |
| `Filename too long` | Move the project to a shorter path |
| Keystore was tampered with, or password incorrect | `keystore.properties` does not match the `.jks`. Restore both from the backup |
| "App not installed" on the head unit | Android older than 10, a damaged copy or a different signature |
| "Google Maps API key missing" | Expected without a key. Use the external navigation app or do Step 5 |

More problems on the head unit are covered in the [user guide](docs/USER_GUIDE.md#common-problems). If nothing helps, prepare an issue for <https://github.com/SumaqBrDev/Nimi-Car-Launcher/issues> with the error, Android version and head unit model, **after removing keys and personal data**, and let the user review it before posting.

## Working on the code

- Read [CONTRIBUTING.md](CONTRIBUTING.md) and [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) first.
- Kotlin and Jetpack Compose, package `com.antigravity.nimilauncher`. Code, comments and documentation are in English. UI strings go in both `values` and `values-es`.
- The build must keep working with no keys, no `keystore.properties` and no `google-services.json`.
- Before proposing a change, run `./gradlew :app:testDebugUnitTest :app:assembleDebug`.
- License: AGPL-3.0 or commercial. Anyone who distributes a modified version must publish its source.
