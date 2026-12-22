# Living Room for Google TV

Living Room is an Android TV dashboard with a featured Sofa card, voice search, an installed-apps grid, and live TV grouped by category. It requires Chromecast with Google TV or another Android TV device running Android 8.0 or later.

## Install on Chromecast with Google TV

1. Open **Downloader by AFTVnews** on the Chromecast and enter this direct APK URL:

   ```text
   https://raw.githubusercontent.com/bunyu/LivingRoom/main/apk/LivingRoom-0.2.0.apk
   ```

   If prompted, allow Downloader to install unknown apps, then confirm **Install**. You can also [download the APK](https://raw.githubusercontent.com/bunyu/LivingRoom/main/apk/LivingRoom-0.2.0.apk) on another device and transfer it, or run `adb install -r apk/LivingRoom-0.2.0.apk` from the repository after connecting ADB.
2. Open **Living Room** from the app list. Select **Search by voice** and allow microphone access if prompted. Say a channel name, “SmartTube,” or “search Sofa for” followed by a query. Choose English or Vietnamese under **Settings → Voice language**.
3. Open **Live TV → Import catalog** to select a WorldTivi JSON export from a device file picker, or use **Settings → Set HTTPS playlist URL** for a separate M3U playlist. Use **Categories** to filter the list. Hold **OK** to toggle a favorite.
4. Save an HTTPS page under **Settings → Save or edit Sofa page**. The featured **Reopen in Sofa** button opens that address. Playback position depends on the website. **Last channel** opens the most recently played item.

Sofa and SmartTube are installed separately. The in-app microphone uses the TV’s speech service, which may process speech online. Availability of the system Assistant button and the phone microphone depends on the device and remote app.

The public APK imports catalogs locally. It contains no playlist from the submitted export. Catalog import reads the M3U entries and categories, without running resolver scripts embedded in the JSON or importing EPG data. Imported HTTP streams are supported. Entries may be unavailable because of expired URLs, regional restrictions, or site requirements. Known VTV web pages open in Sofa when a direct stream is unavailable.

Hero background [from Unsplash](https://images.unsplash.com/photo-1470770841072-f978cf4d019e).

## APK checksum

SHA-256 for `apk/LivingRoom-0.2.0.apk`:

```text
7aec1b93a057a483591071f51ea30514420dab3c1ef29fbc9e1e9f5852e23764
```

## Build from source

Use JDK 17 or newer and install Android SDK platform 35 and Build Tools 35.0.0. Configure the SDK in Android Studio or set its path with `ANDROID_HOME`. Run `./gradlew assembleDebug`. The output is `app/build/outputs/apk/debug/app-debug.apk`.

Android signs the debug build with the machine's debug key. For repeated personal releases, keep your own signing key so you can install updates over existing versions.
