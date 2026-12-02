# Building Governance App

Authenticated Android client and Cloudflare Worker backend for a shared building-governance workspace.

## Repository layout

- `app/` — single-module Kotlin/Jetpack Compose Android application.
- `backend/` — TypeScript Cloudflare Worker API and Supabase migrations.
- `docs/` — product specification, technical design and implementation plan.

Cloud provider free-tier quotas and capacity notes are tracked in [`docs/free-tier-limits.md`](docs/free-tier-limits.md).

## Local setup

1. Android Studio Rabbit 2 (2026.2.2 Patch 3) and its bundled JBR are installed at `/Applications/Android Studio.app`; Android SDK tools are under `~/Library/Android/sdk`. Platform Tools (`adb`), emulator 37.3.10, Android API 37.0/37.1 and Build Tools 36/37 are installed. The Google APIs ARM64 system image is `system-images;android-37.0;google_apis;arm64-v8a`. Pixel AVD `BuildingGovernance_Pixel_7_API_37` is created and boots as `emulator-5554`. The Gradle 9.6.0 wrapper is checked into `app/`; its distribution checksum is pinned in `app/gradle/wrapper/gradle-wrapper.properties`.
2. Create `app/secrets.properties` from `app/secrets.properties.example`. Set `SUPABASE_URL`, `SUPABASE_ANON_KEY` and `API_BASE_URL`; never put the Supabase service-role key in Android.
3. The project-local Node.js 22.23.5 is under ignored `.tooling/`. From the repository root, run `PATH="$PWD/.tooling/bin:$PATH" ./.tooling/bin/node .tooling/lib/node_modules/npm/bin/npm-cli.js install --prefix backend`, then copy `backend/.dev.vars.example` to `backend/.dev.vars` and set Worker-only Supabase secrets.
4. Start Wrangler from `backend/` with `PATH="../.tooling/bin:$PATH" ../.tooling/bin/node ../.tooling/lib/node_modules/npm/bin/npm-cli.js run dev`. Local `wrangler dev` needs macOS 13.5+; this machine runs macOS 13.2.1, so use Cloudflare remote development or a supported Linux environment.
5. To rebuild the Android debug APK from the repository root, run `cd app && JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home" GRADLE_USER_HOME="../.tooling/gradle-home" ./gradlew :app:assembleDebug`. The APK is at `app/app/build/outputs/apk/debug/app-debug.apk` and is installed on the Pixel AVD.

The Android app has no guest/local mode. Workspace screens require a valid Supabase session and backend API access.

## Cloud configuration still required

The repository does not contain Supabase or Cloudflare credentials. Create a Supabase project, apply the migrations, create the two private R2 buckets, configure Worker secrets and provision the initial Owner through the documented secure bootstrap before real login/invites can work. The Worker typecheck and `wrangler deploy --dry-run` bundle work locally; no real deployment or migration has been run.

