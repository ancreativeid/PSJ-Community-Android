package com.psj.community.data.repository

import com.google.firebase.database.FirebaseDatabase
import com.psj.community.data.model.PSJNotification
import kotlinx.coroutines.tasks.await

class PSJNotificationRepository {
    private val root = FirebaseDatabase.getInstance(
        "https://psj-community-v2-default-rtdb.asia-southeast1.firebasedatabase.app"
    ).reference

    suspend fun getNotifications(uid: String): Result<List<PSJNotification>> = try {
        if (uid.isBlank()) throw Exception("UID akun tidak ditemukan.")
        val snapshot = root.child("notifications").child(uid).get().await()
        val items = snapshot.children.mapNotNull { child ->
            val id = child.key ?: return@mapNotNull null
            child.getValue(PSJNotification::class.java)?.copy(id = id)
        }.sortedByDescending { it.createdAt }
        Result.success(items)
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun markAsRead(uid: String, notificationId: String): Result<Boolean> = try {
        if (uid.isBlank() || notificationId.isBlank()) {
            throw Exception("Data notifikasi tidak valid.")
        }
        root.child("notifications").child(uid).child(notificationId)
            .child("isRead").setValue(true).await()
        Result.success(true)
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun markAllAsRead(uid: String): Result<Boolean> = try {
        if (uid.isBlank()) throw Exception("UID akun tidak ditemukan.")
        val snapshot = root.child("notifications").child(uid).get().await()
        val updates = mutableMapOf<String, Any>()
        snapshot.children.forEach { child ->
            val id = child.key ?: return@forEach
            val read = child.child("isRead").getValue(Boolean::class.java) ?: false
            if (!read) updates["$id/isRead"] = true
        }
        if (updates.isNotEmpty()) {
            root.child("notifications").child(uid).updateChildren(updates).await()
        }
        Result.success(true)
    } catch (e: Exception) {
        Result.failure(e)
    }
}
