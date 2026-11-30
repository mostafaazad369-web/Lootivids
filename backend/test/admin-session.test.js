import test, { after } from "node:test";
import assert from "node:assert/strict";
import { closeDatabase } from "../src/database.js";
import bcrypt from "bcryptjs";

process.env.JWT_SECRET = "test-secret-with-more-than-thirty-two-characters";
process.env.ADMIN_PASSWORD_HASH = bcrypt.hashSync("correct-admin-password-2026", 4);

const { app } = await import("../src/server.js");

test("admin session is granted only after server-side password verification", async (t) => {
  const server = app.listen(0);
  await new Promise((resolve) => server.once("listening", resolve));
  t.after(() => new Promise((resolve, reject) => server.close((error) => error ? reject(error) : resolve())));
  const base = `http://127.0.0.1:${server.address().port}`;
  const call = (path, body, token) => fetch(base + path, {
    method: "POST",
    headers: {
      "content-type": "application/json",
      ...(token ? { authorization: `Bearer ${token}` } : {})
    },
    body: JSON.stringify(body)
  });

  const rejected = await call("/api/admin/session", { password: "wrong-password-2026" });
  assert.equal(rejected.status, 401);
  await rejected.text();

  const accepted = await call("/api/admin/session", { password: "correct-admin-password-2026" });
  assert.equal(accepted.status, 200);
  const session = await accepted.json();
  assert.equal(typeof session.token, "string");
  assert.ok(session.token.length > 20);
  assert.equal(session.expiresIn, "30m");

  const overview = await fetch(base + "/api/admin/overview", {
    headers: { authorization: `Bearer ${session.token}` }
  });
  assert.equal(overview.status, 200);
  const data = await overview.json();
  assert.equal(typeof data.users, "number");
  assert.equal(typeof data.activeCodes, "number");
});

test("admin overview rejects a regular user token", async (t) => {
  const server = app.listen(0);
  await new Promise((resolve) => server.once("listening", resolve));
  t.after(() => new Promise((resolve, reject) => server.close((error) => error ? reject(error) : resolve())));
  const base = `http://127.0.0.1:${server.address().port}`;
  const register = await fetch(base + "/api/auth/register", {
    method: "POST",
    headers: { "content-type": "application/json" },
    body: JSON.stringify({ username: "ordinary-member", password: "ordinary-member-password" })
  });
  assert.equal(register.status, 201);
  const user = await register.json();
  const response = await fetch(base + "/api/admin/overview", {
    headers: { authorization: `Bearer ${user.token}` }
  });
  assert.equal(response.status, 403);
  await response.text();
});

after(async () => { await closeDatabase(); });
