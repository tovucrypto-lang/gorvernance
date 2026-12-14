import assert from "node:assert/strict";
import fs from "node:fs";
import path from "node:path";
import test from "node:test";
import worker from "../src/index";
import { createLocalTestHarness, LOCAL_SUPABASE_URL } from "../local/local-engine";
import { buildWorkspaceStateFromTemplate, type RealBuildingTemplate } from "../local/real-template";

async function loginToken(harness: ReturnType<typeof createLocalTestHarness>, email: string, password: string): Promise<string> {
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
  urlPath: string,
  token: string,
): Promise<{ status: number; json: Record<string, unknown> }> {
  const res = await worker.fetch(
    new Request(`https://worker.local${urlPath}`, {
      method: "GET",
      headers: { authorization: `Bearer ${token}` },
    }),
    harness.env,
  );
  const json = await res.json() as Record<string, unknown>;
  return { status: res.status, json };
}

test("Real building template produces valid state, 3 zero-balance funds, empty operations, and Admin+BQT initial user", async () => {
  const repoRoot = path.resolve(process.cwd(), "..");
  const templatePath = path.join(repoRoot, "templates/building-real-data.template.json");
  const csvPath = path.join(repoRoot, "templates/apartments.template.csv");
  const template = JSON.parse(fs.readFileSync(templatePath, "utf8")) as RealBuildingTemplate;
  const csvContent = fs.readFileSync(csvPath, "utf8");

  const { state, snapshot, summary } = buildWorkspaceStateFromTemplate(template, {
    baseDir: path.dirname(templatePath),
    csvContent,
  });

  // Verify summary expectations
  assert.equal(summary.adminUser.role, "owner");
  assert.equal(summary.adminUser.isSystemAdmin, true);
  assert.equal(summary.adminUser.boardPosition, "Thành viên");
  assert.equal(summary.buildingSummary.towers, 1);
  assert.equal(summary.buildingSummary.floors, 15);
  assert.equal(summary.buildingSummary.stacks, 8);
  assert.equal(summary.buildingSummary.apartments, 120);
  assert.equal(summary.buildingSummary.managementBoardMembers, 1);
  assert.equal(summary.funds.length, 3);
  assert.equal(summary.operationsEmptyVerified, true);
  assert.equal(snapshot.schemaVersion, 2);

  // Load generated state into temporary local test harness & test live Worker API
  const tmpDir = fs.mkdtempSync(path.join(repoRoot, "backend/.test-dist/template-check-"));
  try {
    fs.writeFileSync(path.join(tmpDir, "state.json"), JSON.stringify(state, null, 2), "utf8");
    const harness = createLocalTestHarness({ dataDir: tmpDir, seeded: false });
    const token = await loginToken(harness, template.initial_user.email, template.initial_user.password);

    const meRes = await api(harness, "/v1/me", token);
    assert.equal(meRes.status, 200);
    const workspaces = meRes.json.workspaces as Array<Record<string, unknown>>;
    assert.equal(workspaces.length, 1);
    const ws = workspaces[0];
    const wsId = String(ws.id);
    assert.equal(ws.role, "owner");
    assert.equal(ws.isSystemAdmin, true);
    assert.equal(ws.boardPosition, "Thành viên");

    // Building populated from template + CSV
    const buildingRes = await api(harness, `/v1/workspaces/${wsId}/building`, token);
    assert.equal(buildingRes.status, 200);
    assert.equal((buildingRes.json.building as Record<string, unknown>).name, template.building.profile.name);

    const aptsRes = await api(harness, `/v1/workspaces/${wsId}/apartments?limit=200`, token);
    assert.equal(aptsRes.status, 200);
    const apts = aptsRes.json.records as Array<Record<string, unknown>>;
    assert.equal(apts.length, 120);
    const apt203 = apts.find((a) => a.apartment_code === "203-A")!;
    assert.equal(apt203.status, "owner_occupied");
    assert.equal(apt203.contact_name, "Trần Thị B");
    const apt204 = apts.find((a) => a.apartment_code === "204-A")!;
    assert.equal(apt204.status, "rented");
    assert.equal(apt204.tenant_name, "Phạm Thị D");

    // Finance initialized with exact 3 funds at zero balance
    const financeRes = await api(harness, `/v1/workspaces/${wsId}/finance/summary?year=2026`, token);
    assert.equal(financeRes.status, 200);
    const funds = financeRes.json.funds as Array<Record<string, unknown>>;
    const maint = financeRes.json.maintenance as Record<string, unknown>;
    assert.deepEqual(funds.map((f) => f.kind).sort(), ["board", "operation"]);
    for (const f of funds) {
      assert.equal(f.openingBalance, 0);
      assert.equal(f.currentBalance, 0);
    }
    assert.equal(maint.openingBalance, 0);
    assert.equal(maint.currentBalance, 0);
    assert.equal(maint.annualLimit, 0);

    // Management board includes synced initial Admin+BQT user
    const boardRes = await api(harness, `/v1/workspaces/${wsId}/board-members`, token);
    assert.equal(boardRes.status, 200);
    const boardMembers = boardRes.json.records as Array<Record<string, unknown>>;
    assert.equal(boardMembers.length, 1);
    assert.equal(boardMembers[0].full_name, template.initial_user.display_name);
    assert.equal(boardMembers[0].position, "Thành viên");

    // Operations (Quản trị) strictly empty
    for (const endpoint of ["systems", "assets", "issues", "maintenance", "tasks", "inspections", "quick-captures", "attachments"]) {
      const res = await api(harness, `/v1/workspaces/${wsId}/${endpoint}`, token);
      assert.equal(res.status, 200, `Expected 200 on ${endpoint}`);
      const list = (res.json.records ?? res.json.inspections ?? res.json.drafts ?? res.json.attachments ?? []) as unknown[];
      assert.equal(list.length, 0, `Expected ${endpoint} to be empty`);
    }

    // Dashboard works cleanly
    const dashRes = await api(harness, `/v1/workspaces/${wsId}/dashboard`, token);
    assert.equal(dashRes.status, 200);
    const dashboard = dashRes.json.dashboard as Record<string, unknown>;
    assert.equal((dashboard.building as Record<string, unknown>).apartments, 120);

    // Snapshot v2 has every table required by Postgres restore_workspace_snapshot
    const requiredSnapshotTables = [
      "building_profile", "towers", "floors", "apartment_stacks", "apartments", "management_board_members",
      "funds", "maintenance_limits", "maintenance_spending", "fund_transactions", "tasks",
      "technical_systems", "assets", "issues", "maintenance_records", "attachments",
      "inspections", "inspection_items", "quick_capture_drafts", "workspace_catalogs",
    ];
    for (const tbl of requiredSnapshotTables) {
      assert.ok(Array.isArray(snapshot.tables[tbl]), `Snapshot missing array table ${tbl}`);
    }
  } finally {
    fs.rmSync(tmpDir, { recursive: true, force: true });
  }
});

