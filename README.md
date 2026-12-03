<p align="center"><img src="fastlane/metadata/android/en-US/images/icon.png" alt="OpenNavBar icon" width="128"></p>

# OpenNavBar

**A customizable on-screen navigation bar for Android, forked and adapted to my own needs.**

[![Build APK](https://github.com/HyperCriSiS/OpenNavBar/actions/workflows/build-apk.yml/badge.svg)](https://github.com/HyperCriSiS/OpenNavBar/actions/workflows/build-apk.yml)
[![Release](https://img.shields.io/github/v/release/HyperCriSiS/OpenNavBar?label=Release)](https://github.com/HyperCriSiS/OpenNavBar/releases/latest)
[![License](https://img.shields.io/github/license/HyperCriSiS/OpenNavBar)](LICENSE)
[![Android](https://img.shields.io/badge/Android-7.0%2B-3DDC84?logo=android&logoColor=white)](#-installation)

This is an independent fork of [OpenNavBar by ItsZariep](https://codeberg.org/ItsZariep/OpenNavBar). It started from release 0.0.6 and is developed on its own from there. It draws its own navigation bar over the system one and lets you choose what every tap, long press and swipe does. I use it daily and changed it where it got in my way: the bar no longer gets stuck hidden, app switching works in both directions, and the keyboard can be switched from the bar.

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

Compared with upstream release 0.0.6:

| Area | Upstream 0.0.6 | This fork |
|---|---|---|
| Hidden bar | Could stay hidden after a keyboard, voice input or fullscreen phase | A level check brings it back whenever no reason to hide remains |
| Keyboard | Bar hides after the auto-hide delay | Bar hides at once and stays hidden while switching keyboards |
| Fullscreen | Always hides | Switch to turn it off |
| App switching | None | Previous app, next app and a last-app toggle |
| Keyboard switching | None | Action and optional bar button with selectable icon |
| Bar swipe | Could fire more than once and blocked button presses | Fires once per gesture, works from buttons and gaps |
| Slide actions | Upward only | Follow the bar position on left and right bars |
| Bar height | Manual | Matches the system navigation bar, manual value as fallback |
| Icon size | Padding only | Size for all icons and per button |
| Restart | Kills the process | Recreates the bar without waiting for Android to rebind the service |
| Settings import | Wrote files while reading and could crash on bad values | Checks value types, writes only after the whole file was read |
| Build checks | None in the repository | CI builds debug and minified release and runs lint |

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
