import { ApiError, json, readJson } from "./errors";
import { requireAdmin, requireMembership, requirePermission } from "./authorization";
import { queryPath, supabaseRest, supabaseRestCount } from "./supabase";
import type { AuthenticatedUser, Env, PermissionAction } from "./types";

type DomainContext = {
  request: Request;
  url: URL;
  env: Env;
  accessToken: string;
  user: AuthenticatedUser;
  workspaceId: string;
};

type Resource = {
  table: string;
  module: string;
  fields: readonly string[];
  required: readonly string[];
  enums?: Record<string, readonly string[]>;
  integers?: readonly string[];
  numbers?: readonly string[];
  booleans?: readonly string[];
  stringArrays?: readonly string[];
  allowCreate?: boolean;
  allowDelete?: boolean;
  exportColumns?: readonly string[];
};

const resources: Record<string, Resource> = {
  towers: {
    table: "towers",
    module: "building",
    fields: [
      "code", "total_floors", "service_floors", "apartment_floors", "basement_floors",
      "apartments_per_floor",
      "residential_area_sqm", "service_area_sqm", "rented_service_area_sqm",
      "community_area_sqm", "community_room_status",
      "community_tenant_name", "community_tenant_phone",
      "community_rent_from_month", "community_rent_to_month", "community_rent_price",
      "community_event_name", "community_booker_apartment_id",
      "community_booker_name", "community_booker_apartment_code",
      "community_event_date", "community_booked_date",
      "notes",
    ],
    required: ["code", "total_floors"],
    integers: ["total_floors", "service_floors", "apartment_floors", "basement_floors", "apartments_per_floor", "community_rent_price"],
    numbers: ["residential_area_sqm", "service_area_sqm", "rented_service_area_sqm", "community_area_sqm"],
    enums: { community_room_status: ["free", "rented", "scheduled"] },
  },
  floors: {
    table: "floors",
    module: "building",
    fields: ["tower_id", "floor_number", "floor_label", "notes"],
    required: ["tower_id", "floor_number"],
    integers: ["floor_number"],
  },
  stacks: {
    table: "apartment_stacks",
    module: "building",
    fields: ["tower_id", "stack_number", "apartment_type", "bathroom_count", "area_sqm", "layout_object_key", "notes"],
    required: ["tower_id", "stack_number"],
    integers: ["stack_number", "bathroom_count"],
    numbers: ["area_sqm"],
  },
  apartments: {
    table: "apartments",
    module: "building",
    fields: [
      "tower_id", "floor_id", "stack_id", "apartment_number", "status",
      "apartment_type_override", "bathroom_count_override", "area_sqm_override", "contact_name",
      "contact_phone", "contact_email", "contact_notes",
      "tenant_name", "tenant_phone", "tenant_email",
      "handover_date", "notes",
    ],
    required: ["tower_id", "floor_id", "apartment_number"],
    integers: ["apartment_number", "bathroom_count_override"],
    numbers: ["area_sqm_override"],
    enums: { status: ["not_handed_over", "owner_occupied", "rented", "vacant", "unknown"] },
    exportColumns: [
      "apartment_code", "status", "effective_apartment_type", "effective_bathroom_count",
      "effective_area_sqm", "contact_name", "contact_phone", "tenant_name", "tenant_phone",
      "handover_date", "notes",
    ],
  },
  "board-members": {
    table: "management_board_members",
    module: "building",
    fields: ["full_name", "position", "phone", "email", "apartment_id", "start_date", "end_date", "active", "notes"],
    required: ["full_name", "position"],
    booleans: ["active"],
    exportColumns: ["full_name", "position", "phone", "email", "active", "start_date", "end_date", "notes"],
  },
  funds: {
    table: "funds",
    module: "finance",
    fields: ["opening_balance", "opening_balance_date", "notes"],
    required: [],
    integers: ["opening_balance"],
    allowCreate: false,
    allowDelete: false,
  },
  "maintenance-limits": {
    table: "maintenance_limits",
    module: "finance",
    fields: ["year", "annual_limit", "source_notes"],
    required: ["year", "annual_limit"],
    integers: ["year", "annual_limit"],
  },
  "maintenance-spending": {
    table: "maintenance_spending",
    module: "finance",
    fields: ["title", "purpose", "amount", "spending_date", "category", "vendor", "tower_id", "system_id", "asset_id", "status", "notes"],
    required: ["title", "amount", "spending_date"],
    integers: ["amount"],
    enums: { status: ["planned", "spent"] },
    exportColumns: ["title", "amount", "spending_date", "status", "category", "vendor", "purpose", "notes"],
  },
  transactions: {
    table: "fund_transactions",
    module: "finance",
    fields: ["fund_id", "transaction_type", "amount", "transaction_date", "source_or_purpose", "counterparty", "status", "category", "description", "notes"],
    required: ["fund_id", "transaction_type", "amount", "transaction_date", "source_or_purpose"],
    integers: ["amount"],
    enums: { transaction_type: ["income", "expense"], status: ["completed", "pending", "cancelled"] },
    exportColumns: ["transaction_date", "transaction_type", "status", "amount", "source_or_purpose", "counterparty", "category", "description", "notes"],
  },
  tasks: {
    table: "tasks",
    module: "tasks",
    fields: [
      "title", "description", "category", "priority", "status", "start_date", "due_date",
      "completed_at", "assigned_to", "related_apartment_id", "related_issue_id",
      "related_asset_id", "related_transaction_id", "related_maintenance_id", "notes",
    ],
    required: ["title"],
    enums: { priority: ["low", "medium", "high"], status: ["todo", "in_progress", "waiting", "completed", "cancelled"] },
    exportColumns: ["title", "status", "priority", "category", "start_date", "due_date", "is_overdue", "notes"],
  },
  systems: {
    table: "technical_systems",
    module: "operations",
    fields: ["name", "category", "location", "status", "notes"],
    required: ["name", "category"],
    enums: { status: ["active", "inactive", "under_maintenance"] },
    exportColumns: ["name", "category", "location", "status", "notes"],
  },
  assets: {
    table: "assets",
    module: "operations",
    fields: ["system_id", "name", "asset_code", "location", "manufacturer_model", "serial_number", "vendor", "purchase_date", "warranty_until", "warranty_contract", "status", "notes"],
    required: ["name"],
    enums: { status: ["active", "inactive", "under_maintenance", "disposed"] },
    exportColumns: ["name", "asset_code", "location", "manufacturer_model", "serial_number", "vendor", "status", "warranty_until", "notes"],
  },
  issues: {
    table: "issues",
    module: "operations",
    fields: [
      "title", "description", "category", "location", "source", "responsible_party",
      "resolution_details", "notes", "priority", "status", "system_id", "asset_id",
      "apartment_id", "inspection_item_id", "reported_at", "resolved_at",
    ],
    required: ["title"],
    enums: {
      priority: ["low", "medium", "high"],
      status: ["open", "in_progress", "waiting", "resolved", "closed"],
      source: ["personal_observation", "resident_feedback", "bql_report", "inspection", "technical_incident", "vendor_report", "other"],
    },
    exportColumns: ["title", "status", "priority", "source", "category", "location", "responsible_party", "reported_at", "resolved_at", "resolution_details"],
  },
  maintenance: {
    table: "maintenance_records",
    module: "operations",
    fields: ["asset_id", "system_id", "issue_id", "tower_id", "title", "scheduled_at", "completed_at", "recurrence", "vendor", "cost", "status", "notes"],
    required: ["title"],
    integers: ["cost"],
    enums: { status: ["planned", "in_progress", "completed", "cancelled"] },
    exportColumns: ["title", "status", "scheduled_at", "completed_at", "recurrence", "vendor", "cost", "notes"],
  },
};

