import { ApiError, json, readJson } from "./errors";
import { requirePermission } from "./authorization";
import { queryPath, supabaseRest } from "./supabase";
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
};

const resources: Record<string, Resource> = {
  towers: {
    table: "towers", module: "building",
    fields: ["code", "total_floors", "apartment_floors", "basement_floors", "residential_area_sqm", "service_area_sqm", "community_area_sqm", "notes"],
    required: ["code", "total_floors"], integers: ["total_floors", "apartment_floors", "basement_floors"],
    numbers: ["residential_area_sqm", "service_area_sqm", "community_area_sqm"],
  },
  floors: {
    table: "floors", module: "building", fields: ["tower_id", "floor_number", "floor_label", "notes"], required: ["tower_id", "floor_number"], integers: ["floor_number"],
  },
  stacks: {
    table: "apartment_stacks", module: "building", fields: ["tower_id", "stack_number", "apartment_type", "area_sqm", "layout_object_key", "notes"],
    required: ["tower_id", "stack_number"], integers: ["stack_number"], numbers: ["area_sqm"],
  },
  apartments: {
    table: "apartments", module: "building",
    fields: ["tower_id", "floor_id", "stack_id", "apartment_number", "status", "apartment_type_override", "area_sqm_override", "contact_name", "contact_phone", "contact_email", "contact_notes", "handover_date", "notes"],
    required: ["tower_id", "floor_id", "apartment_number"], integers: ["apartment_number"], numbers: ["area_sqm_override"],
    enums: { status: ["not_handed_over", "owner_occupied", "rented", "vacant", "unknown"] },
  },
  "board-members": {
    table: "management_board_members", module: "building",
    fields: ["full_name", "position", "phone", "email", "apartment_id", "start_date", "end_date", "active", "notes"],
    required: ["full_name", "position"], booleans: ["active"],
  },
  funds: {
    table: "funds", module: "finance", fields: ["opening_balance", "opening_balance_date", "notes"], required: [], integers: ["opening_balance"],
  },
  "maintenance-limits": {
    table: "maintenance_limits", module: "finance", fields: ["year", "annual_limit", "source_notes"], required: ["year", "annual_limit"], integers: ["year", "annual_limit"],
  },
  "maintenance-spending": {
    table: "maintenance_spending", module: "finance",
    fields: ["title", "purpose", "amount", "spending_date", "category", "vendor", "tower_id", "system_id", "asset_id", "status", "notes"], required: ["title", "amount", "spending_date"], integers: ["amount"],
    enums: { status: ["planned", "spent"] },
  },
  transactions: {
    table: "fund_transactions", module: "finance",
    fields: ["fund_id", "transaction_type", "amount", "transaction_date", "source_or_purpose", "category", "description", "notes"],
    required: ["fund_id", "transaction_type", "amount", "transaction_date", "source_or_purpose"], integers: ["amount"],
    enums: { transaction_type: ["income", "expense"] },
  },
  tasks: {
    table: "tasks", module: "tasks",
    fields: ["title", "description", "category", "priority", "status", "start_date", "due_date", "completed_at", "assigned_to", "related_apartment_id", "notes"],
    required: ["title"], enums: { priority: ["low", "medium", "high"], status: ["todo", "in_progress", "waiting", "completed", "cancelled"] },
  },
  systems: {
    table: "technical_systems", module: "operations", fields: ["name", "category", "location", "status", "notes"], required: ["name", "category"],
    enums: { status: ["active", "inactive", "under_maintenance"] },
  },
  assets: {
    table: "assets", module: "operations", fields: ["system_id", "name", "asset_code", "location", "purchase_date", "warranty_until", "status", "notes"], required: ["name"],
    enums: { status: ["active", "inactive", "under_maintenance", "disposed"] },
  },
  issues: {
    table: "issues", module: "operations", fields: ["title", "description", "priority", "status", "system_id", "asset_id", "apartment_id", "reported_at", "resolved_at"], required: ["title"],
    enums: { priority: ["low", "medium", "high"], status: ["open", "in_progress", "waiting", "resolved", "closed"] },
  },
  maintenance: {
    table: "maintenance_records", module: "operations", fields: ["asset_id", "system_id", "issue_id", "title", "scheduled_at", "completed_at", "vendor", "cost", "status", "notes"], required: ["title"], integers: ["cost"],
    enums: { status: ["planned", "in_progress", "completed", "cancelled"] },
  },
};

