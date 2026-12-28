# Heavy

Makes YouTube Shorts, Instagram Reels and TikTok physically harder to scroll the longer you do it, until they stop. A personal Android app: Kotlin, no dependencies, no internet permission.

## How it behaves

- The first 10 swipes are free. Then the video follows your finger less and less, and after 40 more it cannot be scrolled forward at all.
- Swiping back is always free. Taps, double taps and long presses are passed on.
- Away from the feeds it gets one swipe lighter per minute. Closing the app, stopping Heavy or rebooting does not reset it.
- All three apps share one weight. All of these numbers are settings.

## Build

Needs JDK 17 or newer and the Android SDK (platform 37.0, build-tools 36.0.0). Set `ANDROID_HOME`, then:

    ./gradlew testDebugUnitTest assembleRelease

The APK is `app/build/outputs/apk/release/app-release.apk`. To sign it with your own key, put `storeFile`, `storePassword`, `keyAlias` and `keyPassword` in `keystore.properties`; Git ignores that file and `*.jks`. Keep the key: an APK signed with another key cannot update the installed app. Without it the build uses your debug key.

## Install, enable, uninstall

- With a computer: turn on USB debugging, then `adb install -r app-release.apk`. On the phone: open the APK and allow the install. Play Protect may object.
- Open Heavy, read what it does, and tap **Turn on in accessibility settings**. If Android says the setting is restricted: **Open app info** > ⋮ > **Allow restricted settings**, then try again.
- **Settings > Turn Heavy off** stops it. Uninstall it like any app, or with `adb uninstall app.heavy`.

## How it works

- `feeds/` has one small file per app that recognises its video feed by view ID. App updates will break these first.
- `Weight.kt` holds the curve and `Recovery.kt` the recovery. Recovery is worked out from saved times, nothing runs in between. It uses the time since boot, which cannot be changed, and the wall clock only across a reboot.
- `HeavyService` watches for a feed. During free swipes there is no overlay and videos are counted from scroll events. TikTok is the exception: some versions send no such events, so there the overlay counts from the start.
- When heavy, a transparent overlay covers the video but not the buttons, the seek bar, the bottom bar or the screen edges. Close to the full stop it covers the buttons too, or a drag there would still scroll. Their taps are passed on.
- `DragTracker` and `Effort` turn finger movement into effort. With enough of it, lifting the finger sends one swipe, which starts beside the overlay so that the overlay cannot catch it.
- `PictureView` shows the drag. Android cancels every injected swipe while a real finger is on the screen, so the real video cannot move during a drag. Heavy moves a picture of it instead, held in graphics memory until the drag ends. This needs Android 14; before that the video stays still during a drag.
- Taps are repeated below the overlay, which is untouchable for that moment. If it still catches one, the tap is sent again.

**Leaving for another app.** Android sends no event when an app outside the service's package list opens. So while a feed is open, and only then, the list is lifted and window events from all apps arrive. They only trigger a new check of what is in front. The list is put back when the feed closes. If anything is unclear, the overlay goes. A strip at the top or bottom, such as the status bar or a notification, does not count: the overlay makes room for it. **Settings > Test numbers** lists why the overlay went away, and how often.

## Measured

Release build on an Android 15 emulator with stand-in apps for the feeds, except where it says phone:

| | Target | Measured | Command |
|---|---|---|---|
| APK | under 1 MB | 91 KB | `ls -l app-release.apk` |
| Memory, settings closed | under 40 MB PSS | 15 to 16 MB | `adb shell dumpsys meminfo app.heavy` |
| CPU with nothing happening, 40 s | about 0% | 0 ticks | `utime + stime` in `/proc/<pid>/stat` |
| CPU while scrolling | under 3% | 32% of one core on a phone with 0.3, target missed | **Test numbers** in the app |
| Added tap delay | | not measured, the emulator is too slow | **Test numbers** in the app |

`adb shell dumpsys activity service app.heavy/.HeavyService` prints the same test numbers.

## Check on a phone

In each app: tap to pause, double tap to like, like and comment buttons, scrolling the comments, hold for speed, swipe back, share sheet. Then rotation, screen lock, an incoming call, split screen, pulling down notifications, and switching apps quickly. The overlay should never be in the way outside a video feed.
