import crypto from "node:crypto";
import fs from "node:fs";
import path from "node:path";
import type { Env, R2BucketLike, R2ObjectLike } from "../src/types";

export const TEST_PASSWORD = "Test@123456";
export const LOCAL_SUPABASE_URL = "https://local-test.supabase.invalid";
export const LOCAL_ANON_KEY = "local-test-anon-key";
export const LOCAL_SERVICE_KEY = "local-test-service-role-key";
export const LOCAL_BOOTSTRAP_TOKEN = "local-test-bootstrap-token";

interface LocalAuthUser {
  id: string;
  email: string;
  password: string;
  display_name: string;
}

interface LocalSession {
  access_token: string;
  refresh_token: string;
  user_id: string;
  expires_at: number;
}

export interface LocalDbState {
  auth_users: LocalAuthUser[];
  sessions: LocalSession[];
  workspaces: Array<Record<string, unknown>>;
  workspace_members: Array<Record<string, unknown>>;
  role_permissions: Array<Record<string, unknown>>;
  invitations: Array<Record<string, unknown>>;
  audit_events: Array<Record<string, unknown>>;
  building_profile: Array<Record<string, unknown>>;
  towers: Array<Record<string, unknown>>;
  floors: Array<Record<string, unknown>>;
  apartment_stacks: Array<Record<string, unknown>>;
  apartments: Array<Record<string, unknown>>;
  management_board_members: Array<Record<string, unknown>>;
  funds: Array<Record<string, unknown>>;
  maintenance_limits: Array<Record<string, unknown>>;
  maintenance_spending: Array<Record<string, unknown>>;
  fund_transactions: Array<Record<string, unknown>>;
  tasks: Array<Record<string, unknown>>;
  technical_systems: Array<Record<string, unknown>>;
  assets: Array<Record<string, unknown>>;
  issues: Array<Record<string, unknown>>;
  maintenance_records: Array<Record<string, unknown>>;
  inspections: Array<Record<string, unknown>>;
  inspection_items: Array<Record<string, unknown>>;
  quick_capture_drafts: Array<Record<string, unknown>>;
  workspace_catalogs: Array<Record<string, unknown>>;
  attachments: Array<Record<string, unknown>>;
  backup_jobs: Array<Record<string, unknown>>;
}

type TableName = Exclude<keyof LocalDbState, "auth_users" | "sessions">;

const domainTableModules: Partial<Record<TableName, string>> = {
  building_profile: "building",
  towers: "building",
  floors: "building",
  apartment_stacks: "building",
  apartments: "building",
  management_board_members: "building",
  funds: "finance",
  maintenance_limits: "finance",
  maintenance_spending: "finance",
  fund_transactions: "finance",
  tasks: "tasks",
  technical_systems: "operations",
  assets: "operations",
  issues: "operations",
  maintenance_records: "operations",
  inspections: "inspection",
  inspection_items: "inspection",
  attachments: "attachments",
};

const softDeleteTables = new Set<TableName>([
  "building_profile",
  "towers",
  "floors",
  "apartment_stacks",
  "apartments",
  "management_board_members",
  "funds",
  "maintenance_limits",
  "maintenance_spending",
  "fund_transactions",
  "tasks",
  "technical_systems",
  "assets",
  "issues",
  "maintenance_records",
  "inspections",
  "inspection_items",
  "quick_capture_drafts",
  "workspace_catalogs",
  "attachments",
]);

const allModules = ["building", "finance", "tasks", "operations", "inspection", "dashboard", "attachments", "backups"] as const;
const allActions = ["view", "create", "update", "delete", "export"] as const;

function sha256Hex(value: string | Uint8Array): string {
  return crypto.createHash("sha256").update(value).digest("hex");
}

function nowIso(offsetMs = 0): string {
  return new Date(Date.now() + offsetMs).toISOString();
}

function todayVnIso(offsetDays = 0): string {
  const vnMs = Date.now() + 7 * 60 * 60 * 1000 + offsetDays * 24 * 60 * 60 * 1000;
  return new Date(vnMs).toISOString().slice(0, 10);
}

function jsonRes(data: unknown, status = 200): Response {
  return new Response(JSON.stringify(data), {
    status,
    headers: { "content-type": "application/json; charset=utf-8" },
  });
}

function emptyDb(): LocalDbState {
  return {
    auth_users: [],
    sessions: [],
    workspaces: [],
    workspace_members: [],
    role_permissions: [],
    invitations: [],
    audit_events: [],
    building_profile: [],
    towers: [],
    floors: [],
    apartment_stacks: [],
    apartments: [],
    management_board_members: [],
    funds: [],
    maintenance_limits: [],
    maintenance_spending: [],
    fund_transactions: [],
    tasks: [],
    technical_systems: [],
    assets: [],
    issues: [],
    maintenance_records: [],
    inspections: [],
    inspection_items: [],
    quick_capture_drafts: [],
    workspace_catalogs: [],
    attachments: [],
    backup_jobs: [],
  };
}

class LocalR2Bucket implements R2BucketLike {
  private readonly store = new Map<string, Uint8Array>();
  constructor(private readonly persistDir?: string) {
    if (this.persistDir) fs.mkdirSync(this.persistDir, { recursive: true });
  }

  private filePath(key: string): string {
    if (!this.persistDir) return "";
    const safe = Buffer.from(key, "utf8").toString("base64url");
    return path.join(this.persistDir, `${safe}.bin`);
  }

  private metaPath(key: string): string {
    if (!this.persistDir) return "";
    const safe = Buffer.from(key, "utf8").toString("base64url");
    return path.join(this.persistDir, `${safe}.json`);
  }

  async get(key: string): Promise<R2ObjectLike | null> {
    let bytes = this.store.get(key);
    if (!bytes && this.persistDir) {
      const fp = this.filePath(key);
      if (fs.existsSync(fp)) {
        bytes = new Uint8Array(fs.readFileSync(fp));
        this.store.set(key, bytes);
      }
    }
    if (!bytes) return null;
    const copy = new Uint8Array(bytes);
    return {
      key,
      size: copy.byteLength,
      etag: sha256Hex(copy).slice(0, 16),
      body: new Blob([copy]).stream(),
      async arrayBuffer() {
        return copy.buffer.slice(copy.byteOffset, copy.byteOffset + copy.byteLength);
      },
    };
  }

  async put(
    key: string,
    value: ArrayBuffer | ArrayBufferView | ReadableStream | string,
    _options?: Record<string, unknown>,
  ): Promise<R2ObjectLike> {
    let bytes: Uint8Array;
    if (typeof value === "string") {
      bytes = new TextEncoder().encode(value);
    } else if (value instanceof ArrayBuffer) {
      bytes = new Uint8Array(value);
    } else if (ArrayBuffer.isView(value)) {
      bytes = new Uint8Array(value.buffer, value.byteOffset, value.byteLength);
    } else {
      bytes = new Uint8Array(await new Response(value).arrayBuffer());
    }
    const copy = new Uint8Array(bytes);
    this.store.set(key, copy);
    if (this.persistDir) {
      fs.writeFileSync(this.filePath(key), copy);
      fs.writeFileSync(this.metaPath(key), JSON.stringify({ key, size: copy.byteLength }));
    }
    return {
      key,
      size: copy.byteLength,
      etag: sha256Hex(copy).slice(0, 16),
      async arrayBuffer() {
        return copy.buffer.slice(copy.byteOffset, copy.byteOffset + copy.byteLength);
      },
    };
  }

  async delete(key: string | string[]): Promise<void> {
    const keys = Array.isArray(key) ? key : [key];
    for (const k of keys) {
      this.store.delete(k);
      if (this.persistDir) {
        const fp = this.filePath(k);
        const mp = this.metaPath(k);
        if (fs.existsSync(fp)) fs.unlinkSync(fp);
        if (fs.existsSync(mp)) fs.unlinkSync(mp);
      }
    }
  }

  async list(options?: { prefix?: string; cursor?: string; limit?: number }) {
    const prefix = options?.prefix ?? "";
    if (this.persistDir) {
      for (const file of fs.readdirSync(this.persistDir)) {
        if (!file.endsWith(".json")) continue;
        const meta = JSON.parse(fs.readFileSync(path.join(this.persistDir, file), "utf8")) as { key: string };
        if (!this.store.has(meta.key)) {
          const fp = this.filePath(meta.key);
          if (fs.existsSync(fp)) this.store.set(meta.key, new Uint8Array(fs.readFileSync(fp)));
        }
      }
    }
    const objects = [...this.store.entries()]
      .filter(([key]) => key.startsWith(prefix))
      .slice(0, options?.limit ?? 1000)
      .map(([key, bytes]) => ({
        key,
        size: bytes.byteLength,
        etag: sha256Hex(bytes).slice(0, 16),
      }));
    return { objects, truncated: false };
  }
}

export interface LocalTestHarness {
  env: Env;
  db: LocalDbState;
  telemetry: { supabaseSubrequests: number; r2Operations: number; resetCounters: () => void };
  handleAuthHttp: (request: Request) => Promise<Response>;
  resetToDemoSeed: () => void;
  resetEmpty: () => void;
  seedAuthUser: (email: string, password?: string, displayName?: string) => string;
}

