from pathlib import Path
import re


def read(path: str) -> str:
    return Path(path).read_text(encoding="utf-8")


def write(path: str, content: str) -> None:
    Path(path).write_text(content, encoding="utf-8")


def replace_once(text: str, old: str, new: str, label: str) -> str:
    count = text.count(old)
    if count != 1:
        raise RuntimeError(f"{label}: expected exactly one match, found {count}")
    return text.replace(old, new, 1)


def regex_once(text: str, pattern: str, replacement: str, label: str) -> str:
    updated, count = re.subn(pattern, replacement, text, count=1, flags=re.S)
    if count != 1:
        raise RuntimeError(f"{label}: expected exactly one regex match, found {count}")
    return updated


# ---------------------------------------------------------------------------
# NavigationOverlayService: service lifecycle, visibility races and actions
# ---------------------------------------------------------------------------
service_path = "app/src/main/java/com/zariep/opennavbar/NavigationOverlayService.kt"
service = read(service_path)

for import_line in (
    "import android.app.Notification\n",
    "import android.app.NotificationChannel\n",
    "import android.app.NotificationManager\n",
    "import androidx.core.app.NotificationCompat\n",
):
    service = service.replace(import_line, "")

service = replace_once(
    service,
    "\tprivate val rotationSettleRunnable = Runnable { isRotating = false }",
    """\tprivate val rotationSettleRunnable = Runnable {
\t\tisRotating = false
\t\toverlayView?.let(ViewCompat::requestApplyInsets)
\t}""",
    "rotation settle runnable",
)

service = replace_once(
    service,
    """\tprivate var isFullscreenHidden = false
\tprivate var pendingNavBarsVisible: Boolean? = null

\tprivate var insetsDebounce: Runnable? = null

\tcompanion object {
\t\tprivate const val NOTIFICATION_ID = 1001
\t\tprivate const val CHANNEL_ID = \"nav_overlay_channel\"
\t}""",
    """\tprivate var isFullscreenHidden = false
\tprivate var isKeyboardHidden = false
\tprivate var navBarsVisible: Boolean? = null
\tprivate var keyboardHideRunnable: Runnable? = null
\tprivate var fullscreenHideRunnable: Runnable? = null

\tcompanion object {
\t\tprivate const val CONTEXT_HIDE_DEBOUNCE_MS = 250L
\t}""",
    "visibility state fields",
)

service = replace_once(
    service,
    """\t\tprivate fun applyLockVisibility(visible: Boolean) {
\t\t\tisLockHidden = !visible
\t\t\tif (visible) {
\t\t\t\tcurrentOrientation = resources.configuration.orientation
\t\t\t\tif (overlayView == null) showOverlay() else updateOverlayLive()
\t\t\t\tif (revealZoneView == null) showRevealZone()
\t\t\t} else {
\t\t\t\tremoveOverlay()
\t\t\t\tremoveRevealZone()
\t\t\t}
\t\t}""",
    """\t\tprivate fun applyLockVisibility(visible: Boolean) {
\t\t\tisLockHidden = !visible
\t\t\tif (visible) {
\t\t\t\tcurrentOrientation = resources.configuration.orientation
\t\t\t\tlastKeyboardState = false
\t\t\t\tisKeyboardHidden = false
\t\t\t\tisFullscreenHidden = false
\t\t\t\tnavBarsVisible = null
\t\t\t\tisHidden = false
\t\t\t\tif (overlayView == null) showOverlay() else updateOverlayLive()
\t\t\t\tif (revealZoneView == null) showRevealZone()
\t\t\t\toverlayView?.let(ViewCompat::requestApplyInsets)
\t\t\t} else {
\t\t\t\tcancelKeyboardHide()
\t\t\t\tcancelFullscreenHide()
\t\t\t\tremoveOverlay()
\t\t\t\tremoveRevealZone()
\t\t\t}
\t\t}""",
    "lock visibility",
)

service = replace_once(
    service,
    """\t\tcreateNotificationChannel()
\t\tstartForeground(NOTIFICATION_ID, createNotification())

\t\tshowOverlay()""",
    """\t\t// Accessibility services are system-bound. A foreground service and its
\t\t// permanent notification are not required for this overlay.
\t\tstopForeground(android.app.Service.STOP_FOREGROUND_REMOVE)

\t\tshowOverlay()""",
    "foreground startup",
)

