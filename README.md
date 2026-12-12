<p align="center"><img src="fastlane/metadata/android/en-US/images/icon.png" alt="OpenNavBar icon" width="128"></p>

# OpenNavBar

**A customizable on-screen navigation bar for Android, forked and adapted to my own needs.**

[![Build APK](https://github.com/HyperCriSiS/OpenNavBar/actions/workflows/build-apk.yml/badge.svg)](https://github.com/HyperCriSiS/OpenNavBar/actions/workflows/build-apk.yml)
[![Release](https://img.shields.io/github/v/release/HyperCriSiS/OpenNavBar?label=Release)](https://github.com/HyperCriSiS/OpenNavBar/releases/latest)
[![License](https://img.shields.io/github/license/HyperCriSiS/OpenNavBar)](LICENSE)
[![Android](https://img.shields.io/badge/Android-7.0%2B-3DDC84?logo=android&logoColor=white)](#-installation)

This is an independent fork of [OpenNavBar by ItsZariep](https://codeberg.org/ItsZariep/OpenNavBar). It started from release 0.0.6 and is developed on its own from there. It draws its own navigation bar over the system one and lets you choose what every tap, long press and swipe does. I use it daily and adapted it to my own needs, wherever the original got in my way: the bar no longer gets stuck hidden, app switching works in both directions, and the keyboard can be switched from the bar.

It is not a drop-in update for the original app. It is signed with a different key, so it cannot be installed over a copy from Codeberg, IzzyOnDroid or Obtainium. Upstream changes after 0.0.6 are not pulled in automatically.

> [!IMPORTANT]
> OpenNavBar runs as an accessibility service. Android switches that service off whenever the app is force stopped, and it then has to be enabled again by hand.

## ✨ Features

- Custom action for tap, long press and upward slide on each button
- Swipe along the whole bar, for example to step to the previous and next app
- Switch to the last used app and back with one button
- Keyboard switch between two keyboards of your choice, as an action or as an extra button that shows while a keyboard is open
- Auto-hide, hide for the keyboard and hide in fullscreen apps, each on its own switch
- Bar position, width, height, colors and button images, with a size for all icons and one per button
- Settings export and import, including the button images
- No extra permissions beyond the original app

## 📦 Installation

[<img src="docs/badge_obtainium.png" alt="Get it on Obtainium" height="48">](https://apps.obtainium.imranr.dev/redirect?r=obtainium://app/%7B%22id%22%3A%22com.zariep.opennavbar%22%2C%22url%22%3A%22https%3A%2F%2Fgithub.com%2FHyperCriSiS%2FOpenNavBar%22%2C%22author%22%3A%22HyperCriSiS%22%2C%22name%22%3A%22OpenNavBar%22%7D)

With [Obtainium](https://obtainium.imranr.dev/) installed, tap the badge on your phone to add the app and receive updates. Or install by hand:

1. Download the APK from the [latest release](https://github.com/HyperCriSiS/OpenNavBar/releases/latest) and install it. Uninstall the original OpenNavBar first if it is installed.
2. Open the app. On Android 13 or newer the permission switches can be grayed out: tap **Go to App Info**, open the three-dot menu and choose **Allow restricted settings**, then go back.
3. Grant the **Notification** and **Accessibility** permissions.
4. Turn on the main switch.

## 🚀 Usage

The settings have three tabs: actions, layout and appearance. Changes apply at once.

<table>
  <tr>
    <td><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/3.jpg" alt="OpenNavBar on Android 7" width="200"></td>
    <td><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/2.jpg" alt="OpenNavBar on Android 13" width="200"></td>
    <td><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/1.jpg" alt="OpenNavBar on Android 16" width="200"></td>
  </tr>
</table>

To keep the bar usable while typing, turn off **Hide on keyboard**, turn on **Keyboard button** and pick the two keyboards to switch between.

## ⚙️ Configuration

The options added by this fork:

| Option | Default | Effect |
|---|---|---|
| Hide in fullscreen | on | Hides the bar while an app hides the system navigation bar |
| Previous app / Next app (actions) | not assigned | Step back and forth through the recently used apps |
| Switch to last app (action) | not assigned | Switches to the app used before, and back on the next use |
| Switch keyboard (action) | not assigned | Toggles between the first and second keyboard, or cycles through all enabled ones if they are not set |
| Keyboard button | off | Shows a keyboard switch button while a keyboard is open |
| Keyboard button position | 50 | Place between the last button (0) and the edge (100); negative values move it closer |
| Icon size | 100 % | Size of all button icons |
| Back, Home, Recent, Keyboard icon size | 100 % | Size of one icon, on top of the size for all |

## 🔀 Differences from upstream

I adapted the app to my own needs. Everything below differs from upstream release 0.0.6, the point where this fork started.

### Added

| Feature | What it does |
|---|---|
| Previous app / Next app | Two actions that step back and forth through the recently used apps, for example on a swipe along the bar |
| Switch to last app | Replaces "Cycle recent apps": one use switches to the app used before, the next one switches back |
| Switch keyboard | Action that toggles between two keyboards of your choice, or cycles through all enabled ones |
| Keyboard button | Optional extra button while a keyboard is open, with adjustable position, three built-in icons or a custom image |
| Icon size | One size for all button icons and one per button; upstream only has padding |
| Hide in fullscreen switch | Upstream has no switch for it and always hides the bar in fullscreen apps |
| Automatic bar height | The bar matches the height of the system navigation bar; the manual value is the fallback |

### Changed behavior

| Area | Upstream 0.0.6 | This fork |
|---|---|---|
| Keyboard opens | Bar hides after the auto-hide delay | Bar hides at once and stays hidden while switching keyboards |
| Slide actions | On side bars only a slide to the left counts, which is the wrong way for a bar on the left | Slide away from the screen edge on every bar position |
| Bar swipe | Fires twice when the swipe starts between the buttons; always reads the horizontal direction, also on side bars | Fires once per gesture and follows the direction of the bar |
| Rotation actions | Run at once, also while the phone is locked | Wait until the phone is unlocked |
| Restart | Kills the process | Recreates the bar without waiting for Android to rebind the service |
| Power saver | Color changes on the next rebuild | Colors, including the keyboard button, follow power saver at once |
| Untouched defaults | Installs that never opened a settings tab ran without the defaults shown there | The shown defaults apply: haptics off, slide actions off, long press on Back hides the bar, on Home opens all apps, on Recent takes a screenshot |

### Fixed

- The bar no longer stays hidden after a keyboard, voice input or fullscreen phase. Upstream never cancels a hide it has scheduled, so the bar can disappear after the reason is gone. A level check now brings it back whenever no reason to hide remains.
- The bar is never wider than the screen.
- Settings import checks value types and writes only after the whole file was read; a damaged file changes nothing.
- Export, import and image picking report an error instead of crashing.

### Project

- CI builds the debug and the minified release APK and runs lint on every code change.
- Releases are signed with this fork's own key and published on GitHub only.
- No permissions were added. The manifest only gained a query for installed keyboards, which the keyboard choice needs.

Upstream development after 0.0.6 (settings rewrite, touch glow) is not merged. The fork goes its own way from here.

## 🛠️ Development

Requires JDK 17 and the Android SDK for API level 35. AGP 8.2 does not build with JDK 21.

```bash
gradle assembleDebug
```

The debug build installs next to a release build as "ONB Staging". For a signed release build, put a keystore at `my-release-key.jks` in the project root and add `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_PASSWORD` and `RELEASE_KEY_ALIAS` to `local.properties`, then run `gradle assembleRelease`. Both files are excluded from version control.

## 🩺 Troubleshooting

- **The bar is gone after a force stop or an update that failed.** Enable the accessibility service again in the Android settings.
- **Recent apps does not open.** If the system launcher was restarted or an external display was removed, restart the phone.
- **An action is missing from the list.** Actions that the installed Android version does not support are hidden.

## 💬 Support

Report problems in the [issue tracker](https://github.com/HyperCriSiS/OpenNavBar/issues). Problems that also occur in the original app belong to [upstream](https://codeberg.org/ItsZariep/OpenNavBar/issues).

## 🙏 Credits

OpenNavBar is created and maintained by [ItsZariep](https://codeberg.org/ItsZariep/OpenNavBar). All credit for the app goes there. If you like it, [support the original author](https://liberapay.com/zariep/donate).

## 📄 License

GPL-3.0, the same as upstream. See [LICENSE](LICENSE).
