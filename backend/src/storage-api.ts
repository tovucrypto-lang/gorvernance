import { ApiError, json, readJson } from "./errors";
import { requireAdmin, requirePermission } from "./authorization";
import { queryPath, supabaseAdminRpc, supabaseRest, supabaseServiceRest } from "./supabase";
import type { AuthenticatedUser, Env, R2BucketLike, R2ObjectLike } from "./types";

type StorageContext = {
  request: Request;
  url: URL;
  env: Env;
  accessToken: string;
  user: AuthenticatedUser;
  workspaceId: string;
};

type BackupJob = {
  id: string;
  workspace_id: string;
  initiated_by: string;
  status: "running" | "completed" | "failed";
  object_key?: string | null;
  checksum_sha256?: string | null;
  size_bytes?: number | null;
  schema_version?: number | null;
  error_code?: string | null;
  created_at: string;
  completed_at?: string | null;
};

type StoredAttachment = {
  id: string;
  object_key: string;
  file_name: string;
  content_type: string;
  size_bytes: number;
  checksum_sha256: string;
  deleted_at?: string | null;
};

const maxAttachmentBytes = 10 * 1024 * 1024;
const maxSnapshotBytes = 50 * 1024 * 1024;
const allowedContentTypes = new Set(["image/jpeg", "image/png", "image/webp", "application/pdf"]);
const relatedEntityTables: Record<string, string> = {
  task: "tasks",
  issue: "issues",
  apartment: "apartments",
  asset: "assets",
  maintenance: "maintenance_records",
  inspection: "inspections",
  draft: "quick_capture_drafts",
  transaction: "fund_transactions",
  maintenance_spending: "maintenance_spending",
};
const metadataFields = "id,workspace_id,initiated_by,status,checksum_sha256,size_bytes,schema_version,error_code,created_at,completed_at";

async function sha256Hex(data: ArrayBuffer | Uint8Array): Promise<string> {
  const bytes = data instanceof Uint8Array ? data : new Uint8Array(data);
  const copy = new Uint8Array(bytes.byteLength);
  copy.set(bytes);
  const digest = await crypto.subtle.digest("SHA-256", copy.buffer);
  return Array.from(new Uint8Array(digest), (value) => value.toString(16).padStart(2, "0")).join("");
}

function objectBytes(object: R2ObjectLike, maxBytes = maxSnapshotBytes): Promise<Uint8Array> {
  if (object.size > maxBytes) throw new ApiError(413, "object_too_large", "Tệp lưu trữ vượt quá giới hạn xử lý.");
  return object.arrayBuffer().then((buffer) => new Uint8Array(buffer));
}

async function readLimitedBody(request: Request, maxBytes: number): Promise<Uint8Array> {
  const contentLength = Number(request.headers.get("content-length") ?? 0);
  if (contentLength > maxBytes) throw new ApiError(413, "file_too_large", "Tệp đính kèm tối đa 10 MB.");
  if (!request.body) throw new ApiError(400, "empty_file", "Tệp tải lên đang trống.");
  const reader = request.body.getReader();
  const chunks: Uint8Array[] = [];
  let total = 0;
  while (true) {
    const { done, value } = await reader.read();
    if (done) break;
    total += value.byteLength;
    if (total > maxBytes) {
      await reader.cancel();
      throw new ApiError(413, "file_too_large", "Tệp đính kèm tối đa 10 MB.");
    }
    chunks.push(value);
  }
  if (total === 0) throw new ApiError(400, "empty_file", "Tệp tải lên đang trống.");
  const bytes = new Uint8Array(total);
  let offset = 0;
  for (const chunk of chunks) { bytes.set(chunk, offset); offset += chunk.byteLength; }
  return bytes;
}

function safeFileName(input: string | null): string {
  const value = (input ?? "").split(/[\\/]/).at(-1)?.replace(/[\u0000-\u001f\u007f]/g, "").trim() ?? "";
  if (!value || value.length > 240) throw new ApiError(400, "invalid_file_name", "Tên tệp phải dài từ 1 đến 240 ký tự.");
  return value;
}

function decodeFileNameHeader(input: string | null): string | null {
  if (input === null) return null;
  try { return decodeURIComponent(input); } catch { return input; }
}

