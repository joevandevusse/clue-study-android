# clue-study-android

Offline Jeopardy! flashcards for Android: the study part of [Jeopardy Clue Study](https://github.com/joevandevusse/JeopardyClueStudy), built to work with no connection. The plan is in [`docs/ANDROID_APP_PLAN.md`](https://github.com/joevandevusse/JeopardyClueStudy/blob/main/docs/ANDROID_APP_PLAN.md) in that repo.

**Status:** phase 4 of 7. Study mode works: timed flashcards (15 s, 40 s for Final Jeopardy), reveal, Miss / Got it or swipe, pause and auto-pause, session score. It has the real clue pack (173,496 clues from Season 30 on, in 43 topics), and Tracking saves results on the phone. Next is preparing ClueApi for sync.

## How it works

- The clues ship inside the app as `clues.db`, a SQLite file built by ClueStorer's `pipeline/export_clue_pack.py`. Room opens it with `createFromAsset`.
- The pack is **not committed**. At build time, Gradle copies it from `../ClueStorer/build/clue-pack/clues.db` into the app's assets. To use a different file, pass `-PcluePack=/path/to/clues.db`.
- The on-device copy is named after a hash of the pack, so installing a build with a new pack replaces the old copy automatically.
- A pack built with `--no-topics` is marked temporary, and the app shows a "Temporary clue pack" banner (and, from phase 3, stays in Practice).

## Build and run

Requirements: JDK 17 or newer, and the Android SDK (`ANDROID_HOME`, or `sdk.dir` in `local.properties`).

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
| `app/src/main/java/org/cluestudy/ui/` | Theme, topic picker, and study mode (`StudyViewModel` holds the timer and grading logic) |
| `app/build.gradle.kts` | Copies the clue pack into assets and hashes it |
