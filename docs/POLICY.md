# Screen policy

The user keeps using the phone while an agent works on a private virtual display.

1. Use background tools first. `android.devices`, `android.packages`, `android.logs`, `android.file`, and `android.device` status calls do not need a UI session.
2. Start UI work with `android.task` operation `begin`. Use the returned `sessionId` for `android.observe`, `android.open`, `android.tap`, `android.type`, `android.key`, `android.gesture`, `android.scroll`, `android.wait`, and `android.sequence`.
3. Use `android.task` operation `handoff` with `confirmed:true` only when the user needs the prepared task on the physical screen.
4. Finish owned sessions with `android.task` operation `finish`. This releases the private display and files owned by that session.
5. Never wake, press Home on, or capture the physical screen as a side effect.
6. Never choose a different device when the named device is missing or offline.

Private sessions do not unlock the phone. Foreground sessions require the explicit
foreground confirmation and show the user a screen-control notification.

Blocked apps are enforced by the phone daemon. Enabling the optional command-line
tool bypasses that fence, so keep that setting off unless the task needs it.

UI actions are observation-bound when possible. Read a fresh observation before
using a target. Treat `unknown` delivery as a state that needs inspection before
another write. Reuse the same `requestId` only to retrieve an earlier receipt.
