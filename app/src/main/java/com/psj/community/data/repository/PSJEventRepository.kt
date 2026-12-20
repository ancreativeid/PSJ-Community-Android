package com.psj.community.data.repository

import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ServerValue
import com.psj.community.data.model.PSJEvent
import com.psj.community.data.repository.PSJNotificationApi
import kotlinx.coroutines.tasks.await

class PSJEventRepository {

    private val database = FirebaseDatabase.getInstance(
        "https://psj-community-v2-default-rtdb.asia-southeast1.firebasedatabase.app"
    ).reference.child("events")

    // Mengambil seluruh acara
    suspend fun getEvents(): Result<List<PSJEvent>> {
        return try {
            val snapshot = database.get().await()

            val events = snapshot.children.mapNotNull { child ->
                val id = child.key ?: return@mapNotNull null

                child.getValue(PSJEvent::class.java)?.copy(id = id)
            }.sortedBy { it.date + it.startTime }

            Result.success(events)

        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // Menyimpan acara baru
    suspend fun addEvent(event: PSJEvent): Result<String> {
        return try {
            val ref = database.push()
            val id = ref.key ?: throw Exception("ID acara gagal dibuat")

            val data = event.copy(
                id = id,
                createdAt = System.currentTimeMillis(),
                updatedAt = System.currentTimeMillis()
            )

            ref.setValue(data).await()
            PSJNotificationApi.dispatch(
                title = "Acara PSJ Baru", message = "${data.title} • ${data.date} ${data.startTime}",
                type = "event", targetMenu = "Acara Komunitas", audience = "all", eventKey = "event-created-$id"
            ).getOrElse { error ->
                throw Exception("Acara tersimpan, tetapi notifikasi gagal dikirim: ${error.message}")
            }
            Result.success(id)

        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // Memperbarui acara
    suspend fun updateEvent(event: PSJEvent): Result<Boolean> {
        return try {
            if (event.id.isBlank()) {
                throw Exception("ID acara tidak valid")
            }

            val updateTimestamp = System.currentTimeMillis()
            val updates = mapOf<String, Any>(
                "title" to event.title,
                "description" to event.description,
                "date" to event.date,
                "startTime" to event.startTime,
                "endTime" to event.endTime,
                "location" to event.location,
                "flyerUrl" to event.flyerUrl,
                "attendanceEnabled" to event.attendanceEnabled,
                "updatedAt" to updateTimestamp
            )

            database.child(event.id).updateChildren(updates).await()
            PSJNotificationApi.dispatch(
                title = "Perubahan Acara PSJ", message = "${event.title} • ${event.date} ${event.startTime}",
                type = "event", targetMenu = "Acara Komunitas", audience = "all", eventKey = "event-updated-${event.id}-${updateTimestamp}"
            ).getOrElse { error ->
                throw Exception("Acara diperbarui, tetapi notifikasi gagal dikirim: ${error.message}")
            }
            Result.success(true)

        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // Menghapus acara
    suspend fun deleteEvent(eventId: String): Result<Boolean> {
        return try {
            if (eventId.isBlank()) {
                throw Exception("ID acara tidak valid")
            }

            val existing = database.child(eventId).get().await()
            val oldEvent = existing.getValue(PSJEvent::class.java)
            database.child(eventId).removeValue().await()

            if (oldEvent != null) {
                PSJNotificationApi.dispatch(
                    title = "Acara PSJ Dihapus",
                    message = oldEvent.title,
                    type = "event",
                    targetMenu = "Acara Komunitas",
                    audience = "all",
                    eventKey = "event-deleted-$eventId-${System.currentTimeMillis()}"
                ).getOrElse { error ->
                    throw Exception("Acara terhapus, tetapi notifikasi gagal dikirim: ${error.message}")
                }
            }

            Result.success(true)

        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