service = regex_once(
    service,
    r"\n\tprivate var navBarCheckRunnable: Runnable\? = null.*?\n\tprivate fun checkIsKeyboardVisible",
    """
\toverride fun onAccessibilityEvent(event: AccessibilityEvent?) {
\t\tif (event?.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ||
\t\t\tevent?.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) {
\t\t\thandleKeyboardStateChange(checkIsKeyboardVisible())

\t\t\tif (prefs.getBoolean(\"hide_on_fullscreen\", true)) {
\t\t\t\toverlayView?.let(ViewCompat::requestApplyInsets)
\t\t\t}
\t\t}
\t}

\tprivate fun handleKeyboardStateChange(isKeyboardVisible: Boolean) {
\t\tif (isKeyboardVisible == lastKeyboardState) return
\t\tlastKeyboardState = isKeyboardVisible

\t\tval autoHideEnabled = prefs.getBoolean(\"auto_hide_enabled\", false)
\t\tval hideOnKeyboard = prefs.getBoolean(\"hide_on_keyboard\", true)

\t\tif (isKeyboardVisible && hideOnKeyboard) {
\t\t\tautoHideRunnable?.let(handler::removeCallbacks)
\t\t\tcancelKeyboardHide()
\t\t\tkeyboardHideRunnable = Runnable {
\t\t\t\tif (!isLockHidden && overlayView != null && !isHidden &&
\t\t\t\t\tprefs.getBoolean(\"hide_on_keyboard\", true) && checkIsKeyboardVisible()) {
\t\t\t\t\tisKeyboardHidden = true
\t\t\t\t\thideOverlay()
\t\t\t\t}
\t\t\t}
\t\t\thandler.postDelayed(keyboardHideRunnable!!, CONTEXT_HIDE_DEBOUNCE_MS)
\t\t} else if (!isKeyboardVisible) {
\t\t\tcancelKeyboardHide()
\t\t\tval wasKeyboardHidden = isKeyboardHidden
\t\t\tisKeyboardHidden = false
\t\t\tif (wasKeyboardHidden) restoreOverlayIfAllowed()

\t\t\tif (autoHideEnabled && !isHidden) {
\t\t\t\tscheduleAutoHide()
\t\t\t}
\t\t}
\t}

\tprivate fun cancelKeyboardHide() {
\t\tkeyboardHideRunnable?.let(handler::removeCallbacks)
\t\tkeyboardHideRunnable = null
\t}

\tprivate fun checkIsKeyboardVisible""",
    "accessibility event and keyboard handling",
)

service = replace_once(
    service,
    """\t\t\tisRotating = true
\t\t\thandler.removeCallbacks(rotationSettleRunnable)
\t\t\thandler.postDelayed(rotationSettleRunnable, 500)

\t\t\tupdateOverlayLive()""",
    """\t\t\tisRotating = true
\t\t\tcancelFullscreenHide()
\t\t\thandler.removeCallbacks(rotationSettleRunnable)
\t\t\thandler.postDelayed(rotationSettleRunnable, 500)

\t\t\tupdateOverlayLive()""",
    "rotation handling",
)

service = regex_once(
    service,
    r"\n\t\t// Hide on fullscreen\n\t\tViewCompat\.setOnApplyWindowInsetsListener\(overlayView!!\) \{ _, insets ->.*?\n\t\t\}\n\n\t\tvar flags",
    """
\t\t// Use one authoritative source for navigation-bar visibility. Accessibility
\t\t// windows of TYPE_SYSTEM are not specific to the navigation bar.
\t\tViewCompat.setOnApplyWindowInsetsListener(overlayView!!) { _, insets ->
\t\t\thandleNavigationBarVisibility(
\t\t\t\tinsets.isVisible(WindowInsetsCompat.Type.navigationBars())
\t\t\t)
\t\t\tinsets
\t\t}

\t\tvar flags""",
    "fullscreen insets listener",
)

service = replace_once(
    service,
    "\n\tprivate fun getScreenRotation(): Int {",
    """
\n\tprivate fun handleNavigationBarVisibility(navBarsAreVisible: Boolean) {
\t\tnavBarsVisible = navBarsAreVisible

\t\tif (!prefs.getBoolean(\"hide_on_fullscreen\", true)) {
\t\t\tcancelFullscreenHide()
\t\t\tif (isFullscreenHidden) {
\t\t\t\tisFullscreenHidden = false
\t\t\t\trestoreOverlayIfAllowed()
\t\t\t}
\t\t\treturn
\t\t}

\t\tif (navBarsAreVisible || isRotating || isLockHidden) {
\t\t\tcancelFullscreenHide()
\t\t\tif (navBarsAreVisible && isFullscreenHidden) {
\t\t\t\tisFullscreenHidden = false
\t\t\t\trestoreOverlayIfAllowed()
\t\t\t}
\t\t\treturn
\t\t}

\t\tif (!isHidden && !isFullscreenHidden) {
\t\t\tscheduleFullscreenHide()
\t\t}
\t}

\tprivate fun scheduleFullscreenHide() {
\t\tcancelFullscreenHide()
\t\tfullscreenHideRunnable = Runnable {
\t\t\tif (!isLockHidden && !isRotating && overlayView != null && !isHidden &&
\t\t\t\tprefs.getBoolean(\"hide_on_fullscreen\", true) && navBarsVisible == false) {
\t\t\t\tautoHideRunnable?.let(handler::removeCallbacks)
\t\t\t\tisFullscreenHidden = true
\t\t\t\thideOverlay()
\t\t\t}
\t\t}
\t\thandler.postDelayed(fullscreenHideRunnable!!, CONTEXT_HIDE_DEBOUNCE_MS)
\t}

\tprivate fun cancelFullscreenHide() {
\t\tfullscreenHideRunnable?.let(handler::removeCallbacks)
\t\tfullscreenHideRunnable = null
\t}

\tprivate fun restoreOverlayIfAllowed() {
\t\tif (isLockHidden || isFullscreenHidden || isKeyboardHidden) return
\t\tif (prefs.getBoolean(\"auto_hide_enabled\", false)) return
\t\tif (checkIsKeyboardVisible()) return
\t\tshowOverlayAnimated()
\t}

\tprivate fun getScreenRotation(): Int {""",
    "fullscreen helper insertion",
)

