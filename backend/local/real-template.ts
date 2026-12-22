import crypto from "node:crypto";
import fs from "node:fs";
import path from "node:path";
import type { LocalDbState } from "./local-engine";

export type FundKind = "operation" | "maintenance" | "board";
export type ApartmentStatus = "not_handed_over" | "owner_occupied" | "rented" | "vacant" | "unknown";
export type BoardPosition = "Trưởng ban" | "Phó ban" | "Thành viên";
export type CommunityRoomStatus = "free" | "rented" | "scheduled";

export interface RealInitialUserInput {
  email: string;
  password: string;
  display_name: string;
  phone?: string | null;
  apartment_code?: string | null;
  role?: "owner" | "admin";
  is_system_admin?: boolean;
  board_position?: BoardPosition;
  sync_to_management_board?: boolean;
  start_date?: string | null;
  notes?: string | null;
}

export interface RealTowerInput {
  code: string;
  service_floors?: number | null;
  apartment_floors?: number | null;
  total_floors?: number | null;
  basement_floors?: number | null;
  apartments_per_floor?: number | null;
  residential_area_sqm?: number | null;
  service_area_sqm?: number | null;
  rented_service_area_sqm?: number | null;
  community_area_sqm?: number | null;
  community_room_status?: CommunityRoomStatus;
  community_tenant_name?: string | null;
  community_tenant_phone?: string | null;
  community_rent_from_month?: string | null;
  community_rent_to_month?: string | null;
  community_rent_price?: number | null;
  community_event_name?: string | null;
  community_booker_apartment_code?: string | null;
  community_booker_name?: string | null;
  community_event_date?: string | null;
  community_booked_date?: string | null;
  notes?: string | null;
}

export interface RealStackInput {
  tower_code: string;
  stack_number: number;
  apartment_type?: string | null;
  bathroom_count?: number | null;
  area_sqm?: number | null;
  layout_object_key?: string | null;
  notes?: string | null;
}

export interface RealApartmentInput {
  tower_code: string;
  floor_number: number;
  apartment_number: number;
  apartment_code?: string | null;
  status?: ApartmentStatus;
  contact_name?: string | null;
  contact_phone?: string | null;
  contact_email?: string | null;
  contact_notes?: string | null;
  tenant_name?: string | null;
  tenant_phone?: string | null;
  tenant_email?: string | null;
  handover_date?: string | null;
  apartment_type_override?: string | null;
  bathroom_count_override?: number | null;
  area_sqm_override?: number | null;
  notes?: string | null;
}

export interface RealBoardMemberInput {
  full_name: string;
  position: string;
  phone?: string | null;
  email?: string | null;
  apartment_code?: string | null;
  start_date?: string | null;
  end_date?: string | null;
  active?: boolean;
  notes?: string | null;
}

export interface RealFundInput {
  kind: FundKind;
  name?: string | null;
  opening_balance?: number;
  opening_balance_date?: string | null;
  notes?: string | null;
}

export interface RealBuildingTemplate {
  $schema_version?: number;
  description?: string;
  workspace: {
    name: string;
    timezone?: string;
  };
  initial_user: RealInitialUserInput;
  building: {
    profile: {
      name: string;
      address?: string | null;
      operator_company?: string | null;
      hotline?: string | null;
      total_floors?: number | null;
      basement_floors?: number | null;
      notes?: string | null;
    };
    towers: RealTowerInput[];
    apartment_stacks?: RealStackInput[];
    apartments_csv_file?: string | null;
    apartments?: RealApartmentInput[];
    management_board_members?: RealBoardMemberInput[];
  };
  finance: {
    funds: RealFundInput[];
    maintenance_limits?: unknown[];
    maintenance_spending?: unknown[];
    fund_transactions?: unknown[];
  };
  operations: {
    technical_systems?: unknown[];
    assets?: unknown[];
    issues?: unknown[];
    maintenance_records?: unknown[];
    inspections?: unknown[];
    inspection_items?: unknown[];
    tasks?: unknown[];
    quick_capture_drafts?: unknown[];
    attachments?: unknown[];
  };
}

export interface WorkspaceSnapshotV2 {
  schemaVersion: 2;
  workspaceId: string;
  createdAt: string;
  workspace: {
    id: string;
    name: string;
    timezone: string;
  };
  tables: Record<string, Array<Record<string, unknown>>>;
}

export interface TemplateBuildSummary {
  workspaceId: string;
  workspaceName: string;
  adminUser: {
    email: string;
    role: string;
    isSystemAdmin: boolean;
    boardPosition: string;
  };
  buildingSummary: {
    towers: number;
    floors: number;
    stacks: number;
    apartments: number;
    managementBoardMembers: number;
  };
  funds: Array<{ kind: FundKind; label: string; openingBalance: number }>;
  operationsEmptyVerified: boolean;
}

const FUND_LABELS: Record<FundKind, string> = {
  operation: "Quỹ Hoạt động",
  maintenance: "Quỹ bảo trì",
  board: "Quỹ Ban quản trị",
};

const VALID_BOARD_POSITIONS = new Set<BoardPosition>(["Trưởng ban", "Phó ban", "Thành viên"]);
const VALID_APT_STATUS = new Set<ApartmentStatus>(["not_handed_over", "owner_occupied", "rented", "vacant", "unknown"]);
const VALID_ROOM_STATUS = new Set<CommunityRoomStatus>(["free", "rented", "scheduled"]);
const TOWER_CODE_RE = /^[A-Za-z0-9-]{1,10}$/;

