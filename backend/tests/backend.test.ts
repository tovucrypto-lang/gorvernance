import assert from "node:assert/strict";
import test from "node:test";
import worker from "../src/index";
import {
  createLocalTestHarness,
  LOCAL_BOOTSTRAP_TOKEN,
  LOCAL_SUPABASE_URL,
  TEST_PASSWORD,
} from "../local/local-engine";

async function loginToken(harness: ReturnType<typeof createLocalTestHarness>, email: string, password = TEST_PASSWORD): Promise<string> {
  const res = await harness.handleAuthHttp(
    new Request(`${LOCAL_SUPABASE_URL}/auth/v1/token?grant_type=password`, {
      method: "POST",
      headers: { "content-type": "application/json" },
      body: JSON.stringify({ email, password }),
    }),
  );
  assert.equal(res.status, 200);
  const body = await res.json() as { access_token: string };
  return body.access_token;
}

async function api(
  harness: ReturnType<typeof createLocalTestHarness>,
  path: string,
  options: { method?: string; token?: string; body?: unknown; headers?: Record<string, string>; rawBody?: Uint8Array } = {},
): Promise<{ status: number; headers: Headers; json: Record<string, unknown>; text: string; bytes: Uint8Array }> {
  const headers = new Headers(options.headers ?? {});
  if (options.token) headers.set("authorization", `Bearer ${options.token}`);
  let body: BodyInit | undefined;
  if (options.rawBody) {
    body = Buffer.from(options.rawBody);
  } else if (options.body !== undefined) {
    headers.set("content-type", "application/json");
    body = JSON.stringify(options.body);
  }
  const res = await worker.fetch(
    new Request(`https://worker.local${path}`, {
      method: options.method ?? "GET",
      headers,
      body,
    }),
    harness.env,
  );
  const bytes = new Uint8Array(await res.arrayBuffer());
  const text = new TextDecoder().decode(bytes);
  let jsonBody: Record<string, unknown> = {};
  try {
    jsonBody = text ? JSON.parse(text) as Record<string, unknown> : {};
  } catch {
    jsonBody = {};
  }
  return { status: res.status, headers: res.headers, json: jsonBody, text, bytes };
}

test("1. Bootstrap security & mandatory authentication", async () => {
  const harness = createLocalTestHarness({ seeded: false });
  harness.resetEmpty();
  const ownerId = harness.seedAuthUser("first.owner@bqt.local");
  const ownerToken = await loginToken(harness, "first.owner@bqt.local");

  const unauth = await api(harness, "/v1/me");
  assert.equal(unauth.status, 401);

  const badBootstrap = await api(harness, "/internal/bootstrap/owner", {
    method: "POST",
    token: "wrong-token",
    body: { ownerUserId: ownerId, workspaceName: "Test Building" },
  });
  assert.equal(badBootstrap.status, 401);

  const okBootstrap = await api(harness, "/internal/bootstrap/owner", {
    method: "POST",
    token: LOCAL_BOOTSTRAP_TOKEN,
    body: { ownerUserId: ownerId, workspaceName: "Chung cư Kiểm thử" },
  });
  assert.equal(okBootstrap.status, 201);
  assert.ok(typeof okBootstrap.json.workspaceId === "string");

  const secondBootstrap = await api(harness, "/internal/bootstrap/owner", {
    method: "POST",
    token: LOCAL_BOOTSTRAP_TOKEN,
    body: { ownerUserId: ownerId, workspaceName: "Second" },
  });
  assert.equal(secondBootstrap.status, 409);

  const me = await api(harness, "/v1/me", { token: ownerToken });
  assert.equal(me.status, 200);
  const workspaces = me.json.workspaces as Array<Record<string, unknown>>;
  assert.equal(workspaces.length, 1);
  assert.equal(workspaces[0].role, "owner");
});