const profileFields = ["name", "address", "total_floors", "basement_floors", "operator_company", "hotline", "website", "notes"] as const;
const catalogFields = ["catalog_kind", "name", "items", "sort_order", "active"] as const;
const catalogKinds = new Set([
  "task_category",
  "finance_income_category",
  "finance_expense_category",
  "maintenance_category",
  "system_category",
  "issue_category",
  "inspection_template",
]);
const inspectionFields = ["title", "template_name", "area_location", "tower_id", "inspected_at", "status", "notes"] as const;
const inspectionStatuses = new Set(["draft", "in_progress", "completed"]);
const inspectionItemFields = ["title", "result", "notes", "sort_order", "related_issue_id"] as const;
const inspectionResults = new Set(["passed", "failed", "follow_up", "na"]);
const readOnlyFields = new Set(["id", "workspace_id", "created_by", "updated_by", "created_at", "updated_at", "deleted_at", "deleted_by"]);

function validateId(id: string): void {
  if (!/^[0-9a-f-]{36}$/i.test(id)) throw new ApiError(400, "invalid_id", "Mã dữ liệu không hợp lệ.");
}

function isIsoDate(value: string): boolean {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(value)) return false;
  const parsed = new Date(`${value}T00:00:00.000Z`);
  return !Number.isNaN(parsed.getTime()) && parsed.toISOString().slice(0, 10) === value;
}

function todayVietnamDate(): string {
  return new Intl.DateTimeFormat("en-CA", {
    timeZone: "Asia/Ho_Chi_Minh",
    year: "numeric",
    month: "2-digit",
    day: "2-digit",
  }).format(new Date());
}

function cleanPayload(
  body: unknown,
  fields: readonly string[],
  required: readonly string[],
  definition?: Partial<Resource>,
  validateApartmentContact = true,
): Record<string, unknown> {
  if (!body || typeof body !== "object" || Array.isArray(body)) {
    throw new ApiError(400, "invalid_body", "Nội dung yêu cầu phải là một đối tượng JSON.");
  }
  const input = body as Record<string, unknown>;
  const allowed = new Set(fields);
  for (const key of Object.keys(input)) {
    if (readOnlyFields.has(key) || !allowed.has(key)) {
      throw new ApiError(400, "unknown_field", `Trường dữ liệu không được phép: ${key}.`);
    }
  }
  const payload: Record<string, unknown> = {};
  for (const key of fields) {
    const value = input[key];
    if (value === undefined) continue;
    if (value === null) {
      payload[key] = null;
      continue;
    }
    if (definition?.integers?.includes(key) && (!Number.isSafeInteger(value) || typeof value !== "number")) {
      throw new ApiError(422, "invalid_number", `${key} phải là số nguyên hợp lệ.`);
    }
    if (definition?.numbers?.includes(key) && (typeof value !== "number" || !Number.isFinite(value) || value < 0)) {
      throw new ApiError(422, "invalid_number", `${key} phải là số không âm.`);
    }
    if (definition?.booleans?.includes(key) && typeof value !== "boolean") {
      throw new ApiError(422, "invalid_boolean", `${key} phải là true hoặc false.`);
    }
    if (definition?.stringArrays?.includes(key)) {
      if (!Array.isArray(value) || value.length > 50 || value.some((item) => typeof item !== "string" || !item.trim())) {
        throw new ApiError(422, "invalid_list", `${key} phải là danh sách chuỗi hợp lệ (tối đa 50 mục).`);
      }
      payload[key] = value.map((item) => item.trim());
      continue;
    }
    if (definition?.enums?.[key] && (typeof value !== "string" || !definition.enums[key].includes(value))) {
      throw new ApiError(422, "invalid_value", `${key} không thuộc tập giá trị được hỗ trợ.`);
    }
    if (
      !definition?.integers?.includes(key) &&
      !definition?.numbers?.includes(key) &&
      !definition?.booleans?.includes(key) &&
      !definition?.stringArrays?.includes(key) &&
      typeof value !== "string"
    ) {
      throw new ApiError(422, "invalid_value", `${key} có kiểu dữ liệu không hợp lệ.`);
    }
    payload[key] = typeof value === "string" ? value.trim() : value;
  }
  for (const key of required) {
    if (payload[key] === undefined || payload[key] === null || payload[key] === "") {
      throw new ApiError(422, "required_field", `Thiếu trường bắt buộc: ${key}.`);
    }
  }
  if ("title" in payload && typeof payload.title === "string" && payload.title.length > 180) {
    throw new ApiError(422, "invalid_title", "Tiêu đề tối đa 180 ký tự.");
  }
  if ("code" in payload && typeof payload.code === "string") {
    const cleanCode = payload.code.trim();
    if (cleanCode.length < 1 || cleanCode.length > 40) {
      throw new ApiError(422, "invalid_tower_code", "Tên tòa phải từ 1 đến 40 ký tự.");
    }
    payload.code = cleanCode;
  }
  if (typeof payload.amount === "number" && payload.amount <= 0) {
    throw new ApiError(422, "invalid_amount", "Số tiền phải lớn hơn 0.");
  }
  if (typeof payload.bathroom_count === "number" && (payload.bathroom_count < 0 || payload.bathroom_count > 20)) {
    throw new ApiError(422, "invalid_bathroom_count", "Số nhà vệ sinh phải từ 0 đến 20.");
  }
  if (typeof payload.bathroom_count_override === "number" && (payload.bathroom_count_override < 0 || payload.bathroom_count_override > 20)) {
    throw new ApiError(422, "invalid_bathroom_count", "Số nhà vệ sinh phải từ 0 đến 20.");
  }
  if (typeof payload.start_date === "string" && payload.start_date && !isIsoDate(payload.start_date)) {
    throw new ApiError(422, "invalid_date", "Ngày bắt đầu phải theo định dạng YYYY-MM-DD.");
  }
  if (typeof payload.due_date === "string" && payload.due_date && !isIsoDate(payload.due_date)) {
    throw new ApiError(422, "invalid_date", "Hạn công việc phải theo định dạng YYYY-MM-DD.");
  }
  if (typeof payload.start_date === "string" && typeof payload.due_date === "string" && payload.due_date < payload.start_date) {
    throw new ApiError(422, "invalid_date_range", "Hạn hoàn thành không thể trước ngày bắt đầu.");
  }
  if (typeof payload.community_event_date === "string" && payload.community_event_date && !isIsoDate(payload.community_event_date)) {
    throw new ApiError(422, "invalid_date", "Ngày diễn ra sự kiện phải theo định dạng YYYY-MM-DD.");
  }
  if (typeof payload.community_booked_date === "string" && payload.community_booked_date && !isIsoDate(payload.community_booked_date)) {
    throw new ApiError(422, "invalid_date", "Ngày đặt lịch phải theo định dạng YYYY-MM-DD.");
  }
  if (typeof payload.community_rent_from_month === "string" && payload.community_rent_from_month && !/^\d{4}-(0[1-9]|1[0-2])$/.test(payload.community_rent_from_month)) {
    throw new ApiError(422, "invalid_month", "Tháng bắt đầu thuê phải theo định dạng YYYY-MM.");
  }
  if (typeof payload.community_rent_to_month === "string" && payload.community_rent_to_month && !/^\d{4}-(0[1-9]|1[0-2])$/.test(payload.community_rent_to_month)) {
    throw new ApiError(422, "invalid_month", "Tháng kết thúc thuê phải theo định dạng YYYY-MM.");
  }
  if (validateApartmentContact && (payload.status === "owner_occupied" || payload.status === "rented")) {
    if (!String(payload.contact_name ?? "").trim() || !String(payload.contact_phone ?? "").trim()) {
      throw new ApiError(422, "contact_required", "Căn hộ đang có người ở cần có tên và số điện thoại liên hệ.");
    }
  }
  return payload;
}