service = replace_once(
    service,
    """\t\twindowManager.updateViewLayout(view, params)
\t\tisHidden = false
\t\tview.visibility = View.VISIBLE
\t\tview.alpha = 1f
\t\tview.translationX = 0f
\t\tview.translationY = 0f

\t\tif (prefs.getBoolean(\"auto_hide_enabled\", false)) {
\t\t\tscheduleAutoHide()
\t\t}""",
    """\t\twindowManager.updateViewLayout(view, params)

\t\tif (isHidden) {
\t\t\tview.visibility = View.GONE
\t\t\treturn
\t\t}

\t\tview.visibility = View.VISIBLE
\t\tview.alpha = 1f
\t\tview.translationX = 0f
\t\tview.translationY = 0f

\t\tif (prefs.getBoolean(\"auto_hide_enabled\", false)) {
\t\t\tscheduleAutoHide()
\t\t}""",
    "preserve hidden state during updates",
)

service = replace_once(
    service,
    """\tprivate fun removeOverlay() {
\t\tautoHideRunnable?.let { handler.removeCallbacks(it) }
\t\toverlayView?.let {
\t\t\twindowManager.removeView(it)
\t\t\toverlayView = null
\t\t}
\t}""",
    """\tprivate fun removeOverlay() {
\t\tautoHideRunnable?.let(handler::removeCallbacks)
\t\tautoHideRunnable = null
\t\tcancelKeyboardHide()
\t\tcancelFullscreenHide()
\t\toverlayView?.let {
\t\t\ttry {
\t\t\t\tit.animate().cancel()
\t\t\t\twindowManager.removeView(it)
\t\t\t} catch (_: Exception) {
\t\t\t\t// The system may already have detached the accessibility overlay.
\t\t\t}
\t\t\toverlayView = null
\t\t}
\t}""",
    "safe overlay removal",
)

service = replace_once(
    service,
    """\t\tautoHideRunnable = Runnable { hideOverlay() }
\t\thandler.postDelayed(autoHideRunnable!!, delay.toLong())""",
    """\t\tautoHideRunnable = Runnable {
\t\t\tif (prefs.getBoolean(\"auto_hide_enabled\", false) &&
\t\t\t\t!isLockHidden && !isKeyboardHidden && !isFullscreenHidden) {
\t\t\t\thideOverlay()
\t\t\t}
\t\t}
\t\thandler.postDelayed(autoHideRunnable!!, delay.toLong())""",
    "auto-hide condition recheck",
)

service = replace_once(
    service,
    """\tprivate fun showOverlayAnimated() {
// \t\tif (isLockHidden) return
\t\tif (overlayView == null || !isHidden) return
\t\tval isLandscape = currentOrientation == Configuration.ORIENTATION_LANDSCAPE

\t\toverlayView?.apply {
\t\t\tvisibility = View.VISIBLE
\t\t\tanimate()
\t\t\t\t.translationY(0f)
\t\t\t\t.translationX(0f)
\t\t\t\t.alpha(1f)
\t\t\t\t.setDuration(200)
\t\t\t\t.start()
\t\t}

\t\tisHidden = false
\t\tdisableRevealZoneTouch()

\t\tif (prefs.getBoolean(\"auto_hide_enabled\", false) && !checkIsKeyboardVisible()) {
\t\t\tscheduleAutoHide()
\t\t}
\t}""",
    """\tprivate fun showOverlayAnimated() {
\t\tif (isLockHidden || isFullscreenHidden || isKeyboardHidden) return

\t\tif (overlayView == null) {
\t\t\tisHidden = false
\t\t\tshowOverlay()
\t\t\tshowRevealZone()
\t\t\treturn
\t\t}
\t\tif (!isHidden) return

\t\tautoHideRunnable?.let(handler::removeCallbacks)
\t\toverlayView?.apply {
\t\t\tanimate().cancel()
\t\t\tvisibility = View.VISIBLE
\t\t\tanimate()
\t\t\t\t.translationY(0f)
\t\t\t\t.translationX(0f)
\t\t\t\t.alpha(1f)
\t\t\t\t.setDuration(200)
\t\t\t\t.start()
\t\t}

\t\tisHidden = false
\t\tdisableRevealZoneTouch()

\t\tif (prefs.getBoolean(\"auto_hide_enabled\", false) && !checkIsKeyboardVisible()) {
\t\t\tscheduleAutoHide()
\t\t}
\t}""",
    "safe overlay reveal",
)

service = regex_once(
    service,
    r"\n\t\t// Full-bar horizontal swipe detection via SwipeInterceptLayout.*?\n\t\t\} else \{\n\t\t\tcontainer\.setOnTouchListener\(null\)\n\t\t\tcontainer\.swipeThreshold = Float\.MAX_VALUE\n\t\t\}\n\t\}\n\n\tprivate fun getGlobalActionId",
    """
\t\t// SwipeInterceptLayout owns the complete gesture lifecycle. Do not attach a
\t\t// second touch listener here, otherwise the same swipe can be lost or fired twice.
\t\tcontainer.swipeThreshold = if (prefs.getBoolean(\"enable_bar_swipe\", false)) {
\t\t\tdpToPx(prefs.getInt(\"bar_swipe_threshold\", 40)).toFloat()
\t\t} else {
\t\t\tFloat.MAX_VALUE
\t\t}
\t\tcontainer.onHorizontalSwipe = if (prefs.getBoolean(\"enable_bar_swipe\", false)) {
\t\t\t{ direction -> handleBarSwipe(direction) }
\t\t} else {
\t\t\tnull
\t\t}
\t}

\tprivate fun getGlobalActionId""",
    "full-bar swipe wiring",
)

