# Android Backstage relay

The relay runs on Node 22 or later. It forwards encrypted command and result envelopes.
The relay sees routing data and event metadata. It can read alert payloads, including content sent by older phones.
The hosted gateway decrypts calls and results. See [the privacy boundary](../docs/PRIVACY-BOUNDARY.md).

Phones long-poll over HTTPS; the agent CLI encrypts each call and POSTs
`/v1/jobs` and polls short status requests. Pairing is SPAKE2 through `/v1/pair/session/*` (the password
never reaches the relay).

## Run with Node

```bash
cd relay
node server.mjs
```

On first start with an empty data dir the relay creates account `default`,
and writes the initial API key to `$RELAY_DATA_DIR/first-api-key.txt`
(mode 0600).

```bash
export RELAY_DATA_DIR=./data
export PORT=18421
node server.mjs
# The log shows only the path to the key.
```

Pair from the repo root (the CLI prints a `XXXX-YYYYYY` link code):

```bash
# Supply BACKSTAGE_API_KEY securely. Use the same public relay URL on the phone.
node cli/backstage.mjs --relay-url https://relay.example pair --name phone
```

Type that code in the Android Backstage app.

## Run with Docker

```bash
docker build -t backstage-relay .
docker run --rm -p 18421:18421 -v backstage-data:/data backstage-relay
```

The container stores its initial account key at
`/data/first-api-key.txt`.

## Environment

| Var | Default | Meaning |
| --- | --- | --- |
| `PORT` | `18421` | listen port |
| `HOST` | `0.0.0.0` | bind address |
| `RELAY_DATA_DIR` | `./data` | registry, jobs, uploads and published files |
| `RELAY_PUBLIC_URL` | derived from `Host` | absolute URL for file links |
| `RELAY_ADMIN_TOKEN` | unset | enables account creation, key rotation and metrics |
| `RELAY_POLL_MS` | `25000` | long-poll hold time |
| `RELAY_OFFLINE_MS` | `45000` | device considered offline after this |
| `RELAY_ZERO_RETENTION` | `1` in the server entry point | Temporary jobs, dashboard events and transfers |
| `RELAY_ALLOW_PUBLIC_PAIR` | `1` outside cloud mode | Set to `0` before exposing a private server |
| `RELAY_MAX_FILE_MB` | `128` or `512` with persistent jobs | Upload cap |

`GET /health` is public. Agent endpoints under `/v1/devices`, `/v1/call`,
`/v1/files` (upload), `/v1/pair/session` need `Authorization: Bearer <api key>`.
Device endpoints use a `bsd_` token. `POST /v1/pair/session/<id>/device` is
unauthenticated (one attempt per session).

## Endpoints

| Method | Path | Auth | Notes |
| --- | --- | --- | --- |
| POST | `/v1/jobs/<id>/received` | job owner | Discard an opened read result and retain a small receipt |
| GET | `/health` | — | `{ ok, service, version, devicesOnline }` |
| POST | `/v1/accounts` | admin | mint an account + API key |
| GET | `/v1/me` | API key | `{ accountId, name }` |
| GET | `/v1/devices` | API key | rows include `agents: [agentId…]` |
| PATCH | `/v1/devices/<name>` | API key | `{name?, aliases?, inboundUrl?}` |
| DELETE | `/v1/devices/<name>` | API key | revokes the device token |
| POST | `/v1/call` | API key | `{ device, envelope, timeoutMs? }` → `{ envelope }` or `{ error }` |
| POST | `/v1/files` | API key | ciphertext upload; relay does not inspect the body |
| GET | `/v1/files/<id>` | — | ciphertext download (single-use + TTL) |
| POST | `/v1/pair/session` | API key | `{ sessionId, name, expiresAt }` |
| PUT | `/v1/pair/session/<id>/agent` | API key | `{ agentId, msg }` |
| POST | `/v1/pair/session/<id>/device` | — | creates device + token; one attempt |
| PUT | `/v1/pair/session/<id>/device-confirm` | device | `{ confirm }` |
| GET | `/v1/pair/session/<id>/device` | API key | long-poll ≤ 25 s → `{ deviceId, msg, confirm }` |
| PUT | `/v1/pair/session/<id>/confirm` | API key | `{ confirm }` |
| GET | `/v1/pair/session/<id>/confirm` | device | long-poll ≤ 25 s → `{ confirm }` |
| DELETE | `/v1/pair/session/<id>` | API key | aborts; revokes the device this session created |
| POST | `/v1/device/hello` | device | `{ ok, name, pollMs }` |
| POST | `/v1/device/next` | device | `{ id, envelope }` or `{ idle: true }` |
| POST | `/v1/device/result` | device | `{ id, envelope }` or `{ id, error: { message } }` |

The current durable-job, upload and recovery contracts are documented in
[ARCHITECTURE.md](../docs/ARCHITECTURE.md). See [DEPLOY.md](../docs/DEPLOY.md)
for limits, backup, rollback and key rotation.
