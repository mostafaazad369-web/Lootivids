import jwt from "jsonwebtoken";

function secret() {
  const value = process.env.JWT_SECRET;
  if (!value || value.length < 32) throw new Error("JWT_SECRET must be at least 32 characters");
  return value;
}

function sign(user, expiresIn) {
  return jwt.sign({ sub: user.id, role: user.role }, secret(), {
    expiresIn,
    issuer: "looti-api",
    audience: "looti-client"
  });
}

export function signUser(user) {
  return sign(user, "12h");
}

export function signAdmin(user) {
  return sign({ ...user, role: "admin" }, "30m");
}

export function requireAuth(req, res, next) {
  const token = req.headers.authorization?.replace(/^Bearer\\s+/i, "");
  if (!token) return res.status(401).json({ error: "احراز هویت لازم است" });
  try {
    req.auth = jwt.verify(token, secret(), { issuer: "looti-api", audience: "looti-client" });
    next();
  } catch {
    return res.status(401).json({ error: "نشست نامعتبر یا منقضی شده است" });
  }
}

export function requireAdmin(req, res, next) {
  if (req.auth?.role !== "admin") return res.status(403).json({ error: "دسترسی مدیر لازم است" });
  next();
}
