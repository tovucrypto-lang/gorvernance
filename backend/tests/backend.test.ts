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

  // Owner === Admin: Admin can invite an Admin and custom role groups
  const adminInviteAdmin = await api(harness, `/v1/workspaces/${wsId}/invitations`, {
    method: "POST",
    token: adminToken,
    body: {
      role: "admin",
      expiresInDays: 3,
      email: "deputy@bqt.local",
      phone: "0911222333",
      apartmentCode: "1001-B1",
    },
  });
  assert.equal(adminInviteAdmin.status, 201);
  assert.equal(adminInviteAdmin.json.email, "deputy@bqt.local");
  const adminInvRow = harness.db.invitations.find((i) => i.status === "pending" && i.role === "admin")!;
  await api(harness, `/v1/workspaces/${wsId}/invitations/${adminInvRow.id}`, {
    method: "PATCH",
    token: adminToken,
    body: { status: "revoked" },
  });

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

  // Owner's role/status stay protected, while Admin can promote Editor to Admin, update board position & building profile, and save custom permission groups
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
    body: {
      role: "admin",
      boardPosition: "Phó ban",
      apartmentCode: "908-B1",
      phone: "0988777666",
    },
  });
  assert.equal(promoteAdmin.status, 200);
  const demoteBack = await api(harness, `/v1/workspaces/${wsId}/members/${editorUserId}`, {
    method: "PATCH",
    token: adminToken,
    body: { role: "editor", boardPosition: "Thành viên" },
  });
  assert.equal(demoteBack.status, 200);

  const bldGet = await api(harness, `/v1/workspaces/${wsId}/building`, { token: adminToken });
  assert.equal(bldGet.status, 200);
  const bld = bldGet.json.building as Record<string, unknown>;
  const adminBuildingUpdate = await api(harness, `/v1/workspaces/${wsId}/building`, {
    method: "PATCH",
    token: adminToken,
    headers: { "if-match": String(bld.updated_at) },
    body: { notes: "Cập nhật bởi Admin" },
  });
  assert.equal(adminBuildingUpdate.status, 200);

  const customPermUpdate = await api(harness, `/v1/workspaces/${wsId}/permissions`, {
    method: "PUT",
    token: adminToken,
    body: { permissions: [{ role: "Kế toán", module: "finance", action: "view", allowed: true }] },
  });
  assert.equal(customPermUpdate.status, 200);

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

  // Verify default 2 towers (B1, B2) x 20 floors x 11 apartments = 440 units & multi-field search (code/name/phone)
  const seededTowersRes = await api(harness, `/v1/workspaces/${wsId}/towers`, { token: ownerToken });
  assert.equal(seededTowersRes.status, 200);
  const seededTowers = seededTowersRes.json.records as Array<Record<string, unknown>>;
  assert.ok(seededTowers.some((t) => t.code === "B1" && t.total_floors === 20));
  assert.ok(seededTowers.some((t) => t.code === "B2" && t.total_floors === 20));

  const towerB1 = seededTowers.find((t) => t.code === "B1")!;
  const b1FloorsRes = await api(harness, `/v1/workspaces/${wsId}/floors?tower_id=${towerB1.id}`, { token: ownerToken });
  assert.equal(b1FloorsRes.status, 200);
  const b1FloorNumbers = (b1FloorsRes.json.records as Array<Record<string, unknown>>).map((f) => Number(f.floor_number));
  assert.equal(b1FloorNumbers.length, 20);
  assert.equal(b1FloorNumbers[0], 2);
  assert.equal(b1FloorNumbers[b1FloorNumbers.length - 1], 21);

  const b1AptsRes = await api(harness, `/v1/workspaces/${wsId}/apartments?tower_id=${towerB1.id}&limit=500`, { token: ownerToken });
  assert.equal(b1AptsRes.status, 200);
  assert.equal((b1AptsRes.json.records as unknown[]).length, 220);

  const byCode = await api(harness, `/v1/workspaces/${wsId}/apartments?q=1205-B1`, { token: ownerToken });
  assert.equal(byCode.status, 200);
  assert.ok((byCode.json.records as Array<Record<string, unknown>>).some((r) => r.apartment_code === "1205-B1"));

  const byPhoneRemoved = await api(harness, `/v1/workspaces/${wsId}/apartments?q=0901234567`, { token: ownerToken });
  assert.equal(byPhoneRemoved.status, 200);
  assert.equal((byPhoneRemoved.json.records as Array<Record<string, unknown>>).length, 0);

  const byName = await api(harness, `/v1/workspaces/${wsId}/apartments?q=${encodeURIComponent("Trần Thị Bình")}`, { token: ownerToken });
  assert.equal(byName.status, 200);
  assert.ok((byName.json.records as Array<Record<string, unknown>>).some((r) => r.apartment_code === "301-B1"));

  const byTenantName = await api(harness, `/v1/workspaces/${wsId}/apartments?q=${encodeURIComponent("Phạm Quốc Khánh")}`, { token: ownerToken });
  assert.equal(byTenantName.status, 200);
  const rented301 = (byTenantName.json.records as Array<Record<string, unknown>>).find((r) => r.apartment_code === "301-B1");
  assert.ok(rented301);
  assert.equal(rented301!.tenant_phone, "0938112233");

  const floor2First = await api(harness, `/v1/workspaces/${wsId}/apartments?q=201-B1`, { token: ownerToken });
  assert.equal(floor2First.status, 200);
  assert.ok((floor2First.json.records as Array<Record<string, unknown>>).some((r) => r.apartment_code === "201-B1"));

  const floor21Last = await api(harness, `/v1/workspaces/${wsId}/apartments?q=2111-B1`, { token: ownerToken });
  assert.equal(floor21Last.status, 200);
  assert.ok((floor21Last.json.records as Array<Record<string, unknown>>).some((r) => r.apartment_code === "2111-B1"));

  // Community room & service area updates on tower (free -> rented -> scheduled using building apartment data)
  assert.equal(towerB1.community_room_status, "free");
  assert.equal(towerB1.rented_service_area_sqm, 1450);

  const badService = await api(harness, `/v1/workspaces/${wsId}/towers/${towerB1.id}`, {
    method: "PATCH",
    token: ownerToken,
    headers: { "if-match": `"${towerB1.updated_at}"` },
    body: { rented_service_area_sqm: 9999 },
  });
  assert.equal(badService.status, 422);

  const rentCommunity = await api(harness, `/v1/workspaces/${wsId}/towers/${towerB1.id}`, {
    method: "PATCH",
    token: ownerToken,
    headers: { "if-match": `"${towerB1.updated_at}"` },
    body: {
      community_area_sqm: 680,
      community_room_status: "rented",
      community_tenant_name: "Công ty Yoga Sunrise",
      community_tenant_phone: "0909888777",
      community_rent_from_month: "2026-12",
      community_rent_to_month: "2027-06",
      community_rent_price: 18000000,
    },
  });
  assert.equal(rentCommunity.status, 200);
  const rentedB1 = rentCommunity.json.record as Record<string, unknown>;
  assert.equal(rentedB1.community_room_status, "rented");
  assert.equal(rentedB1.community_rent_price, 18000000);

  const apt1205B1 = (byCode.json.records as Array<Record<string, unknown>>).find((r) => r.apartment_code === "1205-B1")!;
  const scheduleCommunity = await api(harness, `/v1/workspaces/${wsId}/towers/${towerB1.id}`, {
    method: "PATCH",
    token: ownerToken,
    headers: { "if-match": `"${rentedB1.updated_at}"` },
    body: {
      community_room_status: "scheduled",
      community_event_name: "Sinh nhật bé An",
      community_booker_apartment_id: apt1205B1.id,
      community_event_date: "2026-12-20",
      community_booked_date: "2026-12-03",
    },
  });
  assert.equal(scheduleCommunity.status, 200);
  const schedB1 = scheduleCommunity.json.record as Record<string, unknown>;
  assert.equal(schedB1.community_room_status, "scheduled");
  assert.equal(schedB1.community_booker_apartment_code, "1205-B1");
  assert.equal(schedB1.community_booker_name, "Nguyễn Văn An");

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

  // Create stack 09 with 3BR / 2WC / 95 sqm
  const stackRes = await api(harness, `/v1/workspaces/${wsId}/stacks`, {
    method: "POST",
    token: ownerToken,
    body: { tower_id: towerC.id, stack_number: 9, apartment_type: "3BR", bathroom_count: 2, area_sqm: 95 },
  });
  assert.equal(stackRes.status, 201);
  const stack09 = stackRes.json.record as Record<string, unknown>;

  // Create apartment 309-C inheriting stack values, default status = unknown
  const apt1Res = await api(harness, `/v1/workspaces/${wsId}/apartments`, {
    method: "POST",
    token: ownerToken,
    body: { tower_id: towerC.id, floor_id: floor3.id, apartment_number: 9 },
  });
  assert.equal(apt1Res.status, 201);
  const apt1 = apt1Res.json.record as Record<string, unknown>;
  assert.equal(apt1.apartment_code, "309-C");
  assert.equal(apt1.status, "unknown");
  assert.equal(apt1.effective_apartment_type, "3BR");
  assert.equal(apt1.effective_bathroom_count, 2);
  assert.equal(apt1.effective_area_sqm, 95);

  // Create floor 4 apartment 409-C with override
  const floor4 = floors.find((f) => f.floor_number === 4)!;
  const apt2Res = await api(harness, `/v1/workspaces/${wsId}/apartments`, {
    method: "POST",
    token: ownerToken,
    body: {
      tower_id: towerC.id,
      floor_id: floor4.id,
      apartment_number: 9,
      apartment_type_override: "Penthouse",
      bathroom_count_override: 4,
      area_sqm_override: 155,
      status: "owner_occupied",
      contact_name: "Lê Minh",
      contact_phone: "0909111222",
    },
  });
  assert.equal(apt2Res.status, 201);
  const apt2 = apt2Res.json.record as Record<string, unknown>;
  assert.equal(apt2.apartment_code, "409-C");
  assert.equal(apt2.effective_apartment_type, "Penthouse");
  assert.equal(apt2.effective_bathroom_count, 4);
  assert.equal(apt2.effective_area_sqm, 155);

  // Update Stack 09 -> apt1 updates, apt2 keeps override!
  const patchStack = await api(harness, `/v1/workspaces/${wsId}/stacks/${stack09.id}`, {
    method: "PATCH",
    token: ownerToken,
    headers: { "if-match": `"${stack09.updated_at}"` },
    body: { apartment_type: "3BR Plus", bathroom_count: 3, area_sqm: 102 },
  });
  assert.equal(patchStack.status, 200);

  const listAfter = await api(harness, `/v1/workspaces/${wsId}/apartments?q=09-C`, { token: ownerToken });
  const records = listAfter.json.records as Array<Record<string, unknown>>;
  const reloaded1 = records.find((r) => r.id === apt1.id)!;
  const reloaded2 = records.find((r) => r.id === apt2.id)!;
  assert.equal(reloaded1.effective_apartment_type, "3BR Plus");
  assert.equal(reloaded1.effective_bathroom_count, 3);
  assert.equal(reloaded1.effective_area_sqm, 102);
  assert.equal(reloaded2.effective_apartment_type, "Penthouse");
  assert.equal(reloaded2.effective_bathroom_count, 4);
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
  const beforePending = Number(boardFund.pendingExpense ?? 0);
  const maintBefore = beforeSummary.json.maintenance as Record<string, unknown>;
  assert.ok(Number(maintBefore.currentBalance) > 0);
  assert.ok((maintBefore.latestSpending as Record<string, unknown>)?.title);

  const pendingTxRes = await api(harness, `/v1/workspaces/${wsId}/transactions`, {
    method: "POST",
    token: ownerToken,
    body: {
      fund_id: boardFund.id,
      transaction_type: "expense",
      amount: 2_000_000,
      transaction_date: "2026-12-02",
      source_or_purpose: "Đề xuất tạm ứng khánh tiết",
      counterparty: "Nguyễn Thị Hoa",
      status: "pending",
    },
  });
  assert.equal(pendingTxRes.status, 201);
  const pendingTx = pendingTxRes.json.record as Record<string, unknown>;
  assert.equal(pendingTx.counterparty, "Nguyễn Thị Hoa");
  assert.equal(pendingTx.status, "pending");

  const pendingSummary = await api(harness, `/v1/workspaces/${wsId}/finance/summary`, { token: ownerToken });
  const pendingBoard = (pendingSummary.json.funds as Array<Record<string, unknown>>).find((f) => f.kind === "board")!;
  assert.equal(pendingBoard.currentBalance, beforeBalance);
  assert.equal(pendingBoard.pendingExpense, beforePending + 2_000_000);

  const txRes = await api(harness, `/v1/workspaces/${wsId}/transactions`, {
    method: "POST",
    token: ownerToken,
    body: {
      fund_id: boardFund.id,
      transaction_type: "expense",
      amount: 5_000_000,
      transaction_date: "2026-12-01",
      source_or_purpose: "Chi văn phòng phẩm BQT",
      counterparty: "Nhà sách Fahasa",
    },
  });
  assert.equal(txRes.status, 201);
  const tx = txRes.json.record as Record<string, unknown>;
  assert.equal(tx.status, "completed");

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

  // Verify default seeded systems, maintenance records, and 5 priority tasks in dashboard
  const systemsRes = await api(harness, `/v1/workspaces/${wsId}/systems`, { token: ownerToken });
  assert.equal(systemsRes.status, 200);
  const sysList = systemsRes.json.records as Array<Record<string, unknown>>;
  assert.ok(sysList.length >= 6);
  assert.ok(sysList.some((s) => String(s.name).includes("Thang máy P1")));

  const maintRes = await api(harness, `/v1/workspaces/${wsId}/maintenance`, { token: ownerToken });
  assert.equal(maintRes.status, 200);
  assert.ok((maintRes.json.records as unknown[]).length >= 5);

  const dashRes = await api(harness, `/v1/workspaces/${wsId}/dashboard`, { token: ownerToken });
  assert.equal(dashRes.status, 200);
  const dashBody = dashRes.json.dashboard as Record<string, unknown>;
  assert.equal((dashBody.priorityTasks as unknown[]).length, 5);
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

