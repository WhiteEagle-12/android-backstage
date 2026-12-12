# Android Backstage

Android Backstage lets an assistant use apps on a private display on your Android phone.
You can keep using the main screen. Android shares some resources across displays, including audio and the clipboard.
Some apps require a visible screen or an unlocked phone.

Setup requires Android 11 or later, Wi-Fi and Wireless debugging. The app uses a helper with Android shell privileges.
The hosted setup needs no USB cable or separate computer. The local bridge runs on your computer.
Mobile data and work while locked are optional. A restart can require Wireless debugging again.

- **Website & setup:** [android-backstage.com](https://android-backstage.com/)
- **Live benchmarks:** [android-backstage.com/benchmarks](https://android-backstage.com/benchmarks/)
- **Privacy boundary:** [`docs/PRIVACY-BOUNDARY.md`](docs/PRIVACY-BOUNDARY.md) · [`docs/SECURITY.md`](docs/SECURITY.md)

## Two Ways to Connect

### 1. Hosted MCP with OAuth

1. **Phone:** Install the latest APK from [android-backstage.com](https://android-backstage.com/) or [GitHub Releases](https://github.com/WhiteEagle-12/android-backstage/releases), sign in, and approve Wireless debugging once.
2. **Agent:** Add the MCP server URL:

```text
https://relay.android-backstage.com/work/mcp
```

[<img src="https://img.shields.io/badge/Add_to-Claude-000000?style=flat-square&logo=claude&logoColor=white" alt="Add to Claude">](https://claude.ai/customize/connectors?modal=add-custom-connector&connectorName=Android%20Backstage&connectorUrl=https%3A%2F%2Frelay.android-backstage.com%2Fwork%2Fmcp)
[<img src="https://img.shields.io/badge/Add_to-Cursor-000000?style=flat-square&logo=cursor" alt="Add to Cursor">](cursor://anysphere.cursor-deeplink/mcp/install?name=Android%20Backstage&config=eyJ1cmwiOiJodHRwczovL3JlbGF5LmFuZHJvaWQtYmFja3N0YWdlLmNvbS93b3JrL21jcCJ9)
[<img src="https://img.shields.io/badge/Add_to-VS_Code-0098FF?style=flat-square&logo=visualstudiocode&logoColor=white" alt="Add to VS Code">](https://vscode.dev/redirect/mcp/install?name=android-backstage&config=%7B%22type%22%3A%22http%22%2C%22url%22%3A%22https%3A%2F%2Frelay.android-backstage.com%2Fwork%2Fmcp%22%7D)

```bash
claude mcp add --transport http --scope user android-backstage https://relay.android-backstage.com/work/mcp
codex mcp add android-backstage --url https://relay.android-backstage.com/work/mcp && codex mcp login android-backstage
gemini mcp add --transport http android-backstage https://relay.android-backstage.com/work/mcp
```

3. **Approve:** Enter your Backstage email, check the digits on your phone, and tap **Allow**.

The hosted gateway can read calls, results and file contents. It stores link keys and keeps recent results to prevent duplicate actions.
The assistant provider receives the results. Alerts travel separately and can reach a configured webhook.
See [data handling](docs/PRIVACY-BOUNDARY.md).

### 2. Self-Hosted Relay & Local Bridge

The CLI keeps the phone link on your own computer. The relay forwards encrypted commands and results.
Use HTTPS for connections outside the host. Keep the account key out of command history.

```bash
HOST=127.0.0.1 RELAY_ALLOW_PUBLIC_PAIR=0 node relay/server.mjs
# In another terminal, supply BACKSTAGE_API_KEY from your secret store.
node cli/backstage.mjs pair --relay-url https://your-relay.example --name phone
./scripts/backstage-e2ee-mcp.sh --device phone --print-config
```

See [`docs/SETUP.md`](docs/SETUP.md) and [`docs/E2EE-BRIDGE.md`](docs/E2EE-BRIDGE.md) for self-hosting instructions.

## Access and limits

- Private tasks can open an app, inspect controls and send input. A confirmed handoff can move work to the main screen.
- Blocked apps restrict direct interaction. Other apps can still expose shared information. Command-line access can bypass these restrictions.
- The phone can ask for approval. A prompt is optional for many actions. Approve only assistants you trust.
- File tools check transfer integrity. A lost write response can mean that the action already ran. Check its receipt before trying again.
- Recording needs a private session and an eligible hosted plan. Save the recording before you finish the session.
- Android can stop the helper. If the phone goes offline, open Backstage and check its connection.

## Repository Layout

| Path | What |
| --- | --- |
| `app/` | Android app + `uid 2000` daemon (`scripts/build-debug.sh`) |
| `app/hosttest/` | Host-JDK self-tests for the embedded ADB & SPAKE2 client (`bash app/hosttest/run.sh`) |
| `relay/` | Zero-dependency Node blind ciphertext relay (`node --test relay/test/*.test.mjs`) |
| `gateway/` | Multi-user OAuth & Streamable HTTP MCP gateway (`node --test gateway/test/*.test.mjs`) |
| `cli/` | `android-backstage` CLI & encrypted local MCP bridge (`node --test cli/test/*.test.mjs`) |
| `deploy/` | Docker Compose + Google Cloud and Cloudflare R2 deployment templates |
| `docs/` | `ARCHITECTURE.md`, `SECURITY.md`, `PRIVACY-BOUNDARY.md`, `SETUP.md`, `E2EE-BRIDGE.md`, `TOOL-CONTRACT.md` |

## Requirements & License

- **Phone:** Android 11+ (Wireless debugging pairing).
- **Relay / Gateway / CLI:** Node.js 22+ (or Docker).
- **License:** [FSL-1.1-ALv2](LICENSE) (Source-available — free to inspect, modify, and self-host for personal or internal company use; competing commercial offerings prohibited; each release converts to Apache-2.0 after 2 years).
