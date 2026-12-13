# Repository instructions

- Follow `docs/engineering/PROJECT-PLAYBOOK.md` for project-wide engineering and documentation authority rules.
- Treat `ROADMAP.md`, `TODO.md`, and other project-global current-state documentation as authoritative only on `main`.
- On development branches, document the branch delta rather than maintaining an independent project-wide state.
- Before using or updating canonical planning/docs from a side branch, compare against the current `main` version.
- Language for code, comments, UI texts, commits and docs: American English.
- This is an independent fork of OpenNavBar by ItsZariep. Upstream changes are not merged automatically; take one over only when asked.
- The app adds no permissions beyond the ones of upstream 0.0.6.
- Never rename a preference key or a stored action value. Installed copies and exported backups depend on them.

## README style

- Centered icon on top, title, bold tagline, one badge row (at most six).
- Every `##` heading starts with an emoji. Fixed ones: ✨ Features,
  📦 Installation, 🚀 Usage, ⚙️ Configuration, 🖼️ Screenshots,
  🩺 Troubleshooting, 💬 Support, 🙏 Credits, 📄 License. Other sections get
  a fitting emoji of their own, never one twice per file.
- Install path first, features as bullets, configuration as a table, one
  screenshot when there is a UI, GitHub alerts for warnings.

## Verified for real

A change counts as checked only when:

1. `gradle --no-daemon assembleDebug assembleRelease lintDebug` passes with JDK 17. The project has no unit tests.
2. The debug build was installed on a physical phone and the changed behavior was used there: the bar, the affected action or setting, and the log read for crashes.

## Branches and releases

- Default branch: `main`. Pull requests are squash merged.
- A change to the README alone is pushed straight to `main`, without a pull request.
- A release needs approval first. Raise `versionCode` and `versionName` in `app/build.gradle.kts`, add `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt`, merge, then push a tag named after `versionName` on the merge commit. `.github/workflows/release.yml` builds and signs the APK, verifies the signature and creates the GitHub release with the changelog as notes.
- The release workflow signs with the repository secrets `RELEASE_KEYSTORE_BASE64`, `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_ALIAS` and `RELEASE_KEY_PASSWORD`. Locally the build reads the same names from `local.properties`, with `RELEASE_STORE_FILE` pointing to the keystore outside the repository. Every release must be signed with the same key, or installed copies cannot update.
