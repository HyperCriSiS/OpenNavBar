from pathlib import Path
import re


def replace_once(text: str, old: str, new: str, label: str) -> str:
    count = text.count(old)
    if count != 1:
        raise RuntimeError(f"{label}: expected 1 match, found {count}")
    return text.replace(old, new, 1)


settings_path = Path("app/src/main/java/com/zariep/opennavbar/SettingsFragment.kt")
settings = settings_path.read_text(encoding="utf-8")
pattern = re.compile(
    r"\tprivate val activityPickerLauncher =.*?\n\tprivate fun handleCustomActivitySelection",
    re.S,
)
replacement = '''\tprivate val activityPickerLauncher =
\t\tregisterForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
\t\t\tval key = targetPrefKey
\t\t\tval component = result.data?.getStringExtra("selected_component")

\t\t\tif (result.resultCode == Activity.RESULT_OK && key != null && component != null) {
\t\t\t\tpreferenceManager.sharedPreferences?.edit()
\t\t\t\t\t?.putString("${key}_custom_target", component)
\t\t\t\t\t?.apply()

\t\t\t\tfindPreference<ListPreference>(key)?.value = "custom_activity"
\t\t\t\tupdateSummaries()
\t\t\t}
\t\t\ttargetPrefKey = null
\t\t}

\tprivate fun handleCustomActivitySelection'''
settings, count = pattern.subn(replacement, settings, count=1)
if count != 1:
    raise RuntimeError(f"activity picker launcher: expected 1 match, found {count}")
settings_path.write_text(settings, encoding="utf-8")

service_path = Path("app/src/main/java/com/zariep/opennavbar/NavigationOverlayService.kt")
service = service_path.read_text(encoding="utf-8")

service = replace_once(
    service,
    '''\tprivate fun hideOverlay() {
\t\tif (overlayView == null || isHidden) return
\t\t\tval position = resolvePosition()

\t\t\tval tx = when (position) {
\t\t\t\t"left" -> -overlayView!!.width.toFloat()
\t\t\t\t"right" -> overlayView!!.width.toFloat()
\t\t\t\telse -> 0f
\t\t\t}
\t\t\tval ty = when (position) {
\t\t\t\t"bottom" -> overlayView!!.height.toFloat()
\t\t\t\telse -> 0f
\t\t\t}

\t\t\toverlayView?.animate()
\t\t\t?.translationX(tx)
\t\t\t?.translationY(ty)
\t\t\t?.alpha(0f)
\t\t\t?.setDuration(250)
\t\t\t?.withEndAction {
\t\t\t\toverlayView?.visibility = View.GONE
\t\t\t\tisHidden = true
\t\t\t\tenableRevealZoneTouch()
\t\t\t}
\t\t\t?.start()
\t}''',
    '''\tprivate fun hideOverlay() {
\t\tval view = overlayView ?: return
\t\tif (isHidden) return

\t\tisHidden = true
\t\tval position = resolvePosition()
\t\tval tx = when (position) {
\t\t\t"left" -> -view.width.toFloat()
\t\t\t"right" -> view.width.toFloat()
\t\t\telse -> 0f
\t\t}
\t\tval ty = when (position) {
\t\t\t"bottom" -> view.height.toFloat()
\t\t\telse -> 0f
\t\t}

\t\tview.animate().cancel()
\t\tview.animate()
\t\t\t.translationX(tx)
\t\t\t.translationY(ty)
\t\t\t.alpha(0f)
\t\t\t.setDuration(250)
\t\t\t.withEndAction {
\t\t\t\tif (isHidden && overlayView === view) {
\t\t\t\t\tview.visibility = View.GONE
\t\t\t\t\tenableRevealZoneTouch()
\t\t\t\t}
\t\t\t}
\t\t\t.start()
\t}''',
    "hide animation state",
)

service = replace_once(
    service,
    '''\tprivate fun restoreOverlayIfAllowed() {
\t\tif (isLockHidden || isFullscreenHidden || isKeyboardHidden) return
\t\tif (prefs.getBoolean("auto_hide_enabled", false)) return
\t\tif (checkIsKeyboardVisible()) return
\t\tshowOverlayAnimated()
\t}''',
    '''\tprivate fun restoreOverlayIfAllowed() {
\t\tif (isLockHidden || isFullscreenHidden || isKeyboardHidden) return
\t\tif (prefs.getBoolean("auto_hide_enabled", false)) return
\t\tif (prefs.getBoolean("hide_on_keyboard", true) && checkIsKeyboardVisible()) return
\t\tshowOverlayAnimated()
\t}''',
    "restore conditions",
)

