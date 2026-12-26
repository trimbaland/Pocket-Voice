# Pocket Voice
A lightweight voice inbox for Android phones and Wear OS watches. Capture a thought, get a transcript, and organise it into Ideas, Work, Personal, Tasks or Inbox.

**Development alpha 1.2-alpha.1 — not a production release.** Public source does not mean public notes.

## What works in the alpha
- Phone: capture from the app, a thin 2×1 home-screen widget (34 dp visual capsule), or Quick Settings tile.
- Watch: capture from the app or a configurable watch-face complication supporting short text, long text and icon slots.
- Local transcripts, original text preserved, categorisation, search, editing and done/delete.
- Watch saves the transcript before sending to the phone; retries, deduplication and acknowledgements are covered by mocked tests.
- Optional AI clean-up with the user's own OpenAI API key. It is off by default. Enabling it sends transcripts, including existing eligible notes, to OpenAI. Do not send sensitive work or personal notes without permission.
- Manual JSON backup/import. Optional configurable HTTPS web inbox address; no automatic phone-to-web sync.

## Build
Use JDK 17, Android SDK 35, Gradle 8.9 and Android Gradle Plugin 8.7.3.
Run `gradle :app:assembleDebug` or see the GitHub Actions workflow. CI outputs a debug APK and QA results. Install an APK signed by the same certificate on both phone and watch. **The CI debug APK cannot upgrade a differently signed installation.** Back up notes before changing installations. Never commit signing keys, API keys, backups or user transcripts.

## Try it
1. Open Pocket on the phone and watch. Select the mic and speak.
2. Phone: long-press home screen → Widgets → Pocket → Capture. Actual launcher cell padding varies.
3. Watch: long-press a compatible watch face → Customize → Complications → choose an editable slot → Pocket capture. Tap to open capture.
4. Check the original transcript and edit misfiled notes. In settings, optionally add a web inbox address.

## Quality gates
Read [QA report](QA-REPORT.md) and [contributor instructions](AGENTS.md). CI checks classifying known examples and mocked persistence/transfer, builds an APK, and measures a web baseline. The independent holdout and real-device checks are explicitly not release-passing.

## Web prototype
The code snapshot in `qa/v1-web` is for testing only. Its identity header relies on a trusted authenticated hosting gateway that strips client-supplied identity headers. It is **not safe to deploy directly on a public origin**. No live web service, private address, database or production notes are included. Automatic authenticated sync remains a future milestone.
