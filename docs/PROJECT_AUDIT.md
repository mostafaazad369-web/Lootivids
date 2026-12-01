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

- Android: Kotlin, Jetpack Compose, Persian RTL UI, user registration/login, six-digit access-code redemption, live entitlement-gated catalogue loading and Media3 playback of authorized HTTPS movie sources.
- Backend: Node.js/Express API with registration/login, signed JWT sessions, server-side bcrypt admin-password verification, admin overview, seven-day single-use access codes and protected media catalog CRUD for films, series, seasons and episodes.
- Database: PostgreSQL migrations `001_initial`, `002_media_catalog` and `003_movie_stream`; media hierarchy uses foreign keys, uniqueness constraints, publication flags and HTTPS-only episode stream URL validation.
- Android admin: hidden password-gated dashboard supports creating films/series, publishing/unpublishing and deleting catalog entries. Season/episode management endpoints exist but their Android editor remains pending. The regular user interface no longer relies on bundled sample-film records.
- Tests: Node built-in test runner covering signed token guards, access-code binding/single-use/expiry window, admin session role boundaries and account login after an API restart. CI provisions PostgreSQL 16 for these tests.
- CI: GitHub Actions workflows for Android debug APK and backend tests. The Android workflow now requires the repository Actions variable `LOOTI_API_BASE_URL` and refuses to publish a debug APK if it is absent or not HTTPS.

## Work completed in this development slice

1. Configured the Android API origin through the Gradle property `lootiApiBaseUrl`; it is a non-secret endpoint setting, not a credential. The Android auth screen now validates this setting before creating an HTTP request, preventing an empty-base-URL exception from closing the app. CI requires the HTTPS repository variable `LOOTI_API_BASE_URL`.
2. Added an intentionally hidden admin entry gesture (long-press on the LOOTI wordmark). No admin link or management control is included in public navigation.
3. Added a password prompt that sends the password only to the configured HTTPS backend endpoint `POST /api/admin/session`. No admin password is embedded in the APK.
4. The management screen is entered only after a successful server response containing a signed token. The admin token expires after 30 minutes, is held in memory and discarded on logout, automatic lock or process termination.
5. The management screen fetches real overview and catalog data from protected APIs and supports film/series creation, publication toggles and deletion.
6. Added the versioned `002_media_catalog` migration and admin-only CRUD endpoints for media items, seasons and episodes. Episode stream URLs are returned only from the admin catalog endpoint.
7. Added an integration test covering ordinary-user denial, series/season/episode creation, admin-only stream URL visibility, publication updates and cascading deletion.
8. Connected Android registration/login and six-digit access-code redemption to the backend.
9. Replaced the sample home catalogue with authenticated `GET /api/catalog` data and wired published movie/episode HTTPS sources into Media3 playback. Added series detail screens with season and episode browsing, plus admin UI for season/episode creation and episode deletion.
10. Added client-side handling for missing entitlements, expired sessions, and logout; user tokens remain memory-only.
11. Added automated API tests for wrong/correct admin passwords and rejection of ordinary user tokens from admin overview.
12. Updated this report and README with the actual current limitations.

## Security notes and known limitations

- Hiding management UI is only a presentation rule. Backend authorization is independently enforced by `requireAuth` and `requireAdmin`.
- Admin JWT revocation is not implemented. Logout/automatic lock discards the client copy; a copied token remains valid until its 30-minute expiry.
- User accounts and access codes now use PostgreSQL tables created by the versioned migration `backend/migrations/001_initial.sql`. Passwords remain bcrypt hashes; access codes are stored as SHA-256 digests and redeemed with a conditional database update inside a transaction, preventing concurrent reuse. `DATABASE_URL` is mandatory and production startup refuses a missing/non-PostgreSQL database URL. Backups, restore drills, migration rollback strategy and managed-database operations are still required before production.
- Admin media APIs exist for film/series/season/episode CRUD and the Android dashboard currently manages film/series only. The Android season/episode editor, series episode navigation, media-source proxy/signing, chat, Telegram, analytics, push notifications and download management are not implemented. User entitlement checks are enforced at the catalogue API, but robust per-request media authorization/proxying still needs design.
- The home/search catalogue reads the backend feed. Series detail screens now list published seasons and episodes; episodes with HTTPS sources can launch Media3 playback.
- The current player consumes the HTTPS stream URL returned by the entitled catalogue API and starts Media3 playback. Playback of real authorized test streams, HLS edge cases, DASH, VLC and WebView source handling have not yet been verified. User tokens are memory-only and do not survive process termination.

## Build and test evidence

- The earlier baseline commit `36414196caf4de4f793f76c41d3ca806887eea0e` has a successful Android debug workflow.
- The backend workflow provisions PostgreSQL 16 and runs the API tests against it, including protected admin CRUD, public access-code gating and movie/episode stream-source visibility. Commit `e0cf9587f5914d5e93cfba08a9962f74ab100c5d` passed both Android debug build and backend CI. The later auth guard and required-URL workflow changes are awaiting their own CI run.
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
2. Add season editing/deletion and episode metadata editing; verify series/episode flows on a physical Android device.
3. Add user entitlement checks and secure media delivery for private content before exposing playback URLs.
4. Add migration rollback/forward-compatibility checks, database backup/restore procedures and production connection monitoring.
5. Add VLC and validate Media3/VLC with authorized media test fixtures.
6. Implement progress/favorites, messaging, Telegram and notification flows.
7. Build the web admin panel and role/permission audit trail.
8. Complete security, performance, device tests and release signing only after original identity is verified.
