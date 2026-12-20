# Merging the PC's unpushed work (for the Claude session at home)

Written 20-12-26 from a cloud session. The user built 2.0.0 on the PC from changes that were never pushed, then lost them from the phone when CI APKs (2.0.1 to 2.0.3) replaced it. Everything below was rebuilt in the cloud from the user's description and is on `main`. The PC probably still holds the originals as uncommitted changes or stashes.

## Steps

1. On the PC, before pulling: `git status`, `git stash list`, `git diff --stat`. Commit the local work on a branch (`git switch -c pc-work && git add -A && git commit`), or stash it.
2. `git switch main && git pull`, then `git merge pc-work` (or `git stash pop`).
3. Resolve conflicts by keeping one implementation per feature. Prefer the PC's version when the user remembers it working better, but keep the fixes listed under each file below.
4. Ask the user Major, Minor or Patch, bump `VERSION` and every manifest, add the changelog entry, push.

## What main now has, by file, and what to keep in a merge

- `android/feature/markdown/.../MarkdownTransformation.kt`, `Pictures.kt`, `MarkdownScreen.kt`: inline pictures collapse to one placeholder character with a paragraph line height (`Collapse`, `CollapseMapping`), drawn by `PictureOverlay`. Keep this even if the PC had its own picture view: laying the raw base64 out crashed the app with three photos. `Pictures.move` and the long-press drag in `PictureFrameView` move pictures between lines. `QuietToolbar` and `PressTracker` suppress the system paste menu on a plain tap.
- `MarkdownControls.kt`: rewritten. Picture button bottom left, render toggle bottom right, nav pill bottom centre with the secondary nav (`SecondaryNavigation`). `MarkdownControls(onPicture, onEdit)`. Faces and the Style toggle removed; `Preferences.textFace` and `isStyledWhileTyping` still exist in `:core:design` but the editor ignores them.
- `MarkdownEditing.kt`: `cycleHeading`, `codeBlock`, `closeFence` added.
- `:core:vault` `MarkdownStyles.kt`, `CodeLanguages.kt`: fenced code blocks highlight by language. `VaultPath.trail()` for the top pill caption. `Galaxy.kt` for the graph's Galaxy view. `GraphNode.length`.
- `android/feature/graph/GraphScreen.kt`: Galaxy view mode (`GraphStyle` and `galaxyGrouping` in `Preferences`).
- `android/core/ui/.../HoldMenu.kt`: `HoldMenuRequest.rows` (a list of rows) replaces `options`; the menu always opens below the anchor or lifted face, centred on the finger's X. Any PC caller passing `options` must pass `listOf(listOf(...))` rows.
- `android/feature/explorer/ExplorerScreen.kt`: `menuFor` builds the rows View/Hide, Add/Move, Rename/Style, Delete; `onView` added. The Style panel (`IconPicker` with `onColor`) shows for every folder; `ExplorerState.setColor`. Row and card entrances no longer translate on Y.
- `android/app/build.gradle.kts`, `.github/workflows/build.yml`: release signing from the `diamond` signing config (see below). CI publishes `v<VERSION>` only when the key secret exists.

## Signing: one key for every release

The phone only updates in place when every APK carries the same key. Use the PC's debug key, which signed the 2.0.0 the user first installed:

```powershell
$bytes = [IO.File]::ReadAllBytes("$env:USERPROFILE\.android\debug.keystore")
[Convert]::ToBase64String($bytes) | gh secret set DIAMOND_KEYSTORE_BASE64 -R VADITIM/VADOS-DIAMOND
```

Its passwords are the Android defaults (`android`, alias `androiddebugkey`), which the build uses when the other secrets are absent. For PC builds to match, either keep building with that debug key or copy the file to `android/signing/diamond.keystore` (git ignores it). Never commit a keystore: the repository is public.

If 2.0.1, 2.0.2 or 2.0.3 from CI is installed on the phone, uninstall it once (it carried a throwaway CI key), then install the next release; from then on releases update in place.
