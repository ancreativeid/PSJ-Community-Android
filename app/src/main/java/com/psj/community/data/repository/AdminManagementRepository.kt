package com.psj.community.data.repository

import com.google.firebase.auth.FirebaseAuth
import com.psj.community.data.model.AdminManagedMember
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

class AdminManagementRepository {
    private val endpoint = "https://psj-community-api-v2.ancreative-id.workers.dev"

    private suspend fun post(operation: String, memberId: String = ""): JSONObject {
        val user = FirebaseAuth.getInstance().currentUser ?: throw Exception("Sesi login tidak ditemukan.")
        val idToken = user.getIdToken(false).await().token ?: throw Exception("Token login tidak tersedia.")
        return withContext(Dispatchers.IO) {
            val connection = URL(endpoint).openConnection() as HttpURLConnection
            try {
                connection.requestMethod = "POST"
                connection.connectTimeout = 20000
                connection.readTimeout = 30000
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.setRequestProperty("Authorization", "Bearer $idToken")
                val body = JSONObject().apply {
                    put("action", "manageAdmin")
                    put("operation", operation)
                    if (memberId.isNotBlank()) put("memberId", memberId)
                }
                connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
                val status = connection.responseCode
                val stream = if (status in 200..299) connection.inputStream else connection.errorStream
                val raw = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                val payload = try { JSONObject(raw) } catch (_: Exception) { throw Exception("Respons server tidak valid.") }
                if (status !in 200..299 || !payload.optBoolean("success", false)) {
                    throw Exception(payload.optString("message", "Permintaan Kelola Admin gagal."))
                }
                payload
            } finally {
                connection.disconnect()
            }
        }
    }

    suspend fun getMembers(): Result<List<AdminManagedMember>> = try {
        val array = post("list").optJSONArray("members")
        val members = buildList {
            if (array != null) for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                add(AdminManagedMember(
                    memberId = item.optString("memberId"),
                    name = item.optString("name"),
                    role = item.optString("role", "member"),
                    active = item.optBoolean("active", false)
                ))
            }
        }
        Result.success(members)
    } catch (e: Exception) { Result.failure(e) }

    suspend fun setAdmin(memberId: String, makeAdmin: Boolean): Result<Boolean> = try {
        post(if (makeAdmin) "grant" else "revoke", memberId)
        Result.success(true)
    } catch (e: Exception) { Result.failure(e) }
}
