// Notification integration deployment validation.
// ============================================================
// PSJ COMMUNITY V2
// CLOUDFLARE WORKER — COMPLETE REPLACEMENT
//
// Actions:
// 1. memberLogin
// 2. memberPasswordReset
// 3. manageAdmin
// 4. approveMemberEmailChange
// 5. Registration approval (registrationId + note)
//
// Firebase RTDB: DIRECT ROOT
// Canonical member path: /members/active/{memberId}
//
// Required Cloudflare settings:
// FIREBASE_SERVICE_ACCOUNT_JSON (Secret)
// FIREBASE_API_KEY              (Variable or Secret)
// ============================================================

const PROJECT_ID = "psj-community-v2";

const DB_URL =
  "https://psj-community-v2-default-rtdb.asia-southeast1.firebasedatabase.app";

const SUPER_ADMIN_UID =
  "3PAhthNZ12V4c3kIIh2fN4DacYF3";

const PSJ006_ADMIN_UID =
  "UeCyjzZDMfee8abpngslBfnwRev2";

const PSJ006_MEMBER_ID = "PSJ-006";

const MEMBER_ID_PREFIX = "PSJ-";

const LOCK_LEASE_MS = 120000;

const PROVISIONING_LEASE_MS = 300000;

const MAX_BODY_SIZE = 64 * 1024;

const ALLOWED_MEMBER_STATUSES = [
  "active",
  "aktif"
];

const GOOGLE_TOKEN_URL =
  "https://oauth2.googleapis.com/token";

const IDENTITY_TOOLKIT =
  "https://identitytoolkit.googleapis.com/v1";

const encoder = new TextEncoder();

let cachedAccessToken = null;
let cachedAccessTokenExpiry = 0;
let cachedServiceAccount = null;


// ============================================================
// RESPONSE HELPERS
// ============================================================

function jsonResponse(data, status = 200, extraHeaders = {}) {
  return new Response(JSON.stringify(data), {
    status,
    headers: {
      "Content-Type": "application/json; charset=utf-8",
      "Cache-Control": "no-store",
      "Access-Control-Allow-Origin": "*",
      "Access-Control-Allow-Methods": "POST, OPTIONS",
      "Access-Control-Allow-Headers":
        "Content-Type, Authorization, X-Firebase-ID-Token",
      ...extraHeaders
    }
  });
}

function success(data = {}) {
  return jsonResponse({
    success: true,
    ...data
  });
}

function failure(message, status = 400, code = "REQUEST_ERROR") {
  return jsonResponse({
    success: false,
    message,
    code
  }, status);
}

function randomId() {
  return crypto.randomUUID();
}

function now() {
  return Date.now();
}

function cleanString(value, max = 500) {
  if (typeof value !== "string") return "";

  return value.trim().slice(0, max);
}

function normalizeMemberId(value) {
  return cleanString(value, 20).toUpperCase();
}

function validMemberId(value) {
  return /^PSJ-\d{3}$/.test(value);
}

function validRegistrationId(value) {
  return typeof value === "string" &&
    value.length > 0 &&
    value.length <= 200 &&
    /^[A-Za-z0-9_-]+$/.test(value);
}

function normalizeEmail(value) {
  return cleanString(value, 254).toLowerCase();
}

function validEmail(value) {
  return /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(value);
}

