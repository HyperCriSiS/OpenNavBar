# OpenNavBar Roadmap

## Baseline
- Source of truth reset to the supplied upstream OpenNavBar snapshot.
- Android permissions are preserved exactly as supplied in the imported project; feature work adds none.

## Implemented in this reset
- [x] Automatic navbar thickness from system navigation-bar insets, with manual fallback.
- [x] Live power-save color refresh when Android power saver changes state.
- [x] Full-bar swipe action picker compatibility filtering includes full-bar and rotation actions.
- [x] Cycle through recently active foreground apps without adding permissions.

## Verification
- [ ] CI debug APK build passes.
- [ ] Test 3-button and gesture navigation modes on-device.
- [ ] Test power-save transition while overlay stays visible.
- [ ] Test full-bar swipe custom activity and swipe gesture actions.
- [ ] Test recent-app cycling across at least three launchable apps.
