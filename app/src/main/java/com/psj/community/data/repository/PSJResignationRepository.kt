package com.psj.community.data.repository

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.FirebaseDatabase
import com.psj.community.data.model.PSJResignation
import com.psj.community.data.model.UserAccount
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

class PSJResignationRepository {
    private val root = FirebaseDatabase.getInstance(
        "https://psj-community-v2-default-rtdb.asia-southeast1.firebasedatabase.app"
    ).reference
    private val database = root.child("resignationRequests")
    private val memberIndex = root.child("resignationRequestsByMember")

    private companion object {
        const val SUPER_ADMIN_UID = "3PAhthNZ12V4c3kIIh2fN4DacYF3"
        const val ADMIN_PSJ_UID = "UeCyjzZDMfee8abpngslBfnwRev2"
    }

    private suspend fun callWorker(
        action: String,
        requestId: String = "",
        approved: Boolean = false,
        note: String = "",
        extra: Map<String, String> = emptyMap()
    ): JSONObject {
        val user = FirebaseAuth.getInstance().currentUser ?: throw Exception("Silakan login kembali.")
        val token = user.getIdToken(false).await().token ?: throw Exception("Token login tidak tersedia.")
        return withContext(Dispatchers.IO) {
            val connection = URL("https://psj-community-api-v2.ancreative-id.workers.dev").openConnection() as HttpURLConnection
            try {
                connection.requestMethod = "POST"
                connection.connectTimeout = 20000
                connection.readTimeout = 60000
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.setRequestProperty("Authorization", "Bearer $token")
                val body = JSONObject().apply {
                    put("action", action)
                    if (requestId.isNotBlank()) put("requestId", requestId)
                    if (action != "submitResignation") {
                        put("approved", approved)
                        put("note", note)
                    }
                    extra.forEach { (key, value) -> put(key, value) }
                }
                connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
                val code = connection.responseCode
                val stream = if (code in 200..299) connection.inputStream else connection.errorStream
                val responseText = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                val result = try { JSONObject(responseText) } catch (_: Exception) {
                    throw Exception("Respons Cloudflare Worker tidak valid.")
                }
                if (code !in 200..299 || !result.optBoolean("success", false)) {
                    throw Exception(result.optString("message", "Permintaan gagal diproses."))
                }
                result
            } finally {
                connection.disconnect()
            }
        }
    }

    // Admin aktif membaca antrean global; anggota hanya membaca arsip pengajuannya sendiri,
    // termasuk setelah akun dinonaktifkan.
    suspend fun getResignations(memberId: String): Result<List<PSJResignation>> = try {
        val uid = FirebaseAuth.getInstance().currentUser?.uid
            ?: throw Exception("Silakan login terlebih dahulu.")
        val accountSnapshot = root.child("accounts").child(uid).get().await()
        val account = accountSnapshot.getValue(UserAccount::class.java)
            ?: throw Exception("Data akun tidak ditemukan.")
        val role = account.role.lowercase()
        val status = account.status.lowercase()
        val isActiveAdmin = status in listOf("active", "aktif") &&
            role in listOf("admin", "super_admin")
        val snapshot = if (isActiveAdmin) {
            database.get().await()
        } else {
            val ownMemberId = account.memberId
            if (ownMemberId.isBlank() || memberId != ownMemberId) {
                throw Exception("Riwayat hanya dapat dibuka oleh pemilik akun.")
            }
            memberIndex.child(ownMemberId).get().await()
        }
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
        if (resignation.memberId.isBlank()) throw Exception("ID anggota tidak ditemukan.")
        if (resignation.reason.trim().length < 5) throw Exception("Alasan pengunduran diri minimal 5 karakter.")

        val accountSnapshot = root.child("accounts").child(user.uid).get().await()
        val account = accountSnapshot.getValue(UserAccount::class.java)
            ?: throw Exception("Data akun tidak ditemukan.")
        if (account.memberId != resignation.memberId) {
            throw Exception("ID anggota tidak sesuai dengan akun login.")
        }
        if (!account.status.equals("active", ignoreCase = true)) {
            throw Exception("Akun anggota tidak aktif.")
        }

        val result = callWorker(
            action = "submitResignation",
            extra = mapOf(
                "memberId" to resignation.memberId,
                "resignationDate" to resignation.resignationDate,
                "reason" to resignation.reason.trim(),
                "description" to resignation.description.trim()
            )
        )
        val requestId = result.optString("requestId")
        if (requestId.isBlank()) throw Exception("Pengajuan terkirim tetapi ID riwayat tidak diterima.")
        Result.success(requestId)
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun submitAdminMemberRemoval(
        memberId: String,
        memberName: String,
        effectiveDate: String,
        reason: String,
        description: String = ""
    ): Result<String> = try {
        if (memberId.isBlank() || reason.trim().length < 5) throw Exception("Data pengeluaran anggota tidak lengkap.")
        val user = FirebaseAuth.getInstance().currentUser ?: throw Exception("Silakan login kembali.")
        val token = user.getIdToken(false).await().token ?: throw Exception("Token login tidak tersedia.")
        withContext(Dispatchers.IO) {
            val connection = URL("https://psj-community-api-v2.ancreative-id.workers.dev").openConnection() as HttpURLConnection
            try {
                connection.requestMethod = "POST"
                connection.connectTimeout = 20000
                connection.readTimeout = 60000
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.setRequestProperty("Authorization", "Bearer $token")
                val body = JSONObject().apply {
                    put("action", "submitAdminMemberRemoval")
                    put("memberId", memberId)
                    put("memberName", memberName)
                    put("resignationDate", effectiveDate)
                    put("reason", reason.trim())
                    put("description", description.trim())
                }
                connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
                val code = connection.responseCode
                val stream = if (code in 200..299) connection.inputStream else connection.errorStream
                val response = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                val json = try { JSONObject(response) } catch (_: Exception) { throw Exception("Respons Worker tidak valid.") }
                if (code !in 200..299 || !json.optBoolean("success", false)) {
                    throw Exception(json.optString("message", "Pengajuan pengeluaran gagal."))
                }
                val id = json.optString("requestId")
                if (id.isBlank()) throw Exception("ID pengajuan tidak diterima.")
                id
            } finally { connection.disconnect() }
        }.let { Result.success(it) }
    } catch (e: Exception) { Result.failure(e) }

    suspend fun verifyByAdmin(requestId: String, approved: Boolean, note: String = ""): Result<Boolean> = try {
        if (requestId.isBlank()) throw Exception("ID pengajuan tidak valid")
        callWorker("verifyResignationByAdmin", requestId, approved, note)
        Result.success(true)
    } catch (e: Exception) { Result.failure(e) }

    suspend fun decideBySuperAdmin(requestId: String, approved: Boolean, note: String = ""): Result<Boolean> = try {
        if (requestId.isBlank()) throw Exception("ID pengajuan tidak valid")
        callWorker("decideResignationBySuperAdmin", requestId, approved, note)
        Result.success(true)
    } catch (e: Exception) { Result.failure(e) }

}