pattern = re.compile(
    r"\toverride fun onSharedPreferenceChanged\(.*?\n\t}\n\n\tprivate fun dpToPx",
    re.S,
)
replacement = '''\toverride fun onSharedPreferenceChanged(sharedPreferences: SharedPreferences?, key: String?) {
\t\thandler.post {
\t\t\twhen (key) {
\t\t\t\t"auto_hide_enabled" -> {
\t\t\t\t\tautoHideRunnable?.let(handler::removeCallbacks)
\t\t\t\t\tautoHideRunnable = null
\t\t\t\t\tif (prefs.getBoolean("auto_hide_enabled", false)) {
\t\t\t\t\t\tif (!isHidden) scheduleAutoHide()
\t\t\t\t\t} else if (isHidden && !isFullscreenHidden && !isKeyboardHidden && !isLockHidden) {
\t\t\t\t\t\tshowOverlayAnimated()
\t\t\t\t\t}
\t\t\t\t\tshowRevealZone()
\t\t\t\t\tupdateOverlayLive()
\t\t\t\t}
\t\t\t\t"hide_on_keyboard" -> {
\t\t\t\t\tif (!prefs.getBoolean("hide_on_keyboard", true)) {
\t\t\t\t\t\tcancelKeyboardHide()
\t\t\t\t\t\tval wasKeyboardHidden = isKeyboardHidden
\t\t\t\t\t\tisKeyboardHidden = false
\t\t\t\t\t\tif (wasKeyboardHidden) restoreOverlayIfAllowed()
\t\t\t\t\t}
\t\t\t\t\tshowRevealZone()
\t\t\t\t\tupdateOverlayLive()
\t\t\t\t}
\t\t\t\t"hide_on_fullscreen" -> {
\t\t\t\t\tif (!prefs.getBoolean("hide_on_fullscreen", true)) {
\t\t\t\t\t\tcancelFullscreenHide()
\t\t\t\t\t\tval wasFullscreenHidden = isFullscreenHidden
\t\t\t\t\t\tisFullscreenHidden = false
\t\t\t\t\t\tif (wasFullscreenHidden) restoreOverlayIfAllowed()
\t\t\t\t\t}
\t\t\t\t\toverlayView?.let(ViewCompat::requestApplyInsets)
\t\t\t\t\tupdateOverlayLive()
\t\t\t\t}
\t\t\t\t"require_slide_gesture", "reveal_zone_thickness" -> {
\t\t\t\t\tshowRevealZone()
\t\t\t\t\tupdateOverlayLive()
\t\t\t\t}
\t\t\t\telse -> updateOverlayLive()
\t\t\t}
\t\t}
\t}

\tprivate fun dpToPx'''
service, count = pattern.subn(replacement, service, count=1)
if count != 1:
    raise RuntimeError(f"preference change handling: expected 1 match, found {count}")

pattern = re.compile(
    r"\tprivate fun performAppSwitch\(previous: Boolean\) \{.*?\n\t}\n\n\tprivate fun performSwipeGesture",
    re.S,
)
replacement = '''\tprivate fun performAppSwitch(previous: Boolean) {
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
\t\t\t\tandroid.accessibilityservice.GestureDescription.StrokeDescription(path, 0, 250)
\t\t\t)
\t\t\t.build()

\t\t// Temporarily pass touches through the accessibility overlay so the
\t\t// bottom-edge gesture reaches SystemUI instead of triggering OpenNavBar again.
\t\tval view = overlayView
\t\tval wasTouchable = view?.let {
\t\t\tval params = it.layoutParams as WindowManager.LayoutParams
\t\t\tval touchable = params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE == 0
\t\t\tif (touchable) {
\t\t\t\tparams.flags = params.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
\t\t\t\twindowManager.updateViewLayout(it, params)
\t\t\t}
\t\t\ttouchable
\t\t} ?: false

\t\thandler.postDelayed({
\t\t\tval accepted = dispatchGesture(gesture, null, null)
\t\t\tif (!accepted) performGlobalAction(GLOBAL_ACTION_RECENTS)

\t\t\thandler.postDelayed({
\t\t\t\tif (wasTouchable && overlayView === view && view != null) {
\t\t\t\t\tval params = view.layoutParams as WindowManager.LayoutParams
\t\t\t\t\tparams.flags = params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
\t\t\t\t\twindowManager.updateViewLayout(view, params)
\t\t\t\t}
\t\t\t}, 350)
\t\t}, 32)
\t\tscheduleAutoHide()
\t}

\tprivate fun performSwipeGesture'''
service, count = pattern.subn(replacement, service, count=1)
if count != 1:
    raise RuntimeError(f"app switch gesture: expected 1 match, found {count}")

service_path.write_text(service, encoding="utf-8")
print("Final navbar refinements applied")