test("Test 7: BQT profile update, password change, and single-account Admin role transfer", async () => {
  const harness = createLocalTestHarness({ seeded: true });
  const ownerToken = await loginToken(harness, "owner@bqt.local");
  const me1 = await api(harness, "/v1/me", { token: ownerToken });
  assert.equal(me1.status, 200);
  const wsList1 = me1.json.workspaces as Array<Record<string, unknown>>;
  const wsId = String(wsList1[0].id);
  assert.equal(wsList1[0].boardPosition, "Trưởng ban");
  assert.equal(wsList1[0].isSystemAdmin, true);

  // Update phone, displayName, and avatarUrl on own profile
  const profileRes = await api(harness, "/v1/me/profile", {
    method: "PATCH",
    token: ownerToken,
    body: { displayName: "Nguyễn Văn An (BQT)", phone: "0909998887", avatarUrl: "data:image/png;base64,iVBORw0KGgo=" },
  });
  assert.equal(profileRes.status, 200);
  const updatedUser = profileRes.json.user as Record<string, unknown>;
  assert.equal(updatedUser.phone, "0909998887");

  const me2 = await api(harness, "/v1/me", { token: ownerToken });
  const user2 = me2.json.user as Record<string, unknown>;
  assert.equal(user2.displayName, "Nguyễn Văn An (BQT)");
  assert.equal(user2.phone, "0909998887");
  assert.equal(user2.avatarUrl, "data:image/png;base64,iVBORw0KGgo=");

  // Change password rejects wrong current password, then succeeds with new password
  const badPw = await api(harness, "/v1/me/password", {
    method: "POST",
    token: ownerToken,
    body: { currentPassword: "WrongPassword1", newPassword: "NewPassword123!" },
  });
  assert.equal(badPw.status, 400);

  const okPw = await api(harness, "/v1/me/password", {
    method: "POST",
    token: ownerToken,
    body: { currentPassword: TEST_PASSWORD, newPassword: "NewPassword123!" },
  });
  assert.equal(okPw.status, 200);
  const newLoginToken = await loginToken(harness, "owner@bqt.local", "NewPassword123!");
  assert.ok(newLoginToken.length > 0);

  // Admin concurrent role must belong to strictly 1 account at a time
  const adminUserId = String(harness.db.auth_users.find((u) => u.email === "admin@bqt.local")!.id);
  const unsetSelf = await api(harness, `/v1/workspaces/${wsId}/members/${String(user2.id)}`, {
    method: "PATCH",
    token: newLoginToken,
    body: { isSystemAdmin: false },
  });
  assert.equal(unsetSelf.status, 422);

  const transfer = await api(harness, `/v1/workspaces/${wsId}/members/${adminUserId}`, {
    method: "PATCH",
    token: newLoginToken,
    body: { boardPosition: "Phó ban", isSystemAdmin: true },
  });
  assert.equal(transfer.status, 200);

  const membersRes = await api(harness, `/v1/workspaces/${wsId}/members`, { token: newLoginToken });
  assert.equal(membersRes.status, 200);
  const membersList = membersRes.json.members as Array<Record<string, unknown>>;
  const sysAdmins = membersList.filter((m) => m.is_system_admin === true);
  assert.equal(sysAdmins.length, 1);
  assert.equal(sysAdmins[0].user_id, adminUserId);

  // Only Admin can update operator_company and hotline in building profile (with If-Match optimistic lock)
  const getBuildingRes = await api(harness, `/v1/workspaces/${wsId}/building`, { token: newLoginToken });
  assert.equal(getBuildingRes.status, 200);
  const currentBuilding = getBuildingRes.json.building as Record<string, unknown>;

  const editorToken = await loginToken(harness, "editor@bqt.local");
  const editorBuildingBlocked = await api(harness, `/v1/workspaces/${wsId}/building`, {
    method: "PATCH",
    token: editorToken,
    headers: { "if-match": String(currentBuilding.updated_at) },
    body: { operator_company: "Unauthorized Co", hotline: "0000" },
  });
  assert.equal(editorBuildingBlocked.status, 403);

  const adminToken = await loginToken(harness, "admin@bqt.local");
  const adminBuildingOk = await api(harness, `/v1/workspaces/${wsId}/building`, {
    method: "PATCH",
    token: adminToken,
    headers: { "if-match": String(currentBuilding.updated_at) },
    body: { operator_company: "CBRE Việt Nam", hotline: "028-9999-8888" },
  });
  assert.equal(adminBuildingOk.status, 200);
  const updatedBuilding = adminBuildingOk.json.building as Record<string, unknown>;
  assert.equal(updatedBuilding.operator_company, "CBRE Việt Nam");
  assert.equal(updatedBuilding.hotline, "028-9999-8888");
});

