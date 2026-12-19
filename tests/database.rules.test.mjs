import { readFile } from "node:fs/promises";
import { after, before, beforeEach, test } from "node:test";
import assert from "node:assert/strict";
import {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} from "@firebase/rules-unit-testing";
import { get, ref, set, update, query, orderByChild, equalTo } from "firebase/database";

const projectId = "demo-psj-community-rules";
const superAdminUid = "3PAhthNZ12V4c3kIIh2fN4DacYF3";
const psj006Uid = "UeCyjzZDMfee8abpngslBfnwRev2";
const activeAdminUid = "admin-active-other";
const memberUid = "member-active";
const inactiveUid = "member-inactive";

let testEnv;

before(async () => {
  const rules = await readFile("firebase/database.rules.json", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId,
    database: { rules },
  });
});

beforeEach(async () => {
  await testEnv.clearDatabase();
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.database();
    await set(ref(db, "accounts"), {
      [psj006Uid]: { memberId: "PSJ-006", role: "admin", status: "active" },
      [activeAdminUid]: { memberId: "PSJ-003", role: "admin", status: "active" },
      [memberUid]: { memberId: "PSJ-031", role: "member", status: "active" },
      [inactiveUid]: { memberId: "PSJ-032", role: "member", status: "inactive" },
    });
    await set(ref(db, "emergencyReports"), {
      report1: {
        id: "report1", memberId: "PSJ-031", status: "Menunggu Respons",
        emergencyType: "Bantuan", location: "Jakarta", createdAt: 1, updatedAt: 1,
      },
    });
    await set(ref(db, "guest_attendance/event1"), {});
    await set(ref(db, "kas/bulanan/transactions/tx1"), {
      id: "tx1", type: "PEMASUKAN", amount: 5000, date: "2026-12-01",
    });
    await set(ref(db, "kas/dana_internal/loans/loan1"), {
      id: "loan1", memberId: "PSJ-031", memberName: "Anggota Uji",
      amount: 250000, remainingAmount: 100000, status: "BELUM LUNAS",
    });
    await set(ref(db, "kas/dana_internal/public_summary"), {
      remainingBalance: 1250000, updatedAt: 1,
    });
    await set(ref(db, "notifications"), {
      [memberUid]: { note1: { isRead: false } },
      [activeAdminUid]: { note2: { isRead: false } },
    });
    await set(ref(db, "app_config/qris"), { imageUrl: "https://example.invalid/qris.png" });
    await set(ref(db, "resignationRequests/res1"), {
      id: "res1", memberId: "PSJ-031", memberName: "Anggota Uji",
      email: "uji@example.com", resignationDate: "2026-12-20",
      reason: "Alasan pengunduran diri yang cukup", description: "",
      status: "pending_admin", adminNote: "", superAdminNote: "",
      submittedAt: 10, verifiedAt: 0, decidedAt: 0,
    });
    await set(ref(db, "resignationRequestsByMember/PSJ-031/res1"), {
      id: "res1", memberId: "PSJ-031", memberName: "Anggota Uji",
      email: "uji@example.com", resignationDate: "2026-12-20",
      reason: "Alasan pengunduran diri yang cukup", description: "",
      status: "pending_admin", adminNote: "", superAdminNote: "",
      submittedAt: 10, verifiedAt: 0, decidedAt: 0,
    });
    await set(ref(db, "resignationRequestsByMember/PSJ-032/res2"), {
      id: "res2", memberId: "PSJ-032", memberName: "Anggota Nonaktif",
      status: "approved", submittedAt: 5,
    });
    await set(ref(db, "kasbon_pribadi/entries/loan1"), { amount: 1000 });
  });
});

after(async () => {
  if (testEnv) await testEnv.cleanup();
});

function dbFor(uid) {
  return testEnv.authenticatedContext(uid).database();
}

test("URC: active Admin and Super Admin can read all reports", async () => {
  await assertSucceeds(get(ref(dbFor(activeAdminUid), "emergencyReports")));
  await assertSucceeds(get(ref(dbFor(superAdminUid), "emergencyReports")));
});

