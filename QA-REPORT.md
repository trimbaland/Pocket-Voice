# Alpha QA — public baseline

Results from 100 synthetic transcripts, mocked Android/Wear Data Layer tests, and an isolated SQLite + simulated browser DOM test run. No physical-device or human-participant tests have been performed. All fixtures are fictional.

| Check | Result | Interpretation |
|---|---:|---|
| Core organiser assertions | 7/7 | Must pass |
| Native storage/transfer mock tests | 21/21 | Must pass; not actual watch transport |
| Development corpus, category and kind | 69/70 | Not independent |
| Holdout, category and kind | 11/30 (37%) | Unacceptable for reliable automatic filing |
| Web prototype checks | 21/27 | Six known failures |
| Physical phone/watch capture | Not tested | Release blocker |

The synthetic holdout deliberately includes ambiguous language; some desired labels require context not present in the transcript. Do not add people-specific rules or tune on the holdout and then claim independent accuracy. Keep originals searchable, allow editing, and use Inbox/needs review rather than overconfident guesses. Longer term evaluate a consented, optional AI classifier on a new unseen corpus.

## Known web failures
- Equal-timestamp conflict not surfaced.
- Invalid UUID and blank notes accepted.
- Far-future timestamps can block later edits.
- More than 2,000 notes can be truncated without pagination.
- Save error rendered behind the open modal.

The web prototype must not be deployed directly; authentication is gateway-dependent. Keep notes local or transfer manually until an authenticated and tested sync API exists.

## Simulated user journeys and release gates
1. One-handed capture while walking: widget → speak → save → return. Measure taps, time-to-capture, permission/cancel states. **Physical test pending.**
2. Watch with phone disconnected: capture, reconnect, verify one note and an acknowledgement, re-open watch. Mock queue/duplicate/ack tests pass; **physical test pending.**
3. Listen in a noisy room, with Bluetooth headset, rapid consecutive notes, and interrupted recognition. **Pending:** OS transcription is not a durable audio recording. Audio-first capture with retry is P0.
4. Mixed work and personal, bilingual and unclear intent: inspect original, correct category, confirm no invented task. Holdout is failing.
5. Loss of networking/API failure: keep the original, display actionable failure; no silent disappearance. Native mock storage tests pass; web modal feedback fails.
6. Small watch face, increased text size, large text/contrast, and touch target checks. **Physical testing pending.**
7. Restore a backup repeatedly, delete and import older backup, conflict with equal timestamps. Native mock tests pass; web conflict fails.

## Roadmap
P0: durable audio-first save before recognition; end-to-end phone and watch tests; permission/error visibility and recovery; verify widget and complication.
P1: trustworthy category confidence, multi-item capture, independent evaluation and edit/review queue; lightweight authenticated web sync (with private data and explicit consent); fix web data loss edge cases.
P2: optional AI preferences, reminders with user-confirmed dates, export portability, accessibility/performance, release signing and update strategy.

Do not claim production readiness, automatic remote sync, or real user-tested usability based on these mock results.

## 1.3-alpha.1 — durable audio candidate (not device-validated)

Implemented a foreground-only 16 kHz, mono, signed PCM recorder with a two-minute maximum; incremental disk sync and recoverable partial drafts; WAV playback/export; SHA-256 verified Data Layer assets plus per-attempt acknowledgements and retries; a recordings archive; separately consented file transcription using an API key; and a review flag for vague/conflicting notes. Quick system dictation remains available, but has no retained audio.

| Check | Result | Scope |
|---|---:|---|
| Audio store recovery/integrity | 18/18 | Real temporary filesystem, artificial PCM bytes, WAV validation |
| Audio transfer and transcript linkage | 12/12 | Real repository and transport logic with mocked Data Layer |
| Existing transcript persistence/transfer | 21/21 | Mocked Android/Wear APIs |
| Classifier development corpus | 69/70 | Known development examples |
| Classification safety cases | 8/8 | New hand-written cases, not independent |
| Existing untouched holdout | 15/30 (50%) | Up from 11/30; still inadequate; not a new independent test |
| Native Java compilation | Passed | Actual SDK/library classes; not hardware |
| Real microphone, permissions, playback, Watch 7 transport, widget/complication | Pending | Release blocker |
| Live OpenAI transcription with an authorised key | Pending | Release blocker for cloud transcription |
| Web prototype | Unchanged | Known six failures; not deployment-ready |

