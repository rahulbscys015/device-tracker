import express from "express";
import cors from "cors";
import jwt from "jsonwebtoken";
import { nanoid } from "nanoid";
import fs from "fs";
import path from "path";
import crypto from "crypto";
import { fileURLToPath } from "url";

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const DB_PATH = process.env.DB_PATH ? path.resolve(process.env.DB_PATH) : path.join(__dirname, "data", "db.json");
const PORT = Number(process.env.PORT || 3000);
const JWT_SECRET = process.env.JWT_SECRET || "dev-only-change-me-" + crypto.randomBytes(8).toString("hex");
const ADMIN_EMAIL = (process.env.ADMIN_EMAIL || "admin@example.com").toLowerCase();
const ADMIN_PASSWORD = process.env.ADMIN_PASSWORD || "changeme123";

const app = express();
app.use(cors());
app.use(express.json({ limit: "256kb" }));
app.use(express.static(path.join(__dirname, "public")));

function hashPassword(password, salt = crypto.randomBytes(16).toString("hex")) {
  const hash = crypto.scryptSync(password, salt, 64).toString("hex");
  return `${salt}:${hash}`;
}
function verifyPassword(password, stored) {
  if (!stored?.includes(":")) return password === stored; // legacy plain
  const [salt, hash] = stored.split(":");
  const check = crypto.scryptSync(password, salt, 64).toString("hex");
  return crypto.timingSafeEqual(Buffer.from(hash, "hex"), Buffer.from(check, "hex"));
}

function loadDb() {
  if (!fs.existsSync(DB_PATH)) {
    const initial = {
      users: [{ id: "u1", email: ADMIN_EMAIL, password: hashPassword(ADMIN_PASSWORD), createdAt: new Date().toISOString() }],
      devices: [],
      commands: [],
      locations: []
    };
    fs.mkdirSync(path.dirname(DB_PATH), { recursive: true });
    fs.writeFileSync(DB_PATH, JSON.stringify(initial, null, 2));
  }
  const db = JSON.parse(fs.readFileSync(DB_PATH, "utf8"));
  db.users ||= []; db.devices ||= []; db.commands ||= []; db.locations ||= [];
  // migrate plain admin password
  for (const u of db.users) if (u.password && !u.password.includes(":")) u.password = hashPassword(u.password);
  return db;
}
function saveDb(db) { fs.writeFileSync(DB_PATH, JSON.stringify(db, null, 2)); }

function auth(req, res, next) {
  const hdr = req.headers.authorization || "";
  const token = hdr.startsWith("Bearer ") ? hdr.slice(7) : null;
  if (!token) return res.status(401).json({ error: "Missing token" });
  try { req.user = jwt.verify(token, JWT_SECRET); next(); }
  catch { return res.status(401).json({ error: "Invalid token" }); }
}
function deviceAuth(req, res, next) {
  const token = req.headers["x-device-token"];
  if (!token) return res.status(401).json({ error: "Missing device token" });
  const db = loadDb();
  const device = db.devices.find((d) => d.id === req.params.id && d.deviceToken === token);
  if (!device) return res.status(401).json({ error: "Invalid device token" });
  req.db = db; req.device = device; next();
}

app.get("/api/health", (_req, res) => res.json({ ok: true, time: new Date().toISOString() }));

app.post("/api/auth/login", (req, res) => {
  const email = String(req.body?.email || "").toLowerCase().trim();
  const password = String(req.body?.password || "");
  const db = loadDb();
  const user = db.users.find((u) => u.email.toLowerCase() === email);
  if (!user || !verifyPassword(password, user.password)) return res.status(401).json({ error: "Invalid credentials" });
  saveDb(db);
  const token = jwt.sign({ sub: user.id, email: user.email }, JWT_SECRET, { expiresIn: "7d" });
  res.json({ token, user: { id: user.id, email: user.email } });
});

app.post("/api/devices/register", auth, (req, res) => {
  const name = String(req.body?.name || "").trim();
  const platform = String(req.body?.platform || "").trim().toLowerCase();
  const model = String(req.body?.model || "").trim();
  if (!name || !platform) return res.status(400).json({ error: "name and platform required" });
  const db = loadDb();
  const device = {
    id: nanoid(12), ownerId: req.user.sub, name, platform, model,
    deviceToken: nanoid(32), status: "active",
    lastSeen: null, lastLocation: null, battery: null, network: null,
    signals: {}, createdAt: new Date().toISOString(), updatedAt: new Date().toISOString()
  };
  db.devices.push(device); saveDb(db);
  res.status(201).json({ device });
});

