# Initial Owner Bootstrap

The first Owner is provisioned by a one-time backend operation. Public signup never creates a workspace or gains business-data access.

1. Create the first user's Supabase Auth account through the trusted Supabase project administrator workflow.
2. Apply all files in `supabase/migrations` to the project.
3. Configure `SUPABASE_URL`, `SUPABASE_ANON_KEY`, `SUPABASE_SERVICE_ROLE_KEY` and a high-entropy `BOOTSTRAP_TOKEN` as Worker secrets (or local `.dev.vars` values). Do not put the service-role key or bootstrap token in the Android app or repository.
4. Call `POST /internal/bootstrap/owner` once with `Authorization: Bearer <BOOTSTRAP_TOKEN>` and JSON `{ "ownerUserId": "<Supabase Auth UUID>", "workspaceName": "<Building/workspace name>" }`.
5. The Postgres RPC creates the Workspace, Owner membership and default role matrix in one transaction. It refuses to run if a workspace already exists.
6. Remove `BOOTSTRAP_TOKEN` from the Worker environment after provisioning. Keep the service-role key only for narrowly scoped invite-acceptance and backup/bootstrap operations.

Invited users sign in or create their Supabase Auth identity, then call `POST /v1/invitations/accept` with the raw invitation token. The Worker stores only its SHA-256 hash; Postgres consumes the pending invitation and creates membership atomically.

