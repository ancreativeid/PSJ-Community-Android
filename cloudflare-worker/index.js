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
        "Content-Type, Authorization",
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

function validResignationDate(value) {
  const match = /^(\d{4})-(\d{2})-(\d{2})$/.exec(value);
  if (!match) return false;
  const year = Number(match[1]), month = Number(match[2]), day = Number(match[3]);
  const date = new Date(Date.UTC(year, month - 1, day));
  return year >= 2000 &&
    date.getUTCFullYear() === year &&
    date.getUTCMonth() === month - 1 &&
    date.getUTCDate() === day &&
    date.getTime() >= Date.UTC(
      new Date().getUTCFullYear(),
      new Date().getUTCMonth(),
      new Date().getUTCDate()
    );
}

function normalizeEmail(value) {
  return cleanString(value, 254).toLowerCase();
}

function validEmail(value) {
  return /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(value);
}

function validBirthDate(value) {
  const match = /^(\d{2})-(\d{2})-(\d{4})$/.exec(value);
  if (!match) return false;
  const day = Number(match[1]), month = Number(match[2]), year = Number(match[3]);
  const date = new Date(Date.UTC(year, month - 1, day));
  const currentYear = new Date().getUTCFullYear();
  const today = new Date();
  const todayUtc = Date.UTC(today.getUTCFullYear(), today.getUTCMonth(), today.getUTCDate());
  return year >= 1900 && year <= currentYear && date.getTime() <= todayUtc &&
    date.getUTCFullYear() === year && date.getUTCMonth() === month - 1 &&
    date.getUTCDate() === day;
}
function digitsOnly(value) { return value.replace(/\D/g, ""); }
function validateNewRegistration(body) {
  const data = {
    name: cleanString(body.name, 150), nickname: cleanString(body.nickname, 100),
    whatsapp: cleanString(body.whatsapp, 40), email: normalizeEmail(body.email),
    address: cleanString(body.address, 500), birthDate: cleanString(body.birthDate, 20),
    gender: cleanString(body.gender, 30), region: cleanString(body.region, 100),
    emergencyContact: cleanString(body.emergencyContact, 100), reason: cleanString(body.reason, 1000)
  };
  if (data.name.length < 3) throw Object.assign(new Error("Nama lengkap minimal 3 karakter."), { status: 400 });
  if (data.nickname.length > 80) throw Object.assign(new Error("Nama panggilan terlalu panjang."), { status: 400 });
  if (!validEmail(data.email)) throw Object.assign(new Error("Format email tidak valid."), { status: 400 });
  if (digitsOnly(data.whatsapp).length < 8 || digitsOnly(data.whatsapp).length > 15) throw Object.assign(new Error("Nomor WhatsApp harus berisi 8–15 digit."), { status: 400 });
  if (data.address.length < 5) throw Object.assign(new Error("Alamat domisili minimal 5 karakter."), { status: 400 });
  if (!validBirthDate(data.birthDate)) throw Object.assign(new Error("Tanggal lahir harus valid dengan format DD-MM-YYYY."), { status: 400 });
  if (!["Laki-laki", "Perempuan"].includes(data.gender)) throw Object.assign(new Error("Jenis kelamin tidak valid."), { status: 400 });
  if (data.region.length < 2) throw Object.assign(new Error("Wilayah domisili wajib diisi."), { status: 400 });
  if (digitsOnly(data.emergencyContact).length < 8 || digitsOnly(data.emergencyContact).length > 15) throw Object.assign(new Error("Kontak darurat harus berisi 8–15 digit."), { status: 400 });
  if (data.reason.length < 10) throw Object.assign(new Error("Alasan bergabung minimal 10 karakter."), { status: 400 });
  return data;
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
      "https://www.googleapis.com/auth/firebase.messaging",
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

  return DB_URL + (safePath ? "/" + safePath : "") + ".json";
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

async function sendEmailVerification(env, idToken) {
  return identityRequest(env, "accounts:sendOobCode", {
    requestType: "VERIFY_EMAIL",
    idToken
  });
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

async function verifyUserToken(env, request) {
  const authorization =
    request.headers.get("Authorization") || "";

  if (!authorization.startsWith("Bearer ")) {
    const error = new Error("Sesi login diperlukan.");
    error.status = 401;
    throw error;
  }

  const idToken = authorization.slice(7).trim();

  if (!idToken) {
    const error = new Error("Token login tidak valid.");
    error.status = 401;
    throw error;
  }

  const result = await lookupIdToken(env, idToken);

  const user = result.users?.[0];

  if (!user || user.disabled) {
    const error = new Error("Sesi login tidak valid.");
    error.status = 401;
    throw error;
  }

  const account = await dbGet(env, "accounts/" + user.localId);
  if (!account || !["active", "aktif"].includes(cleanString(account.status, 30).toLowerCase())) {
    const error = new Error("Akun tidak aktif. Sesi tidak lagi memiliki akses.");
    error.status = 403;
    throw error;
  }

  return {
    uid: user.localId,
    email: user.email || "",
    idToken
  };
}

async function verifySuperAdmin(env, request) {
  const user = await verifyUserToken(env, request);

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

  if (!account || role !== "super_admin" || status !== "active") {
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
  if (account.emailVerificationRequired === true && authResult.emailVerified !== true) {
    const verificationIp = request.headers.get("CF-Connecting-IP") || "unknown";
    const resendLimit = await consumeRateLimit(
      env, "registration-email-verification:" + uid + ":" + verificationIp,
      2, 30 * 60 * 1000
    );
    let resent = false;
    if (resendLimit.allowed) {
      try {
        await sendEmailVerification(env, authResult.idToken);
        resent = true;
      } catch (verificationError) {
        console.error("Login verification email resend failed:", verificationError.message);
      }
    }
    return failure(
      resent
        ? "Email belum diverifikasi. Tautan verifikasi baru telah dikirim. Periksa kotak masuk dan folder spam."
        : "Email belum diverifikasi. Periksa kotak masuk dan folder spam, lalu coba kembali nanti.",
      403,
      "EMAIL_NOT_VERIFIED"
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
// PUBLIC MEMBER REGISTRATION SUBMISSION
// ============================================================
async function submitMemberRegistration(env, body, request) {
  const data = validateNewRegistration(body);
  if (cleanString(body.website, 200)) return failure("Permintaan pendaftaran tidak valid.", 400, "INVALID_SUBMISSION");
  const ip = request.headers.get("CF-Connecting-IP") || "unknown";
  const ipLimit = await consumeRateLimit(env, "new-registration:ip:" + ip, 4, 60 * 60 * 1000);
  if (!ipLimit.allowed) return failure("Terlalu banyak pendaftaran dari perangkat/jaringan ini. Coba kembali nanti.", 429, "RATE_LIMITED");
  const emailLimit = await consumeRateLimit(env, "new-registration:email:" + data.email, 3, 24 * 60 * 60 * 1000);
  if (!emailLimit.allowed) return failure("Terlalu banyak permintaan menggunakan email ini. Coba kembali besok.", 429, "RATE_LIMITED");
  await assertRegistrationEmailAvailable(env, data.email, null);
  const registrationId = randomId();
  const timestamp = now();
  await dbPut(env, "registrationRequests/" + registrationId, {
    id: registrationId, requestType: "new_registration", ...data,
    status: "pending_admin", adminNote: "", superAdminNote: "",
    submittedAt: timestamp, verifiedAt: 0, approvedAt: 0
  });
  try {
    await notifyActiveAdmins(
      env,
      "Pendaftaran Anggota Baru",
      "Ada pendaftaran baru dari " + cleanString(data.name, 120) + " yang menunggu verifikasi.",
      "membership",
      "Verifikasi Pendaftaran",
      "registration-submitted-" + registrationId,
      SUPER_ADMIN_UID
    );
  } catch (notificationError) {
    console.error("New registration notification failed:", notificationError.message);
  }
  return success({ message: "Pendaftaran berhasil dikirim untuk verifikasi Admin.", registrationId });
}

// ============================================================
// REGISTRATION APPROVAL
// ============================================================

async function verifyAdmin(env, request) {
  const user = await verifyUserToken(env, request);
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
  const isVerifiedPSJ006Admin =
    memberId === PSJ006_MEMBER_ID &&
    user.uid === PSJ006_ADMIN_UID &&
    role === "admin";

  // PSJ-006 is the designated special Admin. The account record is the
  // authoritative role for this exact UID; the member profile may store
  // the organizational position (e.g. Bendahara + Sekre) rather than
  // the access-control role "admin". All other Admins must still have
  // role=admin in both account and active member profile.
  if (
    !found ||
    !memberIsActive(found.data) ||
    (!isVerifiedPSJ006Admin &&
      cleanString(found.data.role, 30).toLowerCase() !== "admin")
  ) {
    const error = new Error("Profil Admin tidak aktif atau role tidak sesuai.");
    error.status = 403;
    throw error;
  }

  return user;
}

async function processRegistrationAdminVerification(env, body, user) {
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
        await notifyActiveAdmins(
          env,
          approved ? "Pendaftaran Lolos Verifikasi Admin" : "Pendaftaran Ditolak Admin",
          cleanString(registration.name, 120) + (approved
            ? " telah lolos verifikasi Admin dan menunggu keputusan Super Admin."
            : " tidak lolos verifikasi pendaftaran."),
          "membership",
          "Verifikasi Pendaftaran",
          "registration-admin-decision-" + registrationId,
          user?.uid || "system"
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
      rejectedAt: timestamp
    };

    try {
      await dbConditionalPut(env, path, updated, current.etag);
      return success({ message: "Pendaftaran berhasil ditolak oleh Super Admin." });
    } catch (error) {
      if (error.status === 412) continue;
      throw error;
    }
  }

  return failure("Data pendaftaran berubah. Muat ulang lalu coba kembali.", 409);
}


/**
 * Legacy activation: bind an existing canonical member record to a new
 * Firebase Auth identity. Never reserve an ID or write a member profile.
 */
async function submitLegacyActivationRequest(env, body, request) {
  const memberId = normalizeMemberId(body.memberId);
  const email = normalizeEmail(body.email);
  if (!validMemberId(memberId) || !validEmail(email)) {
    return failure("ID PSJ atau email tidak valid.", 400);
  }
  const ip = request.headers.get("CF-Connecting-IP") || "unknown";
  const limit = await consumeRateLimit(env, "legacy-activation:" + memberId + ":" + ip, 5, 60 * 60 * 1000);
  if (!limit.allowed) return failure("Terlalu banyak permintaan aktivasi. Coba kembali nanti.", 429, "RATE_LIMITED");

  const member = await dbGet(env, "members/active/" + memberId);
  if (!member || typeof member !== "object" || !memberIsActive(member)) {
    return failure("ID PSJ tidak ditemukan sebagai anggota aktif. Hubungi pengurus.", 404);
  }
  const linked = await findAccountByMemberId(env, memberId);
  if (linked) return failure("ID PSJ ini sudah memiliki akun. Gunakan fitur Lupa Password.", 409, "ALREADY_ACTIVATED");

  const accounts = await getAllAccounts(env);
  for (const account of Object.values(accounts)) {
    if (account && normalizeEmail(account.email) === email) {
      return failure("Email sudah terhubung dengan akun PSJ lain.", 409);
    }
  }
  const requests = await dbGet(env, "registrationRequests") || {};
  for (const [id, item] of Object.entries(requests)) {
    if (item?.requestType === "legacy_activation" &&
        normalizeMemberId(item.memberId) === memberId &&
        ["pending_admin", "pending_superadmin", "provisioning", "committing"].includes(item.status)) {
      return failure("Permintaan aktivasi untuk ID ini masih dalam pemeriksaan.", 409);
    }
  }

  const registrationId = randomId();
  const timestamp = now();
  await dbPut(env, "registrationRequests/" + registrationId, {
    id: registrationId,
    requestType: "legacy_activation",
    memberId,
    name: cleanString(member.name || member.nama || "", 150),
    email,
    status: "pending_admin",
    submittedAt: timestamp
  });
  try {
    await notifyActiveAdmins(
      env,
      "Aktivasi Anggota Lama Menunggu Pemeriksaan",
      cleanString(member.name || member.nama || memberId, 120) + " (" + memberId + ") mengajukan aktivasi akun.",
      "membership",
      "Verifikasi Pendaftaran",
      "legacy-activation-submitted-" + registrationId,
      SUPER_ADMIN_UID
    );
  } catch (notificationError) {
    console.error("Legacy activation notification failed:", notificationError.message);
  }
  return success({ message: "Permintaan aktivasi berhasil dikirim untuk pemeriksaan pengurus.", registrationId });
}

async function resendLegacyActivationPasswordEmail(env, body) {
  const registrationId = cleanString(body.registrationId, 200);
  if (!validRegistrationId(registrationId)) return failure("ID permintaan tidak valid.", 400);
  const request = await dbGet(env, "registrationRequests/" + registrationId);
  if (!request || request.requestType !== "legacy_activation" || request.status !== "approved") {
    return failure("Aktivasi anggota lama belum disetujui atau tidak ditemukan.", 409);
  }
  const memberId = normalizeMemberId(request.memberId);
  const email = normalizeEmail(request.email);
  if (!validMemberId(memberId) || !validEmail(email)) return failure("Data aktivasi tidak valid.", 409);
  const linked = await findAccountByMemberId(env, memberId);
  if (!linked || linked.account.status !== "active" || normalizeEmail(linked.account.email) !== email) {
    return failure("Pemetaan akun anggota tidak cocok. Email tidak dikirim.", 409);
  }
  await sendPasswordReset(env, email);
  await dbPatch(env, "", {
    ["registrationRequests/" + registrationId + "/passwordEmailSentAt"]: now(),
    ["registrationRequests/" + registrationId + "/passwordEmailStatus"]: "sent"
  });
  return success({ message: "Email pengaturan password berhasil dikirim ulang.", memberId, emailSent: true });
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

    authResult = await createAuthUser(env, email);
    const uid = authResult.localId;
    if (!uid) throw new Error("Firebase Authentication tidak mengembalikan UID.");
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
    return success({ message: "Akun berhasil dihubungkan ke ID anggota lama.", memberId, emailSent });
  } catch (error) {
    if (!committed && authResult?.idToken) {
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

    // Buat akun Authentication.
    authResult = await createAuthUser(env, email);

    const uid = authResult.localId;

    if (!uid || !authResult.idToken) {
      throw new Error(
        "Firebase tidak mengembalikan identitas akun."
      );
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
      email,
      whatsapp: cleanString(registration.whatsapp, 40),
      address: cleanString(registration.address, 500),
      birthDate: cleanString(registration.birthDate, 50),
      gender: cleanString(registration.gender, 30),
      region: cleanString(registration.region, 100),
      emergencyContact: cleanString(
        registration.emergencyContact,
        100
      ),
      reason: cleanString(registration.reason, 1000),
      position: "",
      division: "",
      joinDate: new Date(timestamp).toISOString().slice(0, 10),
      status: "active",
      role: "member",
      createdAt: timestamp
    };

    const account = {
      email,
      displayName,
      memberId,
      role: "member",
      status: "active",
      emailVerificationRequired: true,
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
      ["accounts/" + uid]: account,
      ["registrationRequests/" + registrationId + "/status"]:
        "approved",
      ["registrationRequests/" + registrationId + "/memberId"]:
        memberId,
      ["registrationRequests/" + registrationId + "/superAdminNote"]:
        note,
      ["registrationRequests/" + registrationId + "/approvedAt"]:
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
    try {
      await notifyActiveAdmins(
        env,
        "Data Anggota Baru",
        displayName + " (" + memberId + ") telah resmi ditambahkan ke Data Anggota PSJ.",
        "membership",
        "Data Anggota",
        "member-record-created-" + registrationId,
        SUPER_ADMIN_UID
      );
    } catch (notificationError) {
      console.error("New member admin notification failed:", notificationError.message);
    }

    let emailVerificationSent = false;
    let passwordEmailSent = false;
    try {
      await sendEmailVerification(env, authResult.idToken);
      emailVerificationSent = true;
    } catch (error) {
      console.error("Registration email verification failed:", error.message);
    }
    try {
      await sendPasswordReset(env, email);
      passwordEmailSent = true;
    } catch (error) {
      console.error("Password email failed:", error.message);
    }
    return success({
      message: "Pendaftaran disetujui. Anggota wajib memverifikasi email sebelum login.",
      memberId,
      emailSent: passwordEmailSent,
      emailVerificationSent,
      passwordEmailSent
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

  const existingAccount =
    await findAccountByMemberId(env, memberId);

  let uid = existingAccount?.uid || null;

  let createdAuth = null;

  const oldEmail = existingAccount?.account?.email ||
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

    // Update account + canonical member profile.
    await dbPatch(env, "", {
      ["accounts/" + uid]: account,
      ["members/active/" + memberId]: {
        ...member,
        id: memberId,
        email,
        role: resolvedRole,
        status: "active",
        updatedAt: timestamp
      }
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
        const [savedAccount, savedMember] = await Promise.all([
          dbGet(env, "accounts/" + uid),
          dbGet(env, "members/active/" + memberId)
        ]);

        databaseStateVerified = true;
        databaseCommitted =
          savedAccount &&
          normalizeMemberId(savedAccount.memberId) === memberId &&
          normalizeEmail(savedAccount.email) === email &&
          savedMember &&
          normalizeMemberId(savedMember.id || memberId) === memberId &&
          normalizeEmail(savedMember.email) === email;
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



async function submitResignation(env, body, request) {
  const memberId = normalizeMemberId(body.memberId);
  const resignationDate = cleanString(body.resignationDate, 10);
  const reason = cleanString(body.reason, 1000);
  const description = cleanString(body.description, 3000);

  if (!validMemberId(memberId)) return failure("ID anggota tidak valid.", 400);
  if (!validResignationDate(resignationDate)) {
    return failure("Tanggal efektif harus valid dengan format YYYY-MM-DD dan tidak boleh sebelum hari ini.", 400);
  }
  if (reason.length < 5) return failure("Alasan pengunduran diri minimal 5 karakter.", 400);

  const user = await verifyUserToken(env, request);
  const account = await dbGet(env, "accounts/" + user.uid);
  if (normalizeMemberId(account?.memberId) !== memberId) {
    return failure("ID anggota tidak sesuai dengan akun yang sedang login.", 403);
  }
  if (!["member", "admin"].includes(cleanString(account?.role, 30).toLowerCase())) {
    return failure("Akun ini tidak dapat mengajukan pengunduran diri.", 403);
  }

  const member = await getActiveMember(env, memberId);
  if (!member || !memberIsActive(member.data)) {
    return failure("Data anggota aktif tidak ditemukan.", 409);
  }

  const clientIp = request.headers.get("CF-Connecting-IP") || "unknown";
  const limit = await consumeRateLimit(
    env, "resignation:" + memberId + ":" + clientIp, 3, 60 * 60 * 1000
  );
  if (!limit.allowed) {
    return failure("Terlalu banyak pengajuan. Coba kembali setelah beberapa saat.", 429, "RATE_LIMITED");
  }

  const indexPath = "resignationRequestsByMember/" + memberId;
  for (let attempt = 0; attempt < 8; attempt++) {
    const current = await dbGetWithEtag(env, indexPath);
    const history = current.data && typeof current.data === "object" ? current.data : {};
    const pending = Object.values(history).some(item =>
      item && ["pending_admin", "pending_superadmin", "processing_approved"].includes(
        cleanString(item.status, 40)
      )
    );
    if (pending) return failure("Pengajuan pengunduran diri Anda masih diproses.", 409);

    const requestId = "res_" + crypto.randomUUID().replace(/-/g, "");
    const timestamp = now();
    const item = {
      id: requestId,
      memberId,
      memberName: cleanString(account.displayName || member.data.name || member.data.nama, 150),
      email: normalizeEmail(account.email || user.email),
      resignationDate,
      reason,
      description,
      status: "pending_admin",
      adminNote: "",
      superAdminNote: "",
      submittedAt: timestamp,
      verifiedAt: 0,
      decidedAt: 0
    };
    const nextHistory = { ...history, [requestId]: item };

    try {
      await dbConditionalPut(env, indexPath, nextHistory, current.etag || "null_etag");
      try {
        await dbPut(env, "resignationRequests/" + requestId, item);
      } catch (writeError) {
        try { await dbDelete(env, indexPath + "/" + requestId); }
        catch (rollbackError) {
          console.error("Resignation submission rollback failed:", rollbackError.message);
        }
        throw writeError;
      }
      try {
        await notifyActiveAdmins(
          env,
          "Pengajuan Pengunduran Diri Anggota",
          cleanString(item.memberName || memberId, 120) + " mengajukan pengunduran diri dan menunggu verifikasi.",
          "membership",
          "Pengunduran Diri",
          "resignation-submitted-" + requestId,
          user.uid
        );
      } catch (notificationError) {
        console.error("Resignation submission notification failed:", notificationError.message);
      }
      return success({
        message: "Pengajuan pengunduran diri berhasil dikirim dan menunggu verifikasi Admin.",
        requestId,
        status: "pending_admin"
      });
    } catch (error) {
      if (error.status === 412) continue;
      throw error;
    }
  }
  return failure("Pengajuan berubah karena permintaan bersamaan. Silakan coba kembali.", 409);
}


async function submitAdminMemberRemoval(env, body, request) {
  const user = await verifyAdmin(env, request);
  const memberId = normalizeMemberId(body.memberId);
  const effectiveDate = cleanString(body.resignationDate, 10);
  const reason = cleanString(body.reason, 1000);
  const description = cleanString(body.description, 3000);
  if (!validMemberId(memberId)) return failure("ID anggota tidak valid.", 400);
  if (memberId === PSJ006_MEMBER_ID) return failure("PSJ-006 dilindungi dan tidak dapat dikeluarkan melalui fitur ini.", 403);
  if (!validResignationDate(effectiveDate)) return failure("Tanggal efektif harus valid dengan format YYYY-MM-DD dan tidak boleh sebelum hari ini.", 400);
  if (reason.length < 5) return failure("Alasan pengeluaran minimal 5 karakter.", 400);
  const member = await getActiveMember(env, memberId);
  if (!member || !memberIsActive(member.data)) return failure("Profil anggota aktif tidak ditemukan.", 409);
  const adminUid = user.uid;
  const requestId = "res_" + crypto.randomUUID().replace(/-/g, "");
  const timestamp = now();
  const item = {
    id: requestId, requestType: "admin_removal", memberId,
    memberName: cleanString(member.data.name || member.data.nama || member.data.namaLengkap, 150),
    email: cleanString(member.data.email, 254),
    resignationDate: effectiveDate, reason, description,
    status: "pending_superadmin", adminNote: "Diajukan oleh Admin " + cleanString(adminUid, 100),
    superAdminNote: "", submittedAt: timestamp, verifiedAt: timestamp, decidedAt: 0,
    initiatedBy: adminUid
  };
  const indexPath = "resignationRequestsByMember/" + memberId;
  for (let attempt = 0; attempt < 8; attempt++) {
    const current = await dbGetWithEtag(env, indexPath);
    const history = current.data && typeof current.data === "object" ? current.data : {};
    const pending = Object.values(history).some(entry => entry && ["pending_admin", "pending_superadmin", "processing_approved"].includes(cleanString(entry.status, 40)));
    if (pending) return failure("Anggota sudah memiliki pengajuan pengunduran diri yang belum selesai.", 409);
    try {
      await dbConditionalPut(env, indexPath, { ...history, [requestId]: item }, current.etag || "null_etag");
      try {
        await dbPut(env, "resignationRequests/" + requestId, item);
      } catch (error) {
        try { await dbDelete(env, indexPath + "/" + requestId); } catch (rollbackError) { console.error("Admin removal rollback failed:", rollbackError.message); }
        throw error;
      }
      try {
        await notifySpecificUid(env, SUPER_ADMIN_UID, "Pengeluaran Anggota Menunggu Persetujuan", item.memberName + " (" + memberId + ") diajukan untuk dikeluarkan oleh Admin.", "membership", "Pengeluaran Anggota", "admin-removal-" + requestId, SUPER_ADMIN_UID);
      } catch (notificationError) { console.error("Admin removal notification failed:", notificationError.message); }
      return success({ message: "Pengajuan pengeluaran anggota dikirim ke Super Admin.", requestId, status: "pending_superadmin" });
    } catch (error) { if (error.status === 412) continue; throw error; }
  }
  return failure("Data berubah karena permintaan bersamaan. Muat ulang lalu coba kembali.", 409);
}

async function processResignationDecision(env, body, stage) {
  const requestId = cleanString(body.requestId, 200);
  if (!validRegistrationId(requestId) || typeof body.approved !== "boolean") {
    return failure("Data pengajuan pengunduran diri tidak valid.", 400);
  }

  const path = "resignationRequests/" + requestId;
  for (let attempt = 0; attempt < 8; attempt++) {
    const current = await dbGetWithEtag(env, path);
    const item = current.data;
    if (!item) return failure("Pengajuan pengunduran diri tidak ditemukan.", 404);

    const memberId = normalizeMemberId(item.memberId);
    if (!validMemberId(memberId)) return failure("ID anggota pada pengajuan tidak valid.", 400);
    const indexPath = "resignationRequestsByMember/" + memberId + "/" + requestId;
    const timestamp = now();

    // Recover a previous Admin approval if the main record committed but index sync failed.
    if (stage === "admin" && item.status === (body.approved ? "pending_superadmin" : "rejected")) {
      const expectedNote = cleanString(body.note, 1000);
      const indexUpdates = {
        [indexPath + "/status"]: item.status,
        [indexPath + "/adminNote"]: item.adminNote || "",
        [indexPath + "/verifiedAt"]: Number(item.verifiedAt || 0),
        [indexPath + "/decidedAt"]: Number(item.decidedAt || 0)
      };
      await dbPatch(env, "", indexUpdates);
      return success({ message: "Status pengajuan dan riwayat berhasil disinkronkan.", status: item.status });
    }

    // Recover a previous Super Admin decision if the index update failed.
    if (stage === "superadmin" && ["approved", "rejected"].includes(item.status)) {
      await dbPatch(env, "", {
        [indexPath + "/status"]: item.status,
        [indexPath + "/superAdminNote"]: item.superAdminNote || "",
        [indexPath + "/decidedAt"]: Number(item.decidedAt || 0)
      });
      return success({ message: "Keputusan dan riwayat berhasil disinkronkan.", status: item.status });
    }

    const expected = stage === "admin" ? "pending_admin" : "pending_superadmin";
    if (item.status !== expected && !(stage === "superadmin" && item.status === "processing_approved")) {
      return failure("Status pengajuan sudah berubah atau bukan tahap yang sesuai.", 409);
    }

    let finalMatch = null;
    let finalMember = null;
    if (stage === "superadmin" && body.approved) {
      finalMatch = await findAccountByMemberId(env, memberId);
      const isAdminRemoval = item.requestType === "admin_removal";
      if (!finalMatch && !isAdminRemoval) return failure("Akun anggota tidak ditemukan.", 404);
      if ((finalMatch && finalMatch.uid === SUPER_ADMIN_UID) || memberId === PSJ006_MEMBER_ID) {
        return failure("Akun pengurus khusus tidak dapat dinonaktifkan melalui pengajuan ini.", 403);
      }
      if (finalMatch && !["active", "aktif"].includes(cleanString(finalMatch.account.status, 30).toLowerCase())) {
        return failure("Akun anggota sudah tidak aktif. Periksa arsip sebelum melanjutkan.", 409);
      }
      finalMember = await getActiveMember(env, memberId);
      if (!finalMember || !memberIsActive(finalMember.data)) {
        return failure("Profil anggota aktif tidak ditemukan. Pengarsipan dibatalkan agar data tidak hilang.", 409);
      }
    }

    const status = stage === "admin"
      ? (body.approved ? "pending_superadmin" : "rejected")
      : (body.approved ? "processing_approved" : "rejected");

    const updated = {
      ...item,
      status,
      ...(stage === "admin"
        ? { adminNote: cleanString(body.note, 1000), verifiedAt: timestamp }
        : { superAdminNote: cleanString(body.note, 1000), decidedAt: timestamp })
    };

    if (item.status !== "processing_approved") {
      try {
        await dbConditionalPut(env, path, updated, current.etag || "null_etag");
      } catch (error) {
        if (error.status === 412) continue;
        throw error;
      }
    }

    if (stage === "admin") {
      await dbPatch(env, "", {
        [indexPath + "/status"]: updated.status,
        [indexPath + "/adminNote"]: updated.adminNote,
        [indexPath + "/verifiedAt"]: updated.verifiedAt
      });
    } else if (!body.approved) {
      await dbPatch(env, "", {
        [indexPath + "/status"]: "rejected",
        [indexPath + "/superAdminNote"]: updated.superAdminNote,
        [indexPath + "/decidedAt"]: updated.decidedAt
      });
    } else {
      const match = finalMatch;
      const member = finalMember;
      const archive = {
        ...member.data,
        status: "inactive",
        aktif: false,
        resignationDate: cleanString(item.resignationDate, 10),
        resignationReason: cleanString(item.reason, 1000),
        exitType: item.requestType === "admin_removal" ? "admin_removal" : "member_resignation",
        resignationRequestId: requestId,
        resignedAt: Number(updated.decidedAt || timestamp),
        archivedAt: timestamp
      };

      // A single multi-location PATCH commits the final request, history, account,
      // active-profile removal and non-active archive together.
      const finalUpdates = {
        ["resignationRequests/" + requestId + "/status"]: "approved",
        ["resignationRequests/" + requestId + "/superAdminNote"]: updated.superAdminNote,
        ["resignationRequests/" + requestId + "/decidedAt"]: updated.decidedAt || timestamp,
        [indexPath + "/status"]: "approved",
        [indexPath + "/superAdminNote"]: updated.superAdminNote,
        [indexPath + "/decidedAt"]: updated.decidedAt || timestamp,
        ...(match ? {
          ["accounts/" + match.uid + "/status"]: "inactive",
          ["accounts/" + match.uid + "/updatedAt"]: timestamp
        } : {}),
        ["members/nonActive/" + memberId]: archive,
        ["members/active/" + memberId]: null,
        ["member/active/" + memberId]: null,
        ["active/" + memberId]: null,
        ["member/" + memberId]: null,
        ["members/" + memberId]: null,
        ["members/aktif/" + memberId]: null
      };
      await dbPatch(env, "", finalUpdates);
    }

    try {
      if (stage === "admin" && body.approved) {
        await notifyActiveAdmins(
          env,
          "Pengunduran Diri Lolos Verifikasi Admin",
          "Pengajuan dari " + cleanString(item.memberName || memberId, 120) + " menunggu keputusan Super Admin.",
          "membership", "Pengunduran Diri",
          "resignation-admin-" + requestId, SUPER_ADMIN_UID
        );
      } else {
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
      if (stage === "superadmin") {
        await notifyActiveAdmins(
          env,
          body.approved ? "Data Anggota Diarsipkan" : "Pengunduran Diri Diputuskan",
          body.approved
            ? cleanString(item.memberName || memberId, 120) + " telah dinonaktifkan dan diarsipkan."
            : "Pengajuan pengunduran diri " + cleanString(item.memberName || memberId, 120) + " telah ditolak.",
          "membership",
          "Data Anggota",
          "resignation-final-admins-" + requestId,
          SUPER_ADMIN_UID
        );
      }
    } catch (notificationError) {
      console.error("Resignation notification failed:", notificationError.message);
    }

    return success({
      message: stage === "superadmin" && body.approved
        ? "Pengunduran diri disetujui. Akun dinonaktifkan dan data anggota diarsipkan."
        : "Pengajuan pengunduran diri berhasil diproses.",
      status: stage === "superadmin" && body.approved ? "approved" : updated.status
    });
  }
  return failure("Pengajuan berubah. Muat ulang lalu coba kembali.", 409);
}

const PROFILE_CHANGE_FIELDS = new Set([
  "name", "nickname", "gender", "birthPlace", "birthDate", "position",
  "division", "region", "whatsapp", "address", "instagram", "tiktok", "photoUrl", "photoBackUrl"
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
        updates["members/active/" + memberId + "/" + field] = value;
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
      try {
        await notifyActiveAdmins(
          env,
          body.approved ? "Pembaruan Data Anggota Disetujui" : "Pengajuan Perubahan Data Anggota Ditolak",
          "Pengajuan perubahan data " + memberId + (body.approved ? " telah disetujui." : " telah ditolak."),
          "profile",
          "Data Anggota",
          "profile-change-admins-" + requestId,
          SUPER_ADMIN_UID
        );
      } catch (notificationError) {
        console.error("Profile admin notification failed:", notificationError.message);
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
  const isOwnProfileSubmission =
    type === "profile" &&
    audience === "admins" &&
    validMemberId(targetMemberId) &&
    normalizeMemberId(account.memberId) === targetMemberId;
  if (!isAdmin && !(type === "urc" && audience === "admins") && !isOwnProfileSubmission) {
    return failure("Anggota hanya dapat mengirim pemberitahuan laporan URC atau pengajuan profil miliknya kepada Admin.", 403);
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

  if (recipients.length === 0) {
    return failure(
      "Notifikasi tidak dikirim: tidak ditemukan akun PSJ aktif yang sesuai dengan tujuan penerima. Periksa status dan role akun anggota di Firebase.",
      404,
      "NOTIFICATION_RECIPIENTS_NOT_FOUND"
    );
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
    pushStatus: tokensToSend.length === 0 ? "no_registered_devices" : failed > 0 ? (delivered > 0 ? "partial" : "failed") : "sent",
    stored: true
  });
}


async function notifySpecificUid(env, uid, title, message, type, targetMenu, eventKey, createdBy) {
  const eventId = await notificationTokenKey(eventKey);
  if (await dbGet(env, "notificationEvents/" + eventId)) {
    return { duplicate: true, stored: true, devicesAttempted: 0, devicesDelivered: 0, devicesFailed: 0 };
  }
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
  const entries = Object.entries(tokenRecords).filter(([, record]) =>
    record && typeof record.token === "string" && record.token.length > 30
  );
  let delivered = 0;
  let failed = 0;
  for (let i = 0; i < entries.length; i += 40) {
    const results = await Promise.all(entries.slice(i, i + 40).map(async ([key, record]) => {
      try {
        const result = await sendFcmMessage(env, record.token, { title, message }, {
          notificationId, title, message, type, targetMenu, psj_target_menu: targetMenu, createdAt: String(timestamp)
        });
        if (result.invalid) await dbDelete(env, "deviceTokens/" + uid + "/" + key);
        return result.ok;
      } catch (error) {
        console.error("FCM notification send failed:", error.message);
        return false;
      }
    }));
    delivered += results.filter(Boolean).length;
    failed += results.filter(value => !value).length;
  }
  return {
    duplicate: false,
    stored: true,
    devicesAttempted: entries.length,
    devicesDelivered: delivered,
    devicesFailed: failed,
    pushStatus: entries.length === 0 ? "no_registered_devices" : failed > 0 ? "partial" : "sent"
  };
}
async function notifyActiveAdmins(env, title, message, type, targetMenu, eventKey, createdBy) {
  const accounts = await dbGet(env, "accounts") || {};
  const admins = Object.entries(accounts).filter(([, account]) =>
    account &&
    ["active", "aktif"].includes(cleanString(account.status, 30).toLowerCase()) &&
    ["admin", "super_admin"].includes(cleanString(account.role, 30).toLowerCase())
  );
  const results = await Promise.allSettled(admins.map(([uid]) =>
    notifySpecificUid(
      env, uid, title, message, type, targetMenu,
      eventKey + "-" + uid, createdBy
    )
  ));
  const failed = results.filter(result => result.status === "rejected").length;
  if (failed) console.error("Admin notification failures:", failed, "of", admins.length);
  return { recipients: admins.length, failed };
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
          "Content-Type, Authorization",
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
    // Pendaftaran calon anggota baru melalui endpoint publik yang tervalidasi.
    if (action === "submitMemberRegistration") {
      return await submitMemberRegistration(env, body, request);
    }

    // Pengajuan pengunduran diri anggota melalui endpoint tervalidasi.
    if (action === "submitResignation") {
      return await submitResignation(env, body, request);
    }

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

    if (action === "submitLegacyActivationRequest") {
      return await submitLegacyActivationRequest(env, body, request);
    }

    const isLegacyRegistrationApproval =
      !action && validRegistrationId(cleanString(body.registrationId, 200));

    const adminAction = ["verifyRegistrationByAdmin", "verifyResignationByAdmin", "submitAdminMemberRemoval"].includes(action);
    const superAdminActions = [
      "manageAdmin",
      "approveMemberEmailChange",
      "decideRegistrationBySuperAdmin",
      "decideResignationBySuperAdmin",
      "decideProfileChange",
      "resendLegacyActivationPasswordEmail"
    ].includes(action) || isLegacyRegistrationApproval;

    if (!adminAction && !superAdminActions) {
      return failure("Action tidak dikenal.", 400, "UNKNOWN_ACTION");
    }

    if (adminAction) {
      const adminUser = await verifyAdmin(env, request);
      if (action === "verifyResignationByAdmin") return await processResignationDecision(env, body, "admin");
      if (action === "submitAdminMemberRemoval") return await submitAdminMemberRemoval(env, body, request);
      return await processRegistrationAdminVerification(env, body, adminUser);
    }

    await verifySuperAdmin(env, request);

    if (action === "decideResignationBySuperAdmin") return await processResignationDecision(env, body, "superadmin");

    if (action === "decideProfileChange") return await processProfileChangeDecision(env, body);

    if (action === "manageAdmin") {
      return await processManageAdmin(env, body);
    }

    if (action === "approveMemberEmailChange") {
      return await processMemberEmailChange(env, body);
    }

    if (action === "resendLegacyActivationPasswordEmail") {
      return await resendLegacyActivationPasswordEmail(env, body);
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
      // Compatibility route for older Android clients that submit the
      // Super Admin decision without an explicit action field. Detect the
      // request type so legacy-member activation never enters the
      // new-member registration approval pipeline.
      const legacyDecisionId = cleanString(body.registrationId, 200);
      const legacyDecisionRequest = await dbGet(
        env,
        "registrationRequests/" + legacyDecisionId
      );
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

    const hasFirebasePath =
      typeof error.firebasePath === "string";

    const diagnosticPath =
      hasFirebasePath && error.firebasePath === ""
        ? "(root database)"
        : typeof error.firebasePath === "string" &&
          error.firebasePath.startsWith("_systemRateLimits/")
          ? "_systemRateLimits/(hash disembunyikan)"
          : error.firebasePath;

    const notificationDiagnostic =
      action === "dispatchNotification"
        ? hasFirebasePath
          ? "Notifikasi gagal pada Firebase. Jalur: " +
            diagnosticPath +
            ". HTTP " + (error.status || 500) +
            ". Alasan: " +
            (error.firebaseReason || "tidak diberikan Firebase")
          : "Notifikasi gagal diproses oleh Worker: " +
            String(error.message || "kesalahan tidak diketahui")
              .replace(/[\\r\\n\\t]+/g, " ")
              .slice(0, 220)
        : null;

    const registrationApprovalDiagnostic =
      action === "decideRegistrationBySuperAdmin" ||
      action === "registrationApproval"
        ? String(error.message || "Kesalahan persetujuan tidak diketahui.")
            .replace(/[\\r\\n\\t]+/g, " ")
            .slice(0, 220)
        : null;

    const message = notificationDiagnostic ||
      registrationApprovalDiagnostic ||
      (firebaseReadDenied
        ? "Firebase menolak pembacaan database. Jalur: " +
          diagnosticPath +
          ". HTTP " + error.status +
          ". Alasan: " +
          (error.firebaseReason || "tidak diberikan Firebase")
        : error.status === 401
          ? "Sesi login tidak valid."
          : error.status === 403
            ? "Akses ditolak."
            : [400, 409, 429].includes(error.status)
              ? error.message
              : error.message.includes("sedang")
                ? error.message
                : "Permintaan gagal diproses. Silakan coba kembali.");

    const status =
      error.status === 400 ? 400 :
      error.status === 401 ? 401 :
      error.status === 403 ? 403 :
      error.status === 409 || error.status === 412 ? 409 :
      error.status === 429 ? 429 :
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
