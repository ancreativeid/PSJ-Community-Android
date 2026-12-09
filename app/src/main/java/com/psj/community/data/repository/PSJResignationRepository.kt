package com.psj.community.data.repository

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.FirebaseDatabase
import com.psj.community.data.model.PSJResignation
import com.psj.community.data.model.UserAccount
import kotlinx.coroutines.tasks.await

class PSJResignationRepository {
    private val root = FirebaseDatabase.getInstance(
        "https://psj-community-v2-default-rtdb.asia-southeast1.firebasedatabase.app"
    ).reference
    private val database = root.child("resignationRequests")
    private val memberIndex = root.child("resignationRequestsByMember")

    private companion object {
        const val SUPER_ADMIN_UID = "3PAhthNZ12V4c3kIIh2fN4DacYF3"
        const val ADMIN_PSJ_UID = "UeCyjzZDMfee8abpngslBfnwRev2"
    }

    private fun isAdmin(uid: String): Boolean =
        uid == ADMIN_PSJ_UID || uid == SUPER_ADMIN_UID

    // Admin membaca antrean global; anggota hanya membaca indeks miliknya sendiri.
    suspend fun getResignations(memberId: String): Result<List<PSJResignation>> = try {
        val uid = FirebaseAuth.getInstance().currentUser?.uid
            ?: throw Exception("Silakan login terlebih dahulu.")
        val snapshot = if (isAdmin(uid)) {
            database.get().await()
        } else {
            if (memberId.isBlank()) throw Exception("ID anggota tidak ditemukan.")
            memberIndex.child(memberId).get().await()
        }
        val items = snapshot.children.mapNotNull { child ->
            val id = child.key ?: return@mapNotNull null
            child.getValue(PSJResignation::class.java)?.copy(id = id)
        }.sortedByDescending { it.submittedAt }
        Result.success(items)
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun submitResignation(resignation: PSJResignation): Result<String> = try {
        val user = FirebaseAuth.getInstance().currentUser
            ?: throw Exception("Silakan login terlebih dahulu.")
        if (resignation.memberId.isBlank()) throw Exception("ID anggota tidak ditemukan")
        if (resignation.reason.isBlank()) throw Exception("Alasan pengunduran diri wajib diisi")

        val accountSnapshot = root.child("accounts").child(user.uid).get().await()
        val account = accountSnapshot.getValue(UserAccount::class.java)
            ?: throw Exception("Data akun tidak ditemukan.")
        if (account.memberId != resignation.memberId) {
            throw Exception("ID anggota tidak sesuai dengan akun login.")
        }
        if (!account.status.equals("active", ignoreCase = true)) {
            throw Exception("Akun anggota tidak aktif.")
        }

        val ownRequests = memberIndex.child(resignation.memberId).get().await()
        val hasPending = ownRequests.children.any { child ->
            val status = child.child("status").getValue(String::class.java) ?: ""
            status == "pending_admin" || status == "pending_superadmin"
        }
        if (hasPending) throw Exception("Pengajuan pengunduran diri Anda masih diproses.")

        val ref = database.push()
        val id = ref.key ?: throw Exception("ID pengajuan gagal dibuat")
        val data = resignation.copy(
            id = id,
            email = account.email,
            status = "pending_admin",
            submittedAt = System.currentTimeMillis()
        )
        // Kedua salinan ditulis sekaligus agar antrean admin dan riwayat anggota konsisten.
        root.updateChildren(
            mapOf(
                "resignationRequests/$id" to data,
                "resignationRequestsByMember/${resignation.memberId}/$id" to data
            )
        ).await()
        Result.success(id)
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun verifyByAdmin(
        requestId: String,
        approved: Boolean,
        note: String = ""
    ): Result<Boolean> = try {
        val uid = FirebaseAuth.getInstance().currentUser?.uid
            ?: throw Exception("Silakan login terlebih dahulu.")
        if (uid != ADMIN_PSJ_UID && uid != SUPER_ADMIN_UID) {
            throw Exception("Akses hanya untuk Admin PSJ.")
        }
        if (requestId.isBlank()) throw Exception("ID pengajuan tidak valid")

        val requestRef = database.child(requestId)
        val current = requestRef.get().await()
        if (!current.exists()) throw Exception("Pengajuan tidak ditemukan.")
        val status = current.child("status").getValue(String::class.java) ?: ""
        if (status != "pending_admin") throw Exception("Pengajuan ini sudah diproses Admin.")
        val memberId = current.child("memberId").getValue(String::class.java).orEmpty()
        if (memberId.isBlank()) throw Exception("ID anggota pada pengajuan tidak valid.")

        val nextStatus = if (approved) "pending_superadmin" else "rejected"
        val now = System.currentTimeMillis()
        val updates = mapOf<String, Any>(
            "resignationRequests/$requestId/status" to nextStatus,
            "resignationRequests/$requestId/adminNote" to note,
            "resignationRequests/$requestId/verifiedAt" to now,
            "resignationRequestsByMember/$memberId/$requestId/status" to nextStatus,
            "resignationRequestsByMember/$memberId/$requestId/adminNote" to note,
            "resignationRequestsByMember/$memberId/$requestId/verifiedAt" to now
        )
        root.updateChildren(updates).await()
        Result.success(true)
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun decideBySuperAdmin(
        requestId: String,
        approved: Boolean,
        note: String = ""
    ): Result<Boolean> = try {
        val uid = FirebaseAuth.getInstance().currentUser?.uid
            ?: throw Exception("Silakan login terlebih dahulu.")
        if (uid != SUPER_ADMIN_UID) {
            throw Exception("Keputusan akhir hanya dapat dilakukan Super Admin PSJ-006.")
        }
        if (requestId.isBlank()) throw Exception("ID pengajuan tidak valid")

        val requestSnapshot = database.child(requestId).get().await()
        if (!requestSnapshot.exists()) throw Exception("Pengajuan tidak ditemukan.")
        val resignation = requestSnapshot.getValue(PSJResignation::class.java)
            ?: throw Exception("Data pengajuan tidak valid.")
        if (resignation.status != "pending_superadmin") {
            throw Exception("Pengajuan belum diverifikasi Admin atau sudah diputuskan.")
        }

        val now = System.currentTimeMillis()
        val finalStatus = if (approved) "approved" else "rejected"
        val updates = mutableMapOf<String, Any?>(
            "resignationRequests/$requestId/status" to finalStatus,
            "resignationRequests/$requestId/superAdminNote" to note,
            "resignationRequests/$requestId/decidedAt" to now,
            "resignationRequestsByMember/${resignation.memberId}/$requestId/status" to finalStatus,
            "resignationRequestsByMember/${resignation.memberId}/$requestId/superAdminNote" to note,
            "resignationRequestsByMember/${resignation.memberId}/$requestId/decidedAt" to now
        )

        if (approved) {
            val accounts = root.child("accounts")
                .orderByChild("memberId")
                .equalTo(resignation.memberId)
                .get()
                .await()
            val accountEntry = accounts.children.firstOrNull()
                ?: throw Exception("Akun anggota ${resignation.memberId} tidak ditemukan.")
            val accountUid = accountEntry.key
                ?: throw Exception("UID akun anggota tidak ditemukan.")

            updates["accounts/$accountUid/status"] = "inactive"
            updates["accounts/$accountUid/updatedAt"] = now
            updates["members/active/${resignation.memberId}"] = null
        }

        // Atomic: arsip, riwayat anggota, dan perubahan status akun tersimpan bersama.
        root.updateChildren(updates).await()
        Result.success(true)
    } catch (e: Exception) {
        Result.failure(e)
    }

    /**
     * Menonaktifkan anggota secara langsung oleh Super Admin tanpa formulir resign.
     * Profil dipindahkan utuh ke members/inactive sebagai arsip, bukan dihapus.
     * Role akun tetap disimpan; hanya status akses yang diubah menjadi inactive.
     */
    suspend fun deactivateMember(
        memberId: String,
        note: String = ""
    ): Result<Boolean> = try {
        val uid = FirebaseAuth.getInstance().currentUser?.uid
            ?: throw Exception("Silakan login terlebih dahulu.")
        if (uid != SUPER_ADMIN_UID) {
            throw Exception("Hanya Super Admin PSJ-006 yang dapat menonaktifkan anggota.")
        }
        if (!memberId.matches(Regex("PSJ-\\d{3}"))) {
            throw Exception("ID anggota tidak valid.")
        }
        if (memberId == "PSJ-006") {
            throw Exception("Akun khusus PSJ-006 tidak dapat dinonaktifkan dari menu ini.")
        }

        val activeRef = root.child("members").child("active").child(memberId)
        val memberSnapshot = activeRef.get().await()
        if (!memberSnapshot.exists()) {
            throw Exception("Anggota $memberId tidak ditemukan dalam daftar aktif.")
        }

        val memberData = (memberSnapshot.value as? Map<*, *>)
            ?.entries
            ?.associate { it.key.toString() to it.value }
            ?.toMutableMap()
            ?: throw Exception("Data profil anggota tidak dapat dibaca.")

        val accounts = root.child("accounts")
            .orderByChild("memberId")
            .equalTo(memberId)
            .get()
            .await()
        // Akun login bersifat opsional: anggota lama mungkin hanya memiliki
        // profil keanggotaan. Jika akun ditemukan, nonaktifkan juga aksesnya.
        // Jika tidak ditemukan, arsipkan profil tanpa menggagalkan proses.
        val accountEntry = accounts.children.firstOrNull { entry ->
            entry.key != uid &&
                !entry.child("role").getValue(String::class.java)
                    .orEmpty().equals("super_admin", true)
        }
        val accountUid = accountEntry?.key
        val now = System.currentTimeMillis()

        memberData["status"] = "inactive"
        memberData["aktif"] = false
        memberData["statusKeanggotaan"] = "Tidak Aktif"
        memberData["nonaktifAt"] = now
        memberData["nonaktifBy"] = uid
        memberData["nonaktifNote"] = note.trim()
        memberData["nonaktifSource"] = "super_admin"

        val updates = mutableMapOf<String, Any?>(
            "members/inactive/$memberId" to memberData,
            "members/active/$memberId" to null
        )
        if (!accountUid.isNullOrBlank()) {
            updates["accounts/$accountUid/status"] = "inactive"
            updates["accounts/$accountUid/updatedAt"] = now
        }
        root.updateChildren(updates).await()
        Result.success(true)
    } catch (e: Exception) {
        Result.failure(e)
    }

}
