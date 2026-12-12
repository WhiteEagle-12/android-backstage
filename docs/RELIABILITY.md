# Reliability and recovery

`outcome` reports whether a call succeeded, failed, or has an unknown result.
`inputDelivered` is `true` for acknowledged input, `false` when input was not
sent, and `null` when delivery is uncertain. A verification failure keeps the
input receipt. Inspect the resulting state before repeating a write.

`android.shell` reports process status separately. Check `commandSucceeded`,
`exitCode`, `stdout`, and `stderr`. A nonzero process exit is not a transport
failure. A launch failure or timeout remains a tool failure.

Use observation-bound targets for UI input. Read a fresh `android.observe` result
before acting when the screen changed. Stale, changed, or ambiguous targets fail
without sending input. Screenshot-bound input requires the returned `screenshotId`.

Use `verify` when the action needs proof of a visible result. A successful input
without verification remains unverified. A stable condition checks accessibility
content or selected controls. It does not prove that unseen pixels stopped moving.

`android.sequence` accepts up to twelve literal steps and validates every step
before input starts. A failed precondition, action, or verification stops later
steps. The sequence does not retry uncertain input or run arbitrary scripts.

Every write has a `requestId`. Reusing the same ID with identical arguments
returns the saved receipt. Reusing it with different arguments fails. An unknown
write outcome requires state inspection before a new request.

The local CLI pull command verifies every chunk, resumes from a saved offset, and
does not overwrite an existing completed destination. Device files can change
while they are read, so use a stable source when integrity matters.

Private task sessions own one virtual display and their temporary files. Finish a
session after use. Cleanup is repeatable and does not close browser tabs.

The repository checks the following areas before release:

- Java host checks cover crypto, selection handling, input certainty, and worker limits.
- JavaScript checks cover relay transport, authorization, contracts, downloads, and recovery.
- Android build and lint checks cover the debug build.
- The private device harness covers Unicode input, selection replacement, compact observations, sequences, screenshots, activity ownership, shell exits, and session cleanup.

These checks do not prove long-duration stability, every Android vendor behavior,
all custom editors, or recovery after every network interruption. A late reply can
still produce an unknown outcome. Keep the receipt and inspect the phone state.