### Simulated user journeys
- Quick thought while walking: audio saves as PCM before any network request; explicit stop or foreground departure ends capture. Store tests recover abandoned draft bytes; actual microphone/lifecycle must be tested on hardware.
- Watch without phone: asset queued, phone validates bytes, acknowledges only after a stored copy and metadata commit. Mocks test bad checksums, duplicate replay, failed metadata commit, stale acknowledgement and restoration to replacement phone. The original remains on watch. Real transport, reconnection, range and latency remain unmeasured.
- No AI consent/key: audio stays playable and exportable; typing or system dictation are alternatives; no background audio upload by default. Mock checks absence of automatic request and manual request with no key.
- Cancel / pause / denied mic / zero bytes: UI designed to show failure and retain recoverable partial audio. Actual permission timing and interruption behavior must be tested on real devices, not inferred from mocks.
- Ambiguous speech: review flag remains visible, and editing clears it. Notes mentioning both work and personal without explicit intent go to Inbox. A previous action should not be turned into a task. Safety cases pass; holdout still fails.
- Storage issue: corrupt clips are retained and counted without blocking other healthy recordings. A hard filesystem failure, device reset, or uninstallation can lose data. No automatic clearing or all-audio cloud backup.

### Critical release limits
- A process kill can lose the last in-memory recording buffer; disk flushes are approximately once per second, not a guarantee against filesystem/power loss. Foreground-only capture ends when the UI leaves the foreground. 120-second limit. Silence is not robustly detected: silent recordings may be saved.
- The recording archive is separate from the text list until transcribed; JSON backup contains text only. Each audio WAV can be exported on the phone. No bulk audio backup, no free offline file transcription, and no tested live transcription API call. Auto-transcription requires separate opt-in and a separately billed key; queued requests recheck permission but an already transmitted upload cannot be recalled.
- No hardware testing yet. Confirm Watch 7 round-screen layout, permission flow, microphone/speaker, reconnect and asset delivery, launcher shortcut, dynamic text, and tap targets. Watch/phone must use same signing certificate. CI debug package cannot update an owner-signed build.
- Classification remains weak, and the optional remote AI model has not been evaluated. Do not claim production reliability.
- No web changes. Public source does not include credentials, real recordings, or deployment identity configuration.

## 1.4-alpha.1 — offline transcription candidate

Goal: no recurring transcription fee or API key. Watch captures and sends the same durable audio to the phone; the ARM64 phone build includes Vosk, with a one-time separate download for English or Spanish. The watch build has no Vosk/JNA native libraries. Both variants retain the same application ID, version code and require the same signing certificate.

The installer fetches fixed versioned HTTPS model archives from the official model provider; validates size, root, entry paths, required files, and atomically publishes a ready directory. Exact model SHA-256 hashes are pinned from the successful official HTTPS downloads in GitHub run 52052953223. This is a pinned observed artifact, not a publisher-signed manifest. An archive with different bytes, directory payload or unexpected path is rejected. Do not treat this as a comprehensive security review. An incomplete/failed download never deletes recordings or replaces a ready model. Cancel and storage failures are handled. The engine is optional and separate from any user-consented cloud AI tidy-up.

