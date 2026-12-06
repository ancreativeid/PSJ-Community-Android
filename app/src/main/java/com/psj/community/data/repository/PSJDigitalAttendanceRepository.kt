package com.psj.community.data.repository

import com.google.firebase.database.FirebaseDatabase
import com.psj.community.data.model.PSJDigitalAttendanceRecord
import com.psj.community.data.model.PSJDigitalAttendanceSession
import kotlinx.coroutines.tasks.await

class PSJDigitalAttendanceRepository {

    private val root = FirebaseDatabase.getInstance(
        "https://psj-community-v2-default-rtdb.asia-southeast1.firebasedatabase.app"
    ).reference.child("attendance").child("digital")

    private val sessions = root.child("sessions")
    private val records = root.child("records")

    suspend fun getSessions(): Result<List<PSJDigitalAttendanceSession>> {
        return try {
            val snapshot = sessions.get().await()
            val result = snapshot.children.mapNotNull { child ->
                val id = child.key ?: return@mapNotNull null
                child.getValue(PSJDigitalAttendanceSession::class.java)?.copy(id = id)
            }.sortedWith(compareByDescending<PSJDigitalAttendanceSession> { it.date }
                .thenByDescending { it.createdAt })
            Result.success(result)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun createSession(session: PSJDigitalAttendanceSession): Result<String> {
        return try {
            if (session.title.isBlank()) throw Exception("Nama kegiatan wajib diisi.")
            if (session.date.isBlank()) throw Exception("Tanggal wajib diisi.")
            if (session.location.isBlank()) throw Exception("Lokasi wajib diisi.")
            val ref = sessions.push()
            val id = ref.key ?: throw Exception("ID absensi gagal dibuat.")
            val now = System.currentTimeMillis()
            ref.setValue(session.copy(
                id = id,
                status = "DIBUKA",
                createdAt = now,
                updatedAt = now
            )).await()
            Result.success(id)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun setSessionStatus(sessionId: String, status: String): Result<Boolean> {
        return try {
            if (sessionId.isBlank()) throw Exception("ID sesi tidak valid.")
            if (status !in listOf("DIBUKA", "DITUTUP")) throw Exception("Status tidak valid.")
            sessions.child(sessionId).updateChildren(mapOf(
                "status" to status,
                "updatedAt" to System.currentTimeMillis()
            )).await()
            Result.success(true)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteSession(sessionId: String): Result<Boolean> {
        return try {
            if (sessionId.isBlank()) throw Exception("ID sesi tidak valid.")
            sessions.child(sessionId).removeValue().await()
            records.child(sessionId).removeValue().await()
            Result.success(true)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun submitAttendance(
        session: PSJDigitalAttendanceSession,
        memberId: String,
        memberName: String
    ): Result<Boolean> {
        return try {
            if (session.id.isBlank()) throw Exception("Sesi absensi tidak valid.")
            if (session.status != "DIBUKA") throw Exception("Absensi sudah ditutup.")
            if (memberId.isBlank()) throw Exception("ID anggota tidak ditemukan.")
            val ref = records.child(session.id).child(memberId)
            val existing = ref.get().await()
            if (existing.exists()) throw Exception("Anda sudah mengisi absensi ini.")
            val record = PSJDigitalAttendanceRecord(
                sessionId = session.id,
                memberId = memberId,
                memberName = memberName.ifBlank { memberId },
                status = "HADIR",
                submittedAt = System.currentTimeMillis()
            )
            ref.setValue(record).await()
            Result.success(true)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getSessionRecords(sessionId: String): Result<List<PSJDigitalAttendanceRecord>> {
        return try {
            if (sessionId.isBlank()) throw Exception("ID sesi tidak valid.")
            val snapshot = records.child(sessionId).get().await()
            val result = snapshot.children.mapNotNull { child ->
                val memberId = child.key ?: return@mapNotNull null
                child.getValue(PSJDigitalAttendanceRecord::class.java)?.copy(
                    sessionId = sessionId,
                    memberId = memberId
                )
            }.sortedBy { it.memberId }
            Result.success(result)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getMemberRecord(
        sessionId: String,
        memberId: String
    ): Result<PSJDigitalAttendanceRecord?> {
        return try {
            if (sessionId.isBlank() || memberId.isBlank()) {
                throw Exception("Data anggota atau sesi tidak valid.")
            }
            val snapshot = records.child(sessionId).child(memberId).get().await()
            Result.success(
                if (snapshot.exists()) {
                    snapshot.getValue(PSJDigitalAttendanceRecord::class.java)?.copy(
                        sessionId = sessionId,
                        memberId = memberId
                    )
                } else null
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