service = replace_once(
    service,
    """\t\tif (actionString == \"gesture_swipe_up\" || actionString == \"gesture_swipe_down\") {
\t\t\tperformSwipeGesture(\"override_$buttonType\", if (actionString == \"gesture_swipe_up\") \"up\" else \"down\")
\t\t\treturn
\t\t}

\t\tval am""",
    """\t\tif (actionString == \"gesture_swipe_up\" || actionString == \"gesture_swipe_down\") {
\t\t\tperformSwipeGesture(\"override_$buttonType\", if (actionString == \"gesture_swipe_up\") \"up\" else \"down\")
\t\t\treturn
\t\t}
\t\tif (actionString == \"previous_app\" || actionString == \"next_app\") {
\t\t\tperformAppSwitch(previous = actionString == \"previous_app\")
\t\t\treturn
\t\t}

\t\tval am""",
    "direct app switch action",
)

service = replace_once(
    service,
    """\t\t\t\"gesture_swipe_up\" -> { performSwipeGesture(prefKey, \"up\"); return }
\t\t\t\"gesture_swipe_down\" -> { performSwipeGesture(prefKey, \"down\"); return }
\t\t\t\"volume_panel\" -> {""",
    """\t\t\t\"gesture_swipe_up\" -> { performSwipeGesture(prefKey, \"up\"); return }
\t\t\t\"gesture_swipe_down\" -> { performSwipeGesture(prefKey, \"down\"); return }
\t\t\t\"previous_app\" -> { performAppSwitch(previous = true); return }
\t\t\t\"next_app\" -> { performAppSwitch(previous = false); return }
\t\t\t\"volume_panel\" -> {""",
    "configured app switch action",
)

service = regex_once(
    service,
    r"\n\tprivate fun createNotificationChannel\(\) \{.*?\n\tprivate fun dpToPx",
    "\n\tprivate fun dpToPx",
    "notification helpers removal",
)

service = replace_once(
    service,
    "\n\n\tprivate fun performSwipeGesture(prefKey: String, direction: String) {",
    """

\tprivate fun performAppSwitch(previous: Boolean) {
\t\tval metrics = resources.displayMetrics
\t\tval width = metrics.widthPixels.toFloat()
\t\tval height = metrics.heightPixels
\t\tval navigationInset = overlayView
\t\t\t?.let(ViewCompat::getRootWindowInsets)
\t\t\t?.getInsets(WindowInsetsCompat.Type.navigationBars())
\t\t\t?.bottom
\t\t\t?: dpToPx(24)

\t\tval gestureY = (height - maxOf(dpToPx(8), navigationInset / 2))
\t\t\t.coerceAtLeast(0)
\t\t\t.toFloat()
\t\tval left = width * 0.20f
\t\tval right = width * 0.80f
\t\tval startX = if (previous) left else right
\t\tval endX = if (previous) right else left

\t\tval path = android.graphics.Path().apply {
\t\t\tmoveTo(startX, gestureY)
\t\t\tlineTo(endX, gestureY)
\t\t}
\t\tval gesture = android.accessibilityservice.GestureDescription.Builder()
\t\t\t.addStroke(
\t\t\t\tandroid.accessibilityservice.GestureDescription.StrokeDescription(
\t\t\t\t\tpath,
\t\t\t\t\t0,
\t\t\t\t\t250
\t\t\t\t)
\t\t\t)
\t\t\t.build()

\t\t// AOSP/GrapheneOS gesture navigation interprets a rightward bottom-edge
\t\t// gesture as previous app and a leftward gesture as the next app.
\t\tif (!dispatchGesture(gesture, null, null)) {
\t\t\tperformGlobalAction(GLOBAL_ACTION_RECENTS)
\t\t}
\t\tscheduleAutoHide()
\t}

\tprivate fun performSwipeGesture(prefKey: String, direction: String) {""",
    "app switch gesture insertion",
)

write(service_path, service)


