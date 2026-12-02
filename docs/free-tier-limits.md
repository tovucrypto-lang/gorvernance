# Free-tier capacity and operating limits

Quota snapshot checked on 2026-12-01. Providers can change free-plan limits; recheck the linked pricing pages before launch.

| Service | Current free allowance | Building Governance impact |
|---|---|---|
| Supabase Postgres | 500 MB database per project; 5 GB uncached egress and 5 GB cached egress per organization; 50,000 monthly active users | Keep normalized business data and audit rows compact. Monitor database and egress usage. |
| Supabase project lifecycle | Up to 2 active free projects; projects pause after 1 week of inactivity | The free project is suitable for MVP evaluation but is not an always-on production guarantee. A paused project must be resumed before sign-in/data access. |
| Supabase Storage and backups | 1 GB file storage; automatic database backups and point-in-time recovery are not included | Put attachments and application-owned backup snapshots in private R2 buckets. The Worker backup does not replace a provider-managed recovery plan. |
| Cloudflare Workers Free | 100,000 requests/day; 10 ms CPU per HTTP request and cron invocation; 128 MB memory; 50 subrequests/request; 5 cron triggers/account | One daily scheduled backup fits the trigger allowance. Keep API handlers efficient and avoid per-row Supabase calls. |
| Cloudflare R2 Standard | 10 GB-month storage; 1 million Class A and 10 million Class B operations/month; internet egress free | Retain only the configured 30-day backup window, monitor object growth and operation counts, and keep buckets private. The R2 free tier does not cover Infrequent Access storage. |

## Design and capacity notes

- R2 stores both attachments and backup archives, so their combined retained size shares the 10 GB-month free storage quota. Enforce backup retention and include archive sizes in the Admin backup screen.
- Supabase Free has no automatic backups. The Worker creates snapshots in R2, but that remains application-managed recovery; periodically verify that a snapshot can be restored before relying on it.
- **Inference from the Workers CPU quota:** synchronous JSON serialization and SHA-256 over a large snapshot may exceed the 10 ms CPU limit even when network wait time does not count as CPU. Measure the 50 MB archive path on a deployed Free Worker. If it exceeds the limit, stream/chunk the work or reduce the snapshot size before production use.
- **Inference from the Workers CPU quota:** attachment uploads are proxied through the Worker and SHA-256 checked there. A 10 MB upload may exceed the 10 ms CPU budget even though network wait time is excluded. Measure on a deployed Free Worker; if it exceeds the limit, reduce the size cap or move object transfer to short-lived signed R2 URLs.
- These quotas describe provider allowances, not a verified capacity test of this application.

## Official sources

- [Supabase pricing](https://supabase.com/pricing)
- [Supabase billing and quotas](https://supabase.com/docs/guides/platform/billing-on-supabase)
- [Cloudflare Workers limits](https://developers.cloudflare.com/workers/platform/limits/)
- [Cloudflare R2 pricing](https://developers.cloudflare.com/r2/pricing/)