const profileFields = ["name", "address", "total_floors", "basement_floors", "operator_company", "hotline", "website", "notes"] as const;
const readOnlyFields = new Set(["id", "workspace_id", "created_by", "updated_by", "created_at", "updated_at", "deleted_at", "deleted_by"]);

function validateId(id: string): void {
  if (!/^[0-9a-f-]{36}$/i.test(id)) throw new ApiError(400, "invalid_id", "Mã dữ liệu không hợp lệ.");
}

function isIsoDate(value: string): boolean {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(value)) return false;
  const parsed = new Date(`${value}T00:00:00.000Z`);
  return !Number.isNaN(parsed.getTime()) && parsed.toISOString().slice(0, 10) === value;
}

function cleanPayload(body: unknown, fields: readonly string[], required: readonly string[], definition?: Resource, validateApartmentContact = true): Record<string, unknown> {
  if (!body || typeof body !== "object" || Array.isArray(body)) throw new ApiError(400, "invalid_body", "Nội dung yêu cầu phải là một đối tượng JSON.");
  const input = body as Record<string, unknown>;
  const allowed = new Set(fields);
  for (const key of Object.keys(input)) {
    if (readOnlyFields.has(key) || !allowed.has(key)) throw new ApiError(400, "unknown_field", `Trường dữ liệu không được phép: ${key}.`);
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
    if (definition?.booleans?.includes(key) && typeof value !== "boolean") throw new ApiError(422, "invalid_boolean", `${key} phải là true hoặc false.`);
    if (definition?.enums?.[key] && (typeof value !== "string" || !definition.enums[key].includes(value))) {
      throw new ApiError(422, "invalid_value", `${key} không thuộc tập giá trị được hỗ trợ.`);
    }
    if (!definition?.integers?.includes(key) && !definition?.numbers?.includes(key) && !definition?.booleans?.includes(key) && typeof value !== "string") {
      throw new ApiError(422, "invalid_value", `${key} có kiểu dữ liệu không hợp lệ.`);
    }
    payload[key] = typeof value === "string" ? value.trim() : value;
  }
  for (const key of required) {
    if (payload[key] === undefined || payload[key] === null || payload[key] === "") {
      throw new ApiError(422, "required_field", `Thiếu trường bắt buộc: ${key}.`);
    }
  }
  if ("title" in payload && typeof payload.title === "string" && payload.title.length > 180) throw new ApiError(422, "invalid_title", "Tiêu đề tối đa 180 ký tự.");
  if ("code" in payload && typeof payload.code === "string" && !/^[A-Za-z0-9-]{1,10}$/.test(payload.code)) throw new ApiError(422, "invalid_tower_code", "Mã tháp chỉ gồm 1–10 chữ cái, số hoặc dấu gạch ngang.");
  if (validateApartmentContact && (payload.status === "owner_occupied" || payload.status === "rented")) {
    if (!String(payload.contact_name ?? "").trim() || !String(payload.contact_phone ?? "").trim()) {
      throw new ApiError(422, "contact_required", "Căn hộ đang có người ở cần có tên và số điện thoại liên hệ.");
    }
  }
  return payload;
}

function filtersFor(resource: string, search: URLSearchParams): Record<string, string> {
  const filters: Record<string, string> = { deleted_at: "is.null" };
  const mapping: Record<string, string[]> = {
    towers: [], floors: ["tower_id"], stacks: ["tower_id"], apartments: ["tower_id", "floor_id", "stack_id", "status"],
    "board-members": ["active"], funds: ["kind"], "maintenance-limits": ["year"], "maintenance-spending": ["status"],
    transactions: ["fund_id", "transaction_type"], tasks: ["status", "priority", "assigned_to"], systems: ["status"],
    assets: ["system_id", "status"], issues: ["status", "priority", "asset_id", "system_id"], maintenance: ["status", "asset_id", "system_id"],
  };
  for (const key of mapping[resource] ?? []) {
    const value = search.get(key);
    if (value) filters[key] = `eq.${value}`;
  }
  if (resource === "apartments" && search.get("q")) filters.apartment_code = `ilike.*${search.get("q")!.replace(/[%,]/g, "") }*`;
  const requestedLimit = Number(search.get("limit") ?? "100");
  filters.limit = String(Number.isInteger(requestedLimit) ? Math.max(1, Math.min(200, requestedLimit)) : 100);
  if (search.get("offset")) {
    const offset = Number(search.get("offset"));
    if (Number.isInteger(offset) && offset >= 0) filters.offset = String(offset);
  }
  if (resource === "tasks") filters.order = "due_date.asc.nullslast,created_at.desc";
  else filters.order = "created_at.desc";
  return filters;
}

