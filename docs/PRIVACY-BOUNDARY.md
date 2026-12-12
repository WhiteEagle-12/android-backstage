# Where Backstage can read phone data

| Connection | Who holds the phone link | Who can read the requested content |
| --- | --- | --- |
| Hosted MCP | The phone and hosted gateway | The phone, gateway and assistant service |
| Local bridge with your own relay | The phone and local computer | The phone, local client and any assistant service that receives the result |

A local assistant can still use the hosted gateway. Check the connection type before you describe what stays local.
The hosted HTTPS endpoint uses Cloudflare. The gateway receives plaintext commands, results and transfers.
Cloudflare handles HTTPS between the assistant and gateway.

The relay forwards encrypted phone commands and replies. It also processes device identifiers, timing, network addresses and sizes.
Alerts use a separate route. The relay reads their event type and time. It can send events to a configured webhook.
The 2.0.16 candidate omits notification and inbox content from these alerts. Older apps can still send that content to the server.
The updated relay removes that content before it stores or forwards alerts. Configure both components.

## What remains

- Accounts, assistant approvals, device links and billing references persist until removal. The hosted configuration requires a vault for phone keys.
- The gateway holds recent write results to prevent duplicate actions. They can include screen content. The phone keeps its own receipts.
- In temporary mode, the gateway keeps receipts in memory for up to five minutes. A restart can clear them earlier.
- Relay jobs also expire after five minutes in temporary mode. A confirmed file read releases its large result sooner.
- The gateway stages transfers in private files. The operator must configure memory-backed storage if the files must stay off disk.
- Hosted transfer links normally expire after five minutes. A downloaded file can outlive its link.
- A single-use download can redirect to a separate storage URL. That URL can still work until it expires or storage removes the object.
- The app keeps up to 50 shared items. Each linked assistant with access to the phone can request them.
- Removing an inbox item blocks subsequent attachment reads from that entry. Android can retain the private cached copy until cleanup.
- Microphone, clipboard, shared files and notifications can contain information from other apps. App blocks do not isolate all shared data.
- A private display shares the device's Android user and app sessions. Command-line access can bypass app blocks.
- Backups and third-party services have separate lifetimes. Account removal cannot recall data that an assistant or webhook recipient already received.

## Operator checks

Verify the live configuration before making retention claims. Check the gateway, relay, temporary directories and optional object storage.
Check backup contents and expiry. Reconcile account removals and revoked links before restoring a snapshot.
Disable persistent request logging on the hosted service. A self-hosted installation can enable a disk journal and longer transfer lifetimes.
