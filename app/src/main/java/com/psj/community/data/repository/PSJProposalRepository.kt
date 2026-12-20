package com.psj.community.data.repository

import com.google.firebase.database.FirebaseDatabase
import com.psj.community.data.model.PSJProposal
import com.psj.community.data.repository.PSJNotificationApi
import kotlinx.coroutines.tasks.await

class PSJProposalRepository {

    private val database = FirebaseDatabase.getInstance(
        "https://psj-community-v2-default-rtdb.asia-southeast1.firebasedatabase.app"
    ).reference.child("proposals")

    // Mengambil seluruh proposal.
    suspend fun getProposals(canManage: Boolean): Result<List<PSJProposal>> {
        return try {
            val source = if (canManage) database else (database.parent?.child("publishedProposals")
                ?: throw Exception("Referensi proposal tidak tersedia"))
            val snapshot = source.get().await()

            val proposals = snapshot.children.mapNotNull { child ->
                val id = child.key ?: return@mapNotNull null
                child.getValue(PSJProposal::class.java)?.copy(id = id)
            }.sortedByDescending { it.createdAt }

            Result.success(proposals)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // Menambahkan proposal.
    suspend fun addProposal(
        proposal: PSJProposal
    ): Result<String> {
        return try {
            if (proposal.title.isBlank()) {
                throw Exception("Judul proposal wajib diisi")
            }

            if (proposal.eventName.isBlank()) {
                throw Exception("Nama kegiatan wajib diisi")
            }

            val ref = database.push()
            val id = ref.key ?: throw Exception("ID proposal gagal dibuat")
            val now = System.currentTimeMillis()

            val data = proposal.copy(
                id = id,
                status = "draft",
                createdAt = now,
                updatedAt = now
            )

            ref.setValue(data).await()
            val notification = PSJNotificationApi.dispatch(
                title = "Draft Proposal PSJ Baru",
                message = "Draft proposal ${data.title} telah dibuat dan menunggu tindak lanjut pengurus.",
                type = "proposal", targetMenu = "Proposal Otomatis", audience = "admins",
                eventKey = "proposal-created-$id"
            )
            notification.getOrElse { error ->
                throw Exception("Draft proposal tersimpan, tetapi notifikasi Admin gagal dikirim: ${error.message}")
            }

            Result.success(id)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // Memperbarui proposal.
    suspend fun updateProposal(
        proposal: PSJProposal
    ): Result<Boolean> {
        return try {
            if (proposal.id.isBlank()) {
                throw Exception("ID proposal tidak valid")
            }

            val updates = mapOf<String, Any>(
                "proposalNumber" to proposal.proposalNumber,
                "title" to proposal.title,
                "eventName" to proposal.eventName,
                "theme" to proposal.theme,
                "background" to proposal.background,
                "objectives" to proposal.objectives,
                "date" to proposal.date,
                "startTime" to proposal.startTime,
                "location" to proposal.location,
                "schedule" to proposal.schedule,
                "participants" to proposal.participants,
                "budgetDetails" to proposal.budgetDetails,
                "totalBudget" to proposal.totalBudget,
                "fundingSource" to proposal.fundingSource,
                "closing" to proposal.closing,
                "updatedAt" to System.currentTimeMillis()
            )

            val proposalRef = database.child(proposal.id)
            val current = proposalRef.get().await()
            if (!current.exists()) throw Exception("Proposal tidak ditemukan")

            val now = System.currentTimeMillis()
            val root = database.parent ?: throw Exception("Referensi database tidak tersedia")
            val currentStatus = current.child("status").getValue(String::class.java) ?: "draft"
            val synchronizedUpdates = mutableMapOf<String, Any?>()

            updates.forEach { (key, value) ->
                synchronizedUpdates["proposals/${proposal.id}/$key"] = value
                if (currentStatus == "published") {
                    synchronizedUpdates["publishedProposals/${proposal.id}/$key"] = value
                }
            }
            synchronizedUpdates["proposals/${proposal.id}/updatedAt"] = now
            if (currentStatus == "published") {
                synchronizedUpdates["publishedProposals/${proposal.id}/updatedAt"] = now
            }

            root.updateChildren(synchronizedUpdates).await()

            val audience = if (currentStatus == "published") "all" else "admins"
            val notification = PSJNotificationApi.dispatch(
                title = if (currentStatus == "published") "Proposal PSJ Diperbarui" else "Draft Proposal PSJ Diperbarui",
                message = "Proposal ${proposal.title} telah diperbarui.",
                type = "proposal", targetMenu = "Proposal Otomatis", audience = audience,
                eventKey = "proposal-updated-${proposal.id}-${now}"
            )
            notification.getOrElse { error ->
                throw Exception("Proposal tersimpan, tetapi notifikasi gagal dikirim: ${error.message}")
            }
            Result.success(true)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // Mengubah status proposal.
    suspend fun updateProposalStatus(
        proposalId: String,
        status: String
    ): Result<Boolean> {
        return try {
            val allowed = listOf("draft", "published", "archived")

            if (proposalId.isBlank() || status !in allowed) {
                throw Exception("Data atau status proposal tidak valid")
            }

            val source = database.child(proposalId)
            val snapshot = source.get().await()
            if (!snapshot.exists()) throw Exception("Proposal tidak ditemukan")
            val now = System.currentTimeMillis()
            source.updateChildren(
                mapOf(
                    "status" to status,
                    "updatedAt" to now
                )
            ).await()

            val publishedRef = database.parent?.child("publishedProposals")?.child(proposalId)
                ?: throw Exception("Referensi publikasi tidak tersedia")
            if (status == "published") {
                val proposal = snapshot.getValue(PSJProposal::class.java)
                    ?: throw Exception("Data proposal tidak valid")
                publishedRef.setValue(proposal.copy(id = proposalId, status = "published", updatedAt = now)).await()
            } else {
                publishedRef.removeValue().await()
            }

            val proposalTitle = snapshot.child("title").getValue(String::class.java).orEmpty()
            val notification = when (status) {
                "published" -> PSJNotificationApi.dispatch(
                    title = "Proposal Kegiatan PSJ",
                    message = "Proposal $proposalTitle telah dipublikasikan.",
                    type = "proposal", targetMenu = "Proposal Otomatis", audience = "all",
                    eventKey = "proposal-published-$proposalId-$now"
                )
                "archived" -> PSJNotificationApi.dispatch(
                    title = "Proposal PSJ Diarsipkan",
                    message = "Proposal $proposalTitle telah diarsipkan.",
                    type = "proposal", targetMenu = "Proposal Otomatis", audience = "all",
                    eventKey = "proposal-archived-$proposalId-$now"
                )
                else -> PSJNotificationApi.dispatch(
                    title = "Proposal PSJ Dikembalikan ke Draft",
                    message = "Status proposal $proposalTitle berubah menjadi draft.",
                    type = "proposal", targetMenu = "Proposal Otomatis", audience = "admins",
                    eventKey = "proposal-draft-$proposalId-$now"
                )
            }
            notification.getOrElse { error ->
                throw Exception("Status proposal tersimpan, tetapi notifikasi gagal dikirim: ${error.message}")
            }
            Result.success(true)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // Menghapus proposal. Akses dibatasi oleh Firebase Rules untuk admin PSJ.
    suspend fun deleteProposal(proposalId: String): Result<Boolean> {
        return try {
            if (proposalId.isBlank()) throw Exception("ID proposal tidak valid")
            val root = database.parent ?: throw Exception("Referensi database tidak tersedia")
            val existing = database.child(proposalId).get().await()
            if (!existing.exists()) throw Exception("Proposal tidak ditemukan")
            val title = existing.child("title").getValue(String::class.java).orEmpty()
            val wasPublished = existing.child("status").getValue(String::class.java) == "published"
            val removals = mapOf<String, Any?>(
                "proposals/$proposalId" to null,
                "publishedProposals/$proposalId" to null
            )
            root.updateChildren(removals).await()
            val notification = PSJNotificationApi.dispatch(
                title = "Proposal PSJ Dihapus",
                message = "Proposal $title telah dihapus.",
                type = "proposal", targetMenu = "Proposal Otomatis",
                audience = if (wasPublished) "all" else "admins",
                eventKey = "proposal-deleted-$proposalId-${System.currentTimeMillis()}"
            )
            notification.getOrElse { error ->
                throw Exception("Proposal terhapus, tetapi notifikasi gagal dikirim: ${error.message}")
            }
            Result.success(true)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
