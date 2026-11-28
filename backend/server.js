import express from "express";
import cors from "cors";
import jwt from "jsonwebtoken";
import { nanoid } from "nanoid";
import fs from "fs";
import path from "path";
import { fileURLToPath } from "url";

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const DB_PATH = path.join(__dirname, "data", "db.json");
const PORT = process.env.PORT || 3000;
const JWT_SECRET = process.env.JWT_SECRET || "dev-only-change-me";
const ADMIN_EMAIL = process.env.ADMIN_EMAIL || "admin@example.com";
const ADMIN_PASSWORD = process.env.ADMIN_PASSWORD || "changeme123";

const app = express();
app.use(cors());
app.use(express.json());
app.use(express.static(path.join(__dirname, "public")));

function loadDb() {
  if (!fs.existsSync(DB_PATH)) {
    const initial = { users: [{ id: "u1", email: ADMIN_EMAIL, password: ADMIN_PASSWORD }], devices: [], commands: [] };
    fs.mkdirSync(path.dirname(DB_PATH), { recursive: true });
    fs.writeFileSync(DB_PATH, JSON.stringify(initial, null, 2));
  }
  return JSON.parse(fs.readFileSync(DB_PATH, "utf8"));
}
function saveDb(db) {
  fs.writeFileSync(DB_PATH, JSON.stringify(db, null, 2));
}

function authMiddleware(req, res, next) {
  const hdr = req.headers.authorization || "";
  const token = hdr.startsWith("Bearer ") ? hdr.slice(7) : null;
  if (!token) return res.status(401).json({ error: "Missing token" });
  try {
    req.user = jwt.verify(token, JWT_SECRET);
    next();
  } catch {
    return res.status(401).json({ error: "Invalid token" });
  }
}

function deviceAuth(req, res, next) {
  const token = req.headers["x-device-token"];
  if (!token) return res.status(401).json({ error: "Missing device token" });
  const db = loadDb();
  const device = db.devices.find((d) => d.id === req.params.id && d.deviceToken === token);
  if (!device) return res.status(401).json({ error: "Invalid device token" });
  req.db = db;
  req.device = device;
  next();
}

app.post("/api/auth/login", (req, res) => {
  const { email, password } = req.body || {};
  const db = loadDb();
  const user = db.users.find((u) => u.email === email && u.password === password);
  if (!user) return res.status(401).json({ error: "Invalid credentials" });
  const token = jwt.sign({ sub: user.id, email: user.email }, JWT_SECRET, { expiresIn: "12h" });
  res.json({ token, user: { id: user.id, email: user.email } });
});

app.post("/api/devices/register", authMiddleware, (req, res) => {
  const { name, platform, model } = req.body || {};
  if (!name || !platform) return res.status(400).json({ error: "name and platform required" });
  const db = loadDb();
  const device = {
    id: nanoid(12),
    ownerId: req.user.sub,
    name,
    platform, // android | ios | windows | macos
    model: model || "",
    deviceToken: nanoid(32),
    status: "active",
    lastSeen: null,
    lastLocation: null,
    battery: null,
    network: null,
    createdAt: new Date().toISOString(),
  };
  db.devices.push(device);
  saveDb(db);
  res.status(201).json({ device });
});

app.get("/api/devices", authMiddleware, (req, res) => {
  const db = loadDb();
  const devices = db.devices
    .filter((d) => d.ownerId === req.user.sub)
    .map(({ deviceToken, ...rest }) => rest);
  res.json({ devices });
});

app.post("/api/devices/:id/heartbeat", deviceAuth, (req, res) => {
  const { lat, lng, accuracy, battery, network } = req.body || {};
  const d = req.device;
  d.lastSeen = new Date().toISOString();
  d.battery = battery ?? d.battery;
  d.network = network ?? d.network;
  if (typeof lat === "number" && typeof lng === "number") {
    d.lastLocation = { lat, lng, accuracy: accuracy ?? null, at: d.lastSeen };
  }
  saveDb(req.db);
  res.json({ ok: true, lastSeen: d.lastSeen });
});

app.get("/api/devices/:id/commands/pending", deviceAuth, (req, res) => {
  const cmds = req.db.commands.filter((c) => c.deviceId === req.device.id && c.status === "pending");
  res.json({ commands: cmds });
});

app.post("/api/devices/:id/commands/:commandId/ack", deviceAuth, (req, res) => {
  const cmd = req.db.commands.find((c) => c.id === req.params.commandId && c.deviceId === req.device.id);
  if (!cmd) return res.status(404).json({ error: "Command not found" });
  cmd.status = "acknowledged";
  cmd.ackAt = new Date().toISOString();
  cmd.result = req.body?.result || null;
  saveDb(req.db);
  res.json({ ok: true });
});

app.post("/api/devices/:id/commands", authMiddleware, (req, res) => {
  const { type, payload } = req.body || {};
  const allowed = ["RING", "LOCK", "MESSAGE", "MARK_LOST"];
  if (!allowed.includes(type)) return res.status(400).json({ error: "Invalid command type" });
  const db = loadDb();
  const device = db.devices.find((d) => d.id === req.params.id && d.ownerId === req.user.sub);
  if (!device) return res.status(404).json({ error: "Device not found" });
  const cmd = {
    id: nanoid(12),
    deviceId: device.id,
    type,
    payload: payload || {},
    status: "pending",
    createdAt: new Date().toISOString(),
    ackAt: null,
    result: null,
  };
  db.commands.push(cmd);
  if (type === "MARK_LOST") device.status = "lost";
  saveDb(db);
  res.status(201).json({ command: cmd });
});

app.get("/api/devices/:id/commands", authMiddleware, (req, res) => {
  const db = loadDb();
  const device = db.devices.find((d) => d.id === req.params.id && d.ownerId === req.user.sub);
  if (!device) return res.status(404).json({ error: "Device not found" });
  const commands = db.commands.filter((c) => c.deviceId === device.id).slice(-50).reverse();
  res.json({ commands });
});

app.get("*", (_req, res) => {
  res.sendFile(path.join(__dirname, "public", "index.html"));
});

app.listen(PORT, () => {
  console.log(`Device tracker running on http://localhost:${PORT}`);
  console.log(`Demo login: ${ADMIN_EMAIL} / ${ADMIN_PASSWORD}`);
});
