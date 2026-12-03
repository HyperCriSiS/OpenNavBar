# OpenNavBar Roadmap

## Baseline
- Source of truth reset to the supplied upstream OpenNavBar snapshot.
- Android permissions are preserved exactly as supplied in the imported project; feature work adds none.

## Implemented in this reset
- [x] Automatic navbar thickness from system navigation-bar insets, with manual fallback.
- [x] Live power-save color refresh when Android power saver changes state.
- [x] Full-bar swipe action picker compatibility filtering includes full-bar and rotation actions.
- [x] Cycle through recently active foreground apps without adding permissions.
- [x] Recover OpenNavBar after IME/voice-input window transitions (including FUTO Voice Input) by tracking window-list changes and resynchronizing navbar/keyboard state.

## Added in 0.1.0
- [x] Previous app and Next app actions; the cycle action became a last-app toggle.
- [x] Switch keyboard action between two configurable keyboards, and an optional keyboard button in the bar.
- [x] Icon size for all buttons and per button.
- [x] Switch for hiding in fullscreen.
- [x] The bar hides at once when a keyboard opens.
- [x] Settings import checks its values before writing.

## Direction
- This fork is developed independently of upstream from release 0.0.6 on. Upstream changes are not merged automatically.

## Verification
- [x] CI debug APK build passes.
- [ ] Test 3-button and gesture navigation modes on-device.
- [ ] Test power-save transition while overlay stays visible.
- [ ] Test full-bar swipe custom activity and swipe gesture actions.
- [ ] Test recent-app cycling across at least three launchable apps.
- [ ] Test FUTO Voice Input entry/exit and confirm OpenNavBar returns after the voice/IME window closes.
