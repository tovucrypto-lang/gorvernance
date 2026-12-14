import fs from "node:fs";
import path from "node:path";
import { buildWorkspaceStateFromTemplate, type RealBuildingTemplate } from "../local/real-template";

function readArgValue(argv: string[], flag: string): string | undefined {
  const idx = argv.indexOf(flag);
  if (idx < 0) return undefined;
  return argv[idx + 1];
}

function main(): void {
  const argv = process.argv.slice(2);
  const inputPath = path.resolve(
    readArgValue(argv, "--input") ?? path.resolve(process.cwd(), "../templates/building-real-data.template.json"),
  );
  const csvArg = readArgValue(argv, "--apartments-csv");
  const outStatePath = readArgValue(argv, "--out-state");
  const outSnapshotPath = readArgValue(argv, "--out-snapshot");

  const rawJson = fs.readFileSync(inputPath, "utf8");
  const template = JSON.parse(rawJson) as RealBuildingTemplate;
  const csvContent = csvArg ? fs.readFileSync(path.resolve(csvArg), "utf8") : undefined;

  const { state, snapshot, summary } = buildWorkspaceStateFromTemplate(template, {
    baseDir: path.dirname(inputPath),
    csvContent,
  });

  if (outStatePath) {
    const resolved = path.resolve(outStatePath);
    fs.mkdirSync(path.dirname(resolved), { recursive: true });
    fs.writeFileSync(resolved, JSON.stringify(state, null, 2), "utf8");
  }
  if (outSnapshotPath) {
    const resolved = path.resolve(outSnapshotPath);
    fs.mkdirSync(path.dirname(resolved), { recursive: true });
    fs.writeFileSync(resolved, JSON.stringify(snapshot, null, 2), "utf8");
  }

  console.log(JSON.stringify({
    valid: true,
    input: inputPath,
    wroteState: outStatePath ? path.resolve(outStatePath) : null,
    wroteSnapshot: outSnapshotPath ? path.resolve(outSnapshotPath) : null,
    summary,
  }, null, 2));
}

main();
