from pathlib import Path


def replace_once(text: str, old: str, new: str, label: str) -> str:
    count = text.count(old)
    if count != 1:
        raise RuntimeError(f"{label}: expected exactly 1 match, found {count}")
    return text.replace(old, new, 1)


# Navigation overlay service
service_path = Path("app/src/main/java/com/zariep/opennavbar/NavigationOverlayService.kt")
service = service_path.read_text(encoding="utf-8")

service = replace_once(
    service,
    '''\tprivate var navBarsVisible: Boolean? = null
\tprivate var keyboardHideRunnable: Runnable? = null''',
    '''\tprivate var navBarsVisible: Boolean? = null
\tprivate var systemNavBarThicknessPx = 0
\tprivate var keyboardHideRunnable: Runnable? = null''',
    "navbar thickness state",
)

service = replace_once(
    service,
    '''\t\t\tcurrentOrientation = newConfig.orientation

\t\t\tisRotating = true''',
    '''\t\t\tcurrentOrientation = newConfig.orientation
\t\t\tsystemNavBarThicknessPx = 0

\t\t\tisRotating = true''',
    "rotation cache reset",
)

service = replace_once(
    service,
    '''\t\tViewCompat.setOnApplyWindowInsetsListener(overlayView!!) { _, insets ->
\t\t\thandleNavigationBarVisibility(
\t\t\t\tinsets.isVisible(WindowInsetsCompat.Type.navigationBars())
\t\t\t)
\t\t\tinsets
\t\t}''',
    '''\t\tViewCompat.setOnApplyWindowInsetsListener(overlayView!!) { _, insets ->
\t\t\tval navBarInsets = insets.getInsetsIgnoringVisibility(
\t\t\t\tWindowInsetsCompat.Type.navigationBars()
\t\t\t)
\t\t\tval measuredThickness = maxOf(
\t\t\t\tnavBarInsets.left,
\t\t\t\tnavBarInsets.top,
\t\t\t\tnavBarInsets.right,
\t\t\t\tnavBarInsets.bottom
\t\t\t)

\t\t\tif (measuredThickness > 0 && measuredThickness != systemNavBarThicknessPx) {
\t\t\t\tsystemNavBarThicknessPx = measuredThickness
\t\t\t\tif (prefs.getBoolean("auto_navbar_size", true)) {
\t\t\t\t\thandler.post {
\t\t\t\t\t\tif (overlayView != null) updateOverlayLive()
\t\t\t\t\t}
\t\t\t\t}
\t\t\t}

\t\t\thandleNavigationBarVisibility(
\t\t\t\tinsets.isVisible(WindowInsetsCompat.Type.navigationBars())
\t\t\t)
\t\t\tinsets
\t\t}''',
    "insets measurement",
)

