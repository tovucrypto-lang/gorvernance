# Free-tier capacity, benchmark & architecture assessment

Quota snapshot checked on 2026-12-01. Providers can change free-plan limits; recheck the linked pricing pages before launch.

| Service | Current free allowance | Building Governance impact |
|---|---|---|
| Supabase Postgres | 500 MB database per project; 5 GB uncached egress and 5 GB cached egress per organization; 50,000 monthly active users | Keep normalized business data and audit rows compact. Monitor database and egress usage. |
| Supabase project lifecycle | Up to 2 active free projects; projects pause after 1 week of inactivity | The free project is suitable for MVP evaluation but is not an always-on production guarantee. A paused project must be resumed before sign-in/data access. |
| Supabase Storage and backups | 1 GB file storage; automatic database backups and point-in-time recovery are not included | Put attachments and application-owned backup snapshots in private R2 buckets. The Worker backup does not replace a provider-managed recovery plan. |
| Cloudflare Workers Free | 100,000 requests/day; 10 ms CPU per HTTP request and cron invocation; 128 MB memory; 50 subrequests/request; 5 cron triggers/account | One daily scheduled backup fits the trigger allowance, **but synchronous backup & large proxied uploads hit Free CPU (10 ms) and subrequest (50) limits as attachment count grows** (see benchmark below). |
| Cloudflare R2 Standard | 10 GB-month storage; 1 million Class A and 10 million Class B operations/month; internet egress free | Retain only the configured 30-day backup window. Deduplicating immutable attachment blobs or limiting per-file size preserves storage and operations headroom. |

## Local benchmark measurements (2026-12-02)

Measured on macOS arm64 (`Node.js v22.23.5`) running the actual Worker router (`backend/src/index.ts`) via `npm run benchmark --prefix backend` (`backend/tests/benchmark.test.ts`):

| Workload | Wall time | Host CPU time (`user + system`) | External subrequests (Supabase + R2) | Free-tier risk assessment |
|---|---|---|---|---|
| Attachment upload `1 MB` (proxied + SHA-256) | `7.81 ms` | `7.96 ms` | `4` (`3` Supabase + `1` R2) | Fits comfortably; minor margin on 10 ms CPU cap. |
| Attachment upload `5 MB` (proxied + SHA-256) | `10.82 ms` | `10.97 ms` | `4` (`3` Supabase + `1` R2) | Borderline / likely exceeds 10 ms CPU under load. |
| Attachment upload `10 MB` (proxied + SHA-256) | `25.49 ms` | `35.20 ms` | `4` (`3` Supabase + `1` R2) | **High risk** on Workers Free 10 ms CPU limit due to chunk assembly + buffer copy + WebCrypto SHA-256. |
| Backup (`500` tasks + `10` attachments ≈ `17.68 MB`) | `48.64 ms` | `60.31 ms` | `27` (`6` Supabase + `21` R2) | **High risk** on Workers Free 10 ms CPU limit; **hard ceiling at ~22 active attachments** due to 50 subrequests/invocation (`6 + 2N + 1`). |

> **Caveat:** Host Node.js CPU time is a directional measurement rather than exact V8 isolate CPU on Cloudflare edge hardware; Cloudflare native C++/BoringSSL `crypto.subtle` may be faster, while network/JSON overhead still consumes isolate CPU. Re-measure once deployed to a staging Worker.

## Architecture findings & recommended mitigations

1. **Subrequest ceiling in `performBackup` & `restoreBackup`:**
   - Currently `performBackup` fetches and re-copies every active attachment (`2` R2 calls per attachment) inside one invocation. At **~22 active attachments** (or **~10 attachments** during `restoreBackup`, which also runs `preRestoreBackup` + cleanup), a single Worker invocation will exceed Cloudflare Workers Free's **50 subrequests/request** limit (and **30s/10ms** CPU limit).
   - **Recommended mitigation before scaling beyond MVP:**
     - **Option A (Zero-cost architecture):** Keep attachments content-addressed/immutable by `checksum_sha256` in R2 (`workspace/{id}/blobs/{sha256}`), so backups only copy/export **database JSON (`snapshot.json`) + attachment manifest** (`1` R2 put regardless of attachment count!) instead of duplicating every binary on every daily backup. Retention cleanup then deletes blob keys only when no live attachment or retained snapshot manifest references them.
     - **Option B (Upload CPU mitigation):** Cap proxied attachments on Workers Free to `3–5 MB`, or issue short-lived signed R2 PUT/GET URLs with server-verified metadata callbacks.
     - **Option C (Low-cost upgrade):** Cloudflare Workers Paid (`$5/month`) increases CPU limits (30s–5m) and raises subrequest budget (1,000 subrequests/request), immediately removing the 10 ms CPU bottleneck.
2. **Memory ceiling (`128 MB`):**
   - `restoreBackup` and `performBackup` currently load full `snapshot.json` and attachment `ArrayBuffer`s in memory (`maxSnapshotBytes = 50 MB`). Keep `maxSnapshotBytes` ≤ 30–50 MB on Free tier so V8 heap + buffers stay safely below 128 MB.
3. **Supabase Free 7-day inactivity pause:**
   - The scheduled daily backup Cron (`0 2 * * *`) hits Supabase once per day if deployed and configured, which also helps keep activity alive—however, Supabase pausing rules are provider-controlled and not a SLA. Always monitor backup job status in the Admin UI.

## Official sources

- [Supabase pricing](https://supabase.com/pricing)
- [Supabase billing and quotas](https://supabase.com/docs/guides/platform/billing-on-supabase)
- [Cloudflare Workers limits](https://developers.cloudflare.com/workers/platform/limits/)
- [Cloudflare R2 pricing](https://developers.cloudflare.com/r2/pricing/)