function filtersFor(workspaceId: string, resource: string, search: URLSearchParams): Record<string, string> {
  const filters: Record<string, string> = {
    workspace_id: `eq.${workspaceId}`,
    deleted_at: "is.null",
  };
  const mapping: Record<string, string[]> = {
    towers: [],
    floors: ["tower_id"],
    stacks: ["tower_id"],
    apartments: ["tower_id", "floor_id", "stack_id", "status"],
    "board-members": ["active"],
    funds: ["kind"],
    "maintenance-limits": ["year"],
    "maintenance-spending": ["status", "tower_id"],
    transactions: ["fund_id", "transaction_type", "status", "category"],
    tasks: ["status", "priority", "assigned_to", "category", "related_issue_id", "related_asset_id"],
    systems: ["status", "category"],
    assets: ["system_id", "status"],
    issues: ["status", "priority", "asset_id", "system_id", "source", "category"],
    maintenance: ["status", "asset_id", "system_id", "tower_id"],
  };
  for (const key of mapping[resource] ?? []) {
    const value = search.get(key);
    if (value) filters[key] = `eq.${value}`;
  }
  if (resource === "apartments" && search.get("q")) {
    const needle = search.get("q")!.replace(/[%(),*]/g, "").trim();
    if (needle) {
      filters.or = `(apartment_code.ilike.*${needle}*,contact_name.ilike.*${needle}*,tenant_name.ilike.*${needle}*)`;
    }
  }
  const maxLimit = resource === "apartments" || resource === "floors" ? 2000 : 200;
  const requestedLimit = Number(search.get("limit") ?? "100");
  filters.limit = String(Number.isInteger(requestedLimit) ? Math.max(1, Math.min(maxLimit, requestedLimit)) : 100);
  if (search.get("offset")) {
    const offset = Number(search.get("offset"));
    if (Number.isInteger(offset) && offset >= 0) filters.offset = String(offset);
  }
  if (resource === "tasks") filters.order = "due_date.asc.nullslast,created_at.desc";
  else if (resource === "transactions") filters.order = "transaction_date.desc,created_at.desc";
  else if (resource === "maintenance-spending") filters.order = "spending_date.desc,created_at.desc";
  else if (resource === "floors") filters.order = "floor_number.asc";
  else if (resource === "apartments") filters.order = "apartment_code.asc";
  else if (resource === "stacks") filters.order = "stack_number.asc";
  else if (resource === "towers") filters.order = "code.asc";
  else filters.order = "created_at.desc";
  return filters;
}

async function requireDomainPermission(context: DomainContext, module: string, action: PermissionAction) {
  return requirePermission(context.env, context.accessToken, context.user, context.workspaceId, module, action);
}

async function enrichAndValidateTowerPayload(
  context: DomainContext,
  payload: Record<string, unknown>,
  existing?: Record<string, unknown>,
): Promise<Record<string, unknown>> {
  const merged = { ...(existing ?? {}), ...payload };
  const checkIntRange = (key: string, label: string, min: number, max: number) => {
    const v = merged[key];
    if (typeof v === "number" && (v < min || v > max)) {
      throw new ApiError(422, "invalid_tower_structure", `${label} phải từ ${min} đến ${max}.`);
    }
  };
  checkIntRange("service_floors", "Số tầng dịch vụ", 0, 99);
  checkIntRange("apartment_floors", "Số tầng căn hộ", 0, 99);
  checkIntRange("total_floors", "Tổng số tầng", 0, 99);
  checkIntRange("basement_floors", "Số tầng hầm", 0, 20);
  checkIntRange("apartments_per_floor", "Số căn hộ mỗi tầng", 0, 99);

  const serviceArea = merged.service_area_sqm;
  const rentedService = merged.rented_service_area_sqm;
  if (typeof serviceArea === "number" && typeof rentedService === "number" && rentedService > serviceArea) {
    throw new ApiError(422, "invalid_service_area", "Diện tích dịch vụ đã cho thuê không được vượt quá tổng diện tích dịch vụ.");
  }

  const roomStatus = String(merged.community_room_status ?? "free");
  if (roomStatus === "rented") {
    const tenantName = String(merged.community_tenant_name ?? "").trim();
    const tenantPhone = String(merged.community_tenant_phone ?? "").trim();
    const fromMonth = String(merged.community_rent_from_month ?? "").trim();
    const toMonth = String(merged.community_rent_to_month ?? "").trim();
    const price = merged.community_rent_price;
    if (!tenantName || !tenantPhone || !fromMonth || !toMonth || typeof price !== "number" || price <= 0) {
      throw new ApiError(422, "community_rent_required", "Khi cho thuê phòng cộng đồng cần nhập tên, SĐT người thuê, từ tháng, đến tháng và giá thuê > 0.");
    }
    if (toMonth < fromMonth) {
      throw new ApiError(422, "invalid_month_range", "Tháng kết thúc thuê không được trước tháng bắt đầu.");
    }
  } else if (roomStatus === "scheduled") {
    const aptId = merged.community_booker_apartment_id;
    if (typeof aptId === "string" && aptId.trim()) {
      validateId(aptId.trim());
      const aptRows = await supabaseRest<Array<Record<string, unknown>>>(context.env, context.accessToken, queryPath("apartments", {
        workspace_id: `eq.${context.workspaceId}`, id: `eq.${aptId.trim()}`, deleted_at: "is.null", limit: "1",
      }));
      const apt = aptRows[0];
      if (!apt) throw new ApiError(422, "invalid_apartment", "Không tìm thấy căn hộ người đặt trong tòa nhà.");
      payload.community_booker_apartment_id = apt.id;
      payload.community_booker_apartment_code = apt.apartment_code;
      const aptContact = String(apt.contact_name ?? "").trim();
      if (!String(payload.community_booker_name ?? "").trim() && aptContact) {
        payload.community_booker_name = aptContact;
      }
      merged.community_booker_apartment_code = apt.apartment_code;
      merged.community_booker_name = payload.community_booker_name ?? merged.community_booker_name;
    }
    const eventName = String(merged.community_event_name ?? "").trim();
    const bookerName = String(merged.community_booker_name ?? "").trim();
    const bookerApt = String(merged.community_booker_apartment_code ?? "").trim();
    const eventDate = String(merged.community_event_date ?? "").trim();
    const bookedDate = String(merged.community_booked_date ?? "").trim();
    if (!eventName || !bookerName || !bookerApt || !eventDate || !bookedDate) {
      throw new ApiError(422, "community_schedule_required", "Khi đặt lịch phòng cộng đồng cần nhập tên sự kiện, căn hộ/người đặt, ngày diễn ra và ngày đặt.");
    }
  }
  return payload;
}

async function updateRow(context: DomainContext, table: string, id: string, payload: Record<string, unknown>): Promise<Record<string, unknown>> {
  const version = context.request.headers.get("if-match")?.replace(/^"|"$/g, "");
  if (!version || Number.isNaN(Date.parse(version))) {
    throw new ApiError(428, "version_required", "Cần gửi If-Match với phiên bản updated_at hiện tại.");
  }
  const rows = await supabaseRest<Array<Record<string, unknown>>>(context.env, context.accessToken, queryPath(table, {
    workspace_id: `eq.${context.workspaceId}`, id: `eq.${id}`, deleted_at: "is.null", updated_at: `eq.${version}`,
  }), {
    method: "PATCH", headers: { prefer: "return=representation" }, body: JSON.stringify(payload),
  });
  if (rows.length === 0) throw new ApiError(409, "stale_update", "Bản ghi đã thay đổi. Tải lại trước khi lưu.");
  return rows[0];
}

async function softDeleteRow(
  context: DomainContext,
  table: string,
  id: string,
  deletedAt = new Date().toISOString(),
): Promise<string> {
  const version = context.request.headers.get("if-match")?.replace(/^"|"$/g, "");
  if (!version || Number.isNaN(Date.parse(version))) {
    throw new ApiError(428, "version_required", "Cần gửi If-Match với phiên bản updated_at hiện tại.");
  }
  const { count } = await supabaseRestCount(
    context.env,
    context.accessToken,
    queryPath(table, {
      workspace_id: `eq.${context.workspaceId}`,
      id: `eq.${id}`,
      deleted_at: "is.null",
      updated_at: `eq.${version}`,
    }),
    {
      method: "PATCH",
      body: JSON.stringify({ deleted_at: deletedAt }),
    },
  );
  if (count === 0) throw new ApiError(409, "stale_update", "Bản ghi đã thay đổi. Tải lại trước khi xóa.");
  return id;
}

