import { test } from "node:test";
import assert from "node:assert/strict";
import worker from "../cloudflare-worker/index.js";

const validPayload = {
  action: "submitMemberRegistration",
  name: "Calon Anggota",
  nickname: "Calon",
  whatsapp: "081234567890",
  email: "calon@example.com",
  address: "Jakarta Selatan",
  birthDate: "01-01-2000",
  gender: "Laki-laki",
  region: "Jakarta",
  emergencyContact: "081234567891",
  reason: "Ingin bergabung dengan komunitas PSJ",
};

async function submit(payload) {
  return worker.fetch(new Request("https://worker.test", {
    method: "POST",
    headers: {
      "Content-Type": "application/json",
      "CF-Connecting-IP": "203.0.113.10",
    },
    body: JSON.stringify(payload),
  }), {});
}

test("registration endpoint rejects invalid calendar dates before database access", async () => {
  const response = await submit({ ...validPayload, birthDate: "31-02-2000" });
  assert.equal(response.status, 400);
  assert.match((await response.json()).message, /Tanggal lahir/);
});

test("registration endpoint rejects invalid email before database access", async () => {
  const response = await submit({ ...validPayload, email: "not-an-email" });
  assert.equal(response.status, 400);
  assert.match((await response.json()).message, /email/i);
});

test("registration endpoint rejects malformed phone numbers before database access", async () => {
  const response = await submit({ ...validPayload, whatsapp: "123" });
  assert.equal(response.status, 400);
  assert.match((await response.json()).message, /WhatsApp/);
});

test("registration endpoint rejects honeypot submissions", async () => {
  const response = await submit({ ...validPayload, website: "spam.example" });
  assert.equal(response.status, 400);
  assert.equal((await response.json()).code, "INVALID_SUBMISSION");
});

test("registration endpoint rejects non-POST requests", async () => {
  const response = await worker.fetch(new Request("https://worker.test", { method: "GET" }), {});
  assert.equal(response.status, 405);
});


const resignationPayload = {
  action: "submitResignation",
  memberId: "PSJ-031",
  resignationDate: "2026-12-20",
  reason: "Tidak dapat melanjutkan keanggotaan",
  description: "Pengajuan uji tanpa data produksi",
};

test("resignation endpoint rejects impossible dates before authentication/database access", async () => {
  const response = await submit({ ...resignationPayload, resignationDate: "2026-02-30" });
  assert.equal(response.status, 400);
  assert.match((await response.json()).message, /Tanggal efektif/);
});

test("resignation endpoint rejects malformed date formats", async () => {
  const response = await submit({ ...resignationPayload, resignationDate: "20-12-2026" });
  assert.equal(response.status, 400);
  assert.match((await response.json()).message, /YYYY-MM-DD/);
});

test("resignation endpoint requires an authenticated account for a valid request", async () => {
  const response = await submit(resignationPayload);
  assert.equal(response.status, 401);
});
