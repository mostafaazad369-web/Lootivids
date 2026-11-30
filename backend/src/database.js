import pg from "pg";
import { readFile } from "node:fs/promises";

const { Pool } = pg;
const connectionString = process.env.DATABASE_URL;
if (!connectionString) {
  throw new Error("DATABASE_URL is required; configure PostgreSQL before starting Looti API");
}
if (process.env.NODE_ENV === "production" && !(connectionString.startsWith("postgres://") || connectionString.startsWith("postgresql://"))) {
  throw new Error("Production DATABASE_URL must use PostgreSQL");
}

export const pool = new Pool({
  connectionString,
  ssl: process.env.DATABASE_SSL === "true" ? { rejectUnauthorized: true } : undefined,
  max: Number(process.env.DB_POOL_MAX || 10),
  connectionTimeoutMillis: 5000,
  idleTimeoutMillis: 30000
});

export async function initializeDatabase() {
  const client = await pool.connect();
  // Serialize startup migrations across API instances and parallel test workers.
  await client.query("SELECT pg_advisory_lock(731904221)");
  try {
    await client.query(`
      CREATE TABLE IF NOT EXISTS schema_migrations (
        version VARCHAR(128) PRIMARY KEY,
        applied_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
      )
    `);
    const migrations = ["001_initial", "002_media_catalog", "003_movie_stream"];
    for (const version of migrations) {
      const applied = await client.query("SELECT 1 FROM schema_migrations WHERE version = $1", [version]);
      if (applied.rowCount) continue;
      const migration = await readFile(new URL(`../migrations/${version}.sql`, import.meta.url), "utf8");
      await client.query("BEGIN");
      try {
        await client.query(migration);
        await client.query("INSERT INTO schema_migrations (version) VALUES ($1)", [version]);
        await client.query("COMMIT");
      } catch (error) {
        await client.query("ROLLBACK");
        throw error;
      }
    }
  } finally {
    try {
      await client.query("SELECT pg_advisory_unlock(731904221)");
    } finally {
      client.release();
    }
  }
}

export async function closeDatabase() {
  await pool.end();
}
