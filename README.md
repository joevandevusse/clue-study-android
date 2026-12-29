# clue-study-android

Offline Jeopardy! flashcards for Android: the study part of [Jeopardy Clue Study](https://github.com/joevandevusse/JeopardyClueStudy), built to work with no connection. The plan is in [`docs/ANDROID_APP_PLAN.md`](https://github.com/joevandevusse/JeopardyClueStudy/blob/main/docs/ANDROID_APP_PLAN.md) in that repo.

**Status:** phase 6 of 7. Study mode works: timed flashcards (15 s, 40 s for Final Jeopardy), reveal, Miss / Got it or swipe, pause and auto-pause, session score. It has the real clue pack (173,496 clues from Season 30 on, in 43 topics), and Tracking saves results on the phone, then syncs them to ClueApi at home.

## How it works

- The clues ship inside the app as `clues.db`, a SQLite file built by ClueStorer's `pipeline/export_clue_pack.py`. Room opens it with `createFromAsset`.
- The pack is **not committed**. At build time, Gradle copies it from `../ClueStorer/build/clue-pack/clues.db` into the app's assets. To use a different file, pass `-PcluePack=/path/to/clues.db`.
- The on-device copy is named after a hash of the pack, so installing a build with a new pack replaces the old copy automatically.
- A pack built with `--no-topics` is marked temporary, and the app shows a "Temporary clue pack" banner (and, from phase 3, stays in Practice).

## Sync

In **Settings**, enter the address of the Mac running ClueApi (its IP address or `name.local`), then **Save and connect**. Results sync when you tap **Sync now** and, on Wi-Fi, by themselves: when you open or leave the app, after a session, and every 6 hours. A result is marked synced only once ClueApi says it's stored, and ClueApi ignores repeats, so an interrupted sync loses nothing.

Sync uses plain HTTP, so the app accepts only private-network addresses.

## Build and run

Requirements: JDK 17 or newer, and the Android SDK (`ANDROID_HOME`, or `sdk.dir` in `local.properties`). Without Android Studio: `brew install --cask android-commandlinetools`, then `sdkmanager --sdk_root=/opt/homebrew/share/android-commandlinetools "platform-tools" "platforms;android-35" "build-tools;34.0.0"`.

**Building on more than one Mac:** the phone accepts an update only if it's signed with the same debug key, so copy `~/.android/debug.keystore` from the first Mac to the others (never into git). If an install fails with `INSTALL_FAILED_UPDATE_INCOMPATIBLE`, fix the key; don't uninstall the app, which deletes unsynced results.

```bash
# 1. Build the clue pack (in ClueStorer, on the Mac with the real database), or copy clues.db from there
python pipeline/export_clue_pack.py --dsn "dbname=jeopardy"

# 2. Build, test, and install on a phone connected over USB
./gradlew testDebugUnitTest
./gradlew installDebug
```

Or open this folder in Android Studio and press Run. The project uses Android Gradle Plugin 8.7, which needs Android Studio Ladybug (2024.2) or newer.

## Project layout

| Path | What's there |
|------|--------------|
| `app/src/main/java/org/cluestudy/data/` | Room entities, DAO and database for the clue pack |
| `app/src/main/java/org/cluestudy/model/` | Season and topic options, pack info |
| `app/src/main/java/org/cluestudy/data/ResultsDatabase.kt` | Results (Tracking mode), in a separate `results.db`; schema exported to `app/schemas/` |
| `app/src/main/java/org/cluestudy/sync/` | `Syncer` (what to send and mark), `HttpSyncApi`, `SyncWorker` (background), address check |
| `app/src/main/java/org/cluestudy/ui/` | Theme, topic picker, sync and settings, and study mode (`StudyViewModel` holds the timer and grading logic) |
| `app/build.gradle.kts` | Copies the clue pack into assets and hashes it |
