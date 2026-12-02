# Building Governance App

Authenticated Android client and Cloudflare Worker backend for a shared building-governance workspace.

## Repository layout

- `app/` — single-module Kotlin/Jetpack Compose Android application.
- `backend/` — TypeScript Cloudflare Worker API, Supabase migrations, local test server & automated tests.
- `docs/` — product specification, technical design, implementation plan and Free-tier analysis.

Cloud provider free-tier quotas, benchmark measurements, and capacity notes are tracked in [`docs/free-tier-limits.md`](docs/free-tier-limits.md).

## Local test environment (without cloud deployment)

Because local `wrangler dev` requires macOS 13.5+ while this host runs macOS 13.2.1, and cloud credentials are not configured yet, the repository provides:

1. **Local Test Backend Server (`backend/local/local-test-server.ts`):** Runs the real TypeScript Worker router (`backend/src/index.ts`) over Node.js `http` with a persisted local Supabase Auth/Postgres/R2 simulator in `backend/.local-test-data/`.
   - Start from repo root:
     ```bash
     PATH="$PWD/.tooling/bin:$PATH" ./.tooling/bin/node .tooling/lib/node_modules/npm/bin/npm-cli.js run local-server --prefix backend
     ```
   - Listens on `http://0.0.0.0:8787` (Android Emulator reaches it at `http://10.0.2.2:8787`).
   - Seeded accounts (password `Test@123456`):
     - `owner@bqt.local` (`owner`)
     - `admin@bqt.local` (`admin`)
     - `editor@bqt.local` (`editor`)
     - `viewer@bqt.local` (`viewer`)
     - `outsider@bqt.local` (not in workspace — for invitation & `403` tests)
2. **Debug In-App Local Sandbox (`LocalTestBackend.kt`):** Debug APK builds default to `http://10.0.2.2:8787` when `app/secrets.properties` is absent, and also include an on-device local test toggle on the login screen (with quick-fill local test accounts) so all workflows and role permissions can be tested even if the local server isn't running. Release builds never include local sandbox data or preset shortcuts.

## Automated backend tests & Free-tier benchmark

Run from the repository root:

```bash
PATH="$PWD/.tooling/bin:$PATH" ./.tooling/bin/node .tooling/lib/node_modules/npm/bin/npm-cli.js run typecheck --prefix backend
PATH="$PWD/.tooling/bin:$PATH" ./.tooling/bin/node .tooling/lib/node_modules/npm/bin/npm-cli.js test --prefix backend
PATH="$PWD/.tooling/bin:$PATH" ./.tooling/bin/node .tooling/lib/node_modules/npm/bin/npm-cli.js run benchmark --prefix backend
```

## Android setup & build

1. Android Studio Rabbit 2 (2026.2.2 Patch 3) and its bundled JBR are installed at `/Applications/Android Studio.app`; Android SDK tools are under `~/Library/Android/sdk`. Pixel AVD `BuildingGovernance_Pixel_7_API_37` is available (`emulator-5554`).
2. For real cloud testing, create `app/secrets.properties` from `app/secrets.properties.example` and set `SUPABASE_URL`, `SUPABASE_ANON_KEY`, and `API_BASE_URL` (never put the service-role key in Android). Without `app/secrets.properties`, `debug` builds default to `http://10.0.2.2:8787`.
3. Rebuild the Android debug APK from the repository root:
   ```bash
   cd app && JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home" GRADLE_USER_HOME="../.tooling/gradle-home" ./gradlew :app:assembleDebug --offline
   ```
   The APK is written to `app/app/build/outputs/apk/debug/app-debug.apk`.

## Cloud configuration still required for production

Create a Supabase project, apply all migrations in `backend/supabase/migrations/` (`0001`, `0002`, `0003`), create the two private R2 buckets (`building-governance-attachments`, `building-governance-backups`), set Worker secrets (`SUPABASE_URL`, `SUPABASE_ANON_KEY`, `SUPABASE_SERVICE_ROLE_KEY`, `BOOTSTRAP_TOKEN`), deploy with `npm run deploy --prefix backend`, and provision the initial Owner via [`backend/docs/bootstrap.md`](backend/docs/bootstrap.md).
