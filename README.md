# Strata

An Android home screen for people who want to control all of it. Android 8.0 and up, Kotlin and Compose, no internet permission.

## What it does

**Home.** Free grid with live drag preview, folders, smart folders that fill themselves, widget stacks, multi-select, page overview, ten page transitions, optional looping, multi-page dock, Today page and app library page. Every layout change can be undone and redone. An optional **letter strip** on either edge reaches any app with one thumb.

**Icons.** 15 shapes and nine styles (original, themed, glass, duotone, wireframe, text only and more) applied to any app, with icon pack support, per-app icons and names. Clock and calendar icons show the real time and date in every style.

**App drawer.** Grid, list, pages, library or words. Tags, categories, hidden apps, fast scroll.

**Search.** Apps, shortcuts, contacts, launcher actions, launcher settings, Android settings, calculator, unit conversion and web prefixes, all from one field. Typed commands act at once: `timer 10`, `alarm 7:30`, `focus 25`, `todo buy milk`, `note …`, `days until 25 dec`, `roll 2d6`, `uninstall maps`, `hide`, `lock`, `edit` or `info` plus an app, and `call alex`.

**Gestures.** One- and two-finger swipes, pinch, spread, rotate, double tap, and gestures on individual icons. Each can run any of over 60 launcher actions. The **radial menu** puts eight of them around your finger. **Macros** run several in order, with waits. **Drawn gestures** run anything from a letter or shape you draw.

**Widgets.** Any Android widget, plus 26 built in, among them a checklist, habit tracker, world clock, people, counter, stopwatch, moon phase and notification list. The Template widget has its own small formula language for live text and gauges.

**Scenes and automation.** A scene is a whole home screen. Switch by gesture, or on time, unlock, charger, battery level, battery saver, headphones, Wi-Fi or opening an app. Any trigger can be limited to certain days and hours, and rules can also draw a new wallpaper.

**Focus and privacy.** Lock an app behind your screen lock, hide it, or add a pause before it opens. Focus sessions hold back the apps you call distracting, and daily limits ask before you go past them. All of this applies to apps opened from Strata, not from elsewhere in Android. **Clean up** lists apps you installed and stopped using.

**Studio.** 132 settings, searchable and previewed live, six complete starting looks, saved looks of your own, a random look generator, theme codes you can paste to share, and backup to a file. **Time machine** keeps a copy for each of the last days you changed something, so you can go back.

## Install

Download the APK from [Releases](../../releases) on the phone, open it, and allow installs from that source. Then press Home and choose Strata.

The APK is signed with a **debug key**, which is fine for your own phone and not for the Play Store. Create a release key before distributing it, and keep that key: updates must be signed with the same one.

## Permissions

Asked for only when you use the feature that needs it.

| Access | Used for |
|---|---|
| See installed apps | Listing apps. Required for a launcher |
| Notification access | Badges and the now-playing widget |
| Accessibility service | Lock screen, recents and similar system buttons. It does not read the screen |
| Contacts, calendar | Contact search, agenda widget. The People widget needs neither |
| Network state | Wi-Fi automation. It says whether there is Wi-Fi and does not allow internet access |
| Screen lock and fingerprint | Opening locked apps |
| Usage access | Screen time, daily limits and Clean up |
| Modify system settings | Brightness and rotation in the control panel |

There is no internet permission, so the launcher itself cannot send anything off the phone. Web searches open in your browser.

## Build

Needs JDK 17+ and the Android SDK (platform 36).

```
./gradlew :app:assembleRelease        # app/build/outputs/apk/release/
./gradlew :app:testDebugUnitTest      # logic and interface tests, pictures in app/build/shots
```

### Automatic builds

Every push to `main` and every pull request is tested and built by GitHub (`.github/workflows/build.yml`). Each push to `main` also replaces the **Latest build** release, once the signing key is set up:

1. In the repository, open Settings, Secrets and variables, Actions, New repository secret.
2. Name it `SIGNING_KEY` and paste the whole contents of the signing key text file (the keystore in base64).

Without it, every change is still tested and built, but nothing is published. Never commit the key.

## Where things are

In `app/src/main/kotlin/app/strata/launcher`:

- `Prefs.kt`: every setting. One declaration gives storage, the Studio control, search, undo and theme codes.
- `Actions.kt`: everything a gesture, icon or rule can run.
- `Core.kt`: state, saving, undo, scenes, rules.
- `GridOps.kt`: placement rules, free of Android code.
- `Icons.kt`, `Contours.kt`, `Template.kt`: icon engine, wallpaper generator, widget formulas.
- `ui/`: the screens.

## Limits set by Android

- Recents and the gesture that opens it belong to the phone's own launcher. No third-party launcher can replace them.
- On some phones, gesture navigation animations are less smooth with any third-party launcher.
- Automation runs while Strata is the home app.

Fonts are under the SIL Open Font License, see `licenses/`.