const PERMISSION_MODULES = ["building", "finance", "tasks", "operations", "inspection", "dashboard", "attachments", "backups"] as const;
const PERMISSION_ACTIONS = ["view", "create", "update", "delete", "export"] as const;

const DEFAULT_CATALOGS: Array<{ kind: string; name: string; items: string[]; sortOrder: number }> = [
  { kind: "task_category", name: "Kỹ thuật", items: [], sortOrder: 1 },
  { kind: "task_category", name: "Vận hành", items: [], sortOrder: 2 },
  { kind: "task_category", name: "Tài chính", items: [], sortOrder: 3 },
  { kind: "task_category", name: "BQT", items: [], sortOrder: 4 },
  { kind: "task_category", name: "Cư dân", items: [], sortOrder: 5 },
  { kind: "task_category", name: "Nhà cung cấp", items: [], sortOrder: 6 },
  { kind: "task_category", name: "Kiểm tra", items: [], sortOrder: 7 },
  { kind: "task_category", name: "Khác", items: [], sortOrder: 8 },
  { kind: "system_category", name: "Hệ thống điện", items: [], sortOrder: 1 },
  { kind: "system_category", name: "Cấp nước", items: [], sortOrder: 2 },
  { kind: "system_category", name: "Thoát nước", items: [], sortOrder: 3 },
  { kind: "system_category", name: "PCCC & Báo cháy", items: [], sortOrder: 4 },
  { kind: "system_category", name: "Thang máy", items: [], sortOrder: 5 },
  { kind: "system_category", name: "Thông gió & HVAC", items: [], sortOrder: 6 },
  { kind: "system_category", name: "CCTV & An ninh", items: [], sortOrder: 7 },
  { kind: "system_category", name: "Máy phát điện & BMS", items: [], sortOrder: 8 },
  { kind: "finance_expense_category", name: "Sửa chữa kỹ thuật", items: [], sortOrder: 1 },
  { kind: "finance_expense_category", name: "Vệ sinh & Cảnh quan", items: [], sortOrder: 2 },
  { kind: "finance_expense_category", name: "Phụ cấp & Hoạt động BQT", items: [], sortOrder: 3 },
  { kind: "finance_income_category", name: "Phí quản lý / Đóng góp", items: [], sortOrder: 1 },
  { kind: "finance_income_category", name: "Lãi tiền gửi / Thu khác", items: [], sortOrder: 2 },
  { kind: "maintenance_category", name: "Bảo trì định kỳ", items: [], sortOrder: 1 },
  { kind: "maintenance_category", name: "Thay thế thiết bị", items: [], sortOrder: 2 },
  {
    kind: "inspection_template",
    name: "Tầng hầm",
    items: [
      "Kiểm tra chống thấm & rò rỉ nước",
      "Kiểm tra hệ thống chiếu sáng & thoát hiểm",
      "Kiểm tra quạt thông gió tầng hầm",
      "Kiểm tra PCCC & bình chữa cháy",
    ],
    sortOrder: 1,
  },
  {
    kind: "inspection_template",
    name: "Thang máy",
    items: [
      "Kiểm tra vận hành êm ái & dừng tầng",
      "Kiểm tra đèn, quạt, intercom cứu hộ",
      "Kiểm tra tem kiểm định còn hạn",
    ],
    sortOrder: 2,
  },
  {
    kind: "inspection_template",
    name: "Phòng kỹ thuật",
    items: [
      "Kiểm tra tủ điện tổng & nhiệt độ phòng",
      "Kiểm tra máy bơm nước & đồng hồ áp suất",
      "Kiểm tra nhật ký vận hành ca trực",
    ],
    sortOrder: 3,
  },
  {
    kind: "inspection_template",
    name: "PCCC",
    items: [
      "Kiểm tra tủ trung tâm báo cháy",
      "Kiểm tra áp lực họng nước vách tường",
      "Kiểm tra cửa chống cháy & lối thoát nạn",
    ],
    sortOrder: 4,
  },
  {
    kind: "inspection_template",
    name: "Vệ sinh & Khu vực chung",
    items: [
      "Kiểm tra sảnh lễ tân & hành lang các tầng",
      "Kiểm tra nhà rác & phân loại rác",
      "Kiểm tra khuôn viên & sân chơi",
    ],
    sortOrder: 5,
  },
];

function trimOrNull(value: unknown): string | null {
  if (typeof value !== "string") return null;
  const trimmed = value.trim();
  return trimmed.length > 0 ? trimmed : null;
}

function assertNonEmptyText(value: unknown, field: string, maxLen: number): string {
  const cleaned = trimOrNull(value);
  if (!cleaned || cleaned.length > maxLen) {
    throw new Error(`Trường "${field}" bắt buộc nhập (1..${maxLen} ký tự).`);
  }
  return cleaned;
}

function assertIntRange(value: unknown, field: string, min: number, max: number): number {
  if (typeof value !== "number" || !Number.isInteger(value) || value < min || value > max) {
    throw new Error(`Trường "${field}" phải là số nguyên trong khoảng ${min}..${max}.`);
  }
  return value;
}

function assertOptionalIntRange(value: unknown, field: string, min: number, max: number): number | null {
  if (value === undefined || value === null || value === "") return null;
  return assertIntRange(value, field, min, max);
}

function assertOptionalNonNegativeNumber(value: unknown, field: string): number | null {
  if (value === undefined || value === null || value === "") return null;
  if (typeof value !== "number" || !Number.isFinite(value) || value < 0) {
    throw new Error(`Trường "${field}" phải là số >= 0.`);
  }
  return value;
}

