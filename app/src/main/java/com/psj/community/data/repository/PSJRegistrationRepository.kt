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

            val ref = database.push()
            val id = ref.key
                ?: throw Exception("ID pendaftaran gagal dibuat")

            val data = registration.copy(
                id = id,
                status = "pending_admin",
                submittedAt = System.currentTimeMillis()
            )

            ref.setValue(data).await()

            Result.success(id)

        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // Verifikasi awal oleh Admin.
    suspend fun verifyByAdmin(
        registrationId: String,
        approved: Boolean,
        note: String = ""
    ): Result<Boolean> {
        return try {
            if (registrationId.isBlank()) {
                throw Exception("ID pendaftaran tidak valid")
            }

            val updates = mapOf<String, Any>(
                "status" to if (approved) {
                    "pending_superadmin"
                } else {
                    "rejected"
                },
                "adminNote" to note,
                "verifiedAt" to System.currentTimeMillis()
            )

            database.child(registrationId)
                .updateChildren(updates)
                .await()

            Result.success(true)

        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // Keputusan akhir oleh Super Admin.
    // SETUJUI = diproses melalui Cloudflare Worker.
    // TOLAK = diperbarui langsung melalui Firebase.
    suspend fun decideBySuperAdmin(
        registrationId: String,
        approved: Boolean,
        note: String = ""
    ): Result<Boolean> {
        return try {

            if (registrationId.isBlank()) {
                throw Exception("ID pendaftaran tidak valid")
            }

            if (approved) {

                // Pastikan akun yang sedang login adalah Super Admin.
                val user = FirebaseAuth.getInstance().currentUser
                    ?: throw Exception("Silakan login kembali.")

                // Ambil Firebase ID Token.
                val tokenResult = user.getIdToken(false).await()
                val idToken = tokenResult.token
                    ?: throw Exception("Token login tidak tersedia.")

                // Siapkan permintaan sesuai format WORKER.JS.
                val requestBody = JSONObject().apply {
                    put("registrationId", registrationId)
                    put("note", note)
                }

                // Kirim permintaan ke Cloudflare Worker.
                val workerResponse = withContext(Dispatchers.IO) {

                    val connection = URL(workerUrl)
                        .openConnection() as HttpURLConnection

                    try {
                        connection.requestMethod = "POST"
                        connection.connectTimeout = 30000
                        connection.readTimeout = 60000
                        connection.doOutput = true

                        connection.setRequestProperty(
                            "Content-Type",
                            "application/json"
                        )

                        connection.setRequestProperty(
                            "Authorization",
                            "Bearer $idToken"
                        )

                        connection.outputStream.use { output ->
                            output.write(
                                requestBody.toString().toByteArray(Charsets.UTF_8)
                            )
                        }

                        val statusCode = connection.responseCode

                        val responseStream =
                            if (statusCode in 200..299) {
                                connection.inputStream
                            } else {
                                connection.errorStream
                            }

                        val responseText = responseStream
                            ?.bufferedReader()
                            ?.use { it.readText() }
                            ?: ""

                        Pair(statusCode, responseText)

                    } finally {
                        connection.disconnect()
                    }
                }

                val statusCode = workerResponse.first
                val responseText = workerResponse.second

                val responseJson = try {
                    JSONObject(responseText)
                } catch (e: Exception) {
                    throw Exception(
                        "Respons Cloudflare Worker tidak valid."
                    )
                }

                val success = responseJson.optBoolean("success", false)

                if (statusCode !in 200..299 || !success) {
                    val message = responseJson.optString(
                        "message",
                        "Persetujuan melalui Cloudflare Worker gagal."
                    )

                    throw Exception(message)
                }

                // Worker sudah memproses persetujuan.
                // Jangan mengubah status Firebase lagi dari Android.

                Result.success(true)

            } else {

                // Proses penolakan langsung melalui Firebase.
                // approvedAt diisi agar sesuai validasi Rules.
                val updates = mapOf<String, Any>(
                    "status" to "rejected",
                    "superAdminNote" to note,
                    "approvedAt" to System.currentTimeMillis()
                )

                database.child(registrationId)
                    .updateChildren(updates)
                    .await()

                Result.success(true)
            }

        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
