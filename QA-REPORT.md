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
