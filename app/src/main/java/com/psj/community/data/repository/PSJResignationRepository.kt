package com.psj.community.data.repository

import com.google.firebase.database.FirebaseDatabase
import com.psj.community.data.model.PSJResignation
import kotlinx.coroutines.tasks.await

class PSJResignationRepository {

    private val database = FirebaseDatabase.getInstance(
        "https://psj-community-v2-default-rtdb.asia-southeast1.firebasedatabase.app"
    ).reference.child("resignationRequests")

    // Mengambil seluruh pengajuan pengunduran diri.
    suspend fun getResignations(): Result<List<PSJResignation>> {
        return try {
            val snapshot = database.get().await()

            val items = snapshot.children.mapNotNull { child ->
                val id = child.key ?: return@mapNotNull null
                child.getValue(PSJResignation::class.java)?.copy(id = id)
            }.sortedByDescending { it.submittedAt }

            Result.success(items)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // Anggota mengajukan pengunduran diri.
    suspend fun submitResignation(
        resignation: PSJResignation
    ): Result<String> {
        return try {
            if (resignation.memberId.isBlank()) {
                throw Exception("ID anggota tidak ditemukan")
            }

            if (resignation.reason.isBlank()) {
                throw Exception("Alasan pengunduran diri wajib diisi")
            }

            val ref = database.push()
            val id = ref.key ?: throw Exception("ID pengajuan gagal dibuat")

            val data = resignation.copy(
                id = id,
                status = "pending_admin",
                submittedAt = System.currentTimeMillis()
            )

            ref.setValue(data).await()
            Result.success(id)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // Verifikasi Admin.
    suspend fun verifyByAdmin(
        requestId: String,
        approved: Boolean,
        note: String = ""
    ): Result<Boolean> {
        return try {
            if (requestId.isBlank()) {
                throw Exception("ID pengajuan tidak valid")
            }

            val updates = mapOf<String, Any>(
                "status" to if (approved) "pending_superadmin" else "rejected",
                "adminNote" to note,
                "verifiedAt" to System.currentTimeMillis()
            )

            database.child(requestId).updateChildren(updates).await()
            Result.success(true)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // Keputusan akhir Super Admin.
    suspend fun decideBySuperAdmin(
        requestId: String,
        approved: Boolean,
        note: String = ""
    ): Result<Boolean> {
        return try {
            if (requestId.isBlank()) {
                throw Exception("ID pengajuan tidak valid")
            }

            val updates = mapOf<String, Any>(
                "status" to if (approved) "approved" else "rejected",
                "superAdminNote" to note,
                "decidedAt" to System.currentTimeMillis()
            )

            database.child(requestId).updateChildren(updates).await()
            Result.success(true)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