function base64url(bytes) {
  let binary = "";

  for (const byte of bytes) {
    binary += String.fromCharCode(byte);
  }

  return btoa(binary)
    .replace(/\+/g, "-")
    .replace(/\//g, "_")
    .replace(/=+$/g, "");
}

function base64urlText(value) {
  return base64url(encoder.encode(value));
}

// ============================================================
// SERVICE ACCOUNT
// ============================================================

function getServiceAccount(env) {
  if (cachedServiceAccount) {
    return cachedServiceAccount;
  }

  if (!env.FIREBASE_SERVICE_ACCOUNT_JSON) {
    throw new Error("Firebase service account belum dikonfigurasi.");
  }

  let account;

  try {
    account = JSON.parse(env.FIREBASE_SERVICE_ACCOUNT_JSON);
  } catch {
    throw new Error("Konfigurasi Firebase service account tidak valid.");
  }

  if (
    !account.client_email ||
    !account.private_key ||
    !account.project_id
  ) {
    throw new Error("Data service account tidak lengkap.");
  }

  if (account.project_id !== PROJECT_ID) {
    throw new Error("Project Firebase tidak sesuai.");
  }

  cachedServiceAccount = account;

  return account;
}

async function importPrivateKey(pem) {
  const clean = pem
    .replace(/-----BEGIN PRIVATE KEY-----/g, "")
    .replace(/-----END PRIVATE KEY-----/g, "")
    .replace(/\s/g, "");

  const binary = atob(clean);

  const bytes = new Uint8Array(binary.length);

  for (let i = 0; i < binary.length; i++) {
    bytes[i] = binary.charCodeAt(i);
  }

  return crypto.subtle.importKey(
    "pkcs8",
    bytes.buffer,
    {
      name: "RSASSA-PKCS1-v1_5",
      hash: "SHA-256"
    },
    false,
    ["sign"]
  );
}

async function signJwt(payload, serviceAccount) {
  const header = {
    alg: "RS256",
    typ: "JWT"
  };

  const encodedHeader = base64urlText(
    JSON.stringify(header)
  );

  const encodedPayload = base64urlText(
    JSON.stringify(payload)
  );

  const unsigned =
    encodedHeader + "." + encodedPayload;

  const key = await importPrivateKey(
    serviceAccount.private_key
  );

  const signature = await crypto.subtle.sign(
    "RSASSA-PKCS1-v1_5",
    key,
    encoder.encode(unsigned)
  );

  return unsigned + "." + base64url(
    new Uint8Array(signature)
  );
}


// ============================================================
// GOOGLE OAUTH ACCESS TOKEN
// ============================================================

async function getGoogleAccessToken(env) {
  if (
    cachedAccessToken &&
    cachedAccessTokenExpiry > now() + 60000
  ) {
    return cachedAccessToken;
  }

  const serviceAccount = getServiceAccount(env);

  const issuedAt = Math.floor(now() / 1000);

  const assertion = await signJwt({
    iss: serviceAccount.client_email,
    scope:
      "https://www.googleapis.com/auth/userinfo.email " +
      "https://www.googleapis.com/auth/firebase.database " +
      "https://www.googleapis.com/auth/firebase.messaging " +
      "https://www.googleapis.com/auth/identitytoolkit",
    aud: GOOGLE_TOKEN_URL,
    iat: issuedAt,
    exp: issuedAt + 3600
  }, serviceAccount);

  const response = await fetch(GOOGLE_TOKEN_URL, {
    method: "POST",
    headers: {
      "Content-Type": "application/x-www-form-urlencoded"
    },
    body: new URLSearchParams({
      grant_type:
        "urn:ietf:params:oauth:grant-type:jwt-bearer",
      assertion
    })
  });

  const data = await response.json();

  if (!response.ok || !data.access_token) {
    throw new Error("Gagal memperoleh akses Firebase.");
  }

  cachedAccessToken = data.access_token;

  cachedAccessTokenExpiry =
    now() + Number(data.expires_in || 3600) * 1000;

  return cachedAccessToken;
}


// ============================================================
// FIREBASE REALTIME DATABASE
// ============================================================

function dbUrl(path) {
  const safePath = path
    .split("/")
    .filter(Boolean)
    .map(encodeURIComponent)
    .join("/");

  // RTDB root harus memakai "/.json", bukan ".json" yang menempel pada hostname.
  return DB_URL + "/" + (safePath ? safePath : "") + ".json";
}

async function dbRequest(
  env,
  path,
  method = "GET",
  body = undefined,
  options = {}
) {
  const token = await getGoogleAccessToken(env);

  const headers = {
    "Authorization": "Bearer " + token
  };

  if (body !== undefined) {
    headers["Content-Type"] = "application/json";
  }

  if (options.etag) {
    headers["X-Firebase-ETag"] = "true";
  }

  if (options.ifMatch) {
    headers["If-Match"] = options.ifMatch;
  }

  const response = await fetch(dbUrl(path), {
    method,
    headers,
    body: body === undefined
      ? undefined
      : JSON.stringify(body)
  });

  const text = await response.text();

  let data = null;

  if (text) {
    try {
      data = JSON.parse(text);
    } catch {
      data = text;
    }
  }

  if (!response.ok) {
    const firebaseReason =
      typeof data?.error === "string"
        ? data.error
        : typeof data?.error?.message === "string"
          ? data.error.message
          : "Firebase tidak memberikan detail alasan.";

    const error = new Error(
      "Firebase database request gagal pada path: " + path
    );

    error.status = response.status;
    error.firebasePath = path;
    error.firebaseReason = firebaseReason
      .replace(/[\r\n\t]+/g, " ")
      .slice(0, 180);

    throw error;
  }

  return {
    data,
    etag: response.headers.get("ETag")
  };
}

async function dbGet(env, path) {
  const result = await dbRequest(
    env,
    path,
    "GET"
  );

  return result.data;
}

async function dbGetWithEtag(env, path) {
  return dbRequest(
    env,
    path,
    "GET",
    undefined,
    { etag: true }
  );
}

async function dbPut(env, path, data) {
  return dbRequest(
    env,
    path,
    "PUT",
    data
  );
}

async function dbPatch(env, path, data) {
  return dbRequest(
    env,
    path,
    "PATCH",
    data
  );
}

async function dbDelete(env, path) {
  return dbRequest(
    env,
    path,
    "DELETE"
  );
}

async function dbConditionalPut(
  env,
  path,
  data,
  etag
) {
  return dbRequest(
    env,
    path,
    "PUT",
    data,
    { ifMatch: etag }
  );
}


/**
 * Fixed-window rate limiter stored in RTDB and updated with ETag CAS.
 * Returns false closed if the limit store cannot be safely updated.
 */
async function consumeRateLimit(env, key, maxAttempts, windowMs) {
  const digest = await crypto.subtle.digest(
    "SHA-256",
    encoder.encode(key)
  );
  const safeKey = base64url(new Uint8Array(digest));
  const path = "_systemRateLimits/" + safeKey;

  for (let attempt = 0; attempt < 6; attempt++) {
    const current = await dbGetWithEtag(env, path);
    const timestamp = now();
    const record = current.data &&
      typeof current.data === "object"
      ? current.data
      : {};

    const resetAt = Number(record.resetAt || 0);
    const activeWindow = resetAt > timestamp;
    const count = activeWindow
      ? Number(record.count || 0)
      : 0;

    if (count >= maxAttempts) {
      return {
        allowed: false,
        retryAfter: Math.max(1, Math.ceil((resetAt - timestamp) / 1000))
      };
    }

    const next = {
      count: count + 1,
      resetAt: activeWindow ? resetAt : timestamp + windowMs,
      updatedAt: timestamp
    };

    try {
      await dbConditionalPut(
        env,
        path,
        next,
        current.etag || "null_etag"
      );
      return { allowed: true, retryAfter: 0 };
    } catch (error) {
      if (error.status !== 412) throw error;
    }
  }

  // Fail closed if concurrent updates prevent a reliable decision.
  return { allowed: false, retryAfter: 60 };
}


// ============================================================
// FIREBASE AUTH REST HELPERS
// ============================================================

function requireApiKey(env) {
  if (!env.FIREBASE_API_KEY) {
    throw new Error("FIREBASE_API_KEY belum dikonfigurasi.");
  }

  return env.FIREBASE_API_KEY;
}

async function identityRequest(
  env,
  endpoint,
  body,
  options = {}
) {
  const apiKey = requireApiKey(env);

  const headers = {
    "Content-Type": "application/json"
  };

  if (options.idToken) {
    headers.Authorization = "Bearer " + options.idToken;
  }

  const response = await fetch(
    IDENTITY_TOOLKIT + "/" + endpoint +
      "?key=" + encodeURIComponent(apiKey),
    {
      method: "POST",
      headers,
      body: JSON.stringify(body)
    }
  );

  const data = await response.json().catch(() => ({}));

  if (!response.ok) {
    const error = new Error(
      data?.error?.message || "Firebase Authentication gagal."
    );

    error.status = response.status;
    error.firebaseCode = data?.error?.message || "";

    throw error;
  }

  return data;
}

async function signInWithPassword(env, email, password) {
  return identityRequest(
    env,
    "accounts:signInWithPassword",
    {
      email,
      password,
      returnSecureToken: true
    }
  );
}

async function createAuthUser(env, email) {
  const temporaryPassword =
    base64url(crypto.getRandomValues(new Uint8Array(32))) +
    "aA1!";

  return identityRequest(
    env,
    "accounts:signUp",
    {
      email,
      password: temporaryPassword,
      returnSecureToken: true
    }
  );
}

// Find an existing Firebase Authentication identity by its exact email.
// This does not modify Authentication or create/link an account.
async function findAuthUserByEmail(env, email) {
  // Email-based account lookup is an administrative operation. Firebase
  // requires a Google OAuth credential with firebaseauth.users.get for
  // email[] queries; a public API key alone causes MISSING_ID_TOKEN.
  const accessToken = await getGoogleAccessToken(env);
  const response = await fetch(
    IDENTITY_TOOLKIT + "/projects/" + encodeURIComponent(PROJECT_ID) + "/accounts:lookup",
    {
      method: "POST",
      headers: {
        "Authorization": "Bearer " + accessToken,
        "Content-Type": "application/json"
      },
      body: JSON.stringify({ email: [normalizeEmail(email)] })
    }
  );
  const result = await response.json().catch(() => ({}));
  if (!response.ok) {
    const error = new Error(
      result?.error?.message || "Pemeriksaan email Firebase Authentication gagal."
    );
    error.status = response.status;
    error.firebaseCode = result?.error?.message || "";
    throw error;
  }
  const matches = Array.isArray(result.users) ? result.users : [];
  const exact = matches.filter(user =>
    normalizeEmail(user.email) === normalizeEmail(email)
  );
  if (exact.length > 1) {
    const error = new Error("Ditemukan lebih dari satu identitas Authentication untuk email ini.");
    error.status = 409;
    throw error;
  }
  return exact[0] || null;
}

// Reuse an existing Auth UID only after exact-email lookup. If no identity
// exists, create one; handle a concurrent EMAIL_EXISTS by looking it up again.
async function getOrCreateAuthIdentity(env, email) {
  let existing = await findAuthUserByEmail(env, email);
  if (existing) return { localId: existing.localId, email: normalizeEmail(existing.email), created: false };

  try {
    const created = await createAuthUser(env, email);
    if (!created.localId || normalizeEmail(created.email) !== normalizeEmail(email)) {
      const error = new Error("Identitas Authentication baru tidak cocok dengan email pendaftaran.");
      error.status = 409;
      throw error;
    }
    return { ...created, created: true };
  } catch (error) {
    if (!String(error.firebaseCode || error.message || "").toUpperCase().includes("EMAIL_EXISTS")) throw error;
    existing = await findAuthUserByEmail(env, email);
    if (!existing) throw error;
    return { localId: existing.localId, email: normalizeEmail(existing.email), created: false };
  }
}

async function sendPasswordReset(env, email) {
  return identityRequest(
    env,
    "accounts:sendOobCode",
    {
      requestType: "PASSWORD_RESET",
      email
    }
  );
}

async function deleteAuthUser(env, idToken) {
  if (!idToken) return;

  try {
    await identityRequest(
      env,
      "accounts:delete",
      {},
      { idToken }
    );
  } catch {
    // Best-effort compensation.
  }
}

async function lookupIdToken(env, idToken) {
  return identityRequest(
    env,
    "accounts:lookup",
    { idToken }
  );
}


// ============================================================
// FIREBASE AUTH ADMIN UPDATE
// ============================================================

async function adminUpdateAuthEmail(
  env,
  uid,
  email
) {
  const token = await getGoogleAccessToken(env);

  const url =
    "https://identitytoolkit.googleapis.com/v1/projects/" +
    encodeURIComponent(PROJECT_ID) +
    "/accounts:update";

  const response = await fetch(url, {
    method: "POST",
    headers: {
      "Authorization": "Bearer " + token,
      "Content-Type": "application/json"
    },
    body: JSON.stringify({
      localId: uid,
      email,
      emailVerified: false
    })
  });

  const data = await response.json().catch(() => ({}));

  if (!response.ok) {
    throw new Error(
      data?.error?.message ||
      "Gagal memperbarui email Authentication."
    );
  }

  return data;
}


// ============================================================
// FIREBASE CUSTOM TOKEN
// ============================================================

async function createCustomToken(env, uid) {
  const serviceAccount = getServiceAccount(env);

  const issuedAt = Math.floor(now() / 1000);

  const payload = {
    iss: serviceAccount.client_email,
    sub: serviceAccount.client_email,
    aud:
      "https://identitytoolkit.googleapis.com/" +
      "google.identity.identitytoolkit.v1.IdentityToolkit",
    iat: issuedAt,
    exp: issuedAt + 3600,
    uid
  };

  return signJwt(payload, serviceAccount);
}


// ============================================================
// MEMBER LOOKUP
// ============================================================

async function getActiveMember(env, memberId) {
  const paths = [
    "members/active/" + memberId,
    "member/active/" + memberId,
    "active/" + memberId,
    "member/" + memberId,
    "members/" + memberId,
    "members/aktif/" + memberId
  ];

  for (const path of paths) {
    const data = await dbGet(env, path);

    if (data && typeof data === "object") {
      return {
        data,
        path
      };
    }
  }

  return null;
}

function memberIsActive(member) {
  if (!member) return false;

  if (member.aktif === false) return false;

  const status = cleanString(
    member.status || "active",
    30
  ).toLowerCase();

  return ALLOWED_MEMBER_STATUSES.includes(status);
}

async function getAllAccounts(env) {
  const accounts = await dbGet(env, "accounts");

  return accounts && typeof accounts === "object"
    ? accounts
    : {};
}

async function findAccountByMemberId(env, memberId) {
  const accounts = await getAllAccounts(env);
  const matches = [];

  for (const [uid, account] of Object.entries(accounts)) {
    if (
      account &&
      typeof account === "object" &&
      normalizeMemberId(account.memberId) === memberId
    ) {
      matches.push({ uid, account });
    }
  }

  if (matches.length > 1) {
    const error = new Error(
      "Pemetaan akun anggota ganda. Sinkronisasi dihentikan."
    );
    error.status = 409;
    throw error;
  }

  if (matches.length === 0) return null;

  const match = matches[0];

  if (
    (memberId === PSJ006_MEMBER_ID && match.uid !== PSJ006_ADMIN_UID) ||
    (memberId !== PSJ006_MEMBER_ID && match.uid === PSJ006_ADMIN_UID)
  ) {
    const error = new Error(
      "Pemetaan UID dan ID anggota tidak sesuai."
    );
    error.status = 409;
    throw error;
  }

  return match;
}


// ============================================================
// TOKEN VERIFICATION
// ============================================================

async function verifyUserToken(env, request, body = {}) {
  const authorization =
    request.headers.get("Authorization") || "";
  const bearerToken = /^Bearer\s+/i.test(authorization)
    ? authorization.replace(/^Bearer\s+/i, "").trim()
    : "";
  const customHeaderToken = cleanString(
    request.headers.get("X-Firebase-ID-Token") || "",
    10000
  );
  // Android mengirim token melalui tiga nama jalur. Nilainya tetap
  // diverifikasi ke Firebase Auth sebelum role/UID dipercaya.
  const bodyToken = cleanString(
    body?.idToken || body?.id_token || body?.token || "",
    10000
  );
  // Periksa setiap jalur secara mandiri. Jangan biarkan header Authorization
  // yang kosong/rusak menghalangi token valid dari header cadangan atau JSON body.
  const tokenCandidates = [
    { source: "Authorization", token: bearerToken },
    { source: "X-Firebase-ID-Token", token: customHeaderToken },
    { source: "JSON-body", token: bodyToken }
  ].filter((candidate, index, all) =>
    candidate.token &&
    all.findIndex(item => item.token === candidate.token) === index
  );

  if (tokenCandidates.length === 0) {
    const bodyKeys = body && typeof body === "object"
      ? Object.keys(body).filter(key => /token/i.test(key)).join(",") || "none"
      : "unavailable";
    const error = new Error(
      "MISSING_ID_TOKEN_DIAGNOSTIC | Authorization=" + (bearerToken ? "present" : "empty") +
      " | X-Firebase-ID-Token=" + (customHeaderToken ? "present" : "empty") +
      " | tokenBodyFields=" + bodyKeys
    );
    error.status = 401;
    throw error;
  }

  let verifiedUser = null;
  let lastLookupError = null;
  let acceptedSource = "";
  for (const candidate of tokenCandidates) {
    try {
      const result = await lookupIdToken(env, candidate.token);
      const user = result.users?.[0];
      if (user && !user.disabled) {
        verifiedUser = user;
        acceptedSource = candidate.source;
        break;
      }
      lastLookupError = new Error("Sesi login tidak valid.");
      lastLookupError.status = 401;
    } catch (lookupError) {
      lastLookupError = lookupError;
    }
  }

  if (!verifiedUser) {
    const firebaseCode = cleanString(
      lastLookupError?.firebaseCode || lastLookupError?.message || "unknown",
      100
    );
    if (firebaseCode.toUpperCase().includes("MISSING_ID_TOKEN")) {
      const error = new Error(
        "FIREBASE_AUTH_TOKEN_DIAGNOSTIC | sources=" +
        tokenCandidates.map(item => item.source).join(",") +
        " | tokenLength=" + tokenCandidates[0].token.length +
        " | firebaseCode=" + firebaseCode
      );
      error.status = 401;
      throw error;
    }
    if (lastLookupError) throw lastLookupError;
    const error = new Error("Sesi login tidak valid.");
    error.status = 401;
    throw error;
  }

  return {
    uid: verifiedUser.localId,
    email: verifiedUser.email || "",
    idToken: tokenCandidates.find(item => item.source === acceptedSource)?.token || tokenCandidates[0].token
  };
}

async function verifySuperAdmin(env, request, body = {}) {
  const user = await verifyUserToken(env, request, body);

  if (user.uid !== SUPER_ADMIN_UID) {
    const error = new Error("Akses hanya untuk Super Admin.");
    error.status = 403;
    throw error;
  }

  // Firebase Auth UID alone is not sufficient: also require the
  // canonical account record to remain explicitly active and super_admin.
  const account = await dbGet(env, "accounts/" + user.uid);
  const role = cleanString(account?.role, 30).toLowerCase();
  const status = cleanString(account?.status, 30).toLowerCase();

  if (!account || role !== "super_admin" || !["active", "aktif"].includes(status)) {
    const error = new Error("Akun Super Admin tidak aktif atau role tidak sesuai.");
    error.status = 403;
    throw error;
  }

  return user;
}


// ============================================================
// MEMBER LOGIN
// ============================================================

async function processMemberLogin(env, body, request) {
  const memberId = normalizeMemberId(body.memberId);
  const password =
    typeof body.password === "string"
      ? body.password
      : "";

  if (!validMemberId(memberId) || !password) {
    return failure(
      "ID anggota atau password tidak valid.",
      400
    );
  }

  const clientIp = request.headers.get("CF-Connecting-IP") || "unknown";
  const loginLimit = await consumeRateLimit(
    env,
    "login:" + memberId + ":" + clientIp,
    8,
    15 * 60 * 1000
  );

  if (!loginLimit.allowed) {
    return failure(
      "Terlalu banyak percobaan login. Coba kembali beberapa saat lagi.",
      429,
      "RATE_LIMITED"
    );
  }

  const found = await getActiveMember(env, memberId);

  if (!found || !memberIsActive(found.data)) {
    return failure(
      "ID anggota atau password tidak valid.",
      401
    );
  }

  const accountFound =
    await findAccountByMemberId(env, memberId);

  if (!accountFound) {
    return failure(
      "Akun anggota belum tersedia. Hubungi Admin.",
      403
    );
  }

  const { uid, account } = accountFound;

  if (
    !account ||
    !account.email ||
    !["active", "aktif"].includes(
      cleanString(account.status, 30).toLowerCase()
    )
  ) {
    return failure(
      "Akun anggota tidak aktif.",
      403
    );
  }

  const role = cleanString(account.role, 30).toLowerCase();

  if (!["member", "admin"].includes(role)) {
    return failure(
      "Akun tidak memiliki hak login anggota.",
      403
    );
  }

  if (
    memberId === PSJ006_MEMBER_ID &&
    uid !== PSJ006_ADMIN_UID
  ) {
    return failure(
      "Pemetaan akun PSJ-006 tidak sesuai.",
      403
    );
  }

  let authResult;

  try {
    authResult = await signInWithPassword(
      env,
      account.email,
      password
    );
  } catch {
    return failure(
      "ID anggota atau password tidak valid.",
      401
    );
  }

  if (authResult.localId !== uid) {
    return failure(
      "Pemetaan akun tidak sesuai.",
      403
    );
  }

  const customToken = await createCustomToken(
    env,
    uid
  );

  return success({
    customToken
  });
}


// ============================================================
// MEMBER PASSWORD RESET
// ============================================================

async function processMemberPasswordReset(env, body, request) {
  const memberId = normalizeMemberId(body.memberId);

  if (!validMemberId(memberId)) {
    return failure("Permintaan tidak valid.", 400);
  }

  const clientIp = request.headers.get("CF-Connecting-IP") || "unknown";
  const resetLimit = await consumeRateLimit(
    env,
    "passwordReset:" + memberId + ":" + clientIp,
    3,
    60 * 60 * 1000
  );

  // Tetap gunakan respons umum agar keberadaan akun tidak bocor.
  if (!resetLimit.allowed) {
    return success({
      message:
        "Jika akun aktif dan email terdaftar, instruksi pengaturan password akan dikirim."
    });
  }

  // Respons dibuat umum agar tidak membocorkan
  // apakah ID atau email anggota terdaftar.

  try {
    const found = await getActiveMember(env, memberId);

    if (found && memberIsActive(found.data)) {
      const account =
        await findAccountByMemberId(env, memberId);

      if (account?.account?.email) {
        const email = normalizeEmail(
          account.account.email
        );

        if (validEmail(email)) {
          await sendPasswordReset(env, email);
        }
      }
    }
  } catch (error) {
    console.error(
      "Password reset internal error:",
      error.message
    );
  }

  return success({
    message:
      "Jika akun aktif dan email terdaftar, instruksi pengaturan password akan dikirim."
  });
}


// ============================================================
// ADMIN MANAGEMENT LOCK
// ============================================================

async function acquireLock(env, lockName) {
  const path = "_systemLocks/" + lockName;

  for (let attempt = 0; attempt < 8; attempt++) {
    const current = await dbGetWithEtag(env, path);

    const currentData = current.data || {};

    if (
      currentData.owner &&
      Number(currentData.expiresAt || 0) > now()
    ) {
      await new Promise(resolve =>
        setTimeout(resolve, 100 + attempt * 100)
      );

      continue;
    }

    const owner = randomId();

    const lock = {
      owner,
      createdAt: now(),
      expiresAt: now() + LOCK_LEASE_MS
    };

    try {
      await dbConditionalPut(
        env,
        path,
        lock,
        current.etag || "null_etag"
      );

      const verify = await dbGet(env, path);

      if (verify?.owner === owner) {
        return {
          path,
          owner
        };
      }
    } catch (error) {
      if (error.status !== 412) {
        throw error;
      }
    }
  }

  throw new Error(
    "Proses administrasi sedang digunakan. Coba kembali."
  );
}

async function releaseLock(env, lock) {
  if (!lock) return;

  try {
    // Baca ETag lalu hapus secara kondisional agar lock milik
    // proses lain tidak ikut terhapus bila lease telah berganti.
    const current = await dbGetWithEtag(env, lock.path);

    if (current.data?.owner === lock.owner && current.etag) {
      await dbRequest(
        env,
        lock.path,
        "DELETE",
        undefined,
        { ifMatch: current.etag }
      );
    }
  } catch (error) {
    // Lock yang gagal dilepas akan kedaluwarsa otomatis.
    if (error.status !== 412) {
      console.error("Lock release error:", error.message);
    }
  }
}


// ============================================================
// ADMIN MANAGEMENT
// ============================================================

async function processManageAdmin(env, body) {
  const operation = cleanString(body.operation, 20)
    .toLowerCase();

  if (!["list", "grant", "revoke"].includes(operation)) {
    return failure("Operasi Admin tidak dikenal.", 400);
  }

  if (operation === "list") {
    const members =
      await dbGet(env, "members/active") || {};

    const accounts = await getAllAccounts(env);
    const accountByMemberId = new Map();

    for (const [uid, account] of Object.entries(accounts)) {
      if (!account || typeof account !== "object") continue;

      const id = normalizeMemberId(account.memberId);
      if (!id) continue;

      if (accountByMemberId.has(id)) {
        return failure(
          "Ditemukan pemetaan akun ganda untuk " + id + ". Perbaiki data akun sebelum mengelola Admin.",
          409
        );
      }

      if (
        (id === PSJ006_MEMBER_ID && uid !== PSJ006_ADMIN_UID) ||
        (id !== PSJ006_MEMBER_ID && uid === PSJ006_ADMIN_UID)
      ) {
        return failure(
          "Pemetaan UID dan ID anggota tidak sesuai. Daftar Admin dihentikan.",
          409
        );
      }

      accountByMemberId.set(id, { uid, account });
    }

    const result = [];

    for (const [memberId, member] of Object.entries(members)) {
      if (!validMemberId(memberId)) continue;

      const accountFound = accountByMemberId.get(memberId);

      const role = accountFound
        ? cleanString(accountFound.account.role, 30)
        : "member";

      result.push({
        memberId,
        name:
          member.name ||
          member.nama ||
          memberId,
        role,
        active: memberIsActive(member)
      });
    }

    // PSJ-006 tetap harus terlihat sebagai Admin.
    if (!result.some(x => x.memberId === PSJ006_MEMBER_ID)) {
      result.push({
        memberId: PSJ006_MEMBER_ID,
        name: "PSJ-006",
        role: "admin",
        active: true
      });
    }

    result.sort((a, b) =>
      a.memberId.localeCompare(b.memberId)
    );

    return success({
      members: result
    });
  }

  const memberId = normalizeMemberId(body.memberId);

  if (!validMemberId(memberId)) {
    return failure("ID anggota tidak valid.", 400);
  }

  if (memberId === PSJ006_MEMBER_ID) {
    return failure(
      "Status Admin tetap PSJ-006 tidak dapat diubah.",
      403
    );
  }

  const lock = await acquireLock(
    env,
    "adminManagement"
  );

  try {
    const found = await getActiveMember(env, memberId);

    if (!found || !memberIsActive(found.data)) {
      return failure(
        "Anggota tidak ditemukan atau tidak aktif.",
        404
      );
    }

    const accountFound =
      await findAccountByMemberId(env, memberId);

    if (!accountFound) {
      return failure(
        "Akun login anggota belum tersedia.",
        404
      );
    }

    const { uid, account } = accountFound;

    const currentRole =
      cleanString(account.role, 30).toLowerCase();
    const accountStatus =
      cleanString(account.status || "active", 30).toLowerCase();

    if (!["active", "aktif"].includes(accountStatus)) {
      return failure(
        "Akun login anggota tidak aktif. Aktifkan akun terlebih dahulu.",
        409
      );
    }

    if (!["member", "admin"].includes(currentRole)) {
      return failure(
        "Role akun tidak valid. Perbaiki data akun sebelum mengubah Admin.",
        409
      );
    }

    if (operation === "grant") {
      if (currentRole === "admin") {
        if (cleanString(found.data.role, 30).toLowerCase() !== "admin") {
          const updatedAt = now();
          await dbPatch(env, "", {
            ["members/active/" + memberId]: {
              ...found.data,
              id: memberId,
              role: "admin",
              updatedAt
            }
          });
        }

        return success({
          message: "Anggota sudah berstatus Admin."
        });
      }

      const updatedAt = now();
      const canonicalMember = {
        ...found.data,
        id: memberId,
        role: "admin",
        updatedAt
      };

      // Migrasikan profil legacy secara utuh ke lokasi kanonis,
      // bukan hanya membuat node role/updatedAt yang parsial.
      await dbPatch(env, "", {
        ["accounts/" + uid + "/role"]: "admin",
        ["accounts/" + uid + "/updatedAt"]: updatedAt,
        ["members/active/" + memberId]: canonicalMember
      });

      return success({
        message: "Hak Admin berhasil diberikan."
      });
    }

    if (operation === "revoke") {
      if (currentRole !== "admin" &&
          cleanString(found.data.role, 30).toLowerCase() !== "admin") {
        return success({
          message: "Anggota bukan Admin."
        });
      }

      const updatedAt = now();
      const canonicalMember = {
        ...found.data,
        id: memberId,
        role: "member",
        updatedAt
      };

      // Pastikan profil legacy tetap utuh saat dipindahkan
      // ke node anggota aktif yang kanonis.
      await dbPatch(env, "", {
        ["accounts/" + uid + "/role"]: "member",
        ["accounts/" + uid + "/updatedAt"]: updatedAt,
        ["members/active/" + memberId]: canonicalMember
      });

      return success({
        message: "Hak Admin berhasil dicabut."
      });
    }

  } finally {
    await releaseLock(env, lock);
  }

  return failure("Operasi tidak berhasil.", 500);
}


// ============================================================
// MEMBER ID COUNTER
// ============================================================

async function getHighestMemberNumber(env) {
  const paths = [
    "members/active",
    "members/private",
    "active",
    "member",
    "members",
    "members/aktif"
  ];

  let highest = 0;

  for (const path of paths) {
    const records = await dbGet(env, path);

    if (!records || typeof records !== "object") {
      continue;
    }

    for (const id of Object.keys(records)) {
      const match = id.match(/^PSJ-(\d{3})$/);

      if (match) {
        highest = Math.max(
          highest,
          Number(match[1])
        );
      }
    }
  }

  return highest;
}

async function reserveNextMemberId(env) {
  const path = "_systemCounters/memberNumber";

  for (let attempt = 0; attempt < 12; attempt++) {
    const current = await dbGetWithEtag(env, path);

    let number = Number(current.data || 0);

    if (!Number.isInteger(number) || number < 0) {
      number = 0;
    }

    // Selalu sinkronkan counter dengan nomor tertinggi pada
    // seluruh lokasi anggota lama agar migrasi data tidak
    // menyebabkan nomor anggota dipakai ulang.
    const highestExistingNumber =
      await getHighestMemberNumber(env);

    number = Math.max(number, highestExistingNumber);

    const next = number + 1;

    if (next > 999) {
      throw new Error(
        "Nomor anggota PSJ sudah mencapai batas."
      );
    }

    try {
      await dbConditionalPut(
        env,
        path,
        next,
        current.etag || "null_etag"
      );

      const id =
        MEMBER_ID_PREFIX +
        String(next).padStart(3, "0");

      const exists = await getActiveMember(env, id);

      if (exists) {
        continue;
      }

      return id;

    } catch (error) {
      if (error.status === 412) {
        continue;
      }

      throw error;
    }
  }

  throw new Error(
    "Gagal memperoleh nomor anggota. Silakan coba kembali."
  );
}


// ============================================================
// REGISTRATION CLAIM
// ============================================================

async function claimRegistration(env, registrationId) {
  const path =
    "registrationRequests/" + registrationId;

  for (let attempt = 0; attempt < 8; attempt++) {
    const current = await dbGetWithEtag(env, path);

    const registration = current.data;

    if (!registration) {
      throw new Error("Pendaftaran tidak ditemukan.");
    }

    if (registration.status === "approved") {
      return {
        alreadyApproved: true,
        registration
      };
    }

    if (registration.status === "rejected") {
      throw new Error(
        "Pendaftaran sudah ditolak."
      );
    }

    if (registration.status === "committing") {
      throw new Error(
        "Pendaftaran sedang diselesaikan. Jangan ulangi persetujuan."
      );
    }

    if (
      registration.status === "provisioning" &&
      now() - Number(registration.provisioningAt || 0) <
        PROVISIONING_LEASE_MS
    ) {
      throw new Error(
        "Pendaftaran sedang diproses. Tunggu beberapa saat."
      );
    }

    if (
      registration.status !== "pending_superadmin" &&
      registration.status !== "provisioning"
    ) {
      throw new Error(
        "Pendaftaran belum diverifikasi Admin."
      );
    }

    const updated = {
      ...registration,
      status: "provisioning",
      provisioningAt: now(),
      provisioningOwner: randomId()
    };

    try {
      await dbConditionalPut(
        env,
        path,
        updated,
        current.etag
      );

      return {
        alreadyApproved: false,
        registration: updated
      };

    } catch (error) {
      if (error.status === 412) {
        continue;
      }

      throw error;
    }
  }

  throw new Error(
    "Tidak dapat mengunci pendaftaran."
  );
}


// ============================================================
// REGISTRATION EMAIL DUPLICATE CHECK
// ============================================================

async function assertRegistrationEmailAvailable(
  env,
  email,
  currentRegistrationId
) {
  const normalizedEmail = normalizeEmail(email);

  const accounts = await getAllAccounts(env);

  for (const [uid, account] of Object.entries(accounts)) {
    if (
      account &&
      typeof account === "object" &&
      normalizeEmail(account.email) === normalizedEmail
    ) {
      const error = new Error(
        "Email sudah terhubung dengan akun anggota lain."
      );
      error.status = 409;
      throw error;
    }
  }

  // Periksa node anggota kanonis dan seluruh alias legacy yang
  // masih dibaca oleh login/migrasi agar email lama tidak terlewat.
  const memberPaths = [
    "members/active",
    "active",
    "member",
    "members",
    "members/aktif"
  ];

  const checkedMemberNodes = new Set();

  for (const path of memberPaths) {
    const members = await dbGet(env, path) || {};

    if (!members || typeof members !== "object") continue;

    for (const [memberId, member] of Object.entries(members)) {
      if (!member || typeof member !== "object") continue;

      const identity = String(member.id || memberId);
      const nodeKey = path + "/" + memberId;

      if (checkedMemberNodes.has(nodeKey)) continue;
      checkedMemberNodes.add(nodeKey);

      if (
        normalizeEmail(member.email) === normalizedEmail &&
        memberIsActive(member)
      ) {
        const error = new Error(
          "Email sudah digunakan oleh anggota aktif."
        );
        error.status = 409;
        throw error;
      }
    }
  }

  const registrations =
    await dbGet(env, "registrationRequests") || {};

  for (const [registrationId, registration] of Object.entries(registrations)) {
    if (
      registrationId === currentRegistrationId ||
      !registration ||
      typeof registration !== "object"
    ) {
      continue;
    }

    const status = cleanString(registration.status, 40).toLowerCase();

    if (
      ["pending_admin", "pending_superadmin", "provisioning", "committing"].includes(status) &&
      normalizeEmail(registration.email) === normalizedEmail
    ) {
      const error = new Error(
        "Email sedang digunakan pada pendaftaran lain yang belum selesai."
      );
      error.status = 409;
      throw error;
    }
  }
}


// ============================================================
// REGISTRATION APPROVAL
// ============================================================

async function verifyAdmin(env, request, body = {}) {
  const user = await verifyUserToken(env, request, body);
  const account = await dbGet(env, "accounts/" + user.uid);

  if (!account || typeof account !== "object") {
    const error = new Error("Akun Admin tidak ditemukan.");
    error.status = 403;
    throw error;
  }

  const memberId = normalizeMemberId(account.memberId);
  const role = cleanString(account.role, 30).toLowerCase();
  const status = cleanString(account.status || "active", 30).toLowerCase();

  if (
    role !== "admin" ||
    !["active", "aktif"].includes(status) ||
    !validMemberId(memberId) ||
    (memberId === PSJ006_MEMBER_ID && user.uid !== PSJ006_ADMIN_UID) ||
    (memberId !== PSJ006_MEMBER_ID && user.uid === PSJ006_ADMIN_UID)
  ) {
    const error = new Error("Akses hanya untuk Admin aktif.");
    error.status = 403;
    throw error;
  }

  const found = await getActiveMember(env, memberId);
  if (!found) {
    const error = new Error("Profil anggota Admin tidak ditemukan pada data anggota aktif.");
    error.status = 403;
    throw error;
  }

  if (!memberIsActive(found.data)) {
    const error = new Error("Status keanggotaan Admin belum aktif. Periksa status profil anggota.");
    error.status = 403;
    throw error;
  }

  // Hak akses sistem ditentukan oleh accounts/{uid}.role yang sudah
  // diverifikasi di atas. Jangan membandingkannya dengan members.role,
  // karena field tersebut berisi jabatan organisasi (mis. Bendahara/Sekretaris),
  // bukan role akses aplikasi (admin/member).

  return user;
}

async function processRegistrationAdminVerification(env, body) {
  const registrationId = cleanString(body.registrationId, 200);
  const approved = body.approved;

  if (!validRegistrationId(registrationId) || typeof approved !== "boolean") {
    return failure("Data verifikasi pendaftaran tidak valid.", 400);
  }

  const path = "registrationRequests/" + registrationId;

  for (let attempt = 0; attempt < 8; attempt++) {
    const current = await dbGetWithEtag(env, path);
    const registration = current.data;

    if (!registration) return failure("Pendaftaran tidak ditemukan.", 404);
    if (registration.status !== "pending_admin") {
      return failure("Pendaftaran tidak lagi menunggu verifikasi Admin.", 409);
    }

    const timestamp = now();
    const updated = {
      ...registration,
      status: approved ? "pending_superadmin" : "rejected",
      adminNote: cleanString(body.note, 1000),
      verifiedAt: timestamp,
      ...(approved ? {} : { rejectedAt: timestamp })
    };

    try {
      await dbConditionalPut(env, path, updated, current.etag);
      try {
        await notifyAllActiveAdmins(
          env,
          approved ? "Verifikasi Anggota Diteruskan" : "Pendaftaran Anggota Ditolak Admin",
          cleanString(registration.name || registration.memberId, 120) +
            (approved ? " telah lolos verifikasi Admin dan menunggu persetujuan Super Admin." : " ditolak pada tahap verifikasi Admin."),
          "membership", "Verifikasi Pendaftaran",
          "registration-admin-verified-" + registrationId, SUPER_ADMIN_UID
        );
      } catch (notificationError) {
        console.error("Registration review notification failed:", notificationError.message);
      }
      return success({
        message: approved
          ? "Verifikasi Admin berhasil. Menunggu keputusan Super Admin."
          : "Pendaftaran ditolak pada tahap verifikasi Admin."
      });
    } catch (error) {
      if (error.status === 412) continue;
      throw error;
    }
  }

  return failure("Data pendaftaran berubah. Muat ulang lalu coba kembali.", 409);
}

async function processRegistrationSuperAdminRejection(env, body) {
  const registrationId = cleanString(body.registrationId, 200);
  if (!validRegistrationId(registrationId)) {
    return failure("ID pendaftaran tidak valid.", 400);
  }

  const path = "registrationRequests/" + registrationId;

  for (let attempt = 0; attempt < 8; attempt++) {
    const current = await dbGetWithEtag(env, path);
    const registration = current.data;

    if (!registration) return failure("Pendaftaran tidak ditemukan.", 404);
    if (registration.status === "rejected") {
      return success({ message: "Pendaftaran sudah berstatus ditolak." });
    }
    if (registration.status !== "pending_superadmin") {
      return failure("Pendaftaran belum berada pada tahap keputusan Super Admin.", 409);
    }

    const timestamp = now();
    const updated = {
      ...registration,
      status: "rejected",
      superAdminNote: cleanString(body.note, 1000),
      approvedAt: timestamp,
      rejectedAt: timestamp,
      superAdminDecision: "rejected",
      superAdminApprovedBy: SUPER_ADMIN_UID,
      superAdminDecidedAt: timestamp
    };

    try {
      await dbConditionalPut(env, path, updated, current.etag);
      try {
        await notifyAllActiveAdmins(
          env,
          "Pendaftaran Anggota Ditolak Super Admin",
          cleanString(registration.name || registration.memberId, 120) +
            " telah ditolak pada keputusan akhir Super Admin.",
          "membership", "Verifikasi Pendaftaran",
          "registration-superadmin-rejected-" + registrationId, SUPER_ADMIN_UID
        );
      } catch (notificationError) {
        console.error("Super Admin rejection notification failed:", notificationError.message);
      }
      return success({ message: "Pendaftaran berhasil ditolak oleh Super Admin." });
    } catch (error) {
      if (error.status === 412) continue;
      throw error;
    }
  }

  return failure("Data pendaftaran berubah. Muat ulang lalu coba kembali.", 409);
}

async function processLegacyActivationApproval(env, body) {
  const registrationId = cleanString(body.registrationId, 200);
  if (!validRegistrationId(registrationId)) return failure("ID permintaan tidak valid.", 400);
  const claimed = await claimRegistration(env, registrationId);
  if (claimed.alreadyApproved) return success({ message: "Aktivasi sudah diselesaikan sebelumnya.", alreadyApproved: true });
  const request = claimed.registration;
  if (request.requestType !== "legacy_activation") {
    await restoreRegistrationPending(env, registrationId, request);
    return failure("Jenis permintaan bukan aktivasi anggota lama.", 409);
  }

  const memberId = normalizeMemberId(request.memberId);
  const email = normalizeEmail(request.email);
  if (!validMemberId(memberId)) {
    await restoreRegistrationPending(env, registrationId, request);
    return failure("ID PSJ pada permintaan tidak valid.", 400);
  }

  // Serialize approvals for the same existing member ID so two different
  // requests cannot create two Firebase accounts for one legacy member.
  let memberLock = null;
  let authResult = null;
  let committed = false;
  try {
    // Acquire inside the guarded block so a lock timeout also restores the
    // request from provisioning instead of leaving it stuck until lease expiry.
    memberLock = await acquireLock(env, "legacyActivation_" + memberId);
    if (!validMemberId(memberId) || !validEmail(email)) throw new Error("Data ID PSJ atau email tidak valid.");
    const member = await dbGet(env, "members/active/" + memberId);
    if (!member || typeof member !== "object" || !memberIsActive(member)) throw new Error("Data anggota lama tidak ditemukan atau tidak aktif.");
    const existing = await findAccountByMemberId(env, memberId);
    if (existing) throw new Error("ID PSJ sudah terhubung ke akun. Aktivasi dihentikan untuk mencegah akun ganda.");
    const accounts = await getAllAccounts(env);
    for (const [uid, account] of Object.entries(accounts)) {
      if (normalizeEmail(account?.email) === email) throw new Error("Email sudah digunakan akun PSJ lain.");
    }

    authResult = await getOrCreateAuthIdentity(env, email);
    const uid = authResult.localId;
    if (!uid || normalizeEmail(authResult.email) !== email) {
      throw new Error("UID Firebase Authentication tidak cocok dengan email aktivasi.");
    }
    const uidAccount = await dbGet(env, "accounts/" + uid);
    if (uidAccount) {
      throw new Error("UID Authentication ini sudah terhubung ke akun PSJ. Pemeriksaan dihentikan agar tidak menimpa akun lain.");
    }
    const timestamp = now();
    const displayName = cleanString(member.name || member.nama || request.name || memberId, 150);
    const account = {
      email,
      displayName,
      memberId,
      role: cleanString(member.role, 30).toLowerCase() === "admin" && memberId !== PSJ006_MEMBER_ID ? "admin" : "member",
      status: "active",
      createdAt: timestamp,
      updatedAt: timestamp
    };
    const latest = await dbGetWithEtag(env, "registrationRequests/" + registrationId);
    if (latest.data?.status !== "provisioning" ||
        latest.data?.provisioningOwner !== request.provisioningOwner || !latest.etag) {
      throw new Error("Klaim aktivasi berubah. Proses dibatalkan.");
    }
    await dbConditionalPut(env, "registrationRequests/" + registrationId, {
      ...latest.data, status: "committing", committingAt: timestamp
    }, latest.etag);

    // Only accounts + request status are written. Existing member data is untouched.
    await dbPatch(env, "", {
      ["accounts/" + uid]: account,
      ["registrationRequests/" + registrationId + "/status"]: "approved",
      ["registrationRequests/" + registrationId + "/approvedAt"]: timestamp,
      ["registrationRequests/" + registrationId + "/superAdminNote"]: cleanString(body.note, 1000),
      ["registrationRequests/" + registrationId + "/superAdminDecision"]: "approved",
      ["registrationRequests/" + registrationId + "/superAdminApprovedBy"]: SUPER_ADMIN_UID,
      ["registrationRequests/" + registrationId + "/superAdminDecidedAt"]: timestamp,
      ["registrationRequests/" + registrationId + "/provisioningOwner"]: null,
      ["registrationRequests/" + registrationId + "/provisioningAt"]: null
    });
    committed = true;
    let emailSent = false;
    try {
      await sendPasswordReset(env, email);
      emailSent = true;
    } catch (emailError) {
      console.error("Legacy activation password email failed:", emailError.message);
    }
    try {
      await notifyAllActiveAdmins(
        env, "Aktivasi Anggota Disetujui",
        "Permohonan aktivasi " + memberId + " telah disetujui Super Admin.",
        "membership", "Verifikasi Pendaftaran",
        "legacy-activation-approved-" + registrationId, SUPER_ADMIN_UID
      );
    } catch (notificationError) {
      console.error("Legacy activation admin notification failed:", notificationError.message);
    }
    return success({ message: "Akun berhasil dihubungkan ke ID anggota lama.", memberId, emailSent });
  } catch (error) {
    if (!committed && authResult?.created && authResult?.idToken) {
      let safeToDelete = false;
      try {
        const latest = await dbGet(env, "registrationRequests/" + registrationId);
        safeToDelete = ["provisioning", "committing"].includes(latest?.status) &&
          latest?.provisioningOwner === request.provisioningOwner;
      } catch (_) {}
      if (safeToDelete) await deleteAuthUser(env, authResult.idToken);
    }
    if (!committed) await restoreRegistrationPending(env, registrationId, request);
    throw error;
  } finally {
    await releaseLock(env, memberLock);
  }
}

async function processRegistrationApproval(
  env,
  body
) {
  const registrationId =
    cleanString(body.registrationId, 200);

  const note = cleanString(body.note, 1000);

  if (!validRegistrationId(registrationId)) {
    return failure(
      "ID pendaftaran tidak valid.",
      400
    );
  }

  const claimed = await claimRegistration(
    env,
    registrationId
  );

  if (claimed.alreadyApproved) {
    return success({
      message: "Pendaftaran sudah disetujui sebelumnya.",
      alreadyApproved: true
    });
  }

  const registration = claimed.registration;

  const email = normalizeEmail(registration.email);

  if (!validEmail(email)) {
    await restoreRegistrationPending(
      env,
      registrationId,
      registration
    );

    return failure(
      "Email pendaftar tidak valid.",
      400
    );
  }

  let authResult = null;
  let memberId = null;
  let databaseCommitted = false;

  try {
    // Cegah email yang sudah dipakai akun/profil atau pendaftaran
    // lain yang masih berjalan sebelum membuat akun Authentication.
    await assertRegistrationEmailAvailable(
      env,
      email,
      registrationId
    );

    // Gunakan UID Authentication yang sudah ada jika email cocok persis.
    // Jika belum ada, buat akun baru. Tidak pernah menimpa akun PSJ yang sudah terhubung.
    authResult = await getOrCreateAuthIdentity(env, email);
    const uid = authResult.localId;

    if (!uid || normalizeEmail(authResult.email) !== email) {
      throw new Error("UID Firebase Authentication tidak cocok dengan email pendaftaran.");
    }
    const uidAccount = await dbGet(env, "accounts/" + uid);
    if (uidAccount) {
      throw new Error("UID Authentication ini sudah terhubung ke akun PSJ lain. Persetujuan dihentikan demi keamanan.");
    }

    // Ambil nomor anggota berikutnya.
    memberId = await reserveNextMemberId(env);

    const displayName =
      cleanString(registration.name, 150);

    const timestamp = now();

    const member = {
      id: memberId,
      name: displayName,
      nickname: cleanString(registration.nickname, 100),
      whatsapp: cleanString(registration.whatsapp, 40),
      region: cleanString(registration.region, 100),
      position: "",
      division: "",
      joinDate: new Date(timestamp).toISOString().slice(0, 10),
      status: "active",
      role: "member",
      createdAt: timestamp
    };

    const privateMember = {
      email,
      address: cleanString(registration.address, 500),
      birthDate: cleanString(registration.birthDate, 50),
      gender: cleanString(registration.gender, 30),
      emergencyContact: cleanString(registration.emergencyContact, 100)
    };

    const account = {
      email,
      displayName,
      memberId,
      role: "member",
      status: "active",
      createdAt: timestamp,
      updatedAt: timestamp
    };

    // Klaim akhir memakai ETag/CAS. Jika lease proses lama sudah
    // diambil alih, proses lama tidak boleh menulis akun/anggota.
    const registrationPath =
      "registrationRequests/" + registrationId;

    const latest = await dbGetWithEtag(env, registrationPath);

    if (
      latest.data?.status !== "provisioning" ||
      latest.data?.provisioningOwner !== registration.provisioningOwner ||
      !latest.etag
    ) {
      throw new Error(
        "Klaim pendaftaran sudah berubah. Proses ini dibatalkan."
      );
    }

    const committingRegistration = {
      ...latest.data,
      status: "committing",
      committingAt: now()
    };

    await dbConditionalPut(
      env,
      registrationPath,
      committingRegistration,
      latest.etag
    );

    // Status committing mencegah proses lain mengambil alih
    // pendaftaran selama PATCH database final berlangsung.
    await dbPatch(env, "", {
      ["members/active/" + memberId]: member,
      ["members/private/" + memberId]: privateMember,
      ["accounts/" + uid]: account,
      ["registrationRequests/" + registrationId + "/status"]:
        "approved",
      ["registrationRequests/" + registrationId + "/memberId"]:
        memberId,
      ["registrationRequests/" + registrationId + "/superAdminNote"]:
        note,
      ["registrationRequests/" + registrationId + "/approvedAt"]:
        timestamp,
      ["registrationRequests/" + registrationId + "/superAdminDecision"]:
        "approved",
      ["registrationRequests/" + registrationId + "/superAdminApprovedBy"]:
        SUPER_ADMIN_UID,
      ["registrationRequests/" + registrationId + "/superAdminDecidedAt"]:
        timestamp,
      ["registrationRequests/" + registrationId + "/provisioningOwner"]:
        null,
      ["registrationRequests/" + registrationId + "/provisioningAt"]:
        null
    });

    databaseCommitted = true;

    // Notify the newly approved member after account and member records are committed.
    try {
      await notifySpecificUid(
        env,
        uid,
        "Pendaftaran PSJ Disetujui",
        "Selamat bergabung, " + displayName + ". ID anggota Anda: " + memberId + ".",
        "membership",
        "Profil PSJ",
        "member-approved-" + registrationId,
        SUPER_ADMIN_UID
      );
    } catch (notificationError) {
      console.error("Member approval notification failed:", notificationError.message);
    }

    // Semua Admin aktif menerima pemberitahuan keputusan akhir Super Admin.
    try {
      await notifyAllActiveAdmins(
        env,
        "Pendaftaran Anggota Disetujui Super Admin",
        displayName + " (" + memberId + ") telah disetujui pada keputusan akhir Super Admin.",
        "membership", "Verifikasi Pendaftaran",
        "registration-superadmin-approved-" + registrationId, SUPER_ADMIN_UID
      );
    } catch (notificationError) {
      console.error("Super Admin approval notification failed:", notificationError.message);
    }

    let emailSent = false;

    try {
      await sendPasswordReset(env, email);
      emailSent = true;
    } catch (error) {
      console.error(
        "Password email failed:",
        error.message
      );
    }

    return success({
      message: "Pendaftaran berhasil disetujui.",
      memberId,
      emailSent
    });

  } catch (error) {
    console.error(
      "Registration approval error:",
      error.message
    );

    // PATCH RTDB bersifat atomik, tetapi respons jaringan dapat
    // gagal setelah database sebenarnya sudah berhasil berubah.
    // Periksa status final sebelum menghapus akun Authentication.
    let safeToDeleteAuth = false;

    try {
      const latest = await dbGet(
        env,
        "registrationRequests/" + registrationId
      );

      if (
        latest?.status === "approved" &&
        validMemberId(latest?.memberId)
      ) {
        databaseCommitted = true;
      } else if (
        ["provisioning", "committing"].includes(latest?.status) &&
        latest?.provisioningOwner === registration?.provisioningOwner
      ) {
        // Status masih milik proses ini dan belum approved:
        // PATCH final tidak tersimpan, sehingga kompensasi aman.
        safeToDeleteAuth = true;
      }
    } catch (recoveryCheckError) {
      // Jika status database tidak dapat dipastikan, jangan
      // menghapus akun Auth karena dapat membuat data yatim.
      console.error(
        "Registration commit verification error:",
        recoveryCheckError.message
      );
    }

    if (
      !databaseCommitted &&
      safeToDeleteAuth &&
      authResult?.idToken
    ) {
      await deleteAuthUser(
        env,
        authResult.idToken
      );
    }

    if (!databaseCommitted) {
      await restoreRegistrationPending(
        env,
        registrationId,
        registration
      );
    }

    throw error;
  }
}

async function restoreRegistrationPending(
  env,
  registrationId,
  registration
) {
  const path =
    "registrationRequests/" + registrationId;

  // Gunakan ETag/CAS agar pemulihan tidak menimpa perubahan
  // status atau klaim yang dibuat proses lain.
  for (let attempt = 0; attempt < 5; attempt++) {
    try {
      const current = await dbGetWithEtag(env, path);

      if (
        !["provisioning", "committing"].includes(current.data?.status) ||
        current.data?.provisioningOwner !== registration?.provisioningOwner ||
        !current.etag
      ) {
        return;
      }

      const restored = {
        ...current.data,
        status: "pending_superadmin",
        provisioningAt: null,
        provisioningOwner: null,
        committingAt: null
      };

      await dbConditionalPut(
        env,
        path,
        restored,
        current.etag
      );

      return;
    } catch (error) {
      if (error.status === 412) {
        continue;
      }

      console.error(
        "Registration recovery error:",
        error.message
      );
      return;
    }
  }

  console.error(
    "Registration recovery stopped after repeated ETag conflicts."
  );
}


// ============================================================
// EMAIL CHANGE / LEGACY ACCOUNT SYNC
// ============================================================

async function processMemberEmailChange(env, body) {
  const memberId = normalizeMemberId(body.memberId);

  if (!validMemberId(memberId)) {
    return failure("ID anggota tidak valid.", 400);
  }

  // Cegah dua permintaan sinkronisasi/email untuk anggota yang
  // sama berjalan bersamaan dan saling menimpa data Authentication.
  const lock = await acquireLock(
    env,
    "memberEmailChange_" + memberId
  );

  try {
    return await processMemberEmailChangeUnlocked(
      env,
      body
    );
  } finally {
    await releaseLock(env, lock);
  }
}

async function processMemberEmailChangeUnlocked(
  env,
  body
) {
  const memberId = normalizeMemberId(body.memberId);
  const email = normalizeEmail(body.email);

  if (!validMemberId(memberId) || !validEmail(email)) {
    return failure(
      "ID anggota atau email tidak valid.",
      400
    );
  }

  const found = await getActiveMember(env, memberId);

  if (!found || !memberIsActive(found.data)) {
    return failure(
      "Anggota tidak ditemukan atau tidak aktif.",
      404
    );
  }

  const member = found.data;
  const privateProfile = await dbGet(env, "members/private/" + memberId) || {};

  const existingAccount =
    await findAccountByMemberId(env, memberId);

  let uid = existingAccount?.uid || null;

  let createdAuth = null;

  const oldEmail = existingAccount?.account?.email ||
    privateProfile.email ||
    member.email ||
    "";

  if (memberId === PSJ006_MEMBER_ID) {
    if (uid && uid !== PSJ006_ADMIN_UID) {
      return failure(
        "Pemetaan akun PSJ-006 tidak sesuai. Sinkronisasi dihentikan.",
        409
      );
    }
    if (!uid) {
      return failure(
        "Akun Authentication tetap PSJ-006 tidak ditemukan. Sinkronisasi dihentikan.",
        409
      );
    }
  }

  try {
    if (!uid) {
      // Sinkronisasi anggota lama yang belum punya accounts/{uid}.
      createdAuth = await createAuthUser(env, email);

      uid = createdAuth.localId;

      if (!uid || !createdAuth.idToken) {
        throw new Error(
          "Akun Authentication gagal dibuat."
        );
      }

    } else {
      // Perbarui email akun Firebase Authentication.
      await adminUpdateAuthEmail(
        env,
        uid,
        email
      );
    }

    const timestamp = now();

    const existingRole = cleanString(
      existingAccount?.account?.role || member.role || "member",
      30
    ).toLowerCase();

    if (
      memberId !== PSJ006_MEMBER_ID &&
      !["member", "admin"].includes(existingRole)
    ) {
      throw Object.assign(
        new Error("Role akun anggota tidak valid. Sinkronisasi dihentikan."),
        { status: 409 }
      );
    }

    const resolvedRole =
      memberId === PSJ006_MEMBER_ID ? "admin" : existingRole;

    const account = {
      ...(existingAccount?.account || {}),
      email,
      displayName:
        member.name ||
        member.nama ||
        existingAccount?.account?.displayName ||
        memberId,
      memberId,
      role: resolvedRole,
      status: "active",
      updatedAt: timestamp
    };

    if (!existingAccount) {
      account.createdAt = timestamp;
    }

    // Keep contact and identity fields out of the profile readable by all active members.
    const nextPrivateProfile = privateMemberValues(member, privateProfile, email);
    nextPrivateProfile.email = email;
    const publicMember = { ...member };
    for (const legacyKey of privateMemberLegacyKeys()) delete publicMember[legacyKey];
    const privateUpdates = {};
    for (const field of Object.keys(PRIVATE_MEMBER_FIELD_ALIASES)) {
      const value = nextPrivateProfile[field];
      if (typeof value === "string" && value.trim()) {
        privateUpdates["members/private/" + memberId + "/" + field] = value;
      }
    }

    // Update account + split canonical member profile atomically.
    await dbPatch(env, "", {
      ["accounts/" + uid]: account,
      ["members/active/" + memberId]: {
        ...publicMember,
        id: memberId,
        role: resolvedRole,
        status: "active",
        updatedAt: timestamp
      },
      ...privateUpdates
    });

    let emailSent = false;

    try {
      await sendPasswordReset(env, email);
      emailSent = true;
    } catch (error) {
      console.error(
        "Email reset delivery failed:",
        error.message
      );
    }

    return success({
      message: existingAccount
        ? "Email akun anggota berhasil diperbarui."
        : "Akun anggota lama berhasil disinkronkan.",
      memberId,
      emailSent
    });

  } catch (error) {
    // dbPatch dapat berhasil di RTDB meskipun respons jaringan
    // gagal diterima Worker. Periksa kedua lokasi kanonis sebelum
    // menghapus akun baru atau mengembalikan email Authentication.
    let databaseCommitted = false;
    let databaseStateVerified = false;

    try {
      if (uid) {
        const [savedAccount, savedMember, savedPrivate] = await Promise.all([
          dbGet(env, "accounts/" + uid),
          dbGet(env, "members/active/" + memberId),
          dbGet(env, "members/private/" + memberId)
        ]);

        databaseStateVerified = true;
        databaseCommitted =
          savedAccount &&
          normalizeMemberId(savedAccount.memberId) === memberId &&
          normalizeEmail(savedAccount.email) === email &&
          savedMember &&
          normalizeMemberId(savedMember.id || memberId) === memberId &&
          savedPrivate &&
          normalizeEmail(savedPrivate.email) === email;
      }
    } catch (verificationError) {
      // Jika status database tidak dapat dipastikan, jangan
      // melakukan tindakan destruktif terhadap Authentication.
      console.error(
        "Email sync commit verification error:",
        verificationError.message
      );
    }

    if (databaseCommitted) {
      console.error(
        "Email sync response recovered: RTDB already contains the new account data."
      );

      return success({
        message: existingAccount
          ? "Email akun anggota berhasil diperbarui."
          : "Akun anggota lama berhasil disinkronkan.",
        memberId,
        emailSent: false,
        recoveredAfterNetworkError: true
      });
    }

    // Kompensasi hanya boleh dilakukan jika pemeriksaan RTDB
    // berhasil dan membuktikan bahwa perubahan belum tersimpan.
    if (databaseStateVerified) {
      if (createdAuth?.idToken) {
        await deleteAuthUser(
          env,
          createdAuth.idToken
        );
      }

      if (
        existingAccount &&
        oldEmail &&
        validEmail(normalizeEmail(oldEmail)) &&
        normalizeEmail(oldEmail) !== email
      ) {
        try {
          await adminUpdateAuthEmail(
            env,
            uid,
            normalizeEmail(oldEmail)
          );
        } catch (rollbackError) {
          console.error(
            "Email rollback failed:",
            rollbackError.message
          );
        }
      }
    }

    throw error;
  }
}


// ============================================================
// REQUEST BODY
// ============================================================

async function readJsonBody(request) {
  const contentLength = Number(
    request.headers.get("Content-Length") || 0
  );

  if (contentLength > MAX_BODY_SIZE) {
    throw new Error("Ukuran permintaan terlalu besar.");
  }

  const text = await request.text();

  if (!text || text.length > MAX_BODY_SIZE) {
    throw new Error("Isi permintaan tidak valid.");
  }

  try {
    const body = JSON.parse(text);

    if (
      !body ||
      typeof body !== "object" ||
      Array.isArray(body)
    ) {
      throw new Error();
    }

    return body;

  } catch {
    throw new Error("Format JSON tidak valid.");
  }
}



async function processResignationDecision(env, body, stage) {
  const requestId = cleanString(body.requestId, 200);
  if (!validRegistrationId(requestId) || typeof body.approved !== "boolean") return failure("Data pengajuan pengunduran diri tidak valid.", 400);
  const path = "resignationRequests/" + requestId;
  for (let attempt = 0; attempt < 8; attempt++) {
    const current = await dbGetWithEtag(env, path);
    const item = current.data;
    if (!item) return failure("Pengajuan pengunduran diri tidak ditemukan.", 404);
    const expected = stage === "admin" ? "pending_admin" : "pending_superadmin";
    if (item.status !== expected) return failure("Status pengajuan sudah berubah atau bukan tahap yang sesuai.", 409);
    const memberId = normalizeMemberId(item.memberId);
    if (!validMemberId(memberId)) return failure("ID anggota pada pengajuan tidak valid.", 400);
    const timestamp = now();
    const status = stage === "admin" ? (body.approved ? "pending_superadmin" : "rejected") : (body.approved ? "approved" : "rejected");
    const mainPath = "resignationRequests/" + requestId;
    const indexPath = "resignationRequestsByMember/" + memberId + "/" + requestId;
    const updated = { ...item, status };
    const updates = {};
    if (stage === "admin") {
      updated.adminNote = cleanString(body.note, 1000);
      updated.verifiedAt = timestamp;
      updates[indexPath + "/status"] = status;
      updates[indexPath + "/adminNote"] = updated.adminNote;
      updates[indexPath + "/verifiedAt"] = timestamp;
    } else {
      updated.superAdminNote = cleanString(body.note, 1000);
      updated.decidedAt = timestamp;
      updates[indexPath + "/status"] = status;
      updates[indexPath + "/superAdminNote"] = updated.superAdminNote;
      updates[indexPath + "/decidedAt"] = timestamp;
      if (body.approved) {
        const match = await findAccountByMemberId(env, memberId);
        if (!match) return failure("Akun anggota tidak ditemukan.", 404);
        updates["accounts/" + match.uid + "/status"] = "inactive";
        updates["accounts/" + match.uid + "/updatedAt"] = timestamp;
        updates["members/active/" + memberId] = null;
      }
    }
    try {
      await dbConditionalPut(env, path, updated, current.etag);
      await dbPatch(env, "", updates);
      try {
        if (stage === "admin") {
          await notifyAllActiveAdmins(
            env,
            body.approved ? "Pengunduran Diri Menunggu Super Admin" : "Pengunduran Diri Ditolak Admin",
            "Pengajuan dari " + cleanString(item.memberName || memberId, 120) +
              (body.approved ? " telah diverifikasi Admin dan menunggu keputusan Super Admin." : " ditolak pada tahap verifikasi Admin."),
            "membership", "Pengunduran Diri",
            "resignation-admin-" + requestId, SUPER_ADMIN_UID
          );
          if (body.approved) {
            await notifySpecificUid(
              env, SUPER_ADMIN_UID,
              "Pengajuan Pengunduran Diri Menunggu Keputusan",
              "Pengajuan dari " + cleanString(item.memberName || memberId, 120) + " menunggu keputusan Super Admin.",
              "membership", "Pengunduran Diri",
              "resignation-admin-super-" + requestId, SUPER_ADMIN_UID
            );
          }
        } else {
          await notifyAllActiveAdmins(
            env,
            body.approved ? "Pengunduran Diri Disetujui Super Admin" : "Pengunduran Diri Ditolak Super Admin",
            "Keputusan akhir untuk pengajuan " + cleanString(item.memberName || memberId, 120) + " telah diberikan.",
            "membership", "Pengunduran Diri",
            "resignation-superadmin-" + requestId, SUPER_ADMIN_UID
          );
          const recipient = await findAccountByMemberId(env, memberId);
          if (recipient) {
            await notifySpecificUid(
              env, recipient.uid,
              body.approved ? "Pengunduran Diri Disetujui" : "Pengajuan Pengunduran Diri Ditolak",
              body.approved ? "Pengajuan pengunduran diri Anda telah disetujui." : "Pengajuan pengunduran diri Anda belum disetujui.",
              "membership", "Pengunduran Diri",
              "resignation-" + stage + "-" + requestId, SUPER_ADMIN_UID
            );
          }
        }
      } catch (notificationError) {
        console.error("Resignation notification failed:", notificationError.message);
      }
      return success({ message: "Pengajuan pengunduran diri berhasil diproses.", status });
    } catch (error) {
      if (error.status === 412) continue;
      throw error;
    }
  }
  return failure("Pengajuan berubah. Muat ulang lalu coba kembali.", 409);
}

// Private member fields are stored separately from the profile readable by all active members.
const PRIVATE_MEMBER_FIELD_ALIASES = {
  email: ["email"],
  address: ["address", "alamat", "alamatDomisili"],
  birthDate: ["birthDate", "tanggalLahir"],
  birthPlace: ["birthPlace", "tempatLahir"],
  gender: ["gender", "jenisKelamin"],
  emergencyContact: ["emergencyContact", "kontakDarurat"]
};

function privateMemberValues(member, existingPrivate = {}, fallbackEmail = "") {
  const result = { ...(existingPrivate && typeof existingPrivate === "object" ? existingPrivate : {}) };
  for (const [field, aliases] of Object.entries(PRIVATE_MEMBER_FIELD_ALIASES)) {
    const current = typeof result[field] === "string" ? result[field].trim() : "";
    if (current) continue;
    let value = "";
    for (const alias of aliases) {
      const candidate = member && typeof member[alias] === "string" ? member[alias].trim() : "";
      if (candidate) {
        value = candidate;
        break;
      }
    }
    if (!value && field === "email") value = cleanString(fallbackEmail, 254);
    if (value) result[field] = value;
  }
  return result;
}

function privateMemberLegacyKeys() {
  return [...new Set(Object.values(PRIVATE_MEMBER_FIELD_ALIASES).flat())];
}

// One-time, Super Admin-only migration. It reports counts only and never returns private values.
async function processMemberPrivateDataMigration(env, body) {
  const dryRun = body.dryRun !== false;
  const members = await dbGet(env, "members/active") || {};
  const privateMembers = await dbGet(env, "members/private") || {};
  const accounts = await getAllAccounts(env);
  const accountEmailByMemberId = new Map();

  for (const account of Object.values(accounts)) {
    const memberId = normalizeMemberId(account?.memberId);
    const email = normalizeEmail(account?.email);
    if (validMemberId(memberId) && validEmail(email) && !accountEmailByMemberId.has(memberId)) {
      accountEmailByMemberId.set(memberId, email);
    }
  }

  const removals = privateMemberLegacyKeys();
  const updates = {};
  let membersScanned = 0;
  let fieldsToMove = 0;
  let legacyFieldsToRemove = 0;

  for (const [memberId, member] of Object.entries(members)) {
    if (!validMemberId(memberId) || !member || typeof member !== "object") continue;
    membersScanned++;
    const existingPrivate = privateMembers[memberId] || {};
    const nextPrivate = privateMemberValues(
      member,
      existingPrivate,
      accountEmailByMemberId.get(memberId) || ""
    );

    for (const field of Object.keys(PRIVATE_MEMBER_FIELD_ALIASES)) {
      const value = nextPrivate[field];
      if (typeof value === "string" && value.trim() &&
          (!existingPrivate[field] || !String(existingPrivate[field]).trim())) {
        fieldsToMove++;
        if (!dryRun) updates["members/private/" + memberId + "/" + field] = value;
      }
    }

    for (const legacyKey of removals) {
      if (Object.prototype.hasOwnProperty.call(member, legacyKey)) {
        legacyFieldsToRemove++;
        if (!dryRun) updates["members/active/" + memberId + "/" + legacyKey] = null;
      }
    }
  }

  if (!dryRun && Object.keys(updates).length) {
    await dbPatch(env, "", updates);
  }

  return success({
    dryRun,
    membersScanned,
    fieldsToMove,
    legacyFieldsToRemove,
    updated: !dryRun,
    message: dryRun
      ? "Pemeriksaan migrasi selesai. Tidak ada data yang diubah."
      : "Migrasi data pribadi selesai."
  });
}

const PROFILE_CHANGE_FIELDS = new Set([
  "name", "nickname", "gender", "birthPlace", "birthDate", "position",
  "division", "region", "whatsapp", "address", "instagram", "tiktok", "photoUrl"
]);
const PRIVATE_MEMBER_FIELDS = new Set([
  "gender", "birthPlace", "birthDate", "address"
]);

async function processProfileChangeDecision(env, body) {
  const memberId = normalizeMemberId(body.memberId);
  const requestId = cleanString(body.requestId, 200);
  if (!validMemberId(memberId) || !validRegistrationId(requestId) || typeof body.approved !== "boolean") {
    return failure("Data persetujuan perubahan profil tidak valid.", 400);
  }
  const path = "profileChanges/" + memberId + "/" + requestId;
  for (let attempt = 0; attempt < 8; attempt++) {
    const current = await dbGetWithEtag(env, path);
    const request = current.data;
    if (!request) return failure("Pengajuan perubahan profil tidak ditemukan.", 404);
    if (request.status !== "pending") return failure("Pengajuan perubahan profil sudah diproses.", 409);
    const member = await dbGet(env, "members/active/" + memberId);
    if (!member || !memberIsActive(member)) return failure("Profil anggota tidak aktif.", 409);
    const timestamp = now();
    const updates = {};
    if (body.approved) {
      const changes = request.changes && typeof request.changes === "object" ? request.changes : {};
      for (const [field, value] of Object.entries(changes)) {
        if (field === "email") continue;
        if (!PROFILE_CHANGE_FIELDS.has(field)) return failure("Kolom perubahan profil tidak diizinkan: " + field, 400);
        if (typeof value !== "string" || value.length > 2000) return failure("Nilai perubahan profil tidak valid.", 400);
        const targetNode = PRIVATE_MEMBER_FIELDS.has(field) ? "members/private/" : "members/active/";
        updates[targetNode + memberId + "/" + field] = value;
      }
    }
    const updated = { ...request, status: body.approved ? "approved" : "rejected", reviewedBy: SUPER_ADMIN_UID, reviewedAt: timestamp };
    try {
      await dbConditionalPut(env, path, updated, current.etag);
      await dbPatch(env, "", updates);
      try {
        const recipient = await findAccountByMemberId(env, memberId);
        if (recipient) {
          await notifySpecificUid(
            env, recipient.uid,
            body.approved ? "Perubahan Profil Disetujui" : "Perubahan Profil Ditolak",
            body.approved ? "Perubahan profil Anda telah disetujui Admin PSJ." : "Pengajuan perubahan profil Anda belum disetujui.",
            "profile", "Profil PSJ",
            "profile-change-" + requestId, SUPER_ADMIN_UID
          );
        }
      } catch (notificationError) {
        console.error("Profile notification failed:", notificationError.message);
      }
      return success({ message: body.approved ? "Perubahan profil disetujui." : "Pengajuan perubahan profil ditolak." });
    } catch (error) {
      if (error.status === 412) continue;
      throw error;
    }
  }
  return failure("Pengajuan berubah. Muat ulang lalu coba kembali.", 409);
}


/* ============================================================
 * PSJ NOTIFICATIONS — Firebase Spark + Cloudflare Worker
 * No Firebase Cloud Functions required.
 * ============================================================ */
async function requireActiveAccount(env, user) {
  const account = await dbGet(env, "accounts/" + user.uid);
  const status = cleanString(account?.status, 30).toLowerCase();
  const role = cleanString(account?.role, 30).toLowerCase();
  if (!account || !["active", "aktif"].includes(status) ||
      !["member", "admin", "super_admin"].includes(role)) {
    const error = new Error("Akun tidak aktif atau tidak memiliki akses.");
    error.status = 403;
    throw error;
  }
  return { ...account, role };
}

async function notificationTokenKey(token) {
  const digest = await crypto.subtle.digest("SHA-256", encoder.encode(token));
  return base64url(new Uint8Array(digest));
}

async function registerNotificationDevice(env, request, body) {
  const user = await verifyUserToken(env, request);
  await requireActiveAccount(env, user);
  const token = cleanString(body.token, 4096);
  if (token.length < 30) return failure("Token perangkat tidak valid.", 400);
  const key = await notificationTokenKey(token);
  await dbPut(env, "deviceTokens/" + user.uid + "/" + key, {
    token,
    platform: "android",
    updatedAt: now()
  });
  return success({ message: "Perangkat berhasil didaftarkan." });
}

async function sendFcmMessage(env, token, notification, data) {
  const accessToken = await getGoogleAccessToken(env);
  const response = await fetch(
    "https://fcm.googleapis.com/v1/projects/" + PROJECT_ID + "/messages:send",
    {
      method: "POST",
      headers: {
        "Authorization": "Bearer " + accessToken,
        "Content-Type": "application/json"
      },
      body: JSON.stringify({
        message: {
          token,
          notification: {
            title: notification.title,
            body: notification.message
          },
          data,
          android: {
            priority: "high",
            notification: {
              channel_id: "psj_updates",
              sound: "default"
            }
          }
        }
      })
    }
  );
  const result = await response.json().catch(() => ({}));
  if (!response.ok) {
    const code = cleanString(result?.error?.details?.[0]?.errorCode, 80);
    if (["UNREGISTERED", "INVALID_ARGUMENT"].includes(code)) {
      return { ok: false, invalid: true };
    }
    return { ok: false, invalid: false };
  }
  return { ok: true, invalid: false };
}

async function dispatchPSJNotification(env, request, body) {
  const user = await verifyUserToken(env, request);
  const account = await requireActiveAccount(env, user);
  const role = account.role;
  const title = cleanString(body.title, 100);
  const message = cleanString(body.message, 500);
  const type = cleanString(body.type, 40) || "general";
  const targetMenu = cleanString(body.targetMenu, 60) || "Beranda";
  const audience = cleanString(body.audience, 20) || "all";
  const eventKey = cleanString(body.eventKey, 180);
  const targetUid = cleanString(body.targetUid, 128);
  const targetMemberId = normalizeMemberId(body.targetMemberId);

  if (!title || !message) return failure("Judul dan isi notifikasi wajib diisi.", 400);
  if (!["all", "admins", "user", "member"].includes(audience)) {
    return failure("Tujuan notifikasi tidak valid.", 400);
  }

  const isAdmin = role === "admin" || role === "super_admin";
  if (!isAdmin && !(type === "urc" && audience === "admins")) {
    return failure("Anggota hanya dapat mengirim pemberitahuan laporan URC kepada Admin.", 403);
  }
  if (audience === "member" && (!isAdmin || !validMemberId(targetMemberId))) {
    return failure("ID anggota tujuan notifikasi tidak valid.", 403);
  }
  if (audience === "user" && (!isAdmin || !targetUid)) {
    return failure("Pemberitahuan pribadi hanya dapat dikirim Admin kepada anggota tertentu.", 403);
  }

  // Idempotency: a repeated eventKey does not create duplicate notifications.
  let eventId = "";
  if (eventKey) {
    eventId = await notificationTokenKey(eventKey);
    const existing = await dbGet(env, "notificationEvents/" + eventId);
    if (existing) return success({ duplicate: true, message: "Notifikasi ini sudah pernah diproses." });
  }

  const accounts = await dbGet(env, "accounts") || {};
  const recipients = Object.entries(accounts).filter(([uid, item]) => {
    if (!item || !["active", "aktif"].includes(cleanString(item.status, 30).toLowerCase())) return false;
    const recipientRole = cleanString(item.role, 30).toLowerCase();
    if (audience === "admins") return ["admin", "super_admin"].includes(recipientRole);
    if (audience === "user") return uid === targetUid;
    if (audience === "member") return normalizeMemberId(item.memberId) === targetMemberId;
    return ["member", "admin", "super_admin"].includes(recipientRole);
  });

  if ((audience === "user" || audience === "member") && recipients.length !== 1) {
    return failure("Akun penerima tidak ditemukan atau tidak aktif.", 404);
  }

  const timestamp = now();
  const notificationId = randomId();
  const updates = {};
  const tokensToSend = [];

  for (const [uid] of recipients) {
    updates["notifications/" + uid + "/" + notificationId] = {
      id: notificationId,
      title,
      message,
      type,
      targetMenu,
      createdAt: timestamp,
      isRead: false,
      createdBy: user.uid
    };
    const tokenRecords = await dbGet(env, "deviceTokens/" + uid) || {};
    for (const [key, record] of Object.entries(tokenRecords)) {
      if (record && typeof record.token === "string" && record.token.length > 30) {
        tokensToSend.push({ uid, key, token: record.token });
      }
    }
  }

  if (eventId) {
    updates["notificationEvents/" + eventId] = {
      notificationId,
      createdAt: timestamp,
      createdBy: user.uid
    };
  }

  if (Object.keys(updates).length) await dbPatch(env, "", updates);

  const data = {
    notificationId,
    title,
    message,
    type,
    targetMenu,
    psj_target_menu: targetMenu,
    createdAt: String(timestamp)
  };

  let delivered = 0;
  let failed = 0;
  for (let i = 0; i < tokensToSend.length; i += 40) {
    const batch = tokensToSend.slice(i, i + 40);
    const results = await Promise.all(batch.map(async item => {
      try {
        const result = await sendFcmMessage(env, item.token, { title, message }, data);
        if (result.invalid) {
          await dbDelete(env, "deviceTokens/" + item.uid + "/" + item.key);
        }
        return result.ok;
      } catch {
        return false;
      }
    }));
    delivered += results.filter(Boolean).length;
    failed += results.filter(value => !value).length;
  }

  return success({
    notificationId,
    recipients: recipients.length,
    devicesDelivered: delivered,
    devicesFailed: failed,
    stored: true
  });
}


async function notifyAllActiveAdmins(env, title, message, type, targetMenu, eventKey, createdBy) {
  const accounts = await dbGet(env, "accounts") || {};
  const recipients = Object.entries(accounts).filter(([, account]) =>
    account &&
    ["active", "aktif"].includes(cleanString(account.status, 30).toLowerCase()) &&
    ["admin", "super_admin"].includes(cleanString(account.role, 30).toLowerCase())
  );
  await Promise.all(recipients.map(([uid]) =>
    notifySpecificUid(env, uid, title, message, type, targetMenu, eventKey + "-" + uid, createdBy)
  ));
}

async function notifySpecificUid(env, uid, title, message, type, targetMenu, eventKey, createdBy) {
  const eventId = await notificationTokenKey(eventKey);
  if (await dbGet(env, "notificationEvents/" + eventId)) return;
  const notificationId = randomId();
  const timestamp = now();
  await dbPatch(env, "", {
    ["notifications/" + uid + "/" + notificationId]: {
      id: notificationId, title, message, type, targetMenu,
      createdAt: timestamp, isRead: false, createdBy
    },
    ["notificationEvents/" + eventId]: {
      notificationId, createdAt: timestamp, createdBy
    }
  });
  const tokenRecords = await dbGet(env, "deviceTokens/" + uid) || {};
  const entries = Object.entries(tokenRecords);
  for (let i = 0; i < entries.length; i += 40) {
    await Promise.all(entries.slice(i, i + 40).map(async ([key, record]) => {
      if (!record || typeof record.token !== "string") return;
      try {
        const result = await sendFcmMessage(env, record.token, { title, message }, {
          notificationId, title, message, type, targetMenu, psj_target_menu: targetMenu, createdAt: String(timestamp)
        });
        if (result.invalid) await dbDelete(env, "deviceTokens/" + uid + "/" + key);
      } catch (error) {
        console.error("FCM notification send failed:", error.message);
      }
    }));
  }
}

// ============================================================
// ROUTER
// ============================================================

async function handleRequest(request, env) {
  if (request.method === "OPTIONS") {
    return new Response(null, {
      status: 204,
      headers: {
        "Access-Control-Allow-Origin": "*",
        "Access-Control-Allow-Methods": "POST, OPTIONS",
        "Access-Control-Allow-Headers":
          "Content-Type, Authorization, X-Firebase-ID-Token",
        "Access-Control-Max-Age": "86400"
      }
    });
  }

  if (request.method !== "POST") {
    return failure(
      "Method tidak didukung.",
      405
    );
  }

  let body;

  try {
    body = await readJsonBody(request);
  } catch (error) {
    return failure(error.message, 400);
  }

  const action = cleanString(body.action, 80);

  try {
    // Pendaftaran token HP anggota untuk notifikasi.
    if (action === "registerNotificationDevice") {
      return await registerNotificationDevice(env, request, body);
    }

    // Pengiriman notifikasi komunitas dan pribadi.
    if (action === "dispatchNotification") {
      return await dispatchPSJNotification(env, request, body);
    }

    // Endpoint login anggota.
    if (action === "memberLogin") {
      return await processMemberLogin(env, body, request);
    }

    // Endpoint reset password anggota.
    if (action === "memberPasswordReset") {
      return await processMemberPasswordReset(env, body, request);
    }

    const isLegacyRegistrationApproval =
      !action && validRegistrationId(cleanString(body.registrationId, 200));

    const adminAction = ["verifyRegistrationByAdmin", "verifyResignationByAdmin"].includes(action);
    const superAdminActions = [
      "manageAdmin",
      "approveMemberEmailChange",
      "decideRegistrationBySuperAdmin",
      "decideResignationBySuperAdmin",
      "decideProfileChange",
      "migrateMemberPrivateData"
    ].includes(action) || isLegacyRegistrationApproval;

    if (!adminAction && !superAdminActions) {
      return failure("Action tidak dikenal.", 400, "UNKNOWN_ACTION");
    }

    if (adminAction) {
      await verifyAdmin(env, request, body);
      if (action === "verifyResignationByAdmin") return await processResignationDecision(env, body, "admin");
      return await processRegistrationAdminVerification(env, body);
    }

    await verifySuperAdmin(env, request, body);

    if (action === "decideResignationBySuperAdmin") return await processResignationDecision(env, body, "superadmin");

    if (action === "decideProfileChange") return await processProfileChangeDecision(env, body);

    if (action === "migrateMemberPrivateData") {
      return await processMemberPrivateDataMigration(env, body);
    }

    if (action === "manageAdmin") {
      return await processManageAdmin(env, body);
    }

    if (action === "approveMemberEmailChange") {
      return await processMemberEmailChange(env, body);
    }

    if (action === "decideRegistrationBySuperAdmin") {
      const decisionRequestId = cleanString(body.registrationId, 200);
      const decisionRequest = validRegistrationId(decisionRequestId)
        ? await dbGet(env, "registrationRequests/" + decisionRequestId)
        : null;
      if (body.approved === true) {
        return await (decisionRequest?.requestType === "legacy_activation"
          ? processLegacyActivationApproval(env, body)
          : processRegistrationApproval(env, body));
      }
      if (body.approved === false) {
        return await processRegistrationSuperAdminRejection(env, body);
      }
      return failure("Keputusan Super Admin tidak valid.", 400);
    }

    if (isLegacyRegistrationApproval) {
      const legacyDecisionId = cleanString(body.registrationId, 200);
      const legacyDecisionRequest = await dbGet(env, "registrationRequests/" + legacyDecisionId);
      if (legacyDecisionRequest?.requestType === "legacy_activation") {
        return await processLegacyActivationApproval(env, body);
      }
      return await processRegistrationApproval(env, body);
    }

    return failure(
      "Action tidak dikenal.",
      400,
      "UNKNOWN_ACTION"
    );

  } catch (error) {
    console.error(
      "PSJ Worker error:",
      {
        action: action || "registrationApproval",
        message: error.message,
        status: error.status || 500,
        firebasePath: error.firebasePath || null,
        firebaseReason: error.firebaseReason || null
      }
    );

    const firebaseReadDenied =
      action === "memberLogin" &&
      Boolean(error.firebasePath) &&
      [401, 403].includes(error.status);

    const diagnosticPath =
      typeof error.firebasePath === "string" &&
      error.firebasePath.startsWith("_systemRateLimits/")
        ? "_systemRateLimits/(hash disembunyikan)"
        : error.firebasePath;

    const authCode = String(error.firebaseCode || error.message || "").toUpperCase();
    const knownAuthMessage =
      authCode.includes("EMAIL_EXISTS")
        ? "Email tersebut sudah terdaftar di Firebase Authentication. Akun tidak dibuat ulang demi keamanan. Perlu pemeriksaan kecocokan akun lama."
        : authCode.includes("OPERATION_NOT_ALLOWED")
          ? "Metode Email/Password Firebase Authentication belum diaktifkan."
          : authCode.includes("API_KEY_INVALID")
            ? "Kunci API Firebase pada Worker tidak valid."
            : authCode.includes("TOO_MANY_ATTEMPTS")
              ? "Terlalu banyak percobaan. Tunggu beberapa saat lalu coba kembali."
              : authCode.includes("INVALID_EMAIL")
                ? "Format email permintaan tidak valid."
                : "";
    const message = firebaseReadDenied
      ? "Firebase menolak pembacaan database. Jalur: " +
        diagnosticPath +
        ". HTTP " + error.status +
        ". Alasan: " +
        (error.firebaseReason || "tidak diberikan Firebase")
      : (
          String(error.message || "").startsWith("MISSING_ID_TOKEN_DIAGNOSTIC |") ||
          String(error.message || "").startsWith("FIREBASE_AUTH_TOKEN_DIAGNOSTIC |")
        )
        ? error.message.slice(0, 220)
        : error.status === 401
          ? "Sesi login tidak valid."
          : error.status === 403
          ? (error.message && error.message !== "Internal Server Error"
              ? error.message.slice(0, 220)
              : "Akses ditolak. Periksa role dan status akun Admin.")
          : knownAuthMessage
            ? knownAuthMessage
            : error.message.startsWith("Firebase database request gagal")
              ? "Firebase Database gagal (HTTP " + error.status + "). Path: " +
                (typeof error.firebasePath === "string"
                  ? error.firebasePath.replace(/registrationRequests\/[^/]+/g, "registrationRequests/[ID disamarkan]").slice(0, 100)
                  : "tidak diketahui") +
                ". Alasan: " +
                String(error.firebaseReason || "tidak diberikan Firebase")
                  .replace(/<[^>]*>/g, " ")
                  .replace(/[\r\n\t]+/g, " ")
                  .slice(0, 140)
              : error.message && error.message !== "Internal Server Error"
                ? error.message.slice(0, 220)
                : "Permintaan gagal diproses. Silakan coba kembali.";

    const status =
      error.status === 401 ? 401 :
      error.status === 403 ? 403 :
      error.status === 409 || error.status === 412 ? 409 :
      500;

    return failure(
      message,
      status,
      "PROCESSING_ERROR"
    );
  }
}


// ============================================================
// CLOUDFLARE ENTRY POINT
// ============================================================

export default {
  async fetch(request, env, ctx) {
    return handleRequest(request, env);
  }
};

// Deployment trigger: force fresh publish and verify Super Admin token diagnostics (2026-12-22).
