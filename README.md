# Looti Player

Persian-first Android media player and API, built inside the existing Lootivids repository.

## Current implementation slice

- Direct-link playback: movie/episode URLs are stored as metadata only (no video upload or video storage on Looti hosting). The Android player supports progressive MP4-style sources, HLS (`.m3u8`) and MPEG-DASH (`.mpd`) when the source permits direct playback.

- Kotlin + Jetpack Compose Android scaffold with Persian RTL interface and black/purple theme.
- Media3 ExoPlayer dependency and a direct HTTPS/HLS playback entry point for authorized sources.
- Express API scaffold: user registration/login, signed sessions, server-verified admin password session, admin-only overview and seven-day access-code issuance.
- Admin entry is intentionally absent from public navigation. A long-press on the LOOTI wordmark opens the password prompt; management UI is shown only after the backend returns a signed admin session.
- The admin token is held in memory only, expires after 30 minutes, and is discarded on logout, automatic lock, or app process termination. Admin API calls independently enforce the server-side role.
- The hidden admin screen manages films/series and now includes season creation, episode creation/publication and episode deletion through the protected catalog API. Episode and movie sources must use HTTPS; signed HTTPS media URLs with query-string tokens are accepted.
- Android now connects account registration/login and six-digit access-code redemption to the API. Signed-in users with an activated entitlement load the live published catalogue from `GET /api/catalog`; movie cards with an authorized HTTPS source launch Media3 playback. Series detail screens show published seasons and episodes, and authorized episode sources launch Media3 playback. User/admin tokens are memory-only and are discarded when the app process ends.
- PostgreSQL-backed API for registration/login, signed sessions, admin-only overview and single-use access codes; schema is applied through versioned SQL migrations.
- Backend tests use Node's built-in test runner and PostgreSQL 16 in CI, including account persistence across API restarts.

## Build and configuration

Android: Android Studio, JDK 17 and Android SDK 35. No Gradle wrapper is included; with Gradle 8.9+, run:

```bash
gradle --no-daemon assembleDebug
```

Set the HTTPS API origin at build time (do not put secrets here). The value must point to a deployed, reachable Looti API; a placeholder URL is not usable:

```bash
gradle -PlootiApiBaseUrl=https://api.your-domain.example assembleDebug
```

The GitHub Actions Android workflow reads the repository Actions **variable** `LOOTI_API_BASE_URL` (not a secret). Add it under Settings → Secrets and variables → Actions → Variables before expecting an installable APK. The workflow intentionally stops without producing an APK when this HTTPS backend origin is missing or invalid.

Backend requires PostgreSQL. Create a database, set the environment, then run:

```bash
cd backend
npm install
export DATABASE_URL=postgresql://user:password@localhost:5432/looti
export JWT_SECRET='replace-with-at-least-32-random-characters'
npm test
npm start
```

The API applies the versioned SQL migration at startup. `DATABASE_URL` is mandatory; production must use PostgreSQL. Set `DATABASE_SSL=true` when the database provider requires verified TLS. Configure `ADMIN_PASSWORD_HASH` as a bcrypt hash generated outside the Android app. Keep production secrets in the deployment secret manager.

## Free hosting setup

See [the Persian free-hosting guide](docs/FREE_HOSTING_FA.md). The repository includes a Render Blueprint (`render.yaml`) for a free Node.js API service; use Supabase Free PostgreSQL as the persistent database. A real Supabase connection string and deployed Render HTTPS URL must be configured by the repository owner before an installable APK is published. Free tiers may sleep or pause and are suitable for testing/light use, not guaranteed production uptime.

## Identity and release safety

The repository contained no previous Android project, application ID or signing config. `com.looti.player` is provisional and must not be assumed to preserve a previous Play Store identity. Confirm the intended application ID and restore any existing signing key securely before release. Never commit keystores, passwords, bot tokens or API keys. No release signing configuration or release artifact is claimed by this scaffold.

## Security and known limitations

The admin password is verified by `POST /api/admin/session`; the app never contains the password or an admin secret. Every admin endpoint independently checks a verified signed token with role=admin. Hiding a button is not authorization.

The current admin screen displays only the real values returned by the existing overview endpoint. Full content management, token revocation, administrative audit logging, backup/restore drills, migration rollback procedures, production deployment hardening and a distributed rate-limit strategy remain outstanding. Account and access-code records are stored in PostgreSQL; access-code redemption uses a transactional conditional update. Do not deploy for real users until database backups, monitoring and operational controls are configured.

The Android home/search view now consumes the protected live catalogue rather than bundled sample films. Series details now show published seasons/episodes and support playback for episodes with an HTTPS source. User sessions are currently memory-only; secure persistence and refresh/revocation need a separate design.
