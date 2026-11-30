import test, { after } from "node:test";
import assert from "node:assert/strict";
import bcrypt from "bcryptjs";
import { randomUUID } from "node:crypto";
import { closeDatabase, pool } from "../src/database.js";

process.env.JWT_SECRET = "test-secret-with-more-than-thirty-two-characters";
process.env.ADMIN_PASSWORD_HASH = bcrypt.hashSync("correct-admin-password-2026", 4);

const { app } = await import("../src/server.js");
const username = `catalog-user-${randomUUID().slice(0, 10)}`;

test("catalog CRUD is restricted to admin sessions and stores a series hierarchy", async (t) => {
  const server = app.listen(0);
  await new Promise((resolve) => server.once("listening", resolve));
  t.after(() => new Promise((resolve, reject) => server.close((error) => error ? reject(error) : resolve())));
  const base = `http://127.0.0.1:${server.address().port}`;
  const post = (path, body, token) => fetch(base + path, {
    method: "POST",
    headers: {
      "content-type": "application/json",
      ...(token ? { authorization: `Bearer ${token}` } : {})
    },
    body: JSON.stringify(body)
  });
  const patch = (path, body, token) => fetch(base + path, {
    method: "PATCH",
    headers: { "content-type": "application/json", authorization: `Bearer ${token}` },
    body: JSON.stringify(body)
  });
  const del = (path, token) => fetch(base + path, {
    method: "DELETE",
    headers: { authorization: `Bearer ${token}` }
  });

  const registered = await post("/api/auth/register", {
    username,
    password: "ordinary-user-password-2026"
  });
  assert.equal(registered.status, 201);
  const ordinary = await registered.json();
  const denied = await post("/api/admin/catalog", { kind: "movie", title: "No access" }, ordinary.token);
  assert.equal(denied.status, 403);
  const noAccessCatalog = await fetch(base + "/api/catalog", { headers: { authorization: `Bearer ${ordinary.token}` } });
  assert.equal(noAccessCatalog.status, 403);

  const login = await post("/api/admin/session", { password: "correct-admin-password-2026" });
  assert.equal(login.status, 200);
  const { token } = await login.json();

  const created = await post("/api/admin/catalog", {
    kind: "series",
    title: "Test Series",
    synopsis: "Catalog integration test"
  }, token);
  assert.equal(created.status, 201);
  const { item } = await created.json();
  assert.equal(item.kind, "series");
  assert.equal(item.published, false);

  const seasonResponse = await post("/api/admin/catalog/seasons", {
    series_id: item.id,
    season_number: 1,
    title: "Season One"
  }, token);
  assert.equal(seasonResponse.status, 201);
  let { season } = await seasonResponse.json();
  const seasonUpdate = await patch(`/api/admin/catalog/seasons/${season.id}`, {
    season_number: 2,
    title: "Season Two"
  }, token);
  assert.equal(seasonUpdate.status, 200);
  season = (await seasonUpdate.json()).season;
  assert.equal(season.season_number, 2);
  assert.equal(season.title, "Season Two");

  const insecureMovie = await post("/api/admin/catalog", {
    kind: "movie",
    title: "Insecure Source",
    stream_url: "http://media.example.test/movie.mp4"
  }, token);
  assert.equal(insecureMovie.status, 400);

  const episodeResponse = await post("/api/admin/catalog/episodes", {
    season_id: season.id,
    episode_number: 1,
    title: "Pilot",
    stream_url: "https://media.example.test/pilot.m3u8"
  }, token);
  assert.equal(episodeResponse.status, 201);
  let { episode } = await episodeResponse.json();
  assert.equal(episode.title, "Pilot");
  assert.equal(Object.hasOwn(episode, "stream_url"), false);
  const episodeUpdate = await patch(`/api/admin/catalog/episodes/${episode.id}`, {
    episode_number: 2,
    title: "Pilot Updated",
    duration_seconds: 1800,
    published: true
  }, token);
  assert.equal(episodeUpdate.status, 200);
  episode = (await episodeUpdate.json()).episode;
  assert.equal(episode.episode_number, 2);
  assert.equal(episode.title, "Pilot Updated");
  assert.equal(episode.duration_seconds, 1800);
  assert.equal(episode.published, true);
  assert.equal(Object.hasOwn(episode, "stream_url"), false);

  const listed = await fetch(base + "/api/admin/catalog", {
    headers: { authorization: `Bearer ${token}` }
  });
  assert.equal(listed.status, 200);
  const catalog = await listed.json();
  assert.ok(catalog.items.some((entry) => entry.id === item.id));
  assert.ok(catalog.seasons.some((entry) => entry.id === season.id));
  assert.ok(catalog.episodes.some((entry) => entry.id === episode.id &&
    entry.title === "Pilot Updated" && entry.stream_url === "https://media.example.test/pilot.m3u8"));

  const updated = await patch(`/api/admin/catalog/${item.id}`, { published: true }, token);
  assert.equal(updated.status, 200);
  assert.equal((await updated.json()).item.published, true);

  const movieResponse = await post("/api/admin/catalog", {
    kind: "movie",
    title: "Published Test Movie",
    stream_url: "https://media.example.test/movie.m3u8",
    published: true
  }, token);
  assert.equal(movieResponse.status, 201);
  const movie = (await movieResponse.json()).item;
  await pool.query("UPDATE users SET access_granted = TRUE WHERE username = $1", [username]);
  const publicCatalogResponse = await fetch(base + "/api/catalog", {
    headers: { authorization: `Bearer ${ordinary.token}` }
  });
  assert.equal(publicCatalogResponse.status, 200);
  const publicCatalog = await publicCatalogResponse.json();
  assert.ok(publicCatalog.items.some((entry) => entry.id === movie.id && entry.stream_url === "https://media.example.test/movie.m3u8"));
  assert.equal(publicCatalog.items.some((entry) => entry.id === item.id), true);
  assert.equal(publicCatalog.episodes.some((entry) => entry.id === episode.id && entry.published), true);
  await patch(`/api/admin/catalog/episodes/${episode.id}`, { published: false }, token);
  const unpublishedCatalogResponse = await fetch(base + "/api/catalog", {
    headers: { authorization: `Bearer ${ordinary.token}` }
  });
  const unpublishedCatalog = await unpublishedCatalogResponse.json();
  assert.equal(unpublishedCatalog.episodes.some((entry) => entry.id === episode.id), false);

  const extraSeasonResponse = await post("/api/admin/catalog/seasons", {
    series_id: item.id, season_number: 3, title: "Temporary"
  }, token);
  assert.equal(extraSeasonResponse.status, 201);
  const extraSeason = (await extraSeasonResponse.json()).season;
  assert.equal((await del(`/api/admin/catalog/seasons/${extraSeason.id}`, token)).status, 200);
  const afterSeasonDelete = await fetch(base + "/api/admin/catalog", {
    headers: { authorization: `Bearer ${token}` }
  });
  assert.equal((await afterSeasonDelete.json()).seasons.some((entry) => entry.id === extraSeason.id), false);

  const removed = await del(`/api/admin/catalog/${item.id}`, token);
  assert.equal(removed.status, 200);
  assert.equal((await del(`/api/admin/catalog/${movie.id}`, token)).status, 200);
  const afterDelete = await fetch(base + "/api/admin/catalog", {
    headers: { authorization: `Bearer ${token}` }
  });
  const remaining = await afterDelete.json();
  assert.equal(remaining.items.some((entry) => entry.id === item.id), false);
  assert.equal(remaining.seasons.some((entry) => entry.id === season.id), false);
  assert.equal(remaining.episodes.some((entry) => entry.id === episode.id), false);
});

after(async () => { await closeDatabase(); });
