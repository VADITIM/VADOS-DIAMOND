# DIAMOND

**The Android app establishes the foundation.** `android/` is the one client being worked on: every feature, design and behaviour is decided there first, and the iPad, Windows and Linux apps follow it later. Build, run and release only Android until the user says otherwise; do not touch, build or port `ios/` or `windows/` unasked.

**Releases.** Every release is named DIAMOND and, once the other clients follow again, carries all four builds: the iPad IPA, the Windows installer and portable exe, the Linux packages and the Android APK. For now a release carries only the Android APK: each build for the phone replaces `DIAMOND-<VERSION>.apk` on the `v<VERSION>` release, marked latest, with no suffix on tags or files.

The GitHub workflow (`.github/workflows/build.yml`, iPad, Windows, Linux and the Swift core) runs only when started by hand while Android is the focus; restore its `push` and `pull_request` triggers when the other clients follow again.

This project is built on V/AS (VAD/OS APPLICATION SYSTEMS), base register. Read the V/AS clone's `SKILL.md` (`C:\Users\vn\source\VADOS-APPLICATION-SYSTEMS\SKILL.md`); V/AS is never copied into this repository.

- Spec: `spec/notes-app-spec.md` is the reference. Decisions taken while building are logged in its section 11 and in `.claude/docs/decisions.md`.
- `ios/NotesCore` is the platform-free core (schema, journal, merge, sync). It builds and tests with `swift test` on macOS, Linux and Windows.
- `ios/Diamond` is the SwiftUI iPad app. Generate the Xcode project with `xcodegen` inside `ios/`.
- The app is a vault (spec section 12): a plain folder tree where `.md` text notes and `.vnote` canvas notes live side by side, readable by Obsidian. `ios/` and `windows/` still use the version 1 notebook repository until they migrate (spec 12.5).
- `android/` is the Kotlin and Compose app (spec section 13), shaped like VAD/OS Gallery: `:app`, `:feature:explorer`, `:feature:markdown`, `:feature:canvas`, `:core:design`, `:core:ui`, and `:core:vault`, the platform-free vault core in plain Kotlin. `./gradlew.bat :core:vault:test` and `./gradlew.bat assembleDebug` inside `android/` with `JAVA_HOME=C:\Users\vn\dependencies\jdk-17`; the SDK is `C:\Users\vn\dependencies\android-sdk` and the `s25` emulator.
- `windows/` is the Tauri app for Windows and Linux, a behaviour-for-behaviour port of the iPad app. `windows/src` is plain ES modules with no build step; `npx tauri build` inside `windows/` makes the installers.
- `shared/tokens.json` is the one definition of colours, slots and motion. Both clients read it.
- Version: `VERSION` holds the current version (2.0.8). Every commit and push is a Patch bump (the user asked for patch always, without asking): bump `VERSION` and every manifest (`ios/project.yml` MARKETING_VERSION, `windows/package.json`, `windows/src-tauri/tauri.conf.json`, `windows/src-tauri/Cargo.toml`; Android reads `VERSION` itself), and add the entry to `.claude/changelogs/DD-MM-YY.md`.
- Signing: `android/signing/diamond.keystore` signs every build. When the phone is reachable over wireless ADB for the first time, follow `.claude/docs/phone-signing.md` to link it.
- Code carries no comments and no abbreviated names (V/AS module 09). Reasons go to `.claude/docs/`.
