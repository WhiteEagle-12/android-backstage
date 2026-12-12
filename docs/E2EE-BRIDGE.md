# Hosted Gateway vs. Zero-Knowledge E2EE Local Bridge

Android Backstage supports two ways to connect MCP clients (Claude, Cursor, Codex, etc.):

| Mode | Best for | Who sees plaintext? | Setup |
| --- | --- | --- | --- |
| **Hosted MCP Gateway** (`/work/mcp`) | Supported cloud and desktop assistants | Phone and hosted gateway, with short-lived receipts | Sign in in Backstage app and approve the agent |
| **Self-Hosted Relay + Local E2EE Bridge** (`mcp-bridge`) | Local tools that use your own relay | **Only your machine and your phone** (SPAKE2 + AES-256-GCM) | Run your own `relay/server.mjs`, pair once with CLI, run one command |

> **Note:** The hosted configuration requires a signed-in account. To use the local E2EE CLI bridge, run your own source-available relay (`relay/server.mjs`, `FSL-1.1-ALv2`) with `RELAY_ALLOW_PUBLIC_PAIR=1` (or with your own relay's API key from `RELAY_DATA_DIR/first-api-key.txt`).

## Quick Start: Self-Hosted E2EE Local Bridge

1. Start your own relay (see [`docs/SETUP.md`](SETUP.md)):

```bash
RELAY_ALLOW_PUBLIC_PAIR=1 node relay/server.mjs
```

2. Pair your local machine directly with the phone through your relay (one time):

```bash
node cli/backstage.mjs pair --relay-url https://your-relay.example --name phone
```

Enter the printed link code in the Android Backstage app on your phone (**Use connection code → Change server → Connect**).

3. Print a ready-to-paste MCP client config:

```bash
./scripts/backstage-e2ee-mcp.sh --device phone --print-config
```

4. Or run the stdio MCP bridge directly:

```bash
./scripts/backstage-e2ee-mcp.sh --device phone
```

The relay is the default encrypted route. The CLI can use a direct LAN or Tailnet
endpoint when you explicitly pass it, such as

    node cli/backstage.mjs --direct http://<phone-ip>:18422 --device phone call android.devices

The direct endpoint must be enabled in the daemon configuration. The call is
still encrypted. A direct call does not automatically fall back to the relay.