function attachmentKey(workspaceId: string, attachmentId: string): string {
  return `workspace/${workspaceId}/attachments/${attachmentId}`;
}

function isWorkspaceAttachmentKey(key: string, workspaceId: string): boolean {
  return key.startsWith(`workspace/${workspaceId}/attachments/`);
}

function requireAttachmentsBucket(env: Env): R2BucketLike {
  if (!env.ATTACHMENTS) {
    throw new ApiError(503, "storage_not_configured", "Lưu trữ tệp đính kèm R2 chưa được kích hoạt.");
  }
  return env.ATTACHMENTS;
}

function requireBackupsBucket(env: Env): R2BucketLike {
  if (!env.BACKUPS) {
    throw new ApiError(503, "backup_storage_not_configured", "Lưu trữ sao lưu R2 chưa được kích hoạt.");
  }
  return env.BACKUPS;
}

async function markBackupFailed(env: Env, jobId: string, workspaceId: string, errorCode: string) {
  await supabaseServiceRest(env, queryPath("backup_jobs", { id: `eq.${jobId}`, workspace_id: `eq.${workspaceId}` }), {
    method: "PATCH", headers: { prefer: "return=minimal" },
    body: JSON.stringify({ status: "failed", error_code: errorCode, completed_at: new Date().toISOString() }),
  });
}

async function performBackup(env: Env, workspaceId: string, actorId: string): Promise<BackupJob> {
  const backupsBucket = requireBackupsBucket(env);
  const created = await supabaseServiceRest<BackupJob[]>(env, "backup_jobs", {
    method: "POST", headers: { prefer: "return=representation" },
    body: JSON.stringify({ workspace_id: workspaceId, initiated_by: actorId, status: "running" }),
  });
  const job = created[0];
  if (!job?.id) throw new ApiError(502, "backup_job_create_failed", "Không thể khởi tạo tác vụ sao lưu.");
  const prefix = `workspace/${workspaceId}/backups/${job.id}`;
  const writtenKeys: string[] = [];
  try {
    const snapshot = await supabaseAdminRpc<Record<string, unknown>>(env, "workspace_snapshot", {
      p_workspace_id: workspaceId,
      p_actor_id: actorId,
    });
    const schemaVersion = Number(snapshot.schemaVersion ?? 0);
    if (snapshot.workspaceId !== workspaceId || (schemaVersion !== 1 && schemaVersion !== 2) || !snapshot.tables || typeof snapshot.tables !== "object") {
      throw new ApiError(500, "backup_snapshot_invalid", "Backend tạo ra bản sao lưu không hợp lệ.");
    }
    const tables = snapshot.tables as Record<string, unknown>;
    const attachments = (Array.isArray(tables.attachments) ? tables.attachments : []) as StoredAttachment[];
    const activeAttachments = attachments.filter((item) => item.deleted_at == null);
    const manifest: Array<{ id: string; key: string; checksumSha256: string; sizeBytes: number }> = [];
    let sizeBytes = 0;
    for (const attachment of activeAttachments) {
      if (!attachment.id || !attachment.object_key || !isWorkspaceAttachmentKey(attachment.object_key, workspaceId)) {
        throw new ApiError(500, "backup_attachment_scope_invalid", "Bản sao lưu gặp tệp ngoài phạm vi workspace.");
      }
      const attachmentsBucket = requireAttachmentsBucket(env);
      const source = await attachmentsBucket.get(attachment.object_key);
      if (!source) throw new ApiError(500, "attachment_object_missing", "Thiếu tệp đính kèm trong bộ lưu trữ.");
      const bytes = await objectBytes(source, maxAttachmentBytes);
      if (await sha256Hex(bytes) !== attachment.checksum_sha256) throw new ApiError(500, "backup_attachment_checksum_invalid", "Checksum của tệp đính kèm không khớp.");
      const backupKey = `${prefix}/attachments/${attachment.id}`;
      await backupsBucket.put(backupKey, bytes, { httpMetadata: { contentType: attachment.content_type } });
      writtenKeys.push(backupKey);
      sizeBytes += bytes.byteLength;
      manifest.push({ id: attachment.id, key: backupKey, checksumSha256: attachment.checksum_sha256, sizeBytes: bytes.byteLength });
    }
    tables.attachments = activeAttachments;
    snapshot.attachmentManifest = manifest;
    const snapshotBytes = new TextEncoder().encode(JSON.stringify(snapshot));
    if (snapshotBytes.byteLength + sizeBytes > maxSnapshotBytes) throw new ApiError(413, "backup_size_limit", "Bản sao lưu vượt giới hạn 50 MB của cấu hình hiện tại.");
    const snapshotKey = `${prefix}/snapshot.json`;
    const snapshotChecksum = await sha256Hex(snapshotBytes);
    await backupsBucket.put(snapshotKey, snapshotBytes, { httpMetadata: { contentType: "application/json; charset=utf-8" } });
    writtenKeys.push(snapshotKey);
    sizeBytes += snapshotBytes.byteLength;
    const updated = await supabaseServiceRest<BackupJob[]>(env, queryPath("backup_jobs", {
      id: `eq.${job.id}`, workspace_id: `eq.${workspaceId}`, status: "eq.running",
    }), {
      method: "PATCH", headers: { prefer: "return=representation" },
      body: JSON.stringify({
        status: "completed",
        object_key: snapshotKey,
        checksum_sha256: snapshotChecksum,
        size_bytes: sizeBytes,
        schema_version: schemaVersion,
        completed_at: new Date().toISOString(),
        error_code: null,
      }),
    });
    if (!updated[0]) throw new ApiError(502, "backup_job_finalize_failed", "Không thể xác nhận tác vụ sao lưu.");
    return updated[0];
  } catch (error) {
    await Promise.all(writtenKeys.map((key) => backupsBucket.delete(key)));
    const errorCode = error instanceof ApiError ? error.code : "backup_failed";
    await markBackupFailed(env, job.id, workspaceId, errorCode);
    throw error;
  }
}

