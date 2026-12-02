export class ApiError extends Error {
  constructor(
    readonly status: number,
    readonly code: string,
    message: string,
  ) {
    super(message);
  }
}

export function json(data: unknown, status = 200, headers: HeadersInit = {}): Response {
  return new Response(JSON.stringify(data), {
    status,
    headers: { "content-type": "application/json; charset=utf-8", "cache-control": "no-store", ...headers },
  });
}

export async function readJson<T>(request: Request, maxBytes = 32 * 1024): Promise<T> {
  if (!request.headers.get("content-type")?.toLowerCase().startsWith("application/json")) {
    throw new ApiError(415, "json_required", "Yêu cầu phải có Content-Type application/json.");
  }
  const contentLength = Number(request.headers.get("content-length") ?? 0);
  if (contentLength > maxBytes) throw new ApiError(413, "request_too_large", "Nội dung yêu cầu vượt quá giới hạn.");
  const text = await request.text();
  if (new TextEncoder().encode(text).byteLength > maxBytes) {
    throw new ApiError(413, "request_too_large", "Nội dung yêu cầu vượt quá giới hạn.");
  }
  try {
    return JSON.parse(text) as T;
  } catch {
    throw new ApiError(400, "invalid_json", "Nội dung JSON không hợp lệ.");
  }
}

export function errorResponse(error: unknown, requestId: string): Response {
  if (error instanceof ApiError) {
    return json({ error: { code: error.code, message: error.message }, requestId }, error.status);
  }
  console.error("Unhandled API error", { requestId });
  return json({ error: { code: "internal_error", message: "Đã xảy ra lỗi máy chủ." }, requestId }, 500);
}