Local QA (production Java logic, no physical hardware or real credentials):
- 26/26 offline setup/routing/signal/review tests passed. These use synthetic ZIP structures/PCM, a deterministic fake recognizer, and Android/Wear stubs; **not real speech accuracy**.
- 21/21 existing native storage/transfer mocks and 12/12 audio transfer mocks passed.
- Real Android SDK Java compilation of watch variant passed. First GitHub run built both APKs with real Vosk/JNA; hardened follow-up CI pending.
- Classification unchanged: 69/70 development and 15/30 prior holdout. This is still a major quality problem; local speech recognition inaccuracies compound classification errors.
- CI additionally downloads real speech model weights, runs the same archive installer, evaluates four synthetic eSpeak phrases per language and silence using desktop Vosk. This is a smoke and descriptive word-error-rate check, not a human/Android quality score. Initial run 52052953223 succeeded for both model archives, both APKs and web baseline. English had 14 errors across 33 reference words (42.4% WER, 0/4 exact phrases); Spanish had 7 errors across 22 reference words (31.8% WER, 2/4 exact). Both returned empty text for digital silence. These tiny synthetic cases are not estimates of real-world accuracy. The English fashion-app phrase was badly mistranscribed. These results are not good enough to trust automatic filing.

Failure journeys: missing configured model must not trigger automatic cloud fallback; no mic/speech provider is silently invoked for saved audio; low signal is held with a retry option (not a speech detector); empty recognition keeps audio without a fabricated note; local and cloud jobs share an exclusive ID claim; a manual transcript wins over a late automated response; interrupted or cancelled setup leaves notes untouched.

Release blockers: real Galaxy phone and watch tests for audio permissions, capture, transfer/retries, actual Android Vosk inference speed/memory/accuracy with realistic accents, language switching, long notes, storage use, loud noise and silence. Models are monolingual and confidence is not calibrated; confidence is not reliable enough to trust even apparently high-confidence text. Every unverified on-device transcript is kept in Inbox with a review flag and suggested category; confirmation/correction refiles it, preserving the original recognition and raw audio. A persisted inference-attempt marker prevents automatic native crash retry loops. A corrected transcript is retained in native JSON backup, but the older web prototype does not support this field. Offline mode uses no remote audio upload, but separately enabled cloud text tidy-up can still send transcribed text. Existing manual web sync and six web baseline failures remain unchanged. No general free offline text LLM is bundled. Local inference currently runs in a process worker, not a durable OS-scheduled background job: if Android kills the process, audio survives and needs a retry. Investigate a stronger multilingual ASR model and durable background work before calling this hands-free.

## 1.5-alpha.1 — evidence integrity, web reliability, speech comparison

The native import boundary and the gateway-dependent web fixture now both protect immutable capture text and creation timestamps, reject invalid chronology/types, protect deletion from a newer but conflicting backup, and prevent old-format backup records from stripping corrected transcript/review state. An unreviewed ASR note cannot be refiled simply through a backup. Web browser edits use expected version (compare-and-swap), and a transaction reads/checks the existing row and conditionally updates it. Identical retries are recognised. This is **not** a multi-device conflict-resolution protocol: manual backup imports still compare timestamps and conflicting edits require human review.

The web fixture has bounded 500-row keyset pagination using timestamp plus UUID, validates IDs, rejects empty/oversized/malformed input and far-future timestamps, reports conflict/stale/unchanged/saved outcomes, and retains failed typed and recognised drafts with the same UUID on retries. Import uses small chunks with explicit partial outcomes; the original JSON file remains with the user. An import is not atomic across batches. Pagination is not a consistent snapshot during simultaneous writes; large histories, concurrent sessions and actual D1/gateway behavior require integration testing. Browser speech is browser-provider dependent and doesn't retain audio. A tab close or reload can still lose an unsaved draft. The header trust boundary remains unchanged: **do not deploy this fixture directly to a public origin**.

Local simulated tests: web 41/41 (previously 21/27), including all six prior failures and new adverse journeys. Actual SQLite and happy-dom client script, not a deployed browser, microphone or D1 service. Native additional tests challenge newer conflicting original, corrected metadata, deletion, chronology, non-string text, boolean flags and unverified refile; see CI reports. Existing classification holdout remains 15/30 and is not trained on. No production changes to recognizer in this candidate.