async function listBackupObjects(backupsBucket: R2BucketLike, prefix: string): Promise<string[]> {
  const keys: string[] = [];
  let cursor: string | undefined;
  do {
    const page = await backupsBucket.list({ prefix, cursor, limit: 1000 });
    keys.push(...page.objects.map((item) => item.key));
    cursor = page.truncated ? page.cursor : undefined;
  } while (cursor);
  return keys;
}

async function cleanupBackupRetention(env: Env, workspaceId: string) {
  const backupsBucket = env.BACKUPS;
  if (!backupsBucket) return;
  const days = Math.max(1, Math.min(365, Number(env.BACKUP_RETENTION_DAYS ?? "30") || 30));
  const before = new Date(Date.now() - days * 24 * 60 * 60 * 1000).toISOString();
  const expired = await supabaseServiceRest<Array<Pick<BackupJob, "id" | "object_key">>>(env, queryPath("backup_jobs", {
    workspace_id: `eq.${workspaceId}`, status: "eq.completed", created_at: `lt.${before}`,
  }, "id,object_key"));
  for (const job of expired) {
    if (job.object_key) await backupsBucket.delete(job.object_key);
    const prefix = `workspace/${workspaceId}/backups/${job.id}/attachments/`;
    const keys = await listBackupObjects(backupsBucket, prefix);
    if (keys.length) await backupsBucket.delete(keys);
    await supabaseServiceRest(env, queryPath("backup_jobs", { workspace_id: `eq.${workspaceId}`, id: `eq.${job.id}` }), { method: "DELETE" });
  }
}

