# PSJ Community — Worker & Firebase Safety Audit

Status: preparation/audit only. This document does not change Firebase data, Firebase Rules, Cloudflare Worker production, or the main branch.

## Confirmed production schema (from owner-provided inspection)

Realtime Database root:
- `accounts`
- `app_config`
- `attendance`
- `documentation`
- `events`
- `kas`
- `kasbon_pribadi`
- `members`
- `profileChanges`
- `registrationRequests`
- `resignationRequests`

The database root is the project root; do not add a `/psj/` prefix.

Important compatibility facts:
- Canonical active member profiles are stored under `members/active/{memberId}`.
- Member master records also exist under `members/{memberId}`.
- Account records are stored under `accounts/{uid}`.
- New profile requests are written as `profileChanges/{memberId}/{requestId}`.
- Legacy profile records may be stored directly as `profileChanges/{memberId}` with sibling `status`, `changes`, and review metadata. Preserve these records; do not migrate or rewrite them automatically.
- Registration approval history is stored under `registrationRequests/{requestId}`. Existing approved registration PSJ-042 must remain intact.

## High-priority Worker findings

1. **Explicit action routing required.** Unknown actions must return an error. They must never fall through into registration approval.
2. **Canonical profile path priority.** Member lookup must prefer `members/active/{memberId}`; legacy paths are fallback-only and must be validated against the linked account and active status.
3. **One canonical write schema.** New approvals should write canonical `members/{memberId}` and `members/active/{memberId}` plus `accounts/{uid}` consistently. Do not silently overwrite conflicting records.
4. **Member ID allocation must be concurrency-safe.** A read-highest-then-increment routine is race-prone. Use an ETag compare-and-swap counter/lock and check all canonical and legacy ID locations before reserving.
5. **Registration provisioning needs a recoverable lease.** A stuck `provisioning` request must be recoverable after a lease expires, with owner/request identity and idempotent retries.
6. **Auth + RTDB are not one transaction.** If Auth user creation succeeds and database writes fail, retain a recoverable provisioning state and safely resume; do not create another Auth user on retry.
7. **Email change approval must bind to a specific pending request.** Require member ID + request ID, verify the request is pending and contains the requested email, then consume/mark that request atomically with the database update as far as the available services allow.
8. **Super Admin checks need server-side account validation.** Verify Firebase ID token, exact permitted UID, non-disabled Auth user, and active `accounts/{uid}` role/status before privileged operations.
9. **Do not expose internal login diagnostics.** Return generic client errors and log a correlation ID server-side.
10. **Use Authorization headers for bearer tokens.** Do not put OAuth access tokens in query strings.
11. **Validate all request bodies.** Enforce JSON content type, request-size limit, action-specific schema, field allowlists, and normalized member IDs/emails.
12. **Use correct HTTP status codes.** Distinguish malformed input, unauthenticated, forbidden, conflict, rate-limited, and internal failures.
13. **Protect reset/login endpoints.** Add configured edge rate limits and abuse controls; do not claim these controls are active until deployed and tested.
14. **Lock leases must be safe for long operations.** Renew or verify lock ownership before commit; a stale lock owner must not write after lease takeover.

## Android / Rules alignment risks

- UI role checks are not a security boundary. RTDB Rules and Worker authorization must enforce every privileged write.
- Some Android repositories hardcode the fixed PSJ Admin UID rather than resolving active admin role dynamically.
- Emergency report updates and notification read-state operations need UID/member ownership checks in Rules.
- Public registration creation needs abuse protection.
- Every Android-used database path must be enumerated before final Rules are authored; root deny rules will deny paths that have no explicit grant.
- RTDB parent grants cascade to descendants; child rules cannot revoke a parent grant.

## Safe implementation order

1. Keep the current profile compatibility work isolated on `safety/worker-refactor-plan` until review is complete.
2. Add automated tests for legacy-direct and request-ID profile records, including approved/rejected records and email-change requests.
3. Refactor Worker routing, authorization, canonical path selection, idempotent registration, ID allocation, and email-change request binding in a separate non-production branch.
4. Validate the Worker against a staging Firebase project and test duplicate/concurrent approvals and partial failures.
5. Inventory all Android database paths and write a proposed Rules file for review.
6. Build and test the APK.
7. Only after explicit owner approval: merge, deploy Worker, and publish Firebase Rules.

## Not performed

- No production Firebase reads/writes or migrations were initiated by this audit.
- No Firebase Rules were changed or deployed.
- No Cloudflare Worker was deployed or modified.
- No branch was merged into `main`.
- GitHub Actions Android CI passed for the current baseline commit `15930ccde8c7f19b82e977fc6dbb1c8d76a33fd0`: `:app:assembleDebug` and `:app:testDebugUnitTest` both succeeded in PR and push runs. The CI Firebase configuration is a placeholder, so this is compile/unit-test evidence only—not a production-configured APK, Firebase integration test, emulator/device test, or release validation.
- The current unit-test suite contains only the default arithmetic smoke test; profile compatibility parsing and approval behavior do not yet have dedicated automated tests.
- A follow-up guard was added to prevent a synthetic `legacy-direct` marker from being sent to the Worker as if it were a real email-change request ID. That guard still requires CI verification.