test("2. Invite lifecycle, anti-escalation, RBAC & suspension enforcement", async () => {
  const harness = createLocalTestHarness({ seeded: true });
  const ownerToken = await loginToken(harness, "owner@bqt.local");
  const adminToken = await loginToken(harness, "admin@bqt.local");
  const editorToken = await loginToken(harness, "editor@bqt.local");
  const outsiderToken = await loginToken(harness, "outsider@bqt.local");

  const wsId = String(harness.db.workspaces[0].id);

  // Outsider cannot read workspace data
  const denied = await api(harness, `/v1/workspaces/${wsId}/tasks`, { token: outsiderToken });
  assert.equal(denied.status, 403);

  // Admin cannot invite an Admin
  const adminInviteAdmin = await api(harness, `/v1/workspaces/${wsId}/invitations`, {
    method: "POST",
    token: adminToken,
    body: { role: "admin", expiresInDays: 7 },
  });
  assert.equal(adminInviteAdmin.status, 403);

  // Admin invites Editor, outsider accepts once
  const inviteRes = await api(harness, `/v1/workspaces/${wsId}/invitations`, {
    method: "POST",
    token: adminToken,
    body: { role: "editor", expiresInDays: 7 },
  });
  assert.equal(inviteRes.status, 201);
  const rawToken = String(inviteRes.json.token);

  const accept1 = await api(harness, "/v1/invitations/accept", {
    method: "POST",
    token: outsiderToken,
    body: { token: rawToken },
  });
  assert.equal(accept1.status, 200);

  // Reusing same token fails
  const accept2 = await api(harness, "/v1/invitations/accept", {
    method: "POST",
    token: outsiderToken,
    body: { token: rawToken },
  });
  assert.equal(accept2.status, 409);

  // Newly joined user can read tasks immediately
  const allowedAfterAccept = await api(harness, `/v1/workspaces/${wsId}/tasks`, { token: outsiderToken });
  assert.equal(allowedAfterAccept.status, 200);

  // Revoke invitation blocks acceptance
  const inviteToRevoke = await api(harness, `/v1/workspaces/${wsId}/invitations`, {
    method: "POST",
    token: adminToken,
    body: { role: "viewer" },
  });
  const pendingInv = harness.db.invitations.find((i) => i.status === "pending" && i.role === "viewer")!;
  const revokeRes = await api(harness, `/v1/workspaces/${wsId}/invitations/${pendingInv.id}`, {
    method: "PATCH",
    token: adminToken,
    body: { status: "revoked" },
  });
  assert.equal(revokeRes.status, 200);

  const newUserId = harness.seedAuthUser("newcomer@bqt.local");
  const newcomerToken = await loginToken(harness, "newcomer@bqt.local");
  const acceptRevoked = await api(harness, "/v1/invitations/accept", {
    method: "POST",
    token: newcomerToken,
    body: { token: inviteToRevoke.json.token },
  });
  assert.equal(acceptRevoked.status, 409);
  assert.ok(newUserId);

  // Admin cannot modify Owner or promote Editor to Admin
  const ownerUserId = String(harness.db.workspace_members.find((m) => m.role === "owner")!.user_id);
  const editorUserId = String(harness.db.workspace_members.find((m) => m.role === "editor")!.user_id);

  const touchOwner = await api(harness, `/v1/workspaces/${wsId}/members/${ownerUserId}`, {
    method: "PATCH",
    token: adminToken,
    body: { role: "viewer" },
  });
  assert.equal(touchOwner.status, 403);

  const promoteAdmin = await api(harness, `/v1/workspaces/${wsId}/members/${editorUserId}`, {
    method: "PATCH",
    token: adminToken,
    body: { role: "admin" },
  });
  assert.equal(promoteAdmin.status, 403);

  // Dynamic permission matrix enforcement
  const disableTaskCreate = await api(harness, `/v1/workspaces/${wsId}/permissions`, {
    method: "PUT",
    token: ownerToken,
    body: { permissions: [{ role: "editor", module: "tasks", action: "create", allowed: false }] },
  });
  assert.equal(disableTaskCreate.status, 200);

  const editorCreateBlocked = await api(harness, `/v1/workspaces/${wsId}/tasks`, {
    method: "POST",
    token: editorToken,
    body: { title: "Should fail" },
  });
  assert.equal(editorCreateBlocked.status, 403);

  // Suspend member -> immediate denial on next request
  const suspendRes = await api(harness, `/v1/workspaces/${wsId}/members/${editorUserId}`, {
    method: "PATCH",
    token: adminToken,
    body: { status: "suspended" },
  });
  assert.equal(suspendRes.status, 200);

  const afterSuspend = await api(harness, `/v1/workspaces/${wsId}/tasks`, { token: editorToken });
  assert.equal(afterSuspend.status, 403);
});