Speech R&D: compare matching eSpeak clips (four previous phrases, four additional phrases per language, 12 dB white-noise variants, fast variants, silence and noise-only) using real desktop Vosk and faster-whisper 1.1.1 tiny/base, CPU int8. Report normalized word error rate, exact counts, real-time factor, non-speech outputs, candidate model weight sizes and hashes. The candidate downloads are research-only and not yet pinned by publisher revision; no automatic adoption or phone performance claims. These are synthetic data, not a human speech accuracy test. A natural-voice, consented Galaxy S24 benchmark, on-device runtime memory/latency/energy checks, and hallucination analysis are required before selecting a replacement. No audio or test data sent to a remote transcriber.

Remaining P0: durable OS background scheduling, real microphone/watch/Wear Data Layer tests, reliable multilingual human ASR, stronger classification independent holdout, authenticated web integration, and signed upgrade testing. Do not merge or publish a release based on these simulated checks alone.

Native typed and system-dictation failure path also retains the text in an explicitly retryable dialog; unchanged retry uses the same capture UUID and re-commits before sending. Test the actual dialog, device rotation, process death and low disk space on hardware; only repository retry/collision behavior is automated here. An unsaved draft is not durable across a process kill.

Hosted initial 1.5 run 52083789186: Android compile/debug APK builds, 41/41 web checks and both Vosk smoke jobs succeeded. The exploratory comparison failed before model inference because CTranslate2 4.5.0 required an executable stack rejected by the runner's shared-library loader (upstream OpenNMT/CTranslate2 #1849). This is not a recognition-quality result. Follow-up pins a newer CTranslate2 release and checks import before downloading. The follow-up also introduces a real-browser loopback fixture QA job with Chromium screenshots at 320, 393 and 1280 CSS px, primary target size, long text overflow, focus trap/restore, error visibility, retry and voice fallback. It runs production client code with synthetic data only. Tap target and modal fixes are included; not an actual S24/Watch UI test.

Browser QA first attempt 52084276264 did not start: Playwright 1.58.2's installer does not support the hosted Ubuntu 26.04 runner. Follow-up pins 1.62.1; no browser security override. This failure is infrastructure, not a passed or failed user journey.

### Measured speech comparison (run 52084276264, both comparison jobs succeeded)
Matched generated speech word error rates % (lower is better; samples per scenario are 4, 4, 8, 4):
| Language / model | Original 4 | Additional 4 | 12 dB white noise | Fast |
|---|---:|---:|---:|---:|
| English Vosk | 42.4 | 28.6 | 64.7 | 54.3 |
| English Whisper Tiny | 15.2 | 37.1 | 32.4 | 17.1 |
| English Whisper Base | 3.0 | 37.1 | 25.0 | 20.0 |
| Spanish Vosk | 31.8 | 40.0 | 69.2 | 40.0 |
| Spanish Whisper Tiny | 31.8 | 86.7 | 55.8 | 70.0 |
| Spanish Whisper Base | 18.2 | 783.3 | 48.1 | 63.3 |

Whisper Tiny and Base recognised the English fashion-app phrase exactly (ignoring capitalization/punctuation); Vosk had five errors in eleven words. But Spanish Base repeated a phrase for more than 200 inserted words on one short synthetic clip, causing WER above 100%. All returned empty for two synthetic non-speech samples per language. The desktop CTranslate2 model files were ~75.5 MB Tiny / 145.2 MB Base (not APK/device sizes). No engine is selected on these data: synthetic eSpeak and controlled white noise are not representative of actual dictation. The native application now holds suspicious machine outputs in Inbox based on a deliberately conservative repetition/words-per-second heuristic, retains original machine text and audio, and skips automatic tidy-up pending confirmation. It can miss semantic hallucinations and flag legitimate fast/repetitive speech. Five deterministic guard cases pass; this is triage, not a calibrated confidence or hallucination detector.

### Real-browser QA and visual critique
Run 52084422109: Chromium job passed 18 checks, screenshots at three sizes were downloaded and visually inspected. The 320/393 mobile shots were actually scaled out to 426 pixels because the original grid's min-content sizing forced overflow; the scrollWidth-vs-innerWidth check was insufficient. A pathological long note also created a full-page card. The subsequent change constrains the mobile grid's min width, checks measured viewport against the specified width, clamps card previews and limits generated titles while retaining full original text in the editor. It removes the misleading decorative “Private” badge from the non-deployed fixture and strengthens capture contrast. Repeat real-browser tests/screenshots required after this fix.


