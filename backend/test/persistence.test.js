import test, { after } from "node:test";
import assert from "node:assert/strict";
import { closeDatabase } from "../src/database.js";
import { randomUUID } from "node:crypto";
import { app } from "../src/server.js";
import { pool } from "../src/database.js";

test("account credentials survive an API process restart", async (t) => {
  const username = `persist-${randomUUID().slice(0, 12)}`;
  const password = "persistent-account-password-2026";
  const start = async () => {
    const server = app.listen(0);
    await new Promise((resolve) => server.once("listening", resolve));
    return {
      server,
      base: `http://127.0.0.1:${server.address().port}`
    };
  };
  const stop = (server) => new Promise((resolve, reject) =>
    server.close((error) => error ? reject(error) : resolve())
  );

  let instance = await start();
  t.after(async () => {
    if (instance?.server.listening) await stop(instance.server);
    await pool.query("DELETE FROM users WHERE username = $1", [username]);
  });

  const registered = await fetch(instance.base + "/api/auth/register", {
    method: "POST",
    headers: { "content-type": "application/json" },
    body: JSON.stringify({ username, password })
  });
  assert.equal(registered.status, 201);
  await registered.json();

  await stop(instance.server);
  instance = await start();

  const loggedIn = await fetch(instance.base + "/api/auth/login", {
    method: "POST",
    headers: { "content-type": "application/json" },
    body: JSON.stringify({ username, password })
  });
  assert.equal(loggedIn.status, 200);
  const session = await loggedIn.json();
  assert.equal(session.user.username, username);
  assert.equal(typeof session.token, "string");
});

after(async () => { await closeDatabase(); });
