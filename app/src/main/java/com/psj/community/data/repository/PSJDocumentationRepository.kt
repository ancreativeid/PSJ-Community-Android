
package com.psj.community.data.repository

import com.google.firebase.database.FirebaseDatabase
import com.psj.community.data.model.PSJDocumentation
import com.psj.community.data.repository.PSJNotificationApi
import kotlinx.coroutines.tasks.await

class PSJDocumentationRepository {

    private val database = FirebaseDatabase.getInstance(
        "https://psj-community-v2-default-rtdb.asia-southeast1.firebasedatabase.app"
    ).reference.child("documentation")

    // Mengambil seluruh dokumentasi
    suspend fun getDocumentations(): Result<List<PSJDocumentation>> {
        return try {
            val snapshot = database.get().await()

            val items = snapshot.children.mapNotNull { child ->
                val id = child.key ?: return@mapNotNull null
                child.getValue(PSJDocumentation::class.java)?.copy(id = id)
            }.sortedByDescending { it.createdAt }

            Result.success(items)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // Menambahkan dokumentasi
    suspend fun addDocumentation(
        item: PSJDocumentation
    ): Result<String> {
        return try {
            val ref = database.push()
            val id = ref.key ?: throw Exception("ID dokumentasi gagal dibuat")

            val data = item.copy(
                id = id,
                createdAt = System.currentTimeMillis(),
                updatedAt = System.currentTimeMillis()
            )

            ref.setValue(data).await()
            PSJNotificationApi.dispatch(
                title = "Dokumentasi PSJ Baru", message = data.title,
                type = "documentation", targetMenu = "Dokumentasi", audience = "all", eventKey = "documentation-$id"
            )
            Result.success(id)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // Mengubah dokumentasi
    suspend fun updateDocumentation(
        item: PSJDocumentation
    ): Result<Boolean> {
        return try {
            if (item.id.isBlank()) {
                throw Exception("ID dokumentasi tidak valid")
            }

            val updates = mapOf<String, Any>(
                "title" to item.title,
                "eventName" to item.eventName,
                "date" to item.date,
                "location" to item.location,
                "photo1Url" to item.photo1Url,
                "photo2Url" to item.photo2Url,
                "photo3Url" to item.photo3Url,
                "description" to item.description,
                "updatedAt" to System.currentTimeMillis()
            )

            database.child(item.id).updateChildren(updates).await()
            PSJNotificationApi.dispatch(
                title = "Dokumentasi PSJ Diperbarui",
                message = item.title,
                type = "documentation",
                targetMenu = "Dokumentasi",
                audience = "all",
                eventKey = "documentation-updated-${item.id}-${updates["updatedAt"]}"
            )
            Result.success(true)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // Menghapus dokumentasi
    suspend fun deleteDocumentation(
        id: String
    ): Result<Boolean> {
        return try {
            if (id.isBlank()) {
                throw Exception("ID dokumentasi tidak valid")
            }

            val existing = database.child(id).get().await()
            val title = existing.child("title").getValue(String::class.java)
                ?.takeIf { it.isNotBlank() } ?: "Dokumentasi PSJ"
            database.child(id).removeValue().await()
            PSJNotificationApi.dispatch(
                title = "Dokumentasi PSJ Dihapus",
                message = title,
                type = "documentation",
                targetMenu = "Dokumentasi",
                audience = "all",
                eventKey = "documentation-deleted-$id"
            )
            Result.success(true)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
