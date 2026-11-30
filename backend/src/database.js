import pg from "pg";

const { Pool } = pg;
const connectionString = process.env.DATABASE_URL;
if (!connectionString) {
  throw new Error("DATABASE_URL is required; configure PostgreSQL before starting Looti API");
}
if (process.env.NODE_ENV === "production" && !connectionString.startsWith("postgres://") && !connectionString.startsWith("postgresql://")) {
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
    CREATE TABLE IF NOT EXISTS users (
      id UUID PRIMARY KEY,
      username VARCHAR(64) NOT NULL UNIQUE,
      password_hash TEXT NOT NULL,
      role VARCHAR(16) NOT NULL DEFAULT 'user' CHECK (role IN ('user')),
      access_granted BOOLEAN NOT NULL DEFAULT FALSE,
      created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
    );
    CREATE TABLE IF NOT EXISTS access_codes (
      code_hash CHAR(64) PRIMARY KEY,
      username VARCHAR(64) NOT NULL REFERENCES users(username) ON DELETE CASCADE,
      expires_at TIMESTAMPTZ NOT NULL,
      used_at TIMESTAMPTZ,
      created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
    );
    CREATE INDEX IF NOT EXISTS access_codes_expiry_idx ON access_codes(expires_at) WHERE used_at IS NULL;
    CREATE INDEX IF NOT EXISTS users_created_at_idx ON users(created_at DESC);
  `);
}

export async function closeDatabase() {
  await pool.end();
}
