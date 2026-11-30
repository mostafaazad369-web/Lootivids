import express from "express";
import helmet from "helmet";
import cors from "cors";
import bcrypt from "bcryptjs";
import { randomUUID, randomInt, createHash } from "node:crypto";
import { z } from "zod";
import rateLimit from "express-rate-limit";
import { requireAuth, requireAdmin, signUser, signAdmin } from "./security.js";
import { pool, initializeDatabase } from "./database.js";
import catalogRouter from "./catalog.js";

await initializeDatabase();

const app = express();
app.disable("x-powered-by");
app.use(helmet());
app.use(cors({ origin: process.env.CORS_ORIGIN ? process.env.CORS_ORIGIN.split(",") : false }));
app.use(express.json({ limit: "32kb" }));

const codeDigest = (value) => createHash("sha256").update(value).digest("hex");
const credentials = z.object({
  username: z.string().trim().min(3).max(64),
  password: z.string().min(8).max(200)
});
const authLimiter = rateLimit({
  windowMs: 15 * 60 * 1000, limit: 10, standardHeaders: "draft-7",
  legacyHeaders: false,
  message: { error: "تعداد تلاش‌ها بیش از حد مجاز است؛ کمی بعد دوباره تلاش کنید" }
});
const adminLimiter = rateLimit({
  windowMs: 15 * 60 * 1000, limit: 5, standardHeaders: "draft-7",
  legacyHeaders: false,
  message: { error: "تعداد تلاش‌های مدیر بیش از حد مجاز است" }
});
const asyncRoute = (handler) => (req, res, next) => Promise.resolve(handler(req, res, next)).catch(next);

app.get("/api/catalog", requireAuth, asyncRoute(async (req, res) => {
  const account = await pool.query("SELECT access_granted FROM users WHERE id = $1", [req.auth.sub]);
  if (!account.rowCount) return res.status(401).json({ error: "حساب کاربری پیدا نشد" });
  if (!account.rows[0].access_granted) {
    return res.status(403).json({ error: "برای مشاهده و پخش کاتالوگ، ابتدا کد دسترسی معتبر را فعال کنید" });
  }

  const [media, seasons, episodes] = await Promise.all([
    pool.query(
      "SELECT id, kind, title, synopsis, poster_url, backdrop_url, stream_url, release_year FROM media_items WHERE published = TRUE ORDER BY created_at DESC"
    ),
    pool.query(
      `SELECT s.id, s.series_id, s.season_number, s.title
       FROM seasons s JOIN media_items m ON m.id = s.series_id
       WHERE m.published = TRUE ORDER BY s.series_id, s.season_number`
    ),
    pool.query(
      `SELECT e.id, e.season_id, e.episode_number, e.title, e.synopsis, e.duration_seconds, e.stream_url
       FROM episodes e
       JOIN seasons s ON s.id = e.season_id
       JOIN media_items m ON m.id = s.series_id
       WHERE e.published = TRUE AND m.published = TRUE
       ORDER BY e.season_id, e.episode_number`
    )
  ]);
  res.json({ items: media.rows, seasons: seasons.rows, episodes: episodes.rows });
}));

app.use("/api/admin/catalog", catalogRouter);

app.get("/health", asyncRoute(async (_req, res) => {
  await pool.query("SELECT 1");
  res.json({ status: "ok" });
}));

app.post("/api/auth/register", authLimiter, asyncRoute(async (req, res) => {
  const parsed = credentials.safeParse(req.body);
  if (!parsed.success) return res.status(400).json({ error: "اطلاعات ثبت‌نام معتبر نیست" });
  const username = parsed.data.username.toLowerCase();
  const id = randomUUID();
  const passwordHash = await bcrypt.hash(parsed.data.password, 12);
  try {
    await pool.query(
      "INSERT INTO users (id, username, password_hash) VALUES ($1, $2, $3)",
      [id, username, passwordHash]
    );
  } catch (error) {
    if (error.code === "23505") return res.status(409).json({ error: "نام کاربری تکراری است" });
    throw error;
  }
  const user = { id, username, role: "user" };
  return res.status(201).json({ token: signUser(user), user });
}));

