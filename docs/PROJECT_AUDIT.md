# Looti Player — Repository Audit and Development Log

Date: 2026-11-30
Repository: https://github.com/mostafaazad369-web/Lootivids
Protected base branch: main
Active development branch: development/looti-player-rebuild

## Repository and Git state

- The protected base branch `main` originally contained only the initial repository files; it has not been modified during this work.
- Development is isolated on `development/looti-player-rebuild`.
- The current branch contains an Android/Backend bootstrap created inside this same repository. It is not evidence that the missing original Looti Player source or signing identity has been recovered.
- No pull request has been merged.

## Identity and signing

- Current provisional Android application ID: `com.looti.player`.
- The original package/application ID and original signing keystore cannot be verified from the repository.
- No release signing config or release APK has been produced.
- Never commit the keystore, passwords, API keys, or Telegram bot tokens. Release must remain blocked until the original application ID and keystore are supplied securely and verified.

## Current code inventory

- Android: Kotlin, Jetpack Compose, Persian RTL scaffold, Media3 ExoPlayer dependency and HTTPS direct-source playback UI.
- Backend: Node.js/Express API with registration/login, signed JWT sessions, server-side bcrypt admin-password verification, admin overview and seven-day single-use access-code issuance.
- Tests: Node built-in test runner covering signed token guards, access-code binding/single-use/expiry window, admin session role boundaries and account login after an API restart. CI provisions PostgreSQL 16 for these tests.
- CI: GitHub Actions workflows for Android debug APK and backend tests.

## Work completed in this development slice

1. Configured the Android API origin through the Gradle property `lootiApiBaseUrl`; it is a non-secret endpoint setting, not a credential.
2. Added an intentionally hidden admin entry gesture (long-press on the LOOTI wordmark). No admin link or management control is included in public navigation.
3. Added a password prompt that sends the password only to the configured HTTPS backend endpoint `POST /api/admin/session`. No admin password is embedded in the APK.
4. The management screen is entered only after a successful server response containing a signed token. The admin token expires after 30 minutes, is held in memory and discarded on logout, automatic lock or process termination.
5. The management screen fetches the real values from `GET /api/admin/overview`; it does not fabricate content-management functions that the API does not provide.
6. Added automated API tests for wrong/correct admin passwords and rejection of ordinary user tokens from admin overview.
7. Updated this report and README with the actual current limitations.

## Security notes and known limitations

- Hiding management UI is only a presentation rule. Backend authorization is independently enforced by `requireAuth` and `requireAdmin`.
- Admin JWT revocation is not implemented. Logout/automatic lock discards the client copy; a copied token remains valid until its 30-minute expiry.
- User accounts and access codes now use PostgreSQL tables created by the versioned migration `backend/migrations/001_initial.sql`. Passwords remain bcrypt hashes; access codes are stored as SHA-256 digests and redeemed with a conditional database update inside a transaction, preventing concurrent reuse. `DATABASE_URL` is mandatory and production startup refuses a missing/non-PostgreSQL database URL. Backups, restore drills, migration rollback strategy and managed-database operations are still required before production.
- Admin overview currently exposes only the counts supported by the existing API. Full admin CRUD, content catalogue APIs, media-source validation, private catalogue authorization, chat, Telegram, analytics, push notifications and download management are not implemented.
- The home catalogue contains sample UI entries; it is not a real backend catalogue and must not be represented as production content.
- The current player UI accepts direct HTTPS media URLs only. HLS playback dependency is present, but playback of actual authorized test streams, DASH, VLC and WebView source handling have not been verified.

## Build and test evidence

- The earlier baseline commit `36414196caf4de4f793f76c41d3ca806887eea0e` has a successful Android debug workflow.
- The backend workflow now provisions PostgreSQL 16 and runs the API tests against it. The result for the latest commit must be checked before declaring this slice green.
- No physical-device test, release build, release-signature verification, database integration test, or production security assessment has been performed.

## Required inputs / blockers

- Original Android source and assets, if there is an existing app that must be preserved.
- Original application ID/package name and secure access to the existing signing keystore for release continuity.
- HTTPS backend deployment URL and production secret provisioning.
- A persistent database and deployment environment.
- Authorized sample media URLs for playback verification.
- Telegram Bot API token and bot membership in the intended channel, supplied only through server-side secret storage.

## Next implementation priorities

1. Make CI green on the latest development commit and fix any compile/test failures.
2. Add migration rollback/forward-compatibility checks, database backup/restore procedures and production connection monitoring.
3. Implement backend content models, catalogue/search/pagination and admin CRUD.
4. Connect Android home/search/detail screens to real API data; remove sample catalogue.
5. Add VLC and validate Media3/VLC with authorized media test fixtures.
6. Implement private-content authorization, progress/favorites, messaging and notification flows.
7. Build the web admin panel and role/permission audit trail.
8. Complete security, performance, device tests and release signing only after original identity is verified.