function assertIsoDateOrNull(value: unknown, field: string): string | null {
  const raw = trimOrNull(value);
  if (!raw) return null;
  if (!/^\d{4}-\d{2}-\d{2}$/.test(raw)) {
    throw new Error(`Trường "${field}" phải có định dạng YYYY-MM-DD (nhận được "${raw}").`);
  }
  const parsed = new Date(`${raw}T00:00:00.000Z`);
  if (Number.isNaN(parsed.getTime()) || parsed.toISOString().slice(0, 10) !== raw) {
    throw new Error(`Ngày "${raw}" ở trường "${field}" không hợp lệ.`);
  }
  return raw;
}

function formatApartmentCode(floorNumber: number, apartmentNumber: number, towerCode: string): string {
  return `${floorNumber}${String(apartmentNumber).padStart(2, "0")}-${towerCode.trim().toUpperCase()}`;
}

function resolveCsvPath(csvPathRaw: string, baseDir?: string): string {
  const candidates = [
    ...(baseDir ? [path.resolve(baseDir, csvPathRaw), path.resolve(baseDir, "..", csvPathRaw)] : []),
    path.resolve(csvPathRaw),
  ];
  for (const candidate of candidates) {
    if (fs.existsSync(candidate)) return candidate;
  }
  return candidates[0];
}

export function parseCsvRecords(csvText: string): string[][] {
  const text = csvText.replace(/^\uFEFF/, "");
  const rows: string[][] = [];
  let row: string[] = [];
  let cell = "";
  let inQuotes = false;

  for (let i = 0; i < text.length; i += 1) {
    const ch = text[i];
    if (inQuotes) {
      if (ch === "\"") {
        if (text[i + 1] === "\"") {
          cell += "\"";
          i += 1;
        } else {
          inQuotes = false;
        }
      } else {
        cell += ch;
      }
      continue;
    }
    if (ch === "\"") {
      inQuotes = true;
    } else if (ch === ",") {
      row.push(cell);
      cell = "";
    } else if (ch === "\n") {
      row.push(cell);
      rows.push(row);
      row = [];
      cell = "";
    } else if (ch === "\r") {
      if (text[i + 1] === "\n") i += 1;
      row.push(cell);
      rows.push(row);
      row = [];
      cell = "";
    } else {
      cell += ch;
    }
  }
  if (inQuotes) {
    throw new Error("File CSV căn hộ có dấu ngoặc kép (\") chưa được đóng đúng cách.");
  }
  if (cell.length > 0 || row.length > 0) {
    row.push(cell);
    rows.push(row);
  }
  return rows.filter((r) => r.some((c) => c.trim().length > 0));
}

export function parseApartmentsCsv(csvText: string): RealApartmentInput[] {
  const rows = parseCsvRecords(csvText);
  if (rows.length === 0) return [];
  const header = rows[0].map((col) => col.trim());
  const indexOf = (name: string) => header.indexOf(name);
  for (const required of ["tower_code", "floor_number", "apartment_number"]) {
    if (indexOf(required) < 0) {
      throw new Error(`File CSV căn hộ thiếu cột bắt buộc "${required}".`);
    }
  }
  const parseIntCell = (raw: string, col: string, rowNum: number): number => {
    const trimmed = raw.trim();
    const num = Number(trimmed);
    if (!trimmed || !Number.isInteger(num)) {
      throw new Error(`CSV dòng ${rowNum}, cột "${col}": giá trị "${raw}" phải là số nguyên.`);
    }
    return num;
  };
  const parseOptionalIntCell = (raw: string, col: string, rowNum: number): number | null => {
    const trimmed = raw.trim();
    if (!trimmed) return null;
    return parseIntCell(trimmed, col, rowNum);
  };
  const parseOptionalNumCell = (raw: string, col: string, rowNum: number): number | null => {
    const trimmed = raw.trim();
    if (!trimmed) return null;
    const num = Number(trimmed);
    if (!Number.isFinite(num)) {
      throw new Error(`CSV dòng ${rowNum}, cột "${col}": giá trị "${raw}" phải là số hợp lệ.`);
    }
    return num;
  };

  return rows.slice(1).map((cols, idx) => {
    const rowNum = idx + 2;
    const get = (name: string): string => {
      const colIdx = indexOf(name);
      return colIdx >= 0 ? (cols[colIdx] ?? "").trim() : "";
    };
    const statusRaw = get("status");
    return {
      tower_code: get("tower_code"),
      floor_number: parseIntCell(get("floor_number"), "floor_number", rowNum),
      apartment_number: parseIntCell(get("apartment_number"), "apartment_number", rowNum),
      apartment_code: get("apartment_code") || null,
      status: (statusRaw || "not_handed_over") as ApartmentStatus,
      contact_name: get("contact_name") || null,
      contact_phone: get("contact_phone") || null,
      contact_email: get("contact_email") || null,
      contact_notes: get("contact_notes") || null,
      tenant_name: get("tenant_name") || null,
      tenant_phone: get("tenant_phone") || null,
      tenant_email: get("tenant_email") || null,
      handover_date: get("handover_date") || null,
      apartment_type_override: get("apartment_type_override") || null,
      bathroom_count_override: parseOptionalIntCell(get("bathroom_count_override"), "bathroom_count_override", rowNum),
      area_sqm_override: parseOptionalNumCell(get("area_sqm_override"), "area_sqm_override", rowNum),
      notes: get("notes") || null,
    };
  });
}