test("3. Building vertical slice: code generation, stack inheritance without overwriting overrides, contact retention", async () => {
  const harness = createLocalTestHarness({ seeded: true });
  const ownerToken = await loginToken(harness, "owner@bqt.local");
  const wsId = String(harness.db.workspaces[0].id);

  const towerRes = await api(harness, `/v1/workspaces/${wsId}/towers`, {
    method: "POST",
    token: ownerToken,
    body: { code: "C", total_floors: 4, residential_area_sqm: 5000, service_area_sqm: 400, community_area_sqm: 150 },
  });
  assert.equal(towerRes.status, 201);
  const towerC = towerRes.json.record as Record<string, unknown>;

  const floorsRes = await api(harness, `/v1/workspaces/${wsId}/floors?tower_id=${towerC.id}`, { token: ownerToken });
  assert.equal(floorsRes.status, 200);
  const floors = floorsRes.json.records as Array<Record<string, unknown>>;
  assert.equal(floors.length, 4);
  const floor3 = floors.find((f) => f.floor_number === 3)!;

  // Create stack 09 with 3BR / 95 sqm
  const stackRes = await api(harness, `/v1/workspaces/${wsId}/stacks`, {
    method: "POST",
    token: ownerToken,
    body: { tower_id: towerC.id, stack_number: 9, apartment_type: "3BR", area_sqm: 95 },
  });
  assert.equal(stackRes.status, 201);
  const stack09 = stackRes.json.record as Record<string, unknown>;

  // Create apartment 0309-C inheriting stack values, default status = unknown
  const apt1Res = await api(harness, `/v1/workspaces/${wsId}/apartments`, {
    method: "POST",
    token: ownerToken,
    body: { tower_id: towerC.id, floor_id: floor3.id, apartment_number: 9 },
  });
  assert.equal(apt1Res.status, 201);
  const apt1 = apt1Res.json.record as Record<string, unknown>;
  assert.equal(apt1.apartment_code, "0309-C");
  assert.equal(apt1.status, "unknown");
  assert.equal(apt1.effective_apartment_type, "3BR");
  assert.equal(apt1.effective_area_sqm, 95);

  // Create floor 4 apartment 0409-C with override
  const floor4 = floors.find((f) => f.floor_number === 4)!;
  const apt2Res = await api(harness, `/v1/workspaces/${wsId}/apartments`, {
    method: "POST",
    token: ownerToken,
    body: {
      tower_id: towerC.id,
      floor_id: floor4.id,
      apartment_number: 9,
      apartment_type_override: "Penthouse",
      area_sqm_override: 155,
      status: "owner_occupied",
      contact_name: "Lê Minh",
      contact_phone: "0909111222",
    },
  });
  assert.equal(apt2Res.status, 201);
  const apt2 = apt2Res.json.record as Record<string, unknown>;
  assert.equal(apt2.apartment_code, "0409-C");
  assert.equal(apt2.effective_apartment_type, "Penthouse");
  assert.equal(apt2.effective_area_sqm, 155);

  // Update Stack 09 -> apt1 updates, apt2 keeps override!
  const patchStack = await api(harness, `/v1/workspaces/${wsId}/stacks/${stack09.id}`, {
    method: "PATCH",
    token: ownerToken,
    headers: { "if-match": `"${stack09.updated_at}"` },
    body: { apartment_type: "3BR Plus", area_sqm: 102 },
  });
  assert.equal(patchStack.status, 200);

  const listAfter = await api(harness, `/v1/workspaces/${wsId}/apartments?q=09-C`, { token: ownerToken });
  const records = listAfter.json.records as Array<Record<string, unknown>>;
  const reloaded1 = records.find((r) => r.id === apt1.id)!;
  const reloaded2 = records.find((r) => r.id === apt2.id)!;
  assert.equal(reloaded1.effective_apartment_type, "3BR Plus");
  assert.equal(reloaded1.effective_area_sqm, 102);
  assert.equal(reloaded2.effective_apartment_type, "Penthouse");
  assert.equal(reloaded2.effective_area_sqm, 155);

  // Transition apt2 away from owner_occupied -> contact stays retained!
  const toVacant = await api(harness, `/v1/workspaces/${wsId}/apartments/${apt2.id}`, {
    method: "PATCH",
    token: ownerToken,
    headers: { "if-match": `"${apt2.updated_at}"` },
    body: { status: "vacant" },
  });
  assert.equal(toVacant.status, 200);
  const vacantApt = toVacant.json.record as Record<string, unknown>;
  assert.equal(vacantApt.status, "vacant");
  assert.equal(vacantApt.contact_name, "Lê Minh");
  assert.equal(vacantApt.contact_phone, "0909111222");

  // Missing contact on owner_occupied fails with 422
  const badStatus = await api(harness, `/v1/workspaces/${wsId}/apartments/${apt1.id}`, {
    method: "PATCH",
    token: ownerToken,
    headers: { "if-match": `"${apt1.updated_at}"` },
    body: { status: "rented" },
  });
  assert.equal(badStatus.status, 422);
});