service = replace_once(
    service,
    '''\tprivate fun restoreOverlayIfAllowed() {
\t\tif (isLockHidden || isFullscreenHidden || isKeyboardHidden) return
\t\tif (prefs.getBoolean("auto_hide_enabled", false)) return
\t\tif (prefs.getBoolean("hide_on_keyboard", true) && checkIsKeyboardVisible()) return
\t\tshowOverlayAnimated()
\t}

\tprivate fun getScreenRotation(): Int {''',
    '''\tprivate fun restoreOverlayIfAllowed() {
\t\tif (isLockHidden || isFullscreenHidden || isKeyboardHidden) return
\t\tif (prefs.getBoolean("auto_hide_enabled", false)) return
\t\tif (prefs.getBoolean("hide_on_keyboard", true) && checkIsKeyboardVisible()) return
\t\tshowOverlayAnimated()
\t}

\tprivate fun getNavigationBarThicknessPx(): Int {
\t\tval manualSize = dpToPx(prefs.getInt("nav_height", 60))
\t\tif (!prefs.getBoolean("auto_navbar_size", true)) return manualSize

\t\tval measuredSize = measureSystemNavigationBarThicknessPx()
\t\tif (measuredSize <= 0) return manualSize

\t\tval adjustment = dpToPx(prefs.getInt("nav_size_adjustment", 0))
\t\treturn (measuredSize + adjustment).coerceAtLeast(dpToPx(5))
\t}

\tprivate fun measureSystemNavigationBarThicknessPx(): Int {
\t\tif (systemNavBarThicknessPx > 0) return systemNavBarThicknessPx

\t\tif (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
\t\t\ttry {
\t\t\t\tval navBarInsets = windowManager.currentWindowMetrics.windowInsets
\t\t\t\t\t.getInsetsIgnoringVisibility(android.view.WindowInsets.Type.navigationBars())
\t\t\t\tval measuredThickness = maxOf(
\t\t\t\t\tnavBarInsets.left,
\t\t\t\t\tnavBarInsets.top,
\t\t\t\t\tnavBarInsets.right,
\t\t\t\t\tnavBarInsets.bottom
\t\t\t\t)
\t\t\t\tif (measuredThickness > 0) {
\t\t\t\t\tsystemNavBarThicknessPx = measuredThickness
\t\t\t\t\treturn measuredThickness
\t\t\t\t}
\t\t\t} catch (_: Exception) {
\t\t\t\t// Fall through to Android's legacy navigation-bar dimensions.
\t\t\t}
\t\t}

\t\tval resourceNames = if (
\t\t\tresources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
\t\t) {
\t\t\tlistOf("navigation_bar_width", "navigation_bar_height_landscape", "navigation_bar_height")
\t\t} else {
\t\t\tlistOf("navigation_bar_height", "navigation_bar_width")
\t\t}

\t\tresourceNames.forEach { resourceName ->
\t\t\tval resourceId = resources.getIdentifier(resourceName, "dimen", "android")
\t\t\tif (resourceId != 0) {
\t\t\t\tval size = resources.getDimensionPixelSize(resourceId)
\t\t\t\tif (size > 0) return size
\t\t\t}
\t\t}

\t\treturn 0
\t}

\tprivate fun getScreenRotation(): Int {''',
    "automatic size functions",
)

service = replace_once(
    service,
    '''\t\tval prefHeight = dpToPx(prefs.getInt("nav_height", 60))''',
    '''\t\tval prefHeight = getNavigationBarThicknessPx()''',
    "overlay thickness",
)

service = replace_once(
    service,
    '''\t\t\twhen (key) {
\t\t\t\t"auto_hide_enabled" -> {''',
    '''\t\t\twhen (key) {
\t\t\t\t"auto_navbar_size" -> {
\t\t\t\t\tsystemNavBarThicknessPx = 0
\t\t\t\t\toverlayView?.let(ViewCompat::requestApplyInsets)
\t\t\t\t\tupdateOverlayLive()
\t\t\t\t}
\t\t\t\t"nav_size_adjustment", "nav_height" -> updateOverlayLive()
\t\t\t\t"auto_hide_enabled" -> {''',
    "preference updates",
)

service_path.write_text(service, encoding="utf-8")


# Layout preferences
layout_path = Path("app/src/main/res/xml/preferences_layout.xml")
layout = layout_path.read_text(encoding="utf-8")
layout = replace_once(
    layout,
    '''\t\t<com.zariep.opennavbar.EditableSeekBarPreference
\t\t\tapp:key="nav_height"
\t\t\tapp:title="@string/pref_nav_height"
\t\t\tapp:min="5"
\t\t\tandroid:max="300"
\t\t\tapp:defaultValue="60"
\t\t\tapp:showSeekBarValue="true" />''',
    '''\t\t<SwitchPreferenceCompat
\t\t\tapp:key="auto_navbar_size"
\t\t\tapp:title="@string/pref_auto_navbar_size"
\t\t\tapp:summary="@string/pref_auto_navbar_size_sum"
\t\t\tapp:defaultValue="true" />

\t\t<com.zariep.opennavbar.EditableSeekBarPreference
\t\t\tapp:key="nav_height"
\t\t\tapp:title="@string/pref_nav_height"
\t\t\tapp:min="5"
\t\t\tandroid:max="300"
\t\t\tapp:defaultValue="60"
\t\t\tapp:showSeekBarValue="true" />

\t\t<com.zariep.opennavbar.EditableSeekBarPreference
\t\t\tapp:key="nav_size_adjustment"
\t\t\tapp:title="@string/pref_nav_size_adjustment"
\t\t\tapp:summary="@string/pref_nav_size_adjustment_sum"
\t\t\tapp:min="-20"
\t\t\tandroid:max="20"
\t\t\tapp:defaultValue="0"
\t\t\tapp:showSeekBarValue="true" />''',
    "layout size preferences",
)
layout_path.write_text(layout, encoding="utf-8")


