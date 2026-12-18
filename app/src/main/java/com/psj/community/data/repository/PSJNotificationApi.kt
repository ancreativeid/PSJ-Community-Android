package com.psj.community.data.repository

import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.tasks.await
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object PSJNotificationApi {
    private const val WORKER_URL = "https://psj-community-api-v2.ancreative-id.workers.dev"

    suspend fun registerDeviceToken(token: String): Result<Boolean> = request(
        JSONObject().put("action", "registerNotificationDevice").put("token", token)
    )

    suspend fun dispatch(
        title: String,
        message: String,
        type: String,
        targetMenu: String,
        audience: String,
        eventKey: String,
        targetUid: String = "",
        targetMemberId: String = ""
    ): Result<Boolean> {
        val body = JSONObject()
            .put("action", "dispatchNotification")
            .put("title", title)
            .put("message", message)
            .put("type", type)
            .put("targetMenu", targetMenu)
            .put("audience", audience)
            .put("eventKey", eventKey)
        if (targetUid.isNotBlank()) body.put("targetUid", targetUid)
        if (targetMemberId.isNotBlank()) body.put("targetMemberId", targetMemberId)
        return request(body)
    }

    private suspend fun request(body: JSONObject): Result<Boolean> = try {
        val user = FirebaseAuth.getInstance().currentUser
            ?: throw Exception("Sesi login tidak ditemukan.")
        val idToken = user.getIdToken(false).await().token
            ?: throw Exception("Token login tidak tersedia.")
        val response = withContext(Dispatchers.IO) {
            val connection = URL(WORKER_URL).openConnection() as HttpURLConnection
            try {
                connection.requestMethod = "POST"
                connection.connectTimeout = 20000
                connection.readTimeout = 45000
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.setRequestProperty("Authorization", "Bearer $idToken")
                connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
                val status = connection.responseCode
                val stream = if (status in 200..299) connection.inputStream else connection.errorStream
                val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                val json = JSONObject(text.ifBlank { "{}" })
                if (status !in 200..299 || !json.optBoolean("success", false)) {
                    throw Exception(json.optString("message", "Notifikasi belum dapat dikirim."))
                }
                true
            } finally {
                connection.disconnect()
            }
        }
        Result.success(response)
    } catch (e: Exception) {
        Result.failure(e)
    }
}
