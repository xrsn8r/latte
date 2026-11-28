# Latte

An iOS-style home screen for Android, built with Jetpack Compose. It uses the classic iOS frosted
blur (the gaussian "material" look from iOS 7–18), not Liquid Glass.

<p>
  <img src="docs/screenshots/home.png" width="200" alt="Home screen">
  <img src="docs/screenshots/folder.png" width="200" alt="Open folder">
  <img src="docs/screenshots/app_library.png" width="200" alt="App Library">
  <img src="docs/screenshots/context_menu.png" width="200" alt="Context menu">
</p>
<p>
  <img src="docs/screenshots/edit_mode.png" width="200" alt="Jiggle mode">
  <img src="docs/screenshots/spotlight.png" width="200" alt="Search">
  <img src="docs/screenshots/alert.png" width="200" alt="Remove app alert">
  <img src="docs/screenshots/settings.png" width="200" alt="Settings">
</p>

## Download

Grab the latest **`latte-x.y.z.apk`** from the [Releases page](../../releases/latest), open it on
your phone and allow installs from your browser if Android asks. Then press Home and choose
**Latte**. It runs on Android 8.0 or newer, and the blur needs Android 12 or newer.

Every release is signed with the same key, so newer versions install over older ones without
losing your layout. Each release also lists a `.sha256` checksum and the signing certificate's
fingerprint.

## Features

**Home screen**
- Paged grid (4×6 by default; 4×5, 5×6 and 5×5 also available). Icons fill each page left to right, top to bottom, with no gaps, like iOS.
- Icons are reshaped into the iOS continuous-corner squircle, whether the app ships an adaptive or a legacy icon.
- Page dots, plus a **Search** pill that shows when you aren't swiping.
- Red notification badges on apps and folders (needs notification access).
- Pressing Home closes whatever is open; pressing it again goes back to the first page.

**Fixed dock**
- Up to 4 apps or folders on a frosted bar that stays put while you swipe between pages.
- The dock blurs only the wallpaper, as on iOS, and slides away when you open the App Library.

**Jiggle mode (editing)**
- Long-press empty space, or long-press an icon and drag it, to start editing.
- Drag icons to reorder them. The others move aside with animation, and a full page pushes its last icon onto the next one.
- Hold an icon over another app to make a folder (it's named after the apps' shared category), or over a folder to add it.
- Drag to the screen edge to change page, or drop on a new empty page.
- Drag into or out of the dock, or out of a folder.
- Tap the **−** badge to choose "Remove from Home Screen" (the app stays in the App Library) or "Delete App".
- **Customize** and **Done** buttons sit in the status bar row.

**Folders**
- Frosted folder icons with a 3×3 preview.
- Folders open by zooming out of their icon over a blurred backdrop, with pages if they hold more than 9 apps.
- You can rename a folder in jiggle mode, or from its long-press menu.

**App Library (the app drawer)**
- Swipe left past your last page. The wallpaper blurs gradually as the library slides in.
- Groups are **Suggestions** (your most-used apps), **Recently Added**, then automatic categories: Social, Productivity & Finance, Utilities, Creativity, Entertainment, Information & Reading, Games, Health & Fitness, Shopping & Food, Travel, Education and Other.
- Each group is a tile showing 3 large icons and a cluster of small ones. Tap the cluster to open the whole category.
- Tap the search field for an alphabetical list with sticky letter headers and an A–Z scrubber.
- Long-press an app for Add to Home Screen, Share, App Info, Hide App or Delete App. Long-press and drag to place it on a home page.

**Long-press menus**
- The pressed icon lifts above a blurred screen and a frosted menu appears beside it.
- Menus show the app's own shortcuts (when Latte is your default launcher), then Share App, Edit Home Screen, App Info and Remove App.

**Search (Spotlight)**
- Swipe down on the home screen (you can switch this to pull down notifications instead).
- Shows Siri-style suggestions, a top hit and app results.
- Has a built-in calculator: `12*7`, `2^10`, `15%`.
- Includes Search Web and Search Play Store.

**Settings** (the *Latte Settings* app, or **Customize** in jiggle mode), styled as an iOS grouped list:
- Set as default Home app
- Wallpaper: built-in collection, a photo of your own, or the system wallpaper
- Hidden apps
- Grid size, app names on or off, Large Icons, and the Search button
- Where new apps go: Home Screen or App Library only
- Notification badges
- What swiping down does
- Appearance (Automatic/Light/Dark) and **Reduce Transparency**
- Reset Home Screen