async function uploadAttachment(context: StorageContext): Promise<Response> {
  await requirePermission(context.env, context.accessToken, context.user, context.workspaceId, "attachments", "create");
  const attachmentsBucket = requireAttachmentsBucket(context.env);
  const fileName = safeFileName(decodeFileNameHeader(context.request.headers.get("x-file-name")));
  const contentType = context.request.headers.get("content-type")?.split(";")[0].trim().toLowerCase() ?? "";
  if (!allowedContentTypes.has(contentType)) throw new ApiError(415, "file_type_not_allowed", "Chỉ hỗ trợ ảnh JPEG/PNG/WebP và PDF.");
  const relatedEntityType = context.request.headers.get("x-related-entity-type")?.trim().toLowerCase() ?? "";
  const relatedEntityId = context.request.headers.get("x-related-entity-id")?.trim() ?? "";
  if (Boolean(relatedEntityType) !== Boolean(relatedEntityId)) throw new ApiError(400, "invalid_attachment_relation", "Loại và mã bản ghi liên kết phải được gửi cùng nhau.");
  if (relatedEntityType) {
    const table = relatedEntityTables[relatedEntityType];
    if (!table || !/^[0-9a-f-]{36}$/i.test(relatedEntityId)) throw new ApiError(400, "invalid_attachment_relation", "Bản ghi liên kết không được hỗ trợ.");
    const related = await supabaseRest<Array<{ id: string }>>(context.env, context.accessToken, queryPath(table, {
      id: `eq.${relatedEntityId}`, workspace_id: `eq.${context.workspaceId}`, deleted_at: "is.null", limit: "1",
    }, "id"));
    if (!related[0]) throw new ApiError(404, "attachment_relation_not_found", "Không tìm thấy bản ghi trong workspace hiện tại.");
  }
  const bytes = await readLimitedBody(context.request, maxAttachmentBytes);
  const id = crypto.randomUUID();
  const key = attachmentKey(context.workspaceId, id);
  const checksum = await sha256Hex(bytes);
  await attachmentsBucket.put(key, bytes, { httpMetadata: { contentType } });
  try {
    const rows = await supabaseRest<Array<Record<string, unknown>>>(context.env, context.accessToken, "attachments", {
      method: "POST", headers: { prefer: "return=representation" },
      body: JSON.stringify({
        id,
        workspace_id: context.workspaceId,
        object_key: key,
        file_name: fileName,
        content_type: contentType,
        size_bytes: bytes.byteLength,
        checksum_sha256: checksum,
        related_entity_type: relatedEntityType || null,
        related_entity_id: relatedEntityId || null,
      }),
    });
    const saved = rows[0];
    if (!saved) throw new ApiError(502, "attachment_metadata_failed", "Không thể lưu thông tin tệp.");
    const { object_key: _objectKey, ...publicMetadata } = saved;
    return json({ attachment: publicMetadata }, 201);
  } catch (error) {
    await attachmentsBucket.delete(key);
    throw error;
  }
}

async function downloadAttachment(context: StorageContext, attachmentId: string): Promise<Response> {
  await requirePermission(context.env, context.accessToken, context.user, context.workspaceId, "attachments", "view");
  const attachmentsBucket = requireAttachmentsBucket(context.env);
  const rows = await supabaseRest<StoredAttachment[]>(context.env, context.accessToken, queryPath("attachments", {
    id: `eq.${attachmentId}`, workspace_id: `eq.${context.workspaceId}`, deleted_at: "is.null", limit: "1",
  }, "id,object_key,file_name,content_type,size_bytes,checksum_sha256"));
  const metadata = rows[0];
  if (!metadata || !isWorkspaceAttachmentKey(metadata.object_key, context.workspaceId)) throw new ApiError(404, "attachment_not_found", "Không tìm thấy tệp đính kèm.");
  const object = await attachmentsBucket.get(metadata.object_key);
  if (!object) throw new ApiError(404, "attachment_object_missing", "Tệp không còn trong bộ lưu trữ.");
  const body = object.body ?? new Blob([await object.arrayBuffer()]).stream();
  const headers = new Headers({
    "content-type": metadata.content_type,
    "content-length": String(metadata.size_bytes),
    "cache-control": "private, no-store",
    "content-disposition": `attachment; filename*=UTF-8''${encodeURIComponent(metadata.file_name)}`,
    "x-content-type-options": "nosniff",
  });
  return new Response(body, { headers });
}