export function createLocalTestHarness(options?: { dataDir?: string; seeded?: boolean }): LocalTestHarness {
  const dataDir = options?.dataDir;
  const statePath = dataDir ? path.join(dataDir, "state.json") : undefined;
  if (dataDir) fs.mkdirSync(dataDir, { recursive: true });

  const attachmentsBucket = new LocalR2Bucket(dataDir ? path.join(dataDir, "r2-attachments") : undefined);
  const backupsBucket = new LocalR2Bucket(dataDir ? path.join(dataDir, "r2-backups") : undefined);

  let db: LocalDbState = statePath && fs.existsSync(statePath)
    ? JSON.parse(fs.readFileSync(statePath, "utf8")) as LocalDbState
    : emptyDb();

  const telemetry = {
    supabaseSubrequests: 0,
    r2Operations: 0,
    resetCounters() {
      telemetry.supabaseSubrequests = 0;
      telemetry.r2Operations = 0;
    },
  };

  function wrapBucket(bucket: LocalR2Bucket): R2BucketLike {
    return {
      async get(key) { telemetry.r2Operations += 1; return bucket.get(key); },
      async put(key, val, opt) { telemetry.r2Operations += 1; return bucket.put(key, val, opt); },
      async delete(key) { telemetry.r2Operations += 1; return bucket.delete(key); },
      async list(opt) { telemetry.r2Operations += 1; return bucket.list(opt); },
    };
  }

  function persist() {
    if (statePath) fs.writeFileSync(statePath, JSON.stringify(db, null, 2));
  }

  function seedWorkspaceDefaults(workspaceId: string, actorId: string, workspaceName: string) {
    for (const role of ["editor", "viewer"] as const) {
      for (const mod of allModules) {
        for (const act of allActions) {
          const allowed = role === "viewer" ? act === "view" : act === "view" || act === "create" || act === "update";
          db.role_permissions.push({
            workspace_id: workspaceId,
            role,
            module: mod,
            action: act,
            allowed,
            updated_by: actorId,
            updated_at: nowIso(),
          });
        }
      }
    }
    db.building_profile.push({
      id: crypto.randomUUID(),
      workspace_id: workspaceId,
      name: workspaceName,
      address: null,
      total_floors: null,
      basement_floors: null,
      operator_company: null,
      hotline: null,
      website: null,
      notes: null,
      created_by: actorId,
      updated_by: actorId,
      created_at: nowIso(),
      updated_at: nowIso(),
      deleted_at: null,
      deleted_by: null,
    });
    for (const kind of ["maintenance", "operation", "board"] as const) {
      db.funds.push({
        id: crypto.randomUUID(),
        workspace_id: workspaceId,
        kind,
        opening_balance: 0,
        opening_balance_date: todayVnIso(),
        notes: null,
        created_by: actorId,
        updated_by: actorId,
        created_at: nowIso(),
        updated_at: nowIso(),
        deleted_at: null,
        deleted_by: null,
      });
    }
    const defaultCatalogs: Array<[string, string, string[]]> = [
      ["task_category", "Kỹ thuật", []],
      ["task_category", "Vận hành", []],
      ["task_category", "Tài chính", []],
      ["task_category", "BQT", []],
      ["task_category", "Cư dân", []],
      ["task_category", "Nhà cung cấp", []],
      ["task_category", "Kiểm tra", []],
      ["task_category", "Khác", []],
      ["system_category", "Hệ thống điện", []],
      ["system_category", "Cấp nước", []],
      ["system_category", "Thoát nước", []],
      ["system_category", "PCCC & Báo cháy", []],
      ["system_category", "Thang máy", []],
      ["system_category", "Thông gió & HVAC", []],
      ["system_category", "CCTV & An ninh", []],
      ["system_category", "Máy phát điện & BMS", []],
      ["finance_expense_category", "Sửa chữa kỹ thuật", []],
      ["finance_expense_category", "Vệ sinh & Cảnh quan", []],
      ["finance_expense_category", "Phụ cấp & Hoạt động BQT", []],
      ["finance_income_category", "Phí quản lý / Đóng góp", []],
      ["finance_income_category", "Lãi tiền gửi / Thu khác", []],
      ["maintenance_category", "Bảo trì định kỳ", []],
      ["maintenance_category", "Thay thế thiết bị", []],
      ["inspection_template", "Tầng hầm", ["Kiểm tra chống thấm & rò rỉ nước", "Kiểm tra hệ thống chiếu sáng & thoát hiểm", "Kiểm tra quạt thông gió tầng hầm", "Kiểm tra PCCC & bình chữa cháy"]],
      ["inspection_template", "Thang máy", ["Kiểm tra vận hành êm ái & dừng tầng", "Kiểm tra đèn, quạt, intercom cứu hộ", "Kiểm tra tem kiểm định còn hạn"]],
      ["inspection_template", "Phòng kỹ thuật", ["Kiểm tra tủ điện tổng & nhiệt độ phòng", "Kiểm tra máy bơm nước & đồng hồ áp suất", "Kiểm tra nhật ký vận hành ca trực"]],
      ["inspection_template", "PCCC", ["Kiểm tra tủ trung tâm báo cháy", "Kiểm tra áp lực họng nước vách tường", "Kiểm tra cửa chống cháy & lối thoát nạn"]],
      ["inspection_template", "Vệ sinh & Khu vực chung", ["Kiểm tra sảnh lễ tân & hành lang các tầng", "Kiểm tra nhà rác & phân loại rác", "Kiểm tra khuôn viên & sân chơi"]],
    ];
    defaultCatalogs.forEach(([catalog_kind, name, items], idx) => {
      db.workspace_catalogs.push({
        id: crypto.randomUUID(),
        workspace_id: workspaceId,
        catalog_kind,
        name,
        items,
        sort_order: idx + 1,
        active: true,
        created_by: actorId,
        updated_by: actorId,
        created_at: nowIso(),
        updated_at: nowIso(),
        deleted_at: null,
        deleted_by: null,
      });
    });
  }

  function bootstrapOwner(ownerUserId: string, workspaceName: string): string {
    const user = db.auth_users.find((u) => u.id === ownerUserId);
    if (!user) throw new Error("Owner Auth user does not exist");
    if (db.workspaces.length > 0) throw new Error("Initial workspace has already been provisioned");
    const wsId = crypto.randomUUID();
    db.workspaces.push({
      id: wsId,
      name: workspaceName.trim(),
      timezone: "Asia/Ho_Chi_Minh",
      created_by: ownerUserId,
      created_at: nowIso(),
      updated_at: nowIso(),
    });
    db.workspace_members.push({
      workspace_id: wsId,
      user_id: ownerUserId,
      role: "owner",
      status: "active",
      invited_by: null,
      joined_at: nowIso(),
      updated_at: nowIso(),
    });
    seedWorkspaceDefaults(wsId, ownerUserId, workspaceName.trim());
    db.audit_events.push({
      id: crypto.randomUUID(),
      workspace_id: wsId,
      actor_id: ownerUserId,
      event_type: "workspace.owner_bootstrapped",
      target_type: "workspace",
      target_id: wsId,
      created_at: nowIso(),
    });
    persist();
    return wsId;
  }

  function seedAuthUser(email: string, password = TEST_PASSWORD, displayName?: string): string {
    const existing = db.auth_users.find((u) => u.email.toLowerCase() === email.trim().toLowerCase());
    if (existing) return existing.id;
    const id = crypto.randomUUID();
    db.auth_users.push({
      id,
      email: email.trim().toLowerCase(),
      password,
      display_name: displayName ?? email.split("@")[0],
    });
    persist();
    return id;
  }

  function resetEmpty() {
    db = emptyDb();
    persist();
  }

  function resetToDemoSeed() {
    db = emptyDb();
    const ownerId = seedAuthUser("owner@bqt.local", TEST_PASSWORD, "Trưởng BQT (Owner)");
    const adminId = seedAuthUser("admin@bqt.local", TEST_PASSWORD, "Phó BQT (Admin)");
    const editorId = seedAuthUser("editor@bqt.local", TEST_PASSWORD, "Thành viên kỹ thuật (Editor)");
    const viewerId = seedAuthUser("viewer@bqt.local", TEST_PASSWORD, "Thành viên quan sát (Viewer)");
    seedAuthUser("outsider@bqt.local", TEST_PASSWORD, "Tài khoản ngoài (Chưa tham gia)");

    const wsId = bootstrapOwner(ownerId, "Chung cư Sunrise Riverside");
    for (const [uid, role] of [[adminId, "admin"], [editorId, "editor"], [viewerId, "viewer"]] as const) {
      db.workspace_members.push({
        workspace_id: wsId,
        user_id: uid,
        role,
        status: "active",
        invited_by: ownerId,
        joined_at: nowIso(),
        updated_at: nowIso(),
      });
    }

    // Update building profile
    const bp = db.building_profile[0];
    bp.address = "128 Nguyễn Hữu Thọ, Nhà Bè, TP.HCM";
    bp.total_floors = 20;
    bp.basement_floors = 2;
    bp.operator_company = "Savills Việt Nam (BQL)";
    bp.hotline = "028-3888-9999";
    bp.website = "https://sunrise-bqt.local";

    // Towers & Floors
    const towerAId = crypto.randomUUID();
    const towerBId = crypto.randomUUID();
    db.towers.push(
      {
        id: towerAId,
        workspace_id: wsId,
        code: "A",
        total_floors: 20,
        apartment_floors: 18,
        basement_floors: 2,
        residential_area_sqm: 18500,
        service_area_sqm: 2200,
        community_area_sqm: 650,
        notes: "Tháp A hướng sông",
        created_by: ownerId,
        updated_by: ownerId,
        created_at: nowIso(),
        updated_at: nowIso(),
        deleted_at: null,
        deleted_by: null,
      },
      {
        id: towerBId,
        workspace_id: wsId,
        code: "B",
        total_floors: 18,
        apartment_floors: 16,
        basement_floors: 2,
        residential_area_sqm: 15200,
        service_area_sqm: 1800,
        community_area_sqm: 480,
        notes: "Tháp B mặt nội khu",
        created_by: ownerId,
        updated_by: ownerId,
        created_at: nowIso(),
        updated_at: nowIso(),
        deleted_at: null,
        deleted_by: null,
      },
    );

    const floorMap = new Map<string, string>();
    for (const [tId, maxFloor] of [[towerAId, 20], [towerBId, 18]] as const) {
      for (let f = 1; f <= maxFloor; f += 1) {
        const fid = crypto.randomUUID();
        floorMap.set(`${tId}:${f}`, fid);
        db.floors.push({
          id: fid,
          workspace_id: wsId,
          tower_id: tId,
          floor_number: f,
          floor_label: `Tầng ${f}`,
          notes: null,
          created_by: ownerId,
          updated_by: ownerId,
          created_at: nowIso(),
          updated_at: nowIso(),
          deleted_at: null,
          deleted_by: null,
        });
      }
    }

    // Stacks
    const stackA01 = crypto.randomUUID();
    const stackA05 = crypto.randomUUID();
    const stackB02 = crypto.randomUUID();
    db.apartment_stacks.push(
      { id: stackA01, workspace_id: wsId, tower_id: towerAId, stack_number: 1, apartment_type: "2BR", area_sqm: 72.5, layout_object_key: null, notes: "Căn góc Đông Nam", created_by: ownerId, updated_by: ownerId, created_at: nowIso(), updated_at: nowIso(), deleted_at: null, deleted_by: null },
      { id: stackA05, workspace_id: wsId, tower_id: towerAId, stack_number: 5, apartment_type: "3BR", area_sqm: 98.0, layout_object_key: null, notes: "Căn 3 phòng ngủ view sông", created_by: ownerId, updated_by: ownerId, created_at: nowIso(), updated_at: nowIso(), deleted_at: null, deleted_by: null },
      { id: stackB02, workspace_id: wsId, tower_id: towerBId, stack_number: 2, apartment_type: "1BR", area_sqm: 51.0, layout_object_key: null, notes: null, created_by: ownerId, updated_by: ownerId, created_at: nowIso(), updated_at: nowIso(), deleted_at: null, deleted_by: null },
    );

    // Apartments across all 5 statuses
    const apt1205AId = crypto.randomUUID();
    db.apartments.push(
      {
        id: apt1205AId, workspace_id: wsId, tower_id: towerAId, floor_id: floorMap.get(`${towerAId}:12`)!, stack_id: stackA05,
        apartment_number: 5, apartment_code: "1205-A", status: "owner_occupied",
        apartment_type_override: null, area_sqm_override: null,
        contact_name: "Nguyễn Văn An", contact_phone: "0901234567", contact_email: "an.nguyen@example.com", contact_notes: "Thành viên tổ dân phố",
        handover_date: "2024-06-15", notes: null, created_by: ownerId, updated_by: ownerId, created_at: nowIso(), updated_at: nowIso(), deleted_at: null, deleted_by: null,
      },
      {
        id: crypto.randomUUID(), workspace_id: wsId, tower_id: towerAId, floor_id: floorMap.get(`${towerAId}:3`)!, stack_id: stackA01,
        apartment_number: 1, apartment_code: "0301-A", status: "rented",
        apartment_type_override: null, area_sqm_override: null,
        contact_name: "Trần Thị Bình", contact_phone: "0912345678", contact_email: null, contact_notes: "Hợp đồng thuê 1 năm",
        handover_date: "2024-05-01", notes: null, created_by: ownerId, updated_by: ownerId, created_at: nowIso(), updated_at: nowIso(), deleted_at: null, deleted_by: null,
      },
      {
        id: crypto.randomUUID(), workspace_id: wsId, tower_id: towerBId, floor_id: floorMap.get(`${towerBId}:8`)!, stack_id: stackB02,
        apartment_number: 2, apartment_code: "0802-B", status: "vacant",
        apartment_type_override: "Studio", area_sqm_override: 49.5,
        contact_name: "Lê Minh Hoàng", contact_phone: "0988777666", contact_email: null, contact_notes: "Liên hệ cũ lưu lại khi để trống",
        handover_date: "2024-08-10", notes: "Đã nhận nhà nhưng chưa ở", created_by: ownerId, updated_by: ownerId, created_at: nowIso(), updated_at: nowIso(), deleted_at: null, deleted_by: null,
      },
      {
        id: crypto.randomUUID(), workspace_id: wsId, tower_id: towerBId, floor_id: floorMap.get(`${towerBId}:15`)!, stack_id: stackB02,
        apartment_number: 2, apartment_code: "1502-B", status: "not_handed_over",
        apartment_type_override: null, area_sqm_override: null,
        contact_name: null, contact_phone: null, contact_email: null, contact_notes: null,
        handover_date: null, notes: null, created_by: ownerId, updated_by: ownerId, created_at: nowIso(), updated_at: nowIso(), deleted_at: null, deleted_by: null,
      },
      {
        id: crypto.randomUUID(), workspace_id: wsId, tower_id: towerAId, floor_id: floorMap.get(`${towerAId}:5`)!, stack_id: stackA01,
        apartment_number: 1, apartment_code: "0501-A", status: "unknown",
        apartment_type_override: null, area_sqm_override: null,
        contact_name: null, contact_phone: null, contact_email: null, contact_notes: null,
        handover_date: null, notes: "Cần xác minh tình trạng cư trú", created_by: ownerId, updated_by: ownerId, created_at: nowIso(), updated_at: nowIso(), deleted_at: null, deleted_by: null,
      },
    );

    // Management board members
    db.management_board_members.push(
      { id: crypto.randomUUID(), workspace_id: wsId, full_name: "Nguyễn Văn An", position: "Trưởng ban", phone: "0901234567", email: "an.nguyen@example.com", apartment_id: apt1205AId, start_date: "2025-01-01", end_date: null, active: true, notes: "Phụ trách chung & kỹ thuật", created_by: ownerId, updated_by: ownerId, created_at: nowIso(), updated_at: nowIso(), deleted_at: null, deleted_by: null },
      { id: crypto.randomUUID(), workspace_id: wsId, full_name: "Phạm Thu Hà", position: "Phó ban", phone: "0903456789", email: "ha.pham@example.com", apartment_id: null, start_date: "2025-01-01", end_date: null, active: true, notes: "Phụ trách tài chính & cư dân", created_by: ownerId, updated_by: ownerId, created_at: nowIso(), updated_at: nowIso(), deleted_at: null, deleted_by: null },
    );

    // Finance
    const opFund = db.funds.find((f) => f.kind === "operation")!;
    const boardFund = db.funds.find((f) => f.kind === "board")!;
    opFund.opening_balance = 450_000_000;
    opFund.opening_balance_date = `${todayVnIso().slice(0, 4)}-01-01`;
    boardFund.opening_balance = 35_000_000;
    boardFund.opening_balance_date = `${todayVnIso().slice(0, 4)}-01-01`;

    const yr = Number(todayVnIso().slice(0, 4));
    db.maintenance_limits.push({
      id: crypto.randomUUID(),
      workspace_id: wsId,
      year: yr,
      annual_limit: 600_000_000,
      source_notes: `Nghị quyết hội nghị nhà chung cư năm ${yr}`,
      created_by: ownerId,
      updated_by: ownerId,
      created_at: nowIso(),
      updated_at: nowIso(),
      deleted_at: null,
      deleted_by: null,
    });

    const sysPumpId = crypto.randomUUID();
    const sysLiftId = crypto.randomUUID();
    db.technical_systems.push(
      { id: sysPumpId, workspace_id: wsId, name: "Hệ thống bơm cấp nước Tháp A", category: "Cấp nước", location: "Tầng hầm B2 - Tháp A", status: "active", notes: "2 bơm biến tần chính", created_by: ownerId, updated_by: ownerId, created_at: nowIso(), updated_at: nowIso(), deleted_at: null, deleted_by: null },
      { id: sysLiftId, workspace_id: wsId, name: "Cụm thang máy Mitsubishi Tháp A", category: "Thang máy", location: "Sảnh lõi A", status: "under_maintenance", notes: "Đang theo dõi cửa tầng 12", created_by: ownerId, updated_by: ownerId, created_at: nowIso(), updated_at: nowIso(), deleted_at: null, deleted_by: null },
    );

    const assetPumpId = crypto.randomUUID();
    const assetLiftId = crypto.randomUUID();
    db.assets.push(
      { id: assetPumpId, workspace_id: wsId, system_id: sysPumpId, name: "Bơm tăng áp Grundfos P01", asset_code: "PUMP-A-01", location: "Phòng bơm B2", manufacturer_model: "Grundfos CR 32-4", serial_number: "GF-2024-8891", vendor: "Cơ điện Minh Phát", purchase_date: "2024-03-10", warranty_until: "2027-03-10", warranty_contract: "HD-BT-2024-09", status: "active", notes: null, created_by: ownerId, updated_by: ownerId, created_at: nowIso(), updated_at: nowIso(), deleted_at: null, deleted_by: null },
      { id: assetLiftId, workspace_id: wsId, system_id: sysLiftId, name: "Thang máy khách A2", asset_code: "LIFT-A-02", location: "Tháp A", manufacturer_model: "Mitsubishi Nexiez", serial_number: "MT-2023-442", vendor: "Thang máy Phương Đông", purchase_date: "2023-11-01", warranty_until: "2026-11-01", warranty_contract: "HD-TM-2025", status: "under_maintenance", notes: "Kiểm định định kỳ mỗi năm", created_by: ownerId, updated_by: ownerId, created_at: nowIso(), updated_at: nowIso(), deleted_at: null, deleted_by: null },
    );

    const txOpIn = crypto.randomUUID();
    const txOpOut = crypto.randomUUID();
    db.fund_transactions.push(
      { id: txOpIn, workspace_id: wsId, fund_id: opFund.id, transaction_type: "income", amount: 185_000_000, transaction_date: todayVnIso(-5), source_or_purpose: "Thu phí quản lý tháng hiện tại", category: "Phí quản lý / Đóng góp", description: "BQL chuyển khoản đối soát đợt 1", notes: null, created_by: ownerId, updated_by: ownerId, created_at: nowIso(-50000), updated_at: nowIso(-50000), deleted_at: null, deleted_by: null },
      { id: txOpOut, workspace_id: wsId, fund_id: opFund.id, transaction_type: "expense", amount: 42_500_000, transaction_date: todayVnIso(-2), source_or_purpose: "Thanh toán điện chiếu sáng & bơm khu chung", category: "Sửa chữa kỹ thuật", description: "Hóa đơn EVN kỳ gần nhất", notes: null, created_by: adminId, updated_by: adminId, created_at: nowIso(-20000), updated_at: nowIso(-20000), deleted_at: null, deleted_by: null },
      { id: crypto.randomUUID(), workspace_id: wsId, fund_id: boardFund.id, transaction_type: "expense", amount: 6_000_000, transaction_date: todayVnIso(-3), source_or_purpose: "Phụ cấp họp BQT tháng", category: "Phụ cấp & Hoạt động BQT", description: "Chi theo quy chế tài chính BQT", notes: null, created_by: adminId, updated_by: adminId, created_at: nowIso(-30000), updated_at: nowIso(-30000), deleted_at: null, deleted_by: null },
    );

    db.maintenance_spending.push(
      { id: crypto.randomUUID(), workspace_id: wsId, title: "Thay cáp tải thang máy A2", purpose: "Thay thế định kỳ theo khuyến cáo kiểm định", amount: 145_000_000, spending_date: todayVnIso(-10), category: "Thay thế thiết bị", vendor: "Thang máy Phương Đông", tower_id: towerAId, system_id: sysLiftId, asset_id: assetLiftId, status: "spent", notes: "Đã nghiệm thu bàn giao", created_by: ownerId, updated_by: ownerId, created_at: nowIso(), updated_at: nowIso(), deleted_at: null, deleted_by: null },
      { id: crypto.randomUUID(), workspace_id: wsId, title: "Chống thấm bể nước ngầm B2", purpose: "Dự toán hạng mục Q4", amount: 85_000_000, spending_date: todayVnIso(15), category: "Bảo trì định kỳ", vendor: "Sika Xây Dựng", tower_id: towerAId, system_id: sysPumpId, asset_id: null, status: "planned", notes: "Đang lấy 3 báo giá so sánh", created_by: adminId, updated_by: adminId, created_at: nowIso(), updated_at: nowIso(), deleted_at: null, deleted_by: null },
    );

    const issueLeakId = crypto.randomUUID();
    const issueLiftId = crypto.randomUUID();
    db.issues.push(
      { id: issueLeakId, workspace_id: wsId, title: "Rò rỉ đường ống cấp nước hầm B2", description: "Nước thấm nhẹ tại khớp nối van chính gần bơm P01", category: "Cấp thoát nước", location: "Tầng hầm B2 - Tháp A", source: "personal_observation", responsible_party: "Kỹ thuật BQL", resolution_details: null, notes: "Đã kê khay hứng tạm", priority: "high", status: "in_progress", system_id: sysPumpId, asset_id: assetPumpId, apartment_id: null, inspection_item_id: null, reported_at: nowIso(-86400000), resolved_at: null, created_by: editorId, updated_by: editorId, created_at: nowIso(), updated_at: nowIso(), deleted_at: null, deleted_by: null },
      { id: issueLiftId, workspace_id: wsId, title: "Cửa thang máy A2 tầng 12 đóng hơi rung", description: "Cư dân phản ánh có tiếng kêu nhẹ khi đóng cửa", category: "Thang máy", location: "Tầng 12 - Tháp A", source: "resident_feedback", responsible_party: "Thang máy Phương Đông", resolution_details: null, notes: null, priority: "medium", status: "open", system_id: sysLiftId, asset_id: assetLiftId, apartment_id: apt1205AId, inspection_item_id: null, reported_at: nowIso(-3600000), resolved_at: null, created_by: adminId, updated_by: adminId, created_at: nowIso(), updated_at: nowIso(), deleted_at: null, deleted_by: null },
    );

    const maintId = crypto.randomUUID();
    db.maintenance_records.push({
      id: maintId, workspace_id: wsId, asset_id: assetPumpId, system_id: sysPumpId, issue_id: issueLeakId, tower_id: towerAId,
      title: "Bảo dưỡng & siết lại mặt bích bơm P01", scheduled_at: todayVnIso(2), completed_at: null, recurrence: "quarterly",
      vendor: "Cơ điện Minh Phát", cost: 4_500_000, status: "planned", notes: "Kết hợp thay gioăng cao su",
      created_by: editorId, updated_by: editorId, created_at: nowIso(), updated_at: nowIso(), deleted_at: null, deleted_by: null,
    });

    // Tasks: overdue, due today, high priority, completed
    db.tasks.push(
      {
        id: crypto.randomUUID(), workspace_id: wsId, title: "Kiểm tra áp lực van PCCC tầng hầm B2", description: "Đối chiếu đồng hồ áp lực từng trục",
        category: "Kỹ thuật", priority: "high", status: "in_progress", start_date: todayVnIso(-5), due_date: todayVnIso(-1),
        completed_at: null, assigned_to: editorId, related_apartment_id: null, related_issue_id: issueLeakId, related_asset_id: assetPumpId,
        related_transaction_id: null, related_maintenance_id: maintId, notes: "Báo cáo lại trong nhóm BQT",
        created_by: ownerId, updated_by: ownerId, created_at: nowIso(-5000), updated_at: nowIso(-5000), deleted_at: null, deleted_by: null,
      },
      {
        id: crypto.randomUUID(), workspace_id: wsId, title: "Soát xét báo giá chống thấm bể nước ngầm", description: "So sánh 3 nhà thầu",
        category: "Tài chính", priority: "high", status: "todo", start_date: todayVnIso(-1), due_date: todayVnIso(0),
        completed_at: null, assigned_to: adminId, related_apartment_id: null, related_issue_id: null, related_asset_id: null,
        related_transaction_id: txOpOut, related_maintenance_id: null, notes: null,
        created_by: ownerId, updated_by: ownerId, created_at: nowIso(-4000), updated_at: nowIso(-4000), deleted_at: null, deleted_by: null,
      },
      {
        id: crypto.randomUUID(), workspace_id: wsId, title: "Gửi thông báo lịch bảo trì thang máy A2", description: "Dán bảng tin sảnh và gửi nhóm cư dân",
        category: "Cư dân", priority: "medium", status: "waiting", start_date: todayVnIso(0), due_date: todayVnIso(3),
        completed_at: null, assigned_to: ownerId, related_apartment_id: apt1205AId, related_issue_id: issueLiftId, related_asset_id: assetLiftId,
        related_transaction_id: null, related_maintenance_id: null, notes: null,
        created_by: adminId, updated_by: adminId, created_at: nowIso(-3000), updated_at: nowIso(-3000), deleted_at: null, deleted_by: null,
      },
    );

    // Inspection + items
    const inspId = crypto.randomUUID();
    db.inspections.push({
      id: inspId, workspace_id: wsId, title: "Kiểm tra tầng hầm B1-B2 định kỳ tuần", template_name: "Tầng hầm",
      area_location: "Tầng hầm Tháp A", tower_id: towerAId, inspected_at: todayVnIso(), status: "in_progress",
      notes: "Đi kiểm tra cùng kỹ thuật trưởng BQL", created_by: editorId, updated_by: editorId, created_at: nowIso(), updated_at: nowIso(), deleted_at: null, deleted_by: null,
    });
    db.inspection_items.push(
      { id: crypto.randomUUID(), workspace_id: wsId, inspection_id: inspId, title: "Kiểm tra chống thấm & rò rỉ nước", result: "failed", notes: "Ẩm chân vách trục 03", sort_order: 1, related_issue_id: null, created_by: editorId, updated_by: editorId, created_at: nowIso(), updated_at: nowIso(), deleted_at: null, deleted_by: null },
      { id: crypto.randomUUID(), workspace_id: wsId, inspection_id: inspId, title: "Kiểm tra hệ thống chiếu sáng & thoát hiểm", result: "passed", notes: "Đèn exit sáng đủ", sort_order: 2, related_issue_id: null, created_by: editorId, updated_by: editorId, created_at: nowIso(), updated_at: nowIso(), deleted_at: null, deleted_by: null },
      { id: crypto.randomUUID(), workspace_id: wsId, inspection_id: inspId, title: "Kiểm tra quạt thông gió tầng hầm", result: "follow_up", notes: "Quạt #2 hơi ồn", sort_order: 3, related_issue_id: null, created_by: editorId, updated_by: editorId, created_at: nowIso(), updated_at: nowIso(), deleted_at: null, deleted_by: null },
    );

    // Quick capture draft
    db.quick_capture_drafts.push({
      id: crypto.randomUUID(), workspace_id: wsId, kind: "note",
      title: "Đèn hành lang tầng 9 Tháp B nhấp nháy",
      content: "Ghi nhanh khi đi kiểm tra buổi tối, cần nhắc BQL thay bóng.",
      status: "draft", converted_entity_type: null, converted_entity_id: null,
      created_by: editorId, updated_by: editorId, created_at: nowIso(), updated_at: nowIso(), deleted_at: null, deleted_by: null,
    });

    persist();
  }

  if (options?.seeded !== false && db.workspaces.length === 0) {
    resetToDemoSeed();
  }

  function resolveSession(authHeader: string | null): { isServiceRole: boolean; user?: LocalAuthUser } {
    const token = authHeader?.replace(/^Bearer\s+/i, "") ?? "";
    if (!token) throw { status: 401, message: "Missing token" };
    if (token === LOCAL_SERVICE_KEY) return { isServiceRole: true };
    const sess = db.sessions.find((s) => s.access_token === token && s.expires_at > Math.floor(Date.now() / 1000));
    if (!sess) throw { status: 401, message: "Invalid or expired token" };
    const user = db.auth_users.find((u) => u.id === sess.user_id);
    if (!user) throw { status: 401, message: "User not found" };
    return { isServiceRole: false, user };
  }

  function isWorkspaceMember(wsId: string, userId: string): Record<string, unknown> | undefined {
    return db.workspace_members.find((m) => m.workspace_id === wsId && m.user_id === userId && m.status === "active");
  }

  function hasPermission(wsId: string, userId: string, mod: string, act: string): boolean {
    const member = isWorkspaceMember(wsId, userId);
    if (!member) return false;
    if (member.role === "owner" || member.role === "admin") return true;
    const rule = db.role_permissions.find(
      (rp) => rp.workspace_id === wsId && rp.role === member.role && rp.module === mod && rp.action === act,
    );
    return Boolean(rule?.allowed);
  }

  function isAdmin(wsId: string, userId: string): boolean {
    const member = isWorkspaceMember(wsId, userId);
    return member?.role === "owner" || member?.role === "admin";
  }

  function parseFilterValue(raw: string): { op: string; val: string } {
    const idx = raw.indexOf(".");
    if (idx === -1) return { op: "eq", val: raw };
    return { op: raw.slice(0, idx), val: raw.slice(idx + 1) };
  }

  function matchesFilters(row: Record<string, unknown>, params: URLSearchParams): boolean {
    for (const [key, raw] of params.entries()) {
      if (["select", "order", "limit", "offset", "on_conflict"].includes(key)) continue;
      const { op, val } = parseFilterValue(raw);
      const cell = row[key];
      if (op === "eq") {
        if (val === "true") { if (cell !== true) return false; }
        else if (val === "false") { if (cell !== false) return false; }
        else if (String(cell ?? "") !== val) return false;
      } else if (op === "is") {
        if (val === "null" && cell !== null && cell !== undefined) return false;
        if (val === "not.null" && (cell === null || cell === undefined)) return false;
      } else if (op === "ilike") {
        const needle = val.replace(/\*/g, "").toLowerCase();
        if (!String(cell ?? "").toLowerCase().includes(needle)) return false;
      } else if (op === "in") {
        const inner = val.replace(/^\(|\)$/g, "");
        const allowed = new Set(inner ? inner.split(",") : []);
        if (!allowed.has(String(cell ?? ""))) return false;
      } else if (op === "lt") {
        if (!(String(cell ?? "") < val)) return false;
      } else if (op === "lte") {
        if (!(String(cell ?? "") <= val)) return false;
      } else if (op === "gt") {
        if (!(String(cell ?? "") > val)) return false;
      } else if (op === "gte") {
        if (!(String(cell ?? "") >= val)) return false;
      }
    }
    return true;
  }

  function applyRlsSelect(table: TableName, row: Record<string, unknown>, userId: string): boolean {
    if (table === "workspaces") return Boolean(isWorkspaceMember(String(row.id), userId));
    if (table === "workspace_members") return row.user_id === userId || Boolean(isWorkspaceMember(String(row.workspace_id), userId));
    if (table === "role_permissions") return Boolean(isWorkspaceMember(String(row.workspace_id), userId));
    if (table === "invitations" || table === "audit_events") return isAdmin(String(row.workspace_id), userId);
    if (table === "backup_jobs") return false;
    if (table === "workspace_catalogs") return row.deleted_at == null && Boolean(isWorkspaceMember(String(row.workspace_id), userId));
    if (table === "quick_capture_drafts") {
      return row.deleted_at == null && (
        hasPermission(String(row.workspace_id), userId, "tasks", "view") ||
        hasPermission(String(row.workspace_id), userId, "operations", "view")
      );
    }
    const mod = domainTableModules[table];
    if (!mod) return false;
    return row.deleted_at == null && hasPermission(String(row.workspace_id), userId, mod, "view");
  }

  function applySort(rows: Array<Record<string, unknown>>, orderParam: string | null): Array<Record<string, unknown>> {
    if (!orderParam) return rows;
    const clauses = orderParam.split(",").map((part) => {
      const [col, dir, nulls] = part.trim().split(".");
      return { col, desc: dir === "desc", nullsLast: nulls === "nullslast" };
    });
    return [...rows].sort((a, b) => {
      for (const c of clauses) {
        const av = a[c.col];
        const bv = b[c.col];
        if (av == null && bv == null) continue;
        if (av == null) return c.nullsLast ? 1 : -1;
        if (bv == null) return c.nullsLast ? -1 : 1;
        const cmp = String(av).localeCompare(String(bv));
        if (cmp !== 0) return c.desc ? -cmp : cmp;
      }
      return 0;
    });
  }

  function handleFinanceSummaryRpc(wsId: string, year: number) {
    const vnToday = todayVnIso();
    const funds = db.funds
      .filter((f) => f.workspace_id === wsId && f.deleted_at == null && (f.kind === "operation" || f.kind === "board"))
      .sort((a, b) => String(a.kind).localeCompare(String(b.kind)))
      .map((f) => {
        const txs = db.fund_transactions
          .filter((t) => t.workspace_id === wsId && t.fund_id === f.id && t.deleted_at == null)
          .sort((a, b) => String(b.transaction_date).localeCompare(String(a.transaction_date)) || String(b.created_at).localeCompare(String(a.created_at)));
        const income = txs.filter((t) => t.transaction_type === "income").reduce((s, t) => s + Number(t.amount), 0);
        const expense = txs.filter((t) => t.transaction_type === "expense").reduce((s, t) => s + Number(t.amount), 0);
        const latest = txs[0]
          ? {
              id: txs[0].id,
              transactionType: txs[0].transaction_type,
              amount: txs[0].amount,
              transactionDate: txs[0].transaction_date,
              sourceOrPurpose: txs[0].source_or_purpose,
            }
          : null;
        return {
          id: f.id,
          kind: f.kind,
          openingBalance: f.opening_balance,
          openingBalanceDate: f.opening_balance_date,
          notes: f.notes ?? null,
          updatedAt: f.updated_at,
          totalIncome: income,
          totalExpense: expense,
          currentBalance: Number(f.opening_balance) + income - expense,
          latestTransaction: latest,
        };
      });
    const limitRow = db.maintenance_limits.find((m) => m.workspace_id === wsId && m.year === year && m.deleted_at == null);
    const annualLimit = Number(limitRow?.annual_limit ?? 0);
    const yearSpending = db.maintenance_spending.filter(
      (s) => s.workspace_id === wsId && s.deleted_at == null && String(s.spending_date).startsWith(`${year}-`),
    );
    const actualSpent = yearSpending.filter((s) => s.status === "spent").reduce((sum, s) => sum + Number(s.amount), 0);
    const planned = yearSpending.filter((s) => s.status === "planned").reduce((sum, s) => sum + Number(s.amount), 0);
    const usagePercent = annualLimit > 0 ? Math.round((actualSpent * 1000) / annualLimit) / 10 : 0;
    return {
      funds,
      maintenance: {
        annualLimit,
        actualSpent,
        planned,
        remainingLimit: annualLimit - actualSpent,
        usagePercent,
        year,
        asOf: vnToday,
      },
    };
  }

  function handleDashboardSummaryRpc(wsId: string) {
    const d = todayVnIso();
    const yr = Number(d.slice(0, 4));
    const towers = db.towers.filter((t) => t.workspace_id === wsId && t.deleted_at == null);
    const apts = db.apartments.filter((a) => a.workspace_id === wsId && a.deleted_at == null);
    const tasks = db.tasks.filter((t) => t.workspace_id === wsId && t.deleted_at == null);
    const activeTasks = tasks.filter((t) => ["todo", "in_progress", "waiting"].includes(String(t.status)));
    const priorityTasks = [...activeTasks]
      .sort((a, b) => {
        const rank = (t: Record<string, unknown>) => {
          const due = typeof t.due_date === "string" ? t.due_date : null;
          if (due && due < d) return 1;
          if (due && due === d) return 2;
          if (t.priority === "high") return 3;
          if (due) return 4;
          return 5;
        };
        return rank(a) - rank(b) || String(a.due_date ?? "9999").localeCompare(String(b.due_date ?? "9999"));
      })
      .slice(0, 5)
      .map((t) => ({
        id: t.id,
        title: t.title,
        status: t.status,
        priority: t.priority,
        due_date: t.due_date,
        category: t.category,
        is_overdue: typeof t.due_date === "string" && t.due_date < d,
        is_due_today: typeof t.due_date === "string" && t.due_date === d,
      }));
    const openIssuesList = db.issues.filter(
      (i) => i.workspace_id === wsId && i.deleted_at == null && ["open", "in_progress", "waiting"].includes(String(i.status)),
    );
    const prioWeight = (p: unknown) => (p === "high" ? 1 : p === "medium" ? 2 : 3);
    const priorityIssues = [...openIssuesList]
      .sort((a, b) => prioWeight(a.priority) - prioWeight(b.priority) || String(b.reported_at).localeCompare(String(a.reported_at)))
      .slice(0, 5)
      .map((i) => ({
        id: i.id,
        title: i.title,
        status: i.status,
        priority: i.priority,
        location: i.location ?? null,
        reported_at: i.reported_at,
      }));
    const recentActivity = db.audit_events
      .filter((e) => e.workspace_id === wsId)
      .sort((a, b) => String(b.created_at).localeCompare(String(a.created_at)))
      .slice(0, 8)
      .map((e) => ({
        id: e.id,
        eventType: e.event_type,
        targetType: e.target_type,
        targetId: e.target_id,
        createdAt: e.created_at,
      }));

    return {
      building: {
        towers: towers.length,
        apartments: apts.length,
        notHandedOver: apts.filter((a) => a.status === "not_handed_over").length,
        ownerOccupied: apts.filter((a) => a.status === "owner_occupied").length,
        rented: apts.filter((a) => a.status === "rented").length,
        vacant: apts.filter((a) => a.status === "vacant").length,
        unknown: apts.filter((a) => a.status === "unknown").length,
        residentialAreaSqm: towers.reduce((s, t) => s + Number(t.residential_area_sqm ?? 0), 0),
        serviceAreaSqm: towers.reduce((s, t) => s + Number(t.service_area_sqm ?? 0), 0),
        communityAreaSqm: towers.reduce((s, t) => s + Number(t.community_area_sqm ?? 0), 0),
      },
      tasks: {
        open: activeTasks.length,
        todo: tasks.filter((t) => t.status === "todo").length,
        inProgress: tasks.filter((t) => t.status === "in_progress").length,
        waiting: tasks.filter((t) => t.status === "waiting").length,
        completed: tasks.filter((t) => t.status === "completed").length,
        overdue: activeTasks.filter((t) => typeof t.due_date === "string" && t.due_date < d).length,
      },
      priorityTasks,
      openIssues: openIssuesList.length,
      priorityIssues,
      finance: handleFinanceSummaryRpc(wsId, yr),
      recentActivity,
    };
  }

  function handleSnapshotRpc(wsId: string, actorId: string) {
    const member = isWorkspaceMember(wsId, actorId);
    if (!member || (member.role !== "owner" && member.role !== "admin")) {
      throw { status: 400, message: "Owner/Admin membership required" };
    }
    const ws = db.workspaces.find((w) => w.id === wsId);
    if (!ws) throw { status: 404, message: "Workspace not found" };
    const tables: Record<string, unknown[]> = {};
    const tableList: TableName[] = [
      "building_profile", "towers", "floors", "apartment_stacks", "apartments", "management_board_members",
      "funds", "maintenance_limits", "maintenance_spending", "fund_transactions", "tasks",
      "technical_systems", "assets", "issues", "maintenance_records", "inspections", "inspection_items",
      "quick_capture_drafts", "workspace_catalogs", "attachments", "role_permissions", "audit_events",
    ];
    for (const tbl of tableList) {
      tables[tbl] = structuredClone(db[tbl].filter((row) => row.workspace_id === wsId));
    }
    return {
      schemaVersion: 2,
      workspaceId: wsId,
      createdAt: nowIso(),
      workspace: { id: ws.id, name: ws.name, timezone: ws.timezone },
      tables,
    };
  }

  function handleRestoreRpc(wsId: string, actorId: string, snapshot: Record<string, unknown>) {
    const member = isWorkspaceMember(wsId, actorId);
    if (!member || (member.role !== "owner" && member.role !== "admin")) {
      throw { status: 400, message: "Owner/Admin membership required" };
    }
    const ver = Number(snapshot.schemaVersion ?? 0);
    if ((ver !== 1 && ver !== 2) || snapshot.workspaceId !== wsId) {
      throw { status: 400, message: "Backup schema version or workspace does not match" };
    }
    const tables = snapshot.tables as Record<string, Array<Record<string, unknown>>>;
    const baseTables: TableName[] = [
      "building_profile", "towers", "floors", "apartment_stacks", "apartments", "management_board_members",
      "funds", "maintenance_limits", "maintenance_spending", "fund_transactions", "tasks",
      "technical_systems", "assets", "issues", "maintenance_records", "attachments",
    ];
    const v2Tables: TableName[] = ["inspections", "inspection_items", "quick_capture_drafts", "workspace_catalogs"];
    const replaceTables = ver === 2 ? [...baseTables, ...v2Tables] : baseTables;
    for (const tbl of replaceTables) {
      if (!Array.isArray(tables?.[tbl])) throw { status: 400, message: `Missing table ${tbl}` };
    }
    for (const tbl of replaceTables) {
      db[tbl] = [
        ...db[tbl].filter((row) => row.workspace_id !== wsId),
        ...structuredClone(tables[tbl]).map((row) => ({ ...row, workspace_id: wsId })),
      ];
    }
    db.audit_events.push({
      id: crypto.randomUUID(),
      workspace_id: wsId,
      actor_id: actorId,
      event_type: "workspace.restored",
      target_type: "backup",
      target_id: String(snapshot.createdAt ?? ""),
      created_at: nowIso(),
    });
    persist();
    return { restored: true, workspaceId: wsId, schemaVersion: ver };
  }

  function issueTokens(user: LocalAuthUser) {
    const access_token = `local_at_${crypto.randomBytes(24).toString("hex")}`;
    const refresh_token = `local_rt_${crypto.randomBytes(24).toString("hex")}`;
    const expiresIn = 3600;
    db.sessions.push({
      access_token,
      refresh_token,
      user_id: user.id,
      expires_at: Math.floor(Date.now() / 1000) + expiresIn,
    });
    persist();
    return {
      access_token,
      refresh_token,
      expires_in: expiresIn,
      token_type: "bearer",
      user: { id: user.id, email: user.email, user_metadata: { full_name: user.display_name } },
    };
  }

  async function handleAuthHttp(request: Request): Promise<Response> {
    const url = new URL(request.url);
    const p = url.pathname;
    if (p === "/auth/v1/token" && request.method === "POST") {
      const grantType = url.searchParams.get("grant_type");
      const body = await request.json() as Record<string, unknown>;
      if (grantType === "password") {
        const email = String(body.email ?? "").trim().toLowerCase();
        const password = String(body.password ?? "");
        const user = db.auth_users.find((u) => u.email === email && u.password === password);
        if (!user) return jsonRes({ error: "invalid_grant", error_description: "Email hoặc mật khẩu không đúng." }, 400);
        return jsonRes(issueTokens(user));
      }
      if (grantType === "refresh_token") {
        const rt = String(body.refresh_token ?? "");
        const sess = db.sessions.find((s) => s.refresh_token === rt);
        if (!sess) return jsonRes({ error: "invalid_grant", error_description: "Refresh token không hợp lệ." }, 400);
        const user = db.auth_users.find((u) => u.id === sess.user_id);
        if (!user) return jsonRes({ error: "invalid_grant", error_description: "Tài khoản không tồn tại." }, 400);
        return jsonRes(issueTokens(user));
      }
      return jsonRes({ error: "unsupported_grant_type" }, 400);
    }

    if (p === "/auth/v1/signup" && request.method === "POST") {
      const body = await request.json() as Record<string, unknown>;
      const email = String(body.email ?? "").trim().toLowerCase();
      const password = String(body.password ?? "");
      if (!email || password.length < 6) {
        return jsonRes({ msg: "Email và mật khẩu (tối thiểu 6 ký tự) là bắt buộc." }, 422);
      }
      if (db.auth_users.some((u) => u.email === email)) {
        return jsonRes({ msg: "Email này đã được đăng ký." }, 422);
      }
      const id = seedAuthUser(email, password);
      const user = db.auth_users.find((u) => u.id === id)!;
      return jsonRes(issueTokens(user), 200);
    }

    if (p === "/auth/v1/user" && request.method === "GET") {
      try {
        const auth = resolveSession(request.headers.get("authorization"));
        if (!auth.user) return jsonRes({ msg: "Invalid session" }, 401);
        return jsonRes({ id: auth.user.id, email: auth.user.email });
      } catch {
        return jsonRes({ msg: "Invalid session" }, 401);
      }
    }

    return jsonRes({ error: "not_found" }, 404);
  }

  async function internalSupabaseFetch(input: RequestInfo | URL, init?: RequestInit): Promise<Response> {
    telemetry.supabaseSubrequests += 1;
    const reqUrl = typeof input === "string" ? input : input instanceof URL ? input.toString() : input.url;
    const url = new URL(reqUrl);
    const method = (init?.method ?? "GET").toUpperCase();
    const headers = new Headers(init?.headers);
    const bodyText = typeof init?.body === "string" ? init.body : undefined;

    if (url.pathname.startsWith("/auth/v1/")) {
      return handleAuthHttp(new Request(reqUrl, { method, headers, body: bodyText }));
    }

    let auth: { isServiceRole: boolean; user?: LocalAuthUser };
    try {
      auth = resolveSession(headers.get("authorization"));
    } catch {
      return jsonRes({ message: "Unauthorized" }, 401);
    }

    // RPC calls
    if (url.pathname.startsWith("/rest/v1/rpc/")) {
      const fn = url.pathname.replace("/rest/v1/rpc/", "");
      const body = bodyText ? JSON.parse(bodyText) as Record<string, unknown> : {};
      try {
        if (fn === "bootstrap_initial_owner") {
          if (!auth.isServiceRole) return jsonRes({ message: "Service role required" }, 403);
          return jsonRes(bootstrapOwner(String(body.p_owner_id), String(body.p_workspace_name)));
        }
        if (fn === "accept_workspace_invitation") {
          if (!auth.isServiceRole) return jsonRes({ message: "Service role required" }, 403);
          const tokenHash = String(body.p_token_hash);
          const userId = String(body.p_user_id);
          const invite = db.invitations.find(
            (i) => i.token_hash === tokenHash && i.status === "pending" && String(i.expires_at) > nowIso(),
          );
          if (!invite) return jsonRes({ message: "Invitation invalid" }, 409);
          if (db.workspace_members.some((m) => m.user_id === userId)) return jsonRes({ message: "Already in workspace" }, 409);
          db.workspace_members.push({
            workspace_id: invite.workspace_id,
            user_id: userId,
            role: invite.role,
            status: "active",
            invited_by: invite.invited_by,
            joined_at: nowIso(),
            updated_at: nowIso(),
          });
          invite.status = "accepted";
          invite.accepted_by = userId;
          invite.accepted_at = nowIso();
          db.audit_events.push({
            id: crypto.randomUUID(),
            workspace_id: invite.workspace_id,
            actor_id: userId,
            event_type: "invitation.accepted",
            target_type: "invitation",
            target_id: invite.id,
            created_at: nowIso(),
          });
          persist();
          return jsonRes({ workspace_id: invite.workspace_id, role: invite.role });
        }
        if (fn === "finance_summary") {
          const wsId = String(body.p_workspace_id);
          if (!auth.isServiceRole && (!auth.user || !hasPermission(wsId, auth.user.id, "finance", "view"))) {
            return jsonRes({ message: "Forbidden" }, 403);
          }
          return jsonRes(handleFinanceSummaryRpc(wsId, Number(body.p_year)));
        }
        if (fn === "dashboard_summary") {
          const wsId = String(body.p_workspace_id);
          if (!auth.isServiceRole && (!auth.user || !hasPermission(wsId, auth.user.id, "dashboard", "view"))) {
            return jsonRes({ message: "Forbidden" }, 403);
          }
          return jsonRes(handleDashboardSummaryRpc(wsId));
        }
        if (fn === "list_workspace_members") {
          const wsId = String(body.p_workspace_id);
          if (!auth.isServiceRole && (!auth.user || !isWorkspaceMember(wsId, auth.user.id))) {
            return jsonRes({ message: "Forbidden" }, 403);
          }
          const rows = db.workspace_members
            .filter((m) => m.workspace_id === wsId)
            .map((m) => {
              const u = db.auth_users.find((x) => x.id === m.user_id);
              return {
                user_id: m.user_id,
                email: u?.email ?? null,
                display_name: u?.display_name ?? null,
                role: m.role,
                status: m.status,
                joined_at: m.joined_at,
                invited_by: m.invited_by,
              };
            });
          return jsonRes(rows);
        }
        if (fn === "list_workspace_audit") {
          const wsId = String(body.p_workspace_id);
          if (!auth.isServiceRole && (!auth.user || !isAdmin(wsId, auth.user.id))) {
            return jsonRes({ message: "Forbidden" }, 403);
          }
          const limit = Math.max(1, Math.min(200, Number(body.p_limit ?? 100)));
          const targetType = typeof body.p_target_type === "string" && body.p_target_type ? body.p_target_type : null;
          const rows = db.audit_events
            .filter((e) => e.workspace_id === wsId && (!targetType || e.target_type === targetType))
            .sort((a, b) => String(b.created_at).localeCompare(String(a.created_at)))
            .slice(0, limit)
            .map((e) => ({
              ...e,
              actor_email: db.auth_users.find((u) => u.id === e.actor_id)?.email ?? null,
            }));
          return jsonRes(rows);
        }
        if (fn === "workspace_snapshot") {
          if (!auth.isServiceRole) return jsonRes({ message: "Service role required" }, 403);
          return jsonRes(handleSnapshotRpc(String(body.p_workspace_id), String(body.p_actor_id)));
        }
        if (fn === "restore_workspace_snapshot") {
          if (!auth.isServiceRole) return jsonRes({ message: "Service role required" }, 403);
          return jsonRes(handleRestoreRpc(String(body.p_workspace_id), String(body.p_actor_id), body.p_snapshot as Record<string, unknown>));
        }
        return jsonRes({ message: `Unknown RPC ${fn}` }, 404);
      } catch (err) {
        const status = (err as { status?: number })?.status ?? 400;
        const message = (err as { message?: string })?.message ?? (err instanceof Error ? err.message : "RPC failed");
        return jsonRes({ message }, status);
      }
    }

    // REST table calls
    const table = url.pathname.replace("/rest/v1/", "") as TableName;
    if (!(table in db)) return jsonRes({ message: `Unknown table ${table}` }, 404);
    const params = url.searchParams;
    const prefer = headers.get("prefer") ?? "";

    if (method === "GET") {
      let rows = db[table].filter((r) => matchesFilters(r, params));
      if (!auth.isServiceRole) {
        if (!auth.user) return jsonRes({ message: "Unauthorized" }, 401);
        rows = rows.filter((r) => applyRlsSelect(table, r, auth.user!.id));
      }
      rows = applySort(rows, params.get("order"));
      const offset = Number(params.get("offset") ?? "0");
      const limit = Number(params.get("limit") ?? "1000");
      rows = rows.slice(offset, offset + limit).map((r) => {
        const clone = structuredClone(r);
        if (table === "workspace_members" && (params.get("select") ?? "").includes("workspace:workspaces")) {
          const ws = db.workspaces.find((w) => w.id === r.workspace_id);
          clone.workspace = ws ? { id: ws.id, name: ws.name, timezone: ws.timezone } : null;
        }
        return clone;
      });
      return jsonRes(rows);
    }

    if (method === "POST") {
      const payloadRaw = bodyText ? JSON.parse(bodyText) : {};
      const items = Array.isArray(payloadRaw) ? payloadRaw as Array<Record<string, unknown>> : [payloadRaw as Record<string, unknown>];
      const actorId = auth.user?.id ?? null;

      // Upsert role_permissions
      if (table === "role_permissions" && prefer.includes("resolution=merge-duplicates")) {
        for (const item of items) {
          const wsId = String(item.workspace_id);
          if (!auth.isServiceRole && (!actorId || !isAdmin(wsId, actorId))) return jsonRes({ message: "Forbidden" }, 403);
          const existing = db.role_permissions.find(
            (rp) => rp.workspace_id === wsId && rp.role === item.role && rp.module === item.module && rp.action === item.action,
          );
          if (existing) {
            existing.allowed = item.allowed;
            existing.updated_by = actorId;
            existing.updated_at = nowIso();
          } else {
            db.role_permissions.push({ ...item, updated_at: nowIso() });
          }
          if (actorId) {
            db.audit_events.push({
              id: crypto.randomUUID(),
              workspace_id: wsId,
              actor_id: actorId,
              event_type: "role_permissions.update",
              target_type: "role_permissions",
              target_id: `${item.role}:${item.module}:${item.action}`,
              created_at: nowIso(),
            });
          }
        }
        persist();
        return prefer.includes("return=representation") ? jsonRes(items, 201) : new Response(null, { status: 204 });
      }

      const inserted: Array<Record<string, unknown>> = [];
      for (const rawItem of items) {
        let item = rawItem;
        const wsId = String(item.workspace_id ?? "");
        if (!auth.isServiceRole) {
          if (!actorId) return jsonRes({ message: "Unauthorized" }, 401);
          if (table === "invitations") {
            if (!isAdmin(wsId, actorId)) return jsonRes({ message: "Forbidden" }, 403);
            const actorMember = isWorkspaceMember(wsId, actorId);
            if (item.role === "admin" && actorMember?.role !== "owner") return jsonRes({ message: "Only owner invites admin" }, 403);
          } else if (table === "workspace_catalogs") {
            if (!isAdmin(wsId, actorId)) return jsonRes({ message: "Forbidden" }, 403);
          } else if (table === "quick_capture_drafts") {
            if (!hasPermission(wsId, actorId, "tasks", "create") && !hasPermission(wsId, actorId, "operations", "create")) {
              return jsonRes({ message: "Forbidden" }, 403);
            }
          } else {
            const mod = domainTableModules[table];
            if (!mod || !hasPermission(wsId, actorId, mod, "create")) return jsonRes({ message: "Forbidden" }, 403);
          }
        }

        // Business constraints & triggers
        if (table === "towers") {
          const codeLower = String(item.code ?? "").toLowerCase();
          if (db.towers.some((t) => t.workspace_id === wsId && String(t.code).toLowerCase() === codeLower)) {
            return jsonRes({ message: "Duplicate tower code" }, 409);
          }
        }
        if (table === "maintenance_limits") {
          if (db.maintenance_limits.some((m) => m.workspace_id === wsId && Number(m.year) === Number(item.year))) {
            return jsonRes({ message: "Duplicate limit year" }, 409);
          }
        }
        if (table === "tasks") {
          if (item.start_date && item.due_date && String(item.due_date) < String(item.start_date)) {
            return jsonRes({ message: "Invalid task dates" }, 422);
          }
          if (item.assigned_to && !isWorkspaceMember(wsId, String(item.assigned_to))) {
            return jsonRes({ message: "Invalid assignee" }, 422);
          }
        }
        if (table === "fund_transactions") {
          const fund = db.funds.find((f) => f.workspace_id === wsId && f.id === item.fund_id && f.deleted_at == null);
          if (!fund || (fund.kind !== "operation" && fund.kind !== "board")) {
            return jsonRes({ message: "Invalid fund for transaction" }, 422);
          }
        }
        if (table === "apartments") {
          const tower = db.towers.find((t) => t.workspace_id === wsId && t.id === item.tower_id && t.deleted_at == null);
          const floor = db.floors.find((f) => f.workspace_id === wsId && f.tower_id === item.tower_id && f.id === item.floor_id && f.deleted_at == null);
          if (!tower || !floor) return jsonRes({ message: "Invalid tower or floor" }, 422);
          const num = Number(item.apartment_number);
          if (!Number.isInteger(num) || num < 1 || num > 99) return jsonRes({ message: "Invalid apartment number" }, 422);
          const status = String(item.status ?? "unknown");
          if ((status === "owner_occupied" || status === "rented") && (!String(item.contact_name ?? "").trim() || !String(item.contact_phone ?? "").trim())) {
            return jsonRes({ message: "Contact required" }, 422);
          }
          let stackId = item.stack_id as string | undefined;
          if (!stackId) {
            let stack = db.apartment_stacks.find((s) => s.workspace_id === wsId && s.tower_id === tower.id && Number(s.stack_number) === num);
            if (!stack) {
              stack = {
                id: crypto.randomUUID(),
                workspace_id: wsId,
                tower_id: tower.id,
                stack_number: num,
                apartment_type: null,
                area_sqm: null,
                layout_object_key: null,
                notes: null,
                created_by: actorId,
                updated_by: actorId,
                created_at: nowIso(),
                updated_at: nowIso(),
                deleted_at: null,
                deleted_by: null,
              };
              db.apartment_stacks.push(stack);
            }
            stackId = String(stack.id);
          }
          const code = `${String(floor.floor_number).padStart(2, "0")}${String(num).padStart(2, "0")}-${String(tower.code).toUpperCase()}`;
          if (db.apartments.some((a) => a.workspace_id === wsId && a.apartment_code === code)) {
            return jsonRes({ message: "Duplicate apartment code" }, 409);
          }
          item = { ...item, stack_id: stackId, apartment_code: code, status };
        }
        if (table === "workspace_catalogs") {
          const kind = String(item.catalog_kind ?? "");
          const nameLower = String(item.name ?? "").trim().toLowerCase();
          if (db.workspace_catalogs.some((c) => c.workspace_id === wsId && c.catalog_kind === kind && String(c.name).trim().toLowerCase() === nameLower && c.deleted_at == null)) {
            return jsonRes({ message: "Duplicate catalog item" }, 409);
          }
        }

        const ts = nowIso();
        const row: Record<string, unknown> = {
          id: item.id ?? crypto.randomUUID(),
          ...item,
          created_by: actorId ?? item.created_by ?? null,
          updated_by: actorId ?? item.updated_by ?? null,
          created_at: ts,
          updated_at: ts,
          ...(softDeleteTables.has(table) ? { deleted_at: null, deleted_by: null } : {}),
        };
        if (table === "tasks" && row.status === "completed" && !row.completed_at) row.completed_at = ts;
        if (table === "issues" && !row.reported_at) row.reported_at = ts;
        if (table === "workspace_catalogs" && row.items === undefined) row.items = [];
        if (table === "workspace_catalogs" && row.active === undefined) row.active = true;
        if (table === "workspace_catalogs" && row.sort_order === undefined) row.sort_order = 0;

        db[table].push(row);

        // Tower auto floors
        if (table === "towers" && !auth.isServiceRole) {
          const totalFloors = Number(row.total_floors ?? 0);
          for (let f = 1; f <= totalFloors; f += 1) {
            if (!db.floors.some((fl) => fl.tower_id === row.id && Number(fl.floor_number) === f)) {
              db.floors.push({
                id: crypto.randomUUID(),
                workspace_id: wsId,
                tower_id: row.id,
                floor_number: f,
                floor_label: `Tầng ${f}`,
                notes: null,
                created_by: actorId,
                updated_by: actorId,
                created_at: ts,
                updated_at: ts,
                deleted_at: null,
                deleted_by: null,
              });
            }
          }
        }

        // Audit
        if (table === "backup_jobs") {
          db.audit_events.push({
            id: crypto.randomUUID(),
            workspace_id: wsId,
            actor_id: row.initiated_by,
            event_type: `backup.${row.status}`,
            target_type: "backup_job",
            target_id: String(row.id),
            created_at: ts,
          });
        } else if (actorId && table !== "audit_events") {
          db.audit_events.push({
            id: crypto.randomUUID(),
            workspace_id: wsId,
            actor_id: actorId,
            event_type: `${table}.insert`,
            target_type: table,
            target_id: String(row.id),
            created_at: ts,
          });
        }

        inserted.push(structuredClone(row));
      }
      persist();
      return prefer.includes("return=representation") ? jsonRes(inserted, 201) : new Response(null, { status: 204 });
    }

    if (method === "PATCH") {
      const patch = (bodyText ? JSON.parse(bodyText) : {}) as Record<string, unknown>;
      const actorId = auth.user?.id ?? null;
      const targets = db[table].filter((r) => matchesFilters(r, params));
      const updatedRows: Array<Record<string, unknown>> = [];

      for (const row of targets) {
        const wsId = String(row.workspace_id);
        if (!auth.isServiceRole) {
          if (!actorId) return jsonRes({ message: "Unauthorized" }, 401);
          if (table === "workspace_members") {
            if (!isAdmin(wsId, actorId)) return jsonRes({ message: "Forbidden" }, 403);
            if (row.role === "owner") return jsonRes({ message: "Owner protected" }, 403);
            const actorMember = isWorkspaceMember(wsId, actorId);
            if ((row.role === "admin" || patch.role === "admin") && actorMember?.role !== "owner") {
              return jsonRes({ message: "Only owner changes admin" }, 403);
            }
          } else if (table === "invitations") {
            if (!isAdmin(wsId, actorId)) return jsonRes({ message: "Forbidden" }, 403);
          } else if (table === "workspace_catalogs") {
            if (!isAdmin(wsId, actorId)) return jsonRes({ message: "Forbidden" }, 403);
          } else if (table === "quick_capture_drafts") {
            const needAction = patch.deleted_at ? "delete" : "update";
            if (!hasPermission(wsId, actorId, "tasks", needAction) && !hasPermission(wsId, actorId, "operations", needAction)) {
              return jsonRes({ message: "Forbidden" }, 403);
            }
          } else {
            const mod = domainTableModules[table];
            const needAction = patch.deleted_at ? "delete" : "update";
            if (!mod || !hasPermission(wsId, actorId, mod, needAction)) return jsonRes({ message: "Forbidden" }, 403);
          }
          if (softDeleteTables.has(table) && row.deleted_at != null) {
            return jsonRes({ message: "Deleted immutable" }, 409);
          }
        }

        if (table === "tasks") {
          const nextStart = patch.start_date !== undefined ? patch.start_date : row.start_date;
          const nextDue = patch.due_date !== undefined ? patch.due_date : row.due_date;
          if (nextStart && nextDue && String(nextDue) < String(nextStart)) {
            return jsonRes({ message: "Invalid task dates" }, 422);
          }
          if (patch.assigned_to !== undefined && patch.assigned_to !== null && !isWorkspaceMember(wsId, String(patch.assigned_to))) {
            return jsonRes({ message: "Invalid assignee" }, 422);
          }
        }

        const oldStatus = row.status;
        const oldTowerCode = row.code;
        Object.assign(row, patch);
        const ts = nowIso(1);
        row.updated_at = ts;
        if (actorId) row.updated_by = actorId;
        if (patch.deleted_at && actorId) row.deleted_by = actorId;

        if (table === "tasks") {
          if (row.status === "completed" && !row.completed_at) row.completed_at = ts;
          else if (row.status !== "completed" && oldStatus === "completed" && patch.completed_at === undefined) row.completed_at = null;
        }
        if (table === "towers" && patch.code && patch.code !== oldTowerCode) {
          for (const apt of db.apartments) {
            if (apt.workspace_id === wsId && apt.tower_id === row.id && apt.deleted_at == null) {
              const fl = db.floors.find((f) => f.id === apt.floor_id);
              if (fl) {
                apt.apartment_code = `${String(fl.floor_number).padStart(2, "0")}${String(apt.apartment_number).padStart(2, "0")}-${String(row.code).toUpperCase()}`;
              }
            }
          }
        }
        if (table === "apartments" && (patch.tower_id || patch.floor_id || patch.apartment_number)) {
          const tw = db.towers.find((t) => t.id === row.tower_id);
          const fl = db.floors.find((f) => f.id === row.floor_id);
          if (tw && fl) {
            row.apartment_code = `${String(fl.floor_number).padStart(2, "0")}${String(row.apartment_number).padStart(2, "0")}-${String(tw.code).toUpperCase()}`;
          }
        }
        if (table === "apartments" && (row.status === "owner_occupied" || row.status === "rented")) {
          if (!String(row.contact_name ?? "").trim() || !String(row.contact_phone ?? "").trim()) {
            return jsonRes({ message: "Contact required" }, 422);
          }
        }

        if (table === "backup_jobs" && patch.status && patch.status !== oldStatus) {
          db.audit_events.push({
            id: crypto.randomUUID(),
            workspace_id: wsId,
            actor_id: row.initiated_by,
            event_type: `backup.${row.status}`,
            target_type: "backup_job",
            target_id: String(row.id),
            created_at: ts,
          });
        } else if (actorId && table !== "audit_events") {
          db.audit_events.push({
            id: crypto.randomUUID(),
            workspace_id: wsId,
            actor_id: actorId,
            event_type: `${table}.update`,
            target_type: table,
            target_id: String(row.id),
            created_at: ts,
          });
        }

        updatedRows.push(structuredClone(row));
      }
      persist();
      return prefer.includes("return=representation") ? jsonRes(updatedRows) : new Response(null, { status: 204 });
    }

    if (method === "DELETE") {
      if (!auth.isServiceRole) return jsonRes({ message: "Soft delete required" }, 403);
      db[table] = db[table].filter((r) => !matchesFilters(r, params)) as never;
      persist();
      return new Response(null, { status: 204 });
    }

    return jsonRes({ message: "Method not allowed" }, 405);
  }

  const env: Env = {
    SUPABASE_URL: LOCAL_SUPABASE_URL,
    SUPABASE_ANON_KEY: LOCAL_ANON_KEY,
    SUPABASE_SERVICE_ROLE_KEY: LOCAL_SERVICE_KEY,
    BOOTSTRAP_TOKEN: LOCAL_BOOTSTRAP_TOKEN,
    CORS_ALLOWED_ORIGINS: "*",
    API_PREFIX: "/v1",
    BACKUP_RETENTION_DAYS: "30",
    ATTACHMENTS: wrapBucket(attachmentsBucket),
    BACKUPS: wrapBucket(backupsBucket),
    INTERNAL_FETCH: internalSupabaseFetch as typeof fetch,
  };

  return {
    env,
    get db() { return db; },
    telemetry,
    handleAuthHttp,
    resetToDemoSeed,
    resetEmpty,
    seedAuthUser,
  };
}