test("URC: regular member can only read own reports using memberId query", async () => {
  const db = dbFor(memberUid);
  await assertFails(get(ref(db, "emergencyReports")));
  await assertSucceeds(
    get(query(ref(db, "emergencyReports"), orderByChild("memberId"), equalTo("PSJ-031")))
  );
});

test("URC: active member can create own report; cannot create for another member", async () => {
  const db = dbFor(memberUid);
  const own = {
    id: "report2", memberId: "PSJ-031", status: "Menunggu Respons",
    emergencyType: "Darurat", location: "Depok", createdAt: 2, updatedAt: 2,
  };
  await assertSucceeds(set(ref(db, "emergencyReports/report2"), own));
  await assertFails(set(ref(db, "emergencyReports/report3"), { ...own, id: "report3", memberId: "PSJ-099" }));
});

test("Guest attendance: active Admin and Super Admin can read and write", async () => {
  const guest = {
    id: "guest1", eventId: "event1", guestName: "Tamu Uji",
    community: "Komunitas Uji", status: "HADIR", submittedAt: 10,
  };
  await assertSucceeds(get(ref(dbFor(activeAdminUid), "guest_attendance/event1")));
  await assertSucceeds(set(ref(dbFor(activeAdminUid), "guest_attendance/event1/guest1"), guest));
  await assertSucceeds(get(ref(dbFor(superAdminUid), "guest_attendance/event1")));
});

test("Guest attendance: regular member and inactive account are denied", async () => {
  await assertFails(get(ref(dbFor(memberUid), "guest_attendance/event1")));
  await assertFails(get(ref(dbFor(inactiveUid), "guest_attendance/event1")));
  const invalidGuest = {
    id: "guest2", eventId: "event1", guestName: "Tamu",
    community: "Uji", status: "HADIR", submittedAt: 11,
  };
  await assertFails(set(ref(dbFor(memberUid), "guest_attendance/event1/guest2"), invalidGuest));
});

test("Kas: PSJ-006 and Super Admin can write; other active admin cannot", async () => {
  await assertSucceeds(set(ref(dbFor(psj006Uid), "kas/bulanan/transactions/tx2"), { amount: 1000 }));
  await assertSucceeds(set(ref(dbFor(superAdminUid), "kas/bulanan/transactions/tx3"), { amount: 2000 }));
  await assertFails(set(ref(dbFor(activeAdminUid), "kas/bulanan/transactions/tx4"), { amount: 3000 }));
});

test("Notifications are private to each active account", async () => {
  await assertSucceeds(get(ref(dbFor(memberUid), `notifications/${memberUid}`)));
  await assertFails(get(ref(dbFor(memberUid), `notifications/${activeAdminUid}`)));
  await assertSucceeds(update(ref(dbFor(memberUid), `notifications/${memberUid}/note1`), { isRead: true }));
});

test("QRIS is readable by active accounts and writable only by Super Admin", async () => {
  await assertSucceeds(get(ref(dbFor(memberUid), "app_config/qris")));
  await assertFails(set(ref(dbFor(memberUid), "app_config/qris/imageUrl"), "https://example.invalid/new.png"));
  await assertSucceeds(set(ref(dbFor(superAdminUid), "app_config/qris/imageUrl"), "https://example.invalid/new.png"));
});

test("Personal loan node is restricted to PSJ-006", async () => {
  await assertSucceeds(get(ref(dbFor(psj006Uid), "kasbon_pribadi")));
  await assertFails(get(ref(dbFor(activeAdminUid), "kasbon_pribadi")));
  await assertFails(get(ref(dbFor(memberUid), "kasbon_pribadi")));
});


test("Dana Internal: only PSJ-006 and Super Admin can read private ledger", async () => {
  await assertSucceeds(get(ref(dbFor(psj006Uid), "kas")));
  await assertSucceeds(get(ref(dbFor(superAdminUid), "kas/dana_internal/loans")));
  await assertSucceeds(get(ref(dbFor(psj006Uid), "kas/dana_internal/loans")));
  await assertFails(get(ref(dbFor(activeAdminUid), "kas")));
  await assertFails(get(ref(dbFor(memberUid), "kas")));
  await assertFails(get(ref(dbFor(activeAdminUid), "kas/dana_internal")));
  await assertFails(get(ref(dbFor(activeAdminUid), "kas/dana_internal/loans")));
  await assertFails(get(ref(dbFor(memberUid), "kas/dana_internal/loans")));
});

