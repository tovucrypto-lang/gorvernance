import assert from "node:assert/strict";
import crypto from "node:crypto";
import test from "node:test";
import worker from "../src/index";
import { createLocalTestHarness, LOCAL_SUPABASE_URL, TEST_PASSWORD } from "../local/local-engine";

async function loginToken(harness: ReturnType<typeof createLocalTestHarness>, email: string): Promise<string> {
  const res = await harness.handleAuthHttp(
    new Request(`${LOCAL_SUPABASE_URL}/auth/v1/token?grant_type=password`, {
      method: "POST",
      headers: { "content-type": "application/json" },
      body: JSON.stringify({ email, password: TEST_PASSWORD }),
    }),
  );
  const body = await res.json() as { access_token: string };
  return body.access_token;
}

test("Free-tier architecture benchmark: CPU time & subrequests for attachment uploads and snapshots", async () => {
  const harness = createLocalTestHarness({ seeded: true });
  const ownerToken = await loginToken(harness, "owner@bqt.local");
  const wsId = String(harness.db.workspaces[0].id);

  const metrics: Record<string, unknown> = {};

  // 1. Measure 1 MB, 5 MB, 10 MB attachment upload (SHA-256 + R2 put + Supabase row)
  for (const sizeMb of [1, 5, 10]) {
    const bytes = new Uint8Array(sizeMb * 1024 * 1024);
    bytes.fill(0x41);
    harness.telemetry.resetCounters();
    const cpuStart = process.cpuUsage();
    const wallStart = performance.now();

    const res = await worker.fetch(
      new Request(`https://worker.local/v1/workspaces/${wsId}/attachments`, {
        method: "POST",
        headers: {
          authorization: `Bearer ${ownerToken}`,
          "content-type": "image/jpeg",
          "x-file-name": encodeURIComponent(`bench-${sizeMb}mb.jpg`),
        },
        body: bytes,
      }),
      harness.env,
    );
    const wallMs = performance.now() - wallStart;
    const cpuDelta = process.cpuUsage(cpuStart);
    const cpuMs = (cpuDelta.user + cpuDelta.system) / 1000;

    assert.equal(res.status, 201);
    metrics[`upload_${sizeMb}MB`] = {
      wallMs: Number(wallMs.toFixed(2)),
      hostCpuMs: Number(cpuMs.toFixed(2)),
      supabaseSubrequests: harness.telemetry.supabaseSubrequests,
      r2Operations: harness.telemetry.r2Operations,
    };
  }

  // 2. Seed 500 synthetic tasks + 10 attachments and measure backup snapshot
  for (let i = 0; i < 500; i += 1) {
    harness.db.tasks.push({
      id: crypto.randomUUID(),
      workspace_id: wsId,
      title: `Benchmark task ${i}`,
      description: "Synthetic workload row for measuring JSON snapshot serialization size and CPU cost",
      category: "Kỹ thuật",
      priority: "medium",
      status: "todo",
      start_date: null,
      due_date: null,
      completed_at: null,
      assigned_to: null,
      related_apartment_id: null,
      related_issue_id: null,
      related_asset_id: null,
      related_transaction_id: null,
      related_maintenance_id: null,
      notes: null,
      created_by: harness.db.auth_users[0].id,
      updated_by: harness.db.auth_users[0].id,
      created_at: new Date().toISOString(),
      updated_at: new Date().toISOString(),
      deleted_at: null,
      deleted_by: null,
    });
  }

  // Add 7 more small attachments (total = 10 active attachments)
  for (let i = 0; i < 7; i += 1) {
    const small = new Uint8Array(64 * 1024).fill(i + 1);
    await worker.fetch(
      new Request(`https://worker.local/v1/workspaces/${wsId}/attachments`, {
        method: "POST",
        headers: {
          authorization: `Bearer ${ownerToken}`,
          "content-type": "application/pdf",
          "x-file-name": `doc-${i}.pdf`,
        },
        body: small,
      }),
      harness.env,
    );
  }

  harness.telemetry.resetCounters();
  const backupCpuStart = process.cpuUsage();
  const backupWallStart = performance.now();
  const backupRes = await worker.fetch(
    new Request(`https://worker.local/v1/workspaces/${wsId}/backups`, {
      method: "POST",
      headers: {
        authorization: `Bearer ${ownerToken}`,
        "content-type": "application/json",
      },
      body: "{}",
    }),
    harness.env,
  );
  const backupWallMs = performance.now() - backupWallStart;
  const backupCpuDelta = process.cpuUsage(backupCpuStart);
  const backupCpuMs = (backupCpuDelta.user + backupCpuDelta.system) / 1000;
  const backupBody = await backupRes.json() as { backup: { size_bytes: number } };

  assert.equal(backupRes.status, 201);
  metrics["backup_500rows_10attachments"] = {
    wallMs: Number(backupWallMs.toFixed(2)),
    hostCpuMs: Number(backupCpuMs.toFixed(2)),
    snapshotAndAttachmentsBytes: backupBody.backup.size_bytes,
    supabaseSubrequests: harness.telemetry.supabaseSubrequests,
    r2Operations: harness.telemetry.r2Operations,
    totalExternalSubrequests: harness.telemetry.supabaseSubrequests + harness.telemetry.r2Operations,
  };

  console.log("BENCHMARK_METRICS=" + JSON.stringify(metrics));
  assert.ok(backupBody.backup.size_bytes > 16 * 1024 * 1024);
});
