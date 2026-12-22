# Living Room for Google TV

Living Room is a private Android TV app with voice search, live TV from your own playlist, and shortcuts to Sofa and SmartTube. It requires Chromecast with Google TV or another Android TV device running Android 8.0 or later.

## Install on Chromecast with Google TV

1. Open **Downloader by AFTVnews** on the Chromecast and enter this direct APK URL:

   ```text
   https://raw.githubusercontent.com/bunyu/LivingRoom/main/apk/LivingRoom-0.1.0.apk
   ```

   If prompted, allow Downloader to install unknown apps, then confirm **Install**. You can also [download the APK](https://raw.githubusercontent.com/bunyu/LivingRoom/main/apk/LivingRoom-0.1.0.apk) on another device and transfer it, or run `adb install -r apk/LivingRoom-0.1.0.apk` from the repository after connecting ADB.
2. Open **Living Room** from the TV app list and select **Search by voice**. Allow microphone access if prompted. Speak after the listening prompt. Select English or Vietnamese with the voice language button. Recognition uses the TV's speech service, which may process speech online.
3. Choose **Set playlist URL** and enter an HTTPS IPTV M3U URL. Search matches channel names. Press and hold OK on a channel to toggle it as a favorite. **Last channel** reopens the most recently played item and resumes on-demand playback if a position was saved.
4. Choose **Save a Sofa page** and enter a page address. **Reopen in Sofa** opens that exact address. Any video resume at that address depends on the website. You can also say “search Sofa for” followed by your query, or choose **Search the web in Sofa** from the search results.

Sofa and SmartTube are installed separately. The app works with D-pad navigation, including input from the Google TV phone remote. The system assistant button and phone microphone depend on the device and remote app. A typed search is available on the same screen.

Playlist URLs, favorites, and the saved Sofa page stay in app storage. The app loads your playlist directly and opens web searches in Sofa using Google Search. It has no account server or relay. This build accepts HTTPS URLs and does not bundle channels.

## APK checksum

SHA-256 for `apk/LivingRoom-0.1.0.apk`:

```text
726b0e35b8540986096044f993f5efbb1fc35f9a6d6e6cf92488f1f119e7874b
```

## Build from source

Use JDK 17 or newer and install Android SDK platform 35 and Build Tools 35.0.0. Configure the SDK in Android Studio or set its path with `ANDROID_HOME`. Run `./gradlew assembleDebug`. The output is `app/build/outputs/apk/debug/app-debug.apk`.

Android signs the debug build with the machine's debug key. For repeated personal releases, keep your own signing key so you can install updates over existing versions.
