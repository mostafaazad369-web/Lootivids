import { Router } from "express";
import { randomUUID } from "node:crypto";
import { z } from "zod";
import { pool } from "./database.js";
import { requireAuth, requireAdmin } from "./security.js";

const router = Router();
router.use(requireAuth, requireAdmin);

const uuid = z.string().uuid();
const mediaInput = z.object({
  kind: z.enum(["movie", "series"]),
  title: z.string().trim().min(1).max(200),
  synopsis: z.string().max(10000).optional(),
  poster_url: z.string().url().max(2048).nullable().optional(),
  backdrop_url: z.string().url().max(2048).nullable().optional(),
  stream_url: z.string().max(4096).url().refine((value) => value.startsWith("https://"), "HTTPS is required").nullable().optional(),
  release_year: z.number().int().min(1888).max(2200).nullable().optional(),
  published: z.boolean().optional()
});
const seasonInput = z.object({
  series_id: uuid,
  season_number: z.number().int().min(1).max(1000),
  title: z.string().trim().max(200).optional()
});
const episodeInput = z.object({
  season_id: uuid,
  episode_number: z.number().int().min(1).max(10000),
  title: z.string().trim().min(1).max(200),
  synopsis: z.string().max(10000).optional(),
  duration_seconds: z.number().int().positive().max(86400).nullable().optional(),
  stream_url: z.string().max(4096).url().refine((value) => value.startsWith("https://"), "HTTPS is required").nullable().optional(),
  published: z.boolean().optional()
});
const asyncRoute = (handler) => (req, res, next) => Promise.resolve(handler(req, res, next)).catch(next);
const validId = (value) => uuid.safeParse(value).success;

function updateStatement(table, id, body, allowed) {
  const entries = Object.entries(body).filter(([key]) => allowed.includes(key));
  if (!entries.length) return null;
  const sets = entries.map(([key], index) => `${key} = $${index + 1}`);
  if (table === "media_items" || table === "episodes") sets.push("updated_at = NOW()");
  return {
    text: `UPDATE ${table} SET ${sets.join(", ")} WHERE id = $${entries.length + 1} RETURNING *`,
    values: [...entries.map(([, value]) => value), id]
  };
}

router.get("/", asyncRoute(async (_req, res) => {
  const [media, seasons, episodes] = await Promise.all([
    pool.query("SELECT * FROM media_items ORDER BY created_at DESC"),
    pool.query("SELECT * FROM seasons ORDER BY series_id, season_number"),
    pool.query("SELECT * FROM episodes ORDER BY season_id, episode_number")
  ]);
  res.json({ items: media.rows, seasons: seasons.rows, episodes: episodes.rows });
}));

router.post("/", asyncRoute(async (req, res) => {
  const parsed = mediaInput.safeParse(req.body);
  if (!parsed.success) return res.status(400).json({ error: "اطلاعات فیلم یا سریال معتبر نیست" });
  const value = parsed.data;
  const result = await pool.query(
    `INSERT INTO media_items (id, kind, title, synopsis, poster_url, backdrop_url, stream_url, release_year, published)
     VALUES ($1,$2,$3,$4,$5,$6,$7,$8,$9) RETURNING *`,
    [randomUUID(), value.kind, value.title, value.synopsis ?? "", value.poster_url ?? null,
      value.backdrop_url ?? null, value.stream_url ?? null, value.release_year ?? null, value.published ?? false]
  );
  res.status(201).json({ item: result.rows[0] });
}));

router.patch("/:id", asyncRoute(async (req, res) => {
  if (!validId(req.params.id)) return res.status(400).json({ error: "شناسه معتبر نیست" });
  const parsed = mediaInput.partial().safeParse(req.body);
  if (!parsed.success || !Object.keys(parsed.data ?? {}).length) return res.status(400).json({ error: "تغییرات معتبر نیست" });
  if (parsed.data.kind === "movie") {
    const hasSeasons = await pool.query("SELECT 1 FROM seasons WHERE series_id = $1 LIMIT 1", [req.params.id]);
    if (hasSeasons.rowCount) return res.status(409).json({ error: "سریال دارای فصل را نمی‌توان به فیلم تبدیل کرد" });
  }
  const query = updateStatement("media_items", req.params.id, parsed.data, ["kind","title","synopsis","poster_url","backdrop_url","stream_url","release_year","published"]);
  const result = await pool.query(query.text, query.values);
  if (!result.rowCount) return res.status(404).json({ error: "محتوا پیدا نشد" });
  res.json({ item: result.rows[0] });
}));

