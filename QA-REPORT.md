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