async function enrichApartments(context: DomainContext, apartments: Array<Record<string, unknown>>) {
  const cleanOverrideText = (val: unknown): string | null => {
    if (typeof val !== "string") return null;
    const trimmed = val.trim();
    return trimmed ? trimmed : null;
  };
  const stackIds = [...new Set(apartments.map((apartment) => apartment.stack_id).filter((id): id is string => typeof id === "string"))];
  if (stackIds.length === 0) {
    return apartments.map((apartment) => ({
      ...apartment,
      effective_apartment_type: cleanOverrideText(apartment.apartment_type_override),
      effective_bathroom_count: apartment.bathroom_count_override ?? null,
      effective_area_sqm: apartment.area_sqm_override ?? null,
    }));
  }
  const stacks = await supabaseRest<Array<Record<string, unknown>>>(context.env, context.accessToken, queryPath("apartment_stacks", {
    workspace_id: `eq.${context.workspaceId}`, id: `in.(${stackIds.join(",")})`, deleted_at: "is.null",
  }));
  const byId = new Map(stacks.map((stack) => [stack.id, stack]));
  return apartments.map((apartment) => {
    const stack = byId.get(apartment.stack_id);
    const cleanStackType = cleanOverrideText(stack?.apartment_type);
    return {
      ...apartment,
      effective_apartment_type: cleanOverrideText(apartment.apartment_type_override) ?? cleanStackType ?? null,
      effective_bathroom_count: apartment.bathroom_count_override ?? stack?.bathroom_count ?? null,
      effective_area_sqm: apartment.area_sqm_override ?? stack?.area_sqm ?? null,
    };
  });
}

function enrichTasksWithOverdue(tasks: Array<Record<string, unknown>>) {
  const today = todayVietnamDate();
  return tasks.map((task) => {
    const dueDate = typeof task.due_date === "string" ? task.due_date : null;
    const active = !["completed", "cancelled"].includes(String(task.status));
    return {
      ...task,
      is_overdue: Boolean(dueDate && dueDate < today && active),
      is_due_today: Boolean(dueDate && dueDate === today && active),
    };
  });
}

function csvCell(value: unknown): string {
  const raw = value === null || value === undefined ? "" : String(value);
  const safe = /^[=+\-@\t\r]/.test(raw) ? `'${raw}` : raw;
  return `"${safe.replace(/"/g, '""')}"`;
}

function toCsv(columns: readonly string[], rows: Array<Record<string, unknown>>): string {
  const header = columns.map(csvCell).join(",");
  const body = rows.map((row) => columns.map((col) => csvCell(row[col])).join(","));
  return `\uFEFF${[header, ...body].join("\r\n")}`;
}

async function handleFinanceSummary(context: DomainContext): Promise<Response> {
  await requireDomainPermission(context, "finance", "view");
  const year = Number(context.url.searchParams.get("year") ?? new Date().getFullYear());
  if (!Number.isInteger(year) || year < 2000 || year > 2200) throw new ApiError(400, "invalid_year", "Năm tài chính không hợp lệ.");
  const summary = await supabaseRest<Record<string, unknown>>(context.env, context.accessToken, "rpc/finance_summary", {
    method: "POST", body: JSON.stringify({ p_workspace_id: context.workspaceId, p_year: year }),
  });
  return json({ year, ...summary });
}

async function handleDashboardSummary(context: DomainContext): Promise<Response> {
  await requireDomainPermission(context, "dashboard", "view");
  const dashboard = await supabaseRest<Record<string, unknown>>(context.env, context.accessToken, "rpc/dashboard_summary", {
    method: "POST", body: JSON.stringify({ p_workspace_id: context.workspaceId }),
  });
  return json({ dashboard });
}

async function handleQuickCapture(context: DomainContext, itemId?: string, subAction?: string): Promise<Response> {
  const method = context.request.method.toUpperCase();

  if (method === "GET" && !itemId) {
    const membership = await requireMembership(context.env, context.accessToken, context.user, context.workspaceId);
    if (membership.role !== "owner" && membership.role !== "admin" && !membership.is_system_admin) {
      try {
        await requireDomainPermission(context, "tasks", "view");
      } catch {
        await requireDomainPermission(context, "operations", "view");
      }
    }
    const drafts = await supabaseRest<Array<Record<string, unknown>>>(
      context.env,
      context.accessToken,
      queryPath("quick_capture_drafts", {
        workspace_id: `eq.${context.workspaceId}`,
        deleted_at: "is.null",
        order: "created_at.desc",
        limit: "100",
      }),
    );
    return json({ drafts });
  }

  if (method === "DELETE" && itemId && !subAction) {
    validateId(itemId);
    try {
      await requireDomainPermission(context, "tasks", "delete");
    } catch {
      await requireDomainPermission(context, "operations", "delete");
    }
    const id = await softDeleteRow(context, "quick_capture_drafts", itemId);
    return json({ deleted: true, id });
  }

  if (method === "POST" && itemId && subAction === "convert") {
    validateId(itemId);
    const body = await readJson<{ targetType?: string; priority?: string; due_date?: string }>(context.request);
    const targetType = body?.targetType;
    if (targetType !== "task" && targetType !== "issue") {
      throw new ApiError(422, "invalid_convert_target", "Chỉ hỗ trợ chuyển nháp thành Công việc hoặc Sự cố.");
    }
    const targetModule = targetType === "task" ? "tasks" : "operations";
    await requireDomainPermission(context, targetModule, "create");
    const drafts = await supabaseRest<Array<Record<string, unknown>>>(
      context.env,
      context.accessToken,
      queryPath("quick_capture_drafts", {
        workspace_id: `eq.${context.workspaceId}`,
        id: `eq.${itemId}`,
        deleted_at: "is.null",
        limit: "1",
      }),
    );
    const draft = drafts[0];
    if (!draft) throw new ApiError(404, "draft_not_found", "Không tìm thấy bản nháp ghi nhanh.");
    if (draft.status === "converted") throw new ApiError(409, "draft_already_converted", "Bản nháp này đã được chuyển đổi trước đó.");

    const table = targetType === "task" ? "tasks" : "issues";
    const recordPayload = targetType === "task"
      ? {
          workspace_id: context.workspaceId,
          title: draft.title,
          description: draft.content ?? null,
          priority: body?.priority && ["low", "medium", "high"].includes(body.priority) ? body.priority : "medium",
          status: "todo",
          ...(body?.due_date && isIsoDate(body.due_date) ? { due_date: body.due_date } : {}),
        }
      : {
          workspace_id: context.workspaceId,
          title: draft.title,
          description: draft.content ?? null,
          priority: body?.priority && ["low", "medium", "high"].includes(body.priority) ? body.priority : "medium",
          status: "open",
          source: "personal_observation",
        };
    const createdRows = await supabaseRest<Array<Record<string, unknown>>>(context.env, context.accessToken, table, {
      method: "POST",
      headers: { prefer: "return=representation" },
      body: JSON.stringify(recordPayload),
    });
    const created = createdRows[0];
    if (!created?.id) throw new ApiError(502, "convert_failed", "Không thể tạo bản ghi từ nháp.");

    const updatedDraft = await updateRow(context, "quick_capture_drafts", itemId, {
      status: "converted",
      converted_entity_type: targetType,
      converted_entity_id: String(created.id),
    });
    return json({ converted: true, targetType, record: created, draft: updatedDraft }, 201);
  }

  if (method !== "POST" || itemId) {
    throw new ApiError(405, "method_not_allowed", "Phương thức không được hỗ trợ cho ghi nhanh.");
  }

  const body = await readJson(context.request) as Record<string, unknown> | null;
  if (!body || typeof body.type !== "string" || !body.data || typeof body.data !== "object" || Array.isArray(body.data)) {
    throw new ApiError(400, "invalid_quick_capture", "Cần loại ghi nhanh và dữ liệu bản ghi.");
  }

  if (body.type === "note" || body.type === "photo") {
    try {
      await requireDomainPermission(context, "tasks", "create");
    } catch {
      await requireDomainPermission(context, "operations", "create");
    }
    const draftPayload = cleanPayload(body.data, ["title", "content"], ["title"]);
    const rows = await supabaseRest<Array<Record<string, unknown>>>(context.env, context.accessToken, "quick_capture_drafts", {
      method: "POST",
      headers: { prefer: "return=representation" },
      body: JSON.stringify({
        workspace_id: context.workspaceId,
        kind: body.type,
        status: "draft",
        ...draftPayload,
      }),
    });
    return json({ captureType: body.type, draft: rows[0] ?? null, record: rows[0] ?? null }, 201);
  }

  if (body.type === "inspection") {
    await requireDomainPermission(context, "inspection", "create");
    const inspPayload = cleanPayload(body.data, ["title", "area_location", "notes"], ["title"]);
    const rows = await supabaseRest<Array<Record<string, unknown>>>(context.env, context.accessToken, "inspections", {
      method: "POST",
      headers: { prefer: "return=representation" },
      body: JSON.stringify({
        workspace_id: context.workspaceId,
        inspected_at: todayVietnamDate(),
        status: "in_progress",
        ...inspPayload,
      }),
    });
    return json({ captureType: "inspection", record: rows[0] ?? null }, 201);
  }

  const definitionByType: Record<string, { resource: string; module: string }> = {
    task: { resource: "tasks", module: "tasks" },
    issue: { resource: "issues", module: "operations" },
    transaction: { resource: "transactions", module: "finance" },
  };
  const target = definitionByType[body.type];
  if (!target) {
    throw new ApiError(422, "unsupported_quick_capture", "Ghi nhanh hỗ trợ công việc, sự cố, giao dịch, kiểm tra, ghi chú và ảnh.");
  }
  const definition = resources[target.resource];
  await requireDomainPermission(context, target.module, "create");
  const payload = cleanPayload(body.data, definition.fields, definition.required, definition);
  if (body.type === "task") {
    if (payload.status === undefined) payload.status = "todo";
    if (payload.priority === undefined) payload.priority = "medium";
    if (typeof payload.due_date === "string" && !isIsoDate(payload.due_date)) throw new ApiError(422, "invalid_due_date", "Hạn công việc cần theo định dạng YYYY-MM-DD.");
  } else if (body.type === "issue") {
    if (payload.status === undefined) payload.status = "open";
    if (payload.priority === undefined) payload.priority = "medium";
    if (payload.source === undefined) payload.source = "personal_observation";
  } else {
    if (typeof payload.amount !== "number" || payload.amount <= 0) throw new ApiError(422, "invalid_amount", "Số tiền giao dịch phải lớn hơn 0.");
    if (typeof payload.transaction_date !== "string" || !isIsoDate(payload.transaction_date)) {
      throw new ApiError(422, "invalid_transaction_date", "Ngày giao dịch cần theo định dạng YYYY-MM-DD.");
    }
  }
  const rows = await supabaseRest<Array<Record<string, unknown>>>(context.env, context.accessToken, definition.table, {
    method: "POST", headers: { prefer: "return=representation" },
    body: JSON.stringify({ workspace_id: context.workspaceId, ...payload }),
  });
  return json({ captureType: body.type, record: rows[0] ?? null }, 201);
}