function assertOperationsEmpty(operations: RealBuildingTemplate["operations"] | undefined): void {
  const keys = [
    "technical_systems",
    "assets",
    "issues",
    "maintenance_records",
    "inspections",
    "inspection_items",
    "tasks",
    "quick_capture_drafts",
    "attachments",
  ] as const;
  if (!operations || typeof operations !== "object") {
    throw new Error(`Thiếu mục "operations" trong template.`);
  }
  for (const key of keys) {
    const arr = operations[key] ?? [];
    if (!Array.isArray(arr) || arr.length > 0) {
      throw new Error(`Mục Quản trị ("operations.${key}") phải để rỗng ([]), hiện đang có dữ liệu.`);
    }
  }
}

function validateAndBuildFunds(
  fundsInput: RealFundInput[] | undefined,
  wsId: string,
  userId: string,
  ts: string,
): { rows: Array<Record<string, unknown>>; summary: Array<{ kind: FundKind; label: string; openingBalance: number }> } {
  if (!Array.isArray(fundsInput) || fundsInput.length !== 3) {
    throw new Error(`Mục "finance.funds" phải khởi tạo đúng 3 quỹ: operation, maintenance, board.`);
  }
  const seen = new Set<FundKind>();
  const rows: Array<Record<string, unknown>> = [];
  const summary: Array<{ kind: FundKind; label: string; openingBalance: number }> = [];
  const defaultDate = ts.slice(0, 10);

  for (const item of fundsInput) {
    if (item.kind !== "operation" && item.kind !== "maintenance" && item.kind !== "board") {
      throw new Error(`Loại quỹ "${String(item.kind)}" không hợp lệ (chỉ nhận operation | maintenance | board).`);
    }
    if (seen.has(item.kind)) {
      throw new Error(`Loại quỹ "${item.kind}" bị trùng lặp trong finance.funds.`);
    }
    seen.add(item.kind);
    const openingBalance = item.opening_balance ?? 0;
    if (!Number.isSafeInteger(openingBalance) || openingBalance < -9_000_000_000_000_000 || openingBalance > 9_000_000_000_000_000) {
      throw new Error(`Số dư đầu kỳ của quỹ "${item.kind}" không hợp lệ.`);
    }
    const openingDate = assertIsoDateOrNull(item.opening_balance_date ?? defaultDate, `finance.funds[${item.kind}].opening_balance_date`) ?? defaultDate;
    const label = trimOrNull(item.name) ?? FUND_LABELS[item.kind];
    const notes = trimOrNull(item.notes) ?? label;
    rows.push({
      id: crypto.randomUUID(),
      workspace_id: wsId,
      kind: item.kind,
      opening_balance: openingBalance,
      opening_balance_date: openingDate,
      notes,
      created_by: userId,
      updated_by: userId,
      created_at: ts,
      updated_at: ts,
      deleted_at: null,
      deleted_by: null,
    });
    summary.push({ kind: item.kind, label, openingBalance });
  }
  return { rows, summary };
}

