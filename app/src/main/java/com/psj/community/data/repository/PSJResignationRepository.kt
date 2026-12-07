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

    private companion object {
        const val SUPER_ADMIN_UID = "3PAhthNZ12V4c3kIIh2fN4DacYF3"
        const val ADMIN_PSJ_UID = "UeCyjzZDMfee8abpngslBfnwRev2"
    }

    suspend fun getResignations(): Result<List<PSJResignation>> = try {
        val snapshot = database.get().await()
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

        val existing = database.orderByChild("memberId")
            .equalTo(resignation.memberId).get().await()
        val hasPending = existing.children.any { child ->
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
        ref.setValue(data).await()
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

        val updates = mapOf<String, Any>(
            "status" to if (approved) "pending_superadmin" else "rejected",
            "adminNote" to note,
            "verifiedAt" to System.currentTimeMillis()
        )
        requestRef.updateChildren(updates).await()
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
        val updates = mutableMapOf<String, Any?>(
            "resignationRequests/$requestId/status" to if (approved) "approved" else "rejected",
            "resignationRequests/$requestId/superAdminNote" to note,
            "resignationRequests/$requestId/decidedAt" to now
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

        // Atomic multi-location update: jika satu bagian gagal, tidak ada perubahan parsial.
        root.updateChildren(updates).await()
        Result.success(true)
    } catch (e: Exception) {
        Result.failure(e)
    }
}
