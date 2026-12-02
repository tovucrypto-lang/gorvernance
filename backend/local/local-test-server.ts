import http from "node:http";
import path from "node:path";
import worker from "../src/index";
import { createLocalTestHarness } from "./local-engine";

const port = Number(process.env.PORT ?? "8787");
const host = process.env.HOST ?? "0.0.0.0";
const dataDir = process.env.LOCAL_DATA_DIR ?? path.resolve(process.cwd(), ".local-test-data");

const harness = createLocalTestHarness({ dataDir, seeded: true });

async function readBody(req: http.IncomingMessage): Promise<Uint8Array | undefined> {
  if (req.method === "GET" || req.method === "HEAD") return undefined;
  const chunks: Buffer[] = [];
  for await (const chunk of req) {
    chunks.push(Buffer.isBuffer(chunk) ? chunk : Buffer.from(chunk));
  }
  return chunks.length > 0 ? new Uint8Array(Buffer.concat(chunks)) : undefined;
}

const server = http.createServer(async (req, res) => {
  try {
    const reqUrl = `http://127.0.0.1:${port}${req.url ?? "/"}`;
    const headers = new Headers();
    for (const [k, v] of Object.entries(req.headers)) {
      if (typeof v === "string") headers.set(k, v);
      else if (Array.isArray(v)) headers.set(k, v.join(", "));
    }
    const body = await readBody(req);
    const webRequest = new Request(reqUrl, {
      method: req.method,
      headers,
      body: body ? Buffer.from(body) : undefined,
    });

    let response: Response;
    if (req.url?.startsWith("/auth/v1/")) {
      response = await harness.handleAuthHttp(webRequest);
    } else if (req.url === "/__local/reset" && req.method === "POST") {
      harness.resetToDemoSeed();
      response = new Response(JSON.stringify({ reset: true }), {
        status: 200,
        headers: { "content-type": "application/json; charset=utf-8" },
      });
    } else {
      response = await worker.fetch(webRequest, harness.env);
    }

    res.statusCode = response.status;
    response.headers.forEach((value, name) => res.setHeader(name, value));
    const buf = Buffer.from(await response.arrayBuffer());
    console.log(`[${new Date().toISOString().slice(11, 19)}] ${req.method} ${req.url} -> ${response.status}`);
    res.end(buf);
  } catch (err) {
    res.statusCode = 500;
    res.setHeader("content-type", "application/json; charset=utf-8");
    res.end(JSON.stringify({ error: { code: "local_server_error", message: String(err) } }));
  }
});

server.listen(port, host, () => {
  console.log(`Building Governance Local Test Server listening at http://${host}:${port}`);
  console.log(`Data dir: ${dataDir}`);
  console.log("Seeded test accounts (password: Test@123456):");
  console.log("  - owner@bqt.local    (role: owner)");
  console.log("  - admin@bqt.local    (role: admin)");
  console.log("  - editor@bqt.local   (role: editor)");
  console.log("  - viewer@bqt.local   (role: viewer)");
  console.log("  - outsider@bqt.local (not in workspace)");
});
