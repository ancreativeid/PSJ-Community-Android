package com.psj.community.data.repository

import com.google.firebase.database.FirebaseDatabase
import com.psj.community.data.model.PSJRegistration
import kotlinx.coroutines.tasks.await

class PSJRegistrationRepository {

    private val database = FirebaseDatabase.getInstance(
        "https://psj-community-v2-default-rtdb.asia-southeast1.firebasedatabase.app"
    ).reference.child("registrationRequests")

    // Mengambil seluruh pendaftaran.
    suspend fun getRegistrations(): Result<List<PSJRegistration>> {
        return try {
            val snapshot = database.get().await()

            val registrations = snapshot.children.mapNotNull { child ->
                val id = child.key ?: return@mapNotNull null

                child.getValue(PSJRegistration::class.java)?.copy(id = id)
            }.sortedByDescending { it.submittedAt }

            Result.success(registrations)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // Mengirim pendaftaran anggota.
    suspend fun submitRegistration(
        registration: PSJRegistration
    ): Result<String> {
        return try {
            if (registration.name.isBlank()) {
                throw Exception("Nama lengkap wajib diisi")
            }

            if (registration.whatsapp.isBlank()) {
                throw Exception("Nomor WhatsApp wajib diisi")
            }

            if (registration.email.isBlank()) {
                throw Exception("Email wajib diisi")
            }

            val ref = database.push()
            val id = ref.key ?: throw Exception("ID pendaftaran gagal dibuat")

            val data = registration.copy(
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

    // Verifikasi awal oleh Admin.
    suspend fun verifyByAdmin(
        registrationId: String,
        approved: Boolean,
        note: String = ""
    ): Result<Boolean> {
        return try {
            if (registrationId.isBlank()) {
                throw Exception("ID pendaftaran tidak valid")
            }

            val updates = mapOf<String, Any>(
                "status" to if (approved) "pending_superadmin" else "rejected",
                "adminNote" to note,
                "verifiedAt" to System.currentTimeMillis()
            )

            database.child(registrationId).updateChildren(updates).await()

            Result.success(true)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // Keputusan akhir oleh Super Admin.
    suspend fun decideBySuperAdmin(
        registrationId: String,
        approved: Boolean,
        note: String = ""
    ): Result<Boolean> {
        return try {
            if (registrationId.isBlank()) {
                throw Exception("ID pendaftaran tidak valid")
            }

            val updates = mapOf<String, Any>(
                "status" to if (approved) "approved" else "rejected",
                "superAdminNote" to note,
                "approvedAt" to System.currentTimeMillis()
            )

            database.child(registrationId).updateChildren(updates).await()

            Result.success(true)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