# ---------------------------------------------------------------------------
# Full-bar swipe view: a single gesture owner and a single callback
# ---------------------------------------------------------------------------
write(
    "app/src/main/java/com/zariep/opennavbar/SwipeInterceptLayout.kt",
    """package com.zariep.opennavbar

import android.content.Context
import android.util.AttributeSet
import android.view.MotionEvent
import android.widget.LinearLayout
import kotlin.math.abs

class SwipeInterceptLayout(context: Context, attrs: AttributeSet? = null) :
\tLinearLayout(context, attrs) {

\tvar swipeThreshold = 40f
\tvar onHorizontalSwipe: ((String) -> Unit)? = null

\tprivate var startX = 0f
\tprivate var startY = 0f
\tprivate var intercepting = false

\toverride fun onInterceptTouchEvent(event: MotionEvent): Boolean {
\t\twhen (event.actionMasked) {
\t\t\tMotionEvent.ACTION_DOWN -> resetGesture(event)
\t\t\tMotionEvent.ACTION_MOVE -> {
\t\t\t\tif (!intercepting && isHorizontalSwipe(event)) {
\t\t\t\t\tintercepting = true
\t\t\t\t\treturn true
\t\t\t\t}
\t\t\t}
\t\t\tMotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> intercepting = false
\t\t}
\t\treturn false
\t}

\toverride fun onTouchEvent(event: MotionEvent): Boolean {
\t\twhen (event.actionMasked) {
\t\t\tMotionEvent.ACTION_DOWN -> {
\t\t\t\tresetGesture(event)
\t\t\t\treturn true
\t\t\t}
\t\t\tMotionEvent.ACTION_MOVE -> {
\t\t\t\tif (!intercepting && isHorizontalSwipe(event)) intercepting = true
\t\t\t\treturn intercepting || super.onTouchEvent(event)
\t\t\t}
\t\t\tMotionEvent.ACTION_UP -> {
\t\t\t\tif (intercepting) {
\t\t\t\t\tval direction = if (event.rawX < startX) \"left\" else \"right\"
\t\t\t\t\tintercepting = false
\t\t\t\t\tperformClick()
\t\t\t\t\tonHorizontalSwipe?.invoke(direction)
\t\t\t\t\treturn true
\t\t\t\t}
\t\t\t}
\t\t\tMotionEvent.ACTION_CANCEL -> intercepting = false
\t\t}
\t\treturn super.onTouchEvent(event)
\t}

\toverride fun performClick(): Boolean {
\t\tsuper.performClick()
\t\treturn true
\t}

\tprivate fun resetGesture(event: MotionEvent) {
\t\tstartX = event.rawX
\t\tstartY = event.rawY
\t\tintercepting = false
\t}

\tprivate fun isHorizontalSwipe(event: MotionEvent): Boolean {
\t\tval dx = abs(event.rawX - startX)
\t\tval dy = abs(event.rawY - startY)
\t\treturn dx >= swipeThreshold && dx > dy * 1.5f
\t}
}
""",
)


# ---------------------------------------------------------------------------
# Settings: keep every action preference connected to the picker
# ---------------------------------------------------------------------------
settings_path = "app/src/main/java/com/zariep/opennavbar/SettingsFragment.kt"
settings = read(settings_path)
settings = replace_once(
    settings,
    """\tSharedPreferences.OnSharedPreferenceChangeListener {

\tprivate var targetPrefKey: String? = null""",
    """\tSharedPreferences.OnSharedPreferenceChangeListener {

\tprivate val actionPreferenceKeys = listOf(
\t\t\"long_press_back\", \"long_press_home\", \"long_press_recent\",
\t\t\"slide_back\", \"slide_home\", \"slide_recent\",
\t\t\"override_back\", \"override_home\", \"override_recent\",
\t\t\"rotate_landscape\", \"rotate_portrait\",
\t\t\"bar_swipe_left\", \"bar_swipe_right\"
\t)

\tprivate var targetPrefKey: String? = null""",
    "action key registry",
)
settings = replace_once(
    settings,
    """\tprivate fun onPreferenceChange(preference: Preference, newValue: Any?): Boolean {
\t\tif (newValue == \"custom_activity\") {
\t\t\thandleCustomActivitySelection(preference.key)
\t\t} else if (newValue == \"gesture_swipe_up\" || newValue == \"gesture_swipe_down\") {
\t\t\tshowSwipeForceDialog(preference.key)
\t\t}
\t\treturn true
\t}""",
    """\tprivate fun onPreferenceChange(preference: Preference, newValue: Any?): Boolean {
\t\tif (newValue == \"custom_activity\") {
\t\t\t// Commit the value only after the picker returns successfully. This also
\t\t\t// keeps full-bar swipe preferences from pointing to an empty target.
\t\t\thandleCustomActivitySelection(preference.key)
\t\t\treturn false
\t\t}
\t\tif (newValue == \"gesture_swipe_up\" || newValue == \"gesture_swipe_down\") {
\t\t\tshowSwipeForceDialog(preference.key)
\t\t}
\t\treturn true
\t}""",
    "picker commit behavior",
)
settings = regex_once(
    settings,
    r"\t\tval actionPreferences = listOf\(\n\t\t\t\"long_press_back\".*?\n\t\t\)",
    "\t\tval actionPreferences = actionPreferenceKeys",
    "API-filter action keys",
)
settings, count = re.subn(
    r"\t\tval actionPrefs = listOf\(\n\t\t\t\"long_press_back\".*?\n\t\t\)",
    "\t\tval actionPrefs = actionPreferenceKeys",
    settings,
    flags=re.S,
)
if count != 2:
    raise RuntimeError(f"summary/listener action keys: expected 2 matches, found {count}")
write(settings_path, settings)