test("Dana Internal: active members and other admins can read only final public balance", async () => {
  await assertSucceeds(get(ref(dbFor(memberUid), "kas/dana_internal/public_summary/remainingBalance")));
  await assertSucceeds(get(ref(dbFor(activeAdminUid), "kas/dana_internal/public_summary/remainingBalance")));
  await assertFails(get(ref(dbFor(memberUid), "kas/dana_internal/public_summary")));
  await assertFails(get(ref(dbFor(memberUid), "kas/dana_internal/public_summary/updatedAt")));
  await assertFails(get(ref(dbFor(memberUid), "kas/dana_internal")));
  await assertSucceeds(get(ref(dbFor(memberUid), "kas/bulanan/transactions")));
  await assertSucceeds(get(ref(dbFor(activeAdminUid), "kas/anniversary/transactions")));
});

test("Dana Internal: only PSJ-006 and Super Admin can update public balance", async () => {
  await assertSucceeds(set(ref(dbFor(psj006Uid), "kas/dana_internal/public_summary/remainingBalance"), 1000000));
  await assertSucceeds(set(ref(dbFor(superAdminUid), "kas/dana_internal/public_summary/remainingBalance"), 900000));
  await assertFails(set(ref(dbFor(activeAdminUid), "kas/dana_internal/public_summary/remainingBalance"), 1));
  await assertFails(set(ref(dbFor(memberUid), "kas/dana_internal/public_summary/remainingBalance"), 1));
});


test("Registration requests: unauthenticated and regular members cannot write directly", async () => {
  const request = {
    id: "registration-test-1", requestType: "new_registration",
    name: "Calon Anggota", nickname: "Calon", whatsapp: "081234567890",
    email: "calon@example.com", address: "Jakarta Selatan",
    birthDate: "01-01-2000", gender: "Laki-laki", region: "Jakarta",
    emergencyContact: "081234567891", reason: "Ingin bergabung dengan komunitas PSJ",
    status: "pending_admin", adminNote: "", superAdminNote: "",
    submittedAt: 100, verifiedAt: 0, approvedAt: 0,
  };
  const unauthenticatedDb = testEnv.unauthenticatedContext().database();
  await assertFails(set(ref(unauthenticatedDb, "registrationRequests/registration-test-1"), request));
  await assertFails(set(ref(dbFor(memberUid), "registrationRequests/registration-test-2"), {
    ...request, id: "registration-test-2",
  }));
});


test("Resignation: all active admins can read the global queue", async () => {
  await assertSucceeds(get(ref(dbFor(activeAdminUid), "resignationRequests")));
  await assertSucceeds(get(ref(dbFor(superAdminUid), "resignationRequests")));
  await assertFails(get(ref(dbFor(memberUid), "resignationRequests")));
});

test("Resignation: member can read only own history, including after deactivation", async () => {
  await assertSucceeds(get(ref(dbFor(memberUid), "resignationRequestsByMember/PSJ-031")));
  await assertFails(get(ref(dbFor(memberUid), "resignationRequestsByMember/PSJ-032")));
  await assertSucceeds(get(ref(dbFor(inactiveUid), "resignationRequestsByMember/PSJ-032")));
});

test("Resignation: direct client writes are denied; Worker owns all writes", async () => {
  const db = dbFor(memberUid);
  const item = {
    id: "res2", memberId: "PSJ-031", memberName: "Anggota Uji",
    email: "uji@example.com", resignationDate: "2026-12-20",
    reason: "Alasan pengunduran diri", description: "",
    status: "pending_admin", adminNote: "", superAdminNote: "",
    submittedAt: 20, verifiedAt: 0, decidedAt: 0,
  };
  await assertFails(set(ref(db, "resignationRequests/res2"), item));
  await assertFails(set(ref(db, "resignationRequestsByMember/PSJ-031/res2"), item));
  await assertFails(set(ref(dbFor(activeAdminUid), "resignationRequests/res1/status"), "approved"));
});
