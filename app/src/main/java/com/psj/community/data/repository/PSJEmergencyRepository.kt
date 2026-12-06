
package com.psj.community.data.repository

import com.google.firebase.database.FirebaseDatabase
import com.psj.community.data.model.PSJEmergencyReport
import kotlinx.coroutines.tasks.await

class PSJEmergencyRepository {

    private val database = FirebaseDatabase.getInstance(
        "https://psj-community-v2-default-rtdb.asia-southeast1.firebasedatabase.app"
    ).reference.child("emergencyReports")

    // Mengambil laporan URC
    suspend fun getReports(memberId: String, canManage: Boolean): Result<List<PSJEmergencyReport>> {
        return try {
            if (!canManage && memberId.isBlank()) {
                throw Exception("ID anggota tidak ditemukan")
            }
            val snapshot = if (canManage) {
                database.get().await()
            } else {
                database.orderByChild("memberId").equalTo(memberId).get().await()
            }

            val reports = snapshot.children.mapNotNull { child ->
                val id = child.key ?: return@mapNotNull null
                child.getValue(PSJEmergencyReport::class.java)?.copy(id = id)
            }.sortedByDescending { it.createdAt }

            Result.success(reports)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // Mengirim laporan darurat
    suspend fun submitReport(
        report: PSJEmergencyReport
    ): Result<String> {
        return try {
            if (report.memberId.isBlank()) {
                throw Exception("ID anggota tidak ditemukan")
            }

            if (report.emergencyType.isBlank()) {
                throw Exception("Jenis keadaan darurat wajib dipilih")
            }

            if (report.location.isBlank()) {
                throw Exception("Lokasi wajib diisi")
            }

            val ref = database.push()
            val id = ref.key ?: throw Exception("ID laporan gagal dibuat")
            val now = System.currentTimeMillis()

            val data = report.copy(
                id = id,
                status = "Menunggu Respons",
                createdAt = now,
                updatedAt = now
            )

            ref.setValue(data).await()
            Result.success(id)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // Memperbarui status penanganan
    suspend fun updateReportStatus(
        reportId: String,
        status: String,
        handlerId: String,
        handlerName: String,
        note: String
    ): Result<Boolean> {
        return try {
            val allowedStatuses = listOf(
                "Menunggu Respons",
                "Sedang Ditangani",
                "Bantuan Selesai",
                "Dibatalkan"
            )

            if (reportId.isBlank() || status !in allowedStatuses) {
                throw Exception("Data laporan atau status tidak valid")
            }

            val updates = mapOf<String, Any>(
                "status" to status,
                "handlerId" to handlerId,
                "handlerName" to handlerName,
                "responseNote" to note,
                "updatedAt" to System.currentTimeMillis()
            )

            database.child(reportId).updateChildren(updates).await()
            Result.success(true)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