# ---------------------------------------------------------------------------
# Actions and translations
# ---------------------------------------------------------------------------
arrays_path = "app/src/main/res/values/arrays.xml"
arrays = read(arrays_path)
arrays = replace_once(
    arrays,
    "\t\t<item>Swipe Down</item>\n\t\t<item>Custom Activity</item>",
    "\t\t<item>Swipe Down</item>\n\t\t<item>Previous App</item>\n\t\t<item>Next App</item>\n\t\t<item>Custom Activity</item>",
    "English action labels",
)
arrays = replace_once(
    arrays,
    "\t\t<item>gesture_swipe_down</item>\n\t\t<item>custom_activity</item>",
    "\t\t<item>gesture_swipe_down</item>\n\t\t<item>previous_app</item>\n\t\t<item>next_app</item>\n\t\t<item>custom_activity</item>",
    "English action values",
)
write(arrays_path, arrays)

arrays_es_path = "app/src/main/res/values-es/arrays.xml"
arrays_es = read(arrays_es_path)
arrays_es = replace_once(
    arrays_es,
    "\t\t<item>Deslizar hacia abajo</item>\n\t\t<item>Actividad personalizada</item>",
    "\t\t<item>Deslizar hacia abajo</item>\n\t\t<item>Aplicación anterior</item>\n\t\t<item>Aplicación siguiente</item>\n\t\t<item>Actividad personalizada</item>",
    "Spanish action labels",
)
write(arrays_es_path, arrays_es)


# ---------------------------------------------------------------------------
# Remove unnecessary overlay/notification setup from app and manifest
# ---------------------------------------------------------------------------
write(
    "app/src/main/java/com/zariep/opennavbar/MainActivity.kt",
    """package com.zariep.opennavbar

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.preference.PreferenceManager
import com.zariep.opennavbar.databinding.ActivityMainBinding

class MainActivity : AppCompatActivity() {

\tprivate lateinit var binding: ActivityMainBinding

\toverride fun onCreate(savedInstanceState: Bundle?) {
\t\tsuper.onCreate(savedInstanceState)

\t\tif (intent?.action == Intent.ACTION_APPLICATION_PREFERENCES) {
\t\t\tstartActivity(Intent(this, SettingsActivity::class.java))
\t\t\tfinish()
\t\t\treturn
\t\t}

\t\tval prefs = PreferenceManager.getDefaultSharedPreferences(this)
\t\twhen (prefs.getString(\"theme_mode\", \"system\")) {
\t\t\t\"light\" -> AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO)
\t\t\t\"dark\" -> AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES)
\t\t\telse -> AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)
\t\t}

\t\tbinding = ActivityMainBinding.inflate(layoutInflater)
\t\tsetContentView(binding.root)
\t\tsetupUI()
\t\tcheckServiceStatus()
\t}

\tprivate fun setupUI() {
\t\tbinding.settingsButton.setOnClickListener {
\t\t\tstartActivity(Intent(this, SettingsActivity::class.java))
\t\t}
\t\tbinding.enableServiceButton.setOnClickListener { openAccessibilitySettings() }
\t\tbinding.appInfoButton.setOnClickListener { openAppInfo() }
\t}

\tprivate fun checkServiceStatus() {
\t\tval enabled = isAccessibilityServiceEnabled()
\t\tbinding.accessibilityStatus.text = if (enabled) {
\t\t\tgetString(R.string.status_active)
\t\t} else {
\t\t\tgetString(R.string.status_required)
\t\t}
\t\tbinding.enableServiceButton.isEnabled = !enabled
\t\tbinding.statusText.text = if (enabled) {
\t\t\tgetString(R.string.status_operational)
\t\t} else {
\t\t\tgetString(R.string.status_config_required)
\t\t}
\t\tbinding.statusText.alpha = if (enabled) 1.0f else 0.6f
\t}

\tprivate fun openAppInfo() {
\t\ttry {
\t\t\tstartActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
\t\t\t\tdata = Uri.parse(\"package:$packageName\")
\t\t\t\tflags = Intent.FLAG_ACTIVITY_NEW_TASK
\t\t\t})
\t\t} catch (_: Exception) {
\t\t\ttry {
\t\t\t\tstartActivity(Intent(Settings.ACTION_SETTINGS))
\t\t\t} catch (_: Exception) {
\t\t\t\tToast.makeText(this, getString(R.string.error_open_settings), Toast.LENGTH_SHORT).show()
\t\t\t}
\t\t}
\t}

\tprivate fun openAccessibilitySettings() {
\t\ttry {
\t\t\tstartActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
\t\t\tToast.makeText(
\t\t\t\tthis,
\t\t\t\tgetString(R.string.msg_accessibility_hint),
\t\t\t\tToast.LENGTH_LONG
\t\t\t).show()
\t\t} catch (_: Exception) {
\t\t\tToast.makeText(this, getString(R.string.error_open_settings), Toast.LENGTH_SHORT).show()
\t\t}
\t}

\tprivate fun isAccessibilityServiceEnabled(): Boolean {
\t\tval manager = getSystemService(ACCESSIBILITY_SERVICE) as
\t\t\tandroid.view.accessibility.AccessibilityManager
\t\tval expected = android.content.ComponentName(this, NavigationOverlayService::class.java)

\t\treturn manager.getEnabledAccessibilityServiceList(
\t\t\tandroid.accessibilityservice.AccessibilityServiceInfo.FEEDBACK_ALL_MASK
\t\t).any { service ->
\t\t\tandroid.content.ComponentName(
\t\t\t\tservice.resolveInfo.serviceInfo.packageName,
\t\t\t\tservice.resolveInfo.serviceInfo.name
\t\t\t) == expected
\t\t}
\t}

\toverride fun onResume() {
\t\tsuper.onResume()
\t\tcheckServiceStatus()
\t}
}
""",
)