router.delete("/:id", asyncRoute(async (req, res) => {
  if (!validId(req.params.id)) return res.status(400).json({ error: "شناسه معتبر نیست" });
  const result = await pool.query("DELETE FROM media_items WHERE id = $1 RETURNING id", [req.params.id]);
  if (!result.rowCount) return res.status(404).json({ error: "محتوا پیدا نشد" });
  res.json({ deleted: true });
}));

router.post("/seasons", asyncRoute(async (req, res) => {
  const parsed = seasonInput.safeParse(req.body);
  if (!parsed.success) return res.status(400).json({ error: "اطلاعات فصل معتبر نیست" });
  const value = parsed.data;
  const result = await pool.query(
    `INSERT INTO seasons (id, series_id, season_number, title)
     SELECT $1, id, $3, $4 FROM media_items WHERE id = $2 AND kind = 'series'
     RETURNING *`,
    [randomUUID(), value.series_id, value.season_number, value.title ?? ""]
  );
  if (!result.rowCount) return res.status(404).json({ error: "سریال پیدا نشد" });
  res.status(201).json({ season: result.rows[0] });
}));

router.patch("/seasons/:id", asyncRoute(async (req, res) => {
  if (!validId(req.params.id)) return res.status(400).json({ error: "شناسه معتبر نیست" });
  const parsed = z.object({
    season_number: z.number().int().min(1).max(1000).optional(),
    title: z.string().trim().max(200).optional()
  }).refine((value) => Object.keys(value).length > 0).safeParse(req.body);
  if (!parsed.success) return res.status(400).json({ error: "تغییرات فصل معتبر نیست" });
  const query = updateStatement("seasons", req.params.id, parsed.data, ["season_number","title"]);
  const result = await pool.query(query.text, query.values);
  if (!result.rowCount) return res.status(404).json({ error: "فصل پیدا نشد" });
  res.json({ season: result.rows[0] });
}));

router.delete("/seasons/:id", asyncRoute(async (req, res) => {
  if (!validId(req.params.id)) return res.status(400).json({ error: "شناسه معتبر نیست" });
  const result = await pool.query("DELETE FROM seasons WHERE id = $1 RETURNING id", [req.params.id]);
  if (!result.rowCount) return res.status(404).json({ error: "فصل پیدا نشد" });
  res.json({ deleted: true });
}));

router.post("/episodes", asyncRoute(async (req, res) => {
  const parsed = episodeInput.safeParse(req.body);
  if (!parsed.success) return res.status(400).json({ error: "اطلاعات قسمت معتبر نیست" });
  const value = parsed.data;
  const result = await pool.query(
    `INSERT INTO episodes (id, season_id, episode_number, title, synopsis, duration_seconds, stream_url, published)
     SELECT $1, id, $3, $4, $5, $6, $7, $8 FROM seasons WHERE id = $2
     RETURNING id, season_id, episode_number, title, synopsis, duration_seconds, published, created_at, updated_at`,
    [randomUUID(), value.season_id, value.episode_number, value.title, value.synopsis ?? "",
      value.duration_seconds ?? null, value.stream_url ?? null, value.published ?? false]
  );
  if (!result.rowCount) return res.status(404).json({ error: "فصل پیدا نشد" });
  res.status(201).json({ episode: result.rows[0] });
}));

router.patch("/episodes/:id", asyncRoute(async (req, res) => {
  if (!validId(req.params.id)) return res.status(400).json({ error: "شناسه معتبر نیست" });
  const parsed = episodeInput.omit({ season_id: true }).partial().safeParse(req.body);
  if (!parsed.success || !Object.keys(parsed.data ?? {}).length) return res.status(400).json({ error: "تغییرات قسمت معتبر نیست" });
  const query = updateStatement("episodes", req.params.id, parsed.data, ["episode_number","title","synopsis","duration_seconds","stream_url","published"]);
  const result = await pool.query(query.text.replace("RETURNING *", "RETURNING id, season_id, episode_number, title, synopsis, duration_seconds, published, created_at, updated_at"), query.values);
  if (!result.rowCount) return res.status(404).json({ error: "قسمت پیدا نشد" });
  res.json({ episode: result.rows[0] });
}));

router.delete("/episodes/:id", asyncRoute(async (req, res) => {
  if (!validId(req.params.id)) return res.status(400).json({ error: "شناسه معتبر نیست" });
  const result = await pool.query("DELETE FROM episodes WHERE id = $1 RETURNING id", [req.params.id]);
  if (!result.rowCount) return res.status(404).json({ error: "قسمت پیدا نشد" });
  res.json({ deleted: true });
}));

export default router;
