# PSJ Community — Cloudflare Worker Refactor Plan

Target service: `psj-community-api-v2`
Firebase project: `psj-community-v2`
Database root: `https://psj-community-v2-default-rtdb.asia-southeast1.firebasedatabase.app`

This is a safe implementation plan for the existing Worker, not a replacement Worker and not a deployment. The original Worker source is not present in this Android repository, so changing its implementation without the exact source would risk removing existing login, password-reset, registration, or admin behavior. Keep the production Worker untouched until the source is available in a controlled code workspace.

## 1. Required invariants

- Never change the Firebase project or RTDB root as part of this refactor.
- Never introduce a `/psj/` prefix; the existing data is at the database root.
- Preserve all existing accounts, member records, registration requests, and profile-change history.
- Treat `members/active/{memberId}` as the canonical active-profile location.
- Treat `members/{memberId}` as the member master record.
- Treat `accounts/{uid}` as the account-to-member/role binding.
- Keep legacy path reads only as explicit compatibility fallbacks; never let stale legacy records override a valid canonical active profile.
- Never auto-migrate or delete legacy records.
- Never create a second Auth user or member ID on a retry.
- Never grant privilege based only on Android UI state or caller-supplied role/member ID.

## 2. Action router

Replace catch-all routing with a strict allowlist built from the existing client contract. The following action families are known from the current app/Worker integration and must be preserved where currently implemented:

- Member authentication and password reset.
- Registration approval/provisioning.
- Admin management (`manageAdmin`).
- Approved member email change (`approveMemberEmailChange`).

Before implementation, extract every exact action string and request/response field from the existing Worker and Android callers. Unknown actions must return HTTP 400 with a generic `UNKNOWN_ACTION` response; they must never fall through to registration approval.

## 3. Authorization

For every privileged action:
1. Require a valid Firebase ID token in `Authorization: Bearer <token>`.
2. Verify the token signature/issuer/audience and expiration through Firebase Auth verification.
3. Verify the Auth user is not disabled.
4. Verify the caller UID is the configured Super Admin UID for Super Admin-only actions.
5. Verify `accounts/{uid}` exists, is active, and has the expected role.
6. Do not accept role, UID, member ID, or organization ID as proof of authorization when supplied only in the request body.

For member actions, bind the authenticated UID to `accounts/{uid}` and its `memberId`. Do not trust a caller-supplied member ID without checking this binding.

## 4. Member lookup and canonical paths

Lookup order:
1. `members/active/{memberId}` — canonical active profile.
2. Validate `accounts/{uid}` binding and active status where UID is available.
3. `members/{memberId}` — fallback only if status is active and the account binding is consistent.
4. Legacy `active/{memberId}` or `member/{memberId}` — read-only compatibility fallback only, with explicit consistency checks.

Writes from new code must target canonical paths. Do not dual-write legacy paths unless a documented compatibility consumer demonstrably requires it. If canonical and legacy records conflict, return a conflict and log a correlation ID; do not silently choose stale data.

## 5. Registration approval: idempotency and recovery

Registration status lifecycle:
`pending` → `pending_admin` → `pending_superadmin` → `provisioning` → `approved`

Rejection must be terminal for that request unless an explicit resubmission flow exists.

Provisioning algorithm requirements:
- Claim a request with ETag/conditional update.
- Store a unique `provisioningId`, `provisioningOwner`, `provisioningAt`, and lease expiry.
- If an unexpired lease exists, reject a concurrent approval with HTTP 409.
- If a lease expires, recover the same provisioning attempt; do not create a new member ID or Auth user.
- Persist the reserved member ID and Auth UID on the request as soon as they are known.
- Before creating Auth, search/validate whether the request already has a provisioned UID.
- Before writing member/account records, verify no conflicting UID or member ID is already assigned to another person.
- Write the canonical member master, active profile, and account binding consistently.
- Mark the registration approved only after all required records are verified.
- If any step fails, leave a recoverable provisioning state with a safe error code; do not mark approved prematurely.

## 6. Race-safe member ID allocation

The existing read-highest-then-increment approach is not safe under concurrent approvals.

Use a dedicated counter/lock node updated using RTDB ETag compare-and-swap:
- Read counter and ETag.
- Compute next ID.
- Conditional PUT using `If-Match`.
- On HTTP 412, retry with a bounded retry count.
- Before reservation, scan/validate all known member ID locations: `members`, `members/active`, legacy `member`, and legacy `active`.
- Keep reserved IDs attached to the registration request so retries reuse the same ID.
- Do not backfill or renumber existing IDs.

