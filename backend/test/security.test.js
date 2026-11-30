import test from "node:test";
import assert from "node:assert/strict";
import { requireAdmin, requireAuth, signUser } from "../src/security.js";

const response = () => {
  let code = 200;
  let body;
  return {
    status(value) { code = value; return this; },
    json(value) { body = value; return this; },
    get code() { return code; },
    get body() { return body; }
  };
};

test("non-admin is forbidden", () => {
  const res = response();
  requireAdmin({ auth: { role: "user" } }, res, () => assert.fail("next called"));
  assert.equal(res.code, 403);
  assert.equal(res.body.error, "دسترسی مدیر لازم است");
});

test("verified admin passes", () => {
  let next = false;
  requireAdmin({ auth: { role: "admin" } }, {}, () => { next = true; });
  assert.equal(next, true);
});

test("missing bearer token is rejected", () => {
  const res = response();
  requireAuth({ headers: {} }, res, () => assert.fail("next called"));
  assert.equal(res.code, 401);
});

test("valid signed user token is accepted", () => {
  process.env.JWT_SECRET = "test-secret-with-more-than-thirty-two-characters";
  const token = signUser({ id: "user-1", role: "user" });
  let next = false;
  const req = { headers: { authorization: `Bearer ${token}` } };
  requireAuth(req, response(), () => { next = true; });
  assert.equal(next, true);
  assert.equal(req.auth.sub, "user-1");
  assert.equal(req.auth.role, "user");
});

test("malformed bearer token is rejected", () => {
  process.env.JWT_SECRET = "test-secret-with-more-than-thirty-two-characters";
  const res = response();
  requireAuth({ headers: { authorization: "Bearer not-a-jwt" } }, res, () => assert.fail("next called"));
  assert.equal(res.code, 401);
});
