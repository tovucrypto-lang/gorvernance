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
  phone?: string;
  avatar_url?: string | null;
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
  admin_transfer_requests: Array<Record<string, unknown>>;
}

type TableName = Exclude<keyof LocalDbState, "auth_users" | "sessions">;

function formatApartmentCode(floorNumber: number, apartmentNumber: number, towerCode: string): string {
  return `${floorNumber}${String(apartmentNumber).padStart(2, "0")}-${String(towerCode).trim()}`;
}

const DEFAULT_STACK_SPECS: Array<[string, number, number, string | null]> = [
  ["2BR", 2, 72.5, "Căn góc Đông Nam"],
  ["1BR", 1, 51.0, null],
  ["2BR", 2, 68.0, null],
  ["2BR", 2, 74.0, null],
  ["3BR", 2, 98.0, "Căn 3 phòng ngủ view sông"],
  ["Studio", 1, 42.0, null],
  ["2BR", 2, 70.5, null],
  ["3BR", 2, 95.0, null],
  ["1BR", 1, 53.5, null],
  ["2BR", 2, 75.0, null],
  ["3BR", 3, 102.0, "Căn góc lớn"],
];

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
    admin_transfer_requests: [],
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
  env: Env & { ATTACHMENTS: R2BucketLike; BACKUPS: R2BucketLike };
  db: LocalDbState;
  telemetry: { supabaseSubrequests: number; r2Operations: number; resetCounters: () => void };
  handleAuthHttp: (request: Request) => Promise<Response>;
  resetToDemoSeed: () => void;
  resetEmpty: () => void;
  seedAuthUser: (email: string, password?: string, displayName?: string, phone?: string) => string;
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
    for (const role of ["Trưởng ban", "Phó ban", "Thành viên", "editor", "viewer"] as const) {
      for (const mod of allModules) {
        for (const act of allActions) {
          const allowed = (role === "Trưởng ban" || role === "Phó ban")
            ? true
            : role === "viewer"
              ? act === "view"
              : act === "view" || act === "create" || act === "update";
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
      board_position: "Trưởng ban",
      is_system_admin: true,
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

  function seedAuthUser(email: string, password = TEST_PASSWORD, displayName?: string, phone?: string): string {
    const existing = db.auth_users.find((u) => u.email.toLowerCase() === email.trim().toLowerCase());
    if (existing) return existing.id;
    const id = crypto.randomUUID();
    db.auth_users.push({
      id,
      email: email.trim().toLowerCase(),
      password,
      display_name: displayName ?? email.split("@")[0],
      phone: phone ?? "",
      avatar_url: null,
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
    const ownerId = seedAuthUser("owner@bqt.local", TEST_PASSWORD, "Nguyễn Văn An", "0901234567");
    const adminId = seedAuthUser("admin@bqt.local", TEST_PASSWORD, "Phạm Thu Hà", "0903456789");
    const editorId = seedAuthUser("editor@bqt.local", TEST_PASSWORD, "Trần Minh Tuấn", "0908112233");
    const viewerId = seedAuthUser("viewer@bqt.local", TEST_PASSWORD, "Lê Thị Mai", "0909445566");
    seedAuthUser("outsider@bqt.local", TEST_PASSWORD, "Ngô Minh Khang", "0912345678");

    const wsId = bootstrapOwner(ownerId, "Chung cư A14B1-B2 Nam Trung Yên");
    for (const [uid, role, boardPos] of [
      [adminId, "admin", "Phó ban"],
      [editorId, "editor", "Thành viên"],
      [viewerId, "viewer", "Thành viên"],
    ] as const) {
      db.workspace_members.push({
        workspace_id: wsId,
        user_id: uid,
        role,
        board_position: boardPos,
        is_system_admin: false,
        status: "active",
        invited_by: ownerId,
        joined_at: nowIso(),
        updated_at: nowIso(),
      });
    }

    // Update building profile
    const bp = db.building_profile[0];
    bp.address = "Phố Nguyễn Xuân Nham, phường Yên Hòa, thành phố Hà Nội";
    bp.total_floors = 20;
    bp.basement_floors = 2;
    bp.operator_company = "Công ty HomeCare Hà Nội";
    bp.hotline = "0589639277";
    bp.website = "https://sunrise-bqt.local";
    bp.notes = null;

    // Towers & Floors: 2 tòa B1, B2; mỗi tòa 20 tầng để ở; mỗi tầng 11 căn hộ (tổng 440 căn)
    const towerB1Id = crypto.randomUUID();
    const towerB2Id = crypto.randomUUID();
    db.towers.push(
      {
        id: towerB1Id,
        workspace_id: wsId,
        code: "B1",
        total_floors: 20,
        service_floors: 1,
        apartment_floors: 20,
        basement_floors: 2,
        apartments_per_floor: 11,
        residential_area_sqm: 18500,
        service_area_sqm: 2200,
        rented_service_area_sqm: 1450,
        community_area_sqm: 650,
        community_room_status: "free",
        community_tenant_name: null,
        community_tenant_phone: null,
        community_rent_from_month: null,
        community_rent_to_month: null,
        community_rent_price: null,
        community_event_name: null,
        community_booker_apartment_id: null,
        community_booker_name: null,
        community_booker_apartment_code: null,
        community_event_date: null,
        community_booked_date: null,
        notes: "Tòa B1 · 20 tầng để ở, 2 tầng hầm",
        created_by: ownerId,
        updated_by: ownerId,
        created_at: nowIso(),
        updated_at: nowIso(),
        deleted_at: null,
        deleted_by: null,
      },
      {
        id: towerB2Id,
        workspace_id: wsId,
        code: "B2",
        total_floors: 20,
        service_floors: 1,
        apartment_floors: 20,
        basement_floors: 2,
        apartments_per_floor: 11,
        residential_area_sqm: 18500,
        service_area_sqm: 2100,
        rented_service_area_sqm: 1600,
        community_area_sqm: 480,
        community_room_status: "free",
        community_tenant_name: null,
        community_tenant_phone: null,
        community_rent_from_month: null,
        community_rent_to_month: null,
        community_rent_price: null,
        community_event_name: null,
        community_booker_apartment_id: null,
        community_booker_name: null,
        community_booker_apartment_code: null,
        community_event_date: null,
        community_booked_date: null,
        notes: "Tòa B2 · 20 tầng để ở, 2 tầng hầm",
        created_by: ownerId,
        updated_by: ownerId,
        created_at: nowIso(),
        updated_at: nowIso(),
        deleted_at: null,
        deleted_by: null,
      },
    );

    const floorMap = new Map<string, string>();
    for (const tId of [towerB1Id, towerB2Id] as const) {
      for (let f = 2; f <= 21; f += 1) {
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

    // 11 Stacks per tower (1..11): [apartment_type, bathroom_count, area_sqm, notes]
    const stackSpecs: Array<[string, number, number, string | null]> = [
      ["2BR", 2, 72.5, "Căn góc Đông Nam"],
      ["1BR", 1, 51.0, null],
      ["2BR", 2, 68.0, null],
      ["2BR", 2, 74.0, null],
      ["3BR", 2, 98.0, "Căn 3 phòng ngủ view sông"],
      ["Studio", 1, 42.0, null],
      ["2BR", 2, 70.5, null],
      ["3BR", 2, 95.0, null],
      ["1BR", 1, 53.5, null],
      ["2BR", 2, 75.0, null],
      ["3BR", 3, 102.0, "Căn góc lớn"],
    ];
    const stackMap = new Map<string, string>();
    for (const tId of [towerB1Id, towerB2Id]) {
      stackSpecs.forEach(([aptType, bathrooms, areaSqm, stackNotes], idx) => {
        const num = idx + 1;
        const sId = crypto.randomUUID();
        stackMap.set(`${tId}:${num}`, sId);
        db.apartment_stacks.push({
          id: sId,
          workspace_id: wsId,
          tower_id: tId,
          stack_number: num,
          apartment_type: aptType,
          bathroom_count: bathrooms,
          area_sqm: areaSqm,
          layout_object_key: null,
          notes: stackNotes,
          created_by: ownerId,
          updated_by: ownerId,
          created_at: nowIso(),
          updated_at: nowIso(),
          deleted_at: null,
          deleted_by: null,
        });
      });
    }

    // Apartments: 2 tòa x 20 tầng x 11 căn = 440 căn hộ
    const sampleNames = [
      "Nguyễn Văn An", "Trần Thị Bình", "Lê Minh Hoàng", "Phạm Thu Hà",
      "Vũ Quang Huy", "Đặng Ngọc Lan", "Bùi Quốc Tuấn", "Hoàng Mỹ Linh",
      "Đỗ Thanh Tùng", "Ngô Bảo Châu", "Phan Gia Bảo",
    ];
    let apt1205B1Id = "";
    const towerEntries: Array<[string, string, number]> = [
      [towerB1Id, "B1", 0],
      [towerB2Id, "B2", 1],
    ];
    for (const [tId, tCode, tOffset] of towerEntries) {
      for (let f = 2; f <= 21; f += 1) {
        const fid = floorMap.get(`${tId}:${f}`)!;
        for (let u = 1; u <= 11; u += 1) {
          const id = crypto.randomUUID();
          const code = formatApartmentCode(f, u, tCode);
          const stackId = stackMap.get(`${tId}:${u}`)!;
          const seedIndex = (tOffset * 220) + ((f - 2) * 11) + (u - 1);
          const contactNameBase = sampleNames[(seedIndex + u) % sampleNames.length];
          const contactPhoneBase = `09${String(10000000 + seedIndex * 137 + u).slice(0, 8)}`;

          let status: "owner_occupied" | "rented" | "vacant" | "not_handed_over" | "unknown";
          let contactName: string | null = null;
          let contactPhone: string | null = null;
          let contactEmail: string | null = null;
          let contactNotes: string | null = null;
          let tenantName: string | null = null;
          let tenantPhone: string | null = null;
          let tenantEmail: string | null = null;
          let handoverDate: string | null = null;
          let notes: string | null = null;
          let typeOverride: string | null = null;
          let areaOverride: number | null = null;

          if (tCode === "B1" && f === 12 && u === 5) {
            apt1205B1Id = id;
            status = "owner_occupied";
            contactName = "Nguyễn Văn An";
            contactPhone = "0901234567";
            contactEmail = "an.nguyen@example.com";
            contactNotes = "Thành viên tổ dân phố";
            handoverDate = "2024-06-15";
          } else if (tCode === "B1" && f === 3 && u === 1) {
            status = "rented";
            contactName = "Trần Thị Bình";
            contactPhone = "0912345678";
            contactEmail = "binh.tran@example.com";
            tenantName = "Phạm Quốc Khánh";
            tenantPhone = "0938112233";
            tenantEmail = "khanh.pham@example.com";
            contactNotes = "Hợp đồng thuê 1 năm";
            handoverDate = "2024-05-01";
          } else if (tCode === "B2" && f === 8 && u === 2) {
            status = "vacant";
            typeOverride = "Studio";
            areaOverride = 49.5;
            contactName = "Lê Minh Hoàng";
            contactPhone = "0988777666";
            contactNotes = "Liên hệ cũ lưu lại khi để trống";
            handoverDate = "2024-08-10";
            notes = "Đã nhận nhà nhưng chưa ở";
          } else {
            const mod = (f * 3 + u + tOffset * 2) % 11;
            if (mod <= 4) {
              status = "owner_occupied";
              contactName = contactNameBase;
              contactPhone = contactPhoneBase;
              handoverDate = `2024-0${((f + u) % 6) + 3}-${String(((f + u) % 18) + 10)}`;
            } else if (mod <= 7) {
              status = "rented";
              contactName = contactNameBase;
              contactPhone = contactPhoneBase;
              tenantName = sampleNames[(seedIndex + u + 4) % sampleNames.length];
              tenantPhone = `09${String(30000000 + seedIndex * 149 + u).slice(0, 8)}`;
              handoverDate = `2024-0${((f + u) % 5) + 4}-${String(((f * 2 + u) % 18) + 10)}`;
            } else if (mod === 8) {
              status = "vacant";
              handoverDate = "2024-09-12";
              if (u % 2 === 0) {
                contactName = contactNameBase;
                contactPhone = contactPhoneBase;
              }
            } else if (mod === 9) {
              status = "not_handed_over";
            } else {
              status = "unknown";
            }
          }

          db.apartments.push({
            id,
            workspace_id: wsId,
            tower_id: tId,
            floor_id: fid,
            stack_id: stackId,
            apartment_number: u,
            apartment_code: code,
            status,
            apartment_type_override: typeOverride,
            bathroom_count_override: null,
            area_sqm_override: areaOverride,
            contact_name: contactName,
            contact_phone: contactPhone,
            contact_email: contactEmail,
            contact_notes: contactNotes,
            tenant_name: tenantName,
            tenant_phone: tenantPhone,
            tenant_email: tenantEmail,
            handover_date: handoverDate,
            notes,
            created_by: ownerId,
            updated_by: ownerId,
            created_at: nowIso(),
            updated_at: nowIso(),
            deleted_at: null,
            deleted_by: null,
          });
        }
      }
    }

    // Management board members
    db.management_board_members.push(
      { id: crypto.randomUUID(), workspace_id: wsId, full_name: "Nguyễn Văn An", position: "Trưởng ban", phone: "0901234567", email: "an.nguyen@example.com", apartment_id: apt1205B1Id, start_date: "2025-01-01", end_date: null, active: true, notes: "Phụ trách chung & kỹ thuật", created_by: ownerId, updated_by: ownerId, created_at: nowIso(), updated_at: nowIso(), deleted_at: null, deleted_by: null },
      { id: crypto.randomUUID(), workspace_id: wsId, full_name: "Phạm Thu Hà", position: "Phó ban", phone: "0903456789", email: "ha.pham@example.com", apartment_id: null, start_date: "2025-01-01", end_date: null, active: true, notes: "Phụ trách tài chính & cư dân", created_by: ownerId, updated_by: ownerId, created_at: nowIso(), updated_at: nowIso(), deleted_at: null, deleted_by: null },
    );

    const towerAId = towerB1Id;
    const apt1205AId = apt1205B1Id;

    // Finance
    const maintFund = db.funds.find((f) => f.kind === "maintenance")!;
    const opFund = db.funds.find((f) => f.kind === "operation")!;
    const boardFund = db.funds.find((f) => f.kind === "board")!;
    maintFund.opening_balance = 3_200_000_000;
    maintFund.opening_balance_date = `${todayVnIso().slice(0, 4)}-01-01`;
    opFund.opening_balance = 450_000_000;
    opFund.opening_balance_date = `${todayVnIso().slice(0, 4)}-01-01`;
    boardFund.opening_balance = 35_000_000;
    boardFund.opening_balance_date = `${todayVnIso().slice(0, 4)}-01-01`;

    const yr = Number(todayVnIso().slice(0, 4));
    db.maintenance_limits.push(
      {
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
      },
      {
        id: crypto.randomUUID(),
        workspace_id: wsId,
        year: yr - 1,
        annual_limit: 420_000_000,
        source_notes: `Nghị quyết hội nghị nhà chung cư năm ${yr - 1}`,
        created_by: ownerId,
        updated_by: ownerId,
        created_at: nowIso(),
        updated_at: nowIso(),
        deleted_at: null,
        deleted_by: null,
      },
    );

    const sysPumpId = crypto.randomUUID();
    const sysLiftB1P1Id = crypto.randomUUID();
    const sysLiftB1P2Id = crypto.randomUUID();
    const sysLiftB2P1Id = crypto.randomUUID();
    const sysFireId = crypto.randomUUID();
    const sysGenId = crypto.randomUUID();
    db.technical_systems.push(
      { id: sysLiftB1P1Id, workspace_id: wsId, name: "Thang máy P1 - Tòa B1", category: "Thang máy", location: "Lõi thang Tòa B1", status: "active", notes: "Tải trọng 1.000 kg (13 người), phục vụ tầng B2–20", created_by: ownerId, updated_by: ownerId, created_at: nowIso(), updated_at: nowIso(), deleted_at: null, deleted_by: null },
      { id: sysLiftB1P2Id, workspace_id: wsId, name: "Thang máy P2 - Tòa B1", category: "Thang máy", location: "Lõi thang Tòa B1", status: "under_maintenance", notes: "Đang theo dõi cảm biến cửa cabin tầng 12", created_by: ownerId, updated_by: ownerId, created_at: nowIso(), updated_at: nowIso(), deleted_at: null, deleted_by: null },
      { id: sysLiftB2P1Id, workspace_id: wsId, name: "Thang máy P1 - Tòa B2", category: "Thang máy", location: "Lõi thang Tòa B2", status: "active", notes: "Thang khách tốc độ cao 1.75 m/s", created_by: ownerId, updated_by: ownerId, created_at: nowIso(), updated_at: nowIso(), deleted_at: null, deleted_by: null },
      { id: sysPumpId, workspace_id: wsId, name: "Hệ thống bơm nước sinh hoạt", category: "Cấp nước", location: "Tầng hầm B2 - Phòng bơm trung tâm", status: "active", notes: "2 bơm biến tần chính luân phiên cấp bể mái B1-B2", created_by: ownerId, updated_by: ownerId, created_at: nowIso(), updated_at: nowIso(), deleted_at: null, deleted_by: null },
      { id: sysFireId, workspace_id: wsId, name: "Hệ thống PCCC & Báo cháy trung tâm", category: "PCCC & Báo cháy", location: "Tầng hầm B1 & Toàn khu B1-B2", status: "active", notes: "Gồm bơm chữa cháy điện, bơm diesel và tủ trung tâm", created_by: ownerId, updated_by: ownerId, created_at: nowIso(), updated_at: nowIso(), deleted_at: null, deleted_by: null },
      { id: sysGenId, workspace_id: wsId, name: "Máy phát điện dự phòng 800kVA", category: "Hệ thống điện", location: "Tầng hầm B2 - Phòng máy phát", status: "active", notes: "Cấp nguồn tự động ATS khi mất điện lưới", created_by: ownerId, updated_by: ownerId, created_at: nowIso(), updated_at: nowIso(), deleted_at: null, deleted_by: null },
    );

    const assetPumpId = crypto.randomUUID();
    const assetPump2Id = crypto.randomUUID();
    const assetLiftP1Id = crypto.randomUUID();
    const assetLiftId = crypto.randomUUID();
    const assetLiftB2Id = crypto.randomUUID();
    const assetFirePanelId = crypto.randomUUID();
    const assetGenId = crypto.randomUUID();
    db.assets.push(
      { id: assetLiftP1Id, workspace_id: wsId, system_id: sysLiftB1P1Id, name: "Thang máy khách Mitsubishi P1-B1", asset_code: "LIFT-B1-01", location: "Tòa B1", manufacturer_model: "Mitsubishi Nexiez GPX", serial_number: "MT-2023-441", vendor: "Thang máy Phương Đông", purchase_date: "2023-11-01", warranty_until: "2027-11-01", warranty_contract: "HD-TM-2025", status: "active", notes: "Vận hành ổn định", created_by: ownerId, updated_by: ownerId, created_at: nowIso(), updated_at: nowIso(), deleted_at: null, deleted_by: null },
      { id: assetLiftId, workspace_id: wsId, system_id: sysLiftB1P2Id, name: "Thang máy khách Mitsubishi P2-B1", asset_code: "LIFT-B1-02", location: "Tòa B1", manufacturer_model: "Mitsubishi Nexiez GPX", serial_number: "MT-2023-442", vendor: "Thang máy Phương Đông", purchase_date: "2023-11-01", warranty_until: "2027-11-01", warranty_contract: "HD-TM-2025", status: "under_maintenance", notes: "Cần căn chỉnh ray cửa tầng 12", created_by: ownerId, updated_by: ownerId, created_at: nowIso(), updated_at: nowIso(), deleted_at: null, deleted_by: null },
      { id: assetLiftB2Id, workspace_id: wsId, system_id: sysLiftB2P1Id, name: "Thang máy khách Mitsubishi P1-B2", asset_code: "LIFT-B2-01", location: "Tòa B2", manufacturer_model: "Mitsubishi Nexiez GPX", serial_number: "MT-2023-511", vendor: "Thang máy Phương Đông", purchase_date: "2023-11-15", warranty_until: "2027-11-15", warranty_contract: "HD-TM-2025", status: "active", notes: null, created_by: ownerId, updated_by: ownerId, created_at: nowIso(), updated_at: nowIso(), deleted_at: null, deleted_by: null },
      { id: assetPumpId, workspace_id: wsId, system_id: sysPumpId, name: "Bơm tăng áp Grundfos P01", asset_code: "PUMP-B1-01", location: "Phòng bơm B2", manufacturer_model: "Grundfos CR 32-4", serial_number: "GF-2024-8891", vendor: "Cơ điện Minh Phát", purchase_date: "2024-03-10", warranty_until: "2027-03-10", warranty_contract: "HD-BT-2024-09", status: "active", notes: null, created_by: ownerId, updated_by: ownerId, created_at: nowIso(), updated_at: nowIso(), deleted_at: null, deleted_by: null },
      { id: assetPump2Id, workspace_id: wsId, system_id: sysPumpId, name: "Bơm cấp nước sinh hoạt P02", asset_code: "PUMP-B1-02", location: "Phòng bơm B2", manufacturer_model: "Grundfos CR 32-4", serial_number: "GF-2024-8892", vendor: "Cơ điện Minh Phát", purchase_date: "2024-03-10", warranty_until: "2027-03-10", warranty_contract: "HD-BT-2024-09", status: "active", notes: "Chạy dự phòng luân phiên", created_by: ownerId, updated_by: ownerId, created_at: nowIso(), updated_at: nowIso(), deleted_at: null, deleted_by: null },
      { id: assetFirePanelId, workspace_id: wsId, system_id: sysFireId, name: "Tủ trung tâm báo cháy Notifier NFS2", asset_code: "FIRE-CTRL-01", location: "Phòng trực kỹ thuật B1", manufacturer_model: "Notifier NFS2-3030", serial_number: "NF-2024-109", vendor: "An Toàn PCCC Sài Gòn", purchase_date: "2024-01-20", warranty_until: "2028-01-20", warranty_contract: "HD-PCCC-2024", status: "active", notes: null, created_by: ownerId, updated_by: ownerId, created_at: nowIso(), updated_at: nowIso(), deleted_at: null, deleted_by: null },
      { id: assetGenId, workspace_id: wsId, system_id: sysGenId, name: "Tổ máy phát Cummins C800", asset_code: "GEN-B2-01", location: "Phòng máy phát B2", manufacturer_model: "Cummins C800D5", serial_number: "CM-2023-8002", vendor: "Năng Lượng Việt", purchase_date: "2023-12-05", warranty_until: "2027-12-05", warranty_contract: "HD-MPD-2024", status: "active", notes: "Dung tích bồn dầu 1.500L", created_by: ownerId, updated_by: ownerId, created_at: nowIso(), updated_at: nowIso(), deleted_at: null, deleted_by: null },
    );
    const sysLiftId = sysLiftB1P2Id;

    const txOpIn = crypto.randomUUID();
    const txOpOut = crypto.randomUUID();
    db.fund_transactions.push(
      { id: txOpIn, workspace_id: wsId, fund_id: opFund.id, transaction_type: "income", amount: 185_000_000, transaction_date: todayVnIso(-12), source_or_purpose: "Thu phí quản lý tháng hiện tại", counterparty: "Cư dân Tòa B1 & B2", status: "completed", category: "Phí quản lý / Đóng góp", description: "BQL chuyển khoản đối soát đợt 1", notes: null, created_by: ownerId, updated_by: ownerId, created_at: nowIso(-120000), updated_at: nowIso(-120000), deleted_at: null, deleted_by: null },
      { id: crypto.randomUUID(), workspace_id: wsId, fund_id: opFund.id, transaction_type: "income", amount: 64_000_000, transaction_date: todayVnIso(-7), source_or_purpose: "Thu phí giữ xe & dịch vụ tầng hầm", counterparty: "Đơn vị vận hành BQL", status: "completed", category: "Phí quản lý / Đóng góp", description: "Doanh thu bãi xe tháng trước", notes: null, created_by: adminId, updated_by: adminId, created_at: nowIso(-70000), updated_at: nowIso(-70000), deleted_at: null, deleted_by: null },
      { id: txOpOut, workspace_id: wsId, fund_id: opFund.id, transaction_type: "expense", amount: 42_500_000, transaction_date: todayVnIso(-4), source_or_purpose: "Thanh toán điện chiếu sáng & bơm khu chung", counterparty: "Điện lực Nhà Bè (EVN)", status: "completed", category: "Sửa chữa kỹ thuật", description: "Hóa đơn EVN kỳ gần nhất", notes: null, created_by: adminId, updated_by: adminId, created_at: nowIso(-40000), updated_at: nowIso(-40000), deleted_at: null, deleted_by: null },
      { id: crypto.randomUUID(), workspace_id: wsId, fund_id: opFund.id, transaction_type: "expense", amount: 98_000_000, transaction_date: todayVnIso(-2), source_or_purpose: "Thanh toán dịch vụ vệ sinh & bảo vệ", counterparty: "Công ty An Ninh & Vệ Sinh Xanh", status: "completed", category: "Vệ sinh & Cảnh quan", description: "Hợp đồng vận hành định kỳ tháng", notes: null, created_by: ownerId, updated_by: ownerId, created_at: nowIso(-20000), updated_at: nowIso(-20000), deleted_at: null, deleted_by: null },
      { id: crypto.randomUUID(), workspace_id: wsId, fund_id: opFund.id, transaction_type: "expense", amount: 8_500_000, transaction_date: todayVnIso(0), source_or_purpose: "Tạm ứng thay đèn LED sảnh thang máy B2", counterparty: "Kỹ thuật viên Lê Văn Hùng", status: "pending", category: "Sửa chữa kỹ thuật", description: "Chờ BQT duyệt chứng từ bàn giao", notes: null, created_by: adminId, updated_by: adminId, created_at: nowIso(-10000), updated_at: nowIso(-10000), deleted_at: null, deleted_by: null },
      { id: crypto.randomUUID(), workspace_id: wsId, fund_id: boardFund.id, transaction_type: "income", amount: 25_000_000, transaction_date: todayVnIso(-20), source_or_purpose: "Cấp kinh phí hoạt động BQT quý IV", counterparty: "Quỹ Hoạt động chung cư", status: "completed", category: "Phí quản lý / Đóng góp", description: "Trích chuyển theo quy chế thu chi", notes: null, created_by: ownerId, updated_by: ownerId, created_at: nowIso(-80000), updated_at: nowIso(-80000), deleted_at: null, deleted_by: null },
      { id: crypto.randomUUID(), workspace_id: wsId, fund_id: boardFund.id, transaction_type: "expense", amount: 4_500_000, transaction_date: todayVnIso(-9), source_or_purpose: "Chi văn phòng phẩm & in ấn thông báo", counterparty: "Công ty In Ấn Thành Đạt", status: "completed", category: "Phụ cấp & Hoạt động BQT", description: "In tài liệu họp hội nghị nhà chung cư", notes: null, created_by: adminId, updated_by: adminId, created_at: nowIso(-50000), updated_at: nowIso(-50000), deleted_at: null, deleted_by: null },
      { id: crypto.randomUUID(), workspace_id: wsId, fund_id: boardFund.id, transaction_type: "expense", amount: 12_000_000, transaction_date: todayVnIso(-3), source_or_purpose: "Phụ cấp họp BQT định kỳ tháng", counterparty: "Thành viên Ban Quản trị", status: "completed", category: "Phụ cấp & Hoạt động BQT", description: "Chi theo quy chế tài chính BQT", notes: null, created_by: adminId, updated_by: adminId, created_at: nowIso(-30000), updated_at: nowIso(-30000), deleted_at: null, deleted_by: null },
      { id: crypto.randomUUID(), workspace_id: wsId, fund_id: boardFund.id, transaction_type: "expense", amount: 3_200_000, transaction_date: todayVnIso(-1), source_or_purpose: "Chi tiếp đón đoàn kiểm định an toàn PCCC", counterparty: "Thư ký BQT Nguyễn Thị Mai", status: "pending", category: "Phụ cấp & Hoạt động BQT", description: "Đang hoàn thiện hóa đơn", notes: null, created_by: adminId, updated_by: adminId, created_at: nowIso(-15000), updated_at: nowIso(-15000), deleted_at: null, deleted_by: null },
    );

    db.maintenance_spending.push(
      { id: crypto.randomUUID(), workspace_id: wsId, title: "Thay cáp tải thang máy P2 - Tòa B1", purpose: "Thay thế định kỳ theo khuyến cáo kiểm định an toàn", amount: 145_000_000, spending_date: todayVnIso(-10), category: "Thay thế thiết bị", vendor: "Thang máy Phương Đông", tower_id: towerAId, system_id: sysLiftId, asset_id: assetLiftId, status: "spent", notes: "Đã nghiệm thu bàn giao", created_by: ownerId, updated_by: ownerId, created_at: nowIso(-10000), updated_at: nowIso(-10000), deleted_at: null, deleted_by: null },
      { id: crypto.randomUUID(), workspace_id: wsId, title: "Bảo dưỡng đại tu máy phát điện 800kVA", purpose: "Thay lọc dầu, lọc gió và hiệu chuẩn tủ ATS", amount: 62_000_000, spending_date: todayVnIso(-28), category: "Bảo trì định kỳ", vendor: "Năng Lượng Việt", tower_id: towerAId, system_id: sysGenId, asset_id: assetGenId, status: "spent", notes: "Đã có biên bản thử tải 100%", created_by: ownerId, updated_by: ownerId, created_at: nowIso(-28000), updated_at: nowIso(-28000), deleted_at: null, deleted_by: null },
      { id: crypto.randomUUID(), workspace_id: wsId, title: "Thay cụm van 1 chiều & biến tần bơm P01", purpose: "Khắc phục sụt áp đường ống trục chính B1-B2", amount: 38_000_000, spending_date: todayVnIso(-45), category: "Sửa chữa lớn", vendor: "Cơ điện Minh Phát", tower_id: towerAId, system_id: sysPumpId, asset_id: assetPumpId, status: "spent", notes: "Bảo hành thiết bị 24 tháng", created_by: adminId, updated_by: adminId, created_at: nowIso(-45000), updated_at: nowIso(-45000), deleted_at: null, deleted_by: null },
      { id: crypto.randomUUID(), workspace_id: wsId, title: "Chống thấm bể nước ngầm B2", purpose: "Dự toán hạng mục xử lý cổ ống và thành bể Q4", amount: 85_000_000, spending_date: todayVnIso(15), category: "Bảo trì định kỳ", vendor: "Sika Xây Dựng", tower_id: towerAId, system_id: sysPumpId, asset_id: null, status: "planned", notes: "Đang lấy 3 báo giá so sánh", created_by: adminId, updated_by: adminId, created_at: nowIso(), updated_at: nowIso(), deleted_at: null, deleted_by: null },
      { id: crypto.randomUUID(), workspace_id: wsId, title: "Sơn chống thấm mái sảnh Tòa B1", purpose: `Quyết toán hạng mục năm ${yr - 1}`, amount: 110_000_000, spending_date: `${yr - 1}-11-18`, category: "Bảo trì định kỳ", vendor: "Xây Dựng Nam Việt", tower_id: towerAId, system_id: null, asset_id: null, status: "spent", notes: `Hoàn tất năm ${yr - 1}`, created_by: ownerId, updated_by: ownerId, created_at: nowIso(-90000), updated_at: nowIso(-90000), deleted_at: null, deleted_by: null },
    );

    const issueLeakId = crypto.randomUUID();
    const issueLiftId = crypto.randomUUID();
    const issueLightId = crypto.randomUUID();
    db.issues.push(
      { id: issueLeakId, workspace_id: wsId, title: "Rò rỉ đường ống cấp nước hầm B2", description: "Nước thấm nhẹ tại khớp nối van chính gần bơm P01, cần thay gioăng và siết lại mặt bích trong tuần.", category: "Cấp thoát nước", location: "Tầng hầm B2 - Tòa B1", source: "personal_observation", responsible_party: "Kỹ thuật BQL", resolution_details: null, notes: "Đã kê khay hứng tạm", priority: "high", status: "in_progress", system_id: sysPumpId, asset_id: assetPumpId, apartment_id: null, inspection_item_id: null, reported_at: nowIso(-86400000), resolved_at: null, created_by: editorId, updated_by: editorId, created_at: nowIso(), updated_at: nowIso(), deleted_at: null, deleted_by: null },
      { id: issueLiftId, workspace_id: wsId, title: "Cửa thang máy P2 B1 tầng 12 đóng hơi rung", description: "Cư dân phản ánh có tiếng kêu nhẹ khi đóng mở cửa cabin tại tầng 12, đã báo nhà thầu Phương Đông kiểm tra.", category: "Thang máy", location: "Tầng 12 - Tòa B1", source: "resident_feedback", responsible_party: "Thang máy Phương Đông", resolution_details: null, notes: null, priority: "medium", status: "open", system_id: sysLiftId, asset_id: assetLiftId, apartment_id: apt1205AId, inspection_item_id: null, reported_at: nowIso(-3600000), resolved_at: null, created_by: adminId, updated_by: adminId, created_at: nowIso(), updated_at: nowIso(), deleted_at: null, deleted_by: null },
      { id: issueLightId, workspace_id: wsId, title: "Đèn sảnh thang máy B2 tầng 5 giảm sáng", description: "2 bóng LED downlight sảnh B2 bị yếu sáng, cần BQL lên danh sách thay thế theo đợt bảo trì chiếu sáng.", category: "Hệ thống điện", location: "Tầng 5 - Tòa B2", source: "bql_report", responsible_party: "Kỹ thuật BQL", resolution_details: null, notes: null, priority: "low", status: "open", system_id: sysGenId, asset_id: null, apartment_id: null, inspection_item_id: null, reported_at: nowIso(-172800000), resolved_at: null, created_by: adminId, updated_by: adminId, created_at: nowIso(), updated_at: nowIso(), deleted_at: null, deleted_by: null },
    );

    const maintId = crypto.randomUUID();
    db.maintenance_records.push(
      {
        id: crypto.randomUUID(), workspace_id: wsId, asset_id: assetLiftId, system_id: sysLiftB1P2Id, issue_id: issueLiftId, tower_id: towerB1Id,
        title: "Hiệu chỉnh cửa tầng 12 thang máy P2", scheduled_at: todayVnIso(0), completed_at: null, recurrence: "none",
        vendor: "Thang máy Phương Đông", cost: 2_800_000, status: "in_progress",
        notes: "Kiểm tra puly dẫn động, vệ sinh rãnh trượt cửa tầng 12 và cân chỉnh cảm biến photocell.",
        created_by: adminId, updated_by: adminId, created_at: nowIso(), updated_at: nowIso(), deleted_at: null, deleted_by: null,
      },
      {
        id: maintId, workspace_id: wsId, asset_id: assetPumpId, system_id: sysPumpId, issue_id: issueLeakId, tower_id: towerB1Id,
        title: "Bảo dưỡng & siết lại mặt bích bơm P01", scheduled_at: todayVnIso(2), completed_at: null, recurrence: "quarterly",
        vendor: "Cơ điện Minh Phát", cost: 4_500_000, status: "planned",
        notes: "Siết lại mặt bích đầu đẩy bơm P01, thay gioăng cao su chịu áp và kiểm tra van một chiều.",
        created_by: editorId, updated_by: editorId, created_at: nowIso(), updated_at: nowIso(), deleted_at: null, deleted_by: null,
      },
      {
        id: crypto.randomUUID(), workspace_id: wsId, asset_id: assetFirePanelId, system_id: sysFireId, issue_id: null, tower_id: towerB1Id,
        title: "Kiểm tra áp suất bình khí & đầu báo khói PCCC", scheduled_at: todayVnIso(5), completed_at: null, recurrence: "monthly",
        vendor: "An Toàn PCCC Sài Gòn", cost: 6_200_000, status: "planned",
        notes: "Kiểm tra tủ trung tâm báo cháy Notifier, đo áp suất đường ống chữa cháy vách tường và test chuông còi.",
        created_by: adminId, updated_by: adminId, created_at: nowIso(), updated_at: nowIso(), deleted_at: null, deleted_by: null,
      },
      {
        id: crypto.randomUUID(), workspace_id: wsId, asset_id: assetGenId, system_id: sysGenId, issue_id: null, tower_id: towerB1Id,
        title: "Chạy thử tải máy phát điện dự phòng", scheduled_at: todayVnIso(-7), completed_at: todayVnIso(-7), recurrence: "monthly",
        vendor: "Năng Lượng Việt", cost: 3_200_000, status: "completed",
        notes: "Chạy không tải 30 phút, kiểm tra ATS chuyển nguồn, mức dầu nhớt, nước làm mát và điện áp ắc quy.",
        created_by: editorId, updated_by: editorId, created_at: nowIso(), updated_at: nowIso(), deleted_at: null, deleted_by: null,
      },
      {
        id: crypto.randomUUID(), workspace_id: wsId, asset_id: assetLiftP1Id, system_id: sysLiftB1P1Id, issue_id: null, tower_id: towerB1Id,
        title: "Bảo dưỡng định kỳ thang máy P1 - Tòa B1", scheduled_at: todayVnIso(-14), completed_at: todayVnIso(-14), recurrence: "monthly",
        vendor: "Thang máy Phương Đông", cost: 3_800_000, status: "completed",
        notes: "Tra dầu ray dẫn hướng cabin và đối trọng, kiểm tra cáp tải, phanh điện từ và liên lạc cứu hộ.",
        created_by: ownerId, updated_by: ownerId, created_at: nowIso(), updated_at: nowIso(), deleted_at: null, deleted_by: null,
      },
      {
        id: crypto.randomUUID(), workspace_id: wsId, asset_id: assetLiftB2Id, system_id: sysLiftB2P1Id, issue_id: null, tower_id: towerB2Id,
        title: "Kiểm định an toàn thang máy P1 - Tòa B2", scheduled_at: todayVnIso(-18), completed_at: todayVnIso(-18), recurrence: "yearly",
        vendor: "Thang máy Phương Đông", cost: 5_500_000, status: "completed",
        notes: "Thử tải định kỳ 125% tải trọng, kiểm tra bộ khống chế vượt tốc và cấp tem kiểm định mới.",
        created_by: ownerId, updated_by: ownerId, created_at: nowIso(), updated_at: nowIso(), deleted_at: null, deleted_by: null,
      },
      {
        id: crypto.randomUUID(), workspace_id: wsId, asset_id: assetPump2Id, system_id: sysPumpId, issue_id: null, tower_id: towerB1Id,
        title: "Thau rửa bể nước ngầm & bảo trì bơm P02", scheduled_at: todayVnIso(-25), completed_at: todayVnIso(-25), recurrence: "quarterly",
        vendor: "Cơ điện Minh Phát", cost: 9_800_000, status: "completed",
        notes: "Vệ sinh khử khuẩn bể nước sinh hoạt B1-B2, kiểm tra phao điện và độ cách điện động cơ bơm P02.",
        created_by: ownerId, updated_by: ownerId, created_at: nowIso(), updated_at: nowIso(), deleted_at: null, deleted_by: null,
      },
    );

    // Tasks: overdue, due today, high/medium/low priority, completed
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
        id: crypto.randomUUID(), workspace_id: wsId, title: "Nghiệm thu sửa cửa thang máy P2 Tòa B1", description: "Giám sát nhà thầu Phương Đông bàn giao sau chỉnh cửa tầng 12",
        category: "Kỹ thuật", priority: "high", status: "todo", start_date: todayVnIso(0), due_date: todayVnIso(2),
        completed_at: null, assigned_to: adminId, related_apartment_id: apt1205AId, related_issue_id: issueLiftId, related_asset_id: assetLiftId,
        related_transaction_id: null, related_maintenance_id: null, notes: "Chụp ảnh nghiệm thu trước khi thanh toán",
        created_by: adminId, updated_by: adminId, created_at: nowIso(-3500), updated_at: nowIso(-3500), deleted_at: null, deleted_by: null,
      },
      {
        id: crypto.randomUUID(), workspace_id: wsId, title: "Gửi thông báo lịch bảo trì thang máy & bơm nước", description: "Dán bảng tin sảnh và gửi nhóm cư dân B1-B2",
        category: "Cư dân", priority: "medium", status: "waiting", start_date: todayVnIso(0), due_date: todayVnIso(3),
        completed_at: null, assigned_to: ownerId, related_apartment_id: apt1205AId, related_issue_id: issueLiftId, related_asset_id: assetLiftId,
        related_transaction_id: null, related_maintenance_id: null, notes: null,
        created_by: adminId, updated_by: adminId, created_at: nowIso(-3000), updated_at: nowIso(-3000), deleted_at: null, deleted_by: null,
      },
      {
        id: crypto.randomUUID(), workspace_id: wsId, title: "Đối soát biên bản bảo trì hệ thống PCCC quý IV", description: "Kiểm tra chữ ký xác nhận BQL và hồ sơ lưu trữ",
        category: "BQT", priority: "medium", status: "todo", start_date: todayVnIso(0), due_date: todayVnIso(5),
        completed_at: null, assigned_to: ownerId, related_apartment_id: null, related_issue_id: null, related_asset_id: assetFirePanelId,
        related_transaction_id: null, related_maintenance_id: null, notes: null,
        created_by: ownerId, updated_by: ownerId, created_at: nowIso(-2000), updated_at: nowIso(-2000), deleted_at: null, deleted_by: null,
      },
      {
        id: crypto.randomUUID(), workspace_id: wsId, title: "Đôn đốc BQL bổ sung nhật ký thay đèn khu B2", description: "Tổng hợp các điểm đèn yếu sáng tầng 5-8 B2",
        category: "Kỹ thuật", priority: "low", status: "waiting", start_date: todayVnIso(0), due_date: todayVnIso(7),
        completed_at: null, assigned_to: editorId, related_apartment_id: null, related_issue_id: issueLightId, related_asset_id: null,
        related_transaction_id: null, related_maintenance_id: null, notes: null,
        created_by: adminId, updated_by: adminId, created_at: nowIso(-1000), updated_at: nowIso(-1000), deleted_at: null, deleted_by: null,
      },
    );

    // Inspection + items
    const inspId = crypto.randomUUID();
    db.inspections.push({
      id: inspId, workspace_id: wsId, title: "Kiểm tra tầng hầm B1-B2 định kỳ tuần", template_name: "Tầng hầm",
      area_location: "Tầng hầm Tòa B1", tower_id: towerAId, inspected_at: todayVnIso(), status: "in_progress",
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
      title: "Đèn hành lang tầng 9 Tòa B2 nhấp nháy",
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
    if (member.role === "owner" || member.role === "admin" || Boolean(member.is_system_admin)) return true;
    const pos = typeof member.board_position === "string" ? member.board_position.trim() : "";
    const hasSpecificRoleRules = Boolean(pos && db.role_permissions.some((rp) => rp.workspace_id === wsId && rp.role === pos));
    const candidates =
      pos === "Thành viên"
        ? (member.role === "viewer" ? ["Thành viên", "viewer"] : ["Thành viên", "editor"])
        : hasSpecificRoleRules
          ? [pos]
          : pos === "Trưởng ban"
            ? ["Trưởng ban", "owner"]
            : pos === "Phó ban"
              ? ["Phó ban", "admin"]
              : member.role === "viewer"
                ? ["viewer"]
                : ["Thành viên", "editor"];
    const matching = db.role_permissions
      .filter((rp) => rp.workspace_id === wsId && candidates.includes(String(rp.role)) && rp.module === mod && rp.action === act)
      .sort((a, b) => {
        const tsDiff = String(b.updated_at ?? "").localeCompare(String(a.updated_at ?? ""));
        if (tsDiff !== 0) return tsDiff;
        return Number(b.role === pos) - Number(a.role === pos);
      });
    return Boolean(matching[0]?.allowed);
  }

  function isAdmin(wsId: string, userId: string): boolean {
    const member = isWorkspaceMember(wsId, userId);
    return member?.role === "owner" || member?.role === "admin" || Boolean(member?.is_system_admin);
  }

  function parseFilterValue(raw: string): { op: string; val: string } {
    const idx = raw.indexOf(".");
    if (idx === -1) return { op: "eq", val: raw };
    return { op: raw.slice(0, idx), val: raw.slice(idx + 1) };
  }

  function matchesCondition(cell: unknown, op: string, val: string): boolean {
    if (op === "eq") {
      if (val === "true") return cell === true;
      if (val === "false") return cell === false;
      return String(cell ?? "") === val;
    }
    if (op === "is") {
      if (val === "null") return cell === null || cell === undefined;
      if (val === "not.null") return cell !== null && cell !== undefined;
    }
    if (op === "ilike") {
      const needle = val.replace(/\*/g, "").toLowerCase();
      return String(cell ?? "").toLowerCase().includes(needle);
    }
    if (op === "in") {
      const inner = val.replace(/^\(|\)$/g, "");
      const allowed = new Set(inner ? inner.split(",") : []);
      return allowed.has(String(cell ?? ""));
    }
    if (op === "lt") return String(cell ?? "") < val;
    if (op === "lte") return String(cell ?? "") <= val;
    if (op === "gt") return String(cell ?? "") > val;
    if (op === "gte") return String(cell ?? "") >= val;
    return true;
  }

  function matchesFilters(row: Record<string, unknown>, params: URLSearchParams): boolean {
    for (const [key, raw] of params.entries()) {
      if (["select", "order", "limit", "offset", "on_conflict"].includes(key)) continue;
      if (key === "or") {
        const inner = raw.trim().replace(/^\(|\)$/g, "");
        const branches = inner.split(",").map((b) => b.trim()).filter(Boolean);
        const anyMatched = branches.some((branch) => {
          const dot1 = branch.indexOf(".");
          if (dot1 <= 0) return false;
          const col = branch.slice(0, dot1);
          const { op, val } = parseFilterValue(branch.slice(dot1 + 1));
          return matchesCondition(row[col], op, val);
        });
        if (!anyMatched) return false;
        continue;
      }
      const { op, val } = parseFilterValue(raw);
      if (!matchesCondition(row[key], op, val)) return false;
    }
    return true;
  }

  function applyRlsSelect(table: TableName, row: Record<string, unknown>, userId: string): boolean {
    if (table === "workspaces") return Boolean(isWorkspaceMember(String(row.id), userId));
    if (table === "workspace_members") return row.user_id === userId || Boolean(isWorkspaceMember(String(row.workspace_id), userId));
    if (table === "role_permissions") return Boolean(isWorkspaceMember(String(row.workspace_id), userId));
    if (table === "invitations" || table === "audit_events") return isAdmin(String(row.workspace_id), userId);
    if (table === "admin_transfer_requests") {
      return row.from_user_id === userId || row.to_user_id === userId || isAdmin(String(row.workspace_id), userId);
    }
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
        const cmp = typeof av === "number" && typeof bv === "number"
          ? av - bv
          : String(av).localeCompare(String(bv));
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
        const completedTxs = txs.filter((t) => (t.status ?? "completed") === "completed");
        const pendingTxs = txs.filter((t) => t.status === "pending");
        const income = completedTxs.filter((t) => t.transaction_type === "income").reduce((s, t) => s + Number(t.amount), 0);
        const expense = completedTxs.filter((t) => t.transaction_type === "expense").reduce((s, t) => s + Number(t.amount), 0);
        const pendingIncome = pendingTxs.filter((t) => t.transaction_type === "income").reduce((s, t) => s + Number(t.amount), 0);
        const pendingExpense = pendingTxs.filter((t) => t.transaction_type === "expense").reduce((s, t) => s + Number(t.amount), 0);
        const latest = txs[0]
          ? {
              id: txs[0].id,
              transactionType: txs[0].transaction_type,
              amount: txs[0].amount,
              transactionDate: txs[0].transaction_date,
              sourceOrPurpose: txs[0].source_or_purpose,
              counterparty: txs[0].counterparty ?? null,
              status: txs[0].status ?? "completed",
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
          pendingIncome,
          pendingExpense,
          currentBalance: Number(f.opening_balance) + income - expense,
          latestTransaction: latest,
        };
      });
    const maintFund = db.funds.find((f) => f.workspace_id === wsId && f.kind === "maintenance" && f.deleted_at == null);
    const openingDate = maintFund?.opening_balance_date ? String(maintFund.opening_balance_date) : null;
    const spentSinceOpening = db.maintenance_spending
      .filter(
        (s) =>
          s.workspace_id === wsId &&
          s.deleted_at == null &&
          s.status === "spent" &&
          (!openingDate || String(s.spending_date) >= openingDate),
      )
      .reduce((sum, s) => sum + Number(s.amount), 0);
    const currentBalance = Number(maintFund?.opening_balance ?? 0) - spentSinceOpening;

    const limitRow = db.maintenance_limits.find((m) => m.workspace_id === wsId && m.year === year && m.deleted_at == null);
    const annualLimit = Number(limitRow?.annual_limit ?? 0);
    const yearSpending = db.maintenance_spending.filter(
      (s) => s.workspace_id === wsId && s.deleted_at == null && String(s.spending_date).startsWith(`${year}-`),
    );
    const actualSpent = yearSpending.filter((s) => s.status === "spent").reduce((sum, s) => sum + Number(s.amount), 0);
    const planned = yearSpending.filter((s) => s.status === "planned").reduce((sum, s) => sum + Number(s.amount), 0);
    const usagePercent = annualLimit > 0 ? Math.round((actualSpent * 1000) / annualLimit) / 10 : 0;
    const sortedYearSpending = [...yearSpending].sort((a, b) => {
      const aPref = a.status === "spent" || String(a.spending_date) <= vnToday ? 0 : 1;
      const bPref = b.status === "spent" || String(b.spending_date) <= vnToday ? 0 : 1;
      if (aPref !== bPref) return aPref - bPref;
      return String(b.spending_date).localeCompare(String(a.spending_date)) || String(b.created_at).localeCompare(String(a.created_at));
    });
    const latestSpRow = sortedYearSpending[0];
    const latestSpending = latestSpRow
      ? {
          id: latestSpRow.id,
          title: latestSpRow.title,
          amount: latestSpRow.amount,
          spendingDate: latestSpRow.spending_date,
          status: latestSpRow.status,
          vendor: latestSpRow.vendor ?? null,
        }
      : null;
    return {
      funds,
      maintenance: {
        fundId: maintFund?.id ?? null,
        openingBalance: Number(maintFund?.opening_balance ?? 0),
        openingBalanceDate: openingDate,
        fundUpdatedAt: maintFund?.updated_at ?? null,
        currentBalance,
        annualLimit,
        actualSpent,
        planned,
        remainingLimit: annualLimit - actualSpent,
        usagePercent,
        year,
        asOf: vnToday,
        latestSpending,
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
    if (!member || (member.role !== "owner" && member.role !== "admin" && !Boolean(member.is_system_admin))) {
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
    if (!member || (member.role !== "owner" && member.role !== "admin" && !Boolean(member.is_system_admin))) {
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

  function serializeAuthUser(user: LocalAuthUser) {
    return {
      id: user.id,
      email: user.email,
      user_metadata: {
        full_name: user.display_name,
        phone: user.phone ?? "",
        avatar_url: user.avatar_url ?? null,
      },
    };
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
      user: serializeAuthUser(user),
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

    if (p === "/auth/v1/recover" && request.method === "POST") {
      const body = await request.json().catch(() => ({})) as Record<string, unknown>;
      const email = String(body.email ?? "").trim().toLowerCase();
      if (!email || !email.includes("@")) {
        return jsonRes({ msg: "Email không hợp lệ." }, 422);
      }
      return jsonRes({}, 200);
    }

    if (p === "/auth/v1/user" && request.method === "GET") {
      try {
        const auth = resolveSession(request.headers.get("authorization"));
        if (!auth.user) return jsonRes({ msg: "Invalid session" }, 401);
        return jsonRes(serializeAuthUser(auth.user));
      } catch {
        return jsonRes({ msg: "Invalid session" }, 401);
      }
    }

    if (p === "/auth/v1/user" && request.method === "PUT") {
      try {
        const auth = resolveSession(request.headers.get("authorization"));
        if (!auth.user) return jsonRes({ msg: "Invalid session" }, 401);
        const body = await request.json() as { password?: string; data?: Record<string, unknown> };
        if (typeof body.password === "string") {
          if (body.password.length < 6) {
            return jsonRes({ msg: "Mật khẩu mới phải có tối thiểu 6 ký tự." }, 422);
          }
          auth.user.password = body.password;
        }
        if (body.data && typeof body.data === "object") {
          if (typeof body.data.full_name === "string" && body.data.full_name.trim()) {
            auth.user.display_name = body.data.full_name.trim();
          }
          if (typeof body.data.phone === "string") {
            auth.user.phone = body.data.phone.trim();
          }
          if (body.data.avatar_url !== undefined) {
            auth.user.avatar_url = typeof body.data.avatar_url === "string" && body.data.avatar_url.trim()
              ? body.data.avatar_url.trim()
              : null;
          }
        }
        persist();
        return jsonRes(serializeAuthUser(auth.user));
      } catch {
        return jsonRes({ msg: "Invalid session" }, 401);
      }
    }

    if (p === "/auth/v1/admin/users" && request.method === "POST") {
      try {
        const auth = resolveSession(request.headers.get("authorization"));
        if (!auth.isServiceRole) return jsonRes({ msg: "Service role required" }, 403);
        const body = await request.json() as {
          email?: string;
          password?: string;
          user_metadata?: Record<string, unknown>;
        };
        const email = String(body.email ?? "").trim().toLowerCase();
        const password = String(body.password ?? "");
        if (!email || password.length < 6) {
          return jsonRes({ msg: "Email và mật khẩu (tối thiểu 6 ký tự) là bắt buộc." }, 422);
        }
        if (db.auth_users.some((u) => u.email === email)) {
          return jsonRes({ msg: "User already registered" }, 422);
        }
        const meta = body.user_metadata ?? {};
        const id = seedAuthUser(
          email,
          password,
          typeof meta.full_name === "string" && meta.full_name.trim() ? meta.full_name.trim() : email.split("@")[0],
          typeof meta.phone === "string" ? meta.phone.trim() : "",
        );
        const created = db.auth_users.find((u) => u.id === id)!;
        return jsonRes(serializeAuthUser(created), 200);
      } catch {
        return jsonRes({ msg: "Unauthorized" }, 401);
      }
    }

    const adminUserMatch = p.match(/^\/auth\/v1\/admin\/users\/([^/]+)$/);
    if (adminUserMatch) {
      try {
        const auth = resolveSession(request.headers.get("authorization"));
        if (!auth.isServiceRole) return jsonRes({ msg: "Service role required" }, 403);
        const targetIdx = db.auth_users.findIndex((u) => u.id === decodeURIComponent(adminUserMatch[1]));
        if (targetIdx === -1) return jsonRes({ msg: "User not found" }, 404);
        const target = db.auth_users[targetIdx];
        if (request.method === "GET") {
          return jsonRes(serializeAuthUser(target));
        }
        if (request.method === "DELETE") {
          db.auth_users.splice(targetIdx, 1);
          persist();
          return jsonRes({}, 200);
        }
        if (request.method === "PUT") {
          const body = await request.json() as { user_metadata?: Record<string, unknown> };
          if (body?.user_metadata && typeof body.user_metadata.phone === "string") {
            target.phone = body.user_metadata.phone.trim();
          }
          if (body?.user_metadata && typeof body.user_metadata.full_name === "string" && body.user_metadata.full_name.trim()) {
            target.display_name = body.user_metadata.full_name.trim();
          }
          persist();
          return jsonRes(serializeAuthUser(target));
        }
      } catch {
        return jsonRes({ msg: "Unauthorized" }, 401);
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
          const rawInviteRole = String(invite.role ?? "Thành viên").trim() || "Thành viên";
          const lowerInviteRole = rawInviteRole.toLowerCase();
          let mappedRole = "editor";
          let resolvedPos = rawInviteRole;
          if (["admin", "owner", "trưởng ban", "phó ban"].includes(lowerInviteRole)) {
            mappedRole = "admin";
            if (lowerInviteRole === "admin") resolvedPos = "Phó ban";
            if (lowerInviteRole === "owner") resolvedPos = "Trưởng ban";
          } else if (lowerInviteRole === "viewer") {
            mappedRole = "viewer";
            resolvedPos = "Thành viên";
          } else if (lowerInviteRole === "editor") {
            resolvedPos = "Thành viên";
          }
          db.workspace_members.push({
            workspace_id: invite.workspace_id,
            user_id: userId,
            role: mappedRole,
            board_position: resolvedPos,
            is_system_admin: false,
            status: "active",
            invited_by: invite.invited_by,
            apartment_code: String(invite.apartment_code ?? ""),
            joined_at: nowIso(),
            updated_at: nowIso(),
          });
          const invitedFullName = String(invite.full_name ?? "").trim();
          const invitedPhone = String(invite.phone ?? "").trim();
          const targetAuth = db.auth_users.find((u) => u.id === userId);
          if (targetAuth) {
            if (!targetAuth.display_name && invitedFullName) {
              targetAuth.display_name = invitedFullName;
            }
            if (!targetAuth.phone && invitedPhone) {
              targetAuth.phone = invitedPhone;
            }
          }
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
          return jsonRes({ workspace_id: invite.workspace_id, role: mappedRole, board_position: resolvedPos });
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
              const fallbackPos = m.role === "owner" ? "Trưởng ban" : m.role === "admin" ? "Phó ban" : "Thành viên";
              return {
                user_id: m.user_id,
                email: u?.email ?? null,
                display_name: u?.display_name ?? null,
                phone: u?.phone ?? "",
                avatar_url: u?.avatar_url ?? null,
                role: m.role,
                board_position: m.board_position ?? fallbackPos,
                is_system_admin: m.is_system_admin ?? (m.role === "owner"),
                status: m.status,
                pending_connection: Boolean(m.pending_connection),
                joined_at: m.joined_at,
                invited_by: m.invited_by,
                apartment_code: String(m.apartment_code ?? ""),
              };
            });
          return jsonRes(rows);
        }
        if (fn === "provision_workspace_member") {
          if (!auth.isServiceRole) return jsonRes({ message: "Service role required" }, 403);
          const wsId = String(body.p_workspace_id);
          const userId = String(body.p_user_id);
          const invitedBy = String(body.p_invited_by);
          const rawPos = String(body.p_role_name ?? "Thành viên").trim() || "Thành viên";
          const lowerPos = rawPos.toLowerCase();
          if (lowerPos === "owner") return jsonRes({ message: "Cannot create owner" }, 409);
          if (db.workspace_members.some((m) => m.user_id === userId)) return jsonRes({ message: "Already in workspace" }, 409);
          let mappedRole = "editor";
          let resolvedPos = rawPos;
          if (lowerPos === "viewer" || lowerPos === "chỉ xem") {
            mappedRole = "viewer";
            if (lowerPos === "viewer") resolvedPos = "Thành viên";
          } else if (lowerPos === "editor") {
            resolvedPos = "Thành viên";
          } else if (lowerPos === "admin") {
            resolvedPos = "Phó ban";
          }
          db.workspace_members.push({
            workspace_id: wsId,
            user_id: userId,
            role: mappedRole,
            board_position: resolvedPos,
            is_system_admin: false,
            status: "active",
            pending_connection: true,
            invited_by: invitedBy,
            apartment_code: String(body.p_apartment_code ?? "").trim(),
            joined_at: nowIso(),
            updated_at: nowIso(),
          });
          persist();
          return jsonRes({
            workspace_id: wsId,
            user_id: userId,
            role: mappedRole,
            board_position: resolvedPos,
            is_system_admin: false,
            pending_connection: true,
          });
        }
        if (fn === "clear_my_pending_connection") {
          if (!auth.user) return jsonRes(false);
          let changed = false;
          for (const m of db.workspace_members) {
            if (m.user_id === auth.user.id && Boolean(m.pending_connection)) {
              m.pending_connection = false;
              m.updated_at = nowIso();
              changed = true;
            }
          }
          if (changed) persist();
          return jsonRes(changed);
        }
        if (fn === "transfer_system_admin") {
          if (!auth.isServiceRole) return jsonRes({ message: "Service role required" }, 403);
          const wsId = String(body.p_workspace_id);
          const targetUserId = String(body.p_target_user_id);
          const target = db.workspace_members.find((m) => m.workspace_id === wsId && m.user_id === targetUserId && m.status === "active");
          if (!target) return jsonRes({ message: "Target must be an active member" }, 400);
          for (const m of db.workspace_members) {
            if (m.workspace_id === wsId) {
              m.is_system_admin = m.user_id === targetUserId;
              m.updated_at = nowIso();
            }
          }
          persist();
          return jsonRes(null);
        }
        if (fn === "request_admin_transfer") {
          if (!auth.isServiceRole) return jsonRes({ message: "Service role required" }, 403);
          const wsId = String(body.p_workspace_id);
          const actorId = String(body.p_actor_id);
          const targetUserId = String(body.p_target_user_id);
          if (actorId === targetUserId) return jsonRes({ message: "Cannot transfer to self" }, 400);
          const actorMember = db.workspace_members.find(
            (m) => m.workspace_id === wsId && m.user_id === actorId && m.status === "active" &&
              (m.role === "owner" || m.role === "admin" || Boolean(m.is_system_admin)),
          );
          const targetMember = db.workspace_members.find(
            (m) => m.workspace_id === wsId && m.user_id === targetUserId && m.status === "active",
          );
          if (!actorMember || !targetMember) return jsonRes({ message: "Invalid actor or target" }, 400);
          db.admin_transfer_requests ??= [];
          for (const reqRow of db.admin_transfer_requests) {
            if (reqRow.workspace_id === wsId && reqRow.status === "pending") {
              reqRow.status = "cancelled";
              reqRow.responded_at = nowIso();
            }
          }
          const fromUser = db.auth_users.find((u) => u.id === actorId);
          const toUser = db.auth_users.find((u) => u.id === targetUserId);
          const fromName = String(fromUser?.display_name || fromUser?.email?.split("@")[0] || "Admin");
          const toName = String(toUser?.display_name || toUser?.email?.split("@")[0] || "Thành viên");
          const createdRow: Record<string, unknown> = {
            id: crypto.randomUUID(),
            workspace_id: wsId,
            from_user_id: actorId,
            from_user_name: fromName,
            to_user_id: targetUserId,
            to_user_name: toName,
            status: "pending",
            created_at: nowIso(),
            responded_at: null,
          };
          db.admin_transfer_requests.unshift(createdRow);
          db.audit_events.push({
            id: crypto.randomUUID(),
            workspace_id: wsId,
            actor_id: actorId,
            event_type: "admin_transfer.requested",
            target_type: "admin_transfer_requests",
            target_id: createdRow.id,
            created_at: nowIso(),
          });
          persist();
          return jsonRes({
            id: createdRow.id,
            workspaceId: createdRow.workspace_id,
            fromUserId: createdRow.from_user_id,
            fromUserName: createdRow.from_user_name,
            toUserId: createdRow.to_user_id,
            toUserName: createdRow.to_user_name,
            status: createdRow.status,
            createdAt: createdRow.created_at,
          });
        }
        if (fn === "respond_admin_transfer") {
          if (!auth.isServiceRole) return jsonRes({ message: "Service role required" }, 403);
          const wsId = String(body.p_workspace_id);
          const requestId = String(body.p_request_id);
          const actorId = String(body.p_actor_id);
          const decision = String(body.p_decision);
          db.admin_transfer_requests ??= [];
          const reqRow = db.admin_transfer_requests.find(
            (r) => r.id === requestId && r.workspace_id === wsId && r.status === "pending",
          );
          if (!reqRow) return jsonRes({ message: "Pending transfer request not found" }, 409);
          if (decision === "cancelled") {
            if (actorId !== reqRow.from_user_id && !isAdmin(wsId, actorId)) {
              return jsonRes({ message: "Forbidden" }, 403);
            }
            reqRow.status = "cancelled";
            reqRow.responded_at = nowIso();
            db.audit_events.push({
              id: crypto.randomUUID(),
              workspace_id: wsId,
              actor_id: actorId,
              event_type: "admin_transfer.cancelled",
              target_type: "admin_transfer_requests",
              target_id: reqRow.id,
              created_at: nowIso(),
            });
            persist();
            return jsonRes({ status: "cancelled", id: reqRow.id });
          }
          if (actorId !== reqRow.to_user_id) {
            return jsonRes({ message: "Only recipient can accept or reject" }, 409);
          }
          if (decision === "rejected") {
            reqRow.status = "rejected";
            reqRow.responded_at = nowIso();
            db.audit_events.push({
              id: crypto.randomUUID(),
              workspace_id: wsId,
              actor_id: actorId,
              event_type: "admin_transfer.rejected",
              target_type: "admin_transfer_requests",
              target_id: reqRow.id,
              created_at: nowIso(),
            });
            persist();
            return jsonRes({ status: "rejected", id: reqRow.id });
          }
          if (decision !== "accepted") return jsonRes({ message: "Invalid decision" }, 400);
          const recipient = db.workspace_members.find(
            (m) => m.workspace_id === wsId && m.user_id === reqRow.to_user_id && m.status === "active",
          );
          if (!recipient) return jsonRes({ message: "Recipient not active" }, 409);
          for (const m of db.workspace_members) {
            if (m.workspace_id !== wsId) continue;
            if (m.user_id !== reqRow.to_user_id) {
              m.is_system_admin = false;
              if (m.user_id === reqRow.from_user_id || m.role === "owner") {
                m.role = "editor";
              }
              if (m.user_id === reqRow.from_user_id && (m.board_position === "Trưởng ban" || m.board_position === "Phó ban")) {
                m.board_position = "Thành viên";
              }
              m.updated_at = nowIso();
            }
          }
          recipient.role = "owner";
          recipient.is_system_admin = true;
          if (!String(recipient.board_position ?? "").trim() || recipient.board_position === "Thành viên") {
            recipient.board_position = "Trưởng ban";
          }
          recipient.updated_at = nowIso();
          reqRow.status = "accepted";
          reqRow.responded_at = nowIso();
          db.audit_events.push({
            id: crypto.randomUUID(),
            workspace_id: wsId,
            actor_id: actorId,
            event_type: "admin_transfer.accepted",
            target_type: "admin_transfer_requests",
            target_id: reqRow.id,
            created_at: nowIso(),
          });
          persist();
          return jsonRes({ status: "accepted", id: reqRow.id });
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
            if (String(item.role ?? "").trim().toLowerCase() === "owner") {
              return jsonRes({ message: "Cannot invite owner directly" }, 403);
            }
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
          const codeLower = String(item.code ?? "").trim().toLowerCase();
          if (db.towers.some((t) => t.workspace_id === wsId && t.deleted_at == null && String(t.code).trim().toLowerCase() === codeLower)) {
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
                bathroom_count: null,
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
          const code = formatApartmentCode(Number(floor.floor_number), num, String(tower.code));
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
        if (table === "towers" && row.rented_service_area_sqm === undefined) row.rented_service_area_sqm = 0;
        if (table === "towers" && !row.community_room_status) row.community_room_status = "free";
        if (table === "fund_transactions" && !row.status) row.status = "completed";
        if (table === "tasks" && row.status === "completed" && !row.completed_at) row.completed_at = ts;
        if (table === "issues" && !row.reported_at) row.reported_at = ts;
        if (table === "workspace_catalogs" && row.items === undefined) row.items = [];
        if (table === "workspace_catalogs" && row.active === undefined) row.active = true;
        if (table === "workspace_catalogs" && row.sort_order === undefined) row.sort_order = 0;

        db[table].push(row);

        // Tower auto structure sync (floors, apartment_stacks, apartments)
        if (table === "towers" && !auth.isServiceRole) {
          const perFloor = row.apartments_per_floor !== undefined && row.apartments_per_floor !== null
            ? Math.max(0, Number(row.apartments_per_floor))
            : 0;
          const targetAptFloors = Math.max(
            0,
            Number(row.apartment_floors ?? row.total_floors ?? 0),
          );
          const startFloor = row.service_floors !== undefined && row.service_floors !== null
            ? Math.max(1, Number(row.service_floors) + 1)
            : 1;
          for (let i = 0; i < targetAptFloors; i += 1) {
            const f = startFloor + i;
            if (!db.floors.some((fl) => fl.tower_id === row.id && Number(fl.floor_number) === f && fl.deleted_at == null)) {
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
          if (perFloor > 0) {
            const towerFloors = db.floors
              .filter((fl) => fl.workspace_id === wsId && fl.tower_id === row.id && fl.deleted_at == null)
              .sort((a, b) => Number(a.floor_number) - Number(b.floor_number));
            const towerStacks: Array<Record<string, unknown>> = [];
            for (let sNo = 1; sNo <= perFloor; sNo += 1) {
              let stack = db.apartment_stacks.find(
                (st) => st.workspace_id === wsId && st.tower_id === row.id && Number(st.stack_number) === sNo && st.deleted_at == null,
              );
              if (!stack) {
                const spec = DEFAULT_STACK_SPECS[(sNo - 1) % DEFAULT_STACK_SPECS.length];
                stack = {
                  id: crypto.randomUUID(),
                  workspace_id: wsId,
                  tower_id: row.id,
                  stack_number: sNo,
                  apartment_type: spec[0],
                  bathroom_count: spec[1],
                  area_sqm: spec[2],
                  layout_object_key: null,
                  notes: spec[3],
                  created_by: actorId,
                  updated_by: actorId,
                  created_at: ts,
                  updated_at: ts,
                  deleted_at: null,
                  deleted_by: null,
                };
                db.apartment_stacks.push(stack);
              }
              towerStacks.push(stack);
            }
            for (const fl of towerFloors) {
              for (const st of towerStacks) {
                const sNo = Number(st.stack_number);
                if (!db.apartments.some((a) => a.workspace_id === wsId && a.tower_id === row.id && a.floor_id === fl.id && Number(a.apartment_number) === sNo && a.deleted_at == null)) {
                  db.apartments.push({
                    id: crypto.randomUUID(),
                    workspace_id: wsId,
                    tower_id: row.id,
                    floor_id: fl.id,
                    stack_id: st.id,
                    apartment_number: sNo,
                    apartment_code: formatApartmentCode(Number(fl.floor_number), sNo, String(row.code)),
                    status: "not_handed_over",
                    apartment_type_override: null,
                    bathroom_count_override: null,
                    area_sqm_override: null,
                    contact_name: null,
                    contact_phone: null,
                    contact_email: null,
                    contact_notes: null,
                    tenant_name: null,
                    tenant_phone: null,
                    tenant_email: null,
                    handover_date: null,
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
            if (row.role === "owner" && (patch.role !== undefined || patch.status !== undefined)) {
              return jsonRes({ message: "Owner protected" }, 403);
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
            if (table === "building_profile") {
              const actorMember = isWorkspaceMember(wsId, actorId);
              if (!actorMember?.is_system_admin && actorMember?.role !== "owner" && actorMember?.role !== "admin") {
                return jsonRes({ message: "Admin required for building profile" }, 403);
              }
            }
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
        const oldServiceFloors = row.service_floors;
        const oldAptFloors = row.apartment_floors;
        const oldPerFloor = row.apartments_per_floor;
        Object.assign(row, patch);
        const ts = nowIso(1);
        row.updated_at = ts;
        if (actorId) row.updated_by = actorId;
        if (patch.deleted_at && actorId) row.deleted_by = actorId;

        if (table === "tasks") {
          if (row.status === "completed" && !row.completed_at) row.completed_at = ts;
          else if (row.status !== "completed" && oldStatus === "completed" && patch.completed_at === undefined) row.completed_at = null;
        }
        if (table === "towers" && patch.deleted_at) {
          for (const fl of db.floors) {
            if (fl.workspace_id === wsId && fl.tower_id === row.id && fl.deleted_at == null) {
              fl.deleted_at = ts; fl.deleted_by = actorId;
            }
          }
          for (const st of db.apartment_stacks) {
            if (st.workspace_id === wsId && st.tower_id === row.id && st.deleted_at == null) {
              st.deleted_at = ts; st.deleted_by = actorId;
            }
          }
          for (const apt of db.apartments) {
            if (apt.workspace_id === wsId && apt.tower_id === row.id && apt.deleted_at == null) {
              apt.deleted_at = ts; apt.deleted_by = actorId;
            }
          }
        } else if (table === "towers" && (
          (patch.code !== undefined && patch.code !== oldTowerCode) ||
          (patch.service_floors !== undefined && patch.service_floors !== oldServiceFloors) ||
          (patch.apartment_floors !== undefined && patch.apartment_floors !== oldAptFloors) ||
          (patch.apartments_per_floor !== undefined && patch.apartments_per_floor !== oldPerFloor)
        )) {
          const targetPerFloor = row.apartments_per_floor !== undefined && row.apartments_per_floor !== null
            ? Math.max(0, Number(row.apartments_per_floor))
            : db.apartment_stacks.filter((s) => s.workspace_id === wsId && s.tower_id === row.id && s.deleted_at == null).length;
          const targetAptFloors = Math.max(
            0,
            Number(row.apartment_floors ?? db.floors.filter((f) => f.workspace_id === wsId && f.tower_id === row.id && f.deleted_at == null).length),
          );

          // Sync stacks
          for (const st of db.apartment_stacks) {
            if (st.workspace_id === wsId && st.tower_id === row.id && st.deleted_at == null && Number(st.stack_number) > targetPerFloor) {
              st.deleted_at = ts; st.deleted_by = actorId;
            }
          }
          for (const apt of db.apartments) {
            if (apt.workspace_id === wsId && apt.tower_id === row.id && apt.deleted_at == null && Number(apt.apartment_number) > targetPerFloor) {
              apt.deleted_at = ts; apt.deleted_by = actorId;
            }
          }
          for (let sNo = 1; sNo <= targetPerFloor; sNo += 1) {
            const existingStack = db.apartment_stacks.find(
              (s) => s.workspace_id === wsId && s.tower_id === row.id && Number(s.stack_number) === sNo,
            );
            if (!existingStack) {
              const spec = DEFAULT_STACK_SPECS[(sNo - 1) % DEFAULT_STACK_SPECS.length];
              db.apartment_stacks.push({
                id: crypto.randomUUID(), workspace_id: wsId, tower_id: row.id, stack_number: sNo,
                apartment_type: spec[0], bathroom_count: spec[1], area_sqm: spec[2], layout_object_key: null,
                notes: spec[3], created_by: actorId, updated_by: actorId, created_at: ts, updated_at: ts, deleted_at: null, deleted_by: null,
              });
            } else if (existingStack.deleted_at != null) {
              existingStack.deleted_at = null; existingStack.deleted_by = null; existingStack.updated_at = ts;
            }
          }

          // Sync floors
          const activeFloors = db.floors
            .filter((f) => f.workspace_id === wsId && f.tower_id === row.id && f.deleted_at == null)
            .sort((a, b) => Number(a.floor_number) - Number(b.floor_number));
          while (activeFloors.length > targetAptFloors) {
            const removed = activeFloors.pop()!;
            removed.deleted_at = ts; removed.deleted_by = actorId;
            for (const apt of db.apartments) {
              if (apt.workspace_id === wsId && apt.floor_id === removed.id && apt.deleted_at == null) {
                apt.deleted_at = ts; apt.deleted_by = actorId;
              }
            }
          }
          const baseStart = row.service_floors !== undefined && row.service_floors !== null
            ? Math.max(1, Number(row.service_floors) + 1)
            : (activeFloors.length > 0 ? Number(activeFloors[0].floor_number) : 1);
          activeFloors.forEach((fl, idx) => {
            const expectedNo = baseStart + idx;
            if (Number(fl.floor_number) !== expectedNo) {
              fl.floor_number = expectedNo;
              fl.floor_label = `Tầng ${expectedNo}`;
              fl.updated_at = ts;
            }
          });
          while (activeFloors.length < targetAptFloors) {
            const nextNo = baseStart + activeFloors.length;
            const fl: Record<string, unknown> = {
              id: crypto.randomUUID(), workspace_id: wsId, tower_id: row.id, floor_number: nextNo,
              floor_label: `Tầng ${nextNo}`, notes: null, created_by: actorId, updated_by: actorId,
              created_at: ts, updated_at: ts, deleted_at: null, deleted_by: null,
            };
            db.floors.push(fl);
            activeFloors.push(fl);
          }

          // Refresh codes & fill missing (floor, stack) apartments
          const floorMap = new Map(activeFloors.map((f) => [f.id, f]));
          for (const apt of db.apartments) {
            if (apt.workspace_id === wsId && apt.tower_id === row.id && apt.deleted_at == null) {
              const fl = floorMap.get(apt.floor_id);
              if (fl) {
                apt.apartment_code = formatApartmentCode(Number(fl.floor_number), Number(apt.apartment_number), String(row.code));
              }
            }
          }
          if (targetAptFloors === 0 || targetPerFloor === 0) {
            for (const apt of db.apartments) {
              if (apt.workspace_id === wsId && apt.tower_id === row.id && apt.deleted_at == null) {
                apt.deleted_at = ts; apt.deleted_by = actorId;
              }
            }
          }
          if (targetPerFloor > 0 && targetAptFloors > 0 && (patch.apartment_floors !== undefined || patch.apartments_per_floor !== undefined)) {
            const activeStacks = db.apartment_stacks
              .filter((s) => s.workspace_id === wsId && s.tower_id === row.id && s.deleted_at == null && Number(s.stack_number) <= targetPerFloor)
              .sort((a, b) => Number(a.stack_number) - Number(b.stack_number));
            for (const fl of activeFloors) {
              for (const st of activeStacks) {
                const sNo = Number(st.stack_number);
                const existingApt = db.apartments.find((a) => a.workspace_id === wsId && a.tower_id === row.id && a.floor_id === fl.id && Number(a.apartment_number) === sNo);
                if (!existingApt) {
                  db.apartments.push({
                    id: crypto.randomUUID(), workspace_id: wsId, tower_id: row.id, floor_id: fl.id, stack_id: st.id,
                    apartment_number: sNo, apartment_code: formatApartmentCode(Number(fl.floor_number), sNo, String(row.code)),
                    status: "not_handed_over", apartment_type_override: null, bathroom_count_override: null, area_sqm_override: null,
                    contact_name: null, contact_phone: null, contact_email: null, contact_notes: null,
                    tenant_name: null, tenant_phone: null, tenant_email: null, handover_date: null, notes: null,
                    created_by: actorId, updated_by: actorId, created_at: ts, updated_at: ts, deleted_at: null, deleted_by: null,
                  });
                } else if (existingApt.deleted_at != null) {
                  existingApt.deleted_at = null;
                  existingApt.deleted_by = null;
                  existingApt.stack_id = st.id;
                  existingApt.apartment_code = formatApartmentCode(Number(fl.floor_number), sNo, String(row.code));
                  existingApt.updated_at = ts;
                }
              }
            }
          }
        }
        if (table === "apartments" && (patch.tower_id || patch.floor_id || patch.apartment_number)) {
          const tw = db.towers.find((t) => t.id === row.tower_id);
          const fl = db.floors.find((f) => f.id === row.floor_id);
          if (tw && fl) {
            row.apartment_code = formatApartmentCode(Number(fl.floor_number), Number(row.apartment_number), String(tw.code));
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
      if (prefer.includes("return=representation")) return jsonRes(updatedRows);
      const resHeaders = prefer.includes("count=exact")
        ? { "content-range": `*/${updatedRows.length}` }
        : undefined;
      return new Response(null, { status: 204, headers: resHeaders });
    }

    if (method === "DELETE") {
      if (!auth.isServiceRole) return jsonRes({ message: "Soft delete required" }, 403);
      db[table] = db[table].filter((r) => !matchesFilters(r, params)) as never;
      persist();
      return new Response(null, { status: 204 });
    }

    return jsonRes({ message: "Method not allowed" }, 405);
  }

  const env: Env & { ATTACHMENTS: R2BucketLike; BACKUPS: R2BucketLike } = {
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