write(
    "app/src/main/res/layout/activity_main.xml",
    """<?xml version=\"1.0\" encoding=\"utf-8\"?>
<androidx.constraintlayout.widget.ConstraintLayout
\txmlns:android=\"http://schemas.android.com/apk/res/android\"
\txmlns:app=\"http://schemas.android.com/apk/res-auto\"
\txmlns:tools=\"http://schemas.android.com/tools\"
\tandroid:layout_width=\"match_parent\"
\tandroid:layout_height=\"match_parent\"
\tandroid:padding=\"32dp\"
\tandroid:background=\"?android:attr/windowBackground\"
\ttools:context=\".MainActivity\">

\t<TextView
\t\tandroid:id=\"@+id/titleText\"
\t\tandroid:layout_width=\"wrap_content\"
\t\tandroid:layout_height=\"wrap_content\"
\t\tandroid:text=\"@string/app_name\"
\t\tandroid:textSize=\"28sp\"
\t\tandroid:letterSpacing=\"-0.02\"
\t\tandroid:textColor=\"?attr/colorOnSurface\"
\t\tandroid:fontFamily=\"sans-serif-medium\"
\t\tapp:layout_constraintStart_toStartOf=\"parent\"
\t\tapp:layout_constraintTop_toTopOf=\"parent\" />

\t<TextView
\t\tandroid:id=\"@+id/statusText\"
\t\tandroid:layout_width=\"0dp\"
\t\tandroid:layout_height=\"wrap_content\"
\t\tandroid:layout_marginTop=\"8dp\"
\t\tandroid:text=\"@string/title_sys_config\"
\t\tandroid:textAllCaps=\"true\"
\t\tandroid:textSize=\"12sp\"
\t\tandroid:letterSpacing=\"0.1\"
\t\tandroid:textColor=\"?attr/colorOutline\"
\t\tapp:layout_constraintEnd_toEndOf=\"parent\"
\t\tapp:layout_constraintStart_toStartOf=\"parent\"
\t\tapp:layout_constraintTop_toBottomOf=\"@id/titleText\" />

\t<com.google.android.material.card.MaterialCardView
\t\tandroid:id=\"@+id/permissionsCard\"
\t\tandroid:layout_width=\"0dp\"
\t\tandroid:layout_height=\"wrap_content\"
\t\tandroid:layout_marginTop=\"32dp\"
\t\tapp:cardElevation=\"0dp\"
\t\tapp:strokeWidth=\"1dp\"
\t\tapp:strokeColor=\"?attr/colorOutlineVariant\"
\t\tapp:cardBackgroundColor=\"@android:color/transparent\"
\t\tapp:cardCornerRadius=\"16dp\"
\t\tapp:layout_constraintEnd_toEndOf=\"parent\"
\t\tapp:layout_constraintStart_toStartOf=\"parent\"
\t\tapp:layout_constraintTop_toBottomOf=\"@id/statusText\">

\t\t<RelativeLayout
\t\t\tandroid:layout_width=\"match_parent\"
\t\t\tandroid:layout_height=\"wrap_content\"
\t\t\tandroid:padding=\"20dp\">

\t\t\t<LinearLayout
\t\t\t\tandroid:layout_width=\"wrap_content\"
\t\t\t\tandroid:layout_height=\"wrap_content\"
\t\t\t\tandroid:layout_centerVertical=\"true\"
\t\t\t\tandroid:orientation=\"vertical\">

\t\t\t\t<TextView
\t\t\t\t\tandroid:layout_width=\"wrap_content\"
\t\t\t\t\tandroid:layout_height=\"wrap_content\"
\t\t\t\t\tandroid:text=\"@string/label_accessibility\"
\t\t\t\t\tandroid:textColor=\"?attr/colorOnSurface\"
\t\t\t\t\tandroid:textSize=\"16sp\" />

\t\t\t\t<TextView
\t\t\t\t\tandroid:id=\"@+id/accessibilityStatus\"
\t\t\t\t\tandroid:layout_width=\"wrap_content\"
\t\t\t\t\tandroid:layout_height=\"wrap_content\"
\t\t\t\t\tandroid:alpha=\"0.6\"
\t\t\t\t\tandroid:text=\"@string/status_off\"
\t\t\t\t\tandroid:textColor=\"?attr/colorOnSurface\"
\t\t\t\t\tandroid:textSize=\"13sp\" />
\t\t\t</LinearLayout>

\t\t\t<Button
\t\t\t\tandroid:id=\"@+id/enableServiceButton\"
\t\t\t\tstyle=\"@style/Widget.Material3.Button.TonalButton\"
\t\t\t\tandroid:layout_width=\"wrap_content\"
\t\t\t\tandroid:layout_height=\"wrap_content\"
\t\t\t\tandroid:layout_alignParentEnd=\"true\"
\t\t\t\tandroid:text=\"@string/btn_enable\" />
\t\t</RelativeLayout>
\t</com.google.android.material.card.MaterialCardView>

\t<Button
\t\tandroid:id=\"@+id/settingsButton\"
\t\tstyle=\"@style/Widget.Material3.Button\"
\t\tandroid:layout_width=\"0dp\"
\t\tandroid:layout_height=\"60dp\"
\t\tandroid:layout_marginTop=\"32dp\"
\t\tandroid:text=\"@string/btn_customization\"
\t\tapp:layout_constraintEnd_toEndOf=\"parent\"
\t\tapp:layout_constraintStart_toStartOf=\"parent\"
\t\tapp:layout_constraintTop_toBottomOf=\"@id/permissionsCard\" />

\t<Button
\t\tandroid:id=\"@+id/appInfoButton\"
\t\tstyle=\"@style/Widget.Material3.Button.OutlinedButton\"
\t\tandroid:layout_width=\"0dp\"
\t\tandroid:layout_height=\"wrap_content\"
\t\tandroid:layout_marginTop=\"12dp\"
\t\tandroid:text=\"@string/btn_go_to_info\"
\t\tapp:layout_constraintEnd_toEndOf=\"parent\"
\t\tapp:layout_constraintStart_toStartOf=\"parent\"
\t\tapp:layout_constraintTop_toBottomOf=\"@id/settingsButton\" />

</androidx.constraintlayout.widget.ConstraintLayout>
""",
)