test("Test 8: Tower reconfiguration expands database floors, stacks & apartments cleanly", async () => {
  const harness = createLocalTestHarness({ seeded: true });
  const ownerToken = await loginToken(harness, "owner@bqt.local");
  const meRes = await api(harness, "/v1/me", { token: ownerToken });
  const wsId = String((meRes.json.workspaces as Array<Record<string, unknown>>)[0].id);

  const towersBeforeRes = await api(harness, `/v1/workspaces/${wsId}/towers`, { token: ownerToken });
  const b1 = (towersBeforeRes.json.records as Array<Record<string, unknown>>).find((t) => t.code === "B1")!;

  // Expand B1 from 20x11 (220 units) to 22x13 (286 units)
  const expandRes = await api(harness, `/v1/workspaces/${wsId}/towers/${b1.id}`, {
    method: "PATCH",
    token: ownerToken,
    headers: { "if-match": String(b1.updated_at) },
    body: {
      service_floors: 2,
      apartment_floors: 22,
      apartments_per_floor: 13,
      total_floors: 24,
    },
  });
  assert.equal(expandRes.status, 200);
  const b1After = expandRes.json.record as Record<string, unknown>;
  assert.equal(b1After.service_floors, 2);
  assert.equal(b1After.apartment_floors, 22);
  assert.equal(b1After.apartments_per_floor, 13);

  const floorsAfter = await api(harness, `/v1/workspaces/${wsId}/floors?tower_id=${b1.id}`, { token: ownerToken });
  const b1FloorNumsAfter = (floorsAfter.json.records as Array<Record<string, unknown>>)
    .map((f) => Number(f.floor_number))
    .sort((a, b) => a - b);
  assert.equal(b1FloorNumsAfter.length, 22);
  assert.equal(b1FloorNumsAfter[0], 3);
  assert.equal(b1FloorNumsAfter[b1FloorNumsAfter.length - 1], 24);

  const stacksAfter = await api(harness, `/v1/workspaces/${wsId}/stacks?tower_id=${b1.id}`, { token: ownerToken });
  assert.equal((stacksAfter.json.records as unknown[]).length, 13);

  const aptsAfter = await api(harness, `/v1/workspaces/${wsId}/apartments?tower_id=${b1.id}&limit=1000`, { token: ownerToken });
  const b1Apts = aptsAfter.json.records as Array<Record<string, unknown>>;
  assert.equal(b1Apts.length, 286);

  // Hand over expanded unit 2313-B1 via PATCH
  const slot2313 = b1Apts.find((a) => a.apartment_code === "2313-B1")!;
  assert.ok(slot2313);
  assert.equal(slot2313.status, "not_handed_over");
  const handoverRes = await api(harness, `/v1/workspaces/${wsId}/apartments/${slot2313.id}`, {
    method: "PATCH",
    token: ownerToken,
    headers: { "if-match": String(slot2313.updated_at) },
    body: { status: "owner_occupied", contact_name: "Nguyễn Mới Bàn Giao", contact_phone: "0905001122", handover_date: "2026-12-09" },
  });
  assert.equal(handoverRes.status, 200);
  assert.equal((handoverRes.json.record as Record<string, unknown>).status, "owner_occupied");

  // Create brand-new Tower B3 (1 service floor, 5 apartment floors, 4 units/floor = 20 units)
  const createB3Res = await api(harness, `/v1/workspaces/${wsId}/towers`, {
    method: "POST",
    token: ownerToken,
    body: {
      code: "B3",
      service_floors: 1,
      apartment_floors: 5,
      basement_floors: 1,
      apartments_per_floor: 4,
      total_floors: 6,
    },
  });
  assert.equal(createB3Res.status, 201);
  const b3 = createB3Res.json.record as Record<string, unknown>;
  const b3FloorsRes = await api(harness, `/v1/workspaces/${wsId}/floors?tower_id=${b3.id}`, { token: ownerToken });
  const b3FloorNums = (b3FloorsRes.json.records as Array<Record<string, unknown>>)
    .map((f) => Number(f.floor_number))
    .sort((a, b) => a - b);
  assert.deepEqual(b3FloorNums, [2, 3, 4, 5, 6]);
  const b3AptsRes = await api(harness, `/v1/workspaces/${wsId}/apartments?tower_id=${b3.id}&limit=200`, { token: ownerToken });
  assert.equal((b3AptsRes.json.records as unknown[]).length, 20);

  // Rename tower with Vietnamese name + shrink + re-expand + delete & re-create same name
  const renameB3Res = await api(harness, `/v1/workspaces/${wsId}/towers/${b3.id}`, {
    method: "PATCH",
    token: ownerToken,
    headers: { "if-match": String(b3.updated_at) },
    body: {
      code: "Tòa B3",
      service_floors: 2,
      apartment_floors: 3,
      apartments_per_floor: 2,
      total_floors: 5,
    },
  });
  assert.equal(renameB3Res.status, 200);
  const b3Renamed = renameB3Res.json.record as Record<string, unknown>;
  assert.equal(b3Renamed.code, "Tòa B3");

  const b3AptsShrunkRes = await api(harness, `/v1/workspaces/${wsId}/apartments?tower_id=${b3.id}&limit=200`, { token: ownerToken });
  assert.equal((b3AptsShrunkRes.json.records as unknown[]).length, 6);

  const deleteB3Res = await api(harness, `/v1/workspaces/${wsId}/towers/${b3.id}`, {
    method: "DELETE",
    token: ownerToken,
    headers: { "if-match": String(b3Renamed.updated_at) },
  });
  assert.equal(deleteB3Res.status, 200);

  const recreateB3Res = await api(harness, `/v1/workspaces/${wsId}/towers`, {
    method: "POST",
    token: ownerToken,
    body: {
      code: "Tòa B3",
      service_floors: 1,
      apartment_floors: 2,
      apartments_per_floor: 3,
      total_floors: 3,
    },
  });
  assert.equal(recreateB3Res.status, 201);
});