test("Rejects non-empty operations or invalid owner_occupied contact in template", () => {
  const repoRoot = path.resolve(process.cwd(), "..");
  const templatePath = path.join(repoRoot, "templates/building-real-data.template.json");
  const baseTemplate = JSON.parse(fs.readFileSync(templatePath, "utf8")) as RealBuildingTemplate;

  const badOps = structuredClone(baseTemplate);
  badOps.operations.issues = [{ title: "Should fail" }];
  assert.throws(() => buildWorkspaceStateFromTemplate(badOps), /operations\.issues/);

  const badApt = structuredClone(baseTemplate);
  badApt.building.apartments = [
    { tower_code: "A", floor_number: 2, apartment_number: 5, status: "owner_occupied", contact_name: "", contact_phone: "" },
  ];
  assert.throws(() => buildWorkspaceStateFromTemplate(badApt), /contact_name và contact_phone/);
});

test("Worker runs cleanly without R2 bindings configured and returns 503 on upload/backup", async () => {
  const harness = createLocalTestHarness({ seeded: true });
  const envWithoutR2 = { ...harness.env, ATTACHMENTS: undefined, BACKUPS: undefined };
  const token = await loginToken(harness, "owner@bqt.local", "Test@123456");

  const meRes = await worker.fetch(
    new Request("https://worker.local/v1/me", { headers: { authorization: `Bearer ${token}` } }),
    envWithoutR2,
  );
  assert.equal(meRes.status, 200);
  const meJson = await meRes.json() as { workspaces: Array<{ id: string }> };
  const wsId = meJson.workspaces[0].id;

  const uploadRes = await worker.fetch(
    new Request(`https://worker.local/v1/workspaces/${wsId}/attachments`, {
      method: "POST",
      headers: {
        authorization: `Bearer ${token}`,
        "content-type": "image/png",
        "x-file-name": "test.png",
      },
      body: new Uint8Array([1, 2, 3, 4]),
    }),
    envWithoutR2,
  );
  assert.equal(uploadRes.status, 503);

  const backupRes = await worker.fetch(
    new Request(`https://worker.local/v1/workspaces/${wsId}/backups`, {
      method: "POST",
      headers: { authorization: `Bearer ${token}` },
    }),
    envWithoutR2,
  );
  assert.equal(backupRes.status, 503);

  await worker.scheduled({ cron: "0 2 * * *", scheduledTime: Date.now() }, envWithoutR2);
});