export function buildWorkspaceStateFromTemplate(
  template: RealBuildingTemplate,
  options: { csvContent?: string; baseDir?: string; nowIso?: string } = {},
): { state: LocalDbState; snapshot: WorkspaceSnapshotV2; summary: TemplateBuildSummary } {
  const ts = options.nowIso ?? new Date().toISOString();
  const wsId = crypto.randomUUID();
  const userId = crypto.randomUUID();

  // 1. Workspace & Initial User (Admin + Ban quản trị)
  const wsName = assertNonEmptyText(template.workspace?.name, "workspace.name", 120);
  const timezone = trimOrNull(template.workspace?.timezone) ?? "Asia/Ho_Chi_Minh";

  const u = template.initial_user;
  if (!u || typeof u !== "object") throw new Error(`Thiếu mục "initial_user" trong template.`);
  const email = assertNonEmptyText(u.email, "initial_user.email", 180).toLowerCase();
  if (!email.includes("@")) throw new Error(`Email user khởi tạo "${email}" không hợp lệ.`);
  const password = typeof u.password === "string" && u.password.length >= 6 && u.password.length <= 128
    ? u.password
    : (() => { throw new Error(`Mật khẩu "initial_user.password" cần dài 6..128 ký tự.`); })();
  const displayName = assertNonEmptyText(u.display_name, "initial_user.display_name", 120);
  const phone = trimOrNull(u.phone) ?? "";
  if (phone.length > 30) throw new Error(`Số điện thoại user khởi tạo tối đa 30 ký tự.`);
  const memberRole = u.role ?? "owner";
  if (memberRole !== "owner" && memberRole !== "admin") {
    throw new Error(`initial_user.role phải là "owner" hoặc "admin" (khuyến nghị "owner" kèm is_system_admin=true).`);
  }
  const isSystemAdmin = u.is_system_admin ?? true;
  if (!isSystemAdmin) {
    throw new Error(`User khởi tạo phải có is_system_admin = true để giữ quyền Admin hệ thống.`);
  }
  const boardPosition = u.board_position ?? "Thành viên";
  if (!VALID_BOARD_POSITIONS.has(boardPosition)) {
    throw new Error(`board_position "${boardPosition}" phải thuộc ["Trưởng ban", "Phó ban", "Thành viên"].`);
  }

  // 2. Finance & Operations emptiness checks
  assertOperationsEmpty(template.operations);
  if ((template.finance?.maintenance_limits?.length ?? 0) > 0 ||
      (template.finance?.maintenance_spending?.length ?? 0) > 0 ||
      (template.finance?.fund_transactions?.length ?? 0) > 0) {
    throw new Error(`Mục Tài chính khởi tạo chỉ tạo tên 3 quỹ; hạn mức, khoản chi và giao dịch phải để rỗng ([]).`);
  }
  const { rows: fundRows, summary: fundSummary } = validateAndBuildFunds(template.finance?.funds, wsId, userId, ts);

  // 3. Building profile
  const profile = template.building?.profile;
  if (!profile) throw new Error(`Thiếu mục "building.profile" trong template.`);
  const profileName = assertNonEmptyText(profile.name, "building.profile.name", 120);
  const buildingProfileRow: Record<string, unknown> = {
    id: crypto.randomUUID(),
    workspace_id: wsId,
    name: profileName,
    address: trimOrNull(profile.address),
    total_floors: assertOptionalIntRange(profile.total_floors, "building.profile.total_floors", 0, 99),
    basement_floors: assertOptionalIntRange(profile.basement_floors, "building.profile.basement_floors", 0, 20),
    operator_company: trimOrNull(profile.operator_company),
    hotline: trimOrNull(profile.hotline),
    website: null,
    notes: trimOrNull(profile.notes),
    created_by: userId,
    updated_by: userId,
    created_at: ts,
    updated_at: ts,
    deleted_at: null,
    deleted_by: null,
  };

  // 4. Towers -> Floors -> Stacks -> Apartments
  const rawTowers = template.building?.towers ?? [];
  if (!Array.isArray(rawTowers)) throw new Error(`"building.towers" phải là mảng.`);

  const towerRows: Array<Record<string, unknown>> = [];
  const towerByUpperCode = new Map<string, { id: string; code: string; startFloor: number; aptFloors: number; perFloor: number }>();
  const floorRows: Array<Record<string, unknown>> = [];
  const floorByTowerNum = new Map<string, string>();
  const stackRows: Array<Record<string, unknown>> = [];
  const stackByTowerNum = new Map<string, string>();

  for (const t of rawTowers) {
    const code = assertNonEmptyText(t.code, "towers[].code", 10);
    if (!TOWER_CODE_RE.test(code)) {
      throw new Error(`Mã tòa "${code}" chỉ được dùng A-Z, a-z, 0-9, dấu gạch ngang '-' và dài 1..10 ký tự.`);
    }
    const upperCode = code.toUpperCase();
    if (towerByUpperCode.has(upperCode)) {
      throw new Error(`Mã tòa "${code}" bị trùng lặp.`);
    }
    const serviceFloors = assertOptionalIntRange(t.service_floors, `towers[${code}].service_floors`, 0, 99) ?? 0;
    const apartmentFloors = assertOptionalIntRange(t.apartment_floors, `towers[${code}].apartment_floors`, 0, 99) ?? 0;
    const totalFloors = t.total_floors !== undefined && t.total_floors !== null
      ? assertIntRange(t.total_floors, `towers[${code}].total_floors`, 0, 99)
      : assertIntRange(serviceFloors + apartmentFloors, `towers[${code}].total_floors`, 0, 99);
    const basementFloors = assertOptionalIntRange(t.basement_floors, `towers[${code}].basement_floors`, 0, 20) ?? 0;
    const perFloor = assertOptionalIntRange(t.apartments_per_floor, `towers[${code}].apartments_per_floor`, 0, 99) ?? 0;
    const resArea = assertOptionalNonNegativeNumber(t.residential_area_sqm, `towers[${code}].residential_area_sqm`);
    const svcArea = assertOptionalNonNegativeNumber(t.service_area_sqm, `towers[${code}].service_area_sqm`);
    const rentedSvcArea = assertOptionalNonNegativeNumber(t.rented_service_area_sqm ?? 0, `towers[${code}].rented_service_area_sqm`) ?? 0;
    if (svcArea !== null && rentedSvcArea > svcArea) {
      throw new Error(`Tòa "${code}": rented_service_area_sqm (${rentedSvcArea}) không được vượt quá service_area_sqm (${svcArea}).`);
    }
    const commArea = assertOptionalNonNegativeNumber(t.community_area_sqm, `towers[${code}].community_area_sqm`);
    const roomStatus = t.community_room_status ?? "free";
    if (!VALID_ROOM_STATUS.has(roomStatus)) {
      throw new Error(`Tòa "${code}": community_room_status "${roomStatus}" không hợp lệ.`);
    }

    const towerId = crypto.randomUUID();
    const startFloor = Math.max(1, serviceFloors + 1);
    const bookerCode = trimOrNull(t.community_booker_apartment_code);

    towerRows.push({
      id: towerId,
      workspace_id: wsId,
      code,
      total_floors: totalFloors,
      service_floors: serviceFloors,
      apartment_floors: apartmentFloors,
      basement_floors: basementFloors,
      apartments_per_floor: perFloor,
      residential_area_sqm: resArea,
      service_area_sqm: svcArea,
      rented_service_area_sqm: rentedSvcArea,
      community_area_sqm: commArea,
      community_room_status: roomStatus,
      community_tenant_name: trimOrNull(t.community_tenant_name),
      community_tenant_phone: trimOrNull(t.community_tenant_phone),
      community_rent_from_month: trimOrNull(t.community_rent_from_month),
      community_rent_to_month: trimOrNull(t.community_rent_to_month),
      community_rent_price: assertOptionalIntRange(t.community_rent_price, `towers[${code}].community_rent_price`, 0, 9_000_000_000_000),
      community_event_name: trimOrNull(t.community_event_name),
      community_booker_apartment_id: null,
      community_booker_name: trimOrNull(t.community_booker_name),
      community_booker_apartment_code: bookerCode ? bookerCode.toUpperCase() : null,
      community_event_date: assertIsoDateOrNull(t.community_event_date, `towers[${code}].community_event_date`),
      community_booked_date: assertIsoDateOrNull(t.community_booked_date, `towers[${code}].community_booked_date`),
      notes: trimOrNull(t.notes),
      created_by: userId,
      updated_by: userId,
      created_at: ts,
      updated_at: ts,
      deleted_at: null,
      deleted_by: null,
    });
    towerByUpperCode.set(upperCode, { id: towerId, code, startFloor, aptFloors: apartmentFloors, perFloor });

    for (let i = 0; i < apartmentFloors; i += 1) {
      const floorNumber = startFloor + i;
      if (floorNumber > 99) {
        throw new Error(`Tòa "${code}": mã số tầng ở (${floorNumber}) vượt giới hạn 99.`);
      }
      const floorId = crypto.randomUUID();
      floorRows.push({
        id: floorId,
        workspace_id: wsId,
        tower_id: towerId,
        floor_number: floorNumber,
        floor_label: `Tầng ${floorNumber}`,
        notes: null,
        created_by: userId,
        updated_by: userId,
        created_at: ts,
        updated_at: ts,
        deleted_at: null,
        deleted_by: null,
      });
      floorByTowerNum.set(`${towerId}:${floorNumber}`, floorId);
    }
  }

  // Stacks: apply explicit specs first, then ensure stacks 1..perFloor exist cleanly without fake dimensions
  const explicitStacks = template.building?.apartment_stacks ?? [];
  for (const st of explicitStacks) {
    const towerInfo = towerByUpperCode.get(assertNonEmptyText(st.tower_code, "apartment_stacks[].tower_code", 10).toUpperCase());
    if (!towerInfo) {
      throw new Error(`apartment_stacks tham chiếu mã tòa "${st.tower_code}" không tồn tại trong building.towers.`);
    }
    const stackNum = assertIntRange(st.stack_number, `apartment_stacks[${st.tower_code}].stack_number`, 1, 99);
    const key = `${towerInfo.id}:${stackNum}`;
    if (stackByTowerNum.has(key)) {
      throw new Error(`Trục căn hộ số ${stackNum} của tòa "${towerInfo.code}" bị khai báo trùng lặp.`);
    }
    const stackId = crypto.randomUUID();
    stackRows.push({
      id: stackId,
      workspace_id: wsId,
      tower_id: towerInfo.id,
      stack_number: stackNum,
      apartment_type: trimOrNull(st.apartment_type),
      bathroom_count: assertOptionalIntRange(st.bathroom_count, `apartment_stacks[${st.tower_code}:${stackNum}].bathroom_count`, 0, 20),
      area_sqm: assertOptionalNonNegativeNumber(st.area_sqm, `apartment_stacks[${st.tower_code}:${stackNum}].area_sqm`),
      layout_object_key: trimOrNull(st.layout_object_key),
      notes: trimOrNull(st.notes),
      created_by: userId,
      updated_by: userId,
      created_at: ts,
      updated_at: ts,
      deleted_at: null,
      deleted_by: null,
    });
    stackByTowerNum.set(key, stackId);
  }
  for (const towerInfo of towerByUpperCode.values()) {
    for (let sNo = 1; sNo <= towerInfo.perFloor; sNo += 1) {
      const key = `${towerInfo.id}:${sNo}`;
      if (!stackByTowerNum.has(key)) {
        const stackId = crypto.randomUUID();
        stackRows.push({
          id: stackId,
          workspace_id: wsId,
          tower_id: towerInfo.id,
          stack_number: sNo,
          apartment_type: null,
          bathroom_count: null,
          area_sqm: null,
          layout_object_key: null,
          notes: null,
          created_by: userId,
          updated_by: userId,
          created_at: ts,
          updated_at: ts,
          deleted_at: null,
          deleted_by: null,
        });
        stackByTowerNum.set(key, stackId);
      }
    }
  }

  // Merge JSON apartments + optional CSV apartments (CSV rows take precedence over duplicate JSON entries)
  let csvApartments: RealApartmentInput[] = [];
  if (options.csvContent !== undefined) {
    csvApartments = parseApartmentsCsv(options.csvContent);
  } else {
    const csvPathRaw = trimOrNull(template.building?.apartments_csv_file);
    if (csvPathRaw) {
      const resolvedCsv = resolveCsvPath(csvPathRaw, options.baseDir);
      csvApartments = parseApartmentsCsv(fs.readFileSync(resolvedCsv, "utf8"));
    }
  }

  const apartmentOverrideByCode = new Map<string, RealApartmentInput>();
  for (const apt of [...(template.building?.apartments ?? []), ...csvApartments]) {
    const tCode = assertNonEmptyText(apt.tower_code, "apartments[].tower_code", 10).toUpperCase();
    const towerInfo = towerByUpperCode.get(tCode);
    if (!towerInfo) {
      throw new Error(`Căn hộ tham chiếu mã tòa "${apt.tower_code}" không tồn tại trong building.towers.`);
    }
    const floorNumber = assertIntRange(apt.floor_number, `apartments[${tCode}].floor_number`, 0, 99);
    const apartmentNumber = assertIntRange(apt.apartment_number, `apartments[${tCode}].apartment_number`, 1, 99);
    if (!floorByTowerNum.has(`${towerInfo.id}:${floorNumber}`)) {
      throw new Error(`Căn hộ ${tCode} tầng ${floorNumber} số ${apartmentNumber} nằm ngoài dải tầng ở của tòa "${towerInfo.code}".`);
    }
    if (!stackByTowerNum.has(`${towerInfo.id}:${apartmentNumber}`)) {
      throw new Error(`Căn hộ ${tCode} tầng ${floorNumber} số ${apartmentNumber} nằm ngoài số trục (${towerInfo.perFloor}) của tòa "${towerInfo.code}".`);
    }
    const canonicalCode = formatApartmentCode(floorNumber, apartmentNumber, towerInfo.code);
    const providedCode = trimOrNull(apt.apartment_code)?.toUpperCase();
    if (providedCode && providedCode !== canonicalCode) {
      throw new Error(`apartment_code "${providedCode}" không khớp quy tắc đánh mã "${canonicalCode}".`);
    }
    apartmentOverrideByCode.set(canonicalCode, apt);
  }

  const apartmentRows: Array<Record<string, unknown>> = [];
  const apartmentIdByCode = new Map<string, string>();
  for (const towerInfo of towerByUpperCode.values()) {
    for (let fIdx = 0; fIdx < towerInfo.aptFloors; fIdx += 1) {
      const floorNumber = towerInfo.startFloor + fIdx;
      const floorId = floorByTowerNum.get(`${towerInfo.id}:${floorNumber}`)!;
      for (let aptNum = 1; aptNum <= towerInfo.perFloor; aptNum += 1) {
        const stackId = stackByTowerNum.get(`${towerInfo.id}:${aptNum}`) ?? null;
        const code = formatApartmentCode(floorNumber, aptNum, towerInfo.code);
        const ov = apartmentOverrideByCode.get(code);
        const status: ApartmentStatus = (ov?.status ?? "not_handed_over") as ApartmentStatus;
        if (!VALID_APT_STATUS.has(status)) {
          throw new Error(`Căn hộ ${code}: status "${status}" không hợp lệ.`);
        }
        const contactName = trimOrNull(ov?.contact_name);
        const contactPhone = trimOrNull(ov?.contact_phone);
        if ((status === "owner_occupied" || status === "rented") && (!contactName || !contactPhone)) {
          throw new Error(`Căn hộ ${code} có status="${status}" nên bắt buộc có contact_name và contact_phone.`);
        }
        const aptId = crypto.randomUUID();
        apartmentIdByCode.set(code, aptId);
        apartmentRows.push({
          id: aptId,
          workspace_id: wsId,
          tower_id: towerInfo.id,
          floor_id: floorId,
          stack_id: stackId,
          apartment_number: aptNum,
          apartment_code: code,
          status,
          apartment_type_override: trimOrNull(ov?.apartment_type_override),
          bathroom_count_override: assertOptionalIntRange(ov?.bathroom_count_override, `apartments[${code}].bathroom_count_override`, 0, 20),
          area_sqm_override: assertOptionalNonNegativeNumber(ov?.area_sqm_override, `apartments[${code}].area_sqm_override`),
          contact_name: contactName,
          contact_phone: contactPhone,
          contact_email: trimOrNull(ov?.contact_email),
          contact_notes: trimOrNull(ov?.contact_notes),
          tenant_name: trimOrNull(ov?.tenant_name),
          tenant_phone: trimOrNull(ov?.tenant_phone),
          tenant_email: trimOrNull(ov?.tenant_email),
          handover_date: assertIsoDateOrNull(ov?.handover_date, `apartments[${code}].handover_date`),
          notes: trimOrNull(ov?.notes),
          created_by: userId,
          updated_by: userId,
          created_at: ts,
          updated_at: ts,
          deleted_at: null,
          deleted_by: null,
        });
      }
    }
  }

  for (const row of towerRows) {
    const codeKey = row.community_booker_apartment_code;
    if (typeof codeKey === "string") {
      const matchedId = apartmentIdByCode.get(codeKey);
      if (!matchedId) throw new Error(`Tòa "${String(row.code)}": community_booker_apartment_code "${codeKey}" không tồn tại.`);
      row.community_booker_apartment_id = matchedId;
    }
  }

  // 5. Management Board Members (sync initial user if enabled + extra manual members)
  const boardMemberRows: Array<Record<string, unknown>> = [];
  if (u.sync_to_management_board !== false) {
    const aptCode = trimOrNull(u.apartment_code)?.toUpperCase() ?? null;
    const aptId = aptCode ? (apartmentIdByCode.get(aptCode) ?? null) : null;
    if (aptCode && !aptId) {
      throw new Error(`initial_user.apartment_code "${aptCode}" không tồn tại trong danh sách căn hộ.`);
    }
    boardMemberRows.push({
      id: crypto.randomUUID(),
      workspace_id: wsId,
      full_name: displayName,
      position: boardPosition,
      phone: phone || null,
      email,
      apartment_id: aptId,
      start_date: assertIsoDateOrNull(u.start_date, "initial_user.start_date") ?? ts.slice(0, 10),
      end_date: null,
      active: true,
      notes: trimOrNull(u.notes) ?? "Admin hệ thống kiêm thành viên Ban quản trị",
      created_by: userId,
      updated_by: userId,
      created_at: ts,
      updated_at: ts,
      deleted_at: null,
      deleted_by: null,
    });
  }
  for (const bm of template.building?.management_board_members ?? []) {
    const bmName = assertNonEmptyText(bm.full_name, "management_board_members[].full_name", 160);
    const bmPos = assertNonEmptyText(bm.position, `management_board_members[${bmName}].position`, 80);
    const aptCode = trimOrNull(bm.apartment_code)?.toUpperCase() ?? null;
    const aptId = aptCode ? (apartmentIdByCode.get(aptCode) ?? null) : null;
    if (aptCode && !aptId) {
      throw new Error(`Thành viên BQT "${bmName}": apartment_code "${aptCode}" không tồn tại.`);
    }
    boardMemberRows.push({
      id: crypto.randomUUID(),
      workspace_id: wsId,
      full_name: bmName,
      position: bmPos,
      phone: trimOrNull(bm.phone),
      email: trimOrNull(bm.email),
      apartment_id: aptId,
      start_date: assertIsoDateOrNull(bm.start_date, `management_board_members[${bmName}].start_date`),
      end_date: assertIsoDateOrNull(bm.end_date, `management_board_members[${bmName}].end_date`),
      active: bm.active ?? true,
      notes: trimOrNull(bm.notes),
      created_by: userId,
      updated_by: userId,
      created_at: ts,
      updated_at: ts,
      deleted_at: null,
      deleted_by: null,
    });
  }

  // 6. Default role_permissions & workspace_catalogs
  const rolePermissionRows: Array<Record<string, unknown>> = [];
  for (const role of ["editor", "viewer"] as const) {
    for (const moduleName of PERMISSION_MODULES) {
      for (const action of PERMISSION_ACTIONS) {
        rolePermissionRows.push({
          workspace_id: wsId,
          role,
          module: moduleName,
          action,
          allowed: role === "viewer" ? action === "view" : action === "view" || action === "create" || action === "update",
          updated_by: userId,
          updated_at: ts,
        });
      }
    }
  }

  const catalogRows: Array<Record<string, unknown>> = DEFAULT_CATALOGS.map((entry) => ({
    id: crypto.randomUUID(),
    workspace_id: wsId,
    catalog_kind: entry.kind,
    name: entry.name,
    items: entry.items,
    sort_order: entry.sortOrder,
    active: true,
    created_by: userId,
    updated_by: userId,
    created_at: ts,
    updated_at: ts,
    deleted_at: null,
    deleted_by: null,
  }));

  const auditRows: Array<Record<string, unknown>> = [
    {
      id: crypto.randomUUID(),
      workspace_id: wsId,
      actor_id: userId,
      event_type: "workspace.owner_bootstrapped",
      target_type: "workspace",
      target_id: wsId,
      created_at: ts,
    },
  ];

  const workspaceRow = {
    id: wsId,
    name: wsName,
    timezone,
    created_by: userId,
    created_at: ts,
    updated_at: ts,
  };

  const state: LocalDbState = {
    auth_users: [
      {
        id: userId,
        email,
        password,
        display_name: displayName,
        phone,
        avatar_url: null,
      },
    ],
    sessions: [],
    workspaces: [workspaceRow],
    workspace_members: [
      {
        workspace_id: wsId,
        user_id: userId,
        role: memberRole,
        board_position: boardPosition,
        is_system_admin: isSystemAdmin,
        status: "active",
        invited_by: null,
        joined_at: ts,
        updated_at: ts,
      },
    ],
    role_permissions: rolePermissionRows,
    invitations: [],
    audit_events: auditRows,
    building_profile: [buildingProfileRow],
    towers: towerRows,
    floors: floorRows,
    apartment_stacks: stackRows,
    apartments: apartmentRows,
    management_board_members: boardMemberRows,
    funds: fundRows,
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
    workspace_catalogs: catalogRows,
    attachments: [],
    backup_jobs: [],
    admin_transfer_requests: [],
  };

  const snapshot: WorkspaceSnapshotV2 = {
    schemaVersion: 2,
    workspaceId: wsId,
    createdAt: ts,
    workspace: { id: wsId, name: wsName, timezone },
    tables: {
      building_profile: state.building_profile,
      towers: state.towers,
      floors: state.floors,
      apartment_stacks: state.apartment_stacks,
      apartments: state.apartments,
      management_board_members: state.management_board_members,
      funds: state.funds,
      maintenance_limits: state.maintenance_limits,
      maintenance_spending: state.maintenance_spending,
      fund_transactions: state.fund_transactions,
      tasks: state.tasks,
      technical_systems: state.technical_systems,
      assets: state.assets,
      issues: state.issues,
      maintenance_records: state.maintenance_records,
      inspections: state.inspections,
      inspection_items: state.inspection_items,
      quick_capture_drafts: state.quick_capture_drafts,
      workspace_catalogs: state.workspace_catalogs,
      attachments: state.attachments,
      role_permissions: state.role_permissions,
      audit_events: state.audit_events,
    },
  };

  const summary: TemplateBuildSummary = {
    workspaceId: wsId,
    workspaceName: wsName,
    adminUser: { email, role: memberRole, isSystemAdmin, boardPosition },
    buildingSummary: {
      towers: towerRows.length,
      floors: floorRows.length,
      stacks: stackRows.length,
      apartments: apartmentRows.length,
      managementBoardMembers: boardMemberRows.length,
    },
    funds: fundSummary,
    operationsEmptyVerified: true,
  };

  return { state, snapshot, summary };
}