async function requireDomainPermission(context: DomainContext, module: string, action: PermissionAction) {
  return requirePermission(context.env, context.accessToken, context.user, context.workspaceId, module, action);
}

async function updateRow(context: DomainContext, table: string, id: string, payload: Record<string, unknown>): Promise<Record<string, unknown>> {
  const version = context.request.headers.get("if-match")?.replace(/^"|"$/g, "");
  if (!version || Number.isNaN(Date.parse(version))) throw new ApiError(428, "version_required", "Cần gửi If-Match với phiên bản updated_at hiện tại.");
  const rows = await supabaseRest<Array<Record<string, unknown>>>(context.env, context.accessToken, queryPath(table, {
    workspace_id: `eq.${context.workspaceId}`, id: `eq.${id}`, deleted_at: "is.null", updated_at: `eq.${version}`,
  }), {
    method: "PATCH", headers: { prefer: "return=representation" }, body: JSON.stringify(payload),
  });
  if (rows.length === 0) throw new ApiError(409, "stale_update", "Bản ghi đã thay đổi. Tải lại trước khi lưu.");
  return rows[0];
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

async function handleQuickCapture(context: DomainContext): Promise<Response> {
  const body = await readJson(context.request) as Record<string, unknown> | null;
  if (!body || typeof body.type !== "string" || !body.data || typeof body.data !== "object" || Array.isArray(body.data)) {
    throw new ApiError(400, "invalid_quick_capture", "Cần loại ghi nhanh và dữ liệu bản ghi.");
  }
  const definitionByType: Record<string, { resource: string; module: string }> = {
    task: { resource: "tasks", module: "tasks" },
    issue: { resource: "issues", module: "operations" },
    transaction: { resource: "transactions", module: "finance" },
  };
  const target = definitionByType[body.type];
  if (!target) throw new ApiError(422, "unsupported_quick_capture", "Ghi nhanh hỗ trợ công việc, sự cố và giao dịch tài chính.");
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

async function enrichApartments(context: DomainContext, apartments: Array<Record<string, unknown>>) {
  const stackIds = [...new Set(apartments.map((apartment) => apartment.stack_id).filter((id): id is string => typeof id === "string"))];
  if (stackIds.length === 0) return apartments;
  const stacks = await supabaseRest<Array<Record<string, unknown>>>(context.env, context.accessToken, queryPath("apartment_stacks", {
    workspace_id: `eq.${context.workspaceId}`, id: `in.(${stackIds.join(",")})`, deleted_at: "is.null",
  }));
  const byId = new Map(stacks.map((stack) => [stack.id, stack]));
  return apartments.map((apartment) => {
    const stack = byId.get(apartment.stack_id);
    return {
      ...apartment,
      effective_apartment_type: apartment.apartment_type_override ?? stack?.apartment_type ?? null,
      effective_area_sqm: apartment.area_sqm_override ?? stack?.area_sqm ?? null,
    };
  });
}

export async function handleDomainRoute(context: DomainContext): Promise<Response | null> {
  const method = context.request.method.toUpperCase();
  const suffix = context.url.pathname.match(/^\/v1\/workspaces\/[^/]+\/([^/]+)(?:\/([^/]+))?$/);
  if (!suffix) return null;
  const resourceName = suffix[1];
  const itemId = suffix[2];

  if (resourceName === "finance" && itemId === "summary" && method === "GET") return handleFinanceSummary(context);
  if (resourceName === "dashboard" && !itemId && method === "GET") return handleDashboardSummary(context);
  if (resourceName === "quick-captures" && !itemId && method === "POST") return handleQuickCapture(context);

  if (resourceName === "building") {
    await requireDomainPermission(context, "building", method === "GET" ? "view" : method === "POST" ? "create" : "update");
    if (method === "GET") {
      const rows = await supabaseRest<Array<Record<string, unknown>>>(context.env, context.accessToken, queryPath("building_profile", {
        workspace_id: `eq.${context.workspaceId}`, deleted_at: "is.null", limit: "1",
      }));
      return json({ building: rows[0] ?? null });
    }
    if (method === "PUT" || method === "PATCH") {
      const body = await readJson(context.request);
      const payload = cleanPayload(body, profileFields, method === "PUT" ? ["name"] : []);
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

  if (resourceName === "audit") {
    if (method !== "GET") throw new ApiError(405, "method_not_allowed", "Nhật ký chỉ hỗ trợ đọc.");
    const membership = await requireDomainPermission(context, "dashboard", "view");
    if (membership.role !== "owner" && membership.role !== "admin") throw new ApiError(403, "admin_required", "Nhật ký chỉ dành cho Owner/Admin.");
    const events = await supabaseRest<unknown[]>(context.env, context.accessToken, queryPath("audit_events", {
      workspace_id: `eq.${context.workspaceId}`, order: "created_at.desc", limit: "100",
    }));
    return json({ events });
  }

  const definition = resources[resourceName];
  if (!definition) return null;
  const action: PermissionAction = method === "GET" ? "view" : method === "POST" ? "create" : method === "DELETE" ? "delete" : "update";
  await requireDomainPermission(context, definition.module, action);
  if (method === "GET") {
    const filters = filtersFor(resourceName, context.url.searchParams);
    if (itemId) {
      validateId(itemId);
      filters.id = `eq.${itemId}`;
      filters.limit = "1";
    }
    let rows = await supabaseRest<Array<Record<string, unknown>>>(context.env, context.accessToken, queryPath(definition.table, filters));
    if (resourceName === "apartments") rows = await enrichApartments(context, rows);
    if (resourceName === "tasks") {
      const today = new Intl.DateTimeFormat("en-CA", { timeZone: "Asia/Ho_Chi_Minh", year: "numeric", month: "2-digit", day: "2-digit" }).format(new Date());
      rows = rows.map((task) => ({
        ...task,
        is_overdue: typeof task.due_date === "string" && task.due_date < today && !["completed", "cancelled"].includes(String(task.status)),
      }));
    }
    if (itemId && !rows[0]) throw new ApiError(404, "record_not_found", "Không tìm thấy dữ liệu.");
    return json(itemId ? { record: rows[0] } : { records: rows });
  }
  if (method === "POST" && !itemId) {
    const payload = cleanPayload(await readJson(context.request), definition.fields, definition.required, definition);
    if (resourceName === "apartments" && payload.status === undefined) payload.status = "unknown";
    if (resourceName === "tasks" && payload.status === undefined) payload.status = "todo";
    if (resourceName === "tasks" && payload.priority === undefined) payload.priority = "medium";
    const rows = await supabaseRest<Array<Record<string, unknown>>>(context.env, context.accessToken, definition.table, {
      method: "POST", headers: { prefer: "return=representation" },
      body: JSON.stringify({ workspace_id: context.workspaceId, ...payload }),
    });
    return json({ record: rows[0] ?? null }, 201);
  }
  if ((method === "PATCH" || method === "PUT") && itemId) {
    validateId(itemId);
    const payload = cleanPayload(await readJson(context.request), definition.fields, [], definition, false);
    if (Object.keys(payload).length === 0) throw new ApiError(400, "empty_update", "Không có trường nào để cập nhật.");
    return json({ record: await updateRow(context, definition.table, itemId, payload) });
  }
  if (method === "DELETE" && itemId) {
    validateId(itemId);
    const record = await updateRow(context, definition.table, itemId, { deleted_at: new Date().toISOString() });
    return json({ deleted: true, id: record.id });
  }
  throw new ApiError(405, "method_not_allowed", "Phương thức này chưa được hỗ trợ cho tài nguyên.");
}