async function deleteAttachment(context: StorageContext, attachmentId: string): Promise<Response> {
  await requirePermission(context.env, context.accessToken, context.user, context.workspaceId, "attachments", "delete");
  const version = context.request.headers.get("if-match")?.replace(/^"|"$/g, "");
  if (!version || Number.isNaN(Date.parse(version))) {
    throw new ApiError(428, "version_required", "Cần gửi If-Match với phiên bản updated_at hiện tại.");
  }
  const rows = await supabaseRest<Array<{ id: string }>>(context.env, context.accessToken, queryPath("attachments", {
    workspace_id: `eq.${context.workspaceId}`,
    id: `eq.${attachmentId}`,
    deleted_at: "is.null",
    updated_at: `eq.${version}`,
  }), {
    method: "PATCH",
    headers: { prefer: "return=representation" },
    body: JSON.stringify({ deleted_at: new Date().toISOString() }),
  });
  if (rows.length === 0) throw new ApiError(409, "stale_update", "Tệp đã thay đổi hoặc không còn tồn tại.");
  return json({ deleted: true, id: rows[0].id });
}

async function restoreBackup(context: StorageContext, backupId: string): Promise<Response> {
  await requireAdmin(context.env, context.accessToken, context.user, context.workspaceId);
  const backupsBucket = requireBackupsBucket(context.env);
  const body = await readJson<{ confirm?: boolean }>(context.request);
  if (body?.confirm !== true) throw new ApiError(400, "restore_confirmation_required", "Cần xác nhận khôi phục dữ liệu workspace.");
  const jobs = await supabaseServiceRest<BackupJob[]>(context.env, queryPath("backup_jobs", {
    id: `eq.${backupId}`, workspace_id: `eq.${context.workspaceId}`, status: "eq.completed", limit: "1",
  }));
  const job = jobs[0];
  if (!job?.object_key || !job.checksum_sha256) throw new ApiError(404, "backup_not_found", "Không tìm thấy bản sao lưu hoàn tất.");
  const object = await backupsBucket.get(job.object_key);
  if (!object) throw new ApiError(404, "backup_object_missing", "Tệp sao lưu không còn trong bộ lưu trữ.");
  const snapshotBytes = await objectBytes(object);
  if (await sha256Hex(snapshotBytes) !== job.checksum_sha256) throw new ApiError(422, "backup_checksum_invalid", "Checksum của bản sao lưu không hợp lệ.");
  let snapshot: Record<string, unknown>;
  try { snapshot = JSON.parse(new TextDecoder().decode(snapshotBytes)) as Record<string, unknown>; }
  catch { throw new ApiError(422, "backup_json_invalid", "Nội dung bản sao lưu không hợp lệ."); }
  const ver = Number(snapshot.schemaVersion ?? 0);
  if (snapshot.workspaceId !== context.workspaceId || ver !== job.schema_version || (ver !== 1 && ver !== 2)) {
    throw new ApiError(422, "backup_workspace_mismatch", "Bản sao lưu không thuộc workspace hiện tại hoặc không tương thích.");
  }
  const tables = snapshot.tables as Record<string, unknown> | undefined;
  const attachmentRows = Array.isArray(tables?.attachments) ? tables.attachments as Array<Record<string, unknown>> : [];
  const manifest = Array.isArray(snapshot.attachmentManifest) ? snapshot.attachmentManifest as Array<Record<string, unknown>> : [];
  const manifestById = new Map(manifest.map((item) => [String(item.id), item]));
  const newAttachmentKeys: string[] = [];
  const restoredAttachments: Array<Record<string, unknown>> = [];
  try {
    const previousAttachments = await supabaseServiceRest<Array<{ object_key: string }>>(context.env, queryPath("attachments", {
      workspace_id: `eq.${context.workspaceId}`,
    }, "object_key"));
    for (const metadata of attachmentRows) {
      const attachmentId = String(metadata.id ?? "");
      const item = manifestById.get(attachmentId);
      if (!item || typeof item.key !== "string" || typeof item.checksumSha256 !== "string") {
        throw new ApiError(422, "backup_attachment_manifest_invalid", "Bản sao lưu thiếu manifest của tệp đính kèm.");
      }
      const attachmentsBucket = requireAttachmentsBucket(context.env);
      const source = await backupsBucket.get(item.key);
      if (!source) throw new ApiError(422, "backup_attachment_missing", "Bản sao lưu thiếu một tệp đính kèm.");
      const bytes = await objectBytes(source, maxAttachmentBytes);
      if (await sha256Hex(bytes) !== item.checksumSha256) throw new ApiError(422, "backup_attachment_checksum_invalid", "Checksum của tệp đính kèm không hợp lệ.");
      const key = attachmentKey(context.workspaceId, crypto.randomUUID());
      await attachmentsBucket.put(key, bytes, { httpMetadata: { contentType: String(metadata.content_type ?? "application/octet-stream") } });
      newAttachmentKeys.push(key);
      restoredAttachments.push({ ...metadata, object_key: key, size_bytes: bytes.byteLength, deleted_at: null, deleted_by: null });
    }
    if (tables) tables.attachments = restoredAttachments;

    // Preserve a recoverable copy of the live workspace before replacing any rows.
    const preRestoreBackup = await performBackup(context.env, context.workspaceId, context.user.id);
    const restored = await supabaseAdminRpc<Record<string, unknown>>(context.env, "restore_workspace_snapshot", {
      p_workspace_id: context.workspaceId,
      p_actor_id: context.user.id,
      p_snapshot: snapshot,
    });
    try {
      await cleanupBackupRetention(context.env, context.workspaceId);
      const currentAttachments = await supabaseServiceRest<Array<{ object_key: string }>>(context.env, queryPath("attachments", {
        workspace_id: `eq.${context.workspaceId}`,
      }, "object_key"));
      const currentKeys = new Set(currentAttachments.map((item) => item.object_key));
      const orphanKeys = previousAttachments
        .map((item) => item.object_key)
        .filter((key) => isWorkspaceAttachmentKey(key, context.workspaceId) && !currentKeys.has(key));
      if (orphanKeys.length && context.env.ATTACHMENTS) await context.env.ATTACHMENTS.delete(orphanKeys);
    } catch {
      console.error("Restore cleanup deferred", { workspaceId: context.workspaceId });
    }
    return json({ restored: true, backupId, preRestoreBackupId: preRestoreBackup.id, result: restored });
  } catch (error) {
    if (context.env.ATTACHMENTS) {
      await Promise.all(newAttachmentKeys.map((key) => context.env.ATTACHMENTS!.delete(key)));
    }
    throw error;
  }
}

