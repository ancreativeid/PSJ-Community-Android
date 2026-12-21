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
        // Coba perbarui token terlebih dahulu. Jika refresh ditolak sementara
        // sesi masih memiliki token tersimpan, gunakan token sesi tersebut sebagai
        // fallback; Worker tetap memverifikasi token langsung ke Firebase Auth.
        val tokenResult = try {
            user.getIdToken(true).await()
        } catch (refreshError: Exception) {
            try {
                user.getIdToken(false).await()
            } catch (cachedTokenError: Exception) {
                val detail = cachedTokenError.localizedMessage
                    ?: refreshError.localizedMessage
                    ?: "alasan tidak tersedia"
                throw Exception(
                    "Gagal mengambil token Firebase dari sesi Super Admin: $detail. Silakan login ulang.",
                    cachedTokenError
                )
            }
        }
        val idToken = tokenResult.token?.trim()?.takeIf { it.isNotEmpty() }
            ?: throw Exception("Firebase tidak memberikan ID token untuk sesi Super Admin. Silakan login ulang sebelum menyetujui anggota.")

        // Kirim token melalui header dan body agar tetap terbaca jika proxy/perantara
        // menghapus header Authorization sebelum request mencapai Cloudflare Worker.
        requestBody.put("idToken", idToken)
        requestBody.put("id_token", idToken)

        return withContext(Dispatchers.IO) {
            val connection = URL(workerUrl).openConnection() as HttpURLConnection
            try {
                connection.requestMethod = "POST"
                connection.connectTimeout = 30000
                connection.readTimeout = 60000
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.setRequestProperty("Authorization", "Bearer $idToken")
                connection.setRequestProperty("X-Firebase-ID-Token", idToken)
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

    // Permintaan aktivasi akun anggota lama; keputusan akhir tetap divalidasi Worker.
    suspend fun submitLegacyActivation(memberId: String, email: String): Result<String> {
        return try {
            val normalizedId = memberId.trim().uppercase()
            val normalizedEmail = email.trim().lowercase()
            if (!normalizedId.matches(Regex("PSJ-\\d{3}"))) throw Exception("Format ID anggota harus PSJ-000.")
            if (!android.util.Patterns.EMAIL_ADDRESS.matcher(normalizedEmail).matches()) throw Exception("Format email tidak valid.")
            val ref = database.push()
            val id = ref.key ?: throw Exception("ID permintaan gagal dibuat")
            val request = PSJRegistration(
                id = id, requestType = "legacy_activation", memberId = normalizedId,
                email = normalizedEmail, name = normalizedId,
                reason = "Permintaan aktivasi akun anggota lama",
                status = "pending_admin", submittedAt = System.currentTimeMillis()
            )
            ref.setValue(request).await()
            Result.success(id)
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

            val response = callWorker(JSONObject().apply {
                put("action", "decideRegistrationBySuperAdmin")
                put("registrationId", registrationId)
                put("approved", approved)
                put("note", note)
            })

            // Untuk aktivasi anggota lama, Worker mengembalikan emailSent.
            // Nilai false berarti akun sudah dibuat tetapi email reset password gagal dikirim.
            Result.success(response.optBoolean("emailSent", true))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

}
