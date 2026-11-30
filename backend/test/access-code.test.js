import test, { after } from "node:test";
import assert from "node:assert/strict";
import { closeDatabase } from "../src/database.js";

process.env.JWT_SECRET = "test-secret-with-more-than-thirty-two-characters";
const { app } = await import("../src/server.js");
const { signUser } = await import("../src/security.js");

test("access codes are bound to account, expire after seven days and are single-use", async (t) => {
  const server = app.listen(0);
  await new Promise((resolve) => server.once("listening", resolve));
  t.after(() => new Promise((resolve, reject) => server.close((error) => error ? reject(error) : resolve())));
  const base = `http://127.0.0.1:${server.address().port}`;
  const call = (path, token, body) => fetch(base + path, {
    method: "POST",
    headers: { "content-type": "application/json", ...(token ? { authorization: `Bearer ${token}` } : {}) },
    body: JSON.stringify(body)
  });

  const first = await call("/api/auth/register", null, { username: "member-one", password: "password-one-123" });
  assert.equal(first.status, 201);
  const firstUser = await first.json();
  const second = await call("/api/auth/register", null, { username: "member-two", password: "password-two-123" });
  assert.equal(second.status, 201);
  const secondUser = await second.json();

  const adminToken = signUser({ id: "configured-admin", role: "admin" });
  const issued = await call("/api/admin/access-codes", adminToken, { username: "member-one" });
  assert.equal(issued.status, 201);
  const { code, expiresAt } = await issued.json();
  assert.match(code, /^\d{6}$/);
  assert.ok(Date.parse(expiresAt) > Date.now());
  assert.ok(Date.parse(expiresAt) <= Date.now() + 7 * 86400000 + 5000);

  const wrongAccount = await call("/api/access-codes/redeem", secondUser.token, { code });
  assert.equal(wrongAccount.status, 400);
  await wrongAccount.text();

  const redeemed = await call("/api/access-codes/redeem", firstUser.token, { code });
  assert.equal(redeemed.status, 200);
  assert.deepEqual(await redeemed.json(), { success: true, accessGranted: true });

  const repeated = await call("/api/access-codes/redeem", firstUser.token, { code });
  assert.equal(repeated.status, 400);
  await repeated.text();
});

after(async () => { await closeDatabase(); });