app.post("/api/auth/login", authLimiter, asyncRoute(async (req, res) => {
  const parsed = credentials.safeParse(req.body);
  if (!parsed.success) return res.status(400).json({ error: "اطلاعات ورود معتبر نیست" });
  const result = await pool.query(
    "SELECT id, username, password_hash, role FROM users WHERE username = $1",
    [parsed.data.username.toLowerCase()]
  );
  const userRow = result.rows[0];
  if (!userRow || !(await bcrypt.compare(parsed.data.password, userRow.password_hash))) {
    return res.status(401).json({ error: "نام کاربری یا رمز اشتباه است" });
  }
  const user = { id: userRow.id, username: userRow.username, role: userRow.role };
  return res.json({ token: signUser(user), user });
}));

// Admin password is verified server-side; clients cannot grant themselves an admin role.
app.post("/api/admin/session", adminLimiter, (req, res) => {
  const parsed = z.object({ password: z.string().min(12).max(200) }).safeParse(req.body);
  const hash = process.env.ADMIN_PASSWORD_HASH;
  if (!parsed.success || !hash || !bcrypt.compareSync(parsed.data.password, hash)) {
    return res.status(401).json({ error: "ورود مدیر ناموفق بود" });
  }
  return res.json({ token: signAdmin({ id: "configured-admin", role: "admin" }), expiresIn: "30m" });
});

app.get("/api/admin/overview", requireAuth, requireAdmin, asyncRoute(async (_req, res) => {
  const [users, codes] = await Promise.all([
    pool.query("SELECT COUNT(*)::int AS count FROM users"),
    pool.query("SELECT COUNT(*)::int AS count FROM access_codes WHERE used_at IS NULL AND expires_at > NOW()")
  ]);
  res.json({ users: users.rows[0].count, activeCodes: codes.rows[0].count });
}));

app.post("/api/admin/access-codes", requireAuth, requireAdmin, asyncRoute(async (req, res) => {
  const parsed = z.string().trim().min(3).max(64).safeParse(req.body?.username);
  if (!parsed.success) return res.status(400).json({ error: "نام کاربری معتبر نیست" });
  const username = parsed.data.toLowerCase();
  const user = await pool.query("SELECT 1 FROM users WHERE username = $1", [username]);
  if (!user.rowCount) return res.status(404).json({ error: "کاربر پیدا نشد" });

  const code = String(randomInt(100000, 1000000));
  const expiresAt = new Date(Date.now() + 7 * 86400000);
  await pool.query(
    "INSERT INTO access_codes (code_hash, username, expires_at) VALUES ($1, $2, $3)",
    [codeDigest(code), username, expiresAt]
  );
  return res.status(201).json({ code, expiresAt: expiresAt.toISOString() });
}));

app.post("/api/access-codes/redeem", requireAuth, authLimiter, asyncRoute(async (req, res) => {
  const parsed = z.string().regex(/^\d{6}$/).safeParse(req.body?.code);
  if (!parsed.success) return res.status(400).json({ error: "کد دسترسی معتبر نیست" });

  const client = await pool.connect();
  try {
    await client.query("BEGIN");
    const redeemed = await client.query(
      `UPDATE access_codes SET used_at = NOW()
       WHERE code_hash = $1 AND username = (SELECT username FROM users WHERE id = $2)
         AND used_at IS NULL AND expires_at > NOW()
       RETURNING username`,
      [codeDigest(parsed.data), req.auth.sub]
    );
    if (!redeemed.rowCount) {
      await client.query("ROLLBACK");
      return res.status(400).json({ error: "کد نامعتبر، منقضی یا قبلاً استفاده‌شده است" });
    }
    await client.query("UPDATE users SET access_granted = TRUE WHERE id = $1", [req.auth.sub]);
    await client.query("COMMIT");
    return res.json({ success: true, accessGranted: true });
  } catch (error) {
    await client.query("ROLLBACK");
    throw error;
  } finally {
    client.release();
  }
}));

app.use((err, _req, res, _next) => {
  console.error("API error", err.message);
  res.status(500).json({ error: "خطای داخلی سرور" });
});

if (process.env.NODE_ENV !== "test") {
  const port = Number(process.env.PORT || 8080);
  app.listen(port, () => console.log("Looti API listening"));
}

export { app };