# Settings UI state and summaries
settings_path = Path("app/src/main/java/com/zariep/opennavbar/SettingsFragment.kt")
settings = settings_path.read_text(encoding="utf-8")
settings = replace_once(
    settings,
    '''\t\tval dpKeys = listOf("nav_width", "nav_height", "icon_separation", "button_hitbox_size", "button_padding", "slide_threshold", "reveal_zone_thickness", "slide_action_threshold")''',
    '''\t\tval dpKeys = listOf("nav_width", "nav_height", "nav_size_adjustment", "icon_separation", "button_hitbox_size", "button_padding", "slide_threshold", "reveal_zone_thickness", "slide_action_threshold")''',
    "dp summaries",
)
settings = replace_once(
    settings,
    '''\t\tfindPreference<EditableSeekBarPreference>("nav_width")?.max = screenMaxPx
\t}
}''',
    '''\t\tfindPreference<EditableSeekBarPreference>("nav_width")?.max = screenMaxPx

\t\tval autoSizePreference = findPreference<SwitchPreferenceCompat>("auto_navbar_size")
\t\tval manualHeightPreference = findPreference<EditableSeekBarPreference>("nav_height")
\t\tval adjustmentPreference = findPreference<EditableSeekBarPreference>("nav_size_adjustment")

\t\tfun updateSizePreferenceState(autoSizeEnabled: Boolean) {
\t\t\tmanualHeightPreference?.isEnabled = !autoSizeEnabled
\t\t\tadjustmentPreference?.isEnabled = autoSizeEnabled
\t\t}

\t\tautoSizePreference?.setOnPreferenceChangeListener { _, newValue ->
\t\t\tupdateSizePreferenceState(newValue as Boolean)
\t\t\ttrue
\t\t}
\t\tupdateSizePreferenceState(autoSizePreference?.isChecked ?: true)
\t}
}''',
    "layout preference state",
)
settings_path.write_text(settings, encoding="utf-8")


# Strings
strings_path = Path("app/src/main/res/values/strings.xml")
strings = strings_path.read_text(encoding="utf-8")
strings = replace_once(
    strings,
    '''\t<string name="pref_nav_width">Navigation Bar Width</string>
\t<string name="pref_nav_height">Navigation Bar Height</string>''',
    '''\t<string name="pref_nav_width">Navigation Bar Width</string>
\t<string name="pref_auto_navbar_size">Match system navigation bar size</string>
\t<string name="pref_auto_navbar_size_sum">Automatically use the exact area reserved by Android for the system navigation bar</string>
\t<string name="pref_nav_height">Manual Navigation Bar Height</string>
\t<string name="pref_nav_size_adjustment">Automatic size adjustment</string>
\t<string name="pref_nav_size_adjustment_sum">Fine-tune the detected system navigation bar size</string>''',
    "size strings",
)
strings_path.write_text(strings, encoding="utf-8")


# Version
build_path = Path("app/build.gradle.kts")
build = build_path.read_text(encoding="utf-8")
build = replace_once(build, '\t\tversionCode = 6\n\t\tversionName = "0.0.5-8"', '\t\tversionCode = 7\n\t\tversionName = "0.0.5-9"', "version bump")
build_path.write_text(build, encoding="utf-8")

print("Automatic system navigation bar sizing applied")
