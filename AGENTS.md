# Pocket Voice development instructions
- Preserve the lightweight capture-first workflow: one clear microphone action and minimal interruption.
- Never commit actual user data, note backups, identity-specific categories/rules, private inbox URLs, API credentials or signing keys. Use fictional fixtures.
- Treat original transcripts as immutable evidence. Never silently lose one, invent a date or task, or replace a user's edit with a stale change.
- Run the regression tests and build before handoff. Report measured pass/fail counts and limitations, including simulated vs actual-device testing. Treat the independent holdout as evaluation, not training.
- Test failure journeys as well as success: denied permission, silence, disconnected watch, interrupted capture, retries, duplicate notes, clock skew and recoverability.
- Keep optional remote AI and sync opt-in. The web snapshot is a gateway-dependent test fixture, not a standalone public service.
- Use small reversible commits. Do not publish a release or change signing/visibility without the owner's approval.