test("9. Admin transfer requires recipient confirmation and transfers full Admin authority", async () => {
  const harness = createLocalTestHarness({ seeded: true });
  const ownerToken = await loginToken(harness, "owner@bqt.local");
  const editorToken = await loginToken(harness, "editor@bqt.local");

  const ownerMe = await api(harness, "/v1/me", { token: ownerToken });
  const wsId = String((ownerMe.json.workspaces as Array<Record<string, unknown>>)[0].id);
  const membersRes = await api(harness, `/v1/workspaces/${wsId}/members`, { token: ownerToken });
  const editorMember = (membersRes.json.members as Array<Record<string, unknown>>).find((m) => m.email === "editor@bqt.local")!;
  const editorId = String(editorMember.user_id);

  // 1. Owner requests transfer -> pending, reject works
  const req1 = await api(harness, `/v1/workspaces/${wsId}/admin-transfer`, {
    method: "POST",
    token: ownerToken,
    body: { targetUserId: editorId },
  });
  assert.equal(req1.status, 201);
  const req1Id = String((req1.json.request as Record<string, unknown>).id);

  const editorMePending = await api(harness, "/v1/me", { token: editorToken });
  const editorWsPending = (editorMePending.json.workspaces as Array<Record<string, unknown>>)[0];
  const pendingTransfer = editorWsPending.pendingAdminTransfer as Record<string, unknown>;
  assert.equal(pendingTransfer.id, req1Id);
  assert.equal(pendingTransfer.status, "pending");
  assert.equal(pendingTransfer.toUserId, editorId);

  const rejRes = await api(harness, `/v1/workspaces/${wsId}/admin-transfer/${req1Id}/reject`, {
    method: "POST",
    token: editorToken,
  });
  assert.equal(rejRes.status, 200);

  // Owner still holds Admin rights after rejection
  const ownerStillAdmin = await api(harness, `/v1/workspaces/${wsId}/members`, { token: ownerToken });
  assert.equal(ownerStillAdmin.status, 200);

  // 2. Owner requests transfer again -> cancel works
  const req2 = await api(harness, `/v1/workspaces/${wsId}/admin-transfer`, {
    method: "POST",
    token: ownerToken,
    body: { targetUserId: editorId },
  });
  assert.equal(req2.status, 201);
  const req2Id = String((req2.json.request as Record<string, unknown>).id);
  const cancelRes = await api(harness, `/v1/workspaces/${wsId}/admin-transfer/${req2Id}`, {
    method: "DELETE",
    token: ownerToken,
  });
  assert.equal(cancelRes.status, 200);

  // 3. Owner requests transfer -> Editor accepts -> full Admin/Owner privileges move to Editor and Owner loses Admin access
  const req3 = await api(harness, `/v1/workspaces/${wsId}/admin-transfer`, {
    method: "POST",
    token: ownerToken,
    body: { targetUserId: editorId },
  });
  assert.equal(req3.status, 201);
  const req3Id = String((req3.json.request as Record<string, unknown>).id);

  // Wrong user cannot accept
  const ownerSelfAccept = await api(harness, `/v1/workspaces/${wsId}/admin-transfer/${req3Id}/accept`, {
    method: "POST",
    token: ownerToken,
  });
  assert.equal(ownerSelfAccept.status, 409);

  const acceptRes = await api(harness, `/v1/workspaces/${wsId}/admin-transfer/${req3Id}/accept`, {
    method: "POST",
    token: editorToken,
  });
  assert.equal(acceptRes.status, 200);

  const newAdminMe = await api(harness, "/v1/me", { token: editorToken });
  const newAdminWs = (newAdminMe.json.workspaces as Array<Record<string, unknown>>)[0];
  assert.equal(newAdminWs.role, "owner");
  assert.equal(newAdminWs.isSystemAdmin, true);
  assert.equal(newAdminWs.pendingAdminTransfer, null);

  const oldAdminMe = await api(harness, "/v1/me", { token: ownerToken });
  const oldAdminWs = (oldAdminMe.json.workspaces as Array<Record<string, unknown>>)[0];
  assert.equal(oldAdminWs.role, "editor");
  assert.equal(oldAdminWs.isSystemAdmin, false);

  // Old Admin no longer accesses admin-only endpoints; new Admin does
  const oldAdminMembersDenied = await api(harness, `/v1/workspaces/${wsId}/members`, { token: ownerToken });
  assert.equal(oldAdminMembersDenied.status, 403);
  const newAdminMembersAllowed = await api(harness, `/v1/workspaces/${wsId}/members`, { token: editorToken });
  assert.equal(newAdminMembersAllowed.status, 200);
});

