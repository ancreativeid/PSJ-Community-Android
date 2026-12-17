package com.psj.community.data.repository

import com.google.firebase.database.FirebaseDatabase
import com.psj.community.data.model.PSJAttendance
import kotlinx.coroutines.tasks.await

class PSJAttendanceRepository {

    private val database = FirebaseDatabase.getInstance(
        "https://psj-community-v2-default-rtdb.asia-southeast1.firebasedatabase.app"
    ).reference.child("attendance")

    // Mengirim atau memperbarui absensi anggota.
    suspend fun submitAttendance(
        attendance: PSJAttendance
    ): Result<Boolean> {
        return try {
            if (attendance.eventId.isBlank()) {
                throw Exception("ID acara tidak ditemukan")
            }

            if (attendance.memberId.isBlank()) {
                throw Exception("ID anggota tidak ditemukan")
            }

            if (attendance.status !in listOf("HADIR", "TIDAK HADIR")) {
                throw Exception("Status absensi tidak valid")
            }

            if (attendance.status == "TIDAK HADIR" &&
                attendance.reason.isBlank()
            ) {
                throw Exception("Alasan tidak hadir wajib diisi")
            }

            val ref = database
                .child(attendance.eventId)
                .child(attendance.memberId)

            val existing = ref.get().await()
            val now = System.currentTimeMillis()

            val data = attendance.copy(
                submittedAt = if (existing.exists()) {
                    existing.child("submittedAt")
                        .getValue(Long::class.java) ?: now
                } else {
                    now
                },
                updatedAt = now
            )

            ref.setValue(data).await()

            Result.success(true)

        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // Anggota biasa hanya membaca catatan absensinya sendiri pada acara terpilih.
    suspend fun getMemberEventAttendance(
        eventId: String,
        memberId: String
    ): Result<List<PSJAttendance>> {
        return try {
            if (eventId.isBlank() || memberId.isBlank()) {
                throw Exception("ID acara atau anggota tidak valid")
            }
            val snapshot = database.child(eventId).child(memberId).get().await()
            val item = snapshot.getValue(PSJAttendance::class.java)
            Result.success(
                if (item == null) emptyList()
                else listOf(item.copy(eventId = eventId, memberId = memberId))
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // Mengambil seluruh absensi pada satu acara.
    suspend fun getEventAttendance(
        eventId: String
    ): Result<List<PSJAttendance>> {
        return try {
            if (eventId.isBlank()) {
                throw Exception("ID acara tidak valid")
            }

            val snapshot = database
                .child(eventId)
                .get()
                .await()

            val attendanceList = snapshot.children.mapNotNull { child ->
                val memberId = child.key ?: return@mapNotNull null

                child.getValue(PSJAttendance::class.java)?.copy(
                    eventId = eventId,
                    memberId = memberId
                )
            }

            Result.success(attendanceList)

        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // Mengambil riwayat absensi seorang anggota.
    suspend fun getMemberAttendance(
        memberId: String
    ): Result<List<PSJAttendance>> {
        return try {
            if (memberId.isBlank()) {
                throw Exception("ID anggota tidak valid")
            }

            val eventsRef = FirebaseDatabase.getInstance(
                "https://psj-community-v2-default-rtdb.asia-southeast1.firebasedatabase.app"
            ).reference.child("events")

            val eventsSnapshot = eventsRef.get().await()
            val result = mutableListOf<PSJAttendance>()

            for (eventSnapshot in eventsSnapshot.children) {
                val eventId = eventSnapshot.key ?: continue

                val memberSnapshot = database
                    .child(eventId)
                    .child(memberId)
                    .get()
                    .await()

                if (memberSnapshot.exists()) {
                    val item = memberSnapshot
                        .getValue(PSJAttendance::class.java)

                    if (item != null) {
                        result.add(
                            item.copy(
                                eventId = eventId,
                                memberId = memberId
                            )
                        )
                    }
                }
            }

            Result.success(
                result.sortedByDescending { it.submittedAt }
            )

        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
