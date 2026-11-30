# Looti Player

Persian-first Android media player and API, built inside the existing Lootivids repository.

## First implementation slice
- Kotlin + Jetpack Compose Android scaffold with Persian interface and black/purple theme.
- Media3 ExoPlayer dependencies included for playback integration.
- Express API scaffold: user registration/login, signed sessions, admin password session, admin-only overview and seven-day code issuance.
- Backend tests use Node built-in test runner.

## Build
Android: Android Studio, JDK 17 and Android SDK 35. No Gradle wrapper is included yet; with Gradle 8.9+, run gradle :app:assembleDebug.
Backend: cd backend && npm install && npm test && npm start. Configure environment variables from backend/.env.example.

## Identity and release safety
The repository contained no previous Android project, application ID or signing config. com.looti.player is provisional and must not be assumed to preserve a previous Play Store identity. Confirm the intended application ID and restore any existing signing key securely before release. Never commit keystores, passwords, bot tokens or API keys.

## Security status
Admin UI is not exposed in public navigation. Every admin endpoint independently checks a verified signed token with role=admin; hiding a button is not authorization. This is an early scaffold, not production-ready: durable database storage, rate limiting, token revocation, audit logging, migrations and deployment hardening remain outstanding.