async function handleCatalogs(context: DomainContext, itemId?: string): Promise<Response> {
  const method = context.request.method.toUpperCase();
  if (method === "GET" && !itemId) {
    await requireMembership(context.env, context.accessToken, context.user, context.workspaceId);
    const filters: Record<string, string> = {
      workspace_id: `eq.${context.workspaceId}`,
      deleted_at: "is.null",
      order: "catalog_kind.asc,sort_order.asc,name.asc",
      limit: "200",
    };
    const kind = context.url.searchParams.get("catalog_kind");
    if (kind) {
      if (!catalogKinds.has(kind)) throw new ApiError(400, "invalid_catalog_kind", "Loại danh mục không hợp lệ.");
      filters.catalog_kind = `eq.${kind}`;
    }
    const records = await supabaseRest<Array<Record<string, unknown>>>(context.env, context.accessToken, queryPath("workspace_catalogs", filters));
    return json({ records });
  }

  await requireAdmin(context.env, context.accessToken, context.user, context.workspaceId);
  if (method === "POST" && !itemId) {
    const payload = cleanPayload(await readJson(context.request), catalogFields, ["catalog_kind", "name"], {
      integers: ["sort_order"],
      booleans: ["active"],
      stringArrays: ["items"],
      enums: { catalog_kind: [...catalogKinds] },
    });
    const rows = await supabaseRest<Array<Record<string, unknown>>>(context.env, context.accessToken, "workspace_catalogs", {
      method: "POST",
      headers: { prefer: "return=representation" },
      body: JSON.stringify({ workspace_id: context.workspaceId, ...payload }),
    });
    return json({ record: rows[0] ?? null }, 201);
  }
  if ((method === "PATCH" || method === "PUT") && itemId) {
    validateId(itemId);
    const payload = cleanPayload(await readJson(context.request), catalogFields, [], {
      integers: ["sort_order"],
      booleans: ["active"],
      stringArrays: ["items"],
      enums: { catalog_kind: [...catalogKinds] },
    });
    if (Object.keys(payload).length === 0) throw new ApiError(400, "empty_update", "Không có trường nào để cập nhật.");
    return json({ record: await updateRow(context, "workspace_catalogs", itemId, payload) });
  }
  if (method === "DELETE" && itemId) {
    validateId(itemId);
    const id = await softDeleteRow(context, "workspace_catalogs", itemId);
    return json({ deleted: true, id });
  }
  throw new ApiError(405, "method_not_allowed", "Phương thức không được hỗ trợ cho danh mục.");
}

