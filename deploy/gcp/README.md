# Google Cloud and Cloudflare deployment

This example runs a hosted gateway and a separate relay behind Cloudflare Tunnel.
Review rates, credits, traffic and storage limits for your own account before provisioning.
This configuration does not guarantee zero cost or zero data retention.

The static site, APK downloads, email delivery and transfer storage can use different providers.
The gateway reads hosted requests, results and file content. See [data handling](../../docs/PRIVACY-BOUNDARY.md).

## Estimated memory use on `e2-micro` (1 GB RAM)
- Linux OS + systemd: ~150 MB
- `gateway/front.mjs` + `relay/server.mjs`: ~50 MB RSS (cap with `MemoryMax=256M`)
- `gateway/server.mjs`: ~60 MB RSS (cap with `MemoryMax=256M`)
- `cloudflared`: ~35 MB RSS (cap with `MemoryMax=128M`)
- Capped RAM-only `tmpfs`: `128M` (`/run/android-backstage/artifacts`) + `128M` (`/run/android-backstage/relay-files`)
- Compressed in-RAM `zram` swap (`zramswap`): 512 MB safety cushion without writing unencrypted swap to disk

## Storage and access

Use the same environment file for both services. Set `BACKSTAGE_CLOUD_MODE=1`.
Use a private internal relay address and matching authentication settings. Disable anonymous pairing.
Keep the front service on loopback behind the trusted proxy.

Set both retention flags to 1. Disable the call audit. Provide a separate vault key.
Keep the vault and backup keys outside the data directories. Protect the initial relay credential.
Configure private temporary directories for the gateway and relay. Check the actual mount type and available capacity.
A 128 MiB mount cannot hold a full 128 MiB file plus metadata. Size the mounts for concurrent transfers and overhead.

The default temporary mode keeps receipts and relay jobs in memory. It still stores accounts and link records.
Enable storage expiry for large transfers. Check the lifetime of redirected downloads.
Backups need separate retention and access rules. Test restore in isolation before routing traffic.

## Deployment checks

1. Review the VM startup script and pin the installer sources before use.
2. Configure the runtime environment from `backstage.env.example`.
3. Check that all service accounts can access only the files that they need.
4. Verify HTTPS, pairing, account recovery and revocation on a separate staging host.
5. Test service restarts and backups with temporary accounts.
6. Measure CPU and memory under concurrent traffic before choosing a public capacity limit.
