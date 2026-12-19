package com.psj.community.data.repository

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.FirebaseDatabase
import com.psj.community.data.model.PSJRegistration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

class PSJRegistrationRepository {

    private val database = FirebaseDatabase.getInstance(
        "https://psj-community-v2-default-rtdb.asia-southeast1.firebasedatabase.app"
    ).reference.child("registrationRequests")

    private val workerUrl =
        "https://psj-community-api-v2.ancreative-id.workers.dev"

    private suspend fun callWorker(requestBody: JSONObject): JSONObject {
        val user = FirebaseAuth.getInstance().currentUser
            ?: throw Exception("Silakan login kembali.")
        val idToken = user.getIdToken(false).await().token
            ?: throw Exception("Token login tidak tersedia.")

        return withContext(Dispatchers.IO) {
            val connection = URL(workerUrl).openConnection() as HttpURLConnection
            try {
                connection.requestMethod = "POST"
                connection.connectTimeout = 30000
                connection.readTimeout = 60000
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.setRequestProperty("Authorization", "Bearer $idToken")
                connection.outputStream.use {
                    it.write(requestBody.toString().toByteArray(Charsets.UTF_8))
                }

                val statusCode = connection.responseCode
                val stream = if (statusCode in 200..299) {
                    connection.inputStream
                } else {
                    connection.errorStream
                }
                val responseText = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                val response = try {
                    JSONObject(responseText)
                } catch (_: Exception) {
                    throw Exception("Respons Cloudflare Worker tidak valid.")
                }

                if (statusCode !in 200..299 || !response.optBoolean("success", false)) {
                    throw Exception(response.optString("message", "Permintaan gagal diproses."))
                }
                response
            } finally {
                connection.disconnect()
            }
        }
    }

        private suspend fun callPublicWorker(requestBody: JSONObject): JSONObject {
        return withContext(Dispatchers.IO) {
            val connection = URL(workerUrl).openConnection() as HttpURLConnection
            try {
                connection.requestMethod = "POST"
                connection.connectTimeout = 30000
                connection.readTimeout = 60000
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.outputStream.use { it.write(requestBody.toString().toByteArray(Charsets.UTF_8)) }
                val statusCode = connection.responseCode
                val stream = if (statusCode in 200..299) connection.inputStream else connection.errorStream
                val responseText = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                val response = try { JSONObject(responseText) } catch (_: Exception) {
                    throw Exception("Respons Cloudflare Worker tidak valid.")
                }
                if (statusCode !in 200..299 || !response.optBoolean("success", false)) {
                    throw Exception(response.optString("message", "Permintaan gagal diproses."))
                }
                response
            } finally { connection.disconnect() }
        }
    }

    // Mengambil seluruh pendaftaran.
    suspend fun getRegistrations(): Result<List<PSJRegistration>> {
        return try {
            val snapshot = database.get().await()

            val registrations = snapshot.children.mapNotNull { child ->
                val id = child.key ?: return@mapNotNull null

                child.getValue(PSJRegistration::class.java)?.copy(id = id)
            }.sortedByDescending { it.submittedAt }

            Result.success(registrations)

        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // Mengirim pendaftaran anggota.
    suspend fun submitRegistration(
        registration: PSJRegistration
    ): Result<String> {
        return try {
            if (registration.name.isBlank()) {
                throw Exception("Nama lengkap wajib diisi")
            }

            if (registration.whatsapp.isBlank()) {
                throw Exception("Nomor WhatsApp wajib diisi")
            }

            if (registration.email.isBlank()) {
                throw Exception("Email wajib diisi")
            }

            val response = callPublicWorker(JSONObject().apply {
                put("action", "submitMemberRegistration")
                put("name", registration.name)
                put("nickname", registration.nickname)
                put("whatsapp", registration.whatsapp)
                put("email", registration.email)
                put("address", registration.address)
                put("birthDate", registration.birthDate)
                put("gender", registration.gender)
                put("region", registration.region)
                put("emergencyContact", registration.emergencyContact)
                put("reason", registration.reason)
            })
            val id = response.optString("registrationId")
            if (id.isBlank()) throw Exception("Nomor pendaftaran tidak diterima dari server.")
            Result.success(id)

        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // Permintaan aktivasi anggota lama dikirim tanpa login, lalu diverifikasi pengurus.
    suspend fun submitLegacyActivation(memberId: String, email: String): Result<Boolean> {
        return try {
            val normalizedId = memberId.trim().uppercase()
            val normalizedEmail = email.trim().lowercase()
            if (!Regex("^PSJ-\\d{3}$").matches(normalizedId)) {
                throw Exception("Format ID PSJ tidak valid.")
            }
            if (!android.util.Patterns.EMAIL_ADDRESS.matcher(normalizedEmail).matches()) {
                throw Exception("Format email tidak valid.")
            }
            val response = withContext(Dispatchers.IO) {
                val connection = URL(workerUrl).openConnection() as HttpURLConnection
                try {
                    connection.requestMethod = "POST"
                    connection.connectTimeout = 20000
                    connection.readTimeout = 30000
                    connection.doOutput = true
                    connection.setRequestProperty("Content-Type", "application/json")
                    val body = JSONObject().apply {
                        put("action", "submitLegacyActivationRequest")
                        put("memberId", normalizedId)
                        put("email", normalizedEmail)
                    }
                    connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
                    val status = connection.responseCode
                    val stream = if (status in 200..299) connection.inputStream else connection.errorStream
                    val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                    val json = JSONObject(text)
                    if (status !in 200..299 || !json.optBoolean("success", false)) {
                        throw Exception(json.optString("message", "Permintaan aktivasi gagal."))
                    }
                    json
                } finally {
                    connection.disconnect()
                }
            }
            Result.success(true)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // Verifikasi awal dilakukan oleh Worker setelah memeriksa role Admin aktif.
    suspend fun verifyByAdmin(
        registrationId: String,
        approved: Boolean,
        note: String = ""
    ): Result<Boolean> {
        return try {
            if (registrationId.isBlank()) {
                throw Exception("ID pendaftaran tidak valid")
            }

            callWorker(JSONObject().apply {
                put("action", "verifyRegistrationByAdmin")
                put("registrationId", registrationId)
                put("approved", approved)
                put("note", note)
            })

            Result.success(true)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // Keputusan akhir hanya diproses Worker setelah verifikasi UID Super Admin.
    suspend fun decideBySuperAdmin(
        registrationId: String,
        approved: Boolean,
        note: String = ""
    ): Result<Boolean> {
        return try {
            if (registrationId.isBlank()) {
                throw Exception("ID pendaftaran tidak valid")
            }

            callWorker(JSONObject().apply {
                put("action", "decideRegistrationBySuperAdmin")
                put("registrationId", registrationId)
                put("approved", approved)
                put("note", note)
            })

            Result.success(true)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // Hanya Super Admin yang dapat mengirim ulang email untuk aktivasi yang sudah disetujui.
    suspend fun resendLegacyActivationPasswordEmail(registrationId: String): Result<Boolean> {
        return try {
            if (registrationId.isBlank()) throw Exception("ID permintaan tidak valid.")
            callWorker(JSONObject().apply {
                put("action", "resendLegacyActivationPasswordEmail")
                put("registrationId", registrationId)
            })
            Result.success(true)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

}