test("10. Direct member account creation, pending_connection clearing, and permission matrix enforcement", async () => {
  const harness = createLocalTestHarness({ seeded: true });
  const ownerToken = await loginToken(harness, "owner@bqt.local");
  const wsId = String(harness.db.workspaces[0].id);

  // Configure custom role "Kế toán" in permission matrix: finance view+create only, operations view denied
  const savePermRes = await api(harness, `/v1/workspaces/${wsId}/permissions`, {
    method: "PUT",
    token: ownerToken,
    body: {
      permissions: [
        { role: "Kế toán", module: "dashboard", action: "view", allowed: true },
        { role: "Kế toán", module: "finance", action: "view", allowed: true },
        { role: "Kế toán", module: "finance", action: "create", allowed: true },
        { role: "Kế toán", module: "operations", action: "view", allowed: false },
        { role: "Kế toán", module: "building", action: "view", allowed: false },
      ],
    },
  });
  assert.equal(savePermRes.status, 200);

  // Admin creates member account directly with default password
  const createRes = await api(harness, `/v1/workspaces/${wsId}/members`, {
    method: "POST",
    token: ownerToken,
    body: {
      fullName: "Nguyễn Thị Kế Toán",
      email: "ketoan@bqt.local",
      password: "Default#2026",
      phone: "0988777666",
      apartmentCode: "1205-B1",
      role: "Kế toán",
    },
  });
  assert.equal(createRes.status, 201);
  const createdMember = createRes.json.member as Record<string, unknown>;
  assert.equal(createdMember.pending_connection, true);
  assert.equal(createdMember.board_position, "Kế toán");

  // Member shows up with pending_connection = true before signing in
  const beforeMembers = await api(harness, `/v1/workspaces/${wsId}/members`, { token: ownerToken });
  assert.equal(beforeMembers.status, 200);
  const createdRowBefore = (beforeMembers.json.members as Array<Record<string, unknown>>)
    .find((m) => m.email === "ketoan@bqt.local");
  assert.ok(createdRowBefore);
  assert.equal(createdRowBefore.pending_connection, true);
  assert.equal(createdRowBefore.board_position, "Kế toán");

  // New member signs in using email + default password
  const accountantToken = await loginToken(harness, "ketoan@bqt.local", "Default#2026");
  const meRes = await api(harness, "/v1/me", { token: accountantToken });
  assert.equal(meRes.status, 200);
  const ws = (meRes.json.workspaces as Array<Record<string, unknown>>)[0];
  assert.equal(ws.boardPosition, "Kế toán");
  assert.equal(ws.isSystemAdmin, false);
  const perms = ws.permissions as Array<{ module: string; action: string; allowed: boolean }>;
  assert.equal(perms.find((p) => p.module === "finance" && p.action === "view")?.allowed, true);
  assert.equal(perms.find((p) => p.module === "finance" && p.action === "create")?.allowed, true);
  assert.equal(perms.find((p) => p.module === "operations" && p.action === "view")?.allowed, false);

  // Enforced at API layer
  const finAllowed = await api(harness, `/v1/workspaces/${wsId}/finance/summary?year=2026`, { token: accountantToken });
  assert.equal(finAllowed.status, 200);
  const opsDenied = await api(harness, `/v1/workspaces/${wsId}/issues`, { token: accountantToken });
  assert.equal(opsDenied.status, 403);

  // Admin list now automatically clears pending_connection = false
  const afterMembers = await api(harness, `/v1/workspaces/${wsId}/members`, { token: ownerToken });
  assert.equal(afterMembers.status, 200);
  const createdRowAfter = (afterMembers.json.members as Array<Record<string, unknown>>)
    .find((m) => m.email === "ketoan@bqt.local");
  assert.ok(createdRowAfter);
  assert.equal(createdRowAfter.pending_connection, false);
});
