# Looti Player

Persian-first Android media player and API, built inside the existing Lootivids repository.

## Current implementation slice

- Kotlin + Jetpack Compose Android scaffold with Persian RTL interface and black/purple theme.
- Media3 ExoPlayer dependency and a direct HTTPS/HLS playback entry point for authorized sources.
- Express API scaffold: user registration/login, signed sessions, server-verified admin password session, admin-only overview and seven-day access-code issuance.
- Admin entry is intentionally absent from public navigation. A long-press on the LOOTI wordmark opens the password prompt; management UI is shown only after the backend returns a signed admin session.
- The admin token is held in memory only, expires after 30 minutes, and is discarded on logout, automatic lock, or app process termination. Admin API calls independently enforce the server-side role.
- Backend tests use Node's built-in test runner, including admin password and role-boundary tests.

## Build and configuration

Android: Android Studio, JDK 17 and Android SDK 35. No Gradle wrapper is included; with Gradle 8.9+, run:

```bash
gradle --no-daemon assembleDebug
```

Set the HTTPS API origin at build time (do not put secrets here):

```bash
gradle -PlootiApiBaseUrl=https://api.your-domain.example assembleDebug
```

Backend:

```bash
cd backend
npm install
npm test
npm start
```

Configure environment variables from `backend/.env.example`. `ADMIN_PASSWORD_HASH` must be a bcrypt hash generated outside the Android app. `JWT_SECRET` must be a random secret of at least 32 characters. Keep production secrets in the deployment secret manager.

## Identity and release safety

The repository contained no previous Android project, application ID or signing config. `com.looti.player` is provisional and must not be assumed to preserve a previous Play Store identity. Confirm the intended application ID and restore any existing signing key securely before release. Never commit keystores, passwords, bot tokens or API keys. No release signing configuration or release artifact is claimed by this scaffold.

## Security and known limitations

The admin password is verified by `POST /api/admin/session`; the app never contains the password or an admin secret. Every admin endpoint independently checks a verified signed token with role=admin. Hiding a button is not authorization.

The current admin screen displays only the real values returned by the existing overview endpoint. Content management, persistent database storage, token revocation, durable access-code records, audit logging, migrations, production deployment hardening and full rate-limit strategy remain outstanding. User and access-code records currently reside in process memory and are lost when the API restarts. Do not deploy this API for real users until durable storage and operational controls are implemented.

The catalogue currently contains UI-only sample entries; they are not a production content feed and must be replaced by backend catalogue APIs before acceptance.