test("4. Finance calculations, maintenance limits vs planned spending, soft-delete exclusion", async () => {
  const harness = createLocalTestHarness({ seeded: true });
  const ownerToken = await loginToken(harness, "owner@bqt.local");
  const wsId = String(harness.db.workspaces[0].id);

  // Disallow creating or deleting core funds
  const createFund = await api(harness, `/v1/workspaces/${wsId}/funds`, {
    method: "POST",
    token: ownerToken,
    body: { opening_balance: 1000 },
  });
  assert.equal(createFund.status, 405);

  const year = 2028;
  const limitRes = await api(harness, `/v1/workspaces/${wsId}/maintenance-limits`, {
    method: "POST",
    token: ownerToken,
    body: { year, annual_limit: 500_000_000, source_notes: "Dự kiến 2028" },
  });
  assert.equal(limitRes.status, 201);

  await api(harness, `/v1/workspaces/${wsId}/maintenance-spending`, {
    method: "POST",
    token: ownerToken,
    body: { title: "Sửa mái", amount: 120_000_000, spending_date: "2028-04-01", status: "spent" },
  });
  await api(harness, `/v1/workspaces/${wsId}/maintenance-spending`, {
    method: "POST",
    token: ownerToken,
    body: { title: "Sơn lại sảnh", amount: 80_000_000, spending_date: "2028-06-01", status: "planned" },
  });

  const summaryRes = await api(harness, `/v1/workspaces/${wsId}/finance/summary?year=${year}`, { token: ownerToken });
  assert.equal(summaryRes.status, 200);
  const maint = summaryRes.json.maintenance as Record<string, unknown>;
  assert.equal(maint.annualLimit, 500_000_000);
  assert.equal(maint.actualSpent, 120_000_000);
  assert.equal(maint.planned, 80_000_000);
  assert.equal(maint.remainingLimit, 380_000_000);

  // Soft-deleting a fund transaction recalculates balance immediately
  const beforeSummary = await api(harness, `/v1/workspaces/${wsId}/finance/summary`, { token: ownerToken });
  const beforeFunds = beforeSummary.json.funds as Array<Record<string, unknown>>;
  const boardFund = beforeFunds.find((f) => f.kind === "board")!;
  const beforeBalance = Number(boardFund.currentBalance);

  const txRes = await api(harness, `/v1/workspaces/${wsId}/transactions`, {
    method: "POST",
    token: ownerToken,
    body: {
      fund_id: boardFund.id,
      transaction_type: "expense",
      amount: 5_000_000,
      transaction_date: "2026-12-01",
      source_or_purpose: "Chi văn phòng phẩm BQT",
    },
  });
  assert.equal(txRes.status, 201);
  const tx = txRes.json.record as Record<string, unknown>;

  const midSummary = await api(harness, `/v1/workspaces/${wsId}/finance/summary`, { token: ownerToken });
  const midBoard = (midSummary.json.funds as Array<Record<string, unknown>>).find((f) => f.kind === "board")!;
  assert.equal(midBoard.currentBalance, beforeBalance - 5_000_000);

  const delTx = await api(harness, `/v1/workspaces/${wsId}/transactions/${tx.id}`, {
    method: "DELETE",
    token: ownerToken,
    headers: { "if-match": `"${tx.updated_at}"` },
  });
  assert.equal(delTx.status, 200);

  const afterSummary = await api(harness, `/v1/workspaces/${wsId}/finance/summary`, { token: ownerToken });
  const afterBoard = (afterSummary.json.funds as Array<Record<string, unknown>>).find((f) => f.kind === "board")!;
  assert.equal(afterBoard.currentBalance, beforeBalance);
});