async function handleInspections(context: DomainContext, suffixSegments: string[]): Promise<Response | null> {
  const method = context.request.method.toUpperCase();
  const inspectionId = suffixSegments[1];
  const subResource = suffixSegments[2];
  const itemId = suffixSegments[3];
  const itemAction = suffixSegments[4];

  // POST /v1/workspaces/{id}/inspections/{inspectionId}/items/{itemId}/issue
  if (inspectionId && subResource === "items" && itemId && itemAction === "issue" && method === "POST") {
    validateId(inspectionId);
    validateId(itemId);
    await requireDomainPermission(context, "operations", "create");
    await requireDomainPermission(context, "inspection", "update");

    const itemRows = await supabaseRest<Array<Record<string, unknown>>>(
      context.env,
      context.accessToken,
      queryPath("inspection_items", {
        workspace_id: `eq.${context.workspaceId}`,
        inspection_id: `eq.${inspectionId}`,
        id: `eq.${itemId}`,
        deleted_at: "is.null",
        limit: "1",
      }),
    );
    const item = itemRows[0];
    if (!item) throw new ApiError(404, "inspection_item_not_found", "Không tìm thấy hạng mục kiểm tra.");
    if (item.related_issue_id) throw new ApiError(409, "issue_already_created", "Hạng mục này đã được tạo sự cố liên kết.");

    const hasBody = Boolean(context.request.headers.get("content-type"));
    const body: Record<string, unknown> = hasBody
      ? await readJson<Record<string, unknown>>(context.request)
      : {};
    const inspRows = await supabaseRest<Array<Record<string, unknown>>>(
      context.env,
      context.accessToken,
      queryPath("inspections", {
        workspace_id: `eq.${context.workspaceId}`,
        id: `eq.${inspectionId}`,
        deleted_at: "is.null",
        limit: "1",
      }),
    );
    const insp = inspRows[0];

    const issueTitle = typeof body.title === "string" && body.title.trim() ? body.title.trim() : `[Kiểm tra] ${String(item.title)}`;
    const priority = typeof body.priority === "string" && ["low", "medium", "high"].includes(body.priority) ? body.priority : "high";
    const description = typeof body.description === "string" && body.description.trim()
      ? body.description.trim()
      : String(item.notes ?? `Phát hiện từ đợt kiểm tra: ${String(insp?.title ?? "")}`);

    const createdIssues = await supabaseRest<Array<Record<string, unknown>>>(context.env, context.accessToken, "issues", {
      method: "POST",
      headers: { prefer: "return=representation" },
      body: JSON.stringify({
        workspace_id: context.workspaceId,
        title: issueTitle.slice(0, 180),
        description,
        priority,
        status: "open",
        source: "inspection",
        location: typeof body.location === "string" && body.location.trim() ? body.location.trim() : (insp?.area_location ?? null),
        inspection_item_id: itemId,
      }),
    });
    const issue = createdIssues[0];
    if (!issue?.id) throw new ApiError(502, "issue_create_failed", "Không thể tạo sự cố từ hạng mục kiểm tra.");

    const updatedItem = await supabaseRest<Array<Record<string, unknown>>>(
      context.env,
      context.accessToken,
      queryPath("inspection_items", {
        workspace_id: `eq.${context.workspaceId}`,
        id: `eq.${itemId}`,
        deleted_at: "is.null",
      }),
      {
        method: "PATCH",
        headers: { prefer: "return=representation" },
        body: JSON.stringify({ related_issue_id: issue.id }),
      },
    );
    return json({ issue, item: updatedItem[0] ?? item }, 201);
  }

  // /v1/workspaces/{id}/inspections/{inspectionId}/items[/{itemId}]
  if (inspectionId && subResource === "items" && !itemAction) {
    validateId(inspectionId);
    const action: PermissionAction = method === "GET" ? "view" : method === "POST" ? "create" : method === "DELETE" ? "delete" : "update";
    await requireDomainPermission(context, "inspection", action);

    if (method === "GET") {
      const filters: Record<string, string> = {
        workspace_id: `eq.${context.workspaceId}`,
        inspection_id: `eq.${inspectionId}`,
        deleted_at: "is.null",
        order: "sort_order.asc,created_at.asc",
      };
      if (itemId) {
        validateId(itemId);
        filters.id = `eq.${itemId}`;
        filters.limit = "1";
      }
      const rows = await supabaseRest<Array<Record<string, unknown>>>(context.env, context.accessToken, queryPath("inspection_items", filters));
      if (itemId && !rows[0]) throw new ApiError(404, "inspection_item_not_found", "Không tìm thấy hạng mục kiểm tra.");
      return json(itemId ? { record: rows[0] } : { records: rows });
    }
    if (method === "POST" && !itemId) {
      const payload = cleanPayload(await readJson(context.request), inspectionItemFields, ["title"], {
        integers: ["sort_order"],
        enums: { result: [...inspectionResults] },
      });
      const rows = await supabaseRest<Array<Record<string, unknown>>>(context.env, context.accessToken, "inspection_items", {
        method: "POST",
        headers: { prefer: "return=representation" },
        body: JSON.stringify({ workspace_id: context.workspaceId, inspection_id: inspectionId, ...payload }),
      });
      return json({ record: rows[0] ?? null }, 201);
    }
    if ((method === "PATCH" || method === "PUT") && itemId) {
      validateId(itemId);
      const payload = cleanPayload(await readJson(context.request), inspectionItemFields, [], {
        integers: ["sort_order"],
        enums: { result: [...inspectionResults] },
      });
      if (Object.keys(payload).length === 0) throw new ApiError(400, "empty_update", "Không có trường nào để cập nhật.");
      return json({ record: await updateRow(context, "inspection_items", itemId, payload) });
    }
    if (method === "DELETE" && itemId) {
      validateId(itemId);
      const id = await softDeleteRow(context, "inspection_items", itemId);
      return json({ deleted: true, id });
    }
    throw new ApiError(405, "method_not_allowed", "Phương thức không được hỗ trợ cho hạng mục kiểm tra.");
  }

  if (subResource) return null;

  // /v1/workspaces/{id}/inspections[/{inspectionId}]
  const action: PermissionAction = method === "GET" ? "view" : method === "POST" ? "create" : method === "DELETE" ? "delete" : "update";
  await requireDomainPermission(context, "inspection", action);

  if (method === "GET") {
    const filters: Record<string, string> = {
      workspace_id: `eq.${context.workspaceId}`,
      deleted_at: "is.null",
      order: "inspected_at.desc,created_at.desc",
      limit: "100",
    };
    if (inspectionId) {
      validateId(inspectionId);
      filters.id = `eq.${inspectionId}`;
      filters.limit = "1";
    }
    const rows = await supabaseRest<Array<Record<string, unknown>>>(context.env, context.accessToken, queryPath("inspections", filters));
    if (inspectionId && !rows[0]) throw new ApiError(404, "inspection_not_found", "Không tìm thấy đợt kiểm tra.");

    const ids = rows.map((row) => String(row.id));
    let itemsByInspection = new Map<string, Array<Record<string, unknown>>>();
    if (ids.length > 0) {
      const items = await supabaseRest<Array<Record<string, unknown>>>(
        context.env,
        context.accessToken,
        queryPath("inspection_items", {
          workspace_id: `eq.${context.workspaceId}`,
          inspection_id: `in.(${ids.join(",")})`,
          deleted_at: "is.null",
          order: "sort_order.asc,created_at.asc",
        }),
      );
      itemsByInspection = items.reduce((acc, item) => {
        const key = String(item.inspection_id);
        const list = acc.get(key) ?? [];
        list.push(item);
        acc.set(key, list);
        return acc;
      }, new Map<string, Array<Record<string, unknown>>>());
    }
    const enriched = rows.map((row) => ({ ...row, items: itemsByInspection.get(String(row.id)) ?? [] }));
    return json(inspectionId ? { record: enriched[0] } : { records: enriched });
  }

  if (method === "POST" && !inspectionId) {
    const rawBody = await readJson<Record<string, unknown>>(context.request);
    if (!rawBody || typeof rawBody !== "object" || Array.isArray(rawBody)) {
      throw new ApiError(400, "invalid_body", "Nội dung yêu cầu không hợp lệ.");
    }
    const templateId = typeof rawBody.template_id === "string" ? rawBody.template_id : undefined;
    const rawItems = Array.isArray(rawBody.items) ? rawBody.items : undefined;
    const inspectionInput: Record<string, unknown> = { ...rawBody };
    delete inspectionInput.template_id;
    delete inspectionInput.items;

    const payload = cleanPayload(inspectionInput, inspectionFields, ["title"], {
      enums: { status: [...inspectionStatuses] },
    });

    let itemTitles: string[] = [];
    if (rawItems) {
      itemTitles = rawItems.filter((item): item is string => typeof item === "string" && item.trim().length > 0).map((item) => item.trim());
    } else if (templateId) {
      validateId(templateId);
      const templates = await supabaseRest<Array<Record<string, unknown>>>(
        context.env,
        context.accessToken,
        queryPath("workspace_catalogs", {
          workspace_id: `eq.${context.workspaceId}`,
          id: `eq.${templateId}`,
          catalog_kind: "eq.inspection_template",
          deleted_at: "is.null",
          limit: "1",
        }),
      );
      const tpl = templates[0];
      if (!tpl) throw new ApiError(404, "template_not_found", "Không tìm thấy mẫu kiểm tra.");
      if (!payload.template_name && typeof tpl.name === "string") payload.template_name = tpl.name;
      if (Array.isArray(tpl.items)) {
        itemTitles = tpl.items.filter((item): item is string => typeof item === "string" && item.trim().length > 0);
      }
    }

    const createdRows = await supabaseRest<Array<Record<string, unknown>>>(context.env, context.accessToken, "inspections", {
      method: "POST",
      headers: { prefer: "return=representation" },
      body: JSON.stringify({
        workspace_id: context.workspaceId,
        inspected_at: todayVietnamDate(),
        status: "in_progress",
        ...payload,
      }),
    });
    const inspection = createdRows[0];
    if (!inspection?.id) throw new ApiError(502, "inspection_create_failed", "Không thể tạo đợt kiểm tra.");

    let createdItems: Array<Record<string, unknown>> = [];
    if (itemTitles.length > 0) {
      createdItems = await supabaseRest<Array<Record<string, unknown>>>(context.env, context.accessToken, "inspection_items", {
        method: "POST",
        headers: { prefer: "return=representation" },
        body: JSON.stringify(
          itemTitles.map((title, index) => ({
            workspace_id: context.workspaceId,
            inspection_id: inspection.id,
            title: title.slice(0, 240),
            result: "na",
            sort_order: index + 1,
          })),
        ),
      });
    }
    return json({ record: { ...inspection, items: createdItems } }, 201);
  }

  if ((method === "PATCH" || method === "PUT") && inspectionId) {
    validateId(inspectionId);
    const payload = cleanPayload(await readJson(context.request), inspectionFields, [], {
      enums: { status: [...inspectionStatuses] },
    });
    if (Object.keys(payload).length === 0) throw new ApiError(400, "empty_update", "Không có trường nào để cập nhật.");
    return json({ record: await updateRow(context, "inspections", inspectionId, payload) });
  }

  if (method === "DELETE" && inspectionId) {
    validateId(inspectionId);
    const id = await softDeleteRow(context, "inspections", inspectionId);
    return json({ deleted: true, id });
  }

  throw new ApiError(405, "method_not_allowed", "Phương thức không được hỗ trợ cho kiểm tra.");
}

