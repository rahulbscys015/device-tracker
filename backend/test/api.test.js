import { test, before, after } from "node:test";
import assert from "node:assert/strict";
import { spawn } from "node:child_process";
import { mkdtempSync, rmSync } from "node:fs";
import { tmpdir } from "node:os";
import path from "node:path";
import { fileURLToPath } from "node:url";

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const PORT = 3999;
const BASE = `http://127.0.0.1:${PORT}`;
let server;
let dbDir;

async function waitForHealth(timeoutMs = 15000) {
  const start = Date.now();
  while (Date.now() - start < timeoutMs) {
    try {
      const res = await fetch(`${BASE}/api/health`);
      if (res.ok) return;
    } catch {}
    await new Promise((r) => setTimeout(r, 200));
  }
  throw new Error("server did not become healthy");
}

before(async () => {
  dbDir = mkdtempSync(path.join(tmpdir(), "device-tracker-test-"));
  server = spawn(process.execPath, ["server.js"], {
    cwd: path.join(__dirname, ".."),
    env: { ...process.env, PORT: String(PORT), DB_PATH: path.join(dbDir, "db.json"), JWT_SECRET: "test-secret" },
    stdio: "ignore",
  });
  await waitForHealth();
});

after(() => {
  server?.kill("SIGKILL");
  if (dbDir) rmSync(dbDir, { recursive: true, force: true });
});

test("health endpoint", async () => {
  const res = await fetch(`${BASE}/api/health`);
  assert.equal(res.status, 200);
  assert.equal((await res.json()).ok, true);
});

test("login rejects bad credentials and accepts defaults", async () => {
  const bad = await fetch(`${BASE}/api/auth/login`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ email: "admin@example.com", password: "wrong" }),
  });
  assert.equal(bad.status, 401);

  const ok = await fetch(`${BASE}/api/auth/login`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ email: "admin@example.com", password: "changeme123" }),
  });
  assert.equal(ok.status, 200);
  assert.ok((await ok.json()).token);
});

test("full device lifecycle: register, heartbeat, command, ack", async () => {
  const login = await fetch(`${BASE}/api/auth/login`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ email: "admin@example.com", password: "changeme123" }),
  }).then((r) => r.json());

  const auth = { Authorization: `Bearer ${login.token}`, "Content-Type": "application/json" };

  const reg = await fetch(`${BASE}/api/devices/register`, {
    method: "POST",
    headers: auth,
    body: JSON.stringify({ name: "CI Phone", platform: "android" }),
  });
  assert.equal(reg.status, 201);
  const { device } = await reg.json();
  assert.ok(device.id && device.deviceToken);

  const hb = await fetch(`${BASE}/api/devices/${device.id}/heartbeat`, {
    method: "POST",
    headers: { "Content-Type": "application/json", "x-device-token": device.deviceToken },
    body: JSON.stringify({
      lat: 24.86,
      lng: 67.01,
      battery: 80,
      network: "wifi",
      signals: { wifiSsid: "TestNet", bluetoothPairedCount: 1 },
    }),
  });
  assert.equal(hb.status, 200);

  const list = await fetch(`${BASE}/api/devices`, { headers: auth }).then((r) => r.json());
  const saved = list.devices.find((d) => d.id === device.id);
  assert.ok(saved, "device should be listed");
  assert.equal(saved.lastLocation.lat, 24.86);
  assert.equal(saved.signals.wifiSsid, "TestNet");
  assert.equal(saved.deviceToken, undefined, "token must not leak to dashboard");

  const cmd = await fetch(`${BASE}/api/devices/${device.id}/commands`, {
    method: "POST",
    headers: auth,
    body: JSON.stringify({ type: "RING" }),
  });
  assert.equal(cmd.status, 201);

  const pending = await fetch(`${BASE}/api/devices/${device.id}/commands/pending`, {
    headers: { "x-device-token": device.deviceToken },
  }).then((r) => r.json());
  assert.equal(pending.commands.length, 1);
  assert.equal(pending.commands[0].type, "RING");

  const ack = await fetch(`${BASE}/api/devices/${device.id}/commands/${pending.commands[0].id}/ack`, {
    method: "POST",
    headers: { "Content-Type": "application/json", "x-device-token": device.deviceToken },
    body: JSON.stringify({ result: "rang" }),
  });
  assert.equal(ack.status, 200);

  const remaining = await fetch(`${BASE}/api/devices/${device.id}/commands/pending`, {
    headers: { "x-device-token": device.deviceToken },
  }).then((r) => r.json());
  assert.equal(remaining.commands.length, 0);
});

test("rejects unauthenticated and invalid command types", async () => {
  const unauth = await fetch(`${BASE}/api/devices`);
  assert.equal(unauth.status, 401);

  const login = await fetch(`${BASE}/api/auth/login`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ email: "admin@example.com", password: "changeme123" }),
  }).then((r) => r.json());

  const auth = { Authorization: `Bearer ${login.token}`, "Content-Type": "application/json" };
  const reg = await fetch(`${BASE}/api/devices/register`, {
    method: "POST",
    headers: auth,
    body: JSON.stringify({ name: "Bad Cmd", platform: "android" }),
  }).then((r) => r.json());

  const res = await fetch(`${BASE}/api/devices/${reg.device.id}/commands`, {
    method: "POST",
    headers: auth,
    body: JSON.stringify({ type: "DROP_DATABASE" }),
  });
  assert.equal(res.status, 400);
});
