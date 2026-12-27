# Pocket Voice
A lightweight voice inbox for Android phones and Wear OS watches. Capture a thought, get a transcript, and organise it into Ideas, Work, Personal, Tasks or Inbox.

**Development candidate alpha 2.0-alpha.1 — not a production release.** Public source does not mean public notes.

## What works in the alpha
- Phone: capture from the app, a thin 2×1 home-screen widget (34 dp visual capsule), or Quick Settings tile.
- Watch: capture from the app or a configurable watch-face complication supporting short text, long text and icon slots.
- Durable local audio: tap the mic, speak, tap Stop & save. Foreground-only, two-minute maximum; interrupted PCM drafts recover on next open. Listen to and export recordings from the recording archive. Quick dictation remains a separate transcript-only option.
- Local transcripts, original text preserved, categorisation, search, editing and done/delete; uncertain notes receive a review flag.
- Watch stores audio before Data Layer asset transfer; a SHA-256 verified durable phone copy is acknowledged. Transcript-only dictation keeps its existing transfer path. Mocks cover retries, dedup and acknowledgements; physical transport not yet verified.
- Optional free local file transcription on ARM64 Android phones using Vosk. Download and activate one of the English/Spanish language models (~40 MB each) in Offline transcription settings. Watch records and transfers audio; it does not run the engine. No audio upload or paid API required for local inference. Experimental recognizer: unverified text stays in Inbox until confirmed/corrected; original recognition and audio are retained.
- Optional AI clean-up and file transcription with the user's own OpenAI API key. Separate switches are off by default for new installs. Audio transcription uses file uploads (and separate billing); direct dictation does not save audio. Enabling automatic transcription processes existing eligible recordings too. Do not send sensitive work or personal notes without permission.
- One-file ZIP backup of every note and recording (WAV), with checksum-verified restore; text-only JSON export and individual WAV export also available. Backups are **not encrypted**: store them somewhere private.
- Recordings without a transcript appear in the inbox. Deleted notes stay recoverable until erased. Note text is editable; the captured original is kept.
- Optional configurable HTTPS web inbox address; no automatic phone-to-web sync.

## Build
Use JDK 17, Android SDK 35, Gradle 8.9 and Android Gradle Plugin 8.7.3.
Run `gradle :app:assemblePhoneDebug :app:assembleWatchDebug` or see the GitHub Actions workflow. CI outputs two debug APKs and QA results. Use the ARM64 phone APK on the phone and watch APK on Wear OS. Both APKs have the same application ID and must be signed by the same certificate. **The CI debug APK cannot upgrade a differently signed installation.** Back up notes before changing installations. Never commit signing keys, API keys, backups or user transcripts.

## Try it
1. Open Pocket on the phone and watch. Select the mic, speak, tap Stop & save. Open Recordings to play the audio or add a transcript. Set up offline transcription via the one-time language download; cloud transcription is an optional separately consented alternative.
2. Phone: long-press home screen → Widgets → Pocket → Capture. Actual launcher cell padding varies.
3. Watch: long-press a compatible watch face → Customize → Complications → choose an editable slot → Pocket capture. Tap to open capture.
4. Check the original transcript and edit misfiled notes. In settings, optionally add a web inbox address.

## Quality gates
Read [QA report](QA-REPORT.md) and [contributor instructions](AGENTS.md). CI checks classifying known examples and mocked persistence/transfer, builds both APKs, runs nine journeys of the phone app on an Android 14 emulator, gates web regression tests, and explores desktop speech recognition quality. The independent holdout and real-device checks are explicitly not release-passing.

## Web prototype
The code snapshot in `qa/v1-web` is for testing only. Its identity header relies on a trusted authenticated hosting gateway that strips client-supplied identity headers. It is **not safe to deploy directly on a public origin**. No live web service, private address, database or production notes are included. Automatic authenticated sync remains a future milestone.

## How the phone app works
Home is your notes, a search bar and one bottom bar: **Write a note** or the microphone. A note is one full screen holding its recording and its text, and it saves itself when you leave. Press and hold cards to select several. Delete and archive can be undone; deleted notes stay in **Deleted** until removed for good. Labels, sharing and the original wording are under ⋮ inside a note. Settings holds speech to text, back up and restore; watch help, OpenAI, text export and the web inbox are under Advanced.

A machine transcript appears as an ordinary note. It is not filed under a label automatically, and the captured wording and recording are kept when you edit it.

## Offline speech engine
**English has two engines to choose from in Offline transcription.** *English (Whisper)* is a trial of a more accurate engine: [whisper.cpp](https://github.com/ggml-org/whisper.cpp) v1.9.6 (MIT, © The ggml authors), pinned to an exact commit and built into the phone app only, with the `base.en` q5_1 model (MIT, © OpenAI; about 60 MB, separate download, SHA-256 pinned). It needs an ARMv8.2 processor with dot-product and half-precision support (most phones since about 2019); others keep Vosk. *English (Vosk)* is smaller and faster. Spanish uses Vosk. Building the phone app now also needs the Android NDK and CMake.

The phone build uses Vosk Android and JNA; the watch flavor excludes both. Language models are separate fixed-version downloads from https://alphacephei.com/vosk/models (Apache 2.0 models). No automatic cloud fallback from an enabled offline mode. This alpha must be hardware-tested before release; see QA-REPORT.md.

### Research and data-integrity candidate (1.5)
Native JSON import refuses original-evidence changes, legacy correction removal, invalid chronology, and tombstone resurrection. Web QA fixture now pages through all notes, preserves offline correction/review metadata, rejects concurrent browser overwrites, retains failed capture drafts, and surfaces partial import/conflict counts. Still not an authenticated public service or a live sync implementation. A desktop experimental benchmark compares existing Vosk with Whisper tiny/base on matched generated voices in English and Spanish; candidate model weights are not added to Android or the repository. No quality claim from synthetic speech alone.


### Durable processing candidate (1.6)
The phone schedules automatic eligible recordings with Android WorkManager, using recording UUID and engine as the job identity. The watch remains a lightweight recorder/transfer client, with no WorkManager or recognition runtime. An infrequent reconciliation job and app-open recovery find saved audio that did not get enqueued. Work is battery-aware; cloud work waits for network. No exact timing guarantee, no automatic cloud fallback, and no server upload by default. An unknown local inference crash or possibly billed interrupted cloud upload requires explicit retry. The original recording is retained.

Local classification now distinguishes capture wrappers, creative aspirations, obligations, past actions and ambiguous contexts more carefully. This is still a small English/Spanish heuristic, not a local LLM. Optional cloud tidy-up withholds a suggestion that would turn locally non-task evidence into a task and flags the note for review. Cloud cleanup itself is still not an OS-scheduled durable job and its semantic quality is not validated. More information and release blockers are in QA-REPORT.md.


**Explicit voice filing:** say “File under Work, call the client”, “Save in Ideas, I want to make a fashion app”, or “Save in Personal, pick up the shopping”. Category choice is respected separately from note kind; a completed action is still a note, not a task. Spanish equivalents include “Guarda en ideas, quiero crear una aplicación”. This is a prefix-based local command, not general intent recognition; it only works on accurate text. On-device hypotheses still go to Inbox until reviewed, with the requested category shown as a suggestion. The optional AI tidy-up cannot override an explicit category. The web fixture's manual capture classifier is unchanged.
