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
  await pool.query(`
    CREATE TABLE IF NOT EXISTS schema_migrations (
      version VARCHAR(128) PRIMARY KEY,
      applied_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
    )
  `);
  const version = "001_initial";
  const applied = await pool.query("SELECT 1 FROM schema_migrations WHERE version = $1", [version]);
  if (applied.rowCount) return;

  const migration = await readFile(new URL("../migrations/001_initial.sql", import.meta.url), "utf8");
  const client = await pool.connect();
  try {
    await client.query("BEGIN");
    await client.query(migration);
    await client.query("INSERT INTO schema_migrations (version) VALUES ($1)", [version]);
    await client.query("COMMIT");
  } catch (error) {
    await client.query("ROLLBACK");
    // Another API instance may have applied the same migration concurrently.
    if (error.code !== "42P07" && error.code !== "23505") throw error;
  } finally {
    client.release();
  }
}

export async function closeDatabase() {
  await pool.end();
}