## 1.6-alpha.1 — durable queue, classifier safety and regression evaluation

The audio file is the durable source of truth. Phone-only WorkManager unique jobs use UUID and engine, require battery-not-low, additionally require connectivity for opt-in remote audio transcription, and wait for actual engine completion. A repeated enqueue keeps the existing unfinished job. A 30-minute periodic sweep (inexact, OS scheduled) and an app-open scan reconcile orphan clips. One shared in-process engine claim prevents simultaneous local/cloud inference. Watch flavor deliberately excludes WorkManager. Cancellation is cooperative; a controlled local stop clears the attempt guard, whereas unknown native death holds the clip for explicit retry. Cloud writes a durable attempt marker before any network I/O; after an ambiguous upload or failed result save, automatic replay is held so it cannot silently incur repeat charges. Already sent data cannot be recalled. No promise of immediate execution, exactly-once billing, or background processing after Android force-stop. Audio remains available for manual recovery.

Classifier: 70/70 known development cases (previous 69/70), with all five explicitly labelled title checks. Original untouched evaluation corpus: 17/30 category AND kind, 19/30 category, 26/30 kind (previous 15/30 combined). A new frozen set of 46 fictional English/Spanish scenarios scored 24/46 against the previous classifier and 46/46 against the new classifier. The latter is same-author synthetic scenario testing, not independent human validation, and may substantially overestimate performance. No tuning on original holdout. The known development corpus is now a CI gate; independent holdout remains evaluation rather than an optimization target. Optional remote cleanup cannot convert locally non-task evidence into a task without review; this guard is deliberately conservative, and does not establish remote semantic fidelity. 13 deterministic safety checks (including five guard checks). A withheld AI suggestion leaves the original local note unchanged except review state and treatment metadata; existing consent defaults to off if absent.

Queue QA uses actual policy and audio files, a fake scheduler, mocked Android/SharedPreferences and a deterministic recognizer; 26 checks including orphan recovery, multiple jobs, mode switch, cancelled attempts, tombstones, consent change, paused native inference, missing/invalid model config, and late result versus manual edit. It is not a WorkManager instrumentation or device reboot test. Verify real Samsung battery optimization, constrained network, delayed jobs, permission revocation, actual PCM, interrupted scan/enqueue, process kill and signing on hardware. Cloud text cleanup is still a process executor, and web still needs an authenticated integration; no real API call or private data in test fixtures. The 17/30 original holdout and real speech accuracy remain release blockers. Never merge on simulated pass counts alone.


Hosted 1.6-alpha.1 run 52088667948: all seven jobs passed, including real Android Gradle builds, web/browser regression, Vosk smoke and desktop speech comparison. CI debug package sizes 22 MiB phone (+~1 MiB from 1.5) and 11 MiB watch (unchanged at rounded precision). This validates compilation and packaging, not runtime WorkManager execution or battery use.

### 1.6-alpha.2 — explicit voice filing
Prefix commands in English and Spanish make category choice deterministic when the captured text is accurate. 23 curated text tests cover routing, empty/malformed/partial commands, note/task distinction and refusal of conflicting AI output. Two additional queue integration tests (28 total) confirm that the fake recognizer's explicit route still waits in Inbox until user confirmation, and that confirmation preserves evidence. The 70/70 known regression, 17/30 untouched legacy evaluation, and 46/46 same-author synthetic corpus remain unchanged. No model or web capture classifier change. This is a practical fallback, not an independent routing quality result or proof that noisy speech will be correctly recognised. Hosted alpha.2 build required before handover.

## 1.7-alpha.1 — critical review: data safety, visibility and first Android runtime tests

Defects reproduced against 1.6-alpha.2 before fixing:

| Defect | 1.6 | 1.7 |
|---|---|---|
| Reopening the watch app with 200 delivered notes | 200 full-store commits and UI rebuilds | 0 |
| Recording deleted on the phone, watch receipt not yet processed | Returned on next open | Stays deleted |
| Deleted note text | Kept and exported indefinitely, no recovery or erase | Recently deleted: restore or erase |
| Text export over 5 MB | Exported, then refused on import | Restorable up to 32 MB, refused at export beyond that |

