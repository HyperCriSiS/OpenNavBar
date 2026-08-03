from pathlib import Path

ROOT = Path(".")

REPLACEMENTS = {
    "app/src/main/java/com/zariep/opennavbar/NavigationOverlayService.kt": {
        "// Hide navbar on AOD": "// Hide the overlay while the display is off or the lock screen is active.",
        "\t\t//\n": "",
        "// On rotate actions": "// Execute the configured action after an orientation change.",
        "// Attempt to fix Android12- not overlaying system navbar": "// Allow the accessibility overlay to cover the system navigation bar on older Android versions.",
        'else -> pref // "bottom", "left", "right" used as-is': 'else -> pref // Use explicit "bottom", "left", or "right" values unchanged.',
        "// \t\tif (isLockHidden) return\n": "",
        "// LinearLayout orientation of the inside the bar": "// Configure the internal layout for horizontal or vertical bar placement.",
        "// \t\tval isLandscape = currentOrientation == Configuration.ORIENTATION_LANDSCAPE\n": "",
        "// Single Press Actions": "// Single-press actions",
        "// Long Press Actions": "// Long-press actions",
        "// Other": "// Other actions",
        "// manual string/package name": "// Support manually entered component or package names.",
        '//\t\t\tToast.makeText(this, "Could not launch: $componentString", Toast.LENGTH_SHORT).show()\n': "",
    },
    "app/src/main/java/com/zariep/opennavbar/SettingsActivity.kt": {
        "// Only force background on Android 7-11 for freeform mode fix": "// Force the background only on Android 7-11 to support freeform window mode.",
    },
    "app/src/main/java/com/zariep/opennavbar/OpenNavBarApp.kt": {
        "// Apply dynamic colors if available (Android 12+)": "// Apply dynamic colors when supported on Android 12 and later.",
    },
    "app/src/main/java/com/zariep/opennavbar/ColorPickerDialog.kt": {
        "// Map values so are translatable": "// Map stored values to localized labels.",
        "// Invalid color format, ignore": "// Ignore invalid color input.",
    },
    "app/src/main/java/com/zariep/opennavbar/EditableSeekBarPreference.kt": {
        "// revert bad input": "// Restore the previous value after invalid input.",
        "// long press": "// Allow editing through a long press.",
    },
    "app/src/main/java/com/zariep/opennavbar/SettingsFragment.kt": {
        "// child fragments load their own XML": "// Child fragments load their own preference XML.",
        "// Main list": "// Display the primary image-source options.",
        "// Detect names so settings can be used in both release and debug": "// Resolve activity names for both release and debug application IDs.",
    },
    "app/src/main/res/layout/preference_editable_seekbar.xml": {
        "<!-- Visibility is required by SeekBarPreference\n\t\t(if not, it will crash) -->": "<!-- SeekBarPreference requires this view to remain visible; hiding it causes a crash. -->",
    },
    "app/src/main/res/xml/preferences_actions.xml": {
        "<!-- TODO: FIX THIS, dunno how to properly implement slide when navbar is hidden": "<!-- TODO: Implement full-bar swipe handling while the navigation bar is hidden.",
    },
    "app/src/main/res/values/arrays.xml": {
        "<!--Android 9+-->": "<!-- Android 9 and later -->",
        "<!--Android 12+-->": "<!-- Android 12 and later -->",
        "<!--Android 15+-->": "<!-- Android 15 and later -->",
    },
}

for relative_path, replacements in REPLACEMENTS.items():
    path = ROOT / relative_path
    text = path.read_text(encoding="utf-8")
    for old, new in replacements.items():
        text = text.replace(old, new)
    path.write_text(text, encoding="utf-8")

workflow_path = ROOT / ".github/workflows/build-apk.yml"
workflow_path.write_text(
    """name: Build APK

on:
  push:
    branches:
      - main
      - fix/navbar-stability-actions
  workflow_dispatch:

permissions:
  contents: read

jobs:
  build-debug-apk:
    runs-on: ubuntu-latest
    timeout-minutes: 20

    steps:
      - name: Check out repository
        uses: actions/checkout@v4

      - name: Set up Java
        uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: '17'

      - name: Set up Gradle
        uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: '8.4'

      - name: Build debug APK
        run: gradle --no-daemon assembleDebug

      - name: Upload debug APK
        uses: actions/upload-artifact@v4
        with:
          name: OpenNavBar-debug-${{ github.sha }}
          path: app/build/outputs/apk/debug/app-debug.apk
          if-no-files-found: error
          retention-days: 14
""",
    encoding="utf-8",
)

print("English comments and APK workflow applied")
