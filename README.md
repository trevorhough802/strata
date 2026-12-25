# Strata

An Android home screen for people who want to control all of it. Android 8.0 and up, Kotlin and Compose, no internet permission.

## What it does

**Home.** Free grid with live drag preview, folders, smart folders that fill themselves, widget stacks, multi-select, page overview, ten page transitions, optional looping, multi-page dock, Today page and app library page. Every layout change can be undone and redone.

**Icons.** 15 shapes and nine styles (original, themed, glass, duotone, wireframe, text only and more) applied to any app, with icon pack support, per-app icons and names.

**App drawer.** Grid, list, pages, library or words. Tags, categories, hidden apps, fast scroll.

**Search.** Apps, shortcuts, contacts, launcher actions, launcher settings, Android settings, calculator, unit conversion and web prefixes, all from one field.

**Gestures.** One- and two-finger swipes, pinch, spread, rotate, double tap, and gestures on individual icons. Each can run any launcher action.

**Widgets.** Any Android widget, plus 15 built in. The Template widget has its own small formula language for live text and gauges.

**Scenes and automation.** A scene is a whole home screen. Switch by gesture, or on time, charger, battery level or headphones.

**Focus and privacy.** Lock an app behind your screen lock, hide it, or add a pause before it opens. The lock applies to apps opened from Strata, not from elsewhere in Android.

**Studio.** 120 settings, searchable and previewed live, six complete starting looks, theme codes you can paste to share, and backup to a file.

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
| Contacts, calendar | Contact search, agenda widget |
| Usage access | Screen time |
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

Without it, builds still run and the APK is attached to the run, but it has a throwaway signature and is not published. Never commit the key.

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
