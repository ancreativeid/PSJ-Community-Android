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
    await set(ref(db, "attendance/event1/PSJ-031"), {
      eventId: "event1", memberId: "PSJ-031", memberName: "Anggota Uji",
      status: "HADIR", reason: "", submittedAt: 10, updatedAt: 10,
    });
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
    await set(ref(db, "registrationRequests/request1"), {
      id: "request1", requestType: "new_member", memberId: "PSJ-099",
      name: "Anggota Uji", nickname: "", whatsapp: "08123456789",
      email: "uji@example.com", address: "", birthDate: "", gender: "",
      region: "", emergencyContact: "", reason: "Pendaftaran anggota baru",
      status: "pending_admin", adminNote: "", superAdminNote: "",
      submittedAt: 1766200000000, verifiedAt: 0, approvedAt: 0,
    });
    await set(ref(db, "notifications"), {
      [memberUid]: { note1: { isRead: false } },
      [activeAdminUid]: { note2: { isRead: false } },
    });
    await set(ref(db, "app_config/qris"), { imageUrl: "https://example.invalid/qris.png" });
    await set(ref(db, "kasbon_pribadi/entries/loan1"), { amount: 1000 });
  });
});

after(async () => {
  if (testEnv) await testEnv.cleanup();
});

function dbFor(uid) {
  return testEnv.authenticatedContext(uid).database();
}

test("Legacy activation: unauthenticated member can submit a strictly shaped activation request", async () => {
  const request = {
    id: "legacy-request-001", requestType: "legacy_activation", memberId: "PSJ-002", name: "PSJ-002",
    nickname: "", whatsapp: "", email: "member@example.com", address: "", birthDate: "", gender: "",
    region: "", emergencyContact: "", reason: "Permintaan aktivasi akun anggota lama",
    status: "pending_admin", adminNote: "", superAdminNote: "", submittedAt: 1766200000000,
    verifiedAt: 0, approvedAt: 0,
  };
  const db = testEnv.unauthenticatedContext().database();
  await assertSucceeds(set(ref(db, "registrationRequests/legacy-request-001"), request));
});

test("Legacy activation: malformed IDs, altered status, and authenticated direct writes are denied", async () => {
  const valid = {
    id: "legacy-request-002", requestType: "legacy_activation", memberId: "PSJ-002", name: "PSJ-002",
    nickname: "", whatsapp: "", email: "member@example.com", address: "", birthDate: "", gender: "",
    region: "", emergencyContact: "", reason: "Permintaan aktivasi akun anggota lama",
    status: "pending_admin", adminNote: "", superAdminNote: "", submittedAt: 1766200000000,
    verifiedAt: 0, approvedAt: 0,
  };
  const guestDb = testEnv.unauthenticatedContext().database();
  await assertFails(set(ref(guestDb, "registrationRequests/bad-id"), { ...valid, id: "bad-id", memberId: "PSJ-2" }));
  await assertFails(set(ref(guestDb, "registrationRequests/bad-status"), { ...valid, id: "bad-status", status: "approved" }));
  await assertFails(set(ref(dbFor(memberUid), "registrationRequests/member-write"), { ...valid, id: "member-write" }));
});
test("Member privacy: active members can read public profiles, but only active admins and Super Admin can read private profiles", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.database();
    await set(ref(db, "members/active/PSJ-031"), {
      id: "PSJ-031", name: "Anggota Uji", position: "Anggota", region: "Jakarta",
      photoUrl: "https://example.invalid/photo.png", whatsapp: "08123456789",
    });
    await set(ref(db, "members/private/PSJ-031"), {
      email: "uji@example.com", address: "Alamat privat", birthPlace: "Jakarta",
      birthDate: "1990-01-01", gender: "Laki-laki",
    });
  });

  await assertSucceeds(get(ref(dbFor(memberUid), "members/active")));
  await assertSucceeds(get(ref(dbFor(activeAdminUid), "members/private/PSJ-031")));
  await assertSucceeds(get(ref(dbFor(psj006Uid), "members/private")));
  await assertSucceeds(get(ref(dbFor(superAdminUid), "members/private")));
  await assertFails(get(ref(dbFor(memberUid), "members/private")));
  await assertFails(get(ref(dbFor(inactiveUid), "members/private")));
  await assertFails(set(ref(dbFor(activeAdminUid), "members/private/PSJ-031/email"), "changed@example.com"));
  await assertFails(set(ref(dbFor(memberUid), "members/private/PSJ-031/address"), "Tidak boleh"));
});