app.get("/api/devices", auth, (req, res) => {
  const db = loadDb();
  const devices = db.devices.filter((d) => d.ownerId === req.user.sub).map(({ deviceToken, ...rest }) => rest);
  res.json({ devices });
});

app.get("/api/devices/:id", auth, (req, res) => {
  const db = loadDb();
  const device = db.devices.find((d) => d.id === req.params.id && d.ownerId === req.user.sub);
  if (!device) return res.status(404).json({ error: "Device not found" });
  const { deviceToken, ...safe } = device;
  const locations = db.locations.filter((l) => l.deviceId === device.id).slice(-50).reverse();
  const commands = db.commands.filter((c) => c.deviceId === device.id).slice(-20).reverse();
  res.json({ device: safe, locations, commands });
});

app.post("/api/devices/:id/heartbeat", deviceAuth, (req, res) => {
  const d = req.device;
  const now = new Date().toISOString();
  d.lastSeen = now; d.updatedAt = now;
  const b = req.body || {};
  if (b.battery !== undefined) d.battery = b.battery;
  if (b.network !== undefined) d.network = b.network;
  if (b.signals && typeof b.signals === "object") d.signals = { ...d.signals, ...b.signals, at: now };
  if (typeof b.lat === "number" && typeof b.lng === "number") {
    const loc = { id: nanoid(10), deviceId: d.id, lat: b.lat, lng: b.lng, accuracy: b.accuracy ?? null, at: now };
    d.lastLocation = { lat: loc.lat, lng: loc.lng, accuracy: loc.accuracy, at: now };
    req.db.locations.push(loc);
    if (req.db.locations.length > 5000) req.db.locations = req.db.locations.slice(-5000);
  }
  saveDb(req.db);
  res.json({ ok: true, lastSeen: now });
});

app.get("/api/devices/:id/commands/pending", deviceAuth, (req, res) => {
  const cmds = req.db.commands.filter((c) => c.deviceId === req.device.id && c.status === "pending");
  res.json({ commands: cmds });
});

app.post("/api/devices/:id/commands/:commandId/ack", deviceAuth, (req, res) => {
  const cmd = req.db.commands.find((c) => c.id === req.params.commandId && c.deviceId === req.device.id);
  if (!cmd) return res.status(404).json({ error: "Command not found" });
  cmd.status = "acknowledged"; cmd.ackAt = new Date().toISOString(); cmd.result = req.body?.result || null;
  saveDb(req.db);
  res.json({ ok: true });
});

app.post("/api/devices/:id/commands", auth, (req, res) => {
  const { type, payload } = req.body || {};
  const allowed = ["RING", "LOCK", "MESSAGE", "MARK_LOST", "LOCATE_NOW"];
  if (!allowed.includes(type)) return res.status(400).json({ error: "Invalid command type" });
  const db = loadDb();
  const device = db.devices.find((d) => d.id === req.params.id && d.ownerId === req.user.sub);
  if (!device) return res.status(404).json({ error: "Device not found" });
  const cmd = { id: nanoid(12), deviceId: device.id, type, payload: payload || {}, status: "pending", createdAt: new Date().toISOString(), ackAt: null, result: null };
  db.commands.push(cmd);
  if (type === "MARK_LOST") device.status = "lost";
  if (type === "LOCATE_NOW") cmd.payload = { ...cmd.payload, urgent: true };
  saveDb(db);
  res.status(201).json({ command: cmd });
});

app.delete("/api/devices/:id", auth, (req, res) => {
  const db = loadDb();
  const before = db.devices.length;
  db.devices = db.devices.filter((d) => !(d.id === req.params.id && d.ownerId === req.user.sub));
  if (db.devices.length === before) return res.status(404).json({ error: "Device not found" });
  db.commands = db.commands.filter((c) => c.deviceId !== req.params.id);
  db.locations = db.locations.filter((l) => l.deviceId !== req.params.id);
  saveDb(db);
  res.json({ ok: true });
});

app.get("*", (_req, res) => res.sendFile(path.join(__dirname, "public", "index.html")));

app.listen(PORT, "0.0.0.0", () => {
  console.log(`Device tracker running on http://0.0.0.0:${PORT}`);
  console.log(`Demo login: ${ADMIN_EMAIL} / ${ADMIN_PASSWORD}`);
});