test("5. Tasks overdue, Inspections -> Issue workflow, Quick Capture Draft convert, If-Match conflicts & CSV export", async () => {
  const harness = createLocalTestHarness({ seeded: true });
  const ownerToken = await loginToken(harness, "owner@bqt.local");
  const viewerToken = await loginToken(harness, "viewer@bqt.local");
  const wsId = String(harness.db.workspaces[0].id);

  // Task date validation & optimistic concurrency 428 / 409
  const badDates = await api(harness, `/v1/workspaces/${wsId}/tasks`, {
    method: "POST",
    token: ownerToken,
    body: { title: "Bad dates", start_date: "2026-12-10", due_date: "2026-12-05" },
  });
  assert.equal(badDates.status, 422);

  const taskRes = await api(harness, `/v1/workspaces/${wsId}/tasks`, {
    method: "POST",
    token: ownerToken,
    body: { title: "Quá hạn mẫu", due_date: "2020-01-01" },
  });
  assert.equal(taskRes.status, 201);
  const task = taskRes.json.record as Record<string, unknown>;
  assert.equal(task.is_overdue, true);

  const missingMatch = await api(harness, `/v1/workspaces/${wsId}/tasks/${task.id}`, {
    method: "PATCH",
    token: ownerToken,
    body: { status: "in_progress" },
  });
  assert.equal(missingMatch.status, 428);

  const staleMatch = await api(harness, `/v1/workspaces/${wsId}/tasks/${task.id}`, {
    method: "PATCH",
    token: ownerToken,
    headers: { "if-match": `"2020-01-01T00:00:00.000Z"` },
    body: { status: "in_progress" },
  });
  assert.equal(staleMatch.status, 409);

  // Inspection from catalog template -> create issue from failed item
  const catalogs = await api(harness, `/v1/workspaces/${wsId}/catalogs?catalog_kind=inspection_template`, { token: ownerToken });
  const tpl = (catalogs.json.records as Array<Record<string, unknown>>)[0];
  const inspRes = await api(harness, `/v1/workspaces/${wsId}/inspections`, {
    method: "POST",
    token: ownerToken,
    body: { title: "Kiểm tra PCCC tháng 12", template_id: tpl.id, area_location: "Tháp A" },
  });
  assert.equal(inspRes.status, 201);
  const insp = inspRes.json.record as Record<string, unknown>;
  const items = insp.items as Array<Record<string, unknown>>;
  assert.ok(items.length >= 3);

  const failItem = await api(harness, `/v1/workspaces/${wsId}/inspections/${insp.id}/items/${items[0].id}`, {
    method: "PATCH",
    token: ownerToken,
    headers: { "if-match": `"${items[0].updated_at}"` },
    body: { result: "failed", notes: "Đèn hỏng" },
  });
  assert.equal(failItem.status, 200);

  const createIssue = await api(harness, `/v1/workspaces/${wsId}/inspections/${insp.id}/items/${items[0].id}/issue`, {
    method: "POST",
    token: ownerToken,
    body: { priority: "high" },
  });
  assert.equal(createIssue.status, 201);
  assert.equal((createIssue.json.issue as Record<string, unknown>).source, "inspection");

  // Duplicate issue creation on same item returns 409
  const dupIssue = await api(harness, `/v1/workspaces/${wsId}/inspections/${insp.id}/items/${items[0].id}/issue`, {
    method: "POST",
    token: ownerToken,
  });
  assert.equal(dupIssue.status, 409);

  // Quick capture Note draft -> convert to Task
  const draftRes = await api(harness, `/v1/workspaces/${wsId}/quick-captures`, {
    method: "POST",
    token: ownerToken,
    body: { type: "note", data: { title: "Bong gạch sảnh B", content: "Cần lát lại" } },
  });
  assert.equal(draftRes.status, 201);
  const draft = draftRes.json.draft as Record<string, unknown>;

  const convertRes = await api(harness, `/v1/workspaces/${wsId}/quick-captures/${draft.id}/convert`, {
    method: "POST",
    token: ownerToken,
    headers: { "if-match": `"${draft.updated_at}"` },
    body: { targetType: "task", priority: "high" },
  });
  assert.equal(convertRes.status, 201);
  assert.equal((convertRes.json.draft as Record<string, unknown>).status, "converted");

  // Export CSV: Viewer denied by default, Owner succeeds
  const viewerExport = await api(harness, `/v1/workspaces/${wsId}/tasks/export`, { token: viewerToken });
  assert.equal(viewerExport.status, 403);

  const ownerExport = await api(harness, `/v1/workspaces/${wsId}/tasks/export`, { token: ownerToken });
  assert.equal(ownerExport.status, 200);
  assert.match(ownerExport.headers.get("content-type") ?? "", /text\/csv/);
  assert.ok(ownerExport.text.includes("Quá hạn mẫu"));
});