test("All active Admins can manage documentation and events; members cannot", async () => {
  const adminDb = dbFor(activeAdminUid);
  await assertSucceeds(set(ref(adminDb, "documentation/doc1"), {
    id: "doc1", title: "Dokumentasi Uji",
  }));
  await assertSucceeds(set(ref(adminDb, "events/event1"), {
    id: "event1", title: "Acara Uji",
  }));
  await assertSucceeds(set(ref(dbFor(psj006Uid), "documentation/doc2"), {
    id: "doc2", title: "Dokumentasi PSJ-006",
  }));
  await assertFails(set(ref(dbFor(memberUid), "documentation/doc3"), {
    id: "doc3", title: "Tidak Diizinkan",
  }));
  await assertFails(set(ref(dbFor(memberUid), "events/event2"), {
    id: "event2", title: "Tidak Diizinkan",
  }));
  await assertFails(set(ref(dbFor(inactiveUid), "documentation/doc4"), {
    id: "doc4", title: "Akun Nonaktif",
  }));
});

test("All active Admins can read and verify member registration; Super Admin retains final approval", async () => {
  const adminDb = dbFor(activeAdminUid);
  await assertSucceeds(get(ref(adminDb, "registrationRequests")));
  await assertSucceeds(update(ref(adminDb, "registrationRequests/request1"), {
    status: "pending_superadmin",
    adminNote: "Data pendaftaran telah diperiksa oleh Admin.",
    verifiedAt: 1766200001000,
  }));
  await assertFails(get(ref(dbFor(memberUid), "registrationRequests")));
  await assertFails(update(ref(dbFor(memberUid), "registrationRequests/request1"), {
    status: "pending_superadmin",
    adminNote: "Tidak diizinkan",
    verifiedAt: 1766200002000,
  }));
  await assertSucceeds(update(ref(dbFor(superAdminUid), "registrationRequests/request1"), {
    status: "approved",
    superAdminNote: "Disetujui Super Admin.",
    approvedAt: 1766200003000,
  }));
});

test("All active Admins can read and verify resignation requests; members cannot", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await set(ref(context.database(), "resignationRequests/resign1"), {
      id: "resign1", memberId: "PSJ-031", memberName: "Anggota Uji",
      email: "uji@example.com", resignationDate: "2026-12-24",
      reason: "Alasan pengunduran diri", description: "",
      status: "pending_admin", adminNote: "", superAdminNote: "",
      submittedAt: 1766200000000, verifiedAt: 0, decidedAt: 0,
    });
  });
  const adminDb = dbFor(activeAdminUid);
  await assertSucceeds(get(ref(adminDb, "resignationRequests")));
  await assertSucceeds(update(ref(adminDb, "resignationRequests/resign1"), {
    status: "pending_superadmin",
    adminNote: "Data pengunduran diri telah diperiksa.",
    verifiedAt: 1766200001000,
  }));
  await assertFails(get(ref(dbFor(memberUid), "resignationRequests")));
  await assertFails(update(ref(dbFor(memberUid), "resignationRequests/resign1"), {
    status: "pending_superadmin", adminNote: "Tidak diizinkan.", verifiedAt: 1766200002000,
  }));
  await assertSucceeds(update(ref(dbFor(superAdminUid), "resignationRequests/resign1"), {
    status: "approved", superAdminNote: "Disetujui Super Admin.", decidedAt: 1766200003000,
  }));
});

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

test("Attendance: every active Admin and Super Admin can read the full event recap", async () => {
  await assertSucceeds(get(ref(dbFor(psj006Uid), "attendance/event1")));
  await assertSucceeds(get(ref(dbFor(activeAdminUid), "attendance/event1")));
  await assertSucceeds(get(ref(dbFor(superAdminUid), "attendance/event1")));
});

test("Attendance: regular member can only read own attendance record", async () => {
  const db = dbFor(memberUid);
  await assertFails(get(ref(db, "attendance/event1")));
  await assertSucceeds(get(ref(db, "attendance/event1/PSJ-031")));
  await assertFails(get(ref(db, "attendance/event1/PSJ-099")));
  await assertFails(get(ref(dbFor(inactiveUid), "attendance/event1/PSJ-032")));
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
