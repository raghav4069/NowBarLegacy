# One UI Now Bar – Legacy Edition

Bottom-centre "Now Bar" pill for the lock screen of a Galaxy J8 (Android 10, One UI 2). No root. Kotlin, zero third-party dependencies.

## STATUS — read first
This source was written without access to an Android SDK or a device, so **it has not been compiled or run**.
Expect to fix a few compile errors on first build, and treat the lock-screen behaviour as unverified until you test it
on the J8 (checklist below).

## Honest limitation (Android 10)
`TYPE_APPLICATION_OVERLAY` windows are drawn *below* the keyguard on Android 8+. A real overlay on the secure lock screen
is not possible without root / system privileges, and this app will not replace or imitate the lock screen.

Closest permitted alternative implemented:
1. **LockPillActivity** – a small, non-focusable, `showWhenLocked` window at the bottom-centre, launched when the screen
   turns on while locked. It never dismisses the keyguard itself. "Open" calls `KeyguardManager.requestDismissKeyguard`
   (the system PIN/fingerprint UI) and only then fires the target intent. Touching anywhere outside the pill hides it.
2. **Ongoing notification** (always works) mirroring the top activity, with chronometer, public on the lock screen.

`SYSTEM_ALERT_WINDOW` is requested only because Android 10 exempts such apps from the background-activity-start block;
no overlay is drawn. No AccessibilityService is used (nothing here needs one).

## Build
Requires Android Studio (Hedgehog+) or JDK 17 + Android SDK 34.
- Android Studio: File ▸ Open this folder ▸ Sync ▸ Build ▸ Build APK(s).
- CLI (first time: `gradle wrapper --gradle-version 8.2`, since the wrapper jar is not included):
  - Debug:   `./gradlew assembleDebug`   → `app/build/outputs/apk/debug/app-debug.apk`
  - Release: `./gradlew assembleRelease` → `app/build/outputs/apk/release/app-release.apk`
    Copy `keystore.properties.example` to `keystore.properties` to sign with your own key; without it the release APK is
    signed with the debug key (fine for sideloading).
- Install: `adb install -r app-debug.apk` (or copy to the phone; allow unknown sources).

## First run on the J8
1. Open the app → grant **Notification access**, **Display over other apps**, **Phone permissions**.
2. Request the battery exemption and remove the app from Device care ▸ Sleeping apps.
3. Use "Preview pill now" after starting the stopwatch to see the UI without locking the phone.

## What each activity uses
| Activity | Source |
|---|---|
| Calls | `PhoneStateListener` (+ `TelecomManager` for Answer/Decline/End). Timer starts at off-hook. |
| Music | `MediaSessionManager` active sessions, `MediaController` transport controls |
| Stopwatch / timer | Own engine, wall-clock persisted, `AlarmManager` for the finish alert |
| Navigation | Ongoing notifications from Maps/Waze/`CATEGORY_NAVIGATION` (best effort: text depends on the app) |
| Sports | Manual teams/score entered in the app (no live feed) |
| Charging | `ACTION_BATTERY_CHANGED` + `BatteryManager.computeChargeTimeRemaining` |
| Other | Ongoing notifications from apps you tick in the app |

Privacy: text taken from other apps' notifications is hidden on the lock screen (app name only, no action buttons) unless you enable it.

## Android 10 test checklist (do before trusting it)
- [ ] Debug APK installs and launches on SM-J810G.
- [ ] Service survives screen off for 30+ min with battery exemption on.
- [ ] Stopwatch/timer show in pill; timer alert fires with screen off.
- [ ] Music play/pause/next from the pill (Spotify/YT Music).
- [ ] Call: pill shows state; End call works; call UI is not obstructed.
- [ ] Plug/unplug charger updates the pill.
- [ ] Locked + screen on: pill appears at bottom-centre **and the normal lock screen is still visible and swipe-to-unlock still works.** If Samsung's keyguard is hidden behind the pill, turn the pill switch off and rely on the notification.
- [ ] "Open" shows the PIN/fingerprint prompt before the target app opens.
