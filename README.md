# Heavy

Makes short-video feeds physically harder to scroll. This is the **step 1 proof**: YouTube Shorts only, nothing saved. Every swipe makes the next one heavier.

## Build

Needs JDK 17 or newer and the Android SDK (platform 37.0, build-tools 36.0.0). Set `ANDROID_HOME`, then:

    ./gradlew testDebugUnitTest assembleRelease

The APK is `app/build/outputs/apk/release/app-release.apk`. To sign it with your own key, put `storeFile`, `storePassword`, `keyAlias` and `keyPassword` in `keystore.properties`; Git ignores that file and `*.jks`. Keep the key: an APK signed with another key cannot update the installed app. Without it the build uses your debug key.

## Install

- With a computer: turn on USB debugging, then `adb install -r app-release.apk`.
- On the phone: open the APK in the Files app and allow the install. Play Protect may object.

## Enable

1. Open Heavy, read what it does, and tap **Open accessibility settings**.
2. Choose Heavy and switch it on.
3. If Android says the setting is restricted: Settings > Apps > Heavy > ⋮ > **Allow restricted settings**, then repeat step 2.

## Turn off or uninstall

**Turn Heavy off** in the app, or the switch in accessibility settings. Uninstall it like any app, or `adb uninstall app.heavy`.

## How it works

- `feeds/YouTubeShorts.kt` finds the player by view ID. Update this file when a YouTube update breaks detection.
- `HeavyService` puts a transparent overlay over the video, leaving the button column, seek bar, bottom bar and screen edges free.
- `DragTracker` and `Effort` turn finger movement into effort. They are plain Kotlin with unit tests.
- `Weight.kt` holds the curve. `MAX` is the heaviest it gets.
- `PictureView` shows the drag. Android cancels every injected swipe while a real finger is on the screen, so the real video cannot move during a drag. Instead Heavy takes a picture of the YouTube window when you touch it and moves that, by less and less as the weight grows. The picture stays in graphics memory until the drag ends. This needs Android 14 or newer; on older versions the video stays still during a drag.
- When there is enough effort and the finger lifts, one swipe is sent. It starts in the uncovered button column, so the overlay cannot catch it.
- Taps are repeated below the overlay, which is untouchable for that moment. If the overlay still catches one, it is sent again.

**Leaving for another app.** Android sends no event when an app outside the service's package list opens. So while the overlay is up, and only then, the list is lifted and window events from all apps arrive. They only trigger a new check of what is in front. The list is put back when the overlay goes.

## Numbers from the phone

Heavy's main screen shows counters. With a computer: `adb shell dumpsys activity service app.heavy/.HeavyService`