## About the blur

Latte draws the wallpaper itself so it can blur it behind the dock, folders, menus and the App
Library. The blur uses [Haze](https://github.com/chrisbanes/haze) on top of `RenderEffect`, so it
needs Android 12 or newer. Older versions get translucent backgrounds instead.

Android 13 and later don't let apps read the system wallpaper. If you keep the system wallpaper,
Latte falls back as follows:
- Full-screen overlays use Android's window blur, on devices that support it.
- The dock and folder icons use a tinted translucent background.

For the full effect, use one of these:
- pick a wallpaper in **Latte Settings → Wallpaper** (built-in or your own photo; it can be applied to the lock screen too), or
- tap **Allow Wallpaper Access** there to let Latte read the system wallpaper.

## Building

You need JDK 17 or newer and the Android SDK (platform 36).

```bash
./gradlew assembleDebug          # app/build/outputs/apk/debug/app-debug.apk
./gradlew installDebug           # install on a connected device
./gradlew testDebugUnitTest      # unit tests (layout logic, calculator)
```

After installing, press Home and choose **Latte**, or open *Latte Settings* and tap
**Set as Default Home App**.

Locally, `assembleRelease` produces a minified APK signed with the debug key. Builds that are
actually distributed come from CI, as described below.

## Releasing

Two GitHub Actions workflows live in `.github/workflows/`:

- **CI** (`ci.yml`) runs on every push and pull request. It runs the unit tests, lint and a debug
  build, and attaches `app-debug.apk` to the run as an artifact.
- **Release** (`release.yml`) runs when you push a `v*` tag. It builds a minified APK, signs it with
  your release key, checks the signature, and publishes `latte-<version>.apk` plus a checksum on
  the Releases page.

### One-time setup: the signing key

Run this on your own computer (it needs a JDK; the GitHub CLI is optional):

```bash
scripts/create-signing-key.sh
```

The script creates `latte-release.jks`. If `gh` is signed in, it uploads the key to the repository
as Actions secrets. Otherwise it prints the four secrets to add under **Settings → Secrets and
variables → Actions**:

| Secret | Value |
| --- | --- |
| `LATTE_KEYSTORE_BASE64` | `base64 < latte-release.jks \| tr -d '\n'` |
| `LATTE_KEYSTORE_PASSWORD` | the password you chose |
| `LATTE_KEY_ALIAS` | `latte` |
| `LATTE_KEY_PASSWORD` | the same password |

Back up `latte-release.jks` and its password, for example in a password manager. Android only
installs an update if it's signed with the same key, so if you lose the key, existing users have to
uninstall Latte before they can install a new version.

### Cutting a release

```bash
git tag v0.1.0
git push origin v0.1.0
```

The version name comes from the tag. The version code is computed as
`major×1,000,000 + minor×1,000 + patch`, so every newer tag installs as an upgrade. Tags with a
suffix, such as `v0.2.0-beta.1`, are published as pre-releases.

### Screenshots

`scripts/screenshots.sh` renders the screens above with Robolectric, using fake apps and real blur.
Set `ROBOLECTRIC_DEPS` to a folder of pre-downloaded `android-all-instrumented` jars to run it
offline.

## Project layout

```
app/src/main/java/app/latte/
  LatteApp.kt              repositories + layout sync on install/uninstall
  MainActivity.kt          the HOME activity; window blur fallback; Home-button handling
  LauncherViewModel.kt     UI state: edit mode, folders, menus, alerts, launching
  data/
    AppRepository.kt       LauncherApps queries, squircle icon cache, shortcuts
    HomeLayout.kt          serializable layout model + pure LayoutOps (unit tested)
    LayoutRepository.kt    JSON persistence, first-run layout, new-app placement
    Categories.kt          App Library categorisation
    Wallpapers.kt          system / photo / preset wallpapers
    Settings.kt, UsageTracker.kt, Badges.kt
  ui/
    Look.kt                materials (blur styles), metrics, frosted() modifier
    home/                  pager, grid, dock, drag & drop controller
    library/               App Library and its search list
    overlay/               folder, context menu, alerts, drag layer
    search/                Spotlight + calculator
    settings/              settings activity and iOS list components
```

## Not yet implemented

- Widgets (an AppWidgetHost on home pages and a widget picker)
- Landscape and tablet layouts (the home screen runs in portrait)
- Themed or monochrome icons, and icon packs