write(
    "app/src/main/AndroidManifest.xml",
    """<?xml version=\"1.0\" encoding=\"utf-8\"?>
<manifest xmlns:android=\"http://schemas.android.com/apk/res/android\"
\txmlns:tools=\"http://schemas.android.com/tools\">

\t<queries>
\t\t<intent>
\t\t\t<action android:name=\"android.intent.action.MAIN\" />
\t\t\t<category android:name=\"android.intent.category.LAUNCHER\" />
\t\t</intent>
\t</queries>

\t<uses-permission android:name=\"android.permission.VIBRATE\" />

\t<application
\t\tandroid:name=\".OpenNavBarApp\"
\t\tandroid:allowBackup=\"true\"
\t\tandroid:icon=\"@mipmap/ic_launcher\"
\t\tandroid:label=\"${appLabel}\"
\t\tandroid:supportsRtl=\"true\"
\t\tandroid:theme=\"@style/Theme.CustomNav\"
\t\ttools:targetApi=\"31\">

\t\t<activity
\t\t\tandroid:name=\".MainActivity\"
\t\t\tandroid:exported=\"true\"
\t\t\tandroid:configChanges=\"uiMode\">
\t\t\t<intent-filter>
\t\t\t\t<action android:name=\"android.intent.action.MAIN\" />
\t\t\t\t<category android:name=\"android.intent.category.LAUNCHER\" />
\t\t\t</intent-filter>

\t\t\t<intent-filter>
\t\t\t\t<action android:name=\"android.intent.action.APPLICATION_PREFERENCES\" />
\t\t\t\t<category android:name=\"android.intent.category.DEFAULT\" />
\t\t\t</intent-filter>
\t\t</activity>

\t\t<activity
\t\t\tandroid:name=\".SettingsActivity\"
\t\t\tandroid:exported=\"false\" />

\t\t<activity
\t\t\tandroid:name=\".RestartActivity\"
\t\t\tandroid:label=\"Restart OpenNavBar\"
\t\t\tandroid:theme=\"@android:style/Theme.Translucent.NoTitleBar\"
\t\t\tandroid:excludeFromRecents=\"true\"
\t\t\tandroid:exported=\"true\">
\t\t\t<intent-filter>
\t\t\t\t<action android:name=\"${applicationId}.RESTART\" />
\t\t\t\t<category android:name=\"android.category.DEFAULT\" />
\t\t\t</intent-filter>
\t\t</activity>

\t\t<activity
\t\t\tandroid:name=\".ActivityPickerActivity\"
\t\t\tandroid:label=\"Choose Activity\"
\t\t\tandroid:theme=\"@style/Theme.Material3.DayNight.NoActionBar\" />

\t\t<meta-data
\t\t\tandroid:name=\"android.app.shortcuts\"
\t\t\tandroid:resource=\"@xml/shortcuts\" />

\t\t<service
\t\t\tandroid:name=\".NavigationOverlayService\"
\t\t\tandroid:enabled=\"true\"
\t\t\tandroid:exported=\"false\"
\t\t\tandroid:permission=\"android.permission.BIND_ACCESSIBILITY_SERVICE\">
\t\t\t<intent-filter>
\t\t\t\t<action android:name=\"android.accessibilityservice.AccessibilityService\" />
\t\t\t</intent-filter>
\t\t\t<meta-data
\t\t\t\tandroid:name=\"android.accessibilityservice\"
\t\t\t\tandroid:resource=\"@xml/accessibility_service_config\" />
\t\t</service>
\t</application>
</manifest>
""",
)


# Version must advance for Android to accept the update over the current build.
build_path = "app/build.gradle.kts"
build = read(build_path)
build = replace_once(build, "\t\tversionCode = 5", "\t\tversionCode = 6", "version code")
build = replace_once(build, "\t\tversionName = \"0.0.5-7\"", "\t\tversionName = \"0.0.5-8\"", "version name")
write(build_path, build)

print("OpenNavBar fixes applied successfully")