export async function handleDomainRoute(context: DomainContext): Promise<Response | null> {
  const method = context.request.method.toUpperCase();
  const normalizedPath = context.url.pathname.replace(/\/+$/, "") || "/";
  const prefixMatch = normalizedPath.match(/^\/v1\/workspaces\/[^/]+\/(.+)$/);
  if (!prefixMatch) return null;
  const suffixSegments = prefixMatch[1].split("/");
  const resourceName = suffixSegments[0];
  const itemId = suffixSegments[1];

  if (resourceName === "finance" && itemId === "summary" && suffixSegments.length === 2 && method === "GET") {
    return handleFinanceSummary(context);
  }
  if (resourceName === "dashboard" && suffixSegments.length === 1 && method === "GET") {
    return handleDashboardSummary(context);
  }
  if (resourceName === "quick-captures") {
    if (suffixSegments.length <= 3) {
      return handleQuickCapture(context, itemId, suffixSegments[2]);
    }
    return null;
  }

  if (resourceName === "assignees" && suffixSegments.length === 1 && method === "GET") {
    await requireMembership(context.env, context.accessToken, context.user, context.workspaceId);
    const members = await supabaseRest<unknown[]>(
      context.env,
      context.accessToken,
      "rpc/list_workspace_members",
      { method: "POST", body: JSON.stringify({ p_workspace_id: context.workspaceId }) },
    );
    const activeMembers = Array.isArray(members)
      ? members.filter((member) => (member as Record<string, unknown>).status === "active")
      : [];
    return json({ members: activeMembers });
  }

  if (resourceName === "catalogs" && suffixSegments.length <= 2) {
    return handleCatalogs(context, itemId);
  }

  if (resourceName === "inspections") {
    return handleInspections(context, suffixSegments);
  }

  if (resourceName === "building" && suffixSegments.length === 1) {
    const actor = await requireDomainPermission(context, "building", method === "GET" ? "view" : method === "POST" ? "create" : "update");
    if (method === "GET") {
      const rows = await supabaseRest<Array<Record<string, unknown>>>(context.env, context.accessToken, queryPath("building_profile", {
        workspace_id: `eq.${context.workspaceId}`, deleted_at: "is.null", limit: "1",
      }));
      return json({ building: rows[0] ?? null });
    }
    if (method === "PUT" || method === "PATCH") {
      if (!actor.is_system_admin && actor.role !== "owner" && actor.role !== "admin") {
        throw new ApiError(403, "admin_required", "Chỉ tài khoản Admin mới được cập nhật thông tin vận hành và chung cư.");
      }
      const body = await readJson(context.request);
      const payload = cleanPayload(body, profileFields, method === "PUT" ? ["name"] : [], {
        integers: ["total_floors", "basement_floors"],
      });
      const current = await supabaseRest<Array<{ id: string }>>(context.env, context.accessToken, queryPath("building_profile", {
        workspace_id: `eq.${context.workspaceId}`, deleted_at: "is.null", limit: "1",
      }, "id"));
      if (!current[0]) {
        if (method !== "PUT") throw new ApiError(404, "building_not_found", "Chưa có hồ sơ tòa nhà.");
        await requireDomainPermission(context, "building", "create");
        const rows = await supabaseRest<Array<Record<string, unknown>>>(context.env, context.accessToken, "building_profile", {
          method: "POST", headers: { prefer: "return=representation" },
          body: JSON.stringify({ workspace_id: context.workspaceId, ...payload }),
        });
        return json({ building: rows[0] ?? null }, 201);
      }
      return json({ building: await updateRow(context, "building_profile", current[0].id, payload) });
    }
    throw new ApiError(405, "method_not_allowed", "Phương thức này chưa được hỗ trợ.");
  }

  if (resourceName === "audit" && suffixSegments.length === 1) {
    if (method !== "GET") throw new ApiError(405, "method_not_allowed", "Nhật ký chỉ hỗ trợ đọc.");
    const membership = await requireDomainPermission(context, "dashboard", "view");
    if (membership.role !== "owner" && membership.role !== "admin" && !membership.is_system_admin) {
      throw new ApiError(403, "admin_required", "Nhật ký chỉ dành cho Owner/Admin.");
    }
    const requestedLimit = Number(context.url.searchParams.get("limit") ?? "100");
    const limit = Number.isInteger(requestedLimit) ? Math.max(1, Math.min(200, requestedLimit)) : 100;
    const targetType = context.url.searchParams.get("target_type")?.trim() || null;
    const events = await supabaseRest<unknown[]>(context.env, context.accessToken, "rpc/list_workspace_audit", {
      method: "POST",
      body: JSON.stringify({ p_workspace_id: context.workspaceId, p_limit: limit, p_target_type: targetType }),
    });
    return json({ events: Array.isArray(events) ? events : [] });
  }

  // Export CSV endpoint: GET /v1/workspaces/{id}/{resource}/export
  if (suffixSegments.length === 2 && itemId === "export" && method === "GET") {
    if (resourceName === "inspections") {
      await requireDomainPermission(context, "inspection", "export");
      const rows = await supabaseRest<Array<Record<string, unknown>>>(context.env, context.accessToken, queryPath("inspections", {
        workspace_id: `eq.${context.workspaceId}`, deleted_at: "is.null", order: "inspected_at.desc", limit: "200",
      }));
      const csv = toCsv(["title", "template_name", "area_location", "inspected_at", "status", "notes"], rows);
      return new Response(csv, {
        headers: {
          "content-type": "text/csv; charset=utf-8",
          "content-disposition": `attachment; filename="inspections-${context.workspaceId}.csv"`,
          "cache-control": "private, no-store",
        },
      });
    }
    const def = resources[resourceName];
    if (!def || !def.exportColumns) return null;
    await requireDomainPermission(context, def.module, "export");
    const filters = filtersFor(context.workspaceId, resourceName, context.url.searchParams);
    filters.limit = resourceName === "apartments" ? "2000" : "200";
    let rows = await supabaseRest<Array<Record<string, unknown>>>(context.env, context.accessToken, queryPath(def.table, filters));
    if (resourceName === "apartments") rows = await enrichApartments(context, rows);
    if (resourceName === "tasks") rows = enrichTasksWithOverdue(rows);
    const csv = toCsv(def.exportColumns, rows);
    return new Response(csv, {
      headers: {
        "content-type": "text/csv; charset=utf-8",
        "content-disposition": `attachment; filename="${resourceName}-${context.workspaceId}.csv"`,
        "cache-control": "private, no-store",
      },
    });
  }

  if (suffixSegments.length > 2) return null;

  const definition = resources[resourceName];
  if (!definition) return null;
  const action: PermissionAction = method === "GET" ? "view" : method === "POST" ? "create" : method === "DELETE" ? "delete" : "update";
  await requireDomainPermission(context, definition.module, action);

  if (method === "GET") {
    const filters = filtersFor(context.workspaceId, resourceName, context.url.searchParams);
    if (itemId) {
      validateId(itemId);
      filters.id = `eq.${itemId}`;
      filters.limit = "1";
    }
    let rows = await supabaseRest<Array<Record<string, unknown>>>(context.env, context.accessToken, queryPath(definition.table, filters));
    if (resourceName === "apartments") {
      rows = await enrichApartments(context, rows);
      if (!itemId) {
        const hasContact = context.url.searchParams.get("has_contact");
        if (hasContact === "true") {
          rows = rows.filter((apt) => Boolean(
            String(apt.contact_name ?? "").trim() ||
            String(apt.contact_phone ?? "").trim() ||
            String(apt.tenant_name ?? "").trim() ||
            String(apt.tenant_phone ?? "").trim(),
          ));
        } else if (hasContact === "false") {
          rows = rows.filter((apt) =>
            !String(apt.contact_name ?? "").trim() &&
            !String(apt.contact_phone ?? "").trim() &&
            !String(apt.tenant_name ?? "").trim() &&
            !String(apt.tenant_phone ?? "").trim(),
          );
        }
        const aptType = context.url.searchParams.get("apartment_type")?.trim();
        if (aptType) {
          rows = rows.filter((apt) => String(apt.effective_apartment_type ?? "").toLowerCase() === aptType.toLowerCase());
        }
      }
    }
    if (resourceName === "tasks") {
      rows = enrichTasksWithOverdue(rows);
      if (!itemId && context.url.searchParams.get("overdue") === "true") {
        rows = rows.filter((task) => task.is_overdue === true);
      }
    }
    if (itemId && !rows[0]) throw new ApiError(404, "record_not_found", "Không tìm thấy dữ liệu.");
    return json(itemId ? { record: rows[0] } : { records: rows });
  }

  if (method === "POST" && !itemId) {
    if (definition.allowCreate === false) {
      throw new ApiError(405, "create_not_allowed", "Tài nguyên này được hệ thống khởi tạo cố định.");
    }
    const payload = cleanPayload(await readJson(context.request), definition.fields, definition.required, definition);
    if (resourceName === "towers") {
      if (payload.rented_service_area_sqm === undefined) payload.rented_service_area_sqm = 0;
      if (payload.community_room_status === undefined) payload.community_room_status = "free";
      await enrichAndValidateTowerPayload(context, payload);
    }
    if (resourceName === "apartments" && payload.status === undefined) payload.status = "unknown";
    if (resourceName === "tasks" && payload.status === undefined) payload.status = "todo";
    if (resourceName === "tasks" && payload.priority === undefined) payload.priority = "medium";
    if (resourceName === "issues") {
      if (payload.status === undefined) payload.status = "open";
      if (payload.priority === undefined) payload.priority = "medium";
      if (payload.source === undefined) payload.source = "personal_observation";
    }
    const rows = await supabaseRest<Array<Record<string, unknown>>>(context.env, context.accessToken, definition.table, {
      method: "POST", headers: { prefer: "return=representation" },
      body: JSON.stringify({ workspace_id: context.workspaceId, ...payload }),
    });
    let record = rows[0] ?? null;
    if (record && resourceName === "apartments") {
      record = (await enrichApartments(context, [record]))[0];
    }
    if (record && resourceName === "tasks") {
      record = enrichTasksWithOverdue([record])[0];
    }
    return json({ record }, 201);
  }

  if ((method === "PATCH" || method === "PUT") && itemId) {
    validateId(itemId);
    const payload = cleanPayload(await readJson(context.request), definition.fields, [], definition, false);
    if (Object.keys(payload).length === 0) throw new ApiError(400, "empty_update", "Không có trường nào để cập nhật.");

    if (resourceName === "towers") {
      const existingRows = await supabaseRest<Array<Record<string, unknown>>>(context.env, context.accessToken, queryPath("towers", {
        workspace_id: `eq.${context.workspaceId}`, id: `eq.${itemId}`, deleted_at: "is.null", limit: "1",
      }));
      const existing = existingRows[0];
      if (!existing) throw new ApiError(404, "record_not_found", "Không tìm thấy tòa nhà.");
      await enrichAndValidateTowerPayload(context, payload, existing);
    }

    if (resourceName === "apartments" && (payload.status === "owner_occupied" || payload.status === "rented")) {
      const existingRows = await supabaseRest<Array<Record<string, unknown>>>(context.env, context.accessToken, queryPath("apartments", {
        workspace_id: `eq.${context.workspaceId}`, id: `eq.${itemId}`, deleted_at: "is.null", limit: "1",
      }));
      const existing = existingRows[0];
      if (!existing) throw new ApiError(404, "record_not_found", "Không tìm thấy căn hộ.");
      const mergedName = String(payload.contact_name !== undefined ? (payload.contact_name ?? "") : (existing.contact_name ?? "")).trim();
      const mergedPhone = String(payload.contact_phone !== undefined ? (payload.contact_phone ?? "") : (existing.contact_phone ?? "")).trim();
      if (!mergedName || !mergedPhone) {
        throw new ApiError(422, "contact_required", "Căn hộ đang có người ở cần có tên và số điện thoại liên hệ.");
      }
    }

    if (resourceName === "issues" && (payload.status === "resolved" || payload.status === "closed") && payload.resolved_at === undefined) {
      payload.resolved_at = new Date().toISOString();
    }

    let updated = await updateRow(context, definition.table, itemId, payload);
    if (resourceName === "apartments") {
      updated = (await enrichApartments(context, [updated]))[0];
    }
    if (resourceName === "tasks") {
      updated = enrichTasksWithOverdue([updated])[0];
    }
    return json({ record: updated });
  }

  if (method === "DELETE" && itemId) {
    if (definition.allowDelete === false) {
      throw new ApiError(405, "delete_not_allowed", "Không được phép xóa tài nguyên cố định này.");
    }
    validateId(itemId);
    const deletedAt = new Date().toISOString();
    const id = await softDeleteRow(context, definition.table, itemId, deletedAt);
    if (resourceName === "towers") {
      await Promise.all([
        supabaseRest(context.env, context.accessToken, queryPath("apartments", {
          workspace_id: `eq.${context.workspaceId}`, tower_id: `eq.${itemId}`, deleted_at: "is.null",
        }), { method: "PATCH", body: JSON.stringify({ deleted_at: deletedAt }) }),
        supabaseRest(context.env, context.accessToken, queryPath("floors", {
          workspace_id: `eq.${context.workspaceId}`, tower_id: `eq.${itemId}`, deleted_at: "is.null",
        }), { method: "PATCH", body: JSON.stringify({ deleted_at: deletedAt }) }),
        supabaseRest(context.env, context.accessToken, queryPath("apartment_stacks", {
          workspace_id: `eq.${context.workspaceId}`, tower_id: `eq.${itemId}`, deleted_at: "is.null",
        }), { method: "PATCH", body: JSON.stringify({ deleted_at: deletedAt }) }),
      ]);
    }
    return json({ deleted: true, id });
  }

  throw new ApiError(405, "method_not_allowed", "Phương thức này chưa được hỗ trợ cho tài nguyên.");
}
