# Working in this repo

Short list. These are the things that are easy to get wrong and expensive to
notice late.

## If you changed the UI, refresh the snapshots

```bash
./tools/snapshots.sh
```

`docs/screenshots/` holds a reference capture of every screen, and they are
committed. The point is the diff: if a screen moved and nobody meant it to, it
shows up there and nowhere else.

They are byte-identical run to run, which is what makes that work — the script
pins the screen size, crops the status bar off, pins the app's settings and
seeds data relative to today. So a changed PNG means the UI changed. Do not
commit a UI change without re-running it, and do look at what came out.

It needs a connected device or emulator and `ffmpeg` on PATH. The app must
already have a data folder chosen on that device; the script keeps the folder
grant and pins everything else.

If it fails with `expected "..." on screen`, a tap landed in the wrong place —
usually because the layout moved. Fix the coordinates in the script; that guard
exists so a wrong screenshot is never silently saved.

## A green `:ui:assembleDebug` proves nothing about portability

Shared code compiled for the Android target can see `android.*` and `java.*`, so
a `Context` in a screen builds there without complaint. Only the canary catches
it:

```bash
./gradlew :core:compileKotlinLinuxX64 :ui:compileKotlinWasmJs
```

Run it after touching `:core` or `:ui`. CI runs it on every build. When the UI
first moved into `:ui`, `assembleDebug` passed on the first attempt and the
canary then found eight separate platform leaks.

New `expect` declarations need an actual in `ui/src/wasmJsMain/` too. Those stubs
are empty on purpose — that target is never run — but the canary will not link
without them.

## Platform code implements a port; it does not own logic

The platform boundary is three ports in `:core` (`DocumentStore`,
`KeyValueStore`, `ReminderScheduler`) and five seams in `:ui` (`Platform.kt`).
If you are about to add a rule to `SafStore` or `DirectoryStore`, it belongs in
`CsvStore` instead. Those two drifted apart once already and the CLI wrote a
nine-column row under an eight-column header.

See `docs/ios-port.md` before doing anything iOS-shaped.

## Icons come from `material-icons-core`, deliberately

`compose.materialIconsExtended` is the accessor Compose Multiplatform
advertises, and it is the same icons plus about two thousand more — 15 MB of dex
that R8 strips from release builds but not from debug. If the core set has no
icon for what you need, draw it in `ui/.../Icons.kt` like the other six.

## Version pins move as a set

AGP → compileSdk → androidx → Compose Multiplatform → Kotlin. The reasons are at
the top of the root `build.gradle.kts` and in `docs/ios-port.md`. Compose
Multiplatform 1.12 in particular does not work here; it needs compileSdk 37 and
AGP 9.1.

## Product

Counts, not scores. No targets, no streak-shaming, no editorialising about what
somebody ate. The stress label keeps whatever casing it was typed with.