Counter initialization must be a separate reviewed migration/preparation step. Do not initialize it automatically in production during an ordinary approval.

## 7. Email change approval

The current Android caller must be aligned with a request-specific API. A safe approval request must include:
- `memberId`
- `requestId`
- Firebase ID token in Authorization header

Worker must:
- Verify Super Admin authorization.
- Load exactly `profileChanges/{memberId}/{requestId}`, or explicitly handle a documented legacy-direct request only when it is still pending and unambiguous.
- Confirm request type is `profile_update`, status is `pending`, and requested email exists in the request's `changes`.
- Confirm member/account linkage.
- Reject if email is already owned by another Auth user.
- Update Auth email and canonical database email with a recoverable state.
- Mark that exact request reviewed; never approve a different request based only on member ID and email.
- Preserve legacy approved record PSJ-006 unchanged.

Do not interpret an already-approved legacy record as a new pending email request.

## 8. Admin management

- Keep the maximum active admin count at the configured policy limit.
- Resolve admin membership from canonical account/member records, with a documented compatibility fallback.
- Enforce the Super Admin-only grant/revoke policy on the server.
- Use ETag lock/compare-and-swap and verify lock ownership immediately before commit.
- Ensure lock lease cannot expire while an operation is still allowed to commit.
- Do not let a fixed historical admin UID accidentally become the only dynamic-admin authorization rule if the product policy is role-based.
- Keep the special PSJ-006 account role and the Super Admin UID distinction intact.

## 9. HTTP, validation, and abuse controls

- Enforce JSON content type and a conservative request body size limit.
- Validate action-specific required fields, lengths, allowed values, and email/member ID formats.
- Normalize email and member IDs consistently.
- Use generic client-facing error messages; never return internal Firebase/Auth diagnostic codes, token fragments, or service-account details.
- Generate a correlation ID and keep diagnostic detail in server logs only.
- Use appropriate status codes: 400 malformed input, 401 unauthenticated, 403 forbidden, 404 unknown resource/action where appropriate, 409 conflict, 429 rate limited, 500 internal failure.
- Add Cloudflare rate limiting for login/reset/registration endpoints and test it after deployment. Do not claim it is active before configuration is applied.
- Keep CORS restricted to known app/web origins if browser clients require it. CORS is not an authorization mechanism.
- Keep service-account credentials only in Worker secrets; never commit them to GitHub.

## 10. Required test matrix before deployment

| Scenario | Expected result |
|---|---|
| Unknown action | Rejected; never invokes registration approval |
| Missing/invalid/expired ID token | 401 |
| Valid member token with another memberId | 403 |
| Non-Super Admin calls manageAdmin | 403 |
| Super Admin account disabled/inactive | 403 |
| Canonical active profile conflicts with stale legacy profile | Canonical wins; conflict is logged if account binding disagrees |
| Two simultaneous approvals | One reservation succeeds; the other retries or receives 409; no duplicate ID |
| Retry after Auth user creation but before RTDB commit | Reuses same UID/member ID; no duplicate Auth user |
| Expired provisioning lease | Same request safely resumes |
| Email request ID does not match member | Rejected |
| Email request already approved/rejected | Rejected; no Auth email mutation |
| Requested email belongs to another Auth user | 409 |
| Legacy direct profile record already approved | Preserved; not reprocessed |
| Nested profile request pending | Exact request can be reviewed |
| Oversized or malformed JSON | 400/413 |
| Login/reset rate threshold exceeded | 429 |
| Firebase write fails mid-provisioning | Recoverable state; not falsely marked approved |

## 11. Release gates

Do not deploy until all gates pass:
- Exact Worker source has been reviewed and refactored without removing existing public API actions.
- Automated tests pass.
- Staging Firebase tests pass, including concurrency and partial-failure recovery.
- Android request payloads match the Worker contract.
- Firebase Rules are separately reviewed against every Android-used path.
- APK build succeeds and critical login/registration/profile/admin flows are smoke-tested.
- Owner explicitly approves production Worker deployment and any Firebase Rules change.

## 12. Explicitly not done

- No Worker source was changed because it is not stored in this Android repository.
- No production Worker deployment was performed.
- No Firebase Rules or RTDB data were changed.
- No member/account records were migrated.
- No branch was merged into `main`.
