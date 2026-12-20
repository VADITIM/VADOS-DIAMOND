# Linking the phone to the DIAMOND signing key (for the AI on the PC)

Written 20-12-26. Do this the first time this session reaches the phone over wireless ADB.

## The key

- `android/signing/diamond.keystore`, PKCS12, alias `diamond`, store and key password `diamond-signing`, RSA 4096, valid 100 years.
- Certificate SHA-256: `C3:D3:F7:3F:E7:24:B9:85:8D:23:2E:1C:18:42:9A:52:30:26:27:36:74:36:63:A4:6F:08:CF:AB:54:17:6E:27`
- The user chose to commit it although the repository is public; anyone can sign APKs that update the app. If the repository stays public, offer to move the key to a secret later (`DIAMOND_KEYSTORE_BASE64`, see `merge-from-pc.md`).
- `android/app/build.gradle.kts` signs both `debug` and `release` with it whenever the file exists, so `gradlew.bat assembleDebug`, `assembleRelease` and CI releases all carry the same certificate. `DIAMOND_KEYSTORE` (and the password variables) override it.

## Linking the phone

1. `adb devices` must list the phone (wireless: `adb pair` and `adb connect` with the address from Developer options, Wireless debugging).
2. Read the installed app's certificate:
   `adb shell pm path com.vaditim.notes`, then `adb pull <path> installed.apk` and `apksigner verify --print-certs installed.apk` (apksigner is in `C:\Users\vn\dependencies\android-sdk\build-tools\<version>`).
3. If its SHA-256 equals the one above, nothing to do: releases and PC builds already update in place.
4. If it differs (the 2.0.0 PC debug build, or 2.0.1 to 2.0.3 from CI), the app cannot update in place:
   - Ask the user before touching anything, and make sure no notes are lost: uninstalling erases the app's private storage. Check where the vault lives (Settings, Cloud, storage folder) and that it is synced to GitHub or in shared storage; if it is app-private, pull it first with `adb shell run-as` (debug builds) or ask the user to sync.
   - With the user's go-ahead: `adb uninstall com.vaditim.notes`, then `adb install -r` the newest APK (built on the PC with the key, or `DIAMOND-<VERSION>.apk` from the latest GitHub release).
   - Read the certificate again (step 2) and confirm it matches.
5. Tell the user it is linked: every later APK from the PC or GitHub installs over it.