test("6. Attachments R2 transfer, Backup & Restore 4-segment routes & failure rollback", async () => {
  const harness = createLocalTestHarness({ seeded: true });
  const ownerToken = await loginToken(harness, "owner@bqt.local");
  const wsId = String(harness.db.workspaces[0].id);

  // Upload attachment
  const sampleBytes = new Uint8Array([0x89, 0x50, 0x4e, 0x47, 1, 2, 3, 4, 5, 6]);
  const uploadRes = await api(harness, `/v1/workspaces/${wsId}/attachments`, {
    method: "POST",
    token: ownerToken,
    headers: {
      "content-type": "image/png",
      "x-file-name": encodeURIComponent("Ảnh biên bản BQT.png"),
    },
    rawBody: sampleBytes,
  });
  assert.equal(uploadRes.status, 201);
  const attachment = uploadRes.json.attachment as Record<string, unknown>;
  assert.equal(attachment.object_key, undefined);

  // Verify previously broken 4-segment attachment download route!
  const downloadRes = await api(harness, `/v1/workspaces/${wsId}/attachments/${attachment.id}/content`, {
    token: ownerToken,
  });
  assert.equal(downloadRes.status, 200);
  assert.deepEqual(downloadRes.bytes, sampleBytes);

  // Create backup
  const backupRes = await api(harness, `/v1/workspaces/${wsId}/backups`, {
    method: "POST",
    token: ownerToken,
    body: {},
  });
  assert.equal(backupRes.status, 201);
  const backup = backupRes.json.backup as Record<string, unknown>;
  assert.equal(backup.status, "completed");
  assert.equal(backup.schema_version, 2);

  // Verify previously broken 4-segment backup download route!
  const dlBackupRes = await api(harness, `/v1/workspaces/${wsId}/backups/${backup.id}/download`, {
    token: ownerToken,
  });
  assert.equal(dlBackupRes.status, 200);
  assert.equal(dlBackupRes.json.workspaceId, wsId);
  assert.equal(dlBackupRes.json.schemaVersion, 2);

  // Mutate workspace after backup
  const extraTask = await api(harness, `/v1/workspaces/${wsId}/tasks`, {
    method: "POST",
    token: ownerToken,
    body: { title: "Task tạo sau backup" },
  });
  assert.equal(extraTask.status, 201);
  const tasksBeforeRestore = harness.db.tasks.filter((t) => t.workspace_id === wsId).length;

  // Missing confirm -> 400
  const noConfirm = await api(harness, `/v1/workspaces/${wsId}/backups/${backup.id}/restore`, {
    method: "POST",
    token: ownerToken,
    body: { confirm: false },
  });
  assert.equal(noConfirm.status, 400);

  // Verify previously broken 4-segment restore route!
  const restoreRes = await api(harness, `/v1/workspaces/${wsId}/backups/${backup.id}/restore`, {
    method: "POST",
    token: ownerToken,
    body: { confirm: true },
  });
  assert.equal(restoreRes.status, 200);
  assert.equal(restoreRes.json.restored, true);
  assert.ok(typeof restoreRes.json.preRestoreBackupId === "string");

  // Task created after backup should be gone after restore (and saved inside preRestoreBackup)
  const tasksAfterRestore = harness.db.tasks.filter((t) => t.workspace_id === wsId).length;
  assert.equal(tasksAfterRestore, tasksBeforeRestore - 1);

  // Corrupted backup R2 object -> restore fails safely without modifying live workspace
  const job = harness.db.backup_jobs.find((j) => j.id === backup.id)!;
  await harness.env.BACKUPS.put(String(job.object_key), new TextEncoder().encode("CORRUPTED"));
  const failedRestore = await api(harness, `/v1/workspaces/${wsId}/backups/${backup.id}/restore`, {
    method: "POST",
    token: ownerToken,
    body: { confirm: true },
  });
  assert.equal(failedRestore.status, 422);
  assert.equal(harness.db.tasks.filter((t) => t.workspace_id === wsId).length, tasksAfterRestore);
});