Also corrected by code review: a typed draft was lost by tapping outside the dialog or rotating; the recorder could start the microphone when Android rebuilt its screen; the two-minute limit ended a recording without explanation; recordings without a transcript were invisible in the inbox; typed and dictated text could not be corrected.

- Data safety: 27/27 (`DataSafetyQa`, real files and JSON, mocked Android/Wear). All earlier suites unchanged; N05 now expects the receipt to be deleted too.
- **First execution on Android**: 9/9 journeys on an Android 14 x86_64 emulator (`qa/device/run.sh`): draft survival, record to inbox, rebuilt recorder stays silent, edit/delete/recover/erase, backup round trip, 2,000 notes, two-minute limit, scheduled offline transcription with the real model, 48 dp targets. The emulator uses an x86_64 build, never the ARM64 APK.
- 2,000-note inbox reload on that emulator: 969 ms before, 323 and 581 ms in two runs after (shared CI hardware, single samples). Still on the UI thread.
- The real on-device engine heard synthetic “Remind me to call the client on Monday” as “remind me to call that lie on it's on monday”. **Offline accuracy remains the main product blocker.** Review-before-filing is still necessary.

Not tested: any physical phone or watch, the watch build at runtime, a real microphone with speech, Data Layer transport, widget/tile/complication, battery use, signed upgrades. Emulator screenshots are uploaded as a CI artifact and have not been visually reviewed. The classifier and its holdout (17/30) are unchanged.

## 1.8-alpha.1 — Whisper trial for English

Same production native code and model as the phone, run on a desktop against 73 public recordings of people reading aloud (LibriSpeech excerpts, 1,150 words, 481 s), scored identically for both engines:

| | Vosk small | Whisper base.en q5_1 |
|---|---:|---:|
| Word errors, clean | 14.7% | **9.6%** |
| Word errors, with 10 dB noise added | 32.8% | **18.5%** |
| Clips with no error, clean / noisy | 19 / 3 | 26 / 14 |

- Audiobook reading is not dictation. This compares engines; it does not predict accuracy for a given person, accent or phone. Neither model was tuned on it.
- Desktop speed: 130 s for 481 s of speech, loading the model again for every clip. **Phone speed, memory and battery are unmeasured.**
- Whisper invented “you” for pure silence at 0.21 confidence; the least certain of the 146 human clips scored 0.56. Results under 0.35 are now rejected. Based on three non-speech samples, so this reduces invented text rather than ruling it out.
- Runs end to end on the Android 14 emulator through the real scheduled job. Machine text still waits for review.
- Whisper adds punctuation, so “File under Work. Call the client” is now recognised as a filing command. Classifier results are otherwise unchanged (70/70, 17/30, 46/46).
- The ARM64 library is compiled in CI but has never been executed; the emulator uses an x86_64 build. A physical phone test is the next gate.

## 2.0-alpha.1 — simplified phone interface

Prompted by first real-phone feedback on 1.8: "clunky, confusing and overly complicated". This is also the first evidence that the ARM64 build runs and transcribes on a physical phone. That note's transcript was nonsense; the spoken words and language are not known.

- Removed from the home screen: hero panel, Type / dictate, Show completed, Recordings, category chips, counts, source, sync state, category headings, dates and the Review step.
- Review is no longer a step. Unchecked transcripts keep their internal flag and stay unlabelled until a person edits or labels them.
- Text and recording are one item: deleted, restored and erased together. A deleted recording without text is recoverable for the first time, including through a backup.
- 12 new data-safety checks (41 in total): interrupted typing, no-op open/close, emptied notes, late transcripts, undo and permanent deletion.
- Emulator journeys rewritten for the new screens. Layout was inspected by rebuilding the screens from geometry in the test log, not from real screenshots.

Not tested: this version on a physical phone, TalkBack, large font sizes, tablets, or any watch.