export async function handleStorageRoute(context: StorageContext): Promise<Response | null> {
  const urlPath = context.url.pathname.replace(/\/+$/, "") || "/";
  const attachmentContent = urlPath.match(/^\/v1\/workspaces\/([^/]+)\/attachments\/([0-9a-f-]{36})\/content$/i);
  if (attachmentContent && context.request.method.toUpperCase() === "GET") return downloadAttachment(context, attachmentContent[2]);

  const backupRestore = urlPath.match(/^\/v1\/workspaces\/([^/]+)\/backups\/([0-9a-f-]{36})\/restore$/i);
  if (backupRestore && context.request.method.toUpperCase() === "POST") return restoreBackup(context, backupRestore[2]);

  const backupDownload = urlPath.match(/^\/v1\/workspaces\/([^/]+)\/backups\/([0-9a-f-]{36})\/download$/i);
  if (backupDownload && context.request.method.toUpperCase() === "GET") {
    await requireAdmin(context.env, context.accessToken, context.user, context.workspaceId);
    const backupsBucket = requireBackupsBucket(context.env);
    const jobs = await supabaseServiceRest<BackupJob[]>(context.env, queryPath("backup_jobs", {
      id: `eq.${backupDownload[2]}`, workspace_id: `eq.${context.workspaceId}`, status: "eq.completed", limit: "1",
    }));
    const job = jobs[0];
    if (!job?.object_key) throw new ApiError(404, "backup_not_found", "Không tìm thấy bản sao lưu hoàn tất.");
    const object = await backupsBucket.get(job.object_key);
    if (!object) throw new ApiError(404, "backup_object_missing", "Tệp sao lưu không còn trong bộ lưu trữ.");
    return new Response(object.body ?? new Blob([await object.arrayBuffer()]).stream(), {
      headers: {
        "content-type": "application/json; charset=utf-8",
        "content-length": String(object.size),
        "content-disposition": `attachment; filename="workspace-${context.workspaceId}-backup.json"`,
        "cache-control": "private, no-store",
      },
    });
  }

  const route = urlPath.match(/^\/v1\/workspaces\/([^/]+)\/(attachments|backups)(?:\/([^/]+))?$/);
  if (!route) return null;
  const resource = route[2];
  const id = route[3];
  const method = context.request.method.toUpperCase();
  if (resource === "attachments") {
    if (method === "POST" && !id) return uploadAttachment(context);
    if (method === "DELETE" && id) {
      if (!/^[0-9a-f-]{36}$/i.test(id)) throw new ApiError(400, "invalid_id", "Mã tệp không hợp lệ.");
      return deleteAttachment(context, id);
    }
    if (method === "GET") {
      await requirePermission(context.env, context.accessToken, context.user, context.workspaceId, "attachments", "view");
      const filters: Record<string, string> = { workspace_id: `eq.${context.workspaceId}`, deleted_at: "is.null", order: "created_at.desc", limit: "100" };
      if (id) filters.id = `eq.${id}`;
      const relatedEntityType = context.url.searchParams.get("related_entity_type");
      const relatedEntityId = context.url.searchParams.get("related_entity_id");
      if (relatedEntityType && relatedEntityId) {
        if (!relatedEntityTables[relatedEntityType.toLowerCase()] || !/^[0-9a-f-]{36}$/i.test(relatedEntityId)) {
          throw new ApiError(400, "invalid_attachment_relation", "Tham số liên kết tệp không hợp lệ.");
        }
        filters.related_entity_type = `eq.${relatedEntityType.toLowerCase()}`;
        filters.related_entity_id = `eq.${relatedEntityId}`;
      }
      const rows = await supabaseRest<Array<Record<string, unknown>>>(context.env, context.accessToken, queryPath("attachments", filters,
        "id,workspace_id,file_name,content_type,size_bytes,checksum_sha256,related_entity_type,related_entity_id,created_by,created_at,updated_at"));
      if (id && !rows[0]) throw new ApiError(404, "attachment_not_found", "Không tìm thấy tệp đính kèm.");
      return json(id ? { attachment: rows[0] } : { attachments: rows });
    }
    throw new ApiError(405, "method_not_allowed", "Tệp đính kèm hỗ trợ đọc, tải lên, tải xuống và xóa mềm.");
  }

  await requireAdmin(context.env, context.accessToken, context.user, context.workspaceId);
  if (method === "POST" && !id) {
    const job = await performBackup(context.env, context.workspaceId, context.user.id);
    await cleanupBackupRetention(context.env, context.workspaceId);
    return json({ backup: { ...job, object_key: undefined } }, 201);
  }
  if (method === "GET" && !id) {
    const jobs = await supabaseServiceRest<BackupJob[]>(context.env, queryPath("backup_jobs", {
      workspace_id: `eq.${context.workspaceId}`, order: "created_at.desc", limit: "100",
    }, metadataFields));
    return json({ backups: jobs });
  }
  if (method === "GET" && id) {
    const jobs = await supabaseServiceRest<BackupJob[]>(context.env, queryPath("backup_jobs", {
      id: `eq.${id}`, workspace_id: `eq.${context.workspaceId}`, limit: "1",
    }, metadataFields));
    if (!jobs[0]) throw new ApiError(404, "backup_not_found", "Không tìm thấy bản sao lưu.");
    return json({ backup: jobs[0] });
  }
  throw new ApiError(405, "method_not_allowed", "Backups chỉ hỗ trợ tạo, xem lịch sử, tải xuống và khôi phục.");
}

export async function runScheduledBackups(env: Env): Promise<void> {
  if (!env.BACKUPS) return;
  const workspaces = await supabaseServiceRest<Array<{ id: string }>>(env, "workspaces?select=id");
  for (const workspace of workspaces) {
    const owners = await supabaseServiceRest<Array<{ user_id: string }>>(env, queryPath("workspace_members", {
      workspace_id: `eq.${workspace.id}`, role: "eq.owner", status: "eq.active", limit: "1",
    }, "user_id"));
    const ownerId = owners[0]?.user_id;
    if (!ownerId) continue;
    try {
      await performBackup(env, workspace.id, ownerId);
      await cleanupBackupRetention(env, workspace.id);
    } catch {
      console.error("Scheduled workspace backup failed", { workspaceId: workspace.id });
    }
  }
}
